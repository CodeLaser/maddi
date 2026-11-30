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

package io.codelaser.maddi.java.openjdk.lombok;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.NoSuchElementException;
import java.util.stream.Collectors;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.statement.LocalVariableCreation;
import io.codelaser.maddi.java.openjdk.CommonTest;

public class TestData extends CommonTest {

    @Language("java")
    private static final String INPUT1 = """
            package io.codelaser.maddi.test;

            import lombok.Data;

            @Data
            public class X {
                private final String s;
                private final int t;
                private char c;
            }
            """;

    @Test
    public void test1() {
        TypeInfo typeInfo = scan("io.codelaser.maddi.test.X", INPUT1);
        MethodInfo rac = typeInfo.findConstructor(2);
        assertTrue(rac.annotations().stream().anyMatch(a -> "Generated".equals(a.typeInfo().simpleName())));
        typeInfo.findUniqueMethod("getC", 0);
        typeInfo.findUniqueMethod("setC", 1);
        typeInfo.findUniqueMethod("getS", 0);
        assertThrows(NoSuchElementException.class, () -> typeInfo.findUniqueMethod("setS", 1));
        typeInfo.findUniqueMethod("getT", 0);
        assertThrows(NoSuchElementException.class, () -> typeInfo.findUniqueMethod("setT", 1));
    }

    @Language("java")
    private static final String INPUT2 = """
            package io.codelaser.maddi.test;

            import lombok.Data;
            import java.math.BigDecimal;

            @Data
            public class X {
                private final BigDecimal charged;
                private final BigDecimal adjusted;
            }
            """;

    // Lombok gives all generated statements the annotation's position; consecutive locals of different types or
    // modifiers stay separate declarations (CodeLaser/maddi#234)
    @Test
    public void test2() {
        TypeInfo typeInfo = scan("io.codelaser.maddi.test.X", INPUT2);
        MethodInfo hashCode = typeInfo.findUniqueMethod("hashCode", 0);
        String lvcs = hashCode.methodBody().statements().stream()
                .filter(s -> s instanceof LocalVariableCreation)
                .map(s -> (LocalVariableCreation) s)
                .map(lvc -> (lvc.modifiers().isEmpty() ? "" : "final ")
                            + lvc.localVariable().parameterizedType().simpleString() + " "
                            + lvc.localVariableStream().map(lv -> lv.simpleName()).collect(Collectors.joining(",")))
                .collect(Collectors.joining("; "));
        assertEquals("final int PRIME; int result; final Object $charged; final Object $adjusted", lvcs);
    }
}
