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

package io.codelaser.maddi.cst.impl.output;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.output.TypeNameRequired;
import io.codelaser.maddi.cst.api.variable.FieldReference;
import io.codelaser.maddi.cst.api.variable.This;
import io.codelaser.maddi.cst.api.variable.Variable;

public class QualificationImpl implements Qualification {
    public static final Qualification FULLY_QUALIFIED_NAMES = new QualificationImpl(false, TypeNameImpl.Required.FQN, null);
    public static final Qualification DESCRIPTORS = new QualificationImpl(false, TypeNameImpl.Required.DESCRIPTOR, null);
    public static final Qualification SIMPLE_NAMES = new QualificationImpl(false, TypeNameImpl.Required.SIMPLE, null);
    public static final Qualification SIMPLE_ONLY = new QualificationImpl(true, TypeNameImpl.Required.SIMPLE, null);

    private final TypeNameRequired typeNameRequired;
    private final Set<FieldInfo> unqualifiedFields = new HashSet<>();
    private final Set<FieldInfo> qualifiedFields = new HashSet<>();
    private final Set<MethodInfo> unqualifiedMethods = new HashSet<>();
    private final Set<This> unqualifiedThis = new HashSet<>();
    private final Set<TypeInfo> unqualifiedTypes = new HashSet<>();
    // top level only: member types SOME type of the file inherits from a supertype; see addInheritedMemberType
    private final Set<TypeInfo> inheritedMemberTypes = new HashSet<>();
    // this level and the levels below it: the inherited member types in scope by their simple name
    private final Set<TypeInfo> inheritedIntoScope = new HashSet<>();
    private final Map<TypeInfo, TypeNameImpl.Required> typesNotImported;
    // the simple names imported, and the type each one names
    private final Map<String, TypeInfo> simpleTypeNames;
    // simple names declared in this compilation unit; used only to block conflicting imports (a referenced type with
    // the same simple name must be fully-qualified). Kept separate from simpleTypeNames, which also drives the
    // simple-vs-qualified decision for *nested* types and must not be polluted by these reservations.
    private final Set<String> declaredSimpleNames;
    private final QualificationImpl parent;
    private final QualificationImpl top;
    private final boolean doNotQualifyImplicit;

    private final Decorator decorator;

    public QualificationImpl(boolean doNotQualifyImplicit, TypeNameRequired typeNameRequired, Decorator decorator) {
        parent = null;
        top = this;
        this.typeNameRequired = typeNameRequired;
        typesNotImported = new HashMap<>();
        simpleTypeNames = new HashMap<>();
        declaredSimpleNames = new HashSet<>();
        this.doNotQualifyImplicit = doNotQualifyImplicit;
        this.decorator = decorator;
    }

    public QualificationImpl(Qualification parent) {
        QualificationImpl pi = (QualificationImpl) parent;
        this.parent = pi;
        top = pi.top;
        typesNotImported = null;
        simpleTypeNames = null;
        declaredSimpleNames = null;
        this.typeNameRequired = parent.typeNameRequired();
        this.doNotQualifyImplicit = parent.doNotQualifyImplicit();
        this.decorator = pi.decorator;
    }

    @Override
    public boolean isFullyQualifiedNames() {
        return this == FULLY_QUALIFIED_NAMES;
    }

    @Override
    public boolean isSimpleOnly() {
        return this == SIMPLE_ONLY;
    }

