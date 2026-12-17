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
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.codelaser.maddi.cst.api.expression.AnnotationExpression;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.type.ParameterizedType;

/**
 * The library mappings of a translation, in order: the first that answers wins. A client puts its own overrides in
 * front, and leaves out the mapping of a library it does not want translated; the JDK's is normally last.
 * <p>
 * The printer has options of its own per library ({@link #OPTIONS}), the first the default:
 * <ul>
 *   <li>{@code slf4j}: {@code ms-logging} (Microsoft.Extensions.Logging's ILogger), {@code serilog};</li>
 *   <li>{@code jackson}: {@code system-text-json}, {@code newtonsoft} (Json.NET);</li>
 *   <li>{@code micrometer}: {@code system-diagnostics-metrics}, through the compatibility library's registry;</li>
 *   <li>{@code jaxb}: {@code xml-serialization}, System.Xml.Serialization's XmlSerializer;</li>
 *   <li>{@code junit}: {@code none}, as a program without its tests needs no test library; {@code xunit}, JUnit 5's
 *   tests as xUnit's;</li>
 *   <li>{@code lists}: {@code list}, Java's List as C#'s concrete List; {@code ilist}, as its interface IList (sharpen's
 *   choice);</li>
 *   <li>{@code sets}: {@code iset}, Java's Set as C#'s ISet; {@code icollection}, as ICollection (sharpen's choice);</li>
 *   <li>{@code iterators}: {@code ijavaiterator}, Java's Iterator as the compatibility library's IJavaIterator;
 *   {@code ienumerator}, as .NET's IEnumerator (sharpen's choice);</li>
 *   <li>{@code jdk}: {@code bcl}, the BCL with the compatibility library where Java's behaviour differs.</li>
 * </ul>
 * Option {@code none} leaves a library untranslated. {@link #choose} picks options, {@code slf4j=serilog,jackson=none}.
 */
public final class CSharpLibraries implements LibraryMapping {

    /** Library → option → the mappings of that option, the first option the default; in the order they are asked. */
    public static final Map<String, Map<String, Supplier<List<LibraryMapping>>>> OPTIONS = options();

    private static Map<String, Map<String, Supplier<List<LibraryMapping>>>> options() {
        Map<String, Map<String, Supplier<List<LibraryMapping>>>> options = new LinkedHashMap<>();
        Map<String, Supplier<List<LibraryMapping>>> slf4j = new LinkedHashMap<>();
        slf4j.put("ms-logging", () -> List.of(CSharpMappingFile.resource("slf4j-ms-logging.csmap")));
        slf4j.put("serilog", () -> List.of(CSharpMappingFile.resource("slf4j-serilog.csmap")));
        options.put("slf4j", slf4j);
        Map<String, Supplier<List<LibraryMapping>>> jackson = new LinkedHashMap<>();
        jackson.put("system-text-json", () -> List.of(JacksonAttributes.INSTANCE,
                CSharpMappingFile.resource("jackson-system-text-json.csmap")));
        jackson.put("newtonsoft", () -> List.of(CSharpMappingFile.resource("jackson-newtonsoft.csmap")));
        options.put("jackson", jackson);
        options.put("micrometer", Map.of("system-diagnostics-metrics",
                () -> List.of(CSharpMappingFile.resource("micrometer-system-diagnostics-metrics.csmap"))));
        options.put("jaxb", Map.of("xml-serialization", () -> List.of(JaxbXmlSerialization.INSTANCE,
                CSharpMappingFile.resource("jaxb-xml-serialization.csmap"))));
        // the tests' library, which only a translation that has tests references
        Map<String, Supplier<List<LibraryMapping>>> junit = new LinkedHashMap<>();
        junit.put("none", List::of);
        junit.put("xunit", () -> List.of(JUnitXunit.INSTANCE, CSharpMappingFile.resource("junit-xunit.csmap")));
        options.put("junit", junit);
        // Java's List: C#'s concrete List, or its interface IList (in front of the JDK's mapping)
        Map<String, Supplier<List<LibraryMapping>>> lists = new LinkedHashMap<>();
        lists.put("list", List::of);
        lists.put("ilist", () -> List.of(CSharpMappingFile.resource("jdk-ilist.csmap")));
        options.put("lists", lists);
        // Java's Set: C#'s ISet, or ICollection (in front of the JDK's mapping)
        Map<String, Supplier<List<LibraryMapping>>> sets = new LinkedHashMap<>();
        sets.put("iset", List::of);
        sets.put("icollection", () -> List.of(CSharpMappingFile.resource("jdk-icollection.csmap")));
        options.put("sets", sets);
        // Java's Iterator: the compatibility library's IJavaIterator, or .NET's IEnumerator (in front of the JDK's)
        Map<String, Supplier<List<LibraryMapping>>> iterators = new LinkedHashMap<>();
        iterators.put("ijavaiterator", List::of);
        iterators.put("ienumerator", () -> List.of(CSharpMappingFile.resource("jdk-ienumerator.csmap")));
        options.put("iterators", iterators);
        options.put("jdk", Map.of("bcl", () -> List.of(CSharpBcl.JDK)));
        return Collections.unmodifiableMap(options);
    }

