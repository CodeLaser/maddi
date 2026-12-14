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

package io.codelaser.maddi.cst.api.info;


import java.util.*;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;

import io.codelaser.maddi.annotation.Fluent;
import io.codelaser.maddi.annotation.ImmutableContainer;
import io.codelaser.maddi.cst.api.element.Comment;
import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.element.Source;
import io.codelaser.maddi.cst.api.expression.ConstructorCall;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.statement.LocalTypeDeclaration;
import io.codelaser.maddi.cst.api.translate.TranslationMap;
import io.codelaser.maddi.cst.api.type.NamedType;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.type.TypeNature;
import io.codelaser.maddi.support.Either;

/**
 * Represents a type declaration in the CST: a class, interface, enum, record, or annotation type.
 * <p>
 * A {@code TypeInfo} is either a <em>primary type</em> (top-level, owned by a
 * {@link CompilationUnit}) or an <em>enclosed type</em> (nested, owned by another
 * {@code TypeInfo}). The {@link #compilationUnitOrEnclosingType()} discriminator exposes this.
 * <p>
 * Structural data (members, modifiers, hierarchy) is populated during inspection;
 * analysis properties (immutability, nullability) are added afterwards.
 */
public interface TypeInfo extends NamedType, Info {

    /**
     * An identity a client gives this element. When it has one, it is equal exactly to the elements that carry an equal
     * identity, and its hash is the identity's; without one (the default), equality is by name, as always. Set once,
     * before the element is used as a key anywhere: its hash changes with it.
     */
    default Object identity() {
        return null;
    }

    /** @see #identity() */
    default void setIdentity(Object identity) {
        throw new UnsupportedOperationException();
    }

    /**
     * Returns {@code true} when the type does not need its package to be imported,
     * e.g. because it lives in {@code java.lang}.
     */
    boolean doesNotRequirePackage();

    /** Returns the compilation unit that owns this type, following the enclosing chain if necessary. */
    default CompilationUnit compilationUnit() {
        return compilationUnitOrEnclosingType().isLeft() ? compilationUnitOrEnclosingType().getLeft()
                : compilationUnitOrEnclosingType().getRight().compilationUnit();
    }

    /** Returns {@code true} if this type is an annotation type ({@code @interface}). */
    boolean isAnnotation();

    /** Returns {@code true} if this type is an anonymous class (a lambda, or created with {@code new T() {…}}). */
    boolean isAnonymous();

    /**
     * Returns {@code true} if this type is the same as {@code typeInfo} or is nested inside it
     * at any depth.
     */
    boolean isEnclosedIn(TypeInfo typeInfo);

    /** Returns {@code true} if this type is a JVM primitive ({@code int}, {@code boolean}, …). */
    boolean isPrimitive();

    /** Returns {@code true} if this type is strictly (not equal) nested inside {@code typeInfo}. */
    boolean isStrictlyEnclosedIn(TypeInfo typeInfo);

    /**
     * Returns {@code true} if this type equals {@code typeInfo} or is directly or transitively
     * enclosed in it.
     */
    boolean isEqualToOrInnerClassOf(TypeInfo typeInfo);

    /**
     * The type this type is declared in: a member type's, and a local or an anonymous class's. Null for a primary
     * type. The other side of {@link #compilationUnitOrEnclosingType()}.
     */
    /**
     * The code of this class, or of a type declared in it, uses an instance of a type around it: a {@code This} that
     * denotes one, or the unqualified creation of another inner class. False for a static or top-level type. See
     * {@link EnclosingInstance}.
     */
    default boolean usesEnclosingInstance() {
        return isInnerClass() && !EnclosingInstance.uses(this).isEmpty();
    }

    /** Its own access, narrowed by each enclosing type's ({@link Info#effectiveAccess()}). */
    @Override
    default Access effectiveAccess() {
        Access own = access();
        TypeInfo enclosing = enclosingType();
        if (own == null || enclosing == null) return own;
        Access outer = enclosing.effectiveAccess();
        return outer == null ? own : own.combine(outer);
    }

    default TypeInfo enclosingType() {
        return compilationUnitOrEnclosingType().isRight() ? compilationUnitOrEnclosingType().getRight() : null;
    }

