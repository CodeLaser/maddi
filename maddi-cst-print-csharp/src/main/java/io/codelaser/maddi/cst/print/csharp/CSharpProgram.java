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
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.stream.Stream;

import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.PropertyInfo;
import io.codelaser.maddi.cst.api.variable.FieldReference;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.info.TypeParameter;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.print.translate.CstQueries;
import io.codelaser.maddi.cst.print.translate.CstSupertypes;

/**
 * What the printer knows of the whole translated program, beyond the file it prints: computed once, before the
 * files are printed, and handed to each {@link CSharpCompilationUnitPrinter}. Without it ({@link #NONE}), every
 * decision is the one that is right whatever the other files contain. Its decisions, each with a {@link Policy}:
 * <ul>
 *   <li>a translated functional interface that no class implements and no interface extends is a C#
 *   {@code delegate}: its lambdas are plain lambdas and its calls invocations. Any other stays an interface with an
 *   adapter class for its lambdas, see {@link CSharpTypePrinter};</li>
 *   <li>a namespace segment with the name of a type, of the program or of the BCL, is plural: in C#, the namespace
 *   {@code Dev.Langchain4j.Exception} hides {@code System.Exception} from the code in {@code Dev.Langchain4j};
 *   {@code Dev.Langchain4j.Exceptions} is .NET's naming too;</li>
 *   <li>C# members are not virtual unless declared so, Java's are: a class nothing extends is {@code sealed}, and a
 *   method nothing overrides is not {@code virtual}. Code outside the program may extend a public API, which the
 *   policy can keep open.</li>
 * </ul>
 * And without a policy of their own:
 * <ul>
 *   <li>the simple names two namespaces, or the program and the BCL, declare, which are qualified
 *   ({@link #ambiguous(String)}), and the hoisted types named with their enclosing types' names
 *   ({@link #prefixedHoisted(TypeInfo)});</li>
 *   <li>the getters and setters that are properties ({@link CSharpProperties}, as {@link Accessors} has it), the
 *   collection parameters that are read-only ({@link CSharpReadOnly}), the type parameters that are a dictionary's key
 *   ({@link CSharpNotNullKeys}), with the analysis's facts;</li>
 *   <li>the methods whose {@code Class<T>} parameter becomes their type argument ({@link #typeToken}), those whose type
 *   parameters are erased ({@link #erasedGeneric}), and the bases of public types that are printed public
 *   ({@link #exposedBase});</li>
 *   <li>the package-infos, whose annotations are their packages'; and, as they are asked for, which inner classes take
 *   their enclosing instance ({@link CSharpInner}) and which type parameters are self-bounded
 *   ({@link CSharpWildcardInterfaces}).</li>
 * </ul>
 */
public final class CSharpProgram {

    /** How a translated functional interface is printed. */
    public enum FunctionalInterfaces {
        /** As a delegate where the whole program allows it, as an interface with a lambda adapter elsewhere. */
        DELEGATE_WHERE_POSSIBLE,
        /** Always as an interface with a lambda adapter. */
        ADAPTER,
    }

    /** Which classes and methods stay open for extension. */
    public enum Inheritance {
        /** The program is all the code there is: only what it extends or overrides is open. */
        CLOSED_WORLD,
        /** Also the public classes, and their public and protected methods: code outside may extend them. */
        OPEN_PUBLIC_API,
        /** Every class that Java allows to be extended, every method Java allows to be overridden. */
        OPEN,
    }

    /**
     * Getters and setters. The CST's declared properties ({@link PropertyInfo}, a C# front end's) print as properties
     * under PROPERTIES and DECLARED; PROPERTIES also makes Java's getters and setters C#'s properties where they can be
     * (see {@link CSharpProperties}); METHODS keeps every accessor a method.
     */
    public enum Accessors {
        PROPERTIES,
        DECLARED,
        METHODS,
    }

    /**
     * What Java's {@code byte} is in C#. SIGNED: {@code sbyte}, Java's type exactly, -128 to 127. UNSIGNED: C#'s
     * {@code byte}, 0 to 255, which is what .NET's APIs take ({@code Stream.Read}, {@code Encoding.GetBytes}): the
     * same bits, so code that does not depend on a byte's sign ({@code b & 0xff}, copies, equality between bytes, I/O)
     * means what it did, and code that does ({@code b < 0}, the sign extension of {@code int i = b}) does not. A
     * constant is printed as its bits, {@code (byte) -1} as {@code 255}. sharpen's {@code mapByteToSbyte(false)}, as
     * iText translates itself (CodeLaser/maddi#245); the printer does not check that the code is sign-neutral.
     */
    public enum Bytes {
        SIGNED,
        UNSIGNED,
    }

