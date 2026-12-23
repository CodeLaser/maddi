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

package io.codelaser.maddi.cst.io;

import java.io.IOException;
import java.io.StringWriter;
import java.io.Writer;
import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.parsers.json.Node;
import org.parsers.json.ast.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.codelaser.maddi.cst.api.analysis.Codec;
import io.codelaser.maddi.cst.api.analysis.Property;
import io.codelaser.maddi.cst.api.analysis.PropertyValueMap;
import io.codelaser.maddi.cst.api.analysis.Value;
import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.info.*;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.type.NamedType;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.type.Wildcard;
import io.codelaser.maddi.cst.api.variable.*;
import io.codelaser.maddi.cst.impl.analysis.PropertyImpl;

public class CodecImpl implements Codec {
    private static final Logger LOGGER = LoggerFactory.getLogger(CodecImpl.class);

    private static final Pattern FIELD_NAME_PATTERN = Pattern.compile("(.+)\\.([^.]+)");
    /**
     * {@code name(index)}, and for a method or constructor optionally {@code name(index,p1,p2)} — the erased
     * parameter types, which is the only thing that tells two overloads apart when the index is stale. Optional, so
     * every token written before it existed still decodes; see {@link #decodeMethodInfo}. When two methods share those
     * too, {@code name(index,p1,p2:r)}, with the return type; {@code name(index,:r)} without parameters.
     */
    private static final Pattern NAME_INDEX_PATTERN = Pattern.compile("(.+)\\((\\d+)(?:,([^)]*))?\\)");
    private static final Pattern NUM_PATTERN = Pattern.compile("-?\\.?[0-9]+");
    private final DecoderProvider decoderProvider;
    private final TypeProvider typeProvider;
    private final PropertyProvider propertyProvider;
    private final Runtime runtime;
    private final SourceSet sourceSetOfRequest;

    public CodecImpl(Runtime runtime,
                     PropertyProvider propertyProvider,
                     DecoderProvider decoderProvider,
                     TypeProvider typeProvider,
                     SourceSet sourceSetOfRequest) {
        this.decoderProvider = decoderProvider;
        this.typeProvider = typeProvider;
        this.propertyProvider = propertyProvider;
        this.runtime = runtime;
        this.sourceSetOfRequest = sourceSetOfRequest;
    }

    public static String potentiallyUnquote(String s) {
        if (!s.isEmpty() && s.charAt(0) == '"') return unquote(s);
        return s;
    }

    public static String quote(String s) {
        // escape backslashes first, then double quotes, so the result is valid JSON even for strings that
        // contain '\' or end in '\' (which previously produced an unterminated string literal)
        String escaped = s.replace("\\", "\\\\").replace("\"", "\\\"");
        return "\"" + escapeControlCharacters(escaped) + "\"";
    }

    /*
     A control character (below U+0020) is not allowed raw in a JSON string, and the parser refuses the whole file:
     guava's "\0" (SetGenerators) and "\r" (LineBufferTest) string constants lost their types' stored analysis
     (CodeLaser/maddi-mod#110). Written as \\uXXXX. Every other character is written as before, so a file that could be
     read stays byte-identical.
     */
    private static String escapeControlCharacters(String s) {
        int i = 0;
        while (i < s.length() && s.charAt(i) >= 0x20) i++;
        if (i == s.length()) return s;
        StringBuilder sb = new StringBuilder(s.length() + 8);
        sb.append(s, 0, i);
        for (; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
            else sb.append(c);
        }
        return sb.toString();
    }

    private static String quoteNumber(String s) {
        if (NUM_PATTERN.matcher(s).matches()) return quote(s);
        return s;
    }

    // the value of four hex digits at 'from', or -1
    private static int parseHex4(String s, int from) {
        int v = 0;
        for (int k = from; k < from + 4; k++) {
            int d = Character.digit(s.charAt(k), 16);
            if (d < 0) return -1;
            v = v * 16 + d;
        }
        return v;
    }

    public static String unquote(String s) {
        String body = s.substring(1, s.length() - 1);
        if (body.indexOf('\\') < 0) return body; // fast path: no escapes
        // exact inverse of quote(): a backslash escapes the following '\' or '"', or starts the \\uXXXX of a control
        // character; any other backslash is passed through unchanged (we never emit other escapes, and must not
        // corrupt e.g. a literal '\n')
        StringBuilder sb = new StringBuilder(body.length());
        int i = 0;
        while (i < body.length()) {
            char c = body.charAt(i);
            if (c == '\\' && i + 1 < body.length()) {
                char next = body.charAt(i + 1);
                if (next == '\\' || next == '"') {
                    sb.append(next);
                    i += 2;
                    continue;
                }
                if (next == 'u' && i + 6 <= body.length()) {
                    int code = parseHex4(body, i + 2);
                    if (code >= 0 && code < 0x20) {
                        sb.append((char) code);
                        i += 6;
                        continue;
                    }
                }
            }
            sb.append(c);
            i++;
        }
        return sb.toString();
    }

    /*
     A type the source set of the request cannot resolve, which the type being decoded may still name: a test type's
     analysis refers to a test-only library (guava's StreamsTest to Truth's IntStreamSubject), and the restore asks
     for the main sources. Null here; a codec that can load types resolves it in that type's own source set
     (CodeLaser/maddi-mod#110).
     */
    protected TypeInfo typeOutsideSourceSetOfRequest(Context context, String fullyQualifiedName) {
        return null;
    }

    // checkpoint-restore mode (task #34): when true, decode skips properties that already carry a value
    // instead of tripping the write-once set. Override in a restore codec; default is strict.
    protected boolean skipExistingValues() {
        return false;
    }

    @Override
    public void decode(Context context,
                       PropertyValueMap pvm,
                       Stream<EncodedPropertyValue> encodedPropertyValueStream) {
        encodedPropertyValueStream.map(epv -> {
            String key = epv.key();
            Property property = propertyProvider.get(key);
            assert property != null : "Have no property object for key " + key;
            Class<? extends Value> clazz = property.classOfValue();
            BiFunction<DI, EncodedValue, Value> decoder = decoderProvider.decoder(clazz);
            D d = (D) epv.encodedValue();
            Value value = decoder.apply(new DII(this, context), d);
            return new PropertyValue(property, value);
        }).forEach(pv -> {
            // checkpoint-restore mode (task #34): values already present (recomputed, e.g. by prep) win;
            // the decode fills the gaps. Generalizes the GET_SET_FIELD special case below.
            if (skipExistingValues() && pvm.haveAnalyzedValueFor(pv.property())) return;
            // the GET_SET_FIELD property can already be set (by GetSetUtil) at byte-code loading
            if (!pv.property().equals(PropertyImpl.GET_SET_FIELD) || !pvm.haveAnalyzedValueFor(PropertyImpl.GET_SET_FIELD)) {
                try {
                    pvm.set(pv.property(), pv.value());
                } catch (IllegalArgumentException iae) {
                    // ⛔ A COLLISION IS A DECODER PROBLEM, NOT A REASON TO LOSE THE ARCHIVE. PropertyValueMap
                    // refuses to overwrite, and rightly so — but reaching this point means two encoded elements
                    // resolved onto ONE Info, which is exactly what a stale index does when the decoder's view of
                    // a type differs from the encoder's (see decodeSubType). Raw, it aborts the whole jar and
                    // every hint in it; as a DecoderException it is what LoadAnalysisResults already handles:
                    // drop THIS element's hints, count them in skippedUnresolvableHints, name it in a warning.
                    // ⚠ The value is NOT overwritten either way: first writer wins, which is the same rule the
                    // checkpoint-restore branch above applies deliberately.
                    throw new DecoderException("cannot apply property '" + pv.property().key() + "': "
                                               + iae.getMessage());
                }
            }
        });
    }

