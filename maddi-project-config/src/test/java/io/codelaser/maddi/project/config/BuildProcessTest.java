package io.codelaser.maddi.project.config;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

public class BuildProcessTest {

    @Test
    public void javaHomeGoesIntoTheEnvironment(@TempDir Path dir) {
        ProcessBuilder maven = BuildProcess.builder(CaptureSpec.maven(dir, Path.of("/jdk/21")).command(), dir);
        assertEquals(CaptureSpec.maven(dir).command(), maven.command(), "without 'env', which Windows does not have");
        assertEquals(Path.of("/jdk/21").toString(), maven.environment().get("JAVA_HOME"));
        assertEquals(dir.toFile(), maven.directory());
    }

    @Test
    public void anyOtherCommandIsLeftAlone() {
        for (List<String> command : List.of(List.of("mvn", "compile"), List.of("env", "A=b", "make"),
                List.of("env", "JAVA_HOME=/jdk", "A=b", "make"), List.of("env", "JAVA_HOME=/jdk"))) {
            ProcessBuilder builder = BuildProcess.builder(command, null);
            assertEquals(command, builder.command());
            assertEquals(System.getenv("JAVA_HOME"), builder.environment().get("JAVA_HOME"));
        }
    }

    @Test
    @Timeout(20)
    public void killEndsWhatTheProcessStarted() throws Exception {
        Process shell = BuildProcess.builder(CompileLogCaptureTest.printing("sleep 60 & echo started; wait"), null).start();
        assertEquals("started", shell.inputReader().readLine());
        ProcessHandle child = shell.descendants().findFirst().orElseThrow();
        BuildProcess.kill(shell);
        shell.waitFor();
        child.onExit().get(10, TimeUnit.SECONDS);
        assertFalse(child.isAlive());
    }
}
