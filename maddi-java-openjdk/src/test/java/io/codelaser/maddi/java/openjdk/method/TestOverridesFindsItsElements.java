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

package io.codelaser.maddi.java.openjdk.method;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.expression.ConstructorCall;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.statement.LocalTypeDeclaration;
import io.codelaser.maddi.java.openjdk.CommonTest;

/**
 * CodeLaser/maddi#311: a local or anonymous class is committed while the method around it is scanned, before the
 * declaration of a type further on. A parameter type with a bound had none yet, so the overridden method's name, and with
 * it its hash code, changed after the method went into overrides(): the set did not find its own element.
 */
public class TestOverridesFindsItsElements extends CommonTest {

    /* 'expected' overrides, of all methods, those of local and anonymous types included; each set finds its elements */
    private void check(int expected, String source) {
        List<TypeInfo> types = new ArrayList<>(scan("a.First", source).recursiveSubTypeStream().toList());
        for (TypeInfo type : List.copyOf(types)) {
            type.constructorAndMethodStream().forEach(m -> m.methodBody().visit(e -> {
                if (e instanceof LocalTypeDeclaration local) types.add(local.typeInfo());
                if (e instanceof ConstructorCall cc && cc.anonymousClass() != null) types.add(cc.anonymousClass());
                return true;
            }));
        }
        int count = 0;
        for (TypeInfo type : types) {
            for (MethodInfo method : type.constructorAndMethodStream().toList()) {
                for (MethodInfo overridden : method.overrides()) {
                    ++count;
                    assertTrue(method.overrides().contains(overridden), method + " overrides " + overridden);
                    assertSame(overridden, overridden.typeInfo().methods().stream()
                            .filter(overridden::equals).findFirst().orElseThrow());
                }
            }
        }
        assertEquals(expected, count);
    }

    @Language("java")
    private static final String LOCAL = """
            package a;
            public class First {
                Object m() {
                    class L extends After<L> { @Override L self(L other) { return this; } }
                    return new L();
                }
                abstract static class After<X extends After<X>> { abstract X self(X other); }
            }
            """;

    @DisplayName("a local class, and a type parameter bounded by its own class")
    @Test
    public void localClass() {
        check(1, LOCAL);
    }

    @Language("java")
    private static final String ANONYMOUS = """
            package a;
            public class First {
                Object m() {
                    return new After<String>() { @Override String self(String other) { return other; } };
                }
                abstract static class After<X extends CharSequence> { abstract X self(X other); }
            }
            """;

    @DisplayName("an anonymous class, and a bounded type parameter of the class")
    @Test
    public void anonymousClass() {
        check(1, ANONYMOUS);
    }

    @Language("java")
    private static final String METHOD_TYPE_PARAMETER = """
            package a;
            public class First {
                Object m() {
                    return new After() { @Override <X extends CharSequence> X self(X other) { return other; } };
                }
                abstract static class After {
                    abstract <X extends CharSequence> X self(X other);
                }
            }
            """;

    @DisplayName("an anonymous class, and a bounded type parameter of the method")
    @Test
    public void methodTypeParameter() {
        check(1, METHOD_TYPE_PARAMETER);
    }

    @Language("java")
    private static final String TWO = """
            package a;
            public class First {
                Object m() {
                    class L extends After<L> implements Self<L> {
                        @Override public L self(L other) { return this; }
                        @Override public L self(L other, int i) { return this; }
                    }
                    return new L();
                }
                abstract static class After<X extends After<X>> {
                    public abstract X self(X other);
                    public abstract X self(X other, int i);
                }
                interface Self<Y extends After<Y>> { Y self(Y other); }
            }
            """;

    @DisplayName("two overridden methods, and an overload")
    @Test
    public void twoOverridden() {
        check(3, TWO);
    }
}
