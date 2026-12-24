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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.function.Function;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import io.codelaser.maddi.annotation.rare.IgnoreModifications;
import io.codelaser.maddi.cst.api.analysis.Property;
import io.codelaser.maddi.cst.api.analysis.Value;

/**
 * CodeLaser/maddi-mod#76: records, for one computation on one thread, every analysis value it read and every
 * value it left behind, so that a later run of the same computation can be skipped when nothing it read has
 * changed. Hooked into {@link PropertyValueMapImpl}, and into any other {@link Owner} of state a computation reads
 * and writes outside the analysis maps; near-zero cost when no recording is active on the thread.
 *
 * <p>A read is recorded with the value it saw the first time, unless the computation itself wrote that slot
 * earlier (then the read sees its own output, not an input). A written slot is recorded with its final value at
 * {@link #stop(Recording)}. The recording is reusable ({@link Recording#firstChange(Object)} is null) when every read slot holds an equal
 * value and every written slot still holds what the computation left there: a deterministic computation then
 * reads the same inputs and writes the same values, so skipping it changes nothing.
 *
 * <p>A slot that was first read and then written is an input that the computation's own output replaces; it is
 * only reusable when the two are equal (the computation reproduced its input). Reading a whole map
 * ({@link PropertyValueMapImpl#propertyValueStream()}) makes the recording unusable; asking whether a map is empty
 * ({@link PropertyValueMapImpl#isEmpty()}) is a read of one slot, {@link #EMPTINESS}.
 */
public final class AnalysisAccessRecorder {
    // volatile not needed: armed once, before the analysis threads start
    private static boolean ENABLED;

    private static final ThreadLocal<Recording> CURRENT = new ThreadLocal<>();

    private AnalysisAccessRecorder() {
    }

    public static void arm() {
        ENABLED = true;
    }

    /** marks the absence of a value in a recorded slot */
    private static final Object ABSENT = new Object() {
        @Override
        public String toString() {
            return "<absent>";
        }
    };

    /**
     * Holds recordable state: one value per key, which the recorder can look at again later without recording that
     * access.
     */
    /**
     * The key of the slot "is this map empty?": translating a call expression asks it of the call's own analysis
     * (return the call itself, or a copy with cleared analysis), and as a whole-map read it made every link
     * computation that translates a call unusable for the cache -- the heaviest methods most of all.
     */
    public static final Object EMPTINESS = new Object() {
        @Override
        public String toString() {
            return "<isEmpty>";
        }
    };

    public interface Owner {
        Object peek(Object key);

        /** the current answer to {@link #EMPTINESS}, without recording the access */
        default Object peekEmptiness() {
            throw new UnsupportedOperationException("no emptiness slot on " + getClass());
        }

        /*
        equals() alone is not enough: some values compare by key only (methodLinks), and a computation reading an
        equal value with other content may compute something else (Value.sameContent)
         */
        default boolean sameValue(Object key, Object a, Object b) {
            return a.equals(b) && (!(a instanceof Value va) || va.sameContent((Value) b));
        }
    }

    private static boolean same(Slot slot, Object a, Object b) {
        return same(slot.owner, slot.key, a, b);
    }

    /*
     A read through a view (readAs): the computation used only view.apply(value) of the slot ('is this type mutable?'),
     so a later value with the same view is no change for it. One canonical instance per (view, seen): views are
     constants, their results few, so a recording holds no more than a reference per slot. A raw read of the same
     slot in the same computation replaces it with the value (raw reads decide).
     */
    public record Viewed(@IgnoreModifications Function<Object, Object> view, Object seen) {
        private static final Map<Viewed, Viewed> CANONICAL = new java.util.concurrent.ConcurrentHashMap<>();

        static Viewed of(@IgnoreModifications Function<Object, Object> view, Object value) {
            Viewed v = new Viewed(view, view.apply(value));
            Viewed c = CANONICAL.putIfAbsent(v, v);
            return c == null ? v : c;
        }

