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

package io.codelaser.maddi.callgraph;

import static io.codelaser.maddi.inspection.api.integration.JavaInspector.InvalidationState.INVALID;
import static io.codelaser.maddi.inspection.api.integration.JavaInspector.InvalidationState.REWIRE;
import static io.codelaser.maddi.inspection.api.integration.JavaInspector.InvalidationState.UNCHANGED;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Function;

import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.inspection.api.integration.JavaInspector;
import io.codelaser.maddi.inspection.api.parser.ParseResult;
import io.codelaser.maddi.inspection.api.parser.Summary;

/**
 * The re-parse after an edit: the changed primary types are parsed again ({@code INVALID}), their dependents
 * ({@link PrimaryTypeUseGraph#dependentsOf}) are rewired ({@code REWIRE}), the rest is kept. Rewiring a dependent is
 * only right when javac would resolve its names as before, so the re-parse itself parses the dependents again that rely
 * on a declaration that changed (an overload, an override of an inherited method, a supertype, a constant, a member
 * that is gone); see {@link Summary#dependentsParsedAgain()}.
 * <p>
 * The dependents are the transitive closure, so no kept type refers to a re-parsed one. The dependents that were
 * rewired were rewired from the generation before the edit, and the rewire memo
 * ({@link JavaInspector#lastRewireInfoMap}) leads from there: their analysis can be carried.
 */
public final class ReparseWithDependents {
    private ReparseWithDependents() {
    }

    /**
     * @param parseResult          the live result
     * @param declarationsChanged  the types whose declarations moved, by name; empty when every
     *                             dependent was rewired
     * @param reparsedDependents   the dependents that were parsed again, as the objects of the generation before the
     *                             edit: new objects without any analysis data. The other dependents were rewired from
     *                             that generation, and their carried prep and analysis data still describes their code
     */
    public record Outcome(ParseResult parseResult, Set<String> declarationsChanged,
                          Set<TypeInfo> reparsedDependents) {

        public boolean dependentsReparsed() {
            return !reparsedDependents.isEmpty();
        }
    }

    /**
     * @param changed    the primary types whose source changed, as the objects of the current generation
     * @param dependents their dependents, disjoint from {@code changed}
     * @param options    the parse options for a given invalidation
     */
    public static Outcome go(JavaInspector javaInspector, Set<TypeInfo> changed, Set<TypeInfo> dependents,
                             Function<JavaInspector.Invalidated, JavaInspector.ParseOptions> options) {
        assert Collections.disjoint(changed, dependents);
        Set<String> invalid = new HashSet<>();
        for (TypeInfo type : changed) invalid.add(key(type));
        Set<String> rewire = new HashSet<>();
        for (TypeInfo type : dependents) rewire.add(key(type));
        Summary summary = javaInspector.parse(options.apply(ti -> {
            String key = key(ti);
            return invalid.contains(key) ? INVALID : rewire.contains(key) ? REWIRE : UNCHANGED;
        }));
        return new Outcome(summary.parseResult(), summary.declarationsChanged(), summary.dependentsParsedAgain());
    }

    // Info equality: the name and the source set
    private static String key(TypeInfo type) {
        return type.fullyQualifiedName() + "@" + type.compilationUnit().sourceSet().name();
    }
}
