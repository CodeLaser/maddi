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

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.element.ImportStatement;
import io.codelaser.maddi.cst.api.element.JavaDoc;
import io.codelaser.maddi.cst.api.expression.ConstructorCall;
import io.codelaser.maddi.cst.api.expression.EnclosedExpression;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.InlineConditional;
import io.codelaser.maddi.cst.api.expression.Lambda;
import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.api.expression.MethodReference;
import io.codelaser.maddi.cst.api.expression.SwitchExpression;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.Info;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.info.TypeParameter;
import io.codelaser.maddi.cst.api.statement.ExplicitConstructorInvocation;
import io.codelaser.maddi.cst.api.statement.ForEachStatement;
import io.codelaser.maddi.cst.api.statement.LocalTypeDeclaration;
import io.codelaser.maddi.cst.api.statement.SwitchStatementNewStyle;
import io.codelaser.maddi.cst.api.statement.SwitchStatementOldStyle;
import io.codelaser.maddi.cst.api.statement.TryStatement;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.FieldReference;

/**
 * The primary types whose declarations ({@link DeclarationSignature}) the code of a primary type relies on: when one
 * of them changes, javac may resolve a name in this type differently, and a copy of it that keeps its old resolution
 * (a rewire) is wrong. The re-parse asks this of every type it is about to rewire, so that a declaration change
 * elsewhere forces a re-parse only of the types it can reach.
 * <p>
 * A type's resolution can depend on another type without naming it, so the names written in the source
 * ({@link Element#typesReferenced}) are not enough. Collected, over the type, its nested, anonymous and local types:
 * <ul>
 *     <li>every type written in the source, and the imports;</li>
 *     <li>the type of every expression: in {@code x.b().c()} the call {@code c()} resolves in the type {@code b()}
 *     returns, which the source never names;</li>
 *     <li>the owner of every method, constructor and field used;</li>
 *     <li>the type arguments and type-parameter bounds of these types, recursively;</li>
 *     <li>for a call with a lambda or a method reference as an argument, the parameter types of the other methods of
 *     that name: whether the lambda can be one of those decides which method is called;</li>
 * </ul>
 * closed over the supertypes of every collected type (an inherited member resolves through its subtype; an
 * assignability that changed moves an overload resolution), and projected onto primary types.
 * <p>
 * Over-approximating costs a re-parse; missing a type keeps a stale resolution, silently. When in doubt, add.
 */
public final class DeclarationDependencies {

    private DeclarationDependencies() {
    }

    /**
     * @return the fully qualified names of the primary types the code of {@code primaryType} depends on, its own
     * included
     */
    public static Set<String> of(TypeInfo primaryType) {
        Collector collector = new Collector();
        collector.importsOf(primaryType);
        collector.type(primaryType);
        return collector.closeOverSupertypes();
    }

    /**
     * What {@link #of} finds in the code of one primary type itself, before the supertypes are added: the types, and the
     * names of the imports. It reads only this primary type, so it can be computed for many at the same time.
     *
     * @param declared the primary type itself, and its nested, anonymous and local types
     * @param uses     the names of the methods and fields that the code uses, static imports, annotations and javadoc
     *                 links included. A javadoc link counts too when nothing has the name it gives. A statement or an
     *                 expression can use a member without naming it: {@code close} for a try, {@code iterator},
     *                 {@code hasNext} and {@code next} for a for-each, and {@link #LAMBDA}, {@link #SWITCH},
     *                 {@link #construction}, {@link #implementation} and {@link #typeName}
     */
    public record Direct(Set<TypeInfo> types, Set<String> importedNames, Set<TypeInfo> declared, Set<String> uses) {
    }

    // these have a space: no Java name is equal to one of them
    /**
     * Any lambda or method reference. Which method it is an argument of can depend on every interface that a lambda can
     * implement, also on one it does not implement.
     */
    public static final String LAMBDA = "a lambda";
    /** A switch, which may have to list all the constants of an enum. */
    public static final String SWITCH = "a switch";

    /**
     * An annotation with a value in a type, {@code List<@Size(max = Tool.LIMIT) String>}: it holds the value of the
     * constant, and no longer says which constant that was.
     */
    public static final String TYPE_ANNOTATION = "an annotation of a type";

