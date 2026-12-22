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

package io.codelaser.maddi.cst.impl.analysis;

import io.codelaser.maddi.cst.api.analysis.Property;
import io.codelaser.maddi.cst.api.analysis.Property.AnalysisTier;
import io.codelaser.maddi.cst.api.analysis.Value;

public class PropertyImpl implements Property {
    // type
    public static final Property IMMUTABLE_TYPE = new PropertyImpl("immutableType",
            ValueImpl.ImmutableImpl.MUTABLE);
    public static final Property CONTAINER_TYPE = new PropertyImpl("containerType");
    public static final Property INDEPENDENT_TYPE = new PropertyImpl("independentType",
            ValueImpl.IndependentImpl.DEPENDENT);
    /**
     * Nothing is added to or removed from an instance of this type through any reference to it: rule 0 (no
     * assignable field, no setter) and the structural reading of rule 1 (every field structurally unmodified, every
     * abstract method structurally non-modifying) of road-to-immutability §050, read before the independence cap
     * that stops an unmodifiable view at FINAL_FIELDS. Computed beside {@link #IMMUTABLE_TYPE}, never derived from
     * it: a FINAL_FIELDS verdict does not say whether rule 1 failed or only independence did. Says nothing about the
     * hidden content (a list's elements may change) nor about {@link #CONTAINER_TYPE}. Implied by IMMUTABLE_HC.
     * Absent while undecided. The Java-to-Kotlin printer reads it for a read-only collection type
     * (CodeLaser/maddi-mod#52).
     */
    public static final Property UNMODIFIABLE_TYPE = new PropertyImpl("unmodifiableType");
    public static final Property IMMUTABLE_TYPE_INDEPENDENT_OF_TYPE_PARAMETERS
            = new PropertyImpl("immutableTypeDeterminedByParameters");
    public static final Property FINAL_TYPE = new PropertyImpl("finalType");
    /**
     * The type is a utility class: nobody instantiates it, it is immutable, and it only offers static methods
     * (road to immutability §120). A contract ({@code @UtilityClass}), or computed after the main analysis
     * (CodeLaser/maddi-mod#78). Implies @Immutable and @Independent, which the decorator then leaves out.
     */
    public static final Property UTILITY_CLASS = new PropertyImpl("utilityClass");
    /**
     * The type is a singleton: exactly one instance exists, created by the type itself, and the instance carries
     * state or is used as a value. A contract ({@code @Singleton}), or computed after the main analysis
     * (CodeLaser/maddi-mod#78). Says nothing about immutability.
     */
    public static final Property SINGLETON = new PropertyImpl("singleton");
    /**
     * The type is an extension class of a type {@code E}, the single element of the set: a {@link #UTILITY_CLASS}
     * whose non-private static methods take a {@code @NotNull E} as their first parameter, or return one when they
     * have no parameters (road to immutability §120, the {@code @ExtensionClass} Javadoc). A contract
     * ({@code @ExtensionClass(of=E.class)}), or computed after the main analysis (CodeLaser/maddi-mod#78). Empty
     * when the type is not one. Implies {@link #UTILITY_CLASS}.
     */
    public static final Property EXTENSION_CLASS = new PropertyImpl("extensionClass",
            ValueImpl.SetOfTypeInfoImpl.EMPTY);
    /**
     * Eventual immutability (road to immutability §060): the {@code after="…"} of {@code @Immutable},
     * {@code @ImmutableContainer}, {@code @FinalFields}. Deliberately kept out of {@link #IMMUTABLE_TYPE}, which
     * is combined with min/max all over the analyzer; an eventual value in that lattice would silently move
     * independence and guard decisions. This property records the promise, the lattice keeps recording what holds
     * unconditionally.
     */
    public static final Property EVENTUALLY_IMMUTABLE_TYPE = new PropertyImpl("eventuallyImmutableType",
            ValueImpl.EventuallyImmutableImpl.NOT_EVENTUAL);

