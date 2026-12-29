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
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import io.codelaser.maddi.cst.api.element.DetailedSources;
import io.codelaser.maddi.cst.api.expression.*;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.info.TypeParameter;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.statement.ReturnStatement;
import io.codelaser.maddi.cst.api.statement.Statement;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.impl.output.*;
import io.codelaser.maddi.cst.print.translate.CstQueries;
import io.codelaser.maddi.cst.print.translate.CstSupertypes;

import static io.codelaser.maddi.cst.print.csharp.CSharpExpressionPrinter.print;
import static io.codelaser.maddi.cst.print.csharp.CSharpExpressionPrinter.receiver;
import static io.codelaser.maddi.cst.print.csharp.CSharpExpressionPrinter.text;
import static io.codelaser.maddi.cst.print.csharp.CSharpExpressionPrinter.unwrap;

/**
 * Creations, {@code new …}: of objects, their diamonds resolved, of anonymous classes, and of arrays, with their
 * initializers.
 */
final class CSharpCreations {

    private CSharpCreations() {
    }

    /** A call of a struct's copy constructor ({@code MethodInfo.isCopyConstructor()}), which C# leaves implicit. */
    static boolean structCopy(ConstructorCall cc) {
        MethodInfo constructor = cc.constructor();
        return constructor != null && constructor.isCopyConstructor()
               && CSharpContext.program().struct(constructor.typeInfo());
    }

    static OutputBuilder constructorCall(ConstructorCall cc, Qualification q) {
        return constructorCall(cc, cc.parameterizedType(), q);
    }

    /** {@code value}, a {@code new}, as one of {@code type}: {@code new Dictionary<int, int?>()}. */
    static OutputBuilder creation(Expression value, ParameterizedType type, Qualification q) {
        return constructorCall((ConstructorCall) unwrap(value), type, q);
    }

    static OutputBuilder constructorCall(ConstructorCall cc, ParameterizedType type, Qualification q) {
        return CSharpExpressionPrinter.inCall(cc, () -> constructorCallInCall(cc, type, q));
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
        if (cc.constructor() != null && CSharpExpressionPrinter.marked(cc, DetailedSources.WITH)
            && CSharpInitializers.isWith(cc.constructor())) {
            OutputBuilder with = CSharpInitializers.printWith(cc, q);
            if (with != null) return with;
        }
        if (cc.constructor() != null && CSharpInitializers.is(cc.constructor())) {
            OutputBuilder initialized = CSharpInitializers.print(cc, type, q);
            if (initialized != null) return initialized;
        }
        // new AndThen<>(delegate, f) of a Collector<A, ?, I>: delegate.Open_(new …Opener_<A, I, X>(f))
        CSharpOpeners.Site site = CSharpOpeners.site(cc);
        if (site != null) return CSharpOpeners.call(site, q, (i, a) -> CSharpCalls.argument(a, cc.constructor(), i, q));
        TypeInfo created = !cc.callsConstructorOfCreatedType() ? null : cc.constructor().typeInfo();
        if (CSharpInner.withOuter(created)) {
            // an inner class's enclosing instance comes first: range.new Iterator() is new Iterator(range)
            String enclosing = cc.object() != null ? null : CSharpInner.enclosingInstance(created);
            if (cc.object() != null || enclosing != null) {
                OutputBuilder first = cc.object() != null ? receiver(cc.object(), q) : text(enclosing);
                return new OutputBuilderImpl().add(KeywordImpl.NEW).add(SpaceEnum.ONE).add(text(CSharpTypeName.of(type, q)))
                        .add(CSharpCalls.argumentsAfter(first, cc.parameterExpressions(), cc.constructor(), q));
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
                args.add(CSharpCalls.argument(cc.parameterExpressions().get(i), cc.constructor(), i, q));
            }
            args.add(text(comparer));
            return new OutputBuilderImpl().add(KeywordImpl.NEW).add(SpaceEnum.ONE)
                    .add(text(CSharpTypeName.created(resolved, q)))
                    .add(args.stream().collect(OutputBuilderImpl.joining(SymbolEnum.COMMA, SymbolEnum.LEFT_PARENTHESIS,
                            SymbolEnum.RIGHT_PARENTHESIS, GuideImpl.defaultGuideGenerator())));
        }
        return new OutputBuilderImpl().add(KeywordImpl.NEW).add(SpaceEnum.ONE)
                .add(text(CSharpTypeName.created(resolved, q)))
                .add(CSharpCalls.arguments(CSharpCalls.written(cc, cc.parameterExpressions()), cc.constructor(), q));
    }

