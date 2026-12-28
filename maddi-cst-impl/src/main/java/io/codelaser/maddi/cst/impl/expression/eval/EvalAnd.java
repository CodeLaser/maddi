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
import io.codelaser.maddi.cst.api.variable.Variable;
import io.codelaser.maddi.cst.impl.expression.AndImpl;
import io.codelaser.maddi.cst.impl.expression.SumImpl;
import io.codelaser.maddi.cst.impl.expression.util.AndOrSorter;
import io.codelaser.maddi.cst.impl.expression.util.InequalitySolver;
import io.codelaser.maddi.cst.impl.expression.util.LhsRhs;
import io.codelaser.maddi.cst.impl.expression.util.OperandOrder;
import io.codelaser.maddi.cst.impl.expression.util.Repeatable;
import io.codelaser.maddi.util.IntUtil;

public class EvalAnd {
    private static final Logger LOGGER = LoggerFactory.getLogger(EvalAnd.class);

    private final Runtime runtime;
    private final int maxAndOrComplexity;
    private final EvalOptions evalOptions;

    public EvalAnd(Runtime runtime, EvalOptions evalOptions) {
        this.runtime = runtime;
        this.maxAndOrComplexity = evalOptions.maxAndOrComplexity();
        this.evalOptions = evalOptions;
    }

    /*
     maddi-mod#61: the complexity cap used to be checked AFTER the observation step, which asks isNegationOf of every
     adjacent pair -- so an And about to be abandoned as too complex still paid a negation per pair first. Now the
     cheap observations (constants, duplicates) run, then the cap, and only an And under the cap gets the pairwise
     negation check; over it, only the plain form A && !A is recognized. The two loops see the same adjacent pairs
     as the one loop did: constants sort first and are never a negation of anything but a constant.
     */
    static final EvalSwitches.Gate EARLY_CAP_OFF = EvalSwitches.gate("NOEARLYCAP");

    static boolean isPlainNegation(Expression e1, Expression e2) {
        return e1 instanceof Negation n1 && n1.expression().equals(e2)
               || e2 instanceof Negation n2 && n2.expression().equals(e1);
    }

    private enum Action {
        SKIP, REPLACE, FALSE, TRUE, ADD, ADD_CHANGE
    }

    // we try to maintain a CNF
    public Expression eval(List<Expression> values) {
        EvalBudget.enter(evalOptions.maxEvalEntriesPerTopLevel());
        try {
            return evalGuarded(values);
        } finally {
            EvalBudget.exit();
        }
    }

