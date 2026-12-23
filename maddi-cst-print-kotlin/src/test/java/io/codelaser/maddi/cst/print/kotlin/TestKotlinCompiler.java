package io.codelaser.maddi.cst.print.kotlin;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The judge of the other tests: one compiler for all snippets, so one snippet must not be seen by the next. */
public class TestKotlinCompiler extends CommonJavaToKotlin {

    @DisplayName("an error is reported, and does not stay for the next snippet; nor does a declaration")
    @Test
    public void snippetsAreIndependent() {
        compiles("package a\nclass Known");
        AssertionError type = assertThrows(AssertionError.class, () -> compiles("package a\nclass A { val x: Int = \"s\" }"));
        assertTrue(type.getMessage().contains("error:"), type.getMessage());
        AssertionError gone = assertThrows(AssertionError.class, () -> compiles("package a\nval k = Known()"));
        assertTrue(gone.getMessage().contains("Known"), gone.getMessage());
        compiles("package a\nclass A { val x: Int = 1 }");
    }
}
