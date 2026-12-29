package io.codelaser.maddi.inspection.openjdk;

import static io.codelaser.maddi.inspection.api.integration.JavaInspector.InvalidationState.*;
import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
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
import io.codelaser.maddi.run.rewire.ReparseOracle;

/**
 * What Lombok generates also depends on the lombok.config files above a class. When one changes, the reload reports the
 * unchanged files below it that use Lombok: a re-parse of single files does not generate their members again otherwise.
 */
public class TestReparseLombokConfig {
    private static final String CHAIN = "lombok.accessors.chain = true\n";
    private static final String PLAIN = "package a;\npublic class Plain {\n    int one() { return 1; }\n}\n";

    @TempDir
    Path project;

    private Path root;
    private InputConfiguration configuration;
    private JavaInspector inspector;
    private ParseResult current;

    @BeforeEach
    public void before() throws IOException {
        root = project.resolve("src");
        write("src/a/Customer.java", "package a;\n@lombok.Data\npublic class Customer {\n    private String name;\n}\n");
        write("src/b/Item.java", "package b;\n@lombok.Data\npublic class Item {\n    private String name;\n}\n");
        write("src/a/Order.java", "package a;\npublic class Order {\n    void set(Customer c) { c.setName(\"x\"); }\n}\n");
        write("src/a/Plain.java", PLAIN);
        SourceSet lombok = LombokJar.sourceSet(SourceSetImpl.javaBase());
        SourceSet main = new SourceSetImpl.Builder().setName("main").setSourceDirectories(List.of(root))
                .setUri(root.toUri()).setDependencies(List.of(lombok)).build();
        configuration = new InputConfigurationImpl.Builder().addSourceSets(main)
                .addClassPath(InputConfigurationImpl.DEFAULT_MODULES).addClassPathParts(lombok).build();
    }

    private void write(String file, String content) throws IOException {
        Path path = project.resolve(file);
        Files.createDirectories(path.getParent());
        Files.writeString(path, content);
    }

    private JavaInspector inspector() throws IOException {
        JavaInspector javaInspector = new JavaInspectorImpl(true, false);
        javaInspector.initialize(configuration);
        return javaInspector;
    }

    private static JavaInspector.ParseOptions.Builder options() {
        return new JavaInspector.ParseOptions.Builder().setFailFast(true).setDetailedSources(true).setLombok(true);
    }

    private void parse() throws IOException {
        inspector = inspector();
        current = inspector.parse(Map.of(), options().build()).parseResult();
    }

    /** the names of the types reported as changed; Order uses Customer, and is rewired with it */
    private Set<String> reparse() throws IOException {
        Set<TypeInfo> changed = inspector.reloadSources(configuration, Map.of()).sourceHasChanged();
        Set<String> names = changed.stream().map(TypeInfo::fullyQualifiedName).collect(Collectors.toSet());
        current = inspector.parse(Map.of(), options().setInvalidated(t -> changed.contains(t) ? INVALID
                : names.contains("a.Customer") && "a.Order".equals(t.fullyQualifiedName()) ? REWIRE : UNCHANGED)
                .build()).parseResult();
        JavaInspector cold = inspector();
        assertEquals(List.of(), ReparseOracle.differences(inspector, current, null, cold,
                cold.parse(Map.of(), options().build()).parseResult(), null));
        assertEquals(Set.of(), inspector.reloadSources(configuration, Map.of()).sourceHasChanged(), "reported once");
        return names;
    }

    /** with chain = true, a setter returns its object */
    private boolean chained(String type) {
        return !current.findType(type).findUniqueMethod("setName", 1).returnType().isVoid();
    }

    @DisplayName("a lombok.config above the source directory is added, edited and removed; one other file is edited too")
    @Test
    public void aboveTheSources() throws IOException {
        parse();
        assertFalse(chained("a.Customer"));
        write("lombok.config", CHAIN);
        write("src/a/Plain.java", PLAIN.replace("return 1", "return 2"));
        assertEquals(Set.of("a.Customer", "b.Item", "a.Plain"), reparse());
        assertTrue(chained("a.Customer"));
        write("lombok.config", CHAIN.replace("true", "false"));
        assertEquals(Set.of("a.Customer", "b.Item"), reparse());
        assertFalse(chained("a.Customer"));
        write("lombok.config", CHAIN);
        reparse();
        assertTrue(chained("b.Item"));
        Files.delete(project.resolve("lombok.config"));
        reparse();
        assertFalse(chained("b.Item"));
    }

    @DisplayName("the lombok.config of one package: the classes of another one keep their objects")
    @Test
    public void inOnePackage() throws IOException {
        write("src/a/lombok.config", CHAIN);
        parse();
        assertTrue(chained("a.Customer"));
        TypeInfo item = current.findType("b.Item");
        write("src/a/lombok.config", "");
        assertEquals(Set.of("a.Customer"), reparse());
        assertFalse(chained("a.Customer"));
        assertSame(item, current.findType("b.Item"));
    }

    @DisplayName("the lombok.config did not change: only the edited file is reported")
    @Test
    public void unchanged() throws IOException {
        write("lombok.config", CHAIN);
        parse();
        TypeInfo customer = current.findType("a.Customer");
        write("src/a/Plain.java", PLAIN.replace("return 1", "return 2"));
        assertEquals(Set.of("a.Plain"), reparse());
        assertSame(customer, current.findType("a.Customer"));
    }
}
