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

package io.codelaser.maddi.cst.api.element;

import java.util.List;
import java.util.function.BiConsumer;

import io.codelaser.maddi.annotation.NotNull;
import io.codelaser.maddi.cst.api.info.Info;
import io.codelaser.maddi.cst.api.info.InfoMapView;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.LocalVariable;

/**
 * A fine-grained map from well-known syntactic positions (keywords, punctuation, comma separators)
 * to their precise {@link Source} coordinates within a single CST element.
 * <p>
 * Many keys are singleton sentinel objects defined as constants on this interface
 * (e.g. {@link #EXTENDS}, {@link #ARGUMENT_COMMAS}). <b>Not all of them are.</b> Where the position belongs
 * to something the element already owns, that object <em>is</em> the key, and there is no constant to find:
 * <ul>
 *     <li>the type-nature keyword ({@code class}, {@code interface}, {@code enum}, {@code record}) is keyed
 *     by {@link TypeInfo#typeNature()} — this is the token to replace when converting a class to a record;</li>
 *     <li>a type's simple name is keyed by the name {@code String};</li>
 *     <li>a type or method modifier is keyed by the modifier object;</li>
 *     <li>a {@link TypeParameter}, a {@link ParameterizedType} or a {@link TypeInfo} occurring inside the
 *     element is keyed by itself, which is what lets the same type appear more than once.</li>
 * </ul>
 * Reading the constant list alone therefore <em>understates</em> what is recorded; before concluding that a
 * position is unavailable, check whether it is keyed by the object that owns it.
 * <p>
 * ⛔ Lookup is by object <b>IDENTITY</b>, for every key including the {@code String} ones: the implementation is
 * an {@code IdentityHashMap}. A {@code String} key therefore works only when the caller holds the very instance
 * that was stored -- {@code detail(field.name())} hits where {@code detail("x")} misses, and two interned literals
 * happen to match only because the JVM interns them. Retrieving a position keyed by a name computed at runtime is
 * impossible, which is why {@link #PROPERTY_NAME} is a sentinel rather than the property's name.
 * <p>
 * {@code DetailedSources} is used during source-accurate pretty-printing and when
 * computing the {@link Element.TypeReference} import information for parameterised types,
 * where the same {@link TypeInfo} may appear multiple times within one element.
 */
public interface DetailedSources {

    /**
     * Position of the closing {@code )} of a record component list or method formal-parameter list.
     */
    Object END_OF_PARAMETER_LIST = new Object();
    /**
     * Position of the {@code extends} keyword in a type declaration header.
     */
    Object EXTENDS = new Object();
    /**
     * Position of the {@code implements} keyword in a type declaration header.
     */
    Object IMPLEMENTS = new Object();
    /**
     * Position of the {@code permits} keyword in a sealed type declaration header.
     */
    Object PERMITS = new Object();
    /**
     * Source range spanning the entire field declaration (type + name + initialiser).
     */
    Object FIELD_DECLARATION = new Object();
    /**
     * Source range of a javadoc comment as written, from its opening {@code /**} through its closing
     * {@code *&#47;}, set on the {@link JavaDoc}'s own source. That source spans the comment's TEXT only, and
     * consumers placing a word inside the comment count from it. This range is for a consumer that removes or moves
     * the comment itself and needs its first character -- which it cannot infer when the line also holds code, as
     * in {@code /** the second *&#47; B,}.
     */
    Object WHOLE_COMMENT = new Object();
    /**
     * Present on the source of the body of an {@code if}, {@code else}, {@code for}, {@code while} or {@code do}
     * that was written without braces ({@code if (c) return x;}): the block is javac's wrapper around the one
     * statement. The Java printer writes such a body without braces as long as it still holds that one statement
     * (CodeLaser/maddi#49).
     */
    Object BRACELESS = new Object();

