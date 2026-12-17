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
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.expression.ConstructorCall;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.api.expression.NullConstant;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.statement.ForEachStatement;
import io.codelaser.maddi.cst.api.statement.ReturnStatement;
import io.codelaser.maddi.cst.api.type.NullableState;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.FieldReference;
import io.codelaser.maddi.cst.api.variable.LocalVariable;
import io.codelaser.maddi.cst.api.variable.Variable;
import io.codelaser.maddi.cst.print.translate.CstQueries;

/**
 * What the program does with a collection that .NET's does not take as Java's:
 * <ul>
 *   <li>a private field {@code Map<Integer, Integer> ids} on which {@code put(id, null)} is called: C#'s
 *       {@code IDictionary<int, int>} would hold 0, so it is an {@code IDictionary<int, int?>}. Only a map that is
 *       created where it is declared, and of which nothing but the map's own simple methods is used, as another use
 *       would see its type;</li>
 *   <li>{@code list.set(i, x)} while a for-each iterates the list: Java's is no structural modification, where the
 *       setter of .NET's {@code List} ends the iteration with an InvalidOperationException.</li>
 * </ul>
 */
final class CSharpCollectionUses {

    private static final Set<String> MAP_METHODS = Set.of("get", "put", "containsKey", "remove", "isEmpty", "size", "clear");

    static final CSharpCollectionUses NONE = new CSharpCollectionUses(Set.of(), Set.of());

    private final Set<FieldInfo> nullValues;
    private final Set<MethodCall> setsInIteration;

    private CSharpCollectionUses(Set<FieldInfo> nullValues, Set<MethodCall> setsInIteration) {
        this.nullValues = nullValues;
        this.setsInIteration = setsInIteration;
    }

    private static CSharpCollectionUses current() {
        CSharpProgram program = CSharpContext.program();
        if (program == CSharpProgram.NONE) return NONE;
        CSharpProgram.Memo memo = CSharpContext.memo();
        CSharpCollectionUses known = memo.collectionUses;
        if (known == null) {
            known = compute(program);
            memo.collectionUses = known;
        }
        return known;
    }

    /** The field's type, {@code Map<Integer, Integer?>} where its values may be null. */
    static ParameterizedType type(FieldInfo field) {
        return current().nullValues.contains(field) ? nullValued(field.type()) : field.type();
    }

    /** The field's initializer creates the map of {@link #type}: the type it creates, or null where it is as written. */
    static ParameterizedType created(FieldInfo field) {
        return current().nullValues.contains(field) && CSharpExpressionPrinter.unwrap(field.initializer()) instanceof ConstructorCall cc
                ? nullValued(cc.parameterizedType()) : null;
    }

    /** {@code receiver} is a map whose values may be null. */
    static boolean nullValued(Expression receiver) {
        FieldInfo field = field(receiver);
        return field != null && current().nullValues.contains(field);
    }

    /** {@code call}, a {@code List.set}, may run while the list is iterated. */
    static boolean inIteration(MethodCall call) {
        return call != null && current().setsInIteration.contains(call);
    }

    private static ParameterizedType nullValued(ParameterizedType map) {
        List<ParameterizedType> arguments = new ArrayList<>(map.parameters());
        arguments.set(1, arguments.get(1).withNullable(NullableState.NULLABLE));
        return map.withParameters(arguments);
    }

    private static FieldInfo field(Expression e) {
        return e != null && CSharpExpressionPrinter.unwrap(e) instanceof VariableExpression ve
               && ve.variable() instanceof FieldReference fr ? fr.fieldInfo() : null;
    }

    /** A field or a local: {@code list}, {@code this.list}, {@code block.getSuccessors()}. */
    private static Object collection(Expression e) {
        if (e == null) return null;
        Expression inner = CSharpExpressionPrinter.unwrap(e);
        if (inner instanceof VariableExpression ve) {
            Variable v = ve.variable();
            return v instanceof FieldReference fr ? fr.fieldInfo() : v instanceof LocalVariable ? v : null;
        }
        if (inner instanceof MethodCall mc && mc.parameterExpressions().isEmpty() && mc.methodInfo().methodBody() != null
            && mc.methodInfo().methodBody().statements().size() == 1
            && mc.methodInfo().methodBody().statements().getFirst() instanceof ReturnStatement rs) {
            return field(rs.expression());
        }
        return null;
    }

    /** A for-each over {@code collection}, with the calls in its body. */
    private record Iteration(Object collection, Set<MethodCall> calls) {
    }

