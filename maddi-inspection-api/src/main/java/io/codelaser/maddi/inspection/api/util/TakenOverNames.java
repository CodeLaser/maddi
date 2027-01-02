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

package io.codelaser.maddi.inspection.api.util;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.element.ImportStatement;
import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.expression.ConstructorCall;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.statement.LocalTypeDeclaration;
import io.codelaser.maddi.cst.api.type.ParameterizedType;

/**
 * The names that mean something else after a re-parse, in files that did not change and use nothing that changed.
 * {@link DeclarationDependencies} cannot see these: the file relies on the class the name meant before.
 * <ul>
 *     <li>A new top-level class {@code a.Tool}. In a file of package {@code a}, {@code Tool} meant {@code b.Tool}
 *     through {@code import b.*}, or a class of {@code java.lang}; the class of the file's own package comes first. In
 *     a file of another package with {@code import a.*}, the name is ambiguous now. A file with
 *     {@code import b.Tool} is not affected, nor is one that cannot see {@code a.Tool}.</li>
 *     <li>{@code Mid} has another member class {@code Inner} than before: its own instead of the one it inherited from
 *     {@code Root}, or that of a new superclass. {@code Mid.Inner} means another class, and so does {@code Inner} in
 *     the body of a subclass of {@code Mid}; {@code Root.Inner} does not.</li>
 *     <li>{@code Tool} has a static method or field {@code fresh} that it did not have, and a file has
 *     {@code import static a.Tool.*}, or that of a type that inherits from {@code Tool}. {@code fresh("a")} meant a
 *     method of another import, and can mean this one; a field can take the place of a class name.</li>
 * </ul>
 * How a name was written comes from {@link Element.TypeReference#typeToImport()}, which needs detailed sources. Where
 * the model leaves it open, the file counts as affected: that costs a re-parse, where missing it keeps a wrong
 * reference that nothing reports.
 */
public final class TakenOverNames {

    /**
     * @param owner the type whose member class of this name is another one now
     * @param heirs the owner and the types that inherit from it, by fully qualified name
     */
    private record Member(String owner, String name, SourceSet sourceSet, Set<String> before, Set<String> heirs) {
    }

    /**
     * @param uses  the names of the static methods and fields that are new or differ, as in
     *              {@link DeclarationDependencies.Direct#uses()}
     * @param heirs the owner and the types that inherit from it, by fully qualified name
     */
    private record Statics(String owner, SourceSet sourceSet, Set<String> uses, Set<String> heirs) {
    }

    private final boolean detailedSources;
    private final Map<String, List<TypeInfo>> newTopLevel = new HashMap<>(); // by simple name
    private final List<Member> members = new ArrayList<>();
    private final List<Statics> statics = new ArrayList<>();

    /** @param detailedSources whether the types were parsed with detailed sources */
    public TakenOverNames(boolean detailedSources) {
        this.detailedSources = detailedSources;
    }

    /** A primary type that did not exist before. */
    public void addNew(TypeInfo primaryType) {
        newTopLevel.computeIfAbsent(primaryType.simpleName(), _ -> new ArrayList<>()).add(primaryType);
    }

    /**
     * A primary type whose declarations changed.
     *
     * @param all the primary types of the project
     */
    public void addChanged(TypeInfo before, TypeInfo now, Collection<TypeInfo> all) {
        Map<String, TypeInfo> old = new HashMap<>();
        before.recursiveSubTypeStream().forEach(t -> old.put(t.fullyQualifiedName(), t));
        now.recursiveSubTypeStream().forEach(type -> {
            TypeInfo previous = old.get(type.fullyQualifiedName());
            if (previous == null) return; // new itself: a member of 'before' has it under its name
            Map<String, Set<String>> classesBefore = memberClasses(previous);
            Map<String, Set<String>> classesNow = memberClasses(type);
            Set<String> names = new TreeSet<>(classesBefore.keySet());
            names.addAll(classesNow.keySet());
            names.removeIf(name -> classesBefore.getOrDefault(name, Set.of())
                    .equals(classesNow.getOrDefault(name, Set.of())));
            Set<String> uses = DeclarationSignature.newStatics(previous, type);
            if (names.isEmpty() && uses.isEmpty()) return;
            Set<String> heirs = heirs(type.fullyQualifiedName(), all);
            if (!uses.isEmpty()) {
                statics.add(new Statics(type.fullyQualifiedName(), type.compilationUnit().sourceSet(), uses, heirs));
            }
            for (String name : names) {
                members.add(new Member(type.fullyQualifiedName(), name, type.compilationUnit().sourceSet(),
                        classesBefore.getOrDefault(name, Set.of()), heirs));
            }
        });
    }

    public boolean isEmpty() {
        return newTopLevel.isEmpty() && members.isEmpty() && statics.isEmpty();
    }

