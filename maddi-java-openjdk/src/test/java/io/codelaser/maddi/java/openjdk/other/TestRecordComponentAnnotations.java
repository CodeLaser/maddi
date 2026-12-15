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

package io.codelaser.maddi.java.openjdk.other;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.expression.AnnotationExpression;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.java.openjdk.CommonTest;

/**
 * Annotations on a record component, and the members javac derives from the component.
 * <p>
 * JLS §8.10.3 and §8.10.4: an annotation on a record component is copied to the implicitly declared private field,
 * to the implicitly declared accessor method, and to the formal parameter of the implicitly declared canonical
 * constructor (also when that constructor is a compact one, §8.10.4.2, whose parameters are implicit) -- each time
 * only if the annotation interface is applicable in that declaration context (§9.6.4.1). An annotation interface
 * without {@code @Target} is applicable in all declaration contexts. An explicitly declared accessor, and the
 * parameters of an explicitly declared normal canonical constructor, get only the annotations written on them.
 * <p>
 * Every expectation below is what javac writes into the class file for the same source (checked with reflection).
 */
public class TestRecordComponentAnnotations extends CommonTest {

    private static String annotation(String name, String target) {
        return """
                package com.acme;
                import java.lang.annotation.*;
                @Retention(RetentionPolicy.RUNTIME)
                %s
                public @interface %s {}
                """.formatted(target == null ? "" : "@Target(ElementType." + target + ")", name);
    }

    private TypeInfo parse(String fqn, String source) {
        return scan(false, Map.of(
                "com.acme.Id", annotation("Id", null),
                "com.acme.F", annotation("F", "FIELD"),
                "com.acme.M", annotation("M", "METHOD"),
                "com.acme.P", annotation("P", "PARAMETER"),
                "com.acme.R", annotation("R", "RECORD_COMPONENT"),
                fqn, source))
                .primaryTypes().stream()
                .filter(t -> fqn.equals(t.fullyQualifiedName())).findFirst().orElseThrow();
    }

    private static List<String> names(List<AnnotationExpression> annotations) {
        return annotations.stream().map(a -> a.typeInfo().simpleName()).sorted().toList();
    }

    private static List<String> field(TypeInfo record, String name) {
        FieldInfo fieldInfo = record.getFieldByName(name, true);
        return names(fieldInfo.annotations());
    }

    private static MethodInfo accessorMethod(TypeInfo record, String name) {
        return record.methodStream().filter(m -> name.equals(m.simpleName()) && m.parameters().isEmpty())
                .findFirst().orElseThrow();
    }

    private static List<String> accessor(TypeInfo record, String name) {
        return names(accessorMethod(record, name).annotations());
    }

    private static MethodInfo canonicalConstructor(TypeInfo record, int numberOfComponents) {
        return record.constructors().stream().filter(c -> c.parameters().size() == numberOfComponents)
                .findFirst().orElseThrow();
    }

    private static List<String> parameter(TypeInfo record, int numberOfComponents, int index) {
        return names(canonicalConstructor(record, numberOfComponents).parameters().get(index).annotations());
    }

    private static final String POINT = """
            package com.acme;
            public record Point(@Id int x, @F int y, @M int z, @P int w, @R int v) { }
            """;

    @DisplayName("no @Target: on the field, the implicit accessor and the implicit constructor's parameter")
    @Test
    public void noTarget() {
        TypeInfo point = parse("com.acme.Point", POINT);
        assertEquals(List.of("Id"), field(point, "x"), "field x of 'record Point(@Id int x, ..)'");
        assertTrue(accessorMethod(point, "x").isSynthetic(), "accessor x() is implicitly declared");
        assertEquals(List.of("Id"), accessor(point, "x"), "implicit accessor x() of 'record Point(@Id int x, ..)'");
        assertTrue(canonicalConstructor(point, 5).isSynthetic(), "canonical constructor is implicitly declared");
        assertEquals(List.of("Id"), parameter(point, 5, 0),
                "parameter x of the implicit canonical constructor of 'record Point(@Id int x, ..)'");
    }

    @DisplayName("@Target(FIELD): on the field only")
    @Test
    public void targetField() {
        TypeInfo point = parse("com.acme.Point", POINT);
        assertEquals(List.of("F"), field(point, "y"), "field y of 'record Point(.., @F int y, ..)'");
        assertEquals(List.of(), accessor(point, "y"), "implicit accessor y() of 'record Point(.., @F int y, ..)'");
        assertEquals(List.of(), parameter(point, 5, 1),
                "parameter y of the implicit canonical constructor of 'record Point(.., @F int y, ..)'");
    }

