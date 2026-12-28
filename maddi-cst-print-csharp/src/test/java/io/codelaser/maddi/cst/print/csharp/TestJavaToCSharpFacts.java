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

import java.util.List;
import java.util.Set;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.type.NullableState;
import io.codelaser.maddi.cst.api.variable.LocalVariable;
import io.codelaser.maddi.cst.print.translate.PrintMessage;

/**
 * The analyses' facts in the printing ({@link CSharpFacts}): read-only parameters, nullable declarations and the
 * {@code !} of a nullable context, dictionary keys as {@code notnull}, parameter preconditions. Each test writes its samples' translations to {@code build/csharp-samples/}.
 */
public class TestJavaToCSharpFacts extends CommonJavaToCSharp {

    @Language("java")
    private static final String FACTS = """
            package org.example.facts;
            import java.util.ArrayList;
            import java.util.HashMap;
            import java.util.List;
            import java.util.Map;
            public class Catalog {
                private final List<String> names = new ArrayList<>();
                private String description;
                private List<String> stored;
                int score(List<String> items, Map<String, Integer> weights) {
                    int n = 0;
                    for (String s : items) {
                        if (items.contains(s) && weights.get(s) != null) n += weights.get(s);
                    }
                    return n + items.indexOf("x");
                }
                void addAll(List<String> more) { names.addAll(more); }
                void keep(List<String> list) { this.stored = list; }
                String find(String key) {
                    String d = description;
                    return key.isEmpty() ? null : d;
                }
                int size(Map<String, Integer> table) { return table.size(); }
                int sizeOf(Map<String, Integer> given) { return size(given); }
                int width(Map<String, Integer> sized) { return sized.size(); }
                int fresh() { return width(new HashMap<>()); }
                int length() { return find("k").length() + description.length(); }
                void collect(List<String> out) { out.add(find("k")); out.add(description); }
                boolean has(List<String> l) { return l.contains(description) || l.contains(null); }
                String[] pair() {
                    String[] a = { description, null };
                    a[1] = null;
                    return a;
                }
                String either(boolean b) { return b ? description : null; }
                Object cast() { return (CharSequence) find("k"); }
                int unbox(Map<String, Integer> m, List<Integer> l, Integer boxed, Integer checked) {
                    int a = m.get("k");
                    int b = l.get(0);
                    int c = boxed;
                    return checked == null ? a : a + b + c + checked;
                }
                void put(Map<Integer, String> byId, Integer id) { byId.put(id, description); }
                static <T> T ensure(T maybe) {
                    if (maybe == null) throw new IllegalArgumentException();
                    return maybe;
                }
                void over(String s) { }
                void over(Integer i) { }
                void callOver() { over((String) null); }
                int printed(Object o) { return o.toString().length(); }
                static class Holder<T> {
                    T held;
                    T held() { return held; }
                }
            }
            """;

    /** The analysis's verdicts as a client supplies them: these parameters unmodified, these declarations nullable. */
    private static final CSharpFacts CATALOG_FACTS = new CSharpFacts() {
        @Override
        public boolean unmodified(ParameterInfo parameter) {
            return Set.of("items", "weights", "more", "list", "table", "sized").contains(parameter.name());
        }

        @Override
        public NullableState nullable(ParameterInfo parameter) {
            return "maybe".equals(parameter.name()) ? NullableState.NULLABLE
                    : NullableState.UNSPECIFIED;
        }

        @Override
        public NullableState nullable(FieldInfo field) {
            return "description".equals(field.name()) || "held".equals(field.name())
                    ? NullableState.NULLABLE
                    : NullableState.UNSPECIFIED;
        }

        @Override
        public NullableState nullable(MethodInfo method) {
            // Map.get as an annotated JDK has it
            return "find".equals(method.name()) || "get".equals(method.name())
                                                   && "java.util.Map".equals(method.typeInfo().fullyQualifiedName())
                    ? NullableState.NULLABLE
                    : NullableState.UNSPECIFIED;
        }
    };

    /**
     * A collection parameter the method does not modify is read-only, when its uses allow (a stored one is not); the
     * calls on it are a read-only collection's. A declaration that may be null is T?.
     */
    @Test
    public void facts() {
        policy = CSharpProgram.Policy.DEFAULT.withFacts(CATALOG_FACTS);
        String cs = translate("Catalog", FACTS);
        contains(cs, "using System.Linq;");
        contains(cs, "private string? description;");
        contains(cs, "internal int Score(IReadOnlyList<string> items, IReadOnlyDictionary<string, int> weights) {");
        contains(cs, "if (items.Contains(s) && (weights.ContainsKey(s) ? weights[s] : (int?) null) != null)");
        contains(cs, "return n + JavaCollections.IndexOf(items, \"x\");");
        contains(cs, "internal void AddAll(IReadOnlyList<string> more)");
        contains(cs, "internal void Keep(List<string> list) { this.stored = list; }");
        contains(cs, "internal string? Find(string key)");
        // a caller's IDictionary is no IReadOnlyDictionary; a Dictionary is
        contains(cs, "internal int Size(IDictionary<string, int> table)");
        contains(cs, "internal int Width(IReadOnlyDictionary<string, int> sized)");
        contains(cs, "string d = description;");
    }

    /**
     * A superclass's method that implements a subclass's interface method is of its override family: the interface's
     * parameter is read-only only when the superclass's is ({@code Scoring.Collect} keeps the {@code ISet} that
     * {@code Base.Collect} adds to, CS0535 otherwise). A nullable {@code BigInteger}, C#'s struct, is
     * {@code BigInteger?} in its whole override family ({@link CSharpValueNulls}): {@code Nullable<BigInteger>} on one
     * side only would no longer override; and its {@code big != null} would always be true.
     */
    @Test
    public void inheritedFamilyAndStructs() {
        policy = CSharpProgram.Policy.DEFAULT.withFacts(new CSharpFacts() {
            @Override
            public boolean unmodified(ParameterInfo parameter) {
                return parameter.methodInfo().typeInfo().isInterface();
            }

            @Override
            public NullableState nullable(ParameterInfo parameter) {
                return "big".equals(parameter.name()) ? NullableState.NULLABLE : NullableState.UNSPECIFIED;
            }
        });
        String cs = translate("Streams", """
                package a;
                import java.math.BigInteger;
                import java.util.Set;
                class Streams {
                    interface Scoring { void collect(Set<String> set); int size(); }
                    abstract static class Base { public abstract void collect(Set<String> set); }
                    static class Leaf extends Base { public void collect(Set<String> set) { set.add("leaf"); } }
                    static final class Score extends Leaf implements Scoring { public int size() { return 0; } }
                    abstract static class Range { abstract boolean contains(BigInteger big); }
                    static final class Big extends Range { boolean contains(BigInteger big) { return big != null; } }
                    abstract static class Generic<T> { abstract boolean has(T value); }
                    static final class BigGeneric extends Generic<BigInteger> {
                        boolean has(BigInteger big) { return big != null; }
                    }
                }
                """);
        contains(cs, "void Collect(ISet<string> set);");
        contains(cs, "public override void Collect(ISet<string> set) { set.Add(\"leaf\"); }");
        assertFalse(cs.contains("IReadOnlySet"), cs);
        contains(cs, "internal abstract bool Contains(BigInteger? big);");
        contains(cs, "internal override bool Contains(BigInteger? big) => big != null;");
        // a generic method's override is of the type argument itself: BigInteger, not BigInteger?
        contains(cs, "internal override bool Has(BigInteger big)");
    }

