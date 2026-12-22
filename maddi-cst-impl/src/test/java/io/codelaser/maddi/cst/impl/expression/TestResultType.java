package io.codelaser.maddi.cst.impl.expression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.type.ParameterizedType;

/**
 * An arithmetic operator keeps the result type the front end gave it (maddi#269).
 */
public class TestResultType extends CommonTest {
    private final ParameterizedType intType = r.intParameterizedType();
    private final ParameterizedType longType = r.longParameterizedType();
    private final ParameterizedType doubleType = r.doubleParameterizedType();
    private final MethodInfo plus = r.plusOperatorInt();
    private final MethodInfo minus = r.minusOperatorInt();
    private final MethodInfo times = r.multiplyOperatorInt();
    private final MethodInfo div = r.divideOperatorInt();
    private final MethodInfo rem = r.remainderOperatorInt();

    private Expression local(String name, ParameterizedType type) {
        return r.newVariableExpression(createVariable(name, type));
    }

    private Expression binary(Expression lhs, MethodInfo operator, Expression rhs, ParameterizedType type) {
        return r.newBinaryOperatorBuilder().setLhs(lhs).setRhs(rhs).setOperator(operator)
                .setPrecedence(r.precedenceOfBinaryOperator(operator)).setParameterizedType(type).build();
    }

    private Expression cast(ParameterizedType type, Expression e) {
        return r.newCastBuilder().setExpression(e).setParameterizedType(type)
                .setSource(r.newParserSource("-", 0, 0, 1, 1)).build();
    }

    // evaluating again changes nothing
    private void check(String expected, ParameterizedType type, Expression e) {
        Expression once = r.sortAndSimplify(true, e);
        assertEquals(expected, once.toString());
        assertEquals(type, once.parameterizedType(), expected);
        Expression twice = r.sortAndSimplify(true, once);
        assertEquals(expected, twice.toString());
        assertEquals(type, twice.parameterizedType(), expected);
    }

    @DisplayName("byte + byte is an int, so (byte) (b + c) keeps its cast")
    @Test
    public void smallTypes() {
        for (ParameterizedType small : List.of(r.byteParameterizedType(), r.shortParameterizedType(),
                r.charParameterizedType())) {
            Expression p = local("p", small);
            Expression q = local("q", small);
            for (MethodInfo operator : List.of(plus, minus, times, div, rem)) {
                Expression e = binary(p, operator, q, intType);
                check("p" + operator.name() + "q", intType, e);
                check("(" + small.typeInfo().simpleName() + ")(p" + operator.name() + "q)", small, cast(small, e));
                // the usual check for overflow
                Expression fits = r.sortAndSimplify(true,
                        binary(cast(small, e), r.equalsOperatorInt(), e, r.booleanParameterizedType()));
                assertFalse(fits.isBoolValueTrue(), fits::toString);
            }
            check("(int)p", intType, binary(p, plus, r.intZero(), intType));
        }
    }

    @DisplayName("1.0 * i / j divides doubles")
    @Test
    public void foldedToOperand() {
        Expression one = r.newDouble(1.0);
        check("(double)i/j", doubleType, binary(binary(one, times, i, doubleType), div, j, doubleType));
        check("3.0/2", doubleType, binary(binary(one, times, r.newInt(3), doubleType), div, r.newInt(2), doubleType));
        check("3.0/i", doubleType, binary(binary(one, times, r.newInt(3), doubleType), div, i, doubleType));
        check("(double)(i/j)", doubleType, binary(binary(i, div, j, intType), times, one, doubleType));
        // the first division is one of ints
        check("i/j/2.5", doubleType, binary(binary(i, div, j, intType), div, r.newDouble(2.5), doubleType));
        check("(long)i*j", longType, binary(binary(r.newLong(1), times, i, longType), times, j, longType));
        check("(long)(i*j)", longType, binary(binary(i, times, j, intType), plus, r.newLong(0), longType));
    }

    @DisplayName("long * float is a float")
    @Test
    public void longAndFloat() {
        ParameterizedType floatType = r.floatParameterizedType();
        Expression n = local("n", longType);
        check("(float)n", floatType, binary(n, times, r.newFloat(1.0f), floatType));
        check("f*n", floatType, binary(n, times, local("f", floatType), floatType));
    }

    @DisplayName("unsigned operands: the type is the front end's")
    @Test
    public void unsigned() {
        ParameterizedType ubyte = r.unsignedByteTypeInfo().asSimpleParameterizedType();
        ParameterizedType uint = r.unsignedIntTypeInfo().asSimpleParameterizedType();
        Expression p = local("p", ubyte);
        Expression u = local("u", uint);
        check("p+p2", intType, binary(p, plus, local("p2", ubyte), intType));
        check("i+u", longType, binary(u, plus, i, longType));
        check("2*u", uint, binary(u, plus, u, uint));
        // a constant stays an int
        check("0", intType, binary(u, minus, u, uint));
    }

    @DisplayName("nothing changes where the types are the same")
    @Test
    public void same() {
        check("i+j", intType, binary(i, plus, j, intType));
        check("i", intType, binary(i, plus, r.intZero(), intType));
        check("0", intType, binary(i, minus, i, intType));
        check("l+m", doubleType, binary(l, plus, m, doubleType));
    }
}
