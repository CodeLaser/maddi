package io.codelaser.maddi.cst.impl.expression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.info.MethodInfo;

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
        assertEquals("l>=m||m>l", r.or(r.less(l, m, false), r.greater(l, m, true)).toString());
        assertEquals("l<=2.5||l>2.5",
                r.or(r.less(l, r.newDouble(2.5), true), r.greater(l, r.newDouble(2.5), false)).toString());
        assertEquals("l>m||m>l", r.or(r.less(l, m, false), r.greater(l, m, false)).toString(), "not l != m");
    }

    @DisplayName("the guard x < min || x >= max")
    @Test
    public void guard() {
        Expression outside = r.or(r.less(l, m, false), r.greater(l, n, true));
        assertEquals("!(m>l)&&!(l>=n)", r.negate(outside).toString());
        assertEquals(outside, r.negate(r.negate(outside)));
    }

    private Expression compare(Expression lhs, MethodInfo operator, Expression rhs) {
        return r.sortAndSimplify(true, r.newBinaryOperatorBuilder().setLhs(lhs).setRhs(rhs).setOperator(operator)
                .setPrecedence(r.precedenceOfBinaryOperator(operator))
                .setParameterizedType(r.booleanParameterizedType()).build());
    }

    @DisplayName("NaN is not equal to itself (maddi#272)")
    @Test
    public void selfComparison() {
        Expression eq = compare(l, r.equalsOperatorInt(), l);
        assertEquals("l==l", eq.toString());
        Expression ne = compare(l, r.notEqualsOperatorInt(), l);
        assertEquals("l!=l", ne.toString());
        assertEquals(ne, r.negate(eq));
        assertEquals("false", r.and(eq, ne).toString());
        assertEquals("true", r.or(eq, ne).toString());
        assertEquals("l>=l", compare(l, r.greaterEqualsOperatorInt(), l).toString());
        assertEquals("l>=l", compare(l, r.lessEqualsOperatorInt(), l).toString());
        assertEquals("false", compare(l, r.lessOperatorInt(), l).toString(), "also for NaN");
        assertEquals("false", compare(l, r.greaterOperatorInt(), l).toString());
        Expression ge = compare(l, r.greaterEqualsOperatorInt(), l);
        assertEquals("l>=2&&l>=l", r.and(r.greater(l, r.newInt(2), true), ge).toString(), "the solver accepts it");
        // evaluating again changes nothing
        assertEquals(eq, r.sortAndSimplify(true, eq));
        assertEquals(ne, r.sortAndSimplify(true, ne));
    }

    @DisplayName("an int, a boolean and a reference are equal to themselves")
    @Test
    public void selfComparisonWithoutNaN() {
        for (Expression e : new Expression[]{i, x, a}) {
            assertEquals("true", compare(e, r.equalsOperatorInt(), e).toString());
            assertEquals("false", compare(e, r.notEqualsOperatorInt(), e).toString());
        }
        assertEquals("true", compare(i, r.greaterEqualsOperatorInt(), i).toString());
        assertEquals("true", compare(s, r.equalsOperatorObject(), s).toString());
        assertEquals("true", compare(dd, r.equalsOperatorObject(), dd).toString(), "the same object");
        VariableExpression array = r.newVariableExpression(createVariable("array",
                r.doubleParameterizedType().copyWithArrays(1)));
        assertEquals("true", compare(array, r.equalsOperatorObject(), array).toString());
        assertEquals("true", r.equals(array, array).toString());
    }

    @DisplayName("a value that may be NaN does not disappear from a sum")
    @Test
    public void termsDoNotCancel() {
        assertEquals("0", r.sum(i, r.negate(i)).toString());
        assertEquals("j", r.sum(r.sum(i, j), r.negate(i)).toString());
        for (Expression e : new Expression[]{r.sum(l, r.negate(l)), r.sum(r.sum(l, m), r.negate(l)),
                r.equals(r.sum(l, m), l), r.sum(r.sum(l, i), r.negate(l))}) {
            assertTrue(e.variables(r.descendModeYes()).anyMatch(v -> "l".equals(v.simpleName())), e::toString);
        }
        assertEquals("2*l", r.sum(l, l).toString());
    }

    private Expression arithmetic(Expression lhs, MethodInfo operator, Expression rhs) {
        return r.sortAndSimplify(true, r.newBinaryOperatorBuilder().setLhs(lhs).setRhs(rhs).setOperator(operator)
                .setPrecedence(r.precedenceOfBinaryOperator(operator))
                .setParameterizedType(r.widestType(lhs.parameterizedType(), rhs.parameterizedType())).build());
    }

    @DisplayName("0*x, 0/x and 0%x are not always 0 (maddi#272)")
    @Test
    public void zero() {
        Expression zero = r.newDouble(0.0);
        assertEquals("0*l", arithmetic(r.intZero(), r.multiplyOperatorInt(), l).toString());
        assertEquals("0*l", arithmetic(l, r.multiplyOperatorInt(), r.intZero()).toString());
        assertEquals("0/l", arithmetic(r.intZero(), r.divideOperatorInt(), l).toString());
        assertEquals("0%l", arithmetic(r.intZero(), r.remainderOperatorInt(), l).toString());
        assertEquals("0.0/i", arithmetic(zero, r.divideOperatorInt(), i).toString(), "i may be 0");
        assertEquals("0.0%i", arithmetic(zero, r.remainderOperatorInt(), i).toString());
        assertEquals("0.0/0.0", arithmetic(zero, r.divideOperatorInt(), zero).toString(), "this is how to write NaN");
        assertEquals("0.0%0.0", arithmetic(zero, r.remainderOperatorInt(), zero).toString());
    }

    @DisplayName("where no NaN can come out, the result is 0")
    @Test
    public void zeroWithoutNaN() {
        assertEquals("0", arithmetic(r.intZero(), r.multiplyOperatorInt(), i).toString());
        assertEquals("0.0", arithmetic(r.newDouble(0.0), r.multiplyOperatorInt(), i).toString());
        assertEquals("0.0", arithmetic(r.intZero(), r.multiplyOperatorInt(), r.newDouble(2.5)).toString());
        assertEquals("0", arithmetic(r.intZero(), r.divideOperatorInt(), i).toString());
        assertEquals("0", arithmetic(r.intZero(), r.remainderOperatorInt(), i).toString());
        assertEquals("0.0", arithmetic(r.intZero(), r.divideOperatorInt(), r.newDouble(2.5)).toString());
        assertEquals("0.0", arithmetic(r.intZero(), r.remainderOperatorInt(), r.newDouble(2.5)).toString());
    }

    @DisplayName("0*x in a comparison or a sum")
    @Test
    public void zeroTimesInContext() {
        Expression zeroL = r.product(r.intZero(), l);
        assertEquals("0==0*l", r.equals(zeroL, r.intZero()).toString(), "not 0==l");
        assertEquals("l+0*l", r.sum(l, zeroL).toString(), "NaN when l is infinite");
        Expression ge = r.greater(zeroL, m, true);
        assertEquals(3, r.and(r.greater(l, r.newInt(2), true), r.greater(m, r.newInt(2), true), ge)
                .toString().split("&&").length, "the solver accepts it");
        assertEquals(2, r.and(r.greater(l, r.newInt(2), true), r.greater(zeroL, r.newInt(1), true))
                .toString().split("&&").length);
    }
}
