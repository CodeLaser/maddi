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

package io.codelaser.maddi.util;

import static io.codelaser.maddi.util.StringUtil.replaceSlashDollar;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

public class TestStringUtil {
    @Test
    public void testReplaceSlashDollar() {
        assertEquals("io.codelaser.maddi.sequence", replaceSlashDollar("io/codelaser/maddi/sequence"));
        assertEquals("io.codelaser.maddi.sequence", replaceSlashDollar("io/codelaser/maddi$sequence"));
        assertEquals("io.codelaser.maddi.$sequence", replaceSlashDollar("io/codelaser/maddi$$sequence"));
    }

    /** A lone surrogate is escaped, as no file encoding can hold it; a pair is written as it is. */
    @Test
    public void quoteSurrogates() {
        assertEquals("\"a\\ud800b\"", StringUtil.quote("a" + (char) 0xd800 + "b"));
        assertEquals("\"\\udc00\"", StringUtil.quote(String.valueOf((char) 0xdc00)));
        String pair = new String(Character.toChars(0x1f600));
        assertEquals("\"" + pair + "\"", StringUtil.quote(pair));
    }
}
