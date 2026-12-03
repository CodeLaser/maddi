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
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * Iterators and asynchronous methods (maddi#239), which a C# front end builds and Java cannot write: the CST is built
 * by hand. {@code yield return}, {@code yield break}, {@code await} and {@code async} print as C# has them.
 */
public class TestJavaToCSharpIterators extends CommonJavaToCSharp {

    @Test
    public void iteratorAndAsync() {
        Runtime r = javaInspector.runtime();
        CompilationUnit cu = r.newCompilationUnitBuilder().setPackageName("com.example")
                .setSourceSet(new SourceSetImpl.Builder().setName("iterators").setUri(URI.create("file:/")).build())
                .setURI(URI.create("file:/com/example/Sequences.cs")).build();
        TypeInfo sequences = r.newTypeInfo(cu, "Sequences");
        sequences.builder().setTypeNature(r.typeNatureClass()).setParentClass(r.objectParameterizedType())
                .setAccess(r.accessPublic()).addTypeModifier(r.typeModifierPublic());
        ParameterizedType integer = r.integerTypeInfo().asSimpleParameterizedType();
        ParameterizedType iterable = r.newParameterizedType(r.getFullyQualified("java.lang.Iterable", true),
                List.of(integer));
        ParameterizedType future = r.newParameterizedType(
                r.getFullyQualified("java.util.concurrent.CompletableFuture", true), List.of(integer));

        // static IEnumerable<int> Upto(int n) { yield return 0; yield return n; yield break; }
        MethodInfo upto = r.newMethod(sequences, "Upto", r.methodTypeStaticMethod());
        ParameterInfo n = upto.builder().addParameter("n", r.intParameterizedType());
        n.builder().commit();
        upto.builder().setReturnType(iterable).setAccess(r.accessPublic()).addMethodModifier(r.methodModifierPublic())
                .addMethodModifier(r.methodModifierStatic()).setIterator(true)
                .setMethodBody(r.newBlockBuilder()
                        .addStatement(r.newYieldReturnBuilder().setExpression(r.newInt(0)).build())
                        .addStatement(r.newYieldReturnBuilder().setExpression(r.newVariableExpression(n)).build())
                        .addStatement(r.newYieldBreakBuilder().build())
                        .build()).commitParameters().commit();

        // static async Task<int> Twice(Task<int> t) { return await t + await t; }
        MethodInfo twice = r.newMethod(sequences, "Twice", r.methodTypeStaticMethod());
        ParameterInfo t = twice.builder().addParameter("t", future);
        t.builder().commit();
        Expression sum = r.newBinaryOperatorBuilder().setOperator(r.plusOperatorInt())
                .setLhs(await(r, t, integer)).setRhs(await(r, t, integer)).setPrecedence(r.precedenceAdditive())
                .setParameterizedType(r.intParameterizedType()).build();
        twice.builder().setReturnType(future).setAccess(r.accessPublic()).addMethodModifier(r.methodModifierPublic())
                .addMethodModifier(r.methodModifierStatic()).setAsync(true)
                .setMethodBody(r.newBlockBuilder().addStatement(r.newReturnBuilder().setExpression(sum).build()).build())
                .commitParameters().commit();
        sequences.builder().addMethod(upto).addMethod(twice).commit();
        cu.setTypes(List.of(sequences));

        String csharp = translate("sequences", List.of(sequences));
        contains(csharp, "yield return 0;");
        contains(csharp, "yield return n;");
        contains(csharp, "yield break;");
        contains(csharp, "public static async Task<int> Twice(Task<int> t) => await t + await t;");
    }

    private static Expression await(Runtime r, ParameterInfo task, ParameterizedType result) {
        return r.newAwaitBuilder().setExpression(r.newVariableExpression(task)).setParameterizedType(result).build();
    }
}
