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

package io.codelaser.maddi.inspection.integration.java.type;

import static org.junit.jupiter.api.Assertions.*;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.sql.SQLException;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.type.NullableState;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.impl.type.IsAssignableFrom2;
import io.codelaser.maddi.cst.impl.type.ParameterizedTypeImpl;
import io.codelaser.maddi.inspection.integration.java.CommonTest;

/**
 * The union type {@code A | B} of #258: normalization, identity, its common supertype for code that does not ask,
 * and assignability.
 */
public class TestUnionType extends CommonTest {

    private ParameterizedType type(Class<?> clazz) {
        return javaInspector.compiledTypesManager().type(clazz).asParameterizedType();
    }

    private boolean assignable(ParameterizedType to, ParameterizedType from) {
        return new IsAssignableFrom2(runtime).test(to, from);
    }

    @Test
    public void normalization() {
        ParameterizedType io = type(IOException.class);
        ParameterizedType sql = type(SQLException.class);
        ParameterizedType string = runtime.stringParameterizedType();

        ParameterizedType union = runtime.newUnionType(List.of(io, sql));
        assertTrue(union.isUnionType());
        assertEquals(List.of(io, sql), union.alternatives());
        assertFalse(union.isIntersectionType());

        // one alternative is that type; duplicates are dropped
        assertSame(io, runtime.newUnionType(List.of(io)));
        assertSame(io, runtime.newUnionType(List.of(io, io)));
        assertEquals(union, runtime.newUnionType(List.of(io, sql, io)));

        // nested unions are flattened
        ParameterizedType three = runtime.newUnionType(List.of(union, string));
        assertEquals(List.of(io, sql, string), three.alternatives());
        assertEquals(three, runtime.newUnionType(List.of(io, runtime.newUnionType(List.of(sql, string)))));

        // a null alternative is not an alternative: the union is nullable
        ParameterizedType nullType = ParameterizedTypeImpl.NULL_CONSTANT;
        ParameterizedType withNull = runtime.newUnionType(List.of(io, nullType, sql));
        assertEquals(List.of(io, sql), withNull.alternatives());
        assertEquals(NullableState.NULLABLE, withNull.nullable());
        ParameterizedType stringOrNull = runtime.newUnionType(List.of(string, nullType));
        assertFalse(stringOrNull.isUnionType());
        assertEquals(string.withNullable(NullableState.NULLABLE), stringOrNull);
        assertThrows(IllegalArgumentException.class, () -> runtime.newUnionType(List.of(nullType)));
    }

    @Test
    public void identity() {
        ParameterizedType io = type(IOException.class);
        ParameterizedType sql = type(SQLException.class);
        ParameterizedType union = runtime.newUnionType(List.of(io, sql));
        ParameterizedType reversed = runtime.newUnionType(List.of(sql, io));

        // the order of the alternatives is kept, and is not part of the identity
        assertEquals(List.of(sql, io), reversed.alternatives());
        assertEquals(union, reversed);
        assertEquals(union.hashCode(), reversed.hashCode());

        // a union is not its common supertype
        ParameterizedType exception = type(Exception.class);
        assertNotEquals(exception, union);
        assertNotEquals(union, exception);
    }

    @Test
    public void commonSupertype() {
        ParameterizedType io = type(IOException.class);
        ParameterizedType sql = type(SQLException.class);
        ParameterizedType union = runtime.newUnionType(List.of(io, sql));
        ParameterizedType exception = type(Exception.class);

        // what code that does not ask isUnionType() sees, as for a Java multi-catch variable
        assertEquals(exception.typeInfo(), union.typeInfo());
        assertEquals(exception.typeInfo(), union.bestTypeInfo());
        assertEquals(exception, union.erased());
        assertFalse(union.erased().isUnionType());
        assertEquals("Exception", union.simpleString());

        // the other copies keep the alternatives
        assertTrue(union.withNullable(NullableState.NONNULL).isUnionType());
        ParameterizedType array = union.copyWithOneMoreArray();
        assertTrue(array.isUnionType());
        assertEquals(union, array.copyWithOneFewerArrays());

        // the types of the alternatives are referenced, for the imports of a printer that writes them
        assertTrue(union.typesReferenced(Element.TypeReferenceNature.EXPLICIT,
                        null, null)
                .anyMatch(tr -> tr.typeInfo().equals(sql.typeInfo())));
    }

    @Test
    public void assignability() {
        ParameterizedType io = type(IOException.class);
        ParameterizedType fileNotFound = type(FileNotFoundException.class);
        ParameterizedType sql = type(SQLException.class);
        ParameterizedType exception = type(Exception.class);
        ParameterizedType runtimeException = type(RuntimeException.class);
        ParameterizedType union = runtime.newUnionType(List.of(io, sql));

        // a union accepts what any alternative accepts
        assertTrue(assignable(union, io));
        assertTrue(assignable(union, fileNotFound));
        assertTrue(assignable(union, sql));
        assertFalse(assignable(union, runtimeException)); // an Exception, as is the common supertype: not enough
        assertFalse(assignable(union, exception));
        assertTrue(assignable(union, ParameterizedTypeImpl.NULL_CONSTANT));

        // a union is assignable to a type when every alternative is
        assertTrue(assignable(exception, union));
        assertTrue(assignable(runtime.objectParameterizedType(), union));
        assertFalse(assignable(io, union));
        assertFalse(assignable(runtimeException, union));

        // union to union
        ParameterizedType wider = runtime.newUnionType(List.of(sql, io, runtimeException));
        assertTrue(assignable(wider, union));
        assertFalse(assignable(union, wider));
        assertTrue(assignable(union, runtime.newUnionType(List.of(fileNotFound, sql))));
    }
}
