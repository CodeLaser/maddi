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
import java.util.List;
import java.util.stream.Stream;

import io.codelaser.maddi.cst.api.expression.*;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.impl.expression.EqualsImpl;
import io.codelaser.maddi.cst.impl.expression.util.NumericWidth;
import io.codelaser.maddi.cst.impl.expression.util.Repeatable;
import io.codelaser.maddi.cst.impl.expression.util.WrappingArithmetic;
import io.codelaser.maddi.util.IntUtil;

public class EvalEquals {
    private final Runtime runtime;

    public EvalEquals(Runtime runtime) {
        this.runtime = runtime;
    }

    public Expression evalMethod(MethodCall methodCall, Expression lhs, Expression rhs) {
        if (Repeatable.sameValue(lhs, rhs)) return runtime.constantTrue();
        if (lhs == methodCall.object() && rhs == methodCall.parameterExpressions().get(0)) {
            // don't touch, no change
            return methodCall;
        }
        return runtime.newMethodCallBuilder()
                .setConcreteReturnType(methodCall.concreteReturnType())
                .setModificationTimes(methodCall.modificationTimes())
                .setMethodInfo(methodCall.methodInfo())
                .setObject(lhs)
                .setObjectIsImplicit(methodCall.objectIsImplicit())
                .setParameterExpressions(List.of(rhs))
                .setSource(methodCall.source())
                .addAnnotations(methodCall.annotations())
                .addComments(methodCall.comments())
                .build();
    }

    public Expression eval(Expression lhs, Expression rhs) {
        // x == x is false when x is NaN (maddi#272); the terms below do not cancel then either
        if (Repeatable.sameValue(lhs, rhs) && !WrappingArithmetic.mayBeNaN(lhs)) return runtime.constantTrue();

        ConstantExpression<?> lc, rc;
        if ((lc = lhs.asInstanceOf(ConstantExpression.class)) != null
            && ((rc = rhs.asInstanceOf(ConstantExpression.class)) != null
                && !lc.isNullConstant()
                && !rc.isNullConstant())) {
            return new EvalConstant(runtime).equalsExpression(lc, rc);
        }

        InlineConditional inlineLeft;
        if ((inlineLeft = lhs.asInstanceOf(InlineConditional.class)) != null) {
            Expression result = tryToRewriteConstantEqualsInline(rhs, inlineLeft);
            if (result != null) return result;
        }
        InlineConditional inlineRight;
        if ((inlineRight = rhs.asInstanceOf(InlineConditional.class)) != null) {
            Expression result = tryToRewriteConstantEqualsInline(lhs, inlineRight);
            if (result != null) return result;
        }

        // x == 3 is 3 == x. On the right, the constant would be negated twice, as a double: Long.MIN_VALUE and 1e30 change
        if (rhs.isInstanceOf(Numeric.class)) {
            Expression constant = rhs;
            rhs = lhs;
            lhs = constant;
        }

        // both sides are compared in the wider of the two types: n == i+j is not n-j == i (maddi#273)
        EvalSum evalSum = new EvalSum(runtime);
        ParameterizedType width = lhs.isNumeric() && rhs.isNumeric()
                ? NumericWidth.common(runtime, lhs.parameterizedType(), rhs.parameterizedType()) : null;
        if (width != null) {
            lhs = NumericWidth.asTerm(lhs, width);
            rhs = NumericWidth.asTerm(rhs, width);
        }
        Expression[] terms = Stream.concat(evalSum.expandTerms(lhs, false),
                evalSum.expandTerms(rhs, true)).toArray(Expression[]::new);
        Arrays.sort(terms);
        Expression[] termsOfProducts = evalSum.makeProducts(terms, width);

        if (termsOfProducts.length == 0) {
            return runtime.constantTrue();
        }
        if (termsOfProducts.length == 1) {
            if (termsOfProducts[0].isInstanceOf(Numeric.class)) {
                return runtime.constantFalse();
            }
            Negation neg;
            if ((neg = termsOfProducts[0].asInstanceOf(Negation.class)) != null) {
                return new EqualsImpl(runtime, zero(lhs), neg.expression());
            }
            // 0 == 3*x --> 0 == x, but not for 0*x, kept because x may be NaN
            Product p;
            if ((p = termsOfProducts[0].asInstanceOf(Product.class)) != null && p.lhs().numericValue() != null
                && p.lhs().numericValue() != 0) {
                return new EqualsImpl(runtime, zero(lhs), p.rhs());
            }
            return new EqualsImpl(runtime, zero(lhs), termsOfProducts[0]);
        }
        Expression newLeft;
        Expression newRight;

        // 4 == xx; -4 == -x, ...
        Double d = termsOfProducts[0].numericValue();
        Negation neg;
        if (d != null) {
            // -4 + -x --> -4 == x
            if (d < 0 && termsOfProducts[1].isInstanceOf(Negation.class)) {
                newLeft = constant(termsOfProducts[0]);
                newRight = wrapSum(termsOfProducts, true);
                // 4 + i == 0 --> -4 == i
            } else if (d > 0 && !(termsOfProducts[1].isInstanceOf(Negation.class))) {
                newLeft = runtime.intOrDouble(-d);
                newRight = wrapSum(termsOfProducts, false);
                // -4 + x == 0 --> 4 == x
            } else if (d < 0) {
                newLeft = runtime.intOrDouble(-d);
                newRight = wrapSum(termsOfProducts, false);
            } else {
                newLeft = constant(termsOfProducts[0]);
                newRight = wrapSum(termsOfProducts, true);
            }
        } else if ((neg = termsOfProducts[0].asInstanceOf(Negation.class)) != null) {
            newLeft = neg.expression();
            newRight = wrapSum(termsOfProducts, false);
        } else {
            newLeft = termsOfProducts[0];
            newRight = wrapSum(termsOfProducts, true);
        }

        if (width != null) {
            // what is left of n+i == n+j+k is i == j+k, with a long sum
            newLeft = evalSum.inWidth(newLeft, width);
            newRight = evalSum.inWidth(newRight, width);
        }
        // recurse
        return new EqualsImpl(runtime, newLeft, newRight);
    }

