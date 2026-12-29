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
import java.util.TreeSet;

import javax.tools.ToolProvider;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.inspection.api.integration.JavaInspector;
import io.codelaser.maddi.inspection.api.parser.ParseResult;
import io.codelaser.maddi.inspection.api.parser.Summary;
import io.codelaser.maddi.inspection.api.resource.InputConfiguration;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;
import io.codelaser.maddi.run.rewire.ReparseOracle;

/**
 * A re-parse in which the declarations of a changed type are not what they were: a method is added, for example. The
 * types to rewire that rely on the changed type are parsed again within the same call, the others are rewired, and
 * {@link Summary#dependentsParsedAgain()} names the first group. Every case ends with {@link ReparseOracle}: no
 * reference to an outdated object, and the same code as a cold parse of the same files.
 */
public class TestReparseDeclarationChange {

    @Language("java")
    private static final String PRINTER = """
            package a;
            public class Printer {
                public int print(Object o) { return 1; }
            }
            """;
    private static final String PRINTER_WITH_STRING = PRINTER.replace("public int print(Object o) { return 1; }",
            "public int print(Object o) { return 1; }\n    public int print(String s) { return 2; }");

    // relies on Printer
    @Language("java")
    private static final String PRINTER_TEST = """
            package a;
            public class PrinterTest {
                public int run(Printer printer) { return printer.print("hello"); }
            }
            """;

    // uses PrinterTest, and does not rely on Printer
    @Language("java")
    private static final String PRINTER_SUITE = """
            package a;
            public class PrinterSuite {
                public String name(PrinterTest test) { return test.toString(); }
            }
            """;

    @TempDir
    Path root;

    @DisplayName("a method is added: the caller is parsed again and calls it, the caller's user is rewired")
    @Test
    public void onlyTheAffectedTypeIsParsedAgain() throws IOException {
        SourceSet set = sources(Map.of("a/Printer", PRINTER, "a/PrinterTest", PRINTER_TEST,
                "a/PrinterSuite", PRINTER_SUITE));
        JavaInspector inspector = inspector(set);
        ParseResult before = parse(inspector);
        assertEquals(List.of("a.Printer.print(Object)"), calls(before, "a.PrinterTest"));

        write("a/Printer", PRINTER_WITH_STRING);
        Summary summary = reparse(inspector, Map.of("a.Printer", INVALID, "a.PrinterTest", REWIRE,
                "a.PrinterSuite", REWIRE), true);
        ParseResult after = summary.parseResult();
        assertEquals(List.of("a.Printer.print(String)"), calls(after, "a.PrinterTest"));
        assertTrue(parsedAgain(before, after, "a.PrinterTest"));
        assertFalse(parsedAgain(before, after, "a.PrinterSuite"), "PrinterSuite must be rewired, not parsed again");
        assertEquals(Set.of("a.PrinterTest"), names(summary.dependentsParsedAgain()));
        assertSame(before.findType("a.PrinterTest"), summary.dependentsParsedAgain().iterator().next(),
                "the object of the generation before the re-parse");
        assertEquals(Set.of("a.Printer"), summary.declarationsChanged());
        assertAsCold(inspector, after, set);
    }

    @DisplayName("a method body changes: every dependent is rewired, none is reported as parsed again")
    @Test
    public void bodyChange() throws IOException {
        SourceSet set = sources(Map.of("a/Printer", PRINTER, "a/PrinterTest", PRINTER_TEST));
        JavaInspector inspector = inspector(set);
        ParseResult before = parse(inspector);
        write("a/Printer", PRINTER.replace("return 1;", "return 3;"));
        Summary summary = reparse(inspector, Map.of("a.Printer", INVALID, "a.PrinterTest", REWIRE), true);
        assertFalse(parsedAgain(before, summary.parseResult(), "a.PrinterTest"));
        assertEquals(Set.of(), summary.dependentsParsedAgain());
        assertEquals(Set.of(), summary.declarationsChanged());
        assertAsCold(inspector, summary.parseResult(), set);
    }

