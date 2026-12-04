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
import io.codelaser.maddi.cst.api.info.TypeParameter;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.statement.Statement;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * Parameters passed by reference ({@link ParameterInfo.Passing}, maddi#239), which a C# front end builds and Java
 * cannot write: the CST is built by hand. {@code ref}, {@code out} and {@code in} on the parameters; at a call,
 * {@code ref x} and {@code out x}, and an {@code in} argument as it is.
 */
public class TestJavaToCSharpPassing extends CommonJavaToCSharp {

    private Runtime r;
    private TypeInfo counter;

    @Test
    public void passing() {
        r = javaInspector.runtime();
        CompilationUnit cu = r.newCompilationUnitBuilder().setPackageName("com.example")
                .setSourceSet(new SourceSetImpl.Builder().setName("passing").setUri(URI.create("file:/")).build())
                .setURI(URI.create("file:/com/example/Counter.cs")).build();
        counter = r.newTypeInfo(cu, "Counter");
        counter.builder().setTypeNature(r.typeNatureClass()).setParentClass(r.objectParameterizedType())
                .setAccess(r.accessPublic()).addTypeModifier(r.typeModifierPublic());
        ParameterizedType intType = r.intParameterizedType();
        FieldInfo count = r.newFieldInfo("count", false, intType, counter);
        count.builder().addFieldModifier(r.fieldModifierPrivate()).setAccess(r.accessPrivate())
                .setInitializer(r.newEmptyExpression()).commit();
        counter.builder().addField(count);

        // static void Inc(ref int a) { a = a + 1; }
        MethodInfo inc = method("Inc", true, ParameterInfo.Passing.REF, r.voidParameterizedType(),
                a -> assign(r.newVariableExpression(a), r.newBinaryOperatorBuilder().setOperator(r.plusOperatorInt())
                        .setLhs(r.newVariableExpression(a)).setRhs(r.newInt(1)).setPrecedence(r.precedenceAdditive())
                        .setParameterizedType(intType).build()));
        // static void Set(out int a) { a = 1; }
        MethodInfo set = method("Set", true, ParameterInfo.Passing.OUT, r.voidParameterizedType(),
                a -> assign(r.newVariableExpression(a), r.newInt(1)));
        // static int Read(in int a) { return a; }
        MethodInfo read = method("Read", true, ParameterInfo.Passing.IN, intType,
                a -> r.newReturnBuilder().setExpression(r.newVariableExpression(a)).build());
        // void Use() { Inc(ref count); Set(out count); Read(count); }
        MethodInfo use = r.newMethod(counter, "Use", r.methodTypeMethod());
        use.builder().setReturnType(r.voidParameterizedType()).setAccess(r.accessPublic())
                .addMethodModifier(r.methodModifierPublic())
                .setMethodBody(r.newBlockBuilder()
                        .addStatement(call(inc, count)).addStatement(call(set, count)).addStatement(call(read, count))
                        .build()).commitParameters().commit();
        counter.builder().addMethod(use).commit();
        cu.setTypes(List.of(counter));

        String csharp = translate("counter", List.of(counter));
        contains(csharp, "public static void Inc(ref int a) { a = a + 1; }");
        contains(csharp, "public static void Set(out int a) { a = 1; }");
        contains(csharp, "public static int Read(in int a) => a;");
        contains(csharp, "Inc(ref count);");
        contains(csharp, "Set(out count);");
        contains(csharp, "Read(count);");
    }

    /**
     * A delegate's ref parameter, {@code delegate void Step(ref int a)}; a type parameter's {@code class} and
     * {@code new()} constraints ({@link TypeParameter.Constraint}).
     */
    @Test
    public void delegateAndConstraints() {
        r = javaInspector.runtime();
        CompilationUnit cu = r.newCompilationUnitBuilder().setPackageName("com.example")
                .setSourceSet(new SourceSetImpl.Builder().setName("passing2").setUri(URI.create("file:/")).build())
                .setURI(URI.create("file:/com/example/Counter.cs")).build();
        TypeInfo step = r.newTypeInfo(cu, "Step");
        step.builder().setTypeNature(r.typeNatureInterface()).setParentClass(r.objectParameterizedType())
                .setAccess(r.accessPublic()).addTypeModifier(r.typeModifierPublic());
        MethodInfo run = r.newMethod(step, "Run", r.methodTypeAbstractMethod());
        run.builder().addParameter("a", r.intParameterizedType()).builder().setPassing(ParameterInfo.Passing.REF).commit();
        run.builder().setReturnType(r.voidParameterizedType()).setAccess(r.accessPublic())
                .addMethodModifier(r.methodModifierPublic()).addMethodModifier(r.methodModifierAbstract())
                .setMethodBody(r.emptyBlock()).commitParameters().commit();
        step.builder().addMethod(run).commit();

        counter = r.newTypeInfo(cu, "Counter");
        counter.builder().setTypeNature(r.typeNatureClass()).setParentClass(r.objectParameterizedType())
                .setAccess(r.accessPublic()).addTypeModifier(r.typeModifierPublic());
        // static T Make<T>() where T : class, new() => null;
        MethodInfo make = r.newMethod(counter, "Make", r.methodTypeStaticMethod());
        TypeParameter t = r.newTypeParameter(0, "T", make);
        t.builder().setTypeBounds(List.of()).addConstraint(TypeParameter.Constraint.REFERENCE_TYPE)
                .addConstraint(TypeParameter.Constraint.CONSTRUCTOR).commit();
        make.builder().addTypeParameter(t).setReturnType(t.asSimpleParameterizedType()).setAccess(r.accessPublic())
                .addMethodModifier(r.methodModifierPublic()).addMethodModifier(r.methodModifierStatic())
                .setMethodBody(r.newBlockBuilder().addStatement(r.newReturnBuilder().setExpression(r.nullConstant()).build())
                        .build()).commitParameters().commit();
        counter.builder().addMethod(make).commit();
        cu.setTypes(List.of(step, counter));

        String csharp = translate("delegateAndConstraints", List.of(step, counter));
        contains(csharp, "public delegate void Step(ref int a);");
        contains(csharp, "where T : class, new()");
    }

    /**
     * A method that returns a location ({@link MethodInfo#returnPassing()}): {@code ref int At(int[] a, int i) =>
     * ref a[i];}, and its call passed on by reference, {@code Inc(ref At(a, 0))}.
     */
    @Test
    public void refReturn() {
        r = javaInspector.runtime();
        CompilationUnit cu = r.newCompilationUnitBuilder().setPackageName("com.example")
                .setSourceSet(new SourceSetImpl.Builder().setName("passing3").setUri(URI.create("file:/")).build())
                .setURI(URI.create("file:/com/example/Counter.cs")).build();
        counter = r.newTypeInfo(cu, "Counter");
        counter.builder().setTypeNature(r.typeNatureClass()).setParentClass(r.objectParameterizedType())
                .setAccess(r.accessPublic()).addTypeModifier(r.typeModifierPublic());
        ParameterizedType intType = r.intParameterizedType();
        ParameterizedType ints = intType.copyWithArrays(1);
        MethodInfo inc = method("Inc", true, ParameterInfo.Passing.REF, r.voidParameterizedType(),
                a -> assign(r.newVariableExpression(a), r.newBinaryOperatorBuilder().setOperator(r.plusOperatorInt())
                        .setLhs(r.newVariableExpression(a)).setRhs(r.newInt(1)).setPrecedence(r.precedenceAdditive())
                        .setParameterizedType(intType).build()));
        // static ref int At(int[] a, int i) => ref a[i];
        MethodInfo at = r.newMethod(counter, "At", r.methodTypeStaticMethod());
        ParameterInfo a = at.builder().addParameter("a", ints);
        a.builder().commit();
        ParameterInfo i = at.builder().addParameter("i", intType);
        i.builder().commit();
        at.builder().setReturnType(intType).setReturnPassing(ParameterInfo.Passing.REF).setAccess(r.accessPublic())
                .addMethodModifier(r.methodModifierPublic()).addMethodModifier(r.methodModifierStatic())
                .setMethodBody(r.newBlockBuilder().addStatement(r.newReturnBuilder().setExpression(
                        r.newVariableExpression(r.newDependentVariable(r.newVariableExpression(a),
                                r.newVariableExpression(i)))).build()).build())
                .commitParameters().commit();
        // static void Use(int[] b) { Inc(ref At(b, 0)); }
        MethodInfo use = r.newMethod(counter, "Use", r.methodTypeStaticMethod());
        ParameterInfo b = use.builder().addParameter("b", ints);
        b.builder().commit();
        Expression atCall = r.newMethodCallBuilder().setObject(r.newTypeExpression(counter.asSimpleParameterizedType(),
                        r.diamondNo())).setObjectIsImplicit(true).setMethodInfo(at)
                .setParameterExpressions(List.of(r.newVariableExpression(b), r.newInt(0))).setConcreteReturnType(intType)
                .build();
        use.builder().setReturnType(r.voidParameterizedType()).setAccess(r.accessPublic())
                .addMethodModifier(r.methodModifierPublic()).addMethodModifier(r.methodModifierStatic())
                .setMethodBody(r.newBlockBuilder().addStatement(r.newExpressionAsStatementBuilder()
                        .setExpression(r.newMethodCallBuilder()
                                .setObject(r.newTypeExpression(counter.asSimpleParameterizedType(), r.diamondNo()))
                                .setObjectIsImplicit(true).setMethodInfo(inc).setParameterExpressions(List.of(atCall))
                                .setConcreteReturnType(inc.returnType()).build()).build()).build())
                .commitParameters().commit();
        counter.builder().addMethod(at).addMethod(use).commit();
        cu.setTypes(List.of(counter));

        String csharp = translate("refReturn", List.of(counter));
        contains(csharp, "public static ref int At(int[] a, int i) => ref a[i];");
        contains(csharp, "Inc(ref At(b, 0));");
    }

    private MethodInfo method(String name, boolean isStatic, ParameterInfo.Passing passing, ParameterizedType returnType,
                              java.util.function.Function<ParameterInfo, Statement> body) {
        MethodInfo m = r.newMethod(counter, name, r.methodTypeStaticMethod());
        ParameterInfo a = m.builder().addParameter("a", r.intParameterizedType());
        a.builder().setPassing(passing).commit();
        m.builder().setReturnType(returnType).setAccess(r.accessPublic()).addMethodModifier(r.methodModifierPublic())
                .addMethodModifier(r.methodModifierStatic())
                .setMethodBody(r.newBlockBuilder().addStatement(body.apply(a)).build()).commitParameters().commit();
        counter.builder().addMethod(m);
        return m;
    }

    private Statement assign(Expression target, Expression value) {
        return r.newExpressionAsStatementBuilder().setExpression(r.newAssignmentBuilder()
                .setTarget((io.codelaser.maddi.cst.api.expression.VariableExpression) target).setValue(value).build()).build();
    }

    private Statement call(MethodInfo m, FieldInfo argument) {
        return r.newExpressionAsStatementBuilder().setExpression(r.newMethodCallBuilder()
                .setObject(r.newTypeExpression(counter.asSimpleParameterizedType(), r.diamondNo()))
                .setObjectIsImplicit(true).setMethodInfo(m)
                .setParameterExpressions(List.of(r.newVariableExpression(r.newFieldReference(argument))))
                .setConcreteReturnType(m.returnType()).build()).build();
    }
}
