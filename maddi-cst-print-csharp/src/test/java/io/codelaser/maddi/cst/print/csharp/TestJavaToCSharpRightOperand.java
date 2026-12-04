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

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.Test;
import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * {@code a - (b + c)} from a front end without parentheses nodes (C#'s lowers {@code a -= b + c} so): the operators
 * group to the left, so the right operand of the same precedence keeps its parentheses, in Java and in C#.
 */
public class TestJavaToCSharpRightOperand extends CommonJavaToCSharp {

    @Test
    public void sameRightPrecedence() {
        Runtime r = javaInspector.runtime();
        CompilationUnit cu = r.newCompilationUnitBuilder().setPackageName("com.example")
                .setSourceSet(new SourceSetImpl.Builder().setName("ops").setUri(URI.create("file:/")).build())
                .setURI(URI.create("file:/com/example/Ops.cs")).build();
        TypeInfo ops = r.newTypeInfo(cu, "Ops");
        ops.builder().setTypeNature(r.typeNatureClass()).setParentClass(r.objectParameterizedType())
                .setAccess(r.accessPublic()).addTypeModifier(r.typeModifierPublic());
        MethodInfo minus = r.newMethod(ops, "Minus", r.methodTypeStaticMethod());
        ParameterInfo a = minus.builder().addParameter("a", r.intParameterizedType());
        ParameterInfo b = minus.builder().addParameter("b", r.intParameterizedType());
        a.builder().commit();
        b.builder().commit();
        Expression sum = r.newBinaryOperatorBuilder().setOperator(r.plusOperatorInt())
                .setPrecedence(r.precedenceAdditive()).setParameterizedType(r.intParameterizedType())
                .setLhs(r.newVariableExpression(b)).setRhs(r.newInt(1)).setSource(r.noSource()).build();
        Expression difference = r.newBinaryOperatorBuilder().setOperator(r.minusOperatorInt())
                .setPrecedence(r.precedenceAdditive()).setParameterizedType(r.intParameterizedType())
                .setLhs(r.newVariableExpression(a)).setRhs(sum).setSource(r.noSource()).build();
        minus.builder().setReturnType(r.intParameterizedType()).setAccess(r.accessPublic())
                .addMethodModifier(r.methodModifierPublic()).addMethodModifier(r.methodModifierStatic())
                .setMethodBody(r.newBlockBuilder().addStatement(r.newReturnBuilder().setSource(r.newParserSource("0", 0, 0, 0, 0))
                        .setExpression(difference).build()).build())
                .commitParameters().commit();
        ops.builder().addMethod(minus).commit();
        cu.setTypes(List.of(ops));

        String java = difference.print(r.qualificationQualifyFromPrimaryType()).toString();
        assertTrue(java.contains("a-(b+1)"), java);
        contains(translate("ops", List.of(ops)), "=> a - (b + 1);");
    }
}
