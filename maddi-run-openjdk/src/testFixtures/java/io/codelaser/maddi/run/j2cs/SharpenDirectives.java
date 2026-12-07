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

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.type.ParameterizedType;

/**
 * The directives of an itext-core module's {@code src/sharpenconfig} ({@code configurator.mapType(...)}, ...), read
 * from its Java source, and written as {@code .csmap} lines (CodeLaser/maddi#245). sharpen's configurator is Java
 * code; the directives are calls with string literal arguments, which is what is read: a call whose arguments are
 * not literals ({@code addCustomUsingForMethodInvocation(..., Collections.singletonList(...))}) keeps its literals.
 * <ul>
 *   <li>{@code mapType(from, to)}: not for a JDK type maddi's own mapping has a BCL type or rules for (they know the
 *   C# type: sharpen's {@code JavaCollectionsUtil.EmptyList()} needs the type argument they write), but for one it
 *   has only a compatibility class for (iText's hand-written class takes its place); otherwise a library type is {@code pascal} when {@code to} is iText's or Bouncy Castle's (a
 *   hand-written class whose members are the Java ones in PascalCase), {@code type} otherwise; a left-out iText type's
 *   {@code to} names its hand-written counterpart ({@link #counterparts});</li>
 *   <li>{@code mapMethod(from, to)}: {@code to} qualified, a static method the call becomes, the receiver of an
 *   instance method its first argument; {@code to} a name, the method renamed; a constructor is
 *   {@code Owner.Owner(...)};</li>
 *   <li>{@code mapProperty(getter, Name)}, {@code mapField(from, to)}, {@code mapMemberToInvocationsChain(from,
 *   chain, kind)}; none of these for a JDK method maddi's own mapping has rules for, on a type it maps to the BCL:
 *   maddi's rule fits maddi's types;</li>
 *   <li>{@code addCustomUsingForMethodInvocation(method, [namespace])}: the namespace a mapped call's template uses
 *   (an extension method's, such as {@code JRead});</li>
 *   <li>{@code removeMethod(method)} of the program's: {@code remove}, the method left out, one overload where the
 *   directive has a signature (of a JDK method, whose calls sharpen leaves out, not yet); with a {@code mapMethod}
 *   to another type's method, its calls are that method's;</li>
 *   <li>{@code addIfPreprocessorDirectiveCondition(method, condition)} of the program's: {@code condition}, the
 *   method under {@code #if};</li>
 *   <li>{@code mapMethodParametersOrder(method, "1, 2")} of the program's: {@code parameters}, the parameters kept;</li>
 *   <li>{@code removeField(field)} of the program's: {@code remove}, the field and its assignments left out;</li>
 *   <li>{@code ignoreSuperInterface(interface)}: {@code ignore}, the interface left out of every base list (the
 *   form with a type, the interface left out of that type's alone, not yet);</li>
 *   <li>{@code mapByteToSbyte(false)}: not a mapping but the printer's policy, Java's byte as C#'s unsigned byte
 *   ({@link #unsignedBytes}).</li>
 * </ul>
 * Whether a JDK method is static, and its arities, come from the JDK by reflection: a member key is the method's
 * arity ({@code /N}) or the directive's signature. A directive about a translated iText type (a member renamed or
 * removed, a type renamed) is not one a library mapping can carry, nor are the delegates, the preprocessor
 * conditions and the naming options: they are counted, by directive, as not converted.
 */
final class SharpenDirectives {

    /** One configurator call: the directive and its arguments, a string literal's value or the argument's text. */
    record Call(String directive, List<String> arguments) {
    }

    /**
     * The JDK types maddi's own mapping, {@code jdk-bcl.csmap}, has a BCL type or member rules for. Not those it maps
     * to a compatibility class of its own ({@code pascal}: AtomicLong, Matcher): there iText's hand-written class is
     * the counterpart, and sharpen's directives return it ({@code Pattern.matcher} is iText's {@code Matcher}).
     */
    private static final Set<String> MADDI_JDK_TYPES = maddiJdk(false);

    /** The JDK types maddi maps to a compatibility class of its own ({@code pascal}: AtomicLong, Matcher). */
    private static final Set<String> MADDI_COMPAT_TYPES = maddiCompat();

    /**
     * The methods of those types maddi's own mapping has member rules for, {@code java.util.Arrays.asList}: maddi's
     * rule fits maddi's types, where sharpen's target ({@code JavaUtil.ArraysAsList}, an {@code IList}) need not.
     */
    private static final Set<String> MADDI_JDK_MEMBERS = maddiJdk(true);

