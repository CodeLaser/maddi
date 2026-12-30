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

package io.codelaser.maddi.inspection.api.resource;

import java.util.Collection;
import java.util.List;

import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.info.TypeInfo;

/**
 * manages all types that come in byte-code form.
 * also deals with the bootstrapping of types (Object, String, etc.)
 * <p>
 * lots of defaults because we make stubs.
 */
public interface CompiledTypesManager {

    default SourceSet javaBase() {
        throw new UnsupportedOperationException();
    }

    TypeData typeDataOrNull(String fqn, SourceSet sourceSetOfRequest, SourceSet nearestSourceSet, boolean complainSingle);

    interface TypeData {

        boolean isCompiled();

        SourceFile sourceFile();

        TypeInfo typeInfo();

        ByteCodeInspector.Data byteCodeInspectorData();

        void updateByteCodeInspectorData(ByteCodeInspector.Data data);
    }

    default Resources classPath() {
        throw new UnsupportedOperationException();
    }

    /** @deprecated renamed to {@link #typeIfLoaded(Class)} — note it is the PEEK, not {@link #type(Class)}. */
    @Deprecated
    default TypeInfo get(Class<?> clazz) {
        return typeIfLoaded(clazz.getCanonicalName(), javaBase());
    }

    void addTypeInfo(SourceFile sourceFile, TypeInfo typeInfo);

    default void setRewiredType(TypeInfo typeInfo) { throw new UnsupportedOperationException(); }

    /** {@link #setRewiredType} for every type a rewire produced; an implementation may do them faster together. */
    default void setRewiredTypes(Collection<TypeInfo> typeInfos) {
        typeInfos.forEach(this::setRewiredType);
    }

    /**
     * The type only if it has already been loaded, without loading anything. ⛔ A null means "not registered
     * (yet)", NOT "no such type" — which is rarely the question a caller wants answered, so prefer
     * {@link #type(String, SourceSet)}. This is the method an implementation provides; everything else here is
     * expressed in terms of it.
     * <p>
     * {@code sourceSetOfRequest} is the set that is asking, and an implementation is expected to honour it: when
     * one fully-qualified name is held by more than one source set, the answer is the one nearest the requester.
     */
    TypeInfo typeIfLoaded(String fullyQualifiedName, SourceSet sourceSetOfRequest);

    /**
     * Every loaded copy of a type, one per source set (a library in two versions has two); empty when none is
     * loaded. A peek like {@link #typeIfLoaded(String, SourceSet)}: nothing is loaded. The default knows of no
     * second copy and answers empty, which callers read as "resolve as before" (CodeLaser/maddi-mod#37).
     */
    default List<TypeInfo> typesIfLoaded(String fullyQualifiedName) {
        return List.of();
    }

    /** The peek by class literal; {@link #javaBase()} is the right source set for the JDK types it is used on. */
    default TypeInfo typeIfLoaded(Class<?> clazz) {
        return typeIfLoaded(clazz.getCanonicalName(), javaBase());
    }

    /**
     * @deprecated the name reads like the general accessor and is not: it answers only from what has already been
     * registered, and says nothing for everything else. Call {@link #type(String, SourceSet)} to resolve a type,
     * or {@link #typeIfLoaded(String, SourceSet)} when the question really is "is it already here?".
     */
    @Deprecated
    default TypeInfo get(String fullyQualifiedName, SourceSet sourceSetOfRequest) {
        return typeIfLoaded(fullyQualifiedName, sourceSetOfRequest);
    }

    /**
     * The type this fully-qualified name denotes for the given source set, or null: the accessor to reach for.
     * Answers from the registry when the type is already there and loads it from bytecode otherwise, so a caller
     * does not have to know which of the two applies — that is an implementation's business, and in the openjdk
     * front end the load is a rare tail (single digits over a whole test module; zero over most).
     * <p>
     * {@code sourceSetOfRequest} is the set that is asking. It decides which class path the name is resolved
     * against, and which of two same-named types is the nearer one — see
     * {@code JavaInspectorImpl.loadCompiledTypeOrNull}.
     */
    default TypeInfo type(String fullyQualifiedName, SourceSet sourceSetOfRequest) {
        // no loading of its own: an implementation that cannot read bytecode (the stubs this interface is full of)
        // answers from the registry, exactly as the old getOrLoad default did. Overridden where a load is possible.
        return typeIfLoaded(fullyQualifiedName, sourceSetOfRequest);
    }

    /**
     * {@link #type(String, SourceSet)}, with its members: a type already registered as a SHELL -- loaded lazily,
     * hierarchy only, because some other type's signature named it -- is completed first. The Java front end
     * completes its shells in a batch when its parse commits, so it never needs this; a front end that resolves
     * members AFTER that commit (the Kotlin one, in a mixed project) does, or {@code Path.toUri()} finds no method on
     * a {@code java.nio.file.Path} that has none yet. Completing is on request, per type, so a type that is only
     * mentioned stays a shell.
     */
    default TypeInfo typeWithMembers(String fullyQualifiedName, SourceSet sourceSetOfRequest) {
        return type(fullyQualifiedName, sourceSetOfRequest);
    }

    default TypeInfo type(Class<?> clazz, SourceSet sourceSetOfRequest) {
        return type(clazz.getCanonicalName(), sourceSetOfRequest);
    }

    /** The JDK types a caller reaches for by class literal; {@link #javaBase()} is the right source set for those. */
    default TypeInfo type(Class<?> clazz) {
        return type(clazz.getCanonicalName(), javaBase());
    }

    /**
     * @deprecated renamed to {@link #type(String, SourceSet)}: "OrLoad" names a rare tail (the bytecode load) in
     * what is the primary accessor, which is why it reads wrong at every call site.
     */
    @Deprecated
    default TypeInfo getOrLoad(String fullyQualifiedName, SourceSet sourceSetOfRequest) {
        return type(fullyQualifiedName, sourceSetOfRequest);
    }

    /** @deprecated renamed to {@link #type(Class, SourceSet)}. */
    @Deprecated
    default TypeInfo getOrLoad(Class<?> clazz, SourceSet sourceSetOfRequest) {
        return getOrLoad(clazz.getCanonicalName(), sourceSetOfRequest);
    }

    /** @deprecated renamed to {@link #type(Class)}. */
    @Deprecated
    default TypeInfo getOrLoad(Class<?> clazz) {
        return getOrLoad(clazz.getCanonicalName(), javaBase());
    }

    default void invalidate(TypeInfo typeInfo) {
        throw new UnsupportedOperationException();
    }

    /** {@link #invalidate} for each of these primary types; an implementation may do them faster together. */
    default void invalidateAll(Collection<TypeInfo> primaryTypes) {
        primaryTypes.forEach(this::invalidate);
    }

    default boolean packageContainsTypes(String packageName) {
        throw new UnsupportedOperationException();
    }

    default boolean isPackagePart(String string) { throw new UnsupportedOperationException(); }

    default void preload(String thePackage) {
        throw new UnsupportedOperationException();
    }

    default List<TypeInfo> primaryTypesInPackageEnsureLoaded(String packageName, SourceSet sourceSetOfRequest) {
        throw new UnsupportedOperationException();
    }

    default boolean acceptFQN(String fqn) {
        return !fqn.startsWith("jdk.internal.");
    }

    default List<TypeInfo> typesLoaded(Boolean compiled) {
        throw new UnsupportedOperationException();
    }
}
