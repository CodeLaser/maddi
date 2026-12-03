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

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.info.InfoMap;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.OverloadedOperator;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.impl.runtime.RuntimeImpl;

/**
 * A method that declares an operator ({@link OverloadedOperator}, CodeLaser/maddi#239) keeps it in a rewired and a
 * translated generation; an ordinary method has none.
 */
public class TestOverloadedOperator {

    private final Runtime runtime = new RuntimeImpl();

    // class Money { static Money op_Addition(Money a, Money b) { return a; } void reset() { } }, op_Addition being +
    private TypeInfo build() {
        CompilationUnit cu = runtime.newCompilationUnitBuilder().setPackageName("com.foo").build();
        TypeInfo money = runtime.newTypeInfo(cu, "Money");
        money.builder().setTypeNature(runtime.typeNatureClass()).setParentClass(runtime.objectParameterizedType())
                .setAccess(runtime.accessPublic());
        MethodInfo plus = runtime.newMethod(money, "op_Addition", runtime.methodTypeStaticMethod());
        ParameterInfo a = plus.builder().addParameter("a", money.asSimpleParameterizedType());
        a.builder().setPassing(ParameterInfo.Passing.IN).commit(); // C#'s in: kept as the operator is
        plus.builder().addParameter("b", money.asSimpleParameterizedType()).builder().commit();
        plus.builder().setReturnType(money.asSimpleParameterizedType()).setAccess(runtime.accessPublic())
                .setOverloadedOperator(OverloadedOperator.PLUS)
                .setMethodBody(runtime.newBlockBuilder().addStatement(runtime.newReturnBuilder()
                        .setExpression(runtime.newVariableExpression(a)).build()).build())
                .commitParameters().commit();
        MethodInfo reset = runtime.newMethod(money, "reset", runtime.methodTypeMethod());
        reset.builder().setReturnType(runtime.voidParameterizedType()).setAccess(runtime.accessPublic())
                .setMethodBody(runtime.newBlockBuilder().build()).commitParameters().commit();
        money.builder().addMethod(plus).addMethod(reset).commit();
        cu.setTypes(List.of(money));
        return money;
    }

    @DisplayName("the operator method has its operator, another method none")
    @Test
    public void declared() {
        TypeInfo money = build();
        assertEquals(OverloadedOperator.PLUS, money.findUniqueMethod("op_Addition", 2).overloadedOperator());
        assertNull(money.findUniqueMethod("reset", 0).overloadedOperator());
        assertTrue(OverloadedOperator.PLUS.isBinary());
        assertEquals("+", OverloadedOperator.PLUS.symbol());
    }

    @DisplayName("a rewired method keeps its operator")
    @Test
    public void rewired() {
        TypeInfo money = build();
        InfoMap infoMap = runtime.newInfoMap(Set.of(money));
        infoMap.rewireAll();
        MethodInfo plus = infoMap.typeInfo(money).findUniqueMethod("op_Addition", 2);
        assertNotSame(money.findUniqueMethod("op_Addition", 2), plus);
        assertEquals(OverloadedOperator.PLUS, plus.overloadedOperator());
        assertEquals(ParameterInfo.Passing.IN, plus.parameters().getFirst().passing());
        assertEquals(ParameterInfo.Passing.VALUE, plus.parameters().get(1).passing());
    }

    @DisplayName("a translated method keeps its operator")
    @Test
    public void translated() {
        TypeInfo money = build();
        // a changed body makes a new method
        MethodInfo plus = money.findUniqueMethod("op_Addition", 2);
        MethodInfo changed = plus.withMethodBody(runtime.newBlockBuilder().addStatement(runtime.newReturnBuilder()
                .setExpression(runtime.newVariableExpression(plus.parameters().get(1))).build()).build());
        assertNotSame(plus, changed);
        assertEquals(OverloadedOperator.PLUS, changed.overloadedOperator());
        assertEquals(ParameterInfo.Passing.IN, changed.parameters().getFirst().passing());
    }
}
