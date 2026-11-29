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
package io.codelaser.maddi.run.config.compile;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.run.config.javac.Javac;

/**
 * #222: two consecutive javac runs into one {@code -d}, as maven-compiler-plugin logs them on the quarkus reactor,
 * are one source set. Before, the second's source directories contained the first's, the containment rule demoted
 * the first to a library over the module's own output, and the survivor was named {@code main2}.
 */
public class TestRepeatedJavacFolds {

    private static final String ROOT = "/checkout/quarkus";
    private static final String M = ROOT + "/integration-tests/grpc-stork-recovery";
    private static final String CLASSES = M + "/target/classes";
    private static final String OTHER = ROOT + "/extensions/grpc/runtime/target/classes";

    private static Javac javac(String options) {
        return Javac.parse(options + " -g -parameters --release 21 -encoding UTF-8");
    }

    private static List<String> names(CompileListToSourceSets.Result r) {
        return r.jSourceSets().stream().map(js -> js.sourceSet().name()).toList();
    }

    @Test
    public void procOnlyThenCompileIsOneSourceSet() {
        Javac procOnly = javac("-d " + CLASSES + " -classpath " + CLASSES + ":" + OTHER + ":/m2/stork-generator.jar"
                               + " -sourcepath " + M + "/src/main/java -s " + M + "/target/generated-sources/annotations"
                               + " -proc:only -processorpath /m2/stork-generator.jar");
        Javac compile = javac("-d " + CLASSES + " -classpath " + CLASSES + ":" + OTHER
                              + " -sourcepath " + M + "/src/main/java:" + M + "/target/generated-sources/grpc"
                              + " -s " + M + "/target/generated-sources/annotations -proc:none");
        assertEquals("only", procOnly.annotationProcessing());
        assertEquals("none", compile.annotationProcessing());

        CompileListToSourceSets.Result r = new CompileListToSourceSets(ROOT).compute(List.of(procOnly, compile));

        assertEquals(List.of("integration-tests/grpc-stork-recovery/main"), names(r));
        SourceSet set = r.jSourceSets().getFirst().sourceSet();
        assertEquals(List.of(Path.of(M + "/src/main/java"), Path.of(M + "/target/generated-sources/grpc")),
                set.sourceDirectories());
        assertTrue(r.jars().stream().noneMatch(j -> j.name().startsWith("integration-tests/grpc-stork-recovery")),
                "the module's own output is no library: " + r.jars().stream().map(SourceSet::name).toList());
        Javac folded = (Javac) r.jSourceSets().getFirst().invocation();
        assertEquals("none", folded.annotationProcessing(), "the compile's options, not the -proc:only pass's");
        assertTrue(folded.classpath().contains("/m2/stork-generator.jar"), "class paths are the union");
    }

    @Test
    public void sameCompileTwiceIsOneSourceSet() {
        String testClasses = M + "/target/test-classes";
        String common = "-d " + testClasses + " -classpath " + testClasses + ":" + CLASSES + " -sourcepath " + M
                        + "/src/test/java";
        CompileListToSourceSets.Result r = new CompileListToSourceSets(ROOT).compute(List.of(
                javac(common),
                javac(common + ":" + M + "/target/generated-test-sources/test-annotations")));

        assertEquals(List.of("integration-tests/grpc-stork-recovery/test-classes"), names(r));
        assertEquals(2, r.jSourceSets().getFirst().sourceSet().sourceDirectories().size());
    }

    /** CONTROL: two destinations over one tree are still two runs, and the containment rule decides as before. */
    @Test
    public void differentDestinationsAreNotFolded() {
        List<CompileInvocation> folded = CompileListToSourceSets.foldRepeatedJavac(List.of(
                javac("-d " + CLASSES + " -sourcepath " + M + "/src/main/java"),
                javac("-d " + M + "/target/proc -sourcepath " + M + "/src/main/java")));
        assertEquals(2, folded.size());
    }
}
