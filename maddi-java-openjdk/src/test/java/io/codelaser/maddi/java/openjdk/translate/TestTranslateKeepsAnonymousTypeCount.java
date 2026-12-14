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
package io.codelaser.maddi.java.openjdk.translate;

import static org.junit.jupiter.api.Assertions.*;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.translate.TranslationMap;
import io.codelaser.maddi.java.openjdk.CommonTest;

/**
 * A type's lambdas and anonymous classes are named by a count the type keeps: {@code X.$0}, {@code X.$1}. A translation
 * that re-creates the type keeps that count, so a lambda added to the copy later takes the next free name. The copy
 * started at 0: a lambda added to it was a second {@code X.$0}, types are equal by name, and a rewire gave it the
 * other {@code $0}'s implementation type ("The implementation type of a lambda has one method"; a loop lowered into a
 * lambda next to a lambda returning a switch, timefold-solver's MultipleDelegateListTest, 2026-12-07).
 */
public class TestTranslateKeepsAnonymousTypeCount extends CommonTest {

    @Language("java")
    public static final String INPUT = """
            package a.b;
            import java.util.function.Function;
            class X {
                String k() {
                    return "k";
                }
                Function<String, String> f() {
                    return s -> s + "k";
                }
                Runnable r() {
                    return () -> System.out.println("k");
                }
            }
            """;

    @DisplayName("a re-created type keeps the count of its lambdas and anonymous classes")
    @Test
    public void test() {
        TypeInfo X = scan("a.b.X", INPUT);
        TranslationMap tm = runtime.newTranslationMapBuilder()
                .setClearAnalysis(true)
                .put(runtime.newStringConstant("k"), runtime.newStringConstant("j"))
                .build();
        TypeInfo translated = X.translate(tm).getFirst();
        assertNotSame(X, translated);
        assertEquals(2, X.anonymousTypes(), "the lambdas X.$0 and X.$1 of the original");
        assertEquals(X.anonymousTypes(), translated.anonymousTypes(),
                "left: the original's count of lambdas and anonymous classes; right: the translated copy's");
    }
}