    // method
    public static final Property NON_MODIFYING_METHOD = new PropertyImpl("nonModifyingMethod");
    /**
     * The structural (shallow) twin of {@link #NON_MODIFYING_METHOD}: the method does not modify the receiver
     * object itself, nor the objects that are its accessible content (its fields, recursively), but it may modify
     * the objects in its hidden content: the elements of a collection, the values stored under a type parameter.
     * {@code for (Item i : this) i.touch()} is structurally non-modifying; {@code add(i)} is not. Implied by
     * {@code NON_MODIFYING_METHOD}, so a reader falls back to it when this twin is absent (a library contract, a
     * bodiless method): {@code MethodInfo.isStructurallyNonModifying()}. Written by the link computer, the
     * abstract-method fold and the reachability cutover, never by a contract. The Java-to-Kotlin printer reads it
     * to choose a read-only collection type (CodeLaser/maddi-mod#25); immutability and independence keep the deep one.
     */
    public static final Property STRUCTURALLY_NON_MODIFYING_METHOD = new PropertyImpl("structurallyNonModifyingMethod");
    /**
     * The method's result is an object nothing is added to or removed from through this reference: an unmodifiable
     * view ({@code Collections.unmodifiableList(x)}: whoever holds {@code x} can still change what the view shows),
     * an instance of an {@link #UNMODIFIABLE_TYPE}, or a value that is at least immutable-HC. A contract
     * ({@code @UnmodifiableView}) on a bodiless method, computed from the returned values otherwise. Kept apart from
     * {@link #IMMUTABLE_METHOD}, which immutability and independence read and which a view must not claim: the
     * view's type fails independence, and a defensive copy it is not. Absent while undecided
     * (CodeLaser/maddi-mod#52).
     */
    public static final Property UNMODIFIABLE_VIEW_METHOD = new PropertyImpl("unmodifiableViewMethod");
    /** the method has a STATIC SIDE EFFECT: it modifies static/global state belonging to a type other than its
     * own primary type and its parent types (a modifying call on, or assignment to, another type's static field,
     * directly or through any callee: {@link #STATIC_STATE_MODIFIED_METHOD}). Informational — it
     * does not by itself cap the type's immutability (immutability inspects only the type's own fields) — but it
     * is the "global-escape" arm of the confinement guard: a modification reached through an {@code
     * @IgnoreModifications} field that is a static side effect leaves the ignored stratum. See
     * road-to-immutability section 050 ("Static side effects") and section 050 "confinement guard". */
    public static final Property STATIC_SIDE_EFFECTS_METHOD = new PropertyImpl("staticSideEffectsMethod");
    /**
     * The types whose static state the method modifies, directly or through the methods and constructors it calls:
     * the owner of each static field it assigns or makes a modifying call on, its own type's included. A callee
     * contracted {@code @StaticSideEffects} adds {@code java.lang.Object}, standing for global state the contract
     * does not name. {@link #STATIC_SIDE_EFFECTS_METHOD} is derived from it: a type other than the method's own
     * primary type and its parent types (CodeLaser/maddi-mod#65). A printer to a language that guards mutable
     * static state (Rust's {@code static mut}) reads a non-empty set.
     */
    public static final Property STATIC_STATE_MODIFIED_METHOD = new PropertyImpl("staticStateModifiedMethod",
            ValueImpl.SetOfTypeInfoImpl.EMPTY);
    /**
     * The kinds of effect outside the heap the method has, directly or through the methods and constructors it calls
     * ({@code io.codelaser.maddi.annotation.rare.ExternalEffects}: fileSystem, process, network, classInit).
     * Contracted on library methods, computed for source methods; empty when none. Modification is about the heap:
     * {@code File.delete()} is non-modifying and has {@code fileSystem}, so a call of it is not removable when its
     * result is unused (CodeLaser/deduplication#13).
     */
    public static final Property EXTERNAL_EFFECTS_METHOD = new PropertyImpl("externalEffectsMethod",
            ValueImpl.SetOfStringsImpl.EMPTY_SET);
    /**
     * Why {@link #EXTERNAL_EFFECTS_METHOD} is not empty: the first statement that brings in an effect, followed into
     * the callees down to the contracted method, whose step names the kind. Written only when a run asks for culprits
     * (the IDE daemon does); absent otherwise.
     */
    public static final Property EXTERNAL_EFFECTS_CULPRIT_METHOD = new PropertyImpl(
            "externalEffectsCulpritMethod", ValueImpl.CulpritImpl.EMPTY);
    /**
     * Why {@link #STATIC_SIDE_EFFECTS_METHOD} is true: the first statement modifying another type's static state,
     * followed into the callees. Written only when a run asks for culprits (the IDE daemon does); absent otherwise.
     */
    public static final Property STATIC_SIDE_EFFECTS_CULPRIT_METHOD = new PropertyImpl(
            "staticSideEffectsCulpritMethod", ValueImpl.CulpritImpl.EMPTY);
    /**
     * Why a method, parameter or field is modified ({@code NON_MODIFYING_METHOD}, {@code UNMODIFIED_PARAMETER},
     * {@code UNMODIFIED_FIELD} FALSE): the reachability pass's chain from the element back to the modification
     * itself, at the statements that carry it. Written only when a run asks for culprits, and only under that pass;
     * absent otherwise.
     */
    public static final Property MODIFIED_CULPRIT = new PropertyImpl("modifiedCulprit", ValueImpl.CulpritImpl.EMPTY);
    /**
     * Why a method or parameter is dependent ({@code INDEPENDENT_METHOD}, {@code INDEPENDENT_PARAMETER} DEPENDENT): the
     * statement that links the return value or the parameter to a mutable field of the instance, then that field.
     * On a type ({@code INDEPENDENT_TYPE} DEPENDENT): the statement that exposes one of its fields, then the field.
     * Written only when a run asks for culprits; absent otherwise.
     */
    public static final Property DEPENDENT_CULPRIT = new PropertyImpl("dependentCulprit", ValueImpl.CulpritImpl.EMPTY);
    /**
     * Why a field, parameter or method return is nullable (NULLABILITY_* NULLABLE at the top level): the nullability
     * pass's chain from the element back to the null itself, at the statements that carry it, the seed's origin last.
     * Written only when a run asks for culprits; absent otherwise.
     */
    public static final Property NULLABLE_CULPRIT = new PropertyImpl("nullableCulprit", ValueImpl.CulpritImpl.EMPTY);
    /**
     * Why a type is not {@code @Immutable} ({@code IMMUTABLE_TYPE} below IMMUTABLE, not eventual): the first rule it
     * fails, at the member that fails it, followed by that member's own culprit where it has one (a modified field's
     * {@link #MODIFIED_CULPRIT}, a dependent method's {@link #DEPENDENT_CULPRIT}). Written after the fixpoint, only
     * when a run asks for culprits; absent otherwise.
     */
    public static final Property IMMUTABLE_CULPRIT = new PropertyImpl("immutableCulprit", ValueImpl.CulpritImpl.EMPTY);
    /**
     * Why a type is not {@code @Container} ({@code CONTAINER_TYPE} FALSE): one step per parameter of a non-private
     * constructor or method that is modified, at the statement that modifies it where there is one. Written after the
     * fixpoint, only when a run asks for culprits; absent otherwise.
     */
    public static final Property CONTAINER_CULPRIT = new PropertyImpl("containerCulprit", ValueImpl.CulpritImpl.EMPTY);
    /**
     * Why a method is not {@code @Fresh}, a parameter not {@code @Borrowed}, a field not {@code @Owned}
     * (road-to-immutability §055): one step at the element, the first rule of the ownership pass it fails ("callee
     * X is not fresh", "kept: ..."). Written by the ownership pass, only when a run asks for culprits; absent
     * otherwise, and absent on a positive verdict.
     */
    public static final Property OWNERSHIP_CULPRIT = new PropertyImpl("ownershipCulprit", ValueImpl.CulpritImpl.EMPTY);
    /** the source-level analysis of this method was abandoned (cycle protection, work ceiling, fault
     * isolation) and its values come from the SHALLOW summary. Consumers that rely on per-call data
     * (e.g. VARIABLES_LINKED_TO_OBJECT for extract-interface) must treat such methods pessimistically. */
    public static final Property DEGRADED_ANALYSIS_METHOD = new PropertyImpl("degradedAnalysisMethod");
    /**
     * The method is on a cycle of the call graph. Set by {@code io.codelaser.maddi.callgraph.ComputeCallGraph};
     * declared here (it used to be declared there) so that a module that reads it -- the link analysis, the
     * refactor engine's dataflow metric -- need not depend on the module that computes it.
     */
    // INTRINSIC, as Property.analysisTier documents: prep's call graph writes it (ComputeCallGraph), on every run. As
    // CROSS_TYPE_DERIVED a seeded analysis cleared it (ClearDerived) and nothing wrote it again.
    public static final Property RECURSIVE_METHOD = new PropertyImpl("recursiveMethod", ValueImpl.BoolImpl.FALSE,
            AnalysisTier.INTRINSIC);
    // ⚠ NOT carried on a rewire, although prep's getter pass writes it: it is analyzer output too (TypeModIndy), and
    // the early-cutoff carry copies analyzer output onto a rewired type -- carried both ways, the second write threw
    public static final Property FLUENT_METHOD = new PropertyImpl("fluentMethod");
    public static final Property IDENTITY_METHOD = new PropertyImpl("identityMethod");
    /**
     * {@code @Fresh}: every object the method returns was created during the call (or is {@code null}), and nothing
     * outside the call holds it when the method returns. A call through the method may dispatch to an override, so
     * the verdict holds for every implementation. Written by the ownership pass (maddi-mod
     * {@code OwnershipPass}, docs/roadmap/ownership.md), only when it runs; absent means not computed.
     */
    public static final Property FRESH_METHOD = new PropertyImpl("freshMethod");
    /**
     * The nullability of the return value, and of each type argument (maddi-mod docs/design/nullability.md B2):
     * from a null annotation (a contract: maddi's {@code @NotNull}/{@code @Nullable}, Lombok's {@code @NonNull}),
     * a shallow default (primitive, fluent, inherited from an overridden method), or the nullability pass.
     * {@link io.codelaser.maddi.cst.api.type.NullableState#UNSPECIFIED} (the default) means nobody said.
     */
    public static final Property NULLABILITY_METHOD = new PropertyImpl("nullabilityMethod",
            ValueImpl.NullabilityImpl.UNSPECIFIED);
    /**
     * A nullable return that is null only when one of these arguments is, by parameter position as strings
     * ({@code "0"}): maddi's {@code @Nullable(onlyIfNull = 0)} in the hints, or the nullability pass for a method whose
     * return gets null only from its parameters (maddi-mod#48 A1). Empty (the default): no such condition.
     */
    public static final Property NULLABLE_ONLY_IF_NULL = new PropertyImpl("nullableOnlyIfNull",
            ValueImpl.SetOfStringsImpl.EMPTY_SET);
    public static final Property IGNORE_MODIFICATION_METHOD = new PropertyImpl("ignoreModMethod");
    public static final Property POST_CONDITIONS_METHOD = new PropertyImpl("postConditionsMethod",
            ValueImpl.PostConditionsImpl.EMPTY);
    public static final Property PRECONDITION_METHOD = new PropertyImpl("preconditionMethod",
            ValueImpl.PreconditionImpl.EMPTY);
    public static final Property INDICES_OF_ESCAPE_METHOD = new PropertyImpl("indicesOfEscapesNotInPrePostCondition",
            ValueImpl.IndicesOfEscapesImpl.EMPTY);
    public static final Property METHOD_ALLOWS_INTERRUPTS = new PropertyImpl("methodAllowsInterrupts");
    public static final Property OWN_FIELDS_READ_MODIFIED_IN_METHOD = new PropertyImpl("areOwnFieldsReadModified",
            ValueImpl.FieldBooleanMapImpl.EMPTY);
    public static final Property INDEPENDENT_METHOD = new PropertyImpl("independentMethod",
            ValueImpl.IndependentImpl.DEPENDENT);
    public static final Property FINALIZER_METHOD = new PropertyImpl("finalizerMethod");
    /** {@code @Mark}, {@code @Only}, {@code @TestMark} on a method: see {@link #EVENTUALLY_IMMUTABLE_TYPE}. */
    public static final Property EVENTUAL_METHOD = new PropertyImpl("eventualMethod",
            ValueImpl.EventualImpl.NOT_EVENTUAL);
    /**
     * The mark label(s) of {@code @NotModified(after="…")} on a method: the method modifies before the mark
     * (typically a lazy-loading getter that effects the transition) and is non-modifying after it. The
     * method-level twin of {@link #EVENTUALLY_FINAL_FIELD}. {@link #NON_MODIFYING_METHOD} keeps recording the
     * unconditional verdict, which for such a method is {@code false} (it does modify, before the mark).
     */
    public static final Property EVENTUALLY_NON_MODIFYING_METHOD = new PropertyImpl("eventuallyNonModifyingMethod",
            ValueImpl.SetOfStringsImpl.EMPTY_SET);
    // dynamic return type
    public static final Property IMMUTABLE_METHOD = new PropertyImpl("immutableMethod"
            , ValueImpl.ImmutableImpl.MUTABLE);
    public static final Property CONTAINER_METHOD = new PropertyImpl("containerMethod");