    private Expression evalGuarded(List<Expression> values) {

        // STEP 1: check that all values return boolean!
        for (Expression v : values) {
            assert !v.isEmpty() : "Unknown value " + v + " in And";
            assert v.parameterizedType() != null : "Null return type for " + v + " in And";
            assert v.parameterizedType().isBooleanOrBoxedBoolean() || v.parameterizedType().isUnboundTypeParameter()
                    : "Non-boolean return type for " + v + " in And: " + v.parameterizedType();
        }

        // STEP 2: trivial reductions

        if (values.size() == 1 && values.get(0).isInstanceOf(And.class))
            return values.get(0);

        // STEP 3: concat everything

        ArrayList<Expression> concat = new ArrayList<>(values.size());
        recursivelyAdd(concat, values);
        OperandOrder order = new OperandOrder(runtime, concat);

        // STEP 4: loop

        boolean changes = true;

        while (changes) {
            changes = false;

            // STEP 4a: sort

            concat = AndOrSorter.sort(concat);

            // STEP 4b: observations

            {
                Iterator<Expression> it = concat.iterator();
                Expression prev = null;
                while (it.hasNext()) {
                    Expression value = it.next();
                    if (value instanceof BooleanConstant bc) {
                        if (bc.constant()) {
                            it.remove(); // TRUE in and...
                        } else {
                            LOGGER.debug("Return FALSE in And, found FALSE");
                            return runtime.constantFalse();
                        }
                    } else if (Repeatable.sameValue(value, prev)) {
                        it.remove(); // duplicates can be removed
                        order.duplicate(prev, value);
                        continue; // prev is the one we keep
                    } else if (EARLY_CAP_OFF.get() && prev != null && runtime.isNegationOf(value, prev)
                               && Repeatable.sameValueTwice(value)) {
                        return runtime.constantFalse();
                    }
                    prev = value;
                }
            }
            int complexity = concat.stream().mapToInt(Expression::complexity).sum();
            boolean tooComplex = complexity >= maxAndOrComplexity;
            if (!EARLY_CAP_OFF.get()) {
                Expression prev = null;
                for (Expression value : concat) {
                    if (prev != null && (tooComplex ? isPlainNegation(value, prev) : runtime.isNegationOf(value, prev))
                        && Repeatable.sameValueTwice(value)) {
                        return runtime.constantFalse();
                    }
                    prev = value;
                }
            }
            if (tooComplex) {
                LOGGER.warn("Stop analysing AND operation, complexity {}", complexity);
                break;
            }
            if (EvalBudget.exhausted(evalOptions.passCost(complexity))) {
                LOGGER.warn("Stop analysing AND operation, evaluation budget exhausted");
                break;
            }

            // STEP 4c: reductions

            ArrayList<Expression> newConcat = new ArrayList<>(concat.size());
            int pos = 0;
            for (Expression value : concat) {
                Expression prev = newConcat.isEmpty() ? null : newConcat.get(newConcat.size() - 1);
                int sizeBefore = newConcat.size();
                boolean changesBefore = changes;
                Action action = analyse(pos, newConcat, prev, value);
                switch (action) {
                    case FALSE:
                        return runtime.constantFalse();
                    case TRUE:
                        return runtime.constantTrue();
                    case ADD:
                        newConcat.add(value);
                        break;
                    case ADD_CHANGE:
                        newConcat.add(value);
                        changes = true;
                        break;
                    case REPLACE:
                        newConcat.set(newConcat.size() - 1, value);
                        changes = true;
                        break;
                    case SKIP:
                        changes = true;
                        break;
                    default:
                        throw new UnsupportedOperationException();
                }
                if (!order.step(sizeBefore, prev, newConcat, value, concat)) changes = changesBefore;
                pos++;
            }
            concat = newConcat;
        }
        if (concat.isEmpty()) {
            LOGGER.debug("And reduced to 0 components, return true");
            return runtime.constantTrue();
        }
        if (concat.size() == 1) {
            LOGGER.debug("And reduced to 1 component: {}", concat.get(0));
            return concat.get(0);
        }
        And res = new AndImpl(runtime, order.restore(concat));
        LOGGER.debug("Constructed {}", res);
        return res;
    }

    private Action analyse(int pos, ArrayList<Expression> newConcat, Expression prev, Expression value) {
        // A && A ? B : C --> A && B
        InlineConditional conditionalValue;
        if ((conditionalValue = value.asInstanceOf(InlineConditional.class)) != null
            && Repeatable.sameValue(conditionalValue.condition(), prev)) {
            newConcat.add(conditionalValue.ifTrue());
            return Action.SKIP;
        }
        // A ? B : C && !A --> !A && C
        InlineConditional conditionalValue2;
        if (prev != null
            && (conditionalValue2 = prev.asInstanceOf(InlineConditional.class)) != null
            && conditionalValue2.condition().equals(runtime.negate(value))
            && Repeatable.sameValueTwice(value)) {
            newConcat.set(newConcat.size() - 1, conditionalValue2.ifFalse());
            return Action.ADD;
        }

        if (Repeatable.sameValueTwice(value)) {
            Action action = analyseSameValue(newConcat, prev, value);
            if (action != null) return action;
        }

        // simplification of the OrValue

        if (value instanceof Or orValue) {
            if (orValue.expressions().size() == 1) {
                newConcat.add(orValue.expressions().get(0));
                LOGGER.debug("Simplification of OR into single And clause: {}", value);
                return Action.SKIP;
            }

            // A || B &&  A || !B ==> A
            // resolution: valid only when both ORs have the same components apart from exactly one opposite pair
            // (A || B || C && A || !B keeps C; A || B || X && !A || !B || X does not imply X)
            if (prev instanceof Or && Repeatable.sameValueTwice(value)) {
                List<Expression> components = components(value);
                List<Expression> prevComponents = components(prev);
                List<Expression> equal = new ArrayList<>();
                int opposites = 0;
                boolean ok = true;
                for (Expression value1 : components) {
                    if (prevComponents.contains(value1)) {
                        equal.add(value1);
                    } else if (prevComponents.contains(runtime.negate(value1))) {
                        ++opposites;
                    } else {
                        // not opposite, e.g. C
                        ok = false;
                        break;
                    }
                }
                if (ok && opposites == 1 && !equal.isEmpty()
                    && components.size() == equal.size() + 1
                    && prevComponents.size() == equal.size() + 1) {
                    Expression newOr = runtime.or(equal);
                    newConcat.set(newConcat.size() - 1, newOr);
                    LOGGER.debug("Skipping {} in OR, simplified to {}", value, newOr);
                    return Action.SKIP;
                }
            }

            List<Expression> newOrExpressions = new ArrayList<>(orValue.expressions().size());
            boolean change = false;
            for (Expression e : orValue.expressions()) {
                if (newConcat.stream().anyMatch(e::equals) && Repeatable.sameValueTwice(e)) {
                    // A && (B || A) ---> A, the whole OR construct can go
                    return Action.SKIP;
                }
                if (newConcat.stream().anyMatch(f -> runtime.isNegationOf(e, f)) && Repeatable.sameValueTwice(e)) {
                    // A && (B || !A || C)  --> A && (B || C)
                    change = true; // skip this clause in the OR
                } else {
                    if (e instanceof And and) {
                        // A && (B || A&&C) --> A && (B || C)
                        Expression simplifiedAnd = simplifyAnd(newConcat, and);
                        if (simplifiedAnd != null) {
                            change = true;
                            newOrExpressions.add(simplifiedAnd);
                        } else {
                            newOrExpressions.add(e);
                        }
                    } else {
                        newOrExpressions.add(e);
                    }
                }
            }
            if (newOrExpressions.isEmpty()) {
                return Action.FALSE; // nothing left
            }
            if (change) {
                newConcat.add(runtime.or(newOrExpressions));
                return Action.SKIP;
            }
        }

        return Action.ADD;
    }

