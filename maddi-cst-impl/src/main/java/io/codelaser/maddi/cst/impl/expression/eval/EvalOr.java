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

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.codelaser.maddi.cst.api.expression.*;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.impl.expression.OrImpl;
import io.codelaser.maddi.cst.impl.expression.util.AndOrSorter;
import io.codelaser.maddi.cst.impl.expression.util.OperandOrder;
import io.codelaser.maddi.cst.impl.expression.util.Repeatable;
import io.codelaser.maddi.cst.impl.expression.util.WrappingArithmetic;
import io.codelaser.maddi.util.IntUtil;

public class EvalOr {
    private static final Logger LOGGER = LoggerFactory.getLogger(EvalOr.class);

    private final Runtime runtime;
    private final int maxAndOrComplexity;
    private final EvalOptions evalOptions;

    public EvalOr(Runtime runtime, EvalOptions evalOptions) {
        this.runtime = runtime;
        maxAndOrComplexity = evalOptions.maxAndOrComplexity();
        this.evalOptions = evalOptions;
    }

    private record R(boolean change, Expression escape) {
    }

    private static final R NO_CHANGE = new R(false, null);
    private static final R CHANGE = new R(true, null);

    public Expression eval(List<Expression> values) {
        EvalBudget.enter(evalOptions.maxEvalEntriesPerTopLevel());
        try {
            return evalGuarded(values);
        } finally {
            EvalBudget.exit();
        }
    }

    private Expression evalGuarded(List<Expression> values) {

        // STEP 1: trivial reductions

        if (values.isEmpty()) {
            return runtime.constantFalse();
        }
        if (values.size() == 1) {
            return values.get(0);
        }

        // STEP 2: concat everything A || (B || C) === A || B || C

        ArrayList<Expression> concat = new ArrayList<>(values.size());
        recursivelyAdd(concat, values);
        OperandOrder order = new OperandOrder(runtime, concat);

        // STEP 3: loop
        boolean changes = true;

        while (changes) {
            changes = false;

            // STEP 4a: sort

            concat = AndOrSorter.sort(concat);

            // STEP 4b: trivial observations

            Iterator<Expression> iterator = concat.iterator();
            Expression p = null;
            while (iterator.hasNext()) {
                Expression e = iterator.next();
                if (e instanceof BooleanConstant bc) {
                    if (bc.constant()) {
                        LOGGER.debug("Return TRUE in Or, found TRUE");
                        return runtime.constantTrue();
                    }
                    // remove a "false"
                    iterator.remove();
                } else if (Repeatable.sameValue(e, p)) {
                    // A || A == A
                    iterator.remove();
                    order.duplicate(p, e);
                    continue; // p is the one we keep
                } else if (EvalAnd.EARLY_CAP_OFF.get() && p != null && runtime.isNegationOf(p, e)
                           && Repeatable.sameValueTwice(e)) {
                    // A || !A == true
                    return runtime.constantTrue();
                }
                p = e;
            }

            // STEP 4c: complexity check, then the pairwise A || !A (maddi-mod#61, see EvalAnd.EARLY_CAP_OFF)

            int complexity = concat.stream().mapToInt(Expression::complexity).sum();
            boolean tooComplex = complexity >= maxAndOrComplexity;
            if (!EvalAnd.EARLY_CAP_OFF.get()) {
                Expression prev = null;
                for (Expression e : concat) {
                    if (prev != null && (tooComplex ? EvalAnd.isPlainNegation(prev, e) : runtime.isNegationOf(prev, e))
                        && Repeatable.sameValueTwice(e)) {
                        return runtime.constantTrue();
                    }
                    prev = e;
                }
            }
            if (tooComplex || EvalBudget.exhausted(evalOptions.passCost(complexity))) {
                // STEP 4b may have left fewer than two terms (a removed `false`, a removed duplicate); an Or of
                // one is that one, of none is false -- as EvalAnd does, and as the exit below does. Building
                // an Or from them asserted in OrImpl, and the encoder lost the method (2026-09-22).
                LOGGER.warn(tooComplex ? "Not analysing OR operation, complexity {}"
                        : "Not analysing OR operation, evaluation budget exhausted", complexity);
                break;
            }

            // STEP 4d: reductions

            ArrayList<Expression> newConcat = new ArrayList<>(concat.size());
            for (Expression value : concat) {
                Expression prev = newConcat.isEmpty() ? null : newConcat.get(newConcat.size() - 1);
                int sizeBefore = newConcat.size();
                R r = actions(prev, value, newConcat);
                if (r.escape != null) return r.escape;
                if (order.step(sizeBefore, prev, newConcat, value, concat)) changes |= r.change;
            }
            concat = newConcat;
        }
        ArrayList<Expression> finalValues = concat;
        if (finalValues.size() == 1) return finalValues.get(0);

        for (Expression value : finalValues) {
            if (value.isEmpty()) throw new UnsupportedOperationException();
        }

        if (finalValues.isEmpty()) {
            LOGGER.debug("Empty disjunction returned as false");
            return runtime.constantFalse();
        }
        return new OrImpl(runtime, order.restore(finalValues));
    }

