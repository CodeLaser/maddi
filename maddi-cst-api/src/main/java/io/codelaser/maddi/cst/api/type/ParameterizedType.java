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

package io.codelaser.maddi.cst.api.type;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import io.codelaser.maddi.annotation.Independent;
import io.codelaser.maddi.cst.api.element.DetailedSources;
import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.expression.AnnotationExpression;
import io.codelaser.maddi.cst.api.info.InfoMapView;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.info.TypeParameter;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.runtime.Predefined;
import io.codelaser.maddi.cst.api.runtime.PredefinedWithoutParameterizedType;

public interface ParameterizedType {

    // Nullability as a first-class dimension of the type (Kotlin String?). Languages that do not track
    // nullability always see UNSPECIFIED, leaving their behaviour unchanged. Default methods keep any
    // alternative implementation source-compatible.
    default NullableState nullable() {
        return NullableState.UNSPECIFIED;
    }

    default ParameterizedType withNullable(NullableState nullable) {
        return this;
    }

    /**
     * The TYPE-USE annotations written on this use of the type ({@code List<@Nullable String>} — the
     * annotation is on the type argument, and there is no declaration it could belong to).
     * <p>
     * ⛔ THIS IS A PROPERTY OF THE USE, NOT OF THE TYPE, which is why it lives here and not on
     * {@link io.codelaser.maddi.cst.api.info.TypeInfo}. Two uses of {@code String}, one annotated and one
     * not, are two different values — exactly as {@link #nullable()} already models for Kotlin's
     * {@code String?}. It is part of {@code equals} for that reason.
     * <p>
     * ⚠ AND DELIBERATELY NOT PART OF {@code hashCode}, following {@code nullable}: see the comment on
     * {@code ParameterizedTypeImpl.hashCode()}. Types differing only in annotations share a hash bucket and
     * are separated by {@code equals}, which keeps hash-ordered iteration unchanged from before this
     * existed. A run-varying iteration order is not a theoretical worry here — one already leaked into the
     * link engine and produced verdicts that differed between JVM runs.
     */
    default List<AnnotationExpression> annotations() {
        return List.of();
    }

    default ParameterizedType withAnnotations(List<AnnotationExpression> annotations) {
        return this;
    }

    ParameterizedType applyTranslation(PredefinedWithoutParameterizedType predefined,
                                       Map<NamedType, ParameterizedType> translate);

    String descriptor();

    boolean equalsFQN(ParameterizedType from);

    boolean isReferenceType();

    ParameterizedType rewire(@Independent(hc = true) InfoMapView infoMap, Map<TypeParameter, TypeParameter> rewiredTypeParameters);

    /**
     * Starts a rewire traversal with a fresh, <b>mutable</b> map of already-rewired type parameters. It has
     * to be mutable: a type parameter reached along the way enters itself into the map before rewiring its
     * bounds, which is what makes a self-referential bound terminate. {@code Map.of()} was correct only
     * while nothing wrote to it.
     */
    default ParameterizedType rewire(InfoMapView infoMap) {
        return rewire(infoMap, new HashMap<>());
    }

    int arrays();

    /**
     * The pointer levels of an unmanaged pointer type (CodeLaser/maddi#239), required to represent C#'s unsafe code:
     * {@code int*} is {@code int} with one, {@code void**} is {@code void} with two. The pointers apply to the type
     * before its arrays: {@code int*[]} is an array of {@code int*}, its component type one pointer and no arrays.
     * A pointer is no reference type and no array; {@code p[i]}, {@code *p} ({@code p[0]}) and {@code p->f} are
     * elements of it, as of an array ({@code DependentVariable}). Java and Kotlin have no pointers: their types have
     * none.
     */
    default int pointers() {
        return 0;
    }

    /** This type with {@code pointers} pointer levels, before its arrays (see {@link #pointers()}). */
    default ParameterizedType withPointers(int pointers) {
        if (pointers == pointers()) return this;
        throw new UnsupportedOperationException("pointer types are not supported by " + getClass());
    }

    /** A pointer, not an array of pointers: {@code int*}, not {@code int*[]}. */
    default boolean isPointer() {
        return pointers() > 0 && arrays() == 0;
    }

    /** What a pointer points at: {@code int} of {@code int*}, {@code int*} of {@code int**}. */
    default ParameterizedType pointee() {
        if (!isPointer()) throw new UnsupportedOperationException("not a pointer: " + this);
        return withPointers(pointers() - 1);
    }

    // initially implemented to ensure that a NULL type doesn't overwrite a valid type, see Lambda_17
    ParameterizedType bestDefined(ParameterizedType other);
    // the different components

    /**
     * @return null in case of an unbound type parameter, in which case "JLO" can be understood.
     */
    TypeInfo bestTypeInfo();

