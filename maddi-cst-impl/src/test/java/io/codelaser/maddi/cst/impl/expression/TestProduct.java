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

package io.codelaser.maddi.cst.impl.expression;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.expression.Expression;

// i and k are ints, l, m and n doubles: a product of ints in a sum of doubles is computed as a double (maddi#273)
public class TestProduct extends CommonTest {

    @Test
    public void test0() {
        Expression klm = r.product(k, r.sum(l, m));
        assertEquals("k*l+k*m", klm.toString());
        Expression kml = r.product(k, r.sum(m, l));
        assertEquals("k*l+k*m", kml.toString());
        Expression ml2 = r.product(r.sum(m, l), r.newInt(2));
        assertEquals("2*l+2*m", ml2.toString());
    }

    @Test
    public void test1() {
        Expression s1 = r.sum(r.product(k, l), i);
        assertEquals("i+k*l", s1.toString());
        Expression p1 = r.product(n, m);
        assertEquals("m*n", p1.toString());

        Expression s2 = r.sum(k, r.newInt(2));
        assertEquals("2+k", s2.toString());

        Expression all = r.sum(r.sum(s1, s2), p1);
        assertEquals("2+k*l+i+k+m*n", all.toString());
        Expression product = r.product(all, all);
        assertEquals(145, product.complexity());
        assertEquals("4+4*(double)i+(double)i*i+4*(double)k+(double)k*k+2*(double)i*k+4*(k*l)+k*l*k*l+2*(k*(k*l))"
                     + "+4*m*n+m*n*m*n+2*(i*(k*l))+2*(i*m*n)+2*(k*m*n)+2*k*l*m*n",
                product.toString());
    }

    @Test
    public void test2() {
        Expression all = r.sum(r.sum(r.sum(r.product(k, l), i), r.sum(k, r.newInt(2))), m);
        assertEquals("2+m+i+k+k*l", all.toString());
        Expression product = r.product(all, all);
        assertEquals(127, product.complexity());
        assertEquals("4+4*(double)i+(double)i*i+4*(double)k+(double)k*k+4*m+m*m+2*(double)i*k+2*(i*m)+4*(k*l)+k*l*k*l"
                     + "+2*(k*(k*l))+2*(k*m)+2*(i*(k*l))+2*m*k*l",
                product.toString());
    }

    @Test
    public void test3() {
        assertEquals("Type Double", dd.variable().parameterizedType().toString());
        Expression times100 = r.product(dd, r.newInt(100));
        assertEquals("100*dd", times100.toString());
        assertEquals("Type double", times100.parameterizedType().toString());
    }
}