    @Override
    public boolean decodeBoolean(Context context, EncodedValue encodedValue) {
        if (encodedValue instanceof D(Node s) && s instanceof Literal l) {
            return "true".equals(l.getSource());
        } else throw new UnsupportedOperationException();
    }

    private MethodInfo decodeConstructor(TypeAndSorted typeAndSorted, String fqnNameIndex) {
        Matcher m = NAME_INDEX_PATTERN.matcher(fqnNameIndex);
        if (m.matches()) {
            int index = Integer.parseInt(m.group(2));
            String parameters = m.group(3);
            List<MethodInfo> sorted = reinspectIfNeeded(typeAndSorted.typeInfo(), typeAndSorted.sortedConstructors(),
                    index, ti -> ti.constructors().stream()
                            .sorted(Comparator.comparing(MethodInfo::fullyQualifiedName)).toList());
            // The index alone used to decide, which a new JDK's inserted constructor turns into a silent mismatch
            // (BigDecimal on JDK 27 with the JDK-26 hints). A token carrying parameter types is checked against
            // them, and resolved by them when the index is stale.
            if (parameters != null) {
                if (index < sorted.size() && parameterTypes(sorted.get(index)).equals(parameters)) {
                    return sorted.get(index);
                }
                for (MethodInfo constructor : sorted) {
                    if (parameterTypes(constructor).equals(parameters)) return constructor;
                }
                throw new DecoderException("constructor <init>(" + parameters + ") not found in "
                                           + typeAndSorted.typeInfo() + "; has " + sorted.size() + " constructor(s)");
            }
            if (index >= sorted.size()) {
                throw new DecoderException("constructor index " + index + " out of range; "
                                           + typeAndSorted.typeInfo() + " has " + sorted.size() + " constructor(s)");
            }
            MethodInfo methodInfo = sorted.get(index);
            // no types in the token: the current encoder writes them whenever there are any, so this is the
            // zero-argument constructor -- unless it is a token from before types were carried, which the index
            // alone must still resolve
            if (!methodInfo.parameters().isEmpty()) {
                for (MethodInfo constructor : sorted) {
                    if (constructor.parameters().isEmpty()) return constructor;
                }
            }
            assert methodInfo.isConstructor();
            return methodInfo;
        } else {
            throw new UnsupportedOperationException();
        }
    }

    /**
     * The lists in a {@link TypeAndSorted} are derived eagerly from the live type. Under the openjdk inspector a
     * referenced type may only be shallow-loaded (lazy member loading) at decode time, so those lists can be empty
     * even though the encoder -- which had the type fully inspected -- emitted a valid index. When the captured list
     * cannot satisfy the index, force the type to be fully inspected and re-derive the list; the caller then does a
     * final bounds check so a genuine mismatch fails with a clear {@link DecoderException} rather than an AIOOBE.
     */
    private <T> List<T> reinspectIfNeeded(TypeInfo typeInfo, List<T> captured, int index,
                                          Function<TypeInfo, List<T>> derive) {
        if (index < captured.size()) return captured;
        try {
            runtime.getFullyQualified(typeInfo.fullyQualifiedName(), false, sourceSetOfRequest);
        } catch (RuntimeException ignore) {
            // a runtime without on-demand loading (e.g. a synthetic test runtime): nothing more we can do here,
            // fall through to the (possibly still short) derived list and let the caller report the mismatch.
        }
        return derive.apply(typeInfo);
    }

    @Override
    public Expression decodeExpression(Context context, EncodedValue value) {
        return new ExpressionCodec(runtime, this, context).decodeExpression(value);
    }

    @Override
    public FieldInfo decodeFieldInfo(TypeAndSorted typeAndSorted, EncodedValue ev) {
        String s = decodeString(null, ev);
        return decodeFieldInfo(typeAndSorted, s.substring(1));
    }

    private FieldInfo decodeFieldInfo(TypeAndSorted typeAndSorted, String nameIndex) {
        Matcher m = NAME_INDEX_PATTERN.matcher(nameIndex);
        if (m.matches()) {
            String name = m.group(1);
            int index = Integer.parseInt(m.group(2));
            List<FieldInfo> sorted = reinspectIfNeeded(typeAndSorted.typeInfo(), typeAndSorted.sortedFields(),
                    index, ti -> ti.fields().stream().sorted(Comparator.comparing(FieldInfo::name)).toList());
            // Fast path: the encoded index still points at the right field (its name matches). This holds whenever
            // the field set the decoder loaded matches what the encoder saw.
            if (index < sorted.size() && sorted.get(index).name().equals(name)) {
                return sorted.get(index);
            }
            // Index stale: the loaded field set differs from the encoder's (e.g. private fields present on one side
            // only, source vs bytecode). Field names are unique within a type, so resolve by name -- robust to the
            // field-set, and backward-compatible (the name has always been encoded).
            for (FieldInfo fieldInfo : sorted) {
                if (fieldInfo.name().equals(name)) return fieldInfo;
            }
            FieldInfo byName = typeAndSorted.typeInfo().getFieldByName(name, false);
            if (byName != null) return byName;
            throw new DecoderException("field '" + name + "' (index " + index + ") not found in "
                                       + typeAndSorted.typeInfo() + "; has " + sorted.size() + " field(s): "
                                       + sorted.stream().map(FieldInfo::name).toList());
        } else {
            Matcher m2 = FIELD_NAME_PATTERN.matcher(nameIndex);
            if (m2.matches()) {
                TypeInfo owner = runtime.getFullyQualified(m2.group(1), true, sourceSetOfRequest);
                return owner.getFieldByName(m2.group(2), true);
            } else {
                throw new UnsupportedOperationException();
            }
        }
    }

    @Override
    public Info decodeInfoInContext(Context context, EncodedValue ev) {
        if (ev instanceof D(Node s) && s instanceof StringLiteral sl) {
            String source = unquote(sl.getSource());
            char type = source.charAt(0);
            String name = source.substring(1);
            return decodeInfoInContext(context, type, name);
        }
        throw new UnsupportedOperationException();
    }

    @Override
    public Info decodeInfoInContext(Context context, char type, String name) {
        return switch (type) {
            case 'F' -> decodeFieldInfo(context.currentType(), name);
            case 'C' -> decodeConstructor(context.currentType(), name);
            case 'M' -> decodeMethodInfo(context.currentType(), name);
            case 'T' -> typeProvider.get(name);
            case 'S' -> decodeSubType(context.currentType(), name);
            case 'A' -> decodeLocalType(context.currentType(), name);
            case 'P' -> decodeParameterInfo(context.currentMethod(), name);
            default -> throw new UnsupportedOperationException();
        };
    }

    /*
     A local type (anonymous, local class, lambda) in context, as WriteAnalysisResults names it: its simple name and
     its position in the enclosing type's localTypes. Both must agree, or the type is not resolvable, and says so.
     There is no fallback by name alone: anonymous classes and lambdas are numbered in source order, so after an edit
     that removes one, the next one carries the removed one's name, and a match by name would apply its values to
     another type. The same source and the same transform give the same list.
     */
    private final Map<TypeInfo, List<TypeInfo>> localTypesCache = new IdentityHashMap<>();

