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

package io.codelaser.maddi.cst.impl.expression;

import static io.codelaser.maddi.cst.api.element.Element.TypeReferenceNature.EXPLICIT;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.Stream;

import io.codelaser.maddi.cst.api.element.*;
import io.codelaser.maddi.cst.api.expression.*;
import io.codelaser.maddi.cst.api.info.InfoMapView;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.translate.TranslationMap;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.DescendMode;
import io.codelaser.maddi.cst.api.variable.Variable;
import io.codelaser.maddi.cst.impl.element.ElementImpl;
import io.codelaser.maddi.cst.impl.expression.util.ExpressionComparator;
import io.codelaser.maddi.cst.impl.expression.util.InternalCompareToException;
import io.codelaser.maddi.cst.impl.expression.util.PrecedenceEnum;
import io.codelaser.maddi.cst.impl.output.*;
import io.codelaser.maddi.cst.impl.type.ParameterizedTypeImpl;

public class AnnotationExpressionImpl extends ExpressionImpl implements AnnotationExpression {
    private final TypeInfo typeInfo;
    private final List<KV> keyValuePairs;
    private final List<ParameterizedType> typeArguments;

    public AnnotationExpressionImpl(List<Comment> comments, Source source, TypeInfo typeInfo, List<KV> keyValuePairs) {
        this(comments, source, typeInfo, keyValuePairs, List.of());
    }

    public AnnotationExpressionImpl(List<Comment> comments, Source source, TypeInfo typeInfo, List<KV> keyValuePairs,
                                    List<ParameterizedType> typeArguments) {
        super(comments, source, 1 + keyValuePairs.stream().mapToInt(kv -> kv.value().complexity()).sum());
        this.typeInfo = Objects.requireNonNull(typeInfo);
        this.keyValuePairs = Objects.requireNonNull(keyValuePairs);
        this.typeArguments = Objects.requireNonNull(typeArguments);
    }

    @Override
    public boolean equals(Object object) {
        if (!(object instanceof AnnotationExpression that)) return false;
        return Objects.equals(typeInfo, that.typeInfo()) && Objects.equals(keyValuePairs, that.keyValuePairs())
               && Objects.equals(typeArguments, that.typeArguments());
    }

    @Override
    public int hashCode() {
        return Objects.hash(typeInfo, keyValuePairs, typeArguments);
    }

    @Override
    public AnnotationExpression withKeyValuePair(String key, Expression value) {
        return new AnnotationExpressionImpl(comments(), source(), typeInfo,
                Stream.concat(Stream.of(new KVI(key, value)), keyValuePairs.stream()).toList(), typeArguments);
    }

    @Override
    public Expression withSource(Source source) {
        return new AnnotationExpressionImpl(comments(), source, typeInfo, keyValuePairs, typeArguments);
    }

    @Override
    public TypeInfo typeInfo() {
        return typeInfo;
    }

    @Override
    public List<ParameterizedType> typeArguments() {
        return typeArguments;
    }

    @Override
    public List<KV> keyValuePairs() {
        return keyValuePairs;
    }

    @Override
    public void visit(Predicate<Element> predicate) {
        if (predicate.test(this)) {
            keyValuePairs.forEach(kv -> kv.value().visit(predicate));
        }
    }

    @Override
    public void visit(Visitor visitor) {
        if (visitor.beforeExpression(this)) {
            keyValuePairs.forEach(kv -> kv.value().visit(visitor));
        }
        visitor.afterExpression(this);
    }

