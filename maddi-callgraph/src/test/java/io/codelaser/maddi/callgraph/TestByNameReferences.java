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

import static io.codelaser.maddi.inspection.integration.JavaInspectorImpl.JAR_WITH_PATH_PREFIX;
import static io.codelaser.maddi.inspection.integration.JavaInspectorImpl.TEST_PROTOCOL_PREFIX;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.Info;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.graph.G;
import io.codelaser.maddi.graph.V;
import io.codelaser.maddi.inspection.api.byname.ByNameDangling;
import io.codelaser.maddi.inspection.api.byname.ByNameReference;
import io.codelaser.maddi.inspection.api.byname.ByNameSink;
import io.codelaser.maddi.inspection.api.integration.JavaInspector;
import io.codelaser.maddi.inspection.api.parser.ParseResult;
import io.codelaser.maddi.inspection.api.parser.Summary;
import io.codelaser.maddi.inspection.api.resource.InputConfiguration;
import io.codelaser.maddi.inspection.integration.JavaInspectorImpl;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;

/**
 * A string literal that a declared {@link ByNameSink} turns into a type: the reference the compiler never sees and
 * an editor must still update.
 * <p>
 * The fixture is Cassandra's shape in miniature. {@code Registry} is a resolver a refactoring wrote —
 * {@code field(binaryName, member)} — and {@code Holder} is the table that calls it, in every spelling that
 * matters: a literal, a literal naming a NESTED type, a name held by a {@code static final} constant, and three
 * shapes no recogniser can read (a concatenation, a parameter, a name that is not in the parse).
 */
public class TestByNameReferences extends CommonTest {

    @Language("java")
    private static final String REGISTRY = """
            package a.b;
            public class Registry {
                public static Object field(String className, String member) { return null; }
                public static Object type(String className) { return null; }
                public static Object call(String className, String member) { return null; }
            }
            """;

    /**
     * ⭐ A type with a private instance FIELD and a public static METHOD <b>of the same name</b>. This is not a
     * contrived shape: {@code org.apache.cassandra.tcm.ClusterMetadataService} has exactly it, three times over
     * ({@code commitRequestHandler}, {@code replicationHandler}, {@code logNotifyHandler}), which is how the
     * defect this fixture pins was found — on a corpus, by the check reporting four healthy bindings as broken.
     */
    @Language("java")
    private static final String BOTH = """
            package a.b;
            public class Both {
                private final Object handler = new Object();
                public static Object handler() { return null; }
            }
            """;

    @Language("java")
    private static final String CALLS_BOTH = """
            package a.b;
            public class CallsBoth {
                public Object viaCall() {
                    return Registry.call("a.b.Both", "handler");
                }
            }
            """;

    @Language("java")
    private static final String TARGET = """
            package a.b;
            public class Target {
                public static final Object instance = new Object();
                public static class Nested {
                    public static final Object deep = new Object();
                }
                public static void overloaded() { }
                public static void overloaded(int i) { }
            }
            """;

    @Language("java")
    private static final String HOLDER = """
            package a.b;
            public class Holder {
                private static final String TARGET_NAME = "a.b.Target";
                private final String fromOutside;

                public Holder(String fromOutside) {
                    this.fromOutside = fromOutside;
                }

                public Object literal() {
                    return Registry.field("a.b.Target", "instance");
                }
                public Object nested() {
                    return Registry.field("a.b.Target$Nested", "deep");
                }
                public Object viaConstant() {
                    return Registry.type(TARGET_NAME);
                }
                public Object ambiguousMember() {
                    return Registry.field("a.b.Target", "overloaded");
                }
                public Object concatenated(String suffix) {
                    return Registry.type("a.b." + suffix);
                }
                public Object fromAParameter() {
                    return Registry.type(fromOutside);
                }
                public Object notInTheParse() {
                    return Registry.type("com.elsewhere.Absent");
                }
                public Object memberOfSomethingGone() {
                    return Registry.field("a.b.Gone", "instance");
                }
            }
            """;

