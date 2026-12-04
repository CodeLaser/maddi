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

import io.codelaser.maddi.cst.api.element.Comment;
import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.element.Source;
import io.codelaser.maddi.cst.api.element.Visitor;
import io.codelaser.maddi.cst.api.expression.Assignment;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.Precedence;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.info.InfoMapView;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.translate.TranslationMap;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.DescendMode;
import io.codelaser.maddi.cst.api.variable.Variable;
import io.codelaser.maddi.cst.impl.element.ElementImpl;
import io.codelaser.maddi.cst.impl.expression.util.InternalCompareToException;
import io.codelaser.maddi.cst.impl.expression.util.PrecedenceEnum;
import io.codelaser.maddi.cst.impl.output.OutputBuilderImpl;
import io.codelaser.maddi.cst.impl.output.SymbolEnum;

public class AssignmentImpl extends ExpressionImpl implements Assignment {
    private final VariableExpression target;
    private final Expression value;
    private final Variable variableTarget;
    private final MethodInfo assignmentOperator;
    private final boolean assignmentOperatorIsPlus;
    private final MethodInfo binaryOperator;
    private final Boolean prefixPrimitiveOperator;
    // C#'s x = ref e: rebinds the ref local x (maddi#239)
    private final boolean refReassignment;

    public AssignmentImpl(VariableExpression target, Expression value) {
        this(List.of(), null, target, value, null, false,
                null, null);
    }

    public AssignmentImpl(List<Comment> comments, Source source,
                          VariableExpression target, Expression value, MethodInfo assignmentOperator,
                          boolean assignmentOperatorIsPlus, MethodInfo binaryOperator, Boolean prefixPrimitiveOperator) {
        this(comments, source, target, value, assignmentOperator, assignmentOperatorIsPlus, binaryOperator,
                prefixPrimitiveOperator, false);
    }

    public AssignmentImpl(List<Comment> comments, Source source,
                          VariableExpression target, Expression value, MethodInfo assignmentOperator,
                          boolean assignmentOperatorIsPlus, MethodInfo binaryOperator, Boolean prefixPrimitiveOperator,
                          boolean refReassignment) {
        super(comments, source, 1 + target.complexity() + value.complexity());
        this.refReassignment = refReassignment;
        this.value = value;
        this.target = target;
        this.variableTarget = target.variable();
        this.assignmentOperator = assignmentOperator;
        this.assignmentOperatorIsPlus = assignmentOperatorIsPlus;
        this.binaryOperator = binaryOperator;
        this.prefixPrimitiveOperator = prefixPrimitiveOperator;
    }

    @Override
    public Expression withSource(Source source) {
        return new AssignmentImpl(comments(), source, target, value, assignmentOperator, assignmentOperatorIsPlus,
                binaryOperator, prefixPrimitiveOperator, refReassignment);
    }

    public static class Builder extends ElementImpl.Builder<Assignment.Builder> implements Assignment.Builder {
        private VariableExpression target;
        private Expression value;
        private MethodInfo assignmentOperator;
        private boolean assignmentOperatorIsPlus;
        private MethodInfo binaryOperator;
        private Boolean prefixPrimitiveOperator;
        private boolean refReassignment;

        @Override
        public Builder setRefReassignment(boolean refReassignment) {
            this.refReassignment = refReassignment;
            return this;
        }

        @Override
        public Builder setTarget(VariableExpression target) {
            this.target = target;
            return this;
        }

        @Override
        public Builder setValue(Expression value) {
            this.value = value;
            return this;
        }

        @Override
        public Builder setAssignmentOperator(MethodInfo assignmentOperator) {
            this.assignmentOperator = assignmentOperator;
            return this;
        }

        @Override
        public Builder setPrefixPrimitiveOperator(Boolean prefixPrimitiveOperator) {
            this.prefixPrimitiveOperator = prefixPrimitiveOperator;
            return this;
        }

        @Override
        public Builder setBinaryOperator(MethodInfo binaryOperator) {
            this.binaryOperator = binaryOperator;
            return this;
        }

        @Override
        public Builder setAssignmentOperatorIsPlus(boolean assignmentOperatorIsPlus) {
            this.assignmentOperatorIsPlus = assignmentOperatorIsPlus;
            return this;
        }

