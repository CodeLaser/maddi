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

package io.codelaser.maddi.cst.impl.output;

import java.util.regex.Pattern;

import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.output.FormattingOptions;
import io.codelaser.maddi.cst.api.output.TypeNameRequired;
import io.codelaser.maddi.cst.api.output.element.TypeName;
import io.codelaser.maddi.util.StringUtil;

public record TypeNameImpl(String simpleName,
                           String fullyQualifiedName,
                           String descriptor,
                           String fromPrimaryTypeDownwards,
                           TypeNameRequired required,
                           boolean annotation) implements TypeName {

    public enum Required implements TypeNameRequired {
        DOLLARIZED_FQN, // com.foo.Bar$Bar2
        FQN, // com.foo.Bar.Bar2, but without the package for java.lang: String, Thread.State
        FQN_ALSO_JAVA_LANG, // java.lang.Class, where Class alone is another type
        DESCRIPTOR, // source_set::com.foo.Bar.Bar2
        QUALIFIED_FROM_PRIMARY_TYPE, // Bar.Bar2
        QUALIFIED_FROM_PRIMARY_TYPE_FOLLOW_EXISTING, // when detailed sources matter
        SIMPLE // Bar2
    }

    // for tests
    public TypeNameImpl(String simpleName) {
        this(simpleName, simpleName, simpleName, simpleName, Required.SIMPLE, false);
    }

    public TypeNameImpl {
        assert simpleName != null;
        assert fullyQualifiedName != null;
        assert fromPrimaryTypeDownwards != null;
        assert required != null;
    }

    public static TypeName typeName(TypeInfo typeInfo, TypeNameRequired requiresQualifier, boolean annotation) {
        String simpleName = typeInfo.simpleName();
        String fromPrimaryTypeDownwards = typeInfo.isPrimaryType() ? simpleName : typeInfo.fromPrimaryTypeDownwards();
        // only the package of java.lang.Thread.State can go: State alone is not in scope
        String fqn = typeInfo.doesNotRequirePackage() && requiresQualifier != Required.FQN_ALSO_JAVA_LANG
                ? fromPrimaryTypeDownwards : typeInfo.fullyQualifiedName();
        boolean source = requiresQualifier == Required.QUALIFIED_FROM_PRIMARY_TYPE
                         || requiresQualifier == Required.QUALIFIED_FROM_PRIMARY_TYPE_FOLLOW_EXISTING;
        String downwards = source && !typeInfo.isPrimaryType() ? asWrittenInSource(typeInfo) : fromPrimaryTypeDownwards;
        return new TypeNameImpl(simpleName, fqn, typeInfo.descriptor(), downwards, requiresQualifier, annotation);
    }

    /**
     * From the primary type downwards, except below a class that cannot be named from outside: a type nested in an
     * anonymous class starts after it ('Inner.Deep', not 'A.$0.Inner.Deep'), one nested in a local class starts with
     * that class ('Local.Inner', not 'A.Local.Inner').
     */
    private static String asWrittenInSource(TypeInfo typeInfo) {
        String name = typeInfo.simpleName();
        TypeInfo t = typeInfo;
        while (t.enclosingMethod() == null && t.compilationUnitOrEnclosingType().isRight()) {
            t = t.compilationUnitOrEnclosingType().getRight();
            if (ANONYMOUS.matcher(t.simpleName()).matches()) break;
            name = t.simpleName() + "." + name;
        }
        return name;
    }

    // the name maddi gives an anonymous class; '$range' is a name a source may use
    private static final Pattern ANONYMOUS = Pattern.compile("\\$\\d+");

    @Override
    public String minimal() {
        String addAnnotation = annotation ? "@" : "";
        return addAnnotation + switch ((Required) required) {
            case SIMPLE -> simpleName;
            case FQN, FQN_ALSO_JAVA_LANG -> fullyQualifiedName;
            case DESCRIPTOR -> descriptor;
            case QUALIFIED_FROM_PRIMARY_TYPE, QUALIFIED_FROM_PRIMARY_TYPE_FOLLOW_EXISTING -> fromPrimaryTypeDownwards;
            case DOLLARIZED_FQN ->
                    fullyQualifiedName.substring(0, fullyQualifiedName.length() - fromPrimaryTypeDownwards.length())
                    + fromPrimaryTypeDownwards.replace(".", "$");
        };
    }

    @Override
    public int length(FormattingOptions options) {
        return minimal().length();
    }

    @Override
    public String write(FormattingOptions options) {
        return minimal();
    }

    @Override
    public String generateJavaForDebugging() {
        return ".add(new TypeNameImpl(" + StringUtil.quote(simpleName) + "))";
    }
}