    // commutation on methods
    public static final Property PARALLEL_PARAMETER_GROUPS = new PropertyImpl("parallelParameterGroups",
            ValueImpl.ParameterParSeqImpl.EMPTY);
    public static final Property COMMUTABLE_METHODS = new PropertyImpl("commutableMethods",
            ValueImpl.CommutableDataImpl.NONE);
    // carryOnRewire: GET_SET_FIELD is parse-time (record synthetics, KotlinScan via FactoryImpl.setGetSetField).
    // A REWIRE'd type is never re-parsed, so if not carried it is lost and prep does not re-derive it; carry it,
    // GetSetValueImpl.rewire re-points the field through the infoMap. See docs/design/analysis-rewiring.md / docs/design/rewiring.md.
    public static final Property GET_SET_FIELD = new PropertyImpl("getSetField",
            ValueImpl.GetSetValueImpl.EMPTY, true);
    public static final Property GET_SET_EQUIVALENT = new PropertyImpl("getSetEquivalent",
            ValueImpl.GetSetEquivalentImpl.EMPTY);
    // INTRINSIC: prep writes it (MethodAnalyzer.registerImplementation) and repeats it on every run, for kept and
    // carried types too; the analyzer only reads it. Classed cross-type-derived, the clear-before-recompute of a seeded
    // analysis removed it from a kept abstract method the worklist pulled in, and nothing wrote it back.
    public static final Property IMPLEMENTATIONS = new PropertyImpl("implementations",
            ValueImpl.SetOfMethodInfoImpl.EMPTY, AnalysisTier.INTRINSIC);
    /** the analyzed-source implementations of an EXTERNAL abstract method (Comparable.compareTo,
     *  Object.equals): the dispatch closure the eventual analyzer consults when a jar contract claims
     *  non-modifying but the codebase's own overrides honestly modify pre-mark. Kept apart from
     *  {@link #IMPLEMENTATIONS} so the abstract batches never write onto jar methods. */
    public static final Property EXTERNAL_IMPLEMENTATIONS = new PropertyImpl("externalImplementations",
            ValueImpl.SetOfMethodInfoImpl.EMPTY, AnalysisTier.INTRINSIC); // as IMPLEMENTATIONS
    /** CodeLaser/maddi-mod#282: the methods that method references implementing this source single abstract method
     *  point to ({@code X::m}, {@code expr::m}, {@code T::m}, {@code T::new}). Not among {@link #IMPLEMENTATIONS}: the
     *  target's type does not implement the interface, and its parameters align by position only for some kinds. */
    public static final Property METHOD_REFERENCE_IMPLEMENTATIONS = new PropertyImpl("methodReferenceImplementations",
            ValueImpl.SetOfMethodInfoImpl.EMPTY, AnalysisTier.INTRINSIC); // as IMPLEMENTATIONS

