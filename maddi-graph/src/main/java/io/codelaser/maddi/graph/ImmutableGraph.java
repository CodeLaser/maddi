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

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.LongBinaryOperator;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/*
This class uses linked maps and sets (as opposed to Map.copyOf, Set.copyOf, new HashMap(), etc.)
to behave in a consistent way across tests.
 */
public class ImmutableGraph<T> extends GraphImpl<T> implements G<T> {

    public static final String IMMUTABLE_GRAPH = "Immutable graph";

    private ImmutableGraph(Map<T, V<T>> vertices,
                           Map<V<T>, Map<V<T>, Long>> edges) {
        super(vertices, edges);
    }

    @Override
    public G<T> immutableCopy() {
        return this;
    }

    public static <T> ImmutableGraph<T> create(Map<T, Map<T, Long>> initialGraph) {
        Map<T, V<T>> vertices = new LinkedHashMap<>();
        Map<V<T>, Map<V<T>, Long>> edges = new LinkedHashMap<>();
        for (T t : initialGraph.keySet()) {
            V<T> v = new V<>(t);
            vertices.put(t, v);
        }
        for (Map.Entry<T, Map<T, Long>> entry : initialGraph.entrySet()) {
            V<T> from = vertices.get(entry.getKey());
            for (Map.Entry<T, Long> e2 : entry.getValue().entrySet()) {
                V<T> to = vertices.get(e2.getKey());
                assert to != null;
                edges.computeIfAbsent(from, f -> new LinkedHashMap<>()).put(to, e2.getValue());
            }
        }
        return new ImmutableGraph<>(vertices, edges);
    }

    /**
     * The graph that {@link Builder#addAll} of each part, in this order, and then {@link Builder#build} make, order
     * included, without the map in between. The edges are put together on several threads.
     */
    public static <T> ImmutableGraph<T> union(List<? extends G.Builder<T>> parts) {
        Map<T, V<T>> vertices = new LinkedHashMap<>();
        for (G.Builder<T> part : parts) {
            for (T t : part.vertices()) vertices.computeIfAbsent(t, V::new);
        }
        List<Map<V<T>, Map<V<T>, Long>>> edgesOfParts = parts.parallelStream().map(part -> {
            Map<V<T>, Map<V<T>, Long>> map = new LinkedHashMap<>();
            for (Map.Entry<T, Map<T, Long>> entry : part.edges()) {
                if (entry.getValue().isEmpty()) continue;
                Map<V<T>, Long> to = LinkedHashMap.newLinkedHashMap(entry.getValue().size());
                entry.getValue().forEach((t, weight) -> to.put(vertices.get(t), weight));
                map.put(vertices.get(entry.getKey()), to);
            }
            return map;
        }).toList();
        Map<V<T>, Map<V<T>, Long>> byVertex = new HashMap<>();
        for (Map<V<T>, Map<V<T>, Long>> map : edgesOfParts) {
            map.forEach((from, to) -> byVertex.merge(from, to, (a, b) -> {
                b.forEach((v, weight) -> a.merge(v, weight, Long::sum));
                return a;
            }));
        }
        Map<V<T>, Map<V<T>, Long>> edges = LinkedHashMap.newLinkedHashMap(byVertex.size());
        for (V<T> v : vertices.values()) {
            Map<V<T>, Long> to = byVertex.get(v);
            if (to != null) edges.put(v, to);
        }
        return new ImmutableGraph<>(vertices, edges);
    }

    static <T> G<T> createFromMutable(Map<V<T>, Map<V<T>, Long>> mutableGraphEdges) {
        Map<T, V<T>> vertices = mutableGraphEdges.keySet().stream().collect(Collectors.toUnmodifiableMap(V::t, e -> e));
        return new ImmutableGraph<>(vertices, Map.copyOf(mutableGraphEdges));
    }

    @Override
    public G<T> reverse(Predicate<T> predicate) {
        return reverse(predicate, (v, n) -> new ImmutableGraph<T>(v, Map.copyOf(n)));
    }

