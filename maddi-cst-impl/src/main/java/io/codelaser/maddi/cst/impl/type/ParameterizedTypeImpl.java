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

package io.codelaser.maddi.cst.impl.type;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.codelaser.maddi.annotation.rare.IgnoreModifications;
import io.codelaser.maddi.cst.api.element.DetailedSources;
import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.expression.AnnotationExpression;
import io.codelaser.maddi.cst.api.info.InfoMapView;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.info.TypeParameter;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.runtime.Predefined;
import io.codelaser.maddi.cst.api.runtime.PredefinedWithoutParameterizedType;
import io.codelaser.maddi.cst.api.translate.TranslationMap;
import io.codelaser.maddi.cst.api.type.Diamond;
import io.codelaser.maddi.cst.api.type.NamedType;
import io.codelaser.maddi.cst.api.type.NullableState;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.type.Wildcard;
import io.codelaser.maddi.cst.impl.element.ElementImpl;
import io.codelaser.maddi.cst.impl.output.QualificationImpl;

public class ParameterizedTypeImpl implements ParameterizedType {
    public static final ParameterizedType NULL_CONSTANT = new ParameterizedTypeImpl();
    public static final ParameterizedType RETURN_TYPE_OF_CONSTRUCTOR = new ParameterizedTypeImpl() {
        @Override
        public String toString() {
            return "<return type of constructor>";
        }

        @Override
        public String descriptor() {
            return "<return type of constructor>";
        }
    };
    public static final ParameterizedType NO_TYPE_GIVEN_IN_LAMBDA = new ParameterizedTypeImpl();
    public static final ParameterizedType WILDCARD_PARAMETERIZED_TYPE = new ParameterizedTypeImpl(WildcardEnum.UNBOUND);
    public static final ParameterizedType TYPE_OF_EMPTY_EXPRESSION = new ParameterizedTypeImpl();
    private static final ParameterizedType JLO_MARKER = new ParameterizedTypeImpl();

    private final TypeParameter typeParameter;
    private final TypeInfo typeInfo;
    private final int arrays;
    private final Wildcard wildcard;
    private final List<ParameterizedType> parameters;
    private final NullableState nullable;
    private final List<AnnotationExpression> annotations;
    // an array's element type, when it carries a state or annotations of its own (componentType()); else null
    private final ParameterizedType component;
    // C#'s pointer levels, before the arrays (pointers()); 0 for every other type
    private final int pointers;
    /*
     A union type's alternatives (#258), in the order written, normalized by union(): flattened, no duplicates, no
     null alternative, at least two. Empty for every other type. Every other part of a union is its common supertype,
     so code that does not ask isUnionType() sees that supertype, conservatively, as for a Java multi-catch variable.
     */
    private final List<ParameterizedType> alternatives;
    // hashCode(), cached once every part of it is final (hashStable()); String.hash's race-safe scheme
    @IgnoreModifications
    private int hash;
    @IgnoreModifications
    private boolean hashIsZero;

    public ParameterizedTypeImpl(TypeParameter typeParameter, int arrays) {
        this(null, typeParameter, List.of(), arrays, null);
    }

    public ParameterizedTypeImpl(TypeInfo typeInfo) {
        this(typeInfo, null, List.of(), 0, null);
    }

    public ParameterizedTypeImpl(TypeInfo typeInfo, int arrays) {
        this(typeInfo, null, List.of(), arrays, null);
    }

    public ParameterizedTypeImpl(TypeInfo typeInfo, List<ParameterizedType> parameters) {
        this(typeInfo, null, parameters, 0, null);
    }

    public ParameterizedTypeImpl(TypeParameter typeParameter, Wildcard wildcard) {
        this(null, typeParameter, List.of(), 0, wildcard);
    }

    public ParameterizedTypeImpl(TypeInfo typeInfo, Wildcard wildcard) {
        this(typeInfo, null, List.of(), 0, wildcard);
    }

    public ParameterizedTypeImpl(Wildcard wildcard) {
        this(null, null, List.of(), 0, wildcard);
    }

    public ParameterizedTypeImpl() {
        this(null, null, List.of(), 0, null);
    }

    public ParameterizedTypeImpl(TypeInfo typeInfo,
                                 TypeParameter typeParameter,
                                 List<ParameterizedType> parameters,
                                 int arrays,
                                 Wildcard wildcard) {
        this(typeInfo, typeParameter, parameters, arrays, wildcard, NullableState.UNSPECIFIED);
    }

    public ParameterizedTypeImpl(TypeInfo typeInfo,
                                 TypeParameter typeParameter,
                                 List<ParameterizedType> parameters,
                                 int arrays,
                                 Wildcard wildcard,
                                 NullableState nullable) {
        this(typeInfo, typeParameter, parameters, arrays, wildcard, nullable, List.of());
    }

    public ParameterizedTypeImpl(TypeInfo typeInfo,
                                 TypeParameter typeParameter,
                                 List<ParameterizedType> parameters,
                                 int arrays,
                                 Wildcard wildcard,
                                 NullableState nullable,
                                 List<AnnotationExpression> annotations) {
        this(typeInfo, typeParameter, parameters, arrays, wildcard, nullable, annotations, null, 0, List.of());
    }

    private ParameterizedTypeImpl(TypeInfo typeInfo,
                                  TypeParameter typeParameter,
                                  List<ParameterizedType> parameters,
                                  int arrays,
                                  Wildcard wildcard,
                                  NullableState nullable,
                                  List<AnnotationExpression> annotations,
                                  ParameterizedType component,
                                  int pointers,
                                  List<ParameterizedType> alternatives) {
        assert pointers >= 0;
        this.alternatives = List.copyOf(alternatives);
        this.component = component;
        this.pointers = pointers;
        this.annotations = List.copyOf(annotations);
        this.typeParameter = typeParameter;
        this.typeInfo = typeInfo;
        this.arrays = arrays;
        this.wildcard = wildcard;
        this.parameters = List.copyOf(parameters); // the trusted-leaf discipline: parameters() shares only hidden content
        this.nullable = nullable;
        assert parameters.stream().noneMatch(ParameterizedType::isPrimitiveExcludingVoid);
    }

    @Override
    public NullableState nullable() {
        return nullable;
    }

    @Override
    public ParameterizedType withNullable(NullableState nullable) {
        if (this.nullable == nullable) return this;
        return new ParameterizedTypeImpl(typeInfo, typeParameter, parameters, arrays, wildcard, nullable,
                annotations, component, pointers, alternatives);
    }

    @Override
    public int pointers() {
        return pointers;
    }

    @Override
    public ParameterizedType withPointers(int pointers) {
        if (this.pointers == pointers) return this;
        assert pointers >= 0;
        return new ParameterizedTypeImpl(typeInfo, typeParameter, parameters, arrays, wildcard, nullable,
                annotations, component, pointers, alternatives);
    }

    // no array and no pointer: what the predicates of a single type (isInt(), isPrimitiveExcludingVoid()) need
    private boolean plain() {
        return arrays == 0 && pointers == 0;
    }

    @Override
    public ParameterizedType componentType() {
        return component != null ? component : copyWithOneFewerArrays();
    }

