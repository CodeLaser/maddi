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
import java.util.function.BiFunction;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import io.codelaser.maddi.cst.api.expression.ConstructorCall;
import io.codelaser.maddi.cst.api.info.*;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.type.NullableState;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.info.TypeParameter;
import io.codelaser.maddi.cst.impl.info.CompilationUnitPrinterImpl;
import io.codelaser.maddi.cst.impl.output.*;
import io.codelaser.maddi.cst.print.translate.CstQueries;
import io.codelaser.maddi.cst.print.translate.CstSupertypes;

/**
 * Prints a {@link TypeInfo} as a C# type declaration, with the same pluggable-printer seam as the Java
 * {@code TypePrinterImpl}: the method, field and enclosed-type printers come from factories, defaulting to the C#
 * ones.
 * <ul>
 *   <li>a final class is {@code sealed}; a class of static members only, whose one constructor is private and
 *   empty, is a {@code static class};</li>
 *   <li>a nested class never has a {@code static} modifier: C# nested classes have no enclosing instance;</li>
 *   <li>an enum of constants only is a C# {@code enum}; one with fields, methods or constructors is a sealed class
 *   with a {@code static readonly} instance per constant;</li>
 *   <li>a record is a positional {@code sealed record}, its components properties;</li>
 *   <li>superclass and interfaces follow {@code :}, type-parameter bounds are {@code where} constraints.</li>
 * </ul>
 */
public record CSharpTypePrinter(TypeInfo typeInfo, boolean formatter2) implements TypePrinter {

    /** Java's stream classes and the compatibility library's bases of their subclasses, where Java's byte is sbyte. */
    private static final Map<String, String> STREAM_BASES = Map.of(
            "java.io.InputStream", "JavaInputStream",
            "java.io.OutputStream", "JavaOutputStream",
            "java.io.BufferedInputStream", "JavaBufferedInputStream");


    @Override
    public List<TypeModifier> minimalModifiers(TypeInfo typeInfo) {
        return List.of();
    }

    @Override
    public OutputBuilder print(ImportComputer importComputer, Qualification qualification, boolean doTypeDeclaration) {
        CompilationUnitPrinterImpl printer = new CompilationUnitPrinterImpl(typeInfo.compilationUnit(), formatter2);
        return print(printer.computeImportData(importComputer, qualification), doTypeDeclaration);
    }

    @Override
    public OutputBuilder print(CompilationUnitPrinter.ImportData importData, boolean doTypeDeclaration) {
        return print(importData, doTypeDeclaration, CSharpMethodPrinter::new, CSharpFieldPrinter::new,
                CSharpTypePrinter::new);
    }

    @Override
    public OutputBuilder print(CompilationUnitPrinter.ImportData importData, boolean doTypeDeclaration,
                               MethodPrinterFactory methodPrinterFactory, FieldPrinterFactory fieldPrinterFactory,
                               EnclosedTypePrinterFactory enclosedTypePrinterFactory) {
        if (!CSharpContext.printing()) {
            return CSharpContext.scoped(CSharpProgram.NONE, () -> print(importData, doTypeDeclaration,
                    methodPrinterFactory, fieldPrinterFactory, enclosedTypePrinterFactory));
        }
        CSharpContext.pushType(typeInfo);
        try {
            if (CSharpAttributes.isAttribute(typeInfo)) {
                // an annotation's nested types, PlanningVariable.NullComparator, the default of an element
                List<OutputBuilder> nested = typeInfo.subTypes().stream()
                        .filter(st -> !st.isSynthetic() && !CSharpNames.hoisted(st))
                        .map(st -> enclosedTypePrinterFactory.create(st, formatter2).print(importData, true)).toList();
                return CSharpAttributes.declaration(typeInfo, typeAccess(), importData.insideType(), nested);
            }
            if (typeInfo.typeNature().isAnnotation()) {
                CSharpContext.message(CSharpPrintCode.ANNOTATION_TYPE, typeInfo, typeInfo.simpleName());
                return new OutputBuilderImpl();
            }
            if (typeInfo.typeNature().isEnum() && CSharpNames.simpleEnum(typeInfo)) return simpleEnum(importData.insideType());
            if (CSharpContext.program().delegate(typeInfo)) return delegate(importData.insideType());
            OutputBuilder type = printType(importData, doTypeDeclaration, methodPrinterFactory, fieldPrinterFactory,
                    enclosedTypePrinterFactory);
            if (doTypeDeclaration && CSharpNames.hasCompanion(typeInfo) && !companionInWildcardInterface()) {
                type.add(SpaceEnum.NEWLINE).add(companion(importData.insideType(), methodPrinterFactory,
                        fieldPrinterFactory));
            }
            // its lambda and erasure adapters beside it: a variant interface may declare no nested class (CS8427)
            // (outside it, which names its nested types from the primary type, as a header does)
            if (doTypeDeclaration && CSharpNames.lambdaAdapter(typeInfo)) {
                type.add(SpaceEnum.NEWLINE).add(CSharpTypeName.inHeader(typeInfo, () -> lambdaAdapter(importData.insideType())));
            }
            OutputBuilder erasure = doTypeDeclaration
                    ? CSharpTypeName.inHeader(typeInfo, () -> CSharpErasures.adapter(typeInfo, typeAccess(), importData.insideType()))
                    : null;
            if (erasure != null) type.add(SpaceEnum.NEWLINE).add(erasure);
            // the openers of its creations from a wildcard (CSharpOpeners), beside it as the adapters are
            if (doTypeDeclaration) {
                for (OutputBuilder opener : CSharpTypeName.inHeader(typeInfo,
                        () -> CSharpOpeners.classDeclarations(typeInfo, importData.insideType()))) {
                    type.add(SpaceEnum.NEWLINE).add(opener);
                }
            }
            return type;
        } finally {
            CSharpContext.popType();
        }
    }

    private boolean csharpRecord() {
        var source = typeInfo.source();
        return source != null && source.detailedSources() != null
               && source.detailedSources().detail(io.codelaser.maddi.cst.api.element.DetailedSources.RECORD) != null;
    }

    /** What the printing of the type asks more than once: its kind as C# has it, and with what its members are printed. */
    private record Body(TypeInfo type, CompilationUnitPrinter.ImportData importData, Qualification q,
                        MethodPrinterFactory methodPrinter, FieldPrinterFactory fieldPrinter,
                        EnclosedTypePrinterFactory enclosedTypePrinter,
                        /* the anonymous classes hoisted out of its code */
                        List<CSharpAnonymous.Hoisted> anonymous,
                        /* the type itself as a hoisted anonymous class; null when it is none */
                        CSharpAnonymous.Hoisted self,
                        boolean staticClass, List<FieldInfo> components,
                        /* a positional record has no constructor body: one with a canonical or compact constructor
                           declares its properties and that constructor; null for a positional one */
                        MethodInfo canonical,
                        /* what a library gives the type beyond its annotations: JAXB's binding */
                        LibraryMapping.Additions additions) {
        boolean record() {
            return type.typeNature().isRecord();
        }

        boolean enumClass() {
            return type.typeNature().isEnum();
        }

        /** An inner class that has its enclosing instance ({@link CSharpInner}). */
        boolean outer() {
            return CSharpInner.withOuter(type);
        }

        /** Its fields are initialized in its constructors. */
        boolean inConstructor() {
            return self == null && CSharpInner.initializedInConstructor(type);
        }
    }

    /** One kind of members of a type, printed for the types that have it. */
    private record Part(Predicate<Body> when, BiFunction<CSharpTypePrinter, Body, List<OutputBuilder>> members) {
        static Part of(BiFunction<CSharpTypePrinter, Body, List<OutputBuilder>> members) {
            return new Part(b -> true, members);
        }

        static Part of(Predicate<Body> when, BiFunction<CSharpTypePrinter, Body, List<OutputBuilder>> members) {
            return new Part(when, members);
        }
    }

    private static final Predicate<Body> CLASS = b -> !b.type.isInterface();

    /** The members of a type, in the order in which they are printed. */
    private static final List<Part> MEMBERS = List.of(
            Part.of(Body::enumClass, (p, b) -> p.enumInstances(b.q)),
            Part.of(b -> b.self != null, (p, b) -> p.hoistedMembers(b.self, b.q)),
            Part.of(Body::outer, CSharpTypePrinter::outerField),
            Part.of(b -> b.canonical != null, CSharpTypePrinter::componentProperties),
            Part.of(CSharpTypePrinter::fields),
            Part.of(CSharpTypePrinter::declaredProperties),
            Part.of(CSharpTypePrinter::addedMembers),
            Part.of(CSharpTypePrinter::constructors),
            Part.of(Body::inConstructor, CSharpTypePrinter::initializingConstructor),
            Part.of(CSharpTypePrinter::methods),
            Part.of(CSharpTypePrinter::nestedTypes),
            Part.of(b -> CSharpNames.librarySingleAbstractMethod(b.type) != null,
                    (p, b) -> List.of(p.librarySingleAbstractMethod(b.q))),
            Part.of((p, b) -> p.enumerable(b.q)),
            Part.of((p, b) -> p.enumerator(b.q)),
            Part.of(Body::record, (p, b) -> p.accessorImplementations(b.components, b.q)),
            Part.of(Body::record, (p, b) -> p.recordEquality(b.components)),
            Part.of(Body::record, (p, b) -> p.recordHashCode(b.components)),
            Part.of(Body::record, (p, b) -> p.recordToString(b.components)),
            Part.of(CLASS, (p, b) -> p.covariantImplementations(b.q)),
            Part.of(CLASS, (p, b) -> p.comparableBridge(b.q)),
            Part.of(CLASS, (p, b) -> p.entryConversion(b.q)),
            Part.of(CLASS.and(b -> b.type.isAbstract()), (p, b) -> p.abstractRedeclarations(b.q)),
            Part.of(b -> CSharpWildcardInterfaces.has(b.type), (p, b) -> CSharpWildcardInterfaces.bridges(b.type, b.q)),
            Part.of(b -> CSharpCovariantInterfaces.has(b.type), (p, b) -> CSharpCovariantInterfaces.bridges(b.type, b.q)),
            Part.of(CSharpTypePrinter::superDefaults),
            Part.of((p, b) -> CSharpErasures.members(b.type, b.q)),
            Part.of((p, b) -> CSharpCallOpeners.classDeclarations(b.type, b.q)),
            Part.of(CSharpTypePrinter::hoistedTypes));

