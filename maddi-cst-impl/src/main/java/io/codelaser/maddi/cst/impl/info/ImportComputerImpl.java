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

package io.codelaser.maddi.cst.impl.info;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.codelaser.maddi.cst.api.element.Comment;
import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.element.ImportStatement;
import io.codelaser.maddi.cst.api.info.ImportComputer;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.impl.output.QualificationImpl;
import io.codelaser.maddi.cst.impl.output.TypeNameImpl;

public class ImportComputerImpl implements ImportComputer {
    private static final Logger LOGGER = LoggerFactory.getLogger(ImportComputerImpl.class);

    private final int minStar;
    private final Function<String, Collection<TypeInfo>> typesPerPackage;
    private final Set<TypeInfo> extra = new HashSet<>();
    private final Set<TypeInfo> doNotImport = new HashSet<>();
    private final Set<String> extraStaticImports = new HashSet<>();

    public ImportComputerImpl() {
        this(4, null);
    }

    public ImportComputerImpl(int minStar, Function<String, Collection<TypeInfo>> typesPerPackage) {
        this.minStar = minStar;
        this.typesPerPackage = typesPerPackage;
    }

    @Override
    public void add(TypeInfo typeInfo) {
        extra.add(typeInfo);
    }

    @Override
    public Set<TypeInfo> added() {
        Set<TypeInfo> added = new HashSet<>(extra);
        added.removeAll(doNotImport);
        return Set.copyOf(added);
    }

    @Override
    public void addStaticImport(String importString) {
        extraStaticImports.add(importString);
    }

    @Override
    public void doNotImport(TypeInfo typeInfo) {
        doNotImport.add(typeInfo);
    }

    /**
     * The qualifier recorded for a reference is the one the AUTHOR wrote, and that is the name verbatim text
     * needs in scope: {@code HashMap.Entry} needs {@code java.util.HashMap}. A printer, on the other hand,
     * renders a nested type down its DECLARING chain -- {@code Map.Entry} -- so that name has to resolve too.
     * The two coincide except when a nested type is named through a type that INHERITS it, and there a consumer
     * that copies text and one that prints the CST need different imports; hand out both rather than pick.
     * Returns {@code null} whenever the ordinary single import suffices.
     *
     * @see io.codelaser.maddi.cst.api.element.DetailedSources#qualifier(TypeInfo)
     */
    private static TypeInfo declaringQualifierIfDifferent(TypeInfo typeInfo, TypeInfo writtenQualifier) {
        if (writtenQualifier == typeInfo) return null; // written without qualification
        if (typeInfo.compilationUnitOrEnclosingType().isLeft()) return null; // top-level: nothing encloses it
        TypeInfo declaring = typeInfo.compilationUnitOrEnclosingType().getRight();
        return declaring == writtenQualifier ? null : declaring;
    }

