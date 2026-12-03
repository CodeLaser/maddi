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

package io.codelaser.maddi.cst.api.runtime;

import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.api.info.ComputeMethodOverrides;
import io.codelaser.maddi.cst.api.variable.Variable;

public interface Runtime extends Predefined, Factory, Eval, Types {

    LanguageConfiguration configuration();

    ComputeMethodOverrides computeMethodOverrides();

    Variable getterVariable(MethodCall methodCall);

    /* return the field rather than the getter*/
    Variable setterVariable(MethodCall methodCall);

    /**
     * An object that lives as long as this runtime, and so as long as the model it is the runtime of: one per key,
     * made on the first request. For a cache that must be neither shared between two models nor kept beyond its own.
     * This default keeps nothing: every request makes a new object.
     */
    default <T> T modelLocal(Object key, java.util.function.Supplier<T> make) {
        return make.get();
    }

}
