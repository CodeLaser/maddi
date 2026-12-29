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

package io.codelaser.maddi.callgraph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.info.Info;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.graph.G;

/** The kinds of the call graph's edges, the stable keys and the rows (CodeLaser/maddi-mod#337). */
public class TestTypedEdges extends CommonTest {

    @Language("java")
    private static final String INPUT = """
            package a.b;
            import java.util.function.Supplier;
            class X {
                @interface Mark { Class<?> value(); }
                interface I { int size(); }
                static class P implements I {
                    int n;
                    P(int n) { this.n = n; }
                    P() { this(3); }
                    public int size() { return n; }
                    int twice() { return size() + size(); }
                }
                @Mark(P.class)
                static class Q extends P {
                    int init = compute();
                    int other;
                    Q() { super(4); }
                    static int compute() { return 1; }
                    public int size() { return super.size() + 1; }
                    void inc() { other++; other += 2; n = 5; }
                    void foreign(P p) { p.n = 1; }
                    P make() { return new P(2); }
                    P anonymous() { return new P(7) { public int size() { return 0; } }; }
                    Supplier<P> reference() { return P::new; }
                    boolean is(Object o) { return o instanceof Q; }
                    int fact(int i) { return i < 2 ? 1 : i * fact(i - 1); }
                }
            }
            """;

    private ComputeCallGraph callGraph(String input) {
        TypeInfo X = javaInspector.parse(ABX, input, ALLOW_COMPILATION_ERRORS);
        return new ComputeCallGraph(runtime, Set.of(X), List.of(), _ -> false);
    }

    private static Set<String> edges(G<Info> graph) {
        Set<String> result = new TreeSet<>();
        graph.edgeStream().forEach(e -> result.add(e.from().t() + " " + e.weight() + " " + e.to().t()));
        return result;
    }

    /* "simple name of the target: kinds", for everything 'from' refers to */
    private static String from(ComputeCallGraph ccg, String from) {
        List<String> result = new ArrayList<>();
        ccg.typedEdges().forEachFrom((info, tos) -> {
            if (info.fullyQualifiedName().equals("a.b.X." + from)) {
                tos.forEach((to, kinds) -> result.add(
                        to.fullyQualifiedName().replace("a.b.X.", "") + ": " + kinds));
            }
        });
        return result.stream().sorted().collect(Collectors.joining("; "));
    }

    @DisplayName("the graph is the same with typed edges, and can be computed from them")
    @Test
    public void testSameGraph() {
        ComputeCallGraph typed = callGraph(INPUT).withTypedEdges().go();
        ComputeCallGraph plain = new ComputeCallGraph(runtime, Set.of(typed.graph().vertices().stream()
                .map(v -> v.t()).filter(i -> i.fullyQualifiedName().equals(ABX)).map(i -> (TypeInfo) i)
                .findFirst().orElseThrow()), List.of(), _ -> false).go();
        assertNull(plain.typedEdges());
        assertEquals(ComputeCallGraph.print(plain.graph()), ComputeCallGraph.print(typed.graph()));
        assertEquals(edges(plain.graph()), edges(typed.graph()));
        assertEquals(edges(typed.graph()), edges(typed.typedEdges().weightedGraph()));
    }

    /*
     Only a method's access to a field of its own type is reversed in the graph, and a doc link to that field is not: two
     edges there, one here. The other way round, a field whose initializer calls a method that reads the field has one
     edge in the graph, and two here. So the numbers of edges differ, and each kind has to be reversed on its own.
     */
    @DisplayName("a method and a field of its own type, related in two ways: other numbers of edges, the same graph")
    @Test
    public void testBothDirections() {
        ComputeCallGraph ccg = callGraph("""
                package a.b;
                class X {
                    int linked;
                    int qualified;
                    int computed = compute();
                    /** see {@link #linked} */
                    int read() { return linked; }
                    int other(X other) { return qualified + other.qualified; }
                    int compute() { return computed; }
                }
                """).withTypedEdges().go();
        assertEquals("linked: FIELD_READ, DOC", from(ccg, "read()"));
        assertEquals("qualified: FIELD_READ*2", from(ccg, "other(a.b.X)"));
        assertEquals("computed: FIELD_READ", from(ccg, "compute()"));
        assertEquals("compute(): CALL", from(ccg, "computed"));

        Set<String> graph = edges(ccg.graph());
        assertEquals(2, count(graph, "linked", "read()"));
        assertEquals(1, count(graph, "qualified", "other(a.b.X)"));
        assertEquals(1, count(graph, "computed", "compute()"));
        assertEquals(graph, edges(ccg.typedEdges().weightedGraph()));
    }

