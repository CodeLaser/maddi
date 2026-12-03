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
import io.codelaser.maddi.cst.api.expression.AwaitExpression;
import io.codelaser.maddi.cst.api.info.InfoMap;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.statement.Statement;
import io.codelaser.maddi.cst.api.statement.YieldBreakStatement;
import io.codelaser.maddi.cst.api.statement.YieldReturnStatement;
import io.codelaser.maddi.cst.api.translate.TranslationMap;
import io.codelaser.maddi.cst.impl.runtime.RuntimeImpl;

/**
 * An async iterator's flags, its yield return and yield break, and an await (CodeLaser/maddi#239) survive a rewire
 * and a translation.
 */
public class TestIteratorAsync {

    private final Runtime runtime = new RuntimeImpl();

    // class C { async iterator m(int p) { yield return await p; yield break; } }; await of an int, as a test of form
    private TypeInfo build() {
        CompilationUnit cu = runtime.newCompilationUnitBuilder().setPackageName("com.foo").build();
        TypeInfo c = runtime.newTypeInfo(cu, "C");
        c.builder().setTypeNature(runtime.typeNatureClass()).setParentClass(runtime.objectParameterizedType())
                .setAccess(runtime.accessPublic());
        MethodInfo m = runtime.newMethod(c, "m", runtime.methodTypeMethod());
        ParameterInfo p = m.builder().addParameter("p", runtime.intParameterizedType());
        p.builder().commit();
        m.builder().setReturnType(runtime.voidParameterizedType()).setAccess(runtime.accessPublic())
                .setIterator(true).setAsync(true)
                .setMethodBody(runtime.newBlockBuilder()
                        .addStatement(runtime.newYieldReturnBuilder().setExpression(runtime.newAwaitBuilder()
                                .setExpression(runtime.newVariableExpression(p))
                                .setParameterizedType(runtime.intParameterizedType()).build()).build())
                        .addStatement(runtime.newYieldBreakBuilder().build())
                        .build())
                .commitParameters().commit();
        c.builder().addMethod(m).commit();
        cu.setTypes(List.of(c));
        return c;
    }

    private static void check(MethodInfo m, String expectedType) {
        assertTrue(m.isIterator());
        assertTrue(m.isAsync());
        List<Statement> statements = m.methodBody().statements();
        YieldReturnStatement yr = assertInstanceOf(YieldReturnStatement.class, statements.get(0));
        AwaitExpression await = assertInstanceOf(AwaitExpression.class, yr.expression());
        assertEquals(expectedType, await.parameterizedType().fullyQualifiedName());
        assertSame(m.parameters().getFirst(),
                ((io.codelaser.maddi.cst.api.expression.VariableExpression) await.expression()).variable());
        assertInstanceOf(YieldBreakStatement.class, statements.get(1));
    }

    @Test
    public void built() {
        MethodInfo m = build().findUniqueMethod("m", 1);
        check(m, "int");
        assertEquals("yield return await p;", m.methodBody().statements().getFirst()
                .print(runtime.qualificationQualifyFromPrimaryType()).toString());
        assertEquals("yield break;", m.methodBody().statements().get(1)
                .print(runtime.qualificationQualifyFromPrimaryType()).toString());
    }

    @Test
    public void rewired() {
        TypeInfo c = build();
        InfoMap infoMap = runtime.newInfoMap(Set.of(c));
        infoMap.rewireAll();
        MethodInfo m = infoMap.typeInfo(c).findUniqueMethod("m", 1);
        assertNotSame(c.findUniqueMethod("m", 1), m);
        check(m, "int");
    }

    @Test
    public void translated() {
        TypeInfo c = build();
        // int -> long: the parameter, the await's type
        TranslationMap tm = runtime.newTranslationMapBuilder()
                .put(runtime.intParameterizedType(), runtime.longParameterizedType()).build();
        MethodInfo m = c.findUniqueMethod("m", 1).translate(tm).getFirst();
        check(m, "long");
    }
}
