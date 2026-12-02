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


package io.codelaser.maddi.cst.print.rust;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.impl.analysis.PropertyImpl;
import io.codelaser.maddi.cst.impl.analysis.ValueImpl;

/** The JDK as std: comparators, a map's value modified in place, Object values, null-safe string calls. */
public class TestJavaToRustJdk extends CommonJavaToRust {

    @Language("java")
    private static final String CATALOG = """
            package a.b;
            import java.util.HashMap;
            import java.util.List;
            import java.util.Map;
            public class Catalog {
                private final Map<String, Integer> views = new HashMap<>();
                private final Map<String, Map<String, String>> articles = new HashMap<>();
                private final Map<String, Object> data = new HashMap<>();
                private static final Map<String, Double> RATES = Map.of("basic", 1.0, "premium", 2.5);

                public static double rate(String tier) {
                    return RATES.getOrDefault(tier, 1.0);
                }

                public List<String> top(int n) {
                    return views.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                            .limit(n).map(Map.Entry::getKey).toList();
                }

                public void setTitle(String id, String title) {
                    articles.getOrDefault(id, new HashMap<>()).put("title", title);
                }

                public String describe(String key) {
                    return "value: " + data.get(key);
                }

                public boolean isExpress(String destination) {
                    return "express".equalsIgnoreCase(destination);
                }

                public void count(String key) {
                    views.merge(key, 1, Integer::sum);
                }
            }
            """;

    @DisplayName("comparator, getOrDefault in place, Object displayed, null-safe equalsIgnoreCase, a static Map.of: compiles")
    @Test
    public void catalog() throws Exception {
        List<TypeInfo> types = parse(CATALOG);
        TypeInfo catalog = types.getFirst();
        modifying(catalog, "setTitle", "count");
        nonModifying(catalog, "top", "describe", "isExpress");
        independentResult(catalog, "top");
        independentResult(catalog, "describe");
        for (String m : List.of("setTitle", "describe", "isExpress")) {
            method(catalog, m).parameters().forEach(CommonJavaToRust::borrowed);
        }
        kept(method(catalog, "count").parameters().getFirst(), ValueImpl.IndependentImpl.INDEPENDENT_HC);
        borrowed(method(catalog, "rate").parameters().getFirst());
        catalog.getFieldByName("RATES", true).analysis().set(PropertyImpl.UNMODIFIED_FIELD, ValueImpl.BoolImpl.TRUE);

        RustTranslator.Result result = translate(types, nullable(Set.of("destination", "describe()")));
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.b");
        contains(rust, "v.sort_by(|a, b| b.1.partial_cmp(&a.1).unwrap());");
        contains(rust, "self.articles.get_mut(id).unwrap_or(&mut HashMap::new()).insert(");
        contains(rust, "crate::jrt::to_string(");
        contains(rust, "static CATALOG_RATES: std::sync::LazyLock<HashMap<String, f64>> = std::sync::LazyLock::new(|| "
                       + "HashMap::from([(\"basic\".to_string(), 1.0), (\"premium\".to_string(), 2.5)]));");
        contains(rust, "return CATALOG_RATES.get(tier).copied().unwrap_or(1.0);");
        contains(rust, "destination.as_ref().map_or(false, |v| \"express\".eq_ignore_ascii_case(v))");
        assertEquals(List.of(), rustcErrors(), rust);
    }

    @Language("java")
    private static final String EVENTS = """
            package a.b;
            public class Events {
                public interface Listener {
                    void on(String event);
                }

                public interface Factory {
                    String make(String a, int n);
                }

                public static void fire(Listener listener, String event) {
                    listener.on(event);
                }

                public static void start() {
                    fire(e -> System.out.println(e), "start");
                }

                public static String made() {
                    Factory f = (a, n) -> a.repeat(n);
                    return f.make("x", 3);
                }
            }
            """;

    /** A closure implements a source interface with one method: a blanket impl, and the closure's parameters typed. */
    @DisplayName("lambdas implementing source functional interfaces: compiles")
    @Test
    public void events() throws Exception {
        List<TypeInfo> types = parse(EVENTS);
        TypeInfo events = types.getFirst();
        TypeInfo listener = events.findSubType("Listener");
        TypeInfo factory = events.findSubType("Factory");
        nonModifying(listener, "on");
        nonModifying(factory, "make");
        borrowed(method(listener, "on").parameters().getFirst());
        borrowed(method(factory, "make").parameters().getFirst());
        independentResult(factory, "make");
        method(events, "fire").parameters().forEach(CommonJavaToRust::borrowed);

        RustTranslator.Result result = translate(types);
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.b");
        contains(rust, "impl<F: Fn(&str)> EventsListener for F {");
        contains(rust, "impl<F: Fn(&str, i32) -> String> EventsFactory for F {");
        contains(rust, "Self::fire(&|e: &str| { println!(\"{}\", e); }, \"start\");");
        contains(rust, "let f = |a: &str, n: i32| a.repeat(n as usize);");
        assertEquals(List.of(), rustcErrors(), rust);
    }

