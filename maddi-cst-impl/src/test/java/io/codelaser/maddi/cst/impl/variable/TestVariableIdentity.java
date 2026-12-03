package io.codelaser.maddi.cst.impl.variable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.Variable;
import io.codelaser.maddi.cst.impl.runtime.RuntimeImpl;

public class TestVariableIdentity {
    private final Runtime r = new RuntimeImpl();

    @DisplayName("field references and array elements whose chain holds an identity compare by it, not by name")
    @Test
    public void test() {
        TypeInfo t = r.newTypeInfo(r.stringTypeInfo(), "X");
        ParameterizedType ints = r.intParameterizedType().copyWithArrays(1);
        FieldInfo f1 = r.newFieldInfo("f", false, ints, t);
        FieldInfo f2 = r.newFieldInfo("f", false, ints, t);
        Expression x = r.newVariableExpression(r.newLocalVariable("x", t.asParameterizedType()));

        // no identities: by name
        assertEquals(r.newFieldReference(f1, x, ints), r.newFieldReference(f2, x, ints));

        FieldInfo g1 = r.newFieldInfo("g", false, ints, t);
        FieldInfo g2 = r.newFieldInfo("g", false, ints, t);
        FieldInfo g1b = r.newFieldInfo("g", false, ints, t);
        g1.setIdentity(1);
        g2.setIdentity(2);
        g1b.setIdentity(1);
        Variable xg1 = r.newFieldReference(g1, x, ints);
        Variable xg2 = r.newFieldReference(g2, x, ints);
        Variable xg1b = r.newFieldReference(g1b, x, ints);
        assertEquals(xg1.fullyQualifiedName(), xg2.fullyQualifiedName(), "one name");
        assertNotEquals(xg1, xg2, "two things");
        assertEquals(xg1, xg1b);
        assertEquals(xg1.hashCode(), xg1b.hashCode());

        // through a scope that holds an identity
        FieldInfo h = r.newFieldInfo("h", false, r.intParameterizedType(), t);
        Variable xg1h = r.newFieldReference(h, r.newVariableExpression(xg1), r.intParameterizedType());
        Variable xg2h = r.newFieldReference(h, r.newVariableExpression(xg2), r.intParameterizedType());
        Variable xg1bh = r.newFieldReference(h, r.newVariableExpression(xg1b), r.intParameterizedType());
        assertNotEquals(xg1h, xg2h);
        assertEquals(xg1h, xg1bh);
        assertEquals(xg1h.hashCode(), xg1bh.hashCode());

        // array elements
        Variable e1 = r.newDependentVariable(r.newVariableExpression(xg1), r.newInt(0));
        Variable e2 = r.newDependentVariable(r.newVariableExpression(xg2), r.newInt(0));
        Variable e1b = r.newDependentVariable(r.newVariableExpression(xg1b), r.newInt(0));
        assertNotEquals(e1, e2);
        assertEquals(e1, e1b);
        assertEquals(e1.hashCode(), e1b.hashCode());
    }
}
