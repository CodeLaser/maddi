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
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.info.TypeParameter;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.output.TypeNameRequired;
import io.codelaser.maddi.cst.api.type.NullableState;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.impl.output.TypeNameImpl;
import io.codelaser.maddi.cst.impl.type.WildcardEnum;
import io.codelaser.maddi.cst.print.translate.CstQueries;
import io.codelaser.maddi.cst.print.translate.CstSupertypes;

/**
 * Renders a {@link ParameterizedType} as a C# type reference.
 * <ul>
 *   <li>Java's primitives are C#'s, except that Java's signed {@code byte} is {@code sbyte} (or, under
 *   {@link CSharpProgram.Bytes#UNSIGNED}, C#'s {@code byte}: {@link #byteName});</li>
 *   <li>{@code String} and {@code Object} are {@code string} and {@code object};</li>
 *   <li>a boxed type is the nullable value type, {@code Integer} is {@code int?}; as a type argument, where Java
 *   boxes only because its generics are erased, the value type itself: {@code List<Integer>} is {@code List<int>};</li>
 *   <li>arrays are written as in Java, {@code int[][]} (a jagged array);</li>
 *   <li>C# generics have no wildcards: {@code ? extends T} and {@code ? super T} are {@code T}, {@code ?} is
 *   {@code object}; and no raw types: a raw {@code List} gets {@code object} arguments.</li>
 * </ul>
 * The JDK's other types keep their Java names until the BCL mapping takes them over.
 */
public final class CSharpTypeName {

    private static final Map<String, String> PRIMITIVE = Map.of("boolean", "bool", "byte", "sbyte", "char", "char",
            "short", "short", "int", "int", "long", "long", "float", "float", "double", "double", "void", "void");

    private static final Map<String, String> BOXED = Map.of("java.lang.Boolean", "bool", "java.lang.Byte", "sbyte",
            "java.lang.Character", "char", "java.lang.Short", "short", "java.lang.Integer", "int",
            "java.lang.Long", "long", "java.lang.Float", "float", "java.lang.Double", "double");

    // CompilerGenerated.Dynamic: the C# front end's type of a dynamic value, whose members are those the sources use
    private static final Map<String, String> MAPPED = Map.of("java.lang.String", "string",
            "java.lang.Object", "object", "java.lang.Void", "object", "CompilerGenerated.Dynamic", "dynamic");

    private CSharpTypeName() {
    }

    /** C#'s name of Java's {@code byte} in the program printed: {@code sbyte}, {@code byte} under UNSIGNED. */
    static String byteName() {
        return unsignedBytes() ? "byte" : "sbyte";
    }

    /** The program prints Java's {@code byte} as C#'s unsigned {@code byte} ({@link CSharpProgram.Bytes}). */
    static boolean unsignedBytes() {
        return CSharpContext.program().bytes() == CSharpProgram.Bytes.UNSIGNED;
    }

    /** Java's byte constant {@code b} as C# writes it: its value, or under UNSIGNED its bits, -1 is 255. */
    static int byteValue(int b) {
        return unsignedBytes() ? b & 0xFF : b;
    }

    /** {@code i} is a value of C#'s type for Java's {@code byte}: -128 to 127, or 0 to 255 under UNSIGNED. */
    static boolean fitsByte(long i) {
        return unsignedBytes() ? i >= 0 && i <= 255 : i >= Byte.MIN_VALUE && i <= Byte.MAX_VALUE;
    }

    /** A mapping that is its type argument, {@code {0?}}: Optional's. */
    private static final Pattern ARGUMENT_TEMPLATE = Pattern.compile("\\{(\\d+)\\??}");

    /** The value types C# has for Java's types, the primitives and the BCL mapping's structs. */
    private static final Set<String> VALUE_TYPES = Set.of("int", "long", "short", "sbyte", "byte", "char", "bool",
            "double", "float", "decimal", "Guid", "DateOnly", "TimeOnly", "DateTime", "DateTimeOffset", "TimeSpan",
            "KeyValuePair", "ValueTuple", "JavaChronoUnit", "JavaPeriod", "JavaTimeUnit", "BigInteger",
            "MidpointRounding");

    /** A C# value type's name, as a mapping writes it: {@code KeyValuePair}, {@code DateTime}. */
    static boolean valueTypeName(String name) {
        return VALUE_TYPES.contains(name);
    }

    /** The structs a Java reference type maps to, {@link #valueReference}. */
    private static final Set<String> STRUCTS = Set.of("decimal", "Guid", "DateOnly", "TimeOnly", "DateTime",
            "DateTimeOffset", "TimeSpan", "JavaChronoUnit", "JavaPeriod", "JavaTimeUnit", "JavaUnicodeScript",
            "JavaCodingErrorAction", "JavaMeterType", "JavaStandardCopyOption");

    /**
     * Collections of {@code ?}: C#'s non-generic interfaces, which all its generic collections implement. A collection
     * or a set is only an {@code IEnumerable}: of the generic ones only {@code List<T>} and arrays are a non-generic
     * {@code ICollection}, and a {@code HashSet<T>} passed for one was CS1503 (CodeLaser/maddi#191).
     */
    private static final Map<String, String> NON_GENERIC = Map.of(
            "java.util.List", "IList",
            "java.util.Collection", "IEnumerable",
            "java.util.Set", "IEnumerable",
            "java.lang.Iterable", "IEnumerable",
            "java.util.Map", "IDictionary",
            "java.lang.Comparable", "IComparable");

    /** Collections of {@code ? extends T}: C#'s covariant interfaces of {@code T}. */
    private static final Map<String, String> COVARIANT = Map.of(
            "java.util.List", "IReadOnlyList",
            "java.util.Collection", "IReadOnlyCollection",
            "java.util.Set", "IReadOnlyCollection",
            "java.lang.Iterable", "IEnumerable");

    /** The non-generic interface of the JDK type {@code fqn}, without its using; null for another type. */
    static String nonGenericName(String fqn) {
        return NON_GENERIC.get(fqn);
    }

    /*
     A parameter whose overload has, at its position, another type that is an IEnumerable too (langchain4j's
     isNullOrEmpty(Collection<?>) beside isNullOrEmpty(Iterable<?>)): its Collection<?> or Set<?> is the non-generic
     ICollection, as before CodeLaser/maddi#191, or the two would be one signature (CS0111) and every call ambiguous
     (CS0121). Set around the parameter's type by CSharpMethodPrinter.
     */
    static final CSharpContext.Slot<Boolean> COLLECTION_AS_ICOLLECTION =
            new CSharpContext.Slot<>("collection as ICollection", false);

    /**
     * Whether the parameter at {@code index} of {@code method} is a {@code Collection<?>} or {@code Set<?>} that an
     * overload of the same name and arity, in the method's type or in a type whose method it overrides, meets with
     * another type that is an {@code IEnumerable} at that position.
     */
    static boolean enumerableOverload(MethodInfo method, int index) {
        String own = unboundNonGeneric(method.parameters().get(index).parameterizedType());
        if (!"java.util.Collection".equals(own) && !"java.util.Set".equals(own)) return false;
        return java.util.stream.Stream.concat(java.util.stream.Stream.of(method), method.overrides().stream())
                .flatMap(m -> m.typeInfo().methods().stream().filter(o -> o != m && o.name().equals(m.name())
                                                                         && o.parameters().size() == m.parameters().size()))
                .map(o -> unboundNonGeneric(o.parameters().get(index).parameterizedType()))
                .anyMatch(other -> other != null && !other.equals(own) && "IEnumerable".equals(NON_GENERIC.get(other)));
    }

