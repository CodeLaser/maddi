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

import io.codelaser.maddi.cst.api.variable.FieldReference;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.expression.ConstructorCall;
import io.codelaser.maddi.cst.api.expression.Assignment;
import io.codelaser.maddi.cst.api.statement.ExpressionAsStatement;
import io.codelaser.maddi.cst.api.statement.ReturnStatement;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.PropertyInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.statement.Block;
import io.codelaser.maddi.cst.api.statement.Statement;
import io.codelaser.maddi.cst.impl.output.OutputBuilderImpl;
import io.codelaser.maddi.cst.impl.output.SpaceEnum;
import io.codelaser.maddi.cst.impl.output.SymbolEnum;
import io.codelaser.maddi.cst.impl.output.TextImpl;
import io.codelaser.maddi.cst.print.translate.CstQueries;

/**
 * A property the CST declares ({@link PropertyInfo}, maddi#239), as C# has it: a property, an indexer, an event.
 * Its accessor methods print inside it, not as members of their own. With a backing field it is an auto-property,
 * {@code public string Name { get; private set; }}, or a field-like event, {@code public event Action Changed;}; the
 * field prints as the declaration's initializer only. Without one each accessor prints with its body:
 * {@code get => count;}, {@code set { … }}, {@code add { … } remove { … }}. The declaration is as visible as its
 * widest accessor; an accessor that is narrower says so.
 */
final class CSharpPropertyPrinter {

    private CSharpPropertyPrinter() {
    }

    static OutputBuilder print(PropertyInfo property, Qualification q) {
        TypeInfo owner = property.owner();
        Map<PropertyInfo.Role, MethodInfo> accessors = property.accessors();
        // ref T this[K k] { get; }: a front end's synthetic set, through which it writes d[k] = v (maddi#239), is no
        // accessor of C#'s
        if (property.getter() != null && property.getter().returnPassing() == ParameterInfo.Passing.REF
            && accessors.get(PropertyInfo.Role.SET) instanceof MethodInfo refSet && refSet.isSynthetic()) {
            accessors = new java.util.LinkedHashMap<>(accessors);
            accessors.remove(PropertyInfo.Role.SET);
        }
        MethodInfo primary = accessors.values().iterator().next();
        String access = null;
        for (MethodInfo m : accessors.values()) {
            String a = CSharpModifiers.access(m, owner);
            access = access == null ? a : a == null ? access : CSharpFieldPrinter.widest(access, a);
        }
        // an explicit implementation (maddi#239): no modifiers, the interface's name before the member's,
        // object IEnumerator.Current
        MethodInfo explicit = primary.explicitlyImplements();
        StringBuilder modifiers = new StringBuilder();
        if (explicit == null) {
            if (access != null) modifiers.append(access).append(' ');
            if (property.isStatic()) modifiers.append("static ");
            String inheritance = CSharpModifiers.inheritance(primary, owner);
            if (inheritance != null) modifiers.append(inheritance).append(' ');
        } else {
            access = null; // an accessor prints no access of its own either
        }
        if (property.kind() == PropertyInfo.Kind.EVENT) modifiers.append("event ");
        String qualifier = explicit == null ? "" : CSharpMethodPrinter.explicitOwner(owner, explicit, q) + ".";

        OutputBuilder b = new OutputBuilderImpl();
        // [Range(1, 100)]: a front end's property attributes are its getter's (maddi#239), as CSharpFieldPrinter has them
        if (property.getter() != null && explicit == null) {
            b.add(CSharpAttributes.uses(property.getter().annotations().stream().filter(CSharpAttributes::onProperty)
                    .toList(), LibraryMapping.Target.FIELD, q, true));
        }
        CSharpContext.pushMethod(primary);
        CSharpContext.enterScope(Set.of());
        try {
            // ref char this[int i], ref readonly T Current: its getter returns a location (maddi#239)
            MethodInfo get = property.getter();
            String byReference = get == null ? "" : switch (get.returnPassing()) {
                case REF -> "ref ";
                case IN -> "ref readonly ";
                default -> "";
            };
            b.add(new TextImpl(modifiers + byReference + CSharpTypeName.of(property.type(), q))).add(SpaceEnum.ONE);
            if (property.kind() == PropertyInfo.Kind.INDEXER) {
                MethodInfo getter = property.getter();
                b.add(new TextImpl(qualifier + "this")).add(getter != null
                        ? CSharpMethodPrinter.indexerParameters(getter, getter.parameters().size(), q)
                        : CSharpMethodPrinter.indexerParameters(primary, primary.parameters().size() - 1, q));
            } else {
                b.add(new TextImpl(qualifier + CSharpNames.name(property.name())));
            }
        } finally {
            CSharpContext.exitScope();
            CSharpContext.popMethod();
        }
        FieldInfo backing = property.backingField();
        if (backing != null && property.kind() == PropertyInfo.Kind.EVENT) {
            return initializer(b, backing, q).add(SymbolEnum.SEMICOLON);
        }
        // an abstract event, an interface's: event T Name; (C# has no add; remove;, CS0073)
        if (property.kind() == PropertyInfo.Kind.EVENT
            && accessors.values().stream().allMatch(m -> m.isAbstract() || m.methodBody() == null)) {
            return b.add(SymbolEnum.SEMICOLON);
        }
        if (backing == null && accessors.size() == 1 && property.getter() != null) {
            // get-only with an expression: T Name => expr;
            OutputBuilder expressionBodied = expressionBodied(primary, q);
            if (expressionBodied != null) return b.add(expressionBodied);
        }
        b.add(SpaceEnum.ONE).add(SymbolEnum.LEFT_BRACE);
        for (Map.Entry<PropertyInfo.Role, MethodInfo> e : accessors.entrySet()) {
            b.add(SpaceEnum.ONE);
            String own = explicit != null ? null : CSharpModifiers.access(e.getValue(), owner);
            if (own != null && !own.equals(access)) b.add(new TextImpl(own)).add(SpaceEnum.ONE);
            b.add(new TextImpl(keyword(e.getKey())));
            if (backing != null && automatic(e.getValue(), backing)) {
                b.add(SymbolEnum.SEMICOLON);
            } else if (backing != null) {
                // C# 14: an accessor of its own beside the backing field, get => field ?? Create(), which it calls field
                FieldInfo previous = CSharpContext.fieldKeyword(backing);
                try {
                    b.add(accessor(e.getValue(), q));
                } finally {
                    CSharpContext.fieldKeyword(previous);
                }
            } else {
                b.add(accessor(e.getValue(), q));
            }
        }
        b.add(SpaceEnum.ONE).add(SymbolEnum.RIGHT_BRACE);
        if (backing != null && initializer(backing)) {
            initializer(b, backing, q).add(SymbolEnum.SEMICOLON);
        }
        return b;
    }