    private static Set<String> maddiCompat() {
        try (var in = io.codelaser.maddi.cst.print.csharp.CSharpMappingFile.class.getResourceAsStream("jdk-bcl.csmap")) {
            if (in == null) throw new IllegalStateException("no jdk-bcl.csmap");
            Set<String> compat = new HashSet<>();
            Matcher m = Pattern.compile("(?m)^pascal\\s+([\\w.$]+)").matcher(
                    new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            while (m.find()) compat.add(m.group(1));
            return Set.copyOf(compat);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static Set<String> maddiJdk(boolean members) {
        try (var in = io.codelaser.maddi.cst.print.csharp.CSharpMappingFile.class.getResourceAsStream("jdk-bcl.csmap")) {
            if (in == null) throw new IllegalStateException("no jdk-bcl.csmap");
            Set<String> types = new HashSet<>();
            Set<String> memberKeys = new HashSet<>();
            Set<String> compat = new HashSet<>();
            Matcher m = Pattern.compile("(?m)^(type|plain|pascal|member|statement|field)\\s+([\\w.$]+)").matcher(
                    new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            while (m.find()) {
                String key = m.group(2);
                boolean isType = Set.of("type", "plain", "pascal").contains(m.group(1));
                types.add(isType ? key : key.substring(0, Math.max(0, key.lastIndexOf('.'))));
                if ("pascal".equals(m.group(1))) compat.add(key);
                if ("member".equals(m.group(1)) || "statement".equals(m.group(1))) memberKeys.add(key);
            }
            // the rules maddi chooses per call, Arrays.asList's
            io.codelaser.maddi.cst.print.csharp.CSharpLibraries.jdkChooserKeys()
                    .forEach(k -> memberKeys.add(k.replaceAll("[/(].*", "")));
            types.removeAll(compat);
            if (!members) return Set.copyOf(types);
            memberKeys.removeIf(k -> !types.contains(k.substring(0, Math.max(0, k.lastIndexOf('.')))));
            return Set.copyOf(memberKeys);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private final Predicate<String> excluded;
    private final Function<String, TypeInfo> sources;
    private final Map<String, String> typeTargets = new LinkedHashMap<>();
    /** The JDK types whose iText counterpart sharpen's mapType names, and which keep it ({@link #sharpenKeeps}). */
    private final Set<String> sharpenTypes = new HashSet<>();
    private final Map<String, List<String>> customUsings = new HashMap<>();
    /** The directives of which a later one, of the same member or type, replaces an earlier one. */
    private static final Set<String> REPLACED = Set.of("mapType", "mapMethod", "mapProperty", "mapField",
            "mapMethodParametersOrder", "mapMemberToInvocationsChain");

    /**
     * The calls, a directive that a later one of the same member or type replaces left out: the configurator is a map,
     * the last directive is the one sharpen applies (sign's BouncyCastleDigest, mapped to DigestUtilities and then to
     * iText's own BouncyCastleDigest; PdfPKCS7's constructor, its parameters "1, 2, 3, 6" and then "1, 2, 3, 5, 6").
     */
    static List<Call> lastWins(List<Call> calls) {
        Map<String, Integer> last = new HashMap<>();
        for (int i = 0; i < calls.size(); i++) {
            Call c = calls.get(i);
            if (REPLACED.contains(c.directive()) && !c.arguments().isEmpty()) {
                last.put(c.directive() + " " + c.arguments().getFirst().replaceAll("\\s+", ""), i);
            }
        }
        List<Call> kept = new ArrayList<>();
        for (int i = 0; i < calls.size(); i++) {
            Call c = calls.get(i);
            if (REPLACED.contains(c.directive()) && !c.arguments().isEmpty()
                && last.get(c.directive() + " " + c.arguments().getFirst().replaceAll("\\s+", "")) != i) {
                continue;
            }
            kept.add(c);
        }
        return kept;
    }

    /** {@code addCustomUsingDeclaration}'s aliases, {@code Paths = List<List<IntPoint>>}: the name to the type. */
    private final Map<String, String> aliases = new HashMap<>();
    private final Set<String> keys = new HashSet<>();
    /** mapMethod of a program method to a .NET protocol member (MemberwiseClone), not a rename by itself. */
    private final Map<String, String> protocolRenames = new HashMap<>();
    private final StringBuilder lines = new StringBuilder();
    private final Map<String, int[]> counts = new TreeMap<>();
    private boolean unsignedBytes;

    /**
     * sharpen's own mapping, which the configuration relies on and does not repeat: those the judge asked for.
     * {@code mapType} makes a {@code PrintStream} iText's {@code FormattingStreamWriter}, a {@code TextWriter}, on
     * which {@code print} is {@code Write}; itext-dotnet's hand-written code throws {@code EndOfStreamException};
     * sharpen's {@code ByteArrayOutputStream} is a {@code MemoryStream}, which iText's own extends.
     */
    private static final List<String[]> BUILT_INS = List.of(
            new String[]{"type java.io.EOFException", "EndOfStreamException using System.IO"},
            new String[]{"member java.io.PrintStream.print", "$0.Write($*)"},
            new String[]{"member java.io.PrintStream.println", "$0.WriteLine($*)"},
            new String[]{"member java.io.PrintWriter.print", "$0.Write($*)"},
            new String[]{"member java.io.PrintWriter.println", "$0.WriteLine($*)"},
            // sharpen's ByteArrayOutputStream is a MemoryStream (iText's own extends it, and the hand-written
            // MemoryLimitsAwareOutputStream, which MemoryLimitsAwareFilter returns as one)
            new String[]{"type java.io.ByteArrayOutputStream", "MemoryStream using System.IO"},
            new String[]{"member java.io.ByteArrayOutputStream.toByteArray/0", "$0.ToArray()"},
            new String[]{"member java.io.ByteArrayOutputStream.write(int)", "$0.WriteByte(unchecked((byte) @1))"},
            // on iText's own: sharpen's JReset; on any other, a MemoryStream's
            new String[]{"member java.io.ByteArrayOutputStream.reset/0 ?receiverSubtype=com.itextpdf.io.source.ByteArrayOutputStream",
                    "$0.JReset() using iText.Commons.Internal.Runtime"},
            new String[]{"member java.io.ByteArrayOutputStream.size/0", "(int) $0.Length"},
            new String[]{"member java.io.ByteArrayOutputStream.reset/0", "$0.SetLength(0)"},
            // sharpen's LinkedHashMap is iText's LinkedDictionary, whose members are Java's in PascalCase: get is maddi's
            // Get, called as a static method, since iText.Commons.Internal.Runtime's Get would be ambiguous with it
            new String[]{"member java.util.LinkedHashMap.get/1", "JavaCollections.Get($0, $1) using Maddi.JavaCompat"},
            // sharpen's Map.keySet() is Keys and entrySet() the dictionary itself, which iText's Properties has too
            new String[]{"member java.util.Properties.keySet/0", "$0.Keys"},
            new String[]{"member java.util.Properties.entrySet/0", "$0"},
            // sharpen's File is FileInfo, which iText's hand-written C# takes and gives (FileUtil.CreateTempFile)
            new String[]{"type java.io.File", "FileInfo using System.IO"},
            new String[]{"member java.io.File.new(String)", "new FileInfo($1) using System.IO"},
            new String[]{"member java.io.File.getAbsolutePath/0", "$0.FullName"},
            new String[]{"member java.io.File.getName/0", "$0.Name"},
            new String[]{"member java.io.File.exists/0", "$0.Exists"},
            new String[]{"member java.io.File.length/0", "$0.Length"},
            new String[]{"member java.io.File.toURI/0", "new Uri($0.FullName) using System"},
            // the parent a FileInfo too, as File's is a File; null at the root, as Java's. No pattern variable: two in one
            // scope would clash
            new String[]{"member java.io.File.getParentFile/0",
                    "($0.DirectoryName == null ? null : new FileInfo($0.DirectoryName))"},
            new String[]{"member java.io.File.getParent/0", "$0.DirectoryName"},
            // X509Certificate is iText's hand-written IX509Certificate, whose name for it is GetTbsCertificate; no
            // directive says so
            new String[]{"member java.security.cert.X509Certificate.getTBSCertificate/0", "$0.GetTbsCertificate()"},
            // commons' mapType of KeyStore, List<IX509Certificate>, which iText's hand-written SignUtils.GetCertificates
            // takes: its type argument a bare name, whose namespace the directive does not give, here qualified (a type
            // line has one namespace)
            new String[]{"type java.security.KeyStore",
                    "List<iText.Commons.Bouncycastle.Cert.IX509Certificate> using System.Collections.Generic"},
            // commons' mapType of Signature, iText's ISigner, whose sign and verify are GenerateSignature and
            // VerifySignature (itext-dotnet's PrivateKeySignature, PdfPKCS7); no directive says so
            new String[]{"member java.security.Signature.sign/0", "$0.GenerateSignature()"},
            new String[]{"member java.security.Signature.verify/1", "$0.VerifySignature($1)"},
            // iText's hand-written IX509Certificate gives the extended key usages as a non-generic IList of strings, or
            // null as Java's: the list of strings Java's List<String> is
            new String[]{"member java.security.cert.X509Certificate.getExtendedKeyUsage/0",
                    "$0.GetExtendedKeyUsage()?.Cast<string>().ToList() using System.Linq"},
            // a certificate's principal is iText's IX500Name, whose name is its ToString() (itext-dotnet's
            // VerificationOK); a CRL entry's reason its GetReason() (CRLValidator)
            new String[]{"member java.security.Principal.getName/0", "$0.ToString()"},
            new String[]{"member javax.security.auth.x500.X500Principal.getName/0", "$0.ToString()"},
            new String[]{"member java.security.cert.X509CRLEntry.getRevocationReason/0", "$0.GetReason()"},
            // iText's hand-written EnumUtil takes the enum as its type argument, not as a Class (sign's KeyUsageExtension)
            new String[]{"member com.itextpdf.io.util.EnumUtil.getAllValuesOfEnum/1",
                    "EnumUtil.GetAllValuesOfEnum<{R0}>() using iText.IO.Util"},
            // sharpen's Calendar is DateTime, which iText's hand-written XMP takes and gives (XMPMetaImpl)
            new String[]{"type java.util.Calendar", "DateTime using System"},
            // and its Date, which iText's hand-written DateTimeUtil takes and gives
            new String[]{"type java.util.Date", "DateTime using System"},
            // Calendar.getTime() is the Date the Calendar is, both DateTime; Date's before and after C#'s comparisons
            // (itext-dotnet's hand-written Before and After extensions do the same)
            new String[]{"member java.util.Calendar.getTime/0", "$0"},
            new String[]{"member java.util.Date.before/1", "($0 < $1)"},
            new String[]{"member java.util.Date.after/1", "($0 > $1)"},
            // sharpen's Stack is C#'s, which iText's hand-written C# takes and gives (PdfCanvas' gsStack); maddi's own is
            // JavaCompat's list
            new String[]{"type java.util.Stack", "Stack using System.Collections.Generic"},
            // sharpen's AWT is System.Drawing, in methods compiled under #if !NETSTANDARD2_0
            new String[]{"type java.awt.Image", "Image using System.Drawing"},
            new String[]{"type java.awt.Color", "Color using System.Drawing"});

    /** @param excluded the iText types left out of the translation, by fully qualified name */
    SharpenDirectives(Predicate<String> excluded) {
        this(excluded, fqn -> null);
    }

    /**
     * @param excluded the iText types left out of the translation, by fully qualified name
     * @param sources  the Java source's type by fully qualified name (null: not known): a left-out type's methods,
     *                 whose static-ness and arities a directive on them needs
     */
    SharpenDirectives(Predicate<String> excluded, Function<String, TypeInfo> sources) {
        this.excluded = excluded;
        this.sources = sources;
        for (String[] b : BUILT_INS) {
            keys.add(b[0]);
            line(b[0] + " -> " + b[1]);
        }
    }

    /** Reads one module's configuration: the calls of all its {@code SharpenConfig*.java} sources, in order. */
    void read(List<Call> all) {
        List<Call> calls = lastWins(all);
        for (Call c : calls) {
            if ("addCustomUsingForMethodInvocation".equals(c.directive()) && c.arguments().size() == 2) {
                String ns = c.arguments().get(1).replaceAll(".*\"(.*)\".*", "$1");
                customUsings.computeIfAbsent(c.arguments().getFirst(), k -> new ArrayList<>()).add(ns);
            }
            if ("addCustomUsingDeclaration".equals(c.directive()) && c.arguments().size() == 2) {
                Matcher m = Pattern.compile("\"(\\w+)\\s*=\\s*([^\"]+)\"").matcher(c.arguments().get(1));
                while (m.find()) aliases.putIfAbsent(m.group(1), m.group(2).strip());
            }
        }
        // first the JDK types sharpen's mapType gives iText's counterpart: their members are sharpen's too
        for (Call c : calls) {
            if ("mapType".equals(c.directive()) && c.arguments().size() >= 2) {
                String from = c.arguments().get(0).replaceAll("<[,\\s]*>", "");
                if (sharpenKeeps(from, c.arguments().get(1))) sharpenTypes.add(from);
            }
        }
        for (Call c : calls) {
            boolean converted = switch (c.directive()) {
                case "mapType" -> mapType(c.arguments());
                case "mapMethod" -> mapMethod(c.arguments());
                case "mapProperty" -> mapProperty(c.arguments());
                case "mapField" -> mapField(c.arguments());
                case "mapMemberToInvocationsChain" -> mapChain(c.arguments());
                case "unwrapInvocation" -> unwrap(c.arguments());
                case "removeMethod" -> removeMethod(c.arguments());
                case "addIfPreprocessorDirectiveCondition" -> condition(c.arguments());
                case "mapMethodParametersOrder" -> parameters(c.arguments());
                case "removeField" -> removeField(c.arguments());
                case "mapFunctionalInterfaceToDelegate" -> delegate(c.arguments());
                case "ignoreSuperInterface" -> c.arguments().size() == 1 && keys.add("ignore " + c.arguments().getFirst())
                                               && line("ignore " + c.arguments().getFirst());
                case "mapByteToSbyte" -> {
                    // false: Java's byte is C#'s byte (CSharpProgram.Bytes.UNSIGNED), the translation's policy
                    unsignedBytes = c.arguments().size() == 1 && "false".equals(c.arguments().getFirst());
                    yield unsignedBytes;
                }
                default -> false;
            };
            counts.computeIfAbsent(c.directive(), k -> new int[2])[converted ? 0 : 1]++;
        }
    }

    /** {@code addCustomUsingDeclaration}'s aliases: {@code Paths} to {@code System.Collections.Generic.List<...>}. */
    Map<String, String> aliases() {
        return aliases;
    }

    /** The {@code mapType} targets of iText types, from without generic markers to the C# type's full name. */
    Map<String, String> counterparts() {
        Map<String, String> m = new LinkedHashMap<>();
        typeTargets.forEach((from, to) -> {
            if (from.startsWith("com.itextpdf.")) m.put(from, to);
        });
        return m;
    }

    /** {@code mapByteToSbyte(false)}: Java's byte is C#'s unsigned byte. */
    boolean unsignedBytes() {
        return unsignedBytes;
    }

    /** The {@code .csmap} lines. */
    String lines() {
        return lines.toString();
    }

    /** Per directive, how many were converted and how many not. */
    String summary() {
        StringBuilder sb = new StringBuilder();
        counts.forEach((d, n) -> sb.append(d).append(' ').append(n[0]).append(" converted, ").append(n[1])
                .append(" not\n"));
        return sb.toString();
    }

    // ---------------------------------------------------------------- the directives

    /**
     * A JDK type maddi's own mapping knows, which sharpen's mapType gives iText's own counterpart: sharpen's, as iText's
     * hand-written C# takes and gives that counterpart ({@code MessageDigest} is {@code IMessageDigest}, which
     * {@code DigestAlgorithms} hands out). Not a utility class of static methods ({@code Collections}): there the
     * mapping only redirects calls, and maddi's rules write the type arguments sharpen's
     * ({@code JavaCollectionsUtil.EmptyList()}) need. A JDK type maddi does not know is sharpen's anyway.
     */
    private static boolean sharpenKeeps(String from, String to) {
        Class<?> cls = jdkClass(from);
        if (cls == null || !MADDI_JDK_TYPES.contains(from) || !to.startsWith("iText.")) return false;
        // an enum's public methods are static too (values, of): no utility class (Character.UnicodeScript)
        boolean utility = !cls.isInterface() && !cls.isEnum() && cls.getConstructors().length == 0
                          && Arrays.stream(cls.getDeclaredMethods()).filter(m -> Modifier.isPublic(m.getModifiers()))
                                  .allMatch(m -> Modifier.isStatic(m.getModifiers()));
        return !utility;
    }

    private boolean mapType(List<String> a) {
        if (a.size() < 2) return false;
        String from = a.get(0).replaceAll("<[,\\s]*>", "");
        String to = a.get(1).endsWith("?") ? a.get(1).substring(0, a.get(1).length() - 1) : a.get(1);
        // a left-out type that is a generic .NET type (clipper's Path is List<IntPoint>): ItextSharpen's type line
        if (to.contains("<") && from.startsWith("com.itextpdf.") && excluded.test(from)
            && !typeTargets.containsKey(from)) {
            typeTargets.put(from, to);
            return true;
        }
        // a nested type renamed where it is (Evaluator.Matches is Evaluator.MatchesElement)
        if (from.startsWith("com.itextpdf.") && to.matches("\\w+") && !ItextSharpen.file(from).equals(from.replace('.', '/'))
            && !excluded.test(from) && !typeTargets.containsKey(from) && keys.add("rename " + from)) {
            line("rename " + from + " -> " + to);
            return true;
        }
        if (to.contains("<") || !to.contains(".")) return false;
        if (from.startsWith("com.itextpdf.")) {
            if (typeTargets.containsKey(from)) return false;
            // a left-out type: its counterpart, written by ItextSharpen with the exclusion
            if (excluded.test(from)) {
                typeTargets.put(from, to);
                return true;
            }
            // a translated one, renamed in its own namespace (IASN1Encodable is IAsn1Encodable); or a nested one,
            // declared there (Document.OutputSettings is OutputSettings)
            String file = ItextSharpen.file(from);
            int slash = file.lastIndexOf('/'), dot = to.lastIndexOf('.');
            boolean nested = !file.equals(from.replace('.', '/'));
            if (!to.substring(0, dot).equals(ItextSharpen.namespace(from.substring(0, slash)))
                || !keys.add("rename " + from)) {
                return false;
            }
            typeTargets.put(from, to);
            if (nested) {
                line("hoist " + from + " -> " + to.substring(dot + 1));
            } else if (!to.substring(dot + 1).equals(from.substring(slash + 1))) {
                line("rename " + from + " -> " + to.substring(dot + 1));
            }
            return true;
        }
        // a JDK type maddi's own mapping knows stays maddi's (see sharpenKeeps)
        if (jdkClass(from) == null || MADDI_JDK_TYPES.contains(from) && !sharpenTypes.contains(from)
            || !keys.add("type " + from)) {
            return false;
        }
        typeTargets.put(from, to);
        int dot = namespaceEnd(to);
        // iText's own API is PascalCase; a collection (IdentityDictionary is a Dictionary, LinkedDictionary an
        // IDictionary) keeps maddi's collection rules, but Properties, a Hashtable in Java, is no IDictionary in iText
        Class<?> jdk = jdkClass(from);
        boolean collection = java.util.Collection.class.isAssignableFrom(jdk)
                             || java.util.Map.class.isAssignableFrom(jdk) && !java.util.Properties.class.equals(jdk);
        boolean pascal = !collection && (to.startsWith("iText.") || to.startsWith("Org.BouncyCastle."));
        line((pascal ? "pascal " : "type ") + from + " -> " + to.substring(dot + 1) + " using " + to.substring(0, dot));
        return true;
    }

    /**
     * Where an iText C# type name's namespace ends: before its outer types, which are Java types, left out or known to
     * the sources ({@code iText.Commons.Utils.FileUtil.IFileFilter} is {@code FileUtil.IFileFilter} in
     * {@code iText.Commons.Utils}).
     */
    private int namespaceEnd(String csharpType) {
        int dot = csharpType.lastIndexOf('.');
        if (!csharpType.startsWith("iText.")) return dot;
        while (dot > 0) {
            int previous = csharpType.lastIndexOf('.', dot - 1);
            if (previous < 0) break;
            String owner = csharpType.substring(previous + 1, dot);
            String javaPackage = "com.itextpdf." + csharpType.substring("iText.".length(), previous).toLowerCase(Locale.ROOT);
            String javaType = javaPackage + "." + owner;
            if (!excluded.test(javaType) && sources.apply(javaType) == null) break;
            dot = previous;
        }
        return dot;
    }

    private boolean mapMethod(List<String> a) {
        if (a.size() < 2) return false;
        // a translated iText method renamed (PdfObject.getType is GetObjectType: a GetType() would hide object's)
        String spec = a.get(0);
        String path = spec.contains("(") ? spec.substring(0, spec.indexOf('(')) : spec;
        int lastDot = path.lastIndexOf('.');
        if (spec.startsWith("com.itextpdf.") && !a.get(1).contains(".") && lastDot > 0
            && !excluded.test(path.substring(0, lastDot))) {
            // not a .NET protocol's member, which maddi's own rules decide (close, iterator, clone)
            if (Set.of("Dispose", "GetEnumerator", "MemberwiseClone", "Equals", "GetHashCode", "ToString")
                    .contains(a.get(1))) {
                // unless removeMethod leaves the method out, its calls kept: then they are that member's
                String key = programMethodKey(spec);
                if (key != null) protocolRenames.put(key, a.get(1));
                return false;
            }
            String key = programMethodKey(spec);
            if (key == null || key.contains(".new") || !keys.add("rename " + key)) return false;
            return line("rename " + key + " -> " + a.get(1));
        }
        // a translated iText method's calls written as another type's method (correctWavFile is
        // JavaUtil.CorrectWavFile): the printer follows the rule where a removeMethod leaves the method out
        Member m = spec.startsWith("com.itextpdf.") && lastDot > 0 && !excluded.test(path.substring(0, lastDot))
                ? Member.of(spec, sources) : member(spec);
        if (m == null || maddiMaps(m)) return false;
        String to = a.get(1);
        int dot = to.lastIndexOf('.');
        List<String> usings = new ArrayList<>(customUsings.getOrDefault(a.get(0), List.of()));
        if (dot < 0) {
            // renamed: an instance method's; a static one's owner is whatever type maps the owner, not known here,
            // unless it is a left-out iText type, whose hand-written counterpart has its name (DateTimeUtil's
            // getCurrentTimeDate is GetCurrentUtcTime)
            Boolean isStatic = m.isStatic();
            if (isStatic == null || m.constructor()) return false;
            if (isStatic) {
                if (!spec.startsWith("com.itextpdf.") || lastDot <= 0) return false;
                String owner = path.substring(0, lastDot);
                int ownerDot = owner.lastIndexOf('.');
                if (!excluded.test(owner) || ownerDot < 0 || counterparts().containsKey(owner)) return false;
                usings.addFirst(ItextSharpen.namespace(owner.substring(0, ownerDot)));
                return member(m.key(-1), owner.substring(ownerDot + 1) + "." + to + "($*)", usings);
            }
            return member(m.key(-1), "$0." + to + "($*)", usings);
        }
        String owner = to.substring(0, dot);
        int ownerDot = owner.lastIndexOf('.');
        if (ownerDot < 0 || !Character.isUpperCase(owner.charAt(ownerDot + 1))) return false;
        String call = owner.substring(ownerDot + 1) + "." + pascal(to.substring(dot + 1));
        usings.addFirst(owner.substring(0, ownerDot));
        if (m.constructor() || Boolean.TRUE.equals(m.isStatic())) return member(m.key(-1), call + "($*)", usings);
        if (m.isStatic() == null) return false;
        boolean any = false;
        for (int n : m.arities()) {
            StringBuilder args = new StringBuilder("$0");
            for (int i = 1; i <= n; i++) args.append(", $").append(i);
            any |= member(m.key(n), call + "(" + args + ")", usings);
        }
        return any;
    }

    private boolean mapProperty(List<String> a) {
        if (a.size() < 2) return false;
        Member m = member(a.get(0));
        if (m == null || maddiMaps(m) || m.constructor() || !Boolean.FALSE.equals(m.isStatic())
            || !m.arities().contains(0)) {
            return false;
        }
        return member(m.key(0), "$0." + a.get(1), List.of());
    }

    private boolean mapChain(List<String> a) {
        if (a.size() < 3 || a.get(1).isEmpty()) return false;
        Member m = member(a.get(0));
        if (m == null || maddiMaps(m) || !m.constructor() && m.isStatic() == null) return false;
        boolean property = a.get(2).endsWith("Property");
        if (!m.constructor() && !m.isStatic()) {
            return member(m.key(-1), "$0." + a.get(1) + (property ? "" : "($*)"), List.of());
        }
        // a static method's or a constructor's call is the chain, from its namespace's first type:
        // iText.Bouncycastleconnector.BouncyCastleFactoryCreator.GetFactory().CreateIDigest(...); GeneralSecurityException's
        // constructors are the factory's CreateGeneralSecurityException(...)
        // iText's namespaces start upper case too: the type is the first segment a call follows
        String[] parts = a.get(1).split("\\.");
        int type = -1;
        for (int i = 1; i < parts.length - 1; i++) {
            if (!parts[i].isEmpty() && Character.isUpperCase(parts[i].charAt(0)) && !parts[i].contains("(")
                && (parts[i + 1].contains("(") || i == parts.length - 2)) {
                type = i;
                break;
            }
        }
        if (type < 1) return false;
        String namespace = String.join(".", Arrays.copyOfRange(parts, 0, type));
        String call = String.join(".", Arrays.copyOfRange(parts, type, parts.length));
        return member(m.key(-1), call + (property ? "" : "($*)"), List.of(namespace));
    }

    /**
     * {@code unwrapInvocation(method)}: the call is its one argument, the receiver dropped (iText's factory's
     * {@code createOCSPResp(response)} is the response, whose C# counterpart has the wrapper's members). The key from
     * the spec: its signature if it has one, else the arity 1 an unwrapped call has.
     */
    private boolean unwrap(List<String> a) {
        if (a.size() != 1) return false;
        String spec = a.getFirst().replace(" ", "");
        int paren = spec.indexOf('(');
        String path = paren < 0 ? spec : spec.substring(0, paren);
        if (path.lastIndexOf('.') < 0) return false;
        if (paren < 0) return member(path + "/1", "$1", List.of());
        String signature = Member.simpleSignature(spec.substring(paren + 1, spec.lastIndexOf(')')));
        if (signature.isEmpty() || signature.contains(",")) return false;
        return member(path + "(" + signature + ")", "$1", List.of());
    }

    private boolean mapField(List<String> a) {
        if (a.size() < 2) return false;
        String from = a.get(0);
        int dot = from.lastIndexOf('.');
        String owner = from.substring(0, Math.max(dot, 0));
        if (dot < 0 || !(jdkClass(owner) != null || excluded.test(owner))) return false;
        String to = a.get(1);
        int fieldDot = to.lastIndexOf('.');
        int ownerDot = fieldDot < 0 ? -1 : to.lastIndexOf('.', fieldDot - 1);
        if (ownerDot < 0 || !keys.add("field " + from)) return false;
        line("field " + from + " -> " + to.substring(ownerDot + 1) + " using " + to.substring(0, ownerDot));
        return true;
    }

    /**
     * A JDK method maddi's own mapping has rules for: those, not sharpen's (see {@link #MADDI_JDK_MEMBERS}). Not one
     * that returns a type maddi has a compatibility class for: sharpen's gives iText's counterpart, which the
     * hand-written C# expects ({@code Pattern.matcher} is iText's {@code Matcher}, not maddi's {@code JavaMatcher}).
     */
    private boolean maddiMaps(Member m) {
        return !sharpenTypes.contains(m.owner())
               && (MADDI_JDK_MEMBERS.contains(m.owner() + "." + (m.constructor() ? "new" : m.name()))
                   || !m.constructor() && MADDI_JDK_TYPES.contains(m.owner()) && inheritedRule(m.owner(), m.name()))
               && m.overloads().stream().noneMatch(o -> MADDI_COMPAT_TYPES.contains(o.returnType()));
    }

    /**
     * A JDK type maddi maps whose method maddi has a rule for on a supertype: maddi's C# type takes that rule
     * ({@code LinkedList.add} is {@code Collection.add}, the {@code List}'s {@code Add}, where sharpen's
     * {@code AddLast} is its own {@code LinkedList}'s).
     */
    private static boolean inheritedRule(String owner, String name) {
        Class<?> cls = jdkClass(owner);
        if (cls == null) return false;
        java.util.Deque<Class<?>> todo = new java.util.ArrayDeque<>();
        Set<Class<?>> seen = new HashSet<>();
        todo.add(cls);
        while (!todo.isEmpty()) {
            Class<?> c = todo.poll();
            if (!seen.add(c)) continue;
            if (c != cls && MADDI_JDK_MEMBERS.contains(c.getCanonicalName() + "." + name)) return true;
            if (c.getSuperclass() != null && c.getSuperclass() != Object.class) todo.add(c.getSuperclass());
            todo.addAll(List.of(c.getInterfaces()));
        }
        return false;
    }

    /**
     * {@code removeMethod} of a method of the program: {@code remove}, the method left out, every overload. Not of a
     * JDK method, whose calls sharpen leaves out.
     */
    private boolean removeMethod(List<String> a) {
        // the second argument, true: sharpen's flag for a method whose calls stay, written by a mapMethod
        if (a.isEmpty() || a.size() > 2) return false;
        String key = programMethodKey(a.getFirst());
        if (key == null || !keys.add("remove " + key)) return false;
        // jsoup's private partialClone, left out, its calls MemberwiseClone()
        String protocol = a.size() == 2 && "true".equals(a.get(1).strip()) ? protocolRenames.get(key) : null;
        if (protocol != null && keys.add("rename " + key)) line("rename " + key + " -> " + protocol);
        return line("remove " + key);
    }

    /**
     * {@code mapFunctionalInterfaceToDelegate(type)} of a left-out iText interface ({@code commons.utils.Action}, which
     * mapType makes {@code System.Action}): a call of its one abstract method invokes the delegate,
     * {@code action.execute()} is {@code action()}. A translated one is the printer's to decide.
     */
    private boolean delegate(List<String> a) {
        if (a.size() != 1 || !excluded.test(a.getFirst())) return false;
        TypeInfo t = sources.apply(a.getFirst());
        if (t == null) return false;
        List<MethodInfo> abstracts = t.methods().stream()
                .filter(m -> m.isAbstract() && !m.isStatic() && !m.isDefault()).toList();
        if (abstracts.size() != 1) return false;
        MethodInfo m = abstracts.getFirst();
        return member(a.getFirst() + "." + m.name() + "/" + m.parameters().size(), "$0($*)", List.of());
    }

    /**
     * {@code addIfPreprocessorDirectiveCondition(method, condition)} of a method of the program: {@code condition},
     * the method printed between {@code #if condition} and {@code #endif}.
     */
    private boolean condition(List<String> a) {
        if (a.size() != 2) return false;
        String key = programMethodKey(a.getFirst());
        if (key == null || !keys.add("condition " + key)) return false;
        return line("condition " + key + " -> " + a.get(1));
    }

    /**
     * {@code mapMethodParametersOrder(method, "1, 2, 5")} of a method of the program: {@code parameters}, the
     * parameters it keeps in C#'s order, in its declaration and its calls ({@code PdfEncryption}'s constructor without
     * the {@code IExternalDecryptionProcess}, which iText's C# does not have).
     */
    private boolean parameters(List<String> a) {
        if (a.size() != 2 || !a.get(1).matches("\\s*\\d+(\\s*,\\s*\\d+)*\\s*")) return false;
        String key = programMethodKey(a.getFirst());
        if (key == null || !keys.add("parameters " + key)) return false;
        return line("parameters " + key + " -> " + a.get(1).trim());
    }

    /** {@code removeField(field)} of a field of the program: {@code remove}, the field and its assignments left out. */
    private boolean removeField(List<String> a) {
        if (a.size() != 1) return false;
        String field = a.getFirst();
        int dot = field.lastIndexOf('.');
        if (dot < 0 || !field.startsWith("com.itextpdf.") || !keys.add("remove " + field)) return false;
        return line("remove " + field);
    }

    /**
     * The {@code .csmap} key of a method of the program a directive names: {@code owner.name(SimpleSig)} or
     * {@code owner.name}, {@code owner.new} for a constructor ({@code PdfEncryption.PdfEncryption(...)}); null for a
     * JDK method.
     */
    private static String programMethodKey(String spec) {
        int paren = spec.indexOf('(');
        String path = paren < 0 ? spec : spec.substring(0, paren);
        int dot = path.lastIndexOf('.');
        if (dot < 0 || jdkClass(path.substring(0, dot)) != null) return null;
        String owner = path.substring(0, dot);
        String name = path.substring(dot + 1);
        return (owner.endsWith("." + name) ? owner + ".new" : path)
               + (paren < 0 ? "" : "(" + Member.simpleSignature(spec.substring(paren + 1, spec.lastIndexOf(')'))) + ")");
    }

    /** The method a directive names: a JDK one, or a left-out iText type's (from its Java source). */
    private Member member(String spec) {
        return Member.of(spec, owner -> excluded.test(owner) ? sources.apply(owner) : null);
    }

    private boolean member(String key, String template, List<String> usings) {
        if (!keys.add("member " + key)) return false;
        line("member " + key + " -> " + template + (usings.isEmpty() ? "" : " using "
                + String.join(", ", new LinkedHashSet<>(usings))));
        return true;
    }

    /** sharpen's naming: the method name starts upper case ({@code getStringForBytes} is {@code GetStringForBytes}). */
    private static String pascal(String name) {
        return name.isEmpty() ? name : Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    private boolean line(String s) {
        lines.append(s).append('\n');
        return true;
    }

    // ---------------------------------------------------------------- the method a directive names

    /**
     * A method a directive names, {@code java.lang.String.valueOf(char[],int,int)} or {@code java.util.Arrays.fill}:
     * its owner, name and signature (simple type names, null without one), the overloads by that name, and whether
     * it is a constructor ({@code java.lang.String.String(byte[])}). The owner is a JDK type, whose overloads come
     * by reflection, or a left-out iText type, whose overloads come from its Java source (the hand-written
     * counterpart keeps their static-ness); otherwise null.
     */
    private record Member(String owner, String name, String signature, List<Overload> overloads, boolean constructor) {

        /** One overload: static or not, its arity, its signature in simple type names. */
        record Overload(boolean isStatic, int arity, String signature, String returnType) {
        }

        static Member of(String spec, Function<String, TypeInfo> iTextType) {
            int paren = spec.indexOf('(');
            String path = (paren < 0 ? spec : spec.substring(0, paren)).replace("<>", "");
            String signature = paren < 0 ? null : simpleSignature(spec.substring(paren + 1, spec.lastIndexOf(')')));
            int dot = path.lastIndexOf('.');
            if (dot < 0) return null;
            String owner = path.substring(0, dot);
            String name = path.substring(dot + 1);
            boolean constructor = owner.endsWith("." + name);
            List<Overload> overloads = new ArrayList<>();
            Class<?> cls = jdkClass(owner);
            if (cls != null) {
                for (Method method : cls.getMethods()) {
                    if (method.getName().equals(name)) {
                        overloads.add(new Overload(Modifier.isStatic(method.getModifiers()), method.getParameterCount(),
                                simpleSignature(method), method.getReturnType().getName().replace('$', '.')));
                    }
                }
            } else {
                TypeInfo type = iTextType.apply(owner);
                if (type == null) return null;
                for (MethodInfo method : constructor ? type.constructors() : type.methods()) {
                    if (constructor || method.name().equals(name)) {
                        overloads.add(new Overload(method.isStatic(), method.parameters().size(),
                                simpleSignature(method), method.isConstructor() || method.returnType().typeInfo() == null
                                        ? "" : method.returnType().typeInfo().fullyQualifiedName()));
                    }
                }
            }
            if (signature != null) overloads.removeIf(o -> !signature.equals(o.signature()));
            return new Member(owner, name, signature, overloads, constructor);
        }

        /** true, false, or null: no overload, or static and instance ones by this name and signature. */
        Boolean isStatic() {
            if (overloads.isEmpty()) return null;
            boolean first = overloads.getFirst().isStatic();
            for (Overload o : overloads) if (o.isStatic() != first) return null;
            return first;
        }

        SortedSet<Integer> arities() {
            SortedSet<Integer> s = new TreeSet<>();
            if (signature != null) s.add(signature.isEmpty() ? 0 : signature.split(",").length);
            else overloads.forEach(o -> s.add(o.arity()));
            return s;
        }

        /** The {@code .csmap} member key: with the signature, else with {@code arity} (-1: the name alone). */
        String key(int arity) {
            String base = owner + "." + (constructor ? "new" : name);
            if (signature != null) return base + "(" + signature + ")";
            return arity < 0 ? base : base + "/" + arity;
        }

        static String simpleSignature(String javaSignature) {
            StringBuilder sb = new StringBuilder();
            for (String p : javaSignature.replace(" ", "").split(",")) {
                if (p.isEmpty()) continue;
                if (!sb.isEmpty()) sb.append(',');
                sb.append(p.substring(p.lastIndexOf('.') + 1));
            }
            return sb.toString();
        }

        private static String simpleSignature(MethodInfo m) {
            StringBuilder sb = new StringBuilder();
            for (ParameterInfo p : m.parameters()) {
                if (!sb.isEmpty()) sb.append(',');
                ParameterizedType t = p.parameterizedType();
                String simple = t.typeInfo() != null ? t.typeInfo().simpleName() : t.simpleString().replace("[]", "");
                sb.append(simple).append("[]".repeat(t.arrays()));
            }
            return sb.toString();
        }

        private static String simpleSignature(Method m) {
            StringBuilder sb = new StringBuilder();
            for (Class<?> p : m.getParameterTypes()) {
                if (!sb.isEmpty()) sb.append(',');
                int arrays = 0;
                while (p.isArray()) {
                    p = p.getComponentType();
                    arrays++;
                }
                sb.append(p.getSimpleName()).append("[]".repeat(arrays));
            }
            return sb.toString();
        }
    }

    /** A JDK class by its canonical name ({@code java.lang.Character.UnicodeScript}), or null. */
    static Class<?> jdkClass(String fqn) {
        if (!fqn.startsWith("java.") && !fqn.startsWith("javax.")) return null;
        String name = fqn;
        while (true) {
            try {
                return Class.forName(name, false, ClassLoader.getPlatformClassLoader());
            } catch (ClassNotFoundException | LinkageError e) {
                int dot = name.lastIndexOf('.');
                if (dot < 0 || name.lastIndexOf('$') > dot) return null;
                name = name.substring(0, dot) + "$" + name.substring(dot + 1);
            }
        }
    }

    // ---------------------------------------------------------------- reading the Java source

    /** {@code Arrays.asList("a", "b").forEach(m -> configurator.d(m, rest))}: one directive for each literal. */
    private static final Pattern FOR_EACH = Pattern.compile(
            "Arrays\\.asList\\(([^;]*?)\\)\\s*\\.forEach\\(\\s*(\\w+)\\s*->\\s*configurator\\.(\\w+)\\(\\s*\\2\\s*,(.*?)\\)\\s*\\)\\s*;",
            Pattern.DOTALL);
    private static final Pattern LITERAL = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"");

    /**
     * The {@code configurator.x(...)} calls of a Java source, in order; a directive applied to each element of an
     * {@code Arrays.asList(...)} of literals is one call per element.
     */
    static List<Call> parse(String source) {
        source = inlineHelpers(source);
        List<Call> calls = new ArrayList<>();
        Matcher forEach = FOR_EACH.matcher(source);
        StringBuilder rest = new StringBuilder();
        while (forEach.find()) {
            List<String> tail = new ArrayList<>();
            arguments(forEach.group(4) + ")", 0, tail);
            Matcher literal = LITERAL.matcher(forEach.group(1).replaceAll("//[^\n]*", ""));
            while (literal.find()) {
                List<String> arguments = new ArrayList<>();
                arguments.add(literal.group(1));
                arguments.addAll(tail);
                calls.add(new Call(forEach.group(3), arguments));
            }
            forEach.appendReplacement(rest, "");
        }
        forEach.appendTail(rest);
        source = rest.toString();
        String marker = "configurator.";
        int i = 0;
        while ((i = source.indexOf(marker, i)) >= 0) {
            int start = i + marker.length();
            int open = start;
            while (open < source.length() && Character.isJavaIdentifierPart(source.charAt(open))) open++;
            i = open;
            if (open >= source.length() || source.charAt(open) != '(') continue;
            List<String> arguments = new ArrayList<>();
            int end = arguments(source, open + 1, arguments);
            if (end < 0) break;
            calls.add(new Call(source.substring(start, open), arguments));
            i = end;
        }
        return calls;
    }

    private static final Pattern HELPER = Pattern.compile(
            "(?:private|protected|public)?\\s*(?:static\\s+)?void\\s+(\\w+)\\s*\\(\\s*MappingConfigurator\\s+\\w+\\s*\\)\\s*\\{");

    /**
     * The source with each helper method of the configurator ({@code private void mapBouncyCastle(MappingConfigurator
     * configurator)}) written where it is called: the order of the calls is the order sharpen applies them in, and a
     * later directive replaces an earlier one ({@link #lastWins}). commons' mapBouncyCastle, called early in
     * applyMappingConfiguration and declared after it, maps X509Certificate to BouncyCastle's, which the later
     * mapping to iText's IX509Certificate replaces.
     */
    static String inlineHelpers(String source) {
        Map<String, String> bodies = new LinkedHashMap<>();
        StringBuilder rest = new StringBuilder();
        Matcher m = HELPER.matcher(source);
        int from = 0;
        while (m.find(from)) {
            if ("applyMappingConfiguration".equals(m.group(1))) {
                from = m.end();
                continue;
            }
            int depth = 1, i = m.end();
            while (i < source.length() && depth > 0) {
                char c = source.charAt(i++);
                if (c == '{') depth++;
                else if (c == '}') depth--;
            }
            bodies.put(m.group(1), source.substring(m.end(), i - 1));
            rest.append(source, 0, m.start());
            source = source.substring(i);
            from = 0;
            m = HELPER.matcher(source);
        }
        rest.append(source);
        String result = rest.toString();
        // a helper may call another: a few rounds
        for (int round = 0; round < 4 && !bodies.isEmpty(); round++) {
            String before = result;
            for (Map.Entry<String, String> e : bodies.entrySet()) {
                result = result.replaceAll("(?<![\\w.])" + Pattern.quote(e.getKey()) + "\\s*\\(\\s*\\w+\\s*\\)\\s*;",
                        Matcher.quoteReplacement("{" + e.getValue() + "}"));
            }
            if (result.equals(before)) break;
        }
        return result;
    }

    /**
     * Reads the arguments from {@code from} up to the matching {@code )}: a string literal (or literals joined by
     * {@code +}) as its value, anything else as its text. Returns the index after the parenthesis, -1 at the end.
     */
    private static int arguments(String s, int from, List<String> out) {
        int depth = 0;
        StringBuilder literal = new StringBuilder();
        StringBuilder text = new StringBuilder();
        boolean onlyLiterals = true;
        for (int i = from; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"') {
                int j = i + 1;
                StringBuilder value = new StringBuilder();
                while (j < s.length() && s.charAt(j) != '"') {
                    if (s.charAt(j) == '\\' && j + 1 < s.length()) j++;
                    value.append(s.charAt(j++));
                }
                if (depth == 0) literal.append(value);
                text.append(s, i, Math.min(j + 1, s.length()));
                i = j;
                continue;
            }
            if (depth == 0 && (c == ',' || c == ')')) {
                String t = text.toString().strip();
                if (!t.isEmpty()) out.add(onlyLiterals ? literal.toString() : t);
                literal.setLength(0);
                text.setLength(0);
                onlyLiterals = true;
                if (c == ')') return i + 1;
                continue;
            }
            if (c == '(') depth++;
            else if (c == ')') depth--;
            text.append(c);
            if (depth > 0 || !(Character.isWhitespace(c) || c == '+')) onlyLiterals = false;
        }
        return -1;
    }
}
