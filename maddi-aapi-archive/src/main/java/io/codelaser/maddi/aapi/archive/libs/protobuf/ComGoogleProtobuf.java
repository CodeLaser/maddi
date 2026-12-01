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

package io.codelaser.maddi.aapi.archive.libs.protobuf;

import io.codelaser.maddi.annotation.NotModified;

/**
 * protobuf-java (3.25.5), side-loaded (libs/protobuf, PROTOBUF.md; CodeLaser/maddi-mod#56). A Parser is stateless:
 * parsing leaves it as it is, and reads a byte array it is given; a stream or a CodedInputStream is consumed, which
 * is the default.
 */
public class ComGoogleProtobuf {
    public static final String PACKAGE_NAME = "com.google.protobuf";

    //public interface com.google.protobuf.Parser<MessageType>
    class Parser$<MessageType> {
        @NotModified MessageType parseFrom(com.google.protobuf.CodedInputStream p0) { return null; }
        @NotModified MessageType parseFrom(com.google.protobuf.CodedInputStream p0, com.google.protobuf.ExtensionRegistryLite p1) { return null; }
        @NotModified MessageType parsePartialFrom(com.google.protobuf.CodedInputStream p0) { return null; }
        @NotModified MessageType parsePartialFrom(com.google.protobuf.CodedInputStream p0, com.google.protobuf.ExtensionRegistryLite p1) { return null; }
        @NotModified MessageType parseFrom(java.nio.ByteBuffer p0) { return null; }
        @NotModified MessageType parseFrom(java.nio.ByteBuffer p0, com.google.protobuf.ExtensionRegistryLite p1) { return null; }
        @NotModified MessageType parseFrom(com.google.protobuf.ByteString p0) { return null; }
        @NotModified MessageType parseFrom(com.google.protobuf.ByteString p0, com.google.protobuf.ExtensionRegistryLite p1) { return null; }
        @NotModified MessageType parsePartialFrom(com.google.protobuf.ByteString p0) { return null; }
        @NotModified MessageType parsePartialFrom(com.google.protobuf.ByteString p0, com.google.protobuf.ExtensionRegistryLite p1) { return null; }
        @NotModified MessageType parseFrom(@NotModified byte[] p0, int p1, int p2) { return null; }
        @NotModified MessageType parseFrom(@NotModified byte[] p0, int p1, int p2, com.google.protobuf.ExtensionRegistryLite p3) { return null; }
        @NotModified MessageType parseFrom(@NotModified byte[] p0) { return null; }
        @NotModified MessageType parseFrom(@NotModified byte[] p0, com.google.protobuf.ExtensionRegistryLite p1) { return null; }
        @NotModified MessageType parsePartialFrom(@NotModified byte[] p0, int p1, int p2) { return null; }
        @NotModified MessageType parsePartialFrom(@NotModified byte[] p0, int p1, int p2, com.google.protobuf.ExtensionRegistryLite p3) { return null; }
        @NotModified MessageType parsePartialFrom(@NotModified byte[] p0) { return null; }
        @NotModified MessageType parsePartialFrom(@NotModified byte[] p0, com.google.protobuf.ExtensionRegistryLite p1) { return null; }
        @NotModified MessageType parseFrom(java.io.InputStream p0) { return null; }
        @NotModified MessageType parseFrom(java.io.InputStream p0, com.google.protobuf.ExtensionRegistryLite p1) { return null; }
        @NotModified MessageType parsePartialFrom(java.io.InputStream p0) { return null; }
        @NotModified MessageType parsePartialFrom(java.io.InputStream p0, com.google.protobuf.ExtensionRegistryLite p1) { return null; }
        @NotModified MessageType parseDelimitedFrom(java.io.InputStream p0) { return null; }
        @NotModified MessageType parseDelimitedFrom(java.io.InputStream p0, com.google.protobuf.ExtensionRegistryLite p1) { return null; }
        @NotModified MessageType parsePartialDelimitedFrom(java.io.InputStream p0) { return null; }
        @NotModified MessageType parsePartialDelimitedFrom(java.io.InputStream p0, com.google.protobuf.ExtensionRegistryLite p1) { return null; }
    }
}
