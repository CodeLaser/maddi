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

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.codelaser.maddi.annotation.NotModified;
import io.codelaser.maddi.cst.api.analysis.Value;
import io.codelaser.maddi.cst.api.element.*;
import io.codelaser.maddi.cst.api.expression.AnnotationExpression;
import io.codelaser.maddi.cst.api.info.*;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.statement.Block;
import io.codelaser.maddi.cst.api.statement.Statement;
import io.codelaser.maddi.cst.api.translate.TranslationMap;
import io.codelaser.maddi.cst.api.type.NullableState;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.DescendMode;
import io.codelaser.maddi.cst.api.variable.Variable;
import io.codelaser.maddi.cst.impl.analysis.PropertyImpl;
import io.codelaser.maddi.cst.impl.analysis.ValueImpl;
import io.codelaser.maddi.cst.impl.translate.TranslationMapImpl;
import io.codelaser.maddi.support.EventuallyFinal;
import io.codelaser.maddi.support.SetOnce;

public class MethodInfoImpl extends InfoImpl implements MethodInfo {

    public enum MethodTypeEnum implements MethodType {
        CONSTRUCTOR(true), COMPACT_CONSTRUCTOR(true), SYNTHETIC_CONSTRUCTOR(true), COPY_CONSTRUCTOR(true),
        SYNTHETIC_ARRAY_CONSTRUCTOR(true),
        STATIC_INITIALIZER(false), INSTANCE_INITIALIZER(false),
        DEFAULT_METHOD(false), STATIC_METHOD(false),
        ABSTRACT_METHOD(false), METHOD(false);
        final boolean constructor;

        MethodTypeEnum(boolean constructor) {
            this.constructor = constructor;
        }

        @Override
        public boolean isConstructor() {
            return constructor;
        }

        @Override
        public boolean isStatic() {
            return this == STATIC_INITIALIZER || this == STATIC_METHOD;
        }

        @Override
        public boolean isCompactConstructor() {
            return this == COMPACT_CONSTRUCTOR;
        }

        @Override
        public boolean isAbstract() {
            return this == ABSTRACT_METHOD;
        }

        @Override
        public boolean isDefault() {
            return this == DEFAULT_METHOD;
        }

        @Override
        public boolean isStaticInitializer() {
            return this == STATIC_INITIALIZER;
        }

        @Override
        public boolean isSyntheticConstructor() {
            return this == SYNTHETIC_CONSTRUCTOR;
        }

        @Override
        public boolean isCopyConstructor() {
            return this == COPY_CONSTRUCTOR;
        }
    }

    @Override
    public boolean hasBeenInspected() {
        return inspection.isFinal();
    }

    @Override
    public String info() {
        return "method";
    }

    private final TypeInfo typeInfo; // back reference, only @ContextClass after...
    private final String name;
    private final MethodInfo.MethodType methodType;
    private final EventuallyFinal<MethodInspection> inspection = new EventuallyFinal<>();

    public MethodInfoImpl(TypeInfo typeInfo) {
        this(MethodTypeEnum.CONSTRUCTOR, CONSTRUCTOR_NAME, typeInfo);
    }

    public MethodInfoImpl(TypeInfo typeInfo, MethodType methodType) {
        this(methodType, CONSTRUCTOR_NAME, typeInfo);
    }

    public MethodInfoImpl(MethodInfo.MethodType methodType,
                          String name,
                          TypeInfo typeInfo) {
        assert CONSTRUCTOR_NAME.equals(name) == methodType.isConstructor();
        this.name = name;
        this.methodType = methodType;
        this.typeInfo = typeInfo;
        inspection.setVariable(new MethodInspectionImpl.Builder(this));
    }

    public MethodInspectionImpl.Builder inspectionBuilder() {
        if (inspection.isVariable()) return (MethodInspectionImpl.Builder) inspection.get();
        throw new UnsupportedOperationException();
    }

