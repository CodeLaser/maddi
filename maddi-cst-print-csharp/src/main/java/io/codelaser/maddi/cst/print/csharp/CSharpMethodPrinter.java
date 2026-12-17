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
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;

import io.codelaser.maddi.cst.api.expression.AnnotationExpression;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.MethodPrinter;
import io.codelaser.maddi.cst.api.info.OverloadedOperator;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.info.TypeParameter;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.statement.Block;
import io.codelaser.maddi.cst.api.statement.ExplicitConstructorInvocation;
import io.codelaser.maddi.cst.api.statement.Statement;
import io.codelaser.maddi.cst.api.type.NullableState;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.impl.output.*;
import io.codelaser.maddi.cst.print.translate.CstQueries;
import io.codelaser.maddi.cst.print.translate.CstSupertypes;

/**
 * Prints a {@link MethodInfo} as a C# method or constructor:
 * {@code [access] [static] [virtual|override|abstract] ReturnType Name<T>(T p, params U[] us) where T : … body}.
 * <ul>
 *   <li>a body that is a single {@code return} is an expression body, {@code => expr;};</li>
 *   <li>a constructor's {@code super(…)}/{@code this(…)} is its initializer, {@code : base(…)}/{@code : this(…)};</li>
 *   <li>a static initializer is the static constructor;</li>
 *   <li>a {@code synchronized} method is {@code [MethodImpl(MethodImplOptions.Synchronized)]};</li>
 *   <li>{@code throws} is dropped: C# has no checked exceptions.</li>
 * </ul>
 */
public record CSharpMethodPrinter(TypeInfo typeInfo, MethodInfo methodInfo, boolean formatter2) implements MethodPrinter {

    @Override
    public OutputBuilder print(Qualification q) {
        if (!CSharpContext.printing()) return CSharpContext.scoped(CSharpProgram.NONE, () -> print(q));
        CSharpContext.pushMethod(methodInfo);
        CSharpContext.enterScope(Set.of()); // the parameters'
        try {
            OutputBuilder method = printMethod(q);
            // compiled under a preprocessor condition (sharpen's addIfPreprocessorDirectiveCondition)
            String condition = method.isEmpty() ? null : CSharpContext.libraries().condition(methodInfo);
            if (condition == null) return method;
            return new OutputBuilderImpl().add(new TextImpl("#if " + condition)).add(SpaceEnum.NEWLINE).add(method)
                    .add(SpaceEnum.NEWLINE).add(new TextImpl("#endif"));
        } finally {
            CSharpContext.exitScope();
            CSharpContext.popMethod();
        }
    }

    /** The default method {@code methodInfo} of an interface, as {@code typeInfo}'s own ({@link CSharpSuperDefaults}). */
    OutputBuilder printSuperDefault(Qualification q) {
        CSharpContext.pushMethod(methodInfo);
        CSharpContext.enterScope(Set.of());
        try {
            CSharpWildcards.Captured captured = CSharpWildcards.captured(methodInfo, q);
            List<String> typeParameters = new ArrayList<>(methodInfo.typeParameters().stream()
                    .map(CSharpNames::typeParameter).toList());
            typeParameters.addAll(captured.typeParameters());
            OutputBuilder b = new OutputBuilderImpl().add(new TextImpl("private " + returnType(q))).add(SpaceEnum.ONE)
                    .add(new TextImpl(CSharpSuperDefaults.name(methodInfo)
                                      + (typeParameters.isEmpty() ? "" : "<" + String.join(", ", typeParameters) + ">")))
                    .add(parameters(methodInfo, captured, q));
            List<String> constraints = new ArrayList<>(CSharpTypeName.constraints(methodInfo.typeParameters(), q));
            constraints.addAll(captured.constraints());
            constraints.forEach(c -> b.add(SpaceEnum.ONE).add(new TextImpl(c)));
            List<Statement> statements = CstQueries.own(methodInfo.methodBody().statements());
            Expression returned = CstQueries.returnedValue(statements);
            return returned == null ? b.add(SpaceEnum.ONE).add(CSharpStatementPrinter.block(statements, q))
                    : b.add(SymbolEnum.binaryOperator("=>")).add(CSharpExpressionPrinter.returned(returned, q))
                    .add(SymbolEnum.SEMICOLON);
        } finally {
            CSharpContext.exitScope();
            CSharpContext.popMethod();
        }
    }

