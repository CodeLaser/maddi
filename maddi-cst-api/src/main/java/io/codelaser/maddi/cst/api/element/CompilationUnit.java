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

package io.codelaser.maddi.cst.api.element;

import java.net.URI;
import java.util.List;

import io.codelaser.maddi.annotation.Fluent;
import io.codelaser.maddi.cst.api.expression.AnnotationExpression;
import io.codelaser.maddi.cst.api.info.TypeInfo;

/**
 * Represents a single Java source file — the top-level unit of compilation in the CST.
 * <p>
 * A compilation unit declares a package, an optional list of import statements, and one or
 * more top-level type declarations ({@link TypeInfo}). It also carries a {@link SourceSet}
 * that identifies where the source was loaded from, and an optional {@link FingerPrint} for
 * change detection.
 * <p>
 * Top-level types are set after construction via {@link #setTypes} (write-once), because the
 * {@code CompilationUnit} must exist before the types that belong to it can reference it.
 */
public interface CompilationUnit extends Element {

    /** Returns a shallow copy of this compilation unit (same types list, new wrapper object). */
    CompilationUnit copy();

    /** Returns the URI identifying the source file (e.g. a {@code file://} path or test-protocol URI). */
    URI uri();

    /** The language a compilation unit was written in: what its source means where languages differ. */
    enum Language { JAVA, KOTLIN, CSHARP }

    /**
     * The language this unit was written in, from its URI: a C# front end's units ({@code csharp:} or {@code .cs}),
     * Kotlin's ({@code .kt}, {@code .kts}), else Java's, a class file's too. A printer of another language reads it to
     * know what the code meant: C#'s {@code x.ToString()} is C#'s, where a Java unit's {@code x.toString()} is Java's
     * string conversion (maddi#239). A unit with a URI of its own kind overrides it.
     */
    default Language language() {
        URI uri = uri();
        if (uri == null) return Language.JAVA;
        String s = uri.toString();
        if ("csharp".equals(uri.getScheme()) || s.endsWith(".cs")) return Language.CSHARP;
        if (s.endsWith(".kt") || s.endsWith(".kts")) return Language.KOTLIN;
        return Language.JAVA;
    }

    /** Returns the declared package name, or an empty string for the default package. */
    String packageName();

    /** Returns the import declarations in source order. */
    List<ImportStatement> importStatements();

    /** Returns the source set this compilation unit was loaded from. */
    SourceSet sourceSet();

    /** Returns the source fingerprint used for change detection, or {@code null} if not yet set. */
    FingerPrint fingerPrintOrNull();

    /** Returns comments that appear after the last type declaration (at the end of the file). */
    List<Comment> trailingComments();

    /**
     * Sets the top-level types declared in this file. Must be called exactly once, after
     * the types have been inspected and linked back to this compilation unit.
     */
    void setTypes(List<TypeInfo> types);

    /** Returns the top-level types declared in this file. {@link #setTypes} must have been called first. */
    List<TypeInfo> types();

    /**
     * Returns the module declaration of a {@code module-info.java} compilation unit, or {@code null} for an
     * ordinary one. A {@link ModuleInfo} is not a {@link TypeInfo}, so it is not in {@link #types()}, and without
     * this link nothing that starts from a compilation unit -- printing in particular -- can reach it.
     */
    ModuleInfo moduleInfo();

    /** Records the module declaration; see {@link #moduleInfo()}. Set once, during parsing. */
    void setModuleInfo(ModuleInfo moduleInfo);

    /**
     * For a unit loaded from a class file: the declaration annotations of its package, as javac reads them from the
     * library's {@code package-info.class} (a JSpecify {@code @NullMarked}, say). Empty for a source unit, whose
     * package annotations are on the package-info type its own source set parses.
     */
    default List<AnnotationExpression> packageAnnotations() {
        return List.of();
    }

    /** For a unit loaded from a class file in a named module: that module's declaration annotations. */
    default List<AnnotationExpression> moduleAnnotations() {
        return List.of();
    }

    /**
     * The ranges of this file's text that the compiler does not see (CodeLaser/maddi#239): C#'s inactive
     * {@code #if}/{@code #elif}/{@code #else} branches, under the source set's preprocessor symbols. Nothing in the CST
     * comes from them, so nothing records a name written there: a refactoring that rewrites names refuses when a
     * position it would rewrite, or the declaration it renames, is in one ({@link #isExcluded}), as the text there may
     * name it under another configuration. In source order. Empty for Java and Kotlin, which have no such text.
     */
    default List<Source> excludedRegions() {
        return List.of();
    }

    /**
     * Whether the file is generated (CodeLaser/maddi#239): C#'s {@code <auto-generated>} header, a {@code .g.cs} or
     * {@code .designer.cs} file, or a source generator's output. A refactoring does not write it: its generator
     * rewrites it from its own input. {@code false} for Java and Kotlin.
     */
    default boolean generated() {
        return false;
    }

    /** Whether {@code line}:{@code pos} of this file lies in one of the {@link #excludedRegions()}. */
    default boolean isExcluded(int line, int pos) {
        for (Source region : excludedRegions()) {
            if (region.isContainedIn(line, pos)) return true;
        }
        return false;
    }

    /**
     * Sets the source fingerprint. Can be called only once; calling it again throws.
     * If a fingerprint was already set via the builder, this method must not be called.
     *
     * @param fingerPrint the fingerprint to set
     */
    void setFingerPrint(FingerPrint fingerPrint);

    interface Builder extends Element.Builder<Builder> {

        @Fluent
        Builder addImportStatement(ImportStatement importStatement);

        String packageName();

        @Fluent
        Builder setURI(URI uri);

        /** Convenience variant of {@link #setURI} that parses the URI from a string. */
        @Fluent
        Builder setURIString(String s);

        @Fluent
        Builder setPackageName(String packageName);

        @Fluent
        Builder setSourceSet(SourceSet sourceSet);

        @Fluent
        Builder setFingerPrint(FingerPrint fingerPrint);

        @Fluent
        Builder addTrailingComments(List<Comment> comments);

        /** See {@link CompilationUnit#packageAnnotations()}. */
        @Fluent
        Builder setPackageAnnotations(List<AnnotationExpression> annotations);

        /** See {@link CompilationUnit#moduleAnnotations()}. */
        @Fluent
        Builder setModuleAnnotations(List<AnnotationExpression> annotations);

        /** See {@link CompilationUnit#excludedRegions()}. */
        @Fluent
        Builder setExcludedRegions(List<Source> regions);

        /** See {@link CompilationUnit#generated()}. */
        @Fluent
        Builder setGenerated(boolean generated);

        CompilationUnit build();
    }

    /** Returns {@code true} if this compilation unit belongs to the JDK. The source set is {@code null} for primitives. */
    default boolean partOfJdk() {
        SourceSet set = sourceSet();
        return set == null || set.partOfJdk();
    }

    /** Returns {@code true} if this compilation unit belongs to an external library. {@link #partOfJdk()} implies this. */
    default boolean externalLibrary() {
        SourceSet set = sourceSet();
        // Tolerate a null source set (as partOfJdk() already does: "null for primitives"), rather than asserting on it.
        // This matters once module-info is part of the model (i.e. parsing with ignoreModule=false): the call graph
        // then walks the module descriptors' annotations, and an annotation type can resolve to a compilation unit
        // with no source set (a primitive/synthetic/unresolved unit). Such a unit is effectively external -- not a
        // parsed-from-source type -- so treat null as external instead of throwing an AssertionError from here.
        return set == null || set.externalLibrary();
    }
}