    /**
     * What a translated interface is called in C#. PREFIXED: {@code IVisitor} for {@code Visitor}, the .NET convention
     * (a name that already has the form, {@code IVisitor}, stays). AS_DECLARED: Java's name, as sharpen keeps it
     * (iText's XMP port has {@code XMPMeta}, which iText's hand-written C# uses).
     */
    public enum InterfaceNames {
        PREFIXED,
        AS_DECLARED,
    }

    /**
     * What a translated enum constant is called. PASCAL: {@code RelativeOnGradient} for {@code RELATIVE_ON_GRADIENT},
     * the .NET convention. AS_DECLARED: Java's name, as sharpen keeps it (itext-dotnet's API).
     */
    public enum EnumConstants {
        PASCAL,
        AS_DECLARED,
    }

    /**
     * What a reference to a type that C# has as a value type is: a translated enum that is a C# enum, or a JDK type the
     * BCL mapping makes a struct ({@code Date}'s {@code DateTime}). NULLABLE: {@code OffsetType?}, {@code DateTime?},
     * as a Java reference may be null. VALUE: the value type itself, as sharpen has it (itext-dotnet's API); Java code
     * that gives one null does not compile. A boxed primitive ({@code Integer}, {@code int?}) is nullable either way.
     */
    public enum ValueReferences {
        NULLABLE,
        VALUE,
    }

    /**
     * What the program is. JAVA: Java code translated to C#, which keeps Java's semantics where C#'s differ (a record's
     * {@code toString}, {@code Point[x=1, y=2]}). CSHARP: a C# program a C# front end read, printed back (a fragment of
     * it, as simplification's part extraction prints its new methods and records): C#'s own semantics, nothing of
     * Java's added (a record keeps C#'s ToString), and a class or record stays what the program declares it (no
     * {@link CSharpStructs}).
     */
    public enum Origin {
        JAVA,
        CSHARP,
    }

    /**
     * How the program is printed. {@code libraries}: what the libraries the program uses are in C#, see
     * {@link CSharpLibraries}; {@code facts}: what the analysis knows about the program, see {@link CSharpFacts};
     * {@code bytes}: what Java's {@code byte} is, see {@link Bytes}; {@code interfaceNames}, see {@link InterfaceNames};
     * {@code enumConstants}, see {@link EnumConstants}; {@code valueReferences}, see {@link ValueReferences};
     * {@code origin}, see {@link Origin}.
     */
    public record Policy(FunctionalInterfaces functionalInterfaces, Inheritance inheritance, CSharpLibraries libraries,
                         Accessors accessors, CSharpFacts facts, Bytes bytes, InterfaceNames interfaceNames,
                         EnumConstants enumConstants, ValueReferences valueReferences, Origin origin) {
        public static final Policy DEFAULT = new Policy(FunctionalInterfaces.DELEGATE_WHERE_POSSIBLE,
                Inheritance.CLOSED_WORLD, CSharpLibraries.DEFAULT, Accessors.PROPERTIES, CSharpFacts.STORED);

        public Policy(FunctionalInterfaces functionalInterfaces, Inheritance inheritance, CSharpLibraries libraries,
                      Accessors accessors, CSharpFacts facts) {
            this(functionalInterfaces, inheritance, libraries, accessors, facts, Bytes.SIGNED);
        }

        public Policy(FunctionalInterfaces functionalInterfaces, Inheritance inheritance, CSharpLibraries libraries,
                      Accessors accessors, CSharpFacts facts, Bytes bytes) {
            this(functionalInterfaces, inheritance, libraries, accessors, facts, bytes, InterfaceNames.PREFIXED,
                    EnumConstants.PASCAL, ValueReferences.NULLABLE, Origin.JAVA);
        }

        @SuppressWarnings("unused") // kept: the printer's configuration API; --translate does not expose it yet
        public Policy(FunctionalInterfaces functionalInterfaces, Inheritance inheritance) {
            this(functionalInterfaces, inheritance, CSharpLibraries.DEFAULT, Accessors.PROPERTIES, CSharpFacts.STORED);
        }

        @SuppressWarnings("unused") // kept: the printer's configuration API; --translate does not expose it yet
        public Policy withLibraries(CSharpLibraries libraries) {
            return new Policy(functionalInterfaces, inheritance, libraries, accessors, facts, bytes, interfaceNames,
                    enumConstants, valueReferences, origin);
        }

        public Policy withAccessors(Accessors accessors) {
            return new Policy(functionalInterfaces, inheritance, libraries, accessors, facts, bytes, interfaceNames,
                    enumConstants, valueReferences, origin);
        }

        public Policy withInheritance(Inheritance inheritance) {
            return new Policy(functionalInterfaces, inheritance, libraries, accessors, facts, bytes, interfaceNames,
                    enumConstants, valueReferences, origin);
        }

        public Policy withFacts(CSharpFacts facts) {
            return new Policy(functionalInterfaces, inheritance, libraries, accessors, facts, bytes, interfaceNames,
                    enumConstants, valueReferences, origin);
        }

        public Policy withBytes(Bytes bytes) {
            return new Policy(functionalInterfaces, inheritance, libraries, accessors, facts, bytes, interfaceNames,
                    enumConstants, valueReferences, origin);
        }

        public Policy withInterfaceNames(InterfaceNames interfaceNames) {
            return new Policy(functionalInterfaces, inheritance, libraries, accessors, facts, bytes, interfaceNames,
                    enumConstants, valueReferences, origin);
        }

        public Policy withEnumConstants(EnumConstants enumConstants) {
            return new Policy(functionalInterfaces, inheritance, libraries, accessors, facts, bytes, interfaceNames,
                    enumConstants, valueReferences, origin);
        }

        public Policy withValueReferences(ValueReferences valueReferences) {
            return new Policy(functionalInterfaces, inheritance, libraries, accessors, facts, bytes, interfaceNames,
                    enumConstants, valueReferences, origin);
        }

        public Policy withOrigin(Origin origin) {
            return new Policy(functionalInterfaces, inheritance, libraries, accessors, facts, bytes, interfaceNames,
                    enumConstants, valueReferences, origin);
        }
    }