    private TypeInfo decodeLocalType(TypeAndSorted typeAndSorted, String nameIndex) {
        Matcher m = NAME_INDEX_PATTERN.matcher(nameIndex);
        if (!m.matches()) throw new DecoderException("local type '" + nameIndex + "' has no index");
        if (typeAndSorted == null) {
            throw new DecoderException("no current type while decoding local type '" + nameIndex + "'");
        }
        String name = m.group(1);
        int index = Integer.parseInt(m.group(2));
        List<TypeInfo> locals = localTypesCache.computeIfAbsent(typeAndSorted.typeInfo(),
                _ -> localTypes(typeAndSorted));
        if (index < locals.size() && locals.get(index).simpleName().equals(name)) return locals.get(index);
        throw new DecoderException("local type '" + nameIndex + "' not found in " + typeAndSorted.typeInfo() + ": "
                                   + (index < locals.size() ? "place " + index + " holds '"
                                                              + locals.get(index).simpleName() + "'"
                                           : "only " + locals.size() + " local types"));
    }

    @Override
    public Info decodeInfoOutOfContext(Context context, EncodedValue encodedValue) {
        List<EncodedValue> list = decodeList(context, encodedValue);
        return decodeInfoOutOfContext(context, list);
    }

    public record DR(Info current, TypeAndSorted typeAndSorted) {
    }

    protected Info decodeInfoOutOfContext(Context context, List<EncodedValue> list) {
        Info current = null;
        TypeAndSorted tas = null;
        int pos = 0;
        for (EncodedValue ev : list) {
            if (ev instanceof D(Node s) && s instanceof StringLiteral sl) {
                String src = unquote(sl.getSource());
                char type = src.charAt(0);
                DR dr = decodeInfo(context, current, tas, type, src.substring(1), list, pos);
                current = dr.current;
                tas = dr.typeAndSorted;
                if (type != 'T' && type != 'S' && type != 'A' && type != 'M' && type != 'C' && type != 'U') {
                    break; // nothing can follow; in particular, we definitely want to stop after F and V (see linking)
                }
            } //else throw new UnsupportedOperationException();
            ++pos;
        }
        return current;
    }

    // FIXME we should return both TAS and the actual current
    // NOTE: is being overridden, and there the 'context' parameter is used
    protected DR decodeInfo(Context context, Info current, TypeAndSorted tas, char type, String name, List<EncodedValue> list, int pos) {
        return switch (type) {
            case 'F' -> new DR(decodeFieldInfo(tas, name), tas);
            case 'C' -> new DR(decodeConstructor(tas, name), tas);
            case 'M' -> new DR(decodeMethodInfo(tas, name), tas);
            case 'T' -> {
                TypeInfo typeInfo = typeProvider.get(name);
                if (typeInfo == null) typeInfo = typeOutsideSourceSetOfRequest(context, name);
                if (typeInfo == null) throw new UnsupportedOperationException("Unknown type " + name);
                yield new DR(typeInfo, new TypeAndSorted(typeInfo));
            }
            case 'S' -> {
                TypeInfo sub = decodeSubType(tas, name);
                yield new DR(sub, new TypeAndSorted(sub));
            }
            case 'A' -> {
                Matcher m = NAME_INDEX_PATTERN.matcher(name);
                List<TypeInfo> locals = localTypes(tas);
                int index = m.matches() ? Integer.parseInt(m.group(2)) : -1;
                if (index < 0 || index >= locals.size()) {
                    throw new UnsupportedOperationException("Cannot find the local type " + name + " in "
                                                            + tas.typeInfo());
                }
                TypeInfo local = locals.get(index);
                yield new DR(local, new TypeAndSorted(local));
            }
            case 'P' -> new DR(decodeParameterInfo((MethodInfo) current, name), tas);
            default -> throw new UnsupportedOperationException();
        };
    }

    @Override
    public int decodeInt(Context context, EncodedValue encodedValue) {
        if (encodedValue instanceof D(Node s) && s instanceof Literal l) {
            return Integer.parseInt(potentiallyUnquote(l.getSource()));
        } else throw new UnsupportedOperationException();
    }

    @Override
    public List<EncodedValue> decodeList(Context context, EncodedValue encodedValue) {
        List<EncodedValue> list = new LinkedList<>();
        if (encodedValue instanceof D(Node s) && s instanceof Array jo && jo.size() > 2) {
            for (int i = 1; i < jo.size(); i += 2) {
                list.add(new D(jo.get(i)));
            }
        }
        return list;
    }

    @Override
    public Map<EncodedValue, EncodedValue> decodeMap(Context context, EncodedValue encodedValue) {
        Map<EncodedValue, EncodedValue> map = new LinkedHashMap<>();
        if (encodedValue instanceof D(Node s) && s instanceof JSONObject jo && jo.size() > 2) {
            // kv pairs, starting with 1 unless empty
            for (int i = 1; i < jo.size(); i += 2) {
                if (jo.get(i) instanceof KeyValuePair kvp) {
                    map.put(new D(kvp.getFirst()), new D(kvp.get(2)));
                } else throw new UnsupportedOperationException();
            }
        }
        return map;
    }

    @Override
    public Map<EncodedValue, EncodedValue> decodeMapAsList(Context context, EncodedValue encodedValue) {
        Map<EncodedValue, EncodedValue> map = new LinkedHashMap<>();
        List<EncodedValue> list = decodeList(context, encodedValue);
        Iterator<EncodedValue> it = list.iterator();
        while (it.hasNext()) {
            EncodedValue key = it.next();
            if (!it.hasNext()) throw new UnsupportedOperationException();
            EncodedValue value = it.next();
            map.put(key, value);
        }
        return map;
    }