    /*
     In the first parse ATest is scanned before Shape, so Shape's members are built from javac's symbols first; the
     re-parse scans Shape alone. The implicit modifiers ('public abstract' of area(), 'public static final' of SIDES)
     were recorded in the first case only, and area() and SIDES seemed to have changed.
     */
    @DisplayName("a comment is added to an interface: its declarations are the same, its user is not parsed again")
    @Test
    public void commentInAnInterface() throws IOException {
        String shape = "package a;\npublic interface Shape {\n    int SIDES = 4;\n    int area();\n"
                       + "    default int twice() { return 2 * area(); }\n    static int none() { return 0; }\n"
                       + "    @interface Named { String value(); }\n    enum Kind { FLAT; Kind() { } }\n}\n";
        SourceSet set = sources(Map.of("a/Shape", shape, "a/ATest", """
                package a;
                public class ATest {
                    public String run(Shape shape, Shape.Named named) {
                        return named.value() + shape.area() + shape.twice() + Shape.none() + Shape.SIDES + Shape.Kind.FLAT;
                    }
                }
                """));
        JavaInspector inspector = inspector(set);
        ParseResult before = parse(inspector);
        write("a/Shape", shape.replace("    int area();", "    // the surface\n    int area();"));
        Summary summary = reparse(inspector, Map.of("a.Shape", INVALID, "a.ATest", REWIRE), true);
        assertEquals(Set.of(), summary.declarationsChanged());
        assertEquals(Set.of(), summary.dependentsParsedAgain());
        assertFalse(parsedAgain(before, summary.parseResult(), "a.ATest"));
        assertAsCold(inspector, summary.parseResult(), set);

        // the value of a constant is part of the declaration, also when 'final' is not written
        write("a/Shape", shape.replace("SIDES = 4", "SIDES = 5"));
        summary = reparse(inspector, Map.of("a.Shape", INVALID, "a.ATest", REWIRE), true);
        assertEquals(Set.of("a.Shape"), summary.declarationsChanged());
        assertAsCold(inspector, summary.parseResult(), set);
    }

    /*
     Printer is scanned while PrinterTest still has its old object, so the scanned Printer refers to the old PrinterTest.
     No type is left to rewire once PrinterTest is parsed again; Printer must follow it all the same.
     */
    @DisplayName("the changed type and its only user refer to each other: both end up at the live object")
    @Test
    public void mutualReference() throws IOException {
        String printer = PRINTER.replace("public int print(Object o)",
                "public PrinterTest test() { return new PrinterTest(); }\n    public int print(Object o)");
        SourceSet set = sources(Map.of("a/Printer", printer, "a/PrinterTest", PRINTER_TEST));
        JavaInspector inspector = inspector(set);
        parse(inspector);
        write("a/Printer", printer.replace("public int print(Object o) { return 1; }",
                "public int print(Object o) { return 1; }\n    public int print(String s) { return 2; }"));
        ParseResult after = reparse(inspector, Map.of("a.Printer", INVALID, "a.PrinterTest", REWIRE), true)
                .parseResult();
        assertSame(after.findType("a.PrinterTest"), after.findType("a.Printer").findUniqueMethod("test", 0)
                .returnType().typeInfo(), "Printer must reach the live PrinterTest");
        assertEquals(List.of("a.Printer.print(String)"), calls(after, "a.PrinterTest"));
        assertAsCold(inspector, after, set);
    }

    /*
     'Mid.Inner' is Root.Inner until Mid declares an Inner of its own. Holder names it in a method's return type, so
     Holder's own declarations change with it; User never mentions Mid, and is found through Holder only.
     */
    @DisplayName("a type parsed again has changed declarations itself: its user is parsed again too")
    @Test
    public void secondRound() throws IOException {
        String mid = "package a;\npublic class Mid extends Root {\n}\n";
        SourceSet set = sources(Map.of(
                "a/Root", "package a;\npublic class Root {\n    public static class Inner {\n"
                          + "        public int id() { return 1; }\n    }\n}\n",
                "a/Mid", mid,
                "a/Holder", "package a;\npublic class Holder {\n"
                            + "    private Mid mid;\n"
                            + "    public Mid.Inner inner() { return new Mid.Inner(); }\n}\n",
                "a/User", "package a;\npublic class User {\n"
                          + "    public int id(Holder holder) { return holder.inner().id(); }\n}\n"));
        JavaInspector inspector = inspector(set);
        ParseResult before = parse(inspector);
        assertEquals(List.of("a.Root.Inner.id()", "a.Holder.inner()"), calls(before, "a.User"));

        write("a/Mid", "package a;\npublic class Mid extends Root {\n    public static class Inner {\n"
                       + "        public int id() { return 2; }\n    }\n}\n");
        Summary summary = reparse(inspector, Map.of("a.Mid", INVALID, "a.Holder", REWIRE, "a.User", REWIRE), true);
        ParseResult after = summary.parseResult();
        assertEquals(List.of("a.Mid.Inner.id()", "a.Holder.inner()"), calls(after, "a.User"));
        assertEquals(Set.of("a.Holder", "a.User"), names(summary.dependentsParsedAgain()));
        assertEquals(Set.of("a.Mid", "a.Holder"), summary.declarationsChanged());
        assertAsCold(inspector, after, set);
    }

