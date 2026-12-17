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

package io.codelaser.maddi.run.j2cs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Runs a translated test project, which {@link JavaToCSharpRatchet} left in {@code build/j2cs/<name>/src}, with
 * {@code dotnet test}, and compares the outcome with a file: {@code passed<TAB>n}, and a line
 * {@code failed<TAB>Class.Method} for each test that is known to fail. A test that fails and is not in the file is a
 * regression; one that is in it and passes has to be taken out, as a ratchet's better number has to be written.
 */
public final class DotnetTests {

    private static final String CONFIGURATION = "Debug";

    private DotnetTests() {
    }

    /** {@code data}, when not null, is copied beside the test assembly, where the tests run. */
    public static void run(String name, Path data, Path expectedFile) throws Exception {
        Path out = Path.of("build/j2cs", name).toAbsolutePath();
        Path project = out.resolve("src");
        dotnet(project, out.resolve("dotnet-build.log"), 10, "build", "-c", CONFIGURATION, "-nologo", "-v", "q");
        if (data != null) {
            copy(data, project.resolve("bin/" + CONFIGURATION + "/net10.0").resolve(data.getFileName().toString()));
        }
        Path trx = out.resolve("dotnet-test.trx");
        Files.deleteIfExists(trx);
        // its exit code says that a test failed, which the results say by name; a test that hangs ends the run
        dotnet(project, out.resolve("dotnet-test.log"), 15, "test", "-c", CONFIGURATION, "--no-build", "--nologo",
                "--blame-hang", "--blame-hang-timeout", "2m", "--blame-hang-dump-type", "none",
                "--logger", "trx;LogFileName=" + trx);

        Set<String> failed = new TreeSet<>();
        int passed = 0;
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        NodeList results = factory.newDocumentBuilder().parse(trx.toFile()).getElementsByTagNameNS("*", "UnitTestResult");
        for (int i = 0; i < results.getLength(); i++) {
            Element result = (Element) results.item(i);
            if ("Passed".equals(result.getAttribute("outcome"))) passed++;
            else failed.add(classAndMethod(result.getAttribute("testName")));
        }
        List<String[]> lines = Files.readAllLines(expectedFile).stream()
                .filter(l -> !l.isBlank() && !l.startsWith("#")).map(l -> l.split("\t")).toList();
        String expected = describe(lines.stream().filter(l -> "passed".equals(l[0])).mapToInt(l -> Integer.parseInt(l[1])).sum(),
                new TreeSet<>(lines.stream().filter(l -> "failed".equals(l[0])).map(l -> l[1]).toList()));
        assertEquals(expected, describe(passed, failed), "dotnet test of " + name + " against " + expectedFile
                + "; see " + out.resolve("dotnet-test.log"));
    }

    private static String describe(int passed, Set<String> failed) {
        return "passed\t" + passed + "\n" + String.join("", failed.stream().map(f -> "failed\t" + f + "\n").toList());
    }

    private static String classAndMethod(String testName) {
        int arguments = testName.indexOf('(');
        String[] parts = (arguments < 0 ? testName : testName.substring(0, arguments)).split("\\.");
        return parts.length < 2 ? testName : parts[parts.length - 2] + "." + parts[parts.length - 1];
    }

    private static void dotnet(Path directory, Path log, int minutes, String... arguments) throws Exception {
        List<String> command = Stream.concat(Stream.of("dotnet"), Stream.of(arguments)).toList();
        ProcessBuilder builder = new ProcessBuilder(command).directory(directory.toFile()).redirectErrorStream(true)
                .redirectOutput(log.toFile());
        // the project's net10.0 on a machine that has a later runtime only
        builder.environment().put("DOTNET_ROLL_FORWARD", "Major");
        builder.environment().put("DOTNET_CLI_TELEMETRY_OPTOUT", "1");
        Process process = builder.start();
        if (!process.waitFor(minutes, TimeUnit.MINUTES)) {
            process.descendants().forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly();
            fail("dotnet " + arguments[0] + " took more than " + minutes + " minutes; see " + log);
        }
        if ("build".equals(arguments[0]) && process.exitValue() != 0) fail("dotnet build failed; see " + log);
    }

    private static void copy(Path from, Path to) throws IOException {
        try (Stream<Path> walk = Files.walk(from)) {
            for (Path p : walk.toList()) {
                Path target = to.resolve(from.relativize(p).toString());
                if (Files.isDirectory(p)) Files.createDirectories(target);
                else Files.copy(p, target);
            }
        }
    }
}
