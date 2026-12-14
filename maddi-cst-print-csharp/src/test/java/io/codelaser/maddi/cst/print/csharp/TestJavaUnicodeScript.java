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

package io.codelaser.maddi.cst.print.csharp;

import java.nio.file.Files;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Character.UnicodeScript as the compatibility library's JavaUnicodeScript (JavaUnicodeScript.cs). */
public class TestJavaUnicodeScript extends CommonJavaToCSharp {

    /**
     * The resource is what {@link JavaUnicodeScriptTable} writes from this JDK's Unicode data, when this JDK is the
     * one it records; another JDK's Unicode may differ, and is not judged.
     */
    @Test
    public void upToDate() throws Exception {
        String resource = Files.readString(JavaUnicodeScriptTable.RESOURCE);
        String header = JavaUnicodeScriptTable.header();
        Assumptions.assumeTrue(resource.startsWith(header), "the resource is of another JDK's Unicode");
        assertEquals(JavaUnicodeScriptTable.generate(), resource,
                "rewrite it: java " + "src/test/java/io/codelaser/maddi/cst/print/csharp/JavaUnicodeScriptTable.java");
    }

    /** of(codePoint), its constants as Java declares them, name(), forName: Java's run and .NET's print the same. */
    @Test
    public void scripts() {
        String cs = behaves("scripts", """
                package org.example.scripts;
                public class Scripts {
                    static String script(int cp) { return Character.UnicodeScript.of(cp).name(); }
                    public static void main(String[] args) {
                        StringBuilder sb = new StringBuilder();
                        for (int cp : new int[] { 'a', ' ', 0x05D0, 0x0627, 0x0E01, 0x4E00, 0x0301, 0x1F600, 0x10FFFF }) {
                            sb.append(script(cp)).append(' ');
                        }
                        Character.UnicodeScript s = Character.UnicodeScript.of(0x0E01);
                        System.out.println(sb + " " + (s == Character.UnicodeScript.THAI)
                                           + " " + Character.UnicodeScript.forName("hebrew").name());
                    }
                }
                """);
        contains(cs, "JavaUnicodeScripts.Of(cp).ToString()");
        contains(cs, "s == JavaUnicodeScript.THAI");
    }
}
