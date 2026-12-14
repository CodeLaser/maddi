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

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.info.ImportComputer;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.impl.info.ImportComputerImpl;
import io.codelaser.maddi.cst.print.FormattingOptionsImpl;
import io.codelaser.maddi.cst.print.formatter2.Formatter2Impl;
import io.codelaser.maddi.inspection.api.integration.JavaInspector;

/**
 * A type handed to {@link ImportComputer#add} is one the caller names in text it splices into the printed unit (the
 * part extraction of simplification copies method bodies as text). Nothing the printer prints names it, yet it must
 * come in scope as if something did: a {@code using} for its namespace, a {@code using static} for a nested type's
 * enclosing type, nothing for a type of the unit's own namespace or one C# has built in. The Kotlin printer imports
 * them already.
 */
public class TestAddedImports extends CommonJavaToCSharp {

    private static final String X = """
            package a.b;
            class X {
                void m() { }
            }
            """;
    private static final String Y = """
            package c.d;
            public class Y {
                public static class N { }
            }
            """;
    private static final String Z = """
            package a.b;
            class Z { }
            """;

    private String usings(TypeInfo printed, List<TypeInfo> added) {
        ImportComputer importComputer = new ImportComputerImpl();
        added.forEach(importComputer::add);
        CSharpCompilationUnitPrinter.Result result = new CSharpCompilationUnitPrinter(printed.compilationUnit(), true)
                .printWithMessages(importComputer, javaInspector.runtime().qualificationQualifyFromPrimaryType());
        String csharp = new Formatter2Impl(javaInspector.runtime(), new FormattingOptionsImpl.Builder().build())
                .write(result.output());
        return csharp.lines().filter(l -> l.startsWith("using ")).collect(Collectors.joining("\n"));
    }

    private Map<String, TypeInfo> parseAll() {
        return javaInspector.parse(Map.of("a.b.X", X, "c.d.Y", Y, "a.b.Z", Z),
                        new JavaInspector.ParseOptions.Builder().build()).parseResult().primaryTypes().stream()
                .collect(Collectors.toMap(TypeInfo::fullyQualifiedName, t -> t));
    }

    @Test
    public void nothingAdded() {
        Map<String, TypeInfo> types = parseAll();
        assertEquals("", usings(types.get("a.b.X"), List.of()));
    }

    @Test
    public void typeOfAnotherNamespace() {
        Map<String, TypeInfo> types = parseAll();
        assertEquals("using C.D;", usings(types.get("a.b.X"), List.of(types.get("c.d.Y"))));
    }

    @Test
    public void nestedType() {
        Map<String, TypeInfo> types = parseAll();
        TypeInfo n = types.get("c.d.Y").findSubType("N");
        assertEquals("using static C.D.Y;", usings(types.get("a.b.X"), List.of(n)));
    }

    @Test
    public void sameNamespaceAndBuiltIn() {
        Map<String, TypeInfo> types = parseAll();
        TypeInfo string = javaInspector.compiledTypesManager().type(String.class);
        assertEquals("", usings(types.get("a.b.X"), List.of(types.get("a.b.Z"), string)));
    }

    @Test
    public void mergedWithTheDerivedOnes() {
        Map<String, TypeInfo> types = parseAll();
        TypeInfo n = types.get("c.d.Y").findSubType("N");
        assertEquals("using C.D;\nusing static C.D.Y;",
                usings(types.get("a.b.X"), List.of(types.get("c.d.Y"), n, types.get("c.d.Y"))));
    }
}
