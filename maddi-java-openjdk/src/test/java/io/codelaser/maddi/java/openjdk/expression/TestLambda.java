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

package io.codelaser.maddi.java.openjdk.expression;

import static org.junit.jupiter.api.Assertions.*;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.expression.Cast;
import io.codelaser.maddi.cst.api.expression.Lambda;
import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.statement.LocalVariableCreation;
import io.codelaser.maddi.cst.impl.variable.LocalVariableImpl;
import io.codelaser.maddi.java.openjdk.CommonTest;

public class TestLambda extends CommonTest {

    @Language("java")
    private static final String INPUT1 = """
            import java.util.List;
            import java.util.Set;
            import java.util.stream.Stream;
            class C {
                List<String> method1(List<String> list) {
                    Stream<String> v = list.stream();
                    Stream<String> s2 = v.filter(s -> !s.isEmpty());
                    Stream<String> s3 = s2.filter(s -> s.charAt(0) == 1);
                    return s3.toList();
                }
            }
            """;

    @Test
    public void test1() {
        TypeInfo typeInfo = scan("C", INPUT1);
        MethodInfo method1 = typeInfo.findUniqueMethod("method1", 1);
        if (method1.methodBody().statements().get(1) instanceof LocalVariableCreation lvc
            && lvc.localVariable().assignmentExpression() instanceof MethodCall mc
            && mc.parameterExpressions().getFirst() instanceof Lambda lambda) {
            MethodInfo mi = lambda.methodInfo();
            assertEquals("7-43:7-54", mi.methodBody().source().compact2());
            assertTrue(mi.isSynthetic());
            ParameterInfo s = mi.parameters().getFirst();
            assertFalse(s.isSynthetic());
            assertEquals("7-38:7-38", s.source().compact2());
            assertEquals("s", s.name());
            TypeInfo ti = mi.typeInfo();
            assertEquals("C.$0", ti.fullyQualifiedName());
            assertEquals(1, ti.interfacesImplemented().size());
            assertEquals("java.util.function.Predicate<String>", ti.interfacesImplemented().getFirst().fullyQualifiedName());
        } else fail();
    }


    @Language("java")
    private static final String INPUT2 = """
            import java.util.List;
            import java.util.Set;
            import java.util.stream.Stream;
            class C {
                void method1(List<String> list) {
                    list.stream().findFirst().ifPresent(s -> {
                        if(s.length() > 10) {
                            throw new RuntimeException();
                        }
                    });
                }
            }
            """;

    @Test
    public void test2() {
        assertNotNull(scan("C", INPUT2));
    }

    @Language("java")
    private static final String INPUT2b = """
            import java.util.List;
            import java.util.Set;
            import java.util.stream.Stream;
            class C {
                void method1(List<String> list) {
                    list.stream().findFirst().ifPresent(s -> {
                        int length = s.length();
                        if(length > 10) {
                            String msg = "too long! "+length;
                            throw new RuntimeException(msg);
                        }
                    });
                }
            }
            """;

    @DisplayName("ParseLambdaExpression.recursiveComputeIsVoid")
    @Test
    public void test2b() {
        assertNotNull(scan("C", INPUT2b));
    }


    @Language("java")
    private static final String INPUT3 = """
            package a.b;
            class C {
                interface A { void accept(int a, int b); }
                void method1() {
                    m((s, t)->System.out.println(s + " = " + t));
                }
                void m(A a) {
                    // do sth
                }
            }
            """;

    @Test
    public void test3() {
        TypeInfo typeInfo = scan("a.b.C", INPUT3);
        MethodInfo method1 = typeInfo.findUniqueMethod("method1", 0);
        MethodCall callM = (MethodCall) method1.methodBody().statements().getFirst().expression();
        Lambda lambda = (Lambda) callM.parameterExpressions().getFirst();
        MethodInfo lambdaMethod = lambda.methodInfo();
        ParameterInfo s = lambda.parameters().getFirst();
        assertEquals("s", s.name());
        assertEquals("5-12:5-12", s.source().compact2());
    }