    @Override
    public ParameterizedType withComponentType(ParameterizedType componentType) {
        assert arrays > 0;
        ParameterizedType plain = copyWithOneFewerArrays();
        // normalized: a component that states nothing is not stored, so equals sees no difference
        ParameterizedType c = componentType.equals(plain) ? null : componentType;
        if (Objects.equals(c, component)) return this;
        return new ParameterizedTypeImpl(typeInfo, typeParameter, parameters, arrays, wildcard, nullable,
                annotations, c, pointers, alternatives);
    }

    @Override
    public List<AnnotationExpression> annotations() {
        return annotations;
    }

    @Override
    public ParameterizedType withAnnotations(List<AnnotationExpression> annotations) {
        if (this.annotations.equals(annotations)) return this;
        return new ParameterizedTypeImpl(typeInfo, typeParameter, parameters, arrays, wildcard, nullable,
                annotations, component, pointers, alternatives);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ParameterizedTypeImpl that = (ParameterizedTypeImpl) o;
        return arrays == that.arrays
               && pointers == that.pointers
               && Objects.equals(typeParameter, that.typeParameter)
               && Objects.equals(typeInfo, that.typeInfo)
               && Objects.equals(wildcard, that.wildcard)
               && Objects.equals(parameters, that.parameters)
               && nullable == that.nullable
               && Objects.equals(annotations, that.annotations)
               && Objects.equals(component, that.component)
               && sameAlternatives(alternatives, that.alternatives);
    }

    // the order of a union's alternatives is not part of its identity: A | B equals B | A (#258)
    private static boolean sameAlternatives(List<ParameterizedType> a1, List<ParameterizedType> a2) {
        if (a1.size() != a2.size()) return false;
        return a1.equals(a2) || new HashSet<>(a1).equals(new HashSet<>(a2));
    }

    @Override
    public boolean equalsFQN(ParameterizedType o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ParameterizedTypeImpl that = (ParameterizedTypeImpl) o;
        return arrays == that.arrays
               && pointers == that.pointers
               && typeParameter == null && that.typeParameter == null
               && typeInfo != null && that.typeInfo != null && typeInfo.fullyQualifiedName().equals(that.typeInfo.fullyQualifiedName())
               && Objects.equals(wildcard, that.wildcard)
               && parameters.isEmpty() && that.parameters.isEmpty();
    }

    @Override
    public int hashCode() {
        // nullable is intentionally excluded: the equals/hashCode contract only requires equal->same
        // hash. Keeping it out leaves every type's hash unchanged from before nullability existed, so
        // hash-ordered collections across the analyzer keep their iteration order (Java types are all
        // UNSPECIFIED anyway). Types differing only in nullability simply share a hash bucket.
        // Objects.hash(typeParameter, typeInfo, arrays, stableWildcardHash(wildcard), parameters), the same value
        // without its argument array, and cached: the profile of 2026-10-22 (docs/status/performance-2026-10-22.md)
        // had it at 16% of timefold's CPU, recomputed through the type arguments on every call.
        int h = hash;
        if (h != 0 || hashIsZero) return h;
        h = 31 + Objects.hashCode(typeParameter);
        h = 31 * h + Objects.hashCode(typeInfo);
        h = 31 * h + arrays;
        h = 31 * h + stableWildcardHash(wildcard);
        h = 31 * h + parameters.hashCode();
        // only where there are pointers: every other type's hash stays what it was
        if (pointers != 0) h = 31 * h + pointers;
        // only for a union, and independent of the order of its alternatives
        if (!alternatives.isEmpty()) {
            int ha = 0;
            for (ParameterizedType a : alternatives) ha += a.hashCode();
            h = 31 * h + ha;
        }
        if (hashParts()) {
            if (h == 0) hashIsZero = true;
            else hash = h;
        }
        return h;
    }

    /**
     * The hash is final once its parts' are: a method's type parameter hashes its method, whose name is final only
     * once inspected. Not cached before.
     */
    private boolean hashParts() {
        if (typeParameter != null && !(typeParameter instanceof TypeParameterImpl tp && tp.hashStable())) return false;
        for (ParameterizedType p : parameters) {
            if (!(p instanceof ParameterizedTypeImpl pti && pti.hashStable())) return false;
        }
        for (ParameterizedType a : alternatives) {
            if (!(a instanceof ParameterizedTypeImpl pti && pti.hashStable())) return false;
        }
        return true;
    }

    boolean hashStable() {
        hashCode();
        return hash != 0 || hashIsZero;
    }

    /**
     * {@code Enum.hashCode()} is the identity hash and FINAL — hashing the {@code WildcardEnum} constant
     * directly gives every wildcard-bearing type (and, through the recursive {@code parameters} hash,
     * every type containing one) a hash that VARIES PER JVM RUN. Hash-keyed collections of such types
     * then iterate in run-varying order, and that order leaked all the way into the link engine's
     * exploration and the eventual-cluster assumption ledger: the composed dogfood flipped between 24
     * and 10 surviving eventual verdicts across identical runs (2026-08-01; survived -Xint, SerialGC,
     * PARALLEL=1 — everything except this). A stable per-constant token restores the iteration-order
     * stability the comment above always intended.
     */
    private static int stableWildcardHash(Wildcard w) {
        if (w == null) return 0;
        if (w.isExtendsNoIntersection()) return 1;
        if (w.isExtendsIntersection()) return 2;
        if (w.isSuper()) return 3;
        return 4; // unbound
    }

    public OutputBuilder print(Qualification qualification) {
        return ParameterizedTypePrinter.print(qualification, this,
                false, DiamondEnum.SHOW_ALL, false);
    }

    @Override
    public Wildcard wildcard() {
        return wildcard;
    }

    @Override
    public TypeParameter typeParameter() {
        return typeParameter;
    }

    @Override
    public TypeInfo typeInfo() {
        return typeInfo;
    }

    @Override
    public int arrays() {
        return arrays;
    }

    @Override
    public List<ParameterizedType> parameters() {
        return parameters;
    }

    @Override
    public String descriptor() {
        // printAnnotations = false: a descriptor is a NAME too, like printFqn below. It kept them when TYPE-USE
        // annotations started being carried (6d189c44e), and MethodInfo.descriptor() builds a method's parameter
        // list from it -- so '@NonNull java.lang.String' appeared where 'java.lang.String' is written, and every
        // lookup of such a method by signature missed: demoteDeclaredTypes offered rows its apply half then called
        // "Unknown method" (slowTest 2026-09-25, timefold's ConfigUtils.resolvePoolSize and two more).
        return ParameterizedTypePrinter.print(QualificationImpl.DESCRIPTORS,
                this, false, DiamondEnum.SHOW_ALL, false, true, false).toString();
    }

    private String printFqn(Diamond diamond) {
        // printAnnotations = false: this is a NAME, not source. See the printer's javadoc.
        return ParameterizedTypePrinter.print(QualificationImpl.FULLY_QUALIFIED_NAMES,
                this, false, diamond, false, true, false).toString();
    }

    @Override
    public String fullyQualifiedName() {
        return printFqn(DiamondEnum.SHOW_ALL);
    }

    @Override
    public OutputBuilder print(Qualification qualification, boolean varArgs, Diamond diamond) {
        return ParameterizedTypePrinter.print(qualification, this, varArgs, diamond, false);
    }

    @Override
    public String printForMethodFQN() {
        return printFqn(DiamondEnum.NO);
    }

    @Override
    public String detailedString() {
        return printFqn(DiamondEnum.SHOW_ALL);
    }

