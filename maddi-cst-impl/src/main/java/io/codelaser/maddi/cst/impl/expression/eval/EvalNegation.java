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

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import io.codelaser.maddi.annotation.NotNull;
import io.codelaser.maddi.annotation.rare.IgnoreModifications;
import io.codelaser.maddi.cst.api.expression.*;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.variable.DependentVariable;
import io.codelaser.maddi.cst.api.variable.FieldReference;
import io.codelaser.maddi.cst.api.variable.LocalVariable;
import io.codelaser.maddi.cst.api.variable.This;
import io.codelaser.maddi.cst.api.variable.Variable;
import io.codelaser.maddi.cst.impl.expression.NegationImpl;
import io.codelaser.maddi.cst.impl.expression.util.WrappingArithmetic;

public class EvalNegation {
    private final Runtime runtime;
    private final EvalOptions evalOptions;

    public EvalNegation(Runtime runtime) {
        this(runtime, EvalOptions.DEFAULT);
    }

    public EvalNegation(Runtime runtime, EvalOptions evalOptions) {
        this.runtime = runtime;
        this.evalOptions = evalOptions;
    }

    /*
     Memoization, exact by purity of negation. The simplifier ASKS for negations far more often than it
     needs new ones: isNegationOf(e1,e2) is implemented as e1.equals(negate(e2)) and sits inside anyMatch
     loops over conjunct lists, so the same instances are negated over and over — and negating an And/Or
     runs the full EvalAnd/EvalOr fixed point (De Morgan + re-simplification). VALUE keys, not identity:
     the And/Or fixed point REBUILDS fresh instances every pass, so identity hits die immediately while
     structurally-equal keys keep hitting (equality itself is cheap: cached hashCode + complexity
     fast-path). The cache lives on THIS EvalNegation instance — one per Runtime — never static: a static
     cache outlives the Runtime, and a structurally-equal key from a different Runtime would hand back a
     negation built from foreign runtime objects. Concurrent (the analyzer evaluates in parallel); crude
     clear-on-cap eviction.

     NOT keyed on expressions that mention a LOCAL VARIABLE: see the note in LocalVariableImpl -- a local's
     fullyQualifiedName is its BARE NAME, so two same-named locals from different methods are equal() and
     hash alike, while their TYPES may differ. One Runtime spans every method and compilation unit of a
     session, which makes this cache exactly the "cross-method structure keyed by Variable" that note warns
     against: method A caching the negation of `l0` (a Throwable) hands method B, which happens to name a
     boolean `l0` too, A's expression -- and B then trips EvalAnd's "Non-boolean return type for l0 in And:
     Type Throwable". Locals are the only variables whose FQN is not globally unique; descending covers the
     ones reached through a scope or array (`a[i]`, `local.field`).

     The screen sits on the PUT, not the GET, so the hit path stays O(1). That is sound because equality is
     purely FQN-based (VariableImpl.fqnForEquality): a local's FQN is a bare name, a field's is dotted and a
     parameter's is method-qualified, so a local-bearing expression can never be equal() to a local-free one.
     Nothing local-bearing is ever stored, hence nothing local-bearing can ever hit.

     A HIT COUNTS ONLY WHEN IT IS ON THE SAME ELEMENTS. An fqn is unique within one source set, not within a session:
     with one class in two source sets, `input[i + 1]`, `this.f` and `X.g` in the one copy are equal() to those in the
     other, and the second copy was handed the first one's expression, on another method's parameter
     (CodeLaser/maddi-mod#335). So the entry keeps the expression it was made from, and a lookup compares the
     parameters, fields and types of the two, which do tell source sets apart. Another copy's entry is replaced.
     */
    private static final int CACHE_MIN_COMPLEXITY = 3;
    private static final int CACHE_MAX_SIZE = 8192;
    // @IgnoreModifications (road §050): an idempotent memo -- the VariableImpl.cachedHash idiom at cache
    // scale; the degraded-result guard above keeps the memoized values canonical, so the mutation is
    // observationally invisible. The last never-forms holdout of the eventual cluster (2026-08-01).
    @IgnoreModifications
    private final ConcurrentHashMap<Expression, Entry> negationCache = new ConcurrentHashMap<>();

    /* 'of' and not the map's key: when an entry is replaced, the map holds on to its first, equal, key */
    private record Entry(Expression of, Expression negation) {
    }

