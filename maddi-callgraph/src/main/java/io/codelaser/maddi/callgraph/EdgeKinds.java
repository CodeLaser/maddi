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

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;

/** How many times one vertex refers to another, per {@link EdgeKind}. Immutable. */
public final class EdgeKinds {
    private static final EdgeKind[] KINDS = EdgeKind.values();

    private final int[] counts;

    /* the array is not copied */
    EdgeKinds(int[] counts) {
        assert counts.length == KINDS.length;
        this.counts = counts;
    }

    /** The inverse of {@link #asMap()}, for rows that were stored. */
    public static EdgeKinds of(Map<EdgeKind, Integer> counts) {
        int[] array = new int[KINDS.length];
        counts.forEach((kind, count) -> array[kind.ordinal()] = count);
        return new EdgeKinds(array);
    }

    public int count(EdgeKind kind) {
        return counts[kind.ordinal()];
    }

    public boolean has(EdgeKind kind) {
        return count(kind) > 0;
    }

    /** The kinds with a count, in the order of the enum. */
    public Map<EdgeKind, Integer> asMap() {
        Map<EdgeKind, Integer> map = new EnumMap<>(EdgeKind.class);
        for (EdgeKind kind : KINDS) if (has(kind)) map.put(kind, count(kind));
        return map;
    }

    /**
     * These counts as a weight of {@link ComputeCallGraph}, for its {@code isReference}, {@code referenceCount},
     * {@code weightedSumInteractions} and so on. Each lane saturates, as {@link ComputeCallGraph#mergeWeights} does.
     */
    public long weight() {
        long result = 0;
        for (EdgeKind kind : KINDS) {
            int count = count(kind);
            if (count > 0) result = ComputeCallGraph.mergeWeights(result, ComputeCallGraph.times(kind.weight(), count));
        }
        return result;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof EdgeKinds other && Arrays.equals(counts, other.counts);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(counts);
    }

    /** For example {@code CONSTRUCTOR_CHAIN, CALL*2}. */
    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        asMap().forEach((kind, count) -> {
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(kind);
            if (count > 1) sb.append('*').append(count);
        });
        return sb.toString();
    }
}
