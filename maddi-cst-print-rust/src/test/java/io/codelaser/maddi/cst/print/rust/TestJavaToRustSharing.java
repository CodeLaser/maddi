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


package io.codelaser.maddi.cst.print.rust;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.impl.analysis.PropertyImpl;
import io.codelaser.maddi.cst.impl.analysis.ValueImpl;

/**
 * Java's shared objects (rust-printing.md, "Shared objects"): a type whose objects a method keeps (a dependent
 * parameter) and a field or collection holds is {@code crate::jrt::Shared<T>}, Java's reference: a clone shares,
 * {@code ==} and hashing are identity. The borrow checker still judges the handles.
 */
public class TestJavaToRustSharing extends CommonJavaToRust {

    @Language("java")
    private static final String GRAPH = """
            package a.b;
            import java.util.ArrayList;
            import java.util.HashSet;
            import java.util.List;
            import java.util.Set;
            public class Graph {
                // fernflower's Statement and StatEdge: an edge keeps both its nodes, both nodes keep the edge
                public static class Node {
                    private int id;
                    private final List<Edge> succs = new ArrayList<>();
                    private final List<Edge> preds = new ArrayList<>();
                    public Node(int id) { this.id = id; }
                    public void addSuccessor(Edge e) {
                        succs.add(e);
                        e.getDestination().preds.add(e);
                    }
                    public Edge connect(Node to) {
                        Edge e = new Edge(this, to);
                        addSuccessor(e);
                        return e;
                    }
                    public List<Edge> getSuccs() { return succs; }
                    public int getId() { return id; }
                    public void setId(int id) { this.id = id; }
                }
                public static class Edge {
                    private final Node source;
                    private final Node destination;
                    public Edge(Node source, Node destination) { this.source = source; this.destination = destination; }
                    public Node getSource() { return source; }
                    public Node getDestination() { return destination; }
                }
                public static class User {
                    public int link(Node a, Node b) {
                        Edge e = a.connect(b);
                        b.setId(a.getId() + 1);
                        return e.getSource() == a ? a.getSuccs().size() : -1;
                    }
                    public int reach(Node start) {
                        Set<Node> seen = new HashSet<>();
                        List<Node> todo = new ArrayList<>();
                        todo.add(start);
                        while (!todo.isEmpty()) {
                            Node n = todo.remove(todo.size() - 1);
                            if (seen.add(n)) {
                                for (Edge e : n.getSuccs()) todo.add(e.getDestination());
                            }
                        }
                        return seen.size();
                    }
                }
            }
            """;

    private List<TypeInfo> graphTypes() {
        return graphTypes(false);
    }

    private List<TypeInfo> graphTypes(boolean wrongVerdict) {
        List<TypeInfo> types = parse(GRAPH);
        TypeInfo graph = types.getFirst();
        TypeInfo node = graph.findSubType("Node");
        TypeInfo edge = graph.findSubType("Edge");
        TypeInfo user = graph.findSubType("User");
        modifying(node, "addSuccessor", "connect", "setId");
        nonModifying(node, "getSuccs", "getId");
        nonModifying(edge, "getSource", "getDestination");
        nonModifying(user, "link", "reach");
        // kept: the edge keeps both nodes, the node keeps the edge, connect keeps 'to' in a new edge
        // kept and modified: the destination it reaches gets the edge (e.getDestination().preds.add(e))
        method(node, "addSuccessor").parameters().getFirst().analysis()
                .set(PropertyImpl.INDEPENDENT_PARAMETER, ValueImpl.IndependentImpl.DEPENDENT);
        method(node, "addSuccessor").parameters().getFirst().analysis()
                .set(PropertyImpl.UNMODIFIED_PARAMETER, ValueImpl.BoolImpl.FALSE);
        kept(method(node, "connect").parameters().getFirst(), ValueImpl.IndependentImpl.DEPENDENT);
        edge.constructors().getFirst().parameters().forEach(p -> kept(p, ValueImpl.IndependentImpl.DEPENDENT));
        dependentResult(node, "getSuccs");
        dependentResult(edge, "getSource");
        dependentResult(edge, "getDestination");
        if (wrongVerdict) {
            // as the engine could get it wrong: link's 'a' unmodified, while a.connect(b) modifies it
            borrowed(method(user, "link").parameters().get(0));
        } else {
            exclusive(method(user, "link").parameters().get(0));
        }
        exclusive(method(user, "link").parameters().get(1));
        borrowed(method(user, "reach").parameters().getFirst());
        return types;
    }