    /**
     * A nested type declared by a SUPERTYPE is inherited into scope: {@code class Sub extends Base} resolves
     * {@code Base.Handle} by its bare name and needs no import for it. Importing it anyway is at best noise
     * and at worst does not compile — {@code import a.Base.Handle;} for a {@code protected} member from
     * another package is rejected outright ("Handle has protected access in Base").
     * <p>
     * ⛔ Found on OpenSearch, 2026-08-19: promoting one nested enum rewrote 247 files and added <b>209</b>
     * imports of inherited nested types — 176 × {@code RestHandler.Route}, 24 × the protected
     * {@code BaseRestHandler.RestChannelConsumer} — and {@code :server:compileJava} failed with 21 errors.
     * The public 185 would have compiled and shipped as diff noise nobody questioned, which is why this is
     * suppressed for the whole shape rather than only for the inaccessible half.
     * <p>
     * ⚠ Only the DECLARING type is consulted, not the whole enclosing chain: Java inherits a member type one
     * level, so {@code Base.Outer.Inner} is not in a subclass's scope unless the subclass extends
     * {@code Base.Outer} itself — which this test then sees, because that is its declaring type.
     */
    private static boolean inheritedIntoScope(CompilationUnit compilationUnit, TypeInfo ti) {
        if (ti.isPrimaryType()) return false;
        var enclosing = ti.compilationUnitOrEnclosingType();
        if (enclosing.isLeft()) return false;
        TypeInfo declaring = enclosing.getRight();
        List<TypeInfo> typesOfUnit = compilationUnit.types().stream()
                .flatMap(TypeInfo::recursiveSubTypeStream).toList();
        if (typesOfUnit.stream().noneMatch(t -> inherits(t, declaring))) return false;
        // ⛔ INTO THE BODY, NOT INTO THE HEADER. An inherited member type is in scope in the class BODY of the
        // type that inherits it (JLS 8.5, 6.3); the 'extends' and 'implements' clauses and the type parameter
        // bounds are outside that body. 'class Impl extends Base implements Route' therefore needs
        // 'import a.Base.Route' -- or the qualified spelling -- and without it is "cannot find symbol".
        // Found 2026-09-17 regenerating the closed-core class isolates: a stub whose header names a nested
        // interface of the interface it implements lost its import, and four trees stopped compiling on it.
        // The header is safe only when the type naming it is itself nested in a type that inherits the member.
        // ⚠ Errs towards an import: a header that spells the name qualified ('implements Base.Route') while a
        // body spells it bare now gets an import it does not strictly need. Legal, and rare.
        return typesOfUnit.stream().noneMatch(t -> namedInHeader(t, ti) && !nestedInAnInheritor(t, declaring));
    }

    /**
     * Is the member type {@code memberType} in scope by its simple name in the body of {@code t}? Yes when
     * {@code t}, or a type enclosing it, inherits it from the type that declares it.
     */
    static boolean inScopeInBodyOf(TypeInfo t, TypeInfo memberType) {
        var enclosing = memberType.compilationUnitOrEnclosingType();
        if (enclosing.isLeft()) return false;
        TypeInfo declaring = enclosing.getRight();
        return inherits(t, declaring) || nestedInAnInheritor(t, declaring);
    }

    private static boolean inherits(TypeInfo t, TypeInfo declaring) {
        return t.superTypesExcludingJavaLangObject().contains(declaring);
    }

    private static boolean nestedInAnInheritor(TypeInfo t, TypeInfo declaring) {
        var enclosing = t.compilationUnitOrEnclosingType();
        while (enclosing.isRight()) {
            TypeInfo outer = enclosing.getRight();
            if (inherits(outer, declaring)) return true;
            enclosing = outer.compilationUnitOrEnclosingType();
        }
        return false;
    }

    private static boolean namedInHeader(TypeInfo t, TypeInfo ti) {
        if (t.parentClass() != null && mentions(t.parentClass(), ti)) return true;
        if (t.interfacesImplemented().stream().anyMatch(pt -> mentions(pt, ti))) return true;
        return t.typeParameters().stream()
                .flatMap(tp -> tp.typeBounds().stream()).anyMatch(pt -> mentions(pt, ti));
    }

    private static boolean mentions(ParameterizedType pt, TypeInfo ti) {
        if (pt.typeInfo() == ti) return true;
        return pt.parameters().stream().anyMatch(p -> mentions(p, ti));
    }

    // a call to an inherited static method names the supertype when it is printed, and not in the source
    private static Stream<TypeInfo> superTypes(CompilationUnit compilationUnit) {
        return compilationUnit.types().stream().flatMap(TypeInfo::recursiveSubTypeStream)
                .flatMap(ti -> ti.superTypesExcludingJavaLangObject().stream());
    }

    private static class PerPackage {
        final List<TypeInfo> types = new LinkedList<>();

        @Override
        public String toString() {
            return types.toString();
        }
    }

