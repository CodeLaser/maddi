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

package io.codelaser.maddi.cst.print.csharp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.impl.analysis.NullabilityFacts;

/**
 * The whole-program policies ({@link CSharpProgram.Policy}) besides the default: functional interfaces as adapters,
 * inheritance open, printing without a program, the facts' factories, and a nullable project file.
 */
public class TestJavaToCSharpPolicies extends CommonJavaToCSharp {

    @Language("java")
    private static final String SHAPES = """
            package org.example.policies;
            import java.util.List;
            public class Shapes {
                interface Area { double of(double side); }
                public static class Square { public double side() { return 1; } protected int corners() { return 4; } }
                static class Hidden { int n() { return 0; } }
                static double total(List<Double> sides, Area area) {
                    double t = 0;
                    for (double s : sides) t += area.of(s);
                    return t;
                }
                static double squares(List<Double> sides) { return total(sides, s -> s * s); }
            }
            """;

    /** By default, a functional interface the program only lambdas is a delegate, and nothing extended is sealed. */
    @Test
    public void closedWorld() {
        String cs = csharp(SHAPES);
        contains(cs, "internal delegate double Area(double side);");
        contains(cs, "t += area(s);");
        contains(cs, "public sealed class Square {");
        contains(cs, "public double Side() => 1;");
    }

    /** AS_DECLARED: an interface keeps Java's name, as sharpen keeps it; the lambda adapter is named after it. */
    @Test
    public void interfaceNamesAsDeclared() {
        policy = new CSharpProgram.Policy(CSharpProgram.FunctionalInterfaces.ADAPTER, CSharpProgram.Inheritance.OPEN)
                .withInterfaceNames(CSharpProgram.InterfaceNames.AS_DECLARED);
        String cs = csharp(SHAPES);
        contains(cs, "internal interface Area {");
        contains(cs, "internal static double Total(List<double> sides, Area area) {");
        assertFalse(cs.contains("IArea"), cs);
    }

    @Language("java")
    private static final String MODES = """
            package org.example.policies;
            public class Modes {
                public enum OffsetType { ABSOLUTE, RELATIVE_ON_GRADIENT }
                public static boolean relative(OffsetType t) { return t == OffsetType.RELATIVE_ON_GRADIENT; }
                public static String label(OffsetType t) {
                    switch (t) {
                        case ABSOLUTE: return "abs";
                        default: return "rel";
                    }
                }
            }
            """;

    /** By default an enum constant is PascalCase, .NET's convention. */
    @Test
    public void enumConstantsPascal() {
        String pascal = csharp(MODES);
        contains(pascal, "public enum OffsetType { Absolute, RelativeOnGradient }");
        contains(pascal, "OffsetType.RelativeOnGradient");
        // a Java enum reference may be null: C#'s nullable enum
        contains(pascal, "public static bool Relative(OffsetType? t)");
    }

    /** ValueReferences.VALUE: an enum reference is the C# enum itself, as sharpen has it. */
    @Test
    public void valueReferencesValue() {
        policy = CSharpProgram.Policy.DEFAULT.withValueReferences(CSharpProgram.ValueReferences.VALUE);
        String cs = csharp(MODES);
        contains(cs, "public static bool Relative(OffsetType t)");
        contains(cs, "public static string Label(OffsetType t)");
        assertFalse(cs.contains("OffsetType?"), cs);
    }

