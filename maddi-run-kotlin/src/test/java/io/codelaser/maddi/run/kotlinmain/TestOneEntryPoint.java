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

package io.codelaser.maddi.run.kotlinmain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.apache.commons.cli.Option;
import org.apache.commons.cli.Options;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.inspection.api.resource.BuildFiles;
import io.codelaser.maddi.inspection.api.resource.InputConfiguration;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;
import io.codelaser.maddi.run.config.report.ExitCode;
import io.codelaser.maddi.run.config.util.JavaModules;
import io.codelaser.maddi.run.config.util.JsonStreaming;

/**
 * <b>"One entry point" as a test.</b> {@code bin/maddi-kotlin} must be a strict SUPERSET of {@code bin/maddi}:
 * the same command line, the same behaviour on a project with no Kotlin in it, plus Kotlin. Until that held,
 * the Kotlin claim was a claim about a second tool with a different (much smaller) flag surface.
 */
public class TestOneEntryPoint {

    private static Set<String> longOptions(Options options) {
        return options.getOptions().stream().map(Option::getLongOpt).collect(Collectors.toUnmodifiableSet());
    }

    /**
     * The mixed CLI builds its command line from the Java CLI's own {@code Options} object, so today this
     * cannot fail. It is here for the day someone gives the mixed CLI a list of its own: that is exactly how
     * the two drifted apart the first time, and a divergence is invisible until a user types a flag that one
     * of them silently does not know.
     */
    @Test
    public void bothCliTakeTheSameOptions() {
        assertEquals(longOptions(io.codelaser.maddi.run.openjdkmain.Main.createOptions()),
                longOptions(Main.cliOptions()));
        // the flags the old Kotlin-only CLI did NOT have, which is what made it a second tool
        for (String longOption : List.of("source", "test-source", "classpath", "jmod", "source-packages",
                "analysis-results-dir", "incremental-analysis", "warn-near-misses", "parallel", "quiet",
                "jre", "help", "compile-log", "input-configuration", "analysis-steps")) {
            assertTrue(Main.cliOptions().hasLongOption(longOption), "the mixed CLI must accept --" + longOption);
        }
    }

    /** ⭐ The same, for a FAILING run: agreeing only on success would be agreeing about very little. */
    @Test
    public void aJavaParseErrorGivesTheSameCodeInBoth(@TempDir Path tmp) throws Exception {
        String[] args = javaOnlyProject(tmp, "Broken",
                "package x;\npublic class Broken {\n    @@@ this is not valid java @@@\n}\n");
        int javaCli = io.codelaser.maddi.run.openjdkmain.Main.execute(args);
        assertEquals(ExitCode.PARSER_ERROR, javaCli, "a parse error must not report success");
        assertEquals(javaCli, Main.execute(args));
    }

    /**
     * ⛔ An option the mixed pipeline cannot honour is refused BY NAME and writes nothing. The alternative —
     * accepting {@code --analysis-results-dir} and producing an empty directory — is indistinguishable from a
     * run that worked, which is the failure mode this whole campaign is about.
     */
    @Test
    public void anUnsupportedOptionIsRefusedByNameOnAKotlinProject(@TempDir Path tmp) throws Exception {
        // ⚠ This used to use --analysis-results-dir, which the mixed CLI refused. It is HONOURED since
        // 2026-09-22 (the runner writes through LinkCodec; see TestKotlinAnalysisRoundTrip), so the refusal
        // is now demonstrated with one that genuinely remains unsupported: consuming results to SKIP work
        // needs the rewire/fingerprint machinery, which writing and reading them does not give you.
        String[] args = concat(kotlinProject(tmp), "--analysis-steps", "modification", "--incremental-analysis");
        assertEquals(ExitCode.UNSUPPORTED_OPTION, Main.execute(args));
        assertTrue(ExitCode.message(ExitCode.UNSUPPORTED_OPTION).contains("not supported"));
    }

    /** The translators print Java: on a project with Kotlin sources, --translate is refused by name too. */
    @Test
    public void translateIsRefusedOnAKotlinProject(@TempDir Path tmp) throws Exception {
        String[] args = concat(kotlinProject(tmp), "--translate", "kotlin", "--translate-output",
                tmp.resolve("out").toString());
        assertEquals(ExitCode.UNSUPPORTED_OPTION, Main.execute(args));
        assertFalse(Files.exists(tmp.resolve("out")));
    }

    /**
     * The same log level as {@code bin/maddi}: INFO. The Java route lowers logback's root level in RunAnalyzer, but
     * the mixed route parses before any RunAnalyzer runs, so a mixed run logged at logback's default, DEBUG: every
     * scanned call of the whole project, gigabytes on a large one (2026-12-06, maddi's own tree).
     */
    @Test
    public void theMixedRouteLogsAtInfo(@TempDir Path tmp) throws Exception {
        org.slf4j.Logger root = org.slf4j.LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        setRootLevel(root, "DEBUG"); // another test in this JVM may already have lowered it through the Java CLI
        assertTrue(root.isDebugEnabled());
        Main.execute(concat(kotlinProject(tmp), "--analysis-steps", "prep"));
        assertFalse(root.isDebugEnabled(), "the mixed route must log at INFO, as bin/maddi does");
    }

