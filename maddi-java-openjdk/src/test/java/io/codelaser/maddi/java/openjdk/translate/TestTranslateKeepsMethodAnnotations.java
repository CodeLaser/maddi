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

import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.translate.TranslationMap;
import io.codelaser.maddi.java.openjdk.CommonTest;

/**
 * A translation that re-creates a method keeps its annotations, as it keeps its modifiers. It dropped them: the copy of
 * {@code @Override public String toString()} was {@code public String toString()}, in a method of the type and in a
 * method of an anonymous class in a method body alike (timefold-solver's MoveSelectorFactoryTest, 2026-12-08).
 */
public class TestTranslateKeepsMethodAnnotations extends CommonTest {

    @Language("java")
    public static final String INPUT = """
            package a.b;
            class X {
                @Override
                public String toString() {
                    return "k";
                }
                Object make() {
                    return new Object() {
                        @Override
                        public String toString() {
                            return "k";
                        }
                    };
                }
            }
            """;

    @DisplayName("a re-created method keeps its annotations, also in an anonymous class")
    @Test
    public void test() {
        TypeInfo X = scan("a.b.X", INPUT);
        TranslationMap tm = runtime.newTranslationMapBuilder()
                .setClearAnalysis(true)
                .put(runtime.newStringConstant("k"), runtime.newStringConstant("j"))
                .build();
        TypeInfo translated = X.translate(tm).getFirst();
        assertNotSame(X, translated);
        MethodInfo toString = translated.findUniqueMethod("toString", 0);
        assertEquals("[@Override]", toString.annotations().toString(),
                "the annotations of the translated X.toString (the original has @Override)");
        MethodInfo make = translated.findUniqueMethod("make", 0);
        String body = make.methodBody().toString();
        assertEquals("{return new Object(){@Override public String toString(){return \"j\";}};}", body,
                "the translated body of X.make (the original's anonymous toString has @Override)");
    }
}
