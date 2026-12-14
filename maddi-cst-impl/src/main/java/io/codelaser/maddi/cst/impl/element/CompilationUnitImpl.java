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

package io.codelaser.maddi.cst.impl.element;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.Stream;

import io.codelaser.maddi.cst.api.element.*;
import io.codelaser.maddi.cst.api.expression.AnnotationExpression;
import io.codelaser.maddi.cst.api.info.InfoMapView;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.variable.DescendMode;
import io.codelaser.maddi.cst.api.variable.Variable;
import io.codelaser.maddi.cst.impl.output.OutputBuilderImpl;
import io.codelaser.maddi.cst.impl.output.TextImpl;
import io.codelaser.maddi.support.SetOnce;

public class CompilationUnitImpl extends ElementImpl implements CompilationUnit {
    private final URI uri;
    private final String packageName;
    private final List<ImportStatement> importStatements;
    private final List<Comment> comments;
    private final List<Comment> trailingComments;
    private final Source source;
    private final SourceSet sourceSet;
    private final SetOnce<FingerPrint> fingerPrint = new SetOnce<>();
    private final SetOnce<List<TypeInfo>> types = new SetOnce<>();
    // null for an ordinary compilation unit; a module-info.java carries its declaration here
    private final SetOnce<ModuleInfo> moduleInfo = new SetOnce<>();
    // a unit loaded from a class file: its package's and its module's annotations (see the interface)
    private final List<AnnotationExpression> packageAnnotations;
    private final List<AnnotationExpression> moduleAnnotations;
    // C#: the text the compiler does not see, and a generated file (see the interface); carried by every copy
    private final List<Source> excludedRegions;
    private final boolean generated;

    public CompilationUnitImpl(SourceSet sourceSet,
                               URI uri,
                               List<Comment> comments,
                               Source source,
                               List<ImportStatement> importStatements,
                               String packageName,
                               FingerPrint fingerPrint,
                               List<Comment> trailingComments) {
        this(sourceSet, uri, comments, source, importStatements, packageName, fingerPrint, trailingComments,
                List.of(), List.of());
    }

    public CompilationUnitImpl(SourceSet sourceSet,
                               URI uri,
                               List<Comment> comments,
                               Source source,
                               List<ImportStatement> importStatements,
                               String packageName,
                               FingerPrint fingerPrint,
                               List<Comment> trailingComments,
                               List<AnnotationExpression> packageAnnotations,
                               List<AnnotationExpression> moduleAnnotations) {
        this(sourceSet, uri, comments, source, importStatements, packageName, fingerPrint, trailingComments,
                packageAnnotations, moduleAnnotations, List.of(), false);
    }

    public CompilationUnitImpl(SourceSet sourceSet,
                               URI uri,
                               List<Comment> comments,
                               Source source,
                               List<ImportStatement> importStatements,
                               String packageName,
                               FingerPrint fingerPrint,
                               List<Comment> trailingComments,
                               List<AnnotationExpression> packageAnnotations,
                               List<AnnotationExpression> moduleAnnotations,
                               List<Source> excludedRegions,
                               boolean generated) {
        this.excludedRegions = excludedRegions;
        this.generated = generated;
        this.sourceSet = sourceSet;
        this.packageAnnotations = packageAnnotations;
        this.moduleAnnotations = moduleAnnotations;
        this.uri = uri;
        this.packageName = packageName;
        this.comments = comments == null ? List.of() : List.copyOf(comments);
        this.source = source;
        this.importStatements = importStatements;
        if (fingerPrint != null) {
            this.fingerPrint.set(fingerPrint);
        }
        this.trailingComments = trailingComments;
    }

    @Override
    public List<AnnotationExpression> packageAnnotations() {
        return packageAnnotations;
    }

    @Override
    public List<AnnotationExpression> moduleAnnotations() {
        return moduleAnnotations;
    }

    @Override
    public List<Source> excludedRegions() {
        return excludedRegions;
    }

    @Override
    public boolean generated() {
        return generated;
    }


    @Override
    public boolean equals(Object o) {
        if (!(o instanceof CompilationUnitImpl that)) return false;
        return Objects.equals(uri, that.uri) && Objects.equals(sourceSet, that.sourceSet);
    }

    @Override
    public int hashCode() {
        return Objects.hash(uri, sourceSet);
    }

    @Override
    public List<Comment> trailingComments() {
        return trailingComments;
    }

    @Override
    public FingerPrint fingerPrintOrNull() {
        return fingerPrint.getOrDefaultNull();
    }

    @Override
    public void setFingerPrint(FingerPrint fingerPrint) {
        this.fingerPrint.set(fingerPrint);
    }

    @Override
    public URI uri() {
        return uri;
    }

    @Override
    public String packageName() {
        return packageName;
    }

    @Override
    public List<ImportStatement> importStatements() {
        return importStatements;
    }