    private MethodInfo decodeMethodInfo(TypeAndSorted typeAndSorted, String nameIndex) {
        Matcher m = NAME_INDEX_PATTERN.matcher(nameIndex);
        if (m.matches()) {
            String name = m.group(1);
            int index = Integer.parseInt(m.group(2));
            List<MethodInfo> sorted = reinspectIfNeeded(typeAndSorted.typeInfo(), typeAndSorted.sortedMethods(),
                    index, ti -> ti.methods().stream()
                            .sorted(Comparator.comparing(MethodInfo::fullyQualifiedName)).toList());
            // Fast path: the encoded index still points at the right method -- its name matches, and so do its
            // parameter types when the token carries them. The name alone is not enough: a stale index can land IN
            // RANGE on a neighbouring overload of the same name (a new JDK inserting String.encodedLength shifted
            // String.getBytes(int,int,byte[],int) onto getBytes(String); 38 JDK-26 tokens misresolved on JDK 27).
            String types = m.group(3);
            int colon = types == null ? -1 : types.indexOf(':');
            String returnType = colon < 0 ? null : types.substring(colon + 1);
            String parameters = colon < 0 ? types : colon == 0 ? null : types.substring(0, colon);
            if (index < sorted.size() && sorted.get(index).name().equals(name)
                && (returnType == null || returnType.equals(typeName(sorted.get(index).returnType())))
                && (parameters != null ? parameterTypes(sorted.get(index)).equals(parameters)
                    : sorted.get(index).parameters().isEmpty() || !overloaded(sorted, name))) {
                return sorted.get(index);
            }
            // Index stale: the loaded method set differs from the encoder's -- e.g. a synthetic <clinit> or private
            // methods present on the bytecode side but not the source side. Resolve by name; a unique simple name
            // (the common case) resolves directly.
            List<MethodInfo> byName = sorted.stream().filter(mi -> mi.name().equals(name)).toList();
            if (byName.size() == 1) return byName.getFirst();
            // Two methods of one name and one parameter list: the return type decides, unless this side has only one
            if (returnType != null) {
                String wanted = parameters == null ? "" : parameters;
                List<MethodInfo> same = byName.stream().filter(mi -> parameterTypes(mi).equals(wanted)).toList();
                if (same.size() == 1) return same.getFirst();
                return same.stream().filter(mi -> returnType.equals(typeName(mi.returnType()))).findFirst()
                        .orElseThrow(() -> new DecoderException("method '" + name + "(" + wanted + ")' returning "
                                                                + returnType + " not found in " + typeAndSorted.typeInfo()
                                                                + "; " + same.size() + " with other return types"));
            }
            // Overloaded: only the erased parameter types tell them apart. A token written before they were carried
            // has none, and there is nothing to do but report it -- which is what a Kotlin stdlib contract for
            // `mapOf` hit, two overloads deep in a multifile part class.
            if (parameters != null) {
                for (MethodInfo mi : byName) {
                    if (parameterTypes(mi).equals(parameters)) return mi;
                }
                throw new DecoderException("method '" + name + "(" + parameters + ")' not found in "
                                           + typeAndSorted.typeInfo() + "; " + byName.size() + " other overload(s)");
            }
            // No types: the current encoder writes them whenever there are any, so this token names the
            // zero-argument overload. (Only a token from before types were carried can mean anything else, and
            // with a stale index on an overloaded name there was never a way to resolve that one.)
            List<MethodInfo> noArguments = byName.stream().filter(mi -> mi.parameters().isEmpty()).toList();
            if (noArguments.size() == 1) return noArguments.getFirst();
            if (byName.isEmpty()) {
                throw new DecoderException("method '" + name + "' (index " + index + ") not found in "
                                           + typeAndSorted.typeInfo() + "; has " + sorted.size() + " method(s)");
            }
            throw new DecoderException("ambiguous method '" + name + "' (" + byName.size()
                                       + " overloads) with a stale index " + index + " in "
                                       + typeAndSorted.typeInfo() + "; name+descriptor needed to disambiguate");
        } else throw new UnsupportedOperationException();
    }

    private static boolean overloaded(List<MethodInfo> methods, String name) {
        return methods.stream().filter(mi -> mi.name().equals(name)).limit(2).count() > 1;
    }

    /**
     * A method's erased parameter types, as its token carries them: {@code java.lang.Iterable,kotlin.Pair[]}.
     * Erased, because that is all both sides are sure to agree on -- a type parameter is written by its simple
     * name, and neither side sees the other's type arguments.
     */
    static String parameterTypes(MethodInfo methodInfo) {
        return methodInfo.parameters().stream().map(p -> typeName(p.parameterizedType())).collect(Collectors.joining(","));
    }

    private static String typeName(ParameterizedType pt) {
        String name = pt.typeInfo() != null ? pt.typeInfo().fullyQualifiedName()
                : pt.typeParameter() != null ? pt.typeParameter().simpleName() : "?";
        return name + "[]".repeat(pt.arrays());
    }

    /**
     * The inside of a method or constructor token: its index, and the erased parameter types.
     * <p>
     * ⛔ ALWAYS, NOT JUST FOR A NAME THE ENCODER SEES OVERLOADED. Whether two methods share a name is a property of
     * the DECODER's view, and the encoder cannot know it: `kotlin.collections.MapsKt__MapsKt.mapOf` is one method
     * in the bytecode the archive is built from, and two in the Kotlin front end's model of the same class. Writing
     * the types only when the encoder sees an overload is therefore exactly wrong for the case that needs them.
     * <p>
     * The return type too, for a method that shares its name and these types with another one of its type: the Kotlin
     * stdlib's {@code minOrThrow(Iterable)} exists for Double, for Float and generic. Without it, a stale index gave the
     * values of all three to the first. Both sides see such a pair, the class file having both.
     */
    private static String methodToken(String index, MethodInfo methodInfo, TypeAndSorted typeAndSorted) {
        String parameters = parameterTypes(methodInfo);
        boolean shared = !methodInfo.isConstructor() && typeAndSorted.sortedMethods().stream().anyMatch(mi ->
                mi != methodInfo && mi.name().equals(methodInfo.name()) && parameterTypes(mi).equals(parameters));
        String types = shared ? parameters + ":" + typeName(methodInfo.returnType()) : parameters;
        return types.isEmpty() ? index : index + "," + types;
    }

    private ParameterInfo decodeParameterInfo(MethodInfo methodInfo, String nameIndex) {
        Matcher m = NAME_INDEX_PATTERN.matcher(nameIndex);
        if (m.matches()) {
            int index = Integer.parseInt(m.group(2));
            if (index >= methodInfo.parameters().size()) {
                LOGGER.error("Method {} has {} parameters, looking for index {}",
                        methodInfo, methodInfo.parameters().size(), index);
                throw new DecoderException("parameter " + index + " of " + methodInfo + " does not exist");
            }
            return methodInfo.parameters().get(index);
        } else throw new UnsupportedOperationException();
    }

    @Override
    public Set<EncodedValue> decodeSet(Context context, EncodedValue encodedValue) {
        Set<EncodedValue> list = new LinkedHashSet<>();
        if (encodedValue instanceof D(Node s) && s instanceof Array jo && jo.size() > 2) {
            for (int i = 1; i < jo.size(); i += 2) {
                list.add(new D(jo.get(i)));
            }
        }
        return list;
    }

    protected ParameterizedType decodeSimpleType(Context context, StringLiteral sl) {
        String unquoted = unquote(sl.getSource());
        if (unquoted.isEmpty()) return null;
        char first = unquoted.charAt(0);
        String substring = unquoted.substring(1);
        return switch (first) {
            case 'X' -> runtime.parameterizedTypeNullConstant();
            case '?' -> runtime.parameterizedTypeWildcard();
            case 'T' -> {
                TypeInfo type = findTypeOrLocalType(context, substring);
                assert type != null : "Cannot find " + substring;
                yield type.asSimpleParameterizedType();
            }
            case 'M' -> {
                // method type parameter in current context
                int index = Integer.parseInt(substring);
                yield context.currentMethod().typeParameters().get(index).asParameterizedType();
            }
            case 'P' -> {
                // type parameter in current context
                int index = Integer.parseInt(substring);
                yield context.currentType().typeInfo().typeParameters().get(index).asParameterizedType();
            }
            default -> throw new UnsupportedOperationException("TODO: " + unquoted);
        };
    }

    @Override
    public String decodeString(Context context, EncodedValue encodedValue) {
        if (encodedValue instanceof D(Node s) && s instanceof StringLiteral l) {
            return unquote(l.getSource());
        } else {
            throw new UnsupportedOperationException();
        }
    }

