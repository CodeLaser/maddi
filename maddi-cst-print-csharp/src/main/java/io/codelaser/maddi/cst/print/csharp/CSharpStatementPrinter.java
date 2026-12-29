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
import io.codelaser.maddi.cst.api.info.MethodInfo;
import java.util.Map;
import java.util.Deque;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.element.RecordPattern;
import io.codelaser.maddi.cst.api.expression.Assignment;
import io.codelaser.maddi.cst.api.expression.ConstructorCall;
import io.codelaser.maddi.cst.api.expression.EmptyExpression;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.InlineConditional;
import io.codelaser.maddi.cst.api.expression.IntConstant;
import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.api.expression.NullConstant;
import io.codelaser.maddi.cst.api.expression.SwitchExpression;
import io.codelaser.maddi.cst.api.expression.TypeExpression;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.statement.*;
import io.codelaser.maddi.cst.api.type.NullableState;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.DependentVariable;
import io.codelaser.maddi.cst.api.variable.FieldReference;
import io.codelaser.maddi.cst.api.variable.LocalVariable;
import io.codelaser.maddi.cst.impl.output.*;
import io.codelaser.maddi.cst.print.translate.CstQueries;
import io.codelaser.maddi.cst.print.translate.CstSupertypes;

/**
 * Prints a {@link Statement} as C#. Most of Java's statements are C#'s; where they differ:
 * <ul>
 *   <li>{@code for (T x : xs)} is {@code foreach (T x in xs)}; {@code synchronized (o)} is {@code lock (o)};
 *   {@code assert c : m} is {@code Debug.Assert(c, m)};</li>
 *   <li>a labelled {@code break} or {@code continue} is a {@code goto}: {@code break outer} jumps to
 *   {@code outer_break:} after the loop, {@code continue outer} to {@code outer_continue:} at the end of its body;</li>
 *   <li>a C# switch section may not fall through: a Java section that does ends in {@code goto case …} (or
 *   {@code goto default}) to the next one, and the last section in {@code break};</li>
 *   <li>a switch expression is C#'s {@code selector switch { A or B => x, _ => y }}; an arm that is a block with
 *   {@code yield} is a lambda that is called at once: {@code new Func<T>(() => { …; return v; })()};</li>
 *   <li>try-with-resources is {@code using (T r = …)} per resource; a multi-catch is one {@code catch} with a
 *   {@code when} filter;</li>
 *   <li>a local is declared {@code var} where Java says {@code var}, or where its initializer constructs exactly the
 *   declared type ({@code var list = new List<int>()}); with its type otherwise.</li>
 * </ul>
 */
public final class CSharpStatementPrinter {

    private CSharpStatementPrinter() {
    }

    public static OutputBuilder print(Statement s, Qualification q) {
        if (!CSharpContext.printing()) return CSharpContext.scoped(CSharpProgram.NONE, () -> print(s, q));
        // the statement whose nullability facts hold where it starts (CSharpNullability)
        CSharpContext.pushStatement(s);
        try {
            return printLabelled(s, q);
        } finally {
            CSharpContext.popStatement();
        }
    }

    private static OutputBuilder printLabelled(Statement s, Qualification q) {
        String label = s.label();
        if (label == null || s instanceof ExplicitConstructorInvocation) return printStatement(s, q);
        // a labelled statement: goto targets for the labelled break and continue statements aimed at it
        boolean breaks = jumpsTo(s, label, BreakStatement.class);
        boolean continues = jumpsTo(s, label, ContinueStatement.class);
        OutputBuilder b = printStatement(s, q, continues ? label : null);
        if (breaks) b.add(SpaceEnum.NEWLINE).add(text(breakLabel(label) + ":")).add(SpaceEnum.ONE).add(SymbolEnum.SEMICOLON);
        return b;
    }

    private static OutputBuilder printStatement(Statement s, Qualification q) {
        return printStatement(s, q, null);
    }

    /** {@code continueLabel}: a loop's label, when a {@code continue} jumps to the end of its body. */
    private static OutputBuilder printStatement(Statement s, Qualification q, String continueLabel) {
        return switch (s) {
            case Block block -> block(block, q);
            case ReturnStatement rs -> rs.hasNoValue()
                    ? new OutputBuilderImpl().add(KeywordImpl.RETURN).add(SymbolEnum.SEMICOLON)
                    : new OutputBuilderImpl().add(KeywordImpl.RETURN).add(SpaceEnum.ONE)
                            .add(CSharpExpressionPrinter.returned(rs.expression(), q)).add(SymbolEnum.SEMICOLON);
            // an iterator's (maddi#239)
            case YieldReturnStatement yr -> new OutputBuilderImpl().add(text("yield")).add(SpaceEnum.ONE)
                    .add(KeywordImpl.RETURN).add(SpaceEnum.ONE).add(CSharpExpressionPrinter.print(yr.expression(), q))
                    .add(SymbolEnum.SEMICOLON);
            case YieldBreakStatement yb -> new OutputBuilderImpl().add(text("yield")).add(SpaceEnum.ONE)
                    .add(KeywordImpl.BREAK).add(SymbolEnum.SEMICOLON);
            // only in a switch expression's block arm, which is a lambda: its value is the lambda's
            case YieldStatement ys -> new OutputBuilderImpl().add(KeywordImpl.RETURN).add(SpaceEnum.ONE)
                    .add(CSharpExpressionPrinter.print(ys.expression(), q)).add(SymbolEnum.SEMICOLON);
            // an assignment of a field a mapping leaves out (remove): left out too
            case ExpressionAsStatement es when es.expression() instanceof Assignment a
                                               && a.variableTarget() instanceof FieldReference fr
                                               && CSharpContext.libraries().removes(fr.fieldInfo()) -> new OutputBuilderImpl();
            case ExpressionAsStatement es -> new OutputBuilderImpl()
                    .add(CSharpExpressionPrinter.printStatement(es.expression(), q)).add(SymbolEnum.SEMICOLON);
            case LocalVariableCreation lvc when discard(lvc) -> new OutputBuilderImpl().add(text("_"))
                    .add(SymbolEnum.assignment("=")).add(CSharpExpressionPrinter.initializer(
                            lvc.localVariable().assignmentExpression(), lvc.localVariable().parameterizedType(), q))
                    .add(SymbolEnum.SEMICOLON);
            case LocalVariableCreation lvc -> new OutputBuilderImpl().add(declaration(lvc, q)).add(SymbolEnum.SEMICOLON);
            case IfElseStatement ife -> ifElse(ife, q);
            case ThrowStatement ts -> new OutputBuilderImpl().add(KeywordImpl.THROW).add(SpaceEnum.ONE)
                    .add(CSharpExpressionPrinter.print(ts.expression(), q)).add(SymbolEnum.SEMICOLON);
            case WhileStatement ws -> new OutputBuilderImpl().add(KeywordImpl.WHILE).add(SpaceEnum.ONE)
                    .add(parenthesized(ws.expression(), q)).add(SpaceEnum.ONE).add(loopBody(ws.block(), continueLabel, q));
            case DoStatement ds -> new OutputBuilderImpl().add(KeywordImpl.DO).add(SpaceEnum.ONE)
                    .add(loopBody(ds.block(), continueLabel, q)).add(SpaceEnum.ONE).add(KeywordImpl.WHILE)
                    .add(SpaceEnum.ONE).add(parenthesized(ds.expression(), q)).add(SymbolEnum.SEMICOLON);
            case ForEachStatement fe -> forEach(fe, continueLabel, q);
            case ForStatement fs -> forStatement(fs, continueLabel, q);
            case SwitchStatementOldStyle sw -> switchOldStyle(sw, q);
            case SwitchStatementNewStyle sw -> switchNewStyle(sw, q);
            case TryStatement ts -> tryStatement(ts, q);
            case BreakStatement bs -> bs.goToLabel() == null
                    ? new OutputBuilderImpl().add(KeywordImpl.BREAK).add(SymbolEnum.SEMICOLON)
                    : jump(breakLabel(bs.goToLabel()));
            case ContinueStatement cs -> cs.goToLabel() == null
                    ? new OutputBuilderImpl().add(KeywordImpl.CONTINUE).add(SymbolEnum.SEMICOLON)
                    : jump(continueLabel(cs.goToLabel()));
            case EmptyStatement es -> new OutputBuilderImpl().add(SymbolEnum.SEMICOLON);
            // fixed (int* p = &a[0]) { ... }, in an unsafe context (maddi#239)
            case FixedStatement fx -> fixedStatement(fx, q);
            case SynchronizedStatement ss -> new OutputBuilderImpl().add(CSharpKeyword.LOCK).add(SpaceEnum.ONE)
                    .add(parenthesized(ss.expression(), q)).add(SpaceEnum.ONE).add(block(ss.block(), q));
            case AssertStatement as -> assertStatement(as, q);
            // printed in the enclosing type, see CSharpLocalTypes
            case LocalTypeDeclaration ltd -> {
                if (!CSharpLocalTypes.liftable(ltd.typeInfo())) {
                    CSharpContext.message(CSharpPrintCode.LOCAL_CLASS, ltd, ltd.typeInfo().simpleName());
                }
                yield new OutputBuilderImpl();
            }
            default -> {
                CSharpContext.message(CSharpPrintCode.JAVA_FALLBACK, s, s.getClass().getSimpleName());
                yield s.print(q);
            }
        };
    }