    /** The default option of every library. */
    public static final CSharpLibraries DEFAULT = choose(Map.of());

    /**
     * The printer's mappings with {@code choices}, library → option; a library not chosen has its default option,
     * {@code none} leaves it out.
     */
    public static CSharpLibraries choose(Map<String, String> choices) {
        for (String library : choices.keySet()) {
            if (!OPTIONS.containsKey(library)) {
                throw new IllegalArgumentException("no library " + library + "; there are " + OPTIONS.keySet());
            }
        }
        List<LibraryMapping> mappings = new ArrayList<>();
        OPTIONS.forEach((library, options) -> {
            String option = choices.getOrDefault(library, options.keySet().iterator().next());
            if ("none".equals(option)) return;
            Supplier<List<LibraryMapping>> chosen = options.get(option);
            if (chosen == null) {
                throw new IllegalArgumentException("no option " + option + " for " + library + "; there are "
                                                   + options.keySet() + " and none");
            }
            mappings.addAll(chosen.get());
        });
        return new CSharpLibraries(mappings);
    }

    /** {@link #choose} from {@code slf4j=serilog,jackson=none}; blank for the defaults. */
    public static CSharpLibraries choose(String choices) {
        Map<String, String> map = new LinkedHashMap<>();
        for (String choice : choices.split(",")) {
            if (choice.isBlank()) continue;
            String[] kv = choice.strip().split("=", 2);
            if (kv.length != 2) throw new IllegalArgumentException("expected library=option, not " + choice);
            map.put(kv[0].strip(), kv[1].strip());
        }
        return choose(map);
    }

    private final List<LibraryMapping> mappings;
    private final Set<String> typeNames;
    private final Set<String> ambiguous;

