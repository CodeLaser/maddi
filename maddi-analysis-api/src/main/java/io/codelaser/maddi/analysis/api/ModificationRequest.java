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

import java.util.Collection;
import java.util.List;
import java.util.Set;

import io.codelaser.maddi.callgraph.DependencyGraph;
import io.codelaser.maddi.cst.api.info.Info;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.graph.G;
import io.codelaser.maddi.inspection.api.integration.JavaInspector;

/**
 * @param callGraph    null: analyze the order without the graph (no worklist narrowing)
 * @param primaryTypes what the environment gates' incremental state is computed over; may be empty otherwise
 * @param valueFeed    null: none
 * <p>
 * {@code seed}: null for a cold analysis. Otherwise the elements of {@code order} to analyse again on a warm state,
 * the one an earlier analysis of the same objects left: a partial re-parse's re-parsed and rewired types. The worklist
 * pulls in whatever their changes reach, each element cleared before its first analysis
 * ({@code ClearDerived.element}); the verification pass and cycle breaking run over that scope, and the elements the
 * worklist never reaches keep their values. Needs a graph, either one. MODREACH and the eventual deferral do not run
 * on a seeded analysis yet (docs/design/incremental-and-overlay.md §3 item 3).
 * <p>
 * {@code carryFrom}: null, or the previous generation's primary types whose analyzer output carries onto the copies
 * {@code javaInspector}'s last re-parse made of them ({@code JavaInspector.lastRewireInfoMap()}): the {@code REWIRE}
 * cone, never the changed types. Carried before the analysis, at every level a seeded analysis clears
 * ({@code CarryDerived}), so that {@code seed} can be the changed types alone: the worklist wakes a carried element
 * only when an input it read changed.
 * <p>
 * {@code seedPrevious}: null, or the previous generation's objects of the types {@code seed} re-analyses (the changed
 * types, before the re-parse). Their output is the early cutoff: the seed is analysed to its own certified fixpoint
 * first; when what its dependents can see of it equals what they saw of these, the carried values stand and the run
 * ends; otherwise it falls back to the cold analysis of the whole order, every derived value cleared.
 * <p>
 * {@code dependencyGraph}: null, or the graph to use instead of {@code callGraph}, for a caller whose graph is not a
 * {@code G<Info>}: one computed or stored apart from the parse (CodeLaser/maddi-mod#344). When both are there, this one
 * is used; see {@link #graph()}.
 */
public record ModificationRequest(JavaInspector javaInspector,
                                  List<Info> order,
                                  G<Info> callGraph,
                                  Collection<TypeInfo> primaryTypes,
                                  ModificationOptions options,
                                  AnalysisValueFeed valueFeed,
                                  Set<Info> seed,
                                  Set<TypeInfo> carryFrom,
                                  Set<TypeInfo> seedPrevious,
                                  DependencyGraph dependencyGraph) {

    /** The graph of the analysis: {@code dependencyGraph}, or else {@code callGraph}; null without either. */
    public DependencyGraph graph() {
        return dependencyGraph != null ? dependencyGraph : DependencyGraph.of(callGraph);
    }

    /** This request, on {@code dependencyGraph}. */
    public ModificationRequest withDependencyGraph(DependencyGraph dependencyGraph) {
        return new ModificationRequest(javaInspector, order, callGraph, primaryTypes, options, valueFeed, seed, carryFrom,
                seedPrevious, dependencyGraph);
    }

    /** As the canonical constructor, on {@code callGraph}. */
    public ModificationRequest(JavaInspector javaInspector, List<Info> order, G<Info> callGraph,
                               Collection<TypeInfo> primaryTypes, ModificationOptions options,
                               AnalysisValueFeed valueFeed, Set<Info> seed, Set<TypeInfo> carryFrom,
                               Set<TypeInfo> seedPrevious) {
        this(javaInspector, order, callGraph, primaryTypes, options, valueFeed, seed, carryFrom, seedPrevious, null);
    }

    /** As the canonical constructor, without a carry. */
    public ModificationRequest(JavaInspector javaInspector, List<Info> order, G<Info> callGraph,
                               Collection<TypeInfo> primaryTypes, ModificationOptions options,
                               AnalysisValueFeed valueFeed, Set<Info> seed) {
        this(javaInspector, order, callGraph, primaryTypes, options, valueFeed, seed, null, null, null);
    }


    /**
     * A cold analysis of {@code order}: {@code seed} is null.
     */
    public ModificationRequest(JavaInspector javaInspector, List<Info> order, G<Info> callGraph,
                               Collection<TypeInfo> primaryTypes, ModificationOptions options,
                               AnalysisValueFeed valueFeed) {
        this(javaInspector, order, callGraph, primaryTypes, options, valueFeed, null, null, null, null);
    }
}