    private static final String ROOT = "package a;\npublic class Root {\n    public static class Inner {\n"
                                       + "        public int id() { return 1; }\n    }\n}\n";
    private static final String MID = "package a;\npublic class Mid extends Root {\n}\n";
    // Mid.Inner is no longer Root.Inner
    private static final String MID_WITH_INNER = "package a;\npublic class Mid extends Root {\n"
                                                 + "    public static class Inner {\n"
                                                 + "        public int id() { return 2; }\n    }\n}\n";
    private static final String HOLDER = "package a;\npublic class Holder {\n    private Mid mid;\n"
                                         + "    public int take(Mid.Inner inner) { return inner.id(); }\n}\n";

    /*
     Go is changed too, and scanned in the first round, when Holder still has its old object with take(Root.Inner).
     Holder is parsed again after it, and has take(Mid.Inner): Go must be parsed once more, or it refers to a method
     that is gone.
     */
    @DisplayName("a changed file calls a dependent whose signature changes: it is parsed again after the dependent")
    @Test
    public void changedFileCallsDependentParsedAgain() throws IOException {
        String go = "package a;\npublic class Go {\n    public int go(Holder holder) { return 1; }\n}\n";
        SourceSet set = sources(Map.of("a/Root", ROOT, "a/Mid", MID, "a/Holder", HOLDER, "a/Go", go));
        JavaInspector inspector = inspector(set);
        parse(inspector);
        write("a/Mid", MID_WITH_INNER);
        write("a/Go", go.replace("return 1;", "return holder.take(new Mid.Inner());"));
        Summary summary = reparse(inspector, Map.of("a.Mid", INVALID, "a.Go", INVALID, "a.Holder", REWIRE), true);
        assertEquals(List.of("a.Holder.take(a.Mid.Inner)"), calls(summary.parseResult(), "a.Go"));
        assertEquals(Set.of("a.Holder"), names(summary.dependentsParsedAgain()), "Go is no dependent, it changed");
        assertAsCold(inspector, summary.parseResult(), set);
    }

    @DisplayName("the changed type itself calls such a dependent; every file of the set is INVALID but the dependent's")
    @Test
    public void changedTypeCallsDependentParsedAgain() throws IOException {
        SourceSet set = sources(Map.of("a/Root", ROOT, "a/Mid", MID, "a/Holder", HOLDER));
        JavaInspector inspector = inspector(set);
        parse(inspector);
        write("a/Mid", MID_WITH_INNER.replace("    }\n}\n",
                "    }\n    int call(Holder holder) { return holder.take(new Inner()); }\n}\n"));
        ParseResult after = reparse(inspector, Map.of("a.Mid", INVALID, "a.Root", INVALID, "a.Holder", REWIRE), true)
                .parseResult();
        assertEquals(List.of("a.Holder.take(a.Mid.Inner)"), calls(after, "a.Mid"));
        assertAsCold(inspector, after, set);
    }

    @DisplayName("the same over three source sets: all of the first and the last scanned at first, then the middle, then the last")
    @Test
    public void changedSetCallsDependentInAnotherSet() throws IOException {
        SourceSet main = standIn("main", List.of(), Map.of("a/Root", ROOT, "a/Mid", MID));
        SourceSet middle = standIn("middle", List.of(main), Map.of("b/Holder",
                HOLDER.replace("package a;", "package b;\nimport a.Mid;")));
        String go = "package c;\npublic class Go {\n    public int go(b.Holder holder) { return 1; }\n}\n";
        String other = "package c;\npublic class Other {\n    public int other(Go go) { return go.go(null); }\n}\n";
        SourceSet last = standIn("last", List.of(middle, main), Map.of("c/Go", go, "c/Other", other));
        JavaInspector inspector = inspector(main, middle, last);
        parse(inspector);
        write("main", "a/Mid", MID_WITH_INNER);
        write("last", "c/Go", go.replace("return 1;", "return holder.take(new a.Mid.Inner());"));
        write("last", "c/Other", other.replace("null", "new b.Holder()"));
        ParseResult after = reparse(inspector, Map.of("a.Root", INVALID, "a.Mid", INVALID, "b.Holder", REWIRE,
                "c.Go", INVALID, "c.Other", INVALID), true).parseResult();
        assertEquals(List.of("b.Holder.take(a.Mid.Inner)"), calls(after, "c.Go"));
        assertAsCold(inspector, after, main, middle, last);
    }

