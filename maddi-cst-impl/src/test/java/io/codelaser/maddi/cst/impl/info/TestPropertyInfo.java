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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.InfoMap;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.PropertyInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.translate.TranslationMap;
import io.codelaser.maddi.cst.impl.runtime.RuntimeImpl;

/**
 * A property ({@link PropertyInfo}, CodeLaser/maddi#239) groups accessors that are ordinary methods of its owner: it is
 * found from them, belongs to one owner, and goes with the owner into a rewired or translated generation.
 */
public class TestPropertyInfo {

    private final Runtime runtime = new RuntimeImpl();

    private record Built(TypeInfo type, FieldInfo field, MethodInfo getter, MethodInfo setter, MethodInfo other,
                         PropertyInfo property) {
    }

    // class C { private int _count; int get_Count() { return _count; } void set_Count(int value) { _count = value; }
    //           void reset() { } } with the property Count over get_Count and set_Count
    private Built build() {
        CompilationUnit cu = runtime.newCompilationUnitBuilder().setPackageName("com.foo").build();
        TypeInfo c = runtime.newTypeInfo(cu, "C");
        TypeInfo.Builder b = c.builder();
        b.setTypeNature(runtime.typeNatureClass()).setParentClass(runtime.objectParameterizedType())
                .setAccess(runtime.accessPublic());

        FieldInfo field = runtime.newFieldInfo("_count", false, runtime.intParameterizedType(), c);
        field.builder().addFieldModifier(runtime.fieldModifierPrivate()).setAccess(runtime.accessPrivate())
                .setInitializer(runtime.newEmptyExpression()).commit();
        b.addField(field);

        MethodInfo getter = runtime.newMethod(c, "get_Count", runtime.methodTypeMethod());
        getter.builder().setReturnType(runtime.intParameterizedType()).setAccess(runtime.accessPublic())
                .setMethodBody(runtime.newBlockBuilder().addStatement(runtime.newReturnBuilder()
                        .setExpression(runtime.newVariableExpression(runtime.newFieldReference(field)))
                        .build()).build())
                .commitParameters().commit();
        MethodInfo setter = runtime.newMethod(c, "set_Count", runtime.methodTypeMethod());
        ParameterInfo value = setter.builder().addParameter("value", runtime.intParameterizedType());
        value.builder().commit();
        setter.builder().setReturnType(runtime.voidParameterizedType()).setAccess(runtime.accessPublic())
                .setMethodBody(runtime.newBlockBuilder().addStatement(runtime.newExpressionAsStatementBuilder()
                        .setExpression(runtime.newAssignmentBuilder()
                                .setTarget(runtime.newVariableExpression(runtime.newFieldReference(field)))
                                .setValue(runtime.newVariableExpression(value)).build())
                        .build()).build())
                .commitParameters().commit();
        MethodInfo other = runtime.newMethod(c, "reset", runtime.methodTypeMethod());
        other.builder().setReturnType(runtime.voidParameterizedType()).setAccess(runtime.accessPublic())
                .setMethodBody(runtime.newBlockBuilder().build()).commitParameters().commit();
        b.addMethod(getter).addMethod(setter).addMethod(other);

        Map<PropertyInfo.Role, MethodInfo> accessors = new LinkedHashMap<>();
        accessors.put(PropertyInfo.Role.GET, getter);
        accessors.put(PropertyInfo.Role.SET, setter);
        PropertyInfo count = runtime.newPropertyInfo("Count", c, runtime.intParameterizedType(),
                PropertyInfo.Kind.PROPERTY, accessors, field, null);
        b.addProperty(count);
        b.commit();
        cu.setTypes(List.of(c)); // the rewire starts from the compilation unit's types
        return new Built(c, field, getter, setter, other, count);
    }

    @DisplayName("the accessors find their property, another method none")
    @Test
    public void found() {
        Built b = build();
        assertEquals(List.of(b.property()), b.type().properties());
        assertSame(b.property(), b.getter().property());
        assertSame(b.property(), b.setter().property());
        assertNull(b.other().property());
        assertEquals(PropertyInfo.Role.GET, b.property().roleOf(b.getter()));
        assertEquals(PropertyInfo.Role.SET, b.property().roleOf(b.setter()));
        assertSame(b.getter(), b.property().getter());
        assertSame(b.field(), b.property().backingField());
        assertEquals(List.of(PropertyInfo.Role.GET, PropertyInfo.Role.SET), List.copyOf(b.property().accessors().keySet()));
        assertFalse(b.property().isStatic());
    }

    @DisplayName("a property belongs to its owner")
    @Test
    public void owner() {
        Built b = build();
        CompilationUnit cu = runtime.newCompilationUnitBuilder().setPackageName("com.foo").build();
        TypeInfo d = runtime.newTypeInfo(cu, "D");
        assertThrows(IllegalArgumentException.class, () -> d.builder().addProperty(b.property()));
        assertThrows(IllegalArgumentException.class, () -> runtime.newPropertyInfo("Empty", b.type(),
                runtime.intParameterizedType(), PropertyInfo.Kind.PROPERTY, Map.of(), null, null));
    }

    @DisplayName("a rewired owner has the property, over the rewired accessors and backing field")
    @Test
    public void rewired() {
        Built b = build();
        InfoMap infoMap = runtime.newInfoMap(Set.of(b.type()));
        infoMap.rewireAll();
        TypeInfo rewired = infoMap.typeInfo(b.type());
        assertNotSame(b.type(), rewired);
        assertEquals(1, rewired.properties().size());
        PropertyInfo p = rewired.properties().getFirst();
        assertNotSame(b.property(), p);
        assertEquals("Count", p.name());
        assertSame(rewired, p.owner());
        MethodInfo getter = infoMap.methodInfo(b.getter());
        assertNotSame(b.getter(), getter);
        assertSame(getter, p.getter());
        assertSame(infoMap.methodInfo(b.setter()), p.setter());
        assertSame(infoMap.fieldInfo(b.field()), p.backingField());
        assertSame(p, getter.property());
    }

    @DisplayName("a translated owner has the property, over the translated accessors and backing field")
    @Test
    public void translated() {
        Built b = build();
        // int -> long: the field, both accessors and the property's type change
        TranslationMap tm = runtime.newTranslationMapBuilder()
                .put(runtime.intParameterizedType(), runtime.longParameterizedType()).build();
        List<TypeInfo> list = b.type().translate(tm);
        assertEquals(1, list.size());
        TypeInfo translated = list.getFirst();
        assertNotSame(b.type(), translated);
        assertEquals(1, translated.properties().size());
        PropertyInfo p = translated.properties().getFirst();
        assertSame(translated, p.owner());
        assertEquals("long", p.type().fullyQualifiedName());
        assertSame(translated.findUniqueMethod("get_Count", 0), p.getter());
        assertSame(translated.getFieldByName("_count", true), p.backingField());
        assertSame(p, p.getter().property());
    }
}
