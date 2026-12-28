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

import io.codelaser.maddi.cst.api.analysis.Value;
import io.codelaser.maddi.cst.api.expression.Assignment;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.Lambda;
import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.impl.analysis.PropertyImpl;
import io.codelaser.maddi.cst.impl.analysis.ValueImpl;

/**
 * Two equal expressions are the same text; the evaluation takes them to have the same value, and that does not hold for
 * {@code it.next()} or {@code i++}: {@code it.next()>4 && it.next()<2} can be true (CodeLaser/maddi#285).
 */
public final class Repeatable {

    private Repeatable() {
    }

    /**
     * Does evaluating the expression a second time give the same value? Not when it assigns, or calls a method that is
     * known to be modifying. A method that has not been analysed yet gets the benefit of the doubt: otherwise, no
     * condition with a method call in it would be simplified while parsing.
     */
    public static boolean sameValueTwice(Expression expression) {
        boolean[] same = {true};
        expression.visit(e -> {
            if (e instanceof Lambda) return false; // its body is not evaluated here
            if (e instanceof Assignment || e instanceof MethodCall mc && isKnownToModify(mc)) same[0] = false;
            return same[0];
        });
        return same[0];
    }

    /** Equal, and with the same value. The arguments may be null. */
    public static boolean sameValue(Expression e1, Expression e2) {
        return e1 != null && e1.equals(e2) && sameValueTwice(e1);
    }

    private static boolean isKnownToModify(MethodCall methodCall) {
        Value.Bool nonModifying = methodCall.methodInfo().analysis()
                .getOrNull(PropertyImpl.NON_MODIFYING_METHOD, ValueImpl.BoolImpl.class);
        return nonModifying != null && nonModifying.isFalse();
    }
}
