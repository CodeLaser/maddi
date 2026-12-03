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
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.info.InfoMap;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.translate.TranslationMap;
import io.codelaser.maddi.cst.impl.runtime.RuntimeImpl;

/**
 * A method that implements one interface member explicitly ({@link MethodInfo#explicitlyImplements()},
 * CodeLaser/maddi#239) keeps it, re-pointed, in a rewired and a translated generation.
 */
public class TestExplicitImplementation {

    private final Runtime runtime = new RuntimeImpl();

    private record Built(TypeInfo i, TypeInfo c) {
    }

    // interface I { int size(); } class C implements I { int I.size() { return 0; } int size() { return 1; } }
    private Built build() {
        CompilationUnit cu = runtime.newCompilationUnitBuilder().setPackageName("com.foo").build();
        TypeInfo i = runtime.newTypeInfo(cu, "I");
        MethodInfo size = runtime.newMethod(i, "size", runtime.methodTypeAbstractMethod());
        size.builder().setReturnType(runtime.intParameterizedType()).setAccess(runtime.accessPublic())
                .setMethodBody(runtime.emptyBlock()).commitParameters().commit();
        i.builder().setTypeNature(runtime.typeNatureInterface()).setParentClass(runtime.objectParameterizedType())
                .setAccess(runtime.accessPublic()).addMethod(size).commit();
        TypeInfo c = runtime.newTypeInfo(cu, "C");
        MethodInfo explicit = runtime.newMethod(c, "size", runtime.methodTypeMethod());
        explicit.builder().setReturnType(runtime.intParameterizedType()).setAccess(runtime.accessPublic())
                .setExplicitlyImplements(size).addOverrides(List.of(size))
                .setMethodBody(runtime.newBlockBuilder().addStatement(runtime.newReturnBuilder()
                        .setExpression(runtime.newInt(0)).build()).build())
                .commitParameters().commit();
        MethodInfo own = runtime.newMethod(c, "size$1", runtime.methodTypeMethod());
        own.builder().setReturnType(runtime.intParameterizedType()).setAccess(runtime.accessPublic())
                .setMethodBody(runtime.newBlockBuilder().addStatement(runtime.newReturnBuilder()
                        .setExpression(runtime.newInt(1)).build()).build())
                .commitParameters().commit();
        c.builder().setTypeNature(runtime.typeNatureClass()).setParentClass(runtime.objectParameterizedType())
                .addInterfaceImplemented(i.asSimpleParameterizedType())
                .setAccess(runtime.accessPublic()).addMethod(explicit).addMethod(own).commit();
        cu.setTypes(List.of(i, c));
        return new Built(i, c);
    }

    @Test
    public void built() {
        Built b = build();
        assertSame(b.i().findUniqueMethod("size", 0), b.c().findUniqueMethod("size", 0).explicitlyImplements());
        assertNull(b.c().findUniqueMethod("size$1", 0).explicitlyImplements());
    }

    @Test
    public void rewired() {
        Built b = build();
        InfoMap infoMap = runtime.newInfoMap(Set.of(b.i(), b.c()));
        infoMap.rewireAll();
        TypeInfo i = infoMap.typeInfo(b.i());
        TypeInfo c = infoMap.typeInfo(b.c());
        assertNotSame(b.c(), c);
        assertSame(i.findUniqueMethod("size", 0), c.findUniqueMethod("size", 0).explicitlyImplements());
    }

    @Test
    public void translated() {
        Built b = build();
        // a changed body makes a new method, which still implements I.size explicitly
        MethodInfo explicit = b.c().findUniqueMethod("size", 0);
        MethodInfo changed = explicit.withMethodBody(runtime.newBlockBuilder().addStatement(runtime.newReturnBuilder()
                .setExpression(runtime.newInt(2)).build()).build());
        assertNotSame(explicit, changed);
        assertSame(b.i().findUniqueMethod("size", 0), changed.explicitlyImplements());
    }
}
