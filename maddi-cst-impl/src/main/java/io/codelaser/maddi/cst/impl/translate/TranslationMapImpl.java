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

package io.codelaser.maddi.cst.impl.translate;

import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.info.TypeParameter;
import io.codelaser.maddi.cst.api.statement.Statement;
import io.codelaser.maddi.cst.api.translate.TranslationMap;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.*;
import io.codelaser.maddi.cst.impl.type.ParameterizedTypeImpl;
import io.codelaser.maddi.cst.impl.variable.DependentVariableImpl;
import io.codelaser.maddi.cst.impl.variable.FieldReferenceImpl;
import io.codelaser.maddi.cst.impl.variable.ThisImpl;

public class TranslationMapImpl implements TranslationMap {

    private final Map<? extends Variable, ? extends Variable> variables;
    private final Map<TypeInfo, TypeInfo> typeInfoMap;
    private final Map<MethodInfo, MethodInfo> methodInfoMap;
    private final Map<MethodInfo, List<MethodInfo>> methodDeclarations;
    private final Map<? extends Expression, ? extends Expression> expressions;
    private final Map<? extends Statement, List<Statement>> statements;
    private final Map<ParameterizedType, ParameterizedType> types;
    private final Map<LocalVariable, LocalVariable> localVariables;
    private final Map<? extends Variable, ? extends Expression> variableExpressions;
    private final Map<FieldInfo, FieldInfo> fieldInfoMap;
    private final Map<FieldInfo, List<FieldInfo>> fieldDeclarations;
    private final Map<TypeParameter, TypeParameter> typeParameterMap;

    private final boolean expandDelayedWrappedExpressions;
    private final boolean yieldIntoReturn;
    private final boolean translateAgain;
    private final boolean clearAnalysis;
    private final boolean correctSources;

    private final ModificationTimesHandler modificationTimesHandler;
    private final TranslationMap delegate;
    private final PostTranslationHandler postTranslationHandler;
    private final TranslationMap withoutDelegate;

    private TranslationMapImpl(Map<? extends Statement, List<Statement>> statements,
                               Map<? extends Expression, ? extends Expression> expressions,
                               Map<? extends Variable, ? extends Expression> variableExpressions,
                               Map<? extends Variable, ? extends Variable> variables,
                               Map<MethodInfo, List<MethodInfo>> methodDeclarations,
                               Map<FieldInfo, List<FieldInfo>> fieldDeclarations,
                               Map<ParameterizedType, ParameterizedType> types,
                               Map<TypeInfo, TypeInfo> typeInfoMap,
                               Map<MethodInfo, MethodInfo> methodInfoMap,
                               Map<FieldInfo, FieldInfo> fieldInfoMap,
                               Map<TypeParameter, TypeParameter> typeParameterMap,
                               ModificationTimesHandler modificationTimesHandler,
                               boolean expandDelayedWrappedExpressions,
                               boolean yieldIntoReturn,
                               boolean translateAgain,
                               boolean clearAnalysis,
                               boolean correctSources,
                               TranslationMap delegate,
                               PostTranslationHandler postTranslationHandler) {
        this.variables = variables;
        this.expressions = expressions;
        this.variableExpressions = variableExpressions;
        this.statements = statements;
        this.methodDeclarations = methodDeclarations;
        this.types = types;//checkForCycles(types);
        this.fieldInfoMap = fieldInfoMap;
        this.typeParameterMap = typeParameterMap;
        this.yieldIntoReturn = yieldIntoReturn;
        localVariables = variables.entrySet().stream()
                .filter(e -> e.getKey() instanceof LocalVariable && e.getValue() instanceof LocalVariable)
                .collect(Collectors.toMap(e -> ((LocalVariable) e.getKey()), e -> ((LocalVariable) e.getValue())));
        this.expandDelayedWrappedExpressions = expandDelayedWrappedExpressions;
        this.translateAgain = translateAgain;
        this.modificationTimesHandler = modificationTimesHandler;
        this.clearAnalysis = clearAnalysis;
        this.delegate = delegate;
        this.methodInfoMap = methodInfoMap;
        this.typeInfoMap = typeInfoMap;
        this.fieldDeclarations = fieldDeclarations;
        this.postTranslationHandler = postTranslationHandler;
        this.correctSources = correctSources;
        this.withoutDelegate = delegate == null ? null : new TranslationMapImpl(statements, expressions,
                variableExpressions, variables, methodDeclarations,
                fieldDeclarations, types, typeInfoMap, methodInfoMap,
                fieldInfoMap, typeParameterMap, modificationTimesHandler, expandDelayedWrappedExpressions,
                yieldIntoReturn, translateAgain, clearAnalysis, correctSources, null, postTranslationHandler);
    }

