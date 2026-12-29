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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.element.RecordPattern;
import io.codelaser.maddi.cst.api.expression.ConstructorCall;
import io.codelaser.maddi.cst.api.expression.Lambda;
import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.info.TypeParameter;
import io.codelaser.maddi.cst.api.statement.LocalVariableCreation;
import io.codelaser.maddi.cst.api.statement.TryStatement;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.FieldReference;
import io.codelaser.maddi.cst.api.variable.LocalVariable;
import io.codelaser.maddi.cst.api.variable.This;
import io.codelaser.maddi.cst.print.translate.CstQueries;
import io.codelaser.maddi.cst.print.translate.CstSupertypes;

/**
 * C# has no anonymous classes. One that does not become a lambda (see {@link #lambdaLike}) is hoisted:
 * printed as a private sealed nested class of the type whose code creates it, named after what it extends
 * ({@code GraphImpl}). What it captures becomes its constructor's arguments and its fields: the local variables and
 * parameters it uses, and the enclosing instance, {@code outer}, when it uses an instance member of it. Its
 * superclass's constructor arguments come first. A generic method's type parameters become the class's.
 */
final class CSharpAnonymous {

    private CSharpAnonymous() {
    }

    /** A captured local variable or parameter: its Java name and type. */
    record Capture(String name, ParameterizedType type) {
    }

    /**
     * @param name           the C# name
     * @param superArguments the types of the superclass constructor's arguments
     * @param superConstructor the superclass constructor, when it is known ({@link #superConstructor})
     * @param captures       the locals and parameters, in the order of their first use
     * @param outer          the enclosing instance is used
     * @param typeParameters the enclosing generic method's
     */
    record Hoisted(TypeInfo type, String name, List<ParameterizedType> superArguments, MethodInfo superConstructor,
                   List<Capture> captures, boolean outer, List<TypeParameter> typeParameters) {
        /** The constructor's i-th super-argument's type is the superclass's type argument: printed as one. */
        boolean typeArgument(int i) {
            return superConstructor != null && superConstructor.parameters().get(i).parameterizedType().isTypeParameter();
        }
    }

    /** The anonymous classes created by the code of {@code owner} (not of its nested types) that are hoisted into it. */
    static List<Hoisted> in(TypeInfo owner) {
        List<ConstructorCall> calls = new ArrayList<>();
        List<Element> code = CstQueries.code(owner);
        for (Element element : code) {
            element.visit((Element e) -> {
                if (e instanceof ConstructorCall cc && cc.anonymousClass() != null && !CSharpLambdas.asLambda(cc)
                    && CSharpCreations.typeLiteral(cc.anonymousClass()) == null && plain(cc) == null) {
                    calls.add(cc);
                }
                return true;
            });
        }
        Set<String> taken = new HashSet<>();
        owner.subTypes().forEach(st -> taken.add(CSharpNames.type(st)));
        List<Hoisted> hoisted = new ArrayList<>();
        for (ConstructorCall cc : calls) {
            TypeInfo anonymous = cc.anonymousClass();
            if (hoisted.stream().anyMatch(h -> h.type().equals(anonymous))) continue;
            // an enum constant's body: see CSharpTypePrinter's enum classes
            if (anonymous.parentClass() != null && anonymous.parentClass().typeInfo() != null
                && anonymous.parentClass().typeInfo().typeNature().isEnum()) {
                continue;
            }
            ParameterizedType base = anonymous.interfacesImplemented().isEmpty() ? anonymous.parentClass()
                    : anonymous.interfacesImplemented().getFirst();
            String baseName = base == null || base.typeInfo() == null ? "Anonymous" : base.typeInfo().simpleName();
            String name = baseName + "Impl";
            for (int i = 2; !taken.add(name); i++) name = baseName + "Impl" + i;
            List<ParameterizedType> superArguments = anonymous.interfacesImplemented().isEmpty()
                    ? superParameters(cc, anonymous) : List.of();
            Map<String, Capture> captures = new LinkedHashMap<>();
            boolean outer = captures(anonymous, captures);
            MethodInfo enclosingMethod = anonymous.enclosingMethod();
            List<TypeParameter> typeParameters = enclosingMethod == null ? List.of() : enclosingMethod.typeParameters();
            hoisted.add(new Hoisted(anonymous, name, superArguments,
                    anonymous.interfacesImplemented().isEmpty() ? superConstructor(cc) : null, List.copyOf(captures.values()),
                    outer && !(enclosingMethod != null && enclosingMethod.isStatic()), typeParameters));
        }
        return hoisted;
    }

