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

package io.codelaser.maddi.inspection.resource;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;

public class TestPathUri {

    @Test
    public void unix() {
        assertEquals("file:/x/classes", PathUri.ofPath("/x/classes").toString());
        assertEquals("file:/x/with%20space", PathUri.ofPath("/x/with space").toString());
        assertEquals("file:/x/C%23/classes", PathUri.ofPath("/x/C#/classes").toString());
    }

    /** The first aborted the derivation: "Relative path in absolute URI". */
    @Test
    public void windows() {
        assertEquals("file:/C:/x/classes", PathUri.ofPath("C:\\x\\classes").toString());
        assertEquals("file:/C:/x/classes", PathUri.ofPath("C:/x/classes").toString());
        assertEquals("file:/C:/First%20Last/a.jar", PathUri.ofPath("C:\\First Last\\a.jar").toString());
        assertEquals("/C:/First Last/a.jar", PathUri.ofPath("C:\\First Last\\a.jar").getPath());
    }

    @Test
    @DisabledOnOs(OS.WINDOWS) // where ? is not allowed in a name
    public void thePathComesBack() {
        for (String path : new String[]{"/x/C#/a", "/x/what?/a", "/x/100%25/a", "/x/a b/\u00e9t\u00e9", "/x/a:b", "/x/a\\b"}) {
            assertEquals(path, PathUri.ofPath(path).getPath());
            assertEquals(Path.of(path), Path.of(PathUri.ofPath(path)));
        }
    }

    @Test
    public void relative() {
        assertEquals("file:src/main/java", PathUri.ofPath("src/main/java").toString());
        assertEquals("file:.", PathUri.ofPath(".").toString());
        assertEquals("file:my%20src", PathUri.ofPath("my src").toString());
    }

    @Test
    public void aDriveIsNotAScheme() {
        assertEquals("jmod:java.base", PathUri.ofPathOrUri("jmod:java.base").toString());
        assertEquals("file:/x/a%20b", PathUri.ofPathOrUri("file:/x/a%20b").toString());
        assertEquals("file:/x/a", PathUri.ofPathOrUri("/x/a").toString());
        assertEquals("file:/C:/x/a", PathUri.ofPathOrUri("C:/x/a").toString());
        assertEquals("file:/C:/x/a", PathUri.ofPathOrUri("C:\\x\\a").toString());
    }

    @Test
    public void fileName() {
        assertEquals("a.jar", PathUri.fileName("/x/a.jar"));
        assertEquals("a.jar", PathUri.fileName("a.jar"));
        assertEquals("a.jar", PathUri.fileName("C:\\First Last\\a.jar"));
        assertEquals("a.jar", PathUri.fileName("C:/x/a.jar"));
        assertEquals("a\\b.jar", PathUri.fileName("/x/a\\b.jar"));
    }
}
