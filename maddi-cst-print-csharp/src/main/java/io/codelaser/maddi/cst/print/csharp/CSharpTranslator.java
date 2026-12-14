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

package io.codelaser.maddi.cst.print.csharp;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.impl.info.ImportComputerImpl;
import io.codelaser.maddi.cst.print.FormattingOptionsImpl;
import io.codelaser.maddi.cst.print.formatter2.Formatter2Impl;
import io.codelaser.maddi.cst.print.translate.PrintMessage;

/**
 * Java to C# for a list of types: each compilation unit as a {@code .cs} file under a directory, by package, and
 * beside them what the policy's library mappings need to build ({@link #writeProject}). What the CLI's
 * {@code --translate csharp} writes and the C# ratchets judge, so that the ratchets measure what ships.
 * <p>
 * A crash of the printer on one compilation unit is recorded and the others go on.
 */
public final class CSharpTranslator {

    /** The framework of the project file. */
    public static final String TARGET_FRAMEWORK = "net10.0";

    public record Result(List<Path> files, List<String> crashes, List<PrintMessage<CSharpPrintCode>> messages) {
    }

    private CSharpTranslator() {
    }

    /**
     * Each compilation unit of {@code types} as a C# file under {@code src}. The types are the whole program: what
     * one file's printing may assume of the others. A type a mapping leaves out is not printed; its uses go through
     * the mapping's rules.
     */
    public static Result translate(Runtime runtime, List<TypeInfo> types, CSharpProgram.Policy policy, Path src)
            throws IOException {
        return translate(runtime, types, types, policy, src);
    }

    /**
     * Each compilation unit of {@code types} as a C# file under {@code src}, where the program is {@code program}:
     * {@code types} and the modules translated beside them, compiled together. A call of an upstream module's
     * accessor is then its C# property, as the upstream module's own translation declares it.
     */
    public static Result translate(Runtime runtime, List<TypeInfo> types, Collection<TypeInfo> program,
                                   CSharpProgram.Policy policy, Path src) throws IOException {
        List<Path> files = new ArrayList<>();
        List<String> crashes = new ArrayList<>();
        List<PrintMessage<CSharpPrintCode>> messages = new ArrayList<>();
        Formatter2Impl formatter = new Formatter2Impl(runtime, new FormattingOptionsImpl.Builder().build());
        Set<Object> done = new HashSet<>();
        CSharpProgram analysed = CSharpProgram.analyze(program, policy);
        for (TypeInfo type : types) {
            if (policy.libraries().excludes(type)) continue; // left out by a mapping, used through its rules
            if (!done.add(type.compilationUnit())) continue; // a file with two primary types prints once
            try {
                CSharpCompilationUnitPrinter.Result result = new CSharpCompilationUnitPrinter(type.compilationUnit(),
                        true, analysed).printWithMessages(new ImportComputerImpl(), runtime.qualificationQualifyFromPrimaryType());
                messages.addAll(result.messages());
                Path file = src.resolve(type.packageName().replace('.', '/')).resolve(type.simpleName() + ".cs");
                Files.createDirectories(file.getParent());
                Files.writeString(file, formatter.write(result.output()) + "\n");
                files.add(file.toAbsolutePath().normalize());
            } catch (RuntimeException | AssertionError | StackOverflowError e) {
                // the frames where it happened: a StackOverflowError's top frames are its cycle
                StackTraceElement[] trace = e.getStackTrace();
                crashes.add(type.fullyQualifiedName() + ": " + e + Arrays.stream(trace).limit(12)
                        .map(f -> "\n      at " + f).collect(Collectors.joining()));
            }
        }
        return new Result(files, crashes, messages);
    }

    /**
     * What goes with the translation in {@code src}: the sources the libraries' mappings need, the compatibility
     * library first, and {@code Translated.csproj}, which builds everything with the mappings' NuGet packages. With
     * the facts of a nullability analysis, the project enables C#'s nullable reference types.
     *
     * @return the library sources written
     */
    public static List<Path> writeProject(CSharpProgram.Policy policy, Path src) throws IOException {
        CSharpLibraries libraries = policy.libraries();
        Files.createDirectories(src);
        List<Path> sources = new ArrayList<>();
        for (LibraryMapping.Source source : libraries.requirements().sources()) {
            Path file = src.resolve(source.fileName()).toAbsolutePath().normalize();
            String content = source.content().get();
            // the compatibility library's Java byte, JavaByte, is the policy's (CSharpProgram.Bytes)
            if (CSharpCompat.FILE_NAME.equals(source.fileName()) && policy.bytes() == CSharpProgram.Bytes.UNSIGNED) {
                content = "#define " + CSharpCompat.UNSIGNED_BYTES + "\n" + content;
            }
            Files.writeString(file, content);
            sources.add(file);
        }
        Files.writeString(src.resolve("Translated.csproj"),
                libraries.projectFile(TARGET_FRAMEWORK, policy.facts().nullabilityAnalysed()));
        return sources;
    }
}
