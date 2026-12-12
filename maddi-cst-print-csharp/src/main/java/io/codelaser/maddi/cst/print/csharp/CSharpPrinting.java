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

package io.codelaser.maddi.cst.print.csharp;

import java.util.List;
import java.util.function.Supplier;

import io.codelaser.maddi.cst.print.translate.PrintMessage;

/**
 * Printing fragments of a program (a method, a statement, a type reference) with the printers directly, rather than a
 * whole file with {@link CSharpCompilationUnitPrinter}: under the program's facts and policy, its library mappings
 * ({@link CSharpProgram.Policy#libraries}) and its {@link CSharpProgram.Origin} among them.
 * <p>
 * A printer's entry point called on its own is one print: it starts from a fresh state, under
 * {@link CSharpProgram#NONE}, and leaves nothing behind for the next. {@link #with} makes several calls one print
 * under a program, so they share what one print shares: the locals declared (a parameter named after a local printed
 * earlier in it is renamed, as in one method body), the usings, the messages.
 */
public final class CSharpPrinting {

    private CSharpPrinting() {
    }

    /** What {@code print} returned, and the printer's messages about it. */
    public record Result<T>(T value, List<PrintMessage<CSharpPrintCode>> messages) {
    }

    /** {@code print} as one print under {@code program}; the state of a print in progress, if any, is back afterwards. */
    public static <T> T with(CSharpProgram program, Supplier<T> print) {
        return CSharpContext.scoped(program, print);
    }

    /** As {@link #with}, with the messages of the print. */
    public static <T> Result<T> withMessages(CSharpProgram program, Supplier<T> print) {
        return CSharpContext.scoped(program, () -> {
            T value = print.get();
            return new Result<>(value, CSharpContext.messages());
        });
    }
}
