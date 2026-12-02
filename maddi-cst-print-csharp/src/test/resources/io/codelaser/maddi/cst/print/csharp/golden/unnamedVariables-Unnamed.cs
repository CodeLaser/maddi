using Maddi.JavaCompat;
using System;
using System.Collections.Generic;
namespace As;
internal sealed class Unnamed {
    internal static int Count(IS s, List<string> list) {
        int n = 0;
        foreach (string _ in list) { n++; }
        _ = list.Count;
        try { n += list[0].Length; } catch (Exception _) { n--; }
        return s switch { A _ => n, D d => d.Y };
    }

    internal readonly record struct A(int X) : IS {
        public override string ToString() => "A[x=" + JavaString.ValueOf(X) + "]";
    }

    internal readonly record struct D(int Y) : IS {
        public override string ToString() => "D[y=" + JavaString.ValueOf(Y) + "]";
    }
    internal interface IS { }
}