    private static CSharpCollectionUses compute(CSharpProgram program) {
        Map<FieldInfo, int[]> maps = new HashMap<>();
        Set<FieldInfo> nullPut = new HashSet<>();
        Map<MethodInfo, Set<MethodInfo>> calls = new HashMap<>();
        Map<MethodInfo, List<MethodCall>> sets = new HashMap<>();
        List<Iteration> iterations = new ArrayList<>();
        for (TypeInfo primary : program.types()) {
            if (!CSharpNames.translated(primary)) continue;
            for (TypeInfo t : CstQueries.allTypes(primary)) {
                for (Element code : CstQueries.code(t)) code.visit((Element e) -> {
                    mapUse(e, maps, nullPut);
                    if (e instanceof ForEachStatement fe) iterations.add(new Iteration(collection(fe.expression()), calls(fe.block())));
                    return true;
                });
                t.constructorAndMethodStream().filter(m -> m.methodBody() != null).forEach(m -> {
                    Set<MethodInfo> called = new HashSet<>();
                    for (MethodCall mc : calls(m.methodBody())) {
                        called.add(mc.methodInfo());
                        if (listSet(mc)) sets.computeIfAbsent(m, k -> new ArrayList<>()).add(mc);
                    }
                    calls.put(m, called);
                });
            }
        }
        nullPut.removeIf(f -> !mapField(f) || maps.get(f)[0] != maps.get(f)[1]);
        Set<MethodCall> inIteration = Collections.newSetFromMap(new IdentityHashMap<>());
        if (!sets.isEmpty()) {
            for (Iteration it : iterations) if (it.collection != null) setsDuring(it, calls, sets, inIteration);
        }
        return nullPut.isEmpty() && inIteration.isEmpty() ? NONE : new CSharpCollectionUses(nullPut, inIteration);
    }

    private static Set<MethodCall> calls(Element code) {
        Set<MethodCall> calls = Collections.newSetFromMap(new IdentityHashMap<>());
        if (code != null) code.visit((Element e) -> {
            if (e instanceof MethodCall mc) calls.add(mc);
            return true;
        });
        return calls;
    }

    private static boolean listSet(MethodCall mc) {
        return "set".equals(mc.methodInfo().name()) && mc.parameterExpressions().size() == 2 && mc.object() != null
               && mc.methodInfo().typeInfo().fullyQualifiedName().startsWith("java.util.");
    }

    /** The sets of the iterated collection in the loop's body, and for a field in what the body calls. */
    private static void setsDuring(Iteration it, Map<MethodInfo, Set<MethodInfo>> calls, Map<MethodInfo, List<MethodCall>> sets,
                                   Set<MethodCall> result) {
        Deque<MethodInfo> toDo = new ArrayDeque<>();
        for (MethodCall mc : it.calls) {
            if (listSet(mc) && it.collection.equals(collection(mc.object()))) result.add(mc);
            toDo.add(mc.methodInfo());
        }
        if (!(it.collection instanceof FieldInfo)) return;
        Set<MethodInfo> done = new HashSet<>();
        while (!toDo.isEmpty()) {
            MethodInfo m = toDo.poll();
            if (!done.add(m)) continue;
            for (MethodCall mc : sets.getOrDefault(m, List.of())) {
                if (it.collection.equals(collection(mc.object()))) result.add(mc);
            }
            toDo.addAll(calls.getOrDefault(m, Set.of()));
        }
    }

    /** Counts a map field's uses, and those that are one of {@link #MAP_METHODS} called on it. */
    private static void mapUse(Element e, Map<FieldInfo, int[]> maps, Set<FieldInfo> nullPut) {
        if (e instanceof VariableExpression ve && ve.variable() instanceof FieldReference fr) {
            maps.computeIfAbsent(fr.fieldInfo(), k -> new int[2])[0]++;
        } else if (e instanceof MethodCall mc && MAP_METHODS.contains(mc.methodInfo().name())) {
            FieldInfo f = field(mc.object());
            if (f == null || "remove".equals(mc.methodInfo().name()) && mc.parameterExpressions().size() != 1) return;
            maps.computeIfAbsent(f, k -> new int[2])[1]++;
            if ("put".equals(mc.methodInfo().name()) && mc.parameterExpressions().size() == 2
                && CSharpExpressionPrinter.unwrap(mc.parameterExpressions().get(1)) instanceof NullConstant) {
                nullPut.add(f);
            }
        }
    }

    private static boolean mapField(FieldInfo f) {
        ParameterizedType type = f.type();
        return f.access().isPrivate() && type.typeInfo() != null && type.arrays() == 0 && type.parameters().size() == 2
               && type.typeInfo().fullyQualifiedName().startsWith("java.util.")
               && type.parameters().get(1).isBoxedExcludingVoid() && f.initializer() != null
               && CSharpExpressionPrinter.unwrap(f.initializer()) instanceof ConstructorCall cc
               && cc.anonymousClass() == null && cc.parameterExpressions().isEmpty()
               && cc.parameterizedType().parameters().size() == 2;
    }
}
