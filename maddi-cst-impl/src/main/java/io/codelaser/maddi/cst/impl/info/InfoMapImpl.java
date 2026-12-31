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

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import io.codelaser.maddi.cst.api.expression.AnnotationExpression;
import io.codelaser.maddi.cst.api.info.*;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.impl.element.CompilationUnitImpl;
import io.codelaser.maddi.cst.impl.statement.BlockImpl;

/*
BASIC RULE OF REWIRING: the fqn stays the same, as does the (name of the) source set.
Conceptually the object stays the same.

As a consequence, it doesn't really matter which object is used as the key.
 */
public class InfoMapImpl implements InfoMap {
    private final Map<TypeInfo, Map<Info, Info>> setOfPrimaryTypesToRewire;
    private final Set<TypeInfo> toRewire;
    // see InfoMapView#rewired: one copy per original object, so that identity-keyed DetailedSources find it
    private final IdentityHashMap<Object, Object> rewiredObjects = new IdentityHashMap<>();
    private final boolean carryIntrinsic;

    /*
     PHASE 3 RUNS ON SEVERAL THREADS, one primary type at a time, each with an InfoMapImpl of its own: 'parent' is the
     map the caller holds, and 'perPrimaryType' has the others. They share the copies of types, methods, fields and
     parameters (setOfPrimaryTypesToRewire); each has its own rewiredObjects. After phase 2 the parent's is only read.
     An object that two primary types share gets a copy in each: what needs one copy of it (DetailedSources, a method's
     variable data) is within one primary type.
     A type declared in a body is made on demand, also by a primary type that is not its own. That happens under one
     lock for all: a lock per primary type could deadlock, two types can need each other's. Looking up a copy of such a
     type, or of its members, takes the lock too: see finished.
     */
    private final InfoMapImpl parent;
    // filled for phase 3, emptied at the first use of the parent's rewiredObjects after it
    private final Map<TypeInfo, InfoMapImpl> perPrimaryType;
    private final Object inBodyLock;

    public InfoMapImpl(Set<TypeInfo> setOfPrimaryTypesToRewire) {
        this(setOfPrimaryTypesToRewire, Set.of(), false);
    }

    public InfoMapImpl(Set<TypeInfo> setOfPrimaryTypesToRewire, Set<TypeInfo> rebuiltPrimaryTypes) {
        this(setOfPrimaryTypesToRewire, rebuiltPrimaryTypes, false);
    }

    /**
     * @param setOfPrimaryTypesToRewire the primary types to copy: they are unchanged, but they reach types that were
     *                                  re-parsed, so their copies must be pointed at the new objects.
     * @param rebuiltPrimaryTypes       primary types that have <em>already</em> been rebuilt from source (the
     *                                  invalidated ones). They are not rewired — they are new objects already — but
     *                                  they must be in this map, or {@link #typeInfo(TypeInfo)} would hand a rewired
     *                                  type the stale object it used to reach: it returns its argument unchanged for
     *                                  any type whose primary type is not a key here. Seeding each of them under
     *                                  itself is enough, precisely because of the BASIC RULE above — a lookup of the
     *                                  old object finds the new one, equality being fqn + source set.
     * @param carryIntrinsic            a partial re-parse: carry the intrinsic tier, see {@link #carryIntrinsic()}
     */
    public InfoMapImpl(Set<TypeInfo> setOfPrimaryTypesToRewire, Set<TypeInfo> rebuiltPrimaryTypes,
                       boolean carryIntrinsic) {
        this.carryIntrinsic = carryIntrinsic;
        this.parent = null;
        this.perPrimaryType = new ConcurrentHashMap<>();
        this.inBodyLock = new Object();
        Map<TypeInfo, Map<Info, Info>> map = new HashMap<>();
        for (TypeInfo primaryType : setOfPrimaryTypesToRewire) {
            map.put(primaryType, new ConcurrentHashMap<>()); // filled by the rewire phases
        }
        for (TypeInfo rebuilt : rebuiltPrimaryTypes) {
            Map<Info, Info> seeded = new HashMap<>();
            seed(seeded, rebuilt);
            map.put(rebuilt, seeded);
        }
        this.setOfPrimaryTypesToRewire = Map.copyOf(map);
        this.toRewire = Set.copyOf(setOfPrimaryTypesToRewire);
    }

