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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.info.ImportComputer;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.impl.info.CompilationUnitPrinterImpl;
import io.codelaser.maddi.cst.impl.output.*;
import io.codelaser.maddi.cst.print.translate.PrintMessage;

/**
 * Prints a {@link CompilationUnit} as a C# file: the {@code using} directives, a file-scoped {@code namespace}, and
 * the types. Java imports types, C# imports namespaces; the directives follow from the types the printed code names by
 * their simple names:
 * <ul>
 *   <li>a type of another namespace, {@code a.b.C}, needs {@code using A.B;};</li>
 *   <li>a nested type of another file, {@code a.b.C.D}, and a static import, {@code import static a.b.C.m}, need
 *   {@code using static A.B.C;}, which brings C's static members and nested types into scope;</li>
 *   <li>the BCL namespaces the printed code needs ({@code System.Diagnostics} for {@code Debug.Assert}, …) come
 *   along;</li>
 *   <li>a type handed to {@link ImportComputer#add}, which the caller names in text it splices in, comes in scope
 *   as if the printed code named it.</li>
 * </ul>
 * A library package keeps its Java name until the BCL mapping takes it over. Comments are not printed: the CST's
 * comments are Java's.
 */
public record CSharpCompilationUnitPrinter(CompilationUnit compilationUnit, boolean formatter2, CSharpProgram program) {

    /** Without knowledge of the other files of the program: see {@link CSharpProgram#NONE}. */
    @SuppressWarnings("unused") // kept: one compilation unit printed without a whole-program analysis
    public CSharpCompilationUnitPrinter(CompilationUnit compilationUnit, boolean formatter2) {
        this(compilationUnit, formatter2, CSharpProgram.NONE);
    }

    /** The C# text, and the messages about what it does differently from the Java, or could not translate. */
    public record Result(OutputBuilder output, List<PrintMessage<CSharpPrintCode>> messages) {
    }

    public OutputBuilder print(ImportComputer importComputer, Qualification qualification) {
        return printWithMessages(importComputer, qualification).output();
    }

    /** As {@link #print}, with the {@link PrintMessage}s of this file, in the order they were printed. */
    public Result printWithMessages(ImportComputer importComputer, Qualification qualification) {
        CSharpContext.reset();
        try {
            CSharpContext.program(program);
            CSharpContext.privateReachedFromOutside(CSharpAccess.reachedFromOutside(compilationUnit));
            OutputBuilder output = printFile(importComputer, qualification);
            return new Result(output, CSharpContext.messages());
        } finally {
            CSharpContext.reset();
        }
    }

