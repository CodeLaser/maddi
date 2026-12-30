package io.codelaser.maddi.inspection.openjdk;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.inspection.api.integration.JavaInspector;
import io.codelaser.maddi.inspection.api.parser.Summary;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;

/**
 * maddi#320: a class that uses a type whose import does not resolve is kept, with a stub for that type, whatever the
 * version of Java. Up to 26, javac's symbol for such a use has no more than the simple name, and the class was dropped.
 */
public class TestUnresolvedImport {

    private static Summary parse(Map<String, String> sources) throws IOException {
        JavaInspector inspector = new JavaInspectorImpl(true, false);
        inspector.initialize(new InputConfigurationImpl.Builder().addSources(InputConfigurationImpl.MAVEN_MAIN)
                .addClassPath(InputConfigurationImpl.DEFAULT_MODULES).build());
        return inspector.parse(sources, new JavaInspector.ParseOptions.Builder().setFailFast(false).build());
    }

    private static TypeInfo parse(String declaration) throws IOException {
        Summary summary = parse(Map.of("a.X", "package a;\nimport not.there.N;\npublic " + declaration + "\n"));
        assertEquals(List.of(), summary.parseExceptions());
        assertFalse(summary.parseWarnings().isEmpty(), "the import is reported");
        return summary.parseResult().findType("a.X");
    }

    @DisplayName("the class is kept")
    @TestFactory
    public Stream<DynamicTest> kept() {
        return Stream.of("@N class X { }",
                "class X implements N { }",
                "class X extends java.util.ArrayList<N> { }",
                "class X { @N(v = 3) void m(@N String s) throws N { @N int i = 0; } }",
                "class X { N[] m(java.util.Map<N, ? extends N.M> n) { return null; } }",
                "class X { <T extends N> int m(T t, N n) { return n.f; } }",
                "class X { boolean m(Object o) { return o instanceof N && (N) o != null; } }",
                "class X { void m() { try { m(); } catch (N n) { } } }",
                "class X { void m(Object o) { var v = (N) o; var w = v; } }",
                "class X { void m(java.util.List<N> l) { for (var n : l) { } } }",
                "class X { Runnable m() { return () -> { @N String s = null; N n = null; }; } }",
                "record X(@N String s, N n, N.M m) { }"
        ).map(d -> DynamicTest.dynamicTest(d, () -> assertNotNull(parse(d))));
    }

    @DisplayName("a member that is not there: the class is dropped, as an unresolved symbol, not as a parse error")
    @TestFactory
    public Stream<DynamicTest> dropped() {
        return Stream.of("class X { int m(N n) { return n.size(); } }",
                "class X { Runnable m() { return N::run; } }",
                "class X { Runnable m(N n) { return n::run; } }",
                "class X { java.util.function.Supplier<Object> m() { return N::new; } }"
        ).map(d -> DynamicTest.dynamicTest(d, () -> assertNull(parse(d))));
    }

    @DisplayName("the stub has the full name, also that of a member type")
    @Test
    public void names() throws IOException {
        TypeInfo x = parse("class X { N n; N.M m; N.M.K k; @N int i; }");
        assertEquals("not.there.N", typeOf(x, "n").fullyQualifiedName());
        assertEquals("not.there.N.M", typeOf(x, "m").fullyQualifiedName());
        assertSame(typeOf(x, "n"), typeOf(x, "m").compilationUnitOrEnclosingType().getRight());
        assertEquals("not.there.N.M.K", typeOf(x, "k").fullyQualifiedName());
        FieldInfo i = x.getFieldByName("i", true);
        assertSame(typeOf(x, "n"), i.annotations().getFirst().typeInfo());
    }

    @DisplayName("each file has its own imports: one simple name, two types")
    @Test
    public void perFile() throws IOException {
        Summary summary = parse(Map.of(
                "a.X", "package a;\nimport not.there.N;\npublic class X { N n; Y y; }\n",
                "a.Y", "package a;\nimport else_where.N;\npublic class Y { N n; X x; }\n",
                "a.Z", "package a;\npublic class Z { N n; }\n"));
        assertEquals(List.of(), summary.parseExceptions());
        assertEquals("not.there.N", typeOf(summary.parseResult().findType("a.X"), "n").fullyQualifiedName());
        assertEquals("else_where.N", typeOf(summary.parseResult().findType("a.Y"), "n").fullyQualifiedName());
        assertNull(summary.parseResult().findType("a.Z"), "no import says what N is");
    }

    private static TypeInfo typeOf(TypeInfo typeInfo, String field) {
        return typeInfo.getFieldByName(field, true).type().typeInfo();
    }
}