    /** A lambda or a method reference that implements this interface, or a sub-interface of it. */
    public static String implementation(TypeInfo functionalInterface) {
        return "a lambda of " + functionalInterface.fullyQualifiedName();
    }

    /** A constructor call, or a reference to a constructor. */
    public static String construction(TypeInfo typeInfo) {
        return "new " + typeInfo.fullyQualifiedName();
    }

    /** A class name in a file that imports static members with a star: a field with that name takes its place. */
    public static String typeName(String simpleName) {
        return "class " + simpleName;
    }

    public static Direct direct(TypeInfo primaryType) {
        Collector collector = new Collector();
        collector.importsOf(primaryType);
        collector.type(primaryType);
        if (collector.staticStarImport) {
            collector.types.forEach(t -> collector.uses.add(typeName(t.simpleName())));
        }
        return new Direct(collector.types, collector.names, collector.walked, collector.uses);
    }

    /**
     * Whether {@link #of} a primary type has one of the given names. The supertypes of a type are followed once for all
     * the primary types that are asked about, instead of once for each. Not thread-safe.
     */
    public static final class DependsOnAny {
        private final Set<String> names;
        // by identity: a type of an earlier parse equals the present one, and can have other supertypes
        private final Map<TypeInfo, Boolean> reaches = new IdentityHashMap<>();

        public DependsOnAny(Set<String> names) {
            this.names = names;
        }

        public boolean test(Direct direct) {
            return names.stream().anyMatch(direct.importedNames::contains)
                   || direct.types.stream().anyMatch(this::reaches);
        }

        /** Whether a type declared in the primary type is a subtype of one with a given name, or of a type nested in it. */
        public boolean declaresSubtype(Direct direct) {
            return direct.declared.stream().anyMatch(this::reaches);
        }

        private boolean reaches(TypeInfo start) {
            Boolean known = reaches.get(start);
            if (known != null) return known;
            Set<TypeInfo> seen = Collections.newSetFromMap(new IdentityHashMap<>());
            Deque<TypeInfo> todo = new ArrayDeque<>();
            todo.add(start);
            while (!todo.isEmpty()) {
                TypeInfo typeInfo = todo.remove();
                if (!seen.add(typeInfo)) continue;
                Boolean knownHere = reaches.get(typeInfo);
                if (Boolean.FALSE.equals(knownHere)) continue;
                if (knownHere != null || names.contains(typeInfo.primaryType().fullyQualifiedName())) {
                    reaches.put(start, true);
                    return true;
                }
                addTo(todo, typeInfo.parentClass());
                typeInfo.interfacesImplemented().forEach(pt -> addTo(todo, pt));
                if (typeInfo.compilationUnitOrEnclosingType().isRight()) {
                    todo.add(typeInfo.compilationUnitOrEnclosingType().getRight());
                }
            }
            // everything that was followed has only supertypes that were followed too
            seen.forEach(t -> reaches.put(t, false));
            return false;
        }

        private static void addTo(Deque<TypeInfo> todo, ParameterizedType pt) {
            if (pt != null && pt.typeInfo() != null) todo.add(pt.typeInfo());
        }
    }

    private static final class Collector {
        private final Set<TypeInfo> types = new HashSet<>();
        private final Set<TypeInfo> walked = new HashSet<>();
        private final Set<TypeParameter> typeParameters = new HashSet<>();
        private final Set<String> names = new HashSet<>();
        private final Set<String> uses = new HashSet<>();
        private boolean staticStarImport;

        void importsOf(TypeInfo primaryType) {
            if (primaryType.compilationUnit() == null) return;
            for (ImportStatement is : primaryType.compilationUnit().importStatements()) {
                String s = is.importString();
                if (s == null) continue;
                if (is.isStatic()) {
                    uses.add(s.substring(s.lastIndexOf('.') + 1));
                    staticStarImport |= is.isStar();
                }
                if (s.endsWith(".*")) s = s.substring(0, s.length() - 2);
                // 'a.C', 'a.C.Inner', 'a.C.member' (static), 'a' (on demand): each prefix may name a type
                names.add(s);
                for (int dot = s.lastIndexOf('.'); dot > 0; dot = s.lastIndexOf('.', dot - 1)) {
                    names.add(s.substring(0, dot));
                }
            }
        }

