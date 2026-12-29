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

import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.type.NullableState;

/**
 * The behavioural check ({@link CommonJavaToCSharp#behaves}): each sample runs on the JVM and, translated, on .NET,
 * and both must print the same lines and end the same way. Where the other tests say what the printer writes and
 * that Roslyn accepts it, these say that the C# does what the Java did. A probe that does not yet is disabled with
 * the issue that lists it (#188), and enabled in the commit that fixes it.
 */
public class TestJavaToCSharpBehaviour extends CommonJavaToCSharp {

    /** String.getBytes(charsetName) with Java's names; Long.parseLong with a radix. */
    @Test
    public void charsetNames() throws Exception {
        behaves("Charsets", """
                package a;
                class Charsets {
                    public static void main(String[] args) throws Exception {
                        byte[] be = "Ab".getBytes("UTF-16BE");
                        System.out.println(be.length + " " + be[0] + " " + be[1] + " " + be[3]);
                        byte[] w = "\\u20ac".getBytes("cp1252");
                        System.out.println(w.length + " " + w[0]);
                        System.out.println(Long.parseLong("ff", 16) + " " + Long.parseLong("-101", 2));
                        System.out.println(Integer.parseInt("-80000000", 16) + " " + Integer.parseInt("z", 36)
                                           + " " + Long.parseLong("7fffffffffffffff", 16));
                        try {
                            System.out.println(Integer.parseInt("80000000", 16));
                        } catch (NumberFormatException e) {
                            System.out.println("overflow");
                        }
                    }
                }
                """);
    }

    /** TreeSet.pollFirst and pollLast: the least and greatest, removed. */
    @Test
    public void treeSetPoll() {
        behaves("Polls", """
                package a;
                import java.util.TreeSet;
                class Polls {
                    public static void main(String[] args) {
                        TreeSet<Integer> s = new TreeSet<>();
                        s.add(5);
                        s.add(1);
                        s.add(9);
                        int first = s.pollFirst();
                        int last = s.pollLast();
                        System.out.println(first + " " + last + " " + s.size() + " " + s.first());
                    }
                }
                """);
    }

    /** ByteArrayOutputStream.reset: empty again, and written anew. */
    @Test
    public void byteArrayOutputStreamReset() {
        behaves("Baos", """
                package a;
                import java.io.ByteArrayOutputStream;
                class Baos {
                    public static void main(String[] args) {
                        ByteArrayOutputStream out = new ByteArrayOutputStream();
                        out.write(1);
                        out.write(2);
                        out.reset();
                        out.write(3);
                        System.out.println(out.size() + " " + out.toByteArray()[0]);
                    }
                }
                """);
    }

    /** A Stack's clone is a copy with the same top, independent of the original. */
    @Test
    @SuppressWarnings("unchecked")
    public void stackClone() {
        String cs = behaves("Stacks", """
                package a;
                import java.util.Stack;
                class Stacks {
                    @SuppressWarnings("unchecked")
                    public static void main(String[] args) {
                        Stack<String> s = new Stack<>();
                        s.push("a");
                        s.push("b");
                        Stack<String> c = (Stack<String>) s.clone();
                        s.pop();
                        System.out.println(c.peek() + " " + c.size() + " " + s.peek());
                        c.removeAllElements();
                        System.out.println(c.isEmpty() + " " + c.empty() + " " + s.size());
                    }
                }
                """);
        contains(cs, "JavaCollections.CloneStack(s)");
    }

    /**
     * An AbstractMap subclass, a view whose entries come from a backing list, with a nested EntrySet class (jsoup's
     * Attributes.Dataset): extends JavaMap, its entrySet the JavaEntrySet. get, containsKey, size, remove and the
     * iteration are AbstractMap's, on the entries. Java's run and .NET's print the same.
     */
    @Test
    public void abstractMapSubclass() {
        String cs = behaves("Views", """
                package a;
                import java.util.*;
                class Views {
                    static class Prefixed extends AbstractMap<String, String> {
                        private final List<String[]> backing;
                        Prefixed(List<String[]> backing) { this.backing = backing; }
                        @Override
                        public Set<Map.Entry<String, String>> entrySet() { return new EntrySet(); }
                        @Override
                        public String put(String key, String value) {
                            for (String[] kv : backing) {
                                if (kv[0].equals("p-" + key)) { String old = kv[1]; kv[1] = value; return old; }
                            }
                            backing.add(new String[] { "p-" + key, value });
                            return null;
                        }
                        private class EntrySet extends AbstractSet<Map.Entry<String, String>> {
                            @Override
                            public Iterator<Map.Entry<String, String>> iterator() {
                                Iterator<String[]> it = backing.iterator();
                                return new Iterator<Map.Entry<String, String>>() {
                                    String[] next = advance();
                                    String[] advance() {
                                        while (it.hasNext()) { String[] kv = it.next(); if (kv[0].startsWith("p-")) return kv; }
                                        return null;
                                    }
                                    public boolean hasNext() { return next != null; }
                                    public Map.Entry<String, String> next() {
                                        Map.Entry<String, String> e = new AbstractMap.SimpleEntry<>(next[0].substring(2), next[1]);
                                        next = advance();
                                        return e;
                                    }
                                };
                            }
                            @Override
                            public int size() {
                                int n = 0;
                                for (String[] kv : backing) if (kv[0].startsWith("p-")) n++;
                                return n;
                            }
                        }
                    }
                    public static void main(String[] args) {
                        List<String[]> backing = new ArrayList<>();
                        backing.add(new String[] { "x", "1" });
                        backing.add(new String[] { "p-a", "2" });
                        Map<String, String> m = new Prefixed(backing);
                        System.out.println((m.put("b", "3") == null) + " " + m.put("a", "4") + " " + backing.size());
                        System.out.println(m.get("a") + " " + (m.get("x") == null) + " " + m.containsKey("b") + " " + m.size());
                        StringBuilder sb = new StringBuilder();
                        for (Map.Entry<String, String> e : m.entrySet()) sb.append(e.getKey()).append('=').append(e.getValue()).append(';');
                        System.out.println(sb);
                    }
                }
                """);
        contains(cs, "JavaMap<string, string>");
        contains(cs, "JavaEntrySet()");
    }

    /**
     * Java's stream subclasses: an InputStream that limits another, with read() and an array read that calls super's,
     * skip and available; a FilterOutputStream that counts what passes, and calls super.write; an OutputStream that
     * only writes; array reads loop until -1, as a Stream's Read, which gives 0, would not end (iText io's
     * LimitedInputStream, ASCIIHexOutputStream and HighPrecisionOutputStream). Java's run and .NET's print the same.
     */
    @Test
    public void streamSubclasses() {
        String cs = behaves("streamSubclasses", """
                package org.example.streams;
                import java.io.ByteArrayInputStream;
                import java.io.ByteArrayOutputStream;
                import java.io.FilterOutputStream;
                import java.io.IOException;
                import java.io.InputStream;
                import java.io.OutputStream;
                public class Streams {
                    static class Limited extends InputStream {
                        private final InputStream in;
                        private int left;
                        Limited(InputStream in, int left) { this.in = in; this.left = left; }
                        @Override public int read() throws IOException {
                            if (left <= 0) return -1;
                            int c = in.read();
                            if (c != -1) left--;
                            return c;
                        }
                        @Override public int read(byte[] b, int off, int len) throws IOException {
                            return super.read(b, off, Math.min(len, 3));
                        }
                        @Override public int available() { return left; }
                    }
                    static class Counting extends FilterOutputStream {
                        int count;
                        Counting(OutputStream out) { super(out); }
                        @Override public void write(int b) throws IOException {
                            count++;
                            super.write(b);
                        }
                    }
                    static class Hex extends OutputStream {
                        final StringBuilder sb = new StringBuilder();
                        @Override public void write(int b) { sb.append(Integer.toHexString(b & 0xFF)).append(' '); }
                    }
                    public static void main(String[] args) throws IOException {
                        byte[] data = { 1, 2, 3, 4, 5, 6, 7, 8, 9, 10 };
                        InputStream in = new Limited(new ByteArrayInputStream(data), 8);
                        System.out.println(in.available() + " " + in.read() + " " + in.skip(2) + " " + in.available());
                        byte[] buf = new byte[16];
                        int n;
                        StringBuilder chunks = new StringBuilder();
                        while ((n = in.read(buf)) != -1) chunks.append(n).append(':').append(buf[0]).append(' ');
                        System.out.println(chunks.toString().trim() + " " + in.read());
                        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                        Counting counting = new Counting(bytes);
                        counting.write(new byte[] { 7, -1, 9 }, 1, 2);
                        counting.write(300);
                        counting.close();
                        System.out.println(counting.count + " " + bytes.size() + " " + bytes.toByteArray()[0] + " "
                                           + bytes.toByteArray()[2]);
                        Hex hex = new Hex();
                        hex.write(new byte[] { -1, 16 });
                        hex.write(10);
                        hex.flush();
                        System.out.println(hex.sb.toString().trim());
                        InputStream plain = new ByteArrayInputStream(new byte[] { 1, 2 });
                        int total = 0;
                        while ((n = plain.read(buf, 0, 4)) != -1) total += n;
                        System.out.println(total + " " + plain.markSupported());
                    }
                }
                """);
        contains(cs, ": JavaInputStream {");
        contains(cs, ": JavaFilterOutputStream {");
        contains(cs, "base.Read(b, off, Math.Min(len, 3))");
    }

    /**
     * A class that implements Map.Entry, C#'s KeyValuePair, a struct: no base, an implicit conversion where an entry
     * is expected, an iterator's next and a list of entries; its own methods stay its own (jsoup's Attribute in iText
     * styled-xml-parser). Java's run and .NET's print the same.
     */
    @Test
    public void mapEntryImplementation() {
        String cs = behaves("mapEntryImplementation", """
                package org.example.entries;
                import java.util.ArrayList;
                import java.util.Iterator;
                import java.util.List;
                import java.util.Map;
                public class Entries {
                    static final class Attr implements Map.Entry<String, String> {
                        private final String key;
                        private String value;
                        Attr(String key, String value) { this.key = key; this.value = value; }
                        @Override public String getKey() { return key; }
                        @Override public String getValue() { return value; }
                        @Override public String setValue(String v) { String old = value; value = v; return old; }
                        String html() { return key + "=\\"" + value + "\\""; }
                    }
                    static final class Pair<K, V> implements Map.Entry<K, V> {
                        final K k;
                        final V v;
                        Pair(K k, V v) { this.k = k; this.v = v; }
                        public K getKey() { return k; }
                        public V getValue() { return v; }
                        public V setValue(V value) { throw new UnsupportedOperationException(); }
                    }
                    static Iterator<Map.Entry<String, String>> iterator(List<Attr> attrs) {
                        Iterator<Attr> it = attrs.iterator();
                        return new Iterator<Map.Entry<String, String>>() {
                            public boolean hasNext() { return it.hasNext(); }
                            public Map.Entry<String, String> next() { return it.next(); }
                        };
                    }
                    public static void main(String[] args) {
                        Attr a = new Attr("id", "x");
                        System.out.println(a.setValue("y") + " " + a.html());
                        List<Attr> attrs = List.of(a, new Attr("class", "c"));
                        Iterator<Map.Entry<String, String>> it = iterator(attrs);
                        StringBuilder sb = new StringBuilder();
                        while (it.hasNext()) {
                            Map.Entry<String, String> e = it.next();
                            sb.append(e.getKey()).append(':').append(e.getValue()).append(' ');
                        }
                        System.out.println(sb.toString().trim());
                        List<Map.Entry<Integer, String>> pairs = new ArrayList<>();
                        pairs.add(new Pair<>(1, "one"));
                        System.out.println(pairs.get(0).getKey() + pairs.get(0).getValue());
                    }
                }
                """);
        contains(cs, "public static implicit operator KeyValuePair<string, string>(Attr e) => new(e.GetKey(), e.GetValue());");
    }

    /**
     * An ArrayList subclass that overrides every change, add, insert, remove of an element and at an index, addAll
     * at the end and at an index, removeAll, retainAll and removeRange, each calling super's; calls through the
     * subclass reach the overrides (jsoup's ChangeNotifyingArrayList in iText styled-xml-parser). Java's run and .NET's
     * print the same.
     */
    @Test
    public void arrayListChangeOverrides() {
        String cs = behaves("arrayListChangeOverrides", """
                package org.example.changes;
                import java.util.ArrayList;
                import java.util.Arrays;
                import java.util.Collection;
                import java.util.List;
                public class Changes {
                    static class Notifying<E> extends ArrayList<E> {
                        int changes;
                        @Override public boolean add(E e) { changes++; return super.add(e); }
                        @Override public void add(int index, E e) { changes++; super.add(index, e); }
                        @Override public E remove(int index) { changes++; return super.remove(index); }
                        @Override public boolean remove(Object o) { changes++; return super.remove(o); }
                        @Override public boolean addAll(Collection<? extends E> c) { changes++; return super.addAll(c); }
                        @Override public boolean addAll(int index, Collection<? extends E> c) {
                            changes++;
                            return super.addAll(index, c);
                        }
                        @Override public boolean removeAll(Collection<?> c) { changes++; return super.removeAll(c); }
                        @Override public boolean retainAll(Collection<?> c) { changes++; return super.retainAll(c); }
                        @Override protected void removeRange(int from, int to) { changes++; super.removeRange(from, to); }
                        void dropMiddle() { removeRange(1, size() - 1); }
                    }
                    public static void main(String[] args) {
                        Notifying<String> list = new Notifying<>();
                        boolean added = list.add("a");
                        list.add("b");
                        list.add(0, "z");
                        list.addAll(Arrays.asList("c", "d", "e"));
                        list.addAll(1, List.of("x", "y"));
                        System.out.println(added + " " + list + " " + list.changes);
                        System.out.println(list.remove("x") + " " + list.remove(0) + " " + list.remove("none"));
                        list.removeAll(List.of("c", "q"));
                        System.out.println(list + " " + list.changes);
                        list.retainAll(Arrays.asList("y", "a", "b", "e"));
                        list.dropMiddle();
                        System.out.println(list + " " + list.changes);
                        Notifying<Integer> ints = new Notifying<>();
                        ints.addAll(List.of(5, 6, 7));
                        ints.remove(0);
                        System.out.println(ints + " " + ints.changes);
                    }
                }
                """);
        contains(cs, "base.AddAll(index, c)");
        contains(cs, "protected override void RemoveRangeTo(int from, int to)");
    }

    /**
     * A BufferedInputStream subclass that caps what it reads, marks, reads past a small buffer, resets and reads again,
     * its reset using the protected markpos (jsoup's ConstrainableInputStream in iText styled-xml-parser). Java's run
     * and .NET's print the same.
     */
    @Test
    public void bufferedInputStreamSubclass() {
        String cs = behaves("bufferedInputStreamSubclass", """
                package org.example.capped;
                import java.io.BufferedInputStream;
                import java.io.ByteArrayInputStream;
                import java.io.IOException;
                import java.io.InputStream;
                public class Capped extends BufferedInputStream {
                    private final int max;
                    private int remaining;
                    Capped(InputStream in, int size, int max) {
                        super(in, size);
                        this.max = max;
                        this.remaining = max;
                    }
                    @Override public int read(byte[] b, int off, int len) throws IOException {
                        if (remaining <= 0) return -1;
                        if (len > remaining) len = remaining;
                        int read = super.read(b, off, len);
                        remaining -= read;
                        return read;
                    }
                    @Override public void reset() throws IOException {
                        super.reset();
                        remaining = max - markpos;
                    }
                    public static void main(String[] args) throws IOException {
                        byte[] data = new byte[40];
                        for (int i = 0; i < data.length; i++) data[i] = (byte) i;
                        Capped in = new Capped(new ByteArrayInputStream(data), 4, 30);
                        System.out.println(in.markSupported() + " " + in.read());
                        in.mark(100);
                        byte[] buf = new byte[10];
                        StringBuilder sb = new StringBuilder();
                        int n;
                        while ((n = in.read(buf, 0, buf.length)) != -1) sb.append(n).append('@').append(buf[0]).append(' ');
                        System.out.println(sb.toString().trim());
                        in.reset();
                        System.out.println(in.read(buf, 0, 3) + " " + buf[0] + " " + in.skip(5) + " " + in.read());
                    }
                }
                """);
        contains(cs, ": JavaBufferedInputStream {");
        contains(cs, "markpos");
    }

    /**
     * A ThreadLocal subclass's initialValue, each thread's own and set apart from the others' (jsoup's StringUtil in
     * iText styled-xml-parser, a pool of builders). Java's run and .NET's print the same.
     */
    @Test
    public void threadLocalInitialValue() {
        String cs = behaves("threadLocalInitialValue", """
                package org.example.locals;
                import java.util.ArrayList;
                import java.util.List;
                public class Locals {
                    static int created;
                    static class Pool extends ThreadLocal<List<String>> {
                        @Override
                        protected List<String> initialValue() {
                            created++;
                            List<String> list = new ArrayList<>();
                            list.add("start");
                            return list;
                        }
                    }
                    public static void main(String[] args) throws InterruptedException {
                        Pool pool = new Pool();
                        pool.get().add("main");
                        Thread other = new Thread(() -> pool.get().add("other"));
                        other.start();
                        other.join();
                        System.out.println(pool.get() + " " + created);
                    }
                }
                """);
        contains(cs, "JavaThreadLocal<");
    }

    /**
     * ArrayList subclasses that override clone, one returning Object, as ArrayList's does, the other itself (jsoup's
     * Elements in iText styled-xml-parser, a deep copy). Java's run and .NET's print the same.
     */
    @Test
    public void arrayListSubclassClone() {
        String cs = behaves("arrayListSubclassClone", """
                package org.example.copies;
                import java.util.ArrayList;
                public class Copies {
                    static class Cell {
                        String v;
                        Cell(String v) { this.v = v; }
                    }
                    static class Cells extends ArrayList<Cell> {
                        @Override
                        public Object clone() {
                            Cells clone = new Cells();
                            for (Cell c : this) clone.add(new Cell(c.v));
                            return clone;
                        }
                    }
                    static class Names extends ArrayList<String> {
                        @Override
                        public Names clone() {
                            Names clone = new Names();
                            clone.addAll(this);
                            clone.add("copy");
                            return clone;
                        }
                    }
                    public static void main(String[] args) {
                        Cells cells = new Cells();
                        cells.add(new Cell("a"));
                        Cells copy = (Cells) cells.clone();
                        copy.get(0).v = "b";
                        System.out.println(cells.get(0).v + " " + copy.get(0).v + " " + copy.size());
                        Names names = new Names();
                        names.add("x");
                        Names more = names.clone();
                        System.out.println(names.size() + " " + more.size() + " " + more.get(1));
                    }
                }
                """);
        contains(cs, "override object Clone()");
    }

    /**
     * A Stack's Vector side: indexed from the bottom, added to, iterated bottom to top, passed as a List; search counts
     * from the top (iText forms' Xml2Som). Java's run and .NET's print the same.
     */
    @Test
    public void stackAsList() {
        String cs = behaves("StackList", """
                package a;
                import java.util.List;
                import java.util.Stack;
                class StackList {
                    static String joined(List<String> parts) { return String.join(".", parts); }
                    public static void main(String[] args) {
                        Stack<String> s = new Stack<>();
                        s.push("a");
                        s.add("b");
                        s.push("c");
                        StringBuilder sb = new StringBuilder();
                        for (String x : s) sb.append(x);
                        System.out.println(sb + " " + s.get(0) + " " + s.peek() + " " + joined(s) + " " + s.search("a")
                                           + " " + s.search("z"));
                        System.out.println(s.pop() + " " + s.size() + " " + s.empty());
                    }
                }
                """);
        contains(cs, "new JavaStack<string>()");
    }

    /** Collections.min and max: natural order (ordinal for strings), or the comparator's. */
    @Test
    public void collectionsMinMax() {
        String cs = behaves("Extremes", """
                package a;
                import java.util.*;
                class Extremes {
                    public static void main(String[] args) {
                        List<Double> xs = Arrays.asList(3.0, -1.5, 7.25);
                        System.out.println(Collections.min(xs) + " " + Collections.max(xs));
                        List<String> s = Arrays.asList("b", "B", "a");
                        System.out.println(Collections.min(s) + Collections.max(s));
                        System.out.println(Collections.max(s, Comparator.reverseOrder()));
                    }
                }
                """);
        contains(cs, "JavaCollections.Min(xs)");
    }

