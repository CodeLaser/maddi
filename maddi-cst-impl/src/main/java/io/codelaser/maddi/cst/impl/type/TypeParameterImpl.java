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
import java.util.function.Predicate;
import java.util.stream.Stream;

import io.codelaser.maddi.annotation.NotModified;
import io.codelaser.maddi.annotation.rare.IgnoreModifications;
import io.codelaser.maddi.cst.api.analysis.PropertyValueMap;
import io.codelaser.maddi.cst.api.element.*;
import io.codelaser.maddi.cst.api.expression.AnnotationExpression;
import io.codelaser.maddi.cst.api.info.*;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.translate.TranslationMap;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.DescendMode;
import io.codelaser.maddi.cst.api.variable.Variable;
import io.codelaser.maddi.cst.impl.analysis.PropertyValueMapImpl;
import io.codelaser.maddi.cst.impl.element.ElementImpl;
import io.codelaser.maddi.cst.impl.info.InfoImpl;
import io.codelaser.maddi.cst.impl.info.TypeParameterInspection;
import io.codelaser.maddi.cst.impl.info.TypeParameterInspectionImpl;
import io.codelaser.maddi.cst.impl.output.*;
import io.codelaser.maddi.support.Either;
import io.codelaser.maddi.support.EventuallyFinal;

public class TypeParameterImpl extends InfoImpl implements TypeParameter {
    private final int index;
    private final String name;
    private final Either<TypeInfo, MethodInfo> owner;
    private final EventuallyFinal<TypeParameterInspection> inspection = new EventuallyFinal<>();
    // Manual hidden content: derived analyzer metadata, orthogonal to this type parameter's immutability.
    // TypeParameterImpl overrides analysis() to return this own store rather than the one inherited from InfoImpl;
    // @IgnoreModifications gives it the same treatment for the same reason. See road-to-immutability section 050.
    @IgnoreModifications
    private final PropertyValueMap analysis = new PropertyValueMapImpl();
    // hashCode(), cached once the owner's is final; see ParameterizedTypeImpl.hashCode()
    @IgnoreModifications
    private int hash;
    @IgnoreModifications
    private boolean hashIsZero;