    @Override
    public String simpleString() {
        return print(QualificationImpl.SIMPLE_NAMES, false, DiamondEnum.SHOW_ALL).toString();
    }

    @Override
    public Stream<Element.TypeReference> typesReferenced(Element.TypeReferenceNature typeReferenceNature,
                                                         DetailedSources detailedSources,
                                                         Set<TypeParameter> visited) {
        if (!alternatives.isEmpty()) {
            // a union: its common supertype, which a printer may write instead, and each alternative
            ParameterizedType common = withAlternatives(List.of());
            return Stream.concat(common.typesReferenced(typeReferenceNature, detailedSources, visited),
                    alternatives.stream().flatMap(a -> a.typesReferenced(typeReferenceNature, detailedSources,
                            visited)));
        }
        if (typeInfo != null) {
            TypeInfo qualifier = detailedSources != null && typeReferenceNature.isExplicit()
                    ? outermostWithArguments(detailedSources.qualifier(typeInfo)) : typeInfo;
            Element.TypeReference typeReference = new ElementImpl.TypeReference(typeInfo, typeReferenceNature, qualifier);
            return Stream.concat(Stream.of(typeReference),
                    Stream.concat(annotationsReferenced(), parameters.stream().flatMap(pt ->
                            pt.typesReferenced(typeReferenceNature, detailedSources, visited))));
        }
        if (typeParameter != null) {
            // @Nullable S: the annotation needs its import as much as on a class type, see annotationsReferenced
            return Stream.concat(annotationsReferenced(),
                    typeParameter.typesReferenced(Element.TypeReferenceNature.IMPLICIT, null,
                            visited == null ? new HashSet<>() : visited));
        }
        if (isIntersectionType()) {
            // the cast (Function<X, Y> & Serializable): each part is written, and needs its import
            return parameters.stream().flatMap(pt ->
                    pt.typesReferenced(typeReferenceNature, detailedSources, visited));
        }
        return Stream.of();
    }

    /*
     In A<String>.B<Integer>.C<Long>, written so, the name to import is A: with an import of B, the qualifier of C, there
     is no place for A's arguments (CodeLaser/maddi#301). Any other qualifier stays as it is.
     */
    private TypeInfo outermostWithArguments(TypeInfo qualifier) {
        int left = parameters.size() - typeInfo.typeParameters().size();
        if (left <= 0 || qualifier == null || typeInfo.compilationUnitOrEnclosingType().isLeft()
            || typeInfo.compilationUnitOrEnclosingType().getRight() != qualifier) return qualifier;
        TypeInfo t = qualifier;
        while ((left -= t.typeParameters().size()) > 0 && t.compilationUnitOrEnclosingType().isRight()) {
            t = t.compilationUnitOrEnclosingType().getRight();
        }
        return t;
    }

    /**
     * The TYPE-USE annotation types written on this use, as EXPLICIT references so they get an import.
     * <p>
     * ⛔ WITHOUT THIS THE PRINTED FILE DOES NOT COMPILE. The printer emits {@code List<@Nullable String>}
     * and the import computer, which builds its set from {@code typesReferenced}, never hears about
     * {@code ann.Nullable} — so the annotation appears with nothing importing it. EXPLICIT because the
     * annotation is written in the source: an IMPLICIT reference is one the reader never sees and does not
     * need an import for.
     */
    private Stream<Element.TypeReference> annotationsReferenced() {
        return annotations.stream().flatMap(ae -> {
            Stream<Element.TypeReference> type = ae.typeInfo() == null ? Stream.of()
                    : Stream.of(new ElementImpl.TypeReference(ae.typeInfo(), Element.TypeReferenceNature.EXPLICIT,
                    ae.typeInfo()));
            // ⛔ AND WHAT ITS ARGUMENTS NAME. `List<@WithConverter(TrimmedStringConverter.class) String>` uses
            // TrimmedStringConverter in code: it needs its import, and every graph built from typesReferenced needs
            // the edge. Without the arguments it existed nowhere but in the text (Quarkus c07, QE-31 in the
            // modularization campaign): a move dropped the import as "javadoc-only" in 7 files, and the planning
            // verbs called a split acyclic while a moved type still used a staying converter this way.
            // A declaration annotation already walks its arguments (AnnotationExpressionImpl.typesReferenced).
            Stream<Element.TypeReference> arguments = ae.keyValuePairs().stream()
                    .flatMap(kv -> kv.value().typesReferenced(e -> true));
            return Stream.concat(type, arguments);
        });
    }

    @Override
    public Stream<ParameterizedType> components() {
        return Stream.concat(Stream.of(this), parameters.stream().flatMap(ParameterizedType::components));
    }

    // FIXME add runtime, so that we can inject JLO; and update
    @Override
    public ParameterizedType erased() {
        if (arrays == 0 && wildcard == null && parameters.isEmpty() && alternatives.isEmpty()) return this;
        return new ParameterizedTypeImpl(typeInfo, typeParameter, List.of(), arrays, null,
                NullableState.UNSPECIFIED, List.of(), null, pointers, List.of());
    }

    @Override
    public ParameterizedType erasedForFQN() {
        if (typeParameter != null) {
            if (typeParameter.typeBounds().isEmpty()) return JLO_MARKER.copyWithArrays(arrays);
            // leftmost wins
            ParameterizedType first = typeParameter.typeBounds().getFirst();
            return first.erasedForFQN().copyWithArrays(arrays);
        }
        // simple type
        if (arrays == 0 && wildcard == null && parameters.isEmpty() && alternatives.isEmpty()) return this;
        return new ParameterizedTypeImpl(typeInfo, null, List.of(), arrays, null,
                NullableState.UNSPECIFIED, List.of(), null, pointers, List.of());
    }

    @Override
    public Set<TypeParameter> extractTypeParameters() {
        if (typeParameter != null) return Set.of(typeParameter);
        if (typeInfo != null) {
            return parameters.stream().flatMap(p -> p.extractTypeParameters().stream())
                    .collect(Collectors.toUnmodifiableSet());
        }
        return Set.of();
    }

    @Override
    public ParameterizedType copyWithArrays(int arrays) {
        // the following check is important to maintain object '==' for the static types like NULL_CONSTANT
        if (arrays == this.arrays) return this;
        assert arrays >= 0;
        return new ParameterizedTypeImpl(typeInfo, typeParameter, parameters, arrays, wildcard,
                nullable, annotations, null, pointers, alternatives);
    }

    @Override
    public ParameterizedType copyWithOneFewerArrays() {
        assert arrays > 0;
        return new ParameterizedTypeImpl(typeInfo, typeParameter, parameters, arrays - 1, wildcard,
                NullableState.UNSPECIFIED, List.of(), null, pointers, alternatives);
    }

    @Override
    public ParameterizedType copyWithOneMoreArray() {
        return new ParameterizedTypeImpl(typeInfo, typeParameter, parameters, arrays + 1, wildcard,
                NullableState.UNSPECIFIED, List.of(), null, pointers, alternatives);
    }

    @Override
    public ParameterizedType ensureBoxed(PredefinedWithoutParameterizedType predefined) {
        if (isPrimitiveExcludingVoid() || isVoid()) {
            return toBoxed(predefined).asSimpleParameterizedType();
        }
        return this;
    }