    // no class files: the source directory stands in for them
    private SourceSet standIn(String name, List<SourceSet> dependencies, Map<String, String> files) throws IOException {
        for (Map.Entry<String, String> e : files.entrySet()) write(name, e.getKey(), e.getValue());
        Path src = root.resolve(name);
        return new SourceSetImpl.Builder().setName(name).setSourceDirectories(List.of(src)).setUri(src.toUri())
                .setDependencies(dependencies).build();
    }

    @DisplayName("an error in a changed file that is parsed twice is reported once")
    @Test
    public void diagnosticsOfAFileParsedTwice() throws IOException {
        String go = "package a;\npublic class Go {\n    public int go(Holder holder) { return 1; }\n}\n";
        SourceSet set = sources(Map.of("a/Root", ROOT, "a/Mid", MID, "a/Holder", HOLDER, "a/Go", go));
        JavaInspector inspector = inspector(set);
        parse(inspector);
        write("a/Mid", MID_WITH_INNER);
        write("a/Go", go.replace("return 1;", "return holder.take(new Mid.Inner());")
                .replace("public class Go {", "public class Go {\n    int n = \"not an int\";"));
        Summary summary = reparse(inspector, Map.of("a.Mid", INVALID, "a.Go", INVALID, "a.Holder", REWIRE), false);
        assertEquals(1, summary.parseWarnings().stream()
                .filter(w -> w.uri() != null && w.uri().toString().endsWith("a/Go.java")).count(),
                "reported: " + summary.parseWarnings());
    }

    @DisplayName("two source sets, the caller in the second; a new file in the first refers to the live types")
    @Test
    public void twoSourceSetsAndANewFile() throws IOException {
        // javac resolves the second set against the class files of the build, which has run after the edit
        twoSourceSets(ClassFiles.BUILD);
    }

    /*
     javac then parses the first set's sources from its class path when it compiles the second. A re-parse of single
     files sets a source path, with which javac no longer looks for sources there: Printer was unresolved, and
     PrinterTest dropped from the result.
     */
    @DisplayName("the same, without class files: the first set's source directory stands in for its class output")
    @Test
    public void twoSourceSetsWithoutClassFiles() throws IOException {
        twoSourceSets(ClassFiles.NONE);
    }

    @DisplayName("the same, with class files that maddi generates: a set is then always scanned as a whole")
    @Test
    public void twoSourceSetsWithGeneratedClassFiles() throws IOException {
        twoSourceSets(ClassFiles.GENERATED);
    }

    private enum ClassFiles {BUILD, GENERATED, NONE}

    private void twoSourceSets(ClassFiles classFiles) throws IOException {
        boolean generate = classFiles == ClassFiles.GENERATED;
        SourceSet main = sources("main", List.of(), Map.of("a/Printer", PRINTER));
        if (classFiles == ClassFiles.NONE) {
            Path src = root.resolve("main");
            main = new SourceSetImpl.Builder().setName("main").setSourceDirectories(List.of(src))
                    .setUri(src.toUri()).build();
        }
        SourceSet test = sources("test", List.of(main), Map.of("a/PrinterTest", PRINTER_TEST,
                "a/PrinterSuite", PRINTER_SUITE));
        if (classFiles == ClassFiles.BUILD) build("a/Printer");
        JavaInspector inspector = new JavaInspectorImpl(true, false);
        if (generate) inspector.setGeneratedClassesDirectory(root.resolve("generated"));
        inspector.initialize(configuration(main, test));
        ParseResult before = parse(inspector);

        write("main", "a/Printer", PRINTER_WITH_STRING);
        write("main", "a/Extra", "package a;\npublic class Extra {\n"
                                 + "    public int go(Printer printer) { return printer.print(\"extra\"); }\n}\n");
        // with GENERATED for the cold parse only
        if (classFiles != ClassFiles.NONE) build("a/Printer", "a/Extra");
        inspector.reloadSources(configuration(main, test), Map.of());
        Summary summary = reparse(inspector, Map.of("a.Printer", INVALID, "a.PrinterTest", REWIRE,
                "a.PrinterSuite", REWIRE), true);
        ParseResult after = summary.parseResult();
        assertEquals(List.of("a.Printer.print(String)"), calls(after, "a.PrinterTest"));
        assertEquals(List.of("a.Printer.print(String)"), calls(after, "a.Extra"));
        assertEquals(generate, parsedAgain(before, after, "a.PrinterSuite"));
        assertEquals(generate ? Set.of("a.PrinterTest", "a.PrinterSuite") : Set.of("a.PrinterTest"),
                names(summary.dependentsParsedAgain()));
        assertAsCold(inspector, after, main, test);
    }