    // ---------------------------------------------------------------- blocks

    static OutputBuilder block(Block block, Qualification q) {
        return block(block.statements(), q);
    }

    static OutputBuilder block(List<Statement> statements, Qualification q) {
        List<Statement> own = CstQueries.own(statements);
        CSharpContext.enterScope(CSharpLocals.declaredIn(own));
        try {
            return braces(own.stream().map(st -> print(st, q)).toList());
        } finally {
            CSharpContext.exitScope();
        }
    }

    /** A block whose printed {@code first} statements come before its own: an inner class's {@code this.outer = outer;}. */
    static OutputBuilder block(List<Statement> statements, Supplier<List<OutputBuilder>> first, Qualification q) {
        List<Statement> own = CstQueries.own(statements);
        CSharpContext.enterScope(CSharpLocals.declaredIn(own));
        try {
            List<OutputBuilder> all = new ArrayList<>(first.get());
            own.forEach(st -> all.add(print(st, q)));
            return braces(all);
        } finally {
            CSharpContext.exitScope();
        }
    }

    /** An instance initializer's code in a constructor: its statements, in braces when they declare a local. */
    static List<OutputBuilder> initializer(Block block, Qualification q) {
        List<Statement> own = CstQueries.own(block.statements());
        return CSharpLocals.declaredIn(own).isEmpty() ? own.stream().map(st -> print(st, q)).toList()
                : List.of(block(own, q));
    }

    static OutputBuilder braces(List<OutputBuilder> printed) {
        List<OutputBuilder> nonEmpty = printed.stream().filter(o -> !o.isEmpty()).toList();
        if (nonEmpty.isEmpty()) return new OutputBuilderImpl().add(SymbolEnum.LEFT_BRACE).add(SymbolEnum.RIGHT_BRACE);
        return nonEmpty.stream().collect(OutputBuilderImpl.joining(SpaceEnum.NEWLINE, SymbolEnum.LEFT_BRACE,
                SymbolEnum.RIGHT_BRACE, GuideImpl.generatorForBlock()));
    }

    /** A loop body; with the target of a labelled {@code continue} as its last statement. */
    private static OutputBuilder loopBody(Block body, String continueLabel, Qualification q) {
        return loopBody(body, continueLabel, q, null);
    }

    /** {@code prefix}: a first statement, printed in the body's scope. */
    private static OutputBuilder loopBody(Block body, String continueLabel, Qualification q,
                                          Supplier<OutputBuilder> prefix) {
        if (continueLabel == null && prefix == null) return block(body, q);
        List<Statement> own = CstQueries.own(body.statements());
        CSharpContext.enterScope(CSharpLocals.declaredIn(own));
        try {
            List<OutputBuilder> printed = new ArrayList<>();
            if (prefix != null) printed.add(prefix.get());
            own.forEach(st -> printed.add(print(st, q)));
            if (continueLabel != null) {
                printed.add(new OutputBuilderImpl().add(text(continueLabel(continueLabel) + ":")).add(SpaceEnum.ONE)
                        .add(SymbolEnum.SEMICOLON));
            }
            return braces(printed);
        } finally {
            CSharpContext.exitScope();
        }
    }

    private static OutputBuilder ifElse(IfElseStatement ife, Qualification q) {
        OutputBuilder b = new OutputBuilderImpl().add(KeywordImpl.IF).add(SpaceEnum.ONE)
                .add(parenthesized(ife.expression(), q)).add(SpaceEnum.ONE).add(block(ife.block(), q));
        if (ife.elseBlock() != null && !ife.elseBlock().isEmpty()) {
            b.add(SpaceEnum.ONE).add(KeywordImpl.ELSE).add(SpaceEnum.ONE);
            List<Statement> elseStatements = CstQueries.own(ife.elseBlock().statements());
            // else { if … } is else if …
            if (elseStatements.size() == 1 && elseStatements.getFirst() instanceof IfElseStatement chained
                && chained.label() == null) {
                b.add(ifElse(chained, q));
            } else {
                b.add(block(ife.elseBlock(), q));
            }
        }
        return b;
    }

    // ---------------------------------------------------------------- locals and loops

    /** {@code int a = 1, b}, {@code var list = new List<int>()}: a declaration without its semicolon. */
    /**
     * Java's {@code var _ = expr;}: C#'s discard, {@code _ = expr;}. Declared, {@code var _} would be a local named
     * {@code _} for the whole block, which every other {@code _} in it then clashes with (CS0136, maddi#237).
     */
    private static boolean discard(LocalVariableCreation lvc) {
        Expression init = lvc.localVariable().assignmentExpression();
        return lvc.otherLocalVariables().isEmpty() && lvc.localVariable().isUnnamed() && init != null && !init.isEmpty();
    }

