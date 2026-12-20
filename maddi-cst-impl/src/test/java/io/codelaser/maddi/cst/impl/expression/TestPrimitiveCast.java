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

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.expression.Cast;
import io.codelaser.maddi.cst.api.expression.DoubleConstant;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.IntConstant;
import io.codelaser.maddi.cst.api.type.ParameterizedType;

/**
 * maddi#261: a cast to another primitive type is a conversion, and stays, even where the operand's type is
 * assignable to it. {@code (double) a / (double) b} used to become the int division {@code a / b}.
 */
public class TestPrimitiveCast extends CommonTest {

    private Cast cast(ParameterizedType type, Expression e) {
        return r.newCastBuilder().setExpression(e).setParameterizedType(type)
                .setSource(r.newParserSource("-", 0, 0, 1, 1)).build();
    }

    private Expression local(String name, ParameterizedType type) {
        return r.newVariableExpression(r.newLocalVariable(name, type));
    }

    @Test
    public void wideningConversionsStay() {
        Expression a = local("a", r.intParameterizedType());
        Expression b = local("b", r.intParameterizedType());
        ParameterizedType doubleType = r.doubleParameterizedType();

        Expression ratio = r.sortAndSimplify(true, r.divide(cast(doubleType, a), cast(doubleType, b)));
        assertEquals("(double)a/(double)b", ratio.toString());
        assertEquals(doubleType, ratio.parameterizedType());

        Expression asLong = r.sortAndSimplify(true, cast(r.longParameterizedType(), a));
        assertInstanceOf(Cast.class, asLong);
        assertEquals("(long)a", asLong.toString());

        Expression c = local("c", r.charParameterizedType());
        assertEquals("(int)c", r.sortAndSimplify(true, cast(r.intParameterizedType(), c)).toString());
    }

    @Test
    public void castsThatChangeNothingGo() {
        Expression a = local("a", r.intParameterizedType());
        // to its own type
        assertSame(a, r.sortAndSimplify(true, cast(r.intParameterizedType(), a)));
        // a reference cast to a supertype
        Expression s = local("s", r.stringParameterizedType());
        assertSame(s, r.sortAndSimplify(true, cast(r.objectParameterizedType(), s)));
    }

    @Test
    public void constantsFold() {
        ParameterizedType doubleType = r.doubleParameterizedType();
        Expression one = r.sortAndSimplify(true, cast(doubleType, r.intOne()));
        assertInstanceOf(DoubleConstant.class, one);
        assertEquals(1.0, ((DoubleConstant) one).doubleValue());

        Expression ninetySeven = r.sortAndSimplify(true, cast(r.intParameterizedType(), r.newChar('a')));
        assertInstanceOf(IntConstant.class, ninetySeven);
        assertEquals(97, ((IntConstant) ninetySeven).constant());

        Expression two = r.sortAndSimplify(true, cast(r.intParameterizedType(), r.newDouble(2.0)));
        assertEquals(2, ((IntConstant) two).constant());
    }

    @Test
    public void keptCastHoldsTheEvaluatedOperand() {
        Expression a = local("a", r.intParameterizedType());
        // (double) (a + 0): the operand simplifies to a, the cast stays around it
        Expression e = r.sortAndSimplify(true, cast(r.doubleParameterizedType(), r.sum(a, r.intZero())));
        assertEquals("(double)a", e.toString());
    }
}
