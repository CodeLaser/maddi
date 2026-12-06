using Maddi.JavaCompat;
using System.Collections.Generic;
using System.Linq;
namespace Org.Example.Fonts;
public sealed class Gids {
    internal static int Gid(int code) => code + 1;
    public static ISet<int> Map(ISet<int> codes) => codes.Select((int i) => {
        if (i < 0) { return i; }
        return Gid(i);
    }).ToHashSet();
}
