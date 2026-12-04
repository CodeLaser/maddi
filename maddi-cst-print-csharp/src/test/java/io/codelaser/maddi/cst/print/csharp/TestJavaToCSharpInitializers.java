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
import io.codelaser.maddi.cst.api.statement.Statement;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * A C# object initializer, new Box() { x = a, inner = { y = a + 1 } }, which a front end makes a call of a synthetic
 * constructor, as a record's canonical one (maddi#239): Box(int init0, int init1) { this(); this.x = init0;
 * this.inner.y = init1; }. Printed as C# writes it; the constructor itself is not.
 */
public class TestJavaToCSharpInitializers extends CommonJavaToCSharp {

    private Runtime r;

    @Test
    public void objectInitializer() {
        r = javaInspector.runtime();
        CompilationUnit cu = r.newCompilationUnitBuilder().setPackageName("com.example")
                .setSourceSet(new SourceSetImpl.Builder().setName("init").setUri(URI.create("file:/")).build())
                .setURI(URI.create("file:/com/example/Box.cs")).build();
        TypeInfo inner = r.newTypeInfo(cu, "Inner");
        inner.builder().setTypeNature(r.typeNatureClass()).setParentClass(r.objectParameterizedType())
                .setAccess(r.accessPublic()).addTypeModifier(r.typeModifierPublic());
        FieldInfo y = field(inner, "y", r.intParameterizedType(), r.newEmptyExpression());

        TypeInfo box = r.newTypeInfo(cu, "Box");
        box.builder().setTypeNature(r.typeNatureClass()).setParentClass(r.objectParameterizedType())
                .setAccess(r.accessPublic()).addTypeModifier(r.typeModifierPublic());
        ParameterizedType boxType = box.asSimpleParameterizedType();
        ParameterizedType innerType = inner.asSimpleParameterizedType();
        MethodInfo innerCtor = r.newConstructor(inner);
        innerCtor.builder().setAccess(r.accessPublic()).addMethodModifier(r.methodModifierPublic())
                .setReturnType(r.parameterizedTypeReturnTypeOfConstructor()).setMethodBody(r.emptyBlock())
                .commitParameters().commit();
        inner.builder().addField(y).addConstructor(innerCtor).commit();
        FieldInfo x = field(box, "x", r.intParameterizedType(), r.newEmptyExpression());
        FieldInfo in = field(box, "inner", innerType, r.newConstructorCallBuilder().setConstructor(innerCtor)
                .setConcreteReturnType(innerType).setDiamond(r.diamondNo()).setParameterExpressions(List.of())
                .setSource(r.noSource()).build());
        MethodInfo plain = r.newConstructor(box);
        plain.builder().setAccess(r.accessPublic()).addMethodModifier(r.methodModifierPublic())
                .setReturnType(r.parameterizedTypeReturnTypeOfConstructor()).setMethodBody(r.emptyBlock())
                .commitParameters().commit();

        // Box(int init0, int init1) { this(); this.x = init0; this.inner.y = init1; }
        MethodInfo initializer = r.newConstructor(box, r.methodTypeSyntheticConstructor());
        ParameterInfo init0 = initializer.builder().addParameter("init0", r.intParameterizedType());
        init0.builder().commit();
        ParameterInfo init1 = initializer.builder().addParameter("init1", r.intParameterizedType());
        init1.builder().commit();
        Expression self = r.newVariableExpression(r.newThis(boxType));
        Expression innerOfSelf = r.newVariableExpression(r.newFieldReference(in, self, innerType));
        initializer.builder().setSynthetic(true).setAccess(r.accessPublic()).addMethodModifier(r.methodModifierPublic())
                .setReturnType(r.parameterizedTypeReturnTypeOfConstructor())
                .setMethodBody(r.newBlockBuilder()
                        .addStatement(r.newExplicitConstructorInvocationBuilder().setIsSuper(false).setMethodInfo(plain)
                                .setParameterExpressions(List.of()).setSource(r.newParserSource("0", 0, 0, 0, 0)).build())
                        .addStatement(assign(r.newVariableExpression(r.newFieldReference(x, self, r.intParameterizedType())),
                                r.newVariableExpression(init0), "1"))
                        .addStatement(assign(r.newVariableExpression(r.newFieldReference(y, innerOfSelf, r.intParameterizedType())),
                                r.newVariableExpression(init1), "2"))
                        .build())
                .commitParameters().commit();

        // static Box Make(int a) => new Box() { x = a, inner = { y = a + 1 } };
        MethodInfo make = r.newMethod(box, "Make", r.methodTypeStaticMethod());
        ParameterInfo a = make.builder().addParameter("a", r.intParameterizedType());
        a.builder().commit();
        Expression plusOne = r.newBinaryOperatorBuilder().setOperator(r.plusOperatorInt())
                .setLhs(r.newVariableExpression(a)).setRhs(r.newInt(1)).setPrecedence(r.precedenceAdditive())
                .setParameterizedType(r.intParameterizedType()).build();
        Expression created = r.newConstructorCallBuilder().setConstructor(initializer).setConcreteReturnType(boxType)
                .setDiamond(r.diamondNo()).setParameterExpressions(List.of(r.newVariableExpression(a), plusOne))
                .setSource(r.noSource()).build();
        make.builder().setReturnType(boxType).setAccess(r.accessPublic()).addMethodModifier(r.methodModifierPublic())
                .addMethodModifier(r.methodModifierStatic())
                .setMethodBody(r.newBlockBuilder().addStatement(r.newReturnBuilder().setExpression(created).build()).build())
                .commitParameters().commit();
        box.builder().addField(x).addField(in).addConstructor(plain).addConstructor(initializer).addMethod(make).commit();
        cu.setTypes(List.of(inner, box));

        String csharp = translate("box", List.of(box, inner));
        contains(csharp, "public static Box Make(int a) => new Box() { x = a, inner = { y = a + 1 } };");
        org.junit.jupiter.api.Assertions.assertFalse(csharp.contains("init0"), csharp);
    }

    private FieldInfo field(TypeInfo owner, String name, ParameterizedType type, Expression initializer) {
        FieldInfo f = r.newFieldInfo(name, false, type, owner);
        f.builder().addFieldModifier(r.fieldModifierPublic()).setAccess(r.accessPublic()).setInitializer(initializer)
                .commit();
        return f;
    }

    private Statement assign(io.codelaser.maddi.cst.api.expression.VariableExpression target, Expression value,
                             String index) {
        return r.newExpressionAsStatementBuilder().setSource(r.newParserSource(index, 0, 0, 0, 0)).setExpression(r.newAssignmentBuilder()
                .setTarget(target).setValue(value).build()).build();
    }
}
