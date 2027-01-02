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

package io.codelaser.maddi.inspection.api.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import io.codelaser.maddi.cst.api.expression.ConstantExpression;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.info.TypeParameter;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.type.TypeNature;

/**
 * What another primary type's source can see of a primary type when javac attributes it: the declarations, as text
 * with names instead of identities, so that two generations of the type compare.
 * <p>
 * A re-parse rebuilds the changed types and <em>rewires</em> their dependents: the dependents' code is copied, each
 * reference re-pointed at the new object of the same name. That is right as long as javac would resolve every name in
 * the dependents as it did before, which holds for an edit of a body or a comment and fails for an edit of a
 * declaration: an overload added ({@code scale(String)} next to {@code scale(Object)}), an inherited method now
 * overridden, a supertype, a constant's value. A dependent rewired across such an edit keeps calling the method it
 * called before, and its analysis is that of code that no longer exists
 * (docs/design/incremental-and-overlay.md §5 item 3). So: equal signatures, rewire; different, re-parse the dependents.
 * <p>
 * In: the type's kind, modifiers, type parameters and supertypes; of every member that is not private, its modifiers,
 * name and types (a method's type parameters, parameters, varargs, return type and exceptions); the initializer of a
 * final field of a primitive type or String, which javac may inline in a dependent; the nested types, recursively.
 * Out: bodies, other initializers, comments, annotations (a dependent reads their effect from the analysis, not from
 * the parse), private members (no other primary type can name them), anonymous and local types. The order of the
 * members is out too.
 */
public final class DeclarationSignature {

    private DeclarationSignature() {
    }

    public static String of(TypeInfo primaryType) {
        StringBuilder sb = new StringBuilder();
        type(primaryType, sb);
        return sb.toString();
    }

    /**
     * What code must use to notice the difference between two generations of a type, when only methods, constructors and
     * fields differ: one of these, as in {@link DeclarationDependencies.Direct#uses()}. Code of a subtype can notice it
     * without. A method that is added can only be meant where its name is written, or where a statement or expression
     * calls it unasked.
     *
     * @return empty when every type that relies on this one is concerned: its supertypes, modifiers or type parameters
     * differ, or a member of a record or an annotation
     */
    public static Optional<Set<String>> usesConcerned(TypeInfo before, TypeInfo after) {
        Declarations old = new Declarations(new ArrayList<>(), new HashMap<>(), new HashSet<>());
        declarations(before, old);
        Declarations current = new Declarations(new ArrayList<>(), new HashMap<>(), new HashSet<>());
        declarations(after, current);
        if (!old.headers.equals(current.headers)) return Optional.empty();
        Set<String> uses = new TreeSet<>();
        for (Declarations one : List.of(old, current)) {
            Declarations other = one == old ? current : old;
            for (Map.Entry<String, Set<String>> e : one.uses.entrySet()) {
                if (other.uses.containsKey(e.getKey())) continue;
                if (e.getValue().isEmpty()) return Optional.empty();
                uses.addAll(e.getValue());
            }
        }
        // in one of the two generations: an interface that gets a second abstract method was one for lambdas
        old.lambdas.addAll(current.lambdas);
        if (!Collections.disjoint(uses, old.lambdas)) uses.add(DeclarationDependencies.LAMBDA);
        return Optional.of(uses);
    }

    /**
     * The static methods and fields, its own and those it inherits, that a type did not have or that differ: what code
     * uses that can mean one of them now through a static import on demand, as in
     * {@link DeclarationDependencies.Direct#uses()}.
     */
    static Set<String> newStatics(TypeInfo before, TypeInfo after) {
        Map<String, Set<String>> old = new HashMap<>();
        statics(before, old, new HashSet<>());
        Map<String, Set<String>> current = new HashMap<>();
        statics(after, current, new HashSet<>());
        Set<String> uses = new TreeSet<>();
        current.forEach((text, by) -> {
            if (!old.containsKey(text)) uses.addAll(by);
        });
        return uses;
    }

    private static void statics(TypeInfo type, Map<String, Set<String>> result, Set<TypeInfo> done) {
        if (type == null || !done.add(type)) return;
        String owner = type.fullyQualifiedName() + ' ';
        for (FieldInfo field : type.fields()) {
            if (!field.isStatic() || field.access().isPrivate()) continue;
            result.put(owner + field(field), Set.of(field.name(), DeclarationDependencies.typeName(field.name())));
        }
        type.methodStream().filter(m -> m.isStatic() && visible(m))
                .forEach(m -> result.put(owner + method(m), Set.of(m.name())));
        if (type.parentClass() != null) statics(type.parentClass().typeInfo(), result, done);
        type.interfacesImplemented().forEach(pt -> statics(pt.typeInfo(), result, done));
    }

    /*
     uses: of each member's text, what uses the member; empty when that cannot be said
     lambdas: the use by a lambda, of each interface that one can implement
     */
    private record Declarations(List<String> headers, Map<String, Set<String>> uses, Set<String> lambdas) {
    }