    /** IntStream/LongStream/DoubleStream.reduce with an identity is Aggregate with a seed; an empty stream gives it. */
    @Test
    public void primitiveReduce() {
        String cs = behaves("Products", """
                package a;
                import java.util.Arrays;
                import java.util.stream.*;
                class Products {
                    public static void main(String[] args) {
                        int[] size = {2, 3, 4};
                        System.out.println((Arrays.stream(size).reduce(8, (x, y) -> x * y) + 7) / 8);
                        System.out.println(Arrays.stream(new int[0]).reduce(5, (x, y) -> x * y));
                        System.out.println(Arrays.stream(new long[]{1L, 2L, 40L}).reduce(0L, Long::sum));
                        System.out.println(Arrays.stream(new double[]{0.5, 0.25}).reduce(1.0, (x, y) -> x - y));
                    }
                }
                """);
        contains(cs, ".Aggregate(8, (x, y) => x * y)");
    }

    /**
     * A Reader of the program over another: its close() overrides TextReader's Close() (Dispose() is not virtual),
     * read(char[], int, int) is -1 at the end, as Java's.
     */
    @Test
    public void readerSubclass() {
        String cs = behaves("Readers", """
                package a;
                import java.io.*;
                class Readers {
                    static final class Upper extends Reader {
                        private final Reader in;
                        boolean closed;
                        Upper(Reader in) { this.in = in; }
                        @Override public int read(char[] buf, int off, int len) throws IOException {
                            int n = in.read(buf, off, len);
                            for (int i = 0; i < n; i++) buf[off + i] = Character.toUpperCase(buf[off + i]);
                            return n;
                        }
                        @Override public void close() throws IOException { closed = true; in.close(); }
                    }
                    public static void main(String[] args) throws IOException {
                        Upper r = new Upper(new StringReader("abc"));
                        char[] buf = new char[2];
                        StringBuilder sb = new StringBuilder();
                        int n;
                        while ((n = r.read(buf, 0, 2)) != -1) { sb.append(buf, 0, n); }
                        System.out.println(sb + " " + n);
                        r.close();
                        System.out.println(r.closed);
                    }
                }
                """);
        contains(cs, "public override void Close()");
    }

    /** The deprecated boxing constructors are the value, as valueOf is: a map keyed by new Integer(k). */
    @Test
    public void boxingConstructors() {
        String cs = behaves("Boxes", """
                package a;
                import java.util.*;
                class Boxes {
                    @SuppressWarnings("removal")
                    public static void main(String[] args) {
                        Map<Integer, String> items = new HashMap<>();
                        items.put(new Integer(3), "three");
                        Long l = new Long(4L);
                        Double d = new Double(0.5);
                        Boolean b = new Boolean(true);
                        Character c = new Character('x');
                        System.out.println(items.get(3) + " " + (l + d) + " " + b + " " + c);
                    }
                }
                """);
        contains(cs, "items[3] = \"three\"");
    }

    /** MessageFormat.format: arguments by index, Java's grouping of whole numbers, quotes. */
    @Test
    public void messageFormat() {
        String cs = behaves("Formats", """
                package a;
                import java.text.MessageFormat;
                class Formats {
                    public static void main(String[] args) {
                        System.out.println(MessageFormat.format("{1} then {0}", "a", "b"));
                        System.out.println(MessageFormat.format("n={0}, null={1}", 1234567, null));
                        System.out.println(MessageFormat.format("it''s '{0}' {0}", "x"));
                    }
                }
                """);
        contains(cs, "JavaMessageFormat.FormatPattern(\"{1} then {0}\", \"a\", \"b\")");
    }

    /** A SecureRandom is .NET's RandomNumberGenerator, with java.util.Random's members. */
    @Test
    public void secureRandom() {
        String cs = behaves("Secure", """
                package a;
                import java.security.SecureRandom;
                class Secure {
                    public static void main(String[] args) {
                        SecureRandom random = new SecureRandom();
                        byte[] bytes = new byte[16];
                        random.nextBytes(bytes);
                        int i = random.nextInt(10);
                        double d = random.nextDouble();
                        System.out.println(bytes.length + " " + (i >= 0 && i < 10) + " " + (d >= 0 && d < 1));
                    }
                }
                """);
        contains(cs, "var random = RandomNumberGenerator.Create();");
    }

    /** A WeakReference is C#'s generic one: get() is the referent while it is reachable, null after clear(). */
    @Test
    public void weakReference() {
        String cs = behaves("Weak", """
                package a;
                import java.lang.ref.WeakReference;
                class Weak {
                    public static void main(String[] args) {
                        String s = new StringBuilder("ab").append('c').toString();
                        WeakReference<String> ref = new WeakReference<>(s);
                        System.out.println(ref.get());
                        ref.clear();
                        System.out.println(ref.get() == null);
                        System.out.println(s);
                    }
                }
                """);
        contains(cs, "var @ref = new WeakReference<string>(s);");
        contains(cs, "Console.Out.WriteLine(@ref.Get());");
    }

    @Test
    public void stringConcatenation() {
        behaves("Concat", """
                package a;
                class Concat {
                    public static void main(String[] args) {
                        Object o = null;
                        boolean b = true;
                        char c = 'x';
                        long l = 1234567890123L;
                        float f = 1.5f;
                        double d = 2.0;
                        System.out.println("o=" + o);
                        System.out.println("b=" + b + " c=" + c + " l=" + l);
                        System.out.println("f=" + f + " d=" + d);
                        System.out.println("x" + 'a' + 1);
                        System.out.println('a' + 1 + "x");
                        System.out.println(1 + 2 + "x" + 1 + 2);
                    }
                }
                """);
    }

    /**
     * A String that may be null concatenates as {@code null}, {@code (s ?? "null")}: only where the nullability
     * analysis says it may be null, without which a String is taken to be one (and prints as the empty string).
     */
    @Test
    public void nullStringConcatenation() {
        policy = CSharpProgram.Policy.DEFAULT.withFacts(new CSharpFacts() {
            @Override
            public boolean nullabilityAnalysed() {
                return true;
            }

            @Override
            public NullableState nullable(ParameterInfo parameter) {
                return "label".equals(parameter.name()) ? NullableState.NULLABLE : NullableState.NONNULL;
            }
        });
        String cs = behaves("NullConcat", """
                package a;
                class NullConcat {
                    static String describe(String label, int n) { return "label=" + label + " n=" + n; }
                    public static void main(String[] args) {
                        System.out.println(describe(null, 1));
                        System.out.println(describe("x", 2));
                    }
                }
                """);
        contains(cs, "\"label=\" + (label ?? \"null\") + \" n=\" + n");
    }

    @Test
    public void doubleFormatting() {
        behaves("Doubles", """
                package a;
                class Doubles {
                    public static void main(String[] args) {
                        System.out.println(1.0);
                        System.out.println(0.1 + 0.2);
                        System.out.println(100.0 / 3);
                        System.out.println(1e10);
                        System.out.println(1e-5);
                        System.out.println(-0.0);
                        System.out.println(1.0 / 0);
                        System.out.println(0.0 / 0);
                        System.out.println(String.valueOf(3.0f));
                        System.out.println(Double.toString(12345678.9));
                    }
                }
                """);
    }

    @Test
    public void integerArithmetic() {
        behaves("Ints", """
                package a;
                class Ints {
                    public static void main(String[] args) {
                        System.out.println(-7 / 2);
                        System.out.println(-7 % 2);
                        System.out.println(Integer.MAX_VALUE + 1);
                        System.out.println(Long.MIN_VALUE - 1);
                        System.out.println(-16 >>> 28);
                        System.out.println(-16 >> 2);
                        System.out.println(1 << 33);
                        System.out.println((byte) 200);
                        System.out.println((short) 70000);
                        System.out.println((int) -2.7);
                        System.out.println((int) 3.9e10);
                        System.out.println((long) Double.NaN);
                        System.out.println((char) ('a' + 1));
                        char c = 'a';
                        c += 2;
                        System.out.println(c);
                        System.out.println(Math.floorMod(-7, 3));
                        System.out.println(Math.abs(Integer.MIN_VALUE));
                    }
                }
                """);
    }

    @Test
    public void rounding() {
        behaves("Rounding", """
                package a;
                class Rounding {
                    public static void main(String[] args) {
                        System.out.println(Math.round(2.5));
                        System.out.println(Math.round(-2.5));
                        System.out.println(Math.round(3.5));
                        System.out.println(Math.round(2.4f));
                        System.out.println(Math.floor(-1.5));
                        System.out.println(Math.ceil(-1.5));
                        System.out.println(Math.rint(2.5));
                    }
                }
                """);
    }

    @Test
    public void divisionByZero() {
        behaves("DivZero", """
                package a;
                class DivZero {
                    public static void main(String[] args) {
                        int zero = args.length;
                        System.out.println("before");
                        System.out.println(1 / zero);
                    }
                }
                """);
    }

    @Test
    public void recordEquality() {
        behaves("Records", """
                package a;
                class Records {
                    record Point(int x, int y) {}
                    public static void main(String[] args) {
                        Point p = new Point(1, 2);
                        Point q = new Point(1, 2);
                        System.out.println(p == q);
                        System.out.println(p.equals(q));
                        System.out.println(p.hashCode() == q.hashCode());
                        System.out.println(p);
                    }
                }
                """);
    }

    @Test
    public void instanceOfGeneric() {
        behaves("InstanceOf", """
                package a;
                import java.util.ArrayList;
                import java.util.List;
                class InstanceOf {
                    interface Shape<S> { String name(); }
                    record Circle<S>(String name) implements Shape<S> {}
                    record Square(String name) implements Shape<String> {}
                    public static void main(String[] args) {
                        List<Object> all = new ArrayList<>();
                        all.add(new Circle<Integer>("c"));
                        all.add(new Square("s"));
                        all.add("text");
                        for (Object o : all) {
                            if (o instanceof Shape<?> shape) System.out.println("shape " + shape.name());
                            else System.out.println("other " + o);
                        }
                    }
                }
                """);
    }

    @Test
    public void collectionsToString() {
        behaves("Printing", """
                package a;
                import java.util.ArrayList;
                import java.util.Arrays;
                import java.util.LinkedHashMap;
                import java.util.List;
                import java.util.Map;
                class Printing {
                    public static void main(String[] args) {
                        List<Integer> list = new ArrayList<>(List.of(3, 1, 2));
                        System.out.println(list);
                        Map<String, Integer> map = new LinkedHashMap<>();
                        map.put("a", 1);
                        map.put("b", 2);
                        System.out.println(map);
                        int[] array = {3, 1, 2};
                        Arrays.sort(array);
                        System.out.println(Arrays.toString(array));
                        System.out.println(List.of());
                        String text = list.toString() + map.toString() + map.entrySet().iterator().next().toString();
                        System.out.println(text);
                        Object boxed = true;
                        System.out.println(boxed.toString() + Boolean.toString(false) + Double.valueOf(2).toString());
                    }
                }
                """);
    }

    @Test
    public void listRemove() {
        behaves("Remove", """
                package a;
                import java.util.ArrayList;
                import java.util.List;
                class Remove {
                    public static void main(String[] args) {
                        List<Integer> list = new ArrayList<>(List.of(10, 20, 30, 1));
                        list.remove(1);
                        list.remove(Integer.valueOf(1));
                        System.out.println(list.size() + " " + list.get(0) + " " + list.get(1));
                        System.out.println(list.indexOf(30) + " " + list.contains(20));
                    }
                }
                """);
    }

    @Test
    public void stringOrdering() {
        behaves("Strings", """
                package a;
                import java.util.ArrayList;
                import java.util.Collections;
                import java.util.List;
                class Strings {
                    public static void main(String[] args) {
                        List<String> words = new ArrayList<>(List.of("b", "B", "a", "A", "_", "1"));
                        Collections.sort(words);
                        System.out.println(String.join(",", words));
                        System.out.println("a".compareTo("B") > 0);
                        System.out.println("apple".compareToIgnoreCase("APPLE"));
                        System.out.println("Title".toUpperCase() + "Title".toLowerCase());
                    }
                }
                """);
    }

    @Test
    public void stringMethods() {
        behaves("StringMethods", """
                package a;
                class StringMethods {
                    public static void main(String[] args) {
                        String s = "  Hello, World  ";
                        System.out.println("[" + s.trim() + "]");
                        System.out.println(s.indexOf('o') + " " + s.lastIndexOf("o") + " " + s.indexOf("x"));
                        System.out.println(s.trim().substring(7) + "|" + s.trim().substring(0, 5));
                        System.out.println("a,b,,".split(",").length);
                        System.out.println("a1b22c".split("[0-9]+").length);
                        System.out.println("ab".repeat(3) + " " + "".isEmpty() + " " + " ".isBlank());
                        System.out.println("hello".replace('l', 'L') + " " + "a.b.c".replace(".", "-"));
                        System.out.println("abc".charAt(1) + "abc".length());
                        System.out.println(String.join("/", "x", "y", "z"));
                        System.out.println("hello".contains("ell") + " " + "hello".startsWith("he"));
                    }
                }
                """);
    }

    @Test
    public void stringFormat() {
        behaves("Format", """
                package a;
                class Format {
                    public static void main(String[] args) {
                        System.out.println(String.format("%5.2f|%d|%s|%x|%-4s|%05d", 3.14159, 42, "s", 255, "ab", 7));
                        System.out.println("%s and %s".formatted("x", null));
                        System.out.println(String.format("%b %c %%", true, 'z'));
                    }
                }
                """);
    }

    @Test
    public void numberParsing() {
        behaves("Parsing", """
                package a;
                class Parsing {
                    public static void main(String[] args) {
                        System.out.println(Integer.parseInt("-42") + Integer.parseInt("+7"));
                        System.out.println(Integer.toString(255, 16) + " " + Integer.toHexString(255));
                        System.out.println(Integer.toBinaryString(10) + " " + Long.MAX_VALUE);
                        System.out.println(Double.parseDouble("1.5e2"));
                        System.out.println(Integer.valueOf(5).equals(5) + " " + Integer.compare(3, 7));
                        System.out.println(Integer.parseInt("x1"));
                    }
                }
                """);
    }

    @Test
    public void exceptions() {
        behaves("Exceptions", """
                package a;
                class Exceptions {
                    static int depth(int n) {
                        try {
                            if (n == 0) throw new IllegalStateException("bottom");
                            return depth(n - 1);
                        } finally {
                            System.out.println("finally " + n);
                        }
                    }
                    public static void main(String[] args) {
                        try {
                            depth(2);
                        } catch (IllegalArgumentException e) {
                            System.out.println("wrong");
                        } catch (IllegalStateException e) {
                            System.out.println("caught " + e.getMessage());
                        }
                        java.util.List<String> left = new java.util.ArrayList<>(), right = new java.util.ArrayList<>();
                        (args.length == 0 ? left : right).add("x");
                        System.out.println(left.size() + " " + right.size());
                        try {
                            String s = null;
                            s.length();
                        } catch (NullPointerException e) {
                            System.out.println("npe");
                        }
                        try {
                            Object o = "s";
                            Integer i = (Integer) o;
                        } catch (ClassCastException e) {
                            System.out.println("cce");
                        }
                        throw new UnsupportedOperationException("end");
                    }
                }
                """);
    }

    @Test
    public void enums() {
        behaves("Enums", """
                package a;
                class Enums {
                    enum Color {
                        RED("r"), GREEN("g"), BLUE("b");
                        private final String code;
                        Color(String code) { this.code = code; }
                        String code() { return code; }
                    }
                    public static void main(String[] args) {
                        for (Color c : Color.values()) {
                            System.out.println(c + " " + c.name() + " " + c.ordinal() + " " + c.code());
                        }
                        System.out.println(Color.valueOf("GREEN").compareTo(Color.RED));
                        switch (Color.BLUE) {
                            case RED -> System.out.println("red");
                            case BLUE -> System.out.println("blue");
                            default -> System.out.println("other");
                        }
                    }
                }
                """);
    }

    @Test
    public void switches() {
        behaves("Switches", """
                package a;
                class Switches {
                    static String kind(String s) {
                        switch (s) {
                            case "a":
                            case "b":
                                return "ab";
                            case "c":
                                return "c";
                            default:
                                return "?";
                        }
                    }
                    static int fall(int i) {
                        int r = 0;
                        switch (i) {
                            case 1: r += 1;
                            case 2: r += 2; break;
                            case 3: r += 3;
                            default: r += 10;
                        }
                        return r;
                    }
                    public static void main(String[] args) {
                        System.out.println(kind("a") + kind("c") + kind("z"));
                        System.out.println(fall(1) + " " + fall(2) + " " + fall(3) + " " + fall(4));
                        int x = 5;
                        String y = switch (x) { case 1, 2 -> "low"; case 5 -> { String t = "five"; yield t; } default -> "x"; };
                        System.out.println(y);
                    }
                }
                """);
    }

    /**
     * A method getType() is GetTypeValue(): as GetType() it would hide object's, which getClass() is (iText's
     * PdfObject.getType(), a byte, beside its equals' getClass() comparison). Java's run and .NET's print the same.
     */
    @Test
    public void getTypeBesideGetClass() {
        String cs = behaves("Kinds", """
                package org.example.kinds;
                public class Kinds {
                    abstract static class Node {
                        abstract byte getType();
                        @Override public boolean equals(Object o) {
                            return o != null && getClass() == o.getClass() && getType() == ((Node) o).getType();
                        }
                        @Override public int hashCode() { return getType(); }
                    }
                    static final class Leaf extends Node { byte getType() { return 3; } }
                    static final class Branch extends Node { byte getType() { return 3; } }
                    public static void main(String[] args) {
                        Node a = new Leaf();
                        // a method reference keeps getType() a method, not a property
                        java.util.function.Function<Node, Byte> kind = Node::getType;
                        System.out.println(a.getType() + " " + a.equals(new Leaf()) + " " + a.equals(new Branch()) + " "
                                           + a.getClass().getSimpleName() + " " + kind.apply(a));
                    }
                }
                """);
        contains(cs, "internal abstract sbyte GetTypeValue();");
        contains(cs, "this.GetType() == o.GetType() &&");
        contains(cs, "GetTypeValue() == ((Node) o).GetTypeValue();");
    }

    /**
     * A public member may name a package-private type in Java, not in C# (CS0050, CS0051): iText kernel's
     * {@code public XMPMetaImpl(XMPNode tree)}. The types the signatures of a public type's public and protected members
     * name are printed public (a nested one of another file: TestJavaToCSharpLibraries.nestedTypeOfPublicSignature).
     * Java's run and .NET's print the same.
     */
    @Test
    public void typesOfPublicSignatures() {
        String cs = behaves("Meta", """
                package org.example.meta;
                public class Meta {
                    private final Node root;
                    public Meta(Node root) { this.root = root; }
                    public Node getRoot() { return root; }
                    protected static Node other(Node n) { return new Node(n.name + "'"); }
                    public static void main(String[] args) {
                        Meta m = new Meta(new Node("r"));
                        System.out.println(m.getRoot().name + " " + other(m.getRoot()).name);
                    }
                }
                class Node {
                    final String name;
                    Node(String name) { this.name = name; }
                }
                """);
        contains(cs, "public sealed class Node");
    }