    // based on a map of T elements
    public static class Builder<T> implements G.Builder<T> {
        private final LongBinaryOperator sum;

        public Builder(LongBinaryOperator sum) {
            this.sum = sum;
        }

        final Map<T, Map<T, Long>> map = new LinkedHashMap<>();

        @Override
        public int size() {
            return map.size();
        }

        @Override
        public Set<T> vertices() {
            return map.keySet();
        }

        @Override
        public void addAll(G.Builder<T> other) {
            ((ImmutableGraph.Builder<T>) other).map.forEach((from, m) -> {
                Map<T, Long> m2 = ensureVertex(from);
                m.forEach((to, value) -> m2.merge(to, value, Long::sum));
            });
        }

        @Override
        public void addVertex(T t) {
            ensureVertex(t);
        }

        @Override
        public Map<T, Long> ensureVertex(T t) {
            assert t != null;
            return map.computeIfAbsent(t, f -> new LinkedHashMap<>());
        }

        @Override
        public Map<T, Long> edges(T t) {
            return map.get(t);
        }

        @Override
        public void mergeEdge(T from, T to, long weight) {
            ensureVertex(to);
            ensureVertex(from).merge(to, weight, sum::applyAsLong);
        }

        @Override
        public ImmutableGraph<T> build() {
            return create(map);
        }

        @Override
        public Iterable<Map.Entry<T, Map<T, Long>>> edges() {
            return () -> map.entrySet().iterator();
        }

        @Override
        public void add(T from, Iterable<? extends T> tos) {
            Map<T, Long> m = ensureVertex(from);
            tos.forEach(to -> {
                ensureVertex(to);
                m.merge(Objects.requireNonNull(to), 1L, Long::sum);
            });
        }
    }


    @Override
    public G<T> withFewerEdges(Map<V<T>, Set<V<T>>> edgesToRemove) {
        return internalWithFewerEdges(edgesToRemove::get, ImmutableGraph::new);
    }

    @Override
    public G<T> withFewerEdgesMap(Map<V<T>, Map<V<T>, Long>> edgesToRemove) {
        return internalWithFewerEdges(v -> edgesToRemove.getOrDefault(v, Map.of()).keySet(),
                ImmutableGraph::new);
    }

    @Override
    public G<T> subGraph(Set<V<T>> subSet) {
        return subGraph(subSet, null, ImmutableGraph::new);
    }

    @Override
    public G<T> subGraph(Set<V<T>> subSet, Predicate<Long> acceptEdgePredicate) {
        return subGraph(subSet, acceptEdgePredicate, ImmutableGraph::new);
    }

    @Override
    public G<T> mutableReverseSubGraph(Set<V<T>> subSet, LongBinaryOperator sum) {
        Map<T, V<T>> subMap = new LinkedHashMap<>();
        Map<V<T>, Map<V<T>, Long>> newEdges = new LinkedHashMap<>();
        for (V<T> v : subSet) {
            Map<V<T>, Long> localEdges = edges.get(v);
            if (localEdges != null) {
                for (Map.Entry<V<T>, Long> entry : localEdges.entrySet()) {
                    V<T> to = entry.getKey();
                    Map<V<T>, Long> newLocal = newEdges.computeIfAbsent(to, t -> new LinkedHashMap<>());
                    newLocal.put(v, entry.getValue());
                }
            }
            subMap.put(v.t(), v);
        }
        // freeze edge maps
        return new ImmutableGraph<T>(subMap, newEdges);
    }

    @Override
    public Map<V<T>, Long> removeVertex(T t) {
        throw new UnsupportedOperationException(IMMUTABLE_GRAPH);
    }

    @Override
    public Map<V<T>, Long> ensureVertex(T t) {
        throw new UnsupportedOperationException(IMMUTABLE_GRAPH);
    }

    @Override
    public void mergeEdge(T from, T to, long weight) {
        throw new UnsupportedOperationException(IMMUTABLE_GRAPH);
    }
}
