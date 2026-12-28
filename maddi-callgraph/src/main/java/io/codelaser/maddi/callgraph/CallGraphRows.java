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

/**
 * The part of the call graph that one primary type or module contributes, without any object of the parse: what
 * {@link CallGraphSink} receives. The vertices are in the order of their names, the edges in that of the names of their
 * ends, so that two parses of the same source give equal rows.
 *
 * @param owner    the primary type or module
 * @param reused   the rows are those of the previous run, see {@link CallGraphContributions}
 * @param vertices the owner, and everything declared in it; a parameter only when it is annotated. The target of an edge may be a vertex of another owner's
 *                 rows, or of none: an accepted external type
 * @param edges    all edges that start at one of the vertices
 */
public record CallGraphRows(VertexKey owner, boolean reused, List<Vertex> vertices, List<Edge> edges) {

    public enum VertexKind {
        TYPE, CONSTRUCTOR, METHOD, FIELD, PARAMETER, MODULE
    }

    /**
     * @param synthetic not written in the source
     * @param recursive the method calls itself, directly or from a type in its body; such a call has no edge
     */
    public record Vertex(VertexKey key, VertexKind kind, boolean synthetic, boolean recursive) {
    }

    /** From what depends to what it depends on, a member's own fields included: see {@link EdgeKind}. */
    public record Edge(VertexKey from, VertexKey to, EdgeKinds kinds) {
    }
}