    static OutputBuilder declaration(LocalVariableCreation lvc, Qualification q) {
        LocalVariable lv = lvc.localVariable();
        OutputBuilder b = new OutputBuilderImpl();
        ParameterizedType stored = lvc.otherLocalVariables().isEmpty() ? declaredRaw(lv) : null;
        if (stored == null) stored = conditionalType(lvc);
        ParameterizedType type = stored != null ? stored : lv.parameterizedType();
        // ref T x = ref e, ref readonly T x = ref e: an alias of a location (maddi#239)
        String ref = switch (lv.passing()) {
            case REF, OUT -> "ref ";
            case IN -> "ref readonly ";
            default -> "";
        };
        // an enum's or a struct's local that a null reaches: X? (CSharpValueNulls), never var, which would be X
        boolean nullValue = lvc.localVariableStream().anyMatch(CSharpValueNulls::nullable);
        b.add(text(ref + ((implicitlyTyped(lvc) || CSharpTypeName.mentionsAnonymous(type)) && !nullValue ? "var"
                : CSharpValueNulls.declared(nullValue, type, local(type, q))))).add(SpaceEnum.ONE);
        return b.add(lvc.localVariableStream().map(v -> {
            OutputBuilder d = new OutputBuilderImpl().add(text(CSharpContext.declare(v.simpleName())));
            CSharpNullability.declared(lvc, v);
            Expression init = v.assignmentExpression();
            if (init != null && !init.isEmpty() && !ref.isEmpty()) {
                return d.add(SymbolEnum.assignment("=")).add(text("ref")).add(SpaceEnum.ONE)
                        .add(CSharpExpressionPrinter.print(init, q));
            }
            if (init != null && !init.isEmpty()) {
                d.add(SymbolEnum.assignment("=")).add(CSharpNullability.initializer(lvc, v, init,
                        CSharpExpressionPrinter.initializer(init, CSharpValueNulls.target(v == lv ? type
                                : v.parameterizedType(), nullValue), q)));
            }
            return d;
        }).collect(OutputBuilderImpl.joining(SymbolEnum.COMMA)));
    }

    /** The type, with type arguments, that C# declares a raw local with; null where it is declared as Java has it. */
    static ParameterizedType declaredRaw(LocalVariable lv) {
        ParameterizedType stored = storedArrayType(lv);
        return stored != null ? stored : rawFromInitializer(lv);
    }

    /**
     * A raw local of a program type initialized with the type's arguments, {@code QuadFunction[] mappings =
     * Arrays.copyOf(leftMappings, n)} of a {@code QuadFunction<A, B, C, D, Object>[]}: declared as the initializer
     * is, which Java's raw local took unchecked; C# has no raw type, and {@code IQuadFunction<object, …>[]} takes
     * neither the initializer nor what the local then goes into. Null when the local is not such a raw one.
     */
    static ParameterizedType rawFromInitializer(LocalVariable lv) {
        ParameterizedType declared = lv.parameterizedType();
        Expression init = lv.assignmentExpression();
        if (declared == null || declared.typeInfo() == null || !declared.parameters().isEmpty()
            || declared.typeInfo().typeParameters().isEmpty() || init == null || init.isEmpty()) {
            return null;
        }
        ParameterizedType actual = CSharpExpressionPrinter.unwrap(init).parameterizedType();
        // Iterator iter = new DatasetIterator() of an Iterator<Map.Entry<String, String>> (iText styled-xml-parser's
        // jsoup Attributes.Dataset): the supertype as the initializer's type has it (CS0029)
        if (actual != null && actual.arrays() == 0 && declared.arrays() == 0 && actual.typeInfo() != null
            && !declared.typeInfo().equals(actual.typeInfo())) {
            actual = CstSupertypes.asSeen(actual, declared.typeInfo());
        }
        if (actual == null || actual.arrays() != declared.arrays() || !declared.typeInfo().equals(actual.typeInfo())
            || actual.parameters().size() != declared.typeInfo().typeParameters().size()
            || !CSharpExpressionPrinter.writable(actual, List.of())) {
            return null;
        }
        return actual;
    }

    /**
     * A raw array local created raw, {@code var moves = new Move[n]}, whose elements the method stores are all of one
     * type with arguments, {@code moves[i] = node.getMove()} of a {@code Move<Solution_>}: that type's array, which C#
     * declares and creates, {@code new IMove<Solution_>[n]}, not {@code IMove<object>[]}. Null otherwise.
     */
    static ParameterizedType storedArrayType(LocalVariable lv) {
        ParameterizedType declared = lv.parameterizedType();
        Expression init = lv.assignmentExpression();
        if (declared == null || declared.arrays() != 1 || declared.typeInfo() == null || !declared.parameters().isEmpty()
            || declared.typeInfo().typeParameters().isEmpty()
            || !(init != null && CSharpExpressionPrinter.unwrap(init) instanceof ConstructorCall cc)
            || cc.anonymousClass() != null || cc.parameterizedType().arrays() != 1) {
            return null;
        }
        var method = CSharpContext.currentMethod();
        if (method == null || method.methodBody() == null) return null;
        Set<ParameterizedType> types = new HashSet<>();
        boolean[] other = {false};
        method.methodBody().visit((Element e) -> {
            if (e instanceof Assignment a && a.variableTarget() instanceof DependentVariable dv
                && lv.equals(dv.arrayVariable())) {
                Expression value = CSharpExpressionPrinter.unwrap(a.value());
                if (value instanceof NullConstant) return true;
                ParameterizedType t = seenHere(value);
                if (t == null || t.arrays() != 0 || !declared.typeInfo().equals(t.typeInfo())) other[0] = true;
                else types.add(t);
            }
            return !other[0];
        });
        if (other[0] || types.size() != 1) return null;
        ParameterizedType element = types.iterator().next();
        if (element.parameters().size() != declared.typeInfo().typeParameters().size()
            || !CSharpExpressionPrinter.writable(element, List.of()) || !CSharpExpressionPrinter.ownTypeParameters(element)) {
            return null;
        }
        return declared.withParameters(element.parameters());
    }

    /**
     * A value's type as the current type sees it: {@code rightMappings[i]} of a superclass's
     * {@code Function<Right_, Object>[]} field is a {@code Function<B, Object>} in a class that extends it with
     * {@code B}.
     */
    private static ParameterizedType seenHere(Expression value) {
        ParameterizedType t = value.parameterizedType();
        if (t == null || !(value instanceof VariableExpression ve)) return t;
        var v = ve.variable();
        while (v instanceof DependentVariable dv) v = dv.arrayVariable();
        TypeInfo current = CSharpContext.currentType();
        if (!(v instanceof FieldReference fr) || current == null) return t;
        TypeInfo owner = fr.fieldInfo().owner();
        if (owner == null || owner.equals(current) || owner.typeParameters().isEmpty()) return t;
        ParameterizedType seen = CstSupertypes.asSeen(current, owner);
        return seen == null ? t : CstSupertypes.substitute(t, CstSupertypes.typeArguments(seen));
    }

    /**
     * A local's declared type. With C#'s nullable reference types enabled ({@link CSharpFacts#nullabilityAnalysed}) a
     * reference type is {@code T?}, as {@code var}'s is: the compiler follows its null state through the flow, so that
     * the declaration does not have to know it.
     */
    private static String local(ParameterizedType pt, Qualification q) {
        boolean nullable = CSharpContext.program().facts().nullabilityAnalysed();
        String own = CSharpWildcardInterfaces.ownUse(pt, q);
        if (own != null) return nullable ? own + "?" : own;
        return CSharpTypeName.declared(pt, false, nullable ? NullableState.NULLABLE : NullableState.UNSPECIFIED, q);
    }