    /**
     * An override of a library's {@code T next()} prints as the supertype's argument does, {@code int} for
     * {@code Iterator<Integer>}'s {@code IJavaIterator<int>}: its boxed value is cast, with the assertion the nullable
     * field needs.
     */
    @Test
    public void boxedOverrideCast() {
        policy = CSharpProgram.Policy.DEFAULT.withFacts(new CSharpFacts() {
            @Override
            public NullableState nullable(FieldInfo field) {
                return "current".equals(field.name()) ? NullableState.NULLABLE : NullableState.UNSPECIFIED;
            }

            @Override
            public boolean nullabilityAnalysed() {
                return true;
            }
        });
        String cs = translate("Ints", """
                package a;
                import java.util.Iterator;
                class Ints implements Iterator<Integer> {
                    private Integer current;
                    Ints(Integer first) { this.current = first; }
                    public boolean hasNext() { return current != null; }
                    public Integer next() { return current; }
                }
                """);
        contains(cs, "private readonly int? current;");
        contains(cs, "public int Next() => (int) current!;");
    }

    /**
     * A private collection field no code adds to or removes from ({@code structurallyUnmodified}) is read-only,
     * {@code IReadOnlyList<T>}, where its uses allow: iterated, read by a library, passed where any enumerable goes.
     * Not one that is returned, nor one a view is taken of that another view or a program method sees (a removal
     * through {@code iterator()} is one the analysis may miss); a view that is only iterated or read is a read.
     * A read-only parameter stored in it converts; so does a {@code List<T>}, C#'s class.
     */
    @Test
    public void readOnlyFields() {
        policy = CSharpProgram.Policy.DEFAULT.withFacts(new CSharpFacts() {
            @Override
            public boolean structurallyUnmodified(FieldInfo field) {
                return Set.of("names", "weights", "kept", "viewed", "stored").contains(field.name());
            }

            @Override
            public boolean unmodified(ParameterInfo parameter) {
                return "initial".equals(parameter.name());
            }
        });
        String cs = translate("Registry", """
                package a;
                import java.util.ArrayList;
                import java.util.HashMap;
                import java.util.List;
                import java.util.Map;
                class Registry {
                    private final List<String> names = new ArrayList<>();
                    private final Map<String, Integer> weights = new HashMap<>();
                    private final List<String> kept = new ArrayList<>();
                    private final List<String> viewed = new ArrayList<>();
                    private final List<String> stored;
                    Registry(List<String> initial) { this.stored = initial; }
                    int count(String x) {
                        int n = 0;
                        for (String s : names) n++;
                        return n + names.size() + (names.contains(x) ? 1 : 0);
                    }
                    int weight(String k) {
                        int total = 0;
                        for (Map.Entry<String, Integer> e : weights.entrySet()) total += e.getValue();
                        for (String key : weights.keySet()) total++;
                        return total + weights.getOrDefault(k, 0);
                    }
                    List<String> allKept() { return kept; }
                    void prune() { viewed.iterator().remove(); }
                    int storedCount() { return stored.size(); }
                }
                """);
        contains(cs, "private readonly IReadOnlyList<string> names = new List<string>();");
        contains(cs, "private readonly IReadOnlyDictionary<string, int> weights = new Dictionary<string, int>();");
        contains(cs, "private readonly IReadOnlyList<string> stored;");
        contains(cs, "internal Registry(IReadOnlyList<string> initial) { this.stored = initial; }");
        // returned, through the property its getter became, which no code changes either
        contains(cs, "internal IReadOnlyList<string> AllKept { get; } = new List<string>();");
        assertFalse(cs.contains("IReadOnlyList<string> viewed"), cs);
        contains(cs, "names.Contains(x)");
    }

    /**
     * A method's result is read-only where it returns only read-only fields or the library's unmodifiable values
     * ({@code List.of}), and each call of it is a read: a library's method that adds and removes nothing, a
     * {@code foreach}, a read-only parameter. Not one that returns a fresh list (no verdict says nothing is added
     * to it), nor one whose caller adds to the result, which keeps the field it returns as Java declares it.
     */
    @Test
    public void readOnlyResults() {
        policy = CSharpProgram.Policy.DEFAULT.withFacts(new CSharpFacts() {
            @Override
            public boolean structurallyUnmodified(FieldInfo field) {
                return Set.of("items", "other").contains(field.name());
            }

            @Override
            public boolean structurallyNonModifying(MethodInfo method) {
                return Set.of("size", "contains", "get").contains(method.name());
            }

            @Override
            public boolean unmodifiableResult(MethodInfo method) {
                return "of".equals(method.name());
            }
        });
        String cs = translate("Catalog", """
                package a;
                import java.util.ArrayList;
                import java.util.List;
                class Catalog {
                    private final List<String> items = new ArrayList<>();
                    private final List<String> other = new ArrayList<>();
                    List<String> items() { return items; }
                    List<String> fixed(boolean empty) { return empty ? null : List.of("a", "b"); }
                    List<String> letters() { return List.of("x"); }
                    List<String> copied() { return new ArrayList<>(items); }
                    List<String> others() { return other; }
                    int count(String x) {
                        int n = 0;
                        for (String s : items()) n++;
                        return n + letters().size() + (letters().contains(x) ? 1 : 0) + copied().size();
                    }
                    void grow(Catalog c) { c.others().add("x"); }
                }
                """);
        // the getter and its field are one property
        contains(cs, "internal IReadOnlyList<string> Items { get; } = new List<string>();");
        contains(cs, "internal IReadOnlyList<string> Fixed(bool empty) => empty ? null : (new List<string> { \"a\", \"b\" });");
        contains(cs, "internal IReadOnlyList<string> Letters()");
        contains(cs, "internal List<string> Copied()");
        contains(cs, "internal List<string> Others { get; } = new List<string>();");
        contains(cs, "Letters().Contains(x)");
    }