    // the JDK type of a collection of '?' that prints as its non-generic interface; null otherwise
    private static String unboundNonGeneric(ParameterizedType pt) {
        TypeInfo t = pt.typeInfo();
        if (t == null || pt.arrays() > 0 || !NON_GENERIC.containsKey(t.fullyQualifiedName()) || pt.parameters().isEmpty()
            || !pt.parameters().stream().allMatch(a -> a.wildcard() != null && a.wildcard().isUnbound())) {
            return null;
        }
        return t.fullyQualifiedName();
    }

    /** A collection of {@code ?} that prints as C#'s non-generic interface. */
    static boolean isUnboundNonGeneric(ParameterizedType pt) {
        return pt != null && unboundNonGeneric(pt) != null;
    }

    /**
     * C#'s non-generic interface of a JDK collection, {@code IList} for a {@code List}, which every generic one is
     * (with its using); null for another type.
     */
    static String nonGeneric(TypeInfo t) {
        String nonGeneric = t == null ? null : NON_GENERIC.get(t.fullyQualifiedName());
        if (nonGeneric != null) CSharpContext.using("IComparable".equals(nonGeneric) ? "System" : "System.Collections");
        return nonGeneric;
    }

    /** A type is printed as an expression ({@link #inExpression}). */
    private static final CSharpContext.Slot<Boolean> EXPRESSION = new CSharpContext.Slot<>("expression", false);

    /** The record whose positional parameter list is printed ({@link #inHeader}); null otherwise. */
    private static final CSharpContext.Slot<TypeInfo> HEADER = new CSharpContext.Slot<>("header", null);

    /** {@code header}'s positional parameter list or base list, printed by {@code print}: its own nested types qualified. */
    static <T> T inHeader(TypeInfo header, Supplier<T> print) {
        return CSharpContext.with(HEADER, header, print);
    }

    /**
     * #186: a member type of an interface, named in code outside that interface. Java's implementing class inherits
     * the interface's member types and names them simply; C#'s sees them only through the interface, IFactory.IInput,
     * as does any other type.
     */
    private static boolean interfaceMemberOutside(TypeInfo typeInfo) {
        TypeInfo owner = CstQueries.enclosing(typeInfo);
        // a member type of a generic interface is hoisted beside it, out of the interface: its simple name is in scope
        if (owner == null || !owner.isInterface() || !CSharpNames.translated(typeInfo)
            || CSharpNames.hoisted(typeInfo)) {
            return false;
        }
        TypeInfo current = CSharpContext.currentType();
        if (current == null) return false;
        for (TypeInfo t = current; t != null; t = CstQueries.enclosing(t)) {
            if (t.equals(owner)) return false;
        }
        return true;
    }

    /**
     * A nested type named outside its owner by its simple name, which a namespace in scope has too
     * ({@link #inNamespacePath}).
     */
    private static boolean namespaceHidesNested(TypeInfo typeInfo) {
        TypeInfo owner = CstQueries.enclosing(typeInfo);
        TypeInfo current = CSharpContext.currentType();
        if (owner == null || current == null || CSharpNames.hoisted(typeInfo) || !CSharpNames.translated(typeInfo)) {
            return false;
        }
        for (TypeInfo t = current; t != null; t = CSharpNames.hoisted(t) ? null : CstQueries.enclosing(t)) {
            if (t.equals(owner)) return false;
        }
        return inNamespacePath(CSharpNames.type(typeInfo));
    }

    /**
     * A nested type named in a hoisted type's code ({@link CSharpNames#hoisted}), or code nested in one: its owner
     * encloses that code in Java, but not in C#, where the hoisted type is beside its primary type.
     */
    private static boolean outOfHoistedScope(TypeInfo typeInfo) {
        TypeInfo owner = CstQueries.enclosing(typeInfo);
        TypeInfo current = CSharpContext.currentType();
        if (owner == null || current == null || CSharpNames.hoisted(typeInfo) || !CSharpNames.translated(typeInfo)) {
            return false;
        }
        for (TypeInfo t = current; t != null; t = CSharpNames.hoisted(t) ? null : CstQueries.enclosing(t)) {
            if (t.equals(owner)) return false;
        }
        for (TypeInfo t = current; t != null; t = CstQueries.enclosing(t)) {
            if (t.equals(owner)) return true;
        }
        return false;
    }

    private static boolean nestedInHeader(TypeInfo typeInfo) {
        TypeInfo header = CSharpContext.get(HEADER);
        if (header == null || !CSharpNames.translated(typeInfo)) return false;
        for (TypeInfo t = CstQueries.enclosing(typeInfo); t != null; t = CstQueries.enclosing(t)) {
            if (t.equals(header)) return true;
        }
        return false;
    }

    /**
     * A type as an expression, {@code Kind.Filter}, {@code Owner.Method}: without {@code ?}, and qualified where a
     * member hides it, a property too ({@link #shadowedByMember}); in a declaration C# looks for a type only.
     */
    static String inExpression(ParameterizedType pt, Qualification q) {
        return CSharpContext.with(EXPRESSION, true, () -> type(pt, q, true).toString());
    }

    /** {@link #inExpression} of a type's name. */
    static String nameInExpression(TypeInfo typeInfo, Qualification q) {
        return CSharpContext.with(EXPRESSION, true, () -> {
            String name = name(typeInfo, q);
            return hiddenByMember(typeInfo, name) ? "global::" + typeInfo.fullyQualifiedName() : name;
        });
    }

    /*
     Timeout.InfiniteTimeSpan in a class with a property Timeout: the simple name is the member's there (CS0236), so a
     library type is named in full (maddi#239)
     */
    private static final java.util.Set<String> CLASHING = java.util.Set.of("System.Threading.ThreadState",
            "System.Diagnostics.ThreadState", "System.Threading.Timer", "System.Timers.Timer");

    private static boolean hiddenByMember(TypeInfo typeInfo, String name) {
        if (name.contains(".") || name.contains("<") || CSharpNames.translated(typeInfo)) return false;
        // a simple name that two namespaces a file commonly imports both declare: System.Threading.ThreadState and
        // System.Diagnostics.ThreadState (CS0104)
        if (CLASHING.contains(typeInfo.fullyQualifiedName())) return true;
        TypeInfo current = CSharpContext.currentType();
        if (current == null || !typeInfo.fullyQualifiedName().endsWith("." + name)) return false;
        return current.fields().stream().anyMatch(f -> name.equals(f.name()))
               || current.methods().stream().anyMatch(m -> name.equals(m.name()) || ("get_" + name).equals(m.name()));
    }

    /** An array's element type: an enum's or a struct's is the value type itself, an Integer's int? (Integer[]). */
    static String element(ParameterizedType element, Qualification q) {
        return type(element, q, !element.isBoxedExcludingVoid()).toString();
    }

