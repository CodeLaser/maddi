package io.codelaser.maddi.cst.impl.info;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.impl.runtime.RuntimeImpl;

public class TestIdentity {

    @DisplayName("an identity decides equality and hash; without one, equality is by name")
    @Test
    public void test() {
        Runtime r = new RuntimeImpl();
        TypeInfo t1 = r.newTypeInfo(r.stringTypeInfo(), "X");
        TypeInfo t2 = r.newTypeInfo(r.stringTypeInfo(), "X");
        FieldInfo f1 = r.newFieldInfo("f", false, r.intParameterizedType(), t1);
        FieldInfo f2 = r.newFieldInfo("f", false, r.intParameterizedType(), t1);
        FieldInfo f3 = r.newFieldInfo("f", false, r.intParameterizedType(), t1);
        assertEquals(f1, f2, "by name");
        assertEquals(t1, t2, "by name");

        f1.setIdentity("a");
        f2.setIdentity("b");
        assertNotEquals(f1, f2);
        assertNotEquals(f1, f3, "one side without an identity");
        assertNotEquals(f3, f1);
        f3.setIdentity("a");
        assertEquals(f1, f3);
        assertEquals(f1.hashCode(), f3.hashCode());
        f3.setIdentity("a");
        assertThrows(IllegalStateException.class, () -> f3.setIdentity("c"));

        t1.setIdentity(1);
        assertNotEquals(t1, t2);
        t2.setIdentity(1);
        assertEquals(t1, t2);
        assertEquals(t1.hashCode(), t2.hashCode());
    }
}