    /**
     * The nearest method whose body this type is declared in: its own {@link #enclosingMethod()}, else that of the
     * nearest {@link #enclosingType()} that has one (a member class of a local class). Null for a type that is in
     * no method body.
     */
    default MethodInfo nearestEnclosingMethod() {
        for (TypeInfo t = this; t != null; t = t.enclosingType()) {
            MethodInfo enclosing = t.enclosingMethod();
            if (enclosing != null) return enclosing;
        }
        return null;
    }

    /** Returns {@code true} if this type is owned directly by a {@link CompilationUnit}. */
    default boolean isPrimaryType() {
        return compilationUnitOrEnclosingType().isLeft();
    }

    /**
     * Returns {@code true} if this is a non-static nested class (an inner class in the Java
     * language sense — it captures a reference to the enclosing instance).
     */
    default boolean isInnerClass() {
        return typeNature().isClass() && compilationUnitOrEnclosingType().isRight() && !isStatic();
    }

    /** Returns {@code true} if this type is declared {@code sealed}. */
    boolean isSealed();

    /** Returns the package name of this type, e.g. {@code "java.util"}. */
    String packageName();

    /**
     * Returns the dot-separated chain of simple names from the primary type down to this one,
     * e.g. {@code "Outer.Inner.Leaf"}.
     */
    String fromPrimaryTypeDownwards();

    /**
     * The <b>binary</b> name: {@code a.b.Outer$Inner}, not {@code a.b.Outer.Inner}.
     * <p>
     * ⭐ This is what {@code Class.forName}, {@code ClassLoader.loadClass} and every other by-name entry point take.
     * The two forms differ only for a NESTED type, so the source form compiles perfectly, reads correctly, and
     * fails at run time. Measured cost of getting it wrong: 8 of Elasticsearch's 166 registered exceptions are
     * nested types.
     * <p>
     * ⚠ Anonymous, lambda and local types have no meaningful binary name here: the JVM numbers them per enclosing
     * class ({@code Outer$1}) while maddi names them after their position in the source. This returns something
     * unique, but not what the class file carries.
     */
    default String binaryName() {
        String pkg = packageName();
        String nested = fromPrimaryTypeDownwards().replace('.', '$');
        return pkg == null || pkg.isEmpty() ? nested : pkg + "." + nested;
    }

    /**
     * Returns a left {@link CompilationUnit} for primary types, or a right {@link TypeInfo}
     * (the direct enclosing type) for nested types.
     */
    Either<CompilationUnit, TypeInfo> compilationUnitOrEnclosingType();

    /**
     * Returns an iterable over {@link #parentClass()} (if present) followed by all
     * {@link #interfacesImplemented()}, for use in hierarchy traversal.
     */
    default Iterable<ParameterizedType> parentAndInterfacesImplemented() {
        Stream<ParameterizedType> stream = Stream.concat(Stream.ofNullable(parentClass()),
                interfacesImplemented().stream());
        return stream::iterator;
    }

    /**
     * Returns the flat set of all supertypes (transitively) excluding {@code java.lang.Object},
     * computed during inspection.
     */
    Set<TypeInfo> superTypesExcludingJavaLangObject();

    /**
     * Per abstract or default method of the interfaces this class declares (and of the interfaces they extend), the
     * method of a superclass that takes its place in this class without overriding it: in
     * {@code class C extends B implements I}, {@code B.d()} for {@code I.d()}, when {@code B} does not implement
     * {@code I} itself. The link is a fact of {@code C}, not of either method, so {@link MethodInfo#overrides()} does
     * not have it: {@code B.d()} overrides nothing. The superclass's method may be abstract; then both leave the same
     * method to the subclasses. An interface's default method is replaced as an abstract one is implemented: the
     * class's method is the one that runs.
     * <p>
     * Not the interface methods this class overrides itself, nor those of the interfaces its superclasses declare
     * (ask them). Empty for an interface. The signatures are compared as members of this class, by erasure; see
     * {@link InheritedImplementations}. Computed on each call, from this type and its supertypes as they are
     * inspected at that moment: call it once the types are resolved.
     */
    default Map<MethodInfo, MethodInfo> inheritedImplementations() {
        return InheritedImplementations.of(this);
    }

    /** Returns the set of modifiers declared on this type ({@code public}, {@code final}, …). */
    Set<TypeModifier> typeModifiers();

    /** Returns the type parameters declared on this type, in declaration order. */
    List<TypeParameter> typeParameters();