    /**
     * The accessor an auto-property has: {@code return backing;}, {@code backing = value;}, or no body. A property
     * whose accessor does more, C# 14's {@code get => field ?? Create()}, prints that accessor with its body.
     */
    static boolean automatic(MethodInfo accessor, FieldInfo backing) {
        if (accessor.isAbstract() || accessor.methodBody() == null) return true;
        List<Statement> statements = CstQueries.own(accessor.methodBody().statements());
        if (statements.size() != 1) return statements.isEmpty();
        Expression e = statements.getFirst() instanceof ReturnStatement rs ? rs.expression()
                : statements.getFirst() instanceof ExpressionAsStatement eas && eas.expression() instanceof Assignment a
                  && CSharpExpressionPrinter.unwrap(a.value()) instanceof VariableExpression v && v.variable() instanceof ParameterInfo
                ? a.target() : null;
        Expression read = e == null ? null : CSharpExpressionPrinter.unwrap(e);
        // a struct's value is copied out: new T(backing)
        if (read instanceof ConstructorCall cc && cc.constructor() != null && cc.constructor().isCopyConstructor()
            && cc.parameterExpressions().size() == 1) {
            read = CSharpExpressionPrinter.unwrap(cc.parameterExpressions().getFirst());
        }
        return read instanceof VariableExpression ve && ve.variable() instanceof FieldReference fr
               && backing.equals(fr.fieldInfo());
    }

    private static String keyword(PropertyInfo.Role role) {
        return switch (role) {
            case GET -> "get";
            case SET -> "set";
            case INIT -> "init";
            case ADD -> "add";
            case REMOVE -> "remove";
        };
    }

    private static boolean initializer(FieldInfo backing) {
        return backing.initializer() != null && !backing.initializer().isEmpty();
    }

    private static OutputBuilder initializer(OutputBuilder b, FieldInfo backing, Qualification q) {
        if (!initializer(backing)) return b;
        return b.add(SymbolEnum.assignment("=")).add(CSharpExpressionPrinter.initializer(backing.initializer(),
                backing.type(), q));
    }

    /** {@code => expr;} for a getter that returns an expression; null for any other. */
    private static OutputBuilder expressionBodied(MethodInfo getter, Qualification q) {
        Block body = getter.methodBody();
        if (getter.isAbstract() || body == null) return null;
        CSharpContext.pushMethod(getter);
        CSharpContext.enterScope(Set.of());
        try {
            getter.parameters().forEach(p -> CSharpContext.declare(p.name()));
            Expression returnedValue = CstQueries.returnedValue(CstQueries.own(body.statements()));
            if (returnedValue == null) return null;
            return new OutputBuilderImpl().add(SymbolEnum.binaryOperator("=>"))
                    .add(CSharpExpressionPrinter.returned(returnedValue, q)).add(SymbolEnum.SEMICOLON);
        } finally {
            CSharpContext.exitScope();
            CSharpContext.popMethod();
        }
    }

    /** An accessor's body, in its method's context: {@code ;} when abstract, {@code => expr;}, or a block. */
    private static OutputBuilder accessor(MethodInfo method, Qualification q) {
        CSharpContext.pushMethod(method);
        CSharpContext.enterScope(Set.of());
        try {
            // the parameters: an indexer's, and the implicit value of set, init, add and remove
            method.parameters().forEach(p -> CSharpContext.declare(p.name()));
            OutputBuilder b = new OutputBuilderImpl();
            Block body = method.methodBody();
            if (method.isAbstract() || body == null) return b.add(SymbolEnum.SEMICOLON);
            List<Statement> statements = CstQueries.own(body.statements());
            Expression returnedValue = CstQueries.returnedValue(statements);
            if (returnedValue != null) {
                return b.add(SymbolEnum.binaryOperator("=>")).add(CSharpExpressionPrinter.returned(returnedValue, q))
                        .add(SymbolEnum.SEMICOLON);
            }
            return b.add(SpaceEnum.ONE).add(CSharpStatementPrinter.block(statements, q));
        } finally {
            CSharpContext.exitScope();
            CSharpContext.popMethod();
        }
    }
}