    private Expression cached(Expression v) {
        Entry entry = negationCache.get(v);
        return entry != null && (entry.of == v || onSameElements(entry.of, v)) ? entry.negation : null;
    }

    /* for two equal expressions */
    private boolean onSameElements(Expression e1, Expression e2) {
        Iterator<Variable> it1 = e1.variables(runtime.descendModeYes()).iterator();
        Iterator<Variable> it2 = e2.variables(runtime.descendModeYes()).iterator();
        while (it1.hasNext() && it2.hasNext()) {
            Variable v1 = it1.next();
            Variable v2 = it2.next();
            if (v1 != v2 && !sameElement(v1, v2)) return false;
        }
        return !it1.hasNext() && !it2.hasNext();
    }

    private static boolean sameElement(Variable v1, Variable v2) {
        return switch (v1) {
            case ParameterInfo pi -> pi.equals(v2);
            // the scope, and the array and index of an array element, are among the variables themselves
            case FieldReference fr1 -> v2 instanceof FieldReference fr2 && fr1.fieldInfo().equals(fr2.fieldInfo());
            case This this1 -> v2 instanceof This this2 && this1.typeInfo().equals(this2.typeInfo());
            case DependentVariable _ -> v2 instanceof DependentVariable;
            default -> false;
        };
    }

    /*
     A re-parse that replaces types makes every cached expression a generation old: one entry reaches its types, and
     through them their analysis, so the cache kept each replaced generation alive (fernflower, rewire driver: about
     360 MB per full re-analysis); and a hit, equal by name, handed the new generation an expression on the old
     types. The per-thread memo below lives for one operation and needs nothing.
     */
    public void forgetMemos() {
        negationCache.clear();
    }

    private boolean mentionsLocalVariable(Expression v) {
        return v.variables(runtime.descendModeYes()).anyMatch(x -> x instanceof LocalVariable);
    }

    /*
     The memo for what the cache above refuses: a second, per-thread memo scoped to ONE top-level operation
     (EvalBudget.operationId). Everything negated inside one operation comes from one method's context, so the
     bare-name collision of locals cannot happen there -- and that is where the repetition is: a method body's
     conditions are mostly locals, which left the And/Or fixed point negating the same local-bearing operands over
     and over, De Morgan plus re-simplification each time (a shared And/Or tree of depth 8 over locals: 224 ms,
     the same tree over fields: 0.7 ms). Degraded (over-budget) results may live here: the scope is the operation
     whose budget degraded them, so nothing leaks to another. Cleared when the operation changes.
     */
    private static final EvalSwitches.Gate SCOPED_MEMO_OFF = EvalSwitches.gate("NOSCOPEDNEGMEMO");
    private static final int SCOPED_MAX_SIZE = 8192;

    private static final class ScopedMemo {
        // @IgnoreModifications (road §050): the memo's scope tag, per thread -- part of the disclaimed memo state
        @IgnoreModifications
        int operationId = -1;
        final HashMap<Expression, Expression> map = new HashMap<>();

        HashMap<Expression, Expression> forCurrentOperation() {
            int current = EvalBudget.operationId();
            if (current != operationId) {
                map.clear();
                operationId = current;
            } else if (map.size() >= SCOPED_MAX_SIZE) {
                map.clear();
            }
            return map;
        }
    }

    @IgnoreModifications
    private static final ThreadLocal<ScopedMemo> SCOPED = ThreadLocal.withInitial(ScopedMemo::new);

    static {
        // gone when the operation ends, not when the next one starts: the memo must not outlive its model
        EvalBudget.onEndOfOperation(SCOPED::remove);
    }

    /** The memoized negation of {@code v}, from either memo, or null: a lookup, never a computation. */
    public Expression memoized(Expression v) {
        if (v.complexity() < CACHE_MIN_COMPLEXITY) return null;
        Expression cached = cached(v);
        if (cached != null) return cached;
        if (SCOPED_MEMO_OFF.get() || EvalBudget.operationId() < 0) return null;
        return SCOPED.get().forCurrentOperation().get(v);
    }