    private TypeInfo decodeSubType(TypeAndSorted typeAndSorted, String nameIndex) {
        Matcher m = NAME_INDEX_PATTERN.matcher(nameIndex);
        if (m.matches()) {
            String name = m.group(1);
            int index = Integer.parseInt(m.group(2));
            if (typeAndSorted == null) {
                throw new DecoderException("no current type while decoding sub-type '" + nameIndex + "'");
            }
            List<TypeInfo> sorted = typeAndSorted.sortedSubTypes();
            // Fast path: the encoded index still points at the right sub-type (its name matches). This holds
            // whenever the sub-type set the decoder loaded matches what the encoder saw.
            if (index < sorted.size() && sorted.get(index).simpleName().equals(name)) {
                return sorted.get(index);
            }
            // ⛔⛔ INDEX STALE, AND THIS USED TO BE TWO DEFECTS AT ONCE — the only one of the five decoders that
            // did not follow the rule its siblings follow (decodeFieldInfo, decodeMethodInfo, decodeConstructor,
            // decodeParameterInfo all bounds-check and fall back to the name):
            //   1. out of range threw a raw ArrayIndexOutOfBoundsException, which LoadAnalysisResults' tolerance
            //      does not catch — it catches DecoderException — so ONE unresolvable nested type aborted the
            //      WHOLE archive, and with it every analysis hint in it;
            //   2. in range but shifted returned the WRONG sub-type, because the name was only checked by an
            //      `assert`. With assertions off — every production run — that is a silent wrong answer.
            // ⚠ THE CASE IS REAL AND NOT EXOTIC: the archive is encoded against the JDK the encoder ran on, and a
            // parse that uses the corpus's own `javac --release` sees a DIFFERENT JDK API, so a platform type's
            // nested-type list is a different list. Measured on Apache Pulsar 5.0.0-M1 (--release 17, maddi on
            // JDK 26): "Index 0 out of bounds for length 0" out of maddi-aapi-archive.
            // ⇒ Sub-type simple names are unique within their enclosing type (javac requires it), so resolving by
            // name is exact, and it is backward-compatible: the name has always been encoded.
            for (TypeInfo subType : sorted) {
                if (subType.simpleName().equals(name)) return subType;
            }
            // Genuinely absent from this parse. A DecoderException is the contract LoadAnalysisResults already
            // implements: it drops THIS element's hints, counts it in skippedUnresolvableHints, names it in a
            // warning, and lets the rest of the archive load.
            throw new DecoderException("sub-type '" + name + "' (encoded index " + index + ") does not exist in "
                                       + typeAndSorted.typeInfo() + ", which has " + sorted.size()
                                       + " sub-type(s) " + sorted.stream().map(TypeInfo::simpleName).toList()
                                       + "; the archive was encoded against a different shape of this type"
                                       + " (a different JDK release will do it)");
        } else {
            throw new UnsupportedOperationException();
        }
    }

    @Override
    public ParameterizedType decodeType(Context context, EncodedValue encodedValue) {
        if (encodedValue instanceof D(Node s) && s instanceof StringLiteral sl) {
            return decodeSimpleType(context, sl);
        }
        return decodeComplexType(context, decodeList(context, encodedValue));
    }

    protected ParameterizedType decodeComplexType(Context context, List<EncodedValue> list) {
        // list index 0: named type
        int i = 1;
        NamedType nt;
        if (list.getFirst() instanceof D(Node s) && s instanceof StringLiteral sl) {
            String fqn = unquote(sl.getSource());
            char first = fqn.charAt(0);
            if ('T' == first) {
                nt = findTypeOrLocalType(context, fqn.substring(1));
            } else if ('?' == first) {
                return runtime.parameterizedTypeWildcard();
            } else if ("X".equals(fqn)) {
                /*
                 ⛔ NEITHER A TYPE NOR A TYPE PARAMETER, YET MORE THAN THE SIMPLE "X". encodeType writes "X" for a type
                 with no type and no type parameter that is not the unbound wildcard: a wildcard whose bound is gone,
                 '? extends' over nothing. It takes the long form once the wildcard is written, ["X",0,[],"E"], and
                 that was read as a type parameter "M"/"P" plus an index: NumberFormatException on "" and the whole
                 file lost (hibernate-core's ParameterCollector, the type of a virtual field
                 List<SqmCaseSearched.WhenFragment<? extends ...>[]>). A bound over nothing bounds nothing: '?'.
                 */
                return runtime.parameterizedTypeWildcard();
            } else {
                int index = Integer.parseInt(fqn.substring(1));
                boolean ownerNotInContext = !(list.get(i) instanceof D(Node s1) && s1 instanceof NumberLiteral);
                if ('M' == first) {
                    MethodInfo owner = ownerNotInContext ? (MethodInfo) decodeOwnerOfTypeParameter(context, list.get(i))
                            : context.currentMethod();
                    nt = owner.typeParameters().get(index);
                } else if ('P' == first) {
                    TypeInfo owner = ownerNotInContext ? (TypeInfo) decodeOwnerOfTypeParameter(context, list.get(i))
                            : context.currentType().typeInfo();
                    nt = owner.typeParameters().get(index);
                } else throw new UnsupportedOperationException();
                if (ownerNotInContext) {
                    ++i;
                }
            }
        } else throw new UnsupportedOperationException();

        // list index 2: arrays
        int arrays;
        if (list.get(i) instanceof D(Node s1) && s1 instanceof NumberLiteral nl) {
            arrays = Integer.parseInt(nl.getSource());
        } else throw new UnsupportedOperationException();

        // list index 3: type parameters
        ++i;
        List<ParameterizedType> parameters = decodeList(context, list.get(i)).stream().map(ev -> decodeType(context, ev)).toList();

        // list index 4, optional: wildcard
        Wildcard wildCard;
        ++i;
        if (list.size() <= i) {
            wildCard = null;
        } else if (list.get(i) instanceof D(Node s2) && s2 instanceof StringLiteral sl2) {
            String src = unquote(sl2.getSource());
            wildCard = "E".equals(src) ? runtime.wildcardExtends() : runtime.wildcardSuper();
        } else throw new UnsupportedOperationException();

        // create
        if (nt instanceof TypeInfo ti) {
            return runtime.newParameterizedType(ti, arrays, wildCard, parameters);
        }
        if (nt instanceof TypeParameter tp) {
            return runtime.newParameterizedType(tp, arrays, wildCard);
        }
        throw new UnsupportedOperationException();
    }

    @Override
    public Variable decodeVariable(Context context, EncodedValue encodedValue) {
        List<EncodedValue> list = decodeList(context, encodedValue);
        assert !list.isEmpty();
        String s = decodeString(context, list.getFirst());
        return decodeVariable(context, s, list);
    }

    protected Variable decodeVariable(Context context, String s, List<EncodedValue> list) {
        return switch (s) {
            case "P" -> (ParameterInfo) this.decodeInfoOutOfContext(context, list.get(1));
            case "F" -> {
                FieldInfo fieldInfo = (FieldInfo) this.decodeInfoOutOfContext(context, list.get(1));
                if (list.size() == 2) {
                    yield runtime.newFieldReference(fieldInfo);
                }
                Expression scope = decodeExpression(context, list.get(2));
                yield runtime.newFieldReference(fieldInfo, scope, fieldInfo.type());
            }
            case "T" -> {
                TypeInfo typeInfo = (TypeInfo) this.decodeInfoOutOfContext(context, list.get(1));
                if (list.size() > 2) {
                    boolean writeSuper = decodeBoolean(context, list.get(2));
                    TypeInfo explicit = list.size() > 3
                            ? (TypeInfo) this.decodeInfoOutOfContext(context, list.get(3)) : null;
                    yield runtime.newThis(typeInfo.asParameterizedType(), explicit, writeSuper);
                }
                yield runtime.newThis(typeInfo.asParameterizedType());
            }
            case "L" -> {
                String name = decodeString(context, list.get(1));
                ParameterizedType type = decodeType(context, list.get(2));
                LocalVariable lv = runtime.newLocalVariable(name, type);
                // a local hiding one of an enclosing method (LocalVariable.shadowIndex)
                yield list.size() > 3 ? lv.withShadowIndex(decodeInt(context, list.get(3))) : lv;
            }
            case "D" -> {
                Expression a = decodeExpression(context, list.get(1));
                Expression i = decodeExpression(context, list.get(2));
                if (a instanceof VariableExpression ve) {
                    // explicitly mention the type, to allow for this[xxx] in StaticValues
                    yield runtime.newDependentVariable(ve, i, ve.parameterizedType());
                }
                yield runtime.newDependentVariable(a, i);
            }
            default -> throw new UnsupportedOperationException();
        };
    }

