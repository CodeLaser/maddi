package io.codelaser.maddi.project.config;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A build that compiled source sets and then failed: the configuration is made from what it compiled, and the
 * failure says which modules failed, each with its first error line.
 * <p>
 * Found on openmrs with {@code clean compile test-compile}: 11 of its 13 modules compiled, then a test module failed in
 * {@code maven-dependency-plugin:unpack-dependencies} ("Artifact has not been packaged yet", MDEP-98), a goal that
 * has nothing to do with compiling. The capture threw on the exit code, so the javac lines of every module were
 * thrown away and the whole configuration was refused, with only the tail of Maven's output.
 */
public class PartlyFailedCaptureTest {

    private static final String MAVEN_FAILURE =
            "[ERROR] Failed to execute goal org.apache.maven.plugins:maven-dependency-plugin:3.6.1:unpack-dependencies"
            + " (unpack) on project openmrs-test-omod: Artifact has not been packaged yet. When used on reactor"
            + " artifact, unpack should be executed after packaging: see MDEP-98. -> [Help 1]";

    /** a build that compiles x.A, then fails in another module the way openmrs did */
    private static CaptureSpec failingAfterCompiling(Path root) {
        return CaptureSpec.compileLog(root, CompileLogCaptureTest.printing(
                "echo '" + CompileLogCaptureTest.javacLine(root) + "'; "
                + "echo '[INFO] BUILD FAILURE'; "
                + "echo '" + MAVEN_FAILURE + "'; "
                + "echo '[ERROR] Failed to execute goal org.apache.maven.plugins:maven-surefire-plugin:3.2.5:test"
                + " (default-test) on project openmrs-test-omod: a second error of the same module'; "
                + "echo '[ERROR] Failed to execute goal org.apache.maven.plugins:maven-compiler-plugin:3.13.0:compile"
                + " (default-compile) on project openmrs-web: Compilation failure'; "
                + "echo '[ERROR] -> [Help 1]'; exit 1"), null, null, List.of("build.txt"));
    }

    @Test
    public void configurationFromWhatCompiled(@TempDir Path dir) throws Exception {
        Path root = CompileLogCaptureTest.project(dir);
        CaptureResult result = CompileLogCapture.capture(failingAfterCompiling(root), dir.resolve("work"), List.of(),
                CaptureListener.NONE);
        assertEquals(1, result.sourceSets(), "x.A compiled before the failure: its source set is configured");
        assertTrue(Files.isRegularFile(result.inputConfiguration()));

        BuildFailure failure = result.failure();
        assertNotNull(failure, "the build exited with 1: the result must say so");
        assertEquals(1, failure.exitCode());
        assertEquals(result.buildLog(), failure.buildLog());
        assertEquals(List.of(
                        "openmrs-test-omod: " + MAVEN_FAILURE.substring("[ERROR] ".length()),
                        "openmrs-web: Failed to execute goal org.apache.maven.plugins:maven-compiler-plugin:3.13.0:compile"
                        + " (default-compile) on project openmrs-web: Compilation failure"),
                failure.failedModules(),
                "per failed module, its first [ERROR] line: openmrs-test-omod's second error is not repeated");
    }

    /* Maven stops at the first failure: what comes after it in the reactor was not compiled either */
    @Test
    public void skippedModules(@TempDir Path dir) throws Exception {
        Path root = CompileLogCaptureTest.project(dir);
        CaptureSpec spec = CaptureSpec.compileLog(root, CompileLogCaptureTest.printing(
                "echo '" + CompileLogCaptureTest.javacLine(root) + "'; "
                + "echo '[INFO] Tests are SKIPPED'; "
                + "echo '[INFO] Reactor Summary for OpenMRS 3.0.0-SNAPSHOT:'; echo '[INFO] '; "
                + "echo '[INFO] openmrs-api ........................................ SUCCESS [  4.210 s]'; "
                + "echo '[INFO] openmrs-test-omod .................................. FAILURE [  0.012 s]'; "
                + "echo '[INFO] OpenMRS Performance Tests .......................... SKIPPED'; "
                + "echo '[INFO] a module whose name leaves no room for any dots  SKIPPED'; "
                + "echo '[INFO] BUILD FAILURE'; echo '" + MAVEN_FAILURE + "'; exit 1"), null, null, List.of());
        BuildFailure failure = CompileLogCapture.capture(spec, dir.resolve("work"), List.of(), CaptureListener.NONE)
                .failure();
        assertEquals(1, failure.failedModules().size(), failure::toString);
        assertEquals(List.of("OpenMRS Performance Tests", "a module whose name leaves no room for any dots"),
                failure.skippedModules());
    }

