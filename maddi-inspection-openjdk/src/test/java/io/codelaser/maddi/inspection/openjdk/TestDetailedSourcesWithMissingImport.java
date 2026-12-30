package io.codelaser.maddi.inspection.openjdk;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.inspection.api.integration.JavaInspector;
import io.codelaser.maddi.inspection.api.parser.Summary;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;

/**
 * The parser that adds detailed sources does not know 'super.&lt;T&gt;method()', which is no reason to drop the file: javac
 * reads it. It was dropped when javac had any error in the file, also one about an import that is not on the class path.
 * Found on guava's NaturalOrdering and MultimapBuilder, parsed without the jars of their annotations.
 */
public class TestDetailedSourcesWithMissingImport {

    private static final String INPUT = """
            package a;
            import not.there.Nullable;
            public class X {
                static class Base {
                    <T> T make() { return null; }
                }
                static class Sub extends Base {
                    @Nullable String s;
                    String sub() { return super.<String>make(); }
                }
            }
            """;

    @DisplayName("a missing import does not make a construct beyond the detailed-source grammar a parse error")
    @Test
    public void test() throws IOException {
        JavaInspector inspector = new JavaInspectorImpl(true, false);
        inspector.initialize(new InputConfigurationImpl.Builder().addSources(InputConfigurationImpl.MAVEN_MAIN)
                .addClassPath(InputConfigurationImpl.DEFAULT_MODULES).build());
        Summary summary = inspector.parse(Map.of("a.X", INPUT),
                new JavaInspector.ParseOptions.Builder().setFailFast(false).setDetailedSources(true).build());
        assertEquals(List.of(), summary.parseExceptions());
        assertTrue(summary.parseWarnings().stream().anyMatch(w -> w.getMessage().contains("not.there")),
                "the missing import is still reported");
        TypeInfo x = summary.parseResult().findType("a.X");
        assertEquals("make", ((MethodCall) x.findSubType("Sub")
                .findUniqueMethod("sub", 0).methodBody().statements().getFirst().expression()).methodInfo().name());
    }
}