    /**
     * Present on the source of a lambda's body written as a block ({@code () -> { a(); }}). The Java printer keeps
     * the braces even when the block holds the one return or expression statement it could print as an expression
     * body (CodeLaser/maddi#137).
     */
    Object BLOCK_BODY = new Object();
    /**
     * Position of the comma that <em>precedes</em> an element in a comma-separated list.
     * Computed for formal type parameter lists, formal method parameter lists, field declaration lists, and
     * local-variable declaration lists. For a local variable it is nested in each variable's name source.
     */
    Object PRECEDING_COMMA = new Object();
    /**
     * Position of the comma that <em>follows</em> an element in a comma-separated list.
     * Computed for formal type parameter lists, formal method parameter lists, field declaration lists, and
     * local-variable declaration lists. For a local variable it is nested in each variable's name source.
     */
    Object SUCCEEDING_COMMA = new Object();
    /**
     * Position of the {@code =} sign in a field or local-variable declarator. For a field it sits directly on
     * the field's source; for a local variable it is nested in each variable's name source, so the multiple
     * declarators of a single {@code LocalVariableCreation} each carry their own operator.
     */
    Object SUCCEEDING_EQUALS = new Object();
    /**
     * Positions of all {@code ,} separators in a method-call / constructor-call / annotation argument list.
     */
    Object ARGUMENT_COMMAS = new Object();
    /**
     * Position of the closing {@code )} of a method-call / constructor-call / annotation argument list.
     */
    Object END_OF_ARGUMENT_LIST = new Object();

    Object TYPE_ARGUMENT_COMMAS = new Object();
    Object EXTENDS_COMMAS = new Object();
    Object IMPLEMENTS_COMMAS = new Object();
    Object PERMITS_COMMAS = new Object();
    Object THROWS_COMMAS = new Object();
    Object TYPE_BOUND_AMPERSANDS = new Object();
    /**
     * Position of the {@code final} keyword on a parameter. Type, method and field modifiers are keyed by their
     * {@code Modifier} object (e.g. {@code dsb.put(methodModifierPublic(), source)}), but a parameter has only an
     * {@code isFinal()} flag and no modifier object, so its {@code final} source sits on the parameter's own
     * source under this sentinel.
     */
    Object FINAL = new Object();

    /**
     * Position of Kotlin's {@code override} keyword, on the method's own source (a property's, for an overriding
     * property). It is a modifier in Kotlin, where Java has an annotation, so the CST -- which models Java -- has no
     * modifier object to key it by, as {@link #FINAL} has none on a parameter.
     * <p>
     * A member that stops overriding must lose it or the code does not compile ("overrides nothing"), which is what a
     * rename of one member of an override family needs.
     */
    Object OVERRIDE = new Object();

    /**
     * Position of a parameter's default value (e.g. Kotlin {@code b: Int = 1}), on the parameter's own source. The
     * value is the callee's code, evaluated when a call omits the argument: the Kotlin front end converts it into the
     * body of the callee's synthetic {@code f$default}, as kotlinc compiles it, and a call omitting an argument calls
     * that. On the declaration, this position tells a caller how few arguments the parameter list accepts.
     */
    Object DEFAULT_VALUE = new Object();

    /**
     * Position of the name of the PROPERTY an accessor belongs to, on that accessor's own source, for a property
     * that has NO backing field: an interface's {@code val x: T}, an abstract one, or a computed one.
     * <p>
     * A backed property is a {@code FieldInfo} and carries its name position under its own name. An unbacked one
     * has no field at all, so the accessor is the only {@code Info} that a rename of the property can edit -- and
     * it is named {@code getX}, not {@code x}. Hence a sentinel rather than the name: lookup here is by object
     * IDENTITY, and the property's name is a runtime String no caller could hold the same instance of, where a
     * {@code FieldInfo}'s {@code name()} returns the very instance that was stored.
     * <p>
     * ⛔ The accessor's JVM name is deliberately NOT recorded: {@code getX} is spelled nowhere in Kotlin source,
     * and a rename decides whether a method is an overload from exactly that absence.
     */
    Object PROPERTY_NAME = new Object();

