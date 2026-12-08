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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.codelaser.maddi.cst.api.expression.AnnotationExpression;
import io.codelaser.maddi.cst.api.expression.ArrayInitializer;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.FieldReference;
import io.codelaser.maddi.cst.impl.output.OutputBuilderImpl;
import io.codelaser.maddi.cst.impl.output.SpaceEnum;
import io.codelaser.maddi.cst.impl.output.SymbolEnum;
import io.codelaser.maddi.cst.impl.output.TextImpl;
import io.codelaser.maddi.cst.print.translate.CstQueries;

/**
 * Java's annotations as C#'s attributes. An annotation type of the program is a sealed attribute class,
 * {@code ToolAttribute}: its elements are properties with their defaults, a {@code value} element also the
 * constructor's parameter, and {@code @Target} is {@code [AttributeUsage]}. Reading an element, {@code tool.name()},
 * is reading the property, {@code tool.Name}. A use of one, {@code @Tool(name = "x")}, is {@code [Tool(Name = "x")]};
 * {@code @Deprecated} is {@code [Obsolete]}. Other JDK annotations ({@code @Override}, {@code @FunctionalInterface})
 * have no C# counterpart. Those of other libraries are what their mapping makes of them
 * ({@link LibraryMapping#annotation}), and dropped without one.
 */
final class CSharpAttributes {

    private CSharpAttributes() {
    }

    /** An annotation type of the program: printed as an attribute class. */
    static boolean isAttribute(TypeInfo typeInfo) {
        return typeInfo.typeNature().isAnnotation() && CSharpNames.translated(typeInfo);
    }

    /** {@code tool.name()}: reading the property. */
    static boolean isElement(MethodInfo method) {
        return isAttribute(method.typeInfo()) && !method.isStatic() && method.parameters().isEmpty();
    }

    static String property(MethodInfo element) {
        return CSharpNames.pascal(element.name());
    }

    private static final Map<String, String> TARGETS = Map.of(
            "TYPE", "AttributeTargets.Class | AttributeTargets.Interface | AttributeTargets.Struct | AttributeTargets.Enum",
            "METHOD", "AttributeTargets.Method",
            "FIELD", "AttributeTargets.Field | AttributeTargets.Property",
            "PARAMETER", "AttributeTargets.Parameter",
            "CONSTRUCTOR", "AttributeTargets.Constructor",
            "ANNOTATION_TYPE", "AttributeTargets.Class",
            "TYPE_USE", "AttributeTargets.All");

    /** The attribute class of an annotation type, with its nested types, printed. */
    static OutputBuilder declaration(TypeInfo annotation, String access, Qualification q, List<OutputBuilder> nested) {
        CSharpContext.using("System");
        String name = CSharpNames.type(annotation);
        List<OutputBuilder> members = new ArrayList<>();
        MethodInfo valueElement = null;
        for (MethodInfo element : annotation.methods()) {
            if (element.isSynthetic() || element.isStatic()) continue;
            if ("value".equals(element.name())) valueElement = element;
            OutputBuilder b = new OutputBuilderImpl().add(new TextImpl("public " + CSharpTypeName.of(element.returnType(), q)
                                                                        + " " + property(element) + " { get; set; }"));
            Expression defaultValue = defaultValue(element);
            ParameterizedType type = element.returnType();
            if (defaultValue != null) {
                b.add(SymbolEnum.assignment("=")).add(value(defaultValue, type, q)).add(SymbolEnum.SEMICOLON);
            } else if (CSharpContext.program().facts().nullabilityAnalysed()
                       && (type.arrays() > 0 || type.isJavaLangString() || type.typeInfo() != null
                                                && "java.lang.Class".equals(type.typeInfo().fullyQualifiedName()))) {
                // a required element: Java's annotation always has it, C#'s attribute when its user sets it (CS8618)
                b.add(new TextImpl(" = null!;"));
            }
            members.add(b);
        }
        for (FieldInfo constant : annotation.fields()) {
            if (constant.isSynthetic()) continue;
            members.add(new CSharpFieldPrinter(constant, true).print(q, false));
        }
        List<OutputBuilder> constructors = new ArrayList<>();
        constructors.add(new OutputBuilderImpl().add(new TextImpl("public " + name + "()")).add(SpaceEnum.ONE)
                .add(SymbolEnum.LEFT_BRACE).add(SymbolEnum.RIGHT_BRACE));
        if (valueElement != null) {
            ParameterizedType type = valueElement.returnType();
            constructors.add(new OutputBuilderImpl().add(new TextImpl("public " + name + "("
                    + (type.arrays() > 0 ? "params " : "") + CSharpTypeName.of(type, q) + " value)"))
                    .add(SpaceEnum.ONE).add(new TextImpl("{ Value = value; }")));
        }
        constructors.addAll(members);
        constructors.addAll(nested);
        OutputBuilder out = new OutputBuilderImpl();
        String usage = usage(annotation);
        if (usage != null) out.add(new TextImpl("[AttributeUsage(" + usage + ")]")).add(SpaceEnum.NEWLINE);
        out.add(new TextImpl((access == null ? "" : access + " ") + "sealed class " + name + " : Attribute"))
                .add(SpaceEnum.ONE).add(CSharpStatementPrinter.braces(constructors));
        return out;
    }

