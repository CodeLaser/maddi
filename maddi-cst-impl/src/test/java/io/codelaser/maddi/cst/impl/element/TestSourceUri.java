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

package io.codelaser.maddi.cst.impl.element;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.net.URI;

import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.element.Source;

/**
 * {@link Source#uri()}: the file of a member of a C# partial type, where it is not its compilation unit's. It survives
 * every copy, takes no part in equality, and costs nothing on a source that has none.
 */
public class TestSourceUri {
    private static final URI B = URI.create("file:///p/StateMachine.Async.cs");

    @Test
    public void absentByDefault() {
        Source s = new SourceImpl("-", 3, 5, 9, 1);
        assertNull(s.uri());
        assertSame(s, s.withUri(null));
        assertSame(SourceImpl.class, s.getClass());
    }

    @Test
    public void survivesEveryCopy() {
        Source s = new SourceImpl("-", 3, 5, 9, 1).withUri(B);
        assertEquals(B, s.uri());
        assertEquals(B, s.withIndex("0").uri());
        assertEquals(B, s.withBeginPos(2).uri());
        assertEquals(B, s.withEndPos(7).uri());
        assertEquals(B, s.withDetailedSources(null).uri());
        assertEquals(B, s.mergeDetailedSources(null).uri());
        assertEquals(B, s.max(new SourceImpl("-", 10, 1, 12, 1)).uri());
        assertEquals(B, s.ofIndex("abc\ndef", 4, 2).uri());
        assertEquals("0", s.withIndex("0").index());
    }

    @Test
    public void removable() {
        Source s = new SourceImpl("-", 3, 5, 9, 1).withUri(B);
        Source back = s.withUri(null);
        assertNull(back.uri());
        assertSame(SourceImpl.class, back.getClass());
        assertSame(s, s.withUri(B));
    }

    @Test
    public void notPartOfEquality() {
        Source plain = new SourceImpl("-", 3, 5, 9, 1);
        Source withUri = plain.withUri(B);
        assertEquals(plain, withUri);
        assertEquals(withUri, plain);
        assertEquals(plain.hashCode(), withUri.hashCode());
        assertEquals(0, plain.compareTo(withUri));
    }
}
