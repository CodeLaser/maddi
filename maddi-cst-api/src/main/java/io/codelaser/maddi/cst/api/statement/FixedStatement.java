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

/**
 * {@code fixed (T* p = &a[0], q = s) body} (CodeLaser/maddi#239), required to represent C#'s unsafe code: pointer
 * variables, {@link #declaration()}, whose targets stay where they are (pinned: the garbage collector does not move
 * them) while the body, the primary {@link Statement#block()}, runs. Each variable's initializer is the address of a
 * location ({@code &a[0]}, an {@code AddressOf}) or an array or string whose first element's address it takes. The
 * variables are read-only, in scope in the body only. Java and Kotlin have no such statement.
 */
public interface FixedStatement extends Statement {

    /** The pointer variables, one declaration of one pointer type. */
    LocalVariableCreation declaration();

    interface Builder extends Statement.Builder<Builder> {
        @Fluent
        Builder setDeclaration(LocalVariableCreation declaration);

        @Fluent
        Builder setBlock(Block block);

        FixedStatement build();
    }

    String NAME = "fixed";

    @Override
    default String name() {
        return NAME;
    }
}
