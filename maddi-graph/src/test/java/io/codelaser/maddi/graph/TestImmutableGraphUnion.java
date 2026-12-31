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

package io.codelaser.maddi.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * {@link ImmutableGraph#union} makes the graph that adding the parts to one builder makes.
 */
public class TestImmutableGraphUnion {

    @DisplayName("union: the vertices, edges, weights and order of addAll of each part and then build")
    @Test
    public void test() {
        G.Builder<String> one = builder();
        one.mergeEdge("b", "a", 2L);
        one.mergeEdge("b", "c", 1L);
        one.addVertex("alone");
        G.Builder<String> two = builder();
        two.mergeEdge("d", "b", 5L);
        two.mergeEdge("a", "d", 1L);
        G.Builder<String> three = builder(); // has edges from b as well, one of them to a vertex that 'one' has
        three.mergeEdge("b", "d", 4L);
        three.mergeEdge("b", "a", 3L);
        List<G.Builder<String>> parts = List.of(one, two, three);

        G.Builder<String> all = builder();
        parts.forEach(all::addAll);
        String expected = inOrder(all.build());

        assertEquals(expected, inOrder(ImmutableGraph.union(parts)), "union (actual) against addAll and build (expected)");
        assertEquals("a b c alone d | a->1->d b->5->a b->1->c b->4->d d->5->b", expected);
        // the parts are not changed by it: a second union gives the same graph
        assertEquals(expected, inOrder(ImmutableGraph.union(parts)));
    }

    @DisplayName("union of no parts, and of an empty part: an empty graph")
    @Test
    public void testEmpty() {
        assertEquals(" | ", inOrder(ImmutableGraph.<String>union(List.of())));
        assertEquals(" | ", inOrder(ImmutableGraph.union(List.of(builder()))));
    }

    private static G.Builder<String> builder() {
        return new ImmutableGraph.Builder<>(Long::sum);
    }

    private static String inOrder(G<String> graph) {
        return graph.vertices().stream().map(V::t).collect(Collectors.joining(" ")) + " | "
               + graph.edgeStream().map(e -> e.from().t() + "->" + e.weight() + "->" + e.to().t())
                       .collect(Collectors.joining(" "));
    }
}
