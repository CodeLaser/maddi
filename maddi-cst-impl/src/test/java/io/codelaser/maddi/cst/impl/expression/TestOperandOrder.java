package io.codelaser.maddi.cst.impl.expression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.expression.*;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.DependentVariable;

/**
 * CodeLaser/maddi#257: the normal form of {@code &&} and {@code ||} does not move an operand that can throw in front of
 * the check that protects it.
 */
public class TestOperandOrder extends CommonTest {

    private final ParameterizedType intArray = r.newParameterizedType(r.intTypeInfo(), 1);
    private final VariableExpression arr = r.newVariableExpression(createVariable("arr", intArray));

    private Expression at(Expression index) {
        return r.newVariableExpression(r.newDependentVariable(arr, index));
    }

    private Expression binary(Expression lhs, MethodInfo operator, Expression rhs, ParameterizedType type) {
        return r.newBinaryOperatorBuilder().setLhs(lhs).setRhs(rhs).setOperator(operator)
                .setPrecedence(r.precedenceOfBinaryOperator(operator)).setParameterizedType(type).build();
    }

    private Expression compare(Expression lhs, MethodInfo operator, int rhs) {
        return binary(lhs, operator, r.newInt(rhs), r.booleanParameterizedType());
    }

    private Expression simplify(Expression e) {
        return r.sortAndSimplify(true, e);
    }

    private Expression and(Expression... es) {
        return r.and(java.util.Arrays.stream(es).map(this::simplify).toList());
    }

    private Expression or(Expression... es) {
        return r.or(java.util.Arrays.stream(es).map(this::simplify).toList());
    }

    private Expression ge(Expression e, int bound) {
        return compare(e, r.greaterEqualsOperatorInt(), bound);
    }

    private Expression eq(Expression e, int value) {
        return compare(e, r.equalsOperatorInt(), value);
    }

    @DisplayName("a check stays in front of what it protects")
    @Test
    public void guards() {
        assertEquals("i>=0&&1==arr[i]", and(ge(i, 0), eq(at(i), 1)).toString());
        assertEquals("i<0||1==arr[i]", or(compare(i, r.lessOperatorInt(), 0), eq(at(i), 1)).toString());
        Expression division = eq(binary(j, r.divideOperatorInt(), i, r.intParameterizedType()), 1);
        assertEquals("0!=i&&1==j/i", and(compare(i, r.notEqualsOperatorInt(), 0), division).toString());
        assertEquals("k>=0&&1==arr[i]", and(ge(k, 0), eq(at(i), 1)).toString(), "a guard on another variable");
    }

    @DisplayName("what can throw is not the same in another order, what cannot is, nor what reads the same variables")
    @Test
    public void equality() {
        assertEquals(and(eq(at(i), 1), ge(at(i), 0)), and(ge(at(i), 0), eq(at(i), 1)), "both read arr[i]");
        assertNotEquals(and(eq(at(i), 1), eq(at(j), 1)), and(eq(at(j), 1), eq(at(i), 1)), "arr[i], arr[j]");
        assertNotEquals(and(ge(k, 0), eq(at(i), 1)), and(eq(at(i), 1), ge(k, 0)));
        assertEquals(and(ge(k, 0), eq(i, 1)), and(eq(i, 1), ge(k, 0)));
        assertEquals(or(a, b, c), or(c, a, b));
    }

    @DisplayName("simplification across an operand that stays in place")
    @Test
    public void simplification() {
        assertEquals("1==arr[i]&&a", and(eq(at(i), 1), a, eq(at(i), 1)).toString());
        assertTrue(and(eq(at(i), 1), a, eq(at(i), 2)).isBoolValueFalse());
        assertEquals("3==i&&1==arr[i]", and(ge(i, 0), eq(at(i), 1), eq(i, 3)).toString(),
                "i==3 takes over the guard's place");
        assertEquals("i>=0&&1==arr[i]", and(ge(i, 0), or(compare(i, r.lessOperatorInt(), 0), eq(at(i), 1))).toString());
        assertEquals("i>=0&&1==arr[i]", and(or(compare(i, r.lessOperatorInt(), 0), eq(at(i), 1)), ge(i, 0)).toString(),
                "the array is read only when i>=0");
    }

