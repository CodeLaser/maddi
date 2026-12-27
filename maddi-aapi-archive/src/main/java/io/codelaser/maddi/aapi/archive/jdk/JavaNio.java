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

package io.codelaser.maddi.aapi.archive.jdk;

import io.codelaser.maddi.annotation.Independent;
import io.codelaser.maddi.annotation.Modified;
import io.codelaser.maddi.annotation.NotModified;

/*
 CodeLaser/maddi-mod#56: the read accessors of java.nio's buffers. Without a hint every Buffer method counts as
 modifying its receiver, so a buffer that is only measured ('bb.remaining()') came out modified. The relative get and
 put methods, and position(int), limit(int), mark, reset, clear, flip, rewind, move the position or the limit: they
 modify the buffer, which is the default, and stay unlisted. So do slice and duplicate, whose result shares the
 buffer's content.
 */
public class JavaNio {
    public static final String PACKAGE_NAME = "java.nio";

    //public abstract class java.nio.Buffer
    class Buffer$ {
        @NotModified int capacity() { return 0; }
        @NotModified int position() { return 0; }
        @NotModified int limit() { return 0; }
        @NotModified int remaining() { return 0; }
        @NotModified boolean hasRemaining() { return false; }
        @NotModified boolean isReadOnly() { return false; }
        @NotModified boolean hasArray() { return false; }
        @NotModified int arrayOffset() { return 0; }
        @NotModified boolean isDirect() { return false; }
    }

    //public abstract class java.nio.ByteBuffer extends java.nio.Buffer implements Comparable<ByteBuffer>
    class ByteBuffer$ {
        // the backing array itself, not a copy
        @NotModified byte[] array() { return null; }
        @NotModified boolean hasArray() { return false; }
        @NotModified int arrayOffset() { return 0; }
        @NotModified boolean isDirect() { return false; }
        @NotModified java.nio.ByteOrder order() { return null; }
        // the absolute gets read at an index: the position stays
        @NotModified byte get(int index) { return 0; }
        @NotModified char getChar(int index) { return 0; }
        @NotModified short getShort(int index) { return 0; }
        @NotModified int getInt(int index) { return 0; }
        @NotModified long getLong(int index) { return 0; }
        @NotModified float getFloat(int index) { return 0; }
        @NotModified double getDouble(int index) { return 0; }
        @NotModified int compareTo(@NotModified java.nio.ByteBuffer that) { return 0; }
        @NotModified int mismatch(@NotModified java.nio.ByteBuffer that) { return 0; }

        // the bulk puts and gets copy: neither side sees a later change of the other (CodeLaser/maddi#275).
        // relative: the position of this buffer moves, and so does that of the source buffer
        @Modified java.nio.ByteBuffer put(@Independent @Modified java.nio.ByteBuffer src) { return null; }
        @Modified java.nio.ByteBuffer put(@Independent @NotModified byte[] src) { return null; }
        @Modified java.nio.ByteBuffer put(@Independent @NotModified byte[] src, int offset, int length) { return null; }
        @Modified java.nio.ByteBuffer get(@Independent @Modified byte[] dst) { return null; }
        @Modified java.nio.ByteBuffer get(@Independent @Modified byte[] dst, int offset, int length) { return null; }
        // absolute: no position moves
        @Modified java.nio.ByteBuffer put(int index, @Independent @NotModified java.nio.ByteBuffer src, int offset, int length) { return null; }
        @Modified java.nio.ByteBuffer put(int index, @Independent @NotModified byte[] src) { return null; }
        @Modified java.nio.ByteBuffer put(int index, @Independent @NotModified byte[] src, int offset, int length) { return null; }
        @NotModified java.nio.ByteBuffer get(int index, @Independent @Modified byte[] dst) { return null; }
        @NotModified java.nio.ByteBuffer get(int index, @Independent @Modified byte[] dst, int offset, int length) { return null; }
    }

    //public abstract class java.nio.CharBuffer extends java.nio.Buffer implements Comparable<CharBuffer>, CharSequence
    class CharBuffer$ {
        // the backing array itself, not a copy
        @NotModified char[] array() { return null; }
        @NotModified boolean hasArray() { return false; }
        @NotModified int arrayOffset() { return 0; }
        @NotModified boolean isDirect() { return false; }
        @NotModified java.nio.ByteOrder order() { return null; }
        // absolute, or relative to a position that stays
        @NotModified char get(int index) { return 0; }
        @NotModified char charAt(int index) { return 0; }
        @NotModified int length() { return 0; }
    }
}
