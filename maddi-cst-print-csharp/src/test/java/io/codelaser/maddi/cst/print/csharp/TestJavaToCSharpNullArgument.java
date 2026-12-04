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

/**
 * A bare null argument where another overload of the same arity takes another reference type: cast to the parameter's
 * type. A C# front end leaves one where it fills in a default ({@code string extensions = null}) or where Roslyn's
 * conversion of a cast null is implicit; Java's most specific overload is not always C#'s (CS0121).
 */
public class TestJavaToCSharpNullArgument extends CommonJavaToCSharp {

    @Test
    public void overloaded() {
        String cs = csharp("""
                package com.example;
                public class Spec {
                    static int check(String input, String extensions) { return 1; }
                    static int check(String input, Object pipeline) { return 2; }
                    static int lone(String input, String extensions) { return 3; }
                    static int run() { return check("a", null) + lone("a", null); }
                }
                """);
        contains(cs, "Check(\"a\", (string");
        contains(cs, "Lone(\"a\", null)");
    }
}
