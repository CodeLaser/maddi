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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.expression.BinaryOperator;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.GreaterThanZero;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.info.MethodInfo;

/**
 * Java's int arithmetic wraps; the comparison normal form reads its sums as exact (#252). A comparison over source
 * arithmetic keeps its operator; one over plain operands is normalised as before.
 */
public class TestWrappingComparison extends CommonTest {

    private BinaryOperator op(Expression lhs, MethodInfo operator, Expression rhs) {
        return r.newBinaryOperatorBuilder().setLhs(lhs).setRhs(rhs).setOperator(operator)
                .setPrecedence(r.precedenceOfBinaryOperator(operator))
                .setParameterizedType(operator == r.plusOperatorInt() || operator == r.minusOperatorInt()
                                      || operator == r.multiplyOperatorInt()
                        ? r.intParameterizedType() : r.booleanParameterizedType())
                .build();
    }

    private Expression eval(BinaryOperator bo) {
        return r.binaryOperator(bo.lhs(), bo.rhs(), bo);
    }

    @DisplayName("now - deadline >= 0 is not now >= deadline: the subtraction may wrap")
    @Test
    public void wrapSafeIdiom() {
        Expression difference = eval(op(i, r.minusOperatorInt(), k)); // i - k, evaluated: i + -k
        Expression comparison = eval(op(difference, r.greaterEqualsOperatorInt(), r.intZero()));
        BinaryOperator kept = assertInstanceOf(BinaryOperator.class, comparison, comparison::toString);
        assertEquals(r.greaterEqualsOperatorInt(), kept.operator());
        assertEquals(difference, kept.lhs());
    }

    @DisplayName("a sum, a product or a negation on either side keeps the comparison as written")
    @Test
    public void arithmeticOnEitherSide() {
        Expression sum = eval(op(i, r.plusOperatorInt(), r.intOne()));
        assertInstanceOf(BinaryOperator.class, eval(op(sum, r.greaterOperatorInt(), r.intZero())));
        assertInstanceOf(BinaryOperator.class, eval(op(j, r.lessOperatorInt(), sum)));
        Expression product = r.product(r.newInt(2), i);
        assertInstanceOf(BinaryOperator.class, eval(op(product, r.greaterOperatorInt(), r.intZero())));
        Expression negated = r.negate(i);
        assertInstanceOf(BinaryOperator.class, eval(op(negated, r.lessEqualsOperatorInt(), k)));
    }

    @DisplayName("plain operands are normalised as before")
    @Test
    public void plainOperands() {
        Expression ge = eval(op(i, r.greaterEqualsOperatorInt(), k));
        assertInstanceOf(GreaterThanZero.class, ge);
        assertEquals("i>=k", ge.toString());
        Expression gt = eval(op(i, r.greaterOperatorInt(), r.intZero()));
        assertInstanceOf(GreaterThanZero.class, gt);
        assertEquals("i>=1", gt.toString());
    }

    private Expression compare(Expression lhs, MethodInfo operator, Expression rhs) {
        return r.sortAndSimplify(true, op(lhs, operator, rhs));
    }

    private Expression difference(Expression lhs, Expression rhs) {
        return eval(op(lhs, r.minusOperatorInt(), rhs));
    }

    /** What a standardiser does: put the variable's value in its place, and simplify. */
    private String substitute(Expression in, VariableExpression variable, Expression by) {
        Expression translated = in.translate(r.newTranslationMapBuilder().put(variable, by).build());
        Expression simplified = r.sortAndSimplify(true, translated);
        assertEquals(simplified, r.sortAndSimplify(true, simplified), "stable");
        return simplified.toString();
    }

