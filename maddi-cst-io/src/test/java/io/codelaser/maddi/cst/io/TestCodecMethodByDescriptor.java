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

package io.codelaser.maddi.cst.io;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Comparator;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.analysis.Codec;
import io.codelaser.maddi.cst.api.info.Info;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.type.ParameterizedType;

/**
 * A method token carries the erased parameter types, {@code Mname(index,p1,p2)}, because for an OVERLOADED name a
 * stale index leaves nothing else to go on — the name does not discriminate, and picking either overload would be a
 * guess. The archive hit this for real: a Kotlin stdlib contract for {@code mapOf} was dropped with "ambiguous
 * method 'mapOf' (2 overloads) with a stale index", the encoder having seen a multifile part class's method list
 * and the decoder the Kotlin front end's.
 * <p>
 * The parameter types are OPTIONAL in the token, so every archive written before they existed — the 27 JDK files
 * among them — decodes exactly as it did.
 */
public class TestCodecMethodByDescriptor extends CommonTest {

    /** A second `max`, of one argument: now the name alone cannot say which is meant. */
    private MethodInfo pushOverloadedType() {
        MethodInfo other = runtime.newMethod(sub, "max", runtime.methodTypeAbstractMethod());
        ParameterInfo p = other.builder().addParameter("p0", runtime.stringParameterizedType());
        p.builder().commit();
        sub.builder().addMethod(other);
        context.push(typeInfo);
        context.push(sub);
        return other;
    }

    private Info decode(String token) {
        return codec.decodeInfoInContext(context, makeD("\"" + token + "\""));
    }

    @DisplayName("an overload is resolved by its parameter types, whatever the index says")
    @Test
    public void testOverloadResolvedByDescriptor() {
        MethodInfo other = pushOverloadedType();
        // both indices deliberately wrong: only the types can tell these apart
        assertSame(max, decode("Mmax(99,int,int)"));
        assertSame(other, decode("Mmax(99,java.lang.String)"));
    }

    /**
     * The shape that bit the JDK hints: a new JDK inserts a method, every later member's index shifts by one, and a
     * stale index then lands IN RANGE on the neighbouring overload of the same name. Measured 2026-09-23: loading the
     * JDK-26 hints on JDK 27 (which adds {@code String.encodedLength}) resolved 38 method tokens to the wrong
     * overload, two of them with different data ({@code String.getBytes}). The name-only fast path accepted them.
     */
    @DisplayName("a stale index landing on a same-named overload is overruled by the parameter types")
    @Test
    public void testStaleIndexOnNeighbouringOverload() {
        MethodInfo other = pushOverloadedType();
        List<MethodInfo> sorted = sub.methods().stream()
                .sorted(Comparator.comparing(MethodInfo::fullyQualifiedName)).toList();
        int indexOfMax = sorted.indexOf(max);
        int indexOfOther = sorted.indexOf(other);
        // premise: each index, taken alone, points at a real method named 'max'
        assertSame(max, decode("Mmax(" + indexOfMax + ",int,int)"));
        assertSame(other, decode("Mmax(" + indexOfOther + ",java.lang.String)"));
        // the swap: each token's index points at the OTHER overload
        assertSame(max, decode("Mmax(" + indexOfOther + ",int,int)"));
        assertSame(other, decode("Mmax(" + indexOfMax + ",java.lang.String)"));
    }

    /**
     * The encoder writes the parameter types whenever there are any ({@code CodecImpl.methodToken}), so a token
     * WITHOUT types is a zero-argument method. With a stale index on an overloaded name that is the only thing left to
     * go on -- on JDK 27 with the JDK-26 hints, {@code BigDecimal.abs()} and 112 other Guava-reachable tokens were
     * skipped as "ambiguous" and their hints lost.
     */
    @DisplayName("a type-less token with a stale index resolves to the zero-argument overload")
    @Test
    public void testZeroArgumentOverload() {
        MethodInfo noArgs = runtime.newMethod(sub, "max", runtime.methodTypeAbstractMethod());
        sub.builder().addMethod(noArgs);
        context.push(typeInfo);
        context.push(sub);
        List<MethodInfo> sorted = sub.methods().stream()
                .sorted(Comparator.comparing(MethodInfo::fullyQualifiedName)).toList();
        assertSame(noArgs, decode("Mmax(99)"));
        // the index lands on the two-argument overload: the missing types say it is the wrong one
        assertSame(noArgs, decode("Mmax(" + sorted.indexOf(max) + ")"));
        assertSame(max, decode("Mmax(" + sorted.indexOf(noArgs) + ",int,int)"));
    }