    /** Returns any comments that trail the last member in the type body. */
    List<Comment> trailingComments();

    /**
     * Finds the unique method with the given name and parameter count.
     *
     * @throws NoSuchElementException if there is no match or more than one match
     */
    MethodInfo findUniqueMethod(String methodName, int numParams);

    /**
     * Finds the unique method with the given name and parameter count, using the comma-separated
     * FQN list supplied by {@code paramFqnCsv} to disambiguate when multiple overloads exist.
     * <p>
     * ⚠ Unlike {@link #findUniqueMethod(String, int)} this variant <b>answers {@code null}</b> when the type
     * has no such method. Its caller is a class-file load, whose next step is to create what is missing; a
     * throw there turns "not loaded yet" into a dropped compilation unit.
     *
     * @return the method, or {@code null} when the type declares none with that name and parameter list
     */
    MethodInfo findUniqueMethod(String methodName, int numParams, Supplier<String> paramFqnCsv);

    /** Returns {@code true} if the internal method lookup map has been built for this type. */
    boolean hasMethodMap();

    /**
     * Finds the constructor with the given number of parameters.
     *
     * @throws NoSuchElementException if there is no match or more than one match
     */
    MethodInfo findConstructor(int i);

    /**
     * Finds the constructor whose first parameter has the given type.
     *
     * @throws NoSuchElementException if there is no match or more than one match
     */
    MethodInfo findConstructor(TypeInfo typeOfFirstParameter);

    /**
     * Finds the directly enclosed subtype with the given simple name.
     *
     * @throws NoSuchElementException if not found
     */
    TypeInfo findSubType(String simpleName);

    /**
     * Finds the directly enclosed subtype with the given simple name.
     *
     * @param complain if {@code true}, throws if not found; otherwise returns {@code null}
     * @throws NoSuchElementException if not found and asked to complain
     */
    TypeInfo findSubType(String simpleName, boolean complain);

    /**
     * Returns the field with the given name.
     *
     * @param complain if {@code true}, throws if not found; otherwise returns {@code null}
     * @throws NoSuchElementException if not found and asked to complain
     */
    FieldInfo getFieldByName(String name, boolean complain);

    /**
     * Finds the unique method with the given name whose first parameter has the given type.
     *
     * @throws NoSuchElementException if there is no match or more than one match
     */
    MethodInfo findUniqueMethod(String name, TypeInfo typeInfoOfFirstParameter);

    /**
     * Returns the superclass of this type, or {@code null} if this type is {@code java.lang.Object}.
     */
    ParameterizedType parentClass();

    /** Returns the interfaces directly implemented or extended by this type, in declaration order. */
    List<ParameterizedType> interfacesImplemented();

    /** Returns all non-constructor methods declared directly on this type. */
    default List<MethodInfo> methods() {
        return methodStream().toList();
    }

    /**
     * Streams all non-constructor methods declared on this type and every enclosed subtype,
     * depth-first.
     */
    Stream<MethodInfo> recursiveMethodStream();

    /** Returns {@code true} if this type is a JVM primitive other than {@code void}. */
    boolean isPrimitiveExcludingVoid();

    /**
     * One of the unsigned integer primitives (CodeLaser/maddi#239), which only a front end of a language that has them
     * creates: never Java's or Kotlin's. A primitive ({@link #isPrimitiveExcludingVoid()}); its box is
     * {@link #isUnsignedBox()}.
     */
    default boolean isUnsigned() {
        return false;
    }

    /**
     * The box of an unsigned integer ({@link #isUnsigned()}): what a type argument or a nullable use of one is, as
     * {@code Integer} is {@code int}'s. Boxed ({@link #isBoxedExcludingVoid()}), and as unreachable from Java.
     */
    default boolean isUnsignedBox() {
        return false;
    }

    /**
     * C#'s {@code decimal} (CodeLaser/maddi#239): a 128-bit decimal floating point primitive, which only a front end
     * of a language that has it creates. A primitive ({@link #isPrimitiveExcludingVoid()}); its box is
     * {@link #isDecimalBox()}.
     */
    default boolean isDecimal() {
        return false;
    }

    /** The box of {@code decimal} ({@link #isDecimal()}): a type argument's, a nullable use's, as unreachable. */
    default boolean isDecimalBox() {
        return false;
    }

    /** Returns {@code true} if this type is {@code java.io.Serializable}. */
    boolean isJavaIoSerializable();