    @Language("java")
    private static final String CLASS_FILE_STREAM = """
            package a.b;
            import java.io.ByteArrayInputStream;
            import java.io.DataInputStream;
            import java.io.IOException;
            import java.io.InputStream;
            public class Cls {
                // fernflower's DataInputFullStream
                public static class Full extends DataInputStream {
                    public Full(byte[] bytes) { super(new ByteArrayInputStream(bytes)); }
                    public void discard(int n) throws IOException { Util.discardBytes(this, n); }
                }
                public static class Util {
                    public static void discardBytes(InputStream stream, int length) throws IOException {
                        if (stream.skip(length) != length) throw new IOException("premature end of stream");
                    }
                    // InterpreterUtil.readBytes
                    public static byte[] readBytes(InputStream stream, int length) throws IOException {
                        byte[] bytes = new byte[length];
                        int n = 0, off = 0;
                        while (n < length) {
                            int count = stream.read(bytes, off + n, length - n);
                            if (count < 0) throw new IOException("premature end of stream");
                            n += count;
                        }
                        return bytes;
                    }
                }
                public static class Pool {
                    // ConstantPool(DataInputStream in)
                    public static int magic(DataInputStream in) throws IOException { return in.readInt(); }
                }
                // StructClass.create: a nullable stream, unwrapped at each read
                public static int versions(Full in) throws IOException {
                    in.discard(4);
                    int minor = in.readUnsignedShort();
                    return minor + in.readUnsignedShort();
                }
                public static int header(byte[] bytes) throws IOException {
                    Full in = new Full(bytes);
                    int magic = Pool.magic(in);
                    int minor = in.readUnsignedShort();
                    in.discard(2);
                    int count = in.readUnsignedByte();
                    return magic == 0xCAFEBABE ? minor + count : -1;
                }
            }
            """;

    @DisplayName("a class extending DataInputStream reads big-endian through its base, and passes as a DataInputStream")
    @Test
    public void classFileStream() throws Exception {
        List<TypeInfo> types = parse(CLASS_FILE_STREAM);
        TypeInfo cls = types.getFirst();
        modifying(cls.findSubType("Full"), "discard");
        modified(method(cls.findSubType("Util"), "discardBytes").parameters().getFirst());
        modified(method(cls.findSubType("Pool"), "magic").parameters().getFirst());
        modified(method(cls.findSubType("Util"), "readBytes").parameters().getFirst());
        modified(method(cls, "versions").parameters().getFirst());
        nonModifying(cls, "header", "versions");
        RustTranslator.Result result = translate(types, nullable(Set.of("in")));
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.b");
        // was an empty struct, and a unit-struct DataInputStream without methods: every read unresolved
        contains(rust, "pub base: crate::jrt::DataInputStream,");
        contains(rust, "base: crate::jrt::DataInputStream::from_bytes(");
        contains(rust, "stream.read(&mut bytes, off + n, length - n)");
        contains(rust, "let minor = r#in.as_mut().unwrap().read_unsigned_short();");
        assertEquals(List.of(), rustcErrors(), rust);
    }

    @Language("java")
    private static final String BIT_SETS = """
            package a.b;
            import java.util.BitSet;
            public class Offsets {
                // fernflower's Exprent.bytecode
                public BitSet bytecode = null;
                public void addBytecodeOffsets(BitSet bytecodeOffsets) {
                    if (bytecodeOffsets != null) {
                        if (bytecode == null) bytecode = new BitSet();
                        bytecode.or(bytecodeOffsets);
                    }
                }
                public static BitSet range(int offset, int length) {
                    BitSet offsets = new BitSet();
                    offsets.set(offset);
                    offsets.set(offset, offset + length);
                    return offsets;
                }
                // ConstantPool's passes
                public static int count(int size) {
                    BitSet pass = new BitSet(size);
                    pass.set(1);
                    pass.set(size - 1);
                    int idx = 0, n = 0;
                    while ((idx = pass.nextSetBit(idx + 1)) > 0) n++;
                    return n + (pass.get(0) ? 100 : 0) + pass.length();
                }
                public static Object file(String name) { return new java.io.File(name); }
                // Exprent.fillBytecodeRange / measureBytecode: a nullable set passed on, in a loop and after it
                public java.util.List<Offsets> kids = new java.util.ArrayList<>();
                public void fillBytecodeRange(BitSet values) {
                    for (Offsets o : kids) o.fillBytecodeRange(values);
                    measure(values);
                }
                public void measure(BitSet values) {
                    if (values != null && bytecode != null) values.or(bytecode);
                }
                // a nullable field where an Option<&mut BitSet> is expected
                public void into(Offsets other) { other.fillBytecodeRange(bytecode); }
            }
            """;

    @DisplayName("java.util.BitSet as jrt.rs's: set, set(from, to), or of a nullable field, nextSetBit, length")
    @Test
    public void bitSets() throws Exception {
        List<TypeInfo> types = parse(BIT_SETS);
        TypeInfo offsets = types.getFirst();
        modifying(offsets, "addBytecodeOffsets");
        borrowed(method(offsets, "addBytecodeOffsets").parameters().getFirst());
        nonModifying(offsets, "range", "count", "file", "fillBytecodeRange", "measure");
        modifying(offsets, "into");
        exclusive(method(offsets, "fillBytecodeRange").parameters().getFirst());
        exclusive(method(offsets, "measure").parameters().getFirst());
        borrowed(method(offsets, "into").parameters().getFirst());
        RustTranslator.Result result = translate(types, nullable(Set.of("bytecode", "bytecodeOffsets", "values")));
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.b");
        contains(rust, "pub bytecode: Option<crate::jrt::BitSet>,");
        contains(rust, "offsets.set_range(offset, offset + length);");
        contains(rust, "let mut pass = crate::jrt::BitSet::with_capacity(size);");
        // java.io.File is jrt.rs's own since #203 (it was an opaque stand-in without a constructor, rustc's one error)
        contains(rust, "crate::jrt::File::new(");
        contains(rust, "o.fill_bytecode_range(values.as_deref_mut());");
        contains(rust, "other.fill_bytecode_range(self.bytecode.as_mut());");
        assertEquals(List.of(), rustcErrors(), rust);
    }