    private OutputBuilder printType(CompilationUnitPrinter.ImportData importData, boolean doTypeDeclaration,
                                    MethodPrinterFactory methodPrinterFactory, FieldPrinterFactory fieldPrinterFactory,
                                    EnclosedTypePrinterFactory enclosedTypePrinterFactory) {
        Body body = body(importData, methodPrinterFactory, fieldPrinterFactory, enclosedTypePrinterFactory);
        OutputBuilder out = doTypeDeclaration ? header(body) : new OutputBuilderImpl();
        List<OutputBuilder> members = new ArrayList<>();
        for (Part part : MEMBERS) {
            if (part.when.test(body)) part.members.apply(this, body).stream().filter(m -> !m.isEmpty()).forEach(members::add);
        }
        if (body.record() && members.isEmpty() && doTypeDeclaration) return out.add(SymbolEnum.SEMICOLON);
        out.add(SpaceEnum.ONE).add(CSharpStatementPrinter.braces(members));
        if (doTypeDeclaration) interfacesBeside(body).forEach(i -> out.add(SpaceEnum.NEWLINE).add(i));
        return out;
    }

    private Body body(CompilationUnitPrinter.ImportData importData, MethodPrinterFactory methodPrinterFactory,
                      FieldPrinterFactory fieldPrinterFactory, EnclosedTypePrinterFactory enclosedTypePrinterFactory) {
        Qualification q = importData.insideType();
        List<CSharpAnonymous.Hoisted> anonymous = CSharpAnonymous.in(typeInfo);
        anonymous.forEach(CSharpContext::hoisted);
        CSharpAnonymous.Hoisted self = typeInfo.isAnonymous() ? CSharpContext.hoisted(typeInfo) : null;
        boolean record = typeInfo.typeNature().isRecord();
        boolean enumClass = typeInfo.typeNature().isEnum();
        List<FieldInfo> components = record
                ? typeInfo.fields().stream().filter(f -> !f.isStatic() && !f.isSynthetic()).toList() : List.of();
        if (enumClass) CSharpContext.message(CSharpPrintCode.ENUM_AS_CLASS, typeInfo, typeInfo.simpleName());
        TypeInfo enclosing = CstQueries.enclosing(typeInfo);
        if (enclosing != null && !enclosing.typeParameters().isEmpty() && !CSharpNames.hoisted(typeInfo)) {
            CSharpContext.message(CSharpPrintCode.NESTED_IN_GENERIC, typeInfo, typeInfo.fullyQualifiedName());
        }
        LibraryMapping.Additions additions = self == null && !enumClass && !typeInfo.isInterface()
                ? CSharpContext.libraries().additions(typeInfo, q) : null;
        if (additions == null) additions = LibraryMapping.Additions.NONE;
        additions.namespaces().forEach(CSharpContext::using);
        return new Body(typeInfo, importData, q, methodPrinterFactory, fieldPrinterFactory, enclosedTypePrinterFactory,
                anonymous, self, staticClass(), components, record ? canonicalConstructor(components) : null, additions);
    }

    // ---------------------------------------------------------------- the header

    /** The attributes, the modifiers, the name with its type parameters, a positional record's components, the bases. */
    private OutputBuilder header(Body b) {
        Qualification q = b.q;
        OutputBuilder out = new OutputBuilderImpl();
        out.add(CSharpAttributes.uses(typeInfo.annotations(), LibraryMapping.Target.TYPE, q, true));
        b.additions.attributes().forEach(attribute -> attribute(out, attribute));
        // an inline array (maddi#239): its element count, unless an attribute of its own says it
        if (typeInfo.inlineArrayLength() > 0 && typeInfo.annotations().stream()
                .noneMatch(a -> a.typeInfo() != null && a.typeInfo().simpleName().startsWith("InlineArray"))) {
            attribute(out, "System.Runtime.CompilerServices.InlineArray(" + typeInfo.inlineArrayLength() + ")");
        }
        // a C# record as written (DetailedSources.RECORD, maddi#239): its value equality is the compiler's
        boolean written = csharpRecord();
        boolean struct = CSharpContext.program().struct(typeInfo);
        String keyword = typeInfo.isInterface() ? "interface" : struct ? (b.record() || written ? "record struct" : "struct")
                : b.record() || written ? "record" : "class";
        List<TypeParameter> declaredTypeParameters = b.self != null ? b.self.typeParameters() : typeInfo.typeParameters();
        String typeParameters = typeInfo.isInterface() && b.self == null
                ? CSharpNames.declaredTypeParameters(declaredTypeParameters)
                : CSharpNames.typeParameters(declaredTypeParameters);
        out.add(new TextImpl(modifiers(b, struct) + keyword)).add(SpaceEnum.ONE)
                .add(new TextImpl(CSharpNames.type(typeInfo) + typeParameters));
        if (b.record() && b.canonical == null) out.add(positionalComponents(b));
        List<String> supers = bases(b, written);
        if (!supers.isEmpty()) {
            out.add(SymbolEnum.COLON).add(new TextImpl(String.join(", ", supers)));
        }
        for (String constraint : CSharpTypeName.constraints(declaredTypeParameters, q)) {
            out.add(SpaceEnum.ONE).add(new TextImpl(constraint));
        }
        return out;
    }

    /** {@code [text]} on a line of its own. */
    private static void attribute(OutputBuilder out, String text) {
        out.add(SymbolEnum.LEFT_BRACKET).add(new TextImpl(text)).add(SymbolEnum.RIGHT_BRACKET).add(SpaceEnum.NEWLINE);
    }

    /** {@code public sealed }: the access and the modifiers, each with its space. */
    private String modifiers(Body b, boolean struct) {
        CSharpProgram program = CSharpContext.program();
        StringBuilder modifiers = new StringBuilder();
        String access = typeAccess();
        if (access != null) modifiers.append(access).append(' ');
        // pointers in its members (maddi#239): the unsafe context C# requires
        if (CSharpUnsafe.unsafe(typeInfo)) modifiers.append("unsafe ");
        if (struct) {
            if (program.readOnlyStruct(typeInfo)) modifiers.append("readonly ");
            // a stack-only value type (maddi#239): readonly ref struct, in C#'s order
            if (typeInfo.isStackOnly()) modifiers.append("ref ");
        } else if (b.staticClass) {
            modifiers.append("static ");
        } else if (typeInfo.isAbstract() && !typeInfo.isInterface()) {
            modifiers.append("abstract ");
        } else if (b.record() || b.enumClass() || typeInfo.typeNature().isClass()
                                                  && (typeInfo.isFinal() || !program.open(typeInfo))
                                                  && !program.boundsTypeParameter(typeInfo)) {
            modifiers.append("sealed ");
        }
        return modifiers.toString();
    }

    /** {@code (int X, params object[] Parts)}: the components of a positional record. */
    private OutputBuilder positionalComponents(Body b) {
        FieldPrinterFactory componentPrinter = CSharpFieldPrinter::new;
        // record Key(Object... parts): its constructor's params, new Key() as Java's
        boolean varargs = typeInfo.constructors().stream().anyMatch(c -> c.isVarargs()
                && c.parameters().size() == b.components.size());
        FieldInfo last = b.components.isEmpty() ? null : b.components.getLast();
        return CSharpTypeName.inHeader(typeInfo, () -> b.components.stream()
                .map(f -> {
                    OutputBuilder component = componentPrinter.create(f, formatter2).print(b.q, true);
                    return varargs && f == last
                            ? new OutputBuilderImpl().add(new TextImpl("params ")).add(component) : component;
                })
                .collect(OutputBuilderImpl.joining(SymbolEnum.COMMA, SymbolEnum.LEFT_PARENTHESIS,
                        SymbolEnum.RIGHT_PARENTHESIS, GuideImpl.generatorForParameterDeclaration())));
    }

    /** The superclass and the interfaces, Java's and those C# needs beside them. */
    private List<String> bases(Body b, boolean written) {
        // C# resolves the base list outside the type: its own nested types qualified, IntegrationTest<Test.Initializer>
        List<String> supers = new ArrayList<>(CSharpTypeName.inHeader(typeInfo, () -> superTypes(b.q)));
        // the record's own IEquatable<T>, which the compiler declares with its Equals(T)
        if (written) supers.removeIf(st -> st.replace(" ", "").startsWith("IEquatable<" + CSharpNames.type(typeInfo)));
        // the wildcard interface of a self-bounded type (CSharpWildcardInterfaces)
        if (CSharpWildcardInterfaces.has(typeInfo)) supers.add(CSharpWildcardInterfaces.selfReference(typeInfo));
        supers.addAll(b.additions.interfaces());
        if (CSharpCovariantInterfaces.has(typeInfo)) supers.add(CSharpCovariantInterfaces.selfReference(typeInfo));
        // Java's enum is Comparable by its ordinal (enumInstances)
        if (b.enumClass()) supers.add("IComparable<" + CSharpNames.type(typeInfo) + ">");
        return supers;
    }

    // ---------------------------------------------------------------- the members (MEMBERS)

    private List<OutputBuilder> outerField(Body b) {
        return List.of(CSharpForwarding.line("private readonly " + CSharpInner.outerTypeName(typeInfo) + " outer;"));
    }

    private List<OutputBuilder> componentProperties(Body b) {
        return b.components.stream().map(f -> CSharpForwarding.line("public " + CSharpTypeName.of(f.type(), b.q) + " "
                                                                    + CSharpNames.field(f) + " { get; }")).toList();
    }

    private List<OutputBuilder> fields(Body b) {
        CSharpProgram program = CSharpContext.program();
        return typeInfo.fields().stream()
                .filter(f -> !f.isSynthetic() && !CSharpNames.isEnumConstant(f) && !b.components.contains(f)
                             && !CSharpNames.inCompanion(f) && program.declaredBacking(f) == null
                             && !CSharpContext.libraries().removes(f))
                .map(f -> {
                    CSharpProperties.Property property = program.property(f);
                    return property != null ? CSharpFieldPrinter.property(property, b.q)
                            : b.fieldPrinter.create(f, formatter2).print(b.q, false);
                }).toList();
    }

    /** The CST's declared properties, indexers and events, with their accessors (maddi#239). */
    private List<OutputBuilder> declaredProperties(Body b) {
        return CSharpContext.program().declaredProperties(typeInfo).stream().filter(p -> !inCompanion(p))
                .map(p -> CSharpPropertyPrinter.print(p, b.q)).toList();
    }

    /** The members a library's mapping adds ({@link LibraryMapping#additions}). */
    private List<OutputBuilder> addedMembers(Body b) {
        return b.additions.members().stream().map(added -> {
            OutputBuilder out = new OutputBuilderImpl();
            added.attributes().forEach(attribute -> attribute(out, attribute));
            return out.add(new TextImpl(added.declaration()));
        }).toList();
    }

