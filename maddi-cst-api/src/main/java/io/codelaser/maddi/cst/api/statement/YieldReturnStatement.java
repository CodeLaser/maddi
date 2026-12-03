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
package io.codelaser.maddi.cst.api.statement;

import io.codelaser.maddi.annotation.Fluent;
import io.codelaser.maddi.cst.api.expression.Expression;

/**
 * An iterator's {@code yield return expression;} (C#; Kotlin's {@code yield(x)} in a sequence builder, Python's
 * {@code yield x}): the next element of the sequence the method returns, after which the method continues where it
 * left off (CodeLaser/maddi#239). Not the {@link YieldStatement} of a switch expression. The method is an iterator,
 * {@code MethodInfo.isIterator()}. The element is {@link Statement#expression()}.
 */
public interface YieldReturnStatement extends Statement {

    interface Builder extends Statement.Builder<Builder> {
        @Fluent
        Builder setExpression(Expression expression);

        YieldReturnStatement build();
    }

    String NAME = "yieldReturn";

    @Override
    default String name() {
        return NAME;
    }
}