    private OutputBuilder printFile(ImportComputer importComputer, Qualification qualification) {
        CompilationUnitPrinterImpl.ImportDataImpl importData = new CompilationUnitPrinterImpl(compilationUnit, formatter2)
                .computeImportData(importComputer, qualification);
        OutputBuilder types = new OutputBuilderImpl();
        for (TypeInfo typeInfo : compilationUnit.types()) {
            if (typeInfo.typeNature().isPackageInfo()) continue;
            if (!CSharpNames.translated(typeInfo)) continue; // left out by a mapping (exclude)
            OutputBuilder type = new CSharpTypePrinter(typeInfo, formatter2).print(importData, true);
            if (!type.isEmpty()) types.add(SpaceEnum.NEWLINE).add(type).add(SpaceEnum.NEWLINE);
            for (TypeInfo h : hoisted(typeInfo, new ArrayList<>())) {
                OutputBuilder hoisted = new CSharpTypePrinter(h, formatter2).print(importData, true);
                if (!hoisted.isEmpty()) types.add(SpaceEnum.NEWLINE).add(hoisted).add(SpaceEnum.NEWLINE);
            }
        }
        // a type the caller names in text it splices in (ImportComputer.add): named here as the printer would name
        // it, so that it comes in scope by the same rules, a using, a using static for a nested type, nothing for a
        // type of this namespace or one C# has built in, nothing when its simple name is ambiguous here
        importComputer.added().stream().sorted(Comparator.comparing(TypeInfo::fullyQualifiedName))
                .forEach(t -> CSharpTypeName.name(t, importData.insideType()));

        String namespace = CSharpNames.namespace(compilationUnit.packageName(), !compilationUnit.externalLibrary());
        Set<String> usings = new TreeSet<>(CSharpContext.usings());
        Set<String> usingStatics = new TreeSet<>();
        for (TypeInfo referenced : CSharpContext.referenced()) {
            TypeInfo primary = referenced.primaryType();
            // an unmapped JDK type has no namespace in C#: its use is reported (UNMAPPED_JDK)
            if (primary == null || compilationUnit.types().contains(primary) || !CSharpNames.translated(primary)) continue;
            if (referenced.isPrimaryType() || CSharpNames.hoisted(referenced)) {
                usings.add(CSharpNames.namespace(referenced));
            } else {
                // a nested type by its simple name: its enclosing type's members are in scope
                TypeInfo enclosing = referenced.compilationUnitOrEnclosingType().getRight();
                String ns = CSharpNames.namespace(primary);
                usingStatics.add((ns.isEmpty() ? "" : ns + ".") + CSharpTypeName.fromPrimaryType(enclosing));
            }
        }
        for (ImportComputer.ImportDetails i : importData.imports()) {
            if (i.importString().startsWith("static ") && !library(i.importString().substring(7).trim())) {
                usingStatics.add(staticImportOwner(i.importString()));
            }
        }
        usings.remove(namespace);
        usings.remove("");

        OutputBuilder out = new OutputBuilderImpl();
        // a library type of an assembly referenced under an extern alias, V3::MessagePack.ExtensionHeader: the
        // library mapping's using is the directive, extern alias V3, which comes before the usings
        List<String> externAliases = usings.stream().filter(u -> u.startsWith(EXTERN_ALIAS)).toList();
        usings.removeAll(externAliases);
        externAliases.forEach(u -> out.add(new TextImpl(u)).add(SymbolEnum.SEMICOLON).add(SpaceEnum.NEWLINE));
        usings.forEach(u -> out.add(CSharpKeyword.USING).add(SpaceEnum.ONE).add(new TextImpl(u))
                .add(SymbolEnum.SEMICOLON).add(SpaceEnum.NEWLINE));
        usingStatics.forEach(u -> out.add(CSharpKeyword.USING).add(SpaceEnum.ONE).add(KeywordImpl.STATIC)
                .add(SpaceEnum.ONE).add(new TextImpl(u)).add(SymbolEnum.SEMICOLON).add(SpaceEnum.NEWLINE));
        if (!namespace.isEmpty()) {
            if (!usings.isEmpty() || !usingStatics.isEmpty() || !externAliases.isEmpty()) out.add(SpaceEnum.NEWLINE);
            out.add(CSharpKeyword.NAMESPACE).add(SpaceEnum.ONE).add(new TextImpl(namespace)).add(SymbolEnum.SEMICOLON)
                    .add(SpaceEnum.NEWLINE);
        }
        return out.add(types);
    }

    static final String EXTERN_ALIAS = "extern alias ";

    private static boolean library(String qualifiedName) {
        return qualifiedName.startsWith("java.") || qualifiedName.startsWith("javax.");
    }

    /** The nested types of {@code typeInfo}, at any depth, that are printed in the namespace. */
    private static List<TypeInfo> hoisted(TypeInfo typeInfo, List<TypeInfo> found) {
        for (TypeInfo sub : typeInfo.subTypes()) {
            if (sub.isSynthetic()) continue;
            if (CSharpNames.hoisted(sub)) found.add(sub);
            hoisted(sub, found);
        }
        return found;
    }

    /**
     * The type of a static import, {@code A.B.C} for {@code static a.b.C.m} and {@code static a.b.C.*}. The package
     * ends at the first segment that starts with a capital, Java's convention for a type.
     */
    private static String staticImportOwner(String importString) {
        String[] segments = importString.replaceFirst("^static\\s+", "").split("\\.");
        int firstType = 0;
        while (firstType < segments.length - 1 && !Character.isUpperCase(segments[firstType].charAt(0))) firstType++;
        String packageName = String.join(".", Arrays.copyOfRange(segments, 0, firstType));
        boolean library = library(packageName);
        String namespace = CSharpNames.namespace(packageName, !library);
        String type = String.join(".", Arrays.copyOfRange(segments, firstType, segments.length - 1));
        return namespace.isEmpty() ? type : namespace + "." + type;
    }
}