    /**
     * Source-form markers. A surface construct that desugars to a more general CST node carries one of these
     * on that node's source, recording how it was written so a refactoring engine can reproduce the original
     * syntax rather than the expansion. The value is the position of the operator token. Cross-language sugar
     * (Kotlin/C#/Groovy/TypeScript variants), so they live in the language-agnostic API.
     */
    /** A null-coalescing operator (e.g. Kotlin {@code a ?: b}) on the {@code InlineConditional} it expands to. */
    Object NULL_COALESCING = new Object();
    /** A null-safe access/call operator (e.g. Kotlin {@code a?.b}) on the {@code InlineConditional} it expands to. */
    Object NULL_SAFE = new Object();
    /**
     * A type written as a C# {@code record} or {@code record struct}, on the type's own source (maddi#239). The CST has
     * the class or struct with its members as written; the compiler adds the record's value equality ({@code Equals},
     * {@code GetHashCode}, {@code ==}, its {@code IEquatable<T>}) and {@code ToString}, which a printer of C# leaves to
     * it by writing the keyword. Not Java's record: the type's nature is a class's or a struct's.
     */
    Object RECORD = new Object();
    /**
     * A C# {@code with} expression, {@code x with { P = v }}, on the {@code ConstructorCall} it expands to (maddi#239):
     * a synthetic constructor whose body calls the type's copy constructor on its first parameter, then assigns the
     * initializer's members, as an object initializer's does. The value is the position of the {@code with} keyword.
     */
    Object WITH = new Object();
    /**
     * A C# extension method called as a member of its first argument, {@code builder.Register(x)}, on the static
     * {@code MethodCall} it is, {@code RegistrationExtensions.Register(builder, x)} (maddi#239). A printer of C# writes
     * it so again: the class it names is not always one C# can name unambiguously where the call is.
     */
    Object EXTENSION_CALL = new Object();
    /**
     * The arguments a C# call left to their parameters' defaults, {@code x.ShouldNotBeNull()} of
     * {@code ShouldNotBeNull<T>(T, string? customMessage = null)}, on the {@code MethodCall} or {@code ConstructorCall}
     * that passes them explicitly (maddi#239): a list with one position per such argument, the last ones. A printer of
     * C# leaves them out again: written, they may make the call ambiguous, or spell what a caller-info attribute
     * supplies (the file's path).
     */
    Object DEFAULT_ARGUMENTS = new Object();
    /** An index-access operator (e.g. Kotlin {@code a[i]}) on the {@code get}/{@code set} call it expands to. */
    Object INDEX_ACCESS = new Object();
    /** A non-null assertion (e.g. Kotlin {@code a!!}) on the asserted expression. */
    Object NON_NULL_ASSERTION = new Object();
    /**
     * A member of a union written as a member of the union, {@code x.name} of an {@code x: A | B} (maddi#258), on what
     * it expands to: the {@code InlineConditional} {@code x instanceof A a ? a.name : ((B) x).name}, or, for an
     * assignment {@code x.name = v}, the {@code IfElseStatement}. A printer of the language writes {@code x.name}
     * again. The value is the position of the member's name.
     */
    Object UNION_MEMBER = new Object();
    /**
     * A member of one part of an intersection written as a member of the intersection, {@code x.name} of an
     * {@code x: A & B} (maddi#258), on the cast it expands to, {@code ((A) x).name}. A printer of the language leaves
     * the cast out again. The value is the position of the member's name.
     */
    Object INTERSECTION_MEMBER = new Object();

    /**
     * Returns the single {@link Source} associated with {@code object}, or {@code null} if absent.
     * Use when at most one position is expected for the given key.
     */
    Source detail(Object object);

    /**
     * Returns all {@link Source} positions associated with {@code object}.
     * Use for list-valued keys (comma positions, etc.) and when the same {@link TypeInfo} may
     * appear multiple times.
     */
    @NotNull
    List<Source> details(Object object);

    /**
     * Calls {@code consumer} once per recorded position, with its key: a list-valued key once per element of the
     * list. For instruments that audit what a front-end recorded without knowing its keys in advance; a consumer
     * that knows the key should use {@link #detail(Object)} or {@link #details(Object)}.
     */
    void forEach(@NotNull BiConsumer<Object, Source> consumer);

    /**
     * The positions at which this element's text names {@code target}, as recorded with
     * {@link Builder#putReference(Info, Source)}; empty when none were.
     * <p>
     * Forward and local, like every other entry: an element records where its own text names a declaration. It does
     * not answer "who names {@code target}" -- that is the dependency graph's question, which reads these entries
     * as edges (ComputeCallGraph).
     */
    @NotNull
    List<Source> references(Info target);

