package edu.neu.testgen;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ExpressionEvaluatorTest {

    @Nested
    @DisplayName("Constructor Tests")
    class ConstructorTests {

        @Test
        void defaultConstructorInitializesEmptyVariables() {
            ExpressionEvaluator evaluator = new ExpressionEvaluator();
            assertEquals(42L, evaluator.evaluate("42"));
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("x"));
        }

        @Test
        void constructorRejectsNullMap() {
            assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(null));
        }

        @Test
        void constructorRejectsNullKey() {
            Map<String, Long> map = new HashMap<>();
            map.put(null, 10L);
            assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(map));
        }

        @Test
        void constructorRejectsNullValue() {
            Map<String, Long> map = new HashMap<>();
            map.put("a", null);
            assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(map));
        }

        @Test
        void variablesMapIsDefensivelyCopied() {
            Map<String, Long> map = new HashMap<>();
            map.put("x", 5L);
            ExpressionEvaluator evaluator = new ExpressionEvaluator(map);
            map.put("x", 100L);
            map.put("y", 20L);
            assertEquals(5L, evaluator.evaluate("x"));
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("y"));
        }
    }

    @Nested
    @DisplayName("Arithmetic Operations and Precedence")
    class ArithmeticTests {

        private final ExpressionEvaluator evaluator = new ExpressionEvaluator();

        @ParameterizedTest(name = "\"{0}\" should evaluate to {1}")
        @CsvSource({
                "'0', 0",
                "'12345678901234', 12345678901234",
                "'1 + 2 + 3', 6",
                "'10 - 4 - 2', 4",
                "'2 * 3 * 4', 24",
                "'20 / 4 / 2', 2",
                "'2 + 3 * 4', 14",
                "'2 * 3 + 4', 10",
                "'10 - 2 * 3 + 4 / 2', 6",
                "'17 % 5', 2",
                "'-7 % 3', -1",
                "'7 % -3', 1",
                "'-7 % -3', -1",
                "'-7 / 2', -3",
                "'7 / -2', -3",
                "'-7 / -2', 3",
                "'2 ^ 3', 8",
                "'2 ^ 3 ^ 2', 512",
                "'2 ^ 0', 1",
                "'0 ^ 0', 1",
                "'0 ^ 5', 0",
                "'1 ^ 999999', 1",
                "'(-1) ^ 0', 1",
                "'(-1) ^ 1', -1",
                "'(-1) ^ 2', 1",
                "'(-1) ^ 3', -1",
                "'(-1) ^ 1000', 1",
                "'(-1) ^ 1001', -1",
                "'-2 ^ 2', -4",
                "'(-2) ^ 2', 4",
                "'+5', 5",
                "'- -5', 5",
                "'- + - 7', 7",
                "'-(3 + 4)', -7",
                "'2 * (x + 3) ^ 2', 72"
        })
        void evaluatesBasicAndPrecedenceExpressions(String expr, long expected) {
            ExpressionEvaluator eval = expr.contains("x")
                    ? new ExpressionEvaluator(Map.of("x", 3L))
                    : evaluator;
            assertEquals(expected, eval.evaluate(expr));
        }

        @Test
        void evaluatesChainedUnaryOperators() {
            assertEquals(-5L, evaluator.evaluate("-+-+ -5"));
            assertEquals(16L, evaluator.evaluate("-(-2 ^ 4)"));
        }

        @Test
        void ignoresSpacesAndTabs() {
            assertEquals(14L, evaluator.evaluate("\t 2 \t+  3\t *  4 \t"));
        }
    }

    @Nested
    @DisplayName("Identifiers and Variables")
    class VariableTests {

        @Test
        void evaluatesSingleAndMultiCharIdentifiers() {
            Map<String, Long> vars = Map.of(
                    "a", 10L,
                    "_foo", 20L,
                    "var_123", 30L,
                    "A", 40L
            );
            ExpressionEvaluator evaluator = new ExpressionEvaluator(vars);

            assertEquals(10L, evaluator.evaluate("a"));
            assertEquals(20L, evaluator.evaluate("_foo"));
            assertEquals(30L, evaluator.evaluate("var_123"));
            assertEquals(40L, evaluator.evaluate("A"));
            assertEquals(50L, evaluator.evaluate("a + A"));
        }

        @Test
        void throwsOnUnknownVariable() {
            ExpressionEvaluator evaluator = new ExpressionEvaluator(Map.of("known", 1L));
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("unknown"));
            assertEquals("unknown variable 'unknown' at position 7", ex.getMessage());
        }

        @Test
        void identifiersAreCaseSensitive() {
            ExpressionEvaluator evaluator = new ExpressionEvaluator(Map.of("val", 1L));
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("VAL"));
        }
    }

    @Nested
    @DisplayName("Parentheses and Nesting")
    class ParenthesesTests {

        private final ExpressionEvaluator evaluator = new ExpressionEvaluator();

        @Test
        void evaluatesNestedParenthesesUpToMaxDepth() {
            int depth = ExpressionEvaluator.MAX_DEPTH;
            String expr = "(".repeat(depth) + "42" + ")".repeat(depth);
            assertEquals(42L, evaluator.evaluate(expr));
        }

        @Test
        void throwsWhenParenthesesExceedMaxDepth() {
            int depth = ExpressionEvaluator.MAX_DEPTH + 1;
            String expr = "(".repeat(depth) + "1" + ")".repeat(depth);
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(expr));
            assertEquals("parentheses nested deeper than 32 at position 33", ex.getMessage());
        }

        @Test
        void throwsOnMissingClosingParenthesis() {
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("(1 + 2"));
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("((1 + 2)"));
        }

        @Test
        void resetsDepthAcrossMultipleEvaluations() {
            String maxNested = "(".repeat(ExpressionEvaluator.MAX_DEPTH) + "7" + ")".repeat(ExpressionEvaluator.MAX_DEPTH);
            assertEquals(7L, evaluator.evaluate(maxNested));
            assertEquals(7L, evaluator.evaluate(maxNested));
        }
    }

    @Nested
    @DisplayName("Syntax Errors and Invalid Inputs")
    class SyntaxErrorTests {

        private final ExpressionEvaluator evaluator = new ExpressionEvaluator();

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {"   ", "\t\t", " \t "})
        void throwsOnNullOrBlank(String expr) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(expr));
            assertEquals("expression is empty", ex.getMessage());
        }

        @ParameterizedTest
        @ValueSource(strings = {
                "1 +",
                "(",
                "2 ^",
                "* 3",
                "/ 2",
                "%",
                "^ 2"
        })
        void throwsOnUnexpectedEndOfExpressionOrUnexpectedChar(String expr) {
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(expr));
        }

        @ParameterizedTest
        @ValueSource(strings = {
                "1 + 2 3",
                "1 + 2)",
                "1 2",
                "5 @ 3",
                "3.14",
                "$var"
        })
        void throwsOnTrailingOrUnexpectedTokens(String expr) {
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(expr));
        }

        @Test
        void throwsOnNumericLiteralOverflowingLong() {
            String tooBig = "9223372036854775808"; // Long.MAX_VALUE + 1
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(tooBig));
            assertEquals("number too large: 9223372036854775808 at position 19", ex.getMessage());
        }

        @Test
        void acceptsLongMaxAndMinBoundaryLiterals() {
            assertEquals(Long.MAX_VALUE, evaluator.evaluate(String.valueOf(Long.MAX_VALUE)));
            assertEquals(Long.MIN_VALUE, evaluator.evaluate("-" + Long.MAX_VALUE + " - 1"));
        }
    }

    @Nested
    @DisplayName("Arithmetic Exceptions: Overflows, Division by Zero, Negative Exponent")
    class ArithmeticExceptionTests {

        private final ExpressionEvaluator evaluator = new ExpressionEvaluator();

        @Test
        void throwsOnDivisionByZero() {
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("10 / 0"));
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("10 % 0"));
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("10 / (5 - 5)"));
        }

        @Test
        void throwsOnNegativeExponent() {
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("2 ^ -1"));
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("0 ^ -2"));
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("(-1) ^ -3"));
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("1 ^ -5"));
        }

        @Test
        void throwsOnAdditionOverflow() {
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate(Long.MAX_VALUE + " + 1"));
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("-" + Long.MAX_VALUE + " + -2"));
        }

        @Test
        void throwsOnSubtractionOverflow() {
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("-" + Long.MAX_VALUE + " - 2"));
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate(Long.MAX_VALUE + " - -1"));
        }

        @Test
        void throwsOnMultiplicationOverflow() {
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate(Long.MAX_VALUE + " * 2"));
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate(Long.MIN_VALUE + " * -1"));
        }

        @Test
        void throwsOnUnaryNegationOverflow() {
            // Unary negation of Long.MIN_VALUE (-9223372036854775808) overflows
            ExpressionEvaluator eval = new ExpressionEvaluator(Map.of("min", Long.MIN_VALUE));
            assertThrows(ArithmeticException.class, () -> eval.evaluate("-min"));
        }

        @Test
        void throwsOnDivisionOverflowMinLongDividedByMinusOne() {
            ExpressionEvaluator eval = new ExpressionEvaluator(Map.of("min", Long.MIN_VALUE));
            assertThrows(ArithmeticException.class, () -> eval.evaluate("min / -1"));
        }

        @Test
        void throwsOnExponentiationOverflow() {
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("2 ^ 63"));
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("3 ^ 40"));
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("(-2) ^ 63"));
        }
    }
}