    // td.exception: a field of another object, so reading it may throw, and an Or of two such reads keeps its order
    private Expression fieldOfOther(String name) {
        TypeInfo owner = r.newTypeInfo(r.stringTypeInfo(), "TD");
        FieldInfo fieldInfo = r.newFieldInfo(name, false, r.objectParameterizedType(), owner);
        Expression td = r.newVariableExpression(createVariable("td", owner.asParameterizedType()));
        return r.newVariableExpression(r.newFieldReference(fieldInfo, td, r.objectParameterizedType()));
    }

    // two classes, neither a subtype of the other
    private ParameterizedType newClass(String name) {
        TypeInfo typeInfo = r.newTypeInfo(r.stringTypeInfo(), name);
        typeInfo.builder().setTypeNature(r.typeNatureClass()).setParentClass(r.objectParameterizedType())
                .setAccess(r.accessPublic()).commit();
        return typeInfo.asParameterizedType();
    }

    /*
     The case of the comment on #257 (2026-12-18): a catch inside 'if (in != null)', where td is only assigned under
     the check. Each written order is kept: the order in which the caller combines the conditions decides.
     */
    @DisplayName("a guard on a local and a field read of another object keep their written order")
    @Test
    public void guardOnLocal() {
        Expression x = fieldOfOther("exception");
        Expression isIo = newInstanceOf(x, newClass("IOException"));
        Expression in = r.newVariableExpression(createVariable("in", r.objectParameterizedType()));
        Expression inNotNull = r.negate(r.equals(r.nullConstant(), in));
        assertEquals("null!=in&&td.exception instanceof IOException", and(inNotNull, isIo).toString());
        assertEquals("td.exception instanceof IOException&&null!=in", and(isIo, inNotNull).toString());
    }

    @DisplayName("the rules that recognize a shape do so whatever the order of its operands")
    @Test
    public void shapesInEitherOrder() {
        Expression x = fieldOfOther("exception");
        ParameterizedType runtimeException = newClass("RuntimeException");
        ParameterizedType ioException = newClass("IOException");
        Expression isRuntime = newInstanceOf(x, runtimeException);
        Expression isIo = newInstanceOf(x, ioException);
        Expression nullCheck = r.equals(r.nullConstant(), x);
        // !(x instanceof IOException) is written null==x||!(x instanceof IOException); both operands read x and
        // nothing else, so they throw under the same condition, and the other order has the same normal form
        Expression notIo = r.or(nullCheck, r.negate(isIo));
        Expression notIoSwapped = r.or(r.negate(isIo), nullCheck);
        assertEquals(notIo, notIoSwapped);
        assertEquals("null==td.exception||!(td.exception instanceof IOException)", notIoSwapped.toString());
        assertEquals(isRuntime.toString(), and(notIo, isRuntime).toString());
        assertEquals(isRuntime.toString(), and(notIoSwapped, isRuntime).toString());
        assertEquals(isRuntime.toString(), and(isRuntime, notIoSwapped).toString());
        // with an operand between them in the sort: the Or is sorted as its sorted form
        assertEquals("!a&&" + isRuntime, and(notIoSwapped, r.negate(a), isRuntime).toString());
        assertEquals("!a&&" + isRuntime, and(notIo, r.negate(a), isRuntime).toString());

        // A&&B || A&&!B is A, with A and B in either order in each And
        Expression y = fieldOfOther("flag");
        Expression yIs1 = simplify(eq(y, 1));
        assertEquals(yIs1.toString(), or(r.and(yIs1, b), r.and(r.negate(b), yIs1)).toString());
        assertEquals(yIs1.toString(), or(r.and(b, yIs1), r.and(yIs1, r.negate(b))).toString());
    }

    // ---- random conditions: where the original has a value, the normal form has the same one

    private static class Throws extends RuntimeException {
        Throws() {
            super(null, null, false, false);
        }
    }