    /** No knowledge of the other files: functional interfaces stay interfaces, classes and methods stay open. */
    public static final CSharpProgram NONE = new Builder().build();

    private final Set<TypeInfo> delegates;
    private final Set<TypeInfo> extended;
    private final Set<TypeInfo> bounds;
    private final Map<TypeParameter, String> variance;
    private final Set<MethodInfo> overridden;
    private final Inheritance inheritance;
    private final Map<String, String> namespaceSegments;
    private final Set<String> ambiguous;
    private final Set<TypeInfo> prefixedHoisted;
    private final Set<TypeInfo> companionNameTaken;
    private final Map<MethodInfo, Integer> typeTokens;
    private final CSharpLibraries libraries;
    private final Map<FieldInfo, CSharpProperties.Property> properties;
    private final Map<MethodInfo, String> computedProperties;
    private final Map<MethodInfo, CSharpProperties.Property> accessors;
    private final boolean declaredProperties;
    private final CSharpFacts facts;
    private final Bytes bytes;
    private final InterfaceNames interfaceNames;
    private final EnumConstants enumConstants;
    private final ValueReferences valueReferences;
    private final Origin origin;
    private final CSharpReadOnly.Analysis readOnly;
    private final Map<TypeInfo, List<MethodInfo>> referencedAs;
    private final Set<MethodInfo> erasedGenerics;
    private final Set<TypeInfo> exposedBases;
    private final Map<String, TypeInfo> packageInfos;
    private final List<TypeInfo> types;
    private final Set<TypeParameter> notNullKeys;
    private final CSharpWildcardInterfaces.Uses wildcardUses;
    private final Set<TypeInfo> structs;
    private final Set<FieldInfo> readOnlyFields;
    private final CSharpCovariantInterfaces.Analysis covariant;
    private final Map<List<ParameterizedType>, TypeInfo> linkedHashMaps;
    private final Memo memo = new Memo();

    /** The decisions as the analyses make them, one after the other; what none has made yet is the NONE program's. */
    private static final class Builder {
        Set<TypeInfo> delegates = Set.of();
        Set<TypeInfo> extended = Set.of();
        Set<TypeInfo> bounds = Set.of();
        Map<TypeParameter, String> variance = Map.of();
        Set<MethodInfo> overridden = Set.of();
        Inheritance inheritance = Inheritance.OPEN;
        Map<String, String> namespaceSegments = Map.of();
        Set<String> ambiguous = Set.of();
        Set<TypeInfo> prefixedHoisted = Set.of();
        Set<TypeInfo> companionNameTaken = Set.of();
        Map<MethodInfo, Integer> typeTokens = Map.of();
        CSharpLibraries libraries = CSharpLibraries.DEFAULT;
        CSharpProperties.Analysis properties = CSharpProperties.Analysis.NONE;
        boolean declaredProperties = true;
        CSharpFacts facts = CSharpFacts.NONE;
        Bytes bytes = Bytes.SIGNED;
        InterfaceNames interfaceNames = InterfaceNames.PREFIXED;
        EnumConstants enumConstants = EnumConstants.PASCAL;
        ValueReferences valueReferences = ValueReferences.NULLABLE;
        Origin origin = Origin.JAVA;
        CSharpReadOnly.Analysis readOnly = CSharpReadOnly.Analysis.NONE;
        Map<TypeInfo, List<MethodInfo>> referencedAs = Map.of();
        Set<MethodInfo> erasedGenerics = Set.of();
        Set<TypeInfo> exposedBases = Set.of();
        Map<String, TypeInfo> packageInfos = Map.of();
        List<TypeInfo> types = List.of();
        Set<TypeParameter> notNullKeys = Set.of();
        CSharpWildcardInterfaces.Uses wildcardUses = CSharpWildcardInterfaces.Uses.NONE;
        Set<TypeInfo> structs = Set.of();
        Set<FieldInfo> readOnlyFields = Set.of();
        CSharpCovariantInterfaces.Analysis covariant = CSharpCovariantInterfaces.Analysis.NONE;
        Map<List<ParameterizedType>, TypeInfo> linkedHashMaps = Map.of();