    private OutputBuilder printMethod(Qualification q) {
        OutputBuilder b = new OutputBuilderImpl();
        if (methodInfo.isStaticInitializer()) {
            return b.add(new TextImpl("static " + CSharpNames.type(typeInfo))).add(SymbolEnum.OPEN_CLOSE_PARENTHESIS)
                    .add(SpaceEnum.ONE).add(CSharpStatementPrinter.block(methodInfo.methodBody(), q));
        }
        // a method a mapping removes (sharpen's removeMethod): not printed, every overload
        if (CSharpContext.libraries().removes(methodInfo)) return b;
        if (methodInfo.isInstanceInitializer()) {
            // its code is in the constructors (CSharpInner#prologue)
            if (!CSharpInner.initializersPrinted(typeInfo)) {
                CSharpContext.message(CSharpPrintCode.INSTANCE_INITIALIZER, methodInfo, typeInfo.simpleName());
            }
            return b;
        }
        b.add(CSharpAttributes.uses(methodInfo.annotations(), methodInfo.isConstructor() ? LibraryMapping.Target.CONSTRUCTOR
                : LibraryMapping.Target.METHOD, q, true));
        // a property's [MethodImpl] goes on its get accessor (CS0592)
        if (methodInfo.isSynchronized() && propertyName() == null) {
            b.add(synchronizedAttribute()).add(SpaceEnum.NEWLINE);
        }
        StringBuilder modifiers = new StringBuilder();
        String access = CSharpModifiers.access(methodInfo, typeInfo);
        // C#'s interface members are public; a private one says so
        if (access != null) modifiers.append(access).append(' ');
        if (methodInfo.isStatic()) modifiers.append("static ");
        // a record's equals(Object) is C#'s Equals(R? other): a record synthesizes Equals(object) (CS0111), which
        // calls it with the other record, or with null
        boolean recordEquals = recordEquals(methodInfo);
        String inheritance = recordEquals ? null : CSharpModifiers.inheritance(methodInfo, typeInfo);
        if (inheritance != null) modifiers.append(inheritance).append(' ');
        if (methodInfo.isAsync()) modifiers.append("async "); // maddi#239

        if (methodInfo.isConstructor()) {
            boolean outer = CSharpInner.withOuter(typeInfo);
            b.add(new TextImpl(modifiers + CSharpNames.type(typeInfo)))
                    .add(outer ? outerParameters(methodInfo, q) : parameters(methodInfo, q));
            constructorBody(b, outer, q);
            return b;
        }
        CSharpWildcards.Captured captured = CSharpWildcards.captured(methodInfo, q);
        // <J> J mapping(), which a method that is not generic overrides: J erased to its bound (CSharpProgram)
        boolean erased = CSharpContext.program().erasedGeneric(methodInfo);
        List<String> allTypeParameters = new ArrayList<>(erased ? List.of() : methodInfo.typeParameters().stream()
                .map(CSharpNames::typeParameter).toList());
        allTypeParameters.addAll(captured.typeParameters());
        String typeParameters = allTypeParameters.isEmpty() ? "" : "<" + String.join(", ", allTypeParameters) + ">";
        MethodInfo overridden = CSharpHierarchy.interfaceMethodDefaulted(typeInfo, methodInfo);
        MethodInfo explicit = methodInfo.explicitlyImplements();
        if (explicit != null) {
            // an explicit implementation (maddi#239): no modifiers, the interface as the class sees it, its member's
            // name: IEnumerator<Block> IEnumerable<Block>.GetEnumerator()
            b.add(new TextImpl((methodInfo.isAsync() ? "async " : "") + returnType(q))).add(SpaceEnum.ONE)
                    .add(new TextImpl(explicitOwner(typeInfo, explicit, methodInfo, q) + "." + CSharpNames.method(explicit)
                                      + typeParameters));
        } else if (overridden != null) {
            // a default method for an inherited interface's method implements it explicitly
            ParameterizedType owner = CstSupertypes.asSeen(typeInfo, overridden.typeInfo());
            Map<TypeParameter, ParameterizedType> map = CstSupertypes.typeArguments(owner);
            b.add(new TextImpl(CSharpTypeName.of(CstSupertypes.substituteDroppingWildcards(overridden.returnType(), map), q)))
                    .add(SpaceEnum.ONE)
                    .add(new TextImpl(CSharpTypeName.of(owner, q) + "." + (CSharpNames.translated(overridden.typeInfo())
                            ? CSharpNames.method(overridden) : CSharpNames.method(methodInfo)) + typeParameters));
        } else {
            OverloadedOperator op = CSharpExpressionPrinter.csharpOperator(methodInfo);
            String property = propertyName();
            if (op != null && op.isConversion()) {
                // public static implicit operator Celsius(double d)
                b.add(new TextImpl(modifiers + op.symbol() + " operator " + returnType(q)));
            } else if (op != null) {
                // public static Money operator +(Money a, Money b)
                b.add(new TextImpl(modifiers + returnType(q))).add(SpaceEnum.ONE)
                        .add(new TextImpl("operator " + op.symbol()));
            } else if (property != null) {
                return property(b, modifiers.toString(), property, q);
            } else {
                b.add(new TextImpl(modifiers + returnType(q))).add(SpaceEnum.ONE)
                        .add(new TextImpl(CSharpNames.method(methodInfo) + typeParameters));
            }
        }
        b.add(recordEquals ? recordEqualsParameter(methodInfo, q) : parameters(methodInfo, captured, q));
        // an override and an explicit implementation inherit the constraints, and may not repeat them (CS0460)
        boolean inherited = overridden != null || inheritance != null && inheritance.contains("override");
        List<String> constraints = new ArrayList<>(erased || inherited ? List.of()
                : CSharpTypeName.constraints(methodInfo.typeParameters(), q));
        if (!inherited) constraints.addAll(captured.constraints());
        for (String constraint : constraints) {
            b.add(SpaceEnum.ONE).add(new TextImpl(constraint));
        }
        Block body = methodInfo.methodBody();
        if (methodInfo.isAbstract() || body == null) return b.add(SymbolEnum.SEMICOLON);
        List<Statement> statements = CstQueries.own(body.statements());
        Expression returnedValue = CstQueries.returnedValue(statements);
        if (returnedValue != null) {
            return b.add(SymbolEnum.binaryOperator("=>")).add(CSharpExpressionPrinter.returned(returnedValue, q))
                    .add(SymbolEnum.SEMICOLON);
        }
        return b.add(SpaceEnum.ONE).add(CSharpStatementPrinter.block(statements, q));
    }