    /**
     * An anonymous type of C# source, {@code new { n, twice = n * 2 }}: the C# front end's library type of its own
     * (roslyn-export's AnonymousName), which C# cannot name: created as written, inferred where it is a type argument
     * or a local's type.
     */
    static boolean anonymous(TypeInfo typeInfo) {
        return typeInfo != null && typeInfo.fullyQualifiedName().startsWith("CompilerGenerated.Anonymous_");
    }

    /** {@code type} is, or has among its type arguments at any depth, an anonymous type ({@link #anonymous}). */
    static boolean mentionsAnonymous(ParameterizedType type) {
        return type != null && (anonymous(type.typeInfo())
                                || type.parameters().stream().anyMatch(CSharpTypeName::mentionsAnonymous));
    }

    private static final Pattern MULTI_ARRAY = Pattern.compile("CompilerGenerated\\.Array([2-9]|[1-9][0-9]+)_1");

    /**
     * The rank of a multidimensional array type, CompilerGenerated.Array2&lt;T&gt; for C#'s {@code T[,]}: the C# front
     * end's library type of its own for what Java has no type for (roslyn-export's Export.Arrays.cs); 0 for another type.
     */
    static int multiRank(ParameterizedType pt) {
        if (pt == null || pt.arrays() != 0 || pt.typeInfo() == null || pt.parameters().size() != 1) return 0;
        Matcher m = MULTI_ARRAY.matcher(pt.typeInfo().fullyQualifiedName());
        return m.matches() ? Integer.parseInt(m.group(1)) : 0;
    }

    /** An array type's element and its rank specifiers, outermost first: C#'s {@code int[][,]} is an array of {@code int[,]}. */
    record ArrayParts(String element, List<String> specifiers) {
    }

    static ArrayParts arrayParts(ParameterizedType pt, Qualification q) {
        List<String> specifiers = new ArrayList<>();
        ParameterizedType element = pt;
        boolean typeArgument = false;
        while (true) {
            int rank = multiRank(element);
            if (element.arrays() > 0) {
                for (int i = 0; i < element.arrays(); i++) specifiers.add("[]");
                element = element.copyWithoutArrays();
                typeArgument = false;
            } else if (rank > 0) {
                specifiers.add("[" + ",".repeat(rank - 1) + "]");
                element = element.parameters().getFirst();
                typeArgument = true;
            } else {
                break;
            }
        }
        // a Java array's element as an array's (Integer[] is int?[]), a multidimensional one's as the type argument it is
        return new ArrayParts(typeArgument ? type(element, q, true).toString() : element(element, q), specifiers);
    }

    /** The C# type reference, no leading or trailing space. */
    public static String of(ParameterizedType pt, Qualification q) {
        return type(pt, q).toString();
    }

    /** The C# type, for one that asks whether it is nullable or makes it so. */
    static CSharpType type(ParameterizedType pt, Qualification q) {
        if (!CSharpContext.printing()) return CSharpContext.scoped(CSharpProgram.NONE, () -> type(pt, q));
        return type(pt, q, false);
    }

    /**
     * The type a creation names, {@code new AndThenCollector<S, object>(…)} for a diamond resolved to
     * {@code AndThenCollector<S, ?>} from its target: a wildcard argument is its bound, never the wildcard interface
     * a wildcard use would be (CS0144).
     */
    static String created(ParameterizedType pt, Qualification q) {
        TypeInfo t = pt.typeInfo();
        if (t == null || pt.arrays() != 0 || !CSharpNames.translated(t) || pt.parameters().isEmpty()
            || pt.parameters().size() != t.typeParameters().size()
            || pt.parameters().stream().noneMatch(a -> a.wildcard() != null)) {
            return of(pt, q);
        }
        List<String> printed = new ArrayList<>();
        for (int i = 0; i < pt.parameters().size(); i++) {
            ParameterizedType a = pt.parameters().get(i);
            boolean unbound = a.wildcard() != null && (a.wildcard().isUnbound() || a.typeInfo() == null && a.typeParameter() == null);
            printed.add(unbound ? rawArgument(t.typeParameters().get(i), q)
                    : a.wildcard() != null ? argument(a.withWildcard(null), q) : ownArgument(t, i, a, q));
        }
        String name = name(t, q);
        String inner = innerOfGeneric(t, name, printed);
        return inner != null ? inner : name + "<" + String.join(", ", printed) + ">";
    }

    /**
     * The type of a declaration, with what the analysis knows: a collection parameter the method does not modify is
     * read-only ({@code IReadOnlyList<T>}), a reference type that may be null is {@code T?}.
     */
    static CSharpType declared(ParameterizedType pt, boolean readOnly, NullableState nullable,
                               Qualification q) {
        // an empty Optional is null: Optional<T> is T? whatever the analysis says of the Optional itself
        if (optional(pt)) nullable = NullableState.NULLABLE;
        CSharpType type;
        String readOnlyName = readOnly ? CSharpReadOnly.readOnlyName(pt) : null;
        if (readOnlyName != null) {
            CSharpContext.using("System.Collections.Generic");
            type = CSharpType.of(readOnlyName + "<"
                                 + String.join(", ", pt.parameters().stream().map(a -> argument(a, q)).toList()) + ">");
        } else {
            type = type(pt, q);
        }
        return withNullable(pt, type, nullable);
    }

    /** {@code type}, printed for {@code pt}, as {@code type?} when it is a reference type that may be null. */
    static CSharpType withNullable(ParameterizedType pt, CSharpType type, NullableState nullable) {
        // a front end's value type: S? where it was written so (Nullable<S>), whatever the analysis says (maddi#239)
        if (frontEndValue(pt)) return type.orNull(pt.nullable() == NullableState.NULLABLE);
        // a method's own type parameter only where its method's signature allows (CSharpMethodPrinter)
        // a pointer is never null-annotated: int* is a value
        if (pt.pointers() > 0 && pt.arrays() == 0) return type;
        boolean reference = pt.arrays() > 0 || !pt.isPrimitiveExcludingVoid() && !pt.isVoid()
                                               && !(pt.isTypeParameter() && pt.typeParameter().isMethodTypeParameter());
        return type.orNull(nullable == NullableState.NULLABLE && reference && valueTypeFree(pt, type.name()) && !unmapped(pt));
    }

    /** A type whose mapping is its type argument, {@code {0?}}: Optional's, whose empty value is null. */
    static boolean optional(ParameterizedType pt) {
        if (pt == null || pt.arrays() != 0 || pt.typeInfo() == null) return false;
        LibraryMapping.TypeMapping bcl = CSharpContext.libraries().type(pt.typeInfo());
        return bcl != null && bcl.ofArgument();
    }

    /**
     * A library type without a C# mapping (UNMAPPED_JDK), or a mapping that is one: C# reads its {@code X?} as {@code Nullable<X>}, so that every
     * use of the variable is one more error, where the undeclared {@code X} alone is reported once.
     */
    private static boolean unmapped(ParameterizedType pt) {
        TypeInfo typeInfo = pt.typeInfo();
        if (pt.arrays() != 0 || typeInfo == null || MAPPED.containsKey(typeInfo.fullyQualifiedName())) return false;
        LibraryMapping.TypeMapping bcl = CSharpContext.libraries().type(typeInfo);
        if (bcl == null) return !CSharpNames.translated(typeInfo);
        // Optional<ByteBuffer> is its argument, {0?}
        Matcher argument = ARGUMENT_TEMPLATE.matcher(bcl.template());
        if (!argument.matches()) return false;
        int index = Integer.parseInt(argument.group(1));
        return index < pt.parameters().size() && unmapped(pt.parameters().get(index));
    }

