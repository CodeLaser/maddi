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
import java.util.stream.Stream;

import io.codelaser.maddi.cst.api.element.Comment;
import io.codelaser.maddi.cst.api.info.*;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.type.TypeNature;
import io.codelaser.maddi.cst.impl.info.util.MethodMapImpl;

public class TypeInspectionImpl extends InspectionImpl implements TypeInspection {
    private final Set<TypeModifier> typeModifiers;
    private final List<MethodInfo> methods;
    private final List<MethodInfo> constructors;
    private final List<FieldInfo> fields;
    private final List<PropertyInfo> properties;
    private final ParameterizedType parentClass;
    private final TypeNature typeNature;
    private final boolean zeroInstance;
    private final boolean stackOnly;
    private final int inlineArrayLength;
    private final MethodInfo singleAbstractMethod;
    private final List<ParameterizedType> interfacesImplemented;
    private final List<TypeParameter> typeParameters;
    private final List<TypeInfo> subTypes;
    private final MethodInfo enclosingMethod;
    private final List<TypeInfo> permittedWhenSealed;
    private final Set<TypeInfo> superTypesExcludingJavaLangObject;
    private final int anonymousTypes;
    private final List<Comment> trailingComments;
    private final MethodMap methodMap;

    // private: the Builder is the only construction route, so every caller of this constructor is inside
    // this primary type. That is what lets the analyzer verify, rather than believe, that the collections it
    // stores are immutable. See docs/design/dynamic-immutability-feasibility.md.
    private TypeInspectionImpl(Inspection inspection,
                              Set<TypeModifier> typeModifiers,
                              List<MethodInfo> methods,
                              List<MethodInfo> constructors,
                              List<FieldInfo> fields,
                              List<PropertyInfo> properties,
                              ParameterizedType parentClass,
                              TypeNature typeNature,
                              boolean zeroInstance,
                              boolean stackOnly,
                              int inlineArrayLength,
                              MethodInfo singleAbstractMethod,
                              List<ParameterizedType> interfacesImplemented,
                              List<TypeParameter> typeParameters,
                              List<TypeInfo> subTypes,
                              MethodInfo enclosingMethod,
                              List<TypeInfo> permittedWhenSealed,
                              Set<TypeInfo> superTypesExcludingJavaLangObject,
                              int anonymousTypes,
                              List<Comment> trailingComments,
                              MethodMap methodMap) {
        super(inspection.access(), inspection.comments(), inspection.source(), inspection.isSynthetic(),
                inspection.annotations(), inspection.javaDoc());
        this.typeModifiers = typeModifiers;
        this.methods = methods;
        this.constructors = constructors;
        this.parentClass = parentClass;
        this.typeNature = typeNature;
        this.zeroInstance = zeroInstance;
        this.stackOnly = stackOnly;
        this.inlineArrayLength = inlineArrayLength;
        this.singleAbstractMethod = singleAbstractMethod;
        this.interfacesImplemented = interfacesImplemented;
        assert interfacesImplemented.size() == interfacesImplemented.stream().distinct().count()
                : "Extending multiple identical interfaces";
        this.subTypes = subTypes;
        this.fields = fields;
        this.properties = properties;
        this.typeParameters = typeParameters;
        this.enclosingMethod = enclosingMethod;
        this.permittedWhenSealed = permittedWhenSealed;
        this.superTypesExcludingJavaLangObject = superTypesExcludingJavaLangObject;
        this.anonymousTypes = anonymousTypes;
        this.trailingComments = trailingComments;
        this.methodMap = methodMap == null ? new MethodMapImpl(methods) : methodMap;
    }

    @Override
    public List<Comment> trailingComments() {
        return trailingComments;
    }

    /**
     * Deliberately NOT on {@link TypeInspection}: here it hands back a stored field, while the Builder computes
     * the set by walking the hierarchy — a modifying operation. One signature over both made the read-only
     * interface's method modifying (the analyzer meets over implementations), which capped every implementation
     * at mutable. See {@code docs/design/builder-interface-split-impact.md}.
     */
    public Set<TypeInfo> superTypesExcludingJavaLangObject() {
        return superTypesExcludingJavaLangObject;
    }

    @Override
    public List<TypeInfo> permittedWhenSealed() {
        return permittedWhenSealed;
    }

    @Override
    public int anonymousTypes() {
        return anonymousTypes;
    }

