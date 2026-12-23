package io.codelaser.maddi.cst.impl.expression;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.expression.*;

public class TestFloatConstant extends CommonTest {
    private final VariableExpression f = r.newVariableExpression(createVariable("f", r.floatParameterizedType()));
    private final FloatConstant c = r.newFloat(1.5f);

    @DisplayName("the negation of each type of numeric constant has the opposite value")
    @Test
    public void negate() {
        for (Numeric n : List.of(r.newInt(3), r.newLong(3), r.newShort((short) 3), r.newByte((byte) 3),
                r.newDouble(1.5), c)) {
            assertEquals(-n.doubleValue(), r.negate(n).numericValue(), "the negation of " + n);
            assertEquals(n, r.negate(r.negate(n)), "the negation of the negation of " + n);
        }
    }

    @DisplayName("f==1.5F and 1.5F==f compare with 1.5, not with -1.5")
    @Test
    public void equality() {
        assertEquals("1.5==f", r.equals(f, c).toString());
        assertEquals("1.5==f", r.equals(c, f).toString());
    }

    @DisplayName("x==c and c==x are the same condition, with the value of c")
    @Test
    public void eitherSide() {
        eitherSide("1.5==f", f, c);
        eitherSide("2==f", f, r.newFloat(2f));
        eitherSide("0==f", f, r.newFloat(-0f));
        eitherSide("1.0000000150474662E30==f", f, r.newFloat(1e30f));
        VariableExpression d = r.newVariableExpression(createVariable("d", r.doubleParameterizedType()));
        eitherSide("0.1==d", d, r.newDouble(0.1));
        eitherSide("2==d", d, r.newDouble(2));
        eitherSide("10000000000L==d", d, r.newDouble(1e10));
        eitherSide("1.0E30==d", d, r.newDouble(1e30));
        eitherSide("-Infinity==d", d, r.newDouble(Double.NEGATIVE_INFINITY));
        // these were computed as a double: 9007199254740992L==n and 9223372036854775807L==n
        VariableExpression n = r.newVariableExpression(createVariable("n", r.longParameterizedType()));
        eitherSide("9007199254740993L==n", n, r.newLong(9007199254740993L));
        eitherSide("-9223372036854775808L==n", n, r.newLong(Long.MIN_VALUE));
        VariableExpression k = r.newVariableExpression(createVariable("k", r.intParameterizedType()));
        eitherSide("-2147483648==k", k, r.newInt(Integer.MIN_VALUE));
        VariableExpression b = r.newVariableExpression(createVariable("b", r.byteParameterizedType()));
        eitherSide("-128==b", b, r.newByte(Byte.MIN_VALUE));
    }

    private void eitherSide(String expected, Expression x, Expression constant) {
        assertEquals(expected, r.equals(constant, x).toString());
        assertEquals(expected, r.equals(x, constant).toString());
        assertEquals(r.equals(constant, x), r.equals(x, constant));
    }

    @DisplayName("1.5F<f compares with 1.5, not with -1.5")
    @Test
    public void inequality() {
        assertEquals("f>1.5", r.less(c, f, false).toString());
        assertEquals("f<1.5F", r.less(f, c, false).toString());
    }
}