        CSharpProgram build() {
            return new CSharpProgram(this);
        }
    }

    private CSharpProgram(Builder b) {
        delegates = b.delegates;
        extended = b.extended;
        bounds = b.bounds;
        variance = b.variance;
        overridden = b.overridden;
        inheritance = b.inheritance;
        namespaceSegments = b.namespaceSegments;
        ambiguous = b.ambiguous;
        prefixedHoisted = b.prefixedHoisted;
        companionNameTaken = b.companionNameTaken;
        typeTokens = b.typeTokens;
        libraries = b.libraries;
        properties = b.properties.fields();
        computedProperties = b.properties.computed();
        Map<MethodInfo, CSharpProperties.Property> accessors = new HashMap<>();
        properties.values().forEach(p -> {
            accessors.put(p.getter(), p);
            if (p.setter() != null) accessors.put(p.setter(), p);
        });
        this.accessors = Map.copyOf(accessors);
        declaredProperties = b.declaredProperties;
        facts = b.facts;
        bytes = b.bytes;
        interfaceNames = b.interfaceNames;
        enumConstants = b.enumConstants;
        valueReferences = b.valueReferences;
        origin = b.origin;
        readOnly = b.readOnly;
        referencedAs = b.referencedAs;
        erasedGenerics = b.erasedGenerics;
        exposedBases = b.exposedBases;
        packageInfos = b.packageInfos;
        types = b.types;
        notNullKeys = b.notNullKeys;
        wildcardUses = b.wildcardUses;
        structs = b.structs;
        readOnlyFields = b.readOnlyFields;
        covariant = b.covariant;
        linkedHashMaps = b.linkedHashMaps;
    }

    @SuppressWarnings("unused") // kept: the analysis under the default policy, for callers outside --translate
    public static CSharpProgram analyze(Collection<TypeInfo> primaryTypes) {
        return analyze(primaryTypes, Policy.DEFAULT);
    }

    /** The facts about the program of {@code primaryTypes}: the translated code, all of it. */
    public static CSharpProgram analyze(Collection<TypeInfo> primaryTypes, Policy policy) {
        // what the policy's mappings exclude is no program type, as the printing will have it (CSharpNames.translated).
        // A print of its own: the analyses ask the printers' names in the program as far as it is known (analyzeTranslated)
        return CSharpContext.scoped(NONE, () -> {
            Builder builder = new Builder();
            builder.inheritance = policy.inheritance();
            builder.libraries = policy.libraries();
            builder.facts = policy.facts();
            builder.bytes = policy.bytes();
            builder.interfaceNames = policy.interfaceNames();
            builder.enumConstants = policy.enumConstants();
            builder.valueReferences = policy.valueReferences();
            builder.origin = policy.origin();
            builder.declaredProperties = policy.accessors() != Accessors.METHODS;
            return analyzeTranslated(primaryTypes.stream().filter(t -> !policy.libraries().excludes(t)).toList(),
                    primaryTypes.stream().filter(t -> policy.libraries().excludes(t)).toList(), policy, builder);
        });
    }

    private static CSharpProgram analyzeTranslated(Collection<TypeInfo> primaryTypes, Collection<TypeInfo> leftOut,
                                                   Policy policy, Builder b) {
        CSharpContext.program(b.build());
        List<TypeInfo> all = new ArrayList<>();
        primaryTypes.forEach(t -> all.addAll(CstQueries.allTypes(t)));
        Input input = new Input(primaryTypes, List.copyOf(all), CSharpProgramIndex.of(all),
                CSharpExtension.analyze(all, leftOut), policy);
        for (BiConsumer<Input, Builder> stage : STAGES) {
            CSharpContext.program(b.build());
            stage.accept(input, b);
        }
        return b.build();
    }

    /** What the stages start from: the program's types, primary and {@code all}, and what no other analysis changes. */
    private record Input(Collection<TypeInfo> primaryTypes, List<TypeInfo> all, CSharpProgramIndex index,
                         CSharpExtension extension, Policy policy) {
        Set<TypeInfo> delegates() {
            return policy.functionalInterfaces() == FunctionalInterfaces.ADAPTER ? Set.of() : extension.delegates();
        }

        boolean csharp() {
            return policy.origin() == Origin.CSHARP;
        }
    }