    // the reductions that take what the operands have in common to have one value; null when there is none
    private Action analyseSameValue(ArrayList<Expression> newConcat, Expression prev, Expression value) {
        // combinations with equality and inequality (GE)

        GreaterThanZero gt0;
        if ((gt0 = value.asInstanceOf(GreaterThanZero.class)) != null
            && gt0.expression().variableStreamDescend().count() > 1) {
            // it may be interesting to run the inequality solver
            InequalitySolver inequalitySolver = new InequalitySolver(runtime, newConcat);
            Boolean resolve = inequalitySolver.evaluate(value);
            if (resolve != null && !resolve) return Action.FALSE;
        }

        Equals ev1;
        if (prev instanceof Negation negatedPrev && (ev1 = negatedPrev.expression().asInstanceOf(Equals.class)) != null) {
            Equals ev2;
            if ((ev2 = value.asInstanceOf(Equals.class)) != null) {
                // not (3 == a) && (4 == a)  (the situation 3 == a && not (3 == a) has been solved as A && not A == False
                if (ev1.rhs().equals(ev2.rhs()) && differentConstants(ev1.lhs(), ev2.lhs())) {
                    newConcat.remove(newConcat.size() - 1); // full replace
                    return Action.ADD_CHANGE;
                }
            }
        }

        // x.equals(y)
        Action actionEqualsEquals = analyseEqualsEquals(prev, value, newConcat);
        if (actionEqualsEquals != null) return actionEqualsEquals;

        // x == y
        Action actionEqEq = analyseEqEq(prev, value, newConcat);
        if (actionEqEq != null) return actionEqEq;

        Action actionGeEq = analyseGeEq(prev, value);
        if (actionGeEq != null) return actionGeEq;

        Action actionGeNotEqual = analyseGeNotEq(newConcat, prev, value);
        if (actionGeNotEqual != null) return actionGeNotEqual;

        Action actionGeGe = analyseGeGe(newConcat, prev, value);
        if (actionGeGe != null) return actionGeGe;

        return analyseInstanceOf(prev, value);
    }

    // A && (B || A&&C) --> A && (B || C)
    private Expression simplifyAnd(ArrayList<Expression> newConcat, And and) {
        boolean change = false;
        List<Expression> newAnd = new ArrayList<>(and.expressions().size());
        for (Expression e : and.expressions()) {
            if (newConcat.stream().anyMatch(e::equals) && Repeatable.sameValueTwice(e)) {
                change = true;
            } else {
                newAnd.add(e);
            }
        }
        if (change) {
            if (newAnd.isEmpty()) return runtime.constantTrue();
            return runtime.and(newAnd);
        }
        return null;
    }