    /**
     * Constructors were resolved by index ALONE, without even the name check methods had: on JDK 27 with the JDK-26
     * hints, {@code BigDecimal}'s constructor tokens landed on neighbouring constructors ("BigDecimal.<init>(long)
     * has 1 parameters, looking for index 1") and their parameter hints were attached to the wrong one or dropped.
     */
    @DisplayName("a constructor token is resolved by its parameter types when its index is stale")
    @Test
    public void testConstructorStaleIndex() {
        MethodInfo ofString = runtime.newConstructor(typeInfo);
        ofString.builder().addParameter("s", runtime.stringParameterizedType()).builder().commit();
        ofString.builder().commit();
        MethodInfo ofTwoInts = runtime.newConstructor(typeInfo);
        ofTwoInts.builder().addParameter("a", runtime.intParameterizedType()).builder().commit();
        ofTwoInts.builder().addParameter("b", runtime.intParameterizedType()).builder().commit();
        ofTwoInts.builder().commit();
        typeInfo.builder().addConstructor(ofString).addConstructor(ofTwoInts);
        context.push(typeInfo);
        List<MethodInfo> sorted = typeInfo.constructors().stream()
                .sorted(Comparator.comparing(MethodInfo::fullyQualifiedName)).toList();
        int iString = sorted.indexOf(ofString);
        int iInts = sorted.indexOf(ofTwoInts);
        // premise
        assertSame(ofString, decode("C<init>(" + iString + ",java.lang.String)"));
        // the swap: each index points at the other constructor
        assertSame(ofString, decode("C<init>(" + iInts + ",java.lang.String)"));
        assertSame(ofTwoInts, decode("C<init>(" + iString + ",int,int)"));
        assertThrows(Codec.DecoderException.class, () -> decode("C<init>(0,double)"));
    }

    @DisplayName("a token written before parameter types existed still decodes")
    @Test
    public void testIndexOnlyTokenStillDecodes() {
        context.push(typeInfo);
        context.push(sub);
        assertSame(max, decode("Mmax(0)"));
    }

    @DisplayName("an overload whose parameter types match nothing is a clear DecoderException")
    @Test
    public void testNoSuchOverload() {
        pushOverloadedType();
        assertThrows(Codec.DecoderException.class, () -> decode("Mmax(99,double)"));
    }

    /**
     * Kotlin's stdlib has {@code minOrThrow(Iterable)} for Double, for Float and generic. The Kotlin front end's model of
     * the class has fewer methods than the class file, so every index is stale, and the parameter types gave the
     * contracts of all three to the first.
     */
    @DisplayName("methods of one name and one parameter list are told apart by their return type")
    @Test
    public void testReturnType() {
        MethodInfo ofDouble = pick(runtime.doubleParameterizedType());
        MethodInfo ofFloat = pick(runtime.floatParameterizedType());
        context.push(typeInfo);
        context.push(sub);
        List<MethodInfo> sorted = sub.methods().stream()
                .sorted(Comparator.comparing(MethodInfo::fullyQualifiedName)).toList();
        for (MethodInfo m : List.of(ofDouble, ofFloat)) {
            String token = codec.encodeInfoInContext(context, m, "" + sorted.indexOf(m)).toString();
            assertTrue(token.contains(",int:" + m.returnType().typeInfo().simpleName() + ")"), token);
        }
        assertSame(ofDouble, decode("Mpick(99,int:double)"));
        assertSame(ofFloat, decode("Mpick(99,int:float)"));
        // the index lands on the other one
        assertSame(ofFloat, decode("Mpick(" + sorted.indexOf(ofDouble) + ",int:float)"));
        // no such method here, and two that could be meant
        assertThrows(Codec.DecoderException.class, () -> decode("Mpick(99,int:long)"));
        // a token of before the return type was written: the first, as it was
        assertSame(sorted.get(Math.min(sorted.indexOf(ofDouble), sorted.indexOf(ofFloat))), decode("Mpick(99,int)"));
        // 'max' shares its parameter list with no other: no return type
        assertFalse(codec.encodeInfoInContext(context, max, "0").toString().contains(":"));
    }

    private MethodInfo pick(ParameterizedType returnType) {
        MethodInfo method = runtime.newMethod(sub, "pick", runtime.methodTypeAbstractMethod());
        method.builder().addParameter("p0", runtime.intParameterizedType()).builder().commit();
        method.builder().setReturnType(returnType);
        sub.builder().addMethod(method);
        return method;
    }
}
