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

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/**
 * The compatibility library, {@code Maddi.JavaCompat}: C# source that goes with translated code that uses it. It has
 * the Java behaviour the BCL lacks (see {@link CSharpBcl}); the translation calls it only where that behaviour is
 * needed, and every use brings in its {@code using}.
 */
public final class CSharpCompat {

    public static final String NAMESPACE = "Maddi.JavaCompat";

    /** The name of the library's file, beside the translated ones. */
    public static final String FILE_NAME = "JavaCompat.cs";
    /** The symbol that makes the library's {@code JavaByte} C#'s {@code byte}: {@link CSharpProgram.Bytes#UNSIGNED}. */
    public static final String UNSIGNED_BYTES = "MADDI_UNSIGNED_BYTES";

    private CSharpCompat() {
    }

    /** Java's Character.UnicodeScript, with Unicode's script runs: a file of its own (JavaUnicodeScriptTable). */
    public static final String UNICODE_SCRIPT_FILE_NAME = "JavaUnicodeScript.cs";

    /** The library's C# source. */
    public static String source() {
        return source(FILE_NAME);
    }

    /** One of the library's C# sources. */
    public static String source(String fileName) {
        try (InputStream in = CSharpCompat.class.getResourceAsStream(fileName)) {
            if (in == null) throw new IllegalStateException("no " + fileName + " beside " + CSharpCompat.class);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
