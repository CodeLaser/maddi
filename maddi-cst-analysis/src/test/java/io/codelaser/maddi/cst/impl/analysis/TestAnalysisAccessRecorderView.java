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
package io.codelaser.maddi.cst.impl.analysis;

import static org.junit.jupiter.api.Assertions.*;

import java.util.function.Function;

import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.analysis.Property;

/**
 * A read through a view: the recording stays reusable while the view of the slot's value is unchanged. A raw read
 * of the same slot decides.
 */
public class TestAnalysisAccessRecorderView {
    private static final Property P = new PropertyImpl("immutableP", ValueImpl.ImmutableImpl.MUTABLE);
    // absent and the two lowest levels read alike, as the link computation's "is it mutable?"
    private static final Function<Object, Object> MUTABLE_VIEW =
            v -> v == null || ((ValueImpl.ImmutableImpl) v).isMutable();

    private static AnalysisAccessRecorder.Recording record(Runnable computation) {
        AnalysisAccessRecorder.arm();
        AnalysisAccessRecorder.Recording recording = AnalysisAccessRecorder.start();
        try {
            computation.run();
        } finally {
            AnalysisAccessRecorder.stop(recording);
        }
        return recording;
    }

    @Test
    public void sameViewIsNoChange() {
        PropertyValueMapImpl map = new PropertyValueMapImpl();
        AnalysisAccessRecorder.Recording recording = record(() ->
                map.getOrNullAs(P, ValueImpl.ImmutableImpl.class, MUTABLE_VIEW));
        assertNull(recording.unusable());
        map.set(P, ValueImpl.ImmutableImpl.FINAL_FIELDS);
        assertNull(recording.firstChange(null), "absent and @FinalFields are both mutable");
    }

    @Test
    public void otherViewIsAChange() {
        PropertyValueMapImpl map = new PropertyValueMapImpl();
        AnalysisAccessRecorder.Recording recording = record(() ->
                map.getOrNullAs(P, ValueImpl.ImmutableImpl.class, MUTABLE_VIEW));
        map.set(P, ValueImpl.ImmutableImpl.IMMUTABLE_HC);
        assertEquals("immutableP", recording.firstChange(null));
    }

    @Test
    public void rawReadDecides() {
        PropertyValueMapImpl map = new PropertyValueMapImpl();
        AnalysisAccessRecorder.Recording recording = record(() -> {
            map.getOrNullAs(P, ValueImpl.ImmutableImpl.class, MUTABLE_VIEW);
            map.getOrNull(P, ValueImpl.ImmutableImpl.class);
        });
        map.set(P, ValueImpl.ImmutableImpl.FINAL_FIELDS);
        assertEquals("immutableP", recording.firstChange(null));
    }

    @Test
    public void rawReadFirstDecides() {
        PropertyValueMapImpl map = new PropertyValueMapImpl();
        AnalysisAccessRecorder.Recording recording = record(() -> {
            map.getOrNull(P, ValueImpl.ImmutableImpl.class);
            map.getOrNullAs(P, ValueImpl.ImmutableImpl.class, MUTABLE_VIEW);
        });
        map.set(P, ValueImpl.ImmutableImpl.FINAL_FIELDS);
        assertEquals("immutableP", recording.firstChange(null));
    }
}
