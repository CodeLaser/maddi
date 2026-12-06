namespace Org.Example.Overriddenprops;
public abstract class Props {
    public virtual string Role => null;
    public virtual sbyte[] Id => null;
    public virtual Props SetId(sbyte[] id) => this;
    internal static string Describe(Props p) => p.Role + p.Id.Length;
    public sealed class Plain : Props {
        public override string Role { get; }
        private sbyte[] elemId;
        public Plain(string name) { this.Role = name; }
        public override sbyte[] Id => elemId;
        public override Props SetId(sbyte[] id) {
            this.elemId = id;
            return this;
        }
    }
}
