package edu.neu.testgen;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExpressionEvaluatorTest {

    private ExpressionEvaluator evaluator;

    @BeforeEach
    void setUp() {
        evaluator = new ExpressionEvaluator();
    }

    // ------------------------------------------------------------------
    // Normal behaviour
    // ------------------------------------------------------------------

    @ParameterizedTest
    @CsvSource({
            "0, 0",
            "1, 1",
            "42, 42",
            "1+2, 3",
            "10-4, 6",
            "6*7, 42",
            "9/2, 4",
            "7%3, 1",
            "2+3*4, 14",
            "(2+3)*4, 20",
            "10-3-2, 5",
            "100/10/2, 5",
            "2*3+4*5, 26",
            "2 + 3 * 4, 14"
    })
    void evaluatesSimpleExpressions(String expression, long expected) {
        assertEquals(expected, evaluator.evaluate(expression));
    }

    @ParameterizedTest
    @CsvSource({
            "2^10, 1024",
            "2^0, 1",
            "0^0, 1",
            "0^5, 0",
            "3^3, 27",
            "1^1000000, 1",
            "2^3^2, 512",
            "2^2^3, 256",
            "2^(3^2), 512",
            "(2^3)^2, 64",
            "(-1)^1000000, 1",
            "(-1)^999999, -1",
            "(-2)^3, -8",
            "(-2)^2, 4"
    })
    void evaluatesPowers(String expression, long expected) {
        assertEquals(expected, evaluator.evaluate(expression));
    }

    @Test
    @DisplayName("^ is right associative and unary minus binds looser than ^")
    void unaryMinusAndPowerPrecedence() {
        assertEquals(-4, evaluator.evaluate("-2^2"));
        assertEquals(4, evaluator.evaluate("(-2)^2"));
        assertEquals(-4, evaluator.evaluate("-(2^2)"));
        assertEquals(4, evaluator.evaluate("+2^2"));
    }

    @Test
    void unaryOperators() {
        assertEquals(5, evaluator.evaluate("+5"));
        assertEquals(-5, evaluator.evaluate("-5"));
        assertEquals(5, evaluator.evaluate("--5"));
        assertEquals(5, evaluator.evaluate("- -5"));
        assertEquals(-6, evaluator.evaluate("2 * -3"));
        assertEquals(5, evaluator.evaluate("2 - -3"));
        assertEquals(5, evaluator.evaluate("2 + +3"));
        assertEquals(-3, evaluator.evaluate("+(-3)"));
    }

    @Test
    void divisionTruncatesTowardZeroAndModuloFollowsDividendSign() {
        assertEquals(3, evaluator.evaluate("7 / 2"));
        assertEquals(-3, evaluator.evaluate("-7 / 2"));
        assertEquals(1, evaluator.evaluate("7 % 3"));
        assertEquals(-1, evaluator.evaluate("-7 % 3"));
        assertEquals(1, evaluator.evaluate("7 % -3"));
        assertEquals(-1, evaluator.evaluate("-7 % -3"));
    }

    @Test
    void ignoresWhitespace() {
        assertEquals(5, evaluator.evaluate("  2 \t+  3  "));
        assertEquals(14, evaluator.evaluate("\t2\t*\t(3+4)\t"));
        assertEquals(3, evaluator.evaluate("1 + 2"));
    }

    @Test
    void evaluatesNestedParentheses() {
        assertEquals(1, evaluator.evaluate("((1))"));
        assertEquals(9, evaluator.evaluate("((1 + 2) * (1 + 2))"));
        assertEquals(32, evaluator.evaluate("2 * (1 + 3) ^ 2"));
    }

    @Test
    void evaluatorCanBeReused() {
        assertEquals(3, evaluator.evaluate("1+2"));
        assertEquals(7, evaluator.evaluate("3+4"));
        assertEquals(12, evaluator.evaluate("3*4"));
    }

    // ------------------------------------------------------------------
    // Variables
    // ------------------------------------------------------------------

    @Test
    void resolvesVariables() {
        ExpressionEvaluator e = new ExpressionEvaluator(Map.of("x", 3L, "y", 4L, "_z", 5L));
        assertEquals(7, e.evaluate("x + y"));
        assertEquals(49, e.evaluate("(x + y) ^ 2"));
        assertEquals(5, e.evaluate("_z"));
        assertEquals(10, e.evaluate("x * y - 2"));
        assertEquals(32, e.evaluate("2 * (x + 3) ^ 2"));
    }

    @Test
    void identifiersMayContainDigitsAndUnderscores() {
        ExpressionEvaluator e = new ExpressionEvaluator(Map.of("a1_b2", 9L, "_", 2L));
        assertEquals(9, e.evaluate("a1_b2"));
        assertEquals(18, e.evaluate("a1_b2 * _"));
    }

    @Test
    void identifiersAreCaseSensitive() {
        ExpressionEvaluator e = new ExpressionEvaluator(Map.of("x", 1L, "X", 2L));
        assertEquals(1, e.evaluate("x"));
        assertEquals(2, e.evaluate("X"));
        assertEquals(3, e.evaluate("x + X"));
    }

    @Test
    void variablesMapIsCopiedDefensively() {
        Map<String, Long> vars = new HashMap<>();
        vars.put("x", 1L);
        ExpressionEvaluator e = new ExpressionEvaluator(vars);
        vars.put("x", 100L);
        assertEquals(1, e.evaluate("x"));
    }

    // ------------------------------------------------------------------
    // Nesting depth limits
    // ------------------------------------------------------------------

    @Test
    void maxDepthIsAccepted() {
        String expr = "(".repeat(ExpressionEvaluator.MAX_DEPTH) + "1" + ")".repeat(ExpressionEvaluator.MAX_DEPTH);
        assertEquals(1, evaluator.evaluate(expr));
    }

    @Test
    void nestingDeeperThanMaxDepthIsRejected() {
        String expr = "(".repeat(ExpressionEvaluator.MAX_DEPTH + 1)
                + "1"
                + ")".repeat(ExpressionEvaluator.MAX_DEPTH + 1);
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(expr));
    }

    // ------------------------------------------------------------------
    // Error handling: syntax
    // ------------------------------------------------------------------

    @Test
    void nullExpressionIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "   ", "\t", " \t "})
    void blankExpressionIsRejected(String expression) {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(expression));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "1 2",
            "1 +",
            "+",
            "-",
            "*",
            "1 * * 2",
            "1 + * 2",
            "(1",
            "((1)",
            "1)",
            "()",
            "2 ^",
            "1 $ 2",
            "1.5",
            "1..2",
            "2 & 3"
    })
    void malformedExpressionsAreRejected(String expression) {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(expression));
    }

    @Test
    void unknownVariableIsRejected() {
        ExpressionEvaluator e = new ExpressionEvaluator(Map.of("x", 1L));
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> e.evaluate("y + 1"));
        assertTrue(ex.getMessage().contains("y"));
    }

    @Test
    void literalTooLargeIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("9223372036854775808"));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("99999999999999999999"));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("1 + 99999999999999999999"));
    }

    // ------------------------------------------------------------------
    // Error handling: arithmetic
    // ------------------------------------------------------------------

    @Test
    void divisionByZeroThrows() {
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("1/0"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("1%0"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("1/(2-2)"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("-5 % (3 - 3)"));
    }

    @Test
    void negativeExponentThrows() {
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("2 ^ -1"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("2 ^ (0 - 1)"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("(-2) ^ -3"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("0 ^ -1"));
    }

    @Test
    void overflowThrows() {
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate(Long.MAX_VALUE + " + 1"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate(Long.MAX_VALUE + " * 2"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("2 ^ 63"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("10 ^ 100"));
    }

    @Test
    void longMinValueEdgeCasesThrow() {
        ExpressionEvaluator e = new ExpressionEvaluator(Map.of("m", Long.MIN_VALUE));
        assertThrows(ArithmeticException.class, () -> e.evaluate("-m"));
        assertThrows(ArithmeticException.class, () -> e.evaluate("m / -1"));
        assertThrows(ArithmeticException.class, () -> e.evaluate("0 - m"));
    }

    // ------------------------------------------------------------------
    // Constructor validation
    // ------------------------------------------------------------------

    @Test
    void constructorRejectsNullMap() {
        assertThrows(NullPointerException.class,
                () -> new ExpressionEvaluator((Map<String, Long>) null));
    }

    @Test
    void constructorRejectsNullValues() {
        Map<String, Long> vars = new HashMap<>();
        vars.put("x", null);
        assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(vars));
    }

    @Test
    void constructorRejectsNullKeys() {
        Map<String, Long> vars = new HashMap<>();
        vars.put(null, 1L);
        assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(vars));
    }

    // ------------------------------------------------------------------
    // Special bases / large exponents must not hang or overflow
    // ------------------------------------------------------------------

    @Test
    void largeExponentsAreHandledForSpecialBases() {
        assertEquals(1, evaluator.evaluate("1 ^ 9223372036854775807"));
        assertEquals(0, evaluator.evaluate("0 ^ 9223372036854775807"));
        assertEquals(-1, evaluator.evaluate("(-1) ^ 9223372036854775807"));
        assertEquals(1, evaluator.evaluate("(-1) ^ 9223372036854775806"));
    }
}