    /**
     * A method that is a property without a field ({@link CSharpProperties}): {@code T Name { get; }} when abstract,
     * {@code T Name => expr;} for a returned expression, {@code T Name { get { … } }} for any other body.
     */
    private OutputBuilder property(OutputBuilder b, String modifiers, String name, Qualification q) {
        b.add(new TextImpl(modifiers + returnType(q))).add(SpaceEnum.ONE).add(new TextImpl(name));
        Block body = methodInfo.methodBody();
        if (methodInfo.isAbstract() || body == null) return b.add(new TextImpl("{ get; }"));
        List<Statement> statements = CstQueries.own(body.statements());
        Expression returnedValue = CstQueries.returnedValue(statements);
        if (methodInfo.isSynchronized()) {
            // { [MethodImpl(MethodImplOptions.Synchronized)] get => expr; }: an attribute goes on an accessor
            b.add(SpaceEnum.ONE).add(SymbolEnum.LEFT_BRACE).add(synchronizedAttribute()).add(SpaceEnum.ONE)
                    .add(new TextImpl("get"));
            if (returnedValue != null) {
                b.add(SymbolEnum.binaryOperator("=>")).add(CSharpExpressionPrinter.returned(returnedValue, q))
                        .add(SymbolEnum.SEMICOLON);
            } else {
                b.add(SpaceEnum.ONE).add(CSharpStatementPrinter.block(statements, q));
            }
            return b.add(SymbolEnum.RIGHT_BRACE);
        }
        if (returnedValue != null) {
            return b.add(SymbolEnum.binaryOperator("=>")).add(CSharpExpressionPrinter.returned(returnedValue, q))
                    .add(SymbolEnum.SEMICOLON);
        }
        return b.add(SpaceEnum.ONE).add(SymbolEnum.LEFT_BRACE).add(new TextImpl("get")).add(SpaceEnum.ONE)
                .add(CSharpStatementPrinter.block(statements, q)).add(SymbolEnum.RIGHT_BRACE);
    }