    @Override
    public boolean isFinal() {
        return typeModifiers.contains(TypeModifierEnum.FINAL);
    }

    @Override
    public List<TypeParameter> typeParameters() {
        return typeParameters;
    }

    @Override
    public Set<TypeModifier> modifiers() {
        return typeModifiers;
    }

    @Override
    public Stream<MethodInfo> methodStream() {
        return this.methods.stream();
    }

    @Override
    public List<MethodInfo> constructors() {
        return constructors;
    }

    @Override
    public TypeNature typeNature() {
        return typeNature;
    }

    @Override
    public boolean hasZeroInstance() {
        return zeroInstance;
    }

    @Override
    public boolean isStackOnly() {
        return stackOnly;
    }

    @Override
    public int inlineArrayLength() {
        return inlineArrayLength;
    }

    @Override
    public ParameterizedType parentClass() {
        return parentClass;
    }

    @Override
    public List<ParameterizedType> interfacesImplemented() {
        return interfacesImplemented;
    }

    @Override
    public MethodInfo singleAbstractMethod() {
        return singleAbstractMethod;
    }

    @Override
    public List<TypeInfo> subTypes() {
        return subTypes;
    }

    @Override
    public MethodMap methodMap() {
        return methodMap;
    }

    @Override
    public List<FieldInfo> fields() {
        return fields;
    }

    @Override
    public List<PropertyInfo> properties() {
        return properties;
    }

    @Override
    public boolean isAbstract() {
        return isAbstract(typeNature, typeModifiers);
    }

    public static class Builder extends InspectionImpl.Builder<TypeInfo.Builder> implements TypeInspection, TypeInfo.Builder {
        private final Set<TypeModifier> typeModifiers = new HashSet<>();
        private final List<MethodInfo> methods = new ArrayList<>();
        private final List<MethodInfo> constructors = new ArrayList<>();
        private final List<FieldInfo> fields = new ArrayList<>();
        private final List<PropertyInfo> properties = new ArrayList<>();
        private final List<ParameterizedType> interfacesImplemented = new ArrayList<>();
        private final List<TypeInfo> subTypes = new ArrayList<>();
        private final List<TypeParameter> typeParameters = new ArrayList<>();
        private final List<TypeInfo> permittedWhenSealed = new ArrayList<>();
        private final List<Comment> trailingComments = new ArrayList<>();
        private int anonymousTypes;

        private ParameterizedType parentClass;
        private TypeNature typeNature;
        private boolean zeroInstance;
        private boolean stackOnly;
        private int inlineArrayLength;
        private MethodInfo singleAbstractMethod;
        private final TypeInfoImpl typeInfo;
        private MethodInfo enclosingMethod;
        private MethodMap methodMap;

        private volatile boolean hierarchyDone;

        /** Build machinery, needed only by {@link #commit()}; see the product's method for why it is not on
         * {@link TypeInspection}. Walking parentClass()/interfacesImplemented() reaches other types'
         * on-demand loaders, which is what makes this modifying. */
        public Set<TypeInfo> superTypesExcludingJavaLangObject() {
            Set<TypeInfo> set = new HashSet<>();
            recursivelyComputeSuperTypesExcludingJLO(typeInfo, set);
            return set;
        }

        private void recursivelyComputeSuperTypesExcludingJLO(TypeInfo type, Set<TypeInfo> superTypes) {
            ParameterizedType parentPt = type.parentClass();
            if (parentPt != null) {
                TypeInfo parent = parentPt.typeInfo();
                if (!parent.isJavaLangObject() && superTypes.add(parent)) {
                    recursivelyComputeSuperTypesExcludingJLO(parent, superTypes);
                }
            }
            for (ParameterizedType interfaceImplemented : type.interfacesImplemented()) {
                TypeInfo i = interfaceImplemented.typeInfo();
                if (superTypes.add(i)) {
                    recursivelyComputeSuperTypesExcludingJLO(i, superTypes);
                }
            }
        }

        @Override
        public List<TypeInfo> permittedWhenSealed() {
            return permittedWhenSealed;
        }

        public Builder(TypeInfoImpl typeInfo) {
            this.typeInfo = typeInfo;
        }

        @Override
        public Builder setSingleAbstractMethod(MethodInfo singleAbstractMethod) {
            this.singleAbstractMethod = singleAbstractMethod;
            return this;
        }

        @Override
        public TypeInfo.Builder addSubType(TypeInfo subType) {
            subTypes.add(subType);
            return this;
        }

