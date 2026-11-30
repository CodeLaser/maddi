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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.codelaser.maddi.cst.api.expression.ConstructorCall;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.Lambda;
import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.api.expression.MethodReference;
import io.codelaser.maddi.cst.api.expression.NullConstant;
import io.codelaser.maddi.cst.api.expression.StringConstant;
import io.codelaser.maddi.cst.api.expression.TypeExpression;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.FieldReference;
import io.codelaser.maddi.cst.print.rust.RustBodyPrinter.Held;
import io.codelaser.maddi.cst.print.rust.RustBodyPrinter.Printed;
import io.codelaser.maddi.cst.print.translate.CstQueries;

/**
 * The JDK's methods as {@code std}'s, for the types {@link RustTypes} maps: {@code String}, the collections,
 * {@code Optional}, and a few of {@code System}, {@code Math}, {@code Objects}, {@code Integer}. An index is an
 * {@code i32} in Java and a {@code usize} in Rust; a size goes back to {@code i32}, so that the arithmetic around it
 * stays Java's. {@code null} means "not in the mapping": the caller reports it.
 */
final class RustJdk {

    /**
     * The methods that modify their receiver, by simple name, for the collections, {@code StringBuilder} and an
     * iterator (a peekable one advances on {@code hasNext}'s {@code peek}).
     */
    private static final Set<String> MODIFYING = Set.of("add", "addAll", "put", "putAll", "remove", "removeAll",
            "clear", "set", "push", "pop", "poll", "offer", "addFirst", "addLast", "removeFirst", "removeLast",
            "append", "insert", "sort", "retainAll", "merge", "compute", "computeIfAbsent", "computeIfPresent",
            "putIfAbsent", "replaceAll", "removeIf", "next", "hasNext");

    private RustJdk() {
    }

    static boolean modifies(MethodCall mc) {
        return modifies(mc.methodInfo());
    }

    static boolean modifies(MethodInfo m) {
        return MODIFYING.contains(m.name());
    }

    /** A JDK call that modifies its first argument: {@code Collections.sort(list)}, {@code Arrays.fill(a, v)}, {@code in.read(b, off, len)}. */
    static boolean modifiesFirstArgument(MethodCall mc) {
        MethodInfo m = mc.methodInfo();
        if (!m.isStatic()) {
            // a stream filling the buffer it is given (stream below)
            String fqn = m.typeInfo().fullyQualifiedName();
            return ("java.io.DataInputStream".equals(fqn) || "java.io.InputStream".equals(fqn))
                   && ("read".equals(m.name()) || "readFully".equals(m.name())) && !m.parameters().isEmpty()
                   && m.parameters().getFirst().parameterizedType().arrays() > 0;
        }
        return switch (m.typeInfo().fullyQualifiedName()) {
            case "java.util.Collections" -> Set.of("sort", "reverse", "shuffle", "swap", "fill", "addAll", "rotate")
                    .contains(m.name());
            case "java.util.Arrays" -> Set.of("sort", "fill", "parallelSort", "setAll").contains(m.name());
            default -> false;
        };
    }

    /**
     * A call on jrt.rs's in-memory stream ({@code java.io.DataInputStream}, {@code InputStream}): every read advances
     * it, so the receiver is reached exclusively (a nullable one unwrapped, Java's NPE as a panic); the buffer that
     * {@code read(b, off, len)} and {@code readFully(b)} fill is passed {@code &mut}.
     */
    private static Printed stream(MethodCall mc, RustBodyPrinter printer) {
        String o = printer.receiver(mc.object(), true);
        List<Expression> args = mc.parameterExpressions();
        String name = mc.methodInfo().name();
        boolean buffer = !args.isEmpty() && args.getFirst().parameterizedType().arrays() > 0
                         && ("read".equals(name) || "readFully".equals(name));
        if (buffer && args.size() == 1 && "read".equals(name)) {
            // read(b): read(b, 0, b.length)
            String b = printer.receiver(args.getFirst(), true);
            return value(o + ".read(&mut " + b + ", 0, " + b + ".len() as i32)");
        }
        String rest = printer.arguments(buffer ? args.subList(1, args.size()) : args, null);
        String first = buffer ? "&mut " + printer.receiver(args.getFirst(), true) : "";
        String all = first.isEmpty() ? rest : rest.isEmpty() ? first : first + ", " + rest;
        return value(o + "." + RustNames.snake(name) + "(" + all + ")");
    }

    /*
     jrt.rs's file system (CodeLaser/maddi#203): File and Path on std::path, Files on std::fs. Its functions take any form
     of a path or a string (the JPath trait: owned, borrowed, nullable), so an argument is passed as a reference; what
     only tunes Java's call (a Charset, a LinkOption, a FileAttribute, a CopyOption) is left out.
     */
    private static final Set<String> FILE_OPTIONS = Set.of("java.nio.charset.Charset", "java.nio.file.LinkOption",
            "java.nio.file.attribute.FileAttribute", "java.nio.file.CopyOption", "java.nio.file.StandardCopyOption",
            "java.nio.file.OpenOption", "java.nio.file.StandardOpenOption", "java.nio.file.FileVisitOption");

    private static boolean fileOption(Expression e) {
        TypeInfo t = e.parameterizedType().typeInfo();
        return t != null && FILE_OPTIONS.contains(t.fullyQualifiedName());
    }

    private static String pathArgument(Expression e, RustBodyPrinter printer) {
        return printer.reference(e);
    }

    private static String pathArguments(List<Expression> args, RustBodyPrinter printer) {
        return args.stream().filter(a -> !fileOption(a)).map(a -> pathArgument(a, printer))
                .collect(java.util.stream.Collectors.joining(", "));
    }

    private static Printed fileCall(MethodCall mc, RustBodyPrinter printer) {
        String name = mc.methodInfo().name();
        List<Expression> args = mc.parameterExpressions();
        if ("equals".equals(name) || "hashCode".equals(name) || "compareTo".equals(name)) return null;
        String o = printer.receiver(mc.object(), false);
        if ("toString".equals(name) && args.isEmpty()) return value(o + ".to_string()");
        return value(o + "." + RustNames.snake(name) + "(" + pathArguments(args, printer) + ")");
    }

    private static Printed filesStatic(String fqn, String name, List<Expression> args, RustBodyPrinter printer) {
        List<Expression> real = args.stream().filter(a -> !fileOption(a)).toList();
        if ("java.nio.file.Paths".equals(fqn) || "java.nio.file.Path".equals(fqn)) {
            if (!"get".equals(name) && !"of".equals(name) || real.isEmpty()) return null;
            String first = pathArgument(real.getFirst(), printer);
            if (real.size() == 1) return value("crate::jrt::Path::of(" + first + ")");
            String more = real.subList(1, real.size()).stream().map(a -> printer.text(a) + ".to_string()")
                    .collect(java.util.stream.Collectors.joining(", "));
            return value("crate::jrt::Path::of_all(" + first + ", &[" + more + "])");
        }
        switch (name) {
            case "walkFileTree" -> {
                // the delete-everything visitor (a test fixture's cleanup): Files.delete in each of its methods
                if (real.size() == 2 && deletingVisitor(real.get(1))) {
                    return value("crate::jrt::Files::delete_recursively(" + pathArgument(real.getFirst(), printer) + ")");
                }
                return null;
            }
            case "createTempDirectory" -> {
                // (prefix, attrs...); the (dir, prefix, attrs...) form is not in jrt.rs
                return real.size() == 1 ? value("crate::jrt::Files::create_temp_directory("
                                                 + pathArgument(real.getFirst(), printer) + ")") : null;
            }
            case "writeString" -> {
                if (real.size() != 2) return null;
                return value("crate::jrt::Files::write_string(" + pathArgument(real.get(0), printer) + ", &("
                             + printer.text(real.get(1)) + ")[..])");
            }
            case "copy" -> {
                // two paths; a stream source is not in jrt.rs
                boolean paths = real.size() == 2 && real.stream().allMatch(a -> a.parameterizedType().typeInfo() != null
                        && "java.nio.file.Path".equals(a.parameterizedType().typeInfo().fullyQualifiedName()));
                return paths ? value("crate::jrt::Files::copy(" + pathArguments(real, printer) + ")") : null;
            }
            default -> {
                return value("crate::jrt::Files::" + RustNames.snake(name) + "(" + pathArguments(real, printer) + ")");
            }
        }
    }

    // an anonymous FileVisitor whose every call is Files.delete / deleteIfExists (and super's), and which handles no
    // failure itself: what remove_dir_all does
    private static boolean deletingVisitor(Expression e) {
        if (!(e instanceof ConstructorCall cc) || cc.anonymousClass() == null) return false;
        boolean[] deletes = {false};
        boolean[] other = {false};
        for (MethodInfo m : cc.anonymousClass().methods()) {
            if ("visitFileFailed".equals(m.name())) return false;
            if (m.methodBody() == null) continue;
            m.methodBody().visit(x -> {
                if (x instanceof MethodCall call) {
                    String owner = call.methodInfo().typeInfo().fullyQualifiedName();
                    if ("java.nio.file.Files".equals(owner)
                        && ("delete".equals(call.methodInfo().name()) || "deleteIfExists".equals(call.methodInfo().name()))) {
                        deletes[0] = true;
                    } else if (!call.methodInfo().typeInfo().fullyQualifiedName().startsWith("java.nio.file.")) {
                        other[0] = true;
                    }
                }
                return true;
            });
        }
        return deletes[0] && !other[0];
    }

    static final String BIT_SET = "crate::jrt::BitSet";

    /**
     * A call on jrt.rs's {@code BitSet}. Rust has no overloading: {@code set(from, to)} is {@code set_range}, {@code
     * set(i, v)} is {@code set_to}. {@code or(other)} reads the other set, a borrow; a nullable one is unwrapped.
     */
    private static Printed bitSet(MethodCall mc, RustBodyPrinter printer) {
        List<Expression> args = mc.parameterExpressions();
        String name = mc.methodInfo().name();
        boolean modifying = Set.of("set", "clear", "or", "and", "andNot", "xor", "flip").contains(name);
        String o = printer.receiver(mc.object(), modifying);
        return switch (name + "/" + args.size()) {
            case "set/2" -> value(o + (args.get(1).parameterizedType().isBoolean() ? ".set_to(" : ".set_range(")
                                  + printer.arguments(args, null) + ")");
            case "clear/2" -> value(o + ".clear_range(" + printer.arguments(args, null) + ")");
            case "clear/0" -> value(o + ".clear_all()");
            case "or/1", "and/1", "andNot/1", "xor/1", "intersects/1" -> value(o + "." + RustNames.snake(name) + "(&"
                    + printer.receiver(args.getFirst(), false) + ")");
            case "set/1", "get/1", "clear/1", "flip/1", "nextSetBit/1", "nextClearBit/1", "length/0", "size/0",
                 "cardinality/0", "isEmpty/0" ->
                    value(o + "." + RustNames.snake(name) + "(" + printer.arguments(args, null) + ")");
            default -> null;
        };
    }

