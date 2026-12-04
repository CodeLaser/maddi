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

package io.codelaser.maddi.cst.print.csharp;

import java.net.URI;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.statement.Statement;
import io.codelaser.maddi.cst.api.variable.LocalVariable;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * C#'s ref locals (maddi#239): {@code ref int x = ref a[0]} declares an alias of the element, {@code x = 5} writes
 * through it, {@code x = ref a[1]} rebinds it ({@code Assignment.isRefReassignment}).
 */
public class TestJavaToCSharpRefLocals extends CommonJavaToCSharp {

    private Runtime r;

    @Test
    public void refLocal() {
        r = javaInspector.runtime();
        CompilationUnit cu = r.newCompilationUnitBuilder().setPackageName("com.example")
                .setSourceSet(new SourceSetImpl.Builder().setName("refs").setUri(URI.create("file:/")).build())
                .setURI(URI.create("file:/com/example/Slots.cs")).build();
        TypeInfo slots = r.newTypeInfo(cu, "Slots");
        slots.builder().setTypeNature(r.typeNatureClass()).setParentClass(r.objectParameterizedType())
                .setAccess(r.accessPublic()).addTypeModifier(r.typeModifierPublic());
        MethodInfo bump = r.newMethod(slots, "Bump", r.methodTypeStaticMethod());
        ParameterInfo a = bump.builder().addParameter("a", r.intParameterizedType().copyWithArrays(1));
        a.builder().commit();
        LocalVariable x = r.newLocalVariable("x", r.intParameterizedType(), element(a, 0))
                .withPassing(ParameterInfo.Passing.REF);
        VariableExpression xe = r.newVariableExpression(x);
        bump.builder().setReturnType(r.voidParameterizedType()).setAccess(r.accessPublic())
                .addMethodModifier(r.methodModifierPublic()).addMethodModifier(r.methodModifierStatic())
                .setMethodBody(r.newBlockBuilder()
                        .addStatement(r.newLocalVariableCreationBuilder().setSource(source("0")).setLocalVariable(x).build())
                        .addStatement(statement(r.newAssignmentBuilder().setTarget(xe).setValue(r.newInt(5)).build(), "1"))
                        .addStatement(statement(r.newAssignmentBuilder().setTarget(xe).setValue(element(a, 1))
                                .setRefReassignment(true).build(), "2"))
                        .build())
                .commitParameters().commit();
        slots.builder().addMethod(bump).commit();
        cu.setTypes(List.of(slots));

        String csharp = translate("slots", List.of(slots));
        contains(csharp, "ref int x = ref a[0];");
        contains(csharp, "x = 5;");
        contains(csharp, "x = ref a[1];");
    }

    private Expression element(ParameterInfo array, int index) {
        return r.newVariableExpression(r.newDependentVariable(r.newVariableExpression(array), r.newInt(index)));
    }

    private io.codelaser.maddi.cst.api.element.Source source(String index) {
        return r.newParserSource(index, 0, 0, 0, 0);
    }

    private Statement statement(Expression e, String index) {
        return r.newExpressionAsStatementBuilder().setSource(source(index)).setExpression(e).build();
    }
}
