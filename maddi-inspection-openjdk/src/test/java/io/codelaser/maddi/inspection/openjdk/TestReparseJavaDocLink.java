package io.codelaser.maddi.inspection.openjdk;

import static io.codelaser.maddi.inspection.api.integration.JavaInspector.InvalidationState.*;
import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import javax.tools.ToolProvider;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.codelaser.maddi.cst.api.element.JavaDoc;
import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.info.Info;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.inspection.api.integration.JavaInspector;
import io.codelaser.maddi.inspection.api.parser.ParseResult;
import io.codelaser.maddi.inspection.api.resource.InputConfiguration;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;
import io.codelaser.maddi.run.rewire.ReparseOracle;

/**
 * A javadoc link to a class of a library that the file's own source set does not have on its class path, while another
 * source set does. A cold parse scans the file before that class is loaded; a re-parse scans it after. Neither may
 * resolve the link: what it means does not depend on what happens to be loaded. Kafka: {@code AbstractKafkaConfig} in
 * {@code server/main} links to {@code kafka.server.KafkaConfig} of {@code core}, which that set does not depend on.
 */
public class TestReparseJavaDocLink {

    @TempDir
    Path root;

    @DisplayName("a link to a library class outside the class path stays unresolved in a re-parse")
    @Test
    public void test() throws IOException {
        SourceSet jar = jar();
        String first = "package a;\n/** see {@link lib.Secret} */\npublic class First {\n    int n;\n}\n";
        SourceSet server = set("server", List.of(), "a/First", first);
        SourceSet client = set("client", List.of(jar), "c/Client",
                "package c;\n/** see {@link lib.Secret} */\npublic class Client {\n    lib.Secret secret;\n}\n");
        InputConfiguration configuration = new InputConfigurationImpl.Builder().addSourceSets(server, client)
                .addClassPath(InputConfigurationImpl.DEFAULT_MODULES).addClassPathParts(jar).build();

        JavaInspector warm = inspector(configuration);
        ParseResult before = warm.parse(Map.of(), JavaInspectorImpl.DETAILED_SOURCES).parseResult();
        assertNull(link(before.findType("a.First")), "a cold parse of a set without the library");
        assertEquals("lib.Secret", link(before.findType("c.Client")).fullyQualifiedName(), "a set with the library");

        Files.writeString(root.resolve("server/a/First.java"), first.replace("int n;", "int n;\n    int m;"));
        ParseResult after = warm.parse(Map.of(), new JavaInspector.ParseOptions.Builder().setDetailedSources(true)
                .setFailFast(true)
                .setInvalidated(ti -> "a.First".equals(ti.fullyQualifiedName()) ? INVALID : UNCHANGED)
                .build()).parseResult();
        assertNull(link(after.findType("a.First")), "a re-parse, with lib.Secret loaded for the other set");

        JavaInspector cold = inspector(configuration);
        ParseResult coldResult = cold.parse(Map.of(), JavaInspectorImpl.DETAILED_SOURCES).parseResult();
        assertEquals(List.of(), ReparseOracle.differences(warm, after, null, cold, coldResult, null));
    }

    @DisplayName("a set without dependencies has the class path of the process: its links to a library there resolve")
    @Test
    public void testClassPathOfProcess() throws IOException {
        SourceSet main = set("main", List.of(), "a/First",
                "package a;\n/** see {@link org.slf4j.Logger} */\npublic class First {\n    org.slf4j.Logger logger;\n}\n");
        JavaInspector inspector = inspector(new InputConfigurationImpl.Builder().addSourceSets(main)
                .addClassPath(InputConfigurationImpl.DEFAULT_MODULES)
                .addClassPath(JavaInspectorImpl.JAR_WITH_PATH_PREFIX + "org/slf4j").build());
        TypeInfo first = inspector.parse(Map.of(), JavaInspectorImpl.DETAILED_SOURCES).parseResult().findType("a.First");
        assertSame(first.getFieldByName("logger", true).type().typeInfo(), link(first));
    }

    private static Info link(TypeInfo typeInfo) {
        List<JavaDoc.Tag> tags = typeInfo.javaDoc().tags();
        assertEquals(1, tags.size());
        return (Info) tags.getFirst().resolvedReference();
    }

    private SourceSet jar() throws IOException {
        Path source = root.resolve("jar/lib/Secret.java");
        Files.createDirectories(source.getParent());
        Files.writeString(source, "package lib;\npublic class Secret {\n}\n");
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, source.toString()));
        Path jar = root.resolve("secret.jar");
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new JarEntry("lib/Secret.class"));
            out.write(Files.readAllBytes(source.resolveSibling("Secret.class")));
            out.closeEntry();
        }
        return new SourceSetImpl.Builder().setName("secret.jar").setUri(jar.toUri()).setLibrary(true)
                .setExternalLibrary(true).build();
    }

    private SourceSet set(String name, List<SourceSet> dependencies, String type, String content) throws IOException {
        Path src = root.resolve(name);
        Path file = src.resolve(type + ".java");
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
        return new SourceSetImpl.Builder().setName(name).setSourceDirectories(List.of(src)).setUri(src.toUri())
                .setDependencies(dependencies).build();
    }

    private static JavaInspector inspector(InputConfiguration configuration) throws IOException {
        JavaInspector inspector = new JavaInspectorImpl(true, false);
        inspector.initialize(configuration);
        return inspector;
    }
}
