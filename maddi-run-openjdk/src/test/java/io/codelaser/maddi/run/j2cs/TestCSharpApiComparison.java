/*
 * Copyright 2020-2026, CodeLaser BV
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

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class TestCSharpApiComparison {

    @Test
    public void categories(@TempDir Path dir) throws Exception {
        Path reference = dir.resolve("reference.out");
        Files.write(reference, List.of(
                "A\tr.cs\tN.A\t.\tpublic class",
                "A\tr.cs\tN.A\t.ctor()\tpublic constructor",
                "A\tr.cs\tN.A\tGetName()\tpublic virtual method string",
                "A\tr.cs\tN.A\tSetName(string)\tpublic virtual method N.A",
                "A\tr.cs\tN.A\tSize()\tpublic virtual method int",
                "A\tr.cs\tN.A\tRun()\tprotected virtual method void",
                "A\tr.cs\tN.A\tCount\tpublic const int",
                "A\tr.cs\tN.A\tGone()\tpublic virtual method void",
                "A\tr.cs\tN.B\t.\tpublic interface",
                "A\tr.cs\tN.B\tF()\tpublic method void",
                "F\t1\t1"));
        Path translation = dir.resolve("translation.out");
        Files.write(translation, List.of(
                "A\tt.cs\tN.A\t.\tpublic sealed class",
                "A\tt.cs\tN.A\t.ctor()\tpublic constructor",
                "A\tt.cs\tN.A\tName\tpublic property { get; set; } string",
                "A\tt.cs\tN.A\tSize()\tpublic method int",
                "A\tt.cs\tN.A\tRun()\tpublic method void",
                "A\tt.cs\tN.A\tCount\tpublic static readonly field int",
                "A\tt.cs\tN.A\tAdded()\tpublic method void",
                "A\tt.cs\tN.C\t.\tpublic class",
                "F\t1\t1"));
        CSharpApiComparison.Result result = CSharpApiComparison.of(translation, reference).compare();
        var c = result.counts();
        assertEquals(1, c.get("types matched"));
        assertEquals(1, c.get("types missing"));
        assertEquals(1, c.get("members of missing types"));
        assertEquals(1, c.get("types extra"));
        assertEquals(1, c.get("members same"));
        // GetName() and SetName(string) are the property Name: one accessor difference, neither missing nor extra
        assertEquals(1, c.get("different: accessor"));
        assertEquals(2, c.get("different: modifiers"), "the type's sealed, Size's virtual");
        assertEquals(1, c.get("different: accessibility"));
        assertEquals(1, c.get("different: type"));
        assertEquals(1, c.get("members missing"));
        assertEquals(1, c.get("members extra"));
        assertTrue(result.details().contains("  ~ accessor GetName() / Name"), result.details());
        assertTrue(result.details().contains("  - Gone(): public virtual method void"), result.details());
        assertTrue(result.report().contains("different: accessor"), result.report());
    }
}
