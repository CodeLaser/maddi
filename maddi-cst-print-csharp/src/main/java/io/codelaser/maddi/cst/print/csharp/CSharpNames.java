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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.expression.ConstructorCall;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.api.expression.MethodReference;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.PropertyInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.info.TypeParameter;
import io.codelaser.maddi.cst.api.statement.LocalTypeDeclaration;
import io.codelaser.maddi.cst.api.variable.FieldReference;
import io.codelaser.maddi.cst.print.translate.CstQueries;
import io.codelaser.maddi.cst.print.translate.CstSupertypes;

/**
 * The naming policy: Java's names, written the way C# code names things. Every name is a function of the declaration
 * alone, so a declaration and all its uses agree without a renaming pass:
 * <ul>
 *   <li>a namespace is the package, each segment PascalCase: {@code org.example.util} is {@code Org.Example.Util};</li>
 *   <li>a translated method is PascalCase ({@code getName} is {@code GetName}); {@code toString}, {@code equals} and
 *   {@code hashCode} are {@code ToString}, {@code Equals} and {@code GetHashCode}; an override has its overridden
 *   method's name;</li>
 *   <li>a translated interface is prefixed with {@code I} ({@code Visitor} is {@code IVisitor}), unless its name has
 *   that shape already;</li>
 *   <li>an enum constant, and a record component (a property in C#), is PascalCase: {@code NOT_FOUND} is
 *   {@code NotFound};</li>
 *   <li>other fields, parameters and locals keep their names;</li>
 *   <li>an identifier that is a C# keyword is escaped: {@code @params}.</li>
 * </ul>
 * A new name that would collide (with its enclosing type, which C# forbids, or another member) falls back to the Java
 * name. Library declarations keep their Java names: what the JDK's become is the BCL mapping's business.
 */
public final class CSharpNames {

    private static final Set<String> KEYWORDS = Set.of("abstract", "as", "base", "bool", "break", "byte", "case",
            "catch", "char", "checked", "class", "const", "continue", "decimal", "default", "delegate", "do", "double",
            "else", "enum", "event", "explicit", "extern", "false", "finally", "fixed", "float", "for", "foreach",
            "goto", "if", "implicit", "in", "int", "interface", "internal", "is", "lock", "long", "namespace", "new",
            "null", "object", "operator", "out", "override", "params", "private", "protected", "public", "readonly",
            "ref", "return", "sbyte", "sealed", "short", "sizeof", "stackalloc", "static", "string", "struct",
            "switch", "this", "throw", "true", "try", "typeof", "uint", "ulong", "unchecked", "unsafe", "ushort",
            "using", "virtual", "void", "volatile", "while");

    private CSharpNames() {
    }

    /**
     * An identifier, escaped when it is a C# keyword. A Java identifier may contain {@code $} (generated code, a
     * compiler's or a tool's synthetic names: {@code $jacocoData}, {@code this$0}); a C# one may not, so each {@code $}
     * is {@code _}.
     */
    public static String name(String identifier) {
        String id = identifier.indexOf('$') < 0 ? identifier : identifier.replace('$', '_');
        return KEYWORDS.contains(id) ? "@" + id : id;
    }

    /** The namespace of a translated package; a library package is left as it is. */
    public static String namespace(String packageName, boolean translated) {
        if (packageName == null || packageName.isEmpty()) return "";
        if (!translated) return packageName;
        CSharpProgram program = CSharpContext.program();
        String mapped = program.libraries().namespace(packageName);
        if (mapped != null) return mapped;
        return Arrays.stream(packageName.split("\\.")).map(CSharpNames::pascal).map(program::namespaceSegment)
                .collect(Collectors.joining("."));
    }

    /** The namespace a type is declared in. */
    public static String namespace(TypeInfo typeInfo) {
        return namespace(typeInfo.packageName(), translated(typeInfo));
    }

