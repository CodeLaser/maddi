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

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.Collections;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.expression.AnnotationExpression;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.api.expression.StringConstant;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.type.ParameterizedType;

/**
 * A library mapping written as text, a {@code .csmap} file: what a client writes to override rules without Java, and
 * how the simpler library mappings are written. One directive per line, {@code #} starts a comment:
 * <pre>
 * mapping slf4j:ms-logging                                  the id: the library, and the option
 * type org.slf4j.Logger -> ILogger using Microsoft.Extensions.Logging
 * plain java.lang.Class -> Type using System                a generic type whose C# counterpart is not generic
 * pascal com.example.Codec -> Codec using Example.CSharp    a class whose members are the Java ones in PascalCase
 * member org.slf4j.Logger.info/1 -> $0.LogInformation($1)
 * member org.slf4j.Logger.warn/2 ?lastArgumentThrowable -> $0.LogWarning($2, $1)
 * member org.slf4j.Logger.warn/2 -> $0.LogWarning($1, $2)
 * member java.util.Deque.poll/0 ->? $0.PollFirst()         a result C# declares nullable, T?, where Java's is not
 * statement java.util.Map.put/2 -> $0.Add($1, $2)          the template for a call whose value is not used; alone,
 *                                                          the next mapping supplies the value template
 * member java.util.UUID.new/2 -> new Guid(...)              a constructor: owner.new
 * field java.lang.System.out -> Console.Out using System
 * type V3.MessagePack.ExtensionHeader -> V3::MessagePack.ExtensionHeader using extern alias V3
 *                                                          a type of an assembly referenced under an extern alias
 * override java.lang.AutoCloseable.close/0 -> Dispose       the name of a translated method that overrides it
 * property java.lang.Throwable.getMessage/0 -> Message     a translated method that overrides it is that property
 * annotation com.fasterxml.jackson.annotation.JsonProperty ?has=value -> JsonPropertyName($value)
 * annotation com.fasterxml.jackson.annotation.JsonInclude ?on=field ?value=NON_NULL -> JsonIgnore(Condition = ...)
 * annotation com.fasterxml.jackson.annotation.JsonCreator -> JsonConstructor ][ Obsolete    two attributes; - drops it
 * annotation NUnit.Framework.TestCaseAttribute -> TestCase(*)   a C# attribute as written, positional arguments first
 * name ILogger                                              a C# type name the mapping writes, besides the types'
 * name StringUtil using Example.Utils                       or hand-written C# has, in that namespace
 * nuget Microsoft.Extensions.Logging.Abstractions 10.0.0    a package the translated code references
 * compat JavaLogging.cs                                     a source that goes with it, beside the file
 * exclude com.example.gizmo.GizmoClassLoader                a program's primary type left out, used through the rules;
 * exclude com.example.gizmo                                   or a package, and the packages in it
 * ignore java.io.DataInput                                    an interface left out of a base list, as a marker is
 * remove com.example.io.Reader.readUTF                        a method of the program left out, every overload; a
 *                                                             member rule of it writes its calls
 * remove com.example.Rgb.new(Color)                           or one overload, a constructor too (/N, (Sig))
 * rename com.example.asn1.IASN1Set -> IAsn1Set                a type of the program with another name, same namespace
 * rename com.example.Node.getType/0 -> GetNodeType            or a method of the program, its overrides and calls
 * hoist com.example.Document.OutputSettings -> OutputSettings  a static nested type, declared in its namespace
 * condition com.example.Images.create(Image,Color) -> !NETSTANDARD2_0   a method of the program under #if
 * parameters com.example.Crypto.new(Key,String,Process) -> 1, 2   the parameters a method keeps, in C#'s order
 * remove com.example.io.Reader.process                       or a field of the program left out, and its assignments
 * namespace com.example -> Example                          the namespace of a translated package and the ones in it
 * </pre>
 * A {@code namespace} line decides the namespace of the program's packages it covers: the longest matching package
 * gives the start, and each further segment is in PascalCase ({@code com.example.io.util} with
 * {@code namespace com.example -> Example} and {@code namespace com.example.io -> Example.IO} is
 * {@code Example.IO.Util}). Without one, a package's namespace is its segments in PascalCase.
 * <p>
 * A member's key is the declaring type, the name, and the number of parameters ({@code List.get/1}) or their erased
 * simple types ({@code List.remove(int)}); a call matches the rules of its method or of a method it overrides, the
 * most specific type first. Templates are those of {@link LibraryMapping.Rule}, and {@code $#1} writes argument 1, an
 * slf4j message, as a .NET message template whose holes are named after their arguments. A rule with guards,
 * {@code ?name ?other}, applies only when they all hold; the rules of one key are tried in their order. The guards are
 * named predicates of a call: {@code arguments=N}, {@code lastArgumentThrowable}, {@code receiver=fqn} (that
 * type), {@code receiverSubtype=fqn} (that type or a subtype),
 * {@code methodReference}, {@code superReceiver}, {@code signedBytes} (Java's byte is printed as sbyte), {@code javaArrayList}. An annotation's rule applies when its guards all hold, {@code ?on=target},
 * {@code ?element} (the use has it) and {@code ?element=value}, and the use has every element its attributes write
 * ({@code $value}); the rules of one annotation are tried in their order.
 * <p>
 * A type, field or override is mapped by one line: a second one is an error. A {@code #} starts a comment at the
 * start of a line, or after a space outside a string literal.
 */
