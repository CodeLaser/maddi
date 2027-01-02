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
import java.util.TreeMap;
import java.util.TreeSet;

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
 * A member is added to, removed from or changed in a class: of the files that rely on the class, only those that can
 * notice are parsed again. Those are the files that mention the member's name, and the files with a subclass; and all of
 * them for a change that code can notice without naming the member. Every case ends with {@link ReparseOracle}: the same
 * code as a cold parse of the same files.
 */
public class TestReparseMemberChange {

    private static final String TOOL = """
            package a;
            public class Tool {
                public static final int LIMIT = 3;
                public static int scale(Object o) { return 1; }
                public int size() { return 2; }
                public static class Part {
                    public int weight(Object o) { return 1; }
                }
            }
            """;

    @TempDir
    Path root;

    private static String user(String name, String code) {
        return "package u;\nimport a.Tool;\npublic class " + name + " {\n    " + code + "\n}\n";
    }

    private Map<String, String> files() {
        Map<String, String> files = new TreeMap<>();
        files.put("a/Tool", TOOL);
        files.put("u/Scales", user("Scales", "int use() { return Tool.scale(\"a\"); }"));
        files.put("u/Refers", user("Refers", "java.util.function.Function<String, Integer> f = Tool::scale;"));
        files.put("u/Sizes", user("Sizes", "int use(Tool tool) { return tool.size(); }"));
        files.put("u/Limits", user("Limits", "int use() { return Tool.LIMIT; }"));
        files.put("u/Weighs", user("Weighs", "int use(Tool.Part part) { return part.weight(\"a\"); }"));
        files.put("u/Sub", user("Sub", "static class Inner extends Tool { }"));
        files.put("u/Anonymous", user("Anonymous", "Object use() { return new Tool() { }; }"));
        files.put("u/Links", "package u;\nimport a.Tool;\n/** see {@link Tool#fresh(int)} */\npublic class Links {\n    Tool t;\n}\n");
        return files;
    }

    private void check(String from, String to, String... parsedAgain) throws IOException {
        check(files(), "a.Tool", "a/Tool", TOOL, from, to, parsedAgain);
    }

    // all files but the changed one are to be rewired
    private void check(Map<String, String> files, String type, String file, String source, String from, String to,
                       String... parsedAgain) throws IOException {
        SourceSet set = set("main", List.of(), files);
        JavaInspector inspector = inspector(set);
        ParseResult before = parse(inspector);
        assertTrue(source.contains(from), from);
        write("main", file, source.replace(from, to));
        Map<String, JavaInspector.InvalidationState> states = new TreeMap<>();
        files.keySet().forEach(f -> states.put(f.replace('/', '.'), REWIRE));
        states.put(type, INVALID);
        Summary summary = reparse(inspector, states, true);
        assertParsedAgain(summary, before, parsedAgain);
        for (String f : files.keySet()) {
            String fqn = f.replace('/', '.');
            assertNotSame(before.findType(fqn), summary.parseResult().findType(fqn), fqn + " is a new object");
        }
        assertAsCold(inspector, summary.parseResult(), set);
    }

    private static final String SIZE = "public int size() { return 2; }";

    @DisplayName("a method with a new name: only the subclasses, and the javadoc that was waiting for it")
    @Test
    public void newName() throws IOException {
        check(SIZE, SIZE + "\n    public static int fresh(int i) { return i; }", "u.Anonymous", "u.Links", "u.Sub");
    }

    @DisplayName("an overload: also the files that call or refer to the method of that name")
    @Test
    public void overload() throws IOException {
        check(SIZE, SIZE + "\n    public static int scale(String s) { return 2; }",
                "u.Anonymous", "u.Refers", "u.Scales", "u.Sub");
    }

    @DisplayName("a method's return type")
    @Test
    public void returnType() throws IOException {
        check("public int size() { return 2; }", "public short size() { return 2; }", "u.Anonymous", "u.Sizes", "u.Sub");
    }

    @DisplayName("a method that nobody calls is removed")
    @Test
    public void removed() throws IOException {
        Map<String, String> files = files();
        files.remove("u/Sizes");
        check(files, "a.Tool", "a/Tool", TOOL, SIZE, "", "u.Anonymous", "u.Sub");
    }

    @DisplayName("a constant's value")
    @Test
    public void constant() throws IOException {
        check("LIMIT = 3", "LIMIT = 4", "u.Anonymous", "u.Limits", "u.Sub");
    }