    @Language("java")
    private static final String BULK = """
            package a.b;
            import java.util.HashSet;
            import java.util.List;
            import java.util.Set;
            public class Bulk {
                // fernflower's ExceptionDeobfuscator: sets intersected and subtracted
                public static void intersect(Set<Integer> common, List<Integer> successors) {
                    common.retainAll(successors);
                }
                public static void subtract(Set<String> all, Set<String> stacked) {
                    all.removeAll(stacked);
                }
                public static boolean covers(Set<String> all, List<String> some) {
                    return all.containsAll(some);
                }
                public static void drop(List<Integer> list, Set<Integer> gone) {
                    list.removeAll(gone);
                }
                // ControlFlowGraph's 'HashSet<BasicBlock> setBoth = new HashSet<>(common); setBoth.retainAll(range)':
                // HashSet inherits retainAll from AbstractCollection
                public static int both(Set<Integer> common, List<Integer> range) {
                    HashSet<Integer> setBoth = new HashSet<>(common);
                    setBoth.retainAll(range);
                    return setBoth.size();
                }
            }
            """;

    @DisplayName("removeAll, retainAll and containsAll of sets and lists")
    @Test
    public void bulkOperations() throws Exception {
        List<TypeInfo> types = parse(BULK);
        TypeInfo bulk = types.getFirst();
        modifying(bulk, "intersect", "subtract", "drop");
        nonModifying(bulk, "covers", "both");
        method(bulk, "both").parameters().forEach(CommonJavaToRust::borrowed);
        exclusive(method(bulk, "intersect").parameters().get(0));
        borrowed(method(bulk, "intersect").parameters().get(1));
        exclusive(method(bulk, "subtract").parameters().get(0));
        borrowed(method(bulk, "subtract").parameters().get(1));
        method(bulk, "covers").parameters().forEach(CommonJavaToRust::borrowed);
        exclusive(method(bulk, "drop").parameters().get(0));
        borrowed(method(bulk, "drop").parameters().get(1));
        RustTranslator.Result result = translate(types);
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.b");
        contains(rust, ".retain(|__e| __c.contains(__e));");
        contains(rust, ".retain(|__e| !__c.contains(__e));");
        contains(rust, ".iter().all(|__e| ");
        contains(rust, "set_both.retain(|__e| __c.contains(__e));");
        assertEquals(List.of(), rustcErrors(), rust);
    }

    @Language("java")
    private static final String NULLABLE_KEY = """
            package a.b;
            import java.util.HashMap;
            import java.util.Map;
            public class Keyed {
                private final Map<String, Integer> sizes = new HashMap<>();
                private String name;
                // fernflower's getMapRootClasses().get(field.getClassname()): a key that may be null
                public Integer size() { return sizes.get(name); }
                public boolean known() { return sizes.containsKey(name); }
                public void forget() { sizes.remove(name); }
                public void set(String n) { name = n; sizes.put(n, 1); }
            }
            """;

    @DisplayName("a map looked up by a nullable key: absent for null, as Java's HashMap")
    @Test
    public void nullableKey() throws Exception {
        List<TypeInfo> types = parse(NULLABLE_KEY);
        TypeInfo keyed = types.getFirst();
        nonModifying(keyed, "size", "known");
        modifying(keyed, "forget", "set");
        RustTranslator.Result result = translate(types, nullable(Set.of("name", "size()")));
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.b");
        contains(rust, "self.name.as_ref().and_then(|__k| self.sizes.get(__k))");
        contains(rust, "self.name.as_ref().is_some_and(|__k| self.sizes.contains_key(__k))");
        assertEquals(List.of(), rustcErrors(), rust);
    }

    @Language("java")
    private static final String ENUM_MAP = """
            package a.b;
            import java.util.EnumMap;
            import java.util.Map;
            public class Edges {
                public enum EdgeType { REGULAR, BREAK, CONTINUE }
                // fernflower's Statement.mapSuccEdges
                private final Map<EdgeType, Integer> counts = new EnumMap<>(EdgeType.class);
                public void count(EdgeType t) { counts.put(t, counts.getOrDefault(t, 0) + 1); }
                public Integer get(EdgeType t) { return counts.get(t); }
                // ExprProcessor: 'EdgeType.BREAK.equals(edge.getType())'
                public static boolean isBreak(EdgeType t) { return EdgeType.BREAK.equals(t); }
            }
            """;

    @DisplayName("an EnumMap: a HashMap keyed by the enum; an enum's equals, ==")
    @Test
    public void enumMap() throws Exception {
        List<TypeInfo> types = parse(ENUM_MAP);
        TypeInfo edges = types.getFirst();
        modifying(edges, "count");
        nonModifying(edges, "get", "isBreak");
        RustTranslator.Result result = translate(types, nullable(Set.of("get()")));
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.b");
        contains(rust, "counts: HashMap::new(),");
        contains(rust, "EdgesEdgeType::Break == ");
        assertEquals(List.of(), rustcErrors(), rust);
    }

    @Language("java")
    private static final String OBJECT_ARGUMENT = """
            package a.b;
            public class Consts {
                private String name;
                // fernflower's new ConstExprent(VarType.VARTYPE_INT, 1, bytecode): an Object the callee only reads
                public static boolean present(Object value) { return value != null; }
                public boolean all() { return present(1) && present("s") && present(name); }
                public void setName(String n) { name = n; }
            }
            """;