    private static long count(Set<String> edges, String field, String method) {
        return edges.stream().filter(e -> e.contains("a.b.X." + field) && e.contains("a.b.X." + method)).count();
    }

    @DisplayName("constructors: this(..), super(..), new X(..) and new X(..) { } apart")
    @Test
    public void testConstructors() {
        ComputeCallGraph ccg = callGraph(INPUT).withTypedEdges().go();
        assertEquals("P.<init>(int): CONSTRUCTOR_CHAIN, CONSTRUCTOR_CALL", from(ccg, "P.<init>()"));
        String q = from(ccg, "Q.<init>()");
        assertTrue(q.contains("P.<init>(int): CONSTRUCTOR_CHAIN, CONSTRUCTOR_CALL"), q);
        assertEquals("P.<init>(int): NEW; P: SIGNATURE_TYPE, TYPE_IN_BODY", from(ccg, "Q.make()"));
        String anonymous = from(ccg, "Q.anonymous()");
        assertTrue(anonymous.contains("P.<init>(int): ANONYMOUS_NEW"), anonymous);
        assertTrue(anonymous.contains(".size(): ANONYMOUS_MEMBER"), anonymous);
        assertTrue(anonymous.contains(": CONTAINS"), anonymous);
    }

    @DisplayName("fields: read, written, both; always from the method to the field")
    @Test
    public void testFields() {
        ComputeCallGraph ccg = callGraph(INPUT).withTypedEdges().go();
        assertEquals("I.size(): OVERRIDES; P.n: FIELD_READ", from(ccg, "P.size()"));
        assertEquals("P.n: FIELD_WRITE, FIELD_WRITE_TARGET", from(ccg, "P.<init>(int)"));
        assertEquals("P.n: FIELD_WRITE, FIELD_WRITE_TARGET; Q.other: FIELD_READ*2, FIELD_WRITE*2",
                from(ccg, "Q.inc()"));
        assertEquals("P.n: FIELD_WRITE, FIELD_WRITE_TARGET; P: SIGNATURE_TYPE", from(ccg, "Q.foreign(a.b.X.P)"));
        assertEquals("", from(ccg, "P.n"));
        assertEquals("Q.compute(): CALL", from(ccg, "Q.init"));
    }

    @DisplayName("calls, super calls next to the override, method references, hierarchy, annotations")
    @Test
    public void testOther() {
        ComputeCallGraph ccg = callGraph(INPUT).withTypedEdges().go();
        assertEquals("P.size(): CALL*2", from(ccg, "P.twice()"));
        String size = from(ccg, "Q.size()");
        assertTrue(size.contains("P.size(): OVERRIDES, SUPER_CALL"), size);
        String reference = from(ccg, "Q.reference()");
        assertTrue(reference.contains("P.<init>(") && reference.contains(": METHOD_REFERENCE"), reference);
        String q = from(ccg, "Q");
        assertTrue(q.contains("Mark: ANNOTATED_WITH"), q);
        assertTrue(q.contains("P: EXTENDS, TYPE_IN_BODY"), q);
        assertTrue(from(ccg, "P").contains("I: IMPLEMENTS"));
        assertEquals("", from(ccg, "Q.fact(int)"), "recursion is no edge");
    }

    @DisplayName("counts to weight, also when a lane is full")
    @Test
    public void testWeight() {
        EdgeKinds kinds = EdgeKinds.of(Map.of(EdgeKind.CALL, 2, EdgeKind.FIELD_READ, 3, EdgeKind.OVERRIDES, 1,
                EdgeKind.DOC, 300));
        assertEquals(5, ComputeCallGraph.referenceCount(kinds.weight()));
        assertEquals(1, ComputeCallGraph.codeStructureCount(kinds.weight()));
        assertEquals(255, ComputeCallGraph.docReferenceCount(kinds.weight()));
        assertEquals(0, ComputeCallGraph.byNameReferenceCount(kinds.weight()));
        long full = 0;
        for (int i = 0; i < 300; i++) full = ComputeCallGraph.mergeWeights(full, EdgeKind.OVERRIDES.weight());
        assertEquals(full, EdgeKinds.of(Map.of(EdgeKind.OVERRIDES, 300)).weight());
        assertEquals(-1L >>> 48 << 48, EdgeKinds.of(Map.of(EdgeKind.OVERRIDES, 70_000)).weight());
        assertEquals(kinds, EdgeKinds.of(kinds.asMap()));
    }

