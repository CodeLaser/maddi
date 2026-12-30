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

import java.util.*;
import java.util.function.BiFunction;
import java.util.stream.Collectors;

import io.codelaser.maddi.cst.api.analysis.Codec;
import io.codelaser.maddi.cst.api.analysis.Value;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.info.*;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.type.NullableState;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.util.ParSeq;
import io.codelaser.maddi.cst.api.variable.FieldReference;
import io.codelaser.maddi.cst.api.variable.Variable;

public abstract class ValueImpl implements Value {

    private static final Map<Class<? extends Value>, BiFunction<Codec.DI, Codec.EncodedValue, Value>> decoderMap = new HashMap<>();

    public static BiFunction<Codec.DI, Codec.EncodedValue, Value> decoder(Class<? extends Value> clazz) {
        return decoderMap.get(clazz);
    }

    public static class BoolImpl implements Value.Bool {
        public static final Bool NO_VALUE = new BoolImpl(-1);
        public static final Bool FALSE = new BoolImpl(0);
        public static final Bool TRUE = new BoolImpl(1);
        private final int value;

        private BoolImpl(int value) {
            this.value = value;
        }

        public static Value.Bool from(int i) {
            return switch (i) {
                case -1 -> BoolImpl.NO_VALUE;
                case 0 -> BoolImpl.FALSE;
                case 1 -> BoolImpl.TRUE;
                default -> throw new UnsupportedOperationException();
            };
        }

        public static Value.Bool from(boolean b) {
            return b ? TRUE : FALSE;
        }

        @Override
        public boolean isDefault() {
            return value == 0;
        }

        @Override
        public boolean isFalse() {
            return value == 0;
        }

        @Override
        public boolean hasAValue() {
            return value >= 0;
        }

        @Override
        public Bool or(Bool bool) {
            if (this == NO_VALUE) return bool;
            if (bool == NO_VALUE) return this;
            return value == 1 ? this : bool;
        }

        @Override
        public boolean isTrue() {
            return value == 1;
        }

        @Override
        public Codec.EncodedValue encode(Codec codec, Codec.Context context) {
            if (value == 0) return null; // no need to encode 0
            return codec.encodeInt(context, value);
        }

        @Override
        public int compareTo(Value o) {
            if (o instanceof BoolImpl b) {
                return value - b.value;
            }
            throw new UnsupportedOperationException();
        }

        @Override
        public String toString() {
            return switch (value) {
                case -1 -> "<no value>";
                case 0 -> "false";
                case 1 -> "true";
                default -> throw new UnsupportedOperationException();
            };
        }

        @Override
        public boolean overwriteAllowed(Value newValue) {
            return value < ((BoolImpl) newValue).value;
        }

        @Override
        public Value rewire(InfoMapView infoMap) {
            return this; // an int
        }
    }

    static {
        decoderMap.put(BoolImpl.class, (di, encodedValue) -> BoolImpl.from(di.codec().decodeInt(di.context(), encodedValue)));
    }

    public record MessageImpl(String message) implements Value.Message {
        public static final Message EMPTY = new MessageImpl("");

        @Override
        public boolean isDefault() {
            return message.isBlank();
        }

        @Override
        public Codec.EncodedValue encode(Codec codec, Codec.Context context) {
            if (message.isEmpty()) return null;
            return codec.encodeString(context, message);
        }

        @Override
        public boolean isEmpty() {
            return message.isEmpty();
        }

        @Override
        public Value rewire(InfoMapView infoMap) {
            return this; // a string
        }
    }

    public record ScopeImpl(String scope) implements Value.Scope {
        public static final Scope EMPTY = new ScopeImpl("");

        @Override
        public boolean isDefault() {
            return scope.isBlank();
        }

        @Override
        public Codec.EncodedValue encode(Codec codec, Codec.Context context) {
            if (scope.isEmpty()) return null;
            return codec.encodeString(context, scope);
        }

        @Override
        public boolean isEmpty() {
            return scope.isEmpty();
        }

        @Override
        public Value rewire(InfoMapView infoMap) {
            return this; // a string
        }
    }

    public record ParameterParSeqImpl(ParSeq<ParameterInfo> parSeq) implements Value.ParameterParSeq {
        public static ParameterParSeqImpl EMPTY = new ValueImpl.ParameterParSeqImpl(new ParSeq<>() {
            @Override
            public boolean containsParallels() {
                return false;
            }

            @Override
            public <X> List<X> sortParallels(List<X> items, Comparator<X> comparator) {
                return items;
            }
        });

        @Override
        public boolean isDefault() {
            return this == EMPTY;
        }

        @Override
        public Codec.EncodedValue encode(Codec codec, Codec.Context context) {
            throw new UnsupportedOperationException();
        }

        /*
        Holds ParameterInfo objects, so it cannot simply be carried; a rewire would have to map the whole ParSeq.
        Not implemented rather than silently wrong: see the note on Value.rewire.
         */
        @Override
        public Value rewire(InfoMapView infoMap) {
            throw new UnsupportedOperationException("NYI");
        }
    }

    public record CommutableDataImpl(String seq, String par, String multi) implements CommutableData {
        public static final CommutableData NONE = new ValueImpl.CommutableDataImpl(null, null, null);
        public static final CommutableData BLANK = new ValueImpl.CommutableDataImpl("", "", "");

        @Override
        public Codec.EncodedValue encode(Codec codec, Codec.Context context) {
            return codec.encodeList(context, List.of(codec.encodeString(context, seq), codec.encodeString(context, par),
                    codec.encodeString(context, multi)));
        }

        @Override
        public boolean isNone() {
            return NONE == this;
        }

        @Override
        public boolean isDefault() {
            return NONE.equals(this);
        }

        @Override
        public Value rewire(InfoMapView infoMap) {
            return this; // three strings
        }
    }

    static {
        decoderMap.put(CommutableDataImpl.class, (di, encodedValue) -> {
            List<Codec.EncodedValue> list = di.codec().decodeList(di.context(), encodedValue);
            return new CommutableDataImpl(di.codec().decodeString(di.context(), list.getFirst()),
                    di.codec().decodeString(di.context(), list.get(1)),
                    di.codec().decodeString(di.context(), list.get(2)));
        });
    }

    public static class ImmutableImpl implements Immutable {
        private final int value;

        private ImmutableImpl(int value) {
            this.value = value;
        }

        // NO_VALUE for 'null' constant
        public static final ImmutableImpl NO_VALUE = new ImmutableImpl(-1);
        public static final ImmutableImpl MUTABLE = new ImmutableImpl(0);
        public static final ImmutableImpl FINAL_FIELDS = new ImmutableImpl(1);
        public static final ImmutableImpl IMMUTABLE_HC = new ImmutableImpl(2);
        public static final ImmutableImpl IMMUTABLE = new ImmutableImpl(3);

        public static Value.Immutable from(int level) {
            return switch (level) {
                case -1 -> NO_VALUE;
                case 0 -> MUTABLE;
                case 1 -> FINAL_FIELDS;
                case 2 -> IMMUTABLE_HC;
                case 3 -> IMMUTABLE;
                default -> throw new UnsupportedOperationException();
            };
        }

        @Override
        public boolean isDefault() {
            return value == 0;
        }

        @Override
        public boolean isAtLeastImmutableHC() {
            return value >= 2;
        }

        @Override
        public boolean isImmutableHC() {
            return value == 2;
        }

        @Override
        public boolean isImmutable() {
            return value == 3;
        }