    private static final List<ByNameSink> SINKS = List.of(
            new ByNameSink("a.b.Registry", "field", 2, 0, 1, ByNameSink.Kind.FIELD),
            new ByNameSink("a.b.Registry", "type", 1, 0, -1, ByNameSink.Kind.TYPE));

    private ParseResult parse() throws IOException {
        return parse(Map.of("a.b.Registry", REGISTRY, "a.b.Target", TARGET, "a.b.Holder", HOLDER));
    }

    private ParseResult parse(Map<String, String> sources) throws IOException {
        Map<String, String> sourcesByURIString = sources.entrySet().stream()
                .collect(Collectors.toUnmodifiableMap(e -> TEST_PROTOCOL_PREFIX + e.getKey(), Map.Entry::getValue));
        javaInspector = new JavaInspectorImpl();
        InputConfigurationImpl.Builder builder = new InputConfigurationImpl.Builder()
                .addClassPath(InputConfigurationImpl.DEFAULT_MODULES)
                .addClassPath(JavaInspectorImpl.MADDI_SUPPORT)
                .addClassPath(JAR_WITH_PATH_PREFIX + "org/junit/jupiter/api")
                .addClassPath(JAR_WITH_PATH_PREFIX + "org/junit/platform/commons")
                .addClassPath(JAR_WITH_PATH_PREFIX + "org/opentest4j");
        sourcesByURIString.keySet().forEach(builder::addSources);
        InputConfiguration inputConfiguration = builder.build();
        javaInspector.initialize(inputConfiguration);
        runtime = javaInspector.runtime();
        JavaInspector.ParseOptions parseOptions = new JavaInspector.ParseOptions.Builder()
                .setFailFast(true).setDetailedSources(true).build();
        Summary summary = javaInspector.parse(sourcesByURIString, parseOptions);
        return summary.parseResult();
    }

    private ComputeCallGraph compute(ParseResult parseResult, List<ByNameSink> sinks) {
        return new ComputeCallGraph(runtime, parseResult, t -> false)
                .withByNameSinks(sinks, parseResult).go();
    }

    @DisplayName("every spelling that can be read, and every one that cannot")
    @Test
    public void test() throws IOException {
        ParseResult parseResult = parse();
        ComputeCallGraph ccg = compute(parseResult, SINKS);

        assertEquals("""
                a.b.Holder.literal() -> a.b.Target#instance (FIELD)
                a.b.Holder.nested() -> a.b.Target$Nested#deep (FIELD)
                a.b.Holder.viaConstant() -> a.b.Target (TYPE, via constant)
                a.b.Holder.ambiguousMember() -> a.b.Target#overloaded (FIELD)""",
                ccg.byNameReferences().stream().map(Object::toString).sorted(
                        // source order is the member order of the fixture, which is what a reader expects
                        Comparator.comparingInt(s -> HOLDER.indexOf(s.substring(9, s.indexOf('(')))))
                        .reduce((a, b) -> a + "\n" + b).orElse(""));

        // ⛔ the blind spot is a NUMBER: a concatenation and a parameter, both calls to a declared sink whose name
        // this cannot read. "com.elsewhere.Absent" is NOT among them -- it was read perfectly and simply is not
        // ours, which is a different thing and must not inflate the count.
        assertEquals(2, ccg.unresolvedSinkCalls());
    }