    // parameter
    public static final Property UNMODIFIED_PARAMETER = new PropertyImpl("unmodifiedParameter");
    /**
     * {@code @Borrowed}: nothing that outlives the call holds the argument's object afterwards; the method may read and
     * modify it, and keep its contents ({@code list.addAll(p)} borrows {@code p}). Unlike independence, sharing an
     * immutable object counts: a stored {@code String} is not borrowed. A call through the method may dispatch to an
     * override, so the verdict holds for every implementation. Written by the ownership pass (maddi-mod
     * {@code OwnershipPass}, docs/roadmap/ownership.md), only when it runs; absent means not computed.
     */
    public static final Property BORROWED_PARAMETER = new PropertyImpl("borrowedParameter");
    /**
     * The owned field a parameter is handed over into: every caller hands its argument over and the method keeps it
     * only in that field, so the parameter is no dependence (the ownership round's feed, maddi-mod
     * {@code OwnershipFeed}, docs/roadmap/ownership.md "Fed into the fixpoint"). Written once the analysis is done, and
     * read back by an incremental run, which starts its feed from it. Empty: not handed over, or not computed.
     */
    public static final Property HANDED_OVER_PARAMETER = new PropertyImpl("handedOverParameter",
            ValueImpl.AssignedToFieldImpl.EMPTY);
    /**
     * The structural twin of {@link #UNMODIFIED_PARAMETER}, see {@link #STRUCTURALLY_NON_MODIFYING_METHOD}: the
     * argument's object is not modified by the method, its elements may be. {@code Collection<Query> queries}, read
     * with {@code queries.iterator().next()} and handed element by element to a method that modifies them, is
     * structurally unmodified; the parameter of {@code Collections.sort} is not. Kotlin's {@code List}, {@code Map}
     * and {@code Collection} are exactly this: read-only views whose elements are what they are.
     */
    public static final Property STRUCTURALLY_UNMODIFIED_PARAMETER = new PropertyImpl("structurallyUnmodifiedParameter");
    /**
     * The mark label(s) of {@code @NotModified(after="…")} on a parameter: the method modifies the argument's
     * object graph only through chains the eventual machinery excuses -- once every label (field names in the
     * parameter type's label space) has been committed on the argument, a call leaves the argument unmodified.
     * The parameter twin of {@link #EVENTUALLY_NON_MODIFYING_METHOD}. {@link #UNMODIFIED_PARAMETER} keeps
     * recording the unconditional verdict, which for such a parameter is {@code false} (it is modified, before
     * the marks).
     */
    public static final Property EVENTUALLY_UNMODIFIED_PARAMETER = new PropertyImpl("eventuallyUnmodifiedParameter",
            ValueImpl.SetOfStringsImpl.EMPTY_SET);
    /**
     * A parameter that is modified ONLY because this method hands it to one of its own functional parameters
     * ({@code ofAll.apply(value)} in vavr's {@code ValueModule.toTraversable}): one entry
     * {@code "<functional parameter index>:<SAM argument index>"} per such application. Empty when the parameter is
     * not modified, or is also modified some other way. A call site passing a function that leaves that argument
     * alone does not mark its own argument modified (TestModificationThroughPassedFunction). The parameter's own
     * UNMODIFIED_PARAMETER stays FALSE: for SOME function it is modified.
     */
    public static final Property MODIFIED_THROUGH_PASSED_FUNCTION = new PropertyImpl("modifiedThroughPassedFunction",
            ValueImpl.SetOfStringsImpl.EMPTY_SET);
    public static final Property IGNORE_MODIFICATIONS_PARAMETER = new PropertyImpl("ignoreModsParameter");
    public static final Property PARAMETER_ASSIGNED_TO_FIELD = new PropertyImpl("parameterAssignedToField",
            ValueImpl.AssignedToFieldImpl.EMPTY);
    /** See {@link #NULLABILITY_METHOD}. */
    public static final Property NULLABILITY_PARAMETER = new PropertyImpl("nullabilityParameter",
            ValueImpl.NullabilityImpl.UNSPECIFIED);
    public static final Property IMMUTABLE_PARAMETER = new PropertyImpl("immutableParameter"
            , ValueImpl.ImmutableImpl.MUTABLE);
    public static final Property CONTAINER_PARAMETER = new PropertyImpl("containerParameter");
    /** {@code @Mark} travelling to a parameter, when a marked method is called on it (road to immutability §060). */
    public static final Property EVENTUAL_PARAMETER = new PropertyImpl("eventualParameter",
            ValueImpl.EventualImpl.NOT_EVENTUAL);
    public static final Property INDEPENDENT_PARAMETER = new PropertyImpl("independentParameter",
            ValueImpl.IndependentImpl.DEPENDENT);
    public static final Property DOWNCAST_PARAMETER = new PropertyImpl("downcastParameter",
            ValueImpl.VariableToTypeInfoSetImpl.EMPTY);