    @DisplayName("a graph whose nodes and edges keep each other: Shared handles, cloned where kept, == as identity")
    @Test
    public void graph() throws Exception {
        List<TypeInfo> types = graphTypes();
        RustTranslator.Result result = translate(types);
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.b");
        // held as handles, no lifetimes: the edge keeps both nodes, the nodes keep the edge
        contains(rust, "pub struct GraphEdge {\n    source: crate::jrt::Shared<GraphNode>,");
        contains(rust, "succs: Vec<crate::jrt::Shared<GraphEdge>>,");
        // 'this' kept by the new edge: its own handle; the kept edge shared, as it is read again
        contains(rust, "let e = crate::jrt::Shared::new(GraphEdge::new(crate::jrt::Shared::of(self), to));");
        contains(rust, "self.add_successor(e.clone());");
        // the argument's clone first, as the receiver chain holds e mutably
        contains(rust, "{ let __e = e.clone(); e.get_destination_mut().preds.push(__e) }");
        // Java's == and an identity set
        contains(rust, "crate::jrt::Shared::is(e.get_source(), a)");
        contains(rust, "let mut seen: HashSet<crate::jrt::Shared<GraphNode>> = HashSet::new();");
        assertEquals(List.of(), rustcErrors(), rust);
    }

    @DisplayName("the oracle stays: a handle the verdicts call unmodified cannot be written through (E0596)")
    @Test
    public void wrongVerdict() throws Exception {
        List<TypeInfo> types = graphTypes(true);
        translate(types);
        String rust = module("a.b");
        contains(rust, "pub fn link(&self, a: &crate::jrt::Shared<GraphNode>,");
        List<String> errors = rustcErrors();
        assertTrue(errors.stream().anyMatch(e -> e.contains("E0596")), () -> String.join("\n", errors) + "\n" + rust);
    }

    @Language("java")
    private static final String STATS = """
            package a.b;
            import java.util.ArrayList;
            import java.util.List;
            import java.util.Set;
            public class Stats {
                public static class Stat {
                    private Stat first;
                    private final List<Stat> stats = new ArrayList<>();
                    private int type;
                    public void setFirst(Stat s) { first = s; }
                    public Stat getFirst() { return first; }
                    public void add(Stat s) { stats.add(s); }
                    public int getType() { return type; }
                }
                // fernflower's findIfHead: a nullable borrowed handle walking the chain
                public static int headType(Stat head) {
                    while (head != null && head.getType() != 2) {
                        head = head.getFirst();
                    }
                    return head == null ? -1 : head.getType();
                }
                // getDefStatement's setStats.add(stat), iterateExprents' exprents.set(i, res)
                public static void collect(Stat stat, Set<Stat> set, List<Stat> list) {
                    if (stat != null) {
                        set.add(stat);
                        list.set(0, stat);
                    }
                }
                // a list of handles searched for a nullable one: identity
                public static boolean has(List<Stat> list, Stat s) { return list.contains(s); }
            }
            """;

    @DisplayName("nullable handles: a borrowed one walking the chain, one stored where the holder is not nullable, one searched")
    @Test
    public void nullableHandles() throws Exception {
        List<TypeInfo> types = parse(STATS);
        TypeInfo stats = types.getFirst();
        TypeInfo stat = stats.findSubType("Stat");
        modifying(stat, "setFirst", "add");
        nonModifying(stat, "getFirst", "getType");
        nonModifying(stats, "headType", "has");
        modifying(stats, "collect");
        kept(method(stat, "setFirst").parameters().getFirst(), ValueImpl.IndependentImpl.DEPENDENT);
        kept(method(stat, "add").parameters().getFirst(), ValueImpl.IndependentImpl.DEPENDENT);
        dependentResult(stat, "getFirst");
        borrowed(method(stats, "headType").parameters().getFirst());
        borrowed(method(stats, "collect").parameters().get(0));
        exclusive(method(stats, "collect").parameters().get(1));
        exclusive(method(stats, "collect").parameters().get(2));
        method(stats, "has").parameters().forEach(CommonJavaToRust::borrowed);
        RustTranslator.Result result = translate(types, nullable(java.util.Set.of("first", "getFirst()", "head", "stat", "s")));
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.b");
        contains(rust, "head = head.as_ref().unwrap().get_first();");
        contains(rust, "Some(__e) == s");
        assertEquals(List.of(), rustcErrors(), rust);
    }

