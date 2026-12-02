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

package io.codelaser.maddi.cst.print.kotlin;

import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import io.codelaser.maddi.cst.api.element.Comment;
import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.element.RecordPattern;
import io.codelaser.maddi.cst.api.expression.*;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.info.TypeParameter;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.statement.*;
import io.codelaser.maddi.cst.api.type.NullableState;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.FieldReference;
import io.codelaser.maddi.cst.api.variable.LocalVariable;
import io.codelaser.maddi.cst.api.variable.This;
import io.codelaser.maddi.cst.api.variable.Variable;
import io.codelaser.maddi.cst.impl.element.ElementImpl;
import io.codelaser.maddi.cst.impl.expression.util.PrecedenceEnum;
import io.codelaser.maddi.cst.impl.info.CompilationUnitPrinterImpl;
import io.codelaser.maddi.cst.impl.output.*;
import io.codelaser.maddi.cst.print.translate.CstQueries;

/**
 * Prints a {@link Statement} as Kotlin: no semicolons, {@code val}/{@code var}, and every Java statement form
 * translated. A form this class does not know falls back to the Java {@link Statement#print}.
 * <p>
 * The translations that are not one-to-one:
 * <ul>
 *   <li><b>C-style {@code for}</b>: a range loop ({@code for (i in 0 until n)}) when the loop variable is a counter
 *   nobody else assigns and the bound cannot change; otherwise a {@code while} with the updates at the end of the
 *   body, or, when the body {@code continue}s, a {@code while (true)} that runs the updates at the TOP of every
 *   iteration but the first, so that a {@code continue} still updates. Loop variables live in {@code when { else -> { } }},
 *   the one block Kotlin has that data flow sees through.</li>
 *   <li><b>old-style {@code switch}</b>: a {@code when}. A case that falls through gets the statements of the cases
 *   it falls into, copied; the {@code break} that ends a case disappears; a {@code break} in the middle of one
 *   becomes {@code return@label} out of a {@code run label@{ }} around the {@code when}, because a Kotlin
 *   {@code break} in a {@code when} leaves the enclosing loop.</li>
 *   <li><b>try-with-resources</b> (#104): {@code resource.use { r -> … }}, nested per resource, inside a
 *   {@code try} when there are {@code catch} or {@code finally} clauses (Java closes the resources before they
 *   run, and so does this).</li>
 *   <li><b>multi-catch</b>: one {@code catch} per type, the block repeated.</li>
 * </ul>
 * <p>
 * Comments (#181), as Java's printer places them: a statement's comments before it, the {@code //} on its last line
 * after it, and a block's comments after its last statement before its closing brace; the {@code //} on a body's
 * header line ({@code if (c) // why}) opens the body. Where a statement is not printed as itself, its comments go
 * where its code went, and never disappear:
 * <ul>
 *   <li>folded into a value (an expression body {@code = value}, a lambda's or a {@code when} arm's value): not
 *   folded when comments precede it, a {@code //} after it stays after the value; {@link KotlinApply} does not fold
 *   a statement with comments at all;</li>
 *   <li>written in a declaration's header ({@code super(…)}, a header property's {@code this.x = x}): the first lines
 *   of the body or {@code init} block, which then exists for them;</li>
 *   <li>left out ({@code break} at the end of a {@code when} arm): a line of their own where it was;</li>
 *   <li>copied (a case's statements in each case that falls into it): with each copy;</li>
 *   <li>an {@code else { if … }} whose block or {@code if} carries comments stays that, not {@code else if}.</li>
 * </ul>
 */
public class KotlinStatementPrinter {

    public static OutputBuilder print(Statement s, Qualification q) {
        List<OutputBuilder> lines = lines(s, q);
        if (lines.size() == 1) return lines.getFirst();
        return lines.stream().collect(OutputBuilderImpl.joining(SpaceEnum.NEWLINE, GuideImpl.generatorForBlock()));
    }

    /**
     * The statement, preceded by the {@code val} copies it needs ({@link KotlinValCopies}): lines of the enclosing
     * block, which a block printer adds as such. Joined into one line, all but the first would print one level deeper.
     */
    static List<OutputBuilder> lines(Statement s, Qualification q) {
        KotlinContext.pushStatement(s);
        KotlinSmartCasts.beforeStatement(s);
        try {
            List<OutputBuilder> copies = KotlinValCopies.before(s, q);
            OutputBuilder printed = printStatement(s, q);
            if (copies.isEmpty()) return commented(s, List.of(printed), q);
            List<OutputBuilder> lines = new ArrayList<>(copies);
            lines.add(printed);
            return commented(s, lines, q);
        } finally {
            KotlinSmartCasts.endStatement(s);
            KotlinContext.popStatement();
        }
    }

    /**
     * The statement's comments around its lines: those before it go before the first (a {@code val} copy it needs
     * included), the {@code //} written after it on its last line after the last, as Java's printer does (#181).
     */
    static List<OutputBuilder> commented(Statement s, List<OutputBuilder> lines, Qualification q) {
        if (s.comments().isEmpty()) return lines;
        List<Comment> after = ElementImpl.commentsAfterOnLastLine(s.comments(), s.source());
        List<Comment> before = s.comments().stream().filter(c -> !after.contains(c)).toList();
        List<OutputBuilder> result = new ArrayList<>(lines);
        if (!before.isEmpty()) {
            result.set(0, new OutputBuilderImpl().add(KotlinComments.print(before, q)).add(result.getFirst()));
        }
        if (!after.isEmpty()) {
            OutputBuilder last = new OutputBuilderImpl().add(result.getLast());
            after.forEach(c -> last.add(SpaceEnum.ONE).add(KotlinComments.print(c, q)));
            result.set(result.size() - 1, last);
        }
        return result;
    }

    /**
     * Comments before the statement, which keep it on a line of its own: a body {@code { // why; return x }} is not
     * folded into {@code = x}, a lambda's or an arm's block not into its value, where the comment would sit between
     * the {@code =} or the {@code ->} and the value.
     */
    static boolean commentedBefore(Statement s) {
        return s.comments().size() > ElementImpl.commentsAfterOnLastLine(s.comments(), s.source()).size();
    }

    /** {@link #commented} for a statement printed as one value: {@code = value}, a lambda's last line. */
    static OutputBuilder commented(Statement s, OutputBuilder value, Qualification q) {
        List<OutputBuilder> lines = commented(s, List.of(value), q);
        return lines.getFirst();
    }

    /** The comments of a statement that is not printed where it was ({@code super(…)}, a final break): a line. */
    static OutputBuilder commentsOf(Statement s, Qualification q) {
        return KotlinComments.print(s.comments(), q);
    }

    /** The comments after a block's last statement, each a line before its closing brace. */
    static List<OutputBuilder> trailingComments(Block block, Qualification q) {
        if (block == null || block.trailingComments().isEmpty()) return List.of();
        return block.trailingComments().stream().map(c -> KotlinComments.print(c, q)).toList();
    }

    /**
     * {@code Collections.emptyList()}: a call whose type arguments only the target determines, no argument does. Java
     * infers them from the declaration; Kotlin's {@code val elements = emptyList()} has nothing to infer them from.
     */
    /**
     * guava's GeneralRangeTest: {@code GeneralRange<@Nullable Integer> range = GeneralRange.range(ORDERING, 2, …)}.
     * Kotlin infers a generic call's type arguments from its arguments, non-null from {@code 2}; the local's own
     * {@code GeneralRange<Int?>} is written, or a later {@code range.intersect(…)} with an {@code Int?} range fails.
     */
    private static boolean nullableArgumentOfGenericCall(ParameterizedType type, Expression init) {
        if (type == null || type.arrays() > 0 || type.parameters().stream().noneMatch(KotlinNullability::isNullable)) {
            return false;
        }
        return KotlinExpressionPrinter.unwrap(init) instanceof MethodCall mc && mc.methodInfo() != null
               && !mc.methodInfo().typeParameters().isEmpty() && mc.typeArguments().isEmpty();
    }

    static boolean onlyTargetTyped(Expression e) {
        // guava's Graphs.inducedSubgraph: MutableGraph<N> subgraph = c ? builder.build() : builder.build()
        if (KotlinExpressionPrinter.unwrap(e) instanceof InlineConditional ic) {
            return onlyTargetTyped(ic.ifTrue()) || onlyTargetTyped(ic.ifFalse());
        }
        if (!(KotlinExpressionPrinter.unwrap(e) instanceof MethodCall mc)) return false;
        List<TypeParameter> typeParameters = mc.methodInfo().typeParameters();
        List<ParameterInfo> parameters = mc.methodInfo().parameters();
        return !typeParameters.isEmpty() && typeParameters.stream().anyMatch(tp ->
                CstQueries.mentions(mc.methodInfo().returnType(), tp)
                && IntStream.range(0, parameters.size()).noneMatch(i ->
                        mentionsOutsideSuper(parameters.get(i).parameterizedType(), tp) && fixes(mc, i)));
    }

    /**
     * The argument at parameter {@code i} types the call: not an empty varargs (nacos's
     * {@code List<String> columnList = CollectionUtils.list()}), nor a call or a diamond typed by its own target only
     * ({@code Attribute<Boolean> a = channel.attr(AttributeKey.valueOf("TLS"))}).
     */
    private static boolean fixes(MethodCall mc, int i) {
        List<Expression> args = mc.parameterExpressions();
        // nor a diamond, typed by the call: jenkins's Set<T> instances = Collections.newSetFromMap(new IdentityHashMap<>())
        return i < args.size() && !onlyTargetTyped(args.get(i))
               && !(KotlinExpressionPrinter.unwrap(args.get(i)) instanceof ConstructorCall cc && cc.diamond() != null
                    && cc.diamond().isYes() && cc.anonymousClass() == null);
    }

    /**
     * {@code tp} in {@code type}, other than as a {@code ? super} bound: guava's {@code TopKSelector.least(k,
     * Comparator<? super T>)} takes its T from the target, {@code TopKSelector<E> selector = least(k, this)} in an
     * {@code Ordering<T>}, where Kotlin, without the local's type, takes the comparator's T.
     */
    private static boolean mentionsOutsideSuper(ParameterizedType type, TypeParameter tp) {
        if (type.wildcard() != null && type.wildcard().isSuper()) return false;
        if (type.isTypeParameter() && tp.equals(type.typeParameter())) return true;
        return type.parameters().stream().anyMatch(p -> mentionsOutsideSuper(p, tp));
    }