    private List<OutputBuilder> constructors(Body b) {
        // an anonymous class's initializer is in the hoisted constructor (CSharpInner#fieldInitializers)
        if (b.self != null) return List.of();
        boolean inConstructor = b.inConstructor();
        return typeInfo.constructors().stream()
                // a struct's copy constructor: C# copies a struct itself (maddi#239)
                .filter(c -> !(c.isCopyConstructor() && CSharpContext.program().struct(typeInfo)))
                .filter(c -> !c.isSynthetic() && (inConstructor || !isImplicitDefaultConstructor(c))
                             && !(b.staticClass && c.parameters().isEmpty()) && !CSharpNames.inCompanion(c))
                .filter(c -> {
                    if (b.record() && c != b.canonical && c.parameters().size() == b.components.size()) {
                        CSharpContext.message(CSharpPrintCode.RECORD_CONSTRUCTOR, c, CSharpContext.describe(c));
                        return false;
                    }
                    return true;
                })
                .map(c -> b.methodPrinter.create(typeInfo, c, formatter2).print(b.q)).toList();
    }

    /** Java's default constructor, which takes the enclosing instance, and initializes the fields. */
    private List<OutputBuilder> initializingConstructor(Body b) {
        if (!typeInfo.constructors().stream().allMatch(MethodInfo::isSynthetic)) return List.of();
        boolean outer = b.outer();
        ParameterizedType parent = typeInfo.parentClass();
        String base = outer && parent != null && CSharpInner.withOuter(parent.typeInfo()) ? " : base(outer)" : "";
        List<OutputBuilder> body = CSharpInner.prologue(typeInfo, null, outer, b.q);
        String access = outer ? "internal " : typeInfo.isAbstract() ? "protected " : "public ";
        return List.of(new OutputBuilderImpl().add(new TextImpl(access + CSharpNames.type(typeInfo) + "("
                + (outer ? CSharpInner.outerTypeName(typeInfo) + " outer" : "") + ")" + base)).add(SpaceEnum.ONE)
                .add(CSharpStatementPrinter.braces(body)));
    }

    private List<OutputBuilder> methods(Body b) {
        CSharpProgram program = CSharpContext.program();
        return typeInfo.methods().stream()
                .filter(m -> !m.isSynthetic() && !(b.record() && CstQueries.isRecordAccessor(m)) && !CSharpNames.inCompanion(m)
                             && program.accessorOf(m) == null && program.declaredProperty(m) == null)
                .map(m -> b.methodPrinter.create(typeInfo, m, formatter2).print(b.q)).toList();
    }

    /** The nested types, and the local types of its methods, which C# does not have in a method. */
    private List<OutputBuilder> nestedTypes(Body b) {
        List<OutputBuilder> out = new ArrayList<>();
        typeInfo.subTypes().stream().filter(st -> !st.isSynthetic() && !CSharpNames.hoisted(st))
                .forEach(st -> out.add(b.enclosedTypePrinter.create(st, formatter2).print(b.importData, true)));
        CSharpLocalTypes.lifted(typeInfo)
                .forEach(lt -> out.add(new CSharpTypePrinter(lt, formatter2).print(b.importData, true)));
        return out;
    }

    private List<OutputBuilder> superDefaults(Body b) {
        return CSharpSuperDefaults.called(typeInfo).stream()
                .map(m -> new CSharpMethodPrinter(typeInfo, m, formatter2).printSuperDefault(b.q)).toList();
    }

    private List<OutputBuilder> hoistedTypes(Body b) {
        return b.anonymous.stream().map(h -> new CSharpTypePrinter(h.type(), formatter2).print(b.importData, true)).toList();
    }

    /** The interfaces that C# has beside the type: its covariant one, its wildcard interface and that one's opener. */
    private List<OutputBuilder> interfacesBeside(Body b) {
        List<OutputBuilder> out = new ArrayList<>();
        if (CSharpCovariantInterfaces.has(typeInfo)) {
            out.add(CSharpCovariantInterfaces.declaration(typeInfo, typeAccess(), b.q));
        }
        if (CSharpWildcardInterfaces.has(typeInfo)) {
            List<OutputBuilder> statics = companionInWildcardInterface()
                    ? companionMembers(b.q, b.methodPrinter, b.fieldPrinter) : List.of();
            out.add(CSharpWildcardInterfaces.declaration(typeInfo, typeAccess(), b.q, statics));
            if (CSharpOpeners.opened(typeInfo)) out.add(CSharpOpeners.interfaceDeclaration(typeInfo, typeAccess(), b.q));
        }
        return out;
    }

    /**
     * The fields of a hoisted anonymous class's captures, and its constructor: the superclass's arguments, the
     * enclosing instance, the captures, then the instance fields' initializers.
     */
    private List<OutputBuilder> hoistedMembers(CSharpAnonymous.Hoisted h, Qualification q) {
        List<OutputBuilder> members = new ArrayList<>();
        List<String> parameters = new ArrayList<>();
        List<OutputBuilder> body = new ArrayList<>();
        for (int i = 0; i < h.superArguments().size(); i++) {
            ParameterizedType superArgument = h.superArguments().get(i);
            // Holder<int>'s T is int, not int?
            parameters.add((h.typeArgument(i) ? CSharpTypeName.argument(superArgument, q)
                    : CSharpTypeName.of(superArgument, q)) + " p" + i);
        }
        if (h.outer()) {
            String outerType = CSharpInner.outerTypeName(typeInfo);
            members.add(new OutputBuilderImpl().add(new TextImpl("private readonly " + outerType + " outer;")));
            parameters.add(outerType + " outer");
            body.add(CSharpInner.outerAssignment());
        }
        for (CSharpAnonymous.Capture c : h.captures()) {
            String type = CSharpTypeName.of(c.type(), q);
            String name = CSharpNames.name(c.name());
            members.add(new OutputBuilderImpl().add(new TextImpl("private readonly " + type + " " + name + ";")));
            parameters.add(type + " " + name);
            body.add(new OutputBuilderImpl().add(new TextImpl("this." + name + " = " + name + ";")));
        }
        body.addAll(CSharpInner.fieldInitializers(typeInfo, q));
        if (parameters.isEmpty() && body.isEmpty()) return members;
        String baseCall = h.superArguments().isEmpty() ? "" : " : base(" + IntStream
                .range(0, h.superArguments().size()).mapToObj(i -> "p" + i).collect(Collectors.joining(", ")) + ")";
        members.add(new OutputBuilderImpl().add(new TextImpl("internal " + h.name() + "(" + String.join(", ", parameters)
                + ")" + baseCall)).add(SpaceEnum.ONE).add(CSharpStatementPrinter.braces(body)));
        return members;
    }

    private String typeAccess() {
        if (typeInfo.isAnonymous() && CSharpContext.hoisted(typeInfo) != null) return "private";
        if (isLocal(typeInfo)) return "private"; // lifted into the enclosing type
        // a top-level type is public or internal
        // a base of a public type is public too (CSharpProgram#exposedBase)
        if (typeInfo.isPrimaryType()) {
            return typeInfo.typeModifiers().stream().anyMatch(TypeModifier::isPublic)
                   || CSharpContext.program().exposedBase(typeInfo) ? "public" : "internal";
        }
        // a hoisted type is in the namespace, where C# has no private or protected
        if (CSharpNames.hoisted(typeInfo)) {
            // a member of an interface is public, which C# writes as no modifier (null): a functional interface nested
            // in an interface is a public delegate, as the interface's public static methods that take it need (CS0051)
            // and no more than its enclosing types are: Polly's public ExecutionInfo<TResult> of the internal
            // HedgingExecutionContext<T> is internal beside it (CS0053 with its internal TaskExecution<T>)
            return publicAsNested(typeInfo) ? "public" : "internal";
        }
        return CSharpModifiers.access(typeInfo, CstQueries.enclosing(typeInfo));
    }

    /** {@code t} is public, and so is each type it is nested in, as the C# printed of them has it. */
    private static boolean publicAsNested(TypeInfo t) {
        for (TypeInfo at = t; at != null; at = CstQueries.enclosing(at)) {
            if (at.isPrimaryType()) {
                return at.typeModifiers().stream().anyMatch(TypeModifier::isPublic)
                       || CSharpContext.program().exposedBase(at);
            }
            TypeInfo enclosing = CstQueries.enclosing(at);
            String access = CSharpModifiers.access(at, enclosing);
            if (!("public".equals(access) || access == null && enclosing != null && enclosing.isInterface())) return false;
        }
        return true;
    }