    @DisplayName("arithmetic substituted into a normal form does not become exact")
    @Test
    public void substitution() {
        MethodInfo ge = r.greaterEqualsOperatorInt();
        MethodInfo gt = r.greaterOperatorInt();
        Expression iMinusK = difference(i, k);
        assertEquals(compare(iMinusK, ge, r.intZero()).toString(),
                substitute(compare(j, ge, r.intZero()), j, iMinusK));
        assertEquals("i-k>=0", substitute(compare(j, ge, r.intZero()), j, iMinusK));
        // the unevaluated subtraction, as it stands in the source
        assertEquals("i-k>=0", substitute(compare(j, ge, r.intZero()), j, op(i, r.minusOperatorInt(), k)));
        assertEquals("-1+i>=1", substitute(compare(j, gt, r.intZero()), j, difference(i, r.intOne())));
        assertEquals("i-k<4", substitute(compare(j, r.lessEqualsOperatorInt(), r.newInt(3)), j, iMinusK));
        Expression iPlus1 = eval(op(i, r.plusOperatorInt(), r.intOne()));
        // false at i = MAX_VALUE
        assertEquals("1+i>=i", substitute(compare(j, ge, i), j, iPlus1));
        assertEquals("1+i>i", substitute(compare(j, gt, i), j, iPlus1));
        assertEquals("i>=1+i", substitute(compare(i, ge, j), j, iPlus1));
        // -i is MIN_VALUE at MIN_VALUE, also where the two signs meet
        assertEquals("-i>=0", substitute(compare(j, ge, r.intZero()), j, r.negate(i)));
        assertEquals("k>=-i", substitute(compare(k, ge, j), j, r.negate(i)));
    }

    @DisplayName("plain values substituted into a normal form stay in it")
    @Test
    public void substitutionOfPlainValues() {
        MethodInfo ge = r.greaterEqualsOperatorInt();
        assertEquals("i>=k", substitute(compare(j, ge, k), j, i));
        assertEquals("k<4", substitute(compare(j, ge, k), j, r.newInt(3)));
        assertEquals("true", substitute(compare(j, ge, r.intZero()), j, r.newInt(3)));
        assertEquals("k<-2147483647", substitute(compare(j, ge, k), j, r.newInt(Integer.MIN_VALUE)));
        assertEquals("k>=-2147483648", substitute(compare(k, ge, j), j, r.newInt(Integer.MIN_VALUE)));
    }

    @DisplayName("parentheses do not hide the arithmetic")
    @Test
    public void parentheses() {
        Expression enclosed = r.newEnclosedExpressionBuilder().setExpression(difference(i, k)).build();
        Expression comparison = compare(enclosed, r.greaterEqualsOperatorInt(), r.intZero());
        assertInstanceOf(BinaryOperator.class, comparison, comparison::toString);
        assertEquals("(i-k)>=0", comparison.toString());
    }

    @DisplayName("the bounds of int: the shift from <= to < does not overflow")
    @Test
    public void intBounds() {
        Expression max = r.newInt(Integer.MAX_VALUE);
        Expression min = r.newInt(Integer.MIN_VALUE);
        Expression leMax = compare(i, r.lessEqualsOperatorInt(), max);
        assertEquals("i<2147483648L", leMax.toString());
        Expression iGe0 = compare(i, r.greaterEqualsOperatorInt(), r.intZero());
        assertEquals("i>=0&&i<2147483648L", r.and(leMax, iGe0).toString());
        assertEquals("i>=2147483648L", compare(i, r.greaterOperatorInt(), max).toString());
        assertEquals("i>=2147483648L", r.negate(leMax).toString());
        Expression geMin = compare(i, r.greaterEqualsOperatorInt(), min);
        assertEquals("i>=-2147483648", geMin.toString());
        assertEquals("i<-2147483648", r.negate(geMin).toString());
        assertEquals(geMin, r.negate(r.negate(geMin)));
        assertEquals("i>=-2147483647", compare(i, r.greaterOperatorInt(), min).toString());
        // i > MAX-1 holds MIN_VALUE as its constant after the shift by one
        Expression gtMax = r.greater(i, max, false);
        assertEquals(leMax, r.negate(gtMax));
    }

    @DisplayName("long bounds are not squeezed into an int, nor rounded by a double")
    @Test
    public void longBounds() {
        VariableExpression v = r.newVariableExpression(createVariable("v", r.longParameterizedType()));
        assertEquals("v>=3000000001L", compare(v, r.greaterOperatorInt(), r.newLong(3_000_000_000L)).toString());
        assertEquals("v<3000000001L", compare(v, r.lessEqualsOperatorInt(), r.newLong(3_000_000_000L)).toString());
        long large = (1L << 53) + 1;
        Expression kept = compare(v, r.greaterEqualsOperatorInt(), r.newLong(large));
        assertInstanceOf(BinaryOperator.class, kept, kept::toString);
        assertEquals("v>=9007199254740993L", kept.toString());
        assertEquals("v<=" + Long.MAX_VALUE + "L",
                compare(v, r.lessEqualsOperatorInt(), r.newLong(Long.MAX_VALUE)).toString());
        assertEquals("true", compare(r.newLong(large), r.greaterOperatorInt(), r.newLong(large - 1)).toString());
    }

