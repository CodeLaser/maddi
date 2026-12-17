package io.codelaser.maddi.cst.impl.expression;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.info.MethodInfo;

/**
 * Two comparisons in one {@code &&} or {@code ||}: what the one says about the other. These had another value than the
 * condition they came from; TestOperandOrder's random conditions found them (CodeLaser/maddi#257).
 */
public class TestCombineComparisons extends CommonTest {

    private final MethodInfo lt = r.lessOperatorInt();
    private final MethodInfo le = r.lessEqualsOperatorInt();
    private final MethodInfo gt = r.greaterOperatorInt();
    private final MethodInfo ge = r.greaterEqualsOperatorInt();
    private final MethodInfo eq = r.equalsOperatorInt();
    private final MethodInfo ne = r.notEqualsOperatorInt();

    private Expression compare(Expression lhs, MethodInfo operator, Expression rhs) {
        return r.sortAndSimplify(true, r.newBinaryOperatorBuilder().setLhs(lhs).setRhs(rhs).setOperator(operator)
                .setPrecedence(r.precedenceOfBinaryOperator(operator))
                .setParameterizedType(r.booleanParameterizedType()).build());
    }

    private Expression compare(Expression lhs, MethodInfo operator, int rhs) {
        return compare(lhs, operator, r.newInt(rhs));
    }

    private Expression compare(Expression lhs, MethodInfo operator, double rhs) {
        return compare(lhs, operator, r.newDouble(rhs));
    }

    private String and(Expression... es) {
        return r.and(Arrays.asList(es)).toString();
    }

    private String or(Expression... es) {
        return r.or(Arrays.asList(es)).toString();
    }

    @DisplayName("an upper and a lower bound that leave one value")
    @Test
    public void oneValueLeft() {
        assertEquals("1==i", and(compare(i, lt, 2), compare(i, gt, 0)));
        assertEquals("1==i", and(compare(i, ge, 1), compare(i, le, 1)));
        assertEquals("1==i", and(compare(i, eq, 1), compare(i, lt, 2)));
        assertEquals("false", and(compare(i, eq, 2), compare(i, lt, 2)));
        assertEquals("false", and(compare(i, ge, 2), compare(i, lt, 2)));
        assertEquals("false", and(compare(l, ge, 2.0), compare(l, lt, 2.0)));
        assertEquals("0.5==l", and(compare(l, ge, 0.5), compare(l, le, 0.5)));
    }

    @DisplayName("equal to another variable is not different from a constant")
    @Test
    public void variableAndConstant() {
        assertEquals("1==k&&j!=k", and(compare(k, ne, j), compare(k, eq, 1)));
        assertEquals("1!=k&&j==k", and(compare(j, eq, k), compare(k, ne, 1)));
        assertEquals("1==k&&j==k", and(compare(j, eq, k), compare(k, eq, 1)));
        assertEquals("1==k", and(compare(k, eq, 1), compare(k, ne, 2)), "two constants");
        assertEquals("false", and(compare(k, eq, 1), compare(k, eq, 2)), "two constants");
    }

    @DisplayName("less or greater is not always true")
    @Test
    public void lessOrGreater() {
        assertEquals("j>i||i>j", or(compare(i, lt, j), compare(i, gt, j)));
        assertEquals("true", or(compare(i, le, j), compare(i, gt, j)));
    }

    @DisplayName("the weaker of two bounds in a disjunction")
    @Test
    public void weakerBound() {
        assertEquals(compare(l, gt, 1.0).toString(), or(compare(l, gt, 1.0), compare(l, ge, 3.0)));
        assertEquals(compare(l, ge, 1.0).toString(), or(compare(l, gt, 1.0), compare(l, ge, 1.0)));
        assertEquals(compare(l, le, 1.0).toString(), or(compare(l, lt, 1.0), compare(l, le, 1.0)));
    }

    @DisplayName("two variables, one of them bounded on one side only")
    @Test
    public void twoVariables() {
        assertEquals(4, r.and(compare(i, ge, 0), compare(j, ge, 0), compare(j, le, 5), compare(j, gt, i))
                .toString().split("&&").length);
    }
}