    /** Returns {@code true} if this type is {@code java.lang.Object}. */
    boolean isJavaLangObject();

    /**
     * Returns the single abstract method of this functional interface,
     * or {@code null} if this type is not a functional interface.
     */
    MethodInfo singleAbstractMethod();

    /** Returns {@code true} if this type represents a numeric primitive or boxed numeric. */
    boolean isNumeric();

    /** Returns {@code true} if this type is a boxed numeric type (excluding {@code Void}). */
    boolean isBoxedExcludingVoid();

    /** Returns {@code true} if this type is annotated with {@code @FunctionalInterface} or is structurally a SAM type. */
    boolean isFunctionalInterface();

    /** Returns {@code true} if this type is {@code java.lang.String}. */
    boolean isJavaLangString();

    /** Returns {@code true} if this type is {@code java.lang.Class}. */
    boolean isJavaLangClass();

    /** Returns {@code true} if this type is the {@code void} primitive. */
    boolean isVoid();

    /** Returns {@code true} if this type is {@code java.lang.Void}. */
    boolean isJavaLangVoid();

    /** Returns {@code true} if this type is {@code java.lang.Boolean}. */
    boolean isBoxedBoolean();

    /** Returns the types directly enclosed in this type's body. */
    List<TypeInfo> subTypes();

    /** Returns {@code true} if this type has {@code private} access. */
    boolean isPrivate();

    /** Returns {@code true} if this type is declared {@code abstract}. */
    boolean isAbstract();

    /** Returns {@code true} if this type is the {@code char} primitive. */
    boolean isCharacter();

    /** Returns {@code true} if this type is {@code java.lang.Long}. */
    boolean isBoxedLong();

    /** Returns {@code true} if this type is the {@code int} primitive or {@code java.lang.Integer}. */
    boolean isInteger();

    /** Returns {@code true} if this type is {@code java.lang.Short}. */
    boolean isBoxedShort();

    /** Returns {@code true} if this type is {@code java.lang.Byte}. */
    boolean isBoxedByte();

    /** Returns {@code true} if this type is {@code java.lang.Double}. */
    boolean isBoxedDouble();

    /** Returns {@code true} if this type is {@code java.lang.Float}. */
    boolean isBoxedFloat();

    /** Streams the non-constructor methods declared directly on this type. */
    Stream<MethodInfo> methodStream();

    /** Returns the constructors declared directly on this type, in declaration order. */
    List<MethodInfo> constructors();

    /** Returns the fields declared directly on this type, in declaration order. */
    List<FieldInfo> fields();

    /**
     * The properties, indexers and events declared directly on this type ({@link PropertyInfo}), in declaration
     * order; empty for Java, which has none.
     */
    List<PropertyInfo> properties();

    /** The property {@code accessor} is an accessor of, among this type's; null when it is none's. */
    default PropertyInfo propertyOf(MethodInfo accessor) {
        for (PropertyInfo p : properties()) {
            if (p.roleOf(accessor) != null) return p;
        }
        return null;
    }

    /** Returns {@code true} if this type is declared {@code static} (applies to nested types). */
    boolean isStatic();

    /** Returns {@code true} if this type is an interface. */
    boolean isInterface();

    /** Returns the outermost enclosing type, or {@code this} if already a primary type. */
    TypeInfo primaryType();

    /** Returns {@code true} if this type is the {@code boolean} primitive. */
    boolean isBoolean();

    /** Returns {@code true} if this type is the {@code int} primitive. */
    boolean isInt();

    /** Returns {@code true} if this type is the {@code long} primitive. */
    boolean isLong();

    /** Returns {@code true} if this type is the {@code short} primitive. */
    boolean isShort();

    /** Returns {@code true} if this type is the {@code byte} primitive. */
    boolean isByte();

    /** Returns {@code true} if this type is the {@code float} primitive. */
    boolean isFloat();

    /** Returns {@code true} if this type is the {@code double} primitive. */
    boolean isDouble();

    /** Returns {@code true} if this type is the {@code char} primitive. */
    boolean isChar();

    /** Returns {@code true} if this type has {@code public} access. */
    boolean isPublic();

    /**
     * Returns {@code true} if this type is accessible from outside its compilation unit,
     * taking nesting into account.
     */
    boolean isPubliclyAccessible();