    /** The superclass, unless implicit (Object, Enum, Record), and the interfaces. */
    private List<String> superTypes(Qualification q) {
        List<String> supers = new ArrayList<>();
        ParameterizedType parent = typeInfo.parentClass();
        if (parent != null && !parent.isJavaLangObject() && parent.typeInfo() != null
            && !"java.lang.Enum".equals(parent.typeInfo().fullyQualifiedName())
            && !"java.lang.Record".equals(parent.typeInfo().fullyQualifiedName())) {
            if (CSharpBcl.LIST_BASES.contains(parent.typeInfo().fullyQualifiedName())) {
                // C#'s List has no virtual methods: the compatibility library's JavaArrayList, whose Java methods are
                CSharpContext.using(CSharpCompat.NAMESPACE);
                if (typeInfo.methods().stream().anyMatch(m -> m.overrides().stream()
                        .anyMatch(o -> CSharpBcl.LIST_BASES.contains(o.typeInfo().fullyQualifiedName())))) {
                    CSharpContext.message(CSharpPrintCode.LIST_SUBCLASS, typeInfo, typeInfo.simpleName());
                }
                supers.add("JavaArrayList<" + parent.parameters().stream().map(p -> CSharpTypeName.argument(p, q))
                        .collect(Collectors.joining(", ")) + ">");
            } else if ("java.util.AbstractSet".equals(parent.typeInfo().fullyQualifiedName())
                       || "java.util.AbstractCollection".equals(parent.typeInfo().fullyQualifiedName())) {
                // C#'s ISet and ICollection have no virtual methods: the compatibility library's JavaSet and
                // JavaCollection, whose Java methods are abstract (Iterator, Size) or virtual, and which are an ISet
                // and an ICollection on them
                CSharpContext.using(CSharpCompat.NAMESPACE);
                String base = parent.typeInfo().simpleName().equals("AbstractSet") ? "JavaSet<" : "JavaCollection<";
                supers.add(base + parent.parameters().stream().map(p -> CSharpTypeName.argument(p, q))
                        .collect(Collectors.joining(", ")) + ">");
            } else if ("java.util.AbstractMap".equals(parent.typeInfo().fullyQualifiedName())) {
                // C#'s IDictionary has no virtual methods: the compatibility library's JavaMap, whose entries are
                // abstract (JavaEntrySet, Java's entrySet), its put, get, remove, size... virtual, an IDictionary on them
                CSharpContext.using(CSharpCompat.NAMESPACE);
                supers.add("JavaMap<" + parent.parameters().stream().map(p -> CSharpTypeName.argument(p, q))
                        .collect(Collectors.joining(", ")) + ">");
            } else if (!CSharpTypeName.unsignedBytes() && STREAM_BASES.containsKey(parent.typeInfo().fullyQualifiedName())) {
                // C#'s Stream has neither Java's read() nor its write(int) to override, and abstract members Java's
                // streams have not: the compatibility library's JavaInputStream and JavaOutputStream, whose Java methods
                // are virtual and which are a Stream on them
                CSharpContext.using(CSharpCompat.NAMESPACE);
                supers.add(STREAM_BASES.get(parent.typeInfo().fullyQualifiedName()));
            } else if ("java.lang.ThreadLocal".equals(parent.typeInfo().fullyQualifiedName())) {
                // C#'s ThreadLocal has no initialValue() to override: the compatibility library's JavaThreadLocal,
                // a ThreadLocal whose values start as its virtual InitialValue
                CSharpContext.using(CSharpCompat.NAMESPACE);
                supers.add("JavaThreadLocal<" + parent.parameters().stream().map(p -> CSharpTypeName.argument(p, q))
                        .collect(Collectors.joining(", ")) + ">");
            } else if ("java.lang.Number".equals(parent.typeInfo().fullyQualifiedName())) {
                // a Number is C#'s IConvertible, which has no intValue() to override: the compatibility library's
                // JavaNumber, which has them abstract and implements IConvertible on them
                CSharpContext.using(CSharpCompat.NAMESPACE);
                supers.add("JavaNumber");
            } else {
                supers.add(CSharpTypeName.of(parent, q));
            }
        }
        // a class that implements Set itself: JavaSet, which is the ISet (CSharpBcl.directSet)
        boolean directSet = CSharpBcl.directSet(typeInfo);
        // and one that implements Map itself: JavaMap, which is the IDictionary (CSharpBcl.directMap)
        boolean directMap = CSharpBcl.directMap(typeInfo);
        // Java's marker interfaces have no C# counterpart: cloning is MemberwiseClone, serialization is opt-in; a
        // delegate is sealed, and an instance becomes its method group where one is expected (implementationGroup)
        typeInfo.interfacesImplemented().stream()
                .filter(i -> i.typeInfo() == null || !CSharpBcl.MARKERS.contains(i.typeInfo().fullyQualifiedName())
                             && !CSharpTypeName.libraryDelegate(i.typeInfo())
                             && !CSharpContext.libraries().ignoresInterface(i.typeInfo()))
                // Map.Entry is C#'s KeyValuePair, a struct, which no class derives from: entryConversion converts
                .filter(i -> i.typeInfo() == null || !MAP_ENTRY.equals(i.typeInfo().fullyQualifiedName()))
                .forEach(i -> {
                    if (directSet && "java.util.Set".equals(i.typeInfo().fullyQualifiedName())) {
                        CSharpContext.using(CSharpCompat.NAMESPACE);
                        supers.addFirst("JavaSet<" + i.parameters().stream().map(p -> CSharpTypeName.argument(p, q))
                                .collect(Collectors.joining(", ")) + ">");
                    } else if (directMap && "java.util.Map".equals(i.typeInfo().fullyQualifiedName())) {
                        CSharpContext.using(CSharpCompat.NAMESPACE);
                        supers.addFirst("JavaMap<" + i.parameters().stream().map(p -> CSharpTypeName.argument(p, q))
                                .collect(Collectors.joining(", ")) + ">");
                    } else {
                        supers.add(CSharpTypeName.of(i, q));
                    }
                });
        return supers;
    }

    private static final String MAP_ENTRY = "java.util.Map.Entry";

    /**
     * A class that implements Map.Entry, which is C#'s KeyValuePair, a struct: no base, but an implicit conversion to
     * the KeyValuePair of its key and value, where an entry is expected. A copy, as every entry of a C# dictionary is:
     * setValue on it does not reach the class.
     */
    private List<OutputBuilder> entryConversion(Qualification q) {
        ParameterizedType entry = typeInfo.interfacesImplemented().stream()
                .filter(i -> i.typeInfo() != null && MAP_ENTRY.equals(i.typeInfo().fullyQualifiedName()))
                .findFirst().orElse(null);
        if (entry == null) return List.of();
        MethodInfo getKey = entryMethod("getKey");
        MethodInfo getValue = entryMethod("getValue");
        if (getKey == null || getValue == null) return List.of();
        String pair = CSharpTypeName.of(entry, q);
        String self = CSharpNames.type(typeInfo) + (typeInfo.typeParameters().isEmpty() ? "" : "<" + typeInfo.typeParameters()
                .stream().map(CSharpNames::typeParameter).collect(Collectors.joining(", ")) + ">");
        return List.of(new OutputBuilderImpl().add(new TextImpl("public static implicit operator " + pair + "(" + self
                + " e) => new(e." + CSharpNames.method(getKey) + "(), e." + CSharpNames.method(getValue) + "());")));
    }

    /** The class's getKey() or getValue(), its own or a superclass's. */
    private MethodInfo entryMethod(String name) {
        return CstQueries.classChain(typeInfo).stream().flatMap(t -> t.methods().stream())
                .filter(m -> name.equals(m.name()) && m.parameters().isEmpty() && !m.isStatic())
                .findFirst().orElse(null);
    }

    private boolean declares(String name, int parameters) {
        return typeInfo.methods().stream().anyMatch(m -> !m.isStatic() && !m.isSynthetic() && name.equals(m.name())
                && m.parameters().size() == parameters);
    }

    /**
     * A record with a collection component: Java's equality compares the collection's elements, C#'s the reference.
     * None in a C# program, nor where the record declares its own equals.
     */
    private List<OutputBuilder> recordEquality(List<FieldInfo> components) {
        if (CSharpContext.program().origin() == CSharpProgram.Origin.CSHARP || declares("equals", 1)
            || components.stream().noneMatch(f -> CSharpBcl.collection(f.type()))) return List.of();
        CSharpContext.using(CSharpCompat.NAMESPACE);
        boolean struct = CSharpContext.program().struct(typeInfo);
        String type = CSharpNames.type(typeInfo) + (typeInfo.typeParameters().isEmpty() ? "" : "<" + String.join(", ",
                typeInfo.typeParameters().stream().map(CSharpNames::typeParameter).toList()) + ">");
        String nullable = CSharpContext.program().facts().nullabilityAnalysed() && !struct ? "?" : "";
        String value = (struct ? "" : "other is not null && ") + String.join(" && ", components.stream().map(f -> {
            String name = CSharpNames.field(f);
            return (CSharpBcl.collection(f.type()) ? "JavaEquality.Equal(" : "object.Equals(") + name + ", other." + name + ")";
        }).toList());
        List<OutputBuilder> members = new ArrayList<>();
        members.add(new OutputBuilderImpl().add(new TextImpl("public bool Equals(" + type + nullable + " other) => " + value + ";")));
        if (!declares("hashCode", 0)) {
            CSharpContext.using("System");
            members.add(new OutputBuilderImpl().add(new TextImpl("public override int GetHashCode() => "
                    + combined(components.stream().map(f -> CSharpBcl.collection(f.type())
                    ? "JavaEquality.Hash(" + CSharpNames.field(f) + ")" : CSharpNames.field(f)).toList()) + ";")));
        }
        return members;
    }

    /**
     * A record that declares equals(Object) but not hashCode(): Java's hashCode stays the components', and C# warns of
     * an Equals(R?) without GetHashCode (CS8851): the components' hash, as the record's own would be.
     */
    private List<OutputBuilder> recordHashCode(List<FieldInfo> components) {
        boolean equals = typeInfo.methods().stream().anyMatch(m -> !m.isStatic() && !m.isSynthetic() && "equals".equals(m.name())
                && m.parameters().size() == 1 && m.parameters().getFirst().parameterizedType().isJavaLangObject());
        boolean hashCode = typeInfo.methods().stream().anyMatch(m -> !m.isStatic() && !m.isSynthetic()
                && "hashCode".equals(m.name()) && m.parameters().isEmpty());
        if (!equals || hashCode) return List.of();
        CSharpContext.using("System");
        String value = components.isEmpty() ? "0" : combined(components.stream().map(CSharpNames::field).toList());
        return List.of(new OutputBuilderImpl()
                .add(new TextImpl("public override int GetHashCode() => " + value + ";")));
    }

    /**
     * A record's {@code toString} as Java's: {@code Point[x=1, y=2]}, not C#'s {@code Point { X = 1, Y = 2 }}; the
     * components converted as String.valueOf does. None where the record declares its own, nor in a C# program
     * ({@link CSharpProgram.Origin#CSHARP}): its record has C#'s.
     */
    private List<OutputBuilder> recordToString(List<FieldInfo> components) {
        if (CSharpContext.program().origin() == CSharpProgram.Origin.CSHARP) return List.of();
        boolean own = typeInfo.methods().stream().anyMatch(m -> !m.isStatic() && !m.isSynthetic()
                && "toString".equals(m.name()) && m.parameters().isEmpty());
        if (own) return List.of();
        String value;
        if (components.isEmpty()) {
            value = "\"" + typeInfo.simpleName() + "[]\"";
        } else {
            CSharpContext.using(CSharpCompat.NAMESPACE);
            List<String> parts = new ArrayList<>();
            for (int i = 0; i < components.size(); i++) {
                FieldInfo f = components.get(i);
                parts.add("\"" + (i == 0 ? typeInfo.simpleName() + "[" : ", ") + f.name() + "=\" + JavaString.ValueOf("
                          + CSharpNames.field(f) + ")");
            }
            value = String.join(" + ", parts) + " + \"]\"";
        }
        return List.of(new OutputBuilderImpl().add(new TextImpl("public override string ToString() => " + value + ";")));
    }

    /** {@code HashCode.Combine(a, b)}, nested beyond its eight arguments. */
    private static String combined(List<String> values) {
        String hashCode = CSharpContext.program().ambiguous("HashCode") ? "System.HashCode" : "HashCode";
        if (values.size() <= 8) return hashCode + ".Combine(" + String.join(", ", values) + ")";
        return hashCode + ".Combine(" + combined(values.subList(0, 7)) + ", " + combined(values.subList(7, values.size()))
               + ")";
    }