    private Expression atom(Random random) {
        Expression[] ints = {i, j, k};
        Expression v = ints[random.nextInt(3)];
        Expression w = ints[random.nextInt(3)];
        Expression operand = switch (random.nextInt(6)) {
            case 0, 1 -> at(v);
            case 2 -> binary(w, r.divideOperatorInt(), v, r.intParameterizedType());
            default -> v;
        };
        MethodInfo[] operators = {r.equalsOperatorInt(), r.notEqualsOperatorInt(), r.lessOperatorInt(),
                r.lessEqualsOperatorInt(), r.greaterOperatorInt(), r.greaterEqualsOperatorInt()};
        MethodInfo operator = operators[random.nextInt(operators.length)];
        if (random.nextInt(5) == 0) {
            Expression bound = random.nextInt(3) == 0 ? m : r.newDouble(random.nextInt(5) / 2.0);
            Expression d = random.nextInt(3) == 0 ? m : l;
            return binary(floatingPoint(random, d), operator, bound, r.booleanParameterizedType());
        }
        if (random.nextInt(4) == 0) return binary(v, operator, w, r.booleanParameterizedType());
        return compare(operand, operator, random.nextInt(4) - 1);
    }

    // maddi#272: 0*d, 0/d, 0%d, d-d are not always 0; 0.0/v is NaN for an int v that is 0
    private Expression floatingPoint(Random random, Expression d) {
        ParameterizedType type = r.doubleParameterizedType();
        return switch (random.nextInt(12)) {
            case 0 -> binary(r.intZero(), r.multiplyOperatorInt(), d, type);
            case 1 -> binary(r.intZero(), r.divideOperatorInt(), d, type);
            case 2 -> binary(r.intZero(), r.remainderOperatorInt(), d, type);
            case 3 -> binary(d, r.minusOperatorInt(), d, type);
            case 4 -> binary(r.newDouble(0.0), r.divideOperatorInt(), i, type);
            case 5 -> binary(d, r.plusOperatorInt(), binary(r.intZero(), r.multiplyOperatorInt(), d, type), type);
            default -> d;
        };
    }

    private Expression condition(Random random, int depth) {
        if (depth == 0 || random.nextInt(4) == 0) return atom(random);
        boolean conjunction = random.nextBoolean();
        int n = 2 + random.nextInt(3);
        Expression result = condition(random, depth - 1);
        for (int q = 1; q < n; q++) {
            result = binary(result, conjunction ? r.andOperatorBool() : r.orOperatorBool(),
                    condition(random, depth - 1), r.booleanParameterizedType());
        }
        return result;
    }

    private boolean isTrue(Expression e, Map<String, Double> env) {
        return switch (e) {
            case BooleanConstant bc -> bc.constant();
            case And and -> and.expressions().stream().allMatch(x -> isTrue(x, env));
            case Or or -> or.expressions().stream().anyMatch(x -> isTrue(x, env));
            case EnclosedExpression ee -> isTrue(ee.inner(), env);
            case Negation n -> !isTrue(n.expression(), env);
            case Equals eq -> value(eq.lhs(), env) == value(eq.rhs(), env);
            case GreaterThanZero g -> g.allowEquals() ? value(g.expression(), env) >= 0 : value(g.expression(), env) > 0;
            case BinaryOperator bo when bo.operator() == r.andOperatorBool() ->
                    isTrue(bo.lhs(), env) && isTrue(bo.rhs(), env);
            case BinaryOperator bo when bo.operator() == r.orOperatorBool() ->
                    isTrue(bo.lhs(), env) || isTrue(bo.rhs(), env);
            case BinaryOperator bo -> {
                double lhs = value(bo.lhs(), env);
                double rhs = value(bo.rhs(), env);
                yield switch (bo.operator().name()) {
                    case "==" -> lhs == rhs;
                    case "!=" -> lhs != rhs;
                    case "<" -> lhs < rhs;
                    case "<=" -> lhs <= rhs;
                    case ">" -> lhs > rhs;
                    case ">=" -> lhs >= rhs;
                    default -> throw new UnsupportedOperationException(bo.toString());
                };
            }
            default -> throw new UnsupportedOperationException(e.getClass() + " " + e);
        };
    }

