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

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.run.j2cs.JavaToCSharpRatchet;
import io.codelaser.maddi.run.j2k.JavaToKotlinRatchet;

/**
 * One module of itext-core (iText Community, itext-java) translated to C# and judged by Roslyn; the numbers are held
 * by {@code src/test/resources/j2cs/itext-<module>.ratchet}. See {@link JavaToCSharpRatchet}.
 * <p>
 * Why iText, beside the other four: its .NET edition, itext/itext-dotnet, is an automated translation of these very
 * sources (sharpen, with the hand-ported files and the API mapping in the corpus's {@code sharpenConfiguration.xml}
 * and {@code src/sharpenconfig}), so the right answer is known (CodeLaser/maddi#245). For now this is the baseline:
 * maddi's default translation, without iText's configuration. As nacos's: the reactor parses whole, one module's
 * main source set is translated, the other modules' classes on the class path. The modules it depends on (io:
 * commons) are translated and compiled with it, and not counted ({@link JavaToCSharpRatchet#withUpstream}).
 */
@Tag("slow")
public class TestJavaToCSharpItext {

    /**
     * The module translated: {@code J2CS_ITEXT_MAIN}, {@code commons/main} by default; its ratchet is
     * {@code itext-commons.ratchet}.
     */
    @Test
    public void test() throws Exception {
        String main = System.getenv("J2CS_ITEXT_MAIN");
        if (main == null || main.isBlank()) main = "commons/main";
        String name = "itext-" + main.substring(0, main.indexOf('/'));
        JavaToKotlinRatchet.Corpus corpus = JavaToKotlinRatchet.parse("itext-core", main, null, false, true);
        assertTrue(corpus.types().size() > 100, "only " + corpus.types().size() + " primary types");
        new JavaToCSharpRatchet(name, Path.of("src/test/resources/j2cs/" + name + ".ratchet")).withUpstream()
                .run(corpus);
    }
}
