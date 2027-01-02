package io.codelaser.maddi.inspection.openjdk;

import static io.codelaser.maddi.inspection.api.integration.JavaInspector.InvalidationState.*;
import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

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
 * A re-parse after which a name in an unchanged file means something else. The file uses nothing that changed, so
 * the caller leaves it UNCHANGED; the re-parse must find it and parse it again, and leave alone the files whose names
 * keep their meaning. Every case ends with {@link ReparseOracle}: the same code as a cold parse of the same files.
 */
public class TestReparseNameTakenOver {

    private static final String B_TOOL = "package b;\npublic class Tool {\n    public static int id() { return 1; }\n"
                                         + "    public static class Part {\n    }\n}\n";
    private static final String A_TOOL = B_TOOL.replace("package b;", "package a;");
    private static final String C_TOOL = B_TOOL.replace("package b;", "package c;");
    private static final String PRINTER = "package a;\npublic class Printer {\n    int n;\n}\n";

    @TempDir
    Path root;

    @DisplayName("a new a.Tool: package a's 'import b.*' no longer supplies Tool; its user is rewired")
    @Test
    public void samePackageBeforeStarImport() throws IOException {
        Map<String, String> files = new TreeMap<>(Map.of("a/Printer", PRINTER, "b/Tool", B_TOOL,
                "a/Star", uses("a", "Star", "import b.*;", "Tool.id()"),
                "a/Part", uses("a", "Part", "import b.*;", "new Tool.Part().hashCode()"),
                "a/Single", uses("a", "Single", "import b.Tool;", "Tool.id()"),
                "a/Written", uses("a", "Written", "", "b.Tool.id()"),
                "c/Elsewhere", uses("c", "Elsewhere", "import b.*;", "Tool.id()")));
        files.put("c/UsesStar", uses("c", "UsesStar", "", "new a.Star().hashCode()"));
        SourceSet set = set("main", List.of(), files);
        JavaInspector inspector = inspector(set);
        ParseResult before = parse(inspector);

        write("main", "a/Tool", A_TOOL);
        inspector.reloadSources(configuration(set), Map.of());
        Summary summary = reparse(inspector, Map.of(), true);
        assertParsedAgain(summary, before, "a.Star", "a.Part");
        assertEquals(Set.of("a.Tool"), summary.declarationsChanged());
        assertNotSame(before.findType("c.UsesStar"), summary.parseResult().findType("c.UsesStar"), "rewired");
        assertSame(before.findType("a.Single"), summary.parseResult().findType("a.Single"));
        assertAsCold(inspector, summary.parseResult(), set);
    }

    @DisplayName("the new class is in a changed file; a class of java.lang is taken over too")
    @Test
    public void javaLang() throws IOException {
        SourceSet set = set("main", List.of(), Map.of("a/Printer", PRINTER,
                "a/User", uses("a", "User", "", "Runtime.version().hashCode()"),
                "c/Other", uses("c", "Other", "", "Runtime.version().hashCode()")));
        JavaInspector inspector = inspector(set);
        ParseResult before = parse(inspector);
        write("main", "a/Printer", PRINTER + "class Runtime {\n    static String version() { return \"\"; }\n}\n");
        Summary summary = reparse(inspector, Map.of("a.Printer", INVALID), true);
        assertParsedAgain(summary, before, "a.User");
        assertAsCold(inspector, summary.parseResult(), set);
    }

    @DisplayName("two star imports now both supply Tool: the unchanged file no longer compiles, and that is reported")
    @Test
    public void ambiguous() throws IOException {
        SourceSet set = set("main", List.of(), Map.of("b/Tool", B_TOOL, "c/Filler", "package c;\npublic class Filler {\n}\n",
                "d/Both", uses("d", "Both", "import b.*;\nimport c.*;", "Tool.id()"),
                "d/OnlyB", uses("d", "OnlyB", "import b.*;", "Tool.id()"),
                "b/InB", uses("b", "InB", "import c.*;", "Tool.id()")));
        JavaInspector inspector = inspector(set);
        ParseResult before = parse(inspector);
        write("main", "c/Tool", C_TOOL);
        inspector.reloadSources(configuration(set), Map.of());
        Summary summary = reparse(inspector, Map.of(), false);
        assertParsedAgain(summary, before, "d.Both");
        assertTrue(summary.haveErrors() || summary.parseWarnings().stream()
                .anyMatch(w -> w.uri() != null && w.uri().toString().endsWith("d/Both.java")),
                "reported: " + summary.parseWarnings());
    }