    /** The simple name of a type: {@code IVisitor} for a translated interface {@code Visitor}. */
    public static String type(TypeInfo typeInfo) {
        CSharpAnonymous.Hoisted hoisted = typeInfo.isAnonymous() ? CSharpContext.hoisted(typeInfo) : null;
        if (hoisted != null) return hoisted.name();
        String simple = typeInfo.simpleName();
        if (translated(typeInfo)) {
            String renamed = CSharpContext.libraries().renamed(typeInfo);
            if (renamed != null) return renamed;
        }
        // an attribute class's name ends in Attribute: [Tool] uses ToolAttribute
        if (CSharpAttributes.isAttribute(typeInfo)) return name(simple.endsWith("Attribute") ? simple : simple + "Attribute");
        // a delegate is named as a class
        if (translated(typeInfo) && typeInfo.typeNature().isInterface() && !typeInfo.typeNature().isAnnotation()
            && CSharpContext.program().interfaceNames() == CSharpProgram.InterfaceNames.PREFIXED
            && !CSharpContext.program().delegate(typeInfo)
            && !(simple.length() > 1 && simple.charAt(0) == 'I' && Character.isUpperCase(simple.charAt(1)))) {
            String prefixed = "I" + simple;
            if (!clashesInEnclosingType(typeInfo, prefixed)) return prefixed;
        }
        if (CSharpContext.program().prefixedHoisted(typeInfo)) {
            StringBuilder sb = new StringBuilder(simple);
            for (TypeInfo e = CstQueries.enclosing(typeInfo); e != null; e = CstQueries.enclosing(e)) sb.insert(0, e.simpleName());
            return name(sb.toString());
        }
        return name(simple);
    }

    /** {@code <K, V>}: the type parameters' names, as declared after a generic type's or method's name; empty without. */
    static String typeParameters(List<TypeParameter> typeParameters) {
        return typeParameters.isEmpty() ? ""
                : typeParameters.stream().map(CSharpNames::typeParameter).collect(Collectors.joining(", ", "<", ">"));
    }

    /** The type parameters as an interface or delegate declares them, with their variance: {@code <in A, out R>}. */
    static String declaredTypeParameters(List<TypeParameter> typeParameters) {
        return typeParameters.isEmpty() ? "" : typeParameters.stream().map(tp -> {
            String variance = CSharpContext.program().variance(tp);
            return (variance == null ? "" : variance + " ") + typeParameter(tp);
        }).collect(Collectors.joining(", ", "<", ">"));
    }

    /**
     * The lambda adapter class of a translated functional interface, its sibling: {@code MapperLambda} for
     * {@code IMapper} (a variant interface may declare no nested class, CS8427, so none does).
     */
    static String lambdaAdapterName(TypeInfo typeInfo) {
        String name = type(typeInfo);
        boolean prefixed = name.length() > 1 && name.charAt(0) == 'I' && Character.isUpperCase(name.charAt(1))
                           && !typeInfo.simpleName().equals(name);
        return (prefixed ? name.substring(1) : name) + "Lambda";
    }

    /** {@code printed}, the interface as a type ({@code Outer.IMapper<A, R>}), as its lambda adapter: {@code Outer.MapperLambda<A, R>}. */
    static String lambdaAdapterReference(TypeInfo typeInfo, String printed) {
        int lt = printed.indexOf('<');
        String head = lt < 0 ? printed : printed.substring(0, lt);
        String tail = lt < 0 ? "" : printed.substring(lt);
        String name = type(typeInfo);
        int at = head.lastIndexOf(name);
        if (at < 0) return head + "." + lambdaAdapterName(typeInfo) + tail;
        return head.substring(0, at) + lambdaAdapterName(typeInfo) + head.substring(at + name.length()) + tail;
    }

    /**
     * The name of a type parameter: its Java name, unless a member of its type has that name in C#, which C# does not
     * allow; then the C# convention's {@code T} prefix: {@code EmbeddingMatch<TEmbedded>} with method {@code Embedded()}.
     */
    public static String typeParameter(TypeParameter tp) {
        String simple = tp.simpleName();
        if (tp.getOwner().isLeft()) {
            TypeInfo owner = tp.getOwner().getLeft();
            if (owner.methods().stream().anyMatch(m -> !m.isConstructor() && simple.equals(method(m)))
                || owner.fields().stream().anyMatch(f -> simple.equals(field(f)))
                || owner.subTypes().stream().anyMatch(st -> simple.equals(st.simpleName()))) {
                return name("T" + simple);
            }
        }
        return name(simple);
    }