    // field
    // INTRINSIC: prepwork's ComputePartOfConstructionFinalField re-derives this from the type's own body every run.
    public static final Property FINAL_FIELD = new PropertyImpl("finalField", ValueImpl.BoolImpl.FALSE,
            AnalysisTier.INTRINSIC);
    /** See {@link #NULLABILITY_METHOD}. */
    public static final Property NULLABILITY_FIELD = new PropertyImpl("nullabilityField",
            ValueImpl.NullabilityImpl.UNSPECIFIED);
    /**
     * The mark label(s) of {@code @Final(after="…")} / {@code @NotModified(after="…")}: the field is not final
     * (resp. is modified) before the mark, and is final (resp. unmodified) after it. {@link #FINAL_FIELD} keeps
     * recording plain, unconditional finality.
     */
    public static final Property EVENTUALLY_FINAL_FIELD = new PropertyImpl("eventuallyFinalField",
            ValueImpl.SetOfStringsImpl.EMPTY_SET);
    public static final Property IGNORE_MODIFICATIONS_FIELD = new PropertyImpl("ignoreModificationsField");
    public static final Property UNMODIFIED_FIELD = new PropertyImpl("unmodifiedField");
    /** The structural twin of {@link #UNMODIFIED_FIELD}, see {@link #STRUCTURALLY_NON_MODIFYING_METHOD}. */
    public static final Property STRUCTURALLY_UNMODIFIED_FIELD = new PropertyImpl("structurallyUnmodifiedField");
    public static final Property IMMUTABLE_FIELD = new PropertyImpl("immutableField"
            , ValueImpl.ImmutableImpl.MUTABLE);
    public static final Property CONTAINER_FIELD = new PropertyImpl("containerField");
    /**
     * {@code @Owned}: the object the field holds can only be reached through the object holding the field, so it dies
     * with it. Every value assigned to the field is created for it (or null), nothing outside the owner holds it, and
     * the field is private. Written by the ownership pass (maddi-mod {@code OwnershipPass},
     * docs/roadmap/ownership.md), only when it runs; absent means not computed. See {@link #SHARED_IMMUTABLE_FIELD}.
     */
    public static final Property OWNED_FIELD = new PropertyImpl("ownedField");
    /**
     * Not {@link #OWNED_FIELD} only because its object, which is immutable, is also held elsewhere: several holders,
     * nobody modifies it, and no cycle is possible (Rust's {@code Rc}). Written by the ownership pass, only when it
     * runs.
     */
    public static final Property SHARED_IMMUTABLE_FIELD = new PropertyImpl("sharedImmutableField");
    /**
     * The elements of an {@link #OWNED_FIELD} collection or map are owned too: each element's object is reachable only
     * through the collection, so only through the object holding the field. Every element arrives created for it (or
     * handed over by every caller), and none leaves: not returned, not shared with another collection, not kept by a
     * callee. Immutable elements (a map's {@code String} keys) are not judged. Written by the ownership pass (maddi-mod
     * {@code OwnershipPass}, docs/roadmap/ownership.md), only when it runs; absent means not computed.
     */
    public static final Property OWNED_ELEMENTS_FIELD = new PropertyImpl("ownedElementsField");
    public static final Property INDEPENDENT_FIELD = new PropertyImpl("independentField",
            ValueImpl.IndependentImpl.DEPENDENT);
    //public static final Property DOWNCAST_FIELD = new PropertyImpl("downcastField", ValueImpl.SetOfTypeInfoImpl.EMPTY);

