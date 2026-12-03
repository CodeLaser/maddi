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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.PropertyInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.statement.Statement;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.Variable;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * The CST's declared properties ({@link PropertyInfo}, maddi#239), which a C# front end builds and Java cannot write:
 * the CST is built by hand. A computed property, an auto-property with a narrower setter and an initializer, an
 * indexer and a field-like event print as C#'s, their accessors and backing fields as no members of their own, and
 * calls of the accessors as property access, element access, assignment and {@code +=}.
 */
public class TestJavaToCSharpProperties extends CommonJavaToCSharp {

    private Runtime r;
    private TypeInfo bag;

    @Test
    public void declared() {
        r = javaInspector.runtime();
        CompilationUnit cu = r.newCompilationUnitBuilder().setPackageName("com.example")
                .setSourceSet(new SourceSetImpl.Builder().setName("properties").setUri(URI.create("file:/")).build())
                .setURI(URI.create("file:/com/example/Bag.cs")).build();
        bag = r.newTypeInfo(cu, "Bag");
        bag.builder().setTypeNature(r.typeNatureClass()).setParentClass(r.objectParameterizedType())
                .setAccess(r.accessPublic());
        ParameterizedType intType = r.intParameterizedType();
        ParameterizedType string = r.stringParameterizedType();
        ParameterizedType runnable = r.getFullyQualified("java.lang.Runnable", true).asSimpleParameterizedType();

        FieldInfo count = field("count", intType, r.newEmptyExpression());
        FieldInfo label = field("<Label>k__BackingField", string, r.newStringConstant("none"));
        FieldInfo changed = field("Changed", runnable, r.newEmptyExpression());

        MethodInfo getCount = method("get_Count", intType, true, List.of(), ps -> returns(read(count)));
        MethodInfo getLabel = method("get_Label", string, true, List.of(), ps -> returns(read(label)));
        MethodInfo setLabel = method("set_Label", r.voidParameterizedType(), false, List.of(string),
                ps -> assign(label, read(ps.getFirst())));
        MethodInfo getItem = method("get_Item", intType, true, List.of(intType),
                ps -> returns(r.newBinaryOperatorBuilder().setOperator(r.plusOperatorInt())
                        .setLhs(read(ps.getFirst())).setRhs(read(count)).setPrecedence(r.precedenceAdditive())
                        .setParameterizedType(intType).build()));
        MethodInfo setItem = method("set_Item", r.voidParameterizedType(), true, List.of(intType, intType),
                ps -> assign(count, read(ps.get(1))));
        MethodInfo addChanged = method("add_Changed", r.voidParameterizedType(), true, List.of(runnable),
                ps -> assign(changed, read(ps.getFirst())));
        MethodInfo removeChanged = method("remove_Changed", r.voidParameterizedType(), true, List.of(runnable),
                ps -> assign(changed, r.nullConstant()));
        // void Use(Bag other) { count = other.Count + other[1]; other[2] = count; Label = "x"; other.Changed += Changed; }
        method("Use", r.voidParameterizedType(), true, List.of(bag.asSimpleParameterizedType()), ps -> {
            Expression other = read(ps.getFirst());
            return List.of(
                    assign(count, r.newBinaryOperatorBuilder().setOperator(r.plusOperatorInt())
                            .setLhs(call(other, getCount)).setRhs(call(other, getItem, r.newInt(1)))
                            .setPrecedence(r.precedenceAdditive()).setParameterizedType(intType).build()).getFirst(),
                    statement(call(other, setItem, r.newInt(2), read(count))),
                    statement(call(null, setLabel, r.newStringConstant("x"))),
                    statement(call(other, addChanged, read(changed))));
        });

        property("Count", intType, PropertyInfo.Kind.PROPERTY, null, PropertyInfo.Role.GET, getCount);
        property("Label", string, PropertyInfo.Kind.PROPERTY, label, PropertyInfo.Role.GET, getLabel,
                PropertyInfo.Role.SET, setLabel);
        property("Item", intType, PropertyInfo.Kind.INDEXER, null, PropertyInfo.Role.GET, getItem,
                PropertyInfo.Role.SET, setItem);
        property("Changed", runnable, PropertyInfo.Kind.EVENT, changed, PropertyInfo.Role.ADD, addChanged,
                PropertyInfo.Role.REMOVE, removeChanged);
        bag.builder().commit();
        cu.setTypes(List.of(bag));

        String csharp = translate("bag", List.of(bag));
        contains(csharp, "public int Count => count;");
        contains(csharp, "public string Label { get; private set; } = \"none\";");
        contains(csharp, "public int this[int index] { get => index + count; set { count = value; } }");
        contains(csharp, "public event Action Changed;");
        contains(csharp, "count = other.Count + other[1];");
        contains(csharp, "other[2] = count;");
        contains(csharp, "Label = \"x\";");
        contains(csharp, "other.Changed += Changed;");
        assertFalse(csharp.contains("get_") || csharp.contains("set_") || csharp.contains("add_")
                    || csharp.contains("k__BackingField"), csharp);
    }