    @Override
    public int complexity() {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<Comment> comments() {
        return comments;
    }

    @Override
    public Source source() {
        return source;
    }

    @Override
    public SourceSet sourceSet() {
        return sourceSet;
    }

    @Override
    public void visit(Predicate<Element> predicate) {
        importStatements.forEach(predicate::test);
    }

    @Override
    public void visit(Visitor visitor) {
        importStatements.forEach(is -> is.visit(visitor));
    }

    @Override
    public OutputBuilder print(Qualification qualification) {
        OutputBuilder ob = new OutputBuilderImpl();
        if (packageName != null && !packageName.isBlank()) ob.add(new TextImpl(packageName));
        if (uri != null) ob.add(new TextImpl(" [" + uri + "]"));
        return ob;
    }

    @Override
    public Stream<Variable> variables(DescendMode descendMode) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Stream<Element.TypeReference> typesReferenced(Predicate<Element> predicate) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<TypeInfo> types() {
        return types.get();
    }

    @Override
    public void setTypes(List<TypeInfo> types) {
        this.types.set(types);
    }

    @Override
    public ModuleInfo moduleInfo() {
        return moduleInfo.getOrDefaultNull();
    }

    @Override
    public void setModuleInfo(ModuleInfo moduleInfo) {
        this.moduleInfo.set(moduleInfo);
    }

    @Override
    public Element rewire(InfoMapView infoMap) {
        CompilationUnitImpl copy = rewireWithoutTypes(infoMap);
        copy.setTypes(types().stream().map(infoMap::typeInfo).toList());
        return copy;
    }

    /**
     * The copy a rewired primary type is built in, before the copies of its types exist: phase 0 of the rewire
     * creates them one by one, and a unit may hold several. The rewire fills in the types once phase 0 is done
     * ({@link #rewireTypes}).
     */
    public CompilationUnitImpl rewireWithoutTypes(InfoMapView infoMap) {
        CompilationUnitImpl copy = new CompilationUnitImpl(sourceSet, uri, rewireComments(infoMap),
                rewireSource(infoMap), importStatements, packageName, fingerPrint.getOrDefaultNull(), trailingComments,
                List.of(), List.of(), excludedRegions, generated);
        if (moduleInfo.isSet()) copy.setModuleInfo(moduleInfo.get());
        return copy;
    }

    /** See {@link #rewireWithoutTypes}: the original's types, mapped; a type not being rewired maps onto itself. */
    public void rewireTypes(CompilationUnit original, InfoMapView infoMap) {
        if (!types.isSet()) setTypes(original.types().stream().map(infoMap::typeInfo).toList());
    }

    public static class Builder extends ElementImpl.Builder<CompilationUnit.Builder> implements CompilationUnit.Builder {
        private String packageName;
        private URI uri;
        private final List<ImportStatement> importStatements = new LinkedList<>();
        private SourceSet sourceSet;
        private FingerPrint fingerPrint;
        private final List<Comment> trailingComments = new ArrayList<>();
        private List<AnnotationExpression> packageAnnotations = List.of();
        private List<AnnotationExpression> moduleAnnotations = List.of();
        private List<Source> excludedRegions = List.of();
        private boolean generated;

        @Override
        public CompilationUnit.Builder setExcludedRegions(List<Source> regions) {
            this.excludedRegions = List.copyOf(regions);
            return this;
        }

        @Override
        public CompilationUnit.Builder setGenerated(boolean generated) {
            this.generated = generated;
            return this;
        }

        @Override
        public CompilationUnit.Builder setPackageAnnotations(List<AnnotationExpression> annotations) {
            this.packageAnnotations = List.copyOf(annotations);
            return this;
        }

        @Override
        public CompilationUnit.Builder setModuleAnnotations(List<AnnotationExpression> annotations) {
            this.moduleAnnotations = List.copyOf(annotations);
            return this;
        }

        @Override
        public String packageName() {
            return packageName;
        }

        @Override
        public CompilationUnit.Builder addTrailingComments(List<Comment> comments) {
            this.trailingComments.addAll(comments);
            return this;
        }

        @Override
        public Builder setFingerPrint(FingerPrint fingerPrint) {
            this.fingerPrint = fingerPrint;
            return this;
        }

        @Override
        public Builder setSourceSet(SourceSet sourceSet) {
            this.sourceSet = sourceSet;
            return this;
        }

        @Override
        public CompilationUnit.Builder addImportStatement(ImportStatement importStatement) {
            this.importStatements.add(importStatement);
            return this;
        }

        @Override
        public CompilationUnit.Builder setURI(URI uri) {
            this.uri = uri;
            return this;
        }

        @Override
        public CompilationUnit.Builder setURIString(String s) {
            try {
                this.uri = new URI(s);
            } catch (URISyntaxException e) {
                throw new RuntimeException(e);
            }
            return this;
        }


        @Override
        public CompilationUnit.Builder setPackageName(String packageName) {
            this.packageName = packageName;
            return this;
        }

        @Override
        public CompilationUnit build() {
            return new CompilationUnitImpl(sourceSet, uri, comments, source, List.copyOf(importStatements), packageName,
                    fingerPrint, List.copyOf(trailingComments), packageAnnotations, moduleAnnotations, excludedRegions,
                    generated);
        }
    }

    @Override
    public CompilationUnit copy() {
        return new CompilationUnitImpl(sourceSet, uri, comments, source, importStatements, packageName,
                fingerPrint.getOrDefaultNull(), trailingComments, packageAnnotations, moduleAnnotations, excludedRegions,
                generated);
    }
}
