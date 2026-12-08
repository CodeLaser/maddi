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
package io.codelaser.maddi.run.j2cs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.print.csharp.CSharpMappingFile;
import io.codelaser.maddi.util.corpus.Corpora;

/** sharpen's configurator directives as {@code .csmap} lines (CodeLaser/maddi#245). */
public class TestSharpenDirectives {

    private static final String CONFIG = """
            public class SharpenConfigMapping implements MappingConfiguration {
                public void applyMappingConfiguration(MappingConfigurator configurator) {
                    configurator.mapType("java.util.StringTokenizer", "iText.Commons.Utils.StringTokenizer");
                    configurator.mapType("java.util.LinkedHashMap<,>", "iText.Commons.Utils.LinkedDictionary");
                    configurator.mapType("java.util.Collections", "iText.Commons.Utils.JavaCollectionsUtil");
                    configurator.mapType("java.util.Timer", "System.Threading.Timer");
                    configurator.mapType("com.itextpdf.a.IASN1Primitive", "iText.A.IAsn1Object");
                    configurator.mapType("com.itextpdf.a.Translated", "iText.A.Other");
                    configurator.mapType("com.itextpdf.a.nodes.Document.OutputSettings", "iText.A.Nodes.OutputSettings");
                    configurator.mapType("com.itextpdf.a.Evaluator.Matches", "MatchesElement");
                    configurator.mapType("java.lang.Character.UnicodeScript", "iText.Commons.Utils.UnicodeScript?");
                    configurator.mapMethod("java.lang.Integer.toOctalString", "iText.Commons.Utils.JavaUtil.IntegerToOctalString", false);
                    configurator.mapMethod("java.lang.String.replaceAll", "iText.Commons.Utils.StringUtil.ReplaceAll");
                    configurator.mapMethod("java.lang.String.String(byte[], java.nio.charset.Charset)", "iText.Commons.Utils.JavaUtil.getStringForBytes", false);
                    configurator.mapMethod("java.util.Arrays.binarySearch", "iText.Commons.Utils.JavaUtil.ArraysBinarySearch",
                            false);
                    configurator.mapMethod("java.io.InputStream.read(byte[])", "JRead");
                    configurator.mapMethod("com.itextpdf.io.codec.TIFFField.getType", "GetFieldType");
                    configurator.mapField("java.nio.charset.StandardCharsets.ISO_8859_1", "iText.Commons.Utils.EncodingUtil.ISO_8859_1");
                    configurator.mapProperty("java.util.Map.Entry.getKey", "Key");
                    configurator.mapMemberToInvocationsChain("java.util.Map.containsValue", "Values.Contains", MemberKind.Method);
                    configurator.addCustomUsingForMethodInvocation("java.io.InputStream.read(byte[])", Collections.singletonList("iText.Commons.Internal.Runtime"));
                    configurator.removeMethod("com.itextpdf.io.source.RandomAccessFileOrArray.readUTF");
                    configurator.mapStringLiteral("a" + "b", "c");
                    Arrays.asList(
                            // java.io
                            "java.io.InputStream.read(byte[],int,int)",
                            "java.util.Map.get"
                    ).forEach(method -> configurator.addCustomUsingForMethodInvocation(method,
                            Collections.singletonList("iText.Commons.Internal.Runtime")));
                    configurator.mapMethod("java.io.InputStream.read(byte[],int,int)", "JRead");
                    configurator.mapMethod("java.util.LinkedList.add", "AddLast");
                    configurator.mapMethod("com.itextpdf.a.Node.partialClone", "MemberwiseClone");
                    configurator.removeMethod("com.itextpdf.a.Node.partialClone", true);
                    configurator.mapMethod("com.itextpdf.a.Node.clone", "MemberwiseClone");
                    configurator.mapMemberToInvocationsChain(
                            "java.security.GeneralSecurityException.GeneralSecurityException(java.lang.String)",
                            "iText.Bouncycastleconnector.BouncyCastleFactoryCreator.GetFactory().CreateGeneralSecurityException",
                            MemberKind.Method);
                    configurator.unwrapInvocation("com.itextpdf.a.Factory.createHolder");
                    configurator.unwrapInvocation("com.itextpdf.a.Factory.createResp"
                            + "(com.itextpdf.a.IResponse)");
                }
            }
            """;

