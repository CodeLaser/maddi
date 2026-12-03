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
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.OverloadedOperator;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.statement.Statement;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * Methods that declare an operator ({@link OverloadedOperator}, maddi#239), which a C# front end builds and Java
 * cannot write: the CST is built by hand. They print as C#'s operator declarations, and calls of them as the
 * operators, enclosed where they are operands; {@code ++} is declared, and stays uncalled.
 */
public class TestJavaToCSharpOperators extends CommonJavaToCSharp {

    private Runtime r;
    private TypeInfo money;

    @Test
    public void declared() {
        r = javaInspector.runtime();
        CompilationUnit cu = r.newCompilationUnitBuilder().setPackageName("com.example")
                .setSourceSet(new SourceSetImpl.Builder().setName("operators").setUri(URI.create("file:/")).build())
                .setURI(URI.create("file:/com/example/Money.cs")).build();
        money = r.newTypeInfo(cu, "Money");
        money.builder().setTypeNature(r.typeNatureClass()).setParentClass(r.objectParameterizedType())
                .setAccess(r.accessPublic());
        ParameterizedType m = money.asSimpleParameterizedType();
        ParameterizedType dbl = r.doubleParameterizedType();

        FieldInfo amount = r.newFieldInfo("amount", false, dbl, money);
        amount.builder().addFieldModifier(r.fieldModifierPrivate()).setAccess(r.accessPrivate())
                .setInitializer(r.newEmptyExpression()).commit();
        money.builder().addField(amount);

        MethodInfo plus = method("op_Addition", OverloadedOperator.PLUS, m, List.of(m, m), ps -> returns(read(ps.getFirst())));
        MethodInfo times = method("op_Multiply", OverloadedOperator.MULTIPLY, m, List.of(m, m), ps -> returns(read(ps.get(1))));
        MethodInfo negate = method("op_UnaryNegation", OverloadedOperator.NEGATE, m, List.of(m),
                ps -> returns(read(ps.getFirst())));
        method("op_Increment", OverloadedOperator.INCREMENT, m, List.of(m), ps -> returns(read(ps.getFirst())));
        MethodInfo toDouble = method("op_Implicit", OverloadedOperator.IMPLICIT_CONVERSION, dbl, List.of(m),
                ps -> returns(r.newVariableExpression(r.newFieldReference(amount, read(ps.getFirst()), dbl))));
        // static double Use(Money a, Money b, Money c) { return (double) ((a + b) * -c); }
        method("Use", null, dbl, List.of(m, m, m), ps -> returns(call(toDouble,
                call(times, call(plus, read(ps.get(0)), read(ps.get(1))), call(negate, read(ps.get(2)))))));
        money.builder().commit();
        cu.setTypes(List.of(money));

        String csharp = translate("money", List.of(money));
        contains(csharp, "public static Money operator +(Money a, Money b) => a;");
        contains(csharp, "public static Money operator *(Money a, Money b) => b;");
        contains(csharp, "public static Money operator -(Money a) => a;");
        contains(csharp, "public static Money operator ++(Money a) => a;");
        contains(csharp, "public static implicit operator double(Money a) => a.amount;");
        contains(csharp, "public static double Use(Money a, Money b, Money c) => (double) ((a + b) * (-c));");
        assertFalse(csharp.contains("op_"), csharp);
    }

    private static final List<String> NAMES = List.of("a", "b", "c");

    private MethodInfo method(String name, OverloadedOperator op, ParameterizedType returnType,
                              List<ParameterizedType> parameterTypes, Function<List<ParameterInfo>, List<Statement>> body) {
        MethodInfo method = r.newMethod(money, name, r.methodTypeStaticMethod());
        MethodInfo.Builder b = method.builder();
        List<ParameterInfo> ps = new ArrayList<>();
        for (int i = 0; i < parameterTypes.size(); i++) {
            ParameterInfo p = b.addParameter(NAMES.get(i), parameterTypes.get(i));
            p.builder().commit();
            ps.add(p);
        }
        var block = r.newBlockBuilder();
        body.apply(ps).forEach(block::addStatement);
        b.setReturnType(returnType).setAccess(r.accessPublic()).addMethodModifier(r.methodModifierPublic())
                .addMethodModifier(r.methodModifierStatic()).setOverloadedOperator(op)
                .setMethodBody(block.build()).commitParameters().commit();
        money.builder().addMethod(method);
        return method;
    }

    private Expression read(ParameterInfo p) {
        return r.newVariableExpression(p);
    }

    private List<Statement> returns(Expression e) {
        return List.of(r.newReturnBuilder().setExpression(e).build());
    }

    private Expression call(MethodInfo method, Expression... args) {
        return r.newMethodCallBuilder().setObject(r.newTypeExpression(money.asSimpleParameterizedType(), r.diamondNo()))
                .setObjectIsImplicit(true).setMethodInfo(method).setParameterExpressions(List.of(args))
                .setConcreteReturnType(method.returnType()).build();
    }
}