    @DisplayName("a constant that is used in an annotation, a switch, a static import, a javadoc link, an assignment")
    @Test
    public void placesOfAField() throws IOException {
        String tool = "package a;\npublic class Tool {\n    public static final int LIMIT = 3;\n    public static int count;\n"
                      + "    public Tool next;\n    public @interface Max {\n        int value();\n    }\n}\n";
        Map<String, String> files = new TreeMap<>();
        files.put("a/Tool", tool);
        files.put("u/OnType", "package u;\nimport a.Tool;\n@Tool.Max(Tool.LIMIT)\npublic class OnType {\n}\n");
        files.put("u/OnParameter", user("OnParameter", "void use(@Tool.Max(Tool.LIMIT) int i) { }"));
        files.put("u/OnLocal", user("OnLocal", "void use() { @Tool.Max(Tool.LIMIT) int i = 0; }"));
        files.put("u/OnField", user("OnField", "@Tool.Max(Tool.LIMIT) int i;"));
        files.put("u/Switch", user("Switch", "int use(int i) { switch (i) { case Tool.LIMIT: return 1; default: return 2; } }"));
        files.put("u/Imports", "package u;\nimport static a.Tool.LIMIT;\npublic class Imports {\n    int i = LIMIT;\n}\n");
        files.put("u/Star", "package u;\nimport static a.Tool.*;\npublic class Star {\n    int i = LIMIT;\n}\n");
        files.put("u/Link", "package u;\nimport a.Tool;\npublic class Link {\n    /** {@link Tool#LIMIT} */\n    Tool t;\n}\n");
        files.put("u/Other", user("Other", "void use(Tool t) { Tool.count = 3; t.next.next = null; }"));
        check(files, "a.Tool", "a/Tool", tool, "LIMIT = 3", "LIMIT = 4", "u.Imports", "u.Link", "u.OnField", "u.OnLocal",
                "u.OnParameter", "u.OnType", "u.Star", "u.Switch");
        // the last file only
        check(files, "a.Tool", "a/Tool", tool, "public static int count", "public static long count", "u.Other");
        check(files, "a.Tool", "a/Tool", tool, "public Tool next", "public volatile Tool next", "u.Other");
    }

    @DisplayName("a new field that is imported with a star takes over a class name")
    @Test
    public void fieldTakesOverAClassName() throws IOException {
        Map<String, String> files = new TreeMap<>(Map.of("a/Tool", TOOL,
                "u/Text", "package u;\npublic class Text {\n    public static int length() { return 1; }\n}\n",
                "u/User", "package u;\nimport static a.Tool.*;\npublic class User {\n    int use() { return Text.length(); }\n}\n",
                "u/Other", "package u;\nimport static a.Tool.*;\npublic class Other {\n    int use() { return scale(1); }\n}\n"));
        check(files, "a.Tool", "a/Tool", TOOL, SIZE, SIZE + "\n    public static String Text = \"\";", "u.User");
    }

    @DisplayName("a method of a nested class")
    @Test
    public void nested() throws IOException {
        check("public int weight(Object o) { return 1; }",
                "public int weight(Object o) { return 1; }\n        public int weight(String s) { return 2; }",
                "u.Anonymous", "u.Sub", "u.Weighs");
    }

    @DisplayName("a constructor: who calls or refers to it, and the subclasses")
    @Test
    public void constructor() throws IOException {
        Map<String, String> files = files();
        files.put("u/Makes", user("Makes", "Object use() { return new Tool(); }"));
        files.put("u/Supplies", user("Supplies", "java.util.function.Supplier<Tool> s = Tool::new;"));
        files.put("u/MakesPart", user("MakesPart", "Object use() { return new Tool.Part(); }"));
        files.put("u/LinksNew", "package u;\nimport a.Tool;\n/** {@link Tool#Tool(int)} */\npublic class LinksNew {\n    Tool t;\n}\n");
        check(files, "a.Tool", "a/Tool", TOOL, SIZE, SIZE + "\n    public Tool() { }\n    public Tool(int i) { }",
                "u.Anonymous", "u.LinksNew", "u.Makes", "u.Sub", "u.Supplies");
    }

    @DisplayName("a supertype: every user")
    @Test
    public void supertype() throws IOException {
        check("public class Tool {", "public class Tool implements java.io.Serializable {", "u.Anonymous", "u.Limits",
                "u.Links", "u.Refers", "u.Scales", "u.Sizes", "u.Sub", "u.Weighs");
    }

