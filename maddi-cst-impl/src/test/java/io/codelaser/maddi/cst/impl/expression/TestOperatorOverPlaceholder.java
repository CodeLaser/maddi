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

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.expression.BinaryOperator;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.type.ParameterizedType;

/**
 * An operand that a front end could not convert is an empty expression, a placeholder. Nothing is known of its value,
 * and two of them with the same message are equal without standing for the same code: an operator over one stays as it
 * is written. {@code ||} threw, and the Kotlin method holding it, with its callers, was left out of the link
 * analysis: 799 methods of maddi's own tree (2026-12-17).
 */
public class TestOperatorOverPlaceholder extends CommonTest {

    private final Expression unknown = r.newEmptyExpression("k2-unresolved-call:asString");
    private final Expression unknown2 = r.newEmptyExpression("k2-unresolved-call:asString");

    private Expression simplify(Expression lhs, MethodInfo operator, Expression rhs, ParameterizedType type) {
        return r.sortAndSimplify(true, r.newBinaryOperatorBuilder().setLhs(lhs).setRhs(rhs).setOperator(operator)
                .setPrecedence(r.precedenceOfBinaryOperator(operator)).setParameterizedType(type).build());
    }

    private void kept(Expression lhs, MethodInfo operator, Expression rhs, ParameterizedType type) {
        Expression e = simplify(lhs, operator, rhs, type);
        BinaryOperator bo = assertInstanceOf(BinaryOperator.class, e, () -> operator.name() + " gives " + e);
        assertEquals(operator, bo.operator());
        assertEquals(List.of(lhs, rhs), List.of(bo.lhs(), bo.rhs()));
        assertEquals(type, bo.parameterizedType());
    }

    @DisplayName("|| and &&")
    @Test
    public void booleanOperators() {
        for (MethodInfo operator : List.of(r.orOperatorBool(), r.andOperatorBool())) {
            kept(a, operator, unknown, r.booleanParameterizedType());
            kept(unknown, operator, a, r.booleanParameterizedType());
            kept(unknown, operator, unknown2, r.booleanParameterizedType());
        }
    }

    @DisplayName("two placeholders are not the same value")
    @Test
    public void equality() {
        for (MethodInfo operator : List.of(r.equalsOperatorInt(), r.equalsOperatorObject(), r.notEqualsOperatorInt(),
                r.notEqualsOperatorObject())) {
            kept(unknown, operator, unknown2, r.booleanParameterizedType());
        }
        kept(unknown, r.equalsOperatorObject(), r.nullConstant(), r.booleanParameterizedType());
    }

    @DisplayName("arithmetic and comparison")
    @Test
    public void arithmetic() {
        for (MethodInfo operator : List.of(r.plusOperatorInt(), r.minusOperatorInt(), r.multiplyOperatorInt(),
                r.divideOperatorInt(), r.remainderOperatorInt())) {
            kept(i, operator, unknown, r.intParameterizedType());
            kept(unknown, operator, unknown2, r.intParameterizedType());
        }
        for (MethodInfo operator : List.of(r.lessOperatorInt(), r.lessEqualsOperatorInt(), r.greaterOperatorInt(),
                r.greaterEqualsOperatorInt())) {
            kept(i, operator, unknown, r.booleanParameterizedType());
            kept(unknown, operator, unknown2, r.booleanParameterizedType());
        }
    }

    @DisplayName("the rest of the condition is simplified, and the result can be negated")
    @Test
    public void inALargerCondition() {
        Expression or = simplify(a, r.orOperatorBool(), unknown, r.booleanParameterizedType());
        assertEquals("true", simplify(or, r.orOperatorBool(), r.constantTrue(), r.booleanParameterizedType()).toString());
        assertEquals("false", r.and(or, r.constantFalse()).toString());
        assertEquals(or, r.negate(r.negate(or)));
        assertEquals(or, r.sortAndSimplify(true, or), "stable");
        // the other operand is
        Expression aAndTrue = r.newBinaryOperatorBuilder().setLhs(a).setRhs(r.constantTrue())
                .setOperator(r.andOperatorBool()).setPrecedence(r.precedenceOfBinaryOperator(r.andOperatorBool()))
                .setParameterizedType(r.booleanParameterizedType()).build();
        assertEquals(or, simplify(aAndTrue, r.orOperatorBool(), unknown, r.booleanParameterizedType()));
    }
}