    @Language("java")
    private static final String DOM = """
            package a.b;
            import java.util.ArrayList;
            import java.util.List;
            public class Dom {
                public static class Edge {
                    private Stat destination;
                    public Edge(Stat destination) { this.destination = destination; }
                    public Stat getDestination() { return destination; }
                    public void retarget(Stat d) { destination = d; }
                }
                // fernflower's Statement and IfStatement: a closed hierarchy
                public static class Stat {
                    protected final List<Edge> succs = new ArrayList<>();
                    public void addSuccessor(Edge e) { succs.add(e); }
                    public void removeSuccessor(Edge e) { succs.remove(e); e.retarget(null); }
                }
                public static class IfStat extends Stat {
                    private Edge ifEdge;
                    public Edge getIfEdge() { return ifEdge; }
                    public void setIfEdge(Edge e) { ifEdge = e; }
                }
                // DomHelper: the if-edge, reached through its getter, is modified by removeSuccessor
                public static void unlink(Stat first, IfStat stat) {
                    first.removeSuccessor(stat.getIfEdge());
                }
            }
            """;

    @DisplayName("an argument the callee modifies, from a hierarchy member's getter: the getter's exclusive twin")
    @Test
    public void hierarchyGetterTwin() throws Exception {
        List<TypeInfo> types = parse(DOM);
        TypeInfo dom = types.getFirst();
        TypeInfo edge = dom.findSubType("Edge");
        TypeInfo stat = dom.findSubType("Stat");
        TypeInfo ifStat = dom.findSubType("IfStat");
        modifying(edge, "retarget");
        nonModifying(edge, "getDestination");
        modifying(stat, "addSuccessor", "removeSuccessor");
        modifying(ifStat, "setIfEdge");
        nonModifying(ifStat, "getIfEdge");
        modifying(dom, "unlink");
        edge.constructors().getFirst().parameters().forEach(p -> kept(p, ValueImpl.IndependentImpl.DEPENDENT));
        kept(method(stat, "addSuccessor").parameters().getFirst(), ValueImpl.IndependentImpl.DEPENDENT);
        kept(method(ifStat, "setIfEdge").parameters().getFirst(), ValueImpl.IndependentImpl.DEPENDENT);
        kept(method(edge, "retarget").parameters().getFirst(), ValueImpl.IndependentImpl.DEPENDENT);
        exclusive(method(stat, "removeSuccessor").parameters().getFirst());
        dependentResult(ifStat, "getIfEdge");
        dependentResult(edge, "getDestination");
        exclusive(method(dom, "unlink").parameters().get(0));
        exclusive(method(dom, "unlink").parameters().get(1));
        RustTranslator.Result result = translate(types, nullable(java.util.Set.of("ifEdge", "getIfEdge()", "destination", "d")));
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.b");
        contains(rust, "get_if_edge_mut()");
        assertEquals(List.of(), rustcErrors(), rust);
    }

    @Language("java")
    private static final String POINT = """
            package a.b;
            import java.util.ArrayList;
            import java.util.List;
            public class Point {
                public static class Stack {
                    private final List<Integer> items = new ArrayList<>();
                    public void push(int i) { items.add(i); }
                    public int top() { return items.get(items.size() - 1); }
                    public void insert(int at, int v) { items.add(at, v); }
                }
                // fernflower's DataPoint
                public static class Data {
                    private Stack stack = new Stack();
                    private final List<Stack> stacks = new ArrayList<>();
                    public Stack getStack() { return stack; }
                    public List<Stack> getStacks() { return stacks; }
                    public void setStack(Stack s) { stack = s; }
                }
                // InstructionImpact.stepTypes: the stack, read through the getter, is modified through a local
                public static void step(Data data) {
                    Stack stack = data.getStack();
                    stack.push(1);
                    stack.push(2);
                }
                // fernflower's 'for (Statement st : stat.getStats())', modifying each
                public static void pushAll(Data data) {
                    for (Stack s : data.getStacks()) s.push(3);
                }
                // fernflower's stat.getFirst().removeSuccessor(e), its holder borrowed
                public static void pushThrough(Data data) {
                    data.getStack().push(5);
                }
                // InstructionImpact: 'stack.insertByOffset(depth, stack.getByOffset(-1).copy())'
                public static void dup(Data data) {
                    Stack s = data.getStack();
                    s.insert(0, s.top());
                }
                // fernflower's isAssertionField(fexpr, ...): a borrowed handle passed where the callee modifies
                public static void grow(Stack s) { s.push(4); }
                public static void growBorrowed(Stack s) { grow(s); }
            }
            """;

