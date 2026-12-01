package edu.neu.testgen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ExpressionEvaluatorTest {

    private final ExpressionEvaluator evaluator = new ExpressionEvaluator();

    @ParameterizedTest
    @CsvSource({
            "0, 0",
            "1, 1",
            "42, 42",
            "9223372036854775807, 9223372036854775807",
            "00042, 42",
            "1 + 2, 3",
            "10 - 3, 7",
            "4 * 5, 20",
            "20 / 3, 6",
            "20 % 3, 2",
            "-7 / 2, -3",
            "-7 % 3, -1",
            "7 % -3, 1",
            "2 + 3 * 4, 14",
            "(2 + 3) * 4, 20",
            "20 / 5 * 2, 8",
            "10 - 3 - 2, 5",
            "20 / 5 / 2, 2",
            "1 + 2 + 3 + 4, 10",
            "2 ^ 3, 8",
            "2 ^ 3 ^ 2, 512",
            "2 ^ (3 ^ 2), 512",
            "0 ^ 0, 1",
            "0 ^ 5, 0",
            "1 ^ 100, 1",
            "(-1) ^ 3, -1",
            "(-1) ^ 4, 1",
            "-2 ^ 2, -4",
            "(-2) ^ 2, 4",
            "2 ^ 3 * 2, 16",
            "2 * 3 ^ 2, 18",
            "2 ^ 3 + 1, 9",
            "1 + 2 * (3 + 4), 15",
            "((1)), 1",
            "((1 + 2) * 3), 9",
            "  2 + 3  , 5",
            "2\t+\t3, 5",
            "+5, 5",
            "--5, 5",
            "---5, -5",
            "2 * -3, -6",
            "2 ^ -1, 2"
    })
    void evaluateExpressions(String expression, long expected) {
        if (expression.equals("2 ^ -1")) {
            assertThrows(ArithmeticException.class,
                    () -> evaluator.evaluate(expression));
        } else {
            assertEquals(expected, evaluator.evaluate(expression));
        }
    }

    @ParameterizedTest
    @CsvSource({
            "1 + 2, 3",
            "10 - 4, 6",
            "3 * 7, 21",
            "15 / 4, 3",
            "15 % 4, 3",
            "2 ^ 10, 1024",
            "2 ^ 0, 1",
            "-2 ^ 3, -8",
            "(-2) ^ 3, -8",
            "2 ^ -1, 0"
    })
    void evaluateCommonExpressions(String expression, long expected) {
        if (expression.equals("2 ^ -1")) {
            assertThrows(ArithmeticException.class,
                    () -> evaluator.evaluate(expression));
        } else {
            assertEquals(expected, evaluator.evaluate(expression));
        }
    }

    @Test
    void evaluatesVariables() {
        ExpressionEvaluator withVariables = new ExpressionEvaluator(
                Map.of("x", 5L, "y", 3L, "total_2", 10L));

        assertEquals(5L, withVariables.evaluate("x"));
        assertEquals(8L, withVariables.evaluate("x + y"));
        assertEquals(16L, withVariables.evaluate("2 * (x + 3)"));
        assertEquals(10L, withVariables.evaluate("total_2"));
        assertEquals(13L, withVariables.evaluate("total_2 + x - 2"));
    }

    @Test
    void variableNamesAreCaseSensitive() {
        ExpressionEvaluator withVariables =
                new ExpressionEvaluator(Map.of("value", 7L));

        assertEquals(7L, withVariables.evaluate("value"));
        assertThrows(IllegalArgumentException.class,
                () -> withVariables.evaluate("Value"));
        assertThrows(IllegalArgumentException.class,
                () -> withVariables.evaluate("VALUE"));
    }

    @Test
    void supportsUnderscoreIdentifiers() {
        ExpressionEvaluator withVariables = new ExpressionEvaluator(
                Map.of("_", 1L, "_value", 2L, "value_2", 3L));

        assertEquals(1L, withVariables.evaluate("_"));
        assertEquals(2L, withVariables.evaluate("_value"));
        assertEquals(3L, withVariables.evaluate("value_2"));
        assertEquals(6L, withVariables.evaluate("_ + _value + value_2"));
    }

    @Test
    void evaluatorCanBeReusedForMultipleExpressions() {
        assertEquals(3L, evaluator.evaluate("1 + 2"));
        assertEquals(20L, evaluator.evaluate("4 * 5"));
        assertEquals(512L, evaluator.evaluate("2 ^ 3 ^ 2"));
        assertEquals(-4L, evaluator.evaluate("-2 ^ 2"));
    }

    @Test
    void rejectsNullAndBlankExpressions() {
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate(null));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate(""));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate(" "));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("\t"));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate(" \t "));
    }

    @ParameterizedTest
    @CsvSource({
            "1 +",
            "+",
            "-",
            "* 2",
            "1 ** 2",
            "1 // 2",
            "1 & 2",
            "1 = 2",
            "1 2",
            "abc",
            "2 + unknown",
            "2 + @",
            "()",
            "(1",
            "1)",
            "(1 + 2",
            "1 + (2 * 3))",
            "2 ^^ 3",
            "2 + * 3",
            "2 / / 3",
            "1.5",
            "0x10",
            "9223372036854775808",
            "999999999999999999999999999999999999999"
    })
    void rejectsInvalidExpressions(String expression) {
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate(expression));
    }

    @Test
    void rejectsUnicodeDigitsAndWhitespaceNotSupportedByGrammar() {
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("１２３"));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("1\n+2"));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("1\u00A0+2"));
    }

    @Test
    void acceptsMaximumLongLiteral() {
        assertEquals(Long.MAX_VALUE,
                evaluator.evaluate("9223372036854775807"));
    }

    @Test
    void acceptsLeadingZeros() {
        assertEquals(7L, evaluator.evaluate("0007"));
        assertEquals(0L, evaluator.evaluate("0000"));
    }

    @Test
    void reportsUnknownVariables() {
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("missing"));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("missing + 1"));
    }

    @Test
    void rejectsInvalidVariableMap() {
        assertThrows(NullPointerException.class,
                () -> new ExpressionEvaluator(null));

        Map<String, Long> nullKeyMap = new HashMap<>();
        nullKeyMap.put(null, 1L);
        assertThrows(NullPointerException.class,
                () -> new ExpressionEvaluator(nullKeyMap));

        Map<String, Long> nullValueMap = new HashMap<>();
        nullValueMap.put("x", null);
        assertThrows(NullPointerException.class,
                () -> new ExpressionEvaluator(nullValueMap));
    }

    @Test
    void rejectsAdditionOverflow() {
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("9223372036854775807 + 1"));
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("9223372036854775807 + 1 - 1"));
    }

    @Test
    void rejectsSubtractionOverflow() {
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("0 - 9223372036854775807 - 1"));
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("-9223372036854775807 - 2"));
    }

    @Test
    void rejectsMultiplicationOverflow() {
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("3037000500 * 3037000500"));
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("9223372036854775807 * 2"));
    }

    @Test
    void rejectsUnaryNegationOverflow() {
        ExpressionEvaluator withMinimum = new ExpressionEvaluator(
                Map.of("min", Long.MIN_VALUE));

        assertThrows(ArithmeticException.class,
                () -> withMinimum.evaluate("-min"));
    }

    @Test
    void rejectsDivisionByZero() {
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("1 / 0"));
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("0 / 0"));
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("10 / (3 - 3)"));
    }

    @Test
    void rejectsRemainderByZero() {
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("1 % 0"));
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("0 % 0"));
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("10 % (2 - 2)"));
    }

    @Test
    void rejectsDivisionOverflow() {
        ExpressionEvaluator withMinimum = new ExpressionEvaluator(
                Map.of("min", Long.MIN_VALUE));

        assertThrows(ArithmeticException.class,
                () -> withMinimum.evaluate("min / -1"));
    }

    @Test
    void handlesRemainderOfMinimumLongByNegativeOne() {
        ExpressionEvaluator withMinimum = new ExpressionEvaluator(
                Map.of("min", Long.MIN_VALUE));

        assertEquals(0L, withMinimum.evaluate("min % -1"));
    }

    @Test
    void rejectsNegativeExponent() {
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("2 ^ -1"));
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("2 ^ (-3)"));
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("2 ^ (1 - 2)"));
    }

    @Test
    void rejectsExponentiationOverflow() {
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("2 ^ 63"));
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("3 ^ 40"));
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("(-2) ^ 63"));
    }

    @Test
    void exponentiationSpecialBasesAvoidOverflow() {
        assertEquals(0L, evaluator.evaluate("0 ^ 1000000"));
        assertEquals(1L, evaluator.evaluate("1 ^ 1000000"));
        assertEquals(1L, evaluator.evaluate("(-1) ^ 1000000"));
        assertEquals(-1L, evaluator.evaluate("(-1) ^ 1000001"));
    }

    @Test
    void supportsLongMinimumAsVariable() {
        ExpressionEvaluator withMinimum = new ExpressionEvaluator(
                Map.of("min", Long.MIN_VALUE));

        assertEquals(Long.MIN_VALUE, withMinimum.evaluate("min"));
        assertEquals(Long.MIN_VALUE, withMinimum.evaluate("min + 0"));
    }

    @Test
    void enforcesMaximumParenthesisDepth() {
        String atLimit = "(".repeat(ExpressionEvaluator.MAX_DEPTH)
                + "1"
                + ")".repeat(ExpressionEvaluator.MAX_DEPTH);

        assertEquals(1L, evaluator.evaluate(atLimit));
    }

    @Test
    void rejectsParenthesesBeyondMaximumDepth() {
        String tooDeep = "(".repeat(ExpressionEvaluator.MAX_DEPTH + 1)
                + "1"
                + ")".repeat(ExpressionEvaluator.MAX_DEPTH + 1);

        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate(tooDeep));
    }

    @Test
    void countsOnlyParenthesesTowardNestingDepth() {
        String expression = "1 + ".repeat(40) + "1";

        assertEquals(41L, evaluator.evaluate(expression));
    }

    @Test
    void parenthesesAroundUnaryExpressionsAreSupported() {
        assertEquals(-4L, evaluator.evaluate("(-2)^2"));
        assertEquals(4L, evaluator.evaluate("-(2^2) + 8"));
        assertEquals(-8L, evaluator.evaluate("-(2^3)"));
    }

    @Test
    void unaryOperatorsCanBeChained() {
        assertEquals(5L, evaluator.evaluate("+++5"));
        assertEquals(5L, evaluator.evaluate("-(-(-(-(-5))))"));
        assertEquals(-5L, evaluator.evaluate("-(+5)"));
    }

    @Test
    void exponentiationBindsMoreTightlyThanUnaryMinus() {
        assertEquals(-4L, evaluator.evaluate("-2^2"));
        assertEquals(4L, evaluator.evaluate("(-2)^2"));
        assertEquals(-8L, evaluator.evaluate("-2^3"));
        assertEquals(16L, evaluator.evaluate("(-2)^4"));
    }

    @Test
    void exponentiationIsRightAssociative() {
        assertEquals(512L, evaluator.evaluate("2^3^2"));
        assertEquals(65536L, evaluator.evaluate("2^2^3^1"));
    }

    @Test
    void whitespaceBetweenTokensIsIgnored() {
        assertEquals(14L, evaluator.evaluate("2 \t* ( 3 + 4 )"));
        assertEquals(512L, evaluator.evaluate("2 \t^ 3 \t^ 2"));
        assertEquals(5L, evaluator.evaluate("\t1\t+\t2\t+\t2\t"));
    }

    @Test
    void adjacentOperandsWithoutOperatorAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("1 2"));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("(1)(2)"));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("x y"));
    }

    @Test
    void missingOperandsAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("1 +"));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("1 -"));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("1 *"));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("1 /"));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("1 %"));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("1 ^"));
    }

    @Test
    void rejectsMissingClosingParentheses() {
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("(1 + 2"));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("((1 + 2)"));
    }

    @Test
    void rejectsUnexpectedClosingParentheses() {
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("1 + 2)"));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate(")1("));
    }

    @Test
    void arithmeticUsesLongPrecision() {
        assertEquals(4294967296L, evaluator.evaluate("65536 * 65536"));
        assertEquals(1000000000000L,
                evaluator.evaluate("1000000 * 1000000"));
        assertEquals(9223372036854775806L,
                evaluator.evaluate("9223372036854775807 - 1"));
    }
}
