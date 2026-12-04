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

package io.codelaser.maddi.cst.impl.variable;

import static io.codelaser.maddi.cst.api.element.Element.TypeReferenceNature.IMPLICIT;

import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.Stream;

import io.codelaser.maddi.annotation.NotNull;
import io.codelaser.maddi.annotation.Nullable;
import io.codelaser.maddi.cst.api.element.DetailedSources;
import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.element.Visitor;
import io.codelaser.maddi.cst.api.expression.Cast;
import io.codelaser.maddi.cst.api.expression.ConstructorCall;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.api.expression.TypeExpression;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.InfoMapView;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.output.element.TypeName;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.DescendMode;
import io.codelaser.maddi.cst.api.variable.FieldReference;
import io.codelaser.maddi.cst.api.variable.This;
import io.codelaser.maddi.cst.api.variable.Variable;
import io.codelaser.maddi.cst.impl.element.ElementImpl;
import io.codelaser.maddi.cst.impl.element.SourceImpl;
import io.codelaser.maddi.cst.impl.expression.TypeExpressionImpl;
import io.codelaser.maddi.cst.impl.expression.VariableExpressionImpl;
import io.codelaser.maddi.cst.impl.expression.util.PrecedenceEnum;
import io.codelaser.maddi.cst.impl.output.*;
import io.codelaser.maddi.cst.impl.type.DiamondEnum;

public class FieldReferenceImpl extends VariableImpl implements FieldReference {
    @NotNull
    private final FieldInfo fieldInfo;

    @NotNull
    private final Expression scope;

    @Nullable
    private final Variable scopeVariable;

    private final boolean isDefaultScope;

    @NotNull
    private final String fullyQualifiedName;
    // the chain holds an identity (VariableImpl#hasIdentity); the scope part of the name, when the scope is not a variable
    private final boolean hasIdentity;
    private final String nonVariableScope;

    public FieldReferenceImpl(FieldInfo fieldInfo) {
        this(fieldInfo, null, null, fieldInfo.type());
    }

    public FieldReferenceImpl(FieldInfo fieldInfo,
                              Expression scope,
                              Variable overrideScopeVariable,
                              ParameterizedType parameterizedType) {
        super(parameterizedType);
        this.fieldInfo = Objects.requireNonNull(fieldInfo);
        this.isDefaultScope = scope == null;
        // NOTE: for the sake of translations: if the scope is given, we take it, even if the result may not compile
        if (fieldInfo.isStatic()) {
            this.scope = scope == null
                    ? new TypeExpressionImpl(List.of(), SourceImpl.NO_SOURCE,
                    fieldInfo.owner().asSimpleParameterizedType(), DiamondEnum.NO)
                    : scope;
            this.scopeVariable = null;
        } else if (scope == null) {
            scopeVariable = new ThisImpl(fieldInfo.owner().asParameterizedType());
            this.scope = new VariableExpressionImpl(List.of(), SourceImpl.NO_SOURCE, scopeVariable, null);
        } else {
            this.scope = scope;
            if (scope instanceof VariableExpression ve) {
                scopeVariable = ve.variable();
            } else {
                // the scope is not a variable, we must introduce a new scope variable
                scopeVariable = overrideScopeVariable;
            }
        }
        // shared: see VariableNames (CodeLaser/maddi-mod#16, #172)
        this.fullyQualifiedName = VariableNames.intern(computeFqn(scope));
        boolean plain = isStatic() || scopeIsThis();
        this.nonVariableScope = plain || scopeVariable != null ? null
                : fullyQualifiedName.substring(fieldFqn().length() + 1);
        this.hasIdentity = fieldInfo.identity() != null
                           || !plain && scopeVariable instanceof VariableImpl vi && vi.hasIdentity();
        assert !(scopeIsRecursivelyThis() && fieldInfo.isStatic());
        // know that: assert this.scope != null;
        // assert this.scope.source() != null;
    }

