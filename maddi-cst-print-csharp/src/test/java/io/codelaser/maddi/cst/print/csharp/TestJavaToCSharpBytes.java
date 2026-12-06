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
/**
 * {@link CSharpProgram.Bytes}: Java's {@code byte} as C#'s {@code sbyte}, by default, or as its unsigned
 * {@code byte}, sharpen's choice as iText makes it (CodeLaser/maddi#245). Each sample is judged by Roslyn.
 */
public class TestJavaToCSharpBytes extends CommonJavaToCSharp {

    private static final String BYTES = """
            package com.example;
            import java.io.ByteArrayOutputStream;
import java.io.ByteArrayInputStream;
                        public class Bytes {
                static final byte FLAG = -1;
                static final byte[] MAGIC = {(byte) 0x89, 'P', 'N', 'G', -1, 0x7f};
                static final short LETTER = 'a';
                byte last = (byte) 0xff;
                Byte boxed = 3;
                static int unsigned(byte b) { return b & 0xff; }
                byte next(byte b) {
                    b += 1;
                    byte c = (byte) (b << 1);
                    return c > 0 ? c : (byte) -2;
                }
                static byte[] copy(byte[] in) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    out.write(in, 0, in.length);
                    out.write(FLAG);
                    byte[] result = out.toByteArray();
                    ByteArrayInputStream back = new ByteArrayInputStream(result);
                    int first = back.read();
                    int n = back.read(result, 0, result.length);
                    return result;
                }
                static byte of(Number n) { return n.byteValue(); }
            }
            """;

    /** By default Java's byte is sbyte, its values Java's. */
    @Test
    public void signed() {
        String cs = translate("signed", BYTES);
        contains(cs, "internal const sbyte FLAG = -1;");
        contains(cs, "internal static int Unsigned(sbyte b) => b & 255;");
        contains(cs, "internal static sbyte[] Copy(sbyte[] @in) {");
        // a char constant narrowed: cast; ByteArrayInputStream's reads are InputStream's
        contains(cs, "{ unchecked((sbyte) 137), (sbyte) 'P', (sbyte) 'N', (sbyte) 'G', -1, 127 }");
        contains(cs, "internal const short LETTER = (short) 'a';");
        contains(cs, "int first = back.ReadByte();");
    }

    /** UNSIGNED: C#'s byte, a constant as its bits; the compatibility library's streams take and give byte[]. */
    @Test
    public void unsigned() {
        policy = CSharpProgram.Policy.DEFAULT.withBytes(CSharpProgram.Bytes.UNSIGNED);
        String cs = translate("unsigned", BYTES);
        contains(cs, "internal static int Unsigned(byte b) => b & 255;");
        contains(cs, "internal static byte[] Copy(byte[] @in) {");
        contains(cs, "internal byte? boxed = 3;");
        contains(cs, "byte[] result = @out.ToByteArray();");
        // a constant is its bits
        contains(cs, "internal const byte FLAG = 255;");
        contains(cs, "{ (byte) 137, (byte) 'P', (byte) 'N', (byte) 'G', 255, 127 }");
        contains(cs, "internal byte last = (byte) 255;");
    }
}
