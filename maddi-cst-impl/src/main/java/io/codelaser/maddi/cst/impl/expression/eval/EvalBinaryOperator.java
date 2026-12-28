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

package io.codelaser.maddi.cst.impl.expression.eval;

import io.codelaser.maddi.cst.api.expression.BinaryOperator;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.Numeric;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.impl.expression.util.NumericWidth;
import io.codelaser.maddi.cst.impl.expression.util.Repeatable;
import io.codelaser.maddi.cst.impl.expression.util.WrappingArithmetic;

public class EvalBinaryOperator {
    private final Runtime runtime;

    public EvalBinaryOperator(Runtime runtime) {
        this.runtime = runtime;
    }

    public Expression eval(Expression lhs, Expression rhs, BinaryOperator operator) {
        if ((lhs.isEmpty() || rhs.isEmpty()) && operator.operator() != runtime.plusOperatorString()) {
            // ⛔ AN OPERAND NOBODY COULD READ: a front end's placeholder for code it did not convert. Its value is
            // unknown, and two placeholders with one message are equal() without being the same code, so nothing can
            // be simplified: `p == q` is not true, `p || a` is not an Or to sort and reduce (it threw, and the method
            // was lost to the link analysis). Only string concatenation draws no conclusion from its operands.
            return runtime.newBinaryOperatorBuilder()
                    .setLhs(lhs).setRhs(rhs).setOperator(operator.operator())
                    .setPrecedence(operator.precedence())
                    .setParameterizedType(operator.parameterizedType())
                    .setSource(operator.source())
                    .build();
        }
        boolean intComparison = isIntComparison(operator.operator());
        if (intComparison) {
            Long l = WrappingArithmetic.integralConstant(lhs);
            Long r = WrappingArithmetic.integralConstant(rhs);
            if (l != null && r != null) return compareConstants(l, r, operator.operator());
        }
        if (intComparison && isKept(lhs, rhs)) {
            // ⛔ #252: the comparison normal form (GreaterThanZero over a Sum) reads its arithmetic as EXACT, Java's
            // int and long arithmetic WRAPS. `now - deadline >= 0` is not `now >= deadline` when the subtraction
            // overflows, which is exactly what that idiom is written for. A sum, product or negation inside a
            // comparison stays the comparison as written, over the evaluated operands. Sums themselves are safe:
            // wrapping addition and multiplication keep the ring laws, only the ORDER breaks.
            return keptComparison(lhs, rhs, operator.operator(), operator);
        }
        if (operator.operator() == runtime.plusOperatorInt() || operator.operator() == runtime.minusOperatorInt()
            || operator.operator() == runtime.multiplyOperatorInt()) {
            // maddi#273: an int sum inside a long one is a single term
            lhs = NumericWidth.asTerm(lhs, operator.parameterizedType());
            rhs = NumericWidth.asTerm(rhs, operator.parameterizedType());
        }
        Expression evaluated = determineValue(lhs, rhs, operator.operator());
        if (evaluated == null) return operator;
        return isArithmetic(operator.operator())
                ? new ResultType(runtime).ofArithmetic(evaluated, lhs, rhs, operator.parameterizedType()) : evaluated;
    }

    private boolean isArithmetic(MethodInfo operator) {
        return operator == runtime.plusOperatorInt() || operator == runtime.minusOperatorInt()
               || operator == runtime.multiplyOperatorInt() || operator == runtime.divideOperatorInt()
               || operator == runtime.remainderOperatorInt();
    }

    private boolean isKept(Expression lhs, Expression rhs) {
        return wraps(lhs) || wraps(rhs) || inexact(lhs, rhs);
    }

    /**
     * One direction for a comparison that is kept, so that {@code -1+i>k} and {@code k<-1+i} are equal: a constant goes
     * to the right, anything else is written with {@code >} or {@code >=}, as the normal form prints. Swapping the
     * sides is exact, whatever the operands compute.
     * <p>
     * An integral bound is written with {@code <} or {@code >=} only, again as in the normal form: {@code e>c} is
     * {@code e>=c+1}, {@code e<=c} is {@code e<c+1}. This shifts the constant, never the arithmetic in {@code e}. Not at
     * Long.MAX_VALUE, where {@code c+1} does not exist.
     */
    private Expression keptComparison(Expression lhs, Expression rhs, MethodInfo operator, BinaryOperator original) {
        boolean less = operator == runtime.lessOperatorInt() || operator == runtime.lessEqualsOperatorInt();
        boolean swap = lhs instanceof Numeric || less && !(rhs instanceof Numeric);
        Expression left = swap ? rhs : lhs;
        Expression right = swap ? lhs : rhs;
        MethodInfo op = swap ? swapSides(operator) : operator;
        Long bound = left.parameterizedType().isMathematicallyInteger()
                ? WrappingArithmetic.integralConstant(right) : null;
        if (bound != null) {
            long c = bound;
            if (c != Long.MAX_VALUE && op == runtime.greaterOperatorInt()) {
                op = runtime.greaterEqualsOperatorInt();
                c++;
            } else if (c != Long.MAX_VALUE && op == runtime.lessEqualsOperatorInt()) {
                op = runtime.lessOperatorInt();
                c++;
            }
            // one constant for one value, whatever its type in the source: an int where it fits
            right = c == (int) c ? runtime.newInt((int) c) : runtime.newLong(c);
        }
        return runtime.newBinaryOperatorBuilder()
                .setLhs(left).setRhs(right).setOperator(op)
                .setPrecedence(original.precedence())
                .setParameterizedType(original.parameterizedType())
                .setSource(original.source())
                .build();
    }