    @Language("java")
    private static final String KEYS = """
            package org.example.keys;
            import java.util.HashMap;
            import java.util.Map;
            import java.util.TreeMap;
            public class Index<K, V> {
                private final Map<K, V> byKey = new HashMap<>();
                public static <A extends Comparable<A>, B> TreeMap<A, B> sorted(Map<A, B> m) { return new TreeMap<>(m); }
                public <C> Map<C, V> copy(C first) { Map<C, V> m = new HashMap<>(); return m; }
                public <D> int size(Map<D, V> m) { return m.size(); }
                static <E, F> Map<E, F> group(java.util.function.Function<? super F, ? extends E> key) {
                    return keyed(key);
                }
                static <G, H> Map<G, H> keyed(java.util.function.Function<? super H, ? extends G> key) {
                    return new HashMap<>();
                }
                static <M, N> Map<M, N> orEmpty(Map<M, N> m) { return m == null ? Map.of() : m; }
                static <Q> Map<Q, String> fresh(Object hint) { Map<Q, String> m = new HashMap<>(); return m; }
                static <R> Map<R, String> made() { return fresh(null); }
                static class Sub<S, U> extends Index<S, U> { }
                static class Plain<P> { P value; }
            }
            """;

    /**
     * In a nullable context, a type parameter that is a dictionary's key is {@code where K : notnull}, as C#'s
     * Dictionary wants (CS8714), and so is one passed where such a key is expected; IDictionary takes any key.
     */
    @Test
    public void notNullKeys() {
        policy = CSharpProgram.Policy.DEFAULT.withFacts(new CSharpFacts() {
            @Override
            public boolean nullabilityAnalysed() {
                return true;
            }
        });
        String cs = translate("Index", KEYS);
        contains(cs, "public class Index<K, V> where K : notnull {");
        contains(cs, "where A : notnull, IComparable<A>");
        contains(cs, "Copy<C>(C first) where C : notnull");
        contains(cs, "class Sub<S, U> : Index<S, U> where S : notnull {");
        // through a wildcard: E is passed as ? extends G
        contains(cs, "where E : notnull");
        contains(cs, "where G : notnull");
        // Map.of() is a new Dictionary
        contains(cs, "where M : notnull");
        // through a call's result, which C# gets written as a type argument: Fresh<R>(null)
        contains(cs, "where Q : notnull");
        contains(cs, "where R : notnull");
        assertFalse(cs.contains("where D : notnull"), cs);
        assertFalse(cs.contains("where P : notnull"), cs);
        assertFalse(cs.contains("where V : notnull"), cs);
    }

    @Language("java")
    private static final String ADAPTERS = """
            package org.example.adapt;
            import java.util.ArrayList;
            import java.util.List;
            class Adapters {
                interface Provider { String get(String external, String internal); }
                static class Console implements Provider {
                    public String get(String external, String internal) {
                        return internal == null ? external.trim() : null;
                    }
                }
                static String use(Provider p) { return p.get("a", null); }
                static String go() { return use((e, i) -> e); }
                interface Mapper<A> { int map(A any); }
                static class Length implements Mapper<String> { public int map(String any) { return any == null ? 0 : 1; } }
                static int count(Mapper<String> m) { return m.map(null) + count(s -> 2); }
                static class Node implements Comparable<Node> {
                    final String name;
                    Node(String name) { this.name = name; }
                    @Override
                    public int compareTo(Node o) { return name.compareTo(o.name); }
                }
                static void sort(List<Node> nodes) { nodes.sort(null); }
            }
            """;

    /**
     * The analysis's verdicts on a functional interface's own method reach its lambda adapter: the interface declares
     * {@code string? Get(string external, string? internal)}, and the adapter implements it with the same types
     * (CS8767, CS8766). A {@code compareTo(Node o)} whose parameter is non-null does not implement C#'s {@code
     * IComparable<Node>.CompareTo(Node? other)}: an explicit bridge does, asserting as Java's compareTo of null throws.
     */
    @Test
    public void adapterVerdicts() {
        policy = CSharpProgram.Policy.DEFAULT.withFacts(new CSharpFacts() {
            @Override
            public boolean nullabilityAnalysed() {
                return true;
            }

            @Override
            public NullableState nullable(MethodInfo method) {
                return "get".equals(method.name()) ? NullableState.NULLABLE : NullableState.UNSPECIFIED;
            }

            @Override
            public NullableState nullable(ParameterInfo parameter) {
                return "internal".equals(parameter.name()) || "any".equals(parameter.name()) ? NullableState.NULLABLE
                        : NullableState.NONNULL;
            }
        });
        String cs = translate("Adapters", ADAPTERS);
        contains(cs, "string? Get(string external, string? @internal);");
        contains(cs, "sealed class ProviderLambda(Func<string, string?, string?> f) : IProvider { public string? "
                     + "Get(string external, string? @internal) => f(external, @internal); }");
        // a type parameter's verdict stays out of the adapter: Func<A?, int> would not take a method group of A
        contains(cs, "sealed class MapperLambda<A>(Func<A, int> f) : IMapper<A> { public int Map(A any) => f(any); }");
        contains(cs, "public int CompareTo(Node o) => string.CompareOrdinal(name, o.name);");
        contains(cs, "int IComparable<Node>.CompareTo(Node? other) => CompareTo(other!);");
    }

    @Language("java")
    private static final String PROPERTIES = """
            package org.example.props;
            import java.util.List;
            class Switches {
                static class Edge { String dest = ""; }
                static class Switch {
                    private Edge defaultEdge;
                    Switch(boolean b) { if (b) defaultEdge = new Edge(); }
                    Edge getDefaultEdge() { return defaultEdge; }
                }
                static String destination(Switch s) { return s.getDefaultEdge().dest; }
                static boolean has(List<Edge> edges, Switch s) { return edges.contains(s.getDefaultEdge()); }
                interface Candidate { }
                static class StringCandidate implements Candidate { }
                interface Recognizer { Candidate recognize(String s); }
                static class StringRecognizer implements Recognizer {
                    public StringCandidate recognize(String s) { return s.isEmpty() ? null : new StringCandidate(); }
                }
            }
            """;

