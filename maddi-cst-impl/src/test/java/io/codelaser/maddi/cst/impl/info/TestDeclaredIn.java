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

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.URI;

import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.element.Source;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.impl.runtime.RuntimeImpl;

/**
 * Info.declaredIn(): its source's URI, else the nearest one outwards, else its
 * compilation unit's. A C# partial type: one TypeInfo, its compilation unit the first declaration's file, a member
 * declared in another file naming that file on its source (Source.uri()).
 */
public class TestDeclaredIn {
    private static final String A = "file:///p/StateMachine.cs";
    private static final String B = "file:///p/StateMachine.Async.cs";

    @Test
    public void partialType() {
        Runtime r = new RuntimeImpl();
        CompilationUnit cu = r.newCompilationUnitBuilder().setPackageName("p").setURIString(A).build();
        TypeInfo type = r.newTypeInfo(cu, "StateMachine");
        Source inA = r.newParserSource("-", 10, 1, 12, 1);
        Source inB = r.newParserSource("-", 40, 5, 44, 5).withUri(URI.create(B));
        type.builder().setSource(r.newParserSource("-", 3, 1, 90, 1));

        MethodInfo fire = r.newMethod(type, "Fire", r.methodTypeMethod());
        fire.builder().setSource(inA);
        MethodInfo fireAsync = r.newMethod(type, "FireAsync", r.methodTypeMethod());
        fireAsync.builder().setSource(inB);
        ParameterInfo trigger = fireAsync.builder().addParameter("trigger", r.stringParameterizedType());
        trigger.builder().setSource(r.newParserSource("-", 40, 20, 40, 33));
        FieldInfo queue = r.newFieldInfo("queue", false, r.stringParameterizedType(), type);
        queue.builder().setSource(r.newParserSource("-", 7, 5, 7, 30).withUri(URI.create(B)));
        TypeInfo nested = r.newTypeInfo(type, "Transition");
        nested.builder().setSource(r.newParserSource("-", 50, 5, 60, 5).withUri(URI.create(B)));
        MethodInfo nestedMethod = r.newMethod(nested, "Apply", r.methodTypeMethod());
        nestedMethod.builder().setSource(r.newParserSource("-", 52, 9, 54, 9));

        assertEquals(A, String.valueOf(type.declaredIn()), "the type: its compilation unit's");
        assertEquals(A, String.valueOf(fire.declaredIn()), "a member in the first file: no URI, the compilation unit's");
        assertEquals(B, String.valueOf(fireAsync.declaredIn()), "a member in another file: its own");
        assertEquals(B, String.valueOf(trigger.declaredIn()), "a parameter: its method's");
        assertEquals(B, String.valueOf(queue.declaredIn()), "a field in another file: its own");
        assertEquals(B, String.valueOf(nestedMethod.declaredIn()), "a nested type's member: the nested type's");
    }
}