    @Override
    public ParameterizedType copyWithFewerArrays(int n) {
        assert arrays >= n;
        return new ParameterizedTypeImpl(typeInfo, typeParameter, parameters, arrays - n, wildcard,
                NullableState.UNSPECIFIED, List.of(), null, pointers, alternatives);
    }

    @Override
    public ParameterizedType copyWithoutArrays() {
        return new ParameterizedTypeImpl(typeInfo, typeParameter, parameters, 0, wildcard,
                NullableState.UNSPECIFIED, List.of(), null, pointers, alternatives);
    }

    @Override
    public boolean isBoolean() {
        return plain() && typeInfo != null && typeInfo.isBoolean();
    }

    @Override
    public boolean isTypeParameter() {
        return typeParameter != null;
    }

    @Override
    public boolean isVoidOrJavaLangVoid() {
        if (isVoid()) return true;
        return plain() && typeInfo != null && typeInfo.isJavaLangVoid();
    }

    @Override
    public boolean isBooleanOrBoxedBoolean() {
        if (!plain()) return false;
        return typeInfo != null && (typeInfo.isBoolean() || typeInfo.isBoxedBoolean());
    }

    @Override
    public boolean isVoid() {
        if (this == TYPE_OF_EMPTY_EXPRESSION) return true;
        return plain() && typeInfo != null && typeInfo.isVoid();
    }

    @Override
    public boolean isPrimitiveExcludingVoid() {
        return plain() && typeInfo != null && typeInfo.isPrimitiveExcludingVoid();
    }

    @Override
    public boolean isReferenceType() {
        // a pointer is no reference, as an array is not here
        return pointers == 0 && (typeInfo == null || !typeInfo.isPrimitive() && arrays == 0);
    }

    @Override
    public boolean isPrimitiveStringClass() {
        return plain() && typeInfo != null
               && (typeInfo.isPrimitiveExcludingVoid() || typeInfo.isJavaLangString() || typeInfo.isJavaLangClass());
    }

    @Override
    public boolean isJavaLangString() {
        return plain() && typeInfo != null && typeInfo.isJavaLangString();
    }

    @Override
    public boolean isInt() {
        return plain() && typeInfo != null && typeInfo.isInt();
    }

    @Override
    public boolean isByte() {
        return plain() && typeInfo != null && typeInfo.isByte();
    }

    @Override
    public boolean isLong() {
        return plain() && typeInfo != null && typeInfo.isLong();
    }

    @Override
    public boolean isShort() {
        return plain() && typeInfo != null && typeInfo.isShort();
    }

    @Override
    public boolean isDouble() {
        return plain() && typeInfo != null && typeInfo.isDouble();
    }

    @Override
    public Boolean isFloat() {
        return plain() && typeInfo != null && typeInfo.isFloat();
    }

    @Override
    public boolean isJavaLangObject() {
        return plain() && typeInfo != null && typeInfo.isJavaLangObject();
    }

    @Override
    public boolean isFunctionalInterface() {
        if (typeInfo == null || !plain()) return false;
        return typeInfo.isFunctionalInterface();
    }

    @Override
    public boolean isBoxedExcludingVoid() {
        return plain() && typeInfo != null && typeInfo.isBoxedExcludingVoid();
    }

    @Override
    public boolean isWILDCARD_PARAMETERIZED_TYPE() {
        return this == WILDCARD_PARAMETERIZED_TYPE;
    }

    @Override
    public boolean isReturnTypeOfConstructor() {
        return this == RETURN_TYPE_OF_CONSTRUCTOR;
    }

    @Override
    public boolean isNumeric() {
        return plain() && typeInfo != null && typeInfo.isNumeric();
    }

    @Override
    public boolean isUnboundTypeParameter() {
        return plain()
               && typeParameter != null
               && (typeParameter.typeBounds().isEmpty()
                   || typeParameter.typeBounds().size() == 1 && typeParameter.typeBounds().getFirst().isJavaLangObject());
    }

    // IMPORTANT: only to be used by maddi parser internals
    @Override
    public boolean isAssignableFrom(Predefined runtime, ParameterizedType other) {
        return new IsAssignableFrom(runtime, this, other).execute();
    }

    // IMPORTANT: only to be used by maddi parser internals
    @Override
    public int numericIsAssignableFrom(Predefined runtime, ParameterizedType other) {
        return new IsAssignableFrom(runtime, this, other).execute(false, false,
                IsAssignableFrom.Mode.COVARIANT);
    }

    @Override
    public TypeInfo toBoxed(PredefinedWithoutParameterizedType runtime) {
        return runtime.boxed(typeInfo);
    }

    public ParameterizedType ensureBoxed(Predefined runtime) {
        if (isPrimitiveExcludingVoid() || isVoid()) {
            return toBoxed(runtime).asSimpleParameterizedType();
        }
        return this;
    }

    @Override
    public boolean equalsIgnoreArrays(ParameterizedType other) {
        return Objects.equals(typeInfo, other.typeInfo())
               && Objects.equals(typeParameter, other.typeParameter())
               && Objects.equals(parameters, other.parameters())
               && Objects.equals(wildcard, other.wildcard());
    }

    @Override
    public boolean isTypeOfNullConstant() {
        return this == NULL_CONSTANT;
    }

    @Override
    public boolean isUnboundWildcard() {
        return typeInfo == null && typeParameter == null && wildcard != null && wildcard.isUnbound();
    }

    @Override
    public ParameterizedType concreteSuperType(ParameterizedType superType) {
        TypeInfo bestType = bestTypeInfo();
        if (bestType == null) {
            assert superType.isJavaLangObject();
            return superType;
        }
        if (bestType == superType.typeInfo()) {
            // if we start with Iterable<String>, and we're aiming for Iterable<E>, then
            // Iterable<String> is the right answer
            return this;
        }
        ParameterizedType parentClass = bestType.parentClass();
        if (parentClass != null && !parentClass.isJavaLangObject()) {
            if (parentClass.typeInfo() == superType.typeInfo()) {
                return concreteDirectSuperType(parentClass);
            }
            /* do a recursion, but accept that we may return null
            we must call concreteSuperType on a concrete version of the parentClass
            */
            ParameterizedType res = parentClass.concreteSuperType(superType);
            if (res != null) {
                return concreteDirectSuperType(res);
            }
        }
        for (ParameterizedType interfaceType : bestType.interfacesImplemented()) {
            if (interfaceType.typeInfo() == superType.typeInfo()) {
                return concreteDirectSuperType(interfaceType);
            }
            // similar to parent
            ParameterizedType res = interfaceType.concreteSuperType(superType);
            if (res != null) {
                return concreteDirectSuperType(res);
            }
        }
        return null;
    }