    /** The name of a method in a declaration and in its calls. */
    public static String method(MethodInfo methodInfo) {
        String javaName = methodInfo.name();
        if (!methodInfo.isStatic() && !methodInfo.isConstructor()) {
            int n = methodInfo.parameters().size();
            if (n == 0 && "toString".equals(javaName)) return "ToString";
            if (n == 0 && "hashCode".equals(javaName)) return "GetHashCode";
            if (n == 1 && "equals".equals(javaName)) return "Equals";
        }
        if (!translated(methodInfo.typeInfo())) {
            // a library overload renamed for its erasure, ShouldNotBeNull$1: its own name again (a mapping's rename)
            String renamed = CSharpContext.libraries().renamed(methodInfo);
            return renamed != null ? renamed : name(javaName);
        }
        // an anonymous class's name is the file's, as hoisted (CSharpAnonymous)
        if (methodInfo.typeInfo().isAnonymous()) return translatedMethod(methodInfo);
        Map<MethodInfo, String> cache = CSharpContext.memo().methodNames;
        String known = cache.get(methodInfo);
        if (known == null) {
            known = translatedMethod(methodInfo);
            cache.put(methodInfo, known);
        }
        return known;
    }

    /** The name of a method of the program, which is not one of Object's. */
    private static String translatedMethod(MethodInfo methodInfo) {
        String javaName = methodInfo.name();
        String renamed = CSharpContext.libraries().renamed(methodInfo);
        if (renamed != null) return renamed;
        String bcl = CSharpContext.libraries().overrideName(methodInfo);
        if (bcl != null) return bcl;
        // an override is named as what it overrides, which may have kept its Java name
        for (MethodInfo overridden : methodInfo.overrides()) {
            if (overridden != methodInfo && translated(overridden.typeInfo())) return method(overridden);
        }
        String pascal = pascal(javaName);
        TypeInfo owner = methodInfo.typeInfo();
        if ("GetType".equals(pascal) && methodInfo.parameters().isEmpty()) {
            // object's GetType(), which getClass() is, would be hidden (iText's PdfObject.getType(), a byte)
            return "GetTypeValue";
        }
        if (pascal.equals(type(owner)) && !pascal.equals(javaName)) {
            // C# has no member named as its type: Metadata.metadata(k, v) is Metadata.Of(k, v)
            return methodInfo.isStatic() ? "Of" : pascal + "Value";
        }
        if (!methodInfo.isStatic() && !pascal.equals(javaName) && owner.subTypes().stream()
                .anyMatch(st -> !CSharpContext.libraries().hoists(st) && pascal.equals(type(st)))) {
            // nested type Result: an instance method Result result() is ResultValue(), not result(), which a field
            // result of the type or of an implementation would clash with (langchain4j's GuardrailResult,
            // OutputGuardrailResult); also where Result is printed beside its generic type, as GuardrailResult<GR>'s.
            // A type a mapping hoists leaves the method its Java name (sharpen's Document.outputSettings())
            return pascal + "Value";
        }
        if (pascal.equals(javaName) || pascal.equals(type(owner))
            || owner.fields().stream().anyMatch(f -> pascal.equals(field(f)))
            || owner.subTypes().stream().anyMatch(st -> pascal.equals(type(st)))) {
            return name(javaName);
        }
        return name(pascal);
    }

    /**
     * The name of a field: PascalCase for an enum constant (unless the policy keeps Java's,
     * {@link CSharpProgram.EnumConstants}) or a record component, else the Java name.
     */
    public static String field(FieldInfo fieldInfo) {
        CSharpProperties.Property property = CSharpContext.program().property(fieldInfo);
        if (property != null) return property.name();
        // an auto-property's backing field is the property, a field-like event's the event
        PropertyInfo declared = CSharpContext.program().declaredBacking(fieldInfo);
        if (declared != null) return name(declared.name());
        TypeInfo owner = fieldInfo.owner();
        if (!translated(owner)) return name(fieldInfo.name());
        String renamed = null;
        if (isEnumConstant(fieldInfo)) {
            if (CSharpContext.program().enumConstants() == CSharpProgram.EnumConstants.AS_DECLARED) {
                return name(fieldInfo.name());
            }
            renamed = pascalFromConstant(fieldInfo.name());
        } else if (owner.typeNature().isRecord() && !fieldInfo.isStatic()) {
            renamed = pascal(fieldInfo.name());
        }
        if (renamed == null || renamed.equals(fieldInfo.name())) return name(fieldInfo.name());
        String r = renamed;
        boolean clash = r.equals(type(owner))
                        || owner.fields().stream().anyMatch(f -> f != fieldInfo && r.equals(f.name()))
                        || owner.subTypes().stream().anyMatch(st -> r.equals(type(st)));
        return clash ? name(fieldInfo.name()) : r;
    }

