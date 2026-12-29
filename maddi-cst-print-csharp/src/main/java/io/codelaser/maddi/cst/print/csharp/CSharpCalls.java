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
import java.util.stream.IntStream;
import java.util.stream.Stream;

import io.codelaser.maddi.cst.api.element.DetailedSources;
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
import io.codelaser.maddi.cst.api.type.NullableState;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.This;
import io.codelaser.maddi.cst.impl.expression.util.PrecedenceEnum;
import io.codelaser.maddi.cst.impl.output.*;
import io.codelaser.maddi.cst.print.translate.CstQueries;
import io.codelaser.maddi.cst.print.translate.CstSupertypes;

import static io.codelaser.maddi.cst.print.csharp.CSharpConversions.castTo;
import static io.codelaser.maddi.cst.print.csharp.CSharpExpressionPrinter.operand;
import static io.codelaser.maddi.cst.print.csharp.CSharpExpressionPrinter.print;
import static io.codelaser.maddi.cst.print.csharp.CSharpExpressionPrinter.receiver;
import static io.codelaser.maddi.cst.print.csharp.CSharpExpressionPrinter.text;
import static io.codelaser.maddi.cst.print.csharp.CSharpExpressionPrinter.unwrap;

/**
 * Method calls: a library's by its rule, a translated method's with its receiver, its type arguments and its arguments,
 * each converted to its parameter's type ({@link CSharpConversions}).
 */
final class CSharpCalls {