    /**
     * ⭐ <b>A literal that reads perfectly and names nothing is RECORDED, not skipped.</b>
     * <p>
     * It used to be dropped as "not ours". That is right for a census and wrong for a gate: a binding broken by
     * a delete or a rename does not produce an invalid row, it produces <b>no row</b>, and nothing downstream
     * can detect an absence. These records are that absence made positive.
     * <p>
     * ⛔ And they are NOT the same thing as {@code unresolvedSinkCalls}, which stays at 2. That counter is
     * "the sink was called and I could not READ the name" — a concatenation, a parameter. These two were read
     * perfectly. Conflating them would make the blind-spot number meaningless in both directions.
     */
    @DisplayName("⭐ readable literals that resolve to nothing are recorded, and are not the unreadable ones")
    @Test
    public void danglingLiteralsAreRecorded() throws IOException {
        ParseResult parseResult = parse();
        ComputeCallGraph ccg = compute(parseResult, SINKS);

        assertEquals("""
                a.b.Holder.notInTheParse() -> com.elsewhere.Absent (TYPE, unresolved)
                a.b.Holder.memberOfSomethingGone() -> a.b.Gone#instance (FIELD, unresolved)""",
                ccg.byNameDanglings().stream().map(Object::toString)
                        .reduce((a, b) -> a + "\n" + b).orElse(""));

        assertEquals(2, ccg.unresolvedSinkCalls(),
                "unchanged: a dangling literal was READ, so it is not a blind spot");

        ByNameDangling withMember = ccg.byNameDanglings().stream()
                .filter(d -> "memberOfSomethingGone".equals(d.from().simpleName())).findFirst().orElseThrow();
        assertEquals("instance", withMember.memberName(), "the member name survives even with no type to hang it on");
        assertNotNull(withMember.siteSource(), "a repair has to know where to write");
        assertSame(withMember.from(), withMember.siteOwner(), "written at the call, so the owner IS the caller");
        assertEquals(false, withMember.viaConstant());
    }

    @DisplayName("the resolved member, where it is unambiguous; null where the sink's own rule would decide")
    @Test
    public void members() throws IOException {
        ParseResult parseResult = parse();
        Map<String, ByNameReference> byMember = compute(parseResult, SINKS).byNameReferences().stream()
                .collect(Collectors.toMap(r -> r.from().simpleName(), r -> r));

        TypeInfo target = parseResult.findType("a.b.Target");
        assertSame(target.getFieldByName("instance", true), byMember.get("literal").targetMember());
        assertSame(parseResult.findType("a.b.Target.Nested").getFieldByName("deep", true),
                byMember.get("nested").targetMember());
        assertNull(byMember.get("ambiguousMember").targetMember(),
                "two methods called 'overloaded': which one a binding picks is the SINK's rule, not the graph's");
        assertNull(byMember.get("viaConstant").targetMember(), "that sink names no member");
        assertSame(target, byMember.get("viaConstant").targetType());
    }

    @DisplayName("⭐ the site is the literal's range, and for a constant it is in ANOTHER member than the caller")
    @Test
    public void theSiteIsWhereTheLiteralIsWritten() throws IOException {
        ParseResult parseResult = parse();
        Map<String, ByNameReference> byMember = compute(parseResult, SINKS).byNameReferences().stream()
                .collect(Collectors.toMap(r -> r.from().simpleName(), r -> r));

        ByNameReference literal = byMember.get("literal");
        assertEquals(false, literal.viaConstant());
        assertNotNull(literal.siteSource());
        assertEquals(11, literal.siteSource().beginLine(), "the line of the call in the fixture");
        assertNotNull(literal.memberSource(), "the member literal has its own range: a rename edits only that");

        // the constant hop: the CALL is in viaConstant(), the LITERAL is up in the field's initialiser
        ByNameReference viaConstant = byMember.get("viaConstant");
        assertEquals(true, viaConstant.viaConstant());
        assertEquals(3, viaConstant.siteSource().beginLine(),
                "a verb that rewrites this must follow siteSource, not from()");
        assertEquals("viaConstant", viaConstant.from().simpleName());
    }

