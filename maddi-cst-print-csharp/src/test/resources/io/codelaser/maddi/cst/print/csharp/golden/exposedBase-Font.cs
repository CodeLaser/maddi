namespace Org.Example.Fonts;
public sealed class Font {
    public RangeItem Range() => new RangeItem();
    public abstract class Item { internal int offset; }
    public sealed class RangeItem : Item { }
}
