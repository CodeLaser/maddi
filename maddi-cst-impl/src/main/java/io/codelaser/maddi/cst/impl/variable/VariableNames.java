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

package io.codelaser.maddi.cst.impl.variable;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;

/*
The names of field, array-element and this references are shared: equal-but-distinct references are rebuilt by
every translation and expansion, and their names (a full method signature for a deep face) were the largest share
of a corpus's live heap (CodeLaser/maddi-mod#16). String.intern() did the sharing, at a cost: a call into the JVM
and its global StringTable for every construction, ~17% of Guava's analysis CPU (CodeLaser/maddi-mod#172).

This interner is weak, as the StringTable is: a name nothing references any more is dropped by the GC, so a long-
running process (the IDE daemon) does not accumulate the names of past runs. It is striped by hash so that the
analysis threads rarely share a lock. Equality of variables compares names with equals(), never ==, so sharing is an
optimisation only. Env JVMINTERN: back to String.intern(), for A/Bs.
 */
final class VariableNames {
    private static final boolean JVM_INTERN = System.getenv("JVMINTERN") != null;
    private static final int STRIPES = 64; // a power of two
    @SuppressWarnings("unchecked")
    private static final WeakHashMap<String, WeakReference<String>>[] MAPS = new WeakHashMap[STRIPES];

    static {
        for (int i = 0; i < STRIPES; i++) MAPS[i] = new WeakHashMap<>();
    }

    private VariableNames() {
    }

    static String intern(String s) {
        if (JVM_INTERN) return s.intern();
        int h = s.hashCode();
        WeakHashMap<String, WeakReference<String>> map = MAPS[(h ^ (h >>> 16)) & (STRIPES - 1)];
        synchronized (map) {
            WeakReference<String> ref = map.get(s);
            String canonical = ref == null ? null : ref.get();
            if (canonical != null) return canonical;
            map.put(s, new WeakReference<>(s));
            return s;
        }
    }
}
