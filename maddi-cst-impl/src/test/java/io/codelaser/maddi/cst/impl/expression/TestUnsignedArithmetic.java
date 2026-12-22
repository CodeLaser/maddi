package io.codelaser.maddi.cst.impl.expression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.expression.BinaryOperator;
import io.codelaser.maddi.cst.api.expression.Cast;
import io.codelaser.maddi.cst.api.expression.ConstantExpression;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.type.ParameterizedType;

/**
 * The unsigned integers in the evaluator (maddi#266). Their arithmetic wraps, as int's does (maddi#252): with u = 1
 * and v = 2, {@code u - v} is 4294967295, so {@code u - v > 0} holds and {@code u > v} does not. An unsigned literal
 * is a cast of the constant's signed bits, and nothing may compute with those bits as if they were the value.
 */
public class TestUnsignedArithmetic extends CommonTest {

    private final ParameterizedType uint = r.unsignedIntTypeInfo().asSimpleParameterizedType();
    private final Expression u = r.newVariableExpression(createVariable("u", uint));
    private final Expression v = r.newVariableExpression(createVariable("v", uint));

    private Expression literal(int bits) {
        Expression constant = r.newInt(bits);
        Cast cast = r.newCastBuilder().setExpression(constant).setParameterizedType(uint).build();
        return r.cast(constant, cast);
    }

    private Expression eval(Expression lhs, MethodInfo operator, Expression rhs, ParameterizedType type) {
        BinaryOperator bo = r.newBinaryOperatorBuilder().setLhs(lhs).setRhs(rhs).setOperator(operator)
                .setPrecedence(r.precedenceOfBinaryOperator(operator)).setParameterizedType(type).build();
        return r.binaryOperator(bo);
    }

    private Expression compare(Expression lhs, MethodInfo operator, Expression rhs) {
        return eval(lhs, operator, rhs, r.booleanParameterizedType());
    }

    @Test
    public void unsignedTypesAreIntegers() {
        for (TypeInfo ti : List.of(r.unsignedByteTypeInfo(), r.unsignedShortTypeInfo(), r.unsignedIntTypeInfo(),
                r.unsignedLongTypeInfo())) {
            assertTrue(ti.asSimpleParameterizedType().isMathematicallyInteger(), ti.simpleName());
            assertTrue(r.boxed(ti).asSimpleParameterizedType().isMathematicallyInteger(), ti.simpleName());
        }
        assertFalse(r.decimalTypeInfo().asSimpleParameterizedType().isMathematicallyInteger());
    }

    @Test
    public void aComparisonKeepsItsWrappingSubtraction() {
        Expression difference = eval(u, r.minusOperatorInt(), v, uint);
        Expression greater = compare(u, r.greaterOperatorInt(), v);
        assertEquals("u>v", greater.toString());

        Expression withIntZero = compare(difference, r.greaterOperatorInt(), r.intZero());
        assertEquals("u-v>=1", withIntZero.toString());
        assertNotEquals(greater, withIntZero);

        // as the C# front end writes the zero: 0u
        Expression withUnsignedZero = compare(difference, r.greaterOperatorInt(), literal(0));
        assertEquals("u-v>(uint)0", withUnsignedZero.toString());
        assertNotEquals(greater, withUnsignedZero);
    }

    @Test
    public void anUnsignedLiteralStaysACast() {
        Expression big = literal(Integer.MIN_VALUE);
        assertInstanceOf(Cast.class, big);
        assertEquals("(uint)-2147483648", big.toString());
        assertEquals(uint, big.parameterizedType());

        // widened: 4294967295, not -1
        Expression max = literal(-1);
        Cast toLong = r.newCastBuilder().setExpression(max).setParameterizedType(r.longParameterizedType()).build();
        assertEquals("(long)(uint)-1", r.cast(max, toLong).toString());
    }

    /** With signed semantics, 2147483648u > 1u would be false, 4294967295u / 2u would be 0, and % 2u would be -1. */
    @Test
    public void constantsAreNotFoldedAsSigned() {
        Expression big = literal(Integer.MIN_VALUE);
        Expression max = literal(-1);
        for (Expression e : List.of(compare(big, r.greaterOperatorInt(), literal(1)),
                compare(literal(1), r.lessOperatorInt(), big),
                eval(max, r.divideOperatorInt(), literal(2), uint),
                eval(max, r.remainderOperatorInt(), literal(2), uint),
                eval(max, r.signedRightShiftOperatorInt(), r.intOne(), uint))) {
            assertFalse(e instanceof ConstantExpression<?>, e.toString());
        }
    }
}