    @DisplayName("a shared object modified through a local or a loop variable: a handle of its own")
    @Test
    public void localHandle() throws Exception {
        List<TypeInfo> types = parse(POINT);
        TypeInfo point = types.getFirst();
        TypeInfo stack = point.findSubType("Stack");
        TypeInfo data = point.findSubType("Data");
        modifying(stack, "push", "insert");
        nonModifying(stack, "top");
        modifying(data, "setStack");
        nonModifying(data, "getStack", "getStacks");
        modifying(point, "step", "pushAll", "pushThrough", "dup", "grow", "growBorrowed");
        exclusive(method(point, "grow").parameters().getFirst());
        borrowed(method(point, "growBorrowed").parameters().getFirst());
        exclusive(method(point, "dup").parameters().getFirst());
        kept(method(data, "setStack").parameters().getFirst(), ValueImpl.IndependentImpl.DEPENDENT);
        dependentResult(data, "getStack");
        dependentResult(data, "getStacks");
        exclusive(method(point, "step").parameters().getFirst());
        exclusive(method(point, "pushAll").parameters().getFirst());
        borrowed(method(point, "pushThrough").parameters().getFirst());
        RustTranslator.Result result = translate(types, nullable(java.util.Set.of()));
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.b");
        contains(rust, "let mut stack = data.get_stack().clone();");
        contains(rust, "for mut s in data.get_stacks().iter().cloned().collect::<Vec<_>>() {");
        contains(rust, "data.get_stack().clone().push(5);");
        contains(rust, "{ let __a1 = s.top(); s.insert(0, __a1) }");
        contains(rust, "Self::grow(&mut s.clone());");
        assertEquals(List.of(), rustcErrors(), rust);
    }

    @Language("java")
    private static final String SEQS = """
            package a.b;
            import java.util.ArrayList;
            public class Seqs {
                // fernflower's VBStyleCollection: a source class that is a JDK collection
                public static class Coll<E> extends ArrayList<E> {
                    public E getAt(int i) { return get(i); }
                    public void addAt(E e) { add(e); }
                }
                public static class Instr {
                    private int op;
                    public void setOp(int op) { this.op = op; }
                }
                // InstructionSequence: instructions kept in the collection, shared between sequences
                public static class Seq {
                    private final Coll<Instr> instrs = new Coll<>();
                    public void add(Instr i) { instrs.addAt(i); }
                    public Instr get(int k) { return instrs.getAt(k); }
                }
                public static void copy(Seq from, Seq to) { to.add(from.get(0)); }
            }
            """;

    @DisplayName("objects kept in a source collection class are shared")
    @Test
    public void sourceCollection() throws Exception {
        List<TypeInfo> types = parse(SEQS);
        TypeInfo seqs = types.getFirst();
        TypeInfo coll = seqs.findSubType("Coll");
        TypeInfo instr = seqs.findSubType("Instr");
        TypeInfo seq = seqs.findSubType("Seq");
        modifying(coll, "addAt");
        nonModifying(coll, "getAt");
        kept(method(coll, "addAt").parameters().getFirst(), ValueImpl.IndependentImpl.DEPENDENT);
        dependentResult(coll, "getAt");
        modifying(instr, "setOp");
        modifying(seq, "add");
        nonModifying(seq, "get");
        kept(method(seq, "add").parameters().getFirst(), ValueImpl.IndependentImpl.DEPENDENT);
        dependentResult(seq, "get");
        modifying(seqs, "copy");
        borrowed(method(seqs, "copy").parameters().get(0));
        exclusive(method(seqs, "copy").parameters().get(1));
        RustTranslator.Result result = translate(types, nullable(java.util.Set.of()));
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.b");
        contains(rust, "instrs: SeqsColl<crate::jrt::Shared<SeqsInstr>>,");
        List<String> errors = rustcErrors();
        assertTrue(errors.stream().noneMatch(e -> e.contains("found `&")), () -> String.join("\n", errors) + "\n" + rust);
    }