    // 3L==n and 3==n are the same condition, and so are 1.5F==f and 1.5==f: an int or else a long where the value is one,
    // a double otherwise. A constant that has that form stays the object it is, a rebuilt one keeps its comments and its
    // source. One made without a source gets the empty one, as a computed constant has
    private Expression constant(Expression constant) {
        Expression e = constant.source() == null ? constant.withSource(runtime.noSource()) : constant;
        if (e.isInstanceOf(IntConstant.class)) return e;
        Long l = WrappingArithmetic.integralConstant(e);
        if (l == null && (e.isInstanceOf(FloatConstant.class) || e.isInstanceOf(DoubleConstant.class))) {
            double d = e.numericValue();
            // 1e30 is a mathematical integer, but not a long
            if (!IntUtil.isMathematicalInteger(d) || Math.abs(d) >= 0x1p63) {
                return e.isInstanceOf(DoubleConstant.class) ? e : runtime.newDouble(e.comments(), e.source(), d);
            }
            l = (long) d;
        }
        if (l == null) return e;
        if (l == l.intValue()) return runtime.newInt(e.comments(), e.source(), l.intValue());
        return e.isInstanceOf(LongConstant.class) ? e : runtime.newLong(e.comments(), e.source(), l);
    }

    // The zero in 0==x is not among the terms: when it is in the source, the result has its source
    private Expression zero(Expression lhs) {
        Expression zero = runtime.intZero();
        return lhs.isInstanceOf(Numeric.class) && lhs.source() != null && lhs.numericValue() == 0
                ? zero.withSource(lhs.source()) : zero;
    }

    private Expression wrapSum(Expression[] termsOfProducts,
                               boolean negate) {
        if (termsOfProducts.length == 2) {
            return negate ? runtime.negate(termsOfProducts[1]) : termsOfProducts[1];
        }
        return wrapSum(termsOfProducts, 1, termsOfProducts.length, negate);
    }

    private Expression wrapSum(Expression[] termsOfProducts,
                               int start, int end,
                               boolean negate) {
        if (end - start == 2) {
            Expression s1 = termsOfProducts[start];
            Expression t1 = negate ? runtime.negate(s1) : s1;
            Expression s2 = termsOfProducts[start + 1];
            Expression t2 = negate ? runtime.negate(s2) : s2;
            return runtime.sum(t1, t2);
        }
        Expression t1 = wrapSum(termsOfProducts, start, end - 1, negate);
        Expression s2 = termsOfProducts[end - 1];
        Expression t2 = negate ? runtime.negate(s2) : s2;
        return runtime.sum(t1, t2);
    }

    // (a ? null: b) == null with guaranteed b != null --> !a
    // (a ? x: b) == null with guaranteed b != null --> !a&&x==null

    // GENERAL:
    // (a ? x: y) == c  ; if y != c, guaranteed, then the result is a&&x==c
    // (a ? x: y) == c  ; if x != c, guaranteed, then the result is !a&&y==c