    static Printed call(MethodCall mc, RustBodyPrinter printer) {
        MethodInfo m = mc.methodInfo();
        TypeInfo owner = m.typeInfo();
        String fqn = owner.fullyQualifiedName();
        List<Expression> args = mc.parameterExpressions();
        String name = m.name();
        if (m.isStatic()) return staticCall(fqn, name, args, printer, mc);
        if (mc.object() == null) return null;
        if ("java.io.PrintStream".equals(fqn) && ("println".equals(name) || "print".equals(name))
            && mc.object() instanceof VariableExpression ve && ve.variable() instanceof FieldReference fr
            && "java.lang.System".equals(fr.fieldInfo().owner().fullyQualifiedName())) {
            return printStream("err".equals(fr.fieldInfo().name()), mc, printer);
        }
        // what the caller does with this call's result modifies it ('m.get(k).touch()'): the receiver is reached
        // exclusively, the arguments are only read
        boolean mutating = printer.mutatingPlace(false);
        // a nullable receiver is unwrapped, Java's NPE as a panic; an Optional is Rust's Option itself
        if ("java.io.DataInputStream".equals(fqn) || "java.io.InputStream".equals(fqn)) {
            return stream(mc, printer);
        }
        if ("java.util.BitSet".equals(fqn)) return bitSet(mc, printer);
        if ("java.io.File".equals(fqn) || "java.nio.file.Path".equals(fqn)) return fileCall(mc, printer);
        if ("java.io.PrintStream".equals(fqn)) {
            // a held stream: print and println format their argument as Java's string conversion does
            String n = mc.methodInfo().name();
            String o = printer.receiver(mc.object(), false);
            List<Expression> a = mc.parameterExpressions();
            if (("println".equals(n) || "print".equals(n)) && a.size() == 1) {
                String[] d = printer.display(a.getFirst());
                return value(o + "." + n + "(&format!(\"" + d[0] + "\", " + d[1] + "))");
            }
            if ("println".equals(n) && a.isEmpty()) return value(o + ".println(\"\")");
            if ("flush".equals(n) && a.isEmpty()) return value(o + ".flush()");
            return null;
        }
        String o = "Option".equals(RustTypes.mapped(owner)) || fqn.startsWith("java.util.stream.")
                ? printer.text(mc.object()) : printer.receiver(mc.object(), modifies(mc) || mutating);
        if ("java.lang.Enum".equals(fqn)) {
            return switch (name + "/" + args.size()) {
                case "ordinal/0" -> value(o + ".ordinal()");
                case "name/0", "toString/0" -> RustBodyPrinter.printed(o + ".name()", Held.STR, false);
                default -> null;
            };
        }
        if (BOXED.containsKey(fqn) && mc.object() != null) return boxed(o, name, args, printer, BOXED.get(fqn));
        if ("java.util.Iterator".equals(fqn)) {
            return switch (name + "/" + args.size()) {
                // Java throws on an exhausted iterator, Rust panics; an element is a reference into the collection
                case "next/0" -> RustTypes.isCopy(mc.parameterizedType()) ? value("*" + o + ".next().unwrap()")
                        : RustBodyPrinter.printed(o + ".next().unwrap()", Held.SHARED, false);
                case "hasNext/0" -> value(o + ".peek().is_some()");
                default -> null;
            };
        }
        if ("iterator/0".equals(name + "/" + args.size())
            && Set.of("Vec", "HashSet", "BTreeSet", "VecDeque").contains(String.valueOf(RustTypes.mapped(owner)))) {
            // peekable: hasNext() looks at the next element without taking it
            return value(iter(o) + ".peekable()");
        }
        if (fqn.startsWith("java.util.stream.")) return stream(o, fqn, name, args, printer);
        if (RustTypes.isEntry(owner)) return entry(o, name, args, printer, mc);
        if ("java.math.BigDecimal".equals(fqn)) return bigDecimal(paren(o), name, args, printer, mc);
        if (fqn.startsWith("java.util.function.") || "java.lang.Runnable".equals(fqn)) {
            // a functional interface is a Box<dyn Fn…>: calling its method calls it. Its closure borrows what Java
            // passes by reference (RustTypes.function), so a value or a place is borrowed: f.apply(list.get(0))
            return value("(" + o + ")(" + String.join(", ", args.stream().map(a -> RustTypes.isCopy(a.parameterizedType())
                    ? printer.text(a) : RustBodyPrinter.adapt(printer.printed(a), Held.SHARED)).toList()) + ")");
        }
        if ("SystemTime".equals(RustTypes.mapped(owner))) {
            return switch (name + "/" + args.size()) {
                case "isBefore/1" -> value(o + " < " + printer.text(args.getFirst()));
                case "isAfter/1" -> value(o + " > " + printer.text(args.getFirst()));
                case "equals/1" -> value(o + " == " + printer.text(args.getFirst()));
                case "toString/0" -> value("format!(\"{:?}\", " + o + ")");
                default -> null;
            };
        }
        if ("java.lang.Boolean".equals(fqn) && "equals".equals(name)) {
            Expression a = args.getFirst();
            if (isObject(a.parameterizedType())) {
                // Boolean.TRUE.equals(map.get("active")): a Box<dyn Any> holding a bool
                Printed p = printer.printed(a);
                String any = p.nullable() ? p.text() + ".and_then(|v| v.downcast_ref::<bool>())"
                        : p.text() + ".downcast_ref::<bool>()";
                return value("(" + any + " == Some(&" + o + "))");
            }
            return value(o + " == " + printer.text(a));
        }
        String kind = RustTypes.mapped(owner);
        if ("stream/0".equals(name + "/" + args.size()) && kind != null && Set.of("Vec", "HashSet", "BTreeSet", "VecDeque")
                .contains(kind)) {
            // values the stream may hand on as copies: a primitive, a string, an @Immutable class
            List<ParameterizedType> ps = mc.object().parameterizedType().parameters();
            ParameterizedType element = ps.isEmpty() ? null : ps.getFirst();
            if (element != null && RustTypes.isCopy(element)) return value(iter(o) + ".copied()");
            if (element != null && (RustTypes.isString(element)
                                    || RustTypes.isImmutableValue(element, printer.context().facts))) {
                return value(iter(o) + ".cloned()");
            }
            return value(iter(o));
        }
        String collection = RustTypes.mapped(owner);
        if (collection == null && Set.of("java.lang.AbstractStringBuilder", "java.lang.CharSequence",
                "java.util.AbstractCollection", "java.util.AbstractSet", "java.util.AbstractList",
                "java.util.AbstractMap", "java.util.Collection").contains(fqn)
            && mc.object() != null && mc.object().parameterizedType().typeInfo() != null) {
            // StringBuilder's length() is AbstractStringBuilder's: a String's all the same; a HashSet's retainAll is
            // AbstractCollection's, the set's own
            collection = RustTypes.mapped(mc.object().parameterizedType().typeInfo());
        }
        if ("String".equals(collection)) return string(o, name, args, printer, mc);
        if ("java.lang.Object".equals(fqn)) {
            return switch (name) {
                case "equals" -> value(o + " == " + printer.reference(args.getFirst()));
                case "toString" -> isObject(mc.object().parameterizedType())
                        ? value("crate::jrt::to_string(" + printer.reference(mc.object()) + ")")
                        : value("format!(\"{:?}\", " + o + ")");
                case "hashCode" -> null;
                default -> null;
            };
        }
        if (collection == null) return null;
        if ("io.codelaser.maddi.support.SetOnce".equals(fqn)) return setOnce(o, name, args, printer);
        return switch (collection) {
            // a view the call modifies (list.subList(0, 1).clear()) is no copy
            case "Vec" -> mutating && "subList".equals(name) ? null : vec(o, name, args, printer, mc);
            case "HashMap", "BTreeMap" -> mutating && "get".equals(name) && args.size() == 1
                    ? RustBodyPrinter.printed(byKey(args.getFirst(), printer, k -> o + ".get_mut(" + k + ")"), Held.EXCLUSIVE, true)
                    // entries or values modified while iterated ('e.getValue().clear()'): the mutable iteration
                    : mutating && "entrySet".equals(name) && args.isEmpty() ? value(o + ".iter_mut()")
                    : mutating && "values".equals(name) && args.isEmpty() ? value(o + ".values_mut()")
                    : map(o, name, args, printer, mc);
            case "HashSet", "BTreeSet" -> set(o, name, args, printer, typeArgument(mc, 0));
            case "VecDeque" -> deque(o, name, args, printer);
            case "Option" -> option(o, name, args, printer, printer.printed(mc.object()).held());
            default -> null;
        };
    }

    // the boxed primitives, by their Rust type
    private static final Map<String, String> BOXED = Map.of("java.lang.Integer", "i32", "java.lang.Long", "i64",
            "java.lang.Short", "i16", "java.lang.Byte", "i8", "java.lang.Double", "f64", "java.lang.Float", "f32",
            "java.lang.Character", "char", "java.lang.Boolean", "bool");

    /** An Integer's, a Long's … instance methods: the primitive itself. */
    private static Printed boxed(String receiver, String name, List<Expression> args, RustBodyPrinter printer,
                                 String type) {
        // a nullable box unwrapped as a receiver is a reference: the value itself, it is Copy
        String o = receiver.endsWith(".as_ref().unwrap()")
                ? receiver.substring(0, receiver.length() - ".as_ref().unwrap()".length()) + ".unwrap()" : receiver;
        String v = "(" + o + ")";
        return switch (name + "/" + args.size()) {
            case "intValue/0" -> value(v + " as i32");
            case "longValue/0" -> value(v + " as i64");
            case "shortValue/0" -> value(v + " as i16");
            case "byteValue/0" -> value(v + " as i8");
            case "doubleValue/0" -> value(v + " as f64");
            case "floatValue/0" -> value(v + " as f32");
            case "charValue/0", "booleanValue/0" -> value(v);
            case "hashCode/0" -> "i32".equals(type) ? value(v) : null;
            case "toString/0" -> value(o + ".to_string()");
            case "compareTo/1" -> {
                if (type.startsWith("f")) yield null;
                Printed x = printer.printed(args.getFirst());
                yield value("(" + o + ".cmp(&" + x.text() + (x.nullable() ? ".unwrap()" : "") + ") as i32)");
            }
            case "equals/1" -> {
                Printed x = printer.printed(args.getFirst());
                // equals(null) is false, as Option's equality says
                yield value(x.nullable() ? "Some(" + o + ") == " + x.text() : v + " == " + x.text());
            }
            default -> null;
        };
    }