    /** An enum of constants only, without arguments or bodies, and nothing else: a C# enum. */
    static boolean simpleEnum(TypeInfo typeInfo) {
        Map<TypeInfo, Boolean> cache = CSharpContext.memo().simpleEnum;
        Boolean known = cache.get(typeInfo);
        if (known == null) {
            known = computeSimpleEnum(typeInfo);
            cache.put(typeInfo, known);
        }
        return known;
    }

    private static boolean computeSimpleEnum(TypeInfo typeInfo) {
        if (typeInfo.methods().stream().anyMatch(m -> !m.isSynthetic())) return false;
        if (typeInfo.subTypes().stream().anyMatch(st -> !st.isSynthetic())) return false;
        if (typeInfo.constructors().stream().anyMatch(c -> !c.isSynthetic()
                                                           && !CSharpTypePrinter.isImplicitDefaultConstructor(c))) {
            return false;
        }
        if (!typeInfo.interfacesImplemented().isEmpty()) return false;
        return typeInfo.fields().stream().filter(f -> !f.isSynthetic()).allMatch(f -> isEnumConstant(f)
                && (!(f.initializer() instanceof ConstructorCall cc)
                    || cc.parameterExpressions().isEmpty() && cc.anonymousClass() == null));
    }

    /** An enum constant: a static final field of the enum's own type. */
    static boolean isEnumConstant(FieldInfo f) {
        TypeInfo owner = f.owner();
        return owner.typeNature().isEnum() && f.isStatic() && f.isFinal() && f.type().typeInfo() == owner
               && f.type().arrays() == 0;
    }

    /**
     * A static nested type of a generic type. C# makes a nested type generic in its enclosing types' parameters,
     * {@code Outer<E>.Inner}, which Java's static nested type is not: it is printed beside its primary type, in the
     * namespace, and named without its enclosing types. Or one a mapping hoists ({@code hoist}, sharpen's
     * {@code mapType} of a nested type to a namespace-level name).
     */
    static boolean hoisted(TypeInfo typeInfo) {
        TypeInfo enclosing = CstQueries.enclosing(typeInfo);
        return enclosing != null && typeInfo.enclosingMethod() == null && translated(typeInfo)
               && (typeInfo.isStatic() || typeInfo.isInterface() || typeInfo.typeNature().isEnum()
                   || typeInfo.typeNature().isRecord())
               && (genericScope(enclosing) || CSharpContext.libraries().hoists(typeInfo));
    }

    /**
     * A generic type whose static members C# declares in a non-generic static class of the same name, beside it:
     * C# reaches a generic class's static members through a constructed type, {@code Response<T>.From(x)}, Java
     * through the class, {@code Response.from(x)}; and Java's static members never use the type's parameters. A
     * static member whose code declares an anonymous or local class stays (that class would be nested in the
     * generic type). None when all its static members stay, nor beside a non-generic type of its name, which C# tells
     * apart by arity ({@link CSharpProgram#companionNameTaken(TypeInfo)}).
     */
    static boolean hasCompanion(TypeInfo t) {
        if (t.typeParameters().isEmpty()) return false;
        Map<TypeInfo, Boolean> cache = CSharpContext.memo().hasCompanion;
        Boolean known = cache.get(t);
        if (known == null) {
            known = computeHasCompanion(t);
            cache.put(t, known);
        }
        return known;
    }

    private static boolean computeHasCompanion(TypeInfo t) {
        if (t.typeParameters().isEmpty() || !translated(t) || t.isAnonymous() || t.enclosingMethod() != null
            || t.typeNature().isAnnotation() || CSharpAttributes.isAttribute(t)
            || CSharpContext.program().delegate(t) || CSharpContext.program().companionNameTaken(t)) return false;
        List<MethodInfo> statics = t.methods().stream()
                .filter(m -> (m.isStatic() || m.isStaticInitializer()) && !m.isSynthetic()).toList();
        List<FieldInfo> staticFields = t.fields().stream().filter(f -> f.isStatic() && !f.isSynthetic()).toList();
        if (statics.isEmpty() && staticFields.isEmpty()) return false;
        List<Element> code = new ArrayList<>();
        statics.stream().filter(m -> m.methodBody() != null).forEach(m -> code.add(m.methodBody()));
        staticFields.stream().filter(f -> f.initializer() != null && !f.initializer().isEmpty())
                .forEach(f -> code.add(f.initializer()));
        boolean[] declaresType = {false};
        for (var element : code) {
            element.visit((Element e) -> {
                if (e instanceof ConstructorCall cc && cc.anonymousClass() != null
                    || e instanceof LocalTypeDeclaration) declaresType[0] = true;
                return !declaresType[0];
            });
        }
        if (declaresType[0]) return false;
        // not when every one of them stays in the generic type: the companion would be empty
        Set<Object> staying = staying(t);
        return !staying.containsAll(statics) || !staying.containsAll(staticFields);
    }