    @DisplayName("a class that is not public takes over nothing in another package")
    @Test
    public void notPublic() throws IOException {
        SourceSet set = set("main", List.of(), Map.of("b/Tool", B_TOOL, "c/Filler", "package c;\npublic class Filler {\n}\n",
                "d/Both", uses("d", "Both", "import b.*;\nimport c.*;", "Tool.id()")));
        JavaInspector inspector = inspector(set);
        ParseResult before = parse(inspector);
        write("main", "c/Tool", C_TOOL.replace("public class Tool", "class Tool"));
        inspector.reloadSources(configuration(set), Map.of());
        Summary summary = reparse(inspector, Map.of(), true);
        assertParsedAgain(summary, before);
        assertAsCold(inspector, summary.parseResult(), set);
    }

    @DisplayName("two source sets: the one that depends on the new class's is affected, the one that does not is not")
    @Test
    public void sourceSets() throws IOException {
        SourceSet lib = set("lib", List.of(), Map.of("b/Tool", B_TOOL));
        SourceSet main = set("main", List.of(lib), Map.of("a/Printer", PRINTER));
        SourceSet test = set("test", List.of(main, lib), Map.of("a/Star", uses("a", "Star", "import b.*;", "Tool.id()")));
        SourceSet other = set("other", List.of(lib), Map.of("a/Blind", uses("a", "Blind", "import b.*;", "Tool.id()")));
        JavaInspector inspector = inspector(lib, main, test, other);
        ParseResult before = parse(inspector);
        write("main", "a/Tool", A_TOOL);
        inspector.reloadSources(configuration(lib, main, test, other), Map.of());
        Summary summary = reparse(inspector, Map.of(), true);
        assertParsedAgain(summary, before, "a.Star");
        assertAsCold(inspector, summary.parseResult(), lib, main, test, other);
    }

    @DisplayName("the changed file refers to the type that is parsed again: it ends up at the live object")
    @Test
    public void mutualReference() throws IOException {
        SourceSet set = set("main", List.of(), Map.of("a/Printer", PRINTER, "b/Tool", B_TOOL,
                "a/Star", uses("a", "Star", "import b.*;", "Tool.id()")));
        JavaInspector inspector = inspector(set);
        ParseResult before = parse(inspector);
        write("main", "a/Printer", PRINTER.replace("int n;", "int n;\n    Star star = new Star();"));
        write("main", "a/Tool", A_TOOL);
        inspector.reloadSources(configuration(set), Map.of());
        Summary summary = reparse(inspector, Map.of("a.Printer", INVALID), true);
        assertParsedAgain(summary, before, "a.Star");
        assertAsCold(inspector, summary.parseResult(), set);
    }

    // ---- nested classes

    private static final String ROOT = "package a;\npublic class Root {\n    public static class Inner {\n"
                                       + "        public static int id() { return 1; }\n"
                                       + "        public static class Deep {\n        }\n    }\n}\n";
    private static final String MID = "package a;\npublic class Mid extends Root {\n}\n";
    private static final String MID_WITH_INNER = ROOT.replace("class Root", "class Mid extends Root");