    @Language("java")
    private static final String INPUT3b = """
            package a.b;
            class C {
                interface A { void accept(int a, int b); }
                void method1() {
                    m((s, _)->System.out.println(s + " = ?"));
                }
                void m(A a) {
                    // do sth
                }
            }
            """;

    @Test
    public void test3b() {
        TypeInfo typeInfo = scan("a.b.C", INPUT3b);
        MethodInfo method1 = typeInfo.findUniqueMethod("method1", 0);
        MethodCall callM = (MethodCall) method1.methodBody().statements().getFirst().expression();
        Lambda lambda = (Lambda) callM.parameterExpressions().getFirst();
        ParameterInfo s = lambda.parameters().getFirst();
        assertEquals("s", s.name());
        assertEquals("5-12:5-12", s.source().compact2());
        assertFalse(s.isUnnamed());
        ParameterInfo t = lambda.parameters().getLast();
        assertTrue(t.isUnnamed());
        assertEquals(LocalVariableImpl.UNNAMED, t.name());
        assertEquals("5-15:5-15", t.source().compact2());
    }


    @Language("java")
    private static final String INPUT3c = """
            package a.b;
            class C {
                interface A { void accept(int a, int b); }
                void method1() {
                    m((_, _)->System.out.println("? = ?"));
                }
                void m(A a) {
                    // do sth
                }
            }
            """;

    @Test
    public void test3c() {
        TypeInfo typeInfo = scan("a.b.C", INPUT3c);
        MethodInfo method1 = typeInfo.findUniqueMethod("method1", 0);
        MethodCall callM = (MethodCall) method1.methodBody().statements().getFirst().expression();
        Lambda lambda = (Lambda) callM.parameterExpressions().getFirst();
        ParameterInfo s = lambda.parameters().getFirst();
        assertEquals("5-12:5-12", s.source().compact2());
        assertTrue(s.isUnnamed());
        ParameterInfo t = lambda.parameters().getLast();
        assertTrue(t.isUnnamed());
        assertEquals(LocalVariableImpl.UNNAMED, t.name());
        assertEquals("5-15:5-15", t.source().compact2());

        assertEquals("EMPTY", lambda.outputVariants().getFirst().toString());
        assertEquals("EMPTY", lambda.outputVariants().getLast().toString());
    }


    @Language("java")
    private static final String INPUT3d = """
            package a.b;
            class C {
                interface A { void accept(String a, Object b); }
                void method1() {
                    m((String _, Object _)->System.out.println("? = ?"));
                }
                void m(A a) {
                    // do sth
                }
            }
            """;

    @Test
    public void test3d() {
        TypeInfo typeInfo = scan("a.b.C", INPUT3d);
        MethodInfo method1 = typeInfo.findUniqueMethod("method1", 0);
        MethodCall callM = (MethodCall) method1.methodBody().statements().getFirst().expression();
        Lambda lambda = (Lambda) callM.parameterExpressions().getFirst();
        ParameterInfo s = lambda.parameters().getFirst();
        assertEquals("5-12:5-19", s.source().compact2());
        assertTrue(s.isUnnamed());
        ParameterInfo t = lambda.parameters().getLast();
        assertTrue(t.isUnnamed());
        assertEquals(LocalVariableImpl.UNNAMED, t.name());
        assertEquals("5-22:5-29", t.source().compact2());
        assertEquals("TYPED", lambda.outputVariants().getFirst().toString());
        assertEquals("TYPED", lambda.outputVariants().getLast().toString());
    }


    @Language("java")
    private static final String INPUT4 = """
            package a.b;
            class C {
                interface A { String accept(int a, int b); }
                A a = (a, b) -> {
                  System.out.println(a + " = " + b);
                  return a + " = " + b;
                };
            }
            """;

    @Test
    public void test4() {
        TypeInfo typeInfo = scan("a.b.C", INPUT4);
        assertNotNull(typeInfo);
    }


