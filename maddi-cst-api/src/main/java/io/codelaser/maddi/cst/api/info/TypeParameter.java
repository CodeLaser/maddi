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

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import io.codelaser.maddi.annotation.Fluent;
import io.codelaser.maddi.annotation.Independent;
import io.codelaser.maddi.annotation.NotNull;
import io.codelaser.maddi.cst.api.element.DetailedSources;
import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.type.NamedType;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.support.Either;

/**
 * Represents a type parameter declaration, such as {@code T} in {@code class Box<T>}
 * or {@code E extends Comparable<E>} in a method signature.
 * <p>
 * A type parameter is owned by either a {@link TypeInfo} or a {@link MethodInfo}
 * (see {@link #getOwner()}), and is identified by its zero-based index within the
 * owner's type-parameter list ({@link #getIndex()}).
 * <p>
 * Upper bounds are represented as {@link ParameterizedType} values in
 * {@link #typeBounds()}; an absent bound corresponds to an implicit
 * {@code extends java.lang.Object}.
 */
public interface TypeParameter extends NamedType, Info {

    /**
     * Returns {@code true} once the type bounds have been resolved and set.
     * Type bounds may be set after the initial inspection commit if the bound types
     * are discovered during hierarchy resolution.
     */
    default boolean typeBoundsAreSet() {
        return typeBoundsAreSet(new HashSet<>());
    }

    /**
     * Returns {@code true} once this parameter's bounds, and those of every type parameter reachable
     * from them, have been set.
     *
     * @param visited recursion protection. F-bounded type parameters make the bound graph cyclic
     *                ({@code X extends C<X>}, or mutually, {@code A extends C<B>, B extends D<A>}); a type
     *                parameter already on the stack contributes no new information and is treated as set.
     *                The receiver enters the set as a lookup KEY (hidden content), never as mutable state
     *                to link -- the {@code @Independent(hc = true)} contract, the
     *                {@link io.codelaser.maddi.cst.api.expression.Expression#translate} precedent.
     */
    boolean typeBoundsAreSet(@Independent(hc = true) Set<TypeParameter> visited);

    /** Returns the zero-based index of this type parameter within the owner's declaration. */
    int getIndex();

    /**
     * Declaration-site variance of this type parameter. Always {@link Variance#INVARIANT} for languages
     * without declaration-site variance (Java); Kotlin's {@code out T}/{@code in T} produce
     * {@link Variance#COVARIANT}/{@link Variance#CONTRAVARIANT}. Default keeps alternative
     * implementations source-compatible.
     */
    default Variance variance() {
        return Variance.INVARIANT;
    }

    /**
     * A constraint on the type argument that no bound expresses (maddi#239): C#'s {@code where T : class},
     * {@code struct}, {@code new()}, {@code notnull}, {@code unmanaged}. Java has none.
     */
    enum Constraint {
        /** {@code class}: the argument is a reference type. */
        REFERENCE_TYPE,
        /** {@code struct}: the argument is a non-nullable value type. */
        VALUE_TYPE,
        /** {@code new()}: the argument has an accessible constructor without parameters, so {@code new T()}. */
        CONSTRUCTOR,
        /** {@code notnull}: the argument is a non-nullable type. */
        NOT_NULL,
        /** {@code unmanaged}: the argument is a value type without references. */
        UNMANAGED,
        /**
         * {@code allows ref struct}: the argument may also be a ref struct, which lives on the stack only (C# 13); not a
         * restriction but a permission, which a caller's type parameter needs to be passed on to this one.
         */
        ALLOWS_REF_STRUCT
    }

    /** The constraints of this type parameter beyond its bounds; empty for Java. */
    default Set<Constraint> constraints() {
        return Set.of();
    }

    /**
     * Returns a left {@link TypeInfo} when this parameter is declared on a type,
     * or a right {@link MethodInfo} when it is declared on a method.
     */
    Either<TypeInfo, MethodInfo> getOwner();

