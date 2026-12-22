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

import java.util.Objects;

import io.codelaser.maddi.cst.api.expression.*;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.impl.expression.util.WrappingArithmetic;
import io.codelaser.maddi.util.IntUtil;

public class EvalConstant {
    private final Runtime runtime;

    public EvalConstant(Runtime runtime) {
        this.runtime = runtime;
    }

    public Expression equalsExpression(ConstantExpression<?> l, ConstantExpression<?> r) {
        if (l instanceof NullConstant || r instanceof NullConstant)
            throw new UnsupportedOperationException("Not for me");

        if (l instanceof StringConstant ls && r instanceof StringConstant rs) {
            return runtime.newBoolean(ls.constant().equals(rs.constant()));
        }
        if (l instanceof BooleanConstant lb && r instanceof BooleanConstant lr) {
            return runtime.newBoolean(Objects.equals(lb.constant(), lr.constant()));
        }
        if (l instanceof CharConstant lc && r instanceof CharConstant rc) {
            return runtime.newBoolean(Objects.equals(lc.constant(), rc.constant()));
        }
        if (l instanceof CharConstant lc && r instanceof Numeric rc
            && IntUtil.isMathematicalInteger(rc.doubleValue())) {
            return runtime.newBoolean(lc.constant() == (int) rc.doubleValue());
        }
        if (l instanceof Numeric lc && IntUtil.isMathematicalInteger(lc.doubleValue()) && r instanceof CharConstant rc) {
            return runtime.newBoolean((int) lc.doubleValue() == rc.constant());
        }
        if (l instanceof Numeric ln && r instanceof Numeric rn) {
            // by value, whatever their types: 0L == 0, 1 == 1.0; and NaN is not equal to itself
            Long l1 = WrappingArithmetic.integralConstant(ln);
            Long l2 = WrappingArithmetic.integralConstant(rn);
            return runtime.newBoolean(l1 != null && l2 != null ? l1.longValue() == l2.longValue()
                    : ln.doubleValue() == rn.doubleValue());
        }
        throw new UnsupportedOperationException("l = " + l + ", r = " + r);
    }
}