    /** An element's default: the single return statement of its body, as the CST keeps it. */
    private static Expression defaultValue(MethodInfo element) {
        if (element.methodBody() == null) return null;
        return CstQueries.returnedValue(CstQueries.own(element.methodBody().statements()));
    }

    /**
     * A use of {@code ae} may be on a property: a library's annotation (its mapping has it on a field), and a program
     * attribute whose usage has properties ({@code @Target} FIELD or none). Another goes on the property's accessor.
     */
    static boolean onProperty(AnnotationExpression ae) {
        TypeInfo type = ae.typeInfo();
        // a front end's library attribute: where its own AttributeUsage allows it (maddi#239); [MethodImpl] stays on get
        if (!isAttribute(type)) {
            String libraryUsage = CSharpNames.translated(type) ? null : usage(type);
            return libraryUsage == null || libraryUsage.contains("AttributeTargets.Property")
                   || libraryUsage.contains("AttributeTargets.All");
        }
        String usage = usage(type);
        return usage == null || usage.contains("AttributeTargets.Property") || usage.contains("AttributeTargets.All");
    }

    /** The value of the element {@code key} of an annotation use, {@code value} also when unnamed; null without. */
    static Expression element(AnnotationExpression ae, String key) {
        for (AnnotationExpression.KV kv : ae.keyValuePairs()) {
            if (key.equals(kv.key()) || "value".equals(key) && kv.keyIsDefault()) return kv.value();
        }
        return null;
    }

    /** An array element's values, {@code {A.class, B.class}}, or the one value Java lets stand for the array. */
    static List<Expression> elements(AnnotationExpression ae, String key) {
        Expression e = element(ae, key);
        if (e == null) return List.of();
        return e instanceof ArrayInitializer ai ? ai.expressions() : List.of(e);
    }

    /** {@code @Target({METHOD, FIELD})}: the attribute's targets; null without a @Target. */
    private static String usage(TypeInfo annotation) {
        for (AnnotationExpression ae : annotation.annotations()) {
            // a C# attribute's own [AttributeUsage(AttributeTargets.Method | AttributeTargets.Constructor)] (maddi#239)
            if ("System.AttributeUsageAttribute".equals(ae.typeInfo().fullyQualifiedName()) && !ae.keyValuePairs().isEmpty()) {
                Set<String> targets = new LinkedHashSet<>();
                ae.keyValuePairs().getFirst().value().visit(e -> {
                    if (e instanceof VariableExpression ve && ve.variable() instanceof FieldReference fr
                        && "System.AttributeTargets".equals(fr.fieldInfo().owner().fullyQualifiedName())) {
                        targets.add("AttributeTargets." + fr.fieldInfo().name());
                    }
                    return true;
                });
                return targets.isEmpty() ? null : String.join(" | ", targets);
            }
            if (!"java.lang.annotation.Target".equals(ae.typeInfo().fullyQualifiedName())) continue;
            Set<String> targets = new LinkedHashSet<>();
            for (Expression v : elements(ae, "value")) {
                if (v instanceof VariableExpression ve && ve.variable() instanceof FieldReference fr) {
                    String target = TARGETS.get(fr.fieldInfo().name());
                    if (target != null) targets.add(target);
                }
            }
            return targets.isEmpty() ? null : String.join(" | ", targets);
        }
        return null;
    }