    private CSharpCalls() {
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
                && CSharpTypeArguments.writable(seen, List.of())) {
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
    static boolean nonAtomicCall(Expression e) {
        if (!(e instanceof MethodCall mc)) return false;
        if (operatorCall(mc.methodInfo())) return true; // a + b, (T) x
        if (rule(mc) instanceof LibraryMapping.Rule r) {
            // Arrays.stream(a) is a itself: as atomic as a, not Objects.requireNonNull(a)'s a ?? throw …
            Expression passed = passedThrough(mc, r);
            if (passed != null) return !CSharpExpressionPrinter.atomic(passed);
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
        if (!statement && CSharpOperators.javaToString(mc)) return CSharpOperators.valueOf(mc.object(), q);
        OutputBuilder call = CSharpExpressionPrinter.inCall(mc, () -> methodCallInCall(mc, q, statement));
        CSharpType cast = statement ? null : erasedResultCast(mc, q);
        if (cast == null) return call;
        // a result that may be null stays nullable through the casts (CS8600)
        boolean nullable = CSharpContext.program().facts().nullabilityAnalysed() && CSharpNullability.mayBeNull(mc)
                           && !cast.nullable();
        // InnerScore<IScore> is no InnerScore<SimpleScore> to C#'s compiler: through object
        OutputBuilder value = mc.methodInfo().returnType().isTypeParameter() ? call
                : castTo(nullable ? "object?" : "object", call);
        return castTo(cast.orNull(nullable).toString(), value);
    }

    /** The type Java inferred for a call of a method whose type parameters C# erased; null when none is needed. */
    private static CSharpType erasedResultCast(MethodCall mc, Qualification q) {
        return erasedResultCast(mc) ? CSharpTypeName.type(mc.concreteReturnType(), q) : null;
    }

    private static boolean erasedResultCast(MethodCall mc) {
        if (!CSharpContext.program().erasedGeneric(mc.methodInfo())) return false;
        // a result the erasure leaves as it is, buildTermination's Termination<Solution_>: nothing to cast
        if (!CstQueries.mentionsAny(mc.methodInfo().returnType(), mc.methodInfo().typeParameters())) return false;
        ParameterizedType concrete = mc.concreteReturnType();
        // a type that mentions an enclosing erased method's type parameter is printed erased already
        List<TypeParameter> enclosing = CSharpContext.erasedTypeParameters();
        return concrete != null && !concrete.isJavaLangObject() && CSharpTypeArguments.writable(concrete, mc.methodInfo().typeParameters())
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
        if (!CSharpExpressionPrinter.marked(mc, DetailedSources.EXTENSION_CALL)
            || !method.isStatic() || !method.isExtension() || args.isEmpty()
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
                .add(text(CSharpNames.method(method) + CSharpTypeArguments.typeArguments(mc, q)));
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
     * is no atom is enclosed, {@code (a + b) * c}; so is the operator call where it is an operand ({@link CSharpExpressionPrinter#atomic}).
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
                    : object instanceof VariableExpression ve && ve.variable() instanceof This t ? text(CSharpExpressionPrinter.thisOrBase(t))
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

    static OutputBuilder argument(MethodCall mc, int i, Qualification q) {
        Expression value = mc.parameterExpressions().get(i);
        MethodInfo method = mc.methodInfo();
        return CSharpNullability.intoParameter(value, method, i,
                CSharpConversions.converted(value, method.parameters().get(i).parameterizedType(), q));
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
                : object instanceof VariableExpression ve && ve.variable() instanceof This t ? text(CSharpExpressionPrinter.thisOrBase(t))
                : object instanceof TypeExpression te ? text(CSharpExpressionPrinter.typeScope(te, mc.methodInfo(), q))
                : mc.methodInfo().isStatic() ? receiver(object, q) : CSharpNullability.dereferenced(object, q);
        List<Expression> parameterExpressions = mc.parameterExpressions();
        // a method that keeps some of its parameters (a parameters line): its template's $n count the kept ones
        int[] order = order(mc.methodInfo(), parameterExpressions.size());
        List<Supplier<OutputBuilder>> args = Arrays.stream(order)
                .mapToObj(i -> (Supplier<OutputBuilder>) () -> templateArgument(mc, i,
                        parameterExpressions.get(i), q)).toList();
        List<Supplier<OutputBuilder>> operands = Arrays.stream(order)
                .mapToObj(i -> (Supplier<OutputBuilder>) () ->
                        CSharpExpressionPrinter.templateOperand(parameterExpressions.get(i), q)).toList();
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
            return new OutputBuilderImpl().add(text(CSharpSuperDefaults.name(method) + CSharpTypeArguments.typeArguments(mc, q)))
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
                    .add(text(CSharpNames.method(method) + CSharpTypeArguments.typeArguments(mc, q)))
                    .add(argumentsWithoutTypeToken(mc, q));
        }
        return null;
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
                if (!CSharpExpressionPrinter.inScope(method.typeInfo(), CSharpNames.inCompanion(method))) {
                    b.add(text(CSharpTypeName.nameInExpression(method.typeInfo(), q))).add(SymbolEnum.DOT);
                }
            } else if (t.writeSuper() || !mc.objectIsImplicit()) {
                b.add(text(CSharpExpressionPrinter.thisOrBase(t))).add(SymbolEnum.DOT);
            }
        } else if (object instanceof TypeExpression te) {
            if (!mc.objectIsImplicit() || method.isStatic()
                                               && !CSharpExpressionPrinter.inScope(method.typeInfo(), CSharpNames.inCompanion(method))) {
                b.add(text(CSharpExpressionPrinter.typeScope(te, method, q))).add(SymbolEnum.DOT);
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
                    CSharpConversions.converted(value, method.parameters().getFirst().parameterizedType(), q)));
        }
        if (CstQueries.isRecordAccessor(method)) {
            // p.x() is the record's property p.X
            FieldInfo component = method.typeInfo().fields().stream()
                    .filter(f -> !f.isStatic() && f.name().equals(method.name())).findFirst().orElseThrow();
            return b.add(text(CSharpNames.field(component)));
        }
        unmapped(method, mc);
        b.add(text(CSharpNames.method(method) + CSharpTypeArguments.typeArguments(mc, q)));
        return b.add(argumentsWithoutTypeToken(mc, q));
    }

    /** The arguments of a call; a type token's index is shifted out, and the others keep their parameter's type. */
    private static OutputBuilder argumentsWithoutTypeToken(MethodCall mc, Qualification q) {
        int token = CSharpContext.program().typeToken(mc.methodInfo());
        if (token < 0) return arguments(written(mc, mc.parameterExpressions()), mc.methodInfo(), q);
        List<Expression> args = CSharpTypeArguments.withoutTypeToken(mc);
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

    /** The arguments as the C# source wrote them: without those it left to their defaults (DEFAULT_ARGUMENTS). */
    static List<Expression> written(Expression call, List<Expression> args) {
        Source source = call.source();
        if (source == null || source.detailedSources() == null) return args;
        int defaulted = source.detailedSources().details(DetailedSources.DEFAULT_ARGUMENTS).size();
        return defaulted == 0 ? args : args.subList(0, Math.max(0, args.size() - defaulted));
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
    static OutputBuilder argument(Expression value, MethodInfo method, int i, Qualification q) {
        OutputBuilder elements = method != null && method.isConstructor()
                ? CSharpCreations.unboundElements(value, method, i, null, q) : null;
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
            CSharpType type = CSharpContext.program().facts().nullabilityAnalysed()
                    ? CSharpTypeName.declared(t, false, NullableState.NULLABLE, q) : CSharpTypeName.type(t, q);
            return castTo(type.toString(), text("null"));
        }
        // Marshal(TimeSpan v) of an adapter's XmlAdapter<string, TimeSpan>: the value type
        if (method != null && CSharpConversions.unboxedValue(value) && CSharpMethodPrinter.plainParameter(method, i)) {
            return CSharpConversions.unboxCast(CSharpTypeName.argument(value.parameterizedType(), q), value, q);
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
        if (method != null && target != null && CSharpConversions.rawArray(unwrap(value), target)) {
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
                        CSharpConversions.unboxCast(CSharpTypeName.of(concrete, q), value, q));
            }
        }
        if (declared != null && declared.isTypeParameter() && declared.arrays() == 0 && target != null
            && !target.isTypeParameter() && CSharpTypeName.valueReference(target) && CSharpConversions.unboxed(unwrap(value))) {
            return CSharpNullability.intoParameter(value, method, i,
                    CSharpConversions.unboxCast(CSharpTypeName.argument(unwrap(value).parameterizedType(), q), value, q));
        }
        // throwIfNull(T extends Enum<T>) of an enum's X?: Nullable<X> meets no bound of T, where T : Enum (CS0312;
        // iText layout's TextRenderer), the value type does
        if (declared != null && declared.isTypeParameter() && declared.arrays() == 0
            && declared.typeParameter().typeBounds().stream().anyMatch(b -> !b.isJavaLangObject())
            && CSharpConversions.unboxed(unwrap(value)) && !unwrap(value).parameterizedType().isBoxedExcludingVoid()) {
            return CSharpNullability.intoParameter(value, method, i,
                    CSharpConversions.unboxCast(CSharpTypeName.argument(unwrap(value).parameterizedType(), q), value, q));
        }
        // HashMap::new as a generic method's Supplier<Result_>: Java infers Result_ from where the reference goes, a
        // Map<Key, Value>, C# from the lambda's result, which is cast to it: () => (IDictionary<Key, Value>) new Dictionary…
        ParameterizedType inferred = unwrap(value) instanceof MethodReference mr ? CSharpLambdas.resultInferred(mr, method, i) : null;
        if (inferred != null) {
            MethodReference mr = (MethodReference) unwrap(value);
            return CSharpNullability.intoParameter(value, method, i,
                    CSharpLambdas.adapted(mr.parameterizedType(), CSharpLambdas.methodReference(mr, inferred, q), q));
        }
        // a List that is C#'s IList (lists=ilist) where a program method's List<? extends T> is expected, C#'s
        // IReadOnlyList<T> (or Collection<? extends T>, IReadOnlyCollection<T>): IList is none, the list it is may be;
        // AsReadOnlyList() gives it as one, covariant. Not a
        // library method's: its rule may pass the argument on as its result (Collections.unmodifiableList)
        if (target != null && method != null && CSharpNames.translated(method.typeInfo())
            && CSharpConversions.iListToReadOnly(unwrap(value), target)) {
            Expression inner = unwrap(value);
            CSharpContext.using(CSharpCompat.NAMESPACE);
            OutputBuilder list = inner instanceof VariableExpression || inner instanceof MethodCall ? print(inner, q)
                    : new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(print(inner, q))
                    .add(SymbolEnum.RIGHT_PARENTHESIS);
            return CSharpNullability.intoParameter(value, method, i,
                    list.add(SymbolEnum.DOT).add(text("AsReadOnlyList()")));
        }
        Supplier<OutputBuilder> widened = method == null || target == null ? null
                : CSharpConversions.widenedForInference(value, target, method, i, q);
        if (widened != null) return CSharpNullability.intoParameter(value, method, i, widened.get());
        boolean captured = method != null && i < method.parameters().size() && CSharpWildcards.capturedParameter(method, i);
        if (method != null && i < method.parameters().size()) {
            target = CSharpValueNulls.target(target, CSharpValueNulls.nullable(method.parameters().get(i)));
        }
        return CSharpNullability.intoParameter(value, method, i, CSharpConversions.converted(value, target, q, !captured));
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
                CSharpTypeArguments.commonArguments(formal.copyWithOneFewerArrays(), array.arrayInitializer().expressions(), generic)
                        .forEach(map::putIfAbsent);
            }
            for (int k = 0; k < method.parameters().size() && k < mc.parameterExpressions().size(); k++) {
                if (k != i && !method.parameters().get(k).isVarArgs()) {
                    CSharpTypeArguments.commonArguments(method.parameters().get(k).parameterizedType(),
                            List.of(mc.parameterExpressions().get(k)), generic).forEach(map::putIfAbsent);
                }
            }
        }
        map.values().removeIf(a -> !CSharpTypeArguments.writable(a, List.of()));
        List<TypeParameter> unknown = Stream.concat(generic.stream(), owner.typeParameters().stream()
                .filter(tp -> !CSharpContext.inScope(tp))).filter(tp -> !map.containsKey(tp)).toList();
        ParameterizedType known = unknown.isEmpty() ? formal : CSharpTypeName.erasedToWildcards(formal, unknown);
        return map.isEmpty() ? known : CstSupertypes.substitute(known, map);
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
     * An argument of a call printed by a template: as {@link CSharpConversions#converted}, and a collection's {@code Object} parameter, of {@code get}, {@code contains},
     * {@code remove}, is its element or key: a type argument, the value type itself in C#.
     */
    private static OutputBuilder templateArgument(MethodCall mc, int i, Expression value, Qualification q) {
        MethodInfo method = mc.methodInfo();
        OutputBuilder elements = mc.object() == null ? null
                : CSharpCreations.unboundElements(value, method, i, mc.object().parameterizedType(), q);
        if (elements != null) return elements;
        ParameterizedType type = parameterType(method, i);
        Expression inner = unwrap(value);
        boolean elementOrKey = type != null && type.arrays() == 0
                               && (type.isJavaLangObject() || type.isTypeParameter() && !type.typeParameter().isMethodTypeParameter())
                               && "java.util".equals(method.typeInfo().packageName())
                               && !method.typeInfo().typeParameters().isEmpty();
        if (elementOrKey && type.isJavaLangObject() && CSharpConversions.unboxed(inner)) {
            return CSharpConversions.unboxCast(CSharpTypeName.argument(inner.parameterizedType(), q), value, q);
        }
        // a library's parameter of a struct, TimeSpan, is the value type
        if (type != null && !type.isTypeParameter() && CSharpTypeName.valueReference(type) && CSharpConversions.unboxedValue(value)) {
            return CSharpConversions.unboxCast(CSharpTypeName.argument(inner.parameterizedType(), q), value, q);
        }
        // an X? (an enum's, an Integer's int?) as the element of a collection factory, Collections.singletonList(k)
        // a List<X>'s, whose type argument is the value type itself (iText sign's KeyUsageExtension, CS1950): cast
        if (type != null && type.isTypeParameter() && type.typeParameter().isMethodTypeParameter() && method.isStatic()
            && COLLECTION_FACTORIES.contains(method.typeInfo().fullyQualifiedName()) && type.arrays() == 0
            && CSharpConversions.unboxed(inner)) {
            return CSharpConversions.unboxCast(CSharpTypeName.argument(inner.parameterizedType(), q), value, q);
        }
        // the method's own type parameter is whatever the template makes of it: Objects.requireNonNullElse(i, 0) is
        // i ?? 0, of the int? itself
        if (type != null && type.isTypeParameter() && type.typeParameter().isMethodTypeParameter() && CSharpConversions.unboxed(inner)) {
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
                    CSharpConversions.unboxCast(CSharpTypeName.of(seen, q), value, q));
        }
        if (seen != null && (CSharpConversions.rawIntoGeneric(inner, seen)
                             || CSharpConversions.wildcardIntoGeneric(inner, seen))) type = seen;
        return CSharpNullability.intoParameter(value, method, i, elementOrKey, CSharpConversions.converted(value, type, q));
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

    /** A JDK method the mapping does not translate: counted, printed with its Java name. */
    static void unmapped(MethodInfo method, Expression use) {
        if (!CSharpNames.translated(method.typeInfo()) && !"ToString".equals(CSharpNames.method(method))
            && !"Equals".equals(CSharpNames.method(method)) && !"GetHashCode".equals(CSharpNames.method(method))) {
            CSharpContext.message(CSharpPrintCode.UNMAPPED_JDK, use,
                    method.typeInfo().fullyQualifiedName() + "." + method.name() + "/" + method.parameters().size());
        }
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
}
