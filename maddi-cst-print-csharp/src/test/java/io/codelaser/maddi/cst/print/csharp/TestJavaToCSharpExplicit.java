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
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.PropertyInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * Explicit interface implementations ({@code MethodInfo.explicitlyImplements()}, maddi#239), which a C# front end
 * builds and Java cannot write: the CST is built by hand. A method and a property print with the interface's name
 * before the member's, and no modifiers.
 */
public class TestJavaToCSharpExplicit extends CommonJavaToCSharp {

    @Test
    public void explicit() {
        // as a C# front end's CST is printed: its declared properties only, Size() stays a method
        policy = policy.withAccessors(CSharpProgram.Accessors.DECLARED);
        Runtime r = javaInspector.runtime();
        CompilationUnit cu = r.newCompilationUnitBuilder().setPackageName("com.example")
                .setSourceSet(new SourceSetImpl.Builder().setName("explicit").setUri(URI.create("file:/")).build())
                .setURI(URI.create("file:/com/example/Box.cs")).build();
        ParameterizedType intType = r.intParameterizedType();

        // public interface ISized { int Size(); int Value { get; } }
        TypeInfo sized = r.newTypeInfo(cu, "ISized");
        MethodInfo size = abstractMethod(r, sized, "Size");
        MethodInfo getValue = abstractMethod(r, sized, "get_Value");
        sized.builder().setTypeNature(r.typeNatureInterface()).setParentClass(r.objectParameterizedType())
                .setAccess(r.accessPublic()).addTypeModifier(r.typeModifierPublic()).addMethod(size)
                .addMethod(getValue).addProperty(r.newPropertyInfo("Value", sized, intType, PropertyInfo.Kind.PROPERTY,
                        Map.of(PropertyInfo.Role.GET, getValue), null, null)).commit();

        // public class Box : ISized { int ISized.Size() => 0; int ISized.Value => 1; public int Count() => 2; }
        TypeInfo box = r.newTypeInfo(cu, "Box");
        MethodInfo explicitSize = method(r, box, "Size", 0, size);
        MethodInfo explicitValue = method(r, box, "get_Value", 1, getValue);
        MethodInfo count = method(r, box, "Count", 2, null);
        box.builder().setTypeNature(r.typeNatureClass()).setParentClass(r.objectParameterizedType())
                .addInterfaceImplemented(sized.asSimpleParameterizedType())
                .setAccess(r.accessPublic()).addTypeModifier(r.typeModifierPublic())
                .addMethod(explicitSize).addMethod(explicitValue).addMethod(count)
                .addProperty(r.newPropertyInfo("Value", box, intType, PropertyInfo.Kind.PROPERTY,
                        Map.of(PropertyInfo.Role.GET, explicitValue), null, null)).commit();
        cu.setTypes(List.of(sized, box));

        String csharp = translate("box", List.of(sized, box));
        contains(csharp, "int ISized.Size() => 0;");
        contains(csharp, "int ISized.Value => 1;");
        contains(csharp, "public int Count() => 2;");
        assertFalse(csharp.contains("public int Size"), csharp);
    }

    private static MethodInfo abstractMethod(Runtime r, TypeInfo owner, String name) {
        MethodInfo m = r.newMethod(owner, name, r.methodTypeAbstractMethod());
        m.builder().setReturnType(r.intParameterizedType()).setAccess(r.accessPublic())
                .addMethodModifier(r.methodModifierAbstract()).setMethodBody(r.emptyBlock()).commitParameters().commit();
        return m;
    }

    private static MethodInfo method(Runtime r, TypeInfo owner, String name, int value, MethodInfo implemented) {
        MethodInfo m = r.newMethod(owner, name, r.methodTypeMethod());
        MethodInfo.Builder b = m.builder().setReturnType(r.intParameterizedType()).setAccess(r.accessPublic())
                .addMethodModifier(r.methodModifierPublic())
                .setMethodBody(r.newBlockBuilder().addStatement(r.newReturnBuilder().setExpression(r.newInt(value))
                        .build()).build());
        if (implemented != null) b.setExplicitlyImplements(implemented).addOverrides(List.of(implemented));
        b.commitParameters().commit();
        return m;
    }
}
