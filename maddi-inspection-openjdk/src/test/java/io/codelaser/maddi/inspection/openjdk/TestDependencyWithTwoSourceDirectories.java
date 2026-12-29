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

import static io.codelaser.maddi.inspection.api.integration.JavaInspector.InvalidationState.*;
import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.inspection.api.integration.JavaInspector;
import io.codelaser.maddi.inspection.api.parser.ParseResult;
import io.codelaser.maddi.inspection.api.parser.Summary;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;
import io.codelaser.maddi.run.rewire.ReparseOracle;

/**
 * A source set of two source directories, the first of which stands in for its class output, as the build plugins write
 * it: a set that depends on it finds the types of both (CodeLaser/maddi#300).
 */
public class TestDependencyWithTwoSourceDirectories {

    private static final String USE = """
            package t;
            public class Use {
                int use(a.Written w, a.Generated g) { return w.n() + g.n(); }
            }
            """;

    @TempDir
    Path root;

    @BeforeEach
    public void files() throws IOException {
        write("java/a/Written.java", "package a;\npublic class Written {\n    public int n() { return 1; }\n}\n");
        write("generated/a/Generated.java",
                "package a;\npublic class Generated {\n    public int n() { return new Written().n(); }\n}\n");
        write("test/t/Use.java", USE);
    }

    @DisplayName("a full parse, and a re-parse of the one file that uses both; no warning")
    @Test
    public void absolute() throws IOException {
        check(null, root.resolve("java"), root.resolve("generated"));
    }

    @DisplayName("source directories relative to the working directory")
    @Test
    public void relative() throws IOException {
        check(root, Path.of("java"), Path.of("generated"));
    }

    @DisplayName("a real class output: the source directories are not looked at")
    @Test
    public void classOutput() throws IOException {
        Files.createDirectories(root.resolve("classes"));
        SourceSet main = new SourceSetImpl.Builder().setName("main").setUri(root.resolve("classes").toUri())
                .setSourceDirectories(List.of(root.resolve("java"), root.resolve("generated"))).build();
        Summary summary = parse(inspector(null, main), JavaInspectorImpl.DETAILED_SOURCES);
        List<Summary.ClassOutputProblem> problems = summary.classOutputProblems();
        assertEquals(1, problems.size());
        assertEquals(List.of("a.Generated", "a.Written"), problems.getFirst().missing());
    }

    private void check(Path workingDirectory, Path... directories) throws IOException {
        SourceSet main = new SourceSetImpl.Builder().setName("main").setUri(root.resolve("java").toUri())
                .setSourceDirectories(List.of(directories)).build();
        JavaInspector inspector = inspector(workingDirectory, main);
        Summary first = parse(inspector, JavaInspectorImpl.DETAILED_SOURCES);
        assertEquals(List.of(), first.parseWarnings());
        checkUse(first.parseResult());

        write("test/t/Use.java", USE.replace("return w.n()", "return 1 + w.n()"));
        Summary second = parse(inspector, new JavaInspector.ParseOptions.Builder().setDetailedSources(true)
                .setInvalidated(t -> "t.Use".equals(t.fullyQualifiedName()) ? INVALID : UNCHANGED).build());
        assertEquals(List.of(), second.parseWarnings());
        checkUse(second.parseResult());
        assertSame(first.parseResult().findType("a.Generated"), second.parseResult().findType("a.Generated"));
    }

    private static void checkUse(ParseResult parseResult) {
        TypeInfo use = parseResult.findType("t.Use");
        assertNotNull(use, "dropped");
        assertSame(parseResult.findType("a.Generated"),
                use.findUniqueMethod("use", 2).parameters().getLast().parameterizedType().typeInfo());
        assertEquals(List.of(), ReparseOracle.staleReferences(parseResult));
    }

    private JavaInspector inspector(Path workingDirectory, SourceSet main) throws IOException {
        SourceSet test = new SourceSetImpl.Builder().setName("test").setUri(root.resolve("test").toUri())
                .setSourceDirectories(List.of(root.resolve("test"))).setDependencies(List.of(main)).build();
        JavaInspector inspector = new JavaInspectorImpl(true, false);
        inspector.initialize(new InputConfigurationImpl.Builder().addSourceSets(main, test)
                .setWorkingDirectory(workingDirectory == null ? null : workingDirectory.toString())
                .addClassPath(InputConfigurationImpl.DEFAULT_MODULES).build());
        return inspector;
    }

    private static Summary parse(JavaInspector inspector, JavaInspector.ParseOptions options) {
        return inspector.parse(Map.of(), new JavaInspector.ParseOptions(false, options.detailedSources(),
                options.invalidated(), options.parallel(), options.lombok(), options.ignoreModule(),
                options.parameterNames(), options.syntheticListField()));
    }

    private void write(String file, String content) throws IOException {
        Path path = root.resolve(file);
        Files.createDirectories(path.getParent());
        Files.writeString(path, content);
    }
}