    /**
     * Not a C# value type, for which {@code ?} would be {@code Nullable<T>}, another type: a simple enum (a C# enum), and those the BCL
     * mapping makes of Java's types (Guid, DateOnly, decimal, KeyValuePair for an entry) stay as they are.
     */
    private static boolean valueTypeFree(ParameterizedType pt, String type) {
        // a struct of the program is never null (CSharpStructs)
        if (pt.arrays() == 0 && !pt.isTypeParameter() && CSharpContext.program().struct(pt.typeInfo())) return false;
        if (pt.arrays() == 0 && pt.typeInfo() != null && pt.typeInfo().typeNature().isEnum()
            && CSharpNames.simpleEnum(pt.typeInfo())) {
            return false;
        }
        int generic = type.indexOf('<');
        String raw = generic < 0 ? type : type.substring(0, generic);
        return !VALUE_TYPES.contains(raw);
    }

    /**
     * A type in a pattern, {@code x is int i}: a nullable value type is not allowed there, and a boxed Java type tested
     * with instanceof is its value type (null is not an instance of anything, in either language).
     */
    public static String pattern(ParameterizedType pt, Qualification q) {
        if (!CSharpContext.printing()) return CSharpContext.scoped(CSharpProgram.NONE, () -> pattern(pt, q));
        LibraryMapping.CodeMapping pattern = CSharpContext.libraries().pattern(pt, null);
        if (pattern != null) {
            if (pattern.namespace() != null) CSharpContext.using(pattern.namespace());
            return pattern.value();
        }
        return type(ownTypeArguments(pt), q, true).toString();
    }

    /**
     * {@code o instanceof Pair<?, ?>} in Pair itself (its equals) as {@code o is Pair<A, B>}: C# cannot test against
     * an open generic type, and {@code Pair<object, object>} would not match a {@code Pair<string, int>}. Inside the
     * class its own type parameters are in scope; other types keep the wildcards as {@code object}. The raw
     * {@code o instanceof Pair} too, in an instance method: a static one may be in the companion class, without them.
     */
    private static ParameterizedType ownTypeArguments(ParameterizedType pt) {
        TypeInfo current = CSharpContext.currentType();
        if (current == null || pt.arrays() > 0 || !current.equals(pt.typeInfo())) return pt;
        if (pt.parameters().isEmpty()) {
            MethodInfo method = CSharpContext.currentMethod();
            return method == null || method.isStatic() || !current.equals(method.typeInfo()) ? pt
                    : current.asParameterizedType();
        }
        if (!pt.parameters().stream().allMatch(ParameterizedType::isUnboundWildcard)) return pt;
        return current.asParameterizedType();
    }

    private static CSharpType type(ParameterizedType pt, Qualification q, boolean typeArgument) {
        // an unmanaged pointer (maddi#239): its pointee's name and a star per level, int*, Point**
        if (pt.isPointer()) return CSharpType.of(type(pt.withPointers(0), q, true) + "*".repeat(pt.pointers()));
        if (pt.arrays() > 0 || multiRank(pt) > 0) {
            ArrayParts parts = arrayParts(pt, q);
            return CSharpType.text(parts.element() + String.join("", parts.specifiers()));
        }
        if (pt.wildcard() != null) {
            if (pt.wildcard().isUnbound() || pt.typeInfo() == null && pt.typeParameter() == null) {
                CSharpContext.message(CSharpPrintCode.WILDCARD_AS_BOUND, null, "?");
                return CSharpType.of("object");
            }
            CSharpContext.message(CSharpPrintCode.WILDCARD_AS_BOUND, null, pt.toString());
        }
        List<TypeParameter> erased = CSharpContext.erasedTypeParameters();
        if (pt.isTypeParameter()) {
            // in a method C# prints with its type parameters erased (CSharpProgram): the bound
            if (erased.contains(pt.typeParameter())) return CSharpType.text(rawArgument(pt.typeParameter(), q));
            // a generic type's own, of a captured parameter's type: the capture's name (CSharpContext.capturedName)
            String captured = CSharpContext.capturedName(pt.typeParameter());
            return CSharpType.of(captured != null ? captured : CSharpNames.typeParameter(pt.typeParameter()));
        }
        if (!erased.isEmpty()) pt = erasedToWildcards(pt, erased);
        TypeInfo typeInfo = pt.typeInfo();
        if (typeInfo == null) return CSharpType.of("object");
        String fqn = typeInfo.fullyQualifiedName();
        // the unsigned integers (maddi#239): C#'s byte is the unsigned one, Java's byte its sbyte
        if (typeInfo.isUnsigned()) {
            return CSharpType.of("ubyte".equals(typeInfo.simpleName()) ? "byte" : typeInfo.simpleName());
        }
        // its box, as Integer is int?: uint? where it may be null, uint as a type argument
        if (typeInfo.isUnsignedBox()) {
            String value = "UByte".equals(typeInfo.simpleName()) ? "byte" : typeInfo.simpleName().toLowerCase();
            return new CSharpType(value, !typeArgument);
        }
        // C#'s decimal (maddi#239), and its box: decimal? where it may be null, decimal as a type argument
        if (typeInfo.isDecimal()) return CSharpType.of("decimal");
        if (typeInfo.isDecimalBox()) return new CSharpType("decimal", !typeArgument);
        String primitive = "byte".equals(fqn) ? byteName() : PRIMITIVE.get(fqn);
        if (primitive != null) return CSharpType.of(primitive);
        String boxed = "java.lang.Byte".equals(fqn) ? byteName() : BOXED.get(fqn);
        if (boxed != null) return new CSharpType(boxed, !typeArgument);
        String mapped = MAPPED.get(fqn);
        if (mapped != null) return CSharpType.of(mapped);

        List<ParameterizedType> arguments = pt.parameters();
        String nonGeneric = NON_GENERIC.get(fqn);
        if (CSharpContext.get(COLLECTION_AS_ICOLLECTION) && ("java.util.Collection".equals(fqn) || "java.util.Set".equals(fqn))) {
            nonGeneric = "ICollection";
        }
        if (nonGeneric != null && !arguments.isEmpty()
            && arguments.stream().allMatch(a -> a.wildcard() != null && a.wildcard().isUnbound())) {
            // List<?> is any list: C#'s non-generic IList, which every List<T> is
            CSharpContext.using("IComparable".equals(nonGeneric) ? "System" : "System.Collections");
            return CSharpType.of(nonGeneric);
        }
        String covariant = COVARIANT.get(fqn);
        if (covariant != null && arguments.size() == 1 && arguments.getFirst().wildcard() != null
            && arguments.getFirst().wildcard().isExtends() && arguments.getFirst().typeInfo() != null) {
            // Java cannot add to a List<? extends Node>: C#'s covariant read-only interface, IReadOnlyList<Node>,
            // which a List<Block> is
            CSharpContext.using(CSharpBcl.GENERIC);
            CSharpContext.using("System.Linq"); // Contains, on any IEnumerable
            ParameterizedType bound = arguments.getFirst().withWildcard(null);
            return CSharpType.of(covariant + "<" + type(bound, q, true) + ">");
        }
        // Score<?> of Score<Score_ extends Score<Score_>>: no C# argument satisfies the self-bound, the wildcard interface does
        if (CSharpWildcardInterfaces.isWildcardUse(pt)) return CSharpType.of(CSharpWildcardInterfaces.wildcardUse(pt, q));
        // Key<?> of a typed key: the covariant IKey<Attribute>, which every Key<A> is
        if (CSharpCovariantInterfaces.isUse(pt)) return CSharpType.of(CSharpCovariantInterfaces.type(pt, q));
        List<String> printed = new ArrayList<>();
        if (arguments.isEmpty() && !typeInfo.typeParameters().isEmpty()) {
            CSharpContext.message(CSharpPrintCode.RAW_TYPE, null, fqn);
            // R extends Result<R>: the raw Result's argument is Result's own erasure, which is where it stops
            if (!CSharpContext.rawInProgress().add(typeInfo)) {
                typeInfo.typeParameters().forEach(tp -> printed.add("object"));
            } else {
                try {
                    typeInfo.typeParameters().forEach(tp -> printed.add(rawArgument(tp, q)));
                } finally {
                    CSharpContext.rawInProgress().remove(typeInfo);
                }
            }
        }
        for (int i = 0; i < arguments.size(); i++) {
            ParameterizedType a = arguments.get(i);
            // Key<?> where Key<T extends Attribute>: the bound, which satisfies the constraint
            boolean unbound = a.wildcard() != null && a.wildcard().isUnbound() && i < typeInfo.typeParameters().size();
            if (unbound) {
                printed.add(rawArgument(typeInfo.typeParameters().get(i), q));
            } else if (a.wildcard() != null && i < typeInfo.typeParameters().size() && exact(a, typeInfo.typeParameters().get(i))) {
                // ? extends B of an out parameter is B: C#'s declaration-site variance says what Java's wildcard said
                printed.add(argument(a.withWildcard(null), q));
            } else {
                printed.add(ownArgument(typeInfo, i, a, q));
            }
        }
        LibraryMapping.TypeMapping bcl = CSharpContext.libraries().type(CSharpContext.program().libraryType(pt));
        String name = bcl != null ? bcl(bcl, printed, arguments, q) : name(typeInfo, q);
        if (bcl == null) {
            String inner = innerOfGeneric(typeInfo, name, printed);
            if (inner != null) return CSharpType.of(inner);
        }
        // an Optional's mapping is its argument, {0?}
        CSharpType type = bcl != null ? CSharpType.text(name)
                : CSharpType.of(printed.isEmpty() ? name : name + "<" + String.join(", ", printed) + ">");
        return type.orNull(!typeArgument && valueReference(pt));
    }