    // for phase 3 of one primary type
    private InfoMapImpl(InfoMapImpl parent) {
        this.carryIntrinsic = parent.carryIntrinsic;
        this.parent = parent;
        this.perPrimaryType = parent.perPrimaryType;
        this.inBodyLock = parent.inBodyLock;
        this.setOfPrimaryTypesToRewire = parent.setOfPrimaryTypesToRewire;
        this.toRewire = parent.toRewire;
    }

    @Override
    public boolean carryIntrinsic() {
        return carryIntrinsic;
    }

    /** Map every Info of an already-rebuilt type onto itself; the old objects resolve to these by equality. */
    private static void seed(Map<Info, Info> map, TypeInfo typeInfo) {
        map.put(typeInfo, typeInfo);
        for (MethodInfo methodInfo : typeInfo.constructorsAndMethods()) {
            map.put(methodInfo, methodInfo);
            for (ParameterInfo parameterInfo : methodInfo.parameters()) {
                map.put(parameterInfo, parameterInfo);
            }
        }
        for (FieldInfo fieldInfo : typeInfo.fields()) {
            map.put(fieldInfo, fieldInfo);
        }
        for (TypeInfo subType : typeInfo.subTypes()) {
            seed(map, subType);
        }
    }

    @Override
    public void put(TypeInfo typeInfo) {
        Map<Info, Info> map = setOfPrimaryTypesToRewire.get(typeInfo.primaryType());
        if (map != null) {
            map.put(typeInfo, typeInfo); // here, we use the "newly wired" object as a key; eq is based on fqn+source set
        }
    }

    @Override
    public void put(MethodInfo original, MethodInfo rewired) {
        Map<Info, Info> map = setOfPrimaryTypesToRewire.get(original.typeInfo().primaryType());
        if (map != null) {
            map.put(original, rewired); // here, we add the original, because the rewired's FQN has not been built yet
        }
    }

    @Override
    public void put(FieldInfo fieldInfo) {
        Map<Info, Info> map = setOfPrimaryTypesToRewire.get(fieldInfo.owner().primaryType());
        if (map != null) {
            map.put(fieldInfo, fieldInfo); // here, we use the "newly wired" object as a key; eq is based on fqn+source set
        }
    }

