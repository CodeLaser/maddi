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
package io.codelaser.maddi.cst.print.rust;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;

/**
 * The program's methods grouped by overriding, through the program's own methods only (CodeLaser/maddi#202, pattern
 * 2): a source interface method with its implementations, a class method with its overrides. A call reaches whichever
 * override the object has, so a method takes {@code &mut self} when one of its {@link #overriders} modifies: a trait
 * method then, and a hierarchy's dispatcher (its family's top). Not the other way: a trait's {@code &mut} method
 * delegates to an impl's own {@code &self} one. Not through a library method: every {@code toString} of the program
 * would then be {@code &mut} as soon as one caches.
 */
final class RustOverrides {

    static final RustOverrides NONE = new RustOverrides(Map.of());
    private static final ThreadLocal<RustOverrides> CURRENT = ThreadLocal.withInitial(() -> NONE);

    private final Map<MethodInfo, List<MethodInfo>> groups;

    private RustOverrides(Map<MethodInfo, List<MethodInfo>> groups) {
        this.groups = groups;
    }

    static RustOverrides current() {
        return CURRENT.get();
    }

    static RustOverrides enter(RustOverrides value) {
        RustOverrides outer = CURRENT.get();
        CURRENT.set(value);
        return outer;
    }

    static void restore(RustOverrides outer) {
        CURRENT.set(outer);
    }

    static RustOverrides of(List<TypeInfo> types) {
        Set<TypeInfo> program = types.stream().flatMap(TypeInfo::recursiveSubTypeStreamIncludingLocal)
                .collect(Collectors.toSet());
        Map<MethodInfo, MethodInfo> parent = new HashMap<>();
        for (TypeInfo t : program) {
            for (MethodInfo m : t.methods()) {
                if (m.isStatic()) continue;
                parent.putIfAbsent(m, m);
                for (MethodInfo o : m.overrides()) {
                    if (o.isStatic() || !program.contains(o.typeInfo())) continue;
                    parent.putIfAbsent(o, o);
                    MethodInfo a = find(parent, m);
                    MethodInfo b = find(parent, o);
                    if (a != b) parent.put(a, b);
                }
            }
        }
        Map<MethodInfo, List<MethodInfo>> byRoot = parent.keySet().stream()
                .collect(Collectors.groupingBy(m -> find(parent, m)));
        Map<MethodInfo, List<MethodInfo>> groups = new HashMap<>();
        for (List<MethodInfo> group : byRoot.values()) {
            if (group.size() > 1) group.forEach(m -> groups.put(m, List.copyOf(group)));
        }
        return new RustOverrides(groups);
    }

    private static MethodInfo find(Map<MethodInfo, MethodInfo> parent, MethodInfo m) {
        MethodInfo p = parent.get(m);
        if (p == null || p == m) return m;
        MethodInfo r = find(parent, p);
        parent.put(m, r);
        return r;
    }

    /** The methods {@code m} overrides or is overridden by, through the program's methods; empty when none. */
    List<MethodInfo> group(MethodInfo m) {
        return groups.getOrDefault(m, List.of());
    }

    /** The program's methods that override {@code m}, directly or through others. */
    List<MethodInfo> overriders(MethodInfo m) {
        return group(m).stream().filter(x -> x != m && overrides(x, m, new java.util.HashSet<>())).toList();
    }

    private static boolean overrides(MethodInfo x, MethodInfo m, Set<MethodInfo> seen) {
        if (!seen.add(x)) return false;
        for (MethodInfo o : x.overrides()) {
            if (o == m || overrides(o, m, seen)) return true;
        }
        return false;
    }
}
