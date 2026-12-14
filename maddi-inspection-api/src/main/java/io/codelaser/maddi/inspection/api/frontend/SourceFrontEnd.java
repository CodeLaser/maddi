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
package io.codelaser.maddi.inspection.api.frontend;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;

/**
 * A front end for a source language that maddi itself does not parse, loaded at run time from a directory of its own
 * ({@link SourceFrontEnds}). It claims the source sets whose files it reads, and builds their types into a runtime that
 * already holds the JDK and the analysis hints, where maddi's Java parser would have put the types of a Java source
 * set. Everything after that (prep, the analysis, the results) is the same for every language.
 * <p>
 * Implementations are found with {@link java.util.ServiceLoader}: a jar in the front end's directory lists its class in
 * {@code META-INF/services/io.codelaser.maddi.inspection.api.frontend.SourceFrontEnd}. Its class loader's parent is the
 * host's, so the front end uses the host's maddi (and Jackson, SLF4J) rather than copies of its own: the types it
 * builds must be the host's.
 */
public interface SourceFrontEnd {

    /** A short name, for messages: what the user is told failed or is missing. */
    String name();

    /**
     * This front end reads the source set's files: the host hands it to {@link #build}, not to the Java parser.
     *
     * @param workingDirectory what the source set's relative {@link SourceSet#sourceDirectories()} are relative to
     */
    boolean claims(SourceSet sourceSet, Path workingDirectory);

    /**
     * The source set's types, built into the runtime: committed, with sources (positions) where the editor should show
     * them. Problems that leave the result usable (a file that did not compile, a construct left out) are reported in
     * the result, and make it partial; an exception means there is no result.
     */
    Result build(Runtime runtime, SourceSet sourceSet, Context context) throws IOException;

    /**
     * @param home             the front end's directory, for what it brings besides its jars (a tool it runs)
     * @param workingDirectory what the source set's relative source directories are relative to
     * @param progress         a line for the user while it works
     */
    record Context(Path home, Path workingDirectory, Consumer<String> progress) {

        /** The source set's directories, absolute. */
        public List<Path> sourceDirectories(SourceSet sourceSet) {
            return sourceSet.sourceDirectories().stream().map(d -> workingDirectory.resolve(d).normalize()).toList();
        }
    }

    /**
     * @param primaryTypes the source set's top-level types, to be analysed
     * @param problems     what the user should know: the result is partial when there are any
     * @param partial      some of the source set is missing from the types, or stands in for what it does not say
     * @param printMapping how maddi's printer for the source language spells the built types as the source does, where
     *                     the types' names differ from it (a C# front end builds {@code List`1} as {@code List_1}): the
     *                     text of that printer's mapping file, a {@code .csmap} for C#; empty when there is none. The
     *                     host hands it to whoever prints the types back into the source language
     *                     (CodeLaser/csharp#11).
     */
    record Result(List<TypeInfo> primaryTypes, List<String> problems, boolean partial, String printMapping) {
        public Result {
            primaryTypes = List.copyOf(primaryTypes);
            problems = List.copyOf(problems);
            Objects.requireNonNull(printMapping);
        }

        /** A result without a print mapping. */
        public Result(List<TypeInfo> primaryTypes, List<String> problems, boolean partial) {
            this(primaryTypes, problems, partial, "");
        }
    }
}
