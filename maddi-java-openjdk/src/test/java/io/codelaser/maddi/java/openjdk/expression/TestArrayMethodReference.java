/*
 * e2immu: a static code analyzer for effective and eventual immutability
 * Copyright 2020-2026, CodeLaser BV, https://www.e2immu.org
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.expression.ConstructorCall;
import io.codelaser.maddi.cst.api.expression.MethodReference;
import io.codelaser.maddi.cst.api.info.InfoMap;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.java.openjdk.CommonTest;

/**
 * A method reference whose scope is an ARRAY TYPE rather than a class: {@code long[]::clone}.
 * <p>
 * Found on trino 2026-08-13. The scanner reports {@code UnresolvedSymbolException: Type Array not
 * found} (ClassSymbolScanner:258) and the WHOLE compilation unit is dropped, so every type in the
 * file disappears from the parse. That is not merely a measurement gap: a dropped file is invisible
 * to the refactoring levers too, so their edits silently skip its call sites and the result does not
 * compile.
 * <p>
 * Real instance, {@code lib/trino-parquet/src/test/java/io/trino/parquet/ParquetTestUtils.java:237},
 * inside {@code createRowBlock}:
 * <pre>
 *     long[] valueIsValid = rowIsValid.map(long[]::clone).orElseGet(() -&gt; allValid(positionCount));
 * </pre>
 */
public class TestArrayMethodReference extends CommonTest {

    @Language("java")
    private static final String INPUT1 = """
            package a.b;
            import java.util.Optional;
            class C {
                long[] method(Optional<long[]> in, int n) {
                    return in.map(long[]::clone).orElseGet(() -> new long[n]);
                }
            }
            """;

    @DisplayName("method reference on a primitive array type: long[]::clone")
    @Test
    public void test1() {
        TypeInfo C = scan("a.b.C", INPUT1);
        assertNotNull(C);
        MethodInfo method = C.findUniqueMethod("method", 2);
        assertNotNull(method.methodBody());
    }

    @Language("java")
    private static final String INPUT2 = """
            package a.b;
            import java.util.Optional;
            class D {
                String[] method(Optional<String[]> in) {
                    return in.map(String[]::clone).orElse(null);
                }
            }
            """;

    @DisplayName("method reference on a reference array type: String[]::clone")
    @Test
    public void test2() {
        TypeInfo D = scan("a.b.D", INPUT2);
        assertNotNull(D);
        MethodInfo method = D.findUniqueMethod("method", 1);
        assertNotNull(method.methodBody());
    }

    @Language("java")
    private static final String INPUT3 = """
            package a.b;
            import java.util.function.IntFunction;
            class E {
                IntFunction<long[]> maker() {
                    return long[]::new;
                }
            }
            """;

    @DisplayName("array constructor reference: long[]::new -- the control, expected to pass")
    @Test
    public void test3() {
        TypeInfo E = scan("a.b.E", INPUT3);
        assertNotNull(E);
        MethodInfo method = E.findUniqueMethod("maker", 0);
        assertNotNull(method.methodBody());
    }

    @Language("java")
    private static final String INPUT4 = """
            package a.b;
            import java.util.function.IntFunction;
            class Hit {
                Hit(int docId) { }
                IntFunction<Hit[]> maker() { return Hit[]::new; }
                Hit[][] grid(int n) { return new Hit[n][2]; }
                Hit one() { return new Hit(3); }
            }
            """;

    @DisplayName("T[]::new and new T[n] are not T's own constructor T(int) (CodeLaser/maddi#195)")
    @Test
    public void test4() {
        TypeInfo hit = scan("a.b.Hit", INPUT4);
        MethodInfo declared = hit.findConstructor(1);
        assertEquals("a.b.Hit.<init>(int)", declared.fullyQualifiedName());
        assertFalse(declared.isSynthetic());

        List<MethodInfo> arrayConstructors = new ArrayList<>();
        hit.methodStream().forEach(m -> m.methodBody().visit(e -> {
            if (e instanceof MethodReference mr) arrayConstructors.add(mr.methodInfo());
            if (e instanceof ConstructorCall cc && cc.callsConstructorOfCreatedType()) arrayConstructors.add(cc.constructor());
            return true;
        }));
        assertEquals("[a.b.Hit[].<init>(int), a.b.Hit[][].<init>(int,int), a.b.Hit.<init>(int)]",
                arrayConstructors.stream().map(MethodInfo::fullyQualifiedName).toList().toString());
        MethodInfo reference = arrayConstructors.getFirst();
        assertTrue(reference.isSyntheticArrayConstructor());
        assertTrue(reference.isSynthetic());
        assertNotEquals(declared.fullyQualifiedName(), reference.fullyQualifiedName());
        assertTrue(arrayConstructors.getLast() == declared);
    }

