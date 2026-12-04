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

package io.codelaser.maddi.cst.print.csharp;

import org.junit.jupiter.api.Test;

/** Literals C# reads otherwise than Java: U+2028 and U+2029 end a line in C# source, inside a literal too (CS1010). */
public class TestJavaToCSharpLiterals extends CommonJavaToCSharp {

    @Test
    public void lineSeparators() {
        String cs = csharp("""
                package com.example;
                public class Separators {
                    static final char LINE = '\\u2028';
                    static final String BOTH = "a\\u2028b\\u2029c";
                }
                """);
        contains(cs, "'\\u2028'");
        contains(cs, "\"a\\u2028b\\u2029c\"");
    }

    /** U+00A0 is the formatter's hard space, which it writes as a space: a literal's is escaped. */
    @Test
    public void noBreakSpace() {
        String cs = csharp("""
                package com.example;
                public class Spaces {
                    static final char HARD = '\\u00a0';
                    static final String TRAILING = "a\\u00a0";
                }
                """);
        contains(cs, "'\\u00a0'");
        contains(cs, "\"a\\u00a0\"");
    }
}
