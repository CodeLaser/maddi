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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import io.codelaser.maddi.cst.api.element.DetailedSources;
import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.element.RecordPattern;
import io.codelaser.maddi.cst.api.element.Source;
import io.codelaser.maddi.cst.api.expression.*;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.info.TypeParameter;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.OutputElement;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.output.element.Symbol;
import io.codelaser.maddi.cst.api.statement.Block;
import io.codelaser.maddi.cst.api.statement.LocalVariableCreation;
import io.codelaser.maddi.cst.api.statement.ReturnStatement;
import io.codelaser.maddi.cst.api.statement.Statement;
import io.codelaser.maddi.cst.api.type.NamedType;
import io.codelaser.maddi.cst.api.type.NullableState;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.DependentVariable;
import io.codelaser.maddi.cst.api.variable.FieldReference;
import io.codelaser.maddi.cst.api.variable.LocalVariable;
import io.codelaser.maddi.cst.api.variable.This;
import io.codelaser.maddi.cst.api.variable.Variable;
import io.codelaser.maddi.cst.impl.expression.util.PrecedenceEnum;
import io.codelaser.maddi.cst.impl.info.CompilationUnitPrinterImpl;
import io.codelaser.maddi.cst.impl.output.*;
import io.codelaser.maddi.cst.print.translate.CstQueries;
import io.codelaser.maddi.cst.print.translate.Emission;
import io.codelaser.maddi.cst.print.translate.Literals;

/**
 * Prints an {@link Expression} as Kotlin. Every expression form is printed here, recursively, so that a Java-only
 * form nested anywhere (a {@code new} inside an argument, a cast inside a field initializer) is translated too;
 * only a form this class does not know falls back to the Java {@link Expression#print}.
 * <p>
 * Two contexts. {@link #print} is a VALUE: Kotlin has no assignment expressions, so an assignment used as a value
 * prints as {@code value.also { target = it }}, which evaluates once and yields the assigned value, as Java's does.
 * {@link #printStatement} is a STATEMENT, where an assignment prints as itself.
 * <p>
 * Where Kotlin's operators differ from Java's:
 * <ul>
 *   <li>bitwise and shift operators are infix functions ({@code and}, {@code or}, {@code xor}, {@code shl},
 *   {@code shr}, {@code ushr}, {@code inv()}), which bind tighter than comparison, so their non-trivial operands
 *   are parenthesised;</li>
 *   <li>{@code ==} on two references is Java's identity comparison, Kotlin's {@code ===};</li>
 *   <li>a cast between primitive types is a conversion ({@code .toInt()}), never {@code as}, which would throw
 *   (#105).</li>
 * </ul>
 */
public class KotlinExpressionPrinter {

    private static final Literals LITERALS = new Literals("Double", "Float", "NaN", "POSITIVE_INFINITY",
            "NEGATIVE_INFINITY", Map.of('$', "\\$"));

    private static final Symbol SPREAD = new SymbolEnum("*", SpaceEnum.NONE, SpaceEnum.NONE, null);

    private static final Map<String, String> INFIX = Map.of("&", "and", "|", "or", "^", "xor",
            "<<", "shl", ">>", "shr", ">>>", "ushr");

    /** An expression whose value is used. */
    public static OutputBuilder print(Expression e, Qualification q) {
        return switch (e) {
            case ConstructorCall cc -> inCall(cc, () -> constructorCall(cc, cc.parameterizedType(), q));
            case Cast cast -> cast(cast, false, q);
            case InstanceOf io -> instanceOf(io, q);
            case InlineConditional ic when isElvis(ic) ->
                // desugared elvis `a ?: b` = InlineConditional(a==null, ifTrue=b, ifFalse=a); recover the `?:`
                    new OutputBuilderImpl().add(operand(ic.precedence(), ic.ifFalse(), q))
                            .add(SymbolEnum.binaryOperator("?:")).add(operand(ic.precedence(), ic.ifTrue(), q));
            case InlineConditional ic -> inlineConditional(ic, q);
            // a getter's call whose value a local val holds (KotlinValCopies)
            case MethodCall mc when KotlinSmartCasts.copy(mc) != null ->
                    new OutputBuilderImpl().add(new TextImpl(KotlinNames.name(KotlinSmartCasts.copy(mc).name())));
            case MethodCall mc when equality(mc) != null -> equality(equality(mc), "==", q);
            case MethodCall mc when KotlinCollectionFactories.applies(mc) -> KotlinCollectionFactories.print(mc, q);
            case MethodCall mc when KotlinStreams.applies(mc) -> KotlinStreams.print(mc, q);
            case MethodCall mc -> inCall(mc, () -> nonNullFilter(mc, methodCall(mc, q)));
            case MethodReference mr -> methodReference(mr, q);
            case SwitchExpression se -> KotlinStatementPrinter.whenExpression(se.selector(), se.entries(), false, q);
            case Lambda lambda -> lambda(lambda, q);
            case Assignment a when HOISTED.get().contains(a) -> variable(a.variableTarget(), q);
            case Assignment a -> assignmentAsValue(a, q);
            case BitwiseNegation bn -> new OutputBuilderImpl().add(receiver(bn.expression(), q)).add(SymbolEnum.DOT)
                    .add(new TextImpl("inv")).add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
            case Negation neg -> negation(neg, q);
            case StringConcat sc -> stringConcat(sc, q);
            case BinaryOperator bo when bo.operator() != null -> binaryOperator(bo, q);
            case And and -> junction(and.expressions(), and.precedence(), true, q);
            case Or or -> junction(or.expressions(), or.precedence(), false, q);
            case UnaryOperator uo -> unaryOperator(uo, q);
            // ((T) x).m() where x is a T: the cast and its parentheses go
            case EnclosedExpression ee when unwrap(ee.inner()) instanceof Cast c && smartCast(c) -> print(c.expression(), q);
            case EnclosedExpression ee -> new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS)
                    .add(print(ee.inner(), q)).add(SymbolEnum.RIGHT_PARENTHESIS);
            // a field or array access is where its own per-expression fact is asked: before the dereference
            case VariableExpression ve when ve.variable() instanceof DependentVariable
                                            || ve.variable() instanceof FieldReference fr && !fr.isStatic() ->
                    inCall(ve, () -> variable(ve.variable(), q));
            case VariableExpression ve -> variable(ve.variable(), q);
            case ArrayLength al -> new OutputBuilderImpl().add(KotlinNullability.receiverWithDot(al.scope(), q))
                    .add(new TextImpl("size"));
            case ArrayInitializer ai -> arrayInitializer(ai, ai.parameterizedType(), q);
            case ClassExpression ce -> new OutputBuilderImpl().add(new TextImpl(classLiteral(ce.type(), q)));
            case TypeExpression te -> new OutputBuilderImpl()
                    .add(new TextImpl(KotlinTypeName.name(te.parameterizedType().typeInfo(), q)));
            case StringConstant sc -> new OutputBuilderImpl().add(new TextImpl(stringLiteral(sc.constant())));
            case CharConstant cc -> new OutputBuilderImpl().add(new TextImpl(charLiteral(cc.constant())));
            case IntConstant ic when ic.constant() == Integer.MIN_VALUE -> text("Int.MIN_VALUE");
            case LongConstant lc when lc.constant() == Long.MIN_VALUE -> text("Long.MIN_VALUE");
            // from the value, never the Java spelling (#49): Kotlin has no octal '017' and no lowercase 'l' suffix
            case IntConstant ic -> text(Integer.toString(ic.constant()));
            case LongConstant lc -> text(lc.constant() + "L");
            case DoubleConstant dc -> text(doubleLiteral(dc.constant()));
            case FloatConstant fc -> text(floatLiteral(fc.constant()));
            case ByteConstant bc -> text(Byte.toString(bc.constant()));
            case ShortConstant sc -> text(Short.toString(sc.constant()));
            case CommaExpression ce -> ce.expressions().stream().map(x -> printStatement(x, q))
                    .collect(OutputBuilderImpl.joining(SpaceEnum.NEWLINE, GuideImpl.generatorForBlock()));
            default -> {
                // constants (int, long, boolean, null) and anything unknown: as in Java
                if (!(e instanceof ConstantExpression<?>)) {
                    KotlinContext.message(KotlinPrintCode.JAVA_FALLBACK, e, e.getClass().getSimpleName());
                }
                yield e.print(q);
            }
        };
    }

    /** An expression whose value is discarded: an expression statement, a for-loop update, a lambda body. */
    public static OutputBuilder printStatement(Expression e, Qualification q) {
        if (e instanceof Assignment a && chainedToLocal(a) != null) {
            // guava's RateLimiter.mutex(): mutexDoNotUseDirectly = mutex = new Object() as mutex = Any(), then
            // mutexDoNotUseDirectly = mutex. As Any().also { mutex = it }, a local a lambda assigns gets no smart casts
            // anywhere (return mutex, where it is an Any?)
            Assignment inner = chainedToLocal(a);
            List<OutputBuilder> lines = new ArrayList<>();
            lines.add(assignmentAsStatement(inner, q));
            HOISTED.get().add(inner);
            try {
                lines.add(assignmentAsStatement(a, q));
            } finally {
                HOISTED.get().remove(inner);
            }
            return lines.stream().collect(OutputBuilderImpl.joining(SpaceEnum.NEWLINE, GuideImpl.generatorForBlock()));
        }
        if (e instanceof Assignment a) return assignmentAsStatement(a, q);
        if (e instanceof EnclosedExpression ee) return printStatement(ee.inner(), q);
        if (e instanceof MethodCall mc) {
            List<Assignment> hoisted = hoistable(mc);
            if (!hoisted.isEmpty()) return hoisted(mc, hoisted, q);
        }
        return print(e, q);
    }

    /**
     * {@code target = local = value} as a statement, where the target's own evaluation has no effect (a local, a
     * field of this or a static one): the inner assignment, to a local, can go first. Null otherwise.
     */
    private static Assignment chainedToLocal(Assignment a) {
        if (!KotlinContext.translatingJava() || !plainAssignment(a)) return null;
        if (!(unwrap(a.value()) instanceof Assignment inner) || !plainAssignment(inner)
            || !(inner.variableTarget() instanceof LocalVariable)) {
            return null;
        }
        boolean pureTarget = a.variableTarget() instanceof LocalVariable
                || a.variableTarget() instanceof FieldReference fr && (fr.scope() == null || fr.fieldInfo().isStatic()
                        || unwrap(fr.scope()) instanceof VariableExpression s && s.variable() instanceof This);
        return pureTarget ? inner : null;
    }

    private static boolean plainAssignment(Assignment a) {
        return a.prefixPrimitiveOperator() == null
               && (a.assignmentOperator() == null || "=".equals(a.assignmentOperator().name()));
    }

    // assignments printed before the statement they are an argument of; in it, they are their target
    private static final ThreadLocal<Set<Expression>> HOISTED =
            ThreadLocal.withInitial(() -> Collections.newSetFromMap(new IdentityHashMap<>()));

    /**
     * {@code map.put(k, lst = new ArrayList<>())} as a statement: {@code lst = ArrayList()} first, then
     * {@code map.put(k, lst)}. As a value, the assignment is {@code ArrayList().also { lst = it }}, and a local a lambda
     * assigns gets no smart casts anywhere ({@code lst.add(id)} on the next line). Only where Java evaluates nothing
     * with an effect before the assignment: a receiver and earlier arguments that are variables or constants, none of
     * them the assigned local.
     */
    private static List<Assignment> hoistable(MethodCall mc) {
        List<Assignment> hoisted = new ArrayList<>();
        Set<Variable> assigned = new HashSet<>();
        if (!mc.objectIsImplicit() && mc.object() != null && !pure(mc.object(), assigned)) return hoisted;
        for (Expression argument : mc.parameterExpressions()) {
            if (unwrap(argument) instanceof Assignment a && a.prefixPrimitiveOperator() == null
                && (a.assignmentOperator() == null || "=".equals(a.assignmentOperator().name()))
                && a.variableTarget() instanceof LocalVariable
                && !(unwrap(a.value()) instanceof Assignment)) {
                hoisted.add(a);
                assigned.add(a.variableTarget());
            } else if (!pure(argument, assigned)) {
                break;
            }
        }
        // the receiver is evaluated before any argument: it must not read what an argument assigns
        if (!mc.objectIsImplicit() && mc.object() != null && !pure(mc.object(), assigned)) return List.of();
        return hoisted;
    }

    /** A constant, or a variable read (through fields of variables) that is none of {@code assigned}. */
    private static boolean pure(Expression e, Set<Variable> assigned) {
        Expression x = unwrap(e);
        if (x instanceof ConstantExpression<?>) return true;
        if (!(x instanceof VariableExpression ve) || assigned.contains(ve.variable())) return false;
        return switch (ve.variable()) {
            case FieldReference fr -> fr.isStatic() || fr.scope() == null || pure(fr.scope(), assigned);
            case DependentVariable dv -> false;
            default -> true;
        };
    }

    private static OutputBuilder hoisted(MethodCall mc, List<Assignment> hoisted, Qualification q) {
        List<OutputBuilder> lines = new ArrayList<>();
        hoisted.forEach(a -> lines.add(assignmentAsStatement(a, q)));
        HOISTED.get().addAll(hoisted);
        try {
            lines.add(print(mc, q));
        } finally {
            hoisted.forEach(HOISTED.get()::remove);
        }
        return lines.stream().collect(OutputBuilderImpl.joining(SpaceEnum.NEWLINE, GuideImpl.generatorForBlock()));
    }

    private static OutputBuilder text(String s) {
        return new OutputBuilderImpl().add(new TextImpl(s));
    }

    // ---------------------------------------------------------------- variables

    static OutputBuilder variable(Variable v, Qualification q) {
        return switch (v) {
            case This t -> new OutputBuilderImpl().add(new TextImpl(thisOrSuper(t, q)));
            case FieldReference fr -> fieldReference(fr, q);
            case DependentVariable dv -> new OutputBuilderImpl().add(KotlinNullability.asserted(dv.arrayExpression(), q))
                    .add(SymbolEnum.LEFT_BRACKET).add(arrayIndex(dv.indexExpression(), q)).add(SymbolEnum.RIGHT_BRACKET);
            default -> {
                Supplier<OutputBuilder> pattern = KotlinContext.patternVariable(v);
                yield pattern != null ? pattern.get() : new OutputBuilderImpl().add(new TextImpl(KotlinNames.name(v.simpleName())));
            }
        };
    }

    /**
     * {@code this}, {@code this@Outer}, {@code super}, {@code super<Iface>}. The interface by the name Kotlin resolves:
     * jenkins's AbstractProject writes {@code super<ParameterizedJobMixIn.ParameterizedJob>}, a nested interface it does
     * not import.
     */
    private static String thisOrSuper(This t, Qualification q) {
        TypeInfo explicit = t.explicitlyWriteType();
        if (t.writeSuper()) return explicit == null ? "super" : "super<" + KotlinTypeName.name(explicit, q) + ">";
        if (explicit == null && IN_ANONYMOUS_SUPER_ARGUMENTS.get() && t.typeInfo() != null && !t.typeInfo().isAnonymous()) {
            // guava's Joiner.useForNull: new Joiner(this) { … }. In an object expression's supertype call, Kotlin's
            // this is not the enclosing instance
            return "this@" + KotlinTypePrinter.simpleName(t.typeInfo());
        }
        return explicit == null ? "this" : "this@" + KotlinTypePrinter.simpleName(explicit);
    }

    /**
     * A field of this local or anonymous class, own or inherited, named as a parameter or local variable of an
     * enclosing method. Java's member wins there, Kotlin's captured local: {@code this.x}. guava's Streams.mapWithIndex:
     * Splitr's fromSpliterator is its MapWithIndexSpliterator's part, not the method's whole spliterator.
     */
    private static boolean shadowedByCapturedLocal(TypeInfo current, TypeInfo owner, String name) {
        if (current == null || owner == null || !isSubtype(current, owner, new HashSet<>())) return false;
        for (TypeInfo t = current; t != null; t = CstQueries.enclosing(t)) {
            MethodInfo method = t.enclosingMethod();
            if (method == null) continue;
            if (method.parameters().stream().anyMatch(p -> p.name().equals(name))) return true;
            boolean[] declared = {false};
            if (method.methodBody() != null) {
                method.methodBody().visit((Element e) -> {
                    if (e instanceof LocalVariableCreation lvc
                        && lvc.localVariableStream().anyMatch(lv -> lv.simpleName().equals(name))) {
                        declared[0] = true;
                    }
                    return !declared[0];
                });
            }
            if (declared[0]) return true;
        }
        return false;
    }

    private static final ThreadLocal<Boolean> IN_ANONYMOUS_SUPER_ARGUMENTS = ThreadLocal.withInitial(() -> false);

    private static OutputBuilder fieldReference(FieldReference fr, Qualification q) {
        String name = KotlinFieldPrinter.name(fr.fieldInfo());
        Expression scope = fr.scope();
        if (fr.isStatic()) {
            TypeInfo owner = fr.fieldInfo().owner();
            // Kotlin inherits no statics: unqualified only when the owner's companion is in scope
            if (fr.isDefaultScope() && (KotlinContext.typeInScope(owner) || KotlinTypePrinter.fromKotlinSource(owner))) {
                return text(name);
            }
            return text(KotlinTypeName.staticOwner(owner, q) + "." + name);
        }
        if (fr.isDefaultScope() || scope == null) {
            TypeInfo current = KotlinContext.currentType();
            TypeInfo owner = fr.fieldInfo().owner();
            if (current != null && owner != null && current != owner && !current.isAnonymous()
                && KotlinFieldPrinter.mappedPropertyOf(current, fr.fieldInfo().name())) {
                // guava's DenseImmutableTable.Column, an inner ImmutableMap: Java's values is the outer table's field,
                // Kotlin's the inherited Map.values property
                return text("this@" + KotlinTypePrinter.simpleName(owner) + "." + name);
            }
            return text(KotlinContext.shadowedByParameter(fr.fieldInfo().name())
                        || shadowedByCapturedLocal(current, owner, fr.fieldInfo().name()) ? "this." + name : name);
        }
        return new OutputBuilderImpl().add(KotlinNullability.receiverWithDot(scope, q)).add(new TextImpl(name));
    }

    // ---------------------------------------------------------------- calls

    /** A call is printed: the per-expression nullability facts are asked for with it (its receiver, its arguments). */
    private static OutputBuilder inCall(Expression call, Supplier<OutputBuilder> printer) {
        KotlinContext.pushCall(call);
        try {
            return printer.get();
        } finally {
            KotlinContext.popCall();
        }
    }

    /**
     * ⛔ #103: a call on {@code super} keeps its {@code super.}. The object is the same {@code This} pseudo-variable
     * as an implicit {@code this}, distinguished only by {@link This#writeSuper()}; dropping it like an implicit
     * {@code this} turned {@code return super.addAll(c)} in an override into {@code return addAll(c)}: a call to
     * itself.
     */
    private static OutputBuilder methodCall(MethodCall mc, Qualification q) {
        OutputBuilder b = new OutputBuilderImpl();
        Expression object = mc.object();
        if (KotlinMappedMembers.isMonitorMethod(mc.methodInfo())) {
            // lock.notifyAll() -> (lock as java.lang.Object).notifyAll()
            OutputBuilder receiver = object == null || mc.objectIsImplicit() ? text("this") : print(object, q);
            return b.add(SymbolEnum.LEFT_PARENTHESIS).add(receiver).add(SpaceEnum.ONE).add(KotlinKeyword.AS)
                    .add(SpaceEnum.ONE).add(new TextImpl("java.lang.Object")).add(SymbolEnum.RIGHT_PARENTHESIS)
                    .add(SymbolEnum.DOT).add(new TextImpl(mc.methodInfo().name()))
                    .add(arguments(mc.parameterExpressions(), mc.methodInfo(), q));
        }
        // super.toArray() in a subclass of a Java collection class (AbstractCollection): Kotlin sees Java's toArray as
        // the superclass's member, and `super` is no value to cast or to call an extension on
        boolean onSuper = object instanceof VariableExpression sv && sv.variable() instanceof This st && st.writeSuper();
        if (object != null && !mc.objectIsImplicit() && !onSuper && notReifiable(expectedElement(mc)) && (toArrayOf(mc.methodInfo())
                && mc.parameterExpressions().getFirst().parameterizedType() != null
                && mc.parameterExpressions().getFirst().parameterizedType().arrays() == 1
                && mc.parameterExpressions().getFirst().parameterizedType().componentType().typeParameter() != null
            || toArray(mc.methodInfo()) && typeVariableElement(object, mc.methodInfo().typeInfo()))) {
            // delegate().toArray(array) with a T[]: toTypedArray<T>() wants a reified T, and Java fills and returns the
            // array it is handed (guava-testlib checks it); also where the expected element is a type variable
            // (ForwardingCollection's T[] toArray(T[]), whose result is Array<T?>). delegate().toArray() on a
            // Collection<E>: no Collection<Any>
            // where E may be nullable. Java's own toArray, through java.util.Collection, whose platform array fits
            return b.add(SymbolEnum.LEFT_PARENTHESIS).add(print(object, q)).add(SpaceEnum.ONE).add(KotlinKeyword.AS)
                    .add(SpaceEnum.ONE).add(new TextImpl("java.util.Collection<*>")).add(SymbolEnum.RIGHT_PARENTHESIS)
                    .add(SymbolEnum.DOT).add(new TextImpl("toArray"))
                    .add(arguments(mc.parameterExpressions(), mc.methodInfo(), q));
        }
        if (object != null && !mc.objectIsImplicit() && "compareTo".equals(mc.methodInfo().name())
            && mc.parameterExpressions().size() == 1 && !(unwrap(object) instanceof Cast)
            && rawComparableReceiver(object.parameterizedType())) {
            // guava's Range.compareOrThrow(Comparable left, Comparable right): left.compareTo(right) on a raw
            // Comparable, or a C extends Comparable (RegularContiguousSet), which Kotlin's Comparable<*> refuses
            KotlinContext.message(KotlinPrintCode.UNCHECKED_CAST, object, KotlinContext.describe(object));
            return b.add(SymbolEnum.LEFT_PARENTHESIS).add(print(object, q)).add(SpaceEnum.ONE).add(KotlinKeyword.AS)
                    .add(SpaceEnum.ONE).add(new TextImpl("Comparable<Any?>")).add(SymbolEnum.RIGHT_PARENTHESIS)
                    .add(SymbolEnum.DOT).add(new TextImpl("compareTo"))
                    .add(arguments(mc.parameterExpressions(), mc.methodInfo(), q));
        }
        if (KotlinMappedMembers.isJavaStringOnly(mc.methodInfo()) && object != null && !mc.objectIsImplicit()) {
            // s.stripTrailing() -> (s as java.lang.String).stripTrailing()
            return b.add(SymbolEnum.LEFT_PARENTHESIS)
                    .add(KotlinNullability.asserted(object, KotlinPrintCode.ASSERT_AT_DEREFERENCE, q))
                    .add(SpaceEnum.ONE).add(KotlinKeyword.AS).add(SpaceEnum.ONE).add(new TextImpl("java.lang.String"))
                    .add(SymbolEnum.RIGHT_PARENTHESIS).add(SymbolEnum.DOT).add(new TextImpl(mc.methodInfo().name()))
                    .add(arguments(mc.parameterExpressions(), mc.methodInfo(), q));
        }
        if (KotlinMappedMembers.isUnboxing(mc.methodInfo()) && object != null && !mc.objectIsImplicit()) {
            return KotlinNullability.asserted(object, KotlinPrintCode.ASSERT_AT_UNBOXING, q);
        }
        if (KotlinContext.translatingJava() && KotlinMappedMembers.isRequireNonNullElse(mc.methodInfo())) {
            // Objects.requireNonNullElseGet(expirationDate, LocalDate::now): (expirationDate ?: LocalDate.now())
            Expression fallback = mc.parameterExpressions().get(1);
            OutputBuilder otherwise = "requireNonNullElse".equals(mc.methodInfo().name()) ? print(fallback, q)
                    : supplied(fallback, q);
            return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS)
                    .add(operand(PrecedenceEnum.ASSIGNMENT, mc.parameterExpressions().getFirst(), q))
                    .add(KotlinSymbols.binary("?:")).add(otherwise).add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        if (KotlinMappedMembers.isRequireNonNull(mc.methodInfo())) {
            Expression checked = mc.parameterExpressions().getFirst();
            if (KotlinNullability.declaredNullableVariable(checked)) {
                // guava's ImmutableSortedMap.fromEntries: requireNonNull(e1) of a comparator lambda's Entry? parameter.
                // The check is the assertion: a fact that holds because of it says nothing to Kotlin before it
                KotlinContext.message(KotlinPrintCode.ASSERT_AT_DEREFERENCE, checked, KotlinContext.describe(checked));
                KotlinSmartCasts.assertedAt(checked);
                return receiver(checked, q).add(KotlinNullability.NOT_NULL);
            }
            return KotlinNullability.asserted(checked, q);
        }
        if (object instanceof VariableExpression ve && ve.variable() instanceof This t) {
            if (t.writeSuper() || (t.explicitlyWriteType() != null && !mc.objectIsImplicit())) {
                b.add(new TextImpl(thisOrSuper(t, q))).add(SymbolEnum.DOT);
            }
        } else if (object instanceof TypeExpression te) {
            TypeInfo owner = mc.methodInfo().typeInfo();
            if (!mc.objectIsImplicit() || !KotlinContext.typeInScope(owner) && !KotlinTypePrinter.fromKotlinSource(owner)) {
                // SingleClassesTest.collectClasses(f), declared in SingleClassesTestBase: a companion's members are
                // not inherited, so the declaring type names them
                // nor does a class of ours give a Java superclass's statics: jenkins's hudson.util.HttpResponses
                // extends Stapler's, whose ok() is called as HttpResponses.ok()
                TypeInfo written = te.parameterizedType().typeInfo();
                TypeInfo named = mc.methodInfo().isStatic() && written != owner
                                 && (KotlinNullability.translated(owner) || KotlinNullability.translated(written))
                        ? owner : written;
                b.add(new TextImpl(KotlinTypeName.staticOwner(named, q))).add(SymbolEnum.DOT);
            }
        } else if (object != null && !mc.objectIsImplicit()) {
            String erased = rawReceiver(object, mc.methodInfo()) ? KotlinTypeName.erased(object.parameterizedType(), q) : null;
            if (erased != null) {
                // nacos's DefaultPublisher: subscriber.onEvent(event) on a raw Subscriber, Kotlin's Subscriber<*>,
                // whose onEvent(T) takes nothing: the erasure Java calls it on, an unchecked cast
                KotlinContext.message(KotlinPrintCode.UNCHECKED_CAST, object, KotlinContext.describe(object));
                b.add(SymbolEnum.LEFT_PARENTHESIS).add(operand(PrecedenceEnum.CAST, object, q)).add(SpaceEnum.ONE)
                        .add(KotlinKeyword.AS).add(SpaceEnum.ONE).add(new TextImpl(erased))
                        .add(SymbolEnum.RIGHT_PARENTHESIS).add(SymbolEnum.DOT);
            } else if ("javaClass".equals(KotlinMappedMembers.property(mc.methodInfo()))
                       && KotlinTypeName.nullableTypeVariable(KotlinNullability.kotlinType(object))
                       && !KotlinNullability.nullableInKotlin(object)) {
                // nacos's NacosServiceLoader: instance.getClass() of a T, which Kotlin's javaClass takes only as an
                // Any; Java throws for a null there
                KotlinContext.message(KotlinPrintCode.ASSERT_AT_DEREFERENCE, object, KotlinContext.describe(object));
                b.add(receiver(object, q)).add(KotlinNullability.NOT_NULL).add(SymbolEnum.DOT);
            } else {
                b.add(KotlinNullability.receiverWithDot(object, q));
            }
        }
        if (KotlinTypePrinter.isRecordAccessor(mc.methodInfo()) || KotlinTypePrinter.isAnnotationElement(mc.methodInfo())) {
            // a data class's property; an annotation's element, Java's too, which Kotlin reads as a property
            b.add(new TextImpl(KotlinNames.name(mc.methodInfo().name()))); // a data class property
            ParameterizedType result = mc.methodInfo().returnType();
            if (KotlinTypePrinter.isAnnotationElement(mc.methodInfo()) && result.typeInfo() != null
                && "java.lang.Class".equals(result.typeInfo().fullyQualifiedName())) {
                // @JsonSubTypes.Type's Class<?> value() is a KClass<*> property in Kotlin: .java is Java's Class
                if (result.arrays() == 0) b.add(SymbolEnum.DOT).add(new TextImpl("java"));
                else if (result.arrays() == 1) b.add(new TextImpl(".map { it.java }.toTypedArray()"));
            }
            return b;
        }
        if (KotlinMappedMembers.isRemoveAt(mc.methodInfo())) {
            return b.add(new TextImpl("removeAt")).add(arguments(mc.parameterExpressions(), q));
        }
        if (toArrayOf(mc.methodInfo()) && object != null && !mc.objectIsImplicit() && !onSuper) {
            // c.toArray(new X[0]): Kotlin's collections have no toArray(T[]); toTypedArray<X>() types the array as
            // Java's argument does (Kotlin's arrays are invariant, its Collection<out E> is not), with the element
            // state of what it initializes
            ParameterizedType array = mc.parameterExpressions().getFirst().parameterizedType();
            ParameterizedType expected = expectedElement(mc);
            // nor does a non-null element apply to nullable ones: jenkins's CLICommand, a List<String?> args into
            // args4j's parseArgument(String...) as args.toTypedArray<String?>()
            ParameterizedType receiver = KotlinNullability.kotlinType(object);
            boolean nullableElements = receiver != null && receiver.arrays() == 0 && receiver.parameters().size() == 1
                                       && KotlinNullability.isNullable(receiver.parameters().getFirst());
            String element = expected != null ? KotlinTypeName.of(expected, q)
                    : array == null || array.arrays() != 1 ? null : KotlinTypeName.of(array.componentType()
                    .withNullable(nullableElements ? NullableState.NULLABLE
                            : NullableState.NONNULL), q);
            if (element != null && uncheckedElement(object, mc.parameterExpressions().getFirst())) {
                // guava's JdkBackedImmutableMultiset: entries.toArray((Entry<E>[]) new Entry<?>[0]) on a
                // Collection<? extends Entry<? extends E>>: Java's cast is unchecked, and so is the receiver's here,
                // without which toTypedArray<Entry<E>?>() does not apply
                KotlinContext.message(KotlinPrintCode.UNCHECKED_CAST, object, KotlinContext.describe(object));
                return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(print(object, q)).add(SpaceEnum.ONE)
                        .add(KotlinKeyword.AS).add(SpaceEnum.ONE).add(new TextImpl("Collection<" + element + ">"))
                        .add(SymbolEnum.RIGHT_PARENTHESIS).add(SymbolEnum.DOT)
                        .add(new TextImpl("toTypedArray<" + element + ">()"));
            }
            return b.add(new TextImpl(element == null ? "toTypedArray()" : "toTypedArray<" + element + ">()"));
        }
        if (toArray(mc.methodInfo()) && object != null && !mc.objectIsImplicit() && !onSuper) {
            // c.toArray(): Kotlin's collections have no toArray() either. toTypedArray<Any?>() or <Any>(), as Java's
            // Object[] prints here (a Collection<out E> is a Collection of either): typed by the collection, a local
            // would be an Array<String> where Java declares an Object[]
            ParameterizedType result = KotlinNullability.kotlinType(mc);
            ParameterizedType expected = expectedElement(mc);
            ParameterizedType component = result == null || result.arrays() != 1 ? null : result.componentType();
            if (expected == null && component != null && !KotlinNullability.isNullable(component)
                && nullableElements(object)) {
                // collection.toArray() of a Collection<out Number?> (guava's Ints.toArray): Kotlin's toTypedArray<T>
                // wants a T the elements fit, Java's Object[] holds the nulls too
                component = component.withNullable(NullableState.NULLABLE);
            }
            String element = expected != null ? KotlinTypeName.of(expected, q)
                    : component == null ? null : KotlinTypeName.of(component, q);
            return b.add(new TextImpl(element == null ? "toTypedArray()" : "toTypedArray<" + element + ">()"));
        }
        String mapped = KotlinMappedMembers.property(mc.methodInfo());
        if (mapped != null) return b.add(new TextImpl(mapped));
        if (KotlinMappedMembers.isIndexGet(mc.methodInfo())) {
            // s.charAt(i) -> s[i]; the receiver was written above, with a dot that must go
            OutputBuilder indexed = new OutputBuilderImpl();
            if (object != null && !mc.objectIsImplicit()) indexed.add(KotlinNullability.asserted(object, q));
            else indexed.add(text("this"));
            return indexed.add(SymbolEnum.LEFT_BRACKET).add(print(mc.parameterExpressions().getFirst(), q))
                    .add(SymbolEnum.RIGHT_BRACKET);
        }
        String renamed = KotlinMappedMembers.function(mc.methodInfo());
        if (renamed != null) {
            return b.add(new TextImpl(renamed)).add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
        }
        if (charsetNameAt(mc.methodInfo()) >= 0) {
            // str.getBytes(encoding) with a charset's name: Kotlin's toByteArray takes a Charset (nacos's IoUtils)
            return b.add(new TextImpl("toByteArray")).add(SymbolEnum.LEFT_PARENTHESIS)
                    .add(charsetOf(mc.parameterExpressions().getFirst(), q)).add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        String sameArguments = KotlinMappedMembers.renamed(mc.methodInfo());
        if (sameArguments != null) {
            return b.add(new TextImpl(sameArguments)).add(arguments(mc.parameterExpressions(), mc.methodInfo(), q));
        }
        if (KotlinMappedMembers.isSplit(mc.methodInfo())) {
            // Java's split drops trailing empty strings, and returns an array. A positive limit keeps them, as
            // Kotlin's does (nacos's groupServiceName.split(SPLITER, 2)); a negative one is no limit, keeping them
            List<Expression> args = mc.parameterExpressions();
            Integer limit = args.size() == 2 && unwrap(args.get(1)) instanceof IntConstant ic ? ic.constant() : null;
            if (args.size() == 2 && (limit == null || limit != 0)) {
                if (limit == null) {
                    // Kotlin rejects a negative limit, Java's "no limit", which is Kotlin's 0; a computed 0 keeps the
                    // trailing empty strings Java's drops
                    OutputBuilder l = operand(PrecedenceEnum.ASSIGNMENT, args.get(1), q);
                    return b.add(new TextImpl("split")).add(SymbolEnum.LEFT_PARENTHESIS)
                            .add(receiver(args.getFirst(), q)).add(SymbolEnum.DOT).add(new TextImpl("toRegex"))
                            .add(SymbolEnum.OPEN_CLOSE_PARENTHESIS).add(SymbolEnum.COMMA)
                            .add(new TextImpl("maxOf")).add(SymbolEnum.LEFT_PARENTHESIS).add(l).add(SymbolEnum.COMMA)
                            .add(new TextImpl("0")).add(SymbolEnum.RIGHT_PARENTHESIS)
                            .add(SymbolEnum.RIGHT_PARENTHESIS).add(SymbolEnum.DOT)
                            .add(new TextImpl("toTypedArray")).add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
                }
                OutputBuilder call = b.add(new TextImpl("split")).add(SymbolEnum.LEFT_PARENTHESIS)
                        .add(receiver(args.getFirst(), q)).add(SymbolEnum.DOT).add(new TextImpl("toRegex"))
                        .add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
                if (limit > 0) call.add(SymbolEnum.COMMA).add(new TextImpl(Integer.toString(limit)));
                return call.add(SymbolEnum.RIGHT_PARENTHESIS).add(SymbolEnum.DOT).add(new TextImpl("toTypedArray"))
                        .add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
            }
            return b.add(new TextImpl("split")).add(SymbolEnum.LEFT_PARENTHESIS)
                    .add(receiver(args.getFirst(), q)).add(SymbolEnum.DOT)
                    .add(new TextImpl("toRegex")).add(SymbolEnum.OPEN_CLOSE_PARENTHESIS).add(SymbolEnum.RIGHT_PARENTHESIS)
                    .add(SymbolEnum.DOT).add(new TextImpl("dropLastWhile { it.isEmpty() }"))
                    .add(SymbolEnum.DOT).add(new TextImpl("toTypedArray")).add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
        }
        KotlinMappedMembers.Regex regex = KotlinMappedMembers.regex(mc.methodInfo());
        if (regex != null) {
            // s.replaceAll(r, x) -> s.replace(r.toRegex(), x): Kotlin's replace(String, String) is literal
            List<Expression> args = mc.parameterExpressions();
            OutputBuilder call = b.add(new TextImpl(regex.kotlinName())).add(SymbolEnum.LEFT_PARENTHESIS)
                    .add(receiver(args.getFirst(), q)).add(SymbolEnum.DOT).add(new TextImpl("toRegex"))
                    .add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
            for (Expression a : args.subList(1, args.size())) call.add(SymbolEnum.COMMA).add(print(a, q));
            return call.add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        if ("regionMatches".equals(mc.methodInfo().name()) && mc.parameterExpressions().size() == 5
            && "java.lang.String".equals(mc.methodInfo().typeInfo().fullyQualifiedName())) {
            // Java's regionMatches(ignoreCase, toffset, other, ooffset, len) is Kotlin's
            // regionMatches(thisOffset, other, otherOffset, length, ignoreCase) (nacos's StringUtils)
            List<Expression> args = mc.parameterExpressions();
            OutputBuilder call = b.add(new TextImpl("regionMatches")).add(SymbolEnum.LEFT_PARENTHESIS);
            for (int i = 1; i < 5; i++) call.add(print(args.get(i), q)).add(SymbolEnum.COMMA);
            return call.add(new TextImpl("ignoreCase =")).add(print(args.getFirst(), q)).add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        if (KotlinMappedMembers.isEqualsIgnoreCase(mc.methodInfo())
            || KotlinMappedMembers.isCompareToIgnoreCase(mc.methodInfo())) {
            // jenkins's Functions: a.getName().compareToIgnoreCase(b.getName()), compareTo(…, ignoreCase = true).
            // Kotlin's equals takes a String?, as Java's does; its compareTo a String, where Java's throws on null
            boolean equals = KotlinMappedMembers.isEqualsIgnoreCase(mc.methodInfo());
            Expression other = mc.parameterExpressions().getFirst();
            return b.add(new TextImpl(equals ? "equals" : "compareTo")).add(SymbolEnum.LEFT_PARENTHESIS)
                    .add(!equals && !(unwrap(other) instanceof NullConstant) && KotlinNullability.nullableInKotlin(other)
                            ? KotlinNullability.asserted(other, KotlinPrintCode.ASSERT_INTO_NON_NULL, q) : print(other, q))
                    .add(SymbolEnum.COMMA).add(new TextImpl("ignoreCase = true")).add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        // Iterators.<@Nullable Entry<K, V>>getNext(it, null): the type-use annotation's state, as in a class header
        String typeArguments = !mc.typeArguments().isEmpty() ? explicitTypeArguments(mc, q)
                : comparingKeyCall(mc) ? comparedType(mc, q) : resultOnlyOrLambdaOnly(mc, q);
        String voidNull = typeArguments == null ? nullIntoVoid(mc, q) : null;
        if (voidNull != null) {
            // guava's Futures.submit: TrustedListenableFutureTask.create(runnable, null) into a <@Nullable Void>
            // task, create's result a plain V. Kotlin's Void is Unit, which takes no null: the call takes Unit?, and
            // its result is cast to the Unit one, unchecked and erased; get() still returns Java's null
            KotlinContext.message(KotlinPrintCode.UNCHECKED_CAST, mc, KotlinContext.describe(mc));
            b.add(new TextImpl(KotlinNames.name(mc.methodInfo().name()) + voidNull))
                    .add(arguments(mc.parameterExpressions(), mc.methodInfo(), mc, q));
            return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(b).add(SpaceEnum.ONE)
                    .add(KotlinKeyword.AS).add(SpaceEnum.ONE)
                    .add(new TextImpl(KotlinTypeName.of(mc.concreteReturnType()
                            .withNullable(NullableState.NONNULL), q)))
                    .add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        b.add(new TextImpl(KotlinNames.name(mc.methodInfo().name()) + (typeArguments == null ? "" : typeArguments)));
        return b.add(arguments(mc.parameterExpressions(), mc.methodInfo(), mc, q));
    }

    /**
     * Java's explicit type arguments, {@code Ranges.<Integer>range(2, 4)}, with the type-use annotation's state; and,
     * where {@link #widened} prints the call into a declaration whose type argument is nullable, with that state:
     * Kotlin's generics are invariant, {@code range<Int>} is no {@code MutableList<Int?>}.
     */
    private static String explicitTypeArguments(MethodCall mc, Qualification q) {
        List<ParameterizedType> arguments = new ArrayList<>(mc.typeArguments().stream().map(KotlinTypePrinter::declared).toList());
        Map.Entry<MethodCall, ParameterizedType> t = TYPE_ARGUMENTS_TARGET.get();
        MethodInfo m = mc.methodInfo();
        if (t != null && t.getKey() == mc && m.returnType() != null && m.typeParameters().size() == arguments.size()) {
            Map<NamedType, ParameterizedType> concrete;
            try {
                concrete = m.returnType().formalToConcrete(t.getValue());
            } catch (RuntimeException | AssertionError e) {
                concrete = Map.of();
            }
            for (int i = 0; i < arguments.size(); i++) {
                ParameterizedType target = concrete.get(m.typeParameters().get(i));
                ParameterizedType argument = arguments.get(i);
                if (target != null && target.wildcard() == null && KotlinNullability.isNullable(target)
                    && sameUpToStates(target, argument)) {
                    arguments.set(i, argument.withNullable(NullableState.NULLABLE));
                }
            }
        }
        return arguments.stream().map(a -> KotlinTypeName.of(a, q)).collect(Collectors.joining(", ", "<", ">"));
    }

    /** The call with explicit type arguments that {@link #widened} prints into a declaration of this type. */
    private static final ThreadLocal<Map.Entry<MethodCall, ParameterizedType>> TYPE_ARGUMENTS_TARGET = new ThreadLocal<>();

    /** The method returns a type whose type arguments Kotlin types nullable: {@code Ordering<@Nullable S>}. */
    private static boolean nullableArgument(MethodInfo methodInfo) {
        ParameterizedType verdict = KotlinNullability.returnType(methodInfo);
        ParameterizedType declared = KotlinTypePrinter.declaredArguments(methodInfo.returnType());
        return Stream.of(verdict, declared).anyMatch(t -> t != null
                && t.parameters().stream().anyMatch(KotlinNullability::isNullable));
    }

    // calls assigned to a raw variable or returned from a raw method: nothing fixes their type arguments
    private static final ThreadLocal<Set<Expression>> RAW_TARGET =
            ThreadLocal.withInitial(() -> Collections.newSetFromMap(new IdentityHashMap<>()));

    /**
     * A generic class constructed raw, {@code new HashMap()}: no type arguments written, nor a diamond, into a raw
     * target, which fixes none. Not where the target is typed, {@code List<String> l = new ArrayList()}: Kotlin infers.
     */
    private static boolean rawConstruction(ConstructorCall cc, ParameterizedType type) {
        if (!RAW_TARGET.get().contains(cc) || cc.diamond() == null || !cc.diamond().isNo()) return false;
        return rawGeneric(type);
    }

    /** A generic class without type arguments, or with {@code ?} only: Java's raw type, Kotlin's star projection. */
    private static boolean rawGeneric(ParameterizedType type) {
        if (type == null || type.typeInfo() == null || type.arrays() > 0 || type.typeInfo().typeParameters().isEmpty()) {
            return false;
        }
        return type.parameters().isEmpty() || type.parameters().stream().allMatch(ParameterizedType::isUnboundWildcard);
    }

    /**
     * The index of a String's {@code charsetName} parameter, where Kotlin's member or constructor takes a Charset:
     * {@code getBytes(String)}, {@code new String(byte[], String)}, {@code new String(byte[], int, int, String)}; -1
     * for any other.
     */
    private static int charsetNameAt(MethodInfo m) {
        if (!KotlinContext.translatingJava() || m == null || m.parameters().isEmpty()
            || !"java.lang.String".equals(m.typeInfo().fullyQualifiedName())) return -1;
        int last = m.parameters().size() - 1;
        boolean name = m.parameters().get(last).parameterizedType().isJavaLangString();
        if (!name) return -1;
        if ("getBytes".equals(m.name()) && last == 0) return 0;
        boolean bytes = m.parameters().getFirst().parameterizedType().arrays() == 1
                        && m.parameters().getFirst().parameterizedType().componentType().isPrimitiveExcludingVoid();
        return m.isConstructor() && bytes && (last == 1 || last == 3) ? last : -1;
    }

    /** {@code charset(name)}: Kotlin's Charset of a name, which throws as Java's would for an unsupported one. */
    private static OutputBuilder charsetOf(Expression name, Qualification q) {
        return new OutputBuilderImpl().add(new TextImpl("charset")).add(SymbolEnum.LEFT_PARENTHESIS)
                .add(KotlinNullability.asserted(name, KotlinPrintCode.ASSERT_INTO_NON_NULL, q))
                .add(SymbolEnum.RIGHT_PARENTHESIS);
    }

    /**
     * A raw receiver of a member whose parameters take its class's type variables: Kotlin's star projection of the
     * raw type takes nothing there.
     */
    private static boolean rawReceiver(Expression object, MethodInfo method) {
        ParameterizedType t = object.parameterizedType();
        if (!KotlinContext.translatingJava() || method == null || method.isStatic() || t == null || t.typeInfo() == null
            || t.arrays() > 0 || !t.parameters().isEmpty() || t.typeInfo().typeParameters().isEmpty()
            || unwrap(object) instanceof TypeExpression) return false;
        // a raw Comparable's compareTo has its own cast, to Comparable<Any?>
        if ("compareTo".equals(method.name())) return false;
        List<TypeParameter> own = method.typeInfo().typeParameters();
        return !own.isEmpty() && method.parameters().stream()
                .anyMatch(p -> own.stream().anyMatch(tp -> CstQueries.mentions(p.parameterizedType(), tp)));
    }

    /**
     * The call's type arguments, a {@code Unit?} for each the call instantiates {@code Void}, when a null literal goes
     * into a parameter typed by that type variable, which the verdicts hold non-null; null otherwise. See the caller.
     */
    private static String nullIntoVoid(MethodCall mc, Qualification q) {
        MethodInfo m = mc.methodInfo();
        if (!KotlinContext.translatingJava() || m.typeParameters().isEmpty() || m.returnType() == null
            || mc.concreteReturnType() == null || !KotlinNullability.translated(m.typeInfo())) return null;
        Map<NamedType, ParameterizedType> concrete =
                m.returnType().formalToConcrete(mc.concreteReturnType());
        boolean found = false;
        List<Expression> args = mc.parameterExpressions();
        for (int i = 0; i < m.parameters().size() && i < args.size(); i++) {
            ParameterizedType p = m.parameters().get(i).parameterizedType();
            if (!(unwrap(args.get(i)) instanceof NullConstant) || p.typeParameter() == null || p.arrays() > 0
                || !m.typeParameters().contains(p.typeParameter())
                || KotlinNullability.isNullable(KotlinNullability.parameterType(m.parameters().get(i)))) continue;
            ParameterizedType c = concrete.get(p.typeParameter());
            if (c != null && c.arrays() == 0 && c.typeInfo() != null
                && "java.lang.Void".equals(c.typeInfo().fullyQualifiedName())) found = true;
        }
        if (!found) return null;
        List<String> printed = new ArrayList<>();
        for (TypeParameter tp : m.typeParameters()) {
            ParameterizedType c = concrete.get(tp);
            if (c == null || c.wildcard() != null || c.typeParameter() == tp) return null;
            boolean isVoid = c.arrays() == 0 && c.typeInfo() != null
                             && "java.lang.Void".equals(c.typeInfo().fullyQualifiedName());
            printed.add(isVoid ? "Unit?" : KotlinTypeName.of(c, q));
        }
        return printed.stream().collect(Collectors.joining(", ", "<", ">"));
    }

    private static String resultOnlyOrLambdaOnly(MethodCall mc, Qualification q) {
        String resultOnly = resultOnlyTypeArguments(mc, q);
        if (resultOnly != null) return resultOnly;
        String lambdaOnly = lambdaOnlyTypeArguments(mc, q);
        if (lambdaOnly != null) return lambdaOnly;
        String besideVarargs = besideVarargsOverload(mc, q);
        if (besideVarargs != null) return besideVarargs;
        String throwsOnly = throwsOnlyTypeArguments(mc, q);
        return throwsOnly != null ? throwsOnly : nullOnlyTypeArguments(mc, q);
    }

    /**
     * jenkins's {@code <T extends Throwable> void runWithLock(ThrowingRunnable<T> runnable) throws T} and
     * {@code <V, T extends Throwable> V callWithLock(ThrowingCallable<V, T>)}: a T only the lambda's throws clause
     * fixes, which Kotlin, without checked exceptions, cannot infer. All type arguments written: such a T is its
     * bound, the others Java's inferred ones. Null when a call has no such T, or an argument cannot be named.
     */
    private static String throwsOnlyTypeArguments(MethodCall mc, Qualification q) {
        MethodInfo m = mc.methodInfo();
        if (!KotlinContext.translatingJava() || m.typeParameters().isEmpty() || m.returnType() == null) return null;
        List<TypeParameter> throwsOnly = m.typeParameters().stream()
                .filter(tp -> throwableBound(tp) != null && !CstQueries.mentions(m.returnType(), tp)).toList();
        if (throwsOnly.isEmpty()) return null;
        // only where a lambda or a reference takes the T: a typed argument fixes it (jenkins's channel.call(new
        // GetEnvVars()), a Callable<EnvVars, IOException>)
        List<Expression> args = mc.parameterExpressions();
        for (int i = 0; i < args.size() && i < m.parameters().size(); i++) {
            ParameterizedType p = m.parameters().get(i).parameterizedType();
            if (throwsOnly.stream().anyMatch(tp -> CstQueries.mentions(p, tp))
                && !(unwrap(args.get(i)) instanceof Lambda) && !(unwrap(args.get(i)) instanceof MethodReference)) {
                return null;
            }
        }
        Map<NamedType, ParameterizedType> concrete = mc.concreteReturnType() == null
                ? Map.of() : m.returnType().formalToConcrete(mc.concreteReturnType());
        List<String> printed = new ArrayList<>();
        for (TypeParameter tp : m.typeParameters()) {
            if (throwsOnly.contains(tp)) {
                printed.add(KotlinTypeName.of(throwableBound(tp).withWildcard(null).withNullable(
                        NullableState.NONNULL), q));
                continue;
            }
            ParameterizedType t = concrete.get(tp);
            if (t == null || t.wildcard() != null || mentionsOutOfScope(t)) return null;
            printed.add(KotlinTypeName.of(t, q));
        }
        return printed.stream().collect(Collectors.joining(", ", "<", ">"));
    }

    /** The bound of a type parameter declared {@code T extends Throwable} (or a subclass); null for any other. */
    private static ParameterizedType throwableBound(TypeParameter tp) {
        if (tp.typeBounds().size() != 1) return null;
        ParameterizedType bound = tp.typeBounds().getFirst();
        Set<TypeInfo> visited = new HashSet<>();
        for (TypeInfo t = bound.typeInfo(); t != null && visited.add(t);
             t = t.parentClass() == null ? null : t.parentClass().typeInfo()) {
            if ("java.lang.Throwable".equals(t.fullyQualifiedName())) return bound.arrays() == 0 ? bound : null;
        }
        return null;
    }

    /**
     * Type arguments Kotlin cannot infer from a test's asserted null ({@link KotlinNullability#testNullAsserted}):
     * {@code g.all(null)} into {@code <X> all(List<X> xs)} is {@code g.all(null!!)}, whose Nothing fixes no X. Where
     * a type parameter is mentioned only by parameters that take such a null, each type parameter takes Java's
     * inferred argument, read off the call's concrete result, or else its bound, or Object:
     * {@code g.all<Any>(null!!)}. Null when there is no such type parameter, or one of the others is not known.
     */
    private static String nullOnlyTypeArguments(MethodCall mc, Qualification q) {
        MethodInfo m = mc.methodInfo();
        List<TypeParameter> typeParameters = m.typeParameters();
        if (typeParameters.isEmpty() || !KotlinContext.translatingJava() || m.returnType() == null
            || !KotlinNullability.translated(m.typeInfo())) {
            return null;
        }
        List<Expression> args = mc.parameterExpressions();
        List<TypeParameter> nullOnly = typeParameters.stream().filter(tp -> {
            boolean mentioned = false;
            for (int i = 0; i < m.parameters().size(); i++) {
                ParameterInfo p = m.parameters().get(i);
                if (!CstQueries.mentions(p.parameterizedType(), tp)) continue;
                if (p.isVarArgs() || i >= args.size()
                    || !KotlinNullability.testNullAsserted(args.get(i), KotlinNullability.parameterType(p))) {
                    return false;
                }
                mentioned = true;
            }
            return mentioned;
        }).toList();
        if (nullOnly.isEmpty()) return null;
        Map<NamedType, ParameterizedType> concrete = mc.concreteReturnType() == null
                ? Map.of() : m.returnType().formalToConcrete(mc.concreteReturnType());
        List<String> printed = new ArrayList<>();
        for (TypeParameter tp : typeParameters) {
            ParameterizedType t = concrete.get(tp);
            if (t == null || t.wildcard() != null || CstQueries.mentionsAny(t, typeParameters)) {
                if (!nullOnly.contains(tp)) return null;
                t = bound(tp);
                if (t == null) {
                    printed.add("Any");
                    continue;
                }
            }
            if (t.typeParameter() != null && !KotlinContext.typeParameterInScope(t.typeParameter())) return null;
            printed.add(KotlinTypeName.of(t, q));
        }
        return printed.stream().collect(Collectors.joining(", ", "<", ">"));
    }

    /**
     * guava's Lists: {@code cartesianProduct(List<? extends B>... lists)} calls {@code cartesianProduct(Arrays.asList(lists))},
     * its {@code List<? extends List<? extends B>>} overload, which Java picks before trying varargs. Kotlin finds
     * both applicable, a free B making the list one vararg element, and neither more specific: Java's inferred type
     * arguments leave only the one Java called.
     */
    private static String besideVarargsOverload(MethodCall mc, Qualification q) {
        MethodInfo m = mc.methodInfo();
        if (!KotlinContext.translatingJava() || m.typeParameters().isEmpty() || m.isVarargs()
            || mc.concreteReturnType() == null || m.returnType() == null) return null;
        // the parameter at the varargs position mentions a type parameter: a free one lets the argument be an
        // element. Not guava's checkNotNull(reference, template, Object p1) beside its varargs one
        int last = m.parameters().size() - 1;
        boolean varargsOverload = last >= 0 && m.typeInfo().methodStream().anyMatch(o -> o != m
                && o.name().equals(m.name()) && o.isVarargs() && !o.typeParameters().isEmpty()
                && o.parameters().size() == m.parameters().size())
                && m.typeParameters().stream().anyMatch(tp -> CstQueries.mentions(m.parameters().get(last).parameterizedType(), tp));
        if (!varargsOverload) return null;
        Map<NamedType, ParameterizedType> concrete =
                m.returnType().formalToConcrete(mc.concreteReturnType());
        List<String> printed = new ArrayList<>();
        for (TypeParameter tp : m.typeParameters()) {
            ParameterizedType c = concrete.get(tp);
            // a type variable of ours only: Java's inferred class (guava's whenAllSucceed(inputFutures()), V an
            // Object) has lost the states Kotlin infers
            if (c == null || c.wildcard() != null || c.arrays() > 0 || c.typeParameter() == null || c.typeParameter() == tp
                || !KotlinContext.typeParameterInScope(c.typeParameter())) return null;
            printed.add(KotlinTypeName.of(c, q));
        }
        return printed.stream().collect(Collectors.joining(", ", "<", ">"));
    }

    /**
     * Type arguments Kotlin cannot infer from a lambda: each type parameter only mentioned by the parameters taking a
     * lambda or method reference, and there as the lambda's input ({@code <F> Ordering<F> onResultOf(Function<F, ? extends T>)} called with
     * {@code Entry::getValue}). Java infers F from the reference's receiver; Kotlin's {@code { it.value }} has no type
     * for {@code it} unless an expected type fixes F, and inside another generic call (guava's
     * {@code Arrays.sort(entries, 0, size, ordering.onResultOf(…))}) none does. Java's inferred arguments, read off the
     * call's concrete result; null when they are not all there.
     */
    private static String lambdaOnlyTypeArguments(MethodCall mc, Qualification q) {
        MethodInfo m = mc.methodInfo();
        List<TypeParameter> typeParameters = m.typeParameters();
        if (typeParameters.isEmpty() || !KotlinContext.translatingJava() || m.returnType() == null
            || mc.concreteReturnType() == null) {
            return null;
        }
        List<Expression> args = mc.parameterExpressions();
        // every type parameter so: one a lambda's result fixes, or a plain argument, Kotlin infers better than Java's
        // inferred argument pinned without its states (Collectors.toMap's U into a Map<…, V?>, langchain4j)
        boolean lambdaOnly = typeParameters.stream().allMatch(tp -> {
            boolean input = false;
            for (int i = 0; i < m.parameters().size() && i < args.size(); i++) {
                ParameterizedType p = m.parameters().get(i).parameterizedType();
                if (!CstQueries.mentions(p, tp)) continue;
                Expression arg = unwrap(args.get(i));
                if (!(arg instanceof Lambda) && !(arg instanceof MethodReference)) return false;
                if (lambdaInput(p, tp)) input = true;
            }
            return input;
        });
        if (!lambdaOnly) return null;
        Map<NamedType, ParameterizedType> concrete =
                m.returnType().formalToConcrete(mc.concreteReturnType());
        List<String> printed = new ArrayList<>();
        for (TypeParameter tp : typeParameters) {
            ParameterizedType c = concrete.get(tp);
            if (c == null || c.wildcard() != null || c.typeParameter() == tp) return null;
            printed.add(KotlinTypeName.of(c, q));
        }
        return printed.stream().collect(Collectors.joining(", ", "<", ">"));
    }

    /**
     * {@code tp} is in a type argument of the functional type {@code p} that its single abstract method takes: the
     * type of the lambda's parameter ({@code F} in {@code Function<F, ? extends T>}), not of its result, which Kotlin
     * infers from the body.
     */
    // lambdas whose parameters are written with their types
    private static final ThreadLocal<Set<Lambda>> TYPED_LAMBDAS =
            ThreadLocal.withInitial(() -> Collections.newSetFromMap(new IdentityHashMap<>()));

    /**
     * jenkins's DependencyGraph: {@code Comparator.comparing(lhs -> lhs.getUpstreamProject().getName())
     * .thenComparing(…)}. The lambda's input is a type variable of a static generic method that no other argument
     * fixes, and Kotlin's {@code { lhs -> … }} gives it no type as a receiver; {@code { lhs: DependencyGroup -> … }}
     * does, and Kotlin infers the result's from the body. Only where the call has no expected type to fix it (a
     * receiver), and only types Java has concrete, written where they are in scope.
     */
    private static boolean staticLambdaInput(MethodInfo method, MethodCall call, int i,
                                             Lambda l) {
        if (!KotlinContext.translatingJava() || !method.isStatic() || method.typeParameters().isEmpty()
            || !call.typeArguments().isEmpty() || l.parameters().isEmpty() || !noExpectedType(call)) {
            return false;
        }
        ParameterizedType p = method.parameters().get(i).parameterizedType();
        List<Expression> args = call.parameterExpressions();
        boolean fixedOnlyHere = method.typeParameters().stream().anyMatch(tp -> lambdaInput(p, tp)
                && IntStream.range(0, Math.min(args.size(), method.parameters().size()))
                .noneMatch(j -> j != i && CstQueries.mentions(method.parameters().get(j).parameterizedType(), tp)));
        return fixedOnlyHere && l.parameters().stream().map(ParameterInfo::parameterizedType).allMatch(t -> t != null
                && t.wildcard() == null && t.typeInfo() != null && !mentionsOutOfScope(t));
    }

    private static boolean lambdaInput(ParameterizedType p, TypeParameter tp) {
        TypeInfo functional = p.typeInfo();
        if (functional == null || functional.singleAbstractMethod() == null
            || functional.typeParameters().size() != p.parameters().size()) {
            return false;
        }
        MethodInfo sam = functional.singleAbstractMethod();
        for (int j = 0; j < p.parameters().size(); j++) {
            TypeParameter formal = functional.typeParameters().get(j);
            if (CstQueries.mentions(p.parameters().get(j), tp)
                && sam.parameters().stream().anyMatch(sp -> CstQueries.mentions(sp.parameterizedType(), formal))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Type arguments Kotlin cannot infer: of type parameters that no parameter mentions, so that only an expected
     * type could fix them. Java takes the bound, {@code <F extends Failure> List<F> failures()} gives a
     * {@code List<Failure>} for {@code failures().stream()}, which Kotlin writes {@code failures<Failure>()}. Where
     * the call has no expected type (a receiver; an argument into an Object or a class's type parameter, as
     * {@code map.put("items", Collections.emptyMap())}), the unbounded ones take Java's inferred type, or Object.
     * Null when Kotlin infers them by itself.
     */
    private static String resultOnlyTypeArguments(MethodCall mc, Qualification q) {
        MethodInfo m = mc.methodInfo();
        MethodInfo generic = KotlinContext.translatingJava()
                ? KotlinMethodPrinter.genericOverridden(m) : null;
        if (generic != null) return overriddenTypeArguments(mc, generic, q);
        List<TypeParameter> typeParameters = m.typeParameters();
        if (typeParameters.isEmpty() || !KotlinContext.translatingJava() || m.returnType() == null) return null;
        // an empty varargs fixes nothing: nacos's List columnList = CollectionUtils.list()
        boolean emptyVarargs = m.parameters().size() == mc.parameterExpressions().size() + 1 && m.parameters().getLast().isVarArgs();
        List<TypeParameter> resultOnly = typeParameters.stream()
                .filter(tp -> m.parameters().stream().noneMatch(p -> CstQueries.mentions(p.parameterizedType(), tp)
                                                                     && !(emptyVarargs && p == m.parameters().getLast())))
                .toList();
        if (resultOnly.isEmpty()) return null;
        boolean bounded = resultOnly.stream().anyMatch(tp -> bound(tp) != null);
        // nor does an expected type fix one the result does not mention (nacos's <T> Response
        // getDefaultResponseInstance(Class)), nor a raw target
        boolean unfixable = RAW_TARGET.get().contains(mc)
                            || resultOnly.stream().anyMatch(tp -> !CstQueries.mentions(m.returnType(), tp));
        boolean noExpectedType = unfixable || noExpectedType(mc);
        Map<NamedType, ParameterizedType> concrete = mc.concreteReturnType() == null
                ? Map.of() : m.returnType().formalToConcrete(mc.concreteReturnType());
        // jenkins's MorphTagLibrary: return Collections.emptySet() into a Collection<?>, meta = Collections.emptyMap()
        // into a Map<String, ?>, Optional.empty() into an Object: Java binds the variable to Object, where the
        // expected type has a star or nothing that fixes it, and Kotlin cannot infer it
        // guava's Maps: Set<@Nullable Object> keys = Sets.newHashSetWithExpectedSize(n), whose target names the
        // argument, states included, which Java's binding has not
        boolean objectBound = !TARGET_FIXED.get().contains(mc) && resultOnly.stream().anyMatch(tp -> concrete.get(tp) != null
                && concrete.get(tp).isJavaLangObject() && concrete.get(tp).wildcard() == null);
        if (!bounded && !noExpectedType && !objectBound) return null;
        List<String> printed = new ArrayList<>();
        for (TypeParameter tp : typeParameters) {
            ParameterizedType t = concrete.get(tp);
            if (t == null || t.wildcard() != null || CstQueries.mentionsAny(t, typeParameters)) {
                if (!resultOnly.contains(tp)) return null;
                t = bound(tp);
                if (t == null) {
                    if (!noExpectedType) return null;
                    // guava's CollectCollectors.TO_IMMUTABLE_ENUM_SET: (Collector) toImmutableEnumSetGeneric(), whose
                    // E extends Enum<E> no Any satisfies; Nothing satisfies every bound, and the cast checks nothing
                    printed.add(tp.typeBounds().stream().anyMatch(b -> !b.isJavaLangObject()) ? "Nothing"
                                : unfixable ? "Any?" : "Any");
                    continue;
                }
            }
            if (t.typeParameter() != null && !KotlinContext.typeParameterInScope(t.typeParameter())) {
                // guava's Streams.findLast: Optional.empty() cast to the method's Optional<T>; the operand of an
                // unchecked cast only needs a type (not an argument, whose parameter still types it)
                if (!NO_EXPECTED_TYPE.get().contains(mc)) return null;
                printed.add("Any");
                continue;
            }
            printed.add(KotlinTypeName.of(t, q));
        }
        return printed.stream().collect(Collectors.joining(", ", "<", ">"));
    }

    /**
     * A call of a method printed with the type parameters of the generic member it overrides
     * ({@link KotlinMethodPrinter#genericOverridden}): timefold's {@code List<Object> getValue(Object)} of
     * ListVariableDescriptor, printed {@code fun <Value_> getValue(entity: Any?): Value_}. Java's result is the
     * method's own; Kotlin infers a result-only type parameter from an expected type only, so the call names it,
     * {@code getValue<MutableList<Any?>>(entity)}. Null where a parameter mentions one (Kotlin infers it from the
     * argument) or Java's result does not bind each one.
     */
    private static String overriddenTypeArguments(MethodCall mc, MethodInfo generic,
                                                  Qualification q) {
        ParameterizedType concrete = mc.concreteReturnType() != null ? mc.concreteReturnType()
                : mc.methodInfo().returnType();
        if (concrete == null || generic.returnType() == null) return null;
        List<TypeParameter> typeParameters = generic.typeParameters();
        if (generic.parameters().stream().anyMatch(p -> CstQueries.mentionsAny(p.parameterizedType(), typeParameters))) {
            return null;
        }
        Map<NamedType, ParameterizedType> bound =
                generic.returnType().formalToConcrete(concrete);
        List<String> printed = new ArrayList<>();
        for (TypeParameter tp : typeParameters) {
            ParameterizedType t = bound.get(tp);
            if (t == null || t.wildcard() != null || mentionsOutOfScope(t)) return null;
            printed.add(KotlinTypeName.of(t, q));
        }
        return printed.stream().collect(Collectors.joining(", ", "<", ">"));
    }

    /** The single bound of a type parameter, when it is not Object and does not mention a type parameter. */
    private static ParameterizedType bound(TypeParameter tp) {
        if (tp.typeBounds().size() != 1) return null;
        ParameterizedType bound = tp.typeBounds().getFirst();
        return bound.isJavaLangObject() || bound.typeParameter() != null || bound.hasTypeParameters() ? null : bound;
    }

    /**
     * The call is a receiver, or an argument into an Object or into a type parameter of the callee's type
     * ({@code map.put(k, v)}): Kotlin has nothing to infer its type arguments from.
     */
    // calls printed as the operand of an unchecked cast the printer adds: no expected type
    private static final ThreadLocal<Set<Expression>> NO_EXPECTED_TYPE =
            ThreadLocal.withInitial(() -> Collections.newSetFromMap(new IdentityHashMap<>()));

    /** {@code print}, with {@code value} known to have no expected type (the operand of a cast). */
    static OutputBuilder withoutExpectedType(Expression value, Supplier<OutputBuilder> print) {
        Expression unwrapped = unwrap(value);
        boolean added = NO_EXPECTED_TYPE.get().add(unwrapped);
        try {
            return print.get();
        } finally {
            if (added) NO_EXPECTED_TYPE.get().remove(unwrapped);
        }
    }

    private static boolean noExpectedType(MethodCall mc) {
        if (NO_EXPECTED_TYPE.get().contains(mc)) return true;
        // guava's ImmutableTable.SerializedForm.readResolve(): return of(), the method's result an Object
        MethodInfo current = KotlinContext.currentMethod();
        if (current != null && current.returnType() != null && current.returnType().isJavaLangObject()
            && current.methodBody() != null) {
            boolean[] returned = {false};
            current.methodBody().visit((Element el) -> {
                if (el instanceof ReturnStatement rs && rs.expression() != null
                    && unwrap(rs.expression()) == mc) {
                    returned[0] = true;
                }
                return !returned[0];
            });
            if (returned[0]) return true;
        }
        List<Expression> args;
        List<ParameterInfo> params;
        if (KotlinContext.enclosingCall() instanceof MethodCall outer) {
            if (outer.object() != null && unwrap(outer.object()) == mc) return true;
            args = outer.parameterExpressions();
            params = outer.methodInfo().parameters();
        } else if (KotlinContext.enclosingCall() instanceof ConstructorCall outer && outer.callsConstructorOfCreatedType()) {
            // guava's AbstractScheduledService: new FutureAsCancellable(Futures.immediateCancelledFuture())
            args = outer.parameterExpressions();
            params = outer.constructor().parameters();
        } else {
            return false;
        }
        for (int i = 0; i < args.size() && i < params.size(); i++) {
            if (unwrap(args.get(i)) != mc || params.get(i).isVarArgs()) continue;
            ParameterizedType target = params.get(i).parameterizedType();
            // a Future<?>: the star fixes no type argument
            boolean starsOnly = target.arrays() == 0 && !target.parameters().isEmpty()
                                && target.parameters().stream().allMatch(ParameterizedType::isUnboundWildcard);
            return target.isJavaLangObject() || starsOnly
                   || target.typeParameter() != null && !target.typeParameter().isMethodTypeParameter();
        }
        return false;
    }


    private static OutputBuilder arguments(List<Expression> args, Qualification q) {
        return arguments(args, null, q);
    }

    static OutputBuilder arguments(List<Expression> args, MethodInfo method,
                                   Qualification q) {
        return arguments(args, method, null, q);
    }

    /**
     * The {@code i}-th parameter of {@code method}, a translated method, is nullable where a sibling overload of the
     * same arity takes the same type non-null, and the argument is not nullable: with Java's choice more specific in
     * another parameter ({@code Class<T>} over {@code Type}), Kotlin sees neither candidate as the more specific one.
     */
    private static boolean nullabilityTiesOverload(MethodInfo method, int i,
                                                   Expression argument) {
        if (!KotlinContext.translatingJava() || !KotlinNullability.translated(method.typeInfo())) return false;
        ParameterizedType mine = KotlinNullability.parameterType(method.parameters().get(i));
        ParameterizedType declared = method.parameters().get(i).parameterizedType();
        // jenkins's new AnnotatedLargeText(file, charset, completed, this) into a T?: the cast would name the callee's
        // own T, not in scope at the call
        if (!KotlinNullability.isNullable(mine) || declared.isPrimitiveExcludingVoid()
            || KotlinNullability.nullableInKotlin(argument) || mentionsOutOfScope(mine)) {
            return false;
        }
        List<MethodInfo> siblings = method.isConstructor()
                ? method.typeInfo().constructors()
                : method.typeInfo().methods().stream().filter(m -> m.name().equals(method.name())).toList();
        return siblings.stream().anyMatch(m -> m != method && !m.isSynthetic()
                && m.parameters().size() == method.parameters().size() && !m.parameters().get(i).isVarArgs()
                && m.parameters().get(i).parameterizedType().typeInfo() == declared.typeInfo()
                && m.parameters().get(i).parameterizedType().arrays() == declared.arrays()
                && !KotlinNullability.isNullable(KotlinNullability.parameterType(m.parameters().get(i))));
    }

    /** The result of a call to a member Kotlin sees as Java's: its type arguments are inferred, flexible. */
    private static boolean libraryResult(Expression receiver) {
        return receiver != null && unwrap(receiver) instanceof MethodCall mc && mc.methodInfo() != null
               && !KotlinNullability.translated(mc.methodInfo().typeInfo())
               && !KotlinTypeName.isMapped(mc.methodInfo().typeInfo().fullyQualifiedName());
    }

    /**
     * The arguments, each widened to its parameter's primitive type as Java does implicitly (not a varargs one). A
     * parameter typed by the receiver's type parameter takes the receiver's type argument as its target
     * ({@code list.add(x)} on a {@code List<String>}: x is asserted non-null when Kotlin types it nullable).
     */
    static OutputBuilder arguments(List<Expression> args, MethodInfo method,
                                   MethodCall call, Qualification q) {
        boolean asArray = KotlinTypePrinter.varargsAsArray(method);
        if (args.isEmpty() && !asArray) return new OutputBuilderImpl().add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
        // A member of a type Kotlin maps to its own has Kotlin's parameter types: String.indexOf takes a Char there,
        // so no widening; and they are non-null (MutableList<Statement>.add takes a Statement), so a nullable
        // argument is asserted like one for translated code. equals takes Any? everywhere.
        // A static (java.lang.Integer.toHexString) is called as Java's, with Java's parameter types; List.of still
        // takes no null.
        boolean mappedType = method != null && KotlinTypeName.isMapped(method.typeInfo().fullyQualifiedName());
        boolean mapped = mappedType && !method.isStatic();
        boolean translated = method != null && (mappedType ? !"equals".equals(method.name())
                : KotlinNullability.translated(method.typeInfo()));
        List<OutputBuilder> printed = new ArrayList<>();
        OutputBuilder trailingLambda = null;
        ParameterizedType constructed = call == null && method != null && method.isConstructor() ? CONSTRUCTED.get() : null;
        for (int i = 0; i < args.size(); i++) {
            if (asArray && i == method.parameters().size() - 1) break;
            if (call != null && unwrap(args.get(i)) instanceof Lambda lambda) {
                KotlinNullability.inferLambdaParameters(lambda, method, i, call);
            }
            // timefold's UniConstraintStream: join(otherStream, new BiJoiner[] { joiner }), a raw array into
            // BiJoiner<A, B>... joiners. Its star element, Array<BiJoiner<*, *>>, is no Array<out BiJoiner<A, B>>:
            // Kotlin infers the element from the parameter
            if (spread(args, method, i) && emptyReferenceArray(args.get(i)) != null
                && rawComponent(emptyReferenceArray(args.get(i)))) {
                printed.add(new OutputBuilderImpl().add(SPREAD).add(new TextImpl("emptyArray()")));
                continue;
            }
            if (spread(args, method, i) && unwrap(args.get(i)) instanceof ConstructorCall raw
                && raw.arrayInitializer() != null && raw.parameterizedType().arrays() == 1
                && rawComponent(raw.parameterizedType().componentType())) {
                printed.add(new OutputBuilderImpl().add(SPREAD).add(arrayInitializer(raw.arrayInitializer(), null, q)));
                continue;
            }
            if (spread(args, method, i) && emptyReferenceArray(args.get(i)) != null) {
                // jenkins's DirScanner.Glob: this(includes, excludes, true, new OpenOption[0]) into vararg
                // openOptions: OpenOption. arrayOfNulls<OpenOption>(0) is an Array<OpenOption?>; an empty array holds
                // no null, and a vararg takes any Array<out OpenOption>
                printed.add(new OutputBuilderImpl().add(SPREAD).add(new TextImpl("emptyArray<"
                        + KotlinTypeName.of(emptyReferenceArray(args.get(i)).withNullable(
                                NullableState.NONNULL), q) + ">()")));
                continue;
            }
            if (spread(args, method, i)) {
                printed.add(new OutputBuilderImpl().add(SPREAD)
                        .add(KotlinNullability.asserted(args.get(i), KotlinPrintCode.ASSERT_INTO_NON_NULL, q)));
                continue;
            }
            boolean hasParameter = method != null && i < method.parameters().size()
                                   && !method.parameters().get(i).isVarArgs();
            ParameterizedType target = !hasParameter || mapped ? null : method.parameters().get(i).parameterizedType();
            String forced = hasParameter && !mapped ? forcedReadOnlyElement(args.get(i), q) : null;
            if (forced != null && !KotlinMethodPrinter.acceptsReadOnly(method, i)) {
                // removeAll(c: Collection<E>) handing c to standardRemoveAll(MutableCollection<*>): Kotlin's override
                // signature makes c read-only, its uses were not checked; the same java.util.Collection at runtime
                printed.add(new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(print(args.get(i), q))
                        .add(SpaceEnum.ONE).add(KotlinKeyword.AS).add(SpaceEnum.ONE)
                        .add(new TextImpl("MutableCollection<" + forced + ">")).add(SymbolEnum.RIGHT_PARENTHESIS));
                continue;
            }
            // an argument converts to the parameter's interface by itself; no SAM constructor needed
            if (hasParameterFor(method, i) && unwrap(args.get(i)) instanceof MethodReference br
                && KotlinNullability.boxedAbiOnlyResult(br.methodInfo())) {
                // jenkins's IdStrategy: applyPatternRepeatedly(…, this::convertPseudoUnicode) into a
                // Function<String, Char>, of a Character result printed Char? for its JVM signature, which the
                // verdicts hold non-null: { this.convertPseudoUnicode(it)!! }
                OutputBuilder asserting = resultAssertingReference(br, q);
                if (asserting != null) {
                    printed.add(asserting);
                    continue;
                }
            }
            if (call == null && constructed != null && i < method.parameters().size()
                && unwrap(args.get(i)) instanceof MethodReference mr && nullableConstructedArgument(method, i, constructed)) {
                // jenkins's Node.getLabelCloud: new TagCloud<LabelAtom?>(labels, Label::getTiedJobCount), whose
                // WeightFunction<T> takes the class's nullable T: { it!!.getTiedJobCount().toFloat() }
                OutputBuilder asserting = assertingReference(mr, method.parameters().get(i).parameterizedType(), q);
                if (asserting != null) {
                    printed.add(asserting);
                    continue;
                }
            }
            if (call != null && unwrap(args.get(i)) instanceof MethodReference mr && nullableStreamElements(method, call)) {
                OutputBuilder asserting = assertingReference(mr, q);
                if (asserting != null) {
                    printed.add(asserting);
                    continue;
                }
            }
            if (hasParameter && unwrap(args.get(i)) instanceof MethodReference mr) {
                OutputBuilder widening = wideningReference(mr, method.parameters().get(i).parameterizedType(), q);
                if (widening != null) {
                    printed.add(widening);
                    continue;
                }
            }
            if (hasParameter && unwrap(args.get(i)) instanceof MethodReference mr && genericReferenceTyping(method, i, mr)) {
                // Collector.of(LinkedHashMultiset::create, …): Java infers create's E, and so Collector.of's A, from
                // the target; Kotlin infers neither from a bare reference. A SAM constructor of the reference's
                // functional type gives both
                ParameterizedType functional = mr.methodInfo().isConstructor()
                        ? withoutBoundedWildcards(mr.parameterizedType()) : mr.parameterizedType();
                printed.add(new OutputBuilderImpl().add(new TextImpl(KotlinTypeName.of(functional
                                .withNullable(NullableState.NONNULL), q)))
                        .add(SymbolEnum.LEFT_PARENTHESIS).add(print(args.get(i), q)).add(SymbolEnum.RIGHT_PARENTHESIS));
                continue;
            }
            if (hasParameter && unwrap(args.get(i)) instanceof MethodReference mr && besideTypeParameter(method, i)) {
                // Function<Range<K>, Cut<K>>({ it.lowerBound() }): the reference's own type arguments, or Kotlin infers
                // none for a SAM constructor around a lambda (guava's ImmutableRangeMap)
                ParameterizedType functional = mr.parameterizedType();
                TypeInfo samType = method.parameters().get(i).parameterizedType().typeInfo();
                boolean typed = functional != null && functional.typeInfo() == samType && functional.arrays() == 0
                                && !functional.parameters().isEmpty()
                                && functional.parameters().stream().allMatch(p -> p.wildcard() == null);
                printed.add(new OutputBuilderImpl().add(new TextImpl(typed
                                ? KotlinTypeName.of(functional.withNullable(NullableState.NONNULL), q)
                                : KotlinTypeName.name(samType, q)))
                        .add(SymbolEnum.LEFT_PARENTHESIS).add(print(args.get(i), q)).add(SymbolEnum.RIGHT_PARENTHESIS));
                continue;
            }
            if (hasParameter && comparingKey(method, args.get(i))) {
                printed.add(comparingKeyLambda((MethodReference) unwrap(args.get(i)), q));
                continue;
            }
            if (unwrap(args.get(i)) instanceof Lambda l) {
                // Kotlin types the parameters from the call: a nullable element makes them nullable
                List<ParameterizedType> types = call == null || !hasParameter ? List.of()
                        : KotlinNullability.lambdaParameterTypes(call, method.parameters().get(i).parameterizedType());
                List<ParameterInfo> params = l.parameters();
                if (call != null && (sortsNullable(method) || optionalOfNullableValue(method, call)
                                     || sortsNullableArray(method, call))) {
                    // Kotlin infers the parameters nullable where Java hands over a value, or throws: `o!!.id`
                    types = params.stream().map(p -> p.parameterizedType().withNullable(
                            NullableState.NULLABLE)).toList();
                }
                if (call != null && hasParameter && wildcardReceiver(call)) {
                    // metadata.forEach { key, value -> } on a Map<String, *>: Kotlin's value is an Any?, where Java's
                    // capture of ? is an Object
                    List<ParameterizedType> fromStar = new ArrayList<>(types.size() == params.size() ? types
                            : Collections.nCopies(params.size(), (ParameterizedType) null));
                    for (int j = 0; j < params.size(); j++) {
                        ParameterizedType java = params.get(j).parameterizedType();
                        if ((fromStar.get(j) == null || fromStar.get(j).isTypeParameter()) && java.arrays() == 0
                            && (java.typeInfo() == null ? !java.isTypeParameter() || java.isUnboundWildcard()
                                : java.typeInfo().isJavaLangObject())) {
                            fromStar.set(j, java.withNullable(NullableState.NULLABLE));
                        }
                    }
                    types = fromStar;
                }
                boolean typed = types.size() == params.size();
                for (int j = 0; typed && j < params.size(); j++) {
                    ParameterizedType t = types.get(j);
                    if (t != null && KotlinNullability.isNullable(t)) KotlinContext.lambdaParameterType(params.get(j), t);
                }
                boolean typedParameters = call != null && hasParameter && staticLambdaInput(method, call, i, l);
                if (typedParameters) TYPED_LAMBDAS.get().add(l);
                try {
                    boolean sam = hasParameter && besideOtherInterface(method, i);
                    if (trailingLambda(args, method, call, i, asArray) && !sam) {
                        trailingLambda = lambda(l, null, true, q);
                    } else {
                        printed.add(lambda(l, sam ? samConstructor(l, q) : null, q));
                    }
                } finally {
                    if (typed) params.forEach(p -> KotlinContext.lambdaParameterType(p, null));
                    if (typedParameters) TYPED_LAMBDAS.get().remove(l);
                }
            } else {
                ParameterizedType declared = !hasParameter ? mapped ? null : varargsElement(method, i)
                        : KotlinNullability.parameterType(method.parameters().get(i));
                // a library's non-null parameter checks as a translated one does (Spring Security 7, @NullMarked)
                boolean argumentTranslated = translated
                                             || hasParameter && KotlinNullability.libraryNonNullParameter(method.parameters().get(i));
                if (constructed != null) declared = constructedArgument(method, declared, constructed);
                // a static of a mapped type takes Java's nulls where its parameter is no type variable: fernflower's
                // ConverterHelperTest formats a null with String.format(String, Object...); List.of's E takes none
                if (mappedType && method.isStatic() && declared != null && declared.typeParameter() == null) {
                    argumentTranslated = false;
                }
                if (call != null) {
                    ParameterizedType seen = KotlinNullability.throughReceiver(declared, call, true);
                    // the receiver's type argument is a declaration of ours, even on a library member (queue.add);
                    // not a library call's result (Optional.ofNullable(d).orElse(e)), whose type argument Kotlin
                    // infers, and whose member takes the flexible T!: null goes in as in Java, where `!!` throws
                    if (seen != declared && !libraryResult(call.object())) argumentTranslated = true;
                    declared = seen;
                }
                // set.contains(x), map.get(k) with a nullable x or k: Java's take an Object, and null finds nothing;
                // Kotlin's stdlib extensions take any supertype of the element or key, so no `!!` (which throws)
                ParameterizedType lookedUp = hasParameter && call != null ? nullableLookup(method, call, args.get(i), i) : null;
                // get(key: K) overriding Map.get: its key is a K already in Kotlin, whatever Java's Object says
                if (lookedUp != null && unwrap(args.get(i)) instanceof VariableExpression mappedVe
                    && mappedVe.variable() instanceof ParameterInfo mappedPi
                    && KotlinMappedMembers.overriddenParameterType(mappedPi.methodInfo(), mappedPi.index()) != null) {
                    lookedUp = null;
                }
                if (lookedUp != null) {
                    if (lookedUp.isJavaLangObject()
                        || lookedUp.typeParameter() != null && lookedUp.typeParameter() != args.get(i).parameterizedType().typeParameter()
                        || unwrap(args.get(i)).parameterizedType().typeInfo() != lookedUp.typeInfo()
                           && KotlinNullability.nullableInKotlin(args.get(i))
                        // map.entries.contains(immutableEntry(key, value)) into a Set<Entry<K, V>>: the extension's
                        // T is an Entry<Any?, Any?> or an Entry<K, V>, never both; the cast checks only the class
                        || !lookedUp.parameters().isEmpty()
                           && !Objects.equals(unwrap(args.get(i)).parameterizedType(), lookedUp)) {
                        // lst.remove(varassign) with a VarExprent? from a List<Exprent>: T is inferred from the
                        // inputs only, so the argument is cast up to the element type. Into a translated override
                        // whose Kotlin parameter is non-null (super.get(key) of guava's SynchronizedAsMap), to that
                        boolean nonNullOverride = !method.typeInfo().fullyQualifiedName().startsWith("java.util.")
                                && KotlinNullability.translated(method.typeInfo())
                                && !KotlinNullability.isNullable(KotlinNullability.parameterType(method.parameters().get(i)));
                        printed.add(new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS)
                                .add(operand(PrecedenceEnum.CAST, args.get(i), q))
                                .add(SpaceEnum.ONE).add(KotlinKeyword.AS).add(SpaceEnum.ONE)
                                .add(new TextImpl(KotlinTypeName.of(lookedUp.withNullable(nonNullOverride
                                        ? NullableState.NONNULL
                                        : NullableState.NULLABLE), q)))
                                .add(SymbolEnum.RIGHT_PARENTHESIS));
                        continue;
                    }
                    argumentTranslated = false;
                }
                if (hasParameter && "toArray".equals(method.name()) && method.parameters().size() == 1
                    && KotlinNullability.translated(method.typeInfo())
                    // not into guava's own toArray(other: Array<T?>), whose T an Array<Annotation> does not give
                    && KotlinNullability.parameterType(method.parameters().getFirst()).arrays() == 1
                    && !KotlinNullability.isNullable(KotlinNullability.parameterType(method.parameters().getFirst()).componentType())
                    && unwrap(args.get(i)) instanceof ConstructorCall ec
                    && ec.arrayInitializer() == null && ec.parameterizedType().arrays() == 1
                    && ec.parameterExpressions().size() == 1 && unwrap(ec.parameterExpressions().getFirst()) instanceof IntConstant zero
                    && zero.constant() == 0 && ec.parameterizedType().componentType().typeParameter() == null
                    && KotlinTypeName.primitiveArray(ec.parameterizedType().componentType()) == null) {
                    // guava's annotations.toArray(new Annotation[0]) on its own ImmutableCollection: arrayOfNulls makes
                    // its T an Annotation?, and the result an Array<Annotation?>; an empty array has no nulls
                    printed.add(text("emptyArray<" + KotlinTypeName.of(ec.parameterizedType().componentType()
                            .withNullable(NullableState.NONNULL), q) + ">()"));
                    continue;
                }
                if (hasParameter && translated && readOnlyIterator(args.get(i))
                    && KotlinTypeName.mutableOnly("java.util.Iterator")
                    && method.parameters().get(i).parameterizedType().typeInfo() != null
                    && "java.util.Iterator".equals(method.parameters().get(i).parameterizedType().typeInfo().fullyQualifiedName())) {
                    // guava's Maps.EntrySet.removeAll(c): Sets.removeAllImpl(this, c.iterator()) of a read-only
                    // Collection<*>, whose Iterator a translated MutableIterator parameter does not take; Java's is one
                    KotlinContext.message(KotlinPrintCode.UNCHECKED_CAST, args.get(i), KotlinContext.describe(args.get(i)));
                    printed.add(new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS)
                            .add(operand(PrecedenceEnum.CAST, args.get(i), q)).add(SpaceEnum.ONE).add(KotlinKeyword.AS)
                            .add(SpaceEnum.ONE).add(new TextImpl(KotlinTypeName.of(KotlinNullability.parameterType(
                                    method.parameters().get(i)).withNullable(NullableState.NONNULL), q)))
                            .add(SymbolEnum.RIGHT_PARENTHESIS));
                    continue;
                }
                if (hasParameter && ownTypeVariableArray(method, method.parameters().get(i).parameterizedType())
                    && KotlinNullability.translated(method.typeInfo())
                    && KotlinNullability.isNullable(KotlinNullability.parameterType(method.parameters().get(i)).componentType())) {
                    ParameterizedType argument = KotlinNullability.kotlinType(args.get(i));
                    if (argument != null && argument.arrays() == 1 && argument.componentType().typeParameter() != null
                        && !KotlinNullability.isNullable(argument.componentType())) {
                        // guava's Synchronized: ObjectArrays.toArrayImpl(delegate(), array) of an Array<T> (Collection's
                        // toArray) into an Array<T?>: Kotlin's arrays are invariant; erased, the cast checks nothing
                        KotlinContext.message(KotlinPrintCode.UNCHECKED_CAST, args.get(i), KotlinContext.describe(args.get(i)));
                        printed.add(new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS)
                                .add(operand(PrecedenceEnum.CAST, args.get(i), q)).add(SpaceEnum.ONE).add(KotlinKeyword.AS)
                                .add(SpaceEnum.ONE).add(new TextImpl(KotlinTypeName.of(argument.withComponentType(
                                        argument.componentType().withNullable(NullableState.NULLABLE)), q)))
                                .add(SymbolEnum.RIGHT_PARENTHESIS));
                        continue;
                    }
                }
                // guava's own Optional.of too (FluentIterable.first(): Optional<@NonNull E> of iterator.next())
                if (hasParameter && ("java.util.Optional".equals(method.typeInfo().fullyQualifiedName())
                                     || "com.google.common.base.Optional".equals(method.typeInfo().fullyQualifiedName()))
                    && "of".equals(method.name()) && args.size() == 1
                    && KotlinTypeName.nullableTypeVariable(KotlinNullability.kotlinType(args.get(i)))) {
                    // guava's Streams.findLast: Optional.of(state.get()) of a T: Kotlin's Optional.of takes a T & Any,
                    // and Java throws for the null as !! does
                    KotlinContext.message(KotlinPrintCode.ASSERT_AT_DEREFERENCE, args.get(i), KotlinContext.describe(args.get(i)));
                    printed.add(receiver(args.get(i), q).add(KotlinNullability.NOT_NULL));
                    continue;
                }
                if (hasParameter && nullableBesideWiderOverload(method, i, args.get(i), false)
                    && widerOverloadOfTheSameName(method, i)
                    // guava's FauxveridesTest: not into copyOf(elements: MutableCollection<out E>?), the callee's E
                    && !mentionsOutOfScope(KotlinNullability.parameterType(method.parameters().get(i)))) {
                    // jenkins's ArgumentListBuilder: add(a.toString(), false) to add(a: String?, mask) beside
                    // add(a: Any, mask), the same name: the nullable type picks Java's. A cast needs no Kotlin callee:
                    // its test, builder.add("arg"), compiles against either
                    printed.add(new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS)
                            .add(operand(PrecedenceEnum.CAST, args.get(i), q)).add(SpaceEnum.ONE).add(KotlinKeyword.AS)
                            .add(SpaceEnum.ONE)
                            .add(new TextImpl(KotlinTypeName.of(KotlinNullability.parameterType(method.parameters().get(i)), q)))
                            .add(SymbolEnum.RIGHT_PARENTHESIS));
                    continue;
                }
                if (hasParameter && nullableBesideWiderOverload(method, i, args.get(i), true)) {
                    // guava's Ascii.toUpperCase(chars) with a String, to toUpperCase(string: String?) beside
                    // toUpperCase(chars: CharSequence): a String fits both, neither more specific in Kotlin. The
                    // parameter's name picks Java's, whatever state another compilation sees it with
                    printed.add(new OutputBuilderImpl()
                            .add(new TextImpl(KotlinNames.name(method.parameters().get(i).name()) + " ="))
                            .add(SpaceEnum.ONE).add(print(args.get(i), q)));
                    continue;
                }
                if (hasParameter && unwrap(args.get(i)) instanceof ConstructorCall cc && cc.arrayInitializer() != null
                    && cc.parameterizedType().arrays() == 1 && !cc.parameterizedType().componentType().isPrimitiveExcludingVoid()
                    && method.parameters().get(i).parameterizedType().typeParameter() != null
                    && method.parameters().get(i).parameterizedType().typeParameter().isMethodTypeParameter()) {
                    // Map.of(k1, new Integer[]{1, 2}, k2, new Integer[]{null, 3}): V is one type for all of them,
                    // Array<Int?> as the target says; Kotlin infers it when no arrayOf<Int> fixes one array's
                    printed.add(arrayInitializer(cc.arrayInitializer(), null, q));
                    continue;
                }
                // a constructor call takes the target's states (Kotlin's generics are invariant); so does (AiMessage)
                // null, which picks an overload: `null as AiMessage?` into a nullable parameter (`as AiMessage` throws)
                ParameterizedType widenTo = (unwrap(args.get(i)) instanceof ConstructorCall
                                             || unwrap(args.get(i)) instanceof Cast c && unwrap(c.expression()) instanceof NullConstant
                                             // (Entry<Object, Object>[]) EMPTY_ENTRY_ARRAY into an Array<Entry?>
                                             || unwrap(args.get(i)) instanceof Cast ac && ac.parameterizedType().arrays() == 1
                                             // jenkins's XStreamDOM: attributes.toArray(new String[0]) into an
                                             // Array<String?>, toTypedArray<String?>(): arrays are invariant
                                             || unwrap(args.get(i)) instanceof MethodCall tm && tm.methodInfo() != null
                                                && (toArray(tm.methodInfo()) || toArrayOf(tm.methodInfo())))
                                            && declared != null ? declared : target;
                ParameterizedType uncheckedTo = hasParameter && call != null ? uncheckedArgument(call, i, args.get(i), declared)
                        : null;
                if (uncheckedTo != null) {
                    KotlinContext.message(KotlinPrintCode.UNCHECKED_CAST, args.get(i), KotlinContext.describe(args.get(i)));
                    printed.add(new OutputBuilderImpl().add(operand(PrecedenceEnum.CAST, args.get(i), q))
                            .add(SpaceEnum.ONE).add(KotlinKeyword.AS).add(SpaceEnum.ONE)
                            .add(new TextImpl(KotlinTypeName.of(uncheckedTo.withNullable(
                                    NullableState.NONNULL), q))));
                    continue;
                }
                // nacos's AbstractNacosRestTemplate: handlers.put(type, new BeanResponseHandler()) into a
                // Map<String, ResponseHandler>, whose raw V fixes no type arguments
                Expression arg = args.get(i);
                // langchain4j's OutputGuardrailResult: this(…, Collections.emptyList()) cast below to keep Java's
                // overload; a cast's operand has no expected type, so emptyList's type argument is written
                boolean overloadCast = hasParameter && castable(method, i)
                                       && !covariantArrayArgument(method, i, arg) && !nullableElementsParameter(method, i, arg)
                                       && !varargsIntoArray(method, i, arg)
                                       && (nullabilityTiesOverload(method, i, arg) || boxedIntoReference(method, i, arg)
                                           || collectionBesideObject(method, i) || nullableBesideVarargs(method, i));
                ParameterizedType rawTarget = declared;
                OutputBuilder widenedArgument = overloadCast
                        ? withoutExpectedType(arg, () -> intoRawTarget(arg, rawTarget, () -> widened(arg, widenTo, q)))
                        : intoRawTarget(arg, declared, () -> widened(arg, widenTo, q));
                // langchain4j's getOrDefault(parameters.modelName(), modelName) into <T> getOrDefault(T?, T): the
                // callee's unbounded T is instantiated nullable at this call, as Java's erasure lets the null through;
                // `!!` would throw
                boolean calleeTypeVariable = hasParameter && declared != null && declared.arrays() == 0
                                             && declared.typeParameter() != null
                                             && method.typeParameters().contains(declared.typeParameter())
                                             && method != KotlinContext.currentMethod()
                                             && KotlinNullability.translated(method.typeInfo())
                                             && declared.typeParameter().typeBounds().stream()
                                                     .allMatch(ParameterizedType::isJavaLangObject)
                                             && !KotlinMethodPrinter.nonNullBound(method, declared.typeParameter())
                                             // the signature says where null goes: another parameter is a T?. Without
                                             // verdicts none is, and Kotlin would infer T nullable for the result too.
                                             // Or the value is read through a `*`: Kotlin's Any? already, so T is
                                             && (nullableSibling(method, i, declared.typeParameter())
                                                 || starProjectedRead(args.get(i)));
                OutputBuilder argument = calleeTypeVariable ? widenedArgument
                        : KotlinNullability.toTarget(args.get(i), declared, argumentTranslated, widenedArgument, q);
                if (hasParameter && (covariantArrayArgument(method, i, args.get(i))
                                     || nullableElementsParameter(method, i, args.get(i)))) {
                    KotlinContext.message(KotlinPrintCode.UNCHECKED_CAST, args.get(i), KotlinContext.describe(args.get(i)));
                    argument = new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(argument).add(SpaceEnum.ONE)
                            .add(KotlinKeyword.AS).add(SpaceEnum.ONE)
                            // a nullable parameter's `as Array<Any?>?` lets a null through, as Java does
                            .add(new TextImpl(KotlinTypeName.of(KotlinNullability.parameterType(method.parameters().get(i)), q)))
                            .add(SymbolEnum.RIGHT_PARENTHESIS);
                } else if (hasParameter && varargsIntoArray(method, i, args.get(i))) {
                    // ensureNotEmpty(values, name) with a vararg values: Kotlin's is an Array<out T?>, and the
                    // parameter's Array<T?> is invariant; erased, the cast checks nothing, as Java's arrays are covariant
                    ParameterInfo vararg = varargsParameter(args.get(i));
                    KotlinContext.message(KotlinPrintCode.UNCHECKED_CAST, args.get(i), KotlinContext.describe(args.get(i)));
                    ParameterizedType castType = KotlinNullability.parameterType(vararg)
                            .withNullable(NullableState.NONNULL);
                    // ImmutableList.copyOf(futures) into copyOf(elements: Array<E?>): the elements' state is the
                    // callee's, as Kotlin's Array is invariant (the cast checks no element)
                    ParameterizedType into = KotlinNullability.parameterType(method.parameters().get(i));
                    if (into.arrays() == 1 && castType.arrays() == 1
                        && KotlinNullability.isNullable(into.componentType())
                        && !KotlinNullability.isNullable(castType.componentType())) {
                        castType = castType.withComponentType(castType.componentType()
                                .withNullable(NullableState.NULLABLE));
                    }
                    argument = new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(argument).add(SpaceEnum.ONE)
                            .add(KotlinKeyword.AS).add(SpaceEnum.ONE)
                            .add(new TextImpl(KotlinTypeName.of(castType, q)))
                            .add(SymbolEnum.RIGHT_PARENTHESIS);
                } else if (hasParameter && castable(method, i) && nullabilityTiesOverload(method, i, args.get(i))) {
                    // Json.fromJson(String?, Class<T>) beside fromJson(String, Type), with a non-null String: each is
                    // more specific in one parameter, and Kotlin finds the call ambiguous; Java's choice, by its type
                    argument = new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(argument).add(SpaceEnum.ONE)
                            .add(KotlinKeyword.AS).add(SpaceEnum.ONE)
                            .add(new TextImpl(KotlinTypeName.of(KotlinNullability.parameterType(method.parameters().get(i)), q)))
                            .add(SymbolEnum.RIGHT_PARENTHESIS);
                } else if (hasParameter && castable(method, i) && boxedIntoReference(method, i, args.get(i))) {
                    // new PrimitiveConstant(tag, Integer.valueOf(v)): Java's Integer takes (int, Object), Kotlin's
                    // Int the (int, int) overload; the cast keeps Java's choice
                    argument = new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(argument).add(SpaceEnum.ONE)
                            .add(KotlinKeyword.AS).add(SpaceEnum.ONE)
                            .add(new TextImpl(KotlinTypeName.of(KotlinNullability.parameterType(method.parameters().get(i)), q)))
                            .add(SymbolEnum.RIGHT_PARENTHESIS);
                } else if (hasParameter && castable(method, i) && collectionBesideObject(method, i)) {
                    // template.apply(Collections.singletonMap("name", "Klaus")) beside apply(Object): Java takes the
                    // Map overload; Kotlin's MutableMap<String, Any?> is invariant and takes no Map<String, String>,
                    // so Kotlin took apply(value: Any). The cast keeps Java's choice, unchecked, as Java's generics are
                    argument = new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(argument).add(SpaceEnum.ONE)
                            .add(KotlinKeyword.AS).add(SpaceEnum.ONE)
                            .add(new TextImpl(KotlinTypeName.of(KotlinNullability.parameterType(method.parameters().get(i)), q)))
                            .add(SymbolEnum.RIGHT_PARENTHESIS);
                } else if (hasParameter && castable(method, i) && nullableBesideVarargs(method, i)) {
                    // UserMessage(text: String?) beside UserMessage(name: String, vararg contents: Content): Java
                    // takes the first for UserMessage("hi"), Kotlin the more specific second with no contents
                    argument = new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(argument).add(SpaceEnum.ONE)
                            .add(KotlinKeyword.AS).add(SpaceEnum.ONE)
                            .add(new TextImpl(KotlinTypeName.of(KotlinNullability.parameterType(method.parameters().get(i)), q)))
                            .add(SymbolEnum.RIGHT_PARENTHESIS);
                }
                if (KotlinContext.translatingJava() && mockitoMatcher(args.get(i))) {
                    // verify(listener).onRequest(any()): the matcher returns null, and Kotlin checks a platform value
                    // passed as a non-null parameter -- "any(...) must not be null". The helper's unchecked cast does not
                    argument = new OutputBuilderImpl().add(new TextImpl(MOCKITO_MATCHED)).add(SymbolEnum.LEFT_PARENTHESIS)
                            .add(argument).add(SymbolEnum.RIGHT_PARENTHESIS);
                    KotlinContext.fileHelper(MOCKITO_MATCHED_DECLARATION);
                }
                printed.add(argument);
            }
        }
        if (asArray && args.size() >= method.parameters().size() - 1) printed.add(varargsArray(args, method, q));
        if (trailingLambda == null && !printed.isEmpty() && printed.size() == args.size()
            && unwrap(args.getLast()) instanceof MethodReference
            && trailingLambda(args, method, call, args.size() - 1, asArray)) {
            // a method reference Kotlin has as a lambda, Map.Entry::getValue as { it.value }: trailing as well
            trailingLambda = asTrailing(printed.getLast());
            if (trailingLambda != null) printed.removeLast();
        }
        if (trailingLambda != null) {
            // list.forEach { … }, map.computeIfAbsent(key) { … }: the last argument after the parentheses (#231)
            if (printed.isEmpty()) return trailingLambda;
            return printed.stream().collect(OutputBuilderImpl.joining(SymbolEnum.COMMA, SymbolEnum.LEFT_PARENTHESIS,
                    SymbolEnum.RIGHT_PARENTHESIS, GuideImpl.defaultGuideGenerator())).add(trailingLambda);
        }
        return printed.stream().collect(OutputBuilderImpl.joining(SymbolEnum.COMMA, SymbolEnum.LEFT_PARENTHESIS,
                SymbolEnum.RIGHT_PARENTHESIS, GuideImpl.defaultGuideGenerator()));
    }

    /** A printed lambda, {@code { … }}, with the brace of a trailing one; null for anything else. */
    private static OutputBuilder asTrailing(OutputBuilder printed) {
        List<OutputElement> elements = printed.list();
        if (elements.size() == 1 && elements.getFirst() instanceof TextImpl t && t.text().startsWith("{ ")
            && t.text().endsWith(" }") && t.text().length() > 4) {
            // a method reference's lambda written as one text, { it.value }
            return new OutputBuilderImpl().add(KotlinSymbols.TRAILING_LAMBDA_BRACE).add(SpaceEnum.ONE)
                    .add(text(t.text().substring(2, t.text().length() - 2))).add(SpaceEnum.ONE)
                    .add(KotlinSymbols.LAMBDA_CLOSE);
        }
        if (elements.size() < 2 || elements.getFirst() != SymbolEnum.LEFT_BRACE
            || elements.getLast() != KotlinSymbols.LAMBDA_CLOSE) {
            return null;
        }
        OutputBuilder b = new OutputBuilderImpl().add(KotlinSymbols.TRAILING_LAMBDA_BRACE);
        elements.subList(1, elements.size()).forEach(b::add);
        return b;
    }

    /**
     * Argument {@code i}, a lambda, goes after the parentheses: it is the last argument of a method call, into a
     * parameter of its own (not a varargs element).
     */
    private static boolean trailingLambda(List<Expression> args, MethodInfo method, MethodCall call, int i,
                                          boolean asArray) {
        return KotlinContext.translatingJava() && call != null && method != null && !asArray
               && i == args.size() - 1 && i == method.parameters().size() - 1
               && !method.parameters().get(i).isVarArgs();
    }

    /**
     * {@code stream.filter(Objects::nonNull)} followed by {@code .map { it!! }}: Java's filter leaves no null, Kotlin's
     * keeps the element type nullable ({@code map(classes::get)} makes it a {@code StructClass?}), and every lambda
     * further down the chain would need a {@code !!} it cannot be given. The {@code it!!} never throws.
     */
    private static OutputBuilder nonNullFilter(MethodCall mc, OutputBuilder printed) {
        if (!"filter".equals(mc.methodInfo().name()) || mc.parameterExpressions().size() != 1
            || !"java.util.stream.Stream".equals(mc.methodInfo().typeInfo().fullyQualifiedName())
            || !nonNullPredicate(unwrap(mc.parameterExpressions().getFirst()))) {
            return printed;
        }
        return printed.add(SymbolEnum.DOT).add(new TextImpl("map")).add(KotlinSymbols.TRAILING_LAMBDA_BRACE)
                .add(SpaceEnum.ONE).add(new TextImpl("it!!")).add(SpaceEnum.ONE).add(KotlinSymbols.LAMBDA_CLOSE);
    }

    /**
     * {@code Objects::nonNull}, {@code x -> x != null}, or a conjunction with that test: jenkins's LogRotator,
     * {@code r -> r != null && !shouldKeepRun(r, lsb, lstb)}.
     */
    static boolean nonNullPredicate(Expression e) {
        if (e instanceof MethodReference mr) {
            return "nonNull".equals(mr.methodInfo().name())
                   && "java.util.Objects".equals(mr.methodInfo().typeInfo().fullyQualifiedName());
        }
        if (e instanceof Lambda l && l.parameters().size() == 1) {
            List<Statement> statements = CstQueries.own(l.methodBody().statements());
            Expression value = CstQueries.returnedValue(statements);
            return value != null && nonNullTest(unwrap(value), l.parameters().getFirst());
        }
        return false;
    }

    /** {@code Objects::nonNull} or {@code x -> x != null}, nothing more: Kotlin's {@code filterNotNull()}. */
    static boolean onlyNonNullPredicate(Expression e) {
        Expression u = unwrap(e);
        if (u instanceof MethodReference) return nonNullPredicate(u);
        if (u instanceof Lambda l && l.parameters().size() == 1) {
            Expression value = CstQueries.returnedValue(CstQueries.own(l.methodBody().statements()));
            return value != null && !(unwrap(value) instanceof And) && nonNullTest(unwrap(value), l.parameters().getFirst());
        }
        return false;
    }

    private static boolean nonNullTest(Expression value, ParameterInfo p) {
        if (value instanceof And and) return and.expressions().stream().anyMatch(c -> nonNullTest(unwrap(c), p));
        if (!(value instanceof BinaryOperator bo) || bo.operator() == null) return false;
        return "!=".equals(bo.operator().name())
               && (unwrap(bo.rhs()) instanceof NullConstant && isParameter(bo.lhs(), p)
                   || unwrap(bo.lhs()) instanceof NullConstant && isParameter(bo.rhs(), p));
    }

    private static boolean isParameter(Expression e, ParameterInfo p) {
        return unwrap(e) instanceof VariableExpression ve && p.equals(ve.variable());
    }

    /**
     * {@code Comparator.comparing(order::get)}: a key extractor whose result may be null. Kotlin wants a Comparable
     * key, and an {@code Int?} is none; Java compares the null, and throws there. As
     * {@code comparing({ order.get(it)!! })}, which throws at the same point (and takes an {@code Int?} element too).
     */
    private static final Set<String> COMPARING_KEY = Set.of("comparing", "thenComparing",
            "comparingInt", "comparingLong", "comparingDouble", "thenComparingInt", "thenComparingLong",
            "thenComparingDouble");

    private static boolean comparingKey(MethodInfo method, Expression argument) {
        if (!"java.util.Comparator".equals(method.typeInfo().fullyQualifiedName())
            || !COMPARING_KEY.contains(method.name())
            || !(unwrap(argument) instanceof MethodReference mr) || mr.methodInfo().isConstructor()
            || mr.methodInfo().isStatic() || mr.scope() == null
            || mr.methodInfo().parameters().size() != (unboundGetter(mr) ? 0 : 1)
            || mr.scope() instanceof TypeExpression && !unboundGetter(mr)) {
            return false;
        }
        MethodInfo m = mr.methodInfo();
        return KotlinNullability.nullableJdkResult(m) || KotlinNullability.isNullable(KotlinNullability.returnType(m));
    }

    /**
     * {@code Comparator.comparingDouble(scores::get).reversed()}: the key extractor became a lambda, whose parameter
     * Kotlin cannot type with nothing expected of the comparator. Not {@code comparing}, whose key type is a second
     * type parameter.
     */
    private static boolean comparingKeyCall(MethodCall mc) {
        MethodInfo m = mc.methodInfo();
        return m.isStatic() && m.typeParameters().size() == 1 && mc.parameterExpressions().size() == 1
               && m.name().startsWith("comparing") && comparingKey(m, mc.parameterExpressions().getFirst())
               && noExpectedType(mc);
    }

    /** The compared type as Java infers it, {@code <Any>} for Object. */
    private static String comparedType(MethodCall mc, Qualification q) {
        ParameterizedType comparator = mc.concreteReturnType();
        ParameterizedType t = comparator == null || comparator.parameters().size() != 1 ? null
                : comparator.parameters().getFirst();
        if (t == null || t.wildcard() != null || t.typeParameter() != null && !KotlinContext.typeParameterInScope(t.typeParameter())) {
            return "<Any>";
        }
        return "<" + KotlinTypeName.of(t, q) + ">";
    }

    /**
     * guava's Stats.of(IntStream): {@code values.collect(StatsAccumulator::new, StatsAccumulator::add, …)}, an
     * ObjIntConsumer whose int Java widens to add(double). A Kotlin reference converts nothing: a lambda that does,
     * {@code { r, v -> r.add(v.toDouble()) }}. Null when no parameter needs it.
     */
    private static OutputBuilder wideningReference(MethodReference mr, ParameterizedType functional, Qualification q) {
        MethodInfo m = mr.methodInfo();
        if (m == null || m.isConstructor() || m.parameters().stream().anyMatch(ParameterInfo::isVarArgs)) return null;
        // the functional method's parameters as the reference instantiates them; a library interface's methods may
        // not be loaded (ObjIntConsumer)
        List<ParameterizedType> sam = mr.concreteParameterTypes() != null && !mr.concreteParameterTypes().isEmpty()
                ? mr.concreteParameterTypes() : KotlinNullability.samParameterTypes(functional);
        boolean unbound = !m.isStatic() && unwrap(mr.scope()) instanceof TypeExpression;
        int offset = unbound ? 1 : 0;
        if (sam.size() != m.parameters().size() + offset) return null;
        List<String> names = new ArrayList<>();
        for (int j = 0; j < sam.size(); j++) names.add("p" + j);
        List<String> arguments = new ArrayList<>();
        boolean widens = false;
        for (int j = 0; j < m.parameters().size(); j++) {
            ParameterizedType from = sam.get(j + offset);
            Primitive source = from != null && from.isPrimitiveExcludingVoid() ? primitive(from) : null;
            Primitive target = primitive(m.parameters().get(j).parameterizedType());
            String conversion = source != null && target != null && m.parameters().get(j).parameterizedType()
                    .isPrimitiveExcludingVoid() ? conversion(source, target) : "";
            widens |= !conversion.isEmpty();
            arguments.add(names.get(j + offset) + conversion);
        }
        if (!widens) return null;
        OutputBuilder b = new OutputBuilderImpl().add(SymbolEnum.LEFT_BRACE).add(SpaceEnum.ONE)
                .add(new TextImpl(String.join(", ", names) + " ->")).add(SpaceEnum.ONE);
        if (m.isStatic()) b.add(new TextImpl(KotlinTypeName.staticOwner(m.typeInfo(), q)));
        else if (unbound) b.add(new TextImpl(names.getFirst()));
        else b.add(receiver(mr.scope(), q));
        b.add(SymbolEnum.DOT);
        return b.add(new TextImpl(KotlinNames.name(m.name()) + "(" + String.join(", ", arguments) + ")"))
                .add(SpaceEnum.ONE).add(KotlinSymbols.LAMBDA_CLOSE);
    }

    /** {@code ServerLoaderMetrics::getAddress}: a getter of the element, which the reference takes as its receiver. */
    private static boolean unboundGetter(MethodReference mr) {
        return unwrap(mr.scope()) instanceof TypeExpression && !mr.methodInfo().isStatic()
               && mr.methodInfo().parameters().isEmpty();
    }

    private static OutputBuilder comparingKeyLambda(MethodReference mr, Qualification q) {
        KotlinContext.message(KotlinPrintCode.ASSERT_AT_DEREFERENCE, mr, KotlinContext.describe(mr));
        if (unboundGetter(mr)) {
            // nacos's Comparator.comparing(ServerLoaderMetrics::getAddress), a String? key: the element typed, as
            // comparing's T is fixed by nothing else
            String type = KotlinTypeName.of(mr.scope().parameterizedType()
                    .withNullable(NullableState.NONNULL), q);
            return new OutputBuilderImpl().add(SymbolEnum.LEFT_BRACE).add(SpaceEnum.ONE)
                    .add(new TextImpl("e: " + type)).add(SymbolEnum.LAMBDA)
                    .add(new TextImpl("e." + KotlinNames.name(mr.methodInfo().name()) + "()!!"))
                    .add(SpaceEnum.ONE).add(KotlinSymbols.LAMBDA_CLOSE);
        }
        return new OutputBuilderImpl().add(SymbolEnum.LEFT_BRACE).add(SpaceEnum.ONE).add(receiver(mr.scope(), q))
                .add(SymbolEnum.DOT).add(new TextImpl(KotlinNames.name(mr.methodInfo().name())))
                .add(SymbolEnum.LEFT_PARENTHESIS).add(new TextImpl("it")).add(SymbolEnum.RIGHT_PARENTHESIS)
                .add(new TextImpl("!!")).add(SpaceEnum.ONE).add(KotlinSymbols.LAMBDA_CLOSE);
    }

    /**
     * {@code getOrDefault(x, Foo::new)} beside an overload {@code getOrDefault(T, T)}: Kotlin takes the reference as
     * a value of T (Any) there, unless a SAM constructor makes it the Supplier.
     */
    private static boolean besideTypeParameter(MethodInfo method, int i) {
        if (!KotlinContext.translatingJava()) return false;
        ParameterizedType functional = method.parameters().get(i).parameterizedType();
        if (functional.typeInfo() == null || !functional.typeInfo().isInterface()) return false;
        return method.typeInfo().methods().stream().anyMatch(other -> other != method
                && other.name().equals(method.name()) && other.parameters().size() == method.parameters().size()
                && other.parameters().get(i).parameterizedType().typeParameter() != null
                && other.parameters().get(i).parameterizedType().arrays() == 0);
    }

    /**
     * A method's own varargs parameter (Kotlin's {@code Array<out T>}) passed to a translated method's reference array
     * parameter, which Kotlin declares invariant.
     */
    private static boolean varargsIntoArray(MethodInfo method, int i, Expression arg) {
        if (!KotlinContext.translatingJava() || !KotlinNullability.translated(method.typeInfo())) return false;
        ParameterInfo pi = varargsParameter(arg);
        if (pi == null) return false;
        ParameterizedType target = method.parameters().get(i).parameterizedType();
        return target.arrays() == 1 && !target.componentType().isPrimitiveExcludingVoid()
               && !pi.parameterizedType().componentType().isPrimitiveExcludingVoid();
    }

    /**
     * The varargs parameter the argument is, directly or through a null check that returns it (guava's Invokable:
     * {@code invokeInternal(receiver, checkNotNull(args))}); null otherwise.
     */
    private static ParameterInfo varargsParameter(Expression arg) {
        Expression e = unwrap(arg);
        if (e instanceof MethodCall mc && mc.parameterExpressions().size() == 1 && mc.methodInfo() != null
            && mc.methodInfo().isStatic() && (("checkNotNull".equals(mc.methodInfo().name())
                && "com.google.common.base.Preconditions".equals(mc.methodInfo().typeInfo().fullyQualifiedName()))
                || "requireNonNull".equals(mc.methodInfo().name())
                   && "java.util.Objects".equals(mc.methodInfo().typeInfo().fullyQualifiedName()))) {
            e = unwrap(mc.parameterExpressions().getFirst());
        }
        return e instanceof VariableExpression ve && ve.variable() instanceof ParameterInfo pi && pi.isVarArgs() ? pi : null;
    }

    /** The receiver's Java type has a {@code ?} argument: {@code Map<String, ?>}, Kotlin's {@code Map<String, *>}. */
    private static boolean wildcardReceiver(MethodCall call) {
        if (call.object() == null || call.objectIsImplicit()) return false;
        ParameterizedType java = call.object().parameterizedType();
        return java != null && java.parameters().stream().anyMatch(p -> p != null && p.isUnboundWildcard());
    }

    /**
     * An argument passed as one of the varargs: {@code runtime(format, key, value)} into {@code vararg args: Any}, the
     * element's type with its verdict. Null when {@code i} is no varargs position.
     */
    /**
     * A value of a type variable read through a {@code ?} argument of its receiver: guava's AbstractTable.CellSet, a
     * {@code Cell<?, ?, ?>}'s {@code cell.getValue()}, Kotlin's {@code Any?} from a {@code Cell<*, *, *>}.
     */
    private static boolean starProjectedRead(Expression value) {
        if (!(unwrap(value) instanceof MethodCall mc) || mc.methodInfo() == null || mc.object() == null
            || mc.objectIsImplicit()) return false;
        ParameterizedType result = mc.methodInfo().returnType();
        ParameterizedType receiver = mc.object().parameterizedType();
        if (result.arrays() > 0 || result.typeParameter() == null || receiver == null
            || receiver.typeInfo() != mc.methodInfo().typeInfo()) return false;
        int index = receiver.typeInfo().typeParameters().indexOf(result.typeParameter());
        return index >= 0 && index < receiver.parameters().size() && receiver.parameters().get(index) != null
               && receiver.parameters().get(index).isUnboundWildcard();
    }

    /** Another parameter than the i-th is typed {@code tp?}: {@code getOrDefault(value: T?, defaultValue: T)}. */
    private static boolean nullableSibling(MethodInfo method, int i,
                                           TypeParameter tp) {
        for (int j = 0; j < method.parameters().size(); j++) {
            if (j == i) continue;
            ParameterizedType pt = KotlinNullability.parameterType(method.parameters().get(j));
            if (pt.typeParameter() == tp && pt.arrays() == 0 && KotlinNullability.isNullable(pt)) return true;
        }
        return false;
    }

    private static ParameterizedType varargsElement(MethodInfo method, int i) {
        if (method == null || method.parameters().isEmpty()) return null;
        ParameterInfo last = method.parameters().getLast();
        if (!last.isVarArgs() || i < method.parameters().size() - 1) return null;
        ParameterizedType array = KotlinNullability.parameterType(last);
        return array.arrays() == 1 ? array.componentType() : null;
    }

    /**
     * {@code withRetry(() -> …, n)} beside an overload {@code withRetry(Runnable, int)}: Kotlin may take the lambda as
     * the other interface (a Runnable, whose result is Unit), unless a SAM constructor names Java's.
     */
    private static boolean besideOtherInterface(MethodInfo method, int i) {
        if (!KotlinContext.translatingJava()) return false;
        TypeInfo functional = method.parameters().get(i).parameterizedType().typeInfo();
        if (functional == null || !functional.isInterface()) return false;
        // a library's Callable, beside the Runnable overload executors declare: its other methods may not be loaded
        // (nacos's channel.eventLoop().submit(() -> { …; return true; }), netty's EventExecutorGroup)
        if ("java.util.concurrent.Callable".equals(functional.fullyQualifiedName())
            && !KotlinNullability.translated(method.typeInfo())) {
            return true;
        }
        return method.typeInfo().methods().stream().anyMatch(other -> other != method
                && other.name().equals(method.name()) && other.parameters().size() == method.parameters().size()
                && other.parameters().get(i).parameterizedType().arrays() == 0
                && other.parameters().get(i).parameterizedType().typeInfo() instanceof TypeInfo t
                && t != functional && t.isFunctionalInterface());
    }

    /** A call on a {@code Stream<X?>}: Kotlin hands its functions an X?. */
    private static boolean nullableStreamElements(MethodInfo method, MethodCall call) {
        if (method == null || !"java.util.stream.Stream".equals(method.typeInfo().fullyQualifiedName())
            || call.object() == null || call.objectIsImplicit()) {
            return false;
        }
        ParameterizedType stream = KotlinNullability.kotlinType(call.object());
        if (stream != null && stream.parameters().size() == 1 && KotlinNullability.isNullable(stream.parameters().getFirst())) {
            return true;
        }
        // a Collection<?>'s stream() is a Stream<out Any?> in Kotlin
        ParameterizedType java = call.object().parameterizedType();
        return java != null && java.parameters().size() == 1 && java.parameters().getFirst().isUnboundWildcard();
    }

    /**
     * As {@link #assertingReference(MethodReference, Qualification)}; an unbound getter's result converted to the
     * functional method's primitive, as Java widens it ({@code int getTiedJobCount()} into {@code float weight(T)}).
     */
    private static OutputBuilder assertingReference(MethodReference mr, ParameterizedType functional, Qualification q) {
        MethodInfo m = mr.methodInfo();
        if (m.isConstructor() || m.isStatic() || !m.parameters().isEmpty() || mappedMember(mr) != null
            || !(mr.scope() instanceof TypeExpression) || functional.typeInfo() == null) {
            return assertingReference(mr, q);
        }
        MethodInfo sam;
        try {
            sam = functional.typeInfo().singleAbstractMethod();
        } catch (RuntimeException e) {
            sam = null;
        }
        Primitive to = sam == null || sam.returnType() == null ? null : primitive(sam.returnType());
        Primitive from = m.returnType() == null ? null : primitive(m.returnType());
        String conversion = to != null && from != null && to != from && sam.returnType().isPrimitiveExcludingVoid()
                            && m.returnType().isPrimitiveExcludingVoid() ? conversion(from, to) : "";
        KotlinContext.message(KotlinPrintCode.ASSERT_AT_DEREFERENCE, mr, KotlinContext.describe(mr));
        return text("{ it!!." + KotlinNames.name(m.name()) + "()" + conversion + " }");
    }

    private static boolean hasParameterFor(MethodInfo method, int i) {
        return method != null && i < method.parameters().size() && !method.parameters().get(i).isVarArgs();
    }

    /**
     * A reference as a lambda whose result is asserted: {@code { this.m(it)!! }}, {@code { Owner.m(it)!! }},
     * {@code { it.m()!! }}. Null for any other shape.
     */
    private static OutputBuilder resultAssertingReference(MethodReference mr, Qualification q) {
        MethodInfo m = mr.methodInfo();
        if (m.isConstructor() || mappedMember(mr) != null) return null;
        String name = KotlinNames.name(m.name());
        String call;
        if (mr.scope() instanceof TypeExpression te) {
            if (m.isStatic() && m.parameters().size() == 1) {
                call = KotlinTypeName.staticOwner(te.parameterizedType().typeInfo(), q) + "." + name + "(it)";
            } else if (!m.isStatic() && m.parameters().isEmpty()) {
                call = "it." + name + "()";
            } else {
                return null;
            }
        } else if (!m.isStatic() && m.parameters().size() == 1) {
            KotlinContext.message(KotlinPrintCode.ASSERT_INTO_NON_NULL, mr, KotlinContext.describe(mr));
            return new OutputBuilderImpl().add(SymbolEnum.LEFT_BRACE).add(SpaceEnum.ONE).add(receiver(mr.scope(), q))
                    .add(SymbolEnum.DOT).add(new TextImpl(name + "(it)!!")).add(SpaceEnum.ONE).add(KotlinSymbols.LAMBDA_CLOSE);
        } else {
            return null;
        }
        KotlinContext.message(KotlinPrintCode.ASSERT_INTO_NON_NULL, mr, KotlinContext.describe(mr));
        return text("{ " + call + "!! }");
    }

    /**
     * The constructor's parameter {@code i} is typed by one of its class's type parameters ({@code WeightFunction<T>}),
     * and the type constructed takes a nullable argument for it ({@code TagCloud<LabelAtom?>}).
     */
    private static boolean nullableConstructedArgument(MethodInfo constructor, int i,
                                                       ParameterizedType constructed) {
        List<TypeParameter> own = constructor.typeInfo().typeParameters();
        if (own.isEmpty() || constructed.parameters().size() != own.size()) return false;
        ParameterizedType p = constructor.parameters().get(i).parameterizedType();
        return p.arrays() == 0 && p.parameters().stream().anyMatch(a -> a.typeParameter() != null && a.arrays() == 0
                && own.contains(a.typeParameter())
                && KotlinNullability.isNullable(constructed.parameters().get(own.indexOf(a.typeParameter()))));
    }

    /**
     * A method reference applied to the nullable elements of a stream, which Java passes on as they are:
     * {@code mapToInt(Helper::size)} as {@code { Helper.size(it!!) }} where size takes a non-null Statement, and
     * {@code map(Statement::getId)} as {@code { it!!.getId() }}, {@code map(this::transform)} as
     * {@code { this.transform(it!!) }}. Null when the reference takes the element as it is.
     */
    private static OutputBuilder assertingReference(MethodReference mr, Qualification q) {
        MethodInfo m = mr.methodInfo();
        if (m.isConstructor() || mappedMember(mr) != null) return null;
        String name = KotlinNames.name(m.name());
        if (!(mr.scope() instanceof TypeExpression te)) {
            if (m.isStatic() || m.parameters().size() != 1 || !KotlinNullability.translated(m.typeInfo())
                || KotlinNullability.isNullable(KotlinNullability.parameterType(m.parameters().getFirst()))) {
                return null;
            }
            KotlinContext.message(KotlinPrintCode.ASSERT_INTO_NON_NULL, mr, KotlinContext.describe(mr));
            return new OutputBuilderImpl().add(SymbolEnum.LEFT_BRACE).add(SpaceEnum.ONE).add(receiver(mr.scope(), q))
                    .add(SymbolEnum.DOT).add(new TextImpl(name + "(it!!)")).add(SpaceEnum.ONE).add(KotlinSymbols.LAMBDA_CLOSE);
        }
        // a library's parameter is a platform type, which takes the null: Objects::isNull stays a reference
        if (m.isStatic() && m.parameters().size() == 1 && KotlinNullability.translated(m.typeInfo())
            && !KotlinNullability.isNullable(KotlinNullability.parameterType(m.parameters().getFirst()))) {
            KotlinContext.message(KotlinPrintCode.ASSERT_INTO_NON_NULL, mr, KotlinContext.describe(mr));
            return text("{ " + KotlinTypeName.staticOwner(te.parameterizedType().typeInfo(), q) + "." + name + "(it!!) }");
        }
        if (!m.isStatic() && m.parameters().isEmpty()) {
            KotlinContext.message(KotlinPrintCode.ASSERT_AT_DEREFERENCE, mr, KotlinContext.describe(mr));
            return text("{ it!!." + name + "() }");
        }
        return null;
    }

    /**
     * {@code Optional<Statement> o = stats.stream().filter(…).findAny()}: Java's Optional never holds a null, but
     * Kotlin types the result after the stream's {@code Statement?} elements, or after a {@code map} lambda that
     * returns null (Java's empty), and an {@code Optional<Statement?>} is no {@code Optional<Statement>}.
     */
    private static boolean optionalOfNullable(Expression e, ParameterizedType target) {
        if (target == null || target.typeInfo() == null || !"java.util.Optional".equals(target.typeInfo().fullyQualifiedName())
            || target.parameters().size() != 1 || KotlinNullability.isNullable(target.parameters().getFirst())
            || !(unwrap(e) instanceof MethodCall mc)) {
            return false;
        }
        String declaring = mc.methodInfo().typeInfo().fullyQualifiedName();
        ParameterizedType result = mc.methodInfo().returnType();
        return result != null && result.typeInfo() != null && "java.util.Optional".equals(result.typeInfo().fullyQualifiedName())
               && ("java.util.Optional".equals(declaring) || "java.util.stream.Stream".equals(declaring))
               && nullableInChain(mc);
    }

    /**
     * Somewhere in this Optional or Stream chain Kotlin's element type becomes nullable: a stream of X? elements, or
     * a {@code map} lambda that returns null.
     */
    private static boolean nullableInChain(MethodCall mc) {
        for (Expression x = mc; unwrap(x) instanceof MethodCall c; x = c.object()) {
            String declaring = c.methodInfo().typeInfo().fullyQualifiedName();
            if (!"java.util.Optional".equals(declaring) && !"java.util.stream.Stream".equals(declaring)) {
                ParameterizedType t = KotlinNullability.kotlinType(c);
                return t != null && t.parameters().size() == 1 && KotlinNullability.isNullable(t.parameters().getFirst());
            }
            if ("map".equals(c.methodInfo().name()) && c.parameterExpressions().size() == 1
                && unwrap(c.parameterExpressions().getFirst()) instanceof Lambda l && returnsNull(l)) {
                return true;
            }
            if (c.object() == null || c.objectIsImplicit()) return false;
        }
        return false;
    }

    /** {@code null}, {@code c ? x : null}, or a value Kotlin types nullable ({@code stats.get(0).getExprents()}). */
    private static boolean mayBeNull(Expression e) {
        Expression x = unwrap(e);
        if (x instanceof NullConstant) return true;
        if (x instanceof InlineConditional ic && KotlinNullCheckShapes.elvis(ic) != null) {
            return mayBeNull(KotlinNullCheckShapes.elvis(ic).otherwise());
        }
        if (x instanceof InlineConditional ic) return mayBeNull(ic.ifTrue()) || mayBeNull(ic.ifFalse());
        return KotlinNullability.nullableInKotlin(x);
    }

    private static boolean returnsNull(Lambda l) {
        boolean[] found = {false};
        l.methodBody().visit((Element e) -> {
            if (e instanceof ReturnStatement rs && !rs.hasNoValue() && mayBeNull(rs.expression())) found[0] = true;
            return !found[0];
        });
        return found[0];
    }

    /**
     * A key extractor of {@code Comparator.comparingInt(o -> o.id)} that sorts nullable elements: Kotlin infers its
     * parameter from the list, {@code Collections.sort(sorted, …)} with a {@code MutableList<Statement?>}, and Java
     * throws where it dereferences the null.
     */
    /**
     * The comparator of {@code Arrays.sort(array, from, to, (e1, e2) -> …)} over an array whose elements Kotlin types
     * nullable (guava's ImmutableSortedMap.fromEntries): its parameters are nullable too, and Java's requireNonNull(e1)
     * in it is Kotlin's e1!!.
     */
    private static boolean sortsNullableArray(MethodInfo method, MethodCall call) {
        if (method == null || !"java.util.Arrays".equals(method.typeInfo().fullyQualifiedName())
            || !"sort".equals(method.name()) && !"parallelSort".equals(method.name())
            || call.parameterExpressions().isEmpty()) {
            return false;
        }
        ParameterizedType array = KotlinNullability.kotlinType(call.parameterExpressions().getFirst());
        return array != null && array.arrays() == 1 && KotlinNullability.isNullable(array.componentType());
    }

    private static boolean sortsNullable(MethodInfo method) {
        if (method == null || !"java.util.Comparator".equals(method.typeInfo().fullyQualifiedName())
            || !method.name().startsWith("comparing") && !method.name().startsWith("thenComparing")) {
            return false;
        }
        if (!(KotlinContext.enclosingCall() instanceof MethodCall outer)) return false;
        String owner = outer.methodInfo().typeInfo().fullyQualifiedName();
        Expression sorted = switch (outer.methodInfo().name()) {
            case "sort" -> "java.util.Collections".equals(owner) && !outer.parameterExpressions().isEmpty()
                    ? outer.parameterExpressions().getFirst() : outer.objectIsImplicit() ? null : outer.object();
            case "sorted", "min", "max" -> outer.objectIsImplicit() ? null : outer.object();
            default -> null;
        };
        ParameterizedType t = sorted == null ? null : KotlinNullability.kotlinType(sorted);
        return t != null && t.parameters().size() == 1 && KotlinNullability.isNullable(t.parameters().getFirst());
    }

    /**
     * A lambda of {@code Optional.map}, {@code filter}, {@code flatMap}, {@code ifPresent} on an Optional whose
     * Kotlin type argument is nullable (a map lambda before it returned null, Java's empty): Java never calls it with
     * null, Kotlin types its parameter nullable. The {@code !!} on its dereferences cannot throw.
     */
    private static boolean optionalOfNullableValue(MethodInfo method, MethodCall call) {
        return method != null && "java.util.Optional".equals(method.typeInfo().fullyQualifiedName())
               && Set.of("map", "flatMap", "filter", "ifPresent", "ifPresentOrElse").contains(method.name())
               && !call.objectIsImplicit() && unwrap(call.object()) instanceof MethodCall receiver
               && nullableInChain(receiver);
    }

    private static final Set<String> LOOKUPS = Set.of("get", "getOrDefault", "containsKey",
            "containsValue", "contains", "indexOf", "lastIndexOf", "remove");

    /**
     * The {@code Object} parameter of a lookup on a Java collection or map that Kotlin maps to its own: Kotlin's member
     * takes the element or key type, its stdlib extension of the same name ({@code Map<out K, V>.get(key: K)},
     * {@code Iterable<T>.contains(element: T)}, …) a nullable one too, and returns what Java's returns for a null.
     * <p>
     * The extension infers its T from its inputs alone: {@code set.contains(exit)} with a {@code BasicBlockStatement?}
     * into a {@code Set<Statement>} has none to infer from, and the argument is cast to {@code Statement?}.
     *
     * @return the element (or key) type; null when this is no such lookup, or the argument is not of a subtype
     */
    private static ParameterizedType nullableLookup(MethodInfo method, MethodCall call,
                                          Expression argument, int i) {
        if (!LOOKUPS.contains(method.name()) || call.object() == null || call.objectIsImplicit()) return null;
        // this@LocalCache.get(key): the receiver's own override of a java.util lookup, which Kotlin declares
        // get(key: K) as Map's; and Map's remove(key, value), whose value is a V
        MethodInfo lookup = method.typeInfo().fullyQualifiedName().startsWith("java.util.")
                ? method : method.overrides().stream()
                .filter(o -> o.typeInfo().fullyQualifiedName().startsWith("java.util.")).findFirst().orElse(null);
        if (lookup == null) return null;
        boolean removeEntry = "remove".equals(method.name()) && method.parameters().size() == 2
                              && lookup.typeInfo().fullyQualifiedName().endsWith("Map");
        if ("remove".equals(method.name()) && method.parameters().size() != 1 && !removeEntry) return null;
        ParameterizedType p = lookup.parameters().get(i).parameterizedType();
        if (!p.isJavaLangObject() || p.arrays() != 0 || i != 0 && !removeEntry) return null;
        ParameterizedType element = lookedUp(call.object().parameterizedType(), lookup.typeInfo(),
                "containsValue".equals(method.name()) || removeEntry && i == 1 ? 1 : 0);
        if (element != null && element.wildcard() != null && element.wildcard().isSuper()) {
            // lst.remove(post) on a MutableList<in Statement?>: the member takes the bound, when that is nullable
            ParameterizedType kotlin = lookedUp(KotlinNullability.kotlinType(call.object()), method.typeInfo(),
                    "containsValue".equals(method.name()) ? 1 : 0);
            element = kotlin != null && kotlin.wildcard() != null && kotlin.wildcard().isSuper()
                      && KotlinNullability.isNullable(kotlin) ? kotlin.withWildcard(null) : null;
        }
        ParameterizedType argumentType = argument.parameterizedType();
        if (element != null && unwrap(argument) instanceof NullConstant && element.wildcard() == null
            && element.typeInfo() != null) {
            // fernflower's ExceptionDeobfuscator: !exceptions.contains(null) of a Set<String>, which no T fits
            return element;
        }
        if (typeVariableLookup(element, argumentType)) return element;
        if (element != null && argumentType != null && element.typeParameter() != null && element.arrays() == 0
            && element.wildcard() == null && argumentType.arrays() == 0
            && argumentType.typeParameter() == element.typeParameter()) {
            // values.contains(v) with a V into a Set<V>: Kotlin's member takes the V as it is, null included
            return element;
        }
        boolean found = element != null && argumentType != null && element.arrays() == argumentType.arrays()
                        && element.wildcard() == null && element.typeInfo() != null
                        && (element.typeInfo() == argumentType.typeInfo()
                            || element.arrays() == 0
                               && isSubtype(argumentType.typeInfo(), element.typeInfo(), new HashSet<>()));
        if (!found && element != null && element.wildcard() != null && !element.wildcard().isSuper()
            && KotlinNullability.nullableInKotlin(argument)) {
            // guava's Iterators.removeAll: elementsToRemove.contains(removeFrom.next()) on a Collection<?>. Kotlin's
            // Collection<*> takes any Any? through the extension; `!!` would throw where Java finds nothing
            return p;
        }
        if (!found && lookup == method && unrelatedLookup(element, argumentType)) {
            // jenkins's View: viewItems.contains(currentTask), a Queue.Task in a Collection<TopLevelItem>. The
            // extension's T would be their common supertype, which is no input type; a cast to the element class
            // could throw where the object is both. Up to Any?, which is
            return p;
        }
        return found ? element : null;
    }

    /** Element and argument are classes, neither the other's subtype. */
    private static boolean unrelatedLookup(ParameterizedType element, ParameterizedType argumentType) {
        return element != null && argumentType != null && element.arrays() == 0 && argumentType.arrays() == 0
               && element.wildcard() == null && element.typeParameter() == null && argumentType.typeParameter() == null
               && element.typeInfo() != null && argumentType.typeInfo() != null
               && !argumentType.isPrimitiveExcludingVoid() && !element.typeInfo().isJavaLangObject()
               && !argumentType.typeInfo().isJavaLangObject()
               && !isSubtype(argumentType.typeInfo(), element.typeInfo(), new HashSet<>())
               && !isSubtype(element.typeInfo(), argumentType.typeInfo(), new HashSet<>());
    }

    /**
     * guava's {@code map.remove(key)} with an {@code Object} key into a {@code Map<K, V>}: the element is a type
     * variable the argument is not. The cast to {@code K?} is unchecked, as Java's lookup is; casting to a class would
     * throw where Java finds nothing.
     */
    private static boolean typeVariableLookup(ParameterizedType element, ParameterizedType argumentType) {
        return element != null && argumentType != null && element.typeParameter() != null && element.arrays() == 0
               && element.wildcard() == null && argumentType.arrays() == 0
               && argumentType.typeParameter() != element.typeParameter();
    }

    /**
     * The parameter's type can be written at the call: it names none of the called method's own type parameters
     * ({@code Maps.transformValues}'s {@code Function<? super V1, V2>}), which only the callee knows.
     */
    /**
     * A reference to a generic constructor or static method, whose type arguments only the target gives, passed where
     * the callee's own type parameters are inferred: {@code Collector.of(LinkedHashMultiset::create, …)}. Only a
     * supplier, with the reference's functional type fully known.
     */
    private static boolean genericReferenceTyping(MethodInfo method, int i,
                                                  MethodReference mr) {
        if (!KotlinContext.translatingJava() || castable(method, i) || mr.methodInfo() == null) return false;
        MethodInfo referenced = mr.methodInfo();
        boolean generic = referenced.isConstructor() ? !referenced.typeInfo().typeParameters().isEmpty()
                : referenced.isStatic() && !referenced.typeParameters().isEmpty();
        ParameterizedType functional = mr.parameterizedType();
        TypeInfo samType = method.parameters().get(i).parameterizedType().typeInfo();
        // a supplier only: a reference that takes values (Optional.map(List::of)) gets them typed by the receiver
        boolean supplier = samType != null && samType.singleAbstractMethod() != null
                           && samType.singleAbstractMethod().parameters().isEmpty();
        return generic && supplier && functional != null && functional.typeInfo() == samType
               && functional.arrays() == 0 && !functional.parameters().isEmpty()
               && functional.parameters().stream().allMatch(p -> p.wildcard() == null && !CstQueries.mentionsAny(p,
                        method.typeParameters()));
    }

    /**
     * A constructor reference's type with its captured arguments' bounds in their place: guava's
     * {@code toMap(keyFunction, …, LinkedHashMap::new)} with a {@code Function<? super T, ? extends K>} key function
     * types the reference {@code Supplier<LinkedHashMap<? extends K, V>>}, whose {@code out K} no map Kotlin infers
     * for toMap's {@code M : Map<K, U>} matches; the object constructed has plain arguments.
     */
    private static ParameterizedType withoutBoundedWildcards(ParameterizedType pt) {
        if (pt.parameters().isEmpty()) return pt;
        List<ParameterizedType> arguments = new ArrayList<>();
        for (ParameterizedType a : pt.parameters()) {
            ParameterizedType plain = a.wildcard() == null || a.wildcard().isUnbound() ? a : a.withWildcard(null);
            arguments.add(withoutBoundedWildcards(plain));
        }
        return pt.withParameters(arguments);
    }

    private static boolean castable(MethodInfo method, int i) {
        ParameterizedType p = method.parameters().get(i).parameterizedType();
        return method.typeParameters().stream().noneMatch(tp -> CstQueries.mentions(p, tp));
    }

    /**
     * The callee's parameter is nullable in Kotlin, an overload of the same arity takes a non-null supertype there,
     * and the argument is non-null: Kotlin finds neither more specific, Java takes the narrower one.
     */
    private static boolean nullableBesideWiderOverload(MethodInfo method, int i,
                                                       Expression argument, boolean named) {
        if (!KotlinContext.translatingJava() || !KotlinNullability.translated(method.typeInfo())
            || i >= method.parameters().size() || method.parameters().get(i).isVarArgs()) return false;
        // a named argument needs the callee's Kotlin: a test compiles against the Java class where the callee's file
        // does not compile (guava's FauxveridesTest, ImmutableSortedSet.copyOf), so only within its own source set
        MethodInfo caller = KotlinContext.currentMethod();
        if (named && (caller == null || caller.typeInfo().compilationUnit().sourceSet()
                                        != method.typeInfo().compilationUnit().sourceSet())) return false;
        ParameterInfo p = method.parameters().get(i);
        ParameterizedType type = p.parameterizedType();
        if (type.arrays() != 0 || type.typeInfo() == null || type.typeParameter() != null
            || !KotlinNullability.isNullable(KotlinNullability.parameterType(p))
            || KotlinNullability.nullableInKotlin(argument)) return false;
        return method.typeInfo().methods().stream().anyMatch(o -> o != method && o.name().equals(method.name())
                && o.parameters().size() == method.parameters().size() && !o.parameters().get(i).isVarArgs()
                && o.parameters().get(i).parameterizedType().arrays() == 0
                && o.parameters().get(i).parameterizedType().typeInfo() != null
                && o.parameters().get(i).parameterizedType().typeInfo() != type.typeInfo()
                && isSubtype(type.typeInfo(), o.parameters().get(i).parameterizedType().typeInfo(), new HashSet<>())
                && !KotlinNullability.isNullable(KotlinNullability.parameterType(o.parameters().get(i))));
    }

    /** An overload of the same arity whose {@code i}-th parameter has the same name: naming it picks neither. */
    private static boolean widerOverloadOfTheSameName(MethodInfo method, int i) {
        String name = method.parameters().get(i).name();
        return method.typeInfo().methods().stream().anyMatch(o -> o != method && o.name().equals(method.name())
                && o.parameters().size() == method.parameters().size() && o.parameters().get(i).name().equals(name)
                && o.parameters().get(i).parameterizedType().typeInfo()
                   != method.parameters().get(i).parameterizedType().typeInfo());
    }

    private static boolean isSubtype(TypeInfo sub, TypeInfo sup, Set<TypeInfo> visited) {
        if (sub == null || !visited.add(sub)) return false;
        if (sub == sup) return true;
        if (sub.parentClass() != null && isSubtype(sub.parentClass().typeInfo(), sup, visited)) return true;
        return sub.interfacesImplemented().stream().anyMatch(i -> isSubtype(i.typeInfo(), sup, visited));
    }

    /**
     * A collection parameter of a translated method where an overload of the same arity takes {@code Object}: the
     * argument may not be exactly Kotlin's invariant {@code MutableMap<K, V>}, and Kotlin then picks the other.
     */
    private static boolean collectionBesideObject(MethodInfo method, int i) {
        if (method == null || i >= method.parameters().size() || !KotlinNullability.translated(method.typeInfo())) {
            return false;
        }
        ParameterizedType p = method.parameters().get(i).parameterizedType();
        if (p.arrays() > 0 || p.typeParameter() != null || method.parameters().get(i).isVarArgs()
            || KotlinTypeName.readOnly(p, null).equals(KotlinTypeName.of(p, null))) {
            return false;
        }
        List<MethodInfo> candidates = method.isConstructor()
                ? method.typeInfo().constructors() : method.typeInfo().methods();
        return candidates.stream().anyMatch(m -> m != method && m.name().equals(method.name())
                && m.parameters().size() == method.parameters().size()
                && m.parameters().get(i).parameterizedType().isJavaLangObject());
    }

    private static final String MOCKITO_MATCHED = "mockitoMatched";
    private static final String UNCHECKED_CLASS_DECLARATION = """
            @Suppress("UNCHECKED_CAST")
            private fun <T> uncheckedClass(value: Class<*>): Class<T> = value as Class<T>""";

    /**
     * {@code Class<T>} or {@code Class<? extends T>} (jenkins's {@code Descriptor(Class<? extends T>)}) of a class's
     * type parameter (not a method's, which nothing would fix for the helper).
     */
    private static boolean classOfClassTypeParameter(ParameterizedType target) {
        return target.arrays() == 0 && target.typeInfo() != null
               && "java.lang.Class".equals(target.typeInfo().fullyQualifiedName())
               && target.parameters().size() == 1 && target.parameters().getFirst().isTypeParameter()
               && (target.parameters().getFirst().wildcard() == null
                   || !target.parameters().getFirst().wildcard().isUnbound()
                      && !target.parameters().getFirst().wildcard().isSuper())
               && !target.parameters().getFirst().typeParameter().isMethodTypeParameter();
    }

    private static final String MOCKITO_MATCHED_DECLARATION = """
            @Suppress("UNCHECKED_CAST")
            private fun <T> mockitoMatched(value: T?): T = value as T""";
    private static final Set<String> MOCKITO_MATCHER_TYPES = Set.of("org.mockito.ArgumentMatchers",
            "org.mockito.AdditionalMatchers", "org.mockito.hamcrest.MockitoHamcrest");

    /**
     * A Mockito matcher as an argument, {@code any()}, {@code eq(x)}, {@code argThat(…)}, {@code captor.capture()}:
     * it registers the matcher and returns null (or 0, for a primitive), a value Kotlin would check against a
     * non-null parameter.
     */
    private static boolean mockitoMatcher(Expression arg) {
        if (!(unwrap(arg) instanceof MethodCall mc) || mc.methodInfo() == null) return false;
        MethodInfo m = mc.methodInfo();
        if (m.returnType() == null || m.returnType().isPrimitiveExcludingVoid()) return false;
        String owner = m.typeInfo().fullyQualifiedName();
        return MOCKITO_MATCHER_TYPES.contains(owner)
               || "org.mockito.ArgumentCaptor".equals(owner) && "capture".equals(m.name());
    }

    /**
     * A boxed argument ({@code Integer}) into a reference parameter ({@code Object}) where an overload takes the
     * primitive at that position: Kotlin's type for both is {@code Int}, and it picks the primitive overload.
     */
    private static boolean boxedIntoReference(MethodInfo method, int i, Expression arg) {
        if (method == null || i >= method.parameters().size()) return false;
        ParameterizedType p = method.parameters().get(i).parameterizedType();
        ParameterizedType a = arg.parameterizedType();
        if (p == null || a == null || p.isPrimitiveExcludingVoid() || p.arrays() > 0 || method.parameters().get(i).isVarArgs()
            || a.isPrimitiveExcludingVoid() || primitive(a) == null || primitive(p) != null) {
            return false;
        }
        Primitive boxed = primitive(a);
        List<MethodInfo> candidates = method.isConstructor()
                ? method.typeInfo().constructors() : method.typeInfo().methods();
        return candidates.stream().anyMatch(m -> m != method && m.name().equals(method.name())
                && m.parameters().size() == method.parameters().size()
                && m.parameters().get(i).parameterizedType().isPrimitiveExcludingVoid()
                && primitive(m.parameters().get(i).parameterizedType()) == boxed);
    }

    /**
     * A nullable parameter of a method without varargs, where an overload starts with the same types, non-null, and
     * ends in varargs: Kotlin finds that one more specific for a non-null argument, and calls it without varargs.
     */
    private static boolean nullableBesideVarargs(MethodInfo method, int i) {
        if (method == null || i >= method.parameters().size() || method.parameters().getLast().isVarArgs()) return false;
        ParameterizedType declared = KotlinNullability.parameterType(method.parameters().get(i));
        if (declared == null || declared.isPrimitiveExcludingVoid() || !KotlinNullability.isNullable(declared)) return false;
        int n = method.parameters().size();
        List<MethodInfo> candidates = method.isConstructor()
                ? method.typeInfo().constructors() : method.typeInfo().methods();
        return candidates.stream().anyMatch(m -> m != method && m.name().equals(method.name())
                && m.parameters().size() == n + 1 && m.parameters().getLast().isVarArgs()
                && IntStream.range(0, n).allMatch(j -> {
                    ParameterizedType mine = method.parameters().get(j).parameterizedType();
                    ParameterizedType theirs = m.parameters().get(j).parameterizedType();
                    return mine.typeInfo() != null && mine.typeInfo() == theirs.typeInfo() && mine.arrays() == theirs.arrays();
                }));
    }

    /** The receiver's type argument {@code index} as the declaring type sees it: E of a Set<E>, K or V of a Map. */
    private static ParameterizedType lookedUp(ParameterizedType receiver, TypeInfo declaring, int index) {
        if (receiver == null || receiver.typeInfo() == null) return null;
        try {
            ParameterizedType seen = receiver.typeInfo() == declaring ? receiver
                    : receiver.concreteSuperType(declaring.asParameterizedType());
            return seen == null || index >= seen.parameters().size() ? null : seen.parameters().get(index);
        } catch (RuntimeException | AssertionError e) {
            return null;
        }
    }

    /**
     * The array that Java passes as the varargs themselves: Kotlin takes it spread, {@code *names}. That is the last
     * argument in the varargs position, with as many array dimensions as the parameter; not {@code null}.
     */
    /**
     * The varargs of a constructor whose Kotlin header takes an {@code Array<T>} ({@link
     * KotlinTypePrinter#varargsAsArray}): an array as it is, a vararg parameter copied ({@code arrayOf(*openOptions)},
     * an {@code Array<out T>}), single values as {@code arrayOf<T>(a, b)}, none as {@code emptyArray<T>()}.
     */
    private static OutputBuilder varargsArray(List<Expression> args, MethodInfo method,
                                              Qualification q) {
        int last = method.parameters().size() - 1;
        if (spread(args, method, last)) {
            Expression array = args.get(last);
            if (vararg(array)) {
                return new OutputBuilderImpl().add(new TextImpl("arrayOf")).add(SymbolEnum.LEFT_PARENTHESIS).add(SPREAD)
                        .add(print(array, q)).add(SymbolEnum.RIGHT_PARENTHESIS);
            }
            return KotlinNullability.asserted(array, KotlinPrintCode.ASSERT_INTO_NON_NULL, q);
        }
        ParameterizedType element = method.parameters().get(last).parameterizedType().componentType();
        String type = KotlinTypeName.of(element, q);
        if (args.size() == last) return text("emptyArray<" + type + ">()");
        return text("arrayOf<" + type + ">").add(args.subList(last, args.size()).stream().map(e -> widened(e, element, q))
                .collect(OutputBuilderImpl.joining(SymbolEnum.COMMA, SymbolEnum.LEFT_PARENTHESIS,
                        SymbolEnum.RIGHT_PARENTHESIS, GuideImpl.defaultGuideGenerator())));
    }

    private static boolean spread(List<Expression> args, MethodInfo method, int i) {
        if (method == null || method.parameters().isEmpty() || i != args.size() - 1
            || i != method.parameters().size() - 1) {
            return false;
        }
        ParameterInfo varargs = method.parameters().getLast();
        ParameterizedType type = args.get(i).parameterizedType();
        return varargs.isVarArgs() && type != null && !(unwrap(args.get(i)) instanceof NullConstant)
               && type.arrays() == varargs.parameterizedType().arrays();
    }

    /**
     * As {@link #widened}, for a value that is returned or initializes a variable (not an argument, whose own paths
     * convert it): a reference array Java's covariance accepts gets the unchecked cast Kotlin needs.
     * {@code TypeVariable<?>[] params = cls.getTypeParameters()}, {@code return array} of a vararg: Kotlin's are an
     * {@code Array<out TypeVariable<Class<T>>>}, an {@code Array<out Any?>}. Erased, the cast checks only that it is
     * an array.
     */
    /**
     * As {@link #assigned}, for a method's returned value. jenkins's WebSocketSession: return
     * handler().sendText(text), a library's Future<Void>, Kotlin's Future<Void!>, from a method printed to return
     * Future<Unit>. Cast as nullIntoVoid's result is: unchecked and erased; get() still returns Java's null. Not for an
     * initializer: a local's type is then inferred (da2dc68fb)
     */
    static OutputBuilder returned(Expression e, ParameterizedType target, Qualification q) {
        if (!libraryVoidResult(e, target) && !libraryNullFilter(e, target)) return assigned(e, target, q);
        KotlinContext.message(KotlinPrintCode.UNCHECKED_CAST, e, KotlinContext.describe(e));
        return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(operand(PrecedenceEnum.CAST, e, q))
                .add(SpaceEnum.ONE).add(KotlinKeyword.AS).add(SpaceEnum.ONE)
                .add(new TextImpl(KotlinTypeName.of(target, q))).add(SymbolEnum.RIGHT_PARENTHESIS);
    }

    static OutputBuilder assigned(Expression e, ParameterizedType target, Qualification q) {
        if (mappedIntoSequenced(e, target)) {
            KotlinContext.message(KotlinPrintCode.UNCHECKED_CAST, e, KotlinContext.describe(e));
            return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(operand(PrecedenceEnum.CAST, e, q))
                    .add(SpaceEnum.ONE).add(KotlinKeyword.AS).add(SpaceEnum.ONE)
                    .add(new TextImpl(KotlinTypeName.of(target, q))).add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        if (unwrap(e) instanceof MethodCall mc && fixingTarget(target) && TARGET_FIXED.get().add(mc)) {
            try {
                return assigned(e, target, q);
            } finally {
                TARGET_FIXED.get().remove(mc);
            }
        }
        Map.Entry<ConstructorCall, ParameterizedType> typed = targetTypedAnonymous(e, target);
        if (typed == null) return intoRawTarget(e, target, () -> assignedTo(e, target, q));
        ANONYMOUS_SUPERTYPE.get().put(typed.getKey(), typed.getValue());
        try {
            return intoRawTarget(e, target, () -> assignedTo(e, target, q));
        } finally {
            ANONYMOUS_SUPERTYPE.get().remove(typed.getKey());
        }
    }

    /**
     * A value of a collection type Kotlin maps to its own (List, Set, Collection) into one of Java 21's sequenced
     * interfaces: timefold's {@code SequencedCollection<VariableDescriptor<Solution_>> getDeclaredVariableDescriptors()}
     * returns a List. Java's List is a SequencedCollection, Kotlin's MutableList is not one for kotlinc; the cast
     * holds at run time. A Java class (LinkedHashSet) is one already.
     */
    static boolean mappedIntoSequenced(Expression e, ParameterizedType target) {
        if (!KotlinContext.translatingJava() || target == null || target.arrays() != 0 || target.typeInfo() == null
            || !target.typeInfo().fullyQualifiedName().startsWith("java.util.Sequenced")) {
            return false;
        }
        ParameterizedType value = KotlinNullability.kotlinType(e);
        return value != null && value.arrays() == 0 && value.typeInfo() != null
               && KotlinTypeName.isMapped(value.typeInfo().fullyQualifiedName());
    }

    /**
     * A library call filtering nullable elements with {@code Objects::nonNull}, into non-null ones: jenkins's
     * Iterators.removeNull, {@code return Iterators.filter(itr, Objects::nonNull)} of an {@code Iterator<T?>} into
     * an {@code Iterator<T>}. Kotlin types the result as the argument, {@code UnmodifiableIterator<T?>}; the filter is
     * Java's unchecked narrowing.
     */
    private static boolean libraryNullFilter(Expression e, ParameterizedType target) {
        if (!KotlinContext.translatingJava() || !(unwrap(e) instanceof MethodCall mc) || mc.methodInfo() == null
            || KotlinNullability.translated(mc.methodInfo().typeInfo()) || target == null || target.arrays() != 0
            || target.typeInfo() == null || target.parameters().isEmpty()
            || target.parameters().stream().anyMatch(KotlinNullability::isNullable)) {
            return false;
        }
        boolean filter = mc.parameterExpressions().stream().anyMatch(a -> unwrap(a) instanceof MethodReference mr
                && mr.methodInfo() != null && "nonNull".equals(mr.methodInfo().name())
                && "java.util.Objects".equals(mr.methodInfo().typeInfo().fullyQualifiedName()));
        return filter && mc.parameterExpressions().stream().anyMatch(a -> {
            ParameterizedType t = KotlinNullability.kotlinType(a);
            return t != null && t.arrays() == 0 && t.parameters().stream().anyMatch(KotlinNullability::isNullable);
        });
    }

    /**
     * A library call whose result has a {@code Void} type argument (a {@code CompletableFuture<Void>}), into a type
     * with one ({@code Future<Void>}): Kotlin's is a Unit there.
     */
    private static boolean libraryVoidResult(Expression e, ParameterizedType target) {
        if (!KotlinContext.translatingJava() || !(unwrap(e) instanceof MethodCall mc) || mc.methodInfo() == null
            || KotlinNullability.translated(mc.methodInfo().typeInfo())
            || KotlinTypeName.isMapped(mc.methodInfo().typeInfo().fullyQualifiedName())
            || target == null || target.arrays() != 0 || target.typeInfo() == null) {
            return false;
        }
        ParameterizedType result = mc.concreteReturnType() != null ? mc.concreteReturnType() : mc.parameterizedType();
        return result != null && result.arrays() == 0 && result.parameters().stream().anyMatch(KotlinExpressionPrinter::isVoid)
               && target.parameters().stream().anyMatch(KotlinExpressionPrinter::isVoid);
    }

    private static boolean isVoid(ParameterizedType t) {
        return t.arrays() == 0 && t.wildcard() == null && t.typeInfo() != null
               && "java.lang.Void".equals(t.typeInfo().fullyQualifiedName());
    }

    // calls initializing or returned into a target with every type argument named: Kotlin infers from it
    private static final ThreadLocal<Set<MethodCall>> TARGET_FIXED =
            ThreadLocal.withInitial(() -> Collections.newSetFromMap(new IdentityHashMap<>()));

    /** A generic class type whose arguments are all named, no wildcard (guava's {@code Set<@Nullable Object>}). */
    private static boolean fixingTarget(ParameterizedType target) {
        return target != null && target.arrays() == 0 && target.typeInfo() != null && !target.parameters().isEmpty()
               && target.parameters().stream().allMatch(a -> a.wildcard() == null);
    }

    // anonymous classes whose supertype's argument is the target of the call they are handed to: see below
    private static final ThreadLocal<Map<ConstructorCall, ParameterizedType>> ANONYMOUS_SUPERTYPE =
            ThreadLocal.withInitial(IdentityHashMap::new);

    /**
     * nacos's UtilsAndCommons: {@code metadataMap = JacksonUtils.toObj(metadata, new TypeReference<Map<String,
     * String>>() {})}, a {@code <T> T toObj(String, TypeReference<T>)} whose T the anonymous class fixes, assigned to
     * a {@code MutableMap<String, String?>}: the anonymous class's supertype takes the target's type, or Kotlin's
     * invariant T differs. The anonymous class and that supertype; null when the call is not of that shape.
     */
    private static Map.Entry<ConstructorCall, ParameterizedType> targetTypedAnonymous(Expression e,
                                                                                            ParameterizedType target) {
        if (!KotlinContext.translatingJava() || target == null || target.arrays() > 0 || target.typeInfo() == null
            || !(unwrap(e) instanceof MethodCall mc) || mc.methodInfo() == null) {
            return null;
        }
        MethodInfo m = mc.methodInfo();
        TypeParameter tp = m.returnType().typeParameter();
        if (tp == null || m.returnType().arrays() > 0 || !m.typeParameters().contains(tp)) return null;
        List<Expression> args = mc.parameterExpressions();
        for (int i = 0; i < args.size() && i < m.parameters().size(); i++) {
            ParameterizedType p = m.parameters().get(i).parameterizedType();
            if (!(unwrap(args.get(i)) instanceof ConstructorCall cc) || cc.anonymousClass() == null
                || p.parameters().size() != 1 || p.parameters().getFirst().typeParameter() != tp) {
                continue;
            }
            ParameterizedType parent = cc.anonymousClass().parentClass();
            if (parent == null || parent.typeInfo() != p.typeInfo() || parent.parameters().size() != 1) continue;
            return Map.entry(cc, parent.withParameters(List.of(target.withNullable(
                    NullableState.NONNULL))));
        }
        return null;
    }

    /** {@code print}, with {@code e} known to go into {@code target}, which may be raw: see {@link #RAW_TARGET}. */
    private static OutputBuilder intoRawTarget(Expression e, ParameterizedType target,
                                               Supplier<OutputBuilder> print) {
        Expression call = unwrap(e);
        // an Object target fixes nothing either: jenkins's createCollection(Class) { return new ArrayList(); }
        if (!KotlinContext.translatingJava() || !(call instanceof ConstructorCall || call instanceof MethodCall)
            || !rawGeneric(target) && !(call instanceof ConstructorCall && target != null && target.isJavaLangObject())) {
            return print.get();
        }
        boolean added = RAW_TARGET.get().add(call);
        try {
            return print.get();
        } finally {
            if (added) RAW_TARGET.get().remove(call);
        }
    }

    private static OutputBuilder assignedTo(Expression e, ParameterizedType target, Qualification q) {
        if (KotlinContext.translatingJava() && target != null && target.arrays() == 0 && target.typeInfo() != null
            && unwrap(e) instanceof VariableExpression ve) {
            ParameterizedType erasure = KotlinTypeName.constructorTypeParameterErasure(ve.parameterizedType());
            if (erasure != null && erasure.arrays() == 0 && erasure.typeInfo() != null
                && erasure.typeInfo() != target.typeInfo()
                && !isSubtype(erasure.typeInfo(), target.typeInfo(), new HashSet<>())) {
                // guava's Invokable: this.member = member, an <M extends AccessibleObject & Member> printed as its
                // erasure, AccessibleObject; the other bound is checked, as Java's bytecode does
                return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(print(e, q)).add(SpaceEnum.ONE)
                        .add(KotlinKeyword.AS).add(SpaceEnum.ONE).add(new TextImpl(KotlinTypeName.of(target, q)))
                        .add(SymbolEnum.RIGHT_PARENTHESIS);
            }
        }
        if (KotlinContext.translatingJava() && unwrap(e) instanceof MethodReference && target != null
            && target.arrays() == 0 && target.typeInfo() != null && target.typeInfo().isInterface()
            && !KotlinTypeName.isMapped(target.typeInfo().fullyQualifiedName())
            && target.parameters().stream().allMatch(p -> p != null && p.wildcard() == null)) {
            // guava's Escaper: Function<String, String> asFunction = this::escape. Kotlin converts a reference to a
            // Java interface only as an argument; anywhere else the SAM constructor does
            return new OutputBuilderImpl().add(new TextImpl(KotlinTypeName.of(
                            target.withNullable(NullableState.NONNULL), q)))
                    .add(SymbolEnum.LEFT_PARENTHESIS).add(print(e, q)).add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        // only where a value is assigned or returned: an argument's target is Java's parameter type, not Kotlin's
        if (KotlinContext.translatingJava() && target != null && target.arrays() == 1
            && unwrap(e) instanceof MethodCall tc && tc.methodInfo() != null
            && ("toArray".equals(tc.methodInfo().name()) && tc.parameterExpressions().size() == 1
                || ownTypeVariableArray(tc.methodInfo(), tc.methodInfo().returnType()))
            && KotlinNullability.translated(tc.methodInfo().typeInfo())
            && !KotlinNullability.isNullable(target.componentType())) {
            ParameterizedType result = KotlinNullability.kotlinType(e);
            if (result != null && result.arrays() == 1 && KotlinNullability.isNullable(result.componentType())) {
                // guava's Parameter.getDeclaredAnnotations(): annotations.toArray(new Annotation[0]), guava's own
                // <T> toArray(other: Array<T?>): Array<T?>, into an Array<Annotation>: Java's array is filled; erased,
                // the cast checks nothing. As Synchronized's ObjectArrays.toArrayImpl(delegate(), array), a T[] of
                // the method's own T
                KotlinContext.message(KotlinPrintCode.UNCHECKED_CAST, e, KotlinContext.describe(e));
                return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(print(e, q)).add(SpaceEnum.ONE)
                        .add(KotlinKeyword.AS).add(SpaceEnum.ONE).add(new TextImpl(KotlinTypeName.of(target, q)))
                        .add(SymbolEnum.RIGHT_PARENTHESIS);
            }
        }
        if (KotlinContext.translatingJava() && target != null && target.arrays() == 0 && !target.parameters().isEmpty()
            && unwrap(e) instanceof VariableExpression ve && (ve.variable() instanceof LocalVariable
                                                               || ve.variable() instanceof ParameterInfo)) {
            ParameterizedType value = KotlinNullability.kotlinType(e);
            if (value != null && value.arrays() == 0 && sameUpToStatesAndWildcards(value, target)
                && !sameArgumentStates(value, target)) {
                // guava's Futures.allAsList: @SuppressWarnings("nullness") ListenableFuture<List<V>> nonNull = nullable,
                // a ListenableFuture<List<@Nullable V>>: Java's unchecked nullness, Kotlin's invariant generics' cast
                KotlinContext.message(KotlinPrintCode.UNCHECKED_CAST, e, KotlinContext.describe(e));
                return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(print(e, q)).add(SpaceEnum.ONE)
                        .add(KotlinKeyword.AS).add(SpaceEnum.ONE)
                        .add(new TextImpl(KotlinTypeName.of(target.withNullable(value.nullable()), q)))
                        .add(SymbolEnum.RIGHT_PARENTHESIS);
            }
        }
        if (KotlinContext.translatingJava() && target != null && target.arrays() == 0 && target.typeInfo() != null
            && !target.parameters().isEmpty() && fixedSupertypeWithNonNullArgument(e, target)) {
            // guava's Equivalence.equals(): return Equals.INSTANCE, whose class extends Equivalence<Object>, as the
            // Equivalence<Any?> a caller's null makes the result: Kotlin's invariant generics cast, unchecked
            KotlinContext.message(KotlinPrintCode.UNCHECKED_CAST, e, KotlinContext.describe(e));
            return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(print(e, q)).add(SpaceEnum.ONE)
                    .add(KotlinKeyword.AS).add(SpaceEnum.ONE).add(new TextImpl(KotlinTypeName.of(target, q)))
                    .add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        if (KotlinContext.translatingJava() && unwrap(e) instanceof MethodCall mc && target != null
            && !target.parameters().isEmpty() && mc.typeArguments().stream().anyMatch(KotlinTypeName::definitelyNonNull)
            && sameUpToStates(mc.parameterizedType(), target) && nullableArgument(mc.methodInfo())) {
            // guava's NullsFirstOrdering.reverse(): ….<@NonNull S>nullsLast(), an Ordering<@Nullable S>, returned as an
            // Ordering<S> whose S may be null itself: Java's nullness is unchecked, Kotlin's invariant generics cast
            KotlinContext.message(KotlinPrintCode.UNCHECKED_CAST, e, KotlinContext.describe(e));
            return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(print(e, q)).add(SpaceEnum.ONE)
                    .add(KotlinKeyword.AS).add(SpaceEnum.ONE).add(new TextImpl(KotlinTypeName.of(target, q)))
                    .add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        if (!KotlinContext.translatingJava() || !covariantArray(e, target)) return widened(e, target, q);
        KotlinContext.message(KotlinPrintCode.UNCHECKED_CAST, e, KotlinContext.describe(e));
        // guava's RegularImmutableMap: createEntryArray(n) as Array<Entry<K, V>?>, whose K and V only the cast types
        return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(withoutExpectedType(e, () -> print(e, q)))
                .add(SpaceEnum.ONE)
                .add(KotlinKeyword.AS).add(SpaceEnum.ONE).add(new TextImpl(KotlinTypeName.of(target, q)))
                .add(SymbolEnum.RIGHT_PARENTHESIS);
    }

    /**
     * {@code e}, converted to {@code target} when Java widens it implicitly and Kotlin does not: {@code s.toInt()}
     * for a short where an int is expected, {@code i.toLong()}, {@code c.code}. A Kotlin integer literal adapts to an
     * integral type by itself.
     */
    static OutputBuilder widened(Expression e, ParameterizedType target, Qualification q) {
        if (unwrap(e) instanceof Lambda l && target != null && target.arrays() == 0 && !target.parameters().isEmpty()
            && samConstructor(l, q) != null && sameUpToStates(l.concreteFunctionalType(), target)) {
            // DEFAULT_MAX_RESULTS: Function<Query, Int?> = Function<Query, Int?> { 3 }: Kotlin's generics are
            // invariant, so the SAM constructor takes the type arguments of what it initializes, states included
            return lambda(l, KotlinTypeName.of(target.withNullable(NullableState.NONNULL), q), q);
        }
        if (unwrap(e) instanceof Cast c && target != null && target.arrays() > 0
            && c.parameterizedType().arrays() == target.arrays() && (sameUpToStates(c.parameterizedType(), target)
                || target.arrays() == 1 && Objects.equals(
                        c.parameterizedType().componentType().withNullable(NullableState.NONNULL),
                        target.componentType().withNullable(NullableState.NONNULL)))) {
            // Futures.gwtCompatibleToArray: (ListenableFuture<? extends T>[]) c.toArray(…) into an
            // Array<ListenableFuture<out T>?>, the element's wildcards as they are
            // guava's ImmutableMap.SerializedForm: V[] values = (V[]) this.values into an Array<V?>: Kotlin's arrays are
            // invariant, and the cast checks no element; it takes the element state of what it initializes
            ParameterizedType castType = target.withNullable(c.parameterizedType().nullable());
            return cast(c, castType, KotlinNullability.isNullable(target) && KotlinNullability.nullableCast(c), q);
        }
        if (unwrap(e) instanceof Cast c && target != null && target.arrays() == 1
            && c.parameterizedType().arrays() == 1 && c.parameterizedType().componentType().typeInfo() != null
            && c.parameterizedType().componentType().typeInfo() == target.componentType().typeInfo()
            && KotlinNullability.isNullable(target.componentType())
            && !KotlinNullability.isNullable(c.parameterizedType().componentType())) {
            // guava's RegularImmutableMap.EMPTY: new RegularImmutableMap<>((Entry<Object, Object>[]) EMPTY_ENTRY_ARRAY,
            // …) into entries: Array<Entry<K, V>?>, the class's own K and V: the cast keeps its own type arguments,
            // and takes the element state of the parameter
            ParameterizedType own = c.parameterizedType();
            ParameterizedType castType = own.withComponentType(own.componentType()
                    .withNullable(NullableState.NULLABLE));
            return cast(c, castType, KotlinNullability.isNullable(target) && KotlinNullability.nullableCast(c), q);
        }
        if (unwrap(e) instanceof Cast c && target != null && !target.parameters().isEmpty()
            && c.parameterizedType().typeInfo() != null && c.parameterizedType().typeInfo() == target.typeInfo()
            && c.parameterizedType().arrays() == target.arrays()
            && c.parameterizedType().parameters().size() == target.parameters().size()
            // states only: guardrailClass(Class<C>) takes (Class<G>) x, whose G is no C
            && sameUpToStates(c.parameterizedType(), target)) {
            // (Map<String, Object>) Json.fromJson(…) into a Map<String, Object?>: Kotlin's generics are invariant, and
            // the cast checks no type argument; it takes those of what it initializes
            ParameterizedType castType = target.withNullable(c.parameterizedType().nullable());
            return cast(c, castType, KotlinNullability.isNullable(target) && KotlinNullability.nullableCast(c), q);
        }
        if (unwrap(e) instanceof Cast c && target != null && rawCastTo(c.parameterizedType(), target)) {
            // return (Collector) TO_IMMUTABLE_LIST into a Collector<E, ?, ImmutableList<E>>: Java's raw type converts
            // unchecked, Kotlin's Collector<*, *, *> does not; the cast takes the type arguments of what it initializes
            ParameterizedType castType = superWildcardsAsAny(target).withNullable(c.parameterizedType().nullable());
            return cast(c, castType, KotlinNullability.isNullable(target) && KotlinNullability.nullableCast(c), q);
        }
        if (unwrap(e) instanceof Cast c && KotlinNullability.isNullable(target) && KotlinNullability.nullableCast(c)) {
            // String factory = (String) properties.get(key): Java's cast lets the null through. After the two above,
            // which keep the target's type arguments: guava's Multisets, entrySet = (Set) unmodifiableSet(…)
            return cast(c, true, q);
        }
        if (target != null && unwrap(e) instanceof MethodCall mc && optionalFactory(mc) && target.typeInfo() != null
            && "java.util.Optional".equals(target.typeInfo().fullyQualifiedName()) && target.arrays() == 0
            && target.parameters().size() == 1 && target.parameters().getFirst().typeParameter() != null
            && target.parameters().getFirst().wildcard() == null) {
            // Optional.ofNullable(element) into an Optional<T>: Kotlin's Optional bounds its T non-null, so the call
            // is an Optional<T & Any>, which the invariant Optional<T> is not. Erased, the cast checks nothing. The
            // operand has no expected type: guava's Streams.findLast, Optional.empty<Any>() as Optional<T>
            KotlinContext.message(KotlinPrintCode.UNCHECKED_CAST, e, KotlinContext.describe(e));
            return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS)
                    .add(withoutExpectedType(e, () -> print(e, q))).add(SpaceEnum.ONE)
                    .add(KotlinKeyword.AS).add(SpaceEnum.ONE)
                    .add(new TextImpl(KotlinTypeName.of(target.withNullable(NullableState.NONNULL), q)))
                    .add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        if (target != null && target.arrays() == 1 && unwrap(e) instanceof MethodCall mc && mc.methodInfo() != null
            && (toArray(mc.methodInfo()) || toArrayOf(mc.methodInfo())) && KotlinNullability.isNullable(target.componentType())) {
            // return c.toArray() into an Object[] whose elements are nullable: toTypedArray<Any?>(), as Kotlin's
            // arrays are invariant
            Map.Entry<MethodCall, ParameterizedType> previous = TO_ARRAY_TARGET.get();
            TO_ARRAY_TARGET.set(Map.entry(mc, target.componentType()));
            try {
                return print(e, q);
            } finally {
                TO_ARRAY_TARGET.set(previous);
            }
        }
        if (target != null && target.arrays() == 0 && unwrap(e) instanceof MethodCall mc && mc.methodInfo() != null
            && !mc.typeArguments().isEmpty() && target.parameters().stream().anyMatch(KotlinNullability::isNullable)
            && !optionalOfNullable(e, target) && !rawOf(rawValueType(e), target)) {
            // List<Integer> r = Ranges.<Integer>range(2, 4) into a MutableList<Int?>: Kotlin's generics are invariant,
            // so the explicit type arguments take the states of what the call initializes, range<Int?>
            Map.Entry<MethodCall, ParameterizedType> previous = TYPE_ARGUMENTS_TARGET.get();
            TYPE_ARGUMENTS_TARGET.set(Map.entry(mc, target));
            try {
                return print(e, q);
            } finally {
                TYPE_ARGUMENTS_TARGET.set(previous);
            }
        }
        if (unwrap(e) instanceof Cast c && target != null && target.arrays() > 0
            && c.parameterizedType().arrays() == target.arrays() && sameUpToStates(c.parameterizedType(), target)
            && KotlinTypeName.primitiveArray(c.parameterizedType().componentType()) == null) {
            // (E[]) new Object[n] into an Array<E?>: Kotlin's arrays are invariant, and the cast checks no element;
            // it takes the elements' states of what it initializes
            ParameterizedType castType = target.withNullable(c.parameterizedType().nullable());
            return cast(c, castType, KotlinNullability.isNullable(target) && KotlinNullability.nullableCast(c), q);
        }
        if (e instanceof ArrayInitializer ai && target != null && target.arrays() > 0) {
            // {…} takes its type from what it initializes: its elements may all be null, or arrays themselves
            return arrayInitializer(ai, target, q);
        }
        if (e instanceof InlineConditional ic && target != null && KotlinNullCheckShapes.elvis(ic) != null) {
            KotlinNullCheckShapes.Elvis elvis = KotlinNullCheckShapes.elvis(ic);
            return elvis(elvis, widened(elvis.otherwise(), target, q), q);
        }
        if (e instanceof InlineConditional ic && target != null && KotlinNullCheckShapes.safeCall(ic) != null) {
            return print(ic, q);
        }
        if (e instanceof InlineConditional ic && target != null && KotlinNullCheckShapes.let(ic) != null) {
            KotlinNullCheckShapes.Let let = KotlinNullCheckShapes.let(ic);
            return let(let, ic, () -> branch(let.body(), () -> arrayBranch(let.body(), target, q), q),
                    let.otherwise() == null ? null : () -> widened(let.otherwise(), target, q), q);
        }
        if (e instanceof InlineConditional ic && target != null && !isElvis(ic)) {
            // each branch converted to what the whole initializes: if (m != null) ArrayList<Pair?>(m) else null
            return new OutputBuilderImpl().add(KotlinKeyword.IF).add(SpaceEnum.ONE).add(SymbolEnum.LEFT_PARENTHESIS)
                    .add(condition(ic, q)).add(SymbolEnum.RIGHT_PARENTHESIS).add(SpaceEnum.ONE)
                    .add(branch(ic.ifTrue(), () -> arrayBranch(ic.ifTrue(), target, q), q)).add(SpaceEnum.ONE)
                    .add(KotlinKeyword.ELSE).add(SpaceEnum.ONE)
                    .add(branch(ic.ifFalse(), () -> arrayBranch(ic.ifFalse(), target, q), q));
        }
        if (unwrap(e) instanceof ConstructorCall cc && target != null && cc.anonymousClass() == null) {
            ParameterizedType withStates = withTargetStates(cc.parameterizedType(), target);
            if (withStates != null) return inCall(cc, () -> constructorCall(cc, withStates, q));
        }
        if (unwrap(e) instanceof ConstructorCall cc && target != null && typeToken(cc, target)) {
            // MAP_TYPE: TypeReference<MutableMap<String, Any?>> = object : TypeReference<MutableMap<String, Any?>>() { }:
            // 'new TypeReference<>() {}' takes the type arguments of what it initializes, states included, as a
            // constructor call does (Kotlin's generics are invariant; langchain4j DefaultStructuredPromptFactory,
            // maddi-mod#38). Only without members, which would override with the supertype's arguments
            return anonymousClass(cc, target.withNullable(NullableState.NONNULL), q);
        }
        if (unwrap(e) instanceof ConstructorCall cc && cc.arrayInitializer() == null && cc.anonymousClass() == null
            && target != null && target.arrays() > 0 && cc.parameterizedType().arrays() == target.arrays()
            && cc.parameterExpressions().stream().filter(x -> !x.isEmpty()).count() == 1 && nonNullElements(target)) {
            // Offsets[] offsets = new Offsets[n], filled before it is read: arrayOfNulls is an Array<Offsets?>, and the
            // declaration's elements are non-null. Erased, the cast checks nothing: a slot read before it is filled
            // fails later, as Java's null does
            ParameterizedType created = rawOf(cc.parameterizedType(), target) ? target : cc.parameterizedType();
            KotlinContext.message(KotlinPrintCode.UNCHECKED_CAST, cc, KotlinContext.describe(cc));
            return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS)
                    .add(inCall(cc, () -> constructorCall(cc, created, q))).add(SpaceEnum.ONE).add(KotlinKeyword.AS)
                    .add(SpaceEnum.ONE).add(new TextImpl(KotlinTypeName.of(target, q))).add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        if (unwrap(e) instanceof ConstructorCall cc && cc.arrayInitializer() == null && cc.anonymousClass() == null
            && target != null && cc.parameterizedType().arrays() > 0 && rawOf(cc.parameterizedType(), target)) {
            // new FastSparseSet[n][]: Kotlin's arrays are invariant, so the elements are the declaration's, <Int> not <*>
            return inCall(cc, () -> constructorCall(cc, target, q));
        }
        if (unwrap(e) instanceof ConstructorCall cc && cc.arrayInitializer() != null && target != null
            && target.arrays() == cc.parameterizedType().arrays()) {
            // new Object[]{…}: as {…}, with the element state of what it initializes (Array<Any?>)
            return arrayInitializer(cc.arrayInitializer(), target, q);
        }
        if (optionalOfNullable(e, target)) {
            KotlinContext.message(KotlinPrintCode.UNCHECKED_CAST, e, KotlinContext.describe(e));
            return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(operand(PrecedenceEnum.CAST, e, q))
                    .add(SpaceEnum.ONE).add(KotlinKeyword.AS).add(SpaceEnum.ONE)
                    .add(new TextImpl(KotlinTypeName.of(target, q))).add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        if (target != null && !(unwrap(e) instanceof ConstructorCall) && !(unwrap(e) instanceof NullConstant)
            && (rawOf(rawValueType(e), target) || rawInto(rawValueType(e), target))) {
            // FastSparseSet<Integer>[] empty = FastSparseSet.EMPTY_ARRAY: Java's unchecked conversion is Kotlin's
            // unchecked cast; an Array<FastSparseSet<*>?> is no Array<FastSparseSet<Int>?>
            String cast = KotlinTypeName.of(target, q);
            if (mentionsOutOfScope(target) && classOfClassTypeParameter(target)
                && rawValueType(e).typeInfo() == target.typeInfo()) {
                // jenkins's GlobalConfiguration: super((Class) Descriptor.self()) into Descriptor<T>'s Class<T>, a T
                // the supertype fixes but no name here does. Kotlin infers the helper's T from the parameter
                KotlinContext.message(KotlinPrintCode.UNCHECKED_CAST, e, KotlinContext.describe(e));
                KotlinContext.fileHelper(UNCHECKED_CLASS_DECLARATION);
                return new OutputBuilderImpl().add(new TextImpl("uncheckedClass")).add(SymbolEnum.LEFT_PARENTHESIS)
                        .add(print(e, q)).add(SymbolEnum.RIGHT_PARENTHESIS);
            }
            if (mentionsOutOfScope(target)) {
                // nacos's queryOne(jdbcTemplate, sql, ClassUtils.findClassByName(name)) into the callee's Class<R>,
                // an R not in scope here: Java infers it from the raw Class's erasure, Object. A Class's is an
                // instance type, non-null (GrpcUtils's toObj(stream, classType) then returns an Any)
                cast = rawValueType(e).typeInfo() != target.typeInfo() ? null
                        : "java.lang.Class".equals(target.typeInfo().fullyQualifiedName()) ? "Class<Any>"
                        : KotlinTypeName.erased(rawValueType(e), q);
            }
            if (cast != null) {
                KotlinContext.message(KotlinPrintCode.UNCHECKED_CAST, e, KotlinContext.describe(e));
                return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(operand(PrecedenceEnum.CAST, e, q))
                        .add(SpaceEnum.ONE).add(KotlinKeyword.AS).add(SpaceEnum.ONE)
                        .add(new TextImpl(cast)).add(SymbolEnum.RIGHT_PARENTHESIS);
            }
        }
        Primitive to = target == null ? null : primitive(target);
        Primitive from = primitive(e.parameterizedType());
        if (narrowedConstant(from, to)) {
            // char MIN = 0, byte MAX_POWER_OF_TWO = 1 << 6: Java narrows a constant implicitly. A Kotlin integer
            // literal adapts to Byte and Short by itself, not to Char
            if (unwrap(e) instanceof IntConstant ic && to == Primitive.CHAR && ic.constant() >= 0 && ic.constant() <= 0xFFFF) {
                return text(charLiteral((char) ic.constant().intValue()));
            }
            if (unwrap(e) instanceof IntConstant) return print(e, q);
            OutputBuilder narrowed = valueOperand(e, q);
            for (String call : conversion(from, to).split("\\.")) {
                if (!call.isEmpty()) narrowed.add(SymbolEnum.DOT).add(new TextImpl(call));
            }
            return narrowed;
        }
        if (to == null || from == null || from == to || from == Primitive.BOOLEAN || to == Primitive.BOOLEAN
            || to == Primitive.CHAR || rank(to) < rank(from)) {
            return print(e, q);
        }
        if (unwrap(e) instanceof IntConstant && to != Primitive.FLOAT && to != Primitive.DOUBLE) return print(e, q);
        // limit(maxResults) with an Integer field: Java unboxes, and throws on null; Kotlin's Int? has no toLong()
        OutputBuilder receiver = valueOperand(e, q);
        for (String call : conversion(from, to).split("\\.")) {
            if (!call.isEmpty()) receiver.add(SymbolEnum.DOT).add(new TextImpl(call));
        }
        return receiver;
    }

    /** Java widens {@code e}'s primitive into {@code target}'s, and Kotlin wants it explicit. */
    private static boolean widens(Expression e, ParameterizedType target) {
        Primitive to = target == null ? null : primitive(target);
        Primitive from = primitive(e.parameterizedType());
        return to != null && from != null && from != to && from != Primitive.BOOLEAN && to != Primitive.BOOLEAN
               && to != Primitive.CHAR && rank(to) >= rank(from) && !(unwrap(e) instanceof IntConstant);
    }

    /** An int (or char) constant Java narrows into a char, byte or short without a cast. */
    private static boolean narrowedConstant(Primitive from, Primitive to) {
        return to != null && from != null && from != to
               && (to == Primitive.CHAR || to == Primitive.BYTE || to == Primitive.SHORT)
               && (from == Primitive.INT || from == Primitive.CHAR || from == Primitive.SHORT);
    }

    /**
     * {@code ArrayList<BasicBlock?>()} where a {@code MutableList<BasicBlock?>} is initialized: the target's arguments,
     * when they are the constructed type's arguments up to their states at any depth (same number, same types:
     * {@code ArrayList<E>} for {@code List<E>}, {@code HashMap<K, V>} for {@code Map<K, V>}). Kotlin's generics are
     * invariant, so {@code ArrayList<BasicBlock>} is no {@code MutableList<BasicBlock?>}, and neither is
     * {@code ArrayList<MutableList<Exprent>>} a {@code MutableList<MutableList<Exprent?>>} (fernflower: 25 initializers).
     * Null when there is nothing to change.
     */
    private static ParameterizedType withTargetStates(ParameterizedType constructed, ParameterizedType target) {
        if (constructed.arrays() > 0 || target.arrays() > 0 || constructed.parameters().isEmpty()
            || constructed.parameters().size() != target.parameters().size()
            || !passesParametersOn(constructed.typeInfo(), target.typeInfo())) {
            return null;
        }
        boolean changed = false;
        List<ParameterizedType> arguments = new ArrayList<>();
        for (int i = 0; i < constructed.parameters().size(); i++) {
            ParameterizedType mine = constructed.parameters().get(i);
            ParameterizedType theirs = target.parameters().get(i);
            // Metadata(new HashMap<>()) into a MutableMap<String?, *>: a star takes any argument, the constructed one
            if (theirs != null && theirs.isUnboundWildcard()) {
                arguments.add(mine);
                continue;
            }
            if (!sameUpToStatesAndWildcards(mine, theirs)) return null;
            changed |= !mine.equals(theirs);
            arguments.add(theirs);
        }
        return changed ? constructed.withParameters(arguments) : null;
    }

    /**
     * {@code sub}'s type parameters are {@code sup}'s arguments as they are, in order: ArrayList<E> a List<E>. Not
     * guava's NullsFirstOrdering<T>, an Ordering<@Nullable T>: the target's Ordering<S?> is its S, not its S?.
     */
    private static boolean passesParametersOn(TypeInfo sub, TypeInfo sup) {
        if (sub == null || sup == null) return false;
        if (sub == sup) return true;
        ParameterizedType formal = sub.asParameterizedType();
        ParameterizedType seen;
        try {
            seen = formal.concreteSuperType(sup.asParameterizedType());
        } catch (RuntimeException | AssertionError e) {
            return false;
        }
        if (seen == null || seen.parameters().size() != formal.parameters().size()) return false;
        for (int i = 0; i < formal.parameters().size(); i++) {
            if (seen.parameters().get(i).typeParameter() != formal.parameters().get(i).typeParameter()) return false;
        }
        // a direct supertype that annotates an argument @Nullable passes it on as T?
        Stream<ParameterizedType> direct = Stream.concat(
                sub.parentClass() == null ? Stream.empty() : Stream.of(sub.parentClass()),
                sub.interfacesImplemented().stream());
        return direct.filter(d -> d.typeInfo() == sup).noneMatch(d -> KotlinTypePrinter.declaredArguments(d).parameters()
                .stream().anyMatch(KotlinNullability::isNullable));
    }

    /** The same type, ignoring the nullable states of it and its arguments; a wildcard is never the same. */
    /**
     * As {@link #sameUpToStates}, where a wildcard matches the same wildcard: guava's Striped.SmallLazyStriped,
     * {@code new AtomicReferenceArray<>(size)} into an {@code AtomicReferenceArray<@Nullable ArrayReference<? extends L>>}.
     */
    /** The type arguments' states agree at every depth (the types themselves compared elsewhere). */
    private static boolean sameArgumentStates(ParameterizedType a, ParameterizedType b) {
        for (int i = 0; i < a.parameters().size() && i < b.parameters().size(); i++) {
            ParameterizedType x = a.parameters().get(i);
            ParameterizedType y = b.parameters().get(i);
            if (KotlinNullability.isNullable(x) != KotlinNullability.isNullable(y) || !sameArgumentStates(x, y)) {
                return false;
            }
        }
        return true;
    }

    private static boolean sameUpToStatesAndWildcards(ParameterizedType a, ParameterizedType b) {
        if (a == null || b == null || !Objects.equals(a.wildcard(), b.wildcard())
            || !Objects.equals(a.typeInfo(), b.typeInfo()) || a.arrays() != b.arrays()
            || !Objects.equals(a.typeParameter(), b.typeParameter())
            || a.parameters().size() != b.parameters().size()) {
            return false;
        }
        for (int i = 0; i < a.parameters().size(); i++) {
            if (!sameUpToStatesAndWildcards(a.parameters().get(i), b.parameters().get(i))) return false;
        }
        return true;
    }

    private static boolean sameUpToStates(ParameterizedType a, ParameterizedType b) {
        if (a == null || b == null || a.wildcard() != null || b.wildcard() != null
            || !Objects.equals(a.typeInfo(), b.typeInfo()) || a.arrays() != b.arrays()
            || !Objects.equals(a.typeParameter(), b.typeParameter())
            || a.parameters().size() != b.parameters().size()) {
            return false;
        }
        for (int i = 0; i < a.parameters().size(); i++) {
            if (!sameUpToStates(a.parameters().get(i), b.parameters().get(i))) return false;
        }
        return true;
    }

    /**
     * A reference array value Kotlin types otherwise than the array it lands in: a vararg parameter (or its clone),
     * Kotlin's {@code Array<out T>}; or a value whose Java element type is another than the target's, which only
     * Java's covariance accepts. Not where Java casts, creates or converts the array itself.
     */
    private static boolean covariantArray(Expression e, ParameterizedType target) {
        if (target == null || target.arrays() == 0 || KotlinTypeName.primitiveArray(target.componentType()) != null
            || target.componentType().isPrimitiveExcludingVoid()
            // a raw array target (Box[][] g = grid) is typed from its value
            || target.typeInfo() != null && !target.typeInfo().typeParameters().isEmpty() && target.parameters().isEmpty()) {
            return false;
        }
        Expression u = unwrap(e);
        if (u instanceof MethodCall mc && "clone".equals(mc.methodInfo() == null ? null : mc.methodInfo().name())
            && mc.object() != null && vararg(mc.object())) {
            return true;
        }
        if (vararg(u)) return true;
        if (!(u instanceof MethodCall mc && !toArray(mc.methodInfo()) && !toArrayOf(mc.methodInfo())
              || u instanceof VariableExpression)) {
            return false;
        }
        ParameterizedType value = u.parameterizedType();
        if (value == null || value.arrays() != target.arrays() || target.typeInfo() == null
            || target.typeParameter() != null || value.isPrimitiveExcludingVoid()) {
            return false;
        }
        // @Nullable Object[] unsoundlyCovariantArray = a, of a T[] (guava's toArray(T[] a) implementations)
        if (value.typeParameter() != null) return target.typeInfo().isJavaLangObject();
        return value.typeInfo() != null && !sameUpToStates(value, target)
               && !(value.typeInfo() == target.typeInfo() && value.parameters().isEmpty());
    }

    /**
     * A reference array handed to a translated method's array parameter that is invariant ({@code Array<Any?>}, not
     * printed {@code Array<out …>}) where Java's covariance accepts it: {@code copyIntoArray(other, 0)} of a T[].
     */
    private static boolean covariantArrayArgument(MethodInfo method, int i,
                                                  Expression arg) {
        if (!KotlinContext.translatingJava() || method == null || i >= method.parameters().size()
            || !KotlinNullability.translated(method.typeInfo()) || !castable(method, i)) {
            return false;
        }
        ParameterInfo p = method.parameters().get(i);
        ParameterizedType type = KotlinNullability.parameterType(p);
        return !p.isVarArgs() && type.arrays() == 1 && !KotlinMethodPrinter.covariantArray(p, type)
               && covariantArray(arg, p.parameterizedType());
    }

    /**
     * An array whose elements Kotlin types non-null handed to a translated method's invariant array parameter whose
     * elements are nullable: guava's RegularImmutableSet.EMPTY, {@code new RegularImmutableSet<>(EMPTY_ARRAY, 0,
     * EMPTY_ARRAY, 0)}, an {@code Array<Any>} into {@code table: Array<Any?>}. Erased, the cast checks nothing.
     */
    private static boolean nullableElementsParameter(MethodInfo method, int i,
                                                     Expression arg) {
        if (!KotlinContext.translatingJava() || method == null || i >= method.parameters().size()
            || !KotlinNullability.translated(method.typeInfo())) {
            return false;
        }
        ParameterInfo p = method.parameters().get(i);
        ParameterizedType type = KotlinNullability.parameterType(p);
        if (p.isVarArgs() || type.arrays() != 1 || KotlinMethodPrinter.covariantArray(p, type)
            || !KotlinNullability.isNullable(type.componentType()) || type.componentType().typeParameter() != null) {
            return false;
        }
        ParameterizedType value = KotlinNullability.kotlinType(arg);
        return value != null && value.arrays() == 1 && !(unwrap(arg) instanceof ConstructorCall)
               && !KotlinNullability.isNullable(value.componentType()) && value.componentType().wildcard() == null
               && sameUpToStates(value.componentType(), type.componentType());
    }

    private static boolean vararg(Expression e) {
        return unwrap(e) instanceof VariableExpression ve && ve.variable() instanceof ParameterInfo pi && pi.isVarArgs();
    }

    /** {@code new X[0]} of a reference X: its element type; null otherwise. */
    private static ParameterizedType emptyReferenceArray(Expression e) {
        if (!(unwrap(e) instanceof ConstructorCall cc) || cc.arrayInitializer() != null || cc.anonymousClass() != null
            || cc.parameterizedType().arrays() != 1) {
            return null;
        }
        List<Expression> dimensions = cc.parameterExpressions().stream().filter(x -> !x.isEmpty()).toList();
        ParameterizedType element = cc.parameterizedType().componentType();
        return dimensions.size() == 1 && unwrap(dimensions.getFirst()) instanceof IntConstant ic && ic.constant() == 0
               && KotlinTypeName.primitiveArray(element) == null && element.typeInfo() != null ? element : null;
    }

    /** An array of references whose elements the declaration says are non-null: arrayOfNulls would make them X?. */
    private static boolean nonNullElements(ParameterizedType array) {
        ParameterizedType component = array.componentType();
        return component != null && KotlinTypeName.primitiveArray(component) == null
               && !KotlinNullability.isNullable(component) && component.wildcard() == null && !component.isTypeParameter()
               && (component.typeInfo() != null || component.arrays() > 0);
    }

    /** The type Kotlin sees for {@code e}, where the printer knows it (a local typed from its initializer is not raw). */
    private static ParameterizedType rawValueType(Expression e) {
        ParameterizedType kotlin = KotlinNullability.kotlinType(e);
        if (kotlin != null && kotlin.isTypeParameter() && kotlin.arrays() == 0 && unwrap(e) instanceof MethodCall mc
            && mc.methodInfo().typeParameters().contains(kotlin.typeParameter())) {
            // CODEC.fromJson(json, Map.class): the callee's own T is what Java infers, a raw Map here
            return e.parameterizedType();
        }
        if (unwrap(e) instanceof VariableExpression ve && ve.variable() instanceof This t && !t.writeSuper()
            && t.typeInfo() != null && (kotlin != null ? kotlin : e.parameterizedType()).parameters().isEmpty()) {
            // guava's HashBiMap: new BiIterator<K, V, K>(HashBiMap.this) in an inner class. The enclosing instance is
            // a HashBiMap<K, V>, never raw
            return t.typeInfo().asParameterizedType();
        }
        return kotlin != null ? kotlin : e.parameterizedType();
    }

    /**
     * {@code type} as Kotlin writes it, each type variable the code cannot name replaced by its bound's erasure, or
     * {@code Any}: {@code MutableList<E>} of a callee's E is {@code MutableList<Any>}.
     */
    private static String outOfScopeErased(ParameterizedType type, Qualification q) {
        String printed = KotlinTypeName.of(type, q);
        Map<String, String> replacements = new LinkedHashMap<>();
        collectOutOfScope(type, replacements, q);
        for (Map.Entry<String, String> r : replacements.entrySet()) {
            printed = printed.replaceAll("(?<![\\w.])" + Pattern.quote(r.getKey()) + "(?![\\w])",
                    Matcher.quoteReplacement(r.getValue()));
        }
        return printed;
    }

    private static void collectOutOfScope(ParameterizedType type, Map<String, String> replacements,
                                          Qualification q) {
        if (type == null) return;
        TypeParameter tp = type.typeParameter();
        if (tp != null && !KotlinContext.typeParameterInScope(tp)) {
            ParameterizedType bound = tp.typeBounds().stream().filter(b -> !b.isJavaLangObject()).findFirst().orElse(null);
            String erased = bound == null || bound.typeInfo() == null ? "Any"
                    : KotlinTypeName.name(bound.typeInfo(), q) + KotlinTypeName.starProjections(bound.typeInfo());
            replacements.putIfAbsent(KotlinNames.name(tp.simpleName()), erased);
        }
        type.parameters().forEach(p -> collectOutOfScope(p, replacements, q));
    }

    /** {@code type} mentions a type variable the code being printed cannot name: a callee's own. */
    static boolean mentionsOutOfScope(ParameterizedType type) {
        if (type == null) return false;
        if (type.typeParameter() != null && !KotlinContext.typeParameterInScope(type.typeParameter())) return true;
        return type.parameters().stream().anyMatch(KotlinExpressionPrinter::mentionsOutOfScope);
    }

    /**
     * {@code type} with each {@code ? super X} argument as {@code Any?}: guava's TypeToken, {@code
     * bound.getSupertype((Class) supertype)} on a {@code TypeToken<? super T>}, whose parameter Kotlin types
     * {@code Class<in Captured(in T)>}. A {@code Class<Any?>} is every {@code Class<in X>}; the raw cast checks nothing.
     */
    private static ParameterizedType superWildcardsAsAny(ParameterizedType type) {
        if (type.typeInfo() == null || type.parameters().stream().noneMatch(p -> p != null && p.wildcard() != null
                                                                                 && p.wildcard().isSuper())) {
            return type;
        }
        ParameterizedType object = type.typeInfo().parentClass();
        while (object != null && !object.isJavaLangObject()) object = object.typeInfo().parentClass();
        if (object == null) return type;
        ParameterizedType any = object.withNullable(NullableState.NULLABLE);
        return type.withParameters(type.parameters().stream()
                .map(p -> p != null && p.wildcard() != null && p.wildcard().isSuper() ? any : p).toList());
    }

    /** {@code raw} is {@code typed} without its type arguments: the same type, the same arrays, no arguments written. */
    static boolean rawOf(ParameterizedType raw, ParameterizedType typed) {
        if (raw == null || typed == null || raw.arrays() != typed.arrays() || raw.typeInfo() == null
            || raw.typeInfo() != typed.typeInfo() || raw.typeInfo().typeParameters().isEmpty()) {
            return false;
        }
        // Class<?> is not raw, and Class.forName's Class<*> is nothing to adopt
        return raw.parameters().isEmpty() && !typed.parameters().isEmpty()
               && typed.parameters().stream().noneMatch(p -> p.wildcard() != null || p.isTypeParameter() && p.typeParameter() == null);
    }

    /**
     * A raw value into a parameterization of its own type or of a supertype, nacos's {@code return
     * Collections.EMPTY_LIST} from a {@code Collection<String>} or a {@code List<? extends Instance>}: Java's unchecked
     * conversion. Not into a star projection, which takes it as it is.
     */
    private static boolean rawInto(ParameterizedType raw, ParameterizedType typed) {
        if (!KotlinContext.translatingJava() || raw == null || typed == null || raw.arrays() > 0 || typed.arrays() > 0
            || raw.typeInfo() == null || typed.typeInfo() == null || raw.typeInfo().typeParameters().isEmpty()
            || !raw.parameters().isEmpty() || typed.parameters().isEmpty()
            || typed.parameters().stream().allMatch(ParameterizedType::isUnboundWildcard)
            || typed.parameters().stream().anyMatch(p -> p.isTypeParameter() && p.typeParameter() == null)) {
            return false;
        }
        return raw.typeInfo() == typed.typeInfo() || isSubtype(raw.typeInfo(), typed.typeInfo(), new HashSet<>());
    }

    /** A cast to a raw type, into a parameterization of it: unlike a creation, a cast may write a wildcard. */
    private static boolean rawCastTo(ParameterizedType raw, ParameterizedType typed) {
        return raw.typeInfo() != null && raw.typeInfo() == typed.typeInfo() && raw.arrays() == typed.arrays()
               && !raw.typeInfo().typeParameters().isEmpty() && raw.parameters().isEmpty()
               && typed.parameters().size() == raw.typeInfo().typeParameters().size()
               && typed.parameters().stream().noneMatch(p -> p.isTypeParameter() && p.typeParameter() == null);
    }

    private static int rank(Primitive p) {
        return switch (p) {
            case BYTE -> 1;
            case SHORT, CHAR -> 2;
            case INT -> 3;
            case LONG -> 4;
            case FLOAT -> 5;
            case DOUBLE -> 6;
            case BOOLEAN -> 0;
        };
    }

    private static OutputBuilder methodReference(MethodReference mr, Qualification q) {
        Expression scope = mr.scope();
        if (mr.methodInfo().isConstructor()) {
            ParameterizedType type = scope.parameterizedType();
            if (KotlinContext.translatingJava() && type.arrays() > 0) {
                // jenkins's ComputerSet: stream.toArray(Computer[]::new); Kotlin has no array constructor reference.
                // An IntFunction making the array, whose elements Java leaves null
                ParameterizedType component = type.componentType();
                String primitive = KotlinTypeName.primitiveArray(component);
                if (primitive != null) return text("{ " + primitive + "(it) }");
                String element = KotlinTypeName.of(component.withNullable(NullableState.NONNULL), q);
                return text("{ arrayOfNulls<" + element + ">(it) as Array<" + element + "> }");
            }
            String name = type.arrays() > 0 ? KotlinTypeName.of(type, q) : KotlinTypeName.name(type.typeInfo(), q);
            if (type.arrays() == 0 && name.contains(".") && mr.methodInfo().parameters().size() <= 2) {
                // ::java.util.ArrayList is no reference Kotlin can parse
                return text(switch (mr.methodInfo().parameters().size()) {
                    case 0 -> "{ " + name + "() }";
                    case 1 -> "{ " + name + "(it) }";
                    default -> "{ a, b -> " + name + "(a, b) }";
                });
            }
            return text("::" + name);
        }
        String member = mappedMember(mr);
        if (member != null) return text("{ it" + member + " }");
        MethodInfo m = mr.methodInfo();
        if (scope instanceof TypeExpression te && m.isStatic() && (!m.isVarargs() || m.parameters().size() == 1)
            && KotlinTypeName.isMapped(te.parameterizedType().typeInfo().fullyQualifiedName()) && m.parameters().size() <= 2) {
            // java.util.List::of: Kotlin wants the mapped type's arguments (List<E>) and has no static to refer to;
            // List.of(E...) takes the array it is handed
            String call = KotlinTypeName.staticOwner(te.parameterizedType().typeInfo(), q) + "." + KotlinNames.name(m.name());
            return text(switch (m.parameters().size()) {
                case 0 -> "{ " + call + "() }";
                case 1 -> "{ " + call + (m.isVarargs() ? "(*it) }" : "(it) }");
                default -> "{ a, b -> " + call + "(a, b) }";
            });
        }
        if (scope instanceof TypeExpression && !m.isStatic() && m.parameters().isEmpty()
            && m.typeInfo().fields().stream().anyMatch(f -> f.name().equals(m.name()))) {
            // Failure::retry where Failure has a field retry too: Kotlin finds the property and the function
            return text("{ it." + KotlinNames.name(m.name()) + "() }");
        }
        OutputBuilder b = new OutputBuilderImpl();
        if (scope instanceof TypeExpression te) {
            TypeInfo owner = te.parameterizedType().typeInfo();
            String name = mr.methodInfo().isStatic() ? KotlinTypeName.staticOwner(owner, q) : KotlinTypeName.name(owner, q);
            if (KotlinContext.translatingJava() && !owner.typeParameters().isEmpty()
                && (KotlinNullability.translated(owner) || !m.isStatic())) {
                // Acc::create, Acc::add on a generic class of ours: Kotlin wants the class's type arguments, and finds
                // a static in the companion. A library class's too: nacos's collect(ArrayList::new, ArrayList::add,
                // ArrayList::addAll), ArrayList<String>::add
                ParameterizedType receiver = m.isStatic() ? null : referenceReceiver(mr, owner);
                if (m.isStatic()) name += ".Companion";
                else if (receiver != null) name = KotlinTypeName.of(receiver
                        .withNullable(NullableState.NONNULL), q);
            }
            b.add(new TextImpl(name));
        } else {
            // jenkins's ProcessTree: parse(m, size, envVars::addLine) on a nullable cached field. Kotlin binds no
            // reference to a nullable receiver; Java's throws on null where it is created, as `!!` does
            b.add(KotlinNullability.asserted(scope, KotlinPrintCode.ASSERT_AT_DEREFERENCE, q));
        }
        return b.add(new TextImpl("::" + KotlinNames.name(mr.methodInfo().name())));
    }

    /**
     * The receiver of an unbound reference {@code Acc::add}: the first parameter of the functional type's single
     * abstract method ({@code BiConsumer<Acc<Object>, Object>} takes an {@code Acc<Object>}), when it is the owner
     * with its type arguments. Where the single abstract method is not known (a library interface not inspected),
     * or one inherited and not seen through ({@code BinaryOperator}'s {@code apply} is {@code BiFunction}'s), the
     * functional type's one distinct type argument of the owner. Null otherwise.
     */
    private static ParameterizedType referenceReceiver(MethodReference mr, TypeInfo owner) {
        ParameterizedType functional = mr.parameterizedType();
        if (functional == null) return null;
        List<ParameterizedType> types = KotlinNullability.samParameterTypes(functional);
        if (!types.isEmpty() && typedOwner(types.getFirst(), owner)) return types.getFirst();
        List<ParameterizedType> candidates = functional.parameters().stream()
                .filter(p -> typedOwner(p, owner)).distinct().toList();
        return candidates.size() == 1 ? candidates.getFirst() : null;
    }

    private static boolean typedOwner(ParameterizedType type, TypeInfo owner) {
        return type != null && type.typeInfo() == owner && type.arrays() == 0 && type.wildcard() == null
               && type.parameters().size() == owner.typeParameters().size()
               && type.parameters().stream().allMatch(p -> p.wildcard() == null);
    }

    private static boolean optionalFactory(MethodCall mc) {
        MethodInfo m = mc.methodInfo();
        return m != null && m.isStatic() && "java.util.Optional".equals(m.typeInfo().fullyQualifiedName())
               && Set.of("of", "ofNullable", "empty").contains(m.name());
    }

    /** The receiver's element type (E of its Collection<E>) is a type variable. */
    private static boolean typeVariableElement(Expression object, TypeInfo collection) {
        ParameterizedType element = lookedUp(object.parameterizedType(), collection, 0);
        return element != null && element.typeParameter() != null && element.arrays() == 0;
    }

    /** The toArray call {@link #widened} prints into an array whose elements are nullable, with that element type. */
    private static final ThreadLocal<Map.Entry<MethodCall, ParameterizedType>> TO_ARRAY_TARGET = new ThreadLocal<>();

    private static ParameterizedType expectedElement(MethodCall mc) {
        Map.Entry<MethodCall, ParameterizedType> t = TO_ARRAY_TARGET.get();
        return t != null && t.getKey() == mc ? t.getValue() : null;
    }

    private static boolean toArray(MethodInfo m) {
        // not a stream's: IntStream.toArray() is an IntArray already, Stream.toArray() an Array<Any?>
        return m != null && "toArray".equals(m.name()) && m.parameters().isEmpty()
               && m.typeInfo().fullyQualifiedName().startsWith("java.util.")
               && !m.typeInfo().fullyQualifiedName().startsWith("java.util.stream.");
    }

    /** The receiver's Kotlin element type admits null: a {@code Collection<out Number?>}, a {@code List<E?>}. */
    private static boolean nullableElements(Expression receiver) {
        ParameterizedType type = KotlinNullability.kotlinType(receiver);
        // a raw Collection, nacos's StringUtils.join(Collection, String): Kotlin's Collection<*>, of Any? elements
        if (type != null && rawGeneric(type)) return true;
        if (type == null || type.parameters().size() != 1) return false;
        ParameterizedType element = type.parameters().getFirst();
        return KotlinNullability.isNullable(element);
    }

    private static boolean toArrayOf(MethodInfo m) {
        return m != null && "toArray".equals(m.name()) && m.parameters().size() == 1
               && m.parameters().getFirst().parameterizedType().arrays() == 1
               && m.typeInfo().fullyQualifiedName().startsWith("java.util.");
    }

    /**
     * The parameter type an argument is cast to where Java converts it unchecked; null where it goes in as it is.
     * <ul>
     * <li>On a raw receiver, which the call casts to its erasure: a generic call's result, typed by its own arguments.
     * nacos's {@code protocol.addRequestProcessors(Collections.singletonList(this))} on a raw CPProtocol: Kotlin's
     * {@code List<DistributedDatabaseOperateImpl>} is no {@code MutableCollection<RequestProcessor4CP>}.</li>
     * <li>A raw value, or one with {@code ?} arguments, into a parameter that types them: nacos's
     * {@code responseMap.putAll(result.getData())} of a raw Map into a {@code Map<String, Object>}, and
     * {@code putAll} of a {@code Map<String, ?>}, whose {@code *} is no {@code Any}.</li>
     * </ul>
     */
    private static ParameterizedType uncheckedArgument(MethodCall call, int i, Expression arg, ParameterizedType declared) {
        if (!KotlinContext.translatingJava() || unwrap(arg) instanceof ConstructorCall || unwrap(arg) instanceof NullConstant
            || unwrap(arg) instanceof Lambda || unwrap(arg) instanceof MethodReference) {
            return null;
        }
        MethodInfo method = call.methodInfo();
        if (call.object() != null && rawReceiver(call.object(), method) && i < method.parameters().size()) {
            // guava's TypeToken: componentType.getSupertype(supertype.getComponentType()) on a raw TypeToken, cast to
            // TypeToken<Any?>, whose Class<in Any?> parameter no Class<*> is. Java's raw call takes a raw Class
            ParameterizedType p = method.parameters().get(i).parameterizedType();
            ParameterizedType anyInSuper = superWildcardsAsAny(p);
            if (anyInSuper != p && !CstQueries.mentionsAny(anyInSuper, method.typeInfo().typeParameters())) return anyInSuper;
        }
        if (call.object() != null && rawReceiver(call.object(), method) && unwrap(arg) instanceof MethodCall argCall
            && argCall.methodInfo() != null && !argCall.methodInfo().typeParameters().isEmpty()
            && argCall.typeArguments().isEmpty()) {
            ParameterizedType raw = call.object().parameterizedType();
            List<ParameterizedType> bounds = new ArrayList<>();
            for (TypeParameter tp : raw.typeInfo().typeParameters()) {
                ParameterizedType bound = tp.typeBounds().stream().filter(b -> !b.isJavaLangObject()).findFirst().orElse(null);
                if (bound == null || bound.typeInfo() == null) return null;
                bounds.add(bound.typeInfo().asSimpleParameterizedType());
            }
            ParameterizedType seen = KotlinNullability.seenThrough(method.parameters().get(i).parameterizedType(),
                    method.typeInfo(), raw.withParameters(bounds));
            return seen == null || seen.typeInfo() == null || seen.arrays() > 0
                   || CstQueries.mentionsAny(seen, raw.typeInfo().typeParameters())
                   || CstQueries.mentionsAny(seen, method.typeInfo().typeParameters()) ? null : seen;
        }
        ParameterizedType java = arg.parameterizedType();
        if (declared == null || java == null || java.typeInfo() == null || declared.typeInfo() == null
            || java.arrays() > 0 || declared.arrays() > 0 || declared.parameters().isEmpty()
            || java.typeInfo().typeParameters().isEmpty()
            || declared.parameters().stream().anyMatch(p -> p.isUnboundWildcard() || p.isTypeParameter())) {
            return null;
        }
        if (java.parameters().isEmpty()) return rawInto(java, declared) ? declared : null;
        return java.typeInfo() == declared.typeInfo() && java.parameters().stream().anyMatch(ParameterizedType::isUnboundWildcard)
               ? declared : null;
    }

    /**
     * What a Supplier argument supplies, called in place: {@code LocalDate::now} as {@code LocalDate.now()},
     * {@code Foo::new} as {@code Foo()}, {@code () -> x} as {@code x}; any other Supplier as {@code s.get()}.
     */
    private static OutputBuilder supplied(Expression supplier, Qualification q) {
        Expression s = unwrap(supplier);
        if (s instanceof MethodReference mr && mr.methodInfo() != null && mr.methodInfo().parameters().isEmpty()) {
            MethodInfo m = mr.methodInfo();
            if (m.isConstructor()) {
                return new OutputBuilderImpl().add(new TextImpl(KotlinTypeName.name(mr.scope().parameterizedType().typeInfo(), q)))
                        .add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
            }
            if (m.isStatic() || !(unwrap(mr.scope()) instanceof TypeExpression)) {
                OutputBuilder owner = unwrap(mr.scope()) instanceof TypeExpression te
                        ? new OutputBuilderImpl().add(new TextImpl(KotlinTypeName.staticOwner(te.parameterizedType().typeInfo(), q)))
                        : receiver(mr.scope(), q);
                return owner.add(SymbolEnum.DOT).add(new TextImpl(KotlinNames.name(m.name())))
                        .add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
            }
        }
        if (s instanceof Lambda l && l.parameters().isEmpty() && !hasComments(l.methodBody())) {
            Expression value = CstQueries.returnedValue(CstQueries.own(l.methodBody().statements()));
            if (value != null) return operand(PrecedenceEnum.ASSIGNMENT, value, q);
        }
        return receiver(supplier, q).add(SymbolEnum.DOT).add(new TextImpl("get")).add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
    }

    /** A body with comments, of its own or of a statement: not folded into a bare value, where they would go (#181). */
    private static boolean hasComments(Block body) {
        return !body.comments().isEmpty() || !body.trailingComments().isEmpty()
               || body.statements().stream().anyMatch(st -> !st.comments().isEmpty());
    }

    /** A raw Comparable, or a type variable whose bound is one. */
    private static boolean rawComparableReceiver(ParameterizedType type) {
        if (type == null || type.arrays() != 0) return false;
        if (rawComparable(type)) return true;
        return type.typeParameter() != null && type.typeParameter().typeBounds().stream().anyMatch(b -> rawComparable(b));
    }

    private static boolean rawComparable(ParameterizedType type) {
        return type.typeInfo() != null && "java.lang.Comparable".equals(type.typeInfo().fullyQualifiedName())
               && type.parameters().isEmpty() && type.arrays() == 0;
    }

    /**
     * {@code Map.Entry::getValue}: Kotlin has a property {@code value} and no function to refer to, so the reference
     * becomes the lambda {@code { it.value }}. So does a reference through a raw type, {@code Collection::stream},
     * where {@code MutableCollection<*>::stream} would lose the element type. The member's text after {@code it}, or
     * null when the reference stays one.
     */
    private static String mappedMember(MethodReference mr) {
        MethodInfo m = mr.methodInfo();
        if (!(mr.scope() instanceof TypeExpression te) || m.isStatic() || !m.parameters().isEmpty()) return null;
        if (KotlinMappedMembers.isUnboxing(m)) return "";
        String property = KotlinMappedMembers.property(m);
        if (property != null) return "." + property;
        String function = KotlinMappedMembers.function(m);
        if (function == null) function = KotlinMappedMembers.renamed(m);
        if (function != null) return "." + function + "()";
        ParameterizedType type = te.parameterizedType();
        boolean raw = type.typeInfo() != null && type.parameters().isEmpty() && !type.typeInfo().typeParameters().isEmpty();
        return raw && KotlinContext.translatingJava() ? "." + KotlinNames.name(m.name()) + "()" : null;
    }

    /**
     * {@code Foo(a)} for {@code new Foo(a)}; {@code outer.Inner()} for {@code outer.new Inner()}; an anonymous class
     * becomes an object expression; arrays become their Kotlin factory calls.
     */
    private static OutputBuilder constructorCall(ConstructorCall cc, ParameterizedType type, Qualification q) {
        if (cc.anonymousClass() != null) return anonymousClass(cc, q);
        if (type.arrays() > 0) {
            if (cc.arrayInitializer() != null) return arrayInitializer(cc.arrayInitializer(), type, q);
            List<Expression> dimensions = cc.parameterExpressions().stream().filter(x -> !x.isEmpty()).toList();
            return arrayCreation(type, dimensions, 0, q);
        }
        OutputBuilder b = new OutputBuilderImpl();
        if (cc.object() != null) b.add(receiver(cc.object(), q)).add(SymbolEnum.DOT);
        // new ImmediateFuture<@Nullable Object>(null): the type-use annotation makes the argument an Any?
        ParameterizedType declared = KotlinContext.translatingJava() ? KotlinTypePrinter.declaredArguments(type) : type;
        String constructed = KotlinTypeName.constructed(declared, q);
        if (rawConstruction(cc, type)) {
            // nacos's Map count = new HashMap(coll.size()), into a raw MutableMap<*, *> that fixes no K and V: Java's
            // raw construction is its erasure, HashMap<Any?, Any?>
            String erased = KotlinTypeName.erased(type, q);
            if (erased != null) constructed = erased;
        }
        if (type.typeInfo() != null && KotlinTypePrinter.inner(type.typeInfo())) {
            constructed = simpleInner(constructed, type.typeInfo());
        }
        int charsetName = charsetNameAt(cc.constructor());
        if (charsetName >= 0) {
            // new String(bytes, encoding) with a charset's name: Kotlin's String(ByteArray, Charset) (nacos's ByteUtils)
            OutputBuilder call = b.add(new TextImpl(constructed)).add(SymbolEnum.LEFT_PARENTHESIS);
            for (int i = 0; i < cc.parameterExpressions().size(); i++) {
                if (i > 0) call.add(SymbolEnum.COMMA);
                call.add(i == charsetName ? charsetOf(cc.parameterExpressions().get(i), q)
                        : print(cc.parameterExpressions().get(i), q));
            }
            return call.add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        ParameterizedType outer = CONSTRUCTED.get();
        CONSTRUCTED.set(declared);
        try {
            return b.add(new TextImpl(constructed)).add(arguments(cc.parameterExpressions(), cc.constructor(), q));
        } finally {
            CONSTRUCTED.set(outer);
        }
    }

    /** The type a constructor call being printed constructs, its type arguments as declared; for its arguments. */
    private static final ThreadLocal<ParameterizedType> CONSTRUCTED = new ThreadLocal<>();

    /**
     * A constructor's parameter typed by its class's type variable, as the call's own type argument instantiates it:
     * guava's static {@code ImmediateFuture.NULL = new ImmediateFuture<@Nullable Object>(null)} passes null into an
     * Any?, where the class's V is out of scope (a {@code null as V} would not resolve).
     */
    private static ParameterizedType constructedArgument(MethodInfo constructor,
                                                         ParameterizedType declared, ParameterizedType constructed) {
        if (constructed == null || declared == null || !declared.isTypeParameter() || declared.arrays() > 0
            || declared.wildcard() != null || constructed.typeInfo() != constructor.typeInfo()) return declared;
        int index = constructor.typeInfo().typeParameters().indexOf(declared.typeParameter());
        if (index < 0 || index >= constructed.parameters().size()) return declared;
        ParameterizedType argument = constructed.parameters().get(index);
        return argument.wildcard() != null || argument.arrays() > 0 || argument.isTypeParameter()
               || argument.typeInfo() == null ? declared : argument;
    }

    /**
     * {@code new Values()} of an inner class, the outer instance implicit (this, or an enclosing this): by its simple
     * name, which Kotlin resolves with that receiver, in the outer class, its subclasses and their inner classes.
     * {@code AbstractMultimap.Values()} is the static-style access an inner class does not allow (guava's multimaps).
     * With the outer instance written, {@code g.new In()}, also by its simple name: {@code g.In()}, as Java's
     * {@code g.new In()} names it relative to g's type; {@code g.a.Top.G.In()} does not resolve. The outer classes'
     * type arguments go too ({@code AbstractMapBasedMultimap<K, V>.WrappedCollection<…>} keeps only its last segment):
     * the receiver fixes them.
     */
    private static String simpleInner(String constructed, TypeInfo inner) {
        String simple = KotlinTypePrinter.simpleName(inner);
        int depth = 0;
        int lastDot = -1;
        for (int i = 0; i < constructed.length(); i++) {
            char c = constructed.charAt(i);
            if (c == '<') depth++;
            else if (c == '>') depth--;
            else if (c == '.' && depth == 0) lastDot = i;
        }
        if (lastDot < 0) return constructed;
        String last = constructed.substring(lastDot + 1);
        return last.equals(simple) || last.startsWith(simple + "<") ? last : constructed;
    }

    /** {@code new TypeReference<>() {}} into a {@code TypeReference<…>}: a diamond, no members, the target's class. */
    private static boolean typeToken(ConstructorCall cc, ParameterizedType target) {
        TypeInfo anonymous = cc.anonymousClass();
        if (anonymous == null || cc.diamond() == null || !cc.diamond().isYes() || target.arrays() > 0
            || target.parameters().isEmpty() || !anonymous.fields().isEmpty()
            || anonymous.methods().stream().anyMatch(m -> !m.isSynthetic())) {
            return false;
        }
        ParameterizedType supertype = supertypeOf(anonymous);
        return supertype != null && supertype.typeInfo() == target.typeInfo() && sameUpToStates(supertype, target);
    }

    private static ParameterizedType supertypeOf(TypeInfo anonymous) {
        ParameterizedType parent = anonymous.parentClass();
        if (parent != null && !parent.isJavaLangObject()) return parent;
        return anonymous.interfacesImplemented().isEmpty() ? null : anonymous.interfacesImplemented().getFirst();
    }

    private static OutputBuilder anonymousClass(ConstructorCall cc, Qualification q) {
        return anonymousClass(cc, null, q);
    }

    /** {@code supertype}: the class or interface to write, null for the anonymous class's own. */
    private static OutputBuilder anonymousSuperArguments(ConstructorCall cc, ParameterizedType parent, Qualification q) {
        boolean outer = IN_ANONYMOUS_SUPER_ARGUMENTS.get();
        IN_ANONYMOUS_SUPER_ARGUMENTS.set(true);
        try {
            return arguments(cc.parameterExpressions(), superConstructor(cc, parent), q);
        } finally {
            IN_ANONYMOUS_SUPER_ARGUMENTS.set(outer);
        }
    }

    /** The superclass constructor an anonymous class's arguments go to: the only one taking that many, else none. */
    private static MethodInfo superConstructor(ConstructorCall cc, ParameterizedType parent) {
        if (cc.callsConstructorOfCreatedType() || parent.typeInfo() == null) return cc.constructor();
        int n = cc.parameterExpressions().size();
        List<MethodInfo> candidates = parent.typeInfo().constructors().stream()
                .filter(c -> c.parameters().size() == n && c.parameters().stream().noneMatch(p -> p.isVarArgs()))
                .toList();
        return candidates.size() == 1 ? candidates.getFirst() : null;
    }

    private static OutputBuilder anonymousClass(ConstructorCall cc, ParameterizedType supertype, Qualification q) {
        TypeInfo anonymous = cc.anonymousClass();
        if (supertype == null) supertype = ANONYMOUS_SUPERTYPE.get().get(cc);
        OutputBuilder b = new OutputBuilderImpl().add(KotlinKeyword.OBJECT).add(SpaceEnum.ONE)
                .add(SymbolEnum.COLON).add(SpaceEnum.ONE);
        ParameterizedType parent = anonymous.parentClass();
        // new ListMultimapBuilder<K0, @Nullable Object>() {…}: the type arguments' type-use annotations, as a named
        // class's header writes them (maddi#144 kept them on the anonymous class's supertype)
        // nacos's DumpService: new Subscriber() {…}, a raw supertype, which a named class's header erases too
        if (parent != null && !parent.isJavaLangObject()) {
            String raw = KotlinTypePrinter.rawSupertype(parent, q);
            b.add(new TextImpl(raw != null ? raw : KotlinTypeName.of(supertype != null ? supertype
                            : KotlinTypePrinter.declaredArguments(parent), q)))
                    // guava's ImmutableSortedSet: AbstractSpliterator<E>(size(), …) widens the int to the superclass
                    // constructor's long, as a named class's constructor call does
                    .add(anonymousSuperArguments(cc, parent, q));
        } else if (!anonymous.interfacesImplemented().isEmpty()) {
            ParameterizedType implemented = anonymous.interfacesImplemented().getFirst();
            String raw = KotlinTypePrinter.rawSupertype(implemented, q);
            b.add(new TextImpl(raw != null ? raw : KotlinTypeName.of(supertype != null ? supertype
                    : KotlinTypePrinter.declaredArguments(implemented), q)));
        } else {
            b.add(new TextImpl("Any")).add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
        }
        CompilationUnitPrinterImpl.ImportDataImpl importData = new CompilationUnitPrinterImpl.ImportDataImpl(List.of(), q, q);
        // its methods' returns are their own, also inside a lambda: no return@lambda (guava's Optional, Splitter)
        KotlinContext.push(new KotlinContext.Frame(KotlinContext.Kind.METHOD, null));
        OutputBuilder body;
        try {
            body = new KotlinTypePrinter(anonymous, true).print(importData, false);
        } finally {
            KotlinContext.pop();
        }
        if (body.isEmpty()) return b.add(SpaceEnum.ONE).add(SymbolEnum.LEFT_BRACE).add(SymbolEnum.RIGHT_BRACE);
        return b.add(body);
    }

    /**
     * {@code IntArray(n)}, {@code arrayOfNulls<String>(n)}, {@code Array(n) { IntArray(m) }} -- one level per
     * dimension given, the rest left null as in Java.
     */
    private static OutputBuilder arrayCreation(ParameterizedType type, List<Expression> dimensions, int level,
                                               Qualification q) {
        ParameterizedType element = type.componentType();
        OutputBuilder size = print(dimensions.get(level), q);
        String primitive = KotlinTypeName.primitiveArray(element);
        if (primitive != null) {
            return new OutputBuilderImpl().add(new TextImpl(primitive)).add(SymbolEnum.LEFT_PARENTHESIS).add(size)
                    .add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        if (element.arrays() > 0 && dimensions.size() > level + 1) {
            return new OutputBuilderImpl().add(new TextImpl("Array")).add(SymbolEnum.LEFT_PARENTHESIS).add(size)
                    .add(SymbolEnum.RIGHT_PARENTHESIS).add(SpaceEnum.ONE).add(SymbolEnum.LEFT_BRACE)
                    .add(SpaceEnum.ONE).add(arrayCreation(element, dimensions, level + 1, q))
                    .add(SpaceEnum.ONE).add(KotlinSymbols.LAMBDA_CLOSE);
        }
        return new OutputBuilderImpl().add(new TextImpl("arrayOfNulls<" + KotlinTypeName.of(element, q) + ">"))
                .add(SymbolEnum.LEFT_PARENTHESIS).add(size).add(SymbolEnum.RIGHT_PARENTHESIS);
    }

    /** A raw use of a generic type, {@code BiJoiner} of {@code new BiJoiner[0]}. */
    private static boolean rawComponent(ParameterizedType component) {
        return component != null && component.arrays() == 0 && component.typeInfo() != null
               && !component.typeInfo().typeParameters().isEmpty() && component.parameters().isEmpty();
    }

    /** {@code intArrayOf(1, 2)}, {@code arrayOf<String>("a")}; nested initializers recurse with the element type. */
    private static OutputBuilder arrayInitializer(ArrayInitializer ai, ParameterizedType type, Qualification q) {
        // the element type with its own nullability: arrayOf<IntArray?>(null, intArrayOf(1))
        ParameterizedType element = type != null && type.arrays() > 0 ? type.componentType() : null;
        String primitive = element == null ? null : KotlinTypeName.primitiveArray(element);
        String factory;
        if (primitive != null) {
            factory = Character.toLowerCase(primitive.charAt(0)) + primitive.substring(1, primitive.length() - 5)
                      + "ArrayOf";
        } else {
            factory = element == null ? "arrayOf" : "arrayOf<" + KotlinTypeName.of(element, q) + ">";
        }
        OutputBuilder args = ai.expressions().isEmpty()
                ? new OutputBuilderImpl().add(SymbolEnum.OPEN_CLOSE_PARENTHESIS)
                : ai.expressions().stream()
                .map(x -> x instanceof ArrayInitializer nested ? arrayInitializer(nested, element, q)
                        // an element into a non-null element type is asserted, as a write a[i] = x is; and widened
                        // to it, as Java does implicitly: double[] d = {1, 2} is doubleArrayOf(1.0, 2.0)
                        : KotlinNullability.toTarget(x, element, true,
                                element == null ? print(x, q) : widened(x, element, q), q))
                .collect(OutputBuilderImpl.joining(SymbolEnum.COMMA, SymbolEnum.LEFT_PARENTHESIS,
                        SymbolEnum.RIGHT_PARENTHESIS, GuideImpl.defaultGuideGenerator()));
        return new OutputBuilderImpl().add(new TextImpl(factory)).add(args);
    }

    private static String classLiteral(ParameterizedType type, Qualification q) {
        if (type.arrays() == 0 && type.typeInfo() != null && type.isPrimitiveExcludingVoid()) {
            return KotlinTypeName.of(type, q) + "::class.javaPrimitiveType!!";
        }
        if (type.isVoid()) return "Void.TYPE";
        if (type.arrays() > 0) {
            // nacos's ClassUtils: Class[].class. A class literal takes no generic element, Array<Class<*>>::class;
            // the class of an empty such array is Java's
            ParameterizedType component = type.componentType();
            if (KotlinContext.translatingJava() && KotlinTypeName.primitiveArray(component) == null
                && KotlinTypeName.of(component, q).contains("<")) {
                return "arrayOfNulls<" + KotlinTypeName.of(component, q) + ">(0).javaClass";
            }
            return KotlinTypeName.of(type, q) + "::class.java";
        }
        if (type.typeInfo() == null) return "Any::class.java";
        // Integer.class: Kotlin's Int::class.java is int.class, the primitive's
        if (type.typeInfo().isBoxedExcludingVoid()) return KotlinTypeName.name(type.typeInfo(), q) + "::class.javaObjectType";
        return KotlinTypeName.name(type.typeInfo(), q) + "::class.java";
    }

    // ---------------------------------------------------------------- lambdas

    /**
     * {@code { a, b -> body }}. A block body ending in {@code return x} ends in {@code x}; any other {@code return}
     * inside it would return from the enclosing FUNCTION in Kotlin, so the lambda gets the label {@code lambda@}
     * and those returns print as {@code return@lambda} (KotlinStatementPrinter, through {@link KotlinContext}).
     */
    /**
     * {@code e} is of a class without type arguments of its own whose supertype {@code target}'s class fixes them,
     * as the target has them up to states, one of them non-null (Equivalence<Object>) where the target's is nullable.
     */
    private static boolean fixedSupertypeWithNonNullArgument(Expression e, ParameterizedType target) {
        // a constant or a call's result: not a lambda, whose own class implements the interface it is given
        if (!(unwrap(e) instanceof VariableExpression) && !(unwrap(e) instanceof MethodCall)) return false;
        ParameterizedType value = unwrap(e).parameterizedType();
        if (value == null || value.typeInfo() == null || value.typeInfo() == target.typeInfo() || value.arrays() != 0
            || !value.parameters().isEmpty() || !value.typeInfo().typeParameters().isEmpty()) {
            return false;
        }
        ParameterizedType sup;
        try {
            sup = value.concreteSuperType(target.typeInfo().asParameterizedType());
        } catch (RuntimeException | AssertionError ex) {
            return false;
        }
        if (sup == null || sup.parameters().size() != target.parameters().size() || !sameUpToStates(sup, target)) return false;
        for (int i = 0; i < sup.parameters().size(); i++) {
            ParameterizedType fixed = sup.parameters().get(i);
            if (fixed != null && fixed.typeInfo() != null && fixed.wildcard() == null && !KotlinNullability.isNullable(fixed)
                && KotlinNullability.isNullable(target.parameters().get(i))) {
                return true;
            }
        }
        return false;
    }

    /**
     * {@code c.iterator()} of a parameter printed read-only, its own verdict or the mapped member's it overrides
     * ({@code removeAll(elements: Collection<E>)}): Kotlin's Iterator, no MutableIterator.
     */
    private static boolean readOnlyIterator(Expression e) {
        if (!(unwrap(e) instanceof MethodCall mc) || !"iterator".equals(mc.methodInfo().name())
            || !mc.parameterExpressions().isEmpty() || !(unwrap(mc.object()) instanceof VariableExpression ve)
            || !(ve.variable() instanceof ParameterInfo pi)) {
            return false;
        }
        if (KotlinMappedMembers.overriddenCollectionParameter(pi.methodInfo(), pi.index())) {
            ParameterizedType mapped = KotlinMappedMembers.overriddenParameterType(pi.methodInfo(), pi.index());
            return mapped != null && mapped.typeInfo() != null
                   && "java.util.Collection".equals(mapped.typeInfo().fullyQualifiedName());
        }
        return KotlinMethodPrinter.readOnlyParameter(pi);
    }

    /**
     * {@code c.toArray((X[]) …)}: Java's cast names an element type that is not the collection's own, a wildcard
     * ({@code Collection<? extends Entry<? extends E>>} into an {@code Entry<E>[]}).
     */
    private static boolean uncheckedElement(Expression collection, Expression argument) {
        if (!(unwrap(argument) instanceof Cast cast) || cast.parameterizedType().arrays() != 1) return false;
        ParameterizedType type = collection.parameterizedType();
        if (type == null || type.parameters().size() != 1 || type.parameters().getFirst() == null) return false;
        ParameterizedType own = type.parameters().getFirst();
        return own.wildcard() != null && own.typeInfo() != null && hasWildcard(own.withWildcard(null));
    }

    private static boolean hasWildcard(ParameterizedType type) {
        return type.parameters().stream().anyMatch(p -> p != null && (p.wildcard() != null || hasWildcard(p)));
    }

    /**
     * A conditional's branch converted to the target. guava's ImmutableSet.construct: {@code distinct == n ? deduped
     * : Arrays.copyOf(deduped, distinct)} into an Object[]: Kotlin types the library's {@code <T> T[]} result
     * Array<(out) T>!, which the if joins with the other branch to an Array<out Any?>; cast, unchecked, to the
     * target's array.
     */
    private static OutputBuilder arrayBranch(Expression branch, ParameterizedType target, Qualification q) {
        if (KotlinContext.translatingJava() && covariantArray(branch, target)) {
            // the other branch there: the builder's E[] dedupedElements, Java's covariant array into an Object[]
            KotlinContext.message(KotlinPrintCode.UNCHECKED_CAST, branch, KotlinContext.describe(branch));
            return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS)
                    .add(withoutExpectedType(branch, () -> print(branch, q))).add(SpaceEnum.ONE)
                    .add(KotlinKeyword.AS).add(SpaceEnum.ONE).add(new TextImpl(KotlinTypeName.of(
                            target.withNullable(NullableState.NONNULL), q)))
                    .add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        if (target.arrays() == 1 && KotlinTypeName.primitiveArray(target.componentType()) == null
            && !target.componentType().isPrimitiveExcludingVoid()
            && unwrap(branch) instanceof MethodCall mc && mc.methodInfo() != null
            && !KotlinNullability.translated(mc.methodInfo().typeInfo())
            && mc.methodInfo().returnType().arrays() == 1
            && mc.methodInfo().returnType().componentType().typeParameter() != null
            && mc.methodInfo().typeParameters().contains(mc.methodInfo().returnType().componentType().typeParameter())) {
            KotlinContext.message(KotlinPrintCode.UNCHECKED_CAST, branch, KotlinContext.describe(branch));
            return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(print(branch, q)).add(SpaceEnum.ONE)
                    .add(KotlinKeyword.AS).add(SpaceEnum.ONE).add(new TextImpl(KotlinTypeName.of(
                            target.withNullable(NullableState.NONNULL), q)))
                    .add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        return widened(branch, target, q);
    }

    /** A call of a signature-polymorphic method: VarHandle's accessors, MethodHandle's invoke and invokeExact. */
    private static boolean signaturePolymorphic(Expression e) {
        if (!(unwrap(e) instanceof MethodCall mc) || mc.methodInfo() == null) return false;
        String owner = mc.methodInfo().typeInfo().fullyQualifiedName();
        return ("java.lang.invoke.VarHandle".equals(owner) || "java.lang.invoke.MethodHandle".equals(owner))
               && mc.methodInfo().parameters().size() == 1 && mc.methodInfo().parameters().getFirst().isVarArgs();
    }

    /** {@code type} is {@code T[]} of one of {@code method}'s own type parameters. */
    private static boolean ownTypeVariableArray(MethodInfo method, ParameterizedType type) {
        return type != null && type.arrays() == 1 && type.componentType().typeParameter() != null
               && method.typeParameters().contains(type.componentType().typeParameter());
    }

    /** No element type for toTypedArray, or a type variable, which it cannot take: it wants a reified one. */
    private static boolean notReifiable(ParameterizedType element) {
        return element == null || element.typeParameter() != null && element.arrays() == 0;
    }

    /**
     * The interface a Java lambda implements, as a SAM constructor in front of it: {@code Runnable { … }}, where the
     * lambda is not an argument. Kotlin converts a lambda argument to the parameter's Java interface or
     * {@code fun interface} by itself; anywhere else ({@code val r: Runnable = { … }}) it needs the constructor,
     * which also gives the lambda's parameters their types. Not with type
     * projections, which a constructor call cannot take, and not for a lambda parsed from Kotlin.
     */
    private static String samConstructor(Lambda lambda, Qualification q) {
        if (!KotlinContext.translatingJava()) return null;
        if (lambda.methodInfo().typeInfo().interfacesImplemented().isEmpty()) return null;
        ParameterizedType type = lambda.concreteFunctionalType();
        if (type == null || type.typeInfo() == null || !type.typeInfo().isInterface()
            || type.parameters().stream().anyMatch(p -> p.wildcard() != null)) {
            return null;
        }
        // jenkins's VariableResolver NONE = name -> null: a raw type is star-projected, which Kotlin cannot construct;
        // its erasure, VariableResolver<Any?>, is one of the types the star stands for
        String erased = KotlinTypeName.erased(type, q);
        return erased != null ? erased : KotlinTypeName.of(type, q);
    }

    private static OutputBuilder lambda(Lambda lambda, Qualification q) {
        return lambda(lambda, true, q);
    }

    private static final ThreadLocal<Set<Lambda>> ITERABLE_LAMBDAS =
            ThreadLocal.withInitial(() -> Collections.newSetFromMap(new IdentityHashMap<>()));

    private static OutputBuilder lambda(Lambda lambda, boolean samConstructor, Qualification q) {
        return lambda(lambda, samConstructor ? samConstructor(lambda, q) : null, false, q);
    }

    // the result each enclosing block lambda's returns go into, where the verdicts decide it non-null
    private static final ThreadLocal<Deque<Optional<ParameterizedType>>> LAMBDA_RESULT =
            ThreadLocal.withInitial(ArrayDeque::new);

    /**
     * A value a block lambda returns, into its result: asserted where the verdicts hold the result non-null and Kotlin
     * types the value nullable, as a single-expression lambda's value is.
     */
    static OutputBuilder lambdaReturned(Expression value, Qualification q) {
        Optional<ParameterizedType> decided = LAMBDA_RESULT.get().peek();
        OutputBuilder printed = print(value, q);
        if (decided == null || decided.isEmpty() || unwrap(value) instanceof ConstructorCall cc && inferred(cc)) return printed;
        return KotlinNullability.toTarget(value, decided.get(), true, printed, q);
    }

    private static OutputBuilder lambda(Lambda lambda, String sam, Qualification q) {
        return lambda(lambda, sam, false, q);
    }

    /**
     * As {@link #lambda(Lambda, boolean, Qualification)}, with {@code sam} as its SAM constructor, or none.
     * {@code trailing}: written after the call's parentheses, {@code map { … }}; no line break in front of its brace,
     * which would make it a lambda of its own (#231).
     */
    private static OutputBuilder lambda(Lambda lambda, String sam, boolean trailing, Qualification q) {
        ParameterizedType functional = lambda.concreteFunctionalType();
        if (KotlinContext.translatingJava() && functional != null && functional.typeInfo() != null
            && "java.lang.Iterable".equals(functional.typeInfo().fullyQualifiedName())
            && lambda.methodInfo().returnType() != null && ITERABLE_LAMBDAS.get().add(lambda)) {
            // return () -> new Iterator<B>() {…} into an Iterable<B> (guava's Converter.convertAll,
            // Traverser.breadthFirst): Kotlin's Iterable is no fun interface, it takes no lambda
            try {
                ParameterizedType iterable = functional.parameters().stream().anyMatch(a -> a.wildcard() != null)
                        ? null : functional;
                if (iterable != null) {
                    return new OutputBuilderImpl().add(KotlinKeyword.OBJECT).add(SpaceEnum.ONE).add(SymbolEnum.COLON)
                            .add(SpaceEnum.ONE).add(new TextImpl(KotlinTypeName.of(iterable, q) + " { override fun iterator(): "
                                    + KotlinTypeName.of(lambda.methodInfo().returnType(), q) + " = run "))
                            .add(lambda(lambda, (String) null, false, q)).add(new TextImpl(" }"));
                }
            } finally {
                ITERABLE_LAMBDAS.get().remove(lambda);
            }
        }
        List<ParameterInfo> params = lambda.parameters();
        params.forEach(p -> KotlinContext.declared(p.name()));
        Block body = lambda.methodBody();
        List<Statement> statements = CstQueries.own(body.statements());

        OutputBuilder inner;
        boolean labelled = false;
        boolean implicitIt = false;
        KotlinContext.push(new KotlinContext.Frame(KotlinContext.Kind.LAMBDA, KotlinContext.LAMBDA_LABEL));
        KotlinContext.pushScope(body);
        try {
            // a parameter the body assigns: `var p = p` first, as in a method (a Kotlin lambda parameter is a val)
            List<OutputBuilder> reassigned = KotlinStatementPrinter.reassignedParameters(params, body, q);
            // `x -> { // why \n return y; }` stays a block body, the comment on a line of its own (#181)
            Expression value = reassigned.isEmpty() && (statements.size() != 1
                                                        || !KotlinStatementPrinter.commentedBefore(statements.getFirst()))
                    ? CstQueries.returnedValue(statements) : null;
            implicitIt = value != null && implicitIt(lambda, statements);
            if (implicitIt) KotlinContext.patternVariable(params.getFirst(), () -> text("it"));
            if (value != null) {
                ParameterizedType returnType = lambda.methodInfo().returnType();
                if (unwrap(value) instanceof ConstructorCall cc && inferred(cc)) {
                    inner = inferredConstructorCall(cc, q);
                } else if (primitive(returnType) != null && !(unwrap(value) instanceof Assignment)) {
                    // thenComparingLong { o -> if (c) o.intValue() else Long.MIN_VALUE }: Java widens to the
                    // functional interface's long, branch by branch; Kotlin's branches stay Int and Long
                    inner = widened(value, returnType, q);
                } else {
                    inner = printStatement(value, q);
                }
                // as a method's expression body: into the result the pass decides non-null, a value Kotlin types
                // nullable is asserted. '{ query -> minScore!! }': a public signature's boxed Double is Double? (the
                // Java ABI, KotlinNullability.parameterType), the Function<Query, Double> it goes into is not
                // (langchain4j EmbeddingStoreContentRetriever, maddi-mod#38). Not without a verdict: no decision
                ParameterizedType decided = KotlinNullability.verdicts().returnType(lambda.methodInfo());
                if (decided != null && !KotlinNullability.isNullable(decided)
                    && !(unwrap(value) instanceof ConstructorCall cc && inferred(cc))) {
                    inner = KotlinNullability.toTarget(value, decided, true, inner, q);
                }
                // the comments of the `return` the value was, and those after it (#181)
                inner = KotlinStatementPrinter.commented(statements.getFirst(), inner, q);
                for (OutputBuilder c : KotlinStatementPrinter.trailingComments(body, q)) inner.add(SpaceEnum.ONE).add(c);
            } else {
                labelled = hasInnerReturn(statements);
                // a block's returns go into the same result: jenkins's InstallUtil, return states.get(current)
                ParameterizedType decided = KotlinNullability.verdicts().returnType(lambda.methodInfo());
                LAMBDA_RESULT.get().push(decided != null && !KotlinNullability.isNullable(decided)
                        ? Optional.of(decided) : Optional.empty());
                OutputBuilder lines;
                try {
                    lines = KotlinStatementPrinter.lambdaBody(statements, q);
                } finally {
                    LAMBDA_RESULT.get().pop();
                }
                inner = reassigned.isEmpty() ? lines : Stream.concat(reassigned.stream(),
                        Stream.of(lines)).filter(o -> !o.isEmpty())
                        .collect(OutputBuilderImpl.joining(SpaceEnum.NEWLINE, GuideImpl.generatorForBlock()));
            }
        } finally {
            if (implicitIt) KotlinContext.declared(params.getFirst().name());
            KotlinContext.popScope();
            KotlinContext.pop();
        }
        OutputBuilder b = new OutputBuilderImpl();
        if (sam != null) b.add(new TextImpl(sam)).add(SpaceEnum.ONE);
        if (labelled) {
            if (trailing) b.add(SpaceEnum.ONE_NO_SPLIT_BEFORE);
            b.add(new TextImpl(KotlinContext.LAMBDA_LABEL + "@"));
        }
        b.add(trailing ? KotlinSymbols.TRAILING_LAMBDA_BRACE : SymbolEnum.LEFT_BRACE);
        if (!params.isEmpty() && !implicitIt) {
            boolean typedParameters = TYPED_LAMBDAS.get().contains(lambda);
            b.add(SpaceEnum.ONE).add(params.stream()
                    .map(p -> new OutputBuilderImpl().add(new TextImpl(KotlinNames.name(p.name()) + (typedParameters
                            ? ": " + KotlinTypeName.of(p.parameterizedType(), q) : ""))))
                    .collect(OutputBuilderImpl.joining(SymbolEnum.COMMA))).add(SpaceEnum.ONE).add(SymbolEnum.LAMBDA);
        }
        return b.add(SpaceEnum.ONE).add(inner).add(SpaceEnum.ONE).add(KotlinSymbols.LAMBDA_CLOSE);
    }

    /**
     * A lambda of one parameter whose body is one expression names it {@code it} (#231): not with a typed parameter,
     * nor around another lambda or a class (whose own {@code it}, or a variable of the parameter's name, the body
     * would then mean), nor where the body already has an {@code it} of its own.
     */
    private static boolean implicitIt(Lambda lambda, List<Statement> statements) {
        if (!KotlinContext.translatingJava() || lambda.parameters().size() != 1 || statements.size() != 1
            || TYPED_LAMBDAS.get().contains(lambda)) {
            return false;
        }
        ParameterInfo parameter = lambda.parameters().getFirst();
        if ("it".equals(parameter.name())) return false;
        boolean[] blocked = {false};
        statements.getFirst().visit((Element e) -> {
            if (e instanceof Lambda || e instanceof MethodReference || e instanceof ConstructorCall cc && cc.anonymousClass() != null
                || e instanceof SwitchExpression
                || e instanceof VariableExpression ve && "it".equals(ve.variable().simpleName())) {
                blocked[0] = true;
            }
            return !blocked[0];
        });
        return !blocked[0];
    }

    /**
     * A diamond {@code new HashMap<>()} as a lambda's result: Kotlin infers the arguments from what the lambda must
     * return, the receiver's states included ({@code computeIfAbsent(k) { HashMap() }}); written out, they lose them.
     */
    private static boolean inferred(ConstructorCall cc) {
        return cc.diamond() != null && cc.diamond().isYes() && cc.anonymousClass() == null
               && cc.parameterizedType().arrays() == 0 && cc.parameterizedType().typeInfo() != null;
    }

    private static OutputBuilder inferredConstructorCall(ConstructorCall cc, Qualification q) {
        return inCall(cc, () -> {
            OutputBuilder b = new OutputBuilderImpl();
            if (cc.object() != null) b.add(receiver(cc.object(), q)).add(SymbolEnum.DOT);
            return b.add(new TextImpl(KotlinTypeName.name(cc.parameterizedType().typeInfo(), q)))
                    .add(arguments(cc.parameterExpressions(), cc.constructor(), q));
        });
    }

    /** A {@code return} other than a final one, outside nested lambdas: it needs {@code return@lambda}. */
    private static boolean hasInnerReturn(List<Statement> statements) {
        boolean[] found = {false};
        for (int i = 0; i < statements.size(); i++) {
            Statement s = statements.get(i);
            if (i == statements.size() - 1 && s instanceof ReturnStatement) continue;
            s.visit((Element e) -> {
                if (e instanceof Lambda) return false;
                if (e instanceof ReturnStatement) found[0] = true;
                return !found[0];
            });
        }
        return found[0];
    }

    // ---------------------------------------------------------------- assignments

    /** The value of a plain {@code x = v}, as {@link #assignmentAsStatement} writes it after the {@code =}. */
    static OutputBuilder assignedValue(Assignment a, Qualification q) {
        ParameterizedType targetType = declaredType(a.variableTarget());
        boolean translated = !(a.variableTarget() instanceof FieldReference fr) || KotlinNullability.translated(fr.fieldInfo().owner());
        return KotlinNullability.toTarget(a.value(), targetType, translated,
                assigned(a.value(), targetType != null ? targetType : a.variableTarget().parameterizedType(), q), q);
    }

    private static OutputBuilder assignmentAsStatement(Assignment a, Qualification q) {
        OutputBuilder target = writtenVarargs(a.variableTarget(), q);
        if (target == null) target = variable(a.variableTarget(), q);
        OutputBuilder increment = Emission.increment(a, target);
        if (increment != null) return increment;
        String op = a.assignmentOperator() == null ? "=" : a.assignmentOperator().name();
        String binary = op.length() > 1 ? op.substring(0, op.length() - 1) : null;
        Primitive narrow = primitive(a.variableTarget().parameterizedType());
        if (binary != null && (narrow == Primitive.BYTE || narrow == Primitive.SHORT)
            && (INFIX.containsKey(binary) || ARITHMETIC.contains(binary))) {
            // array[i] ^= Byte.MAX_VALUE, resultBytes[i] += nextBytes[i]: Java computes in int and narrows back;
            // Kotlin's Byte has no xor, its Byte + Byte is an Int
            String function = INFIX.containsKey(binary) ? INFIX.get(binary) : null;
            OutputBuilder computed = new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS)
                    .add(intOperand(variableAsExpression(a), q))
                    .add(KotlinSymbols.binary(function != null ? function : binary)).add(intOperand(a.value(), q))
                    .add(SymbolEnum.RIGHT_PARENTHESIS).add(SymbolEnum.DOT)
                    .add(new TextImpl(narrow == Primitive.BYTE ? "toByte()" : "toShort()"));
            return new OutputBuilderImpl().add(target).add(KotlinSymbols.assignment("=")).add(computed);
        }
        if (binary != null && INFIX.containsKey(binary)) {
            // x &= y -> x = x and (y): Kotlin has no compound form of its infix operators; h ^= length with an int
            // length into a long h widens it, as Java's does
            return new OutputBuilderImpl().add(target).add(KotlinSymbols.assignment("="))
                    .add(compoundInfix(a, INFIX.get(binary), q));
        }
        if (!"=".equals(op)) return new OutputBuilderImpl().add(target).add(KotlinSymbols.assignment(op)).add(print(a.value(), q));
        return new OutputBuilderImpl().add(target).add(KotlinSymbols.assignment(op)).add(assignedValue(a, q));
    }

    /**
     * guava's Iterators.consumingForArray: {@code elements[index] = null} into the method's own varargs, a Kotlin
     * {@code Array<out I>} that takes no element. The write goes through the invariant array, {@code (elements as
     * Array<I?>)[index]}: the same array at runtime. Null for any other target.
     */
    private static OutputBuilder writtenVarargs(Variable v, Qualification q) {
        if (!KotlinContext.translatingJava() || !(v instanceof DependentVariable dv)
            || !(unwrap(dv.arrayExpression()) instanceof VariableExpression ve) || !(ve.variable() instanceof ParameterInfo pi)
            || !pi.isVarArgs() || KotlinTypePrinter.varargsAsArray(pi.methodInfo())) {
            return null;
        }
        ParameterizedType array = KotlinNullability.kotlinType(dv.arrayExpression());
        if (array == null || array.arrays() != 1) array = pi.parameterizedType();
        ParameterizedType component = array.componentType();
        if (component == null || component.isPrimitiveExcludingVoid()) return null;
        KotlinContext.message(KotlinPrintCode.UNCHECKED_CAST, dv.arrayExpression(), KotlinContext.describe(dv.arrayExpression()));
        String invariant = "Array<" + KotlinTypeName.of(component.withNullable(
                NullableState.NULLABLE), q) + ">";
        return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(print(dv.arrayExpression(), q))
                .add(SpaceEnum.ONE).add(KotlinKeyword.AS).add(SpaceEnum.ONE).add(new TextImpl(invariant))
                .add(SymbolEnum.RIGHT_PARENTHESIS).add(SymbolEnum.LEFT_BRACKET).add(arrayIndex(dv.indexExpression(), q))
                .add(SymbolEnum.RIGHT_BRACKET);
    }

    /** The type a variable was declared with in Kotlin: the nullability verdict's, where there is one. */
    private static ParameterizedType declaredType(Variable v) {
        return switch (v) {
            // an element written: the array's element type, with its state (slots[0] = map.get(k)!!)
            case DependentVariable dv -> {
                ParameterizedType array = KotlinNullability.kotlinType(dv.arrayExpression());
                yield array != null && array.arrays() > 0 ? array.componentType() : v.parameterizedType();
            }
            case FieldReference fr -> KotlinNullability.fieldType(fr.fieldInfo());
            case ParameterInfo pi -> KotlinNullability.parameterType(pi);
            case LocalVariable lv -> {
                ParameterizedType t = KotlinContext.localType(lv.simpleName());
                yield t != null ? t : lv.parameterizedType();
            }
            default -> v.parameterizedType();
        };
    }

    /**
     * A branch of {@code if … else}: an assignment to a local as {@code { counter = 0; counter }}, a block's value, not
     * {@code 0.also { counter = it }}. A local that a lambda assigns gets no smart casts anywhere, also not in the
     * other branch's {@code ++counter} (fernflower's {@code counter == null ? counter = 0 : ++counter}).
     */
    private static OutputBuilder branch(Expression e, Supplier<OutputBuilder> otherwise, Qualification q) {
        if (unwrap(e) instanceof Assignment a && a.prefixPrimitiveOperator() == null
            && (a.assignmentOperator() == null || "=".equals(a.assignmentOperator().name()))
            && a.variableTarget() instanceof LocalVariable) {
            return new OutputBuilderImpl().add(SymbolEnum.LEFT_BRACE).add(SpaceEnum.ONE).add(assignmentAsStatement(a, q))
                    .add(SymbolEnum.SEMICOLON).add(SpaceEnum.ONE).add(variable(a.variableTarget(), q)).add(SpaceEnum.ONE)
                    .add(KotlinSymbols.LAMBDA_CLOSE);
        }
        return otherwise.get();
    }

    /** {@code value.also { target = it }}: the assignment happens, once, and the expression is its value. */
    private static OutputBuilder assignmentAsValue(Assignment a, Qualification q) {
        if (a.prefixPrimitiveOperator() != null) return assignmentAsStatement(a, q); // ++i and i++ are expressions
        OutputBuilder value;
        String op = a.assignmentOperator() == null ? "=" : a.assignmentOperator().name();
        if ("=".equals(op) && unwrap(a.value()) instanceof ConstructorCall cc && cc.anonymousClass() == null
            && cc.parameterizedType().arrays() == 0) {
            // ArrayList<Int?>().also { lst = it }: the constructed type takes the target's states, as an assignment's
            value = assigned(a.value(), declaredType(a.variableTarget()), q);
        } else if ("=".equals(op) && unwrap(a.value()) instanceof Cast) {
            // guava's Multisets.UnmodifiableMultiset.entrySet(): entrySet = (Set) Collections.unmodifiableSet(…), a raw
            // cast: Kotlin's takes the target's type arguments, as an assignment's does
            value = new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS)
                    .add(assigned(a.value(), declaredType(a.variableTarget()), q)).add(SymbolEnum.RIGHT_PARENTHESIS);
        } else if ("=".equals(op) && widens(a.value(), a.variableTarget().parameterizedType())) {
            // (read = in.read(buf)) != -1 with a long read: in.read(buf).toLong().also { read = it }
            value = assigned(a.value(), a.variableTarget().parameterizedType(), q);
        } else if ("=".equals(op) && KotlinStatementPrinter.onlyTargetTyped(a.value())) {
            // jenkins's DependencyGraph: forward = backward = Collections.emptyMap(), as a receiver of also { } no
            // longer typed by the target: Java's inferred type arguments
            value = withoutExpectedType(a.value(), () -> receiver(a.value(), q));
        } else if ("=".equals(op)) {
            value = receiver(a.value(), q);
        } else {
            String binary = op.substring(0, op.length() - 1);
            OutputBuilder computed = INFIX.containsKey(binary)
                    ? compoundInfix(a, INFIX.get(binary), q)
                    : new OutputBuilderImpl().add(variable(a.variableTarget(), q))
                    .add(KotlinSymbols.binary(binary)).add(operand(PrecedenceEnum.MULTIPLICATIVE, a.value(), q));
            value = new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(computed)
                    .add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        return value.add(SymbolEnum.DOT).add(new TextImpl("also")).add(SpaceEnum.ONE).add(SymbolEnum.LEFT_BRACE)
                .add(SpaceEnum.ONE).add(variable(a.variableTarget(), q)).add(KotlinSymbols.assignment("="))
                .add(new TextImpl("it")).add(SpaceEnum.ONE).add(SymbolEnum.RIGHT_BRACE);
    }

    private static OutputBuilder compoundInfix(Assignment a, String function, Qualification q) {
        boolean shift = function.startsWith("sh") || "ushr".equals(function);
        Primitive to = primitive(a.variableTarget().parameterizedType());
        return new OutputBuilderImpl().add(valueOperand(variableAsExpression(a), q)).add(KotlinSymbols.binary(function))
                .add(shift ? valueOperand(a.value(), q) : bitOperand(a.value(), to, q));
    }

    private static Expression variableAsExpression(Assignment a) {
        return a.target();
    }

    // ---------------------------------------------------------------- operators

    private static OutputBuilder binaryOperator(BinaryOperator bo, Qualification q) {
        String op = bo.operator().name();
        if ("&&".equals(op) || "||".equals(op)) {
            boolean or = "||".equals(op);
            OutputBuilder idiom = nullGuarded(bo.lhs(), bo.rhs(), or, q);
            if (idiom != null) return idiom;
            // a && G != null && G.m(): Java's (a && G != null) && G.m(), the pair in the left operand's right one
            if (unwrap(bo.lhs()) instanceof BinaryOperator inner && inner.operator() != null
                && op.equals(inner.operator().name())) {
                OutputBuilder pair = KotlinSmartCasts.withTypes(!or ? KotlinSmartCasts.whenTrue(inner.lhs())
                        : KotlinSmartCasts.whenFalse(inner.lhs()), () -> nullGuarded(inner.rhs(), bo.rhs(), or, q));
                if (pair != null) {
                    return new OutputBuilderImpl().add(operand(bo.precedence(), inner.lhs(), q)).add(KotlinSymbols.binary(op))
                            .add(pair);
                }
            }
            // x is T && x.m(): the right-hand side runs where the left one is true (false for ||), and knows its tests
            OutputBuilder left = operand(bo.precedence(), bo.lhs(), q);
            OutputBuilder right = KotlinSmartCasts.withTypes("&&".equals(op) ? KotlinSmartCasts.whenTrue(bo.lhs())
                    : KotlinSmartCasts.whenFalse(bo.lhs()), () -> operand(bo.precedence(), bo.rhs(), q));
            return new OutputBuilderImpl().add(left).add(KotlinSymbols.binary(op)).add(right);
        }
        String infix = INFIX.get(op);
        if (infix != null) return infix(bo, infix, q);
        if ("==".equals(op) || "!=".equals(op)) {
            // nacos's attributes.getClientAttribute(KEY) == null: compared with null, a call's result has no expected
            // type to fix a result-only type variable
            Expression other = unwrap(bo.rhs()) instanceof NullConstant ? bo.lhs()
                    : unwrap(bo.lhs()) instanceof NullConstant ? bo.rhs() : null;
            if (other != null && unwrap(other) instanceof MethodCall && !NO_EXPECTED_TYPE.get().contains(unwrap(other))) {
                return withoutExpectedType(other, () -> binaryOperator(bo, q));
            }
            // jenkins's CachingClassLoader: classOrEmpty == Optional.empty(), compared, whatever its type arguments
            for (Expression side : List.of(bo.lhs(), bo.rhs())) {
                if (unwrap(side) instanceof MethodCall && !NO_EXPECTED_TYPE.get().contains(unwrap(side))
                    && KotlinStatementPrinter.onlyTargetTyped(side)) {
                    return withoutExpectedType(side, () -> binaryOperator(bo, q));
                }
            }
        }
        if (("==".equals(op) || "!=".equals(op)) && isReferenceComparison(bo.lhs(), bo.rhs())) {
            op = op + "="; // Java's identity comparison of references is Kotlin's === (Kotlin's == calls equals)
        }
        if ("==".equals(op) || "!=".equals(op)) {
            // Kotlin compares numbers of one type only: the narrower side widens, as Java's does implicitly
            Primitive l = primitive(bo.lhs().parameterizedType());
            Primitive r = primitive(bo.rhs().parameterizedType());
            if (l != null && r != null && l != r && l != Primitive.BOOLEAN && r != Primitive.BOOLEAN) {
                if ((l == Primitive.CHAR || r == Primitive.CHAR) && (rank(l) < 3 && rank(r) < 3)) {
                    // jenkins's ConsoleCommand: buf[i] == '\r', a byte and a char: Java compares both as ints, and
                    // Kotlin's Byte and Char have no common type: ch.toInt() == '\r'.code
                    return new OutputBuilderImpl().add(intOperand(bo.lhs(), q)).add(KotlinSymbols.binary(op))
                            .add(intOperand(bo.rhs(), q));
                }
                boolean widenLeft = rank(l) < rank(r) || l == Primitive.CHAR;
                OutputBuilder left = widenLeft ? compared(bo.lhs(), bo.rhs().parameterizedType(), q) : operand(bo.precedence(), bo.lhs(), q);
                OutputBuilder right = widenLeft ? operand(bo.precedence(), bo.rhs(), q) : compared(bo.rhs(), bo.lhs().parameterizedType(), q);
                return new OutputBuilderImpl().add(left).add(KotlinSymbols.binary(op)).add(right);
            }
        }
        if (isStringPlus(bo)) {
            String template = template(bo, q);
            if (template != null) return text(template);
        }
        ParameterizedType lhsType = bo.lhs().parameterizedType();
        if ("+".equals(op) && bo.parameterizedType() != null && bo.parameterizedType().isJavaLangString()
            && lhsType != null && !lhsType.isJavaLangString()) {
            // 1 + "a": Kotlin's + takes its meaning from the left operand, so a non-String left side converts
            return new OutputBuilderImpl().add(receiver(bo.lhs(), q)).add(SymbolEnum.DOT).add(new TextImpl("toString"))
                    .add(SymbolEnum.OPEN_CLOSE_PARENTHESIS).add(KotlinSymbols.binary(op))
                    .add(operand(bo.precedence(), bo.rhs(), q));
        }
        if (ARITHMETIC.contains(op) && primitive(bo.parameterizedType()) != null
            && primitive(bo.parameterizedType()) != Primitive.CHAR) {
            // Java promotes a char operand to int; Kotlin's Char + Int is a Char, and Int + Char does not exist
            return new OutputBuilderImpl().add(promoted(bo.lhs(), bo.precedence(), q)).add(KotlinSymbols.binary(op))
                    .add(promoted(bo.rhs(), bo.precedence(), q));
        }
        if (COMPARISON.contains(op) && (primitive(bo.lhs().parameterizedType()) == Primitive.CHAR)
                                       != (primitive(bo.rhs().parameterizedType()) == Primitive.CHAR)) {
            // ch < 128: Java compares the char's code; Kotlin compares a Char with a Char only
            return new OutputBuilderImpl().add(promoted(bo.lhs(), bo.precedence(), q)).add(KotlinSymbols.binary(op))
                    .add(promoted(bo.rhs(), bo.precedence(), q));
        }
        if (RELATIONAL.contains(op) && !(bo.parameterizedType() != null && bo.parameterizedType().isJavaLangString())
            && (primitive(bo.lhs().parameterizedType()) != null
                                        || primitive(bo.rhs().parameterizedType()) != null)) {
            // numbers only: Kotlin's String? + String is fine, and prints "null" as Java does
            return new OutputBuilderImpl().add(numericOperand(bo.precedence(), bo.lhs(), q))
                    .add(KotlinSymbols.binary(op)).add(numericOperand(bo.precedence(), bo.rhs(), q));
        }
        return new OutputBuilderImpl()
                .add(operand(bo.precedence(), bo.lhs(), q))
                .add(KotlinSymbols.binary(op))
                .add(operand(bo.precedence(), bo.rhs(), q));
    }

    private static final Set<String> COMPARISON = Set.of("<", ">", "<=", ">=");

    private static final Set<String> RELATIONAL = Set.of("<", ">", "<=", ">=", "+", "-", "*", "/", "%");

    /**
     * The narrower side of {@code ==}, widened. An int literal does not adapt to a Long there, as it does in an
     * assignment: {@code x == -1L}.
     */
    private static OutputBuilder compared(Expression e, ParameterizedType target, Qualification q) {
        Expression inner = unwrap(e);
        if (primitive(target) == Primitive.LONG) {
            if (inner instanceof IntConstant ic) return text(ic.constant() + "L");
            if (inner instanceof Negation n && unwrap(n.expression()) instanceof IntConstant ic) {
                return text("-" + ic.constant() + "L");
            }
        }
        return widened(e, target, q);
    }

    private static final Set<String> ARITHMETIC = Set.of("+", "-", "*", "/", "%");

    /** An operand of an int (or wider) operation: a char becomes its code. */
    private static OutputBuilder promoted(Expression e, Precedence precedence, Qualification q) {
        if (primitive(e.parameterizedType()) == Primitive.CHAR) {
            return valueOperand(e, q).add(SymbolEnum.DOT).add(new TextImpl("code"));
        }
        return numericOperand(precedence, e, q);
    }

    /**
     * An operand of an arithmetic, comparison or bit operator: Java unboxes it, and throws there when it is null;
     * Kotlin has no operator on a nullable type, so a value Kotlin types nullable is asserted
     * ({@code collinstr.getKey(p)!! + offset}).
     */
    private static OutputBuilder numericOperand(Precedence precedence, Expression e, Qualification q) {
        if (!(unwrap(e) instanceof NullConstant) && KotlinNullability.nullableInKotlin(e)) {
            return KotlinNullability.asserted(e, KotlinPrintCode.ASSERT_AT_UNBOXING, q);
        }
        return operand(precedence, e, q);
    }

    private static OutputBuilder valueOperand(Expression e, Qualification q) {
        if (!(unwrap(e) instanceof NullConstant) && KotlinNullability.nullableInKotlin(e)) {
            return KotlinNullability.asserted(e, KotlinPrintCode.ASSERT_AT_UNBOXING, q);
        }
        return receiver(e, q);
    }

    /** Both sides references (not primitives), and neither the null literal: identity, not equality. */
    private static boolean isReferenceComparison(Expression lhs, Expression rhs) {
        if (lhs instanceof NullConstant || rhs instanceof NullConstant) return false;
        ParameterizedType l = lhs.parameterizedType();
        ParameterizedType r = rhs.parameterizedType();
        if (l == null || r == null) return false;
        boolean lRef = l.arrays() > 0 || !l.isPrimitiveExcludingVoid();
        boolean rRef = r.arrays() > 0 || !r.isPrimitiveExcludingVoid();
        return lRef && rRef;
    }

    /**
     * {@code a and b}: Kotlin's infix functions bind tighter than comparisons, so anything compound is enclosed. Java
     * promotes a byte, short or char operand to int (an int one to long beside a long); Kotlin has no {@code Byte and
     * Int}: {@code b.toInt() and 255}. A shift's distance is an Int in Kotlin.
     */
    private static OutputBuilder infix(BinaryOperator bo, String function, Qualification q) {
        Primitive result = primitive(bo.parameterizedType());
        boolean shift = function.startsWith("sh") || "ushr".equals(function);
        return new OutputBuilderImpl().add(bitOperand(bo.lhs(), result, q)).add(KotlinSymbols.binary(function))
               .add(bitOperand(bo.rhs(), shift ? Primitive.INT : result, q));
    }

    /** {@code e} as Java's int promotion has it: a byte or short {@code .toInt()}, a char {@code .code}. */
    private static OutputBuilder intOperand(Expression e, Qualification q) {
        Primitive p = primitive(e.parameterizedType());
        if (unwrap(e) instanceof IntConstant) return valueOperand(e, q);
        if (p == Primitive.BYTE || p == Primitive.SHORT) return receiver(e, q).add(SymbolEnum.DOT).add(new TextImpl("toInt()"));
        if (p == Primitive.CHAR) return receiver(e, q).add(SymbolEnum.DOT).add(new TextImpl("code"));
        return valueOperand(e, q);
    }

    private static OutputBuilder bitOperand(Expression e, Primitive to, Qualification q) {
        Primitive from = primitive(e.parameterizedType());
        OutputBuilder operand = valueOperand(e, q);
        // an integer literal takes the type the function expects
        if (to == null || from == null || from == to || to == Primitive.BOOLEAN || from == Primitive.BOOLEAN
            || unwrap(e) instanceof IntConstant) {
            return operand;
        }
        for (String call : conversion(from, to).split("\\.")) {
            if (!call.isEmpty()) operand.add(SymbolEnum.DOT).add(new TextImpl(call));
        }
        return operand;
    }

    /**
     * Java's {@code 1 + "a"}: Kotlin's {@code +} takes its type from the left, so a non-String left side converts. A
     * concatenation with a literal in it is a string template instead (#227).
     */
    private static OutputBuilder stringConcat(StringConcat sc, Qualification q) {
        String template = template(sc, q);
        if (template != null) return text(template);
        ParameterizedType lhsType = sc.lhs().parameterizedType();
        OutputBuilder lhs = lhsType != null && !lhsType.isJavaLangString()
                ? new OutputBuilderImpl().add(receiver(sc.lhs(), q)).add(SymbolEnum.DOT).add(new TextImpl("toString"))
                .add(SymbolEnum.OPEN_CLOSE_PARENTHESIS)
                : operand(sc.precedence(), sc.lhs(), q);
        return new OutputBuilderImpl().add(lhs).add(KotlinSymbols.binary("+"))
                .add(operand(sc.precedence(), sc.rhs(), q));
    }

    private static final Pattern TEMPLATE_NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

    /**
     * #227: {@code "id='" + id + '\'' + ", n=" + m.size()} as {@code "id='$id', n=${m.size}"}. The concatenation is
     * flattened (string concatenation is associative), its string and char literals are the template's text, every
     * other operand a {@code $name} or {@code ${expression}}: a template converts its operands as Java's {@code +}
     * does, {@code null} included. Null, and the {@code +} form, when there is no literal (Kotlin writes {@code a + b})
     * or an operand prints on more than one line.
     */
    static String template(Expression concatenation, Qualification q) {
        List<Expression> parts = new ArrayList<>();
        concatParts(concatenation, parts);
        if (parts.stream().noneMatch(p -> p instanceof StringConstant || p instanceof CharConstant)) return null;
        List<String> pieces = new ArrayList<>(); // escaped text, or an operand starting with $
        for (Expression part : parts) {
            switch (part) {
                case StringConstant s -> pieces.add(unquote(stringLiteral(s.constant())));
                case CharConstant c -> pieces.add(unquote(stringLiteral(String.valueOf(c.constant()))));
                // Java and Kotlin write integers alike
                case IntConstant c -> pieces.add(Integer.toString(c.constant()));
                case LongConstant c -> pieces.add(Long.toString(c.constant()));
                default -> {
                    String printed = print(part, q).toString();
                    if (printed.isEmpty() || printed.contains("\n")) return null;
                    pieces.add(TEMPLATE_NAME.matcher(printed).matches() ? "$" + printed : "${" + printed + "}");
                }
            }
        }
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < pieces.size(); i++) {
            String piece = pieces.get(i);
            String next = i + 1 < pieces.size() ? pieces.get(i + 1) : "";
            // $name followed by a letter, digit or _ would read them as part of the name
            if (piece.startsWith("$") && !piece.startsWith("${") && !next.isEmpty()
                && (Character.isLetterOrDigit(next.charAt(0)) || next.charAt(0) == '_')) {
                piece = "${" + piece.substring(1) + "}";
            }
            sb.append(piece);
        }
        return sb.append('"').toString();
    }

    private static void concatParts(Expression e, List<Expression> parts) {
        Expression u = unwrap(e);
        if (u instanceof StringConcat sc) {
            concatParts(sc.lhs(), parts);
            concatParts(sc.rhs(), parts);
        } else if (u instanceof BinaryOperator bo && isStringPlus(bo)) {
            concatParts(bo.lhs(), parts);
            concatParts(bo.rhs(), parts);
        } else {
            parts.add(u);
        }
    }

    /** Java's {@code +} on a String, as the openjdk front-end writes it (the Kotlin one writes a StringConcat). */
    private static boolean isStringPlus(BinaryOperator bo) {
        return bo.operator() != null && "+".equals(bo.operator().name()) && bo.parameterizedType() != null
               && bo.parameterizedType().isJavaLangString();
    }

    private static String unquote(String literal) {
        return literal.substring(1, literal.length() - 1);
    }

    private static OutputBuilder negation(Negation neg, Qualification q) {
        Expression inner = unwrap(neg.expression());
        if (inner instanceof Equals equals) { // !(a == b) -> a != b
            String op = isReferenceComparison(equals.lhs(), equals.rhs()) ? "!==" : "!=";
            return new OutputBuilderImpl().add(operand(equals.precedence(), equals.lhs(), q))
                    .add(KotlinSymbols.binary(op)).add(operand(equals.precedence(), equals.rhs(), q));
        }
        if (inner instanceof InstanceOf io) return notInstanceOf(io, q); // !(x is T) -> x !is T
        if (inner instanceof MethodCall mc && equality(mc) != null) return equality(equality(mc), "!=", q);
        return new OutputBuilderImpl()
                .add(neg.expression().isNumeric() ? SymbolEnum.UNARY_MINUS : SymbolEnum.UNARY_BOOLEAN_NOT)
                .add(operand(neg.precedence(), neg.expression(), q));
    }

    /**
     * The operands of a {@code &&} ({@code and}) or {@code ||}, in the order printed, which Kotlin evaluates: each knows
     * the {@code is} tests of those before it.
     */
    private static OutputBuilder junction(List<Expression> operands, Precedence precedence,
                                          boolean and, Qualification q) {
        List<OutputBuilder> printed = new ArrayList<>();
        KotlinSmartCasts.Facts known = new KotlinSmartCasts.Facts();
        for (int i = 0; i < operands.size(); i++) {
            Expression operand = operands.get(i);
            KotlinSmartCasts.Facts before = new KotlinSmartCasts.Facts(new HashMap<>(known.types()),
                    new HashSet<>(known.nonNull()));
            // a pair of adjacent operands, x != null && x.m(): one Kotlin expression
            Expression next = i + 1 < operands.size() ? operands.get(i + 1) : null;
            OutputBuilder pair = next == null ? null
                    : KotlinSmartCasts.withTypes(before, () -> nullGuarded(operand, next, !and, q));
            if (pair != null) {
                if (operands.size() == 2) return pair;
                printed.add(pair);
            } else {
                printed.add(KotlinSmartCasts.withTypes(before, () -> condition(precedence, operand, q)));
            }
            for (Expression e : pair != null ? List.of(operand, next) : List.of(operand)) {
                KotlinSmartCasts.Facts more = and ? KotlinSmartCasts.whenTrue(e) : KotlinSmartCasts.whenFalse(e);
                known.types().putAll(more.types());
                known.nonNull().addAll(more.nonNull());
            }
            if (pair != null) i++;
        }
        return printed.stream().collect(OutputBuilderImpl.joining(and ? SymbolEnum.LOGICAL_AND : SymbolEnum.LOGICAL_OR));
    }

    /** {@code x != null && P(x)} (or {@code x == null || P(x)}) as one Kotlin expression; null when it is none. */
    private static OutputBuilder nullGuarded(Expression first, Expression second, boolean or, Qualification q) {
        OutputBuilder idiom = nullOrEmpty(first, second, or, q);
        return idiom != null ? idiom : guardedCall(first, second, or, q);
    }

    /**
     * #164: {@code x != null && x.m(a)} as {@code x?.m(a) == true}; with {@code !x.m(a)}, {@code == false}; for
     * {@code x == null || x.m(a)}, {@code != false}, and {@code != true} with the negation. For an x that Kotlin types
     * nullable and cannot smart-cast, which {@link KotlinNullCheckShapes#readOnceAsTwice} reads once for Java's twice:
     * otherwise {@code x!!.m(a)}. m answers a {@code boolean}, and its arguments do not mention x.
     */
    private static OutputBuilder guardedCall(Expression first, Expression second, boolean or, Qualification q) {
        if (!KotlinContext.translatingJava()) return null;
        Expression tested = nullTest(first, or);
        if (tested == null || !KotlinNullCheckShapes.readOnceAsTwice(tested) || !KotlinNullability.nullableInKotlin(tested)) {
            return null;
        }
        Expression inner = negated(second);
        boolean negation = inner != null;
        if (!(unwrap(negation ? inner : second) instanceof MethodCall mc) || mc.objectIsImplicit() || mc.object() == null
            || !KotlinNullCheckShapes.sameValue(mc.object(), tested) || mc.methodInfo() == null
            || !mc.methodInfo().returnType().isBoolean()
            || mc.parameterExpressions().stream().anyMatch(a -> KotlinNullCheckShapes.mentions(a, tested))) {
            return null;
        }
        OutputBuilder call = KotlinNullability.withSafeReceiver(mc.object(), () -> print(mc, q));
        if (call == null) return null;
        return call.add(KotlinSymbols.binary(or ? "!=" : "==")).add(new TextImpl(Boolean.toString(or == negation)));
    }

    /**
     * {@code x == null || x.isEmpty()} as {@code x.isNullOrEmpty()}, and {@code x != null && !x.isEmpty()} as
     * {@code !x.isNullOrEmpty()}, for a variable x of a String, CharSequence, collection or map type, or a getter that
     * {@link KotlinNullCheckShapes#readOnceAsTwice} reads once; null otherwise.
     * Kotlin's extension takes a nullable receiver, so neither x's verdict nor a {@code !!} matters.
     */
    private static OutputBuilder nullOrEmpty(Expression first, Expression second, boolean or, Qualification q) {
        Expression tested = nullTest(first, or);
        if (tested == null || !(unwrap(tested) instanceof VariableExpression
                                || KotlinNullCheckShapes.readOnceAsTwice(tested))) {
            return null;
        }
        Expression emptyTest = or ? second : negated(second);
        if (!(emptyTest != null && unwrap(emptyTest) instanceof MethodCall mc) || !"isEmpty".equals(mc.methodInfo().name())
            || !mc.parameterExpressions().isEmpty() || mc.object() == null || mc.objectIsImplicit()
            || !KotlinNullCheckShapes.sameValue(mc.object(), tested)) {
            return null;
        }
        ParameterizedType type = unwrap(tested).parameterizedType();
        if (type == null || type.arrays() > 0 || type.typeInfo() == null
            || !(type.isJavaLangString() || "java.lang.CharSequence".equals(type.typeInfo().fullyQualifiedName())
                 || KotlinReadOnly.isCollection(type))) {
            return null;
        }
        OutputBuilder b = new OutputBuilderImpl();
        if (!or) b.add(SymbolEnum.UNARY_BOOLEAN_NOT);
        return b.add(print(tested, q)).add(SymbolEnum.DOT).add(new TextImpl("isNullOrEmpty"))
                .add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
    }

    /** {@code x == null} ({@code isNull}) or {@code x != null}: x; null for anything else. */
    private static Expression nullTest(Expression e, boolean isNull) {
        Expression u = unwrap(e);
        Expression inner = negated(u);
        if (inner != null) return nullTest(inner, !isNull);
        if (u instanceof BinaryOperator bo && bo.operator() != null
            && (isNull ? "==" : "!=").equals(bo.operator().name())) {
            if (unwrap(bo.rhs()) instanceof NullConstant) return bo.lhs();
            if (unwrap(bo.lhs()) instanceof NullConstant) return bo.rhs();
        }
        return null;
    }

    /** The operand of a boolean {@code !}; null when {@code e} is no negation. */
    private static Expression negated(Expression e) {
        Expression u = unwrap(e);
        if (u instanceof Negation neg && !neg.expression().isNumeric()) return neg.expression();
        if (u instanceof UnaryOperator uo && uo.operator() != null && "!".equals(uo.operator().name())) return uo.expression();
        return null;
    }

    /** An operand of && or ||: Java unboxes a Boolean there ({@code last && map.get(k)}), Kotlin needs the {@code !!}. */
    private static OutputBuilder condition(Precedence precedence, Expression e, Qualification q) {
        if (!(unwrap(e) instanceof NullConstant) && KotlinNullability.nullableInKotlin(e)) {
            return KotlinNullability.asserted(e, KotlinPrintCode.ASSERT_AT_UNBOXING, q);
        }
        return operand(precedence, e, q);
    }

    /**
     * A Boolean Kotlin types nullable where Java unboxes it, which throws for a null: asserted. nacos's RequestMeta,
     * {@code abilityTable.get(key) ? SUPPORTED : NOT_SUPPORTED} of a Map<String, Boolean>; DistroLoadDataTask's
     * {@code !loadCompletedMap.get(each)}. Null where the value is no such Boolean.
     */
    static OutputBuilder unboxedBoolean(Expression c, Qualification q) {
        ParameterizedType t = c.parameterizedType();
        if (t != null && t.arrays() == 0 && t.typeInfo() != null
            && "java.lang.Boolean".equals(t.typeInfo().fullyQualifiedName()) && KotlinNullability.nullableInKotlin(c)) {
            return KotlinNullability.asserted(c, KotlinPrintCode.ASSERT_AT_UNBOXING, q);
        }
        return null;
    }

    private static OutputBuilder condition(InlineConditional ic, Qualification q) {
        OutputBuilder unboxed = unboxedBoolean(ic.condition(), q);
        return unboxed != null ? unboxed : print(ic.condition(), q);
    }

    private static OutputBuilder unaryOperator(UnaryOperator uo, Qualification q) {
        Expression inner = unwrap(uo.expression());
        if (inner instanceof InstanceOf io) return notInstanceOf(io, q); // a unary op wrapping `is` is `!` -> `!is`
        if ("!".equals(uo.operator().name()) && inner instanceof MethodCall mc && equality(mc) != null) {
            return equality(equality(mc), "!=", q); // !a.equals(b) -> a != b
        }
        OutputBuilder unboxed = "!".equals(uo.operator().name()) ? unboxedBoolean(uo.expression(), q) : null;
        if (unboxed != null) return new OutputBuilderImpl().add(SymbolEnum.plusPlusPrefix("!")).add(unboxed);
        Primitive operand = primitive(uo.expression().parameterizedType());
        boolean promoted = operand == Primitive.BYTE || operand == Primitive.SHORT || operand == Primitive.CHAR;
        if ("~".equals(uo.operator().name())) {
            // ~readShort(): Java promotes to int, Kotlin's Short and Byte have no inv()
            return (promoted ? intOperand(uo.expression(), q) : receiver(uo.expression(), q))
                    .add(SymbolEnum.DOT).add(new TextImpl("inv()"));
        }
        if ("-".equals(uo.operator().name()) && operand == Primitive.CHAR) {
            // -c1: Java's int, Kotlin's Char has no unaryMinus
            return new OutputBuilderImpl().add(new TextImpl("-")).add(intOperand(uo.expression(), q));
        }
        return new OutputBuilderImpl()
                .add(SymbolEnum.plusPlusPrefix(uo.operator().name())).add(operand(uo.precedence(), uo.expression(), q));
    }

    private static OutputBuilder instanceOf(InstanceOf io, Qualification q) {
        registerPattern(io, q);
        OutputBuilder is = new OutputBuilderImpl().add(operand(io.precedence(), io.expression(), q))
                .add(KotlinSymbols.binary("is")).add(new TextImpl(testType(io, q)));
        return withNestedTests(is, io, q);
    }

    /**
     * {@code o instanceof Box(String s)}: {@code (o is Box && o.content is String)}, the tests of the nested
     * patterns AND-ed after the type's. {@code o is Box} alone held for a box of anything.
     */
    private static OutputBuilder withNestedTests(OutputBuilder is, InstanceOf io, Qualification q) {
        if (io.patternVariable() == null) return is;
        List<OutputBuilder> tests = nestedTests(io.patternVariable(), io.expression(), q);
        if (tests.isEmpty()) return is;
        OutputBuilder b = new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(is);
        tests.forEach(t -> b.add(KotlinSymbols.binary("&&")).add(t));
        return b.add(SymbolEnum.RIGHT_PARENTHESIS);
    }

    /**
     * The type an {@code is} tests. Java's {@code Object[]}, any reference array, is Kotlin's {@code Array<*>}: an
     * {@code Array<Any>} is an erased type kotlinc cannot test (nacos's ObjectUtils.nullSafeEquals).
     */
    private static String testType(InstanceOf io, Qualification q) {
        ParameterizedType t = io.testType();
        if (KotlinContext.translatingJava() && t.arrays() == 1 && t.typeInfo() != null && t.typeInfo().isJavaLangObject()) {
            return "Array<*>";
        }
        return KotlinTypeName.of(t, q);
    }

    /**
     * {@code x instanceof T t}: Kotlin's {@code is} declares nothing, so {@code t} prints as {@code x}, which Kotlin
     * smart-casts to {@code T} where the test holds, when {@code x} is a local variable or a parameter; otherwise as
     * {@code (x as T)}. The cast is safe, but re-evaluates {@code x}: fine for the field reads and getters it meets.
     */
    private static void registerPattern(InstanceOf io, Qualification q) {
        if (io.patternVariable() == null || io.patternVariable().unnamedPattern()) return;
        if (io.patternVariable().localVariable() == null) {
            registerRecordPattern(io.patternVariable(), io.expression(), q);
            return;
        }
        registerPattern(io.patternVariable().localVariable(), io.expression(), io.testType(), q);
    }

    /**
     * {@code o instanceof HardSoftScore(var otherHardScore, var otherSoftScore)}: Kotlin's {@code is} deconstructs
     * nothing, so each bound variable prints as the tested value's component, {@code o.hardScore}, the record being
     * a data class with a property per component (timefold's scores' equals). Nested record patterns recurse. A
     * nested type pattern that is tested ({@link #nestedTests}) binds the component cast to its type,
     * {@code (o.content as String)}.
     */
    static void registerRecordPattern(RecordPattern pattern,
                                      Expression testedExpression, Qualification q) {
        if (pattern.recordType() == null || pattern.patterns() == null || pattern.patterns().isEmpty()) return;
        registerComponents(pattern, record(pattern, testedExpression, q), q);
    }

    /** The tested value as the record: itself where Kotlin smart-casts it, a local or a parameter; else a cast. */
    private static Supplier<OutputBuilder> record(RecordPattern pattern,
                                                                     Expression testedExpression, Qualification q) {
        Expression tested = unwrap(testedExpression);
        boolean smartCast = tested instanceof VariableExpression ve
                            && (ve.variable() instanceof LocalVariable
                                || ve.variable() instanceof ParameterInfo);
        String type = KotlinTypeName.of(pattern.recordType(), q);
        return smartCast ? () -> print(tested, q)
                : () -> new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(operand(PrecedenceEnum.CAST, tested, q))
                .add(SpaceEnum.ONE).add(KotlinKeyword.AS).add(SpaceEnum.ONE).add(new TextImpl(type))
                .add(SymbolEnum.RIGHT_PARENTHESIS);
    }

    private static void registerComponents(RecordPattern pattern,
                                           Supplier<OutputBuilder> record, Qualification q) {
        List<FieldInfo> components = components(pattern);
        if (components == null) return;
        for (int i = 0; i < components.size(); i++) {
            RecordPattern sub = pattern.patterns().get(i);
            if (sub.unnamedPattern()) continue;
            Supplier<OutputBuilder> component = component(record, components.get(i), sub, q);
            if (sub.localVariable() != null) {
                KotlinContext.patternVariable(sub.localVariable(), component);
            } else {
                registerComponents(sub, component, q);
            }
        }
    }

    /**
     * The tests a deconstruction adds to {@code is R}, Kotlin's {@code is} deconstructing nothing: one per nested
     * type pattern that does not match every value of its component, {@code o.content is String}, and one per nested
     * deconstruction, {@code o.content is Box}, followed by its own. None for {@code var x}, {@code _}, or a type
     * the component's is ({@link #covers}): those match null too, which an {@code is} would not.
     */
    static List<OutputBuilder> nestedTests(RecordPattern pattern,
                                           Expression testedExpression, Qualification q) {
        List<OutputBuilder> tests = new ArrayList<>();
        if (pattern.recordType() != null) nestedTests(pattern, record(pattern, testedExpression, q), tests, q);
        return tests;
    }

    private static void nestedTests(RecordPattern pattern,
                                    Supplier<OutputBuilder> record, List<OutputBuilder> tests,
                                    Qualification q) {
        List<FieldInfo> components = components(pattern);
        if (components == null) return;
        for (int i = 0; i < components.size(); i++) {
            RecordPattern sub = pattern.patterns().get(i);
            if (sub.unnamedPattern() || sub.localVariable() != null && covers(sub.parameterizedType(),
                    components.get(i).type())) {
                continue;
            }
            String name = KotlinNames.name(components.get(i).name());
            tests.add(record.get().add(SymbolEnum.DOT).add(new TextImpl(name)).add(KotlinSymbols.binary("is"))
                    .add(new TextImpl(KotlinTypeName.of(sub.parameterizedType().withNullable(
                            NullableState.NONNULL), q))));
            if (sub.recordType() != null) nestedTests(sub, component(record, components.get(i), sub, q), tests, q);
        }
    }

    /** The record's components, one per nested pattern; null when they do not line up. */
    private static List<FieldInfo> components(
            RecordPattern pattern) {
        TypeInfo recordType = pattern.recordType() == null ? null : pattern.recordType().typeInfo();
        if (recordType == null || pattern.patterns() == null) return null;
        List<FieldInfo> components = recordType.fields().stream()
                .filter(f -> !f.isStatic() && !f.isSynthetic()).toList();
        return components.size() == pattern.patterns().size() ? components : null;
    }

    /** {@code o.content}, cast to the nested pattern's type where that is narrower: {@code (o.content as String)}. */
    private static Supplier<OutputBuilder> component(Supplier<OutputBuilder> record,
                                                                        FieldInfo field,
                                                                        RecordPattern sub,
                                                                        Qualification q) {
        String name = KotlinNames.name(field.name());
        Supplier<OutputBuilder> plain = () -> record.get().add(SymbolEnum.DOT).add(new TextImpl(name));
        if (covers(sub.parameterizedType(), field.type())) return plain;
        String type = KotlinTypeName.of(sub.parameterizedType().withNullable(
                NullableState.NONNULL), q);
        return () -> new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(plain.get())
                .add(SpaceEnum.ONE).add(KotlinKeyword.AS).add(SpaceEnum.ONE).add(new TextImpl(type))
                .add(SymbolEnum.RIGHT_PARENTHESIS);
    }

    /**
     * A nested pattern of {@code type} matches every value of a component of type {@code component}: the same type
     * or a supertype of it, Object. A component of a type parameter is taken as covered: what it stands for is not
     * known here, and a test of its erasure could reject what Java's pattern accepts.
     */
    private static boolean covers(ParameterizedType type, ParameterizedType component) {
        if (type == null || component == null || component.isTypeParameter() || type.isTypeParameter()) return true;
        if (type.typeInfo() == null || component.typeInfo() == null) return false;
        if (type.arrays() != component.arrays()) return type.arrays() == 0 && type.typeInfo().isJavaLangObject();
        if (type.typeInfo().equals(component.typeInfo()) || type.typeInfo().isJavaLangObject()) return true;
        return type.arrays() == 0 && component.typeInfo().recursiveSuperTypeStream()
                .anyMatch(t -> t.equals(type.typeInfo()));
    }

    /** As {@link #registerPattern(InstanceOf, Qualification)}, for {@code variable} of {@code type} bound by {@code tested}. */
    static void registerPattern(LocalVariable variable, Expression testedExpression,
                                ParameterizedType testType, Qualification q) {
        Expression tested = unwrap(testedExpression);
        boolean smartCast = tested instanceof VariableExpression ve
                            && (ve.variable() instanceof LocalVariable
                                || ve.variable() instanceof ParameterInfo);
        String type = KotlinTypeName.of(testType, q);
        KotlinContext.patternVariable(variable, smartCast
                ? () -> print(tested, q)
                : () -> new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(operand(PrecedenceEnum.CAST, tested, q))
                .add(SpaceEnum.ONE).add(KotlinKeyword.AS).add(SpaceEnum.ONE).add(new TextImpl(type))
                .add(SymbolEnum.RIGHT_PARENTHESIS));
    }

    private static OutputBuilder notInstanceOf(InstanceOf io, Qualification q) {
        registerPattern(io, q);
        if (io.patternVariable() != null && !nestedTests(io.patternVariable(), io.expression(), q).isEmpty()) {
            // !(o instanceof Box(String s)): !(o is Box && o.content is String)
            OutputBuilder is = new OutputBuilderImpl().add(operand(io.precedence(), io.expression(), q))
                    .add(KotlinSymbols.binary("is")).add(new TextImpl(testType(io, q)));
            return new OutputBuilderImpl().add(SymbolEnum.plusPlusPrefix("!")).add(withNestedTests(is, io, q));
        }
        return new OutputBuilderImpl().add(operand(io.precedence(), io.expression(), q))
                .add(KotlinSymbols.binary("!is")).add(new TextImpl(testType(io, q)));
    }

    // ---------------------------------------------------------------- casts (#105)

    enum Primitive {BOOLEAN, CHAR, BYTE, SHORT, INT, LONG, FLOAT, DOUBLE}

    static Primitive primitive(ParameterizedType pt) {
        if (pt == null || pt.arrays() > 0 || pt.typeInfo() == null) return null;
        return switch (pt.typeInfo().fullyQualifiedName()) {
            case "boolean", "java.lang.Boolean" -> Primitive.BOOLEAN;
            case "char", "java.lang.Character" -> Primitive.CHAR;
            case "byte", "java.lang.Byte" -> Primitive.BYTE;
            case "short", "java.lang.Short" -> Primitive.SHORT;
            case "int", "java.lang.Integer" -> Primitive.INT;
            case "long", "java.lang.Long" -> Primitive.LONG;
            case "float", "java.lang.Float" -> Primitive.FLOAT;
            case "double", "java.lang.Double" -> Primitive.DOUBLE;
            default -> null;
        };
    }

    /**
     * ⛔ #105: a cast between primitive types converts, so it prints as a conversion function. {@code x as Int} on a
     * {@code Long} throws ClassCastException where Java's {@code (int) x} truncates. Narrowing to byte, short or
     * char from a floating type goes through {@code toInt()}, as Java's does (and Kotlin deprecates the direct
     * functions); from char, through {@code code}. A reference cast of a nullable value into a nullable target is to the
     * nullable type.
     */
    private static OutputBuilder cast(Cast cast, boolean nullable, Qualification q) {
        return cast(cast, cast.parameterizedType(), nullable, q);
    }

    /** As Java's cast, to {@code castType}: Java's type with the type argument states of what it initializes. */
    private static OutputBuilder cast(Cast cast, ParameterizedType castType, boolean nullable, Qualification q) {
        if (smartCast(cast)) return print(cast.expression(), q);
        if (KotlinContext.translatingJava() && castType != cast.parameterizedType() && mentionsOutOfScope(castType)) {
            // jenkins's new CopyOnWriteList<>((List) items, true), Descriptor.toMap((Iterable) properties): a raw cast
            // taking the target's arguments, the callee's E or T, which the call cannot name; Java's unchecked
            // conversion erases it to its bound
            KotlinContext.message(KotlinPrintCode.UNCHECKED_CAST, cast, KotlinContext.describe(cast));
            if (classOfClassTypeParameter(castType)) {
                // jenkins's Jobs: new DescriptorList<>((Class) JobProperty.class) into DescriptorList<T>'s Class<T>,
                // whose recursive bound erases to no Class the constructor takes: Kotlin infers the helper's T
                KotlinContext.fileHelper(UNCHECKED_CLASS_DECLARATION);
                return new OutputBuilderImpl().add(new TextImpl("uncheckedClass")).add(SymbolEnum.LEFT_PARENTHESIS)
                        .add(print(cast.expression(), q)).add(SymbolEnum.RIGHT_PARENTHESIS);
            }
            return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS)
                    .add(operand(PrecedenceEnum.CAST, cast.expression(), q)).add(SpaceEnum.ONE).add(KotlinKeyword.AS)
                    .add(SpaceEnum.ONE).add(new TextImpl(outOfScopeErased(castType, q))).add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        Primitive to = primitive(cast.parameterizedType());
        Primitive from = primitive(cast.expression().parameterizedType());
        if (to != null && cast.parameterizedType().isPrimitiveExcludingVoid() && signaturePolymorphic(cast.expression())) {
            // guava's LittleEndianByteArray: (long) HANDLE.get(array, offset). Java types a VarHandle's or
            // MethodHandle's call by its cast; Kotlin's is an Any: unboxed by `as Long`
            return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(print(cast.expression(), q))
                    .add(SpaceEnum.ONE).add(KotlinKeyword.AS).add(SpaceEnum.ONE)
                    .add(new TextImpl(KotlinTypeName.of(cast.parameterizedType(), q))).add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        if (to != null && from != null && cast.parameterizedType().isPrimitiveExcludingVoid()) {
            String conversion = conversion(from, to);
            OutputBuilder receiver = receiver(cast.expression(), q);
            for (String call : conversion.split("\\.")) {
                if (!call.isEmpty()) receiver.add(SymbolEnum.DOT).add(new TextImpl(call));
            }
            return receiver;
        }
        if (KotlinContext.translatingJava() && (unwrap(cast.expression()) instanceof MethodReference
                                                 || unwrap(cast.expression()) instanceof Lambda)
            && castType.typeInfo() != null && castType.typeInfo().isFunctionalInterface() && castType.arrays() == 0
            && !castType.parameters().isEmpty() && castType.parameters().stream().allMatch(p -> p.wildcard() == null)) {
            // (Supplier<ImmutableTable.Builder<R, C, V>>) ImmutableTable.Builder::new: the cast is what types the
            // reference for Java; Kotlin's `{ ImmutableTable.Builder() } as Supplier<…>` infers nothing from it, a SAM
            // constructor does
            String sam = KotlinTypeName.of(castType.withNullable(NullableState.NONNULL), q);
            // a lambda prints its own SAM constructor: this one instead, not a second around it
            if (unwrap(cast.expression()) instanceof Lambda l) return lambda(l, sam, q);
            return new OutputBuilderImpl().add(new TextImpl(sam))
                    .add(SymbolEnum.LEFT_PARENTHESIS).add(print(cast.expression(), q)).add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        // ((Comparable<@Nullable Object>) k1).compareTo(k2) (guava's ForwardingSortedMap): the type-use annotations of
        // the cast's type arguments, as in a class header
        ParameterizedType declared = KotlinTypePrinter.declaredArguments(castType);
        // Java's (String) map.get(k) lets null through, Kotlin's `as String` throws: as String?
        ParameterizedType type = nullable
                ? declared.withNullable(NullableState.NULLABLE)
                : declared;
        String typeName = rawComparable(cast.parameterizedType())
                // ((Comparable) actual).compareTo(expected): Comparable<*> takes nothing, Comparable<Any?> anything,
                // unchecked, as Java's raw type does
                ? "Comparable<Any?>" + (nullable ? "?" : "") : KotlinTypeName.of(type, q);
        // the operand has no expected type of its own: Ordering.natural().reverse() as Comparator<in E> (guava's Sets),
        // Optional.empty() as Optional<T> (Streams)
        OutputBuilder operand = withoutExpectedType(cast.expression(),
                () -> operand(cast.precedence(), cast.expression(), q));
        return new OutputBuilderImpl().add(operand).add(SpaceEnum.ONE)
                .add(KotlinKeyword.AS).add(SpaceEnum.ONE)
                .add(new TextImpl(typeName));
    }

    /**
     * {@code (T) x} where an {@code x instanceof T} that holds here was tested: Kotlin has smart-cast x to T already
     * (kotlinc: "no cast needed"). Only to a type without type arguments or array dimensions, the test's own.
     */
    private static boolean smartCast(Cast cast) {
        if (!KotlinContext.translatingJava() || !(unwrap(cast.expression()) instanceof VariableExpression ve)) return false;
        ParameterizedType known = KotlinSmartCasts.knownType(ve.variable());
        ParameterizedType type = cast.parameterizedType();
        return known != null && type != null && type.typeInfo() != null && type.arrays() == 0
               && type.parameters().isEmpty() && known.arrays() == 0 && known.typeInfo() == type.typeInfo()
               && known.parameters().isEmpty();
    }

    /**
     * The element type, printed, of a parameter of the current method that Kotlin's override signature makes a
     * read-only {@code Collection<E>} ({@link KotlinMappedMembers#overriddenParameterType}: removeAll, retainAll,
     * addAll, containsAll), when {@code e} reads it; null otherwise.
     */
    private static String forcedReadOnlyElement(Expression e, Qualification q) {
        if (!(unwrap(e) instanceof VariableExpression ve) || !(ve.variable() instanceof ParameterInfo pi)) return null;
        MethodInfo current = KotlinContext.currentMethod();
        if (current == null || pi.methodInfo() != current) return null;
        ParameterizedType t = KotlinMappedMembers.overriddenParameterType(current, pi.index());
        if (t == null || t.typeInfo() == null || !"java.util.Collection".equals(t.typeInfo().fullyQualifiedName())
            || t.parameters().isEmpty()) {
            return null;
        }
        return KotlinTypeName.of(t.parameters().getFirst(), q);
    }

    /**
     * An array index, an Int: Java widens a char, byte or short index ({@code replacements[c]} in guava's escapers),
     * Kotlin does not ({@code replacements[c.code]}).
     */
    private static OutputBuilder arrayIndex(Expression index, Qualification q) {
        Primitive from = primitive(index.parameterizedType());
        if (from != Primitive.CHAR && from != Primitive.BYTE && from != Primitive.SHORT) return print(index, q);
        OutputBuilder receiver = valueOperand(index, q);
        for (String call : conversion(from, Primitive.INT).split("\\.")) {
            if (!call.isEmpty()) receiver.add(SymbolEnum.DOT).add(new TextImpl(call));
        }
        return receiver;
    }

    private static String conversion(Primitive from, Primitive to) {
        if (from == to || to == Primitive.BOOLEAN || from == Primitive.BOOLEAN) return "";
        if (from == Primitive.CHAR) {
            return to == Primitive.INT ? ".code" : ".code" + toFunction(to);
        }
        boolean floating = from == Primitive.FLOAT || from == Primitive.DOUBLE;
        if (to == Primitive.CHAR) {
            return from == Primitive.INT ? ".toChar()" : ".toInt().toChar()";
        }
        if (floating && (to == Primitive.BYTE || to == Primitive.SHORT)) return ".toInt()" + toFunction(to);
        return toFunction(to);
    }

    private static String toFunction(Primitive to) {
        return switch (to) {
            case BYTE -> ".toByte()";
            case SHORT -> ".toShort()";
            case INT -> ".toInt()";
            case LONG -> ".toLong()";
            case FLOAT -> ".toFloat()";
            case DOUBLE -> ".toDouble()";
            case CHAR -> ".toChar()";
            case BOOLEAN -> "";
        };
    }

    // ---------------------------------------------------------------- literals

    static String stringLiteral(String s) {
        return LITERALS.stringLiteral(s);
    }

    static String charLiteral(char c) {
        return LITERALS.charLiteral(c);
    }

    private static String doubleLiteral(double d) {
        return LITERALS.doubleLiteral(d);
    }

    private static String floatLiteral(float f) {
        return LITERALS.floatLiteral(f);
    }

    // ---------------------------------------------------------------- precedence

    private static final Set<String> BOXED_OR_STRING = Set.of("java.lang.Integer",
            "java.lang.Long", "java.lang.Short", "java.lang.Byte", "java.lang.Character", "java.lang.Boolean",
            "java.lang.String");
    private static final Map<String, String> BOX = Map.of("int", "java.lang.Integer",
            "long", "java.lang.Long", "short", "java.lang.Short", "byte", "java.lang.Byte", "char",
            "java.lang.Character", "boolean", "java.lang.Boolean", "double", "java.lang.Double",
            "float", "java.lang.Float");
    // what a boxed type or String may be compared with in Kotlin, besides itself
    private static final Set<String> SUPERTYPES_OF_BOXED = Set.of("java.lang.Object",
            "java.lang.Number", "java.lang.Comparable", "java.io.Serializable", "java.lang.CharSequence");

    /**
     * {@code Objects.equals(a, b)} and {@code a.equals(b)} as Kotlin's {@code a == b}, which is
     * {@code a?.equals(b) ?: (b === null)} (CodeLaser/maddi#140, item 1). The two operands, or null where that does
     * not hold or does not compile:
     * <ul>
     *     <li>{@code a.equals(b)} on an {@code a} Kotlin types nullable throws in Java and not in Kotlin: kept;</li>
     *     <li>{@code super.equals(o)} calls another method than {@code ==}: kept;</li>
     *     <li>Double and Float: on non-null floating-point types {@code ==} compares as IEEE does ({@code NaN != NaN},
     *     {@code 0.0 == -0.0}), equals does not: kept;</li>
     *     <li>{@code ==} does not compile between incompatible types ({@code Int == Long}), nor is it wanted on
     *     arrays: kept.</li>
     * </ul>
     */
    private static Expression[] equality(MethodCall mc) {
        if (!KotlinContext.translatingJava() || !"equals".equals(mc.methodInfo().name())) return null;
        List<Expression> args = mc.parameterExpressions();
        Expression a, b;
        if (mc.methodInfo().isStatic() && args.size() == 2
            && "java.util.Objects".equals(mc.methodInfo().typeInfo().fullyQualifiedName())) {
            a = args.get(0);
            b = args.get(1);
        } else if (!mc.methodInfo().isStatic() && args.size() == 1 && mc.object() != null && !mc.objectIsImplicit()
                   && mc.methodInfo().parameters().getFirst().parameterizedType().isJavaLangObject()
                   && !(unwrap(mc.object()) instanceof VariableExpression ve && ve.variable() instanceof This t
                        && t.writeSuper())
                   && !(unwrap(mc.object()) instanceof TypeExpression)
                   && !KotlinNullability.nullableInKotlin(mc.object())) {
            a = mc.object();
            b = args.getFirst();
        } else {
            return null;
        }
        return comparableInKotlin(a.parameterizedType(), b.parameterizedType()) ? new Expression[]{a, b} : null;
    }

    private static boolean comparableInKotlin(ParameterizedType a, ParameterizedType b) {
        if (a.arrays() > 0 || b.arrays() > 0) return false;
        String na = boxedName(a), nb = boxedName(b);
        if ("java.lang.Double".equals(na) || "java.lang.Float".equals(na) || "java.lang.Double".equals(nb)
            || "java.lang.Float".equals(nb)) {
            return false;
        }
        if (na == null || nb == null || na.equals(nb)) return true;
        if (BOXED_OR_STRING.contains(na)) return SUPERTYPES_OF_BOXED.contains(nb);
        if (BOXED_OR_STRING.contains(nb)) return SUPERTYPES_OF_BOXED.contains(na);
        TypeInfo ta = a.typeInfo(), tb = b.typeInfo();
        return ta == null || tb == null || ta.isInterface() || tb.isInterface()
               || "java.lang.Object".equals(na) || "java.lang.Object".equals(nb)
               || ta.recursiveSuperTypeStream().anyMatch(tb::equals) || tb.recursiveSuperTypeStream().anyMatch(ta::equals);
    }

    // the fully qualified name, boxed; null for a type parameter
    private static String boxedName(ParameterizedType type) {
        if (type.typeInfo() == null) return null;
        String fqn = type.typeInfo().fullyQualifiedName();
        return BOX.getOrDefault(fqn, fqn);
    }

    private static OutputBuilder equality(Expression[] operands, String operator, Qualification q) {
        return new OutputBuilderImpl().add(operand(PrecedenceEnum.EQUALITY, operands[0], q))
                .add(KotlinSymbols.binary(operator)).add(operand(PrecedenceEnum.EQUALITY, operands[1], q));
    }

    // x != null ? x : d is x ?: d, x != null ? x.m() : null is x?.m() (KotlinNullCheckShapes); otherwise an if
    private static OutputBuilder inlineConditional(InlineConditional ic, Qualification q) {
        KotlinNullCheckShapes.Elvis elvis = KotlinNullCheckShapes.elvis(ic);
        if (elvis != null) return elvis(elvis, print(elvis.otherwise(), q), q);
        KotlinNullCheckShapes.SafeCall safeCall = KotlinNullCheckShapes.safeCall(ic);
        if (safeCall != null) {
            OutputBuilder printed = KotlinNullability.withSafeReceiver(safeCall.receiver(),
                    () -> print(safeCall.call(), q));
            if (printed != null) return printed;
        }
        KotlinNullCheckShapes.Let let = KotlinNullCheckShapes.let(ic);
        if (let != null) {
            return let(let, ic, () -> print(let.body(), q),
                    let.otherwise() == null ? null : () -> print(let.otherwise(), q), q);
        }
        return new OutputBuilderImpl()
                .add(KotlinKeyword.IF).add(SpaceEnum.ONE).add(SymbolEnum.LEFT_PARENTHESIS)
                .add(condition(ic, q)).add(SymbolEnum.RIGHT_PARENTHESIS).add(SpaceEnum.ONE)
                .add(KotlinSmartCasts.withTypes(KotlinSmartCasts.whenTrue(ic.condition()),
                        () -> branch(ic.ifTrue(), () -> print(ic.ifTrue(), q), q))).add(SpaceEnum.ONE)
                .add(KotlinKeyword.ELSE).add(SpaceEnum.ONE)
                .add(KotlinSmartCasts.withTypes(KotlinSmartCasts.whenFalse(ic.condition()),
                        () -> branch(ic.ifFalse(), () -> print(ic.ifFalse(), q), q)));
    }

    /**
     * {@code x?.let { body }} (#164): the body printed with x as {@code it}, known non-null there as in the
     * conditional's branch.
     */
    private static OutputBuilder let(KotlinNullCheckShapes.Let let, InlineConditional ic,
                                     Supplier<OutputBuilder> body, Supplier<OutputBuilder> otherwise,
                                     Qualification q) {
        KotlinSmartCasts.Facts nonNull = let.bodyWhenTrue()
                ? KotlinSmartCasts.whenTrue(ic.condition()) : KotlinSmartCasts.whenFalse(ic.condition());
        OutputBuilder printedBody = KotlinContext.withPatternVariable(let.variable().variable(),
                () -> new OutputBuilderImpl().add(new TextImpl("it")),
                () -> KotlinSmartCasts.withTypes(nonNull, body));
        OutputBuilder b = new OutputBuilderImpl().add(print(let.variable(), q))
                .add(new SymbolEnum("?.", SpaceEnum.NO_SPACE_SPLIT_ALLOWED, SpaceEnum.NONE, null))
                .add(new TextImpl("let")).add(SpaceEnum.ONE).add(SymbolEnum.LEFT_BRACE).add(SpaceEnum.ONE)
                .add(printedBody).add(SpaceEnum.ONE).add(SymbolEnum.RIGHT_BRACE);
        if (otherwise == null) return b;
        // x?.let { f(it) } ?: d (#164); d in parentheses when it binds looser than '+', as in elvis()
        Expression right = unwrap(let.otherwise());
        boolean bare = !PrecedenceEnum.ADDITIVE.greaterThan(right.precedence())
                       && !(right instanceof MethodCall mc && equality(mc) != null);
        OutputBuilder printed = otherwise.get();
        return b.add(SymbolEnum.binaryOperator("?:")).add(bare ? printed : new OutputBuilderImpl()
                .add(SymbolEnum.LEFT_PARENTHESIS).add(printed).add(SymbolEnum.RIGHT_PARENTHESIS));
    }

    // the right operand in parentheses when it binds looser than '+': '?:' binds tighter than comparison, equality,
    // && and ||, and looser than arithmetic, ranges, infix calls and 'as'
    private static OutputBuilder elvis(KotlinNullCheckShapes.Elvis elvis, OutputBuilder otherwise, Qualification q) {
        Expression right = unwrap(elvis.otherwise());
        boolean bare = !PrecedenceEnum.ADDITIVE.greaterThan(right.precedence())
                       && !(right instanceof MethodCall mc && equality(mc) != null);
        OutputBuilder rightPrinted = bare ? otherwise : new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS)
                .add(otherwise).add(SymbolEnum.RIGHT_PARENTHESIS);
        return new OutputBuilderImpl().add(print(elvis.value(), q)).add(SymbolEnum.binaryOperator("?:"))
                .add(rightPrinted);
    }

    /** True when this desugared inline conditional was a Kotlin elvis, marked in {@link DetailedSources}. */
    private static boolean isElvis(InlineConditional ic) {
        Source source = ic.source();
        return source != null && source.detailedSources() != null
               && source.detailedSources().detail(DetailedSources.NULL_COALESCING) != null;
    }

    static Expression unwrap(Expression e) {
        return CstQueries.unwrap(e);
    }

    /** Recurse into an operand, parenthesising when the enclosing operator binds tighter (as the Java printer does). */
    static OutputBuilder operand(Precedence precedence, Expression e,
                                 Qualification q) {
        OutputBuilder inner = print(e, q);
        // a call printed as a == b binds as == does
        Precedence own = unwrap(e) instanceof MethodCall mc
                                                               && equality(mc) != null ? PrecedenceEnum.EQUALITY
                : e.precedence();
        if (precedence.greaterThan(own) || needsParenthesesInKotlin(e)) {
            return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(inner).add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        return inner;
    }

    /** A form whose Kotlin precedence is lower than its Java one: an infix function, an assignment's {@code also}. */
    private static boolean needsParenthesesInKotlin(Expression e) {
        return e instanceof BinaryOperator bo && bo.operator() != null && INFIX.containsKey(bo.operator().name())
               || e instanceof Lambda || e instanceof InlineConditional;
    }

    /** The receiver of {@code .member}: anything but an atom is enclosed. */
    static OutputBuilder receiver(Expression e, Qualification q) {
        return atomic(e, q);
    }

    private static OutputBuilder atomic(Expression e, Qualification q) {
        OutputBuilder inner = print(e, q);
        if (isAtom(e)) return inner;
        return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(inner).add(SymbolEnum.RIGHT_PARENTHESIS);
    }

    private static boolean isAtom(Expression e) {
        return switch (e) {
            case VariableExpression ve -> true;
            case MethodCall mc -> true;
            case EnclosedExpression ee -> true;
            case ArrayLength al -> true;
            case ClassExpression ce -> true;
            case TypeExpression te -> true;
            case StringConstant sc -> true;
            case CharConstant cc -> true;
            case BooleanConstant bc -> true;
            case NullConstant nc -> true;
            case IntConstant ic -> ic.constant() >= 0;
            case LongConstant lc -> lc.constant() >= 0;
            case ConstructorCall cc -> cc.anonymousClass() == null;
            default -> e.precedence() == PrecedenceEnum.TOP || e.precedence() == PrecedenceEnum.ACCESS;
        };
    }
}
