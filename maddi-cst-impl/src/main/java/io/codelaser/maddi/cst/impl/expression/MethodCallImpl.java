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

package io.codelaser.maddi.cst.impl.expression;

import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.Stream;

import io.codelaser.maddi.annotation.rare.IgnoreModifications;
import io.codelaser.maddi.cst.api.analysis.PropertyValueMap;
import io.codelaser.maddi.cst.api.element.Comment;
import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.element.Source;
import io.codelaser.maddi.cst.api.element.Visitor;
import io.codelaser.maddi.cst.api.expression.*;
import io.codelaser.maddi.cst.api.info.InfoMapView;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.output.element.ThisName;
import io.codelaser.maddi.cst.api.output.element.TypeName;
import io.codelaser.maddi.cst.api.translate.TranslationMap;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.DescendMode;
import io.codelaser.maddi.cst.api.variable.This;
import io.codelaser.maddi.cst.api.variable.Variable;
import io.codelaser.maddi.cst.impl.analysis.PropertyValueMapImpl;
import io.codelaser.maddi.cst.impl.element.ElementImpl;
import io.codelaser.maddi.cst.impl.expression.util.ExpressionComparator;
import io.codelaser.maddi.cst.impl.expression.util.PrecedenceEnum;
import io.codelaser.maddi.cst.impl.output.*;
import io.codelaser.maddi.cst.impl.type.DiamondEnum;

public class MethodCallImpl extends ExpressionImpl implements MethodCall {
    private final Expression object;
    private final boolean objectIsImplicit;
    private final MethodInfo methodInfo;
    private final List<Expression> parameterExpressions;
    private final ParameterizedType concreteReturnType;
    private final List<ParameterizedType> typeArguments;// X.<T1>someMethod(...)
    private final String modificationTimes;
    // the analysis overlay is manual hidden content, exactly as on InfoImpl (road §050)
    @IgnoreModifications
    private final PropertyValueMap propertyValueMap;

    public MethodCallImpl(List<Comment> comments, Source source,
                          Expression object, boolean objectIsImplicit, MethodInfo methodInfo,
                          List<Expression> parameterExpressions, ParameterizedType concreteReturnType,
                          List<ParameterizedType> typeArguments, String modificationTimes) {
        this(comments, source, object, objectIsImplicit, methodInfo, parameterExpressions, concreteReturnType,
                typeArguments, modificationTimes, new PropertyValueMapImpl());
    }

    private MethodCallImpl(List<Comment> comments, Source source,
                           Expression object, boolean objectIsImplicit, MethodInfo methodInfo,
                           List<Expression> parameterExpressions, ParameterizedType concreteReturnType,
                           List<ParameterizedType> typeArguments,
                           String modificationTimes, PropertyValueMap propertyValueMap) {
        super(comments, source, object.complexity()
                                + parameterExpressions.stream().mapToInt(Expression::complexity).sum());
        this.object = Objects.requireNonNull(object);
        this.objectIsImplicit = objectIsImplicit;
        this.parameterExpressions = Objects.requireNonNull(parameterExpressions);
        this.concreteReturnType = Objects.requireNonNull(concreteReturnType);
        this.typeArguments = Objects.requireNonNull(typeArguments);
        this.methodInfo = Objects.requireNonNull(methodInfo);
        this.modificationTimes = Objects.requireNonNull(modificationTimes);
        assert !(object instanceof TypeExpression) || methodInfo.isStatic();
        this.propertyValueMap = propertyValueMap;
    }

    @Override
    public Expression withSource(Source source) {
        return new MethodCallImpl(comments(), source, object, objectIsImplicit, methodInfo, parameterExpressions,
                concreteReturnType, typeArguments, modificationTimes, propertyValueMap);
    }

    public static class Builder extends ElementImpl.Builder<MethodCall.Builder> implements MethodCall.Builder {
        private Expression object;
        private MethodInfo methodInfo;
        private List<Expression> parameterExpressions;
        private boolean objectIsImplicit;
        private ParameterizedType concreteReturnType;
        private List<ParameterizedType> typeArguments;
        private String modificationTimes = "";

        public Builder() {
        }

        public Builder(MethodCall mc) {
            super(mc);
            object = mc.object();
            methodInfo = mc.methodInfo();
            parameterExpressions = mc.parameterExpressions();
            objectIsImplicit = mc.objectIsImplicit();
            concreteReturnType = mc.concreteReturnType();
            modificationTimes = mc.modificationTimes();
            typeArguments = mc.typeArguments();
        }