    /**
     * The types of the superclass constructor's parameters, as the anonymous class extends it ({@code T} of
     * {@code Holder(T value)} is {@code String} in {@code new Holder<String>(null) {…}}), so that the hoisted class's
     * {@code base(p0)} passes what the call converted; the arguments' own types for a variable arity constructor.
     */
    private static List<ParameterizedType> superParameters(ConstructorCall cc, TypeInfo anonymous) {
        MethodInfo constructor = superConstructor(cc);
        if (constructor == null) return cc.parameterExpressions().stream().map(x -> x.parameterizedType()).toList();
        Map<TypeParameter, ParameterizedType> arguments = CstSupertypes.typeArguments(anonymous.parentClass());
        return constructor.parameters().stream()
                .map(p -> CstSupertypes.substituteDroppingWildcards(p.parameterizedType(), arguments)).toList();
    }

    /**
     * The superclass constructor an anonymous class's creation calls, when it is not of variable arity: the one the
     * front end resolved (maddi#194); from a front end that does not say, the only one of its arity, null when there is
     * none such, or several.
     */
    static MethodInfo superConstructor(ConstructorCall cc) {
        if (cc.isAnonymousCreation() && cc.constructor() != null) {
            return cc.constructor().isVarargs() ? null : cc.constructor();
        }
        ParameterizedType parent = cc.anonymousClass() == null ? null : cc.anonymousClass().parentClass();
        if (parent == null || parent.typeInfo() == null) return null;
        List<MethodInfo> candidates = parent.typeInfo().constructors().stream()
                .filter(c -> c.parameters().size() == cc.parameterExpressions().size()).toList();
        return candidates.size() == 1 && !candidates.getFirst().isVarargs() ? candidates.getFirst() : null;
    }

    /**
     * {@code new ClassLoader(null) { }}: an anonymous class without members of a library's class, created only to
     * reach a protected constructor; where the library's mapping has a rule for that constructor, it is the creation,
     * and C# needs no class. Null for any other.
     */
    static LibraryMapping.Rule plain(ConstructorCall cc) {
        TypeInfo anonymous = cc.anonymousClass();
        if (anonymous == null || !anonymous.interfacesImplemented().isEmpty() || !anonymous.fields().isEmpty()
            || !anonymous.methods().isEmpty() || !anonymous.subTypes().isEmpty()) {
            return null;
        }
        MethodInfo constructor = superConstructor(cc);
        return constructor == null || CSharpNames.translated(constructor.typeInfo())
               || "java.lang.Object".equals(constructor.typeInfo().fullyQualifiedName()) ? null
                : CSharpContext.libraries().constructor(constructor);
    }