    /**
     * A getter printed as its field's property is read with the field's verdict, which the property is declared with:
     * {@code s.DefaultEdge!.dest} (CS8602), {@code Contains(s.DefaultEdge!)} (CS8604), whatever the analysis says of the
     * getter. A covariant override's bridge to the interface's member returns that member's {@code T?} (CS8603).
     */
    @Test
    public void propertiesAndBridges() {
        policy = CSharpProgram.Policy.DEFAULT.withFacts(new CSharpFacts() {
            @Override
            public boolean nullabilityAnalysed() {
                return true;
            }

            @Override
            public NullableState nullable(FieldInfo field) {
                return "defaultEdge".equals(field.name()) ? NullableState.NULLABLE : NullableState.UNSPECIFIED;
            }

            @Override
            public NullableState nullable(MethodInfo method) {
                return "recognize".equals(method.name()) ? NullableState.NULLABLE : NullableState.UNSPECIFIED;
            }
        });
        String cs = translate("Switches", PROPERTIES);
        contains(cs, "Edge? DefaultEdge");
        contains(cs, "s.DefaultEdge!.dest");
        contains(cs, "Contains(s.DefaultEdge!)");
        contains(cs, "ICandidate? IRecognizer.Recognize(string s) => Recognize(s);");
    }

    @Language("java")
    private static final String PRECONDITION = """
            package org.example.pre;
            class P {
                interface Visitor { void visit(String n); }
                static class Printer implements Visitor {
                    public void visit(String n) { System.out.println(n.length()); }
                }
                static String find(String k) { return k.isEmpty() ? null : k; }
                static void go(Visitor v, String k) {
                    v.visit(find(k));
                }
            }
            """;

    /**
     * CodeLaser/maddi#125: a parameter the analysis declares non-null as a precondition of its override family is
     * non-nullable on the interface and the override alike; a caller that may pass null says {@code !}, which does
     * not throw, so the method throws on the null as Java's does. An INFO message at each declaration; no
     * {@code ArgumentNullException.ThrowIfNull}.
     */
    @Test
    public void preconditionNonNull() {
        policy = CSharpProgram.Policy.DEFAULT.withFacts(new CSharpFacts() {
            @Override
            public NullableState nullable(MethodInfo method) {
                return "find".equals(method.name()) ? NullableState.NULLABLE
                        : NullableState.UNSPECIFIED;
            }

            @Override
            public boolean preconditionNonNull(ParameterInfo parameter) {
                return "n".equals(parameter.name());
            }

            @Override
            public boolean nullabilityAnalysed() {
                return true;
            }
        });
        Translation translation = translation(PRECONDITION);
        String cs = translation.csharp();
        contains(cs, "void Visit(string n);");
        contains(cs, "public void Visit(string n)");
        contains(cs, "v.Visit(Find(k)!);");
        assertFalse(cs.contains("ThrowIfNull"), cs);
        List<PrintMessage<CSharpPrintCode>> preconditions = translation.messages().stream()
                .filter(m -> m.code() == CSharpPrintCode.PRECONDITION_NON_NULL).toList();
        assertEquals(List.of(3, 5),
                preconditions.stream().map(PrintMessage::line).distinct().sorted().toList(), translation.messages().toString());
        assertTrue(preconditions.stream()
                .allMatch(m -> m.severity() == PrintMessage.Severity.INFO), preconditions.toString());
    }

    /**
     * With the program's nullability analysed, C# checks it: a local's reference type is T?, as var's is, and a
     * dereference of a value that may be null has a {@code !}.
     */
    @Test
    public void nullabilityAnalysed() {
        policy = CSharpProgram.Policy.DEFAULT.withFacts(new CSharpFacts() {
            @Override
            public NullableState nullable(FieldInfo field) {
                return CATALOG_FACTS.nullable(field);
            }

            @Override
            public NullableState nullable(MethodInfo method) {
                return CATALOG_FACTS.nullable(method);
            }

            @Override
            public NullableState nullable(ParameterInfo parameter) {
                return CATALOG_FACTS.nullable(parameter);
            }

            @Override
            public boolean nullabilityAnalysed() {
                return true;
            }
        });
        String cs = translate("Catalog", FACTS);
        contains(cs, "private string? description;");
        contains(cs, "string? d = description;");
        contains(cs, "int n = 0;");
        // a dereference of a value that may be null: Java throws there, C# too, and ! says so
        contains(cs, "Find(\"k\")!.Length + description!.Length");
        // a value that may be null into a non-null parameter, a list's element here
        contains(cs, "@out.Add(Find(\"k\")!);");
        contains(cs, "@out.Add(description!);");
        // Java's contains(Object) takes null, C#'s Contains(T) not: it is asserted whatever the hints
        contains(cs, "l.Contains(description!) || l.Contains(null!)");
        // an array's elements are not nullable in C#: the null they hold, as in Java, is asserted
        contains(cs, "{ description!, null! }");
        contains(cs, "a[1] = null!;");
        // a method whose result the analysis does not find nullable
        contains(cs, "(b ? description : null)!");
        // a cast keeps the null of a value that may be null
        contains(cs, "(string?) Find(\"k\")");
        // unboxing throws on null, in C# as in Java: an Integer is C#'s int? whatever its declaration's verdict
        contains(cs, "int a = (int) m.GetValueOrNull(\"k\")!;");
        contains(cs, "int b = (int) l[0];");
        contains(cs, "int c = (int) boxed!;");
        // a boxed key is unboxed into Dictionary<int, string>'s K: its cast asserts it, once
        contains(cs, "byId[(int) id!] = description!;");
        // a nullable parameter of a type parameter's type: T is inferred without ?, the result is not null
        contains(cs, "internal static T Ensure<T>(T? maybe) {");
        // a cast of null, which picks an overload, keeps the null
        contains(cs, "Over((string?) null);");
        // Java's o.toString() is JavaString.ValueOf(o), a string: C#'s object.ToString() is string?, which needed a !
        contains(cs, "JavaString.ValueOf(o).Length");
        // a class's type parameter takes the ? of a nullable declaration
        contains(cs, "internal T? Held { get; }");
    }

