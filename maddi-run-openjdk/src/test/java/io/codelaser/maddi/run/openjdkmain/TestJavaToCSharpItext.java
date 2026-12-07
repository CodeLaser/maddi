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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.print.csharp.CSharpProgram;
import io.codelaser.maddi.run.j2cs.ItextSharpen;
import io.codelaser.maddi.run.j2cs.JavaToCSharpRatchet;
import io.codelaser.maddi.run.j2k.JavaToKotlinRatchet;
import io.codelaser.maddi.util.corpus.Corpora;

/**
 * One module of itext-core (iText Community, itext-java) translated to C# and judged by Roslyn; the numbers are held
 * by {@code src/test/resources/j2cs/itext-<module>.ratchet}, and with iText's configuration by
 * {@code itext-<module>-sharpen.ratchet}. See {@link JavaToCSharpRatchet}.
 * <p>
 * Why iText, beside the other four: its .NET edition, itext/itext-dotnet, is an automated translation of these very
 * sources (sharpen, with the hand-ported files and the API mapping in the corpus's {@code sharpenConfiguration.xml}
 * and {@code src/sharpenconfig}), so the right answer is known (CodeLaser/maddi#245). As nacos's: the reactor parses
 * whole, one module's main source set is translated, the other modules' classes on the class path. The modules it
 * depends on (io: commons) are translated and compiled with it, and not counted ({@link JavaToCSharpRatchet#withUpstream}).
 */
@Tag("slow")
public class TestJavaToCSharpItext {

    /** The module translated: {@code J2CS_ITEXT_MAIN}, {@code commons/main} by default. */
    private static String main() {
        String main = System.getenv("J2CS_ITEXT_MAIN");
        return main == null || main.isBlank() ? "commons/main" : main;
    }

    private static JavaToKotlinRatchet.Corpus corpus(String main) throws Exception {
        JavaToKotlinRatchet.Corpus corpus = JavaToKotlinRatchet.parse("itext-core", main, null, false, true);
        // a guard against a parse that lost most of the module: barcodes, the smallest, has 38
        assertTrue(corpus.types().size() > 30, "only " + corpus.types().size() + " primary types");
        return corpus;
    }

    /** maddi's default translation, none of iText's configuration: {@code itext-<module>.ratchet}. */
    @Test
    public void test() throws Exception {
        String main = main();
        String name = "itext-" + main.substring(0, main.indexOf('/'));
        new JavaToCSharpRatchet(name, Path.of("src/test/resources/j2cs/" + name + ".ratchet")).withUpstream()
                .run(corpus(main));
    }

    /**
     * With what iText's own translation knows ({@link ItextSharpen}): its namespaces, the files it leaves out, and
     * itext-dotnet's hand-written C# for the module and its upstream ones, compiled with the translation and not
     * counted, and Java's byte as C#'s byte (sharpen's {@code mapByteToSbyte(false)}): {@code itext-<module>-sharpen.ratchet}. Needs the itext-dotnet checkout at the commit autoported from
     * itext-core's pin (139067fdb for 9f57c252d).
     */
    @Test
    public void sharpen() throws Exception {
        String main = main();
        String name = "itext-" + main.substring(0, main.indexOf('/')) + "-sharpen";
        JavaToKotlinRatchet.Corpus corpus = corpus(main);
        Set<String> modules = new TreeSet<>();
        modules.add(main.substring(0, main.indexOf('/')));
        JavaToCSharpRatchet.upstreamSourceSets(corpus).forEach(s -> modules.add(s.substring(0, s.indexOf('/'))));
        Map<String, TypeInfo> sources = new HashMap<>();
        // nested types too: a directive on Point.LongPoint.getX
        corpus.types().stream().flatMap(TypeInfo::recursiveSubTypeStream)
                .forEach(t -> sources.put(t.fullyQualifiedName(), t));
        JavaToCSharpRatchet.upstreamTypes(corpus).stream().flatMap(TypeInfo::recursiveSubTypeStream)
                .forEach(t -> sources.put(t.fullyQualifiedName(), t));
        ItextSharpen sharpen = ItextSharpen.of(Corpora.oss("itext-core").require(),
                Corpora.oss("itext-dotnet").require(), modules, sources::get);
        sharpen.notFound().forEach(n -> LOGGER.info("sharpen: {}", n));
        LOGGER.info("sharpen directives:\n{}", sharpen.summary());
        new JavaToCSharpRatchet(name, Path.of("src/test/resources/j2cs/" + name + ".ratchet")).withUpstream()
                // sharpen's List is C#'s IList, its Set ICollection, its Iterator IEnumerator
                .withLibraryOptions("lists=ilist,sets=icollection,iterators=ienumerator")
                .withMappingText(sharpen.mapping(), "itext-sharpen.csmap")
                .withHandWritten(sharpen.handWritten())
                .withBytes(sharpen.bytes())
                // sharpen keeps Java's interface names: iText's hand-written C# has XMP's XMPMeta, not IXMPMeta
                .withInterfaceNames(CSharpProgram.InterfaceNames.AS_DECLARED)
                // sharpen keeps Java's inheritance: every class Java lets be extended is open, every method it lets be
                // overridden virtual, as itext-dotnet's API has them
                .withInheritance(CSharpProgram.Inheritance.OPEN)
                // and Java's getters and setters as methods: GetName(), not a property Name
                .withAccessors(CSharpProgram.Accessors.METHODS)
                // and Java's enum constants: RELATIVE_ON_GRADIENT
                .withEnumConstants(CSharpProgram.EnumConstants.AS_DECLARED)
                // and a reference to a C# enum or a struct (Date as DateTime) the value itself, not nullable
                .withValueReferences(CSharpProgram.ValueReferences.VALUE)
                // net10's counterpart is itext-dotnet's netstandard2.0 build, without System.Drawing's overloads
                .withDefines("NETSTANDARD2_0")
                // step 3: the API against itext-dotnet's, sharpen's translation of the same files
                .withApiReference(modules.stream().flatMap(m -> sharpen.dotnet().getOrDefault(m, List.of()).stream())
                                .toList(),
                        sharpen.counterparts().getOrDefault(main.substring(0, main.indexOf('/')), List.of()))
                .run(corpus);
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(TestJavaToCSharpItext.class);
}
