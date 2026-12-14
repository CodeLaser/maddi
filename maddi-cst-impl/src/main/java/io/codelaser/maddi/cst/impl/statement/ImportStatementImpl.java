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

import io.codelaser.maddi.cst.api.element.*;
import io.codelaser.maddi.cst.api.info.InfoMapView;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.statement.Block;
import io.codelaser.maddi.cst.api.statement.Statement;
import io.codelaser.maddi.cst.api.translate.TranslationMap;
import io.codelaser.maddi.cst.api.variable.DescendMode;
import io.codelaser.maddi.cst.api.variable.Variable;
import io.codelaser.maddi.cst.impl.element.ElementImpl;
import io.codelaser.maddi.cst.impl.output.SpaceEnum;
import io.codelaser.maddi.cst.impl.output.SymbolEnum;
import io.codelaser.maddi.cst.impl.output.TextImpl;

public class ImportStatementImpl extends StatementImpl implements ImportStatement {
    private final String importString;
    private final boolean isStatic;
    private final String alias;
    private final Boolean unused;

    public ImportStatementImpl(List<Comment> comments, Source source, String importString, boolean isStatic) {
        this(comments, source, importString, isStatic, null);
    }

    public ImportStatementImpl(List<Comment> comments, Source source, String importString, boolean isStatic,
                               String alias) {
        this(comments, source, importString, isStatic, alias, null);
    }

    public ImportStatementImpl(List<Comment> comments, Source source, String importString, boolean isStatic,
                               String alias, Boolean unused) {
        super(comments, source, List.of(), 1, null);
        this.importString = importString;
        this.isStatic = isStatic;
        this.alias = alias;
        this.unused = unused;
    }

    public static class Builder extends ElementImpl.Builder<ImportStatement.Builder> implements ImportStatement.Builder {
        private String importString;
        private boolean isStatic;
        private String alias;
        private Boolean unused;

        @Override
        public ImportStatement build() {
            return new ImportStatementImpl(comments, source, importString, isStatic, alias, unused);
        }

        @Override
        public Builder setUnused(Boolean unused) {
            this.unused = unused;
            return this;
        }

        @Override
        public Builder setImport(String importString) {
            this.importString = importString;
            return this;
        }

        @Override
        public Builder setIsStatic(boolean isStatic) {
            this.isStatic = isStatic;
            return this;
        }

        @Override
        public Builder setAlias(String alias) {
            this.alias = alias;
            return this;
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ImportStatementImpl that)) return false;
        return Objects.equals(importString, that.importString);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(importString);
    }

    @Override
    public String importString() {
        return importString;
    }

    @Override
    public boolean isStatic() {
        return isStatic;
    }

    @Override
    public String alias() {
        return alias;
    }

    @Override
    public Boolean unused() {
        return unused;
    }

    @Override
    public void visit(Predicate<Element> predicate) {
        predicate.test(this);
    }

    @Override
    public void visit(Visitor visitor) {
        visitor.beforeStatement(this);
        visitor.afterStatement(this);
    }

    @Override
    public OutputBuilder print(Qualification qualification) {
        return outputBuilder(qualification).add(new TextImpl("import")).add(SpaceEnum.ONE)
                .add(new TextImpl(importString)).add(SymbolEnum.SEMICOLON).add(SpaceEnum.NEWLINE);
    }

    @Override
    public Stream<Variable> variables(DescendMode descendMode) {
        return Stream.empty();
    }

    @Override
    public Stream<Element.TypeReference> typesReferenced(Predicate<Element> predicate) {
        if (reject(predicate)) return Stream.of();
        return Stream.empty();
    }

    @Override
    public boolean hasSubBlocks() {
        return false;
    }

    @Override
    public String name() {
        return "import";
    }

    @Override
    public List<Statement> translate(TranslationMap translationMap) {
        List<Statement> direct = translationMap.translateStatement(this);
        if (hasBeenTranslated(direct, this)) return direct;
        if (translationMap.isClearAnalysis()) {
            Statement is = new ImportStatementImpl(comments(), source(), importString, isStatic, alias, unused);
            return translationMap.postTranslationHandler(this, List.of(is));
        }
        return List.of(this);
    }

    @Override
    public Statement withBlocks(List<Block> tSubBlocks) {
        return this;// no blocks
    }

    @Override
    public Statement withSource(Source newSource) {
        return new ImportStatementImpl(comments(), newSource, importString, isStatic, alias, unused);
    }

    @Override
    public Statement rewire(InfoMapView infoMap) {
        return this;
    }
}