    @Language("java")
    private static final String LINKED_TREE = """
            package a.b;
            import java.util.ArrayList;
            import java.util.Collections;
            import java.util.HashMap;
            import java.util.List;
            import java.util.Map;
            public class Tree {
                public static class Node implements Comparable<Node> {
                    public final String name;
                    public final List<Node> nested = new ArrayList<>();
                    public Node parent;
                    public Node(String name) { this.name = name; }
                    public int compareTo(Node o) { return name.compareTo(o.name); }
                    public String rootName() {
                        Node node = this;
                        while (node.parent != null) node = node.parent;
                        return node.name;
                    }
                }
                private final Map<String, Node> roots = new HashMap<>();
                public void add(String name) { roots.put(name, new Node(name)); }
                public void attach(String parentName, String childName) {
                    Node parentNode = roots.get(parentName);
                    Node childNode = roots.get(childName);
                    parentNode.nested.add(childNode);
                    childNode.parent = parentNode;
                    Collections.sort(parentNode.nested);
                }
            }
            """;

    /**
     * CodeLaser/maddi#202 (fernflower's ClassesProcessor.ClassNode), option C: a class holding its own kind both in a
     * collection and in a plain field is a graph with back-links. Its objects are wired to each other between locals,
     * where no parameter verdict sees the sharing; no single owner can hold it, so it is Shared by its shape.
     */
    @DisplayName("a class with children and a back-link to its own kind is Shared by its shape, without a kept verdict")
    @Test
    public void linkedTree() throws Exception {
        List<TypeInfo> types = parse(LINKED_TREE);
        TypeInfo tree = types.getFirst();
        TypeInfo node = tree.findSubType("Node");
        modifying(tree, "add", "attach");
        nonModifying(node, "compareTo", "rootName");
        borrowed(method(node, "compareTo").parameters().getFirst());
        for (String m : List.of("add", "attach")) {
            method(tree, m).parameters().forEach(CommonJavaToRust::borrowed);
        }
        // as in fernflower: the back-link and a map lookup may be null
        translate(types, nullable(Set.of("parent", "get()")));
        String rust = module("a.b");
        contains(rust, "pub nested: Vec<crate::jrt::Shared<TreeNode>>,");
        contains(rust, "pub parent: Option<crate::jrt::Shared<TreeNode>>,");
        // Comparable: sorted as the handle (ClassNode in its parent's 'nested')
        contains(rust, "impl Ord for crate::jrt::Shared<TreeNode> {");
        // 'Node node = this;' walks on to other nodes: the handle of self (ClassNode.getWrapper)
        contains(rust, "crate::jrt::Shared::of(self)");
        assertEquals(List.of(), rustcErrors(), rust);
    }

    @Language("java")
    private static final String ENGINES = """
            package a.b;
            public class Engines {
                public interface IData {
                    String name();
                    int bump();
                }
                public static class Unit {
                    private final IData data;
                    public Unit(IData data) { this.data = data; }
                    public String describe() { return data.name(); }
                }
                public static class Context {
                    private final IData data;
                    private final Unit unit;
                    public Context(IData data) {
                        this.data = data;
                        this.unit = new Unit(data);
                    }
                    public String run() { data.bump(); return unit.describe(); }
                }
                // fernflower's Fernflower: 'new StructContext(saver, this, ...)', itself the decompiled data
                public static class Engine implements IData {
                    private final Context context;
                    private int count;
                    public Engine(int start) {
                        this.count = start;
                        this.context = new Context(this);
                    }
                    public Engine() { this(0); }
                    public String name() { return "engine" + count; }
                    public int bump() { return ++count; }
                    public String run() { return context.run(); }
                }
                public static class User {
                    public String go() { return new Engine(5).run(); }
                }
            }
            """;

