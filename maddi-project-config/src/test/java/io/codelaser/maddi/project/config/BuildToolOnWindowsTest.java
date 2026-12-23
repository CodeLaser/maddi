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

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/*
 Which file starts the build, on Windows and elsewhere. The choice only, so that it is tested on every system; that
 Windows starts the file takes a Windows machine.
 */
public class BuildToolOnWindowsTest {

    @Test
    public void withoutAWrapperTheToolOnThePath(@TempDir Path root) {
        assertEquals("mvn.cmd", CaptureSpec.tool(root, "mvnw", "mvn", true));
        assertEquals("gradle.bat", CaptureSpec.tool(root, "gradlew", "gradle", true));
        assertEquals("mvn", CaptureSpec.tool(root, "mvnw", "mvn", false));
        assertEquals("gradle", CaptureSpec.tool(root, "gradlew", "gradle", false));
    }

    @Test
    public void theWrapperOfTheSystem(@TempDir Path root) throws Exception {
        for (String script : new String[]{"mvnw", "mvnw.cmd", "gradlew", "gradlew.bat"}) executable(root, script);
        assertEquals(root.resolve("mvnw.cmd").toString(), CaptureSpec.tool(root, "mvnw", "mvn", true));
        assertEquals(root.resolve("gradlew.bat").toString(), CaptureSpec.tool(root, "gradlew", "gradle", true));
        assertEquals(root.resolve("mvnw").toString(), CaptureSpec.tool(root, "mvnw", "mvn", false));
        assertEquals(root.resolve("gradlew").toString(), CaptureSpec.tool(root, "gradlew", "gradle", false));
    }

    @Test
    public void aShellScriptAloneIsNotAWrapperOnWindows(@TempDir Path root) throws Exception {
        executable(root, "mvnw");
        assertEquals("mvn.cmd", CaptureSpec.tool(root, "mvnw", "mvn", true));
    }

    @Test
    public void regenerationLooksForTheWrapperAboveTheProject(@TempDir Path root) throws Exception {
        Path project = Files.createDirectories(root.resolve("a/b"));
        executable(root, "gradlew");
        executable(root, "gradlew.bat");
        assertEquals(root.resolve("gradlew.bat").toString(), Regenerate.wrapper(project, root, "gradlew", "gradle", true));
        assertEquals(root.resolve("gradlew").toString(), Regenerate.wrapper(project, root, "gradlew", "gradle", false));
        assertEquals("mvn.cmd", Regenerate.wrapper(project, root, "mvnw", "mvn", true));
        assertEquals("mvn", Regenerate.wrapper(project, root, "mvnw", "mvn", false));
    }

    private static void executable(Path root, String name) throws Exception {
        assertTrue(Files.createFile(root.resolve(name)).toFile().setExecutable(true));
    }
}