    // see test ConditionalChecks_7; TestEqualsConstantInline
    public Expression tryToRewriteConstantEqualsInline(Expression c, InlineConditional inlineConditional) {
        InlineConditional inline2;
        if ((inline2 = c.asInstanceOf(InlineConditional.class)) != null) {
            // silly check a1?b1:c1 == a1?b2:c2 === b1 == b2 && c1 == c2
            if (Repeatable.sameValue(inline2.condition(), inlineConditional.condition())) {
                return runtime.and(
                        eval(inlineConditional.ifTrue(), inline2.ifTrue()),
                        eval(inlineConditional.ifFalse(), inline2.ifFalse()));
            }
            return null;
        }

        boolean ifTrueGuaranteedNotEqual;
        boolean ifFalseGuaranteedNotEqual;

        Expression recursively1;
        InlineConditional inlineTrue;
        if ((inlineTrue = inlineConditional.ifTrue().asInstanceOf(InlineConditional.class)) != null) {
            recursively1 = tryToRewriteConstantEqualsInline(c, inlineTrue);
            ifTrueGuaranteedNotEqual = recursively1 != null && recursively1.isBoolValueFalse();
        } else {
            recursively1 = null;
            if (c.isNullConstant()) {
                ifTrueGuaranteedNotEqual = runtime.isNotNull0(inlineConditional.ifTrue());
            } else {
                ifTrueGuaranteedNotEqual = eval(inlineConditional.ifTrue(), c).isBoolValueFalse();
            }
        }

        if (ifTrueGuaranteedNotEqual) {
            Expression notCondition = runtime.negate(inlineConditional.condition());
            return runtime.and(notCondition, eval(inlineConditional.ifFalse(), c));
        }

        Expression recursively2;
        InlineConditional inlineFalse;
        if ((inlineFalse = inlineConditional.ifFalse().asInstanceOf(InlineConditional.class)) != null) {
            recursively2 = tryToRewriteConstantEqualsInline(c, inlineFalse);
            ifFalseGuaranteedNotEqual = recursively2 != null && recursively2.isBoolValueFalse();
        } else {
            recursively2 = null;
            if (c.isNullConstant()) {
                ifFalseGuaranteedNotEqual = runtime.isNotNull0(inlineConditional.ifFalse());
            } else {
                ifFalseGuaranteedNotEqual = eval(inlineConditional.ifFalse(), c).isBoolValueFalse();
            }
        }

        if (ifFalseGuaranteedNotEqual) {
            return runtime.and(inlineConditional.condition(), eval(inlineConditional.ifTrue(), c));
        }

        // we try to do something with recursive results
        if (recursively1 != null && recursively2 != null) {
            Expression notCondition = runtime.negate(inlineConditional.condition());
            return runtime.or(runtime.and(inlineConditional.condition(), recursively1),
                    runtime.and(notCondition, recursively2));
        }

        if (c.isNullConstant()) {
            if (inlineConditional.ifTrue().isNullConstant()) {
                // null == (a ? null: b) --> a || (b == null)
                return runtime.or(inlineConditional.condition(),
                        eval(runtime.nullConstant(), inlineConditional.ifFalse()));
            }
            if (inlineConditional.ifFalse().isNullConstant()) {
                // null== (a ? b : null) --> !a || (b == null)
                return runtime.or(runtime.negate(inlineConditional.condition()),
                        eval(runtime.nullConstant(), inlineConditional.ifTrue()));
            }
        }
        return null;
    }

    // (a ? null: b) != null --> !a

    // GENERAL:
    // (a ? x: y) != c  ; if y == c, guaranteed, then the result is a&&x!=c
    // (a ? x: y) != c  ; if x == c, guaranteed, then the result is !a&&y!=c

    // see test ConditionalChecks_7; TestEqualsConstantInline
    public Expression tryToRewriteConstantEqualsInlineNegative(Expression c,
                                                               InlineConditional inlineConditional) {
        InlineConditional inline2;
        if ((inline2 = c.asInstanceOf(InlineConditional.class)) != null) {
            // silly check a1?b1:c1 != a1?b2:c2 === b1 != b2 || c1 != c2
            if (Repeatable.sameValue(inline2.condition(), inlineConditional.condition())) {
                return runtime.or(
                        runtime.negate(eval(inlineConditional.ifTrue(), inline2.ifTrue())),
                        runtime.negate(eval(inlineConditional.ifFalse(), inline2.ifFalse())));
            }
            return null;
        }

        boolean ifTrueGuaranteedEqual;
        boolean ifFalseGuaranteedEqual;

        if (c.isNullConstant()) {
            ifTrueGuaranteedEqual = inlineConditional.ifTrue().isNullConstant();
            ifFalseGuaranteedEqual = inlineConditional.ifFalse().isNullConstant();
        } else {
            ifTrueGuaranteedEqual = eval(inlineConditional.ifTrue(), c).isBoolValueTrue();
            ifFalseGuaranteedEqual = eval(inlineConditional.ifFalse(), c).isBoolValueTrue();
        }
        if (ifTrueGuaranteedEqual) {
            Expression notCondition = runtime.negate(inlineConditional.condition());
            return runtime.and(notCondition, runtime.negate(eval(inlineConditional.ifFalse(), c)));
        }
        if (ifFalseGuaranteedEqual) {
            return runtime.and(inlineConditional.condition(), runtime.negate(eval(inlineConditional.ifTrue(), c)));
        }
        return null;
    }

}
