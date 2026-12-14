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

package io.codelaser.maddi.inspection.api.byname;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

public class TestDotNetTypeName {

    @Test
    public void aJavaNameIsUnchanged() {
        assertEquals("a.b.Outer$Inner", DotNetTypeName.binaryName("a.b.Outer$Inner"));
        assertEquals("[Ljava.lang.String;", DotNetTypeName.binaryName("[Ljava.lang.String;"));
        assertEquals("", DotNetTypeName.binaryName(""));
    }

    @Test
    public void assemblyQualifiedAndNested() {
        assertEquals("Ns.Outer$Inner", DotNetTypeName.binaryName(
                "Ns.Outer+Inner, MyAssembly, Version=1.0.0.0, Culture=neutral, PublicKeyToken=null"));
        assertEquals("Ns.Plain", DotNetTypeName.binaryName("Ns.Plain, MyAssembly"));
    }

    @Test
    public void genericArityAndArguments() {
        assertEquals("Ns.Box_1", DotNetTypeName.binaryName("Ns.Box`1"));
        assertEquals("Ns.Box_1", DotNetTypeName.binaryName("Ns.Box`1[[System.Int32, System.Private.CoreLib]]"));
        assertEquals("Ns.Box_2", DotNetTypeName.binaryName(
                "Ns.Box`2[[System.Int32, System.Private.CoreLib],[Ns.Other, Mine]], MyAssembly, Version=1.0.0.0"));
        assertEquals("Ns.Box_1", DotNetTypeName.binaryName("Ns.Box`1[System.Int32]"));
        assertEquals("Ns.Outer_1$Inner", DotNetTypeName.binaryName("Ns.Outer`1+Inner"));
    }

    @Test
    public void arraysByRefsAndPointersNameTheirElementType() {
        assertEquals("Ns.T", DotNetTypeName.binaryName("Ns.T[]"));
        assertEquals("Ns.T", DotNetTypeName.binaryName("Ns.T[,], MyAssembly"));
        assertEquals("Ns.T", DotNetTypeName.binaryName("Ns.T&"));
        assertEquals("Ns.T", DotNetTypeName.binaryName("Ns.T*"));
    }
}
