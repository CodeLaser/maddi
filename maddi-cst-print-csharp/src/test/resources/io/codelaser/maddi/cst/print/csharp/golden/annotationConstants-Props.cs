using System;
namespace A;
public sealed class PropsAttribute : Attribute {
    public PropsAttribute() { }
    public string End { get; set; } = PLACEHOLDER;
    public const string PREFIX = "nacos.";
    public const string END = "end";
    public const string PLACEHOLDER = "${" + PREFIX + END + ":}";
}
