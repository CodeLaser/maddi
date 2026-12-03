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

package io.codelaser.maddi.cst.impl.info;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.InfoMap;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.impl.runtime.RuntimeImpl;

import java.util.Set;

/**
 * Value types (CodeLaser/maddi#239): a value class is a class and a value record a record, both of a value nature; a
 * value type's copy constructor, from the Runtime, assigns each instance field from its parameter, and prints as Java
 * writes it, in a {@code value class}.
 */
public class TestValueType {

    private final Runtime runtime = new RuntimeImpl();

    // value class Point { int x; int y; static int count; Point(Point other) { this.x = other.x; this.y = other.y; } }
    private TypeInfo point() {
        CompilationUnit cu = runtime.newCompilationUnitBuilder().setPackageName("com.foo").build();
        TypeInfo point = runtime.newTypeInfo(cu, "Point");
        cu.setTypes(List.of(point));
        TypeInfo.Builder b = point.builder();
        b.setTypeNature(runtime.typeNatureValueClass()).setParentClass(runtime.objectParameterizedType())
                .setAccess(runtime.accessPublic()).addTypeModifier(runtime.typeModifierPublic())
                .setZeroInstance(true); // as C#'s struct
        for (String name : List.of("x", "y", "count")) {
            FieldInfo f = runtime.newFieldInfo(name, "count".equals(name), runtime.intParameterizedType(), point);
            f.builder().setAccess(runtime.accessPackage()).setInitializer(runtime.newEmptyExpression());
            if ("count".equals(name)) f.builder().addFieldModifier(runtime.fieldModifierStatic());
            f.builder().commit();
            b.addField(f);
        }
        b.addConstructor(runtime.newCopyConstructor(point));
        b.commit();
        return point;
    }

    @DisplayName("the natures: a value class is a class, a value record a record")
    @Test
    public void natures() {
        assertTrue(runtime.typeNatureValueClass().isValue());
        assertTrue(runtime.typeNatureValueClass().isClass());
        assertFalse(runtime.typeNatureValueClass().isRecord());
        assertTrue(runtime.typeNatureValueRecord().isValue());
        assertTrue(runtime.typeNatureValueRecord().isRecord());
        assertFalse(runtime.typeNatureValueRecord().isClass());
        assertFalse(runtime.typeNatureClass().isValue());
        assertFalse(runtime.typeNatureRecord().isValue());
    }

    @DisplayName("the copy constructor copies the instance fields")
    @Test
    public void copyConstructor() {
        TypeInfo point = point();
        MethodInfo copy = point.constructors().getFirst();
        assertTrue(copy.isCopyConstructor());
        assertTrue(copy.isConstructor());
        assertFalse(copy.isSynthetic(), "printed: the Java printer's new Point(p) needs it");
        assertEquals(1, copy.parameters().size());
        assertSame(point, copy.parameters().getFirst().parameterizedType().typeInfo());
        assertEquals("this.x=other.x;this.y=other.y;", copy.methodBody().statements().stream()
                .map(s -> s.print(runtime.qualificationQualifyFromPrimaryType()).toString())
                .reduce("", String::concat));
        assertFalse(runtime.newConstructor(point).isCopyConstructor());
        assertTrue(point.hasZeroInstance());
    }

    @DisplayName("Java prints a value class")
    @Test
    public void printed() {
        TypeInfo point = point();
        String src = new TypePrinterImpl(point, false).print(new ImportComputerImpl(),
                runtime.qualificationFullyQualifiedNames(), true).toString();
        assertTrue(src.startsWith("public value class Point{"), src);
        assertTrue(src.contains("public Point(com.foo.Point other){this.x=other.x;this.y=other.y;}"), src);
    }

    @DisplayName("a rewired value type keeps its nature and its copy constructor")
    @Test
    public void rewired() {
        TypeInfo point = point();
        InfoMap infoMap = runtime.newInfoMap(Set.of(point));
        infoMap.rewireAll();
        TypeInfo rewired = infoMap.typeInfo(point);
        assertNotSame(point, rewired);
        assertTrue(rewired.typeNature().isValue());
        assertTrue(rewired.constructors().getFirst().isCopyConstructor());
        assertTrue(rewired.hasZeroInstance());
    }
}