    @DisplayName("a constructor handing out 'this' to an object it holds: built with new_cyclic, a weak back-link")
    @Test
    public void selfReferentialConstruction() throws Exception {
        List<TypeInfo> types = parse(ENGINES);
        TypeInfo engines = types.getFirst();
        TypeInfo unit = engines.findSubType("Unit");
        TypeInfo context = engines.findSubType("Context");
        TypeInfo engine = engines.findSubType("Engine");
        nonModifying(unit, "describe");
        modifying(context, "run");
        modifying(engine, "bump", "run");
        nonModifying(engine, "name");
        nonModifying(engines.findSubType("User"), "go");
        modifying(engines.findSubType("IData"), "bump");
        nonModifying(engines.findSubType("IData"), "name");
        kept(unit.constructors().getFirst().parameters().getFirst(), ValueImpl.IndependentImpl.DEPENDENT);
        kept(context.constructors().getFirst().parameters().getFirst(), ValueImpl.IndependentImpl.DEPENDENT);
        RustTranslator.Result result = translate(types);
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.b");
        // was 'data: &'a mut dyn EnginesIData' and 'Context::new(&mut this)' in the half-built Engine: E0499, E0277
        contains(rust, "data: crate::jrt::WeakShared<dyn EnginesIData>,");
        contains(rust, "pub fn new(start: i32, __this: &crate::jrt::WeakShared<Self>) -> Self {");
        contains(rust, "context: EnginesContext::new(crate::jrt::WeakShared(__this.0.clone())),");
        // this(0) passes the handle on; a caller builds the object in its handle
        contains(rust, "Self::new(0, __this)");
        contains(rust, "crate::jrt::Shared::new_cyclic(|__w| EnginesEngine::new(5, __w))");
        // the back-link passed on is a clone of the weak handle
        contains(rust, "EnginesUnit::new(data.clone())");
        assertFalse(rust.contains("Default::default()"), rust);
        assertEquals(List.of(), rustcErrors(), rust);
    }

    @DisplayName("a set of arrays of shared objects, read in a loop: iter(), a set has no iter_mut")
    @Test
    public void setOfArraysReadInALoop() throws Exception {
        List<TypeInfo> types = parse("""
                package a.b;
                import java.util.*;
                public class Finally {
                    public static class Block {
                        private final List<Block> predecessors = new ArrayList<>();
                        public int count() { return predecessors.size(); }
                        public void addPredecessor(Block b) { predecessors.add(b); }
                    }
                    // fernflower's FinallyProcessor.getUniqueNext: a loop reading, a loop modifying the blocks
                    static Block uniqueNext(Set<Block[]> setNext) {
                        Block next = null;
                        for (Block[] arr : setNext) {
                            if (arr[1].count() == 1) next = arr[1];
                        }
                        for (Block[] arr : setNext) {
                            if (arr[1] != next) arr[0].addPredecessor(next);
                        }
                        return next;
                    }
                }
                """);
        TypeInfo block = types.getFirst().findSubType("Block");
        modifying(block, "addPredecessor");
        nonModifying(block, "count");
        kept(block.findUniqueMethod("addPredecessor", 1).parameters().getFirst(), ValueImpl.IndependentImpl.DEPENDENT);
        RustTranslator.Result result = translate(types, nullable(Set.of("next", "uniqueNext()")));
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.b");
        // was 'set_next.iter_mut()' twice: E0599, a set has no iter_mut
        contains(rust, "for arr in set_next.iter() {");
        // the element modified through a handle of its own: 'arr' is a shared borrow of the set's element
        contains(rust, "arr[0].clone().add_predecessor(next.clone().unwrap());");
        assertFalse(rust.contains("iter_mut"), rust);
        assertEquals(List.of(), rustcErrors(), rust);
    }

    @Language("java")
    private static final String DECOMPILERS = """
            package a.b;
            public class Decompilers {
                public interface IData {
                    String name();
                }
                // fernflower's StructContext: holds the back-link Fernflower hands it, and is kept by ClassesProcessor
                public static class Context {
                    private final IData data;
                    private int loaded;
                    public Context(IData data) { this.data = data; }
                    public String load() { loaded++; return data.name() + loaded; }
                }
                public static class Processor {
                    private final Context context;
                    public Processor(Context context) { this.context = context; }
                    public String process() { return context.load(); }
                }
                public static class Decompiler implements IData {
                    private final Context context;
                    private final Processor processor;
                    public Decompiler() {
                        this.context = new Context(this);
                        this.processor = new Processor(context);
                    }
                    public String name() { return "decompiler"; }
                    public String run() { return processor.process() + context.load(); }
                }
            }
            """;