    private R actions(Expression prev, Expression value, ArrayList<Expression> newConcat) {
        if (Repeatable.sameValueTwice(value)) {
            R r1 = numericComparisons(prev, value, newConcat);
            if (r1.change) return r1;

            R r2 = twoAnds(prev, value, newConcat);
            if (r2.change) return r2;
        }

        if (prev != null) {
            R r3 = removeFromAnds(value, newConcat);
            if (r3.change) return r3;


            R r4 = inAllClausesOfAnd(prev, value, newConcat);
            if (r4.change) return r4;

            R r5 = removeAnds(prev, value);
            if (r5.change) return r5;
        }
        // default action
        newConcat.add(value);
        return NO_CHANGE;
    }

    private R removeAnds(Expression prev, Expression value) {
        // A || A&&B  -> remove A&&B
        if (value instanceof And and && and.expressions().stream().anyMatch(e -> Repeatable.sameValue(prev, e))) {
            return CHANGE;
        }
        return NO_CHANGE;
    }

    private R removeFromAnds(Expression value, ArrayList<Expression> newConcat) {
        // A ||  !A & B & C         -> A || B && C
        // A || B || !A && !B && C  -> A || B || C
        if (value instanceof And and) {
            boolean change = false;
            List<Expression> newList = new ArrayList<>(and.expressions().size());
            for (Expression e : and.expressions()) {
                if (newConcat.stream().anyMatch(f -> runtime.isNegationOf(e, f)) && Repeatable.sameValueTwice(e)) {
                    change = true;
                } else {
                    newList.add(e);
                }
            }
            if (change) {
                newConcat.add(runtime.and(newList));
                return CHANGE;
            }
        }
        return NO_CHANGE;
    }

    // A || ((A||B)&&(A||C))
    private R inAllClausesOfAnd(Expression prev, Expression value, ArrayList<Expression> newConcat) {
        if (value instanceof And and) {
            boolean inAllClauses = true;
            for (Expression e : and.expressions()) {
                if (!(e instanceof Or or) || or.expressions().stream().noneMatch(o -> Repeatable.sameValue(prev, o))) {
                    inAllClauses = false;
                    break;
                }
            }
            if (inAllClauses) {
                // remove prev
                newConcat.set(newConcat.size() - 1, value);
                return CHANGE;
            }
        }
        return NO_CHANGE;
    }

    private R twoAnds(Expression prev, Expression value, ArrayList<Expression> newConcat) {
        if (value instanceof And and2 && and2.expressions().size() == 2
            && prev instanceof And and1 && and1.expressions().size() == 2) {
            // A && B  ||  A && !B  ==  A, in either order: an And whose operands may throw keeps the order it was
            // written in
            for (int i = 0; i < 2; i++) {
                for (int j = 0; j < 2; j++) {
                    Expression common = and1.expressions().get(i);
                    if (common.equals(and2.expressions().get(j))
                        && runtime.isNegationOf(and1.expressions().get(1 - i), and2.expressions().get(1 - j))) {
                        newConcat.set(newConcat.size() - 1, common);
                        return CHANGE;
                    }
                }
            }
        }
        return NO_CHANGE;
    }