    /**
     * A class extending AbstractCollection (iText kernel's PdfDictionaryValues) extends the compatibility library's
     * JavaCollection, whose Java methods it overrides and which is an ICollection on them: a foreach, Count, and the
     * inherited remove through the iterator. Java's run and .NET's print the same.
     */
    @Test
    public void abstractCollectionSubclass() {
        String cs = behaves("Views", """
                package org.example.views;
                import java.util.AbstractCollection;
                import java.util.ArrayList;
                import java.util.Collection;
                import java.util.Iterator;
                import java.util.List;
                public class Views {
                    static final class Doubled extends AbstractCollection<Integer> {
                        private final List<Integer> list;
                        Doubled(List<Integer> list) { this.list = list; }
                        @Override public boolean add(Integer i) { return list.add(i / 2); }
                        @Override public boolean contains(Object o) {
                            if (list.contains(o)) return true;
                            for (Integer i : this) if (i.equals(o)) return true;
                            return false;
                        }
                        @Override public int size() { return list.size(); }
                        @Override public Iterator<Integer> iterator() {
                            Iterator<Integer> parent = list.iterator();
                            return new Iterator<>() {
                                public boolean hasNext() { return parent.hasNext(); }
                                public Integer next() { return parent.next() * 2; }
                                public void remove() { parent.remove(); }
                            };
                        }
                    }
                    public static void main(String[] args) {
                        List<Integer> list = new ArrayList<>(List.of(1, 2, 3));
                        Doubled d = new Doubled(list);
                        d.add(8);
                        Collection<Integer> c = d;
                        int sum = 0;
                        for (int i : c) sum += i;
                        boolean removed = d.remove(4);
                        System.out.println(sum + " " + c.size() + " " + d.contains(6) + " " + removed + " " + list
                                           + " " + d.isEmpty());
                    }
                }
                """);
        contains(cs, "class Doubled : JavaCollection<int>");
        contains(cs, "d.IsEmpty()");
    }

    /**
     * A library field mapped to a type's member, {@code StandardCharsets.ISO_8859_1} to {@code Encoding.Latin1}, in a
     * class whose property is named like that type ({@code getEncoding()}, iText kernel's PdfString): C# would find the
     * property, so the type is named in full, {@code global::System.Text.Encoding.Latin1}. Java's run and .NET's print
     * the same.
     */
    @Test
    public void mappedFieldHiddenByProperty() {
        String cs = behaves("Texts", """
                package org.example.texts;
                import java.nio.charset.StandardCharsets;
                public class Texts {
                    static final class Text {
                        private final String encoding;
                        private final byte[] content;
                        Text(String encoding, byte[] content) { this.encoding = encoding; this.content = content; }
                        String getEncoding() { return encoding; }
                        String decode() { return new String(content, StandardCharsets.ISO_8859_1); }
                    }
                    public static void main(String[] args) {
                        Text t = new Text("latin", new byte[] { 104, 105 });
                        System.out.println(t.getEncoding() + " " + t.decode()
                                           + " " + new String(new byte[] { 111, 107 }, StandardCharsets.UTF_8));
                    }
                }
                """);
        contains(cs, "global::System.Text.Encoding.Latin1");
        contains(cs, "Encoding.UTF8");
        assertFalse(cs.contains("global::System.Text.Encoding.UTF8"), cs);
    }

    /**
     * As {@link #mappedFieldHiddenByProperty}, the member a field: a constant named Encoding (iText kernel's PdfName)
     * and a field that C# has as the property Encoding, of its getter and setter (MetaFont). Java's run and .NET's print the same.
     */
    @Test
    public void mappedFieldHiddenByField() {
        String cs = behaves("Names", """
                package org.example.names;
                import java.nio.charset.StandardCharsets;
                public class Names {
                    static final class Name {
                        public static final Name Encoding = new Name(new byte[] { 69 });
                        private final byte[] content;
                        Name(byte[] content) { this.content = content; }
                        String text() { return "/" + new String(content, StandardCharsets.ISO_8859_1); }
                    }
                    static final class Font {
                        private String encoding = "win";
                        public String getEncoding() { return encoding; }
                        void setEncoding(String encoding) { this.encoding = encoding; }
                        String face(byte[] b) { return new String(b, StandardCharsets.UTF_8) + " " + encoding; }
                    }
                    public static void main(String[] args) {
                        Font font = new Font();
                        font.setEncoding("ansi");
                        System.out.println(Name.Encoding.text() + " " + font.face(new byte[] { 97 }) + " " + font.getEncoding());
                    }
                }
                """);
        contains(cs, "global::System.Text.Encoding.Latin1");
        contains(cs, "global::System.Text.Encoding.UTF8");
    }

    /**
     * An explicit Boolean type argument of a generic method that takes a Function<P, T>, whose lambda returns a
     * Boolean (iText sign's SignatureValidationProperties.getContinueAfterFailure): the lambda's bool? goes into a
     * Func<P, bool?>, the type argument bool?, and its null stays a null. Java's run and .NET's print the same.
     */
    @Test
    public void explicitBoxedTypeArgumentOfLambda() {
        String cs = behaves("Props", """
                package org.example.props;
                import java.util.HashMap;
                import java.util.Map;
                import java.util.function.Function;
                public class Props {
                    static final class Entry {
                        private Boolean strict;
                        private Integer depth;
                        Boolean getStrict() { return strict; }
                        Integer getDepth() { return depth; }
                    }
                    private final Map<String, Entry> entries = new HashMap<>();
                    private <T> T valueFor(String key, Function<Entry, T> getter) {
                        Entry e = entries.get(key);
                        return e == null ? null : getter.apply(e);
                    }
                    boolean strict(String key) { return this.<Boolean>valueFor(key, p -> p.getStrict()); }
                    Integer depth(String key) { return this.<Integer>valueFor(key, p -> p.getDepth()); }
                    public static void main(String[] args) {
                        Props props = new Props();
                        Entry e = new Entry();
                        e.strict = true;
                        props.entries.put("a", e);
                        props.entries.put("b", new Entry());
                        System.out.println(props.strict("a") + " " + props.depth("a") + " " + props.depth("b")
                                           + " " + props.depth("c"));
                    }
                }
                """);
        contains(cs, "ValueFor<bool?>");
        contains(cs, "ValueFor<int?>");
    }

    /**
     * A LocalDateTime, C#'s DateTime?, and an Integer compared with an Object constant that is null, a sentinel (iText
     * sign's TimestampConstants.UNDEFINED_TIMESTAMP_DATE in ServiceChronologicalInfo): C# has no == of a DateTime? and
     * an object (CS0019), object.Equals is the comparison. Java's run and .NET's print the same.
     */
    @Test
    public void valueReferenceComparedWithObject() {
        String cs = behaves("Sentinel", """
                package org.example.sentinel;
                import java.time.LocalDateTime;
                public class Sentinel {
                    public static final Object UNDEFINED = null;
                    private LocalDateTime start;
                    private Integer count;
                    LocalDateTime getStart() { return start; }
                    String describe() {
                        return (getStart() != UNDEFINED ? "start " + getStart().getYear() + "-" + getStart().getHour() : "no start")
                               + (count == UNDEFINED ? ", no count" : ", count " + count);
                    }
                    public static void main(String[] args) {
                        Sentinel s = new Sentinel();
                        System.out.println(s.describe());
                        s.start = LocalDateTime.of(2024, 5, 1, 10, 0);
                        s.count = 3;
                        System.out.println(s.describe());
                    }
                }
                """);
        contains(cs, "object.Equals(");
    }

    /**
     * toArray(new Derived[0]) of a List<Base> whose elements are Deriveds (iText sign's PadesTwoPhaseSigningHelper,
     * Arrays.asList(certificates).toArray(new X509Certificate[0])): Java checks each element into the new array, C#'s
     * ToArray is of the list's element (CS0266), Cast<Derived>().ToArray() is Java's. Java's run and .NET's print the same.
     */
    @Test
    public void toArrayOfSubtype() {
        String cs = behaves("Chain", """
                package org.example.chain;
                import java.util.Arrays;
                import java.util.List;
                public class Chain {
                    static class Base { String name() { return "base"; } }
                    static class Derived extends Base {
                        private final int n;
                        Derived(int n) { this.n = n; }
                        String name() { return "derived" + n; }
                    }
                    public static void main(String[] args) {
                        Base[] full = { new Derived(1), new Derived(2) };
                        Derived[] chain = Arrays.asList(full).toArray(new Derived[0]);
                        List<Base> list = List.of(new Derived(3));
                        Derived[] more = list.toArray(new Derived[list.size()]);
                        System.out.println(chain.length + " " + chain[1].name() + " " + more[0].name());
                    }
                }
                """);
        contains(cs, ".Cast<Derived>().ToArray()");
    }

    /**
     * Map.entrySet where a Set is expected, a result and an argument (iText commons's ConcurrentWeakMap.entrySet,
     * kernel's PdfDictionary): the dictionary itself is no ISet (CS0266, CS1503), the compatibility library's
     * EntrySet() is the entries' view, whose contains, remove and clear reach the map. Java's run and .NET's print the same.
     */
    @Test
    public void entrySetAsSet() {
        String cs = behaves("Entries", """
                package org.example.entries;
                import java.util.Map;
                import java.util.Set;
                import java.util.TreeMap;
                public class Entries {
                    private final Map<String, Integer> map = new TreeMap<>();
                    Set<Map.Entry<String, Integer>> entrySet() { return map.entrySet(); }
                    static int total(Set<Map.Entry<String, Integer>> entries) {
                        int t = 0;
                        for (Map.Entry<String, Integer> e : entries) t += e.getValue();
                        return t;
                    }
                    public static void main(String[] args) {
                        Entries e = new Entries();
                        e.map.put("a", 1);
                        e.map.put("b", 2);
                        e.map.put("c", 3);
                        Set<Map.Entry<String, Integer>> entries = e.entrySet();
                        System.out.println(total(e.map.entrySet()) + " " + entries.size()
                                           + " " + entries.contains(Map.entry("b", 2)) + " " + entries.contains(Map.entry("b", 5)));
                        entries.remove(Map.entry("a", 1));
                        System.out.println(e.map.size() + " " + e.map.containsKey("a"));
                        entries.clear();
                        System.out.println(e.map.isEmpty());
                    }
                }
                """);
        contains(cs, "map.EntrySet()");
    }

    /**
     * A class that implements Map itself, delegating to a map it holds (iText commons's ConcurrentWeakMap): as an
     * AbstractMap subclass it extends JavaMap, which is the IDictionary on its Java methods (CS0535 for each
     * IDictionary member before), its entrySet the JavaEntrySet. Java's run and .NET's print the same.
     */
    @Test
    public void directMapImplementation() {
        String cs = behaves("Delegating", """
                package org.example.delegating;
                import java.util.*;
                public class Delegating {
                    static final class Wrapped<K, V> implements Map<K, V> {
                        private final Map<K, V> map = Collections.synchronizedMap(new LinkedHashMap<>());
                        @Override public int size() { return map.size(); }
                        @Override public boolean isEmpty() { return map.isEmpty(); }
                        @Override public boolean containsKey(Object key) { return map.containsKey(key); }
                        @Override public boolean containsValue(Object value) { return map.containsValue(value); }
                        @Override public V get(Object key) { return map.get(key); }
                        @Override public V put(K key, V value) { return map.put(key, value); }
                        @Override public V remove(Object key) { return map.remove(key); }
                        @Override public void putAll(Map<? extends K, ? extends V> m) { map.putAll(m); }
                        @Override public void clear() { map.clear(); }
                        @Override public Set<K> keySet() { return map.keySet(); }
                        @Override public Collection<V> values() { return map.values(); }
                        @Override public Set<Map.Entry<K, V>> entrySet() { return map.entrySet(); }
                    }
                    public static void main(String[] args) {
                        Map<String, Integer> m = new Wrapped<>();
                        m.put("a", 1);
                        m.put("b", 2);
                        System.out.println(m.size() + " " + m.get("b") + " " + m.containsKey("a") + " " + m.isEmpty());
                        int sum = 0;
                        for (Map.Entry<String, Integer> e : m.entrySet()) sum += e.getValue();
                        m.remove("a");
                        System.out.println(sum + " " + m.size() + " " + m.containsKey("a"));
                    }
                }
                """);
        contains(cs, ": JavaMap<K, V>");
        contains(cs, "JavaEntrySet()");
    }

    /**
     * A class that implements Set itself with raw Collection parameters, addAll(Collection c), removeAll(Collection c)
     * (iText commons's ConcurrentHashSet), over a Collections.synchronizedSet: the overrides take JavaSet's
     * ICollection<V> and IEnumerable, not ICollection<object> (CS0115). Java's run and .NET's print the same.
     */
    @SuppressWarnings("rawtypes")
    @Test
    public void rawParametersOfSetOverrides() {
        String cs = behaves("RawSet", """
                package org.example.rawset;
                import java.util.*;
                public class RawSet {
                    static final class Guarded<V> implements Set<V> {
                        private final Set<V> set = Collections.synchronizedSet(new LinkedHashSet<>());
                        @Override public int size() { return set.size(); }
                        @Override public boolean isEmpty() { return set.isEmpty(); }
                        @Override public boolean contains(Object o) { return set.contains(o); }
                        @Override public Iterator<V> iterator() { return set.iterator(); }
                        @Override public Object[] toArray() { return set.toArray(); }
                        @Override public <T> T[] toArray(T[] a) { throw new UnsupportedOperationException(); }
                        @Override public boolean add(V v) { return set.add(v); }
                        @Override public boolean remove(Object o) { return set.remove(o); }
                        @Override public boolean addAll(Collection c) { return set.addAll(c); }
                        @Override public boolean removeAll(Collection c) { throw new UnsupportedOperationException(); }
                        @Override public boolean retainAll(Collection c) { throw new UnsupportedOperationException(); }
                        @Override public boolean containsAll(Collection c) { return set.containsAll(c); }
                        @Override public void clear() { set.clear(); }
                    }
                    public static void main(String[] args) {
                        Guarded<String> g = new Guarded<>();
                        g.add("a");
                        g.addAll(List.of("b", "c"));
                        System.out.println(g.size() + " " + g.contains("b") + " " + g.containsAll(List.of("a", "c")));
                        g.remove("a");
                        System.out.println(g.size() + " " + g.contains("a"));
                    }
                }
                """);
        contains(cs, "AddAll(ICollection<V> c)");
    }

    /**
     * A zip written with a name encoding, DEFLATED at level 9, and read back with one (iText commons's ZipFileWriter
     * and ZipFileReader): the compatibility library's JavaZipOutputStream and JavaZipFile take the encoding, the method
     * and the level; an entry's compressed size. Java's run and .NET's print the same.
     */
    @Test
    public void zipWithEncodingAndLevel() {
        behaves("Zips", """
                package org.example.zips;
                import java.io.FileOutputStream;
                import java.io.IOException;
                import java.nio.charset.StandardCharsets;
                import java.nio.file.Files;
                import java.nio.file.Path;
                import java.util.zip.ZipEntry;
                import java.util.zip.ZipFile;
                import java.util.zip.ZipOutputStream;
                public class Zips {
                    public static void main(String[] args) throws IOException {
                        Path path = Files.createTempFile("zips", ".zip");
                        byte[] content = "abcabcabc".repeat(200).getBytes(StandardCharsets.UTF_8);
                        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(path.toString()), StandardCharsets.UTF_8)) {
                            out.setMethod(ZipOutputStream.DEFLATED);
                            out.setLevel(9);
                            out.putNextEntry(new ZipEntry("caf\u00e9.txt"));
                            out.write(content, 0, content.length);
                            out.closeEntry();
                        }
                        try (ZipFile zip = new ZipFile(path.toString(), StandardCharsets.UTF_8)) {
                            ZipEntry entry = zip.getEntry("caf\u00e9.txt");
                            System.out.println(entry.getName() + " " + entry.getSize() + " "
                                               + (entry.getCompressedSize() < entry.getSize()));
                        }
                        Files.delete(path);
                    }
                }
                """);
    }

    /**
     * java.time as iText commons's DateTimeUtil has it: an instant of epoch milliseconds at ZoneOffset.UTC or
     * ofHours(0), a DateTimeFormatter of a pattern that parses with LocalDateTime::from and formats either way. Java's
     * run and .NET's print the same.
     */
    @Test
    public void localDateTimeOfInstantAndPattern() {
        behaves("Times", """
                package org.example.times;
                import java.time.Instant;
                import java.time.LocalDateTime;
                import java.time.ZoneOffset;
                import java.time.format.DateTimeFormatter;
                public class Times {
                    static LocalDateTime fromMillis(long ms) { return LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneOffset.ofHours(0)); }
                    static LocalDateTime fromSeconds(long s) { return LocalDateTime.ofInstant(Instant.ofEpochSecond(s), ZoneOffset.UTC); }
                    static LocalDateTime parse(String text, String format) {
                        return DateTimeFormatter.ofPattern(format).parse(text, LocalDateTime::from);
                    }
                    public static void main(String[] args) {
                        LocalDateTime a = fromMillis(1_700_000_000_123L);
                        LocalDateTime b = fromSeconds(86_400L * 365);
                        DateTimeFormatter f = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
                        System.out.println(a.format(f) + " | " + f.format(b) + " | " + a.getHour() + ":" + a.getMinute());
                        LocalDateTime c = parse("2024-02-29 13:45:07", "yyyy-MM-dd HH:mm:ss");
                        System.out.println(c.getYear() + "/" + c.getMonthValue() + "/" + c.getDayOfMonth() + " " + c.getSecond());
                    }
                }
                """);
    }

    /**
     * ExecutorService.invokeAll of a list of Callables, whose futures come back in order once all are done (iText
     * commons's MultiThreadingUtil), and URI.resolve of a reference (FileUtil.parentDirectory). Java's run and .NET's
     * print the same.
     */
    @Test
    public void invokeAllAndUriResolve() {
        behaves("Parallel", """
                package org.example.parallel;
                import java.net.URI;
                import java.util.ArrayList;
                import java.util.List;
                import java.util.concurrent.Callable;
                import java.util.concurrent.ExecutorService;
                import java.util.concurrent.Executors;
                import java.util.concurrent.Future;
                public class Parallel {
                    public static void main(String[] args) throws Exception {
                        List<Callable<Integer>> actions = new ArrayList<>();
                        for (int i = 1; i <= 4; i++) {
                            final int n = i;
                            actions.add(() -> n * n);
                        }
                        ExecutorService service = Executors.newFixedThreadPool(2);
                        try {
                            int sum = 0;
                            List<Future<Integer>> futures = service.invokeAll(actions);
                            for (Future<Integer> f : futures) sum += f.get();
                            System.out.println(futures.size() + " " + sum);
                        } finally {
                            service.shutdown();
                        }
                        URI base = URI.create("http://example.org/a/b/c.txt");
                        System.out.println(base.resolve(".") + " " + base.resolve("d.txt"));
                    }
                }
                """);
    }

    /**
     * An anonymous Iterable whose iterator() returns an anonymous Iterator that uses the method's parameter and local
     * (iText sign's SignUtils.getCertificates): the Iterable uses them only through the Iterator, and passes them on
     * to it (CS0103 before). Java's run and .NET's print the same.
     */
    @Test
    public void nestedAnonymousCaptures() {
        behaves("Certs", """
                package org.example.certs;
                import java.util.*;
                public class Certs {
                    static Iterable<String> upper(final List<String> names) {
                        final Iterator<String> source = names.iterator();
                        return new Iterable<String>() {
                            @Override
                            public Iterator<String> iterator() {
                                return new Iterator<String>() {
                                    private String next;
                                    @Override public boolean hasNext() {
                                        while (next == null && source.hasNext()) {
                                            String s = source.next();
                                            if (!s.isEmpty() && names.contains(s)) next = s.toUpperCase();
                                        }
                                        return next != null;
                                    }
                                    @Override public String next() {
                                        if (!hasNext()) throw new NoSuchElementException();
                                        String n = next;
                                        next = null;
                                        return n;
                                    }
                                };
                            }
                        };
                    }
                    public static void main(String[] args) {
                        for (String s : upper(List.of("a", "", "bc"))) System.out.println(s);
                    }
                }
                """);
    }