    // used by translation of field references, see TranslationMapImpl
    public static boolean defaultScope(FieldInfo newField, Expression tScope) {
        if (newField.isStatic()) {
            return tScope instanceof TypeExpression te && newField.owner().equals(te.parameterizedType().typeInfo());
        }
        return tScope instanceof VariableExpression ve && ve.variable() instanceof This thisVar
               && newField.owner().equals(thisVar.typeInfo()) && thisVar.explicitlyWriteType() == null;
    }

    @Override
    public String fullyQualifiedName() {
        return fullyQualifiedName;
    }

    @Override
    boolean hasIdentity() {
        return hasIdentity;
    }

    // as the name is made (computeFqn): the field, and the scope unless static or 'this'
    @Override
    boolean identityEquals(VariableImpl other) {
        if (!(other instanceof FieldReferenceImpl o) || !fieldInfo.equals(o.fieldInfo)) return false;
        boolean plain = isStatic() || scopeIsThis();
        if (plain != (o.isStatic() || o.scopeIsThis())) return false;
        if (plain) return true;
        return scopeVariable != null ? scopeVariable.equals(o.scopeVariable)
                : o.scopeVariable == null && nonVariableScope.equals(o.nonVariableScope);
    }

    @Override
    int identityHash() {
        boolean plain = isStatic() || scopeIsThis();
        int scopeHash = plain ? 0 : scopeVariable != null ? scopeVariable.hashCode() : nonVariableScope.hashCode();
        return 31 * fieldInfo.hashCode() + scopeHash;
    }

    @Override
    public String simpleName() {
        return fieldInfo.name();
    }

    @Override
    public boolean isStatic() {
        return fieldInfo.isStatic();
    }

    // the field's part of the name: by the name its identity gives, when it gives one (FieldInfo#variableName)
    private String fieldFqn() {
        String name = fieldInfo.variableName();
        String ownerName = fieldInfo.identity() instanceof FieldInfo.NamedIdentity named ? named.ownerName() : null;
        if (ownerName != null) return ownerName + "." + name;
        return name.equals(fieldInfo.name()) ? fieldInfo.fullyQualifiedName()
                : fieldInfo.owner().fullyQualifiedName() + "." + name;
    }

    private String computeFqn(Expression scope) {
        if (isStatic() || scopeIsThis()) {
            return fieldFqn();
        }
        String scopeFqn;
        if (scopeVariable != null) {
            scopeFqn = scopeVariable.fullyQualifiedName();
        } else {
            scopeFqn = "scope" + position(scope) + content(scope) + owner(scope);
        }
        return fieldFqn() + "#" + scopeFqn;
    }

    private static String position(Expression scope) {
        return scope.source() != null ? scope.source().compact2() : "" + Math.abs(scope.hashCode());
    }

    /**
     * What the scope IS, after where it is: its shape, the methods it calls, the constructors it invokes and the types it
     * casts to, without its variables. ⛔ The position alone names no file and no method, and {@code equals} compares
     * fully qualified names only, so two field references whose non-variable scopes started at the same line:col in two
     * different methods were ONE variable. A dedup run's two synthetic loop-body methods each read
     * {@code ((List<…>) ld).variables} at the same position, one cast to {@code List<Expression>}, the other to
     * {@code List<?>}, and an equals-keyed map handed one method the other's field reference, its foreign cast
     * included, depending on the order of analysis (hibernate, cold against hot).
     * <p>⛔ NOT THE VARIABLES. The analysis rewrites a scope's variables and keeps its position, and the rewritten field
     * reference must remain the same variable: 'parent.self().data' is rebuilt as '$__sv_$__rv0.self().data', and with
     * the variables in the name the modification no longer reached 'parent' (TestModificationThroughCallResult).
     */
    private static String content(Expression scope) {
        StringBuilder sb = new StringBuilder();
        scope.visit((Element e) -> {
            String part = switch (e) {
                case MethodCall mc -> mc.methodInfo().fullyQualifiedName();
                case ConstructorCall cc -> cc.constructor() == null ? null : cc.constructor().fullyQualifiedName();
                case Cast c -> "(" + c.parameterizedType().detailedString() + ")";
                default -> null;
            };
            if (part != null) sb.append(sb.isEmpty() ? "<" : ";").append(part);
            return true;
        });
        return sb.isEmpty() ? "" : sb.append('>').toString();
    }