        void type(TypeInfo typeInfo) {
            if (typeInfo == null || !walked.add(typeInfo)) return;
            add(typeInfo);
            annotationsAndJavaDoc(typeInfo);
            typeInfo.typesReferenced(_ -> true).forEach(tr -> add(tr.typeInfo()));
            if (typeInfo.parentClass() != null) add(typeInfo.parentClass());
            typeInfo.interfacesImplemented().forEach(this::add);
            typeInfo.permittedWhenSealed().forEach(this::add);
            typeInfo.typeParameters().forEach(tp -> tp.typeBounds().forEach(this::add));
            typeInfo.subTypes().forEach(this::type);
            typeInfo.constructorAndMethodStream().forEach(this::method);
            for (FieldInfo fi : typeInfo.fields()) {
                add(fi.type());
                annotationsAndJavaDoc(fi);
                if (fi.initializer() != null && !fi.initializer().isEmpty()) fi.initializer().visit(this::element);
            }
        }

        private void annotationsAndJavaDoc(Info info) {
            info.annotations().forEach(ae -> ae.visit(this::element));
            JavaDoc javaDoc = info.javaDoc();
            if (javaDoc == null) return;
            for (JavaDoc.Tag tag : javaDoc.tags()) {
                // 'Type#member(Parameter)'; by what is written, a link that resolves to nothing now may do so later
                String content = tag.content();
                int hash = content == null ? -1 : content.indexOf('#');
                if (hash < 0) continue;
                int end = hash + 1;
                while (end < content.length() && Character.isJavaIdentifierPart(content.charAt(end))) ++end;
                uses.add(content.substring(hash + 1, end));
            }
        }

        private void method(MethodInfo mi) {
            annotationsAndJavaDoc(mi);
            mi.parameters().forEach(pi -> pi.annotations().forEach(ae -> ae.visit(this::element)));
            if (mi.hasReturnValue()) add(mi.returnType());
            mi.parameters().forEach(pi -> add(pi.parameterizedType()));
            mi.exceptionTypes().forEach(this::add);
            mi.typeParameters().forEach(tp -> tp.typeBounds().forEach(this::add));
            mi.overrides().forEach(o -> add(o.typeInfo()));
            if (mi.methodBody() != null) mi.methodBody().visit(this::element);
        }

        private boolean element(Element e) {
            if (e instanceof Expression expression) add(expression.parameterizedType());
            // those of a statement, such as a local variable's
            if (!(e instanceof Info)) e.annotations().forEach(ae -> ae.visit(this::element));
            switch (e) {
                case MethodCall mc -> {
                    add(mc.methodInfo().typeInfo());
                    uses.add(mc.methodInfo().name());
                    mc.typeArguments().forEach(this::add);
                    if (mc.parameterExpressions().stream().anyMatch(Collector::isLambda)) {
                        overloads(mc.methodInfo().typeInfo(), mc.methodInfo().name());
                        // it can have overloads that the type of the method does not know
                        if (mc.object() != null) {
                            overloads(mc.object().parameterizedType().bestTypeInfo(), mc.methodInfo().name());
                        }
                    }
                }
                case MethodReference mr -> {
                    add(mr.methodInfo().typeInfo());
                    uses.add(mr.methodInfo().isConstructor() ? construction(mr.methodInfo().typeInfo())
                            : mr.methodInfo().name());
                    lambda(mr.parameterizedType().typeInfo());
                }
                case VariableExpression ve when ve.variable() instanceof FieldReference fr -> {
                    add(fr.fieldInfo().owner());
                    uses.add(fr.fieldInfo().name());
                }
                case Lambda lambda -> lambda(lambda.abstractFunctionalTypeInfo());
                case SwitchExpression _ -> uses.add(SWITCH);
                case SwitchStatementOldStyle _ -> uses.add(SWITCH);
                case SwitchStatementNewStyle _ -> uses.add(SWITCH);
                case TryStatement ts when !ts.resources().isEmpty() -> uses.add("close");
                case ForEachStatement _ -> uses.addAll(List.of("iterator", "hasNext", "next"));
                case ConstructorCall cc -> {
                    if (cc.constructor() != null) uses.add(construction(cc.constructor().typeInfo()));
                    if (cc.callsConstructorOfCreatedType()) add(cc.constructor().typeInfo());
                    cc.typeArguments().forEach(this::add);
                    if (cc.constructor() != null) constructors(cc.constructor().typeInfo(), cc.parameterExpressions());
                    if (cc.anonymousClass() != null) {
                        // the visit does not descend into an anonymous body; its arguments are not part of it
                        type(cc.anonymousClass());
                        if (cc.object() != null) cc.object().visit(this::element);
                        cc.parameterExpressions().forEach(p -> p.visit(this::element));
                        return false;
                    }
                }
                case ExplicitConstructorInvocation eci when eci.methodInfo() != null ->
                        constructors(eci.methodInfo().typeInfo(), eci.parameterExpressions());
                case LocalTypeDeclaration ltd -> {
                    type(ltd.typeInfo());
                    return false;
                }
                default -> {
                }
            }
            // a statement's own types (a local variable, a catch clause, a pattern): typesReferenced has them
            return true;
        }

