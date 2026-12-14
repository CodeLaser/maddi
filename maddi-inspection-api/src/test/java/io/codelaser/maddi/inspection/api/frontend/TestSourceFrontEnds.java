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
package io.codelaser.maddi.inspection.api.frontend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.runtime.Runtime;

/**
 * A directory of front ends: one per subdirectory, found by ServiceLoader in its jars, the host's classes shared (the
 * front end here is on the test class path, reached through the parent loader); a subdirectory without one reported.
 */
public class TestSourceFrontEnds {

    /** Claims nothing, builds nothing: only found. */
    public static class Nothing implements SourceFrontEnd {
        @Override
        public String name() {
            return "nothing";
        }

        @Override
        public boolean claims(SourceSet sourceSet, Path workingDirectory) {
            return false;
        }

        @Override
        public Result build(Runtime runtime, SourceSet sourceSet, Context context) {
            return new Result(List.of(), List.of(), false);
        }
    }

    @Test
    public void load(@TempDir Path dir) throws IOException {
        Path nothing = Files.createDirectories(dir.resolve("nothing"));
        try (OutputStream os = Files.newOutputStream(nothing.resolve("nothing.jar"));
             JarOutputStream jar = new JarOutputStream(os)) {
            jar.putNextEntry(new JarEntry("META-INF/services/" + SourceFrontEnd.class.getName()));
            jar.write((Nothing.class.getName() + "\n").getBytes(StandardCharsets.UTF_8));
            jar.closeEntry();
        }
        Files.createDirectories(dir.resolve("empty"));

        SourceFrontEnds frontEnds = SourceFrontEnds.load(dir);
        assertEquals(1, frontEnds.loaded().size());
        SourceFrontEnds.Loaded loaded = frontEnds.loaded().getFirst();
        assertEquals("nothing", loaded.frontEnd().name());
        assertEquals(nothing, loaded.home());
        // the host's class, not a copy: what it builds is the host's CST
        assertSame(SourceFrontEnd.class, loaded.frontEnd().getClass().getInterfaces()[0]);
        assertEquals(List.of("front-end directory " + dir.resolve("empty") + " holds no jar"), frontEnds.problems());
        assertNull(frontEnds.claiming(null, dir));
    }

    @Test
    public void printMapping() {
        assertEquals("", new SourceFrontEnd.Result(List.of(), List.of(), false).printMapping());
        String csmap = "rename Coverage.Box_1 -> Box\n";
        assertEquals(csmap, new SourceFrontEnd.Result(List.of(), List.of(), false, csmap).printMapping());
    }

    @Test
    public void missingDirectory(@TempDir Path dir) {
        SourceFrontEnds frontEnds = SourceFrontEnds.load(dir.resolve("absent"));
        assertTrue(frontEnds.loaded().isEmpty());
        assertEquals(1, frontEnds.problems().size());
    }
}