        boolean sees(Object value) {
            return Objects.equals(view.apply(value == ABSENT ? null : value), seen);
        }

        @Override
        public String toString() {
            return "seen as " + seen;
        }
    }

    private static boolean same(Owner owner, Object key, Object a, Object b) {
        if (a == b) return true;
        if (a instanceof Viewed va) return b instanceof Viewed vb ? va.equals(vb) : va.sees(b);
        if (b instanceof Viewed vb) return vb.sees(a);
        if (a == ABSENT || b == ABSENT) return false;
        return owner.sameValue(key, a, b);
    }

    private static Object peek(Owner owner, Object key) {
        Object now = key == EMPTINESS ? owner.peekEmptiness() : owner.peek(key);
        return Objects.requireNonNullElse(now, ABSENT);
    }

    /*
     The keys of the stored recordings, as a char index: they are identity constants (a Property, EMPTINESS), a few
     dozen of them. A frozen recording keeps per slot an owner, this index, the value and a written flag, in parallel
     arrays: 11 bytes instead of a Slot object, its reference and the two arrays (25). A closed-core run held 66 million slots
     (2026-12-06), 1.6 GB of them. Append-only; past 65535 keys a recording is not kept (unusable), never wrong.
     */
    private static final Map<Object, Integer> KEY_INDEX = new IdentityHashMap<>();
    private static volatile Object[] KEYS = new Object[64];
    private static int keyCount;

    private static int keyIndex(Object key) {
        synchronized (KEY_INDEX) {
            Integer i = KEY_INDEX.get(key);
            if (i != null) return i;
            if (keyCount > Character.MAX_VALUE) return -1;
            Object[] keys = KEYS;
            if (keyCount == keys.length) keys = Arrays.copyOf(keys, keys.length * 2);
            keys[keyCount] = key;
            KEYS = keys;
            KEY_INDEX.put(key, keyCount);
            return keyCount++;
        }
    }

    private static Object keyAt(char index) {
        return KEYS[index];
    }

    private static String keyName(Object key) {
        return key instanceof Property p ? p.key() : String.valueOf(key);
    }

    private record Slot(Owner owner, Object key) {
        @Override
        public boolean equals(Object o) {
            return o instanceof Slot s && s.owner == owner && s.key == key;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(owner) * 31 + System.identityHashCode(key);
        }

        Object peek() {
            return AnalysisAccessRecorder.peek(owner, key);
        }
    }

    public static final class Recording {
        private final Recording enclosing;
        // in order of first access: LINKCACHECHECK reports the first read where two computations diverge
        private final Map<Slot, Object> reads = new LinkedHashMap<>();
        private final Map<Slot, Object> writes = new HashMap<>();
        // REPRODUCEDTRACE: where a slot that was read first was then written
        private Map<Slot, String> writeSites;
        // REPRODUCEDTRACE: where a slot was first read
        private Map<Slot, String> readSites;
        private String unusable;
        private Object context;
        // filled by stop(): one entry per slot, in parallel (see KEY_INDEX)
        private Owner[] owners;
        private char[] keys;
        private Object[] values;
        private boolean[] written;

        private Recording(Recording enclosing) {
            this.enclosing = enclosing;
        }

        /** process-wide state the computation depends on outside the analysis maps; compared with equals() */
        public void setContext(Object context) {
            this.context = context;
        }

        /** null when the recording can be reused; otherwise why not */
        public String unusable() {
            return unusable;
        }

        /**
         * @return null when the context is equal and every recorded slot holds the value of the recording;
         * otherwise the key of the first property that differs
         */
        public String firstChange(Object context) {
            if (unusable != null) return unusable;
            if (!Objects.equals(this.context, context)) return "context";
            for (int i = 0; i < owners.length; i++) {
                Object key = keyAt(keys[i]);
                if (!same(owners[i], key, peek(owners[i], key), values[i])) return keyName(key);
            }
            return null;
        }