    @Language("java")
    private static final String LIBRARY_NULLS = """
            package org.example.lib;
            import java.util.Deque;
            import java.util.List;
            import java.util.Map;
            import java.util.Optional;
            class Lib {
                static int length(Map<String, String> m, String k) {
                    if (m.containsKey(k)) {
                        String v = m.get(k);
                        return v.length();
                    }
                    return 0;
                }
                @SuppressWarnings("unchecked")
                static <T> T attribute(Map<String, Object> m, String k) { return (T) m.get(k); }
                static List<String> values(List<String> keys, Map<String, String> m) {
                    return keys.stream().map(k -> m.get(k)).toList();
                }
                static int first(Deque<String> d) { return d.poll().length(); }
                static int index(Map<String, Integer> m, String k) {
                    if (m.containsKey(k)) {
                        int i = m.get(k);
                        return i;
                    }
                    return -1;
                }
                static Optional<String> find(List<String> l) { return l.stream().findFirst(); }
                static int found(List<String> l) { return find(l).get().length(); }
            }
            """;

    /**
     * A library member whose C# result is {@code T?} where Java's is not known to be nullable: the compatibility
     * library's {@code Map.Get} and {@code PollFirst} (a mapping file's {@code ->?}). Its value is asserted where it
     * goes into what is not nullable: a local the analysis finds not null after {@code containsKey}, a lambda's
     * result, a dereference, the operand of a cast to a method's type parameter, {@code (T) x!}. An Optional is
     * {@code T?}, whatever the analysis says of the Optional itself.
     */
    @Test
    public void nullableLibraryResults() {
        policy = CSharpProgram.Policy.DEFAULT.withFacts(new CSharpFacts() {
            @Override
            public NullableState nullable(MethodInfo method,
                    Element declaration,
                    LocalVariable variable) {
                return Set.of("v", "i").contains(variable.simpleName()) ? NullableState.NONNULL
                        : NullableState.NULLABLE;
            }

            @Override
            public boolean nullabilityAnalysed() {
                return true;
            }
        });
        String cs = translate("Lib", LIBRARY_NULLS);
        contains(cs, "string? v = m.Get(k)!;");
        contains(cs, "return v.Length;");
        contains(cs, "(T) m.Get(k)!;");
        contains(cs, "keys.Select(k => m.Get(k)!)");
        contains(cs, "d.PollFirst()!.Length");
        // a primitive local: the unboxing asserts, once
        contains(cs, "int i = (int) m.GetValueOrNull(k)!;");
        assertFalse(cs.contains("!!"), cs);
        // an empty Optional is null: Optional<T> is T?, and get() throws on it as Java's does, which C# then knows
        contains(cs, "internal static string? Find(List<string> l) => l.FirstOrDefault();");
        contains(cs, "(Find(l) ?? throw new InvalidOperationException(\"No value present\"))");
        contains(cs, ".Length;");
    }

    @Language("java")
    private static final String NULLABLE_FAMILY = """
            package org.example.family;
            import java.util.Iterator;
            class Selections {
                static abstract class Upcoming<S> implements Iterator<S> {
                    protected abstract S createUpcoming();
                    public boolean hasNext() { return true; }
                    public S next() { return createUpcoming(); }
                }
                static final class Filtering<S> extends Upcoming<S> {
                    private S last;
                    protected S createUpcoming() { return last; }
                }
                static abstract class Selection<S> implements Iterator<S> { }
                static final class Countdown extends Selection<String> {
                    public boolean hasNext() { return false; }
                    public String next() { return null; }
                }
            }
            """;

    /**
     * A method's result is nullable where an override's may be null: C# lets an override narrow T? to T, not widen
     * T to T? (CS8764), and the analysis decides each method alone.
     */
    @Test
    public void nullableFamily() {
        policy = CSharpProgram.Policy.DEFAULT.withFacts(new CSharpFacts() {
            @Override
            public NullableState nullable(MethodInfo method) {
                boolean nullable = "createUpcoming".equals(method.name()) && "Filtering".equals(method.typeInfo().simpleName())
                                   || "next".equals(method.name()) && "Countdown".equals(method.typeInfo().simpleName());
                return nullable ? NullableState.NULLABLE : NullableState.NONNULL;
            }

            @Override
            public boolean nullabilityAnalysed() {
                return true;
            }
        });
        String cs = translate("Selections", NULLABLE_FAMILY);
        contains(cs, "protected internal abstract S? CreateUpcoming();");
        contains(cs, "protected internal override S? CreateUpcoming() => last;");
        // the analysis has next() non-null: the call through the nullable base is asserted
        contains(cs, "public S Next() => CreateUpcoming()!;");
        // a compatibility interface's method, redeclared abstract, likewise
        contains(cs, "public abstract S? Next();");
    }

    @Language("java")
    private static final String NULLABLE_GROUPS = """
            package org.example.groups;
            import java.util.function.Function;
            import java.util.function.Supplier;
            class Replays {
                private Object last;
                Object replayed() { return last; }
                static Object initial() { return null; }
                Object peek() { return last; }
                Supplier<Object> fromThis() { return this::replayed; }
                static Supplier<Object> fromType() { return Replays::initial; }
                static Function<Replays, Object> unbound() { return Replays::peek; }
                Long tally() { return null; }
                static Function<Replays, Long> tallies() { return Replays::tally; }
            }
            """;

    /**
     * A method group of a nullable result where the delegate's is not (CS8621) is a lambda with !, where its receiver
     * is evaluated once anyway: a type, this, the lambda's own parameter.
     */
    @Test
    public void nullableGroups() {
        policy = CSharpProgram.Policy.DEFAULT.withFacts(new CSharpFacts() {
            @Override
            public NullableState nullable(MethodInfo method) {
                return Set.of("replayed", "initial", "peek").contains(method.name()) ? NullableState.NULLABLE
                        : NullableState.NONNULL;
            }

            @Override
            public boolean nullabilityAnalysed() {
                return true;
            }
        });
        String cs = translate("Replays", NULLABLE_GROUPS);
        contains(cs, "internal Func<object> FromThis() => () => this.Replayed()!;");
        contains(cs, "internal static Func<object> FromType() => () => Replays.Initial()!;");
        contains(cs, "internal static Func<Replays, object> Unbound() => (Replays p0) => p0.Peek()!;");
        // an unboxing cast, of C#'s long? (CS8629)
        contains(cs, "(Replays p0) => (long) p0.Tally()!;");
    }

    @Language("java")
    private static final String WIDENED_NULLS = """
            package org.example.widened;
            import java.util.function.Function;
            class Joiners {
                static final class Joiner<A, B> {
                    <P> Joiner(Function<A, P> left, Function<B, P> right) { }
                }
                static <A, B, P extends Comparable<P>> Joiner<A, B> lessThan(Function<A, P> left, Function<B, P> right) {
                    return new Joiner<>(left, right);
                }
            }
            """;

