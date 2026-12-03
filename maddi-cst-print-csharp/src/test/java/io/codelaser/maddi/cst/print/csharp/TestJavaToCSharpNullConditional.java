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
import io.codelaser.maddi.cst.api.element.DetailedSources;
import io.codelaser.maddi.cst.api.element.Source;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * A front end's a?.b and a ?? b, lowered to conditionals that carry their source form ({@link DetailedSources#NULL_SAFE},
 * {@link DetailedSources#NULL_COALESCING}): printed as C# writes them, which a struct member needs (C# types
 * {@code a?.b} as its Nullable, which the lowering's {@code a == null ? null : a.b} cannot be).
 */
public class TestJavaToCSharpNullConditional extends CommonJavaToCSharp {

    private Runtime r;

    @Test
    public void nullConditional() {
        r = javaInspector.runtime();
        CompilationUnit cu = r.newCompilationUnitBuilder().setPackageName("com.example")
                .setSourceSet(new SourceSetImpl.Builder().setName("nullc").setUri(URI.create("file:/")).build())
                .setURI(URI.create("file:/com/example/Node.cs")).build();
        TypeInfo node = r.newTypeInfo(cu, "Node");
        node.builder().setTypeNature(r.typeNatureClass()).setParentClass(r.objectParameterizedType())
                .setAccess(r.accessPublic()).addTypeModifier(r.typeModifierPublic());
        ParameterizedType nodeType = node.asSimpleParameterizedType();
        FieldInfo next = r.newFieldInfo("next", false, nodeType, node);
        next.builder().addFieldModifier(r.fieldModifierPublic()).setAccess(r.accessPublic())
                .setInitializer(r.newEmptyExpression()).commit();
        node.builder().addField(next);

        // static Node Next(Node n) => n?.next;
        MethodInfo nextOf = r.newMethod(node, "Next", r.methodTypeStaticMethod());
        ParameterInfo n = nextOf.builder().addParameter("n", nodeType);
        n.builder().commit();
        Expression safe = marked(DetailedSources.NULL_SAFE, isNull(read(n)), r.nullConstant(),
                r.newVariableExpression(r.newFieldReference(next, read(n), nodeType)));
        body(nextOf, nodeType, safe);
        // static Node Or(Node a, Node b) => a ?? b;
        MethodInfo or = r.newMethod(node, "Or", r.methodTypeStaticMethod());
        ParameterInfo a = or.builder().addParameter("a", nodeType);
        a.builder().commit();
        ParameterInfo b = or.builder().addParameter("b", nodeType);
        b.builder().commit();
        body(or, nodeType, marked(DetailedSources.NULL_COALESCING, isNull(read(a)), read(b), read(a)));
        // static int Twice(int x) => x; static int Count(Integer c) => Twice(c ?? 3);
        // an argument the conditional converts: as written all the same
        MethodInfo twice = r.newMethod(node, "Twice", r.methodTypeStaticMethod());
        ParameterInfo x = twice.builder().addParameter("x", r.intParameterizedType());
        x.builder().commit();
        body(twice, r.intParameterizedType(), read(x));
        MethodInfo count = r.newMethod(node, "Count", r.methodTypeStaticMethod());
        ParameterInfo c = count.builder().addParameter("c", r.integerTypeInfo().asSimpleParameterizedType());
        c.builder().commit();
        Expression coalesced = marked(DetailedSources.NULL_COALESCING, isNull(read(c)), r.newInt(3), read(c));
        body(count, r.intParameterizedType(), r.newMethodCallBuilder()
                .setObject(r.newTypeExpression(nodeType, r.diamondNo())).setObjectIsImplicit(true).setMethodInfo(twice)
                .setParameterExpressions(List.of(coalesced)).setConcreteReturnType(r.intParameterizedType()).build());
        node.builder().addMethod(nextOf).addMethod(or).addMethod(twice).addMethod(count).commit();
        cu.setTypes(List.of(node));

        String csharp = translate("node", List.of(node));
        contains(csharp, "public static Node Next(Node n) => n?.next;");
        contains(csharp, "public static Node Or(Node a, Node b) => a ?? b;");
        contains(csharp, "public static int Count(int? c) => Twice(c ?? 3);");
    }

    private Expression read(ParameterInfo p) {
        return r.newVariableExpression(p);
    }

    private Expression isNull(Expression e) {
        return r.newBinaryOperatorBuilder().setOperator(r.equalsOperatorObject()).setLhs(e).setRhs(r.nullConstant())
                .setPrecedence(r.precedenceEquality()).setParameterizedType(r.booleanParameterizedType()).build();
    }

    private Expression marked(Object form, Expression condition, Expression ifTrue, Expression ifFalse) {
        Source at = r.noSource();
        return r.newInlineConditionalBuilder()
                .setSource(at.withDetailedSources(r.newDetailedSourcesBuilder().put(form, at).build()))
                .setCondition(condition).setIfTrue(ifTrue).setIfFalse(ifFalse).build(r);
    }

    private void body(MethodInfo m, ParameterizedType returnType, Expression returned) {
        m.builder().setReturnType(returnType).setAccess(r.accessPublic()).addMethodModifier(r.methodModifierPublic())
                .addMethodModifier(r.methodModifierStatic())
                .setMethodBody(r.newBlockBuilder().addStatement(r.newReturnBuilder().setExpression(returned).build())
                        .build()).commitParameters().commit();
    }
}