    /** A value of an element: an array element given one value is an array of one, as Java allows. */
    private static OutputBuilder value(Expression value, ParameterizedType type, Qualification q) {
        if (type.arrays() > 0 && !(value instanceof ArrayInitializer)) {
            return new OutputBuilderImpl().add(new TextImpl("new " + CSharpTypeName.of(type, q))).add(SpaceEnum.ONE)
                    .add(SymbolEnum.LEFT_BRACE).add(CSharpExpressionPrinter.print(value, q)).add(SymbolEnum.RIGHT_BRACE);
        }
        if (type.arrays() > 0) {
            return new OutputBuilderImpl().add(new TextImpl("new " + CSharpTypeName.of(type, q))).add(SpaceEnum.ONE)
                    .add(CSharpExpressionPrinter.initializer(value, type, q));
        }
        return CSharpExpressionPrinter.print(value, q);
    }

    /** {@code [Tool(Name = "x")] }: the uses of program annotations, and @Deprecated; empty when there are none. */
    static OutputBuilder uses(List<AnnotationExpression> annotations, LibraryMapping.Target target, Qualification q,
                              boolean newline) {
        OutputBuilder out = new OutputBuilderImpl();
        for (AnnotationExpression ae : annotations) {
            OutputBuilder use = use(ae, target, q);
            if (use == null) continue;
            out.add(use).add(newline ? SpaceEnum.NEWLINE : SpaceEnum.ONE);
        }
        return out;
    }