    @Override
    public ParameterizedType concreteDirectSuperType(ParameterizedType parentType) {
        if (parentType.parameters().isEmpty()) return parentType;

        Map<NamedType, ParameterizedType> map = initialTypeParameterMap();
        ParameterizedType formalType = parentType.typeInfo().asParameterizedType();
        List<ParameterizedType> newParameters = new ArrayList<>(formalType.parameters().size());
        int i = 0;
        for (ParameterizedType param : formalType.parameters()) {
            ParameterizedType result;
            if (i < parentType.parameters().size()) {
                ParameterizedType formalInParentType = parentType.parameters().get(i);
                if (formalInParentType.typeInfo() != null) {
                    // EntrySet<K, V> extends AbstractSet<Entry<K, V>>, seen from EntrySet<String, List<Integer>>:
                    // the type variables inside the argument are substituted too, Entry<String, List<Integer>>
                    result = substituted(formalInParentType, map);
                } else if (formalInParentType.typeParameter() != null) {
                    result = map.get(formalInParentType.typeParameter());
                    if (result == null && !bestOwnTypeParameter(formalInParentType.typeParameter())) {
                        // not this type's own: an enclosing type's (KeySet extends ForwardingSet<K> inside
                        // AbstractBiMap<K, V>) or a method's, which means the same here. Kept as it is: the formal
                        // parameter of the supertype (Collection's E) means nothing here (guava's J2K translation,
                        // `contains(o: E)`). This type's own unmapped parameter is a raw use: as before
                        result = formalInParentType;
                    }
                } else {
                    result = param;
                }
            } else {
                // parentType carries fewer type arguments than the declaration has formal parameters
                // (raw usage, or a self-referential bound represented with too few arguments); keep the
                // formal parameter rather than indexing out of bounds.
                result = param;
            }
            newParameters.add(result == null ? param : result);
            i++;
        }
        return new ParameterizedTypeImpl(parentType.typeInfo(), List.copyOf(newParameters));
    }

    /** {@code type} with the type variables the map knows replaced, at any depth of its type arguments. */
    private static ParameterizedType substituted(ParameterizedType type, Map<NamedType, ParameterizedType> map) {
        if (map.isEmpty() || type.parameters().isEmpty()) return type;
        boolean changed = false;
        List<ParameterizedType> parameters = new ArrayList<>(type.parameters().size());
        for (ParameterizedType p : type.parameters()) {
            ParameterizedType s = p;
            if (p.typeParameter() != null && p.typeInfo() == null) {
                ParameterizedType mapped = map.get(p.typeParameter());
                if (mapped != null && p.arrays() == 0) s = nestedArgument(p, mapped);
            } else if (p.typeInfo() != null) {
                s = substituted(p, map);
            }
            changed |= s != p;
            parameters.add(s);
        }
        return changed ? type.withParameters(List.copyOf(parameters)) : type;
    }

    /*
     A type argument p, a type variable written as is or with a wildcard, with the variable's argument 'mapped'
     put in. A wildcard argument used to leave the variable in place: Stream<T> extends BaseStream<T, Stream<T>>,
     seen from a Stream<?>, was BaseStream<?, Stream<T>>, Stream's own T in a place where it means nothing
     (maddi#159). It goes in where Java can say the result: 'T' and '? extends T' take '?' or '? extends X' as it
     is, '? super T' takes '? super X'; across directions ('? extends' of '? super X') only '?' is left.
     Public for the printers' own substitution, CstSupertypes.substitute (maddi#158).
     */
    public static ParameterizedType nestedArgument(ParameterizedType p, ParameterizedType mapped) {
        Wildcard outer = p.wildcard();
        Wildcard inner = mapped.wildcard();
        if (inner == null) return outer == null ? mapped : mapped.withWildcard(outer);
        if (outer == null || inner.isUnbound()) return mapped;
        if (outer.isExtends() && inner.isExtends() || outer.isSuper() && inner.isSuper()) return mapped;
        return WILDCARD_PARAMETERIZED_TYPE;
    }

    private boolean bestOwnTypeParameter(TypeParameter typeParameter) {
        TypeInfo best = bestTypeInfo();
        return best != null && typeParameter.getOwner() != null && typeParameter.getOwner().isLeft()
               && typeParameter.getOwner().getLeft() == best;
    }

    @Override
    public Map<NamedType, ParameterizedType> initialTypeParameterMap() {
        if (!isType()) return Map.of();
        if (parameters.isEmpty()) return Map.of();
        return initialTypeParameterMap(new HashSet<>());
    }

    private Map<NamedType, ParameterizedType> initialTypeParameterMap(Set<TypeInfo> visited) {
        if (!isType()) return Map.of();
        visited.add(typeInfo);
        if (parameters.isEmpty()) return Map.of();
        ParameterizedType originalType = typeInfo.asParameterizedType();
        int i = 0;
        // linkedHashMap to maintain an order for testing
        Map<NamedType, ParameterizedType> map = new LinkedHashMap<>();
        for (ParameterizedType parameter : originalType.parameters()) {
            ParameterizedType recursive;
            if (parameter.isTypeParameter()) {
                assert i < parameters.size();
                ParameterizedType pt = parameters.get(i);
                if (pt != null && pt.isUnboundWildcard() && !parameter.typeParameter().typeBounds().isEmpty()) {
                    // replace '?' by '? extends X', with 'X' the first type bound, see TypeParameter_3
                    // but never do this for JLO (see e.g. issues described in MethodCall_73)
                    ParameterizedType firstBound = parameter.typeParameter().typeBounds().getFirst();
                    TypeInfo bound = firstBound.typeInfo();
                    if (bound == null) {
                        /*
                        ⛔ A BOUND CAN ITSELF BE A TYPE PARAMETER, AND THEN IT HAS NO TypeInfo. 'Pair<T, U
                        extends T>' is ordinary Java, and reading typeInfo() unguarded here was an NPE --
                        one that only surfaced on a corpus-wide member sweep, 28 minutes in, after which
                        nothing was written at all. One type of this shape anywhere loses the whole run.
                        The intent is unchanged: a bound that is a type parameter is still a bound worth
                        carrying, so it becomes '? extends T' the only way a type parameter can -- by
                        putting the wildcard on the bound rather than rebuilding it from a TypeInfo.
                         */
                        recursive = firstBound.withWildcard(WildcardEnum.EXTENDS);
                    } else if (bound.isJavaLangObject()) {
                        recursive = WILDCARD_PARAMETERIZED_TYPE;
                    } else {
                        recursive = new ParameterizedTypeImpl(bound, WildcardEnum.EXTENDS);
                    }
                } else {
                    recursive = pt;
                }
                map.put(parameter.typeParameter(), recursive);
            } else if (parameter.isType()) {
                recursive = parameter;
            } else throw new UnsupportedOperationException();
            if (recursive != null && recursive.isType() && !visited.contains(recursive.typeInfo())) {
                Map<NamedType, ParameterizedType> recursiveMap = ((ParameterizedTypeImpl) recursive)
                        .initialTypeParameterMap(visited);
                map.putAll(recursiveMap);
            }
            i++;
        }
        return map;
    }

    @Override
    public boolean isUnionType() {
        return !alternatives.isEmpty();
    }

    @Override
    public List<ParameterizedType> alternatives() {
        return alternatives;
    }

    // this type with other alternatives; an empty list gives the common supertype alone
    ParameterizedType withAlternatives(List<ParameterizedType> alternatives) {
        if (this.alternatives.equals(alternatives)) return this;
        return new ParameterizedTypeImpl(typeInfo, typeParameter, parameters, arrays, wildcard, nullable,
                annotations, component, pointers, alternatives);
    }

