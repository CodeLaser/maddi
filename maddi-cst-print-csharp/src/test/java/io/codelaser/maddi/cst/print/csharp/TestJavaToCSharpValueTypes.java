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

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.net.URI;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.statement.Statement;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * A value type with a zero instance (maddi#239), C#'s struct, built by hand as a C# front end builds it: a struct
 * whatever the struct detection says, not readonly when a field is assigned outside its constructors; its copy
 * constructor is no member, and a copy, {@code new Point(p)} in the CST, is {@code p}.
 */
public class TestJavaToCSharpValueTypes extends CommonJavaToCSharp {

    @Test
    public void struct() {
        Runtime r = javaInspector.runtime();
        CompilationUnit cu = r.newCompilationUnitBuilder().setPackageName("com.example")
                .setSourceSet(new SourceSetImpl.Builder().setName("values").setUri(URI.create("file:/")).build())
                .setURI(URI.create("file:/com/example/Point.cs")).build();
        TypeInfo point = r.newTypeInfo(cu, "Point");
        point.builder().setTypeNature(r.typeNatureValueClass()).setZeroInstance(true)
                .setParentClass(r.objectParameterizedType()).setAccess(r.accessPublic())
                .addTypeModifier(r.typeModifierPublic());
        ParameterizedType pt = point.asSimpleParameterizedType();
        ParameterizedType intType = r.intParameterizedType();
        FieldInfo x = r.newFieldInfo("x", false, intType, point);
        x.builder().addFieldModifier(r.fieldModifierPublic()).setAccess(r.accessPublic())
                .setInitializer(r.newEmptyExpression()).commit();
        point.builder().addField(x);
        Expression self = r.newVariableExpression(r.newThis(pt));

        // Point(int x) { this.x = x; }
        MethodInfo constructor = r.newConstructor(point);
        ParameterInfo px = constructor.builder().addParameter("x", intType);
        px.builder().commit();
        constructor.builder().setAccess(r.accessPublic()).addMethodModifier(r.methodModifierPublic())
                .setReturnType(r.parameterizedTypeReturnTypeOfConstructor())
                .setMethodBody(r.newBlockBuilder().addStatement(assign(r, x, self, r.newVariableExpression(px))).build())
                .commitParameters().commit();
        point.builder().addConstructor(constructor);
        MethodInfo copy = r.newCopyConstructor(point);
        point.builder().addConstructor(copy);

        // void Shift() { this.x = this.x + 1; }: a field assigned outside the constructors, no readonly struct
        MethodInfo shift = r.newMethod(point, "Shift", r.methodTypeMethod());
        shift.builder().setReturnType(r.voidParameterizedType()).setAccess(r.accessPublic())
                .addMethodModifier(r.methodModifierPublic())
                .setMethodBody(r.newBlockBuilder().addStatement(assign(r, x, self, r.newBinaryOperatorBuilder()
                        .setOperator(r.plusOperatorInt()).setLhs(r.newVariableExpression(r.newFieldReference(x, self, intType)))
                        .setRhs(r.newInt(1)).setPrecedence(r.precedenceAdditive()).setParameterizedType(intType)
                        .build())).build()).commitParameters().commit();
        // static Point Copy(Point p) { return new Point(p); }: the copy C# makes of p
        MethodInfo copyOf = r.newMethod(point, "Copy", r.methodTypeStaticMethod());
        ParameterInfo p = copyOf.builder().addParameter("p", pt);
        p.builder().commit();
        copyOf.builder().setReturnType(pt).setAccess(r.accessPublic()).addMethodModifier(r.methodModifierPublic())
                .addMethodModifier(r.methodModifierStatic())
                .setMethodBody(r.newBlockBuilder().addStatement(r.newReturnBuilder().setExpression(
                        r.newConstructorCallBuilder().setConstructor(copy).setConcreteReturnType(pt).setDiamond(r.diamondNo())
                                .setParameterExpressions(List.of(r.newVariableExpression(p))).build()).build()).build())
                .commitParameters().commit();
        point.builder().addMethod(shift).addMethod(copyOf).commit();
        cu.setTypes(List.of(point));

        String csharp = translate("point", List.of(point));
        contains(csharp, "public struct Point {");
        contains(csharp, "public static Point Copy(Point p) => p;");
        assertFalse(csharp.contains("readonly"), csharp);
        assertFalse(csharp.contains("Point other"), "no copy constructor:\n" + csharp);
    }

    /** A stack-only value type, C#'s ref struct ({@link TypeInfo#isStackOnly()}): readonly before ref, as C# has it. */
    @Test
    public void refStruct() {
        Runtime r = javaInspector.runtime();
        CompilationUnit cu = r.newCompilationUnitBuilder().setPackageName("com.example")
                .setSourceSet(new SourceSetImpl.Builder().setName("refstruct").setUri(URI.create("file:/")).build())
                .setURI(URI.create("file:/com/example/Cursor.cs")).build();
        TypeInfo cursor = r.newTypeInfo(cu, "Cursor");
        cursor.builder().setTypeNature(r.typeNatureValueClass()).setZeroInstance(true).setStackOnly(true)
                .setParentClass(r.objectParameterizedType()).setAccess(r.accessPublic())
                .addTypeModifier(r.typeModifierPublic());
        ParameterizedType intType = r.intParameterizedType();
        FieldInfo position = r.newFieldInfo("position", false, intType, cursor);
        position.builder().addFieldModifier(r.fieldModifierPublic()).addFieldModifier(r.fieldModifierFinal())
                .setAccess(r.accessPublic()).setInitializer(r.newEmptyExpression()).commit();
        cursor.builder().addField(position);
        MethodInfo constructor = r.newConstructor(cursor);
        ParameterInfo p = constructor.builder().addParameter("position", intType);
        p.builder().commit();
        constructor.builder().setAccess(r.accessPublic()).addMethodModifier(r.methodModifierPublic())
                .setReturnType(r.parameterizedTypeReturnTypeOfConstructor())
                .setMethodBody(r.newBlockBuilder().addStatement(assign(r, position,
                        r.newVariableExpression(r.newThis(cursor.asSimpleParameterizedType())), r.newVariableExpression(p)))
                        .build())
                .commitParameters().commit();
        cursor.builder().addConstructor(constructor).commit();
        cu.setTypes(List.of(cursor));

        String csharp = translate("cursor", List.of(cursor));
        contains(csharp, "public readonly ref struct Cursor {");
    }

    private static Statement assign(Runtime r, FieldInfo f, Expression scope, Expression value) {
        return r.newExpressionAsStatementBuilder().setExpression(r.newAssignmentBuilder()
                .setTarget(r.newVariableExpression(r.newFieldReference(f, scope, f.type()))).setValue(value).build())
                .build();
    }
}
