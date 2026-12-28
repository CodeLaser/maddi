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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.output.FormattingOptions;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.impl.info.ImportComputerImpl;
import io.codelaser.maddi.cst.print.FormattingOptionsImpl;
import io.codelaser.maddi.cst.print.formatter2.Formatter2Impl;

/** Printed source that no longer compiles: GitHub CodeLaser/maddi #106, #107, #108. */
public class TestPrinterRoundTripIssues extends CommonTest {

    private String print(TypeInfo ti) {
        OutputBuilder ob = runtime.newCompilationUnitPrinter(ti.compilationUnit(), true)
                .print(new ImportComputerImpl(), runtime.qualificationQualifyFromPrimaryType());
        FormattingOptions options = new FormattingOptionsImpl.Builder()
                .setLengthOfLine(120).setSpacesInTab(4).build();
        return new Formatter2Impl(runtime, options).write(ob);
    }

    @DisplayName("every type of a cast to an intersection type is imported")
    @Test
    public void castToIntersectionType() {
        TypeInfo ti = scan("a.b.Cast", """
                package a.b;
                import java.io.Serializable;
                import java.util.function.Function;
                class Cast {
                    Object o = (Function<String, String> & Serializable) String::trim;
                }
                """);
        String out = print(ti);
        assertTrue(out.contains("import java.io.Serializable;"), out);
        assertTrue(out.contains("import java.util.function.Function;"), out);
    }

    @DisplayName("#106: a call with explicit type arguments keeps its qualifier")
    @Test
    public void explicitTypeArguments() {
        TypeInfo ti = scan("a.b.X", """
                package a.b;
                import java.util.List;
                class X {
                    static <T> List<T> empty() { return null; }
                    <T> List<T> two(T t) { return null; }
                    static <T> List<T> one(T t) { List<T> l = X.<T>empty(); return l; }
                    <T> List<T> inst() { return this.<T>two(null); }
                }
                """);
        String out = print(ti);
        assertTrue(out.contains("X.<T>empty()") || out.contains("X.<T> empty()"), out);
        assertTrue(out.contains("this.<T>two(null)") || out.contains("this.<T> two(null)"), out);
    }

    @DisplayName("#106: a call to a method named yield keeps its qualifier")
    @Test
    public void yieldCall() {
        TypeInfo ti = scan("a.b.Y", """
                package a.b;
                class Y {
                    String yield(String s) { return s; }
                    static String sYield(String s) { return s; }
                    String callYield() { return this.yield("a"); }
                }
                """);
        String out = print(ti);
        assertTrue(out.contains("this.yield(\"a\")"), out);
    }

    @DisplayName("#107: outer.new Inner() names the class by its simple name")
    @Test
    public void qualifiedInnerCreation() {
        TypeInfo ti = scan("a.b.Z", """
                package a.b;
                public class Z {
                    class Inner { final int v; Inner(int v) { this.v = v; } }
                    static Inner make(Z outer) { return outer.new Inner(1); }
                    Inner makeThis() { return this.new Inner(2); }
                }
                """);
        String out = print(ti);
        assertTrue(out.contains("outer.new Inner(1)"), out);
        assertTrue(out.contains("this.new Inner(2)"), out);
        assertFalse(out.contains("new Z.Inner"), out);
    }

    @DisplayName("#108: in a local class, a line comment before a field ends its line")
    @Test
    public void localClassFieldComment() {
        TypeInfo ti = scan("a.b.W", """
                package a.b;
                import java.util.ArrayList;
                import java.util.List;
                class W {
                    int local(List<int[]> in) {
                        class Entry {
                            public final int a;

                            // TODO: a comment before a field
                            public final List<int[]> b;

                            Entry(int a, List<int[]> b) { this.a = a; this.b = new ArrayList<>(b); }
                        }
                        return new Entry(1, in).a;
                    }
                }
                """);
        String out = print(ti);
        for (String line : out.split("\\n")) {
            int c = line.indexOf("// TODO");
            if (c >= 0) assertFalse(line.substring(c).contains(" b;"), "the field is inside the comment:\n" + out);
        }
        assertTrue(out.contains("List<int[]> b;") || out.contains("List<int []> b;"), out);
    }

    /** jsoup's NodeEvaluator: Evaluator declares a nested type Class, so Class alone is that one in every subclass. */
    @DisplayName("a java.lang type hidden by an inherited nested type keeps its full name")
    @Test
    public void hiddenByInheritedNestedType() {
        TypeInfo ti = scan(false, "a.b.Base", """
                package a.b;
                abstract class Base {
                    static class Class extends Base { }
                }
                """, "a.b.Sub", """
                package a.b;
                class Sub extends Base {
                    static class Instance extends Sub {
                        final java.lang.Class<?> type;
                        Instance(java.lang.Class<?> type) { this.type = type; }
                        boolean test(Object o) { return type.isInstance(o); }
                    }
                }
                """).get("a.b.Sub");
        String out = print(ti);
        assertTrue(out.contains("final java.lang.Class<?> type"), out);
        assertTrue(out.contains("Instance(java.lang.Class<?> type)"), out);
    }

    @DisplayName("a java.lang type hidden by a nested type of the same file keeps its full name")
    @Test
    public void hiddenByOwnNestedType() {
        TypeInfo ti = scan("a.b.Own", """
                package a.b;
                class Own {
                    static class Class { }
                    java.lang.Class<?> type;
                    Class own;
                }
                """);
        String out = print(ti);
        assertTrue(out.contains("java.lang.Class<?> type"), out);
        assertFalse(out.contains("java.lang.Class own"), out);
    }

