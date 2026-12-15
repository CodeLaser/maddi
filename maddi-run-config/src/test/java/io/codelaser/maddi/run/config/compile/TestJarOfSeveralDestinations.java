package io.codelaser.maddi.run.config.compile;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.codelaser.maddi.cst.api.element.SourceSet;

/**
 * Caffeine's packaged jar in miniature (2026-12-15), ON DISK, like {@link TestShadedJar}.
 * <pre>
 *   caffeine/caffeine/build/classes/java/main      Caffeine, Cache                    (207 classes on caffeine)
 *   caffeine/caffeine/build/classes/java/codeGen   the generated node classes PS, PSA, SSLA (528 on caffeine)
 *   caffeine/caffeine/build/libs/caffeine-3.3.0-SNAPSHOT.jar
 *                                                  BOTH of those, and nothing else
 *   caffeine/guava/build/classes/java/main         compiled against the jar ONLY
 * </pre>
 * The jar holds codeGen's classes for the most part (3 of 5 here, 528 of 735 on caffeine), so
 * {@link JarContentOwner} gives it to codeGen, and the name rule's answer, caffeine/main, was replaced. guava/main
 * then depended on codeGen alone, the parse could not resolve Caffeine and Cache in guava's sources, and dropped
 * three compilation units. javac saw every class in the jar, so the consumer depends on every destination the jar
 * holds classes of.
 */
public class TestJarOfSeveralDestinations {

    private record Invocation(String destination, List<String> sourcePath, List<String> classpath,
                              List<String> modulePath) implements CompileInvocation {
        @Override
        public List<String> sourceFiles() {
            return List.of();
        }

        @Override
        public String encoding() {
            return null;
        }
    }

    private static void classFile(Path root, String name) throws IOException {
        Path p = root.resolve(name);
        Files.createDirectories(p.getParent());
        Files.write(p, new byte[]{(byte) 0xCA, (byte) 0xFE});
    }

    private static void jar(Path jar, String... classFiles) throws IOException {
        Files.createDirectories(jar.getParent());
        try (OutputStream os = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(os)) {
            for (String c : classFiles) {
                zip.putNextEntry(new ZipEntry(c));
                zip.write(new byte[]{(byte) 0xCA, (byte) 0xFE});
                zip.closeEntry();
            }
        }
    }

    private record Build(CompileListToSourceSets.Result result, String guava) {
        SourceSet set(String destination) {
            return result.jSourceSets().stream().filter(js -> js.invocation().destination().equals(destination))
                    .findFirst().orElseThrow().sourceSet();
        }

        List<String> libraries() {
            return result.jars().stream().map(SourceSet::name).sorted().toList();
        }

        List<String> deps(String destination) {
            return set(destination).dependencies().stream().map(SourceSet::name).toList();
        }
    }

    /** @param onModulePath guava names the jar on --module-path (caffeine's real form), else on -classpath */
    private static Build build(Path dir, boolean onModulePath) throws IOException {
        Path root = dir.resolve("caffeine");
        String main = root + "/caffeine/build/classes/java/main";
        String codeGen = root + "/caffeine/build/classes/java/codeGen";
        String jar = root + "/caffeine/build/libs/caffeine-3.3.0-SNAPSHOT.jar";
        String guava = root + "/guava/build/classes/java/main";

        classFile(Path.of(main), "com/github/benmanes/caffeine/cache/Caffeine.class");
        classFile(Path.of(main), "com/github/benmanes/caffeine/cache/Cache.class");
        classFile(Path.of(codeGen), "com/github/benmanes/caffeine/cache/PS.class");
        classFile(Path.of(codeGen), "com/github/benmanes/caffeine/cache/PSA.class");
        classFile(Path.of(codeGen), "com/github/benmanes/caffeine/cache/SSLA.class");
        jar(Path.of(jar),
                "com/github/benmanes/caffeine/cache/Caffeine.class",
                "com/github/benmanes/caffeine/cache/Cache.class",
                "com/github/benmanes/caffeine/cache/PS.class",
                "com/github/benmanes/caffeine/cache/PSA.class",
                "com/github/benmanes/caffeine/cache/SSLA.class");

        List<String> jarOnly = List.of(jar);
        CompileListToSourceSets.Result r = new CompileListToSourceSets(root.toString()).compute(List.of(
                new Invocation(main, List.of(root + "/caffeine/src/main/java"), null, List.of()),
                new Invocation(codeGen, List.of(root + "/caffeine/build/generated/sources/node"), List.of(main), null),
                new Invocation(guava, List.of(root + "/guava/src/main/java"),
                        onModulePath ? null : jarOnly, onModulePath ? jarOnly : null)));
        return new Build(r, guava);
    }

    @DisplayName("a jar holding the classes of two destinations: its consumer on --module-path depends on both")
    @Test
    public void modulePathConsumerDependsOnBoth(@TempDir Path dir) throws IOException {
        Build b = build(dir, true);
        assertEquals(List.of("caffeine/codeGen", "caffeine/main"), b.deps(b.guava()),
                "guava/main's dependencies, as computed; the jar holds the classes of caffeine/codeGen AND"
                + " caffeine/main, and javac compiled guava against all of them");
    }

    @DisplayName("the same on -classpath")
    @Test
    public void classPathConsumerDependsOnBoth(@TempDir Path dir) throws IOException {
        Build b = build(dir, false);
        assertEquals(List.of("caffeine/codeGen", "caffeine/main"), b.deps(b.guava()),
                "guava/main's dependencies, as computed; the jar holds the classes of caffeine/codeGen AND"
                + " caffeine/main, and javac compiled guava against all of them");
    }

    @DisplayName("the jar is the destinations' output, not a library: its classes are parsed from source only")
    @Test
    public void theJarIsNoLibrary(@TempDir Path dir) throws IOException {
        Build b = build(dir, true);
        assertFalse(b.libraries().contains("caffeine-3.3.0-SNAPSHOT.jar"),
                "the computed libraries must not hold the jar, its classes would be parsed twice: " + b.libraries());
    }
}
