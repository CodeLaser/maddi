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
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import io.codelaser.maddi.cst.api.expression.*;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.statement.ExpressionAsStatement;
import io.codelaser.maddi.cst.api.statement.Statement;
import io.codelaser.maddi.cst.api.type.NullableState;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.This;
import io.codelaser.maddi.cst.impl.output.*;
import io.codelaser.maddi.cst.print.translate.CstQueries;
import io.codelaser.maddi.cst.print.translate.CstSupertypes;

import static io.codelaser.maddi.cst.print.csharp.CSharpExpressionPrinter.parenthesized;
import static io.codelaser.maddi.cst.print.csharp.CSharpExpressionPrinter.print;
import static io.codelaser.maddi.cst.print.csharp.CSharpExpressionPrinter.receiver;
import static io.codelaser.maddi.cst.print.csharp.CSharpExpressionPrinter.text;

/**
 * Lambdas, method references, and anonymous classes that are lambdas in C#: as the delegate, or in the adapter of the
 * interface, that C# has for the functional interface.
 */
final class CSharpLambdas {

    private CSharpLambdas() {
    }

    /**
     * The result type of a constructor reference passed where the called method infers a type parameter of its own from
     * the functional interface's result, when that is another type than the one created; null otherwise.
     */
    static ParameterizedType resultInferred(MethodReference mr, MethodInfo method, int i) {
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
               && result.typeInfo().isInterface() && CSharpTypeArguments.writable(result, method.typeParameters()) ? result : null;
    }

    /** A lambda of a translated functional interface, which C# has as an interface: in its adapter class. */
    static OutputBuilder adapted(ParameterizedType functionalType, OutputBuilder lambda, Qualification q) {
        if (functionalType == null || functionalType.typeInfo() == null
            || !CSharpNames.lambdaAdapter(functionalType.typeInfo())) {
            return lambda;
        }
        return new OutputBuilderImpl().add(KeywordImpl.NEW).add(SpaceEnum.ONE)
                .add(text(CSharpNames.lambdaAdapterReference(functionalType.typeInfo(), CSharpTypeName.of(functionalType, q))))
                .add(SymbolEnum.LEFT_PARENTHESIS).add(lambda).add(SymbolEnum.RIGHT_PARENTHESIS);
    }

    /** The anonymous class of {@code cc} is printed as a lambda, see {@link #anonymousAsLambda}. */
    static boolean asLambda(ConstructorCall cc) {
        TypeInfo anonymous = cc.anonymousClass();
        if (!CSharpAnonymous.lambdaLike(anonymous)) return false;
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
    static OutputBuilder anonymousAsLambda(ConstructorCall cc, Qualification q) {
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

    static OutputBuilder lambda(Lambda lambda, Qualification q) {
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
    static OutputBuilder lambda(MethodInfo method, Supplier<String> parameters, boolean expressionStatement,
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
            if (returnedValue != null) return b.add(CSharpConversions.returned(returnedValue, q));
            if (expressionStatement && statements.size() == 1 && statements.getFirst() instanceof ExpressionAsStatement eas) {
                // a lambda of a void method: its expression's value is not used
                return b.add(method.isVoid() ? CSharpExpressionPrinter.printStatement(eas.expression(), q) : print(eas.expression(), q));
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
    static OutputBuilder methodReference(MethodReference mr, Qualification q) {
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
        return CSharpTypeName.withNullable(pt, CSharpType.text(type), state).toString();
    }

    /** {@code resultType}: a constructor reference's result as C# is to infer it, the created value cast to it. */
    static OutputBuilder methodReference(MethodReference mr, ParameterizedType resultType, Qualification q) {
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
                    ? CSharpTypeArguments.ownParametersAs(type.typeInfo(), result) : null;
            if (inferred != null) {
                type = inferred;
            } else if (raw) {
                // else from the delegate's parameters: Node::new as a Builder<String, List<String>>, whose
                // (K key, int index, Lifecycle<T> next) are (string, int, ILifecycle<List<string>>)
                type = CSharpTypeArguments.fromParameters(type, method, mr.concreteParameterTypes());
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
        CSharpCalls.unmapped(method, mr);
        String name = CSharpNames.method(method) + CSharpTypeArguments.methodGroupTypeArguments(mr, q);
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
        String property = method.isStatic() ? null : CSharpCalls.propertyOf(method);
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
}