        /** diagnostics: the first changed slot as 'key owner: recorded -> now', null as firstChange */
        public String firstChangeDetail(Object context) {
            if (unusable != null || !Objects.equals(this.context, context)) return null;
            for (int i = 0; i < owners.length; i++) {
                Object key = keyAt(keys[i]);
                Object now = peek(owners[i], key);
                if (!same(owners[i], key, now, values[i])) {
                    return keyName(key) + " " + owners[i] + ": " + values[i] + " -> " + now;
                }
            }
            return null;
        }

        /** visits every slot kept by stop(): the value read (or left, for a written slot) and whether it was written */
        public void forEachSlot(SlotVisitor visitor) {
            if (owners == null) return;
            for (int i = 0; i < owners.length; i++) visitor.visit(owners[i], keyAt(keys[i]), values[i], written[i]);
        }

        /** the number of slots kept, after stop() */
        public int size() {
            return owners == null ? 0 : owners.length;
        }

        private Slot slot(int i) {
            return new Slot(owners[i], keyAt(keys[i]));
        }

        /**
         * LINKCACHECHECK, on the recording of a hit ({@code this}) and that of the computation it replaced: null
         * when skipping the computation leaves the same state, i.e. every slot the computation wrote already held
         * that value in the hit's recording; otherwise the first difference. A computation that reads differently
         * but writes the same is skipped safely. Slots of the {@code ignore} properties are left out.
         */
        public String differenceFrom(Recording computation, Set<String> ignore) {
            if (unusable != null || computation.unusable != null) {
                return "unusable: " + unusable + " / " + computation.unusable + "; " + (unusable == null && owners != null
                        && computation.owners != null ? firstDivergence(computation) : "");
            }
            Map<Slot, Object> mine = new HashMap<>();
            for (int i = 0; i < owners.length; i++) mine.put(slot(i), values[i]);
            for (int i = 0; i < computation.owners.length; i++) {
                Slot slot = computation.slot(i);
                if (!computation.written[i] || ignore.contains(keyName(slot.key))) continue;
                if (!mine.containsKey(slot)) {
                    // is the owner itself new (an object this computation made), or did the hit not write there?
                    boolean ownerKnown = false;
                    for (Slot m : mine.keySet()) {
                        if (m.owner == slot.owner) {
                            ownerKnown = true;
                            break;
                        }
                    }
                    return "new output " + keyName(slot.key) + " = " + abbreviate(computation.values[i])
                           + (ownerKnown ? " (on an owner the hit's recording knows)" : " (on an owner new to it)")
                           + "; " + firstDivergence(computation);
                }
                Object v = mine.get(slot);
                if (!same(slot, v, computation.values[i])) {
                    return keyName(slot.key) + ": " + v + " -> " + computation.values[i] + "; " + firstDivergence(computation);
                }
            }
            return null;
        }

        private String firstDivergence(Recording computation) {
            Map<Slot, Object> mine = new HashMap<>();
            for (int i = 0; i < owners.length; i++) {
                if (!written[i]) mine.put(slot(i), values[i]);
            }
            for (int i = 0; i < computation.owners.length; i++) {
                Slot slot = computation.slot(i);
                if (computation.written[i]) continue;
                String where = keyName(slot.key) + " of a " + slot.owner.getClass().getSimpleName() + " (read #" + i + ")";
                if (!mine.containsKey(slot)) return "first new read: " + where + " = " + abbreviate(computation.values[i]);
                if (!same(slot, mine.get(slot), computation.values[i])) {
                    return "first changed read: " + where + ": " + abbreviate(mine.get(slot)) + " -> "
                           + abbreviate(computation.values[i]);
                }
            }
            return "same reads (" + computation.owners.length + " slots)";
        }