    @DisplayName("a value passed where a borrowed Object is expected: a box of its own, borrowed")
    @Test
    public void objectArgument() throws Exception {
        List<TypeInfo> types = parse(OBJECT_ARGUMENT);
        TypeInfo consts = types.getFirst();
        nonModifying(consts, "present", "all");
        modifying(consts, "setName");
        borrowed(method(consts, "present").parameters().getFirst());
        RustTranslator.Result result = translate(types, nullable(Set.of("value", "name", "n")));
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.b");
        contains(rust, "Self::present(Some(&(Box::new(1) as Box<dyn Any>)))");
        contains(rust, ".map(|v| Box::new(v) as Box<dyn Any>).as_ref()");
        assertEquals(List.of(), rustcErrors(), rust);
    }

    @Language("java")
    private static final String NULLABLE_ELEMENT = """
            package a.b;
            import java.util.ArrayList;
            import java.util.HashSet;
            import java.util.List;
            import java.util.Set;
            public class Visited {
                private final Set<String> seen = new HashSet<>();
                private final List<String> order = new ArrayList<>();
                private String current;
                // fernflower's '!setVisited.contains(succ)', succ nullable
                public boolean known() { return seen.contains(current) || order.contains(current); }
                public void forget() { seen.remove(current); }
                public void visit(String s) { current = s; seen.add(s); order.add(s); }
            }
            """;

    @DisplayName("a set or list asked about a nullable element: false for null")
    @Test
    public void nullableElement() throws Exception {
        List<TypeInfo> types = parse(NULLABLE_ELEMENT);
        TypeInfo visited = types.getFirst();
        nonModifying(visited, "known");
        modifying(visited, "forget", "visit");
        RustTranslator.Result result = translate(types, nullable(Set.of("current")));
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.b");
        contains(rust, "self.current.as_ref().is_some_and(|__k| self.seen.contains(__k))");
        contains(rust, "self.current.as_ref().is_some_and(|__k| self.seen.remove(__k))");
        assertEquals(List.of(), rustcErrors(), rust);
    }

    @Language("java")
    private static final String BOXED = """
            package a.b;
            public class Boxed {
                private Integer index;
                private final Integer count = 3;
                // fernflower's 'index.intValue()', 'Integer.valueOf(x).equals(y)', Integer.toHexString
                public int value() { return index.intValue() + count.intValue(); }
                public boolean same(Integer other) { return count.equals(other); }
                public int order(Integer other) { return count.compareTo(other); }
                public static Integer box(int i) { return Integer.valueOf(i); }
                public static String hex(int i) { return Integer.toHexString(i); }
                public void set(Integer n) { index = n; }
                // ConstExprent's float and double constants
                public static float tiny() { return Float.MIN_VALUE; }
                public static double inf() { return Double.NEGATIVE_INFINITY; }
                public static short top() { return Short.MAX_VALUE; }
            }
            """;

    @DisplayName("an Integer's methods and statics: the int itself")
    @Test
    public void boxedNumbers() throws Exception {
        List<TypeInfo> types = parse(BOXED);
        TypeInfo boxed = types.getFirst();
        nonModifying(boxed, "value", "same", "order", "box", "hex", "tiny", "inf", "top");
        modifying(boxed, "set");
        RustTranslator.Result result = translate(types, nullable(Set.of("index", "other", "n")));
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.b");
        contains(rust, "format!(\"{:x}\", i)");
        contains(rust, "f32::from_bits(1)");
        contains(rust, "f64::NEG_INFINITY");
        assertEquals(List.of(), rustcErrors(), rust);
    }

    @Language("java")
    private static final String TEXTS = """
            package a.b;
            import java.util.Locale;
            public class Texts {
                // fernflower's DotExporter: 'id.replaceAll("_try", "999")', a regex without metacharacters
                public static String id(String id) { return id.replaceAll("_try", "999"); }
                // ConverterHelper: 'value.toLowerCase(Locale.ENGLISH)'
                public static String lower(String s) { return s.toLowerCase(Locale.ENGLISH); }
                public static String upper(String s) { return s.toUpperCase(Locale.ROOT); }
                // MergeHelper: 'stat.getExprents().addAll(0, ifstat.getExprents())'
                public static void prepend(java.util.List<String> to, java.util.List<String> from) { to.addAll(0, from); }
            }
            """;

    @DisplayName("replaceAll with a literal pattern; a case mapping with a Locale")
    @Test
    public void stringMappings() throws Exception {
        List<TypeInfo> types = parse(TEXTS);
        TypeInfo texts = types.getFirst();
        nonModifying(texts, "id", "lower", "upper");
        modifying(texts, "prepend");
        exclusive(method(texts, "prepend").parameters().get(0));
        borrowed(method(texts, "prepend").parameters().get(1));
        for (String m : List.of("id", "lower", "upper")) borrowed(method(texts, m).parameters().getFirst());
        RustTranslator.Result result = translate(types);
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.b");
        contains(rust, "id.replace(\"_try\", \"999\")");
        contains(rust, "s.to_lowercase()");
        contains(rust, "to.splice(0..0, from.iter().cloned())");
        assertEquals(List.of(), rustcErrors(), rust);
    }

