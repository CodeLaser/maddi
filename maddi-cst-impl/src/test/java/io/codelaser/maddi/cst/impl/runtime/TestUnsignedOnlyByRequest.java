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

package io.codelaser.maddi.cst.impl.runtime;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.impl.element.CompilationUnitImpl;
import io.codelaser.maddi.cst.impl.info.TypeInfoImpl;

/**
 * The unsigned integers (maddi#239) exist only for a front end that asks for them: no Java or Kotlin name resolves
 * to one, no class file's descriptor does, and no Java or Kotlin front end asks. They are primitives, with boxes of
 * their own ({@code UInt}), as unreachable.
 */
public class TestUnsignedOnlyByRequest {

    private final Runtime r = new RuntimeImpl();

    @Test
    public void notByName() {
        for (String name : List.of("ubyte", "ushort", "uint", "ulong")) {
            assertNull(r.primitiveByNameOrNull(name), name);
        }
        List<TypeInfo> unsigned = List.of(r.unsignedByteTypeInfo(), r.unsignedShortTypeInfo(), r.unsignedIntTypeInfo(),
                r.unsignedLongTypeInfo());
        for (TypeInfo ti : unsigned) {
            assertFalse(r.primitives().contains(ti), ti.simpleName());
            assertTrue(ti.isUnsigned(), ti.simpleName());
            assertTrue(ti.isPrimitiveExcludingVoid(), ti.simpleName());
            assertTrue(ti.isNumeric(), ti.simpleName());
            // a box of its own, as unreachable from Java: no java.lang type
            TypeInfo box = r.boxed(ti);
            assertTrue(box.isUnsignedBox() && box.isBoxedExcludingVoid(), box.simpleName());
            assertFalse(box.isUnsigned() || box.isPrimitiveExcludingVoid(), box.simpleName());
            assertSame(ti, r.unboxed(box));
            assertFalse(r.predefinedObjects().contains(box), box.simpleName());
        }
        for (TypeInfo ti : r.primitives()) assertFalse(ti.isUnsigned(), ti.simpleName());
    }

    // Java allows a class called uint in the default package: it is a class, not the unsigned integer
    @Test
    public void aJavaClassCalledUint() {
        CompilationUnit cu = new CompilationUnitImpl.Builder().setURIString("file:/uint.java").setPackageName("").build();
        TypeInfo uint = new TypeInfoImpl(cu, "uint");
        assertEquals("uint", uint.fullyQualifiedName());
        assertFalse(uint.isUnsigned());
        assertFalse(uint.isPrimitiveExcludingVoid());
        TypeInfo uintClass = new TypeInfoImpl(cu, "UInt");
        assertFalse(uintClass.isUnsignedBox());
        assertFalse(uintClass.isBoxedExcludingVoid());
    }

    private static final Pattern ASKS = Pattern.compile("unsigned(Byte|Short|Int|Long)TypeInfo\\(");

    /** The Java and Kotlin front ends, and the class file reader, never ask for one. */
    @Test
    public void javaAndKotlinFrontEndsDoNotAsk() throws IOException {
        Path root = Path.of("..").toAbsolutePath().normalize();
        List<String> modules = List.of("maddi-java-parser", "maddi-java-openjdk", "maddi-java-bytecode",
                "maddi-inspection-openjdk", "maddi-inspection-parser", "maddi-inspection-kotlin", "maddi-kotlin-api",
                "maddi-kotlin-k2", "maddi-kotlin-realm");
        int scanned = 0;
        for (String module : modules) {
            Path main = root.resolve(module).resolve("src/main");
            if (!Files.isDirectory(main)) continue;
            try (Stream<Path> files = Files.walk(main)) {
                for (Path f : files.filter(p -> p.toString().endsWith(".java") || p.toString().endsWith(".kt")).toList()) {
                    scanned++;
                    String text = read(f);
                    assertFalse(ASKS.matcher(text).find(), () -> root.relativize(f) + " asks for an unsigned type");
                }
            }
        }
        assertTrue(scanned > 100, "the front ends' sources were not found from " + root + ": " + scanned);
    }

    private static String read(Path f) {
        try {
            return Files.readString(f);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
