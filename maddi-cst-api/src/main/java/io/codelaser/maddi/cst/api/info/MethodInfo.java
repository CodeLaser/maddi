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

import io.codelaser.maddi.annotation.Fluent;
import io.codelaser.maddi.annotation.ImmutableContainer;
import io.codelaser.maddi.cst.api.analysis.Value;
import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.statement.Block;
import io.codelaser.maddi.cst.api.translate.TranslationMap;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.util.ParSeq;

/**
 * Represents a method or constructor declaration in the CST.
 * <p>
 * Constructors are identified by the special name {@link #CONSTRUCTOR_NAME}.
 * The kind of callable is further refined by {@link #methodType()}.
 * <p>
 * Methods go through the same two-phase lifecycle as other {@link Info} objects:
 * inspection (structure, modifiers, parameters, body) and analysis (modification,
 * nullability, pre/post-conditions, commutation data).
 */
public interface MethodInfo extends Info {

    /**
     * An identity a client gives this method, for a language that tells methods apart where Java's erased signature does
     * not: two constructors {@code Guard(List<A>)} and {@code Guard(List<B>)}. When it has one, the method is equal
     * exactly to the methods that carry an equal identity, and its hash is the identity's; without one (the default),
     * equality is by name, source set and return type. Set once, before the method is used as a key anywhere: its hash
     * changes with it.
     * <p>
     * ⛔ A front end must give the method the EQUAL identity each time it parses the type: a value (a string, a number, a
     * record of them), never the identity of an object of one parse. After an incremental re-parse, the old method finds
     * the new one by equality; when it does not, the old one stays in use, without an error.
     * <p>
     * For constructors: two methods of one name still cannot have the same erased parameters and return type.
     */
    default Object identity() {
        return null;
    }

    /** @see #identity() */
    default void setIdentity(Object identity) {
        throw new UnsupportedOperationException();
    }

    /** The internal name used for all constructors ({@code "<init>"}). */
    String CONSTRUCTOR_NAME = "<init>";

    /** Returns the checked exception types declared in the {@code throws} clause. */
    List<ParameterizedType> exceptionTypes();

    /**
     * Returns {@code true} if this is a factory method (a static method that returns
     * an instance of its own owning type or a close relative).
     */
    boolean isFactoryMethod();

    /** Returns {@code true} if this is method is a <it>finalizer</it> as defined in the <it>maddi</it> manual.
     * Once a finalizer has been called on a modifiable object, no modifying methods may be called anymore.
     */
    boolean isFinalizer();

    /**
     * Returns {@code true} if this is the synthetic constructor generated for array creation
     * (used internally to model {@code new int[n]} as a constructor call).
     */
    boolean isSyntheticArrayConstructor();

    /** Returns the set of modifiers declared on this method ({@code public}, {@code static}, …). */
    Set<MethodModifier> methodModifiers();

    /**
     * Returns {@code true} if this method does not return a value
     * ({@code void} return type or a constructor).
     */
    boolean noReturnValue();

    /**
     * Returns {@code true} if this method has an explicitly written empty body ({@code {}})
     * as opposed to having no body (abstract) or a body with statements.
     */
    boolean explicitlyEmptyMethod();

    /** Returns {@code true} if this callable is a constructor. */
    boolean isConstructor();

    /** Returns {@code true} if this method is declared {@code final}. */
    boolean isFinal();

    /**
     * Returns {@code true} if this method has the same name and parameter count as a method
     * declared on {@code java.lang.Object} ({@code equals}, {@code hashCode}, {@code toString}, …).
     */
    // FIXME should we rename this to isOverrideOfJLOMethod?
    boolean isOverloadOfJLOMethod();

    /** Returns {@code true} if this method is declared {@code synchronized}. */
    boolean isSynchronized();

    /** Returns the refined kind of this callable (constructor, static initialiser, …). */
    MethodInfo.MethodType methodType();

    /** Returns the outermost enclosing type of the type that owns this method. */
    TypeInfo primaryType();

    /** Returns {@code true} if this is an interface {@code default} method. */
    boolean isDefault();

    /** Returns {@code true} if this method's return type is {@code void}. */
    boolean isVoid();

    /**
     * Returns {@code true} if the method body contains at least one statement
     * (complexity greater than the threshold for a method without code).
     */
    boolean complexityGreaterThanCOMPLEXITY_METHOD_WITHOUT_CODE();

