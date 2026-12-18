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

import java.util.*;
import java.util.stream.Collectors;

import io.codelaser.maddi.cst.api.expression.*;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.DependentVariable;
import io.codelaser.maddi.cst.api.variable.FieldReference;
import io.codelaser.maddi.cst.api.variable.This;
import io.codelaser.maddi.cst.api.variable.Variable;
import io.codelaser.maddi.cst.impl.variable.DescendModeEnum;

/**
 * The order in which the operands of an {@code &&} or {@code ||} come out of the simplification (CodeLaser/maddi#257).
 * <p>
 * {@link AndOrSorter} brings operands that may simplify each other together, and so moves them in front of the checks
 * that protect them: {@code z.next != null} in front of {@code z != null}. The simplification works on that sorted
 * list; here we remember the place every operand came from, and follow it through the reductions, to put the survivors
 * back. Only operands whose evaluation can neither throw nor change anything trade places: between two others, they are
 * sorted, so that {@code a && b} and {@code b && a} have one form.
 * <p>
 * An operand that takes over from an earlier one goes to the earlier place when it can be evaluated there, as what
 * follows may rely on it: {@code i >= 0 && a[i] == 1 && i == 3} is {@code i == 3 && a[i] == 1}. When it cannot, it
 * stays behind; and when an operand between the two can throw, the earlier one may be what protects it: there is no
 * right place then, and the reduction is undone.
 */
public class OperandOrder {
    // room for what is derived from an operand, between that operand and the next one
    private static final long STEP = 1L << 20;

    private enum Evaluation {
        /** neither throws nor has a side effect */
        FREE,
        /** may throw only because of the variables it reads: a field of another object, an array element */
        READS,
        FIXED
    }

    private final Runtime runtime;
    private final Map<Expression, Long> places = new IdentityHashMap<>();

    public OperandOrder(Runtime runtime, List<Expression> operands) {
        this.runtime = runtime;
        long place = 0;
        for (Expression operand : operands) {
            places.putIfAbsent(operand, place);
            place += STEP;
        }
    }

    /** {@code dropped} equals {@code kept}. */
    public void duplicate(Expression kept, Expression dropped) {
        places.merge(kept, place(dropped), Math::min);
    }

    /**
     * One operand has been handled.
     *
     * @param sizeBefore the size of {@code handled} before
     * @param previous   its last element before, null when it was empty
     * @param handled    the operands handled so far, {@code value} included unless it was dropped or replaced
     * @param operands   all the operands of this pass
     * @return false when the reduction was undone: {@code handled} is as it was, with {@code value} added
     */
    public boolean step(int sizeBefore, Expression previous, List<Expression> handled, Expression value,
                        List<Expression> operands) {
        boolean previousKept = previous == null;
        boolean valueKept = false;
        List<Expression> derived = null;
        for (int i = Math.max(0, sizeBefore - 1); i < handled.size(); i++) {
            Expression e = handled.get(i);
            if (e == previous) previousKept = true;
            else if (e == value) valueKept = true;
            else {
                if (derived == null) derived = new ArrayList<>(2);
                derived.add(e);
            }
        }
        boolean ok = true;
        if (derived != null) {
            for (Expression d : derived) ok &= derived(d, value, previousKept ? null : previous, handled, operands);
        } else if (valueKept && !previousKept) {
            ok = takesOver(value, previous, operands);
        } else if (!valueKept) {
            ok = takesOver(absorberOf(value, previous, handled), value, operands);
        }
        if (ok) return true;
        while (handled.size() > Math.max(0, sizeBefore - 1)) handled.removeLast();
        if (previous != null) handled.add(previous);
        handled.add(value);
        return false;
    }

    private static Expression absorberOf(Expression value, Expression previous, List<Expression> handled) {
        if (value instanceof Or || value instanceof And) {
            List<Expression> parts = parts(value);
            for (Expression e : handled) {
                if (parts.contains(e)) return e;
            }
        }
        return previous;
    }

    private boolean takesOver(Expression survivor, Expression absorbed, List<Expression> operands) {
        if (survivor == null) return true;
        long p = place(absorbed);
        long own = place(survivor);
        if (p >= own) return true;
        if (canBeEvaluatedInsteadOf(survivor, absorbed)) {
            places.put(survivor, p);
            return true;
        }
        return nothingToProtect(p, own, operands);
    }

    private boolean derived(Expression d, Expression value, Expression replaced, List<Expression> handled,
                            List<Expression> operands) {
        Expression first = replaced != null && place(replaced) < place(value) ? replaced : value;
        long p;
        if (canBeEvaluatedInsteadOf(d, first)) {
            p = place(first);
        } else {
            // it held under a condition, and the operands that made that condition redundant come first
            p = replaced == null ? place(value) : Math.max(place(value), place(replaced));
            List<Expression> parts = new ArrayList<>(parts(value));
            if (replaced != null) parts.addAll(parts(replaced));
            for (Expression e : handled) {
                if (e != d && places.containsKey(e)
                    && parts.stream().anyMatch(part -> e.equals(part) || runtime.isNegationOf(e, part))) {
                    p = Math.max(p, place(e));
                }
            }
            if (!nothingToProtect(place(first), p, operands)) return false;
            p++;
        }
        places.merge(d, p, Math::min);
        return true;
    }

    // between two places, not included: no operand that relied on what was evaluated in the first one
    private boolean nothingToProtect(long from, long to, List<Expression> operands) {
        for (Expression e : operands) {
            long p = place(e);
            if (p > from && p < to && evaluation(e) != Evaluation.FREE) return false;
        }
        return true;
    }