        @Override
        public MethodCall build() {
            assert parameterExpressions != null : "Must set parameter expressions!";
            assert object != null : "Must set object, even if it is the implicit 'this', of call to "
                                    + methodInfo;
            assert concreteReturnType != null : "Must set the concrete return type of call to " + methodInfo;
            return new MethodCallImpl(comments, source, object, objectIsImplicit, methodInfo,
                    List.copyOf(parameterExpressions), concreteReturnType,
                    typeArguments == null ? List.of() : List.copyOf(typeArguments), modificationTimes);
        }

        @Override
        public Builder setObject(Expression object) {
            this.object = object;
            return this;
        }

        @Override
        public Builder setMethodInfo(MethodInfo methodInfo) {
            this.methodInfo = methodInfo;
            return this;
        }

        @Override
        public Builder setModificationTimes(String modificationTimes) {
            this.modificationTimes = modificationTimes;
            return this;
        }

        @Override
        public Builder setParameterExpressions(List<Expression> expressions) {
            this.parameterExpressions = expressions;
            return this;
        }

        @Override
        public Builder setTypeArguments(List<ParameterizedType> typeArguments) {
            this.typeArguments = typeArguments;
            return this;
        }

        @Override
        public Builder setObjectIsImplicit(boolean objectIsImplicit) {
            this.objectIsImplicit = objectIsImplicit;
            return this;
        }