    /** Returns {@code true} if this method has a non-void, non-constructor return type. */
    default boolean hasReturnValue() {
        return !isVoid() && !isConstructor();
    }

    /** Returns {@code true} if this method is declared as a postfix operator. */
    boolean isPostfix();

    /** Returns {@code true} if this method is declared as an infix operator. */
    boolean isInfix();

    /**
     * The operator this method declares, C#'s {@code operator +} or Kotlin's {@code operator fun plus}; null for an
     * ordinary method (CodeLaser/maddi#239). A use of the operator is a call of the method.
     */
    OverloadedOperator overloadedOperator();

    /**
     * An iterator (CodeLaser/maddi#239): its body produces the elements of the sequence it returns with
     * {@code YieldReturnStatement}s, and ends it with {@code YieldBreakStatement} or its end. C#'s method with
     * {@code yield return}; Kotlin's and Python's generators.
     */
    boolean isIterator();

    /**
     * How the method returns its result (CodeLaser/maddi#239): by value, the default; {@link ParameterInfo.Passing#REF},
     * a location the caller reads and writes through, C#'s {@code ref T M()}; {@link ParameterInfo.Passing#IN}, one it
     * only reads, {@code ref readonly T M()}. Never {@code OUT}. A call of a method that returns by reference is an
     * alias of that location, as a ref parameter is of its argument.
     */
    default ParameterInfo.Passing returnPassing() {
        return ParameterInfo.Passing.VALUE;
    }

    /**
     * An asynchronous method (CodeLaser/maddi#239): C#'s {@code async}, Kotlin's {@code suspend}, JavaScript's
     * {@code async}. Its body may contain {@code AwaitExpression}s; its returns give the result of the task it returns.
     */
    boolean isAsync();

    /**
     * An extension method (CodeLaser/maddi#239): C#'s {@code static T M(this R r, ...)}, Kotlin's {@code fun R.m()}. It
     * is static; its first parameter is the receiver, which a call may write before the name, {@code r.M(...)}.
     */
    boolean isExtension();

    /**
     * The one interface member this method implements explicitly (CodeLaser/maddi#239): C#'s
     * {@code object IEnumerator.Current => ...}, {@code void IDisposable.Dispose()}. Reachable only through the
     * interface, so it may share a name and signature with another member of its type, and its name is the
     * implemented member's. Null for any other method, which implements what it overrides ({@link #overrides()}).
     * The implemented member is among {@link #overrides()} too.
     */
    MethodInfo explicitlyImplements();

    /** Returns {@code true} if this method is declared {@code abstract}. */
    boolean isAbstract();

    /** Returns translated copies of this method as described by {@code translationMap}. */
    List<MethodInfo> translate(TranslationMap translationMap);

    /**
     * Phase 3 of the rewiring protocol: copies the method body, rewriting all
     * cross-references through {@code infoMap}.
     */
    void rewirePhase3(InfoMap infoMap);

    /**
     * Returns the declared type of the parameter at the given index, substituting
     * the component type for a varargs parameter when the index exceeds the last declared parameter.
     */
    ParameterizedType typeOfParameterHandleVarargs(int index);

    /**
     * Returns a copy of this method with a different body, leaving all other properties unchanged.
     *
     * @param newBody the replacement body
     */
    MethodInfo withMethodBody(Block newBody);

    /** Returns a copy of this method with a different {@link MethodType}. */
    MethodInfo withMethodType(MethodType methodType);

    /** Returns a copy of this method with the synthetic flag set to the given value. */
    MethodInfo withSynthetic(boolean synthetic);

    /**
     * Classifies the kind of callable represented by a {@link MethodInfo}.
     * Implementations are typically a closed enum of cases.
     */
    interface MethodType {
        /** Returns {@code true} for a compact constructor (Java 16+ records). */
        boolean isCompactConstructor();

        /** Returns {@code true} for a {@code static} method. */
        boolean isStatic();

        /** Returns {@code true} for any constructor (including synthetic and compact ones). */
        boolean isConstructor();

        /** Returns {@code true} for an abstract method. */
        boolean isAbstract();

        /** Returns {@code true} for an interface {@code default} method. */
        boolean isDefault();

        /** Returns {@code true} for a {@code static} initialiser block. */
        boolean isStaticInitializer();

