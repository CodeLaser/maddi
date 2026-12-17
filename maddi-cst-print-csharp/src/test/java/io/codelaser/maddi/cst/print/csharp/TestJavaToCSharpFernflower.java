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

import org.junit.jupiter.api.Test;

/** The shapes behind fernflower's last compile errors (maddi#242), each compiled and run on both sides. */
public class TestJavaToCSharpFernflower extends CommonJavaToCSharp {

    /** A DataInputStream is an InputStream: a subclass goes where a stream is expected. */
    @Test
    public void dataInputStreamIsAStream() {
        behaves("Full", """
                package a;
                import java.io.ByteArrayInputStream;
                import java.io.DataInputStream;
                import java.io.IOException;
                import java.io.InputStream;
                public class Full {
                    static class In extends DataInputStream {
                        In(byte[] bytes) { super(new ByteArrayInputStream(bytes)); }
                        byte[] read(int n) throws IOException { return bytes(this, n); }
                        void discard(int n) throws IOException { if (Full.skip(this, n) != n) throw new IOException("end"); }
                    }
                    static byte[] bytes(InputStream in, int n) throws IOException {
                        byte[] b = new byte[n];
                        int off = 0;
                        while (off < n) {
                            int count = in.read(b, off, n - off);
                            if (count < 0) throw new IOException("premature end");
                            off += count;
                        }
                        return b;
                    }
                    static long skip(InputStream in, long n) throws IOException { return in.skip(n); }
                    public static void main(String[] args) throws IOException {
                        In in = new In(new byte[]{1, 2, 3, 4, 5, (byte) 200, 7, 8, 9, 10});
                        byte[] two = in.read(2);
                        in.discard(1);
                        System.out.println(two[1] + " " + in.readShort() + " " + in.readByte() + " " + in.available()
                                           + " " + in.read() + " " + in.readUnsignedShort());
                        try {
                            in.read(5);
                        } catch (IOException e) {
                            System.out.println(e.getMessage());
                        }
                        System.out.println(in.read());
                        in.close();
                    }
                }
                """);
    }

    /** Collection<?> is C#'s IEnumerable: its elements as objects, or as those the receiver can hold. */
    @Test
    public void unboundCollection() {
        String cs = behaves("Sets", """
                package a;
                import java.util.Arrays;
                import java.util.Collection;
                import java.util.HashSet;
                import java.util.Set;
                public class Sets {
                    static boolean equalSets(Collection<?> c1, Collection<?> c2) {
                        if (c1.size() != c2.size()) return false;
                        HashSet<Object> set = new HashSet<>(c1);
                        set.removeAll(c2);
                        return set.isEmpty();
                    }
                    static int without(Set<String> from, Collection<?> what) {
                        from.removeAll(what);
                        return from.size();
                    }
                    public static void main(String[] args) {
                        System.out.println(equalSets(Arrays.asList(1, 2), Arrays.asList(2, 1)));
                        System.out.println(equalSets(Arrays.asList("a", "b"), Arrays.asList("a", "c")));
                        System.out.println(without(new HashSet<>(Arrays.asList("a", "b", "c")), Arrays.asList(1, "b")));
                    }
                }
                """);
        contains(cs, "new JavaLinkedHashSet<object>(c1.Cast<object>())");
        contains(cs, "from.ExceptWith(what.OfType<string>())");
    }

    /** new HashMap<String, Object>(Map<String, String>): C#'s maps are invariant. */
    @Test
    public void mapCopyOfSubtype() {
        String cs = behaves("Maps", """
                package a;
                import java.util.HashMap;
                import java.util.Map;
                public class Maps {
                    static final Map<String, String> DEFAULTS = Map.of("k", "v");
                    public static void main(String[] args) {
                        Map<String, Object> properties = new HashMap<>(DEFAULTS);
                        properties.put("n", 3);
                        Map<String, Object> same = new HashMap<>(properties);
                        System.out.println(properties.get("k") + " " + properties.get("n") + " " + same.size());
                    }
                }
                """);
        contains(cs, "KeyValuePair.Create<string, object>(e_.Key, e_.Value)");
        contains(cs, "new Dictionary<string, object>(properties)");
    }