        @Override
        public Builder setConcreteReturnType(ParameterizedType returnType) {
            this.concreteReturnType = returnType;
            return this;
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof MethodCallImpl that)) return false;
        return objectIsImplicit == that.objectIsImplicit
               && Objects.equals(object, that.object)
               && Objects.equals(methodInfo, that.methodInfo)
               && Objects.equals(parameterExpressions, that.parameterExpressions)
               // https://github.com/e2immu/e2immu/issues/56
               && Objects.equals(modificationTimes, that.modificationTimes);
    }

    @Override
    public int hashCode() {
        return Objects.hash(object, objectIsImplicit, methodInfo, parameterExpressions, modificationTimes);
    }

    @Override
    public MethodInfo methodInfo() {
        return methodInfo;
    }

    @Override
    public Expression object() {
        return object;
    }

    @Override
    public List<Expression> parameterExpressions() {
        return parameterExpressions;
    }

    @Override
    public String modificationTimes() {
        return modificationTimes;
    }

    @Override
    public boolean objectIsImplicit() {
        return objectIsImplicit;
    }

    @Override
    public ParameterizedType concreteReturnType() {
        return concreteReturnType;
    }

    @Override
    public MethodCall withParameterExpressions(List<Expression> parameterExpressions) {
        return new MethodCallImpl(comments(), source(), object, objectIsImplicit, methodInfo, parameterExpressions,
                concreteReturnType, typeArguments, modificationTimes, propertyValueMap);
    }

    @Override
    public MethodCall withObject(Expression object) {
        return new MethodCallImpl(comments(), source(), object, object == null, methodInfo, parameterExpressions,
                concreteReturnType, typeArguments, modificationTimes, propertyValueMap);
    }

    @Override
    public MethodCall withObject(Expression object, boolean objectIsImplicit) {
        return new MethodCallImpl(comments(), source(), object, objectIsImplicit, methodInfo, parameterExpressions,
                concreteReturnType, typeArguments, modificationTimes, propertyValueMap);
    }

    @Override
    public List<ParameterizedType> typeArguments() {
        return typeArguments;
    }

    @Override
    public ParameterizedType parameterizedType() {
        return concreteReturnType;
    }

    @Override
    public Precedence precedence() {
        return PrecedenceEnum.ACCESS;
    }

    @Override
    public int order() {
        return ExpressionComparator.ORDER_METHOD;
    }

    @Override
    public int internalCompareTo(Expression expression) {
        return 0;
    }

    @Override
    public void visit(Predicate<Element> predicate) {
        if (predicate.test(this)) {
            object.visit(predicate);
            parameterExpressions.forEach(e -> e.visit(predicate));
        }
    }

    @Override
    public void visit(Visitor visitor) {
        if (visitor.beforeExpression(this)) {
            object.visit(visitor);
            parameterExpressions.forEach(e -> e.visit(visitor));
        }
        visitor.afterExpression(this);
    }

    @Override
    public OutputBuilder print(Qualification qualification) {
        return print(qualification, null);
    }

    // will come directly here only from this method (chaining of method calls produces a guide)
    public OutputBuilder print(Qualification qualification, GuideImpl.GuideGenerator guideGenerator) {
        OutputBuilder outputBuilder = new OutputBuilderImpl();
        boolean last = false;
        boolean start = false;
        GuideImpl.GuideGenerator gg = null;

        // 'outer.super(3)', in a class whose superclass is an inner class, is a call to that class' constructor
        String simpleName = methodInfo.isConstructor() ? "super" : methodInfo.name();
        String methodName;
        if (!typeArguments.isEmpty()) {
            // TODO this is a hack; type arguments interfere with the QualifiedNameImpl implementation
            //   implement properly!
            String ta = new OutputBuilderImpl().add(typeArguments.stream()
                    .map(pt -> pt.print(qualification, false, DiamondEnum.SHOW_ALL))
                    .collect(OutputBuilderImpl.joining(SymbolEnum.COMMA, SymbolEnum.LEFT_ANGLE_BRACKET,
                            SymbolEnum.RIGHT_ANGLE_BRACKET, GuideImpl.defaultGuideGenerator()))).toString();
            methodName = ta + simpleName; // `Collections.<T>emptyList()` (#49)
        } else {
            methodName = simpleName;
        }

        // Java requires a qualifier for explicit type arguments ('X.<T>empty()', 'this.<T>two(x)': '<T> two(x)' is a
        // syntax error) and, since Java 14, for a method named 'yield' (a restricted identifier): GitHub #106
        boolean needsQualifier = !typeArguments.isEmpty() || "yield".equals(methodInfo.name());

        // TODO ideally we use static imports in implicit static cases
        if (objectIsImplicit && qualification.doNotQualifyImplicit() && !methodInfo.isStatic() && !needsQualifier) {
            outputBuilder.add(new TextImpl(methodName));
            if (guideGenerator != null) start = true;
        } else {
            VariableExpression ve;
            MethodCall methodCall;
            TypeExpression typeExpression;
            if ((methodCall = object.asInstanceOf(MethodCall.class)) != null) {
                // chaining!
                if (guideGenerator == null) {
                    gg = GuideImpl.defaultGuideGenerator();
                    last = true;
                } else {
                    gg = guideGenerator;
                }
                outputBuilder.add(((MethodCallImpl) methodCall).print(qualification, gg)); // recursive call
                outputBuilder.add(gg.mid());
                outputBuilder.add(SymbolEnum.DOT);
                outputBuilder.add(new TextImpl(methodName));
            } else if ((typeExpression = object.asInstanceOf(TypeExpression.class)) != null) {
                /*
                we may or may not need to write the type here.
                (we check methodInspection is set, because of debugOutput)
                 */
                assert methodInfo.isStatic();
                TypeInfo typeInfo = typeExpression.parameterizedType().typeInfo();
                TypeName typeName = TypeNameImpl.typeName(typeInfo, qualification.qualifierRequired(typeInfo), false);
                outputBuilder.add(new QualifiedNameImpl(methodName, typeName,
                        needsQualifier || qualification.qualifierRequired(methodInfo)
                                ? QualifiedNameImpl.Required.YES : QualifiedNameImpl.Required.NO_METHOD));
                if (guideGenerator != null) start = true;
            } else if ((ve = object.asInstanceOf(VariableExpression.class)) != null &&
                       ve.variable() instanceof This thisVar) {
                //     (we check methodInspection is set, because of debugOutput)
                assert !methodInfo.isStatic() : "Have a static method with scope 'this'? "
                                                + methodInfo.fullyQualifiedName() + "; this "
                                                + thisVar.typeInfo().fullyQualifiedName();
                TypeName typeName = TypeNameImpl.typeName(thisVar.typeInfo(),
                        qualification.qualifierRequired(thisVar.typeInfo()), false);
                // 'Outer.this.m(..)' (and 'Iface.super.m()') as the source wrote it: a bare 'm(..)' binds to the
                // innermost class with a method named m, which may be the inner class itself, with its own receiver
                // (GitHub #175). The qualification cannot tell: a This equals another of its type, and the anonymous
                // subclass of Outer has registered Outer's as its 'super'
                boolean written = thisVar.explicitlyWriteType() != null;
                ThisName thisName = new ThisNameImpl(thisVar.writeSuper(), typeName, written);
                boolean qualifierRequired = needsQualifier || written
                                            || qualification.qualifierRequired(methodInfo) && !objectIsImplicit;
                outputBuilder.add(new QualifiedNameImpl(methodName, thisName,
                        qualifierRequired || thisVar.writeSuper() ? QualifiedNameImpl.Required.YES : QualifiedNameImpl.Required.NO_METHOD));
                if (guideGenerator != null) start = true;
            } else {
                // next level is NOT a gg; if gg != null we're at the start of the chain
                outputBuilder.add(outputInParenthesis(qualification, precedence(), object));
                if (guideGenerator != null) outputBuilder.add(guideGenerator.start());
                outputBuilder.add(SymbolEnum.DOT);
                outputBuilder.add(new TextImpl(methodName));
            }
        }

        if (parameterExpressions.isEmpty()) {
            outputBuilder.add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
        } else {
            outputBuilder
                    .add(SymbolEnum.LEFT_PARENTHESIS)
                    .add(parameterExpressions.stream()
                            .map(expression -> expression.print(qualification))
                            .collect(OutputBuilderImpl.joining(SymbolEnum.COMMA)))
                    .add(SymbolEnum.RIGHT_PARENTHESIS);
        }
        if (start) {
            outputBuilder.add(guideGenerator.start());
        }
        if (last) {
            outputBuilder.add(gg.end());
        }
        return outputBuilder;
    }

    @Override
    public Stream<Variable> variables(DescendMode descendMode) {
        return Stream.concat(object.variables(descendMode),
                parameterExpressions.stream().flatMap(e -> e.variables(descendMode)));
    }

    @Override
    public Stream<Element.TypeReference> typesReferenced(Predicate<Element> predicate) {
        if (reject(predicate)) return Stream.of();
        return Stream.concat(typeArguments.stream().flatMap(pt ->
                        pt.typesReferenced(TypeReferenceNature.EXPLICIT, source().detailedSources())),
                Stream.concat(object.typesReferenced(predicate),
                        parameterExpressions.stream().flatMap(expression -> expression.typesReferenced(predicate))));
    }

    @Override
    public Expression translate(TranslationMap translationMap) {
        Expression asExpression = translationMap.translateExpression(this);
        if (asExpression != this) return asExpression;

        MethodInfo translatedMethod = translationMap.translateMethodInfo(methodInfo);
        Expression translatedObject = object.translate(translationMap);
        ParameterizedType translatedReturnType = translationMap.translateType(concreteReturnType);
        // The two list fields are only read here (stream, size, get), never handed on: the lists this call holds
        // stay its own, so the modification analysis can see that, after its parts are committed, translate
        // modifies nothing (CodeLaser/maddi-mod#133). Hence fresh lists and 'changed' flags instead of
        // translationMap.toList(field), which hands back the field itself when nothing changed.
        List<Expression> translatedParameters = parameterExpressions.stream()
                // a translation that turns an argument into an empty expression removes it; an argument
                // that was already empty (a front end's placeholder for code it did not convert) stays, or
                // any translation of the call -- even one renumbering statement indices -- deletes it
                .map(e -> {
                    Expression t = e.translate(translationMap);
                    return t.isEmpty() && !e.isEmpty() ? null : t;
                })
                .filter(Objects::nonNull)
                .toList();
        boolean parametersChanged = translatedParameters.size() != parameterExpressions.size();
        for (int i = 0; !parametersChanged && i < translatedParameters.size(); i++) {
            parametersChanged = translatedParameters.get(i) != parameterExpressions.get(i);
        }
        List<ParameterizedType> trTypeArgs = typeArguments.stream().map(translationMap::translateType).toList();
        boolean typeArgumentsChanged = false;
        for (int i = 0; !typeArgumentsChanged && i < trTypeArgs.size(); i++) {
            typeArgumentsChanged = trTypeArgs.get(i) != typeArguments.get(i);
        }
        String newModificationTimes = Objects.requireNonNullElse(
                translationMap.modificationTimes(this, translatedObject, translatedParameters),
                modificationTimes);
        if (translatedMethod == methodInfo
            && translatedObject == object
            && translatedReturnType == concreteReturnType
            && !parametersChanged
            && newModificationTimes.equals(modificationTimes)
            && !typeArgumentsChanged
            && (propertyValueMap.isEmpty() || !translationMap.isClearAnalysis())) {
            return this;
        }
        MethodCall translatedMc = new MethodCallImpl(comments(), source(), translatedObject, objectIsImplicit,
                translatedMethod, translatedParameters, translatedReturnType, trTypeArgs, newModificationTimes,
                translationMap.isClearAnalysis() ? new PropertyValueMapImpl() : propertyValueMap);
        Expression result;
        if (translationMap.translateAgain() && !this.equals(translatedMc)) {
            result = translatedMc.translate(translationMap);
        } else {
            result = translatedMc;
        }
        return translationMap.postTranslationHandler(this, result);
    }

    @Override
    public PropertyValueMap analysis() {
        return propertyValueMap;
    }

    @Override
    public Expression rewire(InfoMapView infoMap) {
        List<Expression> rewiredParams = parameterExpressions.stream().map(e -> e.rewire(infoMap)).toList();
        return new MethodCallImpl(rewireComments(infoMap), rewireSource(infoMap), object.rewire(infoMap), objectIsImplicit,
                infoMap.methodInfo(methodInfo), rewiredParams, concreteReturnType.rewire(infoMap),
                typeArguments.stream().map(pt -> pt.rewire(infoMap)).toList(),
                modificationTimes,
                propertyValueMap.rewire(infoMap));
    }
}
