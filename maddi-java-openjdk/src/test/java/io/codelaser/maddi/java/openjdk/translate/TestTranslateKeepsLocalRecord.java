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
 * A translation of a type that changes one method leaves a method with a local record as it was: the same code. It came
 * out different (timefold-solver's AbstractBiConstraintStreamPrecomputeTest.flattenNewInstances, which declares
 * {@code record ValueHolder(int value) {}} in its body, 2026-12-08): the comment in front of the record was lost.
 */
public class TestTranslateKeepsLocalRecord extends CommonTest {

    @Language("java")
    public static final String INPUT = """
            package a.b;
            import java.util.List;
            class X {
                String k() {
                    return "k";
                }
                List<Object> holders() {
                    // a comment in front of the local record
                    record ValueHolder(int value) {
                    }
                    return List.of(new ValueHolder(1));
                }
            }
            """;

    @DisplayName("a method declaring a local record is the same code after a translation of its type")
    @Test
    public void test() {
        TypeInfo X = scan("a.b.X", INPUT);
        TranslationMap tm = runtime.newTranslationMapBuilder()
                .setClearAnalysis(true)
                .put(runtime.newStringConstant("k"), runtime.newStringConstant("j"))
                .build();
        TypeInfo translated = X.translate(tm).getFirst();
        assertNotSame(X, translated);
        assertEquals(X.findUniqueMethod("holders", 0).methodBody().toString(),
                translated.findUniqueMethod("holders", 0).methodBody().toString(),
                "left: the body of X.holders; right: the body of the translated X.holders");
    }
}