    private static void declarations(TypeInfo type, Declarations result) {
        result.headers.add(header(type));
        String owner = type.fullyQualifiedName() + ' ';
        TypeNature nature = type.typeNature();
        if (type.isFunctionalInterface()) result.lambdas.add(DeclarationDependencies.implementation(type));
        boolean known = nature.isClass() || nature.isInterface() || nature.isEnum();
        for (FieldInfo field : type.fields()) {
            if (field.access().isPrivate()) continue;
            Set<String> uses = new HashSet<>();
            if (known) {
                uses.add(field.name());
                uses.add(DeclarationDependencies.typeName(field.name()));
                if (nature.isEnum()) uses.add(DeclarationDependencies.SWITCH);
                if (field.isFinal() && inlinable(field.type())) uses.add(DeclarationDependencies.TYPE_ANNOTATION);
            }
            result.uses.put(owner + field(field), uses);
        }
        type.constructorAndMethodStream().filter(DeclarationSignature::visible).forEach(method -> {
            Set<String> uses = new HashSet<>();
            if (known) {
                // a constructor's simple name: in a javadoc link, Type#Type(int)
                uses.add(method.isConstructor() ? type.simpleName() : method.name());
                if (method.isConstructor()) uses.add(DeclarationDependencies.construction(type));
                // it is the one abstract method, or implements that of a super-interface, or is one too many
                if (nature.isInterface() && !method.isStatic()) uses.add(DeclarationDependencies.implementation(type));
                // one abstract method more or less, and a lambda can be a sub-interface that it could not be before
                if (nature.isInterface() && !method.isStatic()
                    && (method.isAbstract() || !type.interfacesImplemented().isEmpty())) {
                    uses.add(DeclarationDependencies.LAMBDA);
                }
            }
            result.uses.put(owner + method(method), uses);
        });
        nested(type).forEach(sub -> declarations(sub, result));
    }

    private static void type(TypeInfo type, StringBuilder sb) {
        sb.append(header(type)).append('\n');
        TreeSet<String> members = new TreeSet<>();
        for (FieldInfo field : type.fields()) {
            if (!field.access().isPrivate()) members.add(field(field));
        }
        type.constructorAndMethodStream().filter(DeclarationSignature::visible).forEach(m -> members.add(method(m)));
        members.forEach(m -> sb.append(m).append('\n'));
        nested(type).forEach(sub -> type(sub, sb));
    }

    private static String header(TypeInfo type) {
        StringBuilder sb = new StringBuilder();
        sb.append(sorted(type.typeModifiers())).append(' ').append(type.typeNature()).append(' ')
                .append(type.fullyQualifiedName()).append(typeParameters(type.typeParameters()));
        if (type.parentClass() != null) sb.append(" extends ").append(text(type.parentClass()));
        sb.append(" implements ").append(type.interfacesImplemented().stream().map(DeclarationSignature::text)
                .collect(Collectors.joining(",")));
        if (type.isSealed()) {
            sb.append(" permits ").append(type.permittedWhenSealed().stream().map(TypeInfo::fullyQualifiedName)
                    .sorted().collect(Collectors.joining(",")));
        }
        return sb.toString();
    }

    private static List<TypeInfo> nested(TypeInfo type) {
        return type.subTypes().stream().filter(sub -> !sub.access().isPrivate())
                .sorted(Comparator.comparing(TypeInfo::fullyQualifiedName)).toList();
    }

    private static boolean visible(MethodInfo method) {
        return !method.access().isPrivate() && !method.isStaticInitializer() && !method.isInstanceInitializer();
    }

    private static String field(FieldInfo field) {
        StringBuilder sb = new StringBuilder("F ").append(sorted(field.modifiers())).append(' ')
                .append(text(field.type())).append(' ').append(field.name());
        if (field.isFinal() && inlinable(field.type()) && field.initializer() != null
            && !field.initializer().isEmpty()) {
            sb.append(" = ").append(constant(field.initializer()));
        }
        return sb.toString();
    }

    private static String method(MethodInfo method) {
        StringBuilder sb = new StringBuilder("M ").append(sorted(method.methodModifiers())).append(' ')
                .append(typeParameters(method.typeParameters())).append(' ');
        if (!method.isConstructor()) sb.append(text(method.returnType())).append(' ');
        sb.append(method.name()).append('(');
        boolean first = true;
        for (ParameterInfo parameter : method.parameters()) {
            if (!first) sb.append(',');
            first = false;
            sb.append(text(parameter.parameterizedType()));
            if (parameter.isVarArgs()) sb.append("...");
        }
        sb.append(") throws ").append(method.exceptionTypes().stream().map(DeclarationSignature::text).sorted()
                .collect(Collectors.joining(",")));
        return sb.toString();
    }

    /*
     An initializer's text, stable across generations: a string literal prints as its source position
     ("stringConstant@3-39:3-43"), which moves with every line added above it and says nothing of its value. So the
     positions go, and the values of the constants in the expression are listed after it.
     */
    private static String constant(Expression initializer) {
        StringBuilder values = new StringBuilder();
        initializer.visit(e -> {
            if (e instanceof ConstantExpression<?> ce) values.append('|').append(ce.constant());
            return true;
        });
        return POSITION.matcher(initializer.toString()).replaceAll("") + values;
    }

    private static final Pattern POSITION = Pattern.compile("@\\d+-\\d+:\\d+-\\d+");

    private static boolean inlinable(ParameterizedType type) {
        return type.arrays() == 0 && (type.isPrimitiveExcludingVoid()
                                      || type.typeInfo() != null && type.typeInfo().isJavaLangString());
    }

    private static String typeParameters(List<TypeParameter> typeParameters) {
        if (typeParameters.isEmpty()) return "";
        return typeParameters.stream().map(TypeParameter::toStringWithTypeBounds)
                .collect(Collectors.joining(",", "<", ">"));
    }

    /* a file that was dropped leaves a half-made type behind, with members without a type: it differs from any other */
    private static String text(ParameterizedType type) {
        return type == null ? "?" : type.detailedString();
    }

    private static String sorted(java.util.Collection<?> modifiers) {
        return modifiers.stream().map(String::valueOf).sorted().collect(Collectors.joining(" "));
    }
}