    /** Wildcard argument {@code a} at {@code tp} is its bound exactly: {@code ? extends B} at an {@code out}, {@code ? super B} at an {@code in}. */
    private static boolean exact(ParameterizedType a, TypeParameter tp) {
        String variance = CSharpContext.program().variance(tp);
        return variance != null && (a.typeInfo() != null || a.typeParameter() != null)
               && (a.wildcard().isExtends() ? "out" : "in").equals(variance);
    }

    /**
     * An inner class of a generic class, {@code ElementAwareArrayList<T>.Entry}: Java's arguments are its outer types'
     * first, then its own (as the Java printer's {@code distributeTypeParameters} has them), and C# writes each on its
     * own segment, {@code ElementAwareArrayList<T>.Entry}, not {@code ElementAwareArrayList.Entry<T>}. A name in scope
     * by its simple name is the outer type's own instance, {@code Entry}. Without the outer types' arguments, as
     * {@code DownstreamIterator} is written inside its outer class, a qualified name has the enclosing type's own
     * type parameters, or their bounds outside it. Null when no outer type of the name is generic.
     */
    private static String innerOfGeneric(TypeInfo typeInfo, String name, List<String> printed) {
        List<TypeInfo> chain = new ArrayList<>();
        chain.add(typeInfo);
        for (TypeInfo t = typeInfo; inner(t); ) {
            t = CstQueries.enclosing(t);
            chain.addFirst(t);
        }
        if (chain.size() == 1 || chain.subList(0, chain.size() - 1).stream().allMatch(t -> t.typeParameters().isEmpty())) {
            return null;
        }
        int own = typeInfo.typeParameters().size();
        if (printed.size() < own) return null;
        List<String> ownArguments = printed.subList(printed.size() - own, printed.size());
        String ownPart = ownArguments.isEmpty() ? "" : "<" + String.join(", ", ownArguments) + ">";
        TypeInfo current = CSharpContext.currentType();
        TypeInfo outer = chain.get(chain.size() - 2);
        if (!name.contains(".")) {
            if (current != null && current.isEnclosedIn(outer)) return name + ownPart;
            // out of the outer class's scope the name is not: Bag<string>.Entry
            name = fromPrimaryType(typeInfo);
        }
        List<String> outerArguments = printed.subList(0, printed.size() - own);
        String[] segments = name.split("\\.");
        if (segments.length < chain.size()) return null;
        int first = segments.length - chain.size();
        StringBuilder sb = new StringBuilder(String.join(".", Arrays.asList(segments).subList(0, first)));
        int end = outerArguments.size();
        List<String> parts = new ArrayList<>();
        for (int i = chain.size() - 2; i >= 0; i--) {
            TypeInfo e = chain.get(i);
            List<String> arguments;
            if (outerArguments.isEmpty()) {
                boolean inside = current != null && current.isEnclosedIn(e);
                ParameterizedType inherited = inside ? null : inheritedOuter(current, e);
                arguments = inherited != null ? inherited.parameters().stream().map(a -> type(a, null, true).toString()).toList()
                        : e.typeParameters().stream()
                        .map(tp -> inside ? CSharpNames.typeParameter(tp) : rawArgument(tp, null)).toList();
            } else {
                int k = e.typeParameters().size();
                if (end < k) return null;
                arguments = outerArguments.subList(end - k, end);
                end -= k;
            }
            parts.addFirst(segments[first + i] + (arguments.isEmpty() ? "" : "<" + String.join(", ", arguments) + ">"));
        }
        if (!sb.isEmpty()) sb.append('.');
        return sb.append(String.join(".", parts)).append('.').append(segments[segments.length - 1]).append(ownPart)
                .toString();
    }

    /**
     * {@code outer} as the code being printed, or a type it is nested in, extends it: an inner class inherited from a
     * generic superclass, {@code FilteringValueSelector<Solution_>.JustInTimeFilteringValueIterator}. Null when none
     * does, or does so raw.
     */
    private static ParameterizedType inheritedOuter(TypeInfo current, TypeInfo outer) {
        for (TypeInfo t = current; t != null; t = CstQueries.enclosing(t)) {
            ParameterizedType seen = CstSupertypes.asSeen(t, outer);
            if (seen != null) return seen.parameters().size() == outer.typeParameters().size() ? seen : null;
        }
        return null;
    }

    /** A nested class whose instances belong to an instance of the enclosing class, which C# keeps nested. */
    private static boolean inner(TypeInfo t) {
        return CstQueries.enclosing(t) != null && t.enclosingMethod() == null && !t.isStatic() && !t.isInterface()
               && !t.typeNature().isEnum() && !t.typeNature().isRecord() && !CSharpNames.hoisted(t);
    }