    /**
     * iText layout's hyphenation: a class whose array property, getArray()'s Array, hides System.Array, where
     * System.arraycopy is Array.Copy (ByteVector, CS0176), and a raw ArrayList's clone() (PatternParser, CS1540,
     * MemberwiseClone being protected): global::System.Array.Copy, and a new List of the elements. Java's run and .NET's
     * print the same.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    @Test
    public void hiddenArrayAndListClone() {
        String cs = behaves("Vectors", """
                package org.example.vectors;
                import java.util.ArrayList;
                public class Vectors {
                    static final class ByteVector {
                        private byte[] array = new byte[2];
                        private int n;
                        public byte[] getArray() { return array; }
                        void add(byte b) {
                            if (n == array.length) {
                                byte[] aux = new byte[n * 2];
                                System.arraycopy(array, 0, aux, 0, n);
                                array = aux;
                            }
                            array[n++] = b;
                        }
                    }
                    public static void main(String[] args) {
                        ByteVector v = new ByteVector();
                        for (int i = 0; i < 5; i++) v.add((byte) i);
                        System.out.println(v.getArray().length + " " + v.getArray()[4]);
                        ArrayList exception = new ArrayList();
                        exception.add("hy");
                        ArrayList copy = (ArrayList) exception.clone();
                        exception.add("phen");
                        System.out.println(copy.size() + " " + exception.size() + " " + copy.get(0));
                    }
                }
                """);
        contains(cs, "global::System.Array.Copy");
    }

    /**
     * As {@link #mappedFieldHiddenByField}, the type named by a constructor's template, new String(b, 0, k)'s
     * Encoding.UTF8.GetString, in a class whose field of another type is the property Encoding (iText kernel's MetaFont
     * and its FontEncoding): global::System.Text.Encoding (CS1061). Java's run and .NET's print the same.
     */
    @Test
    public void templateTypeHiddenByProperty() {
        String cs = behaves("Faces", """
                package org.example.faces;
                public class Faces {
                    static final class FontEncoding {
                        final String name;
                        FontEncoding(String name) { this.name = name; }
                    }
                    static final class Font {
                        FontEncoding encoding = new FontEncoding("winansi");
                        String face;
                        public FontEncoding getEncoding() { return encoding; }
                        void read(byte[] name, int k) { face = new String(name, 0, k); }
                    }
                    public static void main(String[] args) {
                        Font f = new Font();
                        f.read(new byte[] { 104, 105, 33 }, 2);
                        System.out.println(f.face + " " + f.getEncoding().name);
                    }
                }
                """);
        contains(cs, "global::System.Text.Encoding.UTF8.GetString");
    }

    /**
     * URL.openConnection, a URLConnection and an HttpURLConnection as iText io's UrlUtil and sign's SignUtils use them:
     * the compatibility library's JavaURLConnection family. A file: URL's connection is read here (File.toURI); the
     * HTTP request, its properties, body, response code and headers compile, not called. Java's run and .NET's print
     * the same.
     */
    @Test
    public void urlConnections() {
        behaves("Connections", """
                package org.example.connections;
                import java.io.*;
                import java.net.HttpURLConnection;
                import java.net.URL;
                import java.net.URLConnection;
                import java.nio.charset.StandardCharsets;
                import java.nio.file.Files;
                import java.nio.file.Path;
                public class Connections {
                    static String post(String address, byte[] request) throws IOException {
                        URL url = new URL(address);
                        URLConnection connection = url.openConnection();
                        connection.setDoInput(true);
                        connection.setDoOutput(true);
                        connection.setUseCaches(false);
                        connection.setRequestProperty("Content-Type", "application/timestamp-query");
                        connection.setConnectTimeout(1000);
                        connection.setReadTimeout(2000);
                        if (connection instanceof HttpURLConnection) {
                            ((HttpURLConnection) connection).setInstanceFollowRedirects(false);
                        }
                        OutputStream out = connection.getOutputStream();
                        out.write(request);
                        out.close();
                        if (connection instanceof HttpURLConnection
                            && ((HttpURLConnection) connection).getResponseCode() == HttpURLConnection.HTTP_MOVED_TEMP) {
                            return connection.getHeaderField("Location");
                        }
                        InputStream in = connection.getInputStream();
                        in.close();
                        return connection.getContentEncoding() + " " + url.getDefaultPort();
                    }
                    public static void main(String[] args) throws IOException {
                        Path path = Files.createTempFile("conn", ".txt");
                        Files.writeString(path, "hello", StandardCharsets.UTF_8);
                        File file = new File(path.toString());
                        URLConnection connection = file.toURI().toURL().openConnection();
                        System.out.println(file.canRead() + " " + (connection instanceof HttpURLConnection) + " "
                                           + connection.getContentLength());
                        try (InputStream in = connection.getInputStream()) {
                            System.out.println(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                        }
                        Files.delete(path);
                    }
                }
                """);
    }

    /**
     * AccessController.doPrivileged of an anonymous PrivilegedAction whose run() catches into its own e (iText io's
     * BufferCleaner, ByteBufferRandomAccessSource): the action called, the catch variable not taken for a capture
     * (CS0103); Integer.toOctalString (StreamUtil); a URISyntaxException caught (UrlUtil). Java's run and .NET's print
     * the same.
     */
    @SuppressWarnings("removal")
    @Test
    public void privilegedActionAndOctal() {
        behaves("Privileged", """
                package org.example.privileged;
                import java.net.URI;
                import java.net.URISyntaxException;
                import java.security.AccessController;
                import java.security.PrivilegedAction;
                public class Privileged {
                    static String parse(String s) {
                        try {
                            return new URI(s).getHost();
                        } catch (URISyntaxException e) {
                            return null;
                        }
                    }
                    public static void main(String[] args) {
                        final String text = "12x";
                        Throwable error = AccessController.doPrivileged(new PrivilegedAction<Throwable>() {
                            @Override
                            public Throwable run() {
                                try {
                                    Integer.parseInt(text);
                                    return null;
                                } catch (NumberFormatException e) {
                                    return e;
                                }
                            }
                        });
                        System.out.println((error != null) + " " + Integer.toOctalString(8) + " " + Integer.toOctalString(255));
                    }
                }
                """);
    }

    /**
     * An anonymous class, a class of its own in C#, whose method catches into an e while it captures a local (iText
     * io's BufferCleaner): the catch variable is its own, no capture to pass (CS0103). Java's run and .NET's print the
     * same.
     */
    @Test
    public void anonymousCatchVariableNotCaptured() {
        behaves("Attempts", """
                package org.example.attempts;
                public class Attempts {
                    abstract static class Attempt {
                        abstract String run();
                        String twice() { return run() + run(); }
                    }
                    public static void main(String[] args) {
                        final String text = "7x";
                        Attempt a = new Attempt() {
                            @Override
                            String run() {
                                try {
                                    return String.valueOf(Integer.parseInt(text));
                                } catch (NumberFormatException e) {
                                    return e.getMessage() == null ? "none" : "bad";
                                }
                            }
                        };
                        System.out.println(a.twice());
                    }
                }
                """);
    }

    /**
     * An Inflater given a Deflater's output inflates it into a buffer (iText io's FilterUtil.inflateData), and throws a
     * DataFormatException for bytes that are no zlib data; an InflaterInputStream of an Inflater reads the same. Java's
     * run and .NET's print the same.
     */
    @Test
    public void inflaterOfDeflaterOutput() {
        behaves("Inflate", """
                package org.example.inflate;
                import java.io.ByteArrayInputStream;
                import java.io.IOException;
                import java.io.InputStream;
                import java.nio.charset.StandardCharsets;
                import java.util.zip.DataFormatException;
                import java.util.zip.Deflater;
                import java.util.zip.Inflater;
                import java.util.zip.InflaterInputStream;
                public class Inflate {
                    static void inflateData(byte[] deflated, byte[] inflated) throws IOException {
                        Inflater inflater = new Inflater();
                        inflater.setInput(deflated);
                        try {
                            inflater.inflate(inflated);
                        } catch (DataFormatException dfe) {
                            throw new IOException("cannot inflate");
                        }
                    }
                    public static void main(String[] args) throws IOException {
                        byte[] text = "abcabcabcabc hello".getBytes(StandardCharsets.UTF_8);
                        Deflater deflater = new Deflater();
                        deflater.setInput(text);
                        deflater.finish();
                        byte[] buffer = new byte[100];
                        int n = deflater.deflate(buffer);
                        byte[] deflated = new byte[n];
                        System.arraycopy(buffer, 0, deflated, 0, n);
                        byte[] inflated = new byte[text.length];
                        inflateData(deflated, inflated);
                        System.out.println(new String(inflated, StandardCharsets.UTF_8));
                        try {
                            inflateData(new byte[] { 1, 2, 3, 4 }, new byte[4]);
                        } catch (IOException e) {
                            System.out.println(e.getMessage());
                        }
                        try (InputStream in = new InflaterInputStream(new ByteArrayInputStream(deflated), new Inflater())) {
                            System.out.println(new String(in.readAllBytes(), StandardCharsets.UTF_8).length());
                        }
                    }
                }
                """);
    }

    /**
     * A generic method's Arrays.asList(enumClass.getEnumConstants()) of a Class<T> (iText io's
     * EnumUtil.getAllValuesOfEnum): the constants as a T[], not an object[] (CS1503). Java's run and .NET's print the
     * same.
     */
    @Test
    public void enumConstantsOfTypeToken() {
        behaves("Constants", """
                package org.example.constants;
                import java.util.Arrays;
                import java.util.List;
                public class Constants {
                    enum Kind { A, B, C }
                    static <T extends Enum<T>> List<T> all(Class<T> enumClass) {
                        return Arrays.asList(enumClass.getEnumConstants());
                    }
                    public static void main(String[] args) {
                        List<Kind> kinds = all(Kind.class);
                        System.out.println(kinds.size() + " " + (kinds.get(2) == Kind.C));
                    }
                }
                """);
    }

    /**
     * An enum field, C#'s X?, passed to a generic method of T extends Enum<T> (iText layout's TextRenderer and io's
     * EnumUtil.throwIfNull): Nullable<X> meets no where T : Enum (CS0312), the value cast to X does. Java's run and
     * .NET's print the same.
     */
    @Test
    public void nullableEnumIntoBoundedTypeParameter() {
        behaves("Scripts", """
                package org.example.scripts;
                import java.util.EnumSet;
                import java.util.Set;
                public class Scripts {
                    enum Script { LATIN, GREEK, ARABIC }
                    static final class Range { Script script; }
                    static <T extends Enum<T>> T throwIfNull(T e) {
                        if (e == null) throw new RuntimeException("null");
                        return e;
                    }
                    public static void main(String[] args) {
                        Set<Script> supported = EnumSet.of(Script.LATIN, Script.ARABIC);
                        Range r = new Range();
                        r.script = Script.ARABIC;
                        System.out.println(r.script == null || !supported.contains(throwIfNull(r.script)));
                    }
                }
                """);
    }

    /**
     * A class that implements DataInput over a byte array, whose readUTF is DataInputStream.readUTF(this) (iText io's
     * RandomAccessFileOrArray): the compatibility library's IJavaDataInput, and its static ReadUTF of any DataInput;
     * a DataInputStream is one too. Java's run and .NET's print the same.
     */
    @Test
    public void dataInputImplementation() {
        behaves("Inputs", """
                package org.example.inputs;
                import java.io.*;
                public class Inputs {
                    static final class Bytes implements DataInput {
                        private final byte[] b;
                        private int p;
                        Bytes(byte[] b) { this.b = b; }
                        public void readFully(byte[] dst) throws IOException { readFully(dst, 0, dst.length); }
                        public void readFully(byte[] dst, int off, int len) throws IOException {
                            if (p + len > b.length) throw new EOFException();
                            System.arraycopy(b, p, dst, off, len);
                            p += len;
                        }
                        public int skipBytes(int n) { int k = Math.min(n, b.length - p); p += k; return k; }
                        public boolean readBoolean() throws IOException { return readUnsignedByte() != 0; }
                        public byte readByte() throws IOException { return (byte) readUnsignedByte(); }
                        public int readUnsignedByte() throws IOException {
                            if (p >= b.length) throw new EOFException();
                            return b[p++] & 0xff;
                        }
                        public short readShort() throws IOException { return (short) readUnsignedShort(); }
                        public int readUnsignedShort() throws IOException { return (readUnsignedByte() << 8) | readUnsignedByte(); }
                        public char readChar() throws IOException { return (char) readUnsignedShort(); }
                        public int readInt() throws IOException { return (readUnsignedShort() << 16) | readUnsignedShort(); }
                        public long readLong() throws IOException { return ((long) readInt() << 32) | (readInt() & 0xffffffffL); }
                        public float readFloat() throws IOException { return Float.intBitsToFloat(readInt()); }
                        public double readDouble() throws IOException { return Double.longBitsToDouble(readLong()); }
                        public String readLine() { return null; }
                        public String readUTF() throws IOException { return DataInputStream.readUTF(this); }
                    }
                    static String twice(DataInput in) throws IOException { return in.readUTF() + in.readInt(); }
                    public static void main(String[] args) throws IOException {
                        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                        DataOutputStream out = new DataOutputStream(bytes);
                        out.writeUTF("h\u00e9llo");
                        out.writeInt(42);
                        out.writeUTF("x");
                        out.writeInt(-1);
                        out.close();
                        Bytes in = new Bytes(bytes.toByteArray());
                        System.out.println(twice(in) + " " + in.readUTF() + in.readInt());
                        DataInputStream d = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
                        System.out.println(twice(d));
                    }
                }
                """);
    }

    /**
     * A ByteBuffer read past its limit caught as a BufferUnderflowException (iText io's ByteBufferRandomAccessSource),
     * and the current thread's context class loader (ResourceUtil). Java's run and .NET's print the same.
     */
    @Test
    public void bufferUnderflowAndContextLoader() {
        behaves("Buffers", """
                package org.example.buffers;
                import java.nio.BufferUnderflowException;
                import java.nio.ByteBuffer;
                public class Buffers {
                    static int read(ByteBuffer b) {
                        try {
                            return b.get() & 0xff;
                        } catch (BufferUnderflowException e) {
                            return -1;
                        }
                    }
                    public static void main(String[] args) {
                        ByteBuffer b = ByteBuffer.wrap(new byte[] { (byte) 200 });
                        System.out.println(read(b) + " " + read(b));
                        ClassLoader loader = Thread.currentThread().getContextClassLoader();
                        System.out.println(loader != null);
                    }
                }
                """);
    }

    /**
     * A raw Iterator local initialized with a class that implements Iterator<String> (iText styled-xml-parser's jsoup
     * Attributes.Dataset.EntrySet.size): declared as the Iterator<String> the class is (CS0029 for
     * IJavaIterator<object>). Java's run and .NET's print the same.
     */
    @SuppressWarnings("rawtypes")
    @Test
    public void rawLocalOfSubtypeInitializer() {
        behaves("Counting", """
                package org.example.counting;
                import java.util.Iterator;
                public class Counting {
                    static final class Upto implements Iterator<String> {
                        private int i;
                        private final int n;
                        Upto(int n) { this.n = n; }
                        public boolean hasNext() { return i < n; }
                        public String next() { return "v" + i++; }
                    }
                    public static void main(String[] args) {
                        int count = 0;
                        Iterator iter = new Upto(3);
                        while (iter.hasNext()) {
                            iter.next();
                            count++;
                        }
                        System.out.println(count);
                    }
                }
                """);
    }

    /**
     * SimpleDateFormat, DateFormat and MessageFormat (iText commons's DateTimeUtil and MessageFormatUtil, nacos's
     * DateFormatUtils): JavaCompat's, with Java's pattern letters, quoted text, a parse that reads abutting number
     * fields by their width and a zone as an offset, a non-lenient parse that fails, and a message's {n}, number and
     * quotes, the static format and the instance's. Java's run and .NET's print the same.
     */
    @Test
    public void simpleDateAndMessageFormat() {
        behaves("Formats", """
                package org.example.formats;
                import java.text.DateFormat;
                import java.text.MessageFormat;
                import java.text.ParseException;
                import java.text.SimpleDateFormat;
                import java.util.Date;
                import java.util.GregorianCalendar;
                import java.util.Locale;
                import java.util.TimeZone;
                public class Formats {
                    static DateFormat utc(String pattern) {
                        SimpleDateFormat f = new SimpleDateFormat(pattern, Locale.US);
                        f.setTimeZone(TimeZone.getTimeZone("UTC"));
                        return f;
                    }
                    public static void main(String[] args) throws ParseException {
                        Date d = new Date(1700000000123L);
                        System.out.println(utc("yyyy-MM-dd'T'HH:mm:ss.SSS z").format(d));
                        System.out.println(utc("EEE, d MMM yyyy hh:mm a 'o''clock' Z").format(d));
                        System.out.println(utc("EEEE MMMM dd yy D XXX").format(d));
                        System.out.println(utc("yyyyMMddHHmmss").parse("20240229123456").getTime());
                        System.out.println(utc("yyyy-MM-dd HH:mm Z").parse("2023-11-14 23:13 +0130").getTime());
                        System.out.println(utc("dd MMM yyyy hh:mm a").parse("05 Mar 2021 07:08 PM").getTime());
                        DateFormat strict = utc("yyyy-MM-dd");
                        strict.setLenient(false);
                        try {
                            strict.parse("2023-02-30");
                            System.out.println("parsed");
                        } catch (ParseException e) {
                            System.out.println("unparseable");
                        }
                        System.out.println(utc("yyyy-MM-dd").parse("2023-02-30").getTime());
                        try {
                            utc("yyyy-MM-dd").parse("x2023");
                        } catch (ParseException e) {
                            System.out.println("at " + e.getErrorOffset());
                        }
                        System.out.println(MessageFormat.format("{0} has {1} items, '{2}' and ''{1}''", "list", 12345));
                        System.out.println(new MessageFormat("{1}-{0} {2,number,integer} {3} {4}", Locale.ROOT)
                            .format(new Object[] { "a", "b", 2.6, null, 1.5 }));
                    }
                }
                """);
    }

    /**
     * A method of a self-bounded type with a parameter of another self-bounded type's, {@code impact(long, Supplier<S>)}
     * (Timefold's WeightedScoreImpacter.impactScore), called through the raw type and through a wildcard: the
     * wildcard interface declares it with the parameter's wildcard interface, which the bridge casts back. Java's run
     * and .NET's print the same.
     */
    @Test
    public void wildcardInterfaceParameterOfWildcardType() {
        behaves("Impacts", """
                package org.example.impacts;
                public class Impacts {
                    interface Score<S extends Score<S>> { int value(); }
                    record Simple(int value) implements Score<Simple> { }
                    interface Supplier<S extends Score<S>> { S get(); }
                    interface Impacter<S extends Score<S>> {
                        String impact(long weight, Supplier<S> supplier);
                    }
                    static final class Fixed implements Supplier<Simple> {
                        public Simple get() { return new Simple(4); }
                    }
                    static final class SimpleImpacter implements Impacter<Simple> {
                        public String impact(long weight, Supplier<Simple> supplier) {
                            return weight + ":" + (supplier == null ? "none" : String.valueOf(supplier.get().value()));
                        }
                    }
                    @SuppressWarnings({"rawtypes", "unchecked"})
                    static String raw(Impacter impacter, long weight, Supplier supplier) {
                        return impacter.impact(weight, supplier);
                    }
                    static String wild(Impacter<?> impacter, long weight) {
                        return impacter.impact(weight, null);
                    }
                    public static void main(String[] args) {
                        Impacter<Simple> impacter = new SimpleImpacter();
                        System.out.println(raw(impacter, 3, new Fixed()));
                        System.out.println(raw(impacter, 5, null));
                        System.out.println(wild(impacter, 6));
                    }
                }
                """);
    }

    /**
     * A method of a self-bounded type whose parameter is its type parameter, {@code S subtract(S other)}, called on
     * the raw type (Timefold's SimulatedAnnealingAcceptor, GreatDelugeAcceptor: {@code Score moveScore}): the raw type
     * is the wildcard interface, which declares the method with the bound, cast back by the bridge. Java's run and
     * .NET's print the same.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    @Test
    public void rawSelfBoundedReceiver() {
        behaves("Levels", """
                package org.example.levels;
                public class Levels {
                    interface Score<S extends Score<S>> {
                        S subtract(S other);
                        int value();
                    }
                    record Simple(int value) implements Score<Simple> {
                        public Simple subtract(Simple other) { return new Simple(value - other.value); }
                    }
                    private Score level = new Simple(10);
                    @SuppressWarnings({"rawtypes", "unchecked"})
                    int lower(Score by) {
                        level = level.subtract(by);
                        return level.value();
                    }
                    public static void main(String[] args) {
                        Levels l = new Levels();
                        System.out.println(l.lower(new Simple(3)) + " " + l.lower(new Simple(4)));
                    }
                }
                """);
    }

    /**
     * A method of a self-bounded type whose parameter is the type's wildcard, {@code inheritFolded(Config<?> folded)},
     * called through a wildcard (Timefold's MoveSelectorConfig in ChangeMoveSelectorFactory): the parameter is the
     * wildcard interface, not captured, so the wildcard interface declares the method. Java's run and .NET's print
     * the same.
     */
    @Test
    public void wildcardParameterMethodThroughWildcard() {
        behaves("Configs", """
                package org.example.configs;
                public class Configs {
                    static abstract class Config<C extends Config<C>> {
                        String name = "";
                        public void inheritFolded(Config<?> folded) { name = name + "<" + folded.name; }
                        abstract C copy();
                    }
                    static final class Change extends Config<Change> {
                        Change(String name) { this.name = name; }
                        Change copy() { return new Change(name); }
                    }
                    public static void main(String[] args) {
                        Config<?> unfolded = args.length > 5 ? null : new Change("a");
                        unfolded.inheritFolded(new Change("b"));
                        System.out.println(unfolded.name);
                    }
                }
                """);
    }