    /**
     * A class of static members only, whose one constructor, if written, is private, parameterless and empty: Java's
     * idiom for a utility class, which C# says with {@code static class}.
     */
    private boolean staticClass() {
        if (!typeInfo.typeNature().isClass() || typeInfo.typeNature().isRecord() || typeInfo.isAbstract()) return false;
        // a type that declares an extension method is a static class: C# has them nowhere else (maddi#239)
        if (typeInfo.methods().stream().anyMatch(MethodInfo::isExtension)) return true;
        if (typeInfo.parentClass() != null && !typeInfo.parentClass().isJavaLangObject()) return false;
        if (!typeInfo.interfacesImplemented().isEmpty()) return false;
        List<MethodInfo> constructors = typeInfo.constructors().stream().filter(c -> !c.isSynthetic()).toList();
        boolean privateNoArg = constructors.size() == 1 && constructors.getFirst().parameters().isEmpty()
                               && constructors.getFirst().access() != null && constructors.getFirst().access().isPrivate()
                               && emptyBody(constructors.getFirst());
        if (!privateNoArg) return false;
        boolean anyMember = false;
        for (FieldInfo f : typeInfo.fields()) {
            if (f.isSynthetic()) continue;
            // its own instances, which the private constructor makes (EncodeHintType.ERROR_CORRECTION): no utility class
            if (!f.isStatic() || f.type().typeInfo() == typeInfo) return false;
            anyMember = true;
        }
        for (MethodInfo m : typeInfo.methods()) {
            if (m.isSynthetic()) continue;
            if (!m.isStatic() && !m.isStaticInitializer() || m.returnType().typeInfo() == typeInfo
                || m.parameters().stream().anyMatch(p -> p.parameterizedType().typeInfo() == typeInfo)) return false;
            anyMember = true;
        }
        return anyMember;
    }

    // ---------------------------------------------------------------- enums

    private OutputBuilder simpleEnum(Qualification q) {
        String access = typeAccess();
        OutputBuilder out = new OutputBuilderImpl().add(new TextImpl((access == null ? "" : access + " ") + "enum"))
                .add(SpaceEnum.ONE).add(new TextImpl(CSharpNames.type(typeInfo))).add(SpaceEnum.ONE);
        // enum E : byte (maddi#239): a front end's synthetic value constructor takes the underlying type
        typeInfo.constructors().stream()
                .filter(c -> c.isSynthetic() && c.parameters().size() == 1)
                .map(c -> c.parameters().getFirst().parameterizedType())
                .filter(pt -> pt.isPrimitiveExcludingVoid() && !pt.isInt())
                .findFirst()
                .ifPresent(pt -> out.add(SymbolEnum.COLON).add(new TextImpl(CSharpTypeName.of(pt, q))).add(SpaceEnum.ONE));
        List<OutputBuilder> constants = typeInfo.fields().stream().filter(CSharpNames::isEnumConstant)
                .map(f -> {
                    OutputBuilder c = new OutputBuilderImpl().add(CSharpFieldPrinter.libraryAttributes(f, SpaceEnum.ONE))
                            .add(new TextImpl(CSharpNames.field(f)));
                    // a C# front end's member keeps its value, CarriageReturn = 5 (maddi#239)
                    // A = 5: the constant's call of the enum's synthetic value constructor, as Java writes A(5)
                    if (f.initializer() instanceof ConstructorCall cc && cc.constructor() != null
                        && cc.constructor().isSynthetic() && cc.parameterExpressions().size() == 1
                        && cc.parameterExpressions().getFirst() instanceof io.codelaser.maddi.cst.api.expression.ConstantExpression<?> value
                        && value.constant() instanceof Number) {
                        c.add(SymbolEnum.assignment("=")).add(new TextImpl(String.valueOf(value.constant())));
                    }
                    return c;
                })
                .toList();
        if (constants.isEmpty()) return out.add(SymbolEnum.LEFT_BRACE).add(SymbolEnum.RIGHT_BRACE);
        return out.add(constants.stream().collect(OutputBuilderImpl.joining(SymbolEnum.COMMA, SymbolEnum.LEFT_BRACE,
                SymbolEnum.RIGHT_BRACE, GuideImpl.generatorForBlock())));
    }

    /**
     * {@code public static readonly Color Red = new Color(255, 0, 0) { Name = "Red", Ordinal = 0 };} per constant,
     * then Java's {@code name()}, {@code ordinal()}, {@code compareTo(E)}, {@code values()} and {@code valueOf(String)}.
     */
    private List<OutputBuilder> enumInstances(Qualification q) {
        String self = CSharpNames.type(typeInfo);
        List<FieldInfo> constants = typeInfo.fields().stream().filter(CSharpNames::isEnumConstant).toList();
        List<OutputBuilder> out = new ArrayList<>(constants.stream().map(f -> {
            OutputBuilder b = new OutputBuilderImpl().add(new TextImpl("public static readonly " + self + " "
                                                                       + CSharpNames.field(f)))
                    .add(SymbolEnum.assignment("="));
            if (f.initializer() instanceof ConstructorCall cc) {
                if (cc.anonymousClass() != null) {
                    CSharpContext.message(CSharpPrintCode.ANONYMOUS_CLASS, f, CSharpContext.describe(f));
                }
                b.add(KeywordImpl.NEW).add(SpaceEnum.ONE).add(new TextImpl(self))
                        .add(CSharpCalls.arguments(cc.parameterExpressions(), q));
            } else {
                b.add(KeywordImpl.NEW).add(SpaceEnum.ONE).add(new TextImpl(self)).add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
            }
            b.add(SymbolEnum.LEFT_BRACE).add(new TextImpl("Name")).add(SymbolEnum.assignment("="))
                    .add(new TextImpl("\"" + f.name() + "\"")).add(SymbolEnum.COMMA).add(new TextImpl("Ordinal"))
                    .add(SymbolEnum.assignment("=")).add(new TextImpl(Integer.toString(constants.indexOf(f))))
                    .add(SymbolEnum.RIGHT_BRACE);
            return (OutputBuilder) b.add(SymbolEnum.SEMICOLON);
        }).toList());
        // set by each constant's initializer, which C#'s nullable analysis does not see from the constructor (CS8618)
        String notNull = CSharpContext.program().facts().nullabilityAnalysed() ? " = null!;" : "";
        out.add(new OutputBuilderImpl().add(new TextImpl("public string Name { get; private init; }" + notNull)));
        out.add(new OutputBuilderImpl().add(new TextImpl("public int Ordinal { get; private init; }")));
        // Java's compareTo of null throws, as other!.Ordinal does
        String other = CSharpContext.program().facts().nullabilityAnalysed() ? self + "? other) => Ordinal.CompareTo(other!.Ordinal);"
                : self + " other) => Ordinal.CompareTo(other.Ordinal);";
        out.add(new OutputBuilderImpl().add(new TextImpl("public int CompareTo(" + other)));
        if (typeInfo.methods().stream().noneMatch(m -> "toString".equals(m.name()) && m.parameters().isEmpty())) {
            out.add(new OutputBuilderImpl().add(new TextImpl("public override string ToString() => Name;")));
        }
        String all = constants.stream().map(CSharpNames::field).collect(Collectors.joining(", "));
        out.add(new OutputBuilderImpl().add(new TextImpl("public static " + self + "[] Values() => new " + self
                                                         + "[] { " + all + " };")));
        // a constant ARRAY is Array, which hides System's in the enum's code (fernflower's StructTypePathEntry.Kind)
        boolean hidden = typeInfo.fields().stream().anyMatch(f -> "Array".equals(CSharpNames.field(f)))
                         || typeInfo.subTypes().stream().anyMatch(st -> "Array".equals(CSharpNames.type(st)));
        out.add(new OutputBuilderImpl().add(new TextImpl("public static " + self + " ValueOf(string name) => "
                + (hidden ? "System.Array" : "Array")
                + ".Find(Values(), v => v.Name == name) ?? throw new ArgumentException(name);")));
        CSharpContext.using("System");
        return out;
    }

    /**
     * A class of the program that implements Java's Iterator where the mapping makes it .NET's IEnumerator
     * ({@code iterators=ienumerator}, iText's ReversedCharsIterator): the enumerator over its own hasNext() and next(),
     * as sharpen's hand-written one has it. MoveNext() takes the next element as Current.
     */
    private List<OutputBuilder> enumerator(Qualification q) {
        if (typeInfo.isInterface() || !CSharpNames.translated(typeInfo)) return List.of();
        ParameterizedType iterator = typeInfo.interfacesImplemented().stream()
                .filter(i -> i.typeInfo() != null && "java.util.Iterator".equals(i.typeInfo().fullyQualifiedName()))
                .findFirst().orElse(null);
        if (iterator == null) return List.of();
        LibraryMapping.TypeMapping mapping = CSharpContext.libraries().type(iterator.typeInfo());
        if (mapping == null || !mapping.template().startsWith("IEnumerator")) return List.of();
        String element = iterator.parameters().isEmpty() ? "object"
                : CSharpTypeName.argument(iterator.parameters().getFirst(), q);
        List<MethodInfo> methods = CstQueries.classChain(typeInfo).stream().flatMap(t -> t.methods().stream())
                .filter(m -> !m.isStatic() && m.parameters().isEmpty()).toList();
        String hasNext = methods.stream().filter(m -> "hasNext".equals(m.name())).findFirst()
                .map(CSharpNames::method).orElse("HasNext");
        String next = methods.stream().filter(m -> "next".equals(m.name())).findFirst()
                .map(CSharpNames::method).orElse("Next");
        boolean disposes = methods.stream().anyMatch(m -> "Dispose".equals(CSharpContext.libraries().overrideName(m)));
        List<OutputBuilder> out = new ArrayList<>();
        out.add(new OutputBuilderImpl().add(new TextImpl("public " + element + " Current { get; private set; }")));
        out.add(new OutputBuilderImpl().add(new TextImpl(
                "object System.Collections.IEnumerator.Current => Current;")));
        out.add(new OutputBuilderImpl().add(new TextImpl("public bool MoveNext() { if (!" + hasNext
                + "()) return false; Current = " + next + "(); return true; }")));
        out.add(new OutputBuilderImpl().add(new TextImpl("public void Reset() => throw new System.NotSupportedException();")));
        if (!disposes) out.add(new OutputBuilderImpl().add(new TextImpl("public void Dispose() { }")));
        return out;
    }

