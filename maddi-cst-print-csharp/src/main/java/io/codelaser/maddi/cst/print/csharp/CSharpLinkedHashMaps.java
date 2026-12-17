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

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.expression.Assignment;
import io.codelaser.maddi.cst.api.expression.ConstructorCall;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.InlineConditional;
import io.codelaser.maddi.cst.api.expression.Lambda;
import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.statement.LocalVariableCreation;
import io.codelaser.maddi.cst.api.statement.ReturnStatement;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.print.translate.CstQueries;

/**
 * The {@code HashMap<K, V>} types that a {@code LinkedHashMap<K, V>} of the program goes into: {@code private
 * HashMap<Integer, Set<Integer>> map = new LinkedHashMap<>()}. Java's LinkedHashMap is a HashMap, C#'s
 * OrderedDictionary is no Dictionary (CS0029, CS1503). Such a type is an OrderedDictionary wherever the program names
 * or creates it: C#'s generics are invariant, so a value of it flows only between places of exactly that type. What
 * the program creates as a HashMap then iterates in insertion order, one of the orders a HashMap may have.
 *
 * <p>Not one whose arguments mention a type parameter, which is another type at each use.
 */
final class CSharpLinkedHashMaps {

    private static final String HASH_MAP = "java.util.HashMap";
    private static final String LINKED_HASH_MAP = "java.util.LinkedHashMap";

    private CSharpLinkedHashMaps() {
    }

    /** The type arguments of those HashMaps, each with the LinkedHashMap type. */
    static Map<List<ParameterizedType>, TypeInfo> analyze(List<TypeInfo> all) {
        Map<List<ParameterizedType>, TypeInfo> found = new HashMap<>();
        for (TypeInfo t : all) {
            for (FieldInfo f : t.fields()) into(f.initializer(), f.type(), found);
            t.constructorAndMethodStream().filter(m -> m.methodBody() != null)
                    .forEach(m -> code(m.methodBody(), m, found));
            for (FieldInfo f : t.fields()) {
                if (f.initializer() != null && !f.initializer().isEmpty()) code(f.initializer(), null, found);
            }
        }
        return Map.copyOf(found);
    }

    private static void code(Element code, MethodInfo in, Map<List<ParameterizedType>, TypeInfo> found) {
        code.visit((Element e) -> {
            if (e instanceof Lambda lambda) {
                // its returns are its own
                code(lambda.methodInfo().methodBody(), lambda.methodInfo(), found);
                return false;
            }
            if (e instanceof LocalVariableCreation lvc) {
                lvc.localVariableStream().forEach(v -> into(v.assignmentExpression(), v.parameterizedType(), found));
            } else if (e instanceof Assignment a) {
                into(a.value(), a.variableTarget().parameterizedType(), found);
            } else if (e instanceof ReturnStatement r && in != null && !in.isConstructor()) {
                into(r.expression(), in.returnType(), found);
            } else if (e instanceof MethodCall mc) {
                arguments(mc.methodInfo(), mc.parameterExpressions(), found);
            } else if (e instanceof ConstructorCall cc && cc.constructor() != null) {
                arguments(cc.constructor(), cc.parameterExpressions(), found);
            }
            return true;
        });
    }

    private static void arguments(MethodInfo method, List<Expression> arguments,
                                  Map<List<ParameterizedType>, TypeInfo> found) {
        for (int i = 0; i < arguments.size() && i < method.parameters().size(); i++) {
            into(arguments.get(i), method.parameters().get(i).parameterizedType(), found);
        }
    }

    private static void into(Expression value, ParameterizedType target, Map<List<ParameterizedType>, TypeInfo> found) {
        if (value == null || value.isEmpty() || !is(target, HASH_MAP) || CstQueries.mentionsTypeParameter(target)) return;
        Expression inner = CstQueries.unwrap(value);
        if (inner instanceof InlineConditional ic) {
            into(ic.ifTrue(), target, found);
            into(ic.ifFalse(), target, found);
        } else if (is(inner.parameterizedType(), LINKED_HASH_MAP)) {
            found.put(List.copyOf(target.parameters()), inner.parameterizedType().typeInfo());
        }
    }

    private static boolean is(ParameterizedType pt, String fqn) {
        return pt != null && pt.arrays() == 0 && pt.typeInfo() != null && pt.parameters().size() == 2
               && fqn.equals(pt.typeInfo().fullyQualifiedName());
    }
}
