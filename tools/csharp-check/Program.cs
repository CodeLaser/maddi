// The judge of maddi's Java -> C# translation: parses and compiles C# files with Roslyn and writes one line per
// diagnostic, for JavaToCSharpRatchet (maddi-run-openjdk) to read. See README.md.
//
//   csharp-check <argument file>
//   csharp-check -serve             an argument file per line of standard input, each answered as below
//
// The argument file has one C# file per line, one line -r:<assembly> per referenced assembly beyond the BCL
// (the packages of the translation's library mappings), and the line -nullable to compile with C#'s nullable
// reference types enabled; a line -define:<symbol> defines a preprocessor symbol (NETSTANDARD2_0: the build an #if
// chooses). Output, tab-separated, one diagnostic per line:
//
//   S <file> <line> <column> <code> <message>   a syntax error, from parsing the file alone
//   E <file> <line> <column> <code> <message>   an error of the compilation of all syntax-clean files together
//   N <file> <line> <column> <code> <message>   with -nullable: a nullable warning (CS86xx, CS87xx, CS88xx)
//   O <text>                                    with -run:<type>: a line the run printed (tabs as \t)
//   X <exception> <message>                     with -run:<type>: the exception the run ended with
//   A <file> <type> <member> <signature>        with -api:<file>: a public or protected member of a type the file
//                                               declares (see Api)
//   F <files> <syntax-clean files>              the last line: the counts
//
// The line -run:<type> runs the static Main of the type of that simple name once the compilation has no error: the
// behavioural check of the unit tests (CommonJavaToCSharp.behaves), which compare it with the Java's run.
//
// A line -api:<file> is a C# file of the compilation, as a plain line, whose API is written: A lines, once the
// diagnostics are, whether or not the compilation has errors (a type it cannot resolve is written by its name).
//
// Lines and columns are 1-based. The compilation references the target framework's reference assemblies, which the
// build lists in framework-references.txt beside the tool: the BCL the translation targets (net10.0), the same whether
// .NET 10 or a later one runs the tool. Without that file, the assemblies of the running .NET.

using System.Reflection;
using System.Runtime.Loader;
using Microsoft.CodeAnalysis;
using Microsoft.CodeAnalysis.CSharp;

if (args.Length == 1 && args[0] == "-serve")
{
    // one process for many checks (maddi-cst-print-csharp's unit tests): an argument file per line of standard input,
    // each answered by its diagnostics and its F line; the platform's references are read once
    string? argFile;
    while ((argFile = Console.ReadLine()) != null)
    {
        if (argFile.Trim().Length > 0) Checker.Check(argFile.Trim());
        Console.Out.Flush();
    }
    return 0;
}
if (args.Length != 1)
{
    Console.Error.WriteLine("usage: csharp-check <argument file> | -serve");
    return 2;
}
Checker.Check(args[0]);
return 0;

/// <summary>The checks, with the references read once for the process.</summary>
static class Checker
{
    public static void Check(string argFile)
    {
        var lines = File.ReadAllLines(argFile).Select(l => l.Trim()).Where(l => l.Length > 0).ToList();
        var nullable = lines.Contains("-nullable");
        var apiFiles = lines.Where(l => l.StartsWith("-api:")).Select(l => l.Substring(5)).ToList();
        // in the argument file's order: of two declarations of one name, the compiler reports the later
        var files = lines.Where(l => !l.StartsWith("-") || l.StartsWith("-api:"))
            .Select(l => l.StartsWith("-api:") ? l.Substring(5) : l).ToList();
        var assemblies = lines.Where(l => l.StartsWith("-r:")).Select(l => l.Substring(3)).ToList();
        var run = lines.Where(l => l.StartsWith("-run:")).Select(l => l.Substring(5)).FirstOrDefault();
        var defines = lines.Where(l => l.StartsWith("-define:")).Select(l => l.Substring(8)).ToList();
        var parseOptions = new CSharpParseOptions(LanguageVersion.Latest, preprocessorSymbols: defines);
        var clean = new List<SyntaxTree>();
        foreach (var file in files)
        {
            var tree = CSharpSyntaxTree.ParseText(File.ReadAllText(file), parseOptions, path: file);
            var errors = tree.GetDiagnostics().Where(d => d.Severity == DiagnosticSeverity.Error).ToList();
            errors.ForEach(d => Write("S", d));
            if (errors.Count == 0) clean.Add(tree);
        }

        // a package's copy of a platform assembly is the platform's
        var platformNames = Platform.Keys.Select(Path.GetFileName).ToHashSet();
        var references = Platform.Values
            .Concat(assemblies.Where(p => !platformNames.Contains(Path.GetFileName(p))).Select(Reference));
        var compilation = CSharpCompilation.Create("translated", clean, references,
            new CSharpCompilationOptions(OutputKind.DynamicallyLinkedLibrary,
                nullableContextOptions: nullable ? NullableContextOptions.Enable : NullableContextOptions.Disable,
                // a front end's unsafe code (pointers, fixed, maddi#239) is printed in an unsafe context
                allowUnsafe: true));
        var failed = clean.Count < files.Count;
        foreach (var d in compilation.GetDiagnostics())
        {
            if (d.Severity == DiagnosticSeverity.Error)
            {
                Write("E", d);
                failed = true;
            }
            else if (nullable && d.Severity == DiagnosticSeverity.Warning && IsNullable(d.Id)) Write("N", d);
        }
        if (run != null && !failed) Run(compilation, run, assemblies);
        if (apiFiles.Count > 0) Api.Write(compilation, apiFiles.ToHashSet());
        Console.WriteLine($"F\t{files.Count}\t{clean.Count}");
    }