    @DisplayName("@Target(METHOD): on the implicit accessor only")
    @Test
    public void targetMethod() {
        TypeInfo point = parse("com.acme.Point", POINT);
        assertEquals(List.of(), field(point, "z"), "field z of 'record Point(.., @M int z, ..)'");
        assertEquals(List.of("M"), accessor(point, "z"), "implicit accessor z() of 'record Point(.., @M int z, ..)'");
        assertEquals(List.of(), parameter(point, 5, 2),
                "parameter z of the implicit canonical constructor of 'record Point(.., @M int z, ..)'");
    }

    @DisplayName("@Target(PARAMETER): on the implicit constructor's parameter only")
    @Test
    public void targetParameter() {
        TypeInfo point = parse("com.acme.Point", POINT);
        assertEquals(List.of(), field(point, "w"), "field w of 'record Point(.., @P int w, ..)'");
        assertEquals(List.of(), accessor(point, "w"), "implicit accessor w() of 'record Point(.., @P int w, ..)'");
        assertEquals(List.of("P"), parameter(point, 5, 3),
                "parameter w of the implicit canonical constructor of 'record Point(.., @P int w, ..)'");
    }

    @DisplayName("@Target(RECORD_COMPONENT): on none of the three")
    @Test
    public void targetRecordComponent() {
        TypeInfo point = parse("com.acme.Point", POINT);
        assertEquals(List.of(), field(point, "v"), "field v of 'record Point(.., @R int v)'");
        assertEquals(List.of(), accessor(point, "v"), "implicit accessor v() of 'record Point(.., @R int v)'");
        assertEquals(List.of(), parameter(point, 5, 4),
                "parameter v of the implicit canonical constructor of 'record Point(.., @R int v)'");
    }

    private static final String EXPLICIT = """
            package com.acme;
            public record Explicit(@Id int x, @Id int y) {
                public int x() { return x; }
                public Explicit(int x, int y) { this.x = x; this.y = y; }
            }
            """;

    @DisplayName("explicit accessor and explicit normal canonical constructor: not propagated; the field still is")
    @Test
    public void explicitMembers() {
        TypeInfo explicit = parse("com.acme.Explicit", EXPLICIT);
        assertEquals(List.of("Id"), field(explicit, "x"), "field x of 'record Explicit(@Id int x, ..)'");
        assertFalse(accessorMethod(explicit, "x").isSynthetic(), "accessor x() is explicitly declared");
        assertEquals(List.of(), accessor(explicit, "x"),
                "explicit accessor 'public int x()' of 'record Explicit(@Id int x, ..)'");
        assertEquals(List.of("Id"), accessor(explicit, "y"),
                "implicit accessor y() of 'record Explicit(.., @Id int y)'");
        assertEquals(List.of(), parameter(explicit, 2, 0),
                "parameter x of the explicit constructor 'public Explicit(int x, int y)'");
    }

    private static final String COMPACT = """
            package com.acme;
            public record Compact(@Id int x, @F int y, @P int z) {
                public Compact { }
            }
            """;

    @DisplayName("compact canonical constructor: its implicit parameters carry the applicable annotations")
    @Test
    public void compactConstructor() {
        TypeInfo compact = parse("com.acme.Compact", COMPACT);
        assertTrue(canonicalConstructor(compact, 3).isCompactConstructor(), "'public Compact { }' is compact");
        assertEquals(List.of("Id"), parameter(compact, 3, 0),
                "parameter x of the compact constructor of 'record Compact(@Id int x, ..)'");
        assertEquals(List.of(), parameter(compact, 3, 1),
                "parameter y of the compact constructor of 'record Compact(.., @F int y, ..)'");
        assertEquals(List.of("P"), parameter(compact, 3, 2),
                "parameter z of the compact constructor of 'record Compact(.., @P int z)'");
        assertEquals(List.of("Id"), field(compact, "x"), "field x of 'record Compact(@Id int x, ..)'");
        assertEquals(List.of("Id"), accessor(compact, "x"), "implicit accessor x() of 'record Compact(@Id int x, ..)'");
    }

    private static final String CALLED = """
            package com.acme;
            public class Client {
                public int use() {
                    Request body = new Request(1, 2);
                    return body.x() + body.y();
                }
                public record Request(@Id int x, @M int y) {
                }
            }
            """;

    @DisplayName("an implicit accessor that is called before the record is scanned still carries the annotation")
    @Test
    public void calledAccessor() {
        TypeInfo request = parse("com.acme.Client", CALLED).findSubType("Request");
        assertEquals(List.of("Id"), accessor(request, "x"),
                "implicit accessor x() of 'record Request(@Id int x, ..)', called as body.x() in Client.use()");
        assertEquals(List.of("M"), accessor(request, "y"),
                "implicit accessor y() of 'record Request(.., @M int y)', called as body.y() in Client.use()");
        assertEquals(List.of("Id"), field(request, "x"), "field x of 'record Request(@Id int x, ..)'");
        assertEquals(List.of(), field(request, "y"), "field y of 'record Request(.., @M int y)'");
    }
}