    private static Printed staticCall(String fqn, String name, List<Expression> args, RustBodyPrinter printer,
                                      MethodCall mc) {
        int n = args.size();
        if (JUNIT_ASSERTIONS.contains(fqn)) return junit(name, args, printer, "org.junit.Assert".equals(fqn));
        if ("java.nio.file.Files".equals(fqn) || "java.nio.file.Paths".equals(fqn) || "java.nio.file.Path".equals(fqn)) {
            return filesStatic(fqn, name, args, printer);
        }
        if ("java.lang.String".equals(fqn) && ("format".equals(name) || "formatted".equals(name)) && n >= 1) {
            Printed f = stringFormat(args.getFirst(), args.subList(1, n), printer);
            if (f != null) return f;
        }
        return switch (fqn + "." + name + "/" + n) {
            case "java.lang.Math.max/2" -> value(operand(printer, args.get(0)) + ".max(" + printer.text(args.get(1)) + ")");
            case "java.lang.Math.min/2" -> value(operand(printer, args.get(0)) + ".min(" + printer.text(args.get(1)) + ")");
            case "java.lang.Math.abs/1" -> value(operand(printer, args.getFirst()) + ".abs()");
            case "java.lang.Math.sqrt/1" -> value(operand(printer, args.getFirst()) + ".sqrt()");
            case "java.util.Objects.equals/2" -> objectsEquals(args, printer);
            case "java.util.Objects.requireNonNull/1", "java.util.Objects.requireNonNull/2" ->
                    same(printer.text(args.getFirst()));
            case "java.lang.Integer.parseInt/1" -> value(printer.text(args.getFirst()) + ".parse::<i32>().unwrap()");
            // Java's compare: -1, 0 or 1 as an Ordering is; a float's in Java's total order (NaN above +Infinity)
            case "java.lang.Integer.compare/2", "java.lang.Long.compare/2", "java.lang.Short.compare/2",
                 "java.lang.Byte.compare/2", "java.lang.Character.compare/2", "java.lang.Boolean.compare/2" ->
                    value("(" + operand(printer, args.get(0)) + ".cmp(&" + printer.text(args.get(1)) + ") as i32)");
            case "java.lang.Double.compare/2", "java.lang.Float.compare/2" ->
                    value("(" + operand(printer, args.get(0)) + ".total_cmp(&" + printer.text(args.get(1)) + ") as i32)");
            // parseDouble trims the string first, as Rust's parse does not
            case "java.lang.Double.parseDouble/1", "java.lang.Float.parseFloat/1" ->
                    value(operand(printer, args.getFirst()) + ".trim().parse::<"
                          + ("java.lang.Float".equals(fqn) ? "f32" : "f64") + ">().unwrap()");
            case "java.lang.Double.isNaN/1", "java.lang.Float.isNaN/1" -> value(operand(printer, args.getFirst()) + ".is_nan()");
            case "java.lang.Double.isInfinite/1", "java.lang.Float.isInfinite/1" ->
                    value(operand(printer, args.getFirst()) + ".is_infinite()");
            // Integer.valueOf(int) is the int; valueOf(String) parses
            case "java.lang.Integer.valueOf/1", "java.lang.Long.valueOf/1" ->
                    RustTypes.isString(args.getFirst().parameterizedType())
                    ? value(printer.text(args.getFirst()) + ".parse::<" + ("java.lang.Long".equals(fqn) ? "i64" : "i32")
                            + ">().unwrap()")
                    : value(printer.text(args.getFirst()));
            case "java.lang.Integer.toHexString/1", "java.lang.Long.toHexString/1" ->
                    value("format!(\"{:x}\", " + printer.text(args.getFirst()) + ")");
            case "java.lang.Character.isJavaIdentifierStart/1" -> {
                String c = operand(printer, args.getFirst());
                yield value("(" + c + ".is_alphabetic() || " + c + " == '_' || " + c + " == '$')");
            }
            case "java.lang.Character.isJavaIdentifierPart/1" -> {
                String c = operand(printer, args.getFirst());
                yield value("(" + c + ".is_alphanumeric() || " + c + " == '_' || " + c + " == '$')");
            }
            case "java.lang.Integer.hashCode/1", "java.lang.Long.hashCode/1" -> value(printer.text(args.getFirst()));
            case "java.lang.Character.toLowerCase/1" -> value(operand(printer, args.getFirst()) + ".to_ascii_lowercase()");
            case "java.lang.Character.toUpperCase/1" -> value(operand(printer, args.getFirst()) + ".to_ascii_uppercase()");
            case "java.lang.Character.isDigit/1" -> value(operand(printer, args.getFirst()) + ".is_ascii_digit()");
            case "java.lang.Character.isLetter/1" -> value(operand(printer, args.getFirst()) + ".is_alphabetic()");
            case "java.lang.Character.isLetterOrDigit/1" -> value(operand(printer, args.getFirst()) + ".is_alphanumeric()");
            case "java.lang.Character.isWhitespace/1" -> value(operand(printer, args.getFirst()) + ".is_whitespace()");
            case "java.lang.Character.isUpperCase/1" -> value(operand(printer, args.getFirst()) + ".is_uppercase()");
            case "java.lang.Character.isLowerCase/1" -> value(operand(printer, args.getFirst()) + ".is_lowercase()");
            case "java.lang.System.currentTimeMillis/0" -> value("(std::time::SystemTime::now().duration_since("
                                                                 + "std::time::UNIX_EPOCH).unwrap().as_millis() as i64)");
            case "java.time.LocalDateTime.now/0", "java.time.Instant.now/0" -> {
                printer.context().message(RustPrintCode.TIME_AS_SYSTEM_TIME, mc, null);
                printer.context().use("std::time::SystemTime");
                yield value("SystemTime::now()");
            }
            case "java.lang.System.nanoTime/0" -> value("(std::time::SystemTime::now().duration_since("
                                                        + "std::time::UNIX_EPOCH).unwrap().as_nanos() as i64)");
            case "java.math.BigDecimal.valueOf/1" -> {
                printer.context().message(RustPrintCode.BIGDECIMAL_AS_F64, mc, null);
                yield value("(" + printer.text(args.getFirst()) + " as f64)");
            }
            case "java.util.Collections.unmodifiableList/1", "java.util.Collections.unmodifiableSet/1",
                 "java.util.Collections.unmodifiableMap/1", "java.util.Collections.unmodifiableCollection/1",
                 "java.util.Collections.unmodifiableSortedSet/1", "java.util.Collections.unmodifiableSortedMap/1" ->
                    // a read-only view: Rust's shared borrow is exactly that
                    printer.printed(args.getFirst());
            case "java.util.Collections.emptySet/0", "java.util.Set.of/0" -> {
                printer.context().use(RustTypes.ORDERED_SET);
                yield value("HashSet::new()");
            }
            case "java.util.Collections.emptyMap/0", "java.util.Map.of/0" -> {
                printer.context().use(RustTypes.ORDERED_MAP);
                yield value("HashMap::new()");
            }
            case "java.util.Collections.singletonList/1" -> value("vec![" + printer.ownedText(args.getFirst()) + "]");
            case "java.util.List.copyOf/1", "java.util.Set.copyOf/1", "java.util.Map.copyOf/1" ->
                    value(printer.text(args.getFirst()) + (printer.movable(args.getFirst()) ? "" : ".clone()"));
            case "java.util.stream.IntStream.range/2" ->
                    value("(" + printer.text(args.get(0)) + ".." + printer.text(args.get(1)) + ")");
            case "java.util.stream.IntStream.rangeClosed/2" ->
                    value("(" + printer.text(args.get(0)) + "..=" + printer.text(args.get(1)) + ")");
            case "java.lang.Long.parseLong/1" -> value(printer.text(args.getFirst()) + ".parse::<i64>().unwrap()");
            case "java.lang.String.valueOf/1", "java.lang.Integer.toString/1", "java.lang.Long.toString/1" ->
                    isObject(args.getFirst().parameterizedType())
                            ? value("crate::jrt::to_string(" + printer.reference(args.getFirst()) + ")")
                            : value(operand(printer, args.getFirst()) + ".to_string()");
            case "java.util.Collections.sort/2" -> {
                String c = comparator(args.get(1), printer);
                yield c == null ? null : value(printer.receiver(args.getFirst(), true) + ".sort_by(" + c + ")");
            }
            case "java.util.List.of/0", "java.util.Collections.emptyList/0" -> value("Vec::new()");
            case "java.util.Map.entry/2" ->
                    value("(" + printer.ownedText(args.get(0)) + ", " + printer.ownedText(args.get(1)) + ")");
            case "java.lang.System.exit/1" -> value("std::process::exit(" + printer.text(args.getFirst()) + ")");
            case "java.lang.System.lineSeparator/0" -> value("String::from(\"\\n\")");
            // a system property: jrt.rs's, from the environment (fernflower's tests: "idea.home.path", unset)
            case "java.lang.System.getProperty/1" -> RustBodyPrinter.printed("crate::jrt::system_property(&("
                    + printer.text(args.getFirst()) + ")[..])", Held.VALUE, true); // null when unset
            case "java.lang.System.arraycopy/5" -> value(arraycopy(args, printer));
            case "java.util.Collections.sort/1" -> value(printer.receiver(args.getFirst(), true) + ".sort()");
            case "java.util.Collections.singleton/1" -> {
                printer.context().use(RustTypes.ORDERED_SET);
                yield value("HashSet::from([" + printer.ownedText(args.getFirst()) + "])");
            }
            case "java.util.Collections.synchronizedList/1", "java.util.Collections.synchronizedSet/1",
                 "java.util.Collections.synchronizedMap/1", "java.util.Collections.synchronizedCollection/1" -> {
                // the lock goes: exclusive access is the borrow checker's
                printer.context().message(RustPrintCode.SYNCHRONIZED, mc, null);
                yield printer.printed(args.getFirst());
            }
            case "java.util.Arrays.fill/2" ->
                    value(printer.receiver(args.get(0), true) + ".fill(" + printer.ownedText(args.get(1)) + ")");
            case "java.util.Arrays.toString/1" -> value("format!(\"{:?}\", " + printer.text(args.getFirst()) + ")");
            case "java.util.Arrays.copyOf/2" -> value("{ let mut c = " + printer.text(args.get(0))
                    + ".to_vec(); c.resize(" + printer.text(args.get(1)) + " as usize, Default::default()); c }");
            case "java.util.Optional.empty/0" -> new Printed("None", Held.VALUE, true);
            case "java.util.Optional.of/1" -> value("Some(" + printer.ownedText(args.getFirst()) + ")");
            // a value that may be null is an Option already: its own copy, not an Option in Some
            case "java.util.Optional.ofNullable/1" -> value(printer.optionText(args.getFirst()));
            default -> {
                if (fqn.equals("java.util.Collections") && name.equals("addAll") && n >= 2) {
                    List<String> values = args.subList(1, n).stream().map(printer::ownedText).toList();
                    String into = printer.receiver(args.getFirst(), true);
                    yield n == 2 && args.get(1).parameterizedType().arrays() > 0
                            ? value(into + ".extend(" + printer.text(args.get(1)) + ".iter().cloned())")
                            : value(into + ".extend([" + String.join(", ", values) + "])");
                }
                if (fqn.equals("java.util.Objects") && name.equals("hash")) yield hash(args, printer);
                if (fqn.equals("java.lang.String") && name.equals("format") && n >= 1) yield format(args, printer, mc);
                if (fqn.equals("java.lang.String") && name.equals("join") && n >= 2) yield join(args, printer);
                if ((fqn.equals("java.util.Arrays") && name.equals("asList"))
                    || (fqn.equals("java.util.stream.Stream") && name.equals("of"))) {
                    String vec = "vec![" + String.join(", ", args.stream().map(printer::ownedText).toList()) + "]";
                    yield value(fqn.endsWith("Stream") ? vec + ".into_iter()" : vec);
                }
                if (fqn.equals("java.util.Set") && name.equals("of")) {
                    printer.context().use(RustTypes.ORDERED_SET);
                    yield value("HashSet::from([" + String.join(", ", args.stream().map(printer::ownedText).toList()) + "])");
                }
                if (fqn.equals("java.util.Map") && name.equals("of") && n % 2 == 0) {
                    printer.context().use(RustTypes.ORDERED_MAP);
                    List<String> pairs = new ArrayList<>();
                    for (int i = 0; i < n; i += 2) pairs.add(mapPair(args.get(i), args.get(i + 1), mc, printer));
                    yield value("HashMap::from([" + String.join(", ", pairs) + "])");
                }
                // Map.ofEntries(Map.entry(k, v), ...): the same map (SingleClassesTest.getDecompilerOptions)
                if (fqn.equals("java.util.Map") && name.equals("ofEntries")
                    && args.stream().allMatch(a -> a instanceof MethodCall e && "entry".equals(e.methodInfo().name())
                                                   && e.parameterExpressions().size() == 2)) {
                    printer.context().use(RustTypes.ORDERED_MAP);
                    List<String> pairs = args.stream().map(a -> ((MethodCall) a).parameterExpressions())
                            .map(kv -> mapPair(kv.get(0), kv.get(1), mc, printer)).toList();
                    yield value("HashMap::from([" + String.join(", ", pairs) + "])");
                }
                if (fqn.equals("java.util.List") && name.equals("of")) {
                    yield value("vec![" + String.join(", ", args.stream().map(printer::ownedText).toList()) + "]");
                }
                yield null;
            }
        };
    }

    /*
     A key and value of Map.of / Map.ofEntries as a tuple; a value of a Map<K, Object> is a Box<dyn Any>, as the map's
     type is (RustTypes: Object), so each is boxed: '"1"' and '20000' side by side.
     */
    private static String mapPair(Expression key, Expression value, MethodCall mc, RustBodyPrinter printer) {
        String v = printer.ownedText(value);
        ParameterizedType mapType = mc.parameterizedType();
        if (mapType != null && mapType.parameters().size() == 2 && mapType.parameters().get(1).typeInfo() != null
            && mapType.parameters().get(1).typeInfo().isJavaLangObject() && mapType.parameters().get(1).arrays() == 0) {
            printer.context().use("std::any::Any");
            v = "Box::new(" + v + ") as Box<dyn Any>";
        }
        return "(" + printer.ownedText(key) + ", " + v + ")";
    }

    /**
     * {@code Objects.hash(a, b)}: each value hashed into std's default hasher. The numbers differ from Java's, which
     * only matters to code that depends on them.
     */
    private static Printed hash(List<Expression> args, RustBodyPrinter printer) {
        StringBuilder sb = new StringBuilder("{ let mut h = std::hash::DefaultHasher::new(); ");
        for (Expression a : args) sb.append("std::hash::Hash::hash(").append(printer.reference(a)).append(", &mut h); ");
        return value(sb.append("std::hash::Hasher::finish(&h) as i32 }").toString());
    }

