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

package io.codelaser.maddi.java.openjdk;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.element.Source;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;

/**
 * The position of a type with a TYPE_USE annotation is recorded, whether or not something called the method before its
 * declaration was scanned. It was recorded for a called method only, so it depended on the order of the files, and a
 * re-parse of one file differed from a parse of all of them.
 */
public class TestAnnotatedTypeSource extends CommonTest {
    private static final String TYPE_ONLY = """
            package ann;
            import java.lang.annotation.ElementType;
            import java.lang.annotation.Target;

            @Target(ElementType.TYPE_USE)
            public @interface TypeOnly {}
            """;

    private static final String SUBJECT = """
            package a.b;
            import ann.TypeOnly;

            public class X {
                public String caller() { return called("x", null) + calledArray(null); }

                @TypeOnly
                public static String called(@TypeOnly String s, Object @TypeOnly [] o) { return s; }
                public static @TypeOnly String[] calledArray(java.lang.@TypeOnly String s) { return null; }

                @TypeOnly
                public static String uncalled(@TypeOnly String s, Object @TypeOnly [] o) { return s; }
                public static @TypeOnly String[] uncalledArray(java.lang.@TypeOnly String s) { return null; }
            }
            """;

    /** The columns of the return type and of the parameters' types, relative to the method's name. */
    private static String columns(TypeInfo x, String name) {
        MethodInfo m = x.methodStream().filter(mi -> name.equals(mi.simpleName())).findFirst().orElseThrow();
        Source nameSource = m.source().detailedSources().detail(m.name());
        StringBuilder sb = new StringBuilder(column(m.source().detailedSources().detail(m.returnType()),
                nameSource.beginPos()));
        for (ParameterInfo pi : m.parameters()) {
            sb.append(" ").append(column(pi.source().detailedSources().detail(pi.parameterizedType()),
                    nameSource.endPos()));
        }
        return sb.toString();
    }

    private static String column(Source source, int from) {
        return source == null ? "none" : (source.beginPos() - from) + ".." + (source.endPos() - from);
    }

    @DisplayName("an annotated type has a position, also when nothing called its method before")
    @Test
    public void test() {
        TypeInfo x = scan(false, Map.of("ann.TypeOnly", TYPE_ONLY, "a.b.X", SUBJECT)).primaryTypes().stream()
                .filter(t -> "a.b.X".equals(t.fullyQualifiedName())).findFirst().orElseThrow();
        assertEquals(columns(x, "called"), columns(x, "uncalled"), "called() against uncalled()");
        assertEquals(columns(x, "calledArray"), columns(x, "uncalledArray"), "calledArray() against uncalledArray()");
        assertEquals("-7..-2", columns(x, "uncalled").split(" ")[0], "'String', before the name of uncalled()");
    }
}
