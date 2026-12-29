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
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
import io.codelaser.maddi.cst.api.info.OverloadedOperator;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.PropertyInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.info.TypeParameter;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.statement.ExpressionAsStatement;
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
import io.codelaser.maddi.cst.impl.output.*;
import io.codelaser.maddi.cst.print.translate.CstQueries;
import io.codelaser.maddi.cst.print.translate.CstSupertypes;
import io.codelaser.maddi.cst.print.translate.Emission;
import io.codelaser.maddi.cst.print.translate.Literals;

/**
 * Prints an {@link Expression} as C#. Every expression form is printed here, recursively, so that a Java-only form
 * nested anywhere is translated too; only a form this class does not know falls back to the Java
 * {@link Expression#print}, with a {@link CSharpPrintCode#JAVA_FALLBACK} message.
 * <p>
 * C#'s operators and their precedence are Java's, so most expressions print as they do in Java. Where they differ:
 * <ul>
 *   <li>{@code x instanceof T} is {@code x is T}, and {@code !(x instanceof T)} is {@code x is not T};</li>
 *   <li>{@code ==} between two Strings is Java's identity comparison; C#'s {@code ==} compares their contents, so it
 *   is {@code object.ReferenceEquals(a, b)}, as is {@code ==} on a type parameter's value, which C# does not
 *   allow;</li>
 *   <li>a lambda is {@code (a, b) => …}; a method reference is a method group ({@code Owner.Method},
 *   {@code receiver.Method}) or, for an unbound receiver or a constructor, a lambda;</li>
 *   <li>{@code X.class} is {@code typeof(X)}; {@code super.m()} is {@code base.M()}; an array's {@code length} is
 *   {@code Length};</li>
 *   <li>a diamond {@code new ArrayList<>()} has its type arguments written out.</li>
 * </ul>
 */
public final class CSharpExpressionPrinter {

    // U+2028 and U+2029 end a line in C# source, inside a literal too (CS1010): escaped, as the controls are
    private static final Literals LITERALS = new Literals("double", "float", "NaN", "PositiveInfinity",
            "NegativeInfinity", Map.of('\f', "\\f", '\0', "\\0", '\u2028', "\\u2028", '\u2029', "\\u2029"));

    private CSharpExpressionPrinter() {
    }

    /**
     * An expression whose value is not used: an expression statement, a for-loop update. A call of a JDK method may
     * then have its idiomatic form ({@code map[k] = v} for {@code map.put(k, v)}, see {@link CSharpBcl}).
     */
    public static OutputBuilder printStatement(Expression e, Qualification q) {
        if (!CSharpContext.printing()) return CSharpContext.scoped(CSharpProgram.NONE, () -> printStatement(e, q));
        if (e instanceof MethodCall mc) {
            OutputBuilder call = methodCall(mc, q, true);
            // s.length(); is s.Length, which is no statement in C# (CS0201): a discard keeps the evaluation, and its
            // NullPointerException
            return mc.methodInfo().isVoid() || validStatement(call.toString()) ? call
                    : new OutputBuilderImpl().add(text("_")).add(SymbolEnum.assignment("=")).add(call);
        }
        return print(e, q);
    }