    /**
     * The types that take over a name in this primary type: the new class, or the type with another member class.
     *
     * @return fully qualified names; empty when every name still means what it meant
     */
    public Set<String> in(TypeInfo primaryType) {
        if (isEmpty() || primaryType.compilationUnit() == null) return Set.of();
        SourceSet sourceSet = primaryType.compilationUnit().sourceSet();
        List<ImportStatement> imports = primaryType.compilationUnit().importStatements();
        Set<String> result = new TreeSet<>();
        List<Statics> imported = statics.stream().filter(s -> sees(sourceSet, s.sourceSet, new HashSet<>())
                && imports.stream().anyMatch(i -> i.isStatic() && i.isStar() && s.heirs.contains(withoutStar(i)))).toList();
        if (!imported.isEmpty()) {
            Set<String> uses = usesOf(primaryType);
            imported.stream().filter(s -> uses == null || !Collections.disjoint(s.uses, uses))
                    .forEach(s -> result.add(s.owner));
        }
        if (newTopLevel.isEmpty() && members.isEmpty()) return result;
        Set<TypeInfo> declared = new HashSet<>();
        declaredIn(primaryType, declared);
        List<Member> visible = members.stream().filter(m -> sees(sourceSet, m.sourceSet, new HashSet<>())).toList();
        // where the simple name alone reaches the member: in a subclass, or through import a.Mid.*
        Set<Member> bySimpleName = new HashSet<>();
        for (Member m : visible) {
            if (imports.stream().anyMatch(i -> importsMember(i, m))) result.add(m.owner);
            if (declared.stream().anyMatch(t -> inherits(t, m.owner))
                || imports.stream().anyMatch(i -> i.isStar() && m.heirs.contains(withoutStar(i)))) {
                bySimpleName.add(m);
            }
        }
        references(primaryType, declared).filter(Element.TypeReference::explicit).forEach(reference -> {
            TypeInfo type = reference.typeInfo();
            TypeInfo prefix = reference.typeToImport();
            // the types whose simple name may stand first in what was written
            List<TypeInfo> first = prefix == null ? List.of() : detailedSources && prefix == type ? List.of(type)
                    : withEnclosing(prefix == type ? type : prefix);
            for (TypeInfo t : first) {
                for (TypeInfo candidate : newTopLevel.getOrDefault(t.simpleName(), List.of())) {
                    if (takesOver(candidate, t, primaryType, imports)) result.add(candidate.fullyQualifiedName());
                }
            }
            for (Member m : visible) {
                if (bySimpleName.contains(m) && first.stream().anyMatch(t -> isOther(t, m))
                    || writtenAsMember(type, prefix, m)) {
                    result.add(m.owner);
                }
            }
        });
        return result;
    }

    /* null when they cannot be computed: the file may use any name */
    private static Set<String> usesOf(TypeInfo primaryType) {
        try {
            return DeclarationDependencies.direct(primaryType).uses();
        } catch (RuntimeException e) {
            return null;
        }
    }

    // ---- a new top-level class

    /* 'written' was reached by its simple name, or may have been: does 'candidate' get in between? */
    private static boolean takesOver(TypeInfo candidate, TypeInfo written, TypeInfo user, List<ImportStatement> imports) {
        if (candidate.equals(written)) return false;
        if (!sees(user.compilationUnit().sourceSet(), candidate.compilationUnit().sourceSet(), new HashSet<>())) {
            return false;
        }
        String name = candidate.simpleName();
        // 'import b.Tool' comes before the file's own package and before every import on demand
        if (imports.stream().anyMatch(i -> i.importString().endsWith("." + name))) return false;
        boolean nested = written.compilationUnitOrEnclosingType().isRight();
        String packageName = candidate.packageName();
        if (packageName.equals(user.packageName())) {
            // a member class in scope comes before the package; one that was imported on demand does not
            return !nested || imports.stream().anyMatch(ImportStatement::isStar);
        }
        if (!candidate.access().isPublic()) return false;
        String onDemand = packageName + ".*";
        if (imports.stream().noneMatch(i -> !i.isStatic() && i.importString().equals(onDemand))) return false;
        // the file's own package comes before the import; two imports on demand are ambiguous
        if (nested) return imports.stream().anyMatch(i -> i.isStar() && !i.importString().equals(onDemand));
        return !written.packageName().equals(user.packageName());
    }

    // ---- another member class

    /* the class has the member's name, and is not declared by the owner or an heir: those still mean their own */
    private static boolean isOther(TypeInfo type, Member m) {
        if (!type.simpleName().equals(m.name)) return false;
        return type.compilationUnitOrEnclosingType().isLeft()
               || !m.heirs.contains(type.compilationUnitOrEnclosingType().getRight().fullyQualifiedName());
    }

