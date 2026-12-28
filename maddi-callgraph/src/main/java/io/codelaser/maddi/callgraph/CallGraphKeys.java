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

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import io.codelaser.maddi.cst.api.info.Info;
import io.codelaser.maddi.cst.api.info.MethodInfo;

/**
 * Between the {@link VertexKey}s of a run's rows and the objects of the parse that run was on, both ways: see
 * {@link ComputeCallGraph#keys()}. It knows what the rows name, and nothing else: their vertices, and the targets of
 * their edges, accepted external types included.
 * <p>
 * Rows that {@link CallGraphContributions} reused are no exception. A contribution is only reused when its objects are
 * those of the current parse, so their keys lead to the current parse too.
 * <p>
 * It holds the objects of the parse; the rows do not.
 */
public final class CallGraphKeys {
    private final Map<Info, VertexKey> keys = new IdentityHashMap<>();
    // the vertices before the other targets: when two objects stand for one element, the vertex is the one to give
    private final Map<VertexKey, Info> infos = new HashMap<>();

    /* 'vertices' are those of all rows; an edge's target may be another object, or no vertex at all */
    CallGraphKeys(VertexKeys vertexKeys, List<? extends Iterable<Info>> vertices, List<TypedEdges> typedEdges) {
        vertices.forEach(infosOfOwner -> infosOfOwner.forEach(info -> add(vertexKeys, info)));
        typedEdges.forEach(edges -> edges.forEachFrom((from, tos) -> {
            add(vertexKeys, from);
            tos.forEach((to, _) -> add(vertexKeys, to));
        }));
    }

    private void add(VertexKeys vertexKeys, Info info) {
        if (keys.containsKey(info)) return;
        VertexKey key = vertexKeys.key(info);
        keys.put(info, key);
        // C[]::new refers to a constructor that C does not have, made for that one reference
        if (info instanceof MethodInfo mi && mi.isSyntheticArrayConstructor()) return;
        infos.putIfAbsent(key, info);
    }

    /**
     * The key that the rows use for this element.
     *
     * @return null when the rows do not name it: a parameter without annotations, an element of an earlier parse
     */
    public VertexKey keyOf(Info info) {
        return keys.get(info);
    }

    /**
     * The element of this run's parse that the rows name with this key.
     *
     * @return null when there is none: the key of a type that is gone, or of {@code C[]#<init>(int)}, which no source
     * declares
     */
    public Info infoOf(VertexKey key) {
        return infos.get(key);
    }
}