    /** A widened delegate's result, of a type parameter that may be null, into the delegate's object (CS8603): !. */
    @Test
    public void widenedNulls() {
        policy = CSharpProgram.Policy.DEFAULT.withFacts(new CSharpFacts() {
            @Override
            public boolean nullabilityAnalysed() {
                return true;
            }
        });
        String cs = translate("Joiners", WIDENED_NULLS);
        contains(cs, "new Joiner<A, B>(x0_ => left(x0_)!, x0_ => right(x0_)!)");
    }

    @Language("java")
    private static final String ERASED_NULLS = """
            package org.example.erased;
            import java.util.function.Supplier;
            class Collectors {
                interface TriFunction<A, B, C, R> { R apply(A a, B b, C c); }
                static final class Concat implements TriFunction<String, String, String, String> {
                    public String apply(String a, String b, String c) { return a + b + c; }
                }
                interface BiCollector<A, B, ResultContainer_, Result_> {
                    Supplier<ResultContainer_> supplier();
                    TriFunction<ResultContainer_, A, B, Runnable> accumulator();
                }
                static final class Count<A, B> implements BiCollector<A, B, int[], Integer> {
                    public Supplier<int[]> supplier() { return () -> new int[1]; }
                    public TriFunction<int[], A, B, Runnable> accumulator() {
                        return (c, a, b) -> { c[0]++; return () -> c[0]--; };
                    }
                }
                static <A, B, C, R> BiCollector<A, B, C, R> logged(BiCollector<A, B, C, R> collector) { return collector; }
                static <A, B> BiCollector<A, B, ?, Integer> count() { return new Count<>(); }
                static <A, B> BiCollector<A, B, ?, Integer> loggedCount() { return logged(count()); }
            }
            """;

    /**
     * An erasure adapter's lambda into a functional interface's adapter: its method of a type parameter, R? Apply(…),
     * may return null to C#, the delegate's result not (CS8603): !.
     */
    @Test
    public void erasedNulls() {
        policy = CSharpProgram.Policy.DEFAULT.withFacts(new CSharpFacts() {
            @Override
            public boolean nullabilityAnalysed() {
                return true;
            }
        });
        String cs = translate("Collectors", ERASED_NULLS);
        contains(cs, "new TriFunctionLambda<object, A, B, Action>((x0_, x1_, x2_) => f.Apply((ResultContainer_) x0_!, x1_, x2_)!)");
    }

    /** A bridge of an erased delegate passes the own member's null on, {@code f == null ? null : …}, not dereferenced (CS8602). */
    @Test
    public void nullableDelegateBridge() {
        policy = CSharpProgram.Policy.DEFAULT.withFacts(new CSharpFacts() {
            @Override
            public boolean nullabilityAnalysed() {
                return true;
            }

            @Override
            public NullableState nullable(MethodInfo method) {
                return "mapping".equals(method.name()) ? NullableState.NULLABLE : NullableState.NONNULL;
            }
        });
        String cs = translate("Joiners", """
                package a;
                import java.util.function.Function;
                class Joiners {
                    static final class Joiner<A> {
                        private final Function<A, Object> mapping;
                        Joiner(Function<A, Object> mapping) { this.mapping = mapping; }
                        Function<A, Object> mapping() { return mapping; }
                        Function<A, Object> mapping(int i) { return i == 0 ? mapping : null; }
                    }
                    static final class Holder {
                        final Joiner<?> j;
                        Holder(Joiner<?> j) { this.j = j; }
                        Object use() { return j.mapping(0) == null ? j.mapping() : null; }
                    }
                }
                """);
        contains(cs, "Func<object, object>? IJoiner.Mapping() { var f = Mapping(); return f == null ? null : x0_ => f((A) x0_!); }");
        contains(cs, "Func<object, object>? IJoiner.Mapping(int i) { var f = Mapping(i); return f == null ? null : x0_ => f((A) x0_!); }");
    }

    @Language("java")
    private static final String REASSIGNED_PARAMETERS = """
            package org.example.reassigned;
            class Chains {
                enum Kind { OPEN, CLOSED }
                static class Link {
                    Kind kind;
                    Link next;
                    Link next() { return next; }
                    Link self() { return this; }
                }
                static Link firstOpen(Link link) {
                    while (link != null && link.kind != Kind.OPEN) {
                        link = link.next();
                    }
                    return link;
                }
                static Link orNull(Link given) {
                    if (given.kind == Kind.CLOSED) given = null;
                    return given;
                }
                static Link same(Link own) {
                    own = own.self();
                    return own;
                }
                static Link skip(Link maybe) {
                    if (maybe != null) maybe = maybe.next();
                    return maybe;
                }
                static Kind reset(Kind kind) {
                    if (kind == Kind.OPEN) kind = null;
                    return kind;
                }
            }
            """;

    /**
     * A parameter's verdict is the caller's value; a null that the body assigns to one that is not nullable is
     * asserted (CS8600, CS8625), and its type stays T: fernflower's DecHelper.findIfHead (maddi-mod#9).
     */
    @Test
    public void reassignedParameters() {
        policy = CSharpProgram.Policy.DEFAULT.withFacts(new CSharpFacts() {
            @Override
            public NullableState nullable(ParameterInfo parameter) {
                return "maybe".equals(parameter.name()) ? NullableState.NULLABLE : NullableState.NONNULL;
            }

            @Override
            public NullableState nullable(MethodInfo method) {
                return Set.of("self", "same").contains(method.name()) ? NullableState.NONNULL : NullableState.NULLABLE;
            }

            @Override
            public boolean nullabilityAnalysed() {
                return true;
            }
        });
        String cs = translate("Chains", REASSIGNED_PARAMETERS);
        contains(cs, "FirstOpen(Link link)");
        contains(cs, "link = link.Next!;");
        contains(cs, "given = null!;");
        // the value is not null
        contains(cs, "own = own.Self();");
        // the parameter is nullable: its type has the ?
        contains(cs, "Skip(Link? maybe)");
        contains(cs, "maybe = maybe!.Next;");
        // an enum that a null reaches is Kind? already
        contains(cs, "Reset(Kind? kind)");
        contains(cs, "kind = null;");
    }