    private static List<MethodInfo> arrayConstructors(TypeInfo type) {
        List<MethodInfo> list = new ArrayList<>();
        type.methodStream().forEach(m -> m.methodBody().visit(e -> {
            if (e instanceof MethodReference mr) list.add(mr.methodInfo());
            if (e instanceof ConstructorCall cc && cc.constructor().isSyntheticArrayConstructor()) list.add(cc.constructor());
            return true;
        }));
        return list;
    }

    @DisplayName("a rewire: the copy has one array constructor too, of its own; an outside type keeps its one (CodeLaser/maddi#297)")
    @Test
    public void test5() {
        TypeInfo r = scan("a.b.R", """
                package a.b;
                import java.util.function.IntFunction;
                class R {
                    IntFunction<R[]> m1() { return R[]::new; }
                    R[] m2(int n) { return new R[n]; }
                    IntFunction<String[]> m3() { return String[]::new; }
                    IntFunction<String[]> m4() { return String[]::new; }
                }
                """);
        List<MethodInfo> before = arrayConstructors(r);
        assertEquals(4, before.size());
        assertSame(before.get(0), before.get(1));
        assertSame(before.get(2), before.get(3));

        InfoMap infoMap = runtime.newInfoMap(Set.of(r));
        TypeInfo copy = infoMap.rewireAll().iterator().next();
        assertNotSame(r, copy);
        List<MethodInfo> after = arrayConstructors(copy);
        assertSame(after.get(0), after.get(1));
        assertNotSame(before.get(0), after.get(0));
        assertSame(copy, after.get(0).typeInfo());
        assertSame(copy, after.get(0).returnType().typeInfo());
        assertEquals(before.get(0).fullyQualifiedName(), after.get(0).fullyQualifiedName());
        assertSame(before.get(2), after.get(2));
        assertSame(before.get(2), after.get(3));
    }

    @Language("java")
    private static final String INPUT6 = """
            package a.b;
            import java.util.List;
            import java.util.function.Function;
            class S {
                Function<S[], S[]> m1() { return S[]::clone; }
                Function<S[][], S[][]> m2() { return S[][]::clone; }
                Function<int[], int[]> m3() { return int[]::clone; }
                Function<List<?>[], List<?>[]> m4() { return List<?>[]::clone; }
                Function<S[], Integer> m5() { return S[]::hashCode; }
                Function<int[], Integer> m6() { return int[]::hashCode; }
                Function<java.util.Date[], Object> m7() { return java.util.Date[]::clone; }
                public S clone() { return this; }
            }
            """;

    @DisplayName("X[]::clone is Object.clone(), as x.clone() on an array is; the scope is the array type; a rewire (CodeLaser/maddi#298)")
    @Test
    public void test6() {
        TypeInfo s = scan("a.b.S", INPUT6);
        checkArrayScopes(s);
        TypeInfo copy = runtime.newInfoMap(Set.of(s)).rewireAll().iterator().next();
        assertNotSame(s, copy);
        checkArrayScopes(copy);
        assertSame(copy, references(copy).getFirst().scope().parameterizedType().typeInfo());
    }

    private static List<MethodReference> references(TypeInfo type) {
        List<MethodReference> references = new ArrayList<>();
        type.methodStream().forEach(m -> m.methodBody().visit(e -> {
            if (e instanceof MethodReference mr) references.add(mr);
            return true;
        }));
        return references;
    }

    private void checkArrayScopes(TypeInfo type) {
        List<MethodReference> references = references(type);
        assertEquals("[S[]::clone, S[][]::clone, int[]::clone, List<?>[]::clone, S[]::hashCode, int[]::hashCode, Date[]::clone]",
                references.stream().map(Object::toString).toList().toString());
        for (MethodReference mr : references) {
            assertSame(runtime.objectTypeInfo().findUniqueMethod(mr.methodInfo().name(), 0), mr.methodInfo());
            assertEquals(mr.concreteParameterTypes().getFirst(), mr.scope().parameterizedType());
            assertNotNull(mr.scope().source());
        }
    }

    @DisplayName("array::clone keeps its variable (CodeLaser/maddi#298)")
    @Test
    public void test7() {
        TypeInfo t = scan("a.b.T", """
                package a.b;
                import java.util.function.Supplier;
                class T {
                    Supplier<T[]> bound(T[] array) { return array::clone; }
                }
                """);
        MethodReference mr = references(t).getFirst();
        assertEquals("array::clone", mr.toString());
        assertEquals(List.of(t.findUniqueMethod("bound", 1).parameters().getFirst()), mr.variableStreamDescend().toList());
        assertSame(runtime.objectTypeInfo().findUniqueMethod("clone", 0), mr.methodInfo());
    }
}
