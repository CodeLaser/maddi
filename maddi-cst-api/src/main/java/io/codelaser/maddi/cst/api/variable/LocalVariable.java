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

package io.codelaser.maddi.cst.api.variable;

import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.translate.TranslationMap;
import io.codelaser.maddi.cst.api.type.ParameterizedType;

/**
 * A variable declared inside a method body, initialiser block, for-loop, catch clause,
 * or similar local scope.
 * <p>
 * This interface covers named locals, pattern variables (from {@code instanceof} or
 * {@code switch}), and Java 22 unnamed variables ({@code _}).  Parameters are
 * represented by {@link io.codelaser.maddi.cst.api.info.ParameterInfo} rather than by
 * this interface.
 * <p>
 * A {@code LocalVariable} may carry the value it was initialised with via
 * {@link #assignmentExpression()}; this is set during inspection from the
 * {@link io.codelaser.maddi.cst.api.statement.LocalVariableCreation} statement and
 * may be {@code null} when the value is not known or not relevant.
 */
public interface LocalVariable extends Variable {

    /**
     * Returns {@code true} if this is a Java 22 unnamed variable ({@code _}),
     * which may not be read after its declaration.
     */
    boolean isUnnamed();

    /**
     * Returns the initialisation expression recorded at creation time, {@code EmptyExpression} when absent,
     * or {@code null} if not yet resolved.
     */
    Expression assignmentExpression();

    /**
     * The identity of the declaration: the same object for the declaration and every read of it, through every
     * copy ({@link #withType}, {@link #withName}, {@link #withAssignmentExpression}, translation, rewiring); a
     * different one for another declaration of the same name. {@code equals} compares names only, so two
     * same-named locals of sibling scopes are equal; key on this when the declaration matters, e.g. "is the local
     * this expression reads assigned anywhere in the method?" (CodeLaser/maddi#127). Compare it with
     * {@code equals} or {@code ==}; its hash code is not stable across runs, so do not order by it.
     * By default the variable itself: an implementation that makes no copies needs nothing more.
     */
    default Object declarationId() {
        return this;
    }

    /**
     * How the local holds its value (maddi#239): {@link ParameterInfo.Passing#VALUE}, its own copy, as every Java
     * local; {@link ParameterInfo.Passing#REF}, C#'s {@code ref T x = ref e}, an alias of the location {@code e}, which
     * a write {@code x = v} or {@code x.f = v} changes and {@code x = ref e2} rebinds
     * ({@link io.codelaser.maddi.cst.api.expression.Assignment#isRefReassignment}); {@link ParameterInfo.Passing#IN},
     * {@code ref readonly T x = ref e}, an alias that is only read.
     */
    default ParameterInfo.Passing passing() {
        return ParameterInfo.Passing.VALUE;
    }

    /** A copy of this local variable that holds its value as {@code passing} says; see {@link #passing()}. */
    default LocalVariable withPassing(ParameterInfo.Passing passing) {
        if (passing == ParameterInfo.Passing.VALUE) return this;
        throw new UnsupportedOperationException(getClass().getSimpleName() + " has no ref locals");
    }

    /**
     * Java lets a method of a local or anonymous class declare a local with the name of a local of an enclosing method
     * that it can see (and may capture): {@code final EnvVars env = ..; new Launcher() { .. for (String env : ..) .. }}.
     * The two are different variables that meet in one method's analysis, so they must not be equal, while equality
     * of locals is by name. The inner declaration then has a shadow index, one more than the local it hides: its fully
     * qualified name, and so its equality, is {@code env'1}; its simple name, and so every printed form, stays
     * {@code env}. 0 (the default): it hides nothing.
     * <p>
     * Kotlin hides more: a lambda's or a local function's local may take the name of the enclosing function's, and
     * a local of an inner block that of an outer block of the same function ({@code val x = ..; if (c) { val x = .. }}),
     * which Java forbids. The rule is the same: a local hiding any visible local has the next index. Same-named locals
     * of sibling scopes hide nothing (CodeLaser/maddi#241).
     */
    default int shadowIndex() {
        return 0;
    }

    /** A copy of this local variable with the given {@link #shadowIndex()}, one declaration with it. */
    default LocalVariable withShadowIndex(int shadowIndex) {
        if (shadowIndex == 0) return this;
        throw new UnsupportedOperationException(getClass().getSimpleName() + " has no shadow index");
    }

    /** Returns a translated copy of this local variable as described by {@code translationMap}. */
    LocalVariable translate(TranslationMap translationMap);

    /** Returns an immutable copy of this local variable with a different declared type. */
    LocalVariable withType(ParameterizedType type);

    /**
     * @param name the new name
     * @return an immutable copy of this local variable with the given name
     */
    LocalVariable withName(String name);

    /**
     * @param expression the new assignment expression
     * @return an immutable copy of this local variable with the given initialisation expression
     */
    LocalVariable withAssignmentExpression(Expression expression);
}
