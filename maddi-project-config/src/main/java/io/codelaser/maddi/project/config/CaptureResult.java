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

package io.codelaser.maddi.project.config;

import java.nio.file.Path;

import io.codelaser.maddi.inspection.api.resource.BuildFiles;

/**
 * What a capture made.
 *
 * @param buildLog null when the capture read an existing log, and so ran nothing
 * @param failure  null when the build passed; else it exited with an error after compiling at least one source set,
 *                 and the configuration holds only what it compiled
 */
public record CaptureResult(int compilations, Path compileLog, Path buildLog, Path inputConfiguration,
                            BuildFiles buildFiles, int sourceSets, BuildFailure failure) {

    /** a build that passed */
    public CaptureResult(int compilations, Path compileLog, Path buildLog, Path inputConfiguration,
                         BuildFiles buildFiles, int sourceSets) {
        this(compilations, compileLog, buildLog, inputConfiguration, buildFiles, sourceSets, null);
    }
}
