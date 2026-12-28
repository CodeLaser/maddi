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

package io.codelaser.maddi.bytecode.java.asm;

import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.inspection.api.resource.CompiledTypesManager;
import io.codelaser.maddi.inspection.api.resource.ParameterNameIndex;
import io.codelaser.maddi.inspection.api.resource.Resources;
import io.codelaser.maddi.inspection.api.resource.SourceFile;

/**
 * Offline driver that builds a {@link ParameterNameIndex} for a module/jar: it enumerates the primary types in
 * the given {@link Resources}, loads each through the (faithful, LocalVariableTable-reading) ASM loader, and
 * records the parameter names. Run occasionally to (re)generate the index files shipped to the javac-based loader.
 */
public class BuildParameterNameIndex {
    private static final Logger LOGGER = LoggerFactory.getLogger(BuildParameterNameIndex.class);

    /**
     * @param index  the names of the types that loaded
     * @param failed the types that did not, and why: their methods are missing from the index
     */
    public record Result(ParameterNameIndex index, SortedMap<String, String> failed) {
        /** The index, when it is complete. */
        public ParameterNameIndex orElseThrow() {
            if (failed.isEmpty()) return index;
            throw new IllegalStateException(failed.size() + " type(s) failed to load, the index would lack their"
                                            + " methods: " + failed);
        }
    }

    public static Result build(CompiledTypesManager compiledTypesManager, Resources resources,
                               SourceSet sourceSet, Predicate<SourceFile> filter) {
        Set<String> primaryFqns = new TreeSet<>();
        resources.visit(new String[0], (_, sourceFiles) -> {
            for (SourceFile sourceFile : sourceFiles) {
                if (sourceFile.path().endsWith(".class") && filter.test(sourceFile)) {
                    String fqn = sourceFile.fullyQualifiedNameFromPath();
                    // primary types only; subtypes are reached via ParameterNameIndex.putRecursively. By the path: in
                    // the fully qualified name, every '$' is a '.' already. A top-level type with a '$' of its own,
                    // jdk.internal.ffi's generated errno_h$shared, is left out with them
                    if (sourceFile.path().indexOf('$') < 0
                        && !fqn.endsWith("module-info") && !fqn.endsWith("package-info")) {
                        primaryFqns.add(fqn);
                    }
                }
            }
        });
        ParameterNameIndex index = new ParameterNameIndex();
        SortedMap<String, String> failed = new TreeMap<>();
        for (String fqn : primaryFqns) {
            try {
                TypeInfo typeInfo = compiledTypesManager.type(fqn, sourceSet);
                if (typeInfo != null) index.putRecursively(typeInfo);
            } catch (RuntimeException | AssertionError | StackOverflowError e) {
                // go on, so that the result names all of them
                failed.put(fqn, e.toString());
                LOGGER.warn("Skipping {} while indexing parameter names: {}", fqn, e.toString());
            }
        }
        LOGGER.info("Parameter name index: {} methods from {} primary types ({} failed to load)",
                index.size(), primaryFqns.size(), failed.size());
        return new Result(index, failed);
    }

    public static Result build(CompiledTypesManager compiledTypesManager, Resources resources,
                               SourceSet sourceSet) {
        return build(compiledTypesManager, resources, sourceSet, _ -> true);
    }
}