    /** Collects the captured locals and parameters; true when the enclosing instance is used. */
    private static boolean captures(TypeInfo anonymous, Map<String, Capture> captures) {
        boolean[] outer = {false};
        // the names an anonymous class nested in this one declares or takes from this one's code, not from outside
        Set<String> declaredHere = new HashSet<>();
        List<TypeInfo> nested = new ArrayList<>();
        // a local of the anonymous class's code is in scope in the method, initializer or field that declares it
        // only: one of the same name elsewhere is a capture
        for (Element element : CstQueries.codeWithSubTypes(anonymous)) {
            Set<String> inside = new HashSet<>();
            Set<String> insideParameters = new HashSet<>();
            element.visit((Element e) -> {
                if (e instanceof LocalVariableCreation lvc) {
                    lvc.localVariableStream().map(LocalVariable::simpleName).forEach(inside::add);
                } else if (e instanceof Lambda lambda) {
                    lambda.parameters().forEach(p -> insideParameters.add(p.name()));
                } else if (e instanceof RecordPattern rp && rp.localVariable() != null) {
                    inside.add(rp.localVariable().simpleName());
                } else if (e instanceof TryStatement.CatchClause cc && cc.catchVariable() != null) {
                    // catch (Exception e): the clause's own (iText io's BufferCleaner, CS0103 of a captured e)
                    inside.add(cc.catchVariable().simpleName());
                }
                return true;
            });
            element.visit((Element e) -> {
                if (e instanceof VariableExpression ve) {
                    switch (ve.variable()) {
                        case LocalVariable lv when !inside.contains(lv.simpleName()) ->
                                captures.putIfAbsent(lv.simpleName(), new Capture(lv.simpleName(), lv.parameterizedType()));
                        case ParameterInfo pi when pi.methodInfo() != null && !CstQueries.within(pi.methodInfo().typeInfo(), anonymous)
                                                   && !insideParameters.contains(pi.name()) ->
                                captures.putIfAbsent(pi.name(), new Capture(pi.name(), pi.parameterizedType()));
                        case FieldReference fr when !fr.fieldInfo().isStatic() && CSharpNames.foreign(fr.fieldInfo().owner(), anonymous)
                                                    && CstQueries.onThis(fr) -> outer[0] = true;
                        case This t when t.explicitlyWriteType() != null && !CstQueries.within(t.explicitlyWriteType(), anonymous) ->
                                outer[0] = true;
                        default -> {
                        }
                    }
                } else if (e instanceof MethodCall mc && !mc.methodInfo().isStatic() && mc.objectIsImplicit()
                           && CSharpNames.foreign(mc.methodInfo().typeInfo(), anonymous)) {
                    outer[0] = true;
                } else if (e instanceof ConstructorCall cc && cc.anonymousClass() != null && cc.anonymousClass() != anonymous) {
                    nested.add(cc.anonymousClass());
                }
                return true;
            });
            declaredHere.addAll(inside);
            declaredHere.addAll(insideParameters);
        }
        // an anonymous Iterator in an anonymous Iterable's iterator() (iText sign's SignUtils.getCertificates): what it
        // captures from outside, the outer one captures too, to pass it on (CS0103 before)
        anonymous.methods().forEach(m -> m.parameters().forEach(p -> declaredHere.add(p.name())));
        for (TypeInfo inner : nested) {
            Map<String, Capture> innerCaptures = new LinkedHashMap<>();
            // its own use of an enclosing instance may be of this anonymous class's: not propagated
            captures(inner, innerCaptures);
            innerCaptures.forEach((name, capture) -> {
                if (!declaredHere.contains(name)) captures.putIfAbsent(name, capture);
            });
        }
        return outer[0];
    }

    /**
     * An anonymous class of one interface that only implements its one method, without fields and without using
     * itself: printed as a lambda.
     */
    static boolean lambdaLike(TypeInfo anonymous) {
        if (anonymous.interfacesImplemented().size() != 1) return false;
        List<MethodInfo> methods = anonymous.methods().stream().filter(m -> !m.isSynthetic()).toList();
        if (methods.size() != 1 || anonymous.fields().stream().anyMatch(f -> !f.isSynthetic())
            || anonymous.subTypes().stream().anyMatch(st -> !st.isSynthetic()) || methods.getFirst().methodBody() == null) {
            return false;
        }
        boolean[] usesThis = {false};
        methods.getFirst().methodBody().visit((Element e) -> {
            if (e instanceof VariableExpression ve && ve.variable() instanceof This t && t.typeInfo().equals(anonymous)) {
                usesThis[0] = true;
            }
            return !usesThis[0];
        });
        return !usesThis[0];
    }
}
