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

package io.codelaser.maddi.inspection.impl.parser;

import java.util.*;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.codelaser.maddi.cst.api.element.Comment;
import io.codelaser.maddi.cst.api.element.Source;
import io.codelaser.maddi.cst.api.expression.AnnotationExpression;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.Lambda;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.info.TypeParameter;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.statement.Block;
import io.codelaser.maddi.cst.api.statement.Statement;
import io.codelaser.maddi.cst.api.translate.TranslationMap;
import io.codelaser.maddi.cst.api.type.NamedType;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.LocalVariable;
import io.codelaser.maddi.cst.api.variable.Variable;
import io.codelaser.maddi.inspection.api.parser.GenericsHelper;
import io.codelaser.maddi.inspection.api.parser.MethodTypeParameterMap;

public record GenericsHelperImpl(Runtime runtime) implements GenericsHelper {
    private static final Logger LOGGER = LoggerFactory.getLogger(GenericsHelperImpl.class);

    @Override
    public MethodTypeParameterMap newMethodTypeParameterMap(MethodInfo methodInfo, Map<NamedType, ParameterizedType> concreteTypes) {
        return new MethodTypeParameterMapImpl(methodInfo, concreteTypes);
    }

    @Override
    public MethodTypeParameterMap findSingleAbstractMethodOfInterface(ParameterizedType parameterizedType) {
        return findSingleAbstractMethodOfInterface(parameterizedType, true);
    }

    /**
     * @param complain If false, accept that we're in a functional interface, and do not complain. Only used in the recursion.
     *                 If true, then starting point of the recursion. We need a functional interface, and will complain at the end.
     * @return the combination of method and initial type parameter map
     */
    @Override
    public MethodTypeParameterMap findSingleAbstractMethodOfInterface(ParameterizedType parameterizedType,
                                                                      boolean complain) {
        if (parameterizedType.typeInfo() == null) return null;
        MethodInfo theMethod = parameterizedType.typeInfo().singleAbstractMethod();
        if (theMethod == null) {
            if (complain) {
                throw new UnsupportedOperationException(noSingleAbstractMethod(parameterizedType));
            }
            return null;
        }
        /* if theMethod comes from a superType, we need a full type parameter map,
           e.g., BinaryOperator -> BiFunction.apply, we need concrete values for T, U, V of BiFunction
         */
        Map<NamedType, ParameterizedType> map;
        if (theMethod.typeInfo().equals(parameterizedType.typeInfo())) {
            map = parameterizedType.initialTypeParameterMap();
        } else {
            map = makeTypeParameterMap(theMethod, parameterizedType, new HashSet<>());
            assert map != null; // the method must be somewhere in the hierarchy
        }
        return newMethodTypeParameterMap(theMethod, map);
    }

    /**
     * Why there is no single abstract method, in terms a caller can act on.
     * <p>
     * The bare "Cannot find a single abstract method in the interface java.util.function.IntPredicate" reads
     * as a parser bug — {@code IntPredicate} plainly has one — and has been mistaken for one repeatedly. The
     * usual cause is not the interface: it is that the type is <b>resolvable but not loaded</b>. A lazily
     * loaded {@code TypeInfo} carries no methods and never reaches {@code commit()}, so the scanner's
     * {@code computeSAM} was never run on it ({@code ClassSymbolScanner}, the {@code loadMode != LAZILY}
     * branch). Anything that builds a method reference or a lambda asks for the SAM, so a consumer that
     * writes such code against types it has only resolved has to preload them first —
     * {@code javaInspector.preload("java.base::java.util.function")}.
     * <p>
     * The other two cases are real answers about the type and worth separating from that one: it is not an
     * interface at all, or it is one and has the wrong number of abstract methods.
     */
    private static String noSingleAbstractMethod(ParameterizedType parameterizedType) {
        TypeInfo typeInfo = parameterizedType.typeInfo();
        String what = parameterizedType.detailedString();
        if (!typeInfo.hasBeenInspected()) {
            return "No single abstract method in " + what + ": the type is resolvable but NOT LOADED, so it"
                   + " has no methods to choose from. Preload its package before asking for a functional"
                   + " interface, e.g. preload(\"java.base::java.util.function\").";
        }
        if (!typeInfo.isInterface()) {
            return "No single abstract method in " + what + ": it is not an interface ("
                   + typeInfo.typeNature() + ").";
        }
        List<MethodInfo> abstractMethods = typeInfo.methods().stream()
                .filter(m -> !m.isStatic() && !m.isDefault() && !m.isOverloadOfJLOMethod())
                .toList();
        return "No single abstract method in " + what + ": it is a loaded interface with "
               + abstractMethods.size() + " abstract method(s)"
               + (abstractMethods.isEmpty() ? "" : " " + abstractMethods.stream().map(MethodInfo::name)
                .collect(Collectors.toList())) + ", so it is not a functional interface.";
    }