    /**
     * An interface method named as the interface's nested type, {@code Result result()} beside {@code enum Result}
     * (langchain4j's GuardrailResult), implemented by a class with a field {@code result}, and a default method with a
     * local {@code result} that calls it: the method is ResultValue(), which neither the field nor the local hides.
     * Java's run and .NET's print the same.
     */
    @Test
    public void methodNamedAsNestedType() {
        behaves("Guardrails", """
                package org.example.guardrails;
                public class Guardrails {
                    interface GuardrailResult {
                        enum Result { SUCCESS, FATAL }
                        Result result();
                        default boolean isSuccess() {
                            var result = result();
                            return result == Result.SUCCESS;
                        }
                    }
                    static final class Output implements GuardrailResult {
                        private final Result result;
                        Output(Result result) { this.result = result; }
                        public Result result() { return result; }
                    }
                    public static void main(String[] args) {
                        GuardrailResult ok = new Output(GuardrailResult.Result.SUCCESS);
                        GuardrailResult bad = new Output(GuardrailResult.Result.FATAL);
                        System.out.println(ok.isSuccess() + " " + bad.isSuccess() + " " + (bad.result() == GuardrailResult.Result.FATAL));
                    }
                }
                """);
    }

    /**
     * As {@link #methodNamedAsNestedType}, where the interface is generic, {@code GuardrailResult<GR extends
     * GuardrailResult<GR>>} as langchain4j's: its enum Result is printed beside it, hoisted, and the method is still
     * ResultValue(), not result(), which the implementation's field result clashes with (CS0102, CS1656).
     */
    @Test
    public void methodNamedAsHoistedNestedType() {
        behaves("GenericGuardrails", """
                package org.example.guardrails;
                public class GenericGuardrails {
                    interface GuardrailResult<GR extends GuardrailResult<GR>> {
                        enum Result { SUCCESS, FATAL }
                        Result result();
                        default boolean isSuccess() {
                            var result = result();
                            return result == Result.SUCCESS;
                        }
                    }
                    static final class Output implements GuardrailResult<Output> {
                        private final Result result;
                        Output(Result result) { this.result = result; }
                        public Result result() { return result; }
                    }
                    public static void main(String[] args) {
                        Output ok = new Output(GuardrailResult.Result.SUCCESS);
                        Output bad = new Output(GuardrailResult.Result.FATAL);
                        System.out.println(ok.isSuccess() + " " + bad.isSuccess() + " " + (bad.result() == GuardrailResult.Result.FATAL));
                    }
                }
                """);
    }

    /**
     * A field of the JDK's enum Character.UnicodeScript, the compatibility library's enum JavaUnicodeScript and so
     * {@code JavaUnicodeScript?}, passed to a method whose type parameter is bounded, {@code T extends Enum<T>} (iText
     * layout's TextRenderer with io's EnumUtil.throwIfNull): cast to the value type, which meets C#'s
     * {@code where T : Enum} (CS0312). Java's run and .NET's print the same.
     */
    @Test
    public void libraryEnumIntoBoundedTypeParameter() {
        behaves("Scripts", """
                package org.example.scripts;
                import java.util.EnumSet;
                import java.util.Set;
                public class Scripts {
                    static final class Range {
                        Character.UnicodeScript script;
                        Range(Character.UnicodeScript script) { this.script = script; }
                    }
                    static <T extends Enum<T>> T throwIfNull(T value) {
                        if (value == null) throw new IllegalArgumentException("null");
                        return value;
                    }
                    public static void main(String[] args) {
                        Set<Character.UnicodeScript> supported = EnumSet.of(Character.UnicodeScript.LATIN);
                        Range r = new Range(Character.UnicodeScript.of('a'));
                        Range g = new Range(Character.UnicodeScript.of('\u03b1'));
                        Range none = new Range(null);
                        System.out.println(supported.contains(throwIfNull(r.script)) + " "
                            + supported.contains(throwIfNull(g.script)) + " " + (none.script == null));
                    }
                }
                """);
    }

    /**
     * URI.normalize of relative URIs (iText io's UrlUtil), URLConnection.guessContentTypeFromName and
     * guessContentTypeFromStream (langchain4j's CustomMimeTypesFileTypeDetector): the compatibility library's, with
     * Java's common types. Java's run and .NET's print the same.
     */
    @Test
    public void uriNormalizeAndContentTypes() {
        behaves("Types", """
                package org.example.types;
                import java.io.ByteArrayInputStream;
                import java.io.IOException;
                import java.io.InputStream;
                import java.net.URI;
                import java.net.URLConnection;
                import java.nio.charset.StandardCharsets;
                public class Types {
                    static String sniff(byte[] bytes) throws IOException {
                        InputStream in = new ByteArrayInputStream(bytes);
                        String type = URLConnection.guessContentTypeFromStream(in);
                        return String.valueOf(type) + "@" + in.read();
                    }
                    public static void main(String[] args) throws IOException {
                        for (String s : new String[] { "a/./b/../c", "../x/./y", "a/b/..", "./a", "/a/../b?q=1" }) {
                            System.out.println(URI.create(s).normalize());
                        }
                        for (String n : new String[] { "a.txt", "dir/page.HTML", "x.png", "y.jpeg", "doc.pdf", "z.unknown", "noext" }) {
                            System.out.println(n + " " + String.valueOf(URLConnection.guessContentTypeFromName(n)));
                        }
                        System.out.println(sniff(new byte[] { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0 }));
                        System.out.println(sniff("GIF89a".getBytes(StandardCharsets.US_ASCII)));
                        System.out.println(sniff("<?xml version=\\"1.0\\"?><a/>".getBytes(StandardCharsets.US_ASCII)));
                        System.out.println(sniff("plain text".getBytes(StandardCharsets.US_ASCII)));
                    }
                }
                """);
    }

    /**
     * Three {@code if (x instanceof A a)} in one block with the same pattern variable (fernflower's
     * SwitchPatternHelper): C# has the three in the block's scope, so they are {@code a}, {@code a2} and {@code a3};
     * the third was {@code a} again (CS0128). Java's run and .NET's print the same.
     */
    @Test
    public void threeSamePatternVariables() {
        behaves("Patterns", """
                package org.example.patterns;
                public class Patterns {
                    static String kind(Object o) {
                        String s = "";
                        if (o instanceof Integer n && n > 10) s += "big";
                        if (o instanceof Integer n && n % 2 == 0) s += "even";
                        if (o instanceof Integer n && n < 0) s += "negative";
                        return s;
                    }
                    public static void main(String[] args) {
                        System.out.println(kind(12) + " " + kind(-4) + " " + kind(7) + " " + kind("x"));
                    }
                }
                """);
    }

    /**
     * A CharBuffer allocated, filled with a code point's chars, flipped and encoded by a reset encoder (iText io's
     * CMapCharsetEncoder): the compatibility library's JavaCharBuffer, read past by the encode. Java's run and .NET's
     * print the same.
     */
    @Test
    public void charBufferEncode() {
        behaves("Encoders", """
                package org.example.encoders;
                import java.nio.ByteBuffer;
                import java.nio.CharBuffer;
                import java.nio.charset.CharacterCodingException;
                import java.nio.charset.CharsetEncoder;
                import java.nio.charset.StandardCharsets;
                public class Encoders {
                    private final CharsetEncoder encoder = StandardCharsets.UTF_8.newEncoder();
                    private final CharBuffer charBuf = CharBuffer.allocate(2);
                    byte[] encode(int cp) throws CharacterCodingException {
                        charBuf.clear();
                        charBuf.put(Character.toChars(cp));
                        charBuf.flip();
                        encoder.reset();
                        ByteBuffer dest = encoder.encode(charBuf);
                        byte[] result = new byte[dest.limit()];
                        dest.get(result);
                        return result;
                    }
                    public static void main(String[] args) throws CharacterCodingException {
                        Encoders e = new Encoders();
                        for (int cp : new int[] { 'A', 0xe9, 0x20ac, 0x1f600 }) {
                            StringBuilder sb = new StringBuilder();
                            for (byte b : e.encode(cp)) sb.append(b & 0xff).append(' ');
                            System.out.println(sb.toString().trim());
                        }
                        System.out.println(e.charBuf.remaining());
                    }
                }
                """);
    }

    /**
     * Class.getConstructor of parameter types, its newInstance, and the missing one's NoSuchMethodException (nacos's
     * factories: driverImplClass.getConstructor(Properties.class)); Character.toString of a char and of a code point
     * (nacos's Constants). Java's run and .NET's print the same.
     */
    @Test
    public void getConstructorAndCharacterToString() {
        behaves("Factories", """
                package org.example.factories;
                import java.lang.reflect.Constructor;
                public class Factories {
                    public static class Service {
                        private final String name;
                        public Service(String name) { this.name = name; }
                        public String name() { return name; }
                    }
                    public static void main(String[] args) throws Exception {
                        Class<?> c = Service.class;
                        Constructor<?> constructor = c.getConstructor(String.class);
                        Service s = (Service) constructor.newInstance("svc");
                        System.out.println(s.name());
                        try {
                            c.getConstructor(Integer.class);
                            System.out.println("found");
                        } catch (NoSuchMethodException e) {
                            System.out.println("missing");
                        }
                        String sep = Character.toString((char) 65) + Character.toString(0x1F600).length();
                        System.out.println(sep);
                    }
                }
                """);
    }

    /**
     * InetAddress of literal addresses, Inet4Address and Inet6Address, their tests, and the network interfaces' up
     * loopback (nacos's NetUtils): the compatibility library's, over IPAddress and .NET's NetworkInterface; what this
     * prints holds on any machine. Java's run and .NET's print the same.
     */
    @Test
    public void inetAddressesAndInterfaces() {
        behaves("Nets", """
                package org.example.nets;
                import java.net.Inet4Address;
                import java.net.Inet6Address;
                import java.net.InetAddress;
                import java.net.NetworkInterface;
                import java.net.SocketException;
                import java.net.UnknownHostException;
                import java.util.Enumeration;
                public class Nets {
                    static String describe(String host) throws UnknownHostException {
                        InetAddress a = InetAddress.getByName(host);
                        return a.getHostAddress() + " v4=" + (a instanceof Inet4Address) + " v6=" + (a instanceof Inet6Address)
                            + " loop=" + a.isLoopbackAddress() + " site=" + a.isSiteLocalAddress()
                            + " link=" + a.isLinkLocalAddress() + " multi=" + a.isMulticastAddress()
                            + " bytes=" + a.getAddress().length;
                    }
                    public static void main(String[] args) throws Exception {
                        for (String h : new String[] { "127.0.0.1", "10.1.2.3", "172.20.0.1", "192.168.1.1", "169.254.3.4",
                                "224.0.0.1", "8.8.8.8" }) {
                            System.out.println(describe(h));
                        }
                        System.out.println(InetAddress.getLoopbackAddress().getHostAddress());
                        boolean loopbackUp = false;
                        for (Enumeration<NetworkInterface> nics = NetworkInterface.getNetworkInterfaces(); nics.hasMoreElements(); ) {
                            NetworkInterface ifc = nics.nextElement();
                            if (ifc.isUp() && ifc.isLoopback()) {
                                for (Enumeration<InetAddress> addrs = ifc.getInetAddresses(); addrs.hasMoreElements(); ) {
                                    if (addrs.nextElement().isLoopbackAddress()) loopbackUp = true;
                                }
                            }
                        }
                        System.out.println(loopbackUp);
                    }
                }
                """);
    }

    /**
     * Files.isReadable, isWritable, size and getLastModifiedTime of a path, File.toPath, and a missing file's
     * NoSuchFileException (nacos's FileSystemResource, PathResource): the compatibility library's, the exception
     * .NET's FileNotFoundException. Java's run and .NET's print the same.
     */
    @Test
    public void filesAttributes() {
        behaves("Attributes", """
                package org.example.attributes;
                import java.io.File;
                import java.io.IOException;
                import java.nio.file.Files;
                import java.nio.file.NoSuchFileException;
                import java.nio.file.Path;
                public class Attributes {
                    public static void main(String[] args) throws IOException {
                        Path p = Files.createTempFile("attr", ".txt");
                        Files.writeString(p, "hello");
                        System.out.println(Files.isReadable(p) + " " + Files.isWritable(p) + " " + Files.size(p)
                            + " " + (Files.getLastModifiedTime(p).toMillis() > 0));
                        Files.delete(p);
                        Path missing = new File(p.toString()).toPath();
                        System.out.println(Files.isReadable(missing) + " " + Files.isWritable(missing));
                        try {
                            Files.size(missing);
                            System.out.println("size");
                        } catch (NoSuchFileException e) {
                            System.out.println("missing");
                        }
                    }
                }
                """);
    }

    /**
     * StringJoiner with a prefix and a suffix, its empty value, merge and length (nacos's AbstractObjectUtils): the
     * compatibility library's JavaStringJoiner. Java's run and .NET's print the same.
     */
    @Test
    public void stringJoiner() {
        behaves("Joiners", """
                package org.example.joiners;
                import java.util.StringJoiner;
                public class Joiners {
                    public static void main(String[] args) {
                        StringJoiner j = new StringJoiner(", ", "{", "}");
                        System.out.println(j + " " + j.length());
                        j.setEmptyValue("EMPTY");
                        System.out.println(j + " " + j.length());
                        for (int i : new int[] { 1, 2, 3 }) j.add(String.valueOf(i));
                        j.add(null);
                        System.out.println(j + " " + j.length());
                        StringJoiner other = new StringJoiner("-", "[", "]").add("a").add("b");
                        System.out.println(new StringJoiner("|").add("x").merge(other).merge(new StringJoiner(";")));
                    }
                }
                """);
    }

    /**
     * Enum.valueOf of a class object finds the constant by its Java name, in a C# enum and in an enum C# declares
     * as a class (by the constant's Java name); BigDecimal.valueOf of an unscaled value and a scale keeps the scale;
     * getDeclaredAnnotationsByType
     * and getAnnotationsByType are the attributes of that type (timefold's ConfigUtils, BigDecimalValueRange and
     * member accessors).
     */
    @Test
    public void enumValueOfDecimalScaleAnnotationsByType() {
        behaves("ReflectiveLookups", """
                package org.example.lookups;
                import java.lang.annotation.ElementType;
                import java.lang.annotation.Retention;
                import java.lang.annotation.RetentionPolicy;
                import java.lang.annotation.Target;
                import java.math.BigDecimal;
                public class ReflectiveLookups {
                    enum Kind { RED, DARK_GREEN }
                    enum Planet {
                        SMALL_ONE(1), BIG_ONE(9);
                        private final int size;
                        Planet(int size) { this.size = size; }
                        int size() { return size; }
                    }
                    @Retention(RetentionPolicy.RUNTIME)
                    @Target(ElementType.TYPE)
                    @interface Marked { }
                    @Marked
                    static class Tagged { }
                    static class Plain { }
                    public static void main(String[] args) {
                        System.out.println((Enum.valueOf(Kind.class, "RED") == Kind.RED) + " "
                                           + (Enum.valueOf(Kind.class, "DARK_GREEN") == Kind.DARK_GREEN));
                        System.out.println(Enum.valueOf(Planet.class, "BIG_ONE").size());
                        try {
                            Enum.valueOf(Kind.class, "BLUE");
                            System.out.println("found");
                        } catch (IllegalArgumentException e) {
                            System.out.println("no constant");
                        }
                        BigDecimal d = BigDecimal.valueOf(12345L, 2);
                        BigDecimal n = BigDecimal.valueOf(-5L, 3);
                        System.out.println(d + " " + d.scale() + " " + n + " " + n.scale());
                        System.out.println(Tagged.class.getDeclaredAnnotationsByType(Marked.class).length + " "
                                           + Tagged.class.getAnnotationsByType(Marked.class).length + " "
                                           + Plain.class.getDeclaredAnnotationsByType(Marked.class).length);
                    }
                }
                """);
    }

    /**
     * Objects.hash of more than eight values, as langchain4j's request parameters hash their eleven fields: .NET's
     * HashCode.Combine takes up to eight (CS1501), so the values are combined in nested groups. The hashes differ from
     * Java's, as every HashCode.Combine's does; equal values hash equal.
     */
    @Test
    public void objectsHashOfManyValues() {
        behaves("ManyFields", """
                package org.example.hashes;
                import java.util.Objects;
                public class ManyFields {
                    static int hash(String a, int b, Double c, String d, long e, String f, Integer g, String h,
                                    boolean i, String j, Object k) {
                        return Objects.hash(a, b, c, d, e, f, g, h, i, j, k);
                    }
                    public static void main(String[] args) {
                        int one = hash("a", 1, 2.0, "d", 5L, "f", 7, "h", true, "j", null);
                        int same = hash("a", 1, 2.0, "d", 5L, "f", 7, "h", true, "j", null);
                        int other = hash("a", 1, 2.0, "d", 5L, "f", 7, "h", true, "J", null);
                        System.out.println((one == same) + " " + (one != other) + " "
                                           + (Objects.hash("x", 1) == Objects.hash("x", 1)));
                    }
                }
                """);
    }

    /**
     * An interface of the program that extends Supplier, langchain4j's InputGuardrailsConfigBuilderFactory: C#
     * declares it an interface with Get(), Supplier being a delegate it cannot extend. Supplier's get through it, a
     * method reference {@code Factory::get} as a call, is that Get(), not the delegate's invocation (CS0149).
     */
    @Test
    public void supplierSubinterfaceGet() {
        behaves("Factories", """
                package org.example.factories;
                import java.util.List;
                import java.util.Optional;
                import java.util.function.Supplier;
                public class Factories {
                    interface NameFactory extends Supplier<String> { }
                    static final class Fixed implements NameFactory {
                        public String get() { return "fixed"; }
                    }
                    public static void main(String[] args) {
                        List<NameFactory> found = List.of(new Fixed());
                        String name = found.stream().findFirst().map(NameFactory::get).orElse("none");
                        NameFactory f = found.get(0);
                        Optional<NameFactory> none = Optional.empty();
                        System.out.println(name + " " + f.get() + " " + none.map(NameFactory::get).orElse("none"));
                    }
                }
                """);
    }

    /**
     * A lambda whose result is a boxed variable, an Integer parameter, into a {@code Function<Query, Integer>}, C#'s
     * {@code Func<Query, int>}: the result is unboxed, {@code (int) maxResults} (langchain4j's
     * EmbeddingStoreContentRetriever, through this(…), CS1662).
     */
    @Test
    public void lambdaReturnsBoxedVariableIntoValueDelegate() {
        behaves("Retrievers", """
                package org.example.retrievers;
                import java.util.function.Function;
                public class Retrievers {
                    private final Function<String, Integer> maxResults;
                    private final Function<String, Double> minScore;
                    private Retrievers(Function<String, Integer> maxResults, Function<String, Double> minScore) {
                        this.maxResults = maxResults;
                        this.minScore = minScore;
                    }
                    Retrievers(Integer maxResults, Double minScore) {
                        this(query -> maxResults, query -> minScore);
                    }
                    static int apply(Function<String, Integer> f, String s) { return f.apply(s); }
                    public static void main(String[] args) {
                        Retrievers r = new Retrievers(5, 0.5);
                        Integer boxed = 7;
                        System.out.println(r.maxResults.apply("q") + " " + r.minScore.apply("q") + " "
                                           + apply(s -> boxed, "x"));
                    }
                }
                """);
    }