        @Override
        public Assignment build() {
            return new AssignmentImpl(comments, source, target, value, assignmentOperator, assignmentOperatorIsPlus,
                    binaryOperator, prefixPrimitiveOperator, refReassignment);
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof AssignmentImpl that)) return false;
        return Objects.equals(target, that.target) && Objects.equals(value, that.value)
               && Objects.equals(assignmentOperator, that.assignmentOperator)
               && Objects.equals(prefixPrimitiveOperator, that.prefixPrimitiveOperator)
               && refReassignment == that.refReassignment;
    }

    @Override
    public int hashCode() {
        return Objects.hash(target, value, assignmentOperator, prefixPrimitiveOperator);
    }

    @Override
    public VariableExpression target() {
        return target;
    }

    @Override
    public Expression value() {
        return value;
    }

    @Override
    public Variable variableTarget() {
        return variableTarget;
    }

    @Override
    public MethodInfo assignmentOperator() {
        return assignmentOperator;
    }

    @Override
    public Boolean prefixPrimitiveOperator() {
        return prefixPrimitiveOperator;
    }

    @Override
    public MethodInfo binaryOperator() {
        return binaryOperator;
    }

    @Override
    public ParameterizedType parameterizedType() {
        return target.parameterizedType();
    }

    @Override
    public Precedence precedence() {
        if (prefixPrimitiveOperator != null) {
            return prefixPrimitiveOperator ? PrecedenceEnum.ASSIGNMENT : PrecedenceEnum.POST_INCREMENT;
        }
        return PrecedenceEnum.ASSIGNMENT;
    }

    @Override
    public int order() {
        return 0;
    }

    @Override
    public int internalCompareTo(Expression expression) {
        if (expression instanceof Assignment other) {
            int c = target.compareTo(other.target());
            if (c != 0) return c;
            return value.compareTo(other.value());
        }
        throw new InternalCompareToException();
    }

    @Override
    public void visit(Predicate<Element> predicate) {
        if (predicate.test(this)) {
            value.visit(predicate);
            target.visit(predicate);
        }
    }

    @Override
    public void visit(Visitor visitor) {
        if (visitor.beforeExpression(this)) {
            value.visit(visitor);
            target.visit(visitor);
        }
        visitor.afterExpression(this);
    }

    @Override
    public OutputBuilder print(Qualification qualification) {
        if (prefixPrimitiveOperator != null) {
            String operator = assignmentOperatorIsPlus ? "++" : "--";
            if (prefixPrimitiveOperator) {
                return new OutputBuilderImpl().add(SymbolEnum.plusPlusPrefix(operator))
                        .add(outputInParenthesis(qualification, precedence(), target));
            }
            return new OutputBuilderImpl().add(outputInParenthesis(qualification, precedence(), target))
                    .add(SymbolEnum.plusPlusSuffix(operator));
        }
        //  != null && primitiveOperator != primitives.assignOperatorInt ? "=" + primitiveOperator.name : "=";
        String operator = assignmentOperator == null ? "=" : assignmentOperator.name();
        OutputBuilder valueOutput = outputInParenthesis(qualification, precedence(), value);
        return new OutputBuilderImpl().add(outputInParenthesis(qualification, precedence(), target))
                .add(SymbolEnum.assignment(operator))
                .add(valueOutput);
    }

    @Override
    public Stream<Variable> variables(DescendMode descendMode) {
        return Stream.concat(target.variables(descendMode), value.variables(descendMode));
    }

    @Override
    public Stream<Element.TypeReference> typesReferenced(Predicate<Element> predicate) {
        if (reject(predicate)) return Stream.of();
        return Stream.concat(target.typesReferenced(predicate), value.typesReferenced(predicate));
    }

    @Override
    public Assignment withValue(Expression value) {
        return new AssignmentImpl(comments(), source(), target, value, assignmentOperator, assignmentOperatorIsPlus,
                binaryOperator, prefixPrimitiveOperator, refReassignment);
    }

    @Override
    public Expression translate(TranslationMap translationMap) {
        Expression translated = translationMap.translateExpression(this);
        if (translated == null) return this; // allow break out
        if (translated != this) return translated;
        Expression tTarget = target.translate(translationMap);
        VariableExpression translatedTarget = tTarget instanceof VariableExpression ve ? ve : target;
        Expression translatedValue = value.translate(translationMap);
        if (translatedValue == this.value && translatedTarget == this.target) return this;

        Assignment a = new AssignmentImpl(comments(), source(), translatedTarget,
                translatedValue, assignmentOperator, assignmentOperatorIsPlus, binaryOperator, prefixPrimitiveOperator, refReassignment);
        // Re-translate only while the result still CHANGES, exactly as MethodCallImpl does. The identity check
        // above is not a termination guarantee: it compares against this.target/this.value, while every pass
        // rebuilds `a` from freshly translated children. A sub-translation that returns an equal-but-new object
        // therefore fails the identity test forever, and the unconditional `a.translate(...)` that used to stand
        // here recursed until the stack ran out -- 944 of 1024 frames were this method, on fernflower.
        Expression result = translationMap.translateAgain() && !this.equals(a)
                ? a.translate(translationMap) : a;
        return translationMap.postTranslationHandler(this, result);
    }

    @Override
    public boolean isRefReassignment() {
        return refReassignment;
    }

    @Override
    public boolean assignmentOperatorIsPlus() {
        return assignmentOperatorIsPlus;
    }

    @Override
    public Expression rewire(InfoMapView infoMap) {
        return new AssignmentImpl(rewireComments(infoMap), rewireSource(infoMap), (VariableExpression) target.rewire(infoMap),
                value.rewire(infoMap), assignmentOperator, assignmentOperatorIsPlus, binaryOperator,
                prefixPrimitiveOperator, refReassignment);
    }
}