    /// <summary>
    /// Runs the static Main of the type named {@code typeName} in the compiled assembly, loaded into a collectible
    /// context with the -r: assemblies beside it, and writes what it printed (O lines) and the exception it ended
    /// with (an X line). A run of more than ten seconds ends with the exception "Timeout".
    /// </summary>
    static void Run(CSharpCompilation compilation, string typeName, List<string> assemblies)
    {
        using var image = new MemoryStream();
        var emitted = compilation.Emit(image);
        if (!emitted.Success)
        {
            foreach (var d in emitted.Diagnostics.Where(d => d.Severity == DiagnosticSeverity.Error)) Write("E", d);
            return;
        }
        image.Position = 0;
        var context = new AssemblyLoadContext("run", isCollectible: true);
        var byName = assemblies.ToDictionary(p => Path.GetFileNameWithoutExtension(p), p => p);
        context.Resolving += (c, name) => name.Name != null && byName.TryGetValue(name.Name, out var path)
            ? c.LoadFromAssemblyPath(Path.GetFullPath(path)) : null;
        var output = new StringWriter();
        var console = Console.Out;
        string? exception = null;
        try
        {
            var assembly = context.LoadFromStream(image);
            var main = assembly.GetTypes().Where(t => t.Name == typeName)
                .Select(t => t.GetMethod("Main", BindingFlags.Static | BindingFlags.Public | BindingFlags.NonPublic))
                .FirstOrDefault(m => m != null);
            if (main == null)
            {
                exception = "NoMain\tno static Main in a type " + typeName;
            }
            else
            {
                Console.SetOut(output);
                var arguments = main.GetParameters().Length == 0 ? null : new object?[] { Array.Empty<string>() };
                var task = Task.Run(() => main.Invoke(null, arguments));
                if (!task.Wait(TimeSpan.FromSeconds(10))) exception = "Timeout\tmore than ten seconds";
            }
        }
        catch (Exception e)
        {
            var inner = e is AggregateException { InnerException: not null } a ? a.InnerException : e;
            if (inner is TargetInvocationException { InnerException: not null } t) inner = t.InnerException;
            exception = inner!.GetType().Name + "\t" + inner.Message.Replace('\t', ' ').Replace('\n', ' ').Replace('\r', ' ');
        }
        finally
        {
            Console.SetOut(console);
            context.Unload();
        }
        var printed = output.ToString().Replace("\r\n", "\n");
        if (printed.EndsWith('\n')) printed = printed[..^1];
        if (printed.Length > 0 || output.ToString().Length > 0)
        {
            foreach (var line in printed.Split('\n')) Console.WriteLine("O\t" + line.Replace("\t", "\\t"));
        }
        if (exception != null) Console.WriteLine("X\t" + exception);
    }

    static readonly Dictionary<string, MetadataReference> References = new();

    /// <summary>A reference to an assembly, read once: -serve checks many files against the same ones.</summary>
    static MetadataReference Reference(string path)
    {
        if (!References.TryGetValue(path, out var reference))
        {
            reference = MetadataReference.CreateFromFile(path);
            References[path] = reference;
        }
        return reference;
    }

