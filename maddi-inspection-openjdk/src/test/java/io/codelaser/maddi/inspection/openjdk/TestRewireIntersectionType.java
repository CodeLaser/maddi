package io.codelaser.maddi.inspection.openjdk;

import static io.codelaser.maddi.inspection.api.integration.JavaInspector.InvalidationState.*;
import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.statement.LocalVariableCreation;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.inspection.api.integration.JavaInspector;
import io.codelaser.maddi.inspection.api.parser.ParseResult;
import io.codelaser.maddi.inspection.api.resource.InputConfiguration;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * 'var v = b ? new Left() : new Right()' has an intersection type, here Base & Named. The copy a rewire makes of it named
 * the types of the generation before.
 */
public class TestRewireIntersectionType {
    @TempDir
    Path root;

    private void write(String name, String content) throws IOException {
        Path path = root.resolve("a").resolve(name + ".java");
        Files.createDirectories(path.getParent());
        Files.writeString(path, "package a;\n" + content);
    }

    private static ParameterizedType typeOfV(ParseResult parseResult) {
        return ((LocalVariableCreation) parseResult.findType("a.X").findUniqueMethod("m", 1).methodBody()
                .statements().getFirst()).localVariable().parameterizedType();
    }

    private static Stream<TypeInfo> types(ParameterizedType type) {
        return Stream.concat(Stream.ofNullable(type.typeInfo()), type.parameters().stream().flatMap(p -> types(p)));
    }

    @DisplayName("the copy of an intersection type names the new types, in its parts and their type arguments")
    @Test
    public void inferredForVar() throws IOException {
        write("Base", "public class Base {\n    int one() { return 1; }\n}\n");
        write("Named", "public interface Named<T> {\n}\n");
        write("Left", "public class Left extends Base implements Named<Base> {\n}\n");
        write("Right", "public class Right extends Base implements Named<Base> {\n}\n");
        write("X", "public class X {\n    int m(boolean b) {\n        var v = b ? new Left() : new Right();\n"
                   + "        return v.one();\n    }\n}\n");
        SourceSet main = new SourceSetImpl.Builder().setName("main").setSourceDirectories(List.of(root))
                .setUri(root.toUri()).build();
        InputConfiguration configuration = new InputConfigurationImpl.Builder().addSourceSets(main)
                .addClassPath(InputConfigurationImpl.DEFAULT_MODULES).build();
        JavaInspector inspector = new JavaInspectorImpl(true, false);
        inspector.initialize(configuration);
        JavaInspector.ParseOptions.Builder options = new JavaInspector.ParseOptions.Builder().setFailFast(true)
                .setDetailedSources(true);
        ParseResult before = inspector.parse(Map.of(), options.build()).parseResult();
        ParameterizedType old = typeOfV(before);
        assertTrue(old.isIntersectionType(), "the premise");
        List<String> names = types(old).map(TypeInfo::fullyQualifiedName).toList();
        assertEquals(List.of("a.Base", "a.Named", "a.Base"), names);

        write("Base", "public class Base {\n    int one() { return 2; }\n}\n");
        Set<TypeInfo> changed = inspector.reloadSources(configuration, Map.of()).sourceHasChanged();
        ParseResult now = inspector.parse(Map.of(), options.setInvalidated(t -> changed.contains(t) ? INVALID : REWIRE)
                .build()).parseResult();
        assertNotSame(before.findType("a.X"), now.findType("a.X"));
        ParameterizedType type = typeOfV(now);
        assertTrue(type.isIntersectionType());
        assertEquals(names, types(type).map(TypeInfo::fullyQualifiedName).toList());
        types(type).forEach(t -> assertSame(now.findType(t.fullyQualifiedName()), t, () -> t + " is outdated"));
    }
}