        /**
         * Returns {@code true} for a synthetic constructor generated for anonymous or
         * inner-class capture.
         */
        boolean isSyntheticConstructor();

        /** A value type's copy constructor ({@code Factory.newCopyConstructor}, maddi#239). */
        default boolean isCopyConstructor() {
            return false;
        }
    }

    /**
     * Tracks which parts of a method's resolution data have not yet been populated.
     * Used to detect incomplete inspection or analysis.
     */
    interface MissingData {
        /** Returns {@code true} if this method's body has not been resolved yet. */
        boolean methodBody();

        /** Returns {@code true} if this method's override set has not been resolved yet. */
        boolean overrides();
    }

    /** Returns the simple name of this method, or {@link #CONSTRUCTOR_NAME} for constructors. */
    String name();

    /** Returns {@code true} if this method is declared {@code static}. */
    boolean isStatic();

    /** Returns the declared return type of this method (a {@code void} type for constructors). */
    ParameterizedType returnType();

    /**
     * Returns the set of methods at the root of the override hierarchy that this method
     * ultimately overrides. If this method does not override anything, returns a singleton
     * containing {@code this}.
     */
    // FIXME rename method to topOfOverridingHierarchy
    Set<MethodInfo> topOfOverloadingHierarchy();

    /**
     * Returns {@code true} if this is the single abstract method of a standard functional
     * interface (from {@code java.util.function}, {@code Runnable}, a synthetic SAM type,
     * or any type annotated with {@code @FunctionalInterface}).
     */
    default boolean isSAMOfStandardFunctionalInterface() {
        return this == typeInfo().singleAbstractMethod()
               && ("java.util.function".equals(typeInfo().packageName())
                   || Runnable.class.getCanonicalName().equals(typeInfo().fullyQualifiedName())
                   || typeInfo().isSynthetic()
                   || typeInfo().annotations().stream()
                           .anyMatch(ae -> "java.lang.FunctionalInterface"
                                   .equals(ae.typeInfo().fullyQualifiedName())));
    }

    /** Returns the parameters of this method in declaration order. */
    List<ParameterInfo> parameters();

    /** Returns the type parameters declared on this method, in declaration order. */
    List<TypeParameter> typeParameters();

    /** Returns the body of this method, or an empty block for abstract / interface methods. */
    Block methodBody();

    /**
     * Returns {@code true} if this method overloads (i.e. has the same name and compatible
     * parameter types as) {@code methodInfo}.
     */
    // FIXME check name and implementation!!
    boolean isOverloadOf(MethodInfo methodInfo);

    /**
     * Returns the set of methods in supertypes that this method overrides.
     * Populated during resolution, after inspection.
     */
    Set<MethodInfo> overrides();

    /**
     * Returns {@code true} if the analyzer has determined that this method may cause any of the non-final fields
     * in the current execution to be re-assigned. This is definitely the case when a real interrupt in the
     * thread occurs, but there may be other situations.
     * Trivial methods like Math.max() will not cause an interrupt, but more complex ones like "System.out.println()"
     * will do so.
     * <p>
     * FIXME expand explanation.
     */
    boolean allowsInterrupts();

    /** Returns {@code true} if this method has {@code public} access. */
    boolean isPublic();

    /**
     * Returns {@code true} if this method is accessible from outside its compilation unit,
     * taking nesting and enclosing type access into account.
     */
    boolean isPubliclyAccessible();

    /** Returns {@code true} if this method overloads {@code java.lang.Object.equals(Object)}. */
    // FIXME rename to isOverrideOfJLOEquals
    boolean isOverloadOfJLOEquals();

    /** Returns {@code true} if this is a compact constructor (Java 16+ records). */
    boolean isCompactConstructor();

    /** Returns {@code true} if this is a synthetic constructor generated by the compiler. */
    boolean isSyntheticConstructor();

    /**
     * A value type's copy constructor (maddi#239), {@code T(T other)}, which the CST calls where a language copies a
     * value: a member that is not in the source, which tools showing the source skip.
     */
    default boolean isCopyConstructor() {
        return methodType().isCopyConstructor();
    }

    /** Returns {@code true} if this represents a {@code static} initialiser block. */
    boolean isStaticInitializer();

    /** Returns {@code true} if this represents an instance initialiser block. */
    boolean isInstanceInitializer();