    @Test
    public void parse() {
        List<SharpenDirectives.Call> calls = SharpenDirectives.parse(CONFIG);
        assertEquals(31, calls.size());
        assertEquals(new SharpenDirectives.Call("addCustomUsingForMethodInvocation", List.of("java.util.Map.get",
                "Collections.singletonList(\"iText.Commons.Internal.Runtime\")")), calls.get(1));
        assertEquals(new SharpenDirectives.Call("mapMethod", List.of("java.util.Arrays.binarySearch",
                "iText.Commons.Utils.JavaUtil.ArraysBinarySearch", "false")), calls.get(14));
        assertEquals(new SharpenDirectives.Call("addCustomUsingForMethodInvocation", List.of(
                "java.io.InputStream.read(byte[])", "Collections.singletonList(\"iText.Commons.Internal.Runtime\")")),
                calls.get(20));
        assertEquals(List.of("ab", "c"), calls.get(22).arguments());
    }

    @Test
    public void lines() {
        SharpenDirectives d = new SharpenDirectives(Set.of("com.itextpdf.a.IASN1Primitive")::contains);
        d.read(SharpenDirectives.parse(CONFIG));
        String lines = d.lines();
        assertTrue(lines.contains("pascal java.util.StringTokenizer -> StringTokenizer using iText.Commons.Utils\n"), lines);
        // a JDK type maddi's own mapping knows, which sharpen gives iText's own counterpart: sharpen's, as iText's
        // hand-written C# takes it; but a utility class of static methods stays maddi's
        assertTrue(lines.contains("type java.util.LinkedHashMap -> LinkedDictionary using iText.Commons.Utils\n"), lines);
        assertTrue(!lines.contains("java.util.Collections ->"), lines);
        assertTrue(lines.contains("type java.util.Timer -> Timer using System.Threading\n"), lines);
        // Integer.toOctalString has maddi's own rule since e4b43d0ef (Convert.ToString($1, 8)), which stays
        assertTrue(!lines.contains("member java.lang.Integer.toOctalString"), lines);
        // a JDK method maddi's own mapping has rules for stays maddi's: String.replaceAll, InputStream.read, Map's
        assertTrue(!lines.contains("member java.lang.String.replaceAll"), lines);
        assertTrue(!lines.contains("member java.io.InputStream.read"), lines);
        // maddi's LinkedList is a List, whose Add is Collection.add's: not sharpen's AddLast
        assertTrue(!lines.contains("member java.util.LinkedList.add"), lines);
        // a mapMethod to a .NET protocol member renames the calls of a method removeMethod leaves out, and only those
        assertTrue(lines.contains("rename com.itextpdf.a.Node.partialClone -> MemberwiseClone\nremove com.itextpdf.a.Node.partialClone\n"), lines);
        assertTrue(!lines.contains("rename com.itextpdf.a.Node.clone"), lines);
        assertTrue(!lines.contains("member java.util.Map.Entry.getKey") && !lines.contains("member java.util.Map.containsValue"), lines);
        // a String of bytes is maddi's own rule (the charset's GetString), not sharpen's JavaUtil.GetStringForBytes
        assertTrue(!lines.contains("member java.lang.String.new(byte[],Charset)"), lines);
        // a constructor's chain, as a static method's: the call from its namespace's first type
        assertTrue(lines.contains("member java.security.GeneralSecurityException.new(String) -> "
                + "BouncyCastleFactoryCreator.GetFactory().CreateGeneralSecurityException($*) using iText.Bouncycastleconnector\n"), lines);
        // an unwrapped call is its one argument: by its signature, else by arity 1
        assertTrue(lines.contains("member com.itextpdf.a.Factory.createHolder/1 -> $1\n"), lines);
        assertTrue(lines.contains("member com.itextpdf.a.Factory.createResp(IResponse) -> $1\n"), lines);
        // sharpen's KeyStore, a list of iText's certificates: maddi's own line, the type argument qualified
        assertTrue(lines.contains("type java.security.KeyStore -> List<iText.Commons.Bouncycastle.Cert.IX509Certificate> "
                + "using System.Collections.Generic\n"), lines);
        // Arrays.binarySearch has maddi's own rules (JavaArrays.BinarySearch, Java's order), which stay; a method of
        // all arities is one line
        assertTrue(!lines.contains("member java.util.Arrays.binarySearch"), lines);
        assertTrue(lines.contains("member java.io.PrintStream.print -> $0.Write($*)\n"), lines);
        assertTrue(lines.contains("field java.nio.charset.StandardCharsets.ISO_8859_1 -> EncodingUtil.ISO_8859_1 using iText.Commons.Utils\n"), lines);
        // a translated method's mapMethod to a name renames it
        assertTrue(lines.contains("rename com.itextpdf.io.codec.TIFFField.getType -> GetFieldType\n"), lines);
        // a translated type's mapType renames it, in its own namespace
        assertTrue(lines.contains("rename com.itextpdf.a.Translated -> Other\n"), lines);
        // a nested one's to its namespace hoists it; to a simple name renames it where it is
        assertTrue(lines.contains("hoist com.itextpdf.a.nodes.Document.OutputSettings -> OutputSettings\n"), lines);
        assertTrue(lines.contains("rename com.itextpdf.a.Evaluator.Matches -> MatchesElement\n"), lines);
        // a JDK enum maddi knows, which sharpen gives iText's counterpart: sharpen's (no utility class)
        assertTrue(lines.contains("pascal java.lang.Character.UnicodeScript -> UnicodeScript using iText.Commons.Utils\n"), lines);
        assertEquals("iText.A.IAsn1Object", d.counterparts().get("com.itextpdf.a.IASN1Primitive"));
        assertTrue(d.summary().contains("removeMethod 2 converted, 0 not"), d.summary());
        assertTrue(lines.contains("remove com.itextpdf.io.source.RandomAccessFileOrArray.readUTF\n"), lines);
        CSharpMappingFile.parse("mapping t:t\n" + lines, "t.csmap");
    }