    /** A cast through object of a value that may be null goes through object? (CS8600). */
    @Test
    public void nullableCastThroughObject() {
        policy = CSharpProgram.Policy.DEFAULT.withFacts(new CSharpFacts() {
            @Override
            public boolean nullabilityAnalysed() {
                return true;
            }

            @Override
            public NullableState nullable(MethodInfo method) {
                return "mapping".equals(method.name()) ? NullableState.NULLABLE : NullableState.NONNULL;
            }
        });
        String cs = translate("Casts", """
                package a;
                import java.util.function.Function;
                class Casts {
                    interface Listener<S, T> { boolean on(S s); }
                    static Listener<?, ?> mapping() { return null; }
                    @SuppressWarnings("unchecked")
                    static <S> Listener<S, Object> typed() { return (Listener<S, Object>) mapping(); }
                }
                """);
        contains(cs, "(Listener<S, object>?) (object?) Mapping()");
    }

    /**
     * {@code addAll(int, …)} and {@code putAll} of a type parameter's values, which may be null, into a collection of
     * {@code Object}: the helpers' {@code T2 : T} says nothing of null (CS8631 otherwise).
     */
    @Test
    public void insertAllNullable() {
        policy = CSharpProgram.Policy.DEFAULT.withFacts(new CSharpFacts() {
            @Override
            public boolean nullabilityAnalysed() {
                return true;
            }
        });
        String cs = translate("Inserts", """
                package a;
                import java.util.List;
                import java.util.Map;
                class Inserts {
                    <T> void insert(List<Object> into, List<T> items) { into.addAll(0, items); }
                    <V> void merge(Map<String, Object> into, Map<String, V> from) { into.putAll(from); }
                }
                """);
        contains(cs, "into.InsertAll(0, items);");
        contains(cs, "into.PutAll(from);");
        assertTrue(nullableWarnings.isEmpty(), nullableWarnings + "\n" + cs);
    }

    /**
     * An unmodified parameter passed to super.addAll in a class that extends ArrayList stays a Collection: the call is
     * JavaArrayList's virtual AddAll, which takes an ICollection (fernflower's VBStyleCollection.addAllWithKey); the one
     * only iterated is read-only.
     */
    @Test
    public void readOnlyParameterIntoJavaArrayList() {
        policy = CSharpProgram.Policy.DEFAULT.withFacts(new CSharpFacts() {
            @Override
            public boolean unmodified(ParameterInfo parameter) {
                return true;
            }
        });
        String cs = translate("Keyed", """
                package a;
                import java.util.ArrayList;
                import java.util.Collection;
                import java.util.List;
                class Keyed<E, K> extends ArrayList<E> {
                    private final List<K> keys = new ArrayList<>();
                    @Override
                    public boolean addAll(Collection<? extends E> c) {
                        for (int i = c.size() - 1; i >= 0; i--) keys.add(null);
                        return super.addAll(c);
                    }
                    void addAllWithKey(Collection<E> elements, Collection<K> keys) {
                        int index = super.size();
                        for (K k : keys) index++;
                        super.addAll(elements);
                        this.keys.addAll(keys);
                    }
                }
                """);
        contains(cs, "void AddAllWithKey(ICollection<E> elements, IReadOnlyCollection<K> keys)");
        contains(cs, "base.AddAll(elements);");
    }

    /**
     * A wildcard interface declares a member's read-only parameter as the member has it: the bridge passes it on.
     */
    @Test
    public void readOnlyParameterInWildcardInterface() {
        policy = CSharpProgram.Policy.DEFAULT.withFacts(new CSharpFacts() {
            @Override
            public boolean unmodified(ParameterInfo parameter) {
                return "locations".equals(parameter.name());
            }
        });
        String cs = translate("Streams", """
                package a;
                import java.util.Set;
                import java.util.TreeSet;
                class Streams {
                    static final class Stream<S> {
                        private final Set<String> all = new TreeSet<>();
                        void addLocations(Set<String> locations) { all.addAll(locations); }
                    }
                    private final Stream<?> stream;
                    Streams(Stream<?> stream) { this.stream = stream; }
                    void add() { stream.addLocations(new TreeSet<>()); }
                }
                """);
        contains(cs, "internal void AddLocations(IReadOnlySet<string> locations);");
        contains(cs, "void IStream.AddLocations(IReadOnlySet<string> locations) => AddLocations(locations);");
    }

    /**
     * A delegate's parameter has the analysis's nullability, {@code object? entity} where a caller passes null; not
     * where a method reference converted to the delegate takes no null there (CS8622).
     */
    @Test
    public void delegateParameterNullable() {
        policy = CSharpProgram.Policy.DEFAULT.withFacts(new CSharpFacts() {
            @Override
            public boolean nullabilityAnalysed() {
                return true;
            }

            @Override
            public NullableState nullable(ParameterInfo parameter) {
                return parameter.methodInfo().typeInfo().isInterface() || "supplier".equals(parameter.name())
                        ? NullableState.NULLABLE : NullableState.NONNULL;
            }
        });
        String cs = translate("Lookups", """
                package a;
                class Lookups {
                    interface Getter { String get(Object entity); }
                    interface Mapper { String map(Object value); }
                    static String name(Object value) { return String.valueOf(value); }
                    static String read(Getter g) { return g.get(null); }
                    static String apply(Mapper m) { return m.map("x"); }
                    static String use() {
                        return read(e -> "e") + read((Object e) -> "t") + apply(Lookups::name) + run(Context::change)
                               + read(new Getter() { public String get(Object entity) { return "a"; } });
                    }
                    interface Impact { String impact(Context context, Object supplier); }
                    static final class Context { String change(Object supplier) { return "c"; } }
                    static String run(Impact i) { return i.impact(new Context(), null); }
                }
                """);
        contains(cs, "delegate string Getter(object? entity);");
        contains(cs, "delegate string Mapper(object value);");
        // an unbound reference: its receiver is not null, its lambda's typed parameters as the delegate has them
        contains(cs, "delegate string Impact(Context context, object? supplier);");
        contains(cs, "(Context p0, object? p1) => p0.Change(p1)");
        // a lambda Java types: as the delegate types it
        contains(cs, "Read((object? e) => \"t\")");
        contains(cs, "Read((object? entity) => \"a\")");
        assertTrue(nullableWarnings.isEmpty(), nullableWarnings + "\n" + cs);
    }

