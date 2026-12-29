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
import java.util.Map;
import java.util.Set;

import io.codelaser.maddi.cst.api.element.DetailedSources;
import io.codelaser.maddi.cst.api.element.RecordPattern;
import io.codelaser.maddi.cst.api.expression.*;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.DependentVariable;
import io.codelaser.maddi.cst.api.variable.FieldReference;
import io.codelaser.maddi.cst.api.variable.LocalVariable;
import io.codelaser.maddi.cst.api.variable.This;
import io.codelaser.maddi.cst.impl.output.*;
import io.codelaser.maddi.cst.print.translate.CstQueries;
import io.codelaser.maddi.cst.print.translate.Emission;

import static io.codelaser.maddi.cst.print.csharp.CSharpConversions.castTo;
import static io.codelaser.maddi.cst.print.csharp.CSharpExpressionPrinter.operand;
import static io.codelaser.maddi.cst.print.csharp.CSharpExpressionPrinter.parenthesized;
import static io.codelaser.maddi.cst.print.csharp.CSharpExpressionPrinter.print;
import static io.codelaser.maddi.cst.print.csharp.CSharpExpressionPrinter.text;
import static io.codelaser.maddi.cst.print.csharp.CSharpExpressionPrinter.unwrap;

/**
 * Operators: assignments, arithmetic and comparisons, string concatenation, conditionals and type tests, where C#'s
 * operands, results or precedence differ from Java's.
 */
final class CSharpOperators {

    private CSharpOperators() {
    }

    /**
     * The receiver of {@code a?.b}, which a front end lowered to {@code a == null ? null : a.b} and marked
     * ({@link DetailedSources#NULL_SAFE}, maddi#239): {@code a}; null for any other conditional. C# types {@code a?.b}
     * of a struct member {@code b} as its {@code Nullable}, which the lowering cannot say.
     */
    static Expression nullSafe(InlineConditional ic) {
        if (!CSharpExpressionPrinter.marked(ic, DetailedSources.NULL_SAFE) || !(ic.ifTrue() instanceof NullConstant)) return null;
        return ic.condition() instanceof BinaryOperator bo && bo.rhs() instanceof NullConstant ? bo.lhs() : null;
    }

