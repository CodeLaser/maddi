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

package io.codelaser.maddi.cst.api.info;

/**
 * The operator a method declares ({@link MethodInfo#overloadedOperator()}, CodeLaser/maddi#239): C#'s
 * {@code public static Money operator +(Money a, Money b)}, Kotlin's {@code operator fun plus(other: Money)}. The
 * method stays an ordinary method, and a use of the operator an ordinary call of it: the analysis sees a
 * {@code MethodCall}, as for any method; a printer for a language with the operator writes the call as the operator.
 * <p>
 * Language-neutral: a front end maps its language's operators onto these, and a printer back. The operands are the
 * method's parameters, the receiver first where the language has an instance method (Kotlin); a static method's
 * (C#) are all parameters. An indexer is no operator here: it is a {@link PropertyInfo} of kind INDEXER.
 */
public enum OverloadedOperator {
    // unary
    UNARY_PLUS("+", 1),
    NEGATE("-", 1),
    NOT("!", 1),
    COMPLEMENT("~", 1),
    INCREMENT("++", 1),
    DECREMENT("--", 1),
    /** C#'s {@code operator true}, which a condition calls: no symbol of its own in an expression. */
    TRUE("true", 1),
    FALSE("false", 1),

    // binary
    PLUS("+", 2),
    MINUS("-", 2),
    MULTIPLY("*", 2),
    DIVIDE("/", 2),
    REMAINDER("%", 2),
    AND("&", 2),
    OR("|", 2),
    XOR("^", 2),
    LEFT_SHIFT("<<", 2),
    RIGHT_SHIFT(">>", 2),
    UNSIGNED_RIGHT_SHIFT(">>>", 2),
    EQUALS("==", 2),
    NOT_EQUALS("!=", 2),
    LESS("<", 2),
    GREATER(">", 2),
    LESS_EQUALS("<=", 2),
    GREATER_EQUALS(">=", 2),

    // conversions: the one operand converted to the method's return type
    /** A conversion the language applies where the types require it: C#'s {@code implicit operator}. */
    IMPLICIT_CONVERSION("implicit", 1),
    /** A conversion a cast asks for: C#'s {@code explicit operator}. */
    EXPLICIT_CONVERSION("explicit", 1),

    // Kotlin's operators without a C# counterpart
    /** {@code f(x)} calling {@code f.invoke(x)}. */
    INVOKE("()", -1),
    /** {@code x in c} calling {@code c.contains(x)}. */
    CONTAINS("in", 2),
    /** {@code a..b} calling {@code a.rangeTo(b)}. */
    RANGE_TO("..", 2),
    /** {@code a < b} and the other comparisons calling {@code a.compareTo(b)}. */
    COMPARE_TO("compareTo", 2);

    private final String symbol;
    private final int arity;

    OverloadedOperator(String symbol, int arity) {
        this.symbol = symbol;
        this.arity = arity;
    }

    /** The operator as most languages write it: {@code +}, {@code ==}; a keyword for the conversions. */
    public String symbol() {
        return symbol;
    }

    /** The number of operands, the receiver included where there is one; -1 for any number. */
    public int arity() {
        return arity;
    }

    public boolean isUnary() {
        return arity == 1 && !isConversion();
    }

    public boolean isBinary() {
        return arity == 2;
    }

    public boolean isConversion() {
        return this == IMPLICIT_CONVERSION || this == EXPLICIT_CONVERSION;
    }
}
