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

import io.codelaser.maddi.annotation.ImmutableContainer;
import io.codelaser.maddi.annotation.NotModified;
import io.codelaser.maddi.annotation.Nullable;

public class JavaNioFileAttribute {
    public static final String PACKAGE_NAME = "java.nio.file.attribute";

    //public interface BasicFileAttributes
    class BasicFileAttributes$ {
        @NotModified java.nio.file.attribute.FileTime lastModifiedTime() { return null; }
        @NotModified java.nio.file.attribute.FileTime lastAccessTime() { return null; }
        @NotModified java.nio.file.attribute.FileTime creationTime() { return null; }
        @NotModified boolean isRegularFile() { return false; }
        @NotModified boolean isDirectory() { return false; }
        @NotModified boolean isSymbolicLink() { return false; }
        @NotModified boolean isOther() { return false; }
        @NotModified long size() { return 0L; }
        @NotModified @Nullable Object fileKey() { return null; }
    }

    //public interface PosixFileAttributes extends BasicFileAttributes
    class PosixFileAttributes$ {
        @NotModified java.nio.file.attribute.UserPrincipal owner() { return null; }
        @NotModified java.nio.file.attribute.GroupPrincipal group() { return null; }
        @NotModified java.util.Set<java.nio.file.attribute.PosixFilePermission> permissions() { return null; }
    }

    //public final class FileTime implements Comparable<FileTime>
    // a value; what it writes are lazily filled caches (the Instant, the text)
    @ImmutableContainer
    class FileTime$ {
        long toMillis() { return 0L; }
        java.time.Instant toInstant() { return null; }
    }
}
