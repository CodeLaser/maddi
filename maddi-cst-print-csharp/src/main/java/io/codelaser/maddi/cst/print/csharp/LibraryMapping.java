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

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Pattern;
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
 * What the types, members and fields of a library the program uses are in C#: the JDK's ({@link CSharpBcl#JDK}),
 * slf4j's, Jackson's. The translation asks an ordered list of mappings ({@link CSharpLibraries}), and the first that
 * answers wins: a client chooses one mapping per library, and may put one of its own in front to override a single
 * rule. Every method answers null for what the mapping does not know.
 * <p>
 * Each answer has the namespaces its C# needs: a type, a field and a type test one ({@code namespace}, null for none),
 * a rule, attributes and additions any number ({@code namespaces}). Of the list's answers, the first wins, except where
 * a method says they are combined: the {@link #additions}, the {@link #memberAttributes}, the {@link #requirements},
 * the {@link #typeNames}, and {@link #excludes}, which any mapping may answer.
 */
public interface LibraryMapping {

    /** {@code jdk}, {@code slf4j:ms-logging}: the library, and after the colon the option. */
    String id();

    /**
     * A type in C#. {@code template}: the name, which gets the Java type arguments, or a pattern of them: {@code {0}}
     * is the first, as a type argument ({@code int}), {@code {0?}} as a type ({@code int?}). {@code compat}: a class
     * of the compatibility library, whose members are the Java ones in PascalCase. {@code dropArguments}: a generic
     * Java type whose C# counterpart is not generic ({@code Class<?>} is {@code Type}).
     */
    record TypeMapping(String template, String namespace, boolean compat, boolean dropArguments) {
        private static final Set<String> DELEGATES = Set.of("Func", "Action", "Predicate", "Comparison");
        private static final Pattern INTERFACE = Pattern.compile("I[A-Z][A-Za-z]*");

        /** A pattern of the type's arguments, {@code {0?}}: Optional's, which is its argument. */
        public boolean ofArgument() {
            return template.startsWith("{");
        }

        /** One of the BCL's delegates, {@code Func<…>}, {@code Action<…>}, {@code Predicate<…>}, {@code Comparison<…>}. */
        public boolean delegate() {
            return DELEGATES.contains(name());
        }

        /** A {@code Func<…>}: a delegate with a result. */
        public boolean function() {
            return "Func".equals(name());
        }

        /** The template's type name, without its arguments and the {@code System} namespace. */
        String name() {
            int angle = template.indexOf('<');
            String name = angle < 0 ? template : template.substring(0, angle);
            return name.startsWith("System.") ? name.substring("System.".length()) : name;
        }

        /** A C# interface: {@code ISet<T>}, {@code IDictionary<K, V>}, by .NET's naming. */
        public boolean isInterface() {
            return INTERFACE.matcher(name()).matches();
        }
    }

    /**
     * A member's translation: {@code value} for a call whose value is used, {@code statement} for one whose is not
     * (null: {@code value}). A rule with only a statement template takes its value from the next mapping that has
     * one ({@link CSharpLibraries#call}), and when none does, from the statement template. In a template, {@code $0} is the receiver, {@code $1}, {@code $2}, … the arguments,
     * {@code $*} all of them, {@code $+} all but the first, {@code @1} an argument as an operand, {@code $1.2} the
     * second argument of the first, a call, {@code {R}} the call's return type and {@code {R0}} its type arguments,
     * {@code {T0}} the receiver's. {@code nullableResult}: C# declares the value nullable where Java's is not, or not
     * known to be, which a template that reflection's lookups or JSON deserialization write has by default.
     */
    record Rule(String value, String statement, List<String> namespaces, boolean nullableResult) {
        /** A template that writes a generic collection, {@code new List<{R0}> { $* }}, uses its namespace. */
        private static final Pattern COLLECTION = Pattern.compile(
                "\\b(List|Dictionary|HashSet|SortedSet|SortedDictionary|LinkedList|Queue|Stack|KeyValuePair"
                + "|IList|IDictionary|ISet|ICollection|IEnumerable|IReadOnlyList|IReadOnlyCollection|Comparer"
                + "|EqualityComparer)<");
        private static final String GENERIC = "System.Collections.Generic";

        /**
         * The C# members whose result is nullable where Java's is not, or not known to be: reflection's lookups, which
         * return null where Java throws, JSON deserialization, a dictionary's {@code GetValueOrDefault}.
         */
        private static final Pattern NULLABLE_RESULT = Pattern.compile(
                "JsonSerializer\\.Deserialize|JsonConvert\\.DeserializeObject|\\.GetElementType\\(|\\.GetConstructor\\("
                + "|\\.GetMethod\\(|\\.GetField\\(|\\.GetProperty\\(|\\.Invoke\\(|Type\\.GetType\\(|\\.GetCustomAttribute\\b"
                + "|Activator\\.CreateInstance\\(|\\.GetValueOrDefault\\(\\$1\\)");

        /** A rule whose value is nullable as its template has it ({@link #NULLABLE_RESULT}). */
        public Rule(String value, String statement, List<String> namespaces) {
            this(value, statement, namespaces, value != null && NULLABLE_RESULT.matcher(value).find());
        }

        public Rule {
            if (!namespaces.contains(GENERIC) && (value != null && COLLECTION.matcher(value).find()
                                                  || statement != null && COLLECTION.matcher(statement).find())) {
                namespaces = Stream.concat(namespaces.stream(), Stream.of(GENERIC)).toList();
            }
        }

        /** This rule, its value nullable: a mapping file's {@code ->?}, a member the compatibility library declares {@code T?}. */
        public Rule withNullableResult() {
            return new Rule(value, statement, namespaces, true);
        }

        /** The template, its leading type qualified where its name is ambiguous ({@link CSharpTemplate#qualifiedLead}). */
        public String template(boolean asStatement) {
            return CSharpTemplate.qualifiedLead(asStatement && statement != null || value == null ? statement : value,
                    namespaces);
        }

        /** The value is an atom, which needs no parentheses as an operand or a receiver ({@link CSharpTemplate#atomic}). */
        public boolean atomic() {
            return CSharpTemplate.atomic(template(false));
        }
    }

    /**
     * A piece of C# and the namespace it needs (null: none): a field, {@code Console.Out}, or a type test,
     * {@code Type { IsConstructedGenericType: true }}.
     */
    record CodeMapping(String value, String namespace) {
    }

    /** A NuGet package the translated code references: {@code Microsoft.Extensions.Logging.Abstractions 10.0.0}. */
    record NuGetPackage(String id, String version) {
    }

    /** A C# source that goes with the translated code, beside it: {@code JavaCompat.cs}. */
    record Source(String fileName, Supplier<String> content) {
    }

    /** What the translated code needs when it uses the mapping: packages to reference, sources to compile with it. */
    record Requirements(List<NuGetPackage> packages, List<Source> sources) {
        public static final Requirements NONE = new Requirements(List.of(), List.of());
    }

    /** What the translated code needs: the packages it references, the sources that go with it. Combined. */
    default Requirements requirements() {
        return Requirements.NONE;
    }

    /** What an annotation is on: C#'s attributes have targets, Java's annotation may be on more. */
    enum Target { TYPE, FIELD, METHOD, CONSTRUCTOR, PARAMETER }

    /** The attributes a use of an annotation is in C#, each without its brackets, and the namespaces they need. */
    record AttributeMapping(List<String> attributes, List<String> namespaces) {
        /** The annotation has no C# counterpart: it is dropped. */
        public static final AttributeMapping DROPPED = new AttributeMapping(List.of(), List.of());
    }

    /**
     * A use of an annotation of the library, on {@code target}, as C# attributes: {@code @JsonProperty("n")} is
     * {@code JsonPropertyName("n")}. {@code print} writes an element's value in C#.
     */
    default AttributeMapping annotation(AnnotationExpression use, Target target, Function<Expression, String> print) {
        return null;
    }

    /**
     * Whether the program's own {@code primaryType} is left out of the translation: not printed, and used as a library
     * type, through this mapping's rules ({@code exclude} in a {@code .csmap} file). Any mapping's.
     */
    default boolean excludes(TypeInfo primaryType) {
        return false;
    }

    /**
     * Whether a library interface is left out of the base list of the program's types that implement it, as a
     * marker interface is ({@code ignore java.io.DataInput}: sharpen's {@code ignoreSuperInterface}). Any mapping's.
     */
    default boolean ignoresInterface(TypeInfo libraryInterface) {
        return false;
    }

    /**
     * Whether a method of the program is left out of its type ({@code remove com.example.Reader.readUTF}, every
     * overload: sharpen's {@code removeMethod}); a call of it is the program's to avoid. Any mapping's.
     */
    default boolean removes(MethodInfo method) {
        return false;
    }

    /**
     * The C# name of a type of the program, when this mapping renames it ({@code rename com.example.IASN1Set -> IAsn1Set},
     * sharpen's {@code mapType} of a translated type); its namespace stays. Null: the type's own. The first mapping's.
     */
    default String renamed(TypeInfo typeInfo) {
        return null;
    }

    /**
     * A static nested type of the program that this mapping declares in its namespace, beside its primary type
     * ({@code hoist com.example.Document.OutputSettings -> OutputSettings}, sharpen's {@code mapType} of a nested type
     * to a namespace-level name); {@link #renamed(TypeInfo)} gives its name.
     */
    default boolean hoists(TypeInfo typeInfo) {
        return false;
    }

    /**
     * The C# name of a method of the program, when this mapping renames it ({@code rename
     * com.example.Node.getType/0 -> GetNodeType}, sharpen's {@code mapMethod} to a name: a {@code GetType()} would
     * hide object's); its overrides and calls follow. Null: the usual name. The first mapping's.
     */
    default String renamed(MethodInfo method) {
        return null;
    }

    /**
     * The parameters a method of the program keeps, in their C# order, as indexes of the Java parameters
     * ({@code parameters com.example.Crypto.new(Key,String,Process) -> 1, 2}: the first two, sharpen's
     * {@code mapMethodParametersOrder}); its declaration and every call follow it. Null: all, as declared. The first
     * mapping's.
     */
    default int[] parameterOrder(MethodInfo method) {
        return null;
    }

    /**
     * Whether a field of the program is left out ({@code remove com.example.Reader.process}, sharpen's
     * {@code removeField}): not declared, and a statement assigning it is left out too. Any mapping's.
     */
    default boolean removes(FieldInfo field) {
        return false;
    }

    /**
     * The preprocessor condition a method of the program is compiled under, {@code !NETSTANDARD2_0}: printed between
     * {@code #if} and {@code #endif} (sharpen's {@code addIfPreprocessorDirectiveCondition}); null: always. The first
     * mapping's.
     */
    default String condition(MethodInfo method) {
        return null;
    }

    /**
     * The namespace of the program's package {@code packageName}, when this mapping decides it ({@code namespace} in a
     * {@code .csmap} file); null for the default, the package's segments in PascalCase.
     */
    default String namespace(String packageName) {
        return null;
    }

    /** The C# counterpart of {@code typeInfo}, a type of the library. */
    default TypeMapping type(TypeInfo typeInfo) {
        return null;
    }

    /** A member the mapping adds to a type of the program: its attributes, each without brackets, and its text. */
    record AddedMember(List<String> attributes, String declaration) {
    }

    /**
     * What the mapping adds to a translated type of the program, which its library gives a meaning beyond its
     * annotations: attributes on the type, members in it, the namespaces they need, interfaces in its base list. JAXB's binding of a field is a
     * public property that XmlSerializer sees ({@link JaxbXmlSerialization}).
     */
    record Additions(List<String> attributes, List<AddedMember> members, List<String> namespaces, List<String> interfaces) {

        public Additions(List<String> attributes, List<AddedMember> members, List<String> namespaces) {
            this(attributes, members, namespaces, List.of());
        }

        public static final Additions NONE = new Additions(List.of(), List.of(), List.of());
    }

    /**
     * Whether a type of the program is public in C#, whatever its access in Java, as the library finds it by
     * reflection: a package-private test class, which JUnit runs and xUnit does not. Any mapping's.
     */
    default boolean requiresPublic(TypeInfo typeInfo) {
        return false;
    }

    /** As {@link #requiresPublic(TypeInfo)}, for a method of the program. */
    default boolean requiresPublic(MethodInfo method) {
        return false;
    }

    /** What the mapping adds to {@code typeInfo}, a type of the program; null or NONE: nothing. Combined. */
    default Additions additions(TypeInfo typeInfo, Qualification q) {
        return null;
    }

    /**
     * The attributes of the C# member that {@code field} is, a public field or property, or an enum's constant: an
     * XML-bound type's members are {@code XmlIgnore}, as its additions take their place; the constants of an enum it
     * writes are {@code XmlEnum("NAME")}. Null: none. Combined.
     */
    default AttributeMapping memberAttributes(FieldInfo field) {
        return null;
    }

    /**
     * The rule of a call of {@code method}; {@code call} is null for a method reference. The first wins; one with only
     * a statement template takes its value template from the next ({@link CSharpLibraries#call}).
     */
    default Rule call(MethodInfo method, MethodCall call) {
        return null;
    }

    /** The rule of a call of the constructor {@code constructor}. As {@link #call}. */
    default Rule constructor(MethodInfo constructor) {
        return null;
    }

    /** A field of the library in C#. */
    default CodeMapping field(FieldInfo fieldInfo) {
        return null;
    }

    /**
     * The type test {@code x instanceof tested}, when it is not the test against the type's name;
     * {@code expression}, the type of {@code x}, is null where there is none (a switch's pattern).
     */
    default CodeMapping pattern(ParameterizedType tested, ParameterizedType expression) {
        return null;
    }

    /**
     * The C# name of a translated method that overrides a method of the library, when the C# member has another name
     * than the PascalCase of the Java one: {@code close()} of an {@code AutoCloseable} is {@code Dispose()}.
     */
    default String overrideName(MethodInfo method) {
        return null;
    }

    /** As {@link #overrideName}, of the library's method itself: Closeable's close() is Dispose(). */
    default String overrideNameOf(MethodInfo libraryMethod) {
        return null;
    }

    /**
     * The C# property a translated method is, when it overrides a library method that C# has as a property:
     * {@code getMessage()} of a {@code Throwable} is {@code public override string Message}.
     */
    default String overrideProperty(MethodInfo method) {
        return null;
    }

    /** The simple names of the C# types the mapping writes, which a type of the program must not hide. Combined. */
    default Set<String> typeNames() {
        return Set.of();
    }

    /**
     * The namespaces of the C# types the mapping writes, by simple name: {@code IOException} is {@code System.IO}'s. A
     * name two namespaces have, here or in another mapping, is written qualified ({@link CSharpLibraries#ambiguous}).
     */
    default Map<String, Set<String>> typeNamespaces() {
        return Map.of();
    }
}
