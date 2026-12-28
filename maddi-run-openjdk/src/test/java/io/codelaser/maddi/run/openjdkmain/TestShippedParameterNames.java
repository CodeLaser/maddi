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

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.inspection.api.integration.JavaInspector;
import io.codelaser.maddi.inspection.openjdk.JavaInspectorImpl;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * The parameter names shipped in maddi-aapi-archive ({@code parameterNames/*.paramnames.gz}) are found by a key that
 * holds the printed names of the parameter types. When the printing of a name changes, so must the files: without a hit
 * the parameter is called {@code arg0}, and nothing else reports it.
 */
public class TestShippedParameterNames {

    @TempDir
    Path sources;

    @DisplayName("java.lang types, nested ones too, in the keys of the shipped parameter names")
    @Test
    public void test() throws Exception {
        JavaInspector javaInspector = new JavaInspectorImpl();
        javaInspector.setParameterNames(true);
        SourceSet main = new SourceSetImpl.Builder().setName("main").setSourceDirectories(List.of(sources))
                .setUri(sources.toUri()).build();
        javaInspector.initialize(new InputConfigurationImpl.Builder().addSourceSets(main)
                .addClassPath("jmod:java.base").build());
        Files.writeString(sources.resolve("X.java"), """
                class X {
                    void redirect(ProcessBuilder pb) { pb.redirectError(ProcessBuilder.Redirect.INHERIT); }
                    void handler(Thread t) { t.setUncaughtExceptionHandler((a, b) -> { }); }
                    int parseInt(String s) { return Integer.parseInt(s); }
                }
                """);
        javaInspector.parse(Map.of(), JavaInspectorImpl.FAIL_FAST).parseResult();
        assertEquals("destination", parameter(javaInspector, ProcessBuilder.class, "redirectError",
                "java.lang.ProcessBuilder.Redirect"));
        assertEquals("ueh", parameter(javaInspector, Thread.class, "setUncaughtExceptionHandler",
                "java.lang.Thread.UncaughtExceptionHandler"));
        assertEquals("s", parameter(javaInspector, Integer.class, "parseInt", "java.lang.String"));
        assertEquals("file", parameter(javaInspector, ProcessBuilder.class, "redirectError", "java.io.File"));
    }

    /* the name of the first parameter of the method of that name with a first parameter of that type */
    private static String parameter(JavaInspector javaInspector, Class<?> clazz, String method, String parameterType) {
        TypeInfo typeInfo = javaInspector.compiledTypesManager().type(clazz);
        return typeInfo.methods().stream()
                .filter(m -> m.name().equals(method) && !m.parameters().isEmpty())
                .map(m -> m.parameters().getFirst())
                .filter(p -> parameterType.equals(p.parameterizedType().typeInfo().fullyQualifiedName()))
                .findFirst().orElseThrow().name();
    }
}
