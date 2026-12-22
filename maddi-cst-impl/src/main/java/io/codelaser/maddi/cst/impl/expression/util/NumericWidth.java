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

import io.codelaser.maddi.cst.api.expression.*;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Predefined;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.impl.expression.CastImpl;

/**
 * The width that arithmetic is computed in (maddi#273). {@code i + j + n}, for ints i, j and a long n, adds two ints first,
 * and that sum wraps; {@code n + i + j} adds longs only. Terms can be regrouped and reordered within one width, not across.
 * So a narrower sum or product inside a wider one is made a term of its own, by writing out the conversion that the
 * language does implicitly: {@code (long) (i + j) + n}.
 */
public class NumericWidth {
    private NumericWidth() {
    }

    /** 0: not a number; 1: computed as an int, the smaller types too; 2: long; 3: float; 4: double; 5: C#'s decimal. */
    public static int of(ParameterizedType type) {
        if (type == null || !type.isNumeric()) return 0;
        TypeInfo t = type.typeInfo();
        if (t.isDecimal() || t.isDecimalBox()) return 5;
        if (t.isDouble() || t.isBoxedDouble()) return 4;
        if (t.isFloat() || t.isBoxedFloat()) return 3;
        boolean unsignedLong = t.isUnsigned() && "ulong".equals(t.simpleName())
                               || t.isUnsignedBox() && "ULong".equals(t.simpleName());
        return t.isLong() || t.isBoxedLong() || unsignedLong ? 2 : 1;
    }

    public static int of(Expression e) {
        return of(e.parameterizedType());
    }

    /** The type that an operator on these two computes in, when no front end gave it: long and float make a float. */
    public static ParameterizedType common(Predefined predefined, ParameterizedType t1, ParameterizedType t2) {
        int w1 = of(t1);
        int w2 = of(t2);
        if (w1 == w2) return predefined.widestTypeUnbox(t1, t2);
        ParameterizedType wider = w1 > w2 ? t1 : t2;
        return predefined.widestTypeUnbox(wider, wider);
    }

    /**
     * An operand that is a sum or product of a smaller width, in a cast to {@code type}. The negation of a single value is
     * left alone: {@code n - i} is held as {@code n + -i}, computed in the width of {@code n}.
     */
    public static Expression asTerm(Expression operand, ParameterizedType type) {
        Expression e = operand;
        while (e instanceof Negation negation) e = negation.expression();
        if (!(e instanceof Sum || e instanceof Product) || of(operand) >= of(type)) return operand;
        return cast(operand, type);
    }

    public static Expression cast(Expression e, ParameterizedType type) {
        return new CastImpl(List.of(), e.source(), type, e);
    }

    /** {@code (long) i} for an int variable i, say, is i itself, as a term of something at least as wide. */
    public static Expression withoutWidening(Predefined predefined, Expression e) {
        if (e instanceof Cast cast && of(cast.expression()) == 1 && of(cast) > 1
            && !WrappingArithmetic.wraps(predefined, cast.expression())) return cast.expression();
        return e;
    }
}
