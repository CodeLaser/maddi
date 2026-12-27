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

package io.codelaser.maddi.project.config;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * A build that exited with an error after it compiled at least one source set: the configuration is made from what
 * it compiled, and this says what it may miss.
 *
 * @param exitCode      the build's exit code, not 0
 * @param buildLog      the build's output, javac lines and debug noise left out
 * @param failedModules per failed module, in the order of the log, {@code <module>: <its first error line>}: Maven's
 *                      {@code [ERROR] Failed to execute goal ... on project <module>: ...}, Gradle's
 *                      {@code > Task :<project>:<task> FAILED}. Empty when the log names no module: then the tail of
 *                      {@code buildLog} is all there is
 * @param skippedModules the modules Maven did not come to after the failure, by the display name its reactor summary
 *                      prints ({@code <name>}, not the artifact id). Gradle names none
 */
public record BuildFailure(int exitCode, Path buildLog, List<String> failedModules, List<String> skippedModules) {

    public BuildFailure {
        failedModules = failedModules == null ? List.of() : List.copyOf(failedModules);
        skippedModules = skippedModules == null ? List.of() : List.copyOf(skippedModules);
    }

    private static final Pattern MAVEN = Pattern.compile("^\\[ERROR] (Failed to execute goal .*? on project ([^\\s:]+):.*)$");
    // with --debug, as the capture runs it: "<timestamp> [LIFECYCLE] [<logger>] > Task ..."
    private static final Pattern GRADLE = Pattern.compile(
            "^(?:\\S+ \\[LIFECYCLE] \\[[^]]+] )?(> Task (:(?:[^:\\s]+:)*)[^:\\s]+ FAILED)$");
    // the reactor summary: a header, then a line per module, its name padded with dots
    private static final Pattern MAVEN_SUMMARY = Pattern.compile("^\\[INFO] Reactor Summary\\b.*$");
    private static final Pattern MAVEN_SKIPPED = Pattern.compile("^\\[INFO] (\\S.*?)(?: \\.+)? +SKIPPED$");

    /** the failure of a build that exited with {@code exitCode}, its modules read from {@code buildLog} */
    static BuildFailure of(int exitCode, Path buildLog) {
        Map<String, String> first = new LinkedHashMap<>();
        List<String> skipped = new ArrayList<>();
        boolean[] summary = new boolean[1];
        if (buildLog != null && Files.isRegularFile(buildLog)) {
            try (Stream<String> lines = Files.lines(buildLog)) {
                lines.forEach(line -> {
                    if (MAVEN_SUMMARY.matcher(line).matches()) {
                        summary[0] = true;
                        return;
                    }
                    if (summary[0]) {
                        Matcher skip = MAVEN_SKIPPED.matcher(line);
                        if (skip.matches()) {
                            skipped.add(skip.group(1));
                            return;
                        }
                    }
                    Matcher maven = MAVEN.matcher(line);
                    if (maven.matches()) {
                        first.putIfAbsent(maven.group(2), maven.group(1));
                        return;
                    }
                    Matcher gradle = GRADLE.matcher(line);
                    if (gradle.matches()) {
                        String path = gradle.group(2);
                        first.putIfAbsent(path.length() > 1 ? path.substring(0, path.length() - 1) : ":",
                                gradle.group(1));
                    }
                });
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        List<String> modules = new ArrayList<>();
        first.forEach((module, line) -> modules.add(module + ": " + line));
        return new BuildFailure(exitCode, buildLog, modules, skipped);
    }
}