    /**
     * Returns {@code true} if this type parameter is declared on a method
     * (i.e. {@link #getOwner()} is a right value).
     */
    default boolean isMethodTypeParameter() {
        return getOwner().isRight();
    }

    /**
     * Returns the upper bounds of this type parameter, in declaration order.
     * For a parameter declared as {@code T extends A & B}, this returns {@code [A, B]}.
     * Returns an empty list when there are no explicit bounds (implicit {@code Object} bound).
     */
    List<ParameterizedType> typeBounds();

    /**
     * Renders this type parameter to an {@link OutputBuilder}.
     *
     * @param printExtends if {@code true}, includes the {@code extends} clause with type bounds
     */
    @NotNull
    OutputBuilder print(Qualification qualification, boolean printExtends);

    /**
     * Returns a string representation that includes the type bounds,
     * e.g. {@code "T extends Comparable<T>"}.
     */
    String toStringWithTypeBounds();

    /**
     * Returns the outermost enclosing type: the primary type of the owning type or method.
     */
    default TypeInfo primaryType() {
        return getOwner().isLeft() ? getOwner().getLeft().primaryType() : getOwner().getRight().primaryType();
    }

    /** Returns the mutable builder for this type parameter (available until inspection is committed). */
    Builder builder();

    /**
     * Returns a copy of this type parameter with the same index and name but a new owning method,
     * and with the type bounds expressed in terms of the new owner's context.
     */
    TypeParameter withOwnerVariableTypeBounds(MethodInfo methodInfo);

    /**
     * Returns a copy of this type parameter with the same index and name but a new owning type,
     * and with the type bounds expressed in terms of the new owner's context.
     */
    TypeParameter withOwnerVariableTypeBounds(TypeInfo typeInfo);

    /**
     * Streams the type references made by this type parameter's bounds, filtered and annotated
     * according to {@code typeReferenceNature}. The {@code visited} set guards against cycles
     * when bounds are self-referential.
     */
    @NotNull
    Stream<Element.TypeReference> typesReferenced(TypeReferenceNature typeReferenceNature,
                                                  DetailedSources detailedSources,
                                                  Set<TypeParameter> visited);

    /**
     * Rewire this type parameter, carrying the map of parameters already rewired.
     * <p>
     * The map is what makes the traversal terminate, and it must be threaded rather than recreated: a type
     * parameter is entered into it <em>before</em> its bounds are rewired, so a bound that leads back to it
     * finds it there. {@link Element#rewire(InfoMapView)} starts an empty one, which is correct only at the
     * top of a traversal — mutually F-bounded parameters ({@code A extends Foo<B>}, {@code B extends Foo<A>})
     * recurse forever if each nested call begins afresh. Same hazard the {@code visited} set of
     * {@link #typesReferenced} guards against, on a different traversal.
     * <p>
     * The default ignores the map and delegates, which is the behaviour that predates this method: it keeps
     * outside implementations compiling, and is correct for a decorator that forwards to a parameter which
     * does honour the map. An implementation that owns its bounds should override.
     */
    @NotNull
    default TypeParameter rewire(InfoMapView infoMap, Map<TypeParameter, TypeParameter> rewiredTypeParameters) {
        return (TypeParameter) rewire(infoMap);
    }

    /** Builder for constructing a {@link TypeParameter} during the inspection phase. */
    interface Builder extends Info.Builder<Builder> {

        /** Returns the type bounds accumulated in the builder so far. */
        List<ParameterizedType> typeBounds();

        /** Sets the upper bounds for this type parameter. */
        @Fluent
        Builder setTypeBounds(List<ParameterizedType> typeBounds);

        /** Sets the declaration-site variance; defaults to {@link Variance#INVARIANT} if never called. */
        @Fluent
        Builder setVariance(Variance variance);

        /** Adds a constraint beyond the bounds, see {@link TypeParameter#constraints()}. */
        @Fluent
        Builder addConstraint(Constraint constraint);
    }
}