    /**
     * The analyses in their order. Each stage runs in the context of the program as the stages before it have it
     * ({@link CSharpContext#program()}), so an analysis may ask for the results of an earlier stage, and not for those of
     * its own: what it needs of its own stage is passed to it.
     */
    private static final List<BiConsumer<Input, Builder>> STAGES = List.of(
            CSharpProgram::names,
            CSharpProgram::members,
            CSharpProgram::wildcards,
            CSharpProgram::structs);

    /**
     * What C#'s names of the program's types depend on ({@link CSharpNames#type}): the delegates, the ambiguous and the
     * prefixed hoisted names.
     */
    private static void names(Input in, Builder b) {
        // a method's result is nullable where an override's is
        b.facts = FamilyFacts.of(b.facts, in.all);
        b.namespaceSegments = CSharpProgramNames.namespaceSegments(in.primaryTypes, in.all, in.policy.libraries());
        b.ambiguous = CSharpProgramNames.ambiguous(in.primaryTypes, in.policy.libraries(), in.policy.interfaceNames(),
                b.namespaceSegments);
        b.prefixedHoisted = CSharpProgramNames.prefixedHoisted(in.all);
        b.companionNameTaken = CSharpProgramNames.companionNameTaken(in.all);
        b.typeTokens = CSharpTypeTokens.analyze(in.index);
        b.delegates = in.delegates();
        b.variance = CSharpVariance.analyze(in.all, b.delegates);
    }

    /** What the members are, and which types are open: the analyses name types as the printing will ({@link #names}). */
    private static void members(Input in, Builder b) {
        b.extended = in.extension.extended();
        b.bounds = in.extension.bounds();
        b.overridden = in.extension.overridden();
        b.properties = CSharpProperties.analyze(in.index, b.overridden, b.delegates, in.policy);
        b.readOnly = CSharpReadOnly.analyze(in.index, in.policy.facts(), b.delegates);
        b.referencedAs = in.index.referencedAs();
        b.erasedGenerics = CSharpErasedGenerics.analyze(in.index);
        b.exposedBases = CSharpExposedBases.analyze(in.all, in.policy.libraries());
        b.types = in.all;
        b.packageInfos = packageInfos(in.primaryTypes);
        // only C#'s nullable context checks a dictionary's key (CS8714)
        if (in.policy.facts().nullabilityAnalysed()) b.notNullKeys = CSharpNotNullKeys.analyze(in.all);
    }

    /**
     * Which wildcards are a wildcard interface: the capture of a method's parameter asks which classes are open
     * ({@link #members}).
     */
    private static void wildcards(Input in, Builder b) {
        Set<MethodInfo> erased = b.erasedGenerics;
        Set<MethodInfo> overridden = b.overridden;
        b.wildcardUses = CSharpWildcardInterfaces.wildcarded(in.all, erased::contains);
        b.covariant = CSharpCovariantInterfaces.analyze(b.wildcardUses, m -> erased.contains(m) || overridden.contains(m));
        b.linkedHashMaps = CSharpLinkedHashMaps.analyze(in.all);
    }

    /**
     * Which classes are structs, and which fields readonly: what is open, a bound, a delegate ({@link #members}) or
     * self-bounded ({@link #wildcards}) is known. Not in a C# program: its classes, records and fields are what it
     * declares them (a record class made a struct would be copied, not shared).
     */
    private static void structs(Input in, Builder b) {
        if (in.csharp()) return;
        b.structs = CSharpStructs.analyze(in.primaryTypes, in.all);
        b.readOnlyFields = CSharpReadOnlyFields.analyze(in.all, in.policy.inheritance());
    }

    /** The {@code package-info} of each package that has one. */
    private static Map<String, TypeInfo> packageInfos(Collection<TypeInfo> primaryTypes) {
        Map<String, TypeInfo> packageInfos = new HashMap<>();
        primaryTypes.stream().filter(t -> t.typeNature().isPackageInfo())
                .forEach(t -> packageInfos.putIfAbsent(t.packageName(), t));
        return Map.copyOf(packageInfos);
    }

    /** A type printed public because a public type extends or implements it ({@link CSharpExposedBases}). */
    boolean exposedBase(TypeInfo t) {
        return exposedBases.contains(t);
    }

    /** A generic method printed with its type parameters erased ({@link CSharpErasedGenerics}). */
    boolean erasedGeneric(MethodInfo m) {
        return erasedGenerics.contains(m);
    }

    /** What the analysis knows about the program. */
    public CSharpFacts facts() {
        return facts;
    }

    /** What a translated interface is called: {@link InterfaceNames}. */
    public InterfaceNames interfaceNames() {
        return interfaceNames;
    }

    /** What a reference to a C# enum or a mapped struct is: {@link ValueReferences}. */
    public ValueReferences valueReferences() {
        return valueReferences;
    }

    /** What the program is, translated Java or C# source: {@link Origin}. */
    public Origin origin() {
        return origin;
    }

