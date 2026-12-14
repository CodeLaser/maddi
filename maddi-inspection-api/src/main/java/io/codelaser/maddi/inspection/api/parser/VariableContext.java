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

package io.codelaser.maddi.inspection.api.parser;

import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.variable.FieldReference;
import io.codelaser.maddi.cst.api.variable.LocalVariable;
import io.codelaser.maddi.cst.api.variable.Variable;

public interface VariableContext {

    Variable get(String name, boolean complain);

    void add(FieldReference variable);

    void add(ParameterInfo variable);

    void add(LocalVariable variable);

    /**
     * Adds a local that {@code owner} declares, and returns it as declared: with a shadow index
     * ({@link LocalVariable#shadowIndex()}) one more than that of the visible local of ANOTHER method whose name it
     * takes, as a local or anonymous class's method may ({@code final List<String> env = ..; new Launcher() { ..
     * for (String env : envs) .. }}); unchanged otherwise. Within one method Java allows no hiding, and a local
     * declared again by its own method (a re-parse) hides nothing. Use the returned local from here on.
     */
    default LocalVariable declare(LocalVariable variable, MethodInfo owner) {
        add(variable);
        return variable;
    }

    VariableContext newEmpty();

    VariableContext newVariableContext();
}
