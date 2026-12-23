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

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.Stream;

import io.codelaser.maddi.cst.api.element.Comment;
import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.element.Source;
import io.codelaser.maddi.cst.api.element.Visitor;
import io.codelaser.maddi.cst.api.expression.*;
import io.codelaser.maddi.cst.api.info.InfoMapView;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.output.element.Symbol;
import io.codelaser.maddi.cst.api.output.element.Text;
import io.codelaser.maddi.cst.api.runtime.Predefined;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.translate.TranslationMap;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.DescendMode;
import io.codelaser.maddi.cst.api.variable.Variable;
import io.codelaser.maddi.cst.impl.expression.util.ExpressionComparator;
import io.codelaser.maddi.cst.impl.expression.util.InternalCompareToException;
import io.codelaser.maddi.cst.impl.expression.util.PrecedenceEnum;
import io.codelaser.maddi.cst.impl.expression.util.WrappingArithmetic;
import io.codelaser.maddi.cst.impl.output.OutputBuilderImpl;
import io.codelaser.maddi.cst.impl.output.SymbolEnum;
import io.codelaser.maddi.cst.impl.output.TextImpl;
import io.codelaser.maddi.util.IntUtil;

public class GreaterThanZeroImpl extends ExpressionImpl implements GreaterThanZero {
    private final Expression expression;
    private final boolean allowEquals;
    private final Predefined predefined;

    public GreaterThanZeroImpl(Predefined predefined, Expression expression, boolean allowEquals) {
        this(List.of(), null, predefined, expression, allowEquals);
    }

    public GreaterThanZeroImpl(List<Comment> comments, Source source, Predefined predefined, Expression expression, boolean allowEquals) {
        super(comments, source, 1 + expression.complexity());
        this.expression = expression;
        this.allowEquals = allowEquals;
        this.predefined = predefined;
    }