    @DisplayName("an imported type hidden by an inherited nested type keeps its full name")
    @Test
    public void importedTypeHiddenByInheritedNestedType() {
        TypeInfo ti = scan(false, "a.b.Base", """
                package a.b;
                abstract class Base {
                    static class List { }
                }
                """, "a.b.Sub", """
                package a.b;
                class Sub extends Base {
                    java.util.List<String> strings;
                    java.util.Set<String> set;
                }
                """).get("a.b.Sub");
        String out = print(ti);
        assertTrue(out.contains("java.util.List<String> strings"), out);
        assertFalse(out.contains("import java.util.List"), out);
        assertFalse(out.contains("java.lang.String"), "nothing hides String: " + out);
    }

    /** mybatis' Delete: the annotations of a type stand outside its body, where its nested types have no short name. */
    @DisplayName("a nested type in an annotation of its own enclosing type is printed with the enclosing type")
    @Test
    public void nestedTypeInAnnotationOfEnclosingType() {
        TypeInfo ti = scan("a.b.Delete", """
                package a.b;
                import java.lang.annotation.Repeatable;
                @Repeatable(Delete.List.class)
                public @interface Delete {
                    String value();
                    @interface List { Delete[] value(); }
                }
                """);
        String out = print(ti);
        assertTrue(out.contains("@Repeatable(Delete.List.class)"), out);
        assertTrue(out.contains(" List {"), out);
    }

    /** mybatis' JBoss6VFS extends VFS, and declares its own nested type VFS. */
    @DisplayName("a type of the same package hidden by a nested type keeps its full name")
    @Test
    public void samePackageTypeHiddenByNestedType() {
        TypeInfo ti = scan(false, "a.b.VFS", """
                package a.b;
                public abstract class VFS {
                    protected static int invoke(int i) { return i; }
                }
                """, "a.b.Sub", """
                package a.b;
                public class Sub extends VFS {
                    static class VFS { }
                    VFS own;
                    static class File { int call() { return invoke(3); } }
                }
                """).get("a.b.Sub");
        String out = print(ti);
        assertTrue(out.contains("a.b.VFS.invoke(3)"), out);
        assertTrue(out.contains("extends a.b.VFS") || out.contains("extends VFS"), out);
        assertTrue(out.contains("Sub.VFS own;"), out);
    }

    /** commons-lang's TypeUtilsTest: the superclass is an inner class, and the constructor is given its outer instance. */
    @DisplayName("outer.super() keeps its outer instance")
    @Test
    public void qualifiedSuperCall() {
        TypeInfo ti = scan("a.b.Q", """
                package a.b;
                class Q {
                    static class Outer { class Inner { Inner(int i) { } } }
                    static class Sub extends Outer.Inner {
                        Sub(Outer outer) { outer.super(3); }
                    }
                }
                """);
        String out = print(ti);
        assertTrue(out.contains("outer.super(3);"), out);
    }

    /** commons-lang's ClassUtilsShortClassNameTest: an anonymous class has no name to print. */
    @DisplayName("a type nested in an anonymous class is printed without the anonymous class")
    @Test
    public void typeNestedInAnonymousClass() {
        TypeInfo ti = scan("a.b.A", """
                package a.b;
                class A {
                    Object o = new Object() {
                        class Inner { class Deep { } }
                        Class<?> c = Inner.Deep.class;
                    };
                }
                """);
        String out = print(ti);
        assertTrue(out.contains("Inner.Deep.class"), out);
        assertFalse(out.contains("$"), out);
    }

    @DisplayName("a type nested in a local class is printed from the local class")
    @Test
    public void typeNestedInLocalClass() {
        TypeInfo ti = scan("a.b.L", """
                package a.b;
                class L {
                    Object m() {
                        class Local { class Inner { class Deep { } } }
                        return Local.Inner.Deep.class;
                    }
                }
                """);
        String out = print(ti);
        assertTrue(out.contains("return Local.Inner.Deep.class"), out);
    }

    /** commons-lang's TypeUtilsTest: Outer<String>.InnerU<Integer>, named outside Outer. */
    @DisplayName("an inner type of a parameterized type keeps the type arguments of its outer type")
    @Test
    public void innerTypeOfParameterizedType() {
        TypeInfo ti = scan("a.b.G", """
                package a.b;
                class G {
                    static class Outer<T> {
                        class InnerU<U> { }
                        InnerU<Integer> inside;
                    }
                    Outer<String>.InnerU<Integer> member;
                }
                """);
        String out = print(ti);
        assertTrue(out.contains("Outer<String>.InnerU<Integer> member"), out);
    }

    @DisplayName("a nested type of java.lang, written in full, keeps its outer type")
    @Test
    public void nestedTypeOfJavaLang() {
        TypeInfo ti = scan("a.b.Nested", """
                package a.b;
                class Nested {
                    java.lang.Thread.State full = java.lang.Thread.State.NEW;
                    Thread.State usual;
                    java.lang.String string;
                }
                """);
        String out = print(ti);
        assertTrue(out.contains("Thread.State full = Thread.State.NEW;"), out);
        assertTrue(out.contains("Thread.State usual;"), out);
        assertFalse(out.contains(" State "), out);
        assertTrue(out.contains(" String string;"), out);
    }

    @DisplayName("a nested type of java.lang keeps its full name when its outer type is hidden")
    @Test
    public void nestedTypeOfHiddenJavaLang() {
        TypeInfo ti = scan("a.b.Hidden", """
                package a.b;
                class Hidden {
                    static class Thread { }
                    java.lang.Thread.State full = java.lang.Thread.State.NEW;
                }
                """);
        String out = print(ti);
        assertTrue(out.contains("java.lang.Thread.State full = java.lang.Thread.State.NEW;"), out);
    }
}