public final class CSharpMappingFile implements LibraryMapping {

    /** A predicate of a call ({@code call} is null for a method reference) that chooses a rule. */
    public interface Guard extends BiPredicate<MethodInfo, MethodCall> {
    }

    /** The named guards; {@code arguments=N} and {@code receiver=fqn} take their value (see {@link #resolveGuard}). */
    private static final Map<String, Guard> GUARDS = Map.of(
            "lastArgumentThrowable", (method, call) -> call != null && !call.parameterExpressions().isEmpty()
                                                       && throwable(call.parameterExpressions().getLast()),
            "methodReference", (method, call) -> call == null,
            // Java's byte is sbyte: JavaCompat's JavaInputStream and JavaOutputStream, Java's stream methods beside the Stream's
            "signedBytes", (method, call) -> !CSharpTypeName.unsignedBytes(),
            // a program class that extends ArrayList, or super in one: JavaArrayList's virtual methods
            "javaArrayList", (method, call) -> CSharpBcl.javaArrayListReceiver(call),
            // super.close(): base, whose Close() a Stream's Dispose() would call back
            "superReceiver", (method, call) -> call != null
                    && call.object() instanceof io.codelaser.maddi.cst.api.expression.VariableExpression ve
                    && ve.variable() instanceof io.codelaser.maddi.cst.api.variable.This t && t.writeSuper());

    private static Guard resolveGuard(String name) {
        if (name.startsWith("arguments=")) {
            int n = Integer.parseInt(name.substring("arguments=".length()));
            return (method, call) -> call != null && call.parameterExpressions().size() == n;
        }
        if (name.startsWith("receiver=")) {
            String fqn = name.substring("receiver=".length());
            return (method, call) -> call != null && call.object() != null && call.object().parameterizedType() != null
                                     && call.object().parameterizedType().typeInfo() != null
                                     && fqn.equals(call.object().parameterizedType().typeInfo().fullyQualifiedName());
        }
        if (name.startsWith("receiverSubtype=")) {
            // the receiver is of that type or of a subtype: iText's MemoryStream-based ByteArrayOutputStream, whose
            // calls of java.io.ByteArrayOutputStream's methods are the MemoryStream's
            String fqn = name.substring("receiverSubtype=".length());
            return (method, call) -> {
                if (call == null || call.object() == null || call.object().parameterizedType() == null) return false;
                TypeInfo t = call.object().parameterizedType().typeInfo();
                return t != null && (fqn.equals(t.fullyQualifiedName()) || t.superTypesExcludingJavaLangObject()
                        .stream().anyMatch(st -> fqn.equals(st.fullyQualifiedName())));
            };
        }
        Guard guard = GUARDS.get(name);
        if (guard == null) throw new IllegalArgumentException("no guard ?" + name);
        return guard;
    }

    private static boolean throwable(Expression e) {
        ParameterizedType pt = e.parameterizedType();
        if (pt == null || pt.typeInfo() == null || pt.arrays() > 0) return false;
        TypeInfo t = pt.typeInfo();
        return "java.lang.Throwable".equals(t.fullyQualifiedName()) || t.superTypesExcludingJavaLangObject().stream()
                .anyMatch(s -> "java.lang.Throwable".equals(s.fullyQualifiedName()));
    }

