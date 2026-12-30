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
import io.codelaser.maddi.inspection.api.integration.JavaInspector;
import io.codelaser.maddi.inspection.api.parser.Summary;
import io.codelaser.maddi.inspection.api.resource.InputConfiguration;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * A parse that ignores modules does not hand module-info.java to javac. A re-parse of some files of a source set puts
 * the set's source directories on javac's source path, and javac found the descriptor there: it reported every module
 * the descriptor requires as missing.
 */
public class TestReparseIgnoresModuleInfo {
    @TempDir
    Path root;

    private void write(String file, String content) throws IOException {
        Path path = root.resolve(file);
        Files.createDirectories(path.getParent());
        Files.writeString(path, content);
    }

    private static List<String> messages(Summary summary) {
        return Stream.concat(summary.parseExceptions().stream(), summary.parseWarnings().stream())
                .map(Throwable::getMessage).toList();
    }

    @DisplayName("a re-parse of one file reports nothing about the module descriptor beside it")
    @Test
    public void editBesideDescriptor() throws IOException {
        write("module-info.java", "module m {\n    requires not.there;\n    exports a;\n}\n");
        write("a/Point.java", "package a;\npublic class Point {\n    public int x() { return 1; }\n}\n");
        write("a/Use.java", "package a;\npublic class Use {\n    int u(Point p) { return p.x(); }\n}\n");
        SourceSet main = new SourceSetImpl.Builder().setName("main").setSourceDirectories(List.of(root))
                .setUri(root.toUri()).build();
        InputConfiguration configuration = new InputConfigurationImpl.Builder().addSourceSets(main)
                .addClassPath(InputConfigurationImpl.DEFAULT_MODULES).build();
        JavaInspector inspector = new JavaInspectorImpl(true, false);
        inspector.initialize(configuration);
        JavaInspector.ParseOptions.Builder options = new JavaInspector.ParseOptions.Builder().setFailFast(false)
                .setDetailedSources(true).setIgnoreModule(true);
        assertEquals(List.of(), messages(inspector.parse(Map.of(), options.build())));

        write("a/Use.java", "package a;\npublic class Use {\n    int u(Point p) { return p.x() + 1; }\n}\n");
        Set<TypeInfo> changed = inspector.reloadSources(configuration, Map.of()).sourceHasChanged();
        assertEquals(1, changed.size());
        Summary again = inspector.parse(Map.of(), options.setInvalidated(t -> changed.contains(t) ? INVALID : UNCHANGED)
                .build());
        assertEquals(List.of(), messages(again));
        assertNotNull(again.parseResult().findType("a.Use"));
    }
}
