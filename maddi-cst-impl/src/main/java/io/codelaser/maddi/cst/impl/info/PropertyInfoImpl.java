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

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.UnaryOperator;

import io.codelaser.maddi.cst.api.element.Source;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.PropertyInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.type.ParameterizedType;

/** See {@link PropertyInfo}: immutable; a new generation of the owner gets a new one ({@link #withMembers}). */
public final class PropertyInfoImpl implements PropertyInfo {
    private final String name;
    private final TypeInfo owner;
    private final ParameterizedType type;
    private final Kind kind;
    private final Map<Role, MethodInfo> accessors;
    private final FieldInfo backingField;
    private final Source source;

    public PropertyInfoImpl(String name, TypeInfo owner, ParameterizedType type, Kind kind,
                            Map<Role, MethodInfo> accessors, FieldInfo backingField, Source source) {
        this.name = Objects.requireNonNull(name);
        this.owner = Objects.requireNonNull(owner);
        this.type = Objects.requireNonNull(type);
        this.kind = Objects.requireNonNull(kind);
        // the accessors are the owner's methods; not checked here: a translation that leaves a method as it was keeps
        // that very MethodInfo in the owner's new generation (TypeInfoImpl.translate)
        if (accessors.isEmpty()) throw new IllegalArgumentException("A property needs an accessor: " + name);
        // insertion order: the declaration order of the accessors
        this.accessors = Collections.unmodifiableMap(new LinkedHashMap<>(accessors));
        this.backingField = backingField;
        this.source = source;
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public TypeInfo owner() {
        return owner;
    }

    @Override
    public ParameterizedType type() {
        return type;
    }

    @Override
    public Kind kind() {
        return kind;
    }

    @Override
    public Map<Role, MethodInfo> accessors() {
        return accessors;
    }

    @Override
    public FieldInfo backingField() {
        return backingField;
    }

    @Override
    public Source source() {
        return source;
    }

    @Override
    public PropertyInfo withMembers(TypeInfo newOwner, UnaryOperator<MethodInfo> methods,
                                    UnaryOperator<FieldInfo> fields, UnaryOperator<ParameterizedType> types) {
        Map<Role, MethodInfo> newAccessors = new LinkedHashMap<>();
        accessors.forEach((role, m) -> newAccessors.put(role, methods.apply(m)));
        return new PropertyInfoImpl(name, newOwner, types.apply(type), kind, newAccessors,
                backingField == null ? null : fields.apply(backingField), source);
    }

    @Override
    public String toString() {
        return kind.name().toLowerCase() + " " + owner.fullyQualifiedName() + "." + name + " " + accessors.keySet();
    }
}