    /**
     * For a scope WITHOUT a source position only: the methods whose parameters it reads. ⛔ Synthetic code (a dedup run's
     * extracted loop bodies, every generated method) is all at 0-0:0-0, so two loop bodies over the same element type,
     * `((List<X>) c.variables[0])` in one and `((List<X>) ld0.variables[0])` in another, had one name, and one method
     * was handed the other's parameter (hibernate, visitOverLoopBody0 / visitSelfRenderingExpressionLoopBody0).
     * Real source keeps its name: there the position separates the methods, and the variables stay out (see content).
     */
    private static String owner(Expression scope) {
        if (scope.source() != null && !SourceImpl.NO_SOURCE.compact2().equals(scope.source().compact2())) return "";
        java.util.TreeSet<String> methods = new java.util.TreeSet<>();
        scope.visit((Element e) -> {
            if (e instanceof VariableExpression ve && ve.variable() instanceof ParameterInfo pi && pi.methodInfo() != null) {
                methods.add(pi.methodInfo().fullyQualifiedName());
            }
            return true;
        });
        return methods.isEmpty() ? "" : "@" + String.join(";", methods);
    }

    @Override
    public int complexity() {
        if (isStatic()) return 2;
        return 1 + scope.complexity();
    }

    @Override
    public void visit(Predicate<Element> predicate) {
        if (scope != null) scope.visit(predicate);
    }

    @Override
    public void visit(Visitor visitor) {
        if (visitor.beforeVariable(this)) {
            if (scope != null) {
                scope.visit(visitor);
            }
        }
        visitor.afterVariable(this);
    }

    @Override
    public OutputBuilder print(Qualification qualification) {
        QualifiedNameImpl.Required required = !isDefaultScope
                                              || !qualification.doNotQualifyImplicit()
                                              || qualification.qualifierRequired(this)
                ? QualifiedNameImpl.Required.YES : QualifiedNameImpl.Required.NO_FIELD;

        if (scope instanceof VariableExpression ve && ve.variable() instanceof This thisVar) {
            TypeName typeName = TypeNameImpl.typeName(thisVar.typeInfo(),
                    qualification.qualifierRequired(thisVar.typeInfo()), false);
            ThisNameImpl thisName = new ThisNameImpl(thisVar.writeSuper(),
                    typeName,
                    thisVar.explicitlyWriteType() != null && qualification.qualifierRequired(thisVar));
            return new OutputBuilderImpl().add(new QualifiedNameImpl(fieldInfo.variableName(), thisName, required));
        }
        if (qualification.isSimpleOnly()) {
            return new OutputBuilderImpl().add(new QualifiedNameImpl(fieldInfo.variableName(), null, QualifiedNameImpl.Required.NEVER));
        }
        if (isStatic()) {
            TypeInfo scopeType = isDefaultScope ? fieldInfo.typeInfo() : scope.parameterizedType().typeInfo();
            TypeName typeName = TypeNameImpl.typeName(scopeType, qualification.qualifierRequired(scopeType),
                    false);
            return new OutputBuilderImpl().add(new QualifiedNameImpl(fieldInfo.variableName(), typeName, required));
        }
        // real variable
        OutputBuilder outputInParenthesis;
        OutputBuilder printedScope = scope.print(qualification);
        if (PrecedenceEnum.ACCESS.greaterThan(scope.precedence())) {
            outputInParenthesis = new OutputBuilderImpl()
                    .add(SymbolEnum.LEFT_PARENTHESIS)
                    .add(printedScope)
                    .add(SymbolEnum.RIGHT_PARENTHESIS);
        } else {
            outputInParenthesis = printedScope;
        }
        return new OutputBuilderImpl().add(outputInParenthesis).add(SymbolEnum.DOT)
                .add(new QualifiedNameImpl(fieldInfo.variableName(), null, QualifiedNameImpl.Required.NEVER));
    }