    @DisplayName("errors in a changed file, and in a type parsed again, are both in the one summary, once")
    @Test
    public void diagnosticsOfEveryRound() throws IOException {
        SourceSet set = sources(Map.of("a/Printer", PRINTER, "a/PrinterTest", PRINTER_TEST));
        JavaInspector inspector = inspector(set);
        parse(inspector);
        // int print(Object) becomes String print(Object): PrinterTest.run no longer compiles
        write("a/Printer", PRINTER.replace("public int print(Object o) { return 1; }",
                "int n = \"not an int\";\n    public String print(Object o) { return \"\"; }"));
        Summary summary = reparse(inspector, Map.of("a.Printer", INVALID, "a.PrinterTest", REWIRE), false);
        for (String file : List.of("a/Printer.java", "a/PrinterTest.java")) {
            assertEquals(1, summary.parseWarnings().stream()
                    .filter(w -> w.uri() != null && w.uri().toString().endsWith(file)).count(),
                    file + " has one error; reported: " + summary.parseWarnings());
        }
    }

    @DisplayName("a file with two types, one affected: both come from the file that was parsed again")
    @Test
    public void twoTypesInOneFile() throws IOException {
        SourceSet set = sources(Map.of("a/Printer", PRINTER, "a/PrinterTest", PRINTER_TEST
                + "class Second {\n    String name(PrinterTest test) { return test.toString(); }\n}\n"));
        JavaInspector inspector = inspector(set);
        ParseResult before = parse(inspector);
        write("a/Printer", PRINTER_WITH_STRING);
        Summary summary = reparse(inspector, Map.of("a.Printer", INVALID, "a.PrinterTest", REWIRE,
                "a.Second", REWIRE), true);
        assertTrue(parsedAgain(before, summary.parseResult(), "a.Second"));
        assertEquals(Set.of("a.PrinterTest", "a.Second"), names(summary.dependentsParsedAgain()));
        assertAsCold(inspector, summary.parseResult(), set);
    }

    /*
     CodeLaser/maddi#296: the re-parse makes a new object of a type that the caller left UNCHANGED, because of what it
     shares a file or a source set with. The caller cannot know, so its users come in as UNCHANGED too; they must follow.
     */
    private static final String SECOND = "class Second {\n    int two() { return 2; }\n}\n";
    private static final String K = "package a;\npublic class K {\n    int k(Second s) { return s.two(); }\n}\n";
    // uses K, and through it Second, which it does not name
    private static final String USES_K = "package a;\npublic class UsesK {\n    int u(K k) { return k.k(null); }\n}\n";
    private static final String UNRELATED = "package a;\npublic class Unrelated {\n}\n";

    @DisplayName("a dependent's file is parsed again, with a second type in it: the users of that type are rewired")
    @Test
    public void usersOfATypeInTheSameFile() throws IOException {
        SourceSet set = sources(Map.of("a/Printer", PRINTER, "a/PrinterTest", PRINTER_TEST + SECOND, "a/K", K,
                "a/UsesK", USES_K, "a/Unrelated", UNRELATED));
        JavaInspector inspector = inspector(set);
        ParseResult before = parse(inspector);
        write("a/Printer", PRINTER_WITH_STRING);
        Summary summary = reparse(inspector, Map.of("a.Printer", INVALID, "a.PrinterTest", REWIRE), true);
        ParseResult after = summary.parseResult();
        assertRewired(inspector, before, after, "a.K", "a.UsesK");
        assertSame(before.findType("a.Unrelated"), after.findType("a.Unrelated"));
        assertEquals(Set.of("a.PrinterTest", "a.Second"), names(summary.dependentsParsedAgain()));
        assertAsCold(inspector, after, set);
    }

