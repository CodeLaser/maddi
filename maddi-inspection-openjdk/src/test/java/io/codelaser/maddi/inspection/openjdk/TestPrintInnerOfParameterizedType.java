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

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import javax.tools.JavaCompiler;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.io.TempDir;

import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.inspection.api.integration.JavaInspector;
import io.codelaser.maddi.inspection.api.parser.ParseResult;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * Forms of {@code Outer<String>.Inner<Integer>}, printed and compiled (CodeLaser/maddi#301). Only javac can tell
 * whether a name means the right type.
 */
public class TestPrintInnerOfParameterizedType {

    private static final String P = """
            package a.c;
            public class P {
                public static class SO<T> {
                    public class In<I> { public class Deep<D> { } public class Plain { } }
                    public class NoArgs { }
                }
                public static class Mid { public class Outer<T> { public class In<I> { } } }
                public class Outer<T> {
                    public class In<I> { }
                    public class NoArgs { }
                }
            }
            """;
    private static final String O = """
            package a.c;
            public class O<T> { public class In<I> { public In() { } } public class NoArgs { } }
            """;
    private static final String N = """
            package a.c;
            import java.lang.annotation.*;
            @Target(ElementType.TYPE_USE) public @interface N { }
            """;

    // body of a class b.X, or a whole file when it starts with 'package'; what the printed text must contain
    private static final Map<String, List<String>> FORMS = new LinkedHashMap<>();

    static {
        FORMS.put("import a.c.P.SO;|SO<String>.In<Integer> f;", List.of("SO<String>.In<Integer> f"));
        FORMS.put("import a.c.P;|P.SO<String>.In<Integer> f;", List.of("P.SO<String>.In<Integer> f"));
        FORMS.put("|a.c.P.SO<String>.In<Integer> f;", List.of("SO<String>.In<Integer> f"));
        FORMS.put("|a.c.P.SO<String>.In<Integer> f; static class P { }", List.of("a.c.P.SO<String>.In<Integer> f"));
        FORMS.put("|a.c.O<String>.In<Integer> f; static class O { }", List.of("a.c.O<String>.In<Integer> f"));
        FORMS.put("import a.c.P;|P.Outer<String>.In<Integer> f;", List.of("P.Outer<String>.In<Integer> f"));
        FORMS.put("import a.c.P.Outer;|Outer<String>.In<Integer> f;", List.of("Outer<String>.In<Integer> f"));
        FORMS.put("import a.c.P;|P.Mid.Outer<String>.In<Integer> f;", List.of("P.Mid.Outer<String>.In<Integer> f"));
        FORMS.put("import a.c.*;|O<String>.@N In<Integer> f;", List.of("O<String>.@N In<Integer> f"));
        FORMS.put("import a.c.*;|@N O<String>.In<Integer> f;", List.of("In<Integer> f"));
        FORMS.put("import a.c.*;|P.SO<String>.@N In<Integer> f;", List.of("SO<String>.@N In<Integer> f"));
        FORMS.put("import a.c.*;|O<String>.In<@N Integer> f;", List.of("O<String>.In<@N Integer> f"));
        FORMS.put("import a.c.*;|O<String>.@N NoArgs f;", List.of("NoArgs f"));
        FORMS.put("import a.c.*;|O<String>.NoArgs f;", List.of("O<String>.NoArgs f"));
        FORMS.put("import a.c.*;|P.SO<String>.NoArgs f;", List.of("SO<String>.NoArgs f"));
        FORMS.put("import a.c.*;|P.SO<String>.In<Integer>.Deep<Long> f;", List.of("SO<String>.In<Integer>.Deep<Long> f"));
        FORMS.put("import a.c.*;|P.SO<String>.In<Integer>.Plain f;", List.of("SO<String>.In<Integer>.Plain f"));
        FORMS.put("import a.c.*;|O<String>.In<Integer>[] f; O<String>.@N In<Integer> @N [] g;", List.of("O<String>.In<Integer>[] f"));
        FORMS.put("import a.c.*;|java.util.List<? extends P.SO<String>.In<Integer>> f;", List.of("? extends P.SO<String>.In<Integer>"));
        FORMS.put("import a.c.*;|Object m(Object o) { return (O<String>.In<Integer>) o; }", List.of("(O<String>.In<Integer>)"));
        FORMS.put("import a.c.*;|Object m(O<String> o) { O<String>.In<Integer> i = o.new In<Integer>(); O<String>.In<Integer> j = o.new In<>(); return i; }",
                List.of("o.new In<Integer>()"));
        FORMS.put("import a.c.*;|static class E extends O<String>.In<Integer> { E(O<String> o) { o.super(); } }",
                List.of("extends O<String>.In<Integer>"));
        FORMS.put("|a.c.O.In f; a.c.P.SO.In g; a.c.P.Outer.In h;", List.of("O.In f"));
        FORMS.put("|class Own<T> { class In<I> { } In<Integer> same; Own<String>.In<Integer> f; } Own<Long>.In<Integer> f;",
                List.of("Own<String>.In<Integer> f", "Own<Long>.In<Integer> f"));
        FORMS.put("import a.c.O;|static class S extends O<String> { In<Integer> f; NoArgs g; }", List.of(" f"));
    }

    @TempDir
    Path root;

    @DisplayName("printed, and compiled")
    @TestFactory
    public Stream<DynamicTest> forms() {
        int[] n = {0};
        return FORMS.entrySet().stream().map(e -> {
            int i = n[0]++;
            return DynamicTest.dynamicTest(e.getKey(), () -> check(root.resolve("t" + i), e.getKey(), e.getValue()));
        });
    }

    private static void check(Path dir, String form, List<String> expected) throws IOException {
        int bar = form.indexOf('|');
        String source = "package b;\n" + form.substring(0, bar) + "\nclass X {\n    " + form.substring(bar + 1) + "\n}\n";
        Path in = dir.resolve("in");
        write(in, "a/c/P.java", P);
        write(in, "a/c/O.java", O);
        write(in, "a/c/N.java", N);
        write(in, "b/X.java", source);
        assertEquals("", compile(in, dir.resolve("classes")), "the source itself");

        SourceSet set = new SourceSetImpl.Builder().setName("main").setSourceDirectories(List.of(in))
                .setUri(dir.resolve("classes").toUri()).build();
        JavaInspector inspector = new JavaInspectorImpl(true, false);
        inspector.initialize(new InputConfigurationImpl.Builder().addSourceSets(set)
                .addClassPath(InputConfigurationImpl.DEFAULT_MODULES).build());
        ParseResult parseResult = inspector.parse(Map.of(), JavaInspectorImpl.DETAILED_SOURCES).parseResult();
        CompilationUnit unit = parseResult.findType("b.X").compilationUnit();
        String printed = inspector.print2(unit);
        compilePrinted(dir.resolve("out"), printed);
        String oneLine = printed.replaceAll("\\s+", " ");
        for (String s : expected) assertTrue(oneLine.contains(s), "expected " + s + " in\n" + printed);

        // imports the names as they were written
        compilePrinted(dir.resolve("out2"), inspector.print2(unit,
                inspector.runtime().qualificationExistingSources(), inspector.importComputer(4, set)));
    }

    private static void compilePrinted(Path out, String printed) throws IOException {
        write(out, "a/c/P.java", P);
        write(out, "a/c/O.java", O);
        write(out, "a/c/N.java", N);
        write(out, "b/X.java", printed);
        assertEquals("", compile(out, out.resolve("classes")), "printed:\n" + printed);
    }

    private static String compile(Path sources, Path classes) throws IOException {
        Files.createDirectories(classes);
        JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
        StringWriter errors = new StringWriter();
        try (StandardJavaFileManager fm = javac.getStandardFileManager(null, null, null);
             Stream<Path> files = Files.walk(sources)) {
            List<Path> list = new ArrayList<>(files.filter(f -> f.toString().endsWith(".java")).toList());
            boolean ok = javac.getTask(errors, fm, null, List.of("-d", classes.toString(), "-Xlint:none", "-nowarn"),
                    null, fm.getJavaFileObjectsFromPaths(list)).call();
            return ok ? "" : errors.toString();
        }
    }

    private static void write(Path sourceRoot, String file, String content) throws IOException {
        Path path = sourceRoot.resolve(file);
        Files.createDirectories(path.getParent());
        Files.writeString(path, content);
    }
}