    @Override
    public EncodedValue encode(Context context,
                               Info info,
                               String index,
                               Stream<EncodedPropertyValue> encodedPropertyValueStream,
                               List<EncodedValue> subs) {
        String fqn = encodeInfoInContextToString(context, info, index);
        String pvStream = encodedPropertyValueStream
                .filter(epv -> epv.encodedValue() != null)
                .map(epv -> '"' + epv.key() + "\":" + ((E) epv.encodedValue()).s)
                .sorted()
                .collect(Collectors.joining(",", "{", "}"));
        if ("{}".equalsIgnoreCase(pvStream) && (subs == null || subs.stream().allMatch(Objects::isNull))) {
            // no data on this element and none on its members: nothing to write. An element WITHOUT data of
            // its own but WITH members that carry some is written: an interface computed mutable (the default,
            // so no type-level value) still has its methods' verdicts, and dropping the type dropped them --
            // Eclipse Collections' RichIterable and MutableList, 181 and 67 methods, silently absent from the
            // written results.
            return null;
        }
        String all = "\"name\": " + quote(fqn) + ", \"data\":" + pvStream;
        return new E(all, subs);
    }

    @Override
    public EncodedValue encodeBoolean(Context context, boolean value) {
        return new E(Boolean.toString(value));
    }

    @Override
    public EncodedValue encodeExpression(Context context, Expression expression) {
        return new ExpressionCodec(runtime, this, context).encodeExpression(expression);
    }

    @Override
    public EncodedValue encodeInfoInContext(Context context, Info info, String index) {
        return new E(quote(encodeInfoInContextToString(context, info, index)));
    }

    private String encodeInfoInContextToString(Context context, Info info, String index) {
        if (info instanceof TypeInfo typeInfo) {
            if (typeInfo.isPrimaryType()) {
                return "T" + typeInfo.fullyQualifiedName();
            }
            if (!isMemberType(typeInfo)) {
                // an anonymous, local or lambda type: the caller's index is its place in the enclosing type's
                // localTypes (WriteAnalysisResults, decodeLocalType)
                return "A" + typeInfo.simpleName() + "(" + index + ")";
            }
            return "S" + typeInfo.simpleName() + "(" + index + ")";
        }
        assert index != null && !index.isBlank();
        if (info instanceof MethodInfo methodInfo) {
            assert methodInfo.typeInfo() == context.currentType().typeInfo();
            // the caller's index, plus the parameter types when the name is overloaded: this is the site the
            // ARCHIVE goes through (WriteAnalysisResults.writeMethod), and an overload cannot survive a stale
            // index without them
            if (methodInfo.isConstructor()) {
                return "C" + MethodInfo.CONSTRUCTOR_NAME + "("
                       + methodToken(index, methodInfo, context.currentType()) + ")";
            }
            return "M" + methodInfo.name() + "("
                   + methodToken(index, methodInfo, context.currentType()) + ")";
        }
        if (info instanceof FieldInfo fieldInfo) {
            if (context.currentType().typeInfo() == fieldInfo.owner()) {
                return "F" + fieldInfo.name() + "(" + index + ")";
            }
            return "F" + fieldInfo.fullyQualifiedName();
        }
        if (info instanceof ParameterInfo pi) {
            assert context.currentMethod() == pi.methodInfo();
            return "P" + pi.name() + "(" + index + ")";
        }
        throw new UnsupportedOperationException();
    }

    @Override
    public EncodedValue encodeInfoOutOfContext(Context context, Info info) {
        return encodeList(context, encodeInfoOutOfContextStream(context,
                new TypeAndSorted(info.typeInfo()), info).toList());
    }

    // FIXME encoding is not correct, newBuilder should get values 7,8,9 instead of 0,1
    protected Stream<EncodedValue> encodeInfoOutOfContextStream(Context context, TypeAndSorted typeAndSorted, Info info) {
        String s;
        Stream<EncodedValue> prev;
        switch (info) {
            case TypeInfo typeInfo -> {
                if (typeInfo.isPrimaryType()) {
                    s = "T" + typeInfo.fullyQualifiedName();
                    prev = Stream.of();
                } else {
                    // the sub-type's index must be looked up among the ENCLOSING type's sub-types, not in the
                    // sub-type's own TypeAndSorted (which never contains itself); recurse with the enclosing TAS
                    TypeInfo enclosingType = typeInfo.compilationUnitOrEnclosingType().getRight();
                    TypeAndSorted enclosingTas = new TypeAndSorted(enclosingType);
                    if (enclosingTas.sortedSubTypes().contains(typeInfo)) {
                        int index = enclosingTas.subTypeIndex(typeInfo);
                        s = "S" + typeInfo.simpleName() + "(" + index + ")";
                    } else {
                        // an anonymous, local or lambda type: not a member, so by its place among the enclosing
                        // type's local types (localTypes); a link or an implementation names one often enough that
                        // leaving it out cost a stored analysis 23 values on fernflower (2026-11-12)
                        int index = localTypes(enclosingTas).indexOf(typeInfo);
                        if (index < 0) {
                            throw new UnsupportedOperationException("Cannot locate the local type " + typeInfo
                                                                    + " in " + enclosingType);
                        }
                        s = "A" + typeInfo.simpleName() + "(" + index + ")";
                    }
                    prev = encodeInfoOutOfContextStream(context, enclosingTas, enclosingType);
                }
            }
            case MethodInfo methodInfo -> {
                prev = encodeInfoOutOfContextStream(context, typeAndSorted, methodInfo.typeInfo());
                if (methodInfo.isConstructor()) {
                    s = "C" + MethodInfo.CONSTRUCTOR_NAME + "("
                        + methodToken("" + typeAndSorted.constructorIndex(methodInfo), methodInfo, typeAndSorted) + ")";
                } else {
                    s = "M" + methodInfo.name() + "("
                        + methodToken("" + typeAndSorted.methodIndex(methodInfo), methodInfo, typeAndSorted) + ")";
                }
            }
            case FieldInfo fieldInfo -> {
                prev = encodeInfoOutOfContextStream(context, typeAndSorted, fieldInfo.owner());
                int idx = typeAndSorted.fieldIndexOrNegative(fieldInfo);
                // A detached field — a virtual field (§…) the link engine created for a shallow/JDK type's hidden
                // content, never attached to its owner's fields() — has no index; identify it by its (deterministic)
                // name. The decoder already reserves the 'V' tag as a stop marker. See virtual-fields.md. (The
                // LinkCodec subclass additionally serialises the field type for round-trip; the base needs only a
                // deterministic key, since this path is encode-only for the analysisFingerprint.)
                s = idx >= 0 ? "F" + fieldInfo.name() + "(" + idx + ")" : "V" + fieldInfo.name();
            }
            case ParameterInfo pi -> {
                prev = encodeInfoOutOfContextStream(context, typeAndSorted, pi.methodInfo());
                s = "P" + pi.name() + "(" + pi.index() + ")";
            }
            case null, default -> throw new UnsupportedOperationException();
        }
        return Stream.concat(prev, Stream.of(encodeString(context, s)));
    }

