package io.codelaser.maddi.java.openjdk.expression;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.statement.ReturnStatement;
import io.codelaser.maddi.java.openjdk.CommonTest;

/** CodeLaser/maddi#257: in the normal form, a check stays in front of what it protects. */
public class TestShortCircuitOrder extends CommonTest {

    @Language("java")
    private static final String INPUT = """
            package a.b;
            class X {
                static class S { int type; S next; boolean ok() { return true; } }
                static class I extends S { int iftype; }
                int type;
                boolean cast() { return type == 2 && ((I) (Object) this).iftype == 1; }
                boolean otherVariable(S exp, I l1) { return exp.type == 5 && l1.iftype == 3; }
                boolean index(int i, int[] a) { return i < a.length && a[i] == 1; }
                boolean chain(S z) { return z != null && z.next != null && z.next.type == 1; }
                boolean chainOr(S z) { return z == null || z.next == null || z.next.type == 1; }
                boolean call(S z) { return z.ok() && z.type == 1; }
                boolean pattern(Object z, int k) { return k > 3 && z instanceof I i && i.iftype == 1; }
                boolean boxed(Integer b, boolean a) { return b != null && a && b == 3; }
                boolean free(int n, int b) { return n == 3 && b == 4; }
            }
            """;

    private String normal(TypeInfo X, String method) {
        ReturnStatement rs = (ReturnStatement) X.methods().stream().filter(m -> method.equals(m.name())).findFirst()
                .orElseThrow().methodBody().statements().getFirst();
        return runtime.sortAndSimplify(true, rs.expression()).toString();
    }

    @DisplayName("checks and what they protect")
    @Test
    public void test() {
        TypeInfo X = scan("a.b.X", INPUT);
        assertEquals("2==this.type&&1==((I)(Object)this).iftype", normal(X, "cast"));
        assertEquals("5==exp.type&&3==l1.iftype", normal(X, "otherVariable"));
        assertEquals("a.length>i&&1==a[i]", normal(X, "index"));
        assertEquals("null!=z&&null!=z.next&&1==z.next.type", normal(X, "chain"));
        assertEquals("null==z||null==z.next||1==z.next.type", normal(X, "chainOr"));
        assertEquals("z.ok()&&1==z.type", normal(X, "call"));
        assertEquals("k>=4&&z instanceof I i&&1==i.iftype", normal(X, "pattern"));
        assertEquals("null!=b&&a&&3==b", normal(X, "boxed"), "3==b unboxes");
        assertEquals("3==n&&4==b", normal(X, "free"));
    }
}