    // also accessible via runtime
    public static Variable translateVariableRecursively(TranslationMap tm, Variable variable) {
        Variable translated = tm.translateVariable(variable);
        if (translated != variable) {
            if (variable instanceof LocalVariable from && from.assignmentExpression() != null
                && translated instanceof LocalVariable to && to.assignmentExpression() == null) {
                Expression te = from.assignmentExpression().translate(tm);
                return to.withAssignmentExpression(te);
            }
            return translated;
        }
        if (variable instanceof LocalVariable lv) {
            // a REFERENCE to a local follows what the translation made of its declaration; on its own a
            // reference was never translated, and so kept the assignment expression (a lambda) as it was
            LocalVariable declared = tm.translatedLocalVariable(lv);
            return declared != null ? declared : variable;
        }
        if (variable instanceof FieldReference fr) {
            Expression tScope = fr.scope().translate(tm);
            FieldInfo newField = tm.translateFieldInfo(fr.fieldInfo());
            if (tScope != fr.scope() || newField != fr.fieldInfo()) {
                Expression finalScope;
                if (fr.isDefaultScope() && FieldReferenceImpl.defaultScope(newField, tScope)) {
                    finalScope = null;
                } else {
                    finalScope = tScope;
                }
                return new FieldReferenceImpl(newField, finalScope, null, fr.parameterizedType());
            }
        } else if (variable instanceof DependentVariable dv) {
            Expression translatedArray = dv.arrayExpression().translate(tm);
            Expression translatedIndex = dv.indexExpression().translate(tm);
            if (translatedArray != dv.arrayExpression() || translatedIndex != dv.indexExpression()) {
                return DependentVariableImpl.create(translatedArray, translatedIndex, null);
            }
        } else if (variable instanceof This thisVar) {
            ParameterizedType thisVarPt = thisVar.parameterizedType();
            ParameterizedType translatedType = tm.translateType(thisVarPt);
            TypeInfo tExplicitly;
            if (thisVar.explicitlyWriteType() == null) {
                tExplicitly = null;
            } else {
                ParameterizedType explicitlyPt = thisVar.explicitlyWriteType().asSimpleParameterizedType();
                ParameterizedType tExplicitlyPt = tm.translateType(explicitlyPt);
                tExplicitly = tExplicitlyPt.typeInfo();
            }
            if (translatedType != thisVarPt || !Objects.equals(thisVar.explicitlyWriteType(), tExplicitly)) {
                return new ThisImpl(translatedType, tExplicitly, thisVar.writeSuper());
            }
        }

        return variable;
    }

    @Override
    public TranslationMap delegate() {
        return delegate;
    }

    @Override
    public boolean correctSources() {
        return correctSources;
    }

    @Override
    public <T extends Element> T postTranslationHandler(T original, T translated) {
        if (postTranslationHandler != null && original != translated) {
            return postTranslationHandler.handle(original, translated);
        }
        return translated;
    }

    @Override
    public <T extends Element> List<T> postTranslationHandler(T original, List<T> translated) {
        if (postTranslationHandler != null && (translated.size() != 1 || translated.getFirst() != original)) {
            return postTranslationHandler.handle(original, translated);
        }
        return translated;
    }

    @Override
    public boolean expandDelayedWrappedExpressions() {
        return expandDelayedWrappedExpressions;
    }

    @Override
    public Map<? extends Expression, ? extends Expression> expressions() {
        return expressions;
    }

    @Override
    public Map<FieldInfo, List<FieldInfo>> fieldDeclarations() {
        return fieldDeclarations;
    }

    @Override
    public Map<FieldInfo, FieldInfo> fieldInfoMap() {
        return fieldInfoMap;
    }

    @Override
    public boolean hasVariableTranslations() {
        return !variables.isEmpty();
    }

    private ParameterizedType internalTranslateType(ParameterizedType parameterizedType) {
        assert parameterizedType != null;
        ParameterizedType inMap = types.get(parameterizedType);
        if (inMap != null) return inMap;
        TypeParameter typeParameter = parameterizedType.typeParameter();
        if (typeParameter != null) {
            TypeParameter tTypeParameter = typeParameterMap.get(typeParameter);
            if (tTypeParameter != null) {
                return new ParameterizedTypeImpl(null, tTypeParameter, List.of(), parameterizedType.arrays(), parameterizedType.wildcard())
                        .withPointers(parameterizedType.pointers());
            }
        }
        List<ParameterizedType> params = parameterizedType.parameters();
        List<ParameterizedType> translatedTypes = params.isEmpty() ? params :
                params.stream().map(this::translateType).collect(toList(params));
        if (params == translatedTypes) return parameterizedType;
        return new ParameterizedTypeImpl(parameterizedType.typeInfo(), null, translatedTypes,
                parameterizedType.arrays(), parameterizedType.wildcard()).withPointers(parameterizedType.pointers());
    }