    /**
     * A union type {@code A | B} (#258). Normalized: nested unions are flattened, duplicates dropped, a null
     * alternative makes the union {@link NullableState#NULLABLE} rather than being one, and a single remaining
     * alternative is that type itself. Every part but the alternatives is {@code commonSupertype}'s, typically
     * {@code runtime.commonType} of the alternatives: code that does not ask {@link #isUnionType()} sees that
     * supertype.
     */
    public static ParameterizedType union(List<ParameterizedType> alternatives,
                                          java.util.function.BinaryOperator<ParameterizedType> commonType) {
        LinkedHashSet<ParameterizedType> flat = new LinkedHashSet<>();
        boolean nullable = false;
        for (ParameterizedType a : alternatives) {
            if (a.isTypeOfNullConstant()) {
                nullable = true;
            } else if (a.isUnionType()) {
                flat.addAll(a.alternatives());
                if (a.nullable() == NullableState.NULLABLE) nullable = true;
            } else {
                flat.add(a);
            }
        }
        if (flat.isEmpty()) throw new IllegalArgumentException("A union needs at least one alternative besides null");
        List<ParameterizedType> list = List.copyOf(flat);
        ParameterizedType result;
        if (list.size() == 1) {
            result = list.getFirst();
        } else {
            ParameterizedType common = list.stream().map(a -> (ParameterizedType) ((ParameterizedTypeImpl) a)
                    .withAlternatives(List.of())).reduce(commonType).orElseThrow();
            ParameterizedTypeImpl c = (ParameterizedTypeImpl) common;
            result = new ParameterizedTypeImpl(c.typeInfo, c.typeParameter, c.parameters, c.arrays, c.wildcard,
                    c.nullable, List.of(), null, c.pointers, list);
        }
        return nullable ? result.withNullable(NullableState.NULLABLE) : result;
    }

    @Override
    public String toString() {
        return (typeInfo != null ? "Type " : typeParameter != null ? "Type param " : "") + detailedString();
    }

    @Override
    public TypeInfo bestTypeInfo() {
        if (typeInfo != null) return typeInfo;
        if (typeParameter != null) {
            if (wildcard != null && wildcard.isExtends() && parameters.size() == 1) {
                return parameters.getFirst().bestTypeInfo();
            }
            TypeParameter definition;
            if (typeParameter.getOwner() != null) {
                int index = typeParameter.getIndex();
                if (typeParameter.getOwner().isLeft()) {
                    TypeInfo owner = typeParameter.getOwner().getLeft();
                    assert index >= 0 && index < owner.typeParameters().size();
                    definition = owner.typeParameters().get(index);
                } else {
                    MethodInfo owner = typeParameter.getOwner().getRight();
                    assert index >= 0 && index < owner.typeParameters().size();
                    definition = owner.typeParameters().get(index);
                }
                if (!definition.typeBounds().isEmpty()) {
                    // IMPROVE should be a joint type
                    return definition.typeBounds().getFirst().typeInfo();
                }
            } // else: in JFocus, we can temporarily have no owner during type generalization
        }
        return null;
    }

    @Override
    public ParameterizedType mostSpecific(Predefined runtime, TypeInfo primaryType, ParameterizedType other) {
        if (equals(other) || other == null) return this;
        if (isType() && typeInfo.isVoid()) return other;
        if (other.isType() && other.typeInfo().isVoid()) return this;
        if (isUnboundWildcard()) return other;
        if (other.isUnboundWildcard()) return this;
        if (isTypeParameter()) {
            if (other.isTypeParameter()) {
                // a type parameter in the primary type has priority over another one
                // IMPROVE change this to a hierarchy rather than primary vs other
                if (primaryType.equals(other.typeParameter().primaryType())) return other;
                return this;
            }
            return other;
        }
        if (other.isTypeParameter() && !isTypeParameter()) return this;

        if (isBoxedExcludingVoid() && other.isPrimitiveExcludingVoid()) return other;
        if (other.isBoxedExcludingVoid() && isPrimitiveExcludingVoid()) return this;

        if (runtime.isAssignableFrom(this, other)) {
            return other;
        }
        return this;
    }

    /*
    HashMap<K, V> implements Map<K, V>
    Given Map<K, V>, go from abstract to concrete (HM:K to Map:K, HM:V to Map:V)
    */
    @Override
    public Map<NamedType, ParameterizedType> forwardTypeParameterMap() {
        if (!isType()) return Map.of();
        if (parameters.isEmpty()) return Map.of();
        ParameterizedType originalType = typeInfo.asParameterizedType(); // Map:K, Map:V
        assert originalType.parameters().size() == parameters.size();
        int i = 0;
        // linkedHashMap to maintain an order for testing
        Map<NamedType, ParameterizedType> map = new LinkedHashMap<>();
        for (ParameterizedType parameter : originalType.parameters()) {
            ParameterizedType p = parameters.get(i);
            if (p.isTypeParameter()) {
                map.put(p.typeParameter(), parameter);
            }
            i++;
        }
        return map;
    }

    /**
     * IMPORTANT: code copied from MethodTypeParameterMap
     *
     * @param translate the map to be applied on the type parameters of this
     * @return a newly created ParameterizedType
     */
    @Override
    public ParameterizedType applyTranslation(PredefinedWithoutParameterizedType predefined,
                                              Map<NamedType, ParameterizedType> translate) {
        if (!alternatives.isEmpty()) {
            // a union: its common supertype and each alternative (#258)
            ParameterizedType common = withAlternatives(List.of()).applyTranslation(predefined, translate);
            List<ParameterizedType> translatedAlternatives = alternatives.stream()
                    .map(a -> a.applyTranslation(predefined, translate)).toList();
            return ((ParameterizedTypeImpl) common).withAlternatives(translatedAlternatives);
        }
        Map<NamedType, ParameterizedType> translateExpanded = expandSToU(translate);
        ParameterizedType translated = applyTranslation(predefined, translateExpanded, new HashSet<>());
        TypeParameter ttp = translated.typeParameter();
        // S extends T, and we can translate T into a concrete type V then we map to ? extends V
        // see TestMethodCall13,6; TestMethodCall8,2
        if (ttp != null && !ttp.typeBounds().isEmpty() && ttp.typeBounds().getFirst().typeParameter() != null) {
            List<ParameterizedType> translatedTypeBounds = ttp.typeBounds()
                    .stream().map(tb -> tb.applyTranslation(predefined, translate)).toList();
            if (translatedTypeBounds.getFirst().typeInfo() != null) {
                return new ParameterizedTypeImpl(translatedTypeBounds.getFirst().typeInfo(), WildcardEnum.EXTENDS);
            }
        }
        return translated;
    }

    /*
    when we must translate type parameter U, and we know that S extends U has a value,
    we assign this value to U as well. See TestMethodCall3,7
     */
    private Map<NamedType, ParameterizedType> expandSToU(Map<NamedType, ParameterizedType> translate) {
        if (translate.isEmpty()) return translate; // short-cut
        Map<NamedType, ParameterizedType> res = new HashMap<>(translate);
        while (true) {
            Map<NamedType, ParameterizedType> add = new HashMap<>();
            res.forEach((nt, pt) -> {
                if (nt instanceof TypeParameter s && !s.typeBounds().isEmpty()
                    && s.typeBounds().stream().noneMatch(stb -> stb.typeParameter() != null
                                                                && res.containsKey(stb.typeParameter()))) {
                    s.typeBounds().stream()
                            .filter(stb -> stb.typeParameter() != null)
                            .forEach(stb -> add.put(stb.typeParameter(), pt));
                }
            });
            if (add.isEmpty()) break;
            res.putAll(add);
        }
        return res;
    }

