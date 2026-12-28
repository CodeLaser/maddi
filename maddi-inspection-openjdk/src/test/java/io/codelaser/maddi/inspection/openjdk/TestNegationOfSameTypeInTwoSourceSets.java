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
package io.codelaser.maddi.inspection.openjdk;

import static io.codelaser.maddi.inspection.api.integration.JavaInspector.TEST_PROTOCOL;
import static org.junit.jupiter.api.Assertions.*;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.statement.ReturnStatement;
import io.codelaser.maddi.cst.api.variable.FieldReference;
import io.codelaser.maddi.cst.api.variable.This;
import io.codelaser.maddi.cst.api.variable.Variable;
import io.codelaser.maddi.inspection.api.integration.JavaInspector;
import io.codelaser.maddi.inspection.api.parser.Summary;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * The evaluator keeps negations for as long as the runtime lives, and finds them by expression equality. Most variables
 * are equal by name, whatever source set they are in, so that with one class in two source sets, the second copy got the
 * expression of the first, on the first one's parameters and fields. In the link engine, that was
 * "'input[inOffset+1]' is no part of the primary 'input'" (CodeLaser/maddi-mod#335).
 */
public class TestNegationOfSameTypeInTwoSourceSets {

    @Language("java")
    private static final String X = """
            package a.b;
            public class X {
                static int max;
                int[] data;
                int n;
                X next;
                boolean parameter(int[] input, int inOffset) { return input[inOffset + 1] > 3; }
                boolean plainParameter(int p, int q) { return p + 1 > q + 3; }
                boolean field() { return this.n + 1 > this.data[this.n]; }
                boolean staticField() { return X.max * 3 > X.max + 5; }
                boolean fieldOfParameter(X x) { return x.n + 1 > x.next.n; }
                boolean and(X x, int[] in) { return x.n > in[0] && this.n > in[1] || in[2] == x.n; }
            }
            """;

    private Runtime runtime;
    private TypeInfo first;
    private TypeInfo second;

    @BeforeEach
    public void parse() throws Exception {
        SourceSet javaBase = SourceSetImpl.javaBase();
        Map<SourceSet, Map<String, String>> sources = new LinkedHashMap<>();
        for (String name : List.of(TEST_PROTOCOL, TEST_PROTOCOL + "B")) {
            sources.put(new SourceSetImpl.Builder().setName(name).setUri(URI.create("file:/" + name + "/"))
                    .setDependencies(List.of(javaBase)).build(), Map.of("a.b.X", X));
        }
        JavaInspector javaInspector = new JavaInspectorImpl();
        javaInspector.initialize(new InputConfigurationImpl.Builder().addClassPathParts(javaBase)
                .addSourceSets(sources.keySet().toArray(SourceSet[]::new)).build());
        Summary summary = javaInspector.parseMultiSourceSet(sources, JavaInspectorImpl.DETAILED_SOURCES);
        runtime = javaInspector.runtime();
        List<TypeInfo> copies = List.copyOf(summary.parseResult().primaryTypes());
        assertEquals(2, copies.size());
        first = copies.get(0);
        second = copies.get(1);
        assertNotEquals(first, second);
    }

    private static Expression returned(TypeInfo type, String method) {
        return ((ReturnStatement) type.methodStream().filter(m -> method.equals(m.name())).findFirst().orElseThrow()
                .methodBody().statements().getFirst()).expression();
    }

    private static TypeInfo owner(Variable variable) {
        return switch (variable) {
            case ParameterInfo pi -> pi.typeInfo();
            case FieldReference fr -> fr.fieldInfo().owner();
            case This t -> t.typeInfo();
            default -> null; // an array element: its parts are variables too
        };
    }

    private void assertIn(TypeInfo type, Expression expression) {
        Stream<Variable> variables = expression.variables(runtime.descendModeYes());
        variables.forEach(v -> assertTrue(owner(v) == null || owner(v) == type,
                () -> v + " in '" + expression + "' is of the other copy"));
    }

    @DisplayName("the negation is on the variables of its own copy")
    @TestFactory
    public Stream<DynamicTest> negation() {
        return Stream.of("parameter", "plainParameter", "field", "staticField", "fieldOfParameter", "and")
                .map(method -> DynamicTest.dynamicTest(method, () -> negation(method)));
    }

    private void negation(String method) {
        for (int round = 0; round < 2; round++) {
            for (TypeInfo type : List.of(first, second)) {
                Expression expression = returned(type, method);
                assertIn(type, expression);
                assertIn(type, runtime.negate(expression));
                assertIn(type, runtime.sortAndSimplify(true, runtime.negate(expression)));
            }
        }
    }

    @DisplayName("the negations are still kept: the same expression gives the same object")
    @Test
    public void kept() {
        for (String method : List.of("parameter", "field", "staticField", "fieldOfParameter")) {
            Expression expression = returned(first, method);
            assertSame(runtime.negate(expression), runtime.negate(expression), method);
        }
    }
}