    @DisplayName("the edge is SOFT: below every threshold, so no cycle, giant or analysis order changes")
    @Test
    public void theEdgeIsSoft() throws IOException {
        ParseResult parseResult = parse();
        G<Info> graph = compute(parseResult, SINKS).graph();

        TypeInfo holder = parseResult.findType("a.b.Holder");
        TypeInfo target = parseResult.findType("a.b.Target");
        Long weight = graph.edges(new V<>((Info) holder.findUniqueMethod("literal", 0))).get(new V<>((Info) target));
        assertNotNull(weight, "Holder.literal names a.b.Target by name");
        assertEquals("n", ComputeCallGraph.edgeValuePrinter(weight));
        assertTrue(ComputeCallGraph.isByName(weight));
        assertEquals(false, ComputeCallGraph.isAtLeastReference(weight), "a string is not a compile dependency");
        assertEquals(1, ComputeCallGraph.byNameReferenceCount(weight));
    }

    /**
     * ⛔ <b>A resolver written per PACKAGE has no fully-qualified name to declare.</b> {@code registry.stringify}
     * writes {@code LazyBinding} once per package, package-private — Cassandra carries two copies, and a third
     * corpus will have its own. A sink whose {@code typeFqn} has no dot is therefore matched by SIMPLE name, in
     * any package; this is the shape the whole feature exists for.
     */
    @DisplayName("a sink named by its simple name matches the resolver in every package it was written into")
    @Test
    public void aSimpleNameMatchesEveryPackage() throws IOException {
        ParseResult parseResult = parse();
        List<ByNameSink> bySimpleName = List.of(
                new ByNameSink("Registry", "field", 2, 0, 1, ByNameSink.Kind.FIELD),
                new ByNameSink("Registry", "type", 1, 0, -1, ByNameSink.Kind.TYPE));
        assertEquals(compute(parseResult, SINKS).byNameReferences().size(),
                compute(parseResult, bySimpleName).byNameReferences().size(),
                "a.b.Registry by simple name must find exactly what the fully-qualified sink finds");

        // and a dotted name still means exactly that type: a sink for another package's Registry finds nothing
        assertEquals(List.of(), compute(parseResult,
                List.of(new ByNameSink("x.y.Registry", "field", 2, 0, 1, ByNameSink.Kind.FIELD)))
                .byNameReferences());
    }

    /**
     * ⭐ <b>The off switch, which is the most important test here.</b> maddi recognises nothing until a caller
     * declares sinks, so every existing user must see the graph it has always seen — not "almost", but bit for bit.
     */
    @DisplayName("with no sinks declared: no rows, and a graph identical weight for weight")
    @Test
    public void offByDefault() throws IOException {
        ParseResult parseResult = parse();
        ComputeCallGraph off = new ComputeCallGraph(runtime, parseResult, t -> false).go();

        assertEquals(List.of(), off.byNameReferences());
        assertEquals(0, off.unresolvedSinkCalls());

        // the same parse, computed twice: with sinks, and without. Every weight of the OFF graph must appear
        // unchanged in the ON graph -- the new lane adds bits, it never moves one.
        ComputeCallGraph on = compute(parseResult, SINKS);
        int compared = 0;
        for (V<Info> v : off.graph().vertices()) {
            Map<V<Info>, Long> offEdges = off.graph().edges(v);
            if (offEdges == null) continue;
            Map<V<Info>, Long> onEdges = on.graph().edges(v);
            assertNotNull(onEdges, v + " lost all its edges");
            for (Map.Entry<V<Info>, Long> e : offEdges.entrySet()) {
                Long onWeight = onEdges.get(e.getKey());
                assertNotNull(onWeight, v + " -> " + e.getKey() + " disappeared");
                long withoutByName = onWeight - ComputeCallGraph.byNameReferenceCount(onWeight)
                                                * ComputeCallGraph.BY_NAME_REFERENCES;
                assertEquals(e.getValue(), withoutByName,
                        v + " -> " + e.getKey() + ": " + ComputeCallGraph.edgeValuePrinter(e.getValue())
                        + " became " + ComputeCallGraph.edgeValuePrinter(onWeight));
                ++compared;
            }
        }
        assertTrue(compared > 20, "expected a graph worth comparing, compared " + compared + " edges");
    }

