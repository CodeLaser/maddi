using Maddi.JavaCompat;
using System;
using System.Collections;
using System.Collections.Generic;
namespace Org.Example.Unbound;
internal sealed class Checks {
    internal static T EnsureNotEmpty<T>(T c) where T : IEnumerable {
        if (c.IsEmpty()) { throw new ArgumentException(); }
        return c;
    }
    internal static int Size(IList list) => list.Count;
    internal static List<string> Names(List<string> names) => EnsureNotEmpty(names);
}