    /*
    The same class twice on a class path (CodeLaser/maddi#246): IntelliJ's util-8.jar carries
    kotlin.jvm.functions.Function0 as the stdlib does, and the stdlib's TypeInfo came out with the other copy's
    single abstract method. Its owner is then a TypeInfo of the same name outside the hierarchy, where the walk below
    found nothing and the caller got a null map (an NPE in Map.copyOf, maddi's own tree, 2026-12-06). The twin's type
    parameters are its own, so they take the type's arguments by position. NOSAMTWIN switches this off.
     */
    private static boolean isTwin(TypeInfo here, TypeInfo methodOwner) {
        return !NO_SAM_TWIN && here != methodOwner
               && here.fullyQualifiedName().equals(methodOwner.fullyQualifiedName())
               && here.typeParameters().size() == methodOwner.typeParameters().size();
    }

    private static final boolean NO_SAM_TWIN = System.getenv("NOSAMTWIN") != null;

    private Map<NamedType, ParameterizedType> makeTypeParameterMap(MethodInfo methodInfo,
                                                                   ParameterizedType here,
                                                                   Set<TypeInfo> visited) {
        if (visited.add(here.typeInfo())) {
            if (here.typeInfo().equals(methodInfo.typeInfo())) {
                return here.initialTypeParameterMap();
            }
            if (isTwin(here.typeInfo(), methodInfo.typeInfo()) && here.parameters().size()
                                                                == methodInfo.typeInfo().typeParameters().size()) {
                Map<NamedType, ParameterizedType> twinMap = new HashMap<>();
                List<TypeParameter> twinTps = methodInfo.typeInfo().typeParameters();
                for (int i = 0; i < twinTps.size(); i++) twinMap.put(twinTps.get(i), here.parameters().get(i));
                return twinMap;
            }
            for (ParameterizedType superType : here.typeInfo().interfacesImplemented()) {
                Map<NamedType, ParameterizedType> map = makeTypeParameterMap(methodInfo, superType, visited);
                if (map != null) {
                    Map<NamedType, ParameterizedType> concreteHere = here.initialTypeParameterMap();
                    Map<NamedType, ParameterizedType> newMap = new HashMap<>();
                    for (Map.Entry<NamedType, ParameterizedType> e : map.entrySet()) {
                        ParameterizedType newValue;
                        if (e.getValue().isTypeParameter()) {
                            newValue = concreteHere.get(e.getValue().typeParameter());
                        } else {
                            newValue = e.getValue();
                        }
                        newMap.put(e.getKey(), newValue);
                    }
                    return newMap;
                }
            }
        }
        return null; // not here
    }

    /*
    Starting from a formal type (List<E>), fill in a translation map given a concrete type (List<String>)
    IMPORTANT: the formal type has to have its formal parameters present, i.e., starting from TypeInfo,
    you should call this method on typeInfo.asParameterizedType(inspectionProvider) to ensure all formal
    parameters are present in this object.

    In the case of functional interfaces, this method goes via the SAM, avoiding the need of a formal implementation
    of the interface (i.e., a functional interface can have a SAM which is a function (1 argument, 1 return type)
    without explicitly implementing java.lang.function.Function)

    The third parameter decides the direction of the relation between the formal and the concrete type.
    When called from ParseMethodCallExpr, for example, 'this' is the parameter's formal parameter, and the concrete
    type has to be assignable to it.
     */

    @Override
    public Map<NamedType, ParameterizedType> translateMap(ParameterizedType formalType,
                                                          ParameterizedType concreteType,
                                                          boolean concreteTypeIsAssignableToThis) {
        return translateMap(formalType, concreteType, concreteTypeIsAssignableToThis, 0, null);
    }