    @Language("java")
    private static final String BORROWED_NULLABLE = """
            package a.b;
            public class Names {
                // StructGeneralAttribute.createAttribute: '"Code".equals(name)', name a nullable borrowed string
                public static int kind(String name) { return "Code".equals(name) ? 1 : 0; }
                // Instruction.create(..., int[] operands, ...): a nullable borrowed array passed on
                public static int count(int[] operands) { return inner(operands); }
                static int inner(int[] ops) { return ops == null ? 0 : ops.length; }
            }
            """;

    @DisplayName("a nullable borrowed string compared, a nullable borrowed array passed on: stable Rust")
    @Test
    public void borrowedNullable() throws Exception {
        List<TypeInfo> types = parse(BORROWED_NULLABLE);
        TypeInfo names = types.getFirst();
        nonModifying(names, "kind", "count", "inner");
        borrowed(method(names, "kind").parameters().getFirst());
        borrowed(method(names, "count").parameters().getFirst());
        borrowed(method(names, "inner").parameters().getFirst());
        RustTranslator.Result result = translate(types, nullable(Set.of("name", "operands", "ops")));
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.b");
        assertEquals(List.of(), rustcErrors(), rust);
    }

    @Language("java")
    private static final String EQUALS_LEVELS = """
            package a.b;
            public class Descs {
                private String descriptor;
                private Kind kind;
                // ClassWriter.isSyntheticRecordMethod: a nullable field's string against a computed one
                public boolean synthetic(String name) {
                    return descriptor != null && descriptor.equals("()" + name);
                }
                // PPandMMHelper: a nullable object's own equals, the other side non-null
                public boolean sameKind(Kind other) {
                    return kind != null && kind.equals(other);
                }
            }
            class Kind {
                private final int k;
                Kind(int k) { this.k = k; }
                @Override public boolean equals(Object o) { return o instanceof Kind other && other.k == k; }
                @Override public int hashCode() { return k; }
            }
            """;

    @DisplayName("equals with operands at different levels: a String against a &String, a nullable receiver")
    @Test
    public void equalsLevels() throws Exception {
        List<TypeInfo> types = parse(EQUALS_LEVELS);
        TypeInfo descs = types.getFirst();
        nonModifying(descs, "synthetic", "sameKind");
        RustTranslator.Result result = translate(types, nullable(Set.of("descriptor", "kind")));
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.b");
        contains(rust, ".unwrap() == ");
        assertEquals(List.of(), rustcErrors(), rust);
    }

    @Language("java")
    private static final String FILE_SYSTEM = """
            package a.b;
            import java.io.File;
            import java.io.IOException;
            import java.nio.charset.StandardCharsets;
            import java.nio.file.FileVisitResult;
            import java.nio.file.Files;
            import java.nio.file.Path;
            import java.nio.file.SimpleFileVisitor;
            import java.nio.file.attribute.BasicFileAttributes;
            public class Fixture {
                private Path tempDir;
                private Path targetDir;
                public void setUp() throws IOException {
                    tempDir = Files.createTempDirectory("fixture_");
                    targetDir = Files.createDirectories(tempDir.resolve("decompiled"));
                    File target = targetDir.toFile();
                    File child = new File(target, "x.txt");
                    Files.writeString(child.toPath(), "hello");
                }
                public String read(String name) throws IOException {
                    Path p = targetDir.resolve(name);
                    if (!Files.isRegularFile(p)) return null;
                    return Files.readString(p, StandardCharsets.UTF_8);
                }
                public void tearDown() throws IOException {
                    if (tempDir != null) deleteRecursively(tempDir);
                }
                public static String home() { return System.getProperty("idea.home.path"); }
                public static String normalize(String s) { return s.stripTrailing(); }
                private static void deleteRecursively(Path file) throws IOException {
                    Files.walkFileTree(file, new SimpleFileVisitor<>() {
                        @Override
                        public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                            Files.delete(file);
                            return FileVisitResult.CONTINUE;
                        }
                        @Override
                        public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                            Files.delete(dir);
                            return FileVisitResult.CONTINUE;
                        }
                    });
                }
            }
            """;

    /**
     * CodeLaser/maddi#203: fernflower's test fixture, on jrt.rs's File, Path and Files (std::fs, std::path). The
     * overloaded File constructor has its own names; options a call only tunes (a Charset) are left out; the
     * delete-everything visitor is remove_dir_all.
     */
    @DisplayName("java.io.File, java.nio.file.Path and Files on std: a test fixture's temporary directory")
    @Test
    public void fileSystem() throws Exception {
        List<TypeInfo> types = parse(FILE_SYSTEM);
        TypeInfo fixture = types.getFirst();
        modifying(fixture, "setUp", "tearDown");
        nonModifying(fixture, "read");
        borrowed(method(fixture, "read").parameters().getFirst());
        borrowed(method(fixture, "deleteRecursively").parameters().getFirst());
        nonModifying(fixture, "home", "normalize");
        borrowed(method(fixture, "normalize").parameters().getFirst());
        RustTranslator.Result result = translate(types, nullable(Set.of("tempDir", "targetDir", "read()", "home()")));
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.b");
        contains(rust, "crate::jrt::Files::create_temp_directory(\"fixture_\")");
        contains(rust, "crate::jrt::File::child(");
        contains(rust, "crate::jrt::Files::delete_recursively(");
        contains(rust, "crate::jrt::system_property(");
        contains(rust, ".trim_end().to_string()");
        assertEquals(List.of(), rustcErrors(), rust);
    }

