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
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.info.TypeParameter;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.FieldReference;
import io.codelaser.maddi.cst.impl.output.OutputBuilderImpl;
import io.codelaser.maddi.cst.impl.output.SpaceEnum;
import io.codelaser.maddi.cst.impl.output.TextImpl;
import io.codelaser.maddi.cst.print.translate.CstQueries;

/**
 * A typed key, {@code class Key<T extends Attribute> { public final String name; }}, used as {@code Key<?>} and passed
 * so to {@code <T extends Attribute> T get(Key<T> key)}. The wildcard interface without a type parameter
 * ({@link CSharpWildcardInterfaces}) infers no {@code T} there (CS0411), and {@code Key<Attribute>}, the bound, is no
 * supertype of a {@code Key<CodeAttribute>} (CS0029). The class's instances say nothing of {@code T}, so C# can have
 * it covariant: {@code interface IKey<out T> where T : Attribute { string name { get; } }}, which the class implements.
 * {@code Key<?>} is {@code IKey<Attribute>}, and the generic method takes an {@code IKey<T>}, of which C# infers
 * {@code T} as Java does.
 *
 * <p>For a class with one type parameter, bounded by a class or interface of the program (C#'s variance is of
 * reference types only), where the code reaches through the wildcard, and through the parameters of the generic methods
 * it is passed to, only final fields whose type does not mention the type parameter.
 */
final class CSharpCovariantInterfaces {

    private CSharpCovariantInterfaces() {
    }

    /** The classes with such an interface, each with the fields the interface has, and the parameters of its type. */
    record Analysis(Map<TypeInfo, List<FieldInfo>> fields, Set<ParameterInfo> parameters) {
        static final Analysis NONE = new Analysis(Map.of(), Set.of());
    }

    static Analysis analyze(CSharpWildcardInterfaces.Uses uses, Predicate<MethodInfo> overriddenOrErased) {
        Map<TypeInfo, List<FieldInfo>> fields = new HashMap<>();
        Set<ParameterInfo> parameters = new HashSet<>();
        for (TypeInfo t : uses.wildcarded().keySet()) {
            if (!key(t)) continue;
            Set<FieldInfo> read = new HashSet<>();
            Set<ParameterInfo> taking = new HashSet<>();
            boolean ok = true;
            for (Object reached : uses.reached().getOrDefault(t, Set.of())) {
                ok &= switch (reached) {
                    case FieldInfo f -> read.add(f) || true;
                    case MethodInfo m -> "java.lang.Object".equals(m.typeInfo().fullyQualifiedName());
                    case CSharpWildcardInterfaces.PassedAsGeneric passed ->
                            taking(passed, overriddenOrErased, read, taking);
                    // the same call through the wildcard interface's Open_, which this class has none of
                    default -> reached == CSharpOpeners.OPENED;
                };
            }
            if (!ok || taking.isEmpty() || !read.stream().allMatch(f -> readable(t, f))) continue;
            fields.put(t, read.stream().sorted(Comparator.comparing(FieldInfo::name)).toList());
            parameters.addAll(taking);
        }
        return new Analysis(Map.copyOf(fields), Set.copyOf(parameters));
    }

    private static boolean key(TypeInfo t) {
        if (t.isInterface() || !t.typeNature().isClass() || t.isAnonymous() || t.enclosingMethod() != null
            || !CSharpNames.translated(t) || t.typeParameters().size() != 1) {
            return false;
        }
        TypeParameter tp = t.typeParameters().getFirst();
        return tp.typeBounds().stream().noneMatch(b -> CstQueries.mentionsTypeParameter(b))
               && tp.typeBounds().stream().anyMatch(b -> b.typeInfo() != null && CSharpNames.translated(b.typeInfo())
                                                         && !b.typeInfo().typeNature().isEnum());
    }

    private static boolean readable(TypeInfo t, FieldInfo f) {
        return f.owner().equals(t) && f.isFinal() && !f.isStatic() && !f.access().isPrivate()
               && !CstQueries.mentionsAny(f.type(), t.typeParameters());
    }