    /**
     * The anonymous, local and lambda types declared in the bodies of a type's members, in a fixed order: the
     * constructors, the methods, then the field initializers, each as {@link TypeAndSorted} sorts them, each body in
     * visit order, the bodies of the types found included. Encoder and decoder build it from the same sources, so a
     * position in it names one type.
     */
    public static List<TypeInfo> localTypes(TypeInfo typeInfo) {
        return localTypes(new TypeAndSorted(typeInfo));
    }

    // a member type is among its enclosing type's sub-types; an anonymous, local or lambda type is not
    private static boolean isMemberType(TypeInfo typeInfo) {
        var cuOrEnclosing = typeInfo.compilationUnitOrEnclosingType();
        return cuOrEnclosing.isRight() && cuOrEnclosing.getRight().subTypes().contains(typeInfo);
    }

    protected static List<TypeInfo> localTypes(TypeAndSorted tas) {
        List<TypeInfo> list = new ArrayList<>();
        java.util.function.Predicate<io.codelaser.maddi.cst.api.element.Element> collect = e -> {
            switch (e) {
                case io.codelaser.maddi.cst.api.expression.ConstructorCall cc when cc.anonymousClass() != null ->
                        list.add(cc.anonymousClass());
                case io.codelaser.maddi.cst.api.expression.Lambda lambda -> list.add(lambda.methodInfo().typeInfo());
                case io.codelaser.maddi.cst.api.statement.LocalTypeDeclaration ltd -> list.add(ltd.typeInfo());
                default -> {
                }
            }
            return true;
        };
        for (MethodInfo mi : tas.sortedConstructors()) localTypes(mi, collect);
        for (MethodInfo mi : tas.sortedMethods()) localTypes(mi, collect);
        for (FieldInfo fi : tas.sortedFields()) {
            if (fi.initializer() != null && !fi.initializer().isEmpty()) fi.initializer().visit(collect);
        }
        // the bodies of the types found: a lambda in an anonymous class, an anonymous class in a lambda
        for (int i = 0; i < list.size(); i++) {
            TypeInfo local = list.get(i);
            local.constructorAndMethodStream().forEach(mi -> localTypes(mi, collect));
            for (FieldInfo fi : local.fields()) {
                if (fi.initializer() != null && !fi.initializer().isEmpty()) fi.initializer().visit(collect);
            }
        }
        return list.stream().distinct().toList();
    }

    /*
     A type by its fully qualified name; a local or anonymous one (Outer.2$method$Local) is not known by name to the
     type provider, so it is looked for among the local types of the primary type the name starts with.
     */
    protected TypeInfo findTypeOrLocalType(Context context, String fqn) {
        TypeInfo type;
        try {
            type = context.findType(typeProvider, fqn);
        } catch (RuntimeException e) {
            type = null;
        }
        if (type != null) return type;
        String[] parts = fqn.split("\\.");
        for (int n = parts.length - 1; n >= 1; n--) {
            TypeInfo primary;
            try {
                primary = typeProvider.get(String.join(".", Arrays.copyOf(parts, n)));
            } catch (RuntimeException e) {
                primary = null;
            }
            if (primary == null) continue;
            return primary.recursiveSubTypeStreamIncludingLocal()
                    .filter(t -> fqn.equals(t.fullyQualifiedName())).findFirst().orElse(null);
        }
        return null;
    }

    private static void localTypes(MethodInfo mi,
                                   java.util.function.Predicate<io.codelaser.maddi.cst.api.element.Element> collect) {
        if (mi.methodBody() != null) mi.methodBody().visit(collect);
    }

    @Override
    public EncodedValue encodeInt(Context context, int value) {
        return new E(Integer.toString(value));
    }

    @Override
    public EncodedValue encodeList(Context context, List<EncodedValue> encodedValues) {
        String e = encodedValues.stream().map(ev -> ((E) ev).s)
                .collect(Collectors.joining(",", "[", "]"));
        return new E(e);
    }

    @Override
    public EncodedValue encodeMap(Context context, Map<EncodedValue, EncodedValue> map) {
        String encoded = map.entrySet().stream()
                .map(e -> quoteNumber(((E) e.getKey()).s) + ":" + ((E) e.getValue()).s)
                .sorted()
                .collect(Collectors.joining(",", "{", "}"));
        return new E(encoded);
    }

    private record R(EncodedValue key, EncodedValue value) implements Comparable<R> {
        @Override
        public int compareTo(R o) {
            return ((E) key).s.compareTo(((E) o.key).s);
        }
    }

    @Override
    public EncodedValue encodeMapAsList(Context context, Map<EncodedValue, EncodedValue> map) {
        List<EncodedValue> list = map.entrySet().stream().map(e -> new R(e.getKey(), e.getValue()))
                .sorted().flatMap(r -> Stream.of(r.key, r.value)).toList();
        return encodeList(context, list);
    }

    /*
     The owner of a type parameter that is not the element being written, out of context: written in context, a
     nested type came out as "S<name>(null)" and a method of another type with that type's index, neither of which
     reads back (fernflower checkpoint, 2026-11-12). The reader takes both forms.
     */
    private EncodedValue encodeOwnerOfTypeParameter(Context context, TypeParameter typeParameter) {
        if (typeParameter.isMethodTypeParameter()) {
            MethodInfo methodInfo = typeParameter.getOwner().getRight();
            if (methodInfo.equals(context.currentMethod())) return null;
            return encodeInfoOutOfContext(context, methodInfo);
        }
        TypeInfo typeInfo = typeParameter.getOwner().getLeft();
        if (typeInfo.equals(context.currentType().typeInfo())) return null;
        return encodeInfoOutOfContext(context, typeInfo);
    }

    private Info decodeOwnerOfTypeParameter(Context context, EncodedValue encodedValue) {
        if (encodedValue instanceof D(Node s) && s instanceof Array) return decodeInfoOutOfContext(context, encodedValue);
        return decodeInfoInContext(context, encodedValue);
    }

    @Override
    public EncodedValue encodeSet(Context context, Set<EncodedValue> set) {
        String e = set.stream().map(ev -> ((E) ev).s).sorted()
                .collect(Collectors.joining(",", "[", "]"));
        return new E(e);
    }

    @Override
    public EncodedValue encodeString(Context context, String string) {
        return new E(quote(string));
    }

    @Override
    public EncodedValue encodeType(Context context, ParameterizedType type) {
        if (type == null) return encodeString(context, "");
        String s0;
        if (type.typeInfo() != null) {
            s0 = "T" + type.typeInfo().fullyQualifiedName();
        } else if (type.typeParameter() != null) {
            s0 = (type.typeParameter().isMethodTypeParameter() ? "M" : "P") + type.typeParameter().getIndex();
        } else {
            s0 = type.isUnboundWildcard() ? "?" : "X";
        }
        EncodedValue e0 = encodeString(context, s0);
        EncodedValue e1 = type.isTypeParameter() ? encodeOwnerOfTypeParameter(context, type.typeParameter()) : null;
        if (type.arrays() == 0 && type.parameters().isEmpty()
            && e1 == null && (type.wildcard() == null || type.wildcard().isUnbound())) {
            return e0;
        }
        EncodedValue e2 = encodeInt(context, type.arrays());
        EncodedValue e3 = encodeList(context, type.parameters().stream().map(p -> encodeType(context, p)).toList());
        EncodedValue e4 = encodeWildcard(context, type.wildcard());
        return encodeList(context, Stream.concat(Stream.concat(Stream.concat(
                Stream.concat(Stream.of(e0), Stream.ofNullable(e1)), Stream.of(e2)), Stream.of(e3)), Stream.ofNullable(e4)).toList());
    }

