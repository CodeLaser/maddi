package io.codelaser.maddi.inspection.openjdk;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Stream;

import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.statement.ReturnStatement;
import io.codelaser.maddi.cst.api.variable.FieldReference;
import io.codelaser.maddi.inspection.api.integration.JavaInspector;
import io.codelaser.maddi.inspection.api.parser.Summary;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * A type that a source set has as a class file only: an annotation processor wrote it, and its source is not in the
 * set's source directories. A set depending on that one refers to it, and javac takes it from the class directory.
 * <p>
 * Found on quarkus ({@code PanacheEntity_}, {@code WithId_}): "Cannot map javac's type ... registered copies: []".
 * It failed without a jar from the start; with the project's own jar on the class path, the jar hid it until the
 * class directories came first ({@link TestSourceSetBeforeJar}).
 */
public class TestGeneratedClassOfSourceSet {

    @TempDir
    Path root;

    private Path mainSrc;
    private Path mainClasses;
    private JavaInspector javaInspector;

    /* main: a.b.Base, from source; a.b.Gen, whose source is elsewhere, and refers to Base */
    @BeforeEach
    public void compileMain() throws IOException {
        Path gen = write("gen-src", "a/b/Gen.java", """
                package a.b;
                public class Gen {
                    public static volatile String ID;
                    public static class Inner { public Base base() { return new Base(); } }
                }
                """);
        Path base = write("main-src", "a/b/Base.java",
                "package a.b; public class Base { public String name() { return \"base\"; } }");
        mainSrc = root.resolve("main-src");
        mainClasses = Files.createDirectories(root.resolve("main-classes"));
        compile(List.of(base, gen), mainClasses);
    }

    private static final String USER = """
            package c.d;
            import a.b.Gen;
            public class User {
                String s() { return Gen.ID; }
                a.b.Base base() { return new Gen.Inner().base(); }
            }
            """;

    @DisplayName("no jar: from the class directory")
    @Test
    public void noJar() throws IOException {
        assertLoaded(parse(USER, null));
    }

    @DisplayName("main's own jar is on the class path too: still from the class directory, which comes first")
    @Test
    public void withJar() throws IOException {
        Path jar = root.resolve("main-1.0.jar");
        pack(mainClasses, jar);
        assertLoaded(parse(USER, jar));
    }

    private void assertLoaded(Summary summary) {
        assertFalse(summary.haveErrors(), () -> messages(summary).toString());
        TypeInfo user = summary.parseResult().findType("c.d.User");
        TypeInfo gen = ((ReturnStatement) user.findUniqueMethod("s", 0).methodBody().statements().getFirst())
                .expression().variableStreamDescend()
                .filter(v -> v instanceof FieldReference)
                .map(v -> ((FieldReference) v).fieldInfo().owner())
                .findFirst().orElseThrow();
        assertEquals("a.b.Gen", gen.fullyQualifiedName());
        SourceSet set = gen.compilationUnit().sourceSet();
        assertEquals("main[classes]", set.name());
        assertTrue(set.externalLibrary(), "a compiled type: it has no bodies to analyze");
        assertTrue(gen.compilationUnit().uri().getPath().endsWith("/main-classes/a/b/Gen.class"));
        // what the compiled type refers to is the source set's own, parsed type
        MethodInfo base = gen.findSubType("Inner").findUniqueMethod("base", 0);
        assertSame(summary.parseResult().findType("a.b.Base"), base.returnType().typeInfo());
        assertSame(base.returnType().typeInfo(), user.findUniqueMethod("base", 0).returnType().typeInfo());
    }

    /* its class file does not stand in for it silently: the source would be a second definition once it is read */
    @DisplayName("a class file with a source in the set's own directories is not taken for a generated one")
    @Test
    public void sourceNotRead() throws IOException {
        write("test-src", "c/d/User.java", "package c.d; class User { String n(a.b.Base base) { return base.name(); } }");
        SourceSet main = new SourceSetImpl.Builder().setName("main").setSourceDirectories(List.of(mainSrc))
                .setUri(mainClasses.toUri()).setRestrictToPackages(Set.of("other")).build();
        Summary summary = parse(new InputConfigurationImpl.Builder().addSourceSets(main,
                sourceSet("test", root.resolve("test-src"), root.resolve("test-classes"), List.of(main))));
        assertTrue(summary.haveErrors());
        assertTrue(messages(summary).toString().contains("Cannot map javac's type 'a.b.Base'"),
                () -> messages(summary).toString());
    }