    @Language("java")
    private static final String SET_UP_CHAIN = """
            package a.b;
            import java.io.PrintStream;
            import java.util.HashMap;
            import java.util.Map;
            public class Base {
                public static class Logger {
                    private final PrintStream stream;
                    public Logger(PrintStream stream) { this.stream = stream; }
                    public void write(String message) { stream.println("[x] " + message); }
                }
                public static class Fixture {
                    private Map<String, Object> options;
                    private Logger logger;
                    public void setUp(Map<String, Object> customOptions) {
                        Map<String, Object> o = new HashMap<>();
                        o.put("log", "warn");
                        o.putAll(customOptions);
                        options = o;
                        logger = new Logger(System.out);
                        logger.write("set up");
                    }
                }
                private Fixture fixture;
                protected Map<String, Object> getOptions() { return new HashMap<>(); }
                public void setUp() {
                    fixture = new Fixture();
                    fixture.setUp(getOptions());
                }
            }
            """;

    /**
     * CodeLaser/maddi#203, behind the file system: what stood between fernflower's tests and their fixture. A held
     * System.out (PrintStreamLogger), putAll on a map of Object values (Box&lt;dyn Any&gt;, copied by clone_any), and
     * 'fixture.setUp(getDecompilerOptions())', whose argument reads self while the receiver holds it (E0502).
     */
    @DisplayName("a held System.out, putAll of Object values, and an argument calling self while the receiver holds it")
    @Test
    public void setUpChain() throws Exception {
        List<TypeInfo> types = parse(SET_UP_CHAIN);
        TypeInfo base = types.getFirst();
        TypeInfo fixture = base.findSubType("Fixture");
        TypeInfo logger = base.findSubType("Logger");
        modifying(base, "setUp");
        nonModifying(base, "getOptions");
        modifying(fixture, "setUp");
        borrowed(method(fixture, "setUp").parameters().getFirst());
        nonModifying(logger, "write");
        borrowed(method(logger, "write").parameters().getFirst());
        kept(logger.constructors().getFirst().parameters().getFirst(), ValueImpl.IndependentImpl.INDEPENDENT_HC);
        RustTranslator.Result result = translate(types, nullable(Set.of("fixture", "options", "logger")));
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.b");
        contains(rust, "crate::jrt::PrintStream::stdout()");
        contains(rust, "crate::jrt::clone_any(v)");
        contains(rust, "let __a0 = self.get_options();");
        assertEquals(List.of(), rustcErrors(), rust);
    }

    @Language("java")
    private static final String OPTIONS = """
            package a.b;
            import java.util.Map;
            public class Options {
                // SingleClassesTest.getDecompilerOptions: Object values, a string beside an int
                public Map<String, Object> entries() {
                    return Map.ofEntries(Map.entry("ren", "1"), Map.entry("mpm", 20000));
                }
                public Map<String, Object> pairs() {
                    return Map.of("ren", "1", "mpm", 20000);
                }
                public Map<String, String> strings() {
                    return Map.ofEntries(Map.entry("ren", "1"));
                }
            }
            """;

    @DisplayName("Map.ofEntries and Map.of: a HashMap from pairs, a value of Map<K, Object> boxed")
    @Test
    public void mapOfEntries() throws Exception {
        List<TypeInfo> types = parse(OPTIONS);
        nonModifying(types.getFirst(), "entries", "pairs", "strings");
        RustTranslator.Result result = translate(types);
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.b");
        // was 'HashMap::of_entries(...)': E0599
        contains(rust, "HashMap::from([(\"ren\".to_string(), Box::new(\"1\".to_string()) as Box<dyn Any>), (\"mpm\".to_string(), Box::new(20000) as Box<dyn Any>)])");
        contains(rust, "HashMap::from([(\"ren\".to_string(), \"1\".to_string())])");
        assertEquals(List.of(), rustcErrors(), rust);
    }

    /**
     * CodeLaser/maddi#200: fernflower's {@code VPPEntry extends AbstractMap.SimpleEntry<VarVersion, VarVersion>} kept
     * no key and no value. The entry's (K, V) is the struct's base, which it dereferences to: getKey/getValue read it,
     * setValue replaces the value and returns the old one, and super(k, v) builds it.
     */
    @Test
    public void subclassOfSimpleEntryKeepsItsState() throws Exception {
        List<TypeInfo> types = parse("""
                package a.b;
                import java.util.*;
                public class Helper {
                    public static final class VarVersion {
                        public final int var;
                        public final int version;
                        public VarVersion(int var, int version) { this.var = var; this.version = version; }
                    }
                    static class VPPEntry extends AbstractMap.SimpleEntry<VarVersion, VarVersion> {
                        VPPEntry(int var, VarVersion value) { super(new VarVersion(var, 0), value); }
                    }
                    static int merge(VPPEntry e) { return e.getKey().var + e.getValue().version; }
                    static VarVersion swap(VPPEntry e, VarVersion v) { return e.setValue(v); }
                }
                """);
        RustTranslator.Result result = translate(types);
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        assertTrue(result.messages().stream().noneMatch(m -> m.code() == RustPrintCode.INHERITANCE
                                                             || m.code() == RustPrintCode.UNMAPPED_JDK_CALL),
                result.messages()::toString);
        String rust = module("a.b");
        contains(rust, "pub base: (HelperVarVersion, HelperVarVersion),");
        contains(rust, "base: (HelperVarVersion::new(var, 0), value),");
        contains(rust, "type Target = (HelperVarVersion, HelperVarVersion);");
        contains(rust, "return e.0.var + e.1.version;");
        contains(rust, "return std::mem::replace(&mut e.1, v);");
        assertEquals(List.of(), rustcErrors(), rust);
    }

