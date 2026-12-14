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

import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.Test;
import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/** An extension method (maddi#239), {@code MethodInfo.isExtension()}: its first parameter is written {@code this}. */
public class TestJavaToCSharpExtensions extends CommonJavaToCSharp {

    @Test
    public void extensionMethod() {
        Runtime r = javaInspector.runtime();
        CompilationUnit cu = r.newCompilationUnitBuilder().setPackageName("com.example")
                .setSourceSet(new SourceSetImpl.Builder().setName("ext").setUri(URI.create("file:/")).build())
                .setURI(URI.create("file:/com/example/Texts.cs")).build();
        TypeInfo texts = r.newTypeInfo(cu, "Texts");
        texts.builder().setTypeNature(r.typeNatureClass()).setParentClass(r.objectParameterizedType())
                .setAccess(r.accessPublic()).addTypeModifier(r.typeModifierPublic())
                .addTypeModifier(r.typeModifierStatic());
        MethodInfo twice = r.newMethod(texts, "Twice", r.methodTypeStaticMethod());
        ParameterInfo s = twice.builder().addParameter("s", r.stringParameterizedType());
        s.builder().commit();
        twice.builder().setReturnType(r.stringParameterizedType()).setAccess(r.accessPublic()).setExtension(true)
                .addMethodModifier(r.methodModifierPublic()).addMethodModifier(r.methodModifierStatic())
                .setMethodBody(r.newBlockBuilder().addStatement(r.newReturnBuilder()
                        .setSource(r.newParserSource("0", 0, 0, 0, 0)).setExpression(r.newVariableExpression(s)).build()).build())
                .commitParameters().commit();
        texts.builder().addMethod(twice).commit();
        cu.setTypes(List.of(texts));

        contains(translate("ext", List.of(texts)), "Twice(this string s)");
    }
}