    @DisplayName("close() and iterator(): the try and the for-each that call them without naming them")
    @Test
    public void calledByAStatement() throws IOException {
        String bag = "package a;\npublic class Bag implements AutoCloseable, Iterable<String> {\n"
                     + "    public void close() throws Exception { }\n"
                     + "    public java.util.Iterator<String> iterator() { return null; }\n}\n";
        Map<String, String> files = new TreeMap<>(Map.of("a/Bag", bag,
                "u/Tries", "package u;\npublic class Tries {\n    void use() throws Exception { try (a.Bag b = new a.Bag()) { } }\n}\n",
                "u/Loops", "package u;\npublic class Loops {\n    void use(a.Bag bag) { for (String s : bag) { } }\n}\n",
                "u/Holds", "package u;\npublic class Holds {\n    a.Bag bag;\n}\n"));
        check(files, "a.Bag", "a/Bag", bag, "close() throws Exception", "close()", "u.Tries");
        check(files, "a.Bag", "a/Bag", bag, "public java.util.Iterator<String> iterator()",
                "public java.util.ListIterator<String> iterator()", "u.Loops");
    }

    private static final String ACTION = "package a;\npublic interface Action {\n    int run(int i);\n}\n";

    private static Map<String, String> actionFiles() {
        return new TreeMap<>(Map.of("a/Action", ACTION,
                "u/Lambda", "package u;\npublic class Lambda {\n    a.Action action = i -> i;\n}\n",
                "u/Refers", "package u;\npublic class Refers {\n    a.Action action = Math::abs;\n}\n",
                "u/SubAction", "package u;\npublic interface SubAction extends a.Action {\n}\n",
                "u/SubLambda", "package u;\npublic class SubLambda {\n    SubAction action = i -> i;\n}\n",
                "u/Implements", "package u;\npublic class Implements implements a.Action {\n"
                                + "    public int run(int i) { return i; }\n}\n",
                "u/Calls", "package u;\npublic class Calls {\n    int use(a.Action action) { return action.run(1); }\n}\n",
                "u/Holds", "package u;\npublic class Holds {\n    a.Action action;\n}\n"));
    }

    @DisplayName("a default method of an interface: the lambdas and the subtypes")
    @Test
    public void defaultMethod() throws IOException {
        check(actionFiles(), "a.Action", "a/Action", ACTION, "int run(int i);",
                "int run(int i);\n    default int twice(int i) { return run(run(i)); }",
                "u.Implements", "u.Lambda", "u.Refers", "u.SubAction", "u.SubLambda");
    }

    @DisplayName("the type of the abstract method: also who calls it")
    @Test
    public void abstractMethod() throws IOException {
        check(actionFiles(), "a.Action", "a/Action", ACTION, "int run(int i);", "int run(int i) throws RuntimeException;",
                "u.Calls", "u.Implements", "u.Lambda", "u.Refers", "u.SubAction", "u.SubLambda");
    }

    @DisplayName("a second abstract method: the lambda no longer compiles, and that is reported")
    @Test
    public void functionalInterface() throws IOException {
        SourceSet set = set("main", List.of(), Map.of("a/Action", ACTION,
                "u/Lambda", "package u;\npublic class Lambda {\n    a.Action action = i -> i;\n}\n"));
        JavaInspector inspector = inspector(set);
        ParseResult before = parse(inspector);
        write("main", "a/Action", ACTION.replace("int run(int i);", "int run(int i);\n    int stop();"));
        Summary summary = reparse(inspector, Map.of("a.Action", INVALID, "u.Lambda", REWIRE), false);
        assertParsedAgain(summary, before, "u.Lambda");
        assertTrue(summary.haveErrors() || !summary.parseWarnings().isEmpty(), "reported");
    }

    @DisplayName("an interface with two abstract methods: no lambda of it, but one of a sub-interface that implements a method")
    @Test
    public void notFunctional() throws IOException {
        String clock = "package a;\npublic interface Clock {\n    long now();\n    long tick();\n}\n";
        Map<String, String> files = new TreeMap<>(Map.of("a/Clock", clock,
                "u/SubClock", "package u;\npublic interface SubClock extends a.Clock {\n    default long tick() { return 1; }\n}\n",
                "u/SubLambda", "package u;\npublic class SubLambda {\n    SubClock clock = () -> 3;\n}\n",
                "u/Runs", "package u;\npublic class Runs {\n    a.Clock clock;\n    Runnable r = () -> { };\n    Runnable s = System::gc;\n}\n"));
        check(files, "a.Clock", "a/Clock", clock, "long tick();",
                "long tick();\n    default long twice() { return 2 * now(); }", "u.SubClock", "u.SubLambda");
    }