    /** Returns {@code true} if the analyzer determined this method modifies its receiver. */
    default boolean isModifying() {
        return !isNonModifying();
    }

    /**
     * Returns {@code true} if the analyzer determined this method does not modify its receiver
     * or any reachable state.
     */
    boolean isNonModifying();

    /**
     * Returns {@code true} if the analyzer determined this method does not modify its receiver object or the
     * objects in the receiver's accessible content (its fields); it may modify the receiver's hidden content (the
     * elements of a collection). Implied by {@link #isNonModifying()}, the fallback when the structural verdict
     * is absent.
     */
    boolean isStructurallyNonModifying();

    /**
     * Returns {@code true} if this method is fluent (always returns {@code this}),
     * as determined by analysis.
     */
    boolean isFluent();

    /**
     * Returns {@code true} if this method always returns its first argument unchanged,
     * as determined by analysis.
     */
    boolean isIdentity();

    /**
     * Returns {@code true} if modifications made inside this method should be ignored
     * by the analyzer (e.g. logging or assertion helpers).
     */
    boolean isIgnoreModification();

    /** Returns information about which parts of this method's data are still unresolved. */
    MissingData missingData();

    /**
     * Returns a map from each field owned by the enclosing type to a flag indicating
     * whether the field is read ({@code false}) or modified ({@code true}) by this method.
     */
    Map<FieldInfo, Boolean> areOwnFieldsReadModified();

    /**
     * Returns commutation data describing whether calls to this method may be reordered
     * relative to other calls, as determined by analysis.
     */
    Value.CommutableData commutableData();

    /**
     * Returns the parallel-group structure of the parameters, describing which subsets of
     * arguments are interchangeable (order-independent) for the purposes of deduplication.
     */
    Value.ParameterParSeq getParallelGroups();

    /** Returns {@code true} if any parameters belong to a parallel group. */
    default boolean hasParallelGroups() {
        ParSeq<ParameterInfo> parSeq = getParallelGroups().parSeq();
        return parSeq != null && parSeq.containsParallels();
    }

    /**
     * Sorts {@code parameterExpressions} according to the parallel-group structure and
     * natural expression order, for canonical deduplication.
     */
    default List<Expression> sortAccordingToParallelGroupsAndNaturalOrder(List<Expression> parameterExpressions) {
        return getParallelGroups().parSeq().sortParallels(parameterExpressions, Comparator.naturalOrder());
    }

    /**
     * Returns analysis data describing which field this method acts as a getter or setter for,
     * or {@code null} / a default value if it is neither.
     */
    Value.FieldValue getSetField();

    /**
     * Returns analysis data describing equivalent method calls that can replace calls with
     * explicit parameters (e.g. a builder method that sets the same field as a setter).
     */
    Value.GetSetEquivalent getSetEquivalents();

    /** Returns the post-conditions established by this method, as determined by analysis. */
    Value.PostConditions postConditions();

    /** Returns the pre-condition required by this method, as determined by analysis. */
    Value.Precondition precondition();

    /**
     * Returns the set of statement indices for {@code throw} or {@code assert} statements
     * that were not absorbed into a pre- or post-condition by the analyzer.
     */
    Value.IndicesOfEscapes indicesOfEscapesNotInPreOrPostConditions();

    /** Returns the mutable builder for this method (available until inspection is committed). */
    Builder builder();

    /**
     * Returns {@code true} if the analyzer determined this method always returns a non-null value,
     * as a property (derived from annotations or analysis).
     */
    boolean isPropertyNotNull();

    /**
     * The property, indexer or event this method is an accessor of ({@link PropertyInfo}, a declaration, not the
     * analysis' "property" above); null for a method that is none's, as every Java method.
     */
    default PropertyInfo property() {
        return typeInfo().propertyOf(this);
    }

    /** Returns the compilation unit of the owning type. */
    default CompilationUnit compilationUnit() {
        return typeInfo().compilationUnit();
    }