    /**
     * Registers a callback that will be invoked the first time this type's inspection data
     * is needed but has not yet been populated (on-demand / lazy inspection).
     */
    void setOnDemandInspection(Consumer<TypeInfo> inspector);

    /** Returns {@code true} if an on-demand inspection callback has been registered. */
    boolean haveOnDemandInspection();

    /** Returns the mutable builder for this type (available until inspection is committed). */
    Builder builder();

    /** Returns the nature of this type ({@code class}, {@code interface}, {@code enum}, …). */
    TypeNature typeNature();

    /**
     * A value type whose every variable holds a value from the start, its zero instance, all fields at their
     * defaults (CodeLaser/maddi#239): C#'s struct, {@code default(T)}; Java's null-restricted value class, once its
     * draft arrives. False for any other type, a Java value class among them: its variables start {@code null}.
     */
    boolean hasZeroInstance();

    /**
     * A value type whose instances live only on the stack (CodeLaser/maddi#239): C#'s {@code ref struct}. None
     * escapes its method: no field of a heap object holds one, nor does a lambda capture one, nor is one boxed, so it
     * may hold a reference into the stack ({@code Span<T>}). False for any other type.
     */
    default boolean isStackOnly() {
        return false;
    }

    /**
     * The element count of an inline array (CodeLaser/maddi#239), required to represent C#'s
     * {@code [InlineArray(N)] struct S { E e0; }}: a value type of N elements of the type of its single instance
     * field, stored in the value itself. An element is an element of the struct's variable, as of an array
     * ({@code DependentVariable}, {@code s[i]}): writing it writes the variable that holds the value, not an object
     * the variable refers to, and a copy of the value copies every element. 0, the default, for any other type.
     */
    default int inlineArrayLength() {
        return 0;
    }

    /** Returns the number of anonymous class declarations inside this type's body. */
    int anonymousTypes();

    /**
     * Returns {@code true} if the type's supertype hierarchy has not yet been resolved.
     * Only valid before inspection is committed.
     */
    default boolean hierarchyNotYetDone() {
        return !hasBeenInspected() && builder().hierarchyNotYetDone();
    }

    /**
     * Returns the list of types that are permitted to extend this sealed type,
     * as declared in the {@code permits} clause.
     */
    List<TypeInfo> permittedWhenSealed();

    /** Returns {@code true} if this type is declared {@code final}. */
    boolean isFinal();

    /** Returns {@code true} if this type is declared {@code non-sealed}. */
    boolean isNonSealed();

    /** Builder for constructing a {@link TypeInfo} during the inspection phase. */
    /*
    @ImmutableContainer(after = "commit"): a contract, not computed. TypeInfo.builder() hands this builder out before the
    commit, which is @Dependent (#107); the after-mark excuse (TypeIndependentAnalyzerImpl.excused) accepts that only
    when the exposed type is itself eventual. Literally, nothing stops a setter call on an escaped builder after
    commit(); what makes the excuse sound is that the commit detaches the builder: the product copies every
    collection (InspectionImpl copies the annotations since maddi 1a8053014) and EventuallyFinal.setFinal drops the
    builder, so a late mutation cannot reach the committed TypeInfo. Replace with Freezable builders, from which the
    engine computes the mark itself (CodeLaser/maddi-mod#133).
     */
    @ImmutableContainer(after = "commit", hc = true)
    interface Builder extends Info.Builder<Builder> {
        /** Adds a type that is permitted to extend this sealed type. */
        Builder addPermittedType(TypeInfo typeInfo);

        /** Appends trailing comments (those after the last member in the body). */
        @Fluent
        Builder addTrailingComments(List<Comment> comments);

        /**
         * Removes all annotations accumulated so far. The counterpart of {@link #clearInterfacesImplemented()},
         * and needed for the same reason: {@code addAnnotation} appends, so a second writer duplicates the list.
         * Unlike the interface list there is no distinctness assert on annotations, which is what made the
         * duplication silent — see {@code ScanCompilationUnit#continueType}.
         */
        void clearAnnotations();

        /** Removes all interfaces from the implemented-interfaces list. */
        void clearInterfacesImplemented();

        /** Returns the constructors accumulated in the builder so far. */
        List<MethodInfo> constructors();

        /** Returns the fields accumulated in the builder so far. */
        List<FieldInfo> fields();