    /** The name of the property this method prints as ({@link CSharpProperties}); null when it prints otherwise. */
    private String propertyName() {
        if (methodInfo.isConstructor() || methodInfo.explicitlyImplements() != null
            || CSharpHierarchy.interfaceMethodDefaulted(typeInfo, methodInfo) != null
            || CSharpExpressionPrinter.csharpOperator(methodInfo) != null) {
            return null;
        }
        return CSharpContext.program().computedProperty(methodInfo);
    }

    private static OutputBuilder synchronizedAttribute() {
        CSharpContext.using("System.Runtime.CompilerServices");
        return new OutputBuilderImpl().add(new TextImpl("[MethodImpl(MethodImplOptions.Synchronized)]"));
    }

    /** The interface an explicit implementation names, as {@code type} implements it: {@code IEnumerable<Block>}. */
    static String explicitOwner(TypeInfo type, MethodInfo implemented, Qualification q) {
        return explicitOwner(type, implemented, null, q);
    }

    /**
     * As {@link #explicitOwner(TypeInfo, MethodInfo, Qualification)}, the one of the interface's instances the type
     * implements whose member has {@code implementation}'s parameters: C# implements an interface more than once,
     * {@code ITypeConverter<Source<T>, int>} and {@code ITypeConverter<int, Destination<T>>} (AutoMapper).
     */
    static String explicitOwner(TypeInfo type, MethodInfo implemented, MethodInfo implementation, Qualification q) {
        ParameterizedType owner = CstSupertypes.asSeen(type, implemented.typeInfo());
        if (implementation != null && owner != null) {
            List<ParameterizedType> instances = instances(type, implemented.typeInfo());
            if (instances.size() > 1) {
                for (ParameterizedType instance : instances) {
                    Map<TypeParameter, ParameterizedType> map = CstSupertypes.typeArguments(instance);
                    if (implemented.parameters().size() != implementation.parameters().size()) break;
                    boolean all = true;
                    for (int i = 0; all && i < implemented.parameters().size(); i++) {
                        // as C# writes them: a type argument int is the CST's Integer
                        all = CSharpTypeName.argument(CstSupertypes.substitute(
                                implemented.parameters().get(i).parameterizedType(), map), q)
                                .equals(CSharpTypeName.argument(implementation.parameters().get(i).parameterizedType(), q));
                    }
                    if (all) {
                        owner = instance;
                        break;
                    }
                }
            }
        }
        return CSharpTypeName.of(owner != null ? owner : implemented.typeInfo().asSimpleParameterizedType(), q);
    }

    /** Every instance of {@code ancestor} among {@code type}'s supertypes, in {@code type}'s type parameters. */
    private static List<ParameterizedType> instances(TypeInfo type, TypeInfo ancestor) {
        List<ParameterizedType> found = new ArrayList<>();
        java.util.Deque<ParameterizedType> todo = new java.util.ArrayDeque<>();
        if (type.parentClass() != null) todo.add(type.parentClass());
        todo.addAll(type.interfacesImplemented());
        int budget = 1000;
        while (!todo.isEmpty() && budget-- > 0) {
            ParameterizedType pt = todo.poll();
            TypeInfo t = pt.typeInfo();
            if (t == null) continue;
            if (t.equals(ancestor)) {
                if (!found.contains(pt)) found.add(pt);
                continue;
            }
            Map<TypeParameter, ParameterizedType> map = CstSupertypes.typeArguments(pt);
            if (t.parentClass() != null) todo.add(CstSupertypes.substitute(t.parentClass(), map));
            t.interfacesImplemented().forEach(i -> todo.add(CstSupertypes.substitute(i, map)));
        }
        return found;
    }

    /** The return type, {@code T?} when the method may return null; {@code ref T}, {@code ref readonly T} (maddi#239). */
    private String returnType(Qualification q) {
        String byReference = switch (methodInfo.returnPassing()) {
            case REF -> "ref ";
            case IN -> "ref readonly ";
            default -> "";
        };
        return byReference + valueReturnType(q);
    }

