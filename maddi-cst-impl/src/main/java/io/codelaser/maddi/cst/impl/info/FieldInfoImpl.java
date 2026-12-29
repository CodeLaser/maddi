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
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;

import io.codelaser.maddi.annotation.NotModified;
import io.codelaser.maddi.cst.api.analysis.PropertyValueMap;
import io.codelaser.maddi.cst.api.analysis.Value;
import io.codelaser.maddi.cst.api.element.*;
import io.codelaser.maddi.cst.api.expression.AnnotationExpression;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.info.*;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.translate.TranslationMap;
import io.codelaser.maddi.cst.api.type.NullableState;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.DescendMode;
import io.codelaser.maddi.cst.api.variable.Variable;
import io.codelaser.maddi.cst.impl.analysis.PropertyImpl;
import io.codelaser.maddi.cst.impl.analysis.ValueImpl;
import io.codelaser.maddi.support.EventuallyFinal;
import io.codelaser.maddi.support.SetOnce;

public class FieldInfoImpl extends InfoImpl implements FieldInfo {

    private final String name;
    private final boolean isStatic;
    // variable until the commit: FieldInspectionImpl.Builder.setType may replace it before then (maddi#145)
    private final EventuallyFinal<ParameterizedType> type;
    private final String fullyQualifiedName;
    private final TypeInfo owner;
    private final EventuallyFinal<FieldInspection> inspection;

    public FieldInfoImpl(String name, boolean isStatic, ParameterizedType type, TypeInfo owner) {
        this.name = name;
        this.isStatic = isStatic;
        this.type = new EventuallyFinal<>();
        this.type.setVariable(Objects.requireNonNull(type));
        this.fullyQualifiedName = owner.fullyQualifiedName() + "." + name;
        this.owner = owner;
        inspection = new EventuallyFinal<>();
        inspection.setVariable(new FieldInspectionImpl.Builder(this));
    }

