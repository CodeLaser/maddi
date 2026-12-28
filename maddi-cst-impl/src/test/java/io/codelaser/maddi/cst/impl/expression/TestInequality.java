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
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.expression.DoubleConstant;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.GreaterThanZero;
import io.codelaser.maddi.cst.api.expression.IntConstant;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.impl.analysis.PropertyImpl;
import io.codelaser.maddi.cst.impl.analysis.ValueImpl;
import io.codelaser.maddi.cst.impl.expression.util.Interval;
import io.codelaser.maddi.util.IntUtil;

public class TestInequality extends CommonTest {

    @DisplayName("basics")
    @Test
    public void test1() {
        IntConstant one = r.newInt(1 );
        assertTrue(one.parameterizedType().isMathematicallyInteger());
        assertTrue(IntUtil.isMathematicalInteger(one.constant()));

        Expression kTimesI = multiply(k, i);
        Expression kTimesILtOne = r.less(kTimesI, one, true);
        assertEquals("k*i<2", kTimesILtOne.toString());
        if(kTimesILtOne instanceof GreaterThanZero gt) {
            assertFalse(gt.allowEquals()); // because 1.0 is an integer, we follow integer conventions
        } else fail();

        Expression and1 = r.and(kTimesILtOne, r.negate(a));
        assertEquals("!a&&k*i<2", and1.toString());
        Expression gt = r.greater(i, n, true);
        assertEquals("i>=n", gt.toString());
        Expression and2 = r.and(and1, gt);
        assertEquals("!a&&k*i<2&&i>=n", and2.toString());
    }

    @DisplayName("compare int to double, 1.0 is mathematically integer")
    @Test
    public void test2() {
        DoubleConstant onePointZero = r.newDouble(1.0);
        assertFalse(onePointZero.parameterizedType().isMathematicallyInteger());
        assertTrue(IntUtil.isMathematicalInteger(onePointZero.constant()));

        Expression lTimesM = multiply(l, m);
        Expression lTimesMLtOne = r.less(lTimesM, onePointZero, true);
        assertEquals("l*m<=1.0", lTimesMLtOne.toString());
        if(lTimesMLtOne instanceof GreaterThanZero gt) {
            assertTrue(gt.allowEquals());
        } else fail();

        Expression and1 = r.and(lTimesMLtOne, r.negate(a));
        assertEquals("!a&&l*m<=1.0", and1.toString());
        Expression gt = r.greater(i, n, true);
        assertEquals("i>=n", gt.toString());
        Expression and2 = r.and(and1, gt);
        assertEquals("!a&&i>=n&&l*m<=1.0", and2.toString());
    }

    private final TypeInfo X = r.newTypeInfo(r.newCompilationUnitBuilder().setPackageName("a.b").build(), "X");

    /** The field at a version: {@code f$0} before an assignment, {@code f$1} after it. */
    private VariableExpression field(String name, int version) {
        FieldInfo fieldInfo = r.newFieldInfo(name, false, r.intParameterizedType(), X);
        return r.newVariableExpression(r.newFieldReference(fieldInfo))
                .withSuffix(new VariableExpressionImpl.VariableFieldSuffix(version, null));
    }

    private Expression less(Expression e, int bound) {
        return r.less(e, r.newInt(bound), false);
    }

    private Expression greater(Expression e, int bound) {
        return r.greater(e, r.newInt(bound), false);
    }

    @DisplayName("two versions of a field are two variables, maddi#284")
    @Test
    public void versionsOfAField() {
        VariableExpression f0 = field("f", 0);
        VariableExpression f1 = field("f", 1);
        assertEquals("this.f$0<4&&this.f$1>=5", r.and(less(f0, 4), greater(f1, 4)).toString());
        // tripped the assertions in Interval.combine
        assertEquals("this.f$0<4&&this.f$1<3", r.and(less(f0, 4), less(f1, 3)).toString());
        assertEquals("false", r.and(less(f0, 4), greater(f0, 4)).toString(), "one version: a contradiction");
        // f$0<4, f$1>=5 and f$0>f$1
        assertEquals("false", r.and(less(f0, 4), greater(f1, 4), r.greater(f0, f1, false)).toString());
    }

    @DisplayName("two bounds on the same side, kept apart by one on another version, maddi#284")
    @Test
    public void redundantBounds() {
        VariableExpression f0 = field("f", 0);
        VariableExpression f1 = field("f", 1);
        // the sort of EvalAnd ignores the version: f$1<3 and f$1<2 are not next to each other
        Expression and = r.and(less(f1, 3), r.greater(f1, f0, true), less(f1, 2), less(f0, 3));
        assertEquals("this.f$1<3&&this.f$0<3&&this.f$1<2&&this.f$1>=this.f$0", and.toString());
    }

    @DisplayName("the overlap of two intervals")
    @Test
    public void intervals() {
        Interval below0 = new Interval(Double.NEGATIVE_INFINITY, true, 0, false);
        Interval atMost0 = new Interval(Double.NEGATIVE_INFINITY, true, 0, true);
        Interval below3 = new Interval(Double.NEGATIVE_INFINITY, true, 3, false);
        Interval from0 = new Interval(0, true, Double.POSITIVE_INFINITY, true);
        assertEquals(below0, below0.combine(below3));
        assertEquals(below0, below3.combine(below0));
        assertEquals(below0, atMost0.combine(below0));
        assertEquals(new Interval(0, true, 3, false), below3.combine(from0));
        assertEquals(new Interval(0, true, 3, false), from0.combine(below3));
        assertTrue(atMost0.combine(from0).isPoint());
        assertNull(below0.combine(from0));
    }

    private Expression call(String name, boolean nonModifying) {
        MethodInfo methodInfo = r.newMethod(X, name, r.methodTypeMethod());
        methodInfo.builder().setReturnType(r.intParameterizedType()).commitParameters();
        methodInfo.analysis().set(PropertyImpl.NON_MODIFYING_METHOD, ValueImpl.BoolImpl.from(nonModifying));
        return r.newMethodCallBuilder()
                .setObject(r.newVariableExpression(createVariable("o", X.asSimpleParameterizedType())))
                .setMethodInfo(methodInfo).setParameterExpressions(List.of())
                .setConcreteReturnType(r.intParameterizedType()).build();
    }

    @DisplayName("only a non-modifying method returns the same value twice, maddi#284")
    @Test
    public void methodCalls() {
        Expression size = call("size", true);
        assertEquals("false", r.and(greater(size, 4), less(i, 1), r.greater(i, size, false)).toString());
        Expression next = call("next", false);
        assertEquals("o.next()>=5&&i<1&&i>o.next()",
                r.and(greater(next, 4), less(i, 1), r.greater(i, next, false)).toString());
    }

}
