package io.codelaser.maddi.cst.impl.expression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.element.Source;
import io.codelaser.maddi.cst.api.expression.*;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.type.ParameterizedType;

/**
 * An int sum or product inside a long one may wrap, and is a single term of it (maddi#273). i, j and k are ints.
 */
public class TestNumericWidth extends CommonTest {
    private final ParameterizedType intType = r.intParameterizedType();
    private final ParameterizedType longType = r.longParameterizedType();
    private final VariableExpression p = r.newVariableExpression(createVariable("p", longType));
    private final VariableExpression q = r.newVariableExpression(createVariable("q", longType));

    private final MethodInfo plus = r.plusOperatorInt();
    private final MethodInfo minus = r.minusOperatorInt();
    private final MethodInfo times = r.multiplyOperatorInt();
    private final MethodInfo eq = r.equalsOperatorInt();

    private Expression binary(Expression lhs, MethodInfo operator, Expression rhs) {
        boolean arithmetic = operator == plus || operator == minus || operator == times;
        ParameterizedType type = arithmetic ? r.widestTypeUnbox(lhs.parameterizedType(), rhs.parameterizedType())
                : r.booleanParameterizedType();
        return r.newBinaryOperatorBuilder().setLhs(lhs).setRhs(rhs).setOperator(operator)
                .setPrecedence(r.precedenceOfBinaryOperator(operator)).setParameterizedType(type).build();
    }

    private String simplify(Expression e) {
        Expression once = r.sortAndSimplify(true, e);
        assertEquals(once.toString(), r.sortAndSimplify(true, once).toString(), "evaluating again changes nothing");
        return once.toString();
    }

    @DisplayName("an int sum in a long one is a single term")
    @Test
    public void sums() {
        Expression intsFirst = binary(binary(i, plus, j), plus, p);
        Expression longsOnly = binary(binary(p, plus, i), plus, j);
        assertEquals("(long)(i+j)+p", simplify(intsFirst));
        assertEquals("p+i+j", simplify(longsOnly));
        assertEquals("(long)(i+j)==i+j", simplify(binary(intsFirst, eq, longsOnly)).replace("(long)i+j", "i+j"));
        assertEquals("true", simplify(binary(longsOnly, eq, binary(binary(j, plus, p), plus, i))));
        assertEquals("(long)(i+j)==p", simplify(binary(p, eq, binary(i, plus, j))));
        assertEquals("i+j", simplify(binary(binary(i, plus, j), plus, r.intZero())));
        // what is left has no long variable any more
        assertEquals("(long)i+j", simplify(binary(longsOnly, minus, p)));
        assertEquals("p+2*(long)i", simplify(binary(binary(p, plus, i), plus, i)));
        assertEquals("-1+p+i", simplify(binary(binary(p, minus, r.intOne()), plus, i)));
    }

    @DisplayName("an int product in a long one is a single factor")
    @Test
    public void products() {
        assertEquals("(long)(i*j)*p", simplify(binary(binary(i, times, j), times, p)));
        // the parentheses matter: i*j*p multiplies ints first
        assertEquals("i*(j*p)", simplify(binary(binary(p, times, j), times, i)));
        assertEquals("2*(long)i+2*p", simplify(binary(r.newInt(2), times, binary(p, plus, i))));
        assertEquals("k*i*j", simplify(binary(binary(i, times, j), times, k)));
    }

    @DisplayName("a constant compared with == keeps its place in the source")
    @Test
    public void constantKeepsItsSource() {
        Source source = r.newParserSource("0", 3, 14, 3, 15);
        // an int is not rebuilt: a transformation that turns 'case 1:' into 1==i can still find the label's position
        Expression one = r.newInt(List.of(), source, 1);
        Equals intEquals = (Equals) r.equals(one, i);
        assertEquals("1==i", intEquals.toString());
        assertSame(one, intEquals.lhs(), "the left side of 1==i against the constant 1 that was passed in");
        // a negative one, compared with a negated term
        Expression minusOne = r.newInt(List.of(), source, -1);
        assertSame(minusOne, ((Equals) r.equals(minusOne, i)).lhs(),
                "the left side of -1==i against the constant -1 that was passed in");
        // a long that fits an int becomes one, at the same place
        Equals longEquals = (Equals) r.equals(r.newLong(1).withSource(source), p);
        assertInstanceOf(IntConstant.class, longEquals.lhs());
        assertEquals(source, longEquals.lhs().source(), "the source of 1 in 1==p against that of 1L in 1L==p");
    }