    /*
    Mono<R> is to be translated
    the translation map maps R -> Function<Object, ? extends Mono<? extends R>>
     */
    private ParameterizedType applyTranslation(PredefinedWithoutParameterizedType primitives,
                                               Map<NamedType, ParameterizedType> translate,
                                               Set<ParameterizedType> alreadyTranslated) {
        if (translate.isEmpty()) return this;
        ParameterizedType pt = this;
        if (pt.isTypeParameter()) {
            boolean add = false;
            // we must have some form of cycle protection; when K->V and V->K;; TestTypeParameter,7 as an example
            Set<ParameterizedType> reached = new HashSet<>();
            while (pt.isTypeParameter() && translate.containsKey(pt.typeParameter())) {
                ParameterizedType newPt = translate.get(pt.typeParameter());
                if (newPt.equals(pt) || newPt.isTypeParameter() && pt.typeParameter().equals(newPt.typeParameter())) {
                    break;
                }
                // see TestApplyTranslation,1: SELF references; see also TestMethodCall8,4
                if (newPt.typeInfo() != null && pt.typeParameter().getOwner().isLeft()
                    && newPt.typeInfo().equals(pt.typeParameter().getOwner().getLeft())
                    && pt.typeParameter().typeBounds().size() > pt.typeParameter().getIndex()
                    && pt.typeParameter().getOwner().getLeft().equals(pt.typeParameter().typeBounds()
                        .get(pt.typeParameter().getIndex()).typeInfo())) {

                    pt = selfReference(primitives, translate, pt, newPt);
                    break;
                }
                if (reached.add(newPt)) {
                    pt = newPt;
                    add = true;
                } else {
                    break;
                }
            }
            // we want to add this.arrays only once, and only when there was a translation (MethodCall_61)
            if (add) {
                pt = pt.copyWithArrays(pt.arrays() + arrays);
            }
        }
        // see MethodCall_60,_61,_62
        final ParameterizedType stablePt = pt;
        if (stablePt.parameters().isEmpty()) return stablePt;
        List<ParameterizedType> recursivelyMappedParameters = stablePt.parameters().stream()
                .map(x -> {
                    if (x == stablePt || x == this) return stablePt;
                    if (alreadyTranslated.contains(x)) return WILDCARD_PARAMETERIZED_TYPE;
                    Set<ParameterizedType> addToAlreadyTranslated = Stream.concat(Stream.of(x),
                            alreadyTranslated.stream()).collect(Collectors.toUnmodifiableSet());
                    return ((ParameterizedTypeImpl) x).applyTranslation(primitives, translate, addToAlreadyTranslated);
                })
                .map(x -> x.ensureBoxed(primitives))
                .collect(Collectors.toList());
        if (stablePt.typeInfo() == null && stablePt.isIntersectionType()) {
            /*
             maddi#260: an intersection as a declared type (a front end for another language may give a parameter
             A & B), or one a type parameter translated into: the intersection of its translated parts, with the type
             parameter and wildcard it had.
             */
            return new ParameterizedTypeImpl(null, stablePt.typeParameter(), recursivelyMappedParameters,
                    stablePt.arrays(), stablePt.wildcard(), NullableState.UNSPECIFIED, List.of(), null,
                    stablePt.pointers(), List.of());
        }
        if (stablePt.typeInfo() == null) {
            throw new UnsupportedOperationException("? input " + stablePt + " has no type");
        }
        return new ParameterizedTypeImpl(stablePt.typeInfo(), null, recursivelyMappedParameters, arrays, wildcard,
                NullableState.UNSPECIFIED, List.of(), null, pointers, List.of());
    }

    private static ParameterizedType selfReference(PredefinedWithoutParameterizedType primitives, Map<NamedType, ParameterizedType> translate, ParameterizedType pt, ParameterizedType newPt) {
        List<ParameterizedType> allTypeParams = new ArrayList<>();
        ParameterizedType formal = pt.typeParameter().getOwner().getLeft().asParameterizedType();
        for (ParameterizedType fpt : formal.parameters()) {
            if (fpt.isTypeParameter()) {
                ParameterizedType add;
                if (fpt.typeParameter().equals(pt.typeParameter())) {
                    if (newPt.wildcard() != null && newPt.wildcard().isExtends()) {
                        add = primitives.parameterizedTypeWildcard();
                    } else if (newPt.parameters().size() > fpt.typeParameter().getIndex()) {
                        add = newPt.parameters().get(fpt.typeParameter().getIndex());
                    } else {
                        throw new UnsupportedOperationException("NYI");
                    }
                } else {
                    add = translate.get(fpt.typeParameter());
                }
                allTypeParams.add(add);
            } else {
                throw new UnsupportedOperationException("?");
            }
        }
        pt = formal.withParameters(allTypeParams);
        return pt;
    }

    @Override
    public ParameterizedType rewire(InfoMapView infoMap, Map<TypeParameter, TypeParameter> rewiredTypeParameters) {
        // once per instance and rewire: DetailedSources finds a type's source under this very instance (InfoMapView#rewired)
        return infoMap.rewired(this, () -> rewireUncached(infoMap, rewiredTypeParameters));
    }

    private ParameterizedType rewireUncached(InfoMapView infoMap,
                                             Map<TypeParameter, TypeParameter> rewiredTypeParameters) {
        /*
         ⚠ EVERY PART, not only the type and its parameters. This used to build the copy from type, parameters, arrays
         and wildcard alone, so a rewired type lost its type-use annotations ('Statement.@NotNull StatementType'
         became 'Statement.StatementType'), its nullable state and an annotated array component -- found by the
         rewire driver's oracle on fernflower (docs/design/incremental-and-overlay.md).
         */
        List<AnnotationExpression> rewiredAnnotations = annotations.isEmpty() ? annotations : annotations.stream()
                .map(ae -> (AnnotationExpression) ae.rewire(infoMap)).toList();
        ParameterizedType rewiredComponent = component == null ? null
                : component.rewire(infoMap, rewiredTypeParameters);
        List<ParameterizedType> rewiredAlternatives = alternatives.isEmpty() ? alternatives : alternatives.stream()
                .map(a -> a.rewire(infoMap, rewiredTypeParameters)).toList();
        if (typeInfo != null) {
            TypeInfo rewired = infoMap.typeInfo(typeInfo);
            List<ParameterizedType> rewiredParameters = parameters.stream()
                    .map(pt -> pt.rewire(infoMap, rewiredTypeParameters)).toList();
            return new ParameterizedTypeImpl(rewired, null, rewiredParameters, arrays, wildcard, nullable,
                    rewiredAnnotations, rewiredComponent, pointers, rewiredAlternatives);
        }
        if (typeParameter != null) {
            assert parameters.isEmpty();
            /*
            The two-argument rewire, so the map of already-rewired parameters is CARRIED rather than
            recreated. Element#rewire(infoMap) starts an empty one, which is right at the top of a traversal
            and wrong here: a type parameter is entered into the map before its bounds are rewired, so
            beginning afresh throws away the entry that makes a self-referential bound terminate. Mutually
            F-bounded parameters (`A extends Foo<B>`, `B extends Foo<A>`) then recurse until the stack ends
            -- measured on timefold-solver, whose config and score hierarchies are full of them.
             */
            TypeParameter rewiredTp = Objects.requireNonNullElseGet(rewiredTypeParameters.get(typeParameter),
                    () -> typeParameter.rewire(infoMap, rewiredTypeParameters));
            return new ParameterizedTypeImpl(null, rewiredTp, List.of(), arrays, wildcard, nullable,
                    rewiredAnnotations, rewiredComponent, pointers, rewiredAlternatives);
        }
        if (!alternatives.isEmpty() || !parameters.isEmpty()) {
            // an intersection, whose parts are the parameters; or a union whose common supertype is one: rewire both
            List<ParameterizedType> rewiredParameters = parameters.stream()
                    .map(pt -> pt.rewire(infoMap, rewiredTypeParameters)).toList();
            return new ParameterizedTypeImpl(null, null, rewiredParameters, arrays, wildcard, nullable,
                    rewiredAnnotations, rewiredComponent, pointers, rewiredAlternatives);
        }
        return this;
    }

