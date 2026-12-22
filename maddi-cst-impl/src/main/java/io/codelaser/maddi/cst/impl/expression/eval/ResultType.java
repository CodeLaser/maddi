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

import java.util.List;
import java.util.stream.Stream;

import io.codelaser.maddi.cst.api.expression.*;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.impl.expression.*;
import io.codelaser.maddi.cst.impl.expression.util.WrappingArithmetic;

/**
 * The result of an arithmetic operator keeps the type that the front end gave the operator, by the rules of its language
 * (maddi#269). The evaluation of sums and products only knows its operands: it types {@code byte + byte} as a byte, and
 * returns the int {@code i} for {@code 1.0 * i}. Both change the meaning of what is around it: {@code (byte) (b + c)} loses
 * its cast, {@code 1.0 * i / j} becomes a division of ints.
 */
class ResultType {
    private final Runtime runtime;

    ResultType(Runtime runtime) {
        this.runtime = runtime;
    }

    /** {@code result} is what {@code l operator r} evaluated to, {@code type} is the operator's own. */
    Expression ofArithmetic(Expression result, Expression l, Expression r, ParameterizedType type) {
        if (type.equals(result.parameterizedType())) return result;
        if (isArithmetic(result) && !isTermOf(result, l) && !isTermOf(result, r)) {
            return withType((BinaryOperator) result, type);
        }
        return widen(result, type);
    }

    /**
     * A value of a narrower type, converted to {@code type}: a constant becomes one of that type, anything else gets a
     * cast. Never to a narrower type, which would change the value; and a constant stays an int where there is no other
     * constant for the type, as for the unsigned ones.
     */
    Expression widen(Expression e, ParameterizedType type) {
        ParameterizedType from = e.parameterizedType();
        if (!type.isPrimitiveExcludingVoid() || !type.isNumeric() || !from.isNumeric()) return e;
        ParameterizedType unboxed = runtime.widestTypeUnbox(from, from);
        if (unboxed.equals(type) || !isWider(type, unboxed)) return e;
        if (e instanceof Numeric n) {
            if (type.isDouble()) return runtime.newDouble(n.doubleValue());
            if (type.isFloat()) return runtime.newFloat((float) n.doubleValue());
            Long l = WrappingArithmetic.integralConstant(e);
            return type.isLong() && l != null ? runtime.newLong(l) : e;
        }
        return new CastImpl(List.of(), e.source(), type, e);
    }

    // primitiveTypeOrder has float below long, but long * float is a float
    private boolean isWider(ParameterizedType type, ParameterizedType than) {
        if (type.isDouble()) return true;
        if (type.isFloat()) return than.isMathematicallyInteger();
        return than.isMathematicallyInteger() && runtime.primitiveTypeOrder(type) > runtime.primitiveTypeOrder(than);
    }

    private static boolean isArithmetic(Expression e) {
        return e instanceof Sum || e instanceof Product || e instanceof Divide || e instanceof Remainder;
    }

    // i*j, left over from i*j+0L, is a product of ints still
    private boolean isTermOf(Expression result, Expression operand) {
        return Stream.concat(Stream.of(operand),
                        Stream.concat(runtime.expandTerms(operand, false), runtime.expandFactors(operand)))
                .anyMatch(e -> e == result);
    }

    private static Expression withType(BinaryOperator b, ParameterizedType type) {
        return switch (b) {
            case Sum _ -> new SumImpl(b.comments(), b.source(), b.operator(), b.precedence(), b.lhs(), b.rhs(), type);
            case Product _ -> new ProductImpl(b.comments(), b.source(), b.operator(), b.precedence(), b.lhs(), b.rhs(),
                    type);
            case Divide _ -> new DivideImpl(b.comments(), b.source(), b.operator(), b.precedence(), b.lhs(), b.rhs(),
                    type);
            case Remainder _ -> new RemainderImpl(b.comments(), b.source(), b.operator(), b.precedence(), b.lhs(),
                    b.rhs(), type);
            default -> throw new UnsupportedOperationException(b.getClass().toString());
        };
    }
}