    private double value(Expression e, Map<String, Double> env) {
        return switch (e) {
            case IntConstant ic -> ic.constant();
            case DoubleConstant dc -> dc.constant();
            case EnclosedExpression ee -> value(ee.inner(), env);
            case VariableExpression ve when ve.variable() instanceof DependentVariable dv -> {
                int index = (int) value(dv.indexExpression(), env);
                if (index < 0 || index > 1) throw new Throws();
                yield env.get("arr" + index);
            }
            case VariableExpression ve -> env.get(ve.variable().simpleName());
            case Negation n -> -value(n.expression(), env);
            case Sum s -> value(s.lhs(), env) + value(s.rhs(), env);
            case Product p -> value(p.lhs(), env) * value(p.rhs(), env);
            case BinaryOperator bo when bo.operator() == r.divideOperatorInt() && isDouble(bo) ->
                    value(bo.lhs(), env) / value(bo.rhs(), env);
            case BinaryOperator bo when bo.operator() == r.remainderOperatorInt() && isDouble(bo) ->
                    value(bo.lhs(), env) % value(bo.rhs(), env);
            case BinaryOperator bo when bo.operator() == r.multiplyOperatorInt() && isDouble(bo) ->
                    value(bo.lhs(), env) * value(bo.rhs(), env);
            case BinaryOperator bo when bo.operator() == r.plusOperatorInt() && isDouble(bo) ->
                    value(bo.lhs(), env) + value(bo.rhs(), env);
            case BinaryOperator bo when bo.operator() == r.minusOperatorInt() && isDouble(bo) ->
                    value(bo.lhs(), env) - value(bo.rhs(), env);
            case Divide d -> divide(value(d.lhs(), env), value(d.rhs(), env));
            case BinaryOperator bo when bo.operator() == r.divideOperatorInt() ->
                    divide(value(bo.lhs(), env), value(bo.rhs(), env));
            default -> throw new UnsupportedOperationException(e.getClass() + " " + e);
        };
    }

    private boolean isDouble(Expression e) {
        return e.parameterizedType().equals(r.doubleParameterizedType());
    }

    private static double divide(double lhs, double rhs) {
        if (rhs == 0) throw new Throws();
        return (int) lhs / (int) rhs; // ints only
    }

    // maddi#270: comparisons with NaN are false, their negations true
    private static double doubleOrNaN(Random random) {
        int value = random.nextInt(6);
        return value == 5 ? Double.NaN : value / 2.0;
    }

    private String outcome(Expression e, Map<String, Double> env) {
        try {
            return String.valueOf(isTrue(e, env));
        } catch (Throws t) {
            return "throws";
        }
    }

    @DisplayName("random conditions keep their value")
    @Test
    public void random() {
        List<Map<String, Double>> envs = new ArrayList<>();
        Random doubles = new Random(1);
        for (int vi = -1; vi <= 2; vi++) {
            for (int vj = -1; vj <= 2; vj++) {
                for (int vk = -1; vk <= 2; vk++) {
                    for (int arrays = 0; arrays < 9; arrays++) {
                        envs.add(Map.of("i", (double) vi, "j", (double) vj, "k", (double) vk,
                                "arr0", (double) (arrays / 3), "arr1", (double) (arrays % 3),
                                "l", doubleOrNaN(doubles), "m", doubleOrNaN(doubles)));
                    }
                }
            }
        }
        Random random = new Random(257);
        List<String> wrong = new ArrayList<>();
        int conditions = Integer.getInteger("maddi.conditions", 10_000);
        int nowThrows = 0;
        int otherValue = 0;
        for (int n = 0; n < conditions; n++) {
            Expression original = condition(random, 1 + n % 2);
            Expression normal = simplify(original);
            for (Map<String, Double> env : envs) {
                String expected = outcome(original, env);
                if (expected.equals("throws")) continue;
                String actual = outcome(normal, env);
                if (!expected.equals(actual)) {
                    if (actual.equals("throws")) nowThrows++;
                    else otherValue++;
                    wrong.add(original + "   ->   " + normal + "   " + new java.util.TreeMap<>(env) + " " + expected + " -> " + actual);
                    break;
                }
            }
        }
        wrong.sort(java.util.Comparator.comparingInt(String::length));
        assertTrue(wrong.isEmpty(), "of " + conditions + ": " + nowThrows + " now throw, " + otherValue
                                    + " have another value\n"
                                    + String.join("\n", wrong.subList(0, Math.min(25, wrong.size()))));
    }
}