    @DisplayName("Fernflower's constructor: a map of Object filled from a typed map, a boxed trait passed, a factory boxed")
    @Test
    public void fernflowerConstructorShape() throws Exception {
        List<TypeInfo> types = parse("""
                package a.b;
                import java.util.*;
                public class Engine {
                    public interface Preferences {
                        Map<String, String> DEFAULTS = defaults();
                        static Map<String, String> defaults() {
                            Map<String, String> d = new HashMap<>();
                            d.put("log", "INFO");
                            return d;
                        }
                    }
                    public interface Renamer {
                        boolean toBeRenamed(String name);
                        String nextName(String name);
                    }
                    static final class PlainRenamer implements Renamer {
                        private int count;
                        public boolean toBeRenamed(String name) { return name.length() < 3; }
                        public String nextName(String name) { return name + (++count); }
                    }
                    public interface NamingFactory { String name(int i); }
                    static final class IdentityFactory implements NamingFactory {
                        public String name(int i) { return "v" + i; }
                    }
                    static final class Converter {
                        private final Renamer renamer;
                        Converter(Renamer renamer) { this.renamer = renamer; }
                        boolean check(String s) { return renamer.toBeRenamed(s); }
                    }
                    private Renamer helper;
                    private final int size;
                    private final String first;
                    private int checked;
                    public Engine(Map<String, Object> custom) {
                        Map<String, Object> properties = new HashMap<>(Preferences.DEFAULTS);
                        if (custom != null) {
                            properties.putAll(custom);
                        }
                        this.size = properties.size();
                        if ("1".equals(properties.get("rename"))) {
                            helper = new PlainRenamer();
                            checked = new Converter(helper).check("ab") ? 1 : 0;
                        }
                        NamingFactory f = null;
                        if (f == null) {
                            f = new IdentityFactory();
                        }
                        first = describe(f);
                    }
                    static String describe(NamingFactory factory) { return factory.name(0); }
                    public String name() { return first + checked; }
                }
                """);
        TypeInfo engine = types.getFirst();
        immutable(engine.findSubType("IdentityFactory"), ValueImpl.ImmutableImpl.IMMUTABLE_HC);
        unmodifiedField(engine.findSubType("Preferences"), "DEFAULTS");
        TypeInfo converter = engine.findSubType("Converter");
        kept(converter.constructors().getFirst().parameters().getFirst(), ValueImpl.IndependentImpl.DEPENDENT);
        modifying(converter, "check");
        modifying(engine.findSubType("Renamer"), "nextName");
        RustTranslator.Result result = translate(types, nullable(Set.of("helper", "custom")));
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.b");
        // the typed defaults boxed into the map of Object; was 'DEFAULTS.clone()', a HashMap<String, String>
        contains(rust, "ENGINE_PREFERENCES_DEFAULTS.iter().map(|(k, v)| (k.clone(), Box::new(v.clone()) as Box<dyn std::any::Any>))"
                       + ".collect::<HashMap<String, Box<dyn Any>>>()");
        // the nullable argument unwrapped after its null check; was 'custom.iter()', an Option's
        contains(rust, "properties.extend(custom.as_ref().unwrap().iter().map(|(k, v)| (k.clone(), crate::jrt::clone_any(v))));");
        // the Box's content as the trait object; '.as_mut().unwrap()' is an &mut Box<dyn ..>, E0277
        contains(rust, "EngineConverter::new(this.helper.as_deref_mut().unwrap())");
        // an @Immutable(hc) object held as its interface: in a Box, not its Rc
        contains(rust, "f = Some(Box::new(EngineIdentityFactory::new()));");
        // an interface's static method: a function beside the trait; 'EnginePreferences::defaults()' was E0782
        contains(rust, "pub fn engine_preferences_defaults() -> HashMap<String, String> {");
        contains(rust, "std::sync::LazyLock::new(|| engine_preferences_defaults());");
        assertEquals(List.of(), rustcErrors(), rust);
    }

    @DisplayName("the boxed types' statics fernflower uses: compare, parseDouble, parseFloat, isNaN")
    @Test
    public void numberStatics() throws Exception {
        List<TypeInfo> types = parse("""
                package a.b;
                public class Numbers {
                    static int order(int a, int b, long c, long d) { return Integer.compare(a, b) + Long.compare(c, d); }
                    static int orderFloats(double a, double b, float c) { return Double.compare(a, b) + Float.compare(c, 1.5f); }
                    static double parsed(String s, String t) { return Double.parseDouble(s) + Float.parseFloat(t); }
                    static boolean odd(double a, float b) { return Double.isNaN(a) || Float.isNaN(b) || Double.isInfinite(a); }
                }
                """);
        RustTranslator.Result result = translate(types);
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        assertTrue(result.messages().stream().noneMatch(m -> m.code() == RustPrintCode.UNMAPPED_JDK_CALL),
                result.messages()::toString);
        String rust = module("a.b");
        // were 'i32::compare(a, b)', 'f64::parse_double(s)', 'f64::is_na_n(a)': E0599
        contains(rust, "return (a.cmp(&b) as i32) + (c.cmp(&d) as i32);");
        contains(rust, "(a.total_cmp(&b) as i32)");
        contains(rust, "s.trim().parse::<f64>().unwrap()");
        contains(rust, "t.trim().parse::<f32>().unwrap()");
        contains(rust, "a.is_nan() || b.is_nan() || a.is_infinite()");
        assertEquals(List.of(), rustcErrors(), rust);
    }