    /** {@code System.out.println(x)}: a call on the field {@code System.out}. */
    private static Printed printStream(boolean err, MethodCall mc, RustBodyPrinter printer) {
        String name = mc.methodInfo().name();
        String macro = ("println".equals(name) ? (err ? "eprintln" : "println") : (err ? "eprint" : "print")) + "!";
        if (mc.parameterExpressions().isEmpty()) return value(macro + "()");
        String[] d = printer.display(mc.parameterExpressions().getFirst());
        return value(macro + "(\"" + d[0] + "\", " + d[1] + ")");
    }

    private static boolean literalRegex(Expression e) {
        return e instanceof StringConstant sc && sc.constant().chars().noneMatch(c -> "\\^$.|?*+()[]{}".indexOf(c) >= 0);
    }

    private static boolean literalReplacement(Expression e) {
        return e instanceof StringConstant sc && sc.constant().chars().noneMatch(c -> c == '$' || c == '\\');
    }

    private static Printed string(String o, String name, List<Expression> args, RustBodyPrinter printer,
                                  MethodCall mc) {
        int n = args.size();
        return switch (name + "/" + n) {
            case "length/0" -> {
                printer.context().message(RustPrintCode.STRING_UNITS, mc, "length");
                yield value(o + ".len() as i32");
            }
            case "isEmpty/0" -> value(o + ".is_empty()");
            case "equals/1" -> stringEquals(o, args.getFirst(), printer);
            case "contains/1" -> value(o + ".contains(" + printer.reference(args.getFirst()) + ")");
            case "startsWith/1" -> value(o + ".starts_with(" + printer.reference(args.getFirst()) + ")");
            case "endsWith/1" -> value(o + ".ends_with(" + printer.reference(args.getFirst()) + ")");
            case "trim/0", "strip/0" -> value(o + ".trim().to_string()");
            case "stripTrailing/0" -> value(o + ".trim_end().to_string()");
            case "stripLeading/0" -> value(o + ".trim_start().to_string()");
            case "toCharArray/0" -> value(o + ".chars().collect::<Vec<char>>()");
            // with a Locale (Locale.ENGLISH, ROOT): Rust's case mapping is the locale-independent one
            case "toUpperCase/0", "toUpperCase/1" -> value(o + ".to_uppercase()");
            case "toLowerCase/0", "toLowerCase/1" -> value(o + ".to_lowercase()");
            case "toString/0" -> value(o + ".to_string()");
            case "charAt/1" -> {
                printer.context().message(RustPrintCode.STRING_UNITS, mc, "charAt");
                yield value(o + ".chars().nth(" + printer.index(args.getFirst()) + ").unwrap()");
            }
            case "substring/1" -> value(o + "[" + printer.index(args.getFirst()) + "..].to_string()");
            case "substring/2" -> value(o + "[" + printer.index(args.get(0)) + ".." + printer.index(args.get(1))
                                        + "].to_string()");
            case "append/1" -> value(append(o, args.getFirst(), printer));
            case "equalsIgnoreCase/1" -> {
                // false for a null argument, as in Java
                Printed a = printer.printed(args.getFirst());
                if (!a.nullable()) yield value(o + ".eq_ignore_ascii_case(" + printer.reference(args.getFirst()) + ")");
                yield value(a.text() + ".as_ref().map_or(false, |v| " + o + ".eq_ignore_ascii_case(v))");
            }
            case "isBlank/0" -> value(o + ".trim().is_empty()");
            case "getBytes/0", "getBytes/1" -> value(o + ".as_bytes().iter().map(|b| *b as i8).collect::<Vec<i8>>()");
            case "hashCode/0" -> value("crate::jrt::string_hash_code(" + o + ")");
            case "indexOf/2" -> {
                String from = printer.index(args.get(1));
                yield value(o + "[" + from + "..].find(" + pattern(args.getFirst(), printer) + ").map(|i| (i + "
                            + from + ") as i32).unwrap_or(-1)");
            }
            case "repeat/1" -> value(o + ".repeat(" + printer.index(args.getFirst()) + ")");
            case "indexOf/1" -> value(o + ".find(" + pattern(args.getFirst(), printer) + ").map(|i| i as i32).unwrap_or(-1)");
            case "lastIndexOf/1" ->
                    value(o + ".rfind(" + pattern(args.getFirst(), printer) + ").map(|i| i as i32).unwrap_or(-1)");
            case "replace/2" -> value(o + ".replace(" + pattern(args.get(0), printer) + ", "
                                      + replacement(args.get(1), printer) + ")");
            // a regex without metacharacters and a replacement without groups ('id.replaceAll("_try", "999")'): the
            // literal replace; any other pattern needs a regex engine, not translated
            case "replaceAll/2" -> literalRegex(args.get(0)) && literalReplacement(args.get(1))
                    ? value(o + ".replace(" + pattern(args.get(0), printer) + ", " + replacement(args.get(1), printer) + ")")
                    : null;
            case "split/1" -> value(o + ".split(" + pattern(args.getFirst(), printer)
                                    + ").map(|s| s.to_string()).collect::<Vec<_>>()");
            case "compareTo/1" -> value("(" + o + ".cmp(" + printer.reference(args.getFirst()) + ") as i32)");
            case "concat/1" -> value("format!(\"{}{}\", " + o + ", " + printer.text(args.getFirst()) + ")");
            default -> null;
        };
    }

    /**
     * {@code s.equals(x)}: Java's false for a null or a non-string {@code x}; an {@code Object} is downcast first.
     */
    private static Printed stringEquals(String o, Expression arg, RustBodyPrinter printer) {
        Printed a = printer.printed(arg);
        ParameterizedType type = arg.parameterizedType();
        boolean object = type.typeInfo() != null && type.typeInfo().isJavaLangObject();
        String self = o.startsWith("\"") ? o : "&" + paren(o) + "[..]";
        String test = object ? "v.downcast_ref::<String>().map_or(false, |s| s.as_str() == " + self + ")"
                // &v[..]: a &str of an Option<String>'s &String and an Option<&str>'s &&str alike (str has no stable as_str)
                : "&v[..] == " + self;
        if (a.nullable()) return value(a.text() + ".as_ref().map_or(false, |v| " + test + ")");
        if (object) return value("{ let v = &" + a.text() + "; " + test + " }");
        // both as &str: a String, a &String and a &str compare alike ('&String == String' has no PartialEq)
        String other = a.text().startsWith("\"") ? a.text() : "&" + paren(a.text()) + "[..]";
        return value(self + " == " + other);
    }

    /** {@code sb.append(x)}: a char is pushed, a string pushed as a {@code &str}, anything else formatted first. */
    static String append(String target, Expression arg, RustBodyPrinter printer) {
        ParameterizedType type = arg.parameterizedType();
        if (type.isPrimitiveExcludingVoid() && type.typeInfo().isChar()) return target + ".push(" + printer.text(arg) + ")";
        if (RustTypes.isString(type) && !printer.printed(arg).nullable()) {
            return target + ".push_str(" + printer.reference(arg) + ")";
        }
        if (type.isPrimitiveExcludingVoid()) return target + ".push_str(&" + operand(printer, arg) + ".to_string())";
        String[] d = printer.display(arg);
        return target + ".push_str(&format!(\"" + d[0] + "\", " + d[1] + "))";
    }

    /**
     * A stream as an iterator. Java's {@code distinct} keeps the first of equal elements, in order; Rust's iterators
     * have no such adapter, so the elements are folded into a vector.
     */
    private static Printed stream(String o, String fqn, String name, List<Expression> args, RustBodyPrinter printer) {
        String sum = switch (fqn) {
            case "java.util.stream.LongStream" -> "i64";
            case "java.util.stream.DoubleStream" -> "f64";
            default -> "i32";
        };
        return switch (name + "/" + args.size()) {
            case "map/1", "mapToInt/1", "mapToLong/1", "mapToDouble/1", "mapToObj/1" ->
                    value(o + ".map(" + printer.text(args.getFirst()) + ")");
            case "filter/1" -> value(o + ".filter(" + printer.text(args.getFirst()) + ")");
            case "anyMatch/1" -> value(o + ".any(" + printer.text(args.getFirst()) + ")");
            case "allMatch/1" -> value(o + ".all(" + printer.text(args.getFirst()) + ")");
            case "noneMatch/1" -> value("!" + o + ".any(" + printer.text(args.getFirst()) + ")");
            case "forEach/1" -> value(o + ".for_each(" + printer.text(args.getFirst()) + ")");
            case "distinct/0" ->
                    value(o + ".fold(Vec::new(), |mut v, x| { if !v.contains(&x) { v.push(x); } v }).into_iter()");
            case "toList/0" -> value(o + ".collect::<Vec<_>>()");
            case "reduce/2" -> value(o + ".fold(" + printer.text(args.get(0)) + ", " + printer.text(args.get(1)) + ")");
            case "reduce/1" -> new Printed(o + ".reduce(" + printer.text(args.getFirst()) + ")", Held.VALUE, true);
            case "limit/1" -> value(o + ".take(" + printer.index(args.getFirst()) + ")");
            case "skip/1" -> value(o + ".skip(" + printer.index(args.getFirst()) + ")");
            case "flatMap/1" -> value(o + ".flat_map(" + printer.text(args.getFirst()) + ")");
            case "findFirst/0", "findAny/0" -> new Printed(o + ".next()", Held.VALUE, true);
            case "boxed/0", "parallel/0", "sequential/0" -> value(o);
            case "sorted/0" -> value("{ let mut v = " + o + ".collect::<Vec<_>>(); v.sort(); v }.into_iter()");
            case "sorted/1" -> {
                String c = comparator(args.getFirst(), printer);
                yield c == null ? null
                        : value("{ let mut v = " + o + ".collect::<Vec<_>>(); v.sort_by(" + c + "); v }.into_iter()");
            }
            case "max/1", "min/1" -> {
                String c = comparator(args.getFirst(), printer);
                yield c == null ? null : new Printed(o + "." + name + "_by(" + c + ")", Held.VALUE, true);
            }
            case "average/0" -> new Printed("{ let v = " + o + ".map(|x| x as f64).collect::<Vec<f64>>(); "
                                            + "if v.is_empty() { None } else { Some(v.iter().sum::<f64>() / v.len() as f64) } }",
                    Held.VALUE, true);
            case "count/0" -> value(o + ".count() as i64");
            case "sum/0" -> value(o + ".sum::<" + sum + ">()");
            case "collect/1" -> collect(o, args.getFirst(), printer);
            default -> null;
        };
    }

    /** The collectors with an obvious counterpart: to a list, to a set, joining strings. */
    private static Printed collect(String o, Expression collector, RustBodyPrinter printer) {
        if (!(collector instanceof MethodCall c)
            || !"java.util.stream.Collectors".equals(c.methodInfo().typeInfo().fullyQualifiedName())) {
            return null;
        }
        return switch (c.methodInfo().name() + "/" + c.parameterExpressions().size()) {
            case "toList/0", "toUnmodifiableList/0" -> value(o + ".collect::<Vec<_>>()");
            case "toSet/0", "toUnmodifiableSet/0" -> {
                printer.context().use(RustTypes.ORDERED_SET);
                yield value(o + ".collect::<HashSet<_>>()");
            }
            case "joining/0" -> value(o + ".collect::<Vec<_>>().join(\"\")");
            case "joining/1" -> value(o + ".collect::<Vec<_>>().join(" + printer.text(c.parameterExpressions().getFirst()) + ")");
            default -> null;
        };
    }

    /** {@code entry.getKey()}: the entries of a map's iterator are {@code (&K, &V)} tuples. */
    private static Printed entry(String o, String name, List<Expression> args, RustBodyPrinter printer, MethodCall mc) {
        // Java's setValue returns the value it replaces (#200)
        if ("setValue".equals(name) && args.size() == 1) {
            return new Printed("std::mem::replace(&mut " + paren(o) + ".1, " + printer.ownedText(args.getFirst()) + ")",
                    Held.VALUE, false);
        }
        List<ParameterizedType> kv = mc.object().parameterizedType().parameters();
        int index = switch (name) {
            case "getKey" -> 0;
            case "getValue" -> 1;
            default -> -1;
        };
        if (index < 0) return null;
        boolean copy = kv.size() == 2 && RustTypes.isCopy(kv.get(index));
        String part = paren(o) + "." + index;
        // a map's iteration yields (&K, &V), an entry held elsewhere (K, V): clone() copies the part either way
        return copy ? value(part + ".clone()") : RustBodyPrinter.printed(part, Held.SHARED, false);
    }