    public TypeParameterImpl(int index, String name, Either<TypeInfo, MethodInfo> owner) {
        this.index = index;
        this.name = name;
        this.owner = owner;
        this.inspection.setVariable(new TypeParameterInspectionImpl.Builder(this));
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof TypeParameterImpl that)) return false;
        return getIndex() == that.getIndex() && Objects.equals(getOwner(), that.getOwner());
    }

    @Override
    public int hashCode() {
        // Objects.hash(getIndex(), getOwner()), without its argument array; cached once the owner's hash is final:
        // a type's always, a method's once it is inspected (its fully qualified name is the inspection's)
        int h = hash;
        if (h != 0 || hashIsZero) return h;
        h = 31 * (31 + index) + Objects.hashCode(owner);
        if (hashStable(owner)) {
            if (h == 0) hashIsZero = true;
            else hash = h;
        }
        return h;
    }

    private static boolean hashStable(Either<TypeInfo, MethodInfo> owner) {
        return owner != null && (owner.isLeft() || owner.getRight().hasBeenInspected());
    }

    boolean hashStable() {
        hashCode();
        return hash != 0 || hashIsZero;
    }

    public void commit(TypeParameterInspection typeParameterInspection) {
        this.inspection.setFinal(typeParameterInspection);
    }

    @Override
    public boolean hasBeenInspected() {
        return this.inspection.isFinal();
    }

    @Override
    public int complexity() {
        return 0;
    }

    @Override
    public List<Comment> comments() {
        return inspection.get().comments();
    }

    // builds a fresh mirror; receiver reads go through the inspection face only
    @NotModified(after = "inspection")
    @Override
    public TypeParameter rewire(InfoMapView infoMap) {
        return rewire(infoMap, new HashMap<>());
    }

    @Override
    public TypeParameter rewire(InfoMapView infoMap, Map<TypeParameter, TypeParameter> done) {
        TypeParameter inProgress = done.get(this);
        if (inProgress != null) return inProgress;
        return infoMap.rewired(this, () -> rewireUncached(infoMap, done));
    }

    private TypeParameter rewireUncached(InfoMapView infoMap, Map<TypeParameter, TypeParameter> done) {
        Either<TypeInfo, MethodInfo> rewiredOwner = owner.isLeft()
                ? Either.left(infoMap.typeInfo(owner.getLeft()))
                : Either.right(infoMap.methodInfo(owner.getRight()));
        List<AnnotationExpression> rewiredAnnotations = annotations().stream()
                .map(ae -> (AnnotationExpression) ae.rewire(infoMap)).toList();
        TypeParameter rewired = new TypeParameterImpl(index, name, rewiredOwner);
        done.put(this, rewired);
        infoMap.registerRewired(this, rewired); // before the bounds, which may name this parameter again
        List<ParameterizedType> rewiredTypeBounds = typeBounds().stream()
                .map(pt -> pt.rewire(infoMap, done)).toList();
        TypeParameter.Builder b = rewired.builder().setSource(rewireSource(infoMap)).addAnnotations(rewiredAnnotations)
                .setTypeBounds(rewiredTypeBounds).setVariance(variance());
        constraints().forEach(b::addConstraint);
        b.commit();
        return rewired;
    }

    @Override
    public Source source() {
        return inspection.get().source();
    }

    @Override
    public void visit(Predicate<Element> predicate) {
        predicate.test(this);
    }

    @Override
    public void visit(Visitor visitor) {
        visitor.beforeElement(this);
        visitor.afterElement(this);
    }

    @Override
    public Stream<Variable> variables(DescendMode descendMode) {
        return Stream.empty();
    }

    @Override
    public TypeParameter withOwnerVariableTypeBounds(MethodInfo methodInfo) {
        return withOwner(Either.right(methodInfo));
    }

    @Override
    public TypeParameter withOwnerVariableTypeBounds(TypeInfo typeInfo) {
        return withOwner(Either.left(typeInfo));
    }

    private TypeParameter withOwner(Either<TypeInfo, MethodInfo> owner) {
        TypeParameterImpl tpi = new TypeParameterImpl(getIndex(), simpleName(), owner);
        List<ParameterizedType> newBounds = typeBounds().stream()
                .map(pt -> pt.replaceTypeParameter(this, tpi)).toList();
        TypeParameter.Builder b = tpi.builder().setTypeBounds(newBounds).setSource(source())
                .addAnnotations(annotations()).setVariance(variance());
        constraints().forEach(b::addConstraint);
        return tpi;
    }

    @Override
    public TypeParameter.Builder builder() {
        assert inspection.isVariable();
        return (TypeParameter.Builder) inspection.get();
    }

    @Override
    public boolean typeBoundsAreSet(Set<TypeParameter> visited) {
        // already on the stack: the bounds are being verified higher up, so there is nothing to add here
        if (!visited.add(this)) return true;
        if (!inspection.get().typeBoundsAreSet()) return false;
        return inspection.get().typeBounds().stream().allMatch(pt -> pt.typeBoundsAreSet(visited));
    }

    @Override
    public int getIndex() {
        return index;
    }

    @Override
    public Either<TypeInfo, MethodInfo> getOwner() {
        return owner;
    }

    @Override
    public List<ParameterizedType> typeBounds() {
        return inspection.get().typeBounds();
    }

    @Override
    public Variance variance() {
        return inspection.get().variance();
    }

    @Override
    public Set<Constraint> constraints() {
        return inspection.get().constraints();
    }

    @Override
    public ParameterizedType asParameterizedType() {
        // NOTE: we do not add the type bounds
        return new ParameterizedTypeImpl(this, 0);
    }

    @Override
    public ParameterizedType asSimpleParameterizedType() {
        return new ParameterizedTypeImpl(this, 0);
    }

    // a reader over the inspection face: any receiver modification happens before the inspection commit
    @NotModified(after = "inspection")
    @Override
    public OutputBuilder print(Qualification qualification) {
        return print(qualification, true);
    }

    @Override
    public OutputBuilder print(Qualification qualification, boolean printTypeBounds) {
        OutputBuilder outputBuilder = new OutputBuilderImpl();
        List<AnnotationExpression> allAnnotations = Stream.concat(annotations().stream(),
                        qualification.decorator() == null ? Stream.of()
                                : qualification.decorator().annotations(this).stream())
                .toList();
        if (!allAnnotations.isEmpty()) {
            OutputBuilder ob = allAnnotations.stream().map(ae -> ae.print(qualification))
                    .collect(OutputBuilderImpl.joining(SpaceEnum.ONE));
            outputBuilder.add(ob).add(SpaceEnum.ONE);
        }
        outputBuilder.add(new TextImpl(name));
        if (!typeBounds().isEmpty() && printTypeBounds) {
            outputBuilder.add(SpaceEnum.ONE).add(KeywordImpl.EXTENDS).add(SpaceEnum.ONE);
            outputBuilder.add(typeBounds()
                    .stream()
                    // a bound is an upper bound by definition; the 'extends' keyword is already printed, so drop any
                    // leading wildcard the bound carries (bytecode models 'T extends X' as 'T extends ? extends X')
                    .map(pt -> ParameterizedTypePrinter.print(qualification, pt.withWildcard(null), false,
                            DiamondEnum.SHOW_ALL, false, false))
                    .collect(OutputBuilderImpl.joining(SymbolEnum.AND_TYPES)));
        }
        return outputBuilder;
    }

    @Override
    public String info() {
        return "typeParameter";
    }

    @Override
    public Access access() {
        throw new UnsupportedOperationException();
    }

    @Override
    public CompilationUnit compilationUnit() {
        return typeInfo().primaryType().compilationUnit();
    }

    @Override
    public String simpleName() {
        return name;
    }

    @Override
    public String fullyQualifiedName() {
        String ownerFqn = owner.isLeft() ? owner.getLeft().fullyQualifiedName() : owner.getRight().fullyQualifiedName();
        return ownerFqn + ":TP" + index;
    }

    @Override
    public String descriptor() {
        String ownerDesc = owner.isLeft() ? owner.getLeft().descriptor() : owner.getRight().descriptor();
        return ownerDesc + "[" + name + "]";
    }

    @Override
    public boolean isSynthetic() {
        return inspection.get().isSynthetic();
    }

    @Override
    public TypeInfo typeInfo() {
        return owner.isLeft() ? owner.getLeft() : owner.getRight().typeInfo();
    }

    @Override
    public JavaDoc javaDoc() {
        return null;
    }

    @Override
    public List<? extends Info> translate(TranslationMap translationMap) {
        return List.of();
    }

    @Override
    public String toString() {
        String shortOwner = owner.isLeft() ? owner.getLeft().simpleName()
                : owner.getRight().typeInfo().simpleName() + "." + owner.getRight().name();
        return simpleName() + "=TP#" + index + " in " + shortOwner;
    }

    @Override
    public String toStringWithTypeBounds() {
        return this + " " + typeBounds();
    }

    @Override
    public List<AnnotationExpression> annotations() {
        return inspection.get().annotations();
    }

    @Override
    public Stream<TypeReference> typesReferenced(TypeReferenceNature typeReferenceNature,
                                                 DetailedSources detailedSources,
                                                 Set<TypeParameter> visited) {
        assert visited != null : "Must be set in ParameterizedTypeImpl";
        if (visited.add(this)) {
            Stream<Element.TypeReference> s1 = annotations().stream().
                    flatMap(annotationExpression -> annotationExpression.typesReferenced(null));
            Stream<Element.TypeReference> s2 = typeBounds().stream()
                    .flatMap(pt -> pt.typesReferenced(typeReferenceNature, detailedSources, visited));
            Stream<Element.TypeReference> s3 = owner.isLeft()
                    ? Stream.of(new ElementImpl.TypeReference(owner.getLeft(), TypeReferenceNature.IMPLICIT,
                    null))
                    : Stream.of();
            return Stream.concat(s1, Stream.concat(s2, s3));
        }
        return Stream.of();
    }

    @Override
    public Stream<Element.TypeReference> typesReferenced(Predicate<Element> predicate) {
        if (reject(predicate)) return Stream.of();
        return typesReferenced(TypeReferenceNature.EXPLICIT, source() == null ? null :
                source().detailedSources(), new HashSet<>());
    }

    @Override
    public PropertyValueMap analysis() {
        return analysis;
    }
}