    @DisplayName("a constant on the right of ==, and a zero on either side, keep their place in the source")
    @Test
    public void constantOnTheRightKeepsItsSource() {
        Source source = r.newParserSource("0", 3, 14, 3, 15);
        for (int value : new int[]{1, -1, 0}) {
            Expression constant = r.newInt(List.of(), source, value);
            for (Expression e : List.of(r.equals(i, constant), r.equals(constant, i))) {
                assertEquals(value + "==i", e.toString());
                assertEquals(source, ((Equals) e).lhs().source(), "the source of the constant in " + e);
            }
        }
        // the result is an int or a double, as before; only its source is new
        Equals longEquals = (Equals) r.equals(p, r.newLong(List.of(), source, 1));
        assertInstanceOf(IntConstant.class, longEquals.lhs());
        assertEquals(source, longEquals.lhs().source(), "the source of 1 in 1==p, from p==1L");
        Equals doubleEquals = (Equals) r.equals(l, r.newDouble(List.of(), source, 1.5));
        assertEquals("1.5==l", doubleEquals.toString());
        assertEquals(source, doubleEquals.lhs().source(), "the source of 1.5 in 1.5==l, from l==1.5");
    }

    @DisplayName("a constant that is not in the source does not get the source of another one")
    @Test
    public void computedConstantHasNoPosition() {
        Source source = r.newParserSource("0", 3, 14, 3, 15);
        // i+1==3 is 2==i, and there is no 2 in the source
        Equals equals = (Equals) r.equals(r.sum(i, r.intOne()), r.newInt(List.of(), source, 3));
        assertEquals("2==i", equals.toString());
        assertEquals(r.noSource(), equals.lhs().source(), "the source of the computed 2 in 2==i");
        // a constant without a source does not take away the empty one
        assertEquals(r.noSource(), ((Equals) r.equals(i, r.newInt(1))).lhs().source());
    }

    @DisplayName("constants are compared by value, whatever their types")
    @Test
    public void constants() {
        assertEquals("true", simplify(binary(r.newLong(0), eq, r.intZero())));
        assertEquals("true", simplify(binary(r.newInt(1), eq, r.newDouble(1.0))));
        assertEquals("false", simplify(binary(r.newLong(1L << 32), eq, r.intZero())));
        assertEquals("false", simplify(binary(binary(p, minus, p), r.notEqualsOperatorInt(), r.intZero())));
        Expression longConstant = r.sortAndSimplify(true, binary(r.newLong(3), eq, p));
        Expression intConstant = r.sortAndSimplify(true, binary(p, eq, r.newInt(3)));
        assertEquals(intConstant, longConstant);
        assertEquals("3==p", r.and(intConstant, longConstant).toString());
    }

    // ---- random expressions: the evaluated form has the same value as the original, in Java

    private Expression number(Random random, int depth) {
        if (depth == 0 || random.nextInt(4) == 0) {
            return switch (random.nextInt(8)) {
                case 0, 1 -> i;
                case 2, 3 -> j;
                case 4 -> p;
                case 5 -> q;
                case 6 -> r.newInt(random.nextInt(7) - 3);
                default -> k;
            };
        }
        MethodInfo operator = switch (random.nextInt(5)) {
            case 0 -> times;
            case 1, 2 -> minus;
            default -> plus;
        };
        return binary(number(random, depth - 1), operator, number(random, depth - 1));
    }

    private Expression condition(Random random) {
        MethodInfo[] operators = {eq, eq, r.notEqualsOperatorInt(), r.lessOperatorInt(), r.greaterEqualsOperatorInt()};
        return binary(number(random, random.nextInt(4)), operators[random.nextInt(operators.length)],
                number(random, random.nextInt(4)));
    }

    // Integer or Long: the type follows from the operands, as in Java, not from what the expression says it is
    private Number value(Expression e, Map<String, Number> env) {
        return switch (e) {
            case IntConstant ic -> ic.constant();
            case LongConstant lc -> lc.constant();
            case VariableExpression ve -> env.get(ve.variable().simpleName());
            case Cast c -> {
                assertEquals(longType, c.parameterizedType());
                yield value(c.expression(), env).longValue();
            }
            case Negation n -> {
                Number v = value(n.expression(), env);
                if (v instanceof Integer x) yield -x;
                yield -v.longValue();
            }
            case BinaryOperator b -> {
                Number x = value(b.lhs(), env);
                Number y = value(b.rhs(), env);
                boolean ints = x instanceof Integer && y instanceof Integer;
                long l = x.longValue();
                long m = y.longValue();
                long result = switch (b.operator().name()) {
                    case "+" -> l + m;
                    case "-" -> l - m;
                    case "*" -> l * m;
                    default -> throw new UnsupportedOperationException(b.toString());
                };
                if (ints) yield (int) result;
                yield result;
            }
            default -> throw new UnsupportedOperationException(e.getClass() + " " + e);
        };
    }

