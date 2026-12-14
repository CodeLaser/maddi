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
import io.codelaser.maddi.cst.api.expression.AddressOf;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.statement.Statement;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.DependentVariable;
import io.codelaser.maddi.cst.api.variable.LocalVariable;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * C#'s unsafe code and inline arrays (maddi#239), which a C# front end builds and Java cannot write: the CST is built
 * by hand. Pointer types, {@code &x}, an element of a pointer, {@code fixed}, and an element of an inline array print
 * as C# has them, in a type declared {@code unsafe}; Roslyn judges the result.
 */
public class TestJavaToCSharpUnsafe extends CommonJavaToCSharp {

    @Test
    public void pointersAndInlineArrays() {
        Runtime r = javaInspector.runtime();
        CompilationUnit cu = r.newCompilationUnitBuilder().setPackageName("com.example")
                .setSourceSet(new SourceSetImpl.Builder().setName("unsafe").setUri(URI.create("file:/")).build())
                .setURI(URI.create("file:/com/example/Buffers.cs")).build();
        ParameterizedType intType = r.intParameterizedType();
        ParameterizedType intPointer = intType.withPointers(1);

        // [InlineArray(4)] public struct Four { private int e0; }
        TypeInfo four = r.newTypeInfo(cu, "Four");
        FieldInfo e0 = r.newFieldInfo("e0", false, intType, four);
        e0.builder().addFieldModifier(r.fieldModifierPrivate()).setAccess(r.accessPrivate())
                .setInitializer(r.newEmptyExpression()).commit();
        four.builder().setTypeNature(r.typeNatureValueClass()).setZeroInstance(true).setInlineArrayLength(4)
                .setParentClass(r.objectParameterizedType()).setAccess(r.accessPublic())
                .addTypeModifier(r.typeModifierPublic()).addField(e0).commit();

        TypeInfo buffers = r.newTypeInfo(cu, "Buffers");
        buffers.builder().setTypeNature(r.typeNatureClass()).setParentClass(r.objectParameterizedType())
                .setAccess(r.accessPublic()).addTypeModifier(r.typeModifierPublic());

        // static int Read() { int x = 1; int* p = &x; p[0] = 2; return x; }
        MethodInfo read = r.newMethod(buffers, "Read", r.methodTypeStaticMethod());
        LocalVariable x = r.newLocalVariable("x", intType, r.newInt(1));
        LocalVariable p = r.newLocalVariable("p", intPointer, addressOf(r, r.newVariableExpression(x), intPointer));
        method(r, read, intType, r.newBlockBuilder()
                .addStatement(r.newLocalVariableCreation(x))
                .addStatement(r.newLocalVariableCreation(p))
                .addStatement(assign(r, r.newDependentVariable(r.newVariableExpression(p), r.newInt(0)), r.newInt(2)))
                .addStatement(r.newReturnBuilder().setExpression(r.newVariableExpression(x)).build())
                .build());

        // static void Set(int* target, int value) { target[1] = value; }
        MethodInfo set = r.newMethod(buffers, "Set", r.methodTypeStaticMethod());
        ParameterInfo target = set.builder().addParameter("target", intPointer);
        target.builder().commit();
        ParameterInfo value = set.builder().addParameter("value", intType);
        value.builder().commit();
        method(r, set, r.voidParameterizedType(), r.newBlockBuilder()
                .addStatement(assign(r, r.newDependentVariable(r.newVariableExpression(target), r.newInt(1)),
                        r.newVariableExpression(value)))
                .build());

        // static int First(int[] a) { fixed (int* q = &a[0]) { return q[0]; } }
        MethodInfo first = r.newMethod(buffers, "First", r.methodTypeStaticMethod());
        ParameterInfo a = first.builder().addParameter("a", intType.copyWithOneMoreArray());
        a.builder().commit();
        LocalVariable q = r.newLocalVariable("q", intPointer, addressOf(r,
                r.newVariableExpression(r.newDependentVariable(r.newVariableExpression(a), r.newInt(0))), intPointer));
        method(r, first, intType, r.newBlockBuilder()
                .addStatement(r.newFixedBuilder().setDeclaration(r.newLocalVariableCreation(q))
                        .setBlock(r.newBlockBuilder().addStatement(r.newReturnBuilder().setExpression(
                                r.newVariableExpression(r.newDependentVariable(r.newVariableExpression(q), r.newInt(0))))
                                .build()).build())
                        .build())
                .build());

        // static int Third(Four f) { f[2] = 7; return f[2]; }
        MethodInfo third = r.newMethod(buffers, "Third", r.methodTypeStaticMethod());
        ParameterInfo f = third.builder().addParameter("f", four.asSimpleParameterizedType());
        f.builder().commit();
        method(r, third, intType, r.newBlockBuilder()
                .addStatement(assign(r, r.newDependentVariable(r.newVariableExpression(f), r.newInt(2)), r.newInt(7)))
                .addStatement(r.newReturnBuilder().setExpression(
                        r.newVariableExpression(r.newDependentVariable(r.newVariableExpression(f), r.newInt(2)))).build())
                .build());

        buffers.builder().addMethod(read).addMethod(set).addMethod(first).addMethod(third).commit();
        cu.setTypes(List.of(four, buffers));

        String csharp = translate("unsafe", List.of(four, buffers));
        contains(csharp, "[System.Runtime.CompilerServices.InlineArray(4)]");
        contains(csharp, "public unsafe sealed class Buffers {");
        contains(csharp, "int* p = &x;");
        contains(csharp, "p[0] = 2;");
        contains(csharp, "public static void Set(int* target, int value)");
        contains(csharp, "fixed (int* q = &a[0])");
        contains(csharp, "f[2] = 7;");
    }

    private static AddressOf addressOf(Runtime r, Expression variable, ParameterizedType pointer) {
        return r.newAddressOfBuilder().setExpression(variable).setParameterizedType(pointer).build();
    }

    private static Statement assign(Runtime r, DependentVariable target, Expression value) {
        return r.newExpressionAsStatement(r.newAssignment(r.newVariableExpression(target), value));
    }

    private static void method(Runtime r, MethodInfo m, ParameterizedType returnType,
                               io.codelaser.maddi.cst.api.statement.Block body) {
        m.builder().setReturnType(returnType).setAccess(r.accessPublic()).addMethodModifier(r.methodModifierPublic())
                .addMethodModifier(r.methodModifierStatic()).setMethodBody(body).commitParameters().commit();
    }
}