        @Override
        public boolean isMutable() {
            return value == 0 || value == 1;
        }

        @Override
        public boolean isFinalFields() {
            return value == 1;
        }

        @Override
        public Immutable max(Immutable other) {
            if (other == null) return this;
            assert this != NO_VALUE && other != NO_VALUE;
            int otherValue = ((ImmutableImpl) other).value;
            if (value >= otherValue) return this;
            return other;
        }

        @Override
        public Immutable min(Immutable other) {
            if (other == null) return this;
            assert this != NO_VALUE && other != NO_VALUE;
            int otherValue = ((ImmutableImpl) other).value;
            if (value <= otherValue) return this;
            return other;
        }

        @Override
        public Codec.EncodedValue encode(Codec codec, Codec.Context context) {
            // only the default (0) is left out: NO_VALUE (-1) is a value, which some readers tell apart from an absent
            // one (getOrNull(IMMUTABLE_METHOD)), and 'from' reads it back. '<= 0' dropped it silently, so a restored
            // run lacked what the cold one had (hibernate-core's SqlAstNode.accept: immutableMethod).
            if (value == 0) return null;
            return codec.encodeInt(context, value);
        }

        @Override
        public int compareTo(Value o) {
            if (o instanceof ImmutableImpl i) {
                return value - i.value;
            }
            throw new UnsupportedOperationException();
        }

        @Override
        public Independent toCorrespondingIndependent() {
            return switch (value) {
                case 0, 1 -> IndependentImpl.DEPENDENT;
                case 2 -> IndependentImpl.INDEPENDENT_HC;
                case 3 -> IndependentImpl.INDEPENDENT;
                default -> throw new UnsupportedOperationException();
            };
        }

        @Override
        public String toString() {
            return switch (value) {
                case -1 -> "<no immutable value>";
                case 0 -> "@Mutable";
                case 1 -> "@FinalFields";
                case 2 -> "@Immutable(hc=true)";
                case 3 -> "@Immutable";
                default -> throw new UnsupportedOperationException();
            };
        }

        @Override
        public boolean overwriteAllowed(Value newValue) {
            return value < ((ImmutableImpl) newValue).value;
        }

        @Override
        public Value rewire(InfoMapView infoMap) {
            return this; // an int
        }
    }

    static {
        decoderMap.put(ImmutableImpl.class, (di, encodedValue) ->
                ImmutableImpl.from(di.codec().decodeInt(di.context(), encodedValue)));
    }

    public static final int INDEX_RETURN_VALUE = -1;

    public static class IndependentImpl implements Independent {
        private final int value;
        private final Map<Integer, Integer> linkToParametersReturnValue;
        private final List<MethodInfo> dependentExceptions;

        private IndependentImpl(int value) {
            this.value = value;
            this.linkToParametersReturnValue = Map.of();
            this.dependentExceptions = List.of();
        }

        // public: testing in cst-io
        public IndependentImpl(int value,
                               Map<Integer, Integer> linkToParametersReturnValue,
                               List<MethodInfo> dependentExceptions) {
            this.value = value;
            this.linkToParametersReturnValue = linkToParametersReturnValue;
            this.dependentExceptions = dependentExceptions;
        }

        public static List<MethodInfo> makeDependentExceptions(String[] dependentMethods, Info info) {
            List<MethodInfo> methods = new ArrayList<>();
            if (info instanceof MethodInfo methodInfo && dependentMethods != null) {
                TypeInfo typeInfo = methodInfo.returnType().bestTypeInfo();
                if (typeInfo != null) {
                    for (String methodName : dependentMethods) {
                        typeInfo.methods().stream()
                                .filter(m -> methodName.equals(m.name()))
                                .findFirst()
                                .ifPresent(methods::add);
                    }
                }
            }
            return List.copyOf(methods);
        }

        /*
        The map is a summary of all that happens at this parameter.
         */
        public static Map<Integer, Integer> makeMap(int[] dependentParameters,
                                                    int[] hcParameters,
                                                    Boolean dependentReturnValue,
                                                    Boolean hcReturnValue) {
            Map<Integer, Integer> map = new HashMap<>();
            if (hcReturnValue != null && hcReturnValue) map.put(-1, 1);
            if (dependentReturnValue != null && dependentReturnValue) map.put(-1, 0);
            if (dependentParameters != null) {
                for (int i : dependentParameters) map.put(i, 0);
            }
            if (hcParameters != null) {
                for (int i : hcParameters) map.put(i, 1);
            }
            return Map.copyOf(map);
        }

        @Override
        public List<MethodInfo> dependentMethods() {
            return dependentExceptions;
        }

        @Override
        public Map<Integer, Integer> linkToParametersReturnValue() {
            return linkToParametersReturnValue;
        }

        public static final Independent INDEPENDENT_DELAYED = new IndependentImpl(-1);
        public static final Independent DEPENDENT = new IndependentImpl(0);
        public static final Independent INDEPENDENT_HC = new IndependentImpl(1);
        public static final Independent INDEPENDENT = new IndependentImpl(2);

        public static Independent from(int level) {
            return switch (level) {
                case -1 -> INDEPENDENT_DELAYED;
                case 0 -> DEPENDENT;
                case 1 -> INDEPENDENT_HC;
                case 2 -> INDEPENDENT;
                default -> throw new UnsupportedOperationException();
            };
        }

        @Override
        public boolean isDefault() {
            return value == 0 && linkToParametersReturnValue.isEmpty();
        }

        @Override
        public boolean isAtLeastIndependentHc() {
            return value > 0;
        }

        @Override
        public boolean isDependent() {
            return value == 0;
        }

        @Override
        public boolean isIndependent() {
            return value == 2;
        }

        @Override
        public boolean isIndependentHc() {
            return value == 1;
        }

        @Override
        public Codec.EncodedValue encode(Codec codec, Codec.Context context) {
            if (linkToParametersReturnValue.isEmpty() && dependentExceptions.isEmpty()) {
                if (value == 0) return null;
                return codec.encodeInt(context, value);
            }
            Map<Codec.EncodedValue, Codec.EncodedValue> encodedMap = linkToParametersReturnValue.entrySet().stream()
                    .collect(Collectors.toUnmodifiableMap(e -> codec.encodeString(context, "" + e.getKey()),
                            e -> codec.encodeInt(context, e.getValue())));
            Codec.EncodedValue encodedValue = codec.encodeInt(context, value);
            Codec.EncodedValue encodedParameterMap = codec.encodeMap(context, encodedMap);
            if (dependentExceptions.isEmpty()) {
                return codec.encodeList(context, List.of(encodedValue, encodedParameterMap));
            }
            // Dependent-exception methods (methods on the return type that stay dependent, e.g. Iterator.remove())
            // are written as self-contained MethodInfo references, not as positional indices into the return type's
            // method list: at decode time that list may not be inspected yet. decodeMethodInfo re-inspects and falls
            // back to name resolution, so this survives both load order and method-order drift.
            List<Codec.EncodedValue> encodedMethods = dependentExceptions.stream()
                    .map(mi -> codec.encodeMethodInfo(context, mi))
                    .toList();
            return codec.encodeList(context, List.of(encodedValue, encodedParameterMap,
                    codec.encodeList(context, encodedMethods)));
        }

        @Override
        public int compareTo(Value o) {
            if (o instanceof IndependentImpl i) {
                return value - i.value;
            }
            throw new UnsupportedOperationException();
        }