    // b == a says nothing about 3 == a, as b may be 3; and 3 == a, with a an Integer, needs the null != a before it
    private static boolean differentConstants(Expression c1, Expression c2) {
        return c1.isConstant() && c2.isConstant() && !c1.equals(c2)
               && !(c1.isNullConstant() && c2.parameterizedType().isPrimitiveExcludingVoid())
               && !(c2.isNullConstant() && c1.parameterizedType().isPrimitiveExcludingVoid());
    }

    private Action analyseEqualsEquals(Expression prev,
                                       Expression value,
                                       ArrayList<Expression> newConcat) {
        LhsRhs ev1 = LhsRhs.equalsMethodCall(prev);
        if (ev1 != null && ev1.lhs().isConstant()) {
            Action a = equalsRhs(ev1, value);
            if (a != null) return a;

            return equalsAndOr(prev, value, newConcat, ev1.rhs());
        }
        return null;
    }

    private Action equalsRhs(LhsRhs ev1, Expression value) {
        LhsRhs ev2 = LhsRhs.equalsMethodCall(value);
        if (ev2 != null && ev2.lhs().isConstant()) {
            // "a".equals(s) && "b".equals(s)
            if (ev1.rhs().equals(ev2.rhs()) && !ev1.lhs().equals(ev2.lhs())) {
                return Action.FALSE;
            }
        }

        // EQ and NOT EQ
        LhsRhs ev2b;
        if (value instanceof Negation ne && ((ev2b = LhsRhs.equalsMethodCall(ne.expression())) != null)) {
            // "a".equals(s) && !"b".equals(s)
            if (ev1.rhs().equals(ev2b.rhs()) && differentConstants(ev1.lhs(), ev2b.lhs())) {
                return Action.SKIP;
            }
        }
        return null;
    }

    // x < 4 on an integral x is stored as a strict comparison, and extracted as x <= 3: the bound 3 is included
    private static boolean boundIncluded(GreaterThanZero ge, GreaterThanZero.XB xb) {
        return ge.allowEquals() || xb.lessThan() && xb.x().parameterizedType().isMathematicallyInteger()
                                   && IntUtil.isMathematicalInteger(xb.b());
    }

    private Action analyseGeEq(Expression prev, Expression value) {
        GreaterThanZero ge;
        if (prev != null && (ge = prev.asInstanceOf(GreaterThanZero.class)) != null) {
            Equals ev1;
            if ((ev1 = value.asInstanceOf(Equals.class)) != null) {
                GreaterThanZero.XB xb = ge.extract(runtime);
                Numeric ev1ln;
                if ((ev1ln = ev1.lhs().asInstanceOf(Numeric.class)) != null && ev1.rhs().equals(xb.x())) {
                    double y = ev1ln.doubleValue();
                    boolean boundIncluded = boundIncluded(ge, xb);
                    if (xb.lessThan()) {
                        // y==x and x <= b
                        if (boundIncluded && y <= xb.b() || !boundIncluded && y < xb.b()) {
                            return Action.REPLACE;
                        }
                    } else {
                        // y==x and x >= b
                        if (boundIncluded && y >= xb.b() || !boundIncluded && y > xb.b()) {
                            return Action.REPLACE;
                        }
                    }
                    return Action.FALSE;
                }
            }
        }
        return null;
    }