    private Map<NamedType, ParameterizedType> translateMap(ParameterizedType formalType,
                                                           ParameterizedType concreteType,
                                                           boolean concreteTypeIsAssignableToThis,
                                                           int infiniteLoopProtection,
                                                           Set<ParameterizedType> visited) {
        if (infiniteLoopProtection > 20) {
            throw new UnsupportedOperationException("Infinite loop protection: " + formalType + "->"
                                                    + concreteType + ", " + concreteTypeIsAssignableToThis);
        }
        if (formalType.parameters().isEmpty()) {
            if (formalType.isTypeParameter()) {
                if (formalType.arrays() > 0
                    && concreteType.arrays() >= formalType.arrays()
                    && !concreteType.isFunctionalInterface()) {
                    return Map.of(formalType.typeParameter(), concreteType.copyWithFewerArrays(formalType.arrays()));
                }
                return Map.of(formalType.typeParameter(), concreteType);
            }
            // String <-- String, no translation map
            return Map.of();
        }
        assert formalType.typeInfo() != null;
        // no hope if Object or unbound wildcard is the best we have
        if (concreteType.typeInfo() == null || concreteType.isJavaLangObject()) return Map.of();

        if (formalType.isFunctionalInterface() && concreteType.isFunctionalInterface()) {
            return translationMapForFunctionalInterfaces(formalType, concreteType, concreteTypeIsAssignableToThis,
                    infiniteLoopProtection, visited);
        }

        // formal type does have type parameters; concrete type may or may not have them
        Map<NamedType, ParameterizedType> formalMap;
        if (formalType.typeInfo() == concreteType.typeInfo()) {
            // see Lambda_8 Stream<R>, R from flatmap -> Stream<T>
            formalMap = formalType.forwardTypeParameterMap();
            // see TestGenericsHelper,1: List<List<...>>, List<ArrayList<...>>
            if (concreteType.parameters().size() == formalType.parameters().size()) {
                int i = 0;
                for (ParameterizedType formalParameter : formalType.parameters()) {
                    ParameterizedType concreteParameter = concreteType.parameters().get(i);
                    // NOTE: this descent must NOT go via the public 3-arg overload: that one restarts with
                    // infiniteLoopProtection == 0 and visited == null, which makes both cycle breakers
                    // unreachable as soon as a functional interface names itself over its own type parameter
                    // (Factory<T> whose SAM takes Map<String, Factory<T>>): the pair 211-264 then recurses
                    // without bound. See TestGenericsHelper,3. The counter is passed on unincremented, so that
                    // it keeps counting functional-interface descents only, as it did before; 'visited' is what
                    // terminates this cycle.
                    Map<NamedType, ParameterizedType> recursive = translateMap(formalParameter, concreteParameter,
                            concreteTypeIsAssignableToThis, infiniteLoopProtection, visited);
                    if (!recursive.isEmpty()) {
                        formalMap.putAll(recursive);
                    }
                    ++i;
                }
            }//else: concrete type may not have them (List<...> vs ArrayList)
        } else if (concreteTypeIsAssignableToThis) {
            // this is the super type (Set), concrete type is the subtype (HashSet)
            formalMap = mapInTermsOfParametersOfSuperType(concreteType.typeInfo(), formalType);
        } else {
            // concrete type is the super type, we MUST work towards the supertype!
            formalMap = mapInTermsOfParametersOfSubType(formalType.typeInfo(), concreteType);
        }
        Map<NamedType, ParameterizedType> mapOfConcreteType = concreteType.initialTypeParameterMap();
        if (formalMap == null) return mapOfConcreteType;
        return combineMaps(mapOfConcreteType, formalMap);
    }