    /**
     * An enum C# declares as a class, with a constant ARRAY: C#'s Array, which hides System.Array in the class, where
     * the printed valueOf finds the constant (fernflower's StructTypePathEntry.Kind, CS1061).
     */
    @Test
    public void enumConstantNamedArray() {
        behaves("PathEntries", """
                package org.example.paths;
                public class PathEntries {
                    enum Kind {
                        ARRAY(0), NESTED(1), TYPE(3);
                        private final int id;
                        Kind(int id) { this.id = id; }
                        int id() { return id; }
                    }
                    public static void main(String[] args) {
                        System.out.println(Kind.valueOf("ARRAY").id() + " " + Kind.valueOf("TYPE").id() + " "
                                           + Kind.values().length);
                    }
                }
                """);
    }

    /**
     * URLEncoder.encode and URLDecoder.decode, of a charset's name and of a Charset, are the compatibility library's
     * form encoding, Java's exactly: letters, digits and ".-*_" stay, a space is "+", other bytes "%XX"; a bad escape
     * throws. Serializable as a type argument is any object (nacos's ServiceInfo and LockInstance).
     */
    @Test
    public void urlEncoderAndSerializable() {
        behaves("FormEncoding", """
                package org.example.forms;
                import java.io.Serializable;
                import java.io.UnsupportedEncodingException;
                import java.net.URLDecoder;
                import java.net.URLEncoder;
                import java.nio.charset.StandardCharsets;
                import java.util.HashMap;
                import java.util.Map;
                public class FormEncoding {
                    public static void main(String[] args) throws UnsupportedEncodingException {
                        String raw = "group@@name a+b/c?d=é~!*'()._-";
                        String encoded = URLEncoder.encode(raw, "UTF-8");
                        System.out.println(encoded);
                        System.out.println(URLEncoder.encode(raw, StandardCharsets.UTF_8).equals(encoded));
                        System.out.println(URLDecoder.decode(encoded, "UTF-8").equals(raw) + " "
                                           + URLDecoder.decode("a+b%20c", StandardCharsets.UTF_8));
                        try {
                            URLDecoder.decode("bad%2", "UTF-8");
                            System.out.println("decoded");
                        } catch (IllegalArgumentException e) {
                            System.out.println("illegal");
                        }
                        Map<String, Serializable> params = new HashMap<>();
                        params.put("n", 3);
                        params.put("s", "x");
                        System.out.println(params.size() + " " + params.get("s"));
                    }
                }
                """);
    }

    /**
     * Object.wait(timeout) in a synchronized method, of the implicit this: the compatibility library's JavaThreads.Wait,
     * which waits for ever at 0, as Java's, where Monitor.Wait's 0 does not (nacos's DefaultRequestFuture).
     */
    @Test
    public void waitWithTimeout() {
        behaves("Futures", """
                package org.example.futures;
                public class Futures {
                    private boolean done;
                    private String response;
                    synchronized String get(long timeout) throws InterruptedException {
                        long end = System.currentTimeMillis() + timeout;
                        long waitTime = timeout;
                        while (!done && waitTime > 0) {
                            wait(waitTime);
                            waitTime = end - System.currentTimeMillis();
                        }
                        return done ? response : "timeout";
                    }
                    synchronized String getForever() throws InterruptedException {
                        while (!done) wait(0);
                        return response;
                    }
                    synchronized void complete(String r) {
                        response = r;
                        done = true;
                        notifyAll();
                    }
                    public static void main(String[] args) throws InterruptedException {
                        Futures f = new Futures();
                        System.out.println(f.get(20));
                        Thread t = new Thread(() -> {
                            try {
                                Thread.sleep(30);
                            } catch (InterruptedException e) {
                                return;
                            }
                            f.complete("ok");
                        });
                        t.start();
                        System.out.println(f.getForever() + " " + f.get(10));
                        t.join();
                    }
                }
                """);
    }

    /**
     * An abstract class that implements a generic interface raw, {@code implements RequestCallBack} of a
     * {@code RequestCallBack<T extends Response>}, and leaves its methods to subclasses: C# has the interface as
     * {@code IRequestCallBack<Response>} and the redeclared methods with Response, the bound, for T, which is not in
     * scope (nacos's AbstractRequestCallBack, CS0246); an unbounded parameter is object.
     */
    @Test
    public void abstractRedeclarationOfRawInterface() {
        behaves("CallBacks", """
                package org.example.callbacks;
                public class CallBacks {
                    static class Response {
                        String text() { return "response"; }
                    }
                    interface RequestCallBack<T extends Response> {
                        long getTimeout();
                        void onResponse(T response);
                    }
                    interface Sink<E> {
                        void accept(E e);
                    }
                    @SuppressWarnings("rawtypes")
                    abstract static class AbstractRequestCallBack implements RequestCallBack, Sink {
                        public long getTimeout() { return 3000L; }
                    }
                    public static void main(String[] args) {
                        StringBuilder sb = new StringBuilder();
                        AbstractRequestCallBack cb = new AbstractRequestCallBack() {
                            public void onResponse(Response response) { sb.append(response.text()); }
                            public void accept(Object e) { sb.append(" ").append(e); }
                        };
                        cb.onResponse(new Response());
                        cb.accept("x");
                        System.out.println(sb + " " + cb.getTimeout());
                    }
                }
                """);
    }

    /**
     * clear() of a {@code Collection<?>} and a {@code Set<?>}, C#'s non-generic IEnumerable: the collection's own
     * Clear, through its ICollection where it is generic (timefold's CollectionInverseVariableListener, CS1061).
     */
    @Test
    public void clearOfWildcardCollection() {
        behaves("Inverses", """
                package org.example.inverses;
                import java.util.ArrayList;
                import java.util.Collection;
                import java.util.LinkedHashSet;
                import java.util.List;
                import java.util.Set;
                public class Inverses {
                    static Collection<?> inverse(Object o) {
                        return o instanceof List<?> l ? l : (Set<?>) o;
                    }
                    public static void main(String[] args) {
                        List<String> list = new ArrayList<>(List.of("a", "b"));
                        Set<Integer> set = new LinkedHashSet<>(Set.of(1, 2, 3));
                        inverse(list).clear();
                        Set<?> s = set;
                        System.out.println(list.size() + " " + s.size());
                        inverse(set).clear();
                        System.out.println(set.isEmpty());
                    }
                }
                """);
    }

    /**
     * A compound assignment to an array's element of a byte, a short or a char with an int that does not fit,
     * {@code bytes[i] |= 255} (iText kernel's PdfType0Font, CCITTFaxDecodeFilter): Java narrows the result, C# accepts
     * the operand narrowed, {@code unchecked((sbyte) 255)}, which for {@code + - * & | ^} gives the same low bits.
     * Java's run and .NET's print the same.
     */
    @Test
    public void narrowingCompoundOfElement() {
        String cs = behaves("Bits", """
                package org.example.bits;
                public class Bits {
                    public static void main(String[] args) {
                        byte[] bytes = new byte[3];
                        short[] shorts = new short[2];
                        char[] chars = { 'a', 'b' };
                        int n = args.length + 300;
                        for (int i = 0; i < 2; i++) { bytes[i] |= 255; }
                        bytes[1] ^= 0xf0;
                        bytes[2] += n;
                        shorts[0] -= 70000;
                        shorts[1] *= n;
                        chars[1] += n;
                        System.out.println(bytes[0] + " " + bytes[1] + " " + bytes[2] + " " + shorts[0] + " " + shorts[1]
                                           + " " + (int) chars[1]);
                    }
                }
                """);
        contains(cs, "bytes[i] |= unchecked((sbyte) 255);");
        contains(cs, "bytes[2] += (sbyte) n;");
        contains(cs, "chars[1] += (char) n;");
    }

    /**
     * A synchronized getter that is a property carries its {@code [MethodImpl(MethodImplOptions.Synchronized)]} on the
     * get accessor, where C# allows it (CS0592; iText kernel's XMPSchemaRegistryImpl.getNamespaces); a synchronized
     * method keeps it on itself. Java's run and .NET's print the same.
     */
    @Test
    public void synchronizedGetter() {
        String cs = behaves("Registry", """
                package org.example.registry;
                import java.util.HashMap;
                import java.util.Map;
                import java.util.TreeMap;
                public class Registry {
                    interface Prefixes {
                        Map<String, String> getNamespaces();
                        int getCount();
                    }
                    static final class Impl implements Prefixes {
                        private final Map<String, String> prefixes = new HashMap<>();
                        public synchronized Map<String, String> getNamespaces() {
                            return new TreeMap<>(prefixes);
                        }
                        public synchronized int getCount() {
                            int n = prefixes.size();
                            return n;
                        }
                        public synchronized void register(String prefix, String namespace) {
                            prefixes.put(prefix, namespace);
                        }
                    }
                    public static void main(String[] args) {
                        Impl r = new Impl();
                        r.register("b", "B");
                        r.register("a", "A");
                        Prefixes p = r;
                        System.out.println(p.getNamespaces().keySet().iterator().next() + " " + p.getCount());
                    }
                }
                """);
        contains(cs, "[MethodImpl(MethodImplOptions.Synchronized)] get => new SortedDictionary<");
        contains(cs, "{ [MethodImpl(MethodImplOptions.Synchronized)] get {");
        contains(cs, "[MethodImpl(MethodImplOptions.Synchronized)]\n        public void Register(");
    }

    /**
     * A wildcard that says no more than the type parameter's own bounds, {@code Point<? extends Number>} of
     * {@code Point<T extends Number & Comparable<T>>} (iText kernel's Clipper), is captured with those bounds:
     * {@code Close<T, T2>(Point<T> a, Point<T2> b) where T : IConvertible, IComparable<T> where T2 : ...}, which a
     * LongPoint and a DoublePoint both are. Java's run and .NET's print the same.
     */
    @Test
    public void wildcardOfOwnBound() {
        String cs = behaves("Points", """
                package org.example.points;
                public class Points {
                    abstract static class Point<T extends Number & Comparable<T>> {
                        protected T x;
                        protected T y;
                        Point(T x, T y) { this.x = x; this.y = y; }
                        boolean less(Point<T> other) { return x.compareTo(other.x) < 0; }
                    }
                    static final class LongPoint extends Point<Long> { LongPoint(long x, long y) { super(x, y); } }
                    static final class DoublePoint extends Point<Double> { DoublePoint(double x, double y) { super(x, y); } }
                    static double distance(Point<? extends Number> a, Point<? extends Number> b) {
                        double dx = a.x.doubleValue() - b.x.doubleValue();
                        double dy = a.y.doubleValue() - b.y.doubleValue();
                        return Math.sqrt(dx * dx + dy * dy);
                    }
                    static boolean close(Point<?> a, double limit) { return a.x.doubleValue() < limit; }
                    public static void main(String[] args) {
                        LongPoint p = new LongPoint(3, 4);
                        DoublePoint q = new DoublePoint(0.0, 0.0);
                        System.out.println(distance(p, q) + " " + distance(q, q) + " " + close(p, 5) + " "
                                           + p.less(new LongPoint(4, 0)));
                    }
                }
                """);
        contains(cs, "where T : IConvertible, IComparable<T>");
        contains(cs, "where T2 : IConvertible, IComparable<T2>");
    }

    @Test
    public void lambdasAndCapture() {
        behaves("Lambdas", """
                package a;
                import java.util.ArrayList;
                import java.util.List;
                import java.util.function.Function;
                import java.util.function.Supplier;
                class Lambdas {
                    public static void main(String[] args) {
                        List<Supplier<Integer>> suppliers = new ArrayList<>();
                        for (int i = 0; i < 3; i++) {
                            int j = i;
                            suppliers.add(() -> j * 10);
                        }
                        for (var s : suppliers) System.out.println(s.get());
                        Function<Integer, Integer> twice = x -> x * 2;
                        Function<Integer, Integer> plus = x -> x + 1;
                        System.out.println(twice.andThen(plus).apply(5) + " " + twice.compose(plus).apply(5));
                    }
                }
                """);
    }

    @Test
    public void streams() {
        behaves("Streams", """
                package a;
                import java.util.List;
                import java.util.stream.Collectors;
                class Streams {
                    public static void main(String[] args) {
                        List<String> words = List.of("pear", "apple", "fig", "apple", "kiwi");
                        System.out.println(words.stream().filter(w -> w.length() > 3).map(String::toUpperCase)
                                .collect(Collectors.joining(", ", "[", "]")));
                        System.out.println(words.stream().distinct().sorted().collect(Collectors.toList()));
                        System.out.println(words.stream().mapToInt(String::length).sum());
                        System.out.println(words.stream().filter(w -> w.startsWith("a")).count());
                        System.out.println(words.stream().reduce("", (a, b) -> a + b.charAt(0)));
                        System.out.println(words.stream().anyMatch(w -> w.equals("fig")));
                    }
                }
                """);
    }

    @Test
    public void maps() {
        behaves("Maps", """
                package a;
                import java.util.ArrayList;
                import java.util.List;
                import java.util.Map;
                import java.util.TreeMap;
                class Maps {
                    public static void main(String[] args) {
                        Map<String, Integer> counts = new TreeMap<>();
                        for (String w : "b a c a b a".split(" ")) counts.merge(w, 1, Integer::sum);
                        for (var e : counts.entrySet()) System.out.println(e.getKey() + "=" + e.getValue());
                        System.out.println(counts.getOrDefault("z", -1) + " " + counts.get("z"));
                        System.out.println(counts.put("a", 9) + " " + counts.put("q", 1));
                        Map<Integer, List<String>> groups = new TreeMap<>();
                        groups.computeIfAbsent(1, k -> new ArrayList<>()).add("x");
                        groups.computeIfAbsent(1, k -> new ArrayList<>()).add("y");
                        System.out.println(groups.get(1).size() + " " + counts.containsKey("q"));
                    }
                }
                """);
    }

    /**
     * A HashMap's and a HashSet's iteration order is unspecified in Java and in .NET alike, and differs: Java's
     * follows the hash buckets, .NET's Dictionary and HashSet the insertions. The translation keeps C#'s (decided 9 Nov
     * 2026, #188): what this holds is the contents, which code relying on no order sees the same; the order is sorted
     * here before it is printed.
     */
    @Test
    public void hashCollectionsContents() {
        behaves("HashContents", """
                package a;
                import java.util.ArrayList;
                import java.util.Collections;
                import java.util.HashMap;
                import java.util.HashSet;
                import java.util.List;
                import java.util.Map;
                import java.util.Set;
                class HashContents {
                    public static void main(String[] args) {
                        Map<String, Integer> map = new HashMap<>();
                        for (String k : new String[]{"banana", "apple", "cherry", "date"}) map.put(k, k.length());
                        map.remove("cherry");
                        List<String> keys = new ArrayList<>(map.keySet());
                        Collections.sort(keys);
                        System.out.println(String.join(",", keys) + " " + map.size() + " " + map.get("date"));
                        Set<Integer> set = new HashSet<>();
                        for (int i : new int[]{40, 3, 17, 1, 3}) set.add(i);
                        List<Integer> sorted = new ArrayList<>(set);
                        Collections.sort(sorted);
                        System.out.println(sorted + " " + set.contains(17) + " " + set.contains(2));
                    }
                }
                """);
    }

    /**
     * A TreeMap's and a TreeSet's order is specified: the keys' compareTo, for Strings by UTF-16 code unit ("B"
     * before "a"). C#'s SortedDictionary and SortedSet take a JavaComparer for keys that may be Strings, where the
     * default comparer is the culture's; keys of a number keep the default, which is Java's order.
     */
    @Test
    public void sortedCollectionsOfStrings() {
        String cs = behaves("SortedStrings", """
                package a;
                import java.util.List;
                import java.util.Map;
                import java.util.Set;
                import java.util.TreeMap;
                import java.util.TreeSet;
                class SortedStrings {
                    public static void main(String[] args) {
                        Map<String, Integer> map = new TreeMap<>();
                        for (String k : List.of("b", "B", "a", "A", "_", "1", "é")) map.put(k, k.length());
                        System.out.println(String.join(",", map.keySet()));
                        Set<String> set = new TreeSet<>(List.of("beta", "Alpha", "alpha", "Beta"));
                        System.out.println(set);
                        TreeMap<Integer, String> numbers = new TreeMap<>(Map.of(10, "x", 9, "y", -1, "z"));
                        System.out.println(numbers.firstKey() + " " + numbers.keySet());
                    }
                }
                """);
        contains(cs, "new SortedDictionary<string, int>(JavaComparer<string>.Natural)");
        contains(cs, "new SortedDictionary<int, string>(");
        assertFalse(cs.contains("JavaComparer<int>"), cs);
    }

    @Test
    public void concurrentModification() {
        behaves("Modification", """
                package a;
                import java.util.ArrayList;
                import java.util.List;
                class Modification {
                    public static void main(String[] args) {
                        List<Integer> list = new ArrayList<>(List.of(1, 2, 3));
                        list.removeIf(i -> i == 2);
                        System.out.println(list);
                        for (Integer i : list) {
                            if (i == 1) list.add(4);
                        }
                    }
                }
                """);
    }

    @Test
    public void initializationOrder() {
        behaves("Init", """
                package a;
                class Init {
                    static abstract class Base {
                        protected final String tag = log("base field");
                        Base() {
                            log("base constructor");
                            describe();
                        }
                        abstract void describe();
                    }
                    static final class Derived extends Base {
                        private String name = log("derived field");
                        Derived() {
                            log("derived constructor " + name);
                        }
                        void describe() { log("describe, name set: " + (name != null)); }
                    }
                    static String log(String s) {
                        System.out.println(s);
                        return s;
                    }
                    public static void main(String[] args) {
                        new Derived();
                    }
                }
                """);
    }

    @Test
    public void stringBuilder() {
        behaves("Builder", """
                package a;
                class Builder {
                    public static void main(String[] args) {
                        StringBuilder sb = new StringBuilder("hello");
                        sb.insert(0, '>').append(1).append('c').append(2.5).append(true).append((Object) null);
                        System.out.println(sb);
                        sb.setLength(6);
                        System.out.println(sb.reverse() + " " + sb.length());
                        sb.deleteCharAt(0).setCharAt(0, 'L');
                        System.out.println(sb.toString() + sb.indexOf("e"));
                    }
                }
                """);
    }

    @Test
    public void innerAndAnonymous() {
        behaves("Inner", """
                package a;
                import java.util.Comparator;
                import java.util.ArrayList;
                import java.util.List;
                class Inner {
                    private int base = 10;
                    class Adder {
                        int add(int x) { return base + x; }
                    }
                    interface Greeter {
                        String name();
                        default String greet() { return "hi " + name(); }
                    }
                    public static void main(String[] args) {
                        Inner outer = new Inner();
                        Inner.Adder adder = outer.new Adder();
                        outer.base = 20;
                        System.out.println(adder.add(1));
                        Greeter g = new Greeter() {
                            public String name() { return "anon"; }
                        };
                        System.out.println(g.greet());
                        List<String> list = new ArrayList<>(List.of("ccc", "a", "bb"));
                        list.sort(new Comparator<String>() {
                            public int compare(String x, String y) { return Integer.compare(x.length(), y.length()); }
                        });
                        System.out.println(list);
                    }
                }
                """);
    }

    @Test
    public void labelledLoops() {
        behaves("Labels", """
                package a;
                class Labels {
                    public static void main(String[] args) {
                        outer:
                        for (int i = 0; i < 4; i++) {
                            for (int j = 0; j < 4; j++) {
                                if (j == 2) continue outer;
                                if (i == 3) break outer;
                                System.out.print(i + "" + j + " ");
                            }
                        }
                        System.out.println();
                        int k = 0;
                        do { k += 3; } while (k < 10);
                        System.out.println(k);
                    }
                }
                """);
    }

    @Test
    public void ternaryPromotion() {
        behaves("Ternary", """
                package a;
                class Ternary {
                    public static void main(String[] args) {
                        boolean t = args.length == 0;
                        Object o = t ? 1 : 2.0;
                        System.out.println(o);
                        Integer nothing = null;
                        Integer some = t ? nothing : Integer.valueOf(0);
                        System.out.println(some);
                        char c = 'a';
                        System.out.println(t ? c : 0);
                        System.out.println(t ? 'b' : c);
                    }
                }
                """);
    }