    @Override
    public boolean isMathematicallyInteger() {
        return plain() && typeInfo != null && (
                typeInfo.isByte() || typeInfo.isBoxedByte() ||
                typeInfo.isShort() || typeInfo.isBoxedShort() ||
                typeInfo.isInt() || typeInfo.isInteger() ||
                typeInfo.isLong() || typeInfo.isBoxedLong() ||
                // maddi#266: their arithmetic wraps too, so that u - v > 0 is not u > v
                typeInfo.isUnsigned() || typeInfo.isUnsignedBox() ||
                typeInfo.isChar() || typeInfo.isCharacter());
    }

    @Override
    public ParameterizedType withWildcard(Wildcard wildcard) {
        return new ParameterizedTypeImpl(typeInfo, typeParameter, parameters, arrays, wildcard,
                nullable, annotations, null, pointers, alternatives);
    }

    @Override
    public ParameterizedType withParameters(List<ParameterizedType> parameters) {
        return new ParameterizedTypeImpl(typeInfo, typeParameter, parameters, arrays, wildcard,
                nullable, annotations, null, pointers, alternatives);
    }

    @Override
    public boolean isNoTypeGivenInLambda() {
        return this == NO_TYPE_GIVEN_IN_LAMBDA;
    }


    // initially implemented to ensure that a NULL type doesn't overwrite a valid type, see Lambda_17
    @Override
    public ParameterizedType bestDefined(ParameterizedType other) {
        if (typeInfo != null && other.typeInfo() == null) return this;
        if (other.typeInfo() != null && typeInfo == null) return other;
        if (typeInfo != null) {
            return this; // TODO? should we go recursively?
        }
        if (typeParameter != null && other.typeParameter() == null) return this;
        if (typeParameter == null && other.typeParameter() != null) return other;
        return this;// doesn't matter anymore
    }

    /*
  Let A, B be a type rather than a type parameter.
  A -> A
  A<T extends B> -> A<B>
  T extends A -> return A
  T extends Comparable<? super T> -> return Comparable, remove the T
  T === T extends Object -> return JLO

  when there are multiple type bounds,
   */
    public List<ParameterizedType> replaceByTypeBounds() {
        return replaceByTypeBounds(new HashSet<>());
    }

    /*
    MethodCall_32,_36,46,_47 show why this method is relatively complicated
     */
    private List<ParameterizedType> replaceByTypeBounds(Set<TypeParameter> remove) {
        if (typeInfo != null) {
            if (parameters.isEmpty()) {
                return List.of(this);
            }
            // the translation collector detects !=; returns 'parameters 'when there are no differences in the list
            List<ParameterizedType> updatedParameters = parameters.stream()
                    .filter(pt -> pt.typeParameter() == null || !remove.contains(pt.typeParameter()))
                    .flatMap(p -> ((ParameterizedTypeImpl) p).replaceByTypeBounds(remove).stream())
                    .collect(TranslationMap.staticToList(parameters));
            if (updatedParameters == parameters) {
                return List.of(this);
            }
            return List.of(new ParameterizedTypeImpl(typeInfo, updatedParameters));
        }
        if (typeParameter != null) {
            List<ParameterizedType> typeBounds = typeParameter.typeBounds();
            if (typeBounds.isEmpty()) {
                // a type parameter without type bounds; we can keep that one; IsAssignableFrom can deal with it
                return List.of(this);
            }
            Set<TypeParameter> newRemove = Stream.concat(remove.stream(), Stream.of(typeParameter))
                    .collect(Collectors.toUnmodifiableSet());
            return typeBounds
                    .stream().filter(pt -> pt.typeParameter() == null || !remove.contains(pt.typeParameter()))
                    .flatMap(p -> ((ParameterizedTypeImpl) p).replaceByTypeBounds(newRemove).stream())
                    .map(p -> p.copyWithArrays(arrays))
                    .collect(TranslationMap.staticToList(typeBounds));
        }
        return List.of(this);
    }

    @Override
    public boolean hasTypeParameters() {
        if (typeParameter != null) return true;
        if (typeInfo != null) {
            return parameters.stream().anyMatch(ParameterizedType::hasTypeParameters);
        }
        return false;
    }

    @Override
    public ParameterizedType replaceTypeParameter(TypeParameter oldTp, TypeParameter newPt) {
        if (oldTp.equals(typeParameter)) return new ParameterizedTypeImpl(null, newPt, List.of(), arrays, null,
                NullableState.UNSPECIFIED, List.of(), null, pointers, List.of());
        if (!parameters.isEmpty()) {
            return withParameters(parameters.stream().map(pt -> pt.replaceTypeParameter(oldTp, newPt)).toList());
        }
        return this;
    }

    @Override
    public boolean isJavaUtilList() {
        TypeInfo bestType = bestTypeInfo();
        return bestType != null
               && ("java.util.List".equals(bestType.fullyQualifiedName()) || bestType.superTypesExcludingJavaLangObject().stream()
                .anyMatch(ti -> "java.util.List".equals(ti.fullyQualifiedName())));
    }

    @Override
    public Map<NamedType, ParameterizedType> formalToConcrete(ParameterizedType concrete) {
        Map<NamedType, ParameterizedType> res = new HashMap<>();
        formalToConcrete(this, concrete, res);
        return res;
    }

    private static void formalToConcrete(ParameterizedType formal, ParameterizedType concrete, Map<NamedType, ParameterizedType> res) {
        if (formal.typeParameter() != null && !formal.equals(concrete)) {
            // see TestMethodCall7,7, method2 for an example where both are present, and bestDefined needs to intervene
            assert formal.typeParameter() != null;
            assert concrete != null;
            res.merge(formal.typeParameter(), concrete, ParameterizedType::bestDefined);
        } else {
            int i = 0;
            for (ParameterizedType parameter : formal.parameters()) {
                if (i >= concrete.parameters().size()) break;
                formalToConcrete(parameter, concrete.parameters().get(i), res);
                ++i;
            }
        }
    }

    @Override
    public boolean typeBoundsAreSet(Set<TypeParameter> visited) {
        if (typeParameter != null && !visited.contains(typeParameter)) {
            // pass `visited` on; the no-argument overload would start a fresh guard and never terminate
            // on a mutual F-bound
            return typeParameter.typeBoundsAreSet(visited);
        }
        for (ParameterizedType param : parameters) {
            if (!param.typeBoundsAreSet(visited)) return false;
        }
        return true;
    }
}
