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
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** JUnit 5 as xUnit (maddi#242): the library option {@code junit=xunit}, and what the tests of a program use of Files. */
public class TestJavaToCSharpJUnit extends CommonJavaToCSharp {

    @BeforeEach
    public void xunit() {
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.choose("junit=xunit"));
    }

    @Test
    public void tests() {
        String cs = translate("CalcTest", """
                package a;
                import java.util.List;
                import java.util.concurrent.TimeUnit;
                import org.junit.jupiter.api.*;
                import org.opentest4j.AssertionFailedError;
                import static org.junit.jupiter.api.Assertions.*;
                @Timeout(value = 60, unit = TimeUnit.SECONDS)
                class CalcTest extends Base {
                    private int n;
                    @BeforeEach void init() { n = 1; }
                    @AfterEach void done() { n = 0; }
                    @Test void sum() {
                        assertEquals(2, n + 1);
                        assertEquals("a", "a", "the same");
                        assertEquals(1.0, 1.01, 0.1);
                        assertEquals(List.of(1), List.of(n), () -> "lists");
                        assertTrue(n > 0);
                        assertFalse(n > 1, "one");
                        assertNull(null);
                    }
                    @Test @DisplayName("it throws") @Tag("slow") void fails() {
                        var e = assertThrows(IllegalArgumentException.class, () -> check(-1));
                        assertInstanceOf(RuntimeException.class, e);
                        assertNotNull(e.getMessage());
                    }
                    @Disabled("later") @Test void later() { fail("not yet"); }
                    @Test void own() { assertThrows(Mismatch.class, () -> { throw new Mismatch("x"); }); }
                    static void check(int i) { if (i < 0) throw new IllegalArgumentException("negative"); }
                    static class Mismatch extends AssertionFailedError { Mismatch(String s) { super("no match: " + s); } }
                }
                abstract class Base {
                    int option() { return 0; }
                    @BeforeEach void setUp() { option(); }
                    @AfterEach void tearDown() { }
                }
                """);
        contains(cs, "public sealed class CalcTest : Base, IAsyncLifetime {");
        contains(cs, "Task IAsyncLifetime.InitializeAsync() { SetUp(); Init(); return Task.CompletedTask; }");
        contains(cs, "Task IAsyncLifetime.DisposeAsync() { Done(); TearDown(); return Task.CompletedTask; }");
        contains(cs, "[Fact(Skip = \"later\")]");
        contains(cs, "[Fact(DisplayName = \"it throws\")]");
        contains(cs, "[Trait(\"Category\", \"slow\")]");
        contains(cs, "public void Sum() {");
        contains(cs, "Assert.Equal(2, n + 1);");
        contains(cs, "JavaAssertions.Throws<ArgumentException>(");
        assertEquals(List.of(), messages.stream().filter(m -> m.code() == CSharpPrintCode.UNMAPPED_JDK).toList());
    }

    /** What is not mapped is said: a parameterized test would be lost without a word. */
    @Test
    public void unmapped() {
        translate("Unmapped", """
                package a;
                import org.junit.jupiter.api.*;
                public class Unmapped {
                    @RepeatedTest(3) public void again() { }
                }
                """);
        assertEquals(List.of("org.junit.jupiter.api.RepeatedTest"), messages.stream()
                .filter(m -> m.code() == CSharpPrintCode.UNMAPPED_JDK).map(m -> m.detail()).toList());
        // and no program gets a test library it did not ask for
        assertFalse(CSharpLibraries.DEFAULT.id().contains("junit"));
    }

    @Test
    public void files() {
        policy = CSharpProgram.Policy.DEFAULT;
        behaves("Tree", """
                package a;
                import java.io.*;
                import java.nio.charset.StandardCharsets;
                import java.nio.file.*;
                import java.nio.file.attribute.BasicFileAttributes;
                import java.util.*;
                public class Tree {
                    static List<String> names(Path dir, String glob) {
                        List<String> names = new ArrayList<>();
                        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, glob)) {
                            stream.forEach(p -> names.add(p.getFileName().toString()));
                        } catch (IOException e) {
                            throw new UncheckedIOException(e);
                        }
                        Collections.sort(names);
                        return names;
                    }
                    static void delete(Path file) throws IOException {
                        Files.walkFileTree(file, new SimpleFileVisitor<>() {
                            @Override
                            public FileVisitResult visitFile(Path f, BasicFileAttributes attrs) throws IOException {
                                Files.delete(f);
                                return FileVisitResult.CONTINUE;
                            }
                            @Override
                            public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                                Files.delete(dir);
                                return FileVisitResult.CONTINUE;
                            }
                        });
                    }
                    public static void main(String[] args) throws IOException {
                        Path root = Files.createTempDirectory("tree");
                        Path sub = Files.createDirectories(root.resolve("x").resolve("y"));
                        for (String n : List.of("A.class", "A$1.class", "A$B.class", "AB.class", "n.txt")) {
                            Files.copy(new ByteArrayInputStream(n.getBytes(StandardCharsets.UTF_8)), sub.resolve(n));
                        }
                        System.out.println(names(sub, "A$*.class") + " " + names(sub, "*.{txt,md}") + " " + names(sub, "A[!$]*"));
                        Path file = sub.resolve("n.txt");
                        Path relative = root.relativize(file);
                        System.out.println(relative + " " + root.resolve(relative).equals(file) + " "
                                           + Files.readString(root.resolve(relative), StandardCharsets.UTF_8));
                        System.out.println(Files.exists(sub) + " " + Files.isRegularFile(sub) + " " + Files.isRegularFile(file));
                        delete(root);
                        System.out.println(Files.exists(root) + " " + Files.isRegularFile(file));
                        try {
                            names(root, "*");
                        } catch (UncheckedIOException e) {
                            System.out.println("gone");
                        }
                        Map<String, Object> options = Map.ofEntries(Map.entry("a", "1"), Map.entry("b", 2));
                        System.out.println(options.get("a") + " " + options.get("b"));
                    }
                }
                """);
    }
}