    @DisplayName("a lambda is an argument of an overloaded method: whether Action can be its type decides which one is called")
    @Test
    public void overloadedWithLambda() throws IOException {
        String two = ACTION.replace("int run(int i);", "int run(int i);\n    int stop();");
        Map<String, String> files = new TreeMap<>(Map.of("a/Action", two,
                "u/Takes", "package u;\npublic class Takes {\n    static int take(a.Action a) { return 1; }\n"
                           + "    static int take(Object o) { return 2; }\n"
                           + "    static int take(java.util.function.IntUnaryOperator o) { return 3; }\n}\n",
                "u/Passes", "package u;\npublic class Passes {\n    a.Action action;\n    int use() { return Takes.take(i -> i); }\n}\n"));
        SourceSet set = set("main", List.of(), files);
        JavaInspector inspector = inspector(set);
        ParseResult before = parse(inspector);
        write("main", "a/Action", ACTION);
        Summary summary = reparse(inspector, Map.of("a.Action", INVALID, "u.Takes", REWIRE, "u.Passes", REWIRE), false);
        assertParsedAgain(summary, before, "u.Passes");
    }

    @DisplayName("no lambda can be a Clock, before or after, but one can be its sub-interface now, which decides the overload")
    @Test
    public void overloadedWithLambdaOfSubInterface() throws IOException {
        String clock = "package a;\npublic interface Clock {\n    int now(int i);\n    int then(int i);\n    int tick(int i);\n}\n";
        Map<String, String> files = new TreeMap<>(Map.of("a/Clock", clock,
                "u/SubClock", "package u;\npublic interface SubClock extends a.Clock, java.util.function.IntUnaryOperator {\n"
                              + "    default int now(int i) { return i; }\n    default int then(int i) { return i; }\n}\n",
                "u/Takes", "package u;\npublic class Takes {\n    static int take(SubClock c) { return 1; }\n"
                           + "    static int take(java.util.function.IntUnaryOperator o) { return 2; }\n}\n",
                "u/Passes", "package u;\npublic class Passes {\n"
                            + "    int lambda() { return Takes.take(i -> i); }\n"
                            + "    int reference() { return Takes.take(Math::abs); }\n}\n"));
        SourceSet set = set("main", List.of(), files);
        JavaInspector inspector = inspector(set);
        ParseResult before = parse(inspector);
        assertEquals("java.util.function.IntUnaryOperator", taken(before, "lambda"));
        write("main", "a/Clock", clock.replace("    int tick(int i);\n", ""));
        Summary summary = reparse(inspector, Map.of("a.Clock", INVALID, "u.SubClock", REWIRE, "u.Takes", REWIRE,
                "u.Passes", REWIRE), true);
        assertParsedAgain(summary, before, "u.Passes", "u.SubClock");
        assertEquals("u.SubClock", taken(summary.parseResult(), "lambda"));
        assertEquals("u.SubClock", taken(summary.parseResult(), "reference"));
        assertAsCold(inspector, summary.parseResult(), set);
    }

    @DisplayName("CodeLaser/maddi#325: the other overloads of constructors, and of a method that a subclass overloads")
    @Test
    public void otherPlacesOfAnOverload() throws IOException {
        String clock = "package a;\npublic interface Clock {\n    int now(int i);\n    int then(int i);\n    int tick(int i);\n}\n";
        String operator = "java.util.function.IntUnaryOperator";
        Map<String, String> files = new TreeMap<>(Map.of("a/Clock", clock,
                "u/SubClock", "package u;\npublic interface SubClock extends a.Clock, " + operator + " {\n"
                              + "    default int now(int i) { return i; }\n    default int then(int i) { return i; }\n}\n",
                "u/Base", "package u;\npublic class Base {\n    public Base(" + operator + " o) { }\n"
                          + "    public Base(SubClock c) { }\n    public int take(" + operator + " o) { return 2; }\n}\n",
                "u/Low", "package u;\npublic class Low extends Base {\n    public Low() { super((" + operator + ") null); }\n"
                         + "    public int take(SubClock c) { return 1; }\n}\n",
                "u/OnLow", "package u;\npublic class OnLow {\n    int use(Low low, boolean b) { return low.take((b ? i -> i : i -> 2)); }\n}\n",
                "u/Makes", "package u;\npublic class Makes {\n    Object use() { return new Base(i -> i); }\n}\n",
                "u/Anonymous", "package u;\npublic class Anonymous {\n    Object use() { return new Base(i -> i) { }; }\n}\n",
                "u/Super", "package u;\npublic class Super extends Base {\n    public Super() { super(i -> i); }\n}\n",
                "u/Casts", "package u;\npublic class Casts {\n    Object use() { return new Base((" + operator + ") i -> i); }\n}\n",
                "u/NoLambda", "package u;\npublic class NoLambda {\n    Object use(" + operator + " o) { return new Base(o); }\n}\n"));
        SourceSet set = set("main", List.of(), files);
        JavaInspector inspector = inspector(set);
        ParseResult before = parse(inspector);
        write("main", "a/Clock", clock.replace("    int tick(int i);\n", ""));
        Map<String, JavaInspector.InvalidationState> states = new TreeMap<>();
        files.keySet().forEach(f -> states.put(f.replace('/', '.'), REWIRE));
        states.put("a.Clock", INVALID);
        Summary summary = reparse(inspector, states, true);
        assertParsedAgain(summary, before, "u.Anonymous", "u.Makes", "u.OnLow", "u.SubClock", "u.Super");
        assertAsCold(inspector, summary.parseResult(), set);
    }