    /**
     * Java's common type of a conditional's branches, as C# can declare it: without wildcards, which C# would write as
     * {@code object} arguments the branches do not convert to, and not {@code object} for branches of the program, an
     * intersection type whose members the code uses.
     */
    private static boolean writableCommonType(ParameterizedType type, Expression init) {
        if (type == null || containsWildcard(type)) return false;
        // what C# writes as object: Object, and a type without a TypeInfo, the intersection Named & Sized as the front
        // end may give it (a gate run had it, where a local run has Object)
        boolean object = type.isJavaLangObject() || type.typeInfo() == null && !type.isTypeParameter();
        if (!object) return true;
        Set<ParameterizedType> types = new HashSet<>();
        collectBranchTypes(CSharpExpressionPrinter.unwrap(init), types);
        return types.stream().noneMatch(t -> t.typeInfo() != null && CSharpNames.translated(t.typeInfo()));
    }

    /**
     * A var of a conditional whose branches' common type C# cannot write as Java has it, declared as C# can: a wildcard
     * use as its wildcard interface, {@code IExists<A> node = joiners ? … : …} for an {@code Exists<A, ?>}; an
     * intersection, {@code Named & Sized}, as the one of its types that declares every member the code calls on the
     * variable. Null otherwise, and when the common type is writable as it is.
     */
    static ParameterizedType conditionalType(LocalVariableCreation lvc) {
        if (!lvc.isVar() || !lvc.otherLocalVariables().isEmpty()) return null;
        LocalVariable lv = lvc.localVariable();
        Expression init = lv.assignmentExpression();
        if (init == null || init.isEmpty() || !branchesDiffer(init)) return null;
        ParameterizedType type = lv.parameterizedType();
        if (type == null || writableCommonType(type, init)) return null;
        if (wildcardOnlyWhereRemoved(type)) return type;
        return intersectionMember(lv, init);
    }

    /** A var whose conditional's common type is a wildcard use ({@link #conditionalType}): the analysis counts it. */
    static boolean conditionalWildcard(LocalVariableCreation lvc) {
        if (!lvc.isVar() || !lvc.otherLocalVariables().isEmpty()) return false;
        LocalVariable lv = lvc.localVariable();
        Expression init = lv.assignmentExpression();
        ParameterizedType type = lv.parameterizedType();
        return init != null && !init.isEmpty() && type != null && containsWildcard(type) && branchesDiffer(init);
    }

    /** {@code Exists<A, ?>}: the wildcards are where the wildcard interface removed the type parameters, unbound. */
    private static boolean wildcardOnlyWhereRemoved(ParameterizedType type) {
        TypeInfo t = type.typeInfo();
        if (t == null || type.arrays() != 0 || !CSharpWildcardInterfaces.isWildcardUse(type)
            || type.parameters().size() != t.typeParameters().size()) {
            return false;
        }
        List<io.codelaser.maddi.cst.api.info.TypeParameter> removed = CSharpWildcardInterfaces.removed(t);
        for (int i = 0; i < type.parameters().size(); i++) {
            ParameterizedType a = type.parameters().get(i);
            if (a.wildcard() != null) {
                if (!removed.contains(t.typeParameters().get(i))) return false;
            } else if (containsWildcard(a)) {
                return false;
            }
        }
        return true;
    }

    /**
     * The branches' common supertype, of the program, that declares every method the enclosing method calls on
     * {@code lv}, which is used only so; the most specific such, first by the first branch's supertypes, breadth
     * first. Null when there is none.
     */
    private static ParameterizedType intersectionMember(LocalVariable lv, Expression init) {
        Set<ParameterizedType> branches = new HashSet<>();
        collectBranchTypes(CSharpExpressionPrinter.unwrap(init), branches);
        List<ParameterizedType> types = new ArrayList<>(branches);
        if (types.isEmpty() || types.stream().anyMatch(t -> t.typeInfo() == null || t.arrays() != 0)) return null;
        MethodInfo method = CSharpContext.currentMethod();
        if (method == null || method.methodBody() == null) return null;
        List<TypeInfo> called = new ArrayList<>();
        boolean[] otherUse = {false};
        method.methodBody().visit((Element e) -> {
            if (e instanceof MethodCall mc && mc.object() != null
                && CSharpExpressionPrinter.unwrap(mc.object()) instanceof VariableExpression ve && lv.equals(ve.variable())) {
                called.add(mc.methodInfo().typeInfo());
                mc.parameterExpressions().forEach(a -> a.visit((Element x) -> {
                    if (x instanceof VariableExpression v && lv.equals(v.variable())) otherUse[0] = true;
                    return true;
                }));
                return false;
            }
            if (e instanceof VariableExpression ve && lv.equals(ve.variable())) otherUse[0] = true;
            return true;
        });
        if (otherUse[0] || called.isEmpty()) return null;
        List<ParameterizedType> candidates = new ArrayList<>();
        Deque<ParameterizedType> todo = new ArrayDeque<>();
        Set<TypeInfo> seen = new HashSet<>();
        todo.add(types.getFirst());
        while (!todo.isEmpty()) {
            ParameterizedType pt = todo.poll();
            TypeInfo t = pt.typeInfo();
            if (t == null || !seen.add(t) || pt.isJavaLangObject()) continue;
            if (CSharpNames.translated(t) && types.stream().allMatch(b -> pt.equals(CstSupertypes.asSeen(b, t)))) candidates.add(pt);
            Map<io.codelaser.maddi.cst.api.info.TypeParameter, ParameterizedType> map = CstSupertypes.typeArguments(pt);
            if (t.parentClass() != null) todo.add(CstSupertypes.substitute(t.parentClass(), map));
            t.interfacesImplemented().forEach(i -> todo.add(CstSupertypes.substitute(i, map)));
        }
        for (ParameterizedType c : candidates) {
            TypeInfo t = c.typeInfo();
            if (called.stream().allMatch(owner -> owner.equals(t) || CstSupertypes.asSeen(t, owner) != null)) return c;
        }
        return null;
    }

    private static boolean containsWildcard(ParameterizedType t) {
        return t.wildcard() != null || t.parameters().stream().anyMatch(CSharpStatementPrinter::containsWildcard);
    }

    /** A conditional, nested ones too, whose branches are not all of one type. */
    private static boolean branchesDiffer(Expression init) {
        Set<ParameterizedType> types = new HashSet<>();
        collectBranchTypes(CSharpExpressionPrinter.unwrap(init), types);
        return types.size() > 1;
    }

    private static void collectBranchTypes(Expression e, Set<ParameterizedType> types) {
        if (e instanceof InlineConditional ic) {
            collectBranchTypes(CSharpExpressionPrinter.unwrap(ic.ifTrue()), types);
            collectBranchTypes(CSharpExpressionPrinter.unwrap(ic.ifFalse()), types);
        } else if (!(e instanceof NullConstant) && e.parameterizedType() != null) {
            types.add(e.parameterizedType());
        }
    }

