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

    private static final String STREAM = """
            package com.example;
            import java.io.IOException;
            import java.io.OutputStream;
            public class Shorts extends OutputStream {
                private final OutputStream out;
                public Shorts(OutputStream out) { this.out = out; }
                @Override public void write(int b) throws IOException { out.write(b); }
                public void writeShort(int v) throws IOException {
                    out.write((v >> 8) & 0xff);
                    out.write(v & 0xff);
                }
                @Override public void close() throws IOException {
                    out.flush();
                    super.close();
                }
            }
            """;

    /**
     * A stream's close() is C#'s virtual Close() (Stream.Dispose() is not virtual), and its super.close() is
     * base.Close(), not the base.Dispose() that would call Close() back; write(int) writes the low 8 bits of its
     * operand. A Java OutputStream's subclass extends JavaCompat's JavaOutputStream, whose write(int) it overrides.
     */
    @Test
    public void stream() {
        String cs = translate("stream", STREAM);
        contains(cs, "class Shorts : JavaOutputStream {");
        contains(cs, "public override void Write(int b) {");
        contains(cs, "public override void Close() {");
        contains(cs, "base.Close();");
        contains(cs, "@out.WriteByte(unchecked((byte) ((v >> 8) & 255)));");
    }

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
        contains(cs, "internal readonly byte? boxed = 3;");
        contains(cs, "byte[] result = @out.ToByteArray();");
        // a constant is its bits
        contains(cs, "internal const byte FLAG = 255;");
        contains(cs, "{ (byte) 137, (byte) 'P', (byte) 'N', (byte) 'G', 255, 127 }");
        contains(cs, "internal readonly byte last = (byte) 255;");
    }

    private static final String DEFLATE = """
            package com.example;
            import java.io.IOException;
            import java.io.OutputStream;
            public class Png {
                static class Zip extends java.util.zip.DeflaterOutputStream {
                    Zip(OutputStream out) { super(out); }
                }
                static void data(OutputStream sink, byte[] data) throws IOException {
                    Zip zip = new Zip(sink);
                    zip.write(0);
                    zip.write(data, 0, data.length);
                    zip.finish();
                }
            }
            """;

    /**
     * DeflaterOutputStream's write(int) is OutputStream's WriteByte in both modes, not a PascalCase guess
     * Write(int): unsigned, the compatibility class is absent and a subclass's base is another library's Stream
     * (sharpen's iText DeflaterOutputStream on itext-dotnet's ZDeflaterOutputStream). Its own finish() is Finish().
     */
    @Test
    public void deflaterSubclassSigned() {
        String cs = translate("deflaterSigned", DEFLATE);
        contains(cs, "zip.WriteByte(unchecked((byte) 0));");
        contains(cs, "zip.Finish();");
    }

    @Test
    public void deflaterSubclassUnsigned() {
        policy = CSharpProgram.Policy.DEFAULT.withBytes(CSharpProgram.Bytes.UNSIGNED);
        compile = false; // unsigned, the base is another library's (JavaCompat's stream classes are signed only)
        String cs = translate("deflaterUnsigned", DEFLATE);
        contains(cs, "zip.WriteByte(unchecked((byte) 0));");
        contains(cs, "zip.Finish();");
    }

    private static final String CHARS = """
            package com.example;
            public class Chars {
                protected char[] lo = new char[8];
                protected char freenode;
                static final char MAX = 65535;
                void init(int p) {
                    freenode = 1;
                    lo[p] = 0;
                    lo[p + 1] = 0xFFFF;
                    char c = 'a';
                    char d = (char) p;
                    "key".getChars(0, 3, lo, 0);
                }
            }
            """;

    /** Java narrows an int constant that fits a char implicitly (TernaryTree's sc[p] = 0xFFFF); C# needs a cast. */
    @Test
    public void chars() {
        String cs = translate("chars", CHARS);
        contains(cs, "freenode = (char) 1;");
        contains(cs, "lo[p] = (char) 0;");
        contains(cs, "lo[p + 1] = (char) 65535;");
        contains(cs, "MAX = (char) 65535;");
        contains(cs, "char c = 'a';");
        contains(cs, "char d = (char) p;");
        contains(cs, "JavaString.GetChars(\"key\", 0, 3, lo, 0);");
    }

    /** UNSIGNED: a negative constant is its bits in an assignment too, as in a declaration (CS0031). */
    @Test
    public void unsignedAssignments() {
        policy = CSharpProgram.Policy.DEFAULT.withBytes(CSharpProgram.Bytes.UNSIGNED);
        String cs = translate("Fill", """
                package com.example;
                class Fill {
                    byte mark = -1;
                    void reset(byte[] all) {
                        mark = -2;
                        all[0] = -3;
                    }
                }
                """);
        contains(cs, "mark = 254;");
        contains(cs, "all[0] = 253;");
    }
}
