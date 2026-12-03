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

package io.codelaser.maddi.cst.impl.statement;

import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.Stream;

import io.codelaser.maddi.cst.api.element.Comment;
import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.element.Source;
import io.codelaser.maddi.cst.api.element.Visitor;
import io.codelaser.maddi.cst.api.expression.AnnotationExpression;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.info.InfoMapView;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.statement.Block;
import io.codelaser.maddi.cst.api.statement.YieldBreakStatement;
import io.codelaser.maddi.cst.api.statement.Statement;
import io.codelaser.maddi.cst.api.translate.TranslationMap;
import io.codelaser.maddi.cst.api.variable.DescendMode;
import io.codelaser.maddi.cst.api.variable.Variable;
import io.codelaser.maddi.cst.impl.output.KeywordImpl;
import io.codelaser.maddi.cst.impl.output.SpaceEnum;
import io.codelaser.maddi.cst.impl.output.SymbolEnum;

/** {@code yield break;} (maddi#239). */
public class YieldBreakStatementImpl extends StatementImpl implements YieldBreakStatement {

    public YieldBreakStatementImpl(List<Comment> comments, Source source, List<AnnotationExpression> annotations, String label) {
        super(comments, source, annotations, 1, label);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        return o instanceof YieldBreakStatementImpl;
    }

    @Override
    public int hashCode() {
        return Objects.hash(2);
    }

    public static class Builder extends StatementImpl.Builder<YieldBreakStatement.Builder> implements YieldBreakStatement.Builder {

        @Override
        public YieldBreakStatement build() {
            return new YieldBreakStatementImpl(comments, source, annotations, label);
        }
    }

    @Override
    public Expression expression() {
        return null;
    }

    @Override
    public void visit(Predicate<Element> predicate) {
        predicate.test(this);
    }

    @Override
    public void visit(Visitor visitor) {
        visitor.beforeStatement(this);
    }

    @Override
    public OutputBuilder print(Qualification qualification) {
        // yield break;: no Java, as C# writes it (maddi#239)
        return outputBuilder(qualification).add(KeywordImpl.YIELD).add(SpaceEnum.ONE).add(KeywordImpl.BREAK)
                .add(SymbolEnum.SEMICOLON);
    }

    @Override
    public Stream<Variable> variables(DescendMode descendMode) {
        return Stream.of();
    }

    @Override
    public Stream<Element.TypeReference> typesReferenced(Predicate<Element> predicate) {
        if (reject(predicate)) return Stream.of();
        return Stream.of();
    }

    @Override
    public List<Statement> translate(TranslationMap translationMap) {
        List<Statement> direct = translationMap.translateStatement(this);
        if (hasBeenTranslated(direct, this)) return direct;
        List<AnnotationExpression> tAnnotations = translateAnnotations(translationMap);
        if (!analysis().isEmpty() && translationMap.isClearAnalysis()
            || tAnnotations != annotations()) {
            YieldBreakStatement es = new YieldBreakStatementImpl(comments(), source(), tAnnotations, label());
            return translationMap.postTranslationHandler(this, List.of(es));
        }
        return List.of(this);
    }

    @Override
    public boolean hasSubBlocks() {
        return false;
    }

    @Override
    public Statement withBlocks(List<Block> tSubBlocks) {
        return this;// no blocks
    }

    @Override
    public Statement withSource(Source newSource) {
        return new YieldBreakStatementImpl(comments(), newSource, annotations(), label());
    }

    @Override
    public Statement rewire(InfoMapView infoMap) {
        return withRewiredAnalysis(new YieldBreakStatementImpl(rewireComments(infoMap), rewireSource(infoMap), rewireAnnotations(infoMap), label()), infoMap);
    }
}