    @Language("java")
    private static final String INPUT5 = """
            package a.b;
            import java.util.function.Consumer;
            class C {
                static class ProxyFactory {
                    public ProxyFactory() { }
                    public void process() { }
                    public static <T> ProxyBuilderImpl<T> builder(Class<T> type) {
                        return new ProxyBuilderImpl<>(type);
                    }
                }
            
                static class ProxyBuilderImpl<T> {
                    ProxyBuilderImpl(Class<T> clazz) {
                    }
                    ProxyBuilderImpl<T> customizer(Consumer<T> consumer) { return this; }
                    ProxyFactory build() { return new ProxyFactory(); }
                }
            
                <T> ProxyFactory create(Class<T> clazz, String url, Consumer<T> customizer, boolean b, int k) {
                    return ProxyFactory.builder(clazz)
                            .customizer(c -> {
                                switch(k) {
                                    case 1 -> { System.out.println(k); }
                                    case 2-> System.out.println(k+1);
                                    default -> System.out.println("?");
                                }
                            })
                            .customizer(c -> {
                                if(b) {
                                    for(int i = 0; i < k; i += 2) {
                                       System.out.println("?");
                                    }
                                }
                            })
                            .build();
                }
            }
            """;

    @Test
    public void test5() {
        TypeInfo typeInfo = scan("a.b.C", INPUT5);
        assertNotNull(typeInfo);
    }

    @Language("java")
    private static final String INPUT6 = """
            package a.b;
            public class X {
               interface I { int k(); }
               public static <T> T passThrough(T object) {
                   return object;
               }
               int method() {
                  I i = passThrough((a.b.X.I) () -> 4);
                  return i.k();
               }
            }
            """;

    // similar to TestAnonymousType,5; fix is in methodInvocation
    @DisplayName("Lambda argument for method call")
    @Test
    public void test6() {
        TypeInfo X = scan("a.b.X", INPUT6);
        MethodInfo mi = X.findUniqueMethod("method", 0);
        if (mi.methodBody().statements().getFirst() instanceof LocalVariableCreation lvc
            && lvc.localVariable().assignmentExpression() instanceof MethodCall mc
            && mc.parameterExpressions().getFirst() instanceof Cast cast) {
            assertInstanceOf(Lambda.class, cast.expression());
        } else fail();
    }


    /*
     A lambda's implicit parameter whose inferred type names a type variable of a method other than the enclosing ones:
     emptyMap()'s T1 reaches k and v through the inference of unzip (vavr's AbstractMapTest.shouldUnzipNil). Up to
     JDK 26 javac synthesizes a type tree for k and v, and that tree's T1 is on no element stack; JDK 27 has no tree.
     */
    @Language("java")
    private static final String INPUT_UNZIP = """
            import java.util.function.BiFunction;
            abstract class C {
                interface Pair<A, B> { }
                interface Seq<E> { }
                interface M<K, V> {
                    <T1, T2> Pair<Seq<T1>, Seq<T2>> unzip(BiFunction<? super K, ? super V, Pair<? extends T1, ? extends T2>> f);
                }
                static <A, B> Pair<A, B> of(A a, B b) { return null; }
                abstract <T1 extends Comparable<? super T1>, T2> M<T1, T2> emptyMap();
                void shouldUnzipNil() {
                    emptyMap().unzip((k, v) -> of(of(k, v), of(k, v)));
                }
            }
            """;

    @Test
    public void implicitParameterOfAnotherMethodsTypeVariable() {
        TypeInfo typeInfo = scan("C", INPUT_UNZIP);
        MethodInfo method = typeInfo.findUniqueMethod("shouldUnzipNil", 0);
        assertEquals(1, method.methodBody().statements().size());
        if (method.methodBody().statements().getFirst().expression() instanceof MethodCall mc
            && mc.parameterExpressions().getFirst() instanceof Lambda lambda) {
            assertEquals(2, lambda.methodInfo().parameters().size());
            assertEquals("k", lambda.methodInfo().parameters().getFirst().name());
        } else fail();
    }
}
