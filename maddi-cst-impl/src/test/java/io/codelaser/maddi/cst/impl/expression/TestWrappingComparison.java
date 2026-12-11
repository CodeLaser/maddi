/*
 * maddi: a modification analyzer for duplication detection and immutability.
 * Copyright 2020-2026, CodeLaser BV, https://github.com/CodeLaser/maddi
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.codelaser.maddi.cst.impl.expression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.expression.BinaryOperator;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.GreaterThanZero;
import io.codelaser.maddi.cst.api.info.MethodInfo;

/**
 * Java's int arithmetic wraps; the comparison normal form reads its sums as exact (#252). A comparison over source
 * arithmetic keeps its operator; one over plain operands is normalised as before.
 */
public class TestWrappingComparison extends CommonTest {

    private BinaryOperator op(Expression lhs, MethodInfo operator, Expression rhs) {
        return r.newBinaryOperatorBuilder().setLhs(lhs).setRhs(rhs).setOperator(operator)
                .setPrecedence(r.precedenceOfBinaryOperator(operator))
                .setParameterizedType(operator == r.plusOperatorInt() || operator == r.minusOperatorInt()
                                      || operator == r.multiplyOperatorInt()
                        ? r.intParameterizedType() : r.booleanParameterizedType())
                .build();
    }

    private Expression eval(BinaryOperator bo) {
        return r.binaryOperator(bo.lhs(), bo.rhs(), bo);
    }

    @DisplayName("now - deadline >= 0 is not now >= deadline: the subtraction may wrap")
    @Test
    public void wrapSafeIdiom() {
        Expression difference = eval(op(i, r.minusOperatorInt(), k)); // i - k, evaluated: i + -k
        Expression comparison = eval(op(difference, r.greaterEqualsOperatorInt(), r.intZero()));
        BinaryOperator kept = assertInstanceOf(BinaryOperator.class, comparison, comparison::toString);
        assertEquals(r.greaterEqualsOperatorInt(), kept.operator());
        assertEquals(difference, kept.lhs());
    }

    @DisplayName("a sum, a product or a negation on either side keeps the comparison as written")
    @Test
    public void arithmeticOnEitherSide() {
        Expression sum = eval(op(i, r.plusOperatorInt(), r.intOne()));
        assertInstanceOf(BinaryOperator.class, eval(op(sum, r.greaterOperatorInt(), r.intZero())));
        assertInstanceOf(BinaryOperator.class, eval(op(j, r.lessOperatorInt(), sum)));
        Expression product = r.product(r.newInt(2), i);
        assertInstanceOf(BinaryOperator.class, eval(op(product, r.greaterOperatorInt(), r.intZero())));
        Expression negated = r.negate(i);
        assertInstanceOf(BinaryOperator.class, eval(op(negated, r.lessEqualsOperatorInt(), k)));
    }

    @DisplayName("plain operands are normalised as before")
    @Test
    public void plainOperands() {
        Expression ge = eval(op(i, r.greaterEqualsOperatorInt(), k));
        assertInstanceOf(GreaterThanZero.class, ge);
        assertEquals("i>=k", ge.toString());
        Expression gt = eval(op(i, r.greaterOperatorInt(), r.intZero()));
        assertInstanceOf(GreaterThanZero.class, gt);
        assertEquals("i>=1", gt.toString());
    }
}