    @Override
    public String info() {
        return "field";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof FieldInfoImpl fieldInfo)) return false;
        Object id = identity.getOrDefaultNull();
        Object otherId = fieldInfo.identity.getOrDefaultNull();
        if (id != null || otherId != null) return id != null && id.equals(otherId);
        return fullyQualifiedName.equals(fieldInfo.fullyQualifiedName)
               // note: the primitive types have no source set
               && Objects.equals(owner.compilationUnit().sourceSet(), fieldInfo.owner.compilationUnit().sourceSet());
    }

    @Override
    public String toString() {
        return fullyQualifiedName;
    }

    @Override
    public int hashCode() {
        Object id = identity.getOrDefaultNull();
        return id != null ? id.hashCode() : Objects.hashCode(fullyQualifiedName);
    }

    // a client's identity (FieldInfo#identity): when either side carries one, equality and hash follow it. Set once,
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

    public boolean hasBeenCommitted() {
        return inspection.isFinal();
    }

    @Override
    public TypeInfo typeInfo() {
        return owner;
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
    public TypeInfo owner() {
        return owner;
    }

    @Override
    public ParameterizedType type() {
        return type.get();
    }

    @Override
    public String fullyQualifiedName() {
        return fullyQualifiedName;
    }

    @Override
    public String descriptor() {
        return owner.descriptor() + ":" + name;
    }

    /**
     * As recorded when the field was created. Deliberately <b>not</b> "or the owner is an interface", though JLS
     * 9.3 makes every real interface field implicitly {@code public static final}: maddi also models synthetic
     * <i>instance</i> fields on interface types — {@code CreateSyntheticFieldsForGetSet} attaches
     * {@code _synthetic_list} to {@code java.util.List} with {@code isStatic == false} on purpose, so that a
     * {@link io.codelaser.maddi.cst.api.variable.FieldReference} to it keeps its scope and two lists' elements
     * stay different variables. An accessor cannot tell that apart from a constant, so the implicit-static rule is
     * applied where the declaration is read instead ({@code ScanCompilationUnit.field}).
     */
    @Override
    public boolean isStatic() {
        return isStatic;
    }

    /**
     * JLS 9.3, 9.6.1: the constants of an interface or annotation type are final, also when the modifiers, which are
     * those written, do not say so. {@link #isStatic()} tells them from the synthetic instance fields that maddi
     * attaches to an interface.
     */
    @Override
    public boolean isFinal() {
        return inspection.get().fieldModifiers().contains(FieldModifierEnum.FINAL)
               || isStatic && (owner.isInterface() || owner.isAnnotation());
    }

    @Override
    public boolean isTransient() {
        return inspection.get().fieldModifiers().contains(FieldModifierEnum.TRANSIENT);
    }

    @Override
    public boolean isVolatile() {
        return inspection.get().fieldModifiers().contains(FieldModifierEnum.VOLATILE);
    }

    @Override
    public List<AnnotationExpression> annotations() {
        return inspection.get().annotations();
    }

    @Override
    public JavaDoc javaDoc() {
        return inspection.get().javaDoc();
    }

    @Override
    public boolean isPropertyNotNull() {
        if (type().isPrimitiveExcludingVoid()) return true;
        return analysis().getOrDefault(PropertyImpl.NULLABILITY_FIELD, ValueImpl.NullabilityImpl.UNSPECIFIED).state()
               == NullableState.NONNULL;
    }

    @Override
    public Access access() {
        return inspection.get().access();
    }

    @Override
    public boolean isPropertyFinal() {
        if (isFinal()) return true;
        // JLS 9.3: every field declaration in the body of an interface is implicitly public, static, final --
        // the modifier list only carries what was written, so an interface constant without the keyword
        // (String CONSTRUCTOR_NAME = "<init>") must not read as assignable
        if (owner.isInterface()) return true;
        return analysis().getOrDefault(PropertyImpl.FINAL_FIELD, ValueImpl.BoolImpl.FALSE).isTrue();
    }

    @Override
    public boolean isIgnoreModifications() {
        return analysis().getOrDefault(PropertyImpl.IGNORE_MODIFICATIONS_FIELD, ValueImpl.BoolImpl.FALSE).isTrue();
    }

    @Override
    public int complexity() {
        return 1 + inspection.get().initializer().complexity();
    }

    @Override
    public void visit(Predicate<Element> predicate) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void visit(Visitor visitor) {
        throw new UnsupportedOperationException();
    }

    // a reader over the inspection face: any receiver modification happens before the inspection commit
    @NotModified(after = "inspection")
    @Override
    public OutputBuilder print(Qualification qualification) {
        return print(qualification, false);
    }

    @Override
    public OutputBuilder print(Qualification qualification, boolean asParameter) {
        return new FieldPrinterImpl(this, false).print(qualification, asParameter);
    }

    @Override
    public Stream<Variable> variables(DescendMode descendMode) {
        throw new UnsupportedOperationException();
    }

    // a reader over the inspection face: any receiver modification happens before the inspection commit
    @NotModified(after = "inspection")
    @Override
    public Stream<TypeReference> typesReferenced(Predicate<Element> predicate) {
        if (reject(predicate)) return Stream.of();
        Expression initializer = inspection.get().initializer();
        Stream<TypeReference> fromAnnotations = annotations().stream().flatMap(annotationExpression -> annotationExpression.typesReferenced(predicate));
        Stream<TypeReference> fromInitializer = initializer == null ? Stream.of() : initializer.typesReferenced(predicate);
        Stream<TypeReference> fromJavaDoc = javaDoc() == null ? Stream.of() : javaDoc().typesReferenced(predicate);
        return Stream.concat(fromAnnotations,
                Stream.concat(type().typesReferenced(TypeReferenceNature.EXPLICIT,
                                source() == null ? null : source().detailedSources()),
                        Stream.concat(fromJavaDoc, fromInitializer)));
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
    public FieldInfo.Builder builder() {
        assert inspection.isVariable();
        return (FieldInfo.Builder) inspection.get();
    }

    void setTypeBeforeCommit(ParameterizedType type) {
        if (inspection.isFinal()) {
            throw new UnsupportedOperationException("Field " + fullyQualifiedName + " has been committed");
        }
        this.type.setVariable(Objects.requireNonNull(type));
    }

    public void commit(FieldInspectionImpl fieldInspection) {
        type.setFinal(type.get());
        inspection.setFinal(fieldInspection);
    }

    @Override
    public Set<FieldModifier> modifiers() {
        return inspection.get().fieldModifiers();
    }

    @Override
    public Expression initializer() {
        return inspection.get().initializer();
    }

    @Override
    public PropertyValueMap analysisOfInitializer() {
        return inspection.get().analysisOfInitializer();
    }

    @Override
    public boolean isSynthetic() {
        return inspection.get().isSynthetic();
    }

    @Override
    public boolean hasBeenInspected() {
        return inspection.isFinal();
    }

    @Override
    public List<FieldInfo> translate(TranslationMap translationMap) {
        Expression init = initializer();
        Expression tInit = init.translate(translationMap);
        TypeInfo tOwner = translationMap.translateType(owner.asSimpleParameterizedType()).typeInfo();
        ParameterizedType tType = translationMap.translateType(type());

        if (tOwner != owner || tInit != init || tType != type() || !analysis().isEmpty() && translationMap.isClearAnalysis()) {
            FieldInfoImpl newField = new FieldInfoImpl(name, isStatic, tType, tOwner);
            newField.builder()
                    .setInitializer(tInit)
                    .setSynthetic(isSynthetic())
                    // without these, 'private @Nullable S last;' loses its annotation (and with it, possibly its import)
                    .addAnnotations(annotations())
                    .addComments(comments())
                    .setJavaDoc(javaDoc())
                    .setSource(source());
            modifiers().forEach(newField.builder()::addFieldModifier);
            newField.builder().computeAccess();
            newField.builder().commit();
            if (!translationMap.isClearAnalysis()) {
                newField.analysis().setAll(analysis());
            }
            return translationMap.postTranslationHandler(this, List.of(newField));
        }
        return List.of(this);
    }

    @Override
    public FieldInfo withOwnerVariableBuilder(TypeInfo newOwner) {
        FieldInfoImpl fi = new FieldInfoImpl(name, isStatic, type(), newOwner);
        fi.inspection.setVariable(new FieldInspectionImpl.Builder(fi, inspection.get()));
        return fi;
    }

    /** This field, as seen through {@code newOwner}, which inherits it, with {@code newType}: its declaration's
     * inspection, committed. See {@code InfoMapImpl.reownedInheritedField}. */
    FieldInfo reowned(TypeInfo newOwner, ParameterizedType newType) {
        FieldInfoImpl fi = new FieldInfoImpl(name, isStatic, newType, newOwner);
        if (inspection.isFinal()) {
            fi.inspection.setFinal(inspection.get());
        } else {
            fi.inspection.setVariable(inspection.get());
        }
        return fi;
    }

    @Override
    public FieldInfo withOwner(TypeInfo newOwner) {
        if (owner != newOwner) {
            FieldInfoImpl fi = new FieldInfoImpl(name, isStatic, type(), newOwner);
            if (inspection.isFinal()) {
                fi.inspection.setFinal(inspection.get());
            } else {
                fi.inspection.setVariable(inspection.get());
            }
            return fi;
        }
        return this;
    }

    @Override
    public boolean isUnmodified() {
        return analysis().getOrDefault(PropertyImpl.UNMODIFIED_FIELD, ValueImpl.BoolImpl.FALSE).isTrue();
    }

    @Override
    public boolean isStructurallyUnmodified() {
        Value.Bool structural = analysis().getOrNull(PropertyImpl.STRUCTURALLY_UNMODIFIED_FIELD, ValueImpl.BoolImpl.class);
        return structural != null ? structural.isTrue() : isUnmodified();
    }

    @Override
    public void rewirePhase3(InfoMap infoMap) {
        FieldInfo rewiredField = infoMap.fieldInfo(this);
        FieldInfo.Builder builder = rewiredField.builder()
                .addAnnotations(annotations().stream()
                        .map(a -> (AnnotationExpression) a.rewire(infoMap)).toList())
                .addComments(comments().stream().map(c -> c.rewire(infoMap)).toList())
                .setJavaDoc(javaDoc() == null ? null : (JavaDoc) javaDoc().rewire(infoMap))
                .setSource(rewireSource(infoMap));
        // carry the opted-in analysis (see Property.carryOnRewire); inert until a property opts in
        rewiredField.analysis().setAll(analysis().rewire(infoMap));
        // a field of an analysis-made type (a container of the link engine, VirtualFieldTranslationMapImpl) need not
        // have been committed: the copy stays as the original is, uncommitted, without an initializer (maddi#238)
        if (!hasBeenInspected()) return;
        builder.setInitializer(initializer().rewire(infoMap)).commit();
        // and the initializer's, where prep keeps the initializer expression's VARIABLE_DATA
        rewiredField.analysisOfInitializer().setAll(analysisOfInitializer().rewire(infoMap));
    }

    @Override
    public Element rewire(InfoMapView infoMap) {
        throw new UnsupportedOperationException("Must use the infoMap.fieldInfo() method");
    }
}