    @Override
    public boolean isClearAnalysis() {
        return clearAnalysis;
    }

    @Override
    public boolean isEmpty() {
        return statements.isEmpty()
               && expressions.isEmpty()
               && methodDeclarations.isEmpty()
               && fieldDeclarations.isEmpty()
               && types.isEmpty()
               && variables.isEmpty()
               && localVariables.isEmpty()
               && fieldInfoMap.isEmpty()
               && variableExpressions.isEmpty()
               && methodInfoMap.isEmpty()
               && typeInfoMap.isEmpty()
               && typeParameterMap.isEmpty();
    }

    @Override
    public Map<MethodInfo, MethodInfo> methodInfoMap() {
        return methodInfoMap;
    }

    @Override
    public Map<MethodInfo, List<MethodInfo>> methodsDeclarations() {
        return methodDeclarations;
    }

    @Override
    public String modificationTimes(Expression methodCallBeforeTranslation,
                                    Expression translatedObject, List<Expression> translatedParameters) {
        if (modificationTimesHandler == null) return null;
        // type cast: see interface spec: methodCallBeforeTranslation is of type Expression to avoid cyclic type dependencies
        MethodCall beforeTranslation;
        if ((beforeTranslation = methodCallBeforeTranslation.asInstanceOf(MethodCall.class)) != null) {
            return modificationTimesHandler.modificationTimes(beforeTranslation, translatedObject, translatedParameters);
        }
        throw new UnsupportedOperationException();
    }

    @Override
    public Map<? extends Statement, List<Statement>> statements() {
        return statements;
    }

    @Override
    public String toString() {
        return "TM{" + variables.size() + "," + methodDeclarations.size() + "," + expressions.size() + "," + statements.size()
               + "," + types.size() + "," + localVariables.size() + "," + variableExpressions.size() +
               (expandDelayedWrappedExpressions ? ",expand" : "") + "}";
    }

    @Override
    public boolean translateAgain() {
        return translateAgain;
    }

    @Override
    public Expression translateExpression(Expression expression) {
        if (delegate != null) {
            Expression e = expression.translate(delegate);
            if (e == null) return expression;
            return e.translate(withoutDelegate);
        }
        Expression result = Objects.requireNonNullElse(expressions.get(expression), expression);
        return postTranslationHandler(expression, result);
    }

    @Override
    public List<FieldInfo> translateFieldDeclaration(FieldInfo fieldInfo) {
        if (delegate != null) {
            List<FieldInfo> list = fieldInfo.translate(delegate);
            return list.stream().flatMap(fi -> fi.translate(withoutDelegate).stream()).toList();
        }
        List<FieldInfo> result = fieldDeclarations.getOrDefault(fieldInfo, List.of(fieldInfo));
        return postTranslationHandler(fieldInfo, result);
    }

    @Override
    public FieldInfo translateFieldInfo(FieldInfo fieldInfo) {
        FieldInfo fi = delegate != null ? delegate.translateFieldInfo(fieldInfo) : fieldInfo;
        FieldInfo result = fieldInfoMap.getOrDefault(fi, fi);
        return postTranslationHandler(fieldInfo, result);
    }

    @Override
    public List<MethodInfo> translateMethodDeclaration(MethodInfo methodInfo) {
        if (delegate != null) {
            List<MethodInfo> list = methodInfo.translate(delegate);
            return list.stream().flatMap(mi -> mi.translate(withoutDelegate).stream()).toList();
        }
        List<MethodInfo> result = methodDeclarations.getOrDefault(methodInfo, List.of(methodInfo));
        return postTranslationHandler(methodInfo, result);
    }

    @Override
    public MethodInfo translateMethodInfo(MethodInfo methodInfo) {
        MethodInfo mi = delegate != null ? delegate.translateMethodInfo(methodInfo) : methodInfo;
        MethodInfo result = methodInfoMap.getOrDefault(mi, mi);
        return postTranslationHandler(methodInfo, result);
    }

