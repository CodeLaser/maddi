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

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.element.ModuleInfo;
import io.codelaser.maddi.cst.impl.output.QualificationImpl;
import io.codelaser.maddi.java.openjdk.CommonTest;

public class TestModuleInfo extends CommonTest {
    private static final String SCAN = """
            package maddi.openjdk;
            public class Scan {
            }
            """;
    private static final String SUPPORT = """
            package maddi.support;
            public class Support {
            }
            """;
    private static final String ABC = """
            package a.b;
            public class C {
            }
            """;
    private static final String DD = """
            package d;
            public class D {
            }
            """;
    private static final String CDD = """
            package c.d;
            public class D {
            }
            """;
    private static final String CDE = """
            package c.d;
            public class E {
            }
            """;
    private static final String CDF = """
            package c.d;
            public class F {
            }
            """;

    @Language("java")
    private static final String MODULE_INFO = """
            module maddi.openjdk {
                requires jdk.net;
                requires transitive java.instrument;
                requires static java.logging;
                requires transitive static java.compiler;
                requires java.xml;
            
                exports maddi.openjdk;
                exports a.b to java.management;
            
                /*we must open*/
                opens a.b to java.datatransfer;
            
                uses a.b.C;
                // usesComment
                uses d.D;
            
                provides a.b.C with c.d.E;
                provides c.d.D with c.d.F, c.d.E;
            }
            """;

    @Test
    public void test0() {
        Map<String, String> map = new HashMap<>();
        map.put("a.b.C", ABC);
        map.put("d.D", DD);
        map.put("c.d.D", CDD);
        map.put("c.d.E", CDE);
        map.put("c.d.F", CDF);
        map.put("maddi.openjdk.Scan", SCAN);
        map.put("maddi.support.Support", SUPPORT);
        map.put("module-info", MODULE_INFO);

        ModuleInfo moduleInfo = scan(true, map).modules().getFirst();

        // the module name itself is retrievable via detail(moduleInfo.name())
        assertEquals("maddi.openjdk", moduleInfo.name());
        assertNotNull(moduleInfo.source().detailedSources().detail(moduleInfo.name()));
        assertEquals("1-8:1-20", // 'maddi.openjdk' in 'module maddi.openjdk {'
                moduleInfo.source().detailedSources().detail(moduleInfo.name()).compact2());

        List<ModuleInfo.Requires> requires = moduleInfo.requires();
        assertEquals(5, requires.size());
        assertTrue(requires.get(1).isTransitive());
        assertFalse(requires.get(1).isStatic());
        assertTrue(requires.get(2).isStatic());
        assertFalse(requires.get(2).isTransitive());
        assertEquals("java.compiler", requires.get(3).name());
        assertTrue(requires.get(3).isStatic());
        assertTrue(requires.get(3).isTransitive());

        List<ModuleInfo.Exports> exports = moduleInfo.exports();
        assertEquals(2, exports.size());
        assertEquals("maddi.openjdk", exports.getFirst().packageName());
        assertNull(exports.getFirst().toPackageNameOrNull());
        assertEquals("java.management", exports.getLast().toPackageNameOrNull());

        List<ModuleInfo.Opens> opens = moduleInfo.opens();
        assertEquals(1, opens.size());
        ModuleInfo.Opens o0 = opens.getFirst();
        assertEquals("a.b", o0.packageName());
        assertEquals("java.datatransfer", o0.toPackageNameOrNull());
        assertEquals("12-11:12-13", o0.source().detailedSources().detail(o0.packageName()).compact2());
        assertEquals("12-18:12-34", o0.source().detailedSources().detail(o0.toPackageNameOrNull()).compact2());
        assertEquals("we must open", o0.comments().getFirst().comment());

        List<ModuleInfo.Uses> uses = moduleInfo.uses();
        assertEquals(2, uses.size());
        assertTrue(uses.getFirst().comments().isEmpty());
        assertEquals(" usesComment", uses.getLast().comments().getFirst().comment());

        List<ModuleInfo.Provides> provides = moduleInfo.provides();
        assertEquals(2, provides.size());
        ModuleInfo.Provides p0 = provides.getFirst();
        assertEquals("a.b.C", p0.api());
        assertEquals(List.of("c.d.E"), p0.implementations());
        // a multi-implementation 'provides c.d.D with c.d.F, c.d.E;' keeps EVERY implementation, in order
        ModuleInfo.Provides p1 = provides.getLast();
        assertEquals("c.d.D", p1.api());
        assertEquals(List.of("c.d.F", "c.d.E"), p1.implementations());

        assertFalse(moduleInfo.open());
    }

    /** A framework reads a module's annotations; a class written only there is used. */
    @Test
    public void annotations() {
        Map<String, String> map = new HashMap<>();
        map.put("a.b.Registers", """
                package a.b;
                public @interface Registers {
                    Class<?> value();
                }
                """);
        map.put("a.b.C", ABC);
        map.put("module-info", """
                @a.b.Registers(a.b.C.class)
                module m.example {
                    requires java.xml;
                }
                """);
        ModuleInfo moduleInfo = scan(true, map).modules().getFirst();

        assertEquals(1, moduleInfo.annotations().size());
        assertEquals("a.b.Registers", moduleInfo.annotations().getFirst().typeInfo().fullyQualifiedName());
        assertEquals(List.of("a.b.C", "a.b.Registers"), moduleInfo.typesReferenced(_ -> true)
                .map(tr -> tr.typeInfo().fullyQualifiedName()).distinct().sorted().toList());
        assertTrue(moduleInfo.print(QualificationImpl.FULLY_QUALIFIED_NAMES).toString()
                        .startsWith("@a.b.Registers(a.b.C.class)"),
                "the printed module keeps its annotation: "
                + moduleInfo.print(QualificationImpl.FULLY_QUALIFIED_NAMES));
    }
}