        @Override
        public TypeInfo.Builder addTypeModifier(TypeModifier typeModifier) {
            typeModifiers.add(typeModifier);
            return this;
        }

        @Override
        public List<TypeParameter> typeParameters() {
            return typeParameters;
        }

        @Override
        public Set<TypeModifier> modifiers() {
            return typeModifiers;
        }

        @Override
        public TypeInfo.Builder addMethod(MethodInfo methodInfo) {
            methods.add(methodInfo);
            return this;
        }

        @Override
        public TypeInfo.Builder addConstructor(MethodInfo constructor) {
            constructors.add(constructor);
            return this;
        }

        @Override
        public TypeInfo.Builder addField(FieldInfo field) {
            fields.add(field);
            return this;
        }

        @Override
        public TypeInfo.Builder addProperty(PropertyInfo property) {
            if (property.owner() != typeInfo) {
                throw new IllegalArgumentException("Property " + property + " belongs to another type than " + typeInfo);
            }
            properties.add(property);
            return this;
        }

        @Override
        public List<PropertyInfo> properties() {
            return properties;
        }

        @Override
        public MethodMap methodMap() {
            return methodMap;
        }

        @Override
        public TypeInfo.Builder commitMethods() {
            methodMap = new MethodMapImpl(methods);
            return this;
        }

        @Override
        public List<FieldInfo> fields() {
            return fields;
        }

        @Override
        public TypeInfo.Builder setTypeNature(TypeNature typeNature) {
            this.typeNature = typeNature;
            return this;
        }

        @Override
        public TypeInfo.Builder setZeroInstance(boolean zeroInstance) {
            this.zeroInstance = zeroInstance;
            return this;
        }

        @Override
        public boolean hasZeroInstance() {
            return zeroInstance;
        }

        @Override
        public TypeInfo.Builder setStackOnly(boolean stackOnly) {
            this.stackOnly = stackOnly;
            return this;
        }

        @Override
        public boolean isStackOnly() {
            return stackOnly;
        }

        @Override
        public TypeInfo.Builder setInlineArrayLength(int inlineArrayLength) {
            assert inlineArrayLength >= 0;
            this.inlineArrayLength = inlineArrayLength;
            return this;
        }

        @Override
        public int inlineArrayLength() {
            return inlineArrayLength;
        }

        @Override
        public TypeInfo.Builder setParentClass(ParameterizedType parentClass) {
            this.parentClass = parentClass;
            return this;
        }

        @Override
        public TypeInfo.Builder addInterfaceImplemented(ParameterizedType interfaceImplemented) {
            this.interfacesImplemented.add(interfaceImplemented);
            return this;
        }

        @Override
        public TypeInfo.Builder addOrSetTypeParameter(TypeParameter typeParameter) {
            if (typeParameters.size() <= typeParameter.getIndex()) {
                typeParameters.add(typeParameter);
            } else {
                typeParameters.set(typeParameter.getIndex(), typeParameter);
            }
            return this;
        }

        @Override
        public TypeInfo.Builder addPermittedType(TypeInfo typeInfo) {
            permittedWhenSealed.add(typeInfo);
            return this;
        }

        @Override
        public void clearAnnotations() {
            setAnnotations(new ArrayList<>());
        }

        @Override
        public void clearInterfacesImplemented() {
            interfacesImplemented.clear();
        }

        @Override
        public void commit() {
            List<TypeInfo> sortedSubTypes = subTypes.stream().sorted(Comparator.comparing(TypeInfo::simpleName)).toList();
            TypeInspection ti = new TypeInspectionImpl(this, Set.copyOf(typeModifiers), List.copyOf(methods),
                    List.copyOf(constructors), List.copyOf(fields), List.copyOf(properties), parentClass, typeNature, zeroInstance, stackOnly, inlineArrayLength, singleAbstractMethod,
                    List.copyOf(interfacesImplemented), List.copyOf(typeParameters), sortedSubTypes,
                    enclosingMethod, List.copyOf(permittedWhenSealed),
                    // unmodifiable: the product's getter hands the set out, and a caller could otherwise change a
                    // committed type's supertypes. A view rather than Set.copyOf, which would salt the iteration order
                    Collections.unmodifiableSet(superTypesExcludingJavaLangObject()), anonymousTypes,
                    List.copyOf(trailingComments), methodMap);
            if (ti.parentClass() == null
                && !typeInfo.isJavaLangObject()
                && typeNature != TypeNatureEnum.PRIMITIVE) {
                throw new UnsupportedOperationException(
                        "Cannot commit. Type " + typeInfo
                        + " has a null parent class, and it is not JLO. Its type nature is " + ti.typeNature());
            }
            assert !ti.typeNature().isEnum()
                   || ti.parentClass() != null && "java.lang.Enum".equals(ti.parentClass().typeInfo().fullyQualifiedName());
            assert !ti.typeNature().isAnnotation()
                   || "java.lang.annotation.Annotation".equals(ti.interfacesImplemented().getFirst().typeInfo().fullyQualifiedName());
            typeInfo.commit(ti);
        }

