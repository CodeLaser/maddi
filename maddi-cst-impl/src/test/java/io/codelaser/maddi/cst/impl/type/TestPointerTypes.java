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

package io.codelaser.maddi.cst.impl.type;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.type.NullableState;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.impl.runtime.RuntimeImpl;

/**
 * C#'s unmanaged pointer types (CodeLaser/maddi#239), which the CST needs to represent C#: a pointer level of a type,
 * before its arrays; no pointer is the type it points at, an array, or a reference.
 */
public class TestPointerTypes {

    @DisplayName("int* and int*[]: pointers before arrays, printed so, distinct from int and int[]")
    @Test
    public void pointerAndArrayOfPointers() {
        Runtime runtime = new RuntimeImpl();
        ParameterizedType intType = runtime.intParameterizedType();
        ParameterizedType intPointer = intType.withPointers(1);
        assertEquals(1, intPointer.pointers());
        assertTrue(intPointer.isPointer());
        assertFalse(intPointer.isInt());
        assertFalse(intPointer.isPrimitiveExcludingVoid());
        assertFalse(intPointer.isNumeric());
        assertFalse(intPointer.isReferenceType());
        assertEquals("int*", intPointer.simpleString());
        assertEquals(intType, intPointer.pointee());
        assertNotEquals(intType, intPointer);
        assertNotEquals(intType.hashCode(), intPointer.hashCode());
        assertSame(intPointer, intPointer.withPointers(1));

        ParameterizedType arrayOfPointers = intPointer.copyWithOneMoreArray();
        assertEquals("int*[]", arrayOfPointers.simpleString());
        assertFalse(arrayOfPointers.isPointer());
        assertEquals(intPointer, arrayOfPointers.componentType());
        assertEquals(intPointer, arrayOfPointers.copyWithoutArrays());
        assertNotEquals(intType.copyWithOneMoreArray(), arrayOfPointers);

        ParameterizedType voidPointerPointer = runtime.voidParameterizedType().withPointers(2);
        assertEquals("void**", voidPointerPointer.simpleString());
        assertFalse(voidPointerPointer.isVoid());
        assertEquals("void*", voidPointerPointer.pointee().simpleString());
    }

    @DisplayName("a struct's pointer: its name qualified as any type's, its pointers kept through copies")
    @Test
    public void structPointer() {
        Runtime runtime = new RuntimeImpl();
        CompilationUnit cu = runtime.newCompilationUnitBuilder().setPackageName("com.foo").build();
        TypeInfo point = runtime.newTypeInfo(cu, "Point");
        ParameterizedType pointPointer = point.asSimpleParameterizedType().withPointers(1);
        assertEquals("com.foo.Point*", pointPointer.fullyQualifiedName());
        assertEquals("com.foo.Point*", pointPointer.descriptor());
        assertEquals(1, pointPointer.withNullable(NullableState.NULLABLE).pointers());
        assertEquals(1, pointPointer.erased().pointers());
        assertEquals(1, pointPointer.copyWithArrays(2).copyWithFewerArrays(2).pointers());
        assertFalse(pointPointer.isJavaLangObject());
        assertEquals(point.asSimpleParameterizedType(), pointPointer.pointee());
    }
}
