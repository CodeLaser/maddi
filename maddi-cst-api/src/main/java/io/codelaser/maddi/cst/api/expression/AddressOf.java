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
 * {@code &x} (CodeLaser/maddi#239), required to represent C#'s unsafe code: the address of a variable, an unmanaged
 * pointer to it, of the type {@code T*} for a variable of type {@code T} ({@link ParameterizedType#pointers()}). The
 * operand is a location: a local variable, a parameter, a field, an array's element, or an element of a pointer
 * ({@code &p[i]}, {@code &p->f}). The pointer aliases it: a write through the pointer ({@code *p = v}, {@code p[i] = v},
 * a {@code DependentVariable} of the pointer) writes the variable, as a {@code ref} to it would. Java, Kotlin and
 * Rust's safe code have no such expression.
 */
public interface AddressOf extends Expression {

    /** The variable whose address this is: a {@code VariableExpression}. */
    Expression expression();

    interface Builder extends Element.Builder<Builder> {
        Builder setExpression(Expression expression);

        /** The pointer's type: {@code T*} for an operand of type {@code T}. */
        Builder setParameterizedType(ParameterizedType parameterizedType);

        AddressOf build();
    }

    String NAME = "addressOf";

    @Override
    default String name() {
        return NAME;
    }
}
