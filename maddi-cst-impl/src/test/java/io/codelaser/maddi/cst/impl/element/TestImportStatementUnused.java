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
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.element.ImportStatement;
import io.codelaser.maddi.cst.impl.statement.ImportStatementImpl;

/** The compiler's verdict on an import: unknown unless a front end sets it, and kept by withSource. */
public class TestImportStatementUnused {

    @Test
    public void unknownUnlessSet() {
        ImportStatement plain = new ImportStatementImpl.Builder().setImport("java.util.*").build();
        assertNull(plain.unused());

        ImportStatement unused = new ImportStatementImpl.Builder().setImport("System.Linq.*").setUnused(true).build();
        assertEquals(Boolean.TRUE, unused.unused());
        assertEquals(Boolean.TRUE, ((ImportStatement) ((ImportStatementImpl) unused).withSource(null)).unused());

        ImportStatement used = new ImportStatementImpl.Builder().setImport("System.Text.*").setUnused(false).build();
        assertEquals(Boolean.FALSE, used.unused());
    }
}
