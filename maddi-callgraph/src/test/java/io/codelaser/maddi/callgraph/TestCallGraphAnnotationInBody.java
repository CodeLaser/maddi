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
package io.codelaser.maddi.callgraph;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.info.TypeInfo;

/**
 * An annotation inside a body is a reference from the member to the annotation's type, and to what its arguments name.
 * The visitor used to add the annotations of the member itself instead, once for every annotated element in the body
 * (CodeLaser/maddi#291).
 */
public class TestCallGraphAnnotationInBody extends CommonTest {

    @Language("java")
    private static final String INPUT = """
            package a.b;
            class X {
                @interface OnMethod { }
                @interface OnLocal { Class<?> value() default Object.class; String text() default ""; }
                @java.lang.annotation.Target(java.lang.annotation.ElementType.TYPE_USE) @interface OnType { }
                static class Arg { }
                static class Names { static final String NAME = "name"; }
                @OnMethod void none() { int i = 0; }
                @OnMethod void one() { @OnLocal(Arg.class) int i = 0; }
                @OnMethod void two() { @OnLocal int i = 0; @OnLocal int j = 0; }
                void plain() { @OnLocal(Arg.class) int i = 0; }
                void constant() { @OnLocal(text = Names.NAME) int i = 0; }
                void loop(int[] is) { for (@OnLocal(Arg.class) int i : is) { } }
                void caught() { try { none(); } catch (@OnLocal(Arg.class) RuntimeException e) { } }
                void resource(AutoCloseable c) throws Exception { try (@OnLocal(Arg.class) AutoCloseable d = c) { } }
                Runnable inLambda() { return () -> { @OnLocal(Arg.class) int i = 0; }; }
                void localClass() { @OnLocal(Arg.class) class L { } }
                void typeUse(Object o) { @OnType String s = null; }
                void cast(Object o) { Object s = (@OnType String) o; }
                @OnMethod java.util.function.IntSupplier field = () -> { @OnLocal(Arg.class) int i = 0; return i; };
            }
            """;

    /* "simple name of the target: kinds", for the types and the constant of interest that 'member' refers to */
    private static String from(ComputeCallGraph ccg, String member) {
        List<String> result = new ArrayList<>();
        ccg.typedEdges().forEachFrom((info, tos) -> {
            String from = info.fullyQualifiedName().replace("a.b.X.", "");
            if (from.equals(member)) {
                tos.forEach((to, kinds) -> {
                    String name = to.fullyQualifiedName().replace("a.b.X.", "");
                    if (Set.of("OnMethod", "OnLocal", "OnType", "Arg", "Names", "Names.NAME").contains(name)) {
                        result.add(name + ": " + kinds);
                    }
                });
            }
        });
        return result.stream().sorted().collect(Collectors.joining("; "));
    }

    /* the graph itself, which most consumers read */
    private static String weights(ComputeCallGraph ccg, String member) {
        return ccg.graph().edgeStream()
                .filter(e -> e.from().t().fullyQualifiedName().equals("a.b.X." + member))
                .filter(e -> e.to().t().simpleName().equals("OnMethod") || e.to().t().simpleName().equals("OnLocal")
                             || e.to().t().simpleName().equals("Arg"))
                .map(e -> e.to().t().simpleName() + ":" + ComputeCallGraph.edgeValuePrinter(e.weight()))
                .sorted().collect(Collectors.joining(", "));
    }

    private ComputeCallGraph check() {
        TypeInfo X = javaInspector.parse(ABX, INPUT);
        ComputeCallGraph ccg = new ComputeCallGraph(javaInspector.runtime(), Set.of(X), List.of(), _ -> false)
                .withTypedEdges().go();
        String local = "Arg: TYPE_IN_BODY; OnLocal: ANNOTATION_IN_BODY";
        assertEquals("OnMethod: ANNOTATED_WITH", from(ccg, "none()"));
        assertEquals(local + "; OnMethod: ANNOTATED_WITH", from(ccg, "one()"));
        assertEquals("OnLocal: ANNOTATION_IN_BODY*2; OnMethod: ANNOTATED_WITH", from(ccg, "two()"));
        assertEquals(local, from(ccg, "plain()"));
        assertEquals("Names.NAME: FIELD_READ; Names: TYPE_IN_BODY; OnLocal: ANNOTATION_IN_BODY",
                from(ccg, "constant()"));
        assertEquals(local, from(ccg, "loop(int[])"));
        assertEquals(local, from(ccg, "caught()"));
        assertEquals(local, from(ccg, "resource(AutoCloseable)"));
        assertEquals("OnType: ANNOTATION_IN_BODY", from(ccg, "typeUse(Object)"));

        // the body of a lambda belongs to the lambda; a local class is a declaration
        assertEquals("", from(ccg, "inLambda()"));
        assertEquals(local, from(ccg, "$0.run()"));
        assertEquals("", from(ccg, "localClass()"));
        assertEquals("Arg: TYPE_IN_BODY; OnLocal: ANNOTATED_WITH", from(ccg, "1$localClass$L"));
        assertEquals("OnMethod: ANNOTATED_WITH", from(ccg, "field"));

        // the graph itself: the method's own annotation is a declaration only
        assertEquals("OnMethod:D", weights(ccg, "none()"));
        assertEquals("Arg:R, OnLocal:R, OnMethod:D", weights(ccg, "one()"));
        assertEquals("Arg:R, OnLocal:R", weights(ccg, "plain()"));
        return ccg;
    }

    @DisplayName("congocc parser")
    @Test
    public void test() {
        check();
    }

    @DisplayName("openjdk parser")
    @Test
    public void testOpenJdk() throws Exception {
        openJdkParser();
        ComputeCallGraph ccg = check();
        // the other parser does not keep the annotation on a cast
        assertEquals("OnType: ANNOTATION_IN_BODY", from(ccg, "cast(Object)"));
    }
}