    @Test
    public void abstractEvent() {
        // interface INotify { event Action Changed; }: abstract add and remove, which C# writes as event T Name;
        r = javaInspector.runtime();
        CompilationUnit cu = r.newCompilationUnitBuilder().setPackageName("com.example")
                .setSourceSet(new SourceSetImpl.Builder().setName("properties").setUri(URI.create("file:/")).build())
                .setURI(URI.create("file:/com/example/INotify.cs")).build();
        bag = r.newTypeInfo(cu, "INotify");
        bag.builder().setTypeNature(r.typeNatureInterface()).setParentClass(r.objectParameterizedType())
                .setAccess(r.accessPublic()).addTypeModifier(r.typeModifierPublic());
        ParameterizedType runnable = r.getFullyQualified("java.lang.Runnable", true).asSimpleParameterizedType();
        Map<PropertyInfo.Role, MethodInfo> accessors = new LinkedHashMap<>();
        for (PropertyInfo.Role role : List.of(PropertyInfo.Role.ADD, PropertyInfo.Role.REMOVE)) {
            MethodInfo m = r.newMethod(bag, role.name().toLowerCase() + "_Changed", r.methodTypeAbstractMethod());
            m.builder().addParameter("value", runnable).builder().commit();
            m.builder().setReturnType(r.voidParameterizedType()).setAccess(r.accessPublic())
                    .addMethodModifier(r.methodModifierAbstract()).setMethodBody(r.emptyBlock()).commitParameters().commit();
            bag.builder().addMethod(m);
            accessors.put(role, m);
        }
        bag.builder().addProperty(r.newPropertyInfo("Changed", bag, runnable, PropertyInfo.Kind.EVENT, accessors,
                null, null));
        bag.builder().commit();
        cu.setTypes(List.of(bag));
        String csharp = translate("inotify", List.of(bag));
        contains(csharp, "event Action Changed;");
        assertFalse(csharp.contains("add;"), csharp);
    }

    private FieldInfo field(String name, ParameterizedType type, Expression initializer) {
        FieldInfo f = r.newFieldInfo(name, false, type, bag);
        f.builder().addFieldModifier(r.fieldModifierPrivate()).setAccess(r.accessPrivate()).setInitializer(initializer)
                .commit();
        bag.builder().addField(f);
        return f;
    }

    private static final List<String> PARAMETER_NAMES = List.of("index", "value");

    private MethodInfo method(String name, ParameterizedType returnType, boolean isPublic,
                              List<ParameterizedType> parameterTypes, Function<List<ParameterInfo>, List<Statement>> body) {
        MethodInfo m = r.newMethod(bag, name, r.methodTypeMethod());
        MethodInfo.Builder b = m.builder();
        List<ParameterInfo> ps = new java.util.ArrayList<>();
        for (int i = 0; i < parameterTypes.size(); i++) {
            String pn = name.startsWith("Use") ? "other" : parameterTypes.size() == 2 ? PARAMETER_NAMES.get(i)
                    : name.startsWith("get_") ? "index" : "value";
            ParameterInfo p = b.addParameter(pn, parameterTypes.get(i));
            p.builder().commit();
            ps.add(p);
        }
        var block = r.newBlockBuilder();
        body.apply(ps).forEach(block::addStatement);
        b.setReturnType(returnType).setAccess(isPublic ? r.accessPublic() : r.accessPrivate())
                .addMethodModifier(isPublic ? r.methodModifierPublic() : r.methodModifierPrivate())
                .setMethodBody(block.build()).commitParameters().commit();
        bag.builder().addMethod(m);
        return m;
    }

    private void property(String name, ParameterizedType type, PropertyInfo.Kind kind, FieldInfo backing,
                          Object... roleAccessor) {
        Map<PropertyInfo.Role, MethodInfo> accessors = new LinkedHashMap<>();
        for (int i = 0; i < roleAccessor.length; i += 2) {
            accessors.put((PropertyInfo.Role) roleAccessor[i], (MethodInfo) roleAccessor[i + 1]);
        }
        bag.builder().addProperty(r.newPropertyInfo(name, bag, type, kind, accessors, backing, null));
    }

    private Expression read(FieldInfo f) {
        return r.newVariableExpression(r.newFieldReference(f));
    }

    private Expression read(Variable v) {
        return r.newVariableExpression(v);
    }

    private List<Statement> returns(Expression e) {
        return List.of(r.newReturnBuilder().setExpression(e).build());
    }

    private List<Statement> assign(FieldInfo f, Expression value) {
        return List.of(statement(r.newAssignmentBuilder().setTarget(r.newVariableExpression(r.newFieldReference(f))).setValue(value).build()));
    }

    private Statement statement(Expression e) {
        return r.newExpressionAsStatementBuilder().setExpression(e).build();
    }

    private Expression call(Expression object, MethodInfo m, Expression... args) {
        boolean implicit = object == null;
        Expression o = implicit ? r.newVariableExpression(r.newThis(bag.asSimpleParameterizedType())) : object;
        return r.newMethodCallBuilder().setObject(o).setObjectIsImplicit(implicit).setMethodInfo(m)
                .setParameterExpressions(List.of(args)).setConcreteReturnType(m.returnType()).build();
    }
}