    public CSharpLibraries(List<LibraryMapping> mappings) {
        this.mappings = List.copyOf(mappings);
        Set<String> names = new HashSet<>();
        this.mappings.forEach(m -> names.addAll(m.typeNames()));
        this.typeNames = Set.copyOf(names);
        Map<String, Set<String>> namespaces = new HashMap<>();
        this.mappings.forEach(m -> m.typeNamespaces().forEach((name, ns) ->
                namespaces.computeIfAbsent(name, k -> new HashSet<>()).addAll(ns)));
        this.ambiguous = namespaces.entrySet().stream().filter(e -> e.getValue().size() > 1).map(Map.Entry::getKey)
                .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * The mappings write types of this simple name in two namespaces: the compatibility library's
     * {@code ByteArrayOutputStream} and a project's own. Where both usings are in scope C# finds the name ambiguous
     * (CS0104), so a mapped type of this name is written qualified.
     */
    public boolean ambiguous(String simpleName) {
        return ambiguous.contains(simpleName);
    }

    /** These mappings, with {@code first} in front of them: its answers win. */
    @SuppressWarnings("unused") // kept: a project's own mapping in front of the defaults; --translate does not expose it yet
    public CSharpLibraries withFirst(LibraryMapping first) {
        return new CSharpLibraries(Stream.concat(Stream.of(first), mappings.stream())
                .toList());
    }

    @Override
    public boolean excludes(TypeInfo primaryType) {
        for (LibraryMapping m : mappings) {
            if (m.excludes(primaryType)) return true;
        }
        return false;
    }

    /**
     * The JDK member keys whose C# rule maddi chooses per call, in code rather than in {@code jdk-bcl.csmap}
     * ({@code java.util.Arrays.asList/1}): mapped by maddi as much as that file's rows are.
     */
    public static Set<String> jdkChooserKeys() {
        return CSharpBcl.chooserKeys();
    }

    @Override
    public String condition(MethodInfo method) {
        return first(m -> m.condition(method));
    }

    @Override
    public int[] parameterOrder(MethodInfo method) {
        return first(m -> m.parameterOrder(method));
    }

    @Override
    public boolean removes(FieldInfo field) {
        for (LibraryMapping m : mappings) {
            if (m.removes(field)) return true;
        }
        return false;
    }

    @Override
    public String renamed(MethodInfo method) {
        return first(m -> m.renamed(method));
    }

    @Override
    public String renamed(TypeInfo typeInfo) {
        return first(m -> m.renamed(typeInfo));
    }

    @Override
    public boolean hoists(TypeInfo typeInfo) {
        for (LibraryMapping m : mappings) {
            if (m.hoists(typeInfo)) return true;
        }
        return false;
    }

    @Override
    public boolean removes(MethodInfo method) {
        for (LibraryMapping m : mappings) {
            if (m.removes(method)) return true;
        }
        return false;
    }

    @Override
    public boolean requiresPublic(TypeInfo typeInfo) {
        return mappings.stream().anyMatch(m -> m.requiresPublic(typeInfo));
    }

    @Override
    public boolean requiresPublic(MethodInfo method) {
        return mappings.stream().anyMatch(m -> m.requiresPublic(method));
    }

    @Override
    public boolean ignoresInterface(TypeInfo libraryInterface) {
        for (LibraryMapping m : mappings) {
            if (m.ignoresInterface(libraryInterface)) return true;
        }
        return false;
    }

    @Override
    public String id() {
        return String.join(",", mappings.stream().map(LibraryMapping::id).distinct().toList());
    }

    private <T> T first(Function<LibraryMapping, T> ask) {
        return mappings.stream().map(ask).filter(Objects::nonNull).findFirst().orElse(null);
    }

    @Override
    public String namespace(String packageName) {
        return first(m -> m.namespace(packageName));
    }

    @Override
    public TypeMapping type(TypeInfo typeInfo) {
        return first(m -> m.type(typeInfo));
    }

    /** The first rule; one with only a statement template is completed by the next one's value template. */
    @Override
    public Rule call(MethodInfo method, MethodCall call) {
        return firstRule(m -> m.call(method, call));
    }

    @Override
    public Rule constructor(MethodInfo constructor) {
        return firstRule(m -> m.constructor(constructor));
    }

    private Rule firstRule(Function<LibraryMapping, Rule> ask) {
        Rule statementOnly = null;
        for (LibraryMapping m : mappings) {
            Rule rule = ask.apply(m);
            if (rule == null) continue;
            if (statementOnly == null) {
                if (rule.value() != null) return rule;
                statementOnly = rule;
            } else if (rule.value() != null) {
                Set<String> namespaces = new LinkedHashSet<>(statementOnly.namespaces());
                namespaces.addAll(rule.namespaces());
                return new Rule(rule.value(), statementOnly.statement(), List.copyOf(namespaces), rule.nullableResult());
            }
        }
        return statementOnly;
    }

    @Override
    public CodeMapping field(FieldInfo fieldInfo) {
        // a field's row that names its library's C# type of the owner is written for that type: where another
        // library's type is the one in use (sharpen's iText CRLReason, not JavaCompat's JavaCRLReason), that library's
        // rows, or none; a row that does not name it (File.separator's Path.DirectorySeparatorChar) fits any
        TypeMapping used = type(fieldInfo.owner());
        for (LibraryMapping m : mappings) {
            CodeMapping field = m.field(fieldInfo);
            if (field == null) continue;
            TypeMapping own = m.type(fieldInfo.owner());
            if (used != null && own != null && !(used.template().equals(own.template())
                                                 && Objects.equals(used.namespace(), own.namespace()))
                && names(field.value(), own.template())) continue;
            return field;
        }
        return null;
    }

    /** {@code value} mentions the C# type of {@code template}, its name without type arguments, as a whole word. */
    private static boolean names(String value, String template) {
        String name = template.contains("<") ? template.substring(0, template.indexOf('<')) : template;
        return Pattern.compile("(?<![\\w.])" + Pattern.quote(name) + "\\b").matcher(value).find();
    }

    @Override
    public CodeMapping pattern(ParameterizedType tested, ParameterizedType expression) {
        return first(m -> m.pattern(tested, expression));
    }

    @Override
    public AttributeMapping annotation(AnnotationExpression use, Target target,
                                       Function<Expression, String> print) {
        return first(m -> m.annotation(use, target, print));
    }

    /** Every mapping's additions, together: unlike a rule, an addition does not stand in for another. */
    @Override
    public Additions additions(TypeInfo typeInfo, Qualification q) {
        List<String> attributes = new ArrayList<>();
        List<AddedMember> members = new ArrayList<>();
        List<String> interfaces = new ArrayList<>();
        List<String> namespaces = new ArrayList<>();
        for (LibraryMapping m : mappings) {
            Additions a = m.additions(typeInfo, q);
            if (a == null) continue;
            attributes.addAll(a.attributes());
            members.addAll(a.members());
            namespaces.addAll(a.namespaces());
            interfaces.addAll(a.interfaces());
        }
        return attributes.isEmpty() && members.isEmpty() && interfaces.isEmpty() ? Additions.NONE
                : new Additions(attributes, members, namespaces, interfaces);
    }

    @Override
    public AttributeMapping memberAttributes(FieldInfo field) {
        List<String> attributes = new ArrayList<>();
        List<String> namespaces = new ArrayList<>();
        for (LibraryMapping m : mappings) {
            AttributeMapping a = m.memberAttributes(field);
            if (a == null) continue;
            attributes.addAll(a.attributes());
            namespaces.addAll(a.namespaces());
        }
        return attributes.isEmpty() ? null : new AttributeMapping(attributes, namespaces);
    }

    @Override
    public String overrideName(MethodInfo method) {
        return first(m -> m.overrideName(method));
    }

    @Override
    public String overrideNameOf(MethodInfo libraryMethod) {
        return first(m -> m.overrideNameOf(libraryMethod));
    }

    @Override
    public String overrideProperty(MethodInfo method) {
        return first(m -> m.overrideProperty(method));
    }

    /** The union of the mappings' requirements: each package and each source once, the first mapping's first. */
    @Override
    public Requirements requirements() {
        Map<String, NuGetPackage> packages = new LinkedHashMap<>();
        Map<String, Source> sources = new LinkedHashMap<>();
        for (LibraryMapping m : mappings) {
            m.requirements().packages().forEach(p -> packages.putIfAbsent(p.id(), p));
            m.requirements().sources().forEach(src -> sources.putIfAbsent(src.fileName(), src));
        }
        return new Requirements(List.copyOf(packages.values()), List.copyOf(sources.values()));
    }

    /**
     * A project file for the translated code: an SDK library on {@code targetFramework} that references the packages
     * of the mappings; its sources are the files beside it. With {@code nullable}, C#'s nullable reference types are
     * enabled ({@link CSharpFacts#nullabilityAnalysed}).
     */
    public String projectFile(String targetFramework, boolean nullable) {
        StringBuilder sb = new StringBuilder("<Project Sdk=\"Microsoft.NET.Sdk\">\n")
                .append("  <!-- generated by maddi's Java -> C# translation; libraries: ").append(id()).append(" -->\n")
                .append("  <PropertyGroup>\n")
                .append("    <TargetFramework>").append(targetFramework).append("</TargetFramework>\n")
                .append("    <Nullable>").append(nullable ? "enable" : "disable").append("</Nullable>\n")
                .append("    <ImplicitUsings>disable</ImplicitUsings>\n");
        List<NuGetPackage> packages = requirements().packages();
        // a test project starts the test SDK's own Main, whatever Main methods the program has (CS0017)
        if (packages.stream().anyMatch(p -> "Microsoft.NET.Test.Sdk".equals(p.id()))) {
            sb.append("    <IsTestProject>true</IsTestProject>\n")
                    .append("    <StartupObject>AutoGeneratedProgram</StartupObject>\n");
        }
        sb.append("  </PropertyGroup>\n");
        if (!packages.isEmpty()) {
            sb.append("  <ItemGroup>\n");
            packages.forEach(p -> sb.append("    <PackageReference Include=\"").append(p.id()).append("\" Version=\"")
                    .append(p.version()).append("\" />\n"));
            sb.append("  </ItemGroup>\n");
        }
        return sb.append("</Project>\n").toString();
    }

    @Override
    public Set<String> typeNames() {
        return typeNames;
    }
}