    static boolean implicitlyTyped(LocalVariableCreation lvc) {
        if (!lvc.otherLocalVariables().isEmpty()) return false;
        LocalVariable lv = lvc.localVariable();
        Expression init = lv.assignmentExpression();
        if (init == null || init.isEmpty() || init instanceof EmptyExpression) return false;
        // var style = Style.AND is a Style in C#, where Java's var is the reference that a Style? is: declared, so that
        // a later style = getStyle() compiles
        // var node = c ? new IndexedNode<A>() : new UnindexedNode<A>() is the branches' common supertype in Java; C#'s
        // var needs one branch to convert to the other (CS0173): declared, the conditional is target-typed
        if (lvc.isVar()) {
            return !CSharpTypeName.valueReference(lv.parameterizedType())
                   && !(branchesDiffer(init) && writableCommonType(lv.parameterizedType(), init))
                   && conditionalType(lvc) == null;
        }
        // Map.Entry<K, V> e = map.floorEntry(k): a JavaEntry, null when there is none; a KeyValuePair cannot be
        if (CSharpExpressionPrinter.unwrap(init) instanceof MethodCall mc && CSharpBcl.navigationEntry(mc.methodInfo())) {
            return true;
        }
        return CSharpExpressionPrinter.unwrap(init) instanceof ConstructorCall cc && cc.anonymousClass() == null
               && cc.parameterizedType().arrays() == 0
               && Objects.equals(cc.parameterizedType(), lv.parameterizedType());
    }

    private static OutputBuilder forEach(ForEachStatement fe, String continueLabel, Qualification q) {
        // the collection is outside the loop variable's scope
        OutputBuilder collection = CSharpNullability.mayBeNull(fe.expression())
                ? CSharpNullability.dereferenced(fe.expression(), q) : CSharpExpressionPrinter.print(fe.expression(), q);
        CSharpContext.enterScope(Set.of());
        try {
            LocalVariable lv = fe.initializer().localVariable();
            if (assigns(fe.block(), lv.simpleName())) {
                // C#'s iteration variable is read-only: the body works on a copy
                String type = fe.initializer().isVar() ? "var" : CSharpTypeName.of(lv.parameterizedType(), q);
                String item = CSharpContext.declare(lv.simpleName() + "Item");
                CSharpNullability.declared(fe, lv);
                return new OutputBuilderImpl().add(CSharpKeyword.FOREACH).add(SpaceEnum.ONE)
                        .add(SymbolEnum.LEFT_PARENTHESIS).add(text(type + " " + item)).add(SpaceEnum.ONE)
                        .add(CSharpKeyword.IN).add(SpaceEnum.ONE).add(collection)
                        .add(SymbolEnum.RIGHT_PARENTHESIS).add(SpaceEnum.ONE)
                        .add(loopBody(fe.block(), continueLabel, q, () -> new OutputBuilderImpl()
                                .add(text(type + " " + CSharpContext.declare(lv.simpleName())))
                                .add(SymbolEnum.assignment("=")).add(text(item)).add(SymbolEnum.SEMICOLON)));
            }
            return new OutputBuilderImpl().add(CSharpKeyword.FOREACH).add(SpaceEnum.ONE)
                    .add(SymbolEnum.LEFT_PARENTHESIS).add(forEachVariable(fe, q)).add(SpaceEnum.ONE)
                    .add(CSharpKeyword.IN).add(SpaceEnum.ONE).add(collection)
                    .add(SymbolEnum.RIGHT_PARENTHESIS).add(SpaceEnum.ONE).add(loopBody(fe.block(), continueLabel, q));
        } finally {
            CSharpContext.exitScope();
        }
    }

    /** The block assigns the local variable {@code name}. */
    private static boolean assigns(Block block, String name) {
        boolean[] found = {false};
        block.visit((Element e) -> {
            if (e instanceof Assignment a
                && a.variableTarget() instanceof LocalVariable target && target.simpleName().equals(name)) {
                found[0] = true;
            }
            return !found[0];
        });
        return found[0];
    }

    private static OutputBuilder forEachVariable(ForEachStatement fe, Qualification q) {
        LocalVariable lv = fe.initializer().localVariable();
        String type = fe.initializer().isVar() ? "var" : CSharpTypeName.of(lv.parameterizedType(), q);
        String name = CSharpContext.declare(lv.simpleName());
        CSharpNullability.declared(fe, lv);
        return text(type + " " + name);
    }

    // its pointer variables in scope in its body only, as a for statement's
    private static OutputBuilder fixedStatement(FixedStatement fx, Qualification q) {
        CSharpContext.enterScope(Set.of());
        try {
            return new OutputBuilderImpl().add(text("fixed")).add(SpaceEnum.ONE).add(SymbolEnum.LEFT_PARENTHESIS)
                    .add(declaration(fx.declaration(), q)).add(SymbolEnum.RIGHT_PARENTHESIS).add(SpaceEnum.ONE)
                    .add(block(fx.block(), q));
        } finally {
            CSharpContext.exitScope();
        }
    }

    private static OutputBuilder forStatement(ForStatement fs, String continueLabel, Qualification q) {
        CSharpContext.enterScope(Set.of());
        try {
            return forStatementInScope(fs, continueLabel, q);
        } finally {
            CSharpContext.exitScope();
        }
    }

    private static OutputBuilder forStatementInScope(ForStatement fs, String continueLabel, Qualification q) {
        OutputBuilder init = fs.initializers().stream().map(e -> switch (e) {
            case LocalVariableCreation lvc -> declaration(lvc, q);
            case Expression x -> CSharpExpressionPrinter.print(x, q);
            default -> text(e.toString());
        }).collect(OutputBuilderImpl.joining(SymbolEnum.COMMA));
        OutputBuilder updates = fs.updaters().stream().map(e -> CSharpExpressionPrinter.printStatement(e, q))
                .collect(OutputBuilderImpl.joining(SymbolEnum.COMMA));
        OutputBuilder b = new OutputBuilderImpl().add(KeywordImpl.FOR).add(SpaceEnum.ONE)
                .add(SymbolEnum.LEFT_PARENTHESIS).add(init).add(SymbolEnum.SEMICOLON);
        if (fs.expression() != null && !fs.expression().isEmpty()) {
            b.add(CSharpExpressionPrinter.condition(fs.expression(), q));
        }
        return b.add(SymbolEnum.SEMICOLON).add(updates).add(SymbolEnum.RIGHT_PARENTHESIS).add(SpaceEnum.ONE)
                .add(loopBody(fs.block(), continueLabel, q));
    }

    // ---------------------------------------------------------------- labels

    // a C# identifier: a front end's generated label, loop$1, has a $ (CSharpNames.name)
    private static String breakLabel(String label) {
        return CSharpNames.name(label + "_break");
    }

    private static String continueLabel(String label) {
        return CSharpNames.name(label + "_continue");
    }

    private static OutputBuilder jump(String target) {
        return new OutputBuilderImpl().add(KeywordImpl.GOTO).add(SpaceEnum.ONE).add(text(target)).add(SymbolEnum.SEMICOLON);
    }

    private static boolean jumpsTo(Statement s, String label, Class<? extends BreakOrContinueStatement> kind) {
        boolean[] found = {false};
        s.visit((Element e) -> {
            if (kind.isInstance(e) && label.equals(((BreakOrContinueStatement) e).goToLabel())) found[0] = true;
            return !found[0];
        });
        return found[0];
    }

    // ---------------------------------------------------------------- switch

    /**
     * Java's sections fall through; C#'s may not. A section whose end can be reached jumps to the next one,
     * {@code goto case X;}, and the last one breaks.
     */
    private static OutputBuilder switchOldStyle(SwitchStatementOldStyle sw, Qualification q) {
        // one C# scope, the switch block, as in Java
        CSharpContext.enterScope(CSharpLocals.declaredIn(sw.block().statements()));
        CSharpContext.selectors().push(sw.expression());
        try {
            return switchOldStyleInScope(sw, q);
        } finally {
            CSharpContext.selectors().pop();
            CSharpContext.exitScope();
        }
    }