        /** Returns the properties accumulated in the builder so far. */
        List<PropertyInfo> properties();

        List<TypeInfo> subTypes();

        /**
         * Returns the current anonymous-type counter and increments it.
         * Used to generate stable names for anonymous classes.
         */
        int getAndIncrementAnonymousTypes();

        /** Returns {@code true} if the type being built is abstract. */
        boolean isAbstract();

        /** Returns the non-constructor methods accumulated in the builder so far. */
        List<MethodInfo> methods();

        /** Sets the running count of anonymous types (used when restoring a previously counted state). */
        @Fluent
        Builder setAnonymousTypes(int anonymousTypes);

        /** Records the method that syntactically encloses this type (for local and anonymous classes). */
        @Fluent
        Builder setEnclosingMethod(MethodInfo methodInfo);

        /** Adds a directly enclosed subtype. */
        @Fluent
        Builder addSubType(TypeInfo subType);

        /** Adds a modifier (e.g. {@code public}, {@code final}) to this type. */
        @Fluent
        Builder addTypeModifier(TypeModifier typeModifier);

        /** Adds a non-constructor method to this type. */
        @Fluent
        Builder addMethod(MethodInfo methodInfo);

        /** Adds a field to this type. */
        @Fluent
        Builder addField(FieldInfo field);

        /** Adds a property, an indexer or an event, whose accessors (and backing field) are this type's already. */
        @Fluent
        Builder addProperty(PropertyInfo property);

        /** Adds a constructor to this type. */
        @Fluent
        Builder addConstructor(MethodInfo constructor);

        /** Sets the nature ({@code class}, {@code interface}, {@code enum}, …) of this type. */
        @Fluent
        Builder setTypeNature(TypeNature typeNature);

        /** Sets the superclass (the {@code extends} clause when explicit, the root of the object hierarchy otherwise). */
        @Fluent
        Builder setParentClass(ParameterizedType parentClass);

        /** Adds an interface to the {@code implements} or {@code extends} list. */
        @Fluent
        Builder addInterfaceImplemented(ParameterizedType interfaceImplemented);

        /** Adds or replaces a type parameter at the position given by its index. */
        @Fluent
        Builder addOrSetTypeParameter(TypeParameter typeParameter);

        /** Records the pre-resolved single abstract method for a functional interface. */
        @Fluent
        Builder setSingleAbstractMethod(MethodInfo singleAbstractMethod);

        /** Returns the source position recorded in the builder. */
        Source source();

        /** Returns the type nature set so far in the builder. */
        TypeNature typeNature();

        /** A value type with a zero instance ({@link TypeInfo#hasZeroInstance()}); false, the default, otherwise. */
        @Fluent
        Builder setZeroInstance(boolean zeroInstance);

        /** A value type that lives only on the stack ({@link TypeInfo#isStackOnly()}); false, the default, otherwise. */
        @Fluent
        Builder setStackOnly(boolean stackOnly);

        /** An inline array's element count ({@link TypeInfo#inlineArrayLength()}); 0, the default, otherwise. */
        @Fluent
        Builder setInlineArrayLength(int inlineArrayLength);

        /**
         * Returns {@code true} if the supertype hierarchy has not yet been resolved
         * ({@link #hierarchyIsDone()} has not been called).
         */
        boolean hierarchyNotYetDone();

        /** Marks the supertype hierarchy as fully resolved. */
        @Fluent
        Builder hierarchyIsDone();

        /**
         * Commits all methods (constructors and non-constructors) to their final immutable state
         * without fully committing the type itself.
         * Used when the method bodies are available but the type is not yet complete.
         */
        @Fluent
        Builder commitMethods();
    }

    /**
     * Returns {@code true} if the analyzer has determined this type is at least
     * immutable with hidden content.
     */
    boolean isAtLeastImmutableHC();

    /**
     * Renders this type to an {@link OutputBuilder}.
     *
     * @param doTypeDeclaration if {@code true}, emits the full declaration (header + body);
     *                          if {@code false}, emits only the type name
     */
    OutputBuilder print(Qualification qualification, boolean doTypeDeclaration);

    /** Streams this type and every subtype recursively, depth-first. */
    default Stream<TypeInfo> recursiveSubTypeStream() {
        return Stream.concat(Stream.of(this), subTypes().stream().flatMap(TypeInfo::recursiveSubTypeStream));
    }

