using System;
namespace A;
public sealed class Background {
    [Obsolete]
    public string Builder { get; }
    public Background(string builder) { this.Builder = builder; }
}