    private String valueReturnType(Qualification q) {
        if (CSharpContext.program().erasedGeneric(methodInfo) && methodInfo.returnType().isTypeParameter()) {
            return CSharpTypeName.rawArgument(methodInfo.returnType().typeParameter(), q);
        }
        if (boxedTypeArgument(methodInfo.returnType(), methodInfo, MethodInfo::returnType)) {
            return CSharpTypeName.argument(methodInfo.returnType(), q);
        }
        NullableState nullable = CSharpContext.program().facts().nullable(methodInfo);
        String type = CSharpTypeName.declared(methodInfo.returnType(), CSharpContext.program().readOnly(methodInfo),
                nullable, q);
        // an enum's or a struct's result that may be null: X? (CSharpValueNulls)
        type = CSharpValueNulls.declared(CSharpValueNulls.nullable(methodInfo), methodInfo.returnType(), type);
        return nullableTypeParameter(methodInfo.returnType(), methodInfo, nullable) ? type + "?" : type;
    }

    /**
     * A boxed type, an enum or a struct ({@link CSharpTypeName#valueReference}) where a method it overrides has a type
     * parameter of its class: the overridden method's
     * {@code T Describe()} in {@code Holder<int>} is {@code int Describe()}, so {@code Integer describe()} is
     * {@code int Describe()}, not {@code int?} (CS0508), and a parameter likewise (CS0115).
     */
    /** A library interface's method a superclass of the program declares abstract: S Next() of IJavaIterator<S>. */
    private static boolean redeclaredAbove(MethodInfo o, TypeInfo owner) {
        return CstQueries.superclasses(owner).stream().anyMatch(s -> CSharpHierarchy.leftAbstract(s).stream()
                .anyMatch(l -> l.method().equals(o)));
    }

    /** {@code method}'s result is printed as the value type itself, an override of {@code T Get()}. */
    static boolean plainResult(MethodInfo method) {
        return boxedTypeArgument(method.returnType(), method, MethodInfo::returnType);
    }

    /** {@code method}'s parameter {@code i} is printed as the value type itself, an override of {@code Set(T t)}. */
    static boolean plainParameter(MethodInfo method, int i) {
        if (i >= method.parameters().size()) return false;
        return boxedTypeArgument(method.parameters().get(i).parameterizedType(), method,
                o -> o.parameters().size() > i ? o.parameters().get(i).parameterizedType() : null);
    }

    private static boolean boxedTypeArgument(ParameterizedType pt, MethodInfo method,
                                             Function<MethodInfo, ParameterizedType> inOverridden) {
        if (!CSharpTypeName.valueReference(pt)) return false;
        // a type of the program: a library's mapping may keep int? as the argument (IJavaEntry<int?, V>); an enum's
        // or a struct's is the value type (IComparer<E>)
        boolean boxed = pt.isBoxedExcludingVoid();
        return method.overrides().stream().filter(o -> o != method).anyMatch(o -> {
            ParameterizedType in = inOverridden.apply(o);
            if (in == null || in.arrays() != 0 || !in.isTypeParameter() || in.typeParameter() == null
                || in.typeParameter().isMethodTypeParameter()) {
                return false;
            }
            if (!boxed || CSharpNames.translated(o.typeInfo()) || redeclaredAbove(o, method.typeInfo())) return true;
            // a library type's: as the supertype's argument prints, IJavaIterator<long> of Iterator<Long>
            return plainArgument(method.typeInfo(), o.typeInfo(), in.typeParameter());
        });
    }

    /** {@code lib}'s type parameter {@code tp}, as {@code type} extends or implements it, prints without {@code ?}. */
    private static boolean plainArgument(TypeInfo type, TypeInfo lib, TypeParameter tp) {
        ParameterizedType seen = CstSupertypes.asSeen(type, lib);
        if (seen == null || tp.getIndex() >= seen.parameters().size()) return false;
        return !CSharpTypeName.argument(seen.parameters().get(tp.getIndex()), null).endsWith("?");
    }

