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
package io.codelaser.maddi.inspection.openjdk;

import static io.codelaser.maddi.inspection.api.integration.JavaInspector.TEST_PROTOCOL;
import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.inspection.api.parser.Summary;
import io.codelaser.maddi.inspection.api.resource.InputConfiguration;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * ONE CLASS IN TWO JARS, COMPLETED ON DEMAND (CodeLaser/maddi#246). A library type that another type's signature names
 * is registered without members, and gets them when a front end asks ({@code typeWithMembers}, the Kotlin one). The
 * name was then resolved by the javac task scanned last, whose class path can hold the other jar: jar 1's type got
 * jar 2's members, or no members and a single abstract method owned by jar 2's type.
 * <p>
 * Found on maddi's own tree: kotlin.jvm.functions.Function0 is in kotlin-stdlib and in IntelliJ's util-8.jar.
 */
public class TestSamOfSameNameInTwoJars {

    @Language("java")
    private static final String FN_V1 = """
            package lib;
            public interface Fn<R> {
                R invoke();
                interface Nested { int one(); }
            }
            """;

    /** Another version: one more method, in the type and in its nested type. */
    @Language("java")
    private static final String FN_V2 = """
            package lib;
            public interface Fn<R> {
                R invoke();
                default int onlyInV2() { return 2; }
                interface Nested { int one(); int two(); }
            }
            """;

    /** Names Fn in a signature: completing it registers Fn without members. */
    @Language("java")
    private static final String HOLDER = """
            package lib;
            public class Holder {
                public static <T> T run(Fn<? extends T> f, Fn.Nested n) { return f.invoke(); }
            }
            """;

    @Language("java")
    private static final String USE_HOLDER = """
            package ua;
            public class UA { public Object go(lib.Holder h) { return h; } }
            """;

    @Language("java")
    private static final String USE_FN = """
            package ub;
            public class UB { public int go(lib.Fn<String> f, lib.Fn.Nested n) { return f.onlyInV2() + n.two(); } }
            """;

    @Language("java")
    private static final String NO_USE = """
            package ub;
            public class UB { }
            """;

    private record Parsed(JavaInspectorImpl inspector, SourceSet lib1, SourceSet lib2, SourceSet a) {
        TypeInfo withMembers(SourceSet lib) {
            return inspector.compiledTypesManager().typeWithMembers("lib.Fn", lib);
        }
    }

    /** Set A sees jar 1 and is scanned first, set B sees jar 2 and is scanned last. */
    private static Parsed parse(Path tmp, String sourceB) throws Exception {
        SourceSet javaBase = SourceSetImpl.javaBase();
        SourceSet lib1 = library("v1", javaBase, compile(tmp, "v1",
                Map.of("lib.Fn", FN_V1, "lib.Holder", HOLDER, "lib.Other", HOLDER.replace("Holder", "Other"))));
        SourceSet lib2 = library("v2", javaBase, compile(tmp, "v2", Map.of("lib.Fn", FN_V2)));
        SourceSet a = new SourceSetImpl.Builder().setName(TEST_PROTOCOL + "A").setUri(URI.create("file:/a/"))
                .setDependencies(List.of(javaBase, lib1)).build();
        SourceSet b = new SourceSetImpl.Builder().setName(TEST_PROTOCOL + "B").setUri(URI.create("file:/b/"))
                .setDependencies(List.of(javaBase, lib2)).build();
        InputConfiguration ic = new InputConfigurationImpl.Builder()
                .addClassPathParts(javaBase, lib1, lib2).addSourceSets(a, b).build();
        JavaInspectorImpl inspector = new JavaInspectorImpl();
        inspector.initialize(ic);
        Map<SourceSet, Map<String, String>> sources = new LinkedHashMap<>();
        sources.put(a, Map.of("ua.UA", USE_HOLDER));
        sources.put(b, Map.of("ub.UB", sourceB));
        Summary summary = inspector.parseMultiSourceSet(sources, JavaInspectorImpl.DETAILED_SOURCES);
        assertFalse(summary.haveErrors(), "the parse succeeds: " + summary.parseExceptions());
        return new Parsed(inspector, lib1, lib2, a);
    }

    private static SourceSet library(String name, SourceSet javaBase, Path classes) {
        return new SourceSetImpl.Builder().setName(name).setUri(classes.toUri())
                .setLibrary(true).setExternalLibrary(true).setDependencies(List.of(javaBase)).build();
    }

    // sorted: a type used in source has its methods in the order of use
    private static void check(TypeInfo fn, SourceSet library, List<String> methods, List<String> nestedMethods) {
        assertEquals(library, fn.compilationUnit().sourceSet());
        assertTrue(fn.hasBeenInspected(), "complete");
        assertEquals(methods, fn.methods().stream().map(MethodInfo::name).sorted().toList());
        assertSame(fn, fn.singleAbstractMethod().typeInfo(), "the single abstract method is the type's own");
        assertEquals(1, fn.subTypes().size());
        TypeInfo nested = fn.findSubType("Nested");
        assertSame(fn, nested.primaryType());
        assertTrue(nested.hasBeenInspected(), "nested type complete");
        assertEquals(nestedMethods, nested.methods().stream().map(MethodInfo::name).sorted().toList());
    }

    @DisplayName("jar 1's type is not given the members of jar 2's, which the last scanned set sees")
    @Test
    public void membersOfTheOwnJar() throws Exception {
        Path tmp = Files.createTempDirectory("two-jars-");
        try {
            Parsed p = parse(tmp, NO_USE);
            TypeInfo touched = p.inspector.infoByFqn().getType("lib.Fn", p.a);
            assertFalse(touched.hasBeenInspected(), "only named by Holder's signature");

            TypeInfo fn1 = p.withMembers(p.lib1);
            assertSame(touched, fn1);
            check(fn1, p.lib1, List.of("invoke"), List.of("one"));
        } finally {
            delete(tmp);
        }
    }

    @DisplayName("jar 2's type is known already: jar 1's still gets its own members and single abstract method")
    @Test
    public void otherJarLoadedAlready() throws Exception {
        Path tmp = Files.createTempDirectory("two-jars-");
        try {
            Parsed p = parse(tmp, USE_FN);
            // the registry goes back to jar 1's copy, still without members
            assertNotNull(p.inspector.compiledTypesManager().type("lib.Other", p.a));

            TypeInfo fn1 = p.withMembers(p.lib1);
            TypeInfo fn2 = p.withMembers(p.lib2);
            assertNotSame(fn1, fn2);
            check(fn1, p.lib1, List.of("invoke"), List.of("one"));
            check(fn2, p.lib2, List.of("invoke", "onlyInV2"), List.of("one", "two"));
        } finally {
            delete(tmp);
        }
    }

    @DisplayName("jar 1's type was displaced by jar 2's: asking for it by its library still finds and completes it")
    @Test
    public void displacedCopy() throws Exception {
        Path tmp = Files.createTempDirectory("two-jars-");
        try {
            Parsed p = parse(tmp, USE_FN);
            check(p.withMembers(p.lib1), p.lib1, List.of("invoke"), List.of("one"));
            check(p.withMembers(p.lib2), p.lib2, List.of("invoke", "onlyInV2"), List.of("one", "two"));
        } finally {
            delete(tmp);
        }
    }

    private static Path compile(Path tmp, String name, Map<String, String> sources) throws IOException {
        Path src = Files.createDirectories(tmp.resolve(name + "-src"));
        Path classes = Files.createDirectories(tmp.resolve(name + "-classes"));
        for (Map.Entry<String, String> e : sources.entrySet()) {
            Path javaFile = src.resolve(e.getKey().replace('.', '/') + ".java");
            Files.createDirectories(javaFile.getParent());
            Files.writeString(javaFile, e.getValue());
        }
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        assertNotNull(compiler, "this test needs a JDK, not a JRE");
        List<String> args = new ArrayList<>(List.of("-d", classes.toString()));
        try (Stream<Path> walk = Files.walk(src)) {
            walk.filter(p -> p.toString().endsWith(".java")).map(Path::toString).forEach(args::add);
        }
        assertEquals(0, compiler.run(null, null, null, args.toArray(String[]::new)), "fixture compiles: " + name);
        return classes;
    }

    private static void delete(Path tmp) throws IOException {
        try (Stream<Path> walk = Files.walk(tmp)) {
            walk.sorted((x, y) -> y.getNameCount() - x.getNameCount()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                }
            });
        }
    }
}
