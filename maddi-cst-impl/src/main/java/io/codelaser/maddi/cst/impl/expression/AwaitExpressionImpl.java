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

import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.Stream;

import io.codelaser.maddi.cst.api.element.Comment;
import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.element.Source;
import io.codelaser.maddi.cst.api.element.Visitor;
import io.codelaser.maddi.cst.api.expression.AwaitExpression;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.Precedence;
import io.codelaser.maddi.cst.api.info.InfoMapView;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.translate.TranslationMap;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.DescendMode;
import io.codelaser.maddi.cst.api.variable.Variable;
import io.codelaser.maddi.cst.impl.element.ElementImpl;
import io.codelaser.maddi.cst.impl.expression.util.PrecedenceEnum;
import io.codelaser.maddi.cst.impl.output.OutputBuilderImpl;
import io.codelaser.maddi.cst.impl.expression.util.ExpressionComparator;
import io.codelaser.maddi.cst.impl.expression.util.InternalCompareToException;
import io.codelaser.maddi.cst.impl.output.SpaceEnum;
import io.codelaser.maddi.cst.impl.output.TextImpl;

/** {@code await e} (maddi#239): the result of the awaitable {@code inner}, of type {@code parameterizedType}. */
public class AwaitExpressionImpl extends ExpressionImpl implements AwaitExpression {
    private final Expression inner;
    private final ParameterizedType parameterizedType;

    public AwaitExpressionImpl(List<Comment> comments, Source source, Expression inner,
                               ParameterizedType parameterizedType) {
        super(comments, source, 1 + inner.complexity());
        this.inner = Objects.requireNonNull(inner);
        this.parameterizedType = Objects.requireNonNull(parameterizedType);
    }

    @Override
    public Expression withSource(Source source) {
        return new AwaitExpressionImpl(comments(), source, inner, parameterizedType);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        AwaitExpressionImpl that = (AwaitExpressionImpl) o;
        return Objects.equals(inner, that.inner) && Objects.equals(parameterizedType, that.parameterizedType);
    }

    @Override
    public Expression expression() {
        return inner;
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(inner);
    }

    @Override
    public ParameterizedType parameterizedType() {
        return parameterizedType;
    }

    @Override
    public Precedence precedence() {
        return PrecedenceEnum.UNARY;
    }

    @Override
    public int order() {
        return ExpressionComparator.ORDER_AWAIT;
    }

    @Override
    public int internalCompareTo(Expression expression) {
        if (expression instanceof AwaitExpression other) return inner.compareTo(other.expression());
        throw new InternalCompareToException();
    }

    @Override
    public void visit(Predicate<Element> predicate) {
        if (predicate.test(this)) {
            inner.visit(predicate);
        }
    }

    @Override
    public void visit(Visitor visitor) {
        if (visitor.beforeExpression(this)) {
            inner.visit(visitor);
        }
        visitor.afterExpression(this);
    }

    @Override
    public OutputBuilder print(Qualification qualification) {
        // await e: no Java, as C# writes it
        return new OutputBuilderImpl().add(new TextImpl("await")).add(SpaceEnum.ONE).add(inner.print(qualification));
    }

    @Override
    public Stream<Variable> variables(DescendMode descendMode) {
        return inner.variables(descendMode);
    }

    @Override
    public Stream<Element.TypeReference> typesReferenced(Predicate<Element> predicate) {
        if (reject(predicate)) return Stream.of();
        return inner.typesReferenced(predicate);
    }

    @Override
    public Expression translate(TranslationMap translationMap) {
        Expression translated = translationMap.translateExpression(this);
        if (translated != this) return translated;

        Expression translatedInner = inner.translate(translationMap);
        ParameterizedType translatedType = translationMap.translateType(parameterizedType);
        if (translatedInner == inner && translatedType == parameterizedType) return this;
        Expression result = new AwaitExpressionImpl(comments(), source(), translatedInner, translatedType);
        return translationMap.postTranslationHandler(this, result);
    }

    public static class Builder extends ElementImpl.Builder<AwaitExpression.Builder> implements AwaitExpression.Builder {
        private Expression expression;
        private ParameterizedType parameterizedType;

        @Override
        public AwaitExpression.Builder setExpression(Expression expression) {
            this.expression = expression;
            return this;
        }

        @Override
        public AwaitExpression.Builder setParameterizedType(ParameterizedType parameterizedType) {
            this.parameterizedType = parameterizedType;
            return this;
        }

        @Override
        public AwaitExpression build() {
            return new AwaitExpressionImpl(comments, source, expression, parameterizedType);
        }
    }

    @Override
    public Expression rewire(InfoMapView infoMap) {
        return new AwaitExpressionImpl(rewireComments(infoMap), rewireSource(infoMap), inner.rewire(infoMap),
                parameterizedType.rewire(infoMap));
    }
}