    /**
     * The anonymous classes ({@code new T() { … }}, an enum constant with a body) and the local classes declared
     * in this type's own code: its method and constructor bodies and its field initializers, lambdas included. Not
     * those of its member types, nor those nested inside another anonymous or local class (they are that class's).
     * In source order when the declarations have sources. They are not in {@link #subTypes()}; see
     * {@link #recursiveSubTypeStreamIncludingLocal()} to descend into them (CodeLaser/maddi#126).
     */
    default Stream<TypeInfo> localTypeStream() {
        List<TypeInfo> found = new ArrayList<>();
        Predicate<Element> collect = e -> {
            if (e instanceof ConstructorCall cc && cc.anonymousClass() != null) found.add(cc.anonymousClass());
            if (e instanceof LocalTypeDeclaration ltd && ltd.typeInfo() != null) found.add(ltd.typeInfo());
            return true; // the visit itself does not enter an anonymous or local class's body
        };
        for (FieldInfo fieldInfo : fields()) {
            if (fieldInfo.initializer() != null) fieldInfo.initializer().visit(collect);
        }
        constructorAndMethodStream().filter(mi -> mi.methodBody() != null)
                .forEach(mi -> mi.methodBody().visit(collect));
        Comparator<TypeInfo> bySource = Comparator.comparingInt((TypeInfo ti) -> ti.source().beginLine())
                .thenComparingInt(ti -> ti.source().beginPos());
        return found.stream().allMatch(ti -> ti.source() != null && ti.source().beginLine() > 0)
                ? found.stream().distinct().sorted(bySource) : found.stream().distinct();
    }

    /**
     * As {@link #recursiveSubTypeStream()}, and descending into the anonymous and local classes of every type it
     * meets ({@link #localTypeStream()}): all the code of a compilation unit (CodeLaser/maddi#126).
     */
    default Stream<TypeInfo> recursiveSubTypeStreamIncludingLocal() {
        return Stream.concat(Stream.of(this), Stream.concat(subTypes().stream(), localTypeStream())
                .flatMap(TypeInfo::recursiveSubTypeStreamIncludingLocal));
    }

    /** Streams this type followed by every type in its supertype hierarchy, depth-first. */
    default Stream<TypeInfo> meAndMyRecursiveSuperTypeStream() {
        return Stream.concat(Stream.of(typeInfo()), typeInfo().recursiveSuperTypeStream());
    }

    /**
     * Streams all supertypes of this type (enclosing types for inner classes, parent class,
     * and interfaces), recursively, depth-first.
     */
    default Stream<TypeInfo> recursiveSuperTypeStream() {
        Stream<TypeInfo> s1;
        if (compilationUnitOrEnclosingType().isRight() && !isStatic()) {
            TypeInfo right = compilationUnitOrEnclosingType().getRight();
            s1 = Stream.concat(Stream.of(right), right.recursiveSuperTypeStream());
        } else {
            s1 = Stream.of();
        }
        Stream<TypeInfo> s2;
        if (parentClass() != null) {
            TypeInfo parent = parentClass().bestTypeInfo();
            s2 = Stream.concat(Stream.of(parent), parent.recursiveSuperTypeStream());
        } else {
            s2 = Stream.of();
        }
        Stream<TypeInfo> s3 = interfacesImplemented().stream().map(ParameterizedType::bestTypeInfo)
                .filter(Objects::nonNull)
                .flatMap(ti -> Stream.concat(Stream.of(ti), ti.recursiveSuperTypeStream()));
        return Stream.concat(s1, Stream.concat(s2, s3));
    }

    /** Streams the type hierarchy (parent class and interfaces, recursively) excluding {@code java.lang.Object}. */
    default Stream<TypeInfo> typeHierarchyExcludingJLOStream() {
        Stream<TypeInfo> s2;
        if (parentClass() != null && !parentClass().typeInfo().isJavaLangObject()) {
            TypeInfo parent = parentClass().typeInfo();
            s2 = Stream.concat(Stream.of(parent), parent.typeHierarchyExcludingJLOStream());
        } else {
            s2 = Stream.of();
        }
        Stream<TypeInfo> s3 = interfacesImplemented().stream().map(ParameterizedType::bestTypeInfo)
                .filter(Objects::nonNull)
                .flatMap(ti -> Stream.concat(Stream.of(ti), ti.typeHierarchyExcludingJLOStream()));
        return Stream.concat(s2, s3);
    }

