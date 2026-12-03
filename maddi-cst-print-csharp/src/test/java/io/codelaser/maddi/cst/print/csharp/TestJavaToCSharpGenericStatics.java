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
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.info.TypeParameter;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * A static member of a generic class whose signature names the class's type parameter, which C# has once per closed
 * type and Java not at all (a C# front end's CST, built by hand): it stays in its class, where the companion class
 * that takes Java's statics has no T. A static member without T still goes to the companion.
 */
public class TestJavaToCSharpGenericStatics extends CommonJavaToCSharp {

    @Test
    public void perParameterization() {
        Runtime r = javaInspector.runtime();
        CompilationUnit cu = r.newCompilationUnitBuilder().setPackageName("com.example")
                .setSourceSet(new SourceSetImpl.Builder().setName("generic").setUri(URI.create("file:/")).build())
                .setURI(URI.create("file:/com/example/Holder.cs")).build();
        TypeInfo holder = r.newTypeInfo(cu, "Holder");
        TypeParameter t = r.newTypeParameter(0, "T", holder);
        t.builder().setTypeBounds(List.of()).commit();
        ParameterizedType tType = r.newParameterizedType(t, 0, null);
        holder.builder().setTypeNature(r.typeNatureClass()).setParentClass(r.objectParameterizedType())
                .setAccess(r.accessPublic()).addTypeModifier(r.typeModifierPublic()).addOrSetTypeParameter(t);

        // static T last; static int count;
        FieldInfo last = field(r, holder, "last", tType);
        FieldInfo count = field(r, holder, "count", r.intParameterizedType());
        // public static T Keep(T t) { last = t; return t; }
        MethodInfo keep = r.newMethod(holder, "Keep", r.methodTypeStaticMethod());
        ParameterInfo p = keep.builder().addParameter("t", tType);
        p.builder().commit();
        keep.builder().setReturnType(tType).setAccess(r.accessPublic()).addMethodModifier(r.methodModifierPublic())
                .addMethodModifier(r.methodModifierStatic())
                .setMethodBody(r.newBlockBuilder()
                        .addStatement(r.newExpressionAsStatementBuilder().setExpression(r.newAssignmentBuilder()
                                .setTarget(r.newVariableExpression(r.newFieldReference(last)))
                                .setValue(r.newVariableExpression(p)).build()).build())
                        .addStatement(r.newReturnBuilder().setExpression(r.newVariableExpression(p)).build())
                        .build()).commitParameters().commit();
        // public int Count() { return count; }
        MethodInfo countOf = r.newMethod(holder, "Count", r.methodTypeMethod());
        countOf.builder().setReturnType(r.intParameterizedType()).setAccess(r.accessPublic())
                .addMethodModifier(r.methodModifierPublic())
                .setMethodBody(r.newBlockBuilder().addStatement(r.newReturnBuilder()
                        .setExpression(r.newVariableExpression(r.newFieldReference(count))).build()).build())
                .commitParameters().commit();
        holder.builder().addMethod(keep).addMethod(countOf).commit();
        cu.setTypes(List.of(holder));

        String csharp = translate("holder", List.of(holder));
        contains(csharp, "public static T Keep(T t) {");
        contains(csharp, "private static T last;");
    }

    private static FieldInfo field(Runtime r, TypeInfo owner, String name, ParameterizedType type) {
        FieldInfo f = r.newFieldInfo(name, true, type, owner);
        f.builder().addFieldModifier(r.fieldModifierPrivate()).addFieldModifier(r.fieldModifierStatic())
                .setAccess(r.accessPrivate()).setInitializer(r.newEmptyExpression()).commit();
        owner.builder().addField(f);
        return f;
    }
}
