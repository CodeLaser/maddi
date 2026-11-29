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

package io.codelaser.maddi.cst.print.kotlin;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.info.TypeParameter;
import io.codelaser.maddi.cst.api.statement.IfElseStatement;
import io.codelaser.maddi.cst.api.statement.Statement;
import io.codelaser.maddi.cst.api.type.NullableState;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.LocalVariable;
import io.codelaser.maddi.cst.api.variable.Variable;
import io.codelaser.maddi.cst.impl.analysis.ModificationFacts;
import io.codelaser.maddi.cst.impl.analysis.NullabilityFacts;
import io.codelaser.maddi.cst.impl.analysis.PropertyImpl;
import io.codelaser.maddi.cst.impl.analysis.ValueImpl;
import io.codelaser.maddi.cst.print.translate.PrintMessage;
import io.codelaser.maddi.inspection.api.integration.JavaInspector;
import io.codelaser.maddi.inspection.openjdk.JavaInspectorImpl;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * The printer's side of nullability: verdicts (here by hand, in production maddi-mod's NullabilityPass) put the
 * {@code ?} on declarations, and the {@link KotlinPrintOptions.NullCheck} policy writes {@code !!} or {@code ?.}
 * where a value Kotlin types nullable is used as non-null.
 */
public class TestJavaToKotlinNullability extends CommonJavaToKotlin {

    private static void contains(String kotlin, String expected) {
        assertTrue(strip(kotlin).contains(strip(expected)), () -> "expected\n" + expected + "\nin\n" + kotlin);
    }

    private static String strip(String s) {
        return s.lines().map(String::strip).collect(Collectors.joining("\n"));
    }

    /** NULLABLE for the declarations named here: fields and parameters by name, returns by method, locals by name. */
    private record ByName(Set<String> nullable, Set<String> checked) implements NullabilityFacts {
        ByName(Set<String> nullable) {
            this(nullable, Set.of());
        }

        /** In a call that is an operand of {@code &&}, as {@code v.m()} in {@code v != null && v.m()}. */
        @Override
        public boolean nonNullAt(Expression expression,
                                 Variable variable) {
            return checked.contains("&&" + variable.simpleName());
        }

        /** Known non-null in every statement but the one that checks it, as after {@code if (v == null) return;}. */
        @Override
        public boolean nonNullAt(Statement statement,
                                 Variable variable) {
            return checked.contains(variable.simpleName())
                   && !(statement instanceof IfElseStatement);
        }

        /**
         * {@code "x"}: x is nullable; {@code "x[]"}: x's elements are; {@code "x<>"}, {@code "x<,>"}: its first, second
         * type argument; {@code "x<<>>"}: its first type argument's first.
         */
        private ParameterizedType verdict(String name, ParameterizedType type) {
            ParameterizedType verdict = nullable.contains(name) ? type.withNullable(NullableState.NULLABLE) : null;
            if (nullable.contains(name + "[]")) {
                ParameterizedType array = verdict != null ? verdict : type;
                verdict = array.withComponentType(array.componentType().withNullable(NullableState.NULLABLE));
            }
            for (int i = 0; i < 2; i++) {
                if (!nullable.contains(name + (i == 0 ? "<>" : "<,>"))) continue;
                ParameterizedType generic = verdict != null ? verdict : type;
                List<ParameterizedType> arguments = new ArrayList<>(generic.parameters());
                arguments.set(i, arguments.get(i).withNullable(NullableState.NULLABLE));
                verdict = generic.withParameters(arguments);
            }
            if (nullable.contains(name + "<<>>")) {
                ParameterizedType generic = verdict != null ? verdict : type;
                List<ParameterizedType> arguments = new ArrayList<>(generic.parameters());
                ParameterizedType inner = arguments.getFirst();
                List<ParameterizedType> innerArguments = new ArrayList<>(inner.parameters());
                innerArguments.set(0, innerArguments.getFirst().withNullable(NullableState.NULLABLE));
                arguments.set(0, inner.withParameters(innerArguments));
                verdict = generic.withParameters(arguments);
            }
            return verdict;
        }

        @Override
        public ParameterizedType field(FieldInfo fieldInfo) {
            return verdict(fieldInfo.name(), fieldInfo.type());
        }

        /** By name, or by simple type and name ({@code "String a"}) where overloads share the name. */
        @Override
        public ParameterizedType parameter(ParameterInfo parameterInfo) {
            ParameterizedType type = parameterInfo.parameterizedType();
            if (type.typeInfo() != null && nullable.contains(type.typeInfo().simpleName() + " " + parameterInfo.name())) {
                return type.withNullable(NullableState.NULLABLE);
            }
            return verdict(parameterInfo.name(), type);
        }

        /** {@code "=x"} in checked: what the body assigns to parameter x may be null. */
        @Override
        public ParameterizedType reassignedParameter(ParameterInfo parameterInfo) {
            return checked.contains("=" + parameterInfo.name())
                    ? parameterInfo.parameterizedType().withNullable(NullableState.NULLABLE)
                    : null;
        }

        /**
         * {@code "=m()"} in checked: m's return is decided non-null (a verdict, not the absence of one).
         * {@code "T.m()"}: T's m only, where an override shares the name.
         */
        @Override
        public ParameterizedType returnType(MethodInfo methodInfo) {
            if (checked.contains("=" + methodInfo.name() + "()")) {
                return methodInfo.returnType().withNullable(NullableState.NONNULL);
            }
            if (nullable.contains(methodInfo.typeInfo().simpleName() + "." + methodInfo.name() + "()")) {
                return methodInfo.returnType().withNullable(NullableState.NULLABLE);
            }
            return verdict(methodInfo.name() + "()", methodInfo.returnType());
        }

        /** {@code "super:C"}: class C's superclass with a nullable first type argument. */
        @Override
        public ParameterizedType parentClass(TypeInfo typeInfo) {
            ParameterizedType parent = typeInfo.parentClass();
            if (!nullable.contains("super:" + typeInfo.simpleName()) || parent == null || parent.parameters().isEmpty()) {
                return null;
            }
            List<ParameterizedType> arguments = new ArrayList<>(parent.parameters());
            arguments.set(0, arguments.getFirst().withNullable(NullableState.NULLABLE));
            return parent.withParameters(arguments);
        }

        /** {@code "!x"} in checked: local x is asserted at its declaration. */
        @Override
        public boolean assertedAtDeclaration(MethodInfo method, Element declaration, LocalVariable variable) {
            return checked.contains("!" + variable.simpleName());
        }

        /** {@code "<K>"} in checked: class type parameter K is non-null. */
        @Override
        public boolean nonNullTypeParameter(TypeParameter typeParameter) {
            return checked.contains("<" + typeParameter.simpleName() + ">");
        }

        /** {@code "^x"} in checked: parameter x is declared non-null as its method's precondition. */
        @Override
        public boolean preconditionNonNull(ParameterInfo parameterInfo) {
            return checked.contains("^" + parameterInfo.name());
        }

        /** {@code "%x"} in checked: parameter x's method answers null with its own exception. */
        @Override
        public boolean rejectsNull(ParameterInfo parameterInfo) {
            return checked.contains("%" + parameterInfo.name());
        }

        /** {@code "~x"} in checked: local x is proven unobserved before its first dereference. */
        @Override
        public boolean unobservedBeforeDereference(MethodInfo method, Element declaration, LocalVariable variable) {
            return checked.contains("~" + variable.simpleName());
        }

        @Override
        public ParameterizedType local(MethodInfo method, Element declaration, LocalVariable variable) {
            // "undecided*": a verdict that is no decision, as the pass gives for a degraded method's unreached local
            if (variable.simpleName().startsWith("undecided")) return variable.parameterizedType();
            return verdict(variable.simpleName(), variable.parameterizedType());
        }
    }

    /**
     * jenkins's ExpressionFactory2.JellyMap implements a raw Map: Kotlin forbids {@code MutableMap<*, *>} as a
     * supertype; Java's erasure is {@code MutableMap<Any?, Any?>}, whose members the raw ones override.
     */
    @Test
    public void rawMapSupertype() {
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                class JellyMap implements Map {
                    public Object get(Object key) { return key.toString(); }
                    public void clear() { }
                    public boolean containsKey(Object key) { return get(key) != null; }
                    public boolean containsValue(Object value) { return false; }
                    public Set entrySet() { return new HashSet(); }
                    public boolean isEmpty() { return false; }
                    public Set keySet() { return new HashSet(); }
                    public Object put(Object key, Object value) { return null; }
                    public void putAll(Map t) { }
                    public Object remove(Object key) { return null; }
                    public int size() { return -1; }
                    public Collection values() { return new ArrayList(); }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("key", "value", "t", "get()", "put()", "remove()")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "class JellyMap : MutableMap<Any?, Any?>");
        contains(kotlin, "override fun putAll(t: Map<out Any?, Any?>)");
        compiles(kotlin);
    }