    /** What a translated enum constant is called: {@link EnumConstants}. */
    public EnumConstants enumConstants() {
        return enumConstants;
    }

    /** What Java's {@code byte} is: {@link Bytes}. */
    public Bytes bytes() {
        return bytes;
    }

    /** The parameter is a read-only collection in C# ({@link CSharpReadOnly}). */
    boolean readOnly(ParameterInfo parameter) {
        return readOnly.parameters().contains(parameter);
    }

    /** The field holds a collection read-only in C#, {@code IReadOnlyList<T>}: see {@link CSharpReadOnly}. */
    boolean readOnly(FieldInfo field) {
        return readOnly.fields().contains(field);
    }

    /** The method's result is a collection read-only in C#, {@code IReadOnlyList<T>}: see {@link CSharpReadOnly}. */
    boolean readOnly(MethodInfo method) {
        return readOnly.methods().contains(method);
    }

    /** {@code e} reads a read-only parameter or field, or calls a method with a read-only result. */
    boolean readOnly(Expression e) {
        return switch (e == null ? null : CSharpExpressionPrinter.unwrap(e)) {
            case VariableExpression ve when ve.variable() instanceof ParameterInfo p -> readOnly(p);
            case VariableExpression ve when ve.variable() instanceof FieldReference fr -> readOnly(fr.fieldInfo());
            case MethodCall mc -> readOnly(mc.methodInfo());
            case null, default -> false;
        };
    }

    /** {@code where T : notnull}: a type parameter that is, or is passed as, a dictionary's key (CSharpNotNullKeys). */
    boolean notNullKey(TypeParameter typeParameter) {
        return notNullKeys.contains(typeParameter);
    }

    /** The program's types, the nested and local ones too. */
    List<TypeInfo> types() {
        return types;
    }

    /**
     * Whether a simple name is a namespace where code of {@code current} sits: C# looks it up as a namespace inside
     * each namespace around it, so in {@code Polly.Utils}, {@code Timeout} is {@code Polly.Timeout}, and the library
     * type {@code System.Threading.Timeout} is written out (CS0234). The program's namespaces and the one it is in.
     */
    boolean namespaceInScope(String name, String current) {
        Set<String> namespaces = memo.namespaces;
        if (namespaces == null) {
            Set<String> all = new HashSet<>();
            for (TypeInfo t : types) {
                if (t.packageName() == null) continue;
                String ns = CSharpNames.namespace(t.packageName(), CSharpNames.translated(t));
                for (int i = ns.indexOf('.'); i >= 0; i = ns.indexOf('.', i + 1)) all.add(ns.substring(0, i));
                if (!ns.isEmpty()) all.add(ns);
            }
            memo.namespaces = namespaces = Set.copyOf(all);
        }
        String prefix = current;
        while (true) {
            String candidate = prefix.isEmpty() ? name : prefix + "." + name;
            if (namespaces.contains(candidate) || current.equals(candidate) || current.startsWith(candidate + ".")) return true;
            if (prefix.isEmpty()) return false;
            int dot = prefix.lastIndexOf('.');
            prefix = dot < 0 ? "" : prefix.substring(0, dot);
        }
    }

    /** The {@code package-info} of {@code packageName}, whose annotations are the package's; null without one. */
    TypeInfo packageInfo(String packageName) {
        return packageInfos.get(packageName);
    }

    /** The property that takes {@code field}'s place; null when it stays a field. */
    CSharpProperties.Property property(FieldInfo field) {
        return properties.get(field);
    }

    /** The name of the property {@code method} is, without a field: computed or abstract; null otherwise. */
    String computedProperty(MethodInfo method) {
        return computedProperties.get(method);
    }

    /** The name of the property {@code method} reads, with or without a field; null when it is a method. */
    String propertyRead(MethodInfo method) {
        // a declared property's get accessor (maddi#239): the property's name, as C# reads it
        PropertyInfo declared = declaredProperty(method);
        if (declared != null) {
            return declared.kind() == PropertyInfo.Kind.PROPERTY && declared.roleOf(method) == PropertyInfo.Role.GET
                    ? CSharpNames.name(declared.name()) : null;
        }
        CSharpProperties.Property p = accessors.get(method);
        if (p != null) return method == p.getter() ? p.name() : null;
        return computedProperties.get(method);
    }

    /** The property whose getter or setter {@code method} is; null when it is a method. */
    CSharpProperties.Property accessorOf(MethodInfo method) {
        return accessors.get(method);
    }

    /**
     * The declared property ({@link PropertyInfo}) {@code method} is an accessor of; null when it is none, or the
     * policy prints accessors as methods.
     */
    PropertyInfo declaredProperty(MethodInfo method) {
        if (!declaredProperties) return null;
        TypeInfo owner = method.typeInfo();
        return owner.hasBeenInspected() ? owner.propertyOf(method) : null;
    }

