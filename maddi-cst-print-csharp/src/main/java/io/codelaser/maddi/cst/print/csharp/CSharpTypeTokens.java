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

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.type.ParameterizedType;

/**
 * Java's type tokens, {@code Class<T>} parameters, as C#'s type arguments, decided for the whole program: C# reads
 * {@code typeof(T)} of its own type parameter ({@link CSharpProgram#typeToken}).
 */
final class CSharpTypeTokens {

    private CSharpTypeTokens() {
    }

    /**
     * The methods whose {@code Class<T>} parameter, a type token, becomes their type argument:
     * {@code <T> T fromJson(String json, Class<T> type)} is {@code T FromJson<T>(string json)}, which reads
     * {@code typeof(T)}, and {@code fromJson(s, Foo.class)} is {@code FromJson<Foo>(s)}. A method qualifies when
     * {@code T} is its only type parameter, every call in the program passes a {@code Class<X>} of a known
     * {@code X}, no method reference names it, and the methods it overrides or that override it qualify too.
     */
    static Map<MethodInfo, Integer> analyze(CSharpProgramIndex index) {
        Map<MethodInfo, Integer> tokens = new HashMap<>();
        List<MethodInfo> methods = index.types().stream().flatMap(t -> t.methods().stream()).toList();
        for (MethodInfo m : methods) {
            int token = typeTokenIndex(m);
            if (token >= 0) tokens.put(m, token);
        }
        if (tokens.isEmpty()) return Map.of();
        Set<MethodInfo> rejected = new HashSet<>(index.referenced());
        for (MethodInfo m : methods) {
            for (MethodInfo o : m.overrides()) {
                if (o == m) continue;
                if (!Objects.equals(tokens.get(m), tokens.get(o)) || !CSharpNames.translated(o.typeInfo())) {
                    rejected.add(m);
                    rejected.add(o);
                }
            }
        }
        // genuineVariable(String name, Class<V> type) next to genuineVariable(String name): both would be
        // GenuineVariable<V>(string name) (CS0111), so the token stays a parameter
        tokens.forEach((m, token) -> {
            if (m.typeInfo().methods().stream().anyMatch(o -> o != m && collidesWithoutToken(m, token, o))) rejected.add(m);
        });
        tokens.forEach((m, token) -> {
            for (List<Expression> arguments : index.calls(m)) {
                if (!concreteClass(arguments.get(token).parameterizedType())) rejected.add(m);
            }
        });
        Deque<MethodInfo> todo = new ArrayDeque<>(rejected);
        while (!todo.isEmpty()) {
            for (MethodInfo f : index.overrides(todo.pop())) {
                if (rejected.add(f)) todo.push(f);
            }
        }
        tokens.keySet().removeAll(rejected);
        return Map.copyOf(tokens);
    }

    /** The index of the method's {@code Class<T>} parameter, {@code T} its only type parameter; -1 when none. */
    private static int typeTokenIndex(MethodInfo m) {
        if (m.isConstructor() || m.typeParameters().size() != 1 || !CSharpNames.translated(m.typeInfo())) return -1;
        int found = -1;
        for (int i = 0; i < m.parameters().size(); i++) {
            ParameterizedType pt = m.parameters().get(i).parameterizedType();
            if (pt.arrays() == 0 && pt.typeInfo() != null && "java.lang.Class".equals(pt.typeInfo().fullyQualifiedName())
                && pt.parameters().size() == 1 && pt.parameters().getFirst().wildcard() == null
                && pt.parameters().getFirst().arrays() == 0 && pt.parameters().getFirst().isTypeParameter()
                && pt.parameters().getFirst().typeParameter().equals(m.typeParameters().getFirst())) {
                if (found >= 0 || m.parameters().get(i).isVarArgs()) return -1;
                found = i;
            }
        }
        return found;
    }

    /** {@code o} has {@code m}'s name, generic arity and parameters, but for m's type token. */
    private static boolean collidesWithoutToken(MethodInfo m, int token, MethodInfo o) {
        if (!o.name().equals(m.name()) || o.typeParameters().size() != m.typeParameters().size()
            || o.parameters().size() != m.parameters().size() - 1) {
            return false;
        }
        for (int i = 0, j = 0; i < m.parameters().size(); i++) {
            if (i == token) continue;
            if (!sameErasure(m.parameters().get(i).parameterizedType(), o.parameters().get(j++).parameterizedType())) return false;
        }
        return true;
    }

    private static boolean sameErasure(ParameterizedType a, ParameterizedType b) {
        if (a.arrays() != b.arrays() || a.isTypeParameter() != b.isTypeParameter()) return false;
        if (a.isTypeParameter()) return a.typeParameter().getIndex() == b.typeParameter().getIndex();
        return Objects.equals(a.typeInfo(), b.typeInfo());
    }

    /** {@code Class<X>} of a known {@code X}: the type argument of a call. */
    private static boolean concreteClass(ParameterizedType pt) {
        return pt != null && pt.arrays() == 0 && pt.typeInfo() != null
               && "java.lang.Class".equals(pt.typeInfo().fullyQualifiedName()) && pt.parameters().size() == 1
               && pt.parameters().getFirst().wildcard() == null
               && (pt.parameters().getFirst().typeInfo() != null || pt.parameters().getFirst().isTypeParameter());
    }
}