    /**
     * jenkins's LegacySecurityRealm: {@code authenticate} overrides Spring's non-null AuthenticationManager.authenticate,
     * so its Kotlin result is non-null, and the {@code return null} of its block body cannot be: it throws, as an
     * expression body's does (a deliberate behaviour change, reported).
     */
    @Test
    public void nullReturnOfANonNullOverrideThrows() {
        String kotlin = kotlin("""
                package a;
                class Auth { }
                class ContainerAuth extends Auth { }
                interface Manager {
                    Auth authenticate(Auth authentication);
                }
                class Legacy implements Manager {
                    @Override public Auth authenticate(Auth authentication) {
                        if (authentication instanceof ContainerAuth) {
                            return authentication;
                        } else {
                            return null;
                        }
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of()), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "override fun authenticate(authentication: Auth): Auth");
        contains(kotlin, "throw NullPointerException()");
        compiles(kotlin);
    }

    /**
     * jenkins's Run.getLogText(): {@code new AnnotatedLargeText(file, charset, completed, this)}, a raw construction
     * whose nullable {@code T context} takes {@code this}, beside a constructor whose T is non-null: no cast to pick
     * Java's overload, which would name the constructor's own T, out of scope here.
     */
    @Test
    public void thisIntoRawConstructionsTypeParameter() {
        String kotlin = kotlin("""
                package a;
                class LargeText<T> {
                    private final T context;
                    LargeText(String file, boolean completed, T context) { this.context = context; }
                    LargeText(StringBuilder memory, boolean completed, T context) { this.context = context; }
                    LargeText(Integer source, boolean completed, T ctx) { this.context = ctx; }
                    T context() { return context; }
                }
                class Run {
                    LargeText getLogText() { return new LargeText("log", true, this); }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("context", "context()")), KotlinPrintOptions.NullCheck.ASSERT));
        assertFalse(kotlin.contains("as T"), kotlin);
        compiles(kotlin);
    }

    /**
     * jenkins's UrlValidator: {@code UrlValidator(String[] schemes, long options)} only hands its schemes on, through
     * {@code this(schemes, null, options)}, to a constructor that reassigns its own. That parameter is an invariant
     * {@code Array<String>?}, which takes no {@code Array<out String>?}: the first constructor's stays invariant too.
     */
    @Test
    public void arrayHandedOnThroughThisIsInvariant() {
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                class UrlValidator {
                    private static final String[] DEFAULT_SCHEMES = {"http", "https"};
                    private final Set<String> allowedSchemes = new HashSet<>();
                    UrlValidator(String[] schemes, long options) {
                        this(schemes, null, options);
                    }
                    UrlValidator(String[] schemes, String authority, long options) {
                        if (schemes == null) {
                            schemes = DEFAULT_SCHEMES;
                        }
                        for (String s : schemes) allowedSchemes.add(s);
                    }
                    int size() { return allowedSchemes.size(); }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("schemes", "authority")), KotlinPrintOptions.NullCheck.ASSERT));
        assertFalse(kotlin.contains("Array<out String>"), kotlin);
        compiles(kotlin);
    }

    /**
     * jenkins's ArgumentListBuilder: {@code add(Object a, boolean mask)} calls {@code add(a.toString(), mask)}, which
     * Java resolves to {@code add(String a, boolean mask)}. Kotlin finds {@code add(a: Any, …)} and {@code add(a:
     * String?, …)} equally specific for a String, and the parameter's name is {@code a} in both: a cast to
     * {@code String?} picks Java's.
     */
    @Test
    public void nullableBesideWiderOverloadOfTheSameParameterName() {
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                class ArgumentListBuilder {
                    private final List<String> args = new ArrayList<>();
                    ArgumentListBuilder add(Object a, boolean mask) { return add(a.toString(), mask); }
                    ArgumentListBuilder add(String a, boolean mask) {
                        if (a != null) args.add(a);
                        return this;
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("String a")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "as String?)");
        compiles(kotlin);
    }

    /**
     * jenkins's LastGrantedAuthoritiesProperty: {@code new SimpleGrantedAuthority(authenticatedRole)} with a nullable
     * role, into Spring Security 7's {@code @NullMarked} constructor. Kotlin reads the library's parameter as non-null,
     * as Java's caller met the library's own check: the argument is asserted. Guava's {@code @NullMarked}
     * {@code Strings.repeat(string, count)} stands in for the library.
     */
    @Test
    public void nullableIntoNullMarkedLibraryParameter() throws IOException {
        String kotlin = kotlinWithLibrary("""
                package a;
                import com.google.common.base.Strings;
                class Roles {
                    static String twice(String name) { return Strings.repeat(name, 2); }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("name")), KotlinPrintOptions.NullCheck.ASSERT),
                "com/google/common/base");
        contains(kotlin, "Strings.repeat(name!!, 2)");
        compiles(kotlin, List.of("com/google/common/base"));
    }

    /**
     * jenkins's WhoAmI: {@code authorities.add(a.getAuthority())}, Spring Security 7's {@code @Nullable} result into
     * a {@code MutableList<String>}: asserted at the add. Guava's {@code @Nullable String emptyToNull(…)} stands in.
     */
    @Test
    public void nullableLibraryResultIntoNonNullSlot() throws IOException {
        String kotlin = kotlinWithLibrary("""
                package a;
                import com.google.common.base.Strings;
                import java.util.*;
                class Roles {
                    static List<String> of(String name) {
                        List<String> names = new ArrayList<>();
                        names.add(Strings.emptyToNull(name));
                        return names;
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of()), KotlinPrintOptions.NullCheck.ASSERT),
                "com/google/common/base");
        contains(kotlin, "Strings.emptyToNull(name)!!");
        compiles(kotlin, List.of("com/google/common/base"));
    }

    /**
     * guava's FauxveridesTest: {@code ImmutableSortedSet.copyOf(original)} into {@code <E> copyOf(Collection<? extends
     * E> elements)}, nullable, beside {@code copyOf(Iterable<? extends E> elements)}: the overload-picking cast would
     * name the callee's own E, not in scope at the call. No cast there.
     */
    @Test
    public void overloadPickingCastNotToTheCalleesTypeVariable() {
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                class Sets {
                    static <E> Set<E> copyOf(Iterable<? extends E> elements) { return new HashSet<>(); }
                    static <E> Set<E> copyOf(Collection<? extends E> elements) {
                        return elements == null ? new HashSet<>() : new HashSet<>(elements);
                    }
                    static Set<String> of(List<String> original) { return copyOf(original); }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("Collection elements")), KotlinPrintOptions.NullCheck.ASSERT));
        assertFalse(kotlin.contains("as MutableCollection<out E>"), kotlin);
    }

    /**
     * jenkins's ApiTokenStore: {@code Objects.requireNonNullElseGet(expirationDate, LocalDate::now)} of a nullable
     * date, whose T Kotlin infers nullable, and the result with it: Kotlin's elvis.
     */
    @Test
    public void requireNonNullElseAsElvis() {
        String kotlin = kotlin("""
                package a;
                import java.time.LocalDate;
                import java.util.Objects;
                class Tokens {
                    static int year(LocalDate expirationDate, String name) {
                        LocalDate expiration = Objects.requireNonNullElseGet(expirationDate, LocalDate::now);
                        String label = Objects.requireNonNullElse(name, "none");
                        String other = Objects.requireNonNullElseGet(name, () -> "x" + expiration.getYear());
                        return expiration.getYear() + label.length() + other.length();
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("expirationDate", "name")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "(expirationDate ?: LocalDate.now())");
        contains(kotlin, "(name ?: \"none\")");
        compiles(kotlin);
    }

    /**
     * jenkins's InstallUtil: a block lambda into a {@code Function<Provider<InstallState>, InstallState>} returns
     * {@code getDefaultInstallState()} early and {@code states.get(current)} last, values Kotlin types nullable, into a
     * result the verdicts hold non-null: both asserted, as a single-expression lambda's value is.
     */
    @Test
    public void blockLambdaReturnsAsserted() {
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                import java.util.function.Function;
                class Install {
                    static String fallback() { return null; }
                    static List<Function<String, String>> chain(String current) {
                        List<Function<String, String>> filters = new ArrayList<>();
                        filters.add(input -> {
                            if (current == null) {
                                return fallback();
                            }
                            Map<String, String> states = new HashMap<>();
                            states.put("a", "b");
                            return states.get(current);
                        });
                        return filters;
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("fallback()", "current"), Set.of("=apply()")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "return@lambda fallback()!!");
        contains(kotlin, "states.get(current)!!");
        compiles(kotlin);
    }

    /**
     * jenkins's HyperlinkNote extends the raw ConsoleNote: {@code annotate(Object context)} overrides
     * {@code annotate(T context)}, an Any? through the erased supertype ConsoleNote<Any?>, whatever the verdict says.
     */
    @Test
    @SuppressWarnings("rawtypes")
    public void overrideOfRawTypeVariable() {
        String kotlin = kotlin("""
                package a;
                abstract class Note<T> {
                    abstract String annotate(T context, int pos);
                }
                class Hyperlink extends Note {
                    @Override
                    String annotate(Object context, int pos) {
                        return String.valueOf(context) + pos;
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of()), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "annotate(context: Any?, pos: Int)");
        compiles(kotlin);
    }

    /**
     * nacos's UtilsAndCommons: {@code metadataMap = toObj(json, new TypeReference<Map<String, String>>() {})}, the
     * call's T fixed by the anonymous class, into a local whose values are nullable: the supertype takes the target's
     * type, Kotlin's T being invariant.
     */
    @Test
    public void typeReferenceFromTarget() {
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                abstract class TypeRef<T> { }
                class Json {
                    @SuppressWarnings("unchecked")
                    static <T> T toObj(String json, TypeRef<T> ref) {
                        return (T) new HashMap<String, String>();
                    }
                    static int parse(String json) {
                        Map<String, String> metadataMap = new HashMap<>();
                        metadataMap.put("k", null);
                        metadataMap = toObj(json, new TypeRef<Map<String, String>>() { });
                        return metadataMap.size();
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("metadataMap<,>")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "object : TypeRef<MutableMap<String, String?>>()");
        compiles(kotlin);
    }

    /**
     * jenkins's IdStrategy: {@code applyPatternRepeatedly(…, this::convertPseudoUnicode)}, whose {@code Character}
     * result is printed {@code Char?} for its JVM signature, into a {@code Function<String, Character>}, Kotlin's
     * {@code Function<String, Char>}: the verdicts hold it non-null, and the reference asserts it.
     */
    @Test
    public void referenceToABoxedAbiResult() {
        String kotlin = kotlin("""
                package a;
                import java.util.function.Function;
                public class Ids {
                    public Character convert(String group) {
                        return (char) Integer.parseInt(group.substring(1), 16);
                    }
                    public String apply(String id, Function<String, Character> converter) {
                        return id + converter.apply(id);
                    }
                    public String fromFilename(String filename) {
                        return apply(filename, this::convert);
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of()), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "fun convert(group: String): Char?");
        contains(kotlin, "{ this.convert(it)!! }");
        compiles(kotlin);
    }

    /**
     * jenkins's RedactSecretJsonInErrorMessageSanitizer: the verdicts know the loop variable non-null, as Java does,
     * where Kotlin's over a raw List is an Any? that no fact smart-casts: still asserted.
     */
    @Test
    public void rawLoopVariableKnownNonNullByTheVerdicts() {
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                class Redact {
                    @SuppressWarnings("rawtypes")
                    static int names(List items, Set<String> keys) {
                        for (Object o : items) {
                            if (o instanceof String) keys.add((String) o);
                            else System.out.println("Unsupported type " + o.getClass().getName());
                        }
                        return keys.size();
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of(), Set.of("o")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "o!!.javaClass");
        compiles(kotlin);
    }

    /**
     * jenkins's XStreamDOM.toDOM: new XStreamDOM(tagName, attributes.toArray(new String[0]), …) into a constructor
     * whose String[] the verdicts make an Array<String?>: Kotlin's arrays are invariant, toTypedArray<String?>().
     */
    @Test
    public void toArrayIntoANullableElementConstructorParameter() {
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                class Dom {
                    private final String tag;
                    private final String[] attributes;
                    Dom(String tag, String[] attributes) {
                        this.tag = tag;
                        this.attributes = attributes;
                    }
                    static Dom of(String tag, List<String> names) {
                        return new Dom(tag, names.toArray(new String[0]));
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("attributes[]")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "toTypedArray<String?>()");
        compiles(kotlin);
    }

    /**
     * jenkins's RedactSecretJsonInErrorMessageSanitizer and RobustReflectionConverter: for (Object o : …) over a raw
     * List or a Collection<?>. Kotlin's loop variable is an Any?, whatever its verdict: asserted at a dereference and
     * into a non-null parameter.
     */
    @Test
    public void loopVariableOverARawOrStarCollection() {
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                class Redact {
                    static void use(Object x) { System.out.println(x.hashCode()); }
                    @SuppressWarnings("rawtypes")
                    static String names(List items) {
                        StringBuilder sb = new StringBuilder();
                        for (Object o : items) sb.append(o.getClass().getName());
                        return sb.toString();
                    }
                    static void all(Collection<?> items) {
                        for (Object obj : items) use(obj);
                    }
                    @SuppressWarnings({"rawtypes", "serial"})
                    static class JsonArray extends ArrayList { }
                    static void json(JsonArray array) {
                        for (Object element : array) use(element);
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of()), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "o!!.javaClass");
        contains(kotlin, "use(obj!!)");
        // jenkins's JSONArray: a class of its own over a raw List
        contains(kotlin, "use(element!!)");
        compiles(kotlin);
    }

    /**
     * jenkins's Node.getLabelCloud: {@code new TagCloud<LabelAtom>(labels, Label::getTiedJobCount)}, the verdicts'
     * {@code TagCloud<LabelAtom?>}: the WeightFunction takes the nullable element, so the reference asserts it.
     */
    @Test
    public void unboundReferenceIntoANullableConstructedArgument() {
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                class Label {
                    int getTiedJobCount() { return 0; }
                }
                class TagCloud<T> {
                    interface WeightFunction<T> { float weight(T item); }
                    TagCloud(Iterable<? extends T> all, WeightFunction<T> f) { }
                }
                class Node {
                    Set<Label> labels() { return new HashSet<>(); }
                    TagCloud<Label> getLabelCloud() {
                        return new TagCloud<Label>(labels(), Label::getTiedJobCount);
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("getLabelCloud()<>")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "{ it!!.getTiedJobCount().toFloat() }");
        compiles(kotlin);
    }

    /**
     * jenkins's XmlFile: {@code Map<Object, Void> beingWritten}, {@code put(o, null)}: a Void the verdicts make nullable
     * is a Unit?. Only guava's annotated {@code <@Nullable Void>} is printed Unit, as the unannotated one is.
     */
    @Test
    public void verdictNullableVoidArgument() {
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                import java.util.concurrent.Callable;
                class Xml {
                    private final Map<Object, Void> beingWritten = Collections.synchronizedMap(new IdentityHashMap<>());
                    private final Callable<Void> task = () -> null;
                    void write(Object o) throws Exception {
                        beingWritten.put(o, null);
                        beingWritten.remove(o);
                        task.call();
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("beingWritten<,>", "task<>")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "MutableMap<Any, Unit?>");
        // jenkins's Queue, Label: elsewhere the anonymous classes and futures a Void meets are printed Unit
        contains(kotlin, "Callable<Unit>");
        compiles(kotlin);
    }

    /**
     * nacos's GrpcConnection, {@code synchronized (streamObserver)} of a nullable field, and NacosServiceLoader's
     * {@code instance.getClass()} of a T: Java throws for a null at both; Kotlin's synchronized and javaClass take an
     * Any. Asserted.
     */
    @Test
    public void synchronizedAndGetClassAsserted() {
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                class Conn {
                    private Object observer;
                    static final Set<Class<?>> SEEN = new HashSet<>();
                    void send() {
                        synchronized (observer) {
                            observer.notify();
                        }
                    }
                    static <T> void cache(T instance) {
                        SEEN.add(instance.getClass());
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("observer")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "synchronized(observer!!)");
        contains(kotlin, "instance!!.javaClass");
        compiles(kotlin);
    }

    /**
     * nacos's ServerLoaderController: {@code list.sort(Comparator.comparing(ServerLoaderMetrics::getAddress))}, a
     * getter whose String key is nullable: no Comparable for Kotlin, Java throws at the null. A lambda asserting it.
     */
    @Test
    public void comparingNullableGetter() {
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                class Metrics {
                    private String address;
                    String getAddress() {
                        return address;
                    }
                    static void sort(List<Metrics> list) {
                        list.sort(Comparator.comparing(Metrics::getAddress));
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("getAddress()", "address")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "e.getAddress()!!");
        compiles(kotlin);
    }

    @Language("java")
    private static final String EARLY = """
            package a;
            import java.util.*;
            class D {
                final List<String> seen = new ArrayList<>();
                String find(String k) { return k.isEmpty() ? null : k; }
                int early(String k) {
                    String s = find(k);
                    seen.add(s);
                    return s.length();
                }
                int late(String k) {
                    String t = find(k);
                    return t.length();
                }
            }
            """;

    /**
     * A local the pass asserts at its declaration, because Java dereferences it unconditionally further on: the `!!`
     * is the declaration's, a behaviour change of its own (the null no longer reaches `seen`), and reported as such.
     */
    /**
     * guava's LocalCache<K, V>, null-marked: the verdicts hold K and V non-null, which Kotlin bounds by Any; a
     * method's own T stays as it is, and so does a class type parameter they leave nullable.
     */
    @Test
    public void nonNullClassTypeParameters() {
        KotlinPrintOptions options = new KotlinPrintOptions(new ByName(Set.of(), Set.of("<K>", "<V>", "<U>")),
                KotlinPrintOptions.NullCheck.ASSERT);
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                class Cache<K, V> {
                    final Map<K, V> map = new HashMap<>();
                    V get(K key) { return map.get(key); }
                    <T> T first(List<T> list) { return list.get(0); }
                    static <U> Cache<U, U> of(U u) { return new Cache<>(); }
                    static class Entry<E> { E e; }
                }
                """, options);
        contains(kotlin, "class Cache<K : Any, V : Any>");
        contains(kotlin, "fun <U : Any> of(");
        contains(kotlin, "class Entry<E>");
        contains(kotlin, "fun <T> first(");
        compiles(kotlin);
    }

    /**
     * Null-marked bounds into signatures: an override repeats the overridden's {@code E : Any} (guava's
     * AllEqualOrdering), whatever the verdict of its own E; a static method's {@code ? super @NonNull V} parameter is
     * an {@code in V & Any} (Maps.difference into an Equivalence<T : Any>); {@code <T extends @NonNull B>} of a
     * nullable-bounded B is {@code T : B & Any} (TypeToInstanceMap.getInstance into a TypeToken<T : Any>).
     */
    @Test
    public void nonNullBoundsInSignatures() {
        KotlinPrintOptions options = new KotlinPrintOptions(new ByName(Set.of(), Set.of("<E>", "<T>", "<F>")),
                KotlinPrintOptions.NullCheck.ASSERT);
        String kotlin = kotlinInWorld("""
                package a;
                import java.util.*;
                import org.jspecify.annotations.NonNull;
                import org.jspecify.annotations.Nullable;
                abstract class Eq<T> { abstract boolean same(T a, T b); }
                abstract class Order<X> {
                    <E> List<E> copy(Iterable<E> elements) { return new ArrayList<>(); }
                    <S extends @NonNull X> List<S> sorted(Iterable<S> elements) { return new ArrayList<>(); }
                }
                class AllEqual extends Order<@Nullable Object> {
                    @Override <F> List<F> copy(Iterable<F> elements) { return new ArrayList<>(); }
                    @Override <R extends @Nullable Object> List<R> sorted(Iterable<R> elements) { return new ArrayList<>(); }
                }
                class Diff {
                    static <V extends @Nullable Object> boolean differ(V a, V b, Eq<? super @NonNull V> eq) {
                        return a != null && b != null && !eq.same(a, b);
                    }
                    static <A extends @Nullable Object> A[] concat(A[] first, Class<@NonNull A> type) { return first; }
                }
                class Tok<T> { }
                interface Instances<B extends @Nullable Object> {
                    <T extends @NonNull B> @Nullable T get(Tok<T> type);
                }
                """, options, t -> { });
        contains(kotlin, "fun <F : Any> copy(");
        contains(kotlin, "eq: Eq<in V & Any>");
        contains(kotlin, "fun <T : B & Any> get(");
        contains(kotlin, "fun <S : X & Any> sorted(");
        contains(kotlin, "fun <R : Any> sorted(");
        contains(kotlin, "type: Class<A>");
    }

    /**
     * guava's LocalCache<K : Any, V : Any> overrides Map's merge and computeIfPresent: their V & Any is just V, as
     * Kotlin takes an intersection only of a nullable-bounded type variable.
     */
    @Test
    public void mapDefaultsOfANonNullTypeParameter() {
        KotlinPrintOptions options = new KotlinPrintOptions(new ByName(Set.of(), Set.of("<K>", "<V>")),
                KotlinPrintOptions.NullCheck.ASSERT);
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                import java.util.function.*;
                class Cache<K, V> extends AbstractMap<K, V> {
                    final Map<K, V> map = new HashMap<>();
                    @Override public Set<Entry<K, V>> entrySet() { return map.entrySet(); }
                    @Override public V merge(K key, V value, BiFunction<? super V, ? super V, ? extends V> function) {
                        return map.merge(key, value, function);
                    }
                }
                """, options);
        assertFalse(kotlin.contains("V & Any"), kotlin);
        compiles(kotlin);
    }

    @Test
    public void assertedAtDeclaration() {
        KotlinPrintOptions options = new KotlinPrintOptions(new ByName(Set.of("find()"), Set.of("!s")),
                KotlinPrintOptions.NullCheck.ASSERT);
        String kotlin = kotlin(EARLY, options);
        contains(kotlin, "val s = find(k)!!");
        contains(kotlin, "seen.add(s)");
        List<PrintMessage<KotlinPrintCode>> messages = messages(EARLY.replace("class D", "class D2"), options);
        assertTrue(messages.stream().anyMatch(m -> m.code() == KotlinPrintCode.ASSERT_AT_DECLARATION
                                                   && m.line() == 7), messages.toString());
        // with the linking engine's proof that nothing in between refers to s: INFO, not a behaviour change
        List<PrintMessage<KotlinPrintCode>> proven = messages(EARLY.replace("class D", "class D3"), new KotlinPrintOptions(
                new ByName(Set.of("find()"), Set.of("!s", "~s")), KotlinPrintOptions.NullCheck.ASSERT));
        assertTrue(proven.stream().anyMatch(m -> m.code() == KotlinPrintCode.ASSERT_AT_DECLARATION_UNOBSERVED
                                                 && m.severity() == PrintMessage.Severity.INFO && m.line() == 7),
                proven.toString());
        // t is not asserted at its declaration: its `!!`, if any, is an ordinary one
        assertTrue(messages.stream().noneMatch(m -> m.code() == KotlinPrintCode.ASSERT_AT_DECLARATION
                                                    && m.line() == 12), messages.toString());
    }

    @Language("java")
    private static final String PRECONDITION = """
            package a;
            class P {
                interface Visitor { void visit(String n); }
                static class Printer implements Visitor {
                    public void visit(String n) { System.out.println(n.length()); }
                }
                static String find(String k) { return k.isEmpty() ? null : k; }
                static void go(Visitor v, String k) {
                    v.visit(find(k));
                }
            }
            """;

    /**
     * CodeLaser/maddi#125: a parameter the pass declares non-null as a precondition of its override family (the
     * verdict is the family's: the printer prints it as given on the interface and on the override). The caller that
     * may pass null asserts, and the NullPointerException moves from the method's body to the call, a behaviour
     * change reported at each declaration.
     */
    @Test
    public void preconditionNonNull() {
        KotlinPrintOptions options = new KotlinPrintOptions(new ByName(Set.of("find()"), Set.of("^n")),
                KotlinPrintOptions.NullCheck.ASSERT);
        String kotlin = kotlin(PRECONDITION, options);
        contains(kotlin, "fun visit(n: String)");
        contains(kotlin, "override fun visit(n: String)");
        contains(kotlin, "v.visit(find(k)!!)");
        List<PrintMessage<KotlinPrintCode>> messages = messages(PRECONDITION.replace("class P {", "class P2 {"), options);
        List<PrintMessage<KotlinPrintCode>> preconditions = messages.stream()
                .filter(m -> m.code() == KotlinPrintCode.PRECONDITION_NON_NULL).toList();
        Assertions.assertEquals(List.of(3, 5), preconditions.stream().map(PrintMessage::line).distinct().sorted().toList(),
                messages.toString());
        assertTrue(preconditions.stream().allMatch(m -> m.severity() == PrintMessage.Severity.BEHAVIOUR_CHANGE
                && m.detail().equals("the NPE moves from visit's body to the call")), preconditions.toString());
        // not a precondition: no message, though the parameter is just as non-null
        List<PrintMessage<KotlinPrintCode>> none = messages(PRECONDITION.replace("class P {", "class P3 {"),
                new KotlinPrintOptions(new ByName(Set.of("find()")), KotlinPrintOptions.NullCheck.ASSERT));
        assertTrue(none.stream().noneMatch(m -> m.code() == KotlinPrintCode.PRECONDITION_NON_NULL), none.toString());
    }

    @Language("java")
    private static final String INFERRED_LAMBDA_PARAMETERS = """
            package a;
            import java.io.IOException;
            import java.io.InputStream;
            import java.util.Map;
            class L {
                static InputStream open(String name) { return null; }
                static void consume(InputStream stream) throws IOException { stream.read(); }
                static void check(String key, Object value) { System.out.println(key.length()); }
                static void read(String name) throws IOException {
                    try (InputStream stream = open(name)) {
                        consume(stream);
                    }
                }
                static void all(Map<String, Object> map) {
                    map.forEach((key, value) -> check(key, value));
                }
            }
            """;

    /**
     * A lambda parameter Kotlin types by inference, not by its verdict: {@code use}'s is its receiver's type
     * (fernflower's {@code loader.getClassStream(name).use { in -> StructClass.create(in, ...) }}), forEach's
     * {@code key} the receiver's key type (langchain4j's {@code metadata.forEach { key, value -> validate(key, value) }}
     * on a {@code Map<String?, *>}). Into a non-null parameter both need their {@code !!}.
     */
    @Test
    public void inferredLambdaParameters() {
        String kotlin = kotlin(INFERRED_LAMBDA_PARAMETERS, new KotlinPrintOptions(new ByName(Set.of("open()", "map<>")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "open(name).use { stream ->");
        contains(kotlin, "consume(stream!!)");
        contains(kotlin, "check(key!!, value)");
        // without the nullable receivers: no assertion
        String plain = kotlin(INFERRED_LAMBDA_PARAMETERS.replace("class L {", "class L2 {"),
                new KotlinPrintOptions(new ByName(Set.of()), KotlinPrintOptions.NullCheck.ASSERT));
        contains(plain, "consume(stream)");
        contains(plain, "check(key, value)");
    }

    @Language("java")
    private static final String STREAMS = """
            package a;
            import java.util.*;
            class S {
                static int size(String s) { return s.length(); }
                int total(List<String> items) { return items.stream().mapToInt(S::size).sum(); }
                Optional<String> any(List<String> items) { return items.stream().filter(t -> t.isEmpty()).findAny(); }
                Optional<String> last(Optional<String> o) { return o.map(t -> { if (t.isEmpty()) return null; return t; }); }
                Optional<String> plain(List<String> names) { return names.stream().findFirst(); }
                long nulls(List<String> items) { return items.stream().filter(Objects::isNull).count(); }
                String upper(String s) { return s.toUpperCase(); }
                List<String> uppers(List<String> items) { return items.stream().map(this::upper).toList(); }
                static String str(Object o) { return o.toString(); }
                static int pick(String text) { return text == null ? 0 : 1; }
                static int pick(Integer number) { return 2; }
                static int none() { return pick((String) null); }
                static int count(String... ss) { return ss == null ? 0 : ss.length; }
                static int noArray() { return count((String[]) null); }
                boolean empty(Collection<?> c) { return c.stream().map(S::str).anyMatch(String::isEmpty); }
            }
            """;

    /**
     * Java's Optional never holds null, Kotlin's type argument says what went in: a nullable element or a map lambda
     * that returns null. And a method reference on nullable elements asserts them where its parameter is non-null.
     */
    @Test
    public void streamsOfNullableElements() {
        String kotlin = kotlin(STREAMS, new KotlinPrintOptions(new ByName(Set.of("items<>", "text")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "mapToInt { S.size(it!!) }");
        contains(kotlin, "findAny() as Optional<String>)");
        contains(kotlin, "as Optional<String>)");
        // names' elements are non-null: no cast
        contains(kotlin, "= names.stream().findFirst()");
        // a library's parameter takes the null
        contains(kotlin, "filter(Objects ::isNull)");
        // a bound reference; a Collection<?>'s elements are Any? in Kotlin
        contains(kotlin, "items.map { this.upper(it!!) }.toMutableList()");
        contains(kotlin, "map { S.str(it!!) }");
        // a cast null picks the overload; `null as String` would throw
        contains(kotlin, "pick(null as String?)");
        // a varargs array is spread, which Kotlin cannot do with a nullable one
        contains(kotlin, "count(*(null as Array<String>))");
    }

    @Language("java")
    private static final String LAMBDAS = """
            package a;
            import java.util.*;
            class Lm {
                static class St { int id; List<String> ex() { return id > 0 ? null : new ArrayList<>(); } }
                void sort(List<St> sorted) { Collections.sort(sorted, Comparator.comparingInt(o -> o.id)); }
                String first(Optional<List<St>> o) {
                    return o.map(stats -> stats.isEmpty() ? null : stats.get(0).ex())
                            .map(exprs -> exprs.size() == 1 ? exprs.get(0) : null).orElse(null);
                }
            }
            """;

    /**
     * Lambda parameters Kotlin infers nullable: a key extractor sorting nullable elements (Java throws there too), and
     * an Optional.map after one that may return null (Java never calls it with null; the `!!` cannot throw).
     */
    @Test
    public void inferredNullableLambdaParameters() {
        String kotlin = kotlin(LAMBDAS, new KotlinPrintOptions(new ByName(Set.of("sorted<>", "ex()")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "comparingInt { it!!.id }");
        contains(kotlin, "if (it!!.size == 1)");
    }

    @Language("java")
    private static final String NULLS = """
            package a;
            import java.util.Map;
            class C {
                String name;
                void use(String s) { }
                String find(Map<String, String> m, String k) { return m.get(k); }
                int len(Map<String, String> m, String k) { return m.get(k).length(); }
                void m(Map<String, String> m) {
                    use(name);
                    String x = null;
                    x = "a";
                    String y = m.get("k");
                    use(y);
                    for (String s : names()) use(s);
                    String undecided = "u";
                    int undecidedCount = 0;
                }
                java.util.List<String> names() { return null; }
            }
            class D {
                D(java.util.List<String> in) {
                    String x = null;
                    for (String s : in) x = s;
                }
            }
            """;

    private static final KotlinPrintOptions VERDICTS = new KotlinPrintOptions(
            new ByName(Set.of("name", "find()", "x", "names()")), KotlinPrintOptions.NullCheck.ASSERT);

    @Test
    public void declarationsAndAssertions() {
        String kotlin = kotlin(NULLS, VERDICTS);
        contains(kotlin, "var name: String? = null");
        contains(kotlin, "open fun find(m: MutableMap<String, String>, k: String): String? = m.get(k)");
        contains(kotlin, "open fun len(m: MutableMap<String, String>, k: String): Int = m.get(k)!!.length");
        contains(kotlin, "use(name!!)");
        contains(kotlin, "var x: String? = null");
        // no verdict for y: Kotlin infers String? from Map.get, so its use as a non-null argument is asserted
        contains(kotlin, "val y = m.get(\"k\")");
        contains(kotlin, "for (s in names()!!) {");
        // an UNSPECIFIED local verdict is no decision: nullable, except for a primitive
        // declared, then assigned (a val all the same): Kotlin smart-casts after an assignment, not after a typed declaration's initializer
        contains(kotlin, """
                val undecided: String?
                undecided = "u"
                """);
        contains(kotlin, "val undecidedCount = 0");
        // a constructor body is an init block: its locals get their verdicts too
        contains(kotlin, """
                init {
                    var x: String? = null
                """); // Kotlin does not loop over a nullable collection
    }

    @Test
    public void safeCall() {
        String kotlin = kotlin(NULLS, new KotlinPrintOptions(VERDICTS.verdicts(), KotlinPrintOptions.NullCheck.SAFE_CALL));
        contains(kotlin, "m.get(k)?.length");
        contains(kotlin, "use(name!!)"); // not a receiver: still asserted
    }

    @Language("java")
    private static final String BOXED = """
            package a;
            class V {
                final int a;
                V(int a, int b) { this.a = a + b; }
                V(Integer a, Integer b) { this(a.intValue(), b.intValue()); }
            }
            """;

    /** Java's int and Integer overloads are both Int in Kotlin: the boxed one takes Int?. */
    @Test
    public void boxedOverloads() {
        String kotlin = kotlin(BOXED);
        contains(kotlin, "constructor(a: Int, b: Int)");
        contains(kotlin, "constructor(a: Int?, b: Int?) : this(a!!.toInt(), b!!.toInt())");
        assertFalse(kotlin.contains("constructor(a: Int, b: Int) : this"), kotlin);
    }

    /**
     * #229: a test's fixture assigned in {@code @BeforeEach} is null before it runs, so the analysis calls it nullable;
     * JUnit runs it first, which is Kotlin's {@code lateinit}: no {@code ?}, no {@code !!}. Not a field that is also
     * assigned null ({@code @AfterEach}), nor one no {@code @BeforeEach} assigns.
     */
    @Test
    public void testFixtureIsLateinit() throws IOException {
        String kotlin = kotlinWithLibrary("""
                package fixture229;
                import java.util.*;
                import org.junit.jupiter.api.*;
                class MemoryTest {
                    private List<String> memory;
                    private List<String> cleared;
                    private List<String> notFixture;
                    @BeforeEach void setUp() { memory = new ArrayList<>(); cleared = new ArrayList<>(); }
                    @AfterEach void tearDown() { cleared = null; }
                    @Test void adds() { memory.add("a"); cleared.add("b"); notFixture = memory; }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("memory", "cleared", "notFixture")),
                KotlinPrintOptions.NullCheck.ASSERT), "org/junit/jupiter/api");
        contains(kotlin, "lateinit var memory: MutableList<String>");
        contains(kotlin, "memory.add(\"a\")");
        contains(kotlin, "var cleared: MutableList<String>? = null");
        contains(kotlin, "cleared!!.add(\"b\")");
        contains(kotlin, "var notFixture: MutableList<String>? = null");
    }

    @Language("java")
    private static final String BOXED_SIGNATURES = """
            package a;
            class W {
                private final Long total;
                private W(Long total) { this.total = total; }
                static W from(Long total) { return new W(total); }
                public Long total() { return total; }
                private Long twice() { return total * 2; }
                public String describe(Integer count) { return "count=" + count + ", total=" + total; }
            }
            """;

    /**
     * Java code calls {@code total()} returning a {@code java.lang.Long}: Kotlin's non-null Long is a {@code long}, so a
     * boxed type in a signature Java can call is nullable whatever the verdict. String concatenation prints a null.
     */
    @Test
    public void boxedSignatures() {
        String kotlin = kotlin(BOXED_SIGNATURES, VERDICTS);
        contains(kotlin, "fun from(total: Long?): W");
        contains(kotlin, "open fun total(): Long? = total");
        contains(kotlin, "private fun twice(): Long");
        contains(kotlin, "\"count=$count, total=$total\"");
    }

    @Language("java")
    private static final String UNDECLARED = """
            package a;
            import java.util.*;
            class M<T> {
                private final T value;
                M(T value) { this.value = value; }
                static RuntimeException runtime(String format, Object... args) { return new RuntimeException(format); }
                void use(Object o) { }
                RuntimeException m(Map<String, ?> s, String name) {
                    s.forEach((k, w) -> use(w.getClass()));
                    use(value);
                    return runtime("%s %s", name, s);
                }
                long limit(Integer x) { return x; }
            }
            """;

    /**
     * Values Kotlin types nullable without a verdict saying so: a varargs element, a lambda parameter from a
     * {@code Map<String, *>}, an unbounded T; and a nullable Integer widened to a long.
     */
    @Test
    public void undeclaredNullable() {
        String kotlin = kotlin(UNDECLARED, VERDICTS);
        contains(kotlin, "use(w!!.javaClass)");
        contains(kotlin, "use(value!!)");
        contains(kotlin, "runtime(\"%s %s\", name!!, s)");
        contains(kotlin, "x!!.toLong()");
    }

    @Language("java")
    private static final String UNCHECKED_TYPE_VARIABLE = """
            package a;
            class Box<T> {
                private final T value;
                Box(T value) {
                    if (value == null) throw new IllegalArgumentException("value");
                    this.value = value;
                }
                static <T> Box<T> of(T x) { return new Box<>(x); }
            }
            """;

    /**
     * A null into a parameter typed by an unbounded type variable: Kotlin checks nothing there, so the null reaches the
     * constructor, whose own check throws what Java's caller expects; {@code x!!} would throw an NPE first.
     */
    @Test
    public void uncheckedTypeVariable() {
        String kotlin = kotlin(UNCHECKED_TYPE_VARIABLE, VERDICTS);
        contains(kotlin, "Box<T>((x as T))");
    }

    @Language("java")
    private static final String CHECKED = """
            package a;
            class C {
                int m(String p, String q) {
                    if (p == null) return 0;
                    return p.length() + q.length();
                }
            }
            """;

    /** A use-site fact: after the null check, Kotlin smart-casts p, and the printer writes no `!!`. */
    @Test
    public void useSiteFacts() {
        String kotlin = kotlin(CHECKED, new KotlinPrintOptions(new ByName(Set.of("p", "q"), Set.of("p")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "open fun m(p: String?, q: String?): Int {");
        contains(kotlin, "return p.length + q!!.length");
    }

    @Language("java")
    private static final String ARRAYS = """
            package a;
            class C {
                String[] names;
                int first() { return names[0].length(); }
            }
            """;

    /** A nullable array is indexed with `!!`; its elements are not nullable for it (no element verdict yet). */
    @Test
    public void nullableArray() {
        String kotlin = kotlin(ARRAYS, new KotlinPrintOptions(new ByName(Set.of("names")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "var names: Array<String>? = null");
        contains(kotlin, "names!![0].length");
    }

    @Language("java")
    private static final String CONDITION = """
            package a;
            class C {
                boolean m(String v) { return v != null && v.isEmpty(); }
            }
            """;

    /** A per-expression fact: within one statement, the call after the null test needs no `!!`. */
    @Test
    public void expressionFacts() {
        String kotlin = kotlin(CONDITION, new KotlinPrintOptions(new ByName(Set.of("v"), Set.of("&&v")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "v != null && v.isEmpty()");
    }

    @Language("java")
    private static final String LOOP_UPDATE = """
            package a;
            class L {
                static class N { N next; int h; N getNext() { return next; } }
                int count(N first) {
                    int n = 0;
                    for (N e = first; e != null; e = e.getNext()) {
                        if (e.h == 0) continue;
                        n++;
                    }
                    return n;
                }
            }
            """;

    /**
     * guava's LocalCache and MapMakerInternalMap: with a continue, a for loop's updates print at the top of a
     * while (true) body, where kotlinc smart-casts none of the variables the loop assigns. The facts hold e non-null
     * at {@code e.getNext()} (it runs after a body that ran under the condition); the update needs its {@code !!}
     * all the same.
     */
    @Test
    public void loopUpdateAtTheTopIsNotSmartCast() {
        String kotlin = kotlin(LOOP_UPDATE, new KotlinPrintOptions(new ByName(Set.of("e"), Set.of("&&e")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "e = e!!.getNext()");
    }

    @Language("java")
    private static final String ELEMENTS = """
            package a;
            class D {
                private final int[][] table = { null, {1, 2} };
                private String label;
                private final String fixed;
                D(String fixed, String label) { this.fixed = fixed; this.label = label; }
                Object[] pair(String s) { return new Object[]{null, s}; }
                int m(int i) {
                    int[] row = table[i];
                    int n = table[i].length;
                    if (label != null) n += label.length();
                    if (fixed != null) n += fixed.length();
                    return n + row.length;
                }
            }
            """;

    /**
     * An array's elements have their own state: {@code Array<IntArray?>}, and an element read is nullable in Kotlin,
     * which never smart-casts it. Nor does Kotlin smart-cast a {@code var} property, whatever the fact says; a
     * {@code val} one it does.
     */
    @Test
    public void arrayElementsAndProperties() {
        String kotlin = kotlin(ELEMENTS, new KotlinPrintOptions(
                new ByName(Set.of("table[]", "row", "label", "fixed", "pair()[]"), Set.of("label", "fixed")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "private val table: Array<IntArray?> = arrayOf<IntArray?>(null, intArrayOf(1, 2))");
        contains(kotlin, "table[i]!!.size");
        contains(kotlin, "label!!.length");
        contains(kotlin, "n += fixed.length");
        contains(kotlin, "row!!.size");
        // an array created with its elements takes the element state of the type it is returned as
        contains(kotlin, "fun pair(s: String): Array<Any?> = arrayOf<Any?>(null, s)");
    }

    @Language("java")
    private static final String CONTENT = """
            package a;
            import java.util.*;
            class E {
                static class Keyed<T> { T find(String k) { return null; } }
                static class Bag<T> { void put(T t) { } T take() { throw new UnsupportedOperationException(); } }
                static class Sub<X> extends Bag<X> { }
                private final Sub<String> loose = new Sub<>();
                private final Sub<String> strict = new Sub<>();
                private final Keyed<String> keyed = new Keyed<>();
                private final List<String> names = new ArrayList<>();
                private final List<String> maybe = new ArrayList<>();
                private final List<List<String>> rows = new ArrayList<>();
                private final String[] slots = new String[2];
                int m(Map<String, String> map, String k) {
                    rows.add(new ArrayList<>());
                    rows.get(0).add(map.get(k));
                    int checked = Objects.requireNonNull(maybe.get(0)).length() + Objects.requireNonNull(names.get(0)).length();
                    names.add(map.get(k));
                    maybe.add(map.get(k));
                    slots[0] = map.get(k);
                    loose.put(map.get(k));
                    strict.put(map.get(k));
                    int inherited = loose.take().length() + strict.take().length();
                    return maybe.get(0).length() + names.get(0).length() + keyed.find(k).length();
                }
            }
            """;

    /**
     * Content takes its state from the type argument or element type: a nullable value is asserted where it is
     * written into a non-null slot ({@code List<String>}, {@code Array<String>}), and passes into a nullable one
     * ({@code List<String?>}), whose reads are then asserted where they are dereferenced.
     */
    @Test
    public void containerContent() {
        String kotlin = kotlin(CONTENT, new KotlinPrintOptions(new ByName(Set.of("maybe<>", "find()", "loose<>", "rows<<>>")),
                KotlinPrintOptions.NullCheck.ASSERT));
        // Kotlin's generics are invariant: the constructor call takes the declaration's states
        contains(kotlin, "private val maybe: MutableList<String?> = ArrayList<String?>()");
        contains(kotlin, "private val names: MutableList<String> = ArrayList<String>()");
        // ...at any depth: ArrayList<MutableList<String>> is no MutableList<MutableList<String?>> (fernflower: 25)
        contains(kotlin, "private val rows: MutableList<MutableList<String?>> = ArrayList<MutableList<String?>>()");
        // Objects.requireNonNull(x): T is inferred nullable from a nullable x, so the call is x!!
        contains(kotlin, "val checked = maybe[0]!!.length + names[0].length");
        contains(kotlin, "names.add(map.get(k)!!)");
        contains(kotlin, "maybe.add(map.get(k))");
        contains(kotlin, "slots[0] = map.get(k)!!");
        contains(kotlin, "maybe[0]!!.length + names[0].length");
        // a member's own '?' survives its receiver's non-null type argument: find(k): T? on a Keyed<String>
        contains(kotlin, "keyed.find(k)!!.length");
        // an inherited member is seen through the supertype that declares it: Sub<String?> calling Bag.put(T)
        contains(kotlin, "loose.put(map.get(k))");
        contains(kotlin, "strict.put(map.get(k)!!)");
        contains(kotlin, "loose.take()!!.length + strict.take().length");
    }

    @Language("java")
    private static final String TARGETS = """
            package a;
            import java.util.*;
            class G {
                private final Map<String, Map<String, Integer>> nested = new HashMap<>();
                private List<String> lst;
                private List<String> pairs;
                Map<String, Integer> m(String k, List<String> src) {
                    pairs = src != null ? new ArrayList<>(src) : null;
                    use(lst = new ArrayList<>());
                    return nested.computeIfAbsent(k, x -> new HashMap<>());
                }
                static void use(List<String> l) { }
            }
            """;

    /** A constructed type takes its target's states through a conditional, an assignment's value, a lambda's result. */
    @Test
    public void constructorTargets() {
        String kotlin = kotlin(TARGETS, new KotlinPrintOptions(new ByName(Set.of("lst", "lst<>", "pairs", "pairs<>")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "pairs = if (src != null) ArrayList<String?>(src) else null");
        contains(kotlin, "ArrayList<String?>().also { lst = it }");
        // the diamond as the lambda's result: Kotlin infers HashMap's arguments, the map's states included
        contains(kotlin, "computeIfAbsent(k) { HashMap() }");
    }

    @Language("java")
    private static final String ITERATOR = """
            package a;
            import java.util.*;
            class It<E> implements Iterator<E> {
                private final List<E> items = new ArrayList<>();
                private int pos;
                public boolean hasNext() { return true; }
                public E next() { return pos < items.size() ? items.get(pos++) : null; }
            }
            """;

    /**
     * fernflower's FastSparseSetIterator: next() really returns null, but Kotlin's Iterator<E>.next(): E cannot be
     * overridden by E?. The override keeps E and casts the null, unchecked, as Java does; a `!!` would throw.
     */
    @Test
    public void nullForATypeVariable() {
        String kotlin = kotlin(ITERATOR, new KotlinPrintOptions(new ByName(Set.of("next()")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "override fun next(): E");
        contains(kotlin, ") as E");
        assertFalse(kotlin.contains("next(): E?"), kotlin);
    }

    /**
     * guava's ImmutableSortedSet.lower(): NavigableSet is no Kotlin type, its {@code lower(e): E!} is a platform type,
     * and the override returns E? as the verdict says.
     */
    @Test
    public void nullForATypeVariableOfAJavaLibraryType() {
        String kotlin = kotlin("""
                package a;
                import java.util.concurrent.Callable;
                class Last<E> implements Callable<E> {
                    E last;
                    public E call() { return last; }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("call()", "last")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "override fun call(): E?");
        assertFalse(kotlin.contains(" as E"), kotlin);
        compiles(kotlin);
    }

    /**
     * guava's ThreadFactoryBuilder.doBuild(): {@code builder.backingThreadFactory != null ? builder.backingThreadFactory
     * : defaultThreadFactory()}, another object's var field, which Kotlin does not smart-cast: the elvis reads it once.
     */
    @Test
    public void elvisOnAnotherObjectsField() {
        String kotlin = kotlin("""
                package a;
                class Builder {
                    Runnable backing;
                    Builder backing(Runnable r) { this.backing = r; return this; }
                    static Runnable build(Builder builder) {
                        Runnable backing = builder.backing != null ? builder.backing : () -> { };
                        return backing;
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("backing")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "builder.backing ?: ");
        compiles(kotlin);
    }

    /**
     * guava's Ascii: toUpperCase(String string), nullable, beside toUpperCase(CharSequence chars). A String argument
     * fits both in Kotlin, neither more specific: the parameter's name picks Java's.
     */
    @Test
    public void nullableOverloadBesideAWiderOne() {
        String kotlin = kotlin("""
                package a;
                final class Up {
                    static String up(String string) { return string == null ? "" : string.toUpperCase(); }
                    static String up(CharSequence chars) { return chars.toString(); }
                    static String caller(String s) { return up(s); }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("string")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "up(string = s)");
        compiles(kotlin);
    }

    /**
     * guava's ThreadFactoryBuilder.doBuild(): {@code requireNonNull(count)} inside the anonymous ThreadFactory, of the
     * enclosing method's {@code AtomicLong count = nameFormat != null ? new AtomicLong(0) : null}: count!!.
     */
    @Test
    public void capturedNullableLocalInAnAnonymousClass() {
        String kotlin = kotlin("""
                package a;
                import java.util.concurrent.atomic.AtomicLong;
                import java.util.function.Supplier;
                import static java.util.Objects.requireNonNull;
                class Factory {
                    static Supplier<String> build(String nameFormat) {
                        AtomicLong count = (nameFormat != null) ? new AtomicLong(0) : null;
                        return new Supplier<String>() {
                            @Override public String get() {
                                if (nameFormat != null) return nameFormat + requireNonNull(count).getAndIncrement();
                                return "";
                            }
                        };
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("nameFormat", "count")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "count!!.getAndIncrement()");
        compiles(kotlin);
    }

    /**
     * langchain4j's Utils.firstNotNull: {@code <T> @NonNull T firstNotNull(String name, T... values)}, nullable
     * elements, whose T the printer bounds by Any: T, not T & Any, which Kotlin allows only for a nullable bound.
     */
    @Test
    public void nonNullTypeVariableBoundedByAny() {
        String kotlin = kotlin("""
                package a;
                import java.lang.annotation.*;
                @Target(ElementType.TYPE_USE) @interface NonNull { }
                final class U {
                    @SafeVarargs
                    static <T> @NonNull T firstNotNull(String name, T... values) {
                        for (T v : values) if (v != null) return v;
                        throw new IllegalArgumentException(name);
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("values[]")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "fun <T : Any> firstNotNull(");
        assertFalse(kotlin.contains("& Any"), kotlin);
        compiles(kotlin);
    }

    /**
     * guava's ImmutableMap.SerializedForm.legacyReadResolve(): {@code V[] values = (V[]) this.values} into a local
     * the verdicts make an {@code Array<V?>}: the cast takes the local's element state.
     */
    @Test
    public void arrayCastTakesTheTargetsElementState() {
        String kotlin = kotlin("""
                package a;
                class Form<V> {
                    private final Object stored;
                    Form(Object stored) { this.stored = stored; }
                    int count() {
                        V[] values = (V[]) this.stored;
                        int n = 0;
                        for (V v : values) if (v != null) n++;
                        return n;
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("values", "values[]", "stored")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "as Array<V?>");
        compiles(kotlin);
    }

    /**
     * guava's Futures.gwtCompatibleToArray(): {@code (Future<? extends T>[]) c.toArray(new Future<?>[0])} returned as
     * the verdict's {@code Array<Future<out T>?>}: the cast takes the element state, the wildcard as it is.
     */
    @Test
    public void wildcardArrayCastTakesTheReturnsElementState() {
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                import java.util.concurrent.Future;
                class Futures {
                    static <T> Future<? extends T>[] toArray(Collection<Future<? extends T>> c) {
                        return (Future<? extends T>[]) c.toArray(new Future<?>[0]);
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("toArray()[]")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "as Array<Future<out T>?>");
        compiles(kotlin);
    }

    /**
     * guava's RegularImmutableSet.EMPTY: {@code new RegularImmutableSet<>(EMPTY_ARRAY, 0)}, an {@code Array<Any>}
     * constant into a {@code table: Array<Any?>}: Kotlin's arrays are invariant, so the cast.
     */
    @Test
    public void nonNullElementsIntoNullableElementsParameter() {
        String kotlin = kotlin("""
                package a;
                final class Set0 {
                    private static final Object[] EMPTY_ARRAY = new Object[0];
                    static final Set0 EMPTY = new Set0(EMPTY_ARRAY, 0);
                    final Object[] table;
                    final int size;
                    Set0(Object[] table, int size) { this.table = table; this.size = size; }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("table[]")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "EMPTY_ARRAY as Array<Any?>");
        compiles(kotlin);
    }

    /**
     * guava's FinalizableWeakReference: {@code super(referent, queue.queue); queue.cleanUp();} with a nullable queue:
     * the supertype call's queue!! does not smart-cast queue in the init block, which asserts it again.
     */
    @Test
    public void assertionInTheSupertypeCallDoesNotReachInit() {
        String kotlin = kotlin("""
                package a;
                class Queue { final Object queue = new Object(); void cleanUp() { } }
                class Base { Base(Object o) { } }
                class Ref extends Base {
                    Ref(Queue queue) {
                        super(queue.queue);
                        queue.cleanUp();
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("queue")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "queue!!.cleanUp()");
        compiles(kotlin);
    }

    /**
     * guava's RateLimiter.mutex(): {@code mutexDoNotUseDirectly = mutex = new Object()} as two assignments, the local
     * first: Kotlin smart-casts it for {@code return mutex}, which it does not for one assigned in an also { } lambda.
     */
    @Test
    public void chainedAssignmentToALocalFirst() {
        String kotlin = kotlin("""
                package a;
                class Limiter {
                    private volatile Object mutexDoNotUseDirectly;
                    private Object mutex() {
                        Object mutex = mutexDoNotUseDirectly;
                        if (mutex == null) {
                            synchronized (this) {
                                mutex = mutexDoNotUseDirectly;
                                if (mutex == null) {
                                    mutexDoNotUseDirectly = mutex = new Object();
                                }
                            }
                        }
                        return mutex;
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("mutexDoNotUseDirectly", "mutex")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "mutex = Any()");
        contains(kotlin, "mutexDoNotUseDirectly = mutex");
        compiles(kotlin);
    }

    /**
     * guava's ListenerCallQueue.PerListenerQueue.run(): {@code nextToRun} assigned and null-checked inside
     * {@code synchronized}, a lambda in Kotlin, then called after it: nextToRun!!.
     */
    @Test
    public void localCheckedInsideSynchronized() {
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                class Q {
                    final Queue<Runnable> waitQueue = new ArrayDeque<>();
                    void run() {
                        while (true) {
                            Runnable nextToRun;
                            synchronized (this) {
                                nextToRun = waitQueue.poll();
                                if (nextToRun == null) break;
                            }
                            nextToRun.run();
                        }
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("nextToRun")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "nextToRun!!.run()");
        compiles(kotlin);
    }

    /**
     * guava's LocalCache.Segment.expand(): {@code ReferenceEntry e = head} inside {@code if (head != null)}, then
     * reassigned in the loop: Kotlin types {@code var e = head} as head is declared, nullable; the type is written.
     */
    @Test
    public void varFromASmartCastVariable() {
        String kotlin = kotlin("""
                package a;
                class Node {
                    Node next;
                    int hash;
                    static int walk(Node[] table, Node tail) {
                        int n = 0;
                        Node head = table[0];
                        if (head != null) {
                            for (Node e = head; e != tail; e = e.next) n += e.hash;
                        }
                        return n;
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("head", "next", "table[]")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "var e: Node = head");
        compiles(kotlin);
    }

    /** guava's Types: {@code throw e.getCause()}, a nullable Throwable: Kotlin's throw wants it non-null. */
    @Test
    public void throwANullableThrowable() {
        String kotlin = kotlin("""
                package a;
                class T {
                    static void rethrow(Exception e) throws Throwable { throw e.getCause(); }
                }
                """, new KotlinPrintOptions(new ByName(Set.of()), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "throw e.cause!!");
        compiles(kotlin);
    }

    /**
     * guava's ForwardingSortedMap.unsafeCompare: {@code ((Comparable<@Nullable Object>) k1).compareTo(k2)} with a
     * nullable k2: the cast is to Comparable<Any?>.
     */
    @Test
    public void castKeepsTypeUseAnnotatedArguments() {
        String kotlin = kotlin("""
                package a;
                import java.lang.annotation.*;
                @Target(ElementType.TYPE_USE) @interface Nullable { }
                class F {
                    @SuppressWarnings("unchecked")
                    static int unsafeCompare(Object k1, Object k2) {
                        return ((Comparable<@Nullable Object>) k1).compareTo(k2);
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("k2")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "as Comparable<Any?>");
        compiles(kotlin);
    }

    /**
     * fernflower's ExitExprent.toJava(): {@code VarType ret = retType} of a nullable field asserted before, then
     * assigned a getter's nullable result: Kotlin's own {@code var ret = retType}, no written non-null type.
     */
    @Test
    public void varFromAnAssertedFieldStaysInferred() {
        String kotlin = kotlin("""
                package a;
                class Exit {
                    String retType;
                    Exit info;
                    String returnType() { return retType; }
                    int length() {
                        if (retType.length() > 0) {
                            String ret = retType;
                            if (info != null && info.returnType() != null) ret = info.returnType();
                            return ret.length();
                        }
                        return 0;
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("retType", "info", "returnType()")), KotlinPrintOptions.NullCheck.ASSERT));
        assertFalse(kotlin.contains("var ret: String = "), kotlin);
    }

    /**
     * guava's RegularImmutableMap.EMPTY: {@code new RegularImmutableMap<>((Entry<Object, Object>[]) EMPTY_ENTRY_ARRAY,
     * 0)} into a constructor parameter {@code Entry<K, V>[] entries} whose elements are nullable: the cast keeps
     * Entry<Any, Any> and takes the element state, Array<Entry<Any, Any>?>.
     */
    @Test
    public void arrayCastArgumentTakesTheParametersElementState() {
        String kotlin = kotlin("""
                package a;
                import java.util.Map.Entry;
                final class RMap<K, V> {
                    static final Entry<?, ?>[] EMPTY_ENTRY_ARRAY = new Entry<?, ?>[0];
                    @SuppressWarnings("unchecked")
                    static final RMap<Object, Object> EMPTY = new RMap<>((Entry<Object, Object>[]) EMPTY_ENTRY_ARRAY, 0);
                    final Entry<K, V>[] entries;
                    final int size;
                    RMap(Entry<K, V>[] entries, int size) { this.entries = entries; this.size = size; }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("entries[]")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "as Array<MutableMap.MutableEntry<Any, Any>?>");
        compiles(kotlin);
    }

    /**
     * guava's Striped.SmallLazyStriped: {@code this.locks = new AtomicReferenceArray<>(size)} into a field
     * {@code AtomicReferenceArray<@Nullable Ref<? extends L>>}: the diamond takes the field's states, wildcard and all.
     */
    @Test
    public void diamondTakesTheTargetsStatesThroughAWildcard() {
        String kotlin = kotlin("""
                package a;
                import java.util.concurrent.atomic.AtomicReferenceArray;
                final class Lazy<L> {
                    static final class Ref<T> { }
                    final AtomicReferenceArray<Ref<? extends L>> locks;
                    Lazy(int size) { this.locks = new AtomicReferenceArray<>(size); }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("locks<>")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "AtomicReferenceArray<Ref<out L>?>(size)");
        compiles(kotlin);
    }

    /**
     * guava's CompactHashMap.MapEntry.setValue: {@code return unsafeNull();} into a V that Kotlin's member declares
     * non-null: the unchecked cast's operand states its T, {@code (unsafeNull<V>()) as V}.
     */
    @Test
    public void resultOnlyCallInsideTheReturnCast() {
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                class It<E> implements Iterator<E> {
                    static <T> T unsafeNull() { return null; }
                    public boolean hasNext() { return true; }
                    public E next() { return unsafeNull(); }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("next()", "unsafeNull()")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "unsafeNull<E>()");
        compiles(kotlin);
    }

    /**
     * guava's ImmutableSortedMap.fromEntries: {@code sort(entryArray, 0, size, (e1, e2) -> { requireNonNull(e1);
     * requireNonNull(e2); return comparator.compare(e1.getKey(), e2.getKey()); })} over nullable elements: e1!!, e2!!.
     */
    @Test
    public void requireNonNullOfANullableLambdaParameter() {
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                import static java.util.Objects.requireNonNull;
                class S {
                    static void sort(String[] entryArray, int size, Comparator<String> comparator) {
                        Arrays.sort(entryArray, 0, size, (e1, e2) -> {
                            requireNonNull(e1);
                            requireNonNull(e2);
                            return comparator.compare(e1.trim(), e2.trim());
                        });
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("entryArray[]")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "e1!!");
        contains(kotlin, "e2!!");
        compiles(kotlin);
    }

    /**
     * guava's Parameter.getDeclaredAnnotations(): {@code annotations.toArray(new Annotation[0])} on guava's own
     * {@code <T> T[] toArray(T[] other)}, whose verdict is {@code Array<T?>} both ways: arrayOfNulls into it, and the
     * result cast to the non-null Array<String> returned.
     */
    @Test
    public void toArrayOfNullableElementsIntoANonNullArray() {
        String kotlin = kotlin("""
                package a;
                abstract class Coll<E> {
                    abstract <T> T[] toArray(T[] other);
                    static String[] names(Coll<String> c) { return c.toArray(new String[0]); }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("other[]", "toArray()[]")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "c.toArray(arrayOfNulls<String>(0)) as Array<String>");
        compiles(kotlin);
    }

    /**
     * langchain4j's JsonSchemaElementJsonUtils: a {@code Map<String, Object>} local with nullable values passed to a
     * parameter with nullable values: no cast, whatever Java's own parameter type says (5f097a02e cast it to that).
     */
    @Test
    public void argumentWithNullableArgumentsIsNotCast() {
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                class J {
                    static String fromMap(Map<String, Object> map) { return rawFallback(map); }
                    static String rawFallback(Map<String, Object> raw) { return String.valueOf(raw); }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("map<,>", "raw<,>")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "rawFallback(map)");
        compiles(kotlin);
    }

    /**
     * guava's ArrayTable.ColumnMap, an AbstractMap<C, Map<R, @Nullable V>>: put(C key, Map<R, @Nullable V> value)
     * keeps its parameter's type-use @Nullable argument with a verdict, or overrides nothing.
     */
    @Test
    public void parameterKeepsDeclaredNullableArguments() {
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                import org.jspecify.annotations.Nullable;
                final class Columns<R, V> extends AbstractMap<String, Map<R, @Nullable V>> {
                    @Override public Set<Map.Entry<String, Map<R, @Nullable V>>> entrySet() { return Collections.emptySet(); }
                    @Override public Map<R, @Nullable V> put(String key, Map<R, @Nullable V> value) {
                        throw new UnsupportedOperationException();
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("put()")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "put(key: String, value: MutableMap<R, V?>)");
    }

    /**
     * guava's Ordering.arbitrary(): an {@code Ordering<@Nullable Object>} returning the holder's field of the same type.
     * The result keeps its declared type-use {@code @Nullable} argument, as the field does (maddi#145), or the two
     * disagree and kotlinc refuses the return. Not compiled: without verdicts, compare's parameters print non-null.
     */
    @Test
    public void resultKeepsDeclaredNullableArguments() {
        String kotlin = kotlinInWorld("""
                package a;
                import java.util.Comparator;
                import org.jspecify.annotations.Nullable;
                abstract class AS<T> implements Comparator<T> {
                    static AS<@Nullable Object> arbitrary() { return Holder.ARBITRARY; }
                    private static final class Holder {
                        static final AS<@Nullable Object> ARBITRARY = new Arbitrary();
                    }
                    static class Arbitrary extends AS<@Nullable Object> {
                        public int compare(@Nullable Object a, @Nullable Object b) { return 0; }
                    }
                }
                """, KotlinPrintOptions.DEFAULT, t -> { });
        contains(kotlin, "val ARBITRARY: AS<Any?> = Arbitrary()");
        contains(kotlin, "fun arbitrary(): AS<Any?> = Holder.ARBITRARY");
    }

    /**
     * guava's TreeRangeMap's empty sub-range map: merge(Range<Comparable<?>> range, @Nullable Object value,
     * BiFunction<? super Object, ? super @Nullable Object, ? extends @Nullable Object> f) overrides RangeMap's merge:
     * the wildcard bounds' type-use @Nullable stays, or it overrides nothing.
     */
    @Test
    public void parameterKeepsNullableWildcardBounds() {
        String kotlin = kotlin("""
                package a;
                import java.util.function.BiFunction;
                import org.jspecify.annotations.Nullable;
                interface RangeMap<V> {
                    void merge(@Nullable V value, BiFunction<? super V, ? super @Nullable V, ? extends @Nullable V> f);
                }
                final class Empty implements RangeMap<Object> {
                    @Override public void merge(@Nullable Object value,
                            BiFunction<? super Object, ? super @Nullable Object, ? extends @Nullable Object> f) { }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("value")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "f: BiFunction<in Any, in Any?, out Any?>");
        contains(kotlin, "f: BiFunction<in V, in V?, out V?>");
    }

    /**
     * guava's RegularImmutableSortedSet.containsAll(Collection<?> targets) reassigns targets, a value that may be null
     * by its verdict: the var copying the parameter, the mapped member's read-only Collection, is read-only too.
     */
    @Test
    public void reassignedReadOnlyParameter() {
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                final class Sorted<E> extends AbstractSet<E> {
                    final Set<E> delegate = new HashSet<>();
                    @Override public Iterator<E> iterator() { return delegate.iterator(); }
                    @Override public int size() { return delegate.size(); }
                    @Override public boolean containsAll(Collection<?> targets) {
                        if (targets instanceof SortedSet) targets = new ArrayList<>(targets);
                        return delegate.containsAll(targets);
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of(), Set.of("=targets")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "var targets: Collection<");
        compiles(kotlin);
        // ImmutableEnumSet.containsAll: without a nullable verdict, the copy still takes Java's Collection<?>
        String enumSet = kotlin("""
                package a;
                import java.util.*;
                final class EnumBox<E extends Enum<E>> extends AbstractSet<E> {
                    final EnumSet<E> delegate;
                    EnumBox(EnumSet<E> delegate) { this.delegate = delegate; }
                    @Override public Iterator<E> iterator() { return delegate.iterator(); }
                    @Override public int size() { return delegate.size(); }
                    @Override public boolean containsAll(Collection<?> collection) {
                        if (collection instanceof EnumBox<?>) collection = ((EnumBox<?>) collection).delegate;
                        return delegate.containsAll(collection);
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of()), KotlinPrintOptions.NullCheck.ASSERT));
        contains(enumSet, "var collection: Collection<*> = collection");
        compiles(enumSet);
    }

    /**
     * guava's RegularImmutableMap: {@code Entry<K, V>[] entries = n == array.length ? array : createEntryArray(n)},
     * createEntryArray's ImmutableMapEntry<K, V>[] Java's covariant array; cast, its K and V stated, which only the
     * cast types.
     */
    @Test
    public void covariantArrayOfAResultOnlyGenericCall() {
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                class Entries {
                    static class Entry<K, V> implements Map.Entry<K, V> {
                        public K getKey() { return null; } public V getValue() { return null; }
                        public V setValue(V v) { return null; }
                    }
                    @SuppressWarnings("unchecked")
                    static <K, V> Entry<K, V>[] createEntryArray(int size) { return new Entry[size]; }
                    static <K, V> int build(int n, Map.Entry<K, V>[] array) {
                        array[0] = null;
                        Map.Entry<K, V>[] entries = n == array.length ? array : createEntryArray(n);
                        Map.Entry<K, V>[] fresh = createEntryArray(n);
                        return entries.length + fresh.length;
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("entries[]", "fresh[]", "array[]", "createEntryArray()[]")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "createEntryArray<K, V>(n)");
        compiles(kotlin);
    }

    /**
     * guava's ImmutableSet.construct: {@code Object[] elements = distinct == n ? deduped : Arrays.copyOf(deduped,
     * distinct)}. Kotlin types copyOf's result Array<(out) T>!, and the if joins the branches to an Array<out Any?>;
     * guava's other branch is the builder's E[], Java's covariant array into an Object[].
     */
    @Test
    public void genericLibraryArrayInAConditional() {
        String kotlin = kotlin("""
                package a;
                import java.util.Arrays;
                class Construct<E> {
                    E[] typed;
                    static int construct(int n, int distinct) {
                        Object[] deduped = new Object[n];
                        deduped[0] = "x";
                        Object[] elements = distinct == deduped.length ? deduped : Arrays.copyOf(deduped, distinct);
                        return elements.length;
                    }
                    int build(int distinct) {
                        Object[] elements = distinct == typed.length ? typed : Arrays.copyOf(typed, distinct);
                        return elements.length;
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("deduped[]", "elements[]", "typed[]")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "as Array<Any?>)");
        compiles(kotlin);
    }

    /**
     * guava's JdkBackedImmutableMultiset.create: {@code entries.toArray((Entry<E>[]) new Entry<?>[0])} on a
     * {@code Collection<? extends Entry<? extends E>>}. Java's cast is unchecked; the receiver's is too.
     */
    @Test
    public void toArrayIntoAnUncheckedElementType() {
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                class Bag {
                    interface Entry<E> { E element(); }
                    @SuppressWarnings("unchecked")
                    static <E> int create(Collection<? extends Entry<? extends E>> entries) {
                        Entry<E>[] array = entries.toArray((Entry<E>[]) new Entry<?>[0]);
                        return array.length;
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("array[]")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "(entries as Collection<Entry<E>?>).toTypedArray<Entry<E>?>()");
        compiles(kotlin);
    }

    /**
     * guava's ExecutionSequencer.TaskNonReentrantExecutor.run: two locals assigned in one loop condition, the second
     * after {@code &&}. Each assignment is an {@code .also { x = it }}, and Kotlin's definite assignment does not see
     * the second as made before the body reads it: the nullable local starts as null.
     */
    @Test
    public void localAssignedInAConditionAfterAnd() {
        String kotlin = kotlin("""
                package a;
                class Q {
                    Runnable nextTask;
                    java.util.concurrent.Executor nextExecutor;
                    void drain() {
                        Runnable task;
                        java.util.concurrent.Executor executor;
                        while ((task = nextTask) != null && (executor = nextExecutor) != null) {
                            nextTask = null;
                            executor.execute(task);
                        }
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("nextTask", "nextExecutor", "task", "executor")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "var executor: java.util.concurrent.Executor? = null");
        compiles(kotlin);
    }

    /**
     * guava's Equivalence.equals(): {@code return Equals.INSTANCE}, whose class extends Equivalence<Object>, as the
     * Equivalence<Any?> a caller's null makes the result. Kotlin's generics are invariant: an unchecked cast (Equals
     * itself handles null before doEquivalent).
     */
    @Test
    public void constantOfAFixedSupertypeReturnedWithNullableArguments() {
        String kotlin = kotlin("""
                package a;
                abstract class Eq<T> {
                    abstract boolean same(T a, T b);
                    static final class Equals extends Eq<Object> {
                        static final Equals INSTANCE = new Equals();
                        @Override boolean same(Object a, Object b) { return a.equals(b); }
                    }
                    static Eq<Object> natural() { return Equals.INSTANCE; }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("natural()<>")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "(Equals.INSTANCE as Eq<Any?>)");
        compiles(kotlin);
    }

    /**
     * guava's Synchronized.SynchronizedCollection: {@code toArray(T[] a)} overrides Collection's, whose Kotlin
     * signature is Array<T>, and hands it to ObjectArrays.toArrayImpl's Array<T?> (which writes a null after the
     * elements). Arrays are invariant: the argument and the result are cast.
     */
    @Test
    public void typeVariableArrayIntoANullableElementParameter() {
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                class Arr {
                    static <T> T[] fill(Collection<?> c, T[] array) {
                        if (array.length > c.size()) array[c.size()] = null;
                        return array;
                    }
                }
                abstract class Sync<E> extends AbstractCollection<E> {
                    @Override public <T> T[] toArray(T[] a) { return Arr.fill(this, a); }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("fill()[]", "array[]")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "(Arr.fill(this, (a as Array<T?>)) as Array<T>)");
        compiles(kotlin);
    }

    /**
     * guava's ForwardingCollection: {@code <T> T[] toArray(T[] array) { return delegate().toArray(array); }}, whose
     * result is Array<T?>. toTypedArray<T?>() wants a reified T and drops the array: Java's own toArray instead.
     */
    @Test
    public void toArrayIntoATypeVariableArray() {
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                abstract class Fwd<E> {
                    abstract Collection<E> delegate();
                    <T> T[] toArray(T[] array) { return delegate().toArray(array); }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("toArray()[]", "array[]")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "(delegate() as java.util.Collection<*>).toArray(array)");
        compiles(kotlin);
    }

    /**
     * guava's ImmutableCollection.writeReplace(): {@code new SerializedForm(toArray())}, an Array<Any?> into a
     * parameter whose elements are nullable: no cast (5bd6109f7 cast it to Java's Object[], Array<Any>).
     */
    @Test
    public void toArrayResultAsAnArgumentIsNotCast() {
        String kotlin = kotlin("""
                package a;
                abstract class Coll {
                    abstract Object[] toArray();
                    static final class Form { final Object[] array; Form(Object[] array) { this.array = array; } }
                    Object writeReplace() { return new Form(toArray()); }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("toArray()[]", "array[]")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "Form(toArray())");
        compiles(kotlin);
    }

    /**
     * As {@link #nullForATypeVariable}, where the pass holds next() non-null for Kotlin's member and a branch is a
     * nullable call (fernflower's FastFixedSetIterator: {@code pointer < size ? getKey(pointer) : null}): the
     * conditional is cast as a whole, not asserted.
     */
    @Test
    public void nullForATypeVariableHeldNonNull() {
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                class Keys<E> implements Iterator<E> {
                    private int pos;
                    public boolean hasNext() { return true; }
                    E key(int i) { return null; }
                    public E next() { return pos < 2 ? key(pos++) : null; }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("key()"), Set.of("=next()")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "override fun next(): E");
        contains(kotlin, ") as E");
        compiles(kotlin);
    }

    @Language("java")
    private static final String USES = """
            package a;
            import java.util.*;
            class F {
                private final List<String> maybe = new ArrayList<>();
                private final Queue<String> queue = new ArrayDeque<>();
                private String label;
                static void take(List<String> list) { }
                static class Node { final String value; Node(String value) { this.value = value; } }
                private final Map<String, String> values = new HashMap<>();
                static void use(String s) { }
                int m(Map<String, Integer> map, String k) {
                    int n = 0;
                    for (String s : maybe) n += s.length();
                    List<String> copy = maybe;
                    for (String t : copy) n += t.length();
                    queue.add(label);
                    take(new ArrayList<>());
                    Node node = new Node(label);
                    for (Map.Entry<String, String> entry : values.entrySet()) use(entry.getValue());
                    String[] pair = { label, "x" };
                    long longOnes = maybe.stream().filter(s -> s.length() > 3).count();
                    maybe.forEach(s -> use(s));
                    return n + map.get(k) + 1;
                }
                @Override public String toString() { return label; }
            }
            """;

    /**
     * Where Kotlin decides a type the printer cannot write: a loop variable is typed by what it loops over, an
     * operator has no nullable operand, a library member's type argument is ours, and an override of a Kotlin
     * member keeps its non-null result.
     */
    @Test
    public void usesKotlinTypes() {
        String kotlin = kotlin(USES, new KotlinPrintOptions(
                new ByName(Set.of("maybe<>", "label", "toString()", "list<>", "value", "values<,>")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "for (s in maybe) { n += s!!.length }");
        // an untyped local has its initializer's type: copy is a MutableList<String?> too
        contains(kotlin, "for (t in copy) { n += t!!.length }");
        contains(kotlin, "queue.add(label!!)");
        contains(kotlin, "take(ArrayList<String?>())");
        contains(kotlin, "return n + map.get(k)!! + 1");
        // a primary-constructor property has its field's type, and its argument is checked against it
        contains(kotlin, "class Node(@JvmField val value: String?)");
        // through a nested type argument: map.entries is a Set<Entry<String, String?>>
        contains(kotlin, "for (entry in values.entries) { use(entry.value!!) }");
        contains(kotlin, "val node = Node(label)");
        // a lambda's parameters are typed by the call: a Stream<String?> filters String?s
        contains(kotlin, ".filter { it!!.length > 3 }");
        contains(kotlin, "maybe.forEach { use(it!!) }");
        // array elements into a non-null element type are asserted
        contains(kotlin, "arrayOf<String>(label!!, \"x\")");
        contains(kotlin, "override fun toString(): String = label!!");
    }

    @Language("java")
    private static final String CASTS = """
            package a;
            import java.util.Map;
            class C {
                String level(Map<String, Object> p) {
                    String l = (String) p.get("k");
                    return l;
                }
                int len(Map<String, Object> p) { return ((String) p.get("k")).length(); }
                String name(Object o) { return (String) o; }
            }
            """;

    /**
     * Java's {@code (String) p.get(k)} lets null through, Kotlin's {@code as String} throws: a cast of a value Kotlin
     * types nullable into a nullable target is to the nullable type. Dereferenced, Java throws on the null as well.
     */
    @Test
    public void castOfNullableValue() {
        String kotlin = kotlin(CASTS, new KotlinPrintOptions(new ByName(Set.of("l", "level()")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "p.get(\"k\") as String?");
        contains(kotlin, "(p.get(\"k\") as String).length");
        contains(kotlin, "= o as String"); // o is not nullable
    }

    @Language("java")
    private static final String LOOKUP_SUBTYPE = """
            package a;
            import java.util.List;
            import java.util.Set;
            class E { }
            class V extends E { }
            class C {
                boolean m(List<E> lst, Set<E> set, E e) {
                    V v = null;
                    if (e instanceof V w) v = w;
                    lst.remove(v);
                    return set.contains(v);
                }
            }
            """;

    /**
     * Java's {@code lst.remove(v)} with a null {@code v} removes nothing; Kotlin's {@code v!!} would throw. The stdlib
     * extension takes a nullable element, but infers its T from the inputs only: a subtype is cast up.
     */
    @Test
    public void lookupOfNullableSubtype() {
        String kotlin = kotlin(LOOKUP_SUBTYPE, new KotlinPrintOptions(new ByName(Set.of("v")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "lst.remove((v as E?))");
        contains(kotlin, "set.contains((v as E?))");
    }

    @Language("java")
    private static final String SUPER_LIST = """
            package a;
            import java.util.List;
            class C {
                static boolean choice(String head, List<? super String> lst, boolean b) {
                    String post = null;
                    if (b) post = head;
                    lst.add(head);
                    lst.remove(post);
                    lst.add(0, post);
                    return true;
                }
            }
            """;

    /** A {@code MutableList<in String?>} takes a String? in: no {@code !!} on what Java adds or removes. */
    @Test
    public void superWildcardOfNullableElements() {
        String kotlin = kotlin(SUPER_LIST, new KotlinPrintOptions(new ByName(Set.of("lst<>", "post")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "lst: MutableList<in String?>");
        contains(kotlin, "lst.remove(post)");
        contains(kotlin, "lst.add(0, post)");
    }

    @Language("java")
    private static final String CONDITIONAL_ITERABLE = """
            package a;
            import java.util.List;
            class C {
                List<String> a;
                List<String> b;
                void use(String s) { }
                void m(boolean c) {
                    for (String s : c ? a : b) use(s);
                }
            }
            """;

    /** The loop variable over {@code if (c) a else b} has the branches' element type: a nullable one is asserted. */
    @Test
    public void conditionalIterable() {
        String kotlin = kotlin(CONDITIONAL_ITERABLE, new KotlinPrintOptions(new ByName(Set.of("a<>", "b<>")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "use(s!!)");
    }

    @Language("java")
    private static final String NULLABLE_BESIDE_VARARGS = """
            package a;
            class M {
                M(String text) { }
                M(String name, Object... contents) { }
                static M of() { return new M("hi"); }
                static M named() { return new M("n", "c"); }
            }
            """;

    /**
     * {@code M(text: String?)} beside {@code M(name: String, vararg contents: Any)}: Kotlin finds the second more
     * specific for {@code M("hi")}, Java takes the first; the argument is cast to the nullable parameter type.
     */
    @Test
    public void nullableBesideVarargs() {
        String kotlin = kotlin(NULLABLE_BESIDE_VARARGS, new KotlinPrintOptions(new ByName(Set.of("text")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "M((\"hi\" as String?))");
        contains(kotlin, "M(\"n\", \"c\")");
    }

    @Language("java")
    private static final String NON_NULL_RESULT_OF_NULLABLE_T = """
            package a;
            class V {
                static <T> T ensureNotNull(T object, String name) {
                    if (object == null) throw new IllegalArgumentException(name);
                    return object;
                }
                static <T> T firstNotNull(T... values) {
                    for (T v : values) if (v != null) return v;
                    throw new IllegalArgumentException();
                }
                static <T> T identity(T t) { return t; }
                static <T> T getOrDefault(T value, java.util.function.Supplier<T> supplier) {
                    return value != null ? value : supplier.get();
                }
                static <T> T orDefault(T value, T defaultValue) {
                    return value != null ? value : defaultValue;
                }
                static String name(String given, String fallback) { return orDefault(given, fallback); }
            }
            """;

    /**
     * A nullable {@code T?} parameter beside a non-null {@code T} result: Kotlin's unbounded T would take the nullable
     * argument's type, and the result with it. {@code T : Any} keeps the result non-null at the call site. Not where
     * another parameter is a plain {@code T}: a caller may instantiate T nullable through it.
     */
    @Test
    public void nonNullResultOfNullableTypeParameter() {
        String kotlin = kotlin(NON_NULL_RESULT_OF_NULLABLE_T, new KotlinPrintOptions(new ByName(Set.of("object", "values[]", "value",
                "given", "fallback", "name()")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "fun <T : Any> ensureNotNull(`object`: T?, name: String): T");
        contains(kotlin, "fun <T : Any> firstNotNull(vararg values: T?): T");
        contains(kotlin, "fun <T> identity(t: T): T");
        // the supplier's T reaches the result: a Supplier<X?> makes it nullable
        contains(kotlin, "fun <T> getOrDefault(value: T?, supplier: java.util.function.Supplier<T>): T");
        // an elvis (#140): its type is supplier.get()'s, T, so no cast
        contains(kotlin, "): T = value ?: supplier.get()");
        // a plain T parameter is where a nullable instantiation enters: langchain4j's Utils.getOrDefault(value,
        // defaultValue), called with a nullable default
        contains(kotlin, "fun <T> orDefault(value: T?, defaultValue: T): T");
        contains(kotlin, "= orDefault(given, fallback)");
        compiles(kotlin);
    }

    @Language("java")
    private static final String BRANCHES = """
            package a;
            import java.util.*;
            class Node {
                final List<Node> preds = new ArrayList<>();
                final List<Node> succs = new ArrayList<>();
                int size() { return preds.size(); }
                int adjacent(boolean p) {
                    int n = 0;
                    for (Node a : p ? preds : succs) n += a.size();
                    Node[] firsts = { null };
                    Node[] seconds = { null };
                    for (Node f : p ? firsts : seconds) n += f.size();
                    return n;
                }
            }
            """;

    /**
     * Kotlin types a conditional by both branches: iterating {@code p ? preds : succs} over a {@code List<Node>} and a
     * {@code List<Node?>} yields a {@code Node?}, whichever branch is first, so the loop variable's dereference is
     * asserted. The same for arrays with nullable elements.
     */
    @Test
    public void conditionalBranchesJoinNullability() {
        String kotlin = kotlin(BRANCHES, new KotlinPrintOptions(new ByName(Set.of("succs<>", "seconds[]")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "for (a in if (p) preds else succs) { n += a!!.size() }");
        contains(kotlin, "n += f!!.size()");
    }

    @Language("java")
    private static final String LANGCHAIN4J_SHAPES = """
            package a;
            import java.lang.reflect.Type;
            import java.util.*;
            import java.util.function.Function;
            class Shapes {
                @interface Sub { Class<?> value(); }
                static <T> T fromJson(String text, Class<T> type) { return null; }
                static <T> T fromJson(String json, Type type) { return null; }
                static Map<String, Object> read(String s) { return fromJson(s, Map.class); }
                static final Function<String, Integer> DEFAULT = q -> 3;
                static Class<?> subtype(Sub sub) { return sub.value(); }
                static String describe(Class<?> c) { return null; }
                static String orDefault(String d, Class<?> c) { return Optional.ofNullable(d).orElse(describe(c)); }
            }
            """;

    /**
     * langchain4j's last printer errors: an overload Java chose, which a nullable parameter makes ambiguous for Kotlin;
     * a raw Map from a generic call; a SAM constructor into a field whose type arguments the verdicts made nullable;
     * an annotation's Class element, a KClass property in Kotlin; a nullable value into a library result's member
     * ({@code Optional.ofNullable(d).orElse(…)}), which takes null as in Java.
     */
    @Test
    public void langchain4jShapes() {
        String kotlin = kotlin(LANGCHAIN4J_SHAPES, new KotlinPrintOptions(new ByName(Set.of("text", "DEFAULT<,>", "d", "describe", "orDefault")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "fromJson((s as String?), MutableMap::class.java)");
        contains(kotlin, "as MutableMap<String, Any>)");
        contains(kotlin, "val DEFAULT: Function<String, Int?> = Function<String, Int?> { 3 }");
        contains(kotlin, "fun subtype(sub: Sub): Class<*> = sub.value.java");
        contains(kotlin, "Optional.ofNullable(d).orElse(describe(c))");
        assertFalse(kotlin.contains("describe(c)!!"), kotlin);
    }

    @Language("java")
    private static final String CAST_GENERIC_ARGUMENT = """
            package a;
            import java.util.*;
            class Guard {
                Guard(String text, List<String> failures) { }
                Guard(Integer code, List<String> others) { }
                Guard() { this("ok", Collections.emptyList()); }
            }
            """;

    /**
     * langchain4j's OutputGuardrailResult: {@code this(…, Collections.emptyList())} into a nullable {@code failures}
     * beside a constructor taking the list non-null. The cast that keeps Java's choice leaves {@code emptyList} no
     * expected type, so its type argument is written.
     */
    @Test
    public void castGenericArgument() {
        String kotlin = kotlin(CAST_GENERIC_ARGUMENT, new KotlinPrintOptions(new ByName(Set.of("failures")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "(Collections.emptyList<String>() as MutableList<String>?)");
    }

    private static final String SMART_CASTS = """
            package a;
            class SC {
                static int f(String s, String t, boolean c) {
                    int n = s.length();
                    n += s.length();
                    if (c && t.isEmpty()) n++;
                    n += t.length();
                    return n + t.length();
                }
                static int g(String u, boolean c) {
                    int n = 0;
                    if (c) {
                        n = u.length();
                        n += u.length();
                    }
                    return n + u.length() + u.length();
                }
                static int m(String p, String q) {
                    String x = p;
                    int n = x.length();
                    n += x.length();
                    x = q;
                    n += x.length();
                    return n + x.length();
                }
                static int k(String w, int i) {
                    int n = 0;
                    switch (i) {
                        case 1:
                            n = w.length();
                            break;
                        case 2:
                            n = w.length() + 1;
                            break;
                        default:
                            n = 2;
                    }
                    return n;
                }
            }
            """;

    /**
     * After {@code x!!} Kotlin smart-casts a val: what that assertion dominates needs none. Not after one on the right
     * of {@code &&}, which may not run; not after a branch, whose assertions hold inside it only.
     */
    @Test
    public void smartCastAfterAssertion() {
        String kotlin = kotlin(SMART_CASTS, new KotlinPrintOptions(new ByName(Set.of("s", "t", "u", "w", "x", "q")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "var n = s!!.length\nn += s.length");
        contains(kotlin, "if (c && t!!.isEmpty())");
        contains(kotlin, "n += t!!.length\nreturn n + t.length");
        contains(kotlin, "n = u!!.length\nn += u.length");
        // later in its own statement too (in source order: the printer may print a part twice)
        contains(kotlin, "return n + u!!.length + u.length");
        // a var: known until it is assigned again
        contains(kotlin, "var n = x!!.length\nn += x.length\nx = q\nn += x!!.length\nreturn n + x.length");
        // a switch entry's assertion does not reach the other entries
        assertTrue(kotlin.split("w!!\\.length", -1).length == 3, kotlin);
    }

    private static final String NULL_OR_EMPTY = """
            package a;
            import java.util.List;
            class NE {
                static boolean blank(String s) { return s == null || s.isEmpty(); }
                static boolean some(List<String> l) { return l != null && !l.isEmpty(); }
                static boolean other(String s, String t) { return s == null || t.isEmpty(); }
            }
            """;

    /** {@code x == null || x.isEmpty()} is Kotlin's {@code x.isNullOrEmpty()}; not when the two test different values. */
    @Test
    public void nullOrEmpty() {
        String kotlin = kotlin(NULL_OR_EMPTY, new KotlinPrintOptions(new ByName(Set.of("s", "l", "t")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "fun blank(s: String?): Boolean = s.isNullOrEmpty()");
        contains(kotlin, "fun some(l: MutableList<String>?): Boolean = !l.isNullOrEmpty()");
        contains(kotlin, "s == null || t!!.isEmpty()");
    }

    private static final String REJECTS_NULL = """
            package a;
            class Doc {
                private final String text;
                Doc(String text) {
                    if (text == null) throw new IllegalArgumentException("text cannot be null");
                    this.text = text;
                }
            }
            """;

    /**
     * CodeLaser/maddi-mod#28: a non-null parameter whose method answers null with its own exception. Kotlin's entry
     * check throws a NullPointerException first for a Java caller's null: reported, the declaration stays non-null.
     * Not where the parameter is nullable, which the method's own check still guards.
     */
    @Test
    public void nullRejectionReplaced() {
        List<PrintMessage<KotlinPrintCode>> messages = messages(REJECTS_NULL,
                new KotlinPrintOptions(new ByName(Set.of(), Set.of("%text")), KotlinPrintOptions.NullCheck.ASSERT));
        List<PrintMessage<KotlinPrintCode>> replaced = messages.stream()
                .filter(m -> m.code() == KotlinPrintCode.NULL_REJECTION_REPLACED).toList();
        Assertions.assertEquals(1, replaced.size(), messages.toString());
        assertTrue(replaced.getFirst().severity() == PrintMessage.Severity.BEHAVIOUR_CHANGE
                   && replaced.getFirst().line() == 4, replaced.toString());
        contains(kotlin(REJECTS_NULL.replace("class Doc", "class Doc2"),
                new KotlinPrintOptions(new ByName(Set.of(), Set.of("%text")), KotlinPrintOptions.NullCheck.ASSERT)),
                "class Doc2(text: String)");
        List<PrintMessage<KotlinPrintCode>> nullable = messages(REJECTS_NULL.replace("class Doc", "class Doc3"),
                new KotlinPrintOptions(new ByName(Set.of("text"), Set.of("%text")), KotlinPrintOptions.NullCheck.ASSERT));
        assertTrue(nullable.stream().noneMatch(m -> m.code() == KotlinPrintCode.NULL_REJECTION_REPLACED),
                nullable.toString());
    }

    private static final String LAMBDA_RESULT = """
            package a;
            import java.util.function.Function;
            public class Retriever {
                private final Function<String, Double> minScore;
                public Retriever(Double minScore) { this(query -> minScore, 0); }
                private Retriever(Function<String, Double> dynamicMinScore, int unused) { this.minScore = dynamicMinScore; }
            }
            """;

    /**
     * A public signature's boxed parameter is Kotlin's {@code Double?} whatever the verdict (the Java ABI), so a lambda
     * returning it into a {@code Function<String, Double>} asserts it where the pass decides the lambda's result
     * non-null; without that verdict it prints as before (langchain4j EmbeddingStoreContentRetriever, maddi-mod#38).
     */
    @Test
    public void lambdaResultIntoNonNullSlot() {
        String kotlin = kotlin(LAMBDA_RESULT, new KotlinPrintOptions(new ByName(Set.of(), Set.of("=apply()")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "minScore: Double?");
        contains(kotlin, "this({ minScore!! }, 0)");
        String undecided = kotlin(LAMBDA_RESULT.replace("Retriever", "Retriever2"),
                new KotlinPrintOptions(new ByName(Set.of()), KotlinPrintOptions.NullCheck.ASSERT));
        contains(undecided, "this({ minScore }, 0)");
    }

    private static final String TYPE_TOKEN = """
            package a;
            import java.util.List;
            class Tokens {
                static abstract class TypeRef<T> { }
                private static final TypeRef<List<String>> LIST_TYPE = new TypeRef<>() { };
            }
            """;

    /**
     * {@code new TypeRef<>() {}} takes the type arguments of the field it initializes, as a constructor call does:
     * Kotlin's generics are invariant (langchain4j DefaultStructuredPromptFactory's MAP_TYPE, maddi-mod#38).
     */
    @Test
    public void typeTokenTakesTheFieldsTypeArguments() {
        String kotlin = kotlin(TYPE_TOKEN, new KotlinPrintOptions(new ByName(Set.of("LIST_TYPE<<>>")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "LIST_TYPE: TypeRef<MutableList<String?>> = object : TypeRef<MutableList<String?>>() { }");
    }

    private static final String VAL_COPIES = """
            package a;
            import java.util.List;
            class Stat {
                private final List<String> exprents;
                private String label;
                Stat(List<String> e) { exprents = e; }
                List<String> getExprents() { return exprents; }
                String getLabel() { return label; }
                void setLabel(String l) { label = l; }
                static int count(Stat stat) {
                    if (stat.getExprents() != null && !stat.getExprents().isEmpty()) return stat.getExprents().size();
                    if (stat.getLabel() != null) return stat.getLabel().length();
                    return 0;
                }
            }
            """;

    /**
     * A getter of a final field, tested against null and used again: a local val copy, which the test smart-casts.
     * Not for a getter of a field that changes ({@code label}, which {@code setLabel} assigns).
     */
    @Test
    public void valCopyOfAGetter() {
        String kotlin = kotlin(VAL_COPIES, new KotlinPrintOptions(new ByName(Set.of("getExprents()", "getLabel()",
                "exprents", "label", "l")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "val exprents = stat.getExprents()\nif (exprents != null && !exprents.isEmpty()) { return exprents.size }");
        contains(kotlin, "stat.getLabel()!!.length");
    }

    @Language("java")
    private static final String NULL_CHECK_SHAPES = """
            package a;
            import java.util.Objects;
            class C {
                String name;
                Integer count;
                String elvis(String s, String d) { return s != null ? s : d; }
                String elvisFlipped(String s) { return s == null ? "none" : s; }
                Integer safeCall(String s) { return s != null ? s.length() : null; }
                String safeCallFlipped(String s) { return s == null ? null : s.trim(); }
                String safeCallArgument(String s) { return s != null ? s.concat(s) : null; }
                String twice() { return name() != null ? name() : "x"; }
                String name() { return name; }
                boolean objectsEquals(String a, String b) { return Objects.equals(a, b); }
                boolean equalsNonNull(String a, String b) { return a.equals(b); }
                boolean notEquals(String a, String b) { return !a.equals(b); }
                boolean equalsNullable(String s, String b) { return s.equals(b); }
                boolean incomparable(Integer i, Long l) { return Objects.equals(i, l) || i.equals(l); }
                boolean floating(Double x, Double y) { return Objects.equals(x, y); }
                String concatenated(String s, String a) { return s != null ? s : a + "!"; }
                String nested(String s, boolean c) { return s != null ? s : c ? "x" : "y"; }
            }
            """;

    /** CodeLaser/maddi#140, item 1: Java's null-check conditionals and equals calls, as Kotlin writes them. */
    @Test
    public void nullCheckShapes() {
        String kotlin = kotlin(NULL_CHECK_SHAPES, new KotlinPrintOptions(new ByName(Set.of("s", "name()")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "fun elvis(s: String?, d: String): String = s ?: d");
        contains(kotlin, "fun elvisFlipped(s: String?): String = s ?: \"none\"");
        contains(kotlin, "fun safeCall(s: String?): Int? = s?.length");
        contains(kotlin, "= (s?.trim())!!");
        // the argument reads s, which ?. gives no smart cast: a let (#164)
        contains(kotlin, "s?.let { it.plus(it) }");
        // a call is evaluated twice in Java, once by ?:: kept
        contains(kotlin, "if (name() != null) name() else \"x\"");
        contains(kotlin, "fun objectsEquals(a: String, b: String): Boolean = a == b");
        contains(kotlin, "fun equalsNonNull(a: String, b: String): Boolean = a == b");
        contains(kotlin, "fun notEquals(a: String, b: String): Boolean = a != b");
        // s.equals(b) throws in Java when s is null; s == b does not
        contains(kotlin, "s!!.equals(b)");
        // Int == Long does not compile; Double == Double is IEEE on non-null doubles
        contains(kotlin, "Objects.equals(i, l) || i!!.equals(l)");
        contains(kotlin, "Objects.equals(x, y)");
        contains(kotlin, "s ?: \"$a!\"");
        contains(kotlin, "s ?: (if (c) \"x\" else \"y\")");
    }

    /**
     * guava's ForwardingCollection: an override of a mapped collection member takes Kotlin's parameter type, the
     * owner's type variable, whatever the verdict says: {@code add(element: E?)} overrides nothing.
     */
    @Test
    public void mappedOverrideParameterKeepsTheTypeVariable() {
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                abstract class Forwarding<E> extends AbstractCollection<E> {
                    abstract Collection<E> delegate();
                    @Override public boolean add(E element) { return delegate().add(element); }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("element")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "override fun add(element: E): Boolean");
        compiles(kotlin);
    }

    /**
     * Null stops at a type-variable slot (maddi-mod 77674c0c): a {@code List<K>} into which Java adds null
     * (fernflower's VBStyleCollection) and a {@code List<T>} collected from a nullable result (langchain4j's
     * BatchResponse.responses()). Java's list holds the nulls; the printer casts, unchecked, where Kotlin's types
     * disagree with the declaration.
     */
    @Test
    public void nullIntoTypeVariableSlot() {
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                class VB<E, K> {
                    private final List<K> keys = new ArrayList<>();
                    void addNull() { keys.add(null); }
                    static class Item<T> {
                        T value;
                        boolean ok() { return value != null; }
                        T response() { return value; }
                    }
                    static <T> List<T> responses(List<Item<T>> results) {
                        return results.stream().filter(Item::ok).map(Item::response).toList();
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("response()", "value")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "keys.add((null as K))");
        contains(kotlin, "as MutableList<T>)");
        compiles(kotlin);
    }

    /**
     * langchain4j's ModerationModel: {@code moderate(List.of(message))} with a nullable message. List.of is a static
     * of a mapped type, called with Java's parameter types, and takes no null all the same: asserted as in Java, where
     * it throws.
     */
    @Test
    public void nullableIntoListOfAsserted() {
        KotlinPrintOptions options = new KotlinPrintOptions(new ByName(Set.of("message")),
                KotlinPrintOptions.NullCheck.ASSERT);
        String kotlin = kotlin("""
                package a;
                import java.util.List;
                interface Moderation {
                    int moderate(List<String> messages);
                    default int moderate(String message) { return moderate(List.of(message)); }
                }
                """, options);
        contains(kotlin, "message!!");
        compiles(kotlin);
    }

    /**
     * guava's Ordering: {@code <E> List<E> sortedCopy(Iterable<E> elements)} prints {@code <E : Any>} where its
     * parameter's E is nullable and its result's is not; AllEqualOrdering's override takes the same bound, which
     * Kotlin wants identical.
     */
    @Test
    public void overrideTakesOverriddenBound() {
        KotlinPrintOptions options = new KotlinPrintOptions(new ByName(Set.of("e")), KotlinPrintOptions.NullCheck.ASSERT);
        String kotlin = kotlin("""
                package a;
                abstract class Ord {
                    <E> E first(E e) { return e; }
                }
                class AllEqual extends Ord {
                    @Override <E> E first(E e) { return e; }
                }
                """, options);
        contains(kotlin, "override fun <E : Any> first(");
        compiles(kotlin);
    }

    /**
     * guava's {@code Equivalence<T> implements BiPredicate<@Nullable T, @Nullable T>}: the supertype clause keeps the
     * type-use annotation's state, so that {@code test(t: T?, u: T?)} overrides what it says.
     */
    @Test
    public void supertypeArgumentDeclaredNullable() {
        KotlinPrintOptions options = new KotlinPrintOptions(new ByName(Set.of("t", "u")), KotlinPrintOptions.NullCheck.ASSERT);
        String kotlin = kotlin("""
                package a;
                import java.util.function.BiPredicate;
                import java.lang.annotation.*;
                @Target(ElementType.TYPE_USE) @interface Nullable { }
                abstract class Equiv<T> implements BiPredicate<@Nullable T, @Nullable T> {
                    @Override public boolean test(@Nullable T t, @Nullable T u) { return t == u; }
                }
                """, options);
        contains(kotlin, "BiPredicate<T?, T?>");
        compiles(kotlin);
    }

    /**
     * guava's {@code Iterators.partitionImpl}: {@code new UnmodifiableIterator<List<@Nullable T>>() {...}}. The
     * anonymous class's header keeps the type-use annotation's state, as a named class's does, so that its
     * {@code next(): MutableList<T?>} overrides what the header says (CodeLaser/maddi#144).
     */
    @Test
    public void anonymousSupertypeArgumentDeclaredNullable() {
        // the results as the pass reads them from guava's annotations: next() a List<T?>, the factories an It<List<T?>>
        KotlinPrintOptions options = new KotlinPrintOptions(
                new ByName(Set.of("next()<>", "get()<>", "ofClass()<<>>", "ofInterface()<<>>")), KotlinPrintOptions.NullCheck.ASSERT);
        String kotlin = kotlin("""
                package a;
                import java.util.Iterator;
                import java.util.List;
                import java.lang.annotation.*;
                @Target(ElementType.TYPE_USE) @interface Nullable { }
                class Partition {
                    abstract static class It<E> implements Iterator<E> {
                        @Override public boolean hasNext() { return false; }
                    }
                    static <T> It<List<@Nullable T>> ofClass() {
                        return new It<List<@Nullable T>>() {
                            @Override public List<@Nullable T> next() { return new java.util.ArrayList<>(); }
                        };
                    }
                    static <T> java.util.function.Supplier<List<@Nullable T>> ofInterface() {
                        return new java.util.function.Supplier<List<@Nullable T>>() {
                            @Override public List<@Nullable T> get() { return new java.util.ArrayList<>(); }
                        };
                    }
                }
                """, options);
        contains(kotlin, "object : It<MutableList<T?>>()");
        contains(kotlin, "object : Supplier<MutableList<T?>>");
        compiles(kotlin);
    }

    /**
     * guava's TopKSelector, ImmutableSet: {@code buffer = (T[]) new Object[2 * k]} into a field whose elements are
     * nullable. The cast takes the target's element state ({@code as Array<T?>}): Kotlin's arrays are invariant.
     */
    @Test
    public void arrayCastTakesTargetElementState() {
        KotlinPrintOptions options = new KotlinPrintOptions(new ByName(Set.of("buffer[]", "grid[]")),
                KotlinPrintOptions.NullCheck.ASSERT);
        String kotlin = kotlin("""
                package a;
                class TopK<T> {
                    private final T[] buffer;
                    TopK(int k) { this.buffer = (T[]) new Object[2 * k]; }
                    T first() { return buffer[0]; }
                }
                """, options);
        contains(kotlin, "as Array<T?>");
        compiles(kotlin);
    }

    /**
     * guava's Collections2, Maps: {@code return Lists.newArrayList(iterator()).toArray()} from a toArray() whose
     * Object[] holds nulls: toTypedArray<Any?>(), as Kotlin's arrays are invariant.
     */
    @Test
    public void toArrayTakesTargetElementState() {
        KotlinPrintOptions options = new KotlinPrintOptions(new ByName(Set.of("copy()[]")),
                KotlinPrintOptions.NullCheck.ASSERT);
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                class Copy {
                    private final List<String> items = new ArrayList<>();
                    Object[] copy() { return items.toArray(); }
                }
                """, options);
        contains(kotlin, "toTypedArray<Any?>()");
        compiles(kotlin);
    }

    /**
     * guava's ImmutableMap declares {@code abstract @Nullable V get(@Nullable Object key)}, and its subclasses override
     * it again. Kotlin's own Map declares {@code get(key: K): V?}, so the overrides keep the verdict's {@code V?}
     * instead of being clamped to V, as an override of Iterator.next(): E is.
     */
    @Test
    public void mapGetOverrideStaysNullable() {
        KotlinPrintOptions options = new KotlinPrintOptions(new ByName(Set.of("get()")), KotlinPrintOptions.NullCheck.ASSERT);
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                abstract class Base<K, V> extends AbstractMap<K, V> {
                    @Override public abstract V get(Object key);
                }
                class Single<K, V> extends Base<K, Set<V>> {
                    private final Map<K, V> delegate = new HashMap<>();
                    @Override public Set<V> get(Object key) {
                        V v = delegate.get(key);
                        return v == null ? null : Collections.singleton(v);
                    }
                    @Override public Set<Map.Entry<K, Set<V>>> entrySet() { return Collections.emptySet(); }
                }
                """, options);
        contains(kotlin, "abstract override fun get(key: K): V?");
        contains(kotlin, "override fun get(key: K): MutableSet<V>?");
        compiles(kotlin);
    }

    /**
     * guava's NullsFirstOrdering extends Ordering<@Nullable T> and overrides {@code <S extends @Nullable T> reverse()}:
     * the bound's type-use annotation prints ({@code S : T?}), else the override's bound differs from the overridden's.
     */
    @Test
    public void typeParameterBoundDeclaredNullable() {
        KotlinPrintOptions options = new KotlinPrintOptions(new ByName(Set.of()), KotlinPrintOptions.NullCheck.ASSERT);
        String kotlin = kotlin("""
                package a;
                import java.lang.annotation.*;
                @Target(ElementType.TYPE_USE) @interface Nullable { }
                abstract class Ord<T> {
                    <S extends T> Ord<S> reverse() { throw new UnsupportedOperationException(); }
                }
                class NullsFirst<T> extends Ord<@Nullable T> {
                    @Override <S extends @Nullable T> Ord<S> reverse() { throw new UnsupportedOperationException(); }
                }
                """, options);
        contains(kotlin, "<S : T?>");
        compiles(kotlin);
    }

    /** guava's AbstractNavigableMap: {@code Iterators.<@Nullable Entry<K, V>>getNext(it, null)} keeps the annotation. */
    @Test
    public void explicitTypeArgumentDeclaredNullable() {
        KotlinPrintOptions options = new KotlinPrintOptions(new ByName(Set.of("first()")), KotlinPrintOptions.NullCheck.ASSERT);
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                import java.lang.annotation.*;
                @Target(ElementType.TYPE_USE) @interface Nullable { }
                class Its {
                    static <T> T getNext(Iterator<? extends T> it, T defaultValue) { return it.hasNext() ? it.next() : defaultValue; }
                    static String first(List<String> list) { return Its.<@Nullable String>getNext(list.iterator(), null); }
                }
                """, options);
        contains(kotlin, "getNext<String?>(");
        compiles(kotlin);
    }

    /**
     * guava's GeneralRangeTest: a local whose type argument is nullable, from a generic call whose arguments make
     * Kotlin infer it non-null. The local's type is written, so that a later Int? range fits it.
     */
    @Test
    public void localTypedWhereGenericCallInfersNonNull() {
        KotlinPrintOptions options = new KotlinPrintOptions(new ByName(Set.of("r<>")), KotlinPrintOptions.NullCheck.ASSERT);
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                class Ranges {
                    static <T> List<T> range(T lower, T upper) { List<T> l = new ArrayList<>(); l.add(lower); l.add(upper); return l; }
                    static int size() {
                        List<Integer> r = range(2, 4);
                        return r.size();
                    }
                }
                """, options);
        contains(kotlin, "val r: MutableList<Int?>");
        compiles(kotlin);
    }

    /**
     * As {@link #localTypedWhereGenericCallInfersNonNull}, with Java's explicit type argument: {@code
     * Ranges2.<Integer>range(2, 4)} into a local whose elements are nullable, because {@code r.add(null)} writes a null
     * into them. Kotlin's generics are invariant: the explicit type argument takes the local's state, {@code
     * range<Int?>}; {@code range<Int>} is a {@code MutableList<Int>}, which the {@code MutableList<Int?>} local rejects.
     */
    @Test
    public void explicitTypeArgumentTakesLocalTypeArgumentState() {
        KotlinPrintOptions options = new KotlinPrintOptions(new ByName(Set.of("r<>")), KotlinPrintOptions.NullCheck.ASSERT);
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                class Ranges2 {
                    static <T> List<T> range(T lower, T upper) { List<T> l = new ArrayList<>(); l.add(lower); l.add(upper); return l; }
                    static int size() {
                        List<Integer> r = Ranges2.<Integer>range(2, 4);
                        r.add(null);
                        return r.size();
                    }
                }
                """, options);
        contains(kotlin, "range<Int?>(2, 4)");
        compiles(kotlin);
    }

    /**
     * A test's bare null into a non-null parameter is asserted, as the test expects the throw (guava's
     * {@code assertThrows(NullPointerException.class, …)}). A parameter that is the callee's own type variable,
     * {@code <X> one(X x)}, takes the null plain: the call may instantiate X nullable (guava's GeneralRangeTest).
     * {@code <X> all(List<X> xs)} cannot: a List is never null whatever X is, so the null is asserted. Kotlin cannot
     * infer X from {@code null!!}, a Nothing, and nothing else fixes it: the call writes Java's X, Object.
     */
    @Test
    public void testSourceNullIntoTypeVariableSlotAndGenericType() throws IOException {
        javaInspector = new JavaInspectorImpl();
        SourceSet testSourceSet = new SourceSetImpl.Builder()
                .setName(JavaInspector.TEST_PROTOCOL)
                .setUri(URI.create("file:/")).setTest(true).build();
        javaInspector.initialize(new InputConfigurationImpl.Builder()
                .addSourceSets(testSourceSet).addClassPath("jmod:java.base").build());
        javaInspector.onlyPreload();
        KotlinPrintOptions options = new KotlinPrintOptions(new ByName(Set.of()), KotlinPrintOptions.NullCheck.ASSERT);
        String kotlin = kotlin("""
                package a;
                import java.util.*;
                class Gen {
                    <X> void all(List<X> xs) { }
                    <X> void one(X x) { }
                    static void run(Gen g) { g.all(null); g.one(null); }
                }
                """, options);
        contains(kotlin, "g.all<Any>(null!!)");
        contains(kotlin, "g.one(null)");
        compiles(kotlin);
    }

    /**
     * guava's Finalizer: {@code Class<?> c = ref.get(); if (c == null) return null;} with a non-null verdict for c. A
     * wildcard local is written with stars (timefold), but not as non-null over WeakReference.get(), a {@code T?} for
     * Kotlin: inferred, {@code Class<*>?}, it is smart-cast by the check.
     */
    @Test
    public void wildcardLocalOverANullableInitializer() {
        String kotlin = kotlin("""
                package a.b;
                abstract class F {
                    java.lang.ref.WeakReference<Class<?>> ref;
                    java.lang.reflect.Method method() throws Exception {
                        Class<?> c = ref.get();
                        if (c == null) return null;
                        return c.getMethod("m");
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("method()"), Set.of("c")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "val c = ref.get()");
    }

    /**
     * jenkins's CLICommand: {@code p.parseArgument(args.toArray(new String[0]))} with a {@code List<String?>} verdict
     * for args. {@code toTypedArray<String>()} does not apply to it; the array takes the receiver's element state,
     * which a library's varargs parameter accepts (args4j's; String.join's here).
     */
    @Test
    public void toArrayOfNullableElements() {
        String kotlin = kotlin("""
                package a.b;
                import java.util.List;
                class C {
                    String main(List<String> args) {
                        return String.join(",", args.toArray(new String[0]));
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("args<>")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "args.toTypedArray<String?>()");
    }

    /**
     * jenkins's Iterators.removeNull: {@code return Iterators.filter(itr, Objects::nonNull)} with an
     * {@code Iterator<T?>} verdict for itr and an {@code Iterator<T>} result. Kotlin types the filtered iterator as
     * its argument, {@code UnmodifiableIterator<T?>}: the null filter is Java's unchecked narrowing, cast here.
     */
    @Test
    public void libraryNullFilterIntoNonNullElements() throws IOException {
        String kotlin = kotlinWithLibrary("""
                package a.b;
                import java.util.Iterator;
                import java.util.Objects;
                class I {
                    static <T> Iterator<T> removeNull(Iterator<T> itr) {
                        return com.google.common.collect.Iterators.filter(itr, Objects::nonNull);
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("itr<>")), KotlinPrintOptions.NullCheck.ASSERT),
                "com/google/common/collect", "com/google/common/base");
        contains(kotlin, "as MutableIterator<T>)");
        compiles(kotlin, List.of("com/google/common/collect", "com/google/common/base"));
    }

    /**
     * timefold's ListVariableDescriptor: {@code List<Object> getValue(Object)} overrides a nullable
     * {@code <V> V getValue(Object)}, and is printed with V. Its own result is non-null, which Kotlin's override may
     * narrow to: {@code Value_}, not the member's {@code Value_?}, so that getValue<MutableList<Any>>(entity).size
     * needs no assertion.
     */
    @Test
    public void genericOverrideNarrowsToNonNull() {
        String kotlin = kotlin("""
                package a.b;
                import java.util.List;
                class Descriptor {
                    Object value;
                    @SuppressWarnings("unchecked")
                    public <V> V getValue(Object entity) {
                        return (V) value;
                    }
                }
                class ListDescriptor extends Descriptor {
                    List<Object> list = new java.util.ArrayList<>();
                    @Override
                    public List<Object> getValue(Object entity) {
                        return list;
                    }
                    int size(Object entity) {
                        return getValue(entity).size();
                    }
                }
                class LoggedDescriptor extends Descriptor {
                    List<Object> list = new java.util.ArrayList<>();
                    @Override
                    public List<Object> getValue(Object entity) {
                        System.out.println(entity);
                        return list;
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("Descriptor.getValue()", "value")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "override fun <V> getValue(entity: Any): V = (list) as V");
        contains(kotlin, "getValue<MutableList<Any>>(entity).size");
        contains(kotlin, "return (list) as V");
        compiles(kotlin);
    }

    /**
     * timefold's collectors: BiConstraintCollector declares {@code Function<ResultContainer_, @Nullable Result_>
     * finisher()}, and AndThenBiCollector's override returns a plain {@code Function<ResultContainer_, Result_>}.
     * Java's Function is invariant for Kotlin: the override takes the member's declared argument states.
     */
    @Test
    public void overrideTakesTheMembersDeclaredArgumentStates() {
        String kotlin = kotlin("""
                package a.b;
                import java.util.function.Function;
                import org.jspecify.annotations.Nullable;
                interface Collector<C, R> {
                    Function<C, @Nullable R> finisher();
                }
                class AndThen<C, R> implements Collector<C, R> {
                    @Override
                    public Function<C, R> finisher() {
                        return c -> null;
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of()), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "override fun finisher(): Function<C, R?>");
        compiles(kotlin, List.of("org/jspecify/annotations"));
    }

    /**
     * timefold's EntityDescriptor: {@code if (list != null) return list;} with a nullable field, into a
     * SequencedCollection result: asserted, and cast as a non-null List is (Kotlin's MutableList is no
     * SequencedCollection for kotlinc).
     */
    @Test
    public void assertedMappedCollectionIntoSequenced() {
        String kotlin = kotlin("""
                package a.b;
                import java.util.List;
                import java.util.SequencedCollection;
                class D {
                    List<String> names;
                    SequencedCollection<String> names() {
                        return names;
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("names")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "(names!! as SequencedCollection<String>)");
        compiles(kotlin);
    }

    /**
     * timefold's SelectionSorterAdapter: {@code SelectionSorter<?, T> getInnerSorter()} overrides
     * {@code <S> SelectionSorter<S, T> getInnerSorter()}, whose S the verdicts hold non-null. The override is printed
     * with the member's S (Kotlin's cannot drop it), and with its bound: Kotlin wants an override's bounds equal.
     */
    @Test
    public void genericOverrideTakesTheMembersBound() {
        String kotlin = kotlin("""
                package a.b;
                interface Sorter<A, B> { }
                interface Holder<T> {
                    <S> Sorter<S, T> inner();
                }
                class Adapter<T> implements Holder<T> {
                    Sorter<?, T> sorter;
                    Adapter(Sorter<?, T> sorter) { this.sorter = sorter; }
                    @Override
                    @SuppressWarnings("unchecked")
                    public Sorter<?, T> inner() {
                        return sorter;
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of(), Set.of("<S>")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "fun <S : Any> inner(): Sorter<S, T>");
        contains(kotlin, "override fun <S : Any> inner(): Sorter<S, T>");
    }

    /**
     * timefold's CompositeSelectionFilter: {@code static final SelectionFilter NOOP = (scoreDirector, selection) ->
     * true;}, a raw SAM type whose Solution_ the verdicts hold non-null. Erased, it is {@code Any} there, not the
     * {@code Any?} the bound rejects.
     */
    @Test
    public void rawTypeErasesANonNullParameterToAny() {
        String kotlin = kotlin("""
                package a.b;
                interface Filter<Solution_, T> {
                    boolean accept(Solution_ solution, T selection);
                }
                class Filters {
                    @SuppressWarnings("rawtypes")
                    static final Filter NOOP = (solution, selection) -> true;
                }
                """, new KotlinPrintOptions(new ByName(Set.of(), Set.of("<Solution_>")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "Filter<Any, Any?>");
    }

    /**
     * jenkins's DiskSpaceMonitorDescriptor: its own code puts null into its superclass's slot, and the verdicts
     * (NullabilityFacts.parentClass) make it extend AbstractAsyncNodeMonitorDescriptor<DiskSpace?>. The header writes
     * it so, which its override of monitor(): Map<Computer, DiskSpace?> needs.
     */
    @Test
    public void superclassTakesTheVerdictsArguments() {
        String kotlin = kotlin("""
                package a.b;
                import java.util.ArrayList;
                class Names extends ArrayList<String> {
                    void addMissing() {
                        add(null);
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("super:Names")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "class Names : ArrayList<String?>()");
    }

    /**
     * jenkins's ProcessTree: {@code parse(m, size, envVars::addLine)} on a lazily cached, nullable field. Java's bound
     * reference evaluates its receiver and throws on null where it is created; Kotlin rejects a bound reference on a
     * nullable receiver. Asserted: {@code envVars!!::addLine}.
     */
    @Test
    public void boundReferenceOnANullableReceiver() {
        String kotlin = kotlin("""
                package a.b;
                import java.util.ArrayList;
                import java.util.List;
                import java.util.function.Consumer;
                class Cache {
                    List<String> lines;
                    static void parse(Consumer<String> sink) { sink.accept("x"); }
                    List<String> lines() {
                        if (lines != null) return lines;
                        lines = new ArrayList<>();
                        parse(lines::add);
                        return lines;
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("lines")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "parse(lines!!::add)");
        compiles(kotlin);
    }

    /**
     * #164: {@code x != null ? f(x) : null}, x a nullable local or parameter used in f's arguments, is Kotlin's
     * {@code x?.let { f(it) }} (jenkins's PluginManager: {@code context != null ?
     * ServletContextWrapper.toJakartaServletContext(context) : null}). A call on x stays {@code x?.m()}; a body with a
     * lambda stays an if, where {@code it} would be ambiguous.
     */
    @Test
    public void nullGuardedArgumentIsLet() {
        String kotlin = kotlin("""
                package a.b;
                class C {
                    static String wrap(String s) { return "<" + s + ">"; }
                    String f(String context) { return context != null ? wrap(context) : null; }
                    String g(String context) { return context == null ? null : wrap(context).trim(); }
                    Integer h(String text) { return text != null ? text.length() : null; }
                    Runnable r(String text) { return text != null ? () -> wrap(text) : null; }
                    static class Holder { String value; }
                    String field(Holder holder) { return holder != null ? holder.value : null; }
                    Integer length(int[] values) { return values != null ? values.length : null; }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("context", "text", "holder", "values", "value", "f()", "g()", "h()", "r()",
                        "field()", "length()")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "context?.let { wrap(it) }");
        contains(kotlin, "context?.let { wrap(it).trim() }");
        contains(kotlin, "text?.length");
        contains(kotlin, "if (text != null)");
        contains(kotlin, "holder?.value");
        contains(kotlin, "values?.size");
        compiles(kotlin);
    }

    /**
     * #164: {@code x != null ? f(x) : d} is {@code x?.let { f(it) } ?: d} when f(x) is never null: an object creation,
     * a primitive, a translated method's non-null result. A library call's platform-typed result may be null, which
     * would fall through to d where Java gives null: that stays an if/else.
     */
    @Test
    public void nullGuardedArgumentIsLetElse() {
        String kotlin = kotlin("""
                package a.b;
                import java.util.Map;
                class C {
                    static final C NONE = new C("-");
                    private final String name;
                    C(String name) { this.name = name; }
                    static String fmt(String s) { return "[" + s + "]"; }
                    static C wrap(String x) { return x != null ? new C(x) : NONE; }
                    static int size(String x) { return x != null ? x.length() + 1 : 0; }
                    static String shown(String x) { return x != null ? fmt(x) : "none"; }
                    static String looked(String x, Map<String, String> m) { return x != null ? m.get(x) : "d"; }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("x", "looked()")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "x?.let { C(it) } ?: NONE");
        contains(kotlin, "x?.let { it.length + 1 } ?: 0");
        contains(kotlin, "x?.let { fmt(it) } ?: \"none\"");
        assertFalse(kotlin.contains("let { m"), kotlin);
        compiles(kotlin);
    }

    /**
     * #164: a nullable value tested and used in one condition, read once with {@code ?.}. fernflower's
     * {@code first.getExprents() != null && !first.getExprents().isEmpty()}. A getter only where the analysis has it
     * non-modifying: Java calls it twice, Kotlin once. A field of {@code this} reads the same twice, as nothing runs
     * in between. Within a longer chain too; not for a call that may modify.
     */
    @Test
    public void nullTestedGetterInOneCondition() {
        String source = """
                package a.b;
                import java.util.List;
                class C {
                    private List<String> items;
                    private String name;
                    private String label;
                    List<String> getItems() { return items; }
                    String getName() { return name; }
                    String next() { label = label + "x"; return label; }
                    boolean some() { return getItems() != null && !getItems().isEmpty(); }
                    boolean none(C other) { return other.getItems() == null || other.getItems().isEmpty(); }
                    boolean named(String n) { return getName() != null && getName().startsWith(n); }
                    boolean unnamed(String n) { return getName() != null && !getName().startsWith(n); }
                    boolean open(String n) { return getName() == null || getName().startsWith(n); }
                    boolean closed(String n) { return getName() == null || !getName().startsWith(n); }
                    boolean both(boolean a, String n) { return a && getName() != null && getName().endsWith(n); }
                    boolean labelled(String n) { return label != null && label.contains(n); }
                    boolean modifying() { return next() != null && !next().isEmpty(); }
                }
                """;
        KotlinPrintOptions options = new KotlinPrintOptions(new ByName(Set.of("items", "name", "label", "getItems()", "getName()", "next()")),
                KotlinPrintOptions.NullCheck.ASSERT);
        Consumer<TypeInfo> nonModifying = type -> type.methodStream()
                .filter(m -> m.name().startsWith("get"))
                .forEach(m -> m.analysis().set(PropertyImpl.NON_MODIFYING_METHOD,
                        ValueImpl.BoolImpl.TRUE));
        String kotlin = kotlin(source, options, nonModifying);
        contains(kotlin, "!getItems().isNullOrEmpty()");
        contains(kotlin, "other.getItems().isNullOrEmpty()");
        contains(kotlin, "getName()?.startsWith(n) == true");
        contains(kotlin, "getName()?.startsWith(n) == false");
        contains(kotlin, "getName()?.startsWith(n) != false");
        contains(kotlin, "getName()?.startsWith(n) != true");
        contains(kotlin, "a && getName()?.endsWith(n) == true");
        contains(kotlin, "label?.contains(n) == true");
        contains(kotlin, "next() != null && !next()!!.isEmpty()");
        compiles(kotlin);
        // without the modification analysis, Java's two calls (the same class in a package of its own: a second parse)
        String without = kotlin(source.replace("package a.b;", "package a.c;"), options.withModification(ModificationFacts.NONE),
                nonModifying);
        contains(without, "getName() != null && getName()!!.startsWith(n)");
        contains(without, "label?.contains(n) == true");
    }

    /**
     * fernflower's ConverterHelperTest: {@code String.format(message, className, element)} with nullable arguments.
     * Java's static takes them, and prints "null"; {@code !!} would throw. List.of's E takes none
     * ({@link #nullableIntoListOfAsserted}).
     */
    @Test
    public void nullableIntoStaticOfMappedType() {
        String kotlin = kotlin("""
                package a;
                class F {
                    static String check(boolean ok, String className, String element) {
                        String m = ok ? "a %s %s" : "b %s %s";
                        return String.format(m, className, element);
                    }
                    static String plain(String className) { return String.valueOf(className); }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("className", "element")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "java.lang.String.format(m, className, element)");
        assertFalse(kotlin.contains("className!!"), kotlin);
        compiles(kotlin);
    }

    /**
     * A cast of a library result into a nullable result: guava's AbstractFutureState returns
     * {@code (Waiter) UNSAFE.getAndSetObject(…)} from a {@code @Nullable Waiter gasWaiters(…)}. Kotlin types the call
     * as a platform type, and {@code as Waiter} would throw on the null Java's cast lets through: {@code as Waiter?}.
     */
    @Test
    public void castOfLibraryResultIntoNullableResult() {
        String kotlin = kotlin("""
                package a.c;
                import java.util.concurrent.atomic.AtomicReference;
                class Swapper {
                    private final AtomicReference<Object> ref = new AtomicReference<>();
                    String swap(String update) { return (String) ref.getAndSet(update); }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("swap()")), KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "fun swap(update: String): String? = ref.getAndSet(update) as String?");
        compiles(kotlin);
    }

    /**
     * guava's Multisets.UnmodifiableMultiset: {@code entrySet = (Set) unmodifiableSet(delegate.entrySet())}, a raw cast
     * of a typed library result into a nullable field, whose value is also returned non-null: the field's type
     * arguments, not {@code MutableSet<*>}, and non-null, as the factory never returns null.
     */
    @Test
    public void rawCastOfLibraryResultIntoNullableField() {
        String kotlin = kotlin("""
                package a.r;
                import java.util.Collections;
                import java.util.HashMap;
                import java.util.Map;
                import java.util.Set;
                class Entries<E> {
                    private Set<Map.Entry<E, E>> entries;
                    private final Map<E, E> delegate = new HashMap<>();
                    Set<Map.Entry<E, E>> entries() {
                        Set<Map.Entry<E, E>> es = entries;
                        return es == null ? entries = (Set) Collections.unmodifiableSet(delegate.entrySet()) : es;
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("entries", "es")), KotlinPrintOptions.NullCheck.ASSERT));
        assertFalse(kotlin.contains("MutableSet<*>"), kotlin);
        compiles(kotlin);
    }

    /**
     * guava's Iterators.filter: inside the anonymous AbstractIterator, {@code retainIfTrue.apply(element)} hands a
     * nullable element of filter's own T, an enclosing method's, to a {@code Predicate<? super T>}. Java passes the
     * null through, as for any T; {@code !!} would throw (guava's null-element collection tests).
     */
    @Test
    public void enclosingMethodTypeVariableArgument() {
        String kotlin = kotlin("""
                package a.f;
                import java.util.Iterator;
                import java.util.function.Predicate;
                class Filters {
                    interface Next<T> { T next(); }
                    static <T> Next<T> filter(Iterator<T> unfiltered, Predicate<? super T> retainIfTrue) {
                        return new Next<T>() {
                            public T next() {
                                while (unfiltered.hasNext()) {
                                    T element = unfiltered.next();
                                    if (retainIfTrue.test(element)) return element;
                                }
                                return null;
                            }
                        };
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("element", "next()")), KotlinPrintOptions.NullCheck.ASSERT));
        assertFalse(kotlin.contains("element!!"), kotlin);
        compiles(kotlin);
    }

    /**
     * guava's Iterators.removeAll: {@code elementsToRemove.contains(removeFrom.next())} on a {@code Collection<?>}, an
     * element of an {@code Iterator<?>}. Java's contains takes the null and finds nothing; {@code !!} would throw
     * (guava's retainAll/removeAll null tests). Kotlin's {@code Collection<*>} takes any {@code Any?} through the
     * stdlib extension.
     */
    @Test
    public void lookupInWildcardCollection() {
        String kotlin = kotlin("""
                package a.r;
                import java.util.Collection;
                import java.util.Iterator;
                class Removal {
                    static boolean removeAll(Iterator<?> removeFrom, Collection<?> elementsToRemove) {
                        boolean result = false;
                        while (removeFrom.hasNext()) {
                            if (elementsToRemove.contains(removeFrom.next())) {
                                removeFrom.remove();
                                result = true;
                            }
                        }
                        return result;
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of()), KotlinPrintOptions.NullCheck.ASSERT));
        assertFalse(kotlin.contains("next()!!"), kotlin);
        compiles(kotlin);
    }

    /**
     * guava's ArrayTable: {@code Row extends ArrayMap<C, @Nullable V>} overrides ArrayMap's {@code abstract V
     * getValue(int)} with a nullable {@code at(…)}. ArrayMap's V is non-null, but Row's class instantiates it
     * nullable, so {@code getValue(): V?} is a legal override; keeping {@code V} and casting threw on a null cell.
     */
    @Test
    public void overrideOfNullablyInstantiatedTypeVariable() {
        String kotlin = kotlin("""
                package a.t;
                class Grid<V> {
                    abstract static class Slots<W> {
                        abstract W getValue(int index);
                        W get(int index) { return getValue(index); }
                    }
                    V at(int index) { return null; }
                    class Row extends Slots<V> {
                        V getValue(int index) { return at(index); }
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("super:Row", "Row.getValue()", "at()")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "override fun getValue(index: Int): V?");
        assertFalse(kotlin.contains("as V)"), kotlin);
        compiles(kotlin);
    }

    /**
     * guava's ArrayTable: an anonymous {@code Tables.AbstractCell<R, C, @Nullable V>} overrides
     * {@code Table.Cell<R, C, V>.getValue()}; the nullable instantiation reaches Cell through AbstractCell, whose type
     * parameters are in another order.
     */
    @Test
    public void overrideOfTypeVariableNullablyInstantiatedThroughSupertype() {
        String kotlin = kotlin("""
                package a.t;
                class Grid<V> {
                    interface Cell<K, B> {
                        B getValue();
                    }
                    abstract static class AbstractCell<Y, K> implements Cell<K, Y> {
                        public int hashCode() { return java.util.Objects.hashCode(getValue()); }
                    }
                    V at() { return null; }
                    class Slot extends AbstractCell<V, String> {
                        public V getValue() { return at(); }
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("super:Slot", "Slot.getValue()", "at()")),
                KotlinPrintOptions.NullCheck.ASSERT));
        contains(kotlin, "override fun getValue(): V?");
        assertFalse(kotlin.contains("as V)"), kotlin);
        compiles(kotlin);
    }

    /**
     * guava's AbstractTable.CellSet.contains: {@code Maps.immutableEntry(cell.getColumnKey(), cell.getValue())} on a
     * {@code Cell<?, ?, ?>} instantiates immutableEntry's nullable-bounded type variables with the captures; their
     * values were asserted non-null, and a null cell value threw.
     */
    @Test
    public void wildcardGettersIntoTypeVariableParameters() {
        String kotlin = kotlin("""
                package a.t;
                import java.util.*;
                class Tab {
                    interface Cell<C, V> {
                        C getColumnKey();
                        V getValue();
                    }
                    static <K, W> Map.Entry<K, W> entry(K k, W w) { return new AbstractMap.SimpleImmutableEntry<>(k, w); }
                    boolean contains(Collection<?> entries, Object o) {
                        if (o instanceof Cell) {
                            Cell<?, ?> cell = (Cell<?, ?>) o;
                            return entries.contains(entry(cell.getColumnKey(), cell.getValue()));
                        }
                        return false;
                    }
                }
                """, new KotlinPrintOptions(new ByName(Set.of("o"), Set.of()), KotlinPrintOptions.NullCheck.ASSERT));
        assertFalse(kotlin.contains("!!"), kotlin);
        compiles(kotlin);
    }

    /**
     * #164, the block form: fernflower's {@code if (stat.getExprents() != null) { for (Exprent e : stat.getExprents()) … }}.
     * The getter reads a field its setter reassigns, so the copy serves the statement only, where nothing changes the
     * field: the getter is non-modifying, and so is every call that could reach the receiver. Not where the statement
     * calls the setter, nor where a lambda, which may run later, calls the getter.
     */
    @Test
    public void nullTestedGetterInBlock() {
        String source = """
                package a.d;
                import java.util.ArrayList;
                import java.util.List;
                class U {
                    static class S {
                        private List<String> exprents;
                        private String label;
                        List<String> getExprents() { return exprents; }
                        void setExprents(List<String> exprents) { this.exprents = exprents; }
                        String getLabel() { return label; }
                        void setLabel(String label) { this.label = label; }
                    }
                    static int count(S stat) {
                        int n = 0;
                        if (stat.getExprents() != null) {
                            for (String e : stat.getExprents()) n += e.length();
                        }
                        return n;
                    }
                    static int labelLength(S stat, List<String> out) {
                        if (stat.getLabel() != null) {
                            out.add(stat.getLabel());
                            return stat.getLabel().length();
                        }
                        return 0;
                    }
                    static int reset(S stat) {
                        if (stat.getExprents() != null) {
                            stat.setExprents(new ArrayList<>());
                            return stat.getExprents().size();
                        }
                        return 0;
                    }
                    static Runnable later(S stat) {
                        if (stat.getLabel() != null) {
                            return () -> System.out.println(stat.getLabel().length());
                        }
                        return null;
                    }
                }
                """;
        KotlinPrintOptions options = new KotlinPrintOptions(new ByName(Set.of("exprents", "label", "getExprents()",
                "getLabel()", "later()")), KotlinPrintOptions.NullCheck.ASSERT);
        String kotlin = kotlin(source, options, type -> type.recursiveSubTypeStream()
                .flatMap(TypeInfo::methodStream)
                .filter(m -> m.name().startsWith("get"))
                .forEach(m -> m.analysis().set(PropertyImpl.NON_MODIFYING_METHOD,
                        ValueImpl.BoolImpl.TRUE)));
        contains(kotlin, "val exprents = stat.getExprents()\nif (exprents != null)");
        contains(kotlin, "for (e in exprents)");
        contains(kotlin, "val label = stat.getLabel()\nif (label != null)");
        contains(kotlin, "out.add(label)");
        contains(kotlin, "return label.length");
        contains(kotlin, "return stat.getExprents()!!.size");
        contains(kotlin, "stat.getLabel()!!.length");
        compiles(kotlin);
    }

    /**
     * #164, the block form, fernflower's SwitchPatternHelper: {@code exitExprent.getValue() instanceof NewExprent newExprent
     * && newExprent.getConstructor() != null}. The pattern variable is bound in the statement's own condition, so no copy
     * of its getter goes before the statement (the revert of c316cace5). And the copy and its statement are indented as
     * the block's other statements.
     */
    @Test
    public void nullTestedGetterOnPatternVariable() {
        String source = """
                package a.d;
                class V {
                    static class C { String name() { return "c"; } }
                    static class E { }
                    static class N extends E {
                        private C constructor;
                        C getConstructor() { return constructor; }
                        void setConstructor(C constructor) { this.constructor = constructor; }
                    }
                    static class X extends E {
                        private E value;
                        E getValue() { return value; }
                    }
                    static boolean fastExit(E expected) {
                        boolean delete = false;
                        if (expected instanceof X exit && exit.getValue() instanceof N n && n.getConstructor() != null) {
                            C constructor = n.getConstructor();
                            delete = "m".equals(constructor.name());
                        }
                        return delete;
                    }
                    static int indented(N n, int k) {
                        if (k > 0) {
                            if (n.getConstructor() != null) {
                                return n.getConstructor().name().length();
                            }
                        }
                        return 0;
                    }
                }
                """;
        KotlinPrintOptions options = new KotlinPrintOptions(new ByName(Set.of("constructor", "value", "getConstructor()",
                "getValue()")), KotlinPrintOptions.NullCheck.ASSERT);
        String kotlin = kotlin(source, options, type -> type.recursiveSubTypeStream()
                .flatMap(TypeInfo::methodStream)
                .filter(m -> !m.name().startsWith("set"))
                .forEach(m -> m.analysis().set(PropertyImpl.NON_MODIFYING_METHOD,
                        ValueImpl.BoolImpl.TRUE)));
        assertTrue(kotlin.indexOf("val constructor") > kotlin.indexOf("if (expected is X"), kotlin);
        // exactly: this file's contains() ignores indentation
        assertTrue(kotlin.contains("""
                            if (k > 0) {
                                val constructor = n.getConstructor()
                                if (constructor != null) { return constructor.name().length }
                            }
                """), kotlin);
        compiles(kotlin);
    }
}
