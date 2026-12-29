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

package io.codelaser.maddi.analysis.api;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.function.BiConsumer;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.callgraph.DependencyGraph;
import io.codelaser.maddi.cst.api.info.Info;
import io.codelaser.maddi.graph.G;
import io.codelaser.maddi.graph.ImmutableGraph;

/** Which graph an analysis runs on (CodeLaser/maddi-mod#344). */
public class TestModificationRequestGraph {

    private static final DependencyGraph OWN = new DependencyGraph() {
        @Override
        public void forEachEdge(BiConsumer<Info, Info> fromTo) {
        }

        @Override
        public List<List<List<Info>>> waves() {
            return List.of();
        }
    };

    private static ModificationRequest request(G<Info> callGraph) {
        return new ModificationRequest(null, List.of(), callGraph, List.of(), null, null);
    }

    @DisplayName("the dependency graph when there is one, else the call graph, else none")
    @Test
    public void test() {
        assertNull(request(null).graph());
        G<Info> callGraph = new ImmutableGraph.Builder<Info>(Long::sum).build();
        assertNotNull(request(callGraph).graph());
        assertSame(OWN, request(null).withDependencyGraph(OWN).graph());
        ModificationRequest both = request(callGraph).withDependencyGraph(OWN);
        assertSame(OWN, both.graph());
        assertSame(callGraph, both.callGraph());
    }
}