    @Language("java")
    private static final String KEYS = """
            package a.b;
            import java.util.List;
            class X<T extends Comparable<T>> {
                Runnable f = () -> { };
                X(T t, List<String>[] array) { }
                <S> S m(S s, int... ints) { return s; }
                void bodies() {
                    Runnable first = () -> { Runnable inner = () -> { }; };
                    Runnable anonymous = new Runnable() { public void run() { } };
                    Runnable second = () -> { };
                    class Local { void go(Local other) { } }
                }
                static class Nested { int fact(int i) { return i < 2 ? 1 : i * fact(i - 1); } }
            }
            """;

    private List<CallGraphRows> rows(String input) {
        List<CallGraphRows> rows = new ArrayList<>();
        callGraph(input).withSink(rows::add).go();
        return rows;
    }

    private static Set<String> names(List<CallGraphRows> rows) {
        return rows.stream().flatMap(r -> r.vertices().stream()).map(v -> v.key().name())
                .collect(Collectors.toCollection(TreeSet::new));
    }

    @DisplayName("keys: erased signatures, lambdas and anonymous types by their place in the member")
    @Test
    public void testKeys() {
        List<CallGraphRows> rows = rows(KEYS);
        assertEquals(1, rows.size());
        assertEquals("a.b.X", rows.getFirst().owner().name());
        assertEquals("""
                a.b.X
                a.b.X#<init>(java.lang.Comparable,java.util.List[])
                a.b.X#bodies():void
                a.b.X#bodies():void$Local
                a.b.X#bodies():void$Local#<init>()
                a.b.X#bodies():void$Local#go(a.b.X#bodies():void$Local):void
                a.b.X#bodies():void$anonymous0
                a.b.X#bodies():void$anonymous0#run():void
                a.b.X#bodies():void$lambda0
                a.b.X#bodies():void$lambda0#run():void
                a.b.X#bodies():void$lambda0#run():void$lambda0
                a.b.X#bodies():void$lambda0#run():void$lambda0#run():void
                a.b.X#bodies():void$lambda1
                a.b.X#bodies():void$lambda1#run():void
                a.b.X#f
                a.b.X#f$lambda0
                a.b.X#f$lambda0#run():void
                a.b.X#m(java.lang.Object,int[]):java.lang.Object
                a.b.X$Nested
                a.b.X$Nested#<init>()
                a.b.X$Nested#fact(int):int\
                """, names(rows).stream().filter(n -> !n.endsWith("$anonymous0#<init>()")) // not with every parser
                .collect(Collectors.joining("\n")));
        CallGraphRows.Vertex fact = rows.getFirst().vertices().stream()
                .filter(v -> v.key().name().contains("#fact")).findFirst().orElseThrow();
        assertTrue(fact.recursive());
        assertEquals(CallGraphRows.VertexKind.METHOD, fact.kind());
    }

    @DisplayName("a doc link to a parameter or type parameter")
    @Test
    public void testDocKeys() {
        List<CallGraphRows> rows = rows("""
                package a.b;
                /**
                 * A type.
                 * @param <T> the type
                 */
                class X<T> {
                    /**
                     * A method.
                     * @param first the first
                     * @param second the second
                     */
                    void m(int first, int second) { }
                }
                """);
        assertEquals("[a.b.X -> a.b.X@T0, a.b.X#m(int,int):void -> a.b.X#m(int,int):void@0, "
                     + "a.b.X#m(int,int):void -> a.b.X#m(int,int):void@1]",
                rows.getFirst().edges().stream().filter(e -> e.kinds().has(EdgeKind.DOC))
                        .map(e -> e.from().name() + " -> " + e.to().name()).toList().toString());
    }

