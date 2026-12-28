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

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;

import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.Info;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.graph.G;
import io.codelaser.maddi.graph.ImmutableGraph;

/**
 * The edges of the call graph with their {@link EdgeKind}s, next to the {@code G<Info>} that holds their weights:
 * see {@link ComputeCallGraph#withTypedEdges()}. It has the edges of the graph, no more: a recursive call is none.
 * <p>
 * All edges point the way the code does. A method that reads a field of its own type has an edge to the field here, and
 * the field one to the method in the graph.
 */
public class TypedEdges {
    private static final int KINDS = EdgeKind.values().length;

    private final Map<Info, Map<Info, int[]>> edges = new LinkedHashMap<>();

    void add(Info from, Info to, EdgeKind kind) {
        ++edges.computeIfAbsent(from, _ -> new LinkedHashMap<>())
                .computeIfAbsent(to, _ -> new int[KINDS])[kind.ordinal()];
    }

    void addAll(TypedEdges other) {
        other.edges.forEach((from, tos) -> {
            Map<Info, int[]> mine = edges.computeIfAbsent(from, _ -> new LinkedHashMap<>());
            tos.forEach((to, counts) -> {
                int[] sum = mine.computeIfAbsent(to, _ -> new int[KINDS]);
                for (int i = 0; i < KINDS; i++) sum[i] += counts[i];
            });
        });
    }

    /** What {@code from} refers to, and how; empty when it refers to nothing. */
    public Map<Info, EdgeKinds> from(Info from) {
        Map<Info, EdgeKinds> result = new LinkedHashMap<>();
        edges.getOrDefault(from, Map.of()).forEach((to, counts) -> result.put(to, new EdgeKinds(counts.clone())));
        return result;
    }

    /** How {@code from} refers to {@code to}, or null when it does not. */
    public EdgeKinds kinds(Info from, Info to) {
        int[] counts = edges.getOrDefault(from, Map.of()).get(to);
        return counts == null ? null : new EdgeKinds(counts.clone());
    }

    public void forEachFrom(BiConsumer<Info, Map<Info, EdgeKinds>> consumer) {
        edges.keySet().forEach(from -> consumer.accept(from, from(from)));
    }

    /**
     * The edges and weights of {@link ComputeCallGraph#graph()}, computed from the kinds alone, a method's accesses to
     * the fields of its own type reversed as they are there. Vertices without an edge are not in it.
     */
    public G<Info> weightedGraph() {
        G.Builder<Info> builder = new ImmutableGraph.Builder<>(ComputeCallGraph::mergeWeights);
        forEachFrom((from, tos) -> tos.forEach((to, kinds) -> kinds.asMap().forEach((kind, count) -> {
            boolean reversed = isReversedInGraph(from, to, kind);
            long weight = ComputeCallGraph.times(kind.weight(), count);
            builder.mergeEdge(reversed ? to : from, reversed ? from : to, weight);
        })));
        return builder.build();
    }

    /** Whether the graph has this edge from {@code to} to {@code from}: edge type E of {@link ComputeCallGraph}. */
    public static boolean isReversedInGraph(Info from, Info to, EdgeKind kind) {
        return (kind.isFieldAccess() || kind == EdgeKind.RECORDED)
               && from instanceof MethodInfo mi && to instanceof FieldInfo fi && mi.typeInfo() == fi.owner();
    }
}
