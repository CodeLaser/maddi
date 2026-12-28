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


import java.util.List;

import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.GreaterThanZero;

public record Interval(double left, boolean leftIncluded, double right, boolean rightIncluded) {

    public Interval {
        assert Double.isFinite(left) || Double.isFinite(right);
        assert left < right || left == right && (leftIncluded || rightIncluded);
        assert Double.isFinite(left) || left == Double.NEGATIVE_INFINITY;
        assert Double.isFinite(right) || right == Double.POSITIVE_INFINITY;
    }

    public boolean isPoint() {
        return left == right;
    }

    public boolean isOpenLeft() {
        return left == Double.NEGATIVE_INFINITY && Double.isFinite(right);
    }

    public boolean isOpenRight() {
        return right == Double.POSITIVE_INFINITY && Double.isFinite(left);
    }

    public boolean isClosed() {
        return Double.isFinite(left) && Double.isFinite(right);
    }

    /**
     * The values in both; null when there are none, as we cannot represent that. The two may bound the same side,
     * {@code f<0 && f<3}: EvalAnd removes such a redundant bound only when the two are next to each other.
     */
    public Interval combine(Interval other) {
        double l = Math.max(left, other.left);
        double r = Math.min(right, other.right);
        boolean lIncluded = (left < l || leftIncluded) && (other.left < l || other.leftIncluded);
        boolean rIncluded = (right > r || rightIncluded) && (other.right > r || other.rightIncluded);
        return l < r || l == r && lIncluded && rIncluded ? new Interval(l, lIncluded, r, rIncluded) : null;
    }

    public static Interval extractInterval(List<Expression> expressions) {
        if (expressions.size() == 1) {
            return extractInterval(expressions.get(0));
        }
        if (expressions.size() == 2) {
            Interval i1 = extractInterval(expressions.get(0));
            Interval i2 = extractInterval(expressions.get(1));
            return i1 == null || i2 == null ? null : i1.combine(i2);
        }
        return null;
    }

    public static Interval extractInterval(Expression expression) {
        GreaterThanZero gt0;
        if ((gt0 = expression.asInstanceOf(GreaterThanZero.class)) != null) {
            Inequality inequality = InequalityHelper.extract(gt0);
            if (inequality instanceof LinearInequalityInOneVariable one) return one.interval();
        }
        return null;
    }
}
