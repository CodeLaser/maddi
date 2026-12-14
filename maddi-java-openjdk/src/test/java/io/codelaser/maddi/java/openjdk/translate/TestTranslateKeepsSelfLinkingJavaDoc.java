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
 * A translation of a type whose Javadoc links to the type itself keeps that Javadoc, and ends. Translating the Javadoc
 * with the type translated the link, which translated the type again, which translated its Javadoc again: a stack
 * overflow (timefold-solver, 2026-12-08, once TestTranslateKeepsLocalRecord had the copy keep its comments).
 */
public class TestTranslateKeepsSelfLinkingJavaDoc extends CommonTest {

    @Language("java")
    public static final String INPUT = """
            package a.b;
            /**
             * Use {@link X#k()}, see {@link X}.
             */
            class X {
                String k() {
                    return "k";
                }
            }
            """;

    @DisplayName("a type whose Javadoc links to itself is translated, its Javadoc kept")
    @Test
    public void test() {
        TypeInfo X = scan("a.b.X", INPUT);
        TranslationMap tm = runtime.newTranslationMapBuilder()
                .setClearAnalysis(true)
                .put(runtime.newStringConstant("k"), runtime.newStringConstant("j"))
                .build();
        TypeInfo translated = X.translate(tm).getFirst();
        assertNotSame(X, translated);
        assertEquals(String.valueOf(X.javaDoc()), String.valueOf(translated.javaDoc()),
                "left: the Javadoc of X; right: the Javadoc of the translated X");
    }
}