    /**
     * A block of its own, {@code when { else -> { … } }}: Kotlin has no block statement. Not {@code run { }}, a lambda:
     * a smart cast made inside does not reach the code after it ({@code while (k < child!!.preds.size)} in one, then
     * {@code child.preds} in the next; kotlinc 2.4), and inside a class an unqualified {@code run} is {@code this.run},
     * whose receiver loses {@code this.field}'s smart casts. A {@code when} is not a loop: break and continue still
     * reach the enclosing one.
     */
    private static OutputBuilder scope(OutputBuilder braces) {
        return new OutputBuilderImpl().add(new TextImpl("when")).add(SpaceEnum.ONE).add(SymbolEnum.LEFT_BRACE)
                .add(SpaceEnum.ONE).add(new TextImpl("else")).add(SymbolEnum.LAMBDA).add(braces).add(SpaceEnum.ONE)
                .add(SymbolEnum.RIGHT_BRACE);
    }

    private static OutputBuilder printStatement(Statement s, Qualification q) {
        if (s.label() != null && (s instanceof IfElseStatement || s instanceof TryStatement
                                  || s instanceof SynchronizedStatement || s instanceof SwitchStatementNewStyle
                                  || s instanceof SwitchStatementOldStyle)) {
            // guava's AbstractFutureState.get: long_wait_loop: if (…) { do { … break long_wait_loop; } while (…); }.
            // Kotlin's break leaves loops only: as a labelled block, a run label@{ } left with return@label
            KotlinContext.push(new KotlinContext.Frame(KotlinContext.Kind.SWITCH, s.label()));
            try {
                return new OutputBuilderImpl().add(new TextImpl("run " + s.label() + "@")).add(SpaceEnum.ONE)
                        .add(SymbolEnum.LEFT_BRACE).add(unlabelled(s, q)).add(SymbolEnum.RIGHT_BRACE);
            } finally {
                KotlinContext.pop();
            }
        }
        return unlabelled(s, q);
    }

    private static OutputBuilder unlabelled(Statement s, Qualification q) {
        return switch (s) {
            case Block block -> s.label() != null ? labelledBlock(block, s.label(), q)
                    : scope(block(List.of(), block, block.statements(), q));
            case ReturnStatement rs -> returnStatement(rs, q);
            case ExpressionAsStatement es -> KotlinExpressionPrinter.printStatement(es.expression(), q);
            case LocalVariableCreation lvc -> localVariables(lvc, q);
            case IfElseStatement ife -> ifElse(ife, q);
            // throw e.getCause(): Java throws an NPE for a null, Kotlin's throw takes a non-null Throwable
            case ThrowStatement ts -> new OutputBuilderImpl().add(KotlinKeyword.THROW).add(SpaceEnum.ONE)
                    .add(KotlinNullability.asserted(ts.expression(), KotlinPrintCode.ASSERT_AT_DEREFERENCE, q));
            case WhileStatement ws -> loop(ws, q, () -> new OutputBuilderImpl()
                    .add(KotlinKeyword.WHILE).add(SpaceEnum.ONE).add(SymbolEnum.LEFT_PARENTHESIS)
                    .add(test(ws.expression(), q)).add(SymbolEnum.RIGHT_PARENTHESIS)
                    .add(SpaceEnum.ONE).add(block(ws.block(), q)));
            case DoStatement ds -> loop(ds, q, () -> new OutputBuilderImpl()
                    .add(KotlinKeyword.DO).add(SpaceEnum.ONE).add(block(ds.block(), q)).add(SpaceEnum.ONE)
                    .add(KotlinKeyword.WHILE).add(SpaceEnum.ONE).add(SymbolEnum.LEFT_PARENTHESIS)
                    .add(test(ds.expression(), q)).add(SymbolEnum.RIGHT_PARENTHESIS));
            case ForEachStatement fe -> loop(fe, q, () -> {
                String loopVariable = fe.initializer().localVariable().simpleName();
                boolean wasRaw = KotlinNullability.RAW_LOOP_VARIABLES.get().contains(loopVariable);
                try {
                    return new OutputBuilderImpl()
                            .add(KotlinKeyword.FOR).add(SpaceEnum.ONE).add(SymbolEnum.LEFT_PARENTHESIS)
                            .add(new TextImpl(declareForEach(fe)))
                            .add(SpaceEnum.ONE).add(KotlinKeyword.IN).add(SpaceEnum.ONE)
                            .add(KotlinNullability.iterable(fe.expression(), q)).add(SymbolEnum.RIGHT_PARENTHESIS)
                            .add(SpaceEnum.ONE).add(forEachBody(fe, q));
                } finally {
                    if (!wasRaw) KotlinNullability.RAW_LOOP_VARIABLES.get().remove(loopVariable);
                }
            });
            case ForStatement fs -> forStatement(fs, q);
            case SwitchStatementNewStyle sw -> switchNewStyle(sw, q);
            case SwitchStatementOldStyle sw -> switchOldStyle(sw, q);
            // a `when` arm's value; inside an arm that is a run { } block, a return from it
            case YieldStatement ys -> YIELD_AS_RETURN.get()
                    ? new OutputBuilderImpl().add(new TextImpl("return@run")).add(SpaceEnum.ONE)
                            .add(KotlinExpressionPrinter.print(ys.expression(), q))
                    : KotlinExpressionPrinter.print(ys.expression(), q);
            case TryStatement ts -> tryStatement(ts, q);
            case BreakStatement bs -> breakStatement(bs);
            case ContinueStatement cs -> new OutputBuilderImpl().add(new TextImpl("continue"
                    + (cs.goToLabel() == null ? "" : "@" + cs.goToLabel())));
            case EmptyStatement es -> new OutputBuilderImpl();
            // nacos's GrpcConnection: synchronized (streamObserver) of a nullable field; Java throws for a null,
            // Kotlin's synchronized takes an Any
            case SynchronizedStatement ss -> new OutputBuilderImpl().add(new TextImpl("synchronized"))
                    .add(SymbolEnum.LEFT_PARENTHESIS).add(KotlinNullability.nullableInKotlin(ss.expression())
                            ? KotlinNullability.asserted(ss.expression(), KotlinPrintCode.ASSERT_AT_DEREFERENCE, q)
                            : KotlinExpressionPrinter.print(ss.expression(), q))
                    .add(SymbolEnum.RIGHT_PARENTHESIS).add(SpaceEnum.ONE).add(block(ss.block(), q));
            case AssertStatement as -> assertStatement(as, q);
            case LocalTypeDeclaration ltd -> new KotlinTypePrinter(ltd.typeInfo(), true) // a local type has no visibility
                    .print(new CompilationUnitPrinterImpl.ImportDataImpl(List.of(), q, q), true);
            default -> {
                // not-yet-translated statement forms: Java rendering
                KotlinContext.message(KotlinPrintCode.JAVA_FALLBACK, s, s.getClass().getSimpleName());
                yield s.print(q);
            }
        };
    }

    // ---------------------------------------------------------------- blocks

    /** The statements of a block without the enclosing braces; NEWLINE-separated (Kotlin has no `;`). */
    static OutputBuilder statementsNoBraces(Block block, Qualification q) {
        return statements(CstQueries.own(block.statements()), q);
    }

    private static OutputBuilder statements(List<Statement> statements, Qualification q) {
        return statements.stream().flatMap(st -> lines(st, q).stream())
                .collect(OutputBuilderImpl.joining(SpaceEnum.NEWLINE, GuideImpl.generatorForBlock()));
    }

    /**
     * A body, {@code if (c) { … }}: its own comments (Java's {@code if (c) // why}) open it, the comments after its
     * last statement close it.
     */
    static OutputBuilder block(Block block, Qualification q) {
        List<OutputBuilder> prefix = block.comments().isEmpty() ? List.of() : List.of(commentsOf(block, q));
        return block(prefix, block, block.statements(), q);
    }

    /**
     * The lines of a block's statements: each statement's {@link #lines}, or several statements as one
     * {@code apply} ({@link KotlinApply}).
     */
    private static List<OutputBuilder> blockLines(List<Statement> statements, Qualification q) {
        List<Statement> own = statements.stream().filter(st -> !st.isSynthetic()).toList();
        List<OutputBuilder> result = new ArrayList<>();
        int i = 0;
        while (i < own.size()) {
            KotlinApply.Sequence apply = KotlinApply.at(own, i);
            if (apply != null) {
                apply.calls().forEach(KotlinSmartCasts::beforeStatement);
                if (apply.returns()) KotlinSmartCasts.beforeStatement(apply.statements().getLast());
                result.addAll(KotlinApply.print(apply, q));
                i += apply.statements().size();
            } else if (i + 1 < own.size() && declaredThenAssigned(own.get(i), own.get(i + 1))) {
                result.addAll(declaredWithValue((LocalVariableCreation) own.get(i),
                        (ExpressionAsStatement) own.get(i + 1), q));
                i += 2;
            } else {
                result.addAll(lines(own.get(i), q));
                i++;
            }
        }
        return result;
    }

    /**
     * #229: {@code int[] arr; arr = new int[3];}, a local declared without a value and assigned by the next statement,
     * is one declaration, {@code val arr: IntArray = IntArray(3)}, not two lines. Not with comments, nor when the value
     * reads the local, nor for a local a lambda assigns ({@code lateinit}).
     */
    private static boolean declaredThenAssigned(Statement first, Statement second) {
        if (!(first instanceof LocalVariableCreation lvc) || !(second instanceof ExpressionAsStatement eas)
            || !first.comments().isEmpty() || !second.comments().isEmpty()
            || lvc.localVariableStream().count() != 1) {
            return false;
        }
        LocalVariable lv = lvc.localVariable();
        Expression init = lv.assignmentExpression();
        if (init != null && !init.isEmpty() || KotlinContext.assignedAsValue(lv)) return false;
        if (!(eas.expression() instanceof Assignment a) || a.assignmentOperator() != null
            || a.prefixPrimitiveOperator() != null || !lv.equals(a.variableTarget())) {
            return false;
        }
        boolean[] reads = {false};
        a.value().visit((Element e) -> {
            if (e instanceof VariableExpression ve && lv.equals(ve.variable())) reads[0] = true;
            return !reads[0];
        });
        return !reads[0];
    }

    private static List<OutputBuilder> declaredWithValue(LocalVariableCreation lvc, ExpressionAsStatement eas,
                                                         Qualification q) {
        List<OutputBuilder> lines = new ArrayList<>(lines(lvc, q));
        KotlinContext.pushStatement(eas);
        KotlinSmartCasts.beforeStatement(eas);
        try {
            List<OutputBuilder> copies = KotlinValCopies.before(eas, q);
            OutputBuilder value = KotlinExpressionPrinter.assignedValue((Assignment) eas.expression(), q);
            OutputBuilder declaration = lines.removeLast();
            lines.addAll(copies); // a val copy the value needs comes before the declaration it now completes
            lines.add(new OutputBuilderImpl().add(declaration).add(KotlinSymbols.assignment("=")).add(value));
            return lines;
        } finally {
            KotlinSmartCasts.endStatement(eas);
            KotlinContext.popStatement();
        }
    }