    private long place(Expression e) {
        return places.getOrDefault(e, 0L);
    }

    private static List<Expression> parts(Expression e) {
        List<Expression> direct = e instanceof Or or ? or.expressions()
                : e instanceof And and ? and.expressions()
                : e instanceof InlineConditional ic ? List.of(ic.condition()) : List.of();
        List<Expression> all = new ArrayList<>(direct);
        for (Expression part : direct) {
            if (part instanceof Or || part instanceof And) all.addAll(parts(part));
        }
        return all;
    }

    private boolean canBeEvaluatedInsteadOf(Expression survivor, Expression absorbed) {
        Evaluation evaluation = evaluation(survivor);
        if (evaluation == Evaluation.FREE) return true;
        // reading what was always read in that place
        return evaluation == Evaluation.READS && evaluation(absorbed) == Evaluation.READS
               && !hasConditionalPart(absorbed) && variables(absorbed).containsAll(variables(survivor));
    }

    private static Set<Variable> variables(Expression e) {
        return e.variables(DescendModeEnum.NO).collect(Collectors.toSet());
    }

    private static boolean hasConditionalPart(Expression expression) {
        boolean[] found = {false};
        expression.visit(e -> {
            if (e instanceof Or || e instanceof And || e instanceof InlineConditional) found[0] = true;
            return !found[0];
        });
        return found[0];
    }

    /**
     * The survivors, every one in its place, with the sorted order between operands that may trade places: those that
     * can neither throw nor have a side effect, and adjacent ones that may throw only through the variables they read,
     * when they read the same variables, so that they throw under the same condition.
     */
    public List<Expression> restore(List<Expression> survivors) {
        List<Expression> inPlace = new ArrayList<>(survivors);
        inPlace.sort(Comparator.comparingLong(this::place)); // stable
        List<Expression> result = new ArrayList<>(inPlace.size());
        List<Expression> free = new ArrayList<>();
        List<Expression> sameReads = new ArrayList<>();
        Set<Variable> read = null;
        for (Expression e : inPlace) {
            Evaluation evaluation = evaluation(e);
            if (evaluation == Evaluation.FREE) {
                flush(sameReads, result);
                free.add(e);
                continue;
            }
            flush(free, result);
            if (evaluation == Evaluation.READS && !hasConditionalPart(e)) {
                Set<Variable> variables = variables(e);
                if (!variables.equals(read)) {
                    flush(sameReads, result);
                    read = variables;
                }
                sameReads.add(e);
            } else {
                flush(sameReads, result);
                read = null;
                result.add(e);
            }
        }
        flush(sameReads, result);
        flush(free, result);
        return List.copyOf(result);
    }

    private static void flush(List<Expression> tradePlaces, List<Expression> result) {
        if (tradePlaces.isEmpty()) return;
        result.addAll(tradePlaces.size() == 1 ? tradePlaces : AndOrSorter.sort(tradePlaces));
        tradePlaces.clear();
    }

    private Evaluation evaluation(Expression expression) {
        boolean nullCheck = AndOrSorter.isNullCheck(expression);
        Evaluation[] result = {Evaluation.FREE};
        expression.visit(element -> {
            if (element instanceof Expression e) {
                Evaluation evaluation = ofNode(e, nullCheck);
                if (evaluation.compareTo(result[0]) > 0) result[0] = evaluation;
            }
            return result[0] != Evaluation.FIXED;
        });
        return result[0];
    }

    // what is not known to be harmless is fixed: calls, assignments, casts, divisions, pattern variables, ...
    private Evaluation ofNode(Expression e, boolean nullCheck) {
        return switch (e) {
            case VariableExpression ve -> ofVariable(ve.variable(), nullCheck);
            case EmptyExpression _ -> Evaluation.FIXED;
            case Divide _, Remainder _ -> Evaluation.FIXED;
            case InstanceOf io -> io.patternVariable() == null ? Evaluation.FREE : Evaluation.FIXED;
            case Cast cast -> cast.parameterizedType().isPrimitiveExcludingVoid()
                              && cast.expression().parameterizedType().isPrimitiveExcludingVoid()
                    ? Evaluation.FREE : Evaluation.FIXED;
            case And _, Or _, Negation _, Equals _, GreaterThanZero _, Sum _, Product _, BitwiseNegation _,
                 InlineConditional _, EnclosedExpression _, ConstantExpression<?> _, TypeExpression _ -> Evaluation.FREE;
            case BinaryOperator bo -> divides(bo.operator()) ? Evaluation.FIXED : Evaluation.FREE;
            case UnaryOperator _ -> Evaluation.FREE;
            default -> Evaluation.FIXED;
        };
    }

    private boolean divides(MethodInfo operator) {
        return operator == runtime.divideOperatorInt() || operator == runtime.remainderOperatorInt();
    }

    private static Evaluation ofVariable(Variable variable, boolean nullCheck) {
        if (variable instanceof DependentVariable) return Evaluation.READS;
        if (variable instanceof FieldReference fr && !fr.fieldInfo().isStatic()
            && !(fr.scopeVariable() instanceof This)) {
            return Evaluation.READS;
        }
        // unboxing null throws
        ParameterizedType type = variable.parameterizedType();
        return !nullCheck && type.isBoxedExcludingVoid() ? Evaluation.READS : Evaluation.FREE;
    }
}
