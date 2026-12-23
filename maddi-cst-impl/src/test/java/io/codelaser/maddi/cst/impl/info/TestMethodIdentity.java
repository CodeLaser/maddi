package io.codelaser.maddi.cst.impl.info;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.info.InfoOrder;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.impl.runtime.RuntimeImpl;

/** Two constructors of one erased signature, told apart by the identity a front end gives them (CodeLaser/maddi#281). */
public class TestMethodIdentity {
    private final Runtime r = new RuntimeImpl();

    /** {@code Guard(int x)} and {@code Guard(int y)}, as a front end parses them. */
    private TypeInfo guard(boolean withIdentity) {
        CompilationUnit cu = r.newCompilationUnitBuilder().setPackageName("a.b").build();
        TypeInfo guard = r.newTypeInfo(cu, "Guard");
        guard.builder().setTypeNature(r.typeNatureClass()).setParentClass(r.objectParameterizedType())
                .setAccess(r.accessPublic());
        for (String name : List.of("x", "y")) {
            MethodInfo constructor = r.newConstructor(guard);
            if (withIdentity) constructor.setIdentity("sets " + name);
            constructor.builder().addParameter(name, r.intParameterizedType());
            constructor.builder().setReturnType(r.parameterizedTypeReturnTypeOfConstructor())
                    .setMethodBody(r.emptyBlock()).setAccess(r.accessPublic()).commitParameters().commit();
            guard.builder().addConstructor(constructor);
        }
        guard.builder().commit();
        cu.setTypes(List.of(guard));
        return guard;
    }

    private static String parameter(MethodInfo methodInfo) {
        return methodInfo.parameters().getFirst().name();
    }

    @DisplayName("an identity decides equality and hash; without one, equality is by name")
    @Test
    public void equality() {
        List<MethodInfo> plain = guard(false).constructors();
        assertEquals(plain.get(0), plain.get(1), "by name");

        List<MethodInfo> constructors = guard(true).constructors();
        MethodInfo x = constructors.get(0);
        MethodInfo y = constructors.get(1);
        assertNotEquals(x, y);
        assertEquals(2, new HashSet<>(constructors).size());
        assertNotEquals(x, plain.get(0), "one side without an identity");
        assertNotEquals(plain.get(0), x);
        ParameterInfo px = x.parameters().getFirst();
        assertNotEquals(px, y.parameters().getFirst(), "a parameter follows its method");

        MethodInfo again = guard(true).constructors().get(0);
        assertEquals(x, again);
        assertEquals(x.hashCode(), again.hashCode());
        x.setIdentity("sets x");
        assertThrows(IllegalStateException.class, () -> x.setIdentity("sets y"));
    }

    @DisplayName("rewiring keeps the two apart, and each copy equals its original")
    @Test
    public void rewire() {
        TypeInfo guard = guard(true);
        TypeInfo copy = new InfoMapImpl(Set.of(guard)).rewireAll().iterator().next();
        assertNotSame(guard, copy);
        assertEquals(List.of("x", "y"), copy.constructors().stream().map(TestMethodIdentity::parameter).toList());
        assertEquals(guard.constructors(), copy.constructors());
    }

    @DisplayName("after a re-parse, each old constructor finds its own new one")
    @Test
    public void reparse() {
        TypeInfo old = guard(true);
        TypeInfo fresh = guard(true);
        InfoMapImpl map = new InfoMapImpl(Set.of(), Set.of(fresh));
        for (int i = 0; i < 2; i++) {
            assertSame(fresh.constructors().get(i), map.methodInfo(old.constructors().get(i)));
        }
    }

    @DisplayName("a copy of the method carries the identity")
    @Test
    public void copies() {
        MethodInfo x = guard(true).constructors().getFirst();
        assertEquals("sets x", x.withSynthetic(true).identity());
        assertEquals("sets x", x.withMethodType(r.methodTypeCompactConstructor()).identity());
        MethodInfo otherBody = x.withMethodBody(r.newBlockBuilder().addStatement(r.newEmptyStatementBuilder().build()).build());
        assertNotSame(x, otherBody);
        assertEquals(x, otherBody);
    }

    @DisplayName("methods of one name are ordered by their place in the type")
    @Test
    public void order() {
        TypeInfo guard = guard(true);
        MethodInfo x = guard.constructors().get(0);
        MethodInfo y = guard.constructors().get(1);
        assertTrue(InfoOrder.INSTANCE.compare(x, y) < 0);
        assertTrue(InfoOrder.INSTANCE.compare(y, x) > 0);
        assertEquals(0, InfoOrder.INSTANCE.compare(x, x));
        assertTrue(InfoOrder.INSTANCE.compare(guard, x) < 0, "by name");
    }
}