    /** Constructor<T>.newInstance() is a T, C#'s Invoke an object; an empty anonymous ClassLoader is an assembly. */
    @Test
    public void reflection() {
        String cs = behaves("Reflect", """
                package a;
                public class Reflect {
                    interface Named { String name(); }
                    public static class Impl implements Named {
                        public Impl() { }
                        public String name() { return "impl"; }
                    }
                    static Class<?> find(String name) {
                        try {
                            return new ClassLoader(null) {}.loadClass(name);
                        } catch (Exception e) {
                            return null;
                        }
                    }
                    public static void main(String[] args) throws Exception {
                        Class<?> c = Impl.class;
                        Named named = c.asSubclass(Named.class).getDeclaredConstructor().newInstance();
                        System.out.println(named.name() + " " + (find("no.Such") == null));
                    }
                }
                """);
        contains(cs, "JavaClassLoaders.ChildOf(null)");
    }

    /** The system's modules: .NET has none, so the count is compared with what is true on both sides. */
    @Test
    public void modules() {
        behaves("Modules", """
                package a;
                import java.io.IOException;
                import java.lang.module.ModuleFinder;
                import java.lang.module.ModuleReader;
                import java.lang.module.ModuleReference;
                import java.nio.ByteBuffer;
                import java.util.Optional;
                public class Modules {
                    static int count() throws IOException {
                        int n = 0;
                        for (ModuleReference module : ModuleFinder.ofSystem().findAll()) {
                            if (n >= 0) break;
                            String name = module.descriptor().name();
                            ModuleReader reader = module.open();
                            reader.list().forEach(c -> System.out.println(name + c));
                            Optional<ByteBuffer> bb = reader.read(name);
                            if (bb.isPresent()) n++;
                            reader.close();
                        }
                        return n;
                    }
                    public static void main(String[] args) throws IOException {
                        System.out.println(count());
                    }
                }
                """);
    }

    /** A raw empty array constant where the array with arguments is expected, also through a raw local. */
    @Test
    public void rawEmptyArray() {
        String cs = behaves("Sparse", """
                package a;
                public class Sparse {
                    static class Box<E> {
                        static final Box[] EMPTY_ARRAY = new Box[0];
                        E value;
                        Box(E value) { this.value = value; }
                    }
                    private final Box<Integer>[][] elements = new Box[2][];
                    Sparse() {
                        Box<Integer>[] empty = Box.EMPTY_ARRAY;
                        elements[0] = empty;
                    }
                    int copied() {
                        Box[][] raw = elements;
                        raw[1] = Box.EMPTY_ARRAY;
                        return elements[0].length + elements[1].length;
                    }
                    public static void main(String[] args) {
                        System.out.println(new Sparse().copied());
                    }
                }
                """);
        contains(cs, "Array.Empty<Box<int>>()");
    }

    /** A LinkedHashMap into a HashMap: that HashMap is an OrderedDictionary everywhere, another one is not. */
    @Test
    public void linkedHashMapIntoHashMap() {
        String cs = behaves("Linked", """
                package a;
                import java.util.HashMap;
                import java.util.LinkedHashMap;
                import java.util.Map;
                public class Linked {
                    private HashMap<Integer, String> points = new LinkedHashMap<>();
                    private final HashMap<String, Integer> other = new HashMap<>();
                    static String join(HashMap<Integer, String> map) {
                        StringBuilder sb = new StringBuilder();
                        for (Map.Entry<Integer, String> e : map.entrySet()) sb.append(e.getKey()).append(e.getValue());
                        return sb.toString();
                    }
                    HashMap<Integer, String> fresh() { return new HashMap<>(); }
                    public static void main(String[] args) {
                        Linked l = new Linked();
                        l.points.put(9, "a");
                        l.points.put(1, "b");
                        l.other.put("x", 1);
                        String first = join(l.points);
                        l.points = l.fresh();
                        l.points.put(4, "c");
                        System.out.println(first + join(l.points) + l.other.get("x"));
                    }
                }
                """);
        contains(cs, "internal OrderedDictionary<int, string> Fresh() => new OrderedDictionary<int, string>();");
        contains(cs, "Dictionary<string, int> other = new Dictionary<string, int>();");
    }