    /** A static member that C# declares in its type's companion class. */
    static boolean inCompanion(Object member) {
        return switch (member) {
            case MethodInfo m -> (m.isStatic() || m.isStaticInitializer()) && (!m.isConstructor() || m.isStaticInitializer())
                                 && !m.isSynthetic() && hasCompanion(m.typeInfo()) && !staying(m.typeInfo()).contains(m);
            case FieldInfo f -> f.isStatic() && !f.isSynthetic() && hasCompanion(f.owner())
                                && !staying(f.owner()).contains(f);
            default -> false;
        };
    }

    /*
     The static members that stay in their generic type: those whose signature or code names one of its type parameters
     (C# source's private static MethodInfo GetMethodInfoForAction() => typeof(TRequest)...), and those that use one
     that stays, which the companion could reach only through a constructed type it has no arguments for.
     */
    private static Set<Object> staying(TypeInfo t) {
        Map<TypeInfo, Set<Object>> cache = CSharpContext.memo().staying;
        Set<Object> known = cache.get(t);
        if (known == null) {
            known = computeStaying(t);
            cache.put(t, known);
        }
        return known;
    }

    private static Set<Object> computeStaying(TypeInfo t) {
        List<TypeParameter> own = t.typeParameters();
        Map<Object, Element> code = new java.util.LinkedHashMap<>();
        Set<Object> stay = new HashSet<>();
        for (MethodInfo m : t.methods()) {
            if (!m.isStatic() && !m.isStaticInitializer() || m.isSynthetic()) continue;
            if (m.methodBody() != null) code.put(m, m.methodBody());
            if (perParameterization(m)) stay.add(m);
        }
        for (FieldInfo f : t.fields()) {
            if (!f.isStatic() || f.isSynthetic()) continue;
            if (f.initializer() != null && !f.initializer().isEmpty()) code.put(f, f.initializer());
            if (CstQueries.mentionsAny(f.type(), own)) stay.add(f);
        }
        boolean changed = true;
        while (changed) {
            changed = false;
            for (Map.Entry<Object, Element> e : code.entrySet()) {
                if (!stay.contains(e.getKey()) && uses(e.getValue(), own, stay)) {
                    stay.add(e.getKey());
                    changed = true;
                }
            }
        }
        return Set.copyOf(stay);
    }

    // code naming one of the type parameters (typeof(T), default(T), a local of T), or a member that stays
    private static boolean uses(Element code, List<TypeParameter> own, Set<Object> stay) {
        boolean[] found = {false};
        code.visit((Element e) -> {
            if (e instanceof Expression x && CstQueries.mentionsAny(x.parameterizedType(), own)
                || e instanceof MethodCall mc && stay.contains(mc.methodInfo())
                || e instanceof MethodReference mr && stay.contains(mr.methodInfo())
                || e instanceof VariableExpression ve && ve.variable() instanceof FieldReference fr
                   && stay.contains(fr.fieldInfo())) found[0] = true;
            return !found[0];
        });
        return found[0];
    }

    /*
     A static member whose signature names its class's type parameter, static Node<TValue>[] _emptyTree: C# has one per
     closed type, Java none at all, so it comes from C# source (maddi#239), and stays in its generic class.
     */
    private static boolean perParameterization(MethodInfo m) {
        List<TypeParameter> own = m.typeInfo().typeParameters();
        if (own.isEmpty()) return false;
        return CstQueries.mentionsAny(m.returnType(), own)
               || m.parameters().stream().anyMatch(p -> CstQueries.mentionsAny(p.parameterizedType(), own));
    }

    /** Type parameters C# would give a type nested in this one: its own, and those of its non-hoisted enclosing types. */
    private static boolean genericScope(TypeInfo typeInfo) {
        if (!typeInfo.typeParameters().isEmpty()) return true;
        TypeInfo enclosing = CstQueries.enclosing(typeInfo);
        return enclosing != null && !hoisted(typeInfo) && genericScope(enclosing);
    }

