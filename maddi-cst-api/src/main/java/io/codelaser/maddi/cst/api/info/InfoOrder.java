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

package io.codelaser.maddi.cst.api.info;

import java.util.Comparator;

/**
 * The order of program elements by fully qualified name, and for methods of one name (two source sets, return types that
 * differ on the JVM, or a client's {@link MethodInfo#identity()}) by source set and by their place in the type. With the
 * name alone, such methods come in the order of the collection they were in, which may differ from run to run.
 */
public final class InfoOrder implements Comparator<Info> {
    public static final InfoOrder INSTANCE = new InfoOrder();

    private InfoOrder() {
    }

    @Override
    public int compare(Info a, Info b) {
        int c = a.fullyQualifiedName().compareTo(b.fullyQualifiedName());
        if (c != 0 || a == b) return c;
        MethodInfo ma = method(a);
        MethodInfo mb = method(b);
        if (ma == null || mb == null || ma == mb) return 0;
        int s = sourceSet(ma).compareTo(sourceSet(mb));
        return s != 0 ? s : Integer.compare(place(ma), place(mb));
    }

    private static MethodInfo method(Info info) {
        if (info instanceof ParameterInfo pi) return pi.methodInfo();
        return info instanceof MethodInfo mi ? mi : null;
    }

    private static String sourceSet(MethodInfo methodInfo) {
        var sourceSet = methodInfo.typeInfo().compilationUnit().sourceSet();
        return sourceSet == null ? "" : sourceSet.name(); // the primitive types have none
    }

    private static int place(MethodInfo methodInfo) {
        int i = 0;
        for (MethodInfo mi : methodInfo.typeInfo().constructorsAndMethods()) {
            if (mi == methodInfo) return i;
            i++;
        }
        return -1; // not among them: made by the analysis
    }
}