    @Test
    public void arrays() {
        behaves("ArrayProbe", """
                package a;
                class ArrayProbe {
                    public static void main(String[] args) {
                        int[][] grid = new int[2][3];
                        grid[1][2] = 5;
                        System.out.println(java.util.Arrays.deepToString(grid));
                        String[] names = new String[2];
                        System.out.println((names[0] == null) + " " + names.length);
                        long[] ls = {3, 1, 2};
                        java.util.Arrays.fill(ls, 1, 3, 7);
                        System.out.println(java.util.Arrays.toString(ls));
                        int[] copy = java.util.Arrays.copyOf(new int[]{1, 2}, 4);
                        System.out.println(java.util.Arrays.toString(copy) + java.util.Arrays.equals(copy, new int[]{1, 2, 0, 0}));
                        System.out.println(names[2]);
                    }
                }
                """);
    }

    @Test
    public void tryWithResources() {
        behaves("Resources", """
                package a;
                class Resources {
                    record Resource(String name) implements AutoCloseable {
                        Resource {
                            System.out.println("open " + name);
                        }
                        public void close() { System.out.println("close " + name); }
                    }
                    public static void main(String[] args) {
                        try (Resource a = new Resource("a"); Resource b = new Resource("b")) {
                            System.out.println("body " + a.name() + b.name());
                            throw new IllegalStateException("x");
                        } catch (IllegalStateException e) {
                            System.out.println("caught " + e.getMessage());
                        } finally {
                            System.out.println("finally");
                        }
                    }
                }
                """);
    }

    @Test
    public void optionals() {
        behaves("Optionals", """
                package a;
                import java.util.Optional;
                class Optionals {
                    public static void main(String[] args) {
                        Optional<String> some = Optional.of("x");
                        Optional<String> none = Optional.empty();
                        System.out.println(some.map(s -> s + "!").orElse("none") + " " + none.map(s -> s + "!").orElse("none"));
                        System.out.println(some.isPresent() + " " + none.isEmpty() + " " + Optional.ofNullable(null).isPresent());
                        System.out.println(none.orElseGet(() -> "lazy"));
                        System.out.println(none.get());
                    }
                }
                """);
    }

    @Test
    public void genericsAndVarargs() {
        behaves("Generics", """
                package a;
                import java.util.ArrayList;
                import java.util.List;
                class Generics {
                    static <T extends Comparable<T>> T max(List<T> list) {
                        T best = list.get(0);
                        for (T t : list) if (t.compareTo(best) > 0) best = t;
                        return best;
                    }
                    static int sum(int... xs) {
                        int s = 0;
                        for (int x : xs) s += x;
                        return s;
                    }
                    static String count(Object... xs) { return xs.length + ""; }
                    public static void main(String[] args) {
                        System.out.println(max(List.of(3, 9, 2)) + " " + max(List.of("b", "c", "a")));
                        System.out.println(sum() + " " + sum(1) + " " + sum(1, 2, 3) + " " + sum(new int[]{4, 5}));
                        System.out.println(count("a", "b") + count() + count((Object) new String[]{"x", "y"}));
                        List<? extends Number> nums = new ArrayList<>(List.of(1, 2.5));
                        double total = 0;
                        for (Number n : nums) total += n.doubleValue();
                        System.out.println(total);
                    }
                }
                """);
    }

    /**
     * An inner class of a generic class whose type javac infers (a var, a call's result, a field of the outer's own
     * instantiation, a subclass creating its base's inner class) carries the outer type's arguments first (#142).
     */
    @Test
    public void innerClassOfGenericOuter() {
        String cs = behaves("InnerOfGeneric", """
                package a;
                import java.util.ArrayList;
                import java.util.List;
                class InnerOfGeneric {
                    static class Store<T> {
                        final List<Entry> entries = new ArrayList<>();
                        class Entry {
                            final T value;
                            Entry(T value) { this.value = value; }
                            T value() { return value; }
                        }
                        Entry add(T value) {
                            Entry e = new Entry(value);
                            entries.add(e);
                            return e;
                        }
                        Entry first() { return entries.get(0); }
                    }
                    static class Outer<A> {
                        class Mid<B> {
                            class Inner {
                                String show(A a, B b) { return a + "/" + b; }
                            }
                            Inner inner() { return new Inner(); }
                        }
                        Mid<Integer> mid() { return new Mid<>(); }
                    }
                    static class Base<K, V> {
                        class Values {
                            int size() { return 7; }
                        }
                    }
                    static class Derived extends Base<String, Integer> {
                        int count() { return new Values().size(); }
                    }
                    public static void main(String[] args) {
                        Store<String> store = new Store<>();
                        var e = store.add("x");
                        store.add("y");
                        var f = store.first();
                        System.out.println(e.value() + f.value() + store.entries.size());
                        for (var entry : store.entries) System.out.println(entry.value().length());
                        var inner = new Outer<String>().mid().inner();
                        System.out.println(inner.show("a", 3));
                        System.out.println(new Derived().count());
                    }
                }
                """);
        assertFalse(cs.contains("Base<K, V>.Values"), cs);
    }

    /**
     * A LinkedHashSet iterates in insertion order also after a removal, where .NET's HashSet reuses the removed
     * element's slot (#188).
     */
    @Test
    public void linkedHashSetOrder() {
        String cs = behaves("LinkedSet", """
                package a;
                import java.util.ArrayList;
                import java.util.LinkedHashSet;
                import java.util.List;
                import java.util.SequencedSet;
                import java.util.Set;
                class LinkedSet {
                    public static void main(String[] args) {
                        Set<String> set = new LinkedHashSet<>();
                        for (String s : List.of("d", "a", "c", "b")) set.add(s);
                        set.remove("a");
                        set.add("e");
                        set.add("a");
                        System.out.println(set);
                        System.out.println(set.add("c") + " " + set.contains("e") + " " + set.size());
                        LinkedHashSet<Integer> numbers = new LinkedHashSet<>(List.of(5, 3, 9, 1));
                        numbers.removeAll(List.of(3));
                        numbers.addAll(List.of(3, 7));
                        numbers.retainAll(List.of(1, 3, 5, 7));
                        System.out.println(numbers + " " + numbers.getFirst() + " " + numbers.getLast());
                        SequencedSet<String> sequenced = new LinkedHashSet<>(16);
                        sequenced.add("z");
                        sequenced.add("y");
                        List<String> copy = new ArrayList<>(sequenced);
                        System.out.println(copy);
                        StringBuilder sb = new StringBuilder();
                        for (String s : set) sb.append(s);
                        System.out.println(sb);
                        System.out.println(set.stream().map(String::toUpperCase).toList());
                    }
                }
                """);
        contains(cs, "JavaLinkedHashSet<string>");
    }

    /**
     * A HashSet variable, parameter or result that Java assigns a LinkedHashSet: both are JavaLinkedHashSet. (A
     * HashMap field holding a LinkedHashMap stays a gap: Dictionary and OrderedDictionary are unrelated.)
     */
    @Test
    public void linkedIntoHashDeclared() {
        String cs = behaves("LinkedIntoHash", """
                package a;
                import java.util.HashSet;
                import java.util.LinkedHashMap;
                import java.util.LinkedHashSet;
                import java.util.Map;
                class LinkedIntoHash {
                    private final Map<Integer, String> names = new LinkedHashMap<>();
                    static HashSet<String> fill(HashSet<String> set) {
                        set.add("q");
                        set.add("p");
                        return set;
                    }
                    public static void main(String[] args) {
                        HashSet<String> set = new LinkedHashSet<>();
                        set.add("z");
                        HashSet<String> filled = fill(set);
                        filled.remove("z");
                        filled.add("z");
                        System.out.println(filled);
                        LinkedIntoHash h = new LinkedIntoHash();
                        h.names.put(3, "c");
                        h.names.put(1, "a");
                        System.out.println(h.names);
                        HashSet<String> plain = new HashSet<>();
                        plain.add("x");
                        System.out.println(plain.contains("x") + " " + fill(new HashSet<>()).size());
                    }
                }
                """);
        contains(cs, "JavaLinkedHashSet<string> set = new JavaLinkedHashSet<string>();");
    }

    /** {@code Objects.requireNonNull(x, () -> message)}: the supplier is called for the message, only when x is null. */
    @Test
    public void requireNonNullWithSupplier() {
        String cs = behaves("RequireSupplied", """
                package a;
                import java.util.Objects;
                class RequireSupplied {
                    static int calls;
                    static String message(String what) {
                        calls++;
                        return "no " + what;
                    }
                    public static void main(String[] args) {
                        String given = args.length == 0 ? "here" : null;
                        String present = Objects.requireNonNull(given, () -> message("x"));
                        System.out.println(present + " " + calls);
                        Objects.requireNonNull(present, () -> message("y"));
                        System.out.println(calls);
                        String absent = args.length == 0 ? null : "there";
                        Objects.requireNonNull(absent, () -> message("z"));
                    }
                }
                """);
        contains(cs, "?? throw new NullReferenceException(Message(\"z\"))");
    }

    /**
     * #190: a template's argument beside {@code ??} keeps its grouping. {@code args.length == 0 ? "here" : null}
     * before {@code ?? throw}, and a conditional after {@code ??}, are parenthesized: C#'s {@code ??} binds tighter
     * than {@code ?:}.
     */
    @Test
    public void conditionalBesideCoalescing() {
        String cs = behaves("CoalesceConditional", """
                package a;
                import java.util.Objects;
                class CoalesceConditional {
                    static final class Fallback { String value() { return "fallback"; } }
                    public static void main(String[] args) {
                        String present = Objects.requireNonNull(args.length == 0 ? "here" : null);
                        String given = args.length > 0 ? args[0] : null;
                        String chosen = Objects.requireNonNullElse(given, present.isEmpty() ? "empty" : "full");
                        // a supplier beside ??, a callee: not parenthesized as an operand (timefold's
                        // orElseGet(range::getStartSplitPoint))
                        Fallback fallback = new Fallback();
                        String supplied = Objects.requireNonNullElseGet(given, fallback::value);
                        System.out.println(present + " " + chosen + " " + supplied);
                    }
                }
                """);
        contains(cs, "(args.Length == 0 ? \"here\" : default) ?? throw new NullReferenceException()");
        contains(cs, "given ?? ((present.Length == 0) ? \"empty\" : \"full\")");
    }

    /**
     * #190: a template's {@code $2()} calls the supplier argument. A lambda, or a bound method reference that prints
     * as one (a JDK member's translation, a property), cannot be called where it is written: the call is written in
     * its place, {@code given ?? s.Trim()}.
     */
    @Test
    public void supplierLambdaCalledInTemplate() {
        String cs = behaves("SupplierCallee", """
                package a;
                import java.util.Objects;
                import java.util.Optional;
                class SupplierCallee {
                    record Named(String name) { }
                    public static void main(String[] args) {
                        String given = args.length > 0 ? args[0] : null;
                        String s = "  padded  ";
                        String a = Objects.requireNonNullElseGet(given, s::trim);
                        String b = Objects.requireNonNullElseGet(given, () -> "lambda");
                        String c = Optional.ofNullable(given).orElseGet(() -> "other");
                        String d = Objects.requireNonNull(s, () -> "message");
                        Named named = new Named("named");
                        String e = Objects.requireNonNullElseGet(given, named::name);
                        System.out.println(a + " " + b + " " + c + " " + d.length() + " " + e);
                    }
                }
                """);
        contains(cs, "given ?? s.Trim()");
        contains(cs, "given ?? named.Name");
    }

    /**
     * A functional interface nested in an interface is implicitly public in Java: the hoisted delegate is public, as
     * the interface's public static method that takes it needs (CS0051).
     */
    @Test
    public void delegateNestedInInterface() {
        String cs = behaves("NestedDelegate", """
                package a;
                public class NestedDelegate {
                    public interface Impacter<T> {
                        T impact(int weight);
                        static <T> Impacter<T> of(Weigher<T> weigher) {
                            return w -> weigher.weigh(w, 2);
                        }
                        interface Weigher<T> {
                            T weigh(int weight, int factor);
                        }
                    }
                    public static void main(String[] args) {
                        Impacter<String> impacter = Impacter.of((w, f) -> "w" + (w * f));
                        System.out.println(impacter.impact(21));
                    }
                }
                """);
        contains(cs, "public delegate T Weigher<out T>(int weight, int factor);");
    }

    /**
     * Java's unchecked cast between constructions of a list, {@code (List<V>) values} of a {@code List<Object>} and
     * {@code (List<T>) list} of a {@code List<U>}: the list itself where it is the target's, else a copy, where C#
     * has no conversion and its {@code List<object>} is no {@code List<V>}.
     */
    @Test
    public void uncheckedListCasts() {
        String cs = behaves("UncheckedLists", """
                package a;
                import java.util.ArrayList;
                import java.util.List;
                class UncheckedLists {
                    static Object stored = new ArrayList<Object>(List.of("b", "a"));
                    @SuppressWarnings("unchecked")
                    static List<Object> objects() {
                        return (List<Object>) stored;
                    }
                    @SuppressWarnings("unchecked")
                    static <V> List<V> values() {
                        return (List<V>) objects();
                    }
                    @SuppressWarnings("unchecked")
                    static <T, U> List<T> same(List<U> list) {
                        return (List<T>) list;
                    }
                    public static void main(String[] args) {
                        List<String> strings = UncheckedLists.<String>values();
                        System.out.println(strings.size() + " " + strings.get(0));
                        List<String> again = UncheckedLists.<String, String>same(strings);
                        System.out.println(again == strings);
                    }
                }
                """);
        contains(cs, "JavaCollections.UncheckedList<T>(list)");
        contains(cs, "JavaCollections.UncheckedList<V>(Objects())");
    }

    /**
     * Arrays.sort: Java's natural order (ordinal strings), stable for objects, with a comparator and a range;
     * Collections.emptySortedMap.
     */
    @Test
    public void arraysSort() {
        String cs = behaves("ArraySorts", """
                package a;
                import java.util.Arrays;
                import java.util.Collections;
                import java.util.Comparator;
                import java.util.SortedMap;
                class ArraySorts {
                    public static void main(String[] args) {
                        String[] words = { "b", "B", "a", "A", "_" };
                        Arrays.sort(words);
                        System.out.println(String.join(",", words));
                        String[] byLength = { "ccc", "a", "bb", "dd", "e", "fff" };
                        Arrays.sort(byLength, Comparator.comparingInt(String::length));
                        System.out.println(String.join(",", byLength));
                        int[] numbers = { 5, 3, 9, 1, 7 };
                        Arrays.sort(numbers, 1, 4);
                        System.out.println(Arrays.toString(numbers));
                        String[] letters = { "d", "b", "e", "a", "c" };
                        Arrays.sort(letters, 1, 5, Comparator.reverseOrder());
                        System.out.println(Arrays.toString(letters));
                        SortedMap<String, Integer> empty = Collections.emptySortedMap();
                        System.out.println(empty.size());
                    }
                }
                """);
        contains(cs, "JavaArrays.Sort(words);");
    }

    /**
     * Library factories timefold uses: EnumSet.of, Predicate.not, LongStream.concat, Stream.builder; and the static
     * method of an interface whose wildcard interface keeps type parameters, in a companion of its own (CS0305).
     */
    @Test
    public void streamAndSetFactories() {
        String cs = behaves("Factories", """
                package a;
                import java.util.Arrays;
                import java.util.EnumSet;
                import java.util.List;
                import java.util.stream.Collectors;
                import java.util.stream.LongStream;
                import java.util.stream.Stream;
                import static java.util.function.Predicate.not;
                class Factories {
                    enum Kind { A, B, C }
                    interface Listener<S> { String hear(S s); default String name() { return "l"; } }
                    interface Note<S, T extends Listener<S>> {
                        static <S> Plain<S> of(S s) { return new Plain<>(s); }
                        S source();
                        String trigger(T listener);
                    }
                    record Plain<S>(S source) implements Note<S, Listener<S>> {
                        public String trigger(Listener<S> listener) { return listener.hear(source); }
                    }
                    static <S> S sourceOf(Note<S, ?> note) { return note.source(); }
                    static boolean empty(String s) { return s.isEmpty(); }
                    public static void main(String[] args) {
                        EnumSet<Kind> kinds = EnumSet.of(Kind.A, Kind.C);
                        System.out.println(kinds.contains(Kind.C) + " " + kinds.contains(Kind.B) + " " + kinds.size());
                        List<String> words = List.of("a", "", "b");
                        System.out.println(words.stream().filter(not(Factories::empty)).collect(Collectors.joining(",")));
                        long[] hard = { 1, 2 };
                        long[] soft = { 3 };
                        long[] levels = LongStream.concat(Arrays.stream(hard), Arrays.stream(soft)).toArray();
                        System.out.println(Arrays.toString(levels));
                        Stream.Builder<Object> b = Stream.builder().add("x");
                        b.add("y");
                        System.out.println(b.build().map(Object::toString).collect(Collectors.joining("+")));
                        Plain<Integer> note = Note.of(7);
                        System.out.println(sourceOf(note) + " " + note.trigger(new Listener<>() { public String hear(Integer i) { return "heard " + i; } }));
                    }
                }
                """);
        contains(cs, "new HashSet<Kind> { Kind.A, Kind.C }");
        contains(cs, "INote.Of(7)");
    }

    /**
     * A functional interface that bounds a type parameter stays an interface, as C# constrains by no delegate
     * (CS0701); a lambda into it is its lambda class.
     */
    @Test
    public void functionalInterfaceAsBound() {
        String cs = behaves("Verifier", """
                package a;
                class Verifier<P extends Verifier.Provider> {
                    interface Provider { String define(int x); }
                    private final P provider;
                    Verifier(P provider) { this.provider = provider; }
                    String verify(int x) { return provider.define(x); }
                    public static void main(String[] args) {
                        Verifier<Provider> v = new Verifier<>(x -> "v" + x);
                        System.out.println(v.verify(3));
                    }
                }
                """);
        contains(cs, "where P : IProvider");
    }

    /**
     * A {@code Collection<?>} is C#'s non-generic {@code IEnumerable} (#191), whose contains(Object) is the compatibility
     * library's over objects (which called itself). Not captured: a field's or a constructor's stays non-generic,
     * and an argument of either cannot go into {@code ICollection<TE>} (langchain4j's IsIn, CS0411).
     */
    @Test
    public void unboundedCollectionParameter() {
        String cs = behaves("Empties", """
                package a;
                import java.util.ArrayList;
                import java.util.Collection;
                import java.util.List;
                class Empties {
                    static boolean isEmpty(Collection<?> c) { return c == null || c.isEmpty(); }
                    static boolean any(Collection<?> left, Collection<?> right) {
                        for (Object o : left) if (right.contains(o)) return true;
                        return false;
                    }
                    public static void main(String[] args) {
                        List<String> words = new ArrayList<>(List.of("a", "b"));
                        List<Integer> numbers = new ArrayList<>(List.of(1, 2));
                        System.out.println(isEmpty(words) + " " + isEmpty(new ArrayList<String>()));
                        System.out.println(any(words, new ArrayList<>(List.of("x", "b"))) + " " + any(numbers, words));
                    }
                }
                """);
        contains(cs, "IsEmpty(IEnumerable c)");
        contains(cs, "c == null || c.IsEmpty()");
    }