    /** A creation by a library's rule for {@code constructor}. */
    private static OutputBuilder creation(LibraryMapping.Rule rule, ConstructorCall cc, MethodInfo constructor,
                                          ParameterizedType type, Qualification q) {
        rule.namespaces().forEach(CSharpContext::using);
        List<Expression> parameterExpressions = cc.parameterExpressions();
        List<Supplier<OutputBuilder>> args = IntStream.range(0, parameterExpressions.size())
                .mapToObj(i -> (Supplier<OutputBuilder>) () -> CSharpCalls.argument(parameterExpressions.get(i), constructor, i, q))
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
        if (from == null || from.parameters().size() != 2 || !CSharpTypeArguments.writable(from, List.of())
            || !CSharpTypeArguments.writable(created, List.of())
            || from.parameters().stream().anyMatch(a -> a.wildcard() != null)
            || created.parameters().stream().anyMatch(a -> a.wildcard() != null)
            || CSharpConversions.sameErased(from.parameters().get(0), created.parameters().get(0))
               && CSharpConversions.sameErased(from.parameters().get(1), created.parameters().get(1))) {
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
    static OutputBuilder unboundElements(Expression value, MethodInfo method, int i, ParameterizedType receiver,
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
        OutputBuilder adapted = CSharpLambdas.anonymousAsLambda(cc, q);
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
                        : CSharpCalls.argument(superArguments.get(i), superConstructor, i, q));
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
                .add(text(CSharpTypeName.of(named, q))).add(CSharpCalls.arguments(cc.parameterExpressions(), q));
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
                    .add(CSharpCalls.arguments(dimensions, q));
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
            if (asTarget != null) CSharpTypeArguments.match(asTarget, target, own, inferred);
        }
        List<ParameterizedType> arguments = new ArrayList<>();
        for (ParameterizedType a : type.parameters()) {
            if (a.isTypeParameter() && own.contains(a.typeParameter())) {
                ParameterizedType t = inferred.get(a.typeParameter());
                if (t == null || !CSharpTypeArguments.writableNested(t, own)) return type;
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
            CSharpTypeArguments.match(parameters.get(i).parameterizedType(), captured != null ? captured : arg.parameterizedType(), own,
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
        if (type.parameters().size() != own.size() || type.parameters().stream().noneMatch(CSharpTypeArguments::hasWildcard)
            || cc.parameterExpressions().stream().noneMatch(a -> CSharpContext.capturedType(unwrap(a)) != null)) {
            return type;
        }
        Map<TypeParameter, ParameterizedType> inferred = inferredFromArguments(cc, own);
        List<ParameterizedType> arguments = new ArrayList<>();
        for (int i = 0; i < own.size(); i++) {
            ParameterizedType a = type.parameters().get(i);
            if (!CSharpTypeArguments.hasWildcard(a)) {
                arguments.add(a);
                continue;
            }
            ParameterizedType t = inferred.get(own.get(i));
            if (t == null && own.get(i).typeBounds().size() == 1) {
                ParameterizedType bound = CstSupertypes.substitute(own.get(i).typeBounds().getFirst(), inferred);
                if (!CstQueries.mentionsAny(bound, own)) t = bound;
            }
            if (t == null || !CSharpTypeArguments.writable(t, List.of())) return type;
            arguments.add(t);
        }
        return type.withParameters(arguments);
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
            CSharpTypeArguments.match(method.returnType(), mc.concreteReturnType(), method.typeParameters(), bound);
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
     * {@code { a, b }}. C# allows nested braces only in a rectangular array's initializer: an element of a jagged
     * array that is itself an initializer is an array creation, {@code { new int[] { 1 }, null }}.
     */
    static OutputBuilder arrayInitializer(ArrayInitializer ai, ParameterizedType arrayType, Qualification q) {
        if (ai.expressions().isEmpty()) {
            return new OutputBuilderImpl().add(SymbolEnum.LEFT_BRACE).add(SymbolEnum.RIGHT_BRACE);
        }
        ParameterizedType element = arrayType.arrays() > 0 ? arrayType.copyWithOneFewerArrays() : arrayType;
        return ai.expressions().stream().map(x -> x instanceof ArrayInitializer nested
                ? new OutputBuilderImpl().add(KeywordImpl.NEW).add(SpaceEnum.ONE).add(text(CSharpTypeName.of(element, q)))
                        .add(SpaceEnum.ONE).add(arrayInitializer(nested, element, q))
                : CSharpConversions.unboxedValue(x) ? CSharpConversions.unboxCast(CSharpTypeName.argument(x.parameterizedType(), q), x, q)
                // an element converted as a value into the element type: a wildcard interface's value cast into the
                // generic type, new ITriFunction<A, B, C, object>[] { (ITriFunction<A, B, C, object>) leftMapping }
                : CSharpNullability.intoElement(x, element, CSharpConversions.converted(x, element, q)))
                        .collect(OutputBuilderImpl.joining(SymbolEnum.COMMA,
                SymbolEnum.LEFT_BRACE, SymbolEnum.RIGHT_BRACE, GuideImpl.defaultGuideGenerator()));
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
}
