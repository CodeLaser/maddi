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

package io.codelaser.maddi.cst.impl.element;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.element.Source;

/**
 * {@link CompilationUnit#excludedRegions()} and {@link CompilationUnit#generated()}: C#'s inactive {@code #if} text and
 * generated files, which a refactoring that rewrites names must not touch (maddi#239). Absent by default, kept by every
 * copy.
 */
public class TestCompilationUnitMarks {

    @Test
    public void absentByDefault() {
        CompilationUnit cu = new CompilationUnitImpl.Builder().setURIString("file:///p/A.java").setPackageName("p").build();
        assertEquals(List.of(), cu.excludedRegions());
        assertFalse(cu.generated());
        assertFalse(cu.isExcluded(1, 1));
    }

    @Test
    public void builtAndCopied() {
        Source region = new SourceImpl("-", 6, 1, 7, 12);
        CompilationUnit cu = new CompilationUnitImpl.Builder().setURIString("file:///p/A.cs").setPackageName("p")
                .setExcludedRegions(List.of(region)).setGenerated(true).build();
        for (CompilationUnit c : List.of(cu, cu.copy())) {
            assertEquals(List.of(region), c.excludedRegions());
            assertTrue(c.generated());
            assertTrue(c.isExcluded(6, 1));
            assertTrue(c.isExcluded(7, 12));
            assertFalse(c.isExcluded(7, 13));
            assertFalse(c.isExcluded(5, 40));
        }
    }
}