    private Action analyseEqEq(Expression prev, Expression value, ArrayList<Expression> newConcat) {
        Equals ev1;
        if (prev != null && (ev1 = prev.asInstanceOf(Equals.class)) != null) {
            Action skip = equalsAndOr(prev, value, newConcat, ev1.rhs());
            if (skip != null) return skip;
            Equals ev2;
            if ((ev2 = value.asInstanceOf(Equals.class)) != null) {
                // 3 == a && 4 == a
                if (ev1.rhs().equals(ev2.rhs()) && differentConstants(ev1.lhs(), ev2.lhs())) {
                    return Action.FALSE;
                }
                // x == a%r && y == a
                Remainder remainder;
                if ((remainder = ev1.rhs().asInstanceOf(Remainder.class)) != null
                    && ev2.rhs().equals(remainder.lhs())) {
                    // let's evaluate x == y%r; if true, we can skip; if false, we can bail out
                    Expression yModR = runtime.remainder(ev2.lhs(), remainder.rhs());
                    // both must be constants: isNumeric() also holds for the unevaluated k%3, and for 5%0
                    if (yModR instanceof Numeric && ev1.lhs() instanceof Numeric) {
                        if (yModR.equals(ev1.lhs())) {
                            return Action.REPLACE;
                        }
                        return Action.FALSE;
                    }
                    // this is a very limited implementation!!
                }
            }

            // EQ and NOT EQ
            Negation ne;
            Equals ev3;
            if ((ne = value.asInstanceOf(Negation.class)) != null
                && (ev3 = ne.expression().asInstanceOf(Equals.class)) != null) {
                // 3 == a && not (4 == a)  (the situation 3 == a && not (3 == a) has been solved as A && not A == False
                if (ev1.rhs().equals(ev3.rhs()) && differentConstants(ev1.lhs(), ev3.lhs())) {
                    return Action.SKIP;
                }
            }
        }
        return null;
    }

    private Action equalsAndOr(Expression prev,
                               Expression value,
                               ArrayList<Expression> newConcat,
                               Expression equalityRhs) {
        Or or;
        if ((or = value.asInstanceOf(Or.class)) != null) {
            // do a check first -- should we expand?
            if (safeToExpandOr(equalityRhs, or)) {
                List<Expression> result = new ArrayList<>(or.expressions().size());
                boolean foundTrue = false;
                for (Expression clause : or.expressions()) {
                    Expression and = eval(List.of(prev, clause));
                    if (and.isBoolValueTrue()) {
                        foundTrue = true;
                        break;
                    }
                    if (!and.isBoolValueFalse()) {
                        result.add(and);
                    }
                }
                if (foundTrue) {
                    return Action.SKIP;
                }
                if (result.isEmpty()) {
                    return Action.FALSE;
                }
                if (result.size() < or.expressions().size()) {
                    Expression newOr = runtime.or(result);
                    newConcat.set(newConcat.size() - 1, newOr); // full replace
                    return Action.SKIP;
                }
            }
        }
        return null;
    }

    // starting off with "x == a", we're looking for comparisons to "a", and equality with "a"
    public static boolean safeToExpandOr(Expression rhs, Or or) {
        return or.expressions().stream().allMatch(clause -> extract(clause).equals(rhs));
    }

    public static Expression extract(Expression e) {
        Equals equals;
        if ((equals = e.asInstanceOf(Equals.class)) != null) return equals.rhs();
        GreaterThanZero gt0;
        if ((gt0 = e.asInstanceOf(GreaterThanZero.class)) != null) {
            return extract(gt0.expression());
        }
        Negation negation;
        if ((negation = e.asInstanceOf(Negation.class)) != null) return extract(negation.expression());
        SumImpl sum;
        if ((sum = e.asInstanceOf(SumImpl.class)) != null && sum.lhs().isConstant()) return extract(sum.rhs());
        LhsRhs lhsRhs = LhsRhs.equalsMethodCall(e);
        if (lhsRhs != null) return lhsRhs.rhs();
        return e;
    }


    private Action analyseGeNotEq(ArrayList<Expression> newConcat, Expression prev, Expression value) {
        //  GE and NOT EQ
        GreaterThanZero ge;
        Negation prevNeg;
        Equals equalsValue;
        if ((ge = value.asInstanceOf(GreaterThanZero.class)) != null
            && prev != null
            && (prevNeg = prev.asInstanceOf(Negation.class)) != null
            && (equalsValue = prevNeg.expression().asInstanceOf(Equals.class)) != null) {
            GreaterThanZero.XB xb = ge.extract(runtime);
            if (equalsValue.lhs() instanceof Numeric eqLn && equalsValue.rhs().equals(xb.x())) {
                double y = eqLn.doubleValue();

                // y != x && -b + x >= 0, in other words, x!=y && x >= b; or x != y && x <= b
                boolean outside = xb.lessThan() ? y > xb.b() : y < xb.b();
                if (outside || y == xb.b() && !boundIncluded(ge, xb)) {
                    return Action.REPLACE;
                }
                // if b==y then the end result should be x>b
                if (y == xb.b() && ge.allowEquals() && !xb.lessThan()) {
                    newConcat.remove(newConcat.size() - 1);
                    GreaterThanZero gt;
                    if (ge.expression().parameterizedType().equals(runtime.intParameterizedType())) {
                        Expression oneLess = runtime.sum(ge.expression(), runtime.intMinusOne());
                        gt = runtime.newGreaterThanZero(oneLess, true);
                    } else {
                        gt = runtime.newGreaterThanZero(ge.expression(), false);
                    }
                    newConcat.add(gt);
                    return Action.SKIP;
                }
            }
        }
        return null;
    }

