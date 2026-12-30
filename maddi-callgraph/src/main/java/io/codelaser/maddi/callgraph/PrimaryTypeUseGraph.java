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
import java.util.Set;
import java.util.stream.Collectors;

import io.codelaser.maddi.cst.api.element.ModuleInfo;
import io.codelaser.maddi.cst.api.info.Info;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.graph.G;
import io.codelaser.maddi.graph.ImmutableGraph;
import io.codelaser.maddi.graph.V;
import io.codelaser.maddi.graph.op.Common;

/**
 * The {@link ComputeCallGraph} projected down to primary types, and <em>transposed</em>: the answer to "who depends on
 * this type?".
 * <p>
 * Mind the direction. The call graph's own convention is <em>I need you to exist first</em>: an edge {@code from -> to}
 * means {@code from} needs {@code to}. Here that is flipped, so an edge {@code X -> Y} means <em>Y uses X</em>. An
 * ordinary forward walk from a set of changed types then yields everything that (transitively) uses them — which is
 * exactly the set that must be rewired when those types are re-parsed. ({@link G#reverse} would be the other way to
 * do this; transposing while projecting is cheaper, and is what the run modules already did.)
 * <p>
 * This is the reverse-reachability the reload flow runs on: changed types become {@code INVALID}, everything
 * {@link #dependentsOf} returns becomes {@code REWIRE}, the rest stays {@code UNCHANGED}. Note the closure property
 * that follows from the definition: an {@code UNCHANGED} type cannot reach an {@code INVALID} one, or it would have
 * been reachable here and hence {@code REWIRE}. See {@code docs/design/rewiring.md}.
 */
public class PrimaryTypeUseGraph {

    private final G<TypeInfo> graph;

    public PrimaryTypeUseGraph(G<Info> callGraph) {
        G.Builder<TypeInfo> builder = new ImmutableGraph.Builder<>(Long::sum);
        callGraph.edgeStream().forEach(e -> {
            Info from = e.from().t();
            Info to = e.to().t();
            // ModuleInfo.typeInfo() throws; module vertices carry no primary type to project onto. ComputeAnalysisOrder
            // filters them the same way. They only appear when the parse does not ignore modules.
            if (from instanceof ModuleInfo || to instanceof ModuleInfo) return;
            // ⭐ EVERY edge, the two SOFT lanes included (a javadoc link, a by-name string reference) -- deliberately,
            // and the opposite choice from ComputeAnalysisOrder's, which filters to >= REFERENCES. Analysis ORDER
            // asks "what must exist first", where a link is nothing. This graph asks "who holds a pointer into the
            // type I am about to re-parse", and a resolved javadoc tag holds an Info exactly as a call does. A
            // dependent missed here keeps a stale pointer -- the defect class rewiring exists to prevent -- so the
            // conservative direction is to keep them, and a new soft lane belongs here by default.
            TypeInfo ptFrom = from.typeInfo().primaryType();
            TypeInfo ptTo = to.typeInfo().primaryType();
            if (ptFrom != ptTo) builder.mergeEdge(ptTo, ptFrom, 1L);
        });
        this.graph = builder.build();
    }

    private PrimaryTypeUseGraph(CallGraphContributions contributions, Set<TypeInfo> primaryTypes) {
        G.Builder<TypeInfo> builder = new ImmutableGraph.Builder<>(Long::sum);
        for (TypeInfo user : primaryTypes) {
            for (TypeInfo used : contributions.targets(user)) builder.mergeEdge(used, user, 1L);
        }
        this.graph = builder.build();
    }

    /**
     * As the constructor, without a pass over every edge of the call graph where that is possible: when the
     * contributions are those of exactly these primary types, the same objects, they already hold per type which other
     * ones it uses. Every edge of the constructor's is there, with weight 1; one more can be, to a type that a walk met
     * without an edge to it (the owner of a constant that holds a class name), which makes that a dependent as well.
     *
     * @param contributions may be null
     */
    public static PrimaryTypeUseGraph of(CallGraphContributions contributions, Set<TypeInfo> primaryTypes,
                                         G<Info> callGraph) {
        boolean same = contributions != null && contributions.size() == primaryTypes.size()
                       && contributions.primaryTypes().containsAll(primaryTypes); // by identity
        return same ? new PrimaryTypeUseGraph(contributions, primaryTypes) : new PrimaryTypeUseGraph(callGraph);
    }

    /**
     * Edge {@code X -> Y}: Y uses X.
     */
    public G<TypeInfo> graph() {
        return graph;
    }

    /**
     * Every primary type that transitively uses one of {@code changed}, excluding {@code changed} itself. A type in
     * {@code changed} can be reached from another one (they may use each other), which is why the result is filtered
     * rather than merely started without its seeds: the two sets must be disjoint for the caller to map them onto
     * distinct states.
     */
    public Set<TypeInfo> dependentsOf(Set<TypeInfo> changed) {
        List<V<TypeInfo>> startingPoints = changed.stream().map(V::new).toList();
        return Common.follow(graph, startingPoints, false).stream()
                .map(V::t)
                .filter(t -> !changed.contains(t))
                .collect(Collectors.toUnmodifiableSet());
    }
}