    // the type of the parameter of the 'take' that is called: the printed text is the same for both
    private static String taken(ParseResult parseResult, String method) {
        List<String> types = new ArrayList<>();
        parseResult.findType("u.Passes").findUniqueMethod(method, 0).methodBody().visit(e -> {
            if (e instanceof MethodCall mc && "take".equals(mc.methodInfo().name())) {
                types.add(mc.methodInfo().parameters().getFirst().parameterizedType().typeInfo().fullyQualifiedName());
            }
            return true;
        });
        assertEquals(1, types.size());
        return types.getFirst();
    }

    @DisplayName("a constant in an annotation of a type, which holds its value and not its name")
    @Test
    public void typeAnnotation() throws IOException {
        String tool = "package a;\nimport java.lang.annotation.*;\npublic class Tool {\n    public static final int LIMIT = 3;\n"
                      + "    public int size() { return 2; }\n"
                      + "    @Target(ElementType.TYPE_USE)\n    public @interface Max {\n        int value() default 1;\n    }\n}\n";
        Map<String, String> files = new TreeMap<>();
        files.put("a/Tool", tool);
        files.put("u/OnField", user("OnField", "java.util.List<@Tool.Max(Tool.LIMIT) String> list;"));
        files.put("u/InBody", user("InBody", "void use() { var l = new java.util.ArrayList<@Tool.Max(Tool.LIMIT) String>(); }"));
        files.put("u/NoValue", user("NoValue", "java.util.List<@Tool.Max String> list;"));
        check(files, "a.Tool", "a/Tool", tool, "LIMIT = 3", "LIMIT = 4", "u.InBody", "u.OnField");
        // not a constant: nobody
        check(files, "a.Tool", "a/Tool", tool, "int size() { return 2; }", "long size() { return 2; }");
    }

    @DisplayName("a static method of an interface: only who mentions it, and the subtypes")
    @Test
    public void staticInterfaceMethod() throws IOException {
        check(actionFiles(), "a.Action", "a/Action", ACTION, "int run(int i);",
                "int run(int i);\n    static Action same() { return i -> i; }", "u.Implements", "u.SubAction");
    }

    @DisplayName("a constant of an enum: who switches")
    @Test
    public void enumConstant() throws IOException {
        String color = "package a;\npublic enum Color {\n    RED, GREEN;\n}\n";
        Map<String, String> files = new TreeMap<>(Map.of("a/Color", color,
                "u/Old", "package u;\nimport a.Color;\npublic class Old {\n    int use(Color c) {\n"
                         + "        switch (c) {\n            case RED: return 1;\n            default: return 2;\n        }\n    }\n}\n",
                "u/Arrow", "package u;\nimport a.Color;\npublic class Arrow {\n    void use(Color c) {\n"
                           + "        switch (c) {\n            case RED -> use(null);\n            default -> { }\n        }\n    }\n}\n",
                "u/Yields", "package u;\nimport a.Color;\npublic class Yields {\n"
                            + "    int use(Color c) { return switch (c) { case RED -> 1; default -> 2; }; }\n}\n",
                "u/Names", "package u;\nimport a.Color;\npublic class Names {\n    Color c = Color.GREEN;\n}\n",
                "u/Holds", "package u;\nimport a.Color;\npublic class Holds {\n    Color c;\n}\n"));
        check(files, "a.Color", "a/Color", color, "RED, GREEN", "RED, GREEN, BLUE", "u.Arrow", "u.Old", "u.Yields");
    }

    @DisplayName("a component of a record: every user")
    @Test
    public void record() throws IOException {
        String point = "package a;\npublic record Point(int x) {\n}\n";
        check(Map.of("a/Point", point, "u/Holds", "package u;\npublic class Holds {\n    a.Point p;\n}\n"),
                "a.Point", "a/Point", point, "int x", "int x, int y", "u.Holds");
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