    ParameterizedType concreteDirectSuperType(ParameterizedType interfaceImplemented);

    ParameterizedType concreteSuperType(ParameterizedType superType);

    ParameterizedType copyWithArrays(int arrays);

    ParameterizedType copyWithFewerArrays(int n);

    ParameterizedType copyWithOneFewerArrays();

    /**
     * For an array type, the type of its elements AS THIS USE STATES IT: its own {@link #nullable()} and TYPE-USE
     * {@link #annotations()}, which belong to the elements, not to the array ({@code @Nullable String[]}: the
     * elements are nullable; {@code String @Nullable []}: the array is). Recursively, for a nested array. Equal to
     * {@link #copyWithOneFewerArrays()} unless a state or annotation was given with
     * {@link #withComponentType(ParameterizedType)}.
     * <p>
     * ⚠ Like {@link #nullable()}, part of {@code equals} and not of {@code hashCode}. Only {@code withNullable},
     * {@code withAnnotations} and {@code withComponentType} keep it; every other copy starts from the plain
     * component again.
     */
    default ParameterizedType componentType() {
        return copyWithOneFewerArrays();
    }

    /** This array type with the given element type: {@link #copyWithOneFewerArrays()} up to states and annotations. */
    default ParameterizedType withComponentType(ParameterizedType component) {
        return this;
    }

    ParameterizedType copyWithOneMoreArray();

    ParameterizedType copyWithoutArrays();

    // print

    String fullyQualifiedName();

    String detailedString();

    boolean isByte();

    boolean isDouble();

    Boolean isFloat();

    boolean isJavaUtilList();

    boolean isLong();

    boolean isShort();

    // Qualification: SimpleNames, vararg: false, Diamond: ShowAll
    String simpleString();

    OutputBuilder print(Qualification qualification, boolean varArgs, Diamond diamond);

    String printForMethodFQN();

    //

    ParameterizedType ensureBoxed(Predefined runtime);

    // conversions

    ParameterizedType ensureBoxed(PredefinedWithoutParameterizedType predefined);

    boolean equalsIgnoreArrays(ParameterizedType other);

    ParameterizedType erased();

    ParameterizedType erasedForFQN();

    // TRUSTED LEAF (docs/design/eventual-design-improvements.md §4): every implementation returns a freshly
    // built immutable set (Set.of, toUnmodifiableSet) -- shares only hidden content, a fact the analyzer
    // cannot compute from the declared java.util.Set.
    @Independent(hc = true)
    Set<TypeParameter> extractTypeParameters();

    /*
    HashMap<K, V> implements Map<K, V>
    Given Map<K, V>, go from abstract to concrete (HM:K to Map:K, HM:V to Map:V)
    */
    Map<NamedType, ParameterizedType> forwardTypeParameterMap();

    /*
       Given a concrete type (List<String>) make a map from the type's abstract parameters to its concrete ones (E -> String)

       If the abstract type contains self-references, we cannot recurse, because their type parameters have the same name...
       With visited, the method returns K=Integer, V=Map<Integer,String> when presented with Map<Integer,Map<Integer,String>>,
       without visited, it would recurse and return K=Integer, V=String
       */
    Map<NamedType, ParameterizedType> initialTypeParameterMap();

    // simple checks

    // TODO consider moving this to "runtime"
    boolean isAssignableFrom(Predefined runtime, ParameterizedType other);

    int numericIsAssignableFrom(Predefined runtime, ParameterizedType other);

    /**
     * A union type {@code A | B} (#258): the alternatives, in the order written, without duplicates, nested unions
     * or null (a null alternative makes the union {@link NullableState#NULLABLE}). Every other part of a union is
     * its common supertype, so code that does not ask sees that supertype, as for a Java multi-catch variable:
     * {@link #typeInfo()}, {@link #parameters()}, {@link #bestTypeInfo()}, and {@link #isIntersectionType()} when the
     * common supertype is one. {@link #erased()} drops the alternatives. Equality ignores their order.
     *
     * @return empty for every type that is not a union
     */
    // TRUSTED LEAF, as parameters(): List.copyOf-backed in ParameterizedTypeImpl's constructor, so the list shares
    // only hidden content -- a fact the analyzer cannot compute from the declared java.util.List.
    @Independent(hc = true)
    default List<ParameterizedType> alternatives() {
        return List.of();
    }

    default boolean isUnionType() {
        return !alternatives().isEmpty();
    }

    default boolean isIntersectionType() {
        return !parameters().isEmpty() && typeInfo() == null
               && (typeParameter() == null || wildcard() != null && wildcard().isExtendsIntersection());
    }

    boolean isBoolean();