    @DisplayName("Mid declares the Inner it inherited: 'Mid.Inner' means another class, 'Root.Inner' does not")
    @Test
    public void nestedClass() throws IOException {
        Map<String, String> files = new TreeMap<>(Map.of("a/Root", ROOT, "a/Mid", MID,
                "a/Low", "package a;\npublic class Low extends Mid {\n}\n",
                "c/Call", uses("c", "Call", "import a.*;", "Mid.Inner.id()"),
                "c/New", uses("c", "New", "import a.Mid;", "new Mid.Inner().hashCode()"),
                "c/Deep", uses("c", "Deep", "import a.Mid;", "new Mid.Inner.Deep().hashCode()"),
                "c/ThroughLow", uses("c", "ThroughLow", "import a.Low;", "Low.Inner.id()"),
                "c/InFull", uses("c", "InFull", "", "a.Mid.Inner.id()"),
                "c/Imported", uses("c", "Imported", "import static a.Mid.Inner;", "Inner.id()"),
                "c/InBody", "package c;\npublic class InBody extends a.Low {\n    int use() { return Inner.id(); }\n}\n"));
        files.put("c/Star", uses("c", "Star", "import static a.Mid.*;", "Inner.id()"));
        files.put("c/Type", "package c;\nimport a.Mid;\nimport java.util.List;\npublic class Type {\n"
                            + "    List<Mid.Inner> list;\n}\n");
        files.put("c/Anonymous", uses("c", "Anonymous", "",
                "new a.Mid() { int f() { return Inner.id(); } }.hashCode()"));
        files.put("c/RootInner", uses("c", "RootInner", "import a.*;", "Root.Inner.id()"));
        files.put("c/RootImported", uses("c", "RootImported", "import a.Root.Inner;", "Inner.id()"));
        SourceSet set = set("main", List.of(), files);
        JavaInspector inspector = inspector(set);
        ParseResult before = parse(inspector);
        write("main", "a/Mid", MID_WITH_INNER);
        // Low, InBody and Anonymous extend Mid, so the caller knows them; the others only wrote its name
        Summary summary = reparse(inspector, Map.of("a.Mid", INVALID, "a.Low", REWIRE, "c.InBody", REWIRE,
                "c.Anonymous", REWIRE), true);
        assertParsedAgain(summary, before, "a.Low", "c.Call", "c.New", "c.Deep", "c.ThroughLow", "c.InFull",
                "c.Imported", "c.InBody", "c.Star", "c.Type", "c.Anonymous");
        assertAsCold(inspector, summary.parseResult(), set);
    }

    @DisplayName("Mid gets a nested class that it did not inherit: a subclass used a class of that name in its package")
    @Test
    public void nestedClassNotInherited() throws IOException {
        SourceSet set = set("main", List.of(), Map.of("a/Mid", "package a;\npublic class Mid {\n}\n", "b/Tool", B_TOOL,
                "b/Sub", "package b;\npublic class Sub extends a.Mid {\n    int use() { return Tool.id(); }\n}\n",
                "b/NoSub", uses("b", "NoSub", "import a.Mid;", "Tool.id()")));
        JavaInspector inspector = inspector(set);
        ParseResult before = parse(inspector);
        write("main", "a/Mid", "package a;\npublic class Mid {\n    public static class Tool {\n"
                               + "        public static int id() { return 2; }\n    }\n}\n");
        Summary summary = reparse(inspector, Map.of("a.Mid", INVALID, "b.Sub", REWIRE), true);
        assertParsedAgain(summary, before, "b.Sub");
        assertAsCold(inspector, summary.parseResult(), set);
    }

    @DisplayName("Mid gets another superclass, with an Inner of its own")
    @Test
    public void otherSuperclass() throws IOException {
        SourceSet set = set("main", List.of(), Map.of("a/Root", ROOT, "a/Mid", MID,
                "a/Root2", ROOT.replace("Root", "Root2"),
                "c/Call", uses("c", "Call", "import a.*;", "Mid.Inner.id()"),
                "c/RootInner", uses("c", "RootInner", "import a.*;", "Root.Inner.id()")));
        JavaInspector inspector = inspector(set);
        ParseResult before = parse(inspector);
        write("main", "a/Mid", MID.replace("extends Root", "extends Root2"));
        Summary summary = reparse(inspector, Map.of("a.Mid", INVALID), true);
        assertParsedAgain(summary, before, "c.Call");
        assertAsCold(inspector, summary.parseResult(), set);
    }

    /*
     Low extends Tool: b.Tool before, a.Tool now, so that Low is parsed again in the second round. That changes what
     Low.Inner means in User, which names neither Tool, nor, by an import, Low.
     */
    @DisplayName("a type that is parsed again has another superclass now: 'Low.Inner' means another class")
    @Test
    public void memberOfATypeParsedAgain() throws IOException {
        String tool = ROOT.replace("Root", "Tool");
        SourceSet set = set("main", List.of(), Map.of("a/Printer", PRINTER, "b/Tool", tool.replace("package a;", "package b;"),
                "a/Low", "package a;\nimport b.*;\npublic class Low extends Tool {\n}\n",
                "a/User", uses("a", "User", "", "Low.Inner.id()"),
                "c/User2", uses("c", "User2", "import a.Low;", "Low.Inner.id()"),
                "c/ToolInner", uses("c", "ToolInner", "import b.*;", "Tool.Inner.id()")));
        JavaInspector inspector = inspector(set);
        ParseResult before = parse(inspector);
        write("main", "a/Tool", tool);
        inspector.reloadSources(configuration(set), Map.of());
        Summary summary = reparse(inspector, Map.of(), true);
        assertParsedAgain(summary, before, "a.Low", "a.User", "c.User2");
        assertAsCold(inspector, summary.parseResult(), set);
    }