    private static OutputBuilder switchOldStyleInScope(SwitchStatementOldStyle sw, Qualification q) {
        List<CstQueries.SwitchGroup> groups = CstQueries.switchGroups(sw);
        // a section fallen into whose label is a pattern, which goto case cannot name: a statement label of its own
        String[] fallenInto = new String[groups.size()];
        for (int i = 1; i < groups.size(); i++) {
            SwitchStatementOldStyle.SwitchLabel first = groups.get(i).labels().getFirst();
            if (!endsInJump(groups.get(i - 1).own()) && enumClassConstant(first.literal()) != null) {
                fallenInto[i] = "case_" + enumClassConstant(first.literal()).name();
            }
        }
        List<OutputBuilder> sections = new ArrayList<>();
        for (int i = 0; i < groups.size(); i++) {
            List<Statement> own = groups.get(i).own();
            List<OutputBuilder> labels = new ArrayList<>();
            groups.get(i).labels().forEach(l -> labels.add(caseLabel(l.literal(), l.patternVariable(),
                    l.whenExpression(), q)));
            List<OutputBuilder> lines = new ArrayList<>();
            if (fallenInto[i] != null) lines.add(text(fallenInto[i] + ": ;"));
            own.forEach(s -> lines.add(print(s, q)));
            if (!endsInJump(own)) {
                if (i + 1 < groups.size()) {
                    SwitchStatementOldStyle.SwitchLabel next = groups.get(i + 1).labels().getFirst();
                    lines.add(isDefault(next.literal())
                            ? new OutputBuilderImpl().add(KeywordImpl.GOTO).add(SpaceEnum.ONE).add(KeywordImpl.DEFAULT)
                                    .add(SymbolEnum.SEMICOLON)
                            : fallenInto[i + 1] != null
                            ? new OutputBuilderImpl().add(KeywordImpl.GOTO).add(SpaceEnum.ONE)
                                    .add(text(fallenInto[i + 1])).add(SymbolEnum.SEMICOLON)
                            : new OutputBuilderImpl().add(KeywordImpl.GOTO).add(SpaceEnum.ONE).add(KeywordImpl.CASE)
                                    .add(SpaceEnum.ONE).add(caseConstant(next.literal(), q)).add(SymbolEnum.SEMICOLON));
                } else {
                    lines.add(new OutputBuilderImpl().add(KeywordImpl.BREAK).add(SymbolEnum.SEMICOLON));
                }
            }
            sections.add(section(labels, lines));
        }
        return switchStatement(sw.expression(), sections, q);
    }

    /** Java's arms are scopes of their own; C#'s sections share the switch block's, where clashes are renamed. */
    private static OutputBuilder switchNewStyle(SwitchStatementNewStyle sw, Qualification q) {
        List<Statement> all = new ArrayList<>();
        for (SwitchEntry entry : sw.entries()) {
            if (entry.statement() instanceof Block block) all.addAll(block.statements());
            else all.add(entry.statement());
        }
        CSharpContext.enterScope(CSharpLocals.declaredIn(all));
        CSharpContext.selectors().push(sw.expression());
        try {
            return switchNewStyleInScope(sw, q);
        } finally {
            CSharpContext.selectors().pop();
            CSharpContext.exitScope();
        }
    }

    private static OutputBuilder switchNewStyleInScope(SwitchStatementNewStyle sw, Qualification q) {
        List<OutputBuilder> sections = new ArrayList<>();
        for (SwitchEntry entry : sw.entries()) {
            Statement body = entry.statement();
            // a block arm's statements are the section's
            List<Statement> statements = body instanceof Block block
                    ? CstQueries.own(block.statements()) : List.of(body);
            // the labels first: they declare the pattern variable the statements use, case IMethodSymbol method2
            // (Jint's ParseContext, where each arm's is called method)
            List<OutputBuilder> labels = entryLabels(entry, q);
            List<OutputBuilder> lines = new ArrayList<>(statements.stream().map(s -> print(s, q)).toList());
            if (!endsInJump(statements)) lines.add(new OutputBuilderImpl().add(KeywordImpl.BREAK).add(SymbolEnum.SEMICOLON));
            sections.add(section(labels, lines));
        }
        return switchStatement(sw.expression(), sections, q);
    }

    /** The labels, and the statements indented under them. */
    private static OutputBuilder section(List<OutputBuilder> labels, List<OutputBuilder> statements) {
        OutputBuilder b = labels.stream().collect(OutputBuilderImpl.joining(SpaceEnum.ONE));
        List<OutputBuilder> nonEmpty = statements.stream().filter(o -> !o.isEmpty()).toList();
        if (nonEmpty.isEmpty()) return b;
        return b.add(SpaceEnum.ONE).add(nonEmpty.stream().collect(OutputBuilderImpl.joining(SpaceEnum.NEWLINE, GuideImpl.generatorForBlock())));
    }

    private static OutputBuilder switchStatement(Expression selector, List<OutputBuilder> sections, Qualification q) {
        return new OutputBuilderImpl().add(KeywordImpl.SWITCH).add(SpaceEnum.ONE).add(parenthesized(selector, q))
                .add(SpaceEnum.ONE).add(sections.stream().collect(OutputBuilderImpl.joining(SpaceEnum.NEWLINE,
                        SymbolEnum.LEFT_BRACE, SymbolEnum.RIGHT_BRACE, GuideImpl.generatorForBlock())));
    }

    private static List<OutputBuilder> entryLabels(SwitchEntry entry, Qualification q) {
        List<Expression> conditions = entry.conditions();
        // a pattern's arm, case Field field ->, has no condition
        if (entry.patternVariable() != null) {
            return List.of(caseLabel(entry, q));
        }
        if (conditions.isEmpty() || conditions.stream().allMatch(CSharpStatementPrinter::isDefault)) {
            return List.of(new OutputBuilderImpl().add(KeywordImpl.DEFAULT).add(SymbolEnum.COLON_LABEL));
        }
        return conditions.stream().map(c -> caseLabel(c, entry.patternVariable(), entry.whenExpression(), q)).toList();
    }

    /** {@code case X:}, {@code case T t when (c):}, {@code default:}. */
    private static OutputBuilder caseLabel(Expression literal, RecordPattern pattern, Expression when, Qualification q) {
        if (isDefault(literal) && pattern == null) {
            return new OutputBuilderImpl().add(KeywordImpl.DEFAULT).add(SymbolEnum.COLON_LABEL);
        }
        OutputBuilder b = new OutputBuilderImpl().add(KeywordImpl.CASE).add(SpaceEnum.ONE)
                .add(pattern != null ? pattern(pattern, q) : caseConstant(literal, q));
        if (when != null && !when.isEmpty()) {
            b.add(SpaceEnum.ONE).add(CSharpKeyword.WHEN).add(SpaceEnum.ONE).add(CSharpExpressionPrinter.print(when, q));
        }
        return b.add(SymbolEnum.COLON_LABEL);
    }

