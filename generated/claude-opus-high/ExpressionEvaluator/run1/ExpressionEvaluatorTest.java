package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ExpressionEvaluatorTest {

    private ExpressionEvaluator evaluator;

    @BeforeEach
    void setUp() {
        evaluator = new ExpressionEvaluator();
    }

    private static String nested(int depth, String inner) {
        return "(".repeat(depth) + inner + ")".repeat(depth);
    }

    // ------------------------------------------------------------------
    // Constructor
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Constructor")
    class ConstructorTests {

        @Test
        void nullMapThrowsNullPointerException() {
            assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(null));
        }

        @Test
        void nullKeyThrowsNullPointerException() {
            Map<String, Long> vars = new HashMap<>();
            vars.put(null, 1L);
            assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(vars));
        }

        @Test
        void nullValueThrowsNullPointerException() {
            Map<String, Long> vars = new HashMap<>();
            vars.put("x", null);
            assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(vars));
        }

        @Test
        void variableMapIsDefensivelyCopied() {
            Map<String, Long> vars = new HashMap<>();
            vars.put("x", 1L);
            ExpressionEvaluator ev = new ExpressionEvaluator(vars);

            vars.put("x", 2L);
            vars.put("y", 3L);

            assertEquals(1L, ev.evaluate("x"));
            assertThrows(IllegalArgumentException.class, () -> ev.evaluate("y"));
        }

        @Test
        void defaultConstructorHasNoVariables() {
            IllegalArgumentException ex =
                    assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("x"));
            assertTrue(ex.getMessage().contains("unknown variable 'x'"), ex.getMessage());
        }

        @Test
        void emptyMapIsAccepted() {
            ExpressionEvaluator ev = new ExpressionEvaluator(Map.of());
            assertEquals(3L, ev.evaluate("1 + 2"));
        }
    }

    // ------------------------------------------------------------------
    // Basic arithmetic, precedence and associativity
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Arithmetic and precedence")
    class ArithmeticTests {

        @ParameterizedTest(name = "{0} = {1}")
        @CsvSource({
                "42, 42",
                "0, 0",
                "1 + 2, 3",
                "5 - 8, -3",
                "6 * 7, 42",
                "20 / 4, 5",
                "17 % 5, 2",
                "2 + 3 * 4, 14",
                "2 * 3 + 4, 10",
                "(2 + 3) * 4, 20",
                "10 - 4 - 3, 3",
                "1 - 2 + 3, 2",
                "100 / 10 / 5, 2",
                "10 / 3 * 3, 9",
                "10 % 3 * 2, 2",
                "2 * 3 % 4, 2",
                "8 - 6 / 2, 5",
                "((2 + 3) * (4 - 1)), 15",
                "007, 7",
                "0000000000000000000000000042, 42"
        })
        void evaluatesArithmetic(String expression, long expected) {
            assertEquals(expected, evaluator.evaluate(expression));
        }

        @ParameterizedTest(name = "{0} = {1}")
        @CsvSource({
                "-7 / 2, -3",
                "7 / -2, -3",
                "-7 / -2, 3",
                "(-7) / 2, -3",
                "7 / 2, 3",
                "-7 % 3, -1",
                "7 % -3, 1",
                "-7 % -3, -1",
                "7 % 3, 1",
                "0 / 5, 0",
                "0 % 5, 0",
                "3 / 5, 0",
                "-3 / 5, 0"
        })
        void divisionTruncatesAndModuloTakesDividendSign(String expression, long expected) {
            assertEquals(expected, evaluator.evaluate(expression));
        }

        @ParameterizedTest(name = "{0} throws ArithmeticException")
        @ValueSource(strings = {
                "1 / 0",
                "0 / 0",
                "-1 / 0",
                "1 % 0",
                "-1 % 0",
                "0 % 0",
                "5 / (3 - 3)",
                "5 % (2 * 0)",
                "0 * (1 / 0)"
        })
        void divisionByZeroThrows(String expression) {
            ArithmeticException ex =
                    assertThrows(ArithmeticException.class, () -> evaluator.evaluate(expression));
            assertEquals("division by zero", ex.getMessage());
        }

        @Test
        void evaluatorIsReusable() {
            assertEquals(2L, evaluator.evaluate("1 + 1"));
            assertEquals(6L, evaluator.evaluate("2 * 3"));
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("1 / 0"));
            assertEquals(9L, evaluator.evaluate("3 * 3"));
        }
    }

    // ------------------------------------------------------------------
    // Unary operators
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Unary operators")
    class UnaryTests {

        @ParameterizedTest(name = "{0} = {1}")
        @CsvSource({
                "-5, -5",
                "+5, 5",
                "--5, 5",
                "- - 5, 5",
                "-+-5, 5",
                "+-+5, -5",
                "2 - -3, 5",
                "2--3, 5",
                "2 * -3, -6",
                "-2 * 3, -6",
                "1 ++ 2, 3",
                "-(2 + 3), -5",
                "-(-(4)), 4",
                "-0, 0"
        })
        void evaluatesUnaryOperators(String expression, long expected) {
            assertEquals(expected, evaluator.evaluate(expression));
        }
    }

    // ------------------------------------------------------------------
    // Exponentiation
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Exponentiation")
    class PowerTests {

        @ParameterizedTest(name = "{0} = {1}")
        @CsvSource({
                "2 ^ 10, 1024",
                "2 ^ 0, 1",
                "0 ^ 0, 1",
                "0 ^ 5, 0",
                "1 ^ 100, 1",
                "(-1) ^ 3, -1",
                "(-1) ^ 4, 1",
                "(-1) ^ 0, 1",
                "(-3) ^ 3, -27",
                "2 ^ 3 ^ 2, 512",
                "(2 ^ 3) ^ 2, 64",
                "2 ^ 2 ^ 0, 2",
                "-2 ^ 2, -4",
                "(-2) ^ 2, 4",
                "-3 ^ 2, -9",
                "-1 ^ 2, -1",
                "2 * -3 ^ 2, -18",
                "0 - 2 ^ 2, -4",
                "2 ^ 3 * 2, 16",
                "2 * 3 ^ 2, 18",
                "2 ^ 3 + 1, 9",
                "2 ^ (1 + 2), 8",
                "2 ^ +3, 8",
                "2 ^ - -2, 4",
                "2 ^ 62, 4611686018427387904",
                "10 ^ 18, 1000000000000000000",
                "(-2) ^ 63, -9223372036854775808"
        })
        void evaluatesPowers(String expression, long expected) {
            assertEquals(expected, evaluator.evaluate(expression));
        }

        @Test
        void documentedExampleWithVariable() {
            ExpressionEvaluator ev = new ExpressionEvaluator(Map.of("x", 1L));
            assertEquals(32L, ev.evaluate("2 * (x + 3) ^ 2"));
        }

        @ParameterizedTest(name = "{0} throws negative exponent")
        @ValueSource(strings = {
                "2 ^ -1",
                "0 ^ -1",
                "1 ^ -1",
                "(-1) ^ -2",
                "2 ^ (0 - 1)",
                "2 ^ -2 ^ 2"
        })
        void negativeExponentThrows(String expression) {
            ArithmeticException ex =
                    assertThrows(ArithmeticException.class, () -> evaluator.evaluate(expression));
            assertTrue(ex.getMessage().startsWith("negative exponent"), ex.getMessage());
        }

        @ParameterizedTest(name = "{0} overflows")
        @ValueSource(strings = {
                "2 ^ 63",
                "-2 ^ 63",
                "(-2) ^ 64",
                "10 ^ 19",
                "3 ^ 40",
                "2 ^ 9223372036854775807"
        })
        void powerOverflowThrows(String expression) {
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate(expression));
        }

        @ParameterizedTest(name = "{0} = {1} quickly")
        @CsvSource({
                "1 ^ 9223372036854775807, 1",
                "0 ^ 9223372036854775807, 0",
                "(-1) ^ 9223372036854775807, -1",
                "(-1) ^ 9223372036854775806, 1"
        })
        void trivialBasesWithHugeExponentsAreFast(String expression, long expected) {
            assertTimeout(Duration.ofSeconds(2),
                    () -> assertEquals(expected, evaluator.evaluate(expression)));
        }
    }

    // ------------------------------------------------------------------
    // Overflow and long boundaries
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Overflow and boundaries")
    class OverflowTests {

        @ParameterizedTest(name = "{0} = {1}")
        @CsvSource({
                "9223372036854775807, 9223372036854775807",
                "-9223372036854775807, -9223372036854775807",
                "-9223372036854775807 - 1, -9223372036854775808",
                "(-9223372036854775807 - 1) % -1, 0",
                "9223372036854775807 - 9223372036854775807, 0",
                "4611686018427387903 + 4611686018427387904, 9223372036854775807"
        })
        void evaluatesBoundaryValues(String expression, long expected) {
            assertEquals(expected, evaluator.evaluate(expression));
        }

        @ParameterizedTest(name = "{0} overflows")
        @ValueSource(strings = {
                "9223372036854775807 + 1",
                "-9223372036854775807 - 2",
                "9223372036854775807 * 2",
                "-9223372036854775807 * 2",
                "4611686018427387904 + 4611686018427387904",
                "(-9223372036854775807 - 1) / -1",
                "-(-9223372036854775807 - 1)",
                "(-9223372036854775807 - 1) * -1"
        })
        void overflowThrowsArithmeticException(String expression) {
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate(expression));
        }

        @ParameterizedTest(name = "{0} is too large")
        @ValueSource(strings = {
                "9223372036854775808",
                "-9223372036854775808",
                "99999999999999999999",
                "1 + 9223372036854775808"
        })
        void literalTooLargeIsSyntaxError(String expression) {
            IllegalArgumentException ex =
                    assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(expression));
            assertTrue(ex.getMessage().contains("number too large"), ex.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // Variables
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Variables")
    class VariableTests {

        @Test
        void resolvesVariables() {
            ExpressionEvaluator ev = new ExpressionEvaluator(Map.of("x", 5L, "y", -3L));
            assertEquals(2L, ev.evaluate("x + y"));
            assertEquals(-15L, ev.evaluate("x * y"));
            assertEquals(25L, ev.evaluate("x ^ 2"));
            assertEquals(-1L, ev.evaluate("x / y"));
        }

        @Test
        void identifiersMayContainUnderscoresAndDigits() {
            ExpressionEvaluator ev = new ExpressionEvaluator(Map.of("_tmp1", 4L, "rate_2", 3L));
            assertEquals(12L, ev.evaluate("_tmp1 * rate_2"));
        }

        @Test
        void identifiersAreCaseSensitive() {
            ExpressionEvaluator ev = new ExpressionEvaluator(Map.of("x", 5L));
            IllegalArgumentException ex =
                    assertThrows(IllegalArgumentException.class, () -> ev.evaluate("X"));
            assertTrue(ex.getMessage().contains("unknown variable 'X'"), ex.getMessage());
        }

        @Test
        void identifierIsReadGreedily() {
            ExpressionEvaluator ev = new ExpressionEvaluator(Map.of("x", 1L));
            IllegalArgumentException ex =
                    assertThrows(IllegalArgumentException.class, () -> ev.evaluate("x2"));
            assertTrue(ex.getMessage().contains("unknown variable 'x2'"), ex.getMessage());
        }

        @Test
        void unknownVariableMessage() {
            IllegalArgumentException ex =
                    assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("z"));
            assertEquals("unknown variable 'z' at position 1", ex.getMessage());
        }

        @Test
        void implicitMultiplicationIsNotSupported() {
            ExpressionEvaluator ev = new ExpressionEvaluator(Map.of("x", 2L));
            assertThrows(IllegalArgumentException.class, () -> ev.evaluate("2x"));
            assertThrows(IllegalArgumentException.class, () -> ev.evaluate("x(2)"));
        }

        @Test
        void extremeVariableValues() {
            ExpressionEvaluator ev = new ExpressionEvaluator(
                    Map.of("max", Long.MAX_VALUE, "min", Long.MIN_VALUE));
            assertEquals(Long.MAX_VALUE, ev.evaluate("max"));
            assertEquals(Long.MIN_VALUE, ev.evaluate("min"));
            assertEquals(-1L, ev.evaluate("max + min"));
            assertEquals(0L, ev.evaluate("min % -1"));
            assertThrows(ArithmeticException.class, () -> ev.evaluate("max + 1"));
            assertThrows(ArithmeticException.class, () -> ev.evaluate("min - 1"));
            assertThrows(ArithmeticException.class, () -> ev.evaluate("-min"));
            assertThrows(ArithmeticException.class, () -> ev.evaluate("min / -1"));
            assertThrows(ArithmeticException.class, () -> ev.evaluate("min * -1"));
        }

        @Test
        void divisionByZeroVariable() {
            ExpressionEvaluator ev = new ExpressionEvaluator(Map.of("zero", 0L));
            assertThrows(ArithmeticException.class, () -> ev.evaluate("1 / zero"));
            assertThrows(ArithmeticException.class, () -> ev.evaluate("1 % zero"));
            assertEquals(1L, ev.evaluate("zero ^ zero"));
        }
    }

    // ------------------------------------------------------------------
    // Whitespace
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Whitespace")
    class WhitespaceTests {

        @Test
        void spacesAndTabsAreIgnored() {
            assertEquals(3L, evaluator.evaluate("\t1\t+\t2\t"));
            assertEquals(9L, evaluator.evaluate("  ( 1 +  2 ) * 3  "));
            assertEquals(-4L, evaluator.evaluate(" -  2 ^  2"));
            assertEquals(3L, evaluator.evaluate("1+2"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"1 +\n2", "1\n", "1\r\n+ 2", "1\u00A0+ 2"})
        void otherWhitespaceIsNotIgnored(String expression) {
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(expression));
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {" ", "\t", "  \t  ", "\n"})
        void nullOrBlankExpressionThrows(String expression) {
            IllegalArgumentException ex =
                    assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(expression));
            assertEquals("expression is empty", ex.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // Syntax errors
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Syntax errors")
    class SyntaxErrorTests {

        @ParameterizedTest(name = "\"{0}\" is a syntax error")
        @ValueSource(strings = {
                "1 +",
                "+",
                "-",
                "(",
                ")",
                "()",
                "(1 + 2",
                "((1)",
                "1 + 2)",
                "(1))",
                "1 2",
                "2 (3)",
                "1 $ 2",
                "* 3",
                "1 ** 2",
                "1 + * 2",
                "1 +-",
                "2 ^",
                "2 ^ ^ 3",
                "1.5",
                "1,000",
                "2x",
                "abc"
        })
        void syntaxErrorsThrowIllegalArgumentException(String expression) {
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(expression));
        }

        @Test
        void trailingTokenMessageIncludesPosition() {
            IllegalArgumentException ex =
                    assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("1 + 2)"));
            assertEquals("unexpected ')' at position 5", ex.getMessage());
        }

        @Test
        void missingClosingParenthesisMessage() {
            IllegalArgumentException ex =
                    assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("(1 + 2"));
            assertTrue(ex.getMessage().contains("missing ')'"), ex.getMessage());
        }

        @Test
        void unexpectedEndMessage() {
            IllegalArgumentException ex =
                    assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("1 + "));
            assertTrue(ex.getMessage().startsWith("unexpected end of expression"), ex.getMessage());
        }

        @Test
        void unexpectedCharacterMessage() {
            IllegalArgumentException ex =
                    assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("1 $ 2"));
            assertTrue(ex.getMessage().contains("unexpected '$'"), ex.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // Nesting depth
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Nesting depth")
    class DepthTests {

        @Test
        void maxDepthConstant() {
            assertEquals(32, ExpressionEvaluator.MAX_DEPTH);
        }

        @Test
        void shallowNesting() {
            assertEquals(1L, evaluator.evaluate("((1))"));
        }

        @Test
        void nestingAtMaxDepthIsAllowed() {
            assertEquals(7L, evaluator.evaluate(nested(ExpressionEvaluator.MAX_DEPTH, "7")));
        }

        @Test
        void nestingBeyondMaxDepthThrows() {
            String expr = nested(ExpressionEvaluator.MAX_DEPTH + 1, "7");
            IllegalArgumentException ex =
                    assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(expr));
            assertTrue(ex.getMessage().contains("nested deeper than 32"), ex.getMessage());
        }

        @Test
        void siblingGroupsDoNotAccumulateDepth() {
            String group1 = nested(ExpressionEvaluator.MAX_DEPTH, "1");
            String group2 = nested(ExpressionEvaluator.MAX_DEPTH, "2");
            assertEquals(3L, evaluator.evaluate(group1 + " + " + group2));
        }

        @Test
        void depthResetsAfterDepthError() {
            assertThrows(IllegalArgumentException.class,
                    () -> evaluator.evaluate(nested(ExpressionEvaluator.MAX_DEPTH + 1, "1")));
            assertEquals(1L, evaluator.evaluate(nested(ExpressionEvaluator.MAX_DEPTH, "1")));
        }

        @Test
        void depthResetsAfterMissingParenthesis() {
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("((((1"));
            assertEquals(5L, evaluator.evaluate(nested(ExpressionEvaluator.MAX_DEPTH, "5")));
        }
    }
}
