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

import java.util.ArrayList;
import java.util.List;

import io.codelaser.maddi.cst.api.expression.Assignment;
import io.codelaser.maddi.cst.api.expression.ConstructorCall;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.PropertyInfo;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.statement.ExplicitConstructorInvocation;
import io.codelaser.maddi.cst.api.statement.ExpressionAsStatement;
import io.codelaser.maddi.cst.api.statement.Statement;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.FieldReference;
import io.codelaser.maddi.cst.api.variable.This;
import io.codelaser.maddi.cst.impl.output.KeywordImpl;
import io.codelaser.maddi.cst.impl.output.OutputBuilderImpl;
import io.codelaser.maddi.cst.impl.output.SpaceEnum;
import io.codelaser.maddi.cst.impl.output.SymbolEnum;
import io.codelaser.maddi.cst.impl.output.TextImpl;

/**
 * A C# object initializer, {@code new T(a) { X = x, B = { C = y }, z }}, which a front end makes a call of a synthetic
 * constructor of {@code T}, as a record's canonical constructor is one (maddi#239):
 * <pre>
 *   T(a, init0, init1, init2) { this(a); this.X = init0; this.B.C = init1; this.Add(init2); }
 * </pre>
 * The analysis reads an ordinary constructor; the printer writes the call as C# does, rebuilt from the body, and not
 * the constructor itself (it is synthetic). The values are the call's arguments, in C#'s order of evaluation.
 */
final class CSharpInitializers {

    private CSharpInitializers() {
    }

    /** A synthetic constructor whose body is {@code this(...)}, then statements on the object being built. */
    static boolean is(MethodInfo ctor) {
        if (!ctor.isConstructor() || !ctor.isSynthetic() || !ctor.isSyntheticConstructor() || ctor.methodBody() == null) {
            return false;
        }
        List<Statement> statements = ctor.methodBody().statements();
        return statements.size() > 1 && statements.getFirst() instanceof ExplicitConstructorInvocation eci && !eci.isSuper()
               && statements.stream().skip(1).allMatch(s -> s instanceof ExpressionAsStatement);
    }

    /**
     * A {@code with}'s constructor ({@code DetailedSources.WITH}): {@code this(original)} or {@code super(original)}
     * of a copy constructor, then statements on the object being built, possibly none ({@code x with { }}).
     */
    static boolean isWith(MethodInfo ctor) {
        if (!ctor.isConstructor() || !ctor.isSynthetic() || ctor.methodBody() == null) return false;
        List<Statement> statements = ctor.methodBody().statements();
        return !statements.isEmpty() && statements.getFirst() instanceof ExplicitConstructorInvocation eci
               && eci.parameterExpressions().size() == 1
               && statements.stream().skip(1).allMatch(s -> s instanceof ExpressionAsStatement);
    }

