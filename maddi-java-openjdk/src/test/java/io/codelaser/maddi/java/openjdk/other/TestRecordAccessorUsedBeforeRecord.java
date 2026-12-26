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
package io.codelaser.maddi.java.openjdk.other;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.java.openjdk.CommonTest;

/**
 * The accessor that the compiler supplies for a record component has the body {@code return this.f;}, also when a use
 * of it is scanned before the record (CodeLaser/maddi#282). It was empty then, and the analysis missed every
 * modification through the accessor.
 */
public class TestRecordAccessorUsedBeforeRecord extends CommonTest {

    private static final String RECORD = "    record P(StringBuilder row, int n) { }\n";

    private void assertAccessors(TypeInfo record) {
        for (String name : new String[]{"row", "n"}) {
            MethodInfo accessor = record.findUniqueMethod(name, 0);
            assertEquals("{return this." + name + ";}", accessor.methodBody().toString());
            assertTrue(accessor.isSynthetic());
            assertSame(record.getFieldByName(name, true), accessor.getSetField().field());
        }
    }

    private void nested(String use) {
        assertAccessors(scan("a.b.X", "package a.b;\npublic class X {\n" + use + RECORD + "}\n").findSubType("P"));
        assertAccessors(scan("a.b.Y", "package a.b;\npublic class Y {\n" + RECORD + use + "}\n").findSubType("P"));
    }

    @DisplayName("nested record, called before it and after it")
    @Test
    public void nestedCall() {
        nested("    static void u(P x) { x.row().append(x.n()); }\n");
    }

    @DisplayName("nested record, method references before it and after it")
    @Test
    public void nestedMethodReference() {
        nested("""
                    static java.util.function.Function<P, StringBuilder> u() { return P::row; }
                    static java.util.function.ToIntFunction<P> v() { return P::n; }
                """);
    }

    @DisplayName("nested record, not used")
    @Test
    public void notUsed() {
        nested("");
    }

    @DisplayName("a record in a type of its own, nested in the user")
    @Test
    public void deeper() {
        TypeInfo x = scan("a.b.X", """
                package a.b;
                public class X {
                    static void u(Holder.P x) { x.row().append(x.n()); }
                    static class Holder { record P(StringBuilder row, int n) { } }
                }
                """);
        assertAccessors(x.findSubType("Holder").findSubType("P"));
    }

    @DisplayName("top-level record in the same file, after its user")
    @Test
    public void topLevel() {
        TypeInfo x = scan("a.b.X", """
                package a.b;
                public class X {
                    static void u(P x) { x.row().append(x.n()); }
                }
                record P(StringBuilder row, int n) { }
                """);
        assertAccessors(x.findUniqueMethod("u", 1).parameters().getFirst().parameterizedType().typeInfo());
    }

    @DisplayName("an accessor written out keeps its own body")
    @Test
    public void writtenOut() {
        TypeInfo x = scan("a.b.X", """
                package a.b;
                public class X {
                    static void u(P x) { x.row().append(1); }
                    record P(StringBuilder row) {
                        public StringBuilder row() { return new StringBuilder(row); }
                    }
                }
                """);
        MethodInfo row = x.findSubType("P").findUniqueMethod("row", 0);
        assertEquals("{return new StringBuilder(this.row);}", row.methodBody().toString());
    }
}
