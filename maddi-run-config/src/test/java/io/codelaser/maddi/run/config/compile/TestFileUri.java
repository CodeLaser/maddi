package io.codelaser.maddi.run.config.compile;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

public class TestFileUri {

    @Test
    public void unix() {
        assertEquals("file:/x/classes", CompileListToSourceSets.fileUri("/x/classes").toString());
        assertEquals("file:/x/with%20space", CompileListToSourceSets.fileUri("/x/with space").toString());
    }

    /** These aborted the derivation: "Relative path in absolute URI". */
    @Test
    public void windows() {
        assertEquals("file:/C:/x/classes", CompileListToSourceSets.fileUri("C:\\x\\classes").toString());
        assertEquals("file:/C:/x/classes", CompileListToSourceSets.fileUri("C:/x/classes").toString());
        assertEquals("file:/C:/First%20Last/a.jar", CompileListToSourceSets.fileUri("C:\\First Last\\a.jar").toString());
        assertEquals("/C:/First Last/a.jar", CompileListToSourceSets.fileUri("C:\\First Last\\a.jar").getPath());
    }
}
