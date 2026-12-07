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
package io.codelaser.maddi.cst.impl.info;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.expression.AddressOf;
import io.codelaser.maddi.cst.api.expression.Assignment;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.InfoMap;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.statement.ExpressionAsStatement;
import io.codelaser.maddi.cst.api.statement.FixedStatement;
import io.codelaser.maddi.cst.api.statement.LocalVariableCreation;
import io.codelaser.maddi.cst.api.statement.Statement;
import io.codelaser.maddi.cst.api.translate.TranslationMap;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.DependentVariable;
import io.codelaser.maddi.cst.api.variable.LocalVariable;
import io.codelaser.maddi.cst.impl.runtime.RuntimeImpl;

/**
 * What the CST needs to represent C#'s unsafe code and inline arrays (CodeLaser/maddi#239): a pointer type, the
 * address of a variable, an element of a pointer, a fixed statement, an element of an inline array; each survives a
 * rewire and a translation.
 */
public class TestUnsafeCode {

    private final Runtime runtime = new RuntimeImpl();

    /*
     [InlineArray(4)] struct S { int e0; }
     class C {
         static void m(int[] a) {
             int x = 1;
             int* p = &x;
             p[0] = 2;                        // *p = 2
             fixed (int* q = &a[0]) { q[1] = 3; }
             S s;
             s[2] = 5;
         }
     }
     */
    private TypeInfo build() {
        CompilationUnit cu = runtime.newCompilationUnitBuilder().setPackageName("com.foo").build();
        ParameterizedType intType = runtime.intParameterizedType();
        ParameterizedType intPointer = intType.withPointers(1);

        TypeInfo s = runtime.newTypeInfo(cu, "S");
        FieldInfo e0 = runtime.newFieldInfo("e0", false, intType, s);
        e0.builder().setAccess(runtime.accessPrivate()).setInitializer(runtime.newEmptyExpression()).commit();
        s.builder().setTypeNature(runtime.typeNatureValueClass()).setZeroInstance(true).setInlineArrayLength(4)
                .setParentClass(runtime.objectParameterizedType()).setAccess(runtime.accessPublic())
                .addField(e0).commit();

        TypeInfo c = runtime.newTypeInfo(cu, "C");
        c.builder().setTypeNature(runtime.typeNatureClass()).setParentClass(runtime.objectParameterizedType())
                .setAccess(runtime.accessPublic());
        MethodInfo m = runtime.newMethod(c, "m", runtime.methodTypeStaticMethod());
        ParameterInfo a = m.builder().addParameter("a", intType.copyWithOneMoreArray());
        a.builder().commit();

        LocalVariable x = runtime.newLocalVariable("x", intType, runtime.newInt(1));
        AddressOf addressOfX = runtime.newAddressOfBuilder().setExpression(runtime.newVariableExpression(x))
                .setParameterizedType(intPointer).build();
        LocalVariable p = runtime.newLocalVariable("p", intPointer, addressOfX);
        DependentVariable p0 = runtime.newDependentVariable(runtime.newVariableExpression(p), runtime.newInt(0));
        Assignment throughP = runtime.newAssignment(runtime.newVariableExpression(p0), runtime.newInt(2));

        DependentVariable a0 = runtime.newDependentVariable(runtime.newVariableExpression(a), runtime.newInt(0));
        AddressOf addressOfA0 = runtime.newAddressOfBuilder().setExpression(runtime.newVariableExpression(a0))
                .setParameterizedType(intPointer).build();
        LocalVariable q = runtime.newLocalVariable("q", intPointer, addressOfA0);
        DependentVariable q1 = runtime.newDependentVariable(runtime.newVariableExpression(q), runtime.newInt(1));
        FixedStatement fixed = runtime.newFixedBuilder()
                .setDeclaration(runtime.newLocalVariableCreation(q))
                .setBlock(runtime.newBlockBuilder().addStatement(runtime.newExpressionAsStatement(
                        runtime.newAssignment(runtime.newVariableExpression(q1), runtime.newInt(3)))).build())
                .build();

        LocalVariable sv = runtime.newLocalVariable("s", s.asSimpleParameterizedType(), runtime.newEmptyExpression());
        // its element type from S's field
        DependentVariable s2 = runtime.newDependentVariable(runtime.newVariableExpression(sv), runtime.newInt(2));
        m.builder().setReturnType(runtime.voidParameterizedType()).setAccess(runtime.accessPublic())
                .setMethodBody(runtime.newBlockBuilder()
                        .addStatement(runtime.newLocalVariableCreation(x))
                        .addStatement(runtime.newLocalVariableCreation(p))
                        .addStatement(runtime.newExpressionAsStatement(throughP))
                        .addStatement(fixed)
                        .addStatement(runtime.newLocalVariableCreation(sv))
                        .addStatement(runtime.newExpressionAsStatement(
                                runtime.newAssignment(runtime.newVariableExpression(s2), runtime.newInt(5))))
                        .build())
                .commitParameters().commit();
        c.builder().addMethod(m).commit();
        cu.setTypes(List.of(s, c));
        return c;
    }