    private boolean isTrue(Expression e, Map<String, Number> env) {
        return switch (e) {
            case BooleanConstant bc -> bc.constant();
            case And and -> and.expressions().stream().allMatch(x -> isTrue(x, env));
            case Or or -> or.expressions().stream().anyMatch(x -> isTrue(x, env));
            case Negation n -> !isTrue(n.expression(), env);
            case GreaterThanZero gt -> {
                long exact = exact(gt.expression(), env);
                yield gt.allowEquals() ? exact >= 0 : exact > 0;
            }
            case BinaryOperator b -> {
                long l = value(b.lhs(), env).longValue();
                long m = value(b.rhs(), env).longValue();
                yield switch (b.operator().name()) {
                    case "==" -> l == m;
                    case "!=" -> l != m;
                    case "<" -> l < m;
                    case "<=" -> l <= m;
                    case ">" -> l > m;
                    case ">=" -> l >= m;
                    default -> throw new UnsupportedOperationException(b.toString());
                };
            }
            default -> throw new UnsupportedOperationException(e.getClass() + " " + e);
        };
    }

    // the sum in a GreaterThanZero is exact (maddi#252)
    private long exact(Expression e, Map<String, Number> env) {
        return switch (e) {
            case Sum s -> Math.addExact(exact(s.lhs(), env), exact(s.rhs(), env));
            case Negation n -> -exact(n.expression(), env);
            default -> value(e, env).longValue();
        };
    }

    @DisplayName("random int and long expressions keep their value")
    @Test
    public void random() {
        // not MIN_VALUE: its negation is itself, and n-i is held as n+-i; the longs stay within what a double holds
        int[] ints = {0, 1, -1, 3, 65536, 46341, Integer.MAX_VALUE, Integer.MIN_VALUE + 1};
        long[] longs = {0, 1, -7, Integer.MIN_VALUE, Integer.MAX_VALUE, 1L << 32, (1L << 40) + 5};
        Random random = new Random(273);
        List<Map<String, Number>> envs = new ArrayList<>();
        for (int n = 0; n < 60; n++) {
            envs.add(Map.of("i", ints[random.nextInt(ints.length)], "j", ints[random.nextInt(ints.length)],
                    "k", ints[random.nextInt(ints.length)],
                    "p", longs[random.nextInt(longs.length)], "q", longs[random.nextInt(longs.length)]));
        }
        List<String> wrong = new ArrayList<>();
        int expressions = 20_000;
        for (int n = 0; n < expressions; n++) {
            Expression original;
            Expression normal;
            if (n % 2 == 0) {
                original = number(random, 1 + n % 4);
                normal = r.sortAndSimplify(true, original);
            } else {
                Expression c1 = condition(random);
                Expression c2 = condition(random);
                boolean and = random.nextBoolean();
                original = and ? r.newAndBuilder().addExpressions(List.of(c1, c2)).build()
                        : r.newOrBuilder().addExpressions(List.of(c1, c2)).build();
                normal = r.sortAndSimplify(true, original);
            }
            // a second evaluation, of what the first one made, too
            for (Expression e : List.of(normal, r.sortAndSimplify(true, normal))) {
                for (Map<String, Number> env : envs) {
                    Object expected = n % 2 == 0 ? value(original, env) : (Object) isTrue(original, env);
                    Object actual = n % 2 == 0 ? value(e, env) : (Object) isTrue(e, env);
                    if (!expected.equals(actual)) {
                        wrong.add(original + "   ->   " + e + "   " + new TreeMap<>(env) + " " + expected + " -> " + actual);
                        break;
                    }
                }
            }
        }
        wrong.sort(Comparator.comparingInt(String::length));
        assertTrue(wrong.isEmpty(), wrong.size() + " wrong of " + expressions + "\n"
                                    + String.join("\n", wrong.subList(0, Math.min(25, wrong.size()))));
    }
}