    private static final String STATICS = "package a;\npublic class Tool {\n    public static int keep() { return 1; }\n}\n";
    private static final String OTHER = "package b;\npublic class Other {\n"
                                        + "    public static int fresh(Object o) { return 1; }\n}\n";

    private Map<String, String> staticImports() {
        String other = "import static b.Other.*;";
        return new TreeMap<>(Map.of("a/Tool", STATICS, "b/Other", OTHER,
                "a/Sub", "package a;\npublic class Sub extends Tool {\n}\n",
                "c/Direct", uses("c", "Direct", "import static a.Tool.*;\n" + other, "fresh(\"x\")"),
                "c/Inherited", uses("c", "Inherited", "import static a.Sub.*;\n" + other, "fresh(\"x\")"),
                "c/Refers", "package c;\nimport static a.Sub.*;\n" + other
                            + "\npublic class Refers {\n    Runnable r = () -> fresh(\"x\");\n}\n",
                "c/NotImported", uses("c", "NotImported", other, "fresh(\"x\")"),
                "c/AnotherName", uses("c", "AnotherName", "import static a.Tool.*;\n" + other, "\"\".hashCode()"),
                "c/NotStatic", uses("c", "NotStatic", "import a.*;\n" + other, "fresh(\"x\")")));
    }

    @DisplayName("CodeLaser/maddi#325: a new static method, through a static import on demand of its class or a subclass")
    @Test
    public void staticMethodThroughStarImport() throws IOException {
        SourceSet set = set("main", List.of(), staticImports());
        JavaInspector inspector = inspector(set);
        ParseResult before = parse(inspector);
        write("main", "a/Tool", STATICS.replace("    public static int keep",
                "    public static int fresh(String s) { return 2; }\n    public static int keep"));
        // a.Sub uses a.Tool; the files of package c use neither
        Summary summary = reparse(inspector, Map.of("a.Tool", INVALID, "a.Sub", REWIRE), true);
        assertParsedAgain(summary, before, "a.Sub", "c.Direct", "c.Inherited", "c.Refers");
        assertSame(before.findType("c.NotImported"), summary.parseResult().findType("c.NotImported"));
        assertAsCold(inspector, summary.parseResult(), set);
    }

    @DisplayName("a method that is not static, or is private, is not imported")
    @Test
    public void notAStaticMethod() throws IOException {
        for (String modifiers : List.of("public", "private static")) {
            SourceSet set = set("main", List.of(), staticImports());
            JavaInspector inspector = inspector(set);
            ParseResult before = parse(inspector);
            write("main", "a/Tool", STATICS.replace("    public static int keep",
                    "    " + modifiers + " int fresh(String s) { return 2; }\n    public static int keep"));
            Summary summary = reparse(inspector, Map.of("a.Tool", INVALID, "a.Sub", REWIRE), true);
            assertTrue(summary.dependentsParsedAgain().stream().noneMatch(t -> t.packageName().equals("c")), modifiers);
            assertAsCold(inspector, summary.parseResult(), set);
        }
    }