    private static void setRootLevel(org.slf4j.Logger root, String levelName) throws ReflectiveOperationException {
        Class<?> level = Class.forName("ch.qos.logback.classic.Level");
        root.getClass().getMethod("setLevel", level).invoke(root, level.getField(levelName).get(null));
    }

    /**
     * A configuration written from a compile log declares its build files on this CLI too: the globs of
     * {@code --build-files}, hashed, else "none". This driver once wrote {@code inputConfiguration()} directly,
     * so it parsed {@code --build-files} and wrote no {@code buildFiles} key at all.
     */
    @Test
    public void aCompileLogConfigurationDeclaresItsBuildFiles(@TempDir Path tmp) throws Exception {
        Path bar = tmp.resolve("proj/src/main/java/x/Bar.java");
        Files.createDirectories(bar.getParent());
        Files.writeString(bar, "package x;\npublic class Bar {}\n");
        Files.writeString(tmp.resolve("proj/build.gradle.kts"), "plugins { java }\n");
        Path log = tmp.resolve("compile.txt");
        Files.writeString(log, "10:01 [DEBUG] :proj:compileJava Compiler arguments: -d "
                               + tmp.resolve("proj/build/classes/java/main") + " -source 17 -target 17 " + bar + "\n");

        File none = tmp.resolve("none.json").toFile();
        assertEquals(ExitCode.OK, Main.execute(new String[]{"--compile-log", log.toString(),
                "--write-input-configuration", none.getAbsolutePath()}));
        BuildFiles nothing = read(none).buildFiles();
        assertNotNull(nothing, "a compile-log configuration must declare its build files, if only as none");
        assertEquals(BuildFiles.NONE, nothing.declaredBy());

        // relative to the build root the log implies, which holds proj/
        File declared = tmp.resolve("declared.json").toFile();
        assertEquals(ExitCode.OK, Main.execute(new String[]{"--compile-log", log.toString(),
                "--build-files", "**/build.gradle.kts", "--build-files", "settings.gradle.kts",
                "--write-input-configuration", declared.getAbsolutePath()}));
        BuildFiles buildFiles = read(declared).buildFiles();
        assertNotNull(buildFiles, "--build-files must not be dropped");
        assertEquals(BuildFiles.COMPILE_LOG, buildFiles.declaredBy());
        assertEquals(List.of("**/build.gradle.kts", "settings.gradle.kts"), buildFiles.globs().subList(0, 2));
        assertTrue(buildFiles.sha256().keySet().stream().anyMatch(k -> k.endsWith("build.gradle.kts")),
                buildFiles.root() + ": " + buildFiles.sha256().keySet());
    }

    private static InputConfiguration read(File file) throws Exception {
        return JsonStreaming.objectMapper().readerFor(InputConfigurationImpl.class).readValue(file);
    }

    /** The explicit {@code --source}/{@code --jmod} route, which the Kotlin CLI did not have at all. */
    private static String[] javaOnlyProject(Path tmp, String name, String source) throws Exception {
        Path src = tmp.resolve("src");
        Files.createDirectories(src.resolve("x"));
        Files.writeString(src.resolve("x/" + name + ".java"), source);
        return new String[]{"--source", src.toString(), "--jmod", "java.base",
                "--analysis-steps", "prep"};
    }

    private static String[] kotlinProject(Path tmp) throws Exception {
        Path kDir = tmp.resolve("src/main/kotlin");
        Files.createDirectories(kDir.resolve("a"));
        Files.writeString(kDir.resolve("a/Foo.kt"), "package a\nclass Foo(val id: Int)\n");
        SourceSet kotlinSet = new SourceSetImpl.Builder().setName("kotlin/main")
                .setSourceDirectories(List.of(kDir)).setUri(kDir.toUri()).build();
        File configFile = tmp.resolve("input-configuration.json").toFile();
        // the JDK modules go IN the configuration: the mixed pipeline supplies them itself, the Java pipeline
        // (which --skip-kotlin-sources routes to) reads them from here, and one command line drives both.
        // ⚠ --jmod cannot do this: only the explicit --source route reads it (warned about, since today).
        JsonStreaming.objectMapper().writerFor(InputConfigurationImpl.class).writeValue(configFile,
                new InputConfigurationImpl.Builder().addSourceSets(kotlinSet)
                        .addClassPathParts(JavaModules.javaModuleSourceSets("java.base")).build());
        return new String[]{"--input-configuration", configFile.getAbsolutePath()};
    }

    private static String[] concat(String[] first, String... rest) {
        String[] all = Arrays.copyOf(first, first.length + rest.length);
        System.arraycopy(rest, 0, all, first.length, rest.length);
        return all;
    }
}
