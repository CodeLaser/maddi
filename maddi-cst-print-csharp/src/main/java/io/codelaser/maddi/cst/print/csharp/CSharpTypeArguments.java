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
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import io.codelaser.maddi.cst.api.expression.*;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.info.TypeParameter;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.impl.output.*;
import io.codelaser.maddi.cst.print.translate.CstQueries;
import io.codelaser.maddi.cst.print.translate.CstSupertypes;

import static io.codelaser.maddi.cst.print.csharp.CSharpExpressionPrinter.unwrap;

/**
 * The type arguments of calls, creations, type tests and method groups that C# does not infer, or infers otherwise than
 * Java; and which types C# can write as one.
 */
final class CSharpTypeArguments {

    private CSharpTypeArguments() {
    }

    /** {@code <Foo>} for a call passing type token {@code Foo.class}; null when the method takes no type token. */
    private static String typeTokenArgument(MethodCall mc, Qualification q) {
        int token = CSharpContext.program().typeToken(mc.methodInfo());
        if (token < 0) return null;
        ParameterizedType type = mc.parameterExpressions().get(token).parameterizedType();
        return "<" + CSharpTypeName.argument(type.parameters().getFirst(), q) + ">";
    }

    /** The arguments of a call, without its type token. */
    static List<Expression> withoutTypeToken(MethodCall mc) {
        int token = CSharpContext.program().typeToken(mc.methodInfo());
        if (token < 0) return mc.parameterExpressions();
        List<Expression> args = new ArrayList<>(mc.parameterExpressions());
        args.remove(token);
        return args;
    }

    /** A call's type arguments: a dropped type token's, Java's explicit ones, or those C# cannot infer. */
    static String typeArguments(MethodCall mc, Qualification q) {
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
            if (value != null && unwrap(value).parameterizedType().isBoxedExcludingVoid() && CSharpConversions.unboxed(unwrap(value))) {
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
    static boolean uninferable(MethodInfo method) {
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
    static boolean onlyThroughLambdas(MethodCall mc) {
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
    static void match(ParameterizedType formal, ParameterizedType concrete, List<TypeParameter> typeParameters,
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

    static boolean hasWildcard(ParameterizedType t) {
        return t.wildcard() != null || t.parameters().stream().anyMatch(CSharpTypeArguments::hasWildcard);
    }

    /**
     * {@link #writable}, but with wildcards below the top, which C# prints as it prints the argument's or the
     * parameter's type they come from: {@code Pair<Mapper<A>, Collector<A, ?, R>>} of a {@code collector} declared so.
     */
    static boolean writableNested(ParameterizedType t, List<TypeParameter> typeParameters) {
        if (t.wildcard() != null) return false;
        if (t.isTypeParameter() || t.typeInfo() == null) return writable(t, typeParameters);
        return t.parameters().stream().allMatch(a -> a.wildcard() == null ? writableNested(a, typeParameters)
                : a.wildcard().isUnbound() || writableNested(a.withWildcard(null), typeParameters));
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
        return t.parameters().stream().allMatch(CSharpTypeArguments::ownTypeParameters);
    }

    /** What {@code values} of type {@code formal} make of {@code generic}'s type parameters, where they agree. */
    static Map<TypeParameter, ParameterizedType> commonArguments(ParameterizedType formal, List<Expression> values,
                                                                         List<TypeParameter> generic) {
        Map<TypeParameter, Set<ParameterizedType>> found = new HashMap<>();
        for (Expression value : values) {
            Expression inner = unwrap(value);
            if (inner instanceof NullConstant || inner instanceof Lambda || inner instanceof MethodReference) continue;
            Map<TypeParameter, ParameterizedType> inferred = new HashMap<>();
            match(formal, CSharpConversions.typeInCSharp(inner), generic, inferred);
            inferred.forEach((tp, a) -> found.computeIfAbsent(tp, x -> new HashSet<>()).add(a));
        }
        Map<TypeParameter, ParameterizedType> common = new HashMap<>();
        found.forEach((tp, all) -> {
            if (all.size() == 1 && !all.iterator().next().isPrimitiveExcludingVoid()) common.put(tp, all.iterator().next());
        });
        return common;
    }

    /** A raw constructor reference's type, its type arguments from the delegate's parameter types; else as it is. */
    static ParameterizedType fromParameters(ParameterizedType type, MethodInfo constructor,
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
    static ParameterizedType ownParametersAs(TypeInfo created, ParameterizedType declared) {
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

    /**
     * A method group's type arguments that C# does not infer from the delegate it converts to, a type parameter only the
     * result mentions: {@code AbstractMinMaxSlot::minState} as a {@code Supplier<State<R, R>>} is
     * {@code AbstractMinMaxSlot.MinState<R>} (CS0411). Empty when C# infers them, or one is not writable.
     */
    static String methodGroupTypeArguments(MethodReference mr, Qualification q) {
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
    static ParameterizedType rawTestArguments(ParameterizedType tested, ParameterizedType operand) {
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
}