        private static String abbreviate(Object o) {
            String s = String.valueOf(o);
            return s.length() > 200 ? s.substring(0, 200) + "..." : s;
        }

        private void read(Slot slot, Object value) {
            if (writes.containsKey(slot)) return;
            Object raw = value == null ? ABSENT : value;
            Object before = reads.putIfAbsent(slot, raw);
            if (REPRODUCED_TRACE && before == null) {
                if (readSites == null) readSites = new HashMap<>();
                readSites.put(slot, callers(AnalysisAccessRecorder.class.getName(), 6));
            }
            if (before instanceof Viewed v) {
                // a raw read decides; the value moved between the two reads when the view no longer agrees
                if (!v.sees(raw) && unusable == null) unusable = "moved under a view: " + keyName(slot.key);
                reads.put(slot, raw);
            }
        }

        private void readAs(Slot slot, Object value, @IgnoreModifications Function<Object, Object> view) {
            if (writes.containsKey(slot)) return;
            Object before = reads.putIfAbsent(slot, Viewed.of(view, value));
            if (before != null && !(before instanceof Viewed) && !same(slot.owner, slot.key, value == null ? ABSENT : value, before)
                && unusable == null) {
                unusable = "moved under a view: " + keyName(slot.key);
            }
        }

        private void freeze() {
            List<Slot> list = new ArrayList<>(reads.size() + writes.size());
            List<Object> vals = new ArrayList<>(reads.size() + writes.size());
            List<Boolean> w = new ArrayList<>(reads.size() + writes.size());
            reads.forEach((slot, then) -> {
                boolean alsoWritten = writes.containsKey(slot);
                if (alsoWritten && !same(slot, slot.peek(), then) && unusable == null) {
                    unusable = "reproduced:" + keyName(slot.key);
                    if (REPRODUCED_TRACE) traceReproduced(slot, then, slot.peek(),
                            (writeSites == null ? "?" : writeSites.getOrDefault(slot, "?")) + "\n      read at "
                            + (readSites == null ? "?" : readSites.getOrDefault(slot, "?")));
                }
                list.add(slot);
                vals.add(then);
                w.add(alsoWritten);
            });
            writes.keySet().forEach(slot -> {
                if (!reads.containsKey(slot)) {
                    list.add(slot);
                    vals.add(slot.peek());
                    w.add(true);
                }
            });
            int n = list.size();
            owners = new Owner[n];
            keys = new char[n];
            Map<Object, Integer> local = new IdentityHashMap<>(); // a recording has few keys: one lock per key
            for (int i = 0; i < n; i++) {
                Slot slot = list.get(i);
                int k = local.computeIfAbsent(slot.key, AnalysisAccessRecorder::keyIndex);
                if (k < 0) {
                    if (unusable == null) unusable = "too many keys";
                    k = 0;
                }
                owners[i] = slot.owner;
                keys[i] = (char) k;
            }
            values = vals.toArray();
            written = new boolean[w.size()];
            for (int i = 0; i < written.length; i++) written[i] = w.get(i);
            reads.clear();
            writes.clear();
            writeSites = null;
            readSites = null;
        }
    }

    /**
     * Starts a recording on this thread. Recordings nest: a nested computation's accesses belong to it and to
     * every enclosing recording, since the enclosing computation's result depends on them as well.
     */
    public static Recording start() {
        Recording r = new Recording(CURRENT.get());
        CURRENT.set(r);
        return r;
    }

    /** ends the innermost recording on this thread, which must be {@code recording} */
    public static void stop(Recording recording) {
        Recording current = CURRENT.get();
        assert current == recording : "recordings must nest";
        CURRENT.set(recording.enclosing);
        recording.freeze();
    }

    /** ends a recording without keeping it, e.g. after an exception */
    public static void abandon(Recording recording) {
        CURRENT.set(recording.enclosing);
        recording.reads.clear();
        recording.writes.clear();
        recording.unusable = "abandoned";
    }

