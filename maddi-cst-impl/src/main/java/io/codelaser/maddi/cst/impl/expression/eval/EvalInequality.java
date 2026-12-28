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

import java.util.Arrays;

import io.codelaser.maddi.cst.api.expression.*;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.impl.expression.util.Repeatable;
import io.codelaser.maddi.cst.impl.expression.util.WrappingArithmetic;
import io.codelaser.maddi.util.IntUtil;

public class EvalInequality {
    private final Runtime runtime;

    public EvalInequality(Runtime runtime) {
        this.runtime = runtime;
    }

    public Expression greaterThanZero(Expression expression, boolean allowEquals) {
        return compute(expression, allowEquals);
    }

    public Expression less(Expression lhs, Expression rhs, boolean allowEquals) {
        return greater(rhs, lhs, allowEquals);
    }

    public Expression greater(Expression lhs, Expression rhs, boolean allowEquals) {
        if (!allowEquals && Repeatable.sameValue(lhs, rhs)) return runtime.constantFalse(); // also for NaN, whose terms do not cancel
        Expression sum = runtime.sum(lhs, negateExactly(rhs));
        return compute(sum, allowEquals);
    }

    /**
     * The negation as the normal form means it: exact. Only Integer.MIN_VALUE differs from {@code runtime.negate},
     * which gives Java's, i.e. itself (#252).
     */
    Expression negateExactly(Expression expression) {
        if (WrappingArithmetic.isIntMinValue(expression)) return runtime.intOrDouble(-(double) Integer.MIN_VALUE);
        // and back, so that a double negation gives the same constant
        if (expression instanceof LongConstant lc && lc.constant() == -(long) Integer.MIN_VALUE) {
            return runtime.newInt(Integer.MIN_VALUE);
        }
        if (expression instanceof Sum sum) {
            return runtime.sum(negateExactly(sum.lhs()), negateExactly(sum.rhs()));
        }
        return runtime.negate(expression);
    }

    // intOrDouble moves to a long where the shifted bound leaves the int range: i <= MAX_VALUE is i < 2147483648L
    private Numeric shift(Numeric n, int by) {
        return runtime.intOrDouble(n.doubleValue() + by);
    }

    private Expression compute(Expression expression, boolean allowEquals) {
        Expression[] terms = runtime.expandTerms(expression, false).toArray(Expression[]::new);
        Arrays.sort(terms);

        Numeric n0 = terms[0].asInstanceOf(Numeric.class);
        if (terms.length == 1) {
            return oneTerm(allowEquals, terms, n0);
        }
        if (terms.length == 2 && n0 != null
            && IntUtil.isMathematicalInteger(n0.doubleValue())
            && terms[1].parameterizedType().isMathematicallyInteger()) {
            return twoTerms(allowEquals, terms, n0);
        }
        if (terms.length == 2 && terms[0].parameterizedType().isMathematicallyInteger()
            && terms[1].parameterizedType().isMathematicallyInteger()) {
            if (!allowEquals) {
                // +-i +-j > 0
                expression = runtime.sum(runtime.intMinusOne(), runtime.sum(terms[0], terms[1]));
                allowEquals = true;
            }
        }
        if (terms.length == 3 && n0 != null
            && IntUtil.isMathematicalInteger(n0.doubleValue())
            && terms[1].parameterizedType().isMathematicallyInteger()
            && terms[2].parameterizedType().isMathematicallyInteger()) {

            if (n0.doubleValue() >= 0 && !allowEquals) {
                // special cases, i>=j == i-j >=0, 1+i-j>0
                Numeric minusOne = shift(n0, -1);
                expression = runtime.sum(minusOne, runtime.sum(terms[1], terms[2]));
                allowEquals = true;
            }
        }
        // fallback
        return runtime.newGreaterThanZero(expression, allowEquals);
    }

    private GreaterThanZero twoTerms(boolean allowEquals, Expression[] terms, Numeric n0) {
        // basic int comparisons, take care that we use >= and <
        boolean n0Negated = n0.doubleValue() < 0;
        boolean n1Negated = terms[1] instanceof Negation;

        Expression sum;
        boolean newAllowEquals;
        if (n0Negated) {
            if (!n1Negated) {
                newAllowEquals = true;
                if (!allowEquals) {
                    // -3 + x > 0 == x>3 == x>=4 == -4 + x >= 0
                    Numeric minusOne = shift(n0, -1);
                    sum = runtime.sum(minusOne, terms[1]);
                } else {
                    // -3 + x >= 0 == x >= 3 OK
                    sum = runtime.sum(terms[0], terms[1]);
                }
            } else {
                newAllowEquals = false;
                if (!allowEquals) {
                    // -3 - x > 0 == x<-3 OK
                    sum = runtime.sum(terms[0], terms[1]);
                } else {
                    // -3 - x >= 0 == x<=-3 == x<-2 == -2 - x > 0
                    Numeric plusOne = shift(n0, 1);
                    sum = runtime.sum(plusOne, terms[1]);
                }
            }
        } else {
            if (!n1Negated) {
                newAllowEquals = true;
                if (!allowEquals) {
                    // 3 + x > 0 == x>-3 == x>=-2 == 2 + x >= 0
                    Numeric minusOne = shift(n0, -1);
                    sum = runtime.sum(minusOne, terms[1]);
                } else {
                    // 3 + x >= 0 == x>=-3 OK
                    sum = runtime.sum(terms[0], terms[1]);
                }
            } else {
                newAllowEquals = false;
                if (!allowEquals) {
                    // 3 - x > 0 == x<3 OK
                    sum = runtime.sum(terms[0], terms[1]);
                } else {
                    // 3 - x >= 0 == x<=3 == x<4 == 4 - x > 0
                    Numeric plusOne = shift(n0, 1);
                    sum = runtime.sum(plusOne, terms[1]);
                }
            }
        }
        return runtime.newGreaterThanZero(sum, newAllowEquals);
    }

    private Expression oneTerm(boolean allowEquals, Expression[] terms, Numeric n0) {
        if (n0 != null) {
            boolean accept = n0.doubleValue() > 0.0 || allowEquals && n0.doubleValue() == 0.0;
            return runtime.newBoolean(accept);
        }
        Expression term;
        boolean newAllowEquals;
        if (terms[0].parameterizedType().isMathematicallyInteger()) {
            // some int expression >= 0
            if (terms[0] instanceof Negation) {
                newAllowEquals = false;
                if (allowEquals) {
                    // -x >= 0 == x <= 0 == x < 1 == 1 - x > 0
                    term = runtime.sum(runtime.intOne(), terms[0]);
                } else {
                    // -x > 0 == x < 0 OK
                    term = terms[0];
                }
            } else {
                newAllowEquals = true;
                if (allowEquals) {
                    // x >= 0 OK
                    term = terms[0];
                } else {
                    // x > 0 == x >= 1 == -1+x >= 0
                    term = runtime.sum(runtime.intMinusOne(), terms[0]);
                }
            }
        } else {
            term = terms[0];
            newAllowEquals = allowEquals;
        }
        // expr >= 0, expr > 0
        return runtime.newGreaterThanZero(term, newAllowEquals);
    }
}