    @Override
    public List<Statement> translateStatement(Statement statement) {
        if (delegate != null) {
            List<Statement> translated = statement.translate(delegate);
            return translated.stream().flatMap(s -> s.translate(withoutDelegate).stream()).toList();
        }
        List<Statement> list = statements.get(statement);
        List<Statement> result = list == null ? List.of(statement) : list;
        return postTranslationHandler(statement, result);
    }

    public ParameterizedType translateType(ParameterizedType parameterizedType) {
        ParameterizedType pt = delegate == null ? parameterizedType : delegate.translateType(parameterizedType);
        ParameterizedType result = internalTranslateType(pt);
        return postTranslationHandler == null || result == pt ? result
                : postTranslationHandler.handle(parameterizedType, result);
    }

    @Override
    public TypeInfo translateTypeInfo(TypeInfo typeInfo) {
        TypeInfo ti = delegate != null ? delegate.translateTypeInfo(typeInfo) : typeInfo;
        TypeInfo result = typeInfoMap.getOrDefault(ti, ti);
        return postTranslationHandler(typeInfo, result);
    }

    @Override
    public Variable translateVariable(Variable variable) {
        Variable v = delegate == null ? variable : delegate.translateVariable(variable);
        Variable vv = variables.get(v);
        Variable result = vv != null ? vv : variable;
        return postTranslationHandler(variable, result);
    }

    @Override
    public Expression translateVariableExpressionNullIfNotTranslated(Variable variable) {
        if (delegate != null) {
            Expression e = delegate.translateVariableExpressionNullIfNotTranslated(variable);
            if (e instanceof VariableExpression ve) {
                return variableExpressions.get(ve.variable());
            }
            if (e != null) {
                return e; // not a variable expression, so we cannot delegate easily
            }
        }
        return variableExpressions.get(variable);
    }

    @Override
    public Variable translateVariableRecursively(Variable variable) {
        return translateVariableRecursively(this, variable);
    }

    // by identity, for the life of this map; see TranslationMap.translatedLocalVariable
    private final Map<LocalVariable, LocalVariable> translatedLocalVariables =
            Collections.synchronizedMap(new IdentityHashMap<>());

    @Override
    public LocalVariable translatedLocalVariable(LocalVariable original) {
        return translatedLocalVariables.get(original);
    }

    @Override
    public void rememberTranslatedLocalVariable(LocalVariable original, LocalVariable translated) {
        translatedLocalVariables.put(original, translated);
    }

    @Override
    public boolean translateYieldIntoReturn() {
        return yieldIntoReturn;
    }

    @Override
    public Map<TypeInfo, TypeInfo> typeInfoMap() {
        return typeInfoMap;
    }

    @Override
    public Map<ParameterizedType, ParameterizedType> types() {
        return types;
    }

    @Override
    public Map<? extends Variable, ? extends Expression> variableExpressions() {
        return variableExpressions;
    }

    @Override
    public Map<? extends Variable, ? extends Variable> variables() {
        return variables;
    }

    public static class Builder implements TranslationMap.Builder {

        private final Map<Variable, Variable> variables = new HashMap<>();
        private final Map<Expression, Expression> expressions = new HashMap<>();
        private final Map<Variable, Expression> variableExpressions = new HashMap<>();
        private final Map<MethodInfo, List<MethodInfo>> methodDeclarations = new HashMap<>();
        private final Map<FieldInfo, List<FieldInfo>> fieldDeclarations = new HashMap<>();
        private final Map<Statement, List<Statement>> statements = new HashMap<>();
        private final Map<ParameterizedType, ParameterizedType> types = new HashMap<>();
        private final Map<TypeInfo, TypeInfo> typeInfoMap = new HashMap<>();
        private final Map<MethodInfo, MethodInfo> methodInfoMap = new HashMap<>();
        private final Map<FieldInfo, FieldInfo> fieldInfoMap = new HashMap<>();
        private final Map<TypeParameter, TypeParameter> typeParameterMap = new HashMap<>();
        private ModificationTimesHandler modificationTimesHandler;
        private boolean expandDelayedWrappedExpressions;
        private boolean yieldIntoReturn;
        private boolean translateAgain;
        private boolean clearAnalysis;
        private boolean correctSources;

        private TranslationMap delegate;
        private PostTranslationHandler postTranslationHandler;

        public Builder() {
        }