    /** {@code : base(…)} or {@code : this(…)} from the first statement, then the rest of the body. */
    private void constructorBody(OutputBuilder b, boolean outer, Qualification q) {
        Block body = methodInfo.methodBody();
        List<Statement> statements = body == null ? List.of()
                : CstQueries.own(body.statements());
        boolean chained = false;
        ParameterizedType parent = typeInfo.parentClass();
        boolean outerParent = outer && parent != null && CSharpInner.withOuter(parent.typeInfo());
        if (!statements.isEmpty() && statements.getFirst() instanceof ExplicitConstructorInvocation eci) {
            chained = !eci.isSuper();
            // an inner class passes its enclosing instance on: this(outer, …), base(outer, …)
            boolean passOuter = outer && (chained || outerParent);
            if (passOuter) {
                b.add(SymbolEnum.COLON).add(eci.isSuper() ? CSharpKeyword.BASE : KeywordImpl.THIS)
                        .add(CSharpExpressionPrinter.argumentsAfter(new OutputBuilderImpl().add(new TextImpl("outer")), eci.parameterExpressions(),
                                eci.methodInfo(), q));
            } else if (!eci.isSuper() || !eci.parameterExpressions().isEmpty()) {
                b.add(SymbolEnum.COLON).add(eci.isSuper() ? CSharpKeyword.BASE : KeywordImpl.THIS)
                        .add(CSharpExpressionPrinter.arguments(eci.parameterExpressions(), eci.methodInfo(), q));
            }
            statements = statements.subList(1, statements.size());
        } else if (outerParent) {
            b.add(SymbolEnum.COLON).add(CSharpKeyword.BASE).add(CSharpExpressionPrinter.argumentsAfter(
                    new OutputBuilderImpl().add(new TextImpl("outer")), List.of(), null, q));
        }
        if (!chained && (outer || CSharpInner.initializedInConstructor(typeInfo)
                         || CSharpInner.hasInitializer(typeInfo))) {
            b.add(SpaceEnum.ONE).add(CSharpStatementPrinter.block(statements,
                    () -> CSharpInner.prologue(typeInfo, methodInfo, outer, q), q));
        } else {
            b.add(SpaceEnum.ONE).add(CSharpStatementPrinter.block(statements, q));
        }
    }

    /** An inner class's constructor's parameters: its enclosing instance first, {@code (Outer outer, …)}. */
    private static OutputBuilder outerParameters(MethodInfo methodInfo, Qualification q) {
        OutputBuilder first = new OutputBuilderImpl().add(new TextImpl(CSharpInner.outerTypeName(methodInfo.typeInfo())
                                                                      + " outer"));
        return Stream.concat(Stream.of(first), methodInfo.parameters().stream()
                        .map(p -> parameter(p, null, q)))
                .collect(OutputBuilderImpl.joining(SymbolEnum.COMMA, SymbolEnum.LEFT_PARENTHESIS,
                        SymbolEnum.RIGHT_PARENTHESIS, GuideImpl.generatorForParameterDeclaration()));
    }

    private static boolean recordEquals(MethodInfo m) {
        return m.typeInfo().typeNature().isRecord() && !m.isStatic() && "equals".equals(m.name())
               && m.parameters().size() == 1 && m.parameters().getFirst().parameterizedType().isJavaLangObject();
    }

