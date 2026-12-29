/*
 * maddi: a modification analyzer for duplication detection and immutability.
 * Copyright 2020-2026, CodeLaser BV, https://github.com/CodeLaser/maddi
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.codelaser.maddi.cst.impl.info;

import static io.codelaser.maddi.cst.api.element.Element.TypeReferenceNature.EXPLICIT;

import java.net.URI;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.codelaser.maddi.annotation.NotModified;
import io.codelaser.maddi.annotation.rare.IgnoreModifications;
import io.codelaser.maddi.cst.api.element.*;
import io.codelaser.maddi.cst.api.expression.AnnotationExpression;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.info.*;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.translate.TranslationMap;
import io.codelaser.maddi.cst.api.type.NamedType;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.type.TypeNature;
import io.codelaser.maddi.cst.api.variable.DescendMode;
import io.codelaser.maddi.cst.api.variable.Variable;
import io.codelaser.maddi.cst.impl.analysis.PropertyImpl;
import io.codelaser.maddi.cst.impl.analysis.ValueImpl;
import io.codelaser.maddi.cst.impl.element.CompilationUnitImpl;
import io.codelaser.maddi.cst.impl.element.ElementImpl;
import io.codelaser.maddi.cst.impl.translate.TranslationMapImpl;
import io.codelaser.maddi.cst.impl.type.ParameterizedTypeImpl;
import io.codelaser.maddi.cst.impl.type.TypeParameterImpl;
import io.codelaser.maddi.support.Either;
import io.codelaser.maddi.support.SetOnce;
import io.codelaser.maddi.support.EventuallyFinalOnDemand;

public class TypeInfoImpl extends InfoImpl implements TypeInfo {
    public static final String JAVA_LANG_OBJECT = "java.lang.Object";

    private final String fullyQualifiedName;
    private final String simpleName;
    private final Either<CompilationUnit, TypeInfo> compilationUnitOrEnclosingType;
    private final EventuallyFinalOnDemand<TypeInspection> inspection = new EventuallyFinalOnDemand<>();

    // @IgnoreModifications (road §050): a memo; see arrayConstructor
    @IgnoreModifications
    private volatile Map<Integer, MethodInfo> arrayConstructors = Map.of();

    public TypeInfoImpl(CompilationUnit compilationUnit, String simpleName) {
        String packageName = compilationUnit.packageName();
        fullyQualifiedName = packageName == null || packageName.isEmpty() ? simpleName : packageName + "." + simpleName;
        this.simpleName = simpleName;
        compilationUnitOrEnclosingType = Either.left(compilationUnit);
        inspection.setVariable(new TypeInspectionImpl.Builder(this));
    }

    public TypeInfoImpl(TypeInfo enclosing, String simpleName) {
        fullyQualifiedName = enclosing.fullyQualifiedName() + "." + simpleName;
        this.simpleName = simpleName;
        compilationUnitOrEnclosingType = Either.right(enclosing);
        inspection.setVariable(new TypeInspectionImpl.Builder(this));
    }

    public TypeInfoImpl(TypeInfo enclosingType, int index) {
        this(enclosingType, "$" + index);
    }

    /**
     * The rewire copy of a type declared inside a method body, where the fully qualified name cannot be
     * recomputed from {@code enclosingType + "." + simpleName}: a local class is named
     * {@code <enclosingType>.<index>$<method>$<SimpleName>} by
     * {@link #TypeInfoImpl(MethodInfo, String, int)}, and it keeps its written simple name. Carrying the
     * name over is the BASIC RULE OF REWIRING (see {@code InfoMapImpl}) — the copy must be equal to the
     * original, equality being fqn + source set, or nothing can look it up again.
     * <p>
     * The index is therefore not a parameter: re-deriving it would mean re-incrementing the enclosing
     * type's anonymous-type counter, which would hand the copy a different name every time.
     */
    private TypeInfoImpl(TypeInfo enclosingType, MethodInfo enclosingMethod, String simpleName,
                         String fullyQualifiedName) {
        this.simpleName = simpleName;
        this.fullyQualifiedName = fullyQualifiedName;
        this.compilationUnitOrEnclosingType = Either.right(enclosingType);
        TypeInspectionImpl.Builder builder = new TypeInspectionImpl.Builder(this);
        builder.setEnclosingMethod(enclosingMethod);
        inspection.setVariable(builder);
    }

    public TypeInfoImpl(MethodInfo enclosingMethod, String simpleName, int index) {
        this.simpleName = simpleName;
        fullyQualifiedName = enclosingMethod.typeInfo().fullyQualifiedName() + "."
                             + index + "$" + enclosingMethod.name() + "$" + simpleName;
        this.compilationUnitOrEnclosingType = Either.right(enclosingMethod.typeInfo());
        TypeInspectionImpl.Builder builder = new TypeInspectionImpl.Builder(this);
        // a locally declared type KNOWS its enclosing method; the printer relies on this (a local class has
        // no legal qualified reference, and no access modifier)
        builder.setEnclosingMethod(enclosingMethod);
        inspection.setVariable(builder);
    }

    /**
     * The one synthetic constructor of the arrays of this type with this many dimensions, so that all {@code X[]::new}
     * and {@code new X[n]} refer to the same method, and its call graph key names one element (CodeLaser/maddi#297).
     * <p>
     * It is kept here and not in the runtime because types are equal by name: a type that is parsed again, or rewired,
     * is a new object, which needs a constructor of its own.
     *
     * @param create makes the constructor; may be called more than once when threads meet, and then one result is used
     */
    public MethodInfo arrayConstructor(int arrays, Supplier<MethodInfo> create) {
        MethodInfo existing = arrayConstructors.get(arrays);
        if (existing != null) return existing;
        MethodInfo created = create.get(); // outside the lock: it may load this type
        synchronized (this) {
            existing = arrayConstructors.get(arrays);
            if (existing != null) return existing;
            Map<Integer, MethodInfo> map = new HashMap<>(arrayConstructors);
            map.put(arrays, created);
            arrayConstructors = Map.copyOf(map);
            return created;
        }
    }

    @Override
    public String info() {
        return "type";
    }

    /*
    It is possible to have multiple types with the same fully qualified name.
    They must reside in different source sets, however.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof TypeInfoImpl typeInfo)) return false;
        Object id = identity.getOrDefaultNull();
        Object otherId = typeInfo.identity.getOrDefaultNull();
        if (id != null || otherId != null) return id != null && id.equals(otherId);
        return fullyQualifiedName.equals(typeInfo.fullyQualifiedName) &&
               // note: the primitives have no source set
               Objects.equals(compilationUnit().sourceSet(), typeInfo.compilationUnit().sourceSet());
    }

    @Override
    public int hashCode() {
        Object id = identity.getOrDefaultNull();
        return id != null ? id.hashCode() : fullyQualifiedName.hashCode();
    }

    // a client's identity (TypeInfo#identity): when either side carries one, equality and hash follow it. Set once,
    // before the element is published as a key or otherwise. A SetOnce, not a plain field: the eventual analysis
    // reads it as a commit-once slot (TestEventualConformance rule 2), where a plain field written by a public
    // setter makes the type mutable
    private final SetOnce<Object> identity = new SetOnce<>();

    @Override
    public Object identity() {
        return identity.getOrDefaultNull();
    }

    @Override
    public void setIdentity(Object identity) {
        Object current = this.identity.getOrDefaultNull();
        if (current != null) {
            if (!current.equals(identity)) throw new IllegalStateException("identity of " + this + " already set");
            return; // setting the same identity again is allowed
        }
        if (identity != null) this.identity.set(identity); // null on an unset element: nothing to set, as before
    }

    @Override
    public TypeInfo typeInfo() {
        return this;
    }

    @Override
    public String packageName() {
        if (compilationUnitOrEnclosingType.isLeft()) return compilationUnitOrEnclosingType.getLeft().packageName();
        return compilationUnitOrEnclosingType.getRight().packageName();
    }

    @Override
    public List<AnnotationExpression> annotations() {
        return inspection.get().annotations();
    }

    @Override
    public String fullyQualifiedName() {
        return fullyQualifiedName;
    }

    @Override
    public String descriptor() {
        if (compilationUnitOrEnclosingType.isRight()) {
            return compilationUnitOrEnclosingType.getRight().descriptor() + "." + simpleName;
        }
        if (isPrimitiveExcludingVoid() || isVoid()) return simpleName;
        CompilationUnit cu = compilationUnitOrEnclosingType.getLeft();
        String sourceSetName = cu.partOfJdk() ? "" : cu.sourceSet().name() + "::";
        return sourceSetName + cu.packageName() + "." + simpleName;
    }

    @Override
    public String toString() {
        return fullyQualifiedName;
    }

    @Override
    public ParameterizedType asSimpleParameterizedType() {
        return new ParameterizedTypeImpl(this);
    }

    @Override
    public MethodInfo findUniqueMethod(String methodName, int numberOfParameters) {
        if (hasBeenInspected()) {
            return inspection.get().methodMap().get(methodName, numberOfParameters, null);
        }
        List<MethodInfo> list = methods().stream()
                .filter(mi -> methodName.equals(mi.name()) && mi.parameters().size() == numberOfParameters)
                .toList();
        if (list.size() != 1) {
            throw new NoSuchElementException("Cannot find a unique method named '" + methodName
                                             + "', with " + numberOfParameters + " parameters, in type "
                                             + fullyQualifiedName);
        }
        return list.getFirst();
    }

    @Override
    public MethodInfo findUniqueMethod(String methodName, int numParams, Supplier<String> paramFqnCsv) {
        return inspection.get().methodMap().getOrNull(methodName, numParams, paramFqnCsv);
    }

    @Override
    public boolean hasMethodMap() {
        return inspection.get().methodMap() != null;
    }

    @Override
    public MethodInfo findConstructor(int numberOfParameters) {
        List<MethodInfo> list = constructors().stream()
                .filter(constructor -> constructor.parameters().size() == numberOfParameters)
                .toList();
        if (list.size() != 1) {
            throw new NoSuchElementException("Found " + list.size() + " constructors with "
                                             + numberOfParameters + " parameters");
        }
        return list.getFirst();
    }

    @Override
    public MethodInfo findConstructor(TypeInfo typeOfFirstParameter) {
        List<MethodInfo> list = constructors().stream()
                .filter(constructor -> !constructor.parameters().isEmpty()
                                       && typeOfFirstParameter.equals(constructor.parameters().getFirst().parameterizedType().typeInfo()))
                .toList();
        if (list.size() != 1) {
            throw new NoSuchElementException("Found " + list.size() + " constructors with "
                                             + typeOfFirstParameter + " as type of the first parameter");
        }
        return list.getFirst();
    }

    @Override
    public TypeInfo findSubType(String simpleName) {
        List<TypeInfo> subTypes = subTypes().stream().filter(st -> simpleName.equals(st.simpleName())).toList();
        if (subTypes.size() != 1) throw new NoSuchElementException();
        return subTypes.getFirst();
    }

    @Override
    public TypeInfo findSubType(String simpleName, boolean complain) {
        List<TypeInfo> subTypes = subTypes().stream().filter(st -> simpleName.equals(st.simpleName())).toList();
        if (subTypes.size() != 1 && complain) throw new NoSuchElementException();
        return subTypes.isEmpty() ? null : subTypes.getFirst();
    }

    @Override
    public FieldInfo getFieldByName(String name, boolean complain) {
        Optional<FieldInfo> optional = fields().stream().filter(fieldInfo -> name.equals(fieldInfo.name())).findFirst();
        return complain ? optional.orElseThrow() : optional.orElse(null);
    }

    @Override
    public MethodInfo findUniqueMethod(String name, TypeInfo typeInfoOfFirstParameter) {
        List<MethodInfo> list = methods().stream()
                .filter(mi -> name.equals(mi.name())
                              && !mi.parameters().isEmpty()
                              && typeInfoOfFirstParameter.equals(mi.parameters().getFirst().parameterizedType().typeInfo()))
                .toList();
        if (list.size() != 1) throw new NoSuchElementException();
        return list.getFirst();
    }

    @Override
    public ParameterizedType parentClass() {
        return inspection.get().parentClass();
    }

    @Override
    public List<ParameterizedType> interfacesImplemented() {
        return inspection.get().interfacesImplemented();
    }

    @Override
    public List<TypeInfo> permittedWhenSealed() {
        return inspection.get().permittedWhenSealed();
    }

    @Override
    public boolean isFinal() {
        return inspection.get().isFinal();
    }

    @Override
    public boolean isNonSealed() {
        return typeModifiers().contains(TypeModifierEnum.NON_SEALED);
    }

    @Override
    public Stream<MethodInfo> methodStream() {
        return inspection.get().methodStream();
    }

    @Override
    public Stream<MethodInfo> recursiveMethodStream() {
        Stream<MethodInfo> mine = methodStream();
        Stream<MethodInfo> descend = subTypes().stream().flatMap(TypeInfo::recursiveMethodStream);
        return Stream.concat(mine, descend);
    }

    @Override
    public List<MethodInfo> constructors() {
        return inspection.get().constructors();
    }

    @Override
    public List<FieldInfo> fields() {
        return inspection.get().fields();
    }

    @Override
    public List<PropertyInfo> properties() {
        return inspection.get().properties();
    }

    @Override
    public boolean doesNotRequirePackage() {
        return "java.lang".equals(packageName());
    }

    @Override
    public String fromPrimaryTypeDownwards() {
        if (compilationUnitOrEnclosingType.isLeft()) {
            return simpleName;
        }
        return compilationUnitOrEnclosingType.getRight().fromPrimaryTypeDownwards() + "." + simpleName;
    }

    @Override
    public Either<CompilationUnit, TypeInfo> compilationUnitOrEnclosingType() {
        return compilationUnitOrEnclosingType;
    }

    @Override
    public Set<TypeInfo> superTypesExcludingJavaLangObject() {
        // no longer on TypeInspection, so dispatch on the phase the two-phase field is in: the Builder computes
        // the set, the committed product returns the one it stored at commit() time
        TypeInspection ti = inspection.get();
        return ti instanceof TypeInspectionImpl.Builder builder
                ? builder.superTypesExcludingJavaLangObject()
                : ((TypeInspectionImpl) ti).superTypesExcludingJavaLangObject();
    }

    @Override
    public Set<TypeModifier> typeModifiers() {
        return inspection.get().modifiers();
    }

    @Override
    public ParameterizedType asParameterizedType() {
        List<ParameterizedType> typeParameters = typeParameters()
                .stream().map(NamedType::asParameterizedType)
                .collect(Collectors.toList());
        return new ParameterizedTypeImpl(this, typeParameters);
    }

    @Override
    public List<TypeParameter> typeParameters() {
        return inspection.get().typeParameters();
    }

    @Override
    public boolean isStatic() {
        TypeNature typeNature = typeNature();
        assert typeNature != null : "Type nature of " + fullyQualifiedName + " has not yet been set";
        return typeNature.isStatic()  // interface, enum, etc.. otherwise: CLASS
               || isPrimaryType() // otherwise: subtype
               || inspection.get().modifiers().stream().anyMatch(TypeModifier::isStatic);
    }

    @Override
    public boolean isInterface() {
        TypeNature typeNature = typeNature();
        assert typeNature != null : "Type nature of " + fullyQualifiedName + " has not been set";
        return typeNature.isInterface();
    }

    @Override
    public String simpleName() {
        return simpleName;
    }

    @Override
    public TypeInfo primaryType() {
        MethodInfo methodInfo = enclosingMethod();
        if (methodInfo != null) return methodInfo.primaryType();
        return compilationUnitOrEnclosingType.isLeft() ? this : compilationUnitOrEnclosingType.getRight().primaryType();
    }

    @Override
    public boolean isNumeric() {
        return isUnsigned() || isUnsignedBox() || isDecimal() || isDecimalBox() || isInt() || isInteger() ||
               isLong() || isBoxedLong() ||
               isShort() || isBoxedShort() ||
               isByte() || isBoxedByte() ||
               isFloat() || isBoxedFloat() ||
               isDouble() || isBoxedDouble() ||
               isChar() || isCharacter();
    }

    @Override
    public boolean isBoxedExcludingVoid() {
        return isBoxedByte() || isBoxedShort() || isInteger() || isBoxedLong()
               || isCharacter() || isBoxedFloat() || isBoxedDouble() || isBoxedBoolean() || isUnsignedBox() || isDecimalBox();
    }

    @Override
    public boolean isFunctionalInterface() {
        return inspection.get().singleAbstractMethod() != null;
    }

    public boolean allowInImport() {
        return isNotJavaLang() && !isPrimitiveExcludingVoid() && !isVoid();
    }

    public boolean packageIsExactlyJavaLang() {
        return "java.lang".equals(packageName());
    }

    public boolean isNotJavaLang() {
        return !this.fullyQualifiedName.startsWith("java.lang.");
    }

    public boolean needsParent() {
        return fullyQualifiedName.indexOf('.') > 0 && !fullyQualifiedName.startsWith("java.lang");
    }

    @Override
    public boolean isJavaLangObject() {
        return JAVA_LANG_OBJECT.equals(this.fullyQualifiedName);
    }

    @Override
    public boolean isJavaLangString() {
        return "java.lang.String".equals(this.fullyQualifiedName);
    }

    @Override
    public boolean isJavaLangClass() {
        return "java.lang.Class".equals(this.fullyQualifiedName);
    }

    @Override
    public boolean isJavaLangVoid() {
        return "java.lang.Void".equals(this.fullyQualifiedName);
    }

    @Override
    public boolean isJavaIoSerializable() {
        return "java.io.Serializable".equals(fullyQualifiedName);
    }

    @Override
    public boolean isVoid() {
        return "void".equals(this.fullyQualifiedName);
    }

    @Override
    public boolean isBoxedFloat() {
        return "java.lang.Float".equals(this.fullyQualifiedName);
    }

    @Override
    public boolean isFloat() {
        return "float".equals(this.fullyQualifiedName);
    }

    @Override
    public boolean isBoxedDouble() {
        return "java.lang.Double".equals(this.fullyQualifiedName);
    }

    @Override
    public boolean isDouble() {
        return "double".equals(this.fullyQualifiedName);
    }

    @Override
    public boolean isBoxedByte() {
        return "java.lang.Byte".equals(this.fullyQualifiedName);
    }

    @Override
    public boolean isByte() {
        return "byte".equals(this.fullyQualifiedName);
    }

    @Override
    public boolean isBoxedShort() {
        return "java.lang.Short".equals(this.fullyQualifiedName);
    }

    @Override
    public boolean isShort() {
        return "short".equals(this.fullyQualifiedName);
    }

    public boolean isBoxedLong() {
        return "java.lang.Long".equals(this.fullyQualifiedName);
    }

    @Override
    public boolean isLong() {
        return "long".equals(this.fullyQualifiedName);
    }

    @Override
    public boolean isBoxedBoolean() {
        return "java.lang.Boolean".equals(this.fullyQualifiedName);
    }

    @Override
    public List<TypeInfo> subTypes() {
        return inspection.get().subTypes();
    }

    @Override
    public boolean isChar() {
        return "char".equals(this.fullyQualifiedName);
    }

    @Override
    public boolean isInteger() {
        return "java.lang.Integer".equals(this.fullyQualifiedName);
    }

    @Override
    public boolean isInt() {
        return "int".equals(this.fullyQualifiedName);
    }

    @Override
    public boolean isBoolean() {
        return "boolean".equals(this.fullyQualifiedName);
    }

    @Override
    public boolean isCharacter() {
        return "java.lang.Character".equals(this.fullyQualifiedName);
    }

    private static final Set<String> PRIMITIVE_TYPE_NAMES_EXCL_VOID =
            Set.of("byte", "short", "int", "long", "char", "float", "double", "boolean");

    @Override
    public boolean isPrimitiveExcludingVoid() {
        return PRIMITIVE_TYPE_NAMES_EXCL_VOID.contains(fullyQualifiedName) || isUnsigned() || isDecimal();
    }

    private static final Set<String> UNSIGNED_TYPE_NAMES = Set.of("ubyte", "ushort", "uint", "ulong");

    /*
     The name and the predefined compilation unit: a Java class may be called uint, in the default package
     (maddi#239)
     */
    @Override
    public boolean isUnsigned() {
        return UNSIGNED_TYPE_NAMES.contains(fullyQualifiedName) && inUnsignedUnit();
    }

    private static final Set<String> UNSIGNED_BOX_NAMES = Set.of("UByte", "UShort", "UInt", "ULong");

    @Override
    public boolean isUnsignedBox() {
        return UNSIGNED_BOX_NAMES.contains(fullyQualifiedName) && inUnsignedUnit();
    }

    @Override
    public boolean isDecimal() {
        return "decimal".equals(fullyQualifiedName) && inUnit(DECIMAL_URI);
    }

    @Override
    public boolean isDecimalBox() {
        return "Decimal".equals(fullyQualifiedName) && inUnit(DECIMAL_URI);
    }

    private boolean inUnsignedUnit() {
        return inUnit(UNSIGNED_URI);
    }

    private boolean inUnit(String predefined) {
        if (!compilationUnitOrEnclosingType.isLeft()) return false;
        URI uri = compilationUnitOrEnclosingType.getLeft().uri();
        return uri != null && predefined.equals(uri.toString());
    }

    /** The predefined compilation unit of the unsigned integers (PredefinedImpl). */
    public static final String UNSIGNED_URI = "predefined://unsigned";

    /** The predefined compilation unit of C#'s decimal (PredefinedImpl). */
    public static final String DECIMAL_URI = "predefined://decimal";

    private static final Set<String> PRIMITIVE_TYPE_NAMES =
            Set.of("byte", "short", "int", "long", "char", "float", "double", "boolean", "void");

    @Override
    public boolean isPrimitive() {
        return PRIMITIVE_TYPE_NAMES.contains(fullyQualifiedName) || isUnsigned() || isDecimal();
    }

    @Override
    public JavaDoc javaDoc() {
        return inspection.get().javaDoc();
    }

    @Override
    public boolean isPublic() {
        return inspection.get().isPublic();
    }

    @Override
    public boolean isPubliclyAccessible() {
        if (!isPublic()) return false;
        if (compilationUnitOrEnclosingType.isRight())
            return compilationUnitOrEnclosingType.getRight().isPubliclyAccessible();
        return true;
    }

    @Override
    public void setOnDemandInspection(Consumer<TypeInfo> inspector) {
        assert inspection.isVariable();
        inspection.setOnDemand(() -> inspector.accept(this));
    }

    /**
     * ⛔⛔ <b>THE CHECK IS NOT AN ASSERT, BECAUSE THE JVM THAT MEETS A CORPUS RUNS WITHOUT THEM.</b> This was
     * {@code assert inspection.isVariable() : "... has already been committed"} followed by a bare cast, which
     * is a perfectly good diagnosis in a {@code Test} task — Gradle enables assertions there — and no
     * diagnosis at all in a {@code JavaExec}, which does not. MEASURED 2026-08-21: the DSL script runner over
     * OpenSearch's {@code test:framework} produced ELEVEN
     * {@code TypeInspectionImpl cannot be cast to TypeInfo$Builder} with no type named and no cause given,
     * where the message below names both. ⚠ Same failure, same place; only the sentence differs, and the
     * sentence is the whole value of the guard.
     */
    @Override
    public TypeInfo.Builder builder() {
        Object current = inspection.get();
        if (current instanceof TypeInfo.Builder typeInfoBuilder) return typeInfoBuilder;
        throw new UnsupportedOperationException("Inspection of " + fullyQualifiedName + " has already been"
                                                + " committed, so it no longer has a builder; it is a "
                                                + current.getClass().getSimpleName() + ". Asking for one after"
                                                + " the commit is the defect -- this type is the symptom, and"
                                                + " the caller is where to look.");
    }

    @Override
    public TypeNature typeNature() {
        return inspection.get().typeNature();
    }

    @Override
    public boolean hasZeroInstance() {
        return inspection.get().hasZeroInstance();
    }

    @Override
    public boolean isStackOnly() {
        return inspection.get().isStackOnly();
    }

    @Override
    public int inlineArrayLength() {
        return inspection.get().inlineArrayLength();
    }

    @Override
    public int anonymousTypes() {
        return inspection.get().anonymousTypes();
    }

    @Override
    public int complexity() {
        throw new UnsupportedOperationException();
    }

    /*
     Not implemented, for either overload. Entering a type from an Element walk hands the caller a new
     scope's code with no signal that the scope changed, and a caller asking "what happens here" gets a
     different answer than it asked for. A caller that genuinely wants a type's bodies iterates its members
     itself -- see IsolationCore, which does exactly that. Briefly implemented on 2026-07-28 so that
     ConstructorCallImpl could descend into an anonymous class; reverted after two regressions downstream.
     */
    @Override
    public void visit(Predicate<Element> predicate) {
        throw new UnsupportedOperationException();
    }

    /*
     Not implemented on purpose, unlike visit(Predicate) above. The Visitor protocol has hooks for modules,
     statements, expressions and variables, but none for a type, so descending into one would hand the
     visitor a new scope's statements with no way to know the scope had changed. Giving it that hook is a
     design decision for the Visitor interface, not something to slip in behind a traversal fix.
     */
    @Override
    public void visit(Visitor visitor) {
        throw new UnsupportedOperationException();
    }

    // a reader over the inspection face: printing may force the on-demand inspection commit, and nothing after it
    @NotModified(after = "inspection")
    @Override
    public OutputBuilder print(Qualification qualification) {
        return print(qualification, true);
    }

    @Override
    public OutputBuilder print(Qualification qualification, boolean doTypeDeclaration) {
        return new TypePrinterImpl(this, false)
                .print(new ImportComputerImpl(), qualification, doTypeDeclaration);
    }

    @Override
    public Stream<Variable> variables(DescendMode descendMode) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Stream<TypeReference> typesReferenced(Predicate<Element> predicate) {
        if (reject(predicate)) return Stream.of();
        DetailedSources detailedSources = source() == null ? null : source().detailedSources();
        Stream<TypeReference> fromParent = parentClass() == null || parentClass().isJavaLangObject() ? Stream.empty()
                : parentClass().typesReferenced(EXPLICIT, detailedSources);
        Stream<TypeReference> fromInterfaces = interfacesImplemented().stream()
                .flatMap(pt -> pt.typesReferenced(EXPLICIT, detailedSources));
        Stream<TypeReference> fromPermits = permittedWhenSealed().stream()
                .map(ti -> new ElementImpl.TypeReference(ti, EXPLICIT,
                        detailedSources == null ? ti : detailedSources.qualifier(ti)));
        Stream<TypeReference> fromAnnotations = annotations().stream().flatMap(annotationExpression -> annotationExpression.typesReferenced(predicate));
        Stream<TypeReference> fromMethods = methods().stream().flatMap(methodInfo -> methodInfo.typesReferenced(predicate));
        Stream<TypeReference> fromConstructors = constructors().stream().flatMap(methodInfo -> methodInfo.typesReferenced(predicate));
        Stream<TypeReference> fromFields = fields().stream().flatMap(fieldInfo -> fieldInfo.typesReferenced(predicate));
        Stream<TypeReference> fromSubTypes = subTypes().stream().flatMap(typeInfo -> typeInfo.typesReferenced(predicate));
        Stream<TypeReference> fromTypeParameters = typeParameters().stream()
                .flatMap(typeParameter -> typeParameter.typesReferenced(predicate));
        Stream<TypeReference> fromJavaDoc = javaDoc() == null ? Stream.of() : javaDoc().typesReferenced(predicate);
        return Stream.concat(fromParent,
                Stream.concat(fromInterfaces,
                        Stream.concat(fromPermits,
                                Stream.concat(fromAnnotations, Stream.concat(fromMethods,
                                        Stream.concat(fromConstructors, Stream.concat(fromFields,
                                                Stream.concat(fromSubTypes,
                                                        Stream.concat(fromTypeParameters, fromJavaDoc)))))))));
    }

    @Override
    public Access access() {
        return inspection.get().access();
    }

    @Override
    public MethodInfo singleAbstractMethod() {
        return inspection.get().singleAbstractMethod();
    }

    public void commit(TypeInspection ti) {
        inspection.setFinal(ti);
    }

    @Override
    public List<Comment> comments() {
        return inspection.get().comments();
    }

    @Override
    public Source source() {
        return inspection.get().source();
    }

    @Override
    public boolean isPrivate() {
        return inspection.get().access().isPrivate();
    }

    @Override
    public boolean isAbstract() {
        return inspection.get().isAbstract();
    }

    @Override
    public boolean isAtLeastImmutableHC() {
        return analysis().getOrDefault(PropertyImpl.IMMUTABLE_TYPE, ValueImpl.ImmutableImpl.MUTABLE).isAtLeastImmutableHC();
    }

    @Override
    public boolean isAnnotation() {
        return inspection.get().typeNature().isAnnotation();
    }

    @Override
    public boolean isAnonymous() {
        return simpleName.startsWith("$");
    }

    @Override
    public boolean isEnclosedIn(TypeInfo typeInfo) {
        if (typeInfo == this) return true;
        if (compilationUnitOrEnclosingType.isLeft()) return false;
        return compilationUnitOrEnclosingType.getRight().isEnclosedIn(typeInfo);
    }

    @Override
    public boolean isStrictlyEnclosedIn(TypeInfo typeInfo) {
        if (typeInfo == this) return false;
        if (compilationUnitOrEnclosingType.isLeft()) return false;
        if (compilationUnitOrEnclosingType.getRight() == typeInfo) return true;
        return compilationUnitOrEnclosingType.getRight().isStrictlyEnclosedIn(typeInfo);
    }

    @Override
    public boolean isEqualToOrInnerClassOf(TypeInfo typeInfo) {
        if (typeInfo == this) return true;
        if (compilationUnitOrEnclosingType.isLeft()) return false;
        if (isStatic()) return false;
        return compilationUnitOrEnclosingType.getRight().isEqualToOrInnerClassOf(typeInfo);
    }

    @Override
    public boolean hasBeenInspected() {
        return inspection.isFinal();
    }

    @Override
    public boolean haveOnDemandInspection() {
        return inspection.haveOnDemand();
    }

    @Override
    public boolean isSynthetic() {
        return inspection.get().isSynthetic();
    }

    @Override
    public boolean isExtensible() {
        TypeNature typeNature = inspection.get().typeNature();
        if (typeNature.isClass()) {
            return inspection.get().modifiers().stream().noneMatch(m -> m.isFinal() || m.isSealed());
        }
        return typeNature.isInterface();
    }

    @Override
    public MethodInfo enclosingMethod() {
        return inspection.get().enclosingMethod();
    }

    @Override
    public boolean isSealed() {
        return inspection.get().modifiers().stream().anyMatch(TypeModifier::isSealed);
    }

    @Override
    public TypeInfo rewirePhase0(InfoMap infoMap, TypeInfo newEnclosingType) {
        assert infoMap.typeInfoNullIfAbsent(this) == null;
        TypeInfo typeInfo;
        if (compilationUnitOrEnclosingType.isLeft()) {
            /*
             ⛔ IN A COPY OF THE UNIT, NOT THE ORIGINAL. The copy used to share the original's compilation unit, whose
             types() are the originals: for a re-scanned type that is copied (it reaches a rewired one), that original
             still carried what the scan had resolved against the previous generation (its javadoc's {@link}s), so
             every generation kept the one before it alive. One copy per unit (InfoMapView#rewired); InfoMapImpl
             fills in its types after phase 0.
             */
            CompilationUnit original = compilationUnit();
            CompilationUnit unit = original instanceof CompilationUnitImpl cui
                    ? infoMap.rewired(original, () -> cui.rewireWithoutTypes(infoMap)) : original;
            typeInfo = new TypeInfoImpl(unit, simpleName);
        } else {
            TypeInfo rewiredEnclosing = infoMap.typeInfo(newEnclosingType);
            /*
             Nested and anonymous types reproduce their own name from enclosing + simpleName ("Sub", "$0"),
             so the plain constructor gives the copy the original's fqn, as the BASIC RULE OF REWIRING
             requires. A LOCAL CLASS does not: it is named <enclosing>.<index>$<method>$<SimpleName> while
             keeping "SimpleName" as its simple name, so recomputing would produce <enclosing>.SimpleName --
             a copy under a different fqn, which the map (keyed on fqn) can never hand back. The symptom is
             not a wrong name, it is an unbounded recursion: rewirePhase1 asks the map for the type it has
             just registered, misses, and the on-demand registration in InfoMapImpl tries again forever.
             */
            String recomputed = rewiredEnclosing.fullyQualifiedName() + "." + simpleName;
            if (fullyQualifiedName.equals(recomputed)) {
                typeInfo = new TypeInfoImpl(rewiredEnclosing, simpleName);
            } else {
                typeInfo = new TypeInfoImpl(rewiredEnclosing, infoMap.methodInfo(enclosingMethod()),
                        simpleName, fullyQualifiedName);
            }
        }
        // the copy equals the original (the map finds it by the original): a client's identity goes along, before
        // the copy is a key (an analysis-made container has one, and without it the lookup misses forever)
        typeInfo.setIdentity(identity());
        infoMap.put(typeInfo);
        TypeInfo.Builder builder = typeInfo.builder();
        for (TypeInfo subType : subTypes()) {
            builder.addSubType(subType.rewirePhase0(infoMap, typeInfo));
        }
        return typeInfo;
    }

    @Override
    public TypeInfo rewirePhase1(InfoMap infoMap) {
        TypeInfo typeInfo = infoMap.typeInfo(this);

        typeParameters().forEach(tp -> {
            List<AnnotationExpression> rewiredAnnotations = tp.annotations().stream()
                    .map(ae -> (AnnotationExpression) ae.rewire(infoMap)).toList();
            TypeParameter newTp = new TypeParameterImpl(tp.getIndex(), tp.simpleName(), Either.left(typeInfo));
            infoMap.registerRewired(tp, newTp); // a type naming 'T' finds this one (InfoMapView#rewired)
            typeInfo.builder().addOrSetTypeParameter(newTp);
            newTp.builder()
                    .addComments(tp.rewireComments(infoMap))
                    .addAnnotations(rewiredAnnotations)
                    .setSource(tp.rewireSource(infoMap))
                    .setTypeBounds(tp.typeBounds().stream().map(tb -> tb.rewire(infoMap)).toList())
                    .commit();
        });

        for (TypeInfo subType : subTypes()) {
            subType.rewirePhase1(infoMap);
        }
        for (MethodInfo constructor : constructors()) {
            MethodInfo rewiredConstructor = new MethodInfoImpl(typeInfo, constructor.methodType());
            rewiredConstructor.setIdentity(constructor.identity()); // as the type's, above
            infoMap.put(constructor, rewiredConstructor);
        }
        for (MethodInfo methodInfo : methods()) {
            MethodInfo rewiredMethod = new MethodInfoImpl(methodInfo.methodType(), methodInfo.name(), typeInfo);
            rewiredMethod.setIdentity(methodInfo.identity());
            infoMap.put(methodInfo, rewiredMethod);
        }
        for (FieldInfo fieldInfo : fields()) {
            FieldInfo rewiredField = new FieldInfoImpl(fieldInfo.name(), fieldInfo.isStatic(),
                    fieldInfo.type().rewire(infoMap), typeInfo);
            rewiredField.setIdentity(fieldInfo.identity()); // as the type's, above
            infoMap.put(rewiredField);
        }

        TypeInfo.Builder builder = typeInfo.builder();
        // comments and annotations: in phase 3, rewired, once every member they may name exists
        builder.setTypeNature(typeNature()).setZeroInstance(hasZeroInstance()).setStackOnly(isStackOnly())
                .setInlineArrayLength(inlineArrayLength())
                .setSource(rewireSource(infoMap))
                .setSynthetic(isSynthetic())
                .setParentClass(parentClass() == null ? null : parentClass().rewire(infoMap))
                .setAccess(access());
        typeModifiers().forEach(builder::addTypeModifier);
        interfacesImplemented().forEach(pt -> builder.addInterfaceImplemented(pt.rewire(infoMap)));
        permittedWhenSealed().forEach(permitted -> builder.addPermittedType(infoMap.typeInfo(permitted)));

        // do not commit!
        return typeInfo;
    }

    // all types are known; in phase 2 we do all methods, parameters, fields
    @Override
    public void rewirePhase2(InfoMap infoMap) {
        TypeInfo rewiredType = infoMap.typeInfo(this);
        assert rewiredType != this;
        TypeInfo.Builder builder = rewiredType.builder();

        for (TypeInfo subType : subTypes()) {
            subType.rewirePhase2(infoMap);
        }
        for (MethodInfo constructor : constructors()) {
            MethodInfo rewiredConstructor = infoMap.methodInfo(constructor);
            assert rewiredConstructor != constructor;
            builder.addConstructor(rewiredConstructor);
            handleMethodOrConstructor(constructor, rewiredConstructor, infoMap);
        }
        for (MethodInfo methodInfo : methods()) {
            MethodInfo rewiredMethod = infoMap.methodInfo(methodInfo);
            assert rewiredMethod != methodInfo;
            builder.addMethod(rewiredMethod);
            handleMethodOrConstructor(methodInfo, rewiredMethod, infoMap);
        }
        MethodInfo enclosingMethod = enclosingMethod();
        if (enclosingMethod != null) {
            MethodInfo rewiredEnclosing = infoMap.methodInfo(enclosingMethod);
            assert rewiredEnclosing != enclosingMethod;
            builder.setEnclosingMethod(rewiredEnclosing);
        }
        MethodInfo sam = singleAbstractMethod();
        if (sam != null) {
            MethodInfo rewiredSam = infoMap.methodInfo(sam);
            // a copy when the method is this type's own. An INHERITED one may come from a type that is not
            // being rewired -- `interface X extends Supplier<String>` -- and then the info map rightly answers
            // the method itself: there is no copy to point at.
            assert rewiredSam != sam || sam.typeInfo() != this;
            builder.setSingleAbstractMethod(rewiredSam);
        }
        for (FieldInfo fieldInfo : fields()) {
            FieldInfo rewiredField = infoMap.fieldInfo(fieldInfo);
            assert rewiredField != fieldInfo;
            // comments and annotations: FieldInfoImpl.rewirePhase3 adds them, rewired. Adding them here as well
            // doubled both lists on every rewire, the unrewired copies pointing at the previous generation
            rewiredField.builder().setSynthetic(fieldInfo.isSynthetic())
                    .setSource(fieldInfo.source()) // replaced by the rewired one in FieldInfoImpl.rewirePhase3
                    .setAccess(fieldInfo.access());
            fieldInfo.modifiers().forEach(rewiredField.builder()::addFieldModifier);
            infoMap.put(rewiredField);
            builder.addField(rewiredField);
        }
        // after the methods and fields: a property groups the rewired accessors and backing field
        for (PropertyInfo property : properties()) {
            builder.addProperty(property.withMembers(rewiredType, infoMap::methodInfo, infoMap::fieldInfo,
                    pt -> pt.rewire(infoMap)));
        }
        // do not commit!
    }

    private void handleMethodOrConstructor(MethodInfo methodInfo, MethodInfo rewiredMethod, InfoMap infoMap) {
        infoMap.put(methodInfo, rewiredMethod);
        MethodInfo.Builder builder = rewiredMethod.builder();

        methodInfo.typeParameters().forEach(tp -> {
            List<AnnotationExpression> rewiredAnnotations = tp.annotations().stream()
                    .map(ae -> (AnnotationExpression) ae.rewire(infoMap)).toList();
            TypeParameter newTp = new TypeParameterImpl(tp.getIndex(), tp.simpleName(), Either.right(rewiredMethod));
            infoMap.registerRewired(tp, newTp); // a type naming 'T' finds this one (InfoMapView#rewired)
            builder.addTypeParameter(newTp);
            newTp.builder()
                    .addComments(tp.rewireComments(infoMap))
                    .addAnnotations(rewiredAnnotations)
                    .setSource(tp.rewireSource(infoMap))
                    .setTypeBounds(tp.typeBounds().stream().map(tb -> tb.rewire(infoMap)).toList())
                    .commit();
        });
        rewireParameters(methodInfo, rewiredMethod, infoMap);
        methodInfo.methodModifiers().forEach(builder::addMethodModifier);
        // ⛔ ONCE, AND REWIRED. Both the comments and their rewired copies used to be added: every rewire doubled each
        // method's comments (javadoc included), and the unrewired half kept its resolved {@link}s on the previous
        // generation, which therefore stayed reachable. On fernflower the heap grew without bound over a dozen
        // re-parses (docs/design/incremental-and-overlay.md, the rewire driver).
        builder.addComments(methodInfo.comments().stream().map(c -> c.rewire(infoMap)).toList())
                .setJavaDoc(methodInfo.javaDoc() == null ? null : (JavaDoc) methodInfo.javaDoc().rewire(infoMap))
                .setSource(methodInfo.rewireSource(infoMap))
                .addAnnotations(methodInfo.annotations().stream()
                        .map(a -> (AnnotationExpression) a.rewire(infoMap)).toList())
                .setReturnType(methodInfo.returnType().rewire(infoMap))
                .setAccess(methodInfo.access())
                .setSynthetic(methodInfo.isSynthetic())
                .setOverloadedOperator(methodInfo.overloadedOperator())
                .setIterator(methodInfo.isIterator())
                .setAsync(methodInfo.isAsync())
                .setExtension(methodInfo.isExtension())
                .setReturnPassing(methodInfo.returnPassing())
                .setMissingData(methodInfo.missingData());
        methodInfo.exceptionTypes().forEach(pt -> builder.addExceptionType(pt.rewire(infoMap)));
    }

    private void rewireParameters(MethodInfo methodInfo, MethodInfo rewiredMethod, InfoMap infoMap) {
        for (ParameterInfo pi : methodInfo.parameters()) {
            ParameterInfo rewiredPi = rewiredMethod.builder()
                    .addParameter(pi.name(), pi.parameterizedType().rewire(infoMap));
            rewiredPi.builder()
                    .addComments(pi.comments().stream().map(c -> c.rewire(infoMap)).toList())
                    .setSource(pi.rewireSource(infoMap))
                    .addAnnotations(pi.annotations().stream()
                            .map(a -> (AnnotationExpression) a.rewire(infoMap)).toList())
                    .setIsFinal(pi.isFinal())
                    .setVarArgs(pi.isVarArgs())
                    .setPassing(pi.passing())
                    .setSynthetic(pi.isSynthetic())
                    .commit();
            infoMap.put(pi, rewiredPi);
        }
        rewiredMethod.builder().commitParameters();
    }

    @Override
    public void rewirePhase3(InfoMap infoMap) {
        // method content, anonymous types, etc.
        for (TypeInfo subType : subTypes()) {
            subType.rewirePhase3(infoMap);
        }
        for (MethodInfo methodInfo : constructorsAndMethods()) {
            methodInfo.rewirePhase3(infoMap);
        }
        for (FieldInfo fieldInfo : fields()) {
            fieldInfo.rewirePhase3(infoMap);
        }
        TypeInfo rewiredType = infoMap.typeInfo(this);
        // rewired, like a member's: a javadoc {@link} or an annotation naming a source type must reach its new object
        rewiredType.builder()
                .addComments(comments().stream().map(c -> c.rewire(infoMap)).toList())
                // the comments after the last member, before the closing brace: printed from here, and dropped by
                // the rewire until the oracle found one on fernflower (TestPartialReparse)
                .addTrailingComments(trailingComments().stream().map(c -> c.rewire(infoMap)).toList())
                .addAnnotations(annotations().stream().map(a -> (AnnotationExpression) a.rewire(infoMap)).toList())
                // the resolved javadoc is held apart from the comments (ResolveJavaDoc); the Kotlin printer reads it
                .setJavaDoc(javaDoc() == null ? null : (JavaDoc) javaDoc().rewire(infoMap));
        rewiredType.builder().commit();
        // carry the opted-in analysis (see Property.carryOnRewire); inert until a property opts in
        rewiredType.analysis().setAll(analysis().rewire(infoMap));
    }

    @Override
    public List<TypeInfo> translate(TranslationMap translationMapIn) {
        return translate(translationMapIn, false);
    }

    /**
     * @param force re-create this type even when the translation changes nothing in it: its enclosing type is being
     *              re-created, and a subtype names its enclosing type.
     */
    private List<TypeInfo> translate(TranslationMap translationMapIn, boolean force) {
        TypeInfo direct = translationMapIn.translateTypeInfo(this);
        if (direct != this) {
            return List.of(direct);
        }

        // if there is any change, this will be the new typeInfo.
        TypeInfo typeInfo = copyAllButConstructorsMethodsFieldsSubTypesAnnotations(translationMapIn);
        ParameterizedType simpleParameterizedType = asSimpleParameterizedType();
        boolean change = force || !analysis().isEmpty() && translationMapIn.isClearAnalysis();

        TranslationMap.Builder tmb = new TranslationMapImpl.Builder()
                .setClearAnalysis(translationMapIn.isClearAnalysis())
                .setDelegate(translationMapIn);

        List<TypeParameter> newTypeParameters = new ArrayList<>();
        for (TypeParameter tp : typeParameters()) {
            TypeParameter newTp = tp.withOwnerVariableTypeBounds(typeInfo);
            newTypeParameters.add(newTp);
            change |= this != tp.getOwner().getLeft();
            tmb.put(new ParameterizedTypeImpl(tp, 0), new ParameterizedTypeImpl(newTp, 0));
        }

        List<FieldInfo> newFields = new ArrayList<>(2 * fields().size());

        tmb.put(simpleParameterizedType, typeInfo.asSimpleParameterizedType());
        Map<FieldInfo, FieldInfo> translatedFields = new HashMap<>();
        for (FieldInfo fieldInfo : fields()) {
            FieldInfo newField = fieldInfo.withOwnerVariableBuilder(typeInfo);
            newFields.add(newField);
            tmb.put(fieldInfo, newField);
            translatedFields.put(fieldInfo, newField);
        }
        TranslationMap translationMap = tmb.build();

        for (TypeParameter tp : newTypeParameters) {
            List<ParameterizedType> newTypeBounds = tp.typeBounds()
                    .stream().map(translationMap::translateType)
                    .toList();
            tp.builder().setTypeBounds(newTypeBounds).commit();
        }
        for (FieldInfo fieldInfo : newFields) {
            Expression init = fieldInfo.initializer();
            Expression tInit = init.translate(translationMap);
            if (init != tInit) {
                change = true;
                fieldInfo.builder().setInitializer(tInit);
            }
            fieldInfo.builder().computeAccess().commit();
        }

        List<MethodInfo> newConstructors = new ArrayList<>(2 * constructors().size());
        for (MethodInfo methodInfo : constructors()) {
            List<MethodInfo> tMethod = methodInfo.translate(translationMap);
            newConstructors.addAll(tMethod);
            change |= tMethod.size() != 1 || tMethod.getFirst() != methodInfo;
        }
        List<MethodInfo> newMethods = new ArrayList<>(2 * methods().size());
        MethodInfo translatedSam = null;
        Map<MethodInfo, MethodInfo> translatedMethods = new HashMap<>();
        for (MethodInfo methodInfo : methods()) {
            List<MethodInfo> tMethod = methodInfo.translate(translationMap);
            newMethods.addAll(tMethod);
            if (tMethod.size() == 1) translatedMethods.put(methodInfo, tMethod.getFirst());
            change |= tMethod.size() != 1 || tMethod.getFirst() != methodInfo;
            if (methodInfo == singleAbstractMethod()) {
                translatedSam = tMethod.size() == 1 ? tMethod.getFirst() : singleAbstractMethod();
            }
        }
        List<TypeInfo> subTypeList = subTypes();
        List<TypeInfo> newSubTypes = subTypeList.stream().map(st -> st.translate(translationMap).getFirst())
                .collect(translationMap.toList(subTypeList));
        change |= newSubTypes != subTypeList;
        List<AnnotationExpression> newAnnotations = new ArrayList<>(2 * annotations().size());
        for (AnnotationExpression ae : annotations()) {
            AnnotationExpression tAe = (AnnotationExpression) ae.translate(translationMap);
            newAnnotations.add(tAe);
            change |= tAe != ae;
        }
        if (change) {
            // A subtype the translation left as it was -- a member-less nested interface has nothing that can
            // change -- still names THIS type as its enclosing type, so it is re-created too, at any depth.
            // TestTranslateUnchangedSubType
            List<TypeInfo> ownedSubTypes = new ArrayList<>(newSubTypes.size());
            for (int i = 0; i < newSubTypes.size(); i++) {
                TypeInfo newSub = newSubTypes.get(i);
                ownedSubTypes.add(newSub == subTypeList.get(i) && newSub instanceof TypeInfoImpl impl
                        ? impl.translate(translationMap, true).getFirst() : newSub);
            }
            newSubTypes = ownedSubTypes;
            TypeInfo.Builder builder = typeInfo.builder();
            newTypeParameters.forEach(builder::addOrSetTypeParameter);
            newConstructors.forEach(builder::addConstructor);
            newMethods.forEach(builder::addMethod);
            newSubTypes.forEach(builder::addSubType);
            newFields.forEach(builder::addField);
            for (PropertyInfo property : properties()) {
                builder.addProperty(property.withMembers(typeInfo, m -> translatedMethods.getOrDefault(m, m),
                        f -> translatedFields.getOrDefault(f, f), translationMap::translateType));
            }
            builder.addAnnotations(newAnnotations)
                    .setEnclosingMethod(this.enclosingMethod())
                    .setSingleAbstractMethod(translatedSam)
                    .commit();
            if (!translationMap.isClearAnalysis()) {
                typeInfo.analysis().setAll(analysis());
            }
            return translationMap.postTranslationHandler(this, List.of(typeInfo));
        }
        return List.of(this);
    }

    private TypeInfo copyAllButConstructorsMethodsFieldsSubTypesAnnotations(TranslationMap translationMap) {
        TypeInfo typeInfo;
        if (compilationUnitOrEnclosingType.isRight()) {
            TypeInfo enclosing = compilationUnitOrEnclosingType.getRight();
            TypeInfo tEnclosing = translationMap == null ? enclosing
                    : translationMap.translateType(enclosing.asSimpleParameterizedType()).typeInfo();
            String prefix = enclosing.fullyQualifiedName() + ".";
            if (fullyQualifiedName.startsWith(prefix)
                && !fullyQualifiedName.substring(prefix.length()).equals(simpleName)) {
                /*
                 ⛔ A LOCAL CLASS KEEPS ITS NAME, as on a rewire (the constructor's comment): '<enclosing>.1$accept$It'.
                 Rebuilt from the simple name, two local classes of one simple name (hibernate's SelectableConsumer
                 declares a SelectableMappingIterator in each of two accept methods) became one type
                 '<enclosing>.It', equal to neither original, and the codec could no longer find the one a
                 summary referred to: "Cannot locate the local type ...1$accept$SelectableMappingIterator".
                 */
                typeInfo = new TypeInfoImpl(tEnclosing, enclosingMethod(), simpleName,
                        tEnclosing.fullyQualifiedName() + "." + fullyQualifiedName.substring(prefix.length()));
            } else {
                typeInfo = new TypeInfoImpl(tEnclosing, simpleName);
            }
        } else {
            CompilationUnit cu = compilationUnitOrEnclosingType.getLeft();
            CompilationUnit newCu = cu.copy();
            typeInfo = new TypeInfoImpl(newCu, simpleName);
            newCu.setTypes(List.of(typeInfo));
        }
        TypeInfo.Builder b = typeInfo.builder();
        b.setAccess(access());
        b.setTypeNature(typeNature());
        b.setZeroInstance(hasZeroInstance());
        b.setStackOnly(isStackOnly());
        b.setInlineArrayLength(inlineArrayLength());
        b.setParentClass(parentClass());
        b.setSource(source());
        b.setSynthetic(isSynthetic());
        // the copy names a lambda or anonymous class added to it later after those it has ($0, $1, ...): started at 0,
        // it was a second $0, equal by name to the first. TestTranslateKeepsAnonymousTypeCount
        b.setAnonymousTypes(anonymousTypes());
        // the copy kept no comment: a local record lost the comment in front of it. TestTranslateKeepsLocalRecord
        b.addComments(translationMap == null ? comments()
                : comments().stream().map(c -> c.translate(translationMap)).toList());
        // the Javadoc as it is: translated, a link to this type translated the type again, and that its Javadoc
        // again, without end; a rewire completes its links. TestTranslateKeepsSelfLinkingJavaDoc
        b.setJavaDoc(javaDoc());
        interfacesImplemented().forEach(b::addInterfaceImplemented);
        typeModifiers().forEach(b::addTypeModifier);
        return typeInfo;
    }

    @Override
    public Element rewire(InfoMapView infoMap) {
        throw new UnsupportedOperationException("Must use one of the infoMap methods");
    }

    @Override
    public boolean hasImplicitParent() {
        if (typeNature().isClass()) {
            DetailedSources detailedSources = source() == null ? null : source().detailedSources();
            if (detailedSources != null) return detailedSources.detail(DetailedSources.EXTENDS) == null;
            // fallback, we're assuming that you don't write "extends Object"...
            return parentClass() != null && parentClass().isJavaLangObject();
        }
        return true;
    }

    @Override
    public List<Comment> trailingComments() {
        return inspection.get().trailingComments();
    }
}