    @Override
    public Expression withSource(Source source) {
        return new GreaterThanZeroImpl(comments(), source, predefined, expression, allowEquals);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof GreaterThanZeroImpl that)) return false;
        return allowEquals == that.allowEquals && Objects.equals(expression, that.expression);
    }

    @Override
    public int hashCode() {
        return Objects.hash(expression, allowEquals);
    }

    @Override
    public Expression expression() {
        return expression;
    }

    @Override
    public boolean allowEquals() {
        return allowEquals;
    }

    public record XBImpl(Expression x, double b, boolean lessThan) implements XB {
    }

    @Override
    public XB extract(Runtime runtime) {
        Sum sumValue = expression.asInstanceOf(Sum.class);
        if (sumValue != null) {
            Double d = sumValue.numericPartOfLhs();
            if (d != null) {
                Expression v = sumValue.nonNumericPartOfLhs(runtime);
                Expression x;
                boolean lessThan;
                double b;
                if (v instanceof Negation ne) {
                    x = ne.expression();
                    lessThan = true;
                    if (IntUtil.isMathematicalInteger(d) && ne.parameterizedType().isMathematicallyInteger()) {
                        assert !allowEquals : "By convention, we store x < 4 rather than x <= 3";
                        b = d - 1;
                    } else {
                        b = d;
                    }
                } else {
                    x = v;
                    lessThan = false;
                    b = -d;
                }
                return new XBImpl(x, b, lessThan);
            }
        }
        Expression x;
        boolean lessThan;
        double d;
        if (expression instanceof Negation ne) {
            x = ne.expression();
            lessThan = true;
            if (!allowEquals && x.parameterizedType().isMathematicallyInteger()) {
                d = -1;
            } else {
                d = 0;
            }
        } else {
            x = expression;
            lessThan = false;
            d = 0;
        }
        return new XBImpl(x, d, lessThan);
    }

    @Override
    public ParameterizedType parameterizedType() {
        return predefined.booleanParameterizedType();
    }

    @Override
    public Precedence precedence() {
        return PrecedenceEnum.RELATIONAL;
    }

    @Override
    public int order() {
        return ExpressionComparator.ORDER_GEQ0;
    }

    @Override
    public int internalCompareTo(Expression expression) {
        if (expression instanceof BinaryOperator binary) {
            return -BinaryOperatorImpl.compareBinaryToGt0(binary, this);
        }
        if (!(expression instanceof GreaterThanZero other)) throw new InternalCompareToException();

        int c = BinaryOperatorImpl.compareVariables(this, expression);
        if (c != 0) return c;
        // descending, which gives x<3||x>=5
        int d = other.expression().compareTo(this.expression);
        return d != 0 ? d : Boolean.compare(other.allowEquals(), allowEquals);
    }

    @Override
    public Expression translate(TranslationMap translationMap) {
        Expression translated = translationMap.translateExpression(this);
        if (translated != this) return translated;

        Expression translatedExpression = translateExactSum(expression, translationMap);
        if (translatedExpression == expression) return this;
        Expression comparison = asWrittenComparison(translatedExpression);
        if (comparison != null) return translationMap.postTranslationHandler(this, comparison);
        Expression result = new GreaterThanZeroImpl(comments(), source(), predefined, translatedExpression, allowEquals);
        return translationMap.postTranslationHandler(this, result);
    }

    /**
     * ⛔ #252: {@code i + -k} in here is exact, and equal to Java's evaluated {@code i - k}, which wraps. A translation of
     * the latter, say to {@code j}, must not touch the former: {@code i >= k} is not {@code j >= 0}. So the operands are
     * translated, not the sum and its negations. Only for integral arithmetic.
     */
    private static Expression translateExactSum(Expression e, TranslationMap translationMap) {
        if (e.parameterizedType().isMathematicallyInteger()) {
            if (e instanceof Sum sum) {
                Expression lhs = translateExactSum(sum.lhs(), translationMap);
                Expression rhs = translateExactSum(sum.rhs(), translationMap);
                if (lhs == sum.lhs() && rhs == sum.rhs()) return sum;
                return new SumImpl(sum.comments(), sum.source(), sum.operator(), sum.precedence(), lhs, rhs,
                        sum.parameterizedType());
            }
            if (e instanceof Negation negation) {
                Expression operand = translateExactSum(negation.expression(), translationMap);
                if (operand == negation.expression()) return negation;
                if (operand instanceof Negation twice) return twice.expression();
                return new NegationImpl(negation.comments(), negation.source(), negation.operator(),
                        negation.precedence(), operand);
            }
        }
        return e.translate(translationMap);
    }

    /** One operand of the comparison, without its sign: before and after translation. */
    private record Operand(Expression original, Expression translated, boolean negated) {
    }

    private static void operands(Expression original, Expression translated, List<Operand> result) {
        if (original instanceof Sum so && translated instanceof Sum st) {
            operands(so.lhs(), st.lhs(), result);
            operands(so.rhs(), st.rhs(), result);
        } else if (original instanceof Negation no) {
            // NegationImpl.translate cancels a double negation: -j with j := -i has become i, the operand is -i
            Expression operand = translated instanceof Negation nt ? nt.expression()
                    : new NegationImpl(no.operator(), no.precedence(), translated);
            result.add(new Operand(no.expression(), operand, true));
        } else {
            result.add(new Operand(original, translated, false));
        }
    }

    /**
     * ⛔ #252: the sum in here is exact, so its operands must be plain values. A translation can put arithmetic in the
     * place of one: {@code j >= 0} with {@code j := now - deadline}. Left in the sum, the wrapping subtraction would be
     * taken apart as an exact one, and become {@code now >= deadline}. Go back to the comparison with two sides, which
     * EvalBinaryOperator leaves as it is.
     *
     * @return null when the translated operands are still plain values
     */
    private Expression asWrittenComparison(Expression translatedExpression) {
        List<Operand> operands = new ArrayList<>();
        operands(expression, translatedExpression, operands);
        boolean arithmetic = false;
        double constant = 0;
        Expression positive = null;
        Expression negative = null;
        for (Operand o : operands) {
            if (o.original instanceof Numeric n && !o.negated) {
                constant += n.doubleValue();
                continue;
            }
            if (!o.translated.parameterizedType().isMathematicallyInteger()) return null;
            arithmetic |= o.translated != o.original && (WrappingArithmetic.wraps(predefined, o.translated)
                                                         || WrappingArithmetic.isIntMinValue(o.translated)
                                                         || WrappingArithmetic.inexact(o.translated));
            if (o.negated) {
                if (negative != null) return null;
                negative = o.translated;
            } else {
                if (positive != null) return null;
                positive = o.translated;
            }
        }
        if (!arithmetic) return null;
        MethodInfo greater = allowEquals ? predefined.greaterEqualsOperatorInt() : predefined.greaterOperatorInt();
        if (positive != null && negative != null) {
            if (constant == 0) return comparison(positive, greater, negative);
            // p > n is kept as -1 + p - n >= 0
            if (constant == -1 && allowEquals) return comparison(positive, predefined.greaterOperatorInt(), negative);
            return null;
        }
        if (positive != null) return comparison(positive, greater, bound(-constant));
        MethodInfo less = allowEquals ? predefined.lessEqualsOperatorInt() : predefined.lessOperatorInt();
        return comparison(negative, less, bound(constant));
    }

    private Expression bound(double d) {
        if (!IntUtil.isMathematicalInteger(d)) return new DoubleConstantImpl(predefined, d);
        boolean isInt = d >= Integer.MIN_VALUE && d <= Integer.MAX_VALUE;
        return isInt ? new IntConstantImpl(predefined, (int) d) : new LongConstantImpl(predefined, (long) d);
    }

    private Expression comparison(Expression lhs, MethodInfo operator, Expression rhs) {
        return new BinaryOperatorImpl.Builder().setLhs(lhs).setOperator(operator).setRhs(rhs)
                .setPrecedence(PrecedenceEnum.RELATIONAL)
                .setParameterizedType(predefined.booleanParameterizedType())
                .addComments(comments()).setSource(source())
                .build();
    }

    @Override
    public void visit(Predicate<Element> predicate) {
        if (predicate.test(this)) {
            expression.visit(predicate);
        }
    }

    @Override
    public void visit(Visitor visitor) {
        if (visitor.beforeExpression(this)) {
            expression.visit(visitor);
        }
        visitor.afterExpression(this);
    }

    @Override
    public OutputBuilder print(Qualification qualification) {
        Symbol gt = SymbolEnum.binaryOperator(allowEquals ? ">=" : ">");
        Symbol lt = SymbolEnum.binaryOperator(allowEquals ? "<=" : "<");
        if (expression instanceof Sum sum) {
            OutputBuilder strict = printStrictComparisonOfTwo(qualification, sum);
            if (strict != null) return strict;
            if (sum.lhs() instanceof Numeric ln) {
                if (ln.doubleValue() < 0) {
                    // -1 -a >= 0 will be written as a <= -1
                    if (sum.rhs() instanceof Negation neg) {
                        return new OutputBuilderImpl().add(outputInParenthesis(qualification, precedence(), neg.expression()))
                                .add(lt).add(sum.lhs().print(qualification));
                    }
                    // -1 + a >= 0 will be written as a >= 1
                    Text negNumber = new TextImpl(formatBound(-ln.doubleValue(), ln));
                    return new OutputBuilderImpl().add(outputInParenthesis(qualification, precedence(), sum.rhs()))
                            .add(gt).add(negNumber);
                } else if (sum.rhs() instanceof Negation neg) {
                    // 1 + -a >= 0 will be written as a <= 1
                    return new OutputBuilderImpl().add(outputInParenthesis(qualification, precedence(), neg.expression()))
                            .add(lt).add(sum.lhs().print(qualification));
                } else if (sum.rhs().parameterizedType().isMathematicallyInteger()) {
                    // 3 + a >= 0 will be written as a >= -3: as Java, the sum wraps (a = MAX_VALUE)
                    return new OutputBuilderImpl().add(outputInParenthesis(qualification, precedence(), sum.rhs()))
                            .add(gt).add(new TextImpl(formatBound(-ln.doubleValue(), ln)));
                }
            }
            // according to sorting, the rhs cannot be numeric

            // -x + a >= 0 will be written as a >= x
            if (sum.lhs() instanceof Negation neg && !(sum.rhs() instanceof Negation)) {
                return new OutputBuilderImpl().add(outputInParenthesis(qualification, precedence(), sum.rhs()))
                        .add(gt).add(outputInParenthesis(qualification, precedence(), neg.expression()));
            }
            // a + -x >= 0 will be written as a >= x
            if (sum.rhs() instanceof Negation neg && !(sum.lhs() instanceof Negation)) {
                return new OutputBuilderImpl().add(outputInParenthesis(qualification, precedence(), sum.lhs()))
                        .add(gt).add(outputInParenthesis(qualification, precedence(), neg.expression()));
            }
        } else if (expression instanceof Negation neg) {
            return new OutputBuilderImpl().add(outputInParenthesis(qualification, precedence(), neg.expression()))
                    .add(lt).add(new TextImpl("0"));
        }
        return new OutputBuilderImpl().add(outputInParenthesis(qualification, precedence(), expression))
                .add(gt).add(new TextImpl("0"));
    }

    /*
     -1 + p + -n >= 0 is how p > n is kept for integral operands. The sum is exact: printed as Java, -1-n+p wraps
     (n = MIN_VALUE, p = 1), so it must be written as p > n.
     */
    private OutputBuilder printStrictComparisonOfTwo(Qualification qualification, Sum sum) {
        if (!allowEquals) return null;
        List<Operand> operands = new ArrayList<>();
        operands(sum, sum, operands);
        if (operands.size() != 3) return null;
        Expression positive = null;
        Expression negative = null;
        boolean minusOne = false;
        for (Operand o : operands) {
            if (o.original instanceof Numeric n && !o.negated) {
                if (n.doubleValue() != -1) return null;
                minusOne = true;
            } else if (!o.original.parameterizedType().isMathematicallyInteger()) {
                return null;
            } else if (o.negated) {
                negative = o.original;
            } else {
                positive = o.original;
            }
        }
        if (!minusOne || positive == null || negative == null) return null;
        return new OutputBuilderImpl().add(outputInParenthesis(qualification, precedence(), positive))
                .add(SymbolEnum.binaryOperator(">"))
                .add(outputInParenthesis(qualification, precedence(), negative));
    }

    // an integral bound outside the int range is no Java literal without its L
    private static String formatBound(double bound, Numeric numeric) {
        boolean needsLong = IntUtil.isMathematicalInteger(bound)
                            && (bound > Integer.MAX_VALUE || bound < Integer.MIN_VALUE);
        if (needsLong && WrappingArithmetic.inexact(numeric)) return Double.toString(bound);
        return DoubleConstantImpl.formatNumber(bound, numeric.getClass()) + (needsLong ? "L" : "");
    }

    @Override
    public Stream<Variable> variables(DescendMode descendMode) {
        return expression.variables(descendMode);
    }

    @Override
    public Stream<Element.TypeReference> typesReferenced(Predicate<Element> predicate) {
        if (reject(predicate)) return Stream.of();
        return expression.typesReferenced(predicate);
    }

    @Override
    public Expression rewire(InfoMapView infoMap) {
        return new GreaterThanZeroImpl(rewireComments(infoMap), rewireSource(infoMap), predefined, expression.rewire(infoMap), allowEquals);
    }
}