    @DisplayName("a class holding a back-link, kept by two holders: shared, not a borrowing view")
    @Test
    public void backLinkHolderKeptTwice() throws Exception {
        List<TypeInfo> types = parse(DECOMPILERS);
        TypeInfo decompilers = types.getFirst();
        TypeInfo context = decompilers.findSubType("Context");
        TypeInfo processor = decompilers.findSubType("Processor");
        TypeInfo decompiler = decompilers.findSubType("Decompiler");
        modifying(context, "load");
        modifying(processor, "process");
        modifying(decompiler, "run");
        nonModifying(decompiler, "name");
        nonModifying(decompilers.findSubType("IData"), "name");
        kept(context.constructors().getFirst().parameters().getFirst(), ValueImpl.IndependentImpl.DEPENDENT);
        kept(processor.constructors().getFirst().parameters().getFirst(), ValueImpl.IndependentImpl.DEPENDENT);
        RustTranslator.Result result = translate(types);
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.b");
        contains(rust, "data: crate::jrt::WeakShared<dyn DecompilersIData>,");
        // was 'context: &'a mut DecompilersContext<'a>' in the Processor, built from the Decompiler's own field: a
        // struct borrowing its sibling, and 'Default::default()' for the processor meanwhile (E0277)
        contains(rust, "context: crate::jrt::Shared<DecompilersContext>,");
        assertFalse(rust.contains("Default::default()"), rust);
        assertEquals(List.of(), rustcErrors(), rust);
    }

    @Language("java")
    private static final String CONSOLES = """
            package a.b;
            public class Consoles {
                public interface Provider {
                    String bytes(String path);
                }
                public interface Saver {
                    void save(String content);
                }
                public static class Engine {
                    private final Provider provider;
                    private final Saver saver;
                    public Engine(Provider provider, Saver saver) {
                        this.provider = provider;
                        this.saver = saver;
                    }
                    public void run(String path) { saver.save(provider.bytes(path)); }
                }
                // fernflower's ConsoleDecompiler: 'new Fernflower(this, this, ...)'
                public static class Console implements Provider, Saver {
                    private final Engine engine;
                    private String saved = "";
                    public Console() { this.engine = new Engine(this, this); }
                    public String bytes(String path) { return "console:" + path; }
                    public void save(String content) { saved = content; }
                    public void run(String path) { engine.run(path); }
                    public String getSaved() { return saved; }
                }
            }
            """;

    @Language("java")
    private static final String TEST_CONSOLES = """
            package a.c;
            import a.b.Consoles;
            public class TestConsoles {
                // DecompilerTestFixture.TestConsoleDecompiler, another package: composition, overriding the provider
                public static class TestConsole extends Consoles.Console {
                    public TestConsole() { super(); }
                    @Override
                    public String bytes(String path) { return "test:" + path; }
                }
                public static class User {
                    public String go() {
                        TestConsole c = new TestConsole();
                        c.run("x");
                        return c.getSaved();
                    }
                }
            }
            """;

    @DisplayName("a subclass in another package of a class handing out 'this': one hierarchy, its override dispatched")
    @Test
    public void selfReferentialConstructionInherited() throws Exception {
        List<TypeInfo> types = consoles(CONSOLES, TEST_CONSOLES);
        String rust = module("a.b");
        String sub = module("a.c");
        // a.c's TestConsole is a member of a.b's hierarchy (was composed: E0308 where Shared<Console> is expected)
        contains(rust, "TestConsolesTestConsole(TestConsolesTestConsoleData),");
        contains(rust, "pub fn new_consoles_console(__this: &crate::jrt::WeakShared<Self>) -> Self {");
        contains(rust, "engine: ConsolesEngine::new(crate::jrt::WeakShared(__this.0.clone()), crate::jrt::WeakShared(__this.0.clone())),");
        contains(rust, "let mut this = Self::new_consoles_console(__this);");
        // the engine's back-link reaches the subclass's override through the kind
        contains(rust, "ConsolesConsoleKind::TestConsolesTestConsole(..) => self.bytes_test_consoles_test_console(path),");
        contains(sub, "use crate::a_b::ConsolesConsole;");
        contains(sub, "crate::jrt::Shared::new_cyclic(|__w| ConsolesConsole::new_test_consoles_test_console(__w))");
        assertEquals(List.of(), rustcErrors(), rust + "\n" + sub);
    }