    // READSITETRACE=<property key>[,<key>...]: count the recorded reads of those properties by property, value and
    // call site (diagnostics)
    private static final java.util.Set<String> READ_SITE_TRACE = System.getenv("READSITETRACE") == null ? null
            : java.util.Set.of(System.getenv("READSITETRACE").split(","));
    private static final java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.atomic.LongAdder> READ_SITES =
            new java.util.concurrent.ConcurrentHashMap<>();

    /** READSITETRACE: the counts since the last call, "property value @ site" to count; empty when the gate is off */
    public static Map<String, Long> drainReadSites() {
        Map<String, Long> copy = new HashMap<>();
        READ_SITES.forEach((k, v) -> copy.put(k, v.sumThenReset()));
        copy.values().removeIf(v -> v == 0L);
        return copy;
    }

    /** {@code key} is compared by identity: a constant, such as a {@link Property} */
    public static void read(Owner owner, Object key, Object value) {
        Recording r = CURRENT.get();
        if (r == null) return;
        if (READ_SITE_TRACE != null && READ_SITE_TRACE.contains(keyName(key))) {
            READ_SITES.computeIfAbsent(keyName(key) + " " + (value == null ? "<absent>" : String.valueOf(value)) + " @ "
                    + callers(AnalysisAccessRecorder.class.getName(), 3),
                    _ -> new java.util.concurrent.atomic.LongAdder()).increment();
        }
        Slot slot = new Slot(owner, key);
        for (; r != null; r = r.enclosing) r.read(slot, value);
    }

    /**
     * A read of which the computation uses only {@code view.apply(value)} (value null when absent): the slot counts
     * as unchanged while the view of its value is. {@code view} must be a constant: recordings keep it. It must only
     * read the value: that is what its {@code @IgnoreModifications} rests on.
     */
    public static void readAs(Owner owner, Object key, Object value, @IgnoreModifications Function<Object, Object> view) {
        Recording r = CURRENT.get();
        if (r == null) return;
        if (READ_SITE_TRACE != null && READ_SITE_TRACE.contains(keyName(key))) {
            READ_SITES.computeIfAbsent(keyName(key) + " viewed " + (value == null ? "<absent>" : String.valueOf(value)) + " @ "
                    + callers(AnalysisAccessRecorder.class.getName(), 3),
                    _ -> new java.util.concurrent.atomic.LongAdder()).increment();
        }
        Slot slot = new Slot(owner, key);
        for (; r != null; r = r.enclosing) r.readAs(slot, value, view);
    }

    public static void write(Owner owner, Object key) {
        Recording r = CURRENT.get();
        if (r == null) return;
        Slot slot = new Slot(owner, key);
        for (; r != null; r = r.enclosing) {
            if (REPRODUCED_TRACE && r.reads.containsKey(slot) && !r.writes.containsKey(slot)) {
                if (r.writeSites == null) r.writeSites = new HashMap<>();
                r.writeSites.put(slot, callers(AnalysisAccessRecorder.class.getName(), 6));
            }
            r.writes.putIfAbsent(slot, Boolean.TRUE);
        }
    }

    static void readAll() {
        boolean first = false;
        for (Recording r = CURRENT.get(); r != null; r = r.enclosing) {
            if (r.unusable == null) {
                r.unusable = "readAll";
                first = true;
            }
        }
        if (first && READALL_TRACE) traceReadAll();
    }

    /*
     DIAGNOSTIC, gate READALLTRACE (presence): who makes recordings unusable by reading a whole property map? Counts
     the caller frames (the first ones outside the analysis map) of every readAll that spoils a recording; printed
     at exit, most frequent first.
     */
    private static final boolean READALL_TRACE = System.getenv("READALLTRACE") != null;
    private static final java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.atomic.AtomicInteger>
            READALL_CALLERS = new java.util.concurrent.ConcurrentHashMap<>();

