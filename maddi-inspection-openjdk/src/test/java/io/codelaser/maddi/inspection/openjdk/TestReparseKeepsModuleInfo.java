package io.codelaser.maddi.inspection.openjdk;

import static io.codelaser.maddi.inspection.api.integration.JavaInspector.InvalidationState.*;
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

import io.codelaser.maddi.cst.api.element.ModuleInfo;
import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.inspection.api.integration.JavaInspector;
import io.codelaser.maddi.inspection.api.parser.ParseResult;
import io.codelaser.maddi.inspection.api.resource.InputConfiguration;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * A parse that ignores modules reads module-info.java apart from the other files, and records no type for it, so the
 * first reload reported it as a new file. In a source set without another changed file the re-parse then had nothing to
 * hand to javac ("Have no sources in source set"), and returned before it read the descriptor: the set had none.
 */
public class TestReparseKeepsModuleInfo {
    private static final String MODULE = "module m {\n    exports a;\n}\n";
    private static final String USE = "package a;\npublic class Use {\n    int u(Point p) { return p.x(); }\n}\n";

    @TempDir
    Path root;

    private InputConfiguration configuration;
    private JavaInspector inspector;
    private ParseResult first;

    @BeforeEach
    public void before() throws IOException {
        write("main/module-info.java", MODULE);
        write("main/a/Point.java", "package a;\npublic class Point {\n    public int x() { return 1; }\n}\n");
        write("test/a/Use.java", USE);
        // the classes of main are not compiled: javac finds its sources in the directory
        SourceSet main = new SourceSetImpl.Builder().setName("main").setSourceDirectories(List.of(root.resolve("main")))
                .setUri(root.resolve("main").toUri()).build();
        SourceSet test = new SourceSetImpl.Builder().setName("test").setSourceDirectories(List.of(root.resolve("test")))
                .setUri(root.resolve("test").toUri()).setDependencies(List.of(main)).build();
        configuration = new InputConfigurationImpl.Builder().addSourceSets(main, test)
                .addClassPath(InputConfigurationImpl.DEFAULT_MODULES).build();
        inspector = new JavaInspectorImpl(true, false);
        inspector.initialize(configuration);
        first = inspector.parse(Map.of(), options().build()).parseResult();
        assertEquals(List.of("a"), exports(first));
    }

    private static JavaInspector.ParseOptions.Builder options() {
        return new JavaInspector.ParseOptions.Builder().setFailFast(true).setDetailedSources(true).setIgnoreModule(true);
    }

    private void write(String file, String content) throws IOException {
        Path path = root.resolve(file);
        Files.createDirectories(path.getParent());
        Files.writeString(path, content);
    }

    private ParseResult reparse() throws IOException {
        Set<TypeInfo> changed = inspector.reloadSources(configuration, Map.of()).sourceHasChanged();
        return inspector.parse(Map.of(), options().setInvalidated(t -> changed.contains(t) ? INVALID : UNCHANGED)
                .build()).parseResult();
    }

    /* of the one module; null when the parse result has no descriptor */
    private static List<String> exports(ParseResult parseResult) {
        return parseResult.sourceSetToModuleInfoMap().values().stream().findFirst()
                .map(m -> m.exports().stream().map(ModuleInfo.Exports::packageName).toList()).orElse(null);
    }

    @DisplayName("an edit in another source set: the module descriptor is still there, twice")
    @Test
    public void editInAnotherSet() throws IOException {
        write("test/a/Use.java", USE.replace("p.x()", "p.x() + 1"));
        ParseResult again = reparse();
        assertEquals(List.of("a"), exports(again));
        assertSame(first.findType("a.Point"), again.findType("a.Point"));
        write("test/a/Use.java", USE.replace("p.x()", "p.x() + 2"));
        assertEquals(List.of("a"), exports(reparse()));
    }

    @DisplayName("only the module descriptor is edited: the re-parse has the new directives, and keeps every type")
    @Test
    public void descriptorEdited() throws IOException {
        write("main/b/Other.java", "package b;\npublic class Other {\n}\n");
        write("main/module-info.java", MODULE.replace("exports a;", "exports a;\n    exports b;"));
        ParseResult again = reparse();
        assertEquals(List.of("a", "b"), exports(again));
        write("main/module-info.java", MODULE);
        ParseResult third = reparse();
        assertEquals(List.of("a"), exports(third));
        assertSame(first.findType("a.Point"), third.findType("a.Point"));
        assertNotNull(third.findType("b.Other"));
    }

    @DisplayName("a module descriptor is added to a source set that had none")
    @Test
    public void descriptorAdded() throws IOException {
        Files.delete(root.resolve("main/module-info.java"));
        assertNull(exports(reparse()));
        write("main/module-info.java", MODULE);
        assertEquals(List.of("a"), exports(reparse()));
    }
}