    /// <summary>
    /// The BCL the translated code is judged against, by path: the target framework's reference assemblies, else those
    /// of the running .NET.
    /// </summary>
    static readonly Dictionary<string, MetadataReference> Platform = PlatformPaths()
        // Microsoft.Win32.Primitives is the BCL's too: Win32Exception, SocketException's base class
        .Where(p => Path.GetFileName(p).StartsWith("System.")
                    || Path.GetFileName(p) is "mscorlib.dll" or "netstandard.dll" or "Microsoft.Win32.Primitives.dll")
        .Distinct().ToDictionary(p => p, Reference);

    static IEnumerable<string> PlatformPaths()
    {
        var listed = Path.Combine(AppContext.BaseDirectory, "framework-references.txt");
        if (File.Exists(listed)) return File.ReadAllLines(listed).Select(l => l.Trim()).Where(l => l.Length > 0);
        return ((string)AppContext.GetData("TRUSTED_PLATFORM_ASSEMBLIES")!).Split(Path.PathSeparator);
    }

    // the nullable warnings: CS8597-CS8670, CS8714, CS8762-CS8777, CS8819-CS8855, ... all in these hundreds
    static bool IsNullable(string id) => id.StartsWith("CS86") || id.StartsWith("CS87") || id.StartsWith("CS88")
                                         || id == "CS8597";

    static void Write(string kind, Diagnostic d)
    {
        var span = d.Location.GetLineSpan();
        var message = d.GetMessage().Replace('\t', ' ').Replace('\n', ' ').Replace('\r', ' ');
        Console.WriteLine($"{kind}\t{span.Path}\t{span.StartLinePosition.Line + 1}\t{span.StartLinePosition.Character + 1}\t{d.Id}\t{message}");
    }
}

/// <summary>
/// The API of the -api files: for every type they declare that is visible outside its assembly (public or protected,
/// as are the types around it), a line per member visible so too, and one for the type itself:
///
///   A file type . kind [base types]                     the type: class, interface, struct, enum, delegate, record
///   A file type key accessibility modifiers kind type   a member; the key is its name, with its parameter types for
///                                                       a method, a constructor (.ctor) or an indexer (this[])
///
/// Types are written fully qualified without global::, and Java's names of the type parameters are kept.
/// Members the compiler declares (a record's, a default constructor) are written too: they are API.
/// </summary>
static class Api
{
    static readonly SymbolDisplayFormat Format = SymbolDisplayFormat.FullyQualifiedFormat
        .WithGlobalNamespaceStyle(SymbolDisplayGlobalNamespaceStyle.Omitted)
        .AddMiscellaneousOptions(SymbolDisplayMiscellaneousOptions.IncludeNullableReferenceTypeModifier);

    public static void Write(CSharpCompilation compilation, HashSet<string> files)
    {
        var lines = new SortedSet<string>(StringComparer.Ordinal);
        foreach (var tree in compilation.SyntaxTrees.Where(t => files.Contains(t.FilePath)))
        {
            var model = compilation.GetSemanticModel(tree);
            foreach (var node in tree.GetRoot().DescendantNodes())
            {
                if (node is not (Microsoft.CodeAnalysis.CSharp.Syntax.BaseTypeDeclarationSyntax
                    or Microsoft.CodeAnalysis.CSharp.Syntax.DelegateDeclarationSyntax)) continue;
                if (model.GetDeclaredSymbol(node) is not INamedTypeSymbol type || !Visible(type)) continue;
                Type(tree.FilePath, type, lines);
            }
        }
        foreach (var line in lines) Console.WriteLine(line);
    }