    /**
     * {@code (R? o)}, the record's own type: {@code ?} in a nullable context. A record struct's is {@code (R o)}, the
     * {@code Equals} its synthesized equality calls ({@code R?} would be another method, of {@code Nullable<R>}).
     */
    private static OutputBuilder recordEqualsParameter(MethodInfo m, Qualification q) {
        TypeInfo record = m.typeInfo();
        String type = CSharpNames.type(record) + (record.typeParameters().isEmpty() ? "" : "<" + String.join(", ",
                record.typeParameters().stream().map(CSharpNames::typeParameter).toList()) + ">");
        String nullable = CSharpContext.program().facts().nullabilityAnalysed()
                          && !CSharpContext.program().struct(record) ? "?" : "";
        return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS)
                .add(new TextImpl(type + nullable + " " + CSharpContext.declare(m.parameters().getFirst().name())))
                .add(SymbolEnum.RIGHT_PARENTHESIS);
    }

    /** {@code (int a, params string[] rest)}. */
    static OutputBuilder parameters(MethodInfo methodInfo, Qualification q) {
        return parameters(methodInfo, CSharpWildcards.Captured.NONE, q);
    }

    private static OutputBuilder parameters(MethodInfo methodInfo, CSharpWildcards.Captured captured, Qualification q) {
        if (methodInfo.parameters().isEmpty()) return new OutputBuilderImpl().add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
        int token = CSharpContext.program().typeToken(methodInfo);
        // a type token, Class<T> type, is the type argument T
        if (token >= 0 && methodInfo.parameters().size() == 1) {
            return new OutputBuilderImpl().add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
        }
        int[] order = CSharpExpressionPrinter.order(methodInfo, methodInfo.parameters().size());
        if (order.length == 0) return new OutputBuilderImpl().add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
        return Arrays.stream(order).mapToObj(i -> methodInfo.parameters().get(i)).filter(p -> p.index() != token)
                .map(p -> parameter(p, captured.names().get(p.index()), q))
                .collect(OutputBuilderImpl.joining(SymbolEnum.COMMA, SymbolEnum.LEFT_PARENTHESIS,
                        SymbolEnum.RIGHT_PARENTHESIS, GuideImpl.generatorForParameterDeclaration()));
    }

    /**
     * A nullable parameter or result of a method's own type parameter's type is {@code T?} in a static method, as
     * {@link CSharpTypeName#declared} has a class's type parameter: C# infers {@code T} from an argument that may be
     * null as the type without {@code ?}, so that {@code EnsureNotNull<T>(T? o, …)} returns a non-null {@code T}. In a
     * method that may override or be overridden, C# reads that {@code T?} as {@code Nullable<T>} unless the override
     * says {@code where T : default}.
     */
    private static boolean nullableTypeParameter(ParameterInfo p, NullableState nullable) {
        return !p.isVarArgs() && nullableTypeParameter(p.parameterizedType(), p.methodInfo(), nullable);
    }

    /** A nullable parameter or result of {@code method} whose type is a type parameter: as above, {@code T?}. */
    private static boolean nullableTypeParameter(ParameterizedType type, MethodInfo method,
                                                 NullableState nullable) {
        return nullable == NullableState.NULLABLE && type.isTypeParameter()
               && type.arrays() == 0 && type.typeParameter().isMethodTypeParameter()
               && (method.isStatic() || method.isConstructor());
    }

    /** An indexer's parameters, the first {@code count} of its accessor's: {@code [int index]}. */
    static OutputBuilder indexerParameters(MethodInfo accessor, int count, Qualification q) {
        return accessor.parameters().subList(0, count).stream().map(p -> parameter(p, null, q))
                .collect(OutputBuilderImpl.joining(SymbolEnum.COMMA, SymbolEnum.LEFT_BRACKET,
                        SymbolEnum.RIGHT_BRACKET, GuideImpl.generatorForParameterDeclaration()));
    }

    private static OutputBuilder parameter(ParameterInfo p, List<String> wildcardNames, Qualification q) {
        if (!CSharpTypeName.enumerableOverload(p.methodInfo(), p.index())) return parameter0(p, wildcardNames, q);
        CSharpTypeName.COLLECTION_AS_ICOLLECTION.set(true);
        try {
            return parameter0(p, wildcardNames, q);
        } finally {
            CSharpTypeName.COLLECTION_AS_ICOLLECTION.set(false);
        }
    }

    private static OutputBuilder parameter0(ParameterInfo p, List<String> wildcardNames, Qualification q) {
        CSharpProgram program = CSharpContext.program();
        String type;
        if (CSharpCovariantInterfaces.isParameter(p)) {
            type = CSharpTypeName.withNullable(p.parameterizedType(),
                    CSharpCovariantInterfaces.type(p.parameterizedType(), q), program.facts().nullable(p));
        } else if (wildcardNames != null) {
            type = CSharpTypeName.withNullable(p.parameterizedType(),
                    CSharpWildcards.type(p.parameterizedType(), wildcardNames, q), program.facts().nullable(p));
        } else if (rawOverride(p) instanceof ParameterizedType generic) {
            type = CSharpTypeName.of(generic, q);
        } else if (boxedTypeArgument(p.parameterizedType(), p.methodInfo(), o -> o.parameters().size() > p.index()
                ? o.parameters().get(p.index()).parameterizedType() : null)) {
            type = CSharpTypeName.argument(p.parameterizedType(), q);
        } else {
            type = CSharpTypeName.declared(p.parameterizedType(), program.readOnly(p), program.facts().nullable(p), q);
            type = CSharpValueNulls.declared(CSharpValueNulls.nullable(p), p.parameterizedType(), type);
            if (program.facts().preconditionNonNull(p) && program.facts().nullable(p) != NullableState.NULLABLE) {
                CSharpContext.message(CSharpPrintCode.PRECONDITION_NON_NULL, p, p.methodInfo().name() + "(" + p.name()
                        + "): non-nullable, the method's precondition");
            }
            if (nullableTypeParameter(p, program.facts().nullable(p))) type += "?";
        }
        // static T M(this R r): an extension method's receiver (maddi#239)
        String passing = (p.index() == 0 && p.methodInfo().isExtension() ? "this " : "") + passing(p);
        List<AnnotationExpression> attributes = p.annotations().stream().filter(a -> !defaultValueAttribute(a)).toList();
        OutputBuilder out = new OutputBuilderImpl().add(CSharpAttributes.uses(attributes, LibraryMapping.Target.PARAMETER, q, false)).add(new TextImpl((p.isVarArgs() ? "params " : "") + passing + type + " "
                                                        + CSharpContext.declare(p.name())));
        OutputBuilder defaultValue = defaultValue(p, q);
        return defaultValue == null ? out : out.add(SpaceEnum.ONE).add(SymbolEnum.assignment("=")).add(SpaceEnum.ONE).add(defaultValue);
    }

    /**
     * A raw parameter of an override of a library method, addAll(Collection c) of a Set<V> (iText commons's
     * ConcurrentHashSet): the library's parameter as the class sees it, Collection<? extends V>'s ICollection<V>,
     * Collection<?>'s IEnumerable, which the compatibility library's JavaSet declares; Java's raw Collection is
     * ICollection<object>, no override of either (CS0115). Null when the parameter is not raw or overrides none.
     */
    private static ParameterizedType rawOverride(ParameterInfo p) {
        ParameterizedType pt = p.parameterizedType();
        MethodInfo method = p.methodInfo();
        if (pt.typeInfo() == null || pt.arrays() > 0 || !pt.parameters().isEmpty()
            || pt.typeInfo().typeParameters().isEmpty() || method.isStatic()) {
            return null;
        }
        for (MethodInfo o : method.overrides()) {
            if (o == method || CSharpNames.translated(o.typeInfo()) || o.parameters().size() <= p.index()) continue;
            ParameterizedType declared = o.parameters().get(p.index()).parameterizedType();
            if (declared.typeInfo() != pt.typeInfo() || declared.arrays() > 0 || declared.parameters().isEmpty()) continue;
            if (declared.parameters().stream().allMatch(a -> a.wildcard() != null && a.wildcard().isUnbound())) {
                return declared;
            }
            ParameterizedType owner = CstSupertypes.asSeen(method.typeInfo(), o.typeInfo());
            if (owner == null) continue;
            return CstSupertypes.substituteDroppingWildcards(declared, CstSupertypes.typeArguments(owner));
        }
        return null;
    }

    private static final String OPTIONAL = "System.Runtime.InteropServices.OptionalAttribute";
    private static final String DEFAULT_PARAMETER_VALUE = "System.Runtime.InteropServices.DefaultParameterValueAttribute";

    private static boolean defaultValueAttribute(AnnotationExpression a) {
        String fqn = a.typeInfo().fullyQualifiedName();
        return OPTIONAL.equals(fqn) || DEFAULT_PARAMETER_VALUE.equals(fqn);
    }

    /*
     An optional parameter's default, int x = 5 (maddi#239): the CST has it as .NET's metadata does, the attributes
     [Optional, DefaultParameterValue(5)], or [Optional] alone for default. Null for a parameter without.
     */
    private static OutputBuilder defaultValue(ParameterInfo p, Qualification q) {
        boolean optional = false;
        Expression value = null;
        for (AnnotationExpression a : p.annotations()) {
            String fqn = a.typeInfo().fullyQualifiedName();
            if (OPTIONAL.equals(fqn)) optional = true;
            else if (DEFAULT_PARAMETER_VALUE.equals(fqn) && !a.keyValuePairs().isEmpty()) {
                value = a.keyValuePairs().getFirst().value();
            }
        }
        if (!optional) return null;
        return value == null ? new OutputBuilderImpl().add(new TextImpl("default")) : CSharpExpressionPrinter.print(value, q);
    }

    /** {@code ref }, {@code out }, {@code in } before a parameter's type, or nothing (maddi#239). */
    static String passing(ParameterInfo p) {
        return switch (p.passing()) {
            case VALUE -> "";
            case REF -> "ref ";
            case OUT -> "out ";
            case IN -> "in ";
        };
    }
}
