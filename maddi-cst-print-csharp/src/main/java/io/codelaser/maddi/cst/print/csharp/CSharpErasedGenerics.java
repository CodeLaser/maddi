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
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeParameter;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.print.translate.CstQueries;

/** The generic methods that C# prints with their type parameters erased ({@link CSharpProgram#erasedGeneric}). */
final class CSharpErasedGenerics {

    private CSharpErasedGenerics() {
    }

    /**
     * Java overrides {@code <J> J mapping()} with a method that is not generic, {@code TriFunction<…> mapping()}, by
     * erasure; C# does not. Such a method, whose type parameters only its result mentions, is printed with them erased
     * to their bounds, {@code object Mapping()}, and so are its generic overrides; the others override it with a
     * covariant result, and a call through it casts the result to the type Java inferred.
     * <p>
     * So is a method whose type parameters are self-bounded and only its result mentions,
     * {@code <Score_ extends Score<Score_>> InnerScore<Score_> getScore()}, with all its overrides: where Java infers
     * a raw or captured {@code Score_}, C# has no type argument that satisfies the constraint (CS0411). Erased, each
     * such type parameter is a wildcard, {@code InnerScore<IScore> GetScore()} ({@link CSharpTypeName}).
     */
    static Set<MethodInfo> analyze(CSharpProgramIndex index) {
        List<MethodInfo> methods = index.types().stream().flatMap(t -> t.methods().stream()).toList();
        Set<MethodInfo> erased = new HashSet<>();
        for (MethodInfo m : methods) {
            for (MethodInfo o : m.overrides()) {
                if (o == m || !CSharpNames.translated(o.typeInfo())) continue;
                if (m.typeParameters().isEmpty() && !o.typeParameters().isEmpty() && erasable(o)) erased.add(o);
            }
        }
        for (MethodInfo m : methods) {
            if (erased.contains(m) || !selfBoundErasable(m)) continue;
            Set<MethodInfo> component = new HashSet<>(Set.of(m));
            Deque<MethodInfo> pending = new ArrayDeque<>(component);
            while (!pending.isEmpty()) {
                for (MethodInfo f : translatedOverrides(index, pending.pop())) {
                    if (component.add(f)) pending.push(f);
                }
            }
            if (component.stream().allMatch(CSharpErasedGenerics::selfBoundErasable)) erased.addAll(component);
        }
        if (erased.isEmpty()) return Set.of();
        Deque<MethodInfo> todo = new ArrayDeque<>(erased);
        while (!todo.isEmpty()) {
            for (MethodInfo f : translatedOverrides(index, todo.pop())) {
                if (!f.typeParameters().isEmpty() && erasable(f) && erased.add(f)) todo.push(f);
            }
        }
        return Set.copyOf(erased);
    }

    /** The methods of the program that {@code m} overrides or that override it, directly. */
    private static List<MethodInfo> translatedOverrides(CSharpProgramIndex index, MethodInfo m) {
        return index.overrides(m).stream().filter(f -> CSharpNames.translated(f.typeInfo())).toList();
    }

    /**
     * A class's method whose result is one of its type parameters, {@code <J> J}, which no parameter mentions: erased,
     * it is the bound, which an override's result is covariantly. Not an interface's, whose implementations C# matches
     * by their exact result.
     */
    private static boolean erasable(MethodInfo m) {
        ParameterizedType result = m.returnType();
        return !m.typeInfo().isInterface() && result.isTypeParameter() && result.arrays() == 0
               && m.typeParameters().contains(result.typeParameter())
               && m.parameters().stream().noneMatch(p -> m.typeParameters().stream()
                .anyMatch(tp -> CstQueries.mentions(p.parameterizedType(), tp)));
    }

    /**
     * Every type parameter of {@code m} self-bounded by a program type, which has a wildcard interface
     * ({@code Score_ extends Score<Score_>}, not {@code Comparable<? super R>}), none mentioned by a parameter: the
     * result's, or the body's only ({@code <Score_ …> void doMove(MoveScope<Solution_> scope)}), from which C# infers
     * nothing at a call.
     */
    private static boolean selfBoundErasable(MethodInfo m) {
        List<TypeParameter> typeParameters = m.typeParameters();
        return !typeParameters.isEmpty() && CSharpNames.translated(m.typeInfo())
               && typeParameters.stream().allMatch(tp -> tp.typeBounds().stream().anyMatch(b -> CstQueries.mentions(b, tp)
                    && b.typeInfo() != null && CSharpNames.translated(b.typeInfo()))
                    && m.parameters().stream().noneMatch(p -> CstQueries.mentions(p.parameterizedType(), tp)));
    }
}