    @Override
    public void put(ParameterInfo original, ParameterInfo rewired) {
        Map<Info, Info> map = setOfPrimaryTypesToRewire.get(original.typeInfo().primaryType());
        if (map != null) {
            map.put(original, rewired); // here, we add the original, because the rewired's FQN has not been built yet
        }
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T> T rewired(T original, Supplier<T> rewire) {
        Object done = lookup(original);
        if (done != null) return (T) done;
        T result = rewire.get();
        // the computation may have registered this very object on the way (a type parameter does, before its bounds)
        synchronized (rewiredObjects) {
            Object registered = rewiredObjects.putIfAbsent(original, result);
            return registered == null ? result : (T) registered;
        }
    }

    private Object lookup(Object original) {
        if (parent != null) {
            Object done = parent.rewiredObjects.get(original); // of the phases before; not written in phase 3
            if (done != null) return done;
        } else {
            takeOverPerPrimaryType();
        }
        synchronized (rewiredObjects) {
            return rewiredObjects.get(original);
        }
    }

    /* the first use after phase 3, if any: from now on this map answers for all primary types */
    private void takeOverPerPrimaryType() {
        synchronized (rewiredObjects) {
            if (perPrimaryType.isEmpty()) return;
            for (InfoMapImpl one : perPrimaryType.values()) {
                one.rewiredObjects.forEach(rewiredObjects::putIfAbsent);
                one.rewiredObjects.clear();
            }
            perPrimaryType.clear();
        }
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T> T rewiredIfPresent(T original) {
        return (T) lookup(original);
    }

    @Override
    public void releaseRewireMemo() {
        synchronized (rewiredObjects) {
            perPrimaryType.clear();
            rewiredObjects.clear();
        }
    }

    @Override
    public void registerRewired(Object original, Object rewired) {
        if (parent == null) takeOverPerPrimaryType();
        synchronized (rewiredObjects) {
            rewiredObjects.put(original, rewired);
        }
    }

    @Override
    public TypeInfo typeInfo(TypeInfo typeInfo) {
        Map<Info, Info> map = setOfPrimaryTypesToRewire.get(typeInfo.primaryType());
        if (map == null) return typeInfo;
        TypeInfo result = (TypeInfo) finished(map, typeInfo, typeInfo);
        if (result == null) {
            registerMethodEnclosedOnDemand(typeInfo); // or another thread did, meanwhile
            result = (TypeInfo) map.get(typeInfo);
        }
        if (result == null && isRebuilt(typeInfo.primaryType())) return typeInfo;
        return Objects.requireNonNull(result, "Should have been present: " + typeInfo);
    }

    @Override
    public TypeInfo typeInfoNullIfAbsent(TypeInfo typeInfo) {
        Map<Info, Info> map = setOfPrimaryTypesToRewire.get(typeInfo.primaryType());
        if (map == null) return typeInfo;
        return (TypeInfo) map.get(typeInfo);
    }

    /** Only the types to rewire go through the phases: the rebuilt ones are new objects already, and are seeded. */
    public Set<TypeInfo> rewireAll() {
        for (TypeInfo primaryType : toRewire) {
            primaryType.rewirePhase0(this, null);
        }
        // every copy exists now: the units the copies were built in (see TypeInfoImpl.rewirePhase0) get their types
        for (TypeInfo primaryType : toRewire) {
            if (typeInfo(primaryType).compilationUnit() instanceof CompilationUnitImpl unit
                && unit != primaryType.compilationUnit()) {
                unit.rewireTypes(primaryType.compilationUnit(), this);
            }
        }
        for (TypeInfo primaryType : toRewire) {
            primaryType.rewirePhase1(this);
        }
        for (TypeInfo primaryType : toRewire) {
            primaryType.rewirePhase2(this);
        }
        for (TypeInfo primaryType : toRewire) perPrimaryType.put(primaryType, new InfoMapImpl(this));
        toRewire.parallelStream().forEach(primaryType -> primaryType.rewirePhase3(perPrimaryType.get(primaryType)));
        // the copies are made. The memo stays until releaseRewireMemo: the carry of a seeded analysis looks up the
        // copies of the old variable data's VariableInfos in it (rewiredIfPresent). Cleared here, every lookup missed
        // and no statement-level link was carried (fernflower: 358,487 of 358,487). The inspector replaces the map at
        // the next re-parse, so an unreleased memo holds one generation, not a chain of them.
        return toRewire.stream()
                .map(primaryType -> (TypeInfo) setOfPrimaryTypesToRewire.get(primaryType).get(primaryType))
                .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * The type values of the inner maps of the types we rewired: that is every type the phases created, the ones
     * {@link #typeInfoRecurseAllPhases} made on demand included. The rebuilt (seeded) primary types are excluded —
     * they are not ours, the parse produced and registered them.
     */
    @Override
    public Set<TypeInfo> rewiredTypes() {
        return toRewire.stream()
                .flatMap(primaryType -> setOfPrimaryTypesToRewire.get(primaryType).values().stream())
                .filter(info -> info instanceof TypeInfo)
                .map(info -> (TypeInfo) info)
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public TypeInfo typeInfoRecurseAllPhases(TypeInfo typeInfo) {
        synchronized (inBodyLock) {
            // its objects are those of its own primary type
            InfoMapImpl own = parent == null ? this : perPrimaryType.getOrDefault(typeInfo.primaryType(), this);
            return own.makeTypeInBody(typeInfo);
        }
    }

    private TypeInfo makeTypeInBody(TypeInfo typeInfo) {
        Map<Info, Info> map = setOfPrimaryTypesToRewire.get(typeInfo.primaryType());
        assert map != null;
        TypeInfo inMap = (TypeInfo) map.get(typeInfo);
        if (inMap != null) return inMap;
        // the enclosing type should already have been done — except for a nested anonymous type, whose enclosing
        // is itself an anonymous type that may not have been reached yet; recurse to register it first.
        TypeInfo enclosingType = typeInfoRecurseAllPhases(typeInfo.compilationUnitOrEnclosingType().getRight());
        // A lambda in a lambda has the class around both as its enclosing type; only its enclosing method names the outer
        // lambda. The outer one first: phase 2 asks for that method, and copying the outer body needs the inner copy
        // finished, not half made
        MethodInfo enclosingMethod = typeInfo.enclosingMethod();
        if (enclosingMethod != null && enclosingMethod.typeInfo().primaryType().equals(typeInfo.primaryType())) {
            typeInfoRecurseAllPhases(enclosingMethod.typeInfo());
        }
        // copying the body of either makes the types declared in it
        TypeInfo madeMeanwhile = (TypeInfo) map.get(typeInfo);
        if (madeMeanwhile != null) return madeMeanwhile;
        TypeInfo rewired = typeInfo.rewirePhase0(this, enclosingType);
        typeInfo.rewirePhase1(this);
        assert rewired != null : "Rewiring of " + typeInfo + " returns null";
        assert map.containsKey(typeInfo);
        typeInfo.rewirePhase2(this);
        typeInfo.rewirePhase3(this);
        return rewired;
    }

    @Override
    public MethodInfo methodInfo(MethodInfo methodInfo) {
        assert methodInfo != null;
        if (methodInfo.isSyntheticArrayConstructor()) {
            // it won't be in the map: its owner does not list it, but holds it
            TypeInfoImpl owner = (TypeInfoImpl) typeInfo(methodInfo.typeInfo());
            return owner.arrayConstructor(methodInfo.returnType().arrays(),
                    () -> createSyntheticArrayConstructor(methodInfo, owner));
        }
        TypeInfo owner = methodInfo.typeInfo();
        Map<Info, Info> map = setOfPrimaryTypesToRewire.get(owner.primaryType());
        if (map == null) return methodInfo;
        MethodInfo result = (MethodInfo) finished(map, methodInfo, owner);
        if (result == null) {
            registerMethodEnclosedOnDemand(owner); // or another thread did, meanwhile
            result = (MethodInfo) map.get(methodInfo);
        }
        if (result == null && isRebuilt(owner.primaryType())) return methodInfo;
        return Objects.requireNonNull(result, "Cannot find " + methodInfo.fullyQualifiedName());
    }

    private MethodInfo createSyntheticArrayConstructor(MethodInfo methodInfo, TypeInfo owner) {
        MethodInfo mi = new MethodInfoImpl(MethodInfoImpl.MethodTypeEnum.SYNTHETIC_ARRAY_CONSTRUCTOR,
                MethodInfoImpl.CONSTRUCTOR_NAME, owner);
        mi.builder()
                .setSynthetic(true)
                .addAnnotations(methodInfo.annotations().stream()
                        .map(a -> (AnnotationExpression) a.rewire(this)).toList())
                .addComments(methodInfo.comments().stream().map(c -> c.rewire(this)).toList())
                .setSource(methodInfo.rewireSource(this))
                .setReturnType(methodInfo.returnType().rewire(this))
                .addMethodModifier(MethodModifierEnum.PUBLIC)
                .setMethodBody(new BlockImpl.Builder().build())
                .setMissingData(methodInfo.missingData())
                .computeAccess();
        for (int i = 0; i < methodInfo.returnType().arrays(); i++) {
            ParameterInfo pii = methodInfo.parameters().get(i);
            ParameterInfo pi = mi.builder().addParameter(pii.name(), pii.parameterizedType());
            pi.builder()
                    .addAnnotations(methodInfo.annotations().stream()
                            .map(a -> (AnnotationExpression) a.rewire(this)).toList())
                    .addComments(pii.comments().stream().map(c -> c.rewire(this)).toList())
                    .setSource(pii.rewireSource(this));
        }
        mi.builder().commitParameters().commit();
        return mi;
    }

    @Override
    public FieldInfo fieldInfo(FieldInfo fieldInfo) {
        TypeInfo owner = fieldInfo.owner();
        Map<Info, Info> map = setOfPrimaryTypesToRewire.get(owner.primaryType());
        if (map == null) return fieldInfo;
        if (owner.fields().stream().noneMatch(f -> f == fieldInfo)) {
            // a field the analysis made rather than the parser: the link engine's virtual fields (§...) and its
            // hierarchy translations (a superclass field seen on a subtype, or a copy of a declared one) are FieldInfo
            // objects owned by a type without being among its fields. Prep's data holds none; the analyzer output a
            // seeded analysis carries does (CarryDerived). A copy on the rewired owner, made once per rewire like
            // every other copy. Before the lookup below: the map finds by name, and handing such a copy the declared
            // field instead changes how the analysis encodes it (Vstats against Fstats(17) on fernflower)
            return rewired(fieldInfo, () -> {
                FieldInfoImpl copy = new FieldInfoImpl(fieldInfo.name(), fieldInfo.isStatic(),
                        fieldInfo.type().rewire(this), typeInfo(owner));
                return withIdentityOf(fieldInfo, copy);
            });
        }
        FieldInfo result = (FieldInfo) finished(map, fieldInfo, owner);
        if (result == null) {
            registerMethodEnclosedOnDemand(owner); // or another thread did, meanwhile
            result = (FieldInfo) map.get(fieldInfo);
        }
        if (result == null && isRebuilt(owner.primaryType())) return fieldInfo;
        if (result == null && owner.getFieldByName(fieldInfo.name(), false) == null) {
            return rewired(fieldInfo, () -> rewiredNonMember(fieldInfo, owner));
        }
        return Objects.requireNonNull(result,
                () -> "Cannot find " + fieldInfo.fullyQualifiedName() + ", owner " + owner
                      + ", primary type " + owner.primaryType()
                      + " (in the rewire set, but this field was never registered)");
    }

    /*
     A field that is no member of its owner, so that no rewire phase registered it. Two kinds:
     - a field of a supertype, seen through the type that inherits it: the link engine translates a callee's 'this'
       into its caller's, and FieldInfoImpl.translate then gives an inherited field the caller's type as its owner.
       Its copy is the rewired declaration, owned by the rewired owner, with the view's own (rewired) type.
     - a virtual field of the link engine (§$, §$s, ...: VirtualFieldComputer), the hidden content of a type that
       declares none, such as one extending a library container. Its copy is itself, owned by the rewired owner, with
       its type rewired; it has no declaration, and its inspection (an empty initializer) names nothing of a generation.
     A member that is missing is not one of these: the caller still fails on it.
     */
    private FieldInfo rewiredNonMember(FieldInfo fieldInfo, TypeInfo owner) {
        TypeInfo rewiredOwner = typeInfo(owner);
        ParameterizedType rewiredType = fieldInfo.type().rewire(this);
        for (TypeInfo superType : owner.superTypesExcludingJavaLangObject()) {
            FieldInfo declared = superType.getFieldByName(fieldInfo.name(), false);
            if (declared != null && declared.owner() == superType) {
                return withIdentityOf(fieldInfo,
                        ((FieldInfoImpl) fieldInfo(declared)).reowned(rewiredOwner, rewiredType));
            }
        }
        return withIdentityOf(fieldInfo, ((FieldInfoImpl) fieldInfo).reowned(rewiredOwner, rewiredType));
    }

    // a copy equals its original: a client's identity (FieldInfo#identity) goes along, as TypeInfoImpl's copies do
    private static FieldInfo withIdentityOf(FieldInfo original, FieldInfo copy) {
        copy.setIdentity(original.identity());
        return copy;
    }

    @Override
    public ParameterInfo parameterInfo(ParameterInfo parameterInfo) {
        TypeInfo owner = parameterInfo.typeInfo();
        Map<Info, Info> map = setOfPrimaryTypesToRewire.get(owner.primaryType());
        if (map == null) return parameterInfo;
        ParameterInfo result = (ParameterInfo) finished(map, parameterInfo, owner);
        if (result == null) {
            registerMethodEnclosedOnDemand(owner); // or another thread did, meanwhile
            result = (ParameterInfo) map.get(parameterInfo);
        }
        if (result == null && isRebuilt(owner.primaryType())) return parameterInfo;
        return Objects.requireNonNull(result,
                () -> "Cannot find parameter " + parameterInfo + " of "
                      + parameterInfo.methodInfo().fullyQualifiedName()
                      + " (in the rewire set, but this parameter was never registered)");
    }

    /**
     * A primary type present in the map but <em>rebuilt</em> (reparsed and seeded onto itself), as opposed to one
     * we rewire. Its members are already the new objects, so an absent seed entry (e.g. seed does not walk
     * anonymous types) resolves to identity rather than a failure — see {@link #seed}.
     */
    private boolean isRebuilt(TypeInfo primaryType) {
        return setOfPrimaryTypesToRewire.containsKey(primaryType) && !toRewire.contains(primaryType);
    }

    /*
     The copy of an info, or null. In phase 3, what a body declares is copied while other threads look things up, and it
     is in the map before it is finished: a method without its parameters or its return type, which a variable made for
     it (a return variable) would keep. Whoever is making it holds the lock: wait. The maker itself has the lock already.
     */
    private Info finished(Map<Info, Info> map, Info info, TypeInfo owner) {
        if (parent == null || !declaredInBody(owner)) return map.get(info);
        synchronized (inBodyLock) {
            return map.get(info);
        }
    }

    // or made by the analysis: registerMethodEnclosedOnDemand copies both
    private static boolean declaredInBody(TypeInfo typeInfo) {
        TypeInfo t = typeInfo;
        while (t.enclosingMethod() == null && !analysisMade(t)) {
            if (t.compilationUnitOrEnclosingType().isLeft()) return false;
            t = t.compilationUnitOrEnclosingType().getRight();
        }
        return true;
    }

    /**
     * A type declared inside a method body — anonymous, lambda, or a <em>local class</em> — is not part of
     * {@code subTypes()}, so the structural rewire phases ({@code rewirePhase0/1}) never register it: it is
     * rewired lazily, when the thing that declares it is rewired ({@code ConstructorCallImpl.rewire} for an
     * anonymous type, {@code LocalTypeDeclarationImpl.rewire} for a local class, both via
     * {@link #typeInfoRecurseAllPhases}). A carried analysis value (e.g. {@code METHOD_LINKS}) can name such a
     * member <em>before</em> that body has been rewired — across types in the rewire cone, or simply because
     * within a type methods are rewired before fields ({@code TypeInfoImpl.rewirePhase3}). Rather than fail the
     * lookup, register the owner on demand here. {@link #typeInfoRecurseAllPhases} is idempotent and recurses
     * through the enclosing chain, so a fully-rewired outermost method-enclosed ancestor registers every nested
     * type and subtype beneath it.
     * <p>
     * The test is {@code enclosingMethod() != null}, which is what "declared inside a method body" means
     * ({@link TypeInfo#enclosingMethod()}: "the method whose body syntactically contains this type
     * declaration"). It used to be {@code isAnonymous()}, which is narrower — that is
     * {@code simpleName.startsWith("$")}, true for anonymous and lambda types only, while a local class keeps
     * its written name ({@code TypeInfoImpl(MethodInfo, String, int)}). A local class was therefore never
     * registered and the lookup failed with "Should have been present". It surfaces only when something
     * rewrites the enclosing method — an ordinary parse never asks — which is why it outlived the anonymous
     * case. Measured on a decompiler corpus: 21 methods across 3 types, each losing a whole primary type.
     * <p>
     * The analysis makes types of its own as well: the link engine's containers ({@code §TR}, the hidden content
     * of a type with type parameters T and R: VirtualFieldComputer), nested in the type they describe but none of its
     * {@code subTypes()}. A carried link names their virtual fields, so they are registered the same way; their
     * copy, too, stays out of the rewired enclosing type's {@code subTypes()} (maddi#238).
     * The caller retries its lookup.
     */
    private void registerMethodEnclosedOnDemand(TypeInfo owner) {
        // rebuilt/seeded types are new objects, never rewired
        if (!toRewire.contains(owner.primaryType())) return;
        synchronized (inBodyLock) {
            registerOutermostAbsent(owner);
        }
    }

    private void registerOutermostAbsent(TypeInfo owner) {
        TypeInfo primary = owner.primaryType();
        Map<Info, Info> map = setOfPrimaryTypesToRewire.get(primary);
        TypeInfo outermostAbsent = null;
        for (TypeInfo t = owner; t != null;
             t = t.compilationUnitOrEnclosingType().isRight() ? t.compilationUnitOrEnclosingType().getRight() : null) {
            if ((t.enclosingMethod() != null || analysisMade(t)) && map.get(t) == null) outermostAbsent = t;
        }
        if (outermostAbsent != null) typeInfoRecurseAllPhases(outermostAbsent);
    }

    // a synthetic type the parser did not make: nested in a type, but none of its subtypes
    private static boolean analysisMade(TypeInfo t) {
        if (!t.isSynthetic() || t.compilationUnitOrEnclosingType().isLeft()) return false;
        return t.compilationUnitOrEnclosingType().getRight().subTypes().stream().noneMatch(s -> s == t);
    }
}
