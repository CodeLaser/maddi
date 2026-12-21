package io.codelaser.maddi.inspection.openjdk;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Stream;

import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.inspection.api.integration.JavaInspector;
import io.codelaser.maddi.inspection.api.parser.Summary;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * A type both in a source set this set depends on and in a jar on its class path: the source set's wins, as on the
 * class path Maven and Gradle give a test compilation (the project's own classes before the dependency jars).
 * <p>
 * Found on commons-lang (engine request E-1 of 2026-12-14): its tests depend on commons-text, which brings
 * commons-lang3-3.20.0.jar, the published copy of the library being loaded. javac took
 * {@code org.apache.commons.lang3.TimeZones} from that jar, which lacks the newer field {@code SORTED_AVAILABLE_IDS},
 * and the test source set failed to load ("Unresolved symbol"). The jar came first on javac's class path because
 * {@code JavaInspectorImpl} added every jar before the class files of the source sets.
 */
public class TestSourceSetBeforeJar {

    private static final String BASE_FQN = "a.b.Base";
    private static final String USER_FQN = "c.d.User";

    // the released copy, in the jar: no greet()
    @Language("java")
    private static final String BASE_RELEASED = """
            package a.b;
            public class Base {
                public String name() { return "base"; }
            }
            """;

    // the project's own, newer: greet() added since the release
    @Language("java")
    private static final String BASE_NOW = """
            package a.b;
            public class Base {
                public String name() { return "base"; }
                public String greet() { return "hello"; }
            }
            """;

    @Language("java")
    private static final String USER = """
            package c.d;
            import a.b.Base;
            public class User {
                public String use(Base base) { return base.greet(); }
            }
            """;

    @TempDir
    Path root;

    @DisplayName("the main source set's Base wins over the released Base in a jar the test set also depends on")
    @Test
    public void sourceSetWins() throws IOException {
        // the jar: the released Base
        Path releasedSrc = Files.createDirectories(root.resolve("released-src/a/b"));
        Files.writeString(releasedSrc.resolve("Base.java"), BASE_RELEASED);
        Path releasedClasses = Files.createDirectories(root.resolve("released-classes"));
        compile(List.of(releasedSrc.resolve("Base.java")), releasedClasses);
        Path jar = root.resolve("base-1.0.jar");
        pack(releasedClasses, jar);

        // main: today's Base, built (class file newer than its source, as after a build)
        Path mainSrc = Files.createDirectories(root.resolve("main-src/a/b"));
        Files.writeString(mainSrc.resolve("Base.java"), BASE_NOW);
        Path mainClasses = Files.createDirectories(root.resolve("main-classes"));
        compile(List.of(mainSrc.resolve("Base.java")), mainClasses);
        Files.setLastModifiedTime(mainSrc.resolve("Base.java"), FileTime.fromMillis(
                Files.getLastModifiedTime(mainClasses.resolve("a/b/Base.class")).toMillis() - 10_000));

        Path testSrc = Files.createDirectories(root.resolve("test-src/c/d"));
        Files.writeString(testSrc.resolve("User.java"), USER);

        SourceSet lib = new SourceSetImpl.Builder().setName("base-1.0.jar")
                .setSourceDirectories(List.of()).setUri(jar.toUri())
                .setLibrary(true).setExternalLibrary(true).build();
        SourceSet main = new SourceSetImpl.Builder().setName("main")
                .setSourceDirectories(List.of(root.resolve("main-src"))).setUri(mainClasses.toUri()).build();
        // the jar listed before main, as a dependency brought in by a test tool can be
        SourceSet test = new SourceSetImpl.Builder().setName("test")
                .setSourceDirectories(List.of(root.resolve("test-src"))).setUri(root.resolve("test-classes").toUri())
                .setDependencies(List.of(lib, main)).setTest(true).build();

        JavaInspector javaInspector = new JavaInspectorImpl(true, false);
        javaInspector.initialize(new InputConfigurationImpl.Builder()
                .addSourceSets(main, test)
                .addClassPath(InputConfigurationImpl.DEFAULT_MODULES)
                .addClassPathParts(lib)
                .build());
        Summary summary = javaInspector.parse(Map.of(),
                new JavaInspector.ParseOptions.Builder().setFailFast(false).build());

        List<String> types = summary.types().stream().map(TypeInfo::fullyQualifiedName).sorted().toList();
        assertEquals(List.of(BASE_FQN, USER_FQN), types,
                "User calls greet(), which only main's Base has; with the jar's Base first it does not resolve and"
                + " User is dropped. Messages: " + messages(summary));
        assertFalse(summary.haveErrors(), "the parse must be clean: " + messages(summary));
    }

    private static List<String> messages(Summary summary) {
        return Stream.concat(summary.parseExceptions().stream(), summary.parseWarnings().stream())
                .map(e -> String.valueOf(e.getMessage())).toList();
    }

    private static void pack(Path classes, Path archive) throws IOException {
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(archive));
             Stream<Path> files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                out.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, out);
                out.closeEntry();
            }
        }
    }

    private static void compile(List<Path> files, Path outputDir) throws IOException {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        try (StandardJavaFileManager fm = compiler.getStandardFileManager(null, null, null)) {
            fm.setLocation(StandardLocation.CLASS_OUTPUT, List.of(outputDir.toFile()));
            Iterable<? extends JavaFileObject> units = fm.getJavaFileObjectsFromPaths(files);
            assertTrue(compiler.getTask(null, fm, null, List.of(), null, units).call(), "could not compile");
        }
    }
}
