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

import static io.codelaser.maddi.inspection.api.integration.JavaInspector.InvalidationState.*;
import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.inspection.api.byname.ByNameSink;
import io.codelaser.maddi.inspection.api.integration.JavaInspector;
import io.codelaser.maddi.inspection.api.parser.ParseResult;
import io.codelaser.maddi.inspection.api.resource.InputConfiguration;
import io.codelaser.maddi.inspection.openjdk.JavaInspectorImpl;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * The call graph per primary type (docs/design/incremental-and-overlay.md §7 item 5): after a partial re-parse only
 * the re-parsed and rewired types are walked again, and the union is the graph a full walk builds.
 */
public class TestCallGraphContributions {

    @TempDir
    Path root;

    @Language("java")
    private static final String A = """
            package p;
            public class A {
                private final B b = new B();
                private int count;
                public int m() { count++; return b.v() + B.K; }
                public int fact(int n) { return n <= 1 ? 1 : n * fact(n - 1); }
                public Runnable r() { return () -> b.v(); }
            }
            """;

    @Language("java")
    private static final String B = """
            package p;
            public class B {
                public static final int K = 3;
                public int v() { return K; }
            }
            """;

    @Language("java")
    private static final String C = """
            package p;
            public class C extends java.util.ArrayList<String> {
                public C() { super(4); }
                public String s() { return "c"; }
            }
            """;

    @DisplayName("reused contributions: the same graph as a full walk, before and after a partial re-parse")
    @Test
    public void test() throws IOException {
        Path src = root.resolve("src");
        write(src, "p/A.java", A);
        write(src, "p/B.java", B);
        write(src, "p/C.java", C);
        SourceSet set = new SourceSetImpl.Builder().setName("main").setSourceDirectories(List.of(src))
                .setUri(src.toUri()).build();
        JavaInspector inspector = inspector(set);
        ParseResult pr = inspector.parse(Map.of(), JavaInspectorImpl.DETAILED_SOURCES).parseResult();

        CallGraphContributions contributions = new CallGraphContributions();
        // one predicate object for the whole sequence: another one clears the contributions (they were filtered by it)
        Predicate<TypeInfo> noExternals = _ -> false;
        ComputeCallGraph first = new ComputeCallGraph(inspector.runtime(), pr, noExternals).go(contributions);
        assertEquals(3, contributions.computed());
        assertAsFullWalk(first, pr);
        assertTrue(names(first).contains("p.A.fact(int)"), "recursion is part of the contribution");

        ComputeCallGraph second = new ComputeCallGraph(inspector.runtime(), pr, noExternals).go(contributions);
        assertEquals(3, contributions.reused());
        assertEquals(0, contributions.computed());
        assertAsFullWalk(second, pr);

        write(src, "p/B.java", "// edited\n" + B);
        JavaInspector.ParseOptions options = new JavaInspector.ParseOptions.Builder()
                .setDetailedSources(true).setFailFast(true)
                .setInvalidated(ti -> switch (ti.fullyQualifiedName()) {
                    case "p.B" -> INVALID;
                    case "p.A" -> REWIRE;
                    default -> UNCHANGED;
                })
                .build();
        TypeInfo c0 = pr.findType("p.C");
        pr = inspector.parse(Map.of(), options).parseResult();
        assertSame(c0, pr.findType("p.C"), "C is kept");
        ComputeCallGraph third = new ComputeCallGraph(inspector.runtime(), pr, noExternals).go(contributions);
        assertEquals(1, contributions.reused(), "C");
        assertEquals(2, contributions.computed(), "A, rewired, and B, re-parsed");
        assertEquals(Set.of(pr.findType("p.A"), pr.findType("p.B")), contributions.computedTypes());
        for (TypeInfo type : contributions.computedTypes()) {
            assertSame(pr.findType(type.fullyQualifiedName()), type, "of this generation");
        }
        assertEquals(0, contributions.stale());
        assertFalse(contributions.startedEmpty());
        assertAsFullWalk(third, pr);
        assertEquals(3, contributions.size(), "the previous generation's contributions are dropped");

        JavaInspector cold = inspector(set);
        ParseResult coldResult = cold.parse(Map.of(), JavaInspectorImpl.DETAILED_SOURCES).parseResult();
        ComputeCallGraph coldGraph = new ComputeCallGraph(cold.runtime(), coldResult, _ -> false).go();
        assertEquals(ComputeCallGraph.print(coldGraph.graph()), ComputeCallGraph.print(third.graph()),
                "as a cold parse");
        assertEquals(names(coldGraph), names(third));

        new ComputeCallGraph(inspector.runtime(), pr, _ -> false).go(contributions);
        assertEquals(3, contributions.computed(), "another external predicate: nothing is reused");
    }