    /** The properties {@code type} declares, which print as properties; none when the policy prints methods. */
    List<PropertyInfo> declaredProperties(TypeInfo type) {
        return declaredProperties && type.hasBeenInspected() ? type.properties() : List.of();
    }

    /** The declared property {@code field} is the backing field of: an auto-property, a field-like event; or null. */
    PropertyInfo declaredBacking(FieldInfo field) {
        if (!declaredProperties) return null;
        TypeInfo owner = field.owner();
        if (!owner.hasBeenInspected()) return null;
        for (PropertyInfo p : owner.properties()) if (p.backingField() == field) return p;
        return null;
    }

    /** The library mappings of the translation. */
    public CSharpLibraries libraries() {
        return libraries;
    }

    /** The index of the method's type token parameter, which C# drops for the type argument; -1 when none. */
    public int typeToken(MethodInfo method) {
        return typeTokens.getOrDefault(method, -1);
    }

    /**
     * What the printing works out per type as it is asked for, pure functions of the program: kept with it, for all its
     * files. {@link CSharpContext#memo} has a file's own for {@link #NONE}, which knows no program.
     */
    static final class Memo {
        /** Where nulls reach C#'s value types ({@link CSharpValueNulls}), computed on first use. */
        volatile CSharpValueNulls valueNulls;
        /** Where nulls reach its references, for the keys of a map ({@link CSharpValueNulls#mayBeNullKey}). */
        volatile CSharpValueNulls referenceNulls;
        /** The boxed type arguments that hold null ({@link CSharpNullArguments}). */
        volatile CSharpNullArguments nullArguments;
        /** The maps that hold null values, the lists set while iterated ({@link CSharpCollectionUses}). */
        volatile CSharpCollectionUses collectionUses;
        /** The self-bounded type parameters of a program type ({@link CSharpWildcardInterfaces#removed}). */
        final Map<TypeInfo, List<TypeParameter>> wildcardInterfaces = new ConcurrentHashMap<>();
        /** Whether an inner class takes its enclosing instance ({@link CSharpInner#withOuter}). */
        final Map<TypeInfo, Boolean> inner = new ConcurrentHashMap<>();
        /** Whether a generic type has a companion class for its static members ({@link CSharpNames#hasCompanion}). */
        final Map<TypeInfo, Boolean> hasCompanion = new ConcurrentHashMap<>();
        /** The static members of a generic type that stay in it, beside its companion ({@link CSharpNames#inCompanion}). */
        final Map<TypeInfo, Set<Object>> staying = new ConcurrentHashMap<>();
        /** Whether an enum is a C# enum ({@link CSharpNames#simpleEnum}). */
        final Map<TypeInfo, Boolean> simpleEnum = new ConcurrentHashMap<>();
        /** The program's namespaces as printed, with their prefixes ({@link CSharpProgram#namespaceInScope}). */
        volatile Set<String> namespaces;
        /** The interface methods an abstract class redeclares ({@link CSharpHierarchy#leftAbstract}). */
        final Map<TypeInfo, List<CSharpHierarchy.LeftAbstract>> leftAbstract = new ConcurrentHashMap<>();
        /** C#'s names of the methods of named types ({@link CSharpNames#method}). */
        final Map<MethodInfo, String> methodNames = new ConcurrentHashMap<>();
        /** The openers of a type's code ({@link CSharpOpeners#sites}). */
        final Map<TypeInfo, List<CSharpOpeners.Site>> openers = new ConcurrentHashMap<>();
        /** The opener of a creation ({@link CSharpOpeners#site}). */
        final Map<io.codelaser.maddi.cst.api.expression.ConstructorCall, CSharpOpeners.Site> openerSites =
                java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());
        /** The openers of a type's calls ({@link CSharpCallOpeners#sites}). */
        final Map<TypeInfo, List<CSharpCallOpeners.Site>> callOpeners = new ConcurrentHashMap<>();
        /** The opener of a call ({@link CSharpCallOpeners#site}). */
        final Map<io.codelaser.maddi.cst.api.expression.MethodCall, CSharpCallOpeners.Site> callOpenerSites =
                java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());
    }

    Memo memo() {
        return memo;
    }

    /** A generic type beside a non-generic type of its C# name: it has no companion class ({@link CSharpProgramNames#companionNameTaken}). */
    public boolean companionNameTaken(TypeInfo typeInfo) {
        return companionNameTaken.contains(typeInfo);
    }

    /** A hoisted type whose name is prefixed with its enclosing types' names, which keeps it unique. */
    public boolean prefixedHoisted(TypeInfo typeInfo) {
        return prefixedHoisted.contains(typeInfo);
    }

    /** A type of this simple name is qualified outside its namespace. */
    public boolean ambiguous(String simpleName) {
        return ambiguous.contains(simpleName);
    }

    /** A namespace segment, in PascalCase, as printed. */
    public String namespaceSegment(String pascal) {
        return namespaceSegments.getOrDefault(pascal, pascal);
    }

    /** The type parameters of a program type that the program declares with a wildcard ({@link CSharpWildcardInterfaces#wildcarded}). */
    Set<TypeParameter> wildcarded(TypeInfo typeInfo) {
        return wildcardUses.wildcarded().getOrDefault(typeInfo, Set.of());
    }

    /** The classes whose {@code X<?>} is a covariant interface ({@link CSharpCovariantInterfaces}). */
    CSharpCovariantInterfaces.Analysis covariant() {
        return covariant;
    }

    /** The JDK type that {@code pt} prints as: LinkedHashMap for a HashMap that takes one ({@link CSharpLinkedHashMaps}). */
    TypeInfo libraryType(ParameterizedType pt) {
        TypeInfo linked = linkedHashMaps.isEmpty() || !"java.util.HashMap".equals(pt.typeInfo().fullyQualifiedName())
                ? null : linkedHashMaps.get(pt.parameters());
        return linked == null ? pt.typeInfo() : linked;
    }

    /** The members the code reaches through a wildcard of the type: a method called, a field read. */
    Set<Object> reachedThroughWildcard(TypeInfo typeInfo) {
        return wildcardUses.reached().getOrDefault(typeInfo, Set.of());
    }

    /** The methods the program's method references name as a value of the functional type. */
    List<MethodInfo> referencedAs(TypeInfo functional) {
        return referencedAs.getOrDefault(functional, List.of());
    }

    /** The member is reached through the wildcard of some type, its own or a subtype's. */
    boolean reachedThroughAnyWildcard(Object member) {
        return wildcardUses.reached().values().stream().anyMatch(s -> s.contains(member));
    }

    /** {@code typeInfo} is printed as a C# delegate. */
    public boolean delegate(TypeInfo typeInfo) {
        return delegates.contains(typeInfo);
    }

    /** A class or record of the program that C# declares as a {@code readonly struct} ({@link CSharpStructs}). */
    public boolean struct(TypeInfo typeInfo) {
        return typeInfo != null && structs.contains(typeInfo);
    }

    /**
     * A struct whose instance fields are all readonly: every detected one (it does not change after construction),
     * a declared value type when all its instance fields are final; a C# struct with a mutable field is no
     * {@code readonly struct}.
     */
    boolean readOnlyStruct(TypeInfo typeInfo) {
        return struct(typeInfo) && (!typeInfo.typeNature().isValue()
                                    || typeInfo.fields().stream().filter(f -> !f.isStatic()).allMatch(FieldInfo::isFinal));
    }

    /**
     * A field that Java does not declare final, {@code readonly} in C# ({@link CSharpReadOnlyFields}). Not of a class
     * JAXB binds: the property XmlSerializer reads it through assigns it.
     */
    boolean readOnlyField(FieldInfo field) {
        return readOnlyFields.contains(field) && !JaxbXmlSerialization.INSTANCE.bound(field.owner());
    }

    /**
     * The class bounds a type parameter somewhere in the program ({@code R extends Defaults<R>}): C# allows no
     * {@code sealed} class as a constraint (CS0701), so it is not sealed, whatever Java says.
     */
    public boolean boundsTypeParameter(TypeInfo typeInfo) {
        return bounds.contains(typeInfo);
    }

    /** The variance C# declares on a program interface's or delegate's type parameter: {@code out}, {@code in}, or null ({@link CSharpVariance}). */
    String variance(TypeParameter typeParameter) {
        return variance.get(typeParameter);
    }

    /** A class that may have subclasses: one of the program extends it, or the policy keeps it open. */
    public boolean open(TypeInfo typeInfo) {
        return switch (inheritance) {
            case OPEN -> true;
            case OPEN_PUBLIC_API -> extended.contains(typeInfo) || typeInfo.isPubliclyAccessible();
            case CLOSED_WORLD -> extended.contains(typeInfo);
        };
    }

    /** A method that may be overridden: a method of the program overrides it, or the policy keeps it open. */
    public boolean overridable(MethodInfo method) {
        return switch (inheritance) {
            case OPEN -> true;
            case OPEN_PUBLIC_API -> overridden.contains(method) || method.typeInfo().isPubliclyAccessible()
                                    && method.access() != null && (method.access().isPublic() || method.access().isProtected());
            case CLOSED_WORLD -> overridden.contains(method);
        };
    }

    /** The abstract method of a delegate type, which a call invokes. */
    boolean isInvoke(MethodInfo method) {
        return !method.isStatic() && delegate(method.typeInfo()) && method.equals(invoked(method.typeInfo()));
    }

    static MethodInfo invoked(TypeInfo delegate) {
        return CstSupertypes.singleAbstractMethod(delegate);
    }
}
