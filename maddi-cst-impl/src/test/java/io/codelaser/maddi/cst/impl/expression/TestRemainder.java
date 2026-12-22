package io.codelaser.maddi.cst.impl.expression;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.expression.Expression;

public class TestRemainder extends CommonTest {

    @DisplayName("x % 1 is 0 for an int, the fraction for a double")
    @Test
    public void one() {
        assertEquals("0", r.remainder(i, r.intOne()).toString());
        assertEquals("0", r.remainder(r.newInt(5), r.intOne()).toString());
        assertEquals("l%1", r.remainder(l, r.intOne()).toString());
        assertEquals("2.5%1", r.remainder(r.newDouble(2.5), r.intOne()).toString());
    }

    @DisplayName("constants")
    @Test
    public void constants() {
        assertEquals("2", r.remainder(r.newInt(5), r.newInt(3)).toString());
        assertEquals("-2", r.remainder(r.newInt(-5), r.newInt(3)).toString());
        assertEquals("5%0", r.remainder(r.newInt(5), r.intZero()).toString(), "throws when it is executed");
        assertEquals("5/0", r.divide(r.newInt(5), r.intZero()).toString());
    }

    @DisplayName("1 == k%3 && j == k is not false")
    @Test
    public void inAnd() {
        for (int m : new int[]{0, 3}) {
            Expression kModM = r.equals(r.intOne(), r.remainder(k, r.newInt(m)));
            for (Expression other : new Expression[]{i, j, r.newInt(4)}) {
                Expression equal = r.equals(other, k);
                assertEquals(2, r.and(kModM, equal).toString().split("&&").length, equal::toString);
                assertEquals(2, r.and(equal, kModM).toString().split("&&").length, equal::toString);
            }
        }
    }
}
