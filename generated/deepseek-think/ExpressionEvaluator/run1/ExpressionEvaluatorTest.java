package edu.neu.testgen;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ExpressionEvaluatorTest {

    private ExpressionEvaluator eval;

    @BeforeEach
    void setUp() {
        eval = new ExpressionEvaluator();
    }

    // ---------------------------------------------------------------
    // Normal arithmetic, precedence, associativity, unary handling
    // ---------------------------------------------------------------

    @ParameterizedTest
    @CsvSource({
            "1+2, 3",
            "2+3*4, 14",
            "(2+3)*4, 20",
            "10-3-2, 5",
            "100/5/2, 10",
            "7%4, 3",
            "2^10, 1024",
            "2^3^2, 512",
            "(2^3)^2, 64",
            "-2^2, -4",
            "(-2)^2, 4",
            "0^0, 1",
            "2^0, 1",
            "0^5, 0",
            "1^1000000, 1",
            "(-1)^100, 1",
            "(-1)^101, -1",
            "-7/2, -3",
            "-7%3, -1",
            "7/-2, -3",
            "7%-3, 1",
            "-5, -5",
            "+5, 5",
            "--5, 5",
            "1++2, 3",
            "1--2, 3",
            "1+-2, -1",
            "((1)), 1",
            "((((1+2)))) * 3, 9",
            "2 * 3 + 4 * 5, 26",
            "100 - 2 * 3 ^ 2, 82",
            "5 % 3 * 2, 4"
    })
    void arithmetic(String expression, long expected) {
        assertEquals(expected, eval.evaluate(expression));
    }

    @Test
    void unaryWithWhitespace() {
        assertEquals(5, eval.evaluate("- -5"));
        assertEquals(5, eval.evaluate("- \t - 5"));
        assertEquals(-4, eval.evaluate("- 2 ^ 2"));
    }

    @Test
    void longBoundsAreExact() {
        assertEquals(Long.MAX_VALUE, eval.evaluate("9223372036854775807"));
        assertEquals(Long.MIN_VALUE, eval.evaluate("-9223372036854775807 - 1"));
        assertEquals(Long.MAX_VALUE, eval.evaluate("9223372036854775806 + 1"));
    }

    @Test
    void whitespaceIsIgnored() {
        assertEquals(3, eval.evaluate("  1  +  2  "));
        assertEquals(3, eval.evaluate("\t1\t+\t2\t"));
        assertEquals(5, eval.evaluate("1\t*\t2\t+\t3"));
        assertEquals(0, eval.evaluate(" \t ( 1 - 1 ) \t "));
    }

    @Test
    void evaluatorIsReusable() {
        assertEquals(3, eval.evaluate("1 + 2"));
        assertEquals(20, eval.evaluate("(2 + 3) * 4"));
        assertEquals(512, eval.evaluate("2^3^2"));
        assertEquals(-4, eval.evaluate("-2^2"));
    }

    // ---------------------------------------------------------------
    // Variables
    // ---------------------------------------------------------------

    @Test
    void defaultConstructorHasNoVariables() {
        assertThrows(IllegalArgumentException.class, () -> eval.evaluate("x"));
    }

    @Test
    void variablesAreResolved() {
        ExpressionEvaluator e = new ExpressionEvaluator(Map.of("x", 5L, "y", 3L));
        assertEquals(8, e.evaluate("x + y"));
        assertEquals(2, e.evaluate("x - y"));
        assertEquals(15, e.evaluate("x * y"));
        assertEquals(125, e.evaluate("x ^ y"));
        assertEquals(128, e.evaluate("2 * (x + 3) ^ 2"));
        assertEquals(5, e.evaluate("x"));
    }

    @Test
    void identifiersAllowUnderscoreAndDigits() {
        ExpressionEvaluator e = new ExpressionEvaluator(Map.of("_a1", 7L, "A_", 2L));
        assertEquals(9, e.evaluate("_a1 + A_"));
        assertEquals(7, e.evaluate("_a1"));
    }

    @Test
    void identifiersAreCaseSensitive() {
        ExpressionEvaluator e = new ExpressionEvaluator(Map.of("x", 5L));
        assertEquals(5, e.evaluate("x"));
        assertThrows(IllegalArgumentException.class, () -> e.evaluate("X"));
    }

    @Test
    void unknownVariableIsSyntaxError() {
        ExpressionEvaluator e = new ExpressionEvaluator(Map.of("x", 1L));
        assertThrows(IllegalArgumentException.class, () -> e.evaluate("x + y"));
        assertThrows(IllegalArgumentException.class, () -> e.evaluate("foo"));
        assertThrows(IllegalArgumentException.class, () -> e.evaluate("x1"));
    }

    @Test
    void variablesMapMustNotBeNull() {
        assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(null));
    }

    @Test
    void variablesMapMustNotContainNullKeyOrValue() {
        Map<String, Long> withNullKey = new HashMap<>();
        withNullKey.put(null, 1L);
        assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(withNullKey));

        Map<String, Long> withNullValue = new HashMap<>();
        withNullValue.put("x", null);
        assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(withNullValue));
    }

    // ---------------------------------------------------------------
    // Syntax errors -> IllegalArgumentException
    // ---------------------------------------------------------------

    @Test
    void nullExpression() {
        assertThrows(IllegalArgumentException.class, () -> eval.evaluate(null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t", "  \t  "})
    void blankExpression(String expression) {
        assertThrows(IllegalArgumentException.class, () -> eval.evaluate(expression));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "1+",
            "*2",
            "1 2",
            "(1",
            "1)",
            "unknown",
            "2 @ 3",
            "1 + * 2",
            "^2",
            "1^",
            "()",
            "1 +",
            "+",
            "-",
            "(1 + 2",
            "1 + 2)",
            "a b",
            "1..2",
            "1 + (2 * )"
    })
    void syntaxErrors(String expression) {
        assertThrows(IllegalArgumentException.class, () -> eval.evaluate(expression));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "99999999999999999999",
            "9223372036854775808",
            "1 + 99999999999999999999",
            "(99999999999999999999)"
    })
    void numberTooLargeIsSyntaxError(String expression) {
        assertThrows(IllegalArgumentException.class, () -> eval.evaluate(expression));
    }

    // ---------------------------------------------------------------
    // Parenthesis nesting depth
    // ---------------------------------------------------------------

    @Test
    void nestingAtMaximumDepthIsAllowed() {
        String atLimit = "(".repeat(ExpressionEvaluator.MAX_DEPTH)
                + "1"
                + ")".repeat(ExpressionEvaluator.MAX_DEPTH);
        assertEquals(1, eval.evaluate(atLimit));
    }

    @Test
    void nestingBeyondMaximumDepthIsRejected() {
        String tooDeep = "(".repeat(ExpressionEvaluator.MAX_DEPTH + 1)
                + "1"
                + ")".repeat(ExpressionEvaluator.MAX_DEPTH + 1);
        assertThrows(IllegalArgumentException.class, () -> eval.evaluate(tooDeep));
    }

    @Test
    void unbalancedDeepNestingIsRejected() {
        String unbalanced = "(".repeat(ExpressionEvaluator.MAX_DEPTH + 5) + "1";
        assertThrows(IllegalArgumentException.class, () -> eval.evaluate(unbalanced));
    }

    // ---------------------------------------------------------------
    // ArithmeticException: division by zero, overflow, negative exponent
    // ---------------------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = {
            "1/0",
            "1%0",
            "-5/0",
            "0/0",
            "1/(2-2)",
            "5 % (3-3)",
            "10 / 2 / 0"
    })
    void divisionByZero(String expression) {
        assertThrows(ArithmeticException.class, () -> eval.evaluate(expression));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "9223372036854775807 + 1",
            "9223372036854775807 * 2",
            "-9223372036854775807 - 2",
            "(-9223372036854775807 - 1) - 1",
            "-(-9223372036854775807 - 1)",
            "(-9223372036854775807 - 1) / -1",
            "2^63",
            "2^64",
            "3^50",
            "9223372036854775807 ^ 2"
    })
    void overflowThrows(String expression) {
        assertThrows(ArithmeticException.class, () -> eval.evaluate(expression));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "2^-1",
            "2 ^ -3",
            "(-2)^-1",
            "2^(1-2)",
            "0^-1"
    })
    void negativeExponentThrows(String expression) {
        assertThrows(ArithmeticException.class, () -> eval.evaluate(expression));
    }

    @Test
    void overflowIsNotWrapped() {
        assertThrows(ArithmeticException.class,
                () -> eval.evaluate("9223372036854775807 + 1"));
        assertEquals(Long.MAX_VALUE, eval.evaluate("9223372036854775807"));
    }
}
