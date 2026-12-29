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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.codelaser.maddi.cst.api.element.Source;
import io.codelaser.maddi.cst.api.expression.*;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.info.TypeParameter;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.type.NullableState;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.DependentVariable;
import io.codelaser.maddi.cst.api.variable.FieldReference;
import io.codelaser.maddi.cst.api.variable.This;
import io.codelaser.maddi.cst.api.variable.Variable;
import io.codelaser.maddi.cst.impl.expression.util.PrecedenceEnum;
import io.codelaser.maddi.cst.impl.output.*;
import io.codelaser.maddi.cst.print.translate.CstQueries;
import io.codelaser.maddi.cst.print.translate.CstSupertypes;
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
            OutputBuilder call = CSharpCalls.methodCall(mc, q, true);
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
            case ConstructorCall cc -> CSharpCreations.constructorCall(cc, q);
            // &x, a pointer to a variable, in an unsafe context (maddi#239)
            case AddressOf ao -> new OutputBuilderImpl().add(text("&")).add(SpaceEnum.NONE)
                    .add(operand(ao.precedence(), ao.expression(), q));
            // await e, in an async method (maddi#239)
            case AwaitExpression ae -> new OutputBuilderImpl().add(text("await")).add(SpaceEnum.ONE)
                    .add(operand(ae.precedence(), ae.expression(), q));
            case Cast cast -> cast(cast, q);
            case InstanceOf io -> CSharpOperators.instanceOf(io, false, q);
            case InlineConditional ic when CSharpOperators.nullSafe(ic) != null -> CSharpOperators.nullSafe(ic, q);
            case InlineConditional ic when CSharpOperators.coalescing(ic) -> new OutputBuilderImpl()
                    .add(operand(PrecedenceEnum.LOGICAL_OR, ic.ifFalse(), q)).add(SymbolEnum.binaryOperator("??"))
                    .add(operand(PrecedenceEnum.LOGICAL_OR, ic.ifTrue(), q));
            case InlineConditional ic -> new OutputBuilderImpl().add(CSharpOperators.booleanOperand(ic.precedence(), ic.condition(), q))
                    .add(SymbolEnum.QUESTION_MARK).add(CSharpOperators.conditionalBranch(ic, ic.ifTrue(), q))
                    .add(SymbolEnum.COLON).add(CSharpOperators.conditionalBranch(ic, ic.ifFalse(), q));
            case MethodCall mc -> CSharpCalls.methodCall(mc, q, false);
            case MethodReference mr -> CSharpLambdas.adapted(mr.parameterizedType(), CSharpLambdas.methodReference(mr, q), q);
            case SwitchExpression se -> CSharpStatementPrinter.switchExpression(se, q);
            case Lambda lambda -> CSharpLambdas.adapted(lambda.concreteFunctionalType(), CSharpLambdas.lambda(lambda, q), q);
            case Assignment a -> CSharpOperators.assignment(a, q);
            case Negation neg -> CSharpOperators.negation(neg, q);
            case BitwiseNegation bn -> new OutputBuilderImpl().add(SymbolEnum.plusPlusPrefix("~"))
                    .add(operand(bn.precedence(), bn.expression(), q));
            case BinaryOperator bo when bo.operator() != null -> CSharpOperators.binaryOperator(bo, q);
            case And and -> and.expressions().stream().map(x -> CSharpOperators.booleanOperand(and.precedence(), x, q))
                    .collect(OutputBuilderImpl.joining(SymbolEnum.LOGICAL_AND));
            case Or or -> or.expressions().stream().map(x -> CSharpOperators.booleanOperand(or.precedence(), x, q))
                    .collect(OutputBuilderImpl.joining(SymbolEnum.LOGICAL_OR));
            // !(x instanceof T) is x is not T
            case UnaryOperator uo when "!".equals(uo.operator().name())
                                       && unwrap(uo.expression()) instanceof InstanceOf io -> CSharpOperators.instanceOf(io, true, q);
            case UnaryOperator uo when "!".equals(uo.operator().name()) -> new OutputBuilderImpl()
                    .add(SymbolEnum.UNARY_BOOLEAN_NOT).add(CSharpOperators.booleanOperand(uo.precedence(), uo.expression(), q));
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
            case ArrayInitializer ai -> CSharpCreations.arrayInitializer(ai, ai.parameterizedType(), q);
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
        if (CSharpConstants.narrowingOverflow(cast)) return CSharpOperators.unchecked(plainCast(cast, q));
        return plainCast(cast, q);
    }

    private static OutputBuilder plainCast(Cast cast, Qualification q) {
        // (Function<A, Object>) mapping of a Function<Object, Object>: no cast C# has, the value wrapped
        Supplier<OutputBuilder> delegateCast =
                CSharpConversions.delegateCast(cast.expression(), unwrap(cast.expression()), cast.parameterizedType(), q);
        if (delegateCast != null) return delegateCast.get();
        // a value that may be null keeps its null through a reference cast, in C# as in Java: (T?) x (CS8600)
        // (AiMessage) null, which picks an overload, is (AiMessage?) null
        boolean nullConstant = unwrap(cast.expression()) instanceof NullConstant
                               && CSharpContext.program().facts().nullabilityAnalysed();
        boolean nullable = nullConstant || CSharpNullability.mayBeNull(cast.expression());
        ParameterizedType source = cast.expression().parameterizedType();
        if (source != null && CSharpConversions.otherArguments(source, cast.parameterizedType())
            && CSharpConversions.libraryList(cast.parameterizedType())) {
            // (List<Entity_>) entities of a List<Object>, which .NET's List<object> is, no List<Entity_>: the list
            // where it is one, else a copy
            CSharpContext.using(CSharpCompat.NAMESPACE);
            return new OutputBuilderImpl().add(text("JavaCollections.UncheckedList<"
                            + CSharpTypeName.argument(cast.parameterizedType().parameters().getFirst(), q) + ">"))
                    .add(SymbolEnum.LEFT_PARENTHESIS).add(print(cast.expression(), q)).add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        String own = CSharpWildcardInterfaces.ownUse(cast.parameterizedType(), q);
        ParameterizedType castType = Objects.requireNonNullElse(wildcardCastArguments(cast), cast.parameterizedType());
        CSharpType type = own != null ? CSharpType.of(own).orNull(nullable)
                : nullable ? CSharpTypeName.declared(castType, false, NullableState.NULLABLE, q)
                : CSharpTypeName.type(castType, q);
        OutputBuilder b = new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS)
                .add(text(type.toString())).add(SymbolEnum.RIGHT_PARENTHESIS_AFTER_CAST);
        ParameterizedType from = cast.expression().parameterizedType();
        ParameterizedType to = cast.parameterizedType();
        if (from != null && ((to.isTypeParameter() && to.arrays() == 0 && !from.isTypeParameter()
                              || CstQueries.mentionsTypeParameter(to) && !CstQueries.mentionsTypeParameter(from))
                             && !from.isJavaLangObject() && !csharpInterface(from)
                             || CSharpConversions.otherArguments(from, to))) {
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
    static boolean csharpInterface(ParameterizedType t) {
        TypeInfo ti = t.typeInfo();
        if (ti == null || t.arrays() != 0 || !ti.isInterface() || CSharpContext.program().delegate(ti)
            || CSharpTypeName.libraryDelegate(ti)) {
            return false;
        }
        LibraryMapping.TypeMapping mapping = CSharpNames.translated(ti) ? null : CSharpContext.libraries().type(ti);
        return mapping == null || mapping.isInterface();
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
        CSharpTypeArguments.match(asOperand, from, target.typeParameters(), inferred);
        List<ParameterizedType> arguments = new ArrayList<>();
        for (int i = 0; i < to.parameters().size(); i++) {
            ParameterizedType a = to.parameters().get(i);
            if (a.wildcard() == null || !a.wildcard().isUnbound()) {
                arguments.add(a);
                continue;
            }
            ParameterizedType t = inferred.get(target.typeParameters().get(i));
            if (t == null || t.wildcard() != null || !CSharpTypeArguments.writable(t, List.of())) return null;
            arguments.add(t);
        }
        return to.withParameters(arguments);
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

    static String thisOrBase(This t) {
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
    static OutputBuilder inCall(Expression call, Supplier<OutputBuilder> printer) {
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
    static boolean inScope(TypeInfo owner, boolean inCompanion) {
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

    /**
     * A template's argument written as a receiver, {@code $1.ToString()}: an atom, or a literal C# writes without a
     * leading minus; anything else is enclosed, {@code (weight + 1).ToString()}.
     */
    static boolean templateReceiverAtom(Expression e) {
        Expression u = unwrap(e);
        return atomic(e) || u instanceof ConstantExpression<?> c && !(u instanceof NullConstant) && !negative(c);
    }

    /** An expression {@link #receiver} prints without parentheses. */
    static boolean atomic(Expression e) {
        return switch (e) {
            case VariableExpression ve -> true;
            case MethodCall mc -> !CSharpCalls.nonAtomicCall(mc);
            case EnclosedExpression ee -> true;
            case ArrayLength al -> true;
            case ClassExpression ce -> true;
            case TypeExpression te -> true;
            case StringConstant sc -> true;
            case ConstructorCall cc when CSharpCreations.structCopy(cc) -> atomic(cc.parameterExpressions().getFirst());
            case ConstructorCall cc -> cc.parameterizedType().arrays() == 0 && cc.anonymousClass() == null;
            case null, default -> false;
        };
    }

    /**
     * The type before a static member: its name, or with the type arguments a front end gave it, a static member of a
     * generic type, {@code ArrayPool<char>.Shared} (maddi#239).
     */
    static String typeScope(TypeExpression te, Object member, Qualification q) {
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

    static boolean marked(Expression e, Object marker) {
        Source source = e.source();
        return source != null && source.detailedSources() != null && source.detailedSources().detail(marker) != null;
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

    static OutputBuilder text(String s) {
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
            || CSharpCalls.nonAtomicCall(e)) {
            return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(inner).add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        return inner;
    }

    /** {@code @1} in a template: a receiver, or a literal ({@code (decimal) 3L}), which is an atom as an operand. */
    static OutputBuilder templateOperand(Expression e, Qualification q) {
        if (e instanceof ConstantExpression<?> c && !(e instanceof NullConstant) && !negative(c)) return print(e, q);
        // an operand is the value: BigDecimal.add's @0 + @1 of a decimal? is ((decimal) x)
        if (CSharpConversions.unboxedValue(e))
            return parenthesized(CSharpConversions.unboxCast(CSharpTypeName.argument(e.parameterizedType(), q), e, q));
        return receiver(e, q);
    }

    static OutputBuilder parenthesized(OutputBuilder b) {
        return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(b).add(SymbolEnum.RIGHT_PARENTHESIS);
    }

    /** A constant C# writes with a leading minus: a negative number, or a negative zero. */
    static boolean negative(ConstantExpression<?> c) {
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