    public Expression eval(@NotNull Expression v) {
        Objects.requireNonNull(v);
        if (v.complexity() < CACHE_MIN_COMPLEXITY) return compute(v);
        Expression cached = cached(v);
        if (cached != null) return cached;
        if (SCOPED_MEMO_OFF.get()) {
            Expression result = compute(v);
            storeGlobally(v, result);
            return result;
        }
        // negation opens an operation of its own when called at top level, so that the De Morgan recursion below
        // (negate every operand, then and()/or() them) shares one scope and one budget; nested, it joins the caller's
        EvalBudget.enter(evalOptions.maxEvalEntriesPerTopLevel());
        try {
            HashMap<Expression, Expression> scoped = SCOPED.get().forCurrentOperation();
            Expression inScope = scoped.get(v);
            if (inScope != null) return inScope;
            Expression result = compute(v);
            scoped.put(v, result);
            storeGlobally(v, result);
            return result;
        } finally {
            EvalBudget.exit();
        }
    }

    private void storeGlobally(Expression v, Expression result) {
        // an over-budget compute yields a DEGRADED (unsimplified) result — never memoize those, or budget
        // state leaks nondeterministically across top-level operations (see EvalBudget.overBudget)
        if (!EvalBudget.overBudget() && !mentionsLocalVariable(v)) {
            if (negationCache.size() >= CACHE_MAX_SIZE) negationCache.clear();
            negationCache.put(v, new Entry(v, result));
        }
    }

    private Expression compute(@NotNull Expression v) {
        if (v instanceof BooleanConstant boolValue) {
            return boolValue.negate();
        }
        if(v instanceof Negation n) {
            return n.expression();
        }
        if (v instanceof Numeric numeric) {
            return numeric.negate();
        }
        if (v.isEmpty()) {
            return v;
        }
        // over budget, De Morgan re-enters the And/Or fixed point once per operand, and without the cache a
        // subtree shared by several operands is negated once per path to it: exponential (maddi-mod#20)
        if ((v instanceof Or || v instanceof And) && EvalBudget.nestedOverBudget()) {
            return new NegationImpl(runtime.logicalNotOperatorBool(), runtime.precedenceUnary(), v);
        }
        if (v instanceof Or or) {
            List<Expression> negated = or.expressions().stream().map(runtime::negate).toList();
            return runtime.and(negated);
        }
        if (v instanceof And and) {
            List<Expression> negated = and.expressions().stream().map(runtime::negate).toList();
            return runtime.or(negated);
        }
        if (v instanceof Sum sum) {
            return negate(sum);
        }
        // ⛔ maddi#270: with an operand that may be NaN, !(a < b) is not a >= b, and stays a Negation
        if (v instanceof GreaterThanZero greaterThanZero
            && !WrappingArithmetic.mayBeNaN(greaterThanZero.expression())) {
            return negate(greaterThanZero);
        }
        if (v instanceof BinaryOperator comparison) {
            Expression res = new EvalBinaryOperator(runtime).negateKept(comparison);
            if (res != null) return res;
        }
        if (v instanceof Equals equals) {
            Expression res = negate(equals);
            if (res != null) return res;
        }

        MethodInfo operator = v.isNumeric() ? runtime.unaryMinusOperatorInt() : runtime.logicalNotOperatorBool();
        Negation negation = new NegationImpl(operator, runtime.precedenceUnary(), v);

        if (v instanceof InstanceOf i) {
            Expression varIsNull = runtime.equals(runtime.nullConstant(), i.expression());
            return runtime.or(negation, varIsNull);
        }
        return negation;
    }

    public Expression negate(Sum sum) {
        return runtime.sum(runtime.negate(sum.lhs()), runtime.negate(sum.rhs()));
    }

    // only when no operand can be NaN
    private Expression negate(GreaterThanZero gt0) {
        Expression negated = new EvalInequality(runtime).negateExactly(gt0.expression());
        return runtime.greater(negated, runtime.intZero(), !gt0.allowEquals());
    }

    public Expression negate(Equals equals) {
        InlineConditional icl;
        if ((icl = equals.lhs().asInstanceOf(InlineConditional.class)) != null) {
            Expression result = new EvalEquals(runtime).tryToRewriteConstantEqualsInlineNegative(equals.rhs(), icl);
            if (result != null) return result;
        }
        InlineConditional icr;
        if ((icr = equals.rhs().asInstanceOf(InlineConditional.class)) != null) {
            return new EvalEquals(runtime).tryToRewriteConstantEqualsInlineNegative(equals.lhs(), icr);
        }
        return null;
    }
}