    // a < b is b > a
    private MethodInfo swapSides(MethodInfo operator) {
        if (operator == runtime.lessOperatorInt()) return runtime.greaterOperatorInt();
        if (operator == runtime.lessEqualsOperatorInt()) return runtime.greaterEqualsOperatorInt();
        if (operator == runtime.greaterOperatorInt()) return runtime.lessOperatorInt();
        return runtime.lessEqualsOperatorInt();
    }

    // !(a < b) is a >= b
    private MethodInfo complement(MethodInfo operator) {
        if (operator == runtime.lessOperatorInt()) return runtime.greaterEqualsOperatorInt();
        if (operator == runtime.lessEqualsOperatorInt()) return runtime.greaterOperatorInt();
        if (operator == runtime.greaterOperatorInt()) return runtime.lessEqualsOperatorInt();
        return runtime.lessOperatorInt();
    }

    /**
     * The negation of a comparison that is kept, as a comparison: exact for integral operands, wrapping or not. Not for
     * float and double: {@code !(a < b)} holds when one of them is NaN, {@code a >= b} does not.
     *
     * @return null when {@code comparison} is not one of those
     */
    Expression negateKept(BinaryOperator comparison) {
        Expression lhs = comparison.lhs();
        Expression rhs = comparison.rhs();
        if (!isIntComparison(comparison.operator()) || !isKept(lhs, rhs)
            || !lhs.parameterizedType().isMathematicallyInteger()
            || !rhs.parameterizedType().isMathematicallyInteger()) return null;
        return keptComparison(lhs, rhs, complement(comparison.operator()), comparison);
    }

    private boolean isIntComparison(MethodInfo operator) {
        return operator == runtime.lessEqualsOperatorInt() || operator == runtime.lessOperatorInt()
               || operator == runtime.greaterEqualsOperatorInt() || operator == runtime.greaterOperatorInt();
    }

    private boolean wraps(Expression e) {
        return WrappingArithmetic.wraps(runtime, e);
    }

    /** One operand is a constant the normal form cannot hold exactly, the other one is integral. */
    private static boolean inexact(Expression lhs, Expression rhs) {
        return WrappingArithmetic.inexact(lhs) && rhs.parameterizedType().isMathematicallyInteger()
               || WrappingArithmetic.inexact(rhs) && lhs.parameterizedType().isMathematicallyInteger();
    }

    private Expression compareConstants(long l, long r, MethodInfo operator) {
        boolean value = operator == runtime.lessEqualsOperatorInt() ? l <= r
                : operator == runtime.lessOperatorInt() ? l < r
                : operator == runtime.greaterEqualsOperatorInt() ? l >= r : l > r;
        return runtime.newBoolean(value);
    }

    private Expression determineValue(Expression l, Expression r, MethodInfo operator) {
        if (operator == runtime.equalsOperatorObject()) {
            if (Repeatable.sameValue(l, r)) {
                return runtime.constantTrue();
            }
            if (l.isNullConstant() && runtime.isNotNull0(r)) return runtime.constantFalse();
            if (r.isNullConstant() && runtime.isNotNull0(l)) return runtime.constantFalse();
            return runtime.equals(l, r);
        }
        if (operator == runtime.equalsOperatorInt()) {
            return runtime.equals(l, r); // true for equal operands, unless they may be NaN
        }
        if (operator == runtime.notEqualsOperatorObject()) {
            if (Repeatable.sameValue(l, r)) return runtime.constantFalse();

            // HERE are the !=null checks
            if (l.isNullConstant() && runtime.isNotNull0(r)) return runtime.constantTrue();
            if (r.isNullConstant() && runtime.isNotNull0(l)) return runtime.constantTrue();
            return runtime.negate(runtime.equals(l, r));
        }
        if (operator == runtime.notEqualsOperatorInt()) {
            return runtime.negate(runtime.equals(l, r));
        }

        // from here on, straightforward operations
        if (operator == runtime.plusOperatorInt()) {
            return runtime.sum(l, r);
        }
        if (operator == runtime.minusOperatorInt()) {
            return runtime.sum(l, runtime.negate(r));
        }
        if (operator == runtime.multiplyOperatorInt()) {
            return runtime.product(l, r);
        }
        if (operator == runtime.divideOperatorInt()) {
            return runtime.divide(l, r);
        }
        if (operator == runtime.remainderOperatorInt()) {
            return runtime.remainder(l, r);
        }
        if (operator == runtime.lessEqualsOperatorInt()) {
            return runtime.less(l, r, true);
        }
        if (operator == runtime.lessOperatorInt()) {
            return runtime.less(l, r, false);
        }
        if (operator == runtime.greaterEqualsOperatorInt()) {
            return runtime.greater(l, r, true);
        }
        if (operator == runtime.greaterOperatorInt()) {
            return runtime.greater(l, r, false);
        }
        if (operator == runtime.plusOperatorString()) {
            return runtime.newStringConcat(l, r);
        }
        if (operator == runtime.andOperatorBool()) {
            return runtime.and(l, r);
        }
        if (operator == runtime.orOperatorBool()) {
            return runtime.or(l, r);
        }

        // more obscure operators: ignore
        return null;
    }

}