    /**
     * A dictionary's key type parameter, {@code where K : notnull}, takes a captured wildcard parameter's capture
     * (the capture is {@code notnull} too) and the arguments a raw type test infers ({@code is Keyed<K2>}: K2 is
     * {@code notnull}): CS8714 otherwise.
     */
    @Test
    public void notNullKeyThroughCaptureAndTypeTest() {
        policy = CSharpProgram.Policy.DEFAULT.withFacts(new CSharpFacts() {
            @Override
            public boolean nullabilityAnalysed() {
                return true;
            }
        });
        String cs = translate("Keys", """
                package a;
                import java.util.HashMap;
                import java.util.Map;
                class Keys {
                    interface Unpacker<K> { K key(Object o); }
                    static final class Index<K> {
                        private final Map<K, Integer> counts = new HashMap<>();
                        private final Unpacker<K> unpacker;
                        Index(Unpacker<K> unpacker) { this.unpacker = unpacker; }
                        int size() { return counts.size(); }
                    }
                    interface Source<K> { int ordinal(); }
                    interface Keyed<K> extends Source<K> { HashMap<K, String> keys(); }
                    static int build(Unpacker<?> unpacker) { return new Index<>(unpacker).size(); }
                    @SuppressWarnings("rawtypes")
                    static <K2> boolean keyed(Source<K2> source) { return source instanceof Keyed; }
                }
                """);
        contains(cs, "new Index<TK>(unpacker)");
        contains(cs, "where TK : notnull");
        contains(cs, "where K2 : notnull");
        contains(cs, "source is IKeyed<K2>");
        assertTrue(nullableWarnings.isEmpty(), nullableWarnings + "\n" + cs);
    }

    /**
     * A creation opened through the object ({@link CSharpOpeners}): the class's type parameter is a dictionary's key,
     * {@code where E : notnull}, so the variable's own, which the opener passes there, is not null too (CS8714 in the
     * opener otherwise).
     */
    @Test
    public void openedNotNullKey() {
        policy = CSharpProgram.Policy.DEFAULT.withFacts(new CSharpFacts() {
            @Override
            public boolean nullabilityAnalysed() {
                return true;
            }
        });
        String cs = translate("Providers", """
                package a;
                import java.util.HashMap;
                class Providers {
                    interface Provider<S> { int size(); }
                    interface Variable<S, E, V> { String name(); E entity(); }
                    static final class Change<S, E, V> implements Provider<S> {
                        private final Variable<S, E, V> variable;
                        private final HashMap<E, V> index = new HashMap<>();
                        Change(Variable<S, E, V> variable) { this.variable = variable; }
                        public int size() { return index.size(); }
                    }
                    static final class Holder<S> {
                        private final Variable<S, ?, ?> variable;
                        Holder(Object o) { this.variable = (Variable<S, ?, ?>) o; }
                        Provider<S> change() { return new Change<>(variable); }
                    }
                }
                """);
        contains(cs, "variable.Open_(new HolderChangeOpener_<S>())");
        contains(cs, "TOpen_ With<E, V>(IVariable<S, E, V> x) where E : notnull;");
    }

    @Language("java")
    private static final String VALUE_NULLS = """
            package org.example.values;
            import java.math.BigDecimal;
            class Weights {
                enum Kind { PENALTY, REWARD }
                interface Builder { String build(Kind kind, BigDecimal weight); }
                static class Named implements Builder {
                    public String build(Kind kind, BigDecimal weight) { return "named"; }
                }
                static void validate(Number total) { }
                static void penalize(BigDecimal total) { validate(total); }
                static void named(String name) { }
                static int hash(Object o) { named(o.getClass().getName()); return o.getClass().getName().hashCode(); }
                static java.util.List<String> names(java.util.List<Class<?>> types) {
                    return types.stream().map(Class::getName).toList();
                }
            }
            """;

    /**
     * A decimal? or a Kind? is what C# takes to be possibly null whatever the analysis says of its declaration: into
     * an object or an IConvertible, and into a lambda class's delegate, it is asserted, as an int? is.
     */
    @Test
    public void valueNulls() {
        policy = CSharpProgram.Policy.DEFAULT.withFacts(new CSharpFacts() {
            @Override
            public boolean nullabilityAnalysed() {
                return true;
            }
        });
        String cs = translate("Weights", VALUE_NULLS);
        contains(cs, "internal static void Penalize(decimal? total) { Validate(total!); }");
        contains(cs, "public string Build(Kind? kind, decimal? weight) => f((Kind) kind!, (decimal) weight!);");
        // Type.FullName is a string? in C#, never null in Java's getName()
        contains(cs, "named(o.GetType().FullName!);");
        contains(cs, "return JavaString.HashCode(o.GetType().FullName!);");
        contains(cs, "types.Select((Type p0) => p0.FullName!).ToList();");
    }

    @Language("java")
    private static final String OPEN_NULLS = """
            package org.example.open;
            import jakarta.xml.bind.Marshaller;
            import jakarta.xml.bind.ValidationEvent;
            import java.io.Writer;
            import java.util.Iterator;
            import java.util.List;
            class Open<T> implements Iterable<String> {
                private Iterator<String> source;
                public Iterator<String> iterator() { return source; }
                void write(Marshaller m, T root, Writer w) throws Exception { m.marshal(root, w); }
                void keep(List<T> l, T t) { l.add(t); }
                static String where(ValidationEvent e) { return e.getLocator().getNode().getNodeName(); }
                static <N extends Event> Box<N> recast(Box<? extends Event> b) { return new Box<>(); }
            }
            interface Event {
            }
            class Box<E extends Event> {
            }
            """;

    /**
     * What C# takes to be possibly null beyond the analysis's verdicts: the iterator a class's enumerator walks, a
     * value of an unconstrained type parameter into {@code object}, a library result C# declares nullable
     * ({@code GetNode()}); and a nullable parameter whose wildcards are the method's type parameters.
     */
    @Test
    public void openNulls() {
        policy = CSharpProgram.Policy.DEFAULT.withFacts(new CSharpFacts() {
            @Override
            public NullableState nullable(MethodInfo method) {
                return "iterator".equals(method.name()) ? NullableState.NULLABLE : NullableState.NONNULL;
            }

            @Override
            public NullableState nullable(ParameterInfo parameter) {
                return "recast".equals(parameter.methodInfo().name()) ? NullableState.NULLABLE : NullableState.NONNULL;
            }

            @Override
            public boolean nullabilityAnalysed() {
                return true;
            }
        });
        String cs = translate("Open", OPEN_NULLS);
        contains(cs, "GetEnumerator() => Iterator()!.AsEnumerator();");
        contains(cs, "m.Marshal(root!, w);");
        // into a type parameter, C# does not warn
        contains(cs, "l.Add(t);");
        contains(cs, "e.GetLocator().GetNode()!.Name");
        // a wildcard is a method's type parameter in C#; the parameter keeps its ?
        contains(cs, "Recast<N, TE>(Box<TE>? b)");
    }
}