    /** {@code map.getOrDefault(k, d)}: a copy for a copied value; otherwise a borrow, of the default too. */
    /**
     * {@code map.getOrDefault(k, new X()).put(...)}: the value modified in place, or the default, which nothing keeps.
     * {@code null} when {@code e} is not such a call.
     */
    static String getOrDefaultMut(Expression e, RustBodyPrinter printer) {
        if (!(e instanceof MethodCall mc) || mc.object() == null || mc.parameterExpressions().size() != 2
            || !"getOrDefault".equals(mc.methodInfo().name())
            || !Set.of("HashMap", "BTreeMap").contains(String.valueOf(RustTypes.mapped(mc.methodInfo().typeInfo())))) {
            return null;
        }
        List<Expression> args = mc.parameterExpressions();
        return printer.receiver(mc.object(), true) + ".get_mut(" + printer.reference(args.get(0)) + ").unwrap_or(&mut "
               + printer.ownedText(args.get(1)) + ")";
    }

    /**
     * A lookup by a key that may be null ({@code map.get(field.getClassname())}): a map's keys are not Options, and
     * Java's HashMap answers null for the null key, so {@code key.as_ref().and_then(|__k| map.get(__k))}.
     */
    private static String byKey(Expression key, RustBodyPrinter printer, java.util.function.UnaryOperator<String> call) {
        String option = nullableKey(key, printer);
        return option == null ? call.apply(printer.reference(key)) : option + ".and_then(|__k| " + call.apply("__k") + ")";
    }

    /** A boolean question about a value that may be null, which the collection does not hold: false for null. */
    private static String test(Expression key, RustBodyPrinter printer, java.util.function.UnaryOperator<String> call) {
        String option = nullableKey(key, printer);
        return option == null ? call.apply(printer.reference(key)) : option + ".is_some_and(|__k| " + call.apply("__k") + ")";
    }

    // a nullable key as an Option of a reference, or null for a key that is not nullable
    private static String nullableKey(Expression key, RustBodyPrinter printer) {
        Printed p = printer.printed(key);
        if (!p.nullable() || key instanceof NullConstant || "None".equals(p.text())) return null;
        return switch (p.held()) {
            case VALUE, PLACE -> p.text() + ".as_ref()";
            default -> p.text();
        };
    }

    private static Printed getOrDefault(String o, List<Expression> args, RustBodyPrinter printer, MethodCall mc) {
        String get = byKey(args.get(0), printer, k -> o + ".get(" + k + ")");
        if (copyValues(mc)) return value(get + ".copied().unwrap_or(" + operand(printer, args.get(1)) + ")");
        List<ParameterizedType> kv = mc.object().parameterizedType().parameters();
        if (kv.size() == 2 && RustTypes.isString(kv.get(1))) {
            return value(get + ".cloned().unwrap_or_else(|| " + printer.ownedText(args.get(1)) + ")");
        }
        return RustBodyPrinter.printed(get + ".unwrap_or(" + printer.reference(args.get(1)) + ")", Held.SHARED, false);
    }

    /** {@code BigDecimal} as {@code f64}: the arithmetic is the operators, the scale a rounding. */
    private static Printed bigDecimal(String o, String name, List<Expression> args, RustBodyPrinter printer,
                                      MethodCall mc) {
        printer.context().message(RustPrintCode.BIGDECIMAL_AS_F64, mc, name);
        String x = args.isEmpty() ? null : operand(printer, args.getFirst());
        return switch (name + "/" + args.size()) {
            case "add/1", "add/2" -> value("(" + o + " + " + x + ")");
            case "subtract/1", "subtract/2" -> value("(" + o + " - " + x + ")");
            case "multiply/1", "multiply/2" -> value("(" + o + " * " + x + ")");
            case "divide/1", "divide/2", "divide/3" -> value("(" + o + " / " + x + ")");
            case "remainder/1" -> value("(" + o + " % " + x + ")");
            case "negate/0" -> value("(-" + o + ")");
            case "abs/0" -> value(o + ".abs()");
            case "max/1" -> value(o + ".max(" + x + ")");
            case "min/1" -> value(o + ".min(" + x + ")");
            case "compareTo/1" -> value("(" + o + ".partial_cmp(&" + x + ").unwrap() as i32)");
            case "equals/1" -> value(o + " == " + x);
            case "signum/0" -> value("(if " + o + " > 0.0 { 1 } else if " + o + " < 0.0 { -1 } else { 0 })");
            case "setScale/1", "setScale/2" -> value("((" + o + " * 10f64.powi(" + x + ")).round() / 10f64.powi(" + x + "))");
            case "doubleValue/0" -> value(o);
            case "intValue/0" -> value("(" + o + " as i32)");
            case "longValue/0" -> value("(" + o + " as i64)");
            case "toString/0", "toPlainString/0" -> value(o + ".to_string()");
            default -> null;
        };
    }

    /**
     * {@code String.format} with a constant format: {@code %s %d} are {@code {}}, {@code %.2f} is {@code {:.2}},
     * {@code %n} a newline. Another specifier is reported, and printed as {@code {}}.
     */
    private static Printed format(List<Expression> args, RustBodyPrinter printer, MethodCall mc) {
        if (!(args.getFirst() instanceof StringConstant sc)) return null;
        String f = sc.constant();
        StringBuilder out = new StringBuilder();
        Matcher m = Pattern.compile("%([-#+ 0,(]*)(\\d+)?(\\.\\d+)?([a-zA-Z%])").matcher(f);
        int at = 0;
        int conversions = 0;
        List<String> shown = new ArrayList<>();
        while (m.find()) {
            out.append(braces(f.substring(at, m.start())));
            at = m.end();
            String flags = m.group(1), width = m.group(2), precision = m.group(3), conversion = m.group(4);
            switch (conversion) {
                case "%" -> out.append('%');
                case "n" -> out.append('\n');
                case "s", "d", "f", "S", "x", "X", "c", "b", "e" -> {
                    int argIndex = ++conversions;
                    String spec = (flags.contains("-") ? "<" : "") + (flags.contains("0") ? "0" : "")
                                  + (width == null ? "" : width) + (precision == null ? "" : precision)
                                  + switch (conversion) {
                                        case "x" -> "x";
                                        case "X" -> "X";
                                        case "e" -> "e";
                                        default -> "";
                                    };
                    String[] d = argIndex < args.size() ? printer.display(args.get(argIndex)) : new String[]{"{}", ""};
                    if (argIndex < args.size()) shown.add(d[1]);
                    if (d[0].equals("{}")) out.append(spec.isEmpty() ? "{}" : "{:" + spec + "}");
                    else out.append(d[0]);
                }
                default -> {
                    printer.context().message(RustPrintCode.FORMAT, mc, m.group());
                    out.append("{}");
                }
            }
        }
        out.append(braces(f.substring(at)));
        String text = RustBodyPrinter.stringLiteral(out.toString());
        List<String> rest = shown.size() == args.size() - 1 ? shown
                : args.subList(1, args.size()).stream().map(printer::text).toList();
        return value("format!(" + text + (rest.isEmpty() ? "" : ", " + String.join(", ", rest)) + ")");
    }

    private static String braces(String literal) {
        return literal.replace("{", "{{").replace("}", "}}");
    }

    /** {@code String.join(sep, list)}, or {@code String.join(sep, a, b, …)}. */
    private static Printed join(List<Expression> args, RustBodyPrinter printer) {
        String sep = printer.text(args.getFirst());
        if (args.size() == 2 && !RustTypes.isString(args.get(1).parameterizedType())) {
            String parts = printer.text(args.get(1));
            if (isIterator(parts)) return value(parts + ".cloned().collect::<Vec<_>>().join(" + sep + ")");
            return value(parts + ".join(" + sep + ")");
        }
        String parts = String.join(", ", args.subList(1, args.size()).stream()
                .map(a -> printer.text(a) + ".to_string()").toList());
        return value("vec![" + parts + "].join(" + sep + ")");
    }

    /** What {@code str::find}, {@code split} and {@code replace} take: a char or a {@code &str}. */
    private static String pattern(Expression e, RustBodyPrinter printer) {
        if (e.parameterizedType().isPrimitiveExcludingVoid()) return printer.text(e);
        return printer.reference(e);
    }

    private static String replacement(Expression e, RustBodyPrinter printer) {
        if (e.parameterizedType().isPrimitiveExcludingVoid()) return "&" + printer.text(e) + ".to_string()";
        return printer.reference(e);
    }

    /** A collection's iterator; a map's {@code keys()}, {@code values()} and {@code iter()} are iterators already. */
    /**
     * Whether the function a forEach or ifPresent hands the elements to changes them: a lambda one of whose parameters
     * the verdicts take exclusively, or an unbound method reference to a {@code &mut self} method ({@code H::touch}).
     * The elements are then iterated mutably (CodeLaser/maddi-mod#99 gives the receiver that verdict).
     */
    static boolean changesElement(Expression function, RustBodyPrinter printer) {
        RustFacts facts = printer.context().facts;
        if (function instanceof Lambda lambda) {
            return lambda.methodInfo().parameters().stream()
                           .anyMatch(p -> !RustTypes.isCopy(p.parameterizedType())
                                          && facts.passing(p) == RustFacts.Passing.EXCLUSIVE)
                   || printer.changesArgument(lambda);
        }
        if (function instanceof MethodReference mr && mr.scope() instanceof TypeExpression) {
            MethodInfo target = mr.methodInfo();
            return !target.isStatic() && !target.isConstructor() && !target.typeInfo().compilationUnit().externalLibrary()
                   && facts.receiver(target) == RustFacts.Receiver.EXCLUSIVE;
        }
        return false;
    }

    static String iter(String o) {
        return isIterator(o) ? o : o + ".iter()";
    }

    static boolean isIterator(String o) {
        return o.endsWith(".keys()") || o.endsWith(".values()") || o.endsWith(".iter()") || o.endsWith(".values_mut()")
               || o.endsWith(".iter_mut()");
    }

    private static String paren(String text) {
        return text.chars().allMatch(c -> Character.isLetterOrDigit(c) || c == '_' || c == '.') ? text : "(" + text + ")";
    }

    /** A JDK method reference's body, the parameters named: {@code String::length} is {@code x.len() as i32}. */
    static String reference(MethodInfo m, List<String> params) {
        String key = m.typeInfo().fullyQualifiedName() + "." + m.name() + "/" + params.size();
        return switch (key) {
            case "java.lang.String.length/1" -> params.getFirst() + ".len() as i32";
            case "java.lang.String.isEmpty/1" -> params.getFirst() + ".is_empty()";
            case "java.lang.String.toUpperCase/1" -> params.getFirst() + ".to_uppercase()";
            case "java.lang.String.toLowerCase/1" -> params.getFirst() + ".to_lowercase()";
            case "java.lang.String.trim/1", "java.lang.String.strip/1" -> params.getFirst() + ".trim().to_string()";
            case "java.lang.String.valueOf/1", "java.lang.Object.toString/1", "java.lang.Integer.toString/1" ->
                    params.getFirst() + ".to_string()";
            case "java.lang.Integer.parseInt/1" -> params.getFirst() + ".parse::<i32>().unwrap()";
            case "java.lang.Integer.sum/2", "java.lang.Long.sum/2", "java.lang.Double.sum/2",
                 "java.math.BigDecimal.add/2" -> params.get(0) + " + " + params.get(1);
            case "java.lang.Integer.max/2", "java.lang.Math.max/2" -> params.get(0) + ".max(" + params.get(1) + ")";
            case "java.lang.Integer.min/2", "java.lang.Math.min/2" -> params.get(0) + ".min(" + params.get(1) + ")";
            case "java.lang.Double.doubleValue/1", "java.lang.Integer.intValue/1" -> params.getFirst();
            case "java.util.Map.Entry.getKey/1" -> params.getFirst() + ".0";
            case "java.util.Map.Entry.getValue/1" -> params.getFirst() + ".1";
            case "java.util.Collection.stream/1", "java.util.List.stream/1", "java.util.Set.stream/1" ->
                    params.getFirst() + ".iter()";
            // the first element, borrowed from the list the closure borrows
            case "java.util.List.getFirst/1" -> "&" + params.getFirst() + "[0]";
            case "java.util.List.size/1", "java.util.Collection.size/1" -> params.getFirst() + ".len() as i32";
            case "java.util.Objects.nonNull/1" -> params.getFirst() + ".is_some()";
            case "java.util.Objects.isNull/1" -> params.getFirst() + ".is_none()";
            default -> null;
        };
    }

