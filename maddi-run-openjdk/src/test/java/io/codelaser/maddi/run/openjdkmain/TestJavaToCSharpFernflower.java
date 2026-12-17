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

package io.codelaser.maddi.run.openjdkmain;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.run.j2cs.DotnetTests;
import io.codelaser.maddi.run.j2cs.JavaToCSharpRatchet;
import io.codelaser.maddi.run.j2k.JavaToKotlinRatchet;
import io.codelaser.maddi.util.corpus.Corpora;

/**
 * Fernflower's main sources translated to C# and judged by Roslyn; the numbers are held by
 * {@code src/test/resources/j2cs/fernflower.ratchet}. See {@link JavaToCSharpRatchet}.
 */
@Tag("slow")
public class TestJavaToCSharpFernflower {

    @Test
    public void test() throws Exception {
        JavaToKotlinRatchet.Corpus corpus = JavaToKotlinRatchet.parse("fernflower");
        assertTrue(corpus.types().size() > 150, "only " + corpus.types().size() + " primary types");
        new JavaToCSharpRatchet("fernflower", Path.of("src/test/resources/j2cs/fernflower.ratchet")).run(corpus);
    }

    /**
     * The main sources with their tests, JUnit's as xUnit's (maddi#242): {@code build/j2cs/fernflower-tests/src} is a
     * test project. Without the round trip tests, which compile Java and Groovy while they run. A file comparison's
     * failure is IntelliJ's FileComparisonData too, for its test runner: an interface left out. The translated tests are
     * then run on .NET, and their outcome compared with {@code fernflower-tests.outcome}.
     */
    @Test
    public void tests() throws Exception {
        JavaToKotlinRatchet.Corpus c = JavaToKotlinRatchet.parse("fernflower");
        List<TypeInfo> types = Stream.concat(c.types().stream(), c.testTypes().stream()
                .filter(t -> !t.packageName().contains(".roundTrip"))).toList();
        assertTrue(types.size() > c.types().size() + 10, "only " + types.size() + " primary types");
        new JavaToCSharpRatchet("fernflower-tests", Path.of("src/test/resources/j2cs/fernflower-tests.ratchet"))
                .withLibraryOptions("junit=xunit")
                .withMappingText("mapping fernflower\nignore com.intellij.rt.execution.junit.FileComparisonData\n", "fernflower")
                .run(new JavaToKotlinRatchet.Corpus(c.config(), c.javaInspector(), c.summary(), c.main(), types, List.of(),
                        c.test(), c.junit4(), c.siblings()));
        Path testData = Corpora.oss("fernflower").requireDir("testData");
        DotnetTests.run("fernflower-tests", testData, Path.of("src/test/resources/j2cs/fernflower-tests.outcome"));
    }
}