    @DisplayName("a composed subclass of a class handing out 'this': its own handle passed to super, forwarding impls")
    @Test
    public void selfReferentialConstructionComposed() throws Exception {
        // a generic superclass is no closed hierarchy's root: the subclass composes it
        consoles(CONSOLES.replace("class Console implements", "class Console<T> implements"),
                TEST_CONSOLES.replace("extends Consoles.Console {", "extends Consoles.Console<String> {"));
        String rust = module("a.b");
        String sub = module("a.c");
        // the superclass's constructor takes any object's handle that is both back-links
        contains(rust, "pub fn new<__S: ConsolesProvider + ConsolesSaver + 'static>(__this: &crate::jrt::WeakShared<__S>) -> Self {");
        // the subclass passes its own on, and is both: its override, the superclass's save
        contains(sub, "base: ConsolesConsole::new(__this),");
        contains(sub, "impl ConsolesProvider for TestConsolesTestConsole {");
        contains(sub, "ConsolesSaver::save(&mut self.base, content)");
        contains(sub, "crate::jrt::Shared::new_cyclic(|__w| TestConsolesTestConsole::new(__w))");
        assertEquals(List.of(), rustcErrors(), rust + "\n" + sub);
    }

    private List<TypeInfo> consoles(String consolesJava, String testsJava) throws Exception {
        List<TypeInfo> types = parseAll(consolesJava, testsJava);
        TypeInfo consoles = types.stream().filter(t -> t.simpleName().equals("Consoles")).findFirst().orElseThrow();
        TypeInfo tests = types.stream().filter(t -> t.simpleName().equals("TestConsoles")).findFirst().orElseThrow();
        TypeInfo engine = consoles.findSubType("Engine");
        TypeInfo console = consoles.findSubType("Console");
        TypeInfo testConsole = tests.findSubType("TestConsole");
        nonModifying(consoles.findSubType("Provider"), "bytes");
        modifying(consoles.findSubType("Saver"), "save");
        modifying(engine, "run");
        nonModifying(console, "bytes", "getSaved");
        modifying(console, "save", "run");
        nonModifying(testConsole, "bytes");
        nonModifying(tests.findSubType("User"), "go");
        // independent, as fernflower's 'provider' is (no state the analysis sees): stored all the same
        engine.constructors().getFirst().parameters().forEach(p -> kept(p, ValueImpl.IndependentImpl.INDEPENDENT));
        RustTranslator.Result result = translate(types);
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        return types;
    }

    /**
     * #198: fernflower's BasicBlock.clone(int) and InstructionSequence.clone() on a Shared receiver printed as
     * {@code x.clone(..)}: Rust's Clone::clone of the handle, the same object, where Java makes a copy. A source
     * clone has a name of its own.
     */
    @Test
    public void sourceCloneIsNotTheHandlesClone() throws Exception {
        List<TypeInfo> types = parse("""
                package a.c;
                import java.util.ArrayList;
                import java.util.List;
                public class Block {
                    private int id;
                    private final List<Block> succs = new ArrayList<>();
                    private final List<Block> preds = new ArrayList<>();
                    public Block(int id) { this.id = id; }
                    public void link(Block next) {
                        succs.add(next);
                        next.preds.add(this);
                    }
                    public Block clone(int newId) {
                        Block copy = new Block(newId);
                        copy.succs.addAll(succs);
                        return copy;
                    }
                    public Block clone() { return clone(id); }
                    public int id() { return id; }
                    public static int copied(Block b) {
                        Block c = b.clone(7);
                        b.link(c);
                        return c.id() + b.clone().id();
                    }
                }
                """);
        RustTranslator.Result result = translate(types);
        assertTrue(result.crashes().isEmpty(), () -> String.join("\n", result.crashes()));
        String rust = module("a.c");
        contains(rust, "pub fn java_clone(&mut self, new_id: i32) -> Block {");
        contains(rust, "pub fn java_clone_2(&mut self) -> Block {");
        contains(rust, "let mut c = b.java_clone(7);");
        contains(rust, "b.java_clone_2().id()");
        assertFalse(rust.contains(".clone(7)"), rust);
    }
}