    @DisplayName("the edited file has a second type; its declaration changes too: its user is parsed again")
    @Test
    public void userOfAChangedTypeInTheSameFile() throws IOException {
        SourceSet set = sources(Map.of("a/PrinterTest", "package a;\npublic class PrinterTest {\n}\n" + SECOND,
                "a/K", K, "a/UsesK", USES_K));
        JavaInspector inspector = inspector(set);
        ParseResult before = parse(inspector);
        write("a/PrinterTest", "package a;\npublic class PrinterTest {\n    int i;\n}\n" + SECOND.replace("int two()", "short two()"));
        Summary summary = reparse(inspector, Map.of("a.PrinterTest", INVALID), true);
        ParseResult after = summary.parseResult();
        assertEquals(Set.of("a.K"), names(summary.dependentsParsedAgain()));
        assertRewired(inspector, before, after, "a.UsesK");
        assertAsCold(inspector, after, set);
    }

    @DisplayName("a changed file uses a type from a file of another name, which javac does not find by itself")
    @Test
    public void changedFileUsesATypeFromAFileOfAnotherName() throws IOException {
        SourceSet set = sources(Map.of("a/PrinterTest", PRINTER_TEST + SECOND, "a/Printer", PRINTER, "a/K", K,
                "a/Unrelated", UNRELATED));
        JavaInspector inspector = inspector(set);
        ParseResult before = parse(inspector);
        write("a/K", K.replace("return s.two();", "return s.two() + 1;"));
        write("a/Unrelated", UNRELATED.replace("{\n", "{\n    Second first; // its first use here\n"));
        ParseResult after = reparse(inspector, Map.of("a.K", INVALID, "a.Unrelated", INVALID), true).parseResult();
        assertSame(before.findType("a.Second"), after.findType("a.Second"));
        assertSame(before.findType("a.PrinterTest"), after.findType("a.PrinterTest"));
        assertAsCold(inspector, after, set);
    }

    @DisplayName("the new object is scanned against its user's old one, in both directions")
    @Test
    public void mutualReferenceWithAnUnchangedType() throws IOException {
        SourceSet set = sources(Map.of("a/PrinterTest", "package a;\npublic class PrinterTest {\n    K k;\n}\n" + SECOND,
                "a/K", K));
        JavaInspector inspector = inspector(set);
        parse(inspector);
        write("a/PrinterTest", "package a;\npublic class PrinterTest {\n    K k = new K();\n}\n" + SECOND);
        ParseResult after = reparse(inspector, Map.of("a.PrinterTest", INVALID), true).parseResult();
        assertAsCold(inspector, after, set);
    }

    @DisplayName("a set with a module descriptor is parsed as a whole: the users of its other types are rewired")
    @Test
    public void usersOfATypeInTheSameSourceSet() throws IOException {
        SourceSet main = standIn("main", List.of(), Map.of("a/Printer", PRINTER,
                "a/Free", "package a;\npublic class Free {\n    public int free() { return 1; }\n}\n",
                "module-info", "module m {\n    exports a;\n}\n"));
        SourceSet test = standIn("test", List.of(main), Map.of(
                "b/U", "package b;\npublic class U {\n    int u(a.Free free) { return free.free(); }\n}\n",
                "b/V", "package b;\npublic class V {\n    int v(U u) { return u.u(null); }\n}\n",
                "b/W", "package b;\npublic class W {\n}\n"));
        JavaInspector inspector = inspector(main, test);
        ParseResult before = parse(inspector);
        write("main", "a/Printer", PRINTER.replace("return 1;", "return 3;"));
        ParseResult after = reparse(inspector, Map.of("a.Printer", INVALID), true).parseResult();
        assertNotSame(before.findType("a.Free"), after.findType("a.Free"), "the whole set is parsed");
        assertRewired(inspector, before, after, "b.U", "b.V");
        assertSame(before.findType("b.W"), after.findType("b.W"));
        assertAsCold(inspector, after, main, test);
    }