    /**
     * A class implementing Java's Iterable is C#'s IEnumerable: its GetEnumerator walks its {@code iterator()}, so that
     * foreach and LINQ work on it.
     */
    private List<OutputBuilder> enumerable(Qualification q) {
        ParameterizedType iterable = typeInfo.interfacesImplemented().stream()
                .filter(i -> i.typeInfo() != null && "java.lang.Iterable".equals(i.typeInfo().fullyQualifiedName()))
                .findFirst().orElse(null);
        List<OutputBuilder> out = new ArrayList<>();
        // an abstract class that leaves iterator() to its subclasses declares it, for the GetEnumerator of its own or
        // its interface's
        boolean abstractIterator = CSharpHierarchy.needsAbstractIterator(typeInfo);
        if (abstractIterator) {
            ParameterizedType seen = CSharpHierarchy.iterableAsSeen(typeInfo);
            String element = seen == null || seen.parameters().isEmpty() ? "object"
                    : CSharpTypeName.argument(seen.parameters().getFirst(), q);
            CSharpContext.using(CSharpCompat.NAMESPACE);
            out.add(new OutputBuilderImpl().add(new TextImpl("public abstract IJavaIterator<" + element + "> Iterator();")));
        }
        if (iterable == null && CSharpHierarchy.ambiguousIterator(typeInfo)
            && typeInfo.methods().stream().noneMatch(m -> "iterator".equals(m.name()) && m.parameters().isEmpty())) {
            // two of its interfaces each declare Iterator() (CS0121 on a call through it): one, hiding both
            ParameterizedType seen = CSharpHierarchy.iterableAsSeen(typeInfo);
            String element = seen == null || seen.parameters().isEmpty() ? "object"
                    : CSharpTypeName.argument(seen.parameters().getFirst(), q);
            CSharpContext.using(CSharpCompat.NAMESPACE);
            out.add(new OutputBuilderImpl().add(new TextImpl("new IJavaIterator<" + element + "> Iterator();")));
            return out;
        }
        if (iterable == null && CSharpHierarchy.ambiguousEnumerable(typeInfo)) {
            // two of its interfaces each give default GetEnumerators (CS8705): its own, over its Iterator()
            ParameterizedType seen = CSharpHierarchy.iterableAsSeen(typeInfo);
            String element = seen == null || seen.parameters().isEmpty() ? "object"
                    : CSharpTypeName.argument(seen.parameters().getFirst(), q);
            MethodInfo iterator = CstQueries.classChain(typeInfo).stream().flatMap(t -> t.methods().stream())
                    .filter(m -> !m.isStatic() && "iterator".equals(m.name()) && m.parameters().isEmpty())
                    .findFirst().orElse(null);
            String call = (iterator == null ? "Iterator" : CSharpNames.method(iterator)) + "()"
                          + (iterator == null ? "" : CSharpNullability.resultForgiven(iterator));
            CSharpContext.using(CSharpBcl.GENERIC);
            CSharpContext.using(CSharpCompat.NAMESPACE);
            out.add(new OutputBuilderImpl().add(new TextImpl("public IEnumerator<" + element + "> GetEnumerator() => "
                                                             + call + ".AsEnumerator();")));
            out.add(new OutputBuilderImpl().add(new TextImpl(
                    "System.Collections.IEnumerator System.Collections.IEnumerable.GetEnumerator() => GetEnumerator();")));
            return out;
        }
        if (iterable == null) return out;
        MethodInfo iterator = typeInfo.methods().stream()
                .filter(m -> !m.isStatic() && "iterator".equals(m.name()) && m.parameters().isEmpty()).findFirst()
                .orElse(null);
        String element = iterable.parameters().isEmpty() ? "object" : CSharpTypeName.argument(iterable.parameters().getFirst(), q);
        CSharpContext.using(CSharpBcl.GENERIC);
        CSharpContext.using(CSharpCompat.NAMESPACE);
        if (typeInfo.isInterface()) {
            // an interface's implementations are enumerable through its default implementations, over its Iterator()
            String name = iterator == null ? iterableIterator(iterable) : CSharpNames.method(iterator);
            // iterators=ienumerator: IEnumerable's own GetEnumerator() is its iterator(), which implementations declare;
            // the non-generic one is the interface's
            if ("GetEnumerator".equals(name)) {
                out.add(new OutputBuilderImpl().add(new TextImpl("System.Collections.IEnumerator System.Collections"
                                                                 + ".IEnumerable.GetEnumerator() => ((IEnumerable<"
                                                                 + element + ">) this).GetEnumerator();")));
                return out;
            }
            String call = name + "()" + (iterator == null ? "" : CSharpNullability.resultForgiven(iterator));
            if (iterator == null) {
                out.add(new OutputBuilderImpl().add(new TextImpl("IJavaIterator<" + element + "> Iterator();")));
            }
            out.add(new OutputBuilderImpl().add(new TextImpl("IEnumerator<" + element + "> IEnumerable<" + element
                                                             + ">.GetEnumerator() => " + call + ".AsEnumerator();")));
            out.add(new OutputBuilderImpl().add(new TextImpl("System.Collections.IEnumerator System.Collections.IEnumerable"
                                                             + ".GetEnumerator() => " + call + ".AsEnumerator();")));
            return out;
        }
        if (iterator == null && !abstractIterator) return out;
        // iterators=ienumerator: its iterator() is GetEnumerator itself; IEnumerable's is left
        if (iterator != null && "GetEnumerator".equals(CSharpNames.method(iterator))) {
            out.add(new OutputBuilderImpl().add(new TextImpl(
                    "System.Collections.IEnumerator System.Collections.IEnumerable.GetEnumerator() => GetEnumerator();")));
            return out;
        }
        String iteratorCall = iterator == null ? "Iterator()"
                : CSharpNames.method(iterator) + "()" + CSharpNullability.resultForgiven(iterator);
        out.addAll(List.of(
                new OutputBuilderImpl().add(new TextImpl("public IEnumerator<" + element + "> GetEnumerator() => "
                                                         + iteratorCall + ".AsEnumerator();")),
                new OutputBuilderImpl().add(new TextImpl(
                        "System.Collections.IEnumerator System.Collections.IEnumerable.GetEnumerator() => GetEnumerator();"))));
        return out;
    }

    /** The name implementations give Iterable's iterator(): Iterator, or GetEnumerator under iterators=ienumerator. */
    private static String iterableIterator(ParameterizedType iterable) {
        MethodInfo libraryIterator = iterable.typeInfo().methods().stream()
                .filter(m -> "iterator".equals(m.name()) && m.parameters().isEmpty()).findFirst().orElse(null);
        String name = libraryIterator == null ? null : CSharpContext.libraries().overrideNameOf(libraryIterator);
        return name == null ? "Iterator" : name;
    }

    /**
     * A delegate's parameter is nullable where the analysis says so and each method a method reference converts
     * to the delegate takes null there too: C# converts no method group of a {@code string} parameter to a delegate
     * of a {@code string?} one (CS8622). An unbound reference's receiver, the first parameter, is not null.
     */
    static NullableState delegateParameter(TypeInfo typeInfo, MethodInfo sam, ParameterInfo p) {
        CSharpProgram program = CSharpContext.program();
        NullableState verdict = program.facts().nullable(p);
        if (verdict != NullableState.NULLABLE) return verdict;
        int n = sam.parameters().size();
        for (MethodInfo m : program.referencedAs(typeInfo)) {
            int i;
            if (m.parameters().size() == n) {
                i = p.index();
            } else if (!m.isStatic() && m.parameters().size() + 1 == n && p.index() > 0) {
                i = p.index() - 1;
            } else {
                return NullableState.UNSPECIFIED;
            }
            if (i >= m.parameters().size() || program.facts().nullable(m.parameters().get(i)) != NullableState.NULLABLE) {
                return NullableState.UNSPECIFIED;
            }
        }
        return verdict;
    }

    /** {@code public delegate int ExprentIterator(Exprent exprent);}: see {@link CSharpProgram}. */
    private OutputBuilder delegate(Qualification q) {
        MethodInfo sam = CSharpProgram.invoked(typeInfo);
        String access = typeAccess();
        String typeParameters = CSharpNames.declaredTypeParameters(typeInfo.typeParameters());
        // with the analysis's verdict, as a method's parameter: a caller may pass null (Lookup's entity)
        String parameters = sam.parameters().stream()
                .map(p -> CSharpMethodPrinter.passing(p)
                          + CSharpTypeName.declared(p.parameterizedType(), false, delegateParameter(typeInfo, sam, p), q)
                          + " " + CSharpNames.name(p.name()))
                .collect(Collectors.joining(", "));
        StringBuilder sb = new StringBuilder(access == null ? "" : access + " ").append("delegate ")
                .append(CSharpTypeName.of(sam.returnType(), q)).append(' ').append(CSharpNames.type(typeInfo))
                .append(typeParameters).append('(').append(parameters).append(')');
        sb.append(CSharpTypeName.constraintClauses(typeInfo.typeParameters(), q));
        return new OutputBuilderImpl().add(new TextImpl(sb.toString())).add(SymbolEnum.SEMICOLON);
    }

    /**
     * {@code public sealed class ExprentIteratorLambda(Func<Exprent, int> f) : IExprentIterator { public int
     * ProcessExprent(Exprent exprent) => f(exprent); }}, beside the interface: a lambda of a functional interface
     * that is not a delegate, {@code new ExprentIteratorLambda(e => 0)}. An interface becomes a delegate only when
     * nothing else implements it, which a file does not know. Beside, not nested: a variant interface may declare
     * no nested class (CS8427), so the adapter repeats the interface's constraints.
     */
    private OutputBuilder lambdaAdapter(Qualification q) {
        MethodInfo sam = CstSupertypes.singleAbstractMethod(typeInfo);
        Signature signature = signature(sam, q);
        List<String> parameterTypes = signature.parameterTypes();
        List<String> names = signature.names();
        boolean isVoid = signature.result().isVoid();
        // as the parameters (signature): the interface's own method returns string? when the analysis says so
        NullableState resultState = verdictInAdapter(sam, sam.returnType())
                ? CSharpContext.program().facts().nullable(sam) : NullableState.UNSPECIFIED;
        // an enum's or a struct's result that may be null is the interface's X? (CSharpValueNulls), the delegate's too
        boolean valueNull = !isVoid && CSharpValueNulls.nullable(sam);
        CSharpType result = CSharpValueNulls.declared(valueNull, signature.result(),
                CSharpTypeName.withNullable(signature.result(), CSharpTypeName.type(signature.result(), q), resultState));
        List<String> delegateArguments = new ArrayList<>(parameterTypes);
        if (!isVoid) delegateArguments.add(CSharpValueNulls.declared(valueNull, signature.result(),
                CSharpTypeName.withNullable(signature.result(), CSharpTypeName.typeArgument(signature.result(), q), resultState))
                .toString());
        String delegate = (isVoid ? "Action" : "Func")
                          + (delegateArguments.isEmpty() ? "" : "<" + String.join(", ", delegateArguments) + ">");
        String self = CSharpNames.type(typeInfo) + CSharpNames.typeParameters(typeInfo.typeParameters());
        String f = names.contains("f") ? "function" : "f";
        CSharpContext.using("System");
        // the delegate's type arguments are value types: a Kind? or an int? parameter goes in as its value
        // with the analysis, ! as on any unboxing cast: C# thinks a Kind? may be null (CS8629), as Java may pass one
        String forgiven = CSharpContext.program().facts().nullabilityAnalysed() ? "!" : "";
        List<String> forwarded = IntStream.range(0, names.size())
                .mapToObj(i -> CSharpTypeName.valueReference(signature.parameters().get(i))
                        ? "(" + parameterTypes.get(i) + ") " + names.get(i) + forgiven : names.get(i)).toList();
        String access = typeAccess();
        StringBuilder header = new StringBuilder(access == null ? "" : access + " ").append("sealed class ")
                .append(CSharpNames.lambdaAdapterName(typeInfo)).append(CSharpNames.typeParameters(typeInfo.typeParameters()))
                .append('(').append(delegate).append(' ').append(f).append(") : ").append(self);
        header.append(CSharpTypeName.constraintClauses(typeInfo.typeParameters(), q));
        return new OutputBuilderImpl().add(new TextImpl(header + " { public " + result + " " + signature.member() + " => "
                + f + "(" + String.join(", ", forwarded) + "); }"));
    }

