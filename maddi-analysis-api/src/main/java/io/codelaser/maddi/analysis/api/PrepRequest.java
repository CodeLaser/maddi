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

package io.codelaser.maddi.analysis.api;

import java.util.Collection;
import java.util.Set;
import java.util.function.Predicate;

import io.codelaser.maddi.callgraph.CallGraphContributions;
import io.codelaser.maddi.cst.api.element.ModuleInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;

/**
 * @param faultTolerant          null: the prep analyzer's own default options; otherwise its fault-tolerance switch.
 * @param callGraphContributions null: the call graph is walked in full. Otherwise the per-type call graph of an
 *                               earlier prep of the same inspector, reused where it still holds and updated
 *                               ({@link CallGraphContributions}); pass the same {@code externalsToAccept} object
 *                               each time, another one clears it.
 * @param testImplementationsCount an implementation in a test source set counts toward the union of implementations
 *                               of a main method (the prep step's IMPLEMENTATIONS); false leaves it out. null keeps
 *                               the prep analyzer's default, true. The same switch as
 *                               {@link ModificationOptions#testImplementationsCount()}, here because prep runs first.
 */
public record PrepRequest(Runtime runtime,
                          Set<TypeInfo> primaryTypes,
                          Collection<ModuleInfo> moduleInfos,
                          Predicate<TypeInfo> externalsToAccept,
                          boolean parallel,
                          Boolean faultTolerant,
                          CallGraphContributions callGraphContributions,
                          Boolean testImplementationsCount) {

    public PrepRequest(Runtime runtime,
                       Set<TypeInfo> primaryTypes,
                       Collection<ModuleInfo> moduleInfos,
                       Predicate<TypeInfo> externalsToAccept,
                       boolean parallel,
                       Boolean faultTolerant,
                       CallGraphContributions callGraphContributions) {
        this(runtime, primaryTypes, moduleInfos, externalsToAccept, parallel, faultTolerant, callGraphContributions,
                null);
    }

    public PrepRequest(Runtime runtime,
                       Set<TypeInfo> primaryTypes,
                       Collection<ModuleInfo> moduleInfos,
                       Predicate<TypeInfo> externalsToAccept,
                       boolean parallel,
                       Boolean faultTolerant) {
        this(runtime, primaryTypes, moduleInfos, externalsToAccept, parallel, faultTolerant, null, null);
    }
}
