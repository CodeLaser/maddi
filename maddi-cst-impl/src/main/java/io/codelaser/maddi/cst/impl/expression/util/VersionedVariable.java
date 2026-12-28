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

package io.codelaser.maddi.cst.impl.expression.util;

import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.expression.util.OneVariable;
import io.codelaser.maddi.cst.api.variable.Variable;

/**
 * A field at one version: {@code f$0} and {@code f$1}, before and after an assignment, can have different values, so
 * the inequality solver must see two variables (CodeLaser/maddi#284).
 */
record VersionedVariable(Variable variable, VariableExpression.Suffix suffix) implements OneVariable {

    static OneVariable of(VariableExpression ve) {
        return ve.suffix() == null ? ve.variable() : new VersionedVariable(ve.variable(), ve.suffix());
    }
}
