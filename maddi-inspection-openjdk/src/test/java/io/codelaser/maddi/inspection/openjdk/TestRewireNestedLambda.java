package io.codelaser.maddi.inspection.openjdk;

import static io.codelaser.maddi.inspection.api.integration.JavaInspector.InvalidationState.*;
import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.io.TempDir;

import io.codelaser.maddi.cst.api.analysis.Codec;
import io.codelaser.maddi.cst.api.analysis.Property;
import io.codelaser.maddi.cst.api.analysis.Value;
import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.expression.ConstructorCall;
import io.codelaser.maddi.cst.api.expression.Lambda;
import io.codelaser.maddi.cst.api.info.InfoMapView;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.impl.analysis.PropertyImpl;
import io.codelaser.maddi.inspection.api.integration.JavaInspector;
import io.codelaser.maddi.inspection.api.resource.InputConfiguration;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * A lambda's type is nested in the class around it, not in the lambda around it; only its enclosing method names the
 * latter. The analysis data of a member can name the inner lambda before the outer one is copied. The inner copy was then
 * begun first, it asked for the outer one, and the outer body met the inner copy half made: "No single abstract method on
 * the rewired type of the lambda".
 */
public class TestRewireNestedLambda {
    @TempDir
    Path temp;

    private Path root;

    /* analysis data that names a method, as prep's variable data does */
    private record Names(MethodInfo methodInfo) implements Value {
        @Override
        public Codec.EncodedValue encode(Codec codec, Codec.Context context) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean isDefault() {
            return false;
        }

        @Override
        public Value rewire(InfoMapView infoMap) {
            return new Names(infoMap.methodInfo(methodInfo));
        }
    }

    private static final Property NAMES = new PropertyImpl("testNames", new Names(null), true);

    private void write(String name, String content) throws IOException {
        Path path = root.resolve("a").resolve(name + ".java");
        Files.createDirectories(path.getParent());
        Files.writeString(path, content);
    }

    /* the methods of the lambdas and anonymous classes in a method's body, the outer ones first */
    private static List<MethodInfo> nested(MethodInfo methodInfo) {
        List<MethodInfo> list = new ArrayList<>();
        methodInfo.methodBody().visit(e -> {
            MethodInfo inner = e instanceof Lambda lambda ? lambda.methodInfo()
                    : e instanceof ConstructorCall cc && cc.anonymousClass() != null
                    ? cc.anonymousClass().methods().getFirst() : null;
            if (inner == null) return true;
            list.add(inner);
            list.addAll(nested(inner));
            return false;
        });
        return list;
    }

    @DisplayName("analysis data names the innermost lambda or anonymous class before the outer ones are copied")
    @TestFactory
    public Stream<DynamicTest> innermostFirst() {
        return Stream.of(
                        "s -> l.stream().anyMatch(e -> e.equals(s))",
                        "s -> l.stream().anyMatch(e -> l.stream().anyMatch(f -> f.equals(e + s)))",
                        "s -> l.stream().anyMatch(new Predicate<String>() { public boolean test(String e) { return e.equals(s); } })",
                        "new Predicate<String>() { public boolean test(String s) { return l.stream().anyMatch(e -> e.equals(s)); } }")
                .map(expression -> DynamicTest.dynamicTest(expression, () -> innermostFirst(expression)));
    }

    private void innermostFirst(String expression) throws IOException {
        root = Files.createTempDirectory(temp, "src");
        write("Size", "package a;\npublic class Size {\n    public int one() { return 1; }\n}\n");
        write("X", "package a;\nimport java.util.List;\nimport java.util.function.Predicate;\npublic class X {\n"
                   + "    int first(Size size) { return size.one(); }\n"
                   + "    Predicate<String> outer(List<String> l) {\n        return " + expression + ";\n    }\n}\n");
        SourceSet main = new SourceSetImpl.Builder().setName("main").setSourceDirectories(List.of(root))
                .setUri(root.toUri()).build();
        InputConfiguration configuration = new InputConfigurationImpl.Builder().addSourceSets(main)
                .addClassPath(InputConfigurationImpl.DEFAULT_MODULES).build();
        JavaInspector inspector = new JavaInspectorImpl(true, false);
        inspector.initialize(configuration);
        JavaInspector.ParseOptions.Builder options = new JavaInspector.ParseOptions.Builder().setFailFast(true)
                .setDetailedSources(true);
        TypeInfo x = inspector.parse(Map.of(), options.build()).parseResult().findType("a.X");
        List<MethodInfo> nested = nested(x.findUniqueMethod("outer", 1));
        assertTrue(nested.size() > 1);
        x.findUniqueMethod("first", 1).analysis().set(NAMES, new Names(nested.getLast()));

        write("Size", "package a;\npublic class Size {\n    public int one() { return 2; }\n}\n");
        Set<TypeInfo> changed = inspector.reloadSources(configuration, Map.of()).sourceHasChanged();
        TypeInfo now = inspector.parse(Map.of(), options.setInvalidated(t -> changed.contains(t) ? INVALID : REWIRE)
                .build()).parseResult().findType("a.X");

        assertNotSame(x, now);
        List<MethodInfo> nestedNow = nested(now.findUniqueMethod("outer", 1));
        assertEquals(nested, nestedNow);
        for (int i = 0; i < nested.size(); ++i) assertNotSame(nested.get(i), nestedNow.get(i));
        Names names = now.findUniqueMethod("first", 1).analysis().getOrNull(NAMES, Names.class);
        assertSame(nestedNow.getLast(), names.methodInfo(), "the analysis data and the body name the same copy");
        for (MethodInfo m : nestedNow) {
            assertSame(now, m.typeInfo().primaryType());
            MethodInfo enclosing = m.typeInfo().enclosingMethod();
            assertTrue(nestedNow.stream().anyMatch(e -> e == enclosing) || enclosing.typeInfo() == now,
                    () -> m + " names an outdated enclosing method");
        }
    }
}