    /**
     * A .NET by-name sink ({@code Type.GetType}, {@code Activator.CreateInstance}) takes the type's .NET spelling:
     * assembly-qualified, {@code +} for nesting, {@code `n} for a generic arity, generic arguments in brackets. It
     * resolves to the type that spelling denotes, and the row keeps the literal as written. The fixture is Java; the
     * C# front end names {@code Box`1} {@code Box_1}.
     */
    @DisplayName("a .NET spelling resolves to the type it denotes, and the row keeps the literal")
    @Test
    public void dotNetSpelling() throws IOException {
        String nested = "a.b.Target+Nested, MyAssembly, Version=1.0.0.0, Culture=neutral, PublicKeyToken=null";
        String generic = "a.b.Box`1[[System.Int32, System.Private.CoreLib]], MyAssembly";
        ParseResult parseResult = parse(Map.of("a.b.Registry", REGISTRY, "a.b.Target", TARGET,
                "a.b.Box_1", """
                        package a.b;
                        public class Box_1<T> { }
                        """,
                "a.b.DotNet", """
                        package a.b;
                        public class DotNet {
                            public Object nested() { return Registry.field("%s", "deep"); }
                            public Object generic() { return Registry.type("%s"); }
                            public Object absent() { return Registry.type("a.b.Absent+Inner, MyAssembly"); }
                        }
                        """.formatted(nested, generic)));
        ComputeCallGraph ccg = compute(parseResult, SINKS);
        Map<String, ByNameReference> rows = ccg.byNameReferences().stream()
                .collect(Collectors.toMap(r -> r.from().simpleName(), r -> r));
        assertEquals(2, rows.size(), () -> rows.toString());

        TypeInfo nestedType = parseResult.findType("a.b.Target.Nested");
        assertSame(nestedType, rows.get("nested").targetType());
        assertSame(nestedType.getFieldByName("deep", true), rows.get("nested").targetMember());
        assertEquals(nested, rows.get("nested").binaryName(), "the literal as written, for a rename to rewrite");
        assertNotNull(rows.get("nested").siteSource());
        assertSame(parseResult.findType("a.b.Box_1"), rows.get("generic").targetType());
        assertEquals(generic, rows.get("generic").binaryName());

        assertEquals("a.b.Absent+Inner, MyAssembly", ccg.byNameDanglings().getFirst().binaryName(),
                "a dangling .NET literal is recorded as written too");
        assertEquals(1, ccg.byNameDanglings().size());
    }

    /**
     * A lowering may copy a call: the C# front end's {@code x ?? y} and {@code x?.m()}, the Kotlin front end's
     * expressions off the null-safe spine. The walk then meets one sink call twice, at the same site, and one call
     * must stay one row, one dangling, one unreadable call. Java has no such lowering, so the second visit is made
     * by hand, after the walk.
     */
    @DisplayName("a call walked twice, as a copying lowering does, is one row")
    @Test
    public void aCopiedCallIsOneRow() throws IOException {
        ParseResult parseResult = parse();
        ComputeCallGraph ccg = compute(parseResult, SINKS);
        int references = ccg.byNameReferences().size();
        int danglings = ccg.byNameDanglings().size();
        int unresolved = ccg.unresolvedSinkCalls();
        TypeInfo holder = parseResult.findType("a.b.Holder");
        for (String name : List.of("literal", "viaConstant", "notInTheParse", "concatenated")) {
            MethodInfo method = holder.findUniqueMethod(name, name.equals("concatenated") ? 1 : 0);
            method.methodBody().visit(e -> {
                if (e instanceof MethodCall mc) ccg.doByNameSinks(method, mc.methodInfo(), mc.parameterExpressions());
                return true;
            });
        }
        assertEquals(references, ccg.byNameReferences().size());
        assertEquals(danglings, ccg.byNameDanglings().size());
        assertEquals(unresolved, ccg.unresolvedSinkCalls());
    }