    private Action analyseGeGe(ArrayList<Expression> newConcat, Expression prev, Expression value) {
        // GE and GE
        GreaterThanZero ge1;
        GreaterThanZero ge2;
        if ((ge2 = value.asInstanceOf(GreaterThanZero.class)) != null
            && prev != null
            && (ge1 = prev.asInstanceOf(GreaterThanZero.class)) != null) {
            GreaterThanZero.XB xb1 = ge1.extract(runtime);
            GreaterThanZero.XB xb2 = ge2.extract(runtime);
            Expression notXb2x = runtime.negate(xb2.x());
            Boolean reverse = xb1.x().equals(xb2.x()) ? Boolean.FALSE : xb1.x().equals(notXb2x) ? Boolean.TRUE : null;
            if (reverse != null) {
                Expression xb1x = xb1.x();
                double xb1b = xb1.b();
                double xb2b = reverse ? -xb2.b() : xb2.b();
                boolean xb1lt = xb1.lessThan();
                boolean xb2lt = reverse != xb2.lessThan();

                // x>= b1 && x >= b2, with < or > on either
                if (xb1lt && xb2lt) {
                    // x <= b1 && x <= b2
                    // (1) b1 > b2 -> keep b2
                    if (xb1b > xb2b) return Action.REPLACE;
                    // (2) b1 < b2 -> keep b1
                    if (xb1b < xb2b) return Action.SKIP;
                    if (ge1.allowEquals()) return Action.REPLACE;
                    return Action.SKIP;
                }
                if (!xb1lt && !xb2lt) {
                    // x >= b1 && x >= b2
                    // (1) b1 > b2 -> keep b1
                    if (xb1b > xb2b) return Action.SKIP;
                    // (2) b1 < b2 -> keep b2
                    if (xb1b < xb2b) return Action.REPLACE;
                    // (3) b1 == b2 -> > or >=
                    if (ge1.allowEquals()) return Action.REPLACE;
                    return Action.SKIP;
                }

                // !xb1.lessThan: x >= b1 && x <= b2; otherwise: x <= b1 && x >= b2
                if (xb1b > xb2b) return !xb1lt ? Action.FALSE : Action.ADD;
                if (xb1b < xb2b) return !xb1lt ? Action.ADD : Action.FALSE;
                if (boundIncluded(ge1, xb1) && boundIncluded(ge2, xb2)) {
                    Expression newValue = runtime.equals(runtime.intOrDouble(xb1b), xb1x); // null-checks are irrelevant here
                    newConcat.set(newConcat.size() - 1, newValue);
                    return Action.SKIP;
                }
                return Action.FALSE;
            }
            Expression notGe2 = runtime.negate(ge2.expression());
            if (ge1.expression().equals(notGe2)) {
                if (ge1.allowEquals() && ge2.allowEquals()) {
                    // x >= 0, x <= 0 ==> x == 0
                    Expression result;
                    if (ge1.expression() instanceof SumImpl sum) {
                        result = sum.isZero(runtime);
                    } else {
                        result = runtime.equals(ge1.expression(), runtime.intZero());
                    }
                    newConcat.set(newConcat.size() - 1, result);
                    return Action.SKIP;
                }
                return Action.FALSE;
            }
        }
        return null;
    }