    /*
    Tests: TestMethodCall1,4: does not need recursion protection
           TestMethodCall7,7: does not need recursion protection, but needs OR instead of AND in visited.add() checks.
           TestMethodCall7,8: needs recursion protection.
           TestMethodCall8,9:
    for example:
    formalType = Function<? super T, ? extends U extends Comparable<? super U>>
    concreteType = a.b.X.$2 (actually, a lambda Line->String)
     */
    private Map<NamedType, ParameterizedType> translationMapForFunctionalInterfaces(ParameterizedType formalType,
                                                                                    ParameterizedType concreteType,
                                                                                    boolean concreteTypeIsAssignableToThis,
                                                                                    int infiniteLoopProtection,
                                                                                    Set<ParameterizedType> visitedIn) {
        Map<NamedType, ParameterizedType> res = new HashMap<>();
        Set<ParameterizedType> visited = visitedIn == null ? new HashSet<>() : visitedIn;
        MethodTypeParameterMap methodTypeParameterMap = findSingleAbstractMethodOfInterface(formalType);
        List<ParameterInfo> methodParams = methodTypeParameterMap.methodInfo().parameters();
        MethodTypeParameterMap concreteTypeMap = findSingleAbstractMethodOfInterface(concreteType);
        List<ParameterInfo> concreteTypeAbstractParams = concreteTypeMap.methodInfo().parameters();

        if (methodParams.size() != concreteTypeAbstractParams.size()) {
            // TODO dubbo OSS project encounters this
            LOGGER.debug("Have different param sizes for functional interface " +
                         formalType.detailedString() + " method " +
                         methodTypeParameterMap.methodInfo().fullyQualifiedName() + " and " +
                         concreteTypeMap.methodInfo().fullyQualifiedName());
            return res;
        }
        for (int i = 0; i < methodParams.size(); i++) {
            ParameterizedType abstractTypeParameter = methodParams.get(i).parameterizedType();
            ParameterizedType concreteTypeParameter = concreteTypeMap.getConcreteTypeOfParameter(runtime, i);
            if (visited.add(abstractTypeParameter) || visited.add(concreteTypeParameter)) {
                res.putAll(translateMap(abstractTypeParameter, concreteTypeParameter, concreteTypeIsAssignableToThis,
                        infiniteLoopProtection + 1, visited));
            }
            // the following code is used by TestMethodCall8,9
            ParameterizedType formalMapped = methodTypeParameterMap.getConcreteTypeOfParameter(runtime, i);
            if (formalMapped.isTypeParameter()) {
                res.put(formalMapped.typeParameter(), concreteTypeParameter);
            }
        }
        if (!res.isEmpty() && !methodTypeParameterMap.concreteTypes().isEmpty()) {
            // See TestMethodCall11,2
            // in res: T in pub -> ResourceRegion
            // in concreteTypes: T in pub -> T in Mono
            // we need T in Mono -> ResourceRegion
            Map<NamedType, ParameterizedType> addToRes = new HashMap<>();
            for (Map.Entry<NamedType, ParameterizedType> entry : res.entrySet()) {
                ParameterizedType pt = methodTypeParameterMap.concreteTypes().get(entry.getKey());
                if (pt != null && pt.isTypeParameter()) { // FIXME and check: type parameter that we're interested in
                    addToRes.put(pt.typeParameter(), entry.getValue());
                }
            }
            res.putAll(addToRes);
        }
        // and now the return type
        ParameterizedType myReturnType = methodTypeParameterMap.getConcreteReturnType(runtime);
        ParameterizedType concreteReturnType = concreteTypeMap.getConcreteReturnType(runtime);
        if (visited.add(myReturnType) || visited.add(concreteReturnType)) {
            res.putAll(translateMap(myReturnType, concreteReturnType, concreteTypeIsAssignableToThis,
                    infiniteLoopProtection + 1, visited));
        }
        return res;
    }

    /*
     StringMap<V> -> HashMap<K,V> -> Map<K, V>

     M2: K(map) -> K(hashmap), M1: K(hashmap) -> String

     M1: E=0 in Set -> String, M2: Target = E=0 in Collection.
     We must make the link between E in Collection and E in set

     TODO this code is pretty dedicated; it should be recursive? TODO clean-up, extend
  */
    @Override
    public Map<NamedType, ParameterizedType> biDirectionalCombineMaps(Map<NamedType, ParameterizedType> m1,
                                                                      Map<NamedType, ParameterizedType> m2) {
        Map<NamedType, ParameterizedType> r1 = combineMaps(m1, m2);
        Map<NamedType, ParameterizedType> r2 = combineMaps(m2, m1);
        r1.putAll(r2);
        return r1;
    }