    @Override
    public OutputBuilder print(Qualification qualification) {
        OutputBuilder outputBuilder = new OutputBuilderImpl().add(TypeNameImpl.typeName(typeInfo,
                qualification.qualifierRequired(typeInfo), true));
        if (!keyValuePairs.isEmpty()) {
            boolean singleKvPair = keyValuePairs.size() == 1;
            outputBuilder.add(SymbolEnum.LEFT_PARENTHESIS)
                    .add(keyValuePairs.stream()
                            .map(kv ->
                                    new OutputBuilderImpl()
                                            .addIf(keyWritten(kv, singleKvPair), new TextImpl(kv.key()))
                                            .addIf(keyWritten(kv, singleKvPair), SymbolEnum.assignment("="))
                                            .add(kv.value().print(qualification)))
                            .collect(OutputBuilderImpl.joining(SymbolEnum.COMMA)))
                    .add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        return outputBuilder;
    }

    private static boolean keyWritten(KV kv, boolean single) {
        return !kv.keyIsDefault() || !single && !(kv instanceof Positional);
    }

    @Override
    public Stream<Variable> variables(DescendMode descendMode) {
        return Stream.empty();
    }

    public record KVI(String key, Expression value) implements AnnotationExpression.KV {
        @Override
        public boolean keyIsDefault() {
            return "value".equals(key);
        }

        @Override
        public KV translate(TranslationMap translationMap) {
            Expression tex = value.translate(translationMap);
            if (tex != value) return new KVI(key, tex);
            return this;
        }

        @Override
        public KV rewire(InfoMapView infoMap) {
            return new KVI(key, value.rewire(infoMap));
        }
    }

    /** A C# attribute's positional argument: written without its key, the constructor parameter's name (maddi#239). */
    public record Positional(String key, Expression value) implements AnnotationExpression.KV {
        @Override
        public boolean keyIsDefault() {
            return true;
        }

        @Override
        public KV translate(TranslationMap translationMap) {
            Expression tex = value.translate(translationMap);
            if (tex != value) return new Positional(key, tex);
            return this;
        }

        @Override
        public KV rewire(InfoMapView infoMap) {
            return new Positional(key, value.rewire(infoMap));
        }
    }

    public static class Builder extends ElementImpl.Builder<AnnotationExpression.Builder> implements AnnotationExpression.Builder {
        private TypeInfo typeInfo;
        private List<KV> keyValuePairs;
        private List<ParameterizedType> typeArguments = List.of();

        @Override
        public AnnotationExpression.Builder setTypeArguments(List<ParameterizedType> typeArguments) {
            this.typeArguments = List.copyOf(typeArguments);
            return this;
        }

        @Override
        public AnnotationExpression.Builder addKeyValuePair(String key, Expression value) {
            if (keyValuePairs == null) keyValuePairs = new ArrayList<>();
            keyValuePairs.add(new KVI(key, value));
            return this;
        }

        @Override
        public AnnotationExpression.Builder addPositionalArgument(String parameter, Expression value) {
            if (keyValuePairs == null) keyValuePairs = new ArrayList<>();
            keyValuePairs.add(new Positional(parameter, value));
            return this;
        }

        @Override
        public AnnotationExpression.Builder setKeyValuesPairs(List<KV> kvs) {
            this.keyValuePairs = kvs;
            return this;
        }

        @Override
        public AnnotationExpression.Builder setTypeInfo(TypeInfo typeInfo) {
            this.typeInfo = typeInfo;
            return this;
        }

        @Override
        public AnnotationExpression build() {
            return new AnnotationExpressionImpl(comments, source, typeInfo,
                    keyValuePairs == null ? List.of() : List.copyOf(keyValuePairs), typeArguments);
        }
    }

    @Override
    public boolean extractBoolean(String key) {
        return keyValuePairs.stream()
                .filter(kv -> key.equals(kv.key())).map(kv -> kv.value().isBoolValueTrue())
                .findFirst().orElse(false);
    }

    @Override
    public int[] extractIntArray(String key) {
        return keyValuePairs.stream()
                .filter(kv -> key.equals(kv.key()))
                .map(kv -> ((ArrayInitializer) kv.value()).expressions().stream()
                        .mapToInt(e -> ((IntConstant) e).constant()).toArray())
                .findFirst().orElse(null);
    }

    @Override
    public List<Float> extractFloatArray(String key) {
        return keyValuePairs.stream()
                .filter(kv -> key.equals(kv.key()))
                .map(kv -> ((ArrayInitializer) kv.value()).expressions().stream()
                        .map(e -> ((FloatConstant) e).constant()).toList())
                .findFirst().orElse(null);
    }

    @Override
    public String[] extractStringArray(String key) {
        return keyValuePairs.stream()
                .filter(kv -> key.equals(kv.key()))
                .map(kv -> {
                    if (kv.value() instanceof ArrayInitializer ai) {
                        return ai.expressions().stream()
                                .map(e -> ((StringConstant) e).constant()).toArray(String[]::new);
                    }
                    if (kv.value() instanceof StringConstant sc) {
                        return new String[]{sc.constant()};
                    }
                    return null;
                })
                .filter(Objects::nonNull)
                .findFirst().orElse(null);
    }

    @Override
    public String extractString(String key, String defaultValue) {
        return keyValuePairs.stream()
                .filter(kv -> key.equals(kv.key()))
                .map(kv -> ((StringConstant) kv.value()).constant())
                .findFirst().orElse(defaultValue);
    }


    @Override
    public TypeInfo extractTypeInfo(String key) {
        return keyValuePairs.stream()
                .filter(kv -> key.equals(kv.key()))
                .map(kv -> ((ClassExpression) kv.value()).type().typeInfo())
                .findFirst().orElse(null);
    }

    @Override
    public String toString() {
        return print(QualificationImpl.SIMPLE_NAMES).toString();
    }

    @Override
    public Stream<Element.TypeReference> typesReferenced(Predicate<Element> predicate) {
        if (reject(predicate)) return Stream.of();
        DetailedSources detailedSources = source() == null ? null : source().detailedSources();
        TypeInfo qualifier = detailedSources == null ? typeInfo : detailedSources.qualifier(typeInfo);
        Element.TypeReference typeReference = new ElementImpl.TypeReference(typeInfo, EXPLICIT, qualifier);
        return Stream.concat(Stream.of(typeReference),
                keyValuePairs.stream().flatMap(kv -> kv.value().typesReferenced(predicate)));
    }

    @Override
    public ParameterizedType parameterizedType() {
        return ParameterizedTypeImpl.TYPE_OF_EMPTY_EXPRESSION;
    }

    @Override
    public Precedence precedence() {
        return PrecedenceEnum.BOTTOM;
    }

    @Override
    public int order() {
        return ExpressionComparator.ORDER_ANNOTATION_EXPRESSION;
    }

    @Override
    public int internalCompareTo(Expression expression) {
        if (expression instanceof AnnotationExpression ae) {
            int c = typeInfo.fullyQualifiedName().compareTo(ae.typeInfo().fullyQualifiedName());
            if (c != 0) return 0;
            return keyValuePairs().toString().compareTo(ae.keyValuePairs().toString());
        }
        throw new InternalCompareToException();
    }

    @Override
    public AnnotationExpression translate(TranslationMap translationMap) {
        Expression te = translationMap.translateExpression(this);
        if (te != this) return (AnnotationExpression) te;
        ParameterizedType pt = typeInfo.asSimpleParameterizedType();
        ParameterizedType tpt = translationMap.translateType(pt);
        List<KV> newKv = keyValuePairs.stream()
                .map(kv -> kv.translate(translationMap)).collect(translationMap.toList(keyValuePairs));
        List<ParameterizedType> newArguments = typeArguments.stream().map(translationMap::translateType)
                .collect(translationMap.toList(typeArguments));
        if (pt != tpt || newKv != keyValuePairs || newArguments != typeArguments) {
            AnnotationExpression result = new AnnotationExpressionImpl(comments(), source(), tpt.typeInfo(), newKv,
                    newArguments);
            return translationMap.postTranslationHandler(this, result);
        }
        return this;
    }

    @Override
    public Expression rewire(InfoMapView infoMap) {
        // once per instance and rewire: an annotation is a DetailedSources key too (InfoMapView#rewired)
        return infoMap.rewired(this, () -> new AnnotationExpressionImpl(rewireComments(infoMap),
                rewireSource(infoMap), infoMap.typeInfo(typeInfo),
                keyValuePairs.stream().map(kv -> kv.rewire(infoMap)).toList(),
                typeArguments.stream().map(pt -> pt.rewire(infoMap)).toList()));
    }
}