    public Result go(CompilationUnit compilationUnit, Qualification q) {
        QualificationImpl qualification;
        if (q == null) {
            qualification = new QualificationImpl(false,
                    TypeNameImpl.Required.QUALIFIED_FROM_PRIMARY_TYPE, null);
        } else {
            qualification = new QualificationImpl(q.doNotQualifyImplicit(), q.typeNameRequired(), q.decorator());
        }

        Set<String> reservedNames = compilationUnit.types().stream()
                .flatMap(TypeInfo::recursiveSubTypeStream)
                .map(TypeInfo::simpleName).collect(Collectors.toUnmodifiableSet());
        // a type declared in this compilation unit owns its simple name: a referenced type with the same simple
        // name must be fully-qualified rather than imported, or the two would collide on the bare name
        reservedNames.forEach(qualification::reserveSimpleNameAgainstImport);
        compilationUnit.types().stream()
                .flatMap(ti -> ti.subTypes().stream()).forEach(qualification::addUnqualifiedType);

        /*
        there are 2 mechanisms to determine imports: duplicate naming (addTypeReturnImport)
        and TypeReferenceNature.FULLY_QUALIFIED.
         */
        Set<TypeInfo> typesReferenced = new HashSet<>(extra);
        Set<TypeInfo> javaLangReferenced = new HashSet<>(); // in scope without an import, unless hidden
        boolean keepPrimary = qualification.typeNameRequired() == TypeNameImpl.Required.QUALIFIED_FROM_PRIMARY_TYPE;
        compilationUnit.types().stream()
                .flatMap(typeInfo -> typeInfo.typesReferenced(null))
                .filter(Element.TypeReference::explicit)
                .forEach(tr -> {
                    if ("java.lang".equals(tr.typeInfo().packageName())) {
                        javaLangReferenced.add(tr.typeInfo().primaryType());
                    }
                    TypeInfo typeToImport = tr.typeToImport();
                    if (typeToImport != null) {
                        TypeInfo toImport;
                        if (keepPrimary) {
                            toImport = tr.typeInfo().primaryType();
                        } else if (reservedNames.contains(typeToImport.simpleName())) {
                            // see e.g. TestComposer, class OfField<F extends TypeDescriptor.OfField<F>>
                            toImport = typeToImport.primaryType();
                        } else {
                            toImport = typeToImport;
                        }
                        if (allowInImport(toImport)) {
                            typesReferenced.add(toImport);
                        }
                        if (!keepPrimary) {
                            TypeInfo declaring = declaringQualifierIfDifferent(tr.typeInfo(), typeToImport);
                            if (declaring != null) {
                                TypeInfo alsoImport = reservedNames.contains(declaring.simpleName())
                                        ? declaring.primaryType() : declaring;
                                if (allowInImport(alsoImport)) {
                                    typesReferenced.add(alsoImport);
                                }
                            }
                        }
                    } else {
                        qualification.addTypeNotImported(tr.typeInfo());
                    }
                });
        LOGGER.debug("Types referenced in {}: {}", compilationUnit, typesReferenced);

        String myPackage = compilationUnit.packageName();
        Map<String, PerPackage> typesPerPackage = new HashMap<>();
        // a type the caller has vetoed keeps its place in typesReferenced -- so conflict() still sees it and can
        // suppress an on-demand import that would collide with it -- but is never imported itself
        doNotImport.forEach(qualification::addTypeNotImported);
        // A top-level type of the unit's own package that the unit references owns its simple name too: a
        // single-type import of a same-named type would shadow it ('import java.util.Iterator;' in a unit of
        // io.vavr.collection, which has its own Iterator: GitHub #110). Reserved before any import is decided, so
        // the order of typesReferenced does not matter; the other type is then printed fully qualified.
        typesReferenced.stream()
                .filter(ti -> ti.isPrimaryType() && myPackage.equals(ti.packageName())
                              && !sameFile(ti.compilationUnit(), compilationUnit))
                .map(TypeInfo::simpleName)
                .forEach(qualification::reserveSimpleNameAgainstImport);
        // In the body of a type, a nested type it inherits hides an imported or java.lang type of that name: in a
        // subclass of jsoup's Evaluator, which declares a nested type Class, 'Class' is not java.lang.Class.
        Set<String> inheritedNames = namesOfInheritedNestedTypes(compilationUnit);
        Set<TypeInfo> hidden = typesReferenced.stream()
                .filter(ti -> ti.isPrimaryType() && inheritedNames.contains(ti.simpleName())
                              && !sameFile(ti.compilationUnit(), compilationUnit))
                .collect(Collectors.toUnmodifiableSet());
        hidden.forEach(qualification::addTypeNotImported);
        // A type of the unit's own package needs no import, but a nested type of this unit hides it all the same:
        // mybatis' JBoss6VFS extends VFS and declares a nested VFS, where 'VFS.invoke(..)' is not the superclass.
        Set<String> nestedNames = compilationUnit.types().stream()
                .flatMap(ti -> ti.subTypes().stream()).flatMap(TypeInfo::recursiveSubTypeStream)
                .map(TypeInfo::simpleName).collect(Collectors.toUnmodifiableSet());
        Stream.concat(typesReferenced.stream(), superTypes(compilationUnit))
                .filter(ti -> ti.isPrimaryType() && myPackage.equals(ti.packageName())
                              && nestedNames.contains(ti.simpleName())
                              && !sameFile(ti.compilationUnit(), compilationUnit))
                .forEach(qualification::addTypeNotImported);
        typesReferenced.forEach(ti -> {
            String packageName = ti.packageName();
            // Sharing a package puts a TOP-LEVEL type's simple name in scope, but not a nested one's: to write
            // 'PaymentDocumentValues' for 'GenerateCompletePDParameters.PaymentDocumentValues' you need the
            // import even from inside its own package.
            //
            // Only for a type the CALLER asked for, though. When the computer merely discovers a same-package
            // nested type by walking the unit, the printer renders it 'Outer.Inner' and no import is wanted --
            // importing it anyway rewrites perfectly good output ('Front.Helpers' -> 'import a.b.Front.Helpers'
            // plus a bare 'Helpers'). A caller that pastes verbatim text the computer cannot read, as the
            // isolators do, adds such a type explicitly and does get the import.
            boolean sameUnit = sameFile(ti.primaryType().compilationUnit(), compilationUnit);
            boolean inherited = inheritedIntoScope(compilationUnit, ti);
            // ⛔ NOT IMPORTED, SO PRINTED BY ITS SIMPLE NAME -- inside the types that inherit it. Left alone, the
            // printer renders an unimported nested type down its declaring chain, 'Base.Handle', and that resolves
            // only when 'Base' does: in a class written 'extends a.Base' with no import of it, javac says "package
            // Base does not exist". Found 2026-09-25 by split-method's generator, writing a helper parameter of an
            // inherited protected type. Recorded for the file here; the type printer marks it in scope per type
            // (inScopeInBodyOf), because another type of the same file need not inherit it.
            if (inherited) qualification.addInheritedMemberType(ti);
            boolean inScopeWithoutImport = sameUnit
                                           || myPackage.equals(packageName)
                                              && (ti.isPrimaryType() || !extra.contains(ti))
                                           || inherited;
            if (packageName != null && !inScopeWithoutImport && !doNotImport.contains(ti) && !hidden.contains(ti)) {
                boolean doImport = qualification.addTypeReturnImport(ti);
                LOGGER.debug("Do import of {}? {}", ti, doImport);
                if (doImport) {
                    PerPackage perPackage = typesPerPackage.computeIfAbsent(packageName, p -> new PerPackage());
                    perPackage.types.add(ti);
                }
            }
        });

        // after the imports: one of them may have taken the name as well
        javaLangReferenced.stream()
                .filter(ti -> !myPackage.equals(ti.packageName()))
                .filter(ti -> inheritedNames.contains(ti.simpleName()) || qualification.isSimpleNameTaken(ti.simpleName()))
                .forEach(qualification::addHiddenJavaLangType);

        LOGGER.debug("Types per package: {}", typesPerPackage);
        Map<String, List<Comment>> originalComments = compilationUnit
                .importStatements().stream()
                // Java accepts the same import twice (langchain4j's ImageContent imports Image twice)
                .collect(Collectors.toUnmodifiableMap(ImportStatement::importString, Element::comments, (a, b) -> a));

        // IMPROVE static fields and methods
        // IMPROVE order of imports: for now, we simply do alphabetic, and ensure there are no conflicts
        List<ImportDetails> imports = new ArrayList<>();
        for (Map.Entry<String, PerPackage> e : typesPerPackage.entrySet()) {
            PerPackage perPackage = e.getValue();
            if (perPackage.types.size() < minStar || conflict(e.getKey(), typesReferenced)) {
                for (TypeInfo ti : perPackage.types) {
                    String importString = ti.fullyQualifiedName();
                    imports.add(new ImportDetails(importString, originalComments.getOrDefault(importString, List.of())));
                }
            } else {
                List<Comment> comments = perPackage.types.stream().flatMap(ti ->
                                originalComments.getOrDefault(ti.fullyQualifiedName(), List.of()).stream())
                        .toList();
                imports.add(new ImportDetails(perPackage.types.getFirst().packageName() + ".*", comments));
            }
        }
        imports.sort(Comparator.comparing(ImportDetails::importString));
        /*
        Static imports are NOT computed: nothing in a CST asks for one, since the printer renders a member
        reference qualified and a static import is then dead (TestVariousPrint2Issues 'static import issue'
        pins that). Only a caller pasting verbatim text knows it needs one; addStaticImport is how it says so.
         */
        extraStaticImports.stream().sorted()
                .forEach(is -> imports.add(new ImportDetails("static " + is, originalComments.getOrDefault(is, List.of()))));
        return new Result(imports, qualification);
    }