    @Override
    public Map<NamedType, ParameterizedType> combineMaps(Map<NamedType, ParameterizedType> m1,
                                                         Map<NamedType, ParameterizedType> m2) {
        assert m1 != null;
        Map<NamedType, ParameterizedType> addToM1 = new HashMap<>();
        m1.forEach((nt, pt) -> {
            // can we map E in Set to E in Collection
            if (nt instanceof TypeParameter tp && tp.getOwner().isLeft()) {
                TypeInfo owner = tp.getOwner().getLeft();
                if (owner.parentClass().hasTypeParameters()) {
                    Map<NamedType, ParameterizedType> map = mapInTermsOfParametersOfSubType(owner, owner.parentClass());
                    addToM1IfNonNull(nt, map, addToM1, pt);
                }
                for (ParameterizedType interfaceType : owner.interfacesImplemented()) {
                    if (interfaceType.hasTypeParameters()) {
                        Map<NamedType, ParameterizedType> map = mapInTermsOfParametersOfSubType(owner, interfaceType);
                        addToM1IfNonNull(nt, map, addToM1, pt);
                    }
                }
            }
        });
        addToM1.putAll(m1);
        return m2.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey,
                e -> e.getValue().isTypeParameter()
                        ? addToM1.getOrDefault(e.getValue().typeParameter(), e.getValue())
                        : e.getValue(),
                (v1, v2) -> {
                    throw new UnsupportedOperationException();
                }, LinkedHashMap::new));
    }

    private static void addToM1IfNonNull(NamedType nt, Map<NamedType, ParameterizedType> map,
                                         Map<NamedType, ParameterizedType> addToM1,
                                         ParameterizedType pt) {
        if (map != null) {
            map.forEach((nt2, pt2) -> {
                if (nt2.equals(nt) && pt2.typeParameter() != null) {
                    addToM1.put(pt2.typeParameter(), pt);
                }
            });
        }
    }

    @Override
    public Map<NamedType, ParameterizedType> mapInTermsOfParametersOfSuperType(TypeInfo ti,
                                                                               ParameterizedType superType) {
        if (superType.typeInfo() == ti) {
            // distance 0: the link machinery's virtual-field walk can ask a type about itself (guava's
            // recursive generics, e.g. self-bounded builders); the forward map alone is the answer.
            // The parser proper never hits this case (formerly an assert).
            return superType.forwardTypeParameterMap();
        }
        if (ti.parentClass() != null) {
            if (ti.parentClass().typeInfo() == superType.typeInfo()) {
                Map<NamedType, ParameterizedType> forward = superType.forwardTypeParameterMap();
                Map<NamedType, ParameterizedType> formal = ti.parentClass().initialTypeParameterMap();
                return biDirectionalCombineMaps(forward, formal); // TestMethodCall11,10 requires the bi-directionality
            }
            Map<NamedType, ParameterizedType> map = mapInTermsOfParametersOfSuperType(ti.parentClass().typeInfo(), superType);
            if (map != null) {
                return combineMaps(ti.parentClass().initialTypeParameterMap(), map);
            }
        }
        for (ParameterizedType implementedInterface : ti.interfacesImplemented()) {
            if (implementedInterface.typeInfo() == superType.typeInfo()) {
                Map<NamedType, ParameterizedType> forward = superType.forwardTypeParameterMap();
                Map<NamedType, ParameterizedType> formal = implementedInterface.initialTypeParameterMap();
                return combineMaps(formal, forward);
            }
            Map<NamedType, ParameterizedType> map = mapInTermsOfParametersOfSuperType(implementedInterface.typeInfo(), superType);
            if (map != null) {
                return combineMaps(implementedInterface.initialTypeParameterMap(), map);
            }
        }
        return null; // not in this branch of the recursion
    }

    // practically the duplicate of the previous, except that we should parameterize initialTypeParameterMap as well to collapse them
    @Override
    public Map<NamedType, ParameterizedType> mapInTermsOfParametersOfSubType(TypeInfo ti,
                                                                             ParameterizedType superType) {
        assert superType.typeInfo() != ti;
        if (ti.parentClass() != null) {
            if (ti.parentClass().typeInfo() == superType.typeInfo()) {
                return ti.parentClass().forwardTypeParameterMap();
            }
            Map<NamedType, ParameterizedType> map = mapInTermsOfParametersOfSubType(ti.parentClass().typeInfo(),
                    superType);
            if (map != null) {
                return combineMaps(map, ti.parentClass().forwardTypeParameterMap());
            }
        }
        for (ParameterizedType implementedInterface : ti.interfacesImplemented()) {
            if (implementedInterface.typeInfo() == superType.typeInfo()) {
                return implementedInterface.forwardTypeParameterMap();
            }
            Map<NamedType, ParameterizedType> map = mapInTermsOfParametersOfSubType(implementedInterface.typeInfo(),
                    superType);
            if (map != null) {
                return combineMaps(map, implementedInterface.forwardTypeParameterMap());
            }
        }
        return null; // not in this branch of the recursion
    }

    @Override
    public ExpressionBuilder newLambdaExpressionBuilder() {
        return new ExpressionBuilderImp();
    }

    public class ExpressionBuilderImp implements ExpressionBuilder {
        private final List<Variable> variables = new ArrayList<>();
        private MethodInfo enclosingMethod;
        private TypeInfo enclosingType;
        private Expression expression;
        private Source source;
        private Source sourceForStatement;
        private final List<Comment> comments = new ArrayList<>();
        private final List<AnnotationExpression> annotations = new ArrayList<>();
        private ParameterizedType forwardType;

        @Override
        public ExpressionBuilder setEnclosingType(TypeInfo typeInfo) {
            this.enclosingType = typeInfo;
            return this;
        }

        @Override
        public ExpressionBuilder setEnclosingMethod(MethodInfo enclosingMethod) {
            this.enclosingMethod = enclosingMethod;
            if (enclosingMethod != null) {
                this.enclosingType = enclosingMethod.typeInfo();
            }
            return this;
        }

        @Override
        public ExpressionBuilder addVariable(Variable variable) {
            variables.add(variable);
            return this;
        }

        @Override
        public ExpressionBuilder setExpression(Expression expression) {
            this.expression = expression;
            return this;
        }

        @Override
        public ExpressionBuilder setForwardType(ParameterizedType forwardType) {
            this.forwardType = forwardType;
            return this;
        }

        @Override
        public ExpressionBuilder setSourceForStatement(Source source) {
            this.sourceForStatement = source;
            return this;
        }

        @Override
        public Lambda build() {
            int typeIndex = enclosingType.builder().getAndIncrementAnonymousTypes();
            TypeInfo anonymousType = runtime.newAnonymousType(enclosingType, typeIndex);
            anonymousType.builder()
                    .setAccess(runtime.accessPrivate())
                    .setTypeNature(runtime.typeNatureClass())
                    .setParentClass(runtime.objectParameterizedType());
            ParameterizedType concreteReturnType = expression.parameterizedType();

            MethodTypeParameterMap singleAbstractMethod = findSingleAbstractMethodOfInterface(forwardType);

            MethodInfo sam = singleAbstractMethod.methodInfo();
            MethodInfo methodInfo = runtime.newMethod(anonymousType, sam.name(), runtime.methodTypeMethod());
            MethodInfo.Builder miBuilder = methodInfo.builder();

            TranslationMap.Builder tmBuilder = runtime().newTranslationMapBuilder();
            for (Variable variable : variables) {
                ParameterInfo pi;
                if (variable instanceof LocalVariable lv && lv.isUnnamed()) {
                    pi = miBuilder.addUnnamedParameter(variable.parameterizedType());
                } else {
                    pi = miBuilder.addParameter(variable.simpleName(), variable.parameterizedType());
                }
                pi.builder().commit();
                tmBuilder.put(variable, pi);
            }
            Expression tExpression = expression.translate(tmBuilder.build());

            Statement returnStatement = runtime.newReturnBuilder()
                    .setSource(sourceForStatement)
                    .setExpression(tExpression)
                    .build();
            Block methodBody = runtime.newBlockBuilder().addStatement(returnStatement).build();

            miBuilder.setAccess(runtime.accessPublic())
                    .setSynthetic(true)
                    .setSource(source)
                    .setMethodBody(methodBody)
                    .setReturnType(concreteReturnType)
                    .commit();

            List<ParameterizedType> types = methodInfo.parameters().stream().map(ParameterInfo::parameterizedType).toList();
            ParameterizedType functionalType = singleAbstractMethod.inferFunctionalType(runtime, types, concreteReturnType);

            anonymousType.builder()
                    .addMethod(methodInfo)
                    .addInterfaceImplemented(functionalType)
                    .setEnclosingMethod(enclosingMethod)
                    .setSingleAbstractMethod(methodInfo)
                    .setSource(source)
                    .commit();

            List<Lambda.OutputVariant> outputVariants = methodInfo.parameters()
                    .stream().map(v -> runtime.lambdaOutputVariantEmpty()).toList();
            return runtime.newLambdaBuilder()
                    .addAnnotations(annotations)
                    .addComments(comments)
                    .setSource(source)
                    .setMethodInfo(methodInfo)
                    .setOutputVariants(outputVariants)
                    .build();
        }

        @Override
        public ExpressionBuilder setSource(Source source) {
            this.source = source;
            return this;
        }

        @Override
        public ExpressionBuilder addComment(Comment comment) {
            this.comments.add(comment);
            return this;
        }

        @Override
        public ExpressionBuilder addComments(List<Comment> comments) {
            this.comments.addAll(comments);
            return this;
        }

        @Override
        public ExpressionBuilder addAnnotation(AnnotationExpression annotation) {
            this.annotations.add(annotation);
            return this;
        }

        @Override
        public ExpressionBuilder addAnnotations(List<AnnotationExpression> annotations) {
            this.annotations.addAll(annotations);
            return this;
        }
    }
}
