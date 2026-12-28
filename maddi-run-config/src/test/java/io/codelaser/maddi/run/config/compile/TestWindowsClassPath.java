package io.codelaser.maddi.run.config.compile;

import io.codelaser.maddi.inspection.api.resource.InputConfiguration;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class TestWindowsClassPath {

    /** The drive was read as a URI's scheme: "Illegal character in opaque part at index 2: C:\First Last\a.jar". */
    @Test
    public void aJarOnADrive() {
        InputConfiguration configuration = new InputConfigurationImpl.Builder()
                .addClassPath("C:\\First Last\\a.jar").build();
        var jar = configuration.classPathParts().stream().filter(s -> s.name().endsWith("a.jar")).findFirst().orElseThrow();
        assertEquals("a.jar", jar.name(), "the name addClassPath gives the jar");
        assertEquals("file:/C:/First%20Last/a.jar", jar.uri().toString(), "the URI addClassPath gives the jar");
    }
}