    /**
     * {@code int IComparable<ClassNode>.CompareTo(ClassNode? o) => CompareTo(o!);}: C# declares {@code
     * IComparable<T>.CompareTo(T? other)}, and a {@code compareTo(ClassNode o)} the analysis finds non-null (it
     * dereferences {@code o}) does not implement it (CS8767). The method keeps its non-null parameter, the bridge
     * implements the interface; Java's compareTo of null throws, as {@code o!} then does. Only for a type that
     * implements {@code Comparable<X>} itself: an explicit implementation needs the interface in its own base list.
     */
    private List<OutputBuilder> comparableBridge(Qualification q) {
        CSharpFacts facts = CSharpContext.program().facts();
        if (!facts.nullabilityAnalysed()) return List.of();
        ParameterizedType comparable = typeInfo.interfacesImplemented().stream()
                .filter(i -> i.typeInfo() != null && "java.lang.Comparable".equals(i.typeInfo().fullyQualifiedName())
                             && i.parameters().size() == 1)
                .findFirst().orElse(null);
        if (comparable == null) return List.of();
        ParameterizedType compared = comparable.parameters().getFirst();
        if (compared.typeInfo() == null || compared.isTypeParameter() || compared.arrays() != 0
            || CSharpTypeName.valueReference(compared)) return List.of();
        // a struct's CompareTo(T) is the interface's, which has no T? (CSharpStructs)
        if (CSharpContext.program().struct(compared.typeInfo())) return List.of();
        return typeInfo.methods().stream()
                .filter(m -> "compareTo".equals(m.name()) && m.parameters().size() == 1 && !m.isStatic()
                             && m.parameters().getFirst().parameterizedType().equals(compared)
                             && facts.nullable(m.parameters().getFirst()) != NullableState.NULLABLE)
                .findFirst()
                .map(m -> {
                    String type = CSharpTypeName.of(compared, q);
                    CSharpContext.using("System");
                    return List.<OutputBuilder>of(new OutputBuilderImpl().add(new TextImpl("int IComparable<" + type
                            + ">.CompareTo(" + type + "? other) => CompareTo(other!);")));
                })
                .orElse(List.of());
    }

    /** The adapter of an interface's own method takes the analysis's verdict on a declared type that is no type parameter. */
    private boolean verdictInAdapter(MethodInfo sam, ParameterizedType declared) {
        return sam.typeInfo().equals(typeInfo) && !declared.isTypeParameter();
    }

    /** {@code bool Test(Solution_ arg0, object arg1);}: the library's method the interface has as its own. */
    private OutputBuilder librarySingleAbstractMethod(Qualification q) {
        Signature signature = signature(CstSupertypes.singleAbstractMethod(typeInfo), q);
        return new OutputBuilderImpl().add(new TextImpl(CSharpTypeName.of(signature.result(), q) + " "
                                                        + signature.member() + ";"));
    }

    /** The one abstract method as the interface has it: its arguments substituted, its C# name. */
    private record Signature(List<ParameterizedType> parameters, ParameterizedType result, List<String> parameterTypes,
                             List<String> names, String member) {
    }

    private Signature signature(MethodInfo sam, Qualification q) {
        // a method of a generic super-interface, Listener<T>.onEvent(T), is the interface's with its arguments
        ParameterizedType asSeen = sam.typeInfo().equals(typeInfo) ? null
                : CstSupertypes.asSeen(typeInfo, sam.typeInfo());
        Map<TypeParameter, ParameterizedType> map = asSeen == null ? Map.of() : CstSupertypes.typeArguments(asSeen);
        List<ParameterizedType> samParameters = sam.parameters().stream().map(p -> CstSupertypes.substituteDroppingWildcards(p.parameterizedType(), map))
                .toList();
        ParameterizedType samReturn = CstSupertypes.substituteDroppingWildcards(sam.returnType(), map);
        // the interface's own method is declared with the analysis's verdicts, string? GetBytecode(string, string?):
        // the adapter implements it with the same ones (CS8767, CS8766). Not a type parameter: Func<.., A?, ..> would
        // move the one mismatch at the adapter to every lambda and method group converted to it (CS8622, CS8620)
        CSharpFacts facts = CSharpContext.program().facts();
        List<NullableState> states = sam.parameters().stream()
                .map(p -> verdictInAdapter(sam, p.parameterizedType()) ? facts.nullable(p) : NullableState.UNSPECIFIED)
                .toList();
        List<String> parameterTypes = IntStream.range(0, samParameters.size()).mapToObj(i -> CSharpTypeName.withNullable(
                samParameters.get(i), CSharpTypeName.typeArgument(samParameters.get(i), q), states.get(i)).toString()).toList();
        List<String> names = sam.parameters().stream().map(p -> CSharpNames.name(p.name())).toList();
        String parameters = IntStream.range(0, names.size())
                .mapToObj(i -> CSharpTypeName.withNullable(samParameters.get(i), CSharpTypeName.type(samParameters.get(i), q),
                        states.get(i)) + " " + names.get(i))
                .collect(Collectors.joining(", "));
        // a method that is a property is implemented as one; a library's, BiPredicate.test, is the interface's Test
        String property = CSharpContext.program().computedProperty(sam);
        // a declared property's get accessor (maddi#239), IBlogger<T>'s IList<string> Messages { get; }
        PropertyInfo declared = property == null ? CSharpContext.program().declaredProperty(sam) : null;
        if (declared != null && declared.kind() == PropertyInfo.Kind.PROPERTY && declared.roleOf(sam) == PropertyInfo.Role.GET) {
            property = CSharpNames.name(declared.name());
        }
        String name = CSharpNames.translated(sam.typeInfo()) ? CSharpNames.method(sam) : CSharpNames.pascal(sam.name());
        String member = property != null ? property : name + "(" + parameters + ")";
        return new Signature(samParameters, samReturn, parameterTypes, names, member);
    }

    /** The record's canonical constructor, compact or not, when written; null when C#'s positional one serves. */
    private MethodInfo canonicalConstructor(List<FieldInfo> components) {
        return typeInfo.constructors().stream().filter(c -> !c.isSynthetic() && c.parameters().size() == components.size())
                .filter(c -> IntStream.range(0, components.size()).allMatch(i ->
                        c.parameters().get(i).parameterizedType().equals(components.get(i).type())))
                .filter(c -> c.methodBody() != null && c.methodBody().statements().stream().anyMatch(s -> !s.isSynthetic())
                             || c.methodType().isCompactConstructor())
                .findFirst().orElse(null);
    }

    /**
     * A record's accessor that implements an interface's method, {@code T response()}, is the property in C#: the
     * interface's method is implemented explicitly, {@code T IBatchItemResult<T>.Response() => Response;}.
     */
    private List<OutputBuilder> accessorImplementations(List<FieldInfo> components, Qualification q) {
        List<OutputBuilder> out = new ArrayList<>();
        for (ParameterizedType i : typeInfo.interfacesImplemented()) {
            TypeInfo iface = i.typeInfo();
            if (iface == null || !CSharpNames.translated(iface)) continue;
            Map<TypeParameter, ParameterizedType> map = CstSupertypes.typeArguments(i);
            for (MethodInfo m : iface.methods()) {
                if (m.isStatic() || !m.isAbstract() || !m.parameters().isEmpty()) continue;
                components.stream().filter(f -> f.name().equals(m.name())).findFirst().ifPresent(f ->
                        out.add(new OutputBuilderImpl().add(new TextImpl(CSharpTypeName.of(CstSupertypes.substituteDroppingWildcards(m.returnType(), map), q)
                                + " " + CSharpTypeName.of(i, q) + "." + CSharpNames.method(m) + "() => "
                                + CSharpNames.field(f) + ";"))));
            }
        }
        return out;
    }

    /** A static property whose accessors C# declares in the type's companion class. */
    private static boolean inCompanion(PropertyInfo p) {
        return p.isStatic() && p.accessors().values().stream().anyMatch(CSharpNames::inCompanion);
    }

    /**
     * The static members of a generic type, in a non-generic static class of the same name beside it
     * ({@link CSharpNames#hasCompanion}): {@code public static class Response { public static Response<T> From<T>(T
     * content) => …; }}, which {@code Response.From(x)} calls, as Java does.
     */
    private OutputBuilder companion(Qualification q, MethodPrinterFactory methodPrinterFactory,
                                    FieldPrinterFactory fieldPrinterFactory) {
        String access = typeAccess();
        return new OutputBuilderImpl()
                .add(new TextImpl((access == null ? "" : access + " ") + "static class " + CSharpNames.type(typeInfo)))
                .add(SpaceEnum.ONE).add(CSharpStatementPrinter.braces(companionMembers(q, methodPrinterFactory,
                        fieldPrinterFactory)));
    }

    private List<OutputBuilder> companionMembers(Qualification q, MethodPrinterFactory methodPrinterFactory,
                                                 FieldPrinterFactory fieldPrinterFactory) {
        TypeInfo previous = CSharpContext.companion();
        CSharpContext.companion(typeInfo);
        try {
            List<OutputBuilder> members = new ArrayList<>();
            typeInfo.fields().stream().filter(CSharpNames::inCompanion)
                    .forEach(f -> members.add(fieldPrinterFactory.create(f, formatter2).print(q, false)));
            // a static property, as a property: its accessors are no methods of their own (MessagePack's generated
            // static ReadOnlySpan<byte> Name0 => ... of a generic formatter)
            CSharpContext.program().declaredProperties(typeInfo).stream().filter(CSharpTypePrinter::inCompanion)
                    .forEach(p -> members.add(CSharpPropertyPrinter.print(p, q)));
            Stream.concat(typeInfo.constructors().stream(), typeInfo.methods().stream())
                    .filter(m -> CSharpNames.inCompanion(m) && CSharpContext.program().declaredProperty(m) == null)
                    .forEach(m -> members.add(methodPrinterFactory.create(typeInfo, m, formatter2).print(q)));
            return members.stream().filter(m -> !m.isEmpty()).toList();
        } finally {
            CSharpContext.companion(previous);
        }
    }

