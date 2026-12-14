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

import java.util.concurrent.atomic.AtomicBoolean;

import io.codelaser.maddi.cst.api.expression.AddressOf;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.statement.FixedStatement;
import io.codelaser.maddi.cst.api.statement.LocalVariableCreation;
import io.codelaser.maddi.cst.api.type.ParameterizedType;

/**
 * C#'s unsafe code (maddi#239): a type whose members use a pointer, in a field, a signature or a body ({@code int*},
 * {@code &x}, {@code fixed}), is declared {@code unsafe}, the context C# requires for them (CS0214). The modifier
 * covers the type's members and its nested types.
 */
final class CSharpUnsafe {

    private CSharpUnsafe() {
    }

    static boolean unsafe(TypeInfo typeInfo) {
        if (typeInfo.fields().stream().anyMatch(f -> pointer(f.type()))) return true;
        return typeInfo.constructorAndMethodStream().anyMatch(CSharpUnsafe::unsafe);
    }

    private static boolean unsafe(MethodInfo m) {
        if (pointer(m.returnType()) || m.parameters().stream().anyMatch(p -> pointer(p.parameterizedType()))) return true;
        if (m.methodBody() == null) return false;
        AtomicBoolean found = new AtomicBoolean();
        m.methodBody().visit(e -> {
            if (found.get()) return false;
            if (e instanceof AddressOf || e instanceof FixedStatement
                || e instanceof LocalVariableCreation lvc && pointer(lvc.localVariable().parameterizedType())
                || e instanceof Expression x && pointer(x.parameterizedType())) {
                found.set(true);
                return false;
            }
            return true;
        });
        return found.get();
    }

    // a pointer, or an array of pointers
    private static boolean pointer(ParameterizedType pt) {
        return pt != null && pt.pointers() > 0;
    }
}