    /** I.super.m(): the default's body in the class, whose own methods it calls. */
    @Test
    public void superDefault() {
        String cs = behaves("Names", """
                package a;
                public class Names {
                    interface Provider {
                        int ABSTRACT = 4;
                        default String renameAbstract(String name, int index) { return name; }
                        default String rename(int flags, String name, int index) {
                            if ((flags & ABSTRACT) != 0) return renameAbstract(name, index);
                            return name;
                        }
                    }
                    interface Loud extends Provider {
                        default String rename(int flags, String name, int index) {
                            return Provider.super.rename(flags, name, index) + "!";
                        }
                    }
                    static class Jad implements Provider {
                        final boolean on;
                        Jad(boolean on) { this.on = on; }
                        public String renameAbstract(String name, int index) { return name + index; }
                        public String rename(int flags, String name, int index) {
                            if (!on) return Provider.super.rename(flags, name, index);
                            return "jad";
                        }
                    }
                    static class LoudJad implements Loud {
                        public String rename(int flags, String name, int index) {
                            return "<" + Loud.super.rename(flags, name, index) + ">";
                        }
                    }
                    public static void main(String[] args) {
                        Provider off = new Jad(false);
                        System.out.println(off.rename(4, "p", 1) + " " + off.rename(0, "p", 1) + " "
                                           + new Jad(true).rename(4, "p", 1) + " " + new LoudJad().rename(0, "q", 2));
                    }
                }
                """);
        contains(cs, "return RenameOfIProvider(flags, name, index);");
    }

    /** A typed key, Key<?> in an array and into a generic method. */
    @Test
    public void typedKey() {
        String cs = behaves("Attributes", """
                package a;
                import java.util.HashMap;
                import java.util.Map;
                public class Attributes {
                    static class Attribute {
                        public static final Key<Code> CODE = new Key<>("Code");
                        public static final Key<Source> SOURCE = new Key<>("Source");
                        public static class Key<T extends Attribute> {
                            public final String name;
                            public Key(String name) { this.name = name; }
                        }
                    }
                    static class Code extends Attribute { int length() { return 3; } }
                    static class Source extends Attribute { String file() { return "A.java"; } }
                    static final Attribute.Key<?>[] ALL = {Attribute.CODE, Attribute.SOURCE};
                    private final Map<String, Attribute> attributes = new HashMap<>();
                    @SuppressWarnings("unchecked")
                    <T extends Attribute> T get(Attribute.Key<T> key) {
                        T t = (T) attributes.get(key.name);
                        return t;
                    }
                    boolean has(Attribute.Key<?> key) { return attributes.containsKey(key.name); }
                    public static void main(String[] args) {
                        Attributes a = new Attributes();
                        a.attributes.put("Code", new Code());
                        for (Attribute.Key<?> key : ALL) {
                            Attribute found = a.get(key);
                            System.out.println(key.name + " " + a.has(key) + " " + (found == null));
                        }
                        Code code = a.get(Attribute.CODE);
                        System.out.println(code.length() + " " + a.has(Attribute.SOURCE));
                    }
                }
                """);
        contains(cs, "internal interface IKey<out T> where T : Attribute".replace("internal", "public"));
        contains(cs, "string IKey<T>.name => name;");
    }

    /** Instance initializers: in each constructor that calls no other, in order with the field initializers. */
    @Test
    public void instanceInitializers() {
        String cs = behaves("Init", """
                package a;
                import java.util.ArrayList;
                import java.util.LinkedHashMap;
                import java.util.List;
                import java.util.Map;
                public class Init {
                    static int counter = 10;
                    static final List<String> LOG = new ArrayList<>();
                    static class Base { Base() { LOG.add("base"); } }
                    static class Statement extends Base {
                        private final int id;
                        private int early = 1;
                        { id = counter++; early = 2; late = 5; }
                        private int late = 3;
                        {
                            int i = late + early;
                            LOG.add("init" + i);
                        }
                        Statement() { this(7); LOG.add("noarg"); }
                        Statement(int id) {
                            int i = id;
                            LOG.add(i + ":" + this.id + ":" + early + ":" + late);
                        }
                    }
                    static class Implicit { int x; { x = 4; } }
                    enum Op {
                        PLUS("+"), MINUS("-");
                        final String symbol;
                        final int length;
                        { length = 1; }
                        Op(String symbol) { this.symbol = symbol; }
                        int size() { return symbol.length() + length; }
                    }
                    interface Counter { int next(); int seen(); }
                    static Counter from(int start) {
                        return new Counter() {
                            int n;
                            { n = start * 2; m = 1; }
                            int m = 100;
                            public int next() { return n++; }
                            public int seen() { return n + m; }
                        };
                    }
                    public static void main(String[] args) {
                        new Statement();
                        new Statement(8);
                        System.out.println(LOG);
                        Counter c = from(3);
                        Map<String, Integer> map = new LinkedHashMap<>() {{ put("a", 1); put("b", 2); }};
                        List<String> list = new ArrayList<>() {{ add("x"); add("y"); }};
                        System.out.println(map.get("b") + " " + list);
                        System.out.println(c.next() + c.seen() + " " + new Implicit().x + " " + Op.MINUS.size());
                    }
                }
                """);
        contains(cs, "this.id = counter++;");
    }
}