    @DisplayName("a set with one type to rewire is copied as a whole: the users of its other types are rewired")
    @Test
    public void usersOfATypeInARewiredSourceSet() throws IOException {
        SourceSet main = standIn("main", List.of(), Map.of("a/Printer", PRINTER));
        SourceSet middle = standIn("middle", List.of(main), Map.of(
                "b/B", "package b;\npublic class B {\n    int b(a.Printer p) { return p.print(null); }\n}\n",
                "b/Free", "package b;\npublic class Free {\n    public int free() { return 1; }\n}\n"));
        SourceSet last = standIn("last", List.of(middle, main), Map.of(
                "c/U", "package c;\npublic class U {\n    int u(b.Free free) { return free.free(); }\n}\n"));
        JavaInspector inspector = inspector(main, middle, last);
        ParseResult before = parse(inspector);
        write("main", "a/Printer", PRINTER.replace("return 1;", "return 3;"));
        ParseResult after = reparse(inspector, Map.of("a.Printer", INVALID, "b.B", REWIRE), true).parseResult();
        assertRewired(inspector, before, after, "c.U");
        assertAsCold(inspector, after, main, middle, last);
    }

    // ---- helpers

    // new objects, not parsed again, and the rewire's map leads to them
    private static void assertRewired(JavaInspector inspector, ParseResult before, ParseResult after, String... fqns) {
        for (String fqn : fqns) {
            assertNotSame(before.findType(fqn), after.findType(fqn), fqn);
            assertFalse(parsedAgain(before, after, fqn), fqn);
            assertSame(after.findType(fqn), inspector.lastRewireInfoMap().typeInfo(before.findType(fqn)), fqn);
        }
    }

    private static Set<String> names(Set<TypeInfo> types) {
        Set<String> names = new TreeSet<>();
        types.forEach(t -> names.add(t.fullyQualifiedName()));
        return names;
    }

    // a rewired type shares the fingerprint object it was parsed with; a type parsed again has a new one
    private static boolean parsedAgain(ParseResult before, ParseResult after, String fqn) {
        return before.findType(fqn).compilationUnit().fingerPrintOrNull()
               != after.findType(fqn).compilationUnit().fingerPrintOrNull();
    }

    private static List<String> calls(ParseResult parseResult, String fqn) {
        List<String> calls = new ArrayList<>();
        parseResult.findType(fqn).methods().forEach(m -> m.methodBody().visit(e -> {
            if (e instanceof MethodCall mc) calls.add(mc.methodInfo().fullyQualifiedName());
            return true;
        }));
        return calls;
    }

    private static void assertAsCold(JavaInspector warm, ParseResult warmResult, SourceSet... sets) {
        List<String> stale = ReparseOracle.staleReferences(warmResult);
        assertTrue(stale.isEmpty(), "references to outdated objects: " + stale);
        JavaInspector cold = inspector(sets);
        List<String> differences = ReparseOracle.differences(warm, warmResult, null, cold, parse(cold), null);
        assertTrue(differences.isEmpty(), String.join("\n", differences));
    }

    private SourceSet sources(Map<String, String> files) throws IOException {
        return sources("main", List.of(), files);
    }

    private SourceSet sources(String name, List<SourceSet> dependencies, Map<String, String> files)
            throws IOException {
        for (Map.Entry<String, String> e : files.entrySet()) write(name, e.getKey(), e.getValue());
        Path src = root.resolve(name);
        return new SourceSetImpl.Builder().setName(name).setSourceDirectories(List.of(src))
                .setUri(root.resolve(name + "-classes").toUri()).setDependencies(dependencies).build();
    }

    // the build of the main set
    private void build(String... types) throws IOException {
        List<String> arguments = new ArrayList<>(List.of("-d", root.resolve("main-classes").toString()));
        for (String type : types) arguments.add(root.resolve("main").resolve(type + ".java").toString());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, arguments.toArray(String[]::new)));
    }

    private void write(String type, String content) throws IOException {
        write("main", type, content);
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
        return inspector.parse(Map.of(), JavaInspectorImpl.DETAILED_SOURCES).parseResult();
    }

    /** a type not named is UNCHANGED */
    private static Summary reparse(JavaInspector inspector, Map<String, JavaInspector.InvalidationState> states,
                                   boolean failFast) {
        return inspector.parse(Map.of(), new JavaInspector.ParseOptions.Builder().setDetailedSources(true)
                .setFailFast(failFast)
                .setInvalidated(ti -> states.getOrDefault(ti.fullyQualifiedName(), UNCHANGED)).build());
    }
}