    /**
     * Streams this type followed by each enclosing type, from innermost to outermost.
     * Only non-static nested types contribute their enclosing type to the chain.
     */
    default Stream<TypeInfo> enclosingTypeStream() {
        Stream<TypeInfo> enclosingStream;
        if (compilationUnitOrEnclosingType().isRight()) {
            TypeInfo right = compilationUnitOrEnclosingType().getRight();
            enclosingStream = right.enclosingTypeStream();
        } else {
            enclosingStream = Stream.of();
        }
        return Stream.concat(Stream.of(this), enclosingStream);
    }

    /** Streams all constructors followed by all non-constructor methods declared on this type. */
    default Stream<MethodInfo> constructorAndMethodStream() {
        return Stream.concat(constructors().stream(), methodStream());
    }

    /** Returns an iterable over all constructors and non-constructor methods declared on this type. */
    default Iterable<MethodInfo> constructorsAndMethods() {
        return () -> constructorAndMethodStream().iterator();
    }

    /**
     * Returns {@code true} if this type can be subclassed — i.e. it is a non-final,
     * non-sealed class or an interface.
     */
    boolean isExtensible();

    /**
     * Returns the method whose body syntactically contains this type declaration,
     * or {@code null} if this type is not local or anonymous.
     */
    MethodInfo enclosingMethod();

    /**
     * Walks up the chain of anonymous/local types to find the first non-anonymous owning type.
     * For a non-anonymous type this simply returns {@code this}.
     */
    default TypeInfo owningTypeStartFromAnonymous() {
        if (enclosingMethod() != null) return enclosingMethod().typeInfo().owningTypeStartFromAnonymous();
        return this;
    }

    /**
     * Phase 0 of the rewiring protocol: creates a fresh {@code TypeInfo} shell (and shells for
     * all directly enclosed subtypes) registered in {@code infoMap}, with the new enclosing type
     * set to {@code newEnclosingType}.
     *
     * @see InfoMap
     */
    TypeInfo rewirePhase0(InfoMap infoMap, TypeInfo newEnclosingType);

    /**
     * Phase 1 of the rewiring protocol: copies type parameters, modifiers, and the inspection
     * skeleton (without member bodies) into the rewired shell.
     */
    TypeInfo rewirePhase1(InfoMap infoMap);

    /**
     * Phase 2 of the rewiring protocol: copies constructors, methods, and fields (their
     * signatures, without bodies) into the rewired shell.
     */
    void rewirePhase2(InfoMap infoMap);

    /**
     * Phase 3 of the rewiring protocol: copies expressions and statement bodies, rewriting all
     * cross-references through {@code infoMap}.
     */
    void rewirePhase3(InfoMap infoMap);

    /** Returns a singleton list containing {@code this} (types are never dropped by translation). */
    default List<TypeInfo> translate(TranslationMap translationMap) {
        return List.of(this);
    }

    /**
     * Streams this type followed by each enclosing non-static type, from innermost outward,
     * stopping once a static type is reached.
     */
    default Stream<TypeInfo> innerClassEnclosingStream() {
        if (!isStatic()) {
            assert compilationUnitOrEnclosingType().isRight();
            return Stream.concat(Stream.of(this),
                    compilationUnitOrEnclosingType().getRight().innerClassEnclosingStream());
        }
        return Stream.of(this);
    }

    /**
     * Returns {@code true} if this type is the same as {@code ancestor} or extends it
     * (following the parent-class chain only, not interfaces).
     */
    default boolean isDescendantOf(TypeInfo ancestor) {
        if (equals(ancestor)) return true;
        if (parentClass() == null) return false;
        return parentClass().typeInfo().isDescendantOf(ancestor);
    }

    /**
     * Returns {@code true} if this type does not have an explicit {@code extends} clause.
     * Always {@code true} for non-class types (interfaces, enums, records).
     */
    boolean hasImplicitParent();

    /**
     * Returns {@code true} if this type equals {@code typeInfo} or appears anywhere
     * in {@code typeInfo}'s type hierarchy (excluding {@code java.lang.Object}).
     */
    default boolean inHierarchyOf(TypeInfo typeInfo) {
        return equals(typeInfo) || typeInfo.typeHierarchyExcludingJLOStream().anyMatch(this::equals);
    }
}
