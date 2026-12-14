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
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import io.codelaser.maddi.analysis.api.ModificationOptions;

/**
 * The cap on the MODREACH re-derivation rounds in {@link ModificationOptions}: null keeps the analyzer's default, and
 * the older constructors and every {@code with*} keep what they were given.
 */
public class TestReachabilityRoundsOption {

    @Test
    public void nullByDefault() {
        assertNull(new ModificationOptions(10, null, false, null, true, false, false, true).maxReachabilityRounds());
        assertNull(new ModificationOptions(10, null, false, null, true, false, false, true, null, null, null, null,
                null, null, false).maxReachabilityRounds(), "the 15-argument constructor keeps the default");
    }

    @Test
    public void carriedByEveryWith() {
        ModificationOptions o = new ModificationOptions(10, null, false, null, true, false, false, true)
                .withMaxReachabilityRounds(3);
        assertEquals(3, o.maxReachabilityRounds());
        assertEquals(10, o.maxIterations());
        ModificationOptions w = o.withNullability(true).withCulprits(true).withOwnership(true, true)
                .withTestImplementationsCount(false);
        assertEquals(3, w.maxReachabilityRounds());
        assertEquals(Boolean.FALSE, w.testImplementationsCount());
        assertNull(w.withMaxReachabilityRounds(null).maxReachabilityRounds());
    }
}
