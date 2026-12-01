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
    @DisplayName("Constructor and Variable Validation")
    class ConstructorTests {

        @Test
        void testDefaultConstructor() {
            ExpressionEvaluator evaluator = new ExpressionEvaluator();
            assertEquals(7L, evaluator.evaluate("3 + 4"));
        }

        @Test
        void testNullMapThrowsNullPointerException() {
            assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(null));
        }

        @Test
        void testMapWithNullKeyThrowsNullPointerException() {
            Map<String, Long> map = new HashMap<>();
            map.put(null, 42L);
            assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(map));
        }

        @Test
        void testMapWithNullValueThrowsNullPointerException() {
            Map<String, Long> map = new HashMap<>();
            map.put("x", null);
            assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(map));
        }

        @Test
        void testEvaluatorImmunityToExternalMapModifications() {
            Map<String, Long> mutableMap = new HashMap<>();
            mutableMap.put("x", 10L);
            ExpressionEvaluator evaluator = new ExpressionEvaluator(mutableMap);

            mutableMap.put("x", 20L);
            mutableMap.put("y", 30L);

            assertEquals(10L, evaluator.evaluate("x"));
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("y"));
        }
    }

    @Nested
    @DisplayName("Basic Arithmetic and Operator Precedence")
    class ArithmeticTests {

        private final ExpressionEvaluator evaluator = new ExpressionEvaluator();

        @ParameterizedTest(name = "{0} = {1}")
        @CsvSource({
                "0, 0",
                "42, 42",
                "1 + 2 + 3, 6",
                "10 - 4 - 2, 4",
                "2 * 3 * 4, 24",
                "100 / 5 / 2, 10",
                "17 % 5, 2",
                "2 + 3 * 4, 14",
                "(2 + 3) * 4, 20",
                "10 - 2 * 3, 4",
                "20 / 4 * 2, 10",
                "19 % 4 * 2, 6",
                "2 * 3 + 4 * 5, 26"
        })
        void testBasicArithmetic(String expr, long expected) {
            assertEquals(expected, evaluator.evaluate(expr));
        }

        @Test
        void testDivisionTruncationTowardZero() {
            assertEquals(3L, evaluator.evaluate("7 / 2"));
            assertEquals(-3L, evaluator.evaluate("-7 / 2"));
            assertEquals(-3L, evaluator.evaluate("7 / -2"));
            assertEquals(3L, evaluator.evaluate("-7 / -2"));
        }

        @Test
        void testModuloSignOfDividend() {
            assertEquals(1L, evaluator.evaluate("7 % 3"));
            assertEquals(-1L, evaluator.evaluate("-7 % 3"));
            assertEquals(1L, evaluator.evaluate("7 % -3"));
            assertEquals(-1L, evaluator.evaluate("-7 % -3"));
        }

        @Test
        void testWhitespaceIgnored() {
            assertEquals(15L, evaluator.evaluate("  \t 3  + \t 4 * 3 \t "));
        }
    }

    @Nested
    @DisplayName("Unary Operators and Exponentiation")
    class UnaryAndPowerTests {

        private final ExpressionEvaluator evaluator = new ExpressionEvaluator();

        @Test
        void testMultipleUnaryOperators() {
            assertEquals(5L, evaluator.evaluate("+5"));
            assertEquals(-5L, evaluator.evaluate("-5"));
            assertEquals(5L, evaluator.evaluate("--5"));
            assertEquals(-5L, evaluator.evaluate("---5"));
            assertEquals(5L, evaluator.evaluate("+-+--5"));
            assertEquals(2L, evaluator.evaluate("5 + -3"));
            assertEquals(8L, evaluator.evaluate("5 - -3"));
        }

        @Test
        void testExponentiationRightAssociativity() {
            // 2 ^ 3 ^ 2 == 2 ^ (3 ^ 2) == 2 ^ 9 == 512
            assertEquals(512L, evaluator.evaluate("2 ^ 3 ^ 2"));
            // (2 ^ 3) ^ 2 == 8 ^ 2 == 64
            assertEquals(64L, evaluator.evaluate("(2 ^ 3) ^ 2"));
        }

        @Test
        void testUnaryBindsLooserThanPower() {
            // -2 ^ 2 == -(2 ^ 2) == -4
            assertEquals(-4L, evaluator.evaluate("-2 ^ 2"));
            // (-2) ^ 2 == 4
            assertEquals(4L, evaluator.evaluate("(-2) ^ 2"));
            // -2 ^ 3 == -(2 ^ 3) == -8
            assertEquals(-8L, evaluator.evaluate("-2 ^ 3"));
        }

        @Test
        void testSpecialBasesForPower() {
            // Base 0
            assertEquals(1L, evaluator.evaluate("0 ^ 0"));
            assertEquals(0L, evaluator.evaluate("0 ^ 5"));
            assertEquals(0L, evaluator.evaluate("0 ^ 100"));

            // Base 1
            assertEquals(1L, evaluator.evaluate("1 ^ 0"));
            assertEquals(1L, evaluator.evaluate("1 ^ 1000"));

            // Base -1
            assertEquals(1L, evaluator.evaluate("(-1) ^ 0"));
            assertEquals(-1L, evaluator.evaluate("(-1) ^ 1"));
            assertEquals(1L, evaluator.evaluate("(-1) ^ 2"));
            assertEquals(-1L, evaluator.evaluate("(-1) ^ 99"));
            assertEquals(1L, evaluator.evaluate("(-1) ^ 100"));
        }

        @Test
        void testPositiveExponentLoop() {
            assertEquals(1L, evaluator.evaluate("5 ^ 0"));
            assertEquals(5L, evaluator.evaluate("5 ^ 1"));
            assertEquals(25L, evaluator.evaluate("5 ^ 2"));
            assertEquals(125L, evaluator.evaluate("5 ^ 3"));
            assertEquals(1024L, evaluator.evaluate("2 ^ 10"));
        }
    }

    @Nested
    @DisplayName("Variables and Identifiers")
    class VariableTests {

        private final ExpressionEvaluator evaluator = new ExpressionEvaluator(Map.of(
                "x", 10L,
                "y", -3L,
                "_var1", 2L,
                "Case_Sensitive", 100L,
                "case_sensitive", 200L
        ));

        @Test
        void testVariableResolution() {
            assertEquals(10L, evaluator.evaluate("x"));
            assertEquals(-3L, evaluator.evaluate("y"));
            assertEquals(7L, evaluator.evaluate("x + y"));
            assertEquals(400L, evaluator.evaluate("x * _var1 ^ 2 * y + 520"));
        }

        @Test
        void testCaseSensitivity() {
            assertEquals(100L, evaluator.evaluate("Case_Sensitive"));
            assertEquals(200L, evaluator.evaluate("case_sensitive"));
        }

        @Test
        void testUnknownVariableThrowsException() {
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("z"));
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("x + unknown"));
        }
    }

    @Nested
    @DisplayName("Parentheses and Nesting Limits")
    class ParenthesesTests {

        private final ExpressionEvaluator evaluator = new ExpressionEvaluator();

        @Test
        void testRedundantParentheses() {
            assertEquals(42L, evaluator.evaluate("((((42))))"));
        }

        @Test
        void testMaxDepthAllowed() {
            String open = "(".repeat(ExpressionEvaluator.MAX_DEPTH);
            String close = ")".repeat(ExpressionEvaluator.MAX_DEPTH);
            assertEquals(1L, evaluator.evaluate(open + "1" + close));
        }

        @Test
        void testExceedingMaxDepthThrowsException() {
            int depth = ExpressionEvaluator.MAX_DEPTH + 1;
            String open = "(".repeat(depth);
            String close = ")".repeat(depth);
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(open + "1" + close));
        }

        @Test
        void testSequentialNestingResetsDepth() {
            String expr1 = "(".repeat(ExpressionEvaluator.MAX_DEPTH) + "1" + ")".repeat(ExpressionEvaluator.MAX_DEPTH);
            String expr2 = "(".repeat(ExpressionEvaluator.MAX_DEPTH) + "2" + ")".repeat(ExpressionEvaluator.MAX_DEPTH);
            assertEquals(3L, evaluator.evaluate(expr1 + " + " + expr2));
        }

        @Test
        void testUnbalancedParentheses() {
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("(1 + 2"));
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("((1 + 2)"));
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("1 + 2)"));
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("()"));
        }
    }

    @Nested
    @DisplayName("Syntax and Lexer Errors")
    class SyntaxErrorTests {

        private final ExpressionEvaluator evaluator = new ExpressionEvaluator();

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {"   ", "\t", "\t  \t"})
        void testBlankOrNullExpressionsThrowException(String expr) {
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(expr));
        }

        @ParameterizedTest
        @ValueSource(strings = {
                "1 +",
                "+",
                "-",
                "* 3",
                "/ 2",
                "2 ^",
                "1 + * 2",
                "1 + / 2",
                "1 2",
                "1 + 2 @ 3",
                "1 + 2 # 3",
                "1 & 2",
                "1 = 2",
                "1 + 2 garbage"
        })
        void testInvalidSyntaxThrowsException(String expr) {
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(expr));
        }

        @Test
        void testNumericLiteralTooLargeForLong() {
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("9999999999999999999999999999999999"));
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("9223372036854775808")); // Long.MAX_VALUE + 1
        }

        @Test
        void testMaxLongLiteralParsesSuccessfully() {
            assertEquals(Long.MAX_VALUE, evaluator.evaluate("9223372036854775807"));
        }
    }

    @Nested
    @DisplayName("Arithmetic Exceptions: Overflow, Divide-by-Zero, and Exponent")
    class ArithmeticExceptionTests {

        private final ExpressionEvaluator evaluator = new ExpressionEvaluator();

        @Test
        void testAdditionOverflow() {
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate(Long.MAX_VALUE + " + 1"));
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("-" + Long.MAX_VALUE + " + -2"));
        }

        @Test
        void testSubtractionOverflow() {
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate(Long.MIN_VALUE + " - 1"));
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("-" + Long.MAX_VALUE + " - 2"));
        }

        @Test
        void testMultiplicationOverflow() {
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate(Long.MAX_VALUE + " * 2"));
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate(Long.MIN_VALUE + " * 2"));
        }

        @Test
        void testNegationOverflow() {
            // -Long.MIN_VALUE overflows
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("-(" + Long.MIN_VALUE + ")"));
        }

        @Test
        void testDivisionByZero() {
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("10 / 0"));
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("0 / 0"));
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("5 / (2 - 2)"));
        }

        @Test
        void testModuloByZero() {
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("10 % 0"));
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("0 % 0"));
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("5 % (3 - 3)"));
        }

        @Test
        void testDivisionOverflowLongMinValueDividedByMinusOne() {
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate(Long.MIN_VALUE + " / -1"));
        }

        @Test
        void testNegativeExponentThrowsException() {
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("2 ^ -1"));
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("10 ^ -5"));
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("0 ^ -1"));
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("1 ^ -1"));
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("(-1) ^ -1"));
        }

        @Test
        void testPowerOverflow() {
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("2 ^ 63"));
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("3 ^ 40"));
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("(-2) ^ 63"));
        }
    }
}