    /** The parameters of the generic method that take the wildcard: {@code Key<T>} of its own {@code T}, only read from. */
    private static boolean taking(CSharpWildcardInterfaces.PassedAsGeneric passed, Predicate<MethodInfo> overriddenOrErased,
                                  Set<FieldInfo> read, Set<ParameterInfo> taking) {
        MethodInfo callee = passed.callee();
        if (!CSharpNames.translated(callee.typeInfo()) || callee.isConstructor() || callee.methodBody() == null
            || callee.isAbstract() || overriddenOrErased.test(callee)
            || callee.overrides().stream().anyMatch(o -> o != callee)) {
            return false;
        }
        for (ParameterInfo p : callee.parameters()) {
            if (!p.parameterizedType().equals(passed.formal())) continue;
            ParameterizedType a = passed.formal().parameters().getFirst();
            if (p.isVarArgs() || !a.isTypeParameter() || a.arrays() != 0 || !a.typeParameter().isMethodTypeParameter()
                || !onlyRead(callee, p, read)) {
                return false;
            }
            taking.add(p);
        }
        return true;
    }

    private static boolean onlyRead(MethodInfo callee, ParameterInfo p, Set<FieldInfo> read) {
        int[] uses = {0};
        int[] scopes = {0};
        callee.methodBody().visit((Element e) -> {
            if (e instanceof VariableExpression ve) {
                if (ve.variable().equals(p)) uses[0]++;
                if (ve.variable() instanceof FieldReference fr && fr.scope() != null
                    && CstQueries.unwrap(fr.scope()) instanceof VariableExpression scope && scope.variable().equals(p)) {
                    scopes[0]++;
                    read.add(fr.fieldInfo());
                }
            }
            return true;
        });
        // whether or not the visitor goes into a field's scope, no other use is left
        return uses[0] == 0 || uses[0] == scopes[0];
    }

    static boolean has(TypeInfo t) {
        return t != null && CSharpContext.program().covariant().fields().containsKey(t);
    }

    /** {@code Key<?>}, which prints as the covariant interface. */
    static boolean isUse(ParameterizedType pt) {
        return has(pt.typeInfo()) && pt.parameters().size() == 1 && pt.parameters().getFirst().wildcard() != null
               && pt.parameters().getFirst().wildcard().isUnbound();
    }

    /** A generic method's parameter {@code Key<T>} that takes a {@code Key<?>}: {@code IKey<T>}. */
    static boolean isParameter(ParameterInfo p) {
        return CSharpContext.program().covariant().parameters().contains(p);
    }

    /** {@code IKey<Attribute>} for a {@link #isUse use}, {@code IKey<T>} for a {@link #isParameter parameter's type}. */
    static String type(ParameterizedType pt, Qualification q) {
        TypeInfo t = pt.typeInfo();
        String argument = isUse(pt) ? CSharpTypeName.rawArgument(t.typeParameters().getFirst(), q)
                : CSharpTypeName.argument(pt.parameters().getFirst(), q);
        return CSharpWildcardInterfaces.qualifiedInterface(CSharpTypeName.name(t, q)) + "<" + argument + ">";
    }

    /** The interface as the class names it, {@code IKey<T>}. */
    static String selfReference(TypeInfo t) {
        return CSharpWildcardInterfaces.name(t) + CSharpNames.typeParameters(t.typeParameters());
    }

    static OutputBuilder declaration(TypeInfo t, String access, Qualification q) {
        StringBuilder header = new StringBuilder(access == null ? "" : access + " ").append("interface ")
                .append(CSharpWildcardInterfaces.name(t)).append("<out ")
                .append(CSharpNames.typeParameter(t.typeParameters().getFirst())).append(">");
        CSharpTypeName.constraints(t.typeParameters(), q).forEach(c -> header.append(' ').append(c));
        List<OutputBuilder> members = new ArrayList<>();
        for (FieldInfo f : CSharpContext.program().covariant().fields().get(t)) {
            members.add(line(fieldType(f, q) + " " + CSharpNames.field(f) + " { get; }"));
        }
        return line(header.toString()).add(SpaceEnum.ONE).add(CSharpStatementPrinter.braces(members));
    }

    /** The class's implementation of the interface: {@code string IKey<T>.name => name;}. */
    static List<OutputBuilder> bridges(TypeInfo t, Qualification q) {
        return CSharpContext.program().covariant().fields().get(t).stream()
                .map(f -> line(fieldType(f, q) + " " + selfReference(t) + "." + CSharpNames.field(f) + " => "
                               + CSharpNames.field(f) + ";")).toList();
    }

    private static CSharpType fieldType(FieldInfo f, Qualification q) {
        return CSharpTypeName.declared(f.type(), false, CSharpContext.program().facts().nullable(f), q);
    }

    private static OutputBuilder line(String text) {
        return new OutputBuilderImpl().add(new TextImpl(text));
    }
}