    @DisplayName("a subclass gets a superclass with such a method; and the static field of a nested class takes a class name")
    @Test
    public void staticThroughNewSuperclassAndNested() throws IOException {
        Map<String, String> files = staticImports();
        files.put("a/Base", "package a;\npublic class Base {\n    public static int fresh(String s) { return 2; }\n}\n");
        files.put("c/Text", "package c;\npublic class Text {\n    public static int length() { return 1; }\n}\n");
        files.put("a/Outer", "package a;\npublic class Outer {\n    public static class Part {\n    }\n}\n");
        files.put("c/UsesText", uses("c", "UsesText", "import static a.Outer.Part.*;", "Text.length()"));
        SourceSet set = set("main", List.of(), files);
        JavaInspector inspector = inspector(set);
        ParseResult before = parse(inspector);
        write("main", "a/Sub", "package a;\npublic class Sub extends Base {\n}\n");
        Summary summary = reparse(inspector, Map.of("a.Sub", INVALID), true);
        assertParsedAgain(summary, before, "c.Inherited", "c.Refers");
        assertAsCold(inspector, summary.parseResult(), set);

        before = summary.parseResult();
        write("main", "a/Outer", files.get("a/Outer").replace("Part {\n", "Part {\n        public static String Text = \"\";\n"));
        summary = reparse(inspector, Map.of("a.Outer", INVALID), true);
        assertParsedAgain(summary, before, "c.UsesText");
        assertAsCold(inspector, summary.parseResult(), set);
    }

    // ---- helpers

    private static String uses(String packageName, String name, String imports, String expression) {
        return "package " + packageName + ";\n" + imports + "\npublic class " + name + " {\n    int use() { return "
               + expression + "; }\n}\n";
    }

    // these, and no others
    private static void assertParsedAgain(Summary summary, ParseResult before, String... fqns) {
        Set<String> names = new TreeSet<>();
        summary.dependentsParsedAgain().forEach(t -> {
            names.add(t.fullyQualifiedName());
            assertSame(before.findType(t.fullyQualifiedName()), t, "the object of the generation before");
        });
        assertEquals(new TreeSet<>(Set.of(fqns)), names);
    }

    private static void assertAsCold(JavaInspector warm, ParseResult warmResult, SourceSet... sets) {
        JavaInspector cold = inspector(sets);
        ParseResult coldResult = parse(cold);
        List<String> differences = ReparseOracle.differences(warm, warmResult, null, cold, coldResult, null);
        assertTrue(differences.isEmpty(), String.join("\n", differences));
        // the printed text does not tell a.Tool from b.Tool
        assertEquals(references(coldResult), references(warmResult));
    }

    private static Map<String, Set<String>> references(ParseResult parseResult) {
        Map<String, Set<String>> map = new TreeMap<>();
        for (TypeInfo typeInfo : parseResult.primaryTypes()) {
            Set<String> names = map.computeIfAbsent(typeInfo.fullyQualifiedName(), _ -> new TreeSet<>());
            typeInfo.typesReferenced(_ -> true).forEach(tr -> names.add(tr.typeInfo().fullyQualifiedName()));
        }
        return map;
    }

    // no class files: the source directory stands in for them
    private SourceSet set(String name, List<SourceSet> dependencies, Map<String, String> files) throws IOException {
        for (Map.Entry<String, String> e : files.entrySet()) write(name, e.getKey(), e.getValue());
        Path src = root.resolve(name);
        return new SourceSetImpl.Builder().setName(name).setSourceDirectories(List.of(src)).setUri(src.toUri())
                .setDependencies(dependencies).build();
    }

    private void write(String set, String type, String content) throws IOException {
        Path file = root.resolve(set).resolve(type + ".java");
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    private static InputConfiguration configuration(SourceSet... sets) {
        return new InputConfigurationImpl.Builder().addSourceSets(sets)
                .addClassPath(InputConfigurationImpl.DEFAULT_MODULES).build();
    }

    private static JavaInspector inspector(SourceSet... sets) {
        try {
            JavaInspector inspector = new JavaInspectorImpl(true, false);
            inspector.initialize(configuration(sets));
            return inspector;
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static ParseResult parse(JavaInspector inspector) {
        Summary summary = inspector.parse(Map.of(), JavaInspectorImpl.DETAILED_SOURCES);
        assertEquals(List.of(), summary.parseWarnings(), "the files must compile");
        return summary.parseResult();
    }

    /** a type not named is UNCHANGED */
    private static Summary reparse(JavaInspector inspector, Map<String, JavaInspector.InvalidationState> states,
                                   boolean failFast) {
        return inspector.parse(Map.of(), new JavaInspector.ParseOptions.Builder().setDetailedSources(true)
                .setFailFast(failFast)
                .setInvalidated(ti -> states.getOrDefault(ti.fullyQualifiedName(), UNCHANGED)).build());
    }
}