    @DisplayName("an annotated parameter is a vertex, with an edge to its annotation")
    @Test
    public void testAnnotatedParameter() {
        CallGraphRows rows = rows("""
                package a.b;
                class X {
                    @interface Mark { }
                    void m(int plain, @Mark int marked) { }
                }
                """).getFirst();
        assertEquals("[PARAMETER a.b.X#m(int,int):void@1]", rows.vertices().stream()
                .filter(v -> v.key().name().contains("@")).map(v -> v.kind() + " " + v.key().name()).toList().toString());
        assertEquals("[a.b.X#m(int,int):void@1 -> a.b.X$Mark: ANNOTATED_WITH]", rows.edges().stream()
                .filter(e -> e.from().name().contains("@"))
                .map(e -> e.from().name() + " -> " + e.to().name() + ": " + e.kinds()).toList().toString());
    }

    @DisplayName("X[]::new is not X(int)")
    @Test
    public void testArrayConstructor() {
        List<CallGraphRows> rows = rows("""
                package a.b;
                import java.util.function.IntFunction;
                class X {
                    X(int i) { }
                    IntFunction<X[]> array() { return X[]::new; }
                    IntFunction<X> one() { return X::new; }
                }
                """);
        assertEquals("[a.b.X#array():java.util.function.IntFunction -> a.b.X[]#<init>(int), "
                     + "a.b.X#one():java.util.function.IntFunction -> a.b.X#<init>(int)]",
                rows.getFirst().edges().stream().filter(e -> e.kinds().has(EdgeKind.METHOD_REFERENCE))
                        .map(e -> e.from().name() + " -> " + e.to().name()).toList().toString());
    }

    @DisplayName("a lambda added to one member leaves the keys of the others alone")
    @Test
    public void testKeysAfterEdit() throws Exception {
        Set<String> before = names(rows(KEYS));
        beforeEach(); // another inspector, for another version of the same type
        Set<String> after = names(rows(KEYS.replace("{ return s; }", "{ Runnable r = () -> { }; return s; }")));
        assertTrue(after.containsAll(before));
        after.removeAll(before);
        assertEquals(2, after.size(), after.toString());
    }

    @DisplayName("rows: every edge of the typed graph, the same for a second walk")
    @Test
    public void testRows() {
        TypeInfo X = javaInspector.parse(ABX, INPUT, ALLOW_COMPILATION_ERRORS);
        List<CallGraphRows> rows = new ArrayList<>();
        ComputeCallGraph ccg = new ComputeCallGraph(runtime, Set.of(X), List.of(), _ -> false)
                .withSink(rows::add).go();
        int[] count = {0};
        ccg.typedEdges().forEachFrom((_, tos) -> count[0] += tos.size());
        assertEquals(count[0], rows.getFirst().edges().size());
        Set<VertexKey> vertices = rows.getFirst().vertices().stream().map(CallGraphRows.Vertex::key)
                .collect(Collectors.toSet());
        assertEquals(rows.getFirst().vertices().size(), vertices.size(), "keys are unique");
        rows.getFirst().edges().forEach(e -> assertTrue(vertices.contains(e.from()), e.toString()));
        rows.getFirst().edges().forEach(e -> assertTrue(vertices.contains(e.to()), e.toString()));

        List<CallGraphRows> again = new ArrayList<>();
        new ComputeCallGraph(runtime, Set.of(X), List.of(), _ -> false).withSink(again::add).go();
        assertEquals(rows, again);
    }

    @DisplayName("keys: from every vertex of the rows to its element, and back; there before the first rows are")
    @Test
    public void testKeysAndInfos() {
        for (String input : List.of(INPUT, KEYS)) {
            ComputeCallGraph ccg = callGraph(input);
            assertNull(ccg.keys(), "typed edges not asked for");
            int[] count = {0};
            ccg.withSink(rows -> {
                ++count[0];
                assertRoundTrip(ccg, rows);
            });
            assertNull(ccg.keys(), "not walked yet");
            ccg.go();
            assertEquals(1, count[0]);
            // the vertices of the graph itself
            ccg.graph().vertices().forEach(v -> assertSame(v.t(), ccg.keys().infoOf(ccg.keys().keyOf(v.t()))));
        }
    }