    /** Builder for constructing a {@link MethodInfo} during the inspection phase. */
    /*
    @ImmutableContainer(after = "commit"): a contract, not computed. MethodInfo.builder() hands this builder out before the
    commit, which is @Dependent (#107); the after-mark excuse (TypeIndependentAnalyzerImpl.excused) accepts that only
    when the exposed type is itself eventual. Literally, nothing stops a setter call on an escaped builder after
    commit(); what makes the excuse sound is that the commit detaches the builder: the product copies every
    collection (InspectionImpl copies the annotations since maddi 1a8053014) and EventuallyFinal.setFinal drops the
    builder, so a late mutation cannot reach the committed MethodInfo. Replace with Freezable builders, from which the
    engine computes the mark itself (CodeLaser/maddi-mod#133).
     */
    @ImmutableContainer(after = "commit", hc = true)
    interface Builder extends Info.Builder<Builder> {

        /**
         * Signals that all parameters have been added; after this call the method's
         * fully qualified name can be computed.
         */
        @Fluent
        Builder commitParameters();

        /** Sets the method body. */
        @Fluent
        Builder setMethodBody(Block block);

        /** Adds a modifier to this method ({@code public}, {@code static}, …). */
        @Fluent
        Builder addMethodModifier(MethodModifier methodModifier);

        /**
         * Removes all modifiers: for a scanner that reaches the declaration of a method it built from a compiler
         * symbol, whose flags include the implicit modifiers.
         */
        @Fluent
        Builder clearMethodModifiers();

        /**
         * Adds a parameter with the given name and type and immediately commits it,
         * without returning the parameter's builder.
         */
        @Fluent
        Builder addAndCommitParameter(String name, ParameterizedType type);

        /** Sets the return type of this method. */
        @Fluent
        Builder setReturnType(ParameterizedType returnType);

        /**
         * Adds a named parameter and returns its builder so that further configuration
         * (annotations, modifiers) can be applied before it is committed.
         */
        ParameterInfo addParameter(String name, ParameterizedType type);

        /**
         * Adds an unnamed parameter (Java 21+ unnamed patterns / unnamed variables)
         * and returns its builder.
         */
        ParameterInfo addUnnamedParameter(ParameterizedType type);

        /** Adds a type parameter declared on this method. */
        @Fluent
        Builder addTypeParameter(TypeParameter typeParameter);

        /** Adds a checked exception type to the {@code throws} clause. */
        @Fluent
        Builder addExceptionType(ParameterizedType exceptionType);

        /** Records the set of methods in supertypes that this method overrides. */
        @Fluent
        Builder addOverrides(Collection<MethodInfo> overrides);

        /** Adds an already-built {@link ParameterInfo} directly (used during translation/rewiring). */
        @Fluent
        Builder addParameter(ParameterInfo parameterInfo);

        /** Records which parts of this method's data are still missing / unresolved. */
        @Fluent
        Builder setMissingData(MissingData missingData);

        /** The operator the method declares; null, the default, for none. */
        @Fluent
        Builder setOverloadedOperator(OverloadedOperator overloadedOperator);

        /** An iterator ({@link MethodInfo#isIterator()}); false, the default, otherwise. */
        @Fluent
        Builder setIterator(boolean iterator);

        /** How the method returns ({@link MethodInfo#returnPassing()}); VALUE, the default, otherwise. */
        @Fluent
        Builder setReturnPassing(ParameterInfo.Passing returnPassing);

        /** An asynchronous method ({@link MethodInfo#isAsync()}); false, the default, otherwise. */
        @Fluent
        Builder setAsync(boolean async);

        /** An extension method ({@link MethodInfo#isExtension()}); false, the default, otherwise. */
        @Fluent
        Builder setExtension(boolean extension);

        /** The interface member it implements explicitly ({@link MethodInfo#explicitlyImplements()}); null for none. */
        @Fluent
        Builder setExplicitlyImplements(MethodInfo implemented);

        /** Returns the parameters accumulated in the builder so far. */
        List<ParameterInfo> parameters();

        /** Returns the type parameters accumulated in the builder so far. */
        List<TypeParameter> typeParameters();
    }

    /**
     * Returns {@code true} if the last declared parameter is a varargs parameter
     * ({@code T...}).
     */
    default boolean isVarargs() {
        if (parameters().isEmpty()) return false;
        return parameters().getLast().isVarArgs();
    }

    /** Its own access, narrowed by its type's effective access ({@link Info#effectiveAccess()}). */
    @Override
    default Access effectiveAccess() {
        Access own = access();
        Access owner = typeInfo() == null ? null : typeInfo().effectiveAccess();
        return own == null || owner == null ? own : own.combine(owner);
    }
}
