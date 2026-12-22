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

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.stream.Collectors;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.statement.ReturnStatement;
import io.codelaser.maddi.java.openjdk.CommonTest;

/**
 * The type of an arithmetic operator, from the source through the evaluation (maddi#269).
 */
public class TestOperatorResultType extends CommonTest {

    @Language("java")
    private static final String INPUT = """
            package a.b;
            class C {
              static byte narrow(byte b, byte c) { return (byte) (b + c); }
              static boolean fits(byte b, byte c) { return (byte) (b * c) == b * c; }
              static int sum(char b, short c) { return b + c; }
              static double ratio(int b, int c) { return 1.0 * b / c; }
              static double ofInts(int b, int c) { return b / c / 2.5; }
              static long millis(int b, int c) { return 1L * b * c; }
              static float mixed(long b, float c) { return b * c; }
              static long shift(int b, long c) { return b << c; }
              static boolean and(boolean b, boolean c) { return b & c; }
              static int boxed(Byte b, Integer c) { return b - c; }
            }
            """;

    @DisplayName("each expression, its evaluated form, and their types")
    @Test
    public void test() {
        TypeInfo C = scan("a.b.C", INPUT);
        assertEquals("""
                narrow: byte (byte)(b+c) -> byte (byte)(b+c)
                fits: boolean (byte)(b*c)==b*c -> boolean (byte)(b*c)==b*c
                sum: int b+c -> int b+c
                ratio: double 1.0*b/c -> double (double)b/c
                ofInts: double b/c/2.5 -> double b/c/2.5
                millis: long 1L*b*c -> long (long)b*c
                mixed: float b*c -> float b*c
                shift: int b<<c -> int b<<c
                and: boolean b&c -> boolean b&c
                boxed: int b-c -> int b-c\
                """, C.methods().stream().map(m -> {
            Expression e = ((ReturnStatement) m.methodBody().statements().getLast()).expression();
            return m.name() + ": " + typed(e) + " -> " + typed(runtime.sortAndSimplify(true, e));
        }).collect(Collectors.joining("\n")));
    }

    @Language("java")
    private static final String MIXED = """
            package a.b;
            class C {
              static long intsFirst(int i, int j, long n) { return i + j + n; }
              static long longs(int i, int j, long n) { return n + i + j; }
              static boolean order(int i, int j, long n) { return i + j + n == n + i + j; }
              static long cancel(int i, int j, long n) { return i + j + n - i; }
              static boolean equal(int i, int j, long n) { return n == i + j; }
              static boolean noContradiction(int i, int j, long n) { return n == i + j && n - j != i; }
              static long product(int i, int j, long n) { return i * j * n; }
              static boolean zero(long n) { return n - n == 0; }
            }
            """;

    @DisplayName("ints inside longs: their sum may wrap (maddi#273)")
    @Test
    public void mixed() {
        TypeInfo C = scan("a.b.C", MIXED);
        assertEquals("""
                intsFirst: (long)(i+j)+n
                longs: n+i+j
                order: (long)(i+j)==(long)i+j
                cancel: (long)(i+j)-i+n
                equal: (long)(i+j)==n
                noContradiction: i!=-j+n&&(long)(i+j)==n
                product: (long)(i*j)*n
                zero: true\
                """, C.methods().stream().map(m -> m.name() + ": " + runtime.sortAndSimplify(true,
                ((ReturnStatement) m.methodBody().statements().getLast()).expression())).collect(Collectors.joining("\n")));
    }

    private static String typed(Expression e) {
        return e.parameterizedType().typeInfo().simpleName() + " " + e;
    }
}