    /**
     * ValueReferences.VALUE: an enum's or a struct's variable is X? only where a null reaches it (CSharpValueNulls),
     * as iText's code has them: a local assigned null, a field compared with null and its constructor's parameter
     * that a null is passed to, a generic property read into one (X? as its type argument), Map.Entry's
     * KeyValuePair; where X is expected the value is cast. What no null reaches stays X. Java's run and .NET's print
     * the same.
     */
    @Test
    public void valueNulls() {
        policy = CSharpProgram.Policy.DEFAULT.withValueReferences(CSharpProgram.ValueReferences.VALUE)
                .withEnumConstants(CSharpProgram.EnumConstants.AS_DECLARED);
        String cs = behaves("valueNulls", """
                package org.example.policies;
                import java.util.HashMap;
                import java.util.Map;
                import java.util.TreeMap;
                public class Scripts {
                    enum Script { LATIN, GREEK }
                    enum Overflow { FIT, VISIBLE }
                    static class Range {
                        Script script;
                        int end;
                        Range(Script script, int end) { this.script = script; this.end = end; }
                    }
                    private final Map<Integer, Object> properties = new HashMap<>();
                    @SuppressWarnings("unchecked")
                    <T> T getProperty(int key) { return (T) properties.get(key); }
                    static Script of(char c) { return c < 'm' ? Script.LATIN : Script.GREEK; }
                    static Script plain(Script s) { return s; }
                    static String first(String text) {
                        Script first = null;
                        for (char c : text.toCharArray()) {
                            Script s = of(c);
                            if (first == null) first = s;
                            else if (first != s) break;
                        }
                        return first == null ? "none" : plain(first).name();
                    }
                    static int ranges(String text) {
                        Range current = new Range(null, text.length());
                        for (char c : text.toCharArray()) {
                            if (current.script == null) current.script = of(c);
                        }
                        return current.script == Script.LATIN ? 1 : 0;
                    }
                    String overflow(boolean set) {
                        Overflow old = null;
                        if (set) properties.put(1, Overflow.FIT);
                        old = this.<Overflow>getProperty(1);
                        properties.put(2, old);
                        return old == Overflow.FIT ? "fit" : "none";
                    }
                    static class TwoWay<K, V> {
                        private final Map<K, V> map = new HashMap<>();
                        TwoWay<K, V> put(K k, V v) { map.put(k, v); return this; }
                        V getByKey(K k) { return map.get(k); }
                    }
                    private static final TwoWay<Script, String> NAMES = new TwoWay<Script, String>().put(Script.GREEK, "greek");
                    static String name(Script s) {
                        Script t = s;
                        if (t == Script.LATIN || t == null) return "-";
                        else return NAMES.getByKey(t);
                    }
                    static int collected(Script s) {
                        java.util.List<Script> list = new java.util.ArrayList<>();
                        if (s == null) return -1;
                        list.add(s);
                        return list.size();
                    }
                    static String entry(TreeMap<Float, String> stops, float x) {
                        Map.Entry<Float, String> e = null;
                        if (stops != null) e = stops.higherEntry(x);
                        String v = null;
                        if (e != null) v = ((Map.Entry<Float, String>) e).getValue();
                        return v;
                    }
                    public static void main(String[] args) {
                        TreeMap<Float, String> stops = new TreeMap<>();
                        stops.put(1f, "one");
                        stops.put(5f, "five");
                        Scripts p = new Scripts();
                        System.out.println(first("abz") + " " + first("") + " " + ranges("ab") + " " + ranges("")
                                           + " " + p.overflow(false) + " " + p.overflow(true) + " " + entry(stops, 2f)
                                           + " " + (entry(stops, 6f) == null) + " " + name(null) + " "
                                           + name(Script.GREEK) + " " + collected(null) + " " + collected(Script.LATIN));
                    }
                }
                """);
        contains(cs, "Script? first = null;");
        contains(cs, "Script s = Of(c);");
        contains(cs, "internal Script? script;");
        contains(cs, "Overflow? old = null;");
        contains(cs, "GetProperty<Overflow?>(1)");
        contains(cs, "internal static Script Plain(Script s)");
        contains(cs, "Plain((Script) first)");
        contains(cs, "internal Range(Script? script, int end)");
        contains(cs, "KeyValuePair<float, string>? e = null;");
        contains(cs, "NAMES.GetByKey((Script) t)");
        // a library collection of Script: the Script? read after the null check is cast too
        contains(cs, "list.Add((Script) s)");
    }