    @DisplayName("a strict comparison of two variables prints as one: -1-i+k wraps in Java")
    @Test
    public void strictComparisonOfTwo() {
        Expression lt = compare(i, r.lessOperatorInt(), k);
        assertInstanceOf(GreaterThanZero.class, lt);
        assertEquals("k>i", lt.toString());
        assertEquals("i>k", compare(i, r.greaterOperatorInt(), k).toString());
        assertEquals("k>i", r.negate(compare(i, r.greaterEqualsOperatorInt(), k)).toString());
        assertEquals(lt, r.negate(r.negate(lt)));
        // likewise 3+i, at MAX_VALUE
        assertEquals("i>=-3", compare(i, r.greaterEqualsOperatorInt(), r.newInt(-3)).toString());
    }

    @DisplayName("the negation of a kept comparison is the opposite comparison")
    @Test
    public void negationOfKept() {
        Expression iMinus1 = difference(i, r.intOne());
        Expression lt = compare(iMinus1, r.lessOperatorInt(), r.intZero());
        Expression ge = compare(iMinus1, r.greaterEqualsOperatorInt(), r.intZero());
        assertEquals("-1+i<0", lt.toString());
        assertEquals("-1+i>=0", r.negate(lt).toString());
        assertEquals(ge, r.negate(lt));
        assertEquals(lt, r.negate(ge));
        assertEquals("false", r.and(lt, ge).toString());
        assertEquals("false", r.and(ge, lt).toString());
        assertEquals("true", r.or(lt, ge).toString());
        assertEquals("true", r.or(ge, lt).toString());
        // two values
        Expression gtK = compare(iMinus1, r.greaterOperatorInt(), k);
        assertEquals("k>=-1+i", r.negate(gtK).toString());
        assertEquals(gtK, r.negate(r.negate(gtK)));
        assertEquals("false", r.and(gtK, r.negate(gtK)).toString());
        assertEquals("true", r.or(gtK, r.negate(gtK)).toString());
        // a constant the normal form cannot hold
        VariableExpression v = r.newVariableExpression(createVariable("v", r.longParameterizedType()));
        Expression leMax = compare(v, r.lessEqualsOperatorInt(), r.newLong(Long.MAX_VALUE));
        assertEquals("v>" + Long.MAX_VALUE + "L", r.negate(leMax).toString());
    }

    @DisplayName("the substituted guards of an if and its else stay opposite")
    @Test
    public void oppositeGuardsAfterSubstitution() {
        Expression iMinus1 = difference(i, r.intOne());
        var map = r.newTranslationMapBuilder().put(j, iMinus1).build();
        Expression lt = r.sortAndSimplify(true, compare(j, r.lessOperatorInt(), r.intZero()).translate(map));
        Expression ge = r.sortAndSimplify(true, compare(j, r.greaterEqualsOperatorInt(), r.intZero()).translate(map));
        assertEquals(ge, r.negate(lt));
        assertEquals("false", r.and(lt, ge).toString());
        assertEquals("true", r.or(lt, ge).toString());
    }

    @DisplayName("with a double on one side, !(a<b) is not a>=b: NaN")
    @Test
    public void negationWithDouble() {
        VariableExpression d = r.newVariableExpression(createVariable("d", r.doubleParameterizedType()));
        Expression gt = compare(difference(i, r.intOne()), r.greaterOperatorInt(), d);
        assertEquals("-1+i>d", gt.toString());
        assertEquals("!(-1+i>d)", r.negate(gt).toString());
    }

