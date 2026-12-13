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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.apache.commons.cli.CommandLine;
import org.apache.commons.cli.DefaultParser;
import org.apache.commons.cli.ParseException;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.analysis.api.ModificationOptions;
import io.codelaser.maddi.analysis.api.PrepRequest;
import io.codelaser.maddi.run.config.GeneralConfiguration;

/**
 * Whether implementations in test source sets count toward a main method's union of implementations: an option
 * like closed world, on by default (Bart, 2026-12-13).
 */
public class TestTestImplementationsOption {

    private static GeneralConfiguration parse(String... args) throws ParseException {
        CommandLine cmd = DefaultParser.builder().get().parse(Main.createOptions(), args);
        return Main.parseGeneralConfiguration(cmd);
    }

    @Test
    public void onByDefault() throws ParseException {
        assertTrue(parse("--source", "src").testImplementationsCount());
        assertTrue(Main.generalConfiguration(Map.of()).testImplementationsCount());
        assertTrue(new GeneralConfiguration.Builder().build().testImplementationsCount());
    }

    @Test
    public void commandLine() throws ParseException {
        GeneralConfiguration g = parse("--source", "src", "--" + Main.NO_TEST_IMPLEMENTATIONS);
        assertFalse(g.testImplementationsCount());
        assertFalse(g.closedWorld());
    }

    @Test
    public void propertyMap() {
        assertFalse(Main.generalConfiguration(Map.of(Main.TEST_IMPLEMENTATIONS, "false")).testImplementationsCount());
        assertTrue(Main.generalConfiguration(Map.of(Main.TEST_IMPLEMENTATIONS, "true")).testImplementationsCount());
    }

    @Test
    public void modificationOptions() {
        ModificationOptions o = new ModificationOptions(10, null, false, null, true, false, false, true);
        assertNull(o.testImplementationsCount(), "null keeps the analyzer's default");
        ModificationOptions off = o.withOwnership(true, true).withTestImplementationsCount(false);
        assertEquals(Boolean.FALSE, off.testImplementationsCount());
        assertEquals(Boolean.TRUE, off.ownershipClosedWorld());
        assertEquals(Boolean.FALSE, off.withNullability(true).withCulprits(true).testImplementationsCount());
    }

    @Test
    public void prepRequest() {
        assertNull(new PrepRequest(null, java.util.Set.of(), java.util.List.of(), _ -> false, false, null)
                .testImplementationsCount(), "the 6-argument constructor keeps the default");
        assertNull(new PrepRequest(null, java.util.Set.of(), java.util.List.of(), _ -> false, false, null, null)
                .testImplementationsCount(), "the 7-argument constructor keeps the default");
        assertEquals(Boolean.FALSE, new PrepRequest(null, java.util.Set.of(), java.util.List.of(), _ -> false, false,
                null, null, false).testImplementationsCount());
    }
}