    @Test
    public void gradleTasks(@TempDir Path dir) throws Exception {
        Path root = CompileLogCaptureTest.project(dir);
        CaptureSpec spec = CaptureSpec.compileLog(root, CompileLogCaptureTest.printing(
                "echo '" + CompileLogCaptureTest.javacLine(root) + "'; "
                + "echo '> Task :app:compileTestJava FAILED'; echo 'FAILURE: Build failed with an exception.'; exit 1"),
                null, null, List.of());
        CaptureResult result = CompileLogCapture.capture(spec, dir.resolve("work"), List.of(), CaptureListener.NONE);
        assertEquals(List.of(":app: > Task :app:compileTestJava FAILED"), result.failure().failedModules());
    }

    /* the lines of Gradle 9.8 with --debug, as the Gradle capture runs it */
    @Test
    public void gradleTasksInADebugLog(@TempDir Path dir) throws Exception {
        String at = "2026-12-27T08:23:29.488+0100 [LIFECYCLE] [class org.gradle.internal.buildevents.TaskExecutionLogger] ";
        Path log = Files.write(dir.resolve("build.log"), List.of(at + "> Task :app:compileJava FAILED",
                at + "> Task :lib:core:processResources NO-SOURCE", at + "> Task :lib:core:compileTestJava FAILED",
                at + "> Task :app:compileTestJava FAILED", at + "> Task :compileJava FAILED"));
        assertEquals(List.of(":app: > Task :app:compileJava FAILED",
                ":lib:core: > Task :lib:core:compileTestJava FAILED", ":: > Task :compileJava FAILED"),
                BuildFailure.of(1, log).failedModules());
    }

    @Test
    public void aBuildThatPassedHasNoFailure(@TempDir Path dir) throws Exception {
        Path root = CompileLogCaptureTest.project(dir);
        CaptureSpec spec = CaptureSpec.compileLog(root,
                CompileLogCaptureTest.printing("echo '" + CompileLogCaptureTest.javacLine(root) + "'"), null, null,
                List.of());
        assertNull(CompileLogCapture.capture(spec, dir.resolve("work"), List.of(), CaptureListener.NONE).failure());
    }

    @Test
    public void configureSaysWhatFailed(@TempDir Path dir) throws Exception {
        Path root = CompileLogCaptureTest.project(dir);
        ProjectConfiguratorTest.MemoryRecords store = new ProjectConfiguratorTest.MemoryRecords(dir.resolve("work"));
        ProjectConfigurator configurator = new ProjectConfigurator(store);
        ProjectConfigurator.Configured configured = configurator.configured("p",
                new ProjectConfigurator.FromCapture(failingAfterCompiling(root)), CaptureListener.NONE);
        assertEquals(ConfiguredBy.COMPILE_LOG, configured.record().configuredBy());
        assertEquals(1, configured.failure().exitCode());
        assertEquals(2, configured.failure().failedModules().size(), configured.failure()::toString);

        // making it again after a change to the build: a failed build is refused, as before, rather than silently
        // narrowing a configuration that was complete
        Path stored = configured.record().inputConfiguration();
        String before = Files.readString(stored);
        Files.writeString(root.resolve("build.txt"), "version 2\n");
        CaptureException e = assertThrows(CaptureException.class,
                () -> configurator.open("p", false, CaptureListener.NONE));
        assertEquals(1, e.exitCode());
        assertTrue(e.getMessage().contains("exit 1"), e.getMessage());

        // and the refusal leaves the stored configuration as it was: written over, it would hash today's build files,
        // and the next open would take the narrowed one as up to date
        assertEquals(before, Files.readString(stored), "a refused regeneration must not write the configuration");
        assertThrows(CaptureException.class, () -> configurator.open("p", false, CaptureListener.NONE),
                "still stale, so made again, and refused again");
    }
}