    private static DependentVariable target(Statement statement) {
        Assignment assignment = assertInstanceOf(Assignment.class,
                assertInstanceOf(ExpressionAsStatement.class, statement).expression());
        return assertInstanceOf(DependentVariable.class, assignment.variableTarget());
    }

    private static void check(MethodInfo m, String element) {
        List<Statement> statements = m.methodBody().statements();
        LocalVariable p = assertInstanceOf(LocalVariableCreation.class, statements.get(1)).localVariable();
        assertEquals(element + "*", p.parameterizedType().fullyQualifiedName());
        AddressOf addressOf = assertInstanceOf(AddressOf.class, p.assignmentExpression());
        LocalVariable x = assertInstanceOf(LocalVariableCreation.class, statements.get(0)).localVariable();
        assertEquals(x, ((VariableExpression) addressOf.expression()).variable());
        assertEquals(element + "*", addressOf.parameterizedType().fullyQualifiedName());

        DependentVariable throughP = target(statements.get(2));
        assertEquals(p, throughP.arrayVariable());
        assertEquals(element, throughP.parameterizedType().fullyQualifiedName());

        FixedStatement fixed = assertInstanceOf(FixedStatement.class, statements.get(3));
        LocalVariable q = fixed.declaration().localVariable();
        assertEquals(element + "*", q.parameterizedType().fullyQualifiedName());
        assertInstanceOf(AddressOf.class, q.assignmentExpression());
        assertEquals(q, target(fixed.block().statements().getFirst()).arrayVariable());

        LocalVariable s = assertInstanceOf(LocalVariableCreation.class, statements.get(4)).localVariable();
        assertEquals(4, s.parameterizedType().typeInfo().inlineArrayLength());
        assertTrue(s.parameterizedType().typeInfo().typeNature().isValue());
        DependentVariable s2 = target(statements.get(5));
        assertEquals(s, s2.arrayVariable());
        // S's own element, int, which no translation here changes
        assertEquals("int", s2.parameterizedType().fullyQualifiedName());
    }

    @Test
    public void built() {
        MethodInfo m = build().findUniqueMethod("m", 1);
        check(m, "int");
        List<Statement> statements = m.methodBody().statements();
        assertEquals("int* p=&x;", print(statements.get(1)));
        assertEquals("p[0]=2;", print(statements.get(2)));
        assertEquals("fixed(int* q=&a[0]){q[1]=3;}", print(statements.get(3)));
        assertEquals("s[2]=5;", print(statements.get(5)));
    }

    private String print(Statement statement) {
        return statement.print(runtime.qualificationQualifyFromPrimaryType()).toString();
    }

    @Test
    public void rewired() {
        TypeInfo c = build();
        TypeInfo s = c.compilationUnit().types().getFirst();
        InfoMap infoMap = runtime.newInfoMap(Set.of(s, c));
        infoMap.rewireAll();
        MethodInfo m = infoMap.typeInfo(c).findUniqueMethod("m", 1);
        assertNotSame(c.findUniqueMethod("m", 1), m);
        check(m, "int");
        assertEquals(4, infoMap.typeInfo(s).inlineArrayLength());
    }

    @Test
    public void translated() {
        TypeInfo c = build();
        // int -> long and int* -> long*, as int[] is a type of its own: the pointers' types, their elements' and
        // the inline array's element
        TranslationMap tm = runtime.newTranslationMapBuilder()
                .put(runtime.intParameterizedType(), runtime.longParameterizedType())
                .put(runtime.intParameterizedType().withPointers(1), runtime.longParameterizedType().withPointers(1))
                .build();
        MethodInfo m = c.findUniqueMethod("m", 1).translate(tm).getFirst();
        check(m, "long");
    }
}