    /**
     * An interface's companion and its wildcard interface have the same name, {@code ITupleLifecycle}: one interface,
     * which C# lets have static members, {@code ITupleLifecycle.OfLeft(…)} as the companion's. A self-bounded
     * interface's too ({@code Impacter<G extends Grade<G>>}): two declarations of the name are CS0102. Only a
     * non-generic wildcard interface: one that keeps type parameters, {@code INotification<Solution_, ChangeEvent_>},
     * has an arity of its own, and C# reaches its statics through a constructed type only (CS0305); the companion is
     * the static class beside it.
     */
    private boolean companionInWildcardInterface() {
        return typeInfo.isInterface() && CSharpNames.hasCompanion(typeInfo) && CSharpWildcardInterfaces.has(typeInfo)
               && CSharpWildcardInterfaces.removed(typeInfo).size() == typeInfo.typeParameters().size();
    }

    /**
     * Java lets a method implement an interface's method with a narrower return type, {@code Failure
     * withGuardrailClass(…)} for {@code IFailure withGuardrailClass(…)}; C# does not, for an interface. The interface's
     * method is implemented explicitly, and calls the method: {@code IFailure IFailure.WithGuardrailClass(Type g) =>
     * WithGuardrailClass(g);}.
     */
    private List<OutputBuilder> covariantImplementations(Qualification q) {
        List<OutputBuilder> out = new ArrayList<>();
        Set<TypeInfo> seen = new HashSet<>();
        for (ParameterizedType i : typeInfo.interfacesImplemented()) {
            covariantImplementations(i, Map.of(), seen, out, q);
        }
        return out;
    }

    private void covariantImplementations(ParameterizedType i, Map<TypeParameter, ParameterizedType> outer,
                                          Set<TypeInfo> seen, List<OutputBuilder> out, Qualification q) {
        TypeInfo iface = i.typeInfo();
        if (iface == null || !CSharpNames.translated(iface) || !seen.add(iface)) return;
        ParameterizedType implemented = CstSupertypes.substituteDroppingWildcards(i, outer);
        Map<TypeParameter, ParameterizedType> map = CstSupertypes.typeArguments(implemented);
        for (MethodInfo m : iface.methods()) {
            if (m.isStatic() || !m.typeParameters().isEmpty() || m.isSynthetic() || CSharpWildcards.mayCapture(m)) continue;
            MethodInfo own = typeInfo.methods().stream()
                    .filter(o -> !o.isStatic() && !o.isSynthetic() && o != m && o.overrides().contains(m))
                    .findFirst().orElse(null);
            if (own == null || own.typeInfo().typeNature().isRecord() && CstQueries.isRecordAccessor(own)) continue;
            ParameterizedType declared = CstSupertypes.substituteDroppingWildcards(m.returnType(), map);
            CSharpType plain = CSharpTypeName.type(declared, q);
            if (plain.equals(CSharpTypeName.type(own.returnType(), q))) continue;
            // the interface's member is declared with the analysis's verdict, ISwitchOnCandidate? Recognize(..): the
            // bridge implements it with the same one (CS8603, CS8766); not a type parameter's, as the lambda adapter
            CSharpType returnType = m.returnType().isTypeParameter() ? plain
                    : CSharpTypeName.withNullable(declared, plain, CSharpContext.program().facts().nullable(m));
            CSharpForwarding member = new CSharpForwarding(CSharpNames.method(m));
            for (int k = 0; k < own.parameters().size(); k++) {
                String name = CSharpNames.name(own.parameters().get(k).name());
                member.parameter(CSharpTypeName.of(CstSupertypes.substituteDroppingWildcards(
                        m.parameters().get(k).parameterizedType(), map), q), name, name);
            }
            String group = delegateMember(declared, own.returnType());
            out.add(CSharpForwarding.line(returnType + " " + CSharpTypeName.of(implemented, q) + "." + member.signature()
                    + " => " + member.call(CSharpNames.method(own)) + (group == null ? "" : "." + group) + ";"));
        }
        for (ParameterizedType sup : iface.interfacesImplemented()) {
            covariantImplementations(sup, map, seen, out, q);
        }
    }

    /**
     * The member of a program interface that implements a delegate's method, where the interface's method returns the
     * delegate and the override the interface: Java's {@code UniConstraintCollectorAccumulator<A> accumulator()} for
     * {@code BiFunction<ResultContainer_, A, Runnable> accumulator()}, which C#'s interface cannot extend, is its
     * method group, {@code Accumulator().Apply}. Null otherwise.
     */
    private static String delegateMember(ParameterizedType expected, ParameterizedType returned) {
        TypeInfo delegate = expected.typeInfo();
        TypeInfo own = returned.typeInfo();
        if (delegate == null || own == null || expected.arrays() != 0 || returned.arrays() != 0 || !own.isInterface()
            || !CSharpNames.translated(own) || CSharpContext.program().delegate(own)
            || !(CSharpTypeName.libraryDelegate(delegate) || CSharpNames.translated(delegate)
                 && CSharpContext.program().delegate(delegate))) {
            return null;
        }
        MethodInfo sam = CstSupertypes.singleAbstractMethod(delegate);
        if (sam == null) return null;
        return Stream.concat(Stream.of(own), own.recursiveSuperTypeStream())
                .filter(CSharpNames::translated)
                .flatMap(t -> t.methods().stream())
                .filter(mm -> !mm.isStatic() && mm.overrides().contains(sam))
                .map(CSharpNames::method).findFirst().orElse(null);
    }

    /**
     * An abstract Java class may leave an interface's method to its subclasses; C# makes it say so:
     * {@code public abstract Response<List<Embedding>> EmbedAll(List<TextSegment> textSegments);}.
     */
    private List<OutputBuilder> abstractRedeclarations(Qualification q) {
        List<OutputBuilder> out = new ArrayList<>();
        Set<String> declared = new HashSet<>();
        for (CSharpHierarchy.LeftAbstract raw : CSharpHierarchy.leftAbstract(typeInfo)) {
            CSharpHierarchy.LeftAbstract left = erasedRaw(raw);
            MethodInfo m = left.method();
            String property = CSharpContext.program().computedProperty(m);
            if (property != null) {
                // the interface's property, left to the subclasses
                if (declared.add(property)) {
                    ParameterizedType returned = CstSupertypes.substituteDroppingWildcards(m.returnType(), left.typeArguments());
                    // an enum's or a struct's result that may be null is the family's X? (CSharpValueNulls)
                    CSharpType type = CSharpValueNulls.declared(CSharpNames.translated(m.typeInfo())
                                                            && CSharpValueNulls.nullable(m), returned, CSharpTypeName.type(returned, q));
                    out.add(new OutputBuilderImpl().add(new TextImpl("public abstract " + type + " " + property
                            + " { get; }")));
                }
                continue;
            }
            // a compatibility interface's member is Java's name in PascalCase: IJavaIterator's HasNext()
            // a library interface's is the mapping's override name, Closeable's close() IDisposable's Dispose()
            String overrideName = CSharpNames.translated(m.typeInfo()) ? null : CSharpContext.libraries().overrideNameOf(m);
            String name = CSharpNames.translated(m.typeInfo()) ? CSharpNames.method(m)
                    : overrideName != null ? overrideName : CSharpNames.pascal(m.name());
            // nullable where an override's result is (FamilyFacts): S? Next() of an iterator that may give null
            ParameterizedType returned = CstSupertypes.substituteDroppingWildcards(m.returnType(), left.typeArguments());
            CSharpType returnType = CSharpTypeName.withNullable(returned, CSharpTypeName.type(returned, q),
                    CSharpContext.program().facts().nullable(m));
            // an enum's or a struct's result that may be null is the family's X? (CSharpValueNulls)
            if (CSharpNames.translated(m.typeInfo())) {
                returnType = CSharpValueNulls.declared(CSharpValueNulls.nullable(m), returned, returnType);
            }
            CSharpForwarding member = new CSharpForwarding(name);
            for (int k = 0; k < m.parameters().size(); k++) {
                ParameterizedType parameterType = CstSupertypes.substituteDroppingWildcards(
                        m.parameters().get(k).parameterizedType(), left.typeArguments());
                // an unbounded parameter of a raw interface: object, as the raw interface is printed
                String type = rawUnbounded(parameterType, m) ? "object" + "[]".repeat(parameterType.arrays())
                        : CSharpTypeName.of(parameterType, q);
                String pn = CSharpNames.name(m.parameters().get(k).name());
                member.parameter(type, pn, pn);
            }
            if (declared.add(member.key())) {
                out.add(CSharpForwarding.line("public abstract " + returnType + " " + member.signature() + ";"));
            }
        }
        return out;
    }

    /**
     * A method left abstract from an interface the class implements raw, {@code implements RequestCallBack} of a
     * {@code RequestCallBack<T extends Response>}: C# has the interface as {@code IRequestCallBack<Response>}, so its
     * type parameters are their erased bounds in the redeclaration too, {@code OnResponse(Response response)}, not
     * {@code T}, which is not in scope (nacos's AbstractRequestCallBack, CS0246).
     */
    private static CSharpHierarchy.LeftAbstract erasedRaw(CSharpHierarchy.LeftAbstract left) {
        List<TypeParameter> own = left.method().typeInfo().typeParameters();
        if (own.isEmpty() || own.stream().allMatch(left.typeArguments()::containsKey)) return left;
        Map<TypeParameter, ParameterizedType> completed = new HashMap<>(left.typeArguments());
        for (TypeParameter tp : own) {
            if (completed.containsKey(tp)) continue;
            ParameterizedType bound = tp.typeBounds().stream().filter(b -> !b.isJavaLangObject()).findFirst().orElse(null);
            if (bound != null && bound.typeInfo() != null && !bound.isTypeParameter()) completed.put(tp, bound.erased());
        }
        return new CSharpHierarchy.LeftAbstract(left.method(), completed);
    }

    /** A type parameter of the method's interface that no type argument replaced: an unbounded one of a raw interface. */
    private static boolean rawUnbounded(ParameterizedType t, MethodInfo m) {
        return t.isTypeParameter() && m.typeInfo().typeParameters().contains(t.typeParameter());
    }

    // ---------------------------------------------------------------- helpers

    /**
     * The no-arg, empty-body constructor, the only one of its type, that C# gives the class by default (an enum's
     * constructor is private, and a C# enum has none).
     */
    static boolean isImplicitDefaultConstructor(MethodInfo c) {
        TypeInfo owner = c.typeInfo();
        return c.parameters().isEmpty() && emptyBody(c)
               && owner.constructors().stream().filter(x -> !x.isSynthetic()).count() == 1
               && (c.access() == null || c.access().isPublic() || owner.typeNature().isEnum()
                   || c.access().isPackage() && !owner.isPubliclyAccessible());
    }

    /** No statements; {@code Block.isEmpty()} is about the empty-block placeholder, not a written {@code { }}. */
    private static boolean emptyBody(MethodInfo m) {
        return m.methodBody() == null || m.methodBody().statements().stream().allMatch(s -> s.isSynthetic());
    }

    /** A class declared in a method body. */
    private static boolean isLocal(TypeInfo typeInfo) {
        return !typeInfo.isPrimaryType() && typeInfo.enclosingMethod() != null;
    }
}
