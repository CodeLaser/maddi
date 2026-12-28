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

package io.codelaser.maddi.java.openjdk;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.info.TypeInfo;

/**
 * Two methods that differ in the bound of their type parameter only (commons-lang's ExceptionUtils.throwUnchecked). When
 * the one with the bound was called above the two declarations, it was created from its symbol, without the bound, and
 * then taken for the other: one method was left, with the declaration of the first and the body of the second.
 */
public class TestOverloadTypeParameterBound extends CommonTest {

    private static void assertBoth(TypeInfo ti) {
        assertEquals(List.of("Object", "Throwable"), ti.methods().stream()
                .filter(m -> "unchecked".equals(m.name()))
                .map(m -> m.parameters().getFirst().parameterizedType().erasedForFQN().fullyQualifiedName())
                .sorted().toList(), "the erased parameter types of U's methods named 'unchecked'");
    }

    @DisplayName("a method called above its declaration is not taken for the overload without its bound")
    @Test
    public void overloadCalledBeforeItsDeclaration() {
        TypeInfo ti = scan("a.b.U", """
                package a.b;
                class U {
                    static Object call(Exception e) { return unchecked(e); }
                    static <T> T unchecked(final T t) { return t; }
                    static <T extends Throwable> T unchecked(final T t) { t.getMessage(); return t; }
                }
                """);
        assertBoth(ti);
    }

    @DisplayName("two methods that differ in the bound of their type parameter stay two methods")
    @Test
    public void overloadsDifferingInTypeParameterBound() {
        TypeInfo ti = scan("a.b.U", """
                package a.b;
                class U {
                    static <T> T unchecked(final T t) { return t; }
                    static <T extends Throwable> T unchecked(final T t) { t.getMessage(); return t; }
                    static Object call(Exception e) { return unchecked(e); }
                }
                """);
        assertBoth(ti);
    }
}