    /** {@code ?element}: the use has the element; {@code ?element=value}: it is {@code value} ({@code value} not null). */
    private record ElementGuard(String element, String value) {
        boolean holds(AnnotationExpression use) {
            Expression v = CSharpAttributes.element(use, element);
            return v != null && (value == null || value.equals(simpleText(v)));
        }
    }

    /**
     * {@code target}, when not null: the annotation is on it; each of {@code elements} holds; and the use has the
     * elements the attributes write ({@code $name}).
     */
    private record AnnotationEntry(Target target, List<ElementGuard> elements, List<String> attributes,
                                   List<String> namespaces) {
        boolean applies(AnnotationExpression use, Target on) {
            if (target != null && target != on) return false;
            if (!elements.stream().allMatch(e -> e.holds(use))) return false;
            return attributes.stream().allMatch(a -> ELEMENT.matcher(a).results()
                    .allMatch(r -> CSharpAttributes.element(use, r.group(1)) != null));
        }
    }

    /** An element's value as a guard compares it: a constant's name ({@code NON_NULL}), a string's text. */
    private static String simpleText(Expression e) {
        Expression x = CSharpExpressionPrinter.unwrap(e);
        if (x instanceof StringConstant sc) return sc.constant();
        if (x instanceof VariableExpression ve) return ve.variable().simpleName().replaceFirst("^.*\\.", "");
        return x.toString();
    }

    private static final Pattern ELEMENT = Pattern.compile("\\$([A-Za-z]\\w*)");

    private record Entry(Guard guard, String template, List<String> namespaces, boolean nullable) {
        boolean applies(MethodInfo method, MethodCall call) {
            return guard == null || guard.test(method, call);
        }
    }

    private final String id;
    private final Map<String, TypeMapping> types = new HashMap<>();
    private final Map<String, List<Entry>> values = new HashMap<>();
    private final Map<String, List<Entry>> statements = new HashMap<>();
    private final Map<String, CodeMapping> fields = new HashMap<>();
    private final Map<String, List<AnnotationEntry>> annotations = new HashMap<>();
    private final Map<String, String> overrides = new HashMap<>();
    private final Map<String, String> propertyOverrides = new HashMap<>();
    private final Set<String> typeNames = new HashSet<>();
    private final Map<String, Set<String>> typeNamespaces = new HashMap<>();
    private final List<NuGetPackage> packages = new ArrayList<>();
    private final List<Source> sources = new ArrayList<>();
    private final List<String> excluded = new ArrayList<>();
    private final Set<String> ignoredInterfaces = new HashSet<>();
    private final Set<String> removed = new HashSet<>();
    private final Map<String, String> renames = new HashMap<>();
    private final Set<String> hoists = new HashSet<>();
    private final Map<String, String> conditions = new HashMap<>();
    private final Map<String, int[]> parameterOrders = new HashMap<>();
    private final Map<String, String> packageNamespaces = new HashMap<>();
    /** Where the file's {@code compat} sources are: the file's directory, or null for a resource beside this class. */
    private final Path directory;

    private CSharpMappingFile(String id, Path directory) {
        this.id = id;
        this.directory = directory;
    }

    /** The type a template starts with, {@code StringUtil} of {@code StringUtil.ReplaceAll($*)}. */
    private static final Pattern LEADING_TYPE = Pattern.compile("^(?:new\\s+(?=[A-Z]\\w*\\s*[(<])|(?=[A-Z]\\w*\\s*[.<]))([A-Z]\\w*)");
    // a namespace, or an extern alias directive: using Microsoft.Extensions.Logging, using extern alias V3
    private static final String USED = "(?:extern alias \\w+|[\\w.]+)";
    private static final Pattern USING = Pattern.compile("^(.*?)\\s+using\\s+(" + USED + "(?:\\s*,\\s*" + USED + ")*)\\s*$");
    private static final Pattern MEMBER_KEY = Pattern.compile("^(\\S+)((?:\\s+\\?\\S+)*)$");

    /** The mapping written in {@code text}; {@code source} names it in error messages. */
    public static CSharpMappingFile parse(String text, String source) {
        return parse(text, source, null);
    }

