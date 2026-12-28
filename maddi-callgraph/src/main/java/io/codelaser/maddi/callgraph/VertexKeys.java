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
import java.util.stream.Collectors;

import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.element.ModuleInfo;
import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.Info;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.info.TypeParameter;
import io.codelaser.maddi.cst.api.type.ParameterizedType;

/** Computes the {@link VertexKey}s of one run. Not thread-safe. */
class VertexKeys {

    /** A type declared in a body: the member it is in, and its name there, {@code lambda0}. */
    record InBody(Info member, String label) {
    }

    /** The types declared in the bodies of one primary type, in the order of the walk. */
    static class InBodyTypes {
        private final Map<TypeInfo, InBody> map = new IdentityHashMap<>();
        private final Map<Info, Map<String, Integer>> next = new IdentityHashMap<>();

        /* a front end's lowering may copy a lambda, and the walk then sees the type twice: the first one counts */
        void add(Info member, TypeInfo type, String base, boolean numbered) {
            if (map.containsKey(type)) return;
            int n = next.computeIfAbsent(member, _ -> new HashMap<>()).merge(base, 1, Integer::sum) - 1;
            map.put(type, new InBody(member, numbered ? base + n : n == 0 ? base : base + "~" + n));
        }
    }

    private final Map<TypeInfo, InBody> inBody = new IdentityHashMap<>();
    private final Map<Info, String> names = new IdentityHashMap<>();

    void add(InBodyTypes types) {
        inBody.putAll(types.map);
    }

    VertexKey key(Info info) {
        CompilationUnit cu = info.compilationUnit();
        SourceSet sourceSet = cu == null ? null : cu.sourceSet();
        return new VertexKey(sourceSet == null ? "" : sourceSet.name(), name(info));
    }

    private String name(Info info) {
        String known = names.get(info);
        if (known != null) return known;
        String name = switch (info) {
            case TypeInfo ti -> typeName(ti);
            case MethodInfo mi -> {
                // all of them, for the ones of the same name; not there: a synthetic one that the type does not list
                nameMethods(mi.typeInfo());
                String listed = names.get(mi);
                yield listed != null ? listed : methodName(mi);
            }
            case FieldInfo fi -> name(fi.owner()) + "#" + fi.name();
            case ParameterInfo pi -> name(pi.methodInfo()) + "@" + pi.index();
            case TypeParameter tp -> name(tp.getOwner().isLeft() ? tp.getOwner().getLeft() : tp.getOwner().getRight())
                                     + "@T" + tp.getIndex();
            case ModuleInfo module -> module.name();
            default -> info.fullyQualifiedName();
        };
        names.put(info, name);
        return name;
    }

    private String typeName(TypeInfo type) {
        InBody in = inBody.get(type);
        if (in != null) return name(in.member()) + "$" + in.label();
        TypeInfo enclosing = type.enclosingType();
        return enclosing == null ? type.binaryName() : name(enclosing) + "$" + type.simpleName();
    }

    private void nameMethods(TypeInfo type) {
        Map<String, Integer> seen = new HashMap<>();
        List<MethodInfo> methods = type.constructorAndMethodStream().toList();
        for (MethodInfo mi : methods) {
            String name = methodName(mi);
            int n = seen.merge(name, 1, Integer::sum) - 1;
            names.put(mi, n == 0 ? name : name + "~" + n);
        }
    }

    private String methodName(MethodInfo mi) {
        String parameters = mi.parameters().stream().map(p -> erased(p.parameterizedType()))
                .collect(Collectors.joining(","));
        // X[]::new is no reference to the constructor X(int)
        String array = mi.isSyntheticArrayConstructor() ? "[]" : "";
        return name(mi.typeInfo()) + array + "#" + mi.name() + "(" + parameters + ")"
               + (mi.isConstructor() ? "" : ":" + erased(mi.returnType()));
    }

    private String erased(ParameterizedType type) {
        ParameterizedType erased = type.erasedForFQN();
        String base = erased.typeInfo() == null ? "java.lang.Object" : name(erased.typeInfo());
        return base + "*".repeat(erased.pointers()) + "[]".repeat(erased.arrays());
    }
}