    /**
     * {@code block(List, List, Qualification)} for {@code statements} of {@code block} (all, or what is left of them
     * when some went into a header): the comments after its last statement close it.
     */
    static OutputBuilder block(List<OutputBuilder> prefix, Block block, List<Statement> statements, Qualification q) {
        List<OutputBuilder> all = new ArrayList<>(prefix);
        KotlinSmartCasts.enterBlock(statements);
        try {
            all.addAll(blockLines(statements, q));
        } finally {
            KotlinSmartCasts.exitBlock();
        }
        all.addAll(trailingComments(block, q));
        return braces(all);
    }

    /**
     * {@code var p = p} for each parameter the body assigns: a Kotlin parameter is a val. The local shadows the
     * parameter (Kotlin warns, and accepts).
     */
    static List<OutputBuilder> reassignedParameters(List<ParameterInfo> parameters,
                                                    Element body, Qualification q) {
        if (body == null || parameters.isEmpty()) return List.of();
        List<OutputBuilder> result = new ArrayList<>();
        for (ParameterInfo p : parameters) {
            if (assignedIn(body, p)) {
                String name = KotlinNames.name(p.name());
                OutputBuilder b = new OutputBuilderImpl().add(KotlinKeyword.VAR).add(SpaceEnum.ONE).add(new TextImpl(name));
                // the parameter's verdict is the caller's value; what the body assigns has its own (maddi-mod#22 gap
                // 5): a nullable one types the var, since Kotlin would infer the parameter's non-null type
                ParameterizedType own = KotlinNullability.parameterType(p);
                ParameterizedType shadow = KotlinNullability.verdicts().reassignedParameter(p);
                if (shadow != null && KotlinNullability.isNullable(shadow) && own != null
                    && !KotlinNullability.isNullable(own) && !own.isPrimitiveExcludingVoid()) {
                    ParameterizedType type = own.withNullable(NullableState.NULLABLE);
                    // guava's RegularImmutableSortedSet.containsAll(targets): the parameter is the mapped member's
                    // read-only Collection, and so is the var that copies it
                    boolean readOnly = KotlinMethodPrinter.readOnlyParameter(p)
                                       || KotlinMappedMembers.overriddenCollectionParameter(p.methodInfo(), p.index());
                    b.add(SymbolEnum.COLON_LABEL).add(new TextImpl(readOnly ? KotlinTypeName.readOnly(type, q)
                            : KotlinTypeName.of(type, q)));
                    KotlinContext.localType(p.name(), type);
                } else if (own != null && KotlinMappedMembers.overriddenCollectionParameter(p.methodInfo(), p.index())) {
                    // guava's ImmutableEnumSet.containsAll(Collection<?> collection) assigns it another Collection<?>:
                    // the copy takes Java's own type, not the mapped member's Collection<E> Kotlin would infer
                    b.add(SymbolEnum.COLON_LABEL).add(new TextImpl(KotlinTypeName.readOnly(own, q)));
                    KotlinContext.localType(p.name(), own);
                }
                result.add(b.add(KotlinSymbols.assignment("=")).add(new TextImpl(name)));
            }
        }
        return result;
    }

    static OutputBuilder braces(List<OutputBuilder> printed) {
        List<OutputBuilder> nonEmpty = printed.stream().filter(b -> !b.isEmpty()).toList();
        if (nonEmpty.isEmpty()) return new OutputBuilderImpl().add(SymbolEnum.LEFT_BRACE).add(SymbolEnum.RIGHT_BRACE);
        // the space after {, as a lambda writes it: a block that fits on one line read {x } (#229)
        return new OutputBuilderImpl().add(SymbolEnum.LEFT_BRACE).add(SpaceEnum.ONE)
                .add(nonEmpty.stream().collect(OutputBuilderImpl.joining(SpaceEnum.NEWLINE, GuideImpl.generatorForBlock())))
                .add(SymbolEnum.RIGHT_BRACE);
    }

    /** A block body of a lambda: the final {@code return x} becomes the value {@code x}, as a lambda's last line is. */
    static OutputBuilder lambdaBody(List<Statement> statements, Qualification q) {
        List<OutputBuilder> printed = new ArrayList<>();
        for (int i = 0; i < statements.size(); i++) {
            Statement s = statements.get(i);
            if (i == statements.size() - 1 && s instanceof ReturnStatement rs && rs.goToLabel() == null) {
                if (rs.hasNoValue()) {
                    if (!rs.comments().isEmpty()) printed.add(commentsOf(rs, q));
                    continue;
                }
                OutputBuilder value = KotlinExpressionPrinter.lambdaReturned(rs.expression(), q);
                // (unwrap would strip a Negation itself, an ExpressionWrapper)
                if (i > 0 && (rs.expression() instanceof Negation n && !n.expression().isNumeric()
                              || rs.expression() instanceof UnaryOperator uo && uo.operator() != null
                                 && "!".equals(uo.operator().name()))) {
                    // timefold's EntityDescriptor: `val d = v as Director<S, *>` then `!d.isPinned(…)`: kotlinc reads the
                    // `!` line on as the previous one's. Enclosed, it starts the value
                    value = new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(value).add(SymbolEnum.RIGHT_PARENTHESIS);
                }
                printed.add(commented(s, value, q));
            } else {
                printed.addAll(lines(s, q));
            }
        }
        return printed.stream().filter(b -> !b.isEmpty())
                .collect(OutputBuilderImpl.joining(SpaceEnum.NEWLINE, GuideImpl.generatorForBlock()));
    }

    /** {@code label: { … break label; }}: a {@code run label@{ }} left with {@code return@label}. */
    private static OutputBuilder labelledBlock(Block block, String label, Qualification q) {
        KotlinContext.push(new KotlinContext.Frame(KotlinContext.Kind.SWITCH, label));
        try {
            return new OutputBuilderImpl().add(new TextImpl("run " + label + "@"))
                    .add(block(List.of(), block, block.statements(), q));
        } finally {
            KotlinContext.pop();
        }
    }

    // ---------------------------------------------------------------- jumps

    /**
     * {@code return@lambda} inside a lambda (a bare {@code return} there would return from the enclosing function);
     * a label from Kotlin source is kept as it was.
     */
    private static OutputBuilder returnStatement(ReturnStatement rs, Qualification q) {
        // one token: the formatter puts a space between a keyword and the text after it
        String label = rs.goToLabel() != null ? rs.goToLabel()
                : KotlinContext.inLambda() ? KotlinContext.LAMBDA_LABEL : null;
        OutputBuilder b = new OutputBuilderImpl().add(label == null ? KotlinKeyword.RETURN : new TextImpl("return@" + label));
        MethodInfo voidMethod = KotlinContext.currentMethod();
        if (!rs.hasNoValue() && label == null && voidMethod != null && !voidMethod.isConstructor()
            && KotlinExpressionPrinter.unwrap(rs.expression()) instanceof NullConstant
            && voidMethod.returnType().arrays() == 0 && voidMethod.returnType().typeInfo() != null
            && "java.lang.Void".equals(voidMethod.returnType().typeInfo().fullyQualifiedName())) {
            // guava's AbstractScheduledService: Void call() { …; return null; } is Kotlin's Unit call(), as the
            // Callable<Void> it implements is a Callable<Unit>
            return b;
        }
        if (!rs.hasNoValue() && label == null && voidMethod != null
            && KotlinExpressionPrinter.unwrap(rs.expression()) instanceof NullConstant
            && KotlinMethodPrinter.nonNullOverrideResult(voidMethod)) {
            // Kotlin's member returns non-null, so `return null` cannot be: a DELIBERATE behaviour change, as an
            // expression body's (KotlinMethodPrinter.nullOverride)
            KotlinContext.message(KotlinPrintCode.NULL_OVERRIDE_THROWS, rs, voidMethod.typeInfo().simpleName() + "."
                                                                            + voidMethod.name() + "()");
            return new OutputBuilderImpl().add(new TextImpl("throw NullPointerException()"));
        }
        if (!rs.hasNoValue()) {
            Expression value = rs.expression();
            OutputBuilder printed;
            MethodInfo method = KotlinContext.currentMethod();
            if (label == null && method != null && !method.isConstructor()) {
                ParameterizedType returnType = KotlinNullability.returnType(method);
                MethodInfo genericSuper = KotlinMethodPrinter.genericOverridden(method);
                OutputBuilder cast = genericSuper != null ? genericReturn(value, method, genericSuper, q)
                        : KotlinNullability.typeVariableReturn(method, value, q);
                printed = cast != null ? cast : KotlinNullability.toTarget(value, returnType,
                        KotlinNullability.translated(method.typeInfo()), KotlinExpressionPrinter.returned(value, returnType, q), q);
            } else if (rs.goToLabel() == null && KotlinContext.LAMBDA_LABEL.equals(label)) {
                printed = KotlinExpressionPrinter.lambdaReturned(value, q);
            } else {
                printed = KotlinExpressionPrinter.print(value, q);
            }
            if (value instanceof And || value instanceof Or) {
                // a long && chain is laid out one operand per line, and `return` at the end of a line returns Unit
                printed = new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(printed).add(SymbolEnum.RIGHT_PARENTHESIS);
            }
            b.add(SpaceEnum.ONE).add(printed);
        }
        return b;
    }