    @Override
    public TypeNameRequired qualifierRequired(TypeInfo typeInfo) {
        // a local class (declared inside a method body) has no legal qualified form: its simple name,
        // in scope, is the only way to reference it
        if (typeInfo.enclosingMethod() != null) return TypeNameImpl.Required.SIMPLE;
        if (unqualifiedTypes.contains(typeInfo)) return TypeNameImpl.Required.SIMPLE;
        for (QualificationImpl level = this; level != null; level = level.parent) {
            if (level.inheritedIntoScope.contains(typeInfo)) return TypeNameImpl.Required.SIMPLE;
        }
        TypeNameImpl.Required ofPrimary = typeInfo.isPrimaryType() ? null
                : top.typesNotImported.get(typeInfo.primaryType());
        // java.lang.Thread.State, also when State itself is not imported, as it is written in full
        if (ofPrimary == TypeNameImpl.Required.FQN_ALSO_JAVA_LANG) return ofPrimary;
        TypeNameImpl.Required r = top.typesNotImported.get(typeInfo);
        if (r != null) {
            return r;
        }
        // a nested type printed from its primary type ('Try.Data') needs the primary type's simple name to mean that
        // type. When the primary type was not imported because its name is taken (by the unit's own 'Try', or by
        // another import), 'Try.Data' would resolve against the wrong 'Try': fully qualified instead
        // (CodeLaser/maddi#114)
        if (!typeInfo.isPrimaryType()
            && (typeNameRequired == TypeNameImpl.Required.QUALIFIED_FROM_PRIMARY_TYPE
                || typeNameRequired == TypeNameImpl.Required.QUALIFIED_FROM_PRIMARY_TYPE_FOLLOW_EXISTING)
            && ofPrimary == TypeNameImpl.Required.FQN) {
            return TypeNameImpl.Required.FQN;
        }
        // the simple name is the type's when the type was imported; when another type took it, 'Outer.Impl.Builder'
        // printed 'Builder' would mean that one, 'import a.c.Builder' (CodeLaser/maddi#176)
        if (typeNameRequired != null && !typeInfo.equals(top.simpleTypeNames.get(typeInfo.simpleName()))) {
            return typeNameRequired;
        }
        return TypeNameImpl.Required.SIMPLE;
    }

    @Override
    public boolean qualifierRequired(MethodInfo methodInfo) {
        if (unqualifiedMethods.contains(methodInfo)) return false;
        // we rely on the import computer to explicitly add methods that have been statically imported
        return parent == null || parent.qualifierRequired(methodInfo);
    }

    @Override
    public boolean doNotQualifyImplicit() {
        return doNotQualifyImplicit;
    }

    @Override
    public boolean qualifierRequired(Variable variable) {
        if (variable instanceof FieldReference fieldReference) {
            if (qualifiedFields.contains(fieldReference.fieldInfo())) return true;
            if (unqualifiedFields.contains(fieldReference.fieldInfo())) return false;
            if (fieldReference.fieldInfo().isStatic()) {
                // we rely on the import computer to explicitly state which static fields have been imported
                return parent == null || parent.qualifierRequired(variable);
            }
            // instance fields, however, must be explicitly marked as "qualify"
            return parent != null && parent.qualifierRequired(variable);
        }
        if (variable instanceof This thisVar) {
            if (thisVar.typeInfo().isAnonymous()) return false;
            QualificationImpl levelWithData = this;
            while (levelWithData.unqualifiedThis.isEmpty()) {
                levelWithData = levelWithData.parent;
                if (levelWithData == null)
                    return false; // we did not start properly at the top, we're e.g. only outputting a method
            }
            return !levelWithData.unqualifiedThis.contains(thisVar);
        }
        return false;
    }

    public void fieldMaskedByLocal(FieldInfo fieldInfo) {
        qualifiedFields.add(fieldInfo);
    }

    @Override
    public void addField(FieldInfo fieldInfo) {
        boolean newName = unqualifiedFields.stream().noneMatch(fi -> fi.name().equals(fieldInfo.name()));
        if (newName) {
            unqualifiedFields.add(fieldInfo);
        } // else: we'll have to qualify, because the name has already been taken
    }

    @Override
    public void addUnqualifiedType(TypeInfo typeInfo) {
        unqualifiedTypes.add(typeInfo);
    }

