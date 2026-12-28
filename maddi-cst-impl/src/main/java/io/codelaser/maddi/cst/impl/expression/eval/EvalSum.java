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
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;

import io.codelaser.maddi.cst.api.expression.*;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.impl.expression.SumImpl;
import io.codelaser.maddi.cst.impl.expression.util.NumericWidth;
import io.codelaser.maddi.cst.impl.expression.util.Repeatable;
import io.codelaser.maddi.cst.impl.expression.util.WrappingArithmetic;

public class EvalSum {

    private final Runtime runtime;

    public EvalSum(Runtime runtime) {
        this.runtime = runtime;
    }

    public Expression eval(Expression l, Expression r, boolean tryAgain) {
        // arithmetic churn under a budgeted And/Or evaluation counts against the same budget: negating a
        // GreaterThanZero rebuilds and re-sorts its Sum, and the boolean fixed point does this per pass
        // (fernflower round 10c: ConstantPool.constructorLoopBodyThrows ground here for 30+ minutes)
        if (EvalBudget.tickNested()) {
            return new SumImpl(runtime, l, r);
        }
        if (Repeatable.sameValue(l, r))
            return runtime.product(runtime.newInt(2), l);

        Double ln = l.numericValue();
        Double rn = r.numericValue();

        if (ln != null && rn != null) {
            return runtime.intOrDouble(ln + rn);
        }
        if (ln != null && ln == 0.0) return r;
        if (rn != null && rn == 0.0) return l;

        if ((l instanceof Negation nl && nl.expression().equals(r) ||
             r instanceof Negation nr && nr.expression().equals(l))
            && !WrappingArithmetic.mayBeNaN(l) && Repeatable.sameValueTwice(l)) {
            return runtime.intZero();
        }

        // similar code in Equals (common terms)

        Expression[] terms = Stream.concat(expandTerms(l, false),
                expandTerms(r, false)).toArray(Expression[]::new);
        Arrays.sort(terms);
        ParameterizedType width = NumericWidth.common(runtime, l.parameterizedType(), r.parameterizedType());
        Expression[] termsOfProducts = makeProducts(terms, width);
        if (termsOfProducts.length > 1 && tryAgain) {
            // once more, to solve substitutions of variables to constants
            terms = Arrays.stream(termsOfProducts).flatMap(e -> expandTerms(e, false)).toArray(Expression[]::new);
            Arrays.sort(terms);
            termsOfProducts = makeProducts(terms, width);
        }
        if (termsOfProducts.length == 0) return runtime.intZero();
        if (termsOfProducts.length == 1) return termsOfProducts[0];
        widestFirst(termsOfProducts, width);
        return nest(termsOfProducts);
    }

    /*
     The terms are sorted and combined already. Evaluating every partial sum again doubled the work with each term: a
     product of three sums took 14 seconds.
     */
    private Sum nest(Expression[] terms) {
        Sum sum = new SumImpl(runtime, terms[0], terms[1]);
        for (int i = 2; i < terms.length; i++) sum = new SumImpl(runtime, sum, terms[i]);
        return sum;
    }

    /*
     The terms are added from left to right, so one of the first two must have the width of the whole: -1+n+i, for a long n
     and an int i, not -1+i+n. When no term has it any more (n+i+j-n), the first one gets a cast. (maddi#273)
     */
    private void widestFirst(Expression[] terms, ParameterizedType type) {
        int width = NumericWidth.of(type);
        if (NumericWidth.of(terms[0]) >= width || NumericWidth.of(terms[1]) >= width) return;
        int first = terms[0] instanceof Numeric ? 1 : 0;
        int wide = 2;
        while (wide < terms.length && NumericWidth.of(terms[wide]) < width) wide++;
        if (wide == terms.length) {
            terms[first] = widen(terms[first], type);
            Arrays.sort(terms);
            widestFirst(terms, type);
        } else {
            Expression term = terms[wide];
            System.arraycopy(terms, first, terms, first + 1, wide - first);
            terms[first] = term;
        }
    }

