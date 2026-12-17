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

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.expression.BinaryOperator;
import io.codelaser.maddi.cst.api.expression.ConstructorCall;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.api.expression.NullConstant;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.print.translate.CstQueries;

/**
 * Where a boxed type as a type argument of a program's generic class holds null: {@code new Keyed<Integer, String>()}
 * on which {@code add(null, "k")} is called, or whose {@code get("k")} is compared with null. C#'s {@code Keyed<int,
 * string>} has no null, it would hold 0, so every use of {@code Keyed} with {@code Integer} at that type parameter is
 * {@code Keyed<int?, string>} in the program (one type: they are assigned to each other). A {@code List<Integer>}
 * stays {@code List<int>}: a library's type is not looked at.
 */
final class CSharpNullArguments {

    /** The type parameter {@code index} of {@code owner}, with the argument {@code boxed}. */
    private record Use(TypeInfo owner, int index, TypeInfo boxed) {
    }

    static final CSharpNullArguments NONE = new CSharpNullArguments(Set.of());

    private final Set<Use> uses;

    private CSharpNullArguments(Set<Use> uses) {
        this.uses = uses;
    }

    private static CSharpNullArguments current() {
        CSharpProgram program = CSharpContext.program();
        if (program == CSharpProgram.NONE) return NONE;
        CSharpProgram.Memo memo = CSharpContext.memo();
        CSharpNullArguments known = memo.nullArguments;
        if (known == null) {
            known = compute(program);
            memo.nullArguments = known;
        }
        return known;
    }

    /** {@code argument}, of {@code owner}'s type parameter {@code index}, is {@code int?}. */
    static boolean nullable(TypeInfo owner, int index, ParameterizedType argument) {
        if (argument.arrays() != 0 || !argument.isBoxedExcludingVoid()) return false;
        return current().uses.contains(new Use(owner, index, argument.typeInfo()));
    }

    /** {@code declared}, a parameter's type in {@code receiver}'s class, is a type parameter whose argument is {@code int?}. */
    static boolean nullable(ParameterizedType receiver, ParameterizedType declared) {
        Use use = use(receiver, declared);
        return use != null && current().uses.contains(use);
    }

    private static Use use(ParameterizedType receiver, ParameterizedType declared) {
        if (receiver == null || declared == null || receiver.typeInfo() == null || receiver.arrays() != 0
            || !declared.isTypeParameter() || declared.arrays() != 0 || declared.typeParameter().isMethodTypeParameter()) {
            return null;
        }
        TypeInfo owner = receiver.typeInfo();
        int index = owner.typeParameters().indexOf(declared.typeParameter());
        if (index < 0 || index >= receiver.parameters().size()) return null;
        ParameterizedType argument = receiver.parameters().get(index);
        return argument.arrays() == 0 && argument.wildcard() == null && argument.isBoxedExcludingVoid()
                ? new Use(owner, index, argument.typeInfo()) : null;
    }

    private static CSharpNullArguments compute(CSharpProgram program) {
        Set<Use> uses = new HashSet<>();
        for (TypeInfo primary : program.types()) {
            if (!CSharpNames.translated(primary)) continue;
            for (TypeInfo t : CstQueries.allTypes(primary)) {
                for (Element code : CstQueries.code(t)) {
                    code.visit((Element e) -> {
                        switch (e) {
                            case MethodCall mc when mc.object() != null ->
                                    nulls(mc.object().parameterizedType(), mc.methodInfo(), mc.parameterExpressions(), uses);
                            case ConstructorCall cc when cc.constructor() != null ->
                                    nulls(cc.parameterizedType(), cc.constructor(), cc.parameterExpressions(), uses);
                            case BinaryOperator bo when "==".equals(bo.operator().name()) || "!=".equals(bo.operator().name()) -> {
                                if (isNull(bo.lhs())) compared(bo.rhs(), uses);
                                if (isNull(bo.rhs())) compared(bo.lhs(), uses);
                            }
                            default -> {
                            }
                        }
                        return true;
                    });
                }
            }
        }
        return uses.isEmpty() ? NONE : new CSharpNullArguments(Set.copyOf(uses));
    }

    private static boolean isNull(Expression e) {
        return CSharpExpressionPrinter.unwrap(e) instanceof NullConstant;
    }

    private static void nulls(ParameterizedType receiver, MethodInfo method, List<Expression> arguments, Set<Use> uses) {
        if (!CSharpNames.translated(method.typeInfo())) return;
        for (int i = 0; i < Math.min(arguments.size(), method.parameters().size()); i++) {
            if (!isNull(arguments.get(i)) || method.parameters().get(i).isVarArgs()) continue;
            Use use = use(receiver, method.parameters().get(i).parameterizedType());
            if (use != null) uses.add(use);
        }
    }

    private static void compared(Expression e, Set<Use> uses) {
        if (!(CSharpExpressionPrinter.unwrap(e) instanceof MethodCall mc) || mc.object() == null
            || !CSharpNames.translated(mc.methodInfo().typeInfo())) return;
        Use use = use(mc.object().parameterizedType(), mc.methodInfo().returnType());
        if (use != null) uses.add(use);
    }
}
