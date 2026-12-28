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

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.impl.analysis.PropertyImpl;
import io.codelaser.maddi.cst.impl.analysis.ValueImpl;

/**
 * Two calls of a modifying method are equal expressions, but need not have the same value (CodeLaser/maddi#285). Every
 * reduction is tried with {@code next()}, known to be modifying, and with {@code size()}, not analysed.
 */
public class TestModifyingCall extends CommonTest {

    private final TypeInfo X = r.newTypeInfo(r.newCompilationUnitBuilder().setPackageName("a.b").build(), "X");
    private final Expression next = call("next", r.intParameterizedType(), true);
    private final Expression size = call("size", r.intParameterizedType(), null);
    private final Expression add = call("add", r.booleanParameterizedType(), true);
    private final Expression has = call("has", r.booleanParameterizedType(), null);

    private Expression call(String name, ParameterizedType type, Boolean modifying) {
        MethodInfo methodInfo = r.newMethod(X, name, r.methodTypeMethod());
        methodInfo.builder().setReturnType(type).commitParameters();
        if (modifying != null) {
            methodInfo.analysis().set(PropertyImpl.NON_MODIFYING_METHOD, ValueImpl.BoolImpl.from(!modifying));
        }
        return r.newMethodCallBuilder()
                .setObject(r.newVariableExpression(createVariable("o", X.asSimpleParameterizedType())))
                .setMethodInfo(methodInfo).setParameterExpressions(List.of()).setConcreteReturnType(type).build();
    }

    private Expression more(Expression e, int bound) {
        return r.greater(e, r.newInt(bound), false);
    }

    private Expression less(Expression e, int bound) {
        return r.less(e, r.newInt(bound), false);
    }

    private Expression is(int value, Expression e) {
        return r.equals(r.newInt(value), e);
    }

    @DisplayName("conjunctions")
    @Test
    public void and() {
        assertEquals("false", r.and(more(size, 4), less(size, 2)).toString());
        assertEquals("o.next()>=5&&o.next()<2", r.and(more(next, 4), less(next, 2)).toString());
        assertEquals("o.size()>=5", r.and(more(size, 4), more(size, 2)).toString());
        assertEquals("o.next()>=5&&o.next()>=3", r.and(more(next, 4), more(next, 2)).toString());

        assertEquals("false", r.and(is(3, size), is(4, size)).toString());
        assertEquals("3==o.next()&&4==o.next()", r.and(is(3, next), is(4, next)).toString());
        assertEquals("4==o.size()", r.and(r.negate(is(3, size)), is(4, size)).toString());
        assertEquals("3!=o.next()&&4==o.next()", r.and(r.negate(is(3, next)), is(4, next)).toString());

        assertEquals("o.has()", r.and(has, has).toString());
        assertEquals("o.add()&&o.add()", r.and(add, add).toString());
        assertEquals("false", r.and(has, r.negate(has)).toString());
        assertEquals("o.add()&&!o.add()", r.and(add, r.negate(add)).toString());

        assertEquals("o.has()&&a", r.and(has, r.or(r.negate(has), a)).toString());
        assertEquals("o.add()&&(!o.add()||a)", r.and(add, r.or(r.negate(add), a)).toString());
        // a has one value, whatever else is in the disjunction
        assertEquals("a&&o.add()", r.and(a, r.or(r.negate(a), add)).toString());
    }

    @DisplayName("disjunctions")
    @Test
    public void or() {
        assertEquals("true", r.or(more(size, 2), less(size, 4)).toString());
        assertEquals("o.next()>=3||o.next()<4", r.or(more(next, 2), less(next, 4)).toString());
        assertEquals("o.has()", r.or(has, has).toString());
        assertEquals("o.add()||o.add()", r.or(add, add).toString());
        assertEquals("true", r.or(has, r.negate(has)).toString());
        assertEquals("o.add()||!o.add()", r.or(add, r.negate(add)).toString());
        assertEquals("a", r.or(r.and(a, has), r.and(a, r.negate(has))).toString());
        assertEquals("a&&o.add()||a&&!o.add()", r.or(r.and(a, add), r.and(a, r.negate(add))).toString());
        assertEquals("o.has()", r.or(has, r.and(has, a)).toString());
        assertEquals("o.add()||o.add()&&a", r.or(add, r.and(add, a)).toString());
    }

    @DisplayName("sums and comparisons")
    @Test
    public void arithmetic() {
        assertEquals("0", r.sum(size, r.negate(size)).toString());
        assertEquals("o.next()-o.next()", r.sum(next, r.negate(next)).toString());
        assertEquals("2*o.size()", r.sum(size, size).toString());
        assertEquals("o.next()+o.next()", r.sum(next, next).toString());
        assertEquals("i+2*o.size()", r.sum(size, r.sum(i, size)).toString());
        assertFalse(r.sum(next, r.sum(i, next)).toString().contains("2*"));
        assertEquals("true", r.equals(size, size).toString());
        assertEquals("o.next()==o.next()", r.equals(next, next).toString());
        assertEquals("false", r.greater(size, size, false).toString());
        assertNotEquals("false", r.greater(next, next, false).toString());
        assertEquals("true", r.greater(size, size, true).toString());
        assertNotEquals("true", r.greater(next, next, true).toString());
    }

    @DisplayName("an assignment gives another value the second time")
    @Test
    public void assignment() {
        Expression plus = r.newAssignmentBuilder().setTarget(i).setValue(r.intOne())
                .setAssignmentOperator(r.assignPlusOperatorInt()).setAssignmentOperatorIsPlus(true)
                .setPrefixPrimitiveOperator(false).build();
        assertNotEquals("false", r.and(more(plus, 4), less(plus, 2)).toString());
        assertNotEquals("true", r.equals(plus, plus).toString());
    }

    @DisplayName("the conditional operator")
    @Test
    public void inlineConditional() {
        assertEquals("o.has()?i:k", conditional(has, conditional(has, i, j), k).toString());
        assertEquals("o.add()?o.add()?i:j:k", conditional(add, conditional(add, i, j), k).toString());
        assertEquals("j", conditional(r.equals(size, j), size, j).toString());
        assertNotEquals("j", conditional(r.equals(next, j), next, j).toString());
    }

    private Expression conditional(Expression condition, Expression ifTrue, Expression ifFalse) {
        return new io.codelaser.maddi.cst.impl.expression.eval.EvalInlineConditional(r)
                .eval(condition, ifTrue, ifFalse, null, false);
    }
}
