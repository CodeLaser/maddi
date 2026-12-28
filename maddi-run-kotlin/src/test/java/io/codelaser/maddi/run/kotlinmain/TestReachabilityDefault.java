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
package io.codelaser.maddi.run.kotlinmain;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfEnvironmentVariable;

/** The Kotlin runner analyses as the Java command line does: with the reachability pass, unless MODREACH=0. */
public class TestReachabilityDefault {

    @Test
    @DisabledIfEnvironmentVariable(named = "MODREACH", matches = "0")
    public void onUnlessSwitchedOff() {
        assertTrue(new RunMixedPrepAnalyzer.Options(true, List.of()).reachability());
        assertTrue(new RunMixedPrepAnalyzer.Options(true, List.of(), false, false, null, false, false).reachability());
        assertFalse(new RunMixedPrepAnalyzer.Options(true, List.of(), false, false, null, false, false, false)
                .reachability());
    }
}
