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
package io.codelaser.maddi.cst.api.expression;

import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.type.ParameterizedType;

/**
 * {@code await e} (C#, JavaScript, Rust's {@code e.await}): the result of the awaitable {@code e}, once it completes,
 * in an asynchronous method, {@code MethodInfo.isAsync()} (CodeLaser/maddi#239). Its type is the result's,
 * {@code T} for a {@code Task<T>}; the awaited expression is {@link #expression()}.
 */
public interface AwaitExpression extends Expression {

    /** The awaited expression: a {@code Task<T>}, or any awaitable. */
    Expression expression();

    interface Builder extends Element.Builder<Builder> {
        Builder setExpression(Expression expression);

        /** The result's type: T of a Task&lt;T&gt;; void for a Task. */
        Builder setParameterizedType(ParameterizedType parameterizedType);

        AwaitExpression build();
    }

    String NAME = "await";

    @Override
    default String name() {
        return NAME;
    }
}
