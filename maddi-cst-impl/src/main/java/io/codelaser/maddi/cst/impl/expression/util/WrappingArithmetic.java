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

package io.codelaser.maddi.cst.impl.expression.util;

import io.codelaser.maddi.cst.api.expression.*;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Predefined;
import io.codelaser.maddi.cst.api.type.ParameterizedType;

/**
 * Where Java's integral arithmetic and the comparison normal form part ways (#252): a {@link GreaterThanZero} reads
 * its sum as EXACT, Java's int and long arithmetic WRAPS. The operands of a normal form must therefore be plain
 * values, never arithmetic, and its constants must be exact.
 */
public class WrappingArithmetic {

    /** Beyond this, a double (what the evaluation computes constants in) no longer holds every integer. */
    private static final double EXACT_LIMIT = 1L << 53;

    private WrappingArithmetic() {
    }

    /** Integral arithmetic that may overflow: its value under Java's wrapping is not the exact one. */
    public static boolean wraps(Predefined predefined, Expression expression) {
        Expression e = expression;
        // the parentheses do not survive everywhere (maddi-mod's link evaluation drops them)
        while (e instanceof EnclosedExpression enclosed) e = enclosed.inner();
        if (!e.parameterizedType().isMathematicallyInteger()) return false;
        if (e instanceof Sum || e instanceof Product || e instanceof Negation) return true;
        if (e instanceof UnaryOperator uo) return uo.operator() == predefined.unaryMinusOperatorInt();
        if (e instanceof BinaryOperator bo) {
            MethodInfo operator = bo.operator();
            return operator == predefined.plusOperatorInt() || operator == predefined.minusOperatorInt()
                   || operator == predefined.multiplyOperatorInt();
        }
        return false;
    }

    /** A constant too large to be computed with exactly. */
    public static boolean inexact(Expression e) {
        return e instanceof Numeric n && Math.abs(n.doubleValue()) >= EXACT_LIMIT;
    }

    /**
     * Can this value be NaN? Every ordering comparison with NaN is false, so for such an operand {@code !(a < b)} is
     * not {@code a >= b}, and {@code a < b || a >= b} is not always true (maddi#270). NaN is not equal to itself, and
     * {@code a - a} is not 0 (maddi#272). A sum is looked into: {@code -2.5 + i} is a double, but holds no NaN when
     * {@code i} is an int.
     */
    public static boolean mayBeNaN(Expression e) {
        if (e instanceof Numeric n) return Double.isNaN(n.doubleValue());
        if (e instanceof Sum sum) return mayBeNaN(sum.lhs()) || mayBeNaN(sum.rhs());
        if (e instanceof Negation negation) return mayBeNaN(negation.expression());
        // (double) i is never NaN
        if (e instanceof Cast cast && cast.expression().parameterizedType().isMathematicallyInteger()) return false;
        return isFloatingPoint(e);
    }

    /** {@code 0 / d} and {@code 0 % d} are NaN when the arithmetic is floating-point, and d is 0 or NaN (maddi#272). */
    public static boolean zeroOverMayBeNaN(Expression zero, Expression d) {
        if (!isFloatingPoint(zero) && !isFloatingPoint(d)) return false;
        return !(d instanceof Numeric n) || n.doubleValue() == 0 || Double.isNaN(n.doubleValue());
    }

    private static boolean isFloatingPoint(Expression e) {
        ParameterizedType type = e.parameterizedType();
        if (type == null || !type.isNumeric()) return false; // also excludes double[]
        TypeInfo typeInfo = type.typeInfo();
        return typeInfo.isDouble() || typeInfo.isBoxedDouble() || typeInfo.isFloat() || typeInfo.isBoxedFloat();
    }

    /** {@code -Integer.MIN_VALUE} is {@code Integer.MIN_VALUE} in Java: its exact negation needs a long. */
    public static boolean isIntMinValue(Expression e) {
        return e instanceof IntConstant ic && ic.constant() == Integer.MIN_VALUE;
    }

    /** The value of an integral constant, null for anything else. */
    public static Long integralConstant(Expression e) {
        return e instanceof Numeric && e instanceof ConstantExpression<?> ce && ce.constant() instanceof Number n
               && e.parameterizedType().isMathematicallyInteger() ? n.longValue() : null;
    }
}
