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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.inspection.api.integration.JavaInspector;
import io.codelaser.maddi.inspection.api.parser.ParseResult;
import io.codelaser.maddi.inspection.openjdk.JavaInspectorImpl;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * {@link PrimaryTypeUseGraph#of} reads who uses what from the call graph contributions; the constructor reads it from
 * the edges of the call graph. For the same types they must agree.
 */
public class TestPrimaryTypeUseGraphOf {

    @TempDir
    Path src;

    private JavaInspector inspector;
    private ParseResult pr;
    private final Predicate<TypeInfo> noExternals = _ -> false;

    @BeforeEach
    public void beforeEach() throws IOException {
        // A calls B; B has a field of type C; L only links to C in its javadoc; Alone uses nothing
        write("A", "class A { int m(B b) { return b.v(); } static class N { D d; } }");
        write("B", "class B { C c; int v() { return 1; } }");
        write("C", "class C { }");
        write("D", "class D { A a; }");
        write("L", "/** {@link C} */ class L { }");
        write("Alone", "class Alone { }");
        SourceSet set = new SourceSetImpl.Builder().setName("main").setSourceDirectories(List.of(src))
                .setUri(src.toUri()).build();
        inspector = new JavaInspectorImpl(true, false);
        inspector.initialize(new InputConfigurationImpl.Builder().addSourceSets(set)
                .addClassPath(InputConfigurationImpl.DEFAULT_MODULES).build());
        pr = inspector.parse(Map.of(), JavaInspectorImpl.DETAILED_SOURCES).parseResult();
    }

    @DisplayName("the contributions give the same uses as the edges of the call graph")
    @Test
    public void test() {
        Set<TypeInfo> types = types("A", "B", "C", "D", "L", "Alone");
        CallGraphContributions contributions = new CallGraphContributions();
        ComputeCallGraph ccg = callGraph(types).go(contributions);

        PrimaryTypeUseGraph fromEdges = new PrimaryTypeUseGraph(ccg.graph());
        PrimaryTypeUseGraph fromContributions = PrimaryTypeUseGraph.of(contributions, types, ccg.graph());
        assertEquals("A->D, B->A, C->B, C->L, D->A", uses(fromEdges), "X->Y: Y uses X");
        assertEquals(uses(fromEdges), uses(fromContributions));

        assertEquals(types("A", "B", "D", "L"), fromContributions.dependentsOf(types("C")));
        assertEquals(types("A", "D"), fromContributions.dependentsOf(types("B")));
        assertEquals(Set.of(), fromContributions.dependentsOf(types("Alone")));
    }

    @DisplayName("no contributions, or those of other types: the edges of the call graph are used")
    @Test
    public void testOtherTypes() {
        Set<TypeInfo> types = types("A", "B", "C", "D", "L", "Alone");
        ComputeCallGraph ccg = callGraph(types).go(null);
        String expected = uses(new PrimaryTypeUseGraph(ccg.graph()));
        assertEquals(expected, uses(PrimaryTypeUseGraph.of(null, types, ccg.graph())));

        CallGraphContributions ofTwo = new CallGraphContributions();
        callGraph(types("B", "C")).go(ofTwo);
        assertEquals(expected, uses(PrimaryTypeUseGraph.of(ofTwo, types, ccg.graph())));
    }

    private ComputeCallGraph callGraph(Set<TypeInfo> types) {
        return new ComputeCallGraph(inspector.runtime(), types, List.of(), noExternals);
    }

    private Set<TypeInfo> types(String... names) {
        Set<TypeInfo> types = new LinkedHashSet<>();
        for (String name : names) types.add(pr.findType("p." + name));
        return types;
    }

    private static String uses(PrimaryTypeUseGraph useGraph) {
        return useGraph.graph().edgeStream()
                .map(e -> e.from().t().simpleName() + "->" + e.to().t().simpleName())
                .collect(Collectors.toCollection(TreeSet::new)).stream().collect(Collectors.joining(", "));
    }

    private void write(String name, String declaration) throws IOException {
        Path file = src.resolve("p/" + name + ".java");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "package p;\n" + declaration + "\n");
    }
}
