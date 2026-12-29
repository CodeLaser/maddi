package io.codelaser.maddi.inspection.openjdk;

import static io.codelaser.maddi.inspection.api.integration.JavaInspector.InvalidationState.INVALID;
import static io.codelaser.maddi.inspection.api.integration.JavaInspector.InvalidationState.REWIRE;
import static io.codelaser.maddi.inspection.api.integration.JavaInspector.InvalidationState.UNCHANGED;
import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.inspection.api.integration.JavaInspector;
import io.codelaser.maddi.inspection.api.parser.ParseResult;
import io.codelaser.maddi.inspection.api.parser.Summary;
import io.codelaser.maddi.inspection.api.resource.InputConfiguration;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;
import io.codelaser.maddi.run.rewire.ReparseOracle;

/** The copy that a rewire makes of a sealed type permits the same types as the original did: it permitted none. */
public class TestRewireSealedType {
    private static final String SIZE = "package a;\npublic class Size {\n    public int one() { return 1; }\n}\n";
    // permits types of other files
    private static final String SHAPE = "package a;\npublic sealed interface Shape permits Circle, Square {\n"
                                        + "    default int size(Size s) { return s.one(); }\n}\n";
    private static final String CIRCLE = "package a;\npublic final class Circle implements Shape {\n"
                                         + "    int r() { return 1; }\n}\n";

    @TempDir
    Path root;

    private InputConfiguration configuration;
    private JavaInspector inspector;
    private ParseResult before;

    @BeforeEach
    public void before() throws IOException {
        write("Size", SIZE);
        write("Shape", SHAPE);
        write("Circle", CIRCLE);
        write("Square", "package a;\npublic final class Square implements Shape {\n}\n");
        write("UsesShape", "package a;\npublic class UsesShape {\n"
                           + "    int u(Shape shape, Size s) { return shape.size(s); }\n}\n");
        // permits its own nested types
        write("Text", "package a;\npublic class Text {\n    Size size;\n    public sealed interface Part permits Gray, Skip {\n"
                      + "    }\n    public record Gray(String s) implements Part {\n    }\n"
                      + "    public record Skip(int n) implements Part {\n    }\n}\n");
        SourceSet main = new SourceSetImpl.Builder().setName("main").setSourceDirectories(List.of(root))
                .setUri(root.toUri()).build();
        configuration = new InputConfigurationImpl.Builder().addSourceSets(main)
                .addClassPath(InputConfigurationImpl.DEFAULT_MODULES).build();
        inspector = inspector();
        before = inspector.parse(Map.of(), JavaInspectorImpl.DETAILED_SOURCES).parseResult();
    }

    private JavaInspector inspector() throws IOException {
        JavaInspector javaInspector = new JavaInspectorImpl(true, false);
        javaInspector.initialize(configuration);
        return javaInspector;
    }

    private void write(String type, String content) throws IOException {
        Files.writeString(Files.createDirectories(root.resolve("a")).resolve(type + ".java"), content);
    }

    private Summary reparse(String edited, String... rewire) throws IOException {
        inspector.reloadSources(configuration, Map.of());
        return inspector.parse(Map.of(), new JavaInspector.ParseOptions.Builder().setFailFast(true)
                .setDetailedSources(true).setInvalidated(t -> t.fullyQualifiedName().equals(edited) ? INVALID
                        : Set.of(rewire).contains(t.fullyQualifiedName()) ? REWIRE : UNCHANGED).build());
    }

    private void assertAsCold(ParseResult after) throws IOException {
        JavaInspector cold = inspector();
        assertEquals(List.of(), ReparseOracle.differences(inspector, after, null, cold,
                cold.parse(Map.of(), JavaInspectorImpl.DETAILED_SOURCES).parseResult(), null));
    }

    @DisplayName("sealed types are rewired: they permit the types of this parse")
    @Test
    public void rewired() throws IOException {
        write("Size", SIZE.replace("return 1", "return 2"));
        ParseResult after = reparse("a.Size", "a.Shape", "a.Circle", "a.Square", "a.UsesShape", "a.Text").parseResult();
        TypeInfo shape = after.findType("a.Shape");
        assertNotSame(before.findType("a.Shape"), shape, "the premise: Shape was rewired");
        List<TypeInfo> permitted = shape.permittedWhenSealed();
        assertEquals(2, permitted.size());
        assertSame(after.findType("a.Circle"), permitted.getFirst());
        assertSame(after.findType("a.Square"), permitted.getLast());
        TypeInfo text = after.findType("a.Text");
        assertSame(text.findSubType("Gray"), text.findSubType("Part").permittedWhenSealed().getFirst());
        assertAsCold(after);
    }

    @DisplayName("a permitted type is parsed again: the rewired sealed type permits the new object")
    @Test
    public void permittedTypeEdited() throws IOException {
        write("Circle", CIRCLE.replace("return 1", "return 2"));
        ParseResult after = reparse("a.Circle", "a.Shape", "a.Square", "a.UsesShape").parseResult();
        assertNotSame(before.findType("a.Circle"), after.findType("a.Circle"));
        assertSame(after.findType("a.Circle"), after.findType("a.Shape").permittedWhenSealed().getFirst());
        assertAsCold(after);
    }

    @DisplayName("a comment is added to a sealed type that was rewired: its declaration is the same")
    @Test
    public void editedAfterRewire() throws IOException {
        write("Size", SIZE.replace("return 1", "return 2"));
        reparse("a.Size", "a.Shape", "a.Circle", "a.Square", "a.UsesShape", "a.Text");
        write("Shape", SHAPE.replace("    default", "    // the size\n    default"));
        Summary summary = reparse("a.Shape", "a.Circle", "a.Square", "a.UsesShape");
        assertEquals(Set.of(), summary.declarationsChanged());
        assertEquals(Set.of(), summary.dependentsParsedAgain());
        assertAsCold(summary.parseResult());
    }
}