    /**
     * A bound JDK method reference's body: {@code out::add} is {@code out.push(x.clone())}, the closure's parameter a
     * reference to an element. {@code kind} is the Rust type of the receiver ({@code Vec}, …).
     */
    static String boundReference(MethodInfo m, String kind, String scope, List<String> params) {
        if (kind == null || params.size() != 1 || !"add".equals(m.name())) return null;
        String element = params.getFirst() + ".clone()";
        return switch (kind) {
            case "Vec" -> scope + ".push(" + element + ")";
            case "VecDeque" -> scope + ".push_back(" + element + ")";
            case "HashSet", "BTreeSet" -> scope + ".insert(" + element + ")";
            default -> null;
        };
    }

    private static Printed vec(String o, String name, List<Expression> args, RustBodyPrinter printer, MethodCall mc) {
        int n = args.size();
        return switch (name + "/" + n) {
            case "add/1" -> {
                String push = o + ".push(" + printer.ownedAs(args.getFirst(), typeArgument(mc, 0)) + ")";
                // Java's add answers true, Rust's push nothing
                yield value(printer.isStatement(mc) ? push : "{ " + push + "; true }");
            }
            case "sort/1" -> {
                String c = comparator(args.getFirst(), printer);
                yield c == null ? null : value(o + ".sort_by(" + c + ")");
            }
            case "add/2" -> value(o + ".insert(" + printer.index(args.get(0)) + ", " + printer.ownedText(args.get(1)) + ")");
            case "get/1" -> RustBodyPrinter.printed(o + "[" + printer.index(args.getFirst()) + "]", Held.PLACE, false);
            // a list's elements are not Options: a nullable value is unwrapped, as add's is
            case "set/2" -> value(o + "[" + printer.index(args.get(0)) + "] = "
                                  + printer.ownedAs(args.get(1), typeArgument(mc, 0)));
            case "equals/1" -> listEquals(o, mc, args.getFirst(), printer);
            case "size/0" -> value(o + ".len() as i32");
            case "isEmpty/0" -> value(o + ".is_empty()");
            case "clear/0" -> value(o + ".clear()");
            case "contains/1" -> stringElements(mc)
                    // Vec<String>::contains takes a &String; a &str compares with each element instead
                    ? value(test(args.getFirst(), printer, k -> o + ".iter().any(|__e| __e == " + k + ")"))
                    : typeArgument(mc, 0) != null && (RustBodyPrinter.equalsIsIdentity(typeArgument(mc, 0))
                                                      || RustShared.current().isShared(typeArgument(mc, 0)))
                    ? value(o + ".iter().any(|__e| " + elementEquals(mc, args.getFirst(), printer) + ")")
                    : value(test(args.getFirst(), printer, k -> o + ".contains(" + k + ")"));
            case "addAll/1" -> value(o + ".extend(" + printer.text(args.getFirst()) + ".iter().cloned())");
            // 'exprents.addAll(0, newExprents)': inserted at the index (Java's boolean result is not kept)
            case "addAll/2" -> value(o + ".splice(" + printer.index(args.get(0)) + ".." + printer.index(args.get(0)) + ", "
                                     + printer.text(args.get(1)) + ".iter().cloned())");
            case "removeAll/1", "retainAll/1", "containsAll/1" -> bulk(o, name, args, printer);
            case "getFirst/0" -> RustBodyPrinter.printed(o + "[0]", Held.PLACE, false);
            case "subList/2" -> {
                printer.context().message(RustPrintCode.SUBLIST_COPY, mc, null);
                yield value(o + "[" + printer.index(args.get(0)) + ".." + printer.index(args.get(1)) + "].to_vec()");
            }
            case "forEach/1" -> value((changesElement(args.getFirst(), printer) && !isIterator(o) ? o + ".iter_mut()" : iter(o))
                                      + ".for_each(" + printer.text(args.getFirst()) + ")");
            case "removeIf/1" -> value(o + ".retain(|x| !" + printer.applied(args.getFirst(), List.of("x")) + ")");
            case "indexOf/1" -> value(o + ".iter().position(|__e| " + elementEquals(mc, args.getFirst(), printer)
                                      + ").map(|i| i as i32).unwrap_or(-1)");
            case "remove/1" -> args.getFirst().parameterizedType().isInt()
                    ? value(o + ".remove(" + printer.index(args.getFirst()) + ")")
                    // Java's boolean result, also as a loop's condition ('while (lst.remove(o));')
                    : value(o + ".iter().position(|__e| " + elementEquals(mc, args.getFirst(), printer)
                            + ").map(|p| { " + o + ".remove(p); }).is_some()");
            case "getLast/0" -> RustBodyPrinter.printed(o + "[" + o + ".len() - 1]", Held.PLACE, false);
            // Java throws on an empty list, Rust panics
            case "removeFirst/0" -> value(o + ".remove(0)");
            case "removeLast/0" -> value(o + ".pop().unwrap()");
            default -> null;
        };
    }

    /**
     * The list's element {@code __e} equal to {@code arg}, as Java's {@code equals}: identity for a class without one
     * ({@link RustBodyPrinter#equalsIsIdentity}), {@code PartialEq} otherwise. The closure's parameter has a name no
     * translated Java name has: 'exprents.remove(e)' compared e with itself.
     */
    private static String elementEquals(MethodCall mc, Expression arg, RustBodyPrinter printer) {
        ParameterizedType element = typeArgument(mc, 0);
        if (element != null && RustShared.current().isShared(element)) {
            // handles: their == is identity; a nullable argument is an Option of one
            Printed p = printer.printed(arg);
            String optional = p.held() == Held.SHARED ? p.text() : p.text() + ".as_ref()";
            if (!RustBodyPrinter.equalsIsIdentity(element)) {
                // the objects' own equality (Shared::equals); null equals no element
                if (p.nullable()) return optional + ".map_or(false, |__o| crate::jrt::Shared::equals(__e, __o))";
                return "crate::jrt::Shared::equals(__e, " + printer.reference(arg) + ")";
            }
            if (p.nullable()) return "Some(__e) == " + optional;
            return "__e == " + printer.reference(arg);
        }
        if (element != null && RustBodyPrinter.equalsIsIdentity(element)) {
            return "std::ptr::eq(__e, " + printer.reference(arg) + ")";
        }
        return "__e == " + printer.reference(arg);
    }