    // statement
    // INTRINSIC: prepwork's ComputeAlwaysEscapes re-derives this per statement every run.
    public static final Property ALWAYS_ESCAPES = new PropertyImpl("statementAlwaysEscapes",
            ValueImpl.BoolImpl.FALSE, AnalysisTier.INTRINSIC, true);

    // any element
    public static final Property DEFAULTS_ANALYZER = new PropertyImpl("defaultsAnalyzer");
    public static final Property ANNOTATED_API = new PropertyImpl("annotatedApi");
    /**
     * The keys of the properties whose value on this (library) method or parameter is the shallow analyzer's
     * assumption, not a statement: no annotation on it nor on what it overrides, for example a method that is
     * modifying only because nothing says it is not. Written by the defaults analyzer and kept in the compiled
     * hints, so that a why can say "assumed" and a test can list what the hints leave open.
     */
    public static final Property ASSUMED_DEFAULTS = new PropertyImpl("assumedDefaults",
            ValueImpl.SetOfStringsImpl.EMPTY_SET);
    public static final Property ANALYZER_ERROR = new PropertyImpl("analyzerError", ValueImpl.MessageImpl.EMPTY);

    // type parameter
    public static final Property INDEPENDENT_TYPE_PARAMETER = new PropertyImpl("independentTypeParameter",
            ValueImpl.IndependentImpl.DEPENDENT);