    /** The whole mapping of commons and io, where the checkouts are: a valid {@code .csmap}. */
    @Test
    public void itext() throws java.io.IOException {
        Path core = Corpora.oss("itext-core").dir();
        Path dotnet = Corpora.oss("itext-dotnet").dir();
        Assumptions.assumeTrue(Files.isDirectory(core) && Files.isDirectory(dotnet), "no itext checkouts");
        ItextSharpen sharpen = ItextSharpen.of(core, dotnet, List.of("commons", "io"));
        CSharpMappingFile.parse(sharpen.mapping(), "itext-sharpen.csmap");
        assertEquals(io.codelaser.maddi.cst.print.csharp.CSharpProgram.Bytes.UNSIGNED, sharpen.bytes());
        // maddi's Arrays.asList (a List, as maddi has java.util.List); sharpen's Pattern.matcher, which gives iText's
        // Matcher where maddi's gives its own JavaMatcher
        assertTrue(!sharpen.mapping().contains("member java.util.Arrays.asList"), sharpen.mapping());
        assertTrue(sharpen.mapping().contains("member java.util.regex.Pattern.matcher"), sharpen.mapping());
        // the AWT overloads: under #if, as sharpen has them
        assertTrue(sharpen.mapping().contains(
                "condition com.itextpdf.io.image.ImageDataFactory.create(Image,Color) -> !NETSTANDARD2_0\n"), sharpen.mapping());
        // a translated type sharpen renames, as the hand-written IBouncyCastleFactory names it
        assertTrue(sharpen.mapping().contains(
                "rename com.itextpdf.commons.bouncycastle.asn1.IASN1Encodable -> IAsn1Encodable\n"), sharpen.mapping());
        assertTrue(sharpen.mapping().contains(
                "rename com.itextpdf.commons.bouncycastle.asn1.IASN1Primitive -> IAsn1Object\n"), sharpen.mapping());
        // Date is DateTime (a left-out type's static method renamed, DateTimeUtil.GetCurrentUtcTime, needs the sources'
        // static-ness, which this test has not: the commons ratchet has it)
        assertTrue(sharpen.mapping().contains("type java.util.Date -> DateTime using System\n"), sharpen.mapping());
        // and sharpen's file of it, IAsn1Object.cs, is the translation's counterpart, not hand-written beside it
        assertTrue(sharpen.handWritten().stream().noneMatch(p -> p.endsWith("asn1/IAsn1Object.cs")));
        assertTrue(sharpen.counterparts().get("commons").stream().anyMatch(p -> p.endsWith("asn1/IAsn1Object.cs")));
        // kernel: sharpen's namespace for the clipper package is ClipperLib; ClipperBridge is translated, not
        // itext-dotnet's (which is sharpen's translation of it); the left-out IClipper's nested types are counterparts
        ItextSharpen kernel = ItextSharpen.of(core, dotnet, List.of("commons", "io", "kernel"));
        CSharpMappingFile.parse(kernel.mapping(), "itext-kernel-sharpen.csmap");
        // to read: what the kernel ratchet's translation is given
        Files.createDirectories(Path.of("build/j2cs"));
        Files.writeString(Path.of("build/j2cs/itext-kernel-sharpen.csmap"), kernel.mapping());
        assertTrue(kernel.handWritten().stream().noneMatch(p -> p.endsWith("clipperlib/ClipperBridge.cs")));
        // a nested target: FileUtil is a type, not a namespace
        assertTrue(kernel.mapping().contains("pascal java.io.FileFilter -> FileUtil.IFileFilter using iText.Commons.Utils\n"));
        // a translated method sharpen renames: PdfObject.getType() would hide object's GetType()
        assertTrue(kernel.mapping().contains("rename com.itextpdf.kernel.pdf.PdfObject.getType -> GetObjectType\n"));
        // a static method's invocation chain: MessageDigest.getInstance is the factory's CreateIDigest
        assertTrue(kernel.mapping().contains("member java.security.MessageDigest.getInstance(String) -> "
                + "BouncyCastleFactoryCreator.GetFactory().CreateIDigest($*) using iText.Bouncycastleconnector\n"),
                kernel.mapping());
        // IExternalDecryptionProcess is not in iText's C#: the parameters and fields of it are left out
        assertTrue(kernel.mapping().contains("parameters com.itextpdf.kernel.pdf.PdfEncryption.new(PdfDictionary,Key,"
                                             + "Certificate,String,IExternalDecryptionProcess) -> 1, 2, 3\n"), kernel.mapping());
        assertTrue(kernel.mapping().contains(
                "parameters com.itextpdf.kernel.crypto.securityhandler.EncryptionUtils.fetchEnvelopedData -> 1, 2, 5\n"));
        assertTrue(kernel.mapping().contains("remove com.itextpdf.kernel.pdf.ReaderProperties.externalDecryptionProcess\n"));
        // removeMethod with a signature: the AWT constructor alone. correctWavFile's calls are JavaUtil.CorrectWavFile
        // (mapMethod) where the Java sources say it is static: the ratchet's, not this test's
        assertTrue(kernel.mapping().contains("remove com.itextpdf.kernel.colors.DeviceRgb.new(Color)\n"), kernel.mapping());
        assertTrue(kernel.mapping().contains("remove com.itextpdf.kernel.pdf.annot.PdfSoundAnnotation.correctWavFile\n"));
        assertTrue(kernel.handWritten().stream().anyMatch(p -> p.endsWith("clipperlib/Clipper.cs")));
        // LinkedHashMap is iText's LinkedDictionary: get is maddi's Get, not ambiguous with iText's extension
        assertTrue(kernel.mapping().contains("member java.util.LinkedHashMap.get/1 -> JavaCollections.Get($0, $1)"
                                             + " using Maddi.JavaCompat\n"), kernel.mapping());
        // a left-out type sharpen gives a generic .NET type, by mapType or by a using alias
        assertTrue(kernel.mapping().contains("type com.itextpdf.kernel.pdf.canvas.parser.clipper.Path -> List<iText.Kernel.Pdf"
                + ".Canvas.Parser.ClipperLib.IntPoint> using System.Collections.Generic\n"), kernel.mapping());
        assertTrue(kernel.mapping().contains("type com.itextpdf.kernel.pdf.canvas.parser.clipper.Paths -> System."
                + "Collections.Generic.List<System.Collections.Generic.List<iText.Kernel.Pdf.Canvas.Parser.ClipperLib."
                + "IntPoint>>\n"), kernel.mapping());
        // a left-out file whose C# is in another file: PolyNode in itext-dotnet's Clipper.cs
        assertTrue(kernel.mapping().contains("pascal com.itextpdf.kernel.pdf.canvas.parser.clipper.PolyNode -> PolyNode"
                                             + " using iText.Kernel.Pdf.Canvas.Parser.ClipperLib\n"), kernel.mapping());
        assertTrue(kernel.mapping().contains("pascal com.itextpdf.kernel.pdf.canvas.parser.clipper.ClipperOffset"
                                             + " -> ClipperOffset using iText.Kernel.Pdf.Canvas.Parser.ClipperLib\n"));
        assertTrue(kernel.mapping().contains("pascal com.itextpdf.kernel.pdf.canvas.parser.clipper.IClipper.PolyType"
                                             + " -> PolyType using iText.Kernel.Pdf.Canvas.Parser.ClipperLib\n"));
        assertTrue(kernel.mapping().contains("pascal com.itextpdf.kernel.pdf.canvas.parser.clipper.Point.LongPoint"
                                             + " -> IntPoint using iText.Kernel.Pdf.Canvas.Parser.ClipperLib\n"));
        System.out.println(sharpen.summary());
        System.out.println(sharpen.notFound().size() + " not found: " + sharpen.notFound());
        System.out.println(sharpen.mapping().lines().count() + " lines");
    }