    /**
     * A member type that some type of the file inherits from a supertype, and that is therefore not imported.
     * Recorded by the import computer, for the file; it changes nothing by itself. Whether the simple name may be
     * PRINTED depends on where: see {@link #addInheritedIntoScope}.
     */
    public void addInheritedMemberType(TypeInfo typeInfo) {
        top.inheritedMemberTypes.add(typeInfo);
    }

    public Set<TypeInfo> inheritedMemberTypes() {
        return top.inheritedMemberTypes;
    }

    /**
     * An inherited member type is in scope by its simple name in the body of the type that inherits it, and in
     * the types nested in that body (JLS 8.5, 6.3) -- not in the rest of the file. The type printer marks it on
     * the level of each type it prints that inherits it, directly or through an enclosing type; the mark holds on
     * that level and on every level below it (method bodies), unlike {@link #addUnqualifiedType}, which holds for
     * one level only.
     * <p>
     * ⛔ Found 2026-09-25 by split-method's generator in a class written {@code extends a.base.Base}, which imports
     * nothing from {@code a.base}: the helper's parameter printed {@code Widget}, but the record printed next to
     * it printed {@code Base.Widget}, and javac said "package Base does not exist" (#100).
     * <p>
     * ⛔ NOT FOR THE WHOLE FILE. #100 first marked it once, at the top: a second top-level type of the same file
     * that does not inherit it then printed the bare name as well, which is "cannot find symbol" there.
     */
    public void addInheritedIntoScope(TypeInfo typeInfo) {
        inheritedIntoScope.add(typeInfo);
    }

    // reserve a declared type's simple name so a referenced type with the same simple name (e.g. an imported
    // java.util.ArrayList while this compilation unit declares its own 'ArrayList') is not imported, but
    // fully-qualified instead -- otherwise both would print as the bare name and collide
    public void reserveSimpleNameAgainstImport(String simpleName) {
        if (declaredSimpleNames != null) declaredSimpleNames.add(simpleName);
    }

    @Override
    public void addThis(This thisVar) {
        unqualifiedThis.add(thisVar);
    }

    @Override
    public void addMethodUnlessOverride(MethodInfo methodInfo) {
        boolean newMethod = unqualifiedMethods.stream().noneMatch(mi -> mi.isOverloadOf(methodInfo));
        if (newMethod) {
            unqualifiedMethods.add(methodInfo);
        }
    }

    public void addTypeNotImported(TypeInfo typeInfo) {
        assert typesNotImported != null;
        typesNotImported.put(typeInfo, TypeNameImpl.Required.FQN);
    }

    /** A java.lang type whose simple name means another type in this file: printed with its package. */
    public void addHiddenJavaLangType(TypeInfo typeInfo) {
        typesNotImported.put(typeInfo, TypeNameImpl.Required.FQN_ALSO_JAVA_LANG);
    }

    /** Whether the simple name means a type of this file, a reserved one, or an imported one. */
    public boolean isSimpleNameTaken(String simpleName) {
        return simpleTypeNames != null && simpleTypeNames.containsKey(simpleName)
               || declaredSimpleNames != null && declaredSimpleNames.contains(simpleName);
    }

    public boolean addTypeReturnImport(TypeInfo typeInfo) {
        assert parent == null; // only add these at the top level
        assert typesNotImported != null; // to keep IntelliJ happy
        assert simpleTypeNames != null;
        // IMPROVE also code for subtypes!
        if (simpleTypeNames.containsKey(typeInfo.simpleName()) || declaredSimpleNames.contains(typeInfo.simpleName())) {
            typesNotImported.put(typeInfo, TypeNameImpl.Required.FQN);
            return false;
        } else {
            simpleTypeNames.put(typeInfo.simpleName(), typeInfo);
            return true;
        }
    }

    @Override
    public TypeNameRequired typeNameRequired() {
        return typeNameRequired;
    }

    @Override
    public Decorator decorator() {
        return decorator;
    }
}