    private R numericComparisons(Expression prev, Expression value, List<Expression> newConcat) {

        GreaterThanZero gt0;
        GreaterThanZero gt1;
        if ((gt1 = value.asInstanceOf(GreaterThanZero.class)) != null
            && prev != null
            && (gt0 = prev.asInstanceOf(GreaterThanZero.class)) != null) {
            GreaterThanZero.XB xb0 = gt0.extract(runtime);
            GreaterThanZero.XB xb1 = gt1.extract(runtime);
            // x<=a || x>a is false when x is NaN (maddi#270)
            boolean mayBeNaN = WrappingArithmetic.mayBeNaN(xb0.x());
            if (xb0.x().equals(xb1.x())) {

                // x>=a || x <= a-1
                if (!mayBeNaN && xb0.lessThan() == !xb1.lessThan()
                    && orComparisonTrue(xb0.lessThan(), xb0.b(), xb1.b(), gt0.allowEquals(), gt1.allowEquals(),
                        xb0.x().parameterizedType().isMathematicallyInteger())) {
                    return new R(true, runtime.constantTrue());
                }
                // x<=a || x<=b --> x<=max(a,b)
                if (xb0.lessThan() && xb1.lessThan()) {
                    if (xb0.b() < xb1.b() || xb0.b() == xb1.b() && !gt0.allowEquals()) {
                        // replace previous
                        newConcat.set(newConcat.size() - 1, value);
                    }  // else ignore this one
                    return CHANGE;
                }

                // x>=a || x>=b --> x>=min(a,b)
                if (!xb0.lessThan() && !xb1.lessThan()) {
                    if (xb0.b() > xb1.b() || xb0.b() == xb1.b() && !gt0.allowEquals()) {
                        // replace previous
                        newConcat.set(newConcat.size() - 1, value);
                    }  // else ignore this one
                    return CHANGE;
                }
            }
            Expression notXb1 = runtime.negate(xb1.x());
            if (xb0.x().equals(notXb1)) {
                // -x >= b1 is x <= -b1
                boolean integer = xb0.x().parameterizedType().isMathematicallyInteger();
                boolean lessThan1 = !xb1.lessThan();
                double b1 = -xb1.b();
                if (!mayBeNaN && xb0.lessThan() == !lessThan1) {
                    boolean included0 = gt0.allowEquals() || xb0.lessThan() && integer;
                    boolean included1 = gt1.allowEquals() || xb1.lessThan() && integer;
                    // orComparisonTrue takes the upper bound on an integer to be included
                    double upper1 = lessThan1 && integer && !included1 ? b1 - 1 : b1;
                    if (orComparisonTrue(xb0.lessThan(), xb0.b(), upper1, included0, included1, integer)) {
                        return new R(true, runtime.constantTrue());
                    }
                    if (xb0.b() == b1 && !included0 && !included1) {
                        // x < a || x > a ==> x != a
                        newConcat.set(newConcat.size() - 1,
                                runtime.negate(runtime.equals(xb0.x(), runtime.intOrDouble(xb0.b()))));
                        return CHANGE;
                    }
                }
            }
            if (xb0.b() == xb1.b() && xb0.x() instanceof Sum s1 && xb1.x() instanceof Sum s2) {
                if (s1.lhs().equals(s2.lhs()) && s1.rhs().equals(runtime.negate(s2.rhs()))) {
                    // l+m >= 0, l-m >= 0 ===> l >= Math.min(-m, m), l >= -Math.abs(m)
                    // changes = true;
                    // newConcat.set(newConcat.size() - 1, abs);
                    //  continue;
                }
                if (s1.rhs().equals(s2.rhs()) && s1.lhs().equals(runtime.negate(s2.lhs()))) {
                    // -l+m >= 0, l+m >= 0 ===>  m >= Math.min(-l, l)
                    // changes = true;
                    // newConcat.set(newConcat.size() - 1, abs);
                    // continue;
                }
            }
        }
        return NO_CHANGE;
    }

    /*
     x <= d0 || x >= d1 (d0IsLt), or x >= d0 || x <= d1: does the pair cover every value of x?

     For a mathematically integer x with integer bounds, GreaterThanZero.extract has folded a strict upper bound into
     the bound (x < 4 is x <= 3), so the upper side is non-strict; a strict lower bound (x > 3) is x >= 4. The pair
     covers everything when the lower bound is at most one above the upper.
     Never asked for an x that may be NaN: no pair covers that (maddi#270).
     Otherwise, x is a real (or a bound is not an integer, so nothing was folded): only touching bounds, d0 == d1,
     with at least one side admitting equality. Two strict comparisons on the same bound, l < 2.5 || l > 2.5, miss
     2.5 itself (maddi#170); before, they evaluated to true, and so did l <= 3.0 || l >= 4.0, which took the integer
     rule because its bounds happened to be integers. A real pair that overlaps (l < 3 || l > 2) is left alone, as
     before.
     */
    protected boolean orComparisonTrue(boolean d0IsLt, double d0, double d1, boolean eq0, boolean eq1,
                                       boolean integerVariable) {
        boolean i0 = IntUtil.isMathematicalInteger(d0);
        boolean i1 = IntUtil.isMathematicalInteger(d1);
        if (integerVariable && i0 && i1) {
            double upper = d0IsLt ? d0 : d1;
            double lower = d0IsLt ? d1 : d0;
            boolean lowerAllowsEquals = d0IsLt ? eq1 : eq0;
            double lowest = lowerAllowsEquals ? lower : lower + 1;
            return lowest - 1 <= upper; // x <= 4 || x >= 5 covers all, x <= 4 || x >= 6 misses 5
        }
        return d0 == d1 && (eq0 || eq1);
    }

    protected void recursivelyAdd(ArrayList<Expression> concat, List<Expression> collect) {
        for (Expression value : collect) {
            Or or;
            if ((or = value.asInstanceOf(Or.class)) != null) {
                concat.addAll(or.expressions());
            } else {
                concat.add(value);
            }
        }
    }

}
