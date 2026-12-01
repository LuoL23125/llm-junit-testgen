package edu.neu.testgen;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
    // Normal behaviour
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Basic arithmetic and precedence")
    class Arithmetic {

        @ParameterizedTest(name = "{0} = {1}")
        @CsvSource(delimiter = '|', value = {
                "0                | 0",
                "42               | 42",
                "007              | 7",
                "1 + 2            | 3",
                "10 - 3 - 2       | 5",
                "2 * 3            | 6",
                "100 / 10 / 5     | 2",
                "17 % 5           | 2",
                "2 * 3 % 4        | 2",
                "2 + 3 * 4        | 14",
                "(2 + 3) * 4      | 20",
                "2 * 3 + 4 * 5    | 26",
                "10 - 2 * 3       | 4",
                "((1))            | 1",
                "(1) + (2)        | 3",
                "1+2*3-4/2        | 5",
                "9223372036854775807 | 9223372036854775807"
        })
        void evaluatesSimpleExpressions(String expression, long expected) {
            assertEquals(expected, evaluator.evaluate(expression));
        }

        @ParameterizedTest(name = "{0} = {1}")
        @CsvSource(delimiter = '|', value = {
                "7 / 2     | 3",
                "-7 / 2    | -3",
                "7 / -2    | -3",
                "-7 / -2   | 3",
                "7 % 3     | 1",
                "-7 % 3    | -1",
                "7 % -3    | 1",
                "-7 % -3   | -1",
                "0 / 5     | 0",
                "0 % 5     | 0"
        })
        void divisionAndModuloFollowJavaSemantics(String expression, long expected) {
            assertEquals(expected, evaluator.evaluate(expression));
        }

        @Test
        void evaluatorIsReusable() {
            assertEquals(3, evaluator.evaluate("1 + 2"));
            assertEquals(10, evaluator.evaluate("5 * 2"));
            assertEquals(3, evaluator.evaluate("1 + 2"));
        }
    }

    @Nested
    @DisplayName("Unary operators")
    class Unary {

        @ParameterizedTest(name = "{0} = {1}")
        @CsvSource(delimiter = '|', value = {
                "-5          | -5",
                "+5          | 5",
                "--5         | 5",
                "- - 5       | 5",
                "+-+1        | -1",
                "-(2 + 3)    | -5",
                "3 - -2      | 5",
                "3 + -2      | 1",
                "2 * -3      | -6",
                "-2 * -3     | 6"
        })
        void unaryOperators(String expression, long expected) {
            assertEquals(expected, evaluator.evaluate(expression));
        }
    }

    @Nested
    @DisplayName("Exponentiation")
    class Power {

        @ParameterizedTest(name = "{0} = {1}")
        @CsvSource(delimiter = '|', value = {
                "2 ^ 3                       | 8",
                "2 ^ 0                       | 1",
                "0 ^ 0                       | 1",
                "0 ^ 5                       | 0",
                "1 ^ 100                     | 1",
                "5 ^ 1                       | 5",
                "2 ^ 3 ^ 2                   | 512",
                "(2 ^ 3) ^ 2                 | 64",
                "-2 ^ 2                      | -4",
                "(-2) ^ 2                    | 4",
                "(-2) ^ 3                    | -8",
                "2 ^ +3                      | 8",
                "2 ^ --3                     | 8",
                "2 * 3 ^ 2                   | 18",
                "2 ^ 62                      | 4611686018427387904",
                "(-2) ^ 63                   | -9223372036854775808",
                "3 ^ 2 + 1                   | 10",
                "2 ^ (1 + 2)                 | 8"
        })
        void exponentiation(String expression, long expected) {
            assertEquals(expected, evaluator.evaluate(expression));
        }

        @ParameterizedTest(name = "{0} = {1}")
        @CsvSource(delimiter = '|', value = {
                "0 ^ 9223372036854775807     | 0",
                "1 ^ 9223372036854775807     | 1",
                "(-1) ^ 9223372036854775807  | -1",
                "(-1) ^ 9223372036854775806  | 1",
                "-1 ^ 9223372036854775806    | -1"
        })
        void trivialBasesWithHugeExponentsAreFast(String expression, long expected) {
            assertEquals(expected, evaluator.evaluate(expression));
        }

        @ParameterizedTest
        @ValueSource(strings = {"2 ^ -1", "0 ^ -1", "1 ^ -1", "(-1) ^ -2", "5 ^ -(3)"})
        void negativeExponentThrows(String expression) {
            ArithmeticException e = assertThrows(ArithmeticException.class,
                    () -> evaluator.evaluate(expression));
            assertTrue(e.getMessage().contains("negative exponent"));
        }
    }

    @Nested
    @DisplayName("Whitespace")
    class Whitespace {

        @ParameterizedTest
        @ValueSource(strings = {"1+2", " 1 + 2 ", "\t1\t+\t2\t", "  1  +\t 2", "1 +2   "})
        void spacesAndTabsAreIgnored(String expression) {
            assertEquals(3, evaluator.evaluate(expression));
        }

        @Test
        void newlineIsNotWhitespace() {
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("1\n+2"));
        }

        @Test
        void spaceInsideNumberSplitsIntoTwoTokens() {
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("1 2"));
        }
    }

    // ------------------------------------------------------------------
    // Variables
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Variables")
    class Variables {

        @Test
        void documentedExample() {
            ExpressionEvaluator ev = new ExpressionEvaluator(Map.of("x", 3L));
            assertEquals(72, ev.evaluate("2 * (x + 3) ^ 2"));
        }

        @Test
        void identifiersWithUnderscoresAndDigits() {
            ExpressionEvaluator ev = new ExpressionEvaluator(
                    Map.of("_a1", 4L, "foo_Bar9", 6L, "_", 1L));
            assertEquals(11, ev.evaluate("_a1 + foo_Bar9 + _"));
        }

        @Test
        void identifiersAreCaseSensitive() {
            ExpressionEvaluator ev = new ExpressionEvaluator(Map.of("x", 1L, "X", 100L));
            assertEquals(1, ev.evaluate("x"));
            assertEquals(100, ev.evaluate("X"));
        }

        @Test
        void unknownVariableThrows() {
            ExpressionEvaluator ev = new ExpressionEvaluator(Map.of("x", 1L));
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> ev.evaluate("x + y"));
            assertTrue(e.getMessage().contains("unknown variable 'y'"));
        }

        @Test
        void wrongCaseIsUnknown() {
            ExpressionEvaluator ev = new ExpressionEvaluator(Map.of("x", 1L));
            assertThrows(IllegalArgumentException.class, () -> ev.evaluate("X"));
        }

        @Test
        void defaultConstructorHasNoVariables() {
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("x"));
        }

        @Test
        void variablesAsExponentAndOperands() {
            ExpressionEvaluator ev = new ExpressionEvaluator(Map.of("b", 3L, "e", 4L));
            assertEquals(81, ev.evaluate("b ^ e"));
            assertEquals(-81, ev.evaluate("-b ^ e"));
        }

        @Test
        void negativeVariableValue() {
            ExpressionEvaluator ev = new ExpressionEvaluator(Map.of("n", -2L));
            assertEquals(4, ev.evaluate("n ^ 2"));
            assertEquals(2, ev.evaluate("-n"));
        }

        @Test
        void longMinValueVariable() {
            ExpressionEvaluator ev = new ExpressionEvaluator(Map.of("m", Long.MIN_VALUE));
            assertEquals(Long.MIN_VALUE, ev.evaluate("m"));
            assertEquals(0, ev.evaluate("m % -1"));
            assertThrows(ArithmeticException.class, () -> ev.evaluate("-m"));
            assertThrows(ArithmeticException.class, () -> ev.evaluate("m / -1"));
        }

        @Test
        void digitDirectlyFollowedByIdentifierIsError() {
            ExpressionEvaluator ev = new ExpressionEvaluator(Map.of("x", 1L));
            assertThrows(IllegalArgumentException.class, () -> ev.evaluate("2x"));
        }

        @Test
        void mapIsDefensivelyCopied() {
            Map<String, Long> vars = new HashMap<>();
            vars.put("x", 5L);
            ExpressionEvaluator ev = new ExpressionEvaluator(vars);
            vars.put("x", 99L);
            vars.put("y", 1L);
            assertEquals(5, ev.evaluate("x"));
            assertThrows(IllegalArgumentException.class, () -> ev.evaluate("y"));
        }
    }

    @Nested
    @DisplayName("Constructor validation")
    class ConstructorValidation {

        @Test
        void nullMapThrows() {
            assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(null));
        }

        @Test
        void nullKeyThrows() {
            Map<String, Long> vars = new HashMap<>();
            vars.put(null, 1L);
            assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(vars));
        }

        @Test
        void nullValueThrows() {
            Map<String, Long> vars = new HashMap<>();
            vars.put("a", null);
            assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(vars));
        }

        @Test
        void emptyMapIsAccepted() {
            assertDoesNotThrow(() -> new ExpressionEvaluator(new HashMap<>()));
        }
    }

    // ------------------------------------------------------------------
    // Arithmetic errors
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Arithmetic errors")
    class ArithmeticErrors {

        @ParameterizedTest
        @ValueSource(strings = {"1 / 0", "1 % 0", "0 / 0", "5 / (2 - 2)", "5 % (3 - 3)", "-1 / 0"})
        void divisionByZero(String expression) {
            ArithmeticException e = assertThrows(ArithmeticException.class,
                    () -> evaluator.evaluate(expression));
            assertTrue(e.getMessage().contains("division by zero"));
        }

        @ParameterizedTest
        @ValueSource(strings = {
                "9223372036854775807 + 1",
                "-9223372036854775807 - 2",
                "3037000500 * 3037000500",
                "2 ^ 63",
                "(-2) ^ 64",
                "2 ^ 9223372036854775807",
                "10 ^ 19",
                "-(-9223372036854775807 - 1)",
                "(-9223372036854775807 - 1) / -1",
                "(-9223372036854775807 - 1) * -1"
        })
        void overflowThrows(String expression) {
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate(expression));
        }

        @Test
        void minValueCanBeConstructed() {
            assertEquals(Long.MIN_VALUE, evaluator.evaluate("-9223372036854775807 - 1"));
        }

        @Test
        void minValueModuloMinusOneIsZero() {
            assertEquals(0, evaluator.evaluate("(-9223372036854775807 - 1) % -1"));
        }

        @Test
        void maxValueNegates() {
            assertEquals(-Long.MAX_VALUE, evaluator.evaluate("-9223372036854775807"));
        }
    }

    // ------------------------------------------------------------------
    // Syntax errors
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Syntax errors")
    class SyntaxErrors {

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {" ", "   ", "\t", " \t ", "\n"})
        void nullOrBlankThrows(String expression) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> evaluator.evaluate(expression));
            assertEquals("expression is empty", e.getMessage());
        }

        @ParameterizedTest
        @ValueSource(strings = {
                "1 +", "1 -", "1 *", "1 /", "1 %", "2 ^", "-", "+", "(", "()",
                "* 1", "/ 1", "% 1", "^ 2", ")", "1)", "(1 + 2", "((1)", "1 2",
                "1 + @", "1.5", "1,000", "#", "2 ^ ^ 3", "1 ++", "(1)(2)", "1 = 1"
        })
        void malformedExpressionsThrow(String expression) {
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(expression));
        }

        @Test
        void unexpectedEndMessage() {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> evaluator.evaluate("1 +"));
            assertTrue(e.getMessage().contains("unexpected end of expression"));
            assertTrue(e.getMessage().contains("at position 3"));
        }

        @Test
        void missingClosingParenMessage() {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> evaluator.evaluate("(1 + 2"));
            assertTrue(e.getMessage().contains("missing ')'"));
        }

        @Test
        void unexpectedCharacterMessageIncludesPosition() {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> evaluator.evaluate("1 + @"));
            assertEquals("unexpected '@' at position 4", e.getMessage());
        }

        @Test
        void trailingGarbageMessage() {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> evaluator.evaluate("1 + 2)"));
            assertTrue(e.getMessage().contains("unexpected ')'"));
        }

        @ParameterizedTest
        @ValueSource(strings = {
                "9223372036854775808",
                "-9223372036854775808",
                "99999999999999999999",
                "1 + 100000000000000000000"
        })
        void literalTooLargeIsSyntaxError(String expression) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> evaluator.evaluate(expression));
            assertTrue(e.getMessage().contains("number too large"));
        }
    }

    // ------------------------------------------------------------------
    // Nesting depth
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Parenthesis nesting depth")
    class Depth {

        @Test
        void maxDepthConstant() {
            assertEquals(32, ExpressionEvaluator.MAX_DEPTH);
        }

        @Test
        void exactlyMaxDepthIsAllowed() {
            assertEquals(7, evaluator.evaluate(nested(ExpressionEvaluator.MAX_DEPTH, "7")));
        }

        @Test
        void oneMoreThanMaxDepthThrows() {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> evaluator.evaluate(nested(ExpressionEvaluator.MAX_DEPTH + 1, "7")));
            assertTrue(e.getMessage().contains("nested deeper than 32"));
        }

        @Test
        void siblingGroupsDoNotAccumulateDepth() {
            String group = nested(ExpressionEvaluator.MAX_DEPTH, "1");
            assertEquals(3, evaluator.evaluate(group + " + " + group + " + " + group));
        }

        @Test
        void depthIsResetBetweenEvaluations() {
            assertThrows(IllegalArgumentException.class,
                    () -> evaluator.evaluate(nested(ExpressionEvaluator.MAX_DEPTH + 1, "1")));
            assertThrows(IllegalArgumentException.class,
                    () -> evaluator.evaluate("(".repeat(10) + "1"));
            assertEquals(1, evaluator.evaluate(nested(ExpressionEvaluator.MAX_DEPTH, "1")));
        }

        @Test
        void tooDeepEvenWithoutClosingParens() {
            assertThrows(IllegalArgumentException.class,
                    () -> evaluator.evaluate("(".repeat(ExpressionEvaluator.MAX_DEPTH + 1)));
        }
    }
}