    /**
     * {@code Objects.equals(a, b)}: both sides as {@code Option<&T>} when either may be null; shared objects compared
     * with their own equality ({@code Shared::equals}) unless their class's equals is identity.
     */
    /**
     * {@code String.format(format, args...)} with {@code %s}, {@code %d}, {@code %n} and {@code %%}: a constant format
     * is Rust's {@code format!}, each argument displayed as string concatenation displays it ({@code null} for an
     * absent value); a format known only at run time goes to {@code crate::jrt::java_format}. {@code null} for any
     * other conversion ({@code %.2f}, {@code %x}, a width), or an explicit {@code Object[]} of arguments.
     */
    private static Printed stringFormat(Expression format, List<Expression> args, RustBodyPrinter printer) {
        if (args.size() == 1 && args.getFirst().parameterizedType().arrays() > 0) return null;
        List<String[]> shown = new ArrayList<>();
        for (Expression a : args) shown.add(printer.display(a));
        if (format instanceof StringConstant sc) {
            String text = sc.constant();
            StringBuilder out = new StringBuilder();
            List<String> used = new ArrayList<>();
            int next = 0;
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (c == '{' || c == '}') {
                    out.append(c).append(c);
                    continue;
                }
                if (c != '%') {
                    out.append(c);
                    continue;
                }
                char k = i + 1 < text.length() ? text.charAt(i + 1) : 0;
                i++;
                switch (k) {
                    case 's', 'd' -> {
                        if (next >= shown.size()) return null;
                        out.append(shown.get(next)[0]);
                        used.add(shown.get(next++)[1]);
                    }
                    case 'n' -> out.append('\n');
                    case '%' -> out.append('%');
                    default -> {
                        return null;
                    }
                }
            }
            return value("format!(" + RustBodyPrinter.stringLiteral(out.toString())
                         + (used.isEmpty() ? "" : ", " + String.join(", ", used)) + ")");
        }
        List<String> strings = new ArrayList<>();
        for (String[] d : shown) strings.add("format!(\"" + d[0] + "\", " + d[1] + ")");
        return value("crate::jrt::java_format(&(" + printer.text(format) + ")[..], &[" + String.join(", ", strings)
                     + "])");
    }

    /** JUnit 5's {@code Assertions} and JUnit 4's {@code Assert}: a translated test asserts with Rust's macros. */
    static final Set<String> JUNIT_ASSERTIONS = Set.of("org.junit.jupiter.api.Assertions", "org.junit.Assert");

    /**
     * An assertion as {@code assert!}: a failed one panics, which fails the {@code #[test]} it runs in. JUnit 5 puts
     * the message last, JUnit 4 ({@code messageFirst}) first; equality is {@code Objects.equals}'. {@code null} for
     * an assertion without a counterpart (assertThrows, assertArrayEquals with a delta, ...).
     */
    private static Printed junit(String name, List<Expression> args, RustBodyPrinter printer, boolean messageFirst) {
        int operands = switch (name) {
            case "assertTrue", "assertFalse", "assertNull", "assertNotNull" -> 1;
            case "assertEquals", "assertNotEquals", "assertSame", "assertNotSame" -> 2;
            case "fail" -> 0;
            default -> -1;
        };
        if (operands < 0 || args.size() < operands || args.size() > operands + 1) return null;
        List<Expression> ops = messageFirst && args.size() > operands ? args.subList(1, args.size()) : args.subList(0, operands);
        Expression message = args.size() == operands ? null : messageFirst ? args.getFirst() : args.getLast();
        // a message is a String, or (JUnit 5) a Supplier<String>: only the first is printed
        String tail = message == null || !RustTypes.isString(message.parameterizedType()) ? ""
                : ", \"{}\", " + printer.text(message);
        if (operands == 0) {
            return value("panic!(" + (tail.isEmpty() ? "\"fail\"" : tail.substring(2)) + ")");
        }
        String condition = switch (name) {
            case "assertTrue" -> printer.text(ops.getFirst());
            case "assertFalse" -> "!(" + printer.text(ops.getFirst()) + ")";
            case "assertNull", "assertNotNull" -> {
                Printed x = printer.printed(ops.getFirst());
                boolean isNull = "assertNull".equals(name);
                // what the analysis calls never null: assertNotNull holds, assertNull fails
                yield x.nullable() ? x.text() + (isNull ? ".is_none()" : ".is_some()") : isNull ? "false" : "true";
            }
            case "assertEquals", "assertNotEquals" -> {
                // assertEquals(double, double) without a delta compares as Double.equals does
                Printed eq = objectsEquals(ops, printer);
                yield "assertEquals".equals(name) ? eq.text() : "!(" + eq.text() + ")";
            }
            default -> {
                // assertSame: Java's ==, the same object
                Printed a = printer.printed(ops.get(0));
                Printed b = printer.printed(ops.get(1));
                String same = "crate::jrt::same(" + (a.nullable() ? a.text() + ".as_ref()" : "Some(&" + a.text() + ")")
                              + ", " + (b.nullable() ? b.text() + ".as_ref()" : "Some(&" + b.text() + ")") + ")";
                yield "assertSame".equals(name) ? same : "!" + same;
            }
        };
        return value("assert!(" + condition + tail + ")");
    }

    private static Printed objectsEquals(List<Expression> args, RustBodyPrinter printer) {
        ParameterizedType type = args.get(0).parameterizedType();
        Printed a = printer.printed(args.get(0));
        Printed b = printer.printed(args.get(1));
        boolean sharedEquals = RustShared.current().isShared(type) && !RustBodyPrinter.equalsIsIdentity(type);
        if (!a.nullable() && !b.nullable()) {
            if (sharedEquals) {
                return value("crate::jrt::Shared::equals(" + RustBodyPrinter.adapt(a, Held.SHARED) + ", "
                             + RustBodyPrinter.adapt(b, Held.SHARED) + ")");
            }
            return value(a.text() + " == " + b.text());
        }
        if (RustTypes.isString(type)) {
            // Option<&str> on both sides: an Option<String>, an Option<&String> and an Option<&str> alike
            return value(optionalStr(a) + " == " + optionalStr(b));
        }
        String oa = printer.optionalReference(a);
        String ob = printer.optionalReference(b);
        return value(sharedEquals ? "crate::jrt::equals_shared(" + oa + ", " + ob + ")" : oa + " == " + ob);
    }

    private static String optionalStr(Printed p) {
        if (!p.nullable()) return p.text().startsWith("\"") ? "Some(" + p.text() + ")" : "Some(&" + paren(p.text()) + "[..])";
        return p.text() + ".as_deref()";
    }

    /** {@code list.equals(other)}: the elements pairwise, shared ones with their own equality. */
    private static Printed listEquals(String o, MethodCall mc, Expression arg, RustBodyPrinter printer) {
        ParameterizedType element = typeArgument(mc, 0);
        Printed x = printer.printed(arg);
        String other = x.nullable() ? printer.optionalReference(x) + ".unwrap()" : RustBodyPrinter.adapt(x, Held.SHARED);
        if (element != null && RustShared.current().isShared(element) && !RustBodyPrinter.equalsIsIdentity(element)) {
            return value("{ let __o = " + other + "; " + o + ".len() == __o.len() && " + o
                         + ".iter().zip(__o.iter()).all(|(__a, __b)| crate::jrt::Shared::equals(__a, __b)) }");
        }
        return value("&" + paren(o) + "[..] == &" + paren(other) + "[..]");
    }

    private static Printed map(String o, String name, List<Expression> args, RustBodyPrinter printer, MethodCall mc) {
        int n = args.size();
        return switch (name + "/" + n) {
            // a map of Object (Box<dyn Any>): Java shares the values, immutable ones in practice (fernflower's option
            // strings), and a copy of an immutable value cannot be told from it (jrt.rs's clone_any)
            // a nullable argument, after its null check: Java's NPE as a panic
            case "putAll/1" -> value(o + ".extend(" + copiedEntries(printer.receiver(args.getFirst(), false),
                    valueType(args.getFirst().parameterizedType()), typeArgument(mc, 1)) + ")");
            case "put/2" -> {
                String key = printer.ownedAs(args.get(0), typeArgument(mc, 0));
                String v = printer.ownedAs(args.get(1), typeArgument(mc, 1));
                // the value reads the map being modified (m.put(k, m.get(k) + 1)): computed before the exclusive borrow
                String root = o.replaceFirst("[.\\[(].*$", "");
                if (Pattern.compile("\\b" + Pattern.quote(root) + "\\b").matcher(v).find()) {
                    yield value("{ let v = " + v + "; " + o + ".insert(" + key + ", v) }");
                }
                yield value(o + ".insert(" + key + ", " + v + ")");
            }
            // Java's null for an absent key is Rust's None
            case "get/1" -> copyValues(mc)
                    ? RustBodyPrinter.printed(byKey(args.getFirst(), printer, k -> o + ".get(" + k + ")") + ".copied()",
                                              Held.VALUE, true)
                    : RustBodyPrinter.printed(byKey(args.getFirst(), printer, k -> o + ".get(" + k + ")"), Held.SHARED, true);
            case "containsKey/1" -> {
                String key = nullableKey(args.getFirst(), printer);
                yield value(key != null ? key + ".is_some_and(|__k| " + o + ".contains_key(__k))"
                        : o + ".contains_key(" + printer.reference(args.getFirst()) + ")");
            }
            case "remove/1" -> new Printed(byKey(args.getFirst(), printer, k -> o + ".remove(" + k + ")"), Held.VALUE, true);
            case "size/0" -> value(o + ".len() as i32");
            case "isEmpty/0" -> value(o + ".is_empty()");
            case "clear/0" -> value(o + ".clear()");
            case "keySet/0" -> value(o + ".keys()");
            case "entrySet/0" -> value(o + ".iter()");
            case "getOrDefault/2" -> getOrDefault(o, args, printer, mc);
            case "computeIfAbsent/2" -> RustBodyPrinter.printed(o + ".entry(" + printer.ownedText(args.get(0))
                    + ").or_insert_with_key(" + printer.text(args.get(1)) + ")", Held.EXCLUSIVE, false);
            case "putIfAbsent/2" -> value("{ " + o + ".entry(" + printer.ownedText(args.get(0)) + ").or_insert("
                                          + printer.ownedText(args.get(1)) + "); }");
            case "merge/3" -> copyValues(mc)
                    ? value("{ let v = " + printer.text(args.get(1)) + "; " + o + ".entry(" + printer.ownedText(args.get(0))
                            + ").and_modify(|e| *e = (" + printer.text(args.get(2)) + ")(*e, v)).or_insert(v); }")
                    : null;
            case "forEach/1" -> value(o + (changesElement(args.getFirst(), printer) ? ".iter_mut()" : ".iter()")
                                      + ".for_each(" + printer.tupleLambda(args.getFirst()) + ")");
            case "values/0" -> value(o + ".values()");
            default -> null;
        };
    }

    /**
     * A collection's bulk operations against another collection: {@code retain} keeps the elements the other one
     * contains, or does not ({@code removeAll}); {@code containsAll} asks each of the other's. The other is borrowed
     * for the call. Java's boolean result (whether the collection changed) is not computed.
     */
    private static Printed bulk(String o, String name, List<Expression> args, RustBodyPrinter printer) {
        String other = printer.text(args.getFirst());
        return switch (name) {
            case "removeAll" -> value("{ let __c = &" + other + "; " + o + ".retain(|__e| !__c.contains(__e)); }");
            case "retainAll" -> value("{ let __c = &" + other + "; " + o + ".retain(|__e| __c.contains(__e)); }");
            default -> value(other + ".iter().all(|__e| " + o + ".contains(__e))");
        };
    }

    private static Printed set(String o, String name, List<Expression> args, RustBodyPrinter printer,
                               ParameterizedType element) {
        int n = args.size();
        return switch (name + "/" + n) {
            case "forEach/1" -> value(o + ".iter().for_each(" + printer.text(args.getFirst()) + ")");
            case "addAll/1" -> value(o + ".extend(" + printer.text(args.getFirst()) + ".iter().cloned())");
            case "removeAll/1", "retainAll/1", "containsAll/1" -> bulk(o, name, args, printer);
            // a set's elements are not Options: a nullable value is unwrapped, as a list's add does
            case "add/1" -> value(o + ".insert(" + printer.ownedAs(args.getFirst(), element) + ")");
            // a nullable element: a set holds no null, so contains(null) and remove(null) are false
            case "contains/1" -> value(test(args.getFirst(), printer, k -> o + ".contains(" + k + ")"));
            case "remove/1" -> value(test(args.getFirst(), printer, k -> o + ".remove(" + k + ")"));
            case "size/0" -> value(o + ".len() as i32");
            case "isEmpty/0" -> value(o + ".is_empty()");
            case "clear/0" -> value(o + ".clear()");
            default -> null;
        };
    }

    private static Printed deque(String o, String name, List<Expression> args, RustBodyPrinter printer) {
        int n = args.size();
        return switch (name + "/" + n) {
            case "add/1", "addLast/1", "offer/1", "offerLast/1" -> value(o + ".push_back(" + printer.ownedText(args.getFirst()) + ")");
            case "addFirst/1", "push/1", "offerFirst/1" -> value(o + ".push_front(" + printer.ownedText(args.getFirst()) + ")");
            case "poll/0", "pollFirst/0", "pop/0", "removeFirst/0" -> new Printed(o + ".pop_front()", Held.VALUE, true);
            case "pollLast/0", "removeLast/0" -> new Printed(o + ".pop_back()", Held.VALUE, true);
            case "peek/0", "peekFirst/0" -> new Printed(o + ".front()", Held.SHARED, true);
            case "size/0" -> value(o + ".len() as i32");
            case "isEmpty/0" -> value(o + ".is_empty()");
            default -> null;
        };
    }

    /** maddi's {@code SetOnce}: an {@code Option}, set by its {@code @Mark}, read by its {@code @Only(after)}. */
    private static Printed setOnce(String o, String name, List<Expression> args, RustBodyPrinter printer) {
        return switch (name + "/" + args.size()) {
            case "set/1" -> value(o + " = Some(" + printer.ownedText(args.getFirst()) + ")");
            case "get/0", "get/1" -> RustBodyPrinter.printed(o + ".as_ref().unwrap()", Held.SHARED, false);
            case "isSet/0" -> value(o + ".is_some()");
            default -> null;
        };
    }

    private static Printed option(String o, String name, List<Expression> args, RustBodyPrinter printer, Held held) {
        int n = args.size();
        // a borrowed or stored Option is not taken: its closures see a reference to the value
        String r = held == Held.VALUE ? o : o + ".as_ref()";
        String owned = held == Held.VALUE ? o : o + ".clone()";
        return switch (name + "/" + n) {
            case "isPresent/0" -> value(o + ".is_some()");
            case "isEmpty/0" -> value(o + ".is_none()");
            case "get/0", "orElseThrow/0", "getAsInt/0", "getAsLong/0", "getAsDouble/0" -> value(o + ".unwrap()");
            // the content or the default, owned: a borrowed or stored Option is copied rather than moved out of
            case "orElse/1" -> value(owned + ".unwrap_or(" + printer.copiedText(args.getFirst()) + ")");
            case "orElseGet/1" -> value(owned + ".unwrap_or_else(" + printer.copiedSupplier(args.getFirst()) + ")");
            case "orElseThrow/1" -> value(o + ".unwrap()");
            case "map/1" -> {
                Printed f = printer.optionalMapper(args.getFirst());
                yield new Printed(r + (f.nullable() ? ".and_then(" : ".map(") + f.text() + ")", Held.VALUE, true);
            }
            case "filter/1" -> new Printed(r + ".filter(" + printer.text(args.getFirst()) + ")", Held.VALUE, true);
            case "ifPresent/1" -> value(o + (changesElement(args.getFirst(), printer) ? ".iter_mut()" : ".iter()")
                                        + ".for_each(" + printer.text(args.getFirst()) + ")");
            default -> null;
        };
    }

    private static ParameterizedType typeArgument(MethodCall mc, int i) {
        List<ParameterizedType> ps = mc.object().parameterizedType().parameters();
        return i < ps.size() ? ps.get(i) : null;
    }

    /** A map whose values are copied out: {@code get} gives an {@code Option<V>}, not an {@code Option<&V>}. */
    private static boolean copyValues(MethodCall mc) {
        List<ParameterizedType> parameters = mc.object().parameterizedType().parameters();
        return parameters.size() == 2 && RustTypes.isCopy(parameters.get(1));
    }

    /** The JDK's constants: {@code Math.PI}, {@code Integer.MAX_VALUE}, … {@code null} for another field. */
    static String constant(FieldInfo f) {
        return switch (f.owner().fullyQualifiedName() + "." + f.name()) {
            // a PrintStream held in a field or passed on (fernflower's PrintStreamLogger): jrt.rs's
            case "java.lang.System.out" -> "crate::jrt::PrintStream::stdout()";
            case "java.lang.System.err" -> "crate::jrt::PrintStream::stderr()";
            case "java.lang.Math.PI" -> "std::f64::consts::PI";
            case "java.lang.Boolean.TRUE" -> "true";
            case "java.lang.Boolean.FALSE" -> "false";
            case "java.lang.Math.E" -> "std::f64::consts::E";
            case "java.lang.Integer.MAX_VALUE" -> "i32::MAX";
            case "java.lang.Integer.MIN_VALUE" -> "i32::MIN";
            case "java.lang.Long.MAX_VALUE" -> "i64::MAX";
            case "java.lang.Long.MIN_VALUE" -> "i64::MIN";
            case "java.lang.Double.MAX_VALUE" -> "f64::MAX";
            // Java's MIN_VALUE of a float is its smallest positive value, a subnormal; MIN_NORMAL Rust's MIN_POSITIVE
            case "java.lang.Double.MIN_VALUE" -> "f64::from_bits(1)";
            case "java.lang.Double.MIN_NORMAL" -> "f64::MIN_POSITIVE";
            case "java.lang.Double.POSITIVE_INFINITY" -> "f64::INFINITY";
            case "java.lang.Double.NEGATIVE_INFINITY" -> "f64::NEG_INFINITY";
            case "java.lang.Double.NaN" -> "f64::NAN";
            case "java.lang.Float.MAX_VALUE" -> "f32::MAX";
            case "java.lang.Float.MIN_VALUE" -> "f32::from_bits(1)";
            case "java.lang.Float.MIN_NORMAL" -> "f32::MIN_POSITIVE";
            case "java.lang.Float.POSITIVE_INFINITY" -> "f32::INFINITY";
            case "java.lang.Float.NEGATIVE_INFINITY" -> "f32::NEG_INFINITY";
            case "java.lang.Float.NaN" -> "f32::NAN";
            case "java.lang.Short.MAX_VALUE" -> "i16::MAX";
            case "java.lang.Short.MIN_VALUE" -> "i16::MIN";
            case "java.lang.Byte.MAX_VALUE" -> "i8::MAX";
            case "java.lang.Byte.MIN_VALUE" -> "i8::MIN";
            case "java.lang.Character.MAX_VALUE" -> "'\\u{ffff}'";
            case "java.lang.Character.MIN_VALUE" -> "'\\0'";
            case "java.math.BigDecimal.ZERO" -> "0.0_f64";
            case "java.math.BigDecimal.ONE" -> "1.0_f64";
            case "java.math.BigDecimal.TEN" -> "10.0_f64";
            default -> null;
        };
    }

    /** A map's value type, {@code null} when it has no two type arguments. */
    private static ParameterizedType valueType(ParameterizedType map) {
        return map.parameters().size() == 2 ? map.parameters().get(1) : null;
    }

    /**
     * A map's entries, copied for a map whose values are {@code to}: a {@code Box<dyn Any>} for {@code Object}, cloned
     * by jrt.rs's clone_any, or boxed from a typed value; otherwise cloned.
     */
    private static String copiedEntries(String source, ParameterizedType from, ParameterizedType to) {
        String v;
        if (to == null || !isObject(to)) v = "v.clone()";
        else if (from != null && !isObject(from)) v = "Box::new(v.clone()) as Box<dyn std::any::Any>";
        else v = "crate::jrt::clone_any(v)";
        return source + ".iter().map(|(k, v)| (k.clone(), " + v + "))";
    }

    private static boolean isObject(ParameterizedType type) {
        return type.typeInfo() != null && type.typeInfo().isJavaLangObject() && type.arrays() == 0;
    }

    /**
     * A {@code Comparator} as the closure Rust's {@code sort_by}, {@code max_by} take: {@code |a, b| -> Ordering}.
     * {@code null} when it is not one of the shapes {@link #compare} knows.
     */
    static String comparator(Expression e, RustBodyPrinter printer) {
        String body = compare(e, printer, "a", "b");
        return body == null ? null : "|a, b| " + body;
    }

    /**
     * The {@code Ordering} of {@code a} and {@code b} under the comparator {@code e}. {@code partial_cmp} rather than
     * {@code cmp}, so that a double key compares. The key extractors are applied inline: a closure literal called
     * on the spot leaves rustc without the type of its parameter.
     */
    private static String compare(Expression e, RustBodyPrinter printer, String a, String b) {
        Expression c = CstQueries.unwrap(e);
        if (c instanceof Lambda l && l.methodInfo().parameters().size() == 2) {
            return printer.applied(l, List.of(a, b)) + ".cmp(&0)";
        }
        if (!(c instanceof MethodCall mc)) return null;
        String fqn = mc.methodInfo().typeInfo().fullyQualifiedName();
        String name = mc.methodInfo().name();
        List<Expression> args = mc.parameterExpressions();
        if (mc.methodInfo().isStatic()) {
            return switch (fqn + "." + name + "/" + args.size()) {
                case "java.util.Comparator.comparing/1", "java.util.Comparator.comparingInt/1",
                     "java.util.Comparator.comparingLong/1", "java.util.Comparator.comparingDouble/1" ->
                        byKey(args.getFirst(), printer, a, b);
                case "java.util.Map.Entry.comparingByValue/0" -> a + ".1.partial_cmp(&" + b + ".1).unwrap()";
                case "java.util.Map.Entry.comparingByKey/0" -> a + ".0.partial_cmp(&" + b + ".0).unwrap()";
                case "java.util.Comparator.naturalOrder/0" -> a + ".partial_cmp(" + b + ").unwrap()";
                case "java.util.Comparator.reverseOrder/0", "java.util.Collections.reverseOrder/0" ->
                        b + ".partial_cmp(" + a + ").unwrap()";
                default -> null;
            };
        }
        if (!"java.util.Comparator".equals(fqn) || mc.object() == null) return null;
        return switch (name + "/" + args.size()) {
            case "reversed/0" -> compare(mc.object(), printer, b, a);
            case "thenComparing/1", "thenComparingInt/1", "thenComparingLong/1", "thenComparingDouble/1" -> {
                String first = compare(mc.object(), printer, a, b);
                if (first == null) yield null;
                String next = compare(args.getFirst(), printer, a, b);
                if (next == null) next = byKey(args.getFirst(), printer, a, b);
                yield first + ".then_with(|| " + next + ")";
            }
            default -> null;
        };
    }

    private static String byKey(Expression key, RustBodyPrinter printer, String a, String b) {
        return printer.applied(key, List.of(a)) + ".partial_cmp(&" + printer.applied(key, List.of(b)) + ").unwrap()";
    }

    private static boolean stringElements(MethodCall mc) {
        List<ParameterizedType> parameters = mc.object().parameterizedType().parameters();
        return !parameters.isEmpty() && RustTypes.isString(parameters.getFirst());
    }

    /**
     * {@code System.arraycopy(src, sp, dst, dp, n)}: the slice copied over, element by element as Java does;
     * within one array, {@code copy_within}, which allows the ranges to overlap.
     */
    private static String arraycopy(List<Expression> args, RustBodyPrinter printer) {
        String src = printer.text(args.get(0));
        String sp = "(" + printer.text(args.get(1)) + ") as usize";
        String dst = printer.receiver(args.get(2), true);
        String dp = "(" + printer.text(args.get(3)) + ") as usize";
        String n = "(" + printer.text(args.get(4)) + ") as usize";
        if (src.equals(dst)) return dst + ".copy_within(" + sp + ".." + sp + " + " + n + ", " + dp + ")";
        return dst + "[" + dp + ".." + dp + " + " + n + "].clone_from_slice(&" + src + "[" + sp + ".." + sp + " + " + n
               + "])";
    }

    static Printed construct(ConstructorCall cc, RustBodyPrinter printer) {
        TypeInfo ti = cc.parameterizedType().typeInfo();
        if (ti != null && RustTypes.isEntry(ti) && cc.parameterExpressions().size() == 2) {
            List<Expression> kv = cc.parameterExpressions();
            return value("(" + printer.ownedText(kv.get(0)) + ", " + printer.ownedText(kv.get(1)) + ")");
        }
        String mapped = RustTypes.mapped(ti);
        if (mapped == null) return null;
        List<Expression> args = cc.parameterExpressions();
        if ("crate::jrt::File".equals(mapped)) {
            // new File(pathname), new File(parent, child): Rust has no overloading
            if (args.size() == 1) return value(mapped + "::new(" + pathArgument(args.getFirst(), printer) + ")");
            if (args.size() == 2) {
                return value(mapped + "::child(" + pathArgument(args.get(0), printer) + ", "
                             + pathArgument(args.get(1), printer) + ")");
            }
            return null;
        }
        if (BIT_SET.equals(mapped)) {
            // new BitSet(), new BitSet(nbits): nbits is only a capacity
            return value(args.isEmpty() ? BIT_SET + "::new()" : BIT_SET + "::with_capacity(" + printer.text(args.getFirst()) + ")");
        }
        if ("String".equals(mapped)) {
            if (args.isEmpty()) return value("String::new()");
            // new StringBuilder(arr.length): a capacity ('arr.len() as i32.to_string()' was parsed as i32.to_string())
            if (args.getFirst().parameterizedType().isInt()) {
                return value("String::with_capacity((" + printer.text(args.getFirst()) + ") as usize)");
            }
            return value(operand(printer, args.getFirst()) + ".to_string()");
        }
        if ("java.math.BigDecimal".equals(ti.fullyQualifiedName()) && args.size() == 1) {
            printer.context().message(RustPrintCode.BIGDECIMAL_AS_F64, cc, null);
            Expression a = args.getFirst();
            if (RustTypes.isString(a.parameterizedType())) return value(printer.text(a) + ".parse::<f64>().unwrap()");
            return value("(" + printer.text(a) + " as f64)");
        }
        if ("Option".equals(mapped)) return value("None");
        // new EnumMap<>(Kind.class): the class only names the key type
        boolean keyClass = "java.util.EnumMap".equals(ti.fullyQualifiedName()) && args.size() == 1
                           && args.getFirst().parameterizedType().typeInfo() != null
                           && "java.lang.Class".equals(args.getFirst().parameterizedType().typeInfo().fullyQualifiedName());
        if (args.isEmpty() || keyClass || args.getFirst().parameterizedType().isPrimitiveExcludingVoid()) {
            // new ArrayList<>(), new ArrayList<>(capacity)
            RustTypes.owned(cc.parameterizedType(), printer.context(), cc); // registers the 'use'
            return value(mapped + "::new()");
        }
        // a copy constructor: new ArrayList<>(other); from another kind of collection, or a map's keys or values,
        // the elements are collected
        Expression source = args.getFirst();
        // a nullable source: Java's NPE as a panic
        String text = printer.receiver(source, false);
        TypeInfo sourceType = source.parameterizedType().typeInfo();
        boolean sameKind = sourceType != null && mapped.equals(RustTypes.mapped(sourceType));
        // into a map of Object: each value a Box<dyn Any>, boxed from a typed one (new HashMap<String, Object>(DEFAULTS)
        // of a Map<String, String>), which a Box<dyn Any> has no clone() for either
        ParameterizedType toValue = cc.parameterizedType().parameters().size() == 2
                                    && (mapped.endsWith("HashMap") || mapped.endsWith("BTreeMap"))
                ? cc.parameterizedType().parameters().get(1) : null;
        if (toValue != null && isObject(toValue)) {
            return value(copiedEntries(text, valueType(source.parameterizedType()), toValue) + ".collect::<"
                         + RustTypes.owned(cc.parameterizedType(), printer.context(), cc) + ">()");
        }
        if (sameKind) return value(printer.movable(source) ? text : text + ".clone()");
        boolean iterator = text.endsWith(".keys()") || text.endsWith(".values()");
        // the collection named: a collect() whose result is used on the spot ('.len()') has no type to infer
        String into = RustTypes.owned(cc.parameterizedType(), printer.context(), cc);
        return value(text + (iterator ? "" : ".iter()") + ".cloned().collect::<" + into + ">()");
    }

    private static Printed value(String text) {
        return RustBodyPrinter.printed(text, Held.VALUE, false);
    }

    private static Printed same(String text) {
        return RustBodyPrinter.printed(text, Held.VALUE, false);
    }

    private static String operand(RustBodyPrinter printer, Expression e) {
        String text = printer.text(e);
        return text.chars().allMatch(c -> Character.isLetterOrDigit(c) || c == '_' || c == '.') ? text : "(" + text + ")";
    }
}
