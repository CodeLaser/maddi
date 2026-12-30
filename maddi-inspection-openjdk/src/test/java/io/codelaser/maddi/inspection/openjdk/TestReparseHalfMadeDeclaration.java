package io.codelaser.maddi.inspection.openjdk;

import static io.codelaser.maddi.inspection.api.integration.JavaInspector.InvalidationState.*;
import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.inspection.api.integration.JavaInspector;
import io.codelaser.maddi.inspection.api.parser.ParseResult;
import io.codelaser.maddi.inspection.api.resource.InputConfiguration;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * A file that misses a class in a signature is dropped, and leaves a half-made type behind: a method without a return
 * type. The re-parse compares its declarations with those of the type the file gives now, and failed on that method with
 * a NullPointerException in DeclarationSignature.
 */
public class TestReparseHalfMadeDeclaration {
    @TempDir
    Path root;

    private void write(String file, String content) throws IOException {
        Path path = root.resolve(file);
        Files.createDirectories(path.getParent());
        Files.writeString(path, content);
    }

    private static JavaInspector.ParseOptions.Builder options() {
        return new JavaInspector.ParseOptions.Builder().setFailFast(false).setDetailedSources(true);
    }

    private void added(String missing) throws IOException {
        write("a/Needs.java", "package a;\nimport c.*;\npublic class Needs {\n    " + missing + "\n}\n");
        write("a/Other.java", "package a;\npublic class Other {\n    int one() { return 1; }\n}\n");
        SourceSet main = new SourceSetImpl.Builder().setName("main").setSourceDirectories(List.of(root))
                .setUri(root.toUri()).build();
        InputConfiguration configuration = new InputConfigurationImpl.Builder().addSourceSets(main)
                .addClassPath(InputConfigurationImpl.DEFAULT_MODULES).build();
        JavaInspector inspector = new JavaInspectorImpl(true, false);
        inspector.initialize(configuration);
        ParseResult first = inspector.parse(Map.of(), options().build()).parseResult();
        assertNull(first.findType("a.Needs"), "the premise: dropped");

        write("c/Extra.java", "package c;\npublic class Extra {\n}\n");
        Set<TypeInfo> changed = inspector.reloadSources(configuration, Map.of()).sourceHasChanged();
        ParseResult again = inspector.parse(Map.of(), options()
                .setInvalidated(t -> changed.contains(t) ? INVALID : UNCHANGED).build()).parseResult();
        assertNotNull(again.findType("a.Needs"));
        assertSame(first.findType("a.Other"), again.findType("a.Other"));
        assertTrue(again.findType("a.Needs").typesReferenced(_ -> true)
                .anyMatch(r -> r.typeInfo() == again.findType("c.Extra")));
    }

    @DisplayName("the missing class of a return type is added")
    @Test
    public void returnType() throws IOException {
        added("public Extra extra() { return null; }");
    }

    @DisplayName("the missing class of a parameter is added")
    @Test
    public void parameter() throws IOException {
        added("public void extra(Extra e) { }");
    }

    @DisplayName("the missing class of a field is added")
    @Test
    public void field() throws IOException {
        added("public Extra extra;");
    }

    @DisplayName("the missing superclass is added")
    @Test
    public void superclass() throws IOException {
        added("static class Nested extends Extra { }");
    }
}