    /*
     The use of an attribute class of C# source, a class deriving from System.Attribute (maddi#239), as it was
     written: its constructor's arguments, then its properties', [HandledBy(typeof(Handler<>), Order = 1)].
     */
    private static OutputBuilder sourceAttribute(AnnotationExpression ae, Qualification q) {
        String name = CSharpTypeName.name(ae.typeInfo(), q);
        if (name.endsWith("Attribute")) name = name.substring(0, name.length() - "Attribute".length());
        // a generic attribute, [ProducesResponseType<ProblemDetails>(400)]
        if (!ae.typeArguments().isEmpty()) {
            name += ae.typeArguments().stream().map(a -> CSharpTypeName.of(a, q))
                    .collect(java.util.stream.Collectors.joining(", ", "<", ">"));
        }
        OutputBuilder b = new OutputBuilderImpl().add(SymbolEnum.LEFT_BRACKET).add(new TextImpl(name));
        if (!ae.keyValuePairs().isEmpty()) {
            b.add(SymbolEnum.LEFT_PARENTHESIS);
            boolean first = true;
            List<AnnotationExpression.KV> ordered = new ArrayList<>(ae.keyValuePairs());
            ordered.sort(Comparator.comparing(kv -> !kv.keyIsDefault())); // stable: the positional ones in order
            for (AnnotationExpression.KV kv : ordered) {
                if (!first) b.add(SymbolEnum.COMMA);
                first = false;
                if (!kv.keyIsDefault()) {
                    b.add(new TextImpl(CSharpNames.pascal(kv.key()))).add(SymbolEnum.assignment("="));
                }
                b.add(CSharpExpressionPrinter.print(kv.value(), q));
            }
            b.add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        return b.add(SymbolEnum.RIGHT_BRACKET);
    }

    /**
     * A library's generic attribute, its mapping's {@code ProducesResponseType(400)}: the use's type arguments after
     * the name, {@code ProducesResponseType<ProblemDetails>(400)} (eShop's Catalog.API); a template naming its own as is.
     */
    private static String withTypeArguments(String attribute, AnnotationExpression ae, Qualification q) {
        if (ae.typeArguments().isEmpty()) return attribute;
        int open = attribute.indexOf('(');
        String name = open < 0 ? attribute : attribute.substring(0, open);
        if (name.contains("<")) return attribute;
        return name + ae.typeArguments().stream().map(a -> CSharpTypeName.of(a, q))
                .collect(java.util.stream.Collectors.joining(", ", "<", ">")) + (open < 0 ? "" : attribute.substring(open));
    }

    private static OutputBuilder use(AnnotationExpression ae, LibraryMapping.Target target, Qualification q) {
        TypeInfo type = ae.typeInfo();
        if ("java.lang.Deprecated".equals(type.fullyQualifiedName())) {
            CSharpContext.using("System");
            return new OutputBuilderImpl().add(new TextImpl("[Obsolete]"));
        }
        if (!CSharpNames.translated(type)) {
            // a library's annotation: what its mapping makes of it, dropped when it has none
            LibraryMapping.AttributeMapping mapped = CSharpContext.libraries().annotation(ae, target,
                    e -> CSharpExpressionPrinter.print(e, q).toString());
            if (mapped == null || mapped.attributes().isEmpty()) return null;
            mapped.namespaces().forEach(CSharpContext::using);
            OutputBuilder b = new OutputBuilderImpl();
            for (int i = 0; i < mapped.attributes().size(); i++) {
                if (i > 0) b.add(SpaceEnum.ONE);
                b.add(SymbolEnum.LEFT_BRACKET).add(new TextImpl(withTypeArguments(mapped.attributes().get(i), ae, q)))
                        .add(SymbolEnum.RIGHT_BRACKET);
            }
            return b;
        }
        if (!type.typeNature().isAnnotation()) return sourceAttribute(ae, q);
        String name = CSharpTypeName.name(type, q);
        if (name.endsWith("Attribute")) name = name.substring(0, name.length() - "Attribute".length());
        OutputBuilder b = new OutputBuilderImpl().add(SymbolEnum.LEFT_BRACKET).add(new TextImpl(name));
        if (!ae.keyValuePairs().isEmpty()) {
            b.add(SymbolEnum.LEFT_PARENTHESIS);
            boolean first = true;
            // positional arguments come before named ones
            List<AnnotationExpression.KV> ordered = new ArrayList<>(ae.keyValuePairs());
            ordered.sort(Comparator.comparing(kv -> !(kv.keyIsDefault() || "value".equals(kv.key()))));
            for (AnnotationExpression.KV kv : ordered) {
                if (!first) b.add(SymbolEnum.COMMA);
                first = false;
                MethodInfo element = type.methods().stream().filter(m -> m.name().equals(kv.key())).findFirst().orElse(null);
                ParameterizedType elementType = element == null ? null : element.returnType();
                boolean positional = kv.keyIsDefault() || "value".equals(kv.key());
                if (positional && elementType != null && elementType.arrays() > 0) {
                    // the params constructor: [Tool("a", "b")]
                    List<Expression> values = kv.value() instanceof ArrayInitializer ai ? ai.expressions() : List.of(kv.value());
                    for (int i = 0; i < values.size(); i++) {
                        if (i > 0) b.add(SymbolEnum.COMMA);
                        b.add(CSharpExpressionPrinter.print(values.get(i), q));
                    }
                    continue;
                }
                if (!positional) {
                    b.add(new TextImpl(CSharpNames.pascal(kv.key()))).add(SymbolEnum.assignment("="));
                }
                b.add(elementType == null ? CSharpExpressionPrinter.print(kv.value(), q) : value(kv.value(), elementType, q));
            }
            b.add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        return b.add(SymbolEnum.RIGHT_BRACKET);
    }
}
