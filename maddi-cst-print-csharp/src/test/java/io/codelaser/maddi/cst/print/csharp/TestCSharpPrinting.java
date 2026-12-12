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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.statement.Statement;

/**
 * Printing fragments with the printers directly, as simplification's part extraction prints the new methods, records
 * and call sites it splices into C# source: each entry point called on its own is a print of its own, and
 * {@link CSharpPrinting#with} makes several one print under a program; a C# program's records
 * ({@link CSharpProgram.Origin#CSHARP}) keep C#'s ToString.
 */
public class TestCSharpPrinting extends CommonJavaToCSharp {

    private static final String SUM = """
            package a.b;
            class X {
                int f() { int sum = 1; return sum; }
                void g(int sum) { }
            }
            """;

    private static final String RECORD = """
            package a.b;
            class Y {
                private record R(int i, int sum) { }
                int h(R r) { return r.sum(); }
            }
            """;

    private Qualification q() {
        return javaInspector.runtime().qualificationQualifyFromPrimaryType();
    }

    private static String text(OutputBuilder ob) {
        return ob.toString();
    }

    @Test
    public void separatePrintsShareNoNames() {
        TypeInfo x = parse(SUM).getFirst();
        Statement declaration = x.findUniqueMethod("f", 0).methodBody().statements().getFirst();
        MethodInfo g = x.findUniqueMethod("g", 1);
        String local = text(CSharpStatementPrinter.print(declaration, q()));
        assertTrue(local.contains("sum"), local);
        // before: the statement's scope stayed on the thread, and g's parameter became sum2
        String method = text(new CSharpMethodPrinter(x, g, true).print(q()));
        assertTrue(method.contains("int sum)"), method);
        assertFalse(method.contains("sum2"), method);
    }

    @Test
    public void onePrintSharesItsNames() {
        TypeInfo x = parse(SUM).getFirst();
        Statement declaration = x.findUniqueMethod("f", 0).methodBody().statements().getFirst();
        MethodInfo g = x.findUniqueMethod("g", 1);
        String method = CSharpPrinting.with(CSharpProgram.NONE, () -> {
            CSharpStatementPrinter.print(declaration, q());
            return text(new CSharpMethodPrinter(x, g, true).print(q()));
        });
        assertTrue(method.contains("sum2"), method);
    }

    @Test
    public void javaRecordHasJavasToString() {
        String csharp = csharp(RECORD);
        assertTrue(csharp.contains("JavaString.ValueOf"), csharp);
    }

    @Test
    public void csharpRecordKeepsItsOwnToString() {
        policy = policy.withOrigin(CSharpProgram.Origin.CSHARP);
        String csharp = csharp(RECORD);
        assertFalse(csharp.contains("ToString"), csharp);
        // a record class stays one: no struct analysis for a C# program
        assertTrue(csharp.contains("record R(int I, int Sum);"), csharp);
        assertFalse(csharp.contains("struct"), csharp);
    }

    @Test
    public void fragmentUnderACSharpProgram() {
        List<TypeInfo> types = parse(RECORD);
        CSharpProgram program = CSharpProgram.analyze(types,
                CSharpProgram.Policy.DEFAULT.withOrigin(CSharpProgram.Origin.CSHARP));
        TypeInfo r = types.getFirst().findSubType("R");
        String record = CSharpPrinting.with(program, () -> text(new CSharpTypePrinter(r, true)
                .print(new io.codelaser.maddi.cst.impl.info.ImportComputerImpl(), q(), true)));
        assertFalse(record.contains("ToString"), record);
    }
}