    /** A library type C# prints without its type arguments: {@code Class<A>}'s {@code Type}. */
    static boolean dropsArguments(TypeInfo t) {
        String fqn = t.fullyQualifiedName();
        if (PRIMITIVE.containsKey(fqn) || BOXED.containsKey(fqn) || MAPPED.containsKey(fqn)) return true;
        LibraryMapping.TypeMapping bcl = CSharpContext.libraries().type(t);
        return bcl != null && !bcl.template().contains("{") && (bcl.template().contains("<") || bcl.dropArguments());
    }

    /**
     * A Java reference type that is a C# value type, which Java's null makes {@code X?} as it makes an
     * {@code Integer} {@code int?}: a boxed primitive, a simple enum (a C# enum), a library type mapped to a struct
     * ({@code Duration}'s {@code TimeSpan}). Not {@code Map.Entry}'s {@code KeyValuePair}: an entry is its map's,
     * and {@code KeyValuePair<K, V>?} would cast every {@code e.Key} of a for-each over the map. A type argument
     * and an array's element are the value type itself: {@code List<E>}, {@code Enum.GetValues<E>()}'s {@code E[]}.
     * A front end's enum or struct, which has a zero instance, is a value type and {@code X?} only where its use is
     * {@code NULLABLE}.
     */
    static boolean valueReference(ParameterizedType pt) {
        if (pt == null || pt.arrays() != 0 || pt.isTypeParameter() || pt.typeInfo() == null) return false;
        if (pt.isBoxedExcludingVoid()) return true;
        TypeInfo typeInfo = pt.typeInfo();
        // a struct or an enum the mapping makes of a JDK type, DateTime of a Date, JavaUnicodeScript of
        // Character.UnicodeScript: nullable unless the policy has it as the value; before a JDK enum's zero instance.
        // Not a C# front end's own struct, System.TimeSpan, which the BCL mapping names TimeSpan too (Polly's
        // DelayAsync(TimeSpan delay) printed TimeSpan?, CS1503): its zero instance decides, below
        if (!CSharpNames.translated(typeInfo) && !(typeInfo.hasZeroInstance() && !typeInfo.typeNature().isEnum())) {
            LibraryMapping.TypeMapping mapped = CSharpContext.libraries().type(typeInfo);
            if (mapped != null && !mapped.ofArgument() && STRUCTS.contains(mapped.name())) {
                return CSharpContext.program().valueReferences() == CSharpProgram.ValueReferences.NULLABLE;
            }
        }
        // a C# enum or struct (a zero instance, maddi#239) is X? only where its use says NULLABLE, its Nullable<X>;
        // a library's too (TimeSpan), where a front end gives it a zero instance
        if (typeInfo.hasZeroInstance()) {
            return pt.nullable() == NullableState.NULLABLE
                   && (!typeInfo.typeNature().isEnum() || CSharpNames.simpleEnum(typeInfo));
        }
        // a translated C# enum: X? unless the policy has it as the value, as sharpen does (ValueReferences.VALUE)
        if (typeInfo.typeNature().isEnum()) {
            return CSharpNames.translated(typeInfo) && CSharpNames.simpleEnum(typeInfo)
                   && CSharpContext.program().valueReferences() == CSharpProgram.ValueReferences.NULLABLE;
        }
        if (CSharpNames.translated(typeInfo)) return false;
        LibraryMapping.TypeMapping bcl = CSharpContext.libraries().type(typeInfo);
        // a struct the mapping makes of a JDK type, DateTime of a Date: nullable unless the policy has it as the value
        return bcl != null && !bcl.ofArgument() && STRUCTS.contains(bcl.name())
               && CSharpContext.program().valueReferences() == CSharpProgram.ValueReferences.NULLABLE;
    }

    /** {@link #qualified} where the type is an expression, a static call's owner: a member of its name hides it. */
    static String qualifiedInExpression(LibraryMapping.TypeMapping bcl) {
        return CSharpContext.with(EXPRESSION, true, () -> qualified(bcl));
    }

    /**
     * A library type's template, qualified with its namespace where its name is ambiguous: {@code System.IO.IOException}
     * where the program has an {@code IOException} of its own, or another mapping writes one (where both usings are
     * in scope C# finds the name ambiguous, CS0104).
     */
    static String qualified(LibraryMapping.TypeMapping bcl) {
        String template = bcl.template();
        if (bcl.namespace() == null || template.isEmpty() || !Character.isUpperCase(template.charAt(0))) return template;
        int cut = template.indexOf('<');
        String name = cut < 0 ? template : template.substring(0, cut);
        if (name.indexOf('.') >= 0) return template;
        boolean ambiguous = CSharpContext.program().ambiguous(name) || CSharpContext.libraries().ambiguous(name)
                            // in an expression a member hides it (jsoup's Element.Attributes() and its left-out
                            // Attributes type); a type's position looks for types only (Type Type())
                            || CSharpContext.get(EXPRESSION) && CSharpContext.currentType() != null && memberNamed(List.of(name), true);
        // global::, as a namespace's first segment may be a member's name too: TimeProvider.System, in a subclass
        if (!ambiguous && inNamespacePath(name)) return "global::" + bcl.namespace() + "." + template;
        return ambiguous ? bcl.namespace() + "." + template : template;
    }

    /**
     * A namespace of that name is in scope where the code is: in {@code Serilog.Sinks.File.Tests}, {@code File} is the
     * namespace {@code Serilog.Sinks.File}, so {@code System.IO.File} is written out (CS0234).
     */
    private static boolean inNamespacePath(String name) {
        TypeInfo current = CSharpContext.currentType();
        if (current == null || current.packageName() == null) return false;
        String namespace = CSharpNames.namespace(current.packageName(), CSharpNames.translated(current));
        return CSharpContext.program().namespaceInScope(name, namespace);
    }