    /* was it written as Mid.Inner, or as Low.Inner where Low extends Mid? */
    private boolean writtenAsMember(TypeInfo type, TypeInfo prefix, Member m) {
        if (detailedSources && prefix != null) {
            if (prefix == type) return false; // Inner
            if (isOther(type, m) && m.heirs.contains(prefix.fullyQualifiedName())) return true; // Mid.Inner
            // Mid.Inner.Deep: the prefix is Root.Inner, and what stood before that is not known
            return withEnclosing(prefix).stream()
                    .anyMatch(t -> m.before.contains(t.fullyQualifiedName()) && isOther(t, m));
        }
        // a.Mid.Inner, or not recorded
        return withEnclosing(type).stream()
                .anyMatch(t -> m.before.contains(t.fullyQualifiedName()) && isOther(t, m));
    }

    /* import a.Mid.Inner, import a.Mid.Inner.Deep */
    private static boolean importsMember(ImportStatement importStatement, Member m) {
        String s = importStatement.importString();
        return m.heirs.stream().anyMatch(heir -> s.equals(heir + "." + m.name)
                                                 || s.startsWith(heir + "." + m.name + "."));
    }

    private static String withoutStar(ImportStatement importStatement) {
        String s = importStatement.importString();
        return s.substring(0, s.length() - 2);
    }

    /* by name, the class or classes that 'type.name' means: its own, otherwise those it inherits; not the private ones,
     which no other file can name */
    private static Map<String, Set<String>> memberClasses(TypeInfo type) {
        Map<String, Set<String>> map = new TreeMap<>();
        superTypes(type).forEach(superType -> memberClasses(superType)
                .forEach((name, classes) -> map.computeIfAbsent(name, _ -> new TreeSet<>()).addAll(classes)));
        for (TypeInfo sub : type.subTypes()) {
            if (!sub.access().isPrivate()) map.put(sub.simpleName(), new TreeSet<>(Set.of(sub.fullyQualifiedName())));
        }
        return map;
    }

    private static Set<String> heirs(String owner, Collection<TypeInfo> all) {
        Set<String> heirs = new HashSet<>();
        heirs.add(owner);
        for (TypeInfo primaryType : all) {
            primaryType.recursiveSubTypeStream().filter(t -> inherits(t, owner))
                    .forEach(t -> heirs.add(t.fullyQualifiedName()));
        }
        return heirs;
    }

    // by name: a type that was kept still refers to the owner's object of the generation before
    private static boolean inherits(TypeInfo type, String owner) {
        return type.fullyQualifiedName().equals(owner) || superTypes(type).anyMatch(t -> inherits(t, owner));
    }

    private static Stream<TypeInfo> superTypes(TypeInfo type) {
        return Stream.concat(Stream.ofNullable(type.parentClass()), type.interfacesImplemented().stream())
                .map(ParameterizedType::typeInfo).filter(t -> t != null && t != type);
    }

    // ---- the file

    /* the references written in the type; the general stream leaves out the bodies of anonymous and local classes */
    private static Stream<Element.TypeReference> references(TypeInfo primaryType, Set<TypeInfo> declared) {
        return Stream.concat(primaryType.typesReferenced(_ -> true),
                declared.stream().filter(t -> t.primaryType() != t && !isMember(t))
                        .flatMap(t -> t.typesReferenced(_ -> true)));
    }

    private static boolean isMember(TypeInfo type) {
        return type.compilationUnitOrEnclosingType().isRight()
               && type.compilationUnitOrEnclosingType().getRight().subTypes().contains(type);
    }

    /* the type, its nested types, and the anonymous and local classes in them */
    private static void declaredIn(TypeInfo type, Set<TypeInfo> declared) {
        if (type == null || !declared.add(type)) return;
        type.subTypes().forEach(t -> declaredIn(t, declared));
        type.constructorAndMethodStream().filter(m -> m.methodBody() != null)
                .forEach(m -> m.methodBody().visit(e -> declaredIn(e, declared)));
        type.fields().stream().filter(f -> f.initializer() != null)
                .forEach(f -> f.initializer().visit(e -> declaredIn(e, declared)));
    }

    private static boolean declaredIn(Element element, Set<TypeInfo> declared) {
        if (element instanceof ConstructorCall cc && cc.anonymousClass() != null) declaredIn(cc.anonymousClass(), declared);
        if (element instanceof LocalTypeDeclaration ltd) declaredIn(ltd.typeInfo(), declared);
        return true;
    }

    private static List<TypeInfo> withEnclosing(TypeInfo type) {
        List<TypeInfo> list = new ArrayList<>();
        for (TypeInfo t = type; t != null; ) {
            list.add(t);
            t = t.compilationUnitOrEnclosingType().isRight() ? t.compilationUnitOrEnclosingType().getRight() : null;
        }
        return list;
    }

    private static boolean sees(SourceSet from, SourceSet to, Set<SourceSet> visited) {
        if (from.equals(to)) return true;
        return visited.add(from) && from.dependencies().stream().anyMatch(d -> sees(d, to, visited));
    }
}
