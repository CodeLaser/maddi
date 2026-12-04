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

package io.codelaser.maddi.cst.print.csharp;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.Test;
import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.expression.AnnotationExpression;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * An optional parameter, {@code int width = 5} (maddi#239): a C# front end gives the CST its default as .NET's
 * metadata holds it, {@code [Optional, DefaultParameterValue(5)]}, or {@code [Optional]} alone for {@code default}.
 * The printer writes the pair as the default again.
 */
public class TestJavaToCSharpOptionalParameters extends CommonJavaToCSharp {

    private Runtime r;
    private TypeInfo optional;
    private TypeInfo defaultParameterValue;

    @Test
    public void defaults() {
        r = javaInspector.runtime();
        var sourceSet = new SourceSetImpl.Builder().setName("optional").setUri(URI.create("file:/")).build();
        CompilationUnit interop = r.newCompilationUnitBuilder().setPackageName("System.Runtime.InteropServices")
                .setSourceSet(sourceSet).setURI(URI.create("file:/System/Runtime/InteropServices/Attributes.cs")).build();
        optional = annotationType(interop, "OptionalAttribute");
        defaultParameterValue = annotationType(interop, "DefaultParameterValueAttribute");

        CompilationUnit cu = r.newCompilationUnitBuilder().setPackageName("com.example").setSourceSet(sourceSet)
                .setURI(URI.create("file:/com/example/Text.cs")).build();
        TypeInfo text = r.newTypeInfo(cu, "Text");
        text.builder().setTypeNature(r.typeNatureClass()).setParentClass(r.objectParameterizedType())
                .setAccess(r.accessPublic()).addTypeModifier(r.typeModifierPublic());
        MethodInfo pad = r.newMethod(text, "Pad", r.methodTypeStaticMethod());
        parameter(pad, "s", r.stringParameterizedType(), null, false);
        parameter(pad, "width", r.intParameterizedType(), r.newInt(5), true);
        parameter(pad, "fill", r.stringParameterizedType(), r.nullConstant(), true);
        parameter(pad, "depth", r.intParameterizedType(), null, true);
        pad.builder().setReturnType(r.voidParameterizedType()).setAccess(r.accessPublic())
                .addMethodModifier(r.methodModifierPublic()).addMethodModifier(r.methodModifierStatic())
                .setMethodBody(r.newBlockBuilder().build())
                .commitParameters().commit();
        text.builder().addMethod(pad).commit();
        cu.setTypes(List.of(text));

        String csharp = translate("optional", List.of(text));
        contains(csharp, "Pad(string s, int width = 5, string fill = null, int depth = default)");
        assertFalse(csharp.contains("[Optional"), csharp);
        assertFalse(csharp.contains("DefaultParameterValue"), csharp);
    }

    private TypeInfo annotationType(CompilationUnit cu, String name) {
        TypeInfo t = r.newTypeInfo(cu, name);
        t.builder().setTypeNature(r.typeNatureClass()).setParentClass(r.objectParameterizedType())
                .setAccess(r.accessPublic()).addTypeModifier(r.typeModifierPublic()).commit();
        return t;
    }

    private void parameter(MethodInfo m, String name, ParameterizedType type, Expression value, boolean isOptional) {
        ParameterInfo p = m.builder().addParameter(name, type);
        if (isOptional) {
            p.builder().addAnnotation(r.newAnnotationExpressionBuilder().setTypeInfo(optional).build());
        }
        if (value != null) {
            AnnotationExpression.Builder b = r.newAnnotationExpressionBuilder().setTypeInfo(defaultParameterValue);
            b.addPositionalArgument("value", value);
            p.builder().addAnnotation(b.build());
        }
        p.builder().commit();
    }
}
