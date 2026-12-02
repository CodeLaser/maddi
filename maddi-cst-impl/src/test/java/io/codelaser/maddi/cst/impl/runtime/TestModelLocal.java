package io.codelaser.maddi.cst.impl.runtime;

import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.runtime.Runtime;

public class TestModelLocal {

    @DisplayName("one object per key and runtime, none shared between runtimes")
    @Test
    public void test() {
        Runtime r1 = new RuntimeImpl();
        Runtime r2 = new RuntimeImpl();
        Object a = r1.modelLocal("k", Object::new);
        assertSame(a, r1.modelLocal("k", Object::new));
        assertNotSame(a, r1.modelLocal("other", Object::new));
        assertNotSame(a, r2.modelLocal("k", Object::new));
    }
}