    /*
     A kept type whose walk pointed into a type that was replaced: the re-parse below keeps A while it re-parses the B
     A calls, which a correct invalidation never does, so A's CST, and its contribution, still hold the old B. The
     contribution must not be reused.
     */
    @DisplayName("a contribution that points into a replaced type is walked again")
    @Test
    public void testStaleTarget() throws IOException {
        Path src = root.resolve("src2");
        write(src, "p/A.java", A);
        write(src, "p/B.java", B);
        write(src, "p/C.java", C);
        SourceSet set = new SourceSetImpl.Builder().setName("main").setSourceDirectories(List.of(src))
                .setUri(src.toUri()).build();
        JavaInspector inspector = inspector(set);
        ParseResult pr = inspector.parse(Map.of(), JavaInspectorImpl.DETAILED_SOURCES).parseResult();
        CallGraphContributions contributions = new CallGraphContributions();
        Predicate<TypeInfo> noExternals = _ -> false;
        new ComputeCallGraph(inspector.runtime(), pr, noExternals).go(contributions);

        write(src, "p/B.java", "// edited\n" + B);
        JavaInspector.ParseOptions options = new JavaInspector.ParseOptions.Builder()
                .setDetailedSources(true).setFailFast(true)
                .setInvalidated(ti -> ti.fullyQualifiedName().equals("p.B") ? INVALID : UNCHANGED)
                .build();
        pr = inspector.parse(Map.of(), options).parseResult();
        new ComputeCallGraph(inspector.runtime(), pr, noExternals).go(contributions);
        assertEquals(2, contributions.computed(), "B, re-parsed, and A, which points into the old B");
        assertEquals(1, contributions.reused(), "C: its edges into ArrayList are not stale");
        assertEquals(Set.of(pr.findType("p.A")), contributions.staleTypes());
        assertEquals(Set.of(pr.findType("p.A"), pr.findType("p.B")), contributions.computedTypes());
    }

    @Language("java")
    private static final String R = """
            package p;
            public class R {
                public static Object type(String className) { return null; }
            }
            """;

    @Language("java")
    private static final String K = """
            package p;
            public class K {
                public static final String NAME = "p.B";
            }
            """;

    @Language("java")
    private static final String D = """
            package p;
            public class D {
                public Object m(String s) {
                    R.type("p.B");
                    R.type(K.NAME);
                    R.type("p.Gone");
                    R.type(s);
                    return R.type("p.C");
                }
            }
            """;

    private static final List<ByNameSink> SINKS = List.of(
            new ByNameSink("p.R", "type", 1, 0, -1,
                    ByNameSink.Kind.TYPE));

    /*
     With by-name sinks declared, a type's by-name rows are part of its contribution: the refactor service always
     declares sinks, and before this a declared sink made go(contributions) fall back to the full walk.
     */
    @DisplayName("by-name sinks: the rows are reused per type, and are those of a full walk")
    @Test
    public void testByNameSinks() throws IOException {
        Path src = root.resolve("src3");
        write(src, "p/B.java", B);
        write(src, "p/C.java", C);
        write(src, "p/R.java", R);
        write(src, "p/K.java", K);
        write(src, "p/D.java", D);
        SourceSet set = new SourceSetImpl.Builder().setName("main").setSourceDirectories(List.of(src))
                .setUri(src.toUri()).build();
        JavaInspector inspector = inspector(set);
        ParseResult pr = inspector.parse(Map.of(), JavaInspectorImpl.DETAILED_SOURCES).parseResult();
        CallGraphContributions contributions = new CallGraphContributions();
        Predicate<TypeInfo> noExternals = _ -> false;

        ComputeCallGraph first = withSinks(inspector, pr, noExternals).go(contributions);
        assertEquals(5, contributions.computed());
        assertEquals(3, first.byNameReferences().size(), "p.B twice, p.C once");
        assertEquals(1, first.byNameDanglings().size(), "p.Gone");
        assertEquals(1, first.unresolvedSinkCalls(), "the parameter");
        assertByNameAsFullWalk(first, pr);

        ComputeCallGraph second = withSinks(inspector, pr, noExternals).go(contributions);
        assertEquals(5, contributions.reused());
        assertEquals(0, contributions.computed());
        assertByNameAsFullWalk(second, pr);

        // the constant's owner is re-parsed and the caller rewired: only those two are walked again
        write(src, "p/K.java", "// edited\n" + K);
        pr = inspector.parse(Map.of(), options(ti -> switch (ti.fullyQualifiedName()) {
            case "p.K" -> INVALID;
            case "p.D" -> REWIRE;
            default -> UNCHANGED;
        })).parseResult();
        ComputeCallGraph third = withSinks(inspector, pr, noExternals).go(contributions);
        assertEquals(3, contributions.reused());
        assertEquals(2, contributions.computed());
        assertEquals(0, contributions.stale());
        assertByNameAsFullWalk(third, pr);

        // a kept caller whose by-name target was replaced (an invalidation that should not happen) is walked again
        write(src, "p/C.java", "// edited\n" + C);
        pr = inspector.parse(Map.of(), options(ti -> ti.fullyQualifiedName().equals("p.C") ? INVALID : UNCHANGED))
                .parseResult();
        ComputeCallGraph fourth = withSinks(inspector, pr, noExternals).go(contributions);
        assertEquals(1, contributions.stale(), "D");
        assertEquals(2, contributions.computed(), "C and D");
        assertByNameAsFullWalk(fourth, pr);

        // another list of sinks: nothing is reused
        new ComputeCallGraph(inspector.runtime(), pr, noExternals).go(contributions);
        assertEquals(5, contributions.computed());
    }

