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
import io.codelaser.maddi.annotation.NotModified;

public class JavaxCrypto {
    public static final String PACKAGE_NAME = "javax.crypto";

    //public class Mac implements Cloneable
    // init, update, doFinal and reset modify it, the default
    class Mac$ {
        @NotModified String getAlgorithm() { return null; }
        @NotModified int getMacLength() { return 0; }
        @NotModified public Object clone() { return null; }
        @Independent(absent = true) @NotModified java.security.Provider getProvider() { return null; }

        // they change the Mac, and read their argument (#306); update(ByteBuffer) moves the buffer's position, and
        // doFinal(byte[], int) writes its result into the array
        static javax.crypto.Mac getInstance(String algorithm, @NotModified java.security.Provider provider) { return null; }
        void init(@NotModified java.security.Key key) { }
        void init(@NotModified java.security.Key key, @NotModified java.security.spec.AlgorithmParameterSpec params) { }
        void update(@NotModified byte[] input) { }
        void update(@NotModified byte[] input, int offset, int len) { }
        byte[] doFinal(@NotModified byte[] input) { return null; }
    }
}