    // instanceof
    // INTRINSIC: prepwork's MethodAnalyzer re-derives the instanceof-pattern scope from the method body every run.
    public static final Property INSTANCEOF_SCOPE = new PropertyImpl("instanceOfScope", ValueImpl.ScopeImpl.EMPTY,
            AnalysisTier.INTRINSIC, true);

    private final String key;
    private final Value defaultValue;
    private final boolean carryOnRewire;
    private final AnalysisTier analysisTier;

    public PropertyImpl(String key) {
        this(key, ValueImpl.BoolImpl.FALSE);
    }

    public PropertyImpl(String key, Value defaultValue) {
        this(key, defaultValue, false);
    }

    public PropertyImpl(String key, Value defaultValue, boolean carryOnRewire) {
        this(key, defaultValue, carryOnRewire,
                carryOnRewire ? AnalysisTier.PARSE_TIME : AnalysisTier.CROSS_TYPE_DERIVED);
    }

    /** Explicit tier — used by the intrinsic (prepwork-recomputed) properties. */
    public PropertyImpl(String key, Value defaultValue, AnalysisTier analysisTier) {
        this(key, defaultValue, false, analysisTier);
    }

    /**
     * Explicit tier and carry: an {@code INTRINSIC} property that a rewired type keeps (its value computed from the
     * type's own body, which a rewire did not change), so that prep can skip the type as it skips a kept one.
     */
    public PropertyImpl(String key, Value defaultValue, AnalysisTier analysisTier, boolean carryOnRewire) {
        this(key, defaultValue, carryOnRewire, analysisTier);
    }

    private PropertyImpl(String key, Value defaultValue, boolean carryOnRewire, AnalysisTier analysisTier) {
        this.key = key;
        this.defaultValue = defaultValue;
        this.carryOnRewire = carryOnRewire;
        this.analysisTier = analysisTier;
    }

    @Override
    public boolean carryOnRewire() {
        return carryOnRewire;
    }

    @Override
    public AnalysisTier analysisTier() {
        return analysisTier;
    }

    @Override
    public Value defaultValue() {
        return defaultValue;
    }

    @Override
    public String key() {
        return key;
    }

    @Override
    public Class<? extends Value> classOfValue() {
        return defaultValue.getClass();
    }

    @Override
    public String toString() {
        return key;
    }
}