    /** A later directive of the same type or member replaces an earlier one, as in sharpen's configurator. */
    @Test
    public void lastWins() {
        List<SharpenDirectives.Call> calls = SharpenDirectives.lastWins(SharpenDirectives.parse("""
                public class SharpenConfigMapping implements MappingConfiguration {
                    public void applyMappingConfiguration(MappingConfigurator configurator) {
                        configurator.mapType("com.itextpdf.a.Digest", "Org.BouncyCastle.Security.DigestUtilities");
                        configurator.mapMethodParametersOrder("com.itextpdf.a.Pkcs.Pkcs(java.lang.String,"
                                + "java.lang.String,boolean)", "1, 3");
                        configurator.mapType("com.itextpdf.a.Digest", "iText.A.Digest");
                        configurator.mapMethodParametersOrder("com.itextpdf.a.Pkcs.Pkcs(java.lang.String,java.lang.String,"
                                + "boolean)", "1, 2, 3");
                        configurator.mapType("com.itextpdf.a.Other", "iText.A.Other");
                    }
                }
                """));
        assertEquals(3, calls.size(), calls.toString());
        assertEquals(List.of("com.itextpdf.a.Digest", "iText.A.Digest"), calls.get(0).arguments());
        assertEquals("1, 2, 3", calls.get(1).arguments().get(1));
        assertEquals("com.itextpdf.a.Other", calls.get(2).arguments().getFirst());
        // a helper's directives where it is called, not where it is declared: commons' mapBouncyCastle
        List<SharpenDirectives.Call> helper = SharpenDirectives.lastWins(SharpenDirectives.parse("""
                public class SharpenConfigMapping implements MappingConfiguration {
                    public void applyMappingConfiguration(MappingConfigurator configurator) {
                        configurator.mapType("java.util.Timer", "System.Threading.Timer");
                        mapBouncyCastle(configurator);
                        configurator.mapType("java.security.cert.X509Certificate", "iText.A.IX509Certificate");
                    }

                    private void mapBouncyCastle(MappingConfigurator configurator) {
                        configurator.mapType("java.security.cert.X509Certificate", "Org.BouncyCastle.X509.X509Certificate");
                        configurator.mapType("java.math.BigInteger", "Org.BouncyCastle.Math.BigInteger");
                    }
                }
                """));
        assertEquals(List.of("java.util.Timer", "java.math.BigInteger", "java.security.cert.X509Certificate"),
                helper.stream().map(c -> c.arguments().getFirst()).toList(), helper.toString());
        assertEquals("iText.A.IX509Certificate", helper.get(2).arguments().get(1));
    }
}