    @DisplayName("another set's directory whose name starts the same is another directory")
    @Test
    public void directoryNamePrefix() throws IOException {
        Path other = Files.createDirectories(root.resolve("main-classes-2"));
        Files.createDirectories(other.resolve("a/b"));
        Files.move(mainClasses.resolve("a/b/Gen.class"), other.resolve("a/b/Gen.class"));
        Files.move(mainClasses.resolve("a/b/Gen$Inner.class"), other.resolve("a/b/Gen$Inner.class"));
        SourceSet main = sourceSet("main", mainSrc, mainClasses, List.of());
        SourceSet second = sourceSet("second", Files.createDirectories(root.resolve("second-src")), other,
                List.of(main));
        write("test-src", "c/d/User.java", USER);
        SourceSet test = sourceSet("test", root.resolve("test-src"), root.resolve("test-classes"),
                List.of(main, second));
        Summary summary = parse(new InputConfigurationImpl.Builder().addSourceSets(main, second, test));
        assertFalse(summary.haveErrors(), () -> messages(summary).toString());
        assertEquals("second[classes]", javaInspector.compiledTypesManager()
                .getOrLoad("a.b.Gen", test).compilationUnit().sourceSet().name());
    }

    private Summary parse(String user, Path jar) throws IOException {
        write("test-src", "c/d/User.java", user);
        SourceSet main = sourceSet("main", mainSrc, mainClasses, List.of());
        InputConfigurationImpl.Builder builder = new InputConfigurationImpl.Builder();
        List<SourceSet> dependencies = new ArrayList<>();
        if (jar != null) {
            SourceSet lib = new SourceSetImpl.Builder().setName(jar.getFileName().toString())
                    .setSourceDirectories(List.of()).setUri(jar.toUri())
                    .setLibrary(true).setExternalLibrary(true).build();
            builder.addClassPathParts(lib);
            dependencies.add(lib);
        }
        dependencies.add(main);
        return parse(builder.addSourceSets(main,
                sourceSet("test", root.resolve("test-src"), root.resolve("test-classes"), dependencies)));
    }

    private Summary parse(InputConfigurationImpl.Builder builder) throws IOException {
        javaInspector = new JavaInspectorImpl(true, false);
        javaInspector.initialize(builder.addClassPath(InputConfigurationImpl.DEFAULT_MODULES).build());
        return javaInspector.parse(Map.of(), new JavaInspector.ParseOptions.Builder().setFailFast(false).build());
    }

    private static SourceSet sourceSet(String name, Path sources, Path classes, List<SourceSet> dependencies) {
        return new SourceSetImpl.Builder().setName(name).setSourceDirectories(List.of(sources))
                .setUri(classes.toUri()).setDependencies(dependencies).build();
    }

    private Path write(String directory, String file, String content) throws IOException {
        Path path = root.resolve(directory).resolve(file);
        Files.createDirectories(path.getParent());
        return Files.writeString(path, content);
    }

    private static List<String> messages(Summary summary) {
        return Stream.concat(summary.parseExceptions().stream(), summary.parseWarnings().stream())
                .map(e -> String.valueOf(e.getMessage())).toList();
    }

    private static void pack(Path classes, Path archive) throws IOException {
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(archive));
             Stream<Path> files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                out.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, out);
                out.closeEntry();
            }
        }
    }

    private static void compile(List<Path> files, Path outputDir) throws IOException {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        try (StandardJavaFileManager fm = compiler.getStandardFileManager(null, null, null)) {
            fm.setLocation(StandardLocation.CLASS_OUTPUT, List.of(outputDir.toFile()));
            Iterable<? extends JavaFileObject> units = fm.getJavaFileObjectsFromPaths(files);
            assertTrue(compiler.getTask(null, fm, null, List.of(), null, units).call(), "could not compile");
        }
    }
}