    /** {@code x with { ... }}; null when the body is not the shape {@link #isWith} promises. */
    static OutputBuilder printWith(ConstructorCall cc, Qualification q) {
        List<Statement> statements = cc.constructor().methodBody().statements();
        ExplicitConstructorInvocation eci = (ExplicitConstructorInvocation) statements.getFirst();
        Expression original = argument(cc, eci.parameterExpressions().getFirst());
        if (original == null) return null;
        List<Entry> entries = new ArrayList<>();
        for (Statement s : statements.subList(1, statements.size())) {
            if (!entry(cc, ((ExpressionAsStatement) s).expression(), entries, q)) return null;
        }
        // with binds as a relational operator does: anything but a primary expression in parentheses
        OutputBuilder receiver = CSharpExpressionPrinter.print(original, q);
        if (!(original instanceof VariableExpression || original instanceof MethodCall || original instanceof ConstructorCall)) {
            receiver = new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(receiver).add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        OutputBuilder b = new OutputBuilderImpl().add(receiver).add(SpaceEnum.ONE)
                .add(new TextImpl("with")).add(SpaceEnum.ONE);
        return b.add(entries.isEmpty() ? new OutputBuilderImpl().add(SymbolEnum.LEFT_BRACE).add(SpaceEnum.ONE)
                .add(SymbolEnum.RIGHT_BRACE) : group(entries));
    }

    /** One entry of an initializer: {@code X = v}, {@code X = { ... }}, {@code [k] = v}, or a collection's element. */
    private record Entry(String member, String index, List<Entry> nested, OutputBuilder value) {
    }

    /** {@code new T(a) { ... }}; null when the body is not the shape {@link #is} promises, printed then as a call. */
    static OutputBuilder print(ConstructorCall cc, ParameterizedType type, Qualification q) {
        MethodInfo ctor = cc.constructor();
        List<Statement> statements = ctor.methodBody().statements();
        ExplicitConstructorInvocation eci = (ExplicitConstructorInvocation) statements.getFirst();
        List<Expression> delegated = new ArrayList<>();
        for (Expression e : eci.parameterExpressions()) {
            Expression a = argument(cc, e);
            if (a == null) return null;
            delegated.add(a);
        }
        List<Entry> entries = new ArrayList<>();
        for (Statement s : statements.subList(1, statements.size())) {
            if (!entry(cc, ((ExpressionAsStatement) s).expression(), entries, q)) return null;
        }
        OutputBuilder b = new OutputBuilderImpl().add(KeywordImpl.NEW).add(SpaceEnum.ONE)
                .add(new TextImpl(CSharpTypeName.of(type, q)));
        b.add(CSharpExpressionPrinter.arguments(delegated, eci.methodInfo(), q));
        return b.add(SpaceEnum.ONE).add(group(entries));
    }

    /** The call's argument for a parameter of the synthetic constructor; null for anything else. */
    private static Expression argument(ConstructorCall cc, Expression e) {
        if (e instanceof VariableExpression ve && ve.variable() instanceof ParameterInfo pi
            && pi.methodInfo() == cc.constructor() && pi.index() < cc.parameterExpressions().size()) {
            return cc.parameterExpressions().get(pi.index());
        }
        return null;
    }

    private static boolean entry(ConstructorCall cc, Expression e, List<Entry> entries, Qualification q) {
        if (e instanceof Assignment a) {
            List<String> path = path(a.target());
            Expression value = argument(cc, a.value());
            if (path == null || path.isEmpty() || value == null) return false;
            add(entries, path, null, CSharpExpressionPrinter.print(value, q));
            return true;
        }
        if (!(e instanceof MethodCall mc)) return false;
        List<String> at = path(mc.object());
        if (at == null) return false;
        List<Expression> args = new ArrayList<>();
        for (Expression p : mc.parameterExpressions()) {
            Expression a = argument(cc, p);
            // an indexer's index is a constant the body keeps
            args.add(a != null ? a : p);
        }
        PropertyInfo property = CSharpContext.program().declaredProperty(mc.methodInfo());
        PropertyInfo.Role role = property == null ? null : property.roleOf(mc.methodInfo());
        if (role == PropertyInfo.Role.SET || role == PropertyInfo.Role.INIT) {
            OutputBuilder value = CSharpExpressionPrinter.print(args.getLast(), q);
            if (property.kind() == PropertyInfo.Kind.INDEXER) {
                String index = args.subList(0, args.size() - 1).stream()
                        .map(i -> CSharpExpressionPrinter.print(i, q).toString()).reduce((x, y) -> x + ", " + y).orElse("");
                add(entries, at, index, value);
            } else {
                List<String> path = new ArrayList<>(at);
                path.add(CSharpNames.name(property.name()));
                add(entries, path, null, value);
            }
            return true;
        }
        // a collection's Add: x, or { k, v }
        OutputBuilder element = args.size() == 1 ? CSharpExpressionPrinter.print(args.getFirst(), q)
                : new OutputBuilderImpl().add(SymbolEnum.LEFT_BRACE).add(args.stream()
                        .map(a -> CSharpExpressionPrinter.print(a, q)).collect(OutputBuilderImpl.joining(SymbolEnum.COMMA)))
                        .add(SymbolEnum.RIGHT_BRACE);
        add(entries, at, "", element);
        return true;
    }

    /**
     * The members from the object being built to {@code e}: {@code []} for {@code this}, {@code [B, C]} for
     * {@code this.B.C} (a field or a property's getter); null for anything else.
     */
    private static List<String> path(Expression e) {
        if (e instanceof VariableExpression ve) {
            if (ve.variable() instanceof This) return new ArrayList<>();
            if (ve.variable() instanceof FieldReference fr) {
                List<String> prefix = fr.scope() == null || fr.isDefaultScope() ? new ArrayList<>() : path(fr.scope());
                if (prefix == null) return null;
                prefix.add(CSharpNames.field(fr.fieldInfo()));
                return prefix;
            }
            return null;
        }
        if (e instanceof MethodCall mc && mc.parameterExpressions().isEmpty() && mc.object() != null) {
            String property = CSharpExpressionPrinter.propertyOf(mc.methodInfo());
            List<String> prefix = path(mc.object());
            if (property == null || prefix == null) return null;
            prefix.add(property);
            return prefix;
        }
        return null;
    }

    /**
     * Adds {@code value} at {@code path}: {@code B = { C = v }} for {@code [B, C]}, merged with the previous entry of
     * {@code B}. {@code index} is null for a member, "" for a collection's element at the path, else {@code [index]}.
     */
    private static void add(List<Entry> entries, List<String> path, String index, OutputBuilder value) {
        if (path.isEmpty() || index != null && path.size() == 0) {
            entries.add(new Entry(null, index, null, value));
            return;
        }
        String first = path.getFirst();
        if (path.size() == 1 && index == null) {
            entries.add(new Entry(first, null, null, value));
            return;
        }
        Entry last = entries.isEmpty() ? null : entries.getLast();
        List<Entry> nested;
        if (last != null && first.equals(last.member()) && last.nested() != null) {
            nested = last.nested();
        } else {
            nested = new ArrayList<>();
            entries.add(new Entry(first, null, nested, null));
        }
        add(nested, path.subList(1, path.size()), index, value);
    }

    private static OutputBuilder group(List<Entry> entries) {
        OutputBuilder b = new OutputBuilderImpl().add(SymbolEnum.LEFT_BRACE).add(SpaceEnum.ONE);
        boolean first = true;
        for (Entry entry : entries) {
            if (!first) b.add(SymbolEnum.COMMA);
            first = false;
            if (entry.member() != null) {
                b.add(new TextImpl(entry.member())).add(SymbolEnum.assignment("="));
                b.add(entry.nested() != null ? group(entry.nested()) : entry.value());
            } else if (entry.index() != null && !entry.index().isEmpty()) {
                b.add(SymbolEnum.LEFT_BRACKET).add(new TextImpl(entry.index())).add(SymbolEnum.RIGHT_BRACKET)
                        .add(SymbolEnum.assignment("=")).add(entry.value());
            } else {
                b.add(entry.value());
            }
        }
        return b.add(SpaceEnum.ONE).add(SymbolEnum.RIGHT_BRACE);
    }
}
