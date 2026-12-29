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

import io.codelaser.maddi.annotation.NotModified;

public class JavaNioChannels {
    public static final String PACKAGE_NAME = "java.nio.channels";

    // reading, writing, truncating and position(long) change the channel: modifying, the default

    //public interface SeekableByteChannel extends ByteChannel
    class SeekableByteChannel$ {
        @NotModified long position() { return 0L; }
        @NotModified long size() { return 0L; }
    }

    //public abstract class FileChannel extends AbstractInterruptibleChannel implements SeekableByteChannel
    class FileChannel$ {
        @NotModified long position() { return 0L; }
        @NotModified long size() { return 0L; }

        // what they are given is read (#306), except the arena, with which the mapping is registered
        static java.nio.channels.FileChannel open(java.nio.file.Path path, @NotModified java.nio.file.OpenOption... options) { return null; }
        static java.nio.channels.FileChannel open(
            java.nio.file.Path path,
            @NotModified java.util.Set<? extends java.nio.file.OpenOption> options,
            @NotModified java.nio.file.attribute.FileAttribute<?>... attrs) { return null; }
        java.nio.MappedByteBuffer map(@NotModified java.nio.channels.FileChannel.MapMode mode, long position, long size) { return null; }
        java.lang.foreign.MemorySegment map(
            @NotModified java.nio.channels.FileChannel.MapMode mode,
            long offset,
            long size,
            java.lang.foreign.Arena arena) { return null; }
    }
}
