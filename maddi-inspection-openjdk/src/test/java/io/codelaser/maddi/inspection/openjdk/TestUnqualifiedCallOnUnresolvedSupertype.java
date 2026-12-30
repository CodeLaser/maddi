/*
 * maddi: a modification analyzer for duplication detection and immutability.
 * Copyright 2020-2026, CodeLaser BV, https://github.com/CodeLaser/maddi
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.codelaser.maddi.inspection.openjdk;

import static io.codelaser.maddi.inspection.api.integration.JavaInspector.TEST_PROTOCOL;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Map;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.inspection.api.integration.JavaInspector;
import io.codelaser.maddi.inspection.api.parser.Summary;
import io.codelaser.maddi.inspection.api.resource.InputConfiguration;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * An unqualified call to an inherited method, in a type whose superclass is not on the class path, resolves to
 * nothing: an erroneous superclass cuts the chain to {@code Object}, and javac reports "cannot find symbol" even for
 * {@code toString()}. Attribution leaves an error symbol on the identifier, a ClassSymbol named after the method and
 * owned by the calling type. The qualified call site has long thrown an UnresolvedSymbolException for the same
 * miss; the unqualified one threw a plain UnsupportedOperationException, which refuses the WHOLE ParseResult.
 * <p>
 * Measured on guava's main sources parsed without their annotation and failureaccess jars:
 * {@code AbstractFutureState} extends {@code InternalFutureFailureAccess} and calls {@code toString()} unqualified.
 * One unit, one parse refused.
 * <p>
 * ⚠ The production stop policy ({@code -XDshould-stop.ifError=FLOW}) matters here: maddi-java-openjdk's
 * CommonTest leaves such a unit unattributed, so its identifier carries no symbol at all and the error symbol
 * never reaches the scanner. That is why this test lives in maddi-inspection-openjdk.
 * <p>
 * ⚠ A superclass that no import explains takes a different path (up to JDK 26 an imported one did too, maddi#320):
 * its simple name resolves to an owner-less error symbol, so the unit is already dropped at its {@code extends} clause, before
 * {@code continueType} sets a parent class. The abandoned type is still committed at the end of the source set,
 * and used to be refused there for its null parent class -- a parse ERROR again. ClassSymbolScanner.loadType now
 * finishes the parent from the symbol. {@link #notImported} takes that path.
 */
public class TestUnqualifiedCallOnUnresolvedSupertype {

    private JavaInspector javaInspector;
    private SourceSet sourceSet;

    @BeforeEach
    public void before() throws IOException {
        javaInspector = new JavaInspectorImpl();
        SourceSet javaBase = SourceSetImpl.javaBase();
        sourceSet = new SourceSetImpl.Builder().setName(TEST_PROTOCOL + "1").setUri(URI.create("file:/"))
                .setDependencies(List.of(javaBase)).build();
        InputConfiguration inputConfiguration = new InputConfigurationImpl.Builder()
                .addSourceSets(sourceSet)
                .addClassPath("jmod:java.base")
                .build();
        javaInspector.initialize(inputConfiguration);
    }

    @Language("java")
    private static final String HEALTHY = """
            package a;
            public class Healthy {
                int twice(int i) {
                    return 2 * i;
                }
            }
            """;

    // the guava shape: an explicit constructor, the missing superclass imported, an inherited method called bare
    @Language("java")
    private static final String ORPHAN = """
            package a;
            import a.gone.Missing;
            public abstract class Orphan extends Missing {
                Orphan() {}
                String describe() {
                    String s = toString();
                    return s.toLowerCase();
                }
            }
            """;

    // no explicit constructor: the implicit super() in the default one is the first unresolved call
    @Language("java")
    private static final String DEFAULT_CONSTRUCTOR = """
            package a;
            public abstract class Orphan extends a.gone.Missing {
                int h() {
                    return hashCode();
                }
            }
            """;

    @Test
    public void unqualifiedInheritedCallDropsOnlyItsUnit() {
        assertDroppedTolerably(ORPHAN);
    }

    @Test
    public void notImported() {
        assertDroppedTolerably(ORPHAN.replace("import a.gone.Missing;\n", ""));
    }

    @Test
    public void implicitSuperCallDropsOnlyItsUnit() {
        assertDroppedTolerably(DEFAULT_CONSTRUCTOR);
    }

    private void assertDroppedTolerably(String orphan) {
        JavaInspector.ParseOptions options = new JavaInspector.ParseOptions.Builder().setFailFast(false).build();
        Summary summary = javaInspector.parseMultiSourceSet(Map.of(sourceSet,
                Map.of("a.Healthy", HEALTHY, "a.Orphan", orphan)), options);
        assertTrue(summary.parseExceptions().isEmpty(), summary.parseExceptions().toString());
        assertTrue(summary.types().stream().noneMatch(t -> "a.Orphan".equals(t.fullyQualifiedName())));
        assertTrue(summary.parseWarnings().stream().anyMatch(w -> "compilation unit".equals(w.where())
                                                                  && w.uri().toString().endsWith("a/Orphan.java")),
                summary.parseWarnings().toString());
        assertTrue(summary.types().stream().anyMatch(t -> "a.Healthy".equals(t.fullyQualifiedName())));
    }
}