        @Override
        public Stream<MethodInfo> methodStream() {
            return this.methods.stream();
        }

        @Override
        public List<MethodInfo> constructors() {
            return constructors;
        }

        @Override
        public TypeNature typeNature() {
            return typeNature;
        }

        @Override
        public ParameterizedType parentClass() {
            return parentClass;
        }

        @Override
        public List<ParameterizedType> interfacesImplemented() {
            return interfacesImplemented;
        }

        @Override
        public MethodInfo singleAbstractMethod() {
            return singleAbstractMethod;
        }

        @Override
        public List<TypeInfo> subTypes() {
            return subTypes;
        }

        @Override
        public boolean isAbstract() {
            return TypeInspectionImpl.isAbstract(typeNature, typeModifiers);
        }

        @Override
        public List<MethodInfo> methods() {
            return methods;
        }

        @Override
        public Builder computeAccess() {
            Access fromModifiers = accessFromModifiers();
            if (typeInfo.compilationUnitOrEnclosingType().isLeft()) {
                setAccess(fromModifiers);
            } else {
                TypeInfo enclosingType = typeInfo.compilationUnitOrEnclosingType().getRight();
                Access fromEnclosing = enclosingType.access();
                if (fromEnclosing == null) {
                    throw new UnsupportedOperationException("Trying to compute access of " + typeInfo
                                                            + " (from modifiers: " + fromModifiers
                                                            + "), but access of enclosing type "
                                                            + enclosingType + " not yet set.");
                }
                Access combined = fromEnclosing.combine(fromModifiers);
                setAccess(combined);
            }
            return this;
        }

        private Access accessFromModifiers() {
            for (TypeModifier typeModifier : typeModifiers) {
                if (typeModifier.isPublic()) return AccessEnum.PUBLIC;
                if (typeModifier.isPrivate()) return AccessEnum.PRIVATE;
                if (typeModifier.isProtected()) return AccessEnum.PROTECTED;
                if (typeModifier.isInternal()) return AccessEnum.INTERNAL;
            }
            return AccessEnum.PACKAGE;
        }

        @Override
        public boolean hasBeenCommitted() {
            return typeInfo.hasBeenInspected();
        }

        @Override
        public Builder setEnclosingMethod(MethodInfo enclosingMethod) {
            this.enclosingMethod = enclosingMethod;
            return this;
        }

        @Override
        public MethodInfo enclosingMethod() {
            return enclosingMethod;
        }

        @Override
        public int getAndIncrementAnonymousTypes() {
            return anonymousTypes++;
        }

        @Override
        public Builder setAnonymousTypes(int anonymousTypes) {
            this.anonymousTypes = anonymousTypes;
            return this;
        }

        @Override
        public int anonymousTypes() {
            return anonymousTypes;
        }

        @Override
        public String toString() {
            return "TypeInspectionImpl.Builder of " + typeInfo;
        }

        @Override
        public boolean hierarchyNotYetDone() {
            return !hierarchyDone;
        }

        @Override
        public Builder hierarchyIsDone() {
            this.hierarchyDone = true;
            return this;
        }

        @Override
        public boolean isFinal() {
            return modifiers().contains(TypeModifierEnum.FINAL);
        }

        @Override
        public List<Comment> trailingComments() {
            return trailingComments;
        }

        @Override
        public TypeInfo.Builder addTrailingComments(List<Comment> comments) {
            this.trailingComments.addAll(comments);
            return this;
        }
    }

    private static boolean isAbstract(TypeNature typeNature, Set<TypeModifier> typeModifiers) {
        return typeNature.isInterface() || typeModifiers.stream().anyMatch(TypeModifier::isAbstract);
    }

    @Override
    public MethodInfo enclosingMethod() {
        return enclosingMethod;
    }
}
