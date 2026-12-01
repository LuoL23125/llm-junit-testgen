package edu.neu.testgen;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ExpressionEvaluatorTest {

    private ExpressionEvaluator evaluator;

    @BeforeEach
    void setUp() {
        evaluator = new ExpressionEvaluator();
    }

    @ParameterizedTest
    @CsvSource({
            "0, 0",
            "1, 1",
            "123, 123",
            "9223372036854775807, 9223372036854775807",
            "1 + 2, 3",
            "10 - 7, 3",
            "3 * 4, 12",
            "20 / 3, 6",
            "20 % 3, 2",
            "2 + 3 * 4, 14",
            "(2 + 3) * 4, 20",
            "18 / 3 / 2, 3",
            "10 - 3 - 2, 5",
            "10 + 3 - 2, 11",
            "2 * 3 + 4 * 5, 26",
            "((2 + 3) * (4 + 1)), 25",
            "1 + 2 * 3 ^ 2, 19",
            "2 ^ 3, 8",
            "2 ^ 3 ^ 2, 512",
            "2 ^ (3 ^ 2), 512",
            "(2 ^ 3) ^ 2, 64",
            "0 ^ 0, 1",
            "0 ^ 5, 0",
            "1 ^ 100, 1",
            "-1 ^ 2, 1",
            "-1 ^ 3, -1",
            "-2 ^ 2, -4",
            "(-2) ^ 2, 4",
            "(-2) ^ 3, -8",
            "2 ^ 0, 1",
            "3 ^ 4, 81",
            "2 ^ 10, 1024",
            "-7 / 2, -3",
            "7 / -2, -3",
            "-7 / -2, 3",
            "-7 % 3, -1",
            "7 % -3, 1",
            "-7 % -3, -1",
            "+5, 5",
            "-5, -5",
            "--5, 5",
            "+-5, -5",
            "-+-5, 5",
            "1 + +2, 3",
            "1 - -2, 3",
            "2 * -3, -6",
            "2 ^ -1, 0"
    })
    void evaluateParameterizedExpressions(String expression, long expected) {
        if (expression.equals("2 ^ -1")) {
            assertThrows(ArithmeticException.class,
                    () -> evaluator.evaluate(expression));
        } else {
            assertEquals(expected, evaluator.evaluate(expression));
        }
    }

    @Test
    void evaluateWhitespaceBetweenTokens() {
        assertEquals(14, evaluator.evaluate("  2 \t+ 3 \t* 4  "));
        assertEquals(20, evaluator.evaluate("\t( 2 + 3 ) * 4\t"));
        assertEquals(512, evaluator.evaluate("2\t^\t3\t^\t2"));
    }

    @Test
    void evaluateWithVariables() {
        Map<String, Long> variables = Map.of(
                "x", 5L,
                "y", 3L,
                "_count2", 10L,
                "Name", 7L,
                "name", 11L
        );

        ExpressionEvaluator variableEvaluator = new ExpressionEvaluator(variables);

        assertEquals(5, variableEvaluator.evaluate("x"));
        assertEquals(8, variableEvaluator.evaluate("x + y"));
        assertEquals(16, variableEvaluator.evaluate("2 * (x + 3)"));
        assertEquals(100, variableEvaluator.evaluate("_count2 ^ 2"));
        assertEquals(7, variableEvaluator.evaluate("Name"));
        assertEquals(11, variableEvaluator.evaluate("name"));
        assertEquals(15, variableEvaluator.evaluate("x + y + _count2 - 3"));
    }

    @Test
    void variablesAreCopiedAtConstruction() {
        Map<String, Long> variables = new HashMap<>();
        variables.put("x", 10L);

        ExpressionEvaluator variableEvaluator = new ExpressionEvaluator(variables);
        variables.put("x", 20L);
        variables.put("y", 30L);

        assertEquals(10, variableEvaluator.evaluate("x"));
        assertThrows(IllegalArgumentException.class,
                () -> variableEvaluator.evaluate("y"));
    }

    @Test
    void defaultConstructorHasNoVariables() {
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("x"));
    }

    @Test
    void constructorRejectsNullMap() {
        assertThrows(NullPointerException.class,
                () -> new ExpressionEvaluator(null));
    }

    @Test
    void constructorRejectsNullVariableName() {
        Map<String, Long> variables = new HashMap<>();
        variables.put(null, 1L);

        assertThrows(NullPointerException.class,
                () -> new ExpressionEvaluator(variables));
    }

    @Test
    void constructorRejectsNullVariableValue() {
        Map<String, Long> variables = new HashMap<>();
        variables.put("x", null);

        assertThrows(NullPointerException.class,
                () -> new ExpressionEvaluator(variables));
    }

    @Test
    void evaluateRejectsNullExpression() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> evaluator.evaluate(null)
        );

        assertEquals("expression is empty", exception.getMessage());
    }

    @ParameterizedTest
    @CsvSource({
            "''",
            "' '",
            "'   '",
            "'\t'",
            "' \t '"
    })
    void evaluateRejectsBlankExpression(String expression) {
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate(expression));
    }

    @ParameterizedTest
    @CsvSource({
            "'1 +', 'unexpected end of expression at position 3'",
            "'* 2', 'unexpected ''*'' at position 0'",
            "'1 2', 'unexpected ''2'' at position 2'",
            "'()', 'unexpected '')'' at position 1'",
            "'(1 + 2', 'missing '')'' at position 6'",
            "'1 + (2 * 3', 'missing '')'' at position 10'",
            "'1 + )', 'unexpected '')'' at position 4'",
            "'2 ** 3', 'unexpected ''*'' at position 3'",
            "'1 // 2', 'unexpected ''/'' at position 3'",
            "'1 & 2', 'unexpected ''&'' at position 2'",
            "'1.5', 'unexpected ''.'' at position 1'",
            "'2 ^^ 3', 'unexpected ''^'' at position 3'",
            "'abc', 'unknown variable ''abc'' at position 3'",
            "'1 + unknown', 'unknown variable ''unknown'' at position 11'",
            "'$1', 'unexpected ''$'' at position 0'",
            "'1\n+2', 'unexpected ''\n'' at position 1'",
            "'1 + 2;', 'unexpected '';'' at position 5'"
    })
    void evaluateRejectsInvalidSyntax(String expression, String expectedMessage) {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> evaluator.evaluate(expression)
        );

        assertEquals(expectedMessage, exception.getMessage());
    }

    @Test
    void evaluateRejectsLeadingZeroOverflowLiteral() {
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("9223372036854775808"));
    }

    @Test
    void evaluateAcceptsLongMaximumLiteral() {
        assertEquals(Long.MAX_VALUE,
                evaluator.evaluate("9223372036854775807"));
    }

    @Test
    void evaluateRejectsLongMinimumAsUnsignedLiteral() {
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("9223372036854775808"));
    }

    @Test
    void evaluateRejectsNegatedLongMinimumLiteralBecauseLiteralCannotFit() {
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("-9223372036854775808"));
    }

    @Test
    void evaluateRejectsUnknownVariableCaseSensitively() {
        ExpressionEvaluator variableEvaluator =
                new ExpressionEvaluator(Map.of("value", 5L));

        assertThrows(IllegalArgumentException.class,
                () -> variableEvaluator.evaluate("Value"));
    }

    @Test
    void evaluateRejectsInvalidIdentifierStartingWithDigit() {
        ExpressionEvaluator variableEvaluator =
                new ExpressionEvaluator(Map.of("x1", 10L));

        assertThrows(IllegalArgumentException.class,
                () -> variableEvaluator.evaluate("1x"));
    }

    @Test
    void evaluateRejectsIdentifierContainingInvalidCharacter() {
        ExpressionEvaluator variableEvaluator =
                new ExpressionEvaluator(Map.of("x", 10L));

        assertThrows(IllegalArgumentException.class,
                () -> variableEvaluator.evaluate("x-y"));
    }

    @Test
    void evaluateAcceptsIdentifiersWithUnderscoresAndDigits() {
        ExpressionEvaluator variableEvaluator = new ExpressionEvaluator(
                Map.of("_", 2L, "a1", 3L, "_a2_b3", 5L)
        );

        assertEquals(2, variableEvaluator.evaluate("_"));
        assertEquals(3, variableEvaluator.evaluate("a1"));
        assertEquals(5, variableEvaluator.evaluate("_a2_b3"));
    }

    @Test
    void evaluateRejectsParenthesesBeyondMaximumDepth() {
        String expression = "(".repeat(ExpressionEvaluator.MAX_DEPTH + 1)
                + "1"
                + ")".repeat(ExpressionEvaluator.MAX_DEPTH + 1);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> evaluator.evaluate(expression)
        );

        assertTrue(exception.getMessage().contains("parentheses nested deeper than"));
    }

    @Test
    void evaluateAcceptsExactlyMaximumParenthesisDepth() {
        String expression = "(".repeat(ExpressionEvaluator.MAX_DEPTH)
                + "1"
                + ")".repeat(ExpressionEvaluator.MAX_DEPTH);

        assertEquals(1, evaluator.evaluate(expression));
    }

    @Test
    void evaluateAcceptsNestedParenthesesAndResetsDepthBetweenCalls() {
        assertEquals(3, evaluator.evaluate("((1 + 2))"));
        assertEquals(4, evaluator.evaluate("((2))"));
        assertEquals(1, evaluator.evaluate("1"));
    }

    @Test
    void evaluateRejectsUnmatchedClosingParenthesis() {
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("1)"));
    }

    @Test
    void evaluateRejectsMissingOperandAfterUnaryOperator() {
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("-"));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("+"));
    }

    @Test
    void evaluateRejectsMissingOperandAfterBinaryOperators() {
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("1 +"));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("2 *"));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("2 ^"));
    }

    @Test
    void evaluateRejectsNegativeExponent() {
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("2 ^ -1"));
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("2 ^ (-3)"));
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("2 ^ (1 - 4)"));
    }

    @Test
    void evaluateHandlesSpecialPowerBasesWithLargeExponents() {
        assertEquals(0, evaluator.evaluate("0 ^ 9223372036854775807"));
        assertEquals(1, evaluator.evaluate("1 ^ 9223372036854775807"));
        assertEquals(1, evaluator.evaluate("-1 ^ 9223372036854775807"));
        assertEquals(-1, evaluator.evaluate("(-1) ^ 9223372036854775807"));
        assertEquals(1, evaluator.evaluate("(-1) ^ 9223372036854775806"));
    }

    @Test
    void evaluateThrowsOnAdditionOverflow() {
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("9223372036854775807 + 1"));
    }

    @Test
    void evaluateThrowsOnSubtractionOverflow() {
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("0 - 9223372036854775807 - 1"));
    }

    @Test
    void evaluateThrowsOnMultiplicationOverflow() {
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("3037000500 * 3037000500"));
    }

    @Test
    void evaluateThrowsOnUnaryNegationOverflow() {
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("-(-9223372036854775807 - 1)"));
    }

    @Test
    void evaluateThrowsOnExponentiationOverflow() {
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("2 ^ 63"));
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("3 ^ 40"));
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("(-2) ^ 63"));
    }

    @Test
    void evaluateAcceptsLargestNonOverflowingPowerResults() {
        assertEquals(1L << 62, evaluator.evaluate("2 ^ 62"));
        assertEquals(Long.MIN_VALUE, evaluator.evaluate("(-2) ^ 63"));
    }

    @Test
    void evaluateThrowsOnDivisionByZero() {
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("1 / 0"));
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("0 / 0"));
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("1 / (2 - 2)"));
    }

    @Test
    void evaluateThrowsOnModuloByZero() {
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("1 % 0"));
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("0 % 0"));
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("1 % (3 - 3)"));
    }

    @Test
    void evaluateThrowsOnDivisionOverflow() {
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("(-9223372036854775807 - 1) / -1"));
    }

    @Test
    void evaluateModuloHandlesLongMinimumAndNegativeOne() {
        assertEquals(0,
                evaluator.evaluate("(-9223372036854775807 - 1) % -1"));
    }

    @Test
    void evaluateHandlesDivisionAndModuloByPositiveAndNegativeDivisors() {
        assertEquals(-3, evaluator.evaluate("-7 / 2"));
        assertEquals(3, evaluator.evaluate("-7 / -2"));
        assertEquals(-3, evaluator.evaluate("7 / -2"));
        assertEquals(-1, evaluator.evaluate("-7 % 3"));
        assertEquals(1, evaluator.evaluate("7 % -3"));
        assertEquals(-1, evaluator.evaluate("-7 % -3"));
    }

    @Test
    void evaluateUsesExpectedOperatorPrecedence() {
        assertEquals(14, evaluator.evaluate("2 + 3 * 4"));
        assertEquals(20, evaluator.evaluate("(2 + 3) * 4"));
        assertEquals(512, evaluator.evaluate("2 ^ 3 ^ 2"));
        assertEquals(-4, evaluator.evaluate("-2 ^ 2"));
        assertEquals(4, evaluator.evaluate("(-2) ^ 2"));
        assertEquals(16, evaluator.evaluate("2 ^ 2 * 4"));
        assertEquals(18, evaluator.evaluate("2 * 3 ^ 2"));
        assertEquals(512, evaluator.evaluate("2 ^ (3 ^ 2)"));
    }

    @Test
    void evaluateUnaryOperatorsCanFollowPowerOperator() {
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("2 ^ -1"));
        assertEquals(8, evaluator.evaluate("2 ^ +3"));
        assertEquals(1, evaluator.evaluate("2 ^ -0"));
        assertEquals(4, evaluator.evaluate("2 ^ +2"));
    }

    @Test
    void evaluateSupportsRepeatedUnaryOperators() {
        assertEquals(5, evaluator.evaluate("+++5"));
        assertEquals(-5, evaluator.evaluate("---5"));
        assertEquals(5, evaluator.evaluate("-+-+ -5"));
    }

    @Test
    void evaluateCanBeReusedAfterSuccessfulAndFailedEvaluations() {
        assertEquals(7, evaluator.evaluate("3 + 4"));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("unknown"));
        assertEquals(10, evaluator.evaluate("2 * 5"));
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("1 / 0"));
        assertEquals(12, evaluator.evaluate("3 * 4"));
    }

    @Test
    void evaluatePreservesLongBoundaryValuesFromVariables() {
        ExpressionEvaluator variableEvaluator = new ExpressionEvaluator(
                Map.of(
                        "max", Long.MAX_VALUE,
                        "min", Long.MIN_VALUE,
                        "zero", 0L
                )
        );

        assertEquals(Long.MAX_VALUE, variableEvaluator.evaluate("max"));
        assertEquals(Long.MIN_VALUE, variableEvaluator.evaluate("min"));
        assertEquals(0, variableEvaluator.evaluate("zero"));
        assertThrows(ArithmeticException.class,
                () -> variableEvaluator.evaluate("max + 1"));
        assertThrows(ArithmeticException.class,
                () -> variableEvaluator.evaluate("-min"));
    }

    @Test
    void evaluateRejectsUnexpectedTrailingCharacters() {
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("1a"));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("2(3)"));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("(1)(2)"));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("1 + 2 abc"));
    }

    @Test
    void evaluateSupportsTabsButNotNewlinesAsWhitespace() {
        assertEquals(6, evaluator.evaluate("1\t+\t2\t+\t3"));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("1\n+ 2"));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("1 +\n2"));
    }

    @Test
    void maxDepthConstantIsThirtyTwo() {
        assertEquals(32, ExpressionEvaluator.MAX_DEPTH);
    }
}
