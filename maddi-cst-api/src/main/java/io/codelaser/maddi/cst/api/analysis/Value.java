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

package io.codelaser.maddi.cst.api.analysis;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.info.*;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.type.NullableState;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.util.ParSeq;
import io.codelaser.maddi.cst.api.variable.Variable;

public interface Value extends Comparable<Value> {
    Codec.EncodedValue encode(Codec codec, Codec.Context context);

    @Override
    default int compareTo(Value o) {
        throw new UnsupportedOperationException();
    }

    boolean isDefault();

    default boolean lt(Value other) {
        return compareTo(other) < 0;
    }

    default Value min(Value v) {
        return v == null || compareTo(v) <= 0 ? this : v;
    }

    /**
     * Produce the equivalent of this value in the rewired world: every {@link io.codelaser.maddi.cst.api.info.Info}
     * and {@link Variable} reference must be mapped through {@code infoMap}, which returns its argument unchanged for
     * anything that was not rewired.
     * <p>
     * The default throws rather than returning {@code this}. A value that holds Info or Variable references and
     * silently returns {@code this} smuggles objects of the previous generation into the new CST, where they are
     * indistinguishable from the real ones -- {@code Info} equality is structural (fqn + source set), so nothing
     * downstream will notice. That bug class is expensive to find; failing here is not. So choose explicitly:
     * {@code return this} when the value is plain (ints, strings), a real mapping when it is not, or throw when the
     * mapping has not been written yet.
     */
    default Value rewire(InfoMapView infoMap) {
        throw new UnsupportedOperationException("No rewire() on " + getClass());
    }

    default boolean overwriteAllowed(Value newValue) {
        return false;
    }

    /**
     * Whether {@code this} carries strictly more information than an {@link #equals(Object) equal} value
     * {@code other}. Some values are deliberately equal on a KEY while differing in content (method links
     * equal on their primary variables) — for those, a first-arrival write freezes whichever content
     * happened to arrive first, and any consumer reading during the frozen window sees arrival-order
     * dependent state (the composed-dogfood 24↔10 bistability: an all-empty {@code methodLinks} on
     * {@code Statement.translate} froze ahead of the rich derivation in half the runs). A retention
     * policy that lets a strictly richer equal value replace a poorer one makes the outcome a function
     * of the value SET, not the arrival order. Default: false (plain values are never "richer" than an
     * equal value).
     */
    default boolean strictlyRicherThan(Value other) {
        return false;
    }

    /**
     * Content equality for values whose {@link #equals} is deliberately key-only (see
     * {@link #strictlyRicherThan}): true when the two values are equal AND carry the same content, so
     * that a re-derivation which is authoritative for the element (an analysis-order recomputation)
     * can tell "nothing changed" from "same key, different content". Default: {@code equals}.
     */
    default boolean sameContent(Value other) {
        return equals(other);
    }

    interface Bool extends Value {
        boolean isTrue();

        boolean isFalse();

        boolean hasAValue();

        Bool or(Bool bool);
    }


    interface Message extends Value {
        String message();

        boolean isEmpty();
    }

    interface Immutable extends Value {
        boolean isAtLeastImmutableHC();

        boolean isFinalFields();

        boolean isImmutable();

        boolean isImmutableHC();

        boolean isMutable();

        Immutable max(Immutable other);

        Immutable min(Immutable other);

        Independent toCorrespondingIndependent();
    }


    interface Independent extends Value {

        boolean isAtLeastIndependentHc();

        boolean isDependent();

        boolean isIndependent();

        Independent min(Independent other);

        Independent max(Independent other);

        boolean isIndependentHc();

        Map<Integer, Integer> linkToParametersReturnValue();

        List<MethodInfo> dependentMethods();
    }

    /**
     * The inferred nullability of a declaration's type: the state of the value itself and, recursively, of each type
     * argument ({@code Map<String, String?>}). The declared type is not stored: it is the field's, parameter's or
     * return type, and {@link #applyTo} puts the states onto it. {@link NullableState#UNSPECIFIED} is "undecided".
     */
    interface Nullability extends Value {
        NullableState state();

        List<? extends Nullability> arguments();

        /** The declared type with these states; arguments beyond those stored stay as declared. */
        ParameterizedType applyTo(ParameterizedType declared);
    }

    /*
    the strings are arbitrary labels.
    at least two methods should have the same label, of the same kind (seq, par, multi).
     */
    interface CommutableData extends Value {
        // different from isDefault, which is a generic method to determine absence of annotation
        default boolean isBlankMultiParSeq() {
            return !isNone() && par().isBlank() && seq().isBlank() && multi().isBlank();
        }

        boolean isNone();

        default boolean isParallel() {
            return !isNone() && !par().isBlank() && seq().isBlank();
        }

        default boolean isSequential() {
            return !isNone() && par().isBlank() && !seq().isBlank();
        }

        String multi();

        String par();

        String seq();
    }

    // meant for the "GetSetField" property
    interface FieldValue extends Value {
        Variable createVariable(Runtime runtime, Expression object, Expression indexOrNull);

        boolean list();

        default int parameterIndexOfValue() {
            int i = parameterIndexOfIndex();
            return i < 0 ? 0 : 1 - i;
        }

        boolean setter();

        int parameterIndexOfIndex();

        default boolean hasIndex() {
            return parameterIndexOfIndex() >= 0;
        }

        FieldInfo field();
    }

    interface FieldBooleanMap extends Value {
        Map<FieldInfo, Boolean> map();
    }

    interface VariableBooleanMap extends Value {

        boolean isEmpty();