    static void assertRoundTrip(ComputeCallGraph ccg, CallGraphRows rows) {
        CallGraphKeys keys = ccg.keys();
        assertEquals(rows.owner(), keys.keyOf(keys.infoOf(rows.owner())));
        for (CallGraphRows.Vertex vertex : rows.vertices()) {
            Info info = keys.infoOf(vertex.key());
            assertNotNull(info, vertex.toString());
            assertEquals(vertex.key(), keys.keyOf(info));
            assertTrue(ccg.graph() == null || ccg.graph().vertex(info) != null, vertex.toString());
        }
        rows.edges().forEach(e -> assertEquals(e.kinds(),
                ccg.typedEdges().kinds(keys.infoOf(e.from()), keys.infoOf(e.to())), e.toString()));
    }

    @DisplayName("keys: an external target has one; an array constructor too; an unknown key and a plain parameter lead nowhere")
    @Test
    public void testKeysOfOtherElements() {
        TypeInfo X = javaInspector.parse(ABX, """
                package a.b;
                import java.util.function.IntFunction;
                class X {
                    X(int i) { }
                    IntFunction<X[]> array() { return X[]::new; }
                    java.util.List<String> list;
                }
                """);
        ComputeCallGraph ccg = new ComputeCallGraph(runtime, Set.of(X), List.of(),
                t -> "java.util.List".equals(t.fullyQualifiedName())).withTypedEdges().go();
        CallGraphKeys keys = ccg.keys(); // without a sink
        TypeInfo list = X.getFieldByName("list", true).type().typeInfo();
        assertEquals("java.util.List", keys.keyOf(list).name());
        assertSame(list, keys.infoOf(keys.keyOf(list)));

        MethodInfo array = ccg.typedEdges().from(X.findUniqueMethod("array", 0)).keySet().stream()
                .filter(i -> i instanceof MethodInfo mi && mi.isSyntheticArrayConstructor()).map(i -> (MethodInfo) i)
                .findFirst().orElseThrow();
        assertEquals("a.b.X[]#<init>(int)", keys.keyOf(array).name());
        assertSame(array, keys.infoOf(keys.keyOf(array)));

        assertNull(keys.infoOf(new VertexKey(keys.keyOf(X).sourceSet(), "a.b.Gone")));
        assertNull(keys.infoOf(new VertexKey("elsewhere", "a.b.X")));
        assertNull(keys.keyOf(X.findConstructor(1).parameters().getFirst()));
    }

    @DisplayName("one array constructor per element type and dimensions, however many references (CodeLaser/maddi#297)")
    @Test
    public void testOneArrayConstructor() {
        TypeInfo X = javaInspector.parse(ABX, """
                package a.b;
                import java.util.List;
                import java.util.function.IntFunction;
                class X {
                    X(int i) { }
                    IntFunction<X[]> one() { return X[]::new; }
                    IntFunction<X[]> two() { return X[]::new; }
                    IntFunction<X[][]> matrix() { return X[][]::new; }
                    IntFunction<List[]> raw() { return List[]::new; }
                    IntFunction<List<?>[]> wildcard() { return List<?>[]::new; }
                    IntFunction<int[]> primitive() { return int[]::new; }
                    IntFunction<int[]> primitive2() { return int[]::new; }
                }
                """);
        ComputeCallGraph ccg = new ComputeCallGraph(runtime, Set.of(X), List.of(), t -> true).withTypedEdges().go();
        CallGraphKeys keys = ccg.keys();

        MethodInfo one = arrayConstructor(ccg, X, "one");
        assertSame(one, arrayConstructor(ccg, X, "two"));
        assertSame(one, keys.infoOf(keys.keyOf(one)));

        MethodInfo matrix = arrayConstructor(ccg, X, "matrix");
        assertNotSame(one, matrix);
        assertSame(matrix, keys.infoOf(keys.keyOf(matrix)));

        // the key is without type arguments, and so is the constructor
        MethodInfo raw = arrayConstructor(ccg, X, "raw");
        assertSame(raw, arrayConstructor(ccg, X, "wildcard"));
        assertSame(raw, keys.infoOf(keys.keyOf(raw)));

        assertSame(arrayConstructor(ccg, X, "primitive"), arrayConstructor(ccg, X, "primitive2"));
    }

    private static MethodInfo arrayConstructor(ComputeCallGraph ccg, TypeInfo type, String method) {
        return ccg.typedEdges().from(type.findUniqueMethod(method, 0)).keySet().stream()
                .filter(i -> i instanceof MethodInfo mi && mi.isSyntheticArrayConstructor()).map(i -> (MethodInfo) i)
                .findFirst().orElseThrow();
    }
}
