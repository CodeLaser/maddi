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
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * The unsigned integers (maddi#239), which only a C# front end creates: C#'s byte, ushort, uint, ulong; a type argument
 * and a nullable use are their boxes, as an Integer is int's; an unsigned literal is the constant's bits cast to it.
 */
public class TestJavaToCSharpUnsigned extends CommonJavaToCSharp {

    @Test
    public void unsigned() {
        Runtime r = javaInspector.runtime();
        CompilationUnit cu = r.newCompilationUnitBuilder().setPackageName("com.example")
                .setSourceSet(new SourceSetImpl.Builder().setName("unsigned").setUri(URI.create("file:/")).build())
                .setURI(URI.create("file:/com/example/Bits.cs")).build();
        TypeInfo bits = r.newTypeInfo(cu, "Bits");
        bits.builder().setTypeNature(r.typeNatureClass()).setParentClass(r.objectParameterizedType())
                .setAccess(r.accessPublic()).addTypeModifier(r.typeModifierPublic());
        ParameterizedType uint = r.unsignedIntTypeInfo().asSimpleParameterizedType();
        ParameterizedType ubyte = r.unsignedByteTypeInfo().asSimpleParameterizedType();
        ParameterizedType ulong = r.unsignedLongTypeInfo().asSimpleParameterizedType();
        // public uint mask = 1u << 31, as its bits: 2147483648u
        FieldInfo mask = r.newFieldInfo("mask", false, uint, bits);
        mask.builder().addFieldModifier(r.fieldModifierPublic()).setAccess(r.accessPublic())
                .setInitializer(r.newCastBuilder().setSource(r.noSource()).setExpression(r.newInt(Integer.MIN_VALUE)).setParameterizedType(uint)
                        .build()).commit();
        // public ulong high = 0x8000000000000000ul
        FieldInfo high = r.newFieldInfo("high", false, ulong, bits);
        high.builder().addFieldModifier(r.fieldModifierPublic()).setAccess(r.accessPublic())
                .setInitializer(r.newCastBuilder().setSource(r.noSource()).setExpression(r.newLong(Long.MIN_VALUE)).setParameterizedType(ulong)
                        .build()).commit();
        // public byte[] data; public uint? maybe;
        FieldInfo data = r.newFieldInfo("data", false, ubyte.copyWithArrays(1), bits);
        data.builder().addFieldModifier(r.fieldModifierPublic()).setAccess(r.accessPublic())
                .setInitializer(r.newEmptyExpression()).commit();
        FieldInfo maybe = r.newFieldInfo("maybe", false, r.boxed(r.unsignedIntTypeInfo()).asSimpleParameterizedType(), bits);
        maybe.builder().addFieldModifier(r.fieldModifierPublic()).setAccess(r.accessPublic())
                .setInitializer(r.newEmptyExpression()).commit();
        bits.builder().addField(mask).addField(high).addField(data).addField(maybe);
        // public static uint Or(uint a, uint b) => a | b;
        MethodInfo or = r.newMethod(bits, "Or", r.methodTypeStaticMethod());
        ParameterInfo a = or.builder().addParameter("a", uint);
        a.builder().commit();
        ParameterInfo b = or.builder().addParameter("b", uint);
        b.builder().commit();
        Expression aOrB = r.newBinaryOperatorBuilder().setOperator(r.orOperatorInt()).setLhs(r.newVariableExpression(a))
                .setRhs(r.newVariableExpression(b)).setPrecedence(r.precedenceBitwiseOr()).setParameterizedType(uint).build();
        or.builder().setReturnType(uint).setAccess(r.accessPublic()).addMethodModifier(r.methodModifierPublic())
                .addMethodModifier(r.methodModifierStatic())
                .setMethodBody(r.newBlockBuilder().addStatement(r.newReturnBuilder().setExpression(aOrB).build()).build())
                .commitParameters().commit();
        bits.builder().addMethod(or).commit();
        cu.setTypes(List.of(bits));

        String csharp = translate("bits", List.of(bits));
        contains(csharp, "public readonly uint mask = 2147483648u;");
        contains(csharp, "public readonly ulong high = 9223372036854775808ul;");
        contains(csharp, "public byte[] data;");
        contains(csharp, "public uint? maybe;");
        contains(csharp, "public static uint Or(uint a, uint b) => a | b;");
    }
}