    /** The type C# declares in the namespace that contains this one: its primary type, or a hoisted type. */
    static TypeInfo topLevel(TypeInfo typeInfo) {
        TypeInfo t = typeInfo;
        while (true) {
            TypeInfo enclosing = CstQueries.enclosing(t);
            if (enclosing == null || hoisted(t)) return t;
            t = enclosing;
        }
    }

    /**
     * {@code type} has {@code ancestor} as a superclass or superinterface, at any depth. Not
     * {@code recursiveSuperTypeStream()}, which includes the enclosing type of an inner class.
     */
    static boolean inherits(TypeInfo type, TypeInfo ancestor) {
        Deque<TypeInfo> todo = new ArrayDeque<>(List.of(type));
        Set<TypeInfo> seen = new HashSet<>();
        while (!todo.isEmpty()) {
            TypeInfo t = todo.pop();
            if (!seen.add(t)) continue;
            if (t != type && t.equals(ancestor)) return true;
            if (t.parentClass() != null && t.parentClass().typeInfo() != null) todo.push(t.parentClass().typeInfo());
            t.interfacesImplemented().stream().filter(i -> i.typeInfo() != null).forEach(i -> todo.push(i.typeInfo()));
        }
        return false;
    }

    /**
     * A declaration of {@code owner} is foreign to {@code inner}, a type declared inside the code of another: owner is
     * neither {@code inner} nor a type inside it, nor one {@code inner} inherits from. Its instance members then
     * belong to an enclosing instance, which a hoisted or lifted C# type does not have.
     */
    static boolean foreign(TypeInfo owner, TypeInfo inner) {
        return !CstQueries.within(owner, inner) && !inherits(inner, owner);
    }

    /** A translated functional interface: its lambdas are printed with an adapter class, see CSharpTypePrinter. */
    static boolean lambdaAdapter(TypeInfo typeInfo) {
        if (!typeInfo.isInterface() || !translated(typeInfo) || CSharpContext.program().delegate(typeInfo)) return false;
        MethodInfo sam = CstSupertypes.singleAbstractMethod(typeInfo);
        return sam != null && sam.typeParameters().isEmpty();
    }

    /**
     * The library's method that a translated functional interface printed with an adapter has as its one abstract
     * method, {@code BiPredicate.test} of {@code MovableFilter extends BiPredicate<Solution_, Object>}: C#'s interface
     * cannot extend the delegate, it declares the method itself, {@code Test}. Null otherwise.
     */
    static MethodInfo librarySingleAbstractMethod(TypeInfo typeInfo) {
        if (typeInfo == null || !lambdaAdapter(typeInfo)) return null;
        MethodInfo sam = CstSupertypes.singleAbstractMethod(typeInfo);
        return translated(sam.typeInfo()) ? null : sam;
    }

    /** The program's own type, which the translation prints: not a library's, nor one a mapping excludes. */
    static boolean translated(TypeInfo typeInfo) {
        return typeInfo.compilationUnit() != null && !typeInfo.compilationUnit().externalLibrary()
               && !CSharpContext.libraries().excludes(typeInfo.primaryType());
    }

    private static boolean clashesInEnclosingType(TypeInfo typeInfo, String name) {
        if (typeInfo.isPrimaryType()) return false;
        var cuOrEnclosing = typeInfo.compilationUnitOrEnclosingType();
        TypeInfo enclosing = cuOrEnclosing.isRight() ? cuOrEnclosing.getRight() : null;
        return enclosing != null && (enclosing.simpleName().equals(name)
                                     || enclosing.subTypes().stream().anyMatch(st -> st.simpleName().equals(name)));
    }

    /** {@code getName} is {@code GetName}. */
    static String pascal(String s) {
        if (s.isEmpty() || !Character.isLowerCase(s.charAt(0))) return s;
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** {@code NOT_FOUND} is {@code NotFound}; a name that is not all capitals is only capitalized. */
    static String pascalFromConstant(String s) {
        if (!s.equals(s.toUpperCase()) || s.chars().noneMatch(Character::isLetter)) return pascal(s);
        StringBuilder sb = new StringBuilder();
        for (String part : s.split("_")) {
            if (part.isEmpty()) continue;
            sb.append(part.charAt(0)).append(part.substring(1).toLowerCase());
        }
        return sb.isEmpty() || !Character.isJavaIdentifierStart(sb.charAt(0)) ? s : sb.toString();
    }
}
