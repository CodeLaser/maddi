package io.codelaser.maddi.inspection.openjdk;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.inspection.api.integration.JavaInspector;
import io.codelaser.maddi.inspection.api.parser.Summary;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;

/**
 * javac stops reporting after 100 errors unless told otherwise. maddi reports the files it drops itself; a class
 * that only imports what does not exist stays in the parse result, and javac's error is the only report of it. A consumer
 * that asks which files miss a class then got an incomplete answer, and nothing said so.
 */
public class TestEveryCompileErrorIsReported {

    @DisplayName("150 classes with an import that does not exist are in the parse result, and all 150 are reported")
    @Test
    public void moreThanJavacsDefault() throws IOException {
        Map<String, String> sources = new HashMap<>();
        for (int i = 0; i < 150; ++i) {
            sources.put("a.C" + i, "package a;\nimport missing.M" + i + ";\npublic class C" + i + " {\n}\n");
        }
        JavaInspector inspector = new JavaInspectorImpl(true, false);
        inspector.initialize(new InputConfigurationImpl.Builder().addSources(InputConfigurationImpl.MAVEN_MAIN)
                .addClassPath(InputConfigurationImpl.DEFAULT_MODULES).build());
        Summary summary = inspector.parse(sources, new JavaInspector.ParseOptions.Builder().setFailFast(false).build());
        assertEquals(150, summary.parseResult().primaryTypes().size(), "the premise: none is dropped");
        long files = Stream.concat(summary.parseExceptions().stream(), summary.parseWarnings().stream())
                .filter(e -> e.getMessage() != null && e.getMessage().contains("missing"))
                .map(Summary.ParseException::uri).distinct().count();
        assertEquals(150, files, "files reported to miss a class");
    }
}
