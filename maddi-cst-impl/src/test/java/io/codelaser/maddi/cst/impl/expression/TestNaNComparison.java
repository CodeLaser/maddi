package io.codelaser.maddi.cst.impl.expression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.expression.Expression;

/**
 * Every ordering comparison with NaN is false, so the negation of one is not the flipped comparison (maddi#270).
 * i, j, k are ints, l, m, n are doubles.
 */
public class TestNaNComparison extends CommonTest {

    @DisplayName("!(l < m) is not l >= m")
    @Test
    public void negationStays() {
        Expression lt = r.less(l, m, false);
        Expression notLt = r.negate(lt);
        assertEquals("!(m>l)", notLt.toString());
        assertEquals(lt, r.negate(notLt));
        assertEquals("!(l<2.5)", r.negate(r.less(l, r.newDouble(2.5), false)).toString());
        assertEquals("!(l>=0)", r.negate(r.greater(l, r.intZero(), true)).toString());
        assertEquals("!(dd>=0)", r.negate(r.greater(dd, r.intZero(), true)).toString(), "boxed");
        assertEquals("!(l>=i)", r.negate(r.greater(l, i, true)).toString(), "one operand is a double");
    }

    @DisplayName("an int is never NaN, whatever it is compared to")
    @Test
    public void integralOperandsFlip() {
        assertEquals("i>=j", r.negate(r.less(i, j, false)).toString());
        assertEquals("i<3", r.negate(r.greater(i, r.newInt(3), true)).toString());
        assertEquals("i<=2.5", r.negate(r.greater(i, r.newDouble(2.5), false)).toString());
    }

    @DisplayName("a comparison and its negation still meet in And and Or")
    @Test
    public void complements() {
        Expression lt = r.less(l, m, false);
        Expression notLt = r.negate(lt);
        assertTrue(r.isNegationOf(lt, notLt));
        assertTrue(r.isNegationOf(notLt, lt));
        assertFalse(r.isNegationOf(lt, r.greater(l, m, true)));
        assertEquals("false", r.and(lt, notLt).toString());
        assertEquals("true", r.or(lt, notLt).toString());
        assertEquals(lt, r.or(r.and(a, lt), r.and(r.negate(a), lt)));
        assertEquals(r.or(lt, a), r.or(lt, r.and(notLt, a)));
        assertEquals("false", r.and(lt, r.greater(l, m, true)).toString(), "exclusive, also for NaN");
    }

    @DisplayName("l < m || l >= m is false for NaN")
    @Test
    public void disjunctionIsNoTautology() {
        assertEquals("m>l||l>=m", r.or(r.less(l, m, false), r.greater(l, m, true)).toString());
        assertEquals("l<=2.5||l>2.5",
                r.or(r.less(l, r.newDouble(2.5), true), r.greater(l, r.newDouble(2.5), false)).toString());
        assertEquals("m>l||l>m", r.or(r.less(l, m, false), r.greater(l, m, false)).toString(), "not l != m");
    }

    @DisplayName("the guard x < min || x >= max")
    @Test
    public void guard() {
        Expression outside = r.or(r.less(l, m, false), r.greater(l, n, true));
        assertEquals("!(m>l)&&!(l>=n)", r.negate(outside).toString());
        assertEquals(outside, r.negate(r.negate(outside)));
    }
}
