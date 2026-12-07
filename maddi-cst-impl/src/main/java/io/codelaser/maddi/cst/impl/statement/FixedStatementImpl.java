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
import io.codelaser.maddi.cst.api.info.InfoMapView;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.statement.Block;
import io.codelaser.maddi.cst.api.statement.FixedStatement;
import io.codelaser.maddi.cst.api.statement.LocalVariableCreation;
import io.codelaser.maddi.cst.api.statement.Statement;
import io.codelaser.maddi.cst.api.translate.TranslationMap;
import io.codelaser.maddi.cst.api.variable.DescendMode;
import io.codelaser.maddi.cst.api.variable.Variable;
import io.codelaser.maddi.cst.impl.output.SymbolEnum;
import io.codelaser.maddi.cst.impl.output.TextImpl;

/** C#'s {@code fixed (T* p = ...) body} (maddi#239), required to represent C#: pinned pointer variables, a body. */
public class FixedStatementImpl extends StatementImpl implements FixedStatement {
    private final LocalVariableCreation declaration;
    private final Block block;

    public FixedStatementImpl(List<Comment> comments, Source source, List<AnnotationExpression> annotations,
                              String label, LocalVariableCreation declaration, Block block) {
        super(comments, source, annotations, 1 + declaration.complexity() + block.complexity(), label);
        this.declaration = Objects.requireNonNull(declaration);
        this.block = Objects.requireNonNull(block);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof FixedStatementImpl that)) return false;
        return Objects.equals(declaration, that.declaration) && Objects.equals(block, that.block);
    }

    @Override
    public int hashCode() {
        return Objects.hash(declaration, block);
    }

    @Override
    public LocalVariableCreation declaration() {
        return declaration;
    }

    @Override
    public Block block() {
        return block;
    }

    @Override
    public Statement withBlocks(List<Block> tSubBlocks) {
        return new FixedStatementImpl(comments(), source(), annotations(), label(), declaration, tSubBlocks.get(0));
    }

    public static class Builder extends StatementImpl.Builder<FixedStatement.Builder> implements FixedStatement.Builder {
        private LocalVariableCreation declaration;
        private Block block;

        @Override
        public Builder setDeclaration(LocalVariableCreation declaration) {
            this.declaration = declaration;
            return this;
        }

        @Override
        public Builder setBlock(Block block) {
            this.block = block;
            return this;
        }

        @Override
        public FixedStatement build() {
            return new FixedStatementImpl(comments, source, annotations, label, declaration, block);
        }
    }

    @Override
    public void visit(Predicate<Element> predicate) {
        if (predicate.test(this)) {
            declaration.visit(predicate);
            block.visit(predicate);
        }
    }

    @Override
    public void visit(Visitor visitor) {
        if (visitor.beforeStatement(this)) {
            declaration.visit(visitor);
            block.visit(visitor);
        }
        visitor.afterStatement(this);
    }

    @Override
    public OutputBuilder print(Qualification qualification) {
        // fixed (int* p = &a[0]) { ... }: no Java, as C# writes it; the declaration without its semicolon
        OutputBuilder declared = declaration instanceof LocalVariableCreationImpl lvc
                ? lvc.printDeclaration(qualification) : declaration.print(qualification);
        return outputBuilder(qualification)
                .add(new TextImpl("fixed"))
                .add(SymbolEnum.LEFT_PARENTHESIS_AFTER_KEYWORD)
                .add(declared)
                .add(SymbolEnum.RIGHT_PARENTHESIS)
                .add(block.print(qualification));
    }

    @Override
    public Stream<Variable> variables(DescendMode descendMode) {
        return Stream.concat(declaration.variables(descendMode), block.variables(descendMode));
    }

    @Override
    public Stream<Element.TypeReference> typesReferenced(Predicate<Element> predicate) {
        if (reject(predicate)) return Stream.of();
        return Stream.concat(declaration.typesReferenced(predicate), block.typesReferenced(predicate));
    }

    @Override
    public List<Statement> translate(TranslationMap translationMap) {
        List<Statement> direct = translationMap.translateStatement(this);
        if (hasBeenTranslated(direct, this)) return direct;

        List<Statement> translatedDeclaration = declaration.translate(translationMap);
        List<Statement> translatedBlock = block.translate(translationMap);
        List<AnnotationExpression> tAnnotations = translateAnnotations(translationMap);
        if (hasBeenTranslated(translatedDeclaration, declaration) || hasBeenTranslated(translatedBlock, block)
            || tAnnotations != annotations()) {
            if (translatedDeclaration.size() == 1 && translatedDeclaration.getFirst() instanceof LocalVariableCreation lvc
                && translatedBlock.size() == 1 && translatedBlock.getFirst() instanceof Block b) {
                FixedStatementImpl fixed = new FixedStatementImpl(comments(), source(), tAnnotations, label(), lvc, b);
                if (!translationMap.isClearAnalysis()) fixed.analysis().setAll(analysis());
                return translationMap.postTranslationHandler(this, List.of(fixed));
            }
            throw new UnsupportedOperationException();
        }
        return List.of(this);
    }

    @Override
    public boolean hasSubBlocks() {
        return true;
    }

    @Override
    public FixedStatement withSource(Source newSource) {
        return new FixedStatementImpl(comments(), newSource, annotations(), label(), declaration, block);
    }

    @Override
    public Statement rewire(InfoMapView infoMap) {
        return withRewiredAnalysis(new FixedStatementImpl(rewireComments(infoMap), rewireSource(infoMap),
                rewireAnnotations(infoMap), label(), (LocalVariableCreation) declaration.rewire(infoMap),
                block.rewire(infoMap)), infoMap);
    }
}