    /** A sum or product with the value it has when computed in {@code type}: {@code (long)i+j} for {@code i+j}. */
    Expression inWidth(Expression e, ParameterizedType type) {
        if (NumericWidth.of(e) >= NumericWidth.of(type)) return e;
        return switch (e) {
            case Sum _ -> {
                Expression[] terms = expandTerms(e, false).toArray(Expression[]::new);
                terms = makeProducts(terms, type);
                widestFirst(terms, type);
                yield nest(terms);
            }
            case Product p when p.lhs() instanceof Numeric -> runtime.product(p.lhs(), widen(p.rhs(), type));
            case Product p -> runtime.product(widen(p.lhs(), type), p.rhs());
            default -> e;
        };
    }

    // one term of a sum, or one factor of a product
    private Expression widen(Expression e, ParameterizedType type) {
        if (NumericWidth.of(e) >= NumericWidth.of(type)) return e;
        if (e instanceof Negation negation) return runtime.negate(widen(negation.expression(), type));
        if (e instanceof Sum || e instanceof Product) return inWidth(e, type);
        return NumericWidth.cast(e, type);
    }

    public Expression[] makeProducts(Expression[] terms, ParameterizedType width) {
        List<Expression> result = new ArrayList<>(terms.length);
        int pos = 1;
        Expression term0 = terms[0];
        assert term0 != null;
        result.add(term0); // set the first
        while (pos < terms.length) {
            Expression e = terms[pos];
            int latestIndex = result.size() - 1;
            Expression latest = result.get(latestIndex);
            assert latest != null;
            Numeric ln;
            Numeric rn;
            if ((ln = e.asInstanceOf(Numeric.class)) != null
                && (rn = latest.asInstanceOf(Numeric.class)) != null) {
                Expression sum = runtime.intOrDouble(ln.doubleValue() + rn.doubleValue());
                result.set(latestIndex, sum);
            } else {
                Factor f1 = getFactor(latest);
                Factor f2 = getFactor(e);
                boolean cancel = f1.factor == -f2.factor;
                // x - x is NaN when x is NaN: keep both terms (maddi#272); 0*x is only there because of that
                boolean keep = (cancel || f1.factor == 0 || f2.factor == 0) && WrappingArithmetic.mayBeNaN(f1.term);
                if (!keep && Repeatable.sameValue(f1.term, f2.term)) {
                    if (cancel) {
                        result.set(latestIndex, runtime.intZero());
                    } else {
                        Expression f = runtime.intOrDouble(f1.factor + f2.factor);
                        Expression product = runtime.product(f, f1.term);
                        result.set(latestIndex, product);
                    }
                } else {
                    result.add(e);
                }
            }
            pos++;
        }
        Collections.sort(result);
        result.removeIf(e -> {
            Numeric n;
            return (n = e.asInstanceOf(Numeric.class)) != null && n.doubleValue() == 0;
        });
        if (width != null) result.replaceAll(e -> productInWidth(e, width));
        return result.toArray(Expression[]::new);
    }

    // n+i+i is n+2*(long)i
    private Expression productInWidth(Expression e, ParameterizedType width) {
        if (e instanceof Negation n && n.expression() instanceof Product p) return runtime.negate(inWidth(p, width));
        return e instanceof Product ? inWidth(e, width) : e;
    }

    protected record Factor(double factor, Expression term) {
    }

    protected Factor getFactor(Expression term) {
        assert term != null;
        if (term instanceof Negation neg) {
            Factor f = getFactor(neg.expression());
            return new Factor(-f.factor, f.term);
        }
        if (term instanceof Product p && p.lhs() instanceof Numeric n) {
            return new Factor(n.doubleValue(), NumericWidth.withoutWidening(runtime, p.rhs()));
        }
        return new Factor(1, NumericWidth.withoutWidening(runtime, term));
    }

    // we have more than 2 terms, that's a sum of sums...
    public Expression wrapInSum(Expression[] expressions, int i) {
        assert i >= 2;
        if (i == 2) return runtime.sum(expressions[0], expressions[1]);
        return runtime.sum(wrapInSum(expressions, i - 1), expressions[i - 1]);
    }

    public Stream<Expression> expandTerms(Expression expression, boolean negate) {
        Sum sum;
        if ((sum = expression.asInstanceOf(Sum.class)) != null) {
            return Stream.concat(expandTerms(sum.lhs(), negate),
                    expandTerms(sum.rhs(), negate));
        }
        if (negate) {
            return Stream.of(runtime.negate(expression));
        }
        return Stream.of(expression);
    }
}
