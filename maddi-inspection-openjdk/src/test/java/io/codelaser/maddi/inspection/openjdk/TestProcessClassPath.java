package io.codelaser.maddi.inspection.openjdk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.inspection.api.integration.JavaInspector;
import io.codelaser.maddi.inspection.api.resource.InputConfiguration;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * A source set without file dependencies, such as the test protocol's, resolves against the process class path, as
 * javac would by default, but without Gradle's {@code workerMain/gradle-worker.jar}. That jar is shared by every
 * Gradle process using the same Gradle home, and one of them may be rewriting it: on laser3 javac read it empty
 * ("zip END header not found"), and the parse failed with "tree.starImportScope is null" (2026-12-21).
 */
public class TestProcessClassPath {

    @TempDir
    Path root;

    @Test
    public void dropsGradleWorkerJar() {
        String sep = File.pathSeparator;
        List<File> files = JavaInspectorImpl.processClassPath(
                "/h/.gradle/caches/9.8.1/workerMain/gradle-worker.jar" + sep + "/lib/a.jar" + sep + sep + "/classes"
                + sep + "/elsewhere/gradle-worker.jar");
        assertEquals(List.of(new File("/lib/a.jar"), new File("/classes"), new File("/elsewhere/gradle-worker.jar")),
                files, "only the worker jar in a workerMain directory is Gradle's own");
        assertEquals(List.of(), JavaInspectorImpl.processClassPath(null));
        assertEquals(List.of(), JavaInspectorImpl.processClassPath(""));
    }

    @Language("java")
    private static final String INPUT = """
            package a.b;
            import org.junit.jupiter.api.Test;
            class X {
                @Test
                void t() { }
            }
            """;

    @Test
    public void anEmptyWorkerJarIsNotRead() throws IOException {
        // as on laser3: Gradle's worker jar, first on the class path, empty while another Gradle process writes it
        Path worker = Files.createDirectories(root.resolve("caches/9.8.1/workerMain")).resolve("gradle-worker.jar");
        Files.createFile(worker);
        String original = System.getProperty("java.class.path");
        System.setProperty("java.class.path", worker + File.pathSeparator + original);
        try {
            JavaInspector javaInspector = new JavaInspectorImpl();
            InputConfiguration inputConfiguration = new InputConfigurationImpl.Builder()
                    .addClassPathParts(SourceSetImpl.javaBase(), SourceSetImpl.sourceSetOf(Test.class))
                    .addSourceSets(SourceSetImpl.testProtocolSourceSet())
                    .build();
            javaInspector.initialize(inputConfiguration);
            // javac finds org.junit.jupiter.api.Test on the process class path: the test protocol has no dependencies
            // (its jar is registered as a class-path part, so that maddi can map javac's type onto it)
            TypeInfo x = javaInspector.parse("a.b.X", INPUT);
            assertNotNull(x);
            assertEquals("a.b.X", x.fullyQualifiedName());
        } finally {
            System.setProperty("java.class.path", original);
        }
    }
}