    @Override
    public EncodedValue encodeMethodInfo(Context context, MethodInfo mi) {
        return encodeInfoOutOfContext(context, mi);
    }

    @Override
    public MethodInfo decodeMethodInfo(Context context, EncodedValue e) {
        return (MethodInfo) decodeInfoOutOfContext(context, e);
    }

    @Override
    public EncodedValue encodeVariable(Context context, Variable variable) {
        return switch (variable) {
            case ParameterInfo pi ->
                    encodeList(context, List.of(encodeString(context, "P"), encodeInfoOutOfContext(context, pi)));
            case FieldReference fr -> {
                EncodedValue f = encodeString(context, "F");
                EncodedValue encodedFieldInfo = encodeInfoOutOfContext(context, fr.fieldInfo());
                if (fr.isDefaultScope() || isPlainThisScope(fr)) {
                    yield encodeList(context, List.of(f, encodedFieldInfo));
                }
                yield encodeList(context, List.of(f, encodedFieldInfo, encodeExpression(context, fr.scope())));
            }
            case This thisVar -> {
                // 'super' and 'X.this' are This variables too: their flags travel as optional entries, so that a
                // restored 'super*.§m' is not 'this*.§m' (an old file has two entries and reads as plain 'this')
                List<EncodedValue> list = new ArrayList<>(List.of(encodeString(context, "T"),
                        encodeInfoOutOfContext(context, thisVar.typeInfo())));
                if (thisVar.writeSuper() || thisVar.explicitlyWriteType() != null) {
                    list.add(encodeBoolean(context, thisVar.writeSuper()));
                    if (thisVar.explicitlyWriteType() != null) {
                        list.add(encodeInfoOutOfContext(context, thisVar.explicitlyWriteType()));
                    }
                }
                yield encodeList(context, list);
            }
            case LocalVariable lv -> encodeList(context, lv.shadowIndex() == 0
                    ? List.of(encodeString(context, "L"), encodeString(context, lv.simpleName()),
                    encodeType(context, lv.parameterizedType()))
                    : List.of(encodeString(context, "L"), encodeString(context, lv.simpleName()),
                    encodeType(context, lv.parameterizedType()), encodeInt(context, lv.shadowIndex())));
            case DependentVariable dv -> encodeList(context, List.of(encodeString(context, "D"),
                    encodeExpression(context, dv.arrayExpression()), encodeExpression(context, dv.indexExpression())));
            default -> throw new UnsupportedOperationException("No codec for the variable "
                                                               + variable.getClass().getSimpleName() + " " + variable);
        };
    }

    /*
     An explicit 'this.x' is the same variable as a plain 'x' (equal, interned interchangeably), so it is written the
     same way: which of the two instances survives must not decide the output (CodeLaser/maddi-mod#103,
     SSAConstructorSparseEx.processExprent printed 'this.phi' in one analysis, 'phi' in the next). Only the 'this'
     of the field's own type without 'super' or an explicit outer type: anything else keeps its scope.
     */
    private static boolean isPlainThisScope(FieldReference fr) {
        return !fr.isStatic()
               && fr.scope() instanceof VariableExpression ve
               && ve.variable() instanceof This thisVar
               && !thisVar.writeSuper()
               && thisVar.explicitlyWriteType() == null
               && thisVar.typeInfo().equals(fr.fieldInfo().owner());
    }

    private EncodedValue encodeWildcard(Context context, Wildcard wildcard) {
        if (wildcard == null || wildcard.isUnbound()) return null;
        String s;
        if (wildcard.isExtends()) s = "E";
        else if (wildcard.isSuper()) s = "S";
        else throw new UnsupportedOperationException();
        return encodeString(context, s);
    }


    @Override
    public boolean isList(EncodedValue encodedValue) {
        if (encodedValue instanceof D(Node s)) {
            return s instanceof Array;
        }
        throw new UnsupportedOperationException("Expect D object, not E object");
    }


    @Override
    public PropertyProvider propertyProvider() {
        return propertyProvider;
    }


    @Override
    public TypeProvider typeProvider() {
        return typeProvider;
    }

    public record D(Node s) implements EncodedValue {
    }

    public record E(String s, List<EncodedValue> subs) implements EncodedValue {
        public E(String s) {
            this(s, null);
        }

        @Override
        public String toString() {
            try (StringWriter sw = new StringWriter()) {
                write(sw, Integer.MIN_VALUE, false);
                return sw.toString();
            } catch (IOException ioe) {
                throw new RuntimeException(ioe);
            }
        }

        public void write(Writer writer, int tab, boolean surround) throws IOException {
            if (tab >= -1) {
                writer.write("\n");
                if (tab >= 0) writer.write(" ".repeat(tab));
            }
            if (surround) writer.write("{");
            writer.write(s);
            if (subs != null && !subs.isEmpty()) {
                if (subs.size() == 1) {
                    EncodedValue sub0 = subs.getFirst();
                    if (sub0 != null) {
                        writer.write(", \"sub\":");
                        ((E) sub0).write(writer, tab + 1, true);
                    }
                } else {
                    StringWriter sw = new StringWriter();
                    boolean first = true;
                    boolean wrote = false;
                    for (EncodedValue sub : subs) {
                        if (sub != null) {
                            if (first) first = false;
                            else sw.append(",");
                            ((E) sub).write(sw, tab + 1, true);
                            wrote = true;
                        }
                    }
                    if (wrote) {
                        writer.write(", \"subs\":[");
                        writer.write(sw.toString());
                        writer.write("]");
                    }
                }
            }
            if (surround) writer.write("}");
        }
    }

    public record DII(Codec codec, Context context) implements DI {
    }

    public static class ContextImpl implements Context {
        private final Stack<Object> stack = new Stack<>();

        @Override
        public MethodInfo currentMethod() {
            for (int i = 0; i < stack.size(); i++) {
                if (peek(i) instanceof MethodInfo mi) return mi;
            }
            return null;
        }

        @Override
        public TypeAndSorted currentType() {
            for (int i = 0; i < stack.size(); i++) {
                if (peek(i) instanceof TypeAndSorted tas) return tas;
            }
            return null;
        }

        @Override
        public TypeInfo findType(Codec.TypeProvider typeProvider, String typeFqn) {
            for (int i = 0; i < stack.size(); i++) {
                if (peek(i) instanceof TypeAndSorted tas && typeFqn.equals(tas.typeInfo().fullyQualifiedName())) {
                    return tas.typeInfo();
                }
            }
            return typeProvider.get(typeFqn);
        }

        @Override
        public boolean isEmpty() {
            return stack.isEmpty();
        }

        @Override
        public boolean methodBeforeType() {
            for (int i = 0; i < stack.size(); i++) {
                Object peek = peek(i);
                if (peek instanceof TypeAndSorted) return false;
                if (peek instanceof MethodInfo) return true;
            }
            return false;
        }

        @Override
        public Object peek(int stepsBack) {
            return stack.elementAt(stack.size() - 1 - stepsBack);
        }

        @Override
        public Object pop() {
            return stack.pop();
        }

        @Override
        public void push(Object info) {
            if (info instanceof TypeInfo ti) {
                stack.push(new TypeAndSorted(ti));
            } else {
                stack.push(info);
            }
        }
    }
}