    private static ComputeCallGraph withSinks(JavaInspector inspector, ParseResult pr,
                                              Predicate<TypeInfo> externals) {
        return new ComputeCallGraph(inspector.runtime(), pr, externals).withByNameSinks(SINKS, pr);
    }

    private static JavaInspector.ParseOptions options(
            Function<TypeInfo, JavaInspector.InvalidationState> invalidated) {
        return new JavaInspector.ParseOptions.Builder().setDetailedSources(true).setFailFast(true)
                .setInvalidated(invalidated::apply).build();
    }

    private static void assertByNameAsFullWalk(ComputeCallGraph incremental, ParseResult pr) {
        ComputeCallGraph full = new ComputeCallGraph(null, pr, _ -> false).withByNameSinks(SINKS, pr).go();
        assertAsFullWalk(incremental, pr, full);
        assertEquals(full.byNameReferences().toString(), incremental.byNameReferences().toString());
        assertEquals(full.byNameDanglings().toString(), incremental.byNameDanglings().toString());
        assertEquals(full.unresolvedSinkCalls(), incremental.unresolvedSinkCalls());
        for (int i = 0; i < full.byNameReferences().size(); i++) {
            assertSame(full.byNameReferences().get(i).targetType(), incremental.byNameReferences().get(i).targetType());
        }
    }

    /* the same graph, vertex and edge order included, and the same recursive methods, as a full walk over pr */
    private static void assertAsFullWalk(ComputeCallGraph incremental, ParseResult pr) {
        assertAsFullWalk(incremental, pr, new ComputeCallGraph(null, pr, _ -> false).go());
    }

    private static void assertAsFullWalk(ComputeCallGraph incremental, ParseResult pr, ComputeCallGraph full) {
        assertEquals(ComputeCallGraph.print(full.graph()), ComputeCallGraph.print(incremental.graph()));
        assertEquals(List.copyOf(full.graph().vertices()).toString(),
                List.copyOf(incremental.graph().vertices()).toString(), "vertex order");
        assertEquals(names(full), names(incremental));
    }

    private static Set<String> names(ComputeCallGraph ccg) {
        return ccg.recursiveMethods().stream().map(mi -> mi.fullyQualifiedName())
                .collect(Collectors.toCollection(TreeSet::new));
    }

    private static InputConfiguration configuration(SourceSet set) {
        return new InputConfigurationImpl.Builder()
                .addSourceSets(set)
                .addClassPath(InputConfigurationImpl.DEFAULT_MODULES)
                .build();
    }