    private Action analyseInstanceOf(Expression prev, Expression value) {
        // a instanceof A && a instanceof B
        if (value instanceof InstanceOf i1 && prev instanceof InstanceOf i2 && i1.expression().equals(i2.expression())) {
            if (runtime.isAssignableFrom(i1.testType(), i2.testType())) {
                // i1 is the most generic, so skip
                return Action.SKIP;
            }
            if (runtime.isAssignableFrom(i2.testType(), i1.testType())) {
                // i2 is the most generic, so keep current
                return Action.REPLACE;
            }
            return Action.FALSE;
        }

        // a instanceof A && !(a instanceof B)
        // is written as: a instanceof A && (null==a||!(a instanceof B))
        InstanceOf negI1 = isNegationOfInstanceOf(value);
        if (negI1 != null && prev instanceof InstanceOf i2 && negI1.expression().equals(i2.expression())) {
            if (runtime.isAssignableFrom(negI1.testType(), i2.testType())) {
                // B is the most generic, so we have a contradiction
                return Action.FALSE;
            }
            if (runtime.isAssignableFrom(i2.testType(), negI1.testType())) {
                // i1 is the most generic, i2 is more specific; we keep what we have
                return Action.ADD;
            }
            // A unrelated to B, we drop the negation
            return Action.SKIP;
        }

        // !(a instanceof A) && a instanceof B
        InstanceOf negI2 = isNegationOfInstanceOf(prev);
        if (value instanceof InstanceOf i1 && negI2 != null && negI2.expression().equals(i1.expression())) {
            if (runtime.isAssignableFrom(negI2.testType(), i1.testType())) {
                // B is the most generic, so we have a contradiction
                return Action.FALSE;
            }
            if (runtime.isAssignableFrom(i1.testType(), negI2.testType())) {
                // i1 is the most generic, i2 is more specific; we keep what we have
                return Action.ADD;
            }
            // A unrelated to B, we drop the negation
            return Action.REPLACE;
        }

        // null != a && a instanceof B
        InstanceOf i;
        Variable v;
        Negation neg;
        Equals eq;
        Variable ve;
        if ((i = value.asInstanceOf(InstanceOf.class)) != null
            && (v = isVariableExpression(i.expression())) != null
            && prev != null
            && (neg = prev.asInstanceOf(Negation.class)) != null
            && (eq = neg.expression().asInstanceOf(Equals.class)) != null
            && eq.lhs().isNullConstant()
            && (ve = isVariableExpression(eq.rhs())) != null
            && ve.equals(v)) {
            // remove previous
            return Action.REPLACE;
        }
        // null == a && a instanceof B
        InstanceOf i2;
        Variable v2;
        Equals eq2;
        Variable ve2;
        if ((i2 = value.asInstanceOf(InstanceOf.class)) != null
            && (v2 = isVariableExpression(i2.expression())) != null
            && prev != null
            && (eq2 = prev.asInstanceOf(Equals.class)) != null
            && eq2.lhs().isNullConstant()
            && (ve2 = isVariableExpression(eq2.rhs())) != null
            && v2.equals(ve2)) {
            // remove previous
            return Action.FALSE;
        }
        return null;
    }

    // can be extended to include "IsVariableExpression"
    protected Variable isVariableExpression(Expression expression) {
        VariableExpression ve = expression.asInstanceOf(VariableExpression.class);
        return ve == null ? null : ve.variable();
    }

    // a instanceof A && !(a instanceof B)
    // is written as: a instanceof A && (null==a||!(a instanceof B))
    // null==a || !(a instanceof B), in either order: an Or whose operands may throw keeps the order it was written in
    private InstanceOf isNegationOfInstanceOf(Expression expression) {
        Or or;
        if (expression == null || (or = expression.asInstanceOf(Or.class)) == null || or.expressions().size() != 2) {
            return null;
        }
        for (int i = 0; i < 2; i++) {
            Equals equals;
            Negation negation;
            InstanceOf instance;
            if ((equals = or.expressions().get(i).asInstanceOf(Equals.class)) != null
                && equals.lhs().isNullConstant()
                && (negation = or.expressions().get(1 - i).asInstanceOf(Negation.class)) != null
                && (instance = negation.expression().asInstanceOf(InstanceOf.class)) != null
                && instance.expression().equals(equals.rhs())) {
                return instance;
            }
        }
        return null;
    }

    private List<Expression> components(Expression value) {
        Or or;
        if ((or = value.asInstanceOf(Or.class)) != null) {
            return or.expressions();
        }
        return List.of(value);
    }

    private static void recursivelyAdd(ArrayList<Expression> concat, List<Expression> values) {
        for (Expression value : values) {
            And and;
            if ((and = value.asInstanceOf(And.class)) != null) {
                recursivelyAdd(concat, and.expressions());
            } else {
                concat.add(value);
            }
        }
    }

}