    private static OutputBuilder pattern(RecordPattern pattern, Qualification q) {
        if (pattern.localVariable() != null) {
            // a type pattern is of the underlying type, int, not int?
            return text(CSharpTypeName.pattern(pattern.localVariable().parameterizedType(), q) + " "
                        + CSharpContext.declare(pattern.localVariable().simpleName()));
        }
        String deconstructed = CSharpExpressionPrinter.recordPattern(pattern, null, q);
        if (deconstructed != null) return text(deconstructed);
        CSharpContext.message(CSharpPrintCode.SWITCH_FORM, null, "record pattern");
        return text(CSharpTypeName.of(pattern.parameterizedType(), q));
    }

    /** A case constant; Java's unqualified enum constant {@code RED} is C#'s {@code Color.Red}. */
    private static OutputBuilder caseConstant(Expression literal, Qualification q) {
        Expression selector = CSharpContext.selectors().peek();
        if (literal instanceof IntConstant ic && selector != null && selector.parameterizedType() != null
            && selector.parameterizedType().typeInfo() != null && selector.parameterizedType().arrays() == 0
            && "char".equals(selector.parameterizedType().typeInfo().simpleName())) {
            // case 0x8: on a char is C#'s case '\b':
            return text(CSharpExpressionPrinter.charLiteral((char) ic.constant().intValue()));
        }
        FieldInfo enumClassConstant = enumClassConstant(literal);
        if (enumClassConstant != null) {
            // an enum C# declares as a class has no constants: its instance's Name, the Java constant's (CS9135)
            return text("{ Name: \"" + enumClassConstant.name() + "\" }");
        }
        if (literal instanceof VariableExpression ve && ve.variable() instanceof FieldReference fr
            && CSharpNames.isEnumConstant(fr.fieldInfo())) {
            return text(CSharpTypeName.nameInExpression(fr.fieldInfo().owner(), q) + "." + CSharpNames.field(fr.fieldInfo()));
        }
        if (literal instanceof TypeExpression te) {
            // case String s -> without a variable: a type pattern
            return text(CSharpTypeName.of(te.parameterizedType(), q));
        }
        return CSharpExpressionPrinter.print(literal, q);
    }

    /** A constant of an enum C# declares as a class, whose case is a pattern; null for any other label. */
    private static FieldInfo enumClassConstant(Expression literal) {
        if (literal instanceof VariableExpression ve && ve.variable() instanceof FieldReference fr
            && CSharpNames.isEnumConstant(fr.fieldInfo()) && CSharpNames.translated(fr.fieldInfo().owner())
            && !CSharpNames.simpleEnum(fr.fieldInfo().owner())) {
            return fr.fieldInfo();
        }
        return null;
    }

    private static boolean isDefault(Expression literal) {
        return literal == null || literal.isEmpty() || literal instanceof EmptyExpression;
    }

    /** Control cannot reach the end of these statements. Conservative: a {@code break;} too many is only a warning. */
    private static boolean endsInJump(List<Statement> statements) {
        if (statements.isEmpty()) return false;
        Statement last = statements.getLast();
        return last instanceof BreakStatement || last instanceof ContinueStatement || last instanceof ReturnStatement
               || last instanceof ThrowStatement || last instanceof YieldStatement
               || last instanceof Block b && b.label() == null && endsInJump(b.statements())
               || last instanceof IfElseStatement ife && ife.elseBlock() != null && !ife.elseBlock().isEmpty()
                  && endsInJump(ife.block().statements()) && endsInJump(ife.elseBlock().statements());
    }

    /** {@code selector switch { A or B => x, _ => y }}. */
    static OutputBuilder switchExpression(SwitchExpression se, Qualification q) {
        List<OutputBuilder> arms = new ArrayList<>();
        CSharpContext.selectors().push(se.selector());
        try {
            for (SwitchEntry entry : se.entries()) {
                CSharpContext.enterScope(Set.of()); // an arm's pattern variable is the arm's
                try {
                    arms.add(switchArm(entry, se.parameterizedType(), q));
                } finally {
                    CSharpContext.exitScope();
                }
            }
        } finally {
            CSharpContext.selectors().pop();
        }
        return new OutputBuilderImpl().add(CSharpExpressionPrinter.receiver(se.selector(), q)).add(SpaceEnum.ONE)
                .add(KeywordImpl.SWITCH).add(SpaceEnum.ONE).add(arms.stream().collect(OutputBuilderImpl.joining(
                        SymbolEnum.COMMA, SymbolEnum.LEFT_BRACE, SymbolEnum.RIGHT_BRACE, GuideImpl.generatorForBlock())));
    }

    /** {@code A or B when (c) => value}. */
    private static OutputBuilder switchArm(SwitchEntry entry, ParameterizedType type, Qualification q) {
        OutputBuilder head;
        List<Expression> conditions = entry.conditions();
        if (entry.patternVariable() != null) {
            // a record pattern's arm has no condition
            head = entryPattern(entry, q);
        } else if (conditions.isEmpty() || conditions.stream().allMatch(CSharpStatementPrinter::isDefault)) {
            head = text("_");
        } else {
            head = joinOr(conditions, q);
        }
        if (entry.whenExpression() != null && !entry.whenExpression().isEmpty()) {
            head.add(SpaceEnum.ONE).add(CSharpKeyword.WHEN).add(SpaceEnum.ONE)
                    .add(CSharpExpressionPrinter.print(entry.whenExpression(), q));
        }
        return new OutputBuilderImpl().add(head).add(SymbolEnum.binaryOperator("=>"))
                .add(armValue(entry.statement(), type, q));
    }

    /** {@code case T t when (c):} for a pattern arm, every pattern of the label included. */
    private static OutputBuilder caseLabel(SwitchEntry entry, Qualification q) {
        OutputBuilder b = new OutputBuilderImpl().add(KeywordImpl.CASE).add(SpaceEnum.ONE).add(entryPattern(entry, q));
        if (entry.whenExpression() != null && !entry.whenExpression().isEmpty()) {
            b.add(SpaceEnum.ONE).add(CSharpKeyword.WHEN).add(SpaceEnum.ONE)
                    .add(CSharpExpressionPrinter.print(entry.whenExpression(), q));
        }
        return b.add(SymbolEnum.COLON_LABEL);
    }

    /**
     * The pattern of an arm. A label with several patterns ({@code case String _, Integer _ ->}, JEP 456) is C#'s
     * {@code or} pattern, {@code string or int}: printing the first alone compiled and no longer matched an Integer.
     * Java allows several patterns only when none binds a variable, and C# allows none under {@code or}, so each
     * type pattern is written as its type alone.
     */
    private static OutputBuilder entryPattern(SwitchEntry entry, Qualification q) {
        if (entry.otherPatterns().isEmpty()) return pattern(entry.patternVariable(), q);
        OutputBuilder b = new OutputBuilderImpl();
        List<RecordPattern> all = new ArrayList<>();
        all.add(entry.patternVariable());
        all.addAll(entry.otherPatterns());
        for (int i = 0; i < all.size(); i++) {
            if (i > 0) b.add(SpaceEnum.ONE).add(text("or")).add(SpaceEnum.ONE);
            RecordPattern p = all.get(i);
            b.add(p.localVariable() != null
                    ? text(CSharpTypeName.pattern(p.localVariable().parameterizedType(), q))
                    : pattern(p, q));
        }
        return b;
    }