    private boolean conflict(String packageWithStar, Set<TypeInfo> typesReferenced) {
        if (typesPerPackage == null) return true;
        Collection<TypeInfo> inPackageWithStar = typesPerPackage.apply(packageWithStar);
        Set<String> publicSimpleNamesAsSet = inPackageWithStar.stream()
                .filter(TypeInfo::isPubliclyAccessible)
                .map(TypeInfo::simpleName)
                .collect(Collectors.toUnmodifiableSet());
        for (TypeInfo referenced : typesReferenced) {
            if (!referenced.packageName().equals(packageWithStar) && publicSimpleNamesAsSet.contains(referenced.simpleName())) {
                return true;
            }
        }
        return false;
    }

    private static Set<String> namesOfInheritedNestedTypes(CompilationUnit compilationUnit) {
        return compilationUnit.types().stream()
                .flatMap(TypeInfo::recursiveSubTypeStream)
                .flatMap(t -> t.superTypesExcludingJavaLangObject().stream()).distinct()
                .flatMap(superType -> superType.subTypes().stream())
                .filter(nested -> nested.access() == null || !nested.access().isPrivate()) // not inherited
                .map(TypeInfo::simpleName).collect(Collectors.toUnmodifiableSet());
    }

    private static boolean allowInImport(TypeInfo typeInfo) {
        return !"java.lang".equals(typeInfo.packageName())
               && !typeInfo.isPrimitiveExcludingVoid() && !typeInfo.isVoid();
    }

    /*
     The same source file, not necessarily the same object: a rewired primary type lives in a COPY of its unit
     (TypeInfoImpl.rewirePhase0), while a type of the same file that was not rewired keeps the original.
     */
    private static boolean sameFile(CompilationUnit a, CompilationUnit b) {
        return a == b || a != null && b != null && a.uri() != null && a.equals(b);
    }
}