    @DisplayName("a kept comparison has one direction")
    @Test
    public void directionOfKept() {
        Expression iMinus1 = difference(i, r.intOne());
        assertEquals(compare(iMinus1, r.greaterOperatorInt(), k), compare(k, r.lessOperatorInt(), iMinus1));
        assertEquals("-1+i>k", compare(k, r.lessOperatorInt(), iMinus1).toString());
        assertEquals("k>=-1+i", compare(iMinus1, r.lessEqualsOperatorInt(), k).toString());
        // a constant stays on the right
        assertEquals("-1+i<3", compare(r.newInt(3), r.greaterOperatorInt(), iMinus1).toString());
        assertEquals("-1+i>=3", compare(r.newInt(3), r.lessEqualsOperatorInt(), iMinus1).toString());
        assertEquals("-1+i<3", compare(iMinus1, r.lessOperatorInt(), r.newInt(3)).toString());
    }

    private String replace(Expression in, Expression what, Expression by) {
        return r.sortAndSimplify(true, in.translate(r.newTranslationMapBuilder().put(what, by).build())).toString();
    }

    @DisplayName("a value for i-k does not replace the exact difference inside i>=k")
    @Test
    public void replacingADifference() {
        MethodInfo ge = r.greaterEqualsOperatorInt();
        Expression iMinusK = difference(i, k);
        assertEquals("i>=k", replace(compare(i, ge, k), iMinusK, j));
        assertEquals("i>k", replace(compare(i, r.greaterOperatorInt(), k), iMinusK, j));
        // nor one for -k, which is MIN_VALUE at MIN_VALUE
        assertEquals("i>=k", replace(compare(i, ge, k), r.negate(k), j));
        assertEquals("k<0", replace(compare(k, r.lessOperatorInt(), r.intZero()), r.negate(k), j));
        // where the program computes it, it does
        assertEquals("j>=0", replace(compare(iMinusK, ge, r.intZero()), iMinusK, j));
        // the operands are translated
        assertEquals("j>=k", replace(compare(i, ge, k), i, j));
    }

    @DisplayName("the bound of a kept comparison is shifted as in the normal form")
    @Test
    public void boundOfKept() {
        MethodInfo gt = r.greaterOperatorInt();
        MethodInfo le = r.lessEqualsOperatorInt();
        Expression iMinus1 = difference(i, r.intOne());
        var map = r.newTranslationMapBuilder().put(j, iMinus1).build();
        for (int c : new int[]{-3, -1, 0, 1, 2, Integer.MAX_VALUE - 1, Integer.MAX_VALUE}) {
            for (MethodInfo operator : List.of(gt, le, r.greaterEqualsOperatorInt(), r.lessOperatorInt())) {
                Expression source = compare(iMinus1, operator, r.newInt(c));
                Expression substituted = r.sortAndSimplify(true, compare(j, operator, r.newInt(c)).translate(map));
                assertEquals(source, substituted, () -> operator.name() + " " + c);
            }
            Expression above = compare(iMinus1, gt, r.newInt(c));
            Expression notAbove = compare(iMinus1, le, r.newInt(c));
            assertEquals(notAbove, r.negate(above));
            assertEquals("false", r.and(above, notAbove).toString());
            assertEquals("true", r.or(above, notAbove).toString());
        }
        assertEquals("-1+i>=1", compare(iMinus1, gt, r.intZero()).toString());
        assertEquals("-1+i<3", compare(iMinus1, le, r.newInt(2)).toString());
        assertEquals("-1+i>=2147483648L", compare(iMinus1, gt, r.newInt(Integer.MAX_VALUE)).toString());
    }

    @DisplayName("long bounds shift exactly, up to Long.MAX_VALUE; a double operand's bound does not shift")
    @Test
    public void boundOfKeptLongAndDouble() {
        MethodInfo gt = r.greaterOperatorInt();
        VariableExpression v = r.newVariableExpression(createVariable("v", r.longParameterizedType()));
        long large = (1L << 53) + 1;
        assertEquals("v>=" + (large + 1) + "L", compare(v, gt, r.newLong(large)).toString());
        assertEquals("v>" + Long.MAX_VALUE + "L", compare(v, gt, r.newLong(Long.MAX_VALUE)).toString());
        Expression iMinus1 = difference(i, r.intOne());
        assertEquals(compare(iMinus1, gt, r.intOne()), compare(iMinus1, gt, r.newLong(1)));
        assertEquals("-1+i>0.5", compare(iMinus1, gt, r.newDouble(0.5)).toString());
    }
}
