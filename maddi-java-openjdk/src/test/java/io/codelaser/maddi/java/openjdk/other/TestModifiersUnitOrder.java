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
package io.codelaser.maddi.java.openjdk.other;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.java.openjdk.CommonTest;

/**
 * The order in which compilation units are scanned must not change the modifiers of a method or a field: they are the
 * ones written in its declaration.
 * <p>
 * They were not when the user of a type was scanned first. The type's members are then built from javac's symbols, whose
 * flags include the implicit modifiers: {@code void run();} of an interface was {@code public abstract}, a default
 * method {@code abstract default}, an interface's {@code int N = 3;} {@code public static final}. The later visit of the
 * declaration left them. A re-parse that compares a declaration with its previous one then saw a change where only a
 * comment was added, and parsed its users again. The access does include what is implicit: an interface's method is
 * public, an enum's constructor private. So does {@code isFinal()}: an interface's constant is final.
 */
public class TestModifiersUnitOrder extends CommonTest {

    @Language("java")
    private static final String ITEM = """
            package a.b;
            public interface Item {
                int N = 3;
                public static final int WRITTEN = 4;
                void run();
                public abstract void written();
                default int dflt() { return 1; }
                static int stat() { return 2; }
                private int priv() { return 3; }
                enum Kind {
                    ONE(1), TWO(2), THREE;
                    private final int k;
                    Kind() { this(3); }
                    Kind(int k) { this.k = k; }
                    int k() { return k; }
                }
                record Pair(int a, String b) {
                    static int count = 1;
                    public Pair { }
                    int sum() { return a; }
                }
                @interface Mark { int value() default 1; int M = 5; }
                abstract class Base {
                    protected volatile int v;
                    protected abstract int base();
                    public final synchronized int fin() { return v; }
                }
            }
            """;

    @Language("java")
    private static final String A_USER = """
            package a.b;
            public class AUser {
                @Item.Mark(2)
                int use(Item item, Item.Base base, Item.Pair pair, Item.Mark mark) {
                    item.run();
                    item.written();
                    Item.Pair other = new Item.Pair(1, "x");
                    return mark.value() + item.dflt() + Item.stat() + Item.N + Item.Mark.M + Item.WRITTEN + Item.Kind.ONE.k() + pair.a() + other.sum()
                           + Item.Pair.count + base.fin();
                }
            }
            """;

    private Map<String, String> members(String... order) {
        Map<String, String> sources = Map.of("a.b.Item", ITEM, "a.b.AUser", A_USER);
        Map<String, String> ordered = new LinkedHashMap<>();
        for (String fqn : order) ordered.put(fqn, sources.get(fqn));
        TypeInfo item = scan(false, ordered).primaryTypes().stream()
                .filter(t -> "a.b.Item".equals(t.fullyQualifiedName())).findFirst().orElseThrow();
        Map<String, String> members = new TreeMap<>();
        item.recursiveSubTypeStream().forEach(type -> {
            type.constructorAndMethodStream().forEach(m -> members.put(m.fullyQualifiedName(),
                    text(m.methodModifiers()) + "; access " + m.access() + "; " + m.methodType()));
            type.fields().forEach(f -> members.put(f.fullyQualifiedName(),
                    text(f.modifiers()) + "; access " + f.access() + "; static " + f.isStatic()
                    + "; final " + f.isFinal()));
        });
        return members;
    }

    private static List<String> text(Collection<?> modifiers) {
        return modifiers.stream().map(m -> m.toString().toLowerCase()).sorted().collect(Collectors.toList());
    }

    private void assertAsWritten(Map<String, String> members) {
        assertEquals("[]", modifiers(members, "a.b.Item.run()"));
        assertEquals("[abstract, public]", modifiers(members, "a.b.Item.written()"));
        assertEquals("[default]", modifiers(members, "a.b.Item.dflt()"));
        assertEquals("[static]", modifiers(members, "a.b.Item.stat()"));
        assertEquals("[private]", modifiers(members, "a.b.Item.priv()"));
        assertEquals("[]", modifiers(members, "a.b.Item.N"));
        assertEquals("[final, public, static]", modifiers(members, "a.b.Item.WRITTEN"));
        assertEquals("[]", modifiers(members, "a.b.Item.Mark.value()"));
        assertEquals("[abstract, protected]", modifiers(members, "a.b.Item.Base.base()"));
        assertEquals("[final, public, synchronized]", modifiers(members, "a.b.Item.Base.fin()"));
    }

    private void assertAccess(Map<String, String> members) {
        assertEquals("PRIVATE", access(members, "a.b.Item.Kind.<init>()"));
        assertEquals("PUBLIC", access(members, "a.b.Item.Mark.value()"));
        assertEquals("PUBLIC", access(members, "a.b.Item.Mark.M"));
        assertEquals("PUBLIC", access(members, "a.b.Item.run()"));
        assertEquals("PUBLIC", access(members, "a.b.Item.N"));
        for (String constant : List.of("a.b.Item.N", "a.b.Item.WRITTEN", "a.b.Item.Mark.M")) {
            assertTrue(members.get(constant).endsWith("static true; final true"), members.get(constant));
        }
    }

    private static String access(Map<String, String> members, String name) {
        return members.get(name).split("; access |; ")[1];
    }

    private static String modifiers(Map<String, String> members, String name) {
        return members.get(name).split(";")[0];
    }

    @DisplayName("the type scanned first")
    @Test
    public void itemFirst() {
        Map<String, String> members = members("a.b.Item", "a.b.AUser");
        assertAsWritten(members);
        assertAccess(members);
    }

    @DisplayName("its user scanned first: the members are built from the symbols, then visited in their declaration")
    @Test
    public void userFirst() {
        Map<String, String> members = members("a.b.AUser", "a.b.Item");
        assertAsWritten(members);
        assertAccess(members);
    }

    @DisplayName("every member, its access and kind included: the same in both orders")
    @Test
    public void sameInBothOrders() {
        Map<String, String> itemFirst = members("a.b.Item", "a.b.AUser");
        // a harness of its own: its state is per instance
        Map<String, String> userFirst = new TestModifiersUnitOrder().members("a.b.AUser", "a.b.Item");
        assertEquals(String.join("\n", itemFirst.entrySet().stream().map(Object::toString).toList()),
                String.join("\n", userFirst.entrySet().stream().map(Object::toString).toList()));
    }
}