        @Override
        public Independent min(Independent other) {
            if (other == null) return this;
            IndependentImpl o = (IndependentImpl) other;
            IndependentImpl lower = value <= o.value ? this : o;
            // the dependent-exception methods of both sides survive the meet unless it is dependent outright: an
            // abstract iterator() over one implementation whose remove() reaches the collection is 'except remove'
            if (lower.value <= 0 || dependentExceptions.isEmpty() && o.dependentExceptions.isEmpty()) return lower;
            List<MethodInfo> union = unionOfExceptions(dependentExceptions, o.dependentExceptions);
            if (union.equals(lower.dependentExceptions)) return lower;
            return new IndependentImpl(lower.value, lower.linkToParametersReturnValue, union);
        }

        private static List<MethodInfo> unionOfExceptions(List<MethodInfo> l1, List<MethodInfo> l2) {
            Set<MethodInfo> set = new HashSet<>(l1);
            set.addAll(l2);
            return set.stream().sorted(Comparator.comparing(MethodInfo::fullyQualifiedName)).toList();
        }

        /*
        Value semantics: a recomputed @Independent(except=...) must compare equal to the stored one, or every
        iteration reads as a refused downgrade.
         */
        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof IndependentImpl that)) return false;
            return value == that.value && linkToParametersReturnValue.equals(that.linkToParametersReturnValue)
                   && Set.copyOf(dependentExceptions).equals(Set.copyOf(that.dependentExceptions));
        }

        @Override
        public int hashCode() {
            return Objects.hash(value, linkToParametersReturnValue, Set.copyOf(dependentExceptions));
        }

        @Override
        public Independent max(Independent other) {
            if (other == null) return this;
            int otherValue = ((IndependentImpl) other).value;
            return value >= otherValue ? this : other;
        }

        @Override
        public String toString() {
            String linkString = computeLinkString();
            return switch (value) {
                case -1 -> "<independent delayed>";
                case 0 -> "@Dependent" + (linkString.isEmpty() ? "" : "(" + linkString + ")");
                case 1 -> "@Independent(hc=true" + (linkString.isEmpty() ? "" : ", " + linkString) + ")";
                case 2 -> "@Independent" + (linkString.isEmpty() ? "" : "(" + linkString + ")");
                default -> throw new UnsupportedOperationException();
            };
        }

        private String computeLinkString() {
            List<String> list = new ArrayList<>();
            List<String> hcList = new ArrayList<>();
            List<String> depList = new ArrayList<>();
            for (Map.Entry<Integer, Integer> e : linkToParametersReturnValue.entrySet().stream()
                    .sorted(Comparator.comparingInt(Map.Entry::getKey)).toList()) {
                int index = e.getKey();
                int independentLevel = e.getValue();
                if (e.getKey() == INDEX_RETURN_VALUE) {
                    if (0 == independentLevel) list.add("dependentReturnValue=true");
                    else if (1 == independentLevel) list.add("hcReturnValue=true");
                } else if (0 == independentLevel) {
                    depList.add(Integer.toString(index));
                } else if (1 == independentLevel) {
                    hcList.add(Integer.toString(index));
                }
            }
            if (!depList.isEmpty()) {
                list.add("dependentParameters={" + String.join(", ", depList) + "}");
            }
            if (!hcList.isEmpty()) {
                list.add("hcParameters={" + String.join(", ", hcList) + "}");
            }
            if (!dependentExceptions.isEmpty()) {
                String dependentMethods = dependentExceptions.stream()
                        .map(MethodInfo::name)
                        .collect(Collectors.joining("\", \"", "{\"", "\"}"));
                list.add("except=" + dependentMethods);
            }
            return String.join(", ", list);
        }

        @Override
        public boolean overwriteAllowed(Value newValue) {
            IndependentImpl n = (IndependentImpl) newValue;
            // at the same level, the dependent-exception set may only grow (monotone: a computed 'except' whose
            // inner-class summaries arrive one iteration late)
            return value < n.value
                   || value == n.value && linkToParametersReturnValue.equals(n.linkToParametersReturnValue)
                      && n.dependentExceptions.size() > dependentExceptions.size()
                      && n.dependentExceptions.containsAll(dependentExceptions);
        }

        /*
        Not quite a plain lattice level, despite the name: value and the parameter map are plain, but
        dependentExceptions holds MethodInfo. It is written from the annotated API (AnnotationToProperty: the
        remove() of the Iterator returned by java.lang.Iterable, which enhanced for-loops depend on), and since
        2026-09-26 also computed: a method returning an inner-class instance whose methods modify the outer 'this'
        (TypeModIndyAnalyzerImpl.doIndependentMethod, from the ☷ link ExpressionVisitor puts on 'new Inner()'). Those live in a library type, which is never rewired,
        so infoMap hands them back unchanged -- but map them anyway: nothing here says the return type cannot be a
        source type. Empty is the overwhelmingly common case, and returning this keeps the singletons intact.
         */
        @Override
        public Value rewire(InfoMapView infoMap) {
            if (dependentExceptions.isEmpty()) return this;
            return new IndependentImpl(value, linkToParametersReturnValue,
                    dependentExceptions.stream().map(infoMap::methodInfo).toList());
        }
    }

    public static Independent decodeIndependentImpl(Codec codec, Codec.Context context, Codec.EncodedValue encodedValue) {
        if (codec.isList(encodedValue)) {
            List<Codec.EncodedValue> encodedList = codec.decodeList(context, encodedValue);
            int value = codec.decodeInt(context, encodedList.getFirst());
            Map<Codec.EncodedValue, Codec.EncodedValue> encodedMap = codec.decodeMap(context, encodedList.get(1));
            Map<Integer, Integer> map = encodedMap.entrySet().stream()
                    .collect(Collectors.toUnmodifiableMap(
                            e -> Integer.parseInt(codec.decodeString(context, e.getKey())),
                            e -> codec.decodeInt(context, e.getValue())));
            List<MethodInfo> methods = encodedList.size() > 2
                    ? codec.decodeList(context, encodedList.get(2)).stream()
                    .map(ev -> codec.decodeMethodInfo(context, ev))
                    .toList()
                    : List.of();
            return new IndependentImpl(value, map, methods);
        }
        return IndependentImpl.from(codec.decodeInt(context, encodedValue));
    }

    static {
        decoderMap.put(IndependentImpl.class, (di, ev) -> decodeIndependentImpl(di.codec(), di.context(), ev));
    }

    public record GetSetValueImpl(FieldInfo field,
                                  boolean setter,
                                  int parameterIndexOfIndex,
                                  boolean list) implements FieldValue {
        public static final FieldValue EMPTY = new GetSetValueImpl(null,
                false, -1, false);

        @Override
        public boolean isDefault() {
            return equals(EMPTY);
        }

        @Override
        public Codec.EncodedValue encode(Codec codec, Codec.Context context) {
            List<Codec.EncodedValue> list = new ArrayList<>();
            Codec.TypeAndSorted tas = new Codec.TypeAndSorted(field.owner());
            list.add(codec.encodeInfoInContext(context, field, "" + tas.fieldIndex(field)));
            list.add(codec.encodeBoolean(context, setter));
            list.add(codec.encodeBoolean(context, this.list));
            if (parameterIndexOfIndex >= 0) {
                list.add(codec.encodeInt(context, parameterIndexOfIndex));
            }
            return codec.encodeList(context, list);
        }

        @Override
        public Variable createVariable(Runtime runtime, Expression object, Expression indexOrNull) {
            assert object != null;
            FieldReference fieldReference = runtime.newFieldReference(field, object, field.type());
            if (indexOrNull == null) {
                // straight: objects
                return fieldReference;
            }
            // indexing: objects[i]
            VariableExpression arrayExpression = runtime.newVariableExpressionBuilder()
                    .setVariable(fieldReference)
                    .setSource(object.source())
                    .build();
            return runtime.newDependentVariable(arrayExpression, indexOrNull);
        }

        @Override
        public Value rewire(InfoMapView infoMap) {
            return new GetSetValueImpl(infoMap.fieldInfo(field), setter, parameterIndexOfIndex, list);
        }
    }

    static {
        decoderMap.put(GetSetValueImpl.class, (di, encodedValue) -> {
            Codec codec = di.codec();
            Codec.Context context = di.context();
            List<Codec.EncodedValue> list = codec.decodeList(context, encodedValue);
            FieldInfo field = codec.decodeFieldInfo(context.currentType(), list.getFirst());
            boolean setter = codec.decodeBoolean(context, list.get(1));
            boolean isList = codec.decodeBoolean(context, list.get(2));
            int index = list.size() == 3 ? -1 : codec.decodeInt(context, list.get(3));
            return new GetSetValueImpl(field, setter, index, isList);
        });
    }

    public record FieldBooleanMapImpl(Map<FieldInfo, Boolean> map) implements FieldBooleanMap {
        public static final FieldBooleanMap EMPTY = new FieldBooleanMapImpl(Map.of());

        @Override
        public boolean isDefault() {
            return map.isEmpty();
        }

        @Override
        public Codec.EncodedValue encode(Codec codec, Codec.Context context) {
            Map<Codec.EncodedValue, Codec.EncodedValue> encodedMap = map.entrySet().stream()
                    .collect(Collectors.toUnmodifiableMap(
                            e -> {
                                Codec.TypeAndSorted tas = context.currentType();
                                return codec.encodeInfoInContext(context, e.getKey(),
                                        "" + tas.fieldIndex(e.getKey()));
                            },
                            e -> codec.encodeBoolean(context, e.getValue())));
            return codec.encodeMap(context, encodedMap);
        }

        @Override
        public String toString() {
            return map.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue()).sorted()
                    .collect(Collectors.joining(", "));
        }

        @Override
        public Value rewire(InfoMapView infoMap) {
            return new FieldBooleanMapImpl(map.entrySet().stream().collect(Collectors.toUnmodifiableMap(
                    e -> infoMap.fieldInfo(e.getKey()), Map.Entry::getValue)));
        }
    }

    static {
        decoderMap.put(FieldBooleanMapImpl.class, (di, encodedValue) -> {
            Map<FieldInfo, Boolean> decodedMap = di.codec().decodeMap(di.context(), encodedValue)
                    .entrySet().stream().collect(Collectors.toUnmodifiableMap(
                            e -> di.codec().decodeFieldInfo(di.context().currentType(), e.getKey()),
                            e -> di.codec().decodeBoolean(di.context(), e.getValue())));
            return new FieldBooleanMapImpl(decodedMap);
        });
    }

    public record VariableBooleanMapImpl(Map<Variable, Boolean> map) implements VariableBooleanMap {
        public static final VariableBooleanMap EMPTY = new VariableBooleanMapImpl(Map.of());

        @Override
        public boolean isDefault() {
            return map.isEmpty();
        }

        // we allow the removal of elements, or the change from true to false
        @Override
        public boolean overwriteAllowed(Value newValue) {
            VariableBooleanMap other = (VariableBooleanMap) newValue;
            return map.entrySet().stream().allMatch(e -> {
                Boolean newB = other.map().get(e.getKey());
                return newB == null || !newB || e.getValue();
            });
        }

        @Override
        public Codec.EncodedValue encode(Codec codec, Codec.Context context) {
            if (map.isEmpty()) return null;
            Map<Codec.EncodedValue, Codec.EncodedValue> encodedMap = map.entrySet().stream()
                    .collect(Collectors.toUnmodifiableMap(e -> codec.encodeVariable(context, e.getKey()),
                            e -> codec.encodeBoolean(context, e.getValue())));
            return codec.encodeMapAsList(context, encodedMap);
        }

        @Override
        public String toString() {
            return map.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue()).sorted()
                    .collect(Collectors.joining(", "));
        }

        @Override
        public boolean isEmpty() {
            return map.isEmpty();
        }

        @Override
        public Value rewire(InfoMapView infoMap) {
            return new VariableBooleanMapImpl(map.entrySet().stream().collect(Collectors.toUnmodifiableMap(
                    e -> e.getKey().rewire(infoMap), Map.Entry::getValue)));
        }
    }

    static {
        decoderMap.put(VariableBooleanMapImpl.class, (di, encodedValue) -> {
            Map<Variable, Boolean> decodedMap = di.codec().decodeMapAsList(di.context(), encodedValue)
                    .entrySet().stream().collect(Collectors.toUnmodifiableMap(
                            e -> di.codec().decodeVariable(di.context(), e.getKey()),
                            e -> di.codec().decodeBoolean(di.context(), e.getValue())));
            return new VariableBooleanMapImpl(decodedMap);
        });
    }

    public record AssignedToFieldImpl(Set<FieldInfo> fields) implements AssignedToField {
        public static final AssignedToField EMPTY = new AssignedToFieldImpl(Set.of());

        @Override
        public boolean isDefault() {
            return fields.isEmpty();
        }

        @Override
        public Codec.EncodedValue encode(Codec codec, Codec.Context context) {
            Set<Codec.EncodedValue> set = fields.stream().map(fi -> {
                Codec.TypeAndSorted tas = context.currentType();
                return codec.encodeInfoInContext(context, fi, "" + tas.fieldIndex(fi));
            }).collect(Collectors.toUnmodifiableSet());
            return codec.encodeSet(context, set);
        }

        @Override
        public Value rewire(InfoMapView infoMap) {
            return new AssignedToFieldImpl(fields.stream().map(infoMap::fieldInfo)
                    .collect(Collectors.toUnmodifiableSet()));
        }
    }

    static {
        decoderMap.put(AssignedToFieldImpl.class, (di, encodedValue) -> {
            Set<FieldInfo> decodedSet = di.codec().decodeSet(di.context(), encodedValue).stream()
                    .map(e -> di.codec().decodeFieldInfo(di.context().currentType(), e))
                    .collect(Collectors.toUnmodifiableSet());
            return new AssignedToFieldImpl(decodedSet);
        });
    }

    public record PostConditionsImpl(Map<String, Expression> byIndex) implements PostConditions {
        public static final PostConditions EMPTY = new PostConditionsImpl(Map.of());

        @Override
        public boolean isDefault() {
            return byIndex.isEmpty();
        }

        @Override
        public Codec.EncodedValue encode(Codec codec, Codec.Context context) {
            Map<Codec.EncodedValue, Codec.EncodedValue> encodedMap = byIndex.entrySet().stream()
                    .collect(Collectors.toUnmodifiableMap(
                            e -> codec.encodeString(context, e.getKey()),
                            e -> codec.encodeExpression(context, e.getValue())));
            return codec.encodeMap(context, encodedMap);
        }

        @Override
        public Value rewire(InfoMapView infoMap) {
            return new PostConditionsImpl(byIndex.entrySet().stream().collect(Collectors
                    .toUnmodifiableMap(Map.Entry::getKey, e -> e.getValue().rewire(infoMap))));
        }
    }

    static {
        decoderMap.put(PostConditionsImpl.class, (di, encodedValue) -> {
            Map<String, Expression> decodeMap = di.codec().decodeMap(di.context(), encodedValue).entrySet().stream()
                    .collect(Collectors.toUnmodifiableMap(
                            e -> di.codec().decodeString(di.context(), e.getKey()),
                            e -> di.codec().decodeExpression(di.context(), e.getValue())));
            return new PostConditionsImpl(decodeMap);
        });
    }

    public record PreconditionImpl(Expression expression) implements Precondition {
        public static final Precondition EMPTY = new PreconditionImpl(null);

        @Override
        public boolean isDefault() {
            return expression == null;
        }

        @Override
        public Codec.EncodedValue encode(Codec codec, Codec.Context context) {
            return codec.encodeExpression(context, expression);
        }

        @Override
        public Value rewire(InfoMapView infoMap) {
            return new PreconditionImpl(expression.rewire(infoMap));
        }
    }

    static {
        decoderMap.put(PreconditionImpl.class, (di, encodedValue) ->
                new PreconditionImpl(di.codec().decodeExpression(di.context(), encodedValue)));
    }

    public record EventualImpl(Set<String> fields, boolean mark, Boolean after, Boolean test) implements Eventual {
        public static final Eventual NOT_EVENTUAL = new EventualImpl(Set.of(), false, null, null);

        public EventualImpl {
            // no fields means nothing is annotated, and vice versa
            assert fields.isEmpty() == (!mark && after == null && test == null);
        }

        /** {@code @Mark("label")} */
        public static Eventual mark(String label) {
            return new EventualImpl(labelToFields(label), true, null, null);
        }

        /** {@code @Only(after="label")} when {@code after}, {@code @Only(before="label")} otherwise */
        public static Eventual only(String label, boolean after) {
            return new EventualImpl(labelToFields(label), false, after, null);
        }

        /** {@code @TestMark("label")}; {@code trueWhenAfter} is false for the {@code before=true} sense */
        public static Eventual testMark(String label, boolean trueWhenAfter) {
            return new EventualImpl(labelToFields(label), false, null, trueWhenAfter);
        }

        /** the annotation's label is one field name, or several separated by commas */
        public static Set<String> labelToFields(String label) {
            return Arrays.stream(label.split(",")).map(String::trim).filter(s -> !s.isEmpty())
                    .collect(Collectors.toUnmodifiableSet());
        }

        @Override
        public boolean isDefault() {
            return fields.isEmpty();
        }

        @Override
        public Codec.EncodedValue encode(Codec codec, Codec.Context context) {
            if (fields.isEmpty()) return null;
            return codec.encodeList(context, List.of(codec.encodeString(context, markLabel()),
                    codec.encodeInt(context, mark ? 1 : 0),
                    codec.encodeInt(context, tristate(after)),
                    codec.encodeInt(context, tristate(test))));
        }

        private static int tristate(Boolean b) {
            return b == null ? -1 : b ? 1 : 0;
        }

        private static Boolean fromTristate(int i) {
            return i < 0 ? null : i == 1;
        }

        @Override
        public Value rewire(InfoMapView infoMap) {
            return this; // field names, a boolean and two tri-states
        }

        @Override
        public String toString() {
            if (fields.isEmpty()) return "<not eventual>";
            if (mark) return "@Mark(\"" + markLabel() + "\")";
            if (test != null) return "@TestMark(\"" + markLabel() + "\"" + (test ? "" : ", before=true") + ")";
            return "@Only(" + (Boolean.TRUE.equals(after) ? "after" : "before") + "=\"" + markLabel() + "\")";
        }
    }

    static {
        decoderMap.put(EventualImpl.class, (di, encodedValue) -> {
            List<Codec.EncodedValue> list = di.codec().decodeList(di.context(), encodedValue);
            return new EventualImpl(EventualImpl.labelToFields(di.codec().decodeString(di.context(), list.getFirst())),
                    di.codec().decodeInt(di.context(), list.get(1)) == 1,
                    EventualImpl.fromTristate(di.codec().decodeInt(di.context(), list.get(2))),
                    EventualImpl.fromTristate(di.codec().decodeInt(di.context(), list.get(3))));
        });
    }

    public record EventuallyImmutableImpl(String markLabel, Immutable immutableAfterMark)
            implements EventuallyImmutable {
        public static final EventuallyImmutable NOT_EVENTUAL = new EventuallyImmutableImpl("", ImmutableImpl.MUTABLE);

        @Override
        public boolean isDefault() {
            return markLabel.isBlank();
        }

        /** A weak eventual verdict may be upgraded: only a strictly higher after-mark level overwrites (#51). */
        @Override
        public boolean overwriteAllowed(Value newValue) {
            return newValue instanceof EventuallyImmutableImpl n && !isDefault() && !n.isDefault()
                   && n.immutableAfterMark.compareTo(immutableAfterMark) > 0;
        }

        @Override
        public Codec.EncodedValue encode(Codec codec, Codec.Context context) {
            if (markLabel.isBlank()) return null;
            return codec.encodeList(context, List.of(codec.encodeString(context, markLabel),
                    codec.encodeInt(context, ((ImmutableImpl) immutableAfterMark).value)));
        }

        @Override
        public Value rewire(InfoMapView infoMap) {
            return this; // a label and a level
        }

        @Override
        public String toString() {
            if (markLabel.isBlank()) return "<not eventual>";
            return immutableAfterMark + "(after=\"" + markLabel + "\")";
        }
    }

    static {
        decoderMap.put(EventuallyImmutableImpl.class, (di, encodedValue) -> {
            List<Codec.EncodedValue> list = di.codec().decodeList(di.context(), encodedValue);
            return new EventuallyImmutableImpl(di.codec().decodeString(di.context(), list.getFirst()),
                    ImmutableImpl.from(di.codec().decodeInt(di.context(), list.get(1))));
        });
    }

    public record IndicesOfEscapesImpl(Set<String> indices) implements IndicesOfEscapes {
        public static final IndicesOfEscapes EMPTY = new IndicesOfEscapesImpl(Set.of());

        @Override
        public boolean isDefault() {
            return indices.isEmpty();
        }

        @Override
        public Codec.EncodedValue encode(Codec codec, Codec.Context context) {
            Set<Codec.EncodedValue> set = indices.stream()
                    .map(string -> codec.encodeString(context, string))
                    .collect(Collectors.toUnmodifiableSet());
            return codec.encodeSet(context, set);
        }

        @Override
        public Value rewire(InfoMapView infoMap) {
            return this; // statement indices, i.e. strings
        }
    }

    static {
        decoderMap.put(IndicesOfEscapesImpl.class, (di, encodedValue) -> {
            Set<String> indices = di.codec().decodeSet(di.context(), encodedValue).stream()
                    .map(e -> di.codec().decodeString(di.context(), e))
                    .collect(Collectors.toUnmodifiableSet());
            return new IndicesOfEscapesImpl(indices);
        });
    }

    public record GetSetEquivalentImpl(Set<ParameterInfo> convertToGetSet,
                                       MethodInfo methodWithoutParameters) implements GetSetEquivalent {
        public static final GetSetEquivalent EMPTY = new GetSetEquivalentImpl(Set.of(), null);

        @Override
        public boolean isDefault() {
            return equals(EMPTY);
        }

        @Override
        public Codec.EncodedValue encode(Codec codec, Codec.Context context) {
            Set<Codec.EncodedValue> set = convertToGetSet.stream()
                    .map(v -> codec.encodeVariable(context, v))
                    .collect(Collectors.toUnmodifiableSet());
            return codec.encodeList(context, List.of(codec.encodeSet(context, set),
                    codec.encodeInfoOutOfContext(context, methodWithoutParameters)));
        }

        @Override
        public Value rewire(InfoMapView infoMap) {
            return new GetSetEquivalentImpl(convertToGetSet.stream().map(infoMap::parameterInfo)
                    .collect(Collectors.toUnmodifiableSet()), infoMap.methodInfo(methodWithoutParameters));
        }
    }

    static {
        decoderMap.put(GetSetEquivalentImpl.class, (di, encodedValue) -> {
            List<Codec.EncodedValue> list = di.codec().decodeList(di.context(), encodedValue);
            Set<ParameterInfo> set = di.codec().decodeSet(di.context(), list.getFirst()).stream()
                    .map(e -> (ParameterInfo) di.codec().decodeVariable(di.context(), e))
                    .collect(Collectors.toUnmodifiableSet());
            return new GetSetEquivalentImpl(set, (MethodInfo) di.codec().decodeInfoOutOfContext(di.context(), list.get(1)));
        });
    }


    /**
     * Encoded as a compact shape string: {@code N} non-null, {@code Q} nullable, {@code U} unspecified, the type
     * arguments in parentheses: {@code U(N,Q)} is {@code Map<String, String?>!}.
     */
    public record NullabilityImpl(NullableState state, List<NullabilityImpl> arguments) implements Nullability {
        public static final NullabilityImpl UNSPECIFIED = new NullabilityImpl(NullableState.UNSPECIFIED, List.of());
        public static final NullabilityImpl NONNULL = new NullabilityImpl(NullableState.NONNULL, List.of());
        public static final NullabilityImpl NULLABLE = new NullabilityImpl(NullableState.NULLABLE, List.of());

        /**
         * Non-null, and so is every type argument of {@code declared}, or for an array its elements: maddi's
         * {@code @NotNull(content = true)}.
         */
        public static NullabilityImpl contentNonNull(ParameterizedType declared) {
            if (declared.arrays() > 0) return new NullabilityImpl(NullableState.NONNULL, List.of(NONNULL));
            return new NullabilityImpl(NullableState.NONNULL,
                    declared.parameters().stream().map(_ -> NONNULL).toList());
        }

        public NullabilityImpl {
            arguments = List.copyOf(arguments);
        }

        /**
         * The states of {@code pt} and its type arguments, recursively. For an array the one argument is its
         * element type ({@link ParameterizedType#componentType()}): {@code String?[]} is {@code N(Q)}, and the type
         * arguments of {@code List<String>[]} sit one level down, {@code N(N(N))}.
         */
        public static NullabilityImpl of(ParameterizedType pt) {
            if (pt.arrays() > 0) return new NullabilityImpl(pt.nullable(), List.of(of(pt.componentType())));
            return new NullabilityImpl(pt.nullable(), pt.parameters().stream().map(NullabilityImpl::of).toList());
        }

        @Override
        public ParameterizedType applyTo(ParameterizedType declared) {
            if (declared.arrays() > 0) {
                ParameterizedType array = arguments.isEmpty() ? declared
                        : declared.withComponentType(arguments.getFirst().applyTo(declared.copyWithOneFewerArrays()));
                return array.withNullable(state);
            }
            ParameterizedType withArguments = declared;
            if (!arguments.isEmpty() && !declared.parameters().isEmpty()) {
                List<ParameterizedType> parameters = new ArrayList<>(declared.parameters());
                for (int i = 0; i < Math.min(parameters.size(), arguments.size()); i++) {
                    parameters.set(i, arguments.get(i).applyTo(parameters.get(i)));
                }
                withArguments = declared.withParameters(parameters);
            }
            return withArguments.withNullable(state);
        }

        @Override
        public boolean isDefault() {
            return equals(UNSPECIFIED);
        }

        public String shape() {
            String s = switch (state) {
                case NONNULL -> "N";
                case NULLABLE -> "Q";
                case UNSPECIFIED -> "U";
            };
            return arguments.isEmpty() ? s : s + arguments.stream().map(NullabilityImpl::shape)
                    .collect(Collectors.joining(",", "(", ")"));
        }

        public static NullabilityImpl fromShape(String shape) {
            int[] pos = {0};
            NullabilityImpl n = parse(shape, pos);
            if (pos[0] != shape.length()) throw new IllegalArgumentException("Trailing input in " + shape);
            return n;
        }

        private static NullabilityImpl parse(String shape, int[] pos) {
            NullableState state = switch (shape.charAt(pos[0]++)) {
                case 'N' -> NullableState.NONNULL;
                case 'Q' -> NullableState.NULLABLE;
                case 'U' -> NullableState.UNSPECIFIED;
                default -> throw new IllegalArgumentException("Bad nullability shape " + shape);
            };
            List<NullabilityImpl> arguments = new ArrayList<>();
            if (pos[0] < shape.length() && shape.charAt(pos[0]) == '(') {
                do {
                    pos[0]++; // '(' or ','
                    arguments.add(parse(shape, pos));
                } while (shape.charAt(pos[0]) == ',');
                if (shape.charAt(pos[0]++) != ')') throw new IllegalArgumentException("Bad nullability shape " + shape);
            }
            return new NullabilityImpl(state, arguments);
        }

        @Override
        public Codec.EncodedValue encode(Codec codec, Codec.Context context) {
            return codec.encodeString(context, shape());
        }

        // one-shot, post-convergence: a re-run of the pass (a re-analysis) recomputes from complete facts
        @Override
        public boolean overwriteAllowed(Value newValue) {
            return newValue instanceof NullabilityImpl;
        }

        @Override
        public Value rewire(InfoMapView infoMap) {
            return this; // states only
        }

        @Override
        public String toString() {
            return shape();
        }
    }

    static {
        decoderMap.put(NullabilityImpl.class, (di, ev) ->
                NullabilityImpl.fromShape(di.codec().decodeString(di.context(), ev)));
    }

    public record SetOfStringsImpl(Set<String> set) implements SetOfStrings {
        public static final SetOfStrings EMPTY_SET = new SetOfStringsImpl(Set.of());

        @Override
        public boolean isDefault() {
            return set.isEmpty();
        }

        @Override
        public Codec.EncodedValue encode(Codec codec, Codec.Context context) {
            List<Codec.EncodedValue> encodedValues = set.stream().sorted()
                    .map(s -> codec.encodeString(context, s)).toList();
            return codec.encodeList(context, encodedValues);
        }

        public static SetOfStrings from(Codec codec, Codec.Context context, Codec.EncodedValue encodedList) {
            List<Codec.EncodedValue> encodedValues = codec.decodeList(context, encodedList);
            Set<String> set = encodedValues.stream().map(e -> codec.decodeString(context, e))
                    .collect(Collectors.toUnmodifiableSet());
            return new SetOfStringsImpl(set);
        }

        @Override
        public Value rewire(InfoMapView infoMap) {
            return this; // strings
        }
    }

    static {
        decoderMap.put(SetOfStringsImpl.class, (di, ev) -> SetOfStringsImpl.from(di.codec(), di.context(), ev));
    }

    public record SetOfInfoImpl(Set<? extends Info> infoSet) implements SetOfInfo {
        // sorted: a set's own order follows hash codes and insertion, which two equal sets need not share (the rewire
        // driver's oracle compares the descriptions of a warm and a cold prep)
        @Override
        public String toString() {
            return "SetOfInfoImpl[infoSet=[" + infoSet.stream().map(Object::toString).sorted().collect(Collectors.joining(", ")) + "]]";
        }

        public static SetOfInfo EMPTY = new SetOfInfoImpl(Set.of());

        @Override
        public boolean isDefault() {
            return infoSet.isEmpty();
        }

        @Override
        public Codec.EncodedValue encode(Codec codec, Codec.Context context) {
            List<Codec.EncodedValue> encodedValues = infoSet.stream()
                    .sorted(Comparator.comparing(Info::fullyQualifiedName))
                    .map(info -> {
                        int index;
                        if (info instanceof TypeInfo) index = -1;
                        else {
                            Codec.TypeAndSorted tas = context.currentType();
                            if (info instanceof MethodInfo methodInfo) {
                                if (methodInfo.isConstructor()) {
                                    index = tas.constructorIndex(methodInfo);
                                } else {
                                    index = tas.methodIndex(methodInfo);
                                }
                            } else if (info instanceof FieldInfo fieldInfo) index = tas.fieldIndex(fieldInfo);
                            else throw new UnsupportedOperationException();
                        }
                        return codec.encodeInfoInContext(context, info, "" + index);
                    }).toList();
            return codec.encodeList(context, encodedValues);
        }

        public static SetOfInfo from(Codec codec, Codec.Context context, Codec.EncodedValue encodedList) {
            List<Codec.EncodedValue> encodedValues = codec.decodeList(context, encodedList);
            Set<Info> set = encodedValues.stream().map(e -> codec.decodeInfoInContext(context, e))
                    .collect(Collectors.toUnmodifiableSet());
            return new SetOfInfoImpl(set);
        }

        // carryOnRewire (e.g. PART_OF_CONSTRUCTION): re-point each Info through the infoMap, dispatching by kind.
        @Override
        public Value rewire(InfoMapView infoMap) {
            return new SetOfInfoImpl(infoSet.stream().<Info>map(i -> switch (i) {
                case TypeInfo t -> infoMap.typeInfo(t);
                case MethodInfo m -> infoMap.methodInfo(m);
                case FieldInfo f -> infoMap.fieldInfo(f);
                case ParameterInfo p -> infoMap.parameterInfo(p);
                default -> throw new UnsupportedOperationException();
            }).collect(Collectors.toUnmodifiableSet()));
        }
    }

    static {
        decoderMap.put(SetOfInfoImpl.class, (di, ev) -> SetOfInfoImpl.from(di.codec(), di.context(), ev));
    }

    public record VariableToTypeInfoSetImpl(
            Map<Variable, Set<TypeInfo>> variableToTypeInfoSet) implements Value.VariableToTypeInfoSet {
        public static final VariableToTypeInfoSet EMPTY = new VariableToTypeInfoSetImpl(Map.of());

        @Override
        public boolean isDefault() {
            return variableToTypeInfoSet.isEmpty();
        }

        @Override
        public Codec.EncodedValue encode(Codec codec, Codec.Context context) {
            // NOT encodeMap: a JSON object cannot carry non-string keys, and a compound variable
            // encodes as a LIST — the map form produced syntactically invalid JSON (task #34,
            // checkpoint decode asymmetry). Sorted list of [variable, [typeFqn...]] pairs instead.
            List<Codec.EncodedValue> pairs = variableToTypeInfoSet.entrySet().stream()
                    .sorted(Map.Entry.comparingByKey(Comparator.comparing(Variable::fullyQualifiedName)))
                    .map(e -> codec.encodeList(context, List.of(
                            codec.encodeVariable(context, e.getKey()),
                            // each type as an Info, as the decoder reads it: written as its name, it came back as
                            // null, and the whole results file was dropped (fernflower: 55 of 229 checkpoint files)
                            codec.encodeList(context, e.getValue().stream()
                                    .sorted(Comparator.comparing(TypeInfo::fullyQualifiedName))
                                    .map(info -> codec.encodeInfoOutOfContext(context, info))
                                    .toList()))))
                    .toList();
            return codec.encodeList(context, pairs);
        }

        public static VariableToTypeInfoSet from(Codec codec, Codec.Context context, Codec.EncodedValue encodedValue) {
            Map<Variable, Set<TypeInfo>> decoded = new HashMap<>();
            if (codec.isList(encodedValue)) {
                for (Codec.EncodedValue pairEv : codec.decodeList(context, encodedValue)) {
                    List<Codec.EncodedValue> pair = codec.decodeList(context, pairEv);
                    Variable variable = codec.decodeVariable(context, pair.getFirst());
                    Set<TypeInfo> set = codec.decodeList(context, pair.get(1)).stream()
                            .map(ev -> decodeType(codec, context, ev))
                            .collect(Collectors.toUnmodifiableSet());
                    decoded.put(variable, set);
                }
            } else {
                // legacy map form (string-keyed variables only; pre-task-#34 files)
                Map<Codec.EncodedValue, Codec.EncodedValue> map = codec.decodeMap(context, encodedValue);
                for (Map.Entry<Codec.EncodedValue, Codec.EncodedValue> e : map.entrySet()) {
                    decoded.put(codec.decodeVariable(context, e.getKey()),
                            codec.decodeList(context, e.getValue()).stream()
                                    .map(ev -> decodeType(codec, context, ev))
                                    .collect(Collectors.toUnmodifiableSet()));
                }
            }
            return new VariableToTypeInfoSetImpl(Map.copyOf(decoded));
        }

        /* a type, as an Info; a file written before 2026-11-12 has its name, which does not decode */
        private static TypeInfo decodeType(Codec codec, Codec.Context context, Codec.EncodedValue ev) {
            TypeInfo typeInfo = codec.isList(ev) ? (TypeInfo) codec.decodeInfoOutOfContext(context, ev) : null;
            if (typeInfo == null) {
                throw new UnsupportedOperationException("Cannot decode the type " + ev
                                                        + " (a name: results written before 2026-11-12)");
            }
            return typeInfo;
        }

        public String nice() {
            return variableToTypeInfoSet.entrySet().stream()
                    .map(e -> e.getKey() + "->" + e.getValue())
                    .sorted().collect(Collectors.joining(", "));
        }

        @Override
        public boolean overwriteAllowed(Value newValue) {
            VariableToTypeInfoSet other = (VariableToTypeInfoSet) newValue;
            for (Map.Entry<Variable, Set<TypeInfo>> entry : variableToTypeInfoSet.entrySet()) {
                Set<TypeInfo> otherSet = other.variableToTypeInfoSet().get(entry.getKey());
                if (otherSet == null || !otherSet.containsAll(entry.getValue())) return false;
            }
            return true;
        }

        // carryOnRewire (DOWNCAST_PARAMETER): re-point each variable key and each TypeInfo value through the infoMap.
        @Override
        public Value rewire(InfoMapView infoMap) {
            Map<Variable, Set<TypeInfo>> rewired = new HashMap<>();
            variableToTypeInfoSet.forEach((v, ts) -> rewired.put(v.rewire(infoMap),
                    ts.stream().map(infoMap::typeInfo).collect(Collectors.toUnmodifiableSet())));
            return new VariableToTypeInfoSetImpl(Map.copyOf(rewired));
        }
    }

    static {
        decoderMap.put(VariableToTypeInfoSetImpl.class, (di, ev) -> VariableToTypeInfoSetImpl.from(di.codec(), di.context(), ev));
    }


    public record SetOfTypeInfoImpl(Set<TypeInfo> typeInfoSet) implements SetOfTypeInfo {
        // sorted: a set's own order follows hash codes and insertion, which two equal sets need not share (the rewire
        // driver's oracle compares the descriptions of a warm and a cold prep)
        @Override
        public String toString() {
            return "SetOfTypeInfoImpl[typeInfoSet=[" + typeInfoSet.stream().map(Object::toString).sorted().collect(Collectors.joining(", ")) + "]]";
        }

        public static final SetOfTypeInfo EMPTY = new SetOfTypeInfoImpl(Set.of());

        @Override
        public boolean isDefault() {
            return typeInfoSet.isEmpty();
        }

        /*
         A primary type by its name, as always; any other out of context. In context, a nested type was written as
         "S<name>()", with no index and no enclosing type, which cannot be read back (guava: 170 types' results lost,
         2026-11-12). The reader takes both forms.
         */
        @Override
        public Codec.EncodedValue encode(Codec codec, Codec.Context context) {
            List<Codec.EncodedValue> encodedValues = typeInfoSet.stream()
                    .sorted(Comparator.comparing(TypeInfo::fullyQualifiedName))
                    .map(info -> info.isPrimaryType() ? codec.encodeInfoInContext(context, info, "")
                            : codec.encodeInfoOutOfContext(context, info)).toList();
            return codec.encodeList(context, encodedValues);
        }

        public static SetOfTypeInfo from(Codec codec, Codec.Context context, Codec.EncodedValue encodedList) {
            List<Codec.EncodedValue> encodedValues = codec.decodeList(context, encodedList);
            Set<TypeInfo> set = encodedValues.stream().map(e -> (TypeInfo) (codec.isList(e)
                            ? codec.decodeInfoOutOfContext(context, e) : codec.decodeInfoInContext(context, e)))
                    .collect(Collectors.toUnmodifiableSet());
            return new SetOfTypeInfoImpl(set);
        }

        public String nice() {
            return typeInfoSet.stream().map(Object::toString).sorted().collect(Collectors.joining(", "));
        }

        // carryOnRewire: re-point each TypeInfo through the infoMap.
        @Override
        public Value rewire(InfoMapView infoMap) {
            return new SetOfTypeInfoImpl(typeInfoSet.stream().map(infoMap::typeInfo)
                    .collect(Collectors.toUnmodifiableSet()));
        }

        @Override
        public boolean overwriteAllowed(Value newValue) {
            // must be smaller
            return ((SetOfTypeInfo) newValue).typeInfoSet().containsAll(typeInfoSet);
        }
    }

    static {
        decoderMap.put(SetOfTypeInfoImpl.class, (di, ev) -> SetOfTypeInfoImpl.from(di.codec(), di.context(), ev));
    }

    /**
     * Display data, computed only when a run asks for it: not encoded, so neither a checkpoint nor a fingerprint
     * carries it, and a resumed run has none for what it did not recompute.
     */
    public record CulpritImpl(List<Step> steps) implements Culprit {
        public static final Culprit EMPTY = new CulpritImpl(List.of());

        public CulpritImpl {
            steps = List.copyOf(steps);
        }

        @Override
        public boolean isDefault() {
            return steps.isEmpty();
        }

        @Override
        public Codec.EncodedValue encode(Codec codec, Codec.Context context) {
            return null;
        }

        @Override
        public Value rewire(InfoMapView infoMap) {
            return this; // never carried: the culprit properties do not opt into carryOnRewire
        }

        @Override
        public String toString() {
            return steps.stream().map(s -> s.line() + ":" + s.column() + " " + s.text())
                    .collect(Collectors.joining(" <- "));
        }
    }


    public static class SetOfMethodInfoImpl implements SetOfMethodInfo {
        public static final SetOfMethodInfo EMPTY = new SetOfMethodInfoImpl(Set.of());

        private final Set<MethodInfo> methodInfoSet;

        public SetOfMethodInfoImpl() {
            this.methodInfoSet = new HashSet<>();
        }

        private SetOfMethodInfoImpl(Set<MethodInfo> set) {
            this.methodInfoSet = set;
        }

        @Override
        public Iterable<MethodInfo> methodInfoSet() {
            return methodInfoSet;
        }

        @Override
        public boolean isEmpty() {
            return methodInfoSet.isEmpty();
        }

        @Override
        public boolean isDefault() {
            return methodInfoSet.isEmpty();
        }

        @Override
        public Codec.EncodedValue encode(Codec codec, Codec.Context context) {
            List<Codec.EncodedValue> encodedValues = methodInfoSet.stream()
                    .sorted(Comparator.comparing(MethodInfo::fullyQualifiedName))
                    .map(mi -> codec.encodeMethodInfo(context, mi)).toList();
            return codec.encodeList(context, encodedValues);
        }

        // a decoded set is a registry like any other (#30): prep's addImplementation adds to it when the decoded
        // hint landed on a type the project also defines in source, so it must be mutable like the rest
        public static SetOfMethodInfo from(Codec codec, Codec.Context context, Codec.EncodedValue encodedList) {
            List<Codec.EncodedValue> encodedValues = codec.decodeList(context, encodedList);
            Set<MethodInfo> set = encodedValues.stream().map(e -> codec.decodeMethodInfo(context, e))
                    .collect(Collectors.toCollection(HashSet::new));
            return new SetOfMethodInfoImpl(set);
        }

        public String nice() {
            return methodInfoSet.stream().map(Object::toString).sorted().collect(Collectors.joining(", "));
        }

        // sorted, as SetOfInfoImpl: the rewire driver's oracle compares the descriptions of a warm and a cold prep,
        // and IMPLEMENTATIONS is prep's (intrinsic) since 8b4137062; the default printed the object's identity
        @Override
        public String toString() {
            return "SetOfMethodInfoImpl[methodInfoSet=[" + nice() + "]]";
        }

        /*
        Replace rather than insert: MethodInfo equality is structural (fqn + source set), so a rewired method is
        equal to the object it replaces, and Set.add would keep the incumbent -- the stale one -- for ever. This set
        is a registry of the current implementations, and it is written from the implementation's side onto the
        abstract method, which lives upstream and is therefore never itself rewired.
         */
        @Override
        public boolean add(MethodInfo methodInfo) {
            boolean present = methodInfoSet.remove(methodInfo);
            methodInfoSet.add(methodInfo);
            return !present;
        }

        @Override
        public boolean remove(MethodInfo methodInfo) {
            return methodInfoSet.remove(methodInfo);
        }

        // carryOnRewire (IMPLEMENTATIONS): re-point each implementation method through the infoMap. Needed to carry
        // a stable type's analysis across a rewire; see docs/design/analysis-rewiring.md.
        @Override
        public Value rewire(InfoMapView infoMap) {
            return new SetOfMethodInfoImpl(methodInfoSet.stream()
                    .map(infoMap::methodInfo).collect(Collectors.toCollection(HashSet::new)));
        }
    }

    static {
        decoderMap.put(SetOfMethodInfoImpl.class, (di, ev) -> SetOfMethodInfoImpl.from(di.codec(), di.context(), ev));
    }
}
