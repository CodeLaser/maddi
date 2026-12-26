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

import java.util.List;

import io.codelaser.maddi.cst.api.element.Source;
import io.codelaser.maddi.cst.api.expression.Assignment;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.info.*;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.statement.Block;
import io.codelaser.maddi.cst.api.statement.ReturnStatement;
import io.codelaser.maddi.cst.api.variable.FieldReference;
import io.codelaser.maddi.cst.api.variable.This;

public class RecordSynthetics {
    private final Runtime runtime;
    private final TypeInfo typeInfo;

    public RecordSynthetics(Runtime runtime, TypeInfo typeInfo) {
        this.runtime = runtime;
        this.typeInfo = typeInfo;
    }

    public MethodInfo createSyntheticConstructor(Source source, List<FieldInfo> fields, FieldInfo varArgsField) {
        MethodInfo cc = runtime.newConstructor(typeInfo, runtime.methodTypeSyntheticConstructor());
        Block.Builder methodBody = runtime.newBlockBuilder().setSource(source);
        Access publicAccess = runtime.accessPublic();
        This thisVar = runtime.newThis(typeInfo.asParameterizedType());
        int count = 0;
        for (FieldInfo fieldInfo : fields) {
            ParameterInfo pi = cc.builder().addParameter(fieldInfo.name(), fieldInfo.type());
            boolean varargs = fieldInfo == varArgsField;
            pi.builder().setSynthetic(true).setAccess(publicAccess).setVarArgs(varargs).commit();
            Source statementSource = runtime.newParserSource("" + count, 0, 0, 0, 0);
            VariableExpression thisVe = runtime.newVariableExpressionBuilder()
                    .setVariable(thisVar).setSource(statementSource)
                    .build();
            Assignment assignment = runtime.newAssignmentBuilder()
                    .setSource(statementSource)
                    .setValue(runtime.newVariableExpressionBuilder().setVariable(pi).setSource(statementSource).build())
                    .setTarget(runtime.newVariableExpressionBuilder()
                            .setVariable(runtime.newFieldReference(fieldInfo, thisVe, fieldInfo.type()))
                            .setSource(statementSource)
                            .build())
                    .build();
            methodBody.addStatement(runtime.newExpressionAsStatementBuilder()
                    .setExpression(assignment).setSource(statementSource).build());
            ++count;
        }
        cc.builder()
                .commitParameters()
                .addMethodModifier(runtime.methodModifierPublic())
                .setAccess(publicAccess)
                .setSynthetic(true)
                .setMethodBody(methodBody.build())
                .setSource(source)
                .setReturnType(runtime.parameterizedTypeReturnTypeOfConstructor());
        cc.builder().commit();
        return cc;
    }

    public MethodInfo createAccessor(FieldInfo fieldInfo) {
        MethodInfo methodInfo = runtime.newMethod(fieldInfo.owner(), fieldInfo.name(),
                runtime.methodTypeMethod());
        MethodInfo.Builder builder = methodInfo.builder();
        builder.setReturnType(fieldInfo.type())
                .setSource(runtime.noSource())
                .setAccess(runtime.accessPublic())
                .addMethodModifier(runtime.methodModifierPublic())
                .setSynthetic(true)
                .commitParameters()
                .setMethodBody(accessorBody(fieldInfo));
        // NOT YET COMMITTING! we cannot yet compute the overrides
        runtime.setGetSetField(methodInfo, fieldInfo, false, -1, false);
        return methodInfo;
    }

    /**
     * The body of the accessor that the compiler supplies for a record component: {@code return this.f;}.
     */
    public Block accessorBody(FieldInfo fieldInfo) {
        FieldReference fr = runtime.newFieldReference(fieldInfo);
        Source source = runtime.noSource();
        ReturnStatement rs = runtime.newReturnBuilder()
                .setExpression(runtime.newVariableExpressionBuilder().setVariable(fr).setSource(source).build())
                .setSource(source).build();
        return runtime.newBlockBuilder().setSource(source).addStatement(rs).build();
    }

    public MethodInfo createToString() {
        MethodInfo javaLangObjectToString = runtime.objectTypeInfo().findUniqueMethod("toString", 0);
        MethodInfo methodInfo = runtime.newMethod(typeInfo, "toString", runtime.methodTypeMethod());
        methodInfo.builder()
                .setSource(runtime.noSource())
                .setSynthetic(true)
                .setReturnType(runtime.stringParameterizedType())
                .setMethodBody(runtime.emptyBlock())
                .addOverrides(List.of(javaLangObjectToString))
                .addMethodModifier(runtime.methodModifierPublic())
                .computeAccess();
        // not commiting yet
        return methodInfo;
    }

    public MethodInfo createEquals() {
        MethodInfo javaLangObjectEquals = runtime.objectTypeInfo().findUniqueMethod("equals", 1);
        MethodInfo methodInfo = runtime.newMethod(typeInfo, "equals", runtime.methodTypeMethod());
        ParameterInfo pi = methodInfo.builder().addParameter("o", runtime.objectParameterizedType());
        pi.builder().setIsFinal(false).setVarArgs(false).commit();
        methodInfo.builder()
                .setSource(runtime.noSource())
                .setSynthetic(true)
                .setReturnType(runtime.booleanParameterizedType()) // equals returns boolean, not String
                .setMethodBody(runtime.emptyBlock())
                .addOverrides(List.of(javaLangObjectEquals))
                .addMethodModifier(runtime.methodModifierPublic())
                .computeAccess();
        // not commiting yet
        return methodInfo;
    }

    public MethodInfo createHashCode() {
        MethodInfo javaLangHashCode = runtime.objectTypeInfo().findUniqueMethod("hashCode", 0);
        MethodInfo methodInfo = runtime.newMethod(typeInfo, "hashCode", runtime.methodTypeMethod());
        methodInfo.builder()
                .setSource(runtime.noSource())
                .setSynthetic(true)
                .setReturnType(runtime.intParameterizedType())
                .setMethodBody(runtime.emptyBlock())
                .addOverrides(List.of(javaLangHashCode))
                .addMethodModifier(runtime.methodModifierPublic())
                .computeAccess();
        // not commiting yet
        return methodInfo;
    }
}