    private static CSharpMappingFile parse(String text, String source, Path directory) {
        CSharpMappingFile file = null;
        int lineNumber = 0;
        for (String raw : text.split("\n", -1)) {
            lineNumber++;
            String line = withoutComment(raw.strip());
            if (line.isEmpty() || line.startsWith("#")) continue;
            int space = line.indexOf(' ');
            String directive = space < 0 ? line : line.substring(0, space);
            String rest = space < 0 ? "" : line.substring(space + 1).strip();
            try {
                if ("mapping".equals(directive)) {
                    if (file != null) throw new IllegalArgumentException("a second mapping directive");
                    file = new CSharpMappingFile(rest, directory);
                    continue;
                }
                if (file == null) throw new IllegalArgumentException("the first directive must be: mapping <id>");
                file.directive(directive, rest);
            } catch (RuntimeException e) {
                throw new IllegalArgumentException(source + ":" + lineNumber + ": " + e.getMessage(), e);
            }
        }
        if (file == null) throw new IllegalArgumentException(source + ": no mapping directive");
        return file;
    }

    /** The line up to its comment: a {@code #} that starts it, or follows a space outside a string literal. */
    private static String withoutComment(String line) {
        boolean inString = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"' && (i == 0 || line.charAt(i - 1) != '\\')) inString = !inString;
            else if (c == '#' && !inString && (i == 0 || line.charAt(i - 1) == ' ')) return line.substring(0, i).strip();
        }
        return line;
    }

    @Override
    public String condition(MethodInfo method) {
        return byMethod(conditions, method);
    }

    @Override
    public int[] parameterOrder(MethodInfo method) {
        if (parameterOrders.isEmpty()) return null;
        int[] order = byMethod(parameterOrders, method);
        if (order != null || !method.isConstructor()) return order;
        // a subclass's constructor with the same parameters as its superclass's keeps the same ones, as sharpen does
        String signature = CSharpBcl.signature(method);
        Set<TypeInfo> seen = new HashSet<>();
        for (TypeInfo t = method.typeInfo(); seen.add(t) && t.parentClass() != null && t.parentClass().typeInfo() != null
                                             && !t.parentClass().isJavaLangObject(); ) {
            t = t.parentClass().typeInfo();
            MethodInfo same = t.constructors().stream().filter(c -> signature.equals(CSharpBcl.signature(c)))
                    .findFirst().orElse(null);
            if (same == null) return null;
            order = byMethod(parameterOrders, same);
            if (order != null) return order;
        }
        return null;
    }

    @Override
    public boolean removes(FieldInfo field) {
        return !removed.isEmpty() && removed.contains(field.owner().fullyQualifiedName() + "." + field.name());
    }

    /** The value for {@code method}, keyed {@code owner.name(SimpleSig)}, {@code owner.name/N} or {@code owner.name}. */
    private static <T> T byMethod(Map<String, T> map, MethodInfo method) {
        if (map.isEmpty()) return null;
        String base = method.typeInfo().fullyQualifiedName() + "." + (method.isConstructor() ? "new" : method.name());
        for (String key : List.of(base + "(" + CSharpBcl.signature(method) + ")", base + "/" + method.parameters().size(),
                base)) {
            T value = map.get(key);
            if (value != null) return value;
        }
        return null;
    }

    @Override
    public String renamed(TypeInfo typeInfo) {
        return renames.isEmpty() ? null : renames.get(typeInfo.fullyQualifiedName());
    }

    @Override
    public boolean hoists(TypeInfo typeInfo) {
        return !hoists.isEmpty() && hoists.contains(typeInfo.fullyQualifiedName());
    }

    @Override
    public String renamed(MethodInfo method) {
        return method.isConstructor() ? null : byMethod(renames, method);
    }

    @Override
    public boolean removes(MethodInfo method) {
        if (removed.isEmpty()) return false;
        String base = method.typeInfo().fullyQualifiedName() + "." + (method.isConstructor() ? "new" : method.name());
        return removed.contains(base + "(" + CSharpBcl.signature(method) + ")")
               || removed.contains(base + "/" + method.parameters().size()) || removed.contains(base);
    }

    @Override
    public boolean ignoresInterface(TypeInfo libraryInterface) {
        return ignoredInterfaces.contains(libraryInterface.fullyQualifiedName());
    }

    @Override
    public boolean excludes(TypeInfo primaryType) {
        if (excluded.isEmpty()) return false;
        String fqn = primaryType.fullyQualifiedName();
        if (excluded.stream().anyMatch(e -> fqn.equals(e) || fqn.startsWith(e + "."))) return true;
        // a second top-level type of a file goes with the file's own type (ISO8601Converter.java's ParseState); a
        // public one is its file's own
        if (primaryType.isPublic()) return false;
        String file = fileType(primaryType);
        return file != null && !file.equals(fqn) && excluded.contains(file);
    }

    /** {@code com.example.Converter} for a type declared in {@code com/example/Converter.java}; null if not known. */
    private static String fileType(TypeInfo primaryType) {
        CompilationUnit cu = primaryType.compilationUnit();
        if (cu == null || cu.uri() == null || cu.uri().getPath() == null) return null;
        String path = cu.uri().getPath();
        int slash = path.lastIndexOf('/'), dot = path.lastIndexOf('.');
        if (dot <= slash + 1) return null;
        String pkg = primaryType.packageName();
        return (pkg.isEmpty() ? "" : pkg + ".") + path.substring(slash + 1, dot);
    }

    @Override
    public String namespace(String packageName) {
        if (packageNamespaces.isEmpty()) return null;
        for (String p = packageName; ; ) {
            String mapped = packageNamespaces.get(p);
            if (mapped != null) {
                String rest = packageName.substring(p.length());
                if (rest.isEmpty()) return mapped;
                return mapped + Arrays.stream(rest.substring(1).split("\\.")).map(s -> "." + CSharpNames.pascal(s))
                        .collect(Collectors.joining());
            }
            int dot = p.lastIndexOf('.');
            if (dot < 0) return null;
            p = p.substring(0, dot);
        }
    }

    /** The mapping in the file {@code path}. */
    @SuppressWarnings("unused") // kept: a project's own mapping file; --translate does not expose it yet
    public static CSharpMappingFile load(Path path) {
        try {
            return parse(Files.readString(path), path.toString(), path.toAbsolutePath().getParent());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** A mapping that is a resource beside this class: one of the printer's own. */
    static CSharpMappingFile resource(String name) {
        try (InputStream in = CSharpMappingFile.class.getResourceAsStream(name)) {
            if (in == null) throw new IllegalStateException("no " + name + " beside " + CSharpMappingFile.class);
            return parse(new String(in.readAllBytes(), StandardCharsets.UTF_8), name);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void directive(String directive, String rest) {
        if ("name".equals(directive)) {
            // name X [using NS]: a type the C# has beside the mapping's (hand-written); with its namespace, a mapped
            // type of the same name in another namespace is ambiguous (CS0104), so written qualified
            Matcher using = USING.matcher(rest);
            if (using.matches()) {
                String name = using.group(1).strip();
                typeNames.add(name);
                typeNamespaces.computeIfAbsent(name, k -> new TreeSet<>()).add(using.group(2).strip());
            } else {
                typeNames.add(rest);
            }
            return;
        }
        if ("nuget".equals(directive)) {
            String[] parts = rest.split("\\s+");
            if (parts.length != 2) throw new IllegalArgumentException("expected: nuget <package> <version>");
            packages.add(new NuGetPackage(parts[0], parts[1]));
            return;
        }
        if ("remove".equals(directive)) {
            if (rest.isEmpty() || rest.contains(" ")) throw new IllegalArgumentException("expected: remove <type>.<member>[/N|(Sig)]");
            removed.add(rest);
            return;
        }
        if ("hoist".equals(directive)) {
            String[] parts = rest.split("\\s*->\\s*");
            if (parts.length != 2 || parts[0].contains(" ") || !parts[1].matches("\\w+")) {
                throw new IllegalArgumentException("expected: hoist <nested type> -> <simple name>");
            }
            renames.put(parts[0], parts[1]);
            hoists.add(parts[0]);
            return;
        }
        if ("rename".equals(directive)) {
            String[] parts = rest.split("\\s*->\\s*");
            if (parts.length != 2 || parts[0].contains(" ") || !parts[1].matches("\\w+")) {
                throw new IllegalArgumentException("expected: rename <type> -> <simple name>");
            }
            renames.put(parts[0], parts[1]);
            return;
        }
        if ("ignore".equals(directive)) {
            if (rest.isEmpty() || rest.contains(" ")) throw new IllegalArgumentException("expected: ignore <interface>");
            ignoredInterfaces.add(rest);
            return;
        }
        if ("exclude".equals(directive)) {
            if (rest.isEmpty() || rest.contains(" ")) throw new IllegalArgumentException("expected: exclude <type or package>");
            excluded.add(rest);
            return;
        }
        if ("compat".equals(directive)) {
            sources.add(new Source(Path.of(rest).getFileName().toString(), () -> compatSource(rest)));
            return;
        }
        int arrow = rest.indexOf(" -> ");
        boolean nullable = arrow < 0 && (arrow = rest.indexOf(" ->? ")) >= 0;
        if (arrow < 0) throw new IllegalArgumentException("expected: " + directive + " <key> -> <value>");
        if (nullable && !"member".equals(directive)) throw new IllegalArgumentException("->? is a member's");
        String key = rest.substring(0, arrow).strip();
        String value = rest.substring(arrow + (nullable ? 5 : 4)).strip();
        List<String> namespaces = List.of();
        Matcher using = USING.matcher(value);
        if (using.matches()) {
            value = using.group(1).strip();
            namespaces = List.of(using.group(2).split("\\s*,\\s*"));
        }
        String namespace = namespaces.isEmpty() ? null : namespaces.getFirst();
        if (namespaces.size() > 1 && Set.of("type", "plain", "pascal", "field").contains(directive)) {
            // a type or field mapping has one namespace; only a member's template may need several
            throw new IllegalArgumentException(directive + " takes one namespace, not " + String.join(", ", namespaces));
        }
        // a member's or field's template that starts with a type its using brings in (StringUtil.ReplaceAll($*) using
        // iText.Commons.Utils): a program type of that name is ambiguous where both are in scope
        if (namespace != null && Set.of("member", "statement", "field").contains(directive)) {
            Matcher lead = LEADING_TYPE.matcher(value);
            if (lead.find()) typeNames.add(lead.group(1));
        }
        switch (directive) {
            case "type" -> addType(key, new TypeMapping(value, namespace, false, false));
            case "plain" -> addType(key, new TypeMapping(value, namespace, false, true));
            case "pascal" -> addType(key, new TypeMapping(value, namespace, true, false));
            case "member", "statement" -> {
                Matcher m = MEMBER_KEY.matcher(key);
                if (!m.matches()) throw new IllegalArgumentException("expected: <key> [?guard]...");
                Guard guard = null;
                for (String name : m.group(2).strip().split("\\s+")) {
                    if (name.isEmpty()) continue;
                    Guard g = resolveGuard(name.substring(1));
                    Guard previous = guard;
                    guard = previous == null ? g : (method, call) -> previous.test(method, call) && g.test(method, call);
                }
                ("member".equals(directive) ? values : statements).computeIfAbsent(m.group(1), k -> new ArrayList<>())
                        .add(new Entry(guard, value, namespaces, nullable));
            }
            case "field" -> unique(fields.put(key, new CodeMapping(value, namespace)), directive, key);
            case "annotation" -> {
                Matcher m = MEMBER_KEY.matcher(key);
                if (!m.matches()) {
                    throw new IllegalArgumentException("expected: <annotation type> [?on=target] [?element[=value]]");
                }
                Target target = null;
                List<ElementGuard> elements = new ArrayList<>();
                for (String token : m.group(2).strip().split("\\s+")) {
                    if (token.isEmpty()) continue;
                    String guard = token.substring(1);
                    if (guard.startsWith("on=")) {
                        target = target(guard.substring(3));
                        continue;
                    }
                    if (guard.startsWith("has=")) guard = guard.substring(4);
                    int eq = guard.indexOf('=');
                    elements.add(eq < 0 ? new ElementGuard(guard, null)
                            : new ElementGuard(guard.substring(0, eq), guard.substring(eq + 1)));
                }
                List<String> attributes = "-".equals(value) ? List.of() : List.of(value.split("\\s*\\]\\[\\s*"));
                annotations.computeIfAbsent(m.group(1), k -> new ArrayList<>())
                        .add(new AnnotationEntry(target, List.copyOf(elements), attributes, namespaces));
            }
            case "override" -> unique(overrides.put(key, value), directive, key);
            case "property" -> unique(propertyOverrides.put(key, value), directive, key);
            case "condition" -> unique(conditions.put(key, value), directive, key);
            case "parameters" -> {
                int[] order = Arrays.stream(value.split("\\s*,\\s*")).mapToInt(s -> Integer.parseInt(s.trim()) - 1)
                        .toArray();
                if (Arrays.stream(order).anyMatch(i -> i < 0)) throw new IllegalArgumentException("parameters count from 1");
                unique(parameterOrders.put(key, order), directive, key);
            }
            case "namespace" -> unique(packageNamespaces.put(key, value), directive, key);
            default -> throw new IllegalArgumentException("unknown directive " + directive);
        }
    }

    private static Target target(String name) {
        for (Target t : Target.values()) {
            if (t.name().equalsIgnoreCase(name)) return t;
        }
        throw new IllegalArgumentException("no target " + name + "; there are "
                                           + Arrays.stream(Target.values()).map(t -> t.name().toLowerCase(Locale.ROOT)).toList());
    }

    /** A type, field or override is mapped once: a second line would silently replace the first. */
    private static void unique(Object previous, String directive, String key) {
        if (previous != null) throw new IllegalArgumentException("a second " + directive + " line for " + key);
    }

    private void addType(String fqn, TypeMapping mapping) {
        unique(types.put(fqn, mapping), "type", fqn);
        String t = mapping.template();
        int cut = t.indexOf('<');
        if (cut >= 0) t = t.substring(0, cut);
        if (!t.isEmpty() && Character.isUpperCase(t.charAt(0))) {
            typeNames.add(t);
            if (mapping.namespace() != null) {
                typeNamespaces.computeIfAbsent(t, k -> new TreeSet<>()).add(mapping.namespace());
            }
        }
    }

    /** A {@code compat} source: beside the file, or a resource beside this class for the printer's own mappings. */
    private String compatSource(String name) {
        try {
            if (directory != null) return Files.readString(directory.resolve(name));
            try (InputStream in = CSharpMappingFile.class.getResourceAsStream(name)) {
                if (in == null) throw new IllegalStateException("no " + name + " beside " + CSharpMappingFile.class);
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public Requirements requirements() {
        return new Requirements(List.copyOf(packages), List.copyOf(sources));
    }

    @Override
    public TypeMapping type(TypeInfo typeInfo) {
        return types.get(typeInfo.fullyQualifiedName());
    }

    @Override
    public Rule call(MethodInfo method, MethodCall call) {
        for (MethodInfo candidate : CSharpBcl.candidates(method)) {
            String base = candidate.typeInfo().fullyQualifiedName() + "." + candidate.name();
            Rule rule = rule(List.of(base + "(" + CSharpBcl.signature(candidate) + ")",
                    base + "/" + candidate.parameters().size(), base), method, call);
            if (rule != null) return rule;
            // a pascal type's guess is for its own methods: a supertype's would name a member the receiver's C# type
            // may not have (DeflaterOutputStream.write(int) is no FilterOutputStream's Write(int))
            if (candidate != method || CSharpBcl.objectOverridable(candidate)) continue;
            TypeMapping mapping = types.get(candidate.typeInfo().fullyQualifiedName());
            if (mapping != null && mapping.compat()) {
                String name = CSharpNames.pascal(candidate.name());
                String template = candidate.isStatic() ? CSharpTypeName.qualifiedInExpression(mapping)
                        : CSharpTypeName.qualified(mapping);
                String owner = template.contains("<") ? template.substring(0, template.indexOf('<')) : template;
                return new Rule(candidate.isStatic() ? owner + "." + name + "($*)" : "$0." + name + "($*)", null,
                        mapping.namespace() == null ? List.of() : List.of(mapping.namespace()));
            }
        }
        return null;
    }

    @Override
    public Rule constructor(MethodInfo constructor) {
        String base = constructor.typeInfo().fullyQualifiedName() + ".new";
        return rule(List.of(base + "(" + CSharpBcl.signature(constructor) + ")",
                base + "/" + constructor.parameters().size(), base), constructor, null);
    }

    /** The rule of the one key {@code key}: the first of its value and statement templates whose guards hold. */
    Rule memberRule(String key, MethodInfo method, MethodCall call) {
        return rule(List.of(key), method, call);
    }

    /** The file has a member or statement line for {@code key}. */
    boolean hasMember(String key) {
        return values.containsKey(key) || statements.containsKey(key);
    }

    /**
     * The rule of the first key with a value template whose guard holds, and that key's statement template, or a more
     * specific key's; a statement template without any value template is a rule of its own, whose value the next
     * mapping supplies ({@link CSharpLibraries#call}).
     */
    private Rule rule(List<String> keys, MethodInfo method, MethodCall call) {
        Entry pending = null;
        for (String key : keys) {
            Entry value = first(values.get(key), method, call);
            Entry statement = first(statements.get(key), method, call);
            if (statement == null) statement = pending;
            if (value == null) {
                pending = statement;
                continue;
            }
            Set<String> namespaces = new LinkedHashSet<>(value.namespaces());
            if (statement != null) namespaces.addAll(statement.namespaces());
            Rule rule = new Rule(value.template(), statement == null ? null : statement.template(), List.copyOf(namespaces));
            return value.nullable() ? rule.withNullableResult() : rule;
        }
        return pending == null ? null : new Rule(null, pending.template(), pending.namespaces());
    }

    private static Entry first(List<Entry> entries, MethodInfo method, MethodCall call) {
        if (entries == null) return null;
        return entries.stream().filter(e -> e.applies(method, call)).findFirst().orElse(null);
    }

    @Override
    public CodeMapping field(FieldInfo fieldInfo) {
        return fields.get(fieldInfo.owner().fullyQualifiedName() + "." + fieldInfo.name());
    }

    @Override
    public AttributeMapping annotation(AnnotationExpression use, Target target, Function<Expression, String> print) {
        List<AnnotationEntry> entries = annotations.get(use.typeInfo().fullyQualifiedName());
        if (entries == null) return null;
        for (AnnotationEntry entry : entries) {
            if (!entry.applies(use, target)) continue;
            List<String> attributes = entry.attributes().stream().map(a -> a.endsWith("(*)")
                    ? a.substring(0, a.length() - 3) + asWritten(use, print)
                    : ELEMENT.matcher(a).replaceAll(r ->
                    Matcher.quoteReplacement(print.apply(CSharpAttributes.element(use, r.group(1)))))).toList();
            return new AttributeMapping(attributes, entry.namespaces());
        }
        return null;
    }

    /**
     * {@code Name(*)}: the use's arguments as written, the positional ones, then {@code Key = value}; nothing without
     * arguments. A C# front end's attribute of a C# library, {@code [TestCase(1, 2, ExpectedResult = 3)]}.
     */
    private static String asWritten(AnnotationExpression use, Function<Expression, String> print) {
        if (use.keyValuePairs().isEmpty()) return "";
        return use.keyValuePairs().stream()
                .sorted(Comparator.comparing(kv -> !kv.keyIsDefault()))
                .map(kv -> kv.keyIsDefault() ? print.apply(kv.value()) : kv.key() + " = " + print.apply(kv.value()))
                .collect(Collectors.joining(", ", "(", ")"));
    }

    @Override
    public String overrideName(MethodInfo method) {
        return overridden(method, overrides, false);
    }

    @Override
    public String overrideNameOf(MethodInfo libraryMethod) {
        return overridden(libraryMethod, overrides, true);
    }

    @Override
    public String overrideProperty(MethodInfo method) {
        return overridden(method, propertyOverrides, false);
    }

    /** The value {@code map} has for a library method {@code method} overrides (or is, {@code self}), by its member key. */
    private static String overridden(MethodInfo method, Map<String, String> map, boolean self) {
        // the most specific first: OutputStream.close() is Close, before Closeable's Dispose
        for (MethodInfo overridden : CSharpBcl.candidates(method)) {
            if (overridden == method && !self) continue;
            String base = overridden.typeInfo().fullyQualifiedName() + "." + overridden.name();
            for (String key : List.of(base + "(" + CSharpBcl.signature(overridden) + ")",
                    base + "/" + overridden.parameters().size(), base)) {
                String name = map.get(key);
                if (name != null) return name;
            }
        }
        return null;
    }

    @Override
    public Set<String> typeNames() {
        return Set.copyOf(typeNames);
    }

    @Override
    public Map<String, Set<String>> typeNamespaces() {
        return Collections.unmodifiableMap(typeNamespaces);
    }
}
