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

import java.util.List;
import java.util.function.BiConsumer;

import io.codelaser.maddi.cst.api.info.Info;
import io.codelaser.maddi.graph.G;

/**
 * CodeLaser/maddi-mod#338, #344: what the analyzer reads from the dependency graph, next to the analysis order. The default
 * implementation reads the graph that ComputeCallGraph builds, see {@link #of(G)}; another one can hold a graph that
 * was computed or stored apart from the parsed code.
 */
public interface DependencyGraph {

    /**
     * Every edge once: the first element depends on (calls, reads, overrides, ...) the second. All edges, also those
     * to and from elements that are not in the analysis order, and those that carry no reference. The call cycles, and
     * who is to be analyzed again after a change, are computed from them.
     * <p>
     * The order is free, but must be the same in every call and every run: the order in which the members of a call
     * cycle are analyzed follows from it, and their verdicts may depend on that.
     */
    void forEachEdge(BiConsumer<Info, Info> fromTo);

    /**
     * The waves of a parallel first iteration, as {@link ComputeAnalysisOrder#waves(G)} computes them: a list of
     * waves, dependencies first; the units of one wave run concurrently, the elements of one unit in order, on one
     * thread. Together the waves hold the elements of the analysis order. Only called when the analysis runs in
     * parallel.
     */
    List<List<List<Info>>> waves();

    /** The graph of ComputeCallGraph; null when {@code graph} is null, the analysis without a graph. */
    static DependencyGraph of(G<Info> graph) {
        if (graph == null) return null;
        return new DependencyGraph() {
            @Override
            public void forEachEdge(BiConsumer<Info, Info> fromTo) {
                graph.edgeStream().forEach(e -> fromTo.accept(e.from().t(), e.to().t()));
            }

            @Override
            public List<List<List<Info>>> waves() {
                return ComputeAnalysisOrder.waves(graph);
            }
        };
    }
}
