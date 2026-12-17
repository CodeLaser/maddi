using Maddi.JavaCompat;
using System;
using System.Collections;
using System.Collections.Generic;
using System.Linq;
namespace Org.Example.Lifecycleses;
public sealed class Lifecycles {
    internal static readonly IKey<ITuple>[] KEYS = { };
    internal static int Counted(IBox box) => box.Count();
    internal static int Sized<T>(Box<T> box) => box.Count();
    internal static int Sized(Named named2) => 0;
    internal static int Total(List<IBox> boxes) {
        int sum = 0;
        foreach (var box in boxes) { sum += Counted(box); }
        return sum;
    }
    internal static IBox Any(bool b) => b ? new Box<string>("s") : new Box<int>(1);
    internal static int Impacts(IImpacter impacter) => impacter.Impacts().Count;
    internal static int Weights(IOverrides overrides) => overrides.Weights.Count;
    internal static bool Graded(IGraded graded) => graded.Grades() != null;
    internal static INode2 node() => new Node2<string>();
    internal static int Based(Base @base) => 1;
    internal static int Nodes() {
        var n = node();
        return Based((Base) n) + n.Size();
    }
    internal static int CountOf(bool b) => Any(b).Count();
    internal static object First(bool b) => Any(b).Get;
    internal static int Sum(IReadOnlyList<IBox> boxes) => boxes.Count;
    internal static T Attribute<T>(IKey<T> key) where T : ITuple => default;
    internal static int named() {
        int n = 0;
        foreach (IKey<ITuple> k in KEYS) {
            n += k.name.Length;
            Attribute(k);
        }
        return n;
    }

    public interface IActivitySupport { bool IsActive(); }
    public sealed class ActivitySupportLambda(Func<bool> f) : IActivitySupport { public bool IsActive() => f(); }
    public abstract class Base { }
    public class Box<T> : IBox {
        public T Get { get; }
        internal Box(T value) { this.Get = value; }
        public int Count() => 1;
        public void Set(T t) { }
        public virtual object Mapping() => default;
        object IBox.Get => Get;
        int IBox.Count() => Count();
    }
    public interface IBox {
        object Get { get; }
        int Count();
    }

    public sealed class Counter<T> {
        internal int count;
        internal T last;
    }

    public interface IGrade<G> : IGrade where G : IGrade<G> { }
    public interface IGrade { }

    public interface IGraded<G> : IGraded where G : IGrade<G> {
        ISet<G> Grades();
        int Rank();
        IEnumerable IGraded.Grades() => (IEnumerable) Grades();
        int IGraded.Rank() => Rank();
    }
    public interface IGraded {
        IEnumerable Grades();
        int Rank();
    }

    public sealed class Holder<T> : IHolder {
        internal readonly object[] items = { };
        public T First() => default;
        object[] IHolder.items => items;
        object IHolder.First() => First();
    }
    public interface IHolder {
        internal object[] items { get; }
        object First();
    }

    public interface IImpacter<G> : IImpacter where G : IGrade<G> {
        List<G> Impacts();
        IList IImpacter.Impacts() => (IList) Impacts();
    }
    public interface IImpacter {
        IList Impacts();
        public static IImpacter None() => null;
    }
    public sealed class ImpacterLambda<G>(Func<List<G>> f) : IImpacter<G> where G : IGrade<G> { public List<G> Impacts() => f(); }

    public sealed class Key<T> : IKey<T> where T : ITuple {
        internal readonly string name = "k";
        string IKey<T>.name => name;
    }
    public interface IKey<out T> where T : ITuple { string name { get; } }

    public sealed class Named : Box<string> {
        internal Named() : base("n") { }
        public override object Mapping() => "m";
    }

    public abstract class Node<Left_> where Left_ : ITuple {
        private readonly ITupleLifecycle downstream;
        protected internal Node(ITupleLifecycle downstream) { this.downstream = downstream; }
        public bool Active() => downstream.IsActive();
        public void Done() { downstream.AfterAllFactsInserted(true); }
    }

    public sealed class Node2<T> : Base, INode2 {
        public int Size() => 0;
        int INode2.Size() => Size();
    }
    public interface INode2 { int Size(); }

    public sealed record Overrides<G>(IDictionary<string, G> Weights) : IOverrides where G : IGrade<G> {
        public bool Equals(Overrides<G> other) => other is not null && JavaEquality.Equal(Weights, other.Weights);
        public override int GetHashCode() => HashCode.Combine(JavaEquality.Hash(Weights));
        public override string ToString() => "Overrides[weights=" + JavaString.ValueOf(Weights) + "]";
        IDictionary IOverrides.Weights => (IDictionary) Weights;
    }
    public interface IOverrides { IDictionary Weights { get; } }

    public readonly record struct Pair(int Size) : ITuple {
        int ITuple.Size() => Size;
        public override string ToString() => "Pair[size=" + JavaString.ValueOf(Size) + "]";
    }

    public sealed class PairNode : Node<Pair> {
        internal PairNode(ITupleLifecycle<Pair> next) : base(ITupleLifecycle.Same(next)) { }
    }

    public sealed class Scored<G> : IScored where G : IGrade<G> {
        internal IImpacter<G> Narrowed(IImpacter raw) => (IImpacter<G>) raw;
        IImpacter IScored.Narrowed(IImpacter raw) => Narrowed(raw);
    }
    public interface IScored { internal IImpacter Narrowed(IImpacter raw); }

    public interface ITuple { int Size(); }
    public sealed class TupleLambda(Func<int> f) : ITuple { public int Size() => f(); }

    public interface ITupleLifecycle<in Tuple_> : IActivitySupport, ITupleLifecycle where Tuple_ : ITuple {
        void Insert(Tuple_ tuple);
        void AfterAllFactsInserted(bool canProduce);
        void ITupleLifecycle.AfterAllFactsInserted(bool canProduce) => AfterAllFactsInserted(canProduce);
    }
    public interface ITupleLifecycle : IActivitySupport {
        void AfterAllFactsInserted(bool canProduce);
        public static ITupleLifecycle<T> Same<T>(ITupleLifecycle<T> lifecycle) where T : ITuple => lifecycle;
    }

    public sealed class Typed<A> : ITyped {
        public Type Kind { get; }
        internal Typed(Type type) { this.Kind = type; }
        Type ITyped.Kind => Kind;
    }
    public interface ITyped { Type Kind { get; } }

    internal sealed class Uses {
        private Counter<object> counter;
        private IHolder holder;
        private ITyped typed;
        private Box<ITuple> boxed;
        internal void Bump() { counter.count = 1; }
        internal int Items() => holder.items.Length;
        internal string Name() => typed.Kind.Name;
    }
}