    static {
        if (READALL_TRACE) {
            Runtime.getRuntime().addShutdownHook(new Thread(() -> READALL_CALLERS.entrySet().stream()
                    .sorted((x, y) -> y.getValue().get() - x.getValue().get()).limit(30)
                    .forEach(e -> System.out.println("READALLTRACE " + e.getValue().get() + " " + e.getKey()))));
        }
    }

    private static void traceReadAll() {
        String key = StackWalker.getInstance().walk(frames -> frames
                .dropWhile(f -> f.getClassName().startsWith(AnalysisAccessRecorder.class.getName())
                                || f.getClassName().endsWith("PropertyValueMapImpl"))
                .limit(5)
                .map(f -> f.getClassName().substring(f.getClassName().lastIndexOf('.') + 1) + "." + f.getMethodName()
                          + ":" + f.getLineNumber())
                .reduce((x, y) -> x + " < " + y).orElse("?"));
        READALL_CALLERS.computeIfAbsent(key, _ -> new java.util.concurrent.atomic.AtomicInteger()).incrementAndGet();
    }

    /*
     DIAGNOSTIC, gate REPRODUCEDTRACE (presence): which slots make recordings unusable as "reproduced" -- read, then
     written with another value by the same computation? Counts per property, owner class and write site; printed at
     exit with one example of the two values, most frequent first.
     */
    private static final boolean REPRODUCED_TRACE = System.getenv("REPRODUCEDTRACE") != null;
    private static final java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.atomic.AtomicInteger>
            REPRODUCED = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.ConcurrentHashMap<String, String> REPRODUCED_EXAMPLE =
            new java.util.concurrent.ConcurrentHashMap<>();

    static {
        if (REPRODUCED_TRACE) {
            Runtime.getRuntime().addShutdownHook(new Thread(() -> REPRODUCED.entrySet().stream()
                    .sorted((x, y) -> y.getValue().get() - x.getValue().get()).limit(30)
                    .forEach(e -> System.out.println("REPRODUCEDTRACE " + e.getValue().get() + " " + e.getKey()
                                                     + "\n    e.g. " + REPRODUCED_EXAMPLE.get(e.getKey())))));
        }
    }

    private static void traceReproduced(Slot slot, Object then, Object now, String writeSite) {
        String key = keyName(slot.key) + " on " + slot.owner.getClass().getSimpleName() + " written at " + writeSite;
        REPRODUCED.computeIfAbsent(key, _ -> new java.util.concurrent.atomic.AtomicInteger()).incrementAndGet();
        REPRODUCED_EXAMPLE.putIfAbsent(key, Recording.abbreviate(then) + " -> " + Recording.abbreviate(now));
    }

    private static String callers(String skipPrefix, int n) {
        return StackWalker.getInstance().walk(frames -> frames
                .dropWhile(f -> f.getClassName().startsWith(skipPrefix)
                                || f.getClassName().endsWith("PropertyValueMapImpl"))
                .limit(n)
                .map(f -> f.getClassName().substring(f.getClassName().lastIndexOf('.') + 1) + "." + f.getMethodName()
                          + ":" + f.getLineNumber())
                .reduce((x, y) -> x + " < " + y).orElse("?"));
    }

    public interface SlotVisitor {
        void visit(Owner owner, Object key, Object value, boolean written);
    }

    /** the current value of a slot, without recording the access; a marker object when absent */
    public static Object now(Owner owner, Object key) {
        return peek(owner, key);
    }

    /** does the slot's current value {@code now} count as the recorded {@code recorded} (both as given by now())? */
    public static boolean unchanged(Owner owner, Object key, Object recorded, Object now) {
        return same(owner, key, recorded, now);
    }

    public static String nameOf(Object key) {
        return keyName(key);
    }

    public static boolean active() {
        return ENABLED && CURRENT.get() != null;
    }
}