    /**
     * What an unchecked override of a generic member returns, cast to the member's result: jenkins's Secret
     * converter, {@code return Secret.fromString(value)} from a {@code <T> T convert(…)}.
     */
    private static OutputBuilder genericReturn(Expression value, MethodInfo method,
                                               MethodInfo genericSuper, Qualification q) {
        return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS)
                .add(KotlinExpressionPrinter.widened(value, null, q))
                .add(SymbolEnum.RIGHT_PARENTHESIS).add(SpaceEnum.ONE).add(KotlinKeyword.AS).add(SpaceEnum.ONE)
                .add(new TextImpl(KotlinTypeName.of(KotlinMethodPrinter.genericOverrideResult(method, genericSuper), q)));
    }

    /**
     * A {@code break} that leaves a loop stays {@code break}; one that leaves a switch or a labelled block returns
     * from the {@code run label@{ }} around it.
     */
    private static OutputBuilder breakStatement(BreakStatement bs) {
        KotlinContext.Frame target = bs.goToLabel() == null ? KotlinContext.breakTarget()
                : KotlinContext.frameLabelled(bs.goToLabel());
        if (target != null && target.kind() == KotlinContext.Kind.SWITCH) {
            target.markLeftEarly();
            return new OutputBuilderImpl().add(new TextImpl("return@" + target.label()));
        }
        return new OutputBuilderImpl().add(new TextImpl("break" + (bs.goToLabel() == null ? "" : "@" + bs.goToLabel())));
    }

    // ---------------------------------------------------------------- loops

    private static OutputBuilder loop(Statement loop, Qualification q, Supplier<OutputBuilder> body) {
        KotlinContext.push(new KotlinContext.Frame(KotlinContext.Kind.LOOP, loop.label()));
        try {
            OutputBuilder printed = body.get();
            if (loop.label() == null) return printed;
            return new OutputBuilderImpl().add(new TextImpl(loop.label() + "@")).add(SpaceEnum.ONE).add(printed);
        } finally {
            KotlinContext.pop();
        }
    }

    private static OutputBuilder forStatement(ForStatement fs, Qualification q) {
        OutputBuilder range = rangeLoop(fs, q);
        if (range != null) return range;

        List<OutputBuilder> init = new ArrayList<>();
        boolean declares = false;
        for (Element e : fs.initializers()) {
            if (e instanceof LocalVariableCreation lvc) {
                lvc.localVariableStream().forEach(lv -> init.add(localVariable(lvc, lv, q)));
                declares = true;
            } else if (e instanceof Expression x) {
                init.add(KotlinExpressionPrinter.printStatement(x, q));
            }
        }
        Expression condition = fs.expression();
        // for (int i = 1; ; i++), whose missing condition the parser makes `true`: no `if (!(true)) break`, which
        // hides from kotlinc that the loop does not end (jenkins's WorkspaceList.allocate returns from inside it)
        boolean hasCondition = condition != null && !condition.isEmpty()
                               && !(KotlinExpressionPrinter.unwrap(condition) instanceof BooleanConstant bc && bc.constant());
        List<Expression> updates = fs.updaters();
        String label = fs.label();
        boolean continues = !updates.isEmpty() && continuesItself(fs);

        OutputBuilder whileLoop;
        KotlinContext.push(new KotlinContext.Frame(KotlinContext.Kind.LOOP, label));
        try {
            List<OutputBuilder> body = new ArrayList<>();
            String first = null;
            if (continues) {
                // the updates at the top of every iteration but the first, so that `continue` runs them
                first = KotlinContext.freshLabel("first");
                body.add(new OutputBuilderImpl().add(KotlinKeyword.IF).add(SpaceEnum.ONE)
                        .add(SymbolEnum.LEFT_PARENTHESIS).add(new TextImpl(first)).add(SymbolEnum.RIGHT_PARENTHESIS)
                        .add(SpaceEnum.ONE).add(new TextImpl(first)).add(KotlinSymbols.assignment("="))
                        .add(new TextImpl("false")).add(SpaceEnum.ONE).add(KotlinKeyword.ELSE).add(SpaceEnum.ONE)
                        .add(braces(updatesAtTop(fs, q))));
                if (hasCondition) {
                    body.add(new OutputBuilderImpl().add(KotlinKeyword.IF).add(SpaceEnum.ONE)
                            .add(SymbolEnum.LEFT_PARENTHESIS).add(SymbolEnum.UNARY_BOOLEAN_NOT)
                            .add(SymbolEnum.LEFT_PARENTHESIS).add(KotlinExpressionPrinter.print(condition, q))
                            .add(SymbolEnum.RIGHT_PARENTHESIS).add(SymbolEnum.RIGHT_PARENTHESIS).add(SpaceEnum.ONE)
                            .add(new TextImpl("break" + (label == null ? "" : "@" + label))));
                }
            }
            if (!fs.block().comments().isEmpty()) body.add(commentsOf(fs.block(), q));
            fs.block().statements().stream().filter(st -> !st.isSynthetic()).forEach(st -> body.addAll(lines(st, q)));
            body.addAll(trailingComments(fs.block(), q));
            if (!continues) updates.forEach(u -> body.add(KotlinExpressionPrinter.printStatement(u, q)));

            whileLoop = new OutputBuilderImpl();
            if (label != null) whileLoop.add(new TextImpl(label + "@")).add(SpaceEnum.ONE);
            whileLoop.add(KotlinKeyword.WHILE).add(SpaceEnum.ONE).add(SymbolEnum.LEFT_PARENTHESIS)
                    .add(continues || !hasCondition ? new OutputBuilderImpl().add(new TextImpl("true"))
                            : KotlinExpressionPrinter.print(condition, q))
                    .add(SymbolEnum.RIGHT_PARENTHESIS).add(SpaceEnum.ONE).add(braces(body));
            if (first != null) {
                init.add(new OutputBuilderImpl().add(KotlinKeyword.VAR).add(SpaceEnum.ONE).add(new TextImpl(first))
                        .add(KotlinSymbols.assignment("=")).add(new TextImpl("true")));
            }
        } finally {
            KotlinContext.pop();
        }
        if (!declares && init.isEmpty()) return whileLoop;
        List<OutputBuilder> all = new ArrayList<>(init);
        all.add(whileLoop);
        if (!declares) {
            return all.stream().collect(OutputBuilderImpl.joining(SpaceEnum.NEWLINE, GuideImpl.generatorForBlock()));
        }
        // the loop variables are the loop's, in a block of their own
        return scope(braces(all));
    }

    /**
     * The updates as they print at the top of the body: without the use-site facts of the variables the loop assigns,
     * which kotlinc does not smart-cast there (KotlinNullability.NOT_SMART_CAST).
     */
    private static List<OutputBuilder> updatesAtTop(ForStatement fs, Qualification q) {
        Set<Variable> notSmartCast = KotlinNullability.NOT_SMART_CAST.get();
        Set<Variable> added = new HashSet<>();
        fs.visit((Element e) -> {
            if (e instanceof Assignment a && a.variableTarget() != null && notSmartCast.add(a.variableTarget())) {
                added.add(a.variableTarget());
            }
            return true;
        });
        try {
            return fs.updaters().stream().map(u -> KotlinExpressionPrinter.printStatement(u, q)).toList();
        } finally {
            notSmartCast.removeAll(added);
        }
    }

    /** A {@code continue} that targets this loop: one not inside a nested loop, or one labelled with this loop's. */
    private static boolean continuesItself(ForStatement fs) {
        boolean[] found = {false};
        fs.block().visit((Element e) -> {
            if (found[0] || e instanceof Lambda) return false;
            if (e instanceof ContinueStatement cs) {
                if (cs.goToLabel() == null || cs.goToLabel().equals(fs.label())) found[0] = true;
                return false;
            }
            if (e instanceof LoopStatement inner && inner != fs) {
                // an unlabelled continue in here is the inner loop's; only a labelled one can still be ours
                if (fs.label() != null) inner.visit((Element x) -> {
                    if (x instanceof ContinueStatement cs && fs.label().equals(cs.goToLabel())) found[0] = true;
                    return !found[0];
                });
                return false;
            }
            return true;
        });
        return found[0];
    }

    private static boolean isChar(Expression e) {
        ParameterizedType t = e.parameterizedType();
        return t != null && t.arrays() == 0 && t.typeInfo() != null
               && ("char".equals(t.typeInfo().fullyQualifiedName()) || "java.lang.Character".equals(t.typeInfo().fullyQualifiedName()));
    }

    private static boolean isLong(Expression e) {
        ParameterizedType t = e.parameterizedType();
        return t != null && (t.isLong() || t.typeInfo() != null && "java.lang.Long".equals(t.typeInfo().fullyQualifiedName()));
    }

    /**
     * {@code for (int i = a; i < n; i++)} as {@code for (i in a until n)}, when that is the same loop: one integral
     * counter, compared with a bound that cannot change during the loop, stepped by a positive constant in the
     * direction of the comparison, and assigned nowhere in the body (a Kotlin range variable is a val). A Kotlin
     * range evaluates its bound ONCE, which is why the bound must be stable.
     */
    private static OutputBuilder rangeLoop(ForStatement fs, Qualification q) {
        if (fs.initializers().size() != 1 || !(fs.initializers().getFirst() instanceof LocalVariableCreation lvc)
            || !lvc.hasSingleDeclaration() || fs.updaters().size() != 1) return null;
        LocalVariable v = lvc.localVariable();
        ParameterizedType type = v.parameterizedType();
        if (!(type.isInt() || type.isLong()) || v.assignmentExpression() == null || v.assignmentExpression().isEmpty()) {
            return null;
        }
        if (!(fs.expression() instanceof BinaryOperator cmp) || cmp.operator() == null
            || !(cmp.lhs() instanceof VariableExpression lhs) || !v.equals(lhs.variable())) return null;
        String op = cmp.operator().name();
        long step = step(fs.updaters().getFirst(), v);
        if (step == 0) return null;
        boolean up = step > 0;
        String range = switch (op) {
            case "<" -> up ? "until" : null;
            case "<=" -> up ? ".." : null;
            case ">", ">=" -> up ? null : "downTo";
            default -> null;
        };
        if (range == null || !stable(cmp.rhs(), fs) || assignedIn(fs.block(), v)) return null;
        boolean longFrom = isLong(v.assignmentExpression());
        boolean longBound = isLong(cmp.rhs());
        // an int counter against a long bound: Kotlin's range would be a LongRange, its variable a Long
        if (type.isInt() && (longFrom || longBound)) return null;

        // guava's CharMatcher.setBits: for (int c = Character.MAX_VALUE; c >= Character.MIN_VALUE; c--), char bounds
        // that Kotlin's range would make a CharRange: each converted to the counter's type
        boolean charBound = isChar(cmp.rhs());
        OutputBuilder bound = charBound ? KotlinExpressionPrinter.widened(cmp.rhs(), type, q)
                : KotlinExpressionPrinter.operand(PrecedenceEnum.ADDITIVE,
                cmp.rhs(), q);
        if (">".equals(op)) bound = new OutputBuilderImpl().add(bound).add(KotlinSymbols.binary("+"))
                .add(new TextImpl("1"));
        OutputBuilder from = KotlinExpressionPrinter.operand(PrecedenceEnum.ADDITIVE,
                v.assignmentExpression(), q);
        if (isChar(v.assignmentExpression())) {
            from = KotlinExpressionPrinter.widened(v.assignmentExpression(), type, q);
        } else if (type.isLong() && !longFrom && !longBound) {
            // guava's BigIntegerMath.factorial: for (long num = startingNumber; num <= n; num++) of two ints, which
            // Kotlin's range would make an Int
            from = v.assignmentExpression() instanceof IntConstant ic ? new OutputBuilderImpl().add(new TextImpl(ic.constant() + "L"))
                    : KotlinExpressionPrinter.widened(v.assignmentExpression(), type, q);
        }
        OutputBuilder header = new OutputBuilderImpl().add(KotlinKeyword.FOR).add(SpaceEnum.ONE)
                .add(SymbolEnum.LEFT_PARENTHESIS).add(new TextImpl(KotlinNames.name(v.simpleName())))
                .add(SpaceEnum.ONE).add(KotlinKeyword.IN).add(SpaceEnum.ONE).add(from);
        if ("..".equals(range)) header.add(new TextImpl("..")); else header.add(SpaceEnum.ONE).add(new TextImpl(range)).add(SpaceEnum.ONE);
        header.add(bound);
        if (Math.abs(step) != 1) {
            header.add(SpaceEnum.ONE).add(new TextImpl("step")).add(SpaceEnum.ONE).add(new TextImpl(Long.toString(Math.abs(step))));
        }
        header.add(SymbolEnum.RIGHT_PARENTHESIS);
        OutputBuilder finalHeader = header;
        return loop(fs, q, () -> new OutputBuilderImpl().add(finalHeader).add(SpaceEnum.ONE).add(block(fs.block(), q)));
    }

    /** +1/-1 for {@code i++}/{@code i--}, +c/-c for {@code i += c}/{@code i -= c} with c a positive constant; else 0. */
    private static long step(Expression update, LocalVariable v) {
        if (!(update instanceof Assignment a) || !v.equals(a.variableTarget())) return 0;
        if (a.prefixPrimitiveOperator() != null) return a.assignmentOperatorIsPlus() ? 1 : -1;
        if (a.assignmentOperator() == null) return 0;
        long c;
        if (a.value() instanceof IntConstant ic) c = ic.constant();
        else if (a.value() instanceof LongConstant lc) c = lc.constant();
        else return 0;
        if (c <= 0) return 0;
        return switch (a.assignmentOperator().name()) {
            case "+=" -> c;
            case "-=" -> -c;
            default -> 0;
        };
    }

    /** A bound the loop cannot change: a constant, a final field, a local or parameter the loop does not assign. */
    private static boolean stable(Expression bound, ForStatement fs) {
        return switch (bound) {
            case IntConstant ic -> true;
            case LongConstant lc -> true;
            case ArrayLength al -> stable(al.scope(), fs);
            case VariableExpression ve -> switch (ve.variable()) {
                case FieldReference fr -> fr.fieldInfo().isFinal()
                                          && (fr.isStatic() || fr.scope() == null || stable(fr.scope(), fs)
                                              || fr.scopeIsThis());
                case LocalVariable lv -> !assignedIn(fs.block(), lv);
                case ParameterInfo pi -> !assignedIn(fs.block(), pi);
                case This t -> true;
                default -> false;
            };
            default -> false;
        };
    }

    private static boolean assignedIn(Element element, Variable v) {
        return KotlinAssignments.assignedIn(element, v);
    }

    // ---------------------------------------------------------------- switch

    private static OutputBuilder switchNewStyle(SwitchStatementNewStyle sw, Qualification q) {
        String label = KotlinContext.freshLabel("switch");
        KotlinContext.Frame frame = new KotlinContext.Frame(KotlinContext.Kind.SWITCH, label);
        KotlinContext.push(frame);
        OutputBuilder when;
        try {
            when = whenExpression(sw.expression(), sw.entries(), true, q);
        } finally {
            KotlinContext.pop();
        }
        return wrapIfLeftEarly(frame, when);
    }

    /** {@code when (selector) { conditions -> arm; … else -> arm }}; shared by switch statement and expression. */
    static OutputBuilder whenExpression(Expression selector, List<SwitchEntry> entries, boolean statement,
                                        Qualification q) {
        List<Expression> labels = entries.stream().flatMap(e -> e.conditions().stream()).toList();
        OutputBuilder b = new OutputBuilderImpl()
                .add(KotlinKeyword.WHEN).add(SpaceEnum.ONE).add(SymbolEnum.LEFT_PARENTHESIS)
                .add(selector(selector, labels, q))
                .add(SymbolEnum.RIGHT_PARENTHESIS).add(SpaceEnum.ONE);
        boolean intSelector = isIntSelector(selector, labels);
        List<OutputBuilder> arms = new ArrayList<>(entries.stream().map(e -> whenEntry(e, selector, intSelector, q)).toList());
        boolean hasElse = entries.stream().anyMatch(KotlinStatementPrinter::isDefault);
        if (statement && !hasElse) addElseWhenRequired(selector, arms);
        return b.add(arms.stream().collect(OutputBuilderImpl.joining(SpaceEnum.NEWLINE, SymbolEnum.LEFT_BRACE,
                SymbolEnum.RIGHT_BRACE, GuideImpl.generatorForBlock())));
    }

    /**
     * {@code else -> {}}: Kotlin requires a {@code when} statement over an enum or a boolean to be exhaustive, where a
     * Java switch simply does nothing for the missing cases.
     */
    private static void addElseWhenRequired(Expression selector, List<OutputBuilder> arms) {
        ParameterizedType type = selector.parameterizedType();
        if (type == null || type.typeInfo() == null || type.arrays() > 0) return;
        if (type.typeInfo().typeNature().isEnum() || type.isBoolean()) {
            arms.add(new OutputBuilderImpl().add(KotlinKeyword.ELSE_ARROW).add(SymbolEnum.LAMBDA)
                    .add(SymbolEnum.LEFT_BRACE).add(SymbolEnum.RIGHT_BRACE));
        }
    }

    /**
     * The default arm: no conditions, or a single empty-expression sentinel; {@code case null, default} too, Kotlin's
     * else taking the null. Not a pattern's arm, which has no conditions either.
     */
    private static boolean isDefault(SwitchEntry e) {
        if (e.patternVariable() != null) return false;
        return e.conditions().isEmpty() || e.conditions().stream().allMatch(Expression::isEmpty)
               || e.conditions().stream().anyMatch(Expression::isEmpty)
                  && e.conditions().stream().allMatch(c -> c.isEmpty() || c instanceof NullConstant);
    }

    private static OutputBuilder whenEntry(SwitchEntry e, Expression selector, boolean intSelector, Qualification q) {
        if (e.patternVariable() != null) return patternArm(e, selector, q);
        OutputBuilder b = new OutputBuilderImpl();
        if (isDefault(e)) {
            b.add(KotlinKeyword.ELSE_ARROW);
        } else {
            b.add(e.conditions().stream().filter(c -> !c.isEmpty()).map(c -> condition(c, intSelector, q))
                    .collect(OutputBuilderImpl.joining(SymbolEnum.COMMA)));
        }
        return b.add(SymbolEnum.LAMBDA).add(arm(e.statement(), q));
    }

    /**
     * A pattern's arm. A type pattern, {@code case CmdLineException c ->}, is {@code is CmdLineException ->}, where the
     * variable is the selector, smart-cast (or cast) to the type (jenkins's CLICommand.handleException). A record's
     * deconstruction, {@code case Box(String s) ->}, is {@code is Box if (o.content is String) ->}: the tests of its
     * nested patterns guard it, and its variables are the selector's components. It used to have no condition at
     * all, so it printed as the else arm. A label with several patterns (JEP 456), {@code case A _, B _ ->}, is
     * {@code is A, is B ->}; Kotlin allows no guard on a branch with several conditions, so one with a nested test
     * or a when-clause is not translated.
     */
    private static OutputBuilder patternArm(SwitchEntry e, Expression selector, Qualification q) {
        List<RecordPattern> patterns = new ArrayList<>();
        patterns.add(e.patternVariable());
        patterns.addAll(e.otherPatterns());
        List<OutputBuilder> guard = new ArrayList<>();
        patterns.forEach(p -> guard.addAll(KotlinExpressionPrinter.nestedTests(p, selector, q)));
        boolean when = e.whenExpression() != null && !e.whenExpression().isEmpty();
        if (patterns.size() > 1 && (when || !guard.isEmpty())) {
            KotlinContext.message(KotlinPrintCode.JAVA_FALLBACK, e, "a guard on a case with several patterns");
            return e.print(q);
        }
        RecordPattern pattern = e.patternVariable();
        if (pattern.localVariable() != null && !pattern.unnamedPattern()) {
            KotlinExpressionPrinter.registerPattern(pattern.localVariable(), selector, pattern.parameterizedType(), q);
        } else if (pattern.recordType() != null) {
            KotlinExpressionPrinter.registerRecordPattern(pattern, selector, q);
        }
        OutputBuilder b = patterns.stream()
                .map(p -> (OutputBuilder) new OutputBuilderImpl().add(new TextImpl("is " + KotlinTypeName.of(
                        p.parameterizedType().withNullable(NullableState.NONNULL), q))))
                .collect(OutputBuilderImpl.joining(SymbolEnum.COMMA));
        if (when) {
            // case X x when cond: Kotlin's guard, after the nested tests
            OutputBuilder condition = KotlinExpressionPrinter.print(e.whenExpression(), q);
            guard.add(guard.isEmpty() ? condition : new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS)
                    .add(condition).add(SymbolEnum.RIGHT_PARENTHESIS));
        }
        if (!guard.isEmpty()) {
            b.add(SpaceEnum.ONE).add(KotlinKeyword.IF).add(SpaceEnum.ONE)
                    .add(guard.stream().collect(OutputBuilderImpl.joining(KotlinSymbols.binary("&&"))));
        }
        return b.add(SymbolEnum.LAMBDA).add(arm(e.statement(), q));
    }

    /**
     * A case label. An enum constant is written unqualified in a Java case and must be qualified in Kotlin, where
     * {@code when}'s branches are ordinary expressions. A char label compared with an int is its code: Java
     * compares them as ints, Kotlin rejects a Char where an Int is expected.
     */
    private static OutputBuilder condition(Expression c, boolean intSelector, Qualification q) {
        if (intSelector && c instanceof CharConstant) {
            return KotlinExpressionPrinter.print(c, q).add(SymbolEnum.DOT).add(new TextImpl("code"));
        }
        if (c instanceof VariableExpression ve && ve.variable() instanceof FieldReference fr && fr.isStatic()) {
            FieldInfo f = fr.fieldInfo();
            if (f.owner().typeNature().isEnum()) {
                return new OutputBuilderImpl().add(new TextImpl(KotlinTypeName.name(f.owner(), q) + "."
                                                                + KotlinNames.name(f.name())));
            }
        }
        return KotlinExpressionPrinter.print(c, q);
    }

    /**
     * An if's or a loop's condition. A Boolean Kotlin types nullable is unboxed by Java, which throws for a null:
     * asserted (nacos's RequestMeta, {@code if (abilityTable.get(key))} of a Map<String, Boolean>).
     */
    private static OutputBuilder test(Expression c, Qualification q) {
        OutputBuilder unboxed = KotlinExpressionPrinter.unboxedBoolean(c, q);
        return unboxed != null ? unboxed : KotlinExpressionPrinter.print(c, q);
    }

    /** Inside a {@code when} arm printed as {@code run { }}: a {@code yield} is {@code return@run}. */
    private static final ThreadLocal<Boolean> YIELD_AS_RETURN = ThreadLocal.withInitial(() -> false);

    /**
     * A `when` arm: a single-statement block is unwrapped to its value (`1 -> "a"`, not `1 -> { "a" }`). A block's
     * value is its last expression, so an arm that yields elsewhere ({@code if (c) { yield a; } throw …}) is a
     * {@code run { }} whose yields return from it.
     */
    private static OutputBuilder arm(Statement s, Qualification q) {
        boolean outer = YIELD_AS_RETURN.get();
        YIELD_AS_RETURN.set(false);
        try {
            if (s instanceof Block block) {
                List<Statement> own = CstQueries.own(block.statements());
                List<Statement> body = withoutFinalBreak(own);
                // what the arm's block says besides its statements: its own comments, the left-out break's, its last
                List<OutputBuilder> before = block.comments().isEmpty() ? List.of() : List.of(commentsOf(block, q));
                List<OutputBuilder> after = new ArrayList<>();
                if (body.size() < own.size() && !own.getLast().comments().isEmpty()) after.add(commentsOf(own.getLast(), q));
                after.addAll(trailingComments(block, q));
                if (yieldsBeforeTheEnd(body)) {
                    YIELD_AS_RETURN.set(true);
                    return new OutputBuilderImpl().add(new TextImpl("run")).add(SpaceEnum.ONE)
                            .add(braces(armLines(before, body, after, q)));
                }
                if (body.size() == 1 && !(body.getFirst() instanceof LocalVariableCreation) && before.isEmpty()
                    && after.isEmpty() && !commentedBefore(body.getFirst())) {
                    return print(body.getFirst(), q);
                }
                return braces(armLines(before, body, after, q));
            }
            return armStatement(s, q);
        } finally {
            YIELD_AS_RETURN.set(outer);
        }
    }

    /** A yield that is not the block's last statement: inside an if, a loop, a try. */
    private static boolean yieldsBeforeTheEnd(List<Statement> body) {
        for (int i = 0; i < body.size(); i++) {
            Statement st = body.get(i);
            if (i == body.size() - 1 && st instanceof YieldStatement) return false;
            boolean[] found = {false};
            st.visit((Element e) -> {
                if (e instanceof YieldStatement) found[0] = true;
                // a lambda's or nested switch expression's yields are its own
                return !found[0] && !(e instanceof SwitchExpression)
                       && !(e instanceof Lambda);
            });
            if (found[0]) return true;
        }
        return false;
    }

    private static List<OutputBuilder> armLines(List<OutputBuilder> before, List<Statement> body,
                                                List<OutputBuilder> after, Qualification q) {
        List<OutputBuilder> lines = new ArrayList<>(before);
        body.forEach(st -> lines.addAll(lines(st, q)));
        lines.addAll(after);
        return lines;
    }

    private static OutputBuilder armStatement(Statement s, Qualification q) {
        if (s instanceof BreakStatement bs && bs.goToLabel() == null) {
            return braces(s.comments().isEmpty() ? List.of() : List.of(commentsOf(s, q)));
        }
        return print(s, q);
    }

    private static List<Statement> withoutFinalBreak(List<Statement> statements) {
        if (!statements.isEmpty() && statements.getLast() instanceof BreakStatement bs && bs.goToLabel() == null) {
            return statements.subList(0, statements.size() - 1);
        }
        return statements;
    }

    private static OutputBuilder wrapIfLeftEarly(KotlinContext.Frame frame, OutputBuilder when) {
        if (!frame.leftEarly()) return when;
        return new OutputBuilderImpl().add(new TextImpl("run " + frame.label() + "@")).add(SpaceEnum.ONE)
                .add(SymbolEnum.LEFT_BRACE).add(when).add(SymbolEnum.RIGHT_BRACE);
    }

    /**
     * Groups of case labels with the statements from their position up to the next group's; a group that does not
     * end in a jump falls through, and gets the following groups' statements copied up to the first that does.
     */
    private static OutputBuilder switchOldStyle(SwitchStatementOldStyle sw, Qualification q) {
        List<CstQueries.SwitchGroup> groups = CstQueries.switchGroups(sw);

        String label = KotlinContext.freshLabel("switch");
        KotlinContext.Frame frame = new KotlinContext.Frame(KotlinContext.Kind.SWITCH, label);
        boolean intSelector = isIntSelector(sw.expression(),
                sw.switchLabels().stream().map(SwitchStatementOldStyle.SwitchLabel::literal).toList());
        KotlinContext.push(frame);
        List<OutputBuilder> arms = new ArrayList<>();
        try {
            for (int i = 0; i < groups.size(); i++) {
                List<Statement> arm = new ArrayList<>(groups.get(i).own());
                for (int j = i + 1; j < groups.size() && !endsInJump(arm); j++) arm.addAll(groups.get(j).own());
                List<Statement> written = arm;
                arm = withoutFinalBreak(arm);
                List<OutputBuilder> leftOut = arm.size() < written.size() && !written.getLast().comments().isEmpty()
                        ? List.of(commentsOf(written.getLast(), q)) : List.of();
                List<SwitchStatementOldStyle.SwitchLabel> labels = groups.get(i).labels();
                OutputBuilder head;
                if (labels.stream().anyMatch(l -> l.literal() == null || l.literal().isEmpty())) {
                    head = new OutputBuilderImpl().add(KotlinKeyword.ELSE_ARROW);
                } else {
                    head = labels.stream().map(l -> condition(l.literal(), intSelector, q))
                            .collect(OutputBuilderImpl.joining(SymbolEnum.COMMA));
                }
                arms.add(new OutputBuilderImpl().add(head).add(SymbolEnum.LAMBDA)
                        .add(braces(armLines(List.of(), arm, leftOut, q))));
            }
        } finally {
            KotlinContext.pop();
        }
        if (groups.stream().flatMap(g -> g.labels().stream()).noneMatch(l -> l.literal() == null || l.literal().isEmpty())) {
            addElseWhenRequired(sw.expression(), arms);
        }
        OutputBuilder when = new OutputBuilderImpl().add(KotlinKeyword.WHEN).add(SpaceEnum.ONE)
                .add(SymbolEnum.LEFT_PARENTHESIS).add(selector(sw.expression(),
                        sw.switchLabels().stream().map(SwitchStatementOldStyle.SwitchLabel::literal).toList(), q))
                .add(SymbolEnum.RIGHT_PARENTHESIS).add(SpaceEnum.ONE)
                .add(arms.stream().collect(OutputBuilderImpl.joining(SpaceEnum.NEWLINE, SymbolEnum.LEFT_BRACE,
                        SymbolEnum.RIGHT_BRACE, GuideImpl.generatorForBlock())));
        return wrapIfLeftEarly(frame, when);
    }

    /** The selector is printed as an integer: it is one, or a char that {@link #selector} widens for int labels. */
    private static boolean isIntSelector(Expression selector, List<Expression> labels) {
        ParameterizedType type = selector.parameterizedType();
        if (type == null || type.typeInfo() == null || type.arrays() > 0) return false;
        return type.isInt() || type.isShort() || type.isByte() || "java.lang.Integer".equals(type.typeInfo().fullyQualifiedName())
               || "char".equals(type.typeInfo().fullyQualifiedName()) && intLabels(labels);
    }

    private static boolean intLabels(List<Expression> labels) {
        return labels.stream().anyMatch(l -> l != null && !l.isEmpty() && l.parameterizedType() != null
                                             && l.parameterizedType().isInt());
    }

    /**
     * The subject of a {@code when}. Java compares a {@code byte}, {@code short} or {@code char} with {@code int}
     * case constants after widening; Kotlin compares only equal types, so the subject widens: {@code b.toInt()},
     * {@code c.code}.
     */
    private static OutputBuilder selector(Expression selector, List<Expression> labels, Qualification q) {
        ParameterizedType type = selector.parameterizedType();
        boolean intLabels = intLabels(labels);
        if (type == null || !intLabels) return KotlinExpressionPrinter.print(selector, q);
        String widen = type.typeInfo() != null && "char".equals(type.typeInfo().fullyQualifiedName()) && type.arrays() == 0 ? "code" : type.isByte() || type.isShort() ? "toInt()" : null;
        if (widen == null) return KotlinExpressionPrinter.print(selector, q);
        return KotlinExpressionPrinter.receiver(selector, q).add(SymbolEnum.DOT).add(new TextImpl(widen));
    }

    /** Control cannot fall out of the end of these statements. */
    private static boolean endsInJump(List<Statement> statements) {
        if (statements.isEmpty()) return false;
        Statement last = statements.getLast();
        return last instanceof BreakStatement || last instanceof ContinueStatement || last instanceof ReturnStatement
               || last instanceof ThrowStatement || last instanceof YieldStatement
               || last instanceof Block b && endsInJump(b.statements());
    }

    // ---------------------------------------------------------------- try

    private static OutputBuilder tryStatement(TryStatement ts, Qualification q) {
        OutputBuilder body = ts.resources().isEmpty() ? block(ts.block(), q) : braces(List.of(use(ts, 0, q)));
        boolean plainTry = ts.catchClauses().isEmpty() && (ts.finallyBlock() == null || ts.finallyBlock().isEmpty());
        if (!ts.resources().isEmpty() && plainTry) return use(ts, 0, q);

        OutputBuilder b = new OutputBuilderImpl().add(KotlinKeyword.TRY).add(SpaceEnum.ONE).add(body);
        for (TryStatement.CatchClause cc : ts.catchClauses()) {
            List<ParameterizedType> types = cc.exceptionTypes().isEmpty() ? List.of() : cc.exceptionTypes();
            List<String> names = types.isEmpty() ? List.of("Throwable")
                    : types.stream().map(t -> KotlinTypeName.of(t, q)).toList();
            TypeInfo common = names.size() > 1 && cc == ts.catchClauses().getLast()
                    && testsCatchVariable(cc) ? commonSuperclass(types) : null;
            if (common != null) {
                // jenkins's AbstractBuild: catch (IOException | RuntimeException e) { if (e instanceof IOException) … }.
                // One clause per type makes that test impossible in the other, which kotlinc refuses; the common
                // superclass, the others rethrown, keeps it. Only the last clause: a rethrow skips those after it
                String name = declare(cc.catchVariable().simpleName());
                String guard = "if (" + names.stream().map(t -> name + " !is " + t).collect(Collectors
                        .joining(" && ")) + ") throw " + name;
                b.add(SpaceEnum.ONE).add(KotlinKeyword.CATCH).add(SpaceEnum.ONE).add(SymbolEnum.LEFT_PARENTHESIS)
                        .add(new TextImpl(name)).add(SymbolEnum.COLON_LABEL)
                        .add(new TextImpl(KotlinTypeName.name(common, q))).add(SymbolEnum.RIGHT_PARENTHESIS)
                        .add(SpaceEnum.ONE).add(braces(List.of(new OutputBuilderImpl().add(new TextImpl(guard)),
                                statementsNoBraces(cc.block(), q))));
                continue;
            }
            for (String type : names) { // Kotlin has no multi-catch: one clause per type
                b.add(SpaceEnum.ONE).add(KotlinKeyword.CATCH).add(SpaceEnum.ONE).add(SymbolEnum.LEFT_PARENTHESIS)
                        .add(new TextImpl(declare(cc.catchVariable().simpleName()))).add(SymbolEnum.COLON_LABEL)
                        .add(new TextImpl(type)).add(SymbolEnum.RIGHT_PARENTHESIS).add(SpaceEnum.ONE)
                        .add(block(cc.block(), q));
            }
        }
        if (ts.finallyBlock() != null && !ts.finallyBlock().isEmpty()) {
            b.add(SpaceEnum.ONE).add(KotlinKeyword.FINALLY).add(SpaceEnum.ONE).add(block(ts.finallyBlock(), q));
        }
        return b;
    }

    /** The catch clause's block tests its variable's type: {@code e instanceof IOException}. */
    private static boolean testsCatchVariable(TryStatement.CatchClause cc) {
        boolean[] found = {false};
        cc.block().visit((Element e) -> {
            if (e instanceof InstanceOf io && CstQueries.unwrap(io.expression()) instanceof VariableExpression ve
                && cc.catchVariable().equals(ve.variable())) {
                found[0] = true;
            }
            return !found[0];
        });
        return found[0];
    }

    /** The nearest class each of {@code types} extends: {@code Exception} of IOException and RuntimeException. */
    private static TypeInfo commonSuperclass(List<ParameterizedType> types) {
        for (ParameterizedType c = types.getFirst(); c != null && c.typeInfo() != null; c = c.typeInfo().parentClass()) {
            TypeInfo candidate = c.typeInfo();
            if (types.stream().allMatch(t -> extendsClass(t, candidate))) return candidate;
        }
        return null;
    }

    private static boolean extendsClass(ParameterizedType t, TypeInfo candidate) {
        for (ParameterizedType c = t; c != null && c.typeInfo() != null; c = c.typeInfo().parentClass()) {
            if (c.typeInfo() == candidate) return true;
        }
        return false;
    }

    /**
     * ⛔ #104: {@code init.use { r -> … }} per resource, innermost the body. The resources used to be dropped, which
     * left the body naming variables nobody declared and nothing closing them.
     */
    private static OutputBuilder use(TryStatement ts, int index, Qualification q) {
        if (index == ts.resources().size()) return statementsNoBraces(ts.block(), q);
        Statement resource = ts.resources().get(index);
        OutputBuilder receiver;
        String parameter;
        if (resource instanceof LocalVariableCreation lvc) {
            Expression init = lvc.localVariable().assignmentExpression();
            receiver = KotlinExpressionPrinter.receiver(init, q);
            parameter = KotlinNames.name(lvc.localVariable().simpleName());
            // `use`'s parameter is typed by its receiver, not by the local's verdict: getClassStream(name).use { in ->
            // StructClass.create(in, ...) } has an `in` as nullable as getClassStream's result
            ParameterizedType declared = KotlinNullability.localType(lvc, lvc.localVariable());
            ParameterizedType useType = declared.withNullable(
                    KotlinNullability.nullableInKotlin(init) ? NullableState.NULLABLE
                            : NullableState.NONNULL);
            KotlinContext.localType(lvc.localVariable().simpleName(), useType);
            if (KotlinContext.translatingJava() && wildcardArgument(declared)
                && !KotlinExpressionPrinter.mentionsOutOfScope(declared)) {
                // timefold's AbstractScoreDirector: try (var d = factory.createScoreDirectorBuilder()…buildDerived()),
                // an AbstractScoreDirector<Solution_, Score_, ?> whose ? is bounded by its own type: inferred, the
                // lambda's parameter is a captured type on whose members K2's substitution overflows. Written out,
                // as a star, it is not captured; as the wildcard's `out` bound, it still is
                parameter += ": " + KotlinTypeName.starred(useType, q);
            }
        } else if (resource instanceof ExpressionAsStatement eas) {
            receiver = KotlinExpressionPrinter.receiver(eas.expression(), q);
            parameter = null; // an existing variable: still in scope inside the lambda
        } else {
            receiver = new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(print(resource, q))
                    .add(SymbolEnum.RIGHT_PARENTHESIS);
            parameter = null;
        }
        OutputBuilder b = receiver.add(SymbolEnum.DOT).add(new TextImpl("use")).add(SpaceEnum.ONE)
                .add(SymbolEnum.LEFT_BRACE);
        if (parameter != null) {
            b.add(SpaceEnum.ONE).add(new TextImpl(parameter)).add(SpaceEnum.ONE).add(SymbolEnum.LAMBDA).add(SpaceEnum.ONE);
        }
        OutputBuilder inner = use(ts, index + 1, q);
        if (inner.isEmpty()) return b.add(SymbolEnum.RIGHT_BRACE);
        return b.add(new OutputBuilderImpl().add(GuideImpl.generatorForBlock().start()).add(inner)
                .add(GuideImpl.generatorForBlock().end())).add(SymbolEnum.RIGHT_BRACE);
    }

    /**
     * {@code type} has a wildcard argument bounded by its type parameter's own bound, timefold's
     * {@code ? extends AbstractScoreDirectorFactory<…>} for a {@code Factory_ extends AbstractScoreDirectorFactory<…>},
     * and every other wildcard is one too or unbound, so that a star is the same type. Not a {@code List<? extends Foo>},
     * whose star loses Foo; nor guava's {@code Iterable<?> locks = striped.bulkGet(objects)} alone, whose star is an
     * {@code out Any?} that Lists.newArrayList(locks) rejects, where inference keeps the element non-null.
     */
    private static boolean wildcardArgument(ParameterizedType type) {
        if (type == null || type.typeInfo() == null || type.arrays() > 0
            || type.parameters().size() != type.typeInfo().typeParameters().size()) {
            return false;
        }
        boolean any = false;
        for (int i = 0; i < type.parameters().size(); i++) {
            ParameterizedType a = type.parameters().get(i);
            // ? extends Object says no more than ?
            if (a.wildcard() == null || a.isUnboundWildcard() || a.isJavaLangObject()) continue;
            List<ParameterizedType> bounds = type.typeInfo().typeParameters().get(i).typeBounds();
            if (!a.wildcard().isExtendsNoIntersection() || a.typeInfo() == null || bounds.size() != 1
                || bounds.getFirst().typeInfo() != a.typeInfo()) {
                return false;
            }
            any = true;
        }
        return any;
    }

    // ---------------------------------------------------------------- the rest

    private static OutputBuilder assertStatement(AssertStatement as, Qualification q) {
        OutputBuilder b = new OutputBuilderImpl().add(new TextImpl("assert")).add(SymbolEnum.LEFT_PARENTHESIS)
                .add(KotlinExpressionPrinter.print(as.expression(), q)).add(SymbolEnum.RIGHT_PARENTHESIS);
        if (as.message() != null && !as.message().isEmpty()) {
            b.add(SpaceEnum.ONE).add(SymbolEnum.LEFT_BRACE).add(SpaceEnum.ONE)
                    .add(KotlinExpressionPrinter.print(as.message(), q)).add(SpaceEnum.ONE).add(SymbolEnum.RIGHT_BRACE);
        }
        return b;
    }

    /**
     * One {@code val}/{@code var} per declared variable. The type is written when there is no initializer, and when
     * it differs from the initializer's: Kotlin infers {@code Int} for {@code long x = 0}.
     */
    private static OutputBuilder localVariables(LocalVariableCreation lvc, Qualification q) {
        return lvc.localVariableStream().map(lv -> localVariable(lvc, lv, q))
                .collect(OutputBuilderImpl.joining(SpaceEnum.NEWLINE, GuideImpl.generatorForBlock()));
    }

    /** A loop variable is a val in Kotlin: one the body assigns is copied into a {@code var} of the same name. */
    private static OutputBuilder forEachBody(ForEachStatement fe, Qualification q) {
        LocalVariable lv = fe.initializer().localVariable();
        if (!assignedIn(fe.block(), lv)) return block(fe.block(), q);
        String name = KotlinNames.name(lv.simpleName());
        return block(List.of(new OutputBuilderImpl().add(KotlinKeyword.VAR).add(SpaceEnum.ONE).add(new TextImpl(name))
                .add(KotlinSymbols.assignment("=")).add(new TextImpl(name))), fe.block(), fe.block().statements(), q);
    }

    private static String declareForEach(ForEachStatement fe) {
        LocalVariable lv = fe.initializer().localVariable();
        String name = declare(lv.simpleName());
        ParameterizedType type = KotlinNullability.localType(fe, lv);
        // Kotlin types the loop variable from the iterable: a nullable element makes it nullable, whatever its verdict
        ParameterizedType element = KotlinNullability.elementType(fe.expression());
        // a library call's result has no Kotlin type of the verdicts' here: Java's (jenkins's getJSONArray(k))
        ParameterizedType iterable = KotlinNullability.kotlinType(fe.expression()) != null
                ? KotlinNullability.kotlinType(fe.expression()) : fe.expression().parameterizedType();
        // a raw List's element is Java's Object (its E erased), Kotlin's Any? (List<*>)
        boolean raw = iterable != null && iterable.arrays() == 0 && iterable.typeInfo() != null
                      && iterable.parameters().isEmpty() && !iterable.typeInfo().typeParameters().isEmpty();
        // jenkins's JSONArray, a class of its own implementing a raw List: its Iterable's E, in scope nowhere here
        if (raw || element != null && element.typeParameter() != null && element.arrays() == 0
                   && !KotlinContext.typeParameterInScope(element.typeParameter())) {
            element = null;
        }
        if (element != null && element.typeInfo() != null && element.arrays() == type.arrays()) {
            // the element's own type arguments too (for (entry in map.entries): an Entry<K, V?>)
            KotlinContext.localType(lv.simpleName(), KotlinNullability.isNullable(element) || KotlinNullability.isNullable(type)
                    ? element.withNullable(NullableState.NULLABLE) : element);
        } else if (KotlinNullability.isNullable(element) && !KotlinNullability.isNullable(type)) {
            KotlinContext.localType(lv.simpleName(), type.withNullable(NullableState.NULLABLE));
        } else if (element == null && type.arrays() == 0 && type.isJavaLangObject() && iterable != null
                   && iterable.arrays() == 0) {
            // jenkins's RedactSecretJsonInErrorMessageSanitizer: for (Object o : jsonArray) over a raw JSONArray, and
            // RobustReflectionConverter's over a Collection<?>: Kotlin's loop variable is an Any?, whatever its verdict,
            // and is asserted where it goes into a non-null
            KotlinContext.localType(lv.simpleName(), type.withNullable(NullableState.NULLABLE));
            KotlinNullability.RAW_LOOP_VARIABLES.get().add(lv.simpleName());
        }
        return name;
    }

    /** The escaped name of a variable declared here, which from now on is not a pattern variable of that name. */
    static String declare(String name) {
        // Java's unnamed variable, ":" in the CST (LocalVariableImpl.UNNAMED): Kotlin reserves '_' for lambda
        // parameters and destructuring, so a catch or loop variable gets a fresh name instead (maddi#237)
        if (":".equals(name) || name.isEmpty()) return KotlinContext.freshLabel("unused");
        KotlinContext.declared(name);
        return KotlinNames.name(name);
    }

    /** A {@code Void} type argument, at any depth: Kotlin's {@code Unit} in the translation. */
    private static boolean voidArgument(ParameterizedType type) {
        return type.parameters().stream().anyMatch(a -> a != null && (a.typeInfo() != null && a.arrays() == 0
                && "java.lang.Void".equals(a.typeInfo().fullyQualifiedName()) || voidArgument(a)));
    }

    /** The result of a call to a method of a type not translated: Kotlin sees its Java signature. */
    private static boolean libraryResult(Expression init) {
        return KotlinExpressionPrinter.unwrap(init) instanceof MethodCall mc
               && mc.methodInfo() != null && !KotlinNullability.translated(mc.methodInfo().typeInfo());
    }

    private static OutputBuilder localVariable(LocalVariableCreation lvc, LocalVariable lv, Qualification q) {
        Expression init = lv.assignmentExpression();
        boolean hasInitializer = init != null && !init.isEmpty();
        // assigned inside an expression, .also { x = it }: a var, which a lambda may assign, final or not (nacos's
        // StringUtils.isBlank: final int strLen; if (cs == null || (strLen = cs.length()) == 0))
        boolean inLambda = !hasInitializer && KotlinContext.assignedAsValue(lv);
        // effectively final: a val; one declared without a value when each path assigns it once, in a statement
        boolean val = !inLambda && (lvc.isFinal() || hasInitializer && !KotlinContext.reassigned(lv)
                                    || !hasInitializer && KotlinContext.assignedOnce(lvc, lv));
        // the name is declared before the local's type is asked for, which records it
        TextImpl name = new TextImpl(declare(lv.simpleName()));
        ParameterizedType type = KotlinNullability.localType(lvc, lv);
        // nor does Kotlin's definite assignment follow the lambda: a primitive starts at its zero, a non-null
        // reference is lateinit (a nullable one at null, below)
        String zero = inLambda && type.arrays() == 0 && type.isPrimitiveExcludingVoid()
                ? KotlinFieldPrinter.defaultValue(type) : null;
        boolean lateinit = inLambda && zero == null && !KotlinNullability.isNullable(type)
                           && !type.isPrimitiveExcludingVoid();
        OutputBuilder b = new OutputBuilderImpl();
        if (lateinit) b.add(new TextImpl("lateinit")).add(SpaceEnum.ONE);
        b.add(val ? KotlinKeyword.VAL : KotlinKeyword.VAR).add(SpaceEnum.ONE).add(name);
        // a nullable local is typed: from a non-null initializer Kotlin would infer a type that rejects a later null
        boolean nullableFromNonNull = hasInitializer && KotlinNullability.isNullable(type)
                                      && !KotlinNullability.nullableInKotlin(init);
        // a raw Java local (FastSparseSet[][] m = map.elements) takes its initializer's arguments: Kotlin has no raw types
        boolean rawLocal = hasInitializer && !nullableFromNonNull
                           && KotlinExpressionPrinter.rawOf(lv.parameterizedType(), KotlinNullability.kotlinType(init));
        // var e = head, a smart-cast head: Kotlin types a var as its initializer is declared, ReferenceEntry? (guava's
        // LocalCache.Segment.expand(), e.getHash() in the loop); the local's non-null type is written
        boolean nonNullFromSmartCast = hasInitializer && !lvc.isFinal() && KotlinContext.reassigned(lv)
                && !KotlinNullability.isNullable(type)
                // a local or parameter only: fernflower's ExitExprent, var ret = retType (a field asserted before),
                // is assigned a nullable getter chain after
                && KotlinExpressionPrinter.unwrap(init) instanceof VariableExpression ive
                && (ive.variable() instanceof LocalVariable
                    || ive.variable() instanceof ParameterInfo)
                && KotlinNullability.isNullable(KotlinNullability.kotlinType(init))
                && !KotlinNullability.nullableInKotlin(init);
        boolean writeType = !hasInitializer || nullableFromNonNull || nonNullFromSmartCast
                            || !rawLocal && !lvc.isVar() && (!Objects.equals(lv.parameterizedType(), init.parameterizedType())
                                                             || onlyTargetTyped(init) || nullableArgumentOfGenericCall(type, init));
        // jenkins's HttpResponse<Void> httpResponse = httpClient.send(…): the translation's Void is Unit, the library's
        // result an HttpResponse<Void!>; Kotlin infers the local's type
        if (writeType && hasInitializer && !nullableFromNonNull && voidArgument(type) && libraryResult(init)) {
            writeType = false;
        }
        if (writeType) {
            b.add(SymbolEnum.COLON_LABEL).add(new TextImpl(KotlinTypeName.of(type, q)));
        } else if (hasInitializer && KotlinContext.translatingJava() && wildcardArgument(type)
                   && !KotlinExpressionPrinter.mentionsOutOfScope(type)
                   && (KotlinNullability.isNullable(type)
                       || !KotlinNullability.nullableInKotlin(init) && !libraryResult(init))) {
            // timefold's AbstractScoreDirector: var d = factory.createScoreDirectorBuilder()…buildDerived(), as use's
            // parameter above: inferred, a captured type on whose members K2 overflows; written, each wildcard a star.
            // Not over a nullable initializer the verdict calls non-null, nor non-null over a library result, whose
            // state is Kotlin's: guava's Finalizer, Class<?> c = ref.get(), a T? for Kotlin, checks c for null after,
            // which an inferred Class<*>? allows
            writeType = true;
            b.add(SymbolEnum.COLON_LABEL).add(new TextImpl(KotlinTypeName.starred(type, q)));
        }
        if (hasInitializer && KotlinNullability.isNullable(type) && !KotlinNullability.nullableInKotlin(init)) {
            // `var x: T? = ArrayList()` does not smart-cast x to non-null, an assignment does: declare, then assign,
            // and the uses that follow need no `!!` (kotlinc 2.4; the use-site facts assume the assignment's cast)
            OutputBuilder assignment = new OutputBuilderImpl().add(new TextImpl(KotlinNames.name(lv.simpleName())))
                    .add(KotlinSymbols.assignment("=")).add(KotlinExpressionPrinter.assigned(init, type, q));
            return Stream.of(b, assignment).collect(OutputBuilderImpl.joining(SpaceEnum.NEWLINE,
                    GuideImpl.generatorForBlock()));
        }
        if (!hasInitializer && !val && KotlinNullability.isNullable(type) && KotlinContext.assignedAsValue(lv)) {
            // guava's ExecutionSequencer: while ((queuedTask = q.nextTask) != null && (queuedExecutor = q.nextExecutor)
            // != null): the second .also { queuedExecutor = it } runs only after the first, which Kotlin's definite
            // assignment does not follow into the lambda
            b.add(SpaceEnum.ONE).add(KotlinSymbols.assignment("=")).add(SpaceEnum.ONE).add(new TextImpl("null"));
        } else if (zero != null) {
            b.add(SpaceEnum.ONE).add(KotlinSymbols.assignment("=")).add(SpaceEnum.ONE).add(new TextImpl(zero));
        }
        if (hasInitializer) {
            Supplier<OutputBuilder> value = () ->
                    KotlinNullability.assertedAtDeclaration(lvc, lv) && !KotlinNullability.isNullable(type)
                    ? KotlinNullability.asserted(init, KotlinNullability.unobservedBeforeDereference(lvc, lv)
                                                       ? KotlinPrintCode.ASSERT_AT_DECLARATION_UNOBSERVED
                                                       : KotlinPrintCode.ASSERT_AT_DECLARATION, q)
                    : KotlinNullability.toTarget(init, type, true, KotlinExpressionPrinter.assigned(init, type, q), q);
            // an untyped local gives its initializer no expected type: timefold's var variable = genuineVariable(),
            // a <Value_> GenuineVariableMetaModel<Solution_, Entity_, Value_>, names Java's Object for Value_
            b.add(SpaceEnum.ONE).add(KotlinSymbols.assignment("=")).add(SpaceEnum.ONE)
                    .add(writeType ? value.get() : KotlinExpressionPrinter.withoutExpectedType(init, value));
            if (!writeType) {
                // Kotlin infers an untyped local's type from its initializer, type arguments and element states
                // included (val params = f.getLstOperands(): a List<Exprent?> whatever the local's verdict says);
                // only the top level is the verdict's, which the initializer was asserted to above
                ParameterizedType inferred = KotlinNullability.kotlinType(init);
                if (inferred != null && inferred.typeInfo() != null && inferred.arrays() == type.arrays()) {
                    KotlinContext.localType(lv.simpleName(), inferred.withNullable(type.nullable()));
                }
            }
        }
        return b;
    }

    private static OutputBuilder ifElse(IfElseStatement ife, Qualification q) {
        OutputBuilder b = new OutputBuilderImpl()
                .add(KotlinKeyword.IF).add(SpaceEnum.ONE).add(SymbolEnum.LEFT_PARENTHESIS)
                .add(test(ife.expression(), q)).add(SymbolEnum.RIGHT_PARENTHESIS)
                .add(SpaceEnum.ONE)
                .add(KotlinSmartCasts.withTypes(KotlinSmartCasts.whenTrue(ife.expression()), () -> block(ife.block(), q)));
        KotlinSmartCasts.Facts whenFalse = KotlinSmartCasts.whenFalse(ife.expression());
        if (ife.elseBlock() != null && !ife.elseBlock().isEmpty()) {
            b.add(SpaceEnum.ONE).add(KotlinKeyword.ELSE).add(SpaceEnum.ONE);
            IfElseStatement chained = soleIfElse(ife.elseBlock());
            // `else { if … }` -> idiomatic `else if …` (flatten the chain by recursing, not wrapping in a block)
            b.add(KotlinSmartCasts.withTypes(whenFalse,
                    () -> chained != null ? ifElse(chained, q) : block(ife.elseBlock(), q)));
        }
        if ((ife.elseBlock() == null || ife.elseBlock().isEmpty()) && exits(ife.block())) {
            // if (x !is T) return: the rest of the block knows x is a T
            KotlinSmartCasts.addTypes(whenFalse);
        }
        return b;
    }

    /** The block never completes normally: its last statement returns, throws, breaks or continues. */
    private static boolean exits(Block block) {
        List<Statement> own = CstQueries.own(block.statements());
        if (own.isEmpty()) return false;
        Statement last = own.getLast();
        return last instanceof ReturnStatement
               || last instanceof ThrowStatement
               || last instanceof BreakOrContinueStatement;
    }

    /** If a block's only (non-synthetic) statement is an if/else, return it — for `else if` chain flattening. */
    private static IfElseStatement soleIfElse(Block block) {
        List<Statement> body = CstQueries.own(block.statements());
        // a comment of the block or of the if has nowhere to go in `else if`
        if (!block.comments().isEmpty() || !block.trailingComments().isEmpty()) return null;
        return body.size() == 1 && body.getFirst() instanceof IfElseStatement ife && ife.label() == null
               && ife.comments().isEmpty() ? ife : null;
    }
}