    /** Calls {@code consumer} once per recorded reference position, with the declaration it names. */
    void forEachReference(@NotNull BiConsumer<Info, Source> consumer);

    /**
     * The positions at which this element's text names the local variable {@code variable}, as recorded with
     * {@link Builder#putLocalReference(LocalVariable, Source)}; empty when none were. A local variable is not an
     * {@link Info}, so these are kept apart from {@link #references(Info)}, which the dependency graph reads as edges.
     * Recorded on the member whose text holds them, like every reference.
     */
    @NotNull
    default List<Source> localReferences(LocalVariable variable) {
        return List.of();
    }

    /** Calls {@code consumer} once per recorded local-variable reference position, with the variable it names. */
    default void forEachLocalReference(@NotNull BiConsumer<LocalVariable, Source> consumer) {
    }

    /**
     * Returns a new {@code DetailedSources} combining the entries of this and {@code other}.
     */
    DetailedSources merge(DetailedSources other);

    /**
     * A copy keyed by the rewired objects: an {@code Info} through the map, a type, type parameter, variable or other
     * element through {@link io.codelaser.maddi.cst.api.info.InfoMapView#rewired}, so that the key is the very
     * instance the rewired element holds. Names, markers and positions are kept. A key the map cannot place is dropped
     * rather than kept: kept, it would answer no lookup and hold on to the previous generation.
     */
    DetailedSources rewire(InfoMapView infoMap);

    /**
     * Returns the object associated with {@code object} via a put-with-association call,
     * e.g. the array-stripped version of a parameterised type. Returns {@code null} if none.
     */
    Object associatedObject(Object object);

    /**
     * Returns a copy with the sources for {@code o} replaced by {@code sources}.
     */
    DetailedSources withSources(Object o, List<Source> sources);

    interface Builder {

        Builder addAll(DetailedSources detailedSources);

        Builder copy();

        Object getAssociated(Object pt);

        Builder put(Object object, Source source);

        default void putIfNotNull(Object object, Source source) {
            if (source != null) put(object, source);
        }

        default void putListIfNotNull(Object object, List<Source> list) {
            if (list != null) putList(object, list);
        }

        Builder putList(Object object, List<Source> sourceList);

        /**
         * Records that this element's text names {@code target} at {@code identifier}, the exact range of the name.
         * For a front-end whose CST does not represent every reference as an element of its own (Kotlin's desugared
         * CST), so that an editor can still find each place a declaration is spelled. Kept apart from
         * {@link #put(Object, Source)}: an Info-keyed detail is not necessarily a reference.
         */
        Builder putReference(Info target, Source identifier);

        /**
         * Records that this element's text names the local variable {@code variable} at {@code identifier}, the exact
         * range of the name. Kotlin's desugared CST does not keep a faithful element for every use of a local, so its
         * front end records them here, as it records the uses of declarations with {@link #putReference}.
         */
        Builder putLocalReference(LocalVariable variable, Source identifier);

        DetailedSources build();

        /**
         * Records the mapping from an array-typed {@link io.codelaser.maddi.cst.api.type.ParameterizedType} to its non-array counterpart.
         */
        Builder putWithArrayToWithoutArray(ParameterizedType withArray, ParameterizedType withoutArray);

        record TypeInfoSource(TypeInfo typeInfo, Source source) {
        }

        /**
         * Records qualification information: for {@code typeInfo}, which enclosing types were written out.
         */
        Builder putTypeQualification(TypeInfo typeInfo, List<TypeInfoSource> associatedList);
    }

    /**
     * Returns the explicitly written qualifier type for {@code typeInfo} (e.g. {@code Map}
     * when the source contains {@code Map.Entry}), {@code typeInfo} itself when it was written
     * without a qualifier, or {@code null} when it was written out in full and needs no import.
     * <p>
     * The qualifier is what the author wrote, which need not be the type that DECLARES {@code typeInfo}:
     * a nested type may be named through any type that inherits it, so {@code HashMap.Entry} is
     * {@code java.util.Map.Entry} qualified by {@code java.util.HashMap} — and it is {@code HashMap} that
     * an import computer must import for that text to compile.
     */
    TypeInfo qualifier(TypeInfo typeInfo);
}