    /** The index of the parenthesis that closes {@code t}'s first; -1 when none. */
    private static int matching(String t) {
        int depth = 0;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c == '(') depth++;
            else if (c == ')' && --depth == 0) return i;
        }
        return -1;
    }

    /** A call, an assignment, an increment: what C# takes as an expression statement. */
    private static boolean validStatement(String printed) {
        String t = printed.strip();
        if (t.endsWith(")")) {
            if (!t.startsWith("(")) return true;
            // (a ? b : c).Add(x) is a call; (int) x.Y() a cast, (x) a parenthesized value, neither
            int close = matching(t);
            if (close > 0 && close + 1 < t.length() && ".[(?".indexOf(t.charAt(close + 1)) >= 0) return true;
        }
        int depth = 0;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c == '(' || c == '[' || c == '{') depth++;
            else if (c == ')' || c == ']' || c == '}') depth--;
            else if (depth == 0 && c == '=' && i > 0 && i + 1 < t.length() && t.charAt(i + 1) != '='
                     && "=!<>".indexOf(t.charAt(i - 1)) < 0) {
                return true;
            }
        }
        return t.endsWith("++") || t.endsWith("--") || t.startsWith("++") || t.startsWith("--")
               || t.startsWith("new ") || t.startsWith("await ");
    }

    public static OutputBuilder print(Expression e, Qualification q) {
        if (!CSharpContext.printing()) return CSharpContext.scoped(CSharpProgram.NONE, () -> print(e, q));
        return switch (e) {
            case ConstructorCall cc -> constructorCall(cc, q);
            // &x, a pointer to a variable, in an unsafe context (maddi#239)
            case AddressOf ao -> new OutputBuilderImpl().add(text("&")).add(SpaceEnum.NONE)
                    .add(operand(ao.precedence(), ao.expression(), q));
            // await e, in an async method (maddi#239)
            case AwaitExpression ae -> new OutputBuilderImpl().add(text("await")).add(SpaceEnum.ONE)
                    .add(operand(ae.precedence(), ae.expression(), q));
            case Cast cast -> cast(cast, q);
            case InstanceOf io -> instanceOf(io, false, q);
            case InlineConditional ic when nullSafe(ic) != null -> nullSafe(ic, q);
            case InlineConditional ic when coalescing(ic) -> new OutputBuilderImpl()
                    .add(operand(PrecedenceEnum.LOGICAL_OR, ic.ifFalse(), q)).add(SymbolEnum.binaryOperator("??"))
                    .add(operand(PrecedenceEnum.LOGICAL_OR, ic.ifTrue(), q));
            case InlineConditional ic -> new OutputBuilderImpl().add(booleanOperand(ic.precedence(), ic.condition(), q))
                    .add(SymbolEnum.QUESTION_MARK).add(conditionalBranch(ic, ic.ifTrue(), q))
                    .add(SymbolEnum.COLON).add(conditionalBranch(ic, ic.ifFalse(), q));
            case MethodCall mc -> methodCall(mc, q, false);
            case MethodReference mr -> adapted(mr.parameterizedType(), methodReference(mr, q), q);
            case SwitchExpression se -> CSharpStatementPrinter.switchExpression(se, q);
            case Lambda lambda -> adapted(lambda.concreteFunctionalType(), lambda(lambda, q), q);
            case Assignment a -> assignment(a, q);
            case Negation neg -> negation(neg, q);
            case BitwiseNegation bn -> new OutputBuilderImpl().add(SymbolEnum.plusPlusPrefix("~"))
                    .add(operand(bn.precedence(), bn.expression(), q));
            case BinaryOperator bo when bo.operator() != null -> binaryOperator(bo, q);
            case And and -> and.expressions().stream().map(x -> booleanOperand(and.precedence(), x, q))
                    .collect(OutputBuilderImpl.joining(SymbolEnum.LOGICAL_AND));
            case Or or -> or.expressions().stream().map(x -> booleanOperand(or.precedence(), x, q))
                    .collect(OutputBuilderImpl.joining(SymbolEnum.LOGICAL_OR));
            // !(x instanceof T) is x is not T
            case UnaryOperator uo when "!".equals(uo.operator().name())
                                       && unwrap(uo.expression()) instanceof InstanceOf io -> instanceOf(io, true, q);
            case UnaryOperator uo when "!".equals(uo.operator().name()) -> new OutputBuilderImpl()
                    .add(SymbolEnum.UNARY_BOOLEAN_NOT).add(booleanOperand(uo.precedence(), uo.expression(), q));
            case UnaryOperator uo -> new OutputBuilderImpl().add(SymbolEnum.plusPlusPrefix(uo.operator().name()))
                    .add(operand(uo.precedence(), uo.expression(), q));
            case EnclosedExpression ee -> new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS)
                    .add(print(ee.inner(), q)).add(SymbolEnum.RIGHT_PARENTHESIS);
            // the backing field in its property's accessor: C# 14's field (maddi#239)
            case VariableExpression ve when ve.variable() instanceof FieldReference fr
                                            && CSharpContext.isFieldKeyword(fr.fieldInfo()) -> text("field");
            // a field access is where the facts about its scope are asked for, as at a call
            case VariableExpression ve when ve.variable() instanceof FieldReference fr && fr.scope() != null ->
                    inCall(ve, () -> variable(ve.variable(), q));
            case VariableExpression ve -> variable(ve.variable(), q);
            case ArrayLength al -> new OutputBuilderImpl().add(CSharpNullability.dereferenced(al.scope(), q)).add(SymbolEnum.DOT)
                    .add(text("Length"));
            case ArrayInitializer ai -> arrayInitializer(ai, ai.parameterizedType(), q);
            case ClassExpression ce -> text("typeof(" + typeOfArgument(ce.type(), q) + ")");
            case TypeExpression te -> text(CSharpTypeName.inExpression(te.parameterizedType(), q));
            case StringConstant sc -> text(stringLiteral(sc.constant()));
            case CharConstant cc -> text(charLiteral(cc.constant()));
            case BooleanConstant bc -> text(Boolean.toString(bc.constant()));
            case NullConstant nc -> text("null");
            case IntConstant ic -> text(Integer.toString(ic.constant()));
            case LongConstant lc -> text(lc.constant() + "L");
            case ShortConstant sc -> text(Short.toString(sc.constant()));
            case ByteConstant bc -> text(Integer.toString(CSharpTypeName.byteValue(bc.constant())));
            case DoubleConstant dc -> text(doubleLiteral(dc.constant()));
            case FloatConstant fc -> text(floatLiteral(fc.constant()));
            case CommaExpression ce -> ce.expressions().stream().map(x -> print(x, q))
                    .collect(OutputBuilderImpl.joining(SymbolEnum.COMMA));
            default -> {
                CSharpContext.message(CSharpPrintCode.JAVA_FALLBACK, e, e.getClass().getSimpleName());
                yield e.print(q);
            }
        };
    }

    /**
     * {@code (T) x}. C# casts to a type parameter, or a type of one, only from object, an interface or a type of type
     * parameters: {@code (T) this} in a self-typed builder is {@code (T) (object) this}.
     */
    private static OutputBuilder cast(Cast cast, Qualification q) {
        // an unsigned literal, the constant's bits as the unsigned type (maddi#239): 2147483648u, 30399299632234496ul
        String unsignedLiteral = unsignedLiteral(cast);
        if (unsignedLiteral != null) return text(unsignedLiteral);
        // (int) 3.9e10, (long) Double.NaN: Java's saturated value, where C#'s constant conversion is unspecified
        String literal = CSharpConstants.floatingToIntegral(cast);
        if (literal != null) {
            return literal.startsWith("-") || literal.contains(" ") ? parenthesized(text(literal)) : text(literal);
        }
        // (byte) 200: Java narrows a constant, C# rejects it (CS0221)
        if (CSharpConstants.narrowingOverflow(cast)) return unchecked(plainCast(cast, q));
        return plainCast(cast, q);
    }

    private static OutputBuilder plainCast(Cast cast, Qualification q) {
        // (Function<A, Object>) mapping of a Function<Object, Object>: no cast C# has, the value wrapped
        Supplier<OutputBuilder> delegateCast = delegateCast(cast.expression(), unwrap(cast.expression()), cast.parameterizedType(), q);
        if (delegateCast != null) return delegateCast.get();
        // a value that may be null keeps its null through a reference cast, in C# as in Java: (T?) x (CS8600)
        // (AiMessage) null, which picks an overload, is (AiMessage?) null
        boolean nullConstant = unwrap(cast.expression()) instanceof NullConstant
                               && CSharpContext.program().facts().nullabilityAnalysed();
        boolean nullable = nullConstant || CSharpNullability.mayBeNull(cast.expression());
        ParameterizedType source = cast.expression().parameterizedType();
        if (source != null && otherArguments(source, cast.parameterizedType()) && libraryList(cast.parameterizedType())) {
            // (List<Entity_>) entities of a List<Object>, which .NET's List<object> is, no List<Entity_>: the list
            // where it is one, else a copy
            CSharpContext.using(CSharpCompat.NAMESPACE);
            return new OutputBuilderImpl().add(text("JavaCollections.UncheckedList<"
                            + CSharpTypeName.argument(cast.parameterizedType().parameters().getFirst(), q) + ">"))
                    .add(SymbolEnum.LEFT_PARENTHESIS).add(print(cast.expression(), q)).add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        String own = CSharpWildcardInterfaces.ownUse(cast.parameterizedType(), q);
        ParameterizedType castType = Objects.requireNonNullElse(wildcardCastArguments(cast), cast.parameterizedType());
        String type = own != null ? (nullable ? own + "?" : own)
                : nullable ? CSharpTypeName.declared(castType, false, NullableState.NULLABLE, q)
                : CSharpTypeName.of(castType, q);
        OutputBuilder b = new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS)
                .add(text(type)).add(SymbolEnum.RIGHT_PARENTHESIS_AFTER_CAST);
        ParameterizedType from = cast.expression().parameterizedType();
        ParameterizedType to = cast.parameterizedType();
        if (from != null && ((to.isTypeParameter() && to.arrays() == 0 && !from.isTypeParameter()
                              || CstQueries.mentionsTypeParameter(to) && !CstQueries.mentionsTypeParameter(from))
                             && !from.isJavaLangObject() && !csharpInterface(from)
                             || otherArguments(from, to))) {
            // object? where the value may be null, as the outer cast's type is (CS8600)
            boolean nullableObject = nullable && CSharpContext.program().facts().nullabilityAnalysed();
            b.add(SymbolEnum.LEFT_PARENTHESIS).add(text(nullableObject ? "object?" : "object"))
                    .add(SymbolEnum.RIGHT_PARENTHESIS_AFTER_CAST);
        }
        OutputBuilder operand = operand(cast.precedence(), cast.expression(), q);
        // (SByteEnum) (-123): C# reads (SByteEnum) -123 as a subtraction (CS0075, FluentValidation's EnumValidatorTests)
        if (unwrap(cast.expression()) instanceof ConstantExpression<?> c && !(c instanceof NullConstant) && negative(c)) {
            operand = parenthesized(operand);
        }
        // a method's own type parameter has no T?: the null goes through (T) x! as it does through Java's cast
        boolean asserted = nullable && CSharpNullability.toMethodTypeParameter(cast);
        return b.add(asserted ? CSharpNullability.asserted(cast.expression(), operand) : operand);
    }

    /**
     * A type C# has as an interface, from which it casts to anything: a translated interface, or a library interface
     * mapped to one ({@code Map} is {@code IDictionary}), not to a class ({@code List} is {@code List<T>}). A
     * functional interface C# has as a delegate casts as a class does.
     */
    private static boolean csharpInterface(ParameterizedType t) {
        TypeInfo ti = t.typeInfo();
        if (ti == null || t.arrays() != 0 || !ti.isInterface() || CSharpContext.program().delegate(ti)
            || CSharpTypeName.libraryDelegate(ti)) {
            return false;
        }
        LibraryMapping.TypeMapping mapping = CSharpNames.translated(ti) ? null : CSharpContext.libraries().type(ti);
        return mapping == null || mapping.isInterface();
    }

    /** A JDK list C# has as its {@code List<T>}: {@code List}, {@code ArrayList}, {@code LinkedList}. */
    private static boolean libraryList(ParameterizedType t) {
        TypeInfo ti = t.typeInfo();
        if (ti == null || t.arrays() != 0 || t.parameters().size() != 1 || CSharpNames.translated(ti)) return false;
        LibraryMapping.TypeMapping mapping = CSharpContext.libraries().type(ti);
        return mapping != null && "List".equals(mapping.name());
    }

    /**
     * Java's unchecked cast between two constructions of one class C# has as a class, {@code (List<Value_>) values}
     * of a {@code List<Object>}, {@code (List<T>) list} of a {@code List<T2>}: C# has no conversion between them, the
     * cast goes through object, as it holds at run time where the value is the target's construction.
     */
    private static boolean otherArguments(ParameterizedType from, ParameterizedType to) {
        return from.arrays() == 0 && to.arrays() == 0 && from.typeInfo() != null && from.typeInfo().equals(to.typeInfo())
               && !from.parameters().isEmpty() && to.parameters().size() == from.parameters().size()
               && !from.parameters().equals(to.parameters()) && !csharpInterface(from)
               && !CSharpWildcardInterfaces.isWildcardUse(from) && !CSharpWildcardInterfaces.isWildcardUse(to)
               && !CSharpContext.program().delegate(from.typeInfo()) && !CSharpTypeName.libraryDelegate(from.typeInfo());
    }

    /**
     * A cast to a wildcard type of an operand that has the arguments, {@code (ListVariableDescriptor<?>) descriptor}
     * of a {@code GenuineVariableDescriptor<Solution_>}: the wildcards take the operand's arguments as the cast's
     * type extends the operand's, {@code (ListVariableDescriptor<Solution_>)}, where C#'s {@code <object>} converts
     * to nothing. Null when the cast has no unbound wildcard, the type has a wildcard interface for it, or the
     * operand does not determine the arguments.
     */
    private static ParameterizedType wildcardCastArguments(Cast cast) {
        ParameterizedType to = cast.parameterizedType();
        ParameterizedType from = cast.expression().parameterizedType();
        TypeInfo target = to.typeInfo();
        if (target == null || to.arrays() != 0 || from == null || from.arrays() != 0 || from.typeInfo() == null
            || from.parameters().isEmpty() || !CSharpNames.translated(target)
            || to.parameters().size() != target.typeParameters().size()
            || to.parameters().stream().noneMatch(a -> a.wildcard() != null && a.wildcard().isUnbound())
            || CSharpWildcardInterfaces.isWildcardUse(to)) {
            return null;
        }
        ParameterizedType asOperand = target.equals(from.typeInfo()) ? target.asParameterizedType()
                : CstSupertypes.asSeen(target, from.typeInfo());
        if (asOperand == null) return null;
        Map<TypeParameter, ParameterizedType> inferred = new HashMap<>();
        match(asOperand, from, target.typeParameters(), inferred);
        List<ParameterizedType> arguments = new ArrayList<>();
        for (int i = 0; i < to.parameters().size(); i++) {
            ParameterizedType a = to.parameters().get(i);
            if (a.wildcard() == null || !a.wildcard().isUnbound()) {
                arguments.add(a);
                continue;
            }
            ParameterizedType t = inferred.get(target.typeParameters().get(i));
            if (t == null || t.wildcard() != null || !writable(t, List.of())) return null;
            arguments.add(t);
        }
        return to.withParameters(arguments);
    }

    /** A default method of a translated interface, called on a class (this, or a class-typed receiver). */
    private static boolean defaultThroughClass(MethodInfo method, Expression object, boolean implicit) {
        if (method.isStatic() || !method.isDefault() || !method.typeInfo().isInterface()
            || !CSharpNames.translated(method.typeInfo()) || CSharpContext.program().delegate(method.typeInfo())) {
            return false;
        }
        TypeInfo receiverType;
        if (object == null || implicit || object instanceof VariableExpression ve && ve.variable() instanceof This) {
            receiverType = CSharpContext.currentType();
        } else {
            ParameterizedType t = object.parameterizedType();
            // a wildcard use is its wildcard interface, which declares the method itself
            if (t != null && t.arrays() == 0 && CSharpWildcardInterfaces.isWildcardUse(t)) return false;
            receiverType = t == null ? null : t.typeInfo();
        }
        return receiverType != null && !receiverType.isInterface() && !receiverType.equals(method.typeInfo());
    }

    /** The interface as the receiver's type implements it, with its type arguments. */
    private static String interfaceType(TypeInfo owner, Expression object, Qualification q) {
        boolean self = object == null || object instanceof VariableExpression ve && ve.variable() instanceof This;
        if (!self && object.parameterizedType() != null && object.parameterizedType().arrays() == 0) {
            // a receiver with its own arguments, a captured AndThen<TS, TRC>: the interface as it has them
            String captured = capturedInterfaceType(owner, object, q);
            if (captured != null) return captured;
            ParameterizedType seen = CstSupertypes.asSeen(object.parameterizedType(), owner);
            if (seen != null && seen.parameters().stream().allMatch(a -> a.wildcard() == null)
                && writable(seen, List.of())) {
                return CSharpTypeName.of(seen, q);
            }
        }
        TypeInfo start = self ? CSharpContext.currentType() : object.parameterizedType().typeInfo();
        Deque<TypeInfo> todo = new ArrayDeque<>(List.of(start));
        Set<TypeInfo> seen = new HashSet<>();
        while (!todo.isEmpty()) {
            TypeInfo t = todo.pop();
            if (!seen.add(t)) continue;
            for (ParameterizedType i : t.interfacesImplemented()) {
                if (owner.equals(i.typeInfo())) return CSharpTypeName.of(i, q);
                if (i.typeInfo() != null) todo.push(i.typeInfo());
            }
            if (t.parentClass() != null && t.parentClass().typeInfo() != null) todo.push(t.parentClass().typeInfo());
        }
        return CSharpTypeName.nameInExpression(owner, q);
    }

    /**
     * The interface {@code owner} as a captured parameter's type implements it, {@code IColl<TS, TRC>} for an
     * {@code AndThen<TS, TRC> a} captured from {@code AndThen<?, ?>}: the class's arguments to the interface are its
     * own type parameters, each the parameter's argument at that position, a captured wildcard by its name. Null
     * when the receiver is no captured parameter, or the arguments are not as plain as that.
     */
    private static String capturedInterfaceType(TypeInfo owner, Expression object, Qualification q) {
        MethodInfo method = CSharpContext.currentMethod();
        if (method == null || !(unwrap(object) instanceof VariableExpression ve) || !(ve.variable() instanceof ParameterInfo pi)
            || pi.methodInfo() != method || !CSharpWildcards.capturedParameter(method, pi.index())) {
            return null;
        }
        ParameterizedType pt = pi.parameterizedType();
        TypeInfo t = pt.typeInfo();
        List<String> names = CSharpWildcards.captured(method, q).names().get(pi.index());
        if (t == null || names == null || pt.parameters().size() != t.typeParameters().size()) return null;
        ParameterizedType asOwner = t.equals(owner) ? t.asParameterizedType() : CstSupertypes.asSeen(t, owner);
        if (asOwner == null) return null;
        List<String> printed = new ArrayList<>();
        for (ParameterizedType a : asOwner.parameters()) {
            if (!a.isTypeParameter() || a.arrays() != 0) return null;
            int i = t.typeParameters().indexOf(a.typeParameter());
            if (i < 0) return null;
            ParameterizedType argument = pt.parameters().get(i);
            if (argument.wildcard() != null) {
                int n = 0;
                for (int k = 0; k < i; k++) if (pt.parameters().get(k).wildcard() != null) n++;
                if (n >= names.size()) return null;
                printed.add(names.get(n));
            } else {
                printed.add(CSharpTypeName.argument(argument, q));
            }
        }
        return CSharpTypeName.name(owner, q) + (printed.isEmpty() ? "" : "<" + String.join(", ", printed) + ">");
    }

    // ---------------------------------------------------------------- variables

    static OutputBuilder variable(Variable v, Qualification q) {
        return switch (v) {
            case This t -> text(thisOrBase(t));
            case FieldReference fr -> fieldReference(fr, q);
            case DependentVariable dv -> new OutputBuilderImpl().add(CSharpNullability.dereferenced(dv.arrayExpression(), q))
                    .add(SymbolEnum.LEFT_BRACKET).add(print(dv.indexExpression(), q)).add(SymbolEnum.RIGHT_BRACKET);
            case ParameterInfo pi when CSharpContext.program().typeToken(pi.methodInfo()) == pi.index() ->
                    text("typeof(" + CSharpNames.typeParameter(pi.methodInfo().typeParameters().getFirst()) + ")");
            default -> text(CSharpContext.local(v.simpleName()));
        };
    }

    /** {@code <Foo>} for a call passing type token {@code Foo.class}; null when the method takes no type token. */
    private static String typeTokenArgument(MethodCall mc, Qualification q) {
        int token = CSharpContext.program().typeToken(mc.methodInfo());
        if (token < 0) return null;
        ParameterizedType type = mc.parameterExpressions().get(token).parameterizedType();
        return "<" + CSharpTypeName.argument(type.parameters().getFirst(), q) + ">";
    }

    /**
     * {@code target}, where {@code e} is a generic call whose result Java infers raw, {@code newInstance(Class<?
     * extends SelectionFilter>)} converted unchecked into a {@code SelectionFilter<Solution_, Move<Solution_>>}: C#
     * prints the call's type arguments ({@link #inferredTypeArguments}) from the target instead of
     * {@code <ISelectionFilter<object, object>>}, which converts to nothing. Null otherwise.
     */
    private static ParameterizedType rawResultTarget(Expression e, ParameterizedType target) {
        if (!(e instanceof MethodCall mc) || target == null || target.arrays() != 0 || target.typeInfo() == null
            || target.parameters().isEmpty() || !writable(target, List.of()) || !mc.typeArguments().isEmpty()) {
            return null;
        }
        MethodInfo method = mc.methodInfo();
        if (method.typeParameters().isEmpty() || !CSharpNames.translated(method.typeInfo())
            || !uninferable(method) && !onlyThroughLambdas(mc)) {
            return null;
        }
        ParameterizedType result = mc.concreteReturnType();
        if (result == null || result.arrays() != 0 || !target.typeInfo().equals(result.typeInfo())
            || !CstQueries.mentionsAny(method.returnType(), method.typeParameters())) {
            return null;
        }
        boolean rawResult = raw(result) || result.parameters().stream().allMatch(ParameterizedType::isJavaLangObject);
        return rawResult ? target : null;
    }

    /** The arguments of a call, without its type token. */
    private static List<Expression> withoutTypeToken(MethodCall mc) {
        int token = CSharpContext.program().typeToken(mc.methodInfo());
        if (token < 0) return mc.parameterExpressions();
        List<Expression> args = new ArrayList<>(mc.parameterExpressions());
        args.remove(token);
        return args;
    }

    private static String thisOrBase(This t) {
        if (t.writeSuper()) return "base";
        // Outer.this in a hoisted anonymous class
        if (t.explicitlyWriteType() != null && t.explicitlyWriteType() != CSharpContext.currentType()
            && CSharpContext.hoistedWithOuter() != null) {
            return "outer";
        }
        // Outer.this in an inner class
        if (t.explicitlyWriteType() != null && t.explicitlyWriteType() != CSharpContext.currentType()) {
            String path = CSharpInner.pathTo(t.explicitlyWriteType());
            if (path != null) return path;
        }
        if (t.explicitlyWriteType() != null && t.explicitlyWriteType() != CSharpContext.currentType()) {
            CSharpContext.message(CSharpPrintCode.OUTER_THIS, null, t.explicitlyWriteType().simpleName() + ".this");
        }
        return "this";
    }

    /** The leading type name of a mapping's value, {@code Encoding} of {@code Encoding.Latin1}. */
    private static final Pattern LEADING_TYPE = Pattern.compile("([A-Z][A-Za-z0-9_]*)\\.");

    private static OutputBuilder fieldReference(FieldReference fr, Qualification q) {
        FieldInfo field = fr.fieldInfo();
        if (CSharpContext.isFieldKeyword(field)) return text("field");
        if (!CSharpNames.translated(field.owner())) {
            LibraryMapping.CodeMapping mapped = CSharpContext.libraries().field(field);
            if (mapped != null) {
                if (mapped.namespace() == null) return text(mapped.value());
                CSharpContext.using(mapped.namespace());
                // Encoding.Latin1 in a class with a property Encoding: the member's, so the type in full (CS1061)
                Matcher type = LEADING_TYPE.matcher(mapped.value());
                return text(type.lookingAt() && CSharpTypeName.memberHides(type.group(1))
                        ? "global::" + mapped.namespace() + "." + mapped.value() : mapped.value());
            }
            CSharpContext.message(CSharpPrintCode.UNMAPPED_JDK, fr.scope() != null ? fr.scope() : null,
                    field.owner().fullyQualifiedName() + "." + field.name());
        }
        String name = CSharpNames.field(field);
        CSharpAnonymous.Hoisted withOuter = CSharpContext.hoistedWithOuter();
        if (withOuter != null && !field.isStatic() && CstQueries.onThis(fr)
            && CSharpNames.foreign(field.owner(), withOuter.type())
            && !(fr.scope() instanceof VariableExpression ve && ve.variable() instanceof This t
                 && t.explicitlyWriteType() != null)) {
            return text("outer." + name);
        }
        // a field of the enclosing instance, in an inner class
        if (!field.isStatic() && fr.isDefaultScope()) {
            String path = CSharpInner.pathTo(field.owner());
            if (path != null) return text(path + "." + name);
        }
        if (fr.isDefaultScope() || fr.scope() == null) {
            // a static import, or an interface's constant, which C# does not bring into the scope of the classes
            // implementing the interface
            if (field.isStatic() && !inScope(field.owner(), CSharpNames.inCompanion(field))) {
                return text(CSharpTypeName.nameInExpression(field.owner(), q) + "." + name);
            }
            // in an initializer printed in a constructor with a parameter of that name
            if (CSharpInner.shadowed(name)) {
                return text((field.isStatic() ? CSharpTypeName.nameInExpression(field.owner(), q) : "this") + "." + name);
            }
            return text(name);
        }
        if (fr.isStatic() && fr.scope() instanceof TypeExpression te) {
            String owner = te.parameterizedType().typeInfo() == field.owner() ? typeScope(te, field, q)
                    : CSharpTypeName.nameInExpression(field.owner(), q);
            return text(owner + "." + name);
        }
        OutputBuilder scope = field.isStatic() ? receiver(fr.scope(), q) : CSharpNullability.dereferenced(fr.scope(), q);
        return new OutputBuilderImpl().add(scope).add(SymbolEnum.DOT).add(text(name));
    }

    /** A call or field access is printed: the per-expression nullability facts are asked for with it. */
    private static OutputBuilder inCall(Expression call, Supplier<OutputBuilder> printer) {
        CSharpContext.pushCall(call);
        try {
            return printer.get();
        } finally {
            CSharpContext.popCall();
        }
    }

    /**
     * C# finds the static members of {@code owner} by their simple names: it is the type being printed, a type it is
     * nested in (in C#: not past a hoisted type), or a superclass of one of those.
     */
    private static boolean inScope(TypeInfo owner, boolean inCompanion) {
        TypeInfo companion = CSharpContext.companion();
        // a companion's members are in scope in the companion only; the companion is a sibling of its type
        if (inCompanion) return owner.equals(companion);
        TypeInfo start = CSharpContext.currentType();
        if (companion != null) start = CSharpNames.hoisted(start) ? null : CstQueries.enclosing(start);
        for (TypeInfo t = start; t != null; t = CSharpNames.hoisted(t) ? null : CstQueries.enclosing(t)) {
            if (CstQueries.classChain(t).contains(owner)) return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- calls

    /** The JDK → BCL rule of a call; null for a call of a translated method, or a JDK method without one. */
    private static LibraryMapping.Rule rule(MethodCall mc) {
        MethodInfo method = mc.methodInfo();
        TypeInfo owner = method.typeInfo();
        if (CSharpNames.translated(owner)) {
            // the implicit values() and valueOf(String) of an enum C# declares as an enum
            if (owner.typeNature().isEnum() && method.isStatic() && CSharpNames.simpleEnum(owner)) {
                String self = CSharpTypeName.name(owner, null);
                if ("values".equals(method.name()) && method.parameters().isEmpty()) {
                    return new LibraryMapping.Rule("Enum.GetValues<" + self + ">()", null, List.of("System"));
                }
                if ("valueOf".equals(method.name()) && method.parameters().size() == 1) {
                    return new LibraryMapping.Rule("Enum.Parse<" + self + ">($1)", null, List.of("System"));
                }
            }
            // a method a mapping removes, whose calls a member rule writes (sharpen's removeMethod with mapMethod:
            // PdfSoundAnnotation.correctWavFile is JavaUtil.CorrectWavFile)
            return CSharpContext.libraries().removes(method) ? CSharpContext.rule(mc) : null;
        }
        return CSharpContext.rule(mc);
    }

    /** Java members whose C# template's result is nullable, though the template is shared ({@code $0[$1]}). */
    private static final Set<String> NULLABLE_MEMBERS = Set.of(
            "com.fasterxml.jackson.databind.JsonNode.get", "java.lang.Object.toString");

    /**
     * Whether C# declares the result of the call {@code mc} nullable, a library's member that the analysis's facts
     * do not know: {@code object.ToString()}'s {@code string?}, {@code node["k"]}'s {@code JsonNode?}, a rule's
     * ({@link LibraryMapping.Rule#nullableResult}).
     */
    static boolean nullableResult(MethodCall mc) {
        MethodInfo method = mc.methodInfo();
        if (method.isVoid() || method.returnType().isPrimitiveExcludingVoid()) return false;
        if (NULLABLE_MEMBERS.contains(method.typeInfo().fullyQualifiedName() + "." + method.name())) return true;
        LibraryMapping.Rule rule = rule(mc);
        return rule != null && rule.value() != null && rule.nullableResult();
    }

    /** A call whose C# form is not an atom ({@code list.Count == 0}): in parentheses as an operand or a receiver. */
    private static boolean nonAtomicCall(Expression e) {
        if (!(e instanceof MethodCall mc)) return false;
        if (operatorCall(mc.methodInfo())) return true; // a + b, (T) x
        if (rule(mc) instanceof LibraryMapping.Rule r) {
            // Arrays.stream(a) is a itself: as atomic as a, not Objects.requireNonNull(a)'s a ?? throw …
            Expression passed = passedThrough(mc, r);
            if (passed != null) return !atomic(passed);
            if (!r.atomic()) return true;
        }
        return erasedResultCast(mc);
    }

    /** The argument or receiver a rule's template is, {@code $1}; null for any other template. */
    private static Expression passedThrough(MethodCall mc, LibraryMapping.Rule r) {
        String value = r.value();
        if (value == null || !value.matches("\\$\\d")) return null;
        int n = value.charAt(1) - '0';
        if (n == 0) return mc.object();
        return n <= mc.parameterExpressions().size() ? mc.parameterExpressions().get(n - 1) : null;
    }

    /**
     * A template's argument written as a receiver, {@code $1.ToString()}: an atom, or a literal C# writes without a
     * leading minus; anything else is enclosed, {@code (weight + 1).ToString()}.
     */
    static boolean templateReceiverAtom(Expression e) {
        Expression u = unwrap(e);
        return atomic(e) || u instanceof ConstantExpression<?> c && !(u instanceof NullConstant) && !negative(c);
    }

    /** An expression {@link #receiver} prints without parentheses. */
    private static boolean atomic(Expression e) {
        return switch (e) {
            case VariableExpression ve -> true;
            case MethodCall mc -> !nonAtomicCall(mc);
            case EnclosedExpression ee -> true;
            case ArrayLength al -> true;
            case ClassExpression ce -> true;
            case TypeExpression te -> true;
            case StringConstant sc -> true;
            case ConstructorCall cc when structCopy(cc) -> atomic(cc.parameterExpressions().getFirst());
            case ConstructorCall cc -> cc.parameterizedType().arrays() == 0 && cc.anonymousClass() == null;
            case null, default -> false;
        };
    }

    // the call whose arguments are being printed: its type arguments, for a null argument's cast (nullPicksOverload)
    private static final CSharpContext.Slot<MethodCall> CALL = new CSharpContext.Slot<>("call", null);

    static OutputBuilder methodCall(MethodCall mc, Qualification q, boolean statement) {
        return CSharpContext.with(CALL, mc, () -> methodCall0(mc, q, statement));
    }

    private static OutputBuilder methodCall0(MethodCall mc, Qualification q, boolean statement) {
        // isTerminated(b, score) of a Score<?>: score.Open_(new IsTerminatedOpener_(this, b))
        CSharpCallOpeners.Site opener = CSharpCallOpeners.site(mc);
        if (opener != null) return CSharpCallOpeners.call(opener, q);
        // list.toString(), b.toString() of a Boolean: Java's conversion, where C#'s ToString differs
        if (!statement && javaToString(mc)) return valueOf(mc.object(), q);
        OutputBuilder call = inCall(mc, () -> methodCallInCall(mc, q, statement));
        String cast = statement ? null : erasedResultCast(mc, q);
        if (cast == null) return call;
        // a result that may be null stays nullable through the casts (CS8600)
        boolean nullable = CSharpContext.program().facts().nullabilityAnalysed() && CSharpNullability.mayBeNull(mc)
                           && !cast.endsWith("?");
        // InnerScore<IScore> is no InnerScore<SimpleScore> to C#'s compiler: through object
        OutputBuilder value = mc.methodInfo().returnType().isTypeParameter() ? call
                : castTo(nullable ? "object?" : "object", call);
        return castTo(nullable ? cast + "?" : cast, value);
    }

    /** The type Java inferred for a call of a method whose type parameters C# erased; null when none is needed. */
    private static String erasedResultCast(MethodCall mc, Qualification q) {
        return erasedResultCast(mc) ? CSharpTypeName.of(mc.concreteReturnType(), q) : null;
    }

    private static boolean erasedResultCast(MethodCall mc) {
        if (!CSharpContext.program().erasedGeneric(mc.methodInfo())) return false;
        // a result the erasure leaves as it is, buildTermination's Termination<Solution_>: nothing to cast
        if (!CstQueries.mentionsAny(mc.methodInfo().returnType(), mc.methodInfo().typeParameters())) return false;
        ParameterizedType concrete = mc.concreteReturnType();
        // a type that mentions an enclosing erased method's type parameter is printed erased already
        List<TypeParameter> enclosing = CSharpContext.erasedTypeParameters();
        return concrete != null && !concrete.isJavaLangObject() && writable(concrete, mc.methodInfo().typeParameters())
               && enclosing.stream().noneMatch(tp -> CstQueries.mentions(concrete, tp));
    }

    private static OutputBuilder methodCallInCall(MethodCall mc, Qualification q, boolean statement) {
        OutputBuilder own = librarySingleAbstractMethodCall(mc, q);
        if (own != null) return own;
        LibraryMapping.Rule rule = rule(mc);
        if (rule != null) return mappedCall(mc, rule, q, statement);
        OutputBuilder special = specialCall(mc, q);
        if (special != null) return special;
        PropertyInfo declared = CSharpContext.program().declaredProperty(mc.methodInfo());
        if (declared != null) return declaredAccess(mc, declared, q);
        if (operatorCall(mc.methodInfo())) return operatorCall(mc, q);
        OutputBuilder extension = extensionCall(mc, q);
        if (extension != null) return extension;
        return member(mc, qualifier(mc, q), q);
    }

    /**
     * An extension of an enum or a struct: its receiver parameter may print nullable ({@code this NewLine? n}), which a
     * static call converts its argument to and a receiver does not (CS1929). Such a call stays static.
     */
    private static boolean valueReceiver(MethodInfo method) {
        TypeInfo receiver = method.parameters().getFirst().parameterizedType().typeInfo();
        return receiver != null && method.parameters().getFirst().parameterizedType().arrays() == 0
               && (receiver.typeNature().isEnum() || receiver.hasZeroInstance());
    }

    /**
     * {@code builder.Register(x)}: an extension method's call as it was written (EXTENSION_CALL, maddi#239), its first
     * argument the receiver, without naming the static class, which another namespace in scope may name too. Null
     * for any other call, and where a type token or a mapped parameter order rearranges the arguments.
     */
    private static OutputBuilder extensionCall(MethodCall mc, Qualification q) {
        MethodInfo method = mc.methodInfo();
        List<Expression> args = written(mc, mc.parameterExpressions());
        if (!marked(mc, DetailedSources.EXTENSION_CALL) || !method.isStatic() || !method.isExtension() || args.isEmpty()
            || !(mc.object() instanceof TypeExpression) || CSharpContext.program().typeToken(method) >= 0
            || CSharpContext.libraries().parameterOrder(method) != null || valueReceiver(method)) {
            return null;
        }
        unmapped(method, mc);
        // the static class unnamed, its namespace still in scope: C# finds the extension through it
        LibraryMapping.TypeMapping mapped = CSharpContext.libraries().type(method.typeInfo());
        if (mapped != null) {
            if (mapped.namespace() != null) CSharpContext.using(mapped.namespace());
        } else {
            CSharpContext.referenced(method.typeInfo());
        }
        OutputBuilder b = new OutputBuilderImpl().add(receiver(args.getFirst(), q)).add(SymbolEnum.DOT)
                .add(text(CSharpNames.method(method) + typeArguments(mc, q)));
        if (args.size() == 1) return b.add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
        return b.add(IntStream.range(1, args.size()).mapToObj(i -> argument(args.get(i), method, i, q))
                .collect(OutputBuilderImpl.joining(SymbolEnum.COMMA, SymbolEnum.LEFT_PARENTHESIS,
                        SymbolEnum.RIGHT_PARENTHESIS, GuideImpl.defaultGuideGenerator())));
    }

    /**
     * The C# operator {@code method} declares (maddi#239): a static method's, one C# has; null for any other, which
     * prints as a method. Kotlin's {@code invoke}, {@code contains}, {@code rangeTo} and {@code compareTo} are
     * methods to C#, and so is an instance method's operator.
     */
    static OverloadedOperator csharpOperator(MethodInfo method) {
        OverloadedOperator op = method.overloadedOperator();
        if (op == null || !method.isStatic()) return null;
        return switch (op) {
            case INVOKE, CONTAINS, RANGE_TO, COMPARE_TO -> null;
            default -> op.isBinary() && method.parameters().size() != 2
                       || !op.isBinary() && method.parameters().size() != 1 ? null : op;
        };
    }

    /**
     * A call of {@code method} prints as its operator: a binary or unary operator, a conversion. Not {@code ++} and
     * {@code --}, which C# applies to a variable and assigns, nor {@code true} and {@code false}, which only a
     * condition applies: C# cannot call those by name (CS0571), and they stay calls.
     */
    private static boolean operatorCall(MethodInfo method) {
        OverloadedOperator op = csharpOperator(method);
        return op != null && op != OverloadedOperator.INCREMENT && op != OverloadedOperator.DECREMENT
               && op != OverloadedOperator.TRUE && op != OverloadedOperator.FALSE;
    }

    /**
     * {@code a + b}, {@code -a}, {@code (Celsius) f}: a call of an operator method as the operator. An operand that
     * is no atom is enclosed, {@code (a + b) * c}; so is the operator call where it is an operand ({@link #atomic}).
     */
    private static OutputBuilder operatorCall(MethodCall mc, Qualification q) {
        OverloadedOperator op = csharpOperator(mc.methodInfo());
        List<Expression> args = mc.parameterExpressions();
        if (op.isConversion()) {
            // an implicit conversion too: the cast states what Java's call did, whatever C# would infer
            return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS)
                    // the call's type, Func<Args<string>, bool>, not the operator's Func<Args<TResult>, bool> (maddi#239)
                    .add(text(CSharpTypeName.of(mc.concreteReturnType() != null ? mc.concreteReturnType()
                            : mc.methodInfo().returnType(), q)))
                    .add(SymbolEnum.RIGHT_PARENTHESIS_AFTER_CAST).add(receiver(args.getFirst(), q));
        }
        if (op.isUnary()) {
            return new OutputBuilderImpl().add(SymbolEnum.plusPlusPrefix(op.symbol())).add(receiver(args.getFirst(), q));
        }
        return new OutputBuilderImpl().add(receiver(args.getFirst(), q)).add(SymbolEnum.binaryOperator(op.symbol()))
                .add(receiver(args.get(1), q));
    }

    /**
     * A call of a declared property's accessor (maddi#239), as C# writes it: {@code x.Name}, {@code x[i]},
     * {@code x.Name = v}, {@code x[i] = v}; an event's add and remove {@code x.Changed += h}, {@code -= h}.
     */
    private static OutputBuilder declaredAccess(MethodCall mc, PropertyInfo property, Qualification q) {
        MethodInfo method = mc.methodInfo();
        PropertyInfo.Role role = property.roleOf(method);
        List<Expression> args = mc.parameterExpressions();
        boolean read = role == PropertyInfo.Role.GET;
        OutputBuilder b;
        if (property.kind() == PropertyInfo.Kind.INDEXER) {
            Expression object = mc.object();
            b = new OutputBuilderImpl().add(object == null || mc.objectIsImplicit() ? text("this")
                    : object instanceof VariableExpression ve && ve.variable() instanceof This t ? text(thisOrBase(t))
                    : CSharpNullability.dereferenced(object, q));
            int indices = read ? args.size() : args.size() - 1;
            b.add(SymbolEnum.LEFT_BRACKET).add(IntStream.range(0, indices).mapToObj(i -> argument(mc, i, q))
                    .collect(OutputBuilderImpl.joining(SymbolEnum.COMMA))).add(SymbolEnum.RIGHT_BRACKET);
        } else {
            b = qualifier(mc, q).add(text(CSharpNames.name(property.name())));
        }
        if (read) return b;
        String operator = switch (role) {
            case ADD -> "+=";
            case REMOVE -> "-=";
            default -> "=";
        };
        return b.add(SymbolEnum.assignment(operator)).add(argument(mc, args.size() - 1, q));
    }

    private static OutputBuilder argument(MethodCall mc, int i, Qualification q) {
        Expression value = mc.parameterExpressions().get(i);
        MethodInfo method = mc.methodInfo();
        return CSharpNullability.intoParameter(value, method, i,
                converted(value, method.parameters().get(i).parameterizedType(), q));
    }

    /**
     * MovableFilter's test, BiPredicate's, through the program's interface: the interface's own Test
     * ({@link CSharpNames#librarySingleAbstractMethod}), not the delegate's invocation that the library's rule has.
     */
    private static OutputBuilder librarySingleAbstractMethodCall(MethodCall mc, Qualification q) {
        MethodInfo method = mc.methodInfo();
        Expression object = mc.object();
        if (method.isStatic() || CSharpNames.translated(method.typeInfo())) return null;
        TypeInfo receiverType = object == null || mc.objectIsImplicit() ? CSharpContext.currentType()
                : object.parameterizedType().typeInfo();
        MethodInfo sam = CSharpNames.librarySingleAbstractMethod(receiverType);
        if (sam == null || !sam.name().equals(method.name()) || !sam.typeInfo().equals(method.typeInfo())
            || sam.parameters().size() != method.parameters().size()) {
            return null;
        }
        OutputBuilder b = new OutputBuilderImpl();
        if (object != null && !mc.objectIsImplicit()) b.add(CSharpNullability.dereferenced(object, q)).add(SymbolEnum.DOT);
        return b.add(text(CSharpNames.pascal(method.name()))).add(arguments(mc.parameterExpressions(), method, q));
    }

    /** A call of a library's method, as its rule's template has it. */
    private static OutputBuilder mappedCall(MethodCall mc, LibraryMapping.Rule rule, Qualification q, boolean statement) {
        rule.namespaces().forEach(CSharpContext::using);
        Expression object = mc.object();
        Supplier<OutputBuilder> receiver = () -> object == null ? text("this")
                : object instanceof VariableExpression ve && ve.variable() instanceof This t ? text(thisOrBase(t))
                : object instanceof TypeExpression te ? text(typeScope(te, mc.methodInfo(), q))
                : mc.methodInfo().isStatic() ? receiver(object, q) : CSharpNullability.dereferenced(object, q);
        List<Expression> parameterExpressions = mc.parameterExpressions();
        // a method that keeps some of its parameters (a parameters line): its template's $n count the kept ones
        int[] order = order(mc.methodInfo(), parameterExpressions.size());
        List<Supplier<OutputBuilder>> args = Arrays.stream(order)
                .mapToObj(i -> (Supplier<OutputBuilder>) () -> templateArgument(mc, i,
                        parameterExpressions.get(i), q)).toList();
        List<Supplier<OutputBuilder>> operands = Arrays.stream(order)
                .mapToObj(i -> (Supplier<OutputBuilder>) () -> templateOperand(parameterExpressions.get(i), q)).toList();
        return new CSharpTemplate(receiver, args, operands, mc, mc.concreteReturnType(),
                object == null ? null : object.parameterizedType(), q).render(rule.template(statement), rule.namespaces());
    }

    /**
     * A call C# writes in a form of its own: an attribute's element, a delegate's invocation, an interface's default
     * method through the interface. Null for any other.
     */
    private static OutputBuilder specialCall(MethodCall mc, Qualification q) {
        Expression object = mc.object();
        MethodInfo method = mc.methodInfo();
        if (CSharpSuperDefaults.applies(mc)) {
            // Named.super.name(x): the type's own copy of the default method
            return new OutputBuilderImpl().add(text(CSharpSuperDefaults.name(method) + typeArguments(mc, q)))
                    .add(argumentsWithoutTypeToken(mc, q));
        }
        if (CSharpAttributes.isElement(method) && object != null) {
            // tool.name() reads the attribute's property
            return new OutputBuilderImpl().add(CSharpNullability.dereferenced(object, q)).add(SymbolEnum.DOT)
                    .add(text(CSharpAttributes.property(method)));
        }
        if (CSharpContext.program().isInvoke(method) && object != null && !mc.objectIsImplicit()) {
            // a call of a delegate is an invocation: f(x)
            return new OutputBuilderImpl().add(CSharpNullability.dereferenced(object, q))
                    .add(arguments(mc.parameterExpressions(), method, q));
        }
        if (defaultThroughClass(method, object, mc.objectIsImplicit())) {
            // a C# class does not inherit its interfaces' default methods: ((IResult) this).IsSuccess()
            OutputBuilder self = object == null || mc.objectIsImplicit() ? text("this")
                    : CSharpNullability.dereferenced(object, q);
            return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(SymbolEnum.LEFT_PARENTHESIS)
                    .add(text(interfaceType(method.typeInfo(), object, q))).add(SymbolEnum.RIGHT_PARENTHESIS_AFTER_CAST)
                    .add(self).add(SymbolEnum.RIGHT_PARENTHESIS).add(SymbolEnum.DOT)
                    .add(text(CSharpNames.method(method) + typeArguments(mc, q)))
                    .add(argumentsWithoutTypeToken(mc, q));
        }
        return null;
    }

    /**
     * The type before a static member: its name, or with the type arguments a front end gave it, a static member of a
     * generic type, {@code ArrayPool<char>.Shared} (maddi#239).
     */
    private static String typeScope(TypeExpression te, Object member, Qualification q) {
        ParameterizedType pt = te.parameterizedType();
        // a static member of the generic type the code is in, which a front end names without arguments (maddi#239):
        // the type with its own parameters, PredicateBuilder<TResult>.CreatePredicate
        if (pt.parameters().isEmpty() && pt.arrays() == 0 && pt.typeInfo() != null && !pt.typeInfo().typeParameters().isEmpty()
            && !CSharpNames.inCompanion(member) && within(pt.typeInfo())) {
            return CSharpTypeName.inExpression(pt.typeInfo().asParameterizedType(), q);
        }
        // a member of the generic type's companion, which has no type parameters: its name
        return pt.parameters().isEmpty() || pt.arrays() > 0 || CSharpNames.inCompanion(member)
                ? CSharpTypeName.nameInExpression(pt.typeInfo(), q) : CSharpTypeName.inExpression(pt, q);
    }

    /**
     * What comes before the member a call names, with its dot: the enclosing instance ({@code outer.}), the receiver,
     * {@code base.}, the type of a static member out of scope; nothing for an implicit {@code this}.
     */
    // the type being printed is typeInfo or one nested in it
    private static boolean within(TypeInfo typeInfo) {
        for (TypeInfo t = CSharpContext.currentType(); t != null; t = t.enclosingType()) {
            if (t == typeInfo) return true;
        }
        return false;
    }

    private static OutputBuilder qualifier(MethodCall mc, Qualification q) {
        OutputBuilder b = new OutputBuilderImpl();
        Expression object = mc.object();
        MethodInfo method = mc.methodInfo();
        CSharpAnonymous.Hoisted withOuter = CSharpContext.hoistedWithOuter();
        if (withOuter != null && !method.isStatic() && mc.objectIsImplicit()
            && CSharpNames.foreign(method.typeInfo(), withOuter.type())) {
            b.add(text("outer")).add(SymbolEnum.DOT);
        } else if (!method.isStatic() && mc.objectIsImplicit() && CSharpInner.pathTo(method.typeInfo()) != null) {
            // a method of the enclosing instance, in an inner class
            b.add(text(CSharpInner.pathTo(method.typeInfo()))).add(SymbolEnum.DOT);
        } else if (object instanceof VariableExpression ve && ve.variable() instanceof This t) {
            if (method.isStatic()) {
                // this.<T>create(), a static method through this, which C# calls by its type only
                if (!inScope(method.typeInfo(), CSharpNames.inCompanion(method))) {
                    b.add(text(CSharpTypeName.nameInExpression(method.typeInfo(), q))).add(SymbolEnum.DOT);
                }
            } else if (t.writeSuper() || !mc.objectIsImplicit()) {
                b.add(text(thisOrBase(t))).add(SymbolEnum.DOT);
            }
        } else if (object instanceof TypeExpression te) {
            if (!mc.objectIsImplicit() || method.isStatic() && !inScope(method.typeInfo(), CSharpNames.inCompanion(method))) {
                b.add(text(typeScope(te, method, q))).add(SymbolEnum.DOT);
            }
        } else if (object != null && !mc.objectIsImplicit()) {
            b.add(method.isStatic() ? receiver(object, q) : CSharpNullability.dereferenced(object, q)).add(SymbolEnum.DOT);
        }
        return b;
    }

    /** The member a call names, after its {@link #qualifier}: a property, or the method with its arguments. */
    private static OutputBuilder member(MethodCall mc, OutputBuilder b, Qualification q) {
        MethodInfo method = mc.methodInfo();
        String computed = CSharpContext.program().computedProperty(method);
        if (computed != null) return b.add(text(computed)); // x.type() is the property x.Type
        CSharpProperties.Property property = CSharpContext.program().accessorOf(method);
        if (property != null) {
            // x.getName() is the property x.Name, x.setName(v) an assignment to it
            b.add(text(property.name()));
            if (method == property.getter()) return b;
            Expression value = mc.parameterExpressions().getFirst();
            return b.add(SymbolEnum.assignment("=")).add(CSharpNullability.intoParameter(value, method, 0,
                    converted(value, method.parameters().getFirst().parameterizedType(), q)));
        }
        if (CstQueries.isRecordAccessor(method)) {
            // p.x() is the record's property p.X
            FieldInfo component = method.typeInfo().fields().stream()
                    .filter(f -> !f.isStatic() && f.name().equals(method.name())).findFirst().orElseThrow();
            return b.add(text(CSharpNames.field(component)));
        }
        unmapped(method, mc);
        b.add(text(CSharpNames.method(method) + typeArguments(mc, q)));
        return b.add(argumentsWithoutTypeToken(mc, q));
    }

    /** A call's type arguments: a dropped type token's, Java's explicit ones, or those C# cannot infer. */
    private static String typeArguments(MethodCall mc, Qualification q) {
        String tokenArgument = typeTokenArgument(mc, q);
        if (tokenArgument != null) return tokenArgument;
        // Select<int, (anonymous)>: C# infers what it cannot name
        if (mc.typeArguments().stream().anyMatch(CSharpTypeName::mentionsAnonymous)) return "";
        if (CSharpContext.program().erasedGeneric(mc.methodInfo())) return "";
        // this.<OverflowPropertyValue>getProperty(…) into a variable a null reaches: GetProperty<OverflowPropertyValue?>,
        // whose (T) of a null is null, not an exception (CSharpValueNulls)
        boolean nullable = CSharpValueNulls.nullableTypeArgument(mc);
        if (mc.typeArguments().isEmpty()) {
            String inferred = inferredTypeArguments(mc, q);
            return nullable && !inferred.isEmpty() && mc.methodInfo().typeParameters().size() == 1
                    ? inferred.substring(0, inferred.length() - 1) + "?>" : inferred;
        }
        TypeParameter result = mc.methodInfo().returnType().typeParameter();
        List<TypeParameter> typeParameters = mc.methodInfo().typeParameters();
        List<String> printed = new ArrayList<>();
        for (int k = 0; k < mc.typeArguments().size(); k++) {
            String argument = CSharpTypeName.argument(mc.typeArguments().get(k), q);
            boolean ofResult = nullable && k < typeParameters.size() && typeParameters.get(k).equals(result);
            boolean ofLambda = k < typeParameters.size() && lambdaYieldsBox(mc, typeParameters.get(k));
            printed.add((ofResult || ofLambda) && !argument.endsWith("?") ? argument + "?" : argument);
        }
        return "<" + String.join(", ", printed) + ">";
    }

    /**
     * this.<Boolean>getParametersValueFor(…, p -> p.getContinueAfterFailure()) of a Function<P, T> parameter: the
     * lambda's Boolean is C#'s bool?, which a Func<P, bool> does not take (CS1662); GetParametersValueFor<bool?>
     * keeps its null, as Java's T does.
     */
    private static boolean lambdaYieldsBox(MethodCall mc, TypeParameter typeParameter) {
        List<ParameterInfo> parameters = mc.methodInfo().parameters();
        for (int i = 0; i < mc.parameterExpressions().size() && i < parameters.size(); i++) {
            if (!(unwrap(mc.parameterExpressions().get(i)) instanceof Lambda lambda)) continue;
            ParameterizedType declared = parameters.get(i).parameterizedType();
            if (declared.parameters().isEmpty() || !typeParameter.equals(declared.parameters().getLast().typeParameter())) continue;
            Expression value = CstQueries.returnedValue(CstQueries.own(lambda.methodInfo().methodBody().statements()));
            if (value != null && unwrap(value).parameterizedType().isBoxedExcludingVoid() && unboxed(unwrap(value))) {
                return true;
            }
        }
        return false;
    }

    /**
     * The type arguments Java infers and C# cannot: a method type parameter that no parameter's type mentions,
     * {@code <Value_> Value_ getStore(int index)}, which Java infers from the call's target and C# not at all (CS0411).
     * C# takes all type arguments or none, so all are printed, as Java inferred them from the call's result and its
     * arguments; none when one of them is not a type C# can write (a wildcard, a capture, the method's own parameter).
     */
    private static String inferredTypeArguments(MethodCall mc, Qualification q) {
        MethodInfo method = mc.methodInfo();
        List<TypeParameter> typeParameters = method.typeParameters();
        if (typeParameters.isEmpty() || !CSharpNames.translated(method.typeInfo())
            || !uninferable(method) && !onlyThroughLambdas(mc)) {
            return "";
        }
        Map<TypeParameter, ParameterizedType> inferred = new HashMap<>();
        // a raw result goes into a target with arguments: Java's unchecked conversion, the target's arguments here
        ParameterizedType callTarget = CSharpContext.callTarget(mc);
        match(method.returnType(), callTarget != null ? callTarget : mc.concreteReturnType(), typeParameters, inferred);
        List<Expression> args = mc.parameterExpressions();
        for (int i = 0; i < method.parameters().size() && i < args.size(); i++) {
            ParameterInfo p = method.parameters().get(i);
            if (p.isVarArgs()) {
                varArgs(p.parameterizedType(), args.subList(i, args.size()), typeParameters, inferred);
                break;
            }
            match(p.parameterizedType(), args.get(i).parameterizedType(), typeParameters, inferred);
        }
        bounds(typeParameters, inferred);
        String printed = meetBounds(typeParameters, inferred, q) ? typeArgumentList(typeParameters, inferred, true, q) : "";
        if (printed.isEmpty() && onlyInClass(method)) {
            // <T> Class<T> resolveClass(String name): C#'s Type is not generic, any T will do: its bound
            printed = typeParameters.stream().map(tp -> CSharpTypeName.rawArgument(tp, q))
                    .collect(Collectors.joining(", ", "<", ">"));
        }
        return printed;
    }

    /** Each of the method's type parameters is unbounded and mentioned only as a {@code Class<T>}, C#'s {@code Type}. */
    private static boolean onlyInClass(MethodInfo method) {
        List<ParameterizedType> signature = new ArrayList<>();
        signature.add(method.returnType());
        method.parameters().forEach(p -> signature.add(p.parameterizedType()));
        return method.typeParameters().stream().allMatch(tp -> tp.typeBounds().stream().allMatch(ParameterizedType::isJavaLangObject)
                && signature.stream().allMatch(t -> onlyInClass(t, tp)));
    }

    private static boolean onlyInClass(ParameterizedType t, TypeParameter tp) {
        if (t.isTypeParameter()) return !t.typeParameter().equals(tp);
        if (t.typeInfo() != null && "java.lang.Class".equals(t.typeInfo().fullyQualifiedName())) return true;
        return t.parameters().stream().allMatch(a -> onlyInClass(a, tp));
    }

    /**
     * Each type argument as its generic bound has it, the others substituted, as C# prints them: a captured
     * {@code VariableListener<Solution_, ?>}, C#'s {@code IVariableListener<object, IChangeEvent>}, is no
     * {@code Listener_ extends VariableListener<Solution_, ChangeEvent_>} (CS0311), where C#'s CS0411 is as good.
     */
    private static boolean meetBounds(List<TypeParameter> typeParameters, Map<TypeParameter, ParameterizedType> inferred,
                                      Qualification q) {
        for (TypeParameter tp : typeParameters) {
            ParameterizedType t = inferred.get(tp);
            if (t == null || t.wildcard() != null || t.typeInfo() == null) continue;
            for (ParameterizedType bound : tp.typeBounds()) {
                if (bound.typeInfo() == null || bound.parameters().isEmpty()) continue;
                ParameterizedType expected = CstSupertypes.substitute(bound, inferred);
                ParameterizedType seen = t.typeInfo().equals(bound.typeInfo()) ? t : CstSupertypes.asSeen(t, bound.typeInfo());
                if (seen == null || CstQueries.mentionsAny(expected, typeParameters)) continue;
                if (!CSharpTypeName.argument(seen, q).equals(CSharpTypeName.argument(expected, q))) return false;
            }
        }
        return true;
    }

    /**
     * A variable arity parameter's type parameter: from the array passed as such, {@code buildMove(moves.toArray(…))},
     * else from the elements when they are of one type; elements of different types, {@code buildMove(unassign,
     * assign)}, leave it to its bound ({@link #bounds}), where Java's is their least upper bound.
     */
    private static void varArgs(ParameterizedType formal, List<Expression> args, List<TypeParameter> typeParameters,
                                Map<TypeParameter, ParameterizedType> inferred) {
        if (args.size() == 1 && args.getFirst().parameterizedType() != null
            && args.getFirst().parameterizedType().arrays() == formal.arrays()) {
            match(formal, args.getFirst().parameterizedType(), typeParameters, inferred);
            return;
        }
        Set<ParameterizedType> elements = new HashSet<>();
        for (Expression a : args) {
            if (!(unwrap(a) instanceof NullConstant) && a.parameterizedType() != null) elements.add(a.parameterizedType());
        }
        if (elements.size() == 1) match(formal.copyWithFewerArrays(1), elements.iterator().next(), typeParameters, inferred);
    }

    /**
     * A type parameter left without a type argument, of one bound in the others: that bound, {@code Move_ extends
     * Move<Solution_>} with {@code Solution_} inferred.
     */
    private static void bounds(List<TypeParameter> typeParameters, Map<TypeParameter, ParameterizedType> inferred) {
        for (TypeParameter tp : typeParameters) {
            if (inferred.containsKey(tp) || tp.typeBounds().size() != 1) continue;
            ParameterizedType bound = tp.typeBounds().getFirst();
            if (bound.isJavaLangObject() || CstQueries.mentionsAny(bound, List.of(tp))) continue;
            if (typeParameters.stream().anyMatch(o -> CstQueries.mentionsAny(bound, List.of(o)) && !inferred.containsKey(o))) {
                continue;
            }
            inferred.put(tp, CstSupertypes.substitute(bound, inferred));
        }
    }

    /** A type parameter of {@code method} that no parameter's type mentions as C# has it: C# cannot infer it. */
    private static boolean uninferable(MethodInfo method) {
        return method.typeParameters().stream().anyMatch(tp -> method.parameters().stream()
                .noneMatch(p -> mentionsInCSharp(p.parameterizedType(), tp)));
    }

    /**
     * {@code <A, B>}: the type arguments Java inferred for {@code typeParameters}; empty when one is not a type C# can
     * write. {@code call}: a call's, where a wildcard {@code ? extends X} stands for {@code X}, {@code ?} for the type
     * parameter's bound, and {@code Object} for a bounded type parameter would trade CS0411 for CS0311.
     */
    private static String typeArgumentList(List<TypeParameter> typeParameters,
                                           Map<TypeParameter, ParameterizedType> inferred, boolean call, Qualification q) {
        List<String> printed = new ArrayList<>();
        for (TypeParameter tp : typeParameters) {
            ParameterizedType t = inferred.get(tp);
            if (call && t != null && t.wildcard() != null) {
                // T from a Class<? extends Acceptor>: the bound, as Java's result is; from a Class<?>: T's own bound
                if (t.wildcard().isExtendsNoIntersection() && t.typeInfo() != null) {
                    t = t.withWildcard(null);
                } else if (t.wildcard().isUnbound()) {
                    printed.add(CSharpTypeName.rawArgument(tp, q));
                    continue;
                }
            }
            if (t == null || !writableArgument(t, typeParameters)) return "";
            if (call && t.isJavaLangObject() && tp.typeBounds().stream().anyMatch(b -> !b.isJavaLangObject())) return "";
            printed.add(CSharpTypeName.argument(t, q));
        }
        return "<" + String.join(", ", printed) + ">";
    }

    /**
     * A type parameter of the called method that only parameters given a lambda or a method reference mention:
     * {@code oneKeyGroupBy(key, Group1Mapping0CollectorUniNode::new)}'s {@code Tuple_}, of the builder's
     * {@code TupleLifecycle<Tuple_>} parameter. C# infers nothing from an implicitly typed lambda's parameters, and
     * a method reference is a lambda in C# (CS0411); Java infers it from the call's target. Nor from {@code null},
     * {@code ValueRangeItem.of(null, …)}'s {@code Entity_}.
     */
    private static boolean onlyThroughLambdas(MethodCall mc) {
        MethodInfo method = mc.methodInfo();
        List<Expression> args = mc.parameterExpressions();
        if (method.parameters().stream().anyMatch(ParameterInfo::isVarArgs)) return false;
        return method.typeParameters().stream().anyMatch(tp -> {
            boolean mentioned = false;
            for (int i = 0; i < method.parameters().size() && i < args.size(); i++) {
                if (!mentionsInCSharp(method.parameters().get(i).parameterizedType(), tp)) continue;
                Expression arg = unwrap(args.get(i));
                if (!(arg instanceof Lambda) && !(arg instanceof MethodReference) && !(arg instanceof NullConstant)) {
                    return false;
                }
                mentioned = true;
            }
            return mentioned;
        });
    }

    /** As {@link CstQueries#mentions}, but not through a {@code Class<T>}, which is C#'s {@code Type}, without arguments. */
    private static boolean mentionsInCSharp(ParameterizedType t, TypeParameter tp) {
        if (t == null) return false;
        if (t.isTypeParameter()) return tp.equals(t.typeParameter());
        if (t.typeInfo() != null && "java.lang.Class".equals(t.typeInfo().fullyQualifiedName())) return false;
        return t.parameters().stream().anyMatch(a -> mentionsInCSharp(a, tp));
    }

    /** Matches a formal type with Java's concrete one: {@code Value_} with {@code Bucket<…>}. */
    private static void match(ParameterizedType formal, ParameterizedType concrete, List<TypeParameter> typeParameters,
                              Map<TypeParameter, ParameterizedType> inferred) {
        if (formal == null || concrete == null) return;
        if (formal.isTypeParameter() && typeParameters.contains(formal.typeParameter())) {
            if (concrete.arrays() >= formal.arrays()) {
                inferred.putIfAbsent(formal.typeParameter(), concrete.copyWithFewerArrays(formal.arrays()));
            }
            return;
        }
        if (formal.typeInfo() != null && formal.typeInfo().equals(concrete.typeInfo())
            && formal.parameters().size() == concrete.parameters().size()) {
            for (int i = 0; i < formal.parameters().size(); i++) {
                match(formal.parameters().get(i), concrete.parameters().get(i), typeParameters, inferred);
            }
        }
    }

    /**
     * As {@link #writable}, but a wildcard use of a type with a wildcard interface inside counts, as C# writes it:
     * {@code BiFunction<A, Score<?>, ConstraintJustification>} is {@code Func<A, IScore, IConstraintJustification>}.
     */
    private static boolean writableArgument(ParameterizedType t, List<TypeParameter> typeParameters) {
        if (t.wildcard() != null || t.isTypeParameter() || t.typeInfo() == null) return writable(t, typeParameters);
        if (!t.parameters().isEmpty() && CSharpWildcardInterfaces.isWildcardUse(t)) {
            List<TypeParameter> removed = CSharpWildcardInterfaces.removed(t.typeInfo());
            for (int i = 0; i < t.parameters().size() && i < t.typeInfo().typeParameters().size(); i++) {
                if (!removed.contains(t.typeInfo().typeParameters().get(i))
                    && !writableArgument(t.parameters().get(i), typeParameters)) {
                    return false;
                }
            }
            return true;
        }
        return t.parameters().stream().allMatch(a -> writableArgument(a, typeParameters));
    }

    /**
     * A type C# can write as a type argument: no wildcard, none of the called method's own type parameters, and only
     * type parameters in scope where it is printed.
     */
    static boolean writable(ParameterizedType t, List<TypeParameter> typeParameters) {
        if (t.wildcard() != null) return false;
        // nor one C# cannot name here: a static member's in the companion class, an override's declaration's
        if (t.isTypeParameter()) return !typeParameters.contains(t.typeParameter()) && CSharpContext.inScope(t.typeParameter());
        if (t.typeInfo() == null) return false;
        return t.parameters().stream().allMatch(a -> writable(a, typeParameters));
    }

    /** The arguments of a call; a type token's index is shifted out, and the others keep their parameter's type. */
    private static OutputBuilder argumentsWithoutTypeToken(MethodCall mc, Qualification q) {
        int token = CSharpContext.program().typeToken(mc.methodInfo());
        if (token < 0) return arguments(written(mc, mc.parameterExpressions()), mc.methodInfo(), q);
        List<Expression> args = withoutTypeToken(mc);
        if (args.isEmpty()) return new OutputBuilderImpl().add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
        return IntStream.range(0, args.size())
                .mapToObj(i -> argument(args.get(i), mc.methodInfo(), i < token ? i : i + 1, q))
                .collect(OutputBuilderImpl.joining(SymbolEnum.COMMA, SymbolEnum.LEFT_PARENTHESIS,
                        SymbolEnum.RIGHT_PARENTHESIS, GuideImpl.defaultGuideGenerator()));
    }

    static OutputBuilder arguments(List<Expression> args, Qualification q) {
        return arguments(args, null, q);
    }

    /** The arguments of a call of {@code method}, converted to its parameters' types. */
    static OutputBuilder arguments(List<Expression> args, MethodInfo method, Qualification q) {
        if (args.isEmpty()) return new OutputBuilderImpl().add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
        if (causeOnly(method)) {
            // Java's new RuntimeException(cause) takes the cause's description as its message; C#'s exceptions
            // have no constructor of the inner exception alone
            Expression cause = args.getFirst();
            return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(receiver(cause, q))
                    .add(CSharpTemplate.NULL_CONDITIONAL).add(text("ToString")).add(SymbolEnum.OPEN_CLOSE_PARENTHESIS)
                    .add(SymbolEnum.COMMA).add(print(cause, q)).add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        int[] order = order(method, args.size());
        if (order.length == 0) return new OutputBuilderImpl().add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
        return Arrays.stream(order).mapToObj(i -> argument(args.get(i), method, i, q)).collect(OutputBuilderImpl.joining(SymbolEnum.COMMA,
                SymbolEnum.LEFT_PARENTHESIS, SymbolEnum.RIGHT_PARENTHESIS, GuideImpl.defaultGuideGenerator()));
    }

    /**
     * The indexes of a call's {@code n} arguments in C#'s order: those of the parameters a mapping keeps
     * ({@link LibraryMapping#parameterOrder}), else all. Not for a variable number of arguments.
     */
    static int[] order(MethodInfo method, int n) {
        int[] order = method == null ? null : CSharpContext.libraries().parameterOrder(method);
        if (order == null || n != method.parameters().size() || Arrays.stream(order).anyMatch(i -> i >= n)) {
            return IntStream.range(0, n).toArray();
        }
        return order;
    }

    /** {@code (first, args…)}: an inner class's enclosing instance, then the arguments. */
    static OutputBuilder argumentsAfter(OutputBuilder first, List<Expression> args, MethodInfo method, Qualification q) {
        return Stream.concat(Stream.of(first), Arrays.stream(order(method, args.size())).mapToObj(i -> argument(args.get(i), method, i, q)))
                .collect(OutputBuilderImpl.joining(SymbolEnum.COMMA, SymbolEnum.LEFT_PARENTHESIS,
                        SymbolEnum.RIGHT_PARENTHESIS, GuideImpl.defaultGuideGenerator()));
    }

    /**
     * The receiver of {@code a?.b}, which a front end lowered to {@code a == null ? null : a.b} and marked
     * ({@link DetailedSources#NULL_SAFE}, maddi#239): {@code a}; null for any other conditional. C# types {@code a?.b}
     * of a struct member {@code b} as its {@code Nullable}, which the lowering cannot say.
     */
    private static Expression nullSafe(InlineConditional ic) {
        if (!marked(ic, DetailedSources.NULL_SAFE) || !(ic.ifTrue() instanceof NullConstant)) return null;
        return ic.condition() instanceof BinaryOperator bo && bo.rhs() instanceof NullConstant ? bo.lhs() : null;
    }

    private static OutputBuilder nullSafe(InlineConditional ic, Qualification q) {
        Expression previous = CSharpContext.nullConditional(nullSafe(ic));
        try {
            return print(ic.ifFalse(), q);
        } finally {
            CSharpContext.nullConditional(previous);
        }
    }

    /**
     * {@code x ?? y}, which a front end lowered to {@code x == null ? y : x} and marked (NULL_COALESCING). Its two
     * x need not be equal elements: a front end may build each from the source, a {@code a?.b} twice.
     */
    private static boolean coalescing(InlineConditional ic) {
        return marked(ic, DetailedSources.NULL_COALESCING) && ic.condition() instanceof BinaryOperator bo
               && bo.rhs() instanceof NullConstant;
    }

    /** The arguments as the C# source wrote them: without those it left to their defaults (DEFAULT_ARGUMENTS). */
    static List<Expression> written(Expression call, List<Expression> args) {
        Source source = call.source();
        if (source == null || source.detailedSources() == null) return args;
        int defaulted = source.detailedSources().details(DetailedSources.DEFAULT_ARGUMENTS).size();
        return defaulted == 0 ? args : args.subList(0, Math.max(0, args.size() - defaulted));
    }

    private static boolean marked(Expression e, Object marker) {
        Source source = e.source();
        return source != null && source.detailedSources() != null && source.detailedSources().detail(marker) != null;
    }

    /** A call of a struct's copy constructor ({@code MethodInfo.isCopyConstructor()}), which C# leaves implicit. */
    static boolean structCopy(ConstructorCall cc) {
        MethodInfo constructor = cc.constructor();
        return constructor != null && constructor.isCopyConstructor()
               && CSharpContext.program().struct(constructor.typeInfo());
    }

    private static OutputBuilder constructorCall(ConstructorCall cc, Qualification q) {
        return constructorCall(cc, cc.parameterizedType(), q);
    }

    /** {@code value}, a {@code new}, as one of {@code type}: {@code new Dictionary<int, int?>()}. */
    static OutputBuilder creation(Expression value, ParameterizedType type, Qualification q) {
        return constructorCall((ConstructorCall) unwrap(value), type, q);
    }

    private static OutputBuilder constructorCall(ConstructorCall cc, ParameterizedType type, Qualification q) {
        return inCall(cc, () -> constructorCallInCall(cc, type, q));
    }

    /** {@code new { n = n, twice = n * 2 }}: an anonymous type's creation, its constructor's parameters its properties. */
    private static OutputBuilder anonymousTypeCreation(ConstructorCall cc, Qualification q) {
        List<ParameterInfo> parameters = cc.constructor().parameters();
        List<Expression> args = cc.parameterExpressions();
        if (args.isEmpty()) return new OutputBuilderImpl().add(text("new { }"));
        OutputBuilder b = new OutputBuilderImpl().add(text("new")).add(SpaceEnum.ONE).add(SymbolEnum.LEFT_BRACE);
        for (int i = 0; i < args.size() && i < parameters.size(); i++) {
            if (i > 0) b.add(SymbolEnum.COMMA);
            b.add(SpaceEnum.ONE).add(text(CSharpNames.name(parameters.get(i).name()))).add(SymbolEnum.assignment("="))
                    .add(print(args.get(i), q));
        }
        return b.add(SpaceEnum.ONE).add(SymbolEnum.RIGHT_BRACE);
    }

    private static OutputBuilder constructorCallInCall(ConstructorCall cc, ParameterizedType type, Qualification q) {
        // a struct's copy, new T(x): x, which C# copies itself (maddi#239)
        if (structCopy(cc)) return print(cc.parameterExpressions().getFirst(), q);
        if (cc.anonymousClass() != null) return anonymousCreation(cc, type, q);
        if (cc.constructor() != null && CSharpTypeName.anonymous(cc.constructor().typeInfo())) {
            return anonymousTypeCreation(cc, q);
        }
        if (type.arrays() > 0) return arrayCreation(cc, type, q);
        if (CSharpTypeName.multiRank(type) > 0) {
            OutputBuilder multi = multiArrayCreation(cc, type, q);
            if (multi != null) return multi;
        }
        // new T(a) { X = x }: a front end's object initializer, a call of a synthetic constructor (maddi#239)
        // x with { P = v }: the same, its constructor's first statement the copy constructor's call (maddi#239)
        if (cc.constructor() != null && marked(cc, DetailedSources.WITH) && CSharpInitializers.isWith(cc.constructor())) {
            OutputBuilder with = CSharpInitializers.printWith(cc, q);
            if (with != null) return with;
        }
        if (cc.constructor() != null && CSharpInitializers.is(cc.constructor())) {
            OutputBuilder initialized = CSharpInitializers.print(cc, type, q);
            if (initialized != null) return initialized;
        }
        // new AndThen<>(delegate, f) of a Collector<A, ?, I>: delegate.Open_(new …Opener_<A, I, X>(f))
        CSharpOpeners.Site site = CSharpOpeners.site(cc);
        if (site != null) return CSharpOpeners.call(site, q, (i, a) -> argument(a, cc.constructor(), i, q));
        TypeInfo created = !cc.callsConstructorOfCreatedType() ? null : cc.constructor().typeInfo();
        if (CSharpInner.withOuter(created)) {
            // an inner class's enclosing instance comes first: range.new Iterator() is new Iterator(range)
            String enclosing = cc.object() != null ? null : CSharpInner.enclosingInstance(created);
            if (cc.object() != null || enclosing != null) {
                OutputBuilder first = cc.object() != null ? receiver(cc.object(), q) : text(enclosing);
                return new OutputBuilderImpl().add(KeywordImpl.NEW).add(SpaceEnum.ONE).add(text(CSharpTypeName.of(type, q)))
                        .add(argumentsAfter(first, cc.parameterExpressions(), cc.constructor(), q));
            }
            CSharpContext.message(CSharpPrintCode.OUTER_THIS, cc, CSharpContext.describe(cc));
        } else if (cc.object() != null) {
            CSharpContext.message(CSharpPrintCode.OUTER_THIS, cc, CSharpContext.describe(cc));
        }
        LibraryMapping.Rule rule = !cc.callsConstructorOfCreatedType() || CSharpNames.translated(cc.constructor().typeInfo()) ? null
                : CSharpContext.libraries().constructor(cc.constructor());
        if (rule != null) return creation(rule, cc, cc.constructor(), type, q);
        ParameterizedType resolved = created(cc, type);
        OutputBuilder mapCopy = mapCopy(cc, resolved, q);
        if (mapCopy != null) return mapCopy;
        String comparer = naturalComparer(cc, resolved, q);
        if (comparer != null) {
            // new TreeMap<String, V>(): ordered as Java's String.compareTo, not by the culture
            List<OutputBuilder> args = new ArrayList<>();
            for (int i = 0; i < cc.parameterExpressions().size(); i++) {
                args.add(argument(cc.parameterExpressions().get(i), cc.constructor(), i, q));
            }
            args.add(text(comparer));
            return new OutputBuilderImpl().add(KeywordImpl.NEW).add(SpaceEnum.ONE)
                    .add(text(CSharpTypeName.created(resolved, q)))
                    .add(args.stream().collect(OutputBuilderImpl.joining(SymbolEnum.COMMA, SymbolEnum.LEFT_PARENTHESIS,
                            SymbolEnum.RIGHT_PARENTHESIS, GuideImpl.defaultGuideGenerator())));
        }
        return new OutputBuilderImpl().add(KeywordImpl.NEW).add(SpaceEnum.ONE)
                .add(text(CSharpTypeName.created(resolved, q))).add(arguments(written(cc, cc.parameterExpressions()), cc.constructor(), q));
    }

    /** A creation by a library's rule for {@code constructor}. */
    private static OutputBuilder creation(LibraryMapping.Rule rule, ConstructorCall cc, MethodInfo constructor,
                                          ParameterizedType type, Qualification q) {
        rule.namespaces().forEach(CSharpContext::using);
        List<Expression> parameterExpressions = cc.parameterExpressions();
        List<Supplier<OutputBuilder>> args = IntStream.range(0, parameterExpressions.size())
                .mapToObj(i -> (Supplier<OutputBuilder>) () -> argument(parameterExpressions.get(i), constructor, i, q))
                .toList();
        List<Supplier<OutputBuilder>> operands = parameterExpressions.stream()
                .map(a -> (Supplier<OutputBuilder>) () -> receiver(a, q)).toList();
        return new CSharpTemplate(() -> text("this"), args, operands, null, type, null, q)
                .render(rule.template(false), rule.namespaces());
    }

    private static final Set<String> HASH_MAPS = Set.of("java.util.HashMap", "java.util.LinkedHashMap");

    /**
     * {@code new HashMap<String, Object>(defaults)} of a {@code Map<String, String>}, which Java's {@code Map<? extends
     * K, ? extends V>} takes: C#'s IDictionary is invariant, and so is its KeyValuePair, so each entry is made anew,
     * {@code new Dictionary<string, object>(defaults.Select(e => KeyValuePair.Create<string, object>(e.Key, e.Value)))}.
     * Null when the types are the same, or not known.
     */
    private static OutputBuilder mapCopy(ConstructorCall cc, ParameterizedType created, Qualification q) {
        if (cc.constructor() == null || created.typeInfo() == null || cc.parameterExpressions().size() != 1
            || !HASH_MAPS.contains(created.typeInfo().fullyQualifiedName()) || created.parameters().size() != 2) {
            return null;
        }
        ParameterInfo parameter = cc.constructor().parameters().getFirst();
        TypeInfo map = parameter.parameterizedType().typeInfo();
        Expression source = cc.parameterExpressions().getFirst();
        if (map == null || !"java.util.Map".equals(map.fullyQualifiedName()) || source.parameterizedType().typeInfo() == null) {
            return null;
        }
        ParameterizedType from = source.parameterizedType().typeInfo().equals(map) ? source.parameterizedType()
                : CstSupertypes.asSeen(source.parameterizedType(), map);
        if (from == null || from.parameters().size() != 2 || !writable(from, List.of()) || !writable(created, List.of())
            || from.parameters().stream().anyMatch(a -> a.wildcard() != null)
            || created.parameters().stream().anyMatch(a -> a.wildcard() != null)
            || sameErased(from.parameters().get(0), created.parameters().get(0))
               && sameErased(from.parameters().get(1), created.parameters().get(1))) {
            return null;
        }
        CSharpContext.using("System.Linq");
        CSharpContext.using(CSharpBcl.GENERIC);
        String arguments = created.parameters().stream().map(a -> CSharpTypeName.argument(a, q))
                .collect(Collectors.joining(", ", "<", ">"));
        return new OutputBuilderImpl().add(KeywordImpl.NEW).add(SpaceEnum.ONE).add(text(CSharpTypeName.created(created, q)))
                .add(SymbolEnum.LEFT_PARENTHESIS).add(receiver(source, q))
                .add(SymbolEnum.DOT).add(text("Select(e_ => KeyValuePair.Create" + arguments + "(e_.Key, e_.Value))"))
                .add(SymbolEnum.RIGHT_PARENTHESIS);
    }

    /**
     * A {@code Collection<?>}, C#'s non-generic IEnumerable, where a java.util collection's constructor, addAll,
     * removeAll or retainAll takes the elements: {@code c.Cast<object>()}, or the elements that can be in the
     * receiver, {@code c.OfType<string>()}. Null for any other argument.
     */
    private static OutputBuilder unboundElements(Expression value, MethodInfo method, int i, ParameterizedType receiver,
                                                 Qualification q) {
        if (method == null || i != 0 || method.parameters().size() != 1 || CSharpNames.translated(method.typeInfo())
            || !"java.util".equals(method.typeInfo().packageName())) {
            return null;
        }
        TypeInfo formal = method.parameters().getFirst().parameterizedType().typeInfo();
        ParameterizedType actual = value.parameterizedType();
        if (formal == null || !"java.util.Collection".equals(formal.fullyQualifiedName())
            || !CSharpTypeName.isUnboundNonGeneric(actual)) {
            return null;
        }
        boolean object = true;
        if (!method.isConstructor()) {
            if (!Set.of("addAll", "removeAll", "retainAll").contains(method.name()) || receiver == null
                || receiver.parameters().size() != 1 || receiver.parameters().getFirst().wildcard() != null) {
                return null;
            }
            object = receiver.parameters().getFirst().isJavaLangObject();
        }
        CSharpContext.using("System.Linq");
        return new OutputBuilderImpl().add(receiver(value, q)).add(SymbolEnum.DOT).add(text(object ? "Cast<object>()"
                : "OfType<" + CSharpTypeName.argument(receiver.parameters().getFirst(), q) + ">()"));
    }

    /** The JDK's sorted collections that C# creates with a comparer argument last: SortedDictionary, SortedSet. */
    private static final Set<String> SORTED_COLLECTIONS = Set.of("java.util.TreeMap", "java.util.TreeSet");

    /**
     * {@code JavaComparer<K>.Natural} for a TreeMap or TreeSet created without a comparator whose keys may be
     * Strings: Java orders them by {@code String.compareTo}, UTF-16 code units, where C#'s default comparer for
     * strings is the culture's ("a" before "B"). Not for keys of a number, an enum or a program type, whose default
     * comparer is Java's compareTo already; null then, and for a creation given a comparator or a sorted collection,
     * whose order it takes.
     */
    private static String naturalComparer(ConstructorCall cc, ParameterizedType created, Qualification q) {
        MethodInfo constructor = cc.constructor();
        TypeInfo t = created.typeInfo();
        if (constructor == null || t == null || created.arrays() != 0 || !SORTED_COLLECTIONS.contains(t.fullyQualifiedName())
            || created.parameters().isEmpty()) {
            return null;
        }
        for (ParameterInfo p : constructor.parameters()) {
            TypeInfo pt = p.parameterizedType().typeInfo();
            if (pt == null || !"java.util.Collection".equals(pt.fullyQualifiedName())
                              && !"java.util.Map".equals(pt.fullyQualifiedName())) {
                return null;
            }
        }
        ParameterizedType key = created.parameters().getFirst();
        boolean mayBeString = key.arrays() == 0 && key.wildcard() == null
                              && (key.isJavaLangString() || key.isJavaLangObject() || key.isTypeParameter()
                                  || key.typeInfo() != null && Set.of("java.lang.CharSequence", "java.lang.Comparable")
                                          .contains(key.typeInfo().fullyQualifiedName()));
        if (!mayBeString) return null;
        CSharpContext.using(CSharpCompat.NAMESPACE);
        return "JavaComparer<" + CSharpTypeName.argument(key, q) + ">.Natural";
    }

    /**
     * An anonymous class's creation: a type literal, a lambda, the hoisted class's constructor with the superclass's
     * arguments, the enclosing instance and the captures; the anonymous class's base otherwise, reported.
     */
    private static OutputBuilder anonymousCreation(ConstructorCall cc, ParameterizedType type, Qualification q) {
        TypeLiteral literal = typeLiteral(cc.anonymousClass());
        if (literal != null) {
            return text("typeof(" + CSharpTypeName.name(literal.raw().typeInfo(), q) + "<" + literal.arguments()
                    .stream().map(a -> CSharpTypeName.argument(a, q)).collect(Collectors.joining(", ")) + ">)");
        }
        OutputBuilder adapted = anonymousAsLambda(cc, q);
        if (adapted != null) return adapted;
        LibraryMapping.Rule plain = CSharpAnonymous.plain(cc);
        if (plain != null) return creation(plain, cc, CSharpAnonymous.superConstructor(cc), type, q);
        CSharpAnonymous.Hoisted hoisted = CSharpContext.hoisted(cc.anonymousClass());
        if (hoisted != null) {
            // new GraphImpl(superArguments…, this, captures…)
            OutputBuilder arguments = new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS);
            List<OutputBuilder> all = new ArrayList<>();
            // converted to the superclass constructor's parameters, which the hoisted constructor's are
            List<Expression> superArguments = hoisted.superArguments().isEmpty() ? List.of() : cc.parameterExpressions();
            MethodInfo superConstructor = CSharpAnonymous.superConstructor(cc);
            for (int i = 0; i < superArguments.size(); i++) {
                all.add(superConstructor == null ? print(superArguments.get(i), q)
                        : argument(superArguments.get(i), superConstructor, i, q));
            }
            if (hoisted.outer()) all.add(text(CSharpContext.hoistedWithOuter() != null ? "outer" : "this"));
            hoisted.captures().forEach(c -> all.add(text(CSharpContext.local(c.name()))));
            for (int i = 0; i < all.size(); i++) {
                if (i > 0) arguments.add(SymbolEnum.COMMA);
                arguments.add(all.get(i));
            }
            arguments.add(SymbolEnum.RIGHT_PARENTHESIS);
            String typeArguments = CSharpNames.typeParameters(hoisted.typeParameters());
            return new OutputBuilderImpl().add(KeywordImpl.NEW).add(SpaceEnum.ONE)
                    .add(text(hoisted.name() + typeArguments)).add(arguments);
        }
        CSharpContext.message(CSharpPrintCode.ANONYMOUS_CLASS, cc, CSharpContext.describe(cc));
        ParameterizedType parent = cc.anonymousClass().parentClass();
        ParameterizedType named = parent != null && !parent.isJavaLangObject() ? parent
                : cc.anonymousClass().interfacesImplemented().stream().findFirst().orElse(type);
        return new OutputBuilderImpl().add(KeywordImpl.NEW).add(SpaceEnum.ONE)
                .add(text(CSharpTypeName.of(named, q))).add(arguments(cc.parameterExpressions(), q));
    }

    /** {@code new int[n][]}, C#'s jagged array as Java's, or an array with its initializer. */
    private static OutputBuilder arrayCreation(ConstructorCall cc, ParameterizedType type, Qualification q) {
        if (cc.arrayInitializer() != null) {
            return new OutputBuilderImpl().add(KeywordImpl.NEW).add(SpaceEnum.ONE)
                    .add(text(CSharpTypeName.of(type, q))).add(SpaceEnum.ONE).add(arrayInitializer(cc.arrayInitializer(), type, q));
        }
        List<Expression> dimensions = cc.parameterExpressions().stream().filter(x -> !x.isEmpty()).toList();
        if (dimensions.size() > 1 && dimensions.size() <= 4) {
            // new int[2][3]: Java creates the rows, C#'s new int[2][3] is no expression (CS0178), and new int[2][]
            // leaves them null: the compatibility library creates them, JavaArrays.Jagged<int>(2, 3)
            CSharpContext.using(CSharpCompat.NAMESPACE);
            ParameterizedType element = type.copyWithArrays(type.arrays() - dimensions.size());
            return new OutputBuilderImpl().add(text("JavaArrays.Jagged<" + CSharpTypeName.argument(element, q) + ">"))
                    .add(arguments(dimensions, q));
        }
        if (dimensions.size() > 1) {
            CSharpContext.message(CSharpPrintCode.MULTI_DIMENSIONAL_ARRAY, cc, CSharpContext.describe(cc));
        }
        // new int[n][] is C#'s jagged array creation, as Java's; an element type's own rank specifiers come after the
        // array's: new int[n][,] is an array of int[,] (CSharpTypeName.arrayParts)
        CSharpTypeName.ArrayParts parts = CSharpTypeName.arrayParts(type, q);
        OutputBuilder b = new OutputBuilderImpl().add(KeywordImpl.NEW).add(SpaceEnum.ONE).add(text(parts.element()));
        for (int i = 0; i < type.arrays(); i++) {
            if (i < dimensions.size()) {
                b.add(SymbolEnum.LEFT_BRACKET).add(print(dimensions.get(i), q)).add(SymbolEnum.RIGHT_BRACKET);
            } else {
                b.add(SymbolEnum.OPEN_CLOSE_BRACKETS);
            }
        }
        parts.specifiers().stream().skip(type.arrays()).forEach(sp -> b.add(text(sp)));
        return b;
    }

    /**
     * A multidimensional array's creation, a constructor of the C# front end's CompilerGenerated.Array2&lt;T&gt;
     * (CSharpTypeName.multiRank): of its lengths, {@code new int[2, 3]}; of its rows, a jagged array,
     * {@code new int[,] { { 1, 2 }, { 3, 4 } }}. Null for another constructor.
     */
    private static OutputBuilder multiArrayCreation(ConstructorCall cc, ParameterizedType type, Qualification q) {
        int rank = CSharpTypeName.multiRank(type);
        List<Expression> args = cc.parameterExpressions();
        CSharpTypeName.ArrayParts parts = CSharpTypeName.arrayParts(type, q);
        if (args.size() == rank && args.stream().allMatch(a -> a.parameterizedType().isPrimitiveExcludingVoid())) {
            OutputBuilder b = new OutputBuilderImpl().add(KeywordImpl.NEW).add(SpaceEnum.ONE).add(text(parts.element()))
                    .add(args.stream().map(a -> print(a, q)).collect(OutputBuilderImpl.joining(SymbolEnum.COMMA,
                            SymbolEnum.LEFT_BRACKET, SymbolEnum.RIGHT_BRACKET, GuideImpl.defaultGuideGenerator())));
            parts.specifiers().stream().skip(1).forEach(sp -> b.add(text(sp)));
            return b;
        }
        if (args.size() == 1) {
            OutputBuilder rows = rows(args.getFirst(), rank, q);
            if (rows != null) {
                return new OutputBuilderImpl().add(KeywordImpl.NEW).add(SpaceEnum.ONE).add(text(CSharpTypeName.of(type, q)))
                        .add(SpaceEnum.ONE).add(rows);
            }
        }
        return null;
    }

    /** The rows of a multidimensional array, a jagged array's initializer of {@code depth} levels, as nested braces. */
    private static OutputBuilder rows(Expression e, int depth, Qualification q) {
        if (!(e instanceof ConstructorCall row) || row.arrayInitializer() == null) return null;
        if (depth == 1) return arrayInitializer(row.arrayInitializer(), row.parameterizedType(), q);
        List<OutputBuilder> inner = new ArrayList<>();
        for (Expression x : row.arrayInitializer().expressions()) {
            OutputBuilder r = rows(x, depth - 1, q);
            if (r == null) return null;
            inner.add(r);
        }
        if (inner.isEmpty()) return new OutputBuilderImpl().add(SymbolEnum.LEFT_BRACE).add(SymbolEnum.RIGHT_BRACE);
        return inner.stream().collect(OutputBuilderImpl.joining(SymbolEnum.COMMA, SymbolEnum.LEFT_BRACE,
                SymbolEnum.RIGHT_BRACE, GuideImpl.defaultGuideGenerator()));
    }

    /** The creation's type, its diamond resolved, remembered for its arguments' own diamonds. */
    private static ParameterizedType created(ConstructorCall cc, ParameterizedType type) {
        ParameterizedType resolved = diamond(cc, type);
        CSharpContext.created(cc, resolved);
        return resolved;
    }

    /**
     * {@code new UniMap<>(…)} whose type arguments the parser left as the class's own type parameters, which are not in
     * scope where it is created: inferred from the constructor's arguments, {@code mapping}'s
     * {@code UniNeighborhoodsMapper<Solution_, A, ResultA_>} for the parameter's {@code …Mapper<Solution_, A, NewA>};
     * else, as an argument, from the type Java inferred for its parameter: {@code share(new Bridge<>(parent),
     * group::setBridge)}'s {@code S} is {@code Bridge<NewA>}, which the method reference binds.
     */
    private static ParameterizedType diamond(ConstructorCall cc, ParameterizedType type) {
        TypeInfo created = type.typeInfo();
        if (created == null || type.arrays() != 0 || !cc.callsConstructorOfCreatedType() || type.parameters().isEmpty()) return type;
        List<TypeParameter> own = created.typeParameters();
        if (type.parameters().stream().noneMatch(a -> a.isTypeParameter() && own.contains(a.typeParameter()))) {
            return fromCaptured(cc, type);
        }
        for (TypeInfo at = CSharpContext.currentType(); at != null; at = CstQueries.enclosing(at)) {
            if (at.equals(created)) return type; // its own type parameters are in scope
        }
        Map<TypeParameter, ParameterizedType> inferred = inferredFromArguments(cc, own);
        ParameterizedType target = argumentTarget(cc);
        // the parameter's type, or a supertype of the class, as it extends or implements it in its own type parameters:
        // HashMap<K, V> is a Map<K, V>, ListBasedScalingOrderedSet<E> a Collection<E> through Set<E>
        if (target != null && target.typeInfo() != null) {
            ParameterizedType asTarget = created.equals(target.typeInfo()) ? type
                    : CstSupertypes.asSeen(created, target.typeInfo());
            if (asTarget != null) match(asTarget, target, own, inferred);
        }
        List<ParameterizedType> arguments = new ArrayList<>();
        for (ParameterizedType a : type.parameters()) {
            if (a.isTypeParameter() && own.contains(a.typeParameter())) {
                ParameterizedType t = inferred.get(a.typeParameter());
                if (t == null || !writableNested(t, own)) return type;
                arguments.add(t);
            } else {
                arguments.add(a);
            }
        }
        return type.withParameters(arguments);
    }

    private static Map<TypeParameter, ParameterizedType> inferredFromArguments(ConstructorCall cc,
                                                                            List<TypeParameter> own) {
        Map<TypeParameter, ParameterizedType> inferred = new HashMap<>();
        List<ParameterInfo> parameters = cc.constructor().parameters();
        for (int i = 0; i < parameters.size() && i < cc.parameterExpressions().size(); i++) {
            if (parameters.get(i).isVarArgs()) break;
            Expression arg = unwrap(cc.parameterExpressions().get(i));
            ParameterizedType captured = CSharpContext.capturedType(arg);
            match(parameters.get(i).parameterizedType(), captured != null ? captured : arg.parameterizedType(), own,
                    inferred);
        }
        return inferred;
    }

    /**
     * A diamond whose arguments Java inferred from a captured wildcard parameter, {@code new Equal<>(u, s)} of an
     * {@code Unpacker<?> u} the method captures as {@code TK} ({@link CSharpWildcards#captured}): the capture where
     * the parser has a wildcard, {@code Equal<T, TK>}; a type parameter no argument determines, as its bound has it
     * ({@code C extends Collection<K>}: {@code ICollection<TK>}). {@code type} itself otherwise.
     */
    private static ParameterizedType fromCaptured(ConstructorCall cc, ParameterizedType type) {
        TypeInfo created = type.typeInfo();
        List<TypeParameter> own = created.typeParameters();
        if (type.parameters().size() != own.size() || type.parameters().stream().noneMatch(CSharpExpressionPrinter::hasWildcard)
            || cc.parameterExpressions().stream().noneMatch(a -> CSharpContext.capturedType(unwrap(a)) != null)) {
            return type;
        }
        Map<TypeParameter, ParameterizedType> inferred = inferredFromArguments(cc, own);
        List<ParameterizedType> arguments = new ArrayList<>();
        for (int i = 0; i < own.size(); i++) {
            ParameterizedType a = type.parameters().get(i);
            if (!hasWildcard(a)) {
                arguments.add(a);
                continue;
            }
            ParameterizedType t = inferred.get(own.get(i));
            if (t == null && own.get(i).typeBounds().size() == 1) {
                ParameterizedType bound = CstSupertypes.substitute(own.get(i).typeBounds().getFirst(), inferred);
                if (!CstQueries.mentionsAny(bound, own)) t = bound;
            }
            if (t == null || !writable(t, List.of())) return type;
            arguments.add(t);
        }
        return type.withParameters(arguments);
    }

    private static boolean hasWildcard(ParameterizedType t) {
        return t.wildcard() != null || t.parameters().stream().anyMatch(CSharpExpressionPrinter::hasWildcard);
    }

    /**
     * {@link #writable}, but with wildcards below the top, which C# prints as it prints the argument's or the
     * parameter's type they come from: {@code Pair<Mapper<A>, Collector<A, ?, R>>} of a {@code collector} declared so.
     */
    private static boolean writableNested(ParameterizedType t, List<TypeParameter> typeParameters) {
        if (t.wildcard() != null) return false;
        if (t.isTypeParameter() || t.typeInfo() == null) return writable(t, typeParameters);
        return t.parameters().stream().allMatch(a -> a.wildcard() == null ? writableNested(a, typeParameters)
                : a.wildcard().isUnbound() || writableNested(a.withWildcard(null), typeParameters));
    }

    /** The type Java inferred for the parameter that {@code cc} is the argument of; null when not a call's argument. */
    private static ParameterizedType argumentTarget(ConstructorCall cc) {
        Expression enclosing = CSharpContext.enclosingCall();
        MethodInfo method;
        List<Expression> args;
        Map<TypeParameter, ParameterizedType> bound = new HashMap<>();
        if (enclosing instanceof MethodCall mc && mc.methodInfo() != null) {
            method = mc.methodInfo();
            args = mc.parameterExpressions();
            match(method.returnType(), mc.concreteReturnType(), method.typeParameters(), bound);
        } else if (enclosing instanceof ConstructorCall outer && outer.callsConstructorOfCreatedType()
                   && CSharpContext.created(outer) instanceof ParameterizedType created && created.typeInfo() != null
                   && created.parameters().size() == created.typeInfo().typeParameters().size()) {
            // new State<>(true, new TreeMap<>(), …): the outer creation's type arguments, as printed
            method = outer.constructor();
            args = outer.parameterExpressions();
            for (int i = 0; i < created.parameters().size(); i++) {
                bound.put(created.typeInfo().typeParameters().get(i), created.parameters().get(i));
            }
        } else {
            return null;
        }
        int index = -1;
        for (int i = 0; i < args.size(); i++) {
            Expression arg = unwrap(args.get(i));
            // cond ? new A<>() : new B<>(): either branch is the argument
            if (arg == cc || arg instanceof InlineConditional ic && (unwrap(ic.ifTrue()) == cc || unwrap(ic.ifFalse()) == cc)) {
                index = i;
            }
        }
        if (index < 0 || index >= method.parameters().size() || method.parameters().get(index).isVarArgs()) return null;
        ParameterizedType formal = method.parameters().get(index).parameterizedType();
        if (formal.arrays() != 0) return null;
        if (formal.isTypeParameter()) return bound.get(formal.typeParameter());
        ParameterizedType target = CstSupertypes.substituteDroppingWildcards(formal, bound);
        return target.parameters().stream().allMatch(a -> a.wildcard() == null) ? target : null;
    }

    /**
     * The value of a declaration: an array initializer gets the declared type, which its nested initializers need
     * (see {@link #arrayInitializer}).
     */
    static OutputBuilder initializer(Expression value, ParameterizedType declared, Qualification q) {
        if (value instanceof ArrayInitializer ai && declared != null && declared.arrays() > 0) {
            return arrayInitializer(ai, declared, q);
        }
        return converted(value, declared, q);
    }

    /**
     * A value where a {@code target} is expected, with the conversions C# does not make implicitly: Java's
     * {@code null} of a type parameter is C#'s {@code default}, and Java unboxes an {@code Integer} where an
     * {@code int} is expected, where C# needs a cast of its {@code int?}.
     */
    static OutputBuilder converted(Expression value, ParameterizedType target, Qualification q) {
        return converted(value, target, q, true);
    }

    /** A Java List printed as C#'s IList, where the covariant {@code List<? extends T>}, IReadOnlyList, is expected. */
    private static boolean iListToReadOnly(Expression inner, ParameterizedType target) {
        if (inner instanceof NullConstant || target.arrays() != 0 || target.typeInfo() == null
            || !Set.of("java.util.List", "java.util.Collection").contains(target.typeInfo().fullyQualifiedName())
            || target.parameters().size() != 1
            || target.parameters().getFirst().wildcard() == null || !target.parameters().getFirst().wildcard().isExtends()) {
            return false;
        }
        ParameterizedType from = inner.parameterizedType();
        if (from == null || from.arrays() != 0 || from.typeInfo() == null
            || !"java.util.List".equals(from.typeInfo().fullyQualifiedName())
            || from.parameters().stream().anyMatch(a -> a.wildcard() != null)) {
            return false;
        }
        LibraryMapping.TypeMapping list = CSharpContext.libraries().type(from.typeInfo());
        return list != null && "IList".equals(list.name());
    }

    /** An int constant where a char is expected: {@code (char) 65535}; null otherwise. */
    private static Supplier<OutputBuilder> charFromIntConstant(Expression value, ParameterizedType target) {
        if (target.arrays() != 0 || target.typeInfo() == null || !target.typeInfo().isChar()) return null;
        Expression inner = unwrap(value);
        if (inner instanceof CharConstant || inner instanceof Cast) return null;
        ParameterizedType type = inner.parameterizedType();
        if (type == null || type.arrays() != 0 || type.typeInfo() == null || type.typeInfo().isChar()) return null;
        Number n = CSharpConstants.value(value);
        if (!(n instanceof Integer || n instanceof Short || n instanceof Byte)) return null;
        int i = n.intValue();
        if (i < 0 || i > Character.MAX_VALUE) return null;
        return () -> castTo("char", text(Integer.toString(i)));
    }

    /**
     * A char constant where a byte or a short is expected: cast, {@code (sbyte) 'P'}, and unchecked where its value
     * does not fit C#'s type (Java narrows only a constant that fits Java's). Null otherwise.
     */
    private static Supplier<OutputBuilder> narrowedCharConstant(Expression inner, ParameterizedType target,
                                                                Qualification q) {
        if (!(inner instanceof CharConstant cc) || target.arrays() != 0 || target.typeInfo() == null) return null;
        TypeInfo t = target.typeInfo();
        boolean isByte = t.isByte() || "java.lang.Byte".equals(t.fullyQualifiedName());
        boolean isShort = t.isShort() || "java.lang.Short".equals(t.fullyQualifiedName());
        if (!isByte && !isShort) return null;
        int v = cc.constant();
        String type = isByte ? CSharpTypeName.byteName() : "short";
        boolean fits = isByte ? CSharpTypeName.fitsByte(v) : v <= Short.MAX_VALUE;
        return () -> fits ? castTo(type, print(inner, q)) : unchecked(castTo(type, print(inner, q)));
    }

    /**
     * Under {@link CSharpProgram.Bytes#UNSIGNED}, a negative constant of Java's byte range where a {@code byte} is
     * expected: the literal of its bits, {@code -1} is {@code 255}. Null otherwise.
     */
    private static String unsignedByteConstant(Expression value, ParameterizedType target) {
        if (!CSharpTypeName.unsignedBytes() || target.arrays() != 0 || target.typeInfo() == null) return null;
        TypeInfo t = target.typeInfo();
        if (!t.isByte() && !"java.lang.Byte".equals(t.fullyQualifiedName())) return null;
        Expression inner = unwrap(value);
        if (inner instanceof Cast || inner instanceof CharConstant) return null;
        Number n = CSharpConstants.value(value);
        if (!(n instanceof Integer || n instanceof Short || n instanceof Byte)) return null;
        int i = n.intValue();
        return i < 0 && i >= Byte.MIN_VALUE ? Integer.toString(i & 0xFF) : null;
    }

    /**
     * {@code (uint) c}, {@code (ulong) c} of an int or long constant: the unsigned literal of its bits; {@code (decimal) c}
     * of a numeric constant: the decimal literal, 0.5m (maddi#239).
     */
    private static String unsignedLiteral(Cast cast) {
        TypeInfo t = cast.parameterizedType().arrays() == 0 ? cast.parameterizedType().typeInfo() : null;
        if (t != null && t.isDecimal()) {
            return switch (unwrap(cast.expression())) {
                case IntConstant ic -> ic.constant() + "m";
                case LongConstant lc -> lc.constant() + "m";
                // as it was written, when the front end says (its scale: 0.30m is no 0.3m)
                case DoubleConstant dc when dc.sourceSpelling() != null -> dc.sourceSpelling() + "m";
                case DoubleConstant dc when Double.isFinite(dc.constant()) ->
                        java.math.BigDecimal.valueOf(dc.constant()).toPlainString() + "m";
                default -> null;
            };
        }
        if (t == null || !t.isUnsigned()) return null;
        return switch (unwrap(cast.expression())) {
            case IntConstant ic when "uint".equals(t.simpleName()) -> Integer.toUnsignedString(ic.constant()) + "u";
            case IntConstant ic when ic.constant() >= 0 -> Integer.toString(ic.constant()); // byte, ushort: no suffix
            case LongConstant lc when "ulong".equals(t.simpleName()) -> Long.toUnsignedString(lc.constant()) + "ul";
            default -> null;
        };
    }

    /** A negative int or long constant where an unsigned integer is expected: the unsigned value of its bits. */
    private static String unsignedConstant(Expression e, ParameterizedType target) {
        TypeInfo t = target.arrays() == 0 ? target.typeInfo() : null;
        if (t == null || !t.isUnsigned() && !t.isUnsignedBox()) return null;
        if (e instanceof IntConstant ic && ic.constant() < 0) return Integer.toUnsignedString(ic.constant());
        if (e instanceof LongConstant lc && lc.constant() < 0) return Long.toUnsignedString(lc.constant());
        return null;
    }

    /** As above; {@code erase} false where the target's wildcard is a type parameter C# captures it into. */
    private static OutputBuilder converted(Expression value, ParameterizedType target, Qualification q, boolean erase) {
        Supplier<OutputBuilder> conversion = conversion(value, target, q, erase);
        return conversion == null ? print(value, q) : conversion.get();
    }

    /** Whether {@link #converted} changes the value: a rule of {@link #CONVERSIONS} applies to it. */
    static boolean converts(Expression value, ParameterizedType target, Qualification q) {
        return conversion(value, target, q, true) != null;
    }

    /** The conversion of {@code value}, not yet printed, by the first rule that applies; null when it goes in as it is. */
    private static Supplier<OutputBuilder> conversion(Expression value, ParameterizedType target, Qualification q,
                                                      boolean erase) {
        if (target == null) return null;
        Converting c = new Converting(value, unwrap(value), target, q, erase);
        for (Conversion rule : CONVERSIONS) {
            Supplier<OutputBuilder> conversion = rule.of(c);
            if (conversion != null) return conversion;
        }
        return null;
    }

    /** {@code value}, {@code inner} without its parentheses, where a {@code target} is expected; see {@link #converted}. */
    private record Converting(Expression value, Expression inner, ParameterizedType target, Qualification q,
                              boolean erase) {
        /** {@code operand} cast to the target. */
        OutputBuilder castToTarget(Expression operand) {
            return castTo(targetType(), receiver(operand, q));
        }

        String targetType() {
            return CSharpTypeName.of(target, q);
        }
    }

    /**
     * One conversion C# does not make implicitly: null when it does not apply, else what prints it. Only the printing
     * may add a {@code using}, a message or a name: {@link #converts} asks without printing.
     */
    private interface Conversion {
        Supplier<OutputBuilder> of(Converting c);
    }

    /** The conversions, in the order in which they are tried: the first that applies is the value's. */
    private static final List<Conversion> CONVERSIONS = List.of(
            c -> c.inner instanceof NullConstant && c.target.isTypeParameter() && c.target.arrays() == 0
                    ? () -> text("default") : null,
            // 1u << 31 folded to an int's bits, where an unsigned integer is expected (maddi#239): its unsigned value,
            // 2147483648, which C# types uint
            c -> literal(unsignedConstant(c.inner, c.target)),
            // Java narrows a constant int that fits its byte implicitly, byte b = -1; C#'s unsigned byte takes its bits,
            // 255 (CSharpProgram.Bytes.UNSIGNED)
            c -> literal(unsignedByteConstant(c.value, c.target)),
            // byte[] magic = {'P', 'N', 'G'}: Java narrows a char constant that fits implicitly, C# converts a char to
            // no byte nor short without a cast
            c -> narrowedCharConstant(c.inner, c.target, c.q),
            // char c = 0, sc[p] = 0xFFFF: Java narrows an int constant that fits a char implicitly, C# narrows none to char
            c -> charFromIntConstant(c.value, c.target),
            // an enum's or a struct's value that a null may reach, X?, where X is expected: cast, which throws on a null
            // as Java's use would (CSharpValueNulls)
            c -> CSharpValueNulls.unboxes(c.inner, c.target) ? () -> unboxCast(c.targetType(), c.value, c.q) : null,
            CSharpExpressionPrinter::convertedBranches,
            c -> c.target.isPrimitiveExcludingVoid() && unboxed(c.inner)
                    ? () -> unboxCast(c.targetType(), c.value, c.q) : null,
            // Java creates an array of a generic type raw, new Set[n]; C# creates it with the declared type's arguments
            c -> rawArray(c.inner, c.target) ? () -> constructorCall((ConstructorCall) c.inner, c.target, c.q) : null,
            c -> {
                ParameterizedType fromTarget = erasedDiamond(c.inner, c.target);
                return fromTarget == null ? null : () -> constructorCall((ConstructorCall) c.inner, fromTarget, c.q);
            },
            c -> {
                ParameterizedType resultTarget = rawResultTarget(c.inner, c.target);
                return resultTarget == null ? null : () -> {
                    CSharpContext.callTarget((MethodCall) c.inner, resultTarget);
                    return print(c.value, c.q);
                };
            },
            c -> emptyRawArray(c.inner, c.target) ? () -> {
                CSharpContext.using("System");
                return text("Array.Empty<" + CSharpTypeName.of(c.target.copyWithArrays(c.target.arrays() - 1), c.q) + ">()");
            } : null,
            // a raw constant lambda returned as the generic type, TRI_PICK_FIRST of a TriFunction<A, B, C, A>: the lambda
            // itself, which C# caches per type arguments as Java's one instance is cached
            c -> {
                Expression constant = constantLambda(c.inner, c.target);
                return constant == null ? null : () -> constant instanceof Lambda lambda
                        ? adapted(c.target, lambda(lambda, c.q), c.q) : print(constant, c.q);
            },
            // a type argument is the value type itself, List<int>: a K of a Dictionary<int, V> is an int
            c -> c.target.isTypeParameter() && c.target.arrays() == 0 && unboxed(c.inner)
                    ? () -> unboxCast(CSharpTypeName.argument(c.inner.parameterizedType(), c.q), c.value, c.q) : null,
            // a class's wildcard interface where its superclass is expected: IAbstractConcatNode is no AbstractNode to C#
            c -> wildcardToSuperclass(c.inner, c.target) ? () -> c.castToTarget(c.value) : null,
            c -> {
                MethodInfo implementation = implementation(c.inner, c.target);
                return implementation == null ? null : () -> new OutputBuilderImpl().add(receiver(c.value, c.q))
                        .add(SymbolEnum.DOT).add(text(CSharpNames.method(implementation)));
            },
            c -> CSharpContext.asking(() -> widenedDelegate(c.inner, c.target, c.q)),
            c -> CSharpContext.asking(() -> delegateCast(c.value, c.inner, c.target, c.q)),
            // a raw or wildcard use where the type is expected with arguments, ScoreDefinition getScoreDefinition() into a
            // ScoreDefinition<Score_>: Java's unchecked conversion, C#'s cast of the wildcard interface, which the value is
            c -> wildcardIntoGeneric(c.inner, c.target) ? () -> c.castToTarget(c.value) : null,
            // a raw value of a type printed with object arguments, a raw sentinel EMPTY_TUPLE into a UniTuple<B>: Java's
            // unchecked conversion, C#'s cast; a class's constructed types cast through object only, (X<B>) (object) v
            c -> rawIntoGeneric(c.inner, c.target) ? () -> c.target.typeInfo().isInterface()
                    ? c.castToTarget(c.value)
                    : castTo(c.targetType(), castTo("object", receiver(c.value, c.q))) : null,
            // Map.keySet where a Set is expected: .Keys is an ICollection, the compatibility library's view a set; and
            // Map.entrySet, which is the dictionary itself, the entries' view (a ConcurrentWeakMap's entrySet() => map)
            c -> mapViewAsSet(c.inner, c.target, "keySet") ? () -> mapView(c, "KeySet()") : null,
            c -> mapViewAsSet(c.inner, c.target, "entrySet") ? () -> mapView(c, "EntrySet()") : null,
            // Java's raw cast into a parameterized target, (Map) weights for a Map<Constraint, SimpleScore>: unchecked in
            // Java, C#'s cast to the target, (IDictionary<IConstraint, SimpleScore>) weights, not IDictionary<object, object>
            c -> rawCastInto(c.inner, c.target)
                    ? () -> c.castToTarget(((Cast) c.inner).expression()) : null,
            // Java's array covariance of a type parameter, Node_[] as an Object[]: C#'s holds for a reference type only,
            // which it does not know the type parameter to be; at run time it is one, (object[]) (object) values
            c -> covariantArray(c.inner, c.target)
                    ? () -> castTo(c.targetType(), castTo("object", receiver(c.value, c.q))) : null,
            // a concrete collector where Java's wildcard of it is expected, IUniConstraintCollector<A, object, double>
            c -> {
                ParameterizedType adapted = c.erase ? CSharpErasures.adapted(c.inner, c.target) : null;
                return adapted == null ? null : () -> CSharpErasures.adapter(adapted, print(c.value, c.q), c.q);
            });

    private static Supplier<OutputBuilder> literal(String literal) {
        return literal == null ? null : () -> text(literal);
    }

    /** {@code (type) operand}: the operand is printed as an atom ({@link #receiver}), or is a cast itself. */
    private static OutputBuilder castTo(String type, OutputBuilder operand) {
        return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(text(type))
                .add(SymbolEnum.RIGHT_PARENTHESIS_AFTER_CAST).add(operand);
    }

    /** The branches of a conditional, one of which converts: C#'s takes its type from them; a?.b and a ?? b as written. */
    private static Supplier<OutputBuilder> convertedBranches(Converting c) {
        if (!(c.inner instanceof InlineConditional ic) || nullSafe(ic) != null || coalescing(ic)
            || conversion(ic.ifTrue(), c.target, c.q, c.erase) == null
               && conversion(ic.ifFalse(), c.target, c.q, c.erase) == null) {
            return null;
        }
        return () -> new OutputBuilderImpl().add(booleanOperand(ic.precedence(), ic.condition(), c.q))
                .add(SymbolEnum.QUESTION_MARK).add(converted(ic.ifTrue(), c.target, c.q, c.erase))
                .add(SymbolEnum.COLON).add(converted(ic.ifFalse(), c.target, c.q, c.erase));
    }

    private static OutputBuilder mapView(Converting c, String view) {
        CSharpContext.using(CSharpCompat.NAMESPACE);
        return new OutputBuilderImpl().add(receiver(((MethodCall) c.inner).object(), c.q)).add(SymbolEnum.DOT).add(text(view));
    }

    /**
     * A wildcard of a class printed as its wildcard interface ({@link CSharpWildcardInterfaces}), {@code
     * AbstractConcatNode<?, ?, ?>}, where a superclass of it is expected: Java's is one, C#'s interface cannot extend
     * the class, a cast is.
     */
    private static boolean wildcardToSuperclass(Expression inner, ParameterizedType target) {
        ParameterizedType from = inner.parameterizedType();
        if (from == null || from.arrays() != 0 || target.arrays() != 0 || from.typeInfo() == null
            || target.typeInfo() == null || from.typeInfo().isInterface() || target.typeInfo().isInterface()
            || target.isJavaLangObject() || from.typeInfo().equals(target.typeInfo())
            || !CSharpWildcardInterfaces.isWildcardUse(from) || CSharpWildcardInterfaces.isWildcardUse(target)) {
            return false;
        }
        return from.typeInfo().recursiveSuperTypeStream().anyMatch(target.typeInfo()::equals);
    }

    /**
     * An instance of a class of the program where a library's functional interface that C# has as a delegate is
     * expected ({@code Comparator<T>} is {@code Comparison<T>}): the class cannot implement the delegate, a sealed
     * type (CS0509), so its method is the method group, {@code new DepthFirst().Compare}. That method; null otherwise.
     */
    private static MethodInfo implementation(Expression inner, ParameterizedType target) {
        if (target.arrays() != 0 || target.typeInfo() == null) return null;
        ParameterizedType from = inner.parameterizedType();
        if (from == null || from.arrays() != 0 || from.typeInfo() == null || from.typeInfo().isInterface()
            || !CSharpNames.translated(from.typeInfo()) || !CSharpTypeName.libraryDelegate(target.typeInfo())) {
            return null;
        }
        // Comparator declares equals(Object) abstract too; a library interface no lambda of the program targets
        // (java.io.FileFilter) has no CST functional-interface facts: its one abstract method
        MethodInfo sam = target.typeInfo().isFunctionalInterface() ? target.typeInfo().singleAbstractMethod()
                : CstSupertypes.singleAbstractMethod(target.typeInfo());
        if (sam == null) return null;
        return CstQueries.classChain(from.typeInfo()).stream().flatMap(t -> t.methods().stream())
                .filter(m -> !m.isStatic() && m.overrides().contains(sam)).findFirst().orElse(null);
    }

    /**
     * {@code Func<A, Property_>} where {@code Func<A, object>} is expected: Java's wildcard takes it, C#'s variance
     * only for reference types, which a type parameter is not known to be (CS1503). A variable is wrapped in a lambda,
     * {@code x0_ => leftMapping(x0_)}, which C# converts with the boxing; a parameter that differs is cast,
     * {@code x0_ => mapping((A) x0_)}. Not another expression, which the lambda would evaluate at every call, and only
     * where each type argument that differs is {@code object} in the target. The lambda reads the variable at every call:
     * an array's element, or a variable that may be assigned later, is {@link #delegateCast}'s, which reads it once.
     */
    private static Supplier<OutputBuilder> widenedDelegate(Expression inner, ParameterizedType target, Qualification q) {
        if (!(inner instanceof VariableExpression ve) || target.arrays() != 0
            || ve.variable() instanceof DependentVariable) return null;
        ParameterizedType from = inner.parameterizedType();
        if (from == null || from.arrays() != 0 || from.typeInfo() == null || !from.typeInfo().equals(target.typeInfo())) {
            return null;
        }
        // only Java's wildcard or raw use, object in C#: a position of the callee's own type parameter, Func<A, Result_>,
        // C# infers from the variable, which a lambda would hide (CS0411); a generic constructor's is object, C# has none
        if (!target.parameters().isEmpty() && target.parameters().size() != from.parameters().size()) return null;
        boolean differs = target.parameters().isEmpty() && !from.parameters().isEmpty();
        for (int i = 0; i < target.parameters().size(); i++) { // a raw target is object throughout
            ParameterizedType ti = target.parameters().get(i);
            String t = constructorTypeParameter(ti) ? "object" : CSharpTypeName.argument(ti, q);
            if (t.equals(CSharpTypeName.argument(from.parameters().get(i), q))) continue;
            if (!"object".equals(t)) return null;
            differs = true;
        }
        if (!differs) return null;
        LibraryMapping.TypeMapping mapping = CSharpContext.libraries().type(from.typeInfo());
        if (!CSharpContext.program().delegate(from.typeInfo()) && (mapping == null || !mapping.delegate())) return null;
        MethodInfo sam = CstSupertypes.singleAbstractMethod(from.typeInfo());
        if (sam == null || mayChange(ve.variable()) && delegateCast(inner, inner, target, q) != null) return null;
        return () -> widened(inner, from, target, sam, q);
    }

    /** A field that is not final, or a local or a parameter that the current method assigns. */
    private static boolean mayChange(Variable variable) {
        if (variable instanceof FieldReference fr) return !fr.fieldInfo().isFinal();
        MethodInfo method = CSharpContext.currentMethod();
        if (method == null || method.methodBody() == null) return false;
        boolean[] assigned = {false};
        method.methodBody().visit((Element e) -> {
            if (e instanceof Assignment a && variable.equals(a.variableTarget())) assigned[0] = true;
            return !assigned[0];
        });
        return assigned[0];
    }

    /** {@code x0_ => leftMapping(x0_)}: see {@link #widenedDelegate}. */
    private static OutputBuilder widened(Expression inner, ParameterizedType from, ParameterizedType target, MethodInfo sam,
                                         Qualification q) {
        Map<NamedType, ParameterizedType> fromMap = from.initialTypeParameterMap();
        Map<NamedType, ParameterizedType> toMap = target.initialTypeParameterMap();
        List<String> names = new ArrayList<>();
        List<String> arguments = new ArrayList<>();
        for (int i = 0; i < sam.parameters().size(); i++) {
            String name = "x" + i + "_";
            names.add(name);
            ParameterizedType formal = sam.parameters().get(i).parameterizedType();
            ParameterizedType fromP = formal.isTypeParameter() ? fromMap.get(formal.typeParameter()) : formal;
            ParameterizedType toP = formal.isTypeParameter() ? toMap.get(formal.typeParameter()) : formal;
            String fromS = fromP == null ? null : CSharpTypeName.of(fromP, q);
            boolean same = fromS == null || toP != null && fromS.equals(CSharpTypeName.of(toP, q));
            arguments.add(same ? name : "(" + fromS + ") " + name);
        }
        String parameters = names.size() == 1 ? names.getFirst() : "(" + String.join(", ", names) + ")";
        OutputBuilder b = new OutputBuilderImpl().add(text(parameters + " =>")).add(SpaceEnum.ONE).add(print(inner, q));
        if (arguments.isEmpty()) b.add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
        else b.add(SymbolEnum.LEFT_PARENTHESIS).add(text(String.join(", ", arguments))).add(SymbolEnum.RIGHT_PARENTHESIS);
        // the result of a type parameter, which may be null, as the delegate's object, which the analysis has not
        // (CS8603): as a method reference's unboxing has it
        if (!sam.isVoid() && sam.returnType().isTypeParameter()
            && CSharpContext.program().facts().nullabilityAnalysed()) {
            b.add(CSharpNullability.NULL_FORGIVING);
        }
        return b;
    }

    /**
     * A {@code Func} or {@code Action} where the same functional interface is expected with other type arguments, which
     * C#'s variance does not convert: a type parameter, a value type, or {@code object} narrowed, at a position that
     * differs. {@code JavaDelegates.Cast<object, object, A, object>(castJoiner.GetLeftMapping(i))}, which casts the
     * arguments and the result at each call as Java's unchecked conversion lets them through. Not a lambda or a method
     * reference, which take the target's type themselves.
     */
    private static Supplier<OutputBuilder> delegateCast(Expression value, Expression inner, ParameterizedType target,
                                                        Qualification q) {
        if (target == null || inner instanceof Lambda || inner instanceof MethodReference || inner instanceof NullConstant) {
            return null;
        }
        ParameterizedType from = typeInCSharp(inner);
        if (from == null || from.arrays() != 0 || target.arrays() != 0 || from.typeInfo() == null
            || !from.typeInfo().equals(target.typeInfo()) || !CSharpTypeName.libraryDelegate(from.typeInfo())
            // not a generic callee's parameter, Func<T, R> of Max<T, R>, whose type parameters C# infers, nor a super
            // constructor's, Func<A, Input_>, of the superclass's
            || !writableNested(target, List.of()) || !ownTypeParameters(target)) {
            return null;
        }
        List<String> fromArgs = delegateArguments(CSharpTypeName.of(from, q));
        List<String> toArgs = delegateArguments(CSharpTypeName.of(target, q));
        if (fromArgs == null || toArgs == null || fromArgs.size() != toArgs.size() || fromArgs.equals(toArgs)) return null;
        List<String> typeParameters = new ArrayList<>();
        for (TypeInfo t = CSharpContext.currentType(); t != null; t = CstQueries.enclosing(t)) {
            t.typeParameters().forEach(tp -> typeParameters.add(CSharpNames.typeParameter(tp)));
        }
        MethodInfo method = CSharpContext.currentMethod();
        if (method != null) method.typeParameters().forEach(tp -> typeParameters.add(CSharpNames.typeParameter(tp)));
        boolean needed = false;
        for (int i = 0; i < fromArgs.size(); i++) {
            String f = fromArgs.get(i);
            String t = toArgs.get(i);
            if (f.equals(t)) continue;
            needed |= typeParameters.contains(f) || typeParameters.contains(t) || "object".equals(f)
                      || VALUE_TYPE_NAMES.contains(f) || VALUE_TYPE_NAMES.contains(t);
        }
        if (!needed) return null;
        return () -> {
            CSharpContext.using(CSharpCompat.NAMESPACE);
            // printed again, now for the usings they need (CSharpContext.asking)
            List<String> arguments = new ArrayList<>(delegateArguments(CSharpTypeName.of(from, q)));
            arguments.addAll(delegateArguments(CSharpTypeName.of(target, q)));
            return new OutputBuilderImpl().add(text("JavaDelegates.Cast<" + String.join(", ", arguments) + ">"))
                    .add(SymbolEnum.LEFT_PARENTHESIS).add(print(value, q)).add(SymbolEnum.RIGHT_PARENTHESIS);
        };
    }

    /**
     * The type C# infers for a value, where Java's is another: a superclass's field as this class sees it
     * ({@link CSharpStatementPrinter#seenHere}), and the argument's own for a call that passes it on,
     * {@code Objects.requireNonNull(mapper)} of a {@code Function<? super A, B>}, whose wildcard Java has captured.
     */
    private static ParameterizedType typeInCSharp(Expression value) {
        Expression inner = unwrap(value);
        if (inner instanceof MethodCall mc && mc.methodInfo().returnType().isTypeParameter()
            && mc.methodInfo().returnType().typeParameter().isMethodTypeParameter()) {
            List<ParameterInfo> parameters = mc.methodInfo().parameters();
            for (int i = 0; i < parameters.size() && i < mc.parameterExpressions().size(); i++) {
                if (!parameters.get(i).isVarArgs()
                    && mc.methodInfo().returnType().equals(parameters.get(i).parameterizedType())) {
                    return typeInCSharp(mc.parameterExpressions().get(i));
                }
            }
        }
        return CSharpStatementPrinter.seenHere(inner);
    }

    private static final Set<String> VALUE_TYPE_NAMES = Set.of("int", "long", "short", "sbyte", "byte", "char", "bool",
            "double", "float", "decimal");

    /**
     * The type arguments of a printed {@code Func<…>} or {@code Action<…>}, at its top level; null for another type, or
     * one {@code JavaDelegates} has no overload of.
     */
    private static List<String> delegateArguments(String printed) {
        String inside;
        if (printed.startsWith("Func<") && printed.endsWith(">")) inside = printed.substring(5, printed.length() - 1);
        else if (printed.startsWith("Action<") && printed.endsWith(">")) inside = printed.substring(7, printed.length() - 1);
        else return null;
        List<String> arguments = new ArrayList<>();
        int depth = 0;
        int start = 0;
        for (int i = 0; i < inside.length(); i++) {
            char c = inside.charAt(i);
            if (c == '<') depth++;
            else if (c == '>') depth--;
            else if (c == ',' && depth == 0) {
                arguments.add(inside.substring(start, i).strip());
                start = i + 1;
            }
        }
        arguments.add(inside.substring(start).strip());
        // JavaDelegates' overloads: a Func of up to three parameters, an Action of up to two
        return arguments.size() <= (printed.startsWith("Func<") ? 4 : 2) ? arguments : null;
    }

    /**
     * A value of a type's wildcard interface ({@link CSharpWildcardInterfaces}), raw or {@code ?} in Java, where the
     * type itself is expected with arguments C# can name here.
     */
    private static boolean wildcardIntoGeneric(Expression inner, ParameterizedType target) {
        ParameterizedType from = inner.parameterizedType();
        if (from == null || from.arrays() != 0 || target.arrays() != 0 || from.typeInfo() == null
            || !from.typeInfo().equals(target.typeInfo()) || target.parameters().isEmpty()
            || !CSharpWildcardInterfaces.isWildcardUse(from) || CSharpWildcardInterfaces.isWildcardUse(target)
            || inner instanceof NullConstant || inner instanceof Lambda || inner instanceof MethodReference) {
            return false;
        }
        return target.parameters().stream().allMatch(a -> a.wildcard() == null && !constructorTypeParameter(a))
               && writable(target, List.of()) && ownTypeParameters(target);
    }

    /**
     * A value of a raw type that C# prints with {@code object} arguments (no wildcard interface), a variable or a
     * call's result, where the type itself is expected with arguments C# can name here: Java's unchecked
     * conversion, which C#'s reified generics check at run time, as Java's would have at the first use.
     */
    private static boolean rawIntoGeneric(Expression inner, ParameterizedType target) {
        ParameterizedType from = inner.parameterizedType();
        if (from == null || from.arrays() != 0 || target.arrays() != 0 || from.typeInfo() == null
            || !from.typeInfo().equals(target.typeInfo()) || target.parameters().isEmpty() || !raw(from)
            || !CSharpNames.translated(from.typeInfo()) || CSharpWildcardInterfaces.isWildcardUse(from)
            || CSharpWildcardInterfaces.isWildcardUse(target)) {
            return false;
        }
        // a variable declared raw, or a call of a method declared to return the raw type; not a generic method's
        // result Java inferred raw from a raw argument, which C# infers from the argument as it prints it
        boolean declaredRaw = inner instanceof VariableExpression
                              || inner instanceof MethodCall mc && raw(mc.methodInfo().returnType());
        return declaredRaw && target.parameters().stream().allMatch(a -> a.wildcard() == null && !constructorTypeParameter(a))
               && writable(target, List.of()) && ownTypeParameters(target);
    }

    /**
     * {@code m.keySet()} or {@code m.entrySet()} ({@code view}) where a Set, C#'s ISet, is expected; a map whose C#
     * type has its own Keys, not a read-only one.
     */
    private static boolean mapViewAsSet(Expression inner, ParameterizedType target, String view) {
        if (!(inner instanceof MethodCall mc) || mc.object() == null || !view.equals(mc.methodInfo().name())
            || !mc.methodInfo().parameters().isEmpty() || target.arrays() != 0 || target.typeInfo() == null) {
            return false;
        }
        TypeInfo declaring = mc.methodInfo().typeInfo();
        boolean mapKeySet = "java.util.Map".equals(declaring.fullyQualifiedName())
                            || mc.methodInfo().overrides().stream().anyMatch(o -> "java.util.Map".equals(o.typeInfo()
                .fullyQualifiedName()));
        if (!mapKeySet || CSharpNames.translated(declaring)) return false;
        if (CSharpContext.program().readOnly(mc.object())) return false;
        String fqn = target.typeInfo().fullyQualifiedName();
        return "java.util.Set".equals(fqn) || "java.util.SequencedSet".equals(fqn);
    }

    /**
     * A cast to a raw generic type, {@code (Map) m}, whose value goes where the type is expected with type arguments,
     * none a wildcard or a type parameter C# would not have in scope: the cast is to the target.
     */
    private static boolean rawCastInto(Expression inner, ParameterizedType target) {
        if (!(inner instanceof Cast cast) || target.arrays() != 0 || target.typeInfo() == null
            // a method group or a lambda takes its delegate's type exactly: no cast of it is the target's
            || cast.expression() instanceof MethodReference || cast.expression() instanceof Lambda) {
            return false;
        }
        ParameterizedType to = cast.parameterizedType();
        if (to == null || to.arrays() != 0 || to.typeInfo() == null || !to.typeInfo().equals(target.typeInfo())
            || !to.parameters().isEmpty() || to.typeInfo().typeParameters().isEmpty()
            || target.parameters().size() != to.typeInfo().typeParameters().size()) {
            return false;
        }
        return target.parameters().stream().allMatch(a -> a.wildcard() == null && !constructorTypeParameter(a))
               && writable(target, List.of()) && ownTypeParameters(target);
    }

    /**
     * Whether each type parameter {@code t} mentions is the current method's or the current type's (or an enclosing
     * type's): not a superclass's, of a super constructor's parameter, which the subclass may name otherwise.
     */
    static boolean ownTypeParameters(ParameterizedType t) {
        if (t.isTypeParameter()) {
            var owner = t.typeParameter().getOwner();
            if (owner == null) return false;
            if (owner.isRight()) return owner.getRight().equals(CSharpContext.currentMethod());
            for (TypeInfo at = CSharpContext.currentType(); at != null; at = CstQueries.enclosing(at)) {
                if (at.equals(owner.getLeft())) return true;
            }
            return false;
        }
        return t.parameters().stream().allMatch(CSharpExpressionPrinter::ownTypeParameters);
    }

    /**
     * An array of a type parameter where an array of Object is expected, as many dimensions: C# converts it only for
     * a type parameter it knows to be a reference type, of a class bound.
     */
    private static boolean covariantArray(Expression inner, ParameterizedType target) {
        ParameterizedType from = inner.parameterizedType();
        if (from == null || target.arrays() == 0 || from.arrays() != target.arrays() || !from.isTypeParameter()
            || target.typeInfo() == null || !target.isJavaLangObject() && !"java.lang.Object".equals(target.typeInfo()
                .fullyQualifiedName())) {
            return false;
        }
        return from.typeParameter().typeBounds().stream().allMatch(b -> b.isJavaLangObject()
                                                                         || b.typeInfo() != null && b.typeInfo().isInterface());
    }

    /** A generic constructor's own type parameter, which C# erases to object: it has no generic constructors. */
    private static boolean constructorTypeParameter(ParameterizedType t) {
        if (!t.isTypeParameter() || t.arrays() != 0) return false;
        var owner = t.typeParameter().getOwner();
        return owner != null && owner.isRight() && owner.getRight().isConstructor();
    }

    /** {@code (int) x}; Java's cast to a boxed type, {@code (Integer) o}, becomes the cast to the primitive. */
    static OutputBuilder unboxCast(String primitive, Expression value, Qualification q) {
        Expression inner = unwrap(value);
        Expression operand = inner instanceof Cast cast && CSharpTypeName.valueReference(cast.parameterizedType())
                ? cast.expression() : value;
        return castTo(primitive, CSharpNullability.unboxed(operand, receiver(operand, q)));
    }

    /** A JDK exception's constructor of its cause, an UncheckedIOException's of an IOException too. */
    private static boolean causeOnly(MethodInfo method) {
        return method != null && method.isConstructor() && !CSharpNames.translated(method.typeInfo())
               && method.parameters().size() == 1
               && throwable(method.parameters().getFirst().parameterizedType().typeInfo())
               && throwable(method.typeInfo());
    }

    private static boolean throwable(TypeInfo t) {
        return t != null && ("java.lang.Throwable".equals(t.fullyQualifiedName())
                             || CstQueries.superclasses(t).stream()
                                     .anyMatch(s -> "java.lang.Throwable".equals(s.fullyQualifiedName())));
    }

    /**
     * Another method of the same name and number of parameters, in {@code method}'s class or a superclass, or another
     * constructor, takes a different reference type at {@code i}: a bare null there is ambiguous in C#. Not a type
     * parameter, whose null is {@code default}.
     */
    private static boolean nullPicksOverload(MethodInfo method, int i) {
        if (i >= method.parameters().size()) return false;
        ParameterizedType t = method.parameters().get(i).parameterizedType();
        if (t == null || t.isTypeParameter() || t.isPrimitiveExcludingVoid()) return false;
        return overloads(method).anyMatch(m -> m != method && m.parameters().size() == method.parameters().size()
                                        && m.parameters().get(i).parameterizedType() != null
                                        && !m.parameters().get(i).parameterizedType().isPrimitiveExcludingVoid()
                                        && !t.equals(m.parameters().get(i).parameterizedType()));
    }

    /** The type that {@code method} is called on, or creates, in the call being printed; null when not known. */
    private static ParameterizedType receiverType(MethodInfo method) {
        if (method.isConstructor()) {
            return CSharpContext.currentCall() instanceof ConstructorCall cc && cc.constructor() == method
                    ? CSharpContext.created(cc) : null;
        }
        MethodCall mc = CSharpContext.get(CALL);
        return mc != null && mc.methodInfo() == method && mc.object() != null ? mc.object().parameterizedType() : null;
    }

    /**
     * A boxed value passed to an {@code Object} where another overload, or another constructor, has a primitive:
     * Java's reference picks the {@code Object} one, the value type C# makes of it the other.
     */
    private static boolean unboxingPicksOverload(Expression value, MethodInfo method, int i) {
        ParameterizedType type = unwrap(value).parameterizedType();
        ParameterizedType t = parameterType(method, i);
        if (type == null || !type.isBoxedExcludingVoid() || t == null || !t.isJavaLangObject() || t.arrays() != 0
            || !CSharpNames.translated(method.typeInfo())) return false;
        return overloads(method).anyMatch(m -> m != method && m.parameters().size() == method.parameters().size()
                && m.parameters().get(i).parameterizedType() != null
                && m.parameters().get(i).parameterizedType().isPrimitiveExcludingVoid()
                && m.parameters().get(i).parameterizedType().arrays() == 0);
    }

    /** The methods of {@code method}'s name in its class and superclasses, or the constructors; itself included. */
    private static Stream<MethodInfo> overloads(MethodInfo method) {
        return method.isConstructor() ? method.typeInfo().constructors().stream()
                : CstQueries.classChain(method.typeInfo()).stream().flatMap(c -> c.methods().stream())
                .filter(m -> m.name().equals(method.name()));
    }

    /*
     A parameter's type as the call has it (maddi#239): Execute<string>(null, c) of Execute<TResult>(Func<C, TResult>, C)
     casts the null to Func<C, string>; the method's type parameters from the call's arguments, the type's from the
     receiver. Unchanged without the call or where they are not known.
     */
    private static ParameterizedType callSubstituted(MethodInfo method, ParameterizedType t) {
        MethodCall mc = CSharpContext.get(CALL);
        if (mc == null || mc.methodInfo() != method) return t;
        Map<TypeParameter, ParameterizedType> map = new HashMap<>();
        List<ParameterizedType> typeArguments = mc.typeArguments();
        if (typeArguments != null && typeArguments.size() == method.typeParameters().size()) {
            for (int k = 0; k < typeArguments.size(); k++) map.put(method.typeParameters().get(k), typeArguments.get(k));
        }
        Expression object = mc.object();
        ParameterizedType owner = object == null ? null : object.parameterizedType();
        if (owner != null && owner.typeInfo() == method.typeInfo()
            && owner.parameters().size() == method.typeInfo().typeParameters().size()) {
            for (int k = 0; k < owner.parameters().size(); k++) {
                map.put(method.typeInfo().typeParameters().get(k), owner.parameters().get(k));
            }
        }
        return map.isEmpty() ? t : CstSupertypes.substituteDroppingWildcards(t, map);
    }

    /** The {@code i}-th argument of a call of {@code method}: converted to its parameter's type, asserted when null may not go there. */
    private static OutputBuilder argument(Expression value, MethodInfo method, int i, Qualification q) {
        OutputBuilder elements = method != null && method.isConstructor() ? unboundElements(value, method, i, null, q) : null;
        if (elements != null) return elements;
        // query -> maxResults into a Function<Query, Integer>: C#'s Func<Query, int>, whose result is unboxed (returned)
        if (method != null && unwrap(value) instanceof Lambda lambda && i < method.parameters().size()
            && !method.parameters().get(i).isVarArgs()
            && !CstQueries.mentionsTypeParameter(method.parameters().get(i).parameterizedType())
            && lambda.abstractFunctionalTypeInfo() != null) {
            MethodInfo sam = CstSupertypes.singleAbstractMethod(lambda.abstractFunctionalTypeInfo());
            if (sam != null && sam.returnType().isTypeParameter()) CSharpContext.fixedDelegate(lambda.methodInfo());
        }
        // ref x, out x: the variable itself, unconverted (maddi#239); an in argument needs no keyword
        ParameterInfo.Passing passing = method != null && i < method.parameters().size()
                ? method.parameters().get(i).passing() : ParameterInfo.Passing.VALUE;
        // a location a call returns (maddi#239), passed on by reference: ref Unsafe.AsRef(in s.GetPinnableReference())
        if (passing != ParameterInfo.Passing.VALUE && value instanceof MethodCall call
            && call.methodInfo().returnPassing() != ParameterInfo.Passing.VALUE) {
            String keyword = switch (passing) {
                case OUT -> "out";
                case IN -> "in";
                default -> "ref";
            };
            return new OutputBuilderImpl().add(text(keyword)).add(SpaceEnum.ONE).add(print(value, q));
        }
        // a value that is no variable, an interpolated string to Debug.Assert's ref handler: no keyword, as written
        if (passing.assignsArgument() && value instanceof VariableExpression) {
            return new OutputBuilderImpl().add(text(passing == ParameterInfo.Passing.OUT ? "out" : "ref"))
                    .add(SpaceEnum.ONE).add(print(value, q));
        }
        // TestSpec(markdown, expected, null) of TestSpec(…, string extensions) and TestSpec(…, MarkdownPipeline
        // pipeline): a front end that fills in a default, or drops a cast of null, leaves a bare null, which both take
        // (CS0121); the parameter's type picks the one called
        if (method != null && unwrap(value) instanceof NullConstant && nullPicksOverload(method, i)) {
            ParameterizedType t = callSubstituted(method, method.parameters().get(i).parameterizedType());
            String type = CSharpContext.program().facts().nullabilityAnalysed()
                    ? CSharpTypeName.declared(t, false, NullableState.NULLABLE, q) : CSharpTypeName.of(t, q);
            return castTo(type, text("null"));
        }
        // Marshal(TimeSpan v) of an adapter's XmlAdapter<string, TimeSpan>: the value type
        if (method != null && unboxedValue(value) && CSharpMethodPrinter.plainParameter(method, i)) {
            return unboxCast(CSharpTypeName.argument(value.parameterizedType(), q), value, q);
        }
        // Integer.valueOf(i) into an Object where another overload has an int: the int it is in C# would pick that one
        if (method != null && unboxingPicksOverload(value, method, i)) {
            return castTo("object", operand(PrecedenceEnum.UNARY, value, q));
        }
        // an Integer that may be null into a T that is int? for this receiver (CSharpNullArguments): as it is
        if (method != null && unwrap(value).parameterizedType() != null && !(unwrap(value) instanceof NullConstant)
            && unwrap(value).parameterizedType().isBoxedExcludingVoid()
            && CSharpNullArguments.nullable(receiverType(method), parameterType(method, i))) {
            return print(value, q);
        }
        ParameterizedType target = argumentTarget(value, method, i);
        if (method != null && target != null && rawArray(unwrap(value), target)) {
            target = rawArrayTarget((ConstructorCall) unwrap(value), method, i, target);
        }
        // a constructor's T created as a struct, new Range<DateOnly>(from): the value type, as a type argument is
        ParameterizedType declared = parameterType(method, i);
        // an enum's X? into a type parameter that is X for this call (a TwoWayHashMap<CheckBoxType, string>'s
        // GetByKey(K)): cast, as C# has no flow typing of Nullable<X> (CSharpValueNulls)
        if (declared != null && declared.isTypeParameter() && declared.arrays() == 0) {
            ParameterizedType concrete = callSubstituted(method, declared);
            if (concrete != null && !concrete.isTypeParameter() && CSharpValueNulls.unboxes(unwrap(value), concrete)) {
                return CSharpNullability.intoParameter(value, method, i,
                        unboxCast(CSharpTypeName.of(concrete, q), value, q));
            }
        }
        if (declared != null && declared.isTypeParameter() && declared.arrays() == 0 && target != null
            && !target.isTypeParameter() && CSharpTypeName.valueReference(target) && unboxed(unwrap(value))) {
            return CSharpNullability.intoParameter(value, method, i,
                    unboxCast(CSharpTypeName.argument(unwrap(value).parameterizedType(), q), value, q));
        }
        // throwIfNull(T extends Enum<T>) of an enum's X?: Nullable<X> meets no bound of T, where T : Enum (CS0312;
        // iText layout's TextRenderer), the value type does
        if (declared != null && declared.isTypeParameter() && declared.arrays() == 0
            && declared.typeParameter().typeBounds().stream().anyMatch(b -> !b.isJavaLangObject())
            && unboxed(unwrap(value)) && !unwrap(value).parameterizedType().isBoxedExcludingVoid()) {
            return CSharpNullability.intoParameter(value, method, i,
                    unboxCast(CSharpTypeName.argument(unwrap(value).parameterizedType(), q), value, q));
        }
        // HashMap::new as a generic method's Supplier<Result_>: Java infers Result_ from where the reference goes, a
        // Map<Key, Value>, C# from the lambda's result, which is cast to it: () => (IDictionary<Key, Value>) new Dictionary…
        ParameterizedType inferred = unwrap(value) instanceof MethodReference mr ? resultInferred(mr, method, i) : null;
        if (inferred != null) {
            MethodReference mr = (MethodReference) unwrap(value);
            return CSharpNullability.intoParameter(value, method, i,
                    adapted(mr.parameterizedType(), methodReference(mr, inferred, q), q));
        }
        // a List that is C#'s IList (lists=ilist) where a program method's List<? extends T> is expected, C#'s
        // IReadOnlyList<T> (or Collection<? extends T>, IReadOnlyCollection<T>): IList is none, the list it is may be;
        // AsReadOnlyList() gives it as one, covariant. Not a
        // library method's: its rule may pass the argument on as its result (Collections.unmodifiableList)
        if (target != null && method != null && CSharpNames.translated(method.typeInfo())
            && iListToReadOnly(unwrap(value), target)) {
            Expression inner = unwrap(value);
            CSharpContext.using(CSharpCompat.NAMESPACE);
            OutputBuilder list = inner instanceof VariableExpression || inner instanceof MethodCall ? print(inner, q)
                    : new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(print(inner, q))
                    .add(SymbolEnum.RIGHT_PARENTHESIS);
            return CSharpNullability.intoParameter(value, method, i,
                    list.add(SymbolEnum.DOT).add(text("AsReadOnlyList()")));
        }
        boolean captured = method != null && i < method.parameters().size() && CSharpWildcards.capturedParameter(method, i);
        if (method != null && i < method.parameters().size()) {
            target = CSharpValueNulls.target(target, CSharpValueNulls.nullable(method.parameters().get(i)));
        }
        return CSharpNullability.intoParameter(value, method, i, converted(value, target, q, !captured));
    }

    /**
     * The result type of a constructor reference passed where the called method infers a type parameter of its own from
     * the functional interface's result, when that is another type than the one created; null otherwise.
     */
    private static ParameterizedType resultInferred(MethodReference mr, MethodInfo method, int i) {
        if (!mr.methodInfo().isConstructor() || method == null || method.typeParameters().isEmpty()
            || i >= method.parameters().size() || method.parameters().get(i).isVarArgs()) {
            return null;
        }
        ParameterizedType formal = method.parameters().get(i).parameterizedType();
        TypeInfo functional = formal.typeInfo();
        if (formal.arrays() != 0 || functional == null || formal.parameters().size() != functional.typeParameters().size()) {
            return null;
        }
        MethodInfo sam = CstSupertypes.singleAbstractMethod(functional);
        if (sam == null || sam.isVoid() || !sam.returnType().isTypeParameter() || sam.returnType().arrays() != 0) return null;
        int index = functional.typeParameters().indexOf(sam.returnType().typeParameter());
        if (index < 0) return null;
        ParameterizedType r = formal.parameters().get(index);
        if (!r.isTypeParameter() || !r.typeParameter().isMethodTypeParameter()
            || !method.typeParameters().contains(r.typeParameter())) {
            return null;
        }
        ParameterizedType result = mr.concreteReturnType();
        ParameterizedType created = mr.scope().parameterizedType();
        return result != null && result.arrays() == 0 && result.typeInfo() != null && created != null
               && created.arrays() == 0 && !result.typeInfo().equals(created.typeInfo())
               && result.typeInfo().isInterface() && writable(result, method.typeParameters()) ? result : null;
    }

    /**
     * The type an argument converts to: its parameter's; for a variable arity parameter, the array type when the
     * argument is the array itself, a raw {@code new BiJoiner[] { joiner }} that becomes {@code new IBiJoiner<A, B>[]}.
     */
    private static ParameterizedType argumentTarget(Expression value, MethodInfo method, int i) {
        ParameterizedType target = parameterType(method, i);
        if (target != null || method == null || i != method.parameters().size() - 1) return createdTypeArguments(target, method);
        ParameterInfo p = method.parameters().get(i);
        ParameterizedType type = value.parameterizedType();
        return p.isVarArgs() && type != null && type.arrays() == p.parameterizedType().arrays()
                ? createdTypeArguments(p.parameterizedType(), method) : null;
    }

    /**
     * The type of a raw array created as the {@code i}-th argument, {@code new Function[] { length, twice }} for a
     * {@code <A, P> P first(Function<A, P>[] all, A a)}: the parameter's, {@code formal}, whose type parameters C# cannot
     * name here (CS0246) as the call has them. Those of the method's type from the receiver, the method's own from the
     * array's elements, then from the other arguments; {@code object} where these do not say, as Java's raw type.
     */
    private static ParameterizedType rawArrayTarget(ConstructorCall array, MethodInfo method, int i,
                                                    ParameterizedType formal) {
        Map<TypeParameter, ParameterizedType> map = new HashMap<>();
        MethodCall mc = CSharpContext.get(CALL);
        if (mc != null && mc.methodInfo() != method) mc = null;
        TypeInfo owner = method.typeInfo();
        if (!method.isStatic() && !owner.typeParameters().isEmpty()) {
            boolean own = mc == null || mc.object() == null || mc.objectIsImplicit();
            TypeInfo current = CSharpContext.currentType();
            ParameterizedType receiver = !own ? mc.object().parameterizedType()
                    : current == null ? null : current.asParameterizedType();
            ParameterizedType seen = receiver == null ? null : CstSupertypes.asSeen(receiver, owner);
            if (seen != null) map.putAll(CstSupertypes.typeArguments(seen));
        }
        List<TypeParameter> generic = method.typeParameters();
        if (mc != null && !generic.isEmpty()) {
            if (mc.typeArguments().size() == generic.size()) {
                for (int k = 0; k < generic.size(); k++) map.put(generic.get(k), mc.typeArguments().get(k));
            }
            if (array.arrayInitializer() != null) {
                commonArguments(formal.copyWithOneFewerArrays(), array.arrayInitializer().expressions(), generic)
                        .forEach(map::putIfAbsent);
            }
            for (int k = 0; k < method.parameters().size() && k < mc.parameterExpressions().size(); k++) {
                if (k != i && !method.parameters().get(k).isVarArgs()) {
                    commonArguments(method.parameters().get(k).parameterizedType(),
                            List.of(mc.parameterExpressions().get(k)), generic).forEach(map::putIfAbsent);
                }
            }
        }
        map.values().removeIf(a -> !writable(a, List.of()));
        List<TypeParameter> unknown = Stream.concat(generic.stream(), owner.typeParameters().stream()
                .filter(tp -> !CSharpContext.inScope(tp))).filter(tp -> !map.containsKey(tp)).toList();
        ParameterizedType known = unknown.isEmpty() ? formal : CSharpTypeName.erasedToWildcards(formal, unknown);
        return map.isEmpty() ? known : CstSupertypes.substitute(known, map);
    }

    /** What {@code values} of type {@code formal} make of {@code generic}'s type parameters, where they agree. */
    private static Map<TypeParameter, ParameterizedType> commonArguments(ParameterizedType formal, List<Expression> values,
                                                                         List<TypeParameter> generic) {
        Map<TypeParameter, Set<ParameterizedType>> found = new HashMap<>();
        for (Expression value : values) {
            Expression inner = unwrap(value);
            if (inner instanceof NullConstant || inner instanceof Lambda || inner instanceof MethodReference) continue;
            Map<TypeParameter, ParameterizedType> inferred = new HashMap<>();
            match(formal, typeInCSharp(inner), generic, inferred);
            inferred.forEach((tp, a) -> found.computeIfAbsent(tp, x -> new HashSet<>()).add(a));
        }
        Map<TypeParameter, ParameterizedType> common = new HashMap<>();
        found.forEach((tp, all) -> {
            if (all.size() == 1 && !all.iterator().next().isPrimitiveExcludingVoid()) common.put(tp, all.iterator().next());
        });
        return common;
    }

    /**
     * A constructor's parameter type with the class's type parameters the type arguments it is created with:
     * {@code new DefaultBiJoiner(new Function[0])}, raw in a static member, is
     * {@code new DefaultBiJoiner<object, object>(new Func<object, object>[0])}, not the class's {@code A}, out of scope.
     */
    private static ParameterizedType createdTypeArguments(ParameterizedType target, MethodInfo method) {
        if (target == null || method == null || !method.isConstructor()) return target;
        if (!(CSharpContext.currentCall() instanceof ConstructorCall cc) || !cc.callsConstructorOfCreatedType()
            || cc.constructor() != method) return target;
        ParameterizedType created = CSharpContext.created(cc);
        // created raw, new DefaultBiJoiner(new Function[0], …) in a static member: C#'s of object, whose parameter
        // is no conversion's target; the raw array is its own Func<object, object>[]
        if (created != null && created.typeInfo() != null && created.parameters().isEmpty()
            && !created.typeInfo().typeParameters().isEmpty() && CstQueries.mentionsAny(target,
                created.typeInfo().typeParameters())) {
            return null;
        }
        if (created == null || created.typeInfo() == null
            || created.parameters().size() != created.typeInfo().typeParameters().size()) {
            return target;
        }
        return CstSupertypes.substituteDroppingWildcards(target, CstSupertypes.typeArguments(created));
    }

    /** The type of the {@code i}-th parameter of {@code method}; null for a variable arity one. */
    static ParameterizedType parameterType(MethodInfo method, int i) {
        if (method == null || i >= method.parameters().size()) return null;
        ParameterInfo p = method.parameters().get(i);
        return p.isVarArgs() ? null : p.parameterizedType();
    }

    /**
     * An argument of a call printed by a template: as {@link #converted}, and a collection's {@code Object} parameter, of {@code get}, {@code contains},
     * {@code remove}, is its element or key: a type argument, the value type itself in C#.
     */
    private static OutputBuilder templateArgument(MethodCall mc, int i, Expression value, Qualification q) {
        MethodInfo method = mc.methodInfo();
        OutputBuilder elements = mc.object() == null ? null
                : unboundElements(value, method, i, mc.object().parameterizedType(), q);
        if (elements != null) return elements;
        ParameterizedType type = parameterType(method, i);
        Expression inner = unwrap(value);
        boolean elementOrKey = type != null && type.arrays() == 0
                               && (type.isJavaLangObject() || type.isTypeParameter() && !type.typeParameter().isMethodTypeParameter())
                               && "java.util".equals(method.typeInfo().packageName())
                               && !method.typeInfo().typeParameters().isEmpty();
        if (elementOrKey && type.isJavaLangObject() && unboxed(inner)) {
            return unboxCast(CSharpTypeName.argument(inner.parameterizedType(), q), value, q);
        }
        // a library's parameter of a struct, TimeSpan, is the value type
        if (type != null && !type.isTypeParameter() && CSharpTypeName.valueReference(type) && unboxedValue(value)) {
            return unboxCast(CSharpTypeName.argument(inner.parameterizedType(), q), value, q);
        }
        // an X? (an enum's, an Integer's int?) as the element of a collection factory, Collections.singletonList(k)
        // a List<X>'s, whose type argument is the value type itself (iText sign's KeyUsageExtension, CS1950): cast
        if (type != null && type.isTypeParameter() && type.typeParameter().isMethodTypeParameter() && method.isStatic()
            && COLLECTION_FACTORIES.contains(method.typeInfo().fullyQualifiedName()) && type.arrays() == 0
            && unboxed(inner)) {
            return unboxCast(CSharpTypeName.argument(inner.parameterizedType(), q), value, q);
        }
        // the method's own type parameter is whatever the template makes of it: Objects.requireNonNullElse(i, 0) is
        // i ?? 0, of the int? itself
        if (type != null && type.isTypeParameter() && type.typeParameter().isMethodTypeParameter() && unboxed(inner)) {
            type = null;
        }
        // and a null literal stays null: Optional.ofNullable(null) is the template's $1, whose default would have no
        // type in (default) != null (CS0034)
        if (type != null && type.isTypeParameter() && type.typeParameter().isMethodTypeParameter()
            && inner instanceof NullConstant) {
            type = null;
        }
        // the library type's own T as the receiver has it: reduce(NONE, …) of a Stream<DefaultBiJoiner<A, B>> and a raw NONE
        ParameterizedType seen = asReceiverHasIt(mc, type);
        // an enum's X? into a library collection of X (a List<WellTaggedPdfConformance>'s add, after a null check):
        // cast, as C# has no flow typing of Nullable<X> (CSharpValueNulls)
        if (seen != null && CSharpValueNulls.unboxes(inner, seen)) {
            return CSharpNullability.intoParameter(value, method, i, elementOrKey,
                    unboxCast(CSharpTypeName.of(seen, q), value, q));
        }
        if (seen != null && (rawIntoGeneric(inner, seen) || wildcardIntoGeneric(inner, seen))) type = seen;
        return CSharpNullability.intoParameter(value, method, i, elementOrKey, converted(value, type, q));
    }

    /** The JDK's types whose static methods make a collection of their arguments: the element is not nullable. */
    private static final Set<String> COLLECTION_FACTORIES = Set.of("java.util.Collections", "java.util.List",
            "java.util.Set", "java.util.Arrays", "java.util.EnumSet");

    /** A type parameter of the called method's type, as the receiver's type has it; null when there is none. */
    private static ParameterizedType asReceiverHasIt(MethodCall mc, ParameterizedType type) {
        MethodInfo method = mc.methodInfo();
        if (type == null || !type.isTypeParameter() || type.arrays() != 0 || type.typeParameter().isMethodTypeParameter()
            || method.isStatic() || mc.object() == null || mc.object().parameterizedType() == null
            || mc.object().parameterizedType().typeInfo() == null) {
            return null;
        }
        ParameterizedType seen = CstSupertypes.asSeen(mc.object().parameterizedType(), method.typeInfo());
        if (seen == null) return null;
        ParameterizedType substituted = CstSupertypes.substitute(type, CstSupertypes.typeArguments(seen));
        return substituted.isTypeParameter() || substituted.typeInfo() == null ? null : substituted;
    }

    /**
     * A diamond of raw arguments, {@code new DefaultBiJoiner<>(newLeftMappings, …)} of a {@code new Function[n]}: Java
     * infers the raw type, which converts to the {@code DefaultBiJoiner<A, B>} returned unchecked; C# creates it with
     * the target's type arguments, or those of the class that make it the target, a supertype's. Null
     * when the creation is not such a diamond, or the target does not determine them.
     */
    private static ParameterizedType erasedDiamond(Expression e, ParameterizedType target) {
        if (!(e instanceof ConstructorCall cc) || cc.anonymousClass() != null || cc.diamond() == null
            || !cc.diamond().isYes() || target.arrays() != 0 || target.typeInfo() == null) {
            return null;
        }
        ParameterizedType type = cc.parameterizedType();
        TypeInfo created = type.typeInfo();
        if (created == null || type.arrays() != 0 || created.typeParameters().isEmpty()
            || !type.parameters().stream().allMatch(ParameterizedType::isJavaLangObject)) {
            return null;
        }
        List<TypeParameter> own = created.typeParameters();
        Map<TypeParameter, ParameterizedType> inferred = new HashMap<>();
        ParameterizedType asTarget = created.equals(target.typeInfo()) ? created.asParameterizedType()
                : CstSupertypes.asSeen(created, target.typeInfo());
        if (asTarget != null) match(asTarget, target, own, inferred);
        List<ParameterizedType> arguments = new ArrayList<>();
        for (TypeParameter tp : own) {
            ParameterizedType t = inferred.get(tp);
            if (t == null || !writable(t, List.of())) return null;
            arguments.add(t);
        }
        if (arguments.stream().allMatch(ParameterizedType::isJavaLangObject)) return null;
        // a raw argument is C#'s of object, Func<object, object>[]: only where its parameter becomes one of object too,
        // the Comparator<T> of a raw Comparator with T object, not the Function<A, ?>[] of a raw Function[]
        Map<TypeParameter, ParameterizedType> bound = new HashMap<>();
        for (int i = 0; i < own.size(); i++) bound.put(own.get(i), arguments.get(i));
        List<ParameterInfo> parameters = !cc.callsConstructorOfCreatedType() ? List.of() : cc.constructor().parameters();
        for (int i = 0; i < parameters.size() && i < cc.parameterExpressions().size(); i++) {
            ParameterizedType argument = printedType(cc.parameterExpressions().get(i));
            if (!raw(argument)) continue;
            ParameterizedType formal = CstSupertypes.substituteDroppingWildcards(parameters.get(i).parameterizedType(), bound);
            if (!formal.parameters().stream().allMatch(p -> p.isJavaLangObject() || p.wildcard() != null
                                                            && p.wildcard().isUnbound())
                && !storedAs(cc.parameterExpressions().get(i), formal) && !variantRaw(argument, formal)) {
                return null;
            }
        }
        return type.withParameters(arguments);
    }

    /**
     * A static final empty array of a raw type, {@code FastSparseSet[] EMPTY_ARRAY = new FastSparseSet[0]}, where a
     * {@code FastSparseSet<Integer>[]} is expected, Java's unchecked conversion: C#'s field is a
     * {@code FastSparseSet<object>[]}, and no such array (CS0029); an empty one has no elements to share.
     */
    private static boolean emptyRawArray(Expression inner, ParameterizedType target) {
        if (!(inner instanceof VariableExpression ve) || !(ve.variable() instanceof FieldReference fr)) return false;
        FieldInfo field = fr.fieldInfo();
        ParameterizedType type = field.type();
        if (!field.isStatic() || !field.isFinal() || type == null || !raw(type) || type.arrays() == 0
            || type.arrays() != target.arrays() || !type.typeInfo().equals(target.typeInfo())
            || target.parameters().isEmpty() || !writable(target, List.of()) || field.initializer() == null) {
            return false;
        }
        Expression init = unwrap(field.initializer());
        ArrayInitializer elements = init instanceof ArrayInitializer ai ? ai
                : init instanceof ConstructorCall cc ? cc.arrayInitializer() : null;
        if (elements != null) return elements.expressions().isEmpty();
        return init instanceof ConstructorCall cc && !cc.parameterExpressions().isEmpty()
               && CSharpConstants.value(cc.parameterExpressions().getFirst()) instanceof Integer i && i == 0;
    }

    /**
     * The type C# has for a raw local, or for an element of a raw array local, that it declares with type arguments:
     * those of its stored elements or of its initializer ({@link CSharpStatementPrinter#declaredRaw}). Null for others.
     */
    private static ParameterizedType declaredRawLocal(Variable target) {
        int dimensions = 0;
        Variable v = target;
        while (v instanceof DependentVariable dv) {
            dimensions++;
            v = dv.arrayVariable();
        }
        if (!(v instanceof LocalVariable lv)) return null;
        ParameterizedType declared = CSharpStatementPrinter.declaredRaw(lv);
        return declared == null || declared.arrays() < dimensions ? null
                : declared.copyWithArrays(declared.arrays() - dimensions);
    }

    /**
     * The initializer of a static final field of a raw functional type, a lambda, or {@code Function.identity()},
     * where its value goes as the type with arguments: {@code private static final TriFunction TRI_PICK_FIRST =
     * (a, b, c) -> a} returned as a {@code TriFunction<A, B, C, A>}. C#'s field is of object, which no
     * {@code ITriFunction<A, B, C, A>} is; a lambda that captures nothing C# creates once per type arguments. Null
     * otherwise.
     */
    private static Expression constantLambda(Expression inner, ParameterizedType target) {
        if (!(inner instanceof VariableExpression ve) || !(ve.variable() instanceof FieldReference fr)) return null;
        FieldInfo field = fr.fieldInfo();
        ParameterizedType type = field.type();
        if (!field.isStatic() || !field.isFinal() || type == null || !raw(type) || type.arrays() != 0
            || !type.typeInfo().equals(target.typeInfo()) || target.arrays() != 0 || target.parameters().isEmpty()
            || target.parameters().stream().allMatch(ParameterizedType::isJavaLangObject)
            || !writable(target, List.of())) {
            return null;
        }
        Expression init = field.initializer() == null ? null : unwrap(field.initializer());
        // a -> null: null is no value of the target's type parameter B in C#
        if (init instanceof Lambda lambda) {
            Expression returned = CstQueries.returnedValue(CstQueries.own(lambda.methodInfo().methodBody().statements()));
            return returned != null && unwrap(returned) instanceof NullConstant ? null : init;
        }
        if (init instanceof MethodCall mc && mc.methodInfo().isStatic() && mc.parameterExpressions().isEmpty()
            && "identity".equals(mc.methodInfo().name())
            && mc.methodInfo().typeInfo().fullyQualifiedName().startsWith("java.util.function.")) {
            return init;
        }
        return null;
    }

    /**
     * A raw array local whose stored elements give it the formal's type, {@code var copy = new Function[n]} of
     * {@code Function<A, Object>} elements for a {@code Function<A, ?>[]} ({@link CSharpStatementPrinter#storedArrayType}).
     */
    private static boolean storedAs(Expression argument, ParameterizedType formal) {
        if (!(unwrap(argument) instanceof VariableExpression ve) || !(ve.variable() instanceof LocalVariable lv)) {
            return false;
        }
        ParameterizedType stored = CSharpStatementPrinter.storedArrayType(lv);
        return stored != null && sameErased(stored, formal);
    }

    /**
     * A raw library delegate, {@code Comparator} as C#'s {@code Comparison<object>}, converts to the formal's by the
     * delegate's variance: a {@code Comparison<IMove<Solution_>>}, whose {@code in} argument is a reference type
     * (not a type parameter or a value type, which C#'s variance does not convert); an {@code out} argument of
     * {@code object} only.
     */
    private static boolean variantRaw(ParameterizedType argument, ParameterizedType formal) {
        TypeInfo t = argument.typeInfo();
        if (t == null || formal.typeInfo() == null || !t.equals(formal.typeInfo()) || formal.arrays() != 0
            || !CSharpTypeName.libraryDelegate(t)) {
            return false;
        }
        String variance = CSharpVariance.library(t.fullyQualifiedName());
        if (variance == null || variance.length() != formal.parameters().size()) return false;
        for (int i = 0; i < formal.parameters().size(); i++) {
            ParameterizedType a = formal.parameters().get(i);
            boolean reference = a.wildcard() == null && a.arrays() == 0 && !a.isTypeParameter() && a.typeInfo() != null
                                && !a.isPrimitiveExcludingVoid() && !CSharpTypeName.valueReference(a);
            boolean ok = switch (variance.charAt(i)) {
                case '-' -> reference;
                case '+' -> a.isJavaLangObject();
                default -> a.isJavaLangObject();
            };
            if (!ok) return false;
        }
        return true;
    }

    /** The same type, a wildcard, a constructor's type parameter or Object alike: C#'s object each. */
    private static boolean sameErased(ParameterizedType a, ParameterizedType b) {
        boolean objectA = a.isJavaLangObject() || a.wildcard() != null && a.wildcard().isUnbound()
                          || constructorTypeParameter(a);
        boolean objectB = b.isJavaLangObject() || b.wildcard() != null && b.wildcard().isUnbound()
                          || constructorTypeParameter(b);
        if (objectA || objectB) return objectA && objectB && a.arrays() == b.arrays();
        if (a.arrays() != b.arrays()) return false;
        if (a.isTypeParameter() || b.isTypeParameter()) {
            return a.isTypeParameter() && b.isTypeParameter() && a.typeParameter().equals(b.typeParameter());
        }
        if (a.typeInfo() == null || !a.typeInfo().equals(b.typeInfo()) || a.parameters().size() != b.parameters().size()) {
            return false;
        }
        for (int i = 0; i < a.parameters().size(); i++) {
            if (!sameErased(a.parameters().get(i), b.parameters().get(i))) return false;
        }
        return true;
    }

    /** An expression's type as C# prints it: a raw local's is its initializer's ({@link CSharpStatementPrinter#rawFromInitializer}). */
    private static ParameterizedType printedType(Expression e) {
        if (unwrap(e) instanceof VariableExpression ve && ve.variable() instanceof LocalVariable lv) {
            ParameterizedType fromInitializer = CSharpStatementPrinter.rawFromInitializer(lv);
            if (fromInitializer != null) return fromInitializer;
        }
        return e.parameterizedType();
    }

    /** A generic type without its type arguments, {@code Function[]}. */
    private static boolean raw(ParameterizedType t) {
        return t != null && t.typeInfo() != null && !t.typeInfo().typeParameters().isEmpty() && t.parameters().isEmpty();
    }

    private static boolean rawArray(Expression e, ParameterizedType target) {
        if (!(e instanceof ConstructorCall cc) || cc.anonymousClass() != null) return false;
        ParameterizedType type = cc.parameterizedType();
        return type.arrays() > 0 && type.arrays() == target.arrays() && type.typeInfo() != null
               && type.typeInfo().equals(target.typeInfo()) && type.parameters().isEmpty()
               && !target.parameters().isEmpty();
    }

    /** The value of a {@code return} in the current method or lambda. */
    static OutputBuilder returned(Expression value, Qualification q) {
        MethodInfo method = CSharpContext.currentMethod();
        // return ref x, => ref x: the location itself, unconverted (maddi#239)
        if (method != null && method.returnPassing() != ParameterInfo.Passing.VALUE) {
            return new OutputBuilderImpl().add(text("ref")).add(SpaceEnum.ONE).add(print(value, q));
        }
        // a lambda's result is its delegate's type argument, an override of T Get()'s the class's: the value type.
        // An override's boxed value too, int GetKey() => (int) key! of an Integer key (CS0266 without the cast)
        if (method != null && (unboxedValue(value) && method.typeInfo().isAnonymous()
                               || CSharpMethodPrinter.plainResult(method) && unboxed(unwrap(value))
                               || CSharpContext.isFixedDelegate(method) && unboxed(unwrap(value)))) {
            return unboxCast(CSharpTypeName.argument(value.parameterizedType(), q), value, q);
        }
        // an async method's value is its task's result: return default of a Task<R> is R's (maddi#239)
        if (method != null && method.isAsync() && value instanceof NullConstant) {
            ParameterizedType task = method.returnType();
            if (task.arrays() == 0 && task.parameters().size() == 1 && task.parameters().getFirst().isTypeParameter()
                && task.parameters().getFirst().arrays() == 0) {
                return text("default");
            }
        }
        return CSharpNullability.intoReturn(value, converted(value, method == null ? null
                : CSharpValueNulls.target(method.returnType(), CSharpValueNulls.nullable(method)), q));
    }

    /**
     * A value of a reference type that is C#'s nullable value type, an {@code Integer}'s {@code int?}
     * ({@link CSharpTypeName#valueReference}): a call or a variable, not a constant or an operation.
     */
    static boolean unboxed(Expression e) {
        ParameterizedType type = e.parameterizedType();
        return CSharpTypeName.valueReference(type) && !plainValue(e)
               && (e instanceof MethodCall || e instanceof VariableExpression && !lambdaParameter(e) || e instanceof Cast
                   || e instanceof Assignment);
    }

    /**
     * Not an {@code X?} in C#: an enum's constant, and a library's field or method of an enum or a struct, which C#
     * declares with the value type ({@code TimeSpan.FromMilliseconds}); a library's {@code Integer} is C#'s
     * {@code int?} still, and a type parameter's result its argument.
     */
    private static boolean plainValue(Expression e) {
        if (e.parameterizedType().isBoxedExcludingVoid()) return false;
        return switch (e) {
            case VariableExpression ve when ve.variable() instanceof FieldReference fr ->
                    CSharpNames.isEnumConstant(fr.fieldInfo()) || !CSharpNames.translated(fr.fieldInfo().owner())
                                                                  && !fr.fieldInfo().type().isTypeParameter();
            case MethodCall mc -> !CSharpNames.translated(mc.methodInfo().typeInfo())
                                  && !mc.methodInfo().returnType().isTypeParameter();
            default -> false;
        };
    }

    /** A lambda's parameter has the delegate's type argument as its type, the value type itself: Func<int, int>. */
    private static boolean lambdaParameter(Expression e) {
        return e instanceof VariableExpression ve && ve.variable() instanceof ParameterInfo pi
               && pi.methodInfo() != null && pi.methodInfo().typeInfo().isAnonymous();
    }

    /** A condition: a {@code Boolean} is unboxed. */
    static OutputBuilder condition(Expression e, Qualification q) {
        Expression inner = unwrap(e);
        return unboxed(inner) && inner.parameterizedType().isBooleanOrBoxedBoolean() ? unboxCast("bool", e, q)
                : print(e, q);
    }

    /** An operand of an arithmetic operator: a boxed one is cast to its value type. */
    private static OutputBuilder unboxedOperand(Precedence precedence, Expression e, Qualification q) {
        Expression inner = unwrap(e);
        return unboxed(inner) && !(inner.parameterizedType().isJavaLangString())
                ? unboxCast(CSharpTypeName.argument(inner.parameterizedType(), q), e, q) : operand(precedence, e, q);
    }

    /** An operand of a boolean operator, {@code !}, {@code &&} or {@code ||}. */
    private static OutputBuilder booleanOperand(Precedence precedence, Expression e, Qualification q) {
        Expression inner = unwrap(e);
        return unboxed(inner) && inner.parameterizedType().isBooleanOrBoxedBoolean() ? unboxCast("bool", e, q)
                : operand(precedence, e, q);
    }

    /**
     * {@code { a, b }}. C# allows nested braces only in a rectangular array's initializer: an element of a jagged
     * array that is itself an initializer is an array creation, {@code { new int[] { 1 }, null }}.
     */
    private static OutputBuilder arrayInitializer(ArrayInitializer ai, ParameterizedType arrayType, Qualification q) {
        if (ai.expressions().isEmpty()) {
            return new OutputBuilderImpl().add(SymbolEnum.LEFT_BRACE).add(SymbolEnum.RIGHT_BRACE);
        }
        ParameterizedType element = arrayType.arrays() > 0 ? arrayType.copyWithOneFewerArrays() : arrayType;
        return ai.expressions().stream().map(x -> x instanceof ArrayInitializer nested
                ? new OutputBuilderImpl().add(KeywordImpl.NEW).add(SpaceEnum.ONE).add(text(CSharpTypeName.of(element, q)))
                        .add(SpaceEnum.ONE).add(arrayInitializer(nested, element, q))
                : unboxedValue(x) ? unboxCast(CSharpTypeName.argument(x.parameterizedType(), q), x, q)
                // an element converted as a value into the element type: a wildcard interface's value cast into the
                // generic type, new ITriFunction<A, B, C, object>[] { (ITriFunction<A, B, C, object>) leftMapping }
                : CSharpNullability.intoElement(x, element, converted(x, element, q))).collect(OutputBuilderImpl.joining(SymbolEnum.COMMA,
                SymbolEnum.LEFT_BRACE, SymbolEnum.RIGHT_BRACE, GuideImpl.defaultGuideGenerator()));
    }

    /** {@code typeof(List<>)} for Java's {@code List.class}: the unbound generic type. */
    private static String typeOfArgument(ParameterizedType type, Qualification q) {
        LibraryMapping.TypeMapping bcl = type.typeInfo() == null ? null : CSharpContext.libraries().type(type.typeInfo());
        if (bcl != null && (bcl.template().contains("{") || bcl.dropArguments() || bcl.template().contains("?"))) {
            // Optional.class: Optional<T> is T itself in C#, which has no type of its own
            CSharpContext.message(CSharpPrintCode.UNMAPPED_JDK, null, type.typeInfo().fullyQualifiedName() + ".class");
            return "object";
        }
        // C#'s typeof(List<string>), as written: the constructed type (maddi#239)
        if (CSharpContext.csharpSource() && !type.parameters().isEmpty()) return CSharpTypeName.of(type, q);
        if (type.arrays() == 0 && type.typeInfo() != null && !type.typeInfo().typeParameters().isEmpty()) {
            return CSharpTypeName.name(type.typeInfo(), q) + "<" + ",".repeat(type.typeInfo().typeParameters().size() - 1) + ">";
        }
        return CSharpTypeName.of(type, q);
    }

    /** A JDK method the mapping does not translate: counted, printed with its Java name. */
    private static void unmapped(MethodInfo method, Expression use) {
        if (!CSharpNames.translated(method.typeInfo()) && !"ToString".equals(CSharpNames.method(method))
            && !"Equals".equals(CSharpNames.method(method)) && !"GetHashCode".equals(CSharpNames.method(method))) {
            CSharpContext.message(CSharpPrintCode.UNMAPPED_JDK, use,
                    method.typeInfo().fullyQualifiedName() + "." + method.name() + "/" + method.parameters().size());
        }
    }

    // ---------------------------------------------------------------- lambdas and method references

    /** A lambda of a translated functional interface, which C# has as an interface: in its adapter class. */
    private static OutputBuilder adapted(ParameterizedType functionalType, OutputBuilder lambda, Qualification q) {
        if (functionalType == null || functionalType.typeInfo() == null
            || !CSharpNames.lambdaAdapter(functionalType.typeInfo())) {
            return lambda;
        }
        return new OutputBuilderImpl().add(KeywordImpl.NEW).add(SpaceEnum.ONE)
                .add(text(CSharpNames.lambdaAdapterReference(functionalType.typeInfo(), CSharpTypeName.of(functionalType, q))))
                .add(SymbolEnum.LEFT_PARENTHESIS).add(lambda).add(SymbolEnum.RIGHT_PARENTHESIS);
    }

    /** A type written as a value: the raw type and its arguments ({@link #typeLiteral}). */
    record TypeLiteral(ParameterizedType raw, List<ParameterizedType> arguments) {
    }

    /**
     * An anonymous java.lang.reflect.ParameterizedType whose methods return constants, Java's way of writing the
     * type {@code Map<String, Object>} as a value: .NET's reflection has it, {@code typeof(IDictionary<string, object>)}.
     * Null for any other anonymous class.
     */
    static TypeLiteral typeLiteral(TypeInfo anonymous) {
        if (anonymous.interfacesImplemented().size() != 1 || anonymous.parentClass() != null
            && anonymous.parentClass().typeInfo() != null && !anonymous.parentClass().typeInfo().isJavaLangObject()) {
            return null;
        }
        TypeInfo implemented = anonymous.interfacesImplemented().getFirst().typeInfo();
        if (implemented == null || !"java.lang.reflect.ParameterizedType".equals(implemented.fullyQualifiedName())) {
            return null;
        }
        ParameterizedType raw = null;
        List<ParameterizedType> arguments = null;
        for (MethodInfo m : anonymous.methods()) {
            if (m.isSynthetic()) continue;
            List<Statement> statements = m.methodBody() == null ? List.of()
                    : CstQueries.own(m.methodBody().statements());
            if (statements.size() != 1 || !(statements.getFirst() instanceof ReturnStatement rs) || rs.hasNoValue()) {
                return null;
            }
            Expression returned = unwrap(rs.expression());
            switch (m.name()) {
                case "getRawType" -> {
                    if (!(returned instanceof ClassExpression ce) || ce.type().typeInfo() == null) return null;
                    raw = ce.type();
                }
                case "getActualTypeArguments" -> {
                    ArrayInitializer ai = returned instanceof ArrayInitializer a ? a
                            : returned instanceof ConstructorCall c ? c.arrayInitializer() : null;
                    if (ai == null || !ai.expressions().stream().allMatch(x -> unwrap(x) instanceof ClassExpression)) {
                        return null;
                    }
                    arguments = ai.expressions().stream().map(x -> ((ClassExpression) unwrap(x)).type()).toList();
                }
                case "getOwnerType" -> {
                    if (!(returned instanceof NullConstant)) return null;
                }
                default -> {
                    return null;
                }
            }
        }
        return raw != null && arguments != null && !arguments.isEmpty()
               && arguments.size() == raw.typeInfo().typeParameters().size() ? new TypeLiteral(raw, arguments) : null;
    }

    /** The anonymous class of {@code cc} is printed as a lambda, see {@link #anonymousAsLambda}. */
    static boolean asLambda(ConstructorCall cc) {
        TypeInfo anonymous = cc.anonymousClass();
        if (!CSharpProgram.lambdaLike(anonymous)) return false;
        ParameterizedType functionalType = anonymous.interfacesImplemented().getFirst();
        // a library's that C# has as a delegate too: new Comparator<String>() { compare … } is a Comparison<string>
        return functionalType.typeInfo() != null && (CSharpNames.lambdaAdapter(functionalType.typeInfo())
                                                     || CSharpContext.program().delegate(functionalType.typeInfo())
                                                     || CSharpTypeName.libraryDelegate(functionalType.typeInfo()));
    }

    /**
     * An anonymous class of a translated functional interface that only implements its method, without fields and
     * without using itself: a lambda in the interface's adapter class, {@code new IVisitor.Lambda((string node) => {
     * … })}. Null for any other.
     */
    private static OutputBuilder anonymousAsLambda(ConstructorCall cc, Qualification q) {
        TypeInfo anonymous = cc.anonymousClass();
        if (!asLambda(cc)) return null;
        ParameterizedType functionalType = anonymous.interfacesImplemented().getFirst();
        MethodInfo method = anonymous.methods().stream().filter(m -> !m.isSynthetic()).findFirst().orElseThrow();
        OutputBuilder lambda = lambda(method, () -> method.parameters().stream()
                .map(p -> asDelegateHasIt(functionalType.typeInfo(), p.index(), p.parameterizedType(),
                        CSharpTypeName.argument(p.parameterizedType(), q)) + " " + CSharpContext.declare(p.name()))
                .collect(Collectors.joining(", ", "(", ")")), false, q);
        return adapted(functionalType, lambda, q);
    }

    private static OutputBuilder lambda(Lambda lambda, Qualification q) {
        List<ParameterInfo> params = lambda.parameters();
        // typed as Java wrote it: (int a, int b) -> …; a C# lambda types all its parameters or none
        boolean typed = !lambda.outputVariants().isEmpty()
                        && lambda.outputVariants().stream().allMatch(Lambda.OutputVariant::isTyped);
        TypeInfo functional = lambda.abstractFunctionalTypeInfo();
        // (p0, ref p1) => …: a delegate's ref parameter is one in its lambda too (maddi#239)
        boolean byReference = params.stream().anyMatch(p -> p.passing() != ParameterInfo.Passing.VALUE);
        return lambda(lambda.methodInfo(), () -> params.size() == 1 && !typed && !byReference
                ? CSharpContext.declare(params.getFirst().name())
                : params.stream().map(p -> CSharpMethodPrinter.passing(p) + (typed ? asDelegateHasIt(functional, p.index(), p.parameterizedType(),
                                                    typedParameter(functional, p, q)) + " " : "")
                                           + CSharpContext.declare(p.name()))
                        .collect(Collectors.joining(", ", "(", ")")), true, q);
    }

    /**
     * {@code parameters => body} of {@code method}, a lambda's or an anonymous class's, in a scope of its own, where
     * {@code parameters} declares them: a body that returns a value is that value; with {@code expressionStatement},
     * a body of one expression statement is its expression; any other is a block.
     */
    private static OutputBuilder lambda(MethodInfo method, Supplier<String> parameters, boolean expressionStatement,
                                        Qualification q) {
        OutputBuilder b = new OutputBuilderImpl();
        CSharpContext.pushMethod(method);
        CSharpContext.enterScope(Set.of()); // the parameters'
        try {
            // async x => …: a front end's async lambda (maddi#239)
            if (method.isAsync()) b.add(text("async")).add(SpaceEnum.ONE);
            b.add(text(parameters.get())).add(SymbolEnum.binaryOperator("=>"));
            List<Statement> statements = CstQueries.own(method.methodBody().statements());
            Expression returnedValue = CstQueries.returnedValue(statements);
            if (returnedValue != null) return b.add(returned(returnedValue, q));
            if (expressionStatement && statements.size() == 1 && statements.getFirst() instanceof ExpressionAsStatement eas) {
                // a lambda of a void method: its expression's value is not used
                return b.add(method.isVoid() ? printStatement(eas.expression(), q) : print(eas.expression(), q));
            }
            return b.add(CSharpStatementPrinter.block(method.methodBody(), q));
        } finally {
            CSharpContext.exitScope();
            CSharpContext.popMethod();
        }
    }

    /**
     * A method group where C# has one: {@code Owner.Method} for a static method, {@code receiver.Method} for a bound
     * receiver. A lambda otherwise: {@code (a, b) => a.Method(b)} for an unbound receiver, {@code (a) => new T(a)}
     * for a constructor.
     */
    private static OutputBuilder methodReference(MethodReference mr, Qualification q) {
        return methodReference(mr, null, q);
    }

    /**
     * The type of a method reference's lambda parameter: the delegate's, {@code T?} where the delegate's parameter is
     * nullable ({@link CSharpTypePrinter#delegateParameter}), which a lambda's typed parameter must match (CS8622).
     */
    private static String typedParameter(MethodReference mr, int i, Qualification q) {
        ParameterizedType pt = mr.concreteParameterTypes().get(i);
        TypeInfo functional = mr.parameterizedType() == null ? null : mr.parameterizedType().typeInfo();
        return asDelegateHasIt(functional, i, pt, delegateDeclared(functional, i)
                ? CSharpTypeName.of(pt, q) : CSharpTypeName.argument(pt, q));
    }

    /**
     * The program's delegate declares parameter {@code i} with a type of its own, not a type parameter: as a
     * declaration has it, {@code decimal?} for a {@code BigDecimal}, which the lambda's typed parameter must be
     * (CS1661), where a type argument is {@code decimal}.
     */
    private static boolean delegateDeclared(TypeInfo functional, int i) {
        if (functional == null || !CSharpContext.program().delegate(functional)) return false;
        MethodInfo sam = CSharpProgram.invoked(functional);
        if (sam == null || i >= sam.parameters().size()) return false;
        ParameterizedType declared = sam.parameters().get(i).parameterizedType();
        return !declared.isTypeParameter() || declared.arrays() > 0;
    }

    /**
     * A lambda's typed parameter: as its functional interface has it, a type argument where the interface's method
     * takes a type variable ({@code (Integer i) -> …} for a {@code Function<Integer, R>} is {@code (int i) => …}, as
     * {@code Func<int, R>} takes it, not {@code int?}).
     */
    private static String typedParameter(TypeInfo functional, ParameterInfo p, Qualification q) {
        MethodInfo sam = functional == null ? null : functional.singleAbstractMethod();
        boolean variable = sam != null && p.index() < sam.parameters().size()
                           && sam.parameters().get(p.index()).parameterizedType().isTypeParameter();
        return variable ? CSharpTypeName.argument(p.parameterizedType(), q) : CSharpTypeName.of(p.parameterizedType(), q);
    }

    /** {@code type}, a lambda's typed parameter {@code i}, {@code T?} where the delegate's parameter is nullable. */
    private static String asDelegateHasIt(TypeInfo functional, int i, ParameterizedType pt, String type) {
        if (functional == null || !CSharpContext.program().delegate(functional)) return type;
        MethodInfo sam = CSharpProgram.invoked(functional);
        if (sam == null || i >= sam.parameters().size()) return type;
        NullableState state = CSharpTypePrinter.delegateParameter(functional, sam, sam.parameters().get(i));
        return CSharpTypeName.withNullable(pt, type, state);
    }

    /** {@code resultType}: a constructor reference's result as C# is to infer it, the created value cast to it. */
    private static OutputBuilder methodReference(MethodReference mr, ParameterizedType resultType, Qualification q) {
        MethodInfo method = mr.methodInfo();
        Expression scope = mr.scope();
        int arity = mr.concreteParameterTypes().size();
        List<String> parameters = IntStream.range(0, arity).mapToObj(i -> "p" + i).toList();
        String parameterList = arity == 1 ? parameters.getFirst() : String.join(", ", parameters);
        if (arity != 1) parameterList = "(" + parameterList + ")";
        // String::length is (string p0) => p0.Length: typed, so that a generic method taking it infers its arguments;
        // as the delegate's type arguments, BigDecimal::add's (decimal p0, decimal p1), not decimal?
        boolean unboundReceiver = scope instanceof TypeExpression && !method.isStatic() && !method.isConstructor();
        if (CSharpContext.program().isInvoke(method)) {
            // f::apply of a delegate f: f.Invoke; ExprentIterator::processExprent: (ExprentIterator p0, …) => p0(…)
            if (!unboundReceiver) return new OutputBuilderImpl().add(receiver(scope, q)).add(SymbolEnum.DOT).add(text("Invoke"));
            String typedList = IntStream.range(0, arity).mapToObj(i -> CSharpTypeName.argument(mr.concreteParameterTypes().get(i), q)
                    + " " + parameters.get(i)).collect(Collectors.joining(", ", "(", ")"));
            return text(typedList + " => " + parameters.getFirst() + "("
                        + String.join(", ", parameters.subList(1, parameters.size())) + ")");
        }
        if (unboundReceiver && arity > 0) {
            parameterList = IntStream.range(0, arity).mapToObj(i -> typedParameter(mr, i, q) + " " + parameters.get(i))
                    .collect(Collectors.joining(", ", "(", ")"));
        }
        if (method.isConstructor()) {
            ParameterizedType type = scope.parameterizedType();
            // Triple::new is raw: the type Java inferred for the reference's result, new Triple<A, B, C>(…)
            // (LinkedHashSet::new as an IntFunction<Set<Value>>: LinkedHashSet<E> is a Set<E> through SequencedSet<E>,
            // new LinkedHashSet<Value>(…))
            ParameterizedType result = mr.concreteReturnType();
            boolean raw = type.arrays() == 0 && type.parameters().isEmpty() && type.typeInfo() != null
                          && !type.typeInfo().typeParameters().isEmpty();
            ParameterizedType inferred = raw && result != null && result.arrays() == 0
                                         && result.parameters().stream().allMatch(a -> a.wildcard() == null)
                    ? ownParametersAs(type.typeInfo(), result) : null;
            if (inferred != null) {
                type = inferred;
            } else if (raw) {
                // else from the delegate's parameters: Node::new as a Builder<String, List<String>>, whose
                // (K key, int index, Lifecycle<T> next) are (string, int, ILifecycle<List<string>>)
                type = fromParameters(type, method, mr.concreteParameterTypes());
            }
            String created = type.arrays() > 0
                    ? "new " + CSharpTypeName.element(type.copyWithoutArrays(), q) + "[" + parameters.getFirst() + "]"
                      + "[]".repeat(type.arrays() - 1)
                    : "new " + CSharpTypeName.of(type, q) + "(" + String.join(", ", constructorArguments(type, parameters))
                      + ")";
            if (resultType != null) created = "(" + CSharpTypeName.of(resultType, q) + ") " + created;
            return text(parameterList + " => " + created);
        }
        if (!method.isStatic() && !CSharpNames.translated(method.typeInfo()) && scope.parameterizedType() != null) {
            // NameFactory::get of an interface of the program that extends Supplier: the interface's own Get(), as a
            // call has it (librarySingleAbstractMethodCall), not the delegate's invocation (CS0149)
            MethodInfo sam = CSharpNames.librarySingleAbstractMethod(scope.parameterizedType().typeInfo());
            if (sam != null && sam.name().equals(method.name()) && sam.typeInfo().equals(method.typeInfo())
                && sam.parameters().size() == method.parameters().size()) {
                String own = CSharpNames.pascal(method.name());
                if (!unboundReceiver) return new OutputBuilderImpl().add(receiver(scope, q)).add(SymbolEnum.DOT).add(text(own));
                return text(parameterList + " => " + parameters.getFirst() + "." + own + "("
                            + String.join(", ", parameters.subList(1, parameters.size())) + ")");
            }
        }
        LibraryMapping.Rule rule = CSharpNames.translated(method.typeInfo()) ? null
                : CSharpContext.libraries().call(method, null);
        if (rule != null) {
            // a lambda around the member's translation: String::length is p0 => p0.Length
            rule.namespaces().forEach(CSharpContext::using);
            boolean unbound = scope instanceof TypeExpression && !method.isStatic();
            Supplier<OutputBuilder> receiver = unbound ? () -> text(parameters.getFirst())
                    : scope instanceof TypeExpression te ? () -> text(CSharpTypeName.nameInExpression(te.parameterizedType().typeInfo(), q))
                    : () -> receiver(scope, q);
            List<Supplier<OutputBuilder>> args = parameters.subList(unbound ? 1 : 0, parameters.size())
                    .stream().map(p -> (Supplier<OutputBuilder>) () -> text(p)).toList();
            OutputBuilder body = new CSharpTemplate(receiver, args, args, null, mr.concreteReturnType(),
                    scope.parameterizedType(), q).render(rule.template(false), rule.namespaces());
            if (rule.nullableResult() && CSharpContext.program().facts().nullabilityAnalysed()) {
                // a result C# declares nullable where Java's is not, Class::getName's p0.FullName, as a call has it
                body = (rule.template(false).contains(" ") ? parenthesized(body) : body).add(CSharpNullability.NULL_FORGIVING);
            }
            return new OutputBuilderImpl().add(text(parameterList)).add(SymbolEnum.binaryOperator("=>")).add(body);
        }
        unmapped(method, mr);
        String name = CSharpNames.method(method) + methodGroupTypeArguments(mr, q);
        if (untypedDelegate(mr) && !unboundReceiver) {
            // to System.Delegate, MapPut("/cancel", OrdersApi.CancelOrderAsync): only a method group has a natural
            // type there, and minimal APIs read its parameters' attributes, which a lambda would drop
            return scope instanceof TypeExpression te
                    ? text(CSharpTypeName.nameInExpression(te.parameterizedType().typeInfo(), q) + "." + name)
                    : new OutputBuilderImpl().add(receiver(scope, q)).add(SymbolEnum.DOT).add(text(name));
        }
        // a result the analysis has nullable goes to a delegate whose result is not (CS8621): a method group takes no
        // !, a lambda does, where its receiver is evaluated once anyway, a type or this
        boolean forgiven = !method.isVoid() && CSharpContext.program().facts().nullabilityAnalysed()
                           && CSharpContext.program().facts().nullable(method) == NullableState.NULLABLE;
        // a Long result into a Function's R, C#'s long: a lambda that unboxes, (long) p0.Result()
        String cast = unboxing(mr, method, q);
        // with the analysis, ! as on any unboxing cast: C# thinks the long? may be null (CS8629)
        boolean asserted = forgiven || cast != null && CSharpContext.program().facts().nullabilityAnalysed();
        String arguments = "(" + String.join(", ", parameters) + ")" + (asserted ? "!" : "");
        String prefix = cast == null ? "" : cast;
        // a member C# has as a property, ConstraintRef::id: (ConstraintRef p0) => p0.Id, () => location.ClassName
        String property = method.isStatic() ? null : propertyOf(method);
        if (property != null && (unboundReceiver ? arity == 1 : arity == 0)) {
            OutputBuilder lambda = new OutputBuilderImpl().add(text(parameterList + " =>")).add(SpaceEnum.ONE);
            if (cast != null) lambda.add(text(cast.strip())).add(SpaceEnum.ONE);
            lambda.add(unboundReceiver ? text(parameters.getFirst()) : receiver(scope, q));
            return lambda.add(SymbolEnum.DOT).add(text(property + (asserted ? "!" : "")));
        }
        if (scope instanceof TypeExpression te) {
            String owner = CSharpTypeName.nameInExpression(te.parameterizedType().typeInfo(), q);
            if (method.isStatic()) {
                return text(forgiven || cast != null ? parameterList + " => " + prefix + owner + "." + name + arguments
                        : owner + "." + name);
            }
            // String::length: the first parameter is the receiver
            return text(parameterList + " => " + prefix + parameters.getFirst() + "." + name + "("
                        + String.join(", ", parameters.subList(1, parameters.size())) + ")" + (asserted ? "!" : ""));
        }
        if ((forgiven || cast != null) && scope instanceof VariableExpression ve && ve.variable() instanceof This) {
            OutputBuilder lambda = new OutputBuilderImpl().add(text(parameterList + " =>")).add(SpaceEnum.ONE);
            if (cast != null) lambda.add(text(cast.strip())).add(SpaceEnum.ONE);
            return lambda.add(receiver(scope, q)).add(SymbolEnum.DOT).add(text(name + arguments));
        }
        return new OutputBuilderImpl().add(receiver(scope, q)).add(SymbolEnum.DOT).add(text(name));
    }

    /** A method reference to a type that is no functional interface: C#'s System.Delegate, as the export has it. */
    private static boolean untypedDelegate(MethodReference mr) {
        TypeInfo target = mr.parameterizedType() == null ? null : mr.parameterizedType().typeInfo();
        return target != null && !target.isFunctionalInterface() && target.singleAbstractMethod() == null
               && !CSharpContext.program().delegate(target);
    }

    /** The property C# has for a method, as {@link #member} prints a call of it: a record's component, a getter's. */
    static String propertyOf(MethodInfo method) {
        PropertyInfo declared = CSharpContext.program().declaredProperty(method);
        if (declared != null) {
            return declared.kind() == PropertyInfo.Kind.PROPERTY && declared.getter() == method
                    ? CSharpNames.name(declared.name()) : null;
        }
        String computed = CSharpContext.program().computedProperty(method);
        if (computed != null) return computed;
        CSharpProperties.Property property = CSharpContext.program().accessorOf(method);
        if (property != null) return method == property.getter() ? property.name() : null;
        if (CstQueries.isRecordAccessor(method)) {
            return method.typeInfo().fields().stream().filter(f -> !f.isStatic() && f.name().equals(method.name()))
                    .findFirst().map(CSharpNames::field).orElse(null);
        }
        return null;
    }

    /**
     * {@code (long) }, where a method reference's result is a boxed value, {@code long?}, and its functional
     * interface's result a type parameter, which C# has as the value type itself: {@code Func<State, long>}. Null
     * otherwise.
     */
    private static String unboxing(MethodReference mr, MethodInfo method, Qualification q) {
        if (method.isVoid() || method.isConstructor() || !CSharpTypeName.valueReference(method.returnType())) return null;
        ParameterizedType target = mr.parameterizedType();
        TypeInfo functional = target == null ? null : target.typeInfo();
        MethodInfo sam = functional == null ? null : CstSupertypes.singleAbstractMethod(functional);
        if (sam == null || !sam.returnType().isTypeParameter()) return null;
        return "(" + CSharpTypeName.argument(method.returnType(), q) + ") ";
    }

    /** A raw constructor reference's type, its type arguments from the delegate's parameter types; else as it is. */
    private static ParameterizedType fromParameters(ParameterizedType type, MethodInfo constructor,
                                                    List<ParameterizedType> concrete) {
        List<TypeParameter> own = type.typeInfo().typeParameters();
        if (concrete == null || concrete.size() != constructor.parameters().size()) return type;
        Map<TypeParameter, ParameterizedType> inferred = new HashMap<>();
        for (int i = 0; i < concrete.size(); i++) {
            if (constructor.parameters().get(i).isVarArgs()) return type;
            match(constructor.parameters().get(i).parameterizedType(), concrete.get(i), own, inferred);
        }
        List<ParameterizedType> arguments = new ArrayList<>();
        for (TypeParameter tp : own) {
            ParameterizedType t = inferred.get(tp);
            if (t == null || !writable(t, List.of())) return type;
            arguments.add(t);
        }
        return type.withParameters(arguments);
    }

    /**
     * The created class with the type arguments that make it {@code declared}, where it passes its own type parameters
     * on to that supertype, directly or through others: {@code LinkedHashSet<Value>} of a {@code Set<Value>}.
     */
    private static ParameterizedType ownParametersAs(TypeInfo created, ParameterizedType declared) {
        List<TypeParameter> own = created.typeParameters();
        if (own.isEmpty()) return null;
        ParameterizedType seen = created.equals(declared.typeInfo()) ? created.asParameterizedType()
                : CstSupertypes.asSeen(created, declared.typeInfo());
        if (seen == null || seen.parameters().size() != own.size()) return null;
        List<ParameterizedType> arguments = new ArrayList<>();
        for (int i = 0; i < own.size(); i++) {
            ParameterizedType p = seen.parameters().get(i);
            if (!p.isTypeParameter() || !own.get(i).equals(p.typeParameter())) return null;
            arguments.add(declared.parameters().get(i));
        }
        return created.asParameterizedType().withParameters(arguments);
    }

    /** Slot::new of an inner class: its enclosing instance first, as {@code new Slot(…)} has it (CS7036). */
    private static List<String> constructorArguments(ParameterizedType type, List<String> parameters) {
        TypeInfo created = type.typeInfo();
        if (type.arrays() > 0 || !CSharpInner.withOuter(created)) return parameters;
        String enclosing = CSharpInner.enclosingInstance(created);
        if (enclosing == null) return parameters;
        List<String> arguments = new ArrayList<>(parameters);
        arguments.addFirst(enclosing);
        return arguments;
    }

    /**
     * A method group's type arguments that C# does not infer from the delegate it converts to, a type parameter only the
     * result mentions: {@code AbstractMinMaxSlot::minState} as a {@code Supplier<State<R, R>>} is
     * {@code AbstractMinMaxSlot.MinState<R>} (CS0411). Empty when C# infers them, or one is not writable.
     */
    private static String methodGroupTypeArguments(MethodReference mr, Qualification q) {
        MethodInfo method = mr.methodInfo();
        List<TypeParameter> typeParameters = method.typeParameters();
        if (typeParameters.isEmpty() || !CSharpNames.translated(method.typeInfo())
            || CSharpContext.program().erasedGeneric(method) || !uninferable(method)) {
            return "";
        }
        Map<TypeParameter, ParameterizedType> inferred = new HashMap<>();
        match(method.returnType(), mr.concreteReturnType(), typeParameters, inferred);
        List<ParameterizedType> concrete = mr.concreteParameterTypes();
        int offset = concrete.size() - method.parameters().size(); // an unbound receiver comes first
        for (int i = 0; i < method.parameters().size() && offset >= 0 && i + offset < concrete.size(); i++) {
            match(method.parameters().get(i).parameterizedType(), concrete.get(i + offset), typeParameters, inferred);
        }
        return typeArgumentList(typeParameters, inferred, false, q);
    }

    // ---------------------------------------------------------------- operators

    private static OutputBuilder assignment(Assignment a, Qualification q) {
        OutputBuilder target = variable(a.variableTarget(), q);
        // x = ref e: the ref local rebound (maddi#239)
        if (a.isRefReassignment()) {
            return new OutputBuilderImpl().add(target).add(SymbolEnum.assignment("=")).add(text("ref"))
                    .add(SpaceEnum.ONE).add(print(a.value(), q));
        }
        OutputBuilder increment = Emission.increment(a, target);
        if (increment != null) return increment;
        String operator = a.assignmentOperator() == null ? "=" : a.assignmentOperator().name();
        OutputBuilder narrowing = narrowingCompound(a, operator, q);
        if (narrowing != null) return narrowing;
        if (a.assignmentOperator() == null && a.variableTarget() instanceof DependentVariable && unboxedValue(a.value())) {
            // an array's element is the enum's or the struct's value type, decimal[]: the X? as its value
            OutputBuilder value = unboxCast(CSharpTypeName.argument(a.value().parameterizedType(), q), a.value(), q);
            return new OutputBuilderImpl().add(target).add(SymbolEnum.assignment(operator)).add(value);
        }
        ParameterizedType targetType = CSharpValueNulls.target(a.variableTarget().parameterizedType(),
                a.assignmentOperator() == null && CSharpValueNulls.nullable(a.variableTarget()));
        ParameterizedType raw = a.assignmentOperator() == null ? declaredRawLocal(a.variableTarget()) : null;
        if (raw != null) targetType = raw;
        OutputBuilder value = "+=".equals(operator) && targetType != null && targetType.isJavaLangString()
                              && targetType.arrays() == 0 ? stringOperand(a.precedence(), a.value(), q)
                : converts(a.value(), targetType, q) ? converted(a.value(), targetType, q) : operand(a.precedence(), a.value(), q);
        if (a.assignmentOperator() == null) value = CSharpNullability.intoVariable(a.value(), a.variableTarget(), value);
        return new OutputBuilderImpl().add(target).add(SymbolEnum.assignment(operator)).add(value);
    }

    /**
     * {@code c += 2} of a char, a byte or a short: Java's compound assignment narrows its result implicitly, C#'s does
     * not convert an int to a char (CS0266), nor a non-constant int to a byte or a short. Of a plain variable, which
     * may be read twice: {@code c = (char) (c + 2)}. Of another, an array's element, with an operator whose narrowed
     * result depends on the operands' low bits only ({@code + - * & | ^}): the operand narrowed,
     * {@code a[i] |= unchecked((sbyte) 255)} (iText kernel's PdfType0Font, CS0031). Null otherwise.
     */
    private static OutputBuilder narrowingCompound(Assignment a, String operator, Qualification q) {
        if (a.assignmentOperator() == null || !operator.endsWith("=") || operator.length() < 2) return null;
        char target = CSharpConstants.kind(a.variableTarget().parameterizedType());
        char value = CSharpConstants.kind(a.value().parameterizedType());
        if (target != 'C' && target != 'B' && target != 'S') return null;
        boolean fits = target != 'C' && value != 'J' && value != 'F' && value != 'D'
                       && CSharpConstants.value(a.value()) instanceof Integer i
                       && (target == 'B' ? CSharpTypeName.fitsByte(i) : i >= Short.MIN_VALUE && i <= Short.MAX_VALUE);
        if (fits) return null;
        String type = target == 'C' ? "char" : target == 'B' ? CSharpTypeName.byteName() : "short";
        String op = operator.substring(0, operator.length() - 1);
        if (!(a.variableTarget() instanceof LocalVariable || a.variableTarget() instanceof ParameterInfo
              || a.variableTarget() instanceof FieldReference fr && (fr.fieldInfo().isStatic() || CstQueries.onThis(fr)))) {
            if (!LOW_BITS_OPERATORS.contains(op) || value == 'J' || value == 'F' || value == 'D') return null;
            OutputBuilder cast = castTo(type, atomic(unwrap(a.value())) || unwrap(a.value()) instanceof ConstantExpression<?> c && !negative(c)
                            ? print(a.value(), q) : parenthesized(print(a.value(), q)));
            return new OutputBuilderImpl().add(variable(a.variableTarget(), q)).add(SymbolEnum.assignment(operator))
                    .add(CSharpConstants.value(a.value()) != null ? unchecked(cast) : cast);
        }
        return new OutputBuilderImpl().add(variable(a.variableTarget(), q)).add(SymbolEnum.assignment("="))
                .add(SymbolEnum.LEFT_PARENTHESIS).add(text(type)).add(SymbolEnum.RIGHT_PARENTHESIS_AFTER_CAST)
                .add(SymbolEnum.LEFT_PARENTHESIS).add(variable(a.variableTarget(), q))
                .add(SymbolEnum.binaryOperator(op)).add(atomic(unwrap(a.value())) || unwrap(a.value()) instanceof ConstantExpression<?> c && !negative(c)
                     ? print(a.value(), q) : parenthesized(print(a.value(), q)))
                .add(SymbolEnum.RIGHT_PARENTHESIS);
    }

    /** The operators whose result, narrowed, depends on the low bits of their operands only. */
    private static final Set<String> LOW_BITS_OPERATORS = Set.of("+", "-", "*", "&", "|", "^");

    /**
     * {@code value} is a C# value type (a primitive, an enum C# declares as an enum, an X? of a value reference: a
     * LocalDateTime's DateTime?, an Integer's int?), {@code other} an Object.
     */
    private static boolean valueAndObject(Expression value, Expression other) {
        ParameterizedType v = value.parameterizedType();
        ParameterizedType o = other.parameterizedType();
        if (v == null || o == null || v.arrays() > 0 || !o.isJavaLangObject() || o.arrays() > 0) return false;
        return v.isPrimitiveExcludingVoid() || CSharpTypeName.valueReference(v) || v.typeInfo() != null && v.typeInfo().typeNature().isEnum()
                                               && CSharpNames.translated(v.typeInfo()) && CSharpNames.simpleEnum(v.typeInfo());
    }

    private static OutputBuilder binaryOperator(BinaryOperator bo, Qualification q) {
        // Integer.MAX_VALUE + 1: Java wraps a constant's overflow, C# rejects it (CS0220)
        if (CSharpConstants.overflows(bo)) return unchecked(plainBinaryOperator(bo, q));
        return plainBinaryOperator(bo, q);
    }

    /** {@code unchecked(e)}: C#'s wrapping arithmetic, Java's, for a constant expression C# would reject. */
    private static OutputBuilder unchecked(OutputBuilder e) {
        return new OutputBuilderImpl().add(text("unchecked")).add(SymbolEnum.LEFT_PARENTHESIS).add(e)
                .add(SymbolEnum.RIGHT_PARENTHESIS);
    }

    private static OutputBuilder plainBinaryOperator(BinaryOperator bo, Qualification q) {
        String op = bo.operator().name();
        boolean csharp = CSharpContext.csharpSource(); // C#'s own ==, +: as written
        if (!csharp && ("==".equals(op) || "!=".equals(op)) && (valueAndObject(bo.lhs(), bo.rhs()) || valueAndObject(bo.rhs(), bo.lhs()))) {
            // Java compares a boxed enum or number with an Object by reference; C# cannot compare a value type with
            // an object: by value
            OutputBuilder call = new OutputBuilderImpl().add(text("object.Equals"))
                    .add(arguments(List.of(bo.lhs(), bo.rhs()), q));
            return "==".equals(op) ? call : new OutputBuilderImpl().add(SymbolEnum.UNARY_BOOLEAN_NOT).add(call);
        }
        if (!csharp && ("==".equals(op) || "!=".equals(op)) && referenceIdentity(bo.lhs(), bo.rhs())) {
            // Java's == on two Strings compares references, C#'s compares contents; C# has no == on a type parameter
            OutputBuilder call = new OutputBuilderImpl().add(text("object.ReferenceEquals"))
                    .add(arguments(List.of(bo.lhs(), bo.rhs()), q));
            return "==".equals(op) ? call
                    : new OutputBuilderImpl().add(SymbolEnum.UNARY_BOOLEAN_NOT).add(call);
        }
        if (!csharp && "+".equals(op) && bo.parameterizedType() != null && bo.parameterizedType().isJavaLangString()
            && bo.parameterizedType().arrays() == 0) {
            // Java's string conversion of each operand, String.valueOf, where C#'s ToString differs
            return new OutputBuilderImpl().add(stringOperand(bo.precedence(), bo.lhs(), q))
                    .add(SymbolEnum.binaryOperator(op)).add(rightOperand(bo, stringOperand(bo.precedence(), bo.rhs(), q)));
        }
        if (!"==".equals(op) && !"!=".equals(op) && bo.parameterizedType() != null
            && bo.parameterizedType().isPrimitiveExcludingVoid()) {
            // Java unboxes an Integer operand; C# lifts the operation to int?
            return new OutputBuilderImpl().add(unboxedOperand(bo.precedence(), bo.lhs(), q))
                    .add(SymbolEnum.binaryOperator(op)).add(rightOperand(bo, unboxedOperand(bo.precedence(), bo.rhs(), q)));
        }
        return new OutputBuilderImpl().add(operand(bo.precedence(), bo.lhs(), q))
                .add(SymbolEnum.binaryOperator(op))
                .add(rightOperand(bo, operand(bo.precedence(), bo.rhs(), q)));
    }

    /*
     a - (b + c): the operators group to the left, so a right operand of the same precedence keeps its parentheses,
     which a front end without parentheses nodes (C#'s, lowering a -= b + c) leaves implicit
     */
    private static OutputBuilder rightOperand(BinaryOperator bo, OutputBuilder printed) {
        if (!io.codelaser.maddi.cst.impl.expression.BinaryOperatorImpl.rightNeedsParentheses(bo)) return printed;
        return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(printed).add(SymbolEnum.RIGHT_PARENTHESIS);
    }

    /**
     * An operand of a string concatenation, converted as Java's {@code String.valueOf} converts it where C#'s
     * conversion differs ({@link #javaStringConversion}): {@code JavaString.ValueOf(b)} for a boolean ({@code true},
     * not {@code True}), a double ({@code 1.0}, not {@code 1}), a collection ({@code [1, 2]}, not its type's name), a
     * value that may be null ({@code null}, not the empty string); a String that may be null is {@code (s ?? "null")}.
     */
    static OutputBuilder stringOperand(Precedence precedence, Expression e, Qualification q) {
        if (CSharpContext.csharpSource()) return operand(precedence, e, q); // C#'s conversion, as written (maddi#239)
        Expression x = unwrap(e);
        ParameterizedType t = x.parameterizedType();
        if (x instanceof NullConstant) return text("\"null\"");
        if (t != null && t.isJavaLangString() && t.arrays() == 0) {
            if (!CSharpNullability.mayBeNull(x)) return operand(precedence, e, q);
            return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(operand(precedence, e, q))
                    .add(text("?? \"null\"")).add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        if (!javaStringConversion(x)) return operand(precedence, e, q);
        return valueOf(e, q);
    }

    /** {@code x.toString()} of a value whose C# {@code ToString} is not Java's ({@link #javaStringConversion}). */
    static boolean javaToString(MethodCall mc) {
        if (CSharpContext.csharpSource()) return false; // C#'s x.ToString() is C#'s (maddi#239)
        MethodInfo m = mc.methodInfo();
        Expression object = mc.object();
        return "toString".equals(m.name()) && m.parameters().isEmpty() && !m.isStatic() && object != null
               && !mc.objectIsImplicit() && !(unwrap(object) instanceof VariableExpression ve && ve.variable() instanceof This)
               && javaStringConversion(unwrap(object));
    }

    /** {@code JavaString.ValueOf(e)}: Java's string conversion. */
    static OutputBuilder valueOf(Expression e, Qualification q) {
        CSharpContext.using(CSharpCompat.NAMESPACE);
        OutputBuilder b = new OutputBuilderImpl().add(text("JavaString.ValueOf")).add(SymbolEnum.LEFT_PARENTHESIS);
        Expression x = unwrap(e);
        ParameterizedType t = x.parameterizedType();
        // Double.valueOf(2) prints as 2, an int to C#: the double's overload, 2.0
        if (t != null && floatingPoint(t) && (x instanceof ConstantExpression<?>
                                              || x instanceof MethodCall mc && !CSharpNames.translated(mc.methodInfo().typeInfo()))) {
            b.add(SymbolEnum.LEFT_PARENTHESIS).add(text(t.typeInfo().isFloat()
                    || "java.lang.Float".equals(t.typeInfo().fullyQualifiedName()) ? "float" : "double"))
                    .add(SymbolEnum.RIGHT_PARENTHESIS_AFTER_CAST).add(operand(e.precedence(), e, q));
            return b.add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        return b.add(print(e, q)).add(SymbolEnum.RIGHT_PARENTHESIS);
    }

    /**
     * C# converts {@code e} to a string otherwise than Java: a boolean, a float or a double (boxed too), an Object, a
     * type parameter, a library type (a collection, a map), a value that may be null. Not an integer or a char, an
     * enum, an array, nor a program type's value known not to be null, whose {@code ToString} is its
     * {@code toString}.
     */
    static boolean javaStringConversion(Expression e) {
        ParameterizedType t = e.parameterizedType();
        if (t == null || t.arrays() > 0) return false;
        if (t.isBooleanOrBoxedBoolean() || floatingPoint(t)) return true;
        if (t.isPrimitiveExcludingVoid()) return false;
        if (CSharpNullability.mayBeNull(e)) return true;
        // an Integer is C#'s int?, whose null concatenates as the empty string
        if (t.isBoxedExcludingVoid()) return true;
        if (t.isTypeParameter() || t.isJavaLangObject()) return true;
        // the common type of a conditional's String and Class<?>: an intersection, or one of its interfaces, whichever
        // the running JDK's String and Class have in common; any value may be one
        if (t.isIntersectionType()) return true;
        TypeInfo ti = t.typeInfo();
        if (ti == null || ti.typeNature().isEnum() || CSharpNames.translated(ti)) return false;
        if (ANY_VALUE.contains(ti.fullyQualifiedName())) return true;
        // a java.util type that is one; not java.nio.file.Path, an Iterable with its own toString
        return CONVERTED_DIFFERENTLY.contains(ti.fullyQualifiedName())
               || ti.fullyQualifiedName().startsWith("java.util.")
                  && ti.recursiveSuperTypeStream().anyMatch(s -> CONVERTED_DIFFERENTLY.contains(s.fullyQualifiedName()));
    }

    /** The JDK's interfaces that values of every kind implement: a Boolean, a Double, a list may be one. */
    private static final Set<String> ANY_VALUE = Set.of("java.io.Serializable", "java.lang.Comparable",
            "java.lang.Cloneable", "java.lang.constant.Constable", "java.lang.constant.ConstantDesc");

    /**
     * The library types whose values C# converts to a string otherwise than Java: the collections, maps and entries
     * (their .NET type's name), and Number, which a Double or a Float is.
     */
    private static final Set<String> CONVERTED_DIFFERENTLY = Set.of("java.lang.Iterable", "java.util.Collection",
            "java.util.Map", "java.util.Map$Entry", "java.util.Map.Entry", "java.lang.Number");

    /**
     * A branch of a conditional. Java types {@code b ? c : 0}, a char and an int constant that fits, as a char; C#
     * as an int (97 where Java prints a): the constant is cast to the other branch's char, byte or short.
     */
    private static OutputBuilder conditionalBranch(InlineConditional ic, Expression branch, Qualification q) {
        // JLS 15.25: the other operand's char, byte or short, where this one is an int constant that fits it
        Expression other = branch == ic.ifTrue() ? ic.ifFalse() : ic.ifTrue();
        ParameterizedType type = other.parameterizedType();
        ParameterizedType branchType = branch.parameterizedType();
        TypeInfo ti = type == null || type.arrays() != 0 ? null : type.typeInfo();
        if (ti != null && (ti.isChar() || ti.isByte() || ti.isShort()) && branchType != null && branchType.arrays() == 0
            && branchType.typeInfo() != null && branchType.typeInfo().isInt()
            && unwrap(branch) instanceof ConstantExpression<?> c && c.constant() instanceof Integer i
            && (ti.isChar() ? i >= 0 && i <= Character.MAX_VALUE : ti.isByte() ? CSharpTypeName.fitsByte(i)
                : i >= Short.MIN_VALUE && i <= Short.MAX_VALUE)) {
            String to = ti.isChar() ? "char" : ti.isByte() ? CSharpTypeName.byteName() : "short";
            return castTo(to, operand(ic.precedence(), branch, q));
        }
        return operand(ic.precedence(), branch, q);
    }

    /** A float or a double, boxed too. */
    private static boolean floatingPoint(ParameterizedType t) {
        TypeInfo ti = t.typeInfo();
        return t.arrays() == 0 && ti != null && (ti.isFloat() || ti.isDouble()
                                                 || "java.lang.Float".equals(ti.fullyQualifiedName())
                                                 || "java.lang.Double".equals(ti.fullyQualifiedName()));
    }

    /**
     * Java's {@code ==} compares references where C#'s does not: two Strings, which C# compares by contents, and a
     * type parameter's value, which C# cannot compare with {@code ==} at all. Against {@code null}, C#'s is fine.
     */
    private static boolean referenceIdentity(Expression lhs, Expression rhs) {
        if (unwrap(lhs) instanceof NullConstant || unwrap(rhs) instanceof NullConstant) return false;
        ParameterizedType l = lhs.parameterizedType();
        ParameterizedType r = rhs.parameterizedType();
        if (l == null || r == null || l.arrays() > 0 || r.arrays() > 0) return false;
        return l.isJavaLangString() && r.isJavaLangString() || l.isTypeParameter() || r.isTypeParameter()
               || translatedRecord(l) || translatedRecord(r) || struct(l) || struct(r);
    }

    /** A struct of the program: C# has no {@code ==} on it; Java's {@code this == o} in its equals, by reference. */
    private static boolean struct(ParameterizedType t) {
        return !t.isTypeParameter() && CSharpContext.program().struct(t.typeInfo());
    }

    /** A record of the program: C#'s {@code ==} on it compares the components, Java's the references. */
    private static boolean translatedRecord(ParameterizedType t) {
        TypeInfo ti = t.typeInfo();
        return ti != null && ti.typeNature().isRecord() && CSharpNames.translated(ti);
    }

    private static OutputBuilder negation(Negation neg, Qualification q) {
        Expression inner = unwrap(neg.expression());
        if (inner instanceof InstanceOf io) return instanceOf(io, true, q); // !(x instanceof T) -> x is not T
        // !(a == b) is a != b, unless == is not C#'s == (binaryOperator): a reference identity, or a value against an
        // object, which the default below negates
        if (inner instanceof Equals equals && !referenceIdentity(equals.lhs(), equals.rhs())
            && !valueAndObject(equals.lhs(), equals.rhs()) && !valueAndObject(equals.rhs(), equals.lhs())) {
            return new OutputBuilderImpl().add(operand(equals.precedence(), equals.lhs(), q))
                    .add(SymbolEnum.NOT_EQUALS).add(operand(equals.precedence(), equals.rhs(), q));
        }
        if (neg.expression().isNumeric()) {
            return new OutputBuilderImpl().add(SymbolEnum.UNARY_MINUS).add(operand(neg.precedence(), neg.expression(), q));
        }
        return new OutputBuilderImpl().add(SymbolEnum.UNARY_BOOLEAN_NOT)
                .add(booleanOperand(neg.precedence(), neg.expression(), q));
    }

    private static OutputBuilder instanceOf(InstanceOf io, boolean not, Qualification q) {
        OutputBuilder b = new OutputBuilderImpl().add(operand(io.precedence(), io.expression(), q))
                .add(SpaceEnum.ONE).add(CSharpKeyword.IS).add(SpaceEnum.ONE);
        if (not) b.add(CSharpKeyword.NOT).add(SpaceEnum.ONE);
        RecordPattern pattern = io.patternVariable();
        // a type test a library maps to a pattern: a java.lang.reflect.Type that is a Class is a System.Type that is
        // neither a type parameter nor constructed
        LibraryMapping.CodeMapping mapped = CSharpContext.libraries().pattern(io.testType(),
                io.expression().parameterizedType());
        if (mapped != null && mapped.namespace() != null) CSharpContext.using(mapped.namespace());
        String classPattern = mapped == null ? null : mapped.value();
        if (pattern != null && pattern.localVariable() != null) {
            ParameterizedType declared = rawTestArguments(pattern.localVariable().parameterizedType(),
                    io.expression().parameterizedType());
            return b.add(text(classPattern != null ? classPattern : CSharpTypeName.pattern(declared, q)))
                    .add(SpaceEnum.ONE).add(text(CSharpContext.declare(pattern.localVariable().simpleName())));
        }
        String deconstructed = pattern == null ? null : recordPattern(pattern, null, q);
        if (deconstructed != null) return b.add(text(deconstructed));
        if (pattern != null) {
            CSharpContext.message(CSharpPrintCode.SWITCH_FORM, io, CSharpContext.describe(io));
        }
        return b.add(text(classPattern != null ? classPattern
                : CSharpTypeName.pattern(rawTestArguments(io.testType(), io.expression().parameterizedType()), q)));
    }

    /**
     * The tested type's type parameters as {@link #rawTestArguments} infers them, some of them maybe; null when the
     * test is not of a raw generic program type that the operand's type relates to.
     */
    static Map<TypeParameter, ParameterizedType> rawTestInferred(ParameterizedType tested, ParameterizedType operand) {
        TypeInfo target = tested == null ? null : tested.typeInfo();
        if (target == null || tested.arrays() != 0 || !tested.parameters().isEmpty()
            || target.typeParameters().isEmpty() || !CSharpNames.translated(target) || operand == null
            || operand.arrays() != 0 || operand.typeInfo() == null || operand.parameters().isEmpty()
            || target.equals(operand.typeInfo())) {
            return null;
        }
        ParameterizedType asOperand = CstSupertypes.asSeen(target, operand.typeInfo());
        Map<TypeParameter, ParameterizedType> inferred = new HashMap<>();
        if (asOperand != null) {
            match(asOperand, operand, target.typeParameters(), inferred);
        } else {
            // siblings, PhaseTermination<S> and SolverTermination<S> both a Termination<S>: Java lets no class have a
            // generic supertype twice, with two arguments, so the shared one determines them
            ParameterizedType shared = CstSupertypes.firstAsSeen(target, t -> !t.typeParameters().isEmpty()
                    && CstSupertypes.asSeen(operand, t) != null);
            if (shared == null) return null;
            match(shared, CstSupertypes.asSeen(operand, shared.typeInfo()), target.typeParameters(), inferred);
        }
        return inferred;
    }

    /**
     * A type test against a raw generic type, {@code termination instanceof PhaseTermination p} of a
     * {@code SolverTermination<Solution_>}: the arguments the operand's type determines, as the tested type extends
     * it, {@code is IPhaseTermination<Solution_> p}. Any object that passes Java's test has them; C#'s
     * {@code <object>} would match none of them. {@code tested} itself when it is not raw or the operand does not
     * determine every argument. A tested type that does not extend the operand's takes them through a generic supertype
     * the two share.
     */
    private static ParameterizedType rawTestArguments(ParameterizedType tested, ParameterizedType operand) {
        Map<TypeParameter, ParameterizedType> inferred = rawTestInferred(tested, operand);
        if (inferred == null) return tested;
        TypeInfo target = tested.typeInfo();
        List<ParameterizedType> arguments = new ArrayList<>();
        for (TypeParameter tp : target.typeParameters()) {
            ParameterizedType t = inferred.get(tp);
            if (t == null || !writable(t, List.of())) return tested;
            arguments.add(t);
        }
        return tested.withParameters(arguments);
    }

    /**
     * A record pattern, Java's {@code R(long x, P(var a, _) p)}, as C#'s property pattern
     * {@code R { X: var x, P: P { A: var a } }}: a record of the program is a C# record whose components are its
     * properties. A variable of the component's own type is {@code var}, of a narrower one a type test, as in Java.
     * Null for a library's record, which has no such properties. {@code component} is null at the top.
     */
    static String recordPattern(RecordPattern p, ParameterizedType component, Qualification q) {
        if (p.unnamedPattern()) return "_";
        LocalVariable lv = p.localVariable();
        if (lv != null) {
            String name = CSharpContext.declare(lv.simpleName());
            boolean same = component != null && lv.parameterizedType().equals(component);
            return (same ? "var" : CSharpTypeName.pattern(lv.parameterizedType(), q)) + " " + name;
        }
        ParameterizedType type = p.recordType();
        TypeInfo record = type == null ? null : type.typeInfo();
        if (record == null || !record.typeNature().isRecord() || !CSharpNames.translated(record)) return null;
        List<FieldInfo> components = record.fields().stream().filter(f -> !f.isStatic() && !f.isSynthetic()).toList();
        if (components.size() != p.patterns().size()) return null;
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < components.size(); i++) {
            String sub = recordPattern(p.patterns().get(i), components.get(i).type(), q);
            if (sub == null) return null;
            if (!"_".equals(sub)) parts.add(CSharpNames.field(components.get(i)) + ": " + sub);
        }
        return CSharpTypeName.pattern(type, q) + " { " + String.join(", ", parts) + (parts.isEmpty() ? "}" : " }");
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

    // ---------------------------------------------------------------- helpers

    private static OutputBuilder text(String s) {
        return new OutputBuilderImpl().add(new TextImpl(s));
    }

    static Expression unwrap(Expression e) {
        return CstQueries.unwrap(e);
    }

    /** An operand, in parentheses when its precedence is lower than its operator's. */
    static OutputBuilder operand(Precedence precedence, Expression e, Qualification q) {
        OutputBuilder inner = print(e, q);
        // a method reference may print as a lambda, p0 => new HashSet<object>(p0)
        if (precedence.greaterThan(e.precedence()) || e instanceof Lambda || e instanceof MethodReference
            || nonAtomicCall(e)) {
            return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(inner).add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        return inner;
    }

    /** {@code @1} in a template: a receiver, or a literal ({@code (decimal) 3L}), which is an atom as an operand. */
    private static OutputBuilder templateOperand(Expression e, Qualification q) {
        if (e instanceof ConstantExpression<?> c && !(e instanceof NullConstant) && !negative(c)) return print(e, q);
        // an operand is the value: BigDecimal.add's @0 + @1 of a decimal? is ((decimal) x)
        if (unboxedValue(e)) return parenthesized(unboxCast(CSharpTypeName.argument(e.parameterizedType(), q), e, q));
        return receiver(e, q);
    }

    /** An enum's or a struct's {@code X?} ({@link #unboxed}), not an {@code Integer}'s {@code int?}. */
    private static boolean unboxedValue(Expression e) {
        Expression inner = unwrap(e);
        return unboxed(inner) && !inner.parameterizedType().isBoxedExcludingVoid();
    }

    private static OutputBuilder parenthesized(OutputBuilder b) {
        return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(b).add(SymbolEnum.RIGHT_PARENTHESIS);
    }

    /** A constant C# writes with a leading minus: a negative number, or a negative zero. */
    private static boolean negative(ConstantExpression<?> c) {
        return switch (c.constant()) {
            case Double d -> Double.isFinite(d) && (d < 0 || d == 0 && 1 / d < 0);
            case Float f -> Float.isFinite(f) && (f < 0 || f == 0 && 1 / f < 0);
            case Number n -> n.longValue() < 0;
            default -> false;
        };
    }

    /** The receiver of {@code .member}: anything but an atom is enclosed. */
    static OutputBuilder receiver(Expression e, Qualification q) {
        OutputBuilder inner = print(e, q);
        return atomic(e) ? inner : new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(inner)
                .add(SymbolEnum.RIGHT_PARENTHESIS);
    }
}
