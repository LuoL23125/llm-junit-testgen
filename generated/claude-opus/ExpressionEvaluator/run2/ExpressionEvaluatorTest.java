package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ExpressionEvaluatorTest {

    private static final String MIN_EXPR = "(-9223372036854775807 - 1)";

    private ExpressionEvaluator plain;

    @BeforeEach
    void setUp() {
        plain = new ExpressionEvaluator();
    }

    // ------------------------------------------------------------------
    // Constructor
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Constructor")
    class ConstructorTests {

        @Test
        void nullMapThrowsNpe() {
            assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(null));
        }

        @Test
        void nullKeyThrowsNpe() {
            Map<String, Long> vars = new HashMap<>();
            vars.put(null, 1L);
            assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(vars));
        }

        @Test
        void nullValueThrowsNpe() {
            Map<String, Long> vars = new HashMap<>();
            vars.put("x", null);
            assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(vars));
        }

        @Test
        void emptyMapIsAccepted() {
            ExpressionEvaluator ev = new ExpressionEvaluator(Map.of());
            assertEquals(3L, ev.evaluate("1 + 2"));
        }

        @Test
        void mapIsDefensivelyCopied() {
            Map<String, Long> vars = new HashMap<>();
            vars.put("x", 1L);
            ExpressionEvaluator ev = new ExpressionEvaluator(vars);
            vars.put("x", 100L);
            vars.put("y", 5L);
            assertEquals(1L, ev.evaluate("x"));
            assertThrows(IllegalArgumentException.class, () -> ev.evaluate("y"));
        }

        @Test
        void defaultConstructorHasNoVariables() {
            IllegalArgumentException ex =
                    assertThrows(IllegalArgumentException.class, () -> plain.evaluate("x"));
            assertTrue(ex.getMessage().contains("unknown variable 'x'"));
        }

        @Test
        void maxDepthConstant() {
            assertEquals(32, ExpressionEvaluator.MAX_DEPTH);
        }
    }

    // ------------------------------------------------------------------
    // Normal evaluation
    // ------------------------------------------------------------------

    static Stream<Arguments> validExpressions() {
        return Stream.of(
                // literals
                Arguments.of("0", 0L),
                Arguments.of("42", 42L),
                Arguments.of("007", 7L),
                Arguments.of("9223372036854775807", Long.MAX_VALUE),
                // basic operators
                Arguments.of("1 + 2", 3L),
                Arguments.of("5 - 8", -3L),
                Arguments.of("6 * 7", 42L),
                Arguments.of("20 / 4", 5L),
                Arguments.of("17 % 5", 2L),
                // precedence and associativity
                Arguments.of("2 + 3 * 4", 14L),
                Arguments.of("(2 + 3) * 4", 20L),
                Arguments.of("10 - 4 - 3", 3L),
                Arguments.of("100 / 10 / 5", 2L),
                Arguments.of("17 % 5 * 3", 6L),
                Arguments.of("2 * 3 ^ 2", 18L),
                Arguments.of("2 ^ 3 * 4", 32L),
                Arguments.of("2 ^ 3 + 1", 9L),
                // division / modulo semantics
                Arguments.of("-7 / 2", -3L),
                Arguments.of("7 / -2", -3L),
                Arguments.of("-7 % 3", -1L),
                Arguments.of("7 % -3", 1L),
                Arguments.of("0 / 5", 0L),
                Arguments.of("0 % 5", 0L),
                // exponentiation
                Arguments.of("2 ^ 3 ^ 2", 512L),
                Arguments.of("2 ^ 3 ^ 0", 2L),
                Arguments.of("(2 ^ 3) ^ 2", 64L),
                Arguments.of("0 ^ 0", 1L),
                Arguments.of("0 ^ 5", 0L),
                Arguments.of("5 ^ 0", 1L),
                Arguments.of("2 ^ -0", 1L),
                Arguments.of("2 ^ 62", 4611686018427387904L),
                Arguments.of("1 ^ 1000000000000", 1L),
                Arguments.of("0 ^ 1000000000000", 0L),
                Arguments.of("(-1) ^ 1000000000000", 1L),
                Arguments.of("(-1) ^ 1000000000001", -1L),
                Arguments.of("(-2) ^ 63", Long.MIN_VALUE),
                // unary operators
                Arguments.of("-3", -3L),
                Arguments.of("+3", 3L),
                Arguments.of("- 3", -3L),
                Arguments.of("--3", 3L),
                Arguments.of("-+-3", 3L),
                Arguments.of("-0", 0L),
                Arguments.of("2 - -3", 5L),
                Arguments.of("2--3", 5L),
                Arguments.of("1 ++ 2", 3L),
                Arguments.of("-2 ^ 2", -4L),
                Arguments.of("(-2) ^ 2", 4L),
                Arguments.of("-1 ^ 2", -1L),
                // parentheses
                Arguments.of("((1))", 1L),
                Arguments.of("(1) + (2)", 3L),
                // whitespace
                Arguments.of("  1 +\t2  ", 3L),
                Arguments.of("\t1\t*\t2\t", 2L),
                Arguments.of("1+2*3", 7L),
                // Long.MIN_VALUE reachable via subtraction
                Arguments.of("-9223372036854775807 - 1", Long.MIN_VALUE),
                Arguments.of(MIN_EXPR + " ^ 1", Long.MIN_VALUE),
                Arguments.of(MIN_EXPR + " % -1", 0L),
                Arguments.of(MIN_EXPR + " / 1", Long.MIN_VALUE)
        );
    }

    @ParameterizedTest(name = "[{index}] \"{0}\" = {1}")
    @MethodSource("validExpressions")
    void evaluatesValidExpressions(String expression, long expected) {
        assertEquals(expected, plain.evaluate(expression));
    }

    // ------------------------------------------------------------------
    // Variables
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Variables")
    class VariableTests {

        private final ExpressionEvaluator ev = new ExpressionEvaluator(Map.of(
                "x", 1L,
                "y", 3L,
                "_a1", 10L,
                "B_2", 20L,
                "max", Long.MAX_VALUE,
                "min", Long.MIN_VALUE));

        @Test
        void classDocExample() {
            assertEquals(32L, ev.evaluate("2 * (x + 3) ^ 2"));
        }

        @Test
        void identifiersWithUnderscoresAndDigits() {
            assertEquals(30L, ev.evaluate("_a1 + B_2"));
        }

        @Test
        void unaryMinusOnVariableBindsLooserThanPower() {
            assertEquals(-9L, ev.evaluate("-y ^ 2"));
            assertEquals(9L, ev.evaluate("(-y) ^ 2"));
        }

        @Test
        void identifiersAreCaseSensitive() {
            assertThrows(IllegalArgumentException.class, () -> ev.evaluate("X"));
            assertThrows(IllegalArgumentException.class, () -> ev.evaluate("MAX"));
        }

        @Test
        void identifierIncludesTrailingDigits() {
            IllegalArgumentException e =
                    assertThrows(IllegalArgumentException.class, () -> ev.evaluate("x2"));
            assertTrue(e.getMessage().contains("unknown variable 'x2'"));
        }

        @Test
        void unknownVariableMessage() {
            IllegalArgumentException e =
                    assertThrows(IllegalArgumentException.class, () -> ev.evaluate("x + zzz"));
            assertTrue(e.getMessage().contains("unknown variable 'zzz'"));
        }

        @Test
        void adjacentIdentifiersAreSyntaxError() {
            assertThrows(IllegalArgumentException.class, () -> ev.evaluate("x y"));
        }

        @Test
        void variableExtremesWork() {
            assertEquals(Long.MAX_VALUE, ev.evaluate("max"));
            assertEquals(Long.MIN_VALUE, ev.evaluate("min"));
            assertEquals(-1L, ev.evaluate("max + min"));
            assertEquals(0L, ev.evaluate("min % -1"));
        }

        @Test
        void overflowWithVariables() {
            assertThrows(ArithmeticException.class, () -> ev.evaluate("max + 1"));
            assertThrows(ArithmeticException.class, () -> ev.evaluate("min - 1"));
            assertThrows(ArithmeticException.class, () -> ev.evaluate("-min"));
            assertThrows(ArithmeticException.class, () -> ev.evaluate("min / -1"));
            assertThrows(ArithmeticException.class, () -> ev.evaluate("min * -1"));
        }
    }

    // ------------------------------------------------------------------
    // Arithmetic errors
    // ------------------------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = {
            "9223372036854775807 + 1",
            "-9223372036854775807 - 2",
            "9223372036854775807 * 2",
            "3037000500 * 3037000500",
            "-" + MIN_EXPR,
            MIN_EXPR + " / -1",
            MIN_EXPR + " * -1",
            "2 ^ 63",
            "-2 ^ 63",
            "(-2) ^ 64",
            "2 ^ 1000000000000",
            "10 ^ 19"
    })
    void overflowThrowsArithmeticException(String expression) {
        assertThrows(ArithmeticException.class, () -> plain.evaluate(expression));
    }

    @ParameterizedTest
    @ValueSource(strings = {"7 / 0", "7 % 0", "5 / (2 - 2)", "0 / 0", "0 % 0", "-1 % (3 - 3)"})
    void divisionByZeroThrows(String expression) {
        ArithmeticException e =
                assertThrows(ArithmeticException.class, () -> plain.evaluate(expression));
        assertEquals("division by zero", e.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"2 ^ -1", "0 ^ -1", "1 ^ -1", "(-1) ^ -3", "2 ^ (0 - 5)"})
    void negativeExponentThrows(String expression) {
        ArithmeticException e =
                assertThrows(ArithmeticException.class, () -> plain.evaluate(expression));
        assertTrue(e.getMessage().startsWith("negative exponent"));
    }

    @Test
    void minDividedByMinusOneMessage() {
        ArithmeticException e = assertThrows(ArithmeticException.class,
                () -> plain.evaluate(MIN_EXPR + " / -1"));
        assertEquals("long overflow", e.getMessage());
    }

    // ------------------------------------------------------------------
    // Syntax errors
    // ------------------------------------------------------------------

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t", "\n", "   \t  "})
    void nullOrBlankThrows(String expression) {
        IllegalArgumentException e =
                assertThrows(IllegalArgumentException.class, () -> plain.evaluate(expression));
        assertEquals("expression is empty", e.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "1 +", "1 2", "(1", "1)", "()", "(", ")", "1 * * 2", "2 ^ ^ 3", "2 ^",
            "*1", "1x", "2(3)", "1 + @", "1 +\n2", "1\n", "1.5", "1,000",
            "\u0663", "\u00e9", "-", "+", "((1)", "(1))"
    })
    void syntaxErrorsThrowIllegalArgumentException(String expression) {
        assertThrows(IllegalArgumentException.class, () -> plain.evaluate(expression));
    }

    @Test
    void literalTooLargeIsSyntaxError() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> plain.evaluate("9223372036854775808"));
        assertTrue(e.getMessage().contains("number too large"));
        assertThrows(IllegalArgumentException.class,
                () -> plain.evaluate("-9223372036854775808"));
        assertThrows(IllegalArgumentException.class,
                () -> plain.evaluate("99999999999999999999"));
    }

    @Test
    void errorMessagesIncludePosition() {
        IllegalArgumentException e1 =
                assertThrows(IllegalArgumentException.class, () -> plain.evaluate("1 2"));
        assertEquals("unexpected '2' at position 2", e1.getMessage());

        IllegalArgumentException e2 =
                assertThrows(IllegalArgumentException.class, () -> plain.evaluate("1 + @"));
        assertEquals("unexpected '@' at position 4", e2.getMessage());

        IllegalArgumentException e3 =
                assertThrows(IllegalArgumentException.class, () -> plain.evaluate("(1"));
        assertEquals("missing ')' at position 2", e3.getMessage());

        IllegalArgumentException e4 =
                assertThrows(IllegalArgumentException.class, () -> plain.evaluate("1 +"));
        assertEquals("unexpected end of expression at position 3", e4.getMessage());
    }

    // ------------------------------------------------------------------
    // Nesting depth
    // ------------------------------------------------------------------

    private static String nested(int depth) {
        return "(".repeat(depth) + "1" + ")".repeat(depth);
    }

    @Test
    void nestingAtMaxDepthIsAllowed() {
        assertEquals(1L, plain.evaluate(nested(ExpressionEvaluator.MAX_DEPTH)));
    }

    @Test
    void nestingBeyondMaxDepthThrows() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> plain.evaluate(nested(ExpressionEvaluator.MAX_DEPTH + 1)));
        assertTrue(e.getMessage().contains("nested deeper than 32"));
    }

    @Test
    void siblingParenthesesDoNotAccumulateDepth() {
        StringBuilder sb = new StringBuilder("(1)");
        for (int i = 0; i < 50; i++) {
            sb.append(" + (1)");
        }
        assertEquals(51L, plain.evaluate(sb.toString()));
    }

    @Test
    void depthResetsBetweenCalls() {
        for (int i = 0; i < 3; i++) {
            assertEquals(1L, plain.evaluate(nested(ExpressionEvaluator.MAX_DEPTH)));
        }
    }

    // ------------------------------------------------------------------
    // Reuse
    // ------------------------------------------------------------------

    @Test
    void evaluatorIsReusableAfterFailures() {
        assertThrows(IllegalArgumentException.class, () -> plain.evaluate("(((("));
        assertThrows(ArithmeticException.class, () -> plain.evaluate("1 / 0"));
        assertThrows(IllegalArgumentException.class,
                () -> plain.evaluate(nested(ExpressionEvaluator.MAX_DEPTH + 1)));
        assertDoesNotThrow(() -> plain.evaluate(nested(ExpressionEvaluator.MAX_DEPTH)));
        assertEquals(7L, plain.evaluate("1 + 2 * 3"));
    }

    @Test
    void largeExponentWithTrivialBasesIsFast() {
        assertEquals(1L, plain.evaluate("1 ^ 9223372036854775807"));
        assertEquals(0L, plain.evaluate("0 ^ 9223372036854775807"));
        assertEquals(-1L, plain.evaluate("(-1) ^ 9223372036854775807"));
    }
}
