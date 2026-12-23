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
        assertEquals("1.5F==f", r.equals(c, f).toString());
    }

    @DisplayName("1.5F<f compares with 1.5, not with -1.5")
    @Test
    public void inequality() {
        assertEquals("f>1.5", r.less(c, f, false).toString());
        assertEquals("f<1.5F", r.less(f, c, false).toString());
    }
}