        // IMPORTANT: we explicitly write TMI here rather than TM, because otherwise functionality might get lost:
        // it looks like you make a wrapper, but you don't.
        public Builder(TranslationMapImpl other) {
            variables.putAll(other.variables());
            expressions.putAll(other.expressions());
            variableExpressions.putAll(other.variableExpressions());
            methodDeclarations.putAll(other.methodsDeclarations());
            fieldDeclarations.putAll(other.fieldDeclarations());
            statements.putAll(other.statements());
            types.putAll(other.types());
            fieldInfoMap.putAll(other.fieldInfoMap());
            methodInfoMap.putAll(other.methodInfoMap());
            typeInfoMap.putAll(other.typeInfoMap());
            expandDelayedWrappedExpressions = other.expandDelayedWrappedExpressions();
            yieldIntoReturn = other.translateYieldIntoReturn();
            translateAgain = other.translateAgain();
            delegate = other.delegate();
            postTranslationHandler = other.postTranslationHandler;
        }

        @Override
        public Builder addVariableExpression(Variable variable, Expression actual) {
            variableExpressions.put(variable, actual);
            return this;
        }

        @Override
        public TranslationMap build() {
            return new TranslationMapImpl(statements, expressions, variableExpressions, variables, methodDeclarations,
                    fieldDeclarations, types, typeInfoMap, methodInfoMap, fieldInfoMap, typeParameterMap,
                    modificationTimesHandler, expandDelayedWrappedExpressions, yieldIntoReturn, translateAgain,
                    clearAnalysis, correctSources, delegate, postTranslationHandler);
        }

        @Override
        public boolean isEmpty() {
            return statements.isEmpty()
                   && expressions.isEmpty()
                   && variables.isEmpty()
                   && methodDeclarations.isEmpty()
                   && types.isEmpty()
                   && variableExpressions.isEmpty();
        }

        @Override
        public Builder put(FieldInfo template, FieldInfo actual) {
            fieldInfoMap.put(template, actual);
            return this;
        }

        @Override
        public TranslationMap.Builder put(TypeInfo template, TypeInfo actual) {
            typeInfoMap.put(template, actual);
            return this;
        }

        @Override
        public TranslationMap.Builder put(MethodInfo template, MethodInfo actual) {
            methodInfoMap.put(template, actual);
            return this;
        }

        @Override
        public Builder put(TypeParameter template, TypeParameter actual) {
            typeParameterMap.put(template, actual);
            return this;
        }

        @Override
        public Builder put(Statement template, Statement actual) {
            statements.put(template, List.of(actual));
            return this;
        }

        @Override
        public Builder put(Statement template, List<Statement> statements) {
            this.statements.put(template, statements);
            return this;
        }

        @Override
        public Builder put(Expression template, Expression actual) {
            this.expressions.put(template, actual);
            return this;
        }

        @Override
        public Builder put(ParameterizedType template, ParameterizedType actual) {
            types.put(template, actual);
            return this;
        }

        @Override
        public TranslationMap.Builder put(Variable template, Variable actual) {
            variables.put(template, actual);
            return this;
        }

        @Override
        public Builder putDeclaration(MethodInfo template, List<MethodInfo> actual) {
            methodDeclarations.put(template, actual);
            return this;
        }

        @Override
        public TranslationMap.Builder putDeclaration(FieldInfo template, List<FieldInfo> actual) {
            fieldDeclarations.put(template, actual);
            return this;
        }

        @Override
        public Builder renameVariable(Variable variable, Expression actual) {
            variableExpressions.put(variable, actual);
            return this;
        }

        @Override
        public TranslationMap.Builder setClearAnalysis(boolean clearAnalysis) {
            this.clearAnalysis = clearAnalysis;
            return this;
        }

        @Override
        public Builder setDelegate(TranslationMap delegate) {
            this.delegate = delegate;
            return this;
        }

        @Override
        public Builder setExpandDelayedWrapperExpressions(boolean expandDelayedWrappedExpressions) {
            this.expandDelayedWrappedExpressions = expandDelayedWrappedExpressions;
            return this;
        }

        @Override
        public Builder setModificationTimesHandler(ModificationTimesHandler modificationTimesHandler) {
            this.modificationTimesHandler = modificationTimesHandler;
            return this;
        }

        @Override
        public Builder setPostTranslationHandler(PostTranslationHandler postTranslationHandler) {
            this.postTranslationHandler = postTranslationHandler;
            return this;
        }

        @Override
        public Builder setTranslateAgain(boolean translateAgain) {
            this.translateAgain = translateAgain;
            return this;
        }

        @Override
        public Builder setYieldToReturn(boolean b) {
            this.yieldIntoReturn = b;
            return this;
        }

        @Override
        public Builder setCorrectSources(boolean correctSources) {
            this.correctSources = correctSources;
            return this;
        }

        @Override
        public boolean translateMethod(MethodInfo methodInfo) {
            return methodDeclarations.containsKey(methodInfo);
        }
    }
}