        /* an argument whose type depends on the method that is called; a cast gives it one */
        private static boolean isLambda(Expression argument) {
            return switch (argument) {
                case Lambda _, MethodReference _ -> true;
                case EnclosedExpression ee -> isLambda(ee.inner());
                case InlineConditional ic -> isLambda(ic.ifTrue()) || isLambda(ic.ifFalse());
                case null, default -> false;
            };
        }

        private void overloads(TypeInfo typeInfo, String name) {
            if (typeInfo == null) return;
            Set<TypeInfo> owners = new HashSet<>();
            supertypes(typeInfo, owners);
            for (TypeInfo owner : owners) {
                if (isSource(owner)) owner.methodStream().filter(m -> name.equals(m.name())).forEach(this::parameters);
            }
        }

        private void constructors(TypeInfo typeInfo, List<Expression> arguments) {
            if (isSource(typeInfo) && arguments.stream().anyMatch(Collector::isLambda)) {
                typeInfo.constructors().forEach(this::parameters);
            }
        }

        private void parameters(MethodInfo method) {
            method.parameters().forEach(pi -> add(pi.parameterizedType()));
        }

        // a library's methods do not have parameters of a source type; and its types may not be loaded yet
        private static boolean isSource(TypeInfo typeInfo) {
            return typeInfo.compilationUnit() != null && !typeInfo.compilationUnit().externalLibrary();
        }

        private void lambda(TypeInfo functionalInterface) {
            uses.add(LAMBDA);
            Set<TypeInfo> interfaces = new HashSet<>();
            supertypes(functionalInterface, interfaces);
            interfaces.forEach(i -> uses.add(implementation(i)));
        }

        private void add(ParameterizedType pt) {
            if (pt == null) return;
            add(pt.typeInfo());
            if (pt.annotations().stream().anyMatch(ae -> !ae.keyValuePairs().isEmpty())) uses.add(TYPE_ANNOTATION);
            pt.parameters().forEach(this::add);
            TypeParameter tp = pt.typeParameter();
            if (tp != null && typeParameters.add(tp)) tp.typeBounds().forEach(this::add);
        }

        private void add(TypeInfo typeInfo) {
            if (typeInfo != null) types.add(typeInfo);
        }

        Set<String> closeOverSupertypes() {
            Set<TypeInfo> done = new HashSet<>();
            for (TypeInfo t : Set.copyOf(types)) supertypes(t, done);
            for (TypeInfo t : done) {
                // a nested type's declarations are part of its primary type's signature
                names.add(t.primaryType().fullyQualifiedName());
            }
            return names;
        }

        private static void supertypes(TypeInfo typeInfo, Set<TypeInfo> done) {
            if (typeInfo == null || !done.add(typeInfo)) return;
            if (typeInfo.parentClass() != null) supertypes(typeInfo.parentClass().typeInfo(), done);
            typeInfo.interfacesImplemented().forEach(pt -> supertypes(pt.typeInfo(), done));
            // an inner type resolves names in its enclosing types too
            if (typeInfo.compilationUnitOrEnclosingType().isRight()) {
                supertypes(typeInfo.compilationUnitOrEnclosingType().getRight(), done);
            }
        }
    }
}
