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
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.expression.*;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.info.TypeParameter;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.type.NamedType;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.DependentVariable;
import io.codelaser.maddi.cst.api.variable.FieldReference;
import io.codelaser.maddi.cst.api.variable.LocalVariable;
import io.codelaser.maddi.cst.api.variable.Variable;
import io.codelaser.maddi.cst.impl.output.*;
import io.codelaser.maddi.cst.print.translate.CstQueries;
import io.codelaser.maddi.cst.print.translate.CstSupertypes;

import static io.codelaser.maddi.cst.print.csharp.CSharpExpressionPrinter.print;
import static io.codelaser.maddi.cst.print.csharp.CSharpExpressionPrinter.receiver;
import static io.codelaser.maddi.cst.print.csharp.CSharpExpressionPrinter.text;
import static io.codelaser.maddi.cst.print.csharp.CSharpExpressionPrinter.unwrap;

/**
 * A value where a type is expected: the conversions Java makes implicitly and C# does not ({@link #CONVERSIONS}), and
 * what C# has a value as, where that is not Java's type of it.
 */
final class CSharpConversions {

    private CSharpConversions() {
    }

    /** A JDK list C# has as its {@code List<T>}: {@code List}, {@code ArrayList}, {@code LinkedList}. */
    static boolean libraryList(ParameterizedType t) {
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
    static boolean otherArguments(ParameterizedType from, ParameterizedType to) {
        return from.arrays() == 0 && to.arrays() == 0 && from.typeInfo() != null && from.typeInfo().equals(to.typeInfo())
               && !from.parameters().isEmpty() && to.parameters().size() == from.parameters().size()
               && !from.parameters().equals(to.parameters()) && !CSharpExpressionPrinter.csharpInterface(from)
               && !CSharpWildcardInterfaces.isWildcardUse(from) && !CSharpWildcardInterfaces.isWildcardUse(to)
               && !CSharpContext.program().delegate(from.typeInfo()) && !CSharpTypeName.libraryDelegate(from.typeInfo());
    }

    /**
     * {@code target}, where {@code e} is a generic call whose result Java infers raw, {@code newInstance(Class<?
     * extends SelectionFilter>)} converted unchecked into a {@code SelectionFilter<Solution_, Move<Solution_>>}: C#
     * prints the call's type arguments ({@link CSharpTypeArguments#inferredTypeArguments}) from the target instead of
     * {@code <ISelectionFilter<object, object>>}, which converts to nothing. Null otherwise.
     */
    private static ParameterizedType rawResultTarget(Expression e, ParameterizedType target) {
        if (!(e instanceof MethodCall mc) || target == null || target.arrays() != 0 || target.typeInfo() == null
            || target.parameters().isEmpty() || !CSharpTypeArguments.writable(target, List.of()) || !mc.typeArguments().isEmpty()) {
            return null;
        }
        MethodInfo method = mc.methodInfo();
        if (method.typeParameters().isEmpty() || !CSharpNames.translated(method.typeInfo())
            || !CSharpTypeArguments.uninferable(method) && !CSharpTypeArguments.onlyThroughLambdas(mc)) {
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

    /**
     * The value of a declaration: an array initializer gets the declared type, which its nested initializers need
     * (see {@link CSharpCreations#arrayInitializer}).
     */
    static OutputBuilder initializer(Expression value, ParameterizedType declared, Qualification q) {
        if (value instanceof ArrayInitializer ai && declared != null && declared.arrays() > 0) {
            return CSharpCreations.arrayInitializer(ai, declared, q);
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
    static boolean iListToReadOnly(Expression inner, ParameterizedType target) {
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
        return () -> fits ? castTo(type, print(inner, q)) : CSharpOperators.unchecked(castTo(type, print(inner, q)));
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

    /** A negative int or long constant where an unsigned integer is expected: the unsigned value of its bits. */
    private static String unsignedConstant(Expression e, ParameterizedType target) {
        TypeInfo t = target.arrays() == 0 ? target.typeInfo() : null;
        if (t == null || !t.isUnsigned() && !t.isUnsignedBox()) return null;
        if (e instanceof IntConstant ic && ic.constant() < 0) return Integer.toUnsignedString(ic.constant());
        if (e instanceof LongConstant lc && lc.constant() < 0) return Long.toUnsignedString(lc.constant());
        return null;
    }

    /** As above; {@code erase} false where the target's wildcard is a type parameter C# captures it into. */
    static OutputBuilder converted(Expression value, ParameterizedType target, Qualification q, boolean erase) {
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
            CSharpConversions::convertedBranches,
            c -> c.target.isPrimitiveExcludingVoid() && unboxed(c.inner)
                    ? () -> unboxCast(c.targetType(), c.value, c.q) : null,
            // Java creates an array of a generic type raw, new Set[n]; C# creates it with the declared type's arguments
            c -> rawArray(c.inner, c.target) ? () -> CSharpCreations.constructorCall((ConstructorCall) c.inner, c.target, c.q) : null,
            c -> {
                ParameterizedType fromTarget = erasedDiamond(c.inner, c.target);
                return fromTarget == null ? null : () -> CSharpCreations.constructorCall((ConstructorCall) c.inner, fromTarget, c.q);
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
                        ? CSharpLambdas.adapted(c.target, CSharpLambdas.lambda(lambda, c.q), c.q) : print(constant, c.q);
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

    /** {@code (type) operand}: the operand is printed as an atom ({@link CSharpExpressionPrinter#receiver}), or is a cast itself. */
    static OutputBuilder castTo(String type, OutputBuilder operand) {
        return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(text(type))
                .add(SymbolEnum.RIGHT_PARENTHESIS_AFTER_CAST).add(operand);
    }

    /** The branches of a conditional, one of which converts: C#'s takes its type from them; a?.b and a ?? b as written. */
    private static Supplier<OutputBuilder> convertedBranches(Converting c) {
        if (!(c.inner instanceof InlineConditional ic) || CSharpOperators.nullSafe(ic) != null || CSharpOperators.coalescing(ic)
            || conversion(ic.ifTrue(), c.target, c.q, c.erase) == null
               && conversion(ic.ifFalse(), c.target, c.q, c.erase) == null) {
            return null;
        }
        return () -> new OutputBuilderImpl().add(CSharpOperators.booleanOperand(ic.precedence(), ic.condition(), c.q))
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
    static Supplier<OutputBuilder> delegateCast(Expression value, Expression inner, ParameterizedType target,
                                                        Qualification q) {
        if (target == null || inner instanceof Lambda || inner instanceof MethodReference || inner instanceof NullConstant) {
            return null;
        }
        ParameterizedType from = typeInCSharp(inner);
        if (from == null || from.arrays() != 0 || target.arrays() != 0 || from.typeInfo() == null
            || !from.typeInfo().equals(target.typeInfo()) || !CSharpTypeName.libraryDelegate(from.typeInfo())
            // not a generic callee's parameter, Func<T, R> of Max<T, R>, whose type parameters C# infers, nor a super
            // constructor's, Func<A, Input_>, of the superclass's
            || !CSharpTypeArguments.writableNested(target, List.of()) || !CSharpTypeArguments.ownTypeParameters(target)) {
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
     * A {@code Function<String, Integer>} into a generic method's {@code Function<A, ?>}: C#'s {@code Func<string, int>}
     * is no {@code Func<string, object>}, and from a lambda around it C# infers no {@code A} (CS0411). The cast names
     * the types, {@code JavaDelegates.Cast<string, int, string, object>(f)}, the method's type parameters as the value
     * has them. The lambda where the other parameters of {@code method} mention them too, {@code Show(x0_ => f(x0_), a)}.
     * Null where C# takes the value, the {@code index}-th argument, as it is, or it does not name them all.
     */
    static Supplier<OutputBuilder> widenedForInference(Expression value, ParameterizedType target, MethodInfo method,
                                                       int index, Qualification q) {
        List<TypeParameter> generic = method.typeParameters();
        if (generic.isEmpty() || target.arrays() != 0 || !CstQueries.mentionsAny(target, generic)) return null;
        Expression inner = unwrap(value);
        Map<TypeParameter, ParameterizedType> inferred = new HashMap<>();
        CSharpTypeArguments.match(target, typeInCSharp(inner), generic, inferred);
        ParameterizedType asValue = CstSupertypes.substitute(target, inferred);
        if (inferred.isEmpty() || CstQueries.mentionsAny(asValue, generic)) return null;
        boolean inferable = generic.stream().filter(tp -> CstQueries.mentions(target, tp)).allMatch(tp ->
                method.parameters().stream().anyMatch(p -> p.index() != index
                                                           && CstQueries.mentions(p.parameterizedType(), tp)));
        return CSharpContext.asking(() -> {
            Supplier<OutputBuilder> cast = delegateCast(value, inner, asValue, q);
            Supplier<OutputBuilder> lambda = cast != null && inferable ? widenedDelegate(inner, asValue, q) : null;
            return lambda != null ? lambda : cast;
        });
    }

    /**
     * The type C# infers for a value, where Java's is another: a superclass's field as this class sees it
     * ({@link CSharpStatementPrinter#seenHere}), and the argument's own for a call that passes it on,
     * {@code Objects.requireNonNull(mapper)} of a {@code Function<? super A, B>}, whose wildcard Java has captured.
     */
    static ParameterizedType typeInCSharp(Expression value) {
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
    static boolean wildcardIntoGeneric(Expression inner, ParameterizedType target) {
        ParameterizedType from = inner.parameterizedType();
        if (from == null || from.arrays() != 0 || target.arrays() != 0 || from.typeInfo() == null
            || !from.typeInfo().equals(target.typeInfo()) || target.parameters().isEmpty()
            || !CSharpWildcardInterfaces.isWildcardUse(from) || CSharpWildcardInterfaces.isWildcardUse(target)
            || inner instanceof NullConstant || inner instanceof Lambda || inner instanceof MethodReference) {
            return false;
        }
        return target.parameters().stream().allMatch(a -> a.wildcard() == null && !constructorTypeParameter(a))
               && CSharpTypeArguments.writable(target, List.of()) && CSharpTypeArguments.ownTypeParameters(target);
    }

    /**
     * A value of a raw type that C# prints with {@code object} arguments (no wildcard interface), a variable or a
     * call's result, where the type itself is expected with arguments C# can name here: Java's unchecked
     * conversion, which C#'s reified generics check at run time, as Java's would have at the first use.
     */
    static boolean rawIntoGeneric(Expression inner, ParameterizedType target) {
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
               && CSharpTypeArguments.writable(target, List.of()) && CSharpTypeArguments.ownTypeParameters(target);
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
               && CSharpTypeArguments.writable(target, List.of()) && CSharpTypeArguments.ownTypeParameters(target);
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
        if (asTarget != null) CSharpTypeArguments.match(asTarget, target, own, inferred);
        List<ParameterizedType> arguments = new ArrayList<>();
        for (TypeParameter tp : own) {
            ParameterizedType t = inferred.get(tp);
            if (t == null || !CSharpTypeArguments.writable(t, List.of())) return null;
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
            || target.parameters().isEmpty() || !CSharpTypeArguments.writable(target, List.of()) || field.initializer() == null) {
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
    static ParameterizedType declaredRawLocal(Variable target) {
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
            || !CSharpTypeArguments.writable(target, List.of())) {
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
    static boolean sameErased(ParameterizedType a, ParameterizedType b) {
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

    static boolean rawArray(Expression e, ParameterizedType target) {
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

    /** An enum's or a struct's {@code X?} ({@link #unboxed}), not an {@code Integer}'s {@code int?}. */
    static boolean unboxedValue(Expression e) {
        Expression inner = unwrap(e);
        return unboxed(inner) && !inner.parameterizedType().isBoxedExcludingVoid();
    }
}
