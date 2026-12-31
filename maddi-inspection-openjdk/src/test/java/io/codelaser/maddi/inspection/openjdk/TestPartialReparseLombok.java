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
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.inspection.api.integration.JavaInspector;
import io.codelaser.maddi.inspection.api.parser.ParseResult;
import io.codelaser.maddi.inspection.api.parser.Summary;
import io.codelaser.maddi.inspection.api.resource.InputConfiguration;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;
import io.codelaser.maddi.run.rewire.ReparseOracle;

/**
 * A re-parse of single files in a source set that uses Lombok. The changed file calls what Lombok generates in files
 * that did not change, so Lombok runs over those too; they are not scanned, and their types keep their objects. Every
 * re-parse is compared with a cold parse of the same files.
 */
public class TestPartialReparseLombok {
    private static final String CUSTOMER = "package a;\nimport lombok.Getter;\n@Getter\npublic class Customer {\n"
                                           + "    private String name;\n}\n";
    private static final String ORDER = "package a;\npublic class Order {\n"
                                        + "    public String who(Customer c) { return c.getName(); }\n}\n";
    private static final String SERVICE = "package a;\npublic class Service {\n    public int one() { return 1; }\n}\n";
    // Lombok gives it the methods of Service
    private static final String FACADE = "package a;\npublic class Facade {\n"
                                         + "    @lombok.experimental.Delegate\n    private Service service;\n}\n";

    @TempDir
    Path root;

    private InputConfiguration configuration;
    private JavaInspector inspector;
    private ParseResult current;

    @BeforeEach
    public void before() throws IOException {
        write("Customer", CUSTOMER);
        write("Order", ORDER);
        write("Service", SERVICE);
        write("Facade", FACADE);
        write("UsesFacade", "package a;\npublic class UsesFacade {\n    int u(Facade f) { return f.one(); }\n}\n");
        write("Base", "package a;\n@lombok.experimental.SuperBuilder\npublic class Base {\n    private int x;\n}\n");
        write("Sub", "package a;\n@lombok.experimental.SuperBuilder\npublic class Sub extends Base {\n    private int y;\n}\n");
        write("Build", "package a;\npublic class Build {\n    Sub b() { return Sub.builder().x(1).y(2).build(); }\n}\n");
        write("Log", "package a;\n@lombok.extern.java.Log\npublic class Log {\n    void go() { log.info(\"x\"); }\n}\n");
        SourceSet lombok = LombokJar.sourceSet(SourceSetImpl.javaBase());
        SourceSet main = new SourceSetImpl.Builder().setName("main").setSourceDirectories(List.of(root))
                .setUri(root.toUri()).setDependencies(List.of(lombok)).build();
        configuration = new InputConfigurationImpl.Builder().addSourceSets(main)
                .addClassPath(InputConfigurationImpl.DEFAULT_MODULES).addClassPathParts(lombok).build();
        inspector = inspector();
        current = inspector.parse(Map.of(), options().build()).parseResult();
        assertNotNull(current.findType("a.Customer").findUniqueMethod("getName", 0), "the premise: Lombok runs");
    }

    private JavaInspector inspector() throws IOException {
        JavaInspector javaInspector = new JavaInspectorImpl(true, false);
        javaInspector.initialize(configuration);
        return javaInspector;
    }

    private static JavaInspector.ParseOptions.Builder options() {
        return new JavaInspector.ParseOptions.Builder().setFailFast(true).setDetailedSources(true).setLombok(true);
    }

    private void write(String type, String content) throws IOException {
        Files.writeString(Files.createDirectories(root.resolve("a")).resolve(type + ".java"), content);
    }

    /** what the reload reports as changed is INVALID; Log is used by no other type, and must keep its object */
    private Summary reparse(String... rewire) throws IOException {
        Set<TypeInfo> changed = inspector.reloadSources(configuration, Map.of()).sourceHasChanged();
        Summary summary = inspector.parse(Map.of(), options().setInvalidated(t -> changed.contains(t) ? INVALID
                : Set.of(rewire).contains(t.fullyQualifiedName()) ? REWIRE : UNCHANGED).build());
        TypeInfo log = current.findType("a.Log");
        current = summary.parseResult();
        assertSame(log, current.findType("a.Log"), "Log was not to be scanned again");
        JavaInspector cold = inspector();
        assertEquals(List.of(), ReparseOracle.differences(inspector, current, null, cold,
                cold.parse(Map.of(), options().build()).parseResult(), null));
        return summary;
    }

    private static Set<String> names(Set<TypeInfo> types) {
        return types.stream().map(TypeInfo::fullyQualifiedName).collect(Collectors.toSet());
    }

    @DisplayName("the changed file has no Lombok, and calls a getter Lombok generates in an unchanged file")
    @Test
    public void callsGeneratedGetter() throws IOException {
        TypeInfo customer = current.findType("a.Customer");
        write("Order", ORDER.replace("return c", "// the name\n        return c"));
        reparse();
        assertSame(customer, current.findType("a.Customer"));
    }

    @DisplayName("the changed file calls the builders Lombok generates in two unchanged classes")
    @Test
    public void callsGeneratedBuilder() throws IOException {
        write("Build", "package a;\npublic class Build {\n    Sub b() { return Sub.builder().y(3).x(4).build(); }\n}\n");
        reparse();
    }

    @DisplayName("a field is added to a @Getter class: it has the new getter; its user does not call it, and is not parsed again")
    @Test
    public void fieldAdded() throws IOException {
        write("Customer", CUSTOMER.replace("name;\n", "name;\n    private int age;\n"));
        Summary summary = reparse("a.Order");
        MethodInfo getAge = current.findType("a.Customer").findUniqueMethod("getAge", 0);
        assertTrue(getAge.isPublic());
        assertEquals(Set.of(), names(summary.dependentsParsedAgain()));
    }

    @DisplayName("a method is added to a class without Lombok: the class that delegates to it gets the method too")
    @Test
    public void delegate() throws IOException {
        write("Service", SERVICE.replace("return 1; }\n", "return 1; }\n    public int two() { return 2; }\n"));
        Summary summary = reparse("a.Facade", "a.UsesFacade");
        assertNotNull(current.findType("a.Facade").findUniqueMethod("two", 0));
        assertTrue(names(summary.dependentsParsedAgain()).contains("a.Facade"));
    }

    @DisplayName("Lombok is removed from a class, then used in a class that had none")
    @Test
    public void lombokRemovedAndAdded() throws IOException {
        write("Customer", "package a;\npublic class Customer {\n    private String name;\n"
                          + "    public String getName() { return name; }\n}\n");
        reparse("a.Order");
        write("Service", SERVICE.replace("public class", "@lombok.ToString\npublic class"));
        reparse("a.Facade", "a.UsesFacade");
        assertNotNull(current.findType("a.Service").findUniqueMethod("toString", 0));
    }
}