        Map<Variable, Boolean> map();
    }

    // meant for the "GetSetEquivalent" property
    interface GetSetEquivalent extends Value {
        Set<ParameterInfo> convertToGetSet();

        MethodInfo methodWithoutParameters();
    }

    // meant for parallel parameter groups
    interface ParameterParSeq extends Value {
        ParSeq<ParameterInfo> parSeq();
    }

    interface PostConditions extends Value {
        Map<String, Expression> byIndex();
    }

    interface Precondition extends Value {
        Expression expression();
    }

    /**
     * Eventual immutability at the level of a method or parameter: the {@code @Mark}, {@code @Only} and
     * {@code @TestMark} family (road to immutability, §060). One value type carries all three, because a method is
     * at most one of them and they share the mark label.
     * <p>
     * The label is the name, or comma-separated names, of the field(s) whose state transition the type is built
     * around. We keep <em>names</em> rather than {@link FieldInfo} objects: a mark is frequently inherited, and the
     * field is then not visible in the type carrying the annotation (e.g. {@code Freezable.frozen} seen from a
     * subclass). Names also make the value trivially rewireable and language-agnostic.
     */
    interface Eventual extends Value {
        /** the names of the fields carrying the state transition; empty when this element is not eventual */
        Set<String> fields();

        /** {@code @Mark}: this method effects the transition from 'before' to 'after' */
        boolean mark();

        /** {@code @Only(after=)} true, {@code @Only(before=)} false, null when this is not an {@code @Only} */
        Boolean after();

        /**
         * {@code @TestMark}: true when the method returns true in the 'after' state, false for the inverted
         * ({@code before=true}) sense; null when the method is not a test.
         */
        Boolean test();

        default boolean isEventual() {
            return !fields().isEmpty();
        }

        default boolean isMark() {
            return mark();
        }

        default boolean isOnly() {
            return isEventual() && !mark() && test() == null;
        }

        default boolean isTestMark() {
            return test() != null;
        }

        /** the {@code value=}/{@code before=}/{@code after=} string of the annotation */
        default String markLabel() {
            return fields().stream().sorted().collect(Collectors.joining(","));
        }

        /** two eventual values belong to the same state transition */
        default boolean consistentWith(Eventual other) {
            return fields().equals(other.fields());
        }
    }

    /**
     * Eventual immutability at the level of a type: the {@code after="…"} parameter of {@code @Immutable},
     * {@code @ImmutableContainer} and {@code @FinalFields}. The type is mutable until the mark, and reaches
     * {@link #immutableAfterMark()} once marked.
     * <p>
     * Deliberately separate from {@code IMMUTABLE_TYPE}: the immutability lattice is combined with min/max
     * throughout the analyzer, so an eventual value inside it would silently change independence and guard
     * decisions. This property carries the promise; the lattice keeps carrying what holds unconditionally.
     */
    interface EventuallyImmutable extends Value {
        /** the name(s) of the field(s) carrying the state transition; blank when the type is not eventual */
        String markLabel();

        /** the immutability level the type reaches once it has been marked */
        Immutable immutableAfterMark();

        default boolean isEventual() {
            return !markLabel().isBlank();
        }
    }

    // for parameters

    interface AssignedToField extends Value {
        Set<FieldInfo> fields();
    }

    interface IndicesOfEscapes extends Value {
        Set<String> indices();
    }

    // general
    interface SetOfInfo extends Value {
        Set<? extends Info> infoSet();
    }

    interface SetOfTypeInfo extends Value {
        Set<TypeInfo> typeInfoSet();
    }

    /**
     * Why a property holds: the first statement found responsible, and, when that statement is a call, the
     * statement in the callee that makes it so, and so on. Display data for a developer asking "why?"; no analysis
     * reads it.
     */
    interface Culprit extends Value {
        /** The steps, the element's own statement first. */
        List<Step> steps();

        /**
         * @param uri      the source file, as its compilation unit's URI
         * @param line     1-based
         * @param column   1-based
         * @param text     what the statement does, e.g. "assigns Registry.COUNT", "calls Registry.register(..)"
         * @param kind     for a step that opens a reason, which rule it is, as a stable code that the analysis
         *                 documents (maddi-mod's {@code CulpritKind}); {@code null} for a step that follows the
         *                 reason into a callee or a member, whose text is the only thing it says. Read the kind, not the
         *                 text: the text is for a person and its wording may change (CodeLaser/maddi-mod#202)
         * @param elements the members the reason names, in the order the kind documents: the field, the method
         *                 that assigns it, the parameter it assigns from, the supertype, ... Never null
         */
        record Step(String uri, int line, int column, String text, String kind, List<Info> elements) {
            public Step {
                elements = elements == null ? List.of() : List.copyOf(elements);
            }

            public Step(String uri, int line, int column, String text) {
                this(uri, line, column, text, null, List.of());
            }

            /** this step at the same place, with another text, keeping its kind and elements */
            public Step withText(String newText) {
                return new Step(uri, line, column, newText, kind, elements);
            }
        }
    }

    interface VariableToTypeInfoSet extends Value {
        Map<Variable, Set<TypeInfo>> variableToTypeInfoSet();
    }

    interface SetOfMethodInfo extends Value {
        Iterable<MethodInfo> methodInfoSet();

        boolean isEmpty();

        boolean add(MethodInfo methodInfo);

        /** @return true when the method, or one equal to it, was present */
        boolean remove(MethodInfo methodInfo);
    }

    interface SetOfStrings extends Value {
        Set<String> set();
    }

    interface Scope extends Value {
        boolean isEmpty();

        String scope();
    }
}