    @Override
    public Stream<Variable> variables(DescendMode descendMode) {
        if (descendMode.isYes()) {
            Stream<Variable> fromScope = scopeVariable != null
                    ? scopeVariable.variables(descendMode) : scope.variables(descendMode);
            return Stream.concat(Stream.of(this), fromScope);
        }
        return Stream.of(this);
    }

    @Override
    public Stream<TypeReference> typesReferenced(Predicate<Element> test, DetailedSources detailedSources) {
        Stream<TypeReference> fieldTypeStream = parameterizedType().typesReferenced(IMPLICIT, detailedSources);
        if (scope != null) {
            ElementImpl.TypeReference typeReference = new ElementImpl.TypeReference(fieldInfo.owner(), IMPLICIT, null);
            Stream<TypeReference> implicitOwner = Stream.of(typeReference);
            // in the scope references, an explicit static scope type/field owner can show up
            Stream<TypeReference> scopeReferences = scope.typesReferenced(test);
            return Stream.concat(implicitOwner, Stream.concat(scopeReferences, fieldTypeStream));
        }
        return fieldTypeStream;
    }

    @Override
    public FieldInfo fieldInfo() {
        return fieldInfo;
    }

    @Override
    public Expression scope() {
        return scope;
    }

    @Override
    public Variable scopeVariable() {
        return scopeVariable;
    }

    @Override
    public boolean scopeIsRecursivelyThis() {
        if (scopeIsThis()) return true;
        if (scopeVariable instanceof FieldReference fr) return fr.scopeIsRecursivelyThis();
        return false;
    }

    @Override
    public boolean scopeIsRecursively(Variable variable) {
        if (variable.equals(scopeVariable)) return true;
        if (scope instanceof VariableExpression ve) {
            return ve.variable().scopeIsRecursively(variable);
        }
        return false;
    }

    @Override
    public boolean isDefaultScope() {
        return isDefaultScope;
    }

    @Override
    public boolean scopeIsThis() {
        return scopeVariable instanceof This;
    }

    @Override
    public Stream<Variable> variableStreamDescendIntoScope() {
        return Stream.concat(Stream.of(this),
                scopeVariable == null ? Stream.of() : scopeVariable.variableStreamDescendIntoScope());
    }

    @Override
    public Variable rewire(InfoMapView infoMap) {
        // once per instance and rewire: DetailedSources and a method's body find the same copy (InfoMapView#rewired)
        return infoMap.rewired(this, () -> rewireUncached(infoMap));
    }

    private Variable rewireUncached(InfoMapView infoMap) {
        // ⚠ a default scope (a plain 'v', not 'this.v') stays default: the constructor materialises it, and handing it
        // that materialised 'this' back made every rewired copy an explicit 'this.v', with another fully qualified
        // name. Nothing printed differently, but the copy was not the type that had been parsed, and its analysis
        // encoded differently from a fresh parse's (docs/design/incremental-and-overlay.md, TestPartialReparse)
        if (isDefaultScope) {
            return new FieldReferenceImpl(infoMap.fieldInfo(fieldInfo), null, null,
                    parameterizedType().rewire(infoMap));
        }
        return new FieldReferenceImpl(infoMap.fieldInfo(fieldInfo), scope.rewire(infoMap),
                scopeVariable == null ? null : scopeVariable.rewire(infoMap),
                parameterizedType().rewire(infoMap));
    }

    @Override
    public boolean isIgnoreModifications() {
        return fieldInfo.isIgnoreModifications();
    }
}