    boolean isBooleanOrBoxedBoolean();

    boolean isBoxedExcludingVoid();

    boolean isFunctionalInterface();

    default boolean isStandardFunctionalInterface() {
        return isFunctionalInterface() &&
               typeInfo() != null &&
               ("java.util.function".equals(typeInfo().packageName())
                ||
                "java.lang.Runnable".equals(fullyQualifiedName())
                ||
                // auto-created, see Runtime.syntheticFunctionalType()
                typeInfo().isSynthetic());
    }

    boolean isInt();

    boolean isJavaLangObject();

    boolean isJavaLangString();

    boolean isMathematicallyInteger();

    boolean isNoTypeGivenInLambda();

    boolean isNumeric();

    boolean isPrimitiveExcludingVoid();

    boolean isPrimitiveStringClass();

    boolean isReturnTypeOfConstructor();

    default boolean isType() {
        return typeInfo() != null;
    }

    boolean isTypeOfNullConstant();

    boolean isTypeParameter();

    boolean isUnboundTypeParameter();

    boolean isUnboundWildcard();

    boolean isVoid();

    boolean isVoidOrJavaLangVoid();

    boolean isWILDCARD_PARAMETERIZED_TYPE();

    ParameterizedType mostSpecific(Predefined runtime,
                                   TypeInfo primaryType,
                                   ParameterizedType other);

    // TRUSTED LEAF (docs/design/eventual-design-improvements.md §4): the committed face is List.copyOf-backed
    // (ParameterizedTypeImpl's constructor), so the exposed wrapper shares only hidden content -- a fact
    // the analyzer cannot compute from the declared java.util.List.
    @Independent(hc = true)
    List<ParameterizedType> parameters();

    // TRUSTED LEAF (docs/design/eventual-design-improvements.md §4): every return is a freshly built immutable
    // list (List.of, the staticToList collector) -- shares only hidden content.
    @Independent(hc = true)
    List<ParameterizedType> replaceByTypeBounds();

    TypeInfo toBoxed(PredefinedWithoutParameterizedType runtime);

    TypeInfo typeInfo();

    TypeParameter typeParameter();

    default NamedType namedType() {
        TypeInfo typeInfo = typeInfo();
        return typeInfo == null ? typeParameter() : typeInfo;
    }

    Stream<ParameterizedType> components();

    default Stream<Element.TypeReference> typesReferenced(Element.TypeReferenceNature typeReferenceNature,
                                                          DetailedSources detailedSources) {
        return typesReferenced(typeReferenceNature, detailedSources, null);
    }

    /**
     * list the types referenced in this parameterized type, potentially associated with a source object.
     * when associated with a source, the type reference nature is either EXPLICIT or FQN, the latter
     * implying that an import statement is not required.
     *
     * @param typeReferenceNature the target type reference nature
     * @param detailedSources     Required to look up the difference between FQN and explicit.
     *                            Nullable when type reference nature is IMPLICIT.
     * @param visited             recursion protection for type parameters; this method simply passes on the value.
     * @return a stream of type reference objects, which can contain duplicates
     */
    Stream<Element.TypeReference> typesReferenced(Element.TypeReferenceNature typeReferenceNature,
                                                  DetailedSources detailedSources,
                                                  Set<TypeParameter> visited);

    Wildcard wildcard();

    ParameterizedType withParameters(List<ParameterizedType> parameterizedTypes);

    ParameterizedType withWildcard(Wildcard wildcard);

    boolean hasTypeParameters();

    ParameterizedType replaceTypeParameter(TypeParameter oldTp, TypeParameter newPt);

    Map<NamedType, ParameterizedType> formalToConcrete(ParameterizedType forwardedReturnType);

    /**
     * Convenience entry point: {@code self} is the type parameter whose bounds are being verified, and
     * seeds the recursion guard.
     */
    default boolean typeBoundsAreSet(TypeParameter self) {
        Set<TypeParameter> visited = new HashSet<>();
        visited.add(self);
        return typeBoundsAreSet(visited);
    }

    /**
     * Returns {@code true} if the bounds of every type parameter reachable from this type have been set.
     *
     * @param visited recursion protection. F-bounded type parameters make the bound graph cyclic
     *                ({@code X extends C<X>}, or mutually, {@code A extends C<B>, B extends D<A>}); a type
     *                parameter already on the stack contributes no new information and is treated as set.
     *                The receiver's type parameter enters the set as a lookup KEY (hidden content), never
     *                as mutable state to link -- the {@code @Independent(hc = true)} contract, the
     *                {@link io.codelaser.maddi.cst.api.expression.Expression#translate} precedent.
     */
    boolean typeBoundsAreSet(@Independent(hc = true) Set<TypeParameter> visited);

}