    public boolean hasBeenCommitted() {
        return inspection.isFinal();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof MethodInfoImpl that)) return false;
        Object id = identity.getOrDefaultNull();
        Object otherId = that.identity.getOrDefaultNull();
        if (id != null || otherId != null) return id != null && id.equals(otherId);
        return fullyQualifiedName().equals(that.fullyQualifiedName())
               // note: the primitive types have no source set
               && Objects.equals(typeInfo.compilationUnit().sourceSet(), that.typeInfo.compilationUnit().sourceSet())
               && sameReturnTypeIfKnown(that);
    }

    /*
    #39: Kotlin can declare two methods with one name and one erased parameter list that differ in return type --
    `open val indent: Int` (its accessor getIndent()I) beside `private fun getIndent(): String` -- which is legal on
    the JVM, and MethodMapImpl keeps both. Equal by name alone, every hash collection keyed by MethodInfo merged them.
    Java never has two such methods, so for Java this changes nothing. Compared only when both are known: a method
    still being built may not have its return type yet. hashCode stays by name, which equal methods still share.
     */
    private boolean sameReturnTypeIfKnown(MethodInfoImpl that) {
        ParameterizedType mine = inspection.get().returnType();
        ParameterizedType theirs = that.inspection.get().returnType();
        return mine == null || theirs == null
               || mine.erasedForFQN().fullyQualifiedName().equals(theirs.erasedForFQN().fullyQualifiedName());
    }

    /*
     #311: not the fully qualified name, as equals: it holds the erased parameter types, and is provisional until the
     declaration has been scanned (X, with X extends After<X>, has no bound yet). A local or anonymous class that
     overrides the method is committed before that, and its overrides() held the method under its old hash. The type's
     and the method's name are there from the start; overloads share a hash. TestOverridesFindsItsElements.
     */
    @Override
    public int hashCode() {
        Object id = identity.getOrDefaultNull();
        return id != null ? id.hashCode() : 31 * typeInfo.fullyQualifiedName().hashCode() + name.hashCode();
    }

    // a client's identity (MethodInfo#identity), as FieldInfoImpl's: a SetOnce for the same reason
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
        if (identity != null) this.identity.set(identity); // null on an unset element: nothing to set
    }

    @Override
    public String toString() {
        return fullyQualifiedName();
    }

    @Override
    public MethodInfo.Builder builder() {
        if (inspection.isVariable()) return (MethodInfo.Builder) inspection.get();
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean isPropertyNotNull() {
        if (returnType().isPrimitiveExcludingVoid()) return true;
        return analysis().getOrDefault(PropertyImpl.NULLABILITY_METHOD, ValueImpl.NullabilityImpl.UNSPECIFIED).state()
               == NullableState.NONNULL;
    }

    @Override
    public JavaDoc javaDoc() {
        return inspection.get().javaDoc();
    }

    public void commit(MethodInspection methodInspection) {
        try {
            inspection.setFinal(methodInspection);
        } catch (IllegalStateException ise) {
            throw new RuntimeException("Have already committed method '" + fullyQualifiedName() + "'");
        }
    }

    @Override
    public boolean isConstructor() {
        return methodType.isConstructor();
    }

    private static final Map<String, Integer> JLO_METHODS = Map.of("clone", 0, "equals", 1,
            "finalize", 0, "getClass", 0, "hashCode", 0, "notify", 0,
            "notifyAll", 0, "toString", 0, "wait", 0);

    @Override
    public boolean isOverloadOfJLOMethod() {
        int n = parameters().size();
        Integer i = JLO_METHODS.get(name);
        if (i != null) {
            if (i == n) return true;
            if ("wait".equals(name)) return i <= 2;
        }
        return false;
    }

    @Override
    public TypeInfo primaryType() {
        return typeInfo.primaryType();
    }

    @Override
    public boolean isVoid() {
        return inspection.get().returnType().isVoid();
    }

    @Override
    public int complexity() {
        Block methodBody = inspection.get().methodBody();
        if (methodBody == null || methodBody.isEmpty()) return isAbstract() ? 2 : 10;
        return methodBody.complexity();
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
    public void visit(Predicate<Element> predicate) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void visit(Visitor visitor) {
        throw new UnsupportedOperationException();
    }

    @Override
    public OutputBuilder print(Qualification qualification) {
        return new MethodPrinterImpl(this).print(qualification);
    }

    @Override
    public Stream<Variable> variables(DescendMode descendMode) {
        Block methodBody = inspection.get().methodBody();
        return methodBody == null ? Stream.empty() : methodBody.variables(descendMode);
    }

    // a reader over the inspection face: any receiver modification happens before the inspection commit
    @NotModified(after = "inspection")
    @Override
    public Stream<TypeReference> typesReferenced(Predicate<Element> predicate) {
        if (reject(predicate)) return Stream.of();
        DetailedSources detailedSources = source() == null ? null : source().detailedSources();
        Stream<TypeReference> fromReturnType = returnType().typesReferenced(TypeReferenceNature.EXPLICIT, detailedSources);
        Stream<TypeReference> fromParameters = parameters().stream().flatMap(ParameterInfo::explicitTypesReferenced);
        Stream<TypeReference> fromTypeParameters = typeParameters().stream()
                .flatMap(typeParameter -> typeParameter.typesReferenced(predicate));
        Stream<TypeReference> fromAnnotations = annotations().stream().flatMap(annotationExpression -> annotationExpression.typesReferenced(predicate));
        Stream<TypeReference> fromExceptionTypes = exceptionTypes()
                .stream().flatMap(pt -> pt.typesReferenced(TypeReferenceNature.EXPLICIT, detailedSources));
        Stream<TypeReference> fromBody = methodBody().typesReferenced(predicate);
        Stream<TypeReference> fromJavaDoc = javaDoc() == null ? Stream.of() : javaDoc().typesReferenced(predicate);
        return Stream.concat(fromReturnType, Stream.concat(fromParameters, Stream.concat(fromAnnotations,
                Stream.concat(fromExceptionTypes, Stream.concat(fromTypeParameters, Stream.concat(fromJavaDoc, fromBody))))));
    }

    @Override
    public boolean complexityGreaterThanCOMPLEXITY_METHOD_WITHOUT_CODE() {
        return false;
    }


    @Override
    public boolean isPostfix() {
        return inspection.get().operatorType() == MethodInspection.OperatorType.POSTFIX;
    }

    @Override
    public boolean isInfix() {
        return inspection.get().operatorType() == MethodInspection.OperatorType.INFIX;
    }

    @Override
    public OverloadedOperator overloadedOperator() {
        return inspection.get().overloadedOperator();
    }

    @Override
    public boolean isIterator() {
        return inspection.get().isIterator();
    }

    @Override
    public ParameterInfo.Passing returnPassing() {
        return inspection.get().returnPassing();
    }

    @Override
    public boolean isAsync() {
        return inspection.get().isAsync();
    }

    @Override
    public boolean isExtension() {
        return inspection.get().isExtension();
    }

    @Override
    public MethodInfo explicitlyImplements() {
        return inspection.get().explicitlyImplements();
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public String simpleName() {
        return name;
    }

    @Override
    public String fullyQualifiedName() {
        return inspection.get().fullyQualifiedName();
    }

    @Override
    public String descriptor() {
        String paramCsv = parameters()
                .stream()
                .map(p -> p.parameterizedType().erasedForFQN().descriptor())
                .collect(Collectors.joining(","));
        return typeInfo.descriptor() + "." + name + "(" + paramCsv + ")";
    }

    @Override
    public TypeInfo typeInfo() {
        return typeInfo;
    }

    @Override
    public boolean isDefault() {
        return methodType.isDefault();
    }

    public boolean isCompactConstructor() {
        return methodType == MethodTypeEnum.COMPACT_CONSTRUCTOR;
    }

    public boolean isSyntheticConstructor() {
        return methodType == MethodTypeEnum.SYNTHETIC_CONSTRUCTOR || methodType == MethodTypeEnum.SYNTHETIC_ARRAY_CONSTRUCTOR;
    }

    @Override
    public boolean isStaticInitializer() {
        return methodType == MethodTypeEnum.STATIC_INITIALIZER;
    }

    @Override
    public boolean isInstanceInitializer() {
        return methodType == MethodTypeEnum.INSTANCE_INITIALIZER;
    }

    @Override
    public boolean isStatic() {
        return methodType.isStatic();
    }

    @Override
    public ParameterizedType returnType() {
        return inspection.get().returnType();
    }

    @Override
    public Set<MethodInfo> topOfOverloadingHierarchy() {
        Set<MethodInfo> overrides = overrides();
        if (overrides.isEmpty()) return Set.of(this);
        return MethodInspectionImpl.inNameOrder(overrides.stream()
                .flatMap(mi -> mi.topOfOverloadingHierarchy().stream())
                .collect(Collectors.toSet()));
    }

    @Override
    public List<ParameterInfo> parameters() {
        return inspection.get().parameters();
    }

    @Override
    public boolean isOverloadOf(MethodInfo methodInfo) {
        return false;
    }

    @Override
    public boolean isOverloadOfJLOEquals() {
        return parameters().size() == 1 && "equals".equals(name);
    }

    @Override
    public Set<MethodInfo> overrides() {
        return inspection.get().overrides();
    }

    @Override
    public boolean allowsInterrupts() {
        return analysis().getOrDefault(PropertyImpl.METHOD_ALLOWS_INTERRUPTS, ValueImpl.BoolImpl.FALSE).isTrue();
    }

    @Override
    public boolean isPublic() {
        return inspection.get().isPublic();
    }

    @Override
    public boolean isPubliclyAccessible() {
        if (!isPublic()) return false;
        return typeInfo.isPublic();
    }

    @Override
    public boolean isSynthetic() {
        return inspection.get().isSynthetic();
    }

    @Override
    public boolean isAbstract() {
        return methodType.isAbstract();
    }

    @Override
    public boolean isNonModifying() {
        return analysis().getOrDefault(PropertyImpl.NON_MODIFYING_METHOD, ValueImpl.BoolImpl.FALSE).isTrue();
    }

    @Override
    public boolean isStructurallyNonModifying() {
        Value.Bool structural = analysis().getOrNull(PropertyImpl.STRUCTURALLY_NON_MODIFYING_METHOD, ValueImpl.BoolImpl.class);
        return structural != null ? structural.isTrue() : isNonModifying();
    }

    @Override
    public boolean isFluent() {
        return analysis().getOrDefault(PropertyImpl.FLUENT_METHOD, ValueImpl.BoolImpl.FALSE).isTrue();
    }

    @Override
    public boolean isIdentity() {
        return analysis().getOrDefault(PropertyImpl.IDENTITY_METHOD, ValueImpl.BoolImpl.FALSE).isTrue();
    }

    @Override
    public Value.CommutableData commutableData() {
        return analysis().getOrDefault(PropertyImpl.COMMUTABLE_METHODS, ValueImpl.CommutableDataImpl.NONE);
    }

    @Override
    public Value.ParameterParSeq getParallelGroups() {
        return analysis().getOrDefault(PropertyImpl.PARALLEL_PARAMETER_GROUPS, ValueImpl.ParameterParSeqImpl.EMPTY);
    }

    @Override
    public Value.FieldValue getSetField() {
        Value.FieldValue own = analysis().getOrNull(PropertyImpl.GET_SET_FIELD, Value.FieldValue.class);
        if (own != null) return own;
        /*
         A library method without a status of its own inherits the one of the method it overrides: ArrayList.get is
         List.get's element getter. The modification analysis writes that copy (ShallowMethodAnalyzer, FROM_OVERRIDE)
         only when it reaches the method, which is after prep; answering it here already means prep reads the same
         status whether or not the analysis has been there. A cold run preps before it, a warm re-analysis after: the
         rewire oracle on fernflower's VBStyleCollection (extends ArrayList), 2026-11-09.
         */
        if (!isConstructor() && typeInfo().compilationUnit().externalLibrary()) {
            for (MethodInfo override : overrides()) {
                Value.FieldValue fv = override.getSetField();
                if (fv.field() != null) return fv;
            }
        }
        return ValueImpl.GetSetValueImpl.EMPTY;
    }

    @Override
    public Value.GetSetEquivalent getSetEquivalents() {
        return analysis().getOrDefault(PropertyImpl.GET_SET_EQUIVALENT, ValueImpl.GetSetEquivalentImpl.EMPTY);
    }

    @Override
    public Value.PostConditions postConditions() {
        return analysis().getOrDefault(PropertyImpl.POST_CONDITIONS_METHOD, ValueImpl.PostConditionsImpl.EMPTY);
    }

    @Override
    public Value.Precondition precondition() {
        return analysis().getOrDefault(PropertyImpl.PRECONDITION_METHOD, ValueImpl.PreconditionImpl.EMPTY);
    }

    @Override
    public List<AnnotationExpression> annotations() {
        return inspection.get().annotations();
    }

    @Override
    public Block methodBody() {
        return inspection.get().methodBody();
    }

    @Override
    public Access access() {
        return inspection.get().access();
    }

    @Override
    public List<TypeParameter> typeParameters() {
        return inspection.get().typeParameters();
    }

    @Override
    public boolean isIgnoreModification() {
        return analysis().getOrDefault(PropertyImpl.IGNORE_MODIFICATION_METHOD, ValueImpl.BoolImpl.FALSE).isTrue();
    }

    @Override
    public Value.IndicesOfEscapes indicesOfEscapesNotInPreOrPostConditions() {
        return analysis().getOrDefault(PropertyImpl.INDICES_OF_ESCAPE_METHOD, ValueImpl.IndicesOfEscapesImpl.EMPTY);
    }

    @Override
    public boolean isSynchronized() {
        return inspection.get().modifiers().stream().anyMatch(MethodModifier::isSynchronized);
    }

    @Override
    public Map<FieldInfo, Boolean> areOwnFieldsReadModified() {
        ValueImpl.FieldBooleanMapImpl value = analysis().getOrNull(PropertyImpl.OWN_FIELDS_READ_MODIFIED_IN_METHOD,
                ValueImpl.FieldBooleanMapImpl.class);
        return value == null ? null : value.map();
    }

    @Override
    public List<ParameterizedType> exceptionTypes() {
        return inspection.get().exceptionTypes();
    }

    @Override
    public boolean isFinal() {
        return inspection.get().modifiers().stream().anyMatch(MethodModifier::isFinal);
    }

    @Override
    public MethodType methodType() {
        return methodType;
    }

    @Override
    public ParameterizedType typeOfParameterHandleVarargs(int index) {
        int formalParams = parameters().size();
        if (index < formalParams - 1 || index < formalParams && !isVarargs()) {
            return parameters().get(index).parameterizedType();
        }
        return parameters().get(formalParams - 1).parameterizedType().copyWithOneFewerArrays();
    }

    @Override
    public boolean noReturnValue() {
        return isVoid() || isConstructor();
    }

    @Override
    public boolean explicitlyEmptyMethod() {
        if (isAbstract() || !methodBody().statements().isEmpty() || isStatic() && isSynthetic()) return false;
        // we know it's empty if we're not in an external library.
        CompilationUnit cu = typeInfo.compilationUnit();
        return cu.sourceSet() != null && !cu.sourceSet().externalLibrary();
    }

    @Override
    public Set<MethodModifier> methodModifiers() {
        return inspection.get().modifiers();
    }

    @Override
    public boolean isFactoryMethod() {
        return isStatic() && returnType().typeInfo() != null
               && returnType().typeInfo().isEnclosedIn(typeInfo);
    }

    @Override
    public boolean isFinalizer() {
        return analysis().getOrDefault(PropertyImpl.FINALIZER_METHOD, ValueImpl.BoolImpl.FALSE).isTrue();
    }

    @Override
    public void rewirePhase3(InfoMap infoMap) {
        Block rewired = methodBody() == null ? null : methodBody().rewire(infoMap);
        MethodInfo rewiredMethod = infoMap.methodInfo(this);
        rewiredMethod.builder()
                .addOverrides(overrides().stream().map(infoMap::methodInfo).toList())
                .setExplicitlyImplements(explicitlyImplements() == null ? null
                        : infoMap.methodInfo(explicitlyImplements()))
                .setMethodBody(rewired).commit();
        // carry the opted-in analysis (see Property.carryOnRewire) onto the rewired method and its parameters,
        // re-pointing every Info/Variable reference through the infoMap. A no-op for properties that opt out
        // (PropertyValueMap.rewire filters them), so this is inert until a property opts in.
        rewiredMethod.analysis().setAll(analysis().rewire(infoMap));
        List<ParameterInfo> oldParameters = parameters();
        List<ParameterInfo> newParameters = rewiredMethod.parameters();
        for (int i = 0; i < oldParameters.size() && i < newParameters.size(); i++) {
            newParameters.get(i).analysis().setAll(oldParameters.get(i).analysis().rewire(infoMap));
        }
    }

    @Override
    public List<MethodInfo> translate(TranslationMap translationMap) {
        List<MethodInfo> direct = translationMap.translateMethodDeclaration(this);
        if (direct.size() != 1 || direct.getFirst() != this) {
            return direct;
        }
        ParameterizedType tReturnType = translationMap.translateType(returnType());
        boolean change = tReturnType != returnType() || !analysis().isEmpty() && translationMap.isClearAnalysis();

        ParameterizedType ownerPt = typeInfo.asSimpleParameterizedType();
        boolean ownerChange = translationMap.translateType(ownerPt) != ownerPt;
        change |= ownerChange;

        if (!change) {
            // first test; we'll have to re-do
            translationMap.methodTranslationInfo(this, true, true);
            List<Statement> tBody = methodBody().translate(translationMap);
            translationMap.methodTranslationInfo(this, false, true);
            change = tBody.size() != 1 || tBody.getFirst() != methodBody();
        }

        List<ParameterizedType> exceptionTypeList = exceptionTypes();
        List<ParameterizedType> newExceptionTypes = exceptionTypeList
                .stream().map(translationMap::translateType).collect(translationMap.toList(exceptionTypeList));
        change |= newExceptionTypes != exceptionTypeList;

        List<ParameterInfo> directVariableChanges = parameters().stream()
                .map(pi -> (ParameterInfo) translationMap.translateVariable(pi))
                .collect(translationMap.toList(parameters()));
        change |= directVariableChanges != parameters();

        List<ParameterizedType> parameterTypes = parameters().stream().map(ParameterInfo::parameterizedType).toList();
        List<ParameterizedType> tTypes = parameterTypes.stream().map(translationMap::translateType)
                .collect(translationMap.toList(parameterTypes));
        change |= parameterTypes != tTypes;

        if (change) {
            MethodInfo methodInfo = copyAllButBodyParametersReturnTypeAnnotationsExceptionTypes(translationMap);
            MethodInfo.Builder builder = methodInfo.builder();


            for (ParameterInfo dvc : directVariableChanges) {
                ParameterInfo original = parameters().get(dvc.index());
                ParameterizedType type = dvc == original ? tTypes.get(dvc.index()) : dvc.parameterizedType();
                ParameterInfo newPi = builder.addParameter(dvc.simpleName(), type);
                newPi.builder()
                        .addAnnotations(dvc.annotations())
                        .setSource(dvc.source())
                        .addComments(dvc.comments())
                        .setVarArgs(dvc.isVarArgs())
                        .setPassing(dvc.passing())
                        .setIsFinal(dvc.isFinal());
                if (!translationMap.isClearAnalysis()) {
                    newPi.analysis().setAll(original.analysis());
                }
            }
            builder.commitParameters();

            TranslationMap tmWithParameters;
            if (parameters().isEmpty()) {
                tmWithParameters = translationMap;
            } else {
                TranslationMap.Builder b = new TranslationMapImpl.Builder()
                        .setClearAnalysis(translationMap.isClearAnalysis())
                        .setDelegate(translationMap);
                for (ParameterInfo pi : builder.parameters()) {
                    b.put(parameters().get(pi.index()), pi);
                }
                tmWithParameters = b.build();
            }
            translationMap.methodTranslationInfo(this, true, false);
            List<Statement> tBody = methodBody().translate(tmWithParameters);
            translationMap.methodTranslationInfo(this, false, false);

            builder.setMethodBody((Block) tBody.getFirst());

            newExceptionTypes.forEach(builder::addExceptionType);
            builder.setReturnType(tReturnType);
            // as the type's: the copy of '@Override public String toString()' was 'public String toString()'.
            // TestTranslateKeepsMethodAnnotations
            builder.addAnnotations(annotations().stream()
                    .map(ae -> (AnnotationExpression) ae.translate(translationMap))
                    .toList());
            builder.commit();
            if (!translationMap.isClearAnalysis()) {
                methodInfo.analysis().setAll(analysis());
            }
            return translationMap.postTranslationHandler(this, List.of(methodInfo));
        }
        return List.of(this);
    }

    private MethodInfo copyAllButBodyParametersReturnTypeAnnotationsExceptionTypes(TranslationMap translationMap) {
        TypeInfo translatedTypeInfo = translationMap == null ? typeInfo
                : translationMap.translateType(typeInfo.asSimpleParameterizedType()).typeInfo();
        MethodInfo methodInfo = new MethodInfoImpl(methodType, name, translatedTypeInfo);
        // the same method with, say, another body; in another type, it is another method
        if (translatedTypeInfo.equals(typeInfo)) methodInfo.setIdentity(identity());
        MethodInfo.Builder builder = methodInfo.builder();
        builder.setAccess(access()).setSource(source()).setSynthetic(isSynthetic())
                .setOverloadedOperator(overloadedOperator()).setIterator(isIterator()).setAsync(isAsync()).setExtension(isExtension())
                .setReturnPassing(returnPassing());
        typeParameters()
                .stream()
                .map(tp0 -> {
                    TypeParameter tp = tp0.withOwnerVariableTypeBounds(methodInfo);
                    if (translationMap != null) {
                        List<ParameterizedType> newTypeBounds = tp.typeBounds().stream()
                                .map(translationMap::translateType)
                                .toList();
                        tp.builder().setTypeBounds(newTypeBounds);
                    }
                    tp.builder().commit();
                    return tp;
                })
                .forEach(builder::addTypeParameter);
        methodModifiers().forEach(builder::addMethodModifier);
        // the copy overrides what the original does: without them, an implementation drops out of its interface
        // method's implementations once its body is rewritten (withMethodBody), as rewirePhase3 already knows
        builder.addOverrides(translationMap == null ? overrides()
                : overrides().stream().map(translationMap::translateMethodInfo).toList());
        builder.setExplicitlyImplements(translationMap == null || explicitlyImplements() == null
                ? explicitlyImplements() : translationMap.translateMethodInfo(explicitlyImplements()));
        return methodInfo;
    }

    @Override
    public MethodInfo withMethodBody(Block newBody) {
        if (newBody == methodBody()) return this;
        TranslationMap tm = new TranslationMapImpl.Builder().put(methodBody(), newBody).build();
        return translate(tm).getFirst();
    }

    @Override
    public MethodInfo withMethodType(MethodType methodType) {
        if (methodType == this.methodType) return this;
        MethodInfoImpl mi = methodType.isConstructor() ? new MethodInfoImpl(typeInfo, methodType)
                : new MethodInfoImpl(methodType, name, typeInfo);
        mi.setIdentity(identity());
        if (inspection.isFinal()) mi.inspection.setFinal(inspection.get());
        else mi.inspection.setVariable(inspection.get());
        mi.analysis().setAll(analysis());
        return mi;
    }

    @Override
    public MethodInfo withSynthetic(boolean synthetic) {
        if (synthetic == isSynthetic()) return this;
        if (inspection.isFinal()) {
            MethodInfoImpl mii = new MethodInfoImpl(methodType, name, typeInfo);
            mii.setIdentity(identity());
            // withSynthetic is no longer on MethodInspection; in this branch the field is final, so the
            // inspection is the committed product, whose withSynthetic returns a fresh copy
            mii.inspection.setFinal(((MethodInspectionImpl) inspection.get()).withSynthetic(synthetic));
            mii.analysis().setAll(analysis());
            return mii;
        }
        ((MethodInspectionImpl.Builder) inspection.get()).setSynthetic(synthetic);
        return this;
    }

    @Override
    public boolean isSyntheticArrayConstructor() {
        return methodType == MethodTypeEnum.SYNTHETIC_ARRAY_CONSTRUCTOR;
    }

    @Override
    public MissingData missingData() {
        return inspection.get().missingData();
    }

    @Override
    public Element rewire(InfoMapView infoMap) {
        throw new UnsupportedOperationException("Must use the infoMap.methodInfo() method");
    }
}
