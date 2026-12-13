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

package io.codelaser.maddi.cst.print.csharp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.print.translate.PrintMessage;

/**
 * The library mappings besides the JDK's: slf4j, Jackson, JAXB and Micrometer, a client's overrides in Java and as a
 * mapping file, and what a mapping requires of the translated project. Each test writes its samples' translations to {@code build/csharp-samples/}.
 */
public class TestJavaToCSharpLibraries extends CommonJavaToCSharp {

    /**
     * A client's mapping in front of the JDK's overrides single rules: here a UUID is a string, randomUUID()
     * Guid.NewGuid().ToString() and fromString(s) s; what it does not answer, URI, stays the JDK mapping's.
     */
    @Test
    public void libraryOverride() {
        LibraryMapping uuidAsString = new LibraryMapping() {
            @Override
            public String id() {
                return "client:uuid-as-string";
            }

            @Override
            public TypeMapping type(TypeInfo typeInfo) {
                return "java.util.UUID".equals(typeInfo.fullyQualifiedName())
                        ? new TypeMapping("string", null, false, false) : null;
            }

            @Override
            public Rule call(MethodInfo method,
                             MethodCall call) {
                if (!"java.util.UUID".equals(method.typeInfo().fullyQualifiedName())) return null;
                return switch (method.name()) {
                    case "randomUUID" -> new Rule("Guid.NewGuid().ToString()", null, List.of("System"));
                    case "fromString" -> new Rule("$1", null, List.of());
                    // a string already
                    case "toString" -> new Rule("$0", null, List.of());
                    default -> null;
                };
            }
        };
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.DEFAULT.withFirst(uuidAsString));
        String cs = translate("ValuesOverridden", TestJavaToCSharpBcl.VALUES);
        contains(cs, "internal static string Id() => Guid.NewGuid().ToString();");
        contains(cs, "internal static string Parse(string s) => s;");
        contains(cs, "internal static Uri Uri(string s) => new Uri(s, UriKind.RelativeOrAbsolute);");
    }

    @Language("java")
    private static final String ACCESSORS = """
            package org.example.accessors;
            final class Generator {
                static boolean supported() { return false; }
                Object generate(String name) { return null; }
            }
            public class Accessors {
                static String key(String name) { return name + "$Accessor"; }
                static Object accessor(String name, boolean fast) {
                    if (fast && Generator.supported()) return new Generator().generate(key(name));
                    return name;
                }
            }
            """;

    private static final String NO_GENERATOR = """
            mapping example:no-generator
            exclude org.example.accessors.Generator
            member org.example.accessors.Generator.supported/0 -> false
            member org.example.accessors.Generator.generate/1 -> JavaUnsupported.Value<{R}>("the generator") using Maddi.JavaCompat
            """;

    /**
     * A mapping leaves a program's own type out ({@code exclude}): it is not printed, and its uses go through the
     * mapping's rules as a library's do; a call that cannot work in .NET throws, with the type the call has.
     */
    @Test
    public void excludedTypes() {
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.DEFAULT
                .withFirst(CSharpMappingFile.parse(NO_GENERATOR, "no-generator.csmap")));
        String cs = translate("Accessors", ACCESSORS);
        assertFalse(cs.contains("class Generator"), cs);
        contains(cs, "if (fast && false) { return JavaUnsupported.Value<object>(\"the generator\"); }");
        contains(cs, "internal static string Key(string name) => name + \"$Accessor\";");
    }

    @Language("java")
    private static final String IN_IO_UTIL = """
            package org.example.io.util;
            public class Bytes {
                static int high(int b) { return b >> 4; }
            }
            """;

    /** A mapping decides the namespace of the program's packages ({@code namespace}): iText's io is iText.IO. */
    @Test
    public void mappedNamespace() {
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.DEFAULT.withFirst(CSharpMappingFile.parse("""
                mapping example:namespaces
                namespace org.example -> Example
                namespace org.example.io -> Example.IO
                """, "namespaces.csmap")));
        String cs = translate("MappedNamespace", IN_IO_UTIL);
        contains(cs, "namespace Example.IO.Util");
    }

    /**
     * A type named as a segment of a namespace the mapping names, iText.Layout.Hyphenation's Hyphenation: outside its
     * namespace C# finds the namespace first (CS0118), so it is written qualified, as sharpen has it.
     */
    @Test
    public void typeNamedAsNamespace() {
        compile = false; // the hyphenation type is another file
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.DEFAULT.withFirst(CSharpMappingFile.parse("""
                mapping example:namespaces
                namespace org.example.layout.renderer -> Example.Layout.Renderer
                namespace org.example.layout.hyphenation -> Example.Layout.Hyphenation
                """, "namespaces.csmap")));
        String cs = translate("TypeNamedAsNamespace", parseAll("""
                package org.example.layout.renderer;
                import org.example.layout.hyphenation.Hyphenation;
                public class TextRenderer {
                    int length(Hyphenation h) { return h.length(); }
                }
                """, """
                package org.example.layout.hyphenation;
                public class Hyphenation {
                    public int length() { return 0; }
                }
                """));
        contains(cs, "Example.Layout.Hyphenation.Hyphenation h");
    }

    /**
     * A type named as a segment of a namespace that follows its package, no mapping's: langchain4j's internal class
     * Exceptions beside the package dev.langchain4j.exception, whose namespace is Dev.Langchain4j.Exceptions (plural,
     * for System's Exception). In Dev.Langchain4j.Data, C# finds that namespace before the using's type (CS0234), so
     * the type is written qualified.
     */
    @Test
    public void typeNamedAsFollowedNamespace() {
        compile = false; // the other types are other files
        String cs = translate("TypeNamedAsFollowedNamespace", parseAll("""
                package org.example.data;
                import org.example.internal.Exceptions;
                public class Message {
                    String text(Object o) {
                        if (o == null) throw Exceptions.runtime("none");
                        return o.toString();
                    }
                }
                """, """
                package org.example.internal;
                public class Exceptions {
                    public static RuntimeException runtime(String m) { return new RuntimeException(m); }
                }
                """, """
                package org.example.exception;
                public class TimeoutError extends RuntimeException { }
                """));
        contains(cs, "throw Org.Example.Internal.Exceptions.Runtime(\"none\");");
    }

    /**
     * A map's get as the BCL's GetValueOrDefault, an extension of System.Collections.Generic, in a file that names no
     * generic type itself (iText kernel's PdfStructIdTree, whose map is its superclass's): the file imports it.
     */
    @Test
    public void getValueOrDefaultImportsGeneric() {
        compile = false; // the tree is another file
        String cs = translate("GetValueOrDefaultImportsGeneric", parseAll("""
                package org.example.tree;
                public class IdTree extends NameTree {
                    public Object byId(String id) { return items.get(id); }
                    public Object byIdOr(String id) { return items.getOrDefault(id, "none"); }
                }
                """, """
                package org.example.tree;
                import java.util.LinkedHashMap;
                public class NameTree {
                    protected LinkedHashMap<String, Object> items = new LinkedHashMap<>();
                }
                """));
        contains(cs, "items.GetValueOrDefault(id)");
        contains(cs, "using System.Collections.Generic;");
    }

    /**
     * A nested package-private type that a protected member of another file's public class names, Clipper's
     * {@code protected static Path.OutRec parseFirstLeft(Path.OutRec)} (iText kernel, CS0050, CS0051): public, and so
     * is the type it is nested in.
     */
    @Test
    public void nestedTypeOfPublicSignature() {
        compile = false; // the clipper is another file
        String cs = translate("NestedTypeOfPublicSignature", parseAll("""
                package org.example.clipper;
                class Path {
                    static class OutRec {
                        int index;
                    }
                    static class Join {
                    }
                }
                """, """
                package org.example.clipper;
                public abstract class ClipperBase {
                    protected static Path.OutRec parseFirstLeft(Path.OutRec firstLeft) { return firstLeft; }
                    Path.Join join() { return null; }
                }
                """));
        contains(cs, "public sealed class Path");
        contains(cs, "public sealed class OutRec");
        contains(cs, "internal sealed class Join");
    }

    /**
     * A dependency's type named as one of System's, iText commons's Action (a delegate there), used from another
     * namespace (iText sign's SafeCalling): C# finds Action ambiguous beside System.Action (CS0104), and the program's
     * analysis knows the module's own types only, so the dependency's type is named in full.
     */
    @Test
    public void dependencyTypeNamedAsSystemType() {
        compile = false; // the dependency's Action is another file
        List<TypeInfo> types = parseAll("""
                package org.example.validation;
                import org.example.utils.Action;
                public class SafeCalling {
                    public static void onLog(Action action, Runnable after) {
                        action.execute();
                        after.run();
                    }
                }
                """, """
                package org.example.utils;
                public class Action {
                    public void execute() {
                    }
                }
                """);
        // the program is the module: SafeCalling alone, Action is its dependency's
        String cs = translate("DependencyTypeNamedAsSystemType", List.of(types.getFirst()));
        contains(cs, "OnLog(Org.Example.Utils.Action action, Action after)");
    }

    /** The primary types of several sources, the first's first: a program of more than one file. */
    private List<TypeInfo> parseAll(String first, String... others) {
        java.util.Map<String, String> sources = new java.util.LinkedHashMap<>();
        for (String java : java.util.stream.Stream.concat(java.util.stream.Stream.of(first),
                java.util.Arrays.stream(others)).toList()) {
            String pkg = java.replaceAll("(?s)^.*?package\\s+([\\w.]+)\\s*;.*$", "$1");
            String type = java.replaceAll("(?s)^.*?(?:class|interface|record)\\s+(\\w+).*$", "$1");
            sources.put(pkg + "." + type, java);
        }
        List<TypeInfo> types = javaInspector.parse(sources, new io.codelaser.maddi.inspection.api.integration.JavaInspector
                .ParseOptions.Builder().build()).parseResult().primaryTypes().stream().toList();
        String firstName = first.replaceAll("(?s)^.*?(?:class|interface|record)\\s+(\\w+).*$", "$1");
        return java.util.stream.Stream.concat(types.stream().filter(t -> t.simpleName().equals(firstName)),
                types.stream().filter(t -> !t.simpleName().equals(firstName))).toList();
    }

    /**
     * A library type whose C# name a type of the program has, IOException, is written qualified, System.IO's:
     * where the usings bring both into scope, C# finds the name ambiguous (CS0104). The program's type is, as before.
     */
    @Test
    public void libraryNameOfTheProgram() {
        compile = false; // the program's own IOException is another file
        String cs = translate("LibraryNameOfTheProgram", parseAll("""
                package com.example.io;
                import java.io.IOException;
                public class Reader {
                    void read() throws IOException { }
                    RuntimeException fail() { return new com.example.errors.IOException(); }
                    int run() {
                        try { read(); return 0; } catch (IOException e) { return 1; }
                    }
                }
                """, """
                package com.example.errors;
                public class IOException extends RuntimeException { }
                """));
        contains(cs, "catch (System.IO.IOException e) { return 1; }");
        contains(cs, "internal Exception Fail() => new Com.Example.Errors.IOException();");
    }

    /**
     * A type of the program named as a type of System, HashCode, is written qualified outside its namespace: the
     * using of System brings both into scope (CS0104). A record that declares equals has System's HashCode.Combine for its hash.
     */
    @Test
    public void systemNameOfTheProgram() {
        compile = false; // the program's own HashCode is another file
        String cs = translate("SystemNameOfTheProgram", parseAll("""
                package com.example.geom;
                import com.example.hash.HashCode;
                public record Spot(int x, int y) {
                    int hash() { HashCode h = new HashCode(); return h.append(x).append(y).hashCode(); }
                    @Override public boolean equals(Object o) { return o instanceof Spot s && s.x == x; }
                }
                """, """
                package com.example.hash;
                public final class HashCode {
                    private int value = 17;
                    public HashCode append(int i) { value = value * 31 + i; return this; }
                    @Override public int hashCode() { return value; }
                }
                """));
        contains(cs, "new Com.Example.Hash.HashCode()");
        contains(cs, "System.HashCode.Combine(");
    }

    /**
     * An override of Throwable's getMessage() is C#'s property Message, whatever the accessor policy: a method
     * GetMessage() overrides nothing (CS0115). super.getMessage() is base.Message, a call of the override's the
     * property.
     */
    @Test
    public void messageProperty() {
        for (CSharpProgram.Accessors accessors : CSharpProgram.Accessors.values()) {
            policy = CSharpProgram.Policy.DEFAULT.withAccessors(accessors);
            // each policy its own package: a type is parsed once
            String cs = translate("MessageProperty" + accessors, """
                    package com.example.errors.%s;
                    public class Failure extends RuntimeException {
                        private final String detail;
                        public Failure(String message, String detail) { super(message); this.detail = detail; }
                        @Override
                        public String getMessage() {
                            if (detail == null) return super.getMessage();
                            return super.getMessage() + ": " + detail;
                        }
                        static String describe(Failure f) { return f.getMessage(); }
                    }
                    """.formatted(accessors.name().toLowerCase()));
            contains(cs, "public override string Message { get {");
            contains(cs, "if (detail == null) { return base.Message; }");
            contains(cs, "internal static string Describe(Failure f) => f.Message;");
        }
    }

    /** A RandomAccessFile is a FileStream, its file pointer the Position; "r" opens to read. */
    @Test
    public void randomAccessFile() {
        String cs = translate("RandomAccessFile", """
                package com.example.io;
                import java.io.IOException;
                import java.io.RandomAccessFile;
                public class Source {
                    static int at(String path, long position) throws IOException {
                        RandomAccessFile raf = new RandomAccessFile(path, "r");
                        try {
                            if (raf.getFilePointer() != position) raf.seek(position);
                            byte[] bytes = new byte[4];
                            raf.read(bytes, 0, bytes.length);
                            return position < raf.length() ? raf.read() : -1;
                        } finally {
                            raf.close();
                        }
                    }
                }
                """);
        contains(cs, "var raf = JavaStreams.RandomAccessFile(path, \"r\");");
        contains(cs, "if (raf.Position != position) { raf.Position = position; }");
        contains(cs, "return position < raf.Length ? raf.ReadByte() : -1;");
    }

    /** An InflaterInputStream reads zlib's format: a ZLibStream that decompresses. */
    @Test
    public void inflater() {
        String cs = translate("Inflater", """
                package com.example.io;
                import java.io.IOException;
                import java.io.InputStream;
                import java.util.zip.InflaterInputStream;
                public class Unzip {
                    static int first(InputStream in) throws IOException {
                        InflaterInputStream zip = new InflaterInputStream(in);
                        byte[] buffer = new byte[16];
                        int n = zip.read(buffer, 0, buffer.length);
                        return n > 0 ? buffer[0] : zip.read();
                    }
                }
                """);
        contains(cs, "var zip = new ZLibStream(@in, CompressionMode.Decompress);");
    }

    /** A method under a mapping's condition is printed between #if and #endif; its overloads are not. */
    @Test
    public void conditionalMethod() {
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.DEFAULT.withFirst(CSharpMappingFile.parse("""
                mapping example:condition
                condition com.example.img.Images.create(String,int) -> !NETSTANDARD2_0
                """, "condition.csmap")));
        String cs = translate("ConditionalMethod", """
                package com.example.img;
                public class Images {
                    public static int create(String name) { return name.length(); }
                    public static int create(String name, int scale) { return name.length() * scale; }
                }
                """);
        contains(cs, "    public static int Create(string name) => name.Length;\n");
        contains(cs, "#if !NETSTANDARD2_0\n    public static int Create(string name, int scale) => name.Length * scale;\n#endif");
    }

    /** A method a mapping removes is not printed, any overload of it. */
    @Test
    public void removedMethod() {
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.DEFAULT.withFirst(CSharpMappingFile.parse("""
                mapping example:remove
                remove com.example.io.Reader.readUTF
                """, "remove.csmap")));
        String cs = translate("RemovedMethod", """
                package com.example.io;
                public class Reader {
                    public String readUTF() { return ""; }
                    public String readUTF(int n) { return ""; }
                    public int read() { return 0; }
                }
                """);
        contains(cs, "public int Read() => 0;");
        assertFalse(cs.contains("ReadUTF"), cs);
    }

    /**
     * remove of one overload, a constructor's, by its signature; and a removed method whose calls a member rule writes
     * (sharpen's removeMethod with mapMethod: PdfSoundAnnotation.correctWavFile is JavaUtil.CorrectWavFile).
     */
    @Test
    public void removedOverloadAndCall() {
        compile = false; // Util is the mapping's
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.DEFAULT.withFirst(CSharpMappingFile.parse("""
                mapping example:removeOverload
                remove com.example.colors.Rgb.new(Shade)
                remove com.example.colors.Rgb.fix
                member com.example.colors.Rgb.fix/1 -> Util.Fix($1) using Com.Example.Utils
                """, "removeOverload.csmap")));
        String cs = translate("RemovedOverloadAndCall", """
                package com.example.colors;
                public class Rgb {
                    public static class Shade { int r; }
                    private final int r;
                    public Rgb(int r) { this.r = fix(r); }
                    public Rgb(Shade shade) { this(shade.r); }
                    private static int fix(int r) { return r & 255; }
                }
                """);
        contains(cs, "public Rgb(int r) { this.r = Util.Fix(r); }");
        contains(cs, "using Com.Example.Utils;");
        assertFalse(cs.contains("Shade shade"), cs);
        assertFalse(cs.contains("int Fix("), cs);
    }

    /** A type a mapping renames is declared and used under its new name, in its own namespace. */
    @Test
    public void renamedType() {
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.DEFAULT.withFirst(CSharpMappingFile.parse("""
                mapping example:rename
                rename com.example.asn1.Codec.IASN1Set -> IAsn1Set
                """, "rename.csmap")));
        String cs = translate("RenamedType", """
                package com.example.asn1;
                public class Codec {
                    public interface IASN1Set { int size(); boolean isEmpty(); }
                    public static int count(IASN1Set set) { return set.size(); }
                }
                """);
        contains(cs, "public interface IAsn1Set {");
        contains(cs, "public static int Count(IAsn1Set set) => set.Size();");
        assertFalse(cs.contains("IASN1Set"), cs);
    }

    /**
     * A type of the program named as the type a mapping's member template starts with, which its using brings in
     * (iText's jsoup StringUtil and sharpen's {@code iText.Commons.Utils.StringUtil.ReplaceAll}): qualified, C# would
     * find the name ambiguous.
     */
    @Test
    public void memberTemplateTypeAmbiguous() {
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.DEFAULT.withFirst(CSharpMappingFile.parse("""
                mapping example:util
                member java.lang.String.replaceAll -> StringUtil.ReplaceAll($0, $*) using Example.Utils
                """, "util.csmap")));
        compile = false; // Example.Utils is the mapping's, not here
        String cs = translate("Ambiguous", parseAll("""
                package com.example.select;
                import com.example.internal.StringUtil;
                public class Query {
                    String q(String s) { return StringUtil.borrow().append(s.replaceAll("a", "b")).toString(); }
                }
                """, """
                package com.example.internal;
                public final class StringUtil {
                    private StringUtil() { }
                    public static StringBuilder borrow() { return new StringBuilder(); }
                }
                """));
        contains(cs, "Com.Example.Internal.StringUtil.Borrow()");
        // and the template's, as both are in scope
        contains(cs, "Example.Utils.StringUtil.ReplaceAll(s,");
    }

    /**
     * A left-out type of the program, written as hand-written C# (pascal ... using), whose name hand-written C# in
     * another namespace has too (name ... using): qualified, as C# would find it ambiguous where both usings are in
     * scope (jsoup's StringUtil and iText.Commons.Utils').
     */
    @Test
    public void handWrittenNameAmbiguous() {
        compile = false; // the hand-written C# is not here
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.DEFAULT.withFirst(CSharpMappingFile.parse("""
                mapping example:handwritten
                exclude com.example.internal.StringUtil
                pascal com.example.internal.StringUtil -> StringUtil using Example.Internal
                name StringUtil using Example.Utils
                """, "handwritten.csmap")));
        String cs = translate("HandWritten", parseAll("""
                package com.example.select;
                import com.example.internal.StringUtil;
                public class Query {
                    String q(String s) { return StringUtil.borrow().append(s).toString(); }
                }
                """, """
                package com.example.internal;
                public final class StringUtil {
                    private StringUtil() { }
                    public static StringBuilder borrow() { return new StringBuilder(); }
                }
                """));
        contains(cs, "Example.Internal.StringUtil.Borrow()");
    }

    /**
     * A left-out type, written by its rule, named in a type with a method of that name (jsoup's Element.attributes()
     * and its hand-written Attributes): qualified, as C# finds the method first (CS0119).
     */
    @Test
    public void mappedTypeHiddenByMember() {
        compile = false; // the hand-written C# is not here
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.DEFAULT.withFirst(CSharpMappingFile.parse("""
                mapping example:hidden
                exclude com.example.nodes.Attributes
                pascal com.example.nodes.Attributes -> Attributes using Example.Nodes
                """, "hidden.csmap")));
        String cs = translate("Hidden", parseAll("""
                package com.example.el;
                import com.example.nodes.Attributes;
                public class Element {
                    private static final String BASE = Attributes.internalKey("baseUri");
                    private Attributes attributes;
                    public Attributes attributes(boolean create) { return attributes; }
                }
                """, """
                package com.example.nodes;
                public class Attributes {
                    public static String internalKey(String key) { return "/" + key; }
                }
                """));
        contains(cs, "Example.Nodes.Attributes.InternalKey(\"baseUri\")");
    }

    /**
     * A functional interface whose one implementation a mapping leaves out stays an interface: the left-out type's
     * counterpart implements it (iText's hand-written BouncyCastleDigest and IExternalDigest), as no delegate can be.
     */
    @Test
    public void interfaceOfLeftOutImplementation() {
        compile = false; // the hand-written C# is not here
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.DEFAULT.withFirst(CSharpMappingFile.parse("""
                mapping example:digest
                exclude com.example.sig.BouncyDigest
                pascal com.example.sig.BouncyDigest -> BouncyDigest using Com.Example.Sig
                """, "digest.csmap")));
        String cs = translate("Digests", parseAll("""
                package com.example.sig;
                public interface ExternalDigest {
                    String digest(String algorithm);
                }
                """, """
                package com.example.sig;
                public class BouncyDigest implements ExternalDigest {
                    public String digest(String algorithm) { return algorithm; }
                }
                """, """
                package com.example.sig;
                public class Signer {
                    static ExternalDigest standard() { return new BouncyDigest(); }
                }
                """));
        contains(cs, "interface IExternalDigest");
        assertFalse(cs.contains("delegate"), cs);
    }

    /**
     * A static nested type a mapping hoists (sharpen's mapType of Document.OutputSettings to a namespace-level name):
     * declared beside its primary type, used by its new name everywhere, while a method of the enclosing type may have
     * the nested type's name; a nested type renamed in its enclosing type stays there.
     */
    @Test
    public void hoistedType() {
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.DEFAULT.withFirst(CSharpMappingFile.parse("""
                mapping example:hoist
                hoist com.example.nodes.Document.OutputSettings -> OutputSettings
                hoist com.example.nodes.Document.OutputSettings.Syntax -> Syntax
                rename com.example.nodes.Document.Matches -> MatchesElement
                """, "hoist.csmap")));
        String cs = translate("Hoisted", """
                package com.example.nodes;
                public class Document {
                    public static class OutputSettings {
                        public enum Syntax { html, xml }
                        private Syntax kind = Syntax.html;
                        public Syntax syntax() { return kind; }
                        public OutputSettings syntax(Syntax s) { kind = s; return this; }
                    }
                    public static class Matches { boolean matches(String s) { return s.isEmpty(); } }
                    private OutputSettings settings = new OutputSettings();
                    public OutputSettings outputSettings() { return settings; }
                    public boolean xml() { return settings.syntax() == OutputSettings.Syntax.xml; }
                    public boolean empty() { return new Matches().matches(""); }
                }
                """);
        contains(cs, "public sealed class OutputSettings {");
        contains(cs, "public enum Syntax {");
        contains(cs, "public OutputSettings outputSettings()");
        contains(cs, "== Syntax.Xml");
        contains(cs, "public sealed class MatchesElement {");
        assertFalse(cs.contains("Document.OutputSettings"), cs);
        assertFalse(cs.contains("OutputSettings.Syntax"), cs);
    }

    /**
     * A generic type renamed to the name of a non-generic one beside it (a C# front end's {@code Holder_1} for
     * {@code Holder<T>}, next to a static {@code Holder}, as Polly's {@code ResiliencePipeline}): C# tells the two
     * apart by arity, so both keep the name, declared and used, and the generic one's static member stays in it, without
     * a companion class of that name (CodeLaser/csharp#11).
     */
    @Test
    public void renamedToNameOfOtherArity() throws java.io.IOException {
        compile = false; // each file names the others: Roslyn checks the three together, below
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.DEFAULT.withFirst(CSharpMappingFile.parse("""
                mapping example:arity
                rename com.example.box.Holder_1 -> Holder
                """, "arity.csmap")));
        List<TypeInfo> types = parseAll("""
                package com.example.box;
                public class User {
                    static String use(Holder_1<String> h) { return h.self().get(); }
                    static Holder_1<String> plain() { return Holder.of("x"); }
                }
                """, """
                package com.example.box;
                public class Holder {
                    private Holder() { }
                    public static <T> Holder_1<T> of(T t) { return new Holder_1<>(t); }
                }
                """, """
                package com.example.box;
                public class Holder_1<T> {
                    private final T t;
                    public Holder_1(T t) { this.t = t; }
                    public T get() { return t; }
                    public Holder_1<T> self() { return Holder.of(t); }
                    public int size() { return twice(1); }
                    private static int twice(int i) { return 2 * i; }
                }
                """);
        String user = translate("ArityUser", types);
        String plain = translate("ArityPlain", List.of(types.get(1), types.get(0), types.get(2)));
        String generic = translate("ArityGeneric", List.of(types.get(2), types.get(0), types.get(1)));
        String together = "namespace Com.Example.Box;\n" + java.util.stream.Stream.of(user, plain, generic)
                .map(cs -> cs.replace("namespace Com.Example.Box;\n", "")).collect(java.util.stream.Collectors.joining("\n"));
        java.nio.file.Path file = java.nio.file.Files.createDirectories(java.nio.file.Path.of("build/csharp-samples"))
                .resolve("renamedToNameOfOtherArity-Together.cs");
        java.nio.file.Files.writeString(file, together);
        List<CSharpCheck.Diagnostic> errors = CSharpCheck.instance().check(file, policy).stream()
                .filter(d -> !"N".equals(d.kind())).toList();
        assertTrue(errors.isEmpty(), () -> errors + "\n--- in ---\n" + together);
        contains(plain, "static class Holder {");
        contains(generic, "class Holder<T> {");
        contains(generic, "public Holder<T> Self() => Holder.Of(Get);");
        contains(user, "Use(Holder<string> h)");
        contains(user, "Holder<string> Plain() => Holder.Of(\"x\");");
        // its static member stays in it: a companion class would be a second Holder (CS0101, Polly's PredicateBuilder)
        contains(generic, "private static int Twice(int i)");
        assertFalse(generic.contains("static class Holder"), generic);
    }

    /**
     * A method that keeps some of its parameters (sharpen's mapMethodParametersOrder), declared and called with them;
     * a field left out (removeField), with its assignments.
     */
    @Test
    public void keptParametersRemovedField() {
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.DEFAULT.withFirst(CSharpMappingFile.parse("""
                mapping example:parameters
                parameters com.example.crypto.Reader.new(String,Object,int) -> 1, 3
                parameters com.example.crypto.Reader.open -> 2, 1
                remove com.example.crypto.Reader.process
                """, "parameters.csmap")));
        String cs = translate("KeptParameters", """
                package com.example.crypto;
                public class Reader {
                    private final String key;
                    private Object process;
                    private int n;
                    public Reader(String key, Object process, int n) {
                        this.key = key;
                        this.process = process;
                        this.n = n;
                    }
                    public Reader(String key) { this(key, null, 1); }
                    static String open(String a, int b) { return a + b; }
                    String use() { return open(key, n); }
                    public static class Strict extends Reader {
                        public Strict(String key, Object process, int n) { super(key, process, n); }
                    }
                    static Reader make() { return new Strict("k", null, 2); }
                }
                """);
        contains(cs, "public Reader(string key, int n) {");
        contains(cs, "public Reader(string key) : this(key, 1) { }");
        contains(cs, "internal static string Open(int b, string a) => a + b;");
        contains(cs, "internal string Use() => Open(n, key);");
        // a subclass's constructor with the same parameters keeps the same ones
        contains(cs, "public Strict(string key, int n) : base(key, n) { }");
        contains(cs, "internal static Reader Make() => new Strict(\"k\", 2);");
        assertFalse(cs.contains("process"), cs);
    }

    /** A rule for a subtype's receivers ({@code ?receiverSubtype=}): other receivers keep the next rule. */
    @Test
    public void receiverSubtype() {
        compile = false; // Example.IO is the project's hand-written C#
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.DEFAULT.withFirst(CSharpMappingFile.parse("""
                mapping example:subtype
                exclude com.example.io.Buffer
                pascal com.example.io.Buffer -> Buffer using Example.IO
                member java.io.ByteArrayOutputStream.reset/0 ?receiverSubtype=com.example.io.Buffer -> $0.SetLength(0)
                """, "subtype.csmap")));
        String cs = translate("ReceiverSubtype", parseAll("""
                package com.example.app;
                import com.example.io.Buffer;
                public class User {
                    void clear(Buffer b, java.io.ByteArrayOutputStream o) { b.reset(); o.reset(); }
                }
                """, """
                package com.example.io;
                public class Buffer extends java.io.ByteArrayOutputStream { }
                """));
        contains(cs, "b.SetLength(0);");
        contains(cs, "o.Reset();");
    }

    /** A method a mapping renames, its override and its calls: getType() is no GetType() hiding object's. */
    @Test
    public void renamedMethod() {
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.DEFAULT.withFirst(CSharpMappingFile.parse("""
                mapping example:rename-method
                rename com.example.pdf.Node.getType/0 -> GetNodeType
                """, "rename-method.csmap")));
        String cs = translate("RenamedMethod", """
                package com.example.pdf;
                public class Node {
                    public byte getType() { return 0; }
                    public static class Leaf extends Node {
                        @Override public byte getType() { return 1; }
                    }
                    static boolean same(Node a, Node b) { return a.getClass() == b.getClass() && a.getType() == b.getType(); }
                }
                """);
        contains(cs, "public virtual sbyte GetNodeType() => 0;");
        contains(cs, "public override sbyte GetNodeType() => 1;");
        contains(cs, "a.GetType() == b.GetType() && a.GetNodeType() == b.GetNodeType()");
    }

    /** An interface a mapping ignores is left out of the base list, as a marker interface is. */
    @Test
    public void ignoredInterface() {
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.DEFAULT.withFirst(CSharpMappingFile.parse("""
                mapping example:ignore
                ignore java.io.DataInput
                """, "ignore.csmap")));
        String cs = translate("IgnoredInterface", """
                package com.example.io;
                public abstract class Input implements java.io.DataInput, Comparable<Input> {
                    public int compareTo(Input other) { return 0; }
                }
                """);
        contains(cs, "public abstract class Input : IComparable<Input> {");
    }

    /** Two mappings write a ByteArrayOutputStream, the compatibility library's and the project's: both qualified. */
    @Test
    public void twoLibrariesOneName() {
        compile = false; // Example.Lib is the project's hand-written C#
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.DEFAULT.withFirst(CSharpMappingFile.parse("""
                mapping example:streams
                exclude com.example.lib.Buffer
                pascal com.example.lib.Buffer -> ByteArrayOutputStream using Example.Lib
                """, "streams.csmap")));
        String cs = translate("TwoLibrariesOneName", parseAll("""
                package com.example.app;
                import com.example.lib.Buffer;
                public class User {
                    Object both(Buffer b) { return new java.io.ByteArrayOutputStream(); }
                }
                """, """
                package com.example.lib;
                public class Buffer { }
                """));
        contains(cs, "internal object Both(Example.Lib.ByteArrayOutputStream b) => new Maddi.JavaCompat.ByteArrayOutputStream();");
    }

    /** A file's second top-level type is left out with the file's own type. */
    @Test
    public void excludedFile() {
        CSharpMappingFile mapping = CSharpMappingFile.parse("""
                mapping example:file
                exclude com.example.lib.Converter
                """, "file.csmap");
        List<TypeInfo> types = parseAll("""
                package com.example.lib;
                public class Converter { int c() { return new ParseState().p(); } }
                class ParseState { int p() { return 0; } }
                """, """
                package com.example.lib;
                public class User { int n() { return 1; } }
                """);
        Map<String, Boolean> excluded = new TreeMap<>();
        types.forEach(t -> excluded.put(t.simpleName(), mapping.excludes(t)));
        assertEquals("{Converter=true, ParseState=true, User=false}", excluded.toString());
    }

    private static final String UUID_AS_STRING = """
            # a client's overrides: a UUID is a string
            mapping client:uuid-as-string
            type java.util.UUID -> string
            member java.util.UUID.randomUUID/0 -> Guid.NewGuid().ToString() using System
            member java.util.UUID.fromString/1 -> $1
            member java.util.UUID.toString/0 -> $0                 # a string already
            member java.util.Random.nextInt/1 ?receiver=java.util.Random -> $0.Next(0, $1)   # a guard
            """;

    /** The same override as a mapping file, the way a client writes it without Java; with a guarded rule. */
    @Test
    public void libraryOverrideFile() {
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.DEFAULT
                .withFirst(CSharpMappingFile.parse(UUID_AS_STRING, "uuid.csmap")));
        String cs = translate("ValuesOverriddenByFile", TestJavaToCSharpBcl.VALUES);
        contains(cs, "internal static string Id() => Guid.NewGuid().ToString();");
        contains(cs, "internal static string Parse(string s) => s;");
        contains(cs, "internal static int Roll(Random random) => random.Next(0, 6);");
    }

    @Language("java")
    private static final String BEANS = """
            package org.example.beans;
            import jakarta.xml.bind.annotation.XmlElement;
            import jakarta.xml.bind.annotation.XmlRootElement;
            @XmlRootElement
            public class Person {
                private String name;
                private int age;
                private String nick;
                public String getName() { return name; }
                public void setName(String name) { this.name = name; }
                @XmlElement(name = "years")
                public int getAge() { return age; }
                public void setAge(int age) { this.age = age; }
                public String getNick() { return nick == null ? "" : nick; }
                public void setNick(String nick) { this.nick = nick; }
                @XmlElement
                public String getGreeting() { return "hi " + name; }
            }
            """;

    /**
     * JAXB's default access binds public JavaBean properties: a plain one through its field, with its getter's
     * annotations; a property that does more, or has no field, is reported, not dropped silently.
     */
    @Test
    public void xmlProperties() {
        String cs = translate("Person", BEANS);
        contains(cs, "[XmlElement(\"name\")]");
        contains(cs, "[XmlElement(\"years\")]");
        List<String> unbound = messages.stream().filter(m -> m.code() == CSharpPrintCode.XML_UNBOUND)
                .map(PrintMessage::detail).toList();
        assertEquals(List.of(
                "getNick(): a property whose getter or setter does more than access its field",
                "getGreeting(): a property without a field of its name and type"), unbound);
    }

    @Language("java")
    private static final String MARKS = """
            package org.example.marks;
            import com.fasterxml.jackson.annotation.JsonProperty;
            public class Marks {
                @JsonProperty(required = true) public String id;
                @JsonProperty(value = "n", required = true) public String name;
                public String strip(String s) { return s.trim(); }
            }
            """;

    /**
     * A mapping file's {@code #} inside a string is no comment; an annotation's rule applies when all its guards hold
     * and the use has the elements it writes; a type mapped twice is an error.
     */
    @Test
    public void mappingFileParsing() {
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.DEFAULT.withFirst(CSharpMappingFile.parse("""
                mapping client:marks
                member java.lang.String.trim/0 -> $0.Replace(" #", "")   # a comment, not the string's #
                annotation com.fasterxml.jackson.annotation.JsonProperty ?value ?required=true -> JsonPropertyName($value) ][ JsonRequired
                annotation com.fasterxml.jackson.annotation.JsonProperty -> JsonPropertyName($value)
                annotation com.fasterxml.jackson.annotation.JsonProperty -> Marked
                """, "marks.csmap")));
        // the mapping names attributes that exist nowhere: the sample is about the parsing, not C#
        compile = false;
        String cs = translate("Marks", MARKS);
        contains(cs, "s.Replace(\" #\", \"\")");
        contains(cs, "[JsonPropertyName(\"n\")] [JsonRequired]");
        contains(cs, "[Marked]\n    public string id;");
        assertFalse(cs.contains("$value"), cs);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> CSharpMappingFile.parse("mapping x\ntype a.B -> B\ntype a.B -> C", "twice.csmap"));
        assertEquals("twice.csmap:3: a second type line for a.B", e.getMessage());
    }

    /**
     * {@code Name(*)}: the use as written, its default (positional) element first, then {@code key = value}; a use
     * without elements has no parentheses. A C# front end's library attribute, {@code [TestCase(1, ExpectedResult = 2)]}.
     */
    @Test
    public void attributeAsWritten() {
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.DEFAULT.withFirst(CSharpMappingFile.parse("""
                mapping client:marks
                annotation com.fasterxml.jackson.annotation.JsonProperty -> Prop(*)
                """, "marks.csmap")));
        compile = false;
        String cs = translate("Marks", MARKS);
        contains(cs, "[Prop(\"n\", required = true)]");
        contains(cs, "[Prop(required = true)]");
    }

    /** A mapping's packages go into the translation's project file; the JDK's compatibility library is its source. */
    @Test
    public void libraryRequirements() {
        CSharpLibraries libraries = CSharpLibraries.choose("slf4j=none,jackson=none,micrometer=none,jaxb=none").withFirst(CSharpMappingFile.parse("""
                mapping slf4j:example
                nuget Microsoft.Extensions.Logging.Abstractions 10.0.0
                type org.slf4j.Logger -> ILogger using Microsoft.Extensions.Logging
                """, "example.csmap"));
        assertEquals(List.of(
                new LibraryMapping.NuGetPackage("Microsoft.Extensions.Logging.Abstractions", "10.0.0")),
                libraries.requirements().packages());
        assertEquals(List.of(CSharpCompat.FILE_NAME, CSharpCompat.UNICODE_SCRIPT_FILE_NAME),
                libraries.requirements().sources().stream().map(LibraryMapping.Source::fileName).toList());
        String project = libraries.projectFile("net10.0", false);
        contains(project, "<PackageReference Include=\"Microsoft.Extensions.Logging.Abstractions\" Version=\"10.0.0\" />");
        contains(project, "<!-- generated by maddi's Java -> C# translation; libraries: slf4j:example,jdk -->");
    }

    @Language("java")
    private static final String METRICS = """
            package org.example.metrics;
            import io.micrometer.core.instrument.Counter;
            import io.micrometer.core.instrument.Gauge;
            import io.micrometer.core.instrument.Metrics;
            import io.micrometer.core.instrument.Tags;
            import java.util.concurrent.atomic.AtomicInteger;
            public class Meters {
                private final AtomicInteger size = new AtomicInteger();
                private final Counter calls = Metrics.counter("calls", "kind", "test");
                void register(String name) {
                    Metrics.gauge("size", Tags.of("name", name), size, AtomicInteger::get);
                    calls.increment();
                }
                double read(String name) {
                    Gauge g = Metrics.globalRegistry.find("size").tags(Tags.of("name", name)).gauge();
                    return g == null ? 0 : g.value();
                }
            }
            """;

    /**
     * Micrometer is System.Diagnostics.Metrics through the compatibility library's registry, JavaMetrics, which the
     * default libraries bring along as a source.
     */
    @Test
    public void metrics() {
        String cs = translate("Meters", METRICS);
        contains(cs, "using Maddi.JavaCompat;");
        contains(cs, "private readonly JavaCounter calls = JavaMetrics.Counter(\"calls\", \"kind\", \"test\");");
        contains(cs, "JavaMetrics.Gauge(\"size\", JavaTags.Of(\"name\", name), size, (AtomicInteger p0) => p0.Get());");
        contains(cs, "calls.Increment();");
        contains(cs, "JavaGauge g = JavaMetrics.GlobalRegistry.Find(\"size\").Tags(JavaTags.Of(\"name\", name)).Gauge();");
        contains(cs, "return g == null ? 0 : g.Value();");
        assertTrue(CSharpLibraries.DEFAULT.requirements().sources().stream()
                .anyMatch(source -> "JavaMetrics.cs".equals(source.fileName())));
    }

    @Language("java")
    private static final String LOGGING = """
            package org.example.logging;
            import org.slf4j.Logger;
            import org.slf4j.LoggerFactory;
            public class Worker {
                private static final Logger LOG = LoggerFactory.getLogger(Worker.class);
                void work(String output, int count, Exception e) {
                    LOG.debug("LLM output: {}", output);
                    LOG.warn("{} of {} failed {", count, output.length());
                    LOG.error("Ignored error", e);
                    LOG.warn("Failed {}", output, e);
                    if (LOG.isDebugEnabled()) LOG.info("done");
                }
            }
            """;

    /**
     * slf4j as Microsoft.Extensions.Logging, the default: a message's {} holes are named after their arguments, a
     * trailing exception is the first argument; as Serilog, the option.
     */
    @Test
    public void logging() {
        String cs = translate("Worker", LOGGING);
        contains(cs, "private static readonly ILogger LOG = JavaLogging.GetLogger(typeof(Worker));");
        contains(cs, "LOG.LogDebug(\"LLM output: {Output}\", output);");
        contains(cs, "LOG.LogWarning(\"{Count} of {Length} failed {{\", count, output.Length);");
        contains(cs, "LOG.LogError(e, \"Ignored error\");");
        contains(cs, "LOG.LogWarning(e, \"Failed {Output}\", output);");
        contains(cs, "if (LOG.IsEnabled(LogLevel.Debug)) { LOG.LogInformation(\"done\"); }");
    }

    @Test
    public void loggingSerilog() {
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.choose("slf4j=serilog"));
        String serilog = translate("WorkerSerilog", LOGGING);
        contains(serilog, "using Serilog;");
        contains(serilog, "private static readonly ILogger LOG = Log.ForContext(typeof(Worker));");
        contains(serilog, "LOG.Warning(e, \"Failed {Output}\", output);");
        contains(serilog, "if (LOG.IsEnabled(LogEventLevel.Debug)) { LOG.Information(\"done\"); }");
    }

    @Language("java")
    private static final String JSON = """
            package org.example.json;
            import com.fasterxml.jackson.annotation.JsonInclude;
            import com.fasterxml.jackson.annotation.JsonProperty;
            import com.fasterxml.jackson.annotation.JsonSubTypes;
            import com.fasterxml.jackson.annotation.JsonTypeInfo;
            import com.fasterxml.jackson.core.JsonProcessingException;
            import com.fasterxml.jackson.databind.JsonNode;
            import com.fasterxml.jackson.databind.ObjectMapper;
            public class Codec {
                @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
                @JsonSubTypes({@JsonSubTypes.Type(value = Text.class, name = "text"),
                               @JsonSubTypes.Type(value = Image.class, name = "image")})
                public static abstract class Content { }
                @JsonInclude(JsonInclude.Include.NON_NULL)
                public static class Text extends Content { @JsonProperty("body") public String text; }
                public static class Image extends Content { }
                private final ObjectMapper mapper = new ObjectMapper();
                Content read(String json) throws JsonProcessingException { return mapper.readValue(json, Content.class); }
                String write(Content c) throws JsonProcessingException { return mapper.writeValueAsString(c); }
                int year(JsonNode node) { return node.isObject() ? node.get("year").asInt() : 0; }
            }
            """;

    /** Jackson as System.Text.Json, the default; as Json.NET, the option. */
    @Test
    public void json() {
        String cs = translate("Codec", JSON);
        contains(cs, "[JsonPolymorphic(TypeDiscriminatorPropertyName = \"type\")]");
        contains(cs, "[JsonDerivedType(typeof(Text), \"text\")] [JsonDerivedType(typeof(Image), \"image\")]");
        contains(cs, "[JsonPropertyName(\"body\")]");
        contains(cs, "private readonly JsonSerializerOptions mapper = new JsonSerializerOptions();");
        contains(cs, "JsonSerializer.Deserialize<Content>(json, mapper)");
        contains(cs, "JsonSerializer.Serialize(c, mapper)");
        contains(cs, "(node is JsonObject) ? node[\"year\"].GetValue<int>() : 0");
        contains(cs, "public sealed class Text : Content {");
    }

    @Language("java")
    private static final String XML = """
            package org.example.xml;
            import jakarta.xml.bind.JAXBContext;
            import jakarta.xml.bind.annotation.*;
            import jakarta.xml.bind.annotation.adapters.XmlAdapter;
            import jakarta.xml.bind.annotation.adapters.XmlJavaTypeAdapter;
            import java.util.HashMap;
            import java.util.List;
            import java.util.Map;
            import java.util.Set;
            public class Settings {
                public enum Mode { FAST, SAFE }
                public interface Phase { }
                public static class Search implements Phase { }
                public static class Heuristic implements Phase { }
                @XmlType(namespace = "urn:example")
                public static class Adapted { @XmlElement(name = "property") private List<Entry> entries; }
                @XmlType(namespace = "urn:example")
                public static class Entry { @XmlAttribute private String name; @XmlAttribute private String value; }
                public static class MapAdapter extends XmlAdapter<Adapted, Map<String, String>> {
                    @Override public Map<String, String> unmarshal(Adapted a) { return new HashMap<>(); }
                    @Override public Adapted marshal(Map<String, String> m) { return m == null ? null : new Adapted(); }
                }
                @XmlRootElement(name = "solver", namespace = "urn:example")
                @XmlType(name = "solverConfig", namespace = "urn:example",
                         propOrder = {"mode", "count", "classes", "phases", "properties", "wrapped", "tags"})
                @XmlAccessorType(XmlAccessType.FIELD)
                public static class Solver {
                    @XmlTransient private Object clock;
                    @XmlAttribute private String id;
                    private Mode mode;
                    private Integer count;
                    @XmlElement(name = "entityClass") private List<String> classes;
                    @XmlElements({@XmlElement(name = "search", type = Search.class),
                                  @XmlElement(name = "heuristic", type = Heuristic.class)})
                    private List<Phase> phases;
                    @XmlJavaTypeAdapter(MapAdapter.class) private Map<String, String> properties;
                    @XmlElementWrapper(name = "wraps") @XmlElement(name = "wrap") private List<String> wrapped;
                    @XmlElement(name = "tag") private Set<String> tags;
                    public Mode getMode() { return mode; }
                    public void setMode(Mode mode) { this.mode = mode; }
                }
                static Solver read(java.io.Reader reader) throws Exception {
                    var factory = javax.xml.parsers.DocumentBuilderFactory.newInstance();
                    factory.setNamespaceAware(true);
                    org.w3c.dom.Document document = factory.newDocumentBuilder().parse(new org.xml.sax.InputSource(reader));
                    if (document.getDocumentElement().getNamespaceURI() == null) return null;
                    JAXBContext context = JAXBContext.newInstance(Solver.class);
                    return (Solver) context.createUnmarshaller().unmarshal(document);
                }
            }
            """;

    /**
     * JAXB as XmlSerializer: a bound field is a public property with the attributes of its annotations, converted to
     * what XmlSerializer writes; a public member that a getter made of a bound field is {@code [XmlIgnore]}.
     */
    @Test
    public void xml() {
        String cs = translate("Settings", XML);
        contains(cs, "using System.Xml.Serialization;");
        contains(cs, "[XmlRoot(\"solver\", Namespace = \"urn:example\")]\n[XmlType(\"solverConfig\", Namespace = \"urn:example\")]");
        contains(cs, "[XmlAttribute(\"id\")]\npublic string XmlId { get => this.id; set => this.id = value; }");
        contains(cs, "public enum Mode { [XmlEnum(\"FAST\")] Fast, [XmlEnum(\"SAFE\")] Safe }");
        contains(cs, "[XmlElement(\"mode\", Order = 0)]\npublic Mode? XmlMode { get => this.Mode; set => this.Mode = value; }\n"
                     + "public bool ShouldSerializeXmlMode() => this.Mode != null;");
        contains(cs, "public int? XmlCount { get => this.count; set => this.count = value; }");
        contains(cs, "public bool ShouldSerializeXmlCount() => this.count != null;");
        contains(cs, "[XmlElement(\"entityClass\", Order = 2)]\npublic List<string> XmlClasses");
        contains(cs, "[XmlElement(\"search\", typeof(Search), Order = 3)]\n[XmlElement(\"heuristic\", typeof(Heuristic), Order = 3)]");
        contains(cs, "public object[] XmlPhases { get => this.phases?.ToArray(); set => this.phases = value == null ? null : new List<IPhase>(value.Select(e_ => (IPhase) e_)); }");
        contains(cs, "public Adapted XmlProperties { get => new MapAdapter().Marshal(this.properties); set => this.properties = new MapAdapter().Unmarshal(value); }");
        contains(cs, "[XmlArray(\"wraps\", Order = 5)]\n[XmlArrayItem(\"wrap\")]");
        contains(cs, "[XmlElement(\"tag\", Order = 6)]\npublic string[] XmlTags { get => this.tags?.ToArray(); set => this.tags = value == null ? null : value.ToHashSet(); }");
        contains(cs, "[XmlElement(\"property\")]\npublic List<Entry> XmlEntries");
        contains(cs, "public sealed class MapAdapter : JavaXmlAdapter<Adapted, IDictionary<string, string>> {");
        // the runtime: the compatibility library's JAXB, System.Xml's DOM
        contains(cs, "var factory = JavaDocumentBuilderFactory.NewInstance();");
        contains(cs, "XmlDocument document = factory.NewDocumentBuilder().Parse(new JavaInputSource(reader));");
        contains(cs, "if (JavaDom.NamespaceUri(document.DocumentElement) == null) { return null; }");
        contains(cs, "JavaJaxbContext context = JavaJaxbContext.NewInstance(typeof(Solver));");
        contains(cs, "return (Solver) context.CreateUnmarshaller().Unmarshal(document);");
        assertFalse(cs.contains("XmlClock"), cs);
        assertFalse(cs.contains("@Xml"), cs);
    }

    @Test
    public void jsonNewtonsoft() {
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.choose("jackson=newtonsoft"));
        String newtonsoft = translate("CodecNewtonsoft", JSON);
        contains(newtonsoft, "private readonly JsonSerializerSettings mapper = new JsonSerializerSettings();");
        contains(newtonsoft, "JsonConvert.DeserializeObject<Content>(json, mapper)");
        contains(newtonsoft, "[JsonProperty(\"body\")]");
        contains(newtonsoft, "[JsonObject(ItemNullValueHandling = NullValueHandling.Ignore)]");
        contains(newtonsoft, "(node.Type == JTokenType.Object) ? node[\"year\"].Value<int>() : 0");
    }

    /**
     * The DOM's attributes as System.Xml's (iText forms' XFA): NamedNodeMap as XmlAttributeCollection, by index, by
     * name, by namespace; importNode, replaceChild, setNodeValue. Java's run and .NET's print the same.
     */
    @Test
    public void domAttributes() {
        String cs = behaves("domAttributes", """
                package org.example.dom;
                import java.io.StringReader;
                import javax.xml.parsers.DocumentBuilderFactory;
                import org.w3c.dom.Attr;
                import org.w3c.dom.Document;
                import org.w3c.dom.Element;
                import org.w3c.dom.NamedNodeMap;
                import org.w3c.dom.Node;
                import org.xml.sax.InputSource;
                public class Attrs {
                    public static void main(String[] args) throws Exception {
                        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
                        f.setNamespaceAware(true);
                        Document d = f.newDocumentBuilder().parse(new InputSource(new StringReader(
                                "<r xmlns:x='urn:x' a='1' x:b='2'><c/></r>")));
                        Element r = d.getDocumentElement();
                        NamedNodeMap m = r.getAttributes();
                        StringBuilder sb = new StringBuilder();
                        sb.append(m.getLength()).append(' ').append(m.item(0) != null).append(' ').append(m.item(9) == null);
                        sb.append(' ').append(m.getNamedItem("a").getNodeValue());
                        sb.append(' ').append(m.getNamedItemNS("urn:x", "b").getNodeValue());
                        sb.append(' ').append(m.getNamedItem("zz") == null);
                        Attr extra = d.createAttributeNS("urn:x", "x:e");
                        extra.setNodeValue("3");
                        m.setNamedItemNS(extra);
                        m.removeNamedItemNS(null, "a");
                        sb.append(' ').append(m.getLength()).append(' ').append(r.getAttributeNS("urn:x", "e"));
                        Node c = r.getFirstChild();
                        r.replaceChild(d.importNode(d.createElement("n"), true), c);
                        sb.append(' ').append(r.getFirstChild().getNodeName());
                        System.out.println(sb);
                    }
                }
                """);
        contains(cs, "m.GetNamedItem(\"b\", \"urn:x\" ?? \"\")");
    }

    /**
     * SAX over XmlReader (iText kernel's DefaultSafeXmlParserFactory, layout's PatternParser, sign's XmlSaxProcessor):
     * a namespace-aware parser's elements, attributes and prefix mappings, character data inside the root only, a
     * processing instruction, an empty element's start and end; a parser that is not namespace aware; a malformed
     * document's SAXParseException through the error handler, and a DOCTYPE refused. Java's run and .NET's print the
     * same.
     */
    @Test
    public void sax() {
        String cs = behaves("sax", """
                package org.example.sax;
                import java.io.ByteArrayInputStream;
                import java.io.IOException;
                import java.nio.charset.StandardCharsets;
                import javax.xml.parsers.SAXParser;
                import javax.xml.parsers.SAXParserFactory;
                import org.xml.sax.Attributes;
                import org.xml.sax.InputSource;
                import org.xml.sax.SAXException;
                import org.xml.sax.SAXParseException;
                import org.xml.sax.XMLReader;
                import org.xml.sax.helpers.DefaultHandler;
                public class Events extends DefaultHandler {
                    private final StringBuilder sb = new StringBuilder();
                    private String error = "";
                    @Override public void startPrefixMapping(String prefix, String uri) {
                        sb.append("+").append(prefix).append('=').append(uri).append(' ');
                    }
                    @Override public void endPrefixMapping(String prefix) { sb.append("-").append(prefix).append(' '); }
                    @Override public void startElement(String uri, String localName, String qName, Attributes attrs) {
                        sb.append('<').append(uri).append('|').append(localName).append('|').append(qName);
                        for (int i = 0; i < attrs.getLength(); i++) {
                            sb.append(' ').append(attrs.getQName(i)).append('[').append(attrs.getURI(i)).append(']')
                              .append('=').append(attrs.getValue(i));
                        }
                        sb.append(" a=").append(text(attrs.getValue("a"))).append(" n=").append(text(attrs.getValue("urn:n", "b")));
                        sb.append(" i=").append(attrs.getIndex("zz")).append("> ");
                    }
                    @Override public void endElement(String uri, String localName, String qName) {
                        sb.append("</").append(qName).append("> ");
                    }
                    @Override public void characters(char[] ch, int start, int length) {
                        sb.append('"').append(new String(ch, start, length)).append('"').append(' ');
                    }
                    @Override public void processingInstruction(String target, String data) {
                        sb.append("?").append(target).append(':').append(data).append(' ');
                    }
                    @Override public void fatalError(SAXParseException e) throws SAXException {
                        error = "fatal " + (e.getLineNumber() > 0) + " " + text(e.getSystemId());
                        throw e;
                    }
                    static String text(String s) { return s == null ? "-" : s; }
                    static InputSource source(String xml) {
                        return new InputSource(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
                    }
                    static String parse(boolean namespaceAware, String xml) throws Exception {
                        SAXParserFactory factory = SAXParserFactory.newInstance();
                        factory.setNamespaceAware(namespaceAware);
                        factory.setValidating(false);
                        SAXParser parser = factory.newSAXParser();
                        XMLReader reader = parser.getXMLReader();
                        Events events = new Events();
                        reader.setContentHandler(events);
                        reader.setErrorHandler(events);
                        try {
                            reader.parse(source(xml));
                        } catch (SAXParseException e) {
                            return events.sb + "| " + events.error + " " + (e.getMessage() != null);
                        }
                        return events.sb.toString();
                    }
                    public static void main(String[] args) throws Exception {
                        String xml = "<?xml version='1.0'?>\\n<r xmlns='urn:d' xmlns:n='urn:n' a='1' n:b='2'>"
                                     + "<?pi some data?>t1<n:c/><![CDATA[x<y]]><e a='3'>t2</e></r>\\n";
                        System.out.println(parse(true, xml));
                        System.out.println(parse(false, xml));
                        System.out.println(parse(true, "<r><a></r>"));
                        SAXParserFactory factory = SAXParserFactory.newInstance();
                        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
                        Events events = new Events();
                        try {
                            factory.newSAXParser().parse(source("<!DOCTYPE r [<!ENTITY e 'v'>]><r>&e;</r>"), events);
                            System.out.println("parsed " + events.sb);
                        } catch (SAXException | IOException e) {
                            System.out.println("refused " + (e instanceof SAXParseException) + " " + events.error);
                        }
                        Events allowed = new Events();
                        SAXParserFactory.newInstance().newSAXParser().parse(source("<!DOCTYPE r [<!ENTITY e 'v'>]><r>&e;</r>"), allowed);
                        System.out.println(allowed.sb);
                    }
                }
                """);
        contains(cs, "public sealed class Events : JavaDefaultHandler {");
        contains(cs, "IJavaXmlReader reader = parser.GetXMLReader();");
    }

    /**
     * DOM's node types as Java's shorts, in a switch; a processing instruction's target and data, hasAttributes,
     * getOwnerElement, setAttributeNS, normalizeDocument and isEqualNode (iText kernel's XMP and XmlUtils, sign's
     * report). Java's run and .NET's print the same.
     */
    @Test
    public void domNodes() {
        String cs = behaves("domNodes", """
                package org.example.dom;
                import java.io.StringReader;
                import javax.xml.parsers.DocumentBuilderFactory;
                import org.w3c.dom.Attr;
                import org.w3c.dom.Document;
                import org.w3c.dom.Element;
                import org.w3c.dom.Node;
                import org.w3c.dom.ProcessingInstruction;
                import org.xml.sax.InputSource;
                public class Nodes {
                    static Document parse(String xml) throws Exception {
                        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
                        f.setNamespaceAware(true);
                        return f.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
                    }
                    static String kind(Node node) {
                        short type = node.getNodeType();
                        switch (type) {
                            case Node.ELEMENT_NODE: return "element " + node.getNodeName() + " " + node.hasAttributes();
                            case Node.TEXT_NODE: return "text " + node.getNodeValue();
                            case Node.CDATA_SECTION_NODE: return "cdata " + node.getNodeValue();
                            case Node.COMMENT_NODE: return "comment";
                            case Node.PROCESSING_INSTRUCTION_NODE:
                                ProcessingInstruction pi = (ProcessingInstruction) node;
                                return "pi " + pi.getTarget() + ":" + pi.getData();
                            default: return "other " + type;
                        }
                    }
                    public static void main(String[] args) throws Exception {
                        Document d = parse("<r a='1'><?xpacket begin?><c/>t<![CDATA[x]]><!--k--></r>");
                        StringBuilder sb = new StringBuilder();
                        sb.append(d.getNodeType() == Node.DOCUMENT_NODE).append(' ');
                        for (Node n = d.getDocumentElement().getFirstChild(); n != null; n = n.getNextSibling()) {
                            sb.append(kind(n)).append("; ");
                        }
                        Element r = d.getDocumentElement();
                        Attr a = r.getAttributeNode("a");
                        sb.append(a.getOwnerElement().getTagName()).append(' ').append(r.hasAttributes()).append(' ');
                        sb.append(((Element) r.getElementsByTagName("c").item(0)).hasAttributes()).append(' ');
                        r.setAttributeNS("urn:x", "x:b", "2");
                        r.setAttributeNS("urn:x", "y:b", "3");
                        sb.append(r.getAttributeNS("urn:x", "b")).append(' ').append(r.getAttributeNodeNS("urn:x", "b").getName()).append(' ');
                        Document e1 = parse("<r b='2' a='1'><c>x</c></r>");
                        Document e2 = parse("<r a='1' b='2'><c>x</c></r>");
                        Document e3 = parse("<r a='1' b='2'><c>y</c></r>");
                        e1.getDocumentElement().getFirstChild().appendChild(e1.createTextNode(""));
                        e1.normalizeDocument();
                        sb.append(e1.isEqualNode(e2)).append(' ').append(e2.isEqualNode(e3));
                        System.out.println(sb);
                    }
                }
                """);
        contains(cs, "short type = JavaDom.NodeType(node);");
        contains(cs, "case JavaDom.ElementNode:");
    }

    /**
     * A Charset by name, its canonical name, and its encoder's canEncode (jsoup's Document and Entities): Java's run and
     * .NET's print the same.
     */
    @Test
    public void charsetEncoder() {
        String cs = behaves("charsetEncoder", """
                package org.example.enc;
                import java.nio.charset.Charset;
                import java.nio.charset.CharsetEncoder;
                import java.nio.charset.StandardCharsets;
                public class Enc {
                    public static void main(String[] args) {
                        StringBuilder sb = new StringBuilder();
                        for (String n : new String[] { "utf-8", "US-ASCII", "iso-8859-1", "UTF-16BE", "windows-1252" }) {
                            Charset c = Charset.forName(n);
                            CharsetEncoder e = c.newEncoder();
                            sb.append(c.name()).append('/').append(c.displayName()).append(':')
                              .append(e.canEncode('\u00e9')).append(e.canEncode("\u20ac")).append(e.canEncode('a'))
                              .append(e.charset().name().equals(c.name())).append(' ');
                        }
                        sb.append(StandardCharsets.UTF_8.name()).append(' ')
                          .append(Charset.isSupported("UTF-8")).append(Charset.isSupported("no-such-charset"));
                        System.out.println(sb);
                    }
                }
                """);
        contains(cs, "Encoding e = JavaCharsets.NewEncoder(c);");
        contains(cs, "JavaCharsets.CanEncode(e, \"€\")");
    }

    /** String.regionMatches, with and without case; Pattern.compile with Java's flags: Java's run and .NET's print the same. */
    @Test
    public void regionMatchesAndPatternFlags() {
        String cs = behaves("regionMatchesAndPatternFlags", """
                package org.example.re;
                import java.util.regex.Pattern;
                public class Re {
                    private static final Pattern NTH = Pattern.compile("(([+-])?(\\\\d+)?)n", Pattern.CASE_INSENSITIVE);
                    private static final Pattern COMMA = Pattern.compile(",\\\\s*");
                    public static void main(String[] args) {
                        String s = "Hello World";
                        System.out.println(s.regionMatches(6, "World", 0, 5) + " " + s.regionMatches(6, "world", 0, 5)
                                           + " " + s.regionMatches(true, 6, "WORLD!", 0, 5)
                                           + " " + s.regionMatches(true, 8, "World", 0, 5)
                                           + " " + s.regionMatches(-1, "H", 0, 1)
                                           + " " + NTH.matcher("+2N").matches()
                                           + " " + Pattern.compile("a.b", Pattern.DOTALL).matcher("a\\nb").matches()
                                           + " " + Pattern.compile("a.b").matcher("a\\nb").matches()
                                           + " " + ((NTH.flags() & Pattern.CASE_INSENSITIVE) != 0)
                                           + " " + String.join("|", COMMA.split("a, b,,c,,"))
                                           + " " + COMMA.split("a,b,c", 2).length);
                    }
                }
                """);
        contains(cs, "JavaPatterns.Compile(");
        contains(cs, "JavaString.RegionMatches(s, true, 6, \"WORLD!\", 0, 5)");
        contains(cs, "JavaString.SplitRegex(\"a, b,,c,,\", COMMA)");
    }

    /**
     * Charset.newDecoder().decode(ByteBuffer.wrap(bytes)), iText pdfa's strict UTF-8 check: malformed input throws,
     * CharacterCodingException as DecoderFallbackException. Java's run and .NET's print the same.
     */
    @Test
    public void strictDecoder() {
        String cs = behaves("strictDecoder", """
                package org.example.dec;
                import java.nio.ByteBuffer;
                import java.nio.charset.CharacterCodingException;
                import java.nio.charset.StandardCharsets;
                public class Dec {
                    static boolean utf8(byte[] array) {
                        try {
                            StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(array));
                        } catch (CharacterCodingException e) {
                            return false;
                        }
                        return true;
                    }
                    public static void main(String[] args) {
                        System.out.println(utf8("h\u00e9".getBytes(StandardCharsets.UTF_8)) + " "
                                           + utf8(new byte[] { 'a', (byte) 0xC3 }) + " " + utf8(new byte[0]));
                    }
                }
                """);
        contains(cs, "JavaCharsets.NewDecoder(");
        contains(cs, "catch (DecoderFallbackException");
    }

    /**
     * A SAXException's own getMessage, its Message (iText forms' XfaForm). Java's run and .NET's print the same. (A
     * wrapped exception's is its toString(), whose type names are the platform's.)
     */
    @Test
    public void saxExceptionMessage() {
        String cs = behaves("saxExceptionMessage", """
                package org.example.sax;
                import org.xml.sax.SAXException;
                public class Sax {
                    static String message(SAXException e) { return e.getMessage(); }
                    public static void main(String[] args) {
                        System.out.println(message(new SAXException("bad")) + " "
                                           + message(new SAXException("worse", new IllegalStateException("inner"))));
                    }
                }
                """);
        contains(cs, "e.Message");
    }

    /**
     * java.util.logging's Logger (iText kernel's Clipper): one per name, entering, exiting and finest below the default
     * INFO, isLoggable by level and after setLevel. Java's run and .NET's print the same (to standard output; the
     * records themselves go to standard error, whose format differs).
     */
    @Test
    public void julLogger() {
        String cs = behaves("julLogger", """
                package org.example.jul;
                import java.util.logging.Level;
                import java.util.logging.Logger;
                public class Jul {
                    private static final Logger LOGGER = Logger.getLogger(Jul.class.getName());
                    static int work(int x) {
                        LOGGER.entering(Jul.class.getName(), "work", x);
                        LOGGER.finest("working");
                        LOGGER.exiting(Jul.class.getName(), "work", x * 2);
                        return x * 2;
                    }
                    public static void main(String[] args) {
                        StringBuilder sb = new StringBuilder();
                        sb.append(work(3)).append(' ').append(LOGGER == Logger.getLogger(Jul.class.getName())).append(' ')
                          .append(LOGGER.isLoggable(Level.INFO)).append(LOGGER.isLoggable(Level.FINE)).append(' ');
                        LOGGER.setLevel(Level.FINEST);
                        sb.append(LOGGER.isLoggable(Level.FINEST)).append(' ').append(LOGGER.getLevel()).append(' ')
                          .append(Level.WARNING.intValue());
                        LOGGER.setLevel(Level.OFF);
                        sb.append(' ').append(LOGGER.isLoggable(Level.SEVERE));
                        System.out.println(sb);
                    }
                }
                """);
        contains(cs, "LOGGER.Entering(typeof(Jul).FullName, \"work\", x);");
    }

    /**
     * java.util.Properties loaded from a stream in Java's format (iText io's CjkResourceLoader): comments, the three
     * separators, continued lines, escapes; getProperty with defaults, its entries as a map's. Java's run and .NET's
     * print the same.
     */
    @Test
    public void properties() {
        String cs = behaves("properties", """
                package org.example.props;
                import java.io.ByteArrayInputStream;
                import java.io.IOException;
                import java.nio.charset.StandardCharsets;
                import java.util.Map;
                import java.util.Properties;
                import java.util.TreeMap;
                public class Props {
                    public static void main(String[] args) throws IOException {
                        String text = "# comment\\n! other\\n  a = 1\\nb:2\\nc 3\\nlong = x, \\\\\\n    y\\n"
                                      + "tab\\\\tkey=\\\\u0041\\\\n\\nempty\\n";
                        Properties p = new Properties();
                        p.load(new ByteArrayInputStream(text.getBytes(StandardCharsets.ISO_8859_1)));
                        Map<String, String> sorted = new TreeMap<>();
                        for (Map.Entry<Object, Object> e : p.entrySet()) sorted.put((String) e.getKey(), (String) e.getValue());
                        StringBuilder sb = new StringBuilder();
                        for (Map.Entry<String, String> e : sorted.entrySet()) {
                            sb.append('[').append(e.getKey()).append('=').append(e.getValue()).append(']');
                        }
                        Properties withDefaults = new Properties(p);
                        withDefaults.setProperty("a", "9");
                        sb.append(' ').append(p.getProperty("a")).append(' ').append(withDefaults.getProperty("a")).append(' ')
                          .append(withDefaults.getProperty("b")).append(' ').append(p.getProperty("zz", "none")).append(' ')
                          .append(p.size());
                        System.out.println(sb);
                    }
                }
                """);
        contains(cs, "var p = new JavaProperties();");
    }

    /**
     * java.nio.file.Files's temporary files and directories, copy (refusing an existing target unless REPLACE_EXISTING)
     * and delete are JavaCompat's JavaFiles; File.toPath a FileInfo; System.getenv Environment's; SecurityException
     * C#'s (iText commons's FileUtil). Java's run and .NET's print the same.
     */
    @Test
    public void filesCopyDelete() {
        String cs = behaves("FileOps", """
                package org.example.fileops;
                import java.io.File;
                import java.io.IOException;
                import java.nio.file.Files;
                import java.nio.file.Path;
                import java.nio.file.StandardCopyOption;
                public class FileOps {
                    public static void main(String[] args) throws IOException {
                        Path dir = Files.createTempDirectory("ops");
                        Path from = Files.createTempFile("from", ".txt");
                        Files.writeString(from, "abc");
                        File target = new File(dir.toString(), "to.txt");
                        Path to = target.toPath();
                        Files.copy(from, to);
                        boolean refused;
                        try {
                            Files.copy(from, to);
                            refused = false;
                        } catch (IOException e) {
                            refused = true;
                        }
                        Files.writeString(from, "abcd");
                        Files.copy(from, to, StandardCopyOption.REPLACE_EXISTING);
                        String copied = Files.readString(to);
                        Files.delete(to);
                        Files.delete(from);
                        boolean missing;
                        try {
                            Files.delete(to);
                            missing = false;
                        } catch (IOException e) {
                            missing = true;
                        }
                        Files.delete(dir);
                        String unset;
                        try {
                            unset = System.getenv("MADDI_NOT_SET_ANYWHERE");
                        } catch (SecurityException e) {
                            unset = "denied";
                        }
                        System.out.println(refused + " " + copied + " " + missing + " " + Files.exists(dir) + " "
                                           + (unset == null));
                    }
                }
                """);
        contains(cs, "JavaFiles.Copy(from, to, JavaStandardCopyOption.REPLACE_EXISTING);");
        contains(cs, "Environment.GetEnvironmentVariable(\"MADDI_NOT_SET_ANYWHERE\")");
    }

    /**
     * java.util.Timer and TimerTask are JavaCompat's JavaTimer and JavaTimerTask: a task at a fixed rate runs until the
     * timer is cancelled, and purge then has nothing left (iText commons's TimerUtil); GZIPInputStream.GZIP_MAGIC is
     * the constant (Base64). Java's run and .NET's print the same.
     */
    @Test
    public void timerTasks() {
        String cs = behaves("Ticks", """
                package org.example.ticks;
                import java.util.Timer;
                import java.util.TimerTask;
                import java.util.zip.GZIPInputStream;
                public class Ticks {
                    private static volatile int count;
                    static final class Tick extends TimerTask {
                        @Override public void run() { count++; }
                    }
                    public static void main(String[] args) throws InterruptedException {
                        Timer timer = new Timer(true);
                        timer.scheduleAtFixedRate(new Tick(), 0, 5);
                        long deadline = System.currentTimeMillis() + 10_000;
                        while (count < 3 && System.currentTimeMillis() < deadline) Thread.sleep(5);
                        timer.cancel();
                        int purged = timer.purge();
                        System.out.println((count >= 3) + " " + purged + " " + GZIPInputStream.GZIP_MAGIC);
                    }
                }
                """);
        contains(cs, "class Tick : JavaTimerTask");
        contains(cs, "timer.ScheduleAtFixedRate(new Tick(), 0, 5);");
    }

    /**
     * A charset's own encoder that ignores what it cannot map, encoding a wrapped char array into a ByteBuffer (iText
     * commons's EncodingUtil.convertToBytes): JavaCharsets.NewEncoder, OnUnmappableCharacter and Encode. Java's run
     * and .NET's print the same.
     */
    @Test
    public void encoderIgnoresUnmappable() {
        String cs = behaves("Encode", """
                package org.example.encode;
                import java.nio.ByteBuffer;
                import java.nio.CharBuffer;
                import java.nio.charset.Charset;
                import java.nio.charset.CharsetEncoder;
                import java.nio.charset.CodingErrorAction;
                public class Encode {
                    public static void main(String[] args) throws Exception {
                        Charset latin = Charset.forName("ISO-8859-1");
                        CharsetEncoder ce = latin.newEncoder();
                        ce.onUnmappableCharacter(CodingErrorAction.IGNORE);
                        ByteBuffer bb = ce.encode(CharBuffer.wrap(new char[] { 'a', '\u00e9', '\u20ac', 'b' }));
                        bb.rewind();
                        int lim = bb.limit();
                        byte[] out = new byte[lim];
                        bb.get(out, 0, lim);
                        StringBuilder sb = new StringBuilder();
                        for (byte b : out) sb.append(b & 0xff).append(' ');
                        System.out.println(lim + ": " + sb.toString().trim());
                    }
                }
                """);
        contains(cs, "JavaCharsets.OnUnmappableCharacter(ce, JavaCodingErrorAction.IGNORE);");
    }

    /**
     * Runtime.exec of a command and its arguments, in a working directory, and the Process's output, error stream and
     * exit code (iText commons's SystemUtil): JavaCompat's JavaRuntime and JavaProcess. Java's run and .NET's print
     * the same.
     */
    @Test
    public void runtimeExec() {
        String cs = behaves("Exec", """
                package org.example.exec;
                import java.io.BufferedReader;
                import java.io.File;
                import java.io.InputStreamReader;
                public class Exec {
                    public static void main(String[] args) throws Exception {
                        Process p = Runtime.getRuntime().exec(new String[] { "sh", "-c", "echo out; echo err 1>&2; exit 3" },
                                null, new File("."));
                        BufferedReader out = new BufferedReader(new InputStreamReader(p.getInputStream()));
                        String line = out.readLine();
                        out.close();
                        BufferedReader err = new BufferedReader(new InputStreamReader(p.getErrorStream()));
                        String error = err.readLine();
                        err.close();
                        int code = p.waitFor();
                        System.out.println(line + " " + error + " " + code + " " + p.exitValue() + " "
                                           + (Runtime.getRuntime().freeMemory() >= 0));
                    }
                }
                """);
        contains(cs, "JavaProcess p = JavaRuntime.GetRuntime().Exec(");
    }

    /**
     * EnumSet.of a first element and the rest as an array, allOf and complementOf (iText sign's ValidatorContexts):
     * JavaCompat's JavaEnumSets, HashSets. Java's run and .NET's print the same.
     */
    @Test
    public void enumSets() {
        String cs = behaves("Contexts", """
                package org.example.contexts;
                import java.util.EnumSet;
                public class Contexts {
                    enum Kind { OCSP, CRL, CHAIN, TIMESTAMP }
                    private final EnumSet<Kind> set;
                    private Contexts(EnumSet<Kind> set) { this.set = set; }
                    static Contexts of(Kind first, Kind... rest) { return new Contexts(EnumSet.<Kind>of(first, rest)); }
                    static Contexts all() { return new Contexts(EnumSet.<Kind>allOf(Kind.class)); }
                    static Contexts complementOf(Contexts other) {
                        return new Contexts(EnumSet.<Kind>complementOf(other.set));
                    }
                    public static void main(String[] args) {
                        Contexts some = of(Kind.CRL, Kind.TIMESTAMP);
                        Contexts rest = complementOf(some);
                        Contexts one = of(Kind.CHAIN);
                        EnumSet<Kind> pair = EnumSet.of(Kind.OCSP, Kind.CRL);
                        System.out.println(some.set.size() + " " + all().set.size() + " " + rest.set.size() + " "
                                           + rest.set.contains(Kind.OCSP) + " " + rest.set.contains(Kind.CRL) + " "
                                           + one.set.size() + " " + pair.size());
                    }
                }
                """);
        contains(cs, "JavaEnumSets.Of((Kind) first, rest)");
        contains(cs, "JavaEnumSets.AllOf<Kind>()");
    }

    /**
     * An enum parameter that may be null, Kind?, as the one element of Collections.singletonList, whose List<Kind>
     * C# types the element as Kind (iText sign's KeyUsageExtension, CS1950): cast. Java's run and .NET's print the same.
     */
    @Test
    public void nullableEnumIntoSingletonList() {
        String cs = behaves("Usages", """
                package org.example.usages;
                import java.util.Collections;
                import java.util.List;
                public class Usages {
                    enum Kind { SIGN, ENCIPHER }
                    private final List<Kind> kinds;
                    Usages(List<Kind> kinds) { this.kinds = kinds; }
                    Usages(Kind kind) { this(Collections.singletonList(kind)); }
                    public static void main(String[] args) {
                        Usages u = new Usages(Kind.ENCIPHER);
                        if (args.length > 5) System.out.println(new Usages((Kind) null).kinds);
                        System.out.println(u.kinds.size() + " " + (u.kinds.get(0) == Kind.ENCIPHER));
                    }
                }
                """);
        contains(cs, "(Kind) kind }");
    }

    /**
     * java.time.Duration's days and hours, its conversions, signs, arithmetic and comparison as TimeSpan's (iText
     * sign's SignatureValidationProperties, Duration.ofDays). Java's run and .NET's print the same.
     */
    @Test
    public void durations() {
        String cs = behaves("Durations", """
                package org.example.durations;
                import java.time.Duration;
                public class Durations {
                    public static void main(String[] args) {
                        Duration month = Duration.ofDays(30);
                        Duration day = Duration.ofHours(24);
                        Duration d = month.minus(day.multipliedBy(2)).plusSeconds(90).plusMillis(500);
                        Duration back = d.negated();
                        System.out.println(month.toDays() + " " + day.toHours() + " " + d.toMinutes() + " "
                                           + d.toSeconds() + " " + back.isNegative() + " " + back.abs().equals(d) + " "
                                           + Duration.ZERO.isZero() + " " + (day.compareTo(month) < 0) + " "
                                           + month.dividedBy(30).toHours());
                    }
                }
                """);
        contains(cs, "TimeSpan.FromDays(30)");
    }

    /**
     * collect(Collectors.toList()) into a list of a supertype of the stream's elements, which Java infers from the
     * target (iText sign's CountryServiceContext: a List<Certificate> of X509Certificates): ToList of the supertype.
     * Java's run and .NET's print the same.
     */
    @Test
    public void collectToSupertypeList() {
        String cs = behaves("Shapes", """
                package org.example.shapes;
                import java.util.List;
                import java.util.Set;
                import java.util.stream.Collectors;
                public class Shapes {
                    static class Shape { String name() { return "shape"; } }
                    static final class Circle extends Shape { @Override String name() { return "circle"; } }
                    static Circle circle(int i) { return new Circle(); }
                    public static void main(String[] args) {
                        List<Integer> ids = List.of(1, 2, 3);
                        List<Shape> shapes = ids.stream().map(i -> circle(i)).collect(Collectors.toList());
                        Set<Shape> set = ids.stream().map(Shapes::circle).collect(Collectors.toSet());
                        shapes.add(new Shape());
                        System.out.println(shapes.size() + " " + shapes.get(3).name() + " " + set.size());
                    }
                }
                """);
        contains(cs, ".ToList<Shape>()");
        contains(cs, ".ToHashSet<Shape>()");
    }

    /**
     * java.text.ParseException is JavaCompat's JavaParseException, its message and error offset (iText commons's
     * DateTimeUtil, sign's SignUtils). Java's run and .NET's print the same.
     */
    @Test
    public void parseException() {
        String cs = behaves("Parsing", """
                package org.example.parsing;
                import java.text.ParseException;
                public class Parsing {
                    static int digit(String s) throws ParseException {
                        for (int i = 0; i < s.length(); i++) {
                            if (!Character.isDigit(s.charAt(i))) throw new ParseException("not a digit: " + s, i);
                        }
                        return Integer.parseInt(s);
                    }
                    public static void main(String[] args) {
                        try {
                            System.out.println(digit("12"));
                            digit("1x");
                        } catch (ParseException e) {
                            System.out.println(e.getMessage() + " at " + e.getErrorOffset());
                        }
                    }
                }
                """);
        contains(cs, "catch (JavaParseException e)");
    }

    /**
     * A PrintWriter over a writer is the writer itself, over a stream a StreamWriter (C#'s TextWriter is abstract;
     * iText kernel's XmlDomWriter); an OutputStreamWriter of a charset's name has JavaCharsets.ForName's encoding,
     * without a byte order mark (XMPSerializerRDF). Java's run and .NET's print the same.
     */
    @Test
    public void printWriters() {
        String cs = behaves("Writers", """
                package org.example.writers;
                import java.io.ByteArrayOutputStream;
                import java.io.OutputStreamWriter;
                import java.io.PrintWriter;
                import java.io.StringWriter;
                public class Writers {
                    public static void main(String[] args) throws Exception {
                        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                        OutputStreamWriter osw = new OutputStreamWriter(bytes, "UTF-8");
                        PrintWriter out = new PrintWriter(osw);
                        out.print("h\u00e9");
                        out.print(7);
                        out.flush();
                        StringWriter sw = new StringWriter();
                        PrintWriter pw = new PrintWriter(sw);
                        pw.print("text ");
                        pw.print(true);
                        pw.flush();
                        ByteArrayOutputStream raw = new ByteArrayOutputStream();
                        PrintWriter direct = new PrintWriter(raw);
                        direct.print("abc");
                        direct.flush();
                        System.out.println(bytes.size() + " " + sw + " " + raw.size());
                    }
                }
                """);
        contains(cs, "new StreamWriter(bytes, JavaCharsets.ForName(\"UTF-8\"))");
        contains(cs, "var pw = sw;");
    }

    /**
     * A RandomAccessFile's FileChannel (iText io's RandomAccessSourceFactory, MappedChannelRandomAccessSource): one per
     * file, its size, a read-only mapping of a region read through the buffer, a positional read, a lock, closed by
     * close. Java's run and .NET's print the same.
     */
    @Test
    public void fileChannel() {
        String cs = behaves("fileChannel", """
                package org.example.channels;
                import java.io.File;
                import java.io.FileOutputStream;
                import java.io.IOException;
                import java.io.RandomAccessFile;
                import java.nio.ByteBuffer;
                import java.nio.channels.FileChannel;
                public class Channels {
                    public static void main(String[] args) throws IOException {
                        File file = File.createTempFile("maddi-fc", ".bin");
                        try (FileOutputStream out = new FileOutputStream(file)) {
                            for (int i = 0; i < 20; i++) out.write(i * 3);
                        }
                        RandomAccessFile raf = new RandomAccessFile(file, "r");
                        FileChannel channel = raf.getChannel();
                        StringBuilder sb = new StringBuilder();
                        sb.append(channel == raf.getChannel()).append(' ').append(channel.size()).append(' ');
                        ByteBuffer mapped = channel.map(FileChannel.MapMode.READ_ONLY, 5, 10);
                        sb.append(mapped.remaining()).append(' ').append(mapped.get(0)).append(' ').append(mapped.get(9))
                          .append(' ').append(mapped.isReadOnly()).append(' ');
                        ByteBuffer two = ByteBuffer.allocate(2);
                        sb.append(channel.read(two, 18)).append(' ').append(two.get(0)).append(' ').append(two.get(1))
                          .append(' ').append(channel.position()).append(' ');
                        sb.append(channel.isOpen()).append(' ');
                        channel.close();
                        sb.append(channel.isOpen());
                        System.out.println(sb);
                        file.delete();
                    }
                }
                """);
        contains(cs, "JavaFileChannel channel = JavaFileChannel.Of(raf);");
        contains(cs, "channel.Map(JavaFileChannel.MapMode.ReadOnly, 5, 10)");
    }

    /**
     * A FileFilter, a class's and a lambda, given to File.listFiles and called itself (iText kernel's CompareTool, commons'
     * FileUtil). Java's run and .NET's print the same.
     */
    @Test
    public void fileFilter() {
        String cs = behaves("fileFilter", """
                package org.example.files;
                import java.io.File;
                import java.io.FileFilter;
                import java.io.FileOutputStream;
                import java.io.IOException;
                import java.util.Arrays;
                public class Filters {
                    static final class Suffix implements FileFilter {
                        private final String suffix;
                        Suffix(String suffix) { this.suffix = suffix; }
                        @Override public boolean accept(File f) { return f.getName().endsWith(suffix); }
                    }
                    static String[] names(File dir, FileFilter filter) {
                        File[] files = dir.listFiles(filter);
                        String[] names = new String[files.length];
                        for (int i = 0; i < files.length; i++) names[i] = files[i].getName();
                        Arrays.sort(names);
                        return names;
                    }
                    public static void main(String[] args) throws IOException {
                        File dir = new File(System.getProperty("java.io.tmpdir"), "maddi-ff-" + System.nanoTime());
                        dir.mkdirs();
                        for (String n : new String[] {"a.png", "b.txt", "cmp_c.png"}) new FileOutputStream(new File(dir, n)).close();
                        FileFilter png = new Suffix(".png");
                        FileFilter cmp = f -> f.getName().startsWith("cmp_");
                        System.out.println(Arrays.toString(names(dir, png)) + " " + Arrays.toString(names(dir, cmp)) + " "
                                           + png.accept(new File(dir, "x.png")));
                        for (File f : dir.listFiles()) f.delete();
                        dir.delete();
                    }
                }
                """);
        contains(cs, "Func<Maddi.JavaCompat.JavaFile, bool> png = new Suffix(\".png\").Accept;");
    }

    /**
     * Character.digit in radixes, of fullwidth and Arabic-Indic digits too; isBmpCodePoint, toCodePoint, getType's mark
     * categories; Math.signum of NaN and zeros; Modifier's constants against a field's modifiers (iText io's and
     * kernel's). Java's run and .NET's print the same.
     */
    @Test
    public void characterDigitSignumModifier() {
        String cs = behaves("characterDigitSignumModifier", """
                package org.example.chars;
                import java.lang.reflect.Field;
                import java.lang.reflect.Modifier;
                public class Chars {
                    public static final String NAME = "x";
                    public String other = "y";
                    public static void main(String[] args) throws Exception {
                        StringBuilder sb = new StringBuilder();
                        sb.append(Character.digit('7', 10)).append(' ').append(Character.digit('f', 16)).append(' ')
                          .append(Character.digit('F', 10)).append(' ').append(Character.digit('z', 36)).append(' ')
                          .append(Character.digit('\uFF19', 10)).append(' ').append(Character.digit('\u0663', 10)).append(' ')
                          .append(Character.digit('x', 50)).append(' ');
                        sb.append(Character.isBmpCodePoint(0xFFFF)).append(Character.isBmpCodePoint(0x10000)).append(' ');
                        sb.append(Character.toCodePoint('\uD83D', '\uDE00')).append(' ');
                        sb.append(Character.getType('\u0301') == Character.NON_SPACING_MARK).append(' ')
                          .append(Character.getType('\u20DD') == Character.ENCLOSING_MARK).append(' ')
                          .append(Character.getType('\u0903') == Character.COMBINING_SPACING_MARK).append(' ')
                          .append(Character.getType('A') == Character.UPPERCASE_LETTER).append(' ');
                        sb.append(Math.signum(-2.5)).append(' ').append(Math.signum(3.0)).append(' ')
                          .append(Math.signum(0.0)).append(' ').append(Double.isNaN(Math.signum(Double.NaN))).append(' ')
                          .append(Math.signum(-4f)).append(' ');
                        int flags = Modifier.STATIC | Modifier.PUBLIC | Modifier.FINAL;
                        Field name = Chars.class.getField("NAME");
                        Field other = Chars.class.getField("other");
                        sb.append((name.getModifiers() & flags) == flags).append(' ').append((other.getModifiers() & flags) == flags);
                        System.out.println(sb);
                    }
                }
                """);
        contains(cs, "JavaCharacter.Digit('7', 10)");
        contains(cs, "JavaModifier.Static | JavaModifier.Public | JavaModifier.Final");
    }

    /**
     * A DecimalFormat of a locale's symbols whose pattern applyPattern replaces (iText kernel's ISO8601Converter):
     * quoted literals, a negative subpattern, optional fraction digits. Java's run and .NET's print the same.
     */
    @Test
    public void decimalFormatApplyPattern() {
        String cs = behaves("decimalFormatApplyPattern", """
                package org.example.format;
                import java.text.DecimalFormat;
                import java.text.DecimalFormatSymbols;
                import java.util.Locale;
                public class Iso {
                    public static void main(String[] args) {
                        DecimalFormat df = new DecimalFormat("0000", new DecimalFormatSymbols(Locale.US));
                        StringBuilder sb = new StringBuilder(df.format(2024));
                        df.applyPattern("'-'00");
                        sb.append(df.format(7));
                        df.applyPattern(":00.#########");
                        sb.append(df.format(5 + 125000000 / 1.0E9));
                        df.applyPattern("+00;-00");
                        sb.append(' ').append(df.format(2)).append(' ').append(df.format(-5));
                        df.applyPattern(":00");
                        sb.append(df.format(30));
                        System.out.println(sb);
                    }
                }
                """);
        contains(cs, "df.ApplyPattern(\"'-'00\");");
    }

    /**
     * A ByteArrayOutputStream subclass that reads the protected buf and count and overrides both writes (iText
     * kernel's MemoryLimitsAwareOutputStream): its own writes, an OutputStreamWriter's through it, writeTo, reset and
     * toByteArray; a UTF-8 OutputStreamWriter writes no byte order mark at the start. Java's run and .NET's print the
     * same.
     */
    @Test
    public void byteArrayOutputStreamSubclass() {
        String cs = behaves("byteArrayOutputStreamSubclass", """
                package org.example.baos;
                import java.io.ByteArrayOutputStream;
                import java.io.IOException;
                import java.io.OutputStreamWriter;
                import java.io.Writer;
                import java.nio.charset.StandardCharsets;
                import java.util.Arrays;
                public class Limited extends ByteArrayOutputStream {
                    private final int max;
                    private int calls;
                    Limited(int size, int max) { super(size); this.max = max; }
                    @Override public synchronized void write(byte[] b, int off, int len) {
                        calls++;
                        if (count + len > max) throw new IllegalStateException("over " + (count + len) + " of " + buf.length);
                        super.write(b, off, len);
                    }
                    @Override public synchronized void write(int b) {
                        if (count + 1 > max) throw new IllegalStateException("over at " + count);
                        super.write(b);
                    }
                    int capacity() { return buf.length; }
                    public static void main(String[] args) throws IOException {
                        Limited out = new Limited(2, 10);
                        out.write(new byte[] {1, 2, 3}, 0, 3);
                        out.write(-1);
                        StringBuilder sb = new StringBuilder();
                        sb.append(out.size()).append(' ').append(out.capacity() >= 4).append(' ')
                          .append(Arrays.toString(out.toByteArray()));
                        Writer w = new OutputStreamWriter(out, StandardCharsets.UTF_8);
                        w.write("ab");
                        w.flush();
                        sb.append(' ').append(out.size());
                        try {
                            out.write(new byte[8], 0, 8);
                        } catch (IllegalStateException e) {
                            sb.append(' ').append(e.getMessage().startsWith("over 14"));
                        }
                        ByteArrayOutputStream copy = new ByteArrayOutputStream();
                        out.writeTo(copy);
                        out.reset();
                        out.write(65);
                        sb.append(' ').append(copy.size()).append(' ').append(out.toString()).append(' ').append(out.calls > 1);
                        // a UTF-8 writer at a stream's start writes no byte order mark
                        ByteArrayOutputStream fresh = new ByteArrayOutputStream();
                        Writer f = new OutputStreamWriter(fresh, StandardCharsets.UTF_8);
                        f.write("\u00e9");
                        f.flush();
                        sb.append(' ').append(fresh.size());
                        System.out.println(sb);
                    }
                }
                """);
        contains(cs, "public override void Write(sbyte[] b, int off, int len) {");
        contains(cs, "count + len > max");
    }

    /**
     * A DataOutputStream's big-endian numbers and modified UTF-8 (iText sign's SignatureIdentifier), read back by a
     * DataInputStream: the bytes and the values. Java's run and .NET's print the same.
     */
    @Test
    public void dataOutputStream() {
        String cs = behaves("dataOutputStream", """
                package org.example.data;
                import java.io.ByteArrayInputStream;
                import java.io.ByteArrayOutputStream;
                import java.io.DataInputStream;
                import java.io.DataOutputStream;
                import java.io.IOException;
                public class Data {
                    public static void main(String[] args) throws IOException {
                        ByteArrayOutputStream bos = new ByteArrayOutputStream();
                        try (DataOutputStream dos = new DataOutputStream(bos)) {
                            dos.writeLong(-2L);
                            dos.writeInt(258);
                            dos.writeShort(-1);
                            dos.writeBoolean(true);
                            dos.writeUTF("h\\u00e9\\u20ac\\u0000");
                            dos.write(new byte[] { 7, -7 });
                            dos.writeDouble(1.5);
                            dos.flush();
                            System.out.println(dos.size());
                        }
                        byte[] bytes = bos.toByteArray();
                        StringBuilder sb = new StringBuilder();
                        for (byte b : bytes) sb.append(b & 0xFF).append(' ');
                        System.out.println(sb.toString().trim());
                        DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes));
                        System.out.println(in.readLong() + " " + in.readInt() + " " + in.readShort() + " "
                                           + in.readBoolean() + " " + in.readUTF().length() + " " + in.readByte() + " "
                                           + in.readByte() + " " + in.readDouble());
                    }
                }
                """);
        contains(cs, "new DataOutputStream(");
        contains(cs, ".WriteUTF(");
    }

    /**
     * Arrays.binarySearch in Java's order, ordinal for strings ("B" before "a", where a culture's comparison puts "a"
     * first), a range and a comparator, absent as -(insertion point) - 1; Character.isValidCodePoint, forDigit and the
     * code point constants (jsoup in iText styled-xml-parser). Java's run and .NET's print the same.
     */
    @Test
    public void binarySearchAndCodePoints() {
        String cs = behaves("binarySearchAndCodePoints", """
                package org.example.search;
                import java.util.Arrays;
                import java.util.Comparator;
                public class Search {
                    public static void main(String[] args) {
                        String[] keys = { "B", "a", "b" };
                        System.out.println(Arrays.binarySearch(keys, "a") + " " + Arrays.binarySearch(keys, "A"));
                        char[] chars = { '&', '<', '>' };
                        System.out.println(Arrays.binarySearch(chars, '<') + " " + Arrays.binarySearch(chars, 'z'));
                        int[] ints = { 1, 3, 5, 7, 9 };
                        System.out.println(Arrays.binarySearch(ints, 1, 4, 7) + " " + Arrays.binarySearch(ints, 1, 4, 9));
                        String[] reversed = { "c", "b", "a" };
                        System.out.println(Arrays.binarySearch(reversed, "a", Comparator.reverseOrder()));
                        System.out.println(Character.isValidCodePoint(0x10FFFF) + " " + Character.isValidCodePoint(-1)
                                           + " " + Character.isValidCodePoint(Character.MAX_CODE_POINT + 1));
                        System.out.println(Character.forDigit(11, 16) + "" + Character.forDigit(7, 10) + "|"
                                           + (int) Character.forDigit(10, 10) + " " + Character.MIN_SUPPLEMENTARY_CODE_POINT
                                           + " " + Character.MAX_RADIX);
                    }
                }
                """);
        contains(cs, "JavaArrays.BinarySearch(");
        contains(cs, "JavaCharacter.ForDigit(");
    }

    /**
     * A DeflaterOutputStream subclass with a Deflater of its own level, whose finish ends the Deflater, written by byte
     * and array and closed; its zlib bytes read back by an InflaterInputStream; the Deflater's constants; a Deflater
     * used by hand (iText io's DeflaterOutputStream, kernel's CompressionConstants). Java's run and .NET's print the
     * same: the compressed bytes themselves may differ.
     */
    @Test
    public void deflaterOutputStream() {
        String cs = behaves("deflaterOutputStream", """
                package org.example.zip;
                import java.io.ByteArrayInputStream;
                import java.io.ByteArrayOutputStream;
                import java.io.IOException;
                import java.io.InputStream;
                import java.io.OutputStream;
                import java.util.zip.Deflater;
                import java.util.zip.InflaterInputStream;
                public class Zip {
                    static final class Packer extends java.util.zip.DeflaterOutputStream {
                        Packer(OutputStream out, int level) { super(out, new Deflater(level), 64); }
                        @Override public void finish() throws IOException {
                            super.finish();
                            def.end();
                        }
                        @Override public void close() throws IOException {
                            finish();
                            super.close();
                        }
                    }
                    static String inflate(byte[] z) throws IOException {
                        InputStream in = new InflaterInputStream(new ByteArrayInputStream(z));
                        ByteArrayOutputStream out = new ByteArrayOutputStream();
                        byte[] buf = new byte[100];
                        int n;
                        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                        return out.toString("UTF-8");
                    }
                    public static void main(String[] args) throws IOException {
                        StringBuilder text = new StringBuilder();
                        for (int i = 0; i < 200; i++) text.append("line ").append(i % 7).append('\\n');
                        byte[] bytes = text.toString().getBytes("UTF-8");
                        for (int level : new int[] { Deflater.DEFAULT_COMPRESSION, Deflater.NO_COMPRESSION,
                                                     Deflater.BEST_SPEED, Deflater.BEST_COMPRESSION }) {
                            ByteArrayOutputStream z = new ByteArrayOutputStream();
                            Packer p = new Packer(z, level);
                            p.write('<');
                            p.write(bytes, 0, bytes.length);
                            p.close();
                            byte[] zipped = z.toByteArray();
                            System.out.println(level + " " + (zipped[0] & 0xFF) + " " + inflate(zipped).length()
                                               + " " + (level == 0 ? zipped.length > bytes.length : zipped.length < bytes.length / 4));
                        }
                        Deflater d = new Deflater(Deflater.BEST_SPEED);
                        d.setInput(bytes);
                        d.finish();
                        byte[] out = new byte[4096];
                        int len = 0;
                        while (!d.finished()) len += d.deflate(out, len, out.length - len);
                        d.end();
                        byte[] exact = new byte[len];
                        System.arraycopy(out, 0, exact, 0, len);
                        System.out.println(inflate(exact).equals(text.toString()) + " " + Deflater.DEFLATED);
                    }
                }
                """);
        contains(cs, ": JavaDeflaterOutputStream {");
    }

    /**
     * A MessageDigest updated by array, part of one and byte, digested (which resets it), digested with a last array,
     * reset, its length and algorithm; isEqual (iText kernel's and sign's digests). Java's run and .NET's print the same.
     */
    @Test
    public void messageDigest() {
        String cs = behaves("messageDigest", """
                package org.example.digests;
                import java.nio.charset.StandardCharsets;
                import java.security.MessageDigest;
                import java.security.NoSuchAlgorithmException;
                public class Digests {
                    static String hex(byte[] b) {
                        StringBuilder sb = new StringBuilder();
                        for (byte x : b) sb.append(String.format("%02x", x & 0xFF));
                        return sb.toString();
                    }
                    public static void main(String[] args) throws NoSuchAlgorithmException {
                        byte[] abc = "abc".getBytes(StandardCharsets.US_ASCII);
                        MessageDigest sha = MessageDigest.getInstance("SHA-256");
                        sha.update(abc);
                        byte[] one = sha.digest();
                        sha.update(new byte[] { 'x', 'a', 'b' }, 1, 2);
                        sha.update((byte) 'c');
                        byte[] two = sha.digest();
                        System.out.println(hex(one) + " " + MessageDigest.isEqual(one, two) + " " + sha.getDigestLength()
                                           + " " + sha.getAlgorithm());
                        sha.update((byte) 'z');
                        sha.reset();
                        System.out.println(hex(sha.digest(abc)).equals(hex(one)));
                        MessageDigest md5 = MessageDigest.getInstance("MD5");
                        System.out.println(hex(md5.digest(new byte[0])) + " " + MessageDigest.isEqual(one, new byte[1]));
                        try {
                            MessageDigest.getInstance("NONE");
                        } catch (NoSuchAlgorithmException e) {
                            System.out.println("none");
                        }
                    }
                }
                """);
        contains(cs, "JavaMessageDigest.GetInstance(\"SHA-256\")");
    }

    /**
     * javax.crypto's AES as JavaCompat's: CBC with PKCS5Padding in parts (update gives whole blocks, a padded decryption
     * keeps its last block back, an empty update is null) and in one, the cipher reset after doFinal; NoPadding and its
     * length check; ECB ("AES"); a wrong key's bad padding; KeyGenerator's default and 128-bit keys; parameters
     * of an IV, encoded and used to init (the AES-CBC OIDs, BouncyCastle's names, the JDK lacks); a cipher's IV; unknown padding and algorithm (iText kernel's AESCipher,
     * AESCipherCBCnoPad and EncryptionUtils). Java's run and .NET's print the same.
     */
    @Test
    public void aesCipher() {
        String cs = behaves("aesCipher", """
                package org.example.ciphers;
                import java.nio.charset.StandardCharsets;
                import java.security.AlgorithmParameters;
                import java.security.GeneralSecurityException;
                import java.security.NoSuchAlgorithmException;
                import javax.crypto.BadPaddingException;
                import javax.crypto.Cipher;
                import javax.crypto.IllegalBlockSizeException;
                import javax.crypto.KeyGenerator;
                import javax.crypto.NoSuchPaddingException;
                import javax.crypto.SecretKey;
                import javax.crypto.spec.IvParameterSpec;
                import javax.crypto.spec.SecretKeySpec;
                public class Ciphers {
                    static String hex(byte[] b) {
                        if (b == null) return "null";
                        StringBuilder sb = new StringBuilder();
                        for (byte x : b) sb.append(String.format("%02x", x & 0xFF));
                        return sb.toString();
                    }
                    static byte[] bytes(int n, int start) {
                        byte[] b = new byte[n];
                        for (int i = 0; i < n; i++) b[i] = (byte) (start + i * 7);
                        return b;
                    }
                    public static void main(String[] args) throws GeneralSecurityException, java.io.IOException {
                        SecretKeySpec key = new SecretKeySpec(bytes(16, 3), "AES");
                        IvParameterSpec iv = new IvParameterSpec(bytes(16, 100));
                        byte[] text = "The quick brown fox jumps over the lazy dog".getBytes(StandardCharsets.US_ASCII);
                        Cipher enc = Cipher.getInstance("AES/CBC/PKCS5Padding");
                        enc.init(Cipher.ENCRYPT_MODE, key, iv);
                        byte[] a = enc.update(text, 0, 10);
                        byte[] b = enc.update(text, 10, 20);
                        byte[] c = enc.doFinal(text, 30, text.length - 30);
                        System.out.println(a.length + " " + b.length + " " + c.length + " " + hex(b) + hex(c));
                        byte[] whole = enc.doFinal(text);
                        System.out.println(hex(whole).equals(hex(b) + hex(c)) + " " + enc.getOutputSize(5) + " "
                                           + hex(enc.getIV()) + " " + (enc.update(new byte[0]) == null));
                        Cipher dec = Cipher.getInstance("AES/CBC/PKCS5Padding");
                        dec.init(Cipher.DECRYPT_MODE, key, iv);
                        byte[] p1 = dec.update(whole, 0, 32);
                        byte[] p2 = dec.doFinal(whole, 32, whole.length - 32);
                        System.out.println(p1.length + " " + p2.length + " "
                                           + new String(p1, StandardCharsets.US_ASCII) + new String(p2, StandardCharsets.US_ASCII));

                        Cipher raw = Cipher.getInstance("AES/CBC/NoPadding");
                        raw.init(Cipher.ENCRYPT_MODE, key, iv);
                        System.out.println(hex(raw.doFinal(bytes(32, 1))));
                        try {
                            raw.doFinal(bytes(20, 1));
                        } catch (IllegalBlockSizeException e) {
                            System.out.println("not a multiple of 16");
                        }
                        Cipher ecb = Cipher.getInstance("AES");
                        ecb.init(Cipher.ENCRYPT_MODE, key);
                        System.out.println(hex(ecb.doFinal(bytes(16, 9))) + " " + (ecb.getIV() == null));

                        Cipher wrong = Cipher.getInstance("AES/CBC/PKCS5Padding");
                        wrong.init(Cipher.DECRYPT_MODE, new SecretKeySpec(bytes(16, 4), "AES"), iv);
                        try {
                            wrong.doFinal(whole);
                            System.out.println("unpadded");
                        } catch (BadPaddingException e) {
                            System.out.println("bad padding");
                        }

                        KeyGenerator generator = KeyGenerator.getInstance("AES");
                        SecretKey k256 = generator.generateKey();
                        generator.init(128);
                        SecretKey k128 = generator.generateKey();
                        System.out.println(k256.getEncoded().length + " " + k128.getEncoded().length + " " + k128.getAlgorithm()
                                           + " " + k128.getFormat());

                        AlgorithmParameters parameters = AlgorithmParameters.getInstance("AES");
                        parameters.init(new IvParameterSpec(bytes(16, 50)));
                        byte[] encoded = parameters.getEncoded("ASN.1");
                        Cipher withParameters = Cipher.getInstance("AES/CBC/PKCS5Padding");
                        withParameters.init(Cipher.ENCRYPT_MODE, k256, parameters);
                        byte[] sealed = withParameters.doFinal(text);
                        Cipher open = Cipher.getInstance("AES/CBC/PKCS5Padding");
                        open.init(Cipher.DECRYPT_MODE, k256, new IvParameterSpec(withParameters.getIV()));
                        System.out.println(encoded.length + " " + encoded[0] + " " + encoded[1] + " " + sealed.length + " "
                                           + new String(open.doFinal(sealed), StandardCharsets.US_ASCII).length());

                        try {
                            Cipher.getInstance("AES/CBC/FooPadding");
                        } catch (NoSuchPaddingException e) {
                            System.out.println("no such padding");
                        } catch (NoSuchAlgorithmException e) {
                            System.out.println("no such algorithm (padding)");
                        }
                        try {
                            Cipher.getInstance("Foo/CBC/PKCS5Padding");
                        } catch (NoSuchAlgorithmException e) {
                            System.out.println("no such algorithm");
                        } catch (NoSuchPaddingException e) {
                            System.out.println("no such padding (algorithm)");
                        }
                    }
                }
                """);
        contains(cs, "JavaCipher.GetInstance(\"AES/CBC/PKCS5Padding\")");
    }

    /**
     * A field's row belongs to its library's C# type of the owner: where a mapping ahead of maddi's maps CRLReason to
     * its own type (sharpen's iText CRLReason), maddi's JavaCRLReason.REMOVE_FROM_CRL gives way, and the field is the
     * other type's; Integer.MAX_VALUE, whose owner the other mapping leaves alone, keeps maddi's int.MaxValue, and
     * File.separator, whose row names no File type (Path.DirectorySeparatorChar), keeps it where File is FileInfo.
     */
    @Test
    public void fieldFollowsTypeInUse() {
        CSharpMappingFile first = CSharpMappingFile.parse("""
                mapping first
                type java.security.cert.CRLReason -> CRLReason using Org.Example.Signatures
                type java.io.File -> FileInfo using System.IO
                """, "first.csmap");
        policy = CSharpProgram.Policy.DEFAULT.withLibraries(CSharpLibraries.DEFAULT.withFirst(first));
        compile = false; // Org.Example.Signatures is the other mapping's library
        String cs = translate("fieldFollowsTypeInUse", """
                package org.example.reasons;
                import java.security.cert.CRLReason;
                public class Reasons {
                    static boolean removed(CRLReason r) { return r == CRLReason.REMOVE_FROM_CRL; }
                    static int max() { return Integer.MAX_VALUE; }
                    static String separator() { return java.io.File.separator; }
                }
                """);
        contains(cs, "Removed(CRLReason r) => r == CRLReason.REMOVE_FROM_CRL;");
        contains(cs, "int.MaxValue");
        contains(cs, "Path.DirectorySeparatorChar.ToString()");
        assertFalse(cs.contains("JavaCRLReason"), cs);
    }

    /**
     * java.security.cert and its neighbours as JavaCompat's: certificates from PEM and DER, one and all of a stream;
     * their names in RFC 2253, RFC 1779 (toString) and canonical form, equal by canonical form; serial number in hex,
     * validity, signature algorithm, TBS part, basic constraints, key usage, extended key usage, extension OIDs and
     * values; public keys; checkValidity's two exceptions; verify by RSA, and with a key of the wrong kind; a CRL's
     * issuer, dates, entries, reason and signature; PKCS#12 key stores (RSA and EC keys, chains); Signature's
     * SHA256withRSA (deterministic, so its digest printed), SHA384withECDSA, RSASSA-PSS with parameters; unknown
     * algorithm and empty input. Java's run and .NET's print the same (iText sign's certificates, CRLs and signing).
     */
    @Test
    public void certificates() {
        String cs = behaves("certificates", """
                package org.example.certs;
                import java.io.ByteArrayInputStream;
                import java.math.BigInteger;
                import java.nio.charset.StandardCharsets;
                import java.security.GeneralSecurityException;
                import java.security.InvalidKeyException;
                import java.security.KeyStore;
                import java.security.MessageDigest;
                import java.security.NoSuchAlgorithmException;
                import java.security.PrivateKey;
                import java.security.PublicKey;
                import java.security.Signature;
                import java.security.cert.CRLReason;
                import java.security.cert.Certificate;
                import java.security.cert.CertificateException;
                import java.security.cert.CertificateExpiredException;
                import java.security.cert.CertificateFactory;
                import java.security.cert.CertificateNotYetValidException;
                import java.security.cert.X509CRL;
                import java.security.cert.X509CRLEntry;
                import java.security.cert.X509Certificate;
                import java.security.spec.MGF1ParameterSpec;
                import java.security.spec.PSSParameterSpec;
                import java.util.Base64;
                import java.util.Collection;
                import java.util.Date;
                import java.util.Enumeration;
                import javax.security.auth.x500.X500Principal;
                public class Certs {
                static final String CA = "MIIDUzCCAjugAwIBAgICEAEwDQYJKoZIhvcNAQELBQAwSTELMAkGA1UEBhMCQkUxIDAeBgNVBAoMF0V4YW1wbGUsIFRydXN0IFNl"
                        + "cnZpY2VzMRgwFgYDVQQDDA9FeGFtcGxlIFJvb3QgQ0EwHhcNMjYxMjA3MjIwOTE1WhcNNDYxMjAyMjIwOTE1WjBJMQswCQYDVQQG"
                        + "EwJCRTEgMB4GA1UECgwXRXhhbXBsZSwgVHJ1c3QgU2VydmljZXMxGDAWBgNVBAMMD0V4YW1wbGUgUm9vdCBDQTCCASIwDQYJKoZI"
                        + "hvcNAQEBBQADggEPADCCAQoCggEBAMvpOIL64p+/iXjYUlFzU/NbMt6cXF3yPxHMIpRMbUt7T+PQ7tl+KMpHZeLi6jNUY8yzgMNg"
                        + "vJbgzyBQAdGdyyArOO0VowDTypbMZESdedU4i90VYy3tuNJyoihcsKZZ7IQhoxAynwUMgXl97T57RtWR0aeTm/nTV8lxtakw6/rK"
                        + "SEuyT+eDDXlQQwFy590pwzIB1b+ZpRWg/qTa0qj2dr8NQftX8BAPoemD4seWT/doRDq1ptlEVJD7XuSd3nwf2zW1ZD2U+lI4q5XB"
                        + "1AveOkbs5KmbohWhWhXYpXGIPG3cRPnwhGt3l2DWX52u7WYEFlNKuONlJVxpJ8RN+3deMBECAwEAAaNFMEMwEgYDVR0TAQH/BAgw"
                        + "BgEB/wIBAjAOBgNVHQ8BAf8EBAMCAQYwHQYDVR0OBBYEFJYj1ZQFywPIFtHQ+7C8UV/IkG3NMA0GCSqGSIb3DQEBCwUAA4IBAQBI"
                        + "SHADyuuicpS8+n88o7hlQdrZ5rU1TtvExaWFHhCyVptt2DLY75vk59mjmeWF4rImZaqngVs7ONd6rtTIuIV/vSl2YIMRJuPQtJvr"
                        + "EIeJgoS1uChoPcjMBzuZxLUvajTifHaGKyLcsGRQzsD6sd2DY8iAQOGcEQ15jwTOsicpgJfUD27ZOO0X+2l2oFGSWaQ3zeVb+axJ"
                        + "vRhQ7gjOKAA9hasjW83jTXzpTxlAJ3Zl9G8TyUOkOveVydQRZRawz96QIoBj8Thg2xoDlOjMB9Lvh2XUUDqSZDLKu8lgtONWubvp"
                        + "t2LSPbLWorrR4G7xGFDJIVOrSlkMng3MZOs24UvS";
                static final String LEAF = "MIIC8jCCAdqgAwIBAgIHAPOhssPU5TANBgkqhkiG9w0BAQwFADBJMQswCQYDVQQGEwJCRTEgMB4GA1UECgwXRXhhbXBsZSwgVHJ1"
                        + "c3QgU2VydmljZXMxGDAWBgNVBAMMD0V4YW1wbGUgUm9vdCBDQTAeFw0yNjEyMDcyMjA5MTVaFw0zNjEyMDQyMjA5MTVaMHcxCzAJ"
                        + "BgNVBAYTAkJFMQ0wCwYDVQQHDARHZW50MRAwDgYDVQQKDAdFeGFtcGxlMRAwDgYDVQQLDAdTaWduaW5nMRQwEgYDVQQDDAtKYW5l"
                        + "IFNpZ25lcjEfMB0GCSqGSIb3DQEJARYQamFuZUBleGFtcGxlLmNvbTBZMBMGByqGSM49AgEGCCqGSM49AwEHA0IABNHip5XnYNSQ"
                        + "RxYxTG2mk5zRiPBXMKw1s1giLganpZnXDtSI23OkTQ54PxIsehQ1RQdarbddSqcjsTjUsMdgI06jfDB6MAkGA1UdEwQCMAAwDgYD"
                        + "VR0PAQH/BAQDAgbAMB0GA1UdJQQWMBQGCCsGAQUFBwMEBggrBgEFBQcDAzAdBgNVHQ4EFgQUk82cyHSJdPC3dzmfwhMxER7naq4w"
                        + "HwYDVR0jBBgwFoAUliPVlAXLA8gW0dD7sLxRX8iQbc0wDQYJKoZIhvcNAQEMBQADggEBAHc9Fio74+EJrzeK6SOxpXz9jWJVlfEP"
                        + "/xxdglfYhDXTKprCAzt7/Gl2wcKzMi2WQ1tNOYCXEGSjj9HAV7H8pAqwp5/d0KKF1RxcAH7/Bgi8pTaHj3PSHjNPSneXdO44ERuR"
                        + "6mUFVC1HuzYj6Kp/s/Lmc4+ciTT9thhzwz4UoJwPia7WgEOc586ggBeGVrnDoz61FrBk4HJabyxHsGC+SEo5HTRw+S3Pzwu7Jx8L"
                        + "y55mSjll8qfTftCUceBT0RCs2hm9ZjqwSLiMhBCbdR3aXgJYak/BFzK/4G1AVcZYWO8sF9WwN4GUmQ+O6qWLIAPlDB4E2vqVQDCQ"
                        + "y9ti0ey2JRo=";
                static final String CRL_DER = "MIIBzDCBtQIBATANBgkqhkiG9w0BAQsFADBJMQswCQYDVQQGEwJCRTEgMB4GA1UECgwXRXhhbXBsZSwgVHJ1c3QgU2VydmljZXMx"
                        + "GDAWBgNVBAMMD0V4YW1wbGUgUm9vdCBDQRcNMjYxMjA3MjIwOTE1WhcNMjcwMTA2MjIwOTE1WjAoMCYCBwDzobLD1OUXDTI2MTIw"
                        + "NzIyMDkxNVowDDAKBgNVHRUEAwoBAaAOMAwwCgYDVR0UBAMCAQEwDQYJKoZIhvcNAQELBQADggEBAIIH044aves6bQfnFT9yAgGs"
                        + "A6gP15DxWjbZbU46olFBMNBCsAo4Ra7J62qzHmM1ij10RmMD5EQkiea9klT0jT+Yo9DXOEyxG77IqxzT6py/5F3XNhBMO9RcRlFX"
                        + "Xi5tKH8QfaX5JzIOhrlP5QSYVtKi4YddaOfMhrqg4SxvmXZZ3QRwkahhuYXDEQE5Ldhx1Q+BumYHa80Erbe8u5JeOwbsONvcpTiI"
                        + "W6pdy54ZwwCyHz6uRf2wDKA6ZCezUXLBCYPcS/FOmo9/OczRLRGpK5cDInePzLsb0T40Xz5w0oEXCpktCiQ8LgzoKsraBsTHNQey"
                        + "e9vFJJ5gosbYdEECIK0=";
                static final String CA_P12 = "MIIKdAIBAzCCCiIGCSqGSIb3DQEHAaCCChMEggoPMIIKCzCCBFoGCSqGSIb3DQEHBqCCBEswggRHAgEAMIIEQAYJKoZIhvcNAQcB"
                        + "MF8GCSqGSIb3DQEFDTBSMDEGCSqGSIb3DQEFDDAkBBCFmrjOLsl8blp0KL20DzJgAgIIADAMBggqhkiG9w0CCQUAMB0GCWCGSAFl"
                        + "AwQBKgQQV4TmMJkDP1LbOMOXL7KLQ4CCA9BNIZKBUIXvXwqtdJza7W85R6wDgn9DaTtyECD8DlY3RMJ58PxguofeRcz5tKm1MvHw"
                        + "oRXJmfnSf24NDVD68/ZDhU/xnWsjDBI58x8pXVkm0W8fIyYqu5Rqd+hR0sXM5iEqL03pvI/4AZSCv076iKZhvxwpe7K50p/8+IZS"
                        + "xTGrLgnRg/M1K/tJJXIgQfP0pRdz2Ebt+NMzYLimoL+Zf/AsAZrq7JBZh7dSQiDUwliK81S2ISzGoVnv178DyWK0gQGiizSIQL2x"
                        + "Agfbs1M1vnOewz7lSJ6fnB98hwcZRIUAjg/tu/w9Mpvd9PPaC6BajQ+gvSkI11wTCJyQMvwb01JJNmc9fMRdDuthqWLEupM65en/"
                        + "eE1LLt7YvGj/TRhRw0dy2QvxmjwenK2ojbxfimlJzYVJ6aCGhsFmdmfDgUPoJaZud4/Y2csbVqp8WIHYnJ9h1MD3D3GFQQw8y4G4"
                        + "8/l77O22l+y1O7EzAPQvSXbkbLWYKxGy0hBRQDtWsuBOMIXsF+8KR991NcyzpMGcRGILy3iyoHY/F77xYOqZEvwD4t++7YVzZt4J"
                        + "QJPv8Ofl1JAje9K0uNY3eGsgc3VJlqKzLh5DdKPFWZdMLYF4mW60BABTh2AqQ4RS1MrXDDQuZAggIrFbtPGjgCjKUt8V3ZHyuNu3"
                        + "pTVMMwcJc5/yHjRj798Ntvh2yLyo9q+hFey7iu+Hs/Ya6jA0fJzoxmC2MWY9bwfQ0xrsG5nt5bjM5lNtvlHkYDJpS7wNye4eCTDt"
                        + "dYuGcgyq39utPDlcMBwQSGAQVDJGIgU7T9ksymkeOIvP8hGjqJqdttYRKP9dS5rVGflHpKB+H9GEmrmes9FZWp+b6xFYv/mx+xZL"
                        + "JP/MfqGcbVURHQIUiU4CEgXxpusJwhcFx71FbZCDr6z6VqdANESJkPldSOyO1OgYqgmQECXH4pip3W3RGT2qH1PomL4GwjbCR3VT"
                        + "eJix4TmfwCxyeotg5bz3BLGEqJbce2u1rmq/mf4PcUk3OtN4UPAPrnN/ogel3NC+kqfNtmrprLloBDuBYhigEQlC9Kv3r3GCCMCZ"
                        + "h5lnIaNcHklSCUNLhCeusnGemryQ8+CwWXzOhNGk3pCIpvzgmNAHrzxDP3J4Y9kyGxkqn9/KBaNY4/4WuYtP9jARglsQ2DK2CxEQ"
                        + "Hxl58c8Bqu9tqct6nqOSwlSjKGcEVN3uvJPBP3i9m+yBELgnDOwzceYLw8AD5sOlInOnojd/Nj+xLllcgR7kDFCm9i0h7nS/U32H"
                        + "1q2YCseervr9+FxluI9CygvHVYeEMrDtn4G8MIIFqQYJKoZIhvcNAQcBoIIFmgSCBZYwggWSMIIFjgYLKoZIhvcNAQwKAQKgggU5"
                        + "MIIFNTBfBgkqhkiG9w0BBQ0wUjAxBgkqhkiG9w0BBQwwJAQQT/S/B5sn6tcAcpFPMuAeQAICCAAwDAYIKoZIhvcNAgkFADAdBglg"
                        + "hkgBZQMEASoEEKrmiTcenNYWEYp3QRceJOwEggTQS6dOB7tiArs7mWvVZ8NhLFbobbwxPSdQb8svdwkreFlLW6yvVI/SzkRFtasW"
                        + "obPdBewa9n9rXNCUBDfIhqu1Mfn6D3rlrQNXQkGx9dpZmFMvTkKB4N+rbdwDtnLs5OFNG/4eEcFLfLfwaNQK74sXyN+1Z/uVcXPY"
                        + "VlArjXuTXrb0wMK7QJNLqX7Gy2jUNyxfancLoCwA2lAy7PYvzNXXkQv3lWQcGpT6Vq/UpnvEhzL56Xf7ydKKU4LbUMp+RuBuvl5J"
                        + "lxME8ikBAWnZPJIHvoM5fI69/ZkY/tT2afG01FZYD/3XegZ0skyHF1kcPKD2DaOBNLWeD8UDQlGi3iXVXatOtHjXU3iPTEmCu88q"
                        + "gqI942crFZK3Kz18th8RMIE41QUYrCH7UIKurvjS9JoygaibSLZlAY/9jqsEThrAQab9OzaqNLmro2K3pJ/yQJ8MN+f3rANw3BDG"
                        + "78Z2lnrZKdCkkcIJMHX3zt8use9PXALtC9Gl5fg+4wK1XsTE5ViY/M8y30NDivMhZjdX7yMleh46MYtdqqmzGW9NW/PsrSodyKDm"
                        + "mvQb7R5E4f0H3vjQjlGv7C5pdpOaLYoi6DiFrj5ZitwLWzMdeZkP0qnrqD4NsEyIX292H+Ph/x/y74l6xrHDEDmdwMi5F1TIKLMD"
                        + "dxDX3CsvqYsjcrFfrW8vVbrznKY5ah6AoRulAaExH3xRmSyBTPJREJiieenBxsr+NF1+ubP0CxexTxaamt/VT7maK88Uq5UvvUVE"
                        + "FwVoSffWrlxX/Ar9Kxem0meOmYdp4Bu55t6/Lpn02tnz2lzk5Vu56ezunPj+iBLFQt/p/DH5dhwp2PvAl/90ibPffMUUvhlLqeV6"
                        + "ppQ0C6YL9e7coB9xv4U0gorwzw4XQiKkrfk1WfmoF88YD1LJ9ks5lVmzZUnIgZJ2GB1O2aRfXAqDj9U7RHjViwwU5pno/2oXKej8"
                        + "j2O5LM9Qj+mIOQceV7pJk0rXMzk1PCKa073vCLanMefzgneF1VJqohiXw0TRJU+mD5rD/4y4g4FMLayqAO9XD2sKvn+RL5jiqh9A"
                        + "8lO6VFzuw1+ispwZ0DclURdYaYYrTkKd1ldFITwkLTbNfsK7N6GNdgE14jJrDXMWrJkt9E+GzMhXS/kcjq5e5YhrIMHFGQxd1rNk"
                        + "t/2Kmxll8ztayIoN9XsEtigm/yKIhwFuy90wOzM/4I7Nt1VFamGPBk4SCehPC79sffB4Lyl95HXE0fNcGpTlHRlcip6nYMFIF0sd"
                        + "EIUKk3cZKsFscrONRfdAT6TbwLEPbXxYLkjoevevvViTF/OVHySw5C+/9tCtIrj5WcMamKwPYu0VgDyPfQa5GmtRDEzkHVUDiqwN"
                        + "w5yG35Ju95kjgKkdsdq7bgjHKlC5vNEjOe+QBARzndaSzu1nXWhhA3stuBwfwa72UDoCDRXd8vysCECy3zDK7s5lDzyS6/jXGu7w"
                        + "OwKNJZ80t4WSN6801RcWFut9AKkVUle/hK4w6iRlLuGkyjaWYFabMmnQ5Ha8p7n2jzxsPymphhjzWr+DoE43BYuLGgWslO5wdTRf"
                        + "q6lvqRkkZlJUiEkmOGASPI1I0+1sxd0K/xd1WLgGUDJkJ8G3hvKfues58q3Tu1NWLWALyc/5c9mRlHFrBHsxQjAbBgkqhkiG9w0B"
                        + "CRQxDh4MAHMAaQBnAG4AZQByMCMGCSqGSIb3DQEJFTEWBBRbUlXh2TfKhIOrahnR2Y8/epwvSjBJMDEwDQYJYIZIAWUDBAIBBQAE"
                        + "IPXP54gL1k8Kn53w1rJTdxzeag8stizbPUA0plhPybQTBBCWLvi/JWGNzjDMZFg2WDVvAgIIAA==";
                static final String LEAF_P12 = "MIIJTQIBAzCCCPsGCSqGSIb3DQEHAaCCCOwEggjoMIII5DCCB3oGCSqGSIb3DQEHBqCCB2swggdnAgEAMIIHYAYJKoZIhvcNAQcB"
                        + "MF8GCSqGSIb3DQEFDTBSMDEGCSqGSIb3DQEFDDAkBBC0U44e14sAtf1Kt9UZkX3DAgIIADAMBggqhkiG9w0CCQUAMB0GCWCGSAFl"
                        + "AwQBKgQQFnSg+eux8sdqOACq72ZIgoCCBvDT7ASra0gzEYs5INb9URbdWHhhGtlfQspBeK9qXOIGokDE4+3dLd/d+itiJm0tOSXj"
                        + "1maQLJHtOOma7KiaSpq4auZ1xzbd1vEmWo3Tuv/2i5KegjBP3tvE3nXF8n1ExKr1h7CFYY6KLMIq7C8+K7Mq+Kk+7W0+pDm8PBJ7"
                        + "ASo+QSD2gtkJdkBViPR6HFCx/9biB5OmQSqwUTvep6ikj4luqo1s9l0agCzT9r8pV2FqdoVoayZ7Q7cNqZpdjDUOv8GB9EA5bOiF"
                        + "W7voDjzwDRyjCAKZfOnIqE4L2oFM+Kt4td9ipmhfBCVUF3m125OvXLtNC0EhAmp4Dg44Vc1F/8I6fRhlIBLftx1VVk7RiMfa1auL"
                        + "Eci94kz1KDBzH/+H1kfJipFcC6g7aO2Scd6yeXcGCghVlib4sPiK0z6Jh5m7v7F2AyOTWnuwMK5U2fdoVeAkUKMDnHrgZKBRbgjz"
                        + "o6NOKKsmN3CV2bEHvlKWcccVkYLquXNbLMbBKKjcnfqwuXEssJH+s5CCEGcZ3Uu26Tm8/iDOqsGUMrs9/3ziHg5PO2HKc1tcxfNm"
                        + "4FfTPBEvnFmZRTmImvAj0eaovlv6s4ZTQWE4D9erYaySCOQ9+u8x/7BrWHrtkuhrfD3H2sXg/dGxRMQMCD6r0ri+x3irnBC3iQX1"
                        + "HJCEP8VcXkH8oBq1yjdXvXvCpSsXCABLtbHvJVJQXZNqFEym7Czvj7i9oR4dvKuOu+UFb5xUgXSHSDKEKdikbJndfF/dXCg5CTnS"
                        + "yWk+kMWmfTNjBtG2PYun6hZ96rL73GPJ4ODtS+r7cVSrATiwsIALN9S7rKszVrYFEyT569xk71mGF4bFRhfb8JK+MohfPh54Hbu5"
                        + "8pgUccZwcAHkuHAmQK4WJeNtdqHL5BzQHCKF8sWbXOxzDJjnxFxODYprPjlDV8V9MZOD0mcm6wx0Knx9bky59JCnvR2R32b09Ui4"
                        + "f1jDIsf9wg6x4rtH6RuuE8THdOEpvH6Z89KBkExd2YqIz5ted1CnyZfUmxSw32YozAb85jJjQee1Vmtsw754X93zUt+q"
                        + "RYvzIqHA"
                        + "Va976nqGe7rv/WwjVeeeEW0pCx/EMOYQfbgAClHAwSHTF/GgVk5IKYv2CD60qKck4t/3vnrlsoWysYE0QJiTKusYhC3HXduqxEDf"
                        + "zAI3Aq/FFuy0ubYSs6B2rKyck0Z0dX82D2YWXj5G+lLkZTDeksHWsxKr5mch6emMO0S5DgtZvi/rPQigK8HKWtU6P9E0I1zG6dg4"
                        + "xeI+MwpYfwvSfNRFVyoiF8IYAotrHolq5VeIgZCpklaRX3fwOXKI6DU6XG20CHcqMW4ayzCHYxUgBO5GIvHS0X05xml9Fstofmjx"
                        + "tzlZhiPwx75e1Mzclg0UJkic6EAvpxOYK/1THwK0UAJa1yOTf5S2jiUxkkWPoPjLrjiMINX84rsinb/WkMkSnpJsYanugJK9+Ab6"
                        + "oMVZx30l8nP8sxuJ1yzNXaZjcTVhotSKYn5iOQQdVyQ6bbNCdG3icM4xP4OFnMuKCXv7KmeY4i0Goi+Q0/esxkNubSVj50Cwhr6p"
                        + "cVLhXrQbLftnc1X7x7UQvMC97dEfU4PZw3agEaBgOLQ/gLrr+NFsHvCom6K9gRJObihEsXmEJvRvrffIWcjt5VdZKhgFYft1WVUI"
                        + "Ube/ACGHs2PmNoBJPDeWE3o2W41srJKTiNh6KUKMv6Fwq5Rw/J2T+DIH1hJdxW5ulVrQPO+swLiLUbBQDLVvKCafMwJANObFvfJA"
                        + "oMupRylQ8n6WlDATgAWcBYcQZAv1J1F+wG+XWdfsU0Fp/7UKCRGdLVjOxy1HZvMlfIPw/kkUtZvUgQGWdwD66mdP/XgdEV1cU7Rb"
                        + "P8uSyvtfu6yaba1pMwMMri0MbOzfiZPZ2e/FAgN70KX5B5obHOO0Tj3KdgqFXv4INuFvE1jiKKOuUwu0oAgE8MhbiY08cdUkX4sT"
                        + "PrNFXwItkRGxvBl4ltkt4SePqdxXdMex5c+oc+9iirIv4DeW0Mb4g7wFGB44BcoFvcgd448b2oJAFh4yr0GhiHqHkbVaBY4X2AWG"
                        + "O/0mcPLYOYrGeGN+21DbN1AodR1gVAx3IeaoZLpSK0sIxz43AxVeoA2oWnY3fCyvDLCzl7oo1o0dbmfPwiIkF8xsyVpas0d67IRz"
                        + "nuOD+s+zaKPxB1w9mPr9FeHiYyEWD0JUlWHI1t1LjFk04OOE2s04oBwY+vm1YqrvWY4FMFE9ZMFcRdb6KOvLQikLxB7wk1lwSCK9"
                        + "EHZqS7Zk15id5aFnpxnuts6N+DGnzo6iT7q1JLBMAa5eq11UXTAYLh7coJzKu0NMlPyY81p8JSWvVxFJxOzEg8mQkRdJizi0IYRr"
                        + "oa8wggFiBgkqhkiG9w0BBwGgggFTBIIBTzCCAUswggFHBgsqhkiG9w0BDAoBAqCB9zCB9DBfBgkqhkiG9w0BBQ0wUjAxBgkqhkiG"
                        + "9w0BBQwwJAQQVOzOdBg4rQ/zFPEnUSAj3wICCAAwDAYIKoZIhvcNAgkFADAdBglghkgBZQMEASoEEA7LcK0G0ys4iccR+RbNCosE"
                        + "gZBMe03wQC5chq6nH8Trgf2xGguDP28q7saCJ+T5B3q0PJUn5vGor8hHVuh7c/hCEWXTdddj69w0RKykrhOEK4zasYPG6OZ63hh/"
                        + "3toQGXlB1Zx/tD2Njccs9sXlY+W0GIWDDC6acWkSGwaPTKWH5udO7o0IPO6dfnD1km8sAuseiX1vpv+Ku+fBjPHCGxEfRq4xPjAX"
                        + "BgkqhkiG9w0BCRQxCh4IAGoAYQBuAGUwIwYJKoZIhvcNAQkVMRYEFHA+clpqEuIBGcobDEYUkIUBfPMJMEkwMTANBglghkgBZQME"
                        + "AgEFAAQgqu/Uc0sJ9seHd9uavFFbVaZtyVLkIgikW8NkGiyaEpUEEL79Svqeim8jm5p0bpiDoYsCAggA";
                    static final String NL = String.valueOf((char) 10);

                    static String pem(String base64) {
                        return "-----BEGIN CERTIFICATE-----" + NL + base64 + NL + "-----END CERTIFICATE-----" + NL;
                    }

                    static byte[] ascii(String s) {
                        return s.getBytes(StandardCharsets.US_ASCII);
                    }

                    static String hex(byte[] b) {
                        StringBuilder sb = new StringBuilder();
                        for (byte x : b) sb.append(String.format("%02x", x & 0xFF));
                        return sb.toString();
                    }

                    static String sha(byte[] b) throws NoSuchAlgorithmException {
                        return hex(MessageDigest.getInstance("SHA-256").digest(b)).substring(0, 16);
                    }

                    static String bits(boolean[] b) {
                        if (b == null) return "none";
                        StringBuilder sb = new StringBuilder();
                        for (boolean x : b) sb.append(x ? '1' : '0');
                        return sb.toString();
                    }

                    static void describe(X509Certificate c) throws GeneralSecurityException {
                        System.out.println(c.getSubjectX500Principal().getName());
                        System.out.println(c.getSubjectX500Principal().toString());
                        System.out.println(c.getIssuerX500Principal().getName(X500Principal.CANONICAL));
                        System.out.println(c.getSubjectDN().getName());
                        System.out.println(c.getSerialNumber().toString(16) + " " + c.getSerialNumber().toString()
                                           + " v" + c.getVersion());
                        System.out.println(c.getNotBefore().getTime() + " " + c.getNotAfter().getTime());
                        System.out.println(c.getSigAlgName() + " " + c.getSigAlgOID() + " " + c.getTBSCertificate().length
                                           + " " + c.getSignature().length);
                        System.out.println(c.getBasicConstraints() + " " + bits(c.getKeyUsage()) + " "
                                           + (c.getExtendedKeyUsage() == null ? "none" : String.join(",", c.getExtendedKeyUsage())));
                        System.out.println(String.join(",", c.getCriticalExtensionOIDs()) + " "
                                           + String.join(",", c.getNonCriticalExtensionOIDs()));
                        System.out.println(hex(c.getExtensionValue("2.5.29.14")) + " " + (c.getExtensionValue("1.2.3") == null));
                        PublicKey key = c.getPublicKey();
                        System.out.println(key.getAlgorithm() + " " + key.getFormat() + " " + sha(key.getEncoded()));
                    }

                    public static void main(String[] args) throws Exception {
                        CertificateFactory cf = CertificateFactory.getInstance("X.509");
                        X509Certificate ca = (X509Certificate) cf.generateCertificate(new ByteArrayInputStream(ascii(pem(CA))));
                        Collection<? extends Certificate> both = cf.generateCertificates(
                                new ByteArrayInputStream(ascii(pem(CA) + pem(LEAF))));
                        X509Certificate leaf = null;
                        for (Certificate c : both) if (!c.equals(ca)) leaf = (X509Certificate) c;
                        X509Certificate der = (X509Certificate) cf.generateCertificate(new ByteArrayInputStream(ca.getEncoded()));
                        System.out.println(both.size() + " " + der.equals(ca) + " " + (der.hashCode() == ca.hashCode()) + " "
                                           + ca.getType());
                        describe(ca);
                        describe(leaf);
                        System.out.println(leaf.getIssuerX500Principal().equals(ca.getSubjectX500Principal()) + " "
                                           + leaf.getSubjectX500Principal().equals(ca.getSubjectX500Principal()) + " "
                                           + new X500Principal("CN=Example Root CA, O=\\"Example, Trust Services\\", C=BE")
                                                   .equals(ca.getSubjectX500Principal()));
                        leaf.checkValidity(new Date(leaf.getNotBefore().getTime() + 1000));
                        try {
                            leaf.checkValidity(new Date(leaf.getNotAfter().getTime() + 1000));
                        } catch (CertificateExpiredException e) {
                            System.out.println("expired");
                        }
                        try {
                            leaf.checkValidity(new Date(0));
                        } catch (CertificateNotYetValidException e) {
                            System.out.println("not yet valid");
                        }
                        leaf.verify(ca.getPublicKey());
                        ca.verify(ca.getPublicKey());
                        try {
                            ca.verify(leaf.getPublicKey());
                        } catch (InvalidKeyException e) {
                            System.out.println("wrong kind of key");
                        }

                        X509CRL crl = (X509CRL) cf.generateCRL(new ByteArrayInputStream(Base64.getDecoder().decode(CRL_DER)));
                        System.out.println(crl.getIssuerX500Principal().equals(ca.getSubjectX500Principal()) + " "
                                           + crl.getThisUpdate().getTime() + " " + crl.getNextUpdate().getTime() + " v"
                                           + crl.getVersion() + " " + crl.getSigAlgName());
                        crl.verify(ca.getPublicKey());
                        X509CRLEntry entry = crl.getRevokedCertificate(leaf.getSerialNumber());
                        System.out.println(crl.isRevoked(leaf) + " " + crl.isRevoked(ca) + " " + entry.getRevocationDate().getTime()
                                           + " " + entry.getRevocationReason() + " "
                                           + (entry.getRevocationReason() == CRLReason.KEY_COMPROMISE) + " "
                                           + (crl.getRevokedCertificate(BigInteger.ONE) == null) + " "
                                           + hex(crl.getExtensionValue("2.5.29.20")));

                        KeyStore store = KeyStore.getInstance("PKCS12");
                        store.load(new ByteArrayInputStream(Base64.getDecoder().decode(CA_P12)), "secret".toCharArray());
                        Enumeration<String> aliases = store.aliases();
                        String alias = aliases.nextElement();
                        PrivateKey caKey = (PrivateKey) store.getKey(alias, "secret".toCharArray());
                        System.out.println(store.size() + " " + store.isKeyEntry(alias) + " "
                                           + store.getCertificate(alias).equals(ca) + " "
                                           + store.getCertificateChain(alias).length + " " + caKey.getAlgorithm() + " "
                                           + caKey.getFormat() + " " + aliases.hasMoreElements());
                        Signature rsa = Signature.getInstance("SHA256withRSA");
                        rsa.initSign(caKey);
                        rsa.update(ascii("hello"));
                        byte[] signed = rsa.sign();
                        rsa.initVerify(ca.getPublicKey());
                        rsa.update(ascii("hello"));
                        boolean good = rsa.verify(signed);
                        rsa.update(ascii("hellO"));
                        System.out.println(sha(signed) + " " + good + " " + rsa.verify(signed) + " " + rsa.getAlgorithm());

                        KeyStore leafStore = KeyStore.getInstance("PKCS12");
                        leafStore.load(new ByteArrayInputStream(Base64.getDecoder().decode(LEAF_P12)), "secret".toCharArray());
                        String leafAlias = leafStore.aliases().nextElement();
                        PrivateKey leafKey = (PrivateKey) leafStore.getKey(leafAlias, "secret".toCharArray());
                        Signature ec = Signature.getInstance("SHA384withECDSA");
                        ec.initSign(leafKey);
                        ec.update(ascii("hello"), 0, 5);
                        byte[] ecSigned = ec.sign();
                        ec.initVerify(leaf);
                        ec.update(ascii("hello"));
                        System.out.println(leafStore.size() + " " + leafStore.getCertificateChain(leafAlias).length + " "
                                           + leafKey.getAlgorithm() + " " + ec.verify(ecSigned));

                        Signature pss = Signature.getInstance("RSASSA-PSS");
                        pss.setParameter(new PSSParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, 32, 1));
                        pss.initSign(caKey);
                        pss.update(ascii("hello"));
                        byte[] pssSigned = pss.sign();
                        pss.initVerify(ca.getPublicKey());
                        pss.update(ascii("hello"));
                        System.out.println(pssSigned.length + " " + pss.verify(pssSigned));

                        try {
                            Signature.getInstance("FOOwithBAR");
                        } catch (NoSuchAlgorithmException e) {
                            System.out.println("no such algorithm");
                        }
                        try {
                            cf.generateCertificate(new ByteArrayInputStream(new byte[0]));
                        } catch (CertificateException e) {
                            System.out.println("empty input");
                        }
                    }
                }
                """);
        contains(cs, "JavaCertificateFactory.GetInstance(\"X.509\")");
    }

    /**
     * Calendar and Date as Java's: fields set one by one, lenient (January 32 is February 1, MONTH before DAY_OF_MONTH
     * does not roll over in between), read back in the calendar's zone, a fixed SimpleTimeZone's and UTC's; ZONE_OFFSET,
     * DAY_OF_WEEK, DAY_OF_YEAR, WEEK_OF_YEAR; add pins the day to the month's length; Date's before, after, getTime and
     * equals; a proleptic calendar's year 1000; clear (iText kernel's PdfDate and XMPDateTimeImpl, sign's Date
     * comparisons). Java's run and .NET's print the same.
     */
    @Test
    public void calendarAndDate() {
        String cs = behaves("calendarAndDate", """
                package org.example.dates;
                import java.util.Calendar;
                import java.util.Date;
                import java.util.GregorianCalendar;
                import java.util.Locale;
                import java.util.SimpleTimeZone;
                import java.util.TimeZone;
                public class Dates {
                    static String show(Calendar c) {
                        return c.get(Calendar.YEAR) + "-" + (c.get(Calendar.MONTH) + 1) + "-" + c.get(Calendar.DAY_OF_MONTH)
                               + " " + c.get(Calendar.HOUR_OF_DAY) + ":" + c.get(Calendar.MINUTE) + ":" + c.get(Calendar.SECOND)
                               + "." + c.get(Calendar.MILLISECOND) + " dow" + c.get(Calendar.DAY_OF_WEEK)
                               + " doy" + c.get(Calendar.DAY_OF_YEAR) + " w" + c.get(Calendar.WEEK_OF_YEAR)
                               + " z" + (c.get(Calendar.ZONE_OFFSET) + c.get(Calendar.DST_OFFSET)) / 60000;
                    }
                    public static void main(String[] args) {
                        TimeZone utc = TimeZone.getTimeZone("UTC");
                        GregorianCalendar c = new GregorianCalendar(utc);
                        c.setTimeInMillis(0L);
                        System.out.println(show(c) + " " + c.getTimeInMillis());
                        c.set(Calendar.YEAR, 2024);
                        c.set(Calendar.MONTH, Calendar.FEBRUARY);
                        c.set(Calendar.DAY_OF_MONTH, 29);
                        c.set(Calendar.HOUR_OF_DAY, 13);
                        System.out.println(show(c));
                        c.set(Calendar.DAY_OF_MONTH, 31);
                        System.out.println(show(c));
                        c.set(2023, Calendar.JANUARY, 31, 23, 59, 58);
                        c.add(Calendar.MONTH, 1);
                        System.out.println(show(c));
                        c.add(Calendar.SECOND, 3);
                        c.add(Calendar.DAY_OF_MONTH, 30);
                        System.out.println(show(c));
                        c.set(2026, Calendar.DECEMBER, 31, 0, 0, 0);
                        System.out.println(show(c));
                        Calendar plus = new GregorianCalendar(new SimpleTimeZone(5 * 3600000 + 30 * 60000, "ZPDF"));
                        plus.setTime(new Date(c.getTimeInMillis()));
                        System.out.println(show(plus) + " " + plus.getTimeZone().getRawOffset());
                        GregorianCalendar old = (GregorianCalendar) Calendar.getInstance(utc, Locale.US);
                        old.setGregorianChange(new Date(Long.MIN_VALUE));
                        old.clear();
                        old.set(1000, Calendar.MARCH, 1);
                        System.out.println(show(old) + " " + old.getTimeInMillis());
                        Date a = new Date(1000L);
                        Date b = new Date(2000L);
                        System.out.println(a.before(b) + " " + a.after(b) + " " + a.equals(new Date(1000L)) + " "
                                           + b.getTime() + " " + a.compareTo(b));
                        Calendar now = Calendar.getInstance();
                        System.out.println(Math.abs(now.getTimeInMillis() - new Date().getTime()) < 60000);
                    }
                }
                """);
        contains(cs, "JavaCalendar.YEAR");
        contains(cs, "new JavaGregorianCalendar(");
    }

    /**
     * A ByteBuffer allocated, put to, flipped, read with a mark and a rewind, wrapped around part of an array that it
     * shares, sliced, made read-only, decoded past its remaining bytes, its big-endian ints; a gzipped stream read back;
     * an EOFException is an IOException (jsoup's DataUtil in iText styled-xml-parser, iText io's brotli dictionary and
     * RandomAccessFileOrArray). Java's run and .NET's print the same.
     */
    @Test
    public void byteBufferAndGzip() {
        String cs = behaves("byteBufferAndGzip", """
                package org.example.bytes;
                import java.io.ByteArrayInputStream;
                import java.io.ByteArrayOutputStream;
                import java.io.EOFException;
                import java.io.IOException;
                import java.io.InputStream;
                import java.nio.Buffer;
                import java.nio.ByteBuffer;
                import java.nio.charset.StandardCharsets;
                import java.util.zip.GZIPInputStream;
                import java.util.zip.GZIPOutputStream;
                public class Bytes {
                    public static void main(String[] args) throws IOException {
                        ByteBuffer b = ByteBuffer.allocate(8);
                        b.put((byte) 1).put(new byte[] { 2, -3 });
                        System.out.println(b.position() + " " + b.remaining() + " " + b.capacity());
                        b.flip();
                        Buffer view = b;
                        view.mark();
                        byte[] two = new byte[2];
                        b.get(two);
                        System.out.println(two[0] + " " + two[1] + " " + b.remaining() + " " + b.get(2));
                        view.rewind();
                        System.out.println(b.get() + " " + b.hasRemaining() + " " + b.limit());
                        byte[] array = { 0, 0, 1, 2, 'h', 'i', -1 };
                        ByteBuffer w = ByteBuffer.wrap(array, 2, 4);
                        System.out.println(w.position() + " " + w.limit() + " " + w.getShort());
                        ByteBuffer rest = w.slice();
                        array[4] = (byte) 'H';
                        System.out.println(rest.remaining() + " " + (char) rest.get(0) + " " + rest.isReadOnly()
                                           + " " + rest.asReadOnlyBuffer().isReadOnly() + " " + ByteBuffer.allocateDirect(1).isDirect());
                        System.out.println(StandardCharsets.UTF_8.decode(w).toString() + " " + w.remaining());
                        ByteBuffer ints = ByteBuffer.allocate(12);
                        ints.putInt(-2).putLong(1L << 40);
                        ints.flip();
                        System.out.println(ints.getInt() + " " + ints.getLong());
                        try {
                            ints.get();
                        } catch (RuntimeException e) {
                            System.out.println("underflow");
                        }
                        ByteArrayOutputStream zipped = new ByteArrayOutputStream();
                        try (GZIPOutputStream gz = new GZIPOutputStream(zipped)) {
                            gz.write("zipped text".getBytes(StandardCharsets.UTF_8));
                        }
                        byte[] z = zipped.toByteArray();
                        System.out.println((z[0] & 0xFF) + " " + (z[1] & 0xFF));
                        InputStream in = new GZIPInputStream(new ByteArrayInputStream(z));
                        ByteArrayOutputStream unzipped = new ByteArrayOutputStream();
                        int c;
                        while ((c = in.read()) != -1) unzipped.write(c);
                        System.out.println(unzipped.toString("UTF-8"));
                        try {
                            throw new EOFException();
                        } catch (IOException e) {
                            System.out.println("eof is io");
                        }
                    }
                }
                """);
        contains(cs, "JavaByteBuffer.Wrap(");
        contains(cs, "new GZipStream(");
    }

    /**
     * Readers that go back: a StringReader and a BufferedReader marked, read, reset and read again, skipped, read in
     * blocks across a reset; an InputStreamReader cannot mark (jsoup's CharacterReader in iText styled-xml-parser).
     * Java's run and .NET's print the same.
     */
    @Test
    public void readerMarkReset() {
        String cs = behaves("readerMarkReset", """
                package org.example.marks;
                import java.io.BufferedReader;
                import java.io.ByteArrayInputStream;
                import java.io.IOException;
                import java.io.InputStreamReader;
                import java.io.Reader;
                import java.io.StringReader;
                public class Marks {
                    static String block(Reader r, int n) throws IOException {
                        char[] buf = new char[n];
                        int read = r.read(buf, 0, n);
                        return read == -1 ? "<end>" : new String(buf, 0, read);
                    }
                    public static void main(String[] args) throws IOException {
                        Reader s = new StringReader("abcdefgh");
                        System.out.println(s.markSupported() + " " + s.skip(2) + " " + (char) s.read());
                        s.mark(10);
                        System.out.println(block(s, 3));
                        s.reset();
                        System.out.println(block(s, 10) + " " + block(s, 2));
                        s.reset();
                        System.out.println(s.skip(100) + " " + s.read());
                        Reader b = new BufferedReader(new InputStreamReader(new ByteArrayInputStream("0123456789".getBytes()),
                                "UTF-8"), 4);
                        System.out.println(b.markSupported() + " " + (char) b.read());
                        b.mark(100);
                        System.out.println(block(b, 3) + " " + (char) b.read());
                        b.reset();
                        System.out.println(block(b, 2));
                        b.mark(100);
                        System.out.println(block(b, 4));
                        b.reset();
                        System.out.println(block(b, 20) + " " + block(b, 1));
                        Reader plain = new InputStreamReader(new ByteArrayInputStream(new byte[0]));
                        System.out.println(plain.markSupported());
                        try {
                            plain.mark(1);
                        } catch (IOException e) {
                            System.out.println("no mark");
                        }
                    }
                }
                """);
        contains(cs, "new JavaBufferedReader(");
        contains(cs, "JavaReaders.Reset(");
    }

    /**
     * A CharArrayWriter written, read as an array, reset; a CharArrayReader of part of an array; a
     * SocketTimeoutException is an IOException; an illegal charset name throws what is caught (iText styled-xml-parser's
     * UriEncodeUtil, jsoup's DataUtil and ConstrainableInputStream). Java's run and .NET's print the same.
     */
    @Test
    public void charArrayWriterAndTimeout() {
        String cs = behaves("charArrayWriterAndTimeout", """
                package org.example.chars;
                import java.io.CharArrayReader;
                import java.io.CharArrayWriter;
                import java.io.IOException;
                import java.net.SocketTimeoutException;
                import java.nio.charset.Charset;
                import java.nio.charset.IllegalCharsetNameException;
                public class Chars {
                    public static void main(String[] args) throws IOException {
                        CharArrayWriter writer = new CharArrayWriter();
                        writer.write('a');
                        writer.write("bc");
                        System.out.println(new String(writer.toCharArray()) + " " + writer.size());
                        writer.reset();
                        writer.write('z');
                        System.out.println(writer.toString() + " " + writer.size());
                        CharArrayReader reader = new CharArrayReader("hello".toCharArray(), 1, 3);
                        System.out.println((char) reader.read() + "" + (char) reader.read() + (char) reader.read() + " "
                                           + reader.read());
                        try {
                            throw new SocketTimeoutException("Read timeout");
                        } catch (IOException e) {
                            System.out.println("io: " + e.getMessage());
                        }
                        try {
                            Charset.forName("no such charset!");
                            System.out.println("found");
                        } catch (IllegalCharsetNameException e) {
                            System.out.println("illegal");
                        }
                    }
                }
                """);
        contains(cs, "new CharArrayWriter()");
        contains(cs, "new SocketTimeoutException(");
    }

    /**
     * A URL's file (path and query), ref, host and port, -1 when it names none, and one built from its parts; a Path's
     * isAbsolute, normalize and toUri (jsoup's StringUtil.resolve, iText styled-xml-parser's UriResolver). Java's run
     * and .NET's print the same.
     */
    @Test
    public void urlAndPathParts() {
        String cs = behaves("urlAndPathParts", """
                package org.example.url;
                import java.net.MalformedURLException;
                import java.net.URL;
                import java.nio.file.Path;
                import java.nio.file.Paths;
                public class Parts {
                    public static void main(String[] args) throws MalformedURLException {
                        URL url = new URL("http://example.org:8080/a/b.html?q=1#top");
                        System.out.println(url.getFile() + " " + url.getRef() + " " + url.getHost() + " " + url.getPort());
                        URL plain = new URL("https://example.org/c");
                        System.out.println(plain.getFile() + " " + (plain.getRef() == null) + " " + plain.getPort());
                        URL built = new URL(url.getProtocol(), url.getHost(), url.getPort(), "/x/y?z#r");
                        System.out.println(built.toExternalForm() + " " + built.getRef());
                        Path relative = Paths.get("a/./b/../c");
                        System.out.println(relative.isAbsolute() + " " + relative.normalize());
                        Path absolute = Paths.get("/tmp/../usr/./lib/x.txt");
                        System.out.println(absolute.isAbsolute() + " " + absolute.normalize() + " "
                                           + Paths.get("/no/such/file.txt").toUri());
                        System.out.println(Paths.get("../d/../e").normalize());
                    }
                }
                """);
        contains(cs, "JavaUrls.GetRef(");
        contains(cs, "JavaPaths.Normalize(");
    }

    /**
     * A String of bytes, decoded by a charset, a named one or UTF-8; a static method called through this
     * (iText pdfua's AbstractResultMatrix, this.<T>createFixedSizedList). Java's run and .NET's print the same.
     */
    @Test
    public void stringOfBytesAndStaticThroughThis() {
        String cs = behaves("stringOfBytesAndStaticThroughThis", """
                package org.example.bytes;
                import java.nio.charset.StandardCharsets;
                import java.util.ArrayList;
                import java.util.List;
                public class Bytes<T> {
                    private final List<T> cells;
                    Bytes(int n) { this.cells = this.<T>fixed(n, null); }
                    private static <Z> List<Z> fixed(int n, Object value) {
                        List<Z> list = new ArrayList<>();
                        for (int i = 0; i < n; i++) list.add((Z) value);
                        return list;
                    }
                    public static void main(String[] args) throws Exception {
                        byte[] b = "h\u00e9llo".getBytes(StandardCharsets.UTF_8);
                        System.out.println(new String(b, StandardCharsets.UTF_8) + " " + new String(b, "UTF-8") + " "
                                           + new String(b, 3, 3, StandardCharsets.UTF_8) + " " + new Bytes<String>(3).cells.size());
                    }
                }
                """);
        contains(cs, "Encoding.UTF8.GetString((byte[]) (object) b)");
        assertFalse(cs.contains("this.Fixed"), cs);
    }

    /**
     * isBefore, isAfter and isEqual of java.time's types are C#'s comparisons (iText sign's CountryServiceContext).
     * Java's run and .NET's print the same.
     */
    @Test
    public void timeComparisons() {
        String cs = behaves("timeComparisons", """
                package org.example.time;
                import java.time.Instant;
                import java.time.LocalDate;
                import java.time.LocalDateTime;
                public class Times {
                    public static void main(String[] args) {
                        LocalDateTime a = LocalDateTime.of(2026, 1, 2, 3, 4);
                        LocalDateTime b = LocalDateTime.of(2026, 1, 2, 3, 5);
                        LocalDate d = LocalDate.of(2026, 5, 1);
                        Instant i = Instant.ofEpochSecond(100);
                        Instant j = Instant.ofEpochSecond(200);
                        System.out.println(a.isBefore(b) + " " + a.isAfter(b) + " " + !a.isBefore(b) + " " + a.isEqual(a)
                                           + " " + d.isAfter(LocalDate.of(2026, 4, 30)) + " " + i.isBefore(j)
                                           + " " + j.isAfter(i));
                    }
                }
                """);
        contains(cs, "!(((DateTime) a) < b)");
        contains(cs, "DateTimeOffset.FromUnixTimeSeconds(100)");
    }

    /** The boxed types' String constructors and List.lastIndexOf: Java's run and .NET's print the same. */
    @Test
    public void boxedFromStringAndLastIndexOf() {
        String cs = behaves("boxedFromStringAndLastIndexOf", """
                package org.example.box;
                import java.util.ArrayList;
                import java.util.List;
                public class Box {
                    @SuppressWarnings("removal")
                    public static void main(String[] args) {
                        List<String> stack = new ArrayList<>(List.of("a", "1.5", "a", "12"));
                        float f = new Float(stack.get(1));
                        int i = new Integer(stack.get(3));
                        double d = new Double("2.25");
                        boolean b = new Boolean("TRUE") && !new Boolean("yes");
                        System.out.println(f + " " + i + " " + d + " " + b + " " + stack.lastIndexOf("a") + " "
                                           + stack.lastIndexOf("z") + " " + stack.indexOf("a"));
                    }
                }
                """);
        contains(cs, "float.Parse(stack[1], CultureInfo.InvariantCulture)");
    }

    /** Appendable as StringBuilder (sharpen's choice): append of a CharSequence, a char, a range; Java's run and .NET's print the same. */
    @Test
    public void appendable() {
        String cs = behaves("appendable", """
                package org.example.html;
                import java.io.IOException;
                public class Html {
                    static void tag(Appendable accum, String name, CharSequence body) throws IOException {
                        accum.append('<').append(name).append('>').append(body, 1, 3).append("</").append(name).append('>');
                    }
                    public static void main(String[] args) throws IOException {
                        StringBuilder sb = new StringBuilder();
                        tag(sb, "b", "xyzw");
                        Appendable a = sb.append(' ');
                        a.append("end");
                        System.out.println(sb);
                    }
                }
                """);
        contains(cs, "static void Tag(StringBuilder accum, string name, string body)");
    }

    /** StringTokenizer as the compatibility library's: its delimiters, returnDelims, nextToken(delim), countTokens. */
    @Test
    public void stringTokenizer() {
        behaves("stringTokenizer", """
                package org.example.tokens;
                import java.util.StringTokenizer;
                public class Tokens {
                    public static void main(String[] args) {
                        StringBuilder sb = new StringBuilder();
                        StringTokenizer t = new StringTokenizer("  a b\tc  ");
                        sb.append(t.countTokens()).append(':');
                        while (t.hasMoreTokens()) sb.append(t.nextToken()).append('|');
                        StringTokenizer u = new StringTokenizer("x=1;y=2", "=;", true);
                        while (u.hasMoreElements()) sb.append(u.nextElement()).append('|');
                        StringTokenizer v = new StringTokenizer("p.q,r", ".");
                        sb.append(v.nextToken()).append('/').append(v.nextToken(",")).append('/').append(v.nextToken());
                        System.out.println(sb);
                    }
                }
                """);
    }
}