    static OutputBuilder nullSafe(InlineConditional ic, Qualification q) {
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
    static boolean coalescing(InlineConditional ic) {
        return CSharpExpressionPrinter.marked(ic, DetailedSources.NULL_COALESCING) && ic.condition() instanceof BinaryOperator bo
               && bo.rhs() instanceof NullConstant;
    }

    /** A condition: a {@code Boolean} is unboxed. */
    static OutputBuilder condition(Expression e, Qualification q) {
        Expression inner = unwrap(e);
        return CSharpConversions.unboxed(inner) && inner.parameterizedType().isBooleanOrBoxedBoolean()
                ? CSharpConversions.unboxCast("bool", e, q)
                : print(e, q);
    }

    /** An operand of an arithmetic operator: a boxed one is cast to its value type. */
    private static OutputBuilder unboxedOperand(Precedence precedence, Expression e, Qualification q) {
        Expression inner = unwrap(e);
        return CSharpConversions.unboxed(inner) && !(inner.parameterizedType().isJavaLangString())
                ? CSharpConversions.unboxCast(CSharpTypeName.argument(inner.parameterizedType(), q), e, q) : operand(precedence, e, q);
    }

    /** An operand of a boolean operator, {@code !}, {@code &&} or {@code ||}. */
    static OutputBuilder booleanOperand(Precedence precedence, Expression e, Qualification q) {
        Expression inner = unwrap(e);
        return CSharpConversions.unboxed(inner) && inner.parameterizedType().isBooleanOrBoxedBoolean()
                ? CSharpConversions.unboxCast("bool", e, q)
                : operand(precedence, e, q);
    }

    static OutputBuilder assignment(Assignment a, Qualification q) {
        OutputBuilder target = CSharpExpressionPrinter.variable(a.variableTarget(), q);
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
        if (a.assignmentOperator() == null && a.variableTarget() instanceof DependentVariable
            && CSharpConversions.unboxedValue(a.value())) {
            // an array's element is the enum's or the struct's value type, decimal[]: the X? as its value
            OutputBuilder value = CSharpConversions.unboxCast(CSharpTypeName.argument(a.value().parameterizedType(), q), a.value(), q);
            return new OutputBuilderImpl().add(target).add(SymbolEnum.assignment(operator)).add(value);
        }
        ParameterizedType targetType = CSharpValueNulls.target(a.variableTarget().parameterizedType(),
                a.assignmentOperator() == null && CSharpValueNulls.nullable(a.variableTarget()));
        ParameterizedType raw = a.assignmentOperator() == null ? CSharpConversions.declaredRawLocal(a.variableTarget()) : null;
        if (raw != null) targetType = raw;
        OutputBuilder value = "+=".equals(operator) && targetType != null && targetType.isJavaLangString()
                              && targetType.arrays() == 0 ? stringOperand(a.precedence(), a.value(), q)
                : CSharpConversions.converts(a.value(), targetType, q)
                        ? CSharpConversions.converted(a.value(), targetType, q) : operand(a.precedence(), a.value(), q);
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
            OutputBuilder cast = castTo(type, CSharpExpressionPrinter.atomic(unwrap(a.value()))
                            || unwrap(a.value()) instanceof ConstantExpression<?> c && !CSharpExpressionPrinter.negative(c)
                            ? print(a.value(), q) : parenthesized(print(a.value(), q)));
            return new OutputBuilderImpl().add(CSharpExpressionPrinter.variable(a.variableTarget(), q)).add(SymbolEnum.assignment(operator))
                    .add(CSharpConstants.value(a.value()) != null ? unchecked(cast) : cast);
        }
        return new OutputBuilderImpl().add(CSharpExpressionPrinter.variable(a.variableTarget(), q)).add(SymbolEnum.assignment("="))
                .add(SymbolEnum.LEFT_PARENTHESIS).add(text(type)).add(SymbolEnum.RIGHT_PARENTHESIS_AFTER_CAST)
                .add(SymbolEnum.LEFT_PARENTHESIS).add(CSharpExpressionPrinter.variable(a.variableTarget(), q))
                .add(SymbolEnum.binaryOperator(op)).add(CSharpExpressionPrinter.atomic(unwrap(a.value()))
                            || unwrap(a.value()) instanceof ConstantExpression<?> c && !CSharpExpressionPrinter.negative(c)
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

    static OutputBuilder binaryOperator(BinaryOperator bo, Qualification q) {
        // Integer.MAX_VALUE + 1: Java wraps a constant's overflow, C# rejects it (CS0220)
        if (CSharpConstants.overflows(bo)) return unchecked(plainBinaryOperator(bo, q));
        return plainBinaryOperator(bo, q);
    }

    /** {@code unchecked(e)}: C#'s wrapping arithmetic, Java's, for a constant expression C# would reject. */
    static OutputBuilder unchecked(OutputBuilder e) {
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
                    .add(CSharpCalls.arguments(List.of(bo.lhs(), bo.rhs()), q));
            return "==".equals(op) ? call : new OutputBuilderImpl().add(SymbolEnum.UNARY_BOOLEAN_NOT).add(call);
        }
        if (!csharp && ("==".equals(op) || "!=".equals(op)) && referenceIdentity(bo.lhs(), bo.rhs())) {
            // Java's == on two Strings compares references, C#'s compares contents; C# has no == on a type parameter
            OutputBuilder call = new OutputBuilderImpl().add(text("object.ReferenceEquals"))
                    .add(CSharpCalls.arguments(List.of(bo.lhs(), bo.rhs()), q));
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
    static OutputBuilder conditionalBranch(InlineConditional ic, Expression branch, Qualification q) {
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

    static OutputBuilder negation(Negation neg, Qualification q) {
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

    static OutputBuilder instanceOf(InstanceOf io, boolean not, Qualification q) {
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
            ParameterizedType declared = CSharpTypeArguments.rawTestArguments(pattern.localVariable().parameterizedType(),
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
                : CSharpTypeName.pattern(CSharpTypeArguments.rawTestArguments(io.testType(), io.expression().parameterizedType()), q)));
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
}