    @DisplayName("a static map filled in a static block: built on first use by the block's statements")
    @Test
    public void staticMapFilledInStaticBlock() throws Exception {
        List<TypeInfo> types = parse("""
                package a.b;
                import java.util.*;
                public class Writer {
                    public static final int ACC_PUBLIC = 1;
                    public static final int ACC_STATIC = 8;
                    // fernflower's ClassWriter.MODIFIERS
                    private static final Map<Integer, String> MODIFIERS;
                    static {
                        MODIFIERS = new LinkedHashMap<>();
                        MODIFIERS.put(ACC_PUBLIC, "public");
                        MODIFIERS.put(ACC_STATIC, "static");
                    }
                    private static final Map<String, Integer> LENGTHS = new HashMap<>();
                    static {
                        final int extra = 2;
                        LENGTHS.put("a", 1 + extra);
                    }
                    // ConstExprent's: a float key has no Hash in Rust, left out
                    private static final Map<Double, String> DOUBLE_CONSTANTS = new HashMap<>();
                    static {
                        DOUBLE_CONSTANTS.put(Math.PI, "Math.PI");
                    }
                    static boolean known(double d) { return DOUBLE_CONSTANTS.containsKey(d); }
                    static String modifiers(int flags) {
                        StringBuilder sb = new StringBuilder();
                        for (int modifier : MODIFIERS.keySet()) {
                            if ((flags & modifier) != 0) sb.append(MODIFIERS.get(modifier)).append(' ');
                        }
                        return sb.toString() + LENGTHS.get("a");
                    }
                }
                """);
        RustTranslator.Result result = translate(types);
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.b");
        // was '// static MODIFIERS: not translated', and 'Self::MODIFIERS' read: E0599
        contains(rust, "static WRITER_MODIFIERS: std::sync::LazyLock<HashMap<i32, String>> = std::sync::LazyLock::new(|| {");
        contains(rust, "__v.insert(Writer::ACC_PUBLIC, \"public\".to_string());");
        contains(rust, "let extra = 2;");
        assertFalse(rust.contains("static MODIFIERS: not translated"), rust);
        contains(rust, "// static DOUBLE_CONSTANTS: not translated");
    }

    @DisplayName("a value class with a cached hash: a map's key handed on owned is a copy")
    @Test
    public void cachingValueClassKeyIsCloned() throws Exception {
        List<TypeInfo> types = parse("""
                package a.b;
                import java.util.*;
                public class Names {
                    // fernflower's VarVersion
                    public static final class Pair {
                        public final int var;
                        public final int version;
                        private int hashCode = -1;
                        public Pair(int var, int version) { this.var = var; this.version = version; }
                        @Override public boolean equals(Object o) {
                            return o instanceof Pair p && var == p.var && version == p.version;
                        }
                        @Override public int hashCode() {
                            if (hashCode == -1) hashCode = var * 3 + version;
                            return hashCode;
                        }
                    }
                    private final Map<Pair, String> names = new HashMap<>();
                    void setName(Pair pair, String name) { names.put(pair, name); }
                    void copyFrom(Map<Pair, String> other) {
                        for (Map.Entry<Pair, String> entry : other.entrySet()) {
                            Pair pair = entry.getKey();
                            setName(pair, entry.getValue());
                        }
                    }
                }
                """);
        TypeInfo names = types.getFirst();
        modifying(names, "setName", "copyFrom");
        RustTranslator.Result result = translate(types);
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.b");
        // was 'self.set_name(pair, ..)' with 'pair' an &NamesPair out of the iteration: E0308
        contains(rust, "self.set_name(pair.clone(), ");
        assertEquals(List.of(), rustcErrors(), rust);
    }

    @Language("java")
    private static final String NULL_PAST_END = """
            package a.b;
            import java.util.Iterator;
            import java.util.List;
            public class Cursor<E> implements Iterator<E> {
                private final List<E> values;
                private int pointer = -1;
                public Cursor(List<E> values) { this.values = values; }
                @Override public boolean hasNext() { return pointer + 1 < values.size(); }
                @Override public E next() {
                    pointer++;
                    return pointer < values.size() ? values.get(pointer) : null;
                }
                static int firstLength(Cursor<String> cursor) {
                    String s = cursor.next();
                    return s == null ? -1 : s.length();
                }
            }
            """;

    /*
     CodeLaser/maddi-mod#106: fernflower's FastFixedSetIterator.next() returns null past the end. The class gets inherent
     methods, no Iterator impl, so the nullable result (the Rust nullability policy) is an Option.
     */
    @DisplayName("an Iterator's next() that returns null past the end is an Option: compiles")
    @Test
    public void nullPastEnd() throws Exception {
        List<TypeInfo> types = parse(NULL_PAST_END);
        TypeInfo cursor = types.getFirst();
        modifying(cursor, "next");
        nonModifying(cursor, "hasNext");
        dependentResult(cursor, "next");
        kept(cursor.constructors().getFirst().parameters().getFirst(), ValueImpl.IndependentImpl.DEPENDENT);
        exclusive(method(cursor, "firstLength").parameters().getFirst());
        RustTranslator.Result result = translate(types, nullable(Set.of("next()", "s")));
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.b");
        contains(rust, "pub fn next(&mut self) -> Option<&E>");
        assertEquals(List.of(), rustcErrors(), rust);
    }
}