    /**
     * ValueReferences.VALUE: an interface method's enum result that may be null is X? in the whole family, the
     * abstract redeclaration a class that leaves it to its subclasses makes, and the lambda adapter's result and
     * delegate too (iText sign's IValidationEvent.getEventType, AbstractCertificateChainEvent). Java's run and .NET's
     * print the same.
     */
    @Test
    public void valueNullsInSynthesizedMembers() {
        policy = CSharpProgram.Policy.DEFAULT.withValueReferences(CSharpProgram.ValueReferences.VALUE)
                .withEnumConstants(CSharpProgram.EnumConstants.AS_DECLARED);
        String cs = behaves("valueNullsInSynthesizedMembers", """
                package org.example.policies;
                public class Events {
                    enum Kind { DSS, OCSP }
                    interface Event { Kind kind(); }
                    abstract static class ChainEvent implements Event {
                        String name() { return "chain"; }
                    }
                    static class Dss extends ChainEvent {
                        @Override
                        public Kind kind() { return Kind.DSS; }
                    }
                    static class Unknown implements Event {
                        @Override
                        public Kind kind() { return null; }
                    }
                    static String describe(Event e) { return e.kind() == null ? "none" : e.kind().name(); }
                    public static void main(String[] args) {
                        Event lambda = () -> Kind.OCSP;
                        System.out.println(describe(new Dss()) + " " + describe(new Unknown()) + " " + describe(lambda));
                    }
                }
                """);
        contains(cs, "public abstract Kind? Kind { get; }");
        contains(cs, "Func<Kind?> f");
    }

    /** AS_DECLARED keeps Java's name, as sharpen does. */
    @Test
    public void enumConstantsAsDeclared() {
        policy = CSharpProgram.Policy.DEFAULT.withEnumConstants(CSharpProgram.EnumConstants.AS_DECLARED);
        String declared = csharp(MODES);
        contains(declared, "public enum OffsetType { ABSOLUTE, RELATIVE_ON_GRADIENT }");
        contains(declared, "t == OffsetType.RELATIVE_ON_GRADIENT");
        contains(declared, "case OffsetType.ABSOLUTE:");
    }

    @Language("java")
    private static final String LISTS = """
            package org.example.policies;
            import java.util.ArrayList;
            import java.util.Collection;
            import java.util.Collections;
            import java.util.List;
            public class Lists {
                private final List<String> names = new ArrayList<>();
                public List<String> names() { return names; }
                public void addAll(List<String> more) {
                    names.addAll(more);
                    names.sort(String::compareTo);
                }
                public String first() { return names.isEmpty() ? null : names.get(0); }
                public List<String> head(int n) { return names.subList(0, n); }
                static int count(List<? extends CharSequence> xs) { return xs.size(); }
                public int counted() { return count(names); }
                static int total(Collection<? extends CharSequence> xs) { return xs.size(); }
                public int totalled() { return total(names); }
                public List<String> view() { return Collections.unmodifiableList(names); }
                public static void main(String[] args) {
                    Lists l = new Lists();
                    l.addAll(List.of("b", "a", "c"));
                    System.out.println(l.first() + " " + l.head(2) + " " + l.names().size());
                }
            }
            """;

