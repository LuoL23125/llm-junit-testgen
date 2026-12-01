package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Collections;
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

    @Test
    @DisplayName("MAX_DEPTH constant is 32")
    void maxDepthConstant() {
        assertEquals(32, ExpressionEvaluator.MAX_DEPTH);
    }

    @Nested
    @DisplayName("Normal evaluation")
    class NormalEvaluation {

        @ParameterizedTest(name = "{0} = {1}")
        @CsvSource({
            "'0', 0",
            "'42', 42",
            "'007', 7",
            "'00000000000000000000000000001', 1",
            "'1 + 2', 3",
            "'10 - 4 - 3', 3",
            "'2 + 3 * 4', 14",
            "'(2 + 3) * 4', 20",
            "'100 / 10 / 5', 2",
            "'2 * 3 % 4', 2",
            "'17 % 5', 2",
            "'0 / 5', 0",
            "'1+2*3', 7",
            "'2 ^ 10', 1024",
            "'2 ^ 2 * 3', 12",
            "'3 * 2 ^ 2', 12",
            "'10 ^ 18', 1000000000000000000",
            "'((((1))))', 1",
            "'9223372036854775807', 9223372036854775807",
            "'-9223372036854775807 - 1', -9223372036854775808",
            "'3037000499 * 3037000499', 9223372030926249001"
        })
        void evaluatesArithmetic(String expression, long expected) {
            assertEquals(expected, evaluator.evaluate(expression));
        }

        @ParameterizedTest(name = "{0} = {1}")
        @CsvSource({
            "'-7 / 2', -3",
            "'7 / -2', -3",
            "'-7 / -2', 3",
            "'-7 % 3', -1",
            "'7 % -3', 1",
            "'-7 % -3', -1",
            "'(-9223372036854775807 - 1) % -1', 0"
        })
        void divisionTruncatesTowardZeroAndRemainderFollowsDividend(String expression, long expected) {
            assertEquals(expected, evaluator.evaluate(expression));
        }

        @ParameterizedTest(name = "{0} = {1}")
        @CsvSource({
            "'2 ^ 3 ^ 2', 512",
            "'2^3^2', 512",
            "'(2 ^ 3) ^ 2', 64",
            "'0 ^ 0', 1",
            "'0 ^ 5', 0",
            "'5 ^ 0', 1",
            "'1 ^ 100', 1",
            "'(-3) ^ 3', -27",
            "'(-2) ^ 63', -9223372036854775808",
            "'2 ^ +3', 8",
            "'2 ^ - - 1', 2"
        })
        void exponentiationIsRightAssociative(String expression, long expected) {
            assertEquals(expected, evaluator.evaluate(expression));
        }

        @ParameterizedTest(name = "{0} = {1}")
        @CsvSource({
            "'-2 ^ 2', -4",
            "'(-2) ^ 2', 4",
            "'-2 ^ 2 ^ 2', -16",
            "'0 - 2 ^ 2', -4",
            "'-2 ^ 62 * 2', -9223372036854775808",
            "'--5', 5",
            "'+5', 5",
            "'+-+3', -3",
            "'- 5', -5",
            "'1 + + 2', 3",
            "'1 - - 2', 3",
            "'2 * -3', -6",
            "'2 - -3', 5"
        })
        void unaryOperatorsBindLooserThanPower(String expression, long expected) {
            assertEquals(expected, evaluator.evaluate(expression));
        }

        @ParameterizedTest(name = "{0} = {1}")
        @CsvSource({
            "'1 ^ 9223372036854775807', 1",
            "'(-1) ^ 9223372036854775807', -1",
            "'(-1) ^ 9223372036854775806', 1",
            "'0 ^ 9223372036854775807', 0",
            "'-1 ^ 9223372036854775806', -1"
        })
        void trivialBasesWithHugeExponentsAreFast(String expression, long expected) {
            long result = assertTimeoutPreemptively(Duration.ofSeconds(2),
                    () -> new ExpressionEvaluator().evaluate(expression));
            assertEquals(expected, result);
        }

        @Test
        void largeBaseWithHugeExponentFailsFast() {
            assertTimeoutPreemptively(Duration.ofSeconds(2), () -> {
                assertThrows(ArithmeticException.class,
                        () -> new ExpressionEvaluator().evaluate("2 ^ 9223372036854775807"));
            });
        }
    }

    @Nested
    @DisplayName("Whitespace handling")
    class Whitespace {

        @Test
        void spacesAroundTokensAreIgnored() {
            assertEquals(3, evaluator.evaluate("  1 + 2  "));
        }

        @Test
        void tabsAroundTokensAreIgnored() {
            assertEquals(3, evaluator.evaluate("\t1\t+\t2\t"));
        }

        @Test
        void mixedSpacesAndTabsAreIgnored() {
            assertEquals(14, evaluator.evaluate(" \t 2 \t * \t ( \t 3 \t + \t 4 \t ) \t "));
        }

        @Test
        void whitespaceBetweenUnaryAndPower() {
            assertEquals(-4, evaluator.evaluate("-\t2 ^\t2"));
        }

        @Test
        void whitespaceInsideParentheses() {
            assertEquals(1, evaluator.evaluate("( 1 )"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"1\n+2", "1 +\n2", "\r1", "1 0"})
        void otherWhitespaceOrSplitNumbersAreErrors(String expression) {
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(expression));
        }
    }

    @Nested
    @DisplayName("Arithmetic errors")
    class ArithmeticErrors {

        @ParameterizedTest
        @ValueSource(strings = {
            "9223372036854775807 + 1",
            "-9223372036854775807 - 2",
            "3037000500 * 3037000500",
            "2 ^ 63",
            "-2 ^ 63",
            "(-2) ^ 64",
            "10 ^ 19",
            "-(-9223372036854775807 - 1)",
            "(-9223372036854775807 - 1) / -1",
            "(-9223372036854775807 - 1) * -1"
        })
        void overflowThrows(String expression) {
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate(expression));
        }

        @ParameterizedTest
        @ValueSource(strings = {"1 / 0", "1 % 0", "0 / 0", "0 % 0", "5 / (3 - 3)", "5 % (2 * 0)", "1 + 2 / 0"})
        void divisionByZeroThrows(String expression) {
            ArithmeticException ex = assertThrows(ArithmeticException.class,
                    () -> evaluator.evaluate(expression));
            assertTrue(ex.getMessage().contains("division by zero"), ex.getMessage());
        }

        @ParameterizedTest
        @ValueSource(strings = {"2 ^ -1", "0 ^ -1", "1 ^ -1", "(-1) ^ -2", "2 ^ -2 ^ 2", "-2 ^ -1"})
        void negativeExponentThrows(String expression) {
            ArithmeticException ex = assertThrows(ArithmeticException.class,
                    () -> evaluator.evaluate(expression));
            assertTrue(ex.getMessage().contains("negative exponent"), ex.getMessage());
        }

        @Test
        void negativeExponentMessageIncludesValue() {
            ArithmeticException ex = assertThrows(ArithmeticException.class,
                    () -> evaluator.evaluate("2 ^ -1"));
            assertEquals("negative exponent: -1", ex.getMessage());
        }

        @Test
        void arithmeticErrorIsReportedBeforeLaterSyntaxError() {
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("1 / 0 +"));
        }

        @Test
        void syntaxErrorIsReportedBeforeLaterArithmeticError() {
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("1 + ) / 0"));
        }
    }

    @Nested
    @DisplayName("Syntax errors")
    class SyntaxErrors {

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {" ", "   ", "\t", " \t ", "\n", "\r\n"})
        void nullOrBlankThrows(String expression) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> evaluator.evaluate(expression));
            assertEquals("expression is empty", ex.getMessage());
        }

        @ParameterizedTest
        @ValueSource(strings = {
            "1 +", "+", "-", "*3", "%5", "1 *", "1 * / 2", "1 ** 2", "1 // 2",
            "(1", "((1)", "1)", "(1))", "()", ")(", "1 + 2 )",
            "1 2", "2(3)", "(2)(3)", "1.5", "1e3", "0x10",
            "1 & 2", "$x", "1 == 1", "[1]", "1 , 2",
            "2 ^", "^2", "2 ^ ^ 3", "2 ^ 3 ^",
            "\u00e9", "\uFF11", "\u0661", "x"
        })
        void malformedExpressionsThrow(String expression) {
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(expression));
        }

        @ParameterizedTest
        @ValueSource(strings = {
            "9223372036854775808",
            "-9223372036854775808",
            "99999999999999999999",
            "1 + 10000000000000000000"
        })
        void literalTooLargeThrows(String expression) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> evaluator.evaluate(expression));
            assertTrue(ex.getMessage().contains("number too large"), ex.getMessage());
        }

        @Test
        void unexpectedTokenMessageIncludesPosition() {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> evaluator.evaluate("1 + )"));
            assertEquals("unexpected ')' at position 4", ex.getMessage());
        }

        @Test
        void trailingTokenMessageIncludesPosition() {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> evaluator.evaluate("1 2"));
            assertEquals("unexpected '2' at position 2", ex.getMessage());
        }

        @Test
        void unexpectedEndMessage() {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> evaluator.evaluate("1 +"));
            assertEquals("unexpected end of expression at position 3", ex.getMessage());
        }

        @Test
        void missingClosingParenMessage() {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> evaluator.evaluate("(1"));
            assertEquals("missing ')' at position 2", ex.getMessage());
        }

        @Test
        void unknownVariableMessage() {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> evaluator.evaluate("y"));
            assertEquals("unknown variable 'y' at position 1", ex.getMessage());
        }
    }

    @Nested
    @DisplayName("Parenthesis nesting depth")
    class NestingDepth {

        @Test
        void exactlyMaxDepthIsAllowed() {
            assertEquals(1, evaluator.evaluate(nested(ExpressionEvaluator.MAX_DEPTH, "1")));
        }

        @Test
        void maxDepthWithExpressionInside() {
            assertEquals(3, evaluator.evaluate(nested(32, "1 + 2")));
        }

        @Test
        void maxDepthWithUnaryMinus() {
            assertEquals(1, evaluator.evaluate("-" + nested(32, "-1")));
        }

        @Test
        void oneBeyondMaxDepthThrows() {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> evaluator.evaluate(nested(ExpressionEvaluator.MAX_DEPTH + 1, "1")));
            assertTrue(ex.getMessage().contains("nested deeper than 32"), ex.getMessage());
        }

        @Test
        void tooDeepUnclosedThrowsDepthError() {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> evaluator.evaluate("(".repeat(33) + "1"));
            assertTrue(ex.getMessage().contains("nested deeper than"), ex.getMessage());
        }

        @Test
        void siblingGroupsDoNotAccumulateDepth() {
            String expr = String.join(" + ", Collections.nCopies(100, "(1)"));
            assertEquals(100, evaluator.evaluate(expr));
        }

        @Test
        void twoMaxDepthGroupsInSequence() {
            assertEquals(3, evaluator.evaluate(nested(32, "1") + " + " + nested(32, "2")));
        }

        @Test
        void depthDecrementsAfterClosingParen() {
            assertEquals(3, evaluator.evaluate(nested(31, "(1) + (2)")));
        }

        @Test
        void depthResetsAfterFailedEvaluation() {
            assertThrows(IllegalArgumentException.class,
                    () -> evaluator.evaluate("(".repeat(20) + "1"));
            assertEquals(1, evaluator.evaluate(nested(32, "1")));
        }
    }

    @Nested
    @DisplayName("Variables")
    class Variables {

        private ExpressionEvaluator withVars;

        @BeforeEach
        void setUpVars() {
            Map<String, Long> vars = new HashMap<>();
            vars.put("x", 3L);
            vars.put("y", -4L);
            vars.put("_tmp", 10L);
            vars.put("x1", 7L);
            vars.put("camelCase", 2L);
            vars.put("big", Long.MAX_VALUE);
            vars.put("small", Long.MIN_VALUE);
            withVars = new ExpressionEvaluator(vars);
        }

        @ParameterizedTest(name = "{0} = {1}")
        @CsvSource({
            "'x', 3",
            "' x ', 3",
            "'x + y', -1",
            "'2 * (x + 3) ^ 2', 72",
            "'2*(x+3)^2', 72",
            "'-x ^ 2', -9",
            "'(-x) ^ 2', 9",
            "'y ^ 2', 16",
            "'-y', 4",
            "'x1 * 2', 14",
            "'_tmp / x', 3",
            "'_tmp % x', 1",
            "'camelCase ^ x', 8",
            "'x ^ x', 27",
            "'x ^ 0', 1",
            "'2 ^ x ^ 1', 8",
            "'big', 9223372036854775807",
            "'small', -9223372036854775808",
            "'small % -1', 0"
        })
        void resolvesVariables(String expression, long expected) {
            assertEquals(expected, withVars.evaluate(expression));
        }

        @ParameterizedTest
        @ValueSource(strings = {"big + 1", "small - 1", "-small", "small / -1", "small * -1", "big * 2", "x ^ 40"})
        void overflowWithVariablesThrows(String expression) {
            assertThrows(ArithmeticException.class, () -> withVars.evaluate(expression));
        }

        @Test
        void divisionByZeroVariableExpression() {
            assertThrows(ArithmeticException.class, () -> withVars.evaluate("x / (x - 3)"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"X", "Big", "CAMELCASE", "x12", "xx", "x y", "x 1", "2x", "1x", "x(1)", "_", "z"})
        void unknownOrMalformedIdentifiersThrow(String expression) {
            assertThrows(IllegalArgumentException.class, () -> withVars.evaluate(expression));
        }

        @Test
        void identifiersAreCaseSensitive() {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> withVars.evaluate("X"));
            assertTrue(ex.getMessage().contains("unknown variable 'X'"), ex.getMessage());

            ExpressionEvaluator both = new ExpressionEvaluator(Map.of("a", 1L, "A", 100L));
            assertEquals(101, both.evaluate("a + A"));
        }

        @Test
        void identifierScanningIsGreedy() {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> withVars.evaluate("x12"));
            assertTrue(ex.getMessage().contains("unknown variable 'x12'"), ex.getMessage());
        }

        @Test
        void defaultEvaluatorHasNoVariables() {
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("x"));
        }

        @Test
        void emptyMapBehavesLikeDefault() {
            ExpressionEvaluator empty = new ExpressionEvaluator(Map.of());
            assertEquals(2, empty.evaluate("1 + 1"));
            assertThrows(IllegalArgumentException.class, () -> empty.evaluate("x"));
        }
    }

    @Nested
    @DisplayName("Constructor")
    class Constructor {

        @Test
        void defaultConstructorWorks() {
            assertDoesNotThrow(() -> new ExpressionEvaluator());
        }

        @Test
        void nullMapThrows() {
            NullPointerException ex = assertThrows(NullPointerException.class,
                    () -> new ExpressionEvaluator(null));
            assertEquals("variables", ex.getMessage());
        }

        @Test
        void nullKeyThrows() {
            Map<String, Long> vars = new HashMap<>();
            vars.put(null, 1L);
            NullPointerException ex = assertThrows(NullPointerException.class,
                    () -> new ExpressionEvaluator(vars));
            assertEquals("variable name", ex.getMessage());
        }

        @Test
        void nullValueThrows() {
            Map<String, Long> vars = new HashMap<>();
            vars.put("x", null);
            NullPointerException ex = assertThrows(NullPointerException.class,
                    () -> new ExpressionEvaluator(vars));
            assertEquals("value of x", ex.getMessage());
        }

        @Test
        void variablesAreDefensivelyCopied() {
            Map<String, Long> vars = new HashMap<>();
            vars.put("x", 1L);
            ExpressionEvaluator ev = new ExpressionEvaluator(vars);

            vars.put("x", 2L);
            vars.put("y", 5L);
            assertEquals(1, ev.evaluate("x"));
            assertThrows(IllegalArgumentException.class, () -> ev.evaluate("y"));

            vars.clear();
            assertEquals(1, ev.evaluate("x"));
        }
    }

    @Nested
    @DisplayName("Reuse of a single instance")
    class Reuse {

        @Test
        void evaluatorCanBeReusedAcrossCalls() {
            assertEquals(3, evaluator.evaluate("1 + 2"));
            assertEquals(20, evaluator.evaluate("(2 + 3) * 4"));
            assertEquals(512, evaluator.evaluate("2 ^ 3 ^ 2"));
        }

        @Test
        void evaluatorRecoversAfterSyntaxError() {
            assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("((("));
            assertEquals(2, evaluator.evaluate("1 + 1"));
        }

        @Test
        void evaluatorRecoversAfterArithmeticError() {
            assertThrows(ArithmeticException.class, () -> evaluator.evaluate("1 / 0"));
            assertEquals(9, evaluator.evaluate("3 * 3"));
        }

        @Test
        void positionResetsBetweenCalls() {
            assertEquals(123456, evaluator.evaluate("123456"));
            assertEquals(7, evaluator.evaluate("7"));
        }
    }
}
