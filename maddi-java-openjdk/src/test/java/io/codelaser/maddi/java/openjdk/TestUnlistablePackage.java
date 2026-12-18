package io.codelaser.maddi.java.openjdk;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Set;

import javax.tools.ForwardingJavaFileManager;
import javax.tools.JavaFileManager;
import javax.tools.JavaFileObject;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * A package javac cannot list (an IOException from the file manager) is reported as "cannot access", and javac
 * carries on; analyze() then fails on the compilation unit that was left half entered, with "tree.starImportScope is
 * null". The exception names the error javac reported.
 */
public class TestUnlistablePackage extends CommonTest {

    @Language("java")
    private static final String INPUT = """
            package a.b;
            import java.util.List;
            class X {
                List<String> list;
            }
            """;

    @DisplayName("the error javac reported comes with the exception that hid it")
    @Test
    public void test() {
        fileManagerWrapper = fm -> new ForwardingJavaFileManager<>(fm) {
            private boolean failed;

            @Override
            public Iterable<JavaFileObject> list(Location location, String packageName, Set<JavaFileObject.Kind> kinds,
                                                 boolean recurse) throws IOException {
                if ("a.b".equals(packageName) && !failed) {
                    failed = true;
                    throw new IOException("a directory that changed while it was listed");
                }
                return super.list(location, packageName, kinds, recurse);
            }
        };
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> scan("a.b.X", INPUT));
        assertTrue(e.getMessage().contains("cannot access a.b; a directory that changed while it was listed"),
                e.getMessage());
        assertTrue(String.valueOf(e.getCause()).contains("starImportScope"), String.valueOf(e.getCause()));
    }
}