    @DisplayName("⭐ a CALL sink resolves a METHOD, even when a field of that name shadows it")
    @Test
    public void theSinkKindPicksTheMember() throws IOException {
        // ⛔ MEASURED RED BEFORE THE FIX (2026-09-20, cassandra-byname run 002): uniqueMemberNamed read
        // `getFieldByName` first and returned unconditionally, so a CALL binding onto a type with a same-named
        // private field resolved to the FIELD. Three consequences, none of them visible in a fixture that had
        // only one member per name:
        //   1 the soft member EDGE lands on the field, leaving the METHOD the binding actually resolves
        //     unprotected -- remove.method would have deleted it seeing no by-name reference;
        //   2 Rename.addByNameMemberLiterals keys on targetMember, so renaming the FIELD rewrote a literal
        //     pointing at the method, and renaming the METHOD left it stale. Wrong in both directions;
        //   3 ByNameBindingCheck judged the field's access and reported MEMBER_NOT_PUBLIC/MEMBER_NOT_STATIC
        //     for four perfectly healthy Cassandra bindings.
        ParseResult parseResult = parse(Map.of("a.b.Registry", REGISTRY, "a.b.Both", BOTH,
                "a.b.CallsBoth", CALLS_BOTH));
        List<ByNameSink> sinks = List.of(
                new ByNameSink("a.b.Registry", "call", 2, 0, 1, ByNameSink.Kind.CALL),
                new ByNameSink("a.b.Registry", "field", 2, 0, 1, ByNameSink.Kind.FIELD));
        List<ByNameReference> rows = compute(parseResult, sinks).byNameReferences();
        assertEquals(1, rows.size(), () -> "expected the one CALL row: " + rows);
        ByNameReference row = rows.getFirst();
        assertEquals("handler", row.memberName());
        assertNotNull(row.targetMember(), "the name resolves to exactly one METHOD, so it must not be null");
        assertInstanceOf(MethodInfo.class, row.targetMember(),
                () -> "a CALL sink calls getMethod(name).invoke(null); a FIELD of that name is not a candidate,"
                      + " and taking it points the edge and every rename at the wrong member. Got: "
                      + row.targetMember().getClass().getSimpleName() + " " + row.targetMember());
        assertTrue(((MethodInfo) row.targetMember()).isStatic(), "and it is the public static one");
    }

    @DisplayName("a FIELD sink still resolves the FIELD, with the same two members in scope")
    @Test
    public void theSinkKindPicksTheMemberFieldArm() throws IOException {
        // ⭐ THE VETO on the test above: if the fix simply preferred methods, this would break. The fixture is
        // identical; only the sink kind differs, so the sink kind is provably what decides.
        ParseResult parseResult = parse(Map.of("a.b.Registry", REGISTRY, "a.b.Both", BOTH,
                "a.b.FieldsBoth", """
                        package a.b;
                        public class FieldsBoth {
                            public Object viaField() {
                                return Registry.field("a.b.Both", "handler");
                            }
                        }
                        """));
        List<ByNameSink> sinks = List.of(
                new ByNameSink("a.b.Registry", "call", 2, 0, 1, ByNameSink.Kind.CALL),
                new ByNameSink("a.b.Registry", "field", 2, 0, 1, ByNameSink.Kind.FIELD));
        List<ByNameReference> rows = compute(parseResult, sinks).byNameReferences();
        assertEquals(1, rows.size(), () -> "expected the one FIELD row: " + rows);
        assertInstanceOf(FieldInfo.class, rows.getFirst().targetMember(),
                () -> "a FIELD sink calls getField(name).get(null): the METHOD is not a candidate. Got: "
                      + rows.getFirst().targetMember());
    }
}
