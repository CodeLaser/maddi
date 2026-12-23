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

import java.nio.file.Path;
import java.util.List;

/** Starts and stops a build: Maven or Gradle, on every system. */
final class BuildProcess {
    private static final String JAVA_HOME = "JAVA_HOME=";

    private BuildProcess() {
    }

    /**
     * A command that starts with {@code env JAVA_HOME=...} ({@link CaptureSpec#maven(Path, Path)}, and what a store
     * wrote down) sets the variable in the new process's environment: Windows has no {@code env}.
     *
     * @param directory null: the current one
     */
    static ProcessBuilder builder(List<String> command, Path directory) {
        boolean javaHome = command.size() > 2 && "env".equals(command.get(0)) && command.get(1).startsWith(JAVA_HOME)
                           // more for 'env' to do: leave it to the program
                           && !command.get(2).contains("=") && !command.get(2).startsWith("-");
        ProcessBuilder builder = new ProcessBuilder(javaHome ? command.subList(2, command.size()) : command)
                .directory(directory == null ? null : directory.toFile())
                .redirectErrorStream(true);
        if (javaHome) builder.environment().put("JAVA_HOME", command.get(1).substring(JAVA_HOME.length()));
        return builder;
    }

    /**
     * With what it started: on Windows a {@code .cmd} or {@code .bat} runs in a shell, whose child is the build, and
     * a wrapper script need not {@code exec} its Java either.
     */
    static void kill(Process process) {
        List<ProcessHandle> descendants = process.descendants().toList();
        process.destroyForcibly();
        descendants.forEach(ProcessHandle::destroyForcibly);
    }
}