    /**
     * A JDK type in C# ({@link CSharpBcl}): its name with the type arguments, or its pattern of them, {@code {0}} as a
     * type argument and {@code {0?}} as a type ({@code Optional<Integer>} is {@code int?}).
     */
    private static String bcl(LibraryMapping.TypeMapping bcl, List<String> printed, List<ParameterizedType> arguments,
                              Qualification q) {
        if (bcl.namespace() != null) CSharpContext.using(bcl.namespace());
        String template = qualified(bcl);
        if (!template.contains("{")) {
            return printed.isEmpty() || template.contains("<") || bcl.dropArguments() ? template
                    : template + "<" + String.join(", ", printed) + ">";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < template.length(); i++) {
            char c = template.charAt(i);
            if (c == '{') {
                int close = template.indexOf('}', i);
                String token = template.substring(i + 1, close);
                int index = Integer.parseInt(token.replace("?", ""));
                if (token.endsWith("?")) {
                    sb.append(index < arguments.size() ? type(arguments.get(index), q, false).toString() : "object");
                } else {
                    sb.append(index < printed.size() ? printed.get(index) : "object");
                }
                i = close;
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /**
     * A type's name without type arguments, qualified as far as the Java printer would qualify it: {@code Inner},
     * {@code Outer.Inner}, or with the namespace. Each type segment is named by {@link CSharpNames#type}.
     */
    public static String name(TypeInfo typeInfo, Qualification q) {
        if (!CSharpContext.printing()) return CSharpContext.scoped(CSharpProgram.NONE, () -> name(typeInfo, q));
        String mapped = MAPPED.get(typeInfo.fullyQualifiedName());
        if (mapped != null) return mapped;
        LibraryMapping.TypeMapping bcl = CSharpContext.libraries().type(typeInfo);
        if (bcl != null) {
            // Func<{0}, bool> is named Func
            if (bcl.namespace() != null) CSharpContext.using(bcl.namespace());
            String template = bcl.template();
            int angle = template.indexOf('<');
            if (bcl.ofArgument()) return "object";
            String name = qualified(bcl);
            int cut = name.indexOf('<');
            return cut < 0 ? name : name.substring(0, cut);
        }
        if (!CSharpNames.translated(typeInfo)) {
            CSharpContext.message(CSharpPrintCode.UNMAPPED_JDK, null, typeInfo.fullyQualifiedName());
        }
        if (shadowedByMember(typeInfo) || ambiguousHere(typeInfo)) {
            // VideoContent.Video() hides the type Video in VideoContent's code
            String namespace = CSharpNames.namespace(typeInfo);
            String fromPrimary = fromPrimaryType(typeInfo);
            return namespace.isEmpty() ? fromPrimary : namespace + "." + fromPrimary;
        }
        if (nestedInHeader(typeInfo)) {
            // a positional record's parameter list does not see the record's own nested types: R(R.Kind? Kind)
            if (typeInfo.primaryType() != null) CSharpContext.referenced(CSharpNames.topLevel(typeInfo));
            return fromPrimaryType(typeInfo);
        }
        if (interfaceMemberOutside(typeInfo)) {
            // #186: Plain implements Factory and names Template; C# does not inherit an interface's member types:
            // the interface as it is named here, then the member type
            return name(CstQueries.enclosing(typeInfo), q) + "." + CSharpNames.type(typeInfo);
        }
        if (outOfHoistedScope(typeInfo)) {
            // CustomList<T>.CustomEnumerator hoisted beside its primary type names CustomList, nested in that
            // primary type: Java's scope has it, C#'s does not (AutoMapper's UnitTests)
            if (typeInfo.primaryType() != null) CSharpContext.referenced(CSharpNames.topLevel(typeInfo));
            return fromPrimaryType(typeInfo);
        }
        if (q == null) {
            CSharpContext.referenced(typeInfo);
            return CSharpNames.type(typeInfo);
        }
        TypeNameRequired required = q.qualifierRequired(typeInfo);
        if (required == TypeNameImpl.Required.SIMPLE && namespaceHidesNested(typeInfo)) {
            // When_x.Source named outside When_x, where AutoMapper.UnitTests.Source is a namespace (CS0118): a using
            // static comes after the namespace's members
            if (typeInfo.primaryType() != null) CSharpContext.referenced(CSharpNames.topLevel(typeInfo));
            return fromPrimaryType(typeInfo);
        }
        if (required == TypeNameImpl.Required.SIMPLE) {
            CSharpContext.referenced(typeInfo);
            return CSharpNames.type(typeInfo);
        }
        String fromPrimary = fromPrimaryType(typeInfo);
        if (required == TypeNameImpl.Required.QUALIFIED_FROM_PRIMARY_TYPE
            || required == TypeNameImpl.Required.QUALIFIED_FROM_PRIMARY_TYPE_FOLLOW_EXISTING) {
            // Outer.Inner: Outer must be in scope
            if (typeInfo.primaryType() != null) CSharpContext.referenced(CSharpNames.topLevel(typeInfo));
            return fromPrimary;
        }
        String namespace = CSharpNames.namespace(typeInfo);
        return namespace.isEmpty() ? fromPrimary : namespace + "." + fromPrimary;
    }

    /** The type's top-level name is ambiguous (see {@link CSharpProgram}) and it is not of the printed namespace. */
    private static boolean ambiguousHere(TypeInfo typeInfo) {
        if (!CSharpNames.translated(typeInfo) || typeInfo.isAnonymous()) return false;
        TypeInfo top = CSharpNames.topLevel(typeInfo);
        // a dependency's type named as one of System's, iText commons's Action beside System.Action (CS0104): the
        // program's analysis has the module's own types only
        String name = CSharpNames.type(top);
        if (!CSharpContext.program().ambiguous(name) && !CSharpProgramNames.systemTypeName(name)) return false;
        TypeInfo current = CSharpContext.currentType();
        return current == null || !CSharpNames.namespace(current).equals(CSharpNames.namespace(typeInfo));
    }

    /**
     * A member of the type being printed, of a type it is nested in, or of their superclasses, has the type's simple
     * C# name: in C#, the member hides the type. In an expression a property too, a getter's {@code StreamKind}: C#
     * lets a property of the type itself be read as the type ("Color Color"), not one of its {@code StreamKind?}.
     */
    private static boolean shadowedByMember(TypeInfo typeInfo) {
        if (!CSharpNames.translated(typeInfo) || typeInfo.isAnonymous()) return false;
        // the name printed first: the top-level type's; in an expression, the type's own too, where it is in scope by
        // its simple name, and a property's
        boolean expression = CSharpContext.get(EXPRESSION);
        List<String> names = expression
                ? List.of(CSharpNames.type(CSharpNames.topLevel(typeInfo)), CSharpNames.type(typeInfo))
                : List.of(CSharpNames.type(CSharpNames.topLevel(typeInfo)));
        return memberNamed(names, expression);
    }

    /**
     * A member of the type being printed (or of its enclosing types and superclasses), a property too, is
     * {@code name}; a field too, by its C# name: PdfName's constant Encoding, MetaFont's field that is the property
     * Encoding.
     */
    static boolean memberHides(String name) {
        if (memberNamed(List.of(name), true)) return true;
        for (TypeInfo t = CSharpContext.currentType(); t != null; t = CstQueries.enclosing(t)) {
            for (TypeInfo c : CstQueries.classChain(t)) {
                if (!CSharpNames.translated(c)) break;
                if (c.fields().stream().anyMatch(f -> !f.isSynthetic() && name.equals(CSharpNames.field(f)))) return true;
            }
        }
        return false;
    }

    /**
     * A member of the type being printed, of a type it is nested in, or of their superclasses, has one of these
     * names (in an expression, a property's too): C# finds the member before a type of that name.
     */
    private static boolean memberNamed(List<String> names, boolean expression) {
        CSharpProgram program = CSharpContext.program();
        for (TypeInfo t = CSharpContext.currentType(); t != null; t = CstQueries.enclosing(t)) {
            for (TypeInfo c : CstQueries.classChain(t)) {
                if (!CSharpNames.translated(c)) break;
                if (c.methods().stream().anyMatch(m -> !m.isSynthetic() && (names.contains(CSharpNames.method(m))
                                                                             || expression && program.propertyRead(m) != null
                                                                                && names.contains(program.propertyRead(m))))
                    || c.typeNature().isRecord() && c.fields().stream().anyMatch(f -> !f.isStatic() && names.contains(CSharpNames.field(f)))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** {@code Outer.Inner}, each segment by its C# name. */
    static String fromPrimaryType(TypeInfo typeInfo) {
        List<String> segments = new ArrayList<>();
        for (TypeInfo t = typeInfo; t != null; t = CSharpNames.hoisted(t) ? null : CstQueries.enclosing(t)) {
            segments.addFirst(CSharpNames.type(t));
        }
        return String.join(".", segments);
    }

    /** {@code InnerScore<Score_>} with {@code Score_} erased: {@code InnerScore<?>}. */
    static ParameterizedType erasedToWildcards(ParameterizedType pt, List<TypeParameter> erased) {
        if (pt.parameters().isEmpty()) return pt;
        boolean changed = false;
        List<ParameterizedType> arguments = new ArrayList<>();
        for (ParameterizedType a : pt.parameters()) {
            ParameterizedType e = a.isTypeParameter() && erased.contains(a.typeParameter()) && a.arrays() == 0
                    ? a.withWildcard(WildcardEnum.UNBOUND)
                    : erasedToWildcards(a, erased);
            changed |= e != a;
            arguments.add(e);
        }
        return changed ? pt.withParameters(arguments) : pt;
    }

    /** A raw type's argument for {@code tp}: its bound's erasure, which satisfies the constraint. */
    static String rawArgument(TypeParameter tp, Qualification q) {
        ParameterizedType bound = tp.typeBounds().stream().filter(b -> !b.isJavaLangObject()).findFirst().orElse(null);
        if (bound == null || bound.typeInfo() == null || bound.isTypeParameter()) return "object";
        return type(bound.erased(), q, true).toString();
    }

    /** The {@code i}-th argument of {@code owner}: {@code int?} where the program puts null in it ({@link CSharpNullArguments}). */
    private static String ownArgument(TypeInfo owner, int i, ParameterizedType a, Qualification q) {
        CSharpType printed = typeArgument(a, q);
        return (printed.nullable() ? printed : printed.orNull(CSharpNullArguments.nullable(owner, i, a))).toString();
    }

    /** A type argument: a boxed type is its value type, {@code List<int>}. */
    public static String argument(ParameterizedType pt, Qualification q) {
        return typeArgument(pt, q).toString();
    }

    /** {@link #argument}, for one that asks whether it is nullable or makes it so. */
    static CSharpType typeArgument(ParameterizedType pt, Qualification q) {
        if (!CSharpContext.printing()) return CSharpContext.scoped(CSharpProgram.NONE, () -> typeArgument(pt, q));
        // a front end's struct or enum whose use is Nullable<S> (maddi#239): S? as a type argument too, ValueTask<S?>
        // a box whose use is NULLABLE: a front end's int? (maddi#239), and a Java type argument the analysis or an
        // annotation says may be null; List<Integer> stays List<int>
        boolean nullableBox = pt.arrays() == 0 && pt.isBoxedExcludingVoid() && pt.nullable() == NullableState.NULLABLE;
        return type(pt, q, true).orNull(nullableBox || frontEndValue(pt) && pt.nullable() == NullableState.NULLABLE);
    }

    /** A value type a front end declares or reads (a zero instance): its use's nullness is the declared type's. */
    private static boolean frontEndValue(ParameterizedType pt) {
        if (pt != null && pt.arrays() == 0 && pt.isTypeParameter()) {
            // T? of a T : struct (or unmanaged) is Nullable<T>, as a value type's (maddi#239)
            Set<TypeParameter.Constraint> constraints = pt.typeParameter().constraints();
            return constraints.contains(TypeParameter.Constraint.VALUE_TYPE) || constraints.contains(TypeParameter.Constraint.UNMANAGED);
        }
        return pt != null && pt.arrays() == 0 && pt.typeInfo() != null
               && pt.typeInfo().hasZeroInstance() && !pt.isPrimitiveExcludingVoid();
    }

    /** A library's functional interface that C# has as a delegate: {@code Comparator<T>} as {@code Comparison<T>}. */
    static boolean libraryDelegate(TypeInfo typeInfo) {
        LibraryMapping.TypeMapping mapping = CSharpContext.libraries().type(typeInfo);
        return mapping != null && mapping.delegate() && !CSharpNames.translated(typeInfo);
    }

    /**
     * A type parameter C# leaves unconstrained ({@link #constraints}): its argument may be {@code string?}, so that C#
     * takes its values to be ones that may be null where they go into {@code object} (CS8604).
     */
    static boolean unconstrained(ParameterizedType pt) {
        if (pt == null || pt.arrays() > 0 || !pt.isTypeParameter()) return false;
        TypeParameter tp = pt.typeParameter();
        return tp.typeBounds().stream().allMatch(ParameterizedType::isJavaLangObject)
               && !CSharpContext.program().notNullKey(tp);
    }

    /** {@link #constraints} as they follow a header, each after a space: {@code " where A : IScore<A>"}; "" without. */
    static String constraintClauses(List<TypeParameter> typeParameters, Qualification q) {
        return constraints(typeParameters, q).stream().map(c -> " " + c).collect(Collectors.joining());
    }

    /** The constraints of type parameters: {@code where T : IComparable<T>}; empty when they have no bounds. */
    static List<String> constraints(List<TypeParameter> typeParameters, Qualification q) {
        List<String> constraints = new ArrayList<>();
        for (TypeParameter tp : typeParameters) {
            // a marker interface, E extends EventListener, is no C# type: no constraint
            List<ParameterizedType> bounds = tp.typeBounds().stream().filter(b -> !b.isJavaLangObject()
                    && !(b.typeInfo() != null && b.arrays() == 0
                         && CSharpBcl.MARKERS.contains(b.typeInfo().fullyQualifiedName()))).toList();
            // a dictionary's key (CSharpNotNullKeys), unless a class bound says it already
            boolean notNull = CSharpContext.program().notNullKey(tp)
                              && bounds.stream().noneMatch(b -> b.typeInfo() != null && !b.isTypeParameter()
                                                                && !b.typeInfo().isInterface());
            // where T : class, struct, notnull, unmanaged first, new() last (maddi#239)
            Set<TypeParameter.Constraint> declared = tp.constraints();
            if (bounds.isEmpty() && !notNull && declared.isEmpty()) continue;
            List<String> parts = new ArrayList<>();
            if (declared.contains(TypeParameter.Constraint.UNMANAGED)) parts.add("unmanaged");
            else if (declared.contains(TypeParameter.Constraint.VALUE_TYPE)) parts.add("struct");
            else if (declared.contains(TypeParameter.Constraint.REFERENCE_TYPE)) parts.add("class");
            else if (notNull || declared.contains(TypeParameter.Constraint.NOT_NULL)) parts.add("notnull");
            bounds.forEach(b -> parts.add(of(b, q)));
            if (declared.contains(TypeParameter.Constraint.CONSTRUCTOR) && !declared.contains(TypeParameter.Constraint.VALUE_TYPE)
                && !declared.contains(TypeParameter.Constraint.UNMANAGED)) {
                parts.add("new()");
            }
            // the permission, last; alone it is a where clause of its own
            if (declared.contains(TypeParameter.Constraint.ALLOWS_REF_STRUCT)) parts.add("allows ref struct");
            constraints.add("where " + CSharpNames.typeParameter(tp) + " : " + String.join(", ", parts));
        }
        return constraints;
    }
}