    /**
     * #191: a {@code Set<?>} or {@code Collection<?>} takes any collection, a {@code HashSet<T>} too, which C#'s
     * non-generic {@code ICollection} did not (CS1503, timefold's ConfigUtils.isEmptyCollection). Every position
     * alike: a parameter, a field, a constructor's parameter (where capturing the parameters alone failed on
     * langchain4j).
     */
    @Test
    public void setOfWildcardTakesAHashSet() {
        String cs = behaves("Sets", """
                package a;
                import java.util.*;
                class Sets {
                    private final Collection<?> held;
                    Sets(Collection<?> held) { this.held = held; }
                    int heldSize() { return held.size(); }
                    static boolean isEmptyCollection(Collection<?> c) { return c == null || c.isEmpty(); }
                    static int count(Set<?> s) { return s.size(); }
                    static boolean containsAny(Collection<?> a, Set<?> b) {
                        for (Object o : a) if (b.contains(o)) return true;
                        return false;
                    }
                    public static void main(String[] args) {
                        Set<String> names = new HashSet<>(List.of("a", "b"));
                        Set<Integer> none = new LinkedHashSet<>();
                        System.out.println(isEmptyCollection(names) + " " + isEmptyCollection(none) + " " + count(names));
                        System.out.println(containsAny(List.of("x", "b"), names) + " " + containsAny(names, none));
                        System.out.println(new Sets(names).heldSize() + " " + new Sets(List.of(1, 2, 3)).heldSize());
                    }
                }
                """);
        contains(cs, "IsEmptyCollection(IEnumerable c)");
        contains(cs, "Count(IEnumerable s) => s.Size()");
    }

    /**
     * langchain4j's Utils: {@code isNullOrEmpty(Collection<?>)} beside {@code isNullOrEmpty(Iterable<?>)}. Both as
     * {@code IEnumerable} would be one signature (CS0111) and every call ambiguous (CS0121): the collection's stays the
     * non-generic {@code ICollection} there; a set, which is none, takes the Iterable's overload.
     */
    @Test
    public void collectionBesideIterableOverload() {
        String cs = behaves("Utils", """
                package a;
                import java.util.*;
                class Utils {
                    static boolean isNullOrEmpty(Collection<?> c) { return c == null || c.isEmpty(); }
                    static boolean isNullOrEmpty(Iterable<?> i) { return i == null || !i.iterator().hasNext(); }
                    static int count(Set<?> s) { return s.size(); }
                    public static void main(String[] args) {
                        List<String> names = List.of("a", "b");
                        Set<Integer> none = new HashSet<>();
                        System.out.println(isNullOrEmpty(names) + " " + isNullOrEmpty(none) + " " + count(none));
                    }
                }
                """);
        contains(cs, "IsNullOrEmpty(ICollection c)");
        contains(cs, "IsNullOrEmpty(IEnumerable i)");
        contains(cs, "Count(IEnumerable s) => s.Size()");
    }

    /**
     * A method reference into the program's delegate whose parameter is a BigDecimal: the lambda's typed parameter is
     * the delegate's {@code decimal?}, which picks the overload (CS1661 with {@code decimal}).
     */
    @Test
    public void methodReferenceIntoBigDecimalDelegate() {
        String cs = behaves("Inliner", """
                package a;
                import java.math.BigDecimal;
                class Inliner {
                    interface LongImpact {
                        String impact(Inliner context, long weight);
                    }
                    interface DecimalImpact {
                        String impact(Inliner context, BigDecimal weight);
                    }
                    static String of(Inliner context, LongImpact f) {
                        return "long " + f.impact(context, 3L);
                    }
                    static String of(Inliner context, DecimalImpact f) {
                        return "decimal " + f.impact(context, new BigDecimal("2.5"));
                    }
                    String change(BigDecimal weight) {
                        return "d" + weight.add(BigDecimal.ONE).intValue();
                    }
                    String change(long weight) {
                        return Long.toString(weight + 1);
                    }
                    public static void main(String[] args) {
                        Inliner i = new Inliner();
                        System.out.println(of(i, (DecimalImpact) Inliner::change));
                        System.out.println(of(i, (LongImpact) Inliner::change));
                    }
                }
                """);
        contains(cs, "decimal? p1");
        // a template's argument as a receiver is enclosed: Long.toString(weight + 1)
        contains(cs, "(weight + 1).ToString()");
    }

    /**
     * An inner class that uses its enclosing instance only through a written {@code Outer.this}, or only by creating a
     * sibling inner class with {@code Sibling::new}, takes an outer like any other (maddi's EnclosingInstance): the
     * written form was tested the wrong way round, and the reference form not at all.
     */
    @Test
    public void enclosingInstanceWrittenOrPassedOn() {
        behaves("Registry", """
                package a;
                import java.util.function.Supplier;
                class Registry {
                    private final String name;
                    Registry(String name) { this.name = name; }
                    String label() { return name; }
                    class Counter {
                        String describe() { return "counter of " + label(); }
                    }
                    class Self {
                        Registry owner() { return Registry.this; }
                    }
                    class Factory {
                        Supplier<Counter> counters() { return Counter::new; }
                    }
                    public static void main(String[] args) {
                        Registry r = new Registry("main");
                        System.out.println(r.new Self().owner().label());
                        System.out.println(r.new Factory().counters().get().describe());
                    }
                }
                """);
    }

    /**
     * A small immutable class with its own equals, and a record, that nothing compares by reference or with null: C#'s
     * readonly struct and readonly record struct (CSharpStructs). A class compared with {@code ==} stays a class.
     */
    @Test
    public void valueClassesAsStructs() {
        String cs = behaves("Points", """
                package a;
                import java.util.HashMap;
                import java.util.HashSet;
                import java.util.Map;
                import java.util.Set;
                class Points {
                    static final class Point {
                        private final int x;
                        private final int y;
                        Point(int x, int y) { this.x = x; this.y = y; }
                        Point plus(Point o) { return new Point(x + o.x, y + o.y); }
                        protected int sum() { return x + y; }
                        @Override public boolean equals(Object o) {
                            if (this == o) return true;
                            return o instanceof Point p && p.x == x && p.y == y;
                        }
                        @Override public int hashCode() { return 31 * x + y; }
                        @Override public String toString() { return "(" + x + "," + y + ")"; }
                    }
                    record Span(Point from, Point to) { }
                    static final class Ticket {
                        private final int n;
                        Ticket(int n) { this.n = n; }
                        @Override public boolean equals(Object o) { return o instanceof Ticket t && t.n == n; }
                        @Override public int hashCode() { return n; }
                    }
                    static boolean same(Ticket a, Ticket b) { return a == b; }
                    record Version(int major) implements Comparable<Version> {
                        public int compareTo(Version o) { return Integer.compare(major, o.major); }
                    }
                    // new Key() would be a struct's default, no empty array: a class
                    record Key(Object... parts) { }
                    public static void main(String[] args) {
                        Point a = new Point(1, 2);
                        Point b = a.plus(new Point(3, 4));
                        Map<Point, String> names = new HashMap<>();
                        names.put(new Point(4, 6), "b");
                        System.out.println(b + " " + names.get(b) + " " + b.sum() + " " + a.equals(a));
                        Set<Span> spans = new HashSet<>();
                        spans.add(new Span(a, b));
                        spans.add(new Span(new Point(1, 2), new Point(4, 6)));
                        System.out.println(spans.size() + " " + spans.iterator().next().to());
                        Ticket t = new Ticket(1);
                        System.out.println(same(t, t) + " " + same(t, new Ticket(1)));
                        java.util.List<Version> versions = new java.util.ArrayList<>(
                                java.util.List.of(new Version(3), new Version(1), new Version(2)));
                        java.util.Collections.sort(versions);
                        System.out.println(versions.get(0).major() + " " + new Key().parts().length);
                    }
                }
                """);
        contains(cs, "readonly struct Point");
        contains(cs, "readonly record struct Span");
        contains(cs, "class Ticket");
        contains(cs, "readonly record struct Version(int Major) : IComparable<Version>");
        contains(cs, "sealed record Key(");
    }

    /**
     * Where Java's empty value is null: an Optional's value stays a class (C#'s {@code T?} of a struct is
     * {@code Nullable<T>}, CSharpStructs); a map's value and an array's element may be a struct. An optional mapped
     * to an int is an {@code int?} (#204).
     */
    @Test
    public void structsWhereJavaHasNull() {
        String cs = behaves("Cells", """
                package a;
                import java.util.HashMap;
                import java.util.List;
                import java.util.Map;
                import java.util.Optional;
                class Cells {
                    record Cell(int row, int col) { }
                    static Optional<Cell> first(List<Cell> cells) { return cells.stream().findFirst(); }
                    static Optional<Cell> none() { return Optional.empty(); }
                    public static void main(String[] args) {
                        Optional<Cell> c = first(List.of(new Cell(1, 2)));
                        System.out.println(c.isPresent() + " " + c.get().row() + " " + none().isPresent());
                        Map<String, Cell> byName = new HashMap<>();
                        byName.put("a", new Cell(3, 4));
                        System.out.println(byName.get("a").col() + " " + byName.containsKey("b"));
                        Cell[] grid = new Cell[2];
                        grid[0] = new Cell(5, 6);
                        System.out.println(grid[0].row() + " " + grid.length);
                        Spot s = new Spot(7);
                        Map<String, Spot> spots = new HashMap<>();
                        spots.put("s", s);
                        Spot[] row = { s, new Spot(8) };
                        System.out.println(spots.get("s").at() + " " + row[1].at());
                        // #204: an Optional<Integer> is an int?, which ?? takes
                        System.out.println(none().map(Cell::col).orElse(-1) + " " + c.map(Cell::col).orElse(-1));
                    }
                    record Spot(int at) { }
                }
                """);
        contains(cs, "internal sealed record Cell(");
        contains(cs, "readonly record struct Spot(");
        contains(cs, ".MapValue(");
    }

    /**
     * A conversion that C# does not make implicitly is made wherever a value goes into a type: a declaration, an
     * assignment, a branch of a conditional, an arm of a switch, a return (CS0266, CS0029).
     */
    @Test
    public void conversionsEverywhere() {
        String cs = translate("Conversions", """
                package org.example.conversions;
                import java.util.function.Function;
                class Conversions {
                    static abstract class Base { int id; }
                    static class Node<T extends Node<T>> extends Base { T next; T next() { return next; } }
                    byte b;
                    short s;
                    char c;
                    Base base;
                    Function<Object, Object> f;
                    static byte declared() { byte b = 'P'; return b; }
                    void assigned(Node<?> n) { b = 'P'; s = 'Q'; c = 65535; base = n; }
                    char conditional(boolean t) { c = t ? 65535 : 'a'; return c; }
                    byte arm(int i) { b = switch (i) { case 0 -> 'V'; default -> 'W'; }; return b; }
                    Base branches(Node<?> n, Base o, boolean t) { Base r = t ? n : o; base = t ? o : n; return t ? n : r; }
                    <A> void delegate(Function<A, Object> g) { Function<A, ? extends Object> h; h = g; f = null; }
                    @SuppressWarnings("unchecked")
                    <A> void narrowed(Function<A, String> g, Function<?, ?> raw) { Function<Object, Object> h; h = (Function<Object, Object>) raw; f = h; }
                }
                """);
        contains(cs, "sbyte b = (sbyte) 'P';");
        contains(cs, "b = (sbyte) 'P';\n        s = (short) 'Q';");
        contains(cs, "c = t ? (char) 65535 : 'a';");
        contains(cs, "0 => (sbyte) 'V'");
        contains(cs, "base_ = (Base) n;".replace("base_", "@base"));
        contains(cs, "Base r = t ? (Base) n : o;");
        contains(cs, "@base = t ? o : (Base) n;");
        contains(cs, "return t ? (Base) n : r;");
    }

    /**
     * A function widened in a lambda is read at every call: only where it cannot change. An array's element, and a
     * variable that is assigned, is read once, as Java's assignment does.
     */
    @Test
    public void widenedFunctionsReadOnce() {
        String cs = behaves("Widened", """
                package org.example.widening;
                import java.util.function.Function;
                public class Widened {
                    static <A, P> Object elements(Function<A, P>[] all, A a) {
                        Function<A, ?> last = null;
                        for (int i = 0; i < all.length; i++) {
                            Function<A, ?> one = all[i];
                            if (i == 0) last = one;
                        }
                        return last.apply(a);
                    }
                    static <A, P> Object reassigned(Function<A, P> first, Function<A, P> second, A a) {
                        Function<A, P> current = first;
                        Function<A, ?> kept = current;
                        Function<A, ?> later;
                        later = current;
                        current = second;
                        return kept.apply(a) + " " + later.apply(a) + " " + current.apply(a);
                    }
                    static <A, P> Object stable(Function<A, P> only, A a) {
                        Function<A, ?> kept;
                        kept = only;
                        return kept.apply(a);
                    }
                    @SuppressWarnings("unchecked")
                    public static void main(String[] args) {
                        Function<String, Integer> length = s -> s.length();
                        Function<String, Integer> twice = s -> 2 * s.length();
                        Function<String, Integer>[] all = new Function[] {length, twice};
                        System.out.println(elements(all, "abc"));
                        System.out.println(reassigned(length, twice, "abc"));
                        System.out.println(stable(length, "abc"));
                    }
                }
                """);
        contains(cs, "kept = x0_ => only(x0_);");
    }

    /**
     * The type of the value that is assigned is C#'s: a superclass's field has this class's type arguments, and
     * {@code requireNonNull} the type of its argument, not Java's capture of its wildcard: neither is cast.
     */
    @Test
    public void assignedDelegatesAsCSharpHasThem() {
        String cs = translate("Joiners", """
                package org.example.joiners;
                import java.util.Objects;
                import java.util.function.BiConsumer;
                import java.util.function.Function;
                class Joiners {
                    static abstract class Joiner<Right_> { protected Function<Right_, Object>[] rightMappings; }
                    static final class BiJoiner<A, B> extends Joiner<B> {
                        @SuppressWarnings("unchecked")
                        Function<B, Object>[] reversed() {
                            Function<B, Object>[] copy = new Function[rightMappings.length];
                            for (int i = 0; i < copy.length; i++) copy[i] = rightMappings[copy.length - 1 - i];
                            return copy;
                        }
                    }
                    static final class Collector<A, Input_> {
                        private final Function<? super A, ? extends Input_> mapper;
                        private BiConsumer<? super String, ? super Throwable> handler;
                        Collector(Function<? super A, ? extends Input_> mapper) { this.mapper = Objects.requireNonNull(mapper); }
                        void handler(BiConsumer<? super String, ? super Throwable> handler) {
                            this.handler = Objects.requireNonNull(handler, "handler");
                        }
                    }
                }
                """);
        assertFalse(cs.contains("JavaDelegates"), cs);
    }

    /** A conversion's test prints nothing: a lambda's parameter in a value that is asked about, then printed, keeps its name. */
    @Test
    public void conversionAskedOnce() {
        String cs = translate("Asked", """
                package org.example.asked;
                import java.util.function.Function;
                import java.util.function.Supplier;
                class Asked {
                    Function<Object, Object> f;
                    static <A> Function<A, String> make(Function<A, String> g) { return g; }
                    <B> void assigned(boolean t) {
                        Function<B, Object> g;
                        g = t ? x -> x : y -> y;
                        Supplier<Object> s;
                        s = () -> make(x -> "a").apply("b");
                    }
                }
                """);
        assertFalse(cs.contains("x2"), cs);
        assertFalse(cs.contains("y2"), cs);
    }

    /**
     * A raw array created as an argument has the type arguments of the call, not the called method's own type
     * parameters, which C# cannot name there (CS0246): from the receiver, the array's elements, the other arguments.
     */
    @Test
    public void rawArrayArguments() {
        String cs = translate("Raws", """
                package org.example.raws;
                import java.util.function.Function;
                import java.util.List;
                class Raws<T> {
                    static <A, P> P first(Function<A, P>[] all, A a) { return all[0].apply(a); }
                    static <A> int count(Function<A, ?>[] all) { return all.length; }
                    static <A> int counted(List<A>[] all, A a) { return all.length; }
                    void own(Function<T, String>[] all) { }
                    @SuppressWarnings("unchecked")
                    static Object listed(Function<String, Integer> length, Function<String, Integer> twice) {
                        return first(new Function[] {length, twice}, "abc");
                    }
                    @SuppressWarnings("unchecked")
                    static int sized(int n) { return count(new Function[n]) + counted(new List[n], "x"); }
                    @SuppressWarnings("unchecked")
                    static <B> int generic(Function<B, String> f) { return count(new Function[] {f}); }
                    @SuppressWarnings("unchecked")
                    static void owned(Raws<Integer> r, Function<Integer, String> f) { r.own(new Function[] {f}); r.own(new Function[2]); }
                    @SuppressWarnings("unchecked")
                    static int lambdas() { return count(new Function[] {x -> x, x -> "b"}); }
                    @SuppressWarnings("unchecked")
                    static int mixed(Function<String, Integer> i, Function<String, String> t) { return seconds(new Function[] {i, t}); }
                    static <A, P> int seconds(Function<A, P>[] all) { return all.length; }
                    static class Sub extends Raws<String> {
                        @SuppressWarnings("unchecked") void inherited(Function<String, String> f) { own(new Function[] {f}); }
                    }
                    static class Held<K> {
                        final Function<K, Object>[] all;
                        Held(Function<K, Object>[] all) { this.all = all; }
                        @SuppressWarnings("unchecked") void again(Function<K, Object> f) { take(new Function[] {f}); }
                        void take(Function<K, Object>[] all) { }
                    }
                    static class HeldText extends Held<String> { @SuppressWarnings("unchecked") HeldText() { super(new Function[0]); } }
                    static <A> int spread(Function<A, ?>... all) { return all.length; }
                    @SuppressWarnings("unchecked") static <B> int spreads(Function<B, String> f) { return spread(new Function[] {f}); }
                }
                """);
        contains(cs, "new Func<string, int>[] { length, twice }");
        contains(cs, "Count(new Func<object, object>[n]) + Counted(new List<string>[n], \"x\")");
        contains(cs, "Count(new Func<B, object>[] { x0_ => f(x0_) })");
        contains(cs, "r.Own(new Func<int, string>[] { f });");
        contains(cs, "r.Own(new Func<int, string>[2]);");
        contains(cs, "Seconds(new Func<string, object>[] {");
        contains(cs, "{ Own(new Func<string, string>[] { f }); }");
        contains(cs, "Take(new Func<K, object>[] { f });");
        contains(cs, ": base(new Func<string, object>[0])");
    }

    /**
     * A {@code Function<String, Integer>} into a generic method's {@code Function<A, ?>}: C#'s variance does not turn an
     * int into an object, and C# infers no {@code A} from a lambda; the cast names the types (CS0411, CS1503).
     */
    @Test
    public void widenedIntoGenericMethod() {
        String cs = behaves("Widen", """
                package org.example.widen;
                import java.util.function.BiFunction;
                import java.util.function.Consumer;
                import java.util.function.Function;
                import java.util.function.Supplier;
                public class Widen {
                    static <A> String show(Function<A, ?> f, A a) { return "" + f.apply(a); }
                    static <A> int only(Function<A, ?> f) { return 1; }
                    static <A, B> int two(BiFunction<? super A, ? super B, ?> f) { return 2; }
                    static <A, R> R exact(Function<A, R> f, A a) { return f.apply(a); }
                    static <A> int nothing(Supplier<?> s, A a) { return 3; }
                    static Function<String, Integer> length() { return s -> s.length(); }
                    static String value(Function<String, Integer> f) { return show(f, "abc") + only(f) + show(length(), "abcd"); }
                    static String reference(Function<String, String> f) { return show(f, "abc") + only(f); }
                    static <B> int generic(Function<B, String> f, Function<String, B> g, BiFunction<B, B, Long> h) { return only(f) + only(g) + two(h); }
                    static int same(Function<String, Integer> f) { return exact(f, "abc"); }
                    static int supplied(Supplier<Integer> s) { return nothing(s, "a"); }
                    static int written(Function<String, Integer> f) { return Widen.<String>only(f); }
                    public static void main(String[] args) {
                        System.out.println(value(s -> s.length()) + reference(s -> s + s) + generic((Integer i) -> "" + i, s -> s.length(), (a, b) -> 1L));
                        System.out.println(same(s -> s.length()) + supplied(() -> 5) + written(s -> 1));
                    }
                }
                """);
        contains(cs, "Only<string>(\n        JavaDelegates.Cast<string, int, string, object>(f))");
        contains(cs, "Show(x0_ => f(x0_), \"abc\")");
        contains(cs, "JavaDelegates.Cast<string, int, string, object>(Length())");
        contains(cs, "JavaDelegates.Cast<string, B, string, object>(g)");
        // a reference type is C#'s variance's, and where the types are the same nothing is needed
        contains(cs, "=> Show(f, \"abc\") + Only(f);");
        contains(cs, "Exact(f, \"abc\")");
    }
}