    static void Type(string file, INamedTypeSymbol type, SortedSet<string> lines)
    {
        var name = type.ToDisplayString(Format);
        var kind = type.IsRecord ? "record" : type.TypeKind.ToString().ToLowerInvariant();
        var bases = new List<string>();
        if (type.BaseType is { SpecialType: not (SpecialType.System_Object or SpecialType.System_ValueType
                or SpecialType.System_Enum or SpecialType.System_MulticastDelegate) } b)
        {
            bases.Add(b.ToDisplayString(Format));
        }
        bases.AddRange(type.Interfaces.Select(i => i.ToDisplayString(Format)).OrderBy(s => s, StringComparer.Ordinal));
        var modifiers = string.Join(" ", new[]
        {
            type.IsStatic ? "static" : null,
            type.IsAbstract && type.TypeKind == TypeKind.Class ? "abstract" : null,
            type.IsSealed && type.TypeKind == TypeKind.Class && !type.IsStatic ? "sealed" : null,
        }.Where(m => m != null));
        lines.Add(Line(file, name, ".", Join(Accessibility(type), modifiers, kind,
            bases.Count == 0 ? "" : ": " + string.Join(", ", bases))));
        foreach (var member in type.GetMembers())
        {
            if (member is INamedTypeSymbol || !Visible(member) || member.IsImplicitlyDeclared && !IsDefault(member)
                || !member.CanBeReferencedByName && member is not IMethodSymbol { MethodKind: MethodKind.Constructor
                    or MethodKind.UserDefinedOperator or MethodKind.Conversion })
            {
                continue;
            }
            if (member is IMethodSymbol { MethodKind: not (MethodKind.Ordinary or MethodKind.Constructor
                    or MethodKind.UserDefinedOperator or MethodKind.Conversion) }) continue;
            var (key, kindOf, memberType) = member switch
            {
                IMethodSymbol m => (Key(m.MethodKind == MethodKind.Constructor ? ".ctor" : m.Name, m.Parameters,
                    m.TypeParameters.Length), m.MethodKind == MethodKind.Constructor ? "constructor" : "method",
                    m.MethodKind == MethodKind.Constructor ? "" : m.ReturnType.ToDisplayString(Format)),
                IPropertySymbol { IsIndexer: true } p => (Key("this[]", p.Parameters, 0), "indexer " + Accessors(p),
                    p.Type.ToDisplayString(Format)),
                IPropertySymbol p => (p.Name, "property " + Accessors(p), p.Type.ToDisplayString(Format)),
                IFieldSymbol f => (f.Name, f.IsConst ? "const" : f.IsReadOnly ? "readonly field" : "field",
                    f.Type.ToDisplayString(Format)),
                IEventSymbol e => (e.Name, "event", e.Type.ToDisplayString(Format)),
                _ => (member.Name, member.Kind.ToString().ToLowerInvariant(), ""),
            };
            if (type.TypeKind == TypeKind.Enum && member is IFieldSymbol) kindOf = "constant";
            var memberModifiers = string.Join(" ", new[]
            {
                member.IsStatic && !(member is IFieldSymbol { IsConst: true }) ? "static" : null,
                member.IsAbstract && type.TypeKind != TypeKind.Interface ? "abstract" : null,
                member.IsVirtual ? "virtual" : null,
                member.IsOverride ? "override" : null,
                member.IsSealed && member.IsOverride ? "sealed" : null,
            }.Where(m => m != null));
            lines.Add(Line(file, name, key, Join(Accessibility(member), memberModifiers, kindOf, memberType)));
        }
    }

    // a record's members and a class's default constructor: declared by the compiler, still API
    static bool IsDefault(ISymbol member) => member is IMethodSymbol { MethodKind: MethodKind.Constructor }
                                             || member.ContainingType.IsRecord;

    static string Key(string name, IEnumerable<IParameterSymbol> parameters, int typeParameters) =>
        name + (typeParameters > 0 ? "`" + typeParameters : "") + "(" + string.Join(",", parameters.Select(p =>
            (p.RefKind switch { RefKind.Ref => "ref ", RefKind.Out => "out ", RefKind.In => "in ", _ => "" })
            + (p.IsParams ? "params " : "") + p.Type.ToDisplayString(Format))) + ")";

    static string Accessors(IPropertySymbol p) =>
        "{" + (p.GetMethod != null && Visible(p.GetMethod) ? " get;" : "")
            + (p.SetMethod != null && Visible(p.SetMethod) ? p.SetMethod.IsInitOnly ? " init;" : " set;" : "") + " }";

    static string Accessibility(ISymbol s) => s.DeclaredAccessibility switch
    {
        Microsoft.CodeAnalysis.Accessibility.Public => "public",
        Microsoft.CodeAnalysis.Accessibility.Protected or Microsoft.CodeAnalysis.Accessibility.ProtectedOrInternal
            => "protected",
        _ => "?",
    };

    /// <summary>Seen from another assembly: public or protected, as is every type around it.</summary>
    static bool Visible(ISymbol s)
    {
        for (var c = s; c != null && c is not INamespaceSymbol; c = c.ContainingSymbol)
        {
            if (c.DeclaredAccessibility is not (Microsoft.CodeAnalysis.Accessibility.Public
                or Microsoft.CodeAnalysis.Accessibility.Protected
                or Microsoft.CodeAnalysis.Accessibility.ProtectedOrInternal)) return false;
        }
        return true;
    }

    static string Join(params string[] parts) => string.Join(" ", parts.Where(p => p.Length > 0));

    static string Line(string file, string type, string key, string signature) =>
        $"A\t{file}\t{type}\t{key}\t{signature}".Replace("\r", " ").Replace("\n", " ");
}