    private static JavaInspector inspector(SourceSet set) {
        try {
            JavaInspector inspector = new JavaInspectorImpl(true, false);
            inspector.initialize(configuration(set));
            return inspector;
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static void write(Path sourceRoot, String relative, String content) throws IOException {
        Path file = sourceRoot.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    /* the call graph of some of the parse's primary types: a caller decides what its universe is */
    private static ComputeCallGraph of(JavaInspector inspector, ParseResult pr, Predicate<TypeInfo> externals,
                                       String... names) {
        Set<TypeInfo> types = new LinkedHashSet<>();
        for (String name : names) types.add(pr.findType(name));
        return new ComputeCallGraph(inspector.runtime(), types, List.of(), externals);
    }

    /*
     A type that leaves the universe while a type that refers to it is kept: a full walk no longer accepts the
     reference, so the kept type's edge into it must go.
     */
    @DisplayName("a type leaves the universe: the kept types that refer to it are walked again")
    @Test
    public void testRemovedType() throws IOException {
        Path src = root.resolve("src4");
        write(src, "p/A.java", A);
        write(src, "p/B.java", B);
        write(src, "p/C.java", C);
        SourceSet set = new SourceSetImpl.Builder().setName("main").setSourceDirectories(List.of(src))
                .setUri(src.toUri()).build();
        JavaInspector inspector = inspector(set);
        ParseResult pr = inspector.parse(Map.of(), JavaInspectorImpl.DETAILED_SOURCES).parseResult();
        CallGraphContributions contributions = new CallGraphContributions();
        Predicate<TypeInfo> noExternals = _ -> false;
        of(inspector, pr, noExternals, "p.A", "p.B", "p.C").go(contributions);

        ComputeCallGraph less = of(inspector, pr, noExternals, "p.A", "p.C").go(contributions);
        assertAsFullWalk(less, pr, of(inspector, pr, noExternals, "p.A", "p.C").go());
        assertEquals(1, contributions.stale(), "A");
        assertEquals(1, contributions.reused(), "C");
    }

    /*
     A type that joins the universe: only the kept types that refer to it, and were not allowed to, are walked again.
     */
    @DisplayName("a type joins the universe: only it and the kept types that refer to it are walked")
    @Test
    public void testAddedType() throws IOException {
        Path src = root.resolve("src5");
        write(src, "p/A.java", A);
        write(src, "p/B.java", B);
        write(src, "p/C.java", C);
        SourceSet set = new SourceSetImpl.Builder().setName("main").setSourceDirectories(List.of(src))
                .setUri(src.toUri()).build();
        JavaInspector inspector = inspector(set);
        ParseResult pr = inspector.parse(Map.of(), JavaInspectorImpl.DETAILED_SOURCES).parseResult();
        TypeInfo a = pr.findType("p.A");
        TypeInfo b = pr.findType("p.B");
        TypeInfo c = pr.findType("p.C");
        CallGraphContributions contributions = new CallGraphContributions();
        Predicate<TypeInfo> noExternals = _ -> false;

        of(inspector, pr, noExternals, "p.B").go(contributions);
        assertTrue(contributions.startedEmpty(), "the first run");
        assertEquals(Set.of(b), contributions.computedTypes());

        // nothing refers to C
        ComputeCallGraph more = of(inspector, pr, noExternals, "p.B", "p.C").go(contributions);
        assertAsFullWalk(more, pr, of(inspector, pr, noExternals, "p.B", "p.C").go());
        assertFalse(contributions.startedEmpty());
        assertEquals(Set.of(c), contributions.computedTypes());
        assertEquals(Set.of(), contributions.staleTypes());

        contributions.clear();
        of(inspector, pr, noExternals, "p.A", "p.C").go(contributions);
        assertTrue(contributions.startedEmpty(), "after clear()");
        assertEquals(Set.of(a, c), contributions.computedTypes());

        // A refers to B
        ComputeCallGraph all = of(inspector, pr, noExternals, "p.A", "p.B", "p.C").go(contributions);
        assertAsFullWalk(all, pr, of(inspector, pr, noExternals, "p.A", "p.B", "p.C").go());
        assertFalse(contributions.startedEmpty());
        assertEquals(List.of(a, b), List.copyOf(contributions.computedTypes()), "in the order of the walk");
        assertEquals(Set.of(a), contributions.staleTypes());
        assertEquals(1, contributions.reused(), "C");

        of(inspector, pr, noExternals, "p.A", "p.B", "p.C").go(contributions);
        assertEquals(3, contributions.reused(), "it holds from then on");
        assertEquals(Set.of(), contributions.computedTypes());

        of(inspector, pr, _ -> false, "p.A", "p.B", "p.C").go(contributions);
        assertTrue(contributions.startedEmpty(), "another external predicate");
        assertEquals(3, contributions.computed());
    }

    @DisplayName("a source file is added: the re-parse keeps the other types, and so does the call graph")
    @Test
    public void testAddedFile() throws IOException {
        Path src = root.resolve("src6");
        write(src, "p/A.java", A);
        write(src, "p/B.java", B);
        write(src, "p/C.java", C);
        SourceSet set = new SourceSetImpl.Builder().setName("main").setSourceDirectories(List.of(src))
                .setUri(src.toUri()).build();
        JavaInspector inspector = inspector(set);
        ParseResult pr = inspector.parse(Map.of(), JavaInspectorImpl.DETAILED_SOURCES).parseResult();
        TypeInfo a = pr.findType("p.A");
        CallGraphContributions contributions = new CallGraphContributions();
        Predicate<TypeInfo> noExternals = _ -> false;
        new ComputeCallGraph(inspector.runtime(), pr, noExternals).go(contributions);

        // a helper extracted from C
        write(src, "p/N.java", "package p;\npublic class N { static String s() { return \"c\"; } }\n");
        write(src, "p/C.java", C.replace("return \"c\"", "return N.s()"));
        assertEquals(1, inspector.reloadSources(configuration(set), Map.of()).added().size(), "N");
        pr = inspector.parse(Map.of(), options(ti -> ti.fullyQualifiedName().equals("p.C") ? INVALID : UNCHANGED))
                .parseResult();
        assertSame(a, pr.findType("p.A"), "A is kept");
        ComputeCallGraph ccg = new ComputeCallGraph(inspector.runtime(), pr, noExternals).go(contributions);
        assertAsFullWalk(ccg, pr);
        assertFalse(contributions.startedEmpty());
        assertEquals(Set.of(pr.findType("p.C"), pr.findType("p.N")), contributions.computedTypes());
        assertEquals(Set.of(), contributions.staleTypes());
        assertEquals(2, contributions.reused(), "A and B");
    }

    @DisplayName("typed edges and rows: reused with the contribution, and the same as a full walk's")
    @Test
    public void testTypedEdges() throws IOException {
        Path src = root.resolve("src");
        write(src, "p/A.java", A);
        write(src, "p/B.java", B);
        write(src, "p/C.java", C);
        SourceSet set = new SourceSetImpl.Builder().setName("main").setSourceDirectories(List.of(src))
                .setUri(src.toUri()).build();
        JavaInspector inspector = inspector(set);
        ParseResult pr = inspector.parse(Map.of(), JavaInspectorImpl.DETAILED_SOURCES).parseResult();
        CallGraphContributions contributions = new CallGraphContributions();
        Predicate<TypeInfo> noExternals = _ -> false;
        new ComputeCallGraph(inspector.runtime(), pr, noExternals).go(contributions);
        assertEquals(3, contributions.computed());

        List<CallGraphRows> first = new ArrayList<>();
        new ComputeCallGraph(inspector.runtime(), pr, noExternals).withSink(first::add).go(contributions);
        assertEquals(3, contributions.computed(), "the ones there had no typed edges");
        assertEquals(List.of(false, false, false), first.stream().map(CallGraphRows::reused).toList());

        write(src, "p/B.java", "// edited\n" + B);
        JavaInspector.ParseOptions options = new JavaInspector.ParseOptions.Builder()
                .setDetailedSources(true).setFailFast(true)
                .setInvalidated(ti -> switch (ti.fullyQualifiedName()) {
                    case "p.B" -> INVALID;
                    case "p.A" -> REWIRE;
                    default -> UNCHANGED;
                })
                .build();
        TypeInfo previousA = pr.findType("p.A");
        pr = inspector.parse(Map.of(), options).parseResult();
        List<CallGraphRows> second = new ArrayList<>();
        ComputeCallGraph ccg = new ComputeCallGraph(inspector.runtime(), pr, noExternals).withSink(second::add)
                .go(contributions);
        assertAsFullWalk(ccg, pr);
        assertEquals(List.of("p.C"), second.stream().filter(CallGraphRows::reused).map(r -> r.owner().name()).toList());
        // the keys lead to the objects of this parse, for the reused rows as well; those of the first rows too
        second.forEach(rows -> TestTypedEdges.assertRoundTrip(ccg, rows));
        first.forEach(rows -> TestTypedEdges.assertRoundTrip(ccg, rows));
        for (TypeInfo type : pr.primaryTypes()) {
            assertSame(type, ccg.keys().infoOf(ccg.keys().keyOf(type)));
            type.constructorAndMethodStream().forEach(m -> assertSame(m, ccg.keys().infoOf(ccg.keys().keyOf(m))));
        }
        assertNull(ccg.keys().keyOf(previousA), "rewired: an object of the previous parse");
        // other objects, the same rows
        assertEquals(edges(first), edges(second));
        List<CallGraphRows> full = new ArrayList<>();
        new ComputeCallGraph(inspector.runtime(), pr, noExternals).withSink(full::add).go();
        assertEquals(edges(full), edges(second));
    }

    private static Map<VertexKey, List<CallGraphRows.Edge>> edges(List<CallGraphRows> rows) {
        return rows.stream().collect(Collectors.toMap(CallGraphRows::owner, CallGraphRows::edges));
    }
}
