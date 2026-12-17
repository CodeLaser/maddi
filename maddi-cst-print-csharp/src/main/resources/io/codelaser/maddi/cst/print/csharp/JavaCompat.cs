// maddi: a modification analyzer for duplication detection and immutability.
// Copyright 2020-2026, CodeLaser BV, https://github.com/CodeLaser/maddi
// Licensed under the Apache License, Version 2.0: http://www.apache.org/licenses/LICENSE-2.0
//
// Maddi.JavaCompat: what the Java library does that the BCL does not, or not the same way. maddi's Java -> C#
// translation (maddi-cst-print-csharp) prefers the BCL's own members; it calls these only where Java's behaviour
// differs and the difference can be observed: Map.put returns the previous value, a Deque's removeFirst returns the
// element, String.split takes a regular expression and drops trailing empty strings, DataInputStream reads big-endian.
// Java's byte is signed, so Java's byte[] is sbyte[]: the stream classes here take and give sbyte[], and reinterpret
// them as byte[] for the BCL, which the runtime allows for arrays of one element size. Java's byte is JavaByte here:
// sbyte, or C#'s byte where the translation prints Java's byte as byte (MADDI_UNSIGNED_BYTES, which the translator
// defines at the top of this file for CSharpProgram.Bytes.UNSIGNED); then the reinterpretations are no-ops.

#nullable enable

using System;
using System.Collections.Generic;
using System.Formats.Asn1;
using System.Globalization;
using System.IO;
using System.IO.Compression;
using System.Linq;
using System.Reflection;
using System.Runtime.CompilerServices;
using System.Runtime.InteropServices;
using System.Security.Cryptography;
using System.Security.Cryptography.X509Certificates;
using System.Text;
using System.Text.RegularExpressions;
using System.Threading;
using System.Threading.Tasks;
#if MADDI_UNSIGNED_BYTES
using JavaByte = System.Byte;
#else
using JavaByte = System.SByte;
#endif

namespace Maddi.JavaCompat;

/// <summary>
/// The translation's erasure adapters (Erased_): the value one wraps, so that two adapters of one value, or an
/// adapter and the value, are equal, as Java's one object is (CodeLaser/maddi#187).
/// </summary>
public interface IErasureAdapter
{
    object Adapted { get; }
}

/// <summary>Java's collection methods whose results the BCL's do not have.</summary>
public static class JavaCollections
{
    /// <summary>
    /// List.set while the list is iterated: the setter of .NET's List makes the iteration fail, Java's does not.
    /// </summary>
    public static void SetInPlace<T>(this IList<T> list, int index, T value)
    {
        if (list is List<T> l && (uint)index < (uint)l.Count) CollectionsMarshal.AsSpan(l)[index] = value;
        else list[index] = value;
    }

    /// <summary>
    /// Java's unchecked cast of a list to another element type, (List&lt;Entity_&gt;) entities of a List&lt;Object&gt;:
    /// the list itself where it is one of T, as Java's cast holds; else a copy of its elements as T, where .NET's
    /// List&lt;object&gt; is no List&lt;T&gt; (a change to the copy does not reach the list). Null stays null.
    /// </summary>
    [return: System.Diagnostics.CodeAnalysis.NotNullIfNotNull(nameof(list))]
    public static List<T>? UncheckedList<T>(object? list) => list switch
    {
        null => null,
        List<T> same => same,
        _ => ((System.Collections.IEnumerable)list).Cast<T>().ToList(),
    };

    /// <summary>Map.put: the previous value, or the default when there was none.</summary>
    public static V? Put<K, V>(this IDictionary<K, V> d, K key, V value)
    {
        d.TryGetValue(key, out var old);
        d[key] = value;
        return old;
    }

    /// <summary>Map.put of a map whose values are a value type: the previous value, null when there was none, as in Java.</summary>
    public static V? PutValue<K, V>(this IDictionary<K, V> d, K key, V value) where V : struct
    {
        V? old = d.TryGetValue(key, out var v) ? v : null;
        d[key] = value;
        return old;
    }

    /// <summary>Map.remove of a map whose values are a value type: the removed value, null when there was none.</summary>
    public static V? RemoveValue<K, V>(this IDictionary<K, V> d, K key) where V : struct
    {
        if (!d.TryGetValue(key, out var old)) return null;
        d.Remove(key);
        return old;
    }

    /// <summary>Map.putIfAbsent of a map whose values are a value type: the present value, null when it was absent.</summary>
    public static V? PutIfAbsentValue<K, V>(this IDictionary<K, V> d, K key, V value) where V : struct
    {
        if (d.TryGetValue(key, out var old)) return old;
        d[key] = value;
        return null;
    }

    /// <summary>Map.containsKey of a key that may be null: not there, where a Dictionary throws.</summary>
    public static bool HasKey<K, V>(this IDictionary<K, V> d, K key) => key is not null && d.ContainsKey(key);

    /// <summary>Map.get of a map whose values are a value type: null when the key is absent, as in Java.</summary>
    public static V? GetValueOrNull<K, V>(this IDictionary<K, V> d, K key) where V : struct =>
        key is not null && d.TryGetValue(key, out var v) ? v : null;

    /// <summary>Map.get on the IDictionary interface: the default when the key is absent.</summary>
    public static V? Get<K, V>(this IDictionary<K, V> d, K key) => key is not null && d.TryGetValue(key, out var v) ? v : default;

    public static V GetOrDefault<K, V>(this IDictionary<K, V> d, K key, V def) =>
        key is not null && d.TryGetValue(key, out var v) ? v : def;

    /// <summary>
    /// Map.get(Object) with a key of another type than the map's, a VariableMetaModel&lt;S, E, V&gt; for a map of
    /// VariableMetaModel&lt;?, ?, ?&gt;: the map's own types are inferred from the map alone; a key that is no K is absent.
    /// A key Java finds through an erasure adapter (Erased_) is not found here: the adapters do not delegate equality.
    /// </summary>
    public static V? Get<K, V>(this IDictionary<K, V> d, object? key) =>
        key is K k && d.TryGetValue(k, out var v) ? v : default;

    public static V? GetValueOrNull<K, V>(this IDictionary<K, V> d, object? key) where V : struct =>
        key is K k && d.TryGetValue(k, out var v) ? v : null;

    public static V GetOrDefault<K, V>(this IDictionary<K, V> d, object? key, V def) =>
        key is K k && d.TryGetValue(k, out var v) ? v : def;

    /// <summary>Collection.removeAll: whether anything was removed.</summary>
    public static bool RemoveAllOf<T>(this ICollection<T> c, IEnumerable<T> items)
    {
        var changed = false;
        foreach (var x in items.ToList())
        {
            while (c.Remove(x)) changed = true;
        }
        return changed;
    }

    /// <summary>Collection.removeIf on a set or a map's entries: whether anything was removed.</summary>
    /// <summary>List.replaceAll: each element the operator's result.</summary>
    public static void ReplaceAll<T>(this IList<T> l, Func<T, T> op)
    {
        for (int i = 0; i < l.Count; i++) l[i] = op(l[i]);
    }

    /// <summary>Map.keySet where a Set is expected: the keys' view (JavaKeySet).</summary>
    public static ISet<K> KeySet<K, V>(this IDictionary<K, V> m) => new JavaKeySet<K, V>(m);

    /// <summary>Map.entrySet where a Set is expected: the entries' view (JavaEntrySetView).</summary>
    public static ISet<KeyValuePair<K, V>> EntrySet<K, V>(this IDictionary<K, V> m) => new JavaEntrySetView<K, V>(m);

    /// <summary>Map.replaceAll: each value the function's result of its key and value.</summary>
    public static void ReplaceAll<K, V>(this IDictionary<K, V> m, Func<K, V, V> f)
    {
        foreach (var k in m.Keys.ToList()) m[k] = f(k, m[k]);
    }

        public static bool RemoveIf<T>(this ICollection<T> c, Func<T, bool> p)
    {
        var removed = c.Where(p).ToList();
        foreach (var x in removed) c.Remove(x);
        return removed.Count > 0;
    }

    // a collection of ? is C#'s non-generic interface: its elements are objects
    public static JavaIterator<object> Iterator(this System.Collections.IEnumerable e) =>
        new JavaIterator<object>(e.Cast<object>().ToList());

    public static void ForEach(this System.Collections.IEnumerable e, Action<object> action)
    {
        foreach (var x in e) action(x);
    }

    // size() and isEmpty() of a Collection<?> or Set<?>, C#'s non-generic IEnumerable (CodeLaser/maddi#191): what is
    // a non-generic ICollection counts at once, anything else is walked
    public static int Size(this System.Collections.IEnumerable e)
    {
        if (e is System.Collections.ICollection c) return c.Count;
        var n = 0;
        foreach (var _ in e) n++;
        return n;
    }

    public static bool IsEmpty(this System.Collections.IEnumerable e)
    {
        if (e is System.Collections.ICollection c) return c.Count == 0;
        var it = e.GetEnumerator();
        try
        {
            return !it.MoveNext();
        }
        finally
        {
            (it as IDisposable)?.Dispose();
        }
    }

    // clear() of a Collection<?>: the collection's own Clear, its ICollection<T>'s where it is generic; one that cannot
    // be cleared throws, as Java's UnsupportedOperationException (timefold's CollectionInverseVariableListener)
    public static void Clear(this System.Collections.IEnumerable e)
    {
        switch (e)
        {
            case System.Collections.IList l:
                l.Clear();
                return;
            case System.Collections.IDictionary d:
                d.Clear();
                return;
        }
        foreach (var i in e.GetType().GetInterfaces())
        {
            if (i.IsGenericType && i.GetGenericTypeDefinition() == typeof(ICollection<>))
            {
                i.GetMethod("Clear")!.Invoke(e, null);
                return;
            }
        }
        throw new NotSupportedException("clear");
    }

    // Enumerable's, named: as an extension, Contains would be this one, the nearer namespace's
    public static bool Contains(this System.Collections.IEnumerable e, object? item) =>
        Enumerable.Contains(e.Cast<object>(), item);

    /// <summary>Iterable.iterator: Java's iterator, with remove.</summary>
    public static JavaIterator<T> Iterator<T>(this IEnumerable<T> e) => new JavaIterator<T>(e);

    /// <summary>Java's listIterator(index): an iterator from the element at index on.</summary>
    public static JavaIterator<T> Iterator<T>(this IList<T> l, int index) => new JavaIterator<T>(l, index);

    public static V? RemoveAndGet<K, V>(this IDictionary<K, V> d, K key)
    {
        if (!d.TryGetValue(key, out var old)) return default;
        d.Remove(key);
        return old;
    }

    // Java's contains(Object), remove(Object), containsKey(Object), get(Object) take any object, which is not there
    // when it is not of the element's or the key's type; C#'s take that type.

    private static bool AsElement<T>(object? o, out T t)
    {
        if (o is T v)
        {
            t = v;
            return true;
        }
        t = default!;
        // a null is an element of a collection of references, as in Java
        return o is null && default(T) is null;
    }

    public static bool ContainsObject<T>(this ICollection<T> c, object? o) => AsElement(o, out T t) && c.Contains(t);

    public static bool RemoveObject<T>(this ICollection<T> c, object? o) => AsElement(o, out T t) && c.Remove(t);

    // a Dictionary has no null key
    public static bool ContainsKeyObject<K, V>(this IDictionary<K, V> d, object? o) => o is K k && d.ContainsKey(k);

    public static V? GetObject<K, V>(this IDictionary<K, V> d, object? o) =>
        o is K k && d.TryGetValue(k, out var v) ? v : default;

    public static V? RemoveKeyObject<K, V>(this IDictionary<K, V> d, object? o) => o is K k ? d.RemoveAndGet(k) : default;

    /// <summary>
    /// Map.putAll(Map&lt;? extends K, ? extends V&gt;): a map of a GenuineVariableDescriptor into one of its
    /// VariableDescriptor; KeyValuePair is a struct, which variance does not convert. Java checked K2 and V2 against K and
    /// V; a constraint would say nothing of null (CS8631 for a V2 that may be null into an object).
    /// </summary>
    public static void PutAll<K, V, K2, V2>(this IDictionary<K, V> d, IEnumerable<KeyValuePair<K2, V2>> other)
    {
        foreach (var (k, v) in other.ToList()) d[(K) (object) k!] = (V) (object?) v!;
    }

    public static V? PutIfAbsent<K, V>(this IDictionary<K, V> d, K key, V value)
    {
        if (d.TryGetValue(key, out var old) && old != null) return old;
        d[key] = value;
        return default;
    }

    public static V ComputeIfAbsent<K, V>(this IDictionary<K, V> d, K key, Func<K, V> f)
    {
        if (d.TryGetValue(key, out var v) && v != null) return v;
        v = f(key);
        if (v != null) d[key] = v;
        return v;
    }

    /// <summary>Map.computeIfPresent: a present value remapped, removed when the function gives null.</summary>
    public static V? ComputeIfPresent<K, V>(this IDictionary<K, V> d, K key, Func<K, V, V?> f)
    {
        if (!d.TryGetValue(key, out var old) || old == null) return default;
        var v = f(key, old);
        if (v == null) d.Remove(key);
        else d[key] = v;
        return v;
    }

    /// <summary>Map.computeIfPresent of a value type, whose function gives null to remove: as Java's Integer.</summary>
    public static V? ComputeIfPresentValue<K, V>(this IDictionary<K, V> d, K key, Func<K, V, V?> f) where V : struct
    {
        if (!d.TryGetValue(key, out var old)) return null;
        var v = f(key, old);
        if (v == null) d.Remove(key);
        else d[key] = v.Value;
        return v;
    }

    public static V Compute<K, V>(this IDictionary<K, V> d, K key, Func<K, V?, V> f)
    {
        d.TryGetValue(key, out var old);
        var v = f(key, old);
        if (v == null) d.Remove(key);
        else d[key] = v;
        return v;
    }

    public static V Merge<K, V>(this IDictionary<K, V> d, K key, V value, Func<V, V, V> f)
    {
        var v = d.TryGetValue(key, out var old) && old != null ? f(old, value) : value;
        if (v == null) d.Remove(key);
        else d[key] = v;
        return v;
    }

    /// <summary>Collection.addAll: whether the collection changed.</summary>
    public static bool AddAll<T>(this ICollection<T> c, IEnumerable<T> items)
    {
        var changed = false;
        foreach (var x in items.ToList())
        {
            if (c is ISet<T> set) changed |= set.Add(x);
            else
            {
                c.Add(x);
                changed = true;
            }
        }
        return changed;
    }

    public static bool AddAll<T>(this ICollection<T> c, params T[] items) => c.AddAll((IEnumerable<T>)items);

    /// <summary>
    /// Java's add, where C#'s Add is void, for a call whose value is used: always true on a List, a set's own answer.
    /// </summary>
    public static bool AddReturning<T>(this ICollection<T> c, T item)
    {
        // a set says whether it added: Java's add of an element a set has is false
        if (c is ISet<T> set) return set.Add(item);
        c.Add(item);
        return true;
    }

    /// <summary>Java's toArray(T[] a): a filled with the elements when it holds them (the next slot null), a new array otherwise.</summary>
    public static T[] ToArray<E, T>(this IEnumerable<E> c, T[] a)
    {
        var items = c.Cast<T>().ToList();
        if (a.Length < items.Count) return items.ToArray();
        items.CopyTo(a);
        if (a.Length > items.Count) a[items.Count] = default!;
        return a;
    }

    /// <summary>Java's containsAll(Collection&lt;?&gt;): every element of other, whatever its type, is in c.</summary>
    public static bool ContainsAll<T>(this IEnumerable<T> c, System.Collections.IEnumerable other)
    {
        var set = c.Cast<object?>().ToHashSet();
        foreach (var o in other) if (!set.Contains(o)) return false;
        return true;
    }

    /// <summary>List.addAll(int, Collection&lt;? extends E&gt;), of a value type too, which variance does not convert.</summary>
    public static bool InsertAll<T, T2>(this IList<T> l, int index, IEnumerable<T2> items)
    {
        var all = items.ToList();
        for (var i = 0; i < all.Count; i++) l.Insert(index + i, (T) (object?) all[i]!);
        return all.Count > 0;
    }

    public static bool RetainAll<T>(this ICollection<T> c, IEnumerable<T> keep)
    {
        var kept = new HashSet<T>(keep);
        var removed = c.Where(x => !kept.Contains(x)).ToList();
        foreach (var x in removed) c.Remove(x);
        return removed.Count > 0;
    }

    /// <summary>List.subList, as a copy.</summary>
    public static List<T> SubList<T>(this IList<T> l, int from, int to) => l.Skip(from).Take(to - from).ToList();

    /// <summary>List.lastIndexOf on an IList, which has IndexOf only: the last index of an equal element, or -1.</summary>
    public static int LastIndexOf<T>(this IList<T> l, T item)
    {
        var eq = EqualityComparer<T>.Default;
        for (int i = l.Count - 1; i >= 0; i--)
        {
            if (eq.Equals(l[i], item)) return i;
        }
        return -1;
    }

    /// <summary>
    /// An IList as an IReadOnlyList, which a Java List&lt;? extends T&gt; is: the list itself where it is one (a List&lt;T&gt;),
    /// else a read-only view of it.
    /// </summary>
    public static IReadOnlyList<T> AsReadOnlyList<T>(this IList<T> l) =>
        l as IReadOnlyList<T> ?? new System.Collections.ObjectModel.ReadOnlyCollection<T>(l);

    /// <summary>List.sort and Collections.sort: stable, as Java's.</summary>
    public static void Sort<T>(this IList<T> l, Comparison<T>? comparison)
    {
        var sorted = l.Order(comparison == null ? JavaComparer<T>.Natural : Comparer<T>.Create(comparison)).ToList();
        for (var i = 0; i < sorted.Count; i++) l[i] = sorted[i];
    }

    public static void Sort<T>(this IList<T> l) => l.Sort(null);

    /// <summary>
    /// Collections.binarySearch: the key's index in a sorted list, in natural order (ordinal for strings) or the
    /// comparator's; else -(insertion point) - 1.
    /// </summary>
    public static int BinarySearch<T>(IList<T> l, T key, Comparison<T>? comparison = null)
    {
        IComparer<T> comparer = comparison == null ? JavaComparer<T>.Natural : Comparer<T>.Create(comparison);
        int low = 0, high = l.Count - 1;
        while (low <= high)
        {
            int mid = low + (high - low) / 2;
            int c = comparer.Compare(l[mid], key);
            if (c < 0) low = mid + 1;
            else if (c > 0) high = mid - 1;
            else return mid;
        }
        return -(low + 1);
    }

    /// <summary>Stack.clone: a shallow copy, the same top.</summary>
    public static Stack<T> CloneStack<T>(Stack<T> s) => new Stack<T>(s.Reverse());

    /// <summary>Stack.clone of a JavaStack: a shallow copy, bottom to top.</summary>
    public static JavaStack<T> CloneStack<T>(JavaStack<T> s) => new JavaStack<T>(s);

    /// <summary>Collections.max: the greatest element, in natural order (ordinal for strings) or the comparator's; the first of equals; empty: NoSuchElementException.</summary>
    public static T Max<T>(IEnumerable<T> c, Comparison<T>? comparison = null) => Extreme(c, comparison, 1);

    /// <summary>Collections.min: the least element, as Max.</summary>
    public static T Min<T>(IEnumerable<T> c, Comparison<T>? comparison = null) => Extreme(c, comparison, -1);

    private static T Extreme<T>(IEnumerable<T> c, Comparison<T>? comparison, int sign)
    {
        Comparison<T> compare = comparison ?? JavaComparer<T>.Natural.Compare;
        using var e = c.GetEnumerator();
        if (!e.MoveNext()) throw new InvalidOperationException("empty collection");
        T best = e.Current;
        while (e.MoveNext())
        {
            if (sign * compare(e.Current, best) > 0) best = e.Current;
        }
        return best;
    }

    /// <summary>Collections.rotate: the element at i moves to (i + distance) mod size.</summary>
    public static void Rotate<T>(IList<T> l, int distance)
    {
        var n = l.Count;
        if (n == 0) return;
        var d = ((distance % n) + n) % n;
        if (d == 0) return;
        var copy = l.ToList();
        for (var i = 0; i < n; i++) l[(i + d) % n] = copy[i];
    }

    /// <summary>Collections.shuffle: Fisher-Yates from the end, as Java's.</summary>
    public static void Shuffle<T>(IList<T> l, Random random)
    {
        for (var i = l.Count - 1; i > 0; i--) Swap(l, i, random.Next(i + 1));
    }

    public static void Swap<T>(IList<T> l, int i, int j) => (l[i], l[j]) = (l[j], l[i]);

    /// <summary>Collections.reverse, in place (LINQ's Reverse is a new sequence).</summary>
    public static void ReverseInPlace<T>(IList<T> l)
    {
        for (int i = 0, j = l.Count - 1; i < j; i++, j--) (l[i], l[j]) = (l[j], l[i]);
    }

    /// <summary>List.remove(int): the element removed.</summary>
    public static T RemoveAtAndGet<T>(this IList<T> l, int index)
    {
        var x = l[index];
        l.RemoveAt(index);
        return x;
    }

    /// <summary>List.set: the element replaced.</summary>
    public static T Set<T>(this IList<T> l, int index, T value)
    {
        var old = l[index];
        l[index] = value;
        return old;
    }

    public static T RemoveFirst<T>(this IList<T> l)
    {
        if (l.Count == 0) throw new InvalidOperationException("empty");
        return l.RemoveAtAndGet(0);
    }

    public static T RemoveLast<T>(this IList<T> l)
    {
        if (l.Count == 0) throw new InvalidOperationException("empty");
        return l.RemoveAtAndGet(l.Count - 1);
    }

    public static T? PeekFirst<T>(this IList<T> l) => l.Count == 0 ? default : l[0];

    public static T? PeekLast<T>(this IList<T> l) => l.Count == 0 ? default : l[^1];

    public static T? PollFirst<T>(this IList<T> l) => l.Count == 0 ? default : l.RemoveAtAndGet(0);

    public static T? PollLast<T>(this IList<T> l) => l.Count == 0 ? default : l.RemoveAtAndGet(l.Count - 1);

    public static bool Offer<T>(this IList<T> l, T x)
    {
        l.Add(x);
        return true;
    }

    /// <summary>Iterable.forEach on anything enumerable; a List's own ForEach takes precedence.</summary>
    public static void ForEach<T>(this IEnumerable<T> e, Action<T> action)
    {
        foreach (var x in e) action(x);
    }

    /// <summary>Map.forEach: the action gets the key and the value; of any dictionary, read-only ones too.</summary>
    public static void ForEach<K, V>(this IEnumerable<KeyValuePair<K, V>> d, Action<K, V> action)
    {
        foreach (var e in d) action(e.Key, e.Value);
    }

    /// <summary>List.indexOf of a read-only list, which has no IndexOf of its own.</summary>
    public static int IndexOf<T>(IReadOnlyList<T> list, T x)
    {
        var comparer = EqualityComparer<T>.Default;
        for (int i = 0; i < list.Count; i++)
        {
            if (comparer.Equals(list[i], x)) return i;
        }
        return -1;
    }

    /// <summary>Stream.reduce without an identity: the default (Optional's empty) for an empty sequence.</summary>
    public static T? Reduce<T>(this IEnumerable<T> e, Func<T, T, T> f)
    {
        using var it = e.GetEnumerator();
        if (!it.MoveNext()) return default;
        var acc = it.Current;
        while (it.MoveNext()) acc = f(acc, it.Current);
        return acc;
    }

    public static IEnumerable<T> Sorted<T>(this IEnumerable<T> e, Comparison<T> comparison) =>
        e.Order(Comparer<T>.Create(comparison));

    // Optional<T> is the value itself, or null
    public static void IfPresent<T>(this T? value, Action<T> action)
    {
        if (value != null) action(value);
    }

    public static R? Map<T, R>(this T? value, Func<T, R> f) => value == null ? default : f(value);

    /// <summary>Optional.map to a value type: Java's Optional&lt;Integer&gt; is int?, which Map's R? is not.</summary>
    public static R? MapValue<T, R>(this T? value, Func<T, R> f) where R : struct => value == null ? null : f(value);

    public static T? Filter<T>(this T? value, Func<T, bool> p) => value != null && p(value) ? value : default;

    /// <summary>Optional.stream: the value, or nothing.</summary>
    public static IEnumerable<T> AsStream<T>(this T? value)
    {
        if (value != null) yield return value;
    }
}

/// <summary>
/// Java's NavigableMap and NavigableSet on SortedDictionary and SortedSet. A SortedSet searches by order in log time
/// (GetViewBetween); a SortedDictionary keeps its keys in order but searches by order only in a walk over them. A
/// sub-map is a copy, where Java's is a view.
/// </summary>
public static class JavaNavigable
{
    public static JavaEntry<K, V>? FirstEntry<K, V>(this SortedDictionary<K, V> m) where K : notnull =>
        m.Count == 0 ? null : new JavaEntry<K, V>(m.First());

    public static JavaEntry<K, V>? LastEntry<K, V>(this SortedDictionary<K, V> m) where K : notnull =>
        m.Count == 0 ? null : new JavaEntry<K, V>(m.Last());

    public static JavaEntry<K, V>? PollFirstEntry<K, V>(this SortedDictionary<K, V> m) where K : notnull
    {
        var first = m.FirstEntry();
        if (first != null) m.Remove(first.Key);
        return first;
    }

    public static JavaEntry<K, V>? PollLastEntry<K, V>(this SortedDictionary<K, V> m) where K : notnull
    {
        var last = m.LastEntry();
        if (last != null) m.Remove(last.Key);
        return last;
    }

    /// <summary>The greatest entry below <paramref name="key"/>, or at it when <paramref name="inclusive"/>.</summary>
    private static JavaEntry<K, V>? Below<K, V>(SortedDictionary<K, V> m, K key, bool inclusive) where K : notnull
    {
        JavaEntry<K, V>? found = null;
        foreach (var e in m)
        {
            var c = m.Comparer.Compare(e.Key, key);
            if (c < 0 || inclusive && c == 0) found = new JavaEntry<K, V>(e);
            else break;
        }
        return found;
    }

    /// <summary>The least entry above <paramref name="key"/>, or at it when <paramref name="inclusive"/>.</summary>
    private static JavaEntry<K, V>? Above<K, V>(SortedDictionary<K, V> m, K key, bool inclusive) where K : notnull
    {
        foreach (var e in m)
        {
            var c = m.Comparer.Compare(e.Key, key);
            if (c > 0 || inclusive && c == 0) return new JavaEntry<K, V>(e);
        }
        return null;
    }

    public static JavaEntry<K, V>? FloorEntry<K, V>(this SortedDictionary<K, V> m, K key) where K : notnull => Below(m, key, true);

    public static JavaEntry<K, V>? LowerEntry<K, V>(this SortedDictionary<K, V> m, K key) where K : notnull => Below(m, key, false);

    public static JavaEntry<K, V>? CeilingEntry<K, V>(this SortedDictionary<K, V> m, K key) where K : notnull => Above(m, key, true);

    public static JavaEntry<K, V>? HigherEntry<K, V>(this SortedDictionary<K, V> m, K key) where K : notnull => Above(m, key, false);

    public static K? FloorKey<K, V>(this SortedDictionary<K, V> m, K key) where K : notnull => Below(m, key, true) is { } e ? e.Key : default;

    public static K? LowerKey<K, V>(this SortedDictionary<K, V> m, K key) where K : notnull => Below(m, key, false) is { } e ? e.Key : default;

    public static K? CeilingKey<K, V>(this SortedDictionary<K, V> m, K key) where K : notnull => Above(m, key, true) is { } e ? e.Key : default;

    public static K? HigherKey<K, V>(this SortedDictionary<K, V> m, K key) where K : notnull => Above(m, key, false) is { } e ? e.Key : default;

    public static SortedDictionary<K, V> HeadMap<K, V>(this SortedDictionary<K, V> m, K to, bool inclusive) where K : notnull =>
        Copy(m, e => { var c = m.Comparer.Compare(e.Key, to); return c < 0 || inclusive && c == 0; });

    public static SortedDictionary<K, V> TailMap<K, V>(this SortedDictionary<K, V> m, K from, bool inclusive) where K : notnull =>
        Copy(m, e => { var c = m.Comparer.Compare(e.Key, from); return c > 0 || inclusive && c == 0; });

    public static SortedDictionary<K, V> SubMap<K, V>(this SortedDictionary<K, V> m, K from, bool fromInclusive, K to,
        bool toInclusive) where K : notnull =>
        m.TailMap(from, fromInclusive).HeadMap(to, toInclusive);

    private static SortedDictionary<K, V> Copy<K, V>(SortedDictionary<K, V> m, Func<KeyValuePair<K, V>, bool> keep) where K : notnull
    {
        var copy = new SortedDictionary<K, V>(m.Comparer);
        foreach (var e in m.Where(keep)) copy[e.Key] = e.Value;
        return copy;
    }

    /// <summary>NavigableSet.pollFirst: the least element, removed; none when empty.</summary>
    public static T? PollFirst<T>(this SortedSet<T> s)
    {
        if (s.Count == 0) return default;
        var first = s.Min!;
        s.Remove(first);
        return first;
    }

    /// <summary>NavigableSet.pollLast: the greatest element, removed; none when empty.</summary>
    public static T? PollLast<T>(this SortedSet<T> s)
    {
        if (s.Count == 0) return default;
        var last = s.Max!;
        s.Remove(last);
        return last;
    }

    public static T? Floor<T>(this SortedSet<T> s, T x) =>
        s.Count == 0 || s.Comparer.Compare(s.Min, x) > 0 ? default : s.GetViewBetween(s.Min, x).Max;

    public static T? Ceiling<T>(this SortedSet<T> s, T x) =>
        s.Count == 0 || s.Comparer.Compare(s.Max, x) < 0 ? default : s.GetViewBetween(x, s.Max).Min;

    public static T? Lower<T>(this SortedSet<T> s, T x)
    {
        if (s.Count == 0 || s.Comparer.Compare(s.Min, x) >= 0) return default;
        foreach (var e in s.GetViewBetween(s.Min, x).Reverse())
        {
            if (s.Comparer.Compare(e, x) < 0) return e;
        }
        return default;
    }

    public static T? Higher<T>(this SortedSet<T> s, T x)
    {
        if (s.Count == 0 || s.Comparer.Compare(s.Max, x) <= 0) return default;
        foreach (var e in s.GetViewBetween(x, s.Max))
        {
            if (s.Comparer.Compare(e, x) > 0) return e;
        }
        return default;
    }
}

/// <summary>Comparator's factories and combinators, for Comparison delegates.</summary>
/// <summary>
/// Map.keySet as a Set: a view of the dictionary's keys, as Java's, whose Remove and Clear remove the entries and whose
/// Add is not supported (UnsupportedOperationException).
/// </summary>
public sealed class JavaKeySet<K, V>(IDictionary<K, V> map) : ISet<K>
{
    public int Count => map.Count;

    public bool IsReadOnly => false;

    public bool Contains(K item) => map.ContainsKey(item);

    public bool Remove(K item) => map.Remove(item);

    public void Clear() => map.Clear();

    public IEnumerator<K> GetEnumerator() => map.Keys.GetEnumerator();

    System.Collections.IEnumerator System.Collections.IEnumerable.GetEnumerator() => GetEnumerator();

    public void CopyTo(K[] array, int index) => map.Keys.CopyTo(array, index);

    public bool Add(K item) => throw new NotSupportedException();

    void ICollection<K>.Add(K item) => throw new NotSupportedException();

    public void UnionWith(IEnumerable<K> other) => throw new NotSupportedException();

    public void IntersectWith(IEnumerable<K> other)
    {
        var keep = new HashSet<K>(other);
        foreach (var k in map.Keys.Where(k => !keep.Contains(k)).ToList()) map.Remove(k);
    }

    public void ExceptWith(IEnumerable<K> other)
    {
        // a copy first: other may be this view itself, s.removeAll(s)
        foreach (var k in other.ToList()) map.Remove(k);
    }

    public void SymmetricExceptWith(IEnumerable<K> other) => throw new NotSupportedException();

    public bool IsSubsetOf(IEnumerable<K> other) => new HashSet<K>(other).IsSupersetOf(this);

    public bool IsSupersetOf(IEnumerable<K> other) => other.All(Contains);

    public bool IsProperSubsetOf(IEnumerable<K> other) => new HashSet<K>(other).IsProperSupersetOf(this);

    public bool IsProperSupersetOf(IEnumerable<K> other) => new HashSet<K>(this).IsProperSupersetOf(other);

    public bool Overlaps(IEnumerable<K> other) => other.Any(Contains);

    public bool SetEquals(IEnumerable<K> other) => new HashSet<K>(other).SetEquals(this);

    public override string ToString() => "[" + string.Join(", ", this) + "]";
}

/// <summary>
/// Map.entrySet as a Set, a view of the map's entries: contains an entry when the map has its key with an equal value,
/// remove removes the key, clear clears the map; adding is not supported, as Java's.
/// </summary>
public sealed class JavaEntrySetView<K, V>(IDictionary<K, V> map) : ISet<KeyValuePair<K, V>>
{
    public int Count => map.Count;

    public bool IsReadOnly => false;

    public bool Contains(KeyValuePair<K, V> item) => map.TryGetValue(item.Key, out var v) && Equals(v, item.Value);

    public bool Remove(KeyValuePair<K, V> item) => Contains(item) && map.Remove(item.Key);

    public void Clear() => map.Clear();

    public IEnumerator<KeyValuePair<K, V>> GetEnumerator() => map.GetEnumerator();

    System.Collections.IEnumerator System.Collections.IEnumerable.GetEnumerator() => GetEnumerator();

    public void CopyTo(KeyValuePair<K, V>[] array, int index) => map.CopyTo(array, index);

    public bool Add(KeyValuePair<K, V> item) => throw new NotSupportedException();

    void ICollection<KeyValuePair<K, V>>.Add(KeyValuePair<K, V> item) => throw new NotSupportedException();

    public void UnionWith(IEnumerable<KeyValuePair<K, V>> other) => throw new NotSupportedException();

    public void IntersectWith(IEnumerable<KeyValuePair<K, V>> other)
    {
        var keep = new HashSet<KeyValuePair<K, V>>(other);
        foreach (var e in map.Where(e => !keep.Contains(e)).ToList()) map.Remove(e.Key);
    }

    public void ExceptWith(IEnumerable<KeyValuePair<K, V>> other)
    {
        // a copy first: other may be this view itself
        foreach (var e in other.ToList()) Remove(e);
    }

    public void SymmetricExceptWith(IEnumerable<KeyValuePair<K, V>> other) => throw new NotSupportedException();

    public bool IsSubsetOf(IEnumerable<KeyValuePair<K, V>> other) => new HashSet<KeyValuePair<K, V>>(other).IsSupersetOf(this);

    public bool IsSupersetOf(IEnumerable<KeyValuePair<K, V>> other) => other.All(Contains);

    public bool IsProperSubsetOf(IEnumerable<KeyValuePair<K, V>> other) => new HashSet<KeyValuePair<K, V>>(other).IsProperSupersetOf(this);

    public bool IsProperSupersetOf(IEnumerable<KeyValuePair<K, V>> other) => new HashSet<KeyValuePair<K, V>>(this).IsProperSupersetOf(other);

    public bool Overlaps(IEnumerable<KeyValuePair<K, V>> other) => other.Any(Contains);

    public bool SetEquals(IEnumerable<KeyValuePair<K, V>> other) => new HashSet<KeyValuePair<K, V>>(other).SetEquals(this);

    public override string ToString() => "[" + string.Join(", ", this.Select(e => e.Key + "=" + e.Value)) + "]";
}

/// <summary>
/// Java's LinkedHashSet: a hash set that iterates in insertion order, also after a removal, where .NET's HashSet
/// reuses a removed element's slot for the next one added. Re-adding a present element keeps its place. A null
/// element is allowed, as in Java.
/// </summary>
public class JavaLinkedHashSet<T> : ISet<T>, IReadOnlySet<T>
{
#pragma warning disable CS8714 // null is kept apart, in nullNode
    private readonly Dictionary<T, LinkedListNode<T>> index;
#pragma warning restore CS8714
    private readonly LinkedList<T> order = new();
    private LinkedListNode<T>? nullNode;

    public JavaLinkedHashSet() => index = new();

    public JavaLinkedHashSet(int capacity) => index = new(capacity);

    public JavaLinkedHashSet(IEnumerable<T> items) : this()
    {
        foreach (var item in items) Add(item);
    }

    public int Count => order.Count;

    public bool IsReadOnly => false;

    public bool Add(T item)
    {
        if (item is null)
        {
            if (nullNode != null) return false;
            nullNode = order.AddLast(item);
            return true;
        }
        if (index.ContainsKey(item)) return false;
        index[item] = order.AddLast(item);
        return true;
    }

    void ICollection<T>.Add(T item) => Add(item);

    public bool Contains(T item) => item is null ? nullNode != null : index.ContainsKey(item);

    public bool Remove(T item)
    {
        if (item is null)
        {
            if (nullNode == null) return false;
            order.Remove(nullNode);
            nullNode = null;
            return true;
        }
        if (!index.Remove(item, out var node)) return false;
        order.Remove(node);
        return true;
    }

    public void Clear()
    {
        index.Clear();
        order.Clear();
        nullNode = null;
    }

    public void CopyTo(T[] array, int arrayIndex) => order.CopyTo(array, arrayIndex);

    public IEnumerator<T> GetEnumerator() => order.GetEnumerator();

    System.Collections.IEnumerator System.Collections.IEnumerable.GetEnumerator() => GetEnumerator();

    public void UnionWith(IEnumerable<T> other)
    {
        foreach (var item in other) Add(item);
    }

    public void ExceptWith(IEnumerable<T> other)
    {
        foreach (var item in other) Remove(item);
    }

    public void IntersectWith(IEnumerable<T> other)
    {
        var keep = new HashSet<T>(other);
        foreach (var item in order.Where(x => !keep.Contains(x)).ToList()) Remove(item);
    }

    public void SymmetricExceptWith(IEnumerable<T> other)
    {
        foreach (var item in new HashSet<T>(other))
            if (!Remove(item)) Add(item);
    }

    private HashSet<T> Snapshot() => new(order);

    public bool IsSubsetOf(IEnumerable<T> other) => Snapshot().IsSubsetOf(other);

    public bool IsSupersetOf(IEnumerable<T> other) => Snapshot().IsSupersetOf(other);

    public bool IsProperSubsetOf(IEnumerable<T> other) => Snapshot().IsProperSubsetOf(other);

    public bool IsProperSupersetOf(IEnumerable<T> other) => Snapshot().IsProperSupersetOf(other);

    public bool Overlaps(IEnumerable<T> other) => other.Any(Contains);

    public bool SetEquals(IEnumerable<T> other) => Snapshot().SetEquals(other);
}

/// <summary>A sorted set's and map's Java members that copy where Java gives a view.</summary>
public static class JavaSortedSets
{
    /// <summary>SortedSet.removeFirst: the least element, removed; NoSuchElementException when empty.</summary>
    public static T RemoveFirst<T>(this SortedSet<T> s)
    {
        if (s.Count == 0) throw new InvalidOperationException("empty set");
        var first = s.Min!;
        s.Remove(first);
        return first;
    }

    public static T RemoveLast<T>(this SortedSet<T> s)
    {
        if (s.Count == 0) throw new InvalidOperationException("empty set");
        var last = s.Max!;
        s.Remove(last);
        return last;
    }

    /// <summary>SortedSet.subSet(from, to), from inclusive, to exclusive: a copy, not Java's view.</summary>
    public static SortedSet<T> SubSet<T>(this SortedSet<T> s, T from, T to) => s.SubSet(from, true, to, false);

    public static SortedSet<T> SubSet<T>(this SortedSet<T> s, T from, bool fromInclusive, T to, bool toInclusive)
    {
        if (s.Comparer.Compare(from, to) > 0) throw new ArgumentException("from > to");
        return new SortedSet<T>(s.GetViewBetween(from, to).Where(x =>
            (fromInclusive || s.Comparer.Compare(x, from) != 0) && (toInclusive || s.Comparer.Compare(x, to) != 0)),
            s.Comparer);
    }

    /// <summary>NavigableMap.navigableKeySet: the keys in order, a copy, not Java's view.</summary>
    public static SortedSet<K> NavigableKeySet<K, V>(this SortedDictionary<K, V> m) where K : notnull =>
        new(m.Keys, m.Comparer);
}

/// <summary>
/// Java's natural order: Comparable's compareTo. A String's is ordinal, by UTF-16 code unit ("B" before "a"), where
/// .NET's default comparer for strings is the culture's ("a" before "B"); any other type's is its CompareTo.
/// </summary>
public static class JavaComparer<T>
{
    public static readonly IComparer<T> Natural = typeof(T) == typeof(string)
        ? (IComparer<T>) (object) StringComparer.Ordinal
        : typeof(T).IsAssignableFrom(typeof(string))
            ? Comparer<T>.Create((a, b) => a is string s && b is string t
                ? string.CompareOrdinal(s, t) : Comparer<T>.Default.Compare(a, b))
            : Comparer<T>.Default;
}

public static class JavaComparator
{
    public static Comparison<T> Comparing<T, K>(Func<T, K> key) =>
        (a, b) => JavaComparer<K>.Natural.Compare(key(a), key(b));

    /// <summary>Comparator.comparing with the compared type given, Comparing&lt;T&gt;(o => o.Id): a lambda's
    /// parameter type cannot be inferred from its use.</summary>
    public static Comparison<T> Comparing<T>(Func<T, IComparable> key) =>
        (a, b) => JavaComparer<IComparable>.Natural.Compare(key(a), key(b));

    public static Comparison<T> ThenComparing<T, K>(this Comparison<T> first, Func<T, K> key) =>
        first.ThenComparing(Comparing(key));

    public static Comparison<T> ThenComparing<T>(this Comparison<T> first, Comparison<T> second) =>
        (a, b) =>
        {
            var c = first(a, b);
            return c != 0 ? c : second(a, b);
        };

    public static Comparison<T> Reversed<T>(this Comparison<T> c) => (a, b) => c(b, a);

    public static Comparison<T> ReverseOrder<T>() => (a, b) => JavaComparer<T>.Natural.Compare(b, a);

    public static Comparison<KeyValuePair<K, V>> ComparingByKey<K, V>() =>
        (a, b) => JavaComparer<K>.Natural.Compare(a.Key, b.Key);

    public static Comparison<KeyValuePair<K, V>> ComparingByValue<K, V>() =>
        (a, b) => JavaComparer<V>.Natural.Compare(a.Value, b.Value);
}

/// <summary>
/// What a mapping leaves out of the translation (<c>exclude</c>), where the translated code still reaches it: a call
/// that fails as the Java code would without the excluded library, with the type the call has.
/// </summary>
public static class JavaUnsupported
{
    public static T Value<T>(string what) => throw new NotSupportedException(what + " is not supported in .NET");

    public static void Call(string what) => throw new NotSupportedException(what + " is not supported in .NET");
}

/// <summary>Java's String methods that differ from the BCL's.</summary>
public static class JavaString
{
    /// <summary>String.hashCode, whose value Java specifies: s[0]*31^(n-1) + … + s[n-1]. .NET's differs per run.</summary>
    public static int HashCode(string s)
    {
        int hash = 0;
        foreach (char c in s) hash = unchecked(31 * hash + c);
        return hash;
    }

    /// <summary>String.getChars: the chars of [srcBegin, srcEnd) into dst at dstBegin.</summary>
    public static void GetChars(string s, int srcBegin, int srcEnd, char[] dst, int dstBegin) =>
        s.CopyTo(srcBegin, dst, dstBegin, srcEnd - srcBegin);

    /// <summary>String.regionMatches: len chars of s from toffset equal other's from ooffset; false out of range.</summary>
    public static bool RegionMatches(string s, int toffset, string other, int ooffset, int len) =>
        RegionMatches(s, false, toffset, other, ooffset, len);

    /// <summary>String.regionMatches, ignoring case as Java does: each char's upper case, or its lower case, equal.</summary>
    public static bool RegionMatches(string s, bool ignoreCase, int toffset, string other, int ooffset, int len)
    {
        if (ooffset < 0 || toffset < 0 || toffset > (long) s.Length - len || ooffset > (long) other.Length - len)
            return false;
        for (int i = 0; i < len; i++)
        {
            char c1 = s[toffset + i], c2 = other[ooffset + i];
            if (c1 == c2) continue;
            if (!ignoreCase) return false;
            char u1 = char.ToUpperInvariant(c1), u2 = char.ToUpperInvariant(c2);
            if (u1 != u2 && char.ToLowerInvariant(u1) != char.ToLowerInvariant(u2)) return false;
        }
        return true;
    }

    /// <summary>String.indent: each line n spaces more, or up to -n leading white space less; each ends in \n.</summary>
    public static string Indent(string s, int n)
    {
        if (s.Length == 0) return "";
        var lines = s.Split(["\r\n", "\r", "\n"], StringSplitOptions.None);
        int count = s.EndsWith('\n') || s.EndsWith('\r') ? lines.Length - 1 : lines.Length;
        var sb = new StringBuilder();
        for (int i = 0; i < count; i++)
        {
            var line = lines[i];
            if (n > 0) sb.Append(' ', n);
            else if (n < 0)
            {
                int strip = 0;
                while (strip < -n && strip < line.Length && char.IsWhiteSpace(line[strip])) strip++;
                line = line[strip..];
            }
            sb.Append(line).Append('\n');
        }
        return sb.ToString();
    }

    /// <summary>StringBuilder.replace(start, end, str): end past the length is the length.</summary>
    public static StringBuilder ReplaceRange(this StringBuilder sb, int start, int end, string str)
    {
        if (start < 0 || start > sb.Length || start > end) throw new ArgumentOutOfRangeException(nameof(start));
        return sb.Remove(start, Math.Min(end, sb.Length) - start).Insert(start, str);
    }

    /// <summary>String.replaceAll: the replacement in Java's syntax (JavaMatcher.Expand).</summary>
    public static string ReplaceAll(string s, string regex, string replacement) =>
        new JavaMatcher(new Regex(regex), s).ReplaceAll(replacement);

    public static string ReplaceFirst(string s, string regex, string replacement) =>
        new JavaMatcher(new Regex(regex), s).ReplaceFirst(replacement);

    /// <summary>String.split: a regular expression; trailing empty strings removed unless a limit is given.</summary>
    public static string[] SplitRegex(this string s, string regex, int limit = 0) =>
        SplitRegex(s, new Regex(regex, RegexOptions.ExplicitCapture), limit);

    /// <summary>Pattern.split: as String.split, of a compiled pattern.</summary>
    public static string[] SplitRegex(this string s, Regex r, int limit = 0)
    {
        if (s.Length == 0) return [""];
        var parts = new List<string>();
        var start = 0;
        foreach (Match m in r.Matches(s))
        {
            if (limit > 0 && parts.Count == limit - 1) break;
            if (m.Length == 0 && (m.Index == 0 || m.Index >= s.Length)) continue; // no empty leading substring
            if (m.Index == 0 && m.Length > 0 && start == 0)
            {
                parts.Add("");
                start = m.Length;
                continue;
            }
            parts.Add(s[start..m.Index]);
            start = m.Index + m.Length;
        }
        parts.Add(s[start..]);
        if (limit == 0)
        {
            while (parts.Count > 0 && parts[^1].Length == 0) parts.RemoveAt(parts.Count - 1);
        }
        return parts.ToArray();
    }

    public static JavaByte[] GetBytes(string s, Encoding encoding) => encoding.GetBytes(s).AsSigned();

    /// <summary>String.getBytes(charsetName): the charset Java names (UTF-16BE, cp1252, ...).</summary>
    public static JavaByte[] GetBytes(string s, string charsetName) => GetBytes(s, JavaCharsets.ForName(charsetName));

    /// <summary>String.compareToIgnoreCase: each char's upper case, then its lower case, compared; the difference.</summary>
    public static int CompareToIgnoreCase(string a, string b)
    {
        var n = Math.Min(a.Length, b.Length);
        for (var i = 0; i < n; i++)
        {
            char c1 = a[i], c2 = b[i];
            if (c1 == c2) continue;
            c1 = char.ToUpperInvariant(c1);
            c2 = char.ToUpperInvariant(c2);
            if (c1 == c2) continue;
            c1 = char.ToLowerInvariant(c1);
            c2 = char.ToLowerInvariant(c2);
            if (c1 != c2) return c1 - c2;
        }
        return a.Length - b.Length;
    }

    /// <summary>Integer.toString(i, radix) and Long's: a sign and the digits, 0-9 a-z; radix 10 outside 2..36.</summary>
    public static string ToString(long l, int radix)
    {
        if (radix < 2 || radix > 36) radix = 10;
        if (l == 0) return "0";
        var negative = l < 0;
        var digits = new System.Text.StringBuilder();
        // the minimum's absolute value does not fit: its digits from the negative value
        for (var v = l; v != 0; v /= radix) digits.Insert(0, "0123456789abcdefghijklmnopqrstuvwxyz"[(int) Math.Abs(v % radix)]);
        return negative ? "-" + digits : digits.ToString();
    }

    public static string ValueOf(object? o) => o switch
    {
        null => "null",
        string s => s,
        bool b => ValueOf(b),
        double d => ValueOf(d),
        float f => ValueOf(f),
        char[] a => new string(a),
        _ when Library(o.GetType()) => LibraryValueOf(o),
        _ => o.ToString()!
    };

    /// <summary>A type of the BCL or of this library, whose ToString is not Java's toString.</summary>
    private static bool Library(Type t) => t.Namespace is { } n
        && (n.StartsWith("System", StringComparison.Ordinal) || n == "Maddi.JavaCompat");

    /// <summary>
    /// AbstractCollection's "[a, b]", AbstractMap's "{k=v}", an entry's "k=v", each element as String.valueOf; else
    /// the object's own ToString.
    /// </summary>
    private static string LibraryValueOf(object o)
    {
        var t = o.GetType();
        if (t.IsGenericType && t.GetGenericTypeDefinition() == typeof(KeyValuePair<,>))
        {
            return ValueOf(t.GetProperty("Key")!.GetValue(o)) + "=" + ValueOf(t.GetProperty("Value")!.GetValue(o));
        }
        if (o is not System.Collections.IEnumerable e) return o.ToString()!;
        var map = o is System.Collections.IDictionary || t.GetInterfaces().Any(i => i.IsGenericType
            && (i.GetGenericTypeDefinition() == typeof(IDictionary<,>)
                || i.GetGenericTypeDefinition() == typeof(IReadOnlyDictionary<,>)));
        var parts = new List<string>();
        foreach (var x in e)
        {
            parts.Add(x is System.Collections.DictionaryEntry d
                ? ValueOf(d.Key) + "=" + ValueOf(d.Value)
                : ReferenceEquals(x, o) ? (map ? "(this Map)" : "(this Collection)") : ValueOf(x));
        }
        return map ? "{" + string.Join(", ", parts) + "}" : "[" + string.Join(", ", parts) + "]";
    }

    public static string ValueOf(bool b) => b ? "true" : "false";

    public static string ValueOf(char c) => c.ToString();

    public static string ValueOf(int i) => i.ToString(CultureInfo.InvariantCulture);

    public static string ValueOf(long l) => l.ToString(CultureInfo.InvariantCulture);

    public static string ValueOf(char[] a) => new string(a);

    /// <summary>Double.toString: "1.0", "1.0E10", "NaN", "Infinity".</summary>
    public static string ValueOf(double d)
    {
        if (double.IsNaN(d)) return "NaN";
        if (double.IsInfinity(d)) return d > 0 ? "Infinity" : "-Infinity";
        if (d == 0) return 1 / d < 0 ? "-0.0" : "0.0";
        var abs = Math.Abs(d);
        if (abs >= 1e-3 && abs < 1e7)
        {
            var s = d.ToString("R", CultureInfo.InvariantCulture);
            return s.Contains('.') ? s : s + ".0";
        }
        // the shortest digits that give d, "1E-06", "12345678" or "1.5E+25", with one of them before the point
        var r = abs.ToString("R", CultureInfo.InvariantCulture);
        int at = r.IndexOf('E');
        int exponent = at < 0 ? 0 : int.Parse(r[(at + 1)..], CultureInfo.InvariantCulture);
        var plain = at < 0 ? r : r[..at];
        int point = plain.IndexOf('.');
        exponent += (point < 0 ? plain.Length : point) - 1;
        var digits = plain.Replace(".", "");
        var significant = digits.TrimStart('0');
        exponent -= digits.Length - significant.Length;
        significant = significant.TrimEnd('0');
        if (significant.Length == 1)
        {
            // Java has two digits at least, the nearest ones: 4.9E-324, where 5E-324 gives the same double
            var two = abs.ToString("E1", CultureInfo.InvariantCulture);
            if (double.Parse(two, CultureInfo.InvariantCulture) == abs)
            {
                exponent = int.Parse(two[(two.IndexOf('E') + 1)..], CultureInfo.InvariantCulture);
                significant = two[2] == '0' ? two[..1] : two[..1] + two[2];
            }
        }
        return (d < 0 ? "-" : "") + significant[0] + "." + (significant.Length > 1 ? significant[1..] : "0") + "E" + exponent;
    }

    public static string ValueOf(float f) => float.IsNaN(f) || float.IsInfinity(f) || f == 0
        ? ValueOf((double)f)
        : ValueOf(double.Parse(Digits(f), CultureInfo.InvariantCulture));

    /// <summary>The shortest digits that give f, of one digit the nearest two where they do too: 1.4E-45.</summary>
    private static string Digits(float f)
    {
        var two = f.ToString("E1", CultureInfo.InvariantCulture);
        return float.Parse(two, CultureInfo.InvariantCulture) == f ? two : f.ToString("R", CultureInfo.InvariantCulture);
    }

    /// <summary>%x: a negative number in its own width's two's complement, as Java's (ffffffff for an int's -1).</summary>
    private static string Hex(object? arg) => arg switch
    {
        int i => ((uint)i).ToString("x", CultureInfo.InvariantCulture),
        long l => ((ulong)l).ToString("x", CultureInfo.InvariantCulture),
        short s => ((ushort)s).ToString("x", CultureInfo.InvariantCulture),
        sbyte b => ((byte)b).ToString("x", CultureInfo.InvariantCulture),
        System.Numerics.BigInteger big => big.Sign < 0 ? "-" + (-big).ToString("x", CultureInfo.InvariantCulture).TrimStart('0')
            : big.IsZero ? "0" : big.ToString("x", CultureInfo.InvariantCulture).TrimStart('0'),
        _ => Convert.ToString(Convert.ToInt64(arg, CultureInfo.InvariantCulture), 16)
    };

    /// <summary>String.format: Java's %-conversions (s, d, x, X, c, b, f, n, %), with flags, width and precision.</summary>
    public static string Format(string format, params object?[] args)
    {
        var sb = new StringBuilder();
        var next = 0;
        var i = 0;
        while (i < format.Length)
        {
            var c = format[i++];
            if (c != '%')
            {
                sb.Append(c);
                continue;
            }
            var spec = Regex.Match(format[i..], @"^(\d+\$)?([-#+ 0,(]*)(\d+)?(\.\d+)?([a-zA-Z%])");
            if (!spec.Success) throw new FormatException("bad format specifier at " + (i - 1) + ": " + format);
            i += spec.Length;
            var conversion = spec.Groups[5].Value[0];
            if (conversion == 'n')
            {
                sb.Append(Environment.NewLine);
                continue;
            }
            if (conversion == '%')
            {
                sb.Append('%');
                continue;
            }
            var arg = spec.Groups[1].Success
                ? args[int.Parse(spec.Groups[1].Value.TrimEnd('$'), CultureInfo.InvariantCulture) - 1]
                : args[next++];
            var flags = spec.Groups[2].Value;
            var precision = spec.Groups[4].Success ? int.Parse(spec.Groups[4].Value[1..], CultureInfo.InvariantCulture) : -1;
            var text = conversion switch
            {
                's' or 'S' => arg is string str ? str : ValueOf(arg),
                'd' => Convert.ToInt64(arg, CultureInfo.InvariantCulture)
                    .ToString(flags.Contains(',') ? "N0" : "D", CultureInfo.InvariantCulture),
                'x' => Hex(arg),
                'X' => Hex(arg).ToUpperInvariant(),
                'c' => arg is char ch ? ch.ToString() : ((char)Convert.ToInt32(arg, CultureInfo.InvariantCulture)).ToString(),
                'b' => ValueOf(arg is bool b ? b : arg != null),
                'f' => Convert.ToDouble(arg, CultureInfo.InvariantCulture)
                    .ToString("F" + (precision < 0 ? 6 : precision), CultureInfo.InvariantCulture),
                _ => throw new FormatException("unsupported conversion %" + conversion)
            };
            if (char.IsUpper(conversion) && conversion != 'X') text = text.ToUpperInvariant();
            if (precision >= 0 && conversion is 's' or 'S' && text.Length > precision) text = text[..precision];
            if (spec.Groups[3].Success)
            {
                var width = int.Parse(spec.Groups[3].Value, CultureInfo.InvariantCulture);
                // %05d of -5 is -0005: the zeros after the sign
                text = flags.Contains('-') ? text.PadRight(width)
                    : flags.Contains('0') && text.StartsWith('-') ? "-" + text[1..].PadLeft(width - 1, '0')
                    : flags.Contains('0') ? text.PadLeft(width, '0') : text.PadLeft(width);
            }
            sb.Append(text);
        }
        return sb.ToString();
    }

    public static StringBuilder Reverse(this StringBuilder sb)
    {
        var chars = sb.ToString().ToCharArray();
        Array.Reverse(chars);
        return sb.Clear().Append(chars);
    }
}

/// <summary>Character's classification as Java has it.</summary>
public static class JavaCharacter
{
    // Character.getType's categories, by Java's numbers
    public const int Unassigned = 0;
    public const int UppercaseLetter = 1;
    public const int LowercaseLetter = 2;
    public const int TitlecaseLetter = 3;
    public const int ModifierLetter = 4;
    public const int OtherLetter = 5;
    public const int NonSpacingMark = 6;
    public const int EnclosingMark = 7;
    public const int CombiningSpacingMark = 8;
    public const int DecimalDigitNumber = 9;
    public const int LetterNumber = 10;
    public const int OtherNumber = 11;
    public const int DashPunctuation = 20;
    public const int StartPunctuation = 21;
    public const int EndPunctuation = 22;
    public const int ConnectorPunctuation = 23;
    public const int OtherPunctuation = 24;
    public const int MathSymbol = 25;
    public const int CurrencySymbol = 26;
    public const int ModifierSymbol = 27;
    public const int OtherSymbol = 28;
    public const int InitialQuotePunctuation = 29;
    public const int FinalQuotePunctuation = 30;
    public const int SpaceSeparator = 12;
    public const int LineSeparator = 13;
    public const int ParagraphSeparator = 14;
    public const int Control = 15;
    public const int Format = 16;
    public const int PrivateUse = 18;
    public const int Surrogate = 19;

    private static readonly int[] Types =
    {
        1, 2, 3, 4, 5, // letters: upper, lower, title, modifier, other
        6, 8, 7, // marks: non-spacing, spacing combining, enclosing
        9, 10, 11, // numbers: decimal digit, letter, other
        12, 13, 14, // separators: space, line, paragraph
        15, 16, 19, 18, // control, format, surrogate, private use
        23, 20, 21, 22, 29, 30, 24, // punctuation: connector, dash, open, close, initial quote, final quote, other
        25, 26, 27, 28, // symbols: math, currency, modifier, other
        0, // other, not assigned
    };

    /// <summary>Character.getType: the UnicodeCategory, in Java's numbering.</summary>
    public static int GetType(int c) =>
        Types[(int)CharUnicodeInfo.GetUnicodeCategory(c)];

    /// <summary>
    /// Character.digit: the value of a digit in the radix, -1 for none: a decimal digit of any script, a Latin letter,
    /// ASCII or fullwidth, for 10 and up.
    /// </summary>
    public static int Digit(int c, int radix)
    {
        if (radix < 2 || radix > 36 || c < 0 || c > 0x10FFFF) return -1;
        int value = -1;
        if (c is >= 'a' and <= 'z') value = c - 'a' + 10;
        else if (c is >= 'A' and <= 'Z') value = c - 'A' + 10;
        else if (c is >= 0xFF41 and <= 0xFF5A) value = c - 0xFF41 + 10;
        else if (c is >= 0xFF21 and <= 0xFF3A) value = c - 0xFF21 + 10;
        else if (CharUnicodeInfo.GetUnicodeCategory(c) == UnicodeCategory.DecimalDigitNumber)
        {
            value = (int) CharUnicodeInfo.GetNumericValue(char.ConvertFromUtf32(c), 0);
        }
        return value < radix ? value : -1;
    }

    /// <summary>Character.isBmpCodePoint: below 0x10000.</summary>
    public static bool IsBmpCodePoint(int c) => c >>> 16 == 0;

    /// <summary>Character.toCodePoint: the code point of a surrogate pair, unchecked as Java's.</summary>
    public static int ToCodePoint(char high, char low) => (high << 10) + low + (0x10000 - (0xD800 << 10) - 0xDC00);

    /// <summary>Character.isValidCodePoint: 0 to 0x10FFFF.</summary>
    public static bool IsValidCodePoint(int c) => (uint) c <= 0x10FFFF;

    /// <summary>Character.forDigit: the digit in the radix, its letters lower case; '\0' for a digit or radix out of range.</summary>
    public static char ForDigit(int digit, int radix)
    {
        if (digit < 0 || digit >= radix || radix < 2 || radix > 36) return '\0';
        return (char) (digit < 10 ? '0' + digit : 'a' - 10 + digit);
    }

    public static bool IsJavaIdentifierStart(int c)
    {
        if (c == '$' || c == '_') return true;
        var category = CharUnicodeInfo.GetUnicodeCategory(c);
        // the categories of char.IsLetter, for a code point outside the BMP too
        return category is UnicodeCategory.UppercaseLetter or UnicodeCategory.LowercaseLetter
                   or UnicodeCategory.TitlecaseLetter or UnicodeCategory.ModifierLetter or UnicodeCategory.OtherLetter
                   or UnicodeCategory.LetterNumber
            or UnicodeCategory.ConnectorPunctuation or UnicodeCategory.CurrencySymbol;
    }

    public static bool IsJavaIdentifierPart(int c)
    {
        if (IsJavaIdentifierStart(c)) return true;
        var category = CharUnicodeInfo.GetUnicodeCategory(c);
        return category is UnicodeCategory.DecimalDigitNumber or UnicodeCategory.NonSpacingMark
                   or UnicodeCategory.SpacingCombiningMark
               || IsIdentifierIgnorable(c);
    }

    public static bool IsIdentifierIgnorable(int c) =>
        c is >= 0 and <= 8 or >= 0xE and <= 0x1B or >= 0x7F and <= 0x9F
        || CharUnicodeInfo.GetUnicodeCategory(c) == UnicodeCategory.Format;
}

public static class JavaMath
{
    /// <summary>Math.signum: -1.0, 0.0 or 1.0 of the sign, a zero and NaN themselves (Math.Sign throws for NaN).</summary>
    public static double Signum(double d) => d > 0 ? 1.0 : d < 0 ? -1.0 : d;

    public static float Signum(float f) => f > 0 ? 1.0f : f < 0 ? -1.0f : f;

    /// <summary>Math.abs(int): the minimum is its own absolute value, as two's complement wraps it.</summary>
    public static int Abs(int i) => i < 0 ? unchecked(-i) : i;

    /// <summary>Math.abs(long): the minimum is its own absolute value.</summary>
    public static long Abs(long l) => l < 0 ? unchecked(-l) : l;

    // Java's: the nearest, ties up; d + 0.5 would round 0.49999999999999994 up to 1. NaN is 0, an infinity the
    // extreme value, as .NET's saturating conversion has it
    public static long Round(double d)
    {
        var floor = Math.Floor(d);
        return (long)(d - floor >= 0.5 ? floor + 1 : floor);
    }

    public static int Round(float f)
    {
        var floor = MathF.Floor(f);
        return (int)(f - floor >= 0.5f ? floor + 1 : floor);
    }

    public static int FloorMod(int x, int y) => ((x % y) + y) % y;

    public static long FloorMod(long x, long y) => ((x % y) + y) % y;

    public static int FloorDiv(int x, int y) => (int)Math.Floor((double)x / y);

    public static long FloorDiv(long x, long y) => x / y - ((x % y != 0 && (x ^ y) < 0) ? 1 : 0);

    /// <summary>BigDecimal.stripTrailingZeros: a decimal divided by 1.000…0 keeps the fewest digits that represent it.</summary>
    public static decimal StripTrailingZeros(decimal d) => d / 1.0000000000000000000000000000m;

    /// <summary>BigDecimal.pow(n): exact, by squaring; a negative exponent throws, as Java's.</summary>
    public static decimal Pow(decimal d, int n)
    {
        if (n < 0) throw new ArithmeticException("Invalid operation");
        decimal result = 1m;
        for (var b = d; n > 0; n >>= 1, b *= b)
        {
            if ((n & 1) == 1) result *= b;
        }
        return result;
    }

    /// <summary>BigDecimal.unscaledValue: the decimal's 96-bit integer, with its sign.</summary>
    public static System.Numerics.BigInteger UnscaledValue(decimal d)
    {
        var bits = decimal.GetBits(d);
        var magnitude = new System.Numerics.BigInteger((uint) bits[0])
                        | new System.Numerics.BigInteger((uint) bits[1]) << 32
                        | new System.Numerics.BigInteger((uint) bits[2]) << 64;
        return bits[3] < 0 ? -magnitude : magnitude;
    }

    /// <summary>Duration.getNano: the nanoseconds within the second, from its whole seconds downwards.</summary>
    public static int Nano(TimeSpan duration)
    {
        var ticks = duration.Ticks % TimeSpan.TicksPerSecond;
        if (ticks < 0) ticks += TimeSpan.TicksPerSecond;
        return (int) (ticks * 100);
    }
}

/// <summary>java.util.function's default methods on C#'s delegates.</summary>
/// <summary>java.time.temporal.ChronoUnit, which is what a TemporalUnit is; ToString is Java's, "Days".</summary>
public enum JavaChronoUnit
{
    Nanos, Micros, Millis, Seconds, Minutes, Hours, HalfDays, Days, Weeks, Months, Years, Decades, Centuries,
    Millennia, Eras, Forever
}

/// <summary>
/// java.time.temporal.Temporal's plus, until and isSupported on the BCL's dates and times, which share no interface
/// for them: DateOnly is a LocalDate, TimeOnly a LocalTime, DateTime a LocalDateTime, DateTimeOffset an Instant or an
/// OffsetDateTime. A unit a value does not support throws, as Java's UnsupportedTemporalTypeException.
/// </summary>
public static class JavaTemporal
{
    private static long Ticks(JavaChronoUnit unit) => unit switch
    {
        JavaChronoUnit.Micros => 10,
        JavaChronoUnit.Millis => TimeSpan.TicksPerMillisecond,
        JavaChronoUnit.Seconds => TimeSpan.TicksPerSecond,
        JavaChronoUnit.Minutes => TimeSpan.TicksPerMinute,
        JavaChronoUnit.Hours => TimeSpan.TicksPerHour,
        JavaChronoUnit.HalfDays => TimeSpan.TicksPerHour * 12,
        _ => throw Unsupported(unit)
    };

    private static int MonthsOf(JavaChronoUnit unit) => unit switch
    {
        JavaChronoUnit.Months => 1,
        JavaChronoUnit.Years => 12,
        JavaChronoUnit.Decades => 120,
        JavaChronoUnit.Centuries => 1200,
        JavaChronoUnit.Millennia => 12000,
        _ => throw Unsupported(unit)
    };

    private static bool TimeBased(JavaChronoUnit unit) => unit <= JavaChronoUnit.HalfDays;

    private static bool DateBased(JavaChronoUnit unit) => unit >= JavaChronoUnit.Days && unit <= JavaChronoUnit.Millennia;

    private static ArgumentOutOfRangeException Unsupported(JavaChronoUnit unit) =>
        new(nameof(unit), "Unsupported unit: " + unit);

    public static bool IsSupported(object? temporal, JavaChronoUnit unit) => temporal switch
    {
        DateOnly => DateBased(unit),
        TimeOnly => TimeBased(unit),
        DateTime or DateTimeOffset => TimeBased(unit) || DateBased(unit),
        _ => false
    };

    // a time-based amount in ticks: a nanosecond is a hundredth of one
    private static long AmountTicks(long amount, JavaChronoUnit unit) =>
        unit == JavaChronoUnit.Nanos ? amount / 100 : checked(amount * Ticks(unit));

    private static DateTime Plus(DateTime t, long amount, JavaChronoUnit unit) => unit switch
    {
        _ when TimeBased(unit) => t.AddTicks(AmountTicks(amount, unit)),
        JavaChronoUnit.Days => t.AddDays(amount),
        JavaChronoUnit.Weeks => t.AddDays(checked(amount * 7)),
        _ when DateBased(unit) => t.AddMonths(checked((int)(amount * MonthsOf(unit)))),
        _ => throw Unsupported(unit)
    };

    public static T Plus<T>(T temporal, long amount, JavaChronoUnit unit)
    {
        object result = temporal switch
        {
            DateOnly d when DateBased(unit) => DateOnly.FromDateTime(Plus(d.ToDateTime(TimeOnly.MinValue), amount, unit)),
            TimeOnly t when TimeBased(unit) => t.Add(TimeSpan.FromTicks(AmountTicks(amount, unit) % TimeSpan.TicksPerDay)),
            DateTime t => Plus(t, amount, unit),
            DateTimeOffset t => new DateTimeOffset(Plus(t.DateTime, amount, unit), t.Offset),
            _ => throw Unsupported(unit)
        };
        return (T)result;
    }

    public static T Minus<T>(T temporal, long amount, JavaChronoUnit unit) =>
        amount == long.MinValue ? Plus(Plus(temporal, long.MaxValue, unit), 1, unit) : Plus(temporal, -amount, unit);

    /// <summary>Temporal.plus(TemporalAmount): a Duration, TimeSpan, or a Period.</summary>
    public static T Plus<T>(T temporal, object amount) => amount switch
    {
        TimeSpan span => Plus(temporal, span.Ticks * 100, JavaChronoUnit.Nanos),
        JavaPeriod p => Plus(Plus(temporal, p.ToTotalMonths(), JavaChronoUnit.Months), p.Days, JavaChronoUnit.Days),
        _ => throw new ArgumentException("Unsupported amount: " + amount)
    };

    public static T Minus<T>(T temporal, object amount) => amount switch
    {
        TimeSpan span => Plus(temporal, -span.Ticks * 100, JavaChronoUnit.Nanos),
        JavaPeriod p => Plus(temporal, p.Negated()),
        _ => throw new ArgumentException("Unsupported amount: " + amount)
    };

    // whole months from one date to another, Java's: a month that is not complete does not count
    private static long Months(DateOnly from, DateOnly to)
    {
        long months = (to.Year - from.Year) * 12L + to.Month - from.Month;
        int days = to.Day - from.Day;
        if (months > 0 && days < 0) months--;
        else if (months < 0 && days > 0) months++;
        return months;
    }

    private static long Until(DateOnly from, DateOnly to, JavaChronoUnit unit) => unit switch
    {
        JavaChronoUnit.Days => to.DayNumber - from.DayNumber,
        JavaChronoUnit.Weeks => (to.DayNumber - from.DayNumber) / 7,
        _ when DateBased(unit) => Months(from, to) / MonthsOf(unit),
        _ => throw Unsupported(unit)
    };

    private static long Until(DateTime from, DateTime to, JavaChronoUnit unit)
    {
        if (TimeBased(unit))
        {
            long ticks = (to - from).Ticks;
            return unit == JavaChronoUnit.Nanos ? checked(ticks * 100) : ticks / Ticks(unit);
        }
        // the end's date, a day nearer when its time of day has not reached the start's, as Java's
        var end = DateOnly.FromDateTime(to);
        var start = DateOnly.FromDateTime(from);
        if (end > start && to.TimeOfDay < from.TimeOfDay) end = end.AddDays(-1);
        else if (end < start && to.TimeOfDay > from.TimeOfDay) end = end.AddDays(1);
        return Until(start, end, unit);
    }

    public static long Until<T>(T from, T to, JavaChronoUnit unit) => (object?)from switch
    {
        DateOnly d when DateBased(unit) => Until(d, (DateOnly)(object)to!, unit),
        TimeOnly t when TimeBased(unit) => Until(DateTime.MinValue + t.ToTimeSpan(),
            DateTime.MinValue + ((TimeOnly)(object)to!).ToTimeSpan(), unit),
        DateTime t => Until(t, (DateTime)(object)to!, unit),
        DateTimeOffset t => Until(t.DateTime, ((DateTimeOffset)(object)to!).ToOffset(t.Offset).DateTime, unit),
        _ => throw Unsupported(unit)
    };
}

/// <summary>java.time.Period: years, months and days, each kept as given; ToString is Java's, P1Y2M3D.</summary>
public readonly record struct JavaPeriod(int Years, int Months, int Days)
{
    public static readonly JavaPeriod Zero = new(0, 0, 0);

    public static JavaPeriod Of(int years, int months, int days) => new(years, months, days);

    public static JavaPeriod OfYears(int years) => new(years, 0, 0);

    public static JavaPeriod OfMonths(int months) => new(0, months, 0);

    public static JavaPeriod OfWeeks(int weeks) => new(0, 0, checked(weeks * 7));

    public static JavaPeriod OfDays(int days) => new(0, 0, days);

    public static JavaPeriod Between(DateOnly start, DateOnly end)
    {
        long totalMonths = (end.Year - start.Year) * 12L + end.Month - start.Month;
        int days = end.Day - start.Day;
        if (totalMonths > 0 && days < 0)
        {
            totalMonths--;
            days = end.DayNumber - start.AddMonths((int)totalMonths).DayNumber;
        }
        else if (totalMonths < 0 && days > 0)
        {
            totalMonths++;
            days -= DateTime.DaysInMonth(end.Year, end.Month);
        }
        return new((int)(totalMonths / 12), (int)(totalMonths % 12), days);
    }

    public int GetYears() => Years;

    public int GetMonths() => Months;

    public int GetDays() => Days;

    public bool IsZero() => this == Zero;

    public bool IsNegative() => Years < 0 || Months < 0 || Days < 0;

    public long ToTotalMonths() => Years * 12L + Months;

    // Java's take a TemporalAmount, a reference: here a Period that may be null, as Java's, which throws
    public JavaPeriod Plus(JavaPeriod? amount)
    {
        var p = amount ?? throw new NullReferenceException();
        return new(checked(Years + p.Years), checked(Months + p.Months), checked(Days + p.Days));
    }

    public JavaPeriod Minus(JavaPeriod? amount)
    {
        var p = amount ?? throw new NullReferenceException();
        return new(checked(Years - p.Years), checked(Months - p.Months), checked(Days - p.Days));
    }

    public JavaPeriod PlusYears(long years) => this with { Years = checked((int)(Years + years)) };

    public JavaPeriod PlusMonths(long months) => this with { Months = checked((int)(Months + months)) };

    public JavaPeriod PlusDays(long days) => this with { Days = checked((int)(Days + days)) };

    public JavaPeriod MultipliedBy(int scalar) =>
        new(checked(Years * scalar), checked(Months * scalar), checked(Days * scalar));

    public JavaPeriod Negated() => MultipliedBy(-1);

    public JavaPeriod Normalized()
    {
        long total = ToTotalMonths();
        return new(checked((int)(total / 12)), (int)(total % 12), Days);
    }

    public override string ToString()
    {
        if (IsZero()) return "P0D";
        var sb = new StringBuilder("P");
        if (Years != 0) sb.Append(Years).Append('Y');
        if (Months != 0) sb.Append(Months).Append('M');
        if (Days != 0) sb.Append(Days).Append('D');
        return sb.ToString();
    }
}

/// <summary>Stream.Builder: the elements added, in order; Build() is the stream of them, once.</summary>
public sealed class JavaStreamBuilder<T>
{
    private List<T>? items = new List<T>();

    public JavaStreamBuilder<T> Add(T t)
    {
        Accept(t);
        return this;
    }

    public void Accept(T t) => (items ?? throw new InvalidOperationException()).Add(t);

    public IEnumerable<T> Build()
    {
        var built = items ?? throw new InvalidOperationException();
        items = null;
        return built;
    }
}

public static class JavaFunctions
{
    /// <summary>RandomGenerator.ints(origin, bound): an endless sequence of draws.</summary>
    public static IEnumerable<int> Ints(this Random r, int origin, int bound)
    {
        while (true) yield return r.Next(origin, bound);
    }

    /// <summary>RandomGenerator.ints(size, origin, bound).</summary>
    public static IEnumerable<int> Ints(this Random r, long size, int origin, int bound) =>
        r.Ints(origin, bound).Take(checked((int) size));

    public static Action<T> AndThen<T>(this Action<T> first, Action<T> then) => x =>
    {
        first(x);
        then(x);
    };

    public static Func<T, V> AndThen<T, R, V>(this Func<T, R> first, Func<R, V> then) => x => then(first(x));

    public static Func<V, R> Compose<V, T, R>(this Func<T, R> second, Func<V, T> first) => x => second(first(x));

    // Predicate's and BiPredicate's combinators, short-circuiting as Java's
    public static Func<T, bool> And<T>(this Func<T, bool> first, Func<T, bool> other) => x => first(x) && other(x);

    public static Func<T, bool> Or<T>(this Func<T, bool> first, Func<T, bool> other) => x => first(x) || other(x);

    public static Func<T, bool> Negate<T>(this Func<T, bool> p) => x => !p(x);

    /// <summary>Predicate.not: the type argument given, as a method group does not infer it.</summary>
    public static Func<T, bool> Not<T>(Func<T, bool> p) => x => !p(x);

    public static Func<T, U, bool> And<T, U>(this Func<T, U, bool> first, Func<T, U, bool> other) =>
        (x, y) => first(x, y) && other(x, y);

    public static Func<T, U, bool> Or<T, U>(this Func<T, U, bool> first, Func<T, U, bool> other) =>
        (x, y) => first(x, y) || other(x, y);

    public static Func<T, U, bool> Negate<T, U>(this Func<T, U, bool> p) => (x, y) => !p(x, y);

    /// <summary>Stream.generate: an infinite sequence of the supplier's values, which a Take or First ends.</summary>
    public static IEnumerable<T> Generate<T>(Func<T> supplier)
    {
        while (true) yield return supplier();
    }

    /// <summary>Stream.peek: each element seen by the action as it passes.</summary>
    public static IEnumerable<T> Peek<T>(this IEnumerable<T> source, Action<T> action)
    {
        foreach (var x in source)
        {
            action(x);
            yield return x;
        }
    }
}

/// <summary>java.lang.Class's names that .NET's Type does not have.</summary>
public static class JavaClass
{
    /// <summary>getCanonicalName: a nested type's FullName has a '+' where Java's has a '.'.</summary>
    public static string? CanonicalName(Type t) => t.FullName?.Replace('+', '.');

    /// <summary>AccessibleObject.setAccessible: nothing, .NET's reflection reaches a member that is not public.</summary>
    public static void SetAccessible(MemberInfo member, bool flag)
    {
    }

    private const BindingFlags Declared = BindingFlags.DeclaredOnly | BindingFlags.Public | BindingFlags.NonPublic
                                          | BindingFlags.Instance | BindingFlags.Static;

    /// <summary>Class.getDeclaredMethod: the class's own, public or not; throws where Java does, GetMethod is null.</summary>
    public static MethodInfo DeclaredMethod(Type t, string name, params Type[] parameterTypes) =>
        t.GetMethod(name, Declared, parameterTypes) ?? throw new MissingMethodException(t.FullName, name);

    /// <summary>Class.getConstructor: the public constructor of those parameter types; throws where Java does.</summary>
    public static ConstructorInfo Constructor(Type t, params Type[] parameterTypes) =>
        t.GetConstructor(parameterTypes) ?? throw new MissingMethodException(t.FullName, ".ctor");

    /// <summary>Class.getDeclaredField: the class's own, public or not; throws where Java does.</summary>
    public static FieldInfo DeclaredField(Type t, string name) =>
        t.GetField(name, Declared) ?? throw new MissingFieldException(t.FullName, name);

    /// <summary>Class.isRecord: a C# record class, which has the compiler's clone method.</summary>
    public static bool IsRecord(Type t) => t.GetMethod("<Clone>$") != null;

    /// <summary>Enum.valueOf(Class, String): the constant of that name, in a C# enum, whose C# name is the Java name
    /// in Pascal case (the two match without underscores, case ignored), or in an enum C# declares as a class.
    /// Throws ArgumentException where Java throws IllegalArgumentException.</summary>
    public static object EnumValueOf(Type t, string name)
    {
        static string Key(string s) => s.Replace("_", "").ToLowerInvariant();
        t = Nullable.GetUnderlyingType(t) ?? t;
        if (t.IsEnum)
        {
            if (Enum.TryParse(t, name, false, out object? exact)) return exact!;
            foreach (string n in Enum.GetNames(t))
            {
                if (Key(n) == Key(name)) return Enum.Parse(t, n);
            }
        }
        else
        {
            // an enum C# declares as a class: its constants are static fields, each with the Java name as Name
            PropertyInfo? javaName = t.GetProperty("Name");
            foreach (FieldInfo f in t.GetFields(BindingFlags.Public | BindingFlags.Static))
            {
                if (f.FieldType != t) continue;
                object? constant = f.GetValue(null);
                if (constant != null && javaName?.GetValue(constant) is string n ? n == name : Key(f.Name) == Key(name))
                {
                    return constant!;
                }
            }
        }
        throw new ArgumentException("No enum constant " + t.FullName + "." + name);
    }

    /// <summary>Member.isSynthetic: one the compiler made.</summary>
    public static bool IsSynthetic(MemberInfo member) =>
        member.IsDefined(typeof(System.Runtime.CompilerServices.CompilerGeneratedAttribute), false);
}

public static class JavaArrays
{
    /// <summary>
    /// Arrays.sort: Java's natural order (ordinal for strings, JavaComparer) or the comparator's, stable as Java's
    /// sort of objects is, where Array.Sort is not; from (inclusive) to (exclusive) where given.
    /// </summary>
    public static void Sort<T>(T[] a, Comparison<T>? comparison = null) => Sort(a, 0, a.Length, comparison);

    public static void Sort<T>(T[] a, int from, int to, Comparison<T>? comparison = null)
    {
        if (from < 0 || to > a.Length) throw new IndexOutOfRangeException("Array index out of range: " + (from < 0 ? from : to));
        if (from > to) throw new ArgumentException("fromIndex(" + from + ") > toIndex(" + to + ")");
        var comparer = comparison == null ? JavaComparer<T>.Natural : Comparer<T>.Create(comparison);
        var sorted = new ArraySegment<T>(a, from, to - from).Order(comparer).ToArray();
        sorted.CopyTo(a, from);
    }

    /// <summary>
    /// Arrays.binarySearch: Java's natural order (ordinal for strings) or the comparator's; absent, -(insertion point) - 1,
    /// as Array.BinarySearch's complement is.
    /// </summary>
    public static int BinarySearch<T>(T[] a, T key, Comparison<T>? comparison = null) =>
        Array.BinarySearch(a, key, comparison == null ? JavaComparer<T>.Natural : Comparer<T>.Create(comparison));

    public static int BinarySearch<T>(T[] a, int from, int to, T key, Comparison<T>? comparison = null)
    {
        if (from < 0 || to > a.Length) throw new IndexOutOfRangeException("Array index out of range: " + (from < 0 ? from : to));
        if (from > to) throw new ArgumentException("fromIndex(" + from + ") > toIndex(" + to + ")");
        return Array.BinarySearch(a, from, to - from, key,
            comparison == null ? JavaComparer<T>.Natural : Comparer<T>.Create(comparison));
    }

    /// <summary>Arrays.deepEquals, Objects.deepEquals: arrays element by element, nested ones too.</summary>
    public static bool DeepEquals(object? a, object? b)
    {
        if (ReferenceEquals(a, b)) return true;
        if (a is Array x && b is Array y)
        {
            if (x.Length != y.Length) return false;
            for (var i = 0; i < x.Length; i++)
            {
                if (!DeepEquals(x.GetValue(i), y.GetValue(i))) return false;
            }
            return true;
        }
        return Equals(a, b);
    }

    /// <summary>Arrays.deepHashCode: 31 * h + the element's, nested arrays' deep ones.</summary>
    public static int DeepHashCode(object? a)
    {
        if (a is not Array array) return a?.GetHashCode() ?? 0;
        var h = 1;
        foreach (var e in array) h = unchecked(31 * h + DeepHashCode(e));
        return h;
    }

    public static T[] CopyOf<T>(T[] a, int length)
    {
        var copy = new T[length];
        Array.Copy(a, copy, Math.Min(length, a.Length));
        return copy;
    }

    public static bool Equals<T>(T[]? a, T[]? b) =>
        ReferenceEquals(a, b) || a != null && b != null && a.Length == b.Length
        && a.Zip(b).All(p => object.Equals(p.First, p.Second));

    public static int HashCode<T>(T[]? a)
    {
        if (a == null) return 0;
        var h = 1;
        foreach (var x in a) h = 31 * h + (x?.GetHashCode() ?? 0);
        return h;
    }

    public static string ToString<T>(T[]? a) =>
        a == null ? "null" : "[" + string.Join(", ", a.Select(x => JavaString.ValueOf(x))) + "]";

    /// <summary>Arrays.deepToString: nested arrays as their elements, "[[0, 0], [0, 5]]".</summary>
    public static string DeepToString(Array? a)
    {
        if (a == null) return "null";
        var parts = new List<string>();
        foreach (var x in a) parts.Add(x is Array nested && x is not char[] ? DeepToString(nested) : JavaString.ValueOf(x));
        return "[" + string.Join(", ", parts) + "]";
    }

    /// <summary>new T[a][b]: Java creates every row, as C#'s jagged array creation does not.</summary>
    public static T[][] Jagged<T>(int a, int b)
    {
        var rows = new T[a][];
        for (var i = 0; i < a; i++) rows[i] = new T[b];
        return rows;
    }

    public static T[][][] Jagged<T>(int a, int b, int c)
    {
        var rows = new T[a][][];
        for (var i = 0; i < a; i++) rows[i] = Jagged<T>(b, c);
        return rows;
    }

    public static T[][][][] Jagged<T>(int a, int b, int c, int d)
    {
        var rows = new T[a][][][];
        for (var i = 0; i < a; i++) rows[i] = Jagged<T>(b, c, d);
        return rows;
    }
}

public static class JavaSystem
{
    public static string? GetProperty(string key, string? def = null) => key switch
    {
        "line.separator" => Environment.NewLine,
        "file.separator" => Path.DirectorySeparatorChar.ToString(),
        "path.separator" => Path.PathSeparator.ToString(),
        "user.dir" => Environment.CurrentDirectory,
        "user.home" => Environment.GetFolderPath(Environment.SpecialFolder.UserProfile),
        "java.io.tmpdir" => Path.GetTempPath(),
        "os.name" => OsName(),
        _ => def
    };

    /// <summary>Java's os.name: Mac OS X, Linux, Windows 11; .NET's description says Darwin 24.0.0 or macOS 15.</summary>
    private static string OsName() =>
        OperatingSystem.IsMacOS() ? "Mac OS X"
        : OperatingSystem.IsLinux() ? "Linux"
        : OperatingSystem.IsWindows() ? "Windows " + (Environment.OSVersion.Version.Build >= 22000 ? "11"
            : Environment.OSVersion.Version.Major.ToString(CultureInfo.InvariantCulture))
        : OperatingSystem.IsFreeBSD() ? "FreeBSD"
        : System.Runtime.InteropServices.RuntimeInformation.OSDescription;
}

/// <summary>Java's byte[] as the BCL's byte[] and back: the same array, reinterpreted.</summary>
internal static class JavaBytes
{
    internal static byte[] AsUnsigned(this JavaByte[] bytes) => (byte[])(object)bytes;

    internal static JavaByte[] AsSigned(this byte[] bytes) => (JavaByte[])(object)bytes;
}

/// <summary>java.io.ByteArrayInputStream: a MemoryStream over a Java byte[].</summary>
public class ByteArrayInputStream : MemoryStream
{
    public ByteArrayInputStream(JavaByte[] bytes) : base(bytes.AsUnsigned(), false)
    {
    }

    public ByteArrayInputStream(JavaByte[] bytes, int offset, int length) : base(bytes.AsUnsigned(), offset, length, false)
    {
    }

    /// <summary>Closing a ByteArrayInputStream has no effect, as in Java: it reads on.</summary>
    protected override void Dispose(bool disposing) { }
}

/// <summary>
/// java.io.ByteArrayOutputStream, as Java's: the protected <c>buf</c> and <c>count</c> a subclass reads and replaces,
/// writes it may override (iText kernel's MemoryLimitsAwareOutputStream), and a Stream for .NET's writers.
/// </summary>
public class ByteArrayOutputStream : Stream
{
    protected JavaByte[] buf;
    protected int count;

    public ByteArrayOutputStream() : this(32)
    {
    }

    public ByteArrayOutputStream(int size)
    {
        if (size < 0) throw new ArgumentException("Negative initial size: " + size);
        buf = new JavaByte[size];
    }

    private void EnsureCapacity(int minCapacity)
    {
        if (minCapacity - buf.Length <= 0) return;
        int capacity = buf.Length << 1;
        if (capacity - minCapacity < 0) capacity = minCapacity;
        if (capacity < 0) throw new OutOfMemoryException();
        Array.Resize(ref buf, capacity);
    }

    public virtual void Write(int b)
    {
        EnsureCapacity(count + 1);
        buf[count] = unchecked((JavaByte) b);
        count += 1;
    }

#if MADDI_UNSIGNED_BYTES
    public override void Write(byte[] b, int offset, int length)
#else
    public virtual void Write(sbyte[] b, int offset, int length)
#endif
    {
        if (offset < 0 || length < 0 || offset > b.Length - length) throw new ArgumentOutOfRangeException();
        EnsureCapacity(count + length);
        Array.Copy(b, offset, buf, count, length);
        count += length;
    }

#if !MADDI_UNSIGNED_BYTES
    // .NET's writers write through the subclass's Java write
    public override void Write(byte[] b, int offset, int length) => Write(b.AsSigned(), offset, length);
#endif

    public override void WriteByte(byte value) => Write((int) value);

    public void WriteBytes(JavaByte[] b) => Write(b, 0, b.Length);

    public void WriteTo(Stream output) => output.Write(buf.AsUnsigned(), 0, count);

    /// <summary>ByteArrayOutputStream.reset: empty again, the buffer kept.</summary>
    public virtual void Reset() => count = 0;

    public JavaByte[] ToByteArray() => buf.AsSpan(0, count).ToArray();

    /// <summary>MemoryStream's ToArray, the bytes as .NET's.</summary>
    public byte[] ToArray() => buf.AsUnsigned().AsSpan(0, count).ToArray();

    public int Size() => count;

    /// <summary>toString: the bytes in the default charset, UTF-8 as Java's is since 18; or in the one named or given.</summary>
    public override string ToString() => Encoding.UTF8.GetString(buf.AsUnsigned(), 0, count);

    public string ToString(string charsetName) => JavaCharsets.ForName(charsetName).GetString(buf.AsUnsigned(), 0, count);

    public string ToString(Encoding charset) => charset.GetString(buf.AsUnsigned(), 0, count);

    public override bool CanRead => false;

    // seekable at its end, as a MemoryStream written to is: .NET's writers see where it is (no preamble past the start)
    public override bool CanSeek => true;

    public override bool CanWrite => true;

    public override long Length => count;

    public override long Position
    {
        get => count;
        set
        {
            if (value != count) throw new NotSupportedException();
        }
    }

    public override void Flush()
    {
    }

    public override int Read(byte[] buffer, int offset, int length) => throw new NotSupportedException();

    public override long Seek(long offset, SeekOrigin origin)
    {
        long target = origin == SeekOrigin.Begin ? offset : count + offset;
        if (target != count) throw new NotSupportedException();
        return count;
    }

    /// <summary>Shorter keeps the first bytes, as reset does all of them; longer adds zeros.</summary>
    public override void SetLength(long value)
    {
        if (value < 0 || value > int.MaxValue) throw new ArgumentOutOfRangeException(nameof(value));
        EnsureCapacity((int) value);
        if (value > count) Array.Clear(buf, count, (int) value - count);
        count = (int) value;
    }

    /// <summary>Closing a ByteArrayOutputStream has no effect, as in Java: its bytes stay, and it writes on.</summary>
    protected override void Dispose(bool disposing) { }
}

/// <summary>java.io.DataInput: big-endian reads of Java's primitive types and its modified UTF-8.</summary>
public interface IJavaDataInput
{
    void ReadFully(JavaByte[] b);

    void ReadFully(JavaByte[] b, int off, int len);

    int SkipBytes(int n);

    bool ReadBoolean();

    JavaByte ReadByte();

    int ReadUnsignedByte();

    short ReadShort();

    int ReadUnsignedShort();

    char ReadChar();

    int ReadInt();

    long ReadLong();

    float ReadFloat();

    double ReadDouble();

    string? ReadLine();

    string ReadUTF();
}

/// <summary>java.io.DataInputStream: big-endian reads, Java's modified UTF-8.</summary>
public class DataInputStream :
#if MADDI_UNSIGNED_BYTES
    IJavaDataInput, IDisposable
#else
    JavaFilterInputStream, IJavaDataInput
#endif
{
    private readonly Stream input;

#if MADDI_UNSIGNED_BYTES
    public DataInputStream(Stream input)
    {
        this.input = input;
    }

    public int Read() => input.ReadByte();

    public int Read(JavaByte[] b) => Read(b, 0, b.Length);

    public int Read(JavaByte[] b, int offset, int length)
    {
        var n = input.Read(b.AsUnsigned(), offset, length);
        return n == 0 && length > 0 ? -1 : n;
    }

    public long Skip(long n) => SkipBytes((int)n);

    public int Available() => input.CanSeek ? (int)(input.Length - input.Position) : 0;
#else
    public DataInputStream(Stream input) : base(input)
    {
        this.input = input;
    }
#endif

    public void ReadFully(JavaByte[] b) => ReadFully(b, 0, b.Length);

    public void ReadFully(JavaByte[] b, int offset, int length) => input.ReadExactly(b.AsUnsigned(), offset, length);

    public int SkipBytes(int n)
    {
        var skipped = 0;
        while (skipped < n && input.ReadByte() >= 0) skipped++;
        return skipped;
    }

    public bool ReadBoolean() => ReadUnsignedByte() != 0;

#if !MADDI_UNSIGNED_BYTES
    // Java's readByte, not the Stream's, which gives -1 at the end
    new
#endif
    public JavaByte ReadByte() => unchecked((JavaByte)ReadUnsignedByte());

    public int ReadUnsignedByte()
    {
        var b = input.ReadByte();
        if (b < 0) throw new EndOfStreamException();
        return b;
    }

    public short ReadShort() => (short)ReadUnsignedShort();

    public int ReadUnsignedShort() => (ReadUnsignedByte() << 8) | ReadUnsignedByte();

    public char ReadChar() => (char)ReadUnsignedShort();

    public int ReadInt() => (ReadUnsignedByte() << 24) | (ReadUnsignedByte() << 16) | (ReadUnsignedByte() << 8)
                            | ReadUnsignedByte();

    public long ReadLong() => ((long)ReadInt() << 32) | (uint)ReadInt();

    public float ReadFloat() => BitConverter.Int32BitsToSingle(ReadInt());

    public double ReadDouble() => BitConverter.Int64BitsToDouble(ReadLong());

    public string ReadUTF() => ReadUTF(this);

    /// <summary>DataInputStream.readUTF(in): a length, then that many bytes of Java's modified UTF-8, from any DataInput.</summary>
    public static string ReadUTF(IJavaDataInput @in)
    {
        var length = @in.ReadUnsignedShort();
        var raw = new JavaByte[length];
        @in.ReadFully(raw, 0, length);
        var bytes = (byte[]) (object) raw;
        var sb = new StringBuilder(length);
        for (var i = 0; i < length;)
        {
            int a = bytes[i++];
            if (a < 0x80) sb.Append((char)a);
            else if ((a & 0xE0) == 0xC0) sb.Append((char)(((a & 0x1F) << 6) | (bytes[i++] & 0x3F)));
            else sb.Append((char)(((a & 0x0F) << 12) | ((bytes[i++] & 0x3F) << 6) | (bytes[i++] & 0x3F)));
        }
        return sb.ToString();
    }

    /// <summary>
    /// DataInput.readLine: bytes as Latin-1 characters up to a line end, \n, \r or \r\n; null at the end. A stream that
    /// cannot seek has no byte to look at after a \r: a \n there ends an empty next line.
    /// </summary>
    public string? ReadLine()
    {
        var sb = new StringBuilder();
        int c = input.ReadByte();
        if (c == -1) return null;
        while (c != -1 && c != '\n')
        {
            if (c == '\r')
            {
                if (input.CanSeek)
                {
                    if (input.ReadByte() is var next && next != '\n' && next != -1) input.Seek(-1, SeekOrigin.Current);
                }
                break;
            }
            sb.Append((char) c);
            c = input.ReadByte();
        }
        return sb.ToString();
    }

#if MADDI_UNSIGNED_BYTES
    public virtual void Close() => input.Dispose();

    public void Dispose()
    {
        Close();
        GC.SuppressFinalize(this);
    }
#endif
}

#if !MADDI_UNSIGNED_BYTES
/// <summary>
/// java.io.InputStream's subclasses' base: Java's read(), its array reads, skip, available, mark and reset, virtual as
/// Java's, its default implementations Java's; and a Stream on them, whose Read gives 0 at the end, where Java's -1.
/// </summary>
public abstract class JavaInputStream : Stream
{
    public abstract int Read();

    public virtual int Read(JavaByte[] b) => Read(b, 0, b.Length);

    public virtual int Read(JavaByte[] b, int off, int len)
    {
        if (off < 0 || len < 0 || len > b.Length - off) throw new ArgumentOutOfRangeException(nameof(off));
        if (len == 0) return 0;
        int c = Read();
        if (c == -1) return -1;
        b[off] = unchecked((JavaByte) c);
        int i = 1;
        try
        {
            for (; i < len; i++)
            {
                c = Read();
                if (c == -1) break;
                b[off + i] = unchecked((JavaByte) c);
            }
        }
        catch (IOException)
        {
            // what was read before the failure counts, as in Java
        }
        return i;
    }

    public virtual long Skip(long n)
    {
        long remaining = n;
        if (n <= 0) return 0;
        var buffer = new JavaByte[(int) Math.Min(2048, remaining)];
        while (remaining > 0)
        {
            int nr = Read(buffer, 0, (int) Math.Min(buffer.Length, remaining));
            if (nr < 0) break;
            remaining -= nr;
        }
        return n - remaining;
    }

    public virtual int Available() => 0;

    public virtual bool MarkSupported() => false;

    public virtual void Mark(int readLimit) { }

    public virtual void Reset() => throw new IOException("mark/reset not supported");

    public override bool CanRead => true;

    public override bool CanSeek => false;

    public override bool CanWrite => false;

    public override long Length => throw new NotSupportedException();

    public override long Position
    {
        get => throw new NotSupportedException();
        set => throw new NotSupportedException();
    }

    public override void Flush() { }

    public override long Seek(long offset, SeekOrigin origin) => throw new NotSupportedException();

    public override void SetLength(long value) => throw new NotSupportedException();

    public override void Write(byte[] buffer, int offset, int count) => throw new NotSupportedException();

    public override int Read(byte[] buffer, int offset, int count)
    {
        int n = Read(buffer.AsSigned(), offset, count);
        return n < 0 ? 0 : n;
    }

    public override int ReadByte() => Read();
}

/// <summary>java.io.FilterInputStream: Java's reads, skip, available, mark and reset of the stream in @in.</summary>
public class JavaFilterInputStream : JavaInputStream
{
    protected volatile Stream @in;

    protected JavaFilterInputStream(Stream @in) => this.@in = @in;

    public override int Read() => @in.ReadByte();

    public override int Read(JavaByte[] b, int off, int len) => JavaStreams.Read(@in, b, off, len);

    public override long Skip(long n) => JavaStreams.Skip(@in, n);

    public override int Available() => JavaStreams.Available(@in);

    public override bool MarkSupported() => JavaStreams.MarkSupported(@in);

    public override void Mark(int readLimit) => JavaStreams.Mark(@in, readLimit);

    public override void Reset() => JavaStreams.Reset(@in);

    public override void Close()
    {
        @in.Dispose();
        base.Close();
    }
}

/// <summary>
/// java.io.BufferedInputStream's subclasses' base, Java's algorithm: buf holds count bytes, pos the next; a mark at
/// markpos keeps the bytes after it, the buffer growing up to marklimit; fields protected as Java's are.
/// </summary>
public class JavaBufferedInputStream : JavaFilterInputStream
{
    protected volatile JavaByte[] buf;
    protected int count;
    protected int pos;
    protected int markpos = -1;
    protected int marklimit;

    public JavaBufferedInputStream(Stream @in) : this(@in, 8192) { }

    public JavaBufferedInputStream(Stream @in, int size) : base(@in)
    {
        if (size <= 0) throw new ArgumentException("Buffer size <= 0");
        buf = new JavaByte[size];
    }

    private void Fill()
    {
        if (markpos == -1) pos = 0;
        else if (pos >= buf.Length)
        {
            if (markpos > 0)
            {
                int sz = pos - markpos;
                System.Array.Copy(buf, markpos, buf, 0, sz);
                pos = sz;
                markpos = 0;
            }
            else if (buf.Length >= marklimit)
            {
                markpos = -1;
                pos = 0;
            }
            else
            {
                int nsz = (int) Math.Min((long) pos * 2, marklimit);
                var nbuf = new JavaByte[nsz];
                System.Array.Copy(buf, 0, nbuf, 0, pos);
                buf = nbuf;
            }
        }
        count = pos;
        int n = JavaStreams.Read(@in, buf, pos, buf.Length - pos);
        if (n > 0) count = n + pos;
    }

    public override int Read()
    {
        if (pos >= count)
        {
            Fill();
            if (pos >= count) return -1;
        }
        return buf[pos++] & 0xFF;
    }

    private int Read1(JavaByte[] b, int off, int len)
    {
        int avail = count - pos;
        if (avail <= 0)
        {
            if (len >= buf.Length && markpos == -1) return JavaStreams.Read(@in, b, off, len);
            Fill();
            avail = count - pos;
            if (avail <= 0) return -1;
        }
        int cnt = Math.Min(avail, len);
        System.Array.Copy(buf, pos, b, off, cnt);
        pos += cnt;
        return cnt;
    }

    public override int Read(JavaByte[] b, int off, int len)
    {
        if (off < 0 || len < 0 || len > b.Length - off) throw new ArgumentOutOfRangeException(nameof(off));
        if (len == 0) return 0;
        int n = 0;
        while (true)
        {
            int nread = Read1(b, off + n, len - n);
            if (nread <= 0) return n == 0 ? nread : n;
            n += nread;
            if (n >= len) return n;
            // more only when the stream has it at hand, as Java's
            if (JavaStreams.Available(@in) <= 0) return n;
        }
    }

    public override long Skip(long n)
    {
        if (n <= 0) return 0;
        long avail = count - pos;
        if (avail <= 0)
        {
            if (markpos == -1) return JavaStreams.Skip(@in, n);
            Fill();
            avail = count - pos;
            if (avail <= 0) return 0;
        }
        long skipped = Math.Min(avail, n);
        pos += (int) skipped;
        return skipped;
    }

    public override int Available()
    {
        int n = count - pos;
        int avail = JavaStreams.Available(@in);
        return n > int.MaxValue - avail ? int.MaxValue : n + avail;
    }

    public override bool MarkSupported() => true;

    public override void Mark(int readLimit)
    {
        marklimit = readLimit;
        markpos = pos;
    }

    public override void Reset()
    {
        if (markpos < 0) throw new IOException("Resetting to invalid mark");
        pos = markpos;
    }
}

/// <summary>
/// java.util.zip.Deflater on .NET's zlib streams: zlib's format, or raw deflate with nowrap; Java's levels -1 and 0 to
/// 9 (ZLibCompressionOptions). Input is compressed as it is given, so it is never needed again (needsInput is true);
/// deflate gives what is compressed so far, finish the rest and the trailer. The bytes are zlib's as .NET builds it,
/// which may differ from Java's, and decompress the same. Strategies other than the default are not offered.
/// </summary>
public class JavaDeflater
{
    public const int DEFLATED = 8, NO_COMPRESSION = 0, BEST_SPEED = 1, BEST_COMPRESSION = 9, DEFAULT_COMPRESSION = -1,
        FILTERED = 1, HUFFMAN_ONLY = 2, DEFAULT_STRATEGY = 0, NO_FLUSH = 0, SYNC_FLUSH = 2, FULL_FLUSH = 3;

    private int level;
    private readonly bool nowrap;
    private MemoryStream sink = new();
    private Stream? compressor;
    private int read;
    private bool finishing;
    private bool ended;
    private long totalIn;
    private long totalOut;

    public JavaDeflater() : this(DEFAULT_COMPRESSION, false) { }

    public JavaDeflater(int level) : this(level, false) { }

    public JavaDeflater(int level, bool nowrap)
    {
        if ((level < 0 || level > 9) && level != DEFAULT_COMPRESSION) throw new ArgumentException("invalid compression level");
        this.level = level;
        this.nowrap = nowrap;
    }

    private Stream Compressor()
    {
        if (ended) throw new NullReferenceException("Deflater has been closed");
        if (compressor != null) return compressor;
        var options = new ZLibCompressionOptions { CompressionLevel = level, CompressionStrategy = ZLibCompressionStrategy.Default };
        compressor = nowrap ? new DeflateStream(sink, options, true) : new ZLibStream(sink, options, true);
        return compressor;
    }

    public void SetLevel(int value)
    {
        if ((value < 0 || value > 9) && value != DEFAULT_COMPRESSION) throw new ArgumentException("invalid compression level");
        // a level takes effect for what is not yet compressed: here, before the first input only
        if (compressor == null) level = value;
    }

    public void SetStrategy(int strategy) { }

    public void SetInput(JavaByte[] input) => SetInput(input, 0, input.Length);

    public void SetInput(JavaByte[] input, int off, int len)
    {
        if (finishing) throw new InvalidOperationException("finished");
        Compressor().Write((byte[]) (object) input, off, len);
        totalIn += len;
    }

    public bool NeedsInput() => true;

    public void Finish()
    {
        if (finishing) return;
        Compressor().Dispose();
        finishing = true;
    }

    public bool Finished() => finishing && read >= sink.Length;

    public int Deflate(JavaByte[] b) => Deflate(b, 0, b.Length, NO_FLUSH);

    public int Deflate(JavaByte[] b, int off, int len) => Deflate(b, off, len, NO_FLUSH);

    /// <summary>deflate: what is compressed so far; SYNC_FLUSH and FULL_FLUSH flush the compressor first.</summary>
    public int Deflate(JavaByte[] b, int off, int len, int flush)
    {
        if (flush != NO_FLUSH && !finishing) Compressor().Flush();
        int n = (int) Math.Min(len, sink.Length - read);
        Array.Copy((JavaByte[]) (object) sink.GetBuffer(), read, b, off, n);
        read += n;
        totalOut += n;
        if (read == sink.Length && !finishing)
        {
            sink.SetLength(0);
            read = 0;
        }
        return n;
    }

    public long GetBytesRead() => totalIn;

    public long GetBytesWritten() => totalOut;

    public int GetTotalIn() => (int) totalIn;

    public int GetTotalOut() => (int) totalOut;

    public void Reset()
    {
        compressor?.Dispose();
        compressor = null;
        sink = new MemoryStream();
        read = 0;
        finishing = false;
        totalIn = totalOut = 0;
    }

    public void End()
    {
        compressor?.Dispose();
        compressor = null;
        ended = true;
    }
}

/// <summary>java.util.zip.DataFormatException: input an Inflater cannot decompress.</summary>
public class JavaDataFormatException : Exception
{
    public JavaDataFormatException() { }

    public JavaDataFormatException(string? message) : base(message) { }
}

/// <summary>
/// java.util.Inflater on .NET's zlib streams (nowrap: raw deflate): the input given so far is decompressed when output
/// is first asked for, and handed out in the pieces inflate asks; more input after that starts over with all of it.
/// Data that is not compressed throws JavaDataFormatException, as Java's.
/// </summary>
public class JavaInflater
{
    private readonly bool nowrap;
    private MemoryStream input = new();
    private byte[]? output;
    private int read;
    private bool ended;
    private long totalIn;
    private long totalOut;

    public JavaInflater() : this(false) { }

    public JavaInflater(bool nowrap) => this.nowrap = nowrap;

    public void SetInput(JavaByte[] b) => SetInput(b, 0, b.Length);

    public void SetInput(JavaByte[] b, int off, int len)
    {
        if (ended) throw new NullReferenceException("Inflater has been closed");
        input.Write((byte[]) (object) b, off, len);
        totalIn += len;
        output = null;
    }

    private byte[] Output()
    {
        if (output != null) return output;
        var all = new MemoryStream();
        try
        {
            using Stream z = nowrap
                ? new DeflateStream(new MemoryStream(input.ToArray()), CompressionMode.Decompress)
                : new ZLibStream(new MemoryStream(input.ToArray()), CompressionMode.Decompress);
            z.CopyTo(all);
        }
        catch (InvalidDataException e)
        {
            throw new JavaDataFormatException(e.Message);
        }
        output = all.ToArray();
        return output;
    }

    public int Inflate(JavaByte[] b) => Inflate(b, 0, b.Length);

    public int Inflate(JavaByte[] b, int off, int len)
    {
        if (ended) throw new NullReferenceException("Inflater has been closed");
        byte[] o = Output();
        int n = Math.Min(len, o.Length - read);
        Array.Copy(o, read, (byte[]) (object) b, off, n);
        read += n;
        totalOut += n;
        return n;
    }

    public bool NeedsInput() => input.Length == 0 || output != null && read >= output.Length;

    public bool Finished() => output != null && read >= output.Length;

    public int GetRemaining() => 0;

    public long GetBytesRead() => totalIn;

    public long GetBytesWritten() => totalOut;

    public int GetTotalIn() => (int) totalIn;

    public int GetTotalOut() => (int) totalOut;

    public void Reset()
    {
        input = new MemoryStream();
        output = null;
        read = 0;
        totalIn = 0;
        totalOut = 0;
    }

    public void End() => ended = true;
}

/// <summary>
/// java.util.zip.DeflaterOutputStream: compresses what is written with def, its buffer buf, into the stream in @out;
/// finish writes the rest and the trailer, close finishes, ends a Deflater it made itself, and closes @out.
/// </summary>
public class JavaDeflaterOutputStream : JavaFilterOutputStream
{
    protected JavaDeflater def;
    protected JavaByte[] buf;
    private readonly bool usesDefaultDeflater;
    private readonly bool syncFlush;
    private bool closed;

    public JavaDeflaterOutputStream(Stream @out) : this(@out, new JavaDeflater(), 512, false, true) { }

    public JavaDeflaterOutputStream(Stream @out, bool syncFlush) : this(@out, new JavaDeflater(), 512, syncFlush, true) { }

    public JavaDeflaterOutputStream(Stream @out, JavaDeflater def) : this(@out, def, 512, false, false) { }

    public JavaDeflaterOutputStream(Stream @out, JavaDeflater def, bool syncFlush) : this(@out, def, 512, syncFlush, false) { }

    public JavaDeflaterOutputStream(Stream @out, JavaDeflater def, int size) : this(@out, def, size, false, false) { }

    public JavaDeflaterOutputStream(Stream @out, JavaDeflater def, int size, bool syncFlush)
        : this(@out, def, size, syncFlush, false) { }

    private JavaDeflaterOutputStream(Stream @out, JavaDeflater def, int size, bool syncFlush, bool usesDefault) : base(@out)
    {
        if (size <= 0) throw new ArgumentException("buffer size <= 0");
        this.def = def;
        buf = new JavaByte[size];
        this.syncFlush = syncFlush;
        usesDefaultDeflater = usesDefault;
    }

    public override void Write(int b) => Write(new[] { unchecked((JavaByte) b) }, 0, 1);

    public override void Write(JavaByte[] b, int off, int len)
    {
        if (off < 0 || len < 0 || len > b.Length - off) throw new ArgumentOutOfRangeException(nameof(off));
        if (len == 0) return;
        def.SetInput(b, off, len);
        Deflate();
    }

    public virtual void Finish()
    {
        def.Finish();
        while (!def.Finished()) Deflate();
    }

    protected virtual void Deflate()
    {
        int len;
        while ((len = def.Deflate(buf, 0, buf.Length)) > 0) @out.Write((byte[]) (object) buf, 0, len);
    }

    public override void Flush()
    {
        if (syncFlush)
        {
            int len;
            while ((len = def.Deflate(buf, 0, buf.Length, JavaDeflater.SYNC_FLUSH)) > 0) @out.Write((byte[]) (object) buf, 0, len);
        }
        @out.Flush();
    }

    public override void Close()
    {
        if (closed) return;
        closed = true;
        try
        {
            Finish();
        }
        finally
        {
            if (usesDefaultDeflater) def.End();
            @out.Dispose();
            base.Close();
        }
    }
}

/// <summary>
/// java.io.OutputStream's subclasses' base: Java's write(int), its array writes and flush, virtual as Java's, the
/// array writes byte by byte as Java's are; and a Stream on them. Its WriteByte passes the byte, 0 to 255, where a
/// Java caller's write(int) passes the int whose low 8 bits are written.
/// </summary>
public abstract class JavaOutputStream : Stream
{
    public abstract void Write(int b);

    public virtual void Write(JavaByte[] b) => Write(b, 0, b.Length);

    public virtual void Write(JavaByte[] b, int off, int len)
    {
        if (off < 0 || len < 0 || len > b.Length - off) throw new ArgumentOutOfRangeException(nameof(off));
        for (int i = 0; i < len; i++) Write((int) b[off + i]);
    }

    public override void Flush() { }

    public override bool CanRead => false;

    public override bool CanSeek => false;

    public override bool CanWrite => true;

    public override long Length => throw new NotSupportedException();

    public override long Position
    {
        get => throw new NotSupportedException();
        set => throw new NotSupportedException();
    }

    public override long Seek(long offset, SeekOrigin origin) => throw new NotSupportedException();

    public override void SetLength(long value) => throw new NotSupportedException();

    public override int Read(byte[] buffer, int offset, int count) => throw new NotSupportedException();

    public override void Write(byte[] buffer, int offset, int count) => Write(buffer.AsSigned(), offset, count);

    public override void WriteByte(byte value) => Write((int) value);
}

/// <summary>
/// java.io.FilterOutputStream: writes to the stream in @out, byte by byte through write(int) as Java's does; close
/// flushes, then closes @out, once.
/// </summary>
public class JavaFilterOutputStream : JavaOutputStream
{
    protected Stream @out;
    private bool closed;

    public JavaFilterOutputStream(Stream @out) => this.@out = @out;

    public override void Write(int b) => @out.WriteByte(unchecked((byte) b));

    public override void Flush() => @out.Flush();

    public override void Close()
    {
        if (closed) return;
        closed = true;
        try
        {
            Flush();
        }
        finally
        {
            @out.Dispose();
            base.Close();
        }
    }
}
#endif

/// <summary>
/// java.nio.Buffer: a position, a limit and a capacity, and a mark to go back to; Java's under- and overflows are
/// InvalidOperationException here, a write to a read-only buffer NotSupportedException (UnsupportedOperationException).
/// </summary>
public abstract class JavaBuffer
{
    private int position;
    private int limit;
    private int mark = -1;
    private readonly int capacity;

    protected JavaBuffer(int capacity, int position, int limit)
    {
        this.capacity = capacity;
        this.position = position;
        this.limit = limit;
    }

    public int Capacity() => capacity;

    public int Position() => position;

    public JavaBuffer Position(int newPosition)
    {
        if (newPosition > limit || newPosition < 0) throw new ArgumentException("newPosition > limit: (" + newPosition + " > " + limit + ")");
        if (mark > newPosition) mark = -1;
        position = newPosition;
        return this;
    }

    public int Limit() => limit;

    public JavaBuffer Limit(int newLimit)
    {
        if (newLimit > capacity || newLimit < 0) throw new ArgumentException("newLimit > capacity: (" + newLimit + " > " + capacity + ")");
        limit = newLimit;
        if (position > newLimit) position = newLimit;
        if (mark > newLimit) mark = -1;
        return this;
    }

    public JavaBuffer Mark()
    {
        mark = position;
        return this;
    }

    public JavaBuffer Reset()
    {
        if (mark < 0) throw new InvalidOperationException("InvalidMarkException");
        position = mark;
        return this;
    }

    public JavaBuffer Clear()
    {
        position = 0;
        limit = capacity;
        mark = -1;
        return this;
    }

    public JavaBuffer Flip()
    {
        limit = position;
        position = 0;
        mark = -1;
        return this;
    }

    public JavaBuffer Rewind()
    {
        position = 0;
        mark = -1;
        return this;
    }

    public int Remaining() => Math.Max(limit - position, 0);

    public bool HasRemaining() => position < limit;

    public abstract bool IsReadOnly();

    public abstract bool IsDirect();

    /// <summary>The position, moved on by n, before the move: under the limit, or an underflow (overflow, writing).</summary>
    protected int Next(int n, bool writing)
    {
        if (limit - position < n) throw new InvalidOperationException(writing ? "BufferOverflowException" : "BufferUnderflowException");
        int p = position;
        position += n;
        return p;
    }

    protected int Check(int index, int n)
    {
        if (index < 0 || n > limit - index) throw new IndexOutOfRangeException("Index " + index + " out of bounds for length " + limit);
        return index;
    }
}

/// <summary>
/// java.nio.CharBuffer on an array of chars: allocate, wrap, put, get, the buffer's flip and clear; its toString is the
/// remaining chars. CharBuffer.wrap of a CharSequence is a string (the mapping's), which converts to one.
/// </summary>
public sealed class JavaCharBuffer : JavaBuffer
{
    private readonly char[] hb;

    private JavaCharBuffer(char[] hb, int position, int limit) : base(hb.Length, position, limit) => this.hb = hb;

    public static JavaCharBuffer Allocate(int capacity)
    {
        if (capacity < 0) throw new ArgumentException("capacity < 0: (" + capacity + " < 0)");
        return new JavaCharBuffer(new char[capacity], 0, capacity);
    }

    public static JavaCharBuffer Wrap(char[] array) => new(array, 0, array.Length);

    public static JavaCharBuffer Wrap(string text) => Wrap(text.ToCharArray());

    public static implicit operator JavaCharBuffer(string text) => Wrap(text);

    public JavaCharBuffer Put(char c)
    {
        hb[Next(1, true)] = c;
        return this;
    }

    public JavaCharBuffer Put(char[] src) => Put(src, 0, src.Length);

    public JavaCharBuffer Put(char[] src, int offset, int length)
    {
        System.Array.Copy(src, offset, hb, Next(length, true), length);
        return this;
    }

    public JavaCharBuffer Put(string src)
    {
        src.CopyTo(0, hb, Next(src.Length, true), src.Length);
        return this;
    }

    public char Get() => hb[Next(1, false)];

    public char Get(int index) => hb[Check(index, 1)];

    public int Length() => Remaining();

    /// <summary>CharBuffer.charAt: relative to the position, as a CharSequence's.</summary>
    public char CharAt(int index) => hb[Check(Position() + index, 1)];

    public char[] Array() => hb;

    public override bool IsReadOnly() => false;

    public override bool IsDirect() => false;

    public override string ToString() => new string(hb, Position(), Remaining());
}

/// <summary>
/// java.nio.ByteBuffer on an array of Java's bytes, which wrap shares and array gives; big-endian, Java's default
/// order (order() itself is not offered). A duplicate, a slice and a read-only view share the bytes.
/// </summary>
public sealed class JavaByteBuffer : JavaBuffer
{
    private readonly JavaByte[] hb;
    private readonly int offset;
    private readonly bool readOnly;
    private readonly bool direct;

    private JavaByteBuffer(JavaByte[] hb, int offset, int capacity, int position, int limit, bool readOnly, bool direct)
        : base(capacity, position, limit)
    {
        this.hb = hb;
        this.offset = offset;
        this.readOnly = readOnly;
        this.direct = direct;
    }

    public static JavaByteBuffer Allocate(int capacity)
    {
        if (capacity < 0) throw new ArgumentException("capacity < 0: (" + capacity + " < 0)");
        return new JavaByteBuffer(new JavaByte[capacity], 0, capacity, 0, capacity, false, false);
    }

    public static JavaByteBuffer AllocateDirect(int capacity)
    {
        if (capacity < 0) throw new ArgumentException("capacity < 0: (" + capacity + " < 0)");
        return new JavaByteBuffer(new JavaByte[capacity], 0, capacity, 0, capacity, false, true);
    }

    public static JavaByteBuffer Wrap(JavaByte[] array) => Wrap(array, 0, array.Length);

    public static JavaByteBuffer Wrap(JavaByte[] array, int offset, int length)
    {
        if (offset < 0 || length < 0 || offset > array.Length - length) throw new IndexOutOfRangeException();
        return new JavaByteBuffer(array, 0, array.Length, offset, offset + length, false, false);
    }

    public override bool IsReadOnly() => readOnly;

    public override bool IsDirect() => direct;

    public bool HasArray() => !readOnly;

    public JavaByte[] Array()
    {
        if (readOnly) throw new NotSupportedException();
        return hb;
    }

    public int ArrayOffset()
    {
        if (readOnly) throw new NotSupportedException();
        return offset;
    }

    public new JavaByteBuffer Position(int newPosition) => (JavaByteBuffer) base.Position(newPosition);

    public new JavaByteBuffer Limit(int newLimit) => (JavaByteBuffer) base.Limit(newLimit);

    public new JavaByteBuffer Mark() => (JavaByteBuffer) base.Mark();

    public new JavaByteBuffer Reset() => (JavaByteBuffer) base.Reset();

    public new JavaByteBuffer Clear() => (JavaByteBuffer) base.Clear();

    public new JavaByteBuffer Flip() => (JavaByteBuffer) base.Flip();

    public new JavaByteBuffer Rewind() => (JavaByteBuffer) base.Rewind();

    public JavaByteBuffer Duplicate() =>
        new(hb, offset, Capacity(), Position(), Limit(), readOnly, direct);

    public JavaByteBuffer AsReadOnlyBuffer() =>
        new(hb, offset, Capacity(), Position(), Limit(), true, direct);

    public JavaByteBuffer Slice()
    {
        int remaining = Remaining();
        return new JavaByteBuffer(hb, offset + Position(), remaining, 0, remaining, readOnly, direct);
    }

    public JavaByte Get() => hb[offset + Next(1, false)];

    public JavaByte Get(int index) => hb[offset + Check(index, 1)];

    public JavaByteBuffer Get(JavaByte[] dst) => Get(dst, 0, dst.Length);

    public JavaByteBuffer Get(JavaByte[] dst, int off, int length)
    {
        if (off < 0 || length < 0 || off > dst.Length - length) throw new IndexOutOfRangeException();
        System.Array.Copy(hb, offset + Next(length, false), dst, off, length);
        return this;
    }

    public JavaByteBuffer Put(JavaByte b)
    {
        Writable();
        hb[offset + Next(1, true)] = b;
        return this;
    }

    public JavaByteBuffer Put(int index, JavaByte b)
    {
        Writable();
        hb[offset + Check(index, 1)] = b;
        return this;
    }

    public JavaByteBuffer Put(JavaByte[] src) => Put(src, 0, src.Length);

    public JavaByteBuffer Put(JavaByte[] src, int off, int length)
    {
        Writable();
        if (off < 0 || length < 0 || off > src.Length - length) throw new IndexOutOfRangeException();
        System.Array.Copy(src, off, hb, offset + Next(length, true), length);
        return this;
    }

    public JavaByteBuffer Put(JavaByteBuffer src)
    {
        if (ReferenceEquals(src, this)) throw new ArgumentException("The source buffer is this buffer");
        int n = src.Remaining();
        Writable();
        System.Array.Copy(src.hb, src.offset + src.Next(n, false), hb, offset + Next(n, true), n);
        return this;
    }

    public short GetShort() => (short) (Unsigned(Get()) << 8 | Unsigned(Get()));

    public int GetInt() => Unsigned(Get()) << 24 | Unsigned(Get()) << 16 | Unsigned(Get()) << 8 | Unsigned(Get());

    public long GetLong() => (long) GetInt() << 32 | (uint) GetInt();

    public JavaByteBuffer PutShort(short v) => Put(unchecked((JavaByte) (v >> 8))).Put(unchecked((JavaByte) v));

    public JavaByteBuffer PutInt(int v) => PutShort((short) (v >> 16)).PutShort(unchecked((short) v));

    public JavaByteBuffer PutLong(long v) => PutInt((int) (v >> 32)).PutInt(unchecked((int) v));

    /// <summary>The remaining bytes, as the BCL takes them.</summary>
    public ArraySegment<byte> RemainingSegment() =>
        new(hb.AsUnsigned(), offset + Position(), Remaining());

    private static int Unsigned(JavaByte b) => b & 0xFF;

    private void Writable()
    {
        if (readOnly) throw new NotSupportedException();
    }

    public override string ToString() =>
        "java.nio.HeapByteBuffer[pos=" + Position() + " lim=" + Limit() + " cap=" + Capacity() + "]";
}

/// <summary>
/// java.util.Date: milliseconds since 1970-01-01T00:00:00Z. Its toString is Java's "EEE MMM dd HH:mm:ss zzz yyyy" in
/// the default time zone, the zone written as GMT+hh:mm where Java writes an abbreviation (CET), but for UTC and GMT.
/// </summary>
public class JavaDate : IComparable<JavaDate>, ICloneable
{
    private long fastTime;

    public JavaDate() : this(DateTimeOffset.UtcNow.ToUnixTimeMilliseconds()) { }

    public JavaDate(long date) => fastTime = date;

    public long GetTime() => fastTime;

    public void SetTime(long time) => fastTime = time;

    public bool Before(JavaDate when) => fastTime < when.fastTime;

    public bool After(JavaDate when) => fastTime > when.fastTime;

    public int CompareTo(JavaDate? other) => fastTime.CompareTo(other!.fastTime);

    public override bool Equals(object? obj) => obj is JavaDate d && d.fastTime == fastTime;

    public override int GetHashCode() => (int) fastTime ^ (int) (fastTime >> 32);

    public object Clone() => new JavaDate(fastTime);

    /// <summary>Date.from(Instant) and toInstant: an Instant is a DateTimeOffset.</summary>
    public static JavaDate From(DateTimeOffset instant) => new(instant.ToUnixTimeMilliseconds());

    public DateTimeOffset ToInstant() => DateTimeOffset.FromUnixTimeMilliseconds(fastTime);

    private static readonly string[] Days = { "Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat" };
    private static readonly string[] Months = { "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec" };

    public override string ToString()
    {
        var c = new JavaGregorianCalendar();
        c.SetTimeInMillis(fastTime);
        int offset = c.Get(JavaCalendar.ZONE_OFFSET) + c.Get(JavaCalendar.DST_OFFSET);
        string id = c.GetTimeZone().GetID();
        string zone = offset == 0 && (id == "UTC" || id == "GMT") ? id
            : "GMT" + (offset < 0 ? "-" : "+") + (Math.Abs(offset) / 3600000).ToString("00") + ":"
              + (Math.Abs(offset) / 60000 % 60).ToString("00");
        return Days[c.Get(JavaCalendar.DAY_OF_WEEK) - 1] + " " + Months[c.Get(JavaCalendar.MONTH)] + " "
               + c.Get(JavaCalendar.DAY_OF_MONTH).ToString("00") + " " + c.Get(JavaCalendar.HOUR_OF_DAY).ToString("00") + ":"
               + c.Get(JavaCalendar.MINUTE).ToString("00") + ":" + c.Get(JavaCalendar.SECOND).ToString("00") + " " + zone + " "
               + c.Get(JavaCalendar.YEAR);
    }
}

/// <summary>
/// java.util.TimeZone: an id, a raw offset and the offset at an instant, from .NET's TimeZoneInfo (IANA ids on every
/// platform), or fixed. An id Java does not know is GMT, as in Java; GMT+hh:mm is a fixed zone.
/// </summary>
public class JavaTimeZone : ICloneable
{
    private static JavaTimeZone? defaultZone;
    private readonly TimeZoneInfo? info;
    private readonly int rawOffset;
    private string id;

    protected JavaTimeZone(string id, int rawOffset)
    {
        this.id = id;
        this.rawOffset = rawOffset;
    }

    private JavaTimeZone(TimeZoneInfo info, string id)
    {
        this.info = info;
        this.id = id;
        rawOffset = (int) info.BaseUtcOffset.TotalMilliseconds;
    }

    public static JavaTimeZone GetTimeZone(string id)
    {
        if (id == "UTC" || id == "GMT" || id == "Z") return new JavaTimeZone(id == "Z" ? "UTC" : id, 0);
        var custom = Regex.Match(id, @"^GMT([+-])(\d{1,2}):?(\d{2})?$");
        if (custom.Success)
        {
            int ms = (int.Parse(custom.Groups[2].Value) * 60 + (custom.Groups[3].Success ? int.Parse(custom.Groups[3].Value) : 0)) * 60000;
            if (custom.Groups[1].Value == "-") ms = -ms;
            return new JavaTimeZone("GMT" + custom.Groups[1].Value + (Math.Abs(ms) / 3600000).ToString("00") + ":"
                                    + (Math.Abs(ms) / 60000 % 60).ToString("00"), ms);
        }
        try
        {
            return new JavaTimeZone(TimeZoneInfo.FindSystemTimeZoneById(id), id);
        }
        catch (Exception e) when (e is TimeZoneNotFoundException or InvalidTimeZoneException)
        {
            return new JavaTimeZone("GMT", 0);
        }
    }

    public static JavaTimeZone GetDefault()
    {
        var zone = defaultZone ?? new JavaTimeZone(TimeZoneInfo.Local, TimeZoneInfo.Local.Id);
        return (JavaTimeZone) zone.Clone();
    }

    public static void SetDefault(JavaTimeZone? zone) => defaultZone = zone;

    public string GetID() => id;

    public void SetID(string id) => this.id = id;

    public virtual int GetRawOffset() => rawOffset;

    /// <summary>The offset from UTC at the instant, daylight saving time included.</summary>
    public virtual int GetOffset(long date)
    {
        if (info == null) return rawOffset;
        // TimeZoneInfo knows years 1 to 9999: outside them, the raw offset
        if (date < -62135596800000L || date > 253402300799999L) return rawOffset;
        return (int) info.GetUtcOffset(DateTimeOffset.FromUnixTimeMilliseconds(date)).TotalMilliseconds;
    }

    public bool UseDaylightTime() => info != null && info.SupportsDaylightSavingTime;

    public bool InDaylightTime(JavaDate date) => GetOffset(date.GetTime()) != GetRawOffset();

    public int GetDSTSavings() => UseDaylightTime() ? 3600000 : 0;

    public bool HasSameRules(JavaTimeZone? other) =>
        other != null && rawOffset == other.rawOffset && (info?.Id == other.info?.Id);

    public virtual object Clone() => MemberwiseClone();

    public override string ToString() => GetType().Name + "[id=\"" + id + "\",offset=" + rawOffset + "]";
}

/// <summary>java.util.SimpleTimeZone of a raw offset and an id: a fixed offset, no daylight saving time.</summary>
public class JavaSimpleTimeZone : JavaTimeZone
{
    public JavaSimpleTimeZone(int rawOffset, string id) : base(id, rawOffset) { }
}

/// <summary>
/// java.util.Calendar, its fields Java's numbers and lazy as Java's: set marks a field, and the time is computed from
/// the fields at the next get, lenient (January 32 is February 1); then every field is computed from the time in the
/// calendar's zone. add pins the day to the month's length for YEAR and MONTH, as Java's does. Dates are proleptic
/// Gregorian, as GregorianCalendar.setGregorianChange(new Date(Long.MIN_VALUE)) makes Java's: before 1582-10-15 Java's
/// default calendar is Julian. Weeks start on Sunday, the first week holding January 1 (Locale.US).
/// </summary>
public abstract class JavaCalendar : IComparable<JavaCalendar>, ICloneable
{
    public const int ERA = 0, YEAR = 1, MONTH = 2, WEEK_OF_YEAR = 3, WEEK_OF_MONTH = 4, DATE = 5, DAY_OF_MONTH = 5,
        DAY_OF_YEAR = 6, DAY_OF_WEEK = 7, DAY_OF_WEEK_IN_MONTH = 8, AM_PM = 9, HOUR = 10, HOUR_OF_DAY = 11, MINUTE = 12,
        SECOND = 13, MILLISECOND = 14, ZONE_OFFSET = 15, DST_OFFSET = 16, FIELD_COUNT = 17;

    public const int JANUARY = 0, FEBRUARY = 1, MARCH = 2, APRIL = 3, MAY = 4, JUNE = 5, JULY = 6, AUGUST = 7,
        SEPTEMBER = 8, OCTOBER = 9, NOVEMBER = 10, DECEMBER = 11, UNDECIMBER = 12;

    public const int SUNDAY = 1, MONDAY = 2, TUESDAY = 3, WEDNESDAY = 4, THURSDAY = 5, FRIDAY = 6, SATURDAY = 7;

    public const int AM = 0, PM = 1;

    private const long DayMillis = 86400000L;
    private const int Unset = 0, Computed = 1;

    private int[] fields = new int[FIELD_COUNT];
    private int[] stamp = new int[FIELD_COUNT];
    private int nextStamp = 2;
    private long time;
    private bool isTimeSet;
    private bool areFieldsSet;
    private JavaTimeZone zone;
    private bool lenient = true;

    protected JavaCalendar(JavaTimeZone zone)
    {
        this.zone = zone;
        SetTimeInMillis(DateTimeOffset.UtcNow.ToUnixTimeMilliseconds());
    }

    public static JavaCalendar GetInstance() => new JavaGregorianCalendar();

    public static JavaCalendar GetInstance(JavaTimeZone zone) => new JavaGregorianCalendar(zone);

    /// <summary>The locale chooses no calendar here: Gregorian, weeks as Locale.US's.</summary>
    public static JavaCalendar GetInstance(CultureInfo locale) => new JavaGregorianCalendar();

    public static JavaCalendar GetInstance(JavaTimeZone zone, CultureInfo locale) => new JavaGregorianCalendar(zone);

    public int Get(int field)
    {
        Complete();
        return fields[field];
    }

    public void Set(int field, int value)
    {
        if (areFieldsSet && !isTimeSet) Complete();
        fields[field] = value;
        stamp[field] = nextStamp++;
        isTimeSet = false;
        areFieldsSet = false;
    }

    public void Set(int year, int month, int date)
    {
        Set(YEAR, year);
        Set(MONTH, month);
        Set(DATE, date);
    }

    public void Set(int year, int month, int date, int hourOfDay, int minute)
    {
        Set(year, month, date);
        Set(HOUR_OF_DAY, hourOfDay);
        Set(MINUTE, minute);
    }

    public void Set(int year, int month, int date, int hourOfDay, int minute, int second)
    {
        Set(year, month, date, hourOfDay, minute);
        Set(SECOND, second);
    }

    /// <summary>clear: every field unset, the time too; the next get computes from 1970-01-01 00:00 in the zone.</summary>
    public void Clear()
    {
        Array.Clear(fields);
        Array.Clear(stamp);
        isTimeSet = false;
        areFieldsSet = false;
    }

    public void Clear(int field)
    {
        fields[field] = 0;
        stamp[field] = Unset;
        isTimeSet = false;
        areFieldsSet = false;
    }

    public bool IsSet(int field) => stamp[field] != Unset;

    public JavaDate GetTime() => new(GetTimeInMillis());

    public void SetTime(JavaDate date) => SetTimeInMillis(date.GetTime());

    public long GetTimeInMillis()
    {
        if (!isTimeSet) UpdateTime();
        return time;
    }

    public void SetTimeInMillis(long millis)
    {
        time = millis;
        isTimeSet = true;
        ComputeFields();
        for (int i = 0; i < FIELD_COUNT; i++) stamp[i] = Computed;
        areFieldsSet = true;
    }

    public JavaTimeZone GetTimeZone() => zone;

    public void SetTimeZone(JavaTimeZone value)
    {
        zone = value;
        areFieldsSet = false;
    }

    public bool IsLenient() => lenient;

    public void SetLenient(bool value) => lenient = value;

    public int GetFirstDayOfWeek() => SUNDAY;

    public int GetMinimalDaysInFirstWeek() => 1;

    /// <summary>add: YEAR and MONTH keep the day, pinned to the new month's length; days keep the wall time; the
    /// rest are a span of time.</summary>
    public virtual void Add(int field, int amount)
    {
        if (amount == 0) return;
        Complete();
        switch (field)
        {
            case YEAR:
            case MONTH:
            {
                long months = (long) fields[MONTH] + (field == YEAR ? 12L * amount : amount);
                int year = Year() + (int) Math.Floor(months / 12.0);
                int month = (int) (((months % 12) + 12) % 12);
                int day = Math.Min(fields[DAY_OF_MONTH], DaysInMonth(year, month + 1));
                SetLocal(year, month, day);
                break;
            }
            case DAY_OF_MONTH:
            case DAY_OF_YEAR:
            case DAY_OF_WEEK:
                AddDays(amount);
                break;
            case WEEK_OF_YEAR:
            case WEEK_OF_MONTH:
            case DAY_OF_WEEK_IN_MONTH:
                AddDays(7L * amount);
                break;
            case AM_PM:
                SetTimeInMillis(time + 43200000L * amount);
                break;
            case HOUR:
            case HOUR_OF_DAY:
                SetTimeInMillis(time + 3600000L * amount);
                break;
            case MINUTE:
                SetTimeInMillis(time + 60000L * amount);
                break;
            case SECOND:
                SetTimeInMillis(time + 1000L * amount);
                break;
            case MILLISECOND:
                SetTimeInMillis(time + amount);
                break;
            case ZONE_OFFSET:
            case DST_OFFSET:
                SetTimeInMillis(time - amount);
                break;
            default:
                throw new ArgumentException(nameof(field));
        }
    }

    public int GetActualMaximum(int field)
    {
        Complete();
        return field switch
        {
            DAY_OF_MONTH => DaysInMonth(Year(), fields[MONTH] + 1),
            DAY_OF_YEAR => IsLeap(Year()) ? 366 : 365,
            MONTH => DECEMBER,
            DAY_OF_WEEK => SATURDAY,
            HOUR_OF_DAY => 23,
            HOUR => 11,
            MINUTE or SECOND => 59,
            MILLISECOND => 999,
            _ => throw new ArgumentException(nameof(field)),
        };
    }

    public int GetActualMinimum(int field) => field switch
    {
        DAY_OF_MONTH or DAY_OF_YEAR or DAY_OF_WEEK or WEEK_OF_YEAR => 1,
        _ => 0,
    };

    public bool Before(object? when) => when is JavaCalendar c && GetTimeInMillis() < c.GetTimeInMillis();

    public bool After(object? when) => when is JavaCalendar c && GetTimeInMillis() > c.GetTimeInMillis();

    public int CompareTo(JavaCalendar? other) => GetTimeInMillis().CompareTo(other!.GetTimeInMillis());

    public override bool Equals(object? obj) => obj is JavaCalendar c && GetTimeInMillis() == c.GetTimeInMillis()
                                                && lenient == c.lenient && zone.HasSameRules(c.zone);

    public override int GetHashCode()
    {
        long t = GetTimeInMillis();
        return (lenient ? 1 : 0) ^ (int) t ^ (int) (t >> 32) ^ zone.GetRawOffset();
    }

    public virtual object Clone()
    {
        var copy = (JavaCalendar) MemberwiseClone();
        copy.fields = (int[]) fields.Clone();
        copy.stamp = (int[]) stamp.Clone();
        copy.zone = (JavaTimeZone) zone.Clone();
        return copy;
    }

    private void Complete()
    {
        if (!isTimeSet) UpdateTime();
        if (!areFieldsSet)
        {
            ComputeFields();
            areFieldsSet = true;
        }
    }

    private void UpdateTime()
    {
        time = ComputeTime();
        isTimeSet = true;
        ComputeFields();
        areFieldsSet = true;
    }

    private int Year() => fields[ERA] == 0 && stamp[ERA] != Unset ? 1 - fields[YEAR] : fields[YEAR];

    private int Value(int field, int otherwise) => stamp[field] == Unset ? otherwise : fields[field];

    /// <summary>The time of the fields: the latest of day of month and day of year chooses the date, of HOUR_OF_DAY
    /// and HOUR with AM_PM the hour; a ZONE_OFFSET set by hand replaces the zone's.</summary>
    private long ComputeTime()
    {
        int year = Value(YEAR, 1970);
        if (stamp[ERA] != Unset && fields[ERA] == 0) year = 1 - year;
        long days;
        if (stamp[DAY_OF_YEAR] > Math.Max(stamp[MONTH], stamp[DAY_OF_MONTH]))
        {
            days = DaysFromCivil(year, 1, 1) + Value(DAY_OF_YEAR, 1) - 1;
        }
        else
        {
            long month = Value(MONTH, JANUARY);
            year += (int) Math.Floor(month / 12.0);
            month = ((month % 12) + 12) % 12;
            days = DaysFromCivil(year, (int) month + 1, 1) + Value(DAY_OF_MONTH, 1) - 1;
        }
        long hourOfDay = Math.Max(stamp[HOUR], stamp[AM_PM]) > stamp[HOUR_OF_DAY]
            ? 12L * Value(AM_PM, AM) + Value(HOUR, 0)
            : Value(HOUR_OF_DAY, 0);
        long local = days * DayMillis + hourOfDay * 3600000L + Value(MINUTE, 0) * 60000L + Value(SECOND, 0) * 1000L
                     + Value(MILLISECOND, 0);
        if (!lenient) Validate();
        if (stamp[ZONE_OFFSET] >= 2 || stamp[DST_OFFSET] >= 2)
        {
            int offset = (stamp[ZONE_OFFSET] >= 2 ? fields[ZONE_OFFSET] : zone.GetRawOffset())
                         + (stamp[DST_OFFSET] >= 2 ? fields[DST_OFFSET] : 0);
            return local - offset;
        }
        // the zone's offset at the local time: first as if the raw offset held
        long guess = local - zone.GetRawOffset();
        return local - zone.GetOffset(local - zone.GetOffset(guess));
    }

    private void Validate()
    {
        void Check(int field, int min, int max)
        {
            if (stamp[field] >= 2 && (fields[field] < min || fields[field] > max)) throw new ArgumentException(FieldName(field));
        }
        Check(MONTH, 0, 11);
        Check(HOUR_OF_DAY, 0, 23);
        Check(HOUR, 0, 11);
        Check(MINUTE, 0, 59);
        Check(SECOND, 0, 59);
        Check(MILLISECOND, 0, 999);
        int year = Value(YEAR, 1970);
        Check(DAY_OF_MONTH, 1, DaysInMonth(year, Math.Clamp(Value(MONTH, 0), 0, 11) + 1));
        Check(DAY_OF_YEAR, 1, IsLeap(year) ? 366 : 365);
    }

    private static string FieldName(int field) => new[]
    {
        "ERA", "YEAR", "MONTH", "WEEK_OF_YEAR", "WEEK_OF_MONTH", "DAY_OF_MONTH", "DAY_OF_YEAR", "DAY_OF_WEEK",
        "DAY_OF_WEEK_IN_MONTH", "AM_PM", "HOUR", "HOUR_OF_DAY", "MINUTE", "SECOND", "MILLISECOND", "ZONE_OFFSET",
        "DST_OFFSET",
    }[field];

    private void ComputeFields()
    {
        int offset = zone.GetOffset(time);
        int raw = zone.GetRawOffset();
        long local = time + offset;
        long days = FloorDiv(local, DayMillis);
        long ms = local - days * DayMillis;
        CivilFromDays(days, out int y, out int m, out int d);
        fields[ERA] = y > 0 ? 1 : 0;
        fields[YEAR] = y > 0 ? y : 1 - y;
        fields[MONTH] = m - 1;
        fields[DAY_OF_MONTH] = d;
        int dayOfYear = (int) (days - DaysFromCivil(y, 1, 1)) + 1;
        fields[DAY_OF_YEAR] = dayOfYear;
        int dayOfWeek = (int) (((days + 4) % 7 + 7) % 7) + 1;
        fields[DAY_OF_WEEK] = dayOfWeek;
        fields[DAY_OF_WEEK_IN_MONTH] = (d - 1) / 7 + 1;
        int firstOfMonth = ((dayOfWeek - 1 - (d - 1)) % 7 + 7) % 7;  // 0 = Sunday
        fields[WEEK_OF_MONTH] = (d - 1 + firstOfMonth) / 7 + 1;
        int firstOfYear = ((dayOfWeek - 1 - (dayOfYear - 1)) % 7 + 7) % 7;
        long weekStart = days - (dayOfWeek - 1);
        fields[WEEK_OF_YEAR] = weekStart + 6 >= DaysFromCivil(y + 1, 1, 1) ? 1 : (dayOfYear - 1 + firstOfYear) / 7 + 1;
        int hour = (int) (ms / 3600000L);
        fields[HOUR_OF_DAY] = hour;
        fields[AM_PM] = hour / 12;
        fields[HOUR] = hour % 12;
        fields[MINUTE] = (int) (ms / 60000L % 60);
        fields[SECOND] = (int) (ms / 1000L % 60);
        fields[MILLISECOND] = (int) (ms % 1000L);
        fields[ZONE_OFFSET] = raw;
        fields[DST_OFFSET] = offset - raw;
    }

    private void SetLocal(int year, int month, int day)
    {
        Set(ERA, year > 0 ? 1 : 0);
        Set(YEAR, year > 0 ? year : 1 - year);
        Set(MONTH, month);
        Set(DAY_OF_MONTH, day);
        Complete();
    }

    private void AddDays(long amount)
    {
        long days = DaysFromCivil(Year(), fields[MONTH] + 1, fields[DAY_OF_MONTH]) + amount;
        CivilFromDays(days, out int y, out int m, out int d);
        SetLocal(y, m - 1, d);
    }

    protected static bool IsLeap(int year) => year % 4 == 0 && (year % 100 != 0 || year % 400 == 0);

    private static int DaysInMonth(int year, int month) =>
        month == 2 ? (IsLeap(year) ? 29 : 28) : month is 4 or 6 or 9 or 11 ? 30 : 31;

    private static long FloorDiv(long a, long b) => a / b - ((a % b != 0) && ((a < 0) != (b < 0)) ? 1 : 0);

    /// <summary>Days since 1970-01-01 of a proleptic Gregorian date (Howard Hinnant's algorithm).</summary>
    private static long DaysFromCivil(long y, int m, int d)
    {
        y -= m <= 2 ? 1 : 0;
        long era = FloorDiv(y, 400);
        long yoe = y - era * 400;
        long doy = (153 * (m + (m > 2 ? -3 : 9)) + 2) / 5 + d - 1;
        long doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
        return era * 146097 + doe - 719468;
    }

    private static void CivilFromDays(long z, out int y, out int m, out int d)
    {
        z += 719468;
        long era = FloorDiv(z, 146097);
        long doe = z - era * 146097;
        long yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365;
        long doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
        long mp = (5 * doy + 2) / 153;
        d = (int) (doy - (153 * mp + 2) / 5 + 1);
        m = (int) (mp < 10 ? mp + 3 : mp - 9);
        y = (int) (yoe + era * 400 + (m <= 2 ? 1 : 0));
    }
}

/// <summary>java.util.GregorianCalendar: JavaCalendar's, proleptic; setGregorianChange is kept, and changes nothing.</summary>
public class JavaGregorianCalendar : JavaCalendar
{
    public const int BC = 0, AD = 1;

    private JavaDate gregorianChange = new(-12219292800000L);

    public JavaGregorianCalendar() : base(JavaTimeZone.GetDefault()) { }

    public JavaGregorianCalendar(JavaTimeZone zone) : base(zone) { }

    public JavaGregorianCalendar(CultureInfo locale) : base(JavaTimeZone.GetDefault()) { }

    public JavaGregorianCalendar(JavaTimeZone zone, CultureInfo locale) : base(zone) { }

    public JavaGregorianCalendar(int year, int month, int dayOfMonth) : this(year, month, dayOfMonth, 0, 0, 0) { }

    public JavaGregorianCalendar(int year, int month, int dayOfMonth, int hourOfDay, int minute)
        : this(year, month, dayOfMonth, hourOfDay, minute, 0) { }

    public JavaGregorianCalendar(int year, int month, int dayOfMonth, int hourOfDay, int minute, int second)
        : base(JavaTimeZone.GetDefault())
    {
        Clear();
        Set(year, month, dayOfMonth, hourOfDay, minute, second);
    }

    public void SetGregorianChange(JavaDate date) => gregorianChange = date;

    public JavaDate GetGregorianChange() => gregorianChange;

    public bool IsLeapYear(int year) => IsLeap(year);
}

/// <summary>java.io.CharArrayWriter: a StringWriter, whose characters ToCharArray gives and Reset discards.</summary>
public class CharArrayWriter : StringWriter
{
    public CharArrayWriter() { }

    public CharArrayWriter(int initialSize) : base(new StringBuilder(initialSize)) { }

    public char[] ToCharArray() => GetStringBuilder().ToString().ToCharArray();

    public void Reset() => GetStringBuilder().Clear();

    public int Size() => GetStringBuilder().Length;
}

/// <summary>java.io.CharArrayReader: a StringReader of the array's characters, from offset, length of them.</summary>
public class CharArrayReader : StringReader
{
    public CharArrayReader(char[] buf) : base(new string(buf)) { }

    public CharArrayReader(char[] buf, int offset, int length) : base(new string(buf, offset, length)) { }
}

/// <summary>java.io.InterruptedIOException, and java.net.SocketTimeoutException, an IOException as in Java.</summary>
public class InterruptedIOException : IOException
{
    public InterruptedIOException() { }

    public InterruptedIOException(string? message) : base(message) { }
}

/// <summary>java.net.UnknownHostException: a host name without an address.</summary>
public class JavaUnknownHostException : IOException
{
    public JavaUnknownHostException() { }

    public JavaUnknownHostException(string? message) : base(message) { }
}

/// <summary>
/// java.net.InetAddress over .NET's IPAddress, an Inet4Address or an Inet6Address as its family: its host name, given
/// or looked up once (the address where none is found), Java's address tests, toString host/address.
/// </summary>
public class JavaInetAddress
{
    private readonly System.Net.IPAddress address;
    private string? hostName;

    protected JavaInetAddress(System.Net.IPAddress address, string? hostName)
    {
        this.address = address;
        this.hostName = hostName;
    }

    internal static JavaInetAddress Of(System.Net.IPAddress address, string? hostName = null) =>
        address.AddressFamily == System.Net.Sockets.AddressFamily.InterNetworkV6
            ? new JavaInet6Address(address, hostName) : new JavaInet4Address(address, hostName);

    public static JavaInetAddress GetByName(string? host) => GetAllByName(host)[0];

    public static JavaInetAddress[] GetAllByName(string? host)
    {
        if (string.IsNullOrEmpty(host)) return new[] { GetLoopbackAddress() };
        string literal = host.StartsWith("[") && host.EndsWith("]") ? host[1..^1] : host;
        if (System.Net.IPAddress.TryParse(literal, out var parsed)) return new[] { Of(parsed) };
        try
        {
            return System.Net.Dns.GetHostAddresses(host).Select(a => Of(a, host)).ToArray();
        }
        catch (System.Net.Sockets.SocketException e)
        {
            throw new JavaUnknownHostException(host + ": " + e.Message);
        }
    }

    /// <summary>InetAddress.getLocalHost: the machine's name and its first address, an IPv4 one where it has one.</summary>
    public static JavaInetAddress GetLocalHost()
    {
        string host = System.Net.Dns.GetHostName();
        try
        {
            var addresses = System.Net.Dns.GetHostAddresses(host);
            var chosen = addresses.FirstOrDefault(a => a.AddressFamily == System.Net.Sockets.AddressFamily.InterNetwork)
                         ?? addresses.FirstOrDefault() ?? System.Net.IPAddress.Loopback;
            return Of(chosen, host);
        }
        catch (System.Net.Sockets.SocketException e)
        {
            throw new JavaUnknownHostException(host + ": " + e.Message);
        }
    }

    public static JavaInetAddress GetLoopbackAddress() => Of(System.Net.IPAddress.Loopback, "localhost");

    public static JavaInetAddress GetByAddress(JavaByte[] addr) => Of(new System.Net.IPAddress((byte[]) (object) addr));

    public string GetHostAddress() => address.ToString();

    public string GetHostName()
    {
        if (hostName == null)
        {
            try { hostName = System.Net.Dns.GetHostEntry(address).HostName; }
            catch (System.Net.Sockets.SocketException) { hostName = GetHostAddress(); }
        }
        return hostName;
    }

    public string GetCanonicalHostName() => GetHostName();

    public JavaByte[] GetAddress() => (JavaByte[]) (object) address.GetAddressBytes();

    public bool IsLoopbackAddress() => System.Net.IPAddress.IsLoopback(address);

    public bool IsAnyLocalAddress() =>
        address.Equals(System.Net.IPAddress.Any) || address.Equals(System.Net.IPAddress.IPv6Any);

    public bool IsLinkLocalAddress()
    {
        if (address.IsIPv6LinkLocal) return true;
        byte[] b = address.GetAddressBytes();
        return b.Length == 4 && b[0] == 169 && b[1] == 254;
    }

    public bool IsSiteLocalAddress()
    {
        if (address.IsIPv6SiteLocal) return true;
        byte[] b = address.GetAddressBytes();
        return b.Length == 4 && (b[0] == 10 || b[0] == 172 && (b[1] & 0xF0) == 16 || b[0] == 192 && b[1] == 168);
    }

    public bool IsMulticastAddress()
    {
        if (address.IsIPv6Multicast) return true;
        byte[] b = address.GetAddressBytes();
        return b.Length == 4 && (b[0] & 0xF0) == 224;
    }

    public System.Net.IPAddress ToIPAddress() => address;

    public override bool Equals(object? obj) => obj is JavaInetAddress other && address.Equals(other.address);

    public override int GetHashCode() => address.GetHashCode();

    public override string ToString() => (hostName ?? "") + "/" + GetHostAddress();
}

/// <summary>java.net.Inet4Address.</summary>
public sealed class JavaInet4Address : JavaInetAddress
{
    internal JavaInet4Address(System.Net.IPAddress address, string? hostName) : base(address, hostName) { }
}

/// <summary>java.net.Inet6Address.</summary>
public sealed class JavaInet6Address : JavaInetAddress
{
    internal JavaInet6Address(System.Net.IPAddress address, string? hostName) : base(address, hostName) { }
}

/// <summary>
/// java.net.NetworkInterface over .NET's NetworkInterface: its name, whether it is up or a loopback, its index (the
/// IPv4 one, else the IPv6 one) and its unicast addresses.
/// </summary>
public sealed class JavaNetworkInterface
{
    private readonly System.Net.NetworkInformation.NetworkInterface ni;

    private JavaNetworkInterface(System.Net.NetworkInformation.NetworkInterface ni) => this.ni = ni;

    public static IJavaEnumeration<JavaNetworkInterface> GetNetworkInterfaces() =>
        new JavaEnumeration<JavaNetworkInterface>(System.Net.NetworkInformation.NetworkInterface.GetAllNetworkInterfaces()
            .Select(n => new JavaNetworkInterface(n)).ToList());

    public static JavaNetworkInterface? GetByName(string name) =>
        System.Net.NetworkInformation.NetworkInterface.GetAllNetworkInterfaces().Where(n => n.Name == name)
            .Select(n => new JavaNetworkInterface(n)).FirstOrDefault();

    public string GetName() => ni.Name;

    public string GetDisplayName() => ni.Description;

    public bool IsUp() => ni.OperationalStatus == System.Net.NetworkInformation.OperationalStatus.Up;

    public bool IsLoopback() => ni.NetworkInterfaceType == System.Net.NetworkInformation.NetworkInterfaceType.Loopback;

    public bool IsVirtual() => false;

    public bool SupportsMulticast() => ni.SupportsMulticast;

    public int GetIndex()
    {
        var properties = ni.GetIPProperties();
        try { return properties.GetIPv4Properties()?.Index ?? -1; }
        catch (System.Net.NetworkInformation.NetworkInformationException)
        {
            try { return properties.GetIPv6Properties()?.Index ?? -1; }
            catch (System.Net.NetworkInformation.NetworkInformationException) { return -1; }
        }
    }

    public IJavaEnumeration<JavaInetAddress> GetInetAddresses() =>
        new JavaEnumeration<JavaInetAddress>(ni.GetIPProperties().UnicastAddresses.Select(u => JavaInetAddress.Of(u.Address))
            .ToList());

    public JavaByte[]? GetHardwareAddress()
    {
        byte[] bytes = ni.GetPhysicalAddress().GetAddressBytes();
        return bytes.Length == 0 ? null : (JavaByte[]) (object) bytes;
    }

    public override string ToString() => "name:" + ni.Name + " (" + ni.Description + ")";
}

public class SocketTimeoutException : InterruptedIOException
{
    public SocketTimeoutException() { }

    public SocketTimeoutException(string? message) : base(message) { }
}

/// <summary>
/// java.io.DataOutputStream: big-endian writes, Java's modified UTF-8; Size() counts the bytes written. A Stream, as
/// Java's is an OutputStream: OutputStream's write, flush and close are the Stream's.
/// </summary>
public class DataOutputStream : Stream
{
    private readonly Stream output;
    private int written;

    public DataOutputStream(Stream output)
    {
        this.output = output;
    }

    public override void Write(byte[] buffer, int offset, int count)
    {
        output.Write(buffer, offset, count);
        written += count;
    }

    // C# prefers WriteByte(int), declared here, to the override, which counts as Stream's: both call Put
    public override void WriteByte(byte value) => Put(value);

    private void Put(byte value)
    {
        output.WriteByte(value);
        written++;
    }

    public void WriteBoolean(bool v) => Put((byte)(v ? 1 : 0));

    public void WriteByte(int v) => Put(unchecked((byte)v));

    public void WriteShort(int v)
    {
        Put(unchecked((byte)(v >> 8)));
        Put(unchecked((byte)v));
    }

    public void WriteChar(int v) => WriteShort(v);

    public void WriteInt(int v)
    {
        WriteShort(v >> 16);
        WriteShort(v);
    }

    public void WriteLong(long v)
    {
        WriteInt((int)(v >> 32));
        WriteInt((int)v);
    }

    public void WriteFloat(float v) => WriteInt(BitConverter.SingleToInt32Bits(v));

    public void WriteDouble(double v) => WriteLong(BitConverter.DoubleToInt64Bits(v));

    public void WriteBytes(string s)
    {
        foreach (var c in s) Put(unchecked((byte)c));
    }

    public void WriteChars(string s)
    {
        foreach (var c in s) WriteChar(c);
    }

    public void WriteUTF(string s)
    {
        var bytes = new List<byte>(s.Length);
        foreach (var c in s)
        {
            if (c >= 0x01 && c < 0x80) bytes.Add((byte)c);
            else if (c < 0x800)
            {
                bytes.Add((byte)(0xC0 | (c >> 6)));
                bytes.Add((byte)(0x80 | (c & 0x3F)));
            }
            else
            {
                bytes.Add((byte)(0xE0 | (c >> 12)));
                bytes.Add((byte)(0x80 | ((c >> 6) & 0x3F)));
                bytes.Add((byte)(0x80 | (c & 0x3F)));
            }
        }
        if (bytes.Count > 0xFFFF) throw new IOException("encoded string too long: " + bytes.Count + " bytes");
        WriteShort(bytes.Count);
        Write(bytes.ToArray(), 0, bytes.Count);
    }

    public int Size() => written;

    public override void Flush() => output.Flush();

    protected override void Dispose(bool disposing)
    {
        if (disposing)
        {
            output.Flush();
            output.Dispose();
        }
        base.Dispose(disposing);
    }

    public override bool CanRead => false;
    public override bool CanSeek => false;
    public override bool CanWrite => true;
    public override long Length => throw new NotSupportedException();

    public override long Position
    {
        get => throw new NotSupportedException();
        set => throw new NotSupportedException();
    }

    public override int Read(byte[] buffer, int offset, int count) => throw new NotSupportedException();
    public override long Seek(long offset, SeekOrigin origin) => throw new NotSupportedException();
    public override void SetLength(long value) => throw new NotSupportedException();
}

/// <summary>java.util.BitSet: a growable set of bits.</summary>
public class BitSet : ICloneable
{
    private ulong[] words;

    public BitSet() : this(64)
    {
    }

    public BitSet(int bits)
    {
        words = new ulong[Math.Max(1, (bits + 63) >> 6)];
    }

    private void Ensure(int word)
    {
        if (word >= words.Length) Array.Resize(ref words, Math.Max(words.Length * 2, word + 1));
    }

    public bool Get(int i) => (i >> 6) < words.Length && (words[i >> 6] & (1UL << (i & 63))) != 0;

    public void Set(int i)
    {
        Ensure(i >> 6);
        words[i >> 6] |= 1UL << (i & 63);
    }

    public void Set(int i, bool value)
    {
        if (value) Set(i);
        else Clear(i);
    }

    public void Set(int from, int to)
    {
        for (var i = from; i < to; i++) Set(i);
    }

    public void Clear(int i)
    {
        if ((i >> 6) < words.Length) words[i >> 6] &= ~(1UL << (i & 63));
    }

    public void Clear() => Array.Clear(words);

    public int NextSetBit(int from)
    {
        for (var i = Math.Max(0, from); i < words.Length * 64; i++)
        {
            if (Get(i)) return i;
        }
        return -1;
    }

    public int NextClearBit(int from)
    {
        var i = Math.Max(0, from);
        while (Get(i)) i++;
        return i;
    }

    /// <summary>The nearest set bit at or below from; -1 when there is none, or from is -1.</summary>
    public int PreviousSetBit(int from)
    {
        if (from < -1) throw new ArgumentOutOfRangeException(nameof(from));
        for (var i = from; i >= 0; i--)
        {
            if (Get(i)) return i;
        }
        return -1;
    }

    /// <summary>The nearest clear bit at or below from; -1 when there is none, or from is -1.</summary>
    public int PreviousClearBit(int from)
    {
        if (from < -1) throw new ArgumentOutOfRangeException(nameof(from));
        for (var i = from; i >= 0; i--)
        {
            if (!Get(i)) return i;
        }
        return -1;
    }

    /// <summary>The index of the highest set bit, plus one.</summary>
    public int Length()
    {
        for (var w = words.Length - 1; w >= 0; w--)
        {
            if (words[w] != 0) return w * 64 + 64 - System.Numerics.BitOperations.LeadingZeroCount(words[w]);
        }
        return 0;
    }

    public int Size() => words.Length * 64;

    public bool IsEmpty() => words.All(w => w == 0);

    public int Cardinality() => words.Sum(w => System.Numerics.BitOperations.PopCount(w));

    public void Or(BitSet other)
    {
        Ensure(other.words.Length - 1);
        for (var i = 0; i < other.words.Length; i++) words[i] |= other.words[i];
    }

    public void And(BitSet other)
    {
        for (var i = 0; i < words.Length; i++) words[i] &= i < other.words.Length ? other.words[i] : 0;
    }

    public void AndNot(BitSet other)
    {
        for (var i = 0; i < Math.Min(words.Length, other.words.Length); i++) words[i] &= ~other.words[i];
    }

    public void Xor(BitSet other)
    {
        Ensure(other.words.Length - 1);
        for (var i = 0; i < other.words.Length; i++) words[i] ^= other.words[i];
    }

    public bool Intersects(BitSet other)
    {
        for (var i = 0; i < Math.Min(words.Length, other.words.Length); i++)
        {
            if ((words[i] & other.words[i]) != 0) return true;
        }
        return false;
    }

    public object Clone()
    {
        var copy = (BitSet)MemberwiseClone();
        copy.words = (ulong[])words.Clone();
        return copy;
    }

    public override bool Equals(object? obj)
    {
        if (obj is not BitSet other) return false;
        var n = Math.Max(words.Length, other.words.Length);
        for (var i = 0; i < n; i++)
        {
            if ((i < words.Length ? words[i] : 0) != (i < other.words.Length ? other.words[i] : 0)) return false;
        }
        return true;
    }

    public override int GetHashCode()
    {
        ulong h = 1234;
        for (var i = words.Length - 1; i >= 0; i--) h ^= words[i] * (ulong)(i + 1);
        return (int)((h >> 32) ^ h);
    }

    public override string ToString()
    {
        var sb = new StringBuilder("{");
        for (var i = NextSetBit(0); i >= 0; i = NextSetBit(i + 1))
        {
            if (sb.Length > 1) sb.Append(", ");
            sb.Append(i);
        }
        return sb.Append('}').ToString();
    }
}

/// <summary>
/// Java's Iterator over a C# enumerable. A list is walked by index, so that Remove removes the element just returned;
/// any other enumerable is walked over a snapshot, and Remove removes the element from it when it is a collection.
/// Covariant, as reading is: an iterator of IPositionInList is one of IElementPosition, which Java's
/// Iterator&lt;? extends ElementPosition&gt; takes.
/// </summary>
public interface IJavaIterator<out T>
{
    bool HasNext();

    T Next();

    void Remove() => throw new NotSupportedException("remove");

    void ForEachRemaining(Action<T> action)
    {
        while (HasNext()) action(Next());
    }
}

/// <summary>
/// Java's Iterator on .NET's IEnumerator, where the translation has Java's Iterator as IEnumerator (the library option
/// iterators=ienumerator, sharpen's choice): hasNext moves the enumerator on once and remembers the answer until next,
/// which gives what it moved to. The state is the enumerator's, kept beside it while it lives.
/// </summary>
public static class JavaEnumerators
{
    private sealed class Peeked
    {
        internal bool Moved;
        internal bool Has;
    }

    private static readonly ConditionalWeakTable<object, Peeked> State = new();

    public static bool HasNext<T>(this IEnumerator<T> e)
    {
        var p = State.GetOrCreateValue(e);
        if (!p.Moved)
        {
            p.Has = e.MoveNext();
            p.Moved = true;
        }
        return p.Has;
    }

    /// <summary>Iterator.next: the next element; NoSuchElementException (InvalidOperationException) at the end.</summary>
    public static T Next<T>(this IEnumerator<T> e)
    {
        if (!e.HasNext()) throw new InvalidOperationException("no next element");
        State.GetOrCreateValue(e).Moved = false;
        return e.Current;
    }

    /// <summary>Iterator.forEachRemaining.</summary>
    public static void ForEachRemaining<T>(this IEnumerator<T> e, Action<T> action)
    {
        while (e.HasNext()) action(e.Next());
    }
}

/// <summary>java.util.ListIterator: an iterator over a list both ways, which sets and adds where it is.</summary>
public interface IJavaListIterator<T> : IJavaIterator<T>
{
    bool HasPrevious();

    T Previous();

    int NextIndex();

    int PreviousIndex();

    // optional operations, as Java's: a list iterator that does not support them inherits these
    void Set(T e) => throw new NotSupportedException("set");

    void Add(T e) => throw new NotSupportedException("add");
}

public static class JavaIterators
{
    /// <summary>A Java iterator as C#'s enumerator: a class with iterator() is an IEnumerable.</summary>
    public static IEnumerator<T> AsEnumerator<T>(this IJavaIterator<T> iterator)
    {
        while (iterator.HasNext()) yield return iterator.Next();
    }

    /// <summary>A Java iterator's remaining elements as a sequence: Spliterators.spliterator(iterator, …)'s.</summary>
    public static IEnumerable<T> AsEnumerable<T>(this IJavaIterator<T> iterator)
    {
        while (iterator.HasNext()) yield return iterator.Next();
    }
}

public class JavaIterator<T> : IJavaListIterator<T>
{
    private readonly IList<T>? list;
    private readonly ICollection<T>? collection;
    private readonly IEnumerator<T>? enumerator;
    private int index;
    // a list's element that Next or Previous returned last, which Remove and Set change; -1: none
    private int lastIndex = -1;
    private bool hasPeeked;
    private bool peeked;
    private T? last;

    public JavaIterator(IEnumerable<T> source)
    {
        list = source as IList<T>;
        if (list == null)
        {
            collection = source as ICollection<T>;
            enumerator = (collection != null ? source.ToList() : source).GetEnumerator();
        }
    }

    /// <summary>Over a list, from the element at start on.</summary>
    public JavaIterator(IList<T> source, int start) : this(source)
    {
        if (start < 0 || start > source.Count) throw new ArgumentOutOfRangeException(nameof(start));
        index = start;
    }

    public bool HasNext()
    {
        if (list != null) return index < list.Count;
        if (!hasPeeked)
        {
            peeked = enumerator!.MoveNext();
            hasPeeked = true;
        }
        return peeked;
    }

    public T Next()
    {
        if (!HasNext()) throw new InvalidOperationException("no next element");
        if (list != null)
        {
            lastIndex = index;
            return last = list[index++];
        }
        hasPeeked = false;
        return last = enumerator!.Current;
    }

    public void Remove()
    {
        if (list != null)
        {
            if (lastIndex < 0) throw new InvalidOperationException("no element to remove");
            list.RemoveAt(lastIndex);
            if (lastIndex < index) index--;
            lastIndex = -1;
        }
        else if (collection != null) collection.Remove(last!);
        else throw new NotSupportedException("remove");
    }

    private IList<T> List => list ?? throw new NotSupportedException("not a list iterator");

    public bool HasPrevious() => index > 0 && list != null;

    public T Previous()
    {
        if (index <= 0) throw new InvalidOperationException("no previous element");
        lastIndex = --index;
        return last = List[index];
    }

    public int NextIndex() => index;

    public int PreviousIndex() => index - 1;

    public void Set(T e)
    {
        if (lastIndex < 0) throw new InvalidOperationException("no element to set");
        List[lastIndex] = e;
    }

    public void Add(T e)
    {
        List.Insert(index++, e);
        lastIndex = -1;
    }

    public void ForEachRemaining(Action<T> action)
    {
        while (HasNext()) action(Next());
    }
}

/// <summary>java.io.File: a path, with the queries Java asks of it.</summary>
public class JavaFile
{
    private readonly string path;

    public JavaFile(string path) => this.path = path;

    public JavaFile(string? parent, string child) => path = parent == null ? child : Path.Combine(parent, child);

    public JavaFile(JavaFile? parent, string child) : this(parent?.path, child)
    {
    }

    public string GetPath() => path;

    /// <summary>File.toPath: the path, a FileInfo as C# has java.nio.file.Path.</summary>
    public FileInfo ToPath() => new(path);

    /// <summary>
    /// File.createTempFile: a new empty file named prefix, random digits and suffix (".tmp" for null) in the directory,
    /// the temporary one by default; the prefix at least three characters, as Java's.
    /// </summary>
    public static JavaFile CreateTempFile(string prefix, string? suffix, JavaFile? directory = null)
    {
        if (prefix.Length < 3) throw new ArgumentException("Prefix string \"" + prefix + "\" too short: length must be at least 3");
        string dir = directory?.path ?? Path.GetTempPath();
        while (true)
        {
            string name = prefix + (Random.Shared.NextInt64() & long.MaxValue) + (suffix ?? ".tmp");
            string full = Path.Combine(dir, name);
            try
            {
                new FileStream(full, FileMode.CreateNew).Dispose();
                return new JavaFile(full);
            }
            catch (IOException) when (File.Exists(full))
            {
                // taken: another name
            }
        }
    }

    public static JavaFile CreateTempFile(string prefix, string? suffix) => CreateTempFile(prefix, suffix, null);

    public string GetName() => Path.GetFileName(path);

    public string GetAbsolutePath() => Path.GetFullPath(path);

    public JavaFile GetAbsoluteFile() => new JavaFile(GetAbsolutePath());

    public string GetCanonicalPath() => Path.GetFullPath(path);

    public JavaFile GetCanonicalFile() => new JavaFile(GetCanonicalPath());

    // null for a bare name, as Java's; GetDirectoryName gives ""
    public string? GetParent() => Path.GetDirectoryName(path) is { Length: > 0 } parent ? parent : null;

    public JavaFile? GetParentFile() => GetParent() is { } p ? new JavaFile(p) : null;

    public bool Exists() => File.Exists(path) || Directory.Exists(path);

    public bool IsDirectory() => Directory.Exists(path);

    public bool IsFile() => File.Exists(path);

    public long Length() => File.Exists(path) ? new FileInfo(path).Length : 0;

    public long LastModified() =>
        Exists() ? new DateTimeOffset(File.GetLastWriteTimeUtc(path)).ToUnixTimeMilliseconds() : 0;

    public bool Mkdirs()
    {
        if (Directory.Exists(path)) return false;
        Directory.CreateDirectory(path);
        return true;
    }

    public bool Mkdir() => Mkdirs();

    public bool Delete()
    {
        if (File.Exists(path)) File.Delete(path);
        else if (Directory.Exists(path)) Directory.Delete(path);
        else return false;
        return true;
    }

    public bool CreateNewFile()
    {
        if (Exists()) return false;
        File.Create(path).Dispose();
        return true;
    }

    public string[]? List() => Directory.Exists(path)
        ? Directory.EnumerateFileSystemEntries(path).Select(p => Path.GetFileName(p)).ToArray()
        : null;

    public JavaFile[]? ListFiles() => Directory.Exists(path)
        ? Directory.EnumerateFileSystemEntries(path).Select(p => new JavaFile(p)).ToArray()
        : null;

    public JavaFile[]? ListFiles(Func<JavaFile, bool> filter) => ListFiles()?.Where(filter).ToArray();

    public bool RenameTo(JavaFile dest)
    {
        if (File.Exists(path)) File.Move(path, dest.path);
        else if (Directory.Exists(path)) Directory.Move(path, dest.path);
        else return false;
        return true;
    }

    public bool IsAbsolute() => Path.IsPathRooted(path);

    /// <summary>File.toURI: the absolute path's file: URI, a directory's ending in a slash.</summary>
    public Uri ToURI()
    {
        string full = Path.GetFullPath(path);
        if (Directory.Exists(full) && !Path.EndsInDirectorySeparator(full)) full += Path.DirectorySeparatorChar;
        return new Uri(full);
    }

    public bool CanRead() => File.Exists(path) || Directory.Exists(path);

    public override string ToString() => path;

    public override bool Equals(object? o) => o is JavaFile f && f.path == path;

    public override int GetHashCode() => path.GetHashCode();
}

/// <summary>java.util.stream.Collectors that LINQ has no counterpart of.</summary>
public static class JavaCollectors
{
    /// <summary>Collectors.toCollection(supplier): the elements added to the supplied collection.</summary>
    public static C ToCollection<T, C>(this IEnumerable<T> source, Func<C> supplier) where C : ICollection<T>
    {
        var collection = supplier();
        foreach (var t in source) collection.Add(t);
        return collection;
    }

    /// <summary>Collectors.toMap(key, value, merge): a duplicate key's values merged, Java's HashMap a Dictionary.</summary>
    public static Dictionary<K, V> ToMap<T, K, V>(this IEnumerable<T> source, Func<T, K> key, Func<T, V> value,
        Func<V, V, V> merge) where K : notnull => source.ToMap(key, value, merge, () => new Dictionary<K, V>());

    /// <summary>Collectors.toMap(key, value, merge, supplier).</summary>
    public static M ToMap<T, K, V, M>(this IEnumerable<T> source, Func<T, K> key, Func<T, V> value,
        Func<V, V, V> merge, Func<M> supplier) where M : IDictionary<K, V>
    {
        var map = supplier();
        foreach (var t in source)
        {
            var k = key(t);
            var v = value(t);
            map[k] = map.TryGetValue(k, out var old) ? merge(old, v) : v;
        }
        return map;
    }
}

/// <summary>InputStream's methods the BCL's Stream does not have.</summary>
public static class JavaStreams
{
    public static JavaByte[] ReadAllBytes(Stream s)
    {
        using var memory = new MemoryStream();
        s.CopyTo(memory);
        return memory.ToArray().AsSigned();
    }

    public static long Skip(Stream s, long n)
    {
#if !MADDI_UNSIGNED_BYTES
        if (s is JavaInputStream j) return j.Skip(n);
#endif
        long skipped = 0;
        while (skipped < n && s.ReadByte() >= 0) skipped++;
        return skipped;
    }

    /// <summary>InputStream.read of an array: -1 at the end, where a Stream's Read gives 0.</summary>
    public static int Read(Stream s, JavaByte[] b) => Read(s, b, 0, b.Length);

    public static int Read(Stream s, JavaByte[] b, int off, int len)
    {
#if !MADDI_UNSIGNED_BYTES
        if (s is JavaInputStream j) return j.Read(b, off, len);
#endif
        int n = s.Read((byte[]) (object) b, off, len);
        return n == 0 && len > 0 ? -1 : n;
    }

    /// <summary>InputStream.available: a Java stream's own; what a seekable stream has left; 0 otherwise.</summary>
    public static int Available(Stream s)
    {
#if !MADDI_UNSIGNED_BYTES
        if (s is JavaInputStream j) return j.Available();
#endif
        return s.CanSeek ? (int) Math.Min(int.MaxValue, Math.Max(0L, s.Length - s.Position)) : 0;
    }

#if !MADDI_UNSIGNED_BYTES
    private static readonly ConditionalWeakTable<Stream, StrongBox<long>> Marks = new();

    /// <summary>
    /// InputStream.markSupported, mark and reset: a Java stream's own; a seekable stream goes back to its mark, the
    /// start without one, as a ByteArrayInputStream does; another stream cannot.
    /// </summary>
    public static bool MarkSupported(Stream s) => s is JavaInputStream j ? j.MarkSupported() : s.CanSeek;

    public static void Mark(Stream s, int readLimit)
    {
        if (s is JavaInputStream j) j.Mark(readLimit);
        else if (s.CanSeek) Marks.AddOrUpdate(s, new StrongBox<long>(s.Position));
    }

    public static void Reset(Stream s)
    {
        if (s is JavaInputStream j) j.Reset();
        else if (s.CanSeek) s.Position = Marks.TryGetValue(s, out var mark) ? mark.Value : 0L;
        else throw new IOException("mark/reset not supported");
    }
#endif

    /// <summary>java.io.RandomAccessFile's constructor: "r" opens to read, "rw" (and "rws", "rwd") to read and write,
    /// creating the file.</summary>
    public static FileStream RandomAccessFile(string path, string mode) => mode == "r"
        ? new FileStream(path, FileMode.Open, FileAccess.Read)
        : new FileStream(path, FileMode.OpenOrCreate, FileAccess.ReadWrite);
}

/// <summary>
/// java.nio.channels.FileChannel of a FileStream (a RandomAccessFile's, a FileInputStream's): one per stream, sharing
/// its position, closing it. A mapped region is read into a buffer: exactly READ_ONLY's and PRIVATE's view of the file
/// as it was, where READ_WRITE's writes would have to reach the file, which no buffer does.
/// </summary>
public sealed class JavaFileChannel : IDisposable
{
    private static readonly System.Runtime.CompilerServices.ConditionalWeakTable<FileStream, JavaFileChannel> Channels = new();

    private readonly FileStream stream;
    private bool open = true;

    private JavaFileChannel(FileStream stream) => this.stream = stream;

    /// <summary>getChannel(): the stream's one channel.</summary>
    public static JavaFileChannel Of(FileStream stream) => Channels.GetValue(stream, s => new JavaFileChannel(s));

    /// <summary>FileChannel.MapMode.</summary>
    public sealed class MapMode
    {
        public static readonly MapMode ReadOnly = new("READ_ONLY");
        public static readonly MapMode ReadWrite = new("READ_WRITE");
        public static readonly MapMode Private = new("PRIVATE");

        private readonly string name;

        private MapMode(string name) => this.name = name;

        public override string ToString() => name;
    }

    public bool IsOpen() => open && stream.CanRead | stream.CanWrite;

    public long Size()
    {
        EnsureOpen();
        return stream.Length;
    }

    public long Position()
    {
        EnsureOpen();
        return stream.Position;
    }

    public JavaFileChannel Position(long newPosition)
    {
        EnsureOpen();
        if (newPosition < 0) throw new ArgumentException("newPosition < 0");
        stream.Position = newPosition;
        return this;
    }

    /// <summary>Reads into the buffer's remaining bytes from the channel's position: their count, -1 at the end.</summary>
    public int Read(JavaByteBuffer dst)
    {
        EnsureOpen();
        var bytes = new byte[dst.Remaining()];
        int n = stream.Read(bytes, 0, bytes.Length);
        if (n == 0 && bytes.Length > 0) return -1;
        dst.Put(bytes.AsSigned(), 0, n);
        return n;
    }

    /// <summary>Reads into the buffer's remaining bytes from a position of the file, the channel's own unchanged.</summary>
    public int Read(JavaByteBuffer dst, long position)
    {
        EnsureOpen();
        if (position < 0) throw new ArgumentException("Negative position");
        long saved = stream.Position;
        try
        {
            stream.Position = position;
            var bytes = new byte[dst.Remaining()];
            int n = stream.Read(bytes, 0, bytes.Length);
            if (n == 0 && bytes.Length > 0) return -1;
            dst.Put(bytes.AsSigned(), 0, n);
            return n;
        }
        finally
        {
            stream.Position = saved;
        }
    }

    /// <summary>FileChannel.map: the region's bytes, read-only for READ_ONLY; READ_WRITE is not supported.</summary>
    public JavaByteBuffer Map(MapMode mode, long position, long size)
    {
        EnsureOpen();
        if (position < 0 || size < 0 || size > int.MaxValue) throw new ArgumentException("position or size out of range");
        if (mode == MapMode.ReadWrite) throw new NotSupportedException("a READ_WRITE mapping of a file");
        if (mode == MapMode.ReadOnly && position + size > stream.Length)
        {
            throw new IOException("Channel not open for writing - cannot extend file to required size");
        }
        var bytes = new byte[size];
        long saved = stream.Position;
        try
        {
            stream.Position = position;
            stream.ReadAtLeast(bytes, bytes.Length, false);
        }
        finally
        {
            stream.Position = saved;
        }
        var buffer = JavaByteBuffer.Wrap(bytes.AsSigned());
        return mode == MapMode.ReadOnly ? buffer.AsReadOnlyBuffer() : buffer;
    }

    /// <summary>
    /// FileChannel.lock: the whole file, released when the channel closes. Where the platform has no file locks
    /// (macOS), none: Java's are advisory there too.
    /// </summary>
    public JavaFileChannel Lock()
    {
        EnsureOpen();
        try
        {
            stream.Lock(0, long.MaxValue);
        }
        catch (PlatformNotSupportedException)
        {
        }
        return this;
    }

    public void Dispose()
    {
        open = false;
        stream.Dispose();
    }

    private void EnsureOpen()
    {
        if (!IsOpen()) throw new ObjectDisposedException("FileChannel", "ClosedChannelException");
    }
}

/// <summary>
/// java.util.Properties: a dictionary of objects, strings in practice, read from Java's properties format (a stream
/// is ISO-8859-1 with \\u escapes, as Java's load(InputStream)), and its string lookups.
/// </summary>
public class JavaProperties : Dictionary<object, object>
{
    private readonly JavaProperties? defaults;

    public JavaProperties()
    {
    }

    public JavaProperties(JavaProperties? defaults) => this.defaults = defaults;

    public JavaProperties(int initialCapacity) : base(initialCapacity)
    {
    }

    // Properties redeclares Hashtable's members, which the translation calls by their Java names: the dictionary's
    public ICollection<KeyValuePair<object, object>> EntrySet() => this;

    public ISet<object> KeySet() => new HashSet<object>(Keys);

    public new ICollection<object> Values() => base.Values;

    public int Size() => Count;

    public bool IsEmpty() => Count == 0;

    public object? Get(object key) => TryGetValue(key, out var value) ? value : null;

    public object? GetOrDefault(object key, object? defaultValue) => TryGetValue(key, out var value) ? value : defaultValue;

    /// <summary>The previous value, or null.</summary>
    public object? Put(object key, object value)
    {
        TryGetValue(key, out var previous);
        this[key] = value;
        return previous;
    }

    /// <summary>Java's remove: the value it had, or null.</summary>
    public new object? Remove(object key) => base.Remove(key, out var previous) ? previous : null;

    public void PutAll(IDictionary<object, object> map)
    {
        foreach (var (key, value) in map) this[key] = value;
    }

    /// <summary>The value of a string key, else the defaults', else null; a value that is no string is none.</summary>
    public string? GetProperty(string key) =>
        TryGetValue(key, out var value) && value is string s ? s : defaults?.GetProperty(key);

    public string? GetProperty(string key, string? defaultValue) => GetProperty(key) ?? defaultValue;

    /// <summary>The previous value, or null.</summary>
    public object? SetProperty(string key, string value)
    {
        TryGetValue(key, out var previous);
        this[key] = value;
        return previous;
    }

    /// <summary>The string keys of string values, the defaults' too.</summary>
    public ISet<string> StringPropertyNames()
    {
        var names = defaults?.StringPropertyNames() ?? new HashSet<string>();
        foreach (var (key, value) in this)
        {
            if (key is string k && value is string) names.Add(k);
        }
        return names;
    }

    public void Load(Stream input) => Load(new StreamReader(input, Encoding.Latin1, false));

    public void Load(TextReader reader)
    {
        string? line;
        var logical = new StringBuilder();
        bool continued = false;
        while ((line = reader.ReadLine()) != null)
        {
            string trimmed = line.TrimStart(' ', '\t', '\f');
            if (!continued)
            {
                if (trimmed.Length == 0 || trimmed[0] == '#' || trimmed[0] == '!') continue;
                logical.Clear();
            }
            // an odd number of backslashes at the end continues the line, its next one's leading white space dropped
            int backslashes = 0;
            for (int i = trimmed.Length - 1; i >= 0 && trimmed[i] == '\\'; i--) backslashes++;
            continued = backslashes % 2 == 1;
            logical.Append(continued ? trimmed[..^1] : trimmed);
            if (!continued) Add(logical.ToString());
        }
        if (continued) Add(logical.ToString());
    }

    private void Add(string line)
    {
        int i = 0;
        var key = new StringBuilder();
        // the key: up to an unescaped '=', ':' or white space
        while (i < line.Length && line[i] is not ('=' or ':' or ' ' or '\t' or '\f'))
        {
            i = Unescape(line, i, key);
        }
        while (i < line.Length && line[i] is ' ' or '\t' or '\f') i++;
        if (i < line.Length && line[i] is '=' or ':') i++;
        while (i < line.Length && line[i] is ' ' or '\t' or '\f') i++;
        var value = new StringBuilder();
        while (i < line.Length) i = Unescape(line, i, value);
        this[key.ToString()] = value.ToString();
    }

    /// <summary>One character at <paramref name="i"/>, a backslash escape resolved; the index after it.</summary>
    private static int Unescape(string line, int i, StringBuilder into)
    {
        char c = line[i++];
        if (c != '\\' || i >= line.Length)
        {
            into.Append(c);
            return i;
        }
        c = line[i++];
        switch (c)
        {
            case 't': into.Append('\t'); break;
            case 'n': into.Append('\n'); break;
            case 'r': into.Append('\r'); break;
            case 'f': into.Append('\f'); break;
            case 'u':
                if (i + 4 > line.Length) throw new ArgumentException("Malformed \\uxxxx encoding.");
                into.Append((char) Convert.ToInt32(line.Substring(i, 4), 16));
                i += 4;
                break;
            default: into.Append(c); break;
        }
        return i;
    }
}

/// <summary>java.util.logging.Level: a name and Java's value.</summary>
public sealed class JavaJulLevel
{
    public static readonly JavaJulLevel Off = new("OFF", int.MaxValue);
    public static readonly JavaJulLevel Severe = new("SEVERE", 1000);
    public static readonly JavaJulLevel Warning = new("WARNING", 900);
    public static readonly JavaJulLevel Info = new("INFO", 800);
    public static readonly JavaJulLevel Config = new("CONFIG", 700);
    public static readonly JavaJulLevel Fine = new("FINE", 500);
    public static readonly JavaJulLevel Finer = new("FINER", 400);
    public static readonly JavaJulLevel Finest = new("FINEST", 300);
    public static readonly JavaJulLevel All = new("ALL", int.MinValue);

    private readonly string name;
    private readonly int value;

    private JavaJulLevel(string name, int value)
    {
        this.name = name;
        this.value = value;
    }

    public string GetName() => name;

    public int IntValue() => value;

    public override string ToString() => name;
}

/// <summary>
/// java.util.logging.Logger, one per name: a record at its level or above (INFO by default, as the root logger's)
/// goes to standard error as "LEVEL: message", where Java's console handler adds a line of time and source first.
/// </summary>
public sealed class JavaJulLogger
{
    private static readonly System.Collections.Concurrent.ConcurrentDictionary<string, JavaJulLogger> Loggers = new();

    private readonly string name;
    private JavaJulLevel? level;

    private JavaJulLogger(string name) => this.name = name;

    public static JavaJulLogger GetLogger(string name) => Loggers.GetOrAdd(name, n => new JavaJulLogger(n));

    public static JavaJulLogger GetGlobal() => GetLogger("global");

    public string GetName() => name;

    public JavaJulLevel? GetLevel() => level;

    public void SetLevel(JavaJulLevel? newLevel) => level = newLevel;

    public bool IsLoggable(JavaJulLevel l) =>
        l.IntValue() >= (level ?? JavaJulLevel.Info).IntValue() && (level ?? JavaJulLevel.Info) != JavaJulLevel.Off;

    public void Log(JavaJulLevel l, string? message)
    {
        if (IsLoggable(l)) Console.Error.WriteLine(l.GetName() + ": " + message);
    }

    public void Log(JavaJulLevel l, string? message, Exception? thrown)
    {
        if (!IsLoggable(l)) return;
        Console.Error.WriteLine(l.GetName() + ": " + message);
        if (thrown != null) Console.Error.WriteLine(thrown);
    }

    public void Log(JavaJulLevel l, Func<string> message)
    {
        if (IsLoggable(l)) Log(l, message());
    }

    public void Severe(string? message) => Log(JavaJulLevel.Severe, message);

    public void Warning(string? message) => Log(JavaJulLevel.Warning, message);

    public void Info(string? message) => Log(JavaJulLevel.Info, message);

    public void Config(string? message) => Log(JavaJulLevel.Config, message);

    public void Fine(string? message) => Log(JavaJulLevel.Fine, message);

    public void Finer(string? message) => Log(JavaJulLevel.Finer, message);

    public void Finest(string? message) => Log(JavaJulLevel.Finest, message);

    public void Severe(Func<string> message) => Log(JavaJulLevel.Severe, message);

    public void Warning(Func<string> message) => Log(JavaJulLevel.Warning, message);

    public void Info(Func<string> message) => Log(JavaJulLevel.Info, message);

    public void Fine(Func<string> message) => Log(JavaJulLevel.Fine, message);

    public void Finer(Func<string> message) => Log(JavaJulLevel.Finer, message);

    public void Finest(Func<string> message) => Log(JavaJulLevel.Finest, message);

    /// <summary>A method's entry, at FINER: "ENTRY" and its parameters.</summary>
    public void Entering(string? sourceClass, string? sourceMethod) => Log(JavaJulLevel.Finer, "ENTRY");

    public void Entering(string? sourceClass, string? sourceMethod, object? param) =>
        Log(JavaJulLevel.Finer, "ENTRY " + param);

    public void Entering(string? sourceClass, string? sourceMethod, object?[]? parameters) =>
        Log(JavaJulLevel.Finer, "ENTRY" + (parameters == null ? "" : " " + string.Join(" ", parameters)));

    /// <summary>A method's return, at FINER: "RETURN" and its result.</summary>
    public void Exiting(string? sourceClass, string? sourceMethod) => Log(JavaJulLevel.Finer, "RETURN");

    public void Exiting(string? sourceClass, string? sourceMethod, object? result) =>
        Log(JavaJulLevel.Finer, "RETURN " + result);
}

/// <summary>java.util.regex.Matcher: a Regex applied to an input, step by step.</summary>
public class JavaMatcher
{
    private readonly Regex regex;
    private readonly string input;
    private Match? match;

    private Match Current => match ?? throw new InvalidOperationException("no match");

    public JavaMatcher(Regex regex, string input)
    {
        this.regex = regex;
        this.input = input;
    }

    public bool Find()
    {
        match = match == null ? regex.Match(input) : match.NextMatch();
        return match.Success;
    }

    public bool Matches()
    {
        // \z: .NET's $, as Java's, also matches before a final newline, which matches() does not
        match = Regex.Match(input, "^(?:" + regex + ")\\z", regex.Options);
        return match.Success;
    }

    public bool LookingAt()
    {
        match = Regex.Match(input, "^(?:" + regex + ")", regex.Options);
        return match.Success;
    }

    public string Group() => Current.Value;

    public string? Group(int group) => Current.Groups[group].Success ? Current.Groups[group].Value : null;

    public string? Group(string name) => Current.Groups[name].Success ? Current.Groups[name].Value : null;

    public int GroupCount() => regex.GetGroupNumbers().Length - 1;

    public int Start() => Current.Index;

    public int End() => Current.Index + Current.Length;

    public string ReplaceAll(string replacement) => regex.Replace(input, m => Expand(m, replacement));

    public string ReplaceFirst(string replacement) => regex.Replace(input, m => Expand(m, replacement), 1);

    private int appendPosition;

    /// <summary>Appends the input up to the match and the replacement, in Java's syntax: $n, ${name}, \c.</summary>
    public JavaMatcher AppendReplacement(StringBuilder sb, string replacement)
    {
        sb.Append(input, appendPosition, Current.Index - appendPosition).Append(Expand(Current, replacement));
        appendPosition = Current.Index + Current.Length;
        return this;
    }

    /// <summary>A replacement in Java's syntax for a match: $n and ${name} are groups, \c is c.</summary>
    internal static string Expand(Match match, string replacement)
    {
        var sb = new StringBuilder();
        for (int i = 0; i < replacement.Length; i++)
        {
            char c = replacement[i];
            if (c == '\\' && i + 1 < replacement.Length)
            {
                sb.Append(replacement[++i]);
            }
            else if (c == '$' && i + 1 < replacement.Length && replacement[i + 1] == '{')
            {
                int close = replacement.IndexOf('}', i);
                sb.Append(match.Groups[replacement.Substring(i + 2, close - i - 2)].Value);
                i = close;
            }
            else if (c == '$' && i + 1 < replacement.Length && char.IsDigit(replacement[i + 1]))
            {
                sb.Append(match.Groups[replacement[++i] - '0'].Value);
            }
            else
            {
                sb.Append(c);
            }
        }
        return sb.ToString();
    }

    public StringBuilder AppendTail(StringBuilder sb) => sb.Append(input, appendPosition, input.Length - appendPosition);

    /// <summary>A literal replacement: \ and $ escaped.</summary>
    public static string QuoteReplacement(string s) => s.Replace("\\", "\\\\").Replace("$", "\\$");
}

/// <summary>UUID's name-based factory: a version 3 (MD5) UUID, as Java computes it.</summary>
public static class JavaUuid
{
    public static Guid NameUuidFromBytes(JavaByte[] name)
    {
        byte[] hash = MD5.HashData(name.AsUnsigned());
        hash[6] = (byte) ((hash[6] & 0x0f) | 0x30);
        hash[8] = (byte) ((hash[8] & 0x3f) | 0x80);
        return new Guid(hash, bigEndian: true);
    }
}

/// <summary>
/// java.security.MessageDigest on an IncrementalHash: Java's algorithm names, updates by byte, array or part of one,
/// digest that resets, as Java's does; isEqual in time that does not depend on where the digests differ. A provider is
/// not chosen: .NET's own algorithms.
/// </summary>
public class JavaMessageDigest : ICloneable
{
    private readonly string algorithm;
    private readonly HashAlgorithmName name;
    private IncrementalHash hash;

    private JavaMessageDigest(string algorithm, HashAlgorithmName name)
    {
        this.algorithm = algorithm;
        this.name = name;
        hash = IncrementalHash.CreateHash(name);
    }

    public static JavaMessageDigest GetInstance(string algorithm)
    {
        HashAlgorithmName name = algorithm.ToUpperInvariant() switch
        {
            "SHA-256" or "SHA256" => HashAlgorithmName.SHA256,
            "SHA-384" or "SHA384" => HashAlgorithmName.SHA384,
            "SHA-512" or "SHA512" => HashAlgorithmName.SHA512,
            "SHA-1" or "SHA1" or "SHA" => HashAlgorithmName.SHA1,
            "MD5" => HashAlgorithmName.MD5,
            "SHA3-256" => HashAlgorithmName.SHA3_256,
            "SHA3-384" => HashAlgorithmName.SHA3_384,
            "SHA3-512" => HashAlgorithmName.SHA3_512,
            _ => throw new JavaNoSuchAlgorithmException(algorithm + " MessageDigest not available"),
        };
        return new JavaMessageDigest(algorithm, name);
    }

    public static JavaMessageDigest GetInstance(string algorithm, object? provider) => GetInstance(algorithm);

    public string GetAlgorithm() => algorithm;

    public int GetDigestLength() => hash.HashLengthInBytes;

    public void Update(JavaByte input) => hash.AppendData(new[] { unchecked((byte) input) });

    public void Update(JavaByte[] input) => hash.AppendData((byte[]) (object) input);

    public void Update(JavaByte[] input, int offset, int len) => hash.AppendData((byte[]) (object) input, offset, len);

    public JavaByte[] Digest() => (JavaByte[]) (object) hash.GetHashAndReset();

    public JavaByte[] Digest(JavaByte[] input)
    {
        Update(input);
        return Digest();
    }

    /// <summary>digest(buf, offset, len): the digest into buf; its length.</summary>
    public int Digest(JavaByte[] buf, int offset, int len)
    {
        var d = hash.GetHashAndReset();
        if (len < d.Length) throw new CryptographicException("partial digests not returned");
        Array.Copy((JavaByte[]) (object) d, 0, buf, offset, d.Length);
        return d.Length;
    }

    public void Reset()
    {
        hash.Dispose();
        hash = IncrementalHash.CreateHash(name);
    }

    public static bool IsEqual(JavaByte[]? a, JavaByte[]? b)
    {
        if (ReferenceEquals(a, b)) return true;
        if (a == null || b == null) return false;
        return CryptographicOperations.FixedTimeEquals((byte[]) (object) a, (byte[]) (object) b);
    }

    public object Clone()
    {
        var copy = (JavaMessageDigest) MemberwiseClone();
        copy.hash = hash.Clone();
        return copy;
    }

    public override string ToString() => algorithm + " Message Digest from .NET";
}

/// <summary>
/// java.util.StringTokenizer: the tokens between delimiter chars (by default space, tab, newline, carriage return,
/// form feed), and the delimiters themselves as tokens with returnDelims; nextToken(delim) changes the set.
/// </summary>
/// <summary>
/// java.util.StringJoiner: the added values joined by the delimiter between the prefix and the suffix; the empty value
/// (prefix + suffix unless set) where none was added; a null value is "null", as Java's.
/// </summary>
public sealed class JavaStringJoiner
{
    private readonly string prefix;
    private readonly string delimiter;
    private readonly string suffix;
    private StringBuilder? value;
    private string? emptyValue;

    public JavaStringJoiner(string delimiter) : this(delimiter, "", "") { }

    public JavaStringJoiner(string delimiter, string prefix, string suffix)
    {
        this.delimiter = delimiter ?? throw new NullReferenceException("The delimiter must not be null");
        this.prefix = prefix ?? throw new NullReferenceException("The prefix must not be null");
        this.suffix = suffix ?? throw new NullReferenceException("The suffix must not be null");
    }

    public JavaStringJoiner SetEmptyValue(string emptyValue)
    {
        this.emptyValue = emptyValue ?? throw new NullReferenceException("The empty value must not be null");
        return this;
    }

    public JavaStringJoiner Add(object? newElement)
    {
        if (value == null) value = new StringBuilder(prefix);
        else value.Append(delimiter);
        value.Append(newElement?.ToString() ?? "null");
        return this;
    }

    /// <summary>StringJoiner.merge: the other's values, without its prefix and suffix, as one added value.</summary>
    public JavaStringJoiner Merge(JavaStringJoiner other)
    {
        if (other.value == null) return this;
        string content = other.value.ToString(other.prefix.Length, other.value.Length - other.prefix.Length);
        if (value == null) value = new StringBuilder(prefix);
        else value.Append(delimiter);
        value.Append(content);
        return this;
    }

    public int Length() => value == null ? (emptyValue ?? prefix + suffix).Length : value.Length + suffix.Length;

    public override string ToString() => value == null ? emptyValue ?? prefix + suffix : value + suffix;
}

public class JavaStringTokenizer : IJavaEnumeration<object>
{
    private readonly string str;
    private string delimiters;
    private readonly bool returnDelims;
    private int position;

    public JavaStringTokenizer(string str, string delim = " \t\n\r\f", bool returnDelims = false)
    {
        this.str = str ?? throw new NullReferenceException();
        delimiters = delim;
        this.returnDelims = returnDelims;
    }

    private bool IsDelimiter(char c) => delimiters != null && delimiters.IndexOf(c) >= 0;

    private int SkipDelimiters(int at)
    {
        if (returnDelims) return at;
        while (at < str.Length && IsDelimiter(str[at])) at++;
        return at;
    }

    private int ScanToken(int at)
    {
        int start = at;
        while (at < str.Length && !IsDelimiter(str[at])) at++;
        if (returnDelims && at == start && at < str.Length) at++;
        return at;
    }

    public bool HasMoreTokens() => SkipDelimiters(position) < str.Length;

    public string NextToken()
    {
        position = SkipDelimiters(position);
        if (position >= str.Length) throw new InvalidOperationException("no more tokens"); // NoSuchElementException
        int start = position;
        position = ScanToken(position);
        return str.Substring(start, position - start);
    }

    public string NextToken(string delim)
    {
        delimiters = delim;
        return NextToken();
    }

    public int CountTokens()
    {
        int count = 0;
        for (int at = SkipDelimiters(position); at < str.Length; at = SkipDelimiters(ScanToken(at))) count++;
        return count;
    }

    public bool HasMoreElements() => HasMoreTokens();

    public object NextElement() => NextToken();
}

/// <summary>java.util.Enumeration, which a class of the program implements too (iText's TernaryTreeIterator).</summary>
public interface IJavaEnumeration<out T>
{
    bool HasMoreElements();

    T NextElement();
}

/// <summary>java.util.Enumeration over a C# enumerable.</summary>
public class JavaEnumeration<T> : IJavaEnumeration<T>
{
    private readonly IEnumerator<T> enumerator;
    private bool hasPeeked;
    private bool peeked;

    public JavaEnumeration(IEnumerable<T> source) => enumerator = source.GetEnumerator();

    public bool HasMoreElements()
    {
        if (!hasPeeked)
        {
            peeked = enumerator.MoveNext();
            hasPeeked = true;
        }
        return peeked;
    }

    public T NextElement()
    {
        if (!HasMoreElements()) throw new InvalidOperationException("no more elements");
        hasPeeked = false;
        return enumerator.Current;
    }
}

/// <summary>java.util.zip.ZipEntry: an entry of an archive being read, or one to write.</summary>
public class JavaZipEntry
{
    internal readonly ZipArchiveEntry? Entry;
    private readonly string name;
    internal DateTimeOffset? Time;

    public JavaZipEntry(string name) => this.name = name;

    internal JavaZipEntry(ZipArchiveEntry entry)
    {
        Entry = entry;
        name = entry.FullName;
    }

    public string GetName() => name;

    public bool IsDirectory() => name.EndsWith("/");

    public long GetSize() => Entry?.Length ?? -1;

    public long GetCompressedSize() => Entry?.CompressedLength ?? -1;

    public long GetTime() => (Time ?? Entry?.LastWriteTime)?.ToUnixTimeMilliseconds() ?? -1;

    public void SetTime(long time) => Time = DateTimeOffset.FromUnixTimeMilliseconds(time);

    public override string ToString() => name;
}

/// <summary>java.util.zip.ZipFile: an archive opened for reading.</summary>
public class JavaZipFile : IDisposable
{
    protected readonly ZipArchive Archive;

    public JavaZipFile(string path) => Archive = ZipFile.OpenRead(path);

    /// <summary>ZipFile(name, charset): the entries' names in that encoding.</summary>
    public JavaZipFile(string path, Encoding names) => Archive = ZipFile.Open(path, ZipArchiveMode.Read, names);

    public JavaZipFile(JavaFile file) : this(file.GetPath())
    {
    }

    public JavaEnumeration<JavaZipEntry> Entries() =>
        new JavaEnumeration<JavaZipEntry>(Archive.Entries.Select(e => new JavaZipEntry(e)).ToList());

    public JavaZipEntry? GetEntry(string name) => Archive.GetEntry(name) is { } e ? new JavaZipEntry(e) : null;

    public Stream? GetInputStream(JavaZipEntry entry) =>
        (entry.Entry ?? Archive.GetEntry(entry.GetName()))?.Open();

    public int Size() => Archive.Entries.Count;

    public void Close() => Archive.Dispose();

    public void Dispose() => Archive.Dispose();
}

/// <summary>java.util.jar.JarFile: a zip archive with a manifest.</summary>
public class JavaJarFile : JavaZipFile
{
    public const string ManifestName = "META-INF/MANIFEST.MF";

    public JavaJarFile(string path) : base(path)
    {
    }

    public JavaJarFile(JavaFile file) : base(file)
    {
    }

    public JavaManifest? GetManifest()
    {
        var entry = Archive.GetEntry(ManifestName);
        if (entry == null) return null;
        using var stream = entry.Open();
        return new JavaManifest(stream);
    }
}

/// <summary>java.util.jar.Manifest: its bytes, read and written as they are.</summary>
public class JavaManifest
{
    private readonly byte[] bytes;

    public JavaManifest() => bytes = Encoding.UTF8.GetBytes("Manifest-Version: 1.0\r\n\r\n");

    public JavaManifest(Stream input)
    {
        using var memory = new MemoryStream();
        input.CopyTo(memory);
        bytes = memory.ToArray();
    }

    public void Write(Stream output) => output.Write(bytes, 0, bytes.Length);
}

/// <summary>java.util.zip.ZipOutputStream: an archive written entry by entry.</summary>
public class JavaZipOutputStream : Stream
{
    /// <summary>Java's compression methods: STORED, without compression, and DEFLATED, the default.</summary>
    public const int STORED = 0;
    public const int DEFLATED = 8;

    private readonly ZipArchive archive;
    private Stream? current;
    private int method = DEFLATED;
    private int level = -1;

    public JavaZipOutputStream(Stream output) => archive = new ZipArchive(output, ZipArchiveMode.Create);

    /// <summary>ZipOutputStream(out, charset): the entries' names in that encoding.</summary>
    public JavaZipOutputStream(Stream output, Encoding names) =>
        archive = new ZipArchive(output, ZipArchiveMode.Create, false, names);

    /// <summary>The method of the entries that follow: STORED or DEFLATED.</summary>
    public void SetMethod(int method)
    {
        if (method != STORED && method != DEFLATED) throw new ArgumentException("invalid compression method");
        this.method = method;
    }

    /// <summary>The deflate level, 0 to 9 or -1 for the default, as .NET's nearest CompressionLevel.</summary>
    public void SetLevel(int level)
    {
        if (level < -1 || level > 9) throw new ArgumentException("invalid compression level");
        this.level = level;
    }

    private System.IO.Compression.CompressionLevel Compression => method == STORED || level == 0
        ? System.IO.Compression.CompressionLevel.NoCompression
        : level == -1 ? System.IO.Compression.CompressionLevel.Optimal
        : level <= 3 ? System.IO.Compression.CompressionLevel.Fastest
        : level == 9 ? System.IO.Compression.CompressionLevel.SmallestSize
        : System.IO.Compression.CompressionLevel.Optimal;

    public void PutNextEntry(JavaZipEntry entry)
    {
        CloseEntry();
        var created = archive.CreateEntry(entry.GetName(), Compression);
        if (entry.Time is { } time) created.LastWriteTime = time;
        current = created.Open();
    }

    public void CloseEntry()
    {
        current?.Dispose();
        current = null;
    }

#if !MADDI_UNSIGNED_BYTES
    public void Write(sbyte[] buffer, int offset, int count) => Write(buffer.AsUnsigned(), offset, count);
#endif

    public override void Write(byte[] buffer, int offset, int count) => Current.Write(buffer, offset, count);

    public override void WriteByte(byte value) => Current.WriteByte(value);

    private Stream Current => current ?? throw new InvalidOperationException("no current entry");

    public override void Flush() => current?.Flush();

    public void Close() => Dispose();

    protected override void Dispose(bool disposing)
    {
        if (disposing)
        {
            CloseEntry();
            archive.Dispose();
        }
        base.Dispose(disposing);
    }

    public override bool CanRead => false;
    public override bool CanSeek => false;
    public override bool CanWrite => true;
    public override long Length => throw new NotSupportedException();

    public override long Position
    {
        get => throw new NotSupportedException();
        set => throw new NotSupportedException();
    }

    public override int Read(byte[] buffer, int offset, int count) => throw new NotSupportedException();
    public override long Seek(long offset, SeekOrigin origin) => throw new NotSupportedException();
    public override void SetLength(long value) => throw new NotSupportedException();
}

/// <summary>AbstractMap.SimpleEntry: a key and a value, as a class that the program's classes may extend.</summary>
public class JavaEntry<K, V>
{
    public K Key { get; }
    public V Value { get; private set; }

    public JavaEntry(K key, V value)
    {
        Key = key;
        Value = value;
    }

    public JavaEntry(KeyValuePair<K, V> entry) : this(entry.Key, entry.Value)
    {
    }

    public K GetKey() => Key;

    public V GetValue() => Value;

    public V SetValue(V value)
    {
        var old = Value;
        Value = value;
        return old;
    }

    public static implicit operator KeyValuePair<K, V>(JavaEntry<K, V> e) => new KeyValuePair<K, V>(e.Key, e.Value);

    /// <summary>Into a KeyValuePair? that a null reaches (higherEntry of none): null stays null.</summary>
    public static implicit operator KeyValuePair<K, V>?(JavaEntry<K, V>? e) =>
        e == null ? null : new KeyValuePair<K, V>(e.Key, e.Value);

    public override bool Equals(object? o) =>
        o is JavaEntry<K, V> e && Equals(Key, e.Key) && Equals(Value, e.Value);

    public override int GetHashCode() => (Key?.GetHashCode() ?? 0) ^ (Value?.GetHashCode() ?? 0);

    public override string ToString() => Key + "=" + Value;
}

/// <summary>
/// java.util.ArrayList as the base of a class of the program: C#'s List has no virtual methods, so a subclass could
/// not override add or remove. Java's methods are virtual here, under the names the translation calls them by. It is
/// a List, but a call through a List-typed reference reaches List's method, not the subclass's override.
/// </summary>
/// <summary>
/// java.lang.Number as a base class: Java's abstract values, and C#'s IConvertible on them, as a boxed number is one, so
/// that Convert.ToInt32(n) reads a Number of the program as it does an Integer.
/// </summary>
public abstract class JavaNumber : IConvertible
{
    public abstract int IntValue();

    public abstract long LongValue();

    public abstract float FloatValue();

    public abstract double DoubleValue();

    public virtual short ShortValue() => (short) IntValue();

    public virtual JavaByte ByteValue() => unchecked((JavaByte) IntValue());

    TypeCode IConvertible.GetTypeCode() => TypeCode.Object;

    bool IConvertible.ToBoolean(IFormatProvider? provider) => LongValue() != 0;

    char IConvertible.ToChar(IFormatProvider? provider) => (char) IntValue();

    sbyte IConvertible.ToSByte(IFormatProvider? provider) => unchecked((sbyte) ByteValue());

    byte IConvertible.ToByte(IFormatProvider? provider) => (byte) IntValue();

    short IConvertible.ToInt16(IFormatProvider? provider) => ShortValue();

    ushort IConvertible.ToUInt16(IFormatProvider? provider) => (ushort) IntValue();

    int IConvertible.ToInt32(IFormatProvider? provider) => IntValue();

    uint IConvertible.ToUInt32(IFormatProvider? provider) => (uint) LongValue();

    long IConvertible.ToInt64(IFormatProvider? provider) => LongValue();

    ulong IConvertible.ToUInt64(IFormatProvider? provider) => (ulong) LongValue();

    float IConvertible.ToSingle(IFormatProvider? provider) => FloatValue();

    double IConvertible.ToDouble(IFormatProvider? provider) => DoubleValue();

    decimal IConvertible.ToDecimal(IFormatProvider? provider) => (decimal) DoubleValue();

    DateTime IConvertible.ToDateTime(IFormatProvider? provider) => throw new InvalidCastException("Number to DateTime");

    string IConvertible.ToString(IFormatProvider? provider) => ToString() ?? "";

    object IConvertible.ToType(Type conversionType, IFormatProvider? provider) =>
        Convert.ChangeType(DoubleValue(), conversionType, provider);
}

/// <summary>
/// java.util.AbstractCollection as a base class: C#'s ICollection has no virtual methods, so a class extending
/// AbstractCollection extends this, whose Java methods are abstract (Iterator, Size) or virtual, as AbstractCollection
/// has them, and which is C#'s ICollection on them (iText kernel's PdfDictionaryValues).
/// </summary>
public abstract class JavaCollection<E> : ICollection<E>, IReadOnlyCollection<E>
{
    public abstract IJavaIterator<E> Iterator();

    public abstract int Size();

    public virtual bool IsEmpty() => Size() == 0;

    public virtual bool Contains(object o)
    {
        var it = Iterator();
        while (it.HasNext())
            if (Equals(it.Next(), o)) return true;
        return false;
    }

    public virtual bool Add(E e) => throw new NotSupportedException("add");

    public virtual bool Remove(object o)
    {
        var it = Iterator();
        while (it.HasNext())
        {
            if (!Equals(it.Next(), o)) continue;
            it.Remove();
            return true;
        }
        return false;
    }

    public virtual void Clear()
    {
        var it = Iterator();
        while (it.HasNext())
        {
            it.Next();
            it.Remove();
        }
    }

    public virtual bool ContainsAll(System.Collections.IEnumerable c) => c.Cast<object>().All(Contains);

    public virtual bool AddAll(ICollection<E> c)
    {
        var changed = false;
        foreach (var e in c) changed |= Add(e);
        return changed;
    }

    public virtual bool RemoveAll(System.Collections.IEnumerable c)
    {
        var changed = false;
        foreach (var o in c) changed |= Remove(o!);
        return changed;
    }

    public virtual bool RetainAll(System.Collections.IEnumerable c)
    {
        var keep = c.Cast<object?>().ToList();
        var changed = false;
        var it = Iterator();
        while (it.HasNext())
        {
            if (keep.Contains(it.Next())) continue;
            it.Remove();
            changed = true;
        }
        return changed;
    }

    public virtual object[] ToArray() => this.Select(e => (object) e!).ToArray();

    public IEnumerator<E> GetEnumerator() => Iterator().AsEnumerator();

    System.Collections.IEnumerator System.Collections.IEnumerable.GetEnumerator() => GetEnumerator();

    int ICollection<E>.Count => Size();

    int IReadOnlyCollection<E>.Count => Size();

    bool ICollection<E>.IsReadOnly => false;

    void ICollection<E>.Add(E item) => Add(item);

    bool ICollection<E>.Contains(E item) => Contains(item!);

    bool ICollection<E>.Remove(E item) => Remove(item!);

    void ICollection<E>.CopyTo(E[] array, int arrayIndex)
    {
        foreach (var e in this) array[arrayIndex++] = e;
    }
}

/// <summary>
/// java.util.AbstractSet as a base class: C#'s ISet has no virtual methods, so a class extending AbstractSet extends
/// this, whose Java methods are abstract (Iterator, Size) or virtual, as AbstractSet and AbstractCollection have
/// them (JavaCollection), and which is C#'s ISet on them.
/// </summary>
public abstract class JavaSet<E> : JavaCollection<E>, ISet<E>
{
    bool ISet<E>.Add(E item) => Add(item);

    void ISet<E>.UnionWith(IEnumerable<E> other)
    {
        foreach (var e in other) Add(e);
    }

    void ISet<E>.IntersectWith(IEnumerable<E> other)
    {
        var keep = new HashSet<E>(other);
        var it = Iterator();
        while (it.HasNext())
            if (!keep.Contains(it.Next())) it.Remove();
    }

    void ISet<E>.ExceptWith(IEnumerable<E> other)
    {
        foreach (var e in other) Remove(e!);
    }

    void ISet<E>.SymmetricExceptWith(IEnumerable<E> other)
    {
        foreach (var e in new HashSet<E>(other))
            if (!Remove(e!)) Add(e);
    }

    bool ISet<E>.IsSubsetOf(IEnumerable<E> other) => new HashSet<E>(this).IsSubsetOf(other);

    bool ISet<E>.IsSupersetOf(IEnumerable<E> other) => new HashSet<E>(this).IsSupersetOf(other);

    bool ISet<E>.IsProperSubsetOf(IEnumerable<E> other) => new HashSet<E>(this).IsProperSubsetOf(other);

    bool ISet<E>.IsProperSupersetOf(IEnumerable<E> other) => new HashSet<E>(this).IsProperSupersetOf(other);

    bool ISet<E>.Overlaps(IEnumerable<E> other) => other.Any(e => Contains(e!));

    bool ISet<E>.SetEquals(IEnumerable<E> other) => new HashSet<E>(this).SetEquals(other);
}

/// <summary>
/// java.util.AbstractMap: a subclass gives its entries (JavaEntrySet, Java's entrySet), and Put when it is modifiable;
/// get, containsKey, remove, size and clear are the entries', virtual as Java's. An IDictionary on them.
/// </summary>
public abstract class JavaMap<K, V> : IDictionary<K, V>, IReadOnlyDictionary<K, V>
{
    public abstract ISet<KeyValuePair<K, V>> JavaEntrySet();

    public virtual V Put(K key, V value) => throw new NotSupportedException("put");

    public virtual V? Get(object? key)
    {
        foreach (var e in JavaEntrySet())
            if (Equals(e.Key, key)) return e.Value;
        return default;
    }

    public virtual bool ContainsKey(object? key) => JavaEntrySet().Any(e => Equals(e.Key, key));

    public virtual bool ContainsValue(object? value) => JavaEntrySet().Any(e => Equals(e.Value, value));

    /// <summary>The value the key had, removed through the entries' iterator, as Java's.</summary>
    public virtual V? Remove(object? key)
    {
        var entries = JavaEntrySet();
        foreach (var e in entries)
        {
            if (!Equals(e.Key, key)) continue;
            entries.Remove(e);
            return e.Value;
        }
        return default;
    }

    public virtual int Size() => JavaEntrySet().Count;

    public virtual bool IsEmpty() => Size() == 0;

    public virtual void Clear() => JavaEntrySet().Clear();

    public V this[K key]
    {
        get => ContainsKey(key) ? Get(key)! : throw new KeyNotFoundException(key?.ToString());
        set => Put(key, value);
    }

    public ICollection<K> Keys => JavaEntrySet().Select(e => e.Key).ToList();

    public ICollection<V> Values => JavaEntrySet().Select(e => e.Value).ToList();

    IEnumerable<K> IReadOnlyDictionary<K, V>.Keys => Keys;

    IEnumerable<V> IReadOnlyDictionary<K, V>.Values => Values;

    public int Count => Size();

    bool ICollection<KeyValuePair<K, V>>.IsReadOnly => false;

    void IDictionary<K, V>.Add(K key, V value)
    {
        if (ContainsKey(key)) throw new ArgumentException("An item with the same key has already been added.");
        Put(key, value);
    }

    void ICollection<KeyValuePair<K, V>>.Add(KeyValuePair<K, V> item) => ((IDictionary<K, V>)this).Add(item.Key, item.Value);

    bool IDictionary<K, V>.ContainsKey(K key) => ContainsKey(key);

    bool IReadOnlyDictionary<K, V>.ContainsKey(K key) => ContainsKey(key);

    bool IDictionary<K, V>.Remove(K key)
    {
        if (!ContainsKey(key)) return false;
        Remove(key);
        return true;
    }

    bool ICollection<KeyValuePair<K, V>>.Remove(KeyValuePair<K, V> item) => JavaEntrySet().Remove(item);

    bool ICollection<KeyValuePair<K, V>>.Contains(KeyValuePair<K, V> item) => JavaEntrySet().Contains(item);

    public bool TryGetValue(K key, [System.Diagnostics.CodeAnalysis.MaybeNullWhen(false)] out V value)
    {
        foreach (var e in JavaEntrySet())
        {
            if (!Equals(e.Key, key)) continue;
            value = e.Value;
            return true;
        }
        value = default;
        return false;
    }

    void ICollection<KeyValuePair<K, V>>.CopyTo(KeyValuePair<K, V>[] array, int arrayIndex)
    {
        foreach (var e in JavaEntrySet()) array[arrayIndex++] = e;
    }

    public IEnumerator<KeyValuePair<K, V>> GetEnumerator() => JavaEntrySet().GetEnumerator();

    System.Collections.IEnumerator System.Collections.IEnumerable.GetEnumerator() => GetEnumerator();
}

/// <summary>
/// java.util.Stack: a list whose end is the top, as Java's is a Vector (get(i), add, an iteration from the bottom). An
/// empty one's pop and peek throw InvalidOperationException, as C#'s Stack does for Java's EmptyStackException.
/// </summary>
public class JavaStack<T> : List<T>
{
    public JavaStack()
    {
    }

    public JavaStack(IEnumerable<T> items) : base(items)
    {
    }

    public T Push(T item)
    {
        Add(item);
        return item;
    }

    public T Pop()
    {
        var top = Peek();
        RemoveAt(Count - 1);
        return top;
    }

    public T Peek() => Count == 0 ? throw new InvalidOperationException("Stack empty.") : this[Count - 1];

    /// <summary>The 1-based distance from the top of the topmost element equal to o, -1 if none.</summary>
    public int Search(object? o)
    {
        for (var i = Count - 1; i >= 0; i--)
            if (Equals(this[i], o)) return Count - i;
        return -1;
    }
}

public class JavaArrayList<E> : List<E>
{
    public JavaArrayList()
    {
    }

    public JavaArrayList(int capacity) : base(capacity)
    {
    }

    public JavaArrayList(IEnumerable<E> items) : base(items)
    {
    }

    public new virtual bool Add(E item)
    {
        base.Add(item);
        return true;
    }

    public virtual void Add(int index, E item) => Insert(index, item);

    public virtual bool AddAll(ICollection<E> items)
    {
        AddRange(items);
        return items.Count > 0;
    }

    public virtual bool AddAll(int index, ICollection<E> items)
    {
        InsertRange(index, items);
        return items.Count > 0;
    }

    /// <summary>removeAll and retainAll of a collection: what it contains, by Equals, as Java's contains.</summary>
    public virtual bool RemoveAll(System.Collections.IEnumerable c)
    {
        var those = c.Cast<object?>().ToList();
        return RemoveAll(e => those.Contains(e)) > 0;
    }

    public virtual bool RetainAll(System.Collections.IEnumerable c)
    {
        var those = c.Cast<object?>().ToList();
        return RemoveAll(e => !those.Contains(e)) > 0;
    }

    /// <summary>AbstractList.removeRange(from, to), which C#'s RemoveRange(index, count) is not, virtual as Java's.</summary>
    protected virtual void RemoveRangeTo(int fromIndex, int toIndex) => RemoveRange(fromIndex, toIndex - fromIndex);

    public virtual bool Remove(object? item) => item is E e && base.Remove(e);

    public virtual E Remove(int index)
    {
        var old = this[index];
        RemoveAt(index);
        return old;
    }

    /// <summary>
    /// List.remove(int) on a List: the removal itself, which base.RemoveAtAndGet of an override needs. The translation
    /// calls Remove(int) on a receiver of a subclass, to reach its override.
    /// </summary>
    public E RemoveAtAndGet(int index)
    {
        var old = this[index];
        RemoveAt(index);
        return old;
    }

    public virtual E Set(int index, E item)
    {
        var old = this[index];
        this[index] = item;
        return old;
    }

    public new virtual void Clear() => base.Clear();

    /// <summary>AbstractCollection.toString: "[a, b]", each element as String.valueOf.</summary>
    public override string ToString() => "[" + string.Join(", ", this.Select(e => JavaString.ValueOf(e))) + "]";

    /// <summary>ArrayList.clone: a shallow copy, an object as Java's is; an override may return its own type (covariant).</summary>
    public virtual object Clone() => new JavaArrayList<E>(this);
}

/// <summary>
/// A java.lang.ThreadLocal subclass's base: a ThreadLocal whose value starts, on each thread, as InitialValue gives it,
/// which the subclass overrides as Java's initialValue. The factory reaches the instance through a holder, as a
/// constructor's base call cannot name this; it runs at the first read, after the constructor.
/// </summary>
/// <summary>
/// java.util.EnumSet's factories that a HashSet has no counterpart of (iText sign's ValidatorContexts): of a first
/// element and an array of the rest, every constant of the enum, those another set has not.
/// </summary>
public static class JavaEnumSets
{
    public static HashSet<T> Of<T>(T first, params T[] rest)
    {
        var set = new HashSet<T> { first };
        set.UnionWith(rest);
        return set;
    }

    /// <summary>A first element C# declares nullable, as Java's may be: Java throws on null.</summary>
    public static HashSet<T> Of<T>(T? first, params T[] rest) where T : struct =>
        Of(first ?? throw new NullReferenceException(), rest);

    /// <summary>allOf: an enum's values, or a class's that C# declares for an enum with bodies, its static Values().</summary>
    public static HashSet<T> AllOf<T>()
    {
        if (typeof(T).IsEnum) return new HashSet<T>((T[]) Enum.GetValues(typeof(T)));
        var values = typeof(T).GetMethod("Values", BindingFlags.Public | BindingFlags.Static, Type.EmptyTypes)
                     ?? throw new ArgumentException(typeof(T) + " is no enum");
        return new HashSet<T>((T[]) values.Invoke(null, null)!);
    }

    public static HashSet<T> ComplementOf<T>(ISet<T> other)
    {
        var set = AllOf<T>();
        set.ExceptWith(other);
        return set;
    }
}

/// <summary>
/// java.lang.Runtime: the memory figures of the managed heap, and exec, a process of the command and its arguments,
/// its standard streams redirected (iText commons's SystemUtil).
/// </summary>
public sealed class JavaRuntime
{
    private static readonly JavaRuntime Instance = new();

    private JavaRuntime()
    {
    }

    public static JavaRuntime GetRuntime() => Instance;

    public int AvailableProcessors() => Environment.ProcessorCount;

    public long TotalMemory() => GC.GetGCMemoryInfo().TotalCommittedBytes;

    public long FreeMemory() => Math.Max(0, TotalMemory() - GC.GetTotalMemory(false));

    public long MaxMemory() => GC.GetGCMemoryInfo().TotalAvailableMemoryBytes;

    public void Gc() => GC.Collect();

    /// <summary>exec of a command line: split at white space, as Java's StringTokenizer does.</summary>
    public JavaProcess Exec(string command) =>
        Exec(command.Split((char[]?) null, StringSplitOptions.RemoveEmptyEntries));

    public JavaProcess Exec(string[] cmdarray) => Exec(cmdarray, null, null);

    public JavaProcess Exec(string[] cmdarray, string[]? envp) => Exec(cmdarray, envp, null);

    /// <summary>exec of the command and its arguments; envp, NAME=value, replaces the environment unless null.</summary>
    public JavaProcess Exec(string[] cmdarray, string[]? envp, JavaFile? dir)
    {
        var start = new System.Diagnostics.ProcessStartInfo(cmdarray[0])
        {
            RedirectStandardInput = true,
            RedirectStandardOutput = true,
            RedirectStandardError = true,
            UseShellExecute = false,
        };
        foreach (var argument in cmdarray.Skip(1)) start.ArgumentList.Add(argument);
        if (dir != null) start.WorkingDirectory = dir.GetPath();
        if (envp != null)
        {
            start.Environment.Clear();
            foreach (var entry in envp)
            {
                int eq = entry.IndexOf('=');
                if (eq > 0) start.Environment[entry[..eq]] = entry[(eq + 1)..];
            }
        }
        var process = System.Diagnostics.Process.Start(start)
                      ?? throw new IOException("Cannot run program \"" + cmdarray[0] + "\"");
        return new JavaProcess(process);
    }
}

/// <summary>java.lang.Process over System.Diagnostics.Process: its streams, waitFor, exitValue, destroy.</summary>
public sealed class JavaProcess
{
    private readonly System.Diagnostics.Process process;

    internal JavaProcess(System.Diagnostics.Process process) => this.process = process;

    /// <summary>The process's standard output, which Java calls its input stream.</summary>
    public Stream GetInputStream() => process.StandardOutput.BaseStream;

    public Stream GetErrorStream() => process.StandardError.BaseStream;

    public Stream GetOutputStream() => process.StandardInput.BaseStream;

    public int WaitFor()
    {
        process.WaitForExit();
        return process.ExitCode;
    }

    public bool WaitFor(long timeout, JavaTimeUnit unit) =>
        process.WaitForExit(TimeSpan.FromMilliseconds(unit.ToMillis(timeout)));

    public int ExitValue() => process.HasExited
        ? process.ExitCode
        : throw new InvalidOperationException("process hasn't exited");

    public bool IsAlive() => !process.HasExited;

    public long Pid() => process.Id;

    public void Destroy() => process.Kill(true);

    public JavaProcess DestroyForcibly()
    {
        process.Kill(true);
        return this;
    }
}

/// <summary>
/// java.util.TimerTask: its Run, which a JavaTimer calls, once or at a period, until Cancel (iText commons's TimerUtil).
/// </summary>
public abstract class JavaTimerTask
{
    private Timer? timer;
    private object? gate;
    private volatile bool cancelled;

    public abstract void Run();

    /// <summary>TimerTask.cancel: no more runs; whether this prevented one.</summary>
    public virtual bool Cancel()
    {
        bool prevented = !cancelled && timer != null;
        cancelled = true;
        timer?.Dispose();
        return prevented;
    }

    internal bool Cancelled => cancelled;

    internal bool Scheduled => timer != null || cancelled;

    internal void Start(object gate, long delay, long period)
    {
        this.gate = gate;
        timer = new Timer(_ => Fire(), null, delay, period);
    }

    /// <summary>One run at a time on a JavaTimer, as Java's single timer thread.</summary>
    private void Fire()
    {
        lock (gate!)
        {
            if (!cancelled) Run();
        }
    }
}

/// <summary>
/// java.util.Timer: schedules JavaTimerTasks, once after a delay or at a period, one run at a time; Cancel stops them
/// all, Purge forgets the cancelled ones (iText commons's TimerUtil).
/// </summary>
public class JavaTimer
{
    private readonly List<JavaTimerTask> tasks = new();
    private readonly object gate = new();
    private bool cancelled;

    public JavaTimer()
    {
    }

    public JavaTimer(bool isDaemon)
    {
    }

    public JavaTimer(string name)
    {
    }

    public JavaTimer(string name, bool isDaemon)
    {
    }

    public void Schedule(JavaTimerTask task, long delay) => Start(task, delay, Timeout.Infinite);

    public void Schedule(JavaTimerTask task, long delay, long period) => Start(task, delay, Positive(period));

    public void ScheduleAtFixedRate(JavaTimerTask task, long delay, long period) => Start(task, delay, Positive(period));

    private static long Positive(long period) =>
        period > 0 ? period : throw new ArgumentException("Non-positive period.");

    private void Start(JavaTimerTask task, long delay, long period)
    {
        if (delay < 0) throw new ArgumentException("Negative delay.");
        lock (tasks)
        {
            if (cancelled) throw new InvalidOperationException("Timer already cancelled.");
            if (task.Scheduled) throw new InvalidOperationException("Task already scheduled or cancelled");
            tasks.Add(task);
            task.Start(gate, delay, period);
        }
    }

    public void Cancel()
    {
        lock (tasks)
        {
            cancelled = true;
            foreach (var task in tasks) task.Cancel();
            tasks.Clear();
        }
    }

    public int Purge()
    {
        lock (tasks)
        {
            return tasks.RemoveAll(t => t.Cancelled);
        }
    }
}

public class JavaThreadLocal<T> : ThreadLocal<T>
{
    private sealed class Holder
    {
        internal JavaThreadLocal<T>? Owner;
    }

    public JavaThreadLocal() : this(new Holder()) { }

    private JavaThreadLocal(Holder holder) : base(() => holder.Owner!.InitialValue()!) => holder.Owner = this;

    protected virtual T? InitialValue() => default;
}

/// <summary>Java's WeakReference, on C#'s generic one: get() is the referent or null, clear() lets it go.</summary>
public static class JavaReferences
{
    public static T? Get<T>(this WeakReference<T> r) where T : class => r.TryGetTarget(out var t) ? t : null;

    public static void Clear<T>(this WeakReference<T> r) where T : class => r.SetTarget(null!);
}

/// <summary>Java's Reader.read(char[], int, int) on a TextReader: -1 at the end, where C#'s Read gives 0.</summary>
public static class JavaReaders
{
    public static int Read(TextReader reader, char[] buffer, int offset, int length)
    {
        int n = reader.Read(buffer, offset, length);
        return n == 0 && length > 0 ? -1 : n;
    }

    /// <summary>Reader.markSupported: the readers that can go back, JavaStringReader and JavaBufferedReader.</summary>
    public static bool MarkSupported(TextReader reader) => reader is IJavaMarkableReader;

    public static void Mark(TextReader reader, int readAheadLimit)
    {
        if (reader is not IJavaMarkableReader markable) throw new IOException("mark() not supported");
        markable.Mark(readAheadLimit);
    }

    public static void Reset(TextReader reader)
    {
        if (reader is not IJavaMarkableReader markable) throw new IOException("reset() not supported");
        markable.Reset();
    }

    /// <summary>Reader.skip: reads past at most n characters, and says how many there were.</summary>
    public static long Skip(TextReader reader, long n)
    {
        if (n < 0L) throw new ArgumentException("skip value is negative");
        long skipped = 0;
        while (skipped < n && reader.Read() != -1) skipped++;
        return skipped;
    }
}

/// <summary>A reader that can go back to a mark, as Java's StringReader and BufferedReader can.</summary>
public interface IJavaMarkableReader
{
    void Mark(int readAheadLimit);

    void Reset();
}

/// <summary>
/// java.io.StringReader: a string's characters, which mark and reset can read again; reset without a mark goes back
/// to the start, as Java's does.
/// </summary>
public class JavaStringReader : TextReader, IJavaMarkableReader
{
    private readonly string s;
    private int pos;
    private int mark;

    public JavaStringReader(string s) => this.s = s ?? throw new NullReferenceException();

    public override int Peek() => pos < s.Length ? s[pos] : -1;

    public override int Read() => pos < s.Length ? s[pos++] : -1;

    public override int Read(char[] buffer, int index, int count) => Read(buffer.AsSpan(index, count));

    public override int Read(Span<char> buffer)
    {
        int n = Math.Min(buffer.Length, s.Length - pos);
        s.AsSpan(pos, n).CopyTo(buffer);
        pos += n;
        return n;
    }

    public override string ReadToEnd()
    {
        var rest = s[pos..];
        pos = s.Length;
        return rest;
    }

    public void Mark(int readAheadLimit)
    {
        if (readAheadLimit < 0) throw new ArgumentException("Read-ahead limit < 0");
        mark = pos;
    }

    public void Reset() => pos = mark;
}

/// <summary>
/// java.io.BufferedReader around any reader: after mark, the characters read are kept, and reset reads them again
/// before the reader's next ones. The read-ahead limit is not enforced: a reset beyond it, which Java refuses, works.
/// </summary>
public class JavaBufferedReader : TextReader, IJavaMarkableReader
{
    private readonly TextReader inner;
    private StringBuilder? recorded;
    private string? replay;
    private int replayPos;

    public JavaBufferedReader(TextReader inner) => this.inner = inner ?? throw new NullReferenceException();

    public JavaBufferedReader(TextReader inner, int size) : this(inner)
    {
        if (size <= 0) throw new ArgumentException("Buffer size <= 0");
    }

    public override int Peek() => replay != null && replayPos < replay.Length ? replay[replayPos] : inner.Peek();

    public override int Read()
    {
        int c;
        if (replay != null && replayPos < replay.Length) c = replay[replayPos++];
        else
        {
            replay = null;
            c = inner.Read();
        }
        if (c != -1) recorded?.Append((char) c);
        return c;
    }

    public override int Read(char[] buffer, int index, int count) => Read(buffer.AsSpan(index, count));

    public override int Read(Span<char> buffer)
    {
        if (recorded == null && replay == null) return inner.Read(buffer);
        int n = 0;
        // what is left to replay, then what the reader has at hand: one read of it, as Java's read does not wait twice
        while (n < buffer.Length && replay != null && replayPos < replay.Length) buffer[n++] = (char) Read();
        if (n < buffer.Length)
        {
            replay = null;
            int more = inner.Read(buffer[n..]);
            recorded?.Append(buffer.Slice(n, more));
            n += more;
        }
        return n;
    }

    public void Mark(int readAheadLimit)
    {
        if (readAheadLimit < 0) throw new ArgumentException("Read-ahead limit < 0");
        recorded = new StringBuilder();
    }

    public void Reset()
    {
        if (recorded == null) throw new IOException("Stream not marked");
        string rest = replay != null ? replay[replayPos..] : "";
        replay = recorded + rest;
        replayPos = 0;
        recorded = new StringBuilder();
    }

    protected override void Dispose(bool disposing)
    {
        if (disposing) inner.Dispose();
        base.Dispose(disposing);
    }
}

/// <summary>
/// CompletableFuture's continuations, on tasks. A failed task's exception reaches the continuation's task as it is,
/// as Java wraps it once (GetResult, where Result would wrap it in a second AggregateException).
/// </summary>
public static class JavaTasks
{
    public static Task<R> ThenApply<T, R>(this Task<T> t, Func<T, R> f) => t.ContinueWith(x => f(x.GetAwaiter().GetResult()));

    public static Task<R> ThenApply<R>(this Task t, Func<object?, R> f) => t.ContinueWith(x =>
    {
        x.GetAwaiter().GetResult();
        return f(null);
    });

    public static Task<R> ThenCompose<T, R>(this Task<T> t, Func<T, Task<R>> f) =>
        t.ContinueWith(x => f(x.GetAwaiter().GetResult())).Unwrap();

    public static Task<R> ThenCompose<R>(this Task t, Func<object?, Task<R>> f) => t.ContinueWith(x =>
    {
        x.GetAwaiter().GetResult();
        return f(null);
    }).Unwrap();

    public static Task ThenAccept<T>(this Task<T> t, Action<T> a) => t.ContinueWith(x => a(x.GetAwaiter().GetResult()));

    // what completes a task from outside: a CompletableFuture made empty, or an executor's submitted task
    private static readonly ConditionalWeakTable<Task, ICompleter> Completers = new();

    internal interface ICompleter
    {
        bool Complete(object? value);

        bool Fail(Exception e);

        bool Cancel(bool mayInterrupt);
    }

    internal sealed class Completer<T>(TaskCompletionSource<T> source, Func<Thread?>? runner = null) : ICompleter
    {
        public bool Complete(object? value) => source.TrySetResult((T) value!);

        public bool Fail(Exception e) => source.TrySetException(e);

        public bool Cancel(bool mayInterrupt)
        {
            if (!source.TrySetCanceled()) return false;
            if (mayInterrupt && runner?.Invoke() is { } thread) JavaThreads.Interrupt(thread);
            return true;
        }
    }

    internal static Task<T> Register<T>(TaskCompletionSource<T> source, Func<Thread?>? runner = null)
    {
        Completers.Add(source.Task, new Completer<T>(source, runner));
        return source.Task;
    }

    /// <summary>new CompletableFuture&lt;T&gt;(): a task that Complete, CompleteExceptionally or Cancel ends.</summary>
    public static Task<T> Incomplete<T>() =>
        Register(new TaskCompletionSource<T>(TaskCreationOptions.RunContinuationsAsynchronously));

    /// <summary>CompletableFuture.complete: false when the task is done, or nothing can complete it from outside.</summary>
    public static bool Complete<T>(this Task<T> t, T? value) =>
        Completers.TryGetValue(t, out var c) && c.Complete(value);

    public static bool CompleteExceptionally(this Task t, Exception e) =>
        Completers.TryGetValue(t, out var c) && c.Fail(e);

    /// <summary>Future.cancel: an executor's running task's thread is interrupted when mayInterrupt.</summary>
    public static bool Cancel(this Task t, bool mayInterrupt) =>
        Completers.TryGetValue(t, out var c) && c.Cancel(mayInterrupt);

    /// <summary>Future.get(timeout, unit): TimeoutException when the task is not done in time.</summary>
    public static T Get<T>(this Task<T> t, long timeout, JavaTimeUnit unit)
    {
        if (!t.Wait(unit.ToTimeSpan(timeout))) throw new TimeoutException();
        return t.Result;
    }

    // the Throwable a task ended with: a cancellation, or the exception it threw
    private static Exception Cause(Task t) => t.IsCanceled ? new TaskCanceledException(t)
        : t.Exception!.InnerExceptions.Count == 1 ? t.Exception.InnerException! : t.Exception;

    /// <summary>
    /// CompletableFuture.whenComplete: the action of the result, or of the exception, after which the task's own
    /// outcome stands; an exception the action throws when the task succeeded.
    /// </summary>
    public static Task<T> WhenComplete<T>(this Task<T> t, Action<T?, Exception?> action) => t.ContinueWith(x =>
    {
        if (x.IsCompletedSuccessfully)
        {
            action(x.Result, null);
            return x.Result;
        }
        var cause = Cause(x);
        action(default, cause);
        System.Runtime.ExceptionServices.ExceptionDispatchInfo.Capture(cause).Throw();
        return default!;
    }, CancellationToken.None, TaskContinuationOptions.None, TaskScheduler.Default);

    /// <summary>CompletableFuture.runAsync: a CompletableFuture&lt;Void&gt;, of null.</summary>
    public static Task<object> RunAsync(Action action) => RunAsync(action, TaskScheduler.Default);

    public static Task<object> RunAsync(Action action, TaskScheduler executor)
    {
        (executor as JavaExecutorService)?.Admit();
        return Task.Factory.StartNew<object>(() =>
        {
            action();
            return null!;
        }, CancellationToken.None, TaskCreationOptions.None, executor);
    }

    /// <summary>ExecutorService.submit: cancellable, as Java's Future.</summary>
    public static Task<T> Submit<T>(this TaskScheduler executor, Func<T> task) => executor is JavaExecutorService e
        ? e.Submit(task)
        : Task.Factory.StartNew(task, CancellationToken.None, TaskCreationOptions.None, executor);

    /// <summary>ExecutorService.invokeAll: each task submitted, the futures in their order once all are done.</summary>
    public static List<Task<T>> InvokeAll<T>(this TaskScheduler executor, IEnumerable<Func<T>> tasks)
    {
        var futures = tasks.Select(executor.Submit).ToList();
        try
        {
            Task.WaitAll(futures.ToArray<Task>());
        }
        catch (AggregateException)
        {
            // a task's failure is its future's, as Java's: Get throws it
        }
        return futures;
    }

    public static Task<object> Submit(this TaskScheduler executor, Action task) => executor.Submit<object>(() =>
    {
        task();
        return null!;
    });

    // an executor's lifecycle; the BCL's own schedulers, TaskScheduler.Default, are never shut down
    public static void Shutdown(this TaskScheduler executor) => (executor as JavaExecutorService)?.Shutdown();

    public static List<Task> ShutdownNow(this TaskScheduler executor) =>
        executor is JavaExecutorService e ? e.ShutdownNow() : [];

    public static bool IsShutdown(this TaskScheduler executor) => executor is JavaExecutorService { Shut: true };

    public static bool IsTerminated(this TaskScheduler executor) => executor is JavaExecutorService { Terminated: true };

    public static bool AwaitTermination(this TaskScheduler executor, long timeout, JavaTimeUnit unit) =>
        executor is not JavaExecutorService e || e.AwaitTermination(unit.ToTimeSpan(timeout));

    /// <summary>ExecutorService.close: shut down, and wait for the tasks.</summary>
    public static void Close(this TaskScheduler executor)
    {
        if (executor is not JavaExecutorService e) return;
        e.Shutdown();
        e.AwaitTermination(Timeout.InfiniteTimeSpan);
    }
}

/// <summary>java.util.concurrent.ThreadFactory: null where it refuses to make a thread.</summary>
public interface IJavaThreadFactory
{
    Thread? NewThread(Action r);
}

/// <summary>java.util.concurrent.Executors' thread factory.</summary>
public static class JavaExecutors
{
    private static int pools;

    /// <summary>Executors.defaultThreadFactory: pool-N-thread-M, not daemon threads, as Java's.</summary>
    public static IJavaThreadFactory DefaultThreadFactory() => new Default(Interlocked.Increment(ref pools));

    private sealed class Default(int pool) : IJavaThreadFactory
    {
        private int threads;

        public Thread NewThread(Action r) =>
            new(() => r()) { Name = $"pool-{pool}-thread-{Interlocked.Increment(ref threads)}", IsBackground = false };
    }
}

/// <summary>
/// java.util.concurrent.ExecutorService of a fixed number of threads, which its ThreadFactory makes as tasks come: a
/// TaskScheduler, which Task.Factory.StartNew takes, that shuts down. shutdownNow interrupts its threads
/// (JavaThreads.Interrupt) and returns the tasks it had not started.
/// </summary>
public sealed class JavaExecutorService : TaskScheduler
{
    private readonly System.Collections.Concurrent.BlockingCollection<Task> queue = new();
    private readonly List<Thread> threads = [];
    private readonly int size;
    private readonly IJavaThreadFactory factory;
    private readonly ManualResetEventSlim terminated = new(false);
    private int alive;
    private volatile bool shut;

    public JavaExecutorService(int size) : this(size, JavaExecutors.DefaultThreadFactory())
    {
    }

    public JavaExecutorService(int size, IJavaThreadFactory factory)
    {
        if (size <= 0) throw new ArgumentOutOfRangeException(nameof(size));
        this.size = size;
        this.factory = factory;
    }

    public override int MaximumConcurrencyLevel => size;

    internal bool Shut => shut;

    internal bool Terminated => terminated.IsSet;

    protected override void QueueTask(Task task)
    {
        lock (threads)
        {
            // RejectedExecutionException
            if (shut) throw new InvalidOperationException("The executor is shut down.");
            if (threads.Count < size)
            {
                // a factory that refuses a thread: the task waits for one there is, else it is rejected, as Java's
                var thread = factory.NewThread(Work);
                if (thread == null)
                {
                    if (Volatile.Read(ref alive) == 0) throw new InvalidOperationException("No thread for the task.");
                }
                else
                {
                    threads.Add(thread);
                    Interlocked.Increment(ref alive);
                    thread.Start();
                }
            }
            queue.Add(task);
        }
    }

    private void Work()
    {
        try
        {
            while (true)
            {
                Task? task;
                try
                {
                    // a wait the next task interrupts: Java clears the interrupt between tasks
                    if (!queue.TryTake(out task, Timeout.Infinite)) break;
                }
                catch (ThreadInterruptedException)
                {
                    JavaThreads.Interrupted();
                    if (shut && queue.IsCompleted) break;
                    continue;
                }
                catch (InvalidOperationException)
                {
                    break; // completed for adding, and empty
                }
                JavaThreads.Interrupted();
                TryExecuteTask(task);
            }
        }
        finally
        {
            // no lock: an interrupt would find the thread waiting for it
            if (Interlocked.Decrement(ref alive) == 0 && shut) terminated.Set();
        }
    }

    protected override bool TryExecuteTaskInline(Task task, bool taskWasPreviouslyQueued) => false;

    protected override IEnumerable<Task> GetScheduledTasks() => queue.ToArray();

    /// <summary>Java's RejectedExecutionException, at submission: not a TaskSchedulerException when it starts.</summary>
    internal void Admit()
    {
        if (shut) throw new InvalidOperationException("The executor is shut down.");
    }

    internal Task<T> Submit<T>(Func<T> task)
    {
        Admit();
        var source = new TaskCompletionSource<T>(TaskCreationOptions.RunContinuationsAsynchronously);
        Thread? runner = null;
        var future = JavaTasks.Register(source, () => runner);
        new Task(() =>
        {
            if (future.IsCompleted) return; // cancelled before it started
            runner = Thread.CurrentThread;
            try
            {
                source.TrySetResult(task());
            }
            catch (Exception e)
            {
                source.TrySetException(e);
            }
            finally
            {
                runner = null;
            }
        }).Start(this);
        return future;
    }

    internal void Shutdown()
    {
        lock (threads)
        {
            if (shut) return;
            shut = true;
            queue.CompleteAdding();
            if (Volatile.Read(ref alive) == 0) terminated.Set();
        }
    }

    internal List<Task> ShutdownNow()
    {
        Shutdown();
        var pending = new List<Task>();
        while (queue.TryTake(out var task)) pending.Add(task);
        List<Thread> workers;
        lock (threads) workers = [..threads];
        foreach (var thread in workers)
        {
            if (thread.IsAlive) JavaThreads.Interrupt(thread);
        }
        return pending;
    }

    internal bool AwaitTermination(TimeSpan timeout) => terminated.Wait(timeout);
}

/// <summary>
/// A thread's interrupt, which .NET's Thread.Interrupt delivers at the next wait but does not let ask about: Java's
/// isInterrupted and interrupted read a flag beside it.
/// </summary>
public static class JavaThreads
{
    /// <summary>
    /// Object.wait(timeout), in a lock of the object: up to that many milliseconds, 0 for ever, as Java's;
    /// Monitor.Wait's 0 does not wait. A negative timeout throws, Java's IllegalArgumentException.
    /// </summary>
    public static void Wait(object monitor, long timeoutMillis)
    {
        if (timeoutMillis < 0) throw new ArgumentException("timeout value is negative");
        if (timeoutMillis == 0) Monitor.Wait(monitor);
        else Monitor.Wait(monitor, TimeSpan.FromMilliseconds(timeoutMillis));
    }

    private static readonly ConditionalWeakTable<Thread, StrongBox<bool>> Flags = new();

    public static void Interrupt(Thread thread)
    {
        Flags.GetOrCreateValue(thread).Value = true;
        thread.Interrupt();
    }

    public static bool IsInterrupted(Thread thread) => Flags.TryGetValue(thread, out var flag) && flag.Value;

    /// <summary>Thread.interrupted: the current thread's flag, cleared, and the pending .NET interrupt with it.</summary>
    public static bool Interrupted()
    {
        if (!Flags.TryGetValue(Thread.CurrentThread, out var flag) || !flag.Value) return false;
        flag.Value = false;
        try
        {
            Thread.Sleep(0);
        }
        catch (ThreadInterruptedException)
        {
            // the pending interrupt, consumed
        }
        return true;
    }

    /// <summary>Thread.ofPlatform().</summary>
    public static JavaThreadBuilder OfPlatform() => new();

    /// <summary>Thread.getThreadGroup: .NET has no thread groups.</summary>
    public static object? ThreadGroup(Thread thread) => null;
}

/// <summary>Thread.Builder.OfPlatform: a thread's name, daemon flag and priority (Java's 1 to 10).</summary>
public sealed class JavaThreadBuilder
{
    private string? name;
    private bool daemon;
    private ThreadPriority priority = ThreadPriority.Normal;

    public JavaThreadBuilder Name(string name)
    {
        this.name = name;
        return this;
    }

    public JavaThreadBuilder Group(object? group) => this;

    public JavaThreadBuilder Daemon(bool daemon = true)
    {
        this.daemon = daemon;
        return this;
    }

    public JavaThreadBuilder Priority(int priority)
    {
        this.priority = priority switch
        {
            <= 2 => ThreadPriority.Lowest,
            <= 4 => ThreadPriority.BelowNormal,
            5 => ThreadPriority.Normal,
            <= 8 => ThreadPriority.AboveNormal,
            _ => ThreadPriority.Highest
        };
        return this;
    }

    public Thread Unstarted(Action task) => new(() => task()) { Name = name, IsBackground = daemon, Priority = priority };

    public Thread Start(Action task)
    {
        var thread = Unstarted(task);
        thread.Start();
        return thread;
    }
}

/// <summary>java.util.concurrent.TimeUnit.</summary>
public enum JavaTimeUnit
{
    Nanoseconds, Microseconds, Milliseconds, Seconds, Minutes, Hours, Days
}

public static class JavaTimeUnits
{
    private static readonly long[] Nanos = [1L, 1_000L, 1_000_000L, 1_000_000_000L, 60_000_000_000L,
        3_600_000_000_000L, 86_400_000_000_000L];

    /// <summary>TimeUnit.convert: a duration in this unit as another, truncated, saturated as Java's.</summary>
    public static long Convert(this JavaTimeUnit to, long duration, JavaTimeUnit from)
    {
        long f = Nanos[(int) from], t = Nanos[(int) to];
        if (f >= t)
        {
            long ratio = f / t;
            return duration > long.MaxValue / ratio ? long.MaxValue : duration < long.MinValue / ratio ? long.MinValue
                : duration * ratio;
        }
        return duration / (t / f);
    }

    public static long ToNanos(this JavaTimeUnit unit, long d) => JavaTimeUnit.Nanoseconds.Convert(d, unit);

    public static long ToMicros(this JavaTimeUnit unit, long d) => JavaTimeUnit.Microseconds.Convert(d, unit);

    public static long ToMillis(this JavaTimeUnit unit, long d) => JavaTimeUnit.Milliseconds.Convert(d, unit);

    public static long ToSeconds(this JavaTimeUnit unit, long d) => JavaTimeUnit.Seconds.Convert(d, unit);

    public static long ToMinutes(this JavaTimeUnit unit, long d) => JavaTimeUnit.Minutes.Convert(d, unit);

    public static long ToHours(this JavaTimeUnit unit, long d) => JavaTimeUnit.Hours.Convert(d, unit);

    public static long ToDays(this JavaTimeUnit unit, long d) => JavaTimeUnit.Days.Convert(d, unit);

    /// <summary>A duration as a TimeSpan, of ticks (100 ns); a negative one is zero, a wait's.</summary>
    public static TimeSpan ToTimeSpan(this JavaTimeUnit unit, long duration)
    {
        long ticks = unit.ToNanos(duration) / 100;
        return TimeSpan.FromTicks(Math.Max(0, Math.Min(ticks, TimeSpan.MaxValue.Ticks)));
    }
}

/// <summary>java.util.concurrent.locks.Lock: what a ReentrantLock and a read-write lock's halves are.</summary>
public interface IJavaLock
{
    void Lock();

    void Unlock();

    bool TryLock();
}

public class JavaReentrantLock : IJavaLock
{
    private readonly object monitor = new();

    public JavaReentrantLock()
    {
    }

    public JavaReentrantLock(bool fair)
    {
    }

    // the holds of the owning thread, which only it changes
    private int holds;

    public void Lock()
    {
        Monitor.Enter(monitor);
        holds++;
    }

    public void Unlock()
    {
        if (!Monitor.IsEntered(monitor)) throw new SynchronizationLockException();
        holds--;
        Monitor.Exit(monitor);
    }

    public bool TryLock()
    {
        if (!Monitor.TryEnter(monitor)) return false;
        holds++;
        return true;
    }

    public bool IsHeldByCurrentThread() => Monitor.IsEntered(monitor);

    public bool IsLocked() => Volatile.Read(ref holds) > 0;

    public int GetHoldCount() => Monitor.IsEntered(monitor) ? holds : 0;
}

/// <summary>ReadWriteLock.readLock() and writeLock() of a ReaderWriterLockSlim.</summary>
public static class JavaLocks
{
    public static IJavaLock ReadLock(this ReaderWriterLockSlim rw) => new Half(rw, false);

    public static IJavaLock WriteLock(this ReaderWriterLockSlim rw) => new Half(rw, true);

    private sealed class Half(ReaderWriterLockSlim rw, bool write) : IJavaLock
    {
        public void Lock()
        {
            if (write) rw.EnterWriteLock();
            else rw.EnterReadLock();
        }

        public void Unlock()
        {
            if (write) rw.ExitWriteLock();
            else rw.ExitReadLock();
        }

        public bool TryLock() => write ? rw.TryEnterWriteLock(0) : rw.TryEnterReadLock(0);
    }
}

/// <summary>java.util.concurrent.atomic: a volatile value with Interlocked updates.</summary>
public class AtomicBoolean
{
    private int value;

    public AtomicBoolean() { }

    public AtomicBoolean(bool initial) => value = initial ? 1 : 0;

    public bool Get() => Volatile.Read(ref value) != 0;

    public void Set(bool v) => Volatile.Write(ref value, v ? 1 : 0);

    public bool GetAndSet(bool v) => Interlocked.Exchange(ref value, v ? 1 : 0) != 0;

    public bool CompareAndSet(bool expected, bool update) =>
        Interlocked.CompareExchange(ref value, update ? 1 : 0, expected ? 1 : 0) == (expected ? 1 : 0);

    public override string ToString() => Get() ? "true" : "false";
}

public class AtomicInteger
{
    private int value;

    public AtomicInteger() { }

    public AtomicInteger(int initial) => value = initial;

    public int Get() => Volatile.Read(ref value);

    public void Set(int v) => Volatile.Write(ref value, v);

    public int GetAndSet(int v) => Interlocked.Exchange(ref value, v);

    public bool CompareAndSet(int expected, int update) => Interlocked.CompareExchange(ref value, update, expected) == expected;

    public int IncrementAndGet() => Interlocked.Increment(ref value);

    public int DecrementAndGet() => Interlocked.Decrement(ref value);

    public int GetAndIncrement() => Interlocked.Increment(ref value) - 1;

    public int GetAndDecrement() => Interlocked.Decrement(ref value) + 1;

    public int AddAndGet(int delta) => Interlocked.Add(ref value, delta);

    public int GetAndAdd(int delta) => Interlocked.Add(ref value, delta) - delta;

    public int UpdateAndGet(Func<int, int> update)
    {
        while (true)
        {
            int old = Get(), next = update(old);
            if (CompareAndSet(old, next)) return next;
        }
    }

    public int GetAndUpdate(Func<int, int> update)
    {
        while (true)
        {
            int old = Get(), next = update(old);
            if (CompareAndSet(old, next)) return old;
        }
    }

    public int AccumulateAndGet(int x, Func<int, int, int> accumulator) => UpdateAndGet(old => accumulator(old, x));

    public int GetAndAccumulate(int x, Func<int, int, int> accumulator) => GetAndUpdate(old => accumulator(old, x));

    public double DoubleValue() => Get();

    public long LongValue() => Get();

    public override string ToString() => Get().ToString();
}

public class AtomicLong
{
    private long value;

    public AtomicLong() { }

    public AtomicLong(long initial) => value = initial;

    public long Get() => Interlocked.Read(ref value);

    public void Set(long v) => Interlocked.Exchange(ref value, v);

    public long GetAndSet(long v) => Interlocked.Exchange(ref value, v);

    public bool CompareAndSet(long expected, long update) =>
        Interlocked.CompareExchange(ref value, update, expected) == expected;

    public long IncrementAndGet() => Interlocked.Increment(ref value);

    public long DecrementAndGet() => Interlocked.Decrement(ref value);

    public long GetAndIncrement() => Interlocked.Increment(ref value) - 1;

    public long AddAndGet(long delta) => Interlocked.Add(ref value, delta);

    public long GetAndAdd(long delta) => Interlocked.Add(ref value, delta) - delta;

    public long UpdateAndGet(Func<long, long> update)
    {
        while (true)
        {
            long old = Get(), next = update(old);
            if (CompareAndSet(old, next)) return next;
        }
    }

    public long GetAndUpdate(Func<long, long> update)
    {
        while (true)
        {
            long old = Get(), next = update(old);
            if (CompareAndSet(old, next)) return old;
        }
    }

    public long AccumulateAndGet(long x, Func<long, long, long> accumulator) => UpdateAndGet(old => accumulator(old, x));

    public long GetAndAccumulate(long x, Func<long, long, long> accumulator) => GetAndUpdate(old => accumulator(old, x));

    public double DoubleValue() => Get();

    public override string ToString() => Get().ToString();
}

/// <summary>An AtomicReference may hold a value type (a boxed Integer is int?): a lock, not Interlocked.</summary>
public class AtomicReference<T>
{
    private readonly object monitor = new();
    private T value;

    // null, as Java's; T is nullable when the program's reference may be
    public AtomicReference() => value = default!;

    public AtomicReference(T initial) => value = initial;

    public T Get()
    {
        lock (monitor) return value;
    }

    public void Set(T v)
    {
        lock (monitor) value = v;
    }

    public T GetAndSet(T v)
    {
        lock (monitor)
        {
            var old = value;
            value = v;
            return old;
        }
    }

    /// <summary>Java compares references; a value type has no identity, its value is compared.</summary>
    public bool CompareAndSet(T expected, T update)
    {
        lock (monitor)
        {
            bool same = typeof(T).IsValueType ? EqualityComparer<T>.Default.Equals(value, expected)
                : ReferenceEquals(value, expected);
            if (same) value = update;
            return same;
        }
    }

    /// <summary>Java may apply the function more than once under contention; here the lock applies it once.</summary>
    public T UpdateAndGet(Func<T, T> update)
    {
        lock (monitor) return value = update(value);
    }

    public T GetAndUpdate(Func<T, T> update)
    {
        lock (monitor)
        {
            var old = value;
            value = update(old);
            return old;
        }
    }

    public T AccumulateAndGet(T x, Func<T, T, T> accumulator)
    {
        lock (monitor) return value = accumulator(value, x);
    }

    public T GetAndAccumulate(T x, Func<T, T, T> accumulator)
    {
        lock (monitor)
        {
            var old = value;
            value = accumulator(old, x);
            return old;
        }
    }

    public override string ToString() => Get()?.ToString() ?? "null";
}

/// <summary>java.lang.reflect.WildcardType: .NET's reflection has no wildcards, so no Type is one.</summary>
public interface IJavaWildcardType
{
    Type[] GetUpperBounds();

    Type[] GetLowerBounds();
}

/// <summary>Class.getModifiers and its kin: java.lang.reflect.Modifier's bits of a type or a member.</summary>
public static class JavaModifier
{
    public const int Public = 0x0001, Private = 0x0002, Protected = 0x0004, Static = 0x0008, Final = 0x0010,
        Synchronized = 0x0020, Volatile = 0x0040, Transient = 0x0080, Native = 0x0100, Interface = 0x0200,
        Abstract = 0x0400, Strict = 0x0800;

    public static int Of(Type t) =>
        (t.IsPublic || t.IsNestedPublic ? Public : 0)
        | (t.IsNestedPrivate ? Private : 0)
        | (t.IsNestedFamily ? Protected : 0)
        | (t.IsAbstract && t.IsSealed ? Static : 0)
        | (t.IsSealed && !t.IsAbstract ? Final : 0)
        | (t.IsInterface ? Interface | Abstract : 0)
        | (t.IsAbstract && !t.IsSealed && !t.IsInterface ? Abstract : 0);

    public static int Of(MethodBase m) =>
        (m.IsPublic ? Public : 0) | (m.IsPrivate ? Private : 0) | (m.IsFamily ? Protected : 0)
        | (m.IsStatic ? Static : 0) | (m.IsFinal ? Final : 0) | (m.IsAbstract ? Abstract : 0);

    public static int Of(FieldInfo f) =>
        (f.IsPublic ? Public : 0) | (f.IsPrivate ? Private : 0) | (f.IsFamily ? Protected : 0)
        | (f.IsStatic ? Static : 0) | (f.IsInitOnly || f.IsLiteral ? Final : 0);
}

/// <summary>
/// java.util.ServiceLoader: the implementations of a service are the concrete classes with a public parameterless
/// constructor in the loaded assemblies (or in the one given), instantiated as they are enumerated.
/// </summary>
public static class JavaServiceLoader
{
    public static IEnumerable<T> Load<T>(Assembly? assembly = null)
    {
        var assemblies = assembly != null ? new[] { assembly } : AppDomain.CurrentDomain.GetAssemblies();
        foreach (var a in assemblies)
        {
            Type[] types;
            try
            {
                types = a.GetTypes();
            }
            catch (ReflectionTypeLoadException e)
            {
                types = e.Types.OfType<Type>().ToArray();
            }
            foreach (var t in types)
            {
                if (t.IsAbstract || t.IsInterface || !typeof(T).IsAssignableFrom(t) || t.ContainsGenericParameters
                    || t.GetConstructor(Type.EmptyTypes) == null)
                {
                    continue;
                }
                yield return (T) Activator.CreateInstance(t)!;
            }
        }
    }
}

/// <summary>
/// java.net.URL's parts on a Uri. getFile is the path and the query, getRef the fragment without its '#' (null when
/// there is none), getPort -1 when the URL names none: a Uri knows only that its port is the scheme's default, so an
/// explicit default port (http://h:80/) also gives -1, where Java gives 80.
/// </summary>
public static class JavaUrls
{
    /// <summary>
    /// URLEncoder.encode: application/x-www-form-urlencoded, as Java's: letters, digits and ".-*_" stay, a space is
    /// "+", every other byte of the charset's encoding "%XX" in upper case.
    /// </summary>
    public static string FormEncode(string s, string charset) => FormEncode(s, JavaCharsets.ForName(charset));

    public static string FormEncode(string s, Encoding charset)
    {
        var sb = new StringBuilder(s.Length);
        foreach (byte b in charset.GetBytes(s))
        {
            char c = (char) b;
            if (char.IsAsciiLetterOrDigit(c) || c is '.' or '-' or '*' or '_') sb.Append(c);
            else if (c == ' ') sb.Append('+');
            else sb.Append('%').Append(b.ToString("X2", CultureInfo.InvariantCulture));
        }
        return sb.ToString();
    }

    /// <summary>
    /// URLDecoder.decode: "+" is a space, "%XX" a byte of the charset's encoding; an incomplete or invalid escape
    /// throws ArgumentException, Java's IllegalArgumentException.
    /// </summary>
    public static string FormDecode(string s, string charset) => FormDecode(s, JavaCharsets.ForName(charset));

    public static string FormDecode(string s, Encoding charset)
    {
        var sb = new StringBuilder(s.Length);
        var bytes = new List<byte>();
        for (int i = 0; i < s.Length;)
        {
            char c = s[i];
            if (c == '%')
            {
                bytes.Clear();
                while (i < s.Length && s[i] == '%')
                {
                    if (i + 3 > s.Length)
                        throw new ArgumentException("URLDecoder: Incomplete trailing escape (%) pattern");
                    if (!byte.TryParse(s.AsSpan(i + 1, 2), NumberStyles.AllowHexSpecifier, CultureInfo.InvariantCulture, out byte b))
                        throw new ArgumentException("URLDecoder: Illegal hex characters in escape (%) pattern");
                    bytes.Add(b);
                    i += 3;
                }
                sb.Append(charset.GetString(bytes.ToArray()));
            }
            else
            {
                sb.Append(c == '+' ? ' ' : c);
                i++;
            }
        }
        return sb.ToString();
    }

    /// <summary>
    /// URI.normalize: "." and "x/.." segments removed. .NET's absolute Uri is normalized already; a relative one keeps
    /// its leading "..", as Java's.
    /// </summary>
    public static Uri Normalize(Uri uri)
    {
        if (uri.IsAbsoluteUri) return uri;
        string text = uri.OriginalString;
        int end = text.IndexOfAny(new[] { '?', '#' });
        string path = end < 0 ? text : text.Substring(0, end), rest = end < 0 ? "" : text.Substring(end);
        string[] parts = path.Split('/');
        var kept = new List<string>();
        bool trailing = false;
        for (int i = 0; i < parts.Length; i++)
        {
            string part = parts[i];
            trailing = false;
            if (part == ".") { trailing = i == parts.Length - 1; continue; }
            if (part == ".." && kept.Count > 0 && kept[^1] != ".." && kept[^1] != "")
            {
                kept.RemoveAt(kept.Count - 1);
                trailing = i == parts.Length - 1;
                continue;
            }
            kept.Add(part);
        }
        string normalized = string.Join("/", kept);
        if (trailing && normalized.Length > 0) normalized += "/";
        return new Uri(normalized + rest, UriKind.RelativeOrAbsolute);
    }

    public static Uri New(string protocol, string host, int port, string file) =>
        new(protocol + "://" + host + (port == -1 ? "" : ":" + port) + file);

    public static string GetFile(Uri u) => u.PathAndQuery;

    public static string? GetRef(Uri u) => u.Fragment.Length == 0 ? null : u.Fragment[1..];

    public static int GetPort(Uri u) => u.IsDefaultPort ? -1 : u.Port;

    /// <summary>URL.getDefaultPort: the protocol's port, -1 for one without.</summary>
    public static int GetDefaultPort(Uri u) => u.Scheme switch
    {
        "http" => 80,
        "https" => 443,
        "ftp" => 21,
        _ => -1,
    };

    /// <summary>URL.openConnection: an HTTP, HTTPS or file connection, not yet connected.</summary>
    public static JavaURLConnection OpenConnection(Uri u) => u.Scheme switch
    {
        "http" => new JavaHttpURLConnection(u),
        "https" => new JavaHttpsURLConnection(u),
        "file" => new JavaFileURLConnection(u),
        _ => throw new IOException("unknown protocol: " + u.Scheme),
    };
}

/// <summary>
/// java.net.URLConnection: a connection's request properties, timeouts in milliseconds (0 for none) and flags, set
/// before it connects; a request body written to its output stream; the response's input stream and header fields.
/// </summary>
public abstract class JavaURLConnection
{
    private static readonly Dictionary<string, string> ContentTypes = new(StringComparer.OrdinalIgnoreCase)
    {
        ["txt"] = "text/plain", ["text"] = "text/plain", ["java"] = "text/plain", ["htm"] = "text/html",
        ["html"] = "text/html", ["xml"] = "application/xml", ["gif"] = "image/gif", ["jpg"] = "image/jpeg",
        ["jpeg"] = "image/jpeg", ["jpe"] = "image/jpeg", ["png"] = "image/png", ["pdf"] = "application/pdf",
        ["zip"] = "application/zip",
    };

    /// <summary>URLConnection.guessContentTypeFromName: the type of the name's extension, of Java's common ones; else null.</summary>
    public static string? GuessContentTypeFromName(string? name)
    {
        if (name == null) return null;
        int cut = Math.Max(name.LastIndexOf('/'), name.LastIndexOf('#'));
        string file = name.Substring(cut + 1);
        int dot = file.LastIndexOf('.');
        return dot >= 0 && ContentTypes.TryGetValue(file.Substring(dot + 1), out var type) ? type : null;
    }

    /// <summary>
    /// URLConnection.guessContentTypeFromStream: the type of the stream's first bytes (PNG, GIF, JPEG, XML, HTML, a
    /// class file), which it reads and seeks back over; null for a stream that cannot seek, as Java's for one that
    /// does not support mark, or for other bytes.
    /// </summary>
    public static string? GuessContentTypeFromStream(Stream input)
    {
        if (!input.CanSeek) return null;
        long start = input.Position;
        var b = new byte[16];
        int n = 0, r;
        while (n < b.Length && (r = input.Read(b, n, b.Length - n)) > 0) n += r;
        input.Position = start;
        if (n >= 4 && b[0] == 0xCA && b[1] == 0xFE && b[2] == 0xBA && b[3] == 0xBE) return "application/java-vm";
        if (n >= 4 && b[0] == 'G' && b[1] == 'I' && b[2] == 'F' && b[3] == '8') return "image/gif";
        if (n >= 8 && b[0] == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G' && b[4] == 0x0D && b[5] == 0x0A
            && b[6] == 0x1A && b[7] == 0x0A) return "image/png";
        if (n >= 4 && b[0] == 0xFF && b[1] == 0xD8 && b[2] == 0xFF && (b[3] == 0xE0 || b[3] == 0xEE || b[3] == 0xE1))
            return "image/jpeg";
        if (n >= 1 && b[0] == '<')
        {
            string head = Encoding.ASCII.GetString(b, 0, n);
            if (head.StartsWith("<?xml")) return "application/xml";
            if (head.StartsWith("<!DOCTYPE HTML", StringComparison.OrdinalIgnoreCase) || head.StartsWith("<!--")
                || head.StartsWith("<html", StringComparison.OrdinalIgnoreCase)
                || head.StartsWith("<head", StringComparison.OrdinalIgnoreCase)
                || head.StartsWith("<body", StringComparison.OrdinalIgnoreCase)) return "text/html";
        }
        return null;
    }

    protected readonly Uri Url;
    protected readonly Dictionary<string, List<string>> RequestProperties = new(StringComparer.OrdinalIgnoreCase);
    protected MemoryStream? Body;
    private int connectTimeout;
    private int readTimeout;
    private bool doInput = true;
    private bool doOutput;
    private bool useCaches = true;

    protected JavaURLConnection(Uri url) => Url = url;

    public Uri GetURL() => Url;

    public void SetRequestProperty(string key, string? value) => RequestProperties[key] = [value ?? ""];

    public void AddRequestProperty(string key, string? value)
    {
        if (!RequestProperties.TryGetValue(key, out var values)) RequestProperties[key] = values = [];
        values.Add(value ?? "");
    }

    public string? GetRequestProperty(string key) =>
        RequestProperties.TryGetValue(key, out var values) ? values.FirstOrDefault() : null;

    public void SetConnectTimeout(int timeout) => connectTimeout = timeout >= 0 ? timeout
        : throw new ArgumentException("timeout can not be negative");

    public int GetConnectTimeout() => connectTimeout;

    public void SetReadTimeout(int timeout) => readTimeout = timeout >= 0 ? timeout
        : throw new ArgumentException("timeout can not be negative");

    public int GetReadTimeout() => readTimeout;

    public void SetDoInput(bool value) => doInput = value;

    public bool GetDoInput() => doInput;

    public void SetDoOutput(bool value) => doOutput = value;

    public bool GetDoOutput() => doOutput;

    public void SetUseCaches(bool value) => useCaches = value;

    public bool GetUseCaches() => useCaches;

    /// <summary>The request's body, sent when the response is asked for; doOutput must be set, as Java's.</summary>
    public virtual Stream GetOutputStream()
    {
        if (!doOutput) throw new IOException("cannot write to a URLConnection if doOutput=false - call setDoOutput(true)");
        return Body ??= new MemoryStream();
    }

    /// <summary>The timeouts together, as one HttpClient has it: none when both are 0.</summary>
    protected TimeSpan Timeout => connectTimeout == 0 && readTimeout == 0 ? System.Threading.Timeout.InfiniteTimeSpan
        : TimeSpan.FromMilliseconds((long) connectTimeout + readTimeout);

    public abstract void Connect();

    public abstract Stream GetInputStream();

    public abstract string? GetHeaderField(string name);

    public string? GetContentEncoding() => GetHeaderField("Content-Encoding");

    public string? GetContentType() => GetHeaderField("Content-Type");

    public long GetContentLengthLong() => long.TryParse(GetHeaderField("Content-Length"), out var n) ? n : -1;

    public int GetContentLength() => GetContentLengthLong() is var n && n <= int.MaxValue ? (int) n : -1;
}

/// <summary>
/// java.net.HttpURLConnection over HttpClient: the request is sent when its response is first asked for (the code, a
/// header, the input stream), with the body written to the output stream, which makes a GET a POST, as Java's does.
/// An error status's input stream throws, its error stream reads the body.
/// </summary>
public class JavaHttpURLConnection : JavaURLConnection
{
    public const int HTTP_OK = 200;
    public const int HTTP_CREATED = 201;
    public const int HTTP_ACCEPTED = 202;
    public const int HTTP_NO_CONTENT = 204;
    public const int HTTP_MOVED_PERM = 301;
    public const int HTTP_MOVED_TEMP = 302;
    public const int HTTP_SEE_OTHER = 303;
    public const int HTTP_NOT_MODIFIED = 304;
    public const int HTTP_BAD_REQUEST = 400;
    public const int HTTP_UNAUTHORIZED = 401;
    public const int HTTP_FORBIDDEN = 403;
    public const int HTTP_NOT_FOUND = 404;
    public const int HTTP_INTERNAL_ERROR = 500;
    public const int HTTP_UNAVAILABLE = 503;

    private string method = "GET";
    private bool followRedirects = true;
    private System.Net.Http.HttpResponseMessage? response;
    private Stream? responseStream;

    public JavaHttpURLConnection(Uri url) : base(url)
    {
    }

    public void SetRequestMethod(string method) => this.method = method;

    public string GetRequestMethod() => method;

    public void SetInstanceFollowRedirects(bool follow) => followRedirects = follow;

    public bool GetInstanceFollowRedirects() => followRedirects;

    public override Stream GetOutputStream()
    {
        if (method == "GET") method = "POST";
        return base.GetOutputStream();
    }

    public override void Connect()
    {
        // the request goes out with its body, once that is written: when the response is asked for
    }

    private System.Net.Http.HttpResponseMessage Response => response ??= Send();

    private System.Net.Http.HttpResponseMessage Send()
    {
        var handler = new System.Net.Http.HttpClientHandler { AllowAutoRedirect = followRedirects };
        var client = new System.Net.Http.HttpClient(handler, true) { Timeout = Timeout };
        var request = new System.Net.Http.HttpRequestMessage(new System.Net.Http.HttpMethod(method), Url);
        if (Body != null) request.Content = new System.Net.Http.ByteArrayContent(Body.ToArray());
        foreach (var (key, values) in RequestProperties)
        {
            if (request.Headers.TryAddWithoutValidation(key, values)) continue;
            request.Content ??= new System.Net.Http.ByteArrayContent([]);
            request.Content.Headers.TryAddWithoutValidation(key, values);
        }
        try
        {
            return client.Send(request, System.Net.Http.HttpCompletionOption.ResponseHeadersRead);
        }
        catch (System.Net.Http.HttpRequestException e)
        {
            throw new IOException(e.Message, e);
        }
        catch (System.Threading.Tasks.TaskCanceledException e)
        {
            throw new TimeoutException("Read timed out", e);
        }
    }

    public int GetResponseCode() => (int) Response.StatusCode;

    public string? GetResponseMessage() => Response.ReasonPhrase;

    public override Stream GetInputStream()
    {
        int code = GetResponseCode();
        if (code >= 400) throw new IOException("Server returned HTTP response code: " + code + " for URL: " + Url);
        return responseStream ??= Response.Content.ReadAsStream();
    }

    public Stream? GetErrorStream() => GetResponseCode() >= 400 ? Response.Content.ReadAsStream() : null;

    public override string? GetHeaderField(string name) =>
        Response.Headers.TryGetValues(name, out var values) || Response.Content.Headers.TryGetValues(name, out values)
            ? values.FirstOrDefault() : null;

    public void Disconnect() => response?.Dispose();
}

/// <summary>javax.net.ssl.HttpsURLConnection: an HTTP connection over TLS, HttpClient's.</summary>
public class JavaHttpsURLConnection : JavaHttpURLConnection
{
    public JavaHttpsURLConnection(Uri url) : base(url)
    {
    }
}

/// <summary>A file: URL's connection: the file's content, and its length as the Content-Length header.</summary>
public sealed class JavaFileURLConnection : JavaURLConnection
{
    public JavaFileURLConnection(Uri url) : base(url)
    {
    }

    public override void Connect()
    {
        if (!File.Exists(Url.LocalPath)) throw new FileNotFoundException(Url.LocalPath);
    }

    public override Stream GetInputStream()
    {
        Connect();
        return File.OpenRead(Url.LocalPath);
    }

    public override string? GetHeaderField(string name) =>
        name.Equals("Content-Length", StringComparison.OrdinalIgnoreCase) && File.Exists(Url.LocalPath)
            ? new FileInfo(Url.LocalPath).Length.ToString(CultureInfo.InvariantCulture) : null;
}

/// <summary>java.nio.file.StandardCopyOption, for JavaFiles.Copy.</summary>
public enum JavaStandardCopyOption
{
    REPLACE_EXISTING,
    COPY_ATTRIBUTES,
    ATOMIC_MOVE,
}

/// <summary>
/// java.nio.file.Files's operations that C#'s File and Directory have no counterpart of, on a FileInfo path (iText
/// commons's FileUtil): temporary files and directories, a copy that refuses an existing target unless told to replace
/// it, a delete that refuses a missing one.
/// </summary>
public static class JavaFiles
{
    /// <summary>Files.isReadable: the file or directory exists (and is opened for reading where a file).</summary>
    public static bool IsReadable(FileInfo path)
    {
        if (Directory.Exists(path.FullName)) return true;
        if (!File.Exists(path.FullName)) return false;
        try
        {
            using var stream = File.Open(path.FullName, FileMode.Open, FileAccess.Read, FileShare.ReadWrite);
            return true;
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            return false;
        }
    }

    /// <summary>Files.isWritable: the file or directory exists and is not read-only.</summary>
    public static bool IsWritable(FileInfo path)
    {
        if (Directory.Exists(path.FullName)) return true;
        path.Refresh();
        return path.Exists && !path.IsReadOnly;
    }

    /// <summary>Files.size: the file's length; a missing one throws, Java's NoSuchFileException.</summary>
    public static long Size(FileInfo path)
    {
        if (Directory.Exists(path.FullName)) return 0;
        path.Refresh();
        if (!path.Exists) throw new FileNotFoundException(path.FullName, path.FullName);
        return path.Length;
    }

    /// <summary>Files.getLastModifiedTime: a FileTime, the instant; a missing file throws, as Java's.</summary>
    public static DateTimeOffset GetLastModifiedTime(FileInfo path)
    {
        if (!File.Exists(path.FullName) && !Directory.Exists(path.FullName))
        {
            throw new FileNotFoundException(path.FullName, path.FullName);
        }
        return new DateTimeOffset(File.GetLastWriteTimeUtc(path.FullName), TimeSpan.Zero);
    }

    /// <summary>Files.probeContentType: the type of the name's extension (URLConnection's table), else null.</summary>
    public static string? ProbeContentType(FileInfo path) => JavaURLConnection.GuessContentTypeFromName(path.Name);

    /// <summary>Files.createTempFile: a new empty file in the temporary directory, prefix, digits, suffix (".tmp" for null).</summary>
    public static FileInfo CreateTempFile(string? prefix, string? suffix) => CreateTempFile(null, prefix, suffix);

    public static FileInfo CreateTempFile(FileInfo? directory, string? prefix, string? suffix)
    {
        string dir = directory?.ToString() ?? Path.GetTempPath();
        while (true)
        {
            string full = Path.Combine(dir, (prefix ?? "") + (Random.Shared.NextInt64() & long.MaxValue) + (suffix ?? ".tmp"));
            try
            {
                new FileStream(full, FileMode.CreateNew).Dispose();
                return new FileInfo(full);
            }
            catch (IOException) when (File.Exists(full))
            {
                // taken: another name
            }
        }
    }

    /// <summary>Files.createTempDirectory: a new directory in the temporary directory, prefix and digits.</summary>
    public static FileInfo CreateTempDirectory(string? prefix) => CreateTempDirectory(null, prefix);

    public static FileInfo CreateTempDirectory(FileInfo? directory, string? prefix)
    {
        string dir = directory?.ToString() ?? Path.GetTempPath();
        while (true)
        {
            string full = Path.Combine(dir, (prefix ?? "") + (Random.Shared.NextInt64() & long.MaxValue));
            if (Directory.Exists(full) || File.Exists(full)) continue;
            Directory.CreateDirectory(full);
            return new FileInfo(full);
        }
    }

    /// <summary>Files.copy of a file: an IOException when the target exists, unless REPLACE_EXISTING.</summary>
    public static FileInfo Copy(FileInfo source, FileInfo target, params JavaStandardCopyOption[] options)
    {
        bool replace = options.Contains(JavaStandardCopyOption.REPLACE_EXISTING);
        if (!replace && (File.Exists(target.FullName) || Directory.Exists(target.FullName)))
        {
            throw new IOException(target.ToString());
        }
        File.Copy(source.FullName, target.FullName, replace);
        return target;
    }

    /// <summary>Files.copy of a stream's rest into a new file: an IOException when the target exists, unless REPLACE_EXISTING.</summary>
    public static long Copy(Stream source, FileInfo target, params JavaStandardCopyOption[] options)
    {
        bool replace = options.Contains(JavaStandardCopyOption.REPLACE_EXISTING);
        using var output = new FileStream(target.FullName, replace ? FileMode.Create : FileMode.CreateNew);
        source.CopyTo(output);
        return output.Length;
    }

    /// <summary>Files.createDirectories: the directory and those it is in, where they are not there yet.</summary>
    public static FileInfo CreateDirectories(FileInfo path)
    {
        Directory.CreateDirectory(path.FullName);
        return path;
    }

    /// <summary>Files.newDirectoryStream: the directory's entries whose name matches the glob.</summary>
    public static JavaDirectoryStream<FileInfo> NewDirectoryStream(FileInfo directory, string glob)
    {
        if (!Directory.Exists(directory.FullName)) throw new DirectoryNotFoundException(directory.ToString());
        var name = new Regex("^(?:" + GlobRegex(glob) + ")$", RegexOptions.Singleline | RegexOptions.CultureInvariant);
        return new JavaDirectoryStream<FileInfo>(Directory.EnumerateFileSystemEntries(directory.ToString())
            .Where(e => name.IsMatch(Path.GetFileName(e))).Select(e => new FileInfo(e)));
    }

    /// <summary>FileSystem.getPathMatcher's glob, of one name: * ? [a-z] [!a-z] {x,y} and \ before a literal.</summary>
    private static string GlobRegex(string glob)
    {
        var sb = new StringBuilder();
        bool group = false;
        for (int i = 0; i < glob.Length; i++)
        {
            char c = glob[i];
            switch (c)
            {
                case '*':
                    sb.Append("[^/]*");
                    break;
                case '?':
                    sb.Append("[^/]");
                    break;
                case '\\' when i + 1 < glob.Length:
                    sb.Append(Regex.Escape(glob[++i].ToString()));
                    break;
                case '{' when !group:
                    group = true;
                    sb.Append("(?:");
                    break;
                case '}' when group:
                    group = false;
                    sb.Append(')');
                    break;
                case ',' when group:
                    sb.Append('|');
                    break;
                case '[' when glob.IndexOf(']', i + 1) > i + 1:
                    int end = glob.IndexOf(']', i + 1);
                    string set = glob[(i + 1)..end].Replace("\\", "\\\\").Replace("[", "\\[");
                    sb.Append('[').Append(set[0] == '!' ? "^" + set[1..] : set[0] == '^' ? "\\" + set : set).Append(']');
                    i = end;
                    break;
                default:
                    sb.Append(Regex.Escape(c.ToString()));
                    break;
            }
        }
        return sb.ToString();
    }

    /// <summary>Files.walkFileTree: depth first; a symbolic link is visited as a file, not followed.</summary>
    public static FileInfo WalkFileTree(FileInfo start, IJavaFileVisitor<FileInfo> visitor)
    {
        Walk(start, visitor);
        return start;
    }

    private static JavaFileVisitResult Walk(FileInfo path, IJavaFileVisitor<FileInfo> visitor)
    {
        if (!Path.Exists(path.FullName) && path.LinkTarget == null)
        {
            return visitor.VisitFileFailed(path, new FileNotFoundException(path.ToString()));
        }
        var attributes = new JavaBasicFileAttributes(path.FullName);
        if (!attributes.IsDirectory()) return visitor.VisitFile(path, attributes);
        string[] entries;
        try
        {
            entries = Directory.GetFileSystemEntries(path.ToString());
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            return visitor.VisitFileFailed(path, e as IOException ?? new IOException(path.ToString(), e));
        }
        var result = visitor.PreVisitDirectory(path, attributes);
        if (result == JavaFileVisitResult.SkipSubtree) return JavaFileVisitResult.Continue;
        if (result != JavaFileVisitResult.Continue) return result;
        foreach (var entry in entries)
        {
            result = Walk(new FileInfo(entry), visitor);
            if (result == JavaFileVisitResult.Terminate) return result;
            if (result == JavaFileVisitResult.SkipSiblings) break;
        }
        return visitor.PostVisitDirectory(path, null);
    }

    /// <summary>Files.delete: a file or an empty directory; an IOException when there is none.</summary>
    public static void Delete(FileInfo path)
    {
        if (!DeleteIfExists(path)) throw new FileNotFoundException(path.ToString());
    }

    /// <summary>Files.deleteIfExists: a file or an empty directory; whether there was one.</summary>
    public static bool DeleteIfExists(FileInfo path)
    {
        if (File.Exists(path.FullName))
        {
            File.Delete(path.FullName);
            return true;
        }
        if (!Directory.Exists(path.FullName)) return false;
        Directory.Delete(path.FullName, false);
        return true;
    }
}

/// <summary>java.nio.file.Path's operations on a FileInfo, the path as written (ToString).</summary>
public static class JavaPaths
{
    /// <summary>Path.isAbsolute: rooted, and on Windows with its drive too.</summary>
    public static bool IsAbsolute(FileInfo p) => Path.IsPathFullyQualified(p.ToString());

    /// <summary>Path.equals: the same path as written, without asking the file system.</summary>
    public static new bool Equals(object? p, object? other) =>
        p is FileInfo a && other is FileInfo b && a.ToString() == b.ToString();

    /// <summary>Path.toUri: the absolute path's file: URI.</summary>
    public static Uri ToUri(FileInfo p) => new(p.FullName);

    /// <summary>
    /// Path.normalize: without "." segments, and a name followed by ".." without either; a ".." at the start of a
    /// relative path stays. Not made absolute.
    /// </summary>
    public static FileInfo Normalize(FileInfo p)
    {
        var path = p.ToString();
        var separator = Path.DirectorySeparatorChar;
        var root = Path.GetPathRoot(path) ?? "";
        var names = new List<string>();
        foreach (var name in path[root.Length..].Split(separator, Path.AltDirectorySeparatorChar))
        {
            if (name.Length == 0 || name == ".") continue;
            if (name == ".." && names.Count > 0 && names[^1] != "..") names.RemoveAt(names.Count - 1);
            else if (name != ".." || root.Length == 0) names.Add(name);
        }
        // Java's empty path ("a/.." normalized) is ".": a FileInfo holds no empty path
        var normalized = root + string.Join(separator, names);
        return new FileInfo(normalized.Length == 0 ? "." : normalized);
    }
}

/// <summary>
/// The equality of Java's collections, which is of their elements: two lists with the same elements in the same order,
/// two sets with the same elements, two maps with the same entries. .NET's collections are equal by identity. A
/// collection whose class overrides Equals has its own; an array is equal by identity, as Java's.
/// </summary>
public static class JavaEquality
{
    private enum Kind { Other, List, Set, Map }

    private static readonly System.Collections.Concurrent.ConcurrentDictionary<Type, Kind> Kinds = new();

    private sealed class Comparer : IEqualityComparer<object>
    {
        internal static readonly Comparer Instance = new();

        bool IEqualityComparer<object>.Equals(object? a, object? b) => Equal(a, b);

        int IEqualityComparer<object>.GetHashCode(object o) => Hash(o);
    }

    /// <summary>a.equals(b), and Objects.equals(a, b), of collections.</summary>
    public static bool Equal(object? a, object? b)
    {
        if (ReferenceEquals(a, b)) return true;
        if (a is null || b is null) return false;
        var kind = KindOf(a);
        if (kind == Kind.Other) return a.Equals(b);
        if (kind != KindOf(b)) return false;
        var x = (System.Collections.IEnumerable)a;
        var y = (System.Collections.IEnumerable)b;
        switch (kind)
        {
            case Kind.List:
                return x.Cast<object?>().SequenceEqual(y.Cast<object?>(), Comparer.Instance!);
            case Kind.Set:
                return Elements(x).SetEquals(Elements(y));
            default:
                var entries = Entries(x);
                var others = Entries(y);
                return entries.Count == others.Count
                    && entries.All(e => others.TryGetValue(e.Key, out var v) && Equal(e.Value, v));
        }
    }

    /// <summary>o.hashCode(), the elements' combined as Java's List, Set and Map do; 0 for null.</summary>
    public static int Hash(object? o)
    {
        if (o is null) return 0;
        unchecked
        {
            int hash = 0;
            switch (KindOf(o))
            {
                case Kind.List:
                    hash = 1;
                    foreach (var e in (System.Collections.IEnumerable)o) hash = 31 * hash + Hash(e);
                    return hash;
                case Kind.Set:
                    foreach (var e in (System.Collections.IEnumerable)o) hash += Hash(e);
                    return hash;
                case Kind.Map:
                    foreach (var e in Entries((System.Collections.IEnumerable)o)) hash += Hash(e.Key) ^ Hash(e.Value);
                    return hash;
                default:
                    return o.GetHashCode();
            }
        }
    }

    private static readonly object Null = new();

    private static HashSet<object> Elements(System.Collections.IEnumerable set) =>
        new(set.Cast<object?>().Select(e => e ?? Null), Comparer.Instance);

    private static Dictionary<object, object?> Entries(System.Collections.IEnumerable map)
    {
        var entries = new Dictionary<object, object?>(Comparer.Instance);
        PropertyInfo? key = null, value = null;
        foreach (var e in map)
        {
            if (key?.DeclaringType != e.GetType())
            {
                key = e.GetType().GetProperty("Key");
                value = e.GetType().GetProperty("Value");
            }
            entries[key!.GetValue(e) ?? Null] = value!.GetValue(e);
        }
        return entries;
    }

    private static Kind KindOf(object o) => o is string or Array ? Kind.Other : Kinds.GetOrAdd(o.GetType(), type =>
    {
        if (type.GetMethod("Equals", new[] { typeof(object) })!.DeclaringType != typeof(object)) return Kind.Other;
        bool Is(Type generic) => type.GetInterfaces().Any(i => i.IsGenericType && i.GetGenericTypeDefinition() == generic);
        return Is(typeof(IDictionary<,>)) || Is(typeof(IReadOnlyDictionary<,>)) ? Kind.Map
            : Is(typeof(ISet<>)) || Is(typeof(IReadOnlySet<>)) ? Kind.Set
            : Is(typeof(IList<>)) || Is(typeof(IReadOnlyList<>)) ? Kind.List : Kind.Other;
    });
}

/// <summary>java.nio.file.FileVisitResult.</summary>
public enum JavaFileVisitResult { Continue, Terminate, SkipSubtree, SkipSiblings }

/// <summary>java.nio.file.FileVisitor: what JavaFiles.WalkFileTree calls.</summary>
public interface IJavaFileVisitor<T>
{
    JavaFileVisitResult PreVisitDirectory(T dir, JavaBasicFileAttributes attrs);

    JavaFileVisitResult VisitFile(T file, JavaBasicFileAttributes attrs);

    JavaFileVisitResult VisitFileFailed(T file, IOException exc);

    JavaFileVisitResult PostVisitDirectory(T dir, IOException? exc);
}

/// <summary>java.nio.file.SimpleFileVisitor: goes on, and throws what failed.</summary>
public class JavaSimpleFileVisitor<T> : IJavaFileVisitor<T>
{
    public virtual JavaFileVisitResult PreVisitDirectory(T dir, JavaBasicFileAttributes attrs) => JavaFileVisitResult.Continue;

    public virtual JavaFileVisitResult VisitFile(T file, JavaBasicFileAttributes attrs) => JavaFileVisitResult.Continue;

    public virtual JavaFileVisitResult VisitFileFailed(T file, IOException exc) => throw exc;

    public virtual JavaFileVisitResult PostVisitDirectory(T dir, IOException? exc) =>
        exc == null ? JavaFileVisitResult.Continue : throw exc;
}

/// <summary>java.nio.file.attribute.BasicFileAttributes, of a link itself.</summary>
public sealed class JavaBasicFileAttributes
{
    private readonly FileSystemInfo info;
    private readonly bool link;

    public JavaBasicFileAttributes(string path)
    {
        info = Directory.Exists(path) ? new DirectoryInfo(path) : new FileInfo(path);
        link = info.LinkTarget != null;
    }

    public bool IsDirectory() => !link && info is DirectoryInfo;

    public bool IsRegularFile() => !link && info is FileInfo;

    public bool IsSymbolicLink() => link;

    public bool IsOther() => false;

    public long Size() => info is FileInfo file ? file.Length : 0;

    public DateTimeOffset LastModifiedTime() => new(info.LastWriteTimeUtc, TimeSpan.Zero);

    public DateTimeOffset LastAccessTime() => new(info.LastAccessTimeUtc, TimeSpan.Zero);

    public DateTimeOffset CreationTime() => new(info.CreationTimeUtc, TimeSpan.Zero);
}

/// <summary>java.nio.file.DirectoryStream: a directory's entries, closed after use.</summary>
public sealed class JavaDirectoryStream<T> : IEnumerable<T>, IDisposable
{
    private readonly IEnumerable<T> entries;

    public JavaDirectoryStream(IEnumerable<T> entries) => this.entries = entries;

    public IEnumerator<T> GetEnumerator() => entries.GetEnumerator();

    System.Collections.IEnumerator System.Collections.IEnumerable.GetEnumerator() => GetEnumerator();

    public void Dispose() { }
}

/// <summary>Java's ClassLoader, an Assembly, where the program makes one of its own.</summary>
public static class JavaClassLoaders
{
    /// <summary>new ClassLoader(parent) { }: its parent; the bootstrap loader, the runtime's own library, for null.</summary>
    public static Assembly ChildOf(Assembly? parent) => parent ?? typeof(object).Assembly;
}

/// <summary>
/// java.lang.module's finder of the running system's modules. .NET has no modules, and its assemblies hold no class
/// files: it finds none.
/// </summary>
public sealed class JavaModuleFinder
{
    private static readonly JavaModuleFinder System = new();

    private JavaModuleFinder() { }

    public static JavaModuleFinder OfSystem() => System;

    public ISet<JavaModuleReference> FindAll() => new HashSet<JavaModuleReference>();
}

/// <summary>java.lang.module.ModuleReference: see JavaModuleFinder, which finds none.</summary>
public abstract class JavaModuleReference
{
    public abstract JavaModuleDescriptor Descriptor();

    public abstract JavaModuleReader Open();
}

/// <summary>java.lang.module.ModuleDescriptor: see JavaModuleFinder.</summary>
public abstract class JavaModuleDescriptor
{
    public abstract string Name();
}

/// <summary>java.lang.module.ModuleReader: see JavaModuleFinder.</summary>
public abstract class JavaModuleReader : IDisposable
{
    public abstract IEnumerable<string> List();

    public abstract JavaByteBuffer? Read(string name);

    public abstract void Close();

    public void Dispose()
    {
        Close();
        GC.SuppressFinalize(this);
    }
}

/// <summary>
/// Java's resources, Class.getResource and ClassLoader.getResourceAsStream, as an assembly's embedded resources. A
/// resource is found by its Java path: the manifest name that is the path (an EmbeddedResource with that LogicalName),
/// or that ends with it, with dots for slashes as MSBuild names them. A name without a leading slash is relative to
/// the class's package; of several matches, the one whose folders are most like the class's namespace wins. Its URL is
/// resource://assembly/manifest-name, which OpenStream reads, as it reads a file: URI.
/// </summary>
public static class JavaResources
{
    public const string Scheme = "resource";

    public static Uri? GetResource(Type type, string name) => Uri(type.Assembly, Find(type.Assembly, name, type.Namespace));

    public static Stream? GetResourceAsStream(Type type, string name) =>
        Open(type.Assembly, Find(type.Assembly, name, type.Namespace));

    /// <summary>A class loader's name is absolute, without its leading slash.</summary>
    public static Uri? GetResource(Assembly assembly, string name) => Uri(assembly, Find(assembly, "/" + name, null));

    public static Stream? GetResourceAsStream(Assembly assembly, string name) => Open(assembly, Find(assembly, "/" + name, null));

    public static Stream OpenStream(Uri uri)
    {
        if (uri.Scheme == Scheme)
        {
            var assembly = AppDomain.CurrentDomain.GetAssemblies()
                .FirstOrDefault(a => string.Equals(a.GetName().Name, System.Uri.UnescapeDataString(uri.Host),
                    StringComparison.OrdinalIgnoreCase)); // a URI's host is lower case
            var stream = assembly?.GetManifestResourceStream(System.Uri.UnescapeDataString(uri.AbsolutePath.TrimStart('/')));
            return stream ?? throw new FileNotFoundException(uri.ToString());
        }
        if (uri.IsFile) return File.OpenRead(uri.LocalPath);
        throw new NotSupportedException("reading " + uri);
    }

    private static Uri? Uri(Assembly assembly, string? manifestName) => manifestName == null ? null
        : new Uri(Scheme + "://" + System.Uri.EscapeDataString(assembly.GetName().Name!) + "/"
                  + System.Uri.EscapeDataString(manifestName));

    private static Stream? Open(Assembly assembly, string? manifestName) =>
        manifestName == null ? null : assembly.GetManifestResourceStream(manifestName);

    private static string? Find(Assembly assembly, string name, string? near)
    {
        var path = name.TrimStart('/');
        var dotted = path.Replace('/', '.');
        var candidates = assembly.GetManifestResourceNames()
            .Where(m => m == path || m.EndsWith("/" + path, StringComparison.Ordinal)
                        || m == dotted || m.EndsWith("." + dotted, StringComparison.Ordinal))
            .ToList();
        if (candidates.Count <= 1 || near == null || name.StartsWith('/'))
        {
            // an absolute name: the shortest match, the one closest to the root
            return candidates.OrderBy(m => m.Length).FirstOrDefault();
        }
        var segments = near.ToLowerInvariant().Split('.');
        return candidates.OrderByDescending(m => m.ToLowerInvariant().Split('.', '/').Count(s => segments.Contains(s)))
            .First();
    }
}

/// <summary>
/// Java's BlockingQueue, LinkedBlockingQueue and ArrayBlockingQueue: a list under a lock, first in first out as the
/// Queue's list is. Offer, PollFirst, PeekFirst and RemoveFirst are its own, atomic, where the list's are extensions;
/// Put and Take wait for room and for an element.
/// </summary>
public sealed class JavaBlockingQueue<T> : IList<T>
{
    private readonly List<T> items = new();
    private readonly int capacity;

    public JavaBlockingQueue() : this(int.MaxValue)
    {
    }

    public JavaBlockingQueue(int capacity)
    {
        if (capacity <= 0) throw new ArgumentException("capacity " + capacity);
        this.capacity = capacity;
    }

    public JavaBlockingQueue(IEnumerable<T> elements) : this()
    {
        items.AddRange(elements);
    }

    public int Count { get { lock (items) return items.Count; } }

    public bool IsReadOnly => false;

    public T this[int index]
    {
        get { lock (items) return items[index]; }
        set { lock (items) items[index] = value; }
    }

    public int RemainingCapacity() { lock (items) return capacity - items.Count; }

    /// <summary>Queue.add: an IllegalStateException, InvalidOperationException, when the queue is full.</summary>
    public void Add(T item)
    {
        if (!Offer(item)) throw new InvalidOperationException("Queue full");
    }

    public bool Offer(T item)
    {
        lock (items)
        {
            if (items.Count >= capacity) return false;
            items.Add(item);
            Monitor.PulseAll(items);
            return true;
        }
    }

    public bool Offer(T item, long timeout, JavaTimeUnit unit)
    {
        var deadline = DateTime.UtcNow + unit.ToTimeSpan(timeout);
        lock (items)
        {
            while (items.Count >= capacity)
            {
                var left = deadline - DateTime.UtcNow;
                if (left <= TimeSpan.Zero) return false;
                Monitor.Wait(items, left);
            }
            items.Add(item);
            Monitor.PulseAll(items);
            return true;
        }
    }

    public void Put(T item)
    {
        lock (items)
        {
            while (items.Count >= capacity) Monitor.Wait(items);
            items.Add(item);
            Monitor.PulseAll(items);
        }
    }

    public T Take()
    {
        lock (items)
        {
            while (items.Count == 0) Monitor.Wait(items);
            return Removed(0);
        }
    }

    public T? Poll(long timeout, JavaTimeUnit unit)
    {
        var deadline = DateTime.UtcNow + unit.ToTimeSpan(timeout);
        lock (items)
        {
            while (items.Count == 0)
            {
                var left = deadline - DateTime.UtcNow;
                if (left <= TimeSpan.Zero) return default;
                Monitor.Wait(items, left);
            }
            return Removed(0);
        }
    }

    public T? PollFirst() { lock (items) return items.Count == 0 ? default : Removed(0); }

    public T? PeekFirst() { lock (items) return items.Count == 0 ? default : items[0]; }

    public T RemoveFirst()
    {
        lock (items)
        {
            if (items.Count == 0) throw new InvalidOperationException("empty");
            return Removed(0);
        }
    }

    public int DrainTo(ICollection<T> target)
    {
        lock (items)
        {
            foreach (var x in items) target.Add(x);
            int n = items.Count;
            items.Clear();
            Monitor.PulseAll(items);
            return n;
        }
    }

    private T Removed(int index)
    {
        var x = items[index];
        items.RemoveAt(index);
        Monitor.PulseAll(items);
        return x;
    }

    public void Clear() { lock (items) { items.Clear(); Monitor.PulseAll(items); } }

    public bool Contains(T item) { lock (items) return items.Contains(item); }

    public void CopyTo(T[] array, int index) { lock (items) items.CopyTo(array, index); }

    public int IndexOf(T item) { lock (items) return items.IndexOf(item); }

    public void Insert(int index, T item)
    {
        lock (items)
        {
            if (items.Count >= capacity) throw new InvalidOperationException("Queue full");
            items.Insert(index, item);
            Monitor.PulseAll(items);
        }
    }

    public bool Remove(T item)
    {
        lock (items)
        {
            if (!items.Remove(item)) return false;
            Monitor.PulseAll(items);
            return true;
        }
    }

    public void RemoveAt(int index) { lock (items) Removed(index); }

    /// <summary>A snapshot, where Java's iterator is weakly consistent: it never throws for a concurrent change.</summary>
    public IEnumerator<T> GetEnumerator()
    {
        List<T> snapshot;
        lock (items) snapshot = new List<T>(items);
        return snapshot.GetEnumerator();
    }

    System.Collections.IEnumerator System.Collections.IEnumerable.GetEnumerator() => GetEnumerator();

    public override string ToString() { lock (items) return "[" + string.Join(", ", items) + "]"; }
}

/// <summary>
/// Java's PriorityQueue: Java's binary heap, so that its iteration order and the order of equal elements are Java's.
/// The head is [0]; Offer, PollFirst, PeekFirst and RemoveFirst are the Queue's methods, as on a list.
/// </summary>
public sealed class JavaPriorityQueue<T> : ICollection<T>
{
    private readonly List<T> heap;
    private readonly Comparison<T> comparison;

    public JavaPriorityQueue() : this(11, (Comparison<T>?) null)
    {
    }

    public JavaPriorityQueue(int initialCapacity) : this(initialCapacity, (Comparison<T>?) null)
    {
    }

    public JavaPriorityQueue(Comparison<T>? comparison) : this(11, comparison)
    {
    }

    public JavaPriorityQueue(int initialCapacity, Comparison<T>? comparison)
    {
        if (initialCapacity < 1) throw new ArgumentException("initialCapacity " + initialCapacity);
        heap = new List<T>(initialCapacity);
        this.comparison = comparison ?? JavaComparer<T>.Natural.Compare;
    }

    public JavaPriorityQueue(IEnumerable<T> elements) : this(11, (Comparison<T>?) null)
    {
        foreach (var x in elements) Add(x);
    }

    public int Count => heap.Count;

    public bool IsReadOnly => false;

    public T this[int index] => heap[index];

    public Comparison<T> Comparator() => comparison;

    public void Add(T item) => Offer(item);

    public bool Offer(T item)
    {
        if (item is null) throw new NullReferenceException();
        heap.Add(item);
        SiftUp(heap.Count - 1, item);
        return true;
    }

    public T? PeekFirst() => heap.Count == 0 ? default : heap[0];

    public T? PollFirst() => heap.Count == 0 ? default : RemoveFirst();

    public T RemoveFirst()
    {
        if (heap.Count == 0) throw new InvalidOperationException("empty");
        var result = heap[0];
        int last = heap.Count - 1;
        var x = heap[last];
        heap.RemoveAt(last);
        if (last > 0) SiftDown(0, x);
        return result;
    }

    public bool Remove(T item)
    {
        int i = IndexOf(item);
        if (i < 0) return false;
        RemoveAt(i);
        return true;
    }

    public bool Contains(T item) => IndexOf(item) >= 0;

    public void Clear() => heap.Clear();

    public void CopyTo(T[] array, int index) => heap.CopyTo(array, index);

    public IEnumerator<T> GetEnumerator() => heap.GetEnumerator();

    System.Collections.IEnumerator System.Collections.IEnumerable.GetEnumerator() => GetEnumerator();

    public override string ToString() => "[" + string.Join(", ", heap) + "]";

    private int IndexOf(T item)
    {
        if (item is null) return -1;
        var equality = EqualityComparer<T>.Default;
        for (int i = 0; i < heap.Count; i++) if (equality.Equals(item, heap[i])) return i;
        return -1;
    }

    private void RemoveAt(int i)
    {
        int last = heap.Count - 1;
        if (last == i)
        {
            heap.RemoveAt(i);
            return;
        }
        var moved = heap[last];
        heap.RemoveAt(last);
        SiftDown(i, moved);
        if (ReferenceEquals(heap[i], moved) || Equals(heap[i], moved)) SiftUp(i, moved);
    }

    private void SiftUp(int k, T x)
    {
        while (k > 0)
        {
            int parent = (k - 1) >>> 1;
            var e = heap[parent];
            if (comparison(x, e) >= 0) break;
            heap[k] = e;
            k = parent;
        }
        heap[k] = x;
    }

    private void SiftDown(int k, T x)
    {
        int n = heap.Count;
        int half = n >>> 1;
        while (k < half)
        {
            int child = (k << 1) + 1;
            var c = heap[child];
            int right = child + 1;
            if (right < n && comparison(c, heap[right]) > 0) c = heap[child = right];
            if (comparison(x, c) <= 0) break;
            heap[k] = c;
            k = child;
        }
        heap[k] = x;
    }
}

/// <summary>
/// Java's DecimalFormat, for the patterns .NET's custom numeric format strings share with it ("#,##0.00", "0.###E0",
/// "#%"): rounded half to even first, as Java's is, and "0" where no digit would show, a zero by "#", where .NET
/// prints nothing. The symbols are a culture's (DecimalFormatSymbols), by default the current one.
/// </summary>
public sealed class JavaDecimalFormat
{
    private string pattern = "";
    private int fractionDigits;
    private CultureInfo culture = CultureInfo.CurrentCulture;

    /// <summary>The default locale's general number pattern.</summary>
    public JavaDecimalFormat() : this("#,##0.###")
    {
    }

    public JavaDecimalFormat(string pattern) => ApplyPattern(pattern);

    public JavaDecimalFormat(string pattern, CultureInfo symbols) : this(pattern) => culture = symbols;

    /// <summary>DecimalFormat.applyPattern: the format's pattern from now on, its symbols kept.</summary>
    public void ApplyPattern(string pattern)
    {
        this.pattern = pattern;
        string number = pattern.Split(';')[0];
        int e = number.IndexOfAny(new[] { 'E', 'e' });
        if (e >= 0) number = number[..e];
        int point = number.IndexOf('.');
        fractionDigits = point < 0 ? 0 : number[(point + 1)..].Count(c => c == '0' || c == '#');
    }

    /// <summary>The pattern as applied; Java's toPattern gives its own normal form (":#00" for ":00").</summary>
    public string ToPattern() => pattern;

    public void SetDecimalFormatSymbols(CultureInfo symbols) => culture = symbols;

    public string Format(double number)
    {
        if (double.IsNaN(number)) return culture.NumberFormat.NaNSymbol;
        bool exponent = pattern.Contains('E') || pattern.Contains('e');
        bool percent = pattern.Contains('%');
        bool scaled = exponent || percent || pattern.Contains('‰');
        double rounded = !scaled && fractionDigits <= 15 ? Math.Round(number, fractionDigits, MidpointRounding.ToEven) : number;
        string s = rounded.ToString(pattern, culture);
        // "#" of 0: Java prints a 0 where no digit would show, .NET nothing; "#.##" of 0.5 is ".5" in both
        if (s.Length == 0) return "0";
        if (s == culture.NumberFormat.NegativeSign) return s + "0";
        return s;
    }

    public string Format(long number) => Format((double) number);

    public override string ToString() => pattern;
}

/// <summary>Java's MathContext: a precision in significant digits, 0 for unlimited, and a rounding.</summary>
public readonly record struct JavaMathContext(int Precision, MidpointRounding Rounding)
{
    public JavaMathContext(int precision) : this(precision, MidpointRounding.ToEven)
    {
    }

    public static readonly JavaMathContext Unlimited = new(0, MidpointRounding.ToEven);
    public static readonly JavaMathContext Decimal32 = new(7, MidpointRounding.ToEven);
    public static readonly JavaMathContext Decimal64 = new(16, MidpointRounding.ToEven);
    public static readonly JavaMathContext Decimal128 = new(34, MidpointRounding.ToEven);

    public int GetPrecision() => Precision;

    public MidpointRounding GetRoundingMode() => Rounding;
}

/// <summary>BigDecimal's operations with a MathContext, on C#'s decimal, whose precision is 28 or 29 digits.</summary>
public static class JavaDecimals
{
    /// <summary>BigDecimal.round: to the context's significant digits.</summary>
    public static decimal Round(this decimal value, JavaMathContext mc)
    {
        if (mc.Precision == 0 || value == 0m) return value;
        int digits = IntegerDigits(value);
        int scale = mc.Precision - digits;
        if (scale >= 0) return Math.Round(value, Math.Min(scale, 28), mc.Rounding);
        decimal factor = Pow10(-scale);
        return Math.Round(value / factor, 0, mc.Rounding) * factor;
    }

    /// <summary>
    /// BigDecimal.sqrt: rounded to the context; an exact root's trailing zeros stripped down to half the value's scale,
    /// Java's preferred scale.
    /// </summary>
    public static decimal Sqrt(this decimal value, JavaMathContext mc)
    {
        if (value < 0m) throw new ArithmeticException("Attempted square root of negative BigDecimal");
        if (value == 0m) return 0m;
        decimal x = (decimal) Math.Sqrt((double) value);
        for (int i = 0; i < 4; i++) x = (x + value / x) / 2m;
        decimal r = x.Round(mc);
        if (r * r != value) return r;
        int preferred = value.Scale / 2;
        decimal stripped = r / 1.0000000000000000000000000000m;
        return stripped.Scale >= preferred ? stripped : stripped + new decimal(0, 0, 0, false, (byte) preferred);
    }

    /// <summary>BigDecimal.divide(divisor, mc).</summary>
    public static decimal Divide(this decimal value, decimal divisor, JavaMathContext mc) => (value / divisor).Round(mc);

    /// <summary>BigDecimal.valueOf(long, int): unscaled × 10^-scale, keeping the scale, as Java's does.</summary>
    public static decimal ValueOf(long unscaled, int scale)
    {
        if (scale < 0) return unscaled * Pow10(-scale);
        if (scale > 28) throw new OverflowException("scale " + scale + " is beyond decimal's 28");
        int[] bits = decimal.GetBits(Math.Abs((decimal) unscaled));
        return new decimal(bits[0], bits[1], bits[2], unscaled < 0, (byte) scale);
    }


    private static int IntegerDigits(decimal value)
    {
        decimal a = Math.Abs(value);
        int digits = 0;
        if (a >= 1m)
        {
            while (a >= 1m) { a /= 10m; digits++; }
            return digits;
        }
        while (a < 0.1m) { a *= 10m; digits--; }
        return digits;
    }

    private static decimal Pow10(int n)
    {
        decimal p = 1m;
        for (int i = 0; i < n; i++) p *= 10m;
        return p;
    }
}

/// <summary>
/// Java's SecureRandom is .NET's RandomNumberGenerator: the members java.util.Random's mapping writes (Next,
/// NextInt64, NextDouble, NextSingle, NextBytes), from the cryptographic generator.
/// </summary>
public static class JavaSecureRandoms
{
    /// <summary>SecureRandom.getSeed: random bytes of the given length.</summary>
    public static JavaByte[] GetSeed(int numBytes) => RandomNumberGenerator.GetBytes(numBytes).AsSigned();

    public static JavaByte[] GenerateSeed(this RandomNumberGenerator rng, int numBytes) => GetSeed(numBytes);

    public static int Next(this RandomNumberGenerator rng) => RandomNumberGenerator.GetInt32(int.MaxValue);

    public static int Next(this RandomNumberGenerator rng, int bound) => RandomNumberGenerator.GetInt32(bound);

    public static int Next(this RandomNumberGenerator rng, int origin, int bound) =>
        RandomNumberGenerator.GetInt32(origin, bound);

    public static long NextInt64(this RandomNumberGenerator rng)
    {
        Span<byte> bytes = stackalloc byte[8];
        rng.GetBytes(bytes);
        return BitConverter.ToInt64(bytes);
    }

    /// <summary>53 random bits, as Java's nextDouble: in [0, 1).</summary>
    public static double NextDouble(this RandomNumberGenerator rng) => ((ulong) rng.NextInt64() >> 11) * (1.0 / (1UL << 53));

    /// <summary>24 random bits, as Java's nextFloat: in [0, 1).</summary>
    public static float NextSingle(this RandomNumberGenerator rng) =>
        RandomNumberGenerator.GetInt32(1 << 24) * (1.0f / (1 << 24));

    public static void NextBytes(this RandomNumberGenerator rng, JavaByte[] bytes) =>
        rng.GetBytes(MemoryMarshal.Cast<JavaByte, byte>(bytes.AsSpan()));
}

/// <summary>
/// Integer.parseInt and Long.parseLong with a radix, as Java: an optional sign, digits of radix 2 to 36 (either case),
/// a value in range; anything else NumberFormatException's FormatException.
/// </summary>
public static class JavaNumbers
{
    public static int ParseInt(string s, int radix) => (int) Parse(s, radix, int.MinValue, int.MaxValue);

    public static long ParseLong(string s, int radix) => Parse(s, radix, long.MinValue, long.MaxValue);

    private static long Parse(string s, int radix, long min, long max)
    {
        if (s == null) throw new FormatException("Cannot parse null string: null");
        if (radix < 2 || radix > 36) throw new FormatException("radix " + radix + " out of range");
        int i = 0;
        bool negative = false;
        if (s.Length > 0 && (s[0] == '-' || s[0] == '+')) { negative = s[0] == '-'; i = 1; }
        if (i >= s.Length) throw new FormatException("For input string: \"" + s + "\"");
        // accumulated negatively, as Java does, so that the minimum fits
        long limit = negative ? min : -max;
        long multmin = limit / radix;
        long result = 0;
        for (; i < s.Length; i++)
        {
            int d = Digit(s[i]);
            if (d < 0 || d >= radix || result < multmin) throw new FormatException("For input string: \"" + s + "\"");
            result *= radix;
            if (result < limit + d) throw new FormatException("For input string: \"" + s + "\"");
            result -= d;
        }
        return negative ? result : -result;
    }

    private static int Digit(char c) =>
        c >= '0' && c <= '9' ? c - '0' : c >= 'a' && c <= 'z' ? c - 'a' + 10 : c >= 'A' && c <= 'Z' ? c - 'A' + 10 : -1;
}

/// <summary>
/// java.util.regex.Pattern's flags, as Java declares them, and compile with flags: .NET's RegexOptions of them.
/// </summary>
public static class JavaPatterns
{
    public const int UNIX_LINES = 1, CASE_INSENSITIVE = 2, COMMENTS = 4, MULTILINE = 8, LITERAL = 16, DOTALL = 32,
        UNICODE_CASE = 64, CANON_EQ = 128, UNICODE_CHARACTER_CLASS = 256;

    public static Regex Compile(string regex, int flags)
    {
        var options = RegexOptions.None;
        if ((flags & CASE_INSENSITIVE) != 0) options |= RegexOptions.IgnoreCase | RegexOptions.CultureInvariant;
        if ((flags & COMMENTS) != 0) options |= RegexOptions.IgnorePatternWhitespace;
        if ((flags & MULTILINE) != 0) options |= RegexOptions.Multiline;
        if ((flags & DOTALL) != 0) options |= RegexOptions.Singleline;
        return new Regex((flags & LITERAL) != 0 ? Regex.Escape(regex) : regex, options);
    }

    /// <summary>Pattern.flags: those Compile kept, as Java's.</summary>
    public static int Flags(Regex regex)
    {
        int flags = 0;
        if ((regex.Options & RegexOptions.IgnoreCase) != 0) flags |= CASE_INSENSITIVE;
        if ((regex.Options & RegexOptions.IgnorePatternWhitespace) != 0) flags |= COMMENTS;
        if ((regex.Options & RegexOptions.Multiline) != 0) flags |= MULTILINE;
        if ((regex.Options & RegexOptions.Singleline) != 0) flags |= DOTALL;
        return flags;
    }
}

/// <summary>
/// Java's charset names as .NET encodings: .NET knows the IANA names (UTF-16BE, ISO-8859-1), and with its code pages
/// registered the Windows ones (cp1252 is windows-1252). An unknown name: UnsupportedEncodingException's ArgumentException.
/// </summary>
/// <summary>java.nio.charset.CodingErrorAction, for JavaCharsets.OnUnmappableCharacter.</summary>
public enum JavaCodingErrorAction
{
    IGNORE,
    REPLACE,
    REPORT,
}

public static class JavaCharsets
{
    static JavaCharsets() => Encoding.RegisterProvider(CodePagesEncodingProvider.Instance);

    /// <summary>
    /// A writer's encoding: Java's writers write no byte order mark for UTF-8 or UTF-32, where .NET's Encoding.UTF8
    /// has a preamble that a StreamWriter writes at a stream's start.
    /// </summary>
    public static Encoding ForWriter(Encoding charset) => charset switch
    {
        UTF8Encoding => new UTF8Encoding(false),
        UTF32Encoding => new UTF32Encoding(charset.CodePage == 12001, false),
        _ => charset,
    };

    public static Encoding ForName(string name)
    {
        string n = name.StartsWith("cp", StringComparison.OrdinalIgnoreCase) && int.TryParse(name.AsSpan(2), out var page)
            ? "windows-" + page : name;
        return n.ToUpperInvariant() switch
        {
            "UTF-8" or "UTF8" => new UTF8Encoding(false),
            "UTF-16BE" => new UnicodeEncoding(true, false),
            "UTF-16LE" => new UnicodeEncoding(false, false),
            _ => Encoding.GetEncoding(n),
        };
    }

    /// <summary>Charset.isSupported: a name ForName knows.</summary>
    public static bool IsSupported(string name)
    {
        try { ForName(name); return true; }
        catch (ArgumentException) { return false; }
        catch (NotSupportedException) { return false; }
    }

    /// <summary>Charset.name and displayName: Java's canonical name (UTF-8, ISO-8859-1), where .NET's WebName is lower case.</summary>
    public static string Name(Encoding encoding)
    {
        string web = encoding.WebName;
        return web.ToLowerInvariant() switch
        {
            "utf-8" => "UTF-8",
            "us-ascii" => "US-ASCII",
            "utf-16be" => "UTF-16BE",
            "utf-16" => "UTF-16LE", // Encoding.Unicode, ForName's UTF-16LE
            "utf-32" => "UTF-32LE",
            "utf-32be" => "UTF-32BE",
            "shift_jis" => "Shift_JIS",
            "big5" => "Big5",
            var w when w.StartsWith("iso-", StringComparison.Ordinal) || w.StartsWith("euc-", StringComparison.Ordinal)
                       || w.StartsWith("koi8-", StringComparison.Ordinal) || w.StartsWith("gb", StringComparison.Ordinal)
                => web.ToUpperInvariant(),
            _ => web, // windows-1252, as Java's
        };
    }

    /// <summary>CharsetEncoder.canEncode: the encoding writes the text without a replacement.</summary>
    public static bool CanEncode(Encoding encoding, string text)
    {
        var strict = (Encoding) encoding.Clone();
        strict.EncoderFallback = EncoderFallback.ExceptionFallback;
        try { strict.GetByteCount(text); return true; }
        catch (EncoderFallbackException) { return false; }
    }

    /// <summary>CharsetEncoder.canEncode of a char: a lone surrogate cannot be.</summary>
    public static bool CanEncode(Encoding encoding, char c) => !char.IsSurrogate(c) && CanEncode(encoding, c.ToString());

    /// <summary>
    /// Charset.newDecoder: Java's decoder reports malformed input (CharacterCodingException), the encoding throws
    /// (DecoderFallbackException) where it would replace.
    /// </summary>
    /// <summary>
    /// Charset.newEncoder: an encoder of its own, whose action on an unmappable character OnUnmappableCharacter sets;
    /// it replaces one, where Java's new encoder reports it.
    /// </summary>
    public static Encoding NewEncoder(Encoding encoding) => (Encoding) encoding.Clone();

    /// <summary>CharsetEncoder.onUnmappableCharacter: IGNORE drops the character, REPLACE writes '?', REPORT throws.</summary>
    public static Encoding OnUnmappableCharacter(Encoding encoder, JavaCodingErrorAction action)
    {
        encoder.EncoderFallback = action switch
        {
            JavaCodingErrorAction.IGNORE => new EncoderReplacementFallback(""),
            JavaCodingErrorAction.REPLACE => new EncoderReplacementFallback("?"),
            _ => EncoderFallback.ExceptionFallback,
        };
        return encoder;
    }

    /// <summary>CharsetEncoder.encode and Charset.encode of the text (a wrapped CharBuffer): a buffer of its bytes.</summary>
    public static JavaByteBuffer Encode(Encoding encoder, string text) =>
        JavaByteBuffer.Wrap((JavaByte[]) (object) encoder.GetBytes(text));

    /// <summary>CharsetEncoder.encode of a CharBuffer: its remaining chars, which it is read past.</summary>
    public static JavaByteBuffer Encode(Encoding encoder, JavaCharBuffer chars)
    {
        string text = chars.ToString();
        chars.Position(chars.Limit());
        return Encode(encoder, text);
    }

    /// <summary>CharsetEncoder.reset: an Encoding keeps no state between encode calls; the encoder itself.</summary>
    public static Encoding Reset(Encoding encoder) => encoder;

    public static Encoding NewDecoder(Encoding encoding)
    {
        var strict = (Encoding) encoding.Clone();
        strict.DecoderFallback = DecoderFallback.ExceptionFallback;
        return strict;
    }

    /// <summary>CharsetDecoder.decode of a wrapped array: its bytes as text.</summary>
    public static string Decode(Encoding decoder, ArraySegment<byte> bytes) =>
        decoder.GetString(bytes.Array!, bytes.Offset, bytes.Count);

    /// <summary>
    /// Charset.decode and CharsetDecoder.decode of a ByteBuffer: its remaining bytes as text, which it is read past. A
    /// string, where Java's is a CharBuffer, whose toString it is.
    /// </summary>
    public static string Decode(Encoding decoder, JavaByteBuffer bytes)
    {
        string text = Decode(decoder, bytes.RemainingSegment());
        bytes.Position(bytes.Limit());
        return text;
    }

    /// <summary>Charset.canEncode: every encoding .NET offers encodes, where Java has a few charsets that only decode.</summary>
    public static bool CanEncode(Encoding encoding) => true;
}

/// <summary>Java's seeded and split random generators as .NET's Random.</summary>
public static class JavaRandoms
{
    /// <summary>A long seed as Random's int one.</summary>
    public static int Seed(long seed) => unchecked((int) (seed ^ (seed >>> 32)));

    /// <summary>SplittableGenerator.split: a new generator, seeded from this one.</summary>
    public static Random Split(this Random random) => new Random(Seed(random.NextInt64()));

    /// <summary>RandomGenerator.nextDouble(origin, bound).</summary>
    public static double NextDouble(this Random random, double origin, double bound)
    {
        if (!(origin < bound)) throw new ArgumentException("bound must be greater than origin");
        double r = origin + random.NextDouble() * (bound - origin);
        return r < bound ? r : Math.BitDecrement(bound);
    }

    /// <summary>RandomGenerator.nextFloat(bound).</summary>
    public static float NextSingle(this Random random, float bound) => random.NextSingle(0f, bound);

    /// <summary>RandomGenerator.nextFloat(origin, bound).</summary>
    public static float NextSingle(this Random random, float origin, float bound)
    {
        if (!(origin < bound)) throw new ArgumentException("bound must be greater than origin");
        float r = origin + random.NextSingle() * (bound - origin);
        return r < bound ? r : MathF.BitDecrement(bound);
    }

    /// <summary>Random.nextGaussian: Box and Muller's transform, mean 0 and standard deviation 1.</summary>
    public static double NextGaussian(this Random random)
    {
        double u = 1.0 - random.NextDouble();
        double v = random.NextDouble();
        return Math.Sqrt(-2.0 * Math.Log(u)) * Math.Cos(2.0 * Math.PI * v);
    }

    public static double NextGaussian(this Random random, double mean, double stddev)
    {
        if (stddev < 0.0) throw new ArgumentException("standard deviation must be non-negative");
        return mean + stddev * random.NextGaussian();
    }

    /// <summary>Random.nextBytes of Java's signed bytes.</summary>
    public static void NextBytes(this Random random, JavaByte[] bytes) => random.NextBytes(MemoryMarshal.Cast<JavaByte, byte>(bytes.AsSpan()));
}

/// <summary>
/// Java's unchecked conversion of a functional interface to other type arguments, Function&lt;Object, Object&gt; as a
/// Function&lt;A, Object&gt;: C# converts no Func to another's type arguments (CS0029, CS0030), so the value is wrapped,
/// evaluated once, its arguments and result cast at each call as Java's erasure has them. Not the same object: one that
/// the code compares by reference is another.
/// </summary>
public static class JavaDelegates
{
    public static Func<R2> Cast<R1, R2>(Func<R1> f) => () => (R2) (object) f()!;

    public static Func<P2, R2> Cast<P1, R1, P2, R2>(Func<P1, R1> f) => x => (R2) (object) f((P1) (object) x!)!;

    public static Func<P2, Q2, R2> Cast<P1, Q1, R1, P2, Q2, R2>(Func<P1, Q1, R1> f) =>
        (x, y) => (R2) (object) f((P1) (object) x!, (Q1) (object) y!)!;

    public static Func<P2, Q2, S2, R2> Cast<P1, Q1, S1, R1, P2, Q2, S2, R2>(Func<P1, Q1, S1, R1> f) =>
        (x, y, z) => (R2) (object) f((P1) (object) x!, (Q1) (object) y!, (S1) (object) z!)!;

    public static Action<P2> Cast<P1, P2>(Action<P1> f) => x => f((P1) (object) x!);

    public static Action<P2, Q2> Cast<P1, Q1, P2, Q2>(Action<P1, Q1> f) => (x, y) => f((P1) (object) x!, (Q1) (object) y!);
}

// ---------------------------------------------------------------------------------------------------- java.security

/// <summary>
/// java.security's GeneralSecurityException, the root of its checked exceptions; Java's catch of one catches its
/// subclasses here, NoSuchAlgorithmException's (MessageDigest, Signature) and the certificates' among them.
/// </summary>
/// <summary>java.text.ParseException: a message and the offset where parsing failed (iText commons's DateTimeUtil).</summary>
public class JavaParseException : Exception
{
    private readonly int errorOffset;

    public JavaParseException(string? message, int errorOffset) : base(message) => this.errorOffset = errorOffset;

    public int GetErrorOffset() => errorOffset;
}

/// <summary>
/// java.text.DateFormat: formats and parses a JavaDate with a calendar, whose zone and leniency are the format's.
/// The factories are SimpleDateFormat's patterns of Locale.US.
/// </summary>
public abstract class JavaDateFormat : ICloneable
{
    public const int FULL = 0, LONG = 1, MEDIUM = 2, SHORT = 3, DEFAULT = MEDIUM;

    protected JavaCalendar calendar = new JavaGregorianCalendar();

    public abstract string Format(JavaDate date);

    public abstract JavaDate Parse(string source);

    public JavaCalendar GetCalendar() => calendar;

    public void SetCalendar(JavaCalendar value) => calendar = value;

    public JavaTimeZone GetTimeZone() => calendar.GetTimeZone();

    public void SetTimeZone(JavaTimeZone zone) => calendar.SetTimeZone(zone);

    public bool IsLenient() => calendar.IsLenient();

    public void SetLenient(bool lenient) => calendar.SetLenient(lenient);

    private static readonly string[] DatePatterns = { "EEEE, MMMM d, y", "MMMM d, y", "MMM d, y", "M/d/yy" };
    private static readonly string[] TimePatterns = { "h:mm:ss a zzzz", "h:mm:ss a z", "h:mm:ss a", "h:mm a" };

    public static JavaDateFormat GetDateInstance() => GetDateInstance(DEFAULT);

    public static JavaDateFormat GetDateInstance(int style) => new JavaSimpleDateFormat(DatePatterns[style]);

    public static JavaDateFormat GetDateInstance(int style, CultureInfo locale) =>
        new JavaSimpleDateFormat(DatePatterns[style], locale);

    public static JavaDateFormat GetTimeInstance() => GetTimeInstance(DEFAULT);

    public static JavaDateFormat GetTimeInstance(int style) => new JavaSimpleDateFormat(TimePatterns[style]);

    public static JavaDateFormat GetDateTimeInstance() => GetDateTimeInstance(DEFAULT, DEFAULT);

    public static JavaDateFormat GetDateTimeInstance(int dateStyle, int timeStyle) =>
        new JavaSimpleDateFormat(DatePatterns[dateStyle] + ", " + TimePatterns[timeStyle]);

    public static JavaDateFormat GetInstance() => GetDateTimeInstance(SHORT, SHORT);

    public virtual object Clone()
    {
        var copy = (JavaDateFormat) MemberwiseClone();
        copy.calendar = (JavaCalendar) calendar.Clone();
        return copy;
    }
}

/// <summary>
/// java.text.SimpleDateFormat: Java's pattern letters (G y Y M L d D E u a H k K h m s S z Z X w W F), quoted text
/// between apostrophes. Names are the culture's (English by default, as Java's Locale.US); a zone is written as
/// GMT+hh:mm where Java writes an abbreviation (CET), but for UTC and GMT. Parsing reads a number field's digits, as
/// many as its letters when another number field follows without text between, and a two-digit yy in the century
/// around now; text left after the pattern is ignored, as Java's parse(String) does.
/// </summary>
public class JavaSimpleDateFormat : JavaDateFormat
{
    private string pattern = "";
    private readonly CultureInfo culture;
    private List<(char letter, int count, string? text)> tokens = new();

    public JavaSimpleDateFormat() : this("M/d/yy, h:mm a") { }

    public JavaSimpleDateFormat(string pattern) : this(pattern, CultureInfo.InvariantCulture) { }

    public JavaSimpleDateFormat(string pattern, CultureInfo locale)
    {
        culture = locale.Name == "" ? CultureInfo.GetCultureInfo("en-US") : locale;
        ApplyPattern(pattern);
    }

    public string ToPattern() => pattern;

    public void ApplyPattern(string value)
    {
        var list = new List<(char, int, string?)>();
        var text = new StringBuilder();
        int i = 0;
        while (i < value.Length)
        {
            char c = value[i];
            if (c == '\'')
            {
                if (i + 1 < value.Length && value[i + 1] == '\'') { text.Append('\''); i += 2; continue; }
                int end = value.IndexOf('\'', i + 1);
                while (end >= 0 && end + 1 < value.Length && value[end + 1] == '\'')
                {
                    text.Append(value, i + 1, end - i - 1).Append('\'');
                    i = end + 1;
                    end = value.IndexOf('\'', i + 1);
                }
                if (end < 0) throw new ArgumentException("Unterminated quote");
                text.Append(value, i + 1, end - i - 1);
                i = end + 1;
            }
            else if (c is >= 'a' and <= 'z' or >= 'A' and <= 'Z')
            {
                if ("GyYMLdDEuaHkKhmsSzZXwWF".IndexOf(c) < 0) throw new ArgumentException("Illegal pattern character '" + c + "'");
                if (text.Length > 0) { list.Add(('\0', 0, text.ToString())); text.Clear(); }
                int n = 1;
                while (i + n < value.Length && value[i + n] == c) n++;
                list.Add((c, n, null));
                i += n;
            }
            else { text.Append(c); i++; }
        }
        if (text.Length > 0) list.Add(('\0', 0, text.ToString()));
        pattern = value;
        tokens = list;
    }

    private DateTimeFormatInfo Names => culture.DateTimeFormat;

    public override string Format(JavaDate date)
    {
        var c = (JavaCalendar) calendar.Clone();
        c.SetTime(date);
        var sb = new StringBuilder();
        foreach (var (letter, n, text) in tokens)
        {
            if (text != null) { sb.Append(text); continue; }
            switch (letter)
            {
                case 'G': sb.Append(c.Get(JavaCalendar.ERA) == 1 ? "AD" : "BC"); break;
                case 'y':
                case 'Y':
                    int year = c.Get(JavaCalendar.YEAR);
                    sb.Append(n == 2 ? (year % 100).ToString("00") : Pad(year, n));
                    break;
                case 'M':
                case 'L':
                    int month = c.Get(JavaCalendar.MONTH);
                    sb.Append(n >= 4 ? Names.MonthNames[month] : n == 3 ? Names.AbbreviatedMonthNames[month] : Pad(month + 1, n));
                    break;
                case 'd': sb.Append(Pad(c.Get(JavaCalendar.DAY_OF_MONTH), n)); break;
                case 'D': sb.Append(Pad(c.Get(JavaCalendar.DAY_OF_YEAR), n)); break;
                case 'E':
                    int dow = c.Get(JavaCalendar.DAY_OF_WEEK) - 1;
                    sb.Append(n >= 4 ? Names.DayNames[dow] : Names.AbbreviatedDayNames[dow]);
                    break;
                case 'u': sb.Append(Pad((c.Get(JavaCalendar.DAY_OF_WEEK) + 5) % 7 + 1, n)); break;
                case 'a': sb.Append(c.Get(JavaCalendar.AM_PM) == 0 ? "AM" : "PM"); break;
                case 'H': sb.Append(Pad(c.Get(JavaCalendar.HOUR_OF_DAY), n)); break;
                case 'k': sb.Append(Pad(c.Get(JavaCalendar.HOUR_OF_DAY) == 0 ? 24 : c.Get(JavaCalendar.HOUR_OF_DAY), n)); break;
                case 'K': sb.Append(Pad(c.Get(JavaCalendar.HOUR), n)); break;
                case 'h': sb.Append(Pad(c.Get(JavaCalendar.HOUR) == 0 ? 12 : c.Get(JavaCalendar.HOUR), n)); break;
                case 'm': sb.Append(Pad(c.Get(JavaCalendar.MINUTE), n)); break;
                case 's': sb.Append(Pad(c.Get(JavaCalendar.SECOND), n)); break;
                case 'S': sb.Append(Pad(c.Get(JavaCalendar.MILLISECOND), n)); break;
                case 'w': sb.Append(Pad(c.Get(JavaCalendar.WEEK_OF_YEAR), n)); break;
                case 'W': sb.Append(Pad(c.Get(JavaCalendar.WEEK_OF_MONTH), n)); break;
                case 'F': sb.Append(Pad(c.Get(JavaCalendar.DAY_OF_WEEK_IN_MONTH), n)); break;
                case 'z':
                case 'Z':
                case 'X':
                    int offset = c.Get(JavaCalendar.ZONE_OFFSET) + c.Get(JavaCalendar.DST_OFFSET);
                    sb.Append(Zone(letter, n, offset, c.GetTimeZone().GetID()));
                    break;
            }
        }
        return sb.ToString();
    }

    private static string Pad(int value, int count) =>
        value < 0 ? "-" + Pad(-value, count) : value.ToString(CultureInfo.InvariantCulture).PadLeft(count, '0');

    private static string Zone(char letter, int n, int offset, string id)
    {
        string sign = offset < 0 ? "-" : "+";
        int minutes = Math.Abs(offset) / 60000;
        string hh = (minutes / 60).ToString("00"), mm = (minutes % 60).ToString("00");
        return letter switch
        {
            'z' => offset == 0 && (id == "UTC" || id == "GMT") ? id : "GMT" + sign + hh + ":" + mm,
            'Z' => sign + hh + mm,
            _ => offset == 0 ? "Z" : n == 1 ? sign + hh : n == 2 ? sign + hh + mm : sign + hh + ":" + mm,
        };
    }

    private static bool IsNumber(char letter) => "yYMLdDuHkKhmswWFS".IndexOf(letter) >= 0;

    public override JavaDate Parse(string source)
    {
        var c = (JavaCalendar) calendar.Clone();
        c.Clear();
        int pos = 0;
        bool pm = false, hasAmPm = false;
        int hour12 = -1;
        for (int t = 0; t < tokens.Count; t++)
        {
            var (letter, n, text) = tokens[t];
            if (text != null)
            {
                if (string.CompareOrdinal(source, pos, text, 0, text.Length) != 0) throw Fail(source, pos);
                pos += text.Length;
                continue;
            }
            int start = pos;
            if (IsNumber(letter) && !(n >= 3 && letter is 'M' or 'L'))
            {
                bool abutting = t + 1 < tokens.Count && tokens[t + 1].text == null && IsNumber(tokens[t + 1].letter);
                bool negative = pos < source.Length && source[pos] == '-' && letter is 'y' or 'Y';
                if (negative) pos++;
                int digitsStart = pos;
                while (pos < source.Length && char.IsDigit(source[pos]) && (!abutting || pos - digitsStart < n)) pos++;
                if (pos == digitsStart) throw Fail(source, start);
                int value = int.Parse(source.AsSpan(digitsStart, pos - digitsStart), NumberStyles.None, CultureInfo.InvariantCulture);
                if (negative) value = -value;
                switch (letter)
                {
                    case 'y':
                    case 'Y':
                        if (n <= 2 && pos - digitsStart == 2 && !negative)
                        {
                            int now = DateTime.Now.Year - 80;
                            value += now / 100 * 100;
                            if (value < now) value += 100;
                        }
                        c.Set(JavaCalendar.YEAR, value);
                        break;
                    case 'M':
                    case 'L': c.Set(JavaCalendar.MONTH, value - 1); break;
                    case 'd': c.Set(JavaCalendar.DAY_OF_MONTH, value); break;
                    case 'D': c.Set(JavaCalendar.DAY_OF_YEAR, value); break;
                    case 'H': c.Set(JavaCalendar.HOUR_OF_DAY, value); break;
                    case 'k': c.Set(JavaCalendar.HOUR_OF_DAY, value == 24 ? 0 : value); break;
                    case 'K': hour12 = value; break;
                    case 'h': hour12 = value == 12 ? 0 : value; break;
                    case 'm': c.Set(JavaCalendar.MINUTE, value); break;
                    case 's': c.Set(JavaCalendar.SECOND, value); break;
                    case 'S': c.Set(JavaCalendar.MILLISECOND, value); break;
                }
                continue;
            }
            switch (letter)
            {
                case 'M':
                case 'L':
                    c.Set(JavaCalendar.MONTH, Match(source, ref pos, Names.MonthNames, Names.AbbreviatedMonthNames));
                    break;
                case 'E': Match(source, ref pos, Names.DayNames, Names.AbbreviatedDayNames); break;
                case 'a':
                    int ampm = Match(source, ref pos, new[] { "AM", "PM" }, new[] { "AM", "PM" });
                    hasAmPm = true;
                    pm = ampm == 1;
                    break;
                case 'G': c.Set(JavaCalendar.ERA, Match(source, ref pos, new[] { "BC", "AD" }, new[] { "BC", "AD" })); break;
                default:
                    if (!ParseZone(source, ref pos, c)) throw Fail(source, start);
                    break;
            }
        }
        if (hour12 >= 0)
        {
            c.Set(JavaCalendar.HOUR, hour12);
            c.Set(JavaCalendar.AM_PM, pm ? 1 : 0);
        }
        else if (hasAmPm) c.Set(JavaCalendar.AM_PM, pm ? 1 : 0);
        try { return c.GetTime(); }
        catch (ArgumentException) { throw Fail(source, pos); }
    }

    private static JavaParseException Fail(string source, int pos) =>
        new("Unparseable date: \"" + source + "\"", pos);

    private int Match(string source, ref int pos, string[] full, string[] shortNames)
    {
        foreach (var names in new[] { full, shortNames })
        {
            for (int i = 0; i < names.Length; i++)
            {
                string name = names[i];
                if (name.Length > 0 && string.Compare(source, pos, name, 0, name.Length, true, culture) == 0
                    && pos + name.Length <= source.Length)
                {
                    pos += name.Length;
                    return i;
                }
            }
        }
        throw Fail(source, pos);
    }

    private static bool ParseZone(string source, ref int pos, JavaCalendar c)
    {
        int p = pos;
        if (p < source.Length && source[p] == 'Z')
        {
            pos = p + 1;
            SetOffset(c, 0);
            return true;
        }
        bool named = false;
        foreach (string id in new[] { "GMT", "UTC" })
        {
            if (string.CompareOrdinal(source, p, id, 0, 3) == 0) { p += 3; named = true; break; }
        }
        if (p < source.Length && (source[p] == '+' || source[p] == '-'))
        {
            int sign = source[p] == '-' ? -1 : 1;
            int q = p + 1, digits = q;
            while (q < source.Length && char.IsDigit(source[q]) && q - digits < 4) q++;
            int hours, minutes = 0;
            if (q < source.Length && source[q] == ':' && q - digits is 1 or 2)
            {
                hours = int.Parse(source.AsSpan(digits, q - digits));
                int m = q + 1;
                if (m + 2 > source.Length || !char.IsDigit(source[m]) || !char.IsDigit(source[m + 1])) return false;
                minutes = int.Parse(source.AsSpan(m, 2));
                q = m + 2;
            }
            else if (q - digits == 4) { hours = int.Parse(source.AsSpan(digits, 2)); minutes = int.Parse(source.AsSpan(digits + 2, 2)); }
            else if (q - digits is 1 or 2) hours = int.Parse(source.AsSpan(digits, q - digits));
            else return false;
            pos = q;
            SetOffset(c, sign * (hours * 3600000 + minutes * 60000));
            return true;
        }
        if (named)
        {
            pos = p;
            SetOffset(c, 0);
            return true;
        }
        int end = p;
        while (end < source.Length && (char.IsLetter(source[end]) || source[end] == '/' || source[end] == '_')) end++;
        if (end == p) return false;
        var zone = JavaTimeZone.GetTimeZone(source.Substring(p, end - p));
        if (zone.GetID() == "GMT") return false;
        c.SetTimeZone(zone);
        pos = end;
        return true;
    }

    private static void SetOffset(JavaCalendar c, int offset)
    {
        c.Set(JavaCalendar.ZONE_OFFSET, offset);
        c.Set(JavaCalendar.DST_OFFSET, 0);
    }

    public override string ToString() => pattern;
}

/// <summary>
/// java.text.MessageFormat: {n} is the n-th argument, a number as NumberFormat's (#,##0.###), a JavaDate as
/// DateFormat's SHORT date and time, null as "null"; {n,number}, {n,number,integer|percent|pattern}, {n,date[,style
/// or pattern]} and {n,time[,style or pattern]} as Java's. '' is an apostrophe, and text between apostrophes is
/// literal. A {n} with no argument stays {n}, as in Java. The culture is the invariant one (Locale.US's symbols) unless
/// one is given.
/// </summary>
public class JavaMessageFormat
{
    private string pattern = "";
    private readonly CultureInfo culture;

    public JavaMessageFormat(string pattern) : this(pattern, CultureInfo.InvariantCulture) { }

    public JavaMessageFormat(string pattern, CultureInfo locale)
    {
        culture = locale;
        ApplyPattern(pattern);
    }

    public void ApplyPattern(string value) => pattern = value;

    public string ToPattern() => pattern;

    /// <summary>MessageFormat.format(pattern, arguments...), the static one.</summary>
    public static string FormatPattern(string pattern, params object?[]? arguments) =>
        new JavaMessageFormat(pattern).Format(arguments);

    public string Format(params object?[]? arguments)
    {
        arguments ??= Array.Empty<object?>();
        var sb = new StringBuilder();
        bool quoted = false;
        for (int i = 0; i < pattern.Length; i++)
        {
            char c = pattern[i];
            if (c == '\'')
            {
                if (i + 1 < pattern.Length && pattern[i + 1] == '\'') { sb.Append('\''); i++; }
                else quoted = !quoted;
            }
            else if (c == '{' && !quoted)
            {
                int depth = 1, j = i + 1;
                while (j < pattern.Length && depth > 0)
                {
                    if (pattern[j] == '{') depth++;
                    else if (pattern[j] == '}') depth--;
                    if (depth > 0) j++;
                }
                if (j >= pattern.Length) throw new ArgumentException("Unmatched braces in the pattern.");
                sb.Append(Element(pattern.Substring(i + 1, j - i - 1), arguments));
                i = j;
            }
            else sb.Append(c);
        }
        return sb.ToString();
    }

    private string Element(string element, object?[] arguments)
    {
        string[] parts = element.Split(',', 3);
        if (!int.TryParse(parts[0].Trim(), NumberStyles.None, CultureInfo.InvariantCulture, out int index))
            throw new ArgumentException("can't parse argument number: " + parts[0]);
        if (index >= arguments.Length) return "{" + parts[0].Trim() + "}";
        object? arg = arguments[index];
        if (arg == null) return "null";
        string type = parts.Length > 1 ? parts[1].Trim() : "";
        string style = parts.Length > 2 ? parts[2].Trim() : "";
        switch (type)
        {
            case "number":
                double d = Convert.ToDouble(arg, CultureInfo.InvariantCulture);
                return style switch
                {
                    "" => new JavaDecimalFormat("#,##0.###", culture).Format(d),
                    "integer" => new JavaDecimalFormat("#,##0", culture).Format(d),
                    "percent" => new JavaDecimalFormat("#,##0%", culture).Format(d),
                    _ => new JavaDecimalFormat(style, culture).Format(d),
                };
            case "date":
            case "time":
                int s = style switch { "short" => SHORT, "long" => LONG, "full" => FULL, "" or "medium" => MEDIUM, _ => -1 };
                JavaDateFormat f = s < 0 ? new JavaSimpleDateFormat(style)
                    : type == "date" ? JavaDateFormat.GetDateInstance(s) : JavaDateFormat.GetTimeInstance(s);
                return f.Format((JavaDate) arg);
        }
        return arg switch
        {
            string str => str,
            JavaDate date => JavaDateFormat.GetDateTimeInstance(SHORT, SHORT).Format(date),
            sbyte or short or int or long or byte or ushort or uint or ulong =>
                new JavaDecimalFormat("#,##0.###", culture).Format(Convert.ToDouble(arg, CultureInfo.InvariantCulture)),
            float or double or decimal =>
                new JavaDecimalFormat("#,##0.###", culture).Format(Convert.ToDouble(arg, CultureInfo.InvariantCulture)),
            _ => JavaString.ValueOf(arg),
        };
    }

    private const int FULL = JavaDateFormat.FULL, LONG = JavaDateFormat.LONG, MEDIUM = JavaDateFormat.MEDIUM,
        SHORT = JavaDateFormat.SHORT;
}

public class JavaGeneralSecurityException : Exception
{
    public JavaGeneralSecurityException() { }

    public JavaGeneralSecurityException(string? message) : base(message) { }

    public JavaGeneralSecurityException(string? message, Exception? cause) : base(message, cause) { }

    public JavaGeneralSecurityException(Exception? cause) : base(cause?.ToString(), cause) { }
}

public class JavaNoSuchAlgorithmException : JavaGeneralSecurityException
{
    public JavaNoSuchAlgorithmException() { }

    public JavaNoSuchAlgorithmException(string? message) : base(message) { }

    public JavaNoSuchAlgorithmException(string? message, Exception? cause) : base(message, cause) { }

    public JavaNoSuchAlgorithmException(Exception? cause) : base(cause) { }
}

public class JavaNoSuchProviderException : JavaGeneralSecurityException
{
    public JavaNoSuchProviderException() { }

    public JavaNoSuchProviderException(string? message) : base(message) { }
}

public class JavaKeyException : JavaGeneralSecurityException
{
    public JavaKeyException() { }

    public JavaKeyException(string? message) : base(message) { }

    public JavaKeyException(string? message, Exception? cause) : base(message, cause) { }

    public JavaKeyException(Exception? cause) : base(cause) { }
}

public class JavaInvalidKeyException : JavaKeyException
{
    public JavaInvalidKeyException() { }

    public JavaInvalidKeyException(string? message) : base(message) { }

    public JavaInvalidKeyException(string? message, Exception? cause) : base(message, cause) { }

    public JavaInvalidKeyException(Exception? cause) : base(cause) { }
}

public class JavaSignatureException : JavaGeneralSecurityException
{
    public JavaSignatureException() { }

    public JavaSignatureException(string? message) : base(message) { }

    public JavaSignatureException(string? message, Exception? cause) : base(message, cause) { }

    public JavaSignatureException(Exception? cause) : base(cause) { }
}

public class JavaInvalidAlgorithmParameterException : JavaGeneralSecurityException
{
    public JavaInvalidAlgorithmParameterException() { }

    public JavaInvalidAlgorithmParameterException(string? message) : base(message) { }

    public JavaInvalidAlgorithmParameterException(string? message, Exception? cause) : base(message, cause) { }

    public JavaInvalidAlgorithmParameterException(Exception? cause) : base(cause) { }
}

public class JavaKeyStoreException : JavaGeneralSecurityException
{
    public JavaKeyStoreException() { }

    public JavaKeyStoreException(string? message) : base(message) { }

    public JavaKeyStoreException(string? message, Exception? cause) : base(message, cause) { }

    public JavaKeyStoreException(Exception? cause) : base(cause) { }
}

public class JavaUnrecoverableKeyException : JavaGeneralSecurityException
{
    public JavaUnrecoverableKeyException() { }

    public JavaUnrecoverableKeyException(string? message) : base(message) { }
}

public class JavaCertificateException : JavaGeneralSecurityException
{
    public JavaCertificateException() { }

    public JavaCertificateException(string? message) : base(message) { }

    public JavaCertificateException(string? message, Exception? cause) : base(message, cause) { }

    public JavaCertificateException(Exception? cause) : base(cause) { }
}

public class JavaCertificateEncodingException : JavaCertificateException
{
    public JavaCertificateEncodingException() { }

    public JavaCertificateEncodingException(string? message) : base(message) { }

    public JavaCertificateEncodingException(string? message, Exception? cause) : base(message, cause) { }

    public JavaCertificateEncodingException(Exception? cause) : base(cause) { }
}

public class JavaCertificateParsingException : JavaCertificateException
{
    public JavaCertificateParsingException() { }

    public JavaCertificateParsingException(string? message) : base(message) { }

    public JavaCertificateParsingException(string? message, Exception? cause) : base(message, cause) { }

    public JavaCertificateParsingException(Exception? cause) : base(cause) { }
}

public class JavaCertificateExpiredException : JavaCertificateException
{
    public JavaCertificateExpiredException() { }

    public JavaCertificateExpiredException(string? message) : base(message) { }
}

public class JavaCertificateNotYetValidException : JavaCertificateException
{
    public JavaCertificateNotYetValidException() { }

    public JavaCertificateNotYetValidException(string? message) : base(message) { }
}

public class JavaCRLException : JavaGeneralSecurityException
{
    public JavaCRLException() { }

    public JavaCRLException(string? message) : base(message) { }

    public JavaCRLException(string? message, Exception? cause) : base(message, cause) { }

    public JavaCRLException(Exception? cause) : base(cause) { }
}

/// <summary>java.security.Principal: a name.</summary>
public interface IJavaPrincipal
{
    string GetName();
}

/// <summary>java.security.Key: an algorithm, an encoding format and the encoding.</summary>
public interface IJavaKey
{
    string GetAlgorithm();

    string? GetFormat();

    JavaByte[]? GetEncoded();
}

public interface IJavaPublicKey : IJavaKey { }

public interface IJavaPrivateKey : IJavaKey { }

/// <summary>A public key: its SubjectPublicKeyInfo, Java's X.509 encoding.</summary>
public sealed class JavaPublicKey : IJavaPublicKey
{
    private readonly byte[] spki;

    public JavaPublicKey(byte[] subjectPublicKeyInfo)
    {
        spki = subjectPublicKeyInfo;
        try
        {
            var info = new AsnReader(spki, AsnEncodingRules.BER).ReadSequence();
            Oid = info.ReadSequence().ReadObjectIdentifier();
        }
        catch (AsnContentException e)
        {
            throw new JavaInvalidKeyException("invalid SubjectPublicKeyInfo", e);
        }
    }

    internal string Oid { get; }

    internal byte[] SubjectPublicKeyInfo => spki;

    public string GetAlgorithm() => JavaKeys.Algorithm(Oid);

    public string GetFormat() => "X.509";

    public JavaByte[] GetEncoded() => ((byte[]) spki.Clone()).AsSigned();

    public override bool Equals(object? other) => other is JavaPublicKey k && spki.AsSpan().SequenceEqual(k.spki);

    public override int GetHashCode() => JavaDer.HashCode(spki);

    public override string ToString() => GetAlgorithm() + " public key";
}

/// <summary>A private key: the BCL's algorithm object, PKCS#8 its encoding.</summary>
public sealed class JavaPrivateKey : IJavaPrivateKey
{
    public JavaPrivateKey(AsymmetricAlgorithm key) => Key = key;

    public AsymmetricAlgorithm Key { get; }

    public string GetAlgorithm() => Key switch
    {
        RSA => "RSA",
        ECDsa or ECDiffieHellman => "EC",
        DSA => "DSA",
        _ => Key.SignatureAlgorithm ?? "UNKNOWN",
    };

    public string GetFormat() => "PKCS#8";

    public JavaByte[] GetEncoded() => Key.ExportPkcs8PrivateKey().AsSigned();

    public override string ToString() => GetAlgorithm() + " private key";
}

internal static class JavaKeys
{
    internal static string Algorithm(string oid) => oid switch
    {
        "1.2.840.113549.1.1.1" => "RSA",
        "1.2.840.113549.1.1.10" => "RSASSA-PSS",
        "1.2.840.10045.2.1" => "EC",
        "1.2.840.10040.4.1" => "DSA",
        "1.3.101.112" => "Ed25519",
        "1.3.101.113" => "Ed448",
        _ => oid,
    };

    /// <summary>A PKCS#8 PrivateKeyInfo as the BCL's algorithm.</summary>
    internal static AsymmetricAlgorithm ImportPkcs8(byte[] pkcs8)
    {
        var info = new AsnReader(pkcs8, AsnEncodingRules.BER).ReadSequence();
        info.ReadInteger();
        AsymmetricAlgorithm key = Algorithm(info.ReadSequence().ReadObjectIdentifier()) switch
        {
            "RSA" or "RSASSA-PSS" => RSA.Create(),
            "EC" => ECDsa.Create(),
            "DSA" => DSA.Create(),
            var other => throw new JavaNoSuchAlgorithmException(other + " KeyFactory not available"),
        };
        key.ImportPkcs8PrivateKey(pkcs8, out _);
        return key;
    }
}

/// <summary>java.security.Provider: a name, a version and a description; the BCL is the only implementation.</summary>
public class JavaProvider
{
    private readonly string name;
    private readonly string versionStr;
    private readonly string info;

    public JavaProvider(string name, double version, string info)
        : this(name, version.ToString(CultureInfo.InvariantCulture), info) { }

    public JavaProvider(string name, string versionStr, string info)
    {
        this.name = name;
        this.versionStr = versionStr;
        this.info = info;
    }

    public string GetName() => name;

    public string GetVersionStr() => versionStr;

    public double GetVersion() =>
        double.TryParse(versionStr, NumberStyles.Float, CultureInfo.InvariantCulture, out double v) ? v : 0;

    public string GetInfo() => info;

    public override string ToString() => name + " version " + versionStr;
}

/// <summary>java.security.Security's provider list: the JDK's names, and those the program adds.</summary>
public static class JavaSecurity
{
    /// <summary>AccessController.doPrivileged: the action's result; .NET has no security manager to ask.</summary>
    public static T DoPrivileged<T>(Func<T> action) => action();

    private static readonly List<JavaProvider> Providers = new[]
    {
        "SUN", "SunRsaSign", "SunEC", "SunJSSE", "SunJCE", "SunJGSS", "SunSASL", "XMLDSig", "SunPCSC", "JdkLDAP",
        "JdkSASL", "SunPKCS11",
    }.Select(n => new JavaProvider(n, "21", n + " provider")).ToList();

    public static JavaProvider? GetProvider(string name)
    {
        lock (Providers) return Providers.FirstOrDefault(p => p.GetName() == name);
    }

    public static JavaProvider[] GetProviders()
    {
        lock (Providers) return Providers.ToArray();
    }

    /// <summary>The provider's position, from 1; -1 where one of its name is installed already.</summary>
    public static int AddProvider(JavaProvider provider) => InsertProviderAt(provider, int.MaxValue);

    public static int InsertProviderAt(JavaProvider provider, int position)
    {
        lock (Providers)
        {
            if (Providers.Any(p => p.GetName() == provider.GetName())) return -1;
            int index = Math.Clamp(position - 1, 0, Providers.Count);
            Providers.Insert(index, provider);
            return index + 1;
        }
    }

    public static void RemoveProvider(string name)
    {
        lock (Providers) Providers.RemoveAll(p => p.GetName() == name);
    }
}

/// <summary>java.security.spec.AlgorithmParameterSpec: a marker.</summary>
public interface IJavaAlgorithmParameterSpec { }

/// <summary>java.security.spec.MGF1ParameterSpec: MGF1's digest.</summary>
public class JavaMGF1ParameterSpec : IJavaAlgorithmParameterSpec
{
    public static readonly JavaMGF1ParameterSpec SHA1 = new("SHA-1");
    public static readonly JavaMGF1ParameterSpec SHA224 = new("SHA-224");
    public static readonly JavaMGF1ParameterSpec SHA256 = new("SHA-256");
    public static readonly JavaMGF1ParameterSpec SHA384 = new("SHA-384");
    public static readonly JavaMGF1ParameterSpec SHA512 = new("SHA-512");
    public static readonly JavaMGF1ParameterSpec SHA3_256 = new("SHA3-256");
    public static readonly JavaMGF1ParameterSpec SHA3_384 = new("SHA3-384");
    public static readonly JavaMGF1ParameterSpec SHA3_512 = new("SHA3-512");

    private readonly string mdName;

    public JavaMGF1ParameterSpec(string mdName) => this.mdName = mdName ?? throw new ArgumentNullException(nameof(mdName), "digest algorithm is null");

    public string GetDigestAlgorithm() => mdName;

    public override string ToString() => "MGF1ParameterSpec[hashAlgorithm=" + mdName + "]";
}

/// <summary>java.security.spec.PSSParameterSpec: RSASSA-PSS's digest, mask generation, salt and trailer.</summary>
public class JavaPSSParameterSpec : IJavaAlgorithmParameterSpec
{
    public const int TRAILER_FIELD_BC = 1;

    public static readonly JavaPSSParameterSpec DEFAULT = new("SHA-1", "MGF1", JavaMGF1ParameterSpec.SHA1, 20, 1);

    private readonly string mdName;
    private readonly string mgfName;
    private readonly IJavaAlgorithmParameterSpec? mgfSpec;
    private readonly int saltLen;
    private readonly int trailerField;

    public JavaPSSParameterSpec(string mdName, string mgfName, IJavaAlgorithmParameterSpec? mgfSpec, int saltLen,
                                int trailerField)
    {
        if (saltLen < 0) throw new ArgumentException("negative saltLen value: " + saltLen);
        if (trailerField < 0) throw new ArgumentException("negative trailerField: " + trailerField);
        this.mdName = mdName;
        this.mgfName = mgfName;
        this.mgfSpec = mgfSpec;
        this.saltLen = saltLen;
        this.trailerField = trailerField;
    }

    public JavaPSSParameterSpec(int saltLen) : this("SHA-1", "MGF1", JavaMGF1ParameterSpec.SHA1, saltLen, 1) { }

    public string GetDigestAlgorithm() => mdName;

    public string GetMGFAlgorithm() => mgfName;

    public IJavaAlgorithmParameterSpec? GetMGFParameters() => mgfSpec;

    public int GetSaltLength() => saltLen;

    public int GetTrailerField() => trailerField;

    public override string ToString() => "PSSParameterSpec[hashAlgorithm=" + mdName + ", maskGenAlgorithm=" + mgfSpec
                                         + ", saltLength=" + saltLen + ", trailerField=" + trailerField + "]";
}

/// <summary>
/// A signature algorithm as Java names it, "SHA256withRSA", "SHA384withECDSA", "RSASSA-PSS" (its digest from its
/// parameters), "SHA256withRSAandMGF1", and as an X.509 AlgorithmIdentifier's OID: the BCL's hash, key kind and padding.
/// </summary>
internal sealed class JavaSignatureAlgorithm
{
    private static readonly Dictionary<string, string> NamesByOid = new()
    {
        ["1.2.840.113549.1.1.4"] = "MD5withRSA",
        ["1.2.840.113549.1.1.5"] = "SHA1withRSA",
        ["1.2.840.113549.1.1.14"] = "SHA224withRSA",
        ["1.2.840.113549.1.1.11"] = "SHA256withRSA",
        ["1.2.840.113549.1.1.12"] = "SHA384withRSA",
        ["1.2.840.113549.1.1.13"] = "SHA512withRSA",
        ["1.2.840.113549.1.1.10"] = "RSASSA-PSS",
        ["2.16.840.1.101.3.4.3.13"] = "SHA3-224withRSA",
        ["2.16.840.1.101.3.4.3.14"] = "SHA3-256withRSA",
        ["2.16.840.1.101.3.4.3.15"] = "SHA3-384withRSA",
        ["2.16.840.1.101.3.4.3.16"] = "SHA3-512withRSA",
        ["1.2.840.10045.4.1"] = "SHA1withECDSA",
        ["1.2.840.10045.4.3.1"] = "SHA224withECDSA",
        ["1.2.840.10045.4.3.2"] = "SHA256withECDSA",
        ["1.2.840.10045.4.3.3"] = "SHA384withECDSA",
        ["1.2.840.10045.4.3.4"] = "SHA512withECDSA",
        ["2.16.840.1.101.3.4.3.9"] = "SHA3-224withECDSA",
        ["2.16.840.1.101.3.4.3.10"] = "SHA3-256withECDSA",
        ["2.16.840.1.101.3.4.3.11"] = "SHA3-384withECDSA",
        ["2.16.840.1.101.3.4.3.12"] = "SHA3-512withECDSA",
        ["1.2.840.10040.4.3"] = "SHA1withDSA",
        ["2.16.840.1.101.3.4.3.1"] = "SHA224withDSA",
        ["2.16.840.1.101.3.4.3.2"] = "SHA256withDSA",
        ["2.16.840.1.101.3.4.3.3"] = "SHA384withDSA",
        ["2.16.840.1.101.3.4.3.4"] = "SHA512withDSA",
        ["1.3.101.112"] = "Ed25519",
        ["1.3.101.113"] = "Ed448",
    };

    private JavaSignatureAlgorithm(string kind, HashAlgorithmName hash, bool pss, bool plain)
    {
        Kind = kind;
        Hash = hash;
        Pss = pss;
        Plain = plain;
    }

    /// <summary>RSA, EC or DSA: the key it takes.</summary>
    internal string Kind { get; }

    internal HashAlgorithmName Hash { get; private set; }

    internal bool Pss { get; }

    /// <summary>ECDSA's r and s concatenated (IEEE P1363), not Java's DER sequence.</summary>
    internal bool Plain { get; }

    /// <summary>Java's name of an AlgorithmIdentifier's OID; the OID itself where Java has none.</summary>
    internal static string NameOf(string oid) => NamesByOid.TryGetValue(oid, out string? name) ? name : oid;

    internal static JavaSignatureAlgorithm Of(string algorithm, byte[]? parameters = null)
    {
        string name = NamesByOid.TryGetValue(algorithm, out string? byOid) ? byOid : algorithm;
        string upper = name.ToUpperInvariant();
        if (upper is "RSASSA-PSS" or "PSS")
        {
            var pss = new JavaSignatureAlgorithm("RSA", HashAlgorithmName.SHA1, true, false);
            if (parameters != null) pss.Hash = PssHash(parameters);
            return pss;
        }
        int with = upper.IndexOf("WITH", StringComparison.Ordinal);
        if (with < 0) throw new JavaNoSuchAlgorithmException(algorithm + " Signature not available");
        string digest = upper[..with];
        string rest = upper[(with + 4)..];
        bool mgf1 = rest.EndsWith("ANDMGF1", StringComparison.Ordinal) || rest.EndsWith("/PSS", StringComparison.Ordinal);
        if (rest.EndsWith("ANDMGF1", StringComparison.Ordinal)) rest = rest[..^7];
        if (rest.EndsWith("/PSS", StringComparison.Ordinal)) rest = rest[..^4];
        bool plain = rest is "PLAIN-ECDSA" or "ECDSAINP1363FORMAT" or "CVC-ECDSA";
        string kind = rest switch
        {
            "RSA" => "RSA",
            "ECDSA" or "PLAIN-ECDSA" or "ECDSAINP1363FORMAT" or "CVC-ECDSA" => "EC",
            "DSA" => "DSA",
            _ => throw new JavaNoSuchAlgorithmException(algorithm + " Signature not available"),
        };
        return new JavaSignatureAlgorithm(kind, HashOf(digest) ?? throw new JavaNoSuchAlgorithmException(
            algorithm + " Signature not available"), mgf1, plain);
    }

    internal void Parameters(JavaPSSParameterSpec spec)
    {
        if (!Pss) throw new JavaInvalidAlgorithmParameterException("no parameter is accepted");
        Hash = HashOf(spec.GetDigestAlgorithm()) ?? throw new JavaInvalidAlgorithmParameterException(
            "unsupported digest algorithm " + spec.GetDigestAlgorithm());
    }

    /// <summary>The BCL's hash of a Java digest name: SHA-256, SHA256, SHA3-256, MD5; null for one it lacks.</summary>
    internal static HashAlgorithmName? HashOf(string digest) => digest.ToUpperInvariant().Replace("-", "") switch
    {
        "MD5" => HashAlgorithmName.MD5,
        "SHA1" or "SHA" => HashAlgorithmName.SHA1,
        "SHA256" => HashAlgorithmName.SHA256,
        "SHA384" => HashAlgorithmName.SHA384,
        "SHA512" => HashAlgorithmName.SHA512,
        "SHA3256" => HashAlgorithmName.SHA3_256,
        "SHA3384" => HashAlgorithmName.SHA3_384,
        "SHA3512" => HashAlgorithmName.SHA3_512,
        _ => null,
    };

    private static HashAlgorithmName PssHash(byte[] parameters)
    {
        // RSASSA-PSS-params ::= SEQUENCE { hashAlgorithm [0] AlgorithmIdentifier DEFAULT sha1, ... }
        var seq = new AsnReader(parameters, AsnEncodingRules.BER).ReadSequence();
        if (!seq.HasData || !seq.PeekTag().HasSameClassAndValue(new Asn1Tag(TagClass.ContextSpecific, 0)))
            return HashAlgorithmName.SHA1;
        string oid = seq.ReadSequence(new Asn1Tag(TagClass.ContextSpecific, 0)).ReadSequence().ReadObjectIdentifier();
        return oid switch
        {
            "1.3.14.3.2.26" => HashAlgorithmName.SHA1,
            "2.16.840.1.101.3.4.2.1" => HashAlgorithmName.SHA256,
            "2.16.840.1.101.3.4.2.2" => HashAlgorithmName.SHA384,
            "2.16.840.1.101.3.4.2.3" => HashAlgorithmName.SHA512,
            "2.16.840.1.101.3.4.2.8" => HashAlgorithmName.SHA3_256,
            "2.16.840.1.101.3.4.2.9" => HashAlgorithmName.SHA3_384,
            "2.16.840.1.101.3.4.2.10" => HashAlgorithmName.SHA3_512,
            _ => throw new JavaNoSuchAlgorithmException("unsupported PSS digest " + oid),
        };
    }

    private void CheckKind(string keyAlgorithm)
    {
        string k = keyAlgorithm == "RSASSA-PSS" ? "RSA" : keyAlgorithm;
        if (k != Kind) throw new JavaInvalidKeyException("No installed provider supports this key: " + keyAlgorithm);
    }

    internal bool Verify(JavaPublicKey key, byte[] data, byte[] signature)
    {
        CheckKind(key.GetAlgorithm());
        try
        {
            switch (Kind)
            {
                case "RSA":
                {
                    using var rsa = RSA.Create();
                    rsa.ImportSubjectPublicKeyInfo(key.SubjectPublicKeyInfo, out _);
                    return rsa.VerifyData(data, signature, Hash, Pss ? RSASignaturePadding.Pss : RSASignaturePadding.Pkcs1);
                }
                case "EC":
                {
                    using var ec = ECDsa.Create();
                    ec.ImportSubjectPublicKeyInfo(key.SubjectPublicKeyInfo, out _);
                    return ec.VerifyData(data, signature, Hash, Plain ? DSASignatureFormat.IeeeP1363FixedFieldConcatenation
                                                                      : DSASignatureFormat.Rfc3279DerSequence);
                }
                default:
                {
                    using var dsa = DSA.Create();
                    dsa.ImportSubjectPublicKeyInfo(key.SubjectPublicKeyInfo, out _);
                    return dsa.VerifyData(data, signature, Hash, DSASignatureFormat.Rfc3279DerSequence);
                }
            }
        }
        catch (CryptographicException e)
        {
            throw new JavaSignatureException(e.Message, e);
        }
    }

    internal byte[] Sign(JavaPrivateKey key, byte[] data)
    {
        CheckKind(key.GetAlgorithm());
        try
        {
            return key.Key switch
            {
                RSA rsa => rsa.SignData(data, Hash, Pss ? RSASignaturePadding.Pss : RSASignaturePadding.Pkcs1),
                ECDsa ec => ec.SignData(data, Hash, Plain ? DSASignatureFormat.IeeeP1363FixedFieldConcatenation
                                                          : DSASignatureFormat.Rfc3279DerSequence),
                DSA dsa => dsa.SignData(data, Hash, DSASignatureFormat.Rfc3279DerSequence),
                _ => throw new JavaInvalidKeyException("No installed provider supports this key: " + key.GetAlgorithm()),
            };
        }
        catch (CryptographicException e)
        {
            throw new JavaSignatureException(e.Message, e);
        }
    }
}

/// <summary>java.security.Signature: initialized to sign or verify, updated, then signs or verifies and resets.</summary>
public class JavaSignature
{
    protected const int UNINITIALIZED = 0;
    protected const int SIGN = 2;
    protected const int VERIFY = 3;

    private readonly string algorithm;
    private readonly JavaSignatureAlgorithm engine;
    private readonly MemoryStream data = new();
    private JavaPrivateKey? privateKey;
    private JavaPublicKey? publicKey;
    protected int state = UNINITIALIZED;

    protected JavaSignature(string algorithm)
    {
        this.algorithm = algorithm;
        engine = JavaSignatureAlgorithm.Of(algorithm);
    }

    public static JavaSignature GetInstance(string algorithm) => new(algorithm);

    public static JavaSignature GetInstance(string algorithm, string provider)
    {
        if (string.IsNullOrEmpty(provider)) throw new ArgumentException("missing provider");
        if (JavaSecurity.GetProvider(provider) == null) throw new JavaNoSuchProviderException("no such provider: " + provider);
        return new JavaSignature(algorithm);
    }

    public static JavaSignature GetInstance(string algorithm, JavaProvider provider) => new(algorithm);

    public string GetAlgorithm() => algorithm;

    public JavaProvider GetProvider() => JavaSecurity.GetProvider(engine.Kind == "EC" ? "SunEC" : "SunRsaSign")
                                         ?? new JavaProvider("SunRsaSign", "21", "SunRsaSign provider");

    public void InitSign(IJavaPrivateKey key)
    {
        privateKey = key as JavaPrivateKey ?? throw new JavaInvalidKeyException("No installed provider supports this key: "
                                                                                 + key.GetType().Name);
        publicKey = null;
        data.SetLength(0);
        state = SIGN;
    }

    public void InitSign(IJavaPrivateKey key, RandomNumberGenerator random) => InitSign(key);

    public void InitVerify(IJavaPublicKey key)
    {
        publicKey = key as JavaPublicKey ?? new JavaPublicKey((key.GetEncoded() ?? throw new JavaInvalidKeyException(
            "key has no encoding")).AsUnsigned());
        privateKey = null;
        data.SetLength(0);
        state = VERIFY;
    }

    public void InitVerify(JavaCertificate certificate) => InitVerify(certificate.GetPublicKey());

    public void SetParameter(IJavaAlgorithmParameterSpec spec)
    {
        if (spec is not JavaPSSParameterSpec pss) throw new JavaInvalidAlgorithmParameterException("unsupported parameters");
        engine.Parameters(pss);
    }

    public void Update(JavaByte b)
    {
        Initialized();
        data.WriteByte(unchecked((byte) b));
    }

    public void Update(JavaByte[] b) => Update(b, 0, b.Length);

    public void Update(JavaByte[] b, int off, int len)
    {
        Initialized();
        data.Write(b.AsUnsigned(), off, len);
    }

    public JavaByte[] Sign()
    {
        if (state != SIGN) throw new JavaSignatureException("object not initialized for signing");
        byte[] signature = engine.Sign(privateKey!, data.ToArray());
        data.SetLength(0);
        return signature.AsSigned();
    }

    public bool Verify(JavaByte[] signature) => Verify(signature, 0, signature.Length);

    public bool Verify(JavaByte[] signature, int offset, int length)
    {
        if (state != VERIFY) throw new JavaSignatureException("object not initialized for verification");
        byte[] content = data.ToArray();
        data.SetLength(0);
        return engine.Verify(publicKey!, content, signature.AsUnsigned().AsSpan(offset, length).ToArray());
    }

    private void Initialized()
    {
        if (state == UNINITIALIZED) throw new JavaSignatureException("object not initialized for signature or verification");
    }

    public override string ToString() => "Signature object: " + algorithm + (state switch
    {
        SIGN => "<initialized for signing>",
        VERIFY => "<initialized for verifying>",
        _ => "<not initialized>",
    });
}

/// <summary>DER helpers of the certificates: one object of a stream, a Time, a hash code as Java's arrays'.</summary>
internal static class JavaDer
{
    /// <summary>The next object of {@code stream}, DER or a PEM block; null at its end.</summary>
    internal static byte[]? ReadObject(Stream stream)
    {
        int first = stream.ReadByte();
        while (first is '\r' or '\n' or ' ' or '\t') first = stream.ReadByte();
        if (first < 0) return null;
        if (first == 0x30) return ReadDer(stream);
        if (first != '-') throw new JavaCertificateParsingException("Unable to parse the input: neither DER nor PEM");
        // PEM: lines to the END line, the base64 between the BEGIN and END lines
        var body = new StringBuilder();
        bool inBody = false;
        string start = "-";
        while (true)
        {
            string? line = ReadLine(stream, start);
            start = "";
            if (line == null) throw new JavaCertificateParsingException("PEM object without END line");
            if (line.StartsWith("-----BEGIN", StringComparison.Ordinal)) inBody = true;
            else if (line.StartsWith("-----END", StringComparison.Ordinal)) break;
            else if (inBody && !line.Contains(':')) body.Append(line.Trim());
        }
        try
        {
            return Convert.FromBase64String(body.ToString());
        }
        catch (FormatException e)
        {
            throw new JavaCertificateParsingException("Invalid PEM base64", e);
        }
    }

    private static string? ReadLine(Stream stream, string start)
    {
        var line = new StringBuilder(start);
        int c;
        while ((c = stream.ReadByte()) >= 0 && c != '\n') if (c != '\r') line.Append((char) c);
        return c < 0 && line.Length == 0 ? null : line.ToString();
    }

    private static byte[] ReadDer(Stream stream)
    {
        var header = new List<byte> { 0x30 };
        int lengthByte = Next(stream);
        header.Add((byte) lengthByte);
        long length;
        if (lengthByte < 0x80) length = lengthByte;
        else
        {
            int count = lengthByte & 0x7F;
            if (count == 0 || count > 4) throw new JavaCertificateParsingException("Unsupported DER length");
            length = 0;
            for (int i = 0; i < count; i++)
            {
                int b = Next(stream);
                header.Add((byte) b);
                length = (length << 8) | (uint) b;
            }
        }
        var result = new byte[header.Count + length];
        header.CopyTo(result);
        int read = header.Count;
        while (read < result.Length)
        {
            int n = stream.Read(result, read, result.Length - read);
            if (n <= 0) throw new JavaCertificateParsingException("Truncated DER object");
            read += n;
        }
        return result;
    }

    private static int Next(Stream stream)
    {
        int b = stream.ReadByte();
        if (b < 0) throw new JavaCertificateParsingException("Truncated DER object");
        return b;
    }

    internal static JavaDate ReadTime(AsnReader reader)
    {
        DateTimeOffset t = reader.PeekTag().HasSameClassAndValue(Asn1Tag.UtcTime) ? reader.ReadUtcTime()
                                                                                  : reader.ReadGeneralizedTime();
        return new JavaDate(t.ToUnixTimeMilliseconds());
    }

    internal static bool NextIsTime(AsnReader reader) => reader.HasData
        && (reader.PeekTag().HasSameClassAndValue(Asn1Tag.UtcTime)
            || reader.PeekTag().HasSameClassAndValue(Asn1Tag.GeneralizedTime));

    internal static JavaByte[] OctetString(byte[] value)
    {
        var writer = new AsnWriter(AsnEncodingRules.DER);
        writer.WriteOctetString(value);
        return writer.Encode().AsSigned();
    }

    /// <summary>Java's Arrays.hashCode of the bytes, signed.</summary>
    internal static int HashCode(byte[] bytes)
    {
        int h = 1;
        foreach (byte b in bytes) h = unchecked(31 * h + (sbyte) b);
        return h;
    }

    internal static string Hex(ReadOnlySpan<byte> bytes) => Convert.ToHexString(bytes).ToLowerInvariant();
}

/// <summary>java.security.cert.X509Extension: a certificate's, a CRL's or a CRL entry's extensions by OID.</summary>
public interface IJavaX509Extension
{
    bool HasUnsupportedCriticalExtension();

    ISet<string>? GetCriticalExtensionOIDs();

    ISet<string>? GetNonCriticalExtensionOIDs();

    JavaByte[]? GetExtensionValue(string oid);
}

/// <summary>The Extensions of a certificate, a CRL or a CRL entry: OID, criticality and value, in order.</summary>
internal sealed class JavaX509Extensions
{
    private static readonly HashSet<string> Supported = new()
    {
        "2.5.29.14", "2.5.29.15", "2.5.29.17", "2.5.29.18", "2.5.29.19", "2.5.29.20", "2.5.29.21", "2.5.29.24",
        "2.5.29.27", "2.5.29.28", "2.5.29.29", "2.5.29.30", "2.5.29.31", "2.5.29.32", "2.5.29.33", "2.5.29.35",
        "2.5.29.36", "2.5.29.37", "2.5.29.46", "2.5.29.54", "1.3.6.1.5.5.7.1.1", "1.3.6.1.5.5.7.1.11",
    };

    private readonly List<(string Oid, bool Critical, byte[] Value)>? list;

    private JavaX509Extensions(List<(string, bool, byte[])>? list) => this.list = list;

    internal static readonly JavaX509Extensions None = new(null);

    /// <summary>Extensions ::= SEQUENCE OF SEQUENCE { extnID OID, critical BOOLEAN DEFAULT FALSE, extnValue OCTET STRING }</summary>
    internal static JavaX509Extensions Read(AsnReader extensions)
    {
        var list = new List<(string, bool, byte[])>();
        var seq = extensions.ReadSequence();
        while (seq.HasData)
        {
            var ext = seq.ReadSequence();
            string oid = ext.ReadObjectIdentifier();
            bool critical = ext.PeekTag().HasSameClassAndValue(Asn1Tag.Boolean) && ext.ReadBoolean();
            list.Add((oid, critical, ext.ReadOctetString()));
        }
        return new JavaX509Extensions(list);
    }

    internal bool Any => list is { Count: > 0 };

    internal byte[]? Raw(string oid) => list?.FirstOrDefault(e => e.Oid == oid).Value;

    internal JavaByte[]? Value(string oid) => Raw(oid) is { } raw ? JavaDer.OctetString(raw) : null;

    internal ISet<string>? Oids(bool critical) => list == null ? null
        : new SortedSet<string>(list.Where(e => e.Critical == critical).Select(e => e.Oid), StringComparer.Ordinal);

    internal bool Unsupported => list != null && list.Any(e => e.Critical && !Supported.Contains(e.Oid));
}

/// <summary>
/// javax.security.auth.x500.X500Principal: a distinguished name, its DER encoding; getName as RFC 2253 (most specific
/// first, comma-separated, unknown attributes as OID=#hex), toString as Java's X500Name, equals by canonical form.
/// </summary>
public sealed class JavaX500Principal : IJavaPrincipal
{
    public const string RFC1779 = "RFC1779";
    public const string RFC2253 = "RFC2253";
    public const string CANONICAL = "CANONICAL";

    private static readonly Dictionary<string, string> Rfc2253Keywords = new()
    {
        ["2.5.4.3"] = "CN", ["2.5.4.6"] = "C", ["2.5.4.7"] = "L", ["2.5.4.8"] = "ST", ["2.5.4.10"] = "O",
        ["2.5.4.11"] = "OU", ["2.5.4.9"] = "STREET", ["0.9.2342.19200300.100.1.25"] = "DC",
        ["0.9.2342.19200300.100.1.1"] = "UID",
    };

    private static readonly Dictionary<string, string> DefaultKeywords = new(Rfc2253Keywords)
    {
        ["2.5.4.12"] = "T", ["2.5.4.46"] = "DNQUALIFIER", ["2.5.4.4"] = "SURNAME", ["2.5.4.42"] = "GIVENNAME",
        ["2.5.4.43"] = "INITIALS", ["2.5.4.44"] = "GENERATION", ["1.2.840.113549.1.9.1"] = "EMAILADDRESS",
        ["2.5.4.5"] = "SERIALNUMBER", ["1.3.6.1.4.1.42.2.11.2.1"] = "IP",
    };

    private readonly byte[] encoded;
    private readonly List<List<(string Oid, string? Text, byte[] Der)>> rdns;

    public JavaX500Principal(string name)
    {
        try
        {
            encoded = new X500DistinguishedName(name).RawData;
        }
        catch (CryptographicException e)
        {
            throw new ArgumentException("improperly specified input name: " + name, e);
        }
        rdns = Parse(encoded);
    }

    public JavaX500Principal(JavaByte[] name)
    {
        encoded = (byte[]) name.AsUnsigned().Clone();
        try
        {
            rdns = Parse(encoded);
        }
        catch (AsnContentException e)
        {
            throw new ArgumentException("improperly specified input name", e);
        }
    }

    public JavaX500Principal(Stream input) : this(JavaDer.ReadObject(input)?.AsSigned()
                                                  ?? throw new ArgumentException("improperly specified input stream")) { }

    internal JavaX500Principal(byte[] der, bool parsed) : this(der.AsSigned()) { }

    private static List<List<(string, string?, byte[])>> Parse(byte[] der)
    {
        var result = new List<List<(string, string?, byte[])>>();
        var name = new AsnReader(der, AsnEncodingRules.BER).ReadSequence();
        while (name.HasData)
        {
            var rdn = name.ReadSetOf(skipSortOrderValidation: true);
            var avas = new List<(string, string?, byte[])>();
            while (rdn.HasData)
            {
                var ava = rdn.ReadSequence();
                string oid = ava.ReadObjectIdentifier();
                byte[] value = ava.ReadEncodedValue().ToArray();
                avas.Add((oid, Text(value), value));
            }
            result.Add(avas);
        }
        return result;
    }

    private static string? Text(byte[] value)
    {
        var reader = new AsnReader(value, AsnEncodingRules.BER);
        Asn1Tag tag = reader.PeekTag();
        if (tag.TagClass != TagClass.Universal) return null;
        try
        {
            return (UniversalTagNumber) tag.TagValue switch
            {
                UniversalTagNumber.UTF8String => reader.ReadCharacterString(UniversalTagNumber.UTF8String),
                UniversalTagNumber.PrintableString => reader.ReadCharacterString(UniversalTagNumber.PrintableString),
                UniversalTagNumber.IA5String => reader.ReadCharacterString(UniversalTagNumber.IA5String),
                UniversalTagNumber.T61String => reader.ReadCharacterString(UniversalTagNumber.T61String),
                UniversalTagNumber.BMPString => reader.ReadCharacterString(UniversalTagNumber.BMPString),
                UniversalTagNumber.VisibleString => reader.ReadCharacterString(UniversalTagNumber.VisibleString),
                UniversalTagNumber.UniversalString => reader.ReadCharacterString(UniversalTagNumber.UniversalString),
                _ => null,
            };
        }
        catch (AsnContentException)
        {
            return null;
        }
    }

    public string GetName() => GetName(RFC2253);

    public string GetName(string format) => format.ToUpperInvariant() switch
    {
        RFC2253 => Format(Rfc2253Keywords, ",", "+", Escape2253, false),
        RFC1779 => Format(DefaultKeywords, ", ", " + ", Quote1779, true),
        CANONICAL => Canonical(),
        _ => throw new ArgumentException("invalid format specified"),
    };

    public string GetName(string format, IDictionary<string, string> oidMap) => GetName(format);

    public JavaByte[] GetEncoded() => ((byte[]) encoded.Clone()).AsSigned();

    internal byte[] Encoded => encoded;

    private string Format(Dictionary<string, string> keywords, string rdnSeparator, string avaSeparator,
                          Func<string, string> escape, bool oidPrefix)
    {
        var sb = new StringBuilder();
        for (int i = rdns.Count - 1; i >= 0; i--)
        {
            if (sb.Length > 0) sb.Append(rdnSeparator);
            var avas = rdns[i];
            for (int j = 0; j < avas.Count; j++)
            {
                if (j > 0) sb.Append(avaSeparator);
                var (oid, text, der) = avas[j];
                if (keywords.TryGetValue(oid, out string? keyword) && text != null)
                    sb.Append(keyword).Append('=').Append(escape(text));
                else sb.Append(oidPrefix ? "OID." : "").Append(oid).Append("=#").Append(JavaDer.Hex(der));
            }
        }
        return sb.ToString();
    }

    private static string Escape2253(string value)
    {
        var sb = new StringBuilder();
        for (int i = 0; i < value.Length; i++)
        {
            char c = value[i];
            if (",+\"\\<>;".IndexOf(c) >= 0 || (i == 0 && (c == '#' || c == ' ')) || (i == value.Length - 1 && c == ' '))
                sb.Append('\\');
            sb.Append(c);
        }
        return sb.ToString();
    }

    private static string Quote1779(string value)
    {
        bool quote = value.Length > 0 && (value[0] == ' ' || value[^1] == ' '
                                          || value.IndexOfAny(",+=\n<>#;\\\"".ToCharArray()) >= 0);
        if (!quote) return value;
        return "\"" + value.Replace("\\", "\\\\").Replace("\"", "\\\"") + "\"";
    }

    private string Canonical()
    {
        var sb = new StringBuilder();
        for (int i = rdns.Count - 1; i >= 0; i--)
        {
            if (sb.Length > 0) sb.Append(',');
            var avas = rdns[i].Select(a =>
            {
                if (Rfc2253Keywords.TryGetValue(a.Oid, out string? keyword) && a.Text != null)
                {
                    string normalized = Regex.Replace(a.Text.Trim(), "\\s+", " ").ToUpperInvariant().ToLowerInvariant();
                    return keyword.ToLowerInvariant() + "=" + Escape2253(normalized);
                }
                if (a.Text != null)
                    return a.Oid + "=" + Escape2253(Regex.Replace(a.Text.Trim(), "\\s+", " ").ToUpperInvariant()
                        .ToLowerInvariant());
                return a.Oid + "=#" + JavaDer.Hex(a.Der);
            }).OrderBy(s => s, StringComparer.Ordinal);
            sb.Append(string.Join("+", avas));
        }
        return sb.ToString();
    }

    public override bool Equals(object? other) => other is JavaX500Principal p && Canonical() == p.Canonical();

    public override int GetHashCode() => Canonical().GetHashCode();

    public override string ToString() => GetName(RFC1779);
}

/// <summary>A certificate's getSubjectDN or getIssuerDN: Java's X500Name, whose getName is its toString.</summary>
internal sealed class JavaX500Name : IJavaPrincipal
{
    private readonly JavaX500Principal principal;

    internal JavaX500Name(JavaX500Principal principal) => this.principal = principal;

    public string GetName() => principal.ToString();

    public override bool Equals(object? other) => other is JavaX500Name n && principal.Equals(n.principal);

    public override int GetHashCode() => principal.GetHashCode();

    public override string ToString() => principal.ToString();
}

/// <summary>java.security.cert.Certificate: an encoded certificate, its public key, equal by encoding.</summary>
public abstract class JavaCertificate
{
    private readonly string type;

    protected JavaCertificate(string type) => this.type = type;

    /// <summary>Java's getType(): C# keeps GetType() for the runtime type.</summary>
    public string GetCertificateType() => type;

    public abstract JavaByte[] GetEncoded();

    public abstract IJavaPublicKey GetPublicKey();

    public abstract void Verify(IJavaPublicKey key);

    public abstract void Verify(IJavaPublicKey key, string? sigProvider);

    public virtual void Verify(IJavaPublicKey key, JavaProvider? sigProvider) => Verify(key);

    public override bool Equals(object? other) =>
        ReferenceEquals(this, other)
        || other is JavaCertificate c && GetEncoded().AsUnsigned().AsSpan().SequenceEqual(c.GetEncoded().AsUnsigned());

    public override int GetHashCode() => JavaDer.HashCode(GetEncoded().AsUnsigned());
}

/// <summary>
/// java.security.cert.X509Certificate, parsed from its DER: version, serial number, names, validity, public key,
/// extensions (key usage, basic constraints, extended key usage), signature; verify checks the signature with the
/// BCL's RSA, ECDSA or DSA.
/// </summary>
public class JavaX509Certificate : JavaCertificate, IJavaX509Extension
{
    private readonly byte[] encoded;
    private readonly byte[] tbs;
    private readonly string sigAlgOid;
    private readonly byte[]? sigAlgParams;
    private readonly byte[] signature;
    private readonly int version;
    private readonly System.Numerics.BigInteger serial;
    private readonly JavaX500Principal issuer;
    private readonly JavaX500Principal subject;
    private readonly JavaDate notBefore;
    private readonly JavaDate notAfter;
    private readonly JavaPublicKey publicKey;
    private readonly JavaX509Extensions extensions = JavaX509Extensions.None;

    public JavaX509Certificate(JavaByte[] der) : this(der.AsUnsigned(), true) { }

    internal JavaX509Certificate(byte[] der, bool parsed) : base("X.509")
    {
        encoded = (byte[]) der.Clone();
        try
        {
            var cert = new AsnReader(encoded, AsnEncodingRules.BER).ReadSequence();
            tbs = cert.PeekEncodedValue().ToArray();
            var t = cert.ReadSequence();
            (sigAlgOid, sigAlgParams) = ReadAlgorithm(cert);
            signature = cert.ReadBitString(out _);
            var v0 = new Asn1Tag(TagClass.ContextSpecific, 0, true);
            version = t.PeekTag().HasSameClassAndValue(v0) ? (int) t.ReadSequence(v0).ReadInteger() + 1 : 1;
            serial = t.ReadInteger();
            t.ReadSequence();
            issuer = new JavaX500Principal(t.ReadEncodedValue().ToArray(), true);
            var validity = t.ReadSequence();
            notBefore = JavaDer.ReadTime(validity);
            notAfter = JavaDer.ReadTime(validity);
            subject = new JavaX500Principal(t.ReadEncodedValue().ToArray(), true);
            publicKey = new JavaPublicKey(t.ReadEncodedValue().ToArray());
            while (t.HasData)
            {
                Asn1Tag tag = t.PeekTag();
                if (tag.HasSameClassAndValue(new Asn1Tag(TagClass.ContextSpecific, 3)))
                    extensions = JavaX509Extensions.Read(t.ReadSequence(new Asn1Tag(TagClass.ContextSpecific, 3, true)));
                else t.ReadEncodedValue();
            }
        }
        catch (Exception e) when (e is AsnContentException or ArgumentException or CryptographicException
                                      or JavaInvalidKeyException)
        {
            throw new JavaCertificateParsingException(e.Message, e);
        }
    }

    internal static (string, byte[]?) ReadAlgorithm(AsnReader reader)
    {
        var alg = reader.ReadSequence();
        string oid = alg.ReadObjectIdentifier();
        byte[]? parameters = alg.HasData ? alg.ReadEncodedValue().ToArray() : null;
        if (parameters is [0x05, 0x00]) parameters = null;
        return (oid, parameters);
    }

    public override JavaByte[] GetEncoded() => ((byte[]) encoded.Clone()).AsSigned();

    public JavaByte[] GetTBSCertificate() => ((byte[]) tbs.Clone()).AsSigned();

    public JavaByte[] GetSignature() => ((byte[]) signature.Clone()).AsSigned();

    public string GetSigAlgOID() => sigAlgOid;

    public string GetSigAlgName() => JavaSignatureAlgorithm.NameOf(sigAlgOid);

    public JavaByte[]? GetSigAlgParams() => sigAlgParams == null ? null : ((byte[]) sigAlgParams.Clone()).AsSigned();

    public int GetVersion() => version;

    public System.Numerics.BigInteger GetSerialNumber() => serial;

    public JavaX500Principal GetIssuerX500Principal() => issuer;

    public JavaX500Principal GetSubjectX500Principal() => subject;

    public IJavaPrincipal GetIssuerDN() => new JavaX500Name(issuer);

    public IJavaPrincipal GetSubjectDN() => new JavaX500Name(subject);

    public JavaDate GetNotBefore() => new(notBefore.GetTime());

    public JavaDate GetNotAfter() => new(notAfter.GetTime());

    public void CheckValidity() => CheckValidity(new JavaDate());

    public void CheckValidity(JavaDate date)
    {
        if (date.GetTime() > notAfter.GetTime()) throw new JavaCertificateExpiredException("NotAfter: " + notAfter);
        if (date.GetTime() < notBefore.GetTime())
            throw new JavaCertificateNotYetValidException("NotBefore: " + notBefore);
    }

    public override IJavaPublicKey GetPublicKey() => publicKey;

    public override void Verify(IJavaPublicKey key) => VerifySignature(key, tbs, signature, sigAlgOid, sigAlgParams);

    public override void Verify(IJavaPublicKey key, string? sigProvider) => Verify(key);

    internal static void VerifySignature(IJavaPublicKey key, byte[] data, byte[] signature, string oid, byte[]? parameters)
    {
        JavaPublicKey publicKey = key as JavaPublicKey ?? new JavaPublicKey(
            (key.GetEncoded() ?? throw new JavaInvalidKeyException("key has no encoding")).AsUnsigned());
        if (!JavaSignatureAlgorithm.Of(oid, parameters).Verify(publicKey, data, signature))
            throw new JavaSignatureException("Signature does not match.");
    }

    /// <summary>KeyUsage's nine bits, digitalSignature first; null without the extension.</summary>
    public bool[]? GetKeyUsage()
    {
        byte[]? raw = extensions.Raw("2.5.29.15");
        if (raw == null) return null;
        byte[] bits = new AsnReader(raw, AsnEncodingRules.BER).ReadBitString(out int unused);
        int length = bits.Length * 8 - unused;
        var result = new bool[Math.Max(length, 9)];
        for (int i = 0; i < length; i++) result[i] = (bits[i / 8] & (0x80 >> (i % 8))) != 0;
        return result;
    }

    /// <summary>The CA's path length constraint, int.MaxValue for none; -1 for no CA.</summary>
    public int GetBasicConstraints()
    {
        byte[]? raw = extensions.Raw("2.5.29.19");
        if (raw == null) return -1;
        var seq = new AsnReader(raw, AsnEncodingRules.BER).ReadSequence();
        bool ca = seq.HasData && seq.PeekTag().HasSameClassAndValue(Asn1Tag.Boolean) && seq.ReadBoolean();
        if (!ca) return -1;
        return seq.HasData && seq.TryReadInt32(out int pathLen) ? pathLen : int.MaxValue;
    }

    public List<string>? GetExtendedKeyUsage()
    {
        byte[]? raw = extensions.Raw("2.5.29.37");
        if (raw == null) return null;
        var seq = new AsnReader(raw, AsnEncodingRules.BER).ReadSequence();
        var result = new List<string>();
        while (seq.HasData) result.Add(seq.ReadObjectIdentifier());
        return result;
    }

    public bool HasUnsupportedCriticalExtension() => extensions.Unsupported;

    public ISet<string>? GetCriticalExtensionOIDs() => extensions.Oids(true);

    public ISet<string>? GetNonCriticalExtensionOIDs() => extensions.Oids(false);

    public JavaByte[]? GetExtensionValue(string oid) => extensions.Value(oid);

    public override string ToString() => "[\n  Version: V" + version + "\n  Subject: " + subject
                                         + "\n  Signature Algorithm: " + GetSigAlgName() + ", OID = " + sigAlgOid
                                         + "\n  Validity: [From: " + notBefore + ",\n               To: " + notAfter
                                         + "]\n  Issuer: " + issuer + "\n  SerialNumber: [    "
                                         + JavaBigIntegers.ToString(serial, 16) + "]\n]";
}

/// <summary>java.security.cert.CRLReason: the reasonCode extension's values, in their order.</summary>
public sealed class JavaCRLReason
{
    public static readonly JavaCRLReason UNSPECIFIED = new("UNSPECIFIED", 0);
    public static readonly JavaCRLReason KEY_COMPROMISE = new("KEY_COMPROMISE", 1);
    public static readonly JavaCRLReason CA_COMPROMISE = new("CA_COMPROMISE", 2);
    public static readonly JavaCRLReason AFFILIATION_CHANGED = new("AFFILIATION_CHANGED", 3);
    public static readonly JavaCRLReason SUPERSEDED = new("SUPERSEDED", 4);
    public static readonly JavaCRLReason CESSATION_OF_OPERATION = new("CESSATION_OF_OPERATION", 5);
    public static readonly JavaCRLReason CERTIFICATE_HOLD = new("CERTIFICATE_HOLD", 6);
    public static readonly JavaCRLReason UNUSED = new("UNUSED", 7);
    public static readonly JavaCRLReason REMOVE_FROM_CRL = new("REMOVE_FROM_CRL", 8);
    public static readonly JavaCRLReason PRIVILEGE_WITHDRAWN = new("PRIVILEGE_WITHDRAWN", 9);
    public static readonly JavaCRLReason AA_COMPROMISE = new("AA_COMPROMISE", 10);

    private static readonly JavaCRLReason[] All =
    {
        UNSPECIFIED, KEY_COMPROMISE, CA_COMPROMISE, AFFILIATION_CHANGED, SUPERSEDED, CESSATION_OF_OPERATION,
        CERTIFICATE_HOLD, UNUSED, REMOVE_FROM_CRL, PRIVILEGE_WITHDRAWN, AA_COMPROMISE,
    };

    private readonly string name;
    private readonly int ordinal;

    private JavaCRLReason(string name, int ordinal)
    {
        this.name = name;
        this.ordinal = ordinal;
    }

    public static JavaCRLReason[] Values() => (JavaCRLReason[]) All.Clone();

    public static JavaCRLReason ValueOf(string name) =>
        All.FirstOrDefault(r => r.name == name) ?? throw new ArgumentException("No enum constant " + name);

    internal static JavaCRLReason Of(int code) => code >= 0 && code < All.Length ? All[code] : UNSPECIFIED;

    public string Name() => name;

    public int Ordinal() => ordinal;

    public override string ToString() => name;
}

/// <summary>java.security.cert.CRL: a revocation list, asked whether it revokes a certificate.</summary>
public abstract class JavaCRL
{
    private readonly string type;

    protected JavaCRL(string type) => this.type = type;

    /// <summary>Java's getType(): C# keeps GetType() for the runtime type.</summary>
    public string GetCRLType() => type;

    public abstract bool IsRevoked(JavaCertificate certificate);
}

/// <summary>java.security.cert.X509CRLEntry: a revoked certificate's serial number, date, reason and extensions.</summary>
public class JavaX509CRLEntry : IJavaX509Extension
{
    private readonly byte[] encoded;
    private readonly JavaX509Extensions extensions = JavaX509Extensions.None;

    internal JavaX509CRLEntry(byte[] der)
    {
        encoded = der;
        var entry = new AsnReader(der, AsnEncodingRules.BER).ReadSequence();
        SerialNumber = entry.ReadInteger();
        RevocationDate = JavaDer.ReadTime(entry);
        if (entry.HasData) extensions = JavaX509Extensions.Read(entry);
    }

    private System.Numerics.BigInteger SerialNumber { get; }

    private JavaDate RevocationDate { get; }

    public System.Numerics.BigInteger GetSerialNumber() => SerialNumber;

    public JavaDate GetRevocationDate() => new(RevocationDate.GetTime());

    public JavaCRLReason? GetRevocationReason()
    {
        byte[]? raw = extensions.Raw("2.5.29.21");
        if (raw == null) return null;
        var code = new System.Numerics.BigInteger(new AsnReader(raw, AsnEncodingRules.BER).ReadEnumeratedBytes().Span,
                                                  isUnsigned: false, isBigEndian: true);
        return JavaCRLReason.Of((int) code);
    }

    public JavaX500Principal? GetCertificateIssuer() => null;

    public bool HasExtensions() => extensions.Any;

    public JavaByte[] GetEncoded() => ((byte[]) encoded.Clone()).AsSigned();

    public bool HasUnsupportedCriticalExtension() => extensions.Unsupported;

    public ISet<string>? GetCriticalExtensionOIDs() => extensions.Oids(true);

    public ISet<string>? GetNonCriticalExtensionOIDs() => extensions.Oids(false);

    public JavaByte[]? GetExtensionValue(string oid) => extensions.Value(oid);

    public override bool Equals(object? other) => other is JavaX509CRLEntry e && encoded.AsSpan().SequenceEqual(e.encoded);

    public override int GetHashCode() => JavaDer.HashCode(encoded);

    public override string ToString() => "SerialNumber: [" + JavaBigIntegers.ToString(SerialNumber, 16)
                                         + "]  On: " + RevocationDate;
}

/// <summary>java.security.cert.X509CRL, parsed from its DER: issuer, this and next update, revoked entries, signature.</summary>
public class JavaX509CRL : JavaCRL, IJavaX509Extension
{
    private readonly byte[] encoded;
    private readonly byte[] tbs;
    private readonly string sigAlgOid;
    private readonly byte[]? sigAlgParams;
    private readonly byte[] signature;
    private readonly int version;
    private readonly JavaX500Principal issuer;
    private readonly JavaDate thisUpdate;
    private readonly JavaDate? nextUpdate;
    private readonly List<JavaX509CRLEntry> revoked = new();
    private readonly JavaX509Extensions extensions = JavaX509Extensions.None;

    public JavaX509CRL(JavaByte[] der) : this(der.AsUnsigned(), true) { }

    internal JavaX509CRL(byte[] der, bool parsed) : base("X.509")
    {
        encoded = (byte[]) der.Clone();
        try
        {
            var crl = new AsnReader(encoded, AsnEncodingRules.BER).ReadSequence();
            tbs = crl.PeekEncodedValue().ToArray();
            var t = crl.ReadSequence();
            (sigAlgOid, sigAlgParams) = JavaX509Certificate.ReadAlgorithm(crl);
            signature = crl.ReadBitString(out _);
            version = t.PeekTag().HasSameClassAndValue(Asn1Tag.Integer) ? (int) t.ReadInteger() + 1 : 1;
            t.ReadSequence();
            issuer = new JavaX500Principal(t.ReadEncodedValue().ToArray(), true);
            thisUpdate = JavaDer.ReadTime(t);
            if (JavaDer.NextIsTime(t)) nextUpdate = JavaDer.ReadTime(t);
            if (t.HasData && t.PeekTag().HasSameClassAndValue(Asn1Tag.Sequence))
            {
                var entries = t.ReadSequence();
                while (entries.HasData) revoked.Add(new JavaX509CRLEntry(entries.ReadEncodedValue().ToArray()));
            }
            if (t.HasData && t.PeekTag().HasSameClassAndValue(new Asn1Tag(TagClass.ContextSpecific, 0)))
                extensions = JavaX509Extensions.Read(t.ReadSequence(new Asn1Tag(TagClass.ContextSpecific, 0, true)));
        }
        catch (AsnContentException e)
        {
            throw new JavaCRLException("Parsing error: " + e.Message, e);
        }
    }

    public JavaByte[] GetEncoded() => ((byte[]) encoded.Clone()).AsSigned();

    public JavaByte[] GetTBSCertList() => ((byte[]) tbs.Clone()).AsSigned();

    public JavaByte[] GetSignature() => ((byte[]) signature.Clone()).AsSigned();

    public string GetSigAlgOID() => sigAlgOid;

    public string GetSigAlgName() => JavaSignatureAlgorithm.NameOf(sigAlgOid);

    public JavaByte[]? GetSigAlgParams() => sigAlgParams == null ? null : ((byte[]) sigAlgParams.Clone()).AsSigned();

    public int GetVersion() => version;

    public JavaX500Principal GetIssuerX500Principal() => issuer;

    public IJavaPrincipal GetIssuerDN() => new JavaX500Name(issuer);

    public JavaDate GetThisUpdate() => new(thisUpdate.GetTime());

    public JavaDate? GetNextUpdate() => nextUpdate == null ? null : new JavaDate(nextUpdate.GetTime());

    public JavaX509CRLEntry? GetRevokedCertificate(System.Numerics.BigInteger serialNumber) =>
        revoked.FirstOrDefault(e => e.GetSerialNumber() == serialNumber);

    public JavaX509CRLEntry? GetRevokedCertificate(JavaX509Certificate certificate) =>
        GetRevokedCertificate(certificate.GetSerialNumber());

    public ISet<JavaX509CRLEntry>? GetRevokedCertificates() =>
        revoked.Count == 0 ? null : new HashSet<JavaX509CRLEntry>(revoked);

    public override bool IsRevoked(JavaCertificate certificate) =>
        certificate is JavaX509Certificate x && GetRevokedCertificate(x.GetSerialNumber()) != null;

    public void Verify(IJavaPublicKey key)
    {
        try
        {
            JavaX509Certificate.VerifySignature(key, tbs, signature, sigAlgOid, sigAlgParams);
        }
        catch (JavaSignatureException e) when (e.Message == "Signature does not match.")
        {
            throw new JavaSignatureException("Signature does not match.");
        }
    }

    public void Verify(IJavaPublicKey key, string? sigProvider) => Verify(key);

    public void Verify(IJavaPublicKey key, JavaProvider? sigProvider) => Verify(key);

    public bool HasUnsupportedCriticalExtension() => extensions.Unsupported;

    public ISet<string>? GetCriticalExtensionOIDs() => extensions.Oids(true);

    public ISet<string>? GetNonCriticalExtensionOIDs() => extensions.Oids(false);

    public JavaByte[]? GetExtensionValue(string oid) => extensions.Value(oid);

    public override bool Equals(object? other) => other is JavaX509CRL c && encoded.AsSpan().SequenceEqual(c.encoded);

    public override int GetHashCode() => JavaDer.HashCode(encoded);

    public override string ToString() => "X.509 CRL v" + version + "\nIssuer: " + issuer + "\nThis Update: " + thisUpdate
                                         + "\nNext Update: " + (nextUpdate?.ToString() ?? "NOT SPECIFIED");
}

/// <summary>
/// java.security.cert.CertificateFactory for X.509: certificates and CRLs from DER or PEM, one at a time or all of a
/// stream; a PKCS#7 SignedData's certificates and CRLs too.
/// </summary>
public class JavaCertificateFactory
{
    private readonly string type;

    private JavaCertificateFactory(string type)
    {
        if (!type.Equals("X.509", StringComparison.OrdinalIgnoreCase) && !type.Equals("X509", StringComparison.OrdinalIgnoreCase))
            throw new JavaCertificateException(type + " not found");
        this.type = type;
    }

    public static JavaCertificateFactory GetInstance(string type) => new(type);

    public static JavaCertificateFactory GetInstance(string type, string provider)
    {
        if (JavaSecurity.GetProvider(provider) == null) throw new JavaNoSuchProviderException("no such provider: " + provider);
        return new JavaCertificateFactory(type);
    }

    public static JavaCertificateFactory GetInstance(string type, JavaProvider provider) => new(type);

    public string GetCertificateFactoryType() => type;

    public JavaCertificate GenerateCertificate(Stream input)
    {
        byte[] der = JavaDer.ReadObject(input) ?? throw new JavaCertificateException("Could not parse certificate: java.io.IOException: Empty input");
        return new JavaX509Certificate(der, true);
    }

    public List<JavaCertificate> GenerateCertificates(Stream input)
    {
        var result = new List<JavaCertificate>();
        byte[]? der;
        while ((der = JavaDer.ReadObject(input)) != null)
        {
            var pkcs7 = SignedData(der, 0);
            if (pkcs7 != null) result.AddRange(pkcs7.Select(c => new JavaX509Certificate(c, true)));
            else result.Add(new JavaX509Certificate(der, true));
        }
        return result;
    }

    public JavaCRL GenerateCRL(Stream input)
    {
        byte[] der = JavaDer.ReadObject(input) ?? throw new JavaCRLException("Empty input");
        return new JavaX509CRL(der, true);
    }

    public List<JavaCRL> GenerateCRLs(Stream input)
    {
        var result = new List<JavaCRL>();
        byte[]? der;
        while ((der = JavaDer.ReadObject(input)) != null)
        {
            var pkcs7 = SignedData(der, 1);
            if (pkcs7 != null) result.AddRange(pkcs7.Select(c => new JavaX509CRL(c, true)));
            else result.Add(new JavaX509CRL(der, true));
        }
        return result;
    }

    /// <summary>A PKCS#7 SignedData's certificates ([0]) or CRLs ([1]); null for no SignedData.</summary>
    private static List<byte[]>? SignedData(byte[] der, int tag)
    {
        try
        {
            var info = new AsnReader(der, AsnEncodingRules.BER).ReadSequence();
            if (!info.PeekTag().HasSameClassAndValue(Asn1Tag.ObjectIdentifier)
                || info.ReadObjectIdentifier() != "1.2.840.113549.1.7.2") return null;
            var signed = info.ReadSequence(new Asn1Tag(TagClass.ContextSpecific, 0, true)).ReadSequence();
            signed.ReadInteger();
            signed.ReadSetOf(skipSortOrderValidation: true);
            signed.ReadSequence();
            var result = new List<byte[]>();
            while (signed.HasData)
            {
                Asn1Tag next = signed.PeekTag();
                if (next.TagClass != TagClass.ContextSpecific) break;
                var set = signed.ReadSetOf(skipSortOrderValidation: true, expectedTag: new Asn1Tag(TagClass.ContextSpecific, next.TagValue, true));
                if (next.TagValue != tag) continue;
                while (set.HasData) result.Add(set.ReadEncodedValue().ToArray());
            }
            return result;
        }
        catch (AsnContentException)
        {
            return null;
        }
    }
}

/// <summary>
/// java.security.KeyStore: PKCS#12 through the BCL (its keys with their certificates, as key entries), JKS's trusted
/// certificates (the JDK's cacerts) read as Java writes them; aliases in order, certificates and keys by alias.
/// </summary>
public class JavaKeyStore
{
    private sealed record Entry(JavaPrivateKey? Key, JavaCertificate[] Chain);

    private readonly string type;
    private readonly List<string> aliases = new();
    private readonly Dictionary<string, Entry> entries = new(StringComparer.OrdinalIgnoreCase);
    private bool loaded;

    private JavaKeyStore(string type) => this.type = type;

    public static JavaKeyStore GetInstance(string type)
    {
        if (type.ToUpperInvariant() is not ("PKCS12" or "JKS" or "JCEKS"))
            throw new JavaKeyStoreException(type + " not found");
        return new JavaKeyStore(type);
    }

    public static JavaKeyStore GetInstance(string type, string provider)
    {
        if (JavaSecurity.GetProvider(provider) == null) throw new JavaNoSuchProviderException("no such provider: " + provider);
        return GetInstance(type);
    }

    public static JavaKeyStore GetInstance(string type, JavaProvider provider) => GetInstance(type);

    public static string GetDefaultType() => "pkcs12";

    public string GetKeyStoreType() => type;

    public void Load(Stream? stream, char[]? password)
    {
        aliases.Clear();
        entries.Clear();
        loaded = true;
        if (stream == null) return;
        var buffer = new MemoryStream();
        stream.CopyTo(buffer);
        byte[] bytes = buffer.ToArray();
        uint magic = bytes.Length < 4 ? 0 : (uint) (bytes[0] << 24 | bytes[1] << 16 | bytes[2] << 8 | bytes[3]);
        if (magic is 0xFEEDFEED or 0xCECECECE) LoadJks(bytes);
        else LoadPkcs12(bytes, password);
    }

    private void LoadPkcs12(byte[] bytes, char[]? password)
    {
        X509Certificate2Collection collection;
        try
        {
            collection = X509CertificateLoader.LoadPkcs12Collection(bytes, password == null ? null : new string(password),
                                                                    X509KeyStorageFlags.Exportable);
        }
        catch (CryptographicException e)
        {
            throw new IOException("keystore password was incorrect", e);
        }
        var certificates = collection.Select(c => new JavaX509Certificate(c.RawData, true)).ToList();
        int index = 0;
        for (int i = 0; i < collection.Count; i++)
        {
            X509Certificate2 c = collection[i];
            AsymmetricAlgorithm? key = c.HasPrivateKey
                ? (AsymmetricAlgorithm?) c.GetRSAPrivateKey() ?? (AsymmetricAlgorithm?) c.GetECDsaPrivateKey() ?? c.GetDSAPrivateKey()
                : null;
            if (key == null) continue;
            // the BCL's key may live in the platform's store: a copy that exports
            AsymmetricAlgorithm copy = JavaKeys.ImportPkcs8(key.ExportPkcs8PrivateKey());
            string alias = Alias(c, index++);
            Add(alias, new Entry(new JavaPrivateKey(copy), Chain(certificates[i], certificates)));
        }
        if (index == 0)
            foreach (var (c, i) in collection.Select((c, i) => (c, i)))
                Add(Alias(c, i), new Entry(null, new JavaCertificate[] { certificates[i] }));
    }

    private static string Alias(X509Certificate2 certificate, int index)
    {
        string? friendly = null;
        try
        {
            friendly = certificate.FriendlyName;
        }
        catch (PlatformNotSupportedException) { }
        return string.IsNullOrEmpty(friendly) ? index.ToString(CultureInfo.InvariantCulture) : friendly.ToLowerInvariant();
    }

    private static JavaCertificate[] Chain(JavaX509Certificate leaf, List<JavaX509Certificate> all)
    {
        var chain = new List<JavaCertificate> { leaf };
        JavaX509Certificate current = leaf;
        while (!current.GetIssuerX500Principal().Equals(current.GetSubjectX500Principal()))
        {
            JavaX509Certificate? issuer = all.FirstOrDefault(c => !chain.Contains(c)
                                                                  && c.GetSubjectX500Principal().Equals(current.GetIssuerX500Principal()));
            if (issuer == null) break;
            chain.Add(issuer);
            current = issuer;
        }
        return chain.ToArray();
    }

    private void LoadJks(byte[] bytes)
    {
        var input = new DataInputStream(new MemoryStream(bytes));
        input.ReadInt();
        int version = input.ReadInt();
        int count = input.ReadInt();
        for (int i = 0; i < count; i++)
        {
            int tag = input.ReadInt();
            string alias = input.ReadUTF();
            input.ReadLong();
            if (tag == 1)
            {
                var protectedKey = new JavaByte[input.ReadInt()];
                input.ReadFully(protectedKey);
                int chainLength = input.ReadInt();
                var chain = new JavaCertificate[chainLength];
                for (int j = 0; j < chainLength; j++) chain[j] = ReadJksCertificate(input, version);
                Add(alias, new Entry(null, chain));
            }
            else if (tag == 2) Add(alias, new Entry(null, new[] { ReadJksCertificate(input, version) }));
            else throw new IOException("Unrecognized keystore entry: " + tag);
        }
    }

    private static JavaCertificate ReadJksCertificate(DataInputStream input, int version)
    {
        if (version == 2) input.ReadUTF();
        var der = new JavaByte[input.ReadInt()];
        input.ReadFully(der);
        return new JavaX509Certificate(der);
    }

    private void Add(string alias, Entry entry)
    {
        if (!entries.ContainsKey(alias)) aliases.Add(alias);
        entries[alias] = entry;
    }

    private void Loaded()
    {
        if (!loaded) throw new JavaKeyStoreException("Uninitialized keystore");
    }

    public IJavaEnumeration<string> Aliases()
    {
        Loaded();
        return new JavaEnumeration<string>(aliases.ToList());
    }

    public bool ContainsAlias(string alias)
    {
        Loaded();
        return entries.ContainsKey(alias);
    }

    public int Size()
    {
        Loaded();
        return entries.Count;
    }

    public bool IsKeyEntry(string alias)
    {
        Loaded();
        return entries.TryGetValue(alias, out Entry? e) && (e.Key != null || e.Chain.Length > 1);
    }

    public bool IsCertificateEntry(string alias)
    {
        Loaded();
        return entries.TryGetValue(alias, out Entry? e) && e.Key == null && e.Chain.Length == 1;
    }

    public JavaCertificate? GetCertificate(string alias)
    {
        Loaded();
        return entries.TryGetValue(alias, out Entry? e) ? e.Chain.FirstOrDefault() : null;
    }

    public JavaCertificate[]? GetCertificateChain(string alias)
    {
        Loaded();
        return entries.TryGetValue(alias, out Entry? e) && e.Key != null ? (JavaCertificate[]) e.Chain.Clone() : null;
    }

    public string? GetCertificateAlias(JavaCertificate certificate)
    {
        Loaded();
        return aliases.FirstOrDefault(a => entries[a].Chain.Length > 0 && entries[a].Chain[0].Equals(certificate));
    }

    public IJavaKey? GetKey(string alias, char[]? password)
    {
        Loaded();
        if (!entries.TryGetValue(alias, out Entry? e)) return null;
        if (e.Key == null && e.Chain.Length > 1)
            throw new JavaUnrecoverableKeyException("JKS private keys are not supported");
        return e.Key;
    }

    public void SetCertificateEntry(string alias, JavaCertificate certificate)
    {
        Loaded();
        if (entries.TryGetValue(alias, out Entry? e) && e.Key != null)
            throw new JavaKeyStoreException("Cannot overwrite own certificate");
        Add(alias, new Entry(null, new[] { certificate }));
    }

    public void DeleteEntry(string alias)
    {
        Loaded();
        if (entries.Remove(alias)) aliases.RemoveAll(a => string.Equals(a, alias, StringComparison.OrdinalIgnoreCase));
    }
}

/// <summary>java.math.BigInteger's members C#'s BigInteger lacks: toString in a radix, Java's digits.</summary>
public static class JavaBigIntegers
{
    public static string ToString(System.Numerics.BigInteger value, int radix)
    {
        if (radix < 2 || radix > 36) radix = 10;
        if (value.IsZero) return "0";
        if (radix == 10) return value.ToString(CultureInfo.InvariantCulture);
        bool negative = value.Sign < 0;
        var magnitude = System.Numerics.BigInteger.Abs(value);
        var digits = new StringBuilder();
        while (!magnitude.IsZero)
        {
            int digit = (int) (magnitude % radix);
            digits.Insert(0, (char) (digit < 10 ? '0' + digit : 'a' + digit - 10));
            magnitude /= radix;
        }
        return negative ? "-" + digits : digits.ToString();
    }
}

// ------------------------------------------------------------------------------------------------------- javax.crypto

public class JavaNoSuchPaddingException : JavaGeneralSecurityException
{
    public JavaNoSuchPaddingException() { }

    public JavaNoSuchPaddingException(string? message) : base(message) { }
}

public class JavaIllegalBlockSizeException : JavaGeneralSecurityException
{
    public JavaIllegalBlockSizeException() { }

    public JavaIllegalBlockSizeException(string? message) : base(message) { }
}

public class JavaBadPaddingException : JavaGeneralSecurityException
{
    public JavaBadPaddingException() { }

    public JavaBadPaddingException(string? message) : base(message) { }
}

/// <summary>javax.crypto.SecretKey: a symmetric key.</summary>
public interface IJavaSecretKey : IJavaKey { }

/// <summary>javax.crypto.spec.SecretKeySpec: a key's raw bytes and its algorithm.</summary>
public class JavaSecretKeySpec : IJavaSecretKey, IJavaAlgorithmParameterSpec
{
    private readonly byte[] key;
    private readonly string algorithm;

    public JavaSecretKeySpec(JavaByte[] key, string algorithm) : this(key, 0, key?.Length ?? 0, algorithm) { }

    public JavaSecretKeySpec(JavaByte[] key, int offset, int len, string algorithm)
    {
        if (key == null || algorithm == null) throw new ArgumentException("Missing argument");
        if (key.Length == 0) throw new ArgumentException("Empty key");
        this.key = key.AsUnsigned().AsSpan(offset, len).ToArray();
        this.algorithm = algorithm;
    }

    internal byte[] Raw => key;

    public string GetAlgorithm() => algorithm;

    public string GetFormat() => "RAW";

    public JavaByte[] GetEncoded() => ((byte[]) key.Clone()).AsSigned();

    public override bool Equals(object? other) => other is JavaSecretKeySpec k
                                                  && string.Equals(algorithm, k.algorithm, StringComparison.OrdinalIgnoreCase)
                                                  && key.AsSpan().SequenceEqual(k.key);

    public override int GetHashCode() => JavaDer.HashCode(key) ^ algorithm.ToLowerInvariant().GetHashCode();
}

/// <summary>javax.crypto.spec.IvParameterSpec: an initialization vector.</summary>
public class JavaIvParameterSpec : IJavaAlgorithmParameterSpec
{
    private readonly byte[] iv;

    public JavaIvParameterSpec(JavaByte[] iv) : this(iv, 0, iv.Length) { }

    public JavaIvParameterSpec(JavaByte[] iv, int offset, int len) => this.iv = iv.AsUnsigned().AsSpan(offset, len).ToArray();

    public JavaByte[] GetIV() => ((byte[]) iv.Clone()).AsSigned();

    internal byte[] Raw => iv;
}

/// <summary>The AES names Java's providers accept: AES, AES_128/192/256, and the AES-CBC OIDs (aes128/192/256-CBC).</summary>
internal static class JavaAes
{
    /// <summary>The key size in bits a name fixes; 0 for AES's any; -1 for no AES name.</summary>
    internal static int KeySize(string name) => name.ToUpperInvariant() switch
    {
        "AES" => 0,
        "AES_128" or "2.16.840.1.101.3.4.1.2" or "2.16.840.1.101.3.4.1.1" => 128,
        "AES_192" or "2.16.840.1.101.3.4.1.22" or "2.16.840.1.101.3.4.1.21" => 192,
        "AES_256" or "2.16.840.1.101.3.4.1.42" or "2.16.840.1.101.3.4.1.41" => 256,
        _ => -1,
    };
}

/// <summary>javax.crypto.KeyGenerator for AES: random keys of 128, 192 or 256 bits, 256 by default (Java 19's).</summary>
public class JavaKeyGenerator
{
    private readonly string algorithm;
    private int keySize;

    private JavaKeyGenerator(string algorithm)
    {
        int size = JavaAes.KeySize(algorithm);
        if (size < 0) throw new JavaNoSuchAlgorithmException(algorithm + " KeyGenerator not available");
        this.algorithm = algorithm;
        keySize = size == 0 ? 256 : size;
    }

    public static JavaKeyGenerator GetInstance(string algorithm) => new(algorithm);

    public static JavaKeyGenerator GetInstance(string algorithm, string provider)
    {
        if (JavaSecurity.GetProvider(provider) == null) throw new JavaNoSuchProviderException("no such provider: " + provider);
        return new JavaKeyGenerator(algorithm);
    }

    public static JavaKeyGenerator GetInstance(string algorithm, JavaProvider provider) => new(algorithm);

    public string GetAlgorithm() => algorithm;

    public void Init(RandomNumberGenerator random) { }

    public void Init(int keysize) => Init(keysize, null);

    public void Init(int keysize, RandomNumberGenerator? random)
    {
        if (keysize is not (128 or 192 or 256))
            throw new ArgumentException("Wrong keysize: must be equal to 128, 192 or 256");
        keySize = keysize;
    }

    public IJavaSecretKey GenerateKey() =>
        new JavaSecretKeySpec(RandomNumberGenerator.GetBytes(keySize / 8).AsSigned(), "AES");
}

/// <summary>java.security.AlgorithmParameters for AES: an IV, encoded as Java's, a DER OCTET STRING.</summary>
public class JavaAlgorithmParameters
{
    private readonly string algorithm;
    private byte[]? iv;

    private JavaAlgorithmParameters(string algorithm) => this.algorithm = algorithm;

    internal JavaAlgorithmParameters(string algorithm, byte[] iv) : this(algorithm) => this.iv = iv;

    public static JavaAlgorithmParameters GetInstance(string algorithm)
    {
        if (JavaAes.KeySize(algorithm) < 0) throw new JavaNoSuchAlgorithmException(algorithm + " AlgorithmParameters not available");
        return new JavaAlgorithmParameters(algorithm);
    }

    public static JavaAlgorithmParameters GetInstance(string algorithm, string provider) => GetInstance(algorithm);

    public static JavaAlgorithmParameters GetInstance(string algorithm, JavaProvider provider) => GetInstance(algorithm);

    public string GetAlgorithm() => algorithm;

    public void Init(IJavaAlgorithmParameterSpec spec)
    {
        if (spec is not JavaIvParameterSpec ivSpec) throw new JavaInvalidParameterSpecException("Inappropriate parameter specification");
        iv = (byte[]) ivSpec.Raw.Clone();
    }

    public void Init(JavaByte[] encoded) => iv = new AsnReader(encoded.AsUnsigned(), AsnEncodingRules.BER).ReadOctetString();

    public void Init(JavaByte[] encoded, string format) => Init(encoded);

    internal byte[] IV => iv ?? throw new InvalidOperationException("AlgorithmParameters not initialized");

    public JavaByte[] GetEncoded() => JavaDer.OctetString(IV);

    public JavaByte[] GetEncoded(string format) => GetEncoded();

    public override string ToString() => iv == null ? "" : "\n    iv:\n[" + JavaDer.Hex(iv) + "]\n";
}

public class JavaInvalidParameterSpecException : JavaGeneralSecurityException
{
    public JavaInvalidParameterSpecException() { }

    public JavaInvalidParameterSpecException(string? message) : base(message) { }
}

/// <summary>java.security.AlgorithmParameterGenerator for AES: a random 16-byte IV.</summary>
public class JavaAlgorithmParameterGenerator
{
    private readonly string algorithm;

    private JavaAlgorithmParameterGenerator(string algorithm) => this.algorithm = algorithm;

    public static JavaAlgorithmParameterGenerator GetInstance(string algorithm)
    {
        if (JavaAes.KeySize(algorithm) < 0)
            throw new JavaNoSuchAlgorithmException(algorithm + " AlgorithmParameterGenerator not available");
        return new JavaAlgorithmParameterGenerator(algorithm);
    }

    public static JavaAlgorithmParameterGenerator GetInstance(string algorithm, string provider) => GetInstance(algorithm);

    public static JavaAlgorithmParameterGenerator GetInstance(string algorithm, JavaProvider provider) => GetInstance(algorithm);

    public string GetAlgorithm() => algorithm;

    public void Init(int size) { }

    public void Init(int size, RandomNumberGenerator random) { }

    public JavaAlgorithmParameters GenerateParameters() => new(algorithm, RandomNumberGenerator.GetBytes(16));
}

/// <summary>
/// javax.crypto.Cipher for AES: ECB or CBC, PKCS5Padding or NoPadding ("AES" is AES/ECB/PKCS5Padding), multi-part as
/// Java's: update gives the whole blocks so far (a padded decryption keeps its last block back), doFinal the rest and
/// resets to the state after init; Java's exceptions for a bad length or bad padding.
/// </summary>
public class JavaCipher
{
    public const int ENCRYPT_MODE = 1;
    public const int DECRYPT_MODE = 2;
    public const int WRAP_MODE = 3;
    public const int UNWRAP_MODE = 4;

    private const int Block = 16;

    private readonly string transformation;
    private readonly bool cbc;
    private readonly bool padding;
    private readonly int fixedKeySize;
    private int opmode;
    private byte[]? key;
    private byte[]? iv;
    private ICryptoTransform? transform;
    private readonly List<byte> pending = new();

    private JavaCipher(string transformation)
    {
        this.transformation = transformation;
        string[] parts = transformation.Split('/');
        if (parts.Length is not (1 or 3)) throw new JavaNoSuchAlgorithmException("Invalid transformation format:" + transformation);
        fixedKeySize = JavaAes.KeySize(parts[0]);
        if (fixedKeySize < 0) throw new JavaNoSuchAlgorithmException("Cannot find any provider supporting " + transformation);
        string mode = parts.Length == 3 ? parts[1].ToUpperInvariant() : "ECB";
        string pad = parts.Length == 3 ? parts[2].ToUpperInvariant() : "PKCS5PADDING";
        cbc = mode switch
        {
            "CBC" => true,
            "ECB" => false,
            _ => throw new JavaNoSuchAlgorithmException("Cannot find any provider supporting " + transformation),
        };
        padding = pad switch
        {
            "PKCS5PADDING" or "PKCS7PADDING" => true,
            "NOPADDING" => false,
            // Java's getInstance finds no provider for the whole transformation: NoSuchAlgorithmException
            _ => throw new JavaNoSuchAlgorithmException("Cannot find any provider supporting " + transformation),
        };
    }

    public static JavaCipher GetInstance(string transformation) => new(transformation);

    public static JavaCipher GetInstance(string transformation, string provider)
    {
        if (string.IsNullOrEmpty(provider)) throw new ArgumentException("Missing provider");
        if (JavaSecurity.GetProvider(provider) == null) throw new JavaNoSuchProviderException("Provider '" + provider + "' not found");
        return new JavaCipher(transformation);
    }

    public static JavaCipher GetInstance(string transformation, JavaProvider provider) => new(transformation);

    public string GetAlgorithm() => transformation;

    public int GetBlockSize() => Block;

    public JavaByte[]? GetIV() => iv == null ? null : ((byte[]) iv.Clone()).AsSigned();

    public JavaAlgorithmParameters? GetParameters() => iv == null ? null : new JavaAlgorithmParameters("AES", (byte[]) iv.Clone());

    public int GetOutputSize(int inputLen)
    {
        int total = pending.Count + inputLen;
        return opmode == ENCRYPT_MODE && padding ? (total / Block + 1) * Block : total;
    }

    public void Init(int opmode, IJavaKey key) => Init(opmode, key, (byte[]?) null);

    public void Init(int opmode, IJavaKey key, RandomNumberGenerator random) => Init(opmode, key);

    public void Init(int opmode, IJavaKey key, IJavaAlgorithmParameterSpec? parameters)
    {
        if (parameters != null && parameters is not JavaIvParameterSpec)
            throw new JavaInvalidAlgorithmParameterException("Wrong parameter type: IV expected");
        Init(opmode, key, (parameters as JavaIvParameterSpec)?.Raw);
    }

    public void Init(int opmode, IJavaKey key, IJavaAlgorithmParameterSpec? parameters, RandomNumberGenerator random) =>
        Init(opmode, key, parameters);

    public void Init(int opmode, IJavaKey key, JavaAlgorithmParameters? parameters) => Init(opmode, key, parameters?.IV);

    public void Init(int opmode, IJavaKey key, JavaAlgorithmParameters? parameters, RandomNumberGenerator random) =>
        Init(opmode, key, parameters);

    public void Init(int opmode, JavaCertificate certificate) =>
        throw new JavaInvalidKeyException("No installed provider supports this key: (null)");

    private void Init(int opmode, IJavaKey key, byte[]? iv)
    {
        if (opmode is not (ENCRYPT_MODE or DECRYPT_MODE)) throw new JavaInvalidParameterException("Invalid operation mode");
        byte[] raw = key is JavaSecretKeySpec spec ? spec.Raw
            : key.GetEncoded()?.AsUnsigned() ?? throw new JavaInvalidKeyException("Key has no encoding");
        if (raw.Length is not (16 or 24 or 32)) throw new JavaInvalidKeyException("Invalid AES key length: " + raw.Length + " bytes");
        if (fixedKeySize > 0 && raw.Length * 8 != fixedKeySize)
            throw new JavaInvalidKeyException("The key must be " + fixedKeySize + " bits");
        if (cbc)
        {
            if (iv == null)
            {
                if (opmode == DECRYPT_MODE) throw new JavaInvalidKeyException("Parameters missing");
                iv = RandomNumberGenerator.GetBytes(Block);
            }
            else if (iv.Length != Block) throw new JavaInvalidAlgorithmParameterException("Wrong IV length: must be 16 bytes long");
        }
        else if (iv != null) throw new JavaInvalidAlgorithmParameterException("ECB mode cannot use IV");
        this.opmode = opmode;
        this.key = (byte[]) raw.Clone();
        this.iv = iv == null ? null : (byte[]) iv.Clone();
        Reset();
    }

    private void Reset()
    {
        pending.Clear();
        transform?.Dispose();
        using Aes aes = Aes.Create();
        aes.Mode = cbc ? CipherMode.CBC : CipherMode.ECB;
        aes.Padding = PaddingMode.None;
        aes.Key = key!;
        if (cbc) aes.IV = iv!;
        transform = opmode == ENCRYPT_MODE ? aes.CreateEncryptor() : aes.CreateDecryptor();
    }

    private void Initialized()
    {
        if (transform == null) throw new InvalidOperationException("Cipher not initialized");
    }

    public JavaByte[]? Update(JavaByte[] input) => Update(input, 0, input.Length);

    public JavaByte[]? Update(JavaByte[] input, int offset, int len)
    {
        Initialized();
        if (len == 0) return null;
        pending.AddRange(input.AsUnsigned().AsSpan(offset, len).ToArray());
        int count = pending.Count / Block * Block;
        // a padded decryption keeps its last block back, for doFinal to unpad
        if (opmode == DECRYPT_MODE && padding && count == pending.Count) count -= Block;
        return Process(count).AsSigned();
    }

    public int Update(JavaByte[] input, int offset, int len, JavaByte[] output) => Update(input, offset, len, output, 0);

    public int Update(JavaByte[] input, int offset, int len, JavaByte[] output, int outputOffset)
    {
        JavaByte[] result = Update(input, offset, len) ?? Array.Empty<JavaByte>();
        Array.Copy(result, 0, output, outputOffset, result.Length);
        return result.Length;
    }

    private byte[] Process(int count)
    {
        if (count <= 0) return Array.Empty<byte>();
        byte[] block = pending.GetRange(0, count).ToArray();
        pending.RemoveRange(0, count);
        var result = new byte[count];
        transform!.TransformBlock(block, 0, count, result, 0);
        return result;
    }

    public JavaByte[] DoFinal() => DoFinal(Array.Empty<JavaByte>(), 0, 0);

    public JavaByte[] DoFinal(JavaByte[] input) => DoFinal(input, 0, input.Length);

    public JavaByte[] DoFinal(JavaByte[] input, int offset, int len)
    {
        Initialized();
        try
        {
            pending.AddRange(input.AsUnsigned().AsSpan(offset, len).ToArray());
            if (opmode == ENCRYPT_MODE)
            {
                if (padding)
                {
                    int pad = Block - pending.Count % Block;
                    for (int i = 0; i < pad; i++) pending.Add((byte) pad);
                }
                else if (pending.Count % Block != 0)
                    throw new JavaIllegalBlockSizeException("Input length not multiple of 16 bytes");
                return Process(pending.Count).AsSigned();
            }
            if (pending.Count % Block != 0)
                throw new JavaIllegalBlockSizeException(padding
                    ? "Input length must be multiple of 16 when decrypting with padded cipher"
                    : "Input length not multiple of 16 bytes");
            byte[] plain = Process(pending.Count);
            if (!padding) return plain.AsSigned();
            int n = plain.Length == 0 ? 0 : plain[^1];
            if (n < 1 || n > Block || n > plain.Length || plain.AsSpan(plain.Length - n).ContainsAnyExcept((byte) n))
                throw new JavaBadPaddingException("Given final block not properly padded. Such issues can arise if a bad key is used during decryption.");
            return plain.AsSpan(0, plain.Length - n).ToArray().AsSigned();
        }
        finally
        {
            Reset();
        }
    }

    public int DoFinal(JavaByte[] output, int outputOffset)
    {
        JavaByte[] result = DoFinal();
        Array.Copy(result, 0, output, outputOffset, result.Length);
        return result.Length;
    }

    public override string ToString() => "Cipher." + transformation + ", mode: " + opmode switch
    {
        ENCRYPT_MODE => "encryption",
        DECRYPT_MODE => "decryption",
        _ => "not initialized",
    } + ", algorithm from: SunJCE";
}

public class JavaInvalidParameterException : ArgumentException
{
    public JavaInvalidParameterException() { }

    public JavaInvalidParameterException(string? message) : base(message) { }
}
