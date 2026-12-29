package io.codelaser.maddi.inspection.openjdk;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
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
import io.codelaser.maddi.inspection.api.parser.Summary;
import io.codelaser.maddi.inspection.api.resource.InputConfiguration;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;
import io.codelaser.maddi.run.rewire.ReparseOracle;

/**
 * A file that the first parse drops, because it does not compile, is scanned again by the next re-parse of single files
 * ({@link SourceSetAction#PARTIAL}): the reload reports it as added, since no type was recorded for it. The dropped
 * file's half-made type was still registered, and the scan of the file failed on it: "Inspection of a.Broken has already
 * been committed". {@link TestRescanAfterDroppedUnit} is the same for a re-parse of the whole source set.
 */
public class TestReparseAfterDroppedUnit {

    private static final String POINT = "package a;\npublic class Point {\n    public int x() { return 1; }\n}\n";
    private static final String BROKEN = "package a;\npublic class Broken {\n"
                                         + "    public int b() { return new Missing(\"x\").m(); }\n}\n";
    private static final String MISSING = "package a;\npublic class Missing {\n    public Missing(String s) { }\n"
                                          + "    public int m() { return 3; }\n}\n";

    @TempDir
    Path root;

    private InputConfiguration configuration;
    private JavaInspector inspector;
    private ParseResult current;

    private void start() throws IOException {
        write("Point", POINT);
        write("Use", "package a;\npublic class Use {\n    public int u(Point p) { return p.x(); }\n}\n");
        write("Other", "package a;\npublic class Other {\n    public int one() { return 1; }\n}\n");
        write("Broken", BROKEN);
        write("UsesBroken", "package a;\npublic class UsesBroken {\n    public int u(Broken b) { return b.b(); }\n}\n");
        SourceSet main = new SourceSetImpl.Builder().setName("main").setSourceDirectories(List.of(root))
                .setUri(root.toUri()).build();
        configuration = new InputConfigurationImpl.Builder().addSourceSets(main)
                .addClassPath(InputConfigurationImpl.DEFAULT_MODULES).build();
        inspector = inspector();
        current = inspector.parse(Map.of(), options().build()).parseResult();
        assertNull(current.findType("a.Broken"), "the premise: the first parse drops Broken");
    }

    private JavaInspector inspector() throws IOException {
        JavaInspector javaInspector = new JavaInspectorImpl(true, false);
        javaInspector.initialize(configuration);
        return javaInspector;
    }

    private static JavaInspector.ParseOptions.Builder options() {
        return new JavaInspector.ParseOptions.Builder().setFailFast(false).setDetailedSources(true);
    }

    private void write(String type, String content) throws IOException {
        Files.writeString(Files.createDirectories(root.resolve("a")).resolve(type + ".java"), content);
    }

    /** the caller's part: what the reload reports as changed is INVALID, the given types are REWIRE */
    private ParseResult reparse(String... rewire) throws IOException {
        Set<TypeInfo> changed = new HashSet<>(inspector.reloadSources(configuration, Map.of()).sourceHasChanged());
        Summary summary = inspector.parse(Map.of(), options().setInvalidated(ti -> changed.contains(ti)
                ? JavaInspector.InvalidationState.INVALID
                : Set.of(rewire).contains(ti.fullyQualifiedName()) ? JavaInspector.InvalidationState.REWIRE
                : JavaInspector.InvalidationState.UNCHANGED).build());
        ParseResult before = current;
        current = summary.parseResult(); // refuses when a file failed with more than an unresolved symbol
        assertSame(before.findType("a.Other"), current.findType("a.Other"), "Other is kept: only files are scanned");
        assertEquals(List.of(), ReparseOracle.staleReferences(current));
        JavaInspector cold = inspector();
        assertEquals(List.of(), ReparseOracle.differences(inspector, current, null, cold,
                cold.parse(Map.of(), options().build()).parseResult(), null));
        return current;
    }

    @DisplayName("the file still does not compile: it is dropped again, twice, and the edited type is rebuilt")
    @Test
    public void stillBroken() throws IOException {
        start();
        write("Point", POINT.replace("return 1", "return 2"));
        reparse("a.Use");
        write("Point", POINT.replace("return 1", "return 3"));
        assertNull(reparse("a.Use").findType("a.Broken"));
    }

    @DisplayName("the file is repaired: it has a type, and the class that uses it refers to that type")
    @Test
    public void repaired() throws IOException {
        start();
        write("Broken", BROKEN.replace("new Missing(\"x\").m()", "4"));
        write("Point", POINT.replace("return 1", "return 2"));
        assertUsesLiveBroken(reparse("a.Use"));
    }

    @DisplayName("the missing class is added: the file that needed it has a type, and its user refers to that type")
    @Test
    public void missingClassAdded() throws IOException {
        start();
        write("Missing", MISSING);
        write("Point", POINT.replace("return 1", "return 2"));
        assertUsesLiveBroken(reparse("a.Use"));
    }

    @DisplayName("the missing class is added after a re-parse that dropped the file again")
    @Test
    public void missingClassAddedLater() throws IOException {
        start();
        write("Point", POINT.replace("return 1", "return 2"));
        reparse("a.Use");
        write("Missing", MISSING);
        write("Point", POINT.replace("return 1", "return 3"));
        assertUsesLiveBroken(reparse("a.Use"));
    }

    /*
     a.Tool is new, and takes over the name in Low, which is parsed again in the second round. Low has another superclass
     then, so its declaration changed, and Broken, dropped in the first round, is scanned again in the third.
     */
    @DisplayName("the file is dropped, and scanned again in a later round of the same re-parse")
    @Test
    public void laterRound() throws IOException {
        String tool = "package b;\npublic class Tool {\n    public static class Inner {\n"
                      + "        public static int id() { return 1; }\n    }\n}\n";
        Files.writeString(Files.createDirectories(root.resolve("b")).resolve("Tool.java"), tool);
        write("Low", "package a;\nimport b.*;\npublic class Low extends Tool {\n}\n");
        write("User", "package a;\npublic class User {\n    int u() { return Low.Inner.id(); }\n}\n");
        start();
        write("Tool", tool.replace("package b;", "package a;"));
        assertNull(reparse("a.Use").findType("a.Broken"));
    }

    @DisplayName("the file is deleted, and another file declares its type")
    @Test
    public void movedToAnotherFile() throws IOException {
        start();
        Files.delete(root.resolve("a").resolve("Broken.java"));
        write("Holder", "package a;\npublic class Holder {\n}\nclass Broken {\n    public int b() { return 4; }\n}\n");
        write("UsesBroken", "package a;\npublic class UsesBroken {\n    int u(Broken b) { return b.b() + 1; }\n}\n");
        assertUsesLiveBroken(reparse("a.Use"));
    }

    private static void assertUsesLiveBroken(ParseResult parseResult) {
        TypeInfo broken = parseResult.findType("a.Broken");
        assertNotNull(broken);
        assertSame(broken, parseResult.findType("a.UsesBroken").findUniqueMethod("u", 1).parameters().getFirst()
                .parameterizedType().typeInfo(), "UsesBroken must refer to the Broken of this parse");
    }
}