    private static OutputBuilder joinOr(List<Expression> conditions, Qualification q) {
        OutputBuilder b = new OutputBuilderImpl();
        for (int i = 0; i < conditions.size(); i++) {
            if (i > 0) b.add(SpaceEnum.ONE).add(text("or")).add(SpaceEnum.ONE);
            b.add(caseConstant(conditions.get(i), q));
        }
        return b;
    }

    /**
     * An arm's value: the expression, a throw expression, or a block as a lambda called at once. The expression
     * converted to the switch's type, as a conditional's branches are: {@code new DepthFirstNodeComparator<>(…)} of a
     * {@code Comparator<…>} switch is the method group of its {@code Compare}.
     */
    private static OutputBuilder armValue(Statement statement, ParameterizedType type, Qualification q) {
        if (statement instanceof ExpressionAsStatement eas) return armExpression(eas.expression(), type, q);
        if (statement instanceof ThrowStatement ts) {
            return new OutputBuilderImpl().add(KeywordImpl.THROW).add(SpaceEnum.ONE)
                    .add(CSharpExpressionPrinter.print(ts.expression(), q));
        }
        if (statement instanceof Block block) {
            List<Statement> statements = CstQueries.own(block.statements());
            if (statements.size() == 1 && statements.getFirst() instanceof YieldStatement ys) {
                return armExpression(ys.expression(), type, q);
            }
            if (statements.size() == 1 && statements.getFirst() instanceof ThrowStatement ts) {
                return armValue(ts, type, q);
            }
            CSharpContext.using("System");
            return new OutputBuilderImpl().add(KeywordImpl.NEW).add(SpaceEnum.ONE)
                    .add(text("Func<" + CSharpTypeName.of(type, q) + ">")).add(SymbolEnum.LEFT_PARENTHESIS)
                    .add(SymbolEnum.OPEN_CLOSE_PARENTHESIS).add(SymbolEnum.binaryOperator("=>"))
                    .add(block(statements, q)).add(SymbolEnum.RIGHT_PARENTHESIS).add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
        }
        CSharpContext.message(CSharpPrintCode.SWITCH_FORM, statement, CSharpContext.describe(statement));
        return statement.print(q);
    }

    private static OutputBuilder armExpression(Expression value, ParameterizedType type, Qualification q) {
        return CSharpExpressionPrinter.converted(value, type, q);
    }

    // ---------------------------------------------------------------- try

    private static OutputBuilder tryStatement(TryStatement ts, Qualification q) {
        OutputBuilder body = ts.resources().isEmpty() ? block(ts.block(), q) : using(ts, q);
        boolean plain = ts.catchClauses().isEmpty() && (ts.finallyBlock() == null || ts.finallyBlock().isEmpty());
        if (!ts.resources().isEmpty() && plain) return body;
        if (!ts.resources().isEmpty()) body = braces(List.of(body));

        OutputBuilder b = new OutputBuilderImpl().add(KeywordImpl.TRY).add(SpaceEnum.ONE).add(body);
        for (TryStatement.CatchClause cc : ts.catchClauses()) {
            CSharpContext.enterScope(Set.of());
            try {
                b.add(catchClause(cc, q));
            } finally {
                CSharpContext.exitScope();
            }
        }
        if (ts.finallyBlock() != null && !ts.finallyBlock().isEmpty()) {
            b.add(SpaceEnum.ONE).add(KeywordImpl.FINALLY).add(SpaceEnum.ONE).add(block(ts.finallyBlock(), q));
        }
        return b;
    }

    /** {@code catch (T e) { … }}; {@code catch (Exception e) when (e is A || e is B) { … }} for a multi-catch. */
    private static OutputBuilder catchClause(TryStatement.CatchClause cc, Qualification q) {
        OutputBuilder b = new OutputBuilderImpl();
        String variable = CSharpContext.declare(cc.catchVariable().simpleName());
        List<ParameterizedType> types = cc.exceptionTypes();
        b.add(SpaceEnum.ONE).add(KeywordImpl.CATCH).add(SpaceEnum.ONE).add(SymbolEnum.LEFT_PARENTHESIS);
        if (types.size() == 1) {
            b.add(text(CSharpTypeName.of(types.getFirst(), q) + " " + variable)).add(SymbolEnum.RIGHT_PARENTHESIS);
        } else {
            // catch (A | B e): one clause, filtered
            CSharpContext.using("System");
            b.add(text("Exception " + variable)).add(SymbolEnum.RIGHT_PARENTHESIS).add(SpaceEnum.ONE)
                    .add(CSharpKeyword.WHEN).add(SpaceEnum.ONE).add(SymbolEnum.LEFT_PARENTHESIS)
                    .add(text(types.stream().map(t -> variable + " is " + CSharpTypeName.of(t, q))
                            .reduce((x, y) -> x + " || " + y).orElse("true")))
                    .add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        return b.add(SpaceEnum.ONE).add(block(cc.block(), q));
    }

    /** {@code using (T a = …) using (U b = …) { body }}: disposed in reverse order, as Java closes its resources. */
    private static OutputBuilder using(TryStatement ts, Qualification q) {
        CSharpContext.enterScope(Set.of());
        try {
            return usingInScope(ts, q);
        } finally {
            CSharpContext.exitScope();
        }
    }

    private static OutputBuilder usingInScope(TryStatement ts, Qualification q) {
        OutputBuilder b = new OutputBuilderImpl();
        for (Statement resource : ts.resources()) {
            b.add(CSharpKeyword.USING).add(SpaceEnum.ONE).add(SymbolEnum.LEFT_PARENTHESIS);
            if (resource instanceof LocalVariableCreation lvc) b.add(declaration(lvc, q));
            else if (resource instanceof ExpressionAsStatement eas) b.add(CSharpExpressionPrinter.print(eas.expression(), q));
            else b.add(print(resource, q));
            b.add(SymbolEnum.RIGHT_PARENTHESIS).add(SpaceEnum.NEWLINE);
        }
        return b.add(block(ts.block(), q));
    }

    // ---------------------------------------------------------------- the rest

    private static OutputBuilder assertStatement(AssertStatement as, Qualification q) {
        CSharpContext.using("System.Diagnostics");
        OutputBuilder args = new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS)
                .add(CSharpExpressionPrinter.print(as.expression(), q));
        Expression message = as.message();
        if (message != null && !message.isEmpty()) {
            args.add(SymbolEnum.COMMA);
            ParameterizedType type = message.parameterizedType();
            if (type != null && type.arrays() == 0 && type.isJavaLangString()) {
                args.add(CSharpExpressionPrinter.print(message, q));
            } else {
                // Java's message is any value, String.valueOf'd
                CSharpContext.using("System");
                args.add(text("Convert.ToString")).add(SymbolEnum.LEFT_PARENTHESIS)
                        .add(CSharpExpressionPrinter.print(message, q)).add(SymbolEnum.RIGHT_PARENTHESIS);
            }
        }
        return new OutputBuilderImpl().add(text("Debug.Assert")).add(args.add(SymbolEnum.RIGHT_PARENTHESIS))
                .add(SymbolEnum.SEMICOLON);
    }

    private static OutputBuilder parenthesized(Expression e, Qualification q) {
        return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(CSharpExpressionPrinter.condition(e, q))
                .add(SymbolEnum.RIGHT_PARENTHESIS);
    }

    private static OutputBuilder text(String s) {
        return new OutputBuilderImpl().add(new TextImpl(s));
    }
}
