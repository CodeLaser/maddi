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

import io.codelaser.maddi.cst.api.element.Comment;
import io.codelaser.maddi.cst.api.element.Source;
import io.codelaser.maddi.cst.api.expression.*;
import io.codelaser.maddi.cst.api.info.InfoMapView;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.translate.TranslationMap;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.impl.expression.util.ExpressionComparator;
import io.codelaser.maddi.cst.impl.expression.util.NumericWidth;
import io.codelaser.maddi.cst.impl.output.OutputBuilderImpl;
import io.codelaser.maddi.cst.impl.output.SymbolEnum;


public class SumImpl extends BinaryOperatorImpl implements Sum {

    public SumImpl(Runtime runtime, Expression lhs, Expression rhs) {
        super(List.of(), null, runtime.plusOperatorInt(), runtime.precedenceAdditive(), lhs, rhs,
                NumericWidth.common(runtime, lhs.parameterizedType(), rhs.parameterizedType()));
        assert lhs.isNumeric() : "Have " + lhs + ", " + lhs.parameterizedType(); // and definitely not StringConstant!
        assert rhs.isNumeric() : "Have " + rhs + ", " + rhs.parameterizedType();
    }

    public SumImpl(List<Comment> comments, Source source, MethodInfo operator, Precedence precedence,
                   Expression lhs, Expression rhs, ParameterizedType parameterizedType) {
        super(comments, source, operator, precedence, lhs, rhs, parameterizedType);
    }

    @Override
    public Expression withSource(Source source) {
        return new SumImpl(comments(), source, operator, precedence, lhs, rhs, parameterizedType);
    }

    @Override
    public int order() {
        return ExpressionComparator.ORDER_SUM;
    }

    /*
        Generate the expression lhs+rhs == 0.
        Handle lhs-rhs==0  === lhs==rhs, etc.
        This is part of the system that computes equality.
         */
    @Override
    public Expression isZero(Runtime runtime) {
        if (lhs instanceof Negation negation && !(rhs instanceof Negation)) {
            return runtime.equals(negation.expression(), rhs);
        }
        if (rhs instanceof Negation negation && !(lhs instanceof Negation)) {
            return runtime.equals(lhs, negation.expression());
        }
        if (lhs instanceof Negation nLhs) {
            return runtime.equals(nLhs, rhs);
        }
        return runtime.equals(lhs, runtime.negate(rhs));
    }

    /*
    extra code to avoid writing a+-b ~ a-b
     */
    @Override
    public OutputBuilder print(Qualification qualification) {
        OutputBuilder outputBuilder = new OutputBuilderImpl().add(outputInParenthesis(qualification, precedence(), lhs));
        boolean ignoreOperator = rhs instanceof Negation || rhs instanceof Sum sum2 && (sum2.lhs() instanceof Negation);
        if (!ignoreOperator) {
            outputBuilder.add(SymbolEnum.binaryOperator(operator.name()));
        }
        return outputBuilder.add(outputInParenthesis(qualification, precedence(), rhs));
    }

    // recursive method
    public Double numericPartOfLhs() {
        Numeric n;
        if ((n = lhs.asInstanceOf(Numeric.class)) != null) return n.doubleValue();
        Sum s;
        if ((s = lhs.asInstanceOf(Sum.class)) != null) return s.numericPartOfLhs();
        return null;
    }

    // can only be called when there is a numeric part somewhere!
    public Expression nonNumericPartOfLhs(Runtime runtime) {
        if (lhs.isInstanceOf(Numeric.class)) return rhs;
        Sum s;
        if ((s = lhs.asInstanceOf(Sum.class)) != null) {
            // the numeric part is somewhere inside lhs
            Expression nonNumeric = s.nonNumericPartOfLhs(runtime);
            return runtime.sum(nonNumeric, rhs);
        }
        throw new UnsupportedOperationException();
    }

    @Override
    public Expression translate(TranslationMap translationMap) {
        Expression translated = translationMap.translateExpression(this);
        if (translated != this) return translated;
        Expression tl = lhs.translate(translationMap);
        Expression tr = rhs.translate(translationMap);
        if (tl == lhs && tr == rhs) return this;
        Expression result = new SumImpl(comments(), source(), operator, precedence, tl, tr, parameterizedType);
        return translationMap.postTranslationHandler(this, result);
    }

    @Override
    public boolean isNumeric() {
        return true;
    }

    @Override
    public Expression rewire(InfoMapView infoMap) {
        return new SumImpl(rewireComments(infoMap), rewireSource(infoMap), operator, precedence, lhs.rewire(infoMap), rhs.rewire(infoMap),
                parameterizedType);
    }
}