    /** The library option lists=ilist: Java's List is C#'s IList, as sharpen has it; ArrayList stays List. */
    @Test
    public void listsAsIList() {
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.choose("lists=ilist"));
        String cs = csharp(LISTS);
        contains(cs, "public IList<string> Names { get; } = new List<string>();");
        contains(cs, "public void AddAll(IList<string> more) {");
        contains(cs, "Names.AddAll(more);");
        contains(cs, "public IList<string> Head(int n) => Names.SubList(0, n);");
        // List<? extends CharSequence> is IReadOnlyList, which no IList is: the list as one
        contains(cs, "Count(Names.AsReadOnlyList())");
        // Collection<? extends CharSequence> is IReadOnlyCollection, which no IList is either (iText's insertChildren)
        contains(cs, "Total(Names.AsReadOnlyList())");
        // not a library method's argument, which its rule may give back as the result: an IList is expected there
        assertEquals(2, cs.split("AsReadOnlyList", -1).length - 1, cs);
        assertFalse(cs.contains("AddRange"), cs);
    }

    /**
     * The library option sets=icollection: Java's Set is C#'s ICollection, as sharpen has it; add as a value asks the
     * set (false for an element it has), addAll and retainAll as statements are the compatibility library's. Java's run
     * and .NET's print the same.
     */
    @Test
    public void setsAsICollection() {
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.choose("sets=icollection"));
        String cs = behaves("setsAsICollection", """
                package org.example.policies;
                import java.util.HashSet;
                import java.util.List;
                import java.util.Set;
                public class SetsAsCollections {
                    static Set<String> union(Set<String> a, Set<String> b) {
                        Set<String> u = new HashSet<>(a);
                        u.addAll(b);
                        return u;
                    }
                    public static void main(String[] args) {
                        Set<String> s = new HashSet<>();
                        boolean first = s.add("x");
                        boolean again = s.add("x");
                        Set<String> u = union(s, Set.of("y"));
                        u.retainAll(List.of("y"));
                        System.out.println(first + " " + again + " " + s.size() + " " + u.size());
                    }
                }
                """);
        contains(cs, "static ICollection<string> Union(ICollection<string> a, ICollection<string> b)");
        contains(cs, "s.AddReturning(\"x\")");
        assertFalse(cs.contains("UnionWith") || cs.contains("IntersectWith") || cs.contains("ISet<"), cs);
    }

    /**
     * The library option iterators=ienumerator: Java's Iterator is .NET's IEnumerator, as sharpen has it; an Iterable's
     * iterator() is its GetEnumerator(), hasNext and next keep Java's protocol (hasNext twice moves on once). Java's run
     * and .NET's print the same.
     */
    @Test
    public void iteratorsAsIEnumerator() {
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.choose("iterators=ienumerator"));
        String cs = behaves("iteratorsAsIEnumerator", """
                package org.example.policies;
                import java.util.ArrayList;
                import java.util.Iterator;
                import java.util.List;
                public class Parts implements Iterable<String> {
                    private final List<String> list = new ArrayList<>();
                    Parts add(String s) { list.add(s); return this; }
                    @Override
                    public Iterator<String> iterator() { return list.iterator(); }
                    static String joined(Iterator<String> it) {
                        StringBuilder sb = new StringBuilder();
                        while (it.hasNext() && it.hasNext()) sb.append(it.next());
                        return sb.toString();
                    }
                    public static void main(String[] args) {
                        Parts p = new Parts().add("a").add("b").add("c");
                        int n = 0;
                        for (String s : p) n += s.length();
                        System.out.println(joined(p.iterator()) + " " + n);
                    }
                }
                """);
        contains(cs, "public IEnumerator<string> GetEnumerator() => list.GetEnumerator();");
        contains(cs, "static string Joined(IEnumerator<string> it)");
        contains(cs, "it.HasNext()");
        assertFalse(cs.contains("IJavaIterator") || cs.contains("AsEnumerator"), cs);
    }

    /**
     * iterators=ienumerator: an interface of the program that extends Iterable declares no Iterator() of its own,
     * its implementations' iterator() being IEnumerable's GetEnumerator() (iText's IAttributes and AttributesStub).
     */
    @Test
    public void iterableInterfaceAsIEnumerable() {
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.choose("iterators=ienumerator"));
        String cs = behaves("iterableInterfaceAsIEnumerable", """
                package org.example.policies;
                import java.util.ArrayList;
                import java.util.Collections;
                import java.util.Iterator;
                import java.util.List;
                public class Holder {
                    interface Named extends Iterable<String> {
                        int size();
                    }
                    static class Empty implements Named {
                        @Override
                        public int size() { return 0; }
                        @Override
                        public Iterator<String> iterator() { return Collections.<String>emptyIterator(); }
                    }
                    static class Stub implements Named {
                        private final List<String> list = new ArrayList<>(List.of("x", "yz"));
                        @Override
                        public int size() { return list.size(); }
                        @Override
                        public Iterator<String> iterator() { return list.iterator(); }
                    }
                    public static void main(String[] args) {
                        Named named = new Stub();
                        int n = 0;
                        for (String s : named) n += s.length();
                        for (String s : new Empty()) n += 10;
                        System.out.println(named.size() + " " + n);
                    }
                }
                """);
        contains(cs, "public IEnumerator<string> GetEnumerator() => list.GetEnumerator();");
        contains(cs, "System.Collections.IEnumerator System.Collections.IEnumerable.GetEnumerator() => ((IEnumerable<string>) this).GetEnumerator();");
        contains(cs, "Enumerable.Empty<string>().GetEnumerator()");
        assertFalse(cs.contains("IJavaIterator") || cs.contains("AsEnumerator") || cs.contains("Iterator()"), cs);
    }

    /**
     * iterators=ienumerator: a class of the program that implements Iterator (iText's ReversedCharsIterator) is an
     * IEnumerator over its own hasNext() and next(), as sharpen's hand-written one; used as a Java iterator, through its
     * interface, and by its own methods. Java's run and .NET's print the same.
     */
    @Test
    public void ownIteratorAsIEnumerator() {
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.choose("iterators=ienumerator"));
        String cs = behaves("ownIteratorAsIEnumerator", """
                package org.example.policies;
                import java.util.Iterator;
                public class Range implements Iterator<Integer> {
                    private int at;
                    private final int end;
                    Range(int from, int end) { this.at = from; this.end = end; }
                    @Override public boolean hasNext() { return at < end; }
                    @Override public Integer next() { return at++; }
                    static int sum(Iterator<Integer> it) {
                        int s = 0;
                        while (it.hasNext()) s += it.next();
                        return s;
                    }
                    public static void main(String[] args) {
                        Range own = new Range(0, 3);
                        int first = own.next();
                        System.out.println(sum(new Range(1, 5)) + " " + first + " " + own.hasNext());
                    }
                }
                """);
        contains(cs, "public sealed class Range : IEnumerator<int> {");
        contains(cs, "public bool MoveNext() { if (!HasNext()) return false; Current = Next(); return true; }");
    }

    /** ADAPTER: an interface with a lambda adapter; OPEN: no class sealed, every method virtual. */
    @Test
    public void adapterOpen() {
        policy = new CSharpProgram.Policy(CSharpProgram.FunctionalInterfaces.ADAPTER, CSharpProgram.Inheritance.OPEN);
        assertAdapterOpen(csharp(SHAPES));
    }

    /** Without a program ({@link CSharpProgram#NONE}) nothing is known of the other files: ADAPTER and OPEN. */
    @Test
    public void withoutProgram() {
        assertAdapterOpen(csharpWithoutProgram(SHAPES));
    }

    private static void assertAdapterOpen(String cs) {
        contains(cs, "internal interface IArea {");
        contains(cs, "internal sealed class AreaLambda(Func<double, double> f) : IArea { public double Of(double side) => f(side); }");
        contains(cs, "Total(sides, new AreaLambda(s => s * s))");
        contains(cs, "public class Square {");
        contains(cs, "public virtual double Side() => 1;");
        contains(cs, "protected internal virtual int Corners() => 4;");
        contains(cs, "internal class Hidden { internal virtual int N() => 0; }");
    }

    /**
     * {@link CSharpFacts#of}: the modification analysis's verdict makes a parameter read-only; without a nullability
     * analysis, C#'s nullable reference types stay off. {@link CSharpFacts#STORED_NULL_MARKED} enables them.
     */
    @Test
    public void facts() {
        policy = CSharpProgram.Policy.DEFAULT.withFacts(CSharpFacts.of(NullabilityFacts.NONE, p -> true));
        String cs = csharp(SHAPES);
        contains(cs, "internal static double Total(IReadOnlyList<double> sides, Area area) {");
        assertFalse(CSharpFacts.of(NullabilityFacts.NONE, p -> true).nullabilityAnalysed());
        assertFalse(CSharpFacts.STORED.nullabilityAnalysed());
        assertTrue(CSharpFacts.STORED_NULL_MARKED.nullabilityAnalysed());
    }

    /** A project file for a null-marked translation enables C#'s nullable reference types. */
    @Test
    public void nullableProjectFile() {
        contains(CSharpLibraries.DEFAULT.projectFile("net10.0", true), "<Nullable>enable</Nullable>");
        contains(CSharpLibraries.DEFAULT.projectFile("net10.0", false), "<Nullable>disable</Nullable>");
    }
}
