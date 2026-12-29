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
import io.codelaser.maddi.cst.impl.analysis.PropertyImpl;
import io.codelaser.maddi.cst.impl.analysis.ValueImpl;
import io.codelaser.maddi.inspection.api.integration.JavaInspector;
import io.codelaser.maddi.inspection.api.parser.Summary;
import io.codelaser.maddi.inspection.api.resource.InputConfiguration;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * Prep records a call to a getter as a read of the getter's field, private or not, in the analysis data of the caller. An
 * edit that removes that field leaves the declarations as they were, so the caller was rewired, and copying its analysis
 * data failed: "Cannot find a.Counter.n ... this field was never registered". Such a caller is parsed again.
 */
public class TestReparseGetterFieldGone {
    private static final String COUNTER = """
            package a;
            public class Counter {
                private int n;
                private int other;
                public int n() { return n; }
            }
            """;

    @TempDir
    Path root;

    private InputConfiguration configuration;
    private JavaInspector inspector;
    private Summary first;

    @BeforeEach
    public void before() throws IOException {
        write("a/Counter.java", COUNTER);
        write("a/User.java", "package a;\npublic class User {\n    int u(Counter c) { return c.n(); }\n}\n");
        SourceSet main = new SourceSetImpl.Builder().setName("main").setSourceDirectories(List.of(root))
                .setUri(root.toUri()).build();
        configuration = new InputConfigurationImpl.Builder().addSourceSets(main)
                .addClassPath(InputConfigurationImpl.DEFAULT_MODULES).build();
        inspector = new JavaInspectorImpl(true, false);
        inspector.initialize(configuration);
        first = inspector.parse(Map.of(), options().build());
        // as prep does (GetSetHelper); this module has no prep
        TypeInfo counter = first.parseResult().findType("a.Counter");
        MethodInfo n = counter.findUniqueMethod("n", 0);
        n.analysis().set(PropertyImpl.GET_SET_FIELD,
                new ValueImpl.GetSetValueImpl(counter.getFieldByName("n", true), false, -1, false));
    }

    private static JavaInspector.ParseOptions.Builder options() {
        return new JavaInspector.ParseOptions.Builder().setFailFast(true).setDetailedSources(true);
    }

    private void write(String file, String content) throws IOException {
        Path path = root.resolve(file);
        Files.createDirectories(path.getParent());
        Files.writeString(path, content);
    }

    /* Counter changes to this; its user is to be rewired */
    private Set<String> parsedAgain(String counter) throws IOException {
        write("a/Counter.java", counter);
        Set<TypeInfo> changed = inspector.reloadSources(configuration, Map.of()).sourceHasChanged();
        Summary summary = inspector.parse(Map.of(), options()
                .setInvalidated(t -> changed.contains(t) ? INVALID : REWIRE).build());
        TypeInfo user = summary.parseResult().findType("a.User");
        assertSame(summary.parseResult().findType("a.Counter"),
                user.findUniqueMethod("u", 1).parameters().getFirst().parameterizedType().typeInfo());
        return summary.dependentsParsedAgain().stream().map(TypeInfo::fullyQualifiedName).collect(Collectors.toSet());
    }

    @DisplayName("the field of a getter moves to another class: the caller of the getter is parsed again")
    @Test
    public void fieldGone() throws IOException {
        assertEquals(Set.of("a.User"), parsedAgain(COUNTER.replace("private int n;", "private final int[] part = {0};")
                .replace("return n;", "return part[0];")));
    }

    @DisplayName("the getter's body changes and its field stays, or another private field goes: the caller is rewired")
    @Test
    public void fieldStays() throws IOException {
        assertEquals(Set.of(), parsedAgain(COUNTER.replace("return n;", "return n + 1;").replace("private int other;", "")));
    }
}
