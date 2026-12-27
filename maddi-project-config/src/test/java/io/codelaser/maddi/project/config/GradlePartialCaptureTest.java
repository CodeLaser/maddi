package io.codelaser.maddi.project.config;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/*
 A real Gradle build, through this repository's wrapper, in which one project does not compile: those that do not
 depend on it compile all the same. Slow; it needs the wrapper's Gradle distribution or the network.
 */
@Tag("slow")
public class GradlePartialCaptureTest {

    private static void project(Path root, String name, String dependency, String source) throws Exception {
        Path project = Files.createDirectories(root.resolve(name));
        Files.writeString(project.resolve("build.gradle.kts"), "plugins { java }\n" + (dependency == null ? ""
                : "dependencies { implementation(project(\":" + dependency + "\")) }\n"));
        Files.writeString(Files.createDirectories(project.resolve("src/main/java/x")).resolve("X.java"), source);
    }

    @Test
    public void goesOnAfterAFailedProject(@TempDir Path dir) throws Exception {
        Path root = Files.createDirectories(dir.resolve("demo")).toRealPath();
        Path repository = Path.of("..").toAbsolutePath().normalize(); // maddi: the test's working directory's parent
        Files.copy(repository.resolve("gradlew"), root.resolve("gradlew"), StandardCopyOption.COPY_ATTRIBUTES);
        Path wrapper = Files.createDirectories(root.resolve("gradle/wrapper"));
        for (String f : List.of("gradle-wrapper.jar", "gradle-wrapper.properties")) {
            Files.copy(repository.resolve("gradle/wrapper").resolve(f), wrapper.resolve(f));
        }
        Files.writeString(root.resolve("settings.gradle.kts"),
                "rootProject.name = \"demo\"\ninclude(\"broken\", \"dependent\", \"last\")\n");
        // one task at a time, so that without --continue nothing after the failure has started yet
        Files.writeString(root.resolve("gradle.properties"), "org.gradle.workers.max=1\norg.gradle.parallel=false\n");
        project(root, "broken", null, "package x;\nclass X { Missing missing; }\n");
        project(root, "dependent", "broken", "package x;\nclass X { }\n");
        project(root, "last", null, "package x;\nclass X { }\n");

        CaptureSpec spec = CaptureSpec.gradle(root, Path.of(System.getProperty("java.home")));
        CaptureResult result = CompileLogCapture.capture(spec, dir.resolve("work"), List.of(), CaptureListener.NONE);
        List<Path> dirs = BuildFileCheck.sourceDirectoriesOf(result.inputConfiguration());
        assertTrue(dirs.contains(root.resolve("last/src/main/java")), dirs::toString);
        assertFalse(dirs.contains(root.resolve("dependent/src/main/java")), dirs::toString);
        assertEquals(List.of(":broken: > Task :broken:compileJava FAILED"), result.failure().failedModules());

        // a capture that refuses a failed build stops at the failure
        assertThrows(CaptureException.class, () -> CompileLogCapture.capture(spec, dir.resolve("refused"), List.of(),
                CaptureListener.NONE, false));
        String compiled = Files.readString(dir.resolve("refused").resolve(CompileLogCapture.COMPILE_LOG));
        assertFalse(compiled.contains(root.resolve("last").toString()), compiled);
    }
}
