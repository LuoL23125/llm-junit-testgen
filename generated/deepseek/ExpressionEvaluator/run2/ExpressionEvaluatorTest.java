package edu.neu.testgen;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ExpressionEvaluatorTest {

    private ExpressionEvaluator evaluator;

    @BeforeEach
    void setUp() {
        evaluator = new ExpressionEvaluator();
    }

    // ---------- Normal behavior ----------

    @Test
    void evaluatesSingleNumber() {
        assertEquals(42L, evaluator.evaluate("42"));
    }

    @Test
    void evaluatesAddition() {
        assertEquals(5L, evaluator.evaluate("2 + 3"));
    }

    @Test
    void evaluatesSubtraction() {
        assertEquals(-1L, evaluator.evaluate("2 - 3"));
    }

    @Test
    void evaluatesMultiplication() {
        assertEquals(6L, evaluator.evaluate("2 * 3"));
    }

    @Test
    void evaluatesDivisionTruncatingTowardZero() {
        assertEquals(3L, evaluator.evaluate("7 / 2"));
        assertEquals(-3L, evaluator.evaluate("-7 / 2"));
    }

    @Test
    void evaluatesModuloSignOfDividend() {
        assertEquals(1L, evaluator.evaluate("7 % 3"));
        assertEquals(-1L, evaluator.evaluate("-7 % 3"));
        assertEquals(1L, evaluator.evaluate("7 % -3"));
    }

    @Test
    void evaluatesExponentiation() {
        assertEquals(8L, evaluator.evaluate("2 ^ 3"));
    }

    @Test
    void exponentiationIsRightAssociative() {
        assertEquals(512L, evaluator.evaluate("2 ^ 3 ^ 2"));
    }

    @Test
    void zeroToZeroIsOne() {
        assertEquals(1L, evaluator.evaluate("0 ^ 0"));
    }

    @Test
    void unaryMinusBindsLooserThanPower() {
        assertEquals(-4L, evaluator.evaluate("-2 ^ 2"));
    }

    @Test
    void parenthesizedNegativeBaseWithPower() {
        assertEquals(4L, evaluator.evaluate("(-2) ^ 2"));
    }

    @Test
    void unaryPlusIsIdentity() {
        assertEquals(5L, evaluator.evaluate("+5"));
        assertEquals(5L, evaluator.evaluate("+++5"));
    }

    @Test
    void doubleNegation() {
        assertEquals(5L, evaluator.evaluate("--5"));
    }

    @Test
    void respectsOperatorPrecedence() {
        assertEquals(14L, evaluator.evaluate("2 + 3 * 4"));
        assertEquals(20L, evaluator.evaluate("(2 + 3) * 4"));
    }

    @Test
    void nestedParentheses() {
        assertEquals(9L, evaluator.evaluate("((1 + 2) * 3)"));
    }

    @Test
    void parenthesesDepthTwo() {
        assertEquals(1L, evaluator.evaluate("((1))"));
    }

    @Test
    void whitespaceIsIgnored() {
        assertEquals(7L, evaluator.evaluate("  2\t+\t3 * 1 "));
    }

    @Test
    void evaluatesComplexExpression() {
        assertEquals(50L, evaluator.evaluate("2 * (x + 3) ^ 2", Map.of("x", 2L)));
    }

    @Test
    void evaluatesVariables() {
        ExpressionEvaluator eval = new ExpressionEvaluator(Map.of("x", 10L, "y", 3L));
        assertEquals(13L, eval.evaluate("x + y"));
    }

    @Test
    void identifiersAreCaseSensitive() {
        ExpressionEvaluator eval = new ExpressionEvaluator(Map.of("x", 1L, "X", 2L));
        assertEquals(1L, eval.evaluate("x"));
        assertEquals(2L, eval.evaluate("X"));
    }

    @Test
    void identifierCanContainDigitsAndUnderscores() {
        ExpressionEvaluator eval = new ExpressionEvaluator(Map.of("_a1b2", 7L));
        assertEquals(7L, eval.evaluate("_a1b2"));
    }

    @Test
    void variableUsedMultipleTimes() {
        ExpressionEvaluator eval = new ExpressionEvaluator(Map.of("n", 4L));
        assertEquals(16L, eval.evaluate("n * n"));
    }

    @Test
    void zeroBasePositiveExponent() {
        assertEquals(0L, evaluator.evaluate("0 ^ 5"));
    }

    @Test
    void oneBaseLargeExponent() {
        assertEquals(1L, evaluator.evaluate("1 ^ 1000000"));
    }

    @Test
    void negativeOneBaseEvenExponent() {
        assertEquals(1L, evaluator.evaluate("(-1) ^ 1000000"));
    }

    @Test
    void negativeOneBaseOddExponent() {
        assertEquals(-1L, evaluator.evaluate("(-1) ^ 999999"));
    }

    @Test
    void longMaxValueLiteral() {
        assertEquals(Long.MAX_VALUE, evaluator.evaluate(String.valueOf(Long.MAX_VALUE)));
    }

    @Test
    void unaryMinusOfLongMinValueLiteral() {
        assertEquals(Long.MIN_VALUE, evaluator.evaluate("-9223372036854775808"));
    }

    @Test
    void negativeBasePower() {
        assertEquals(-8L, evaluator.evaluate("(-2) ^ 3"));
    }

    @Test
    void zeroDividend() {
        assertEquals(0L, evaluator.evaluate("0 / 5"));
        assertEquals(0L, evaluator.evaluate("0 % 5"));
    }

    @Test
    void longMinValueDividedByNegativeOneLiteral() {
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("-9223372036854775808 / -1"));
    }

    @Test
    void expressionEvaluatorWithNullMapThrows() {
        assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(null));
    }

    @Test
    void mapWithNullValueThrows() {
        Map<String, Long> map = new HashMap<>();
        map.put("x", null);
        assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(map));
    }

    @Test
    void mapWithNullKeyThrows() {
        Map<String, Long> map = new HashMap<>();
        map.put(null, 1L);
        assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(map));
    }

    @Test
    void maxDepthParenthesesSucceed() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ExpressionEvaluator.MAX_DEPTH; i++) {
            sb.append('(');
        }
        sb.append('7');
        for (int i = 0; i < ExpressionEvaluator.MAX_DEPTH; i++) {
            sb.append(')');
        }
        assertEquals(7L, evaluator.evaluate(sb.toString()));
    }

    @Test
    void tooDeepParenthesesThrow() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ExpressionEvaluator.MAX_DEPTH + 1; i++) {
            sb.append('(');
        }
        sb.append('7');
        for (int i = 0; i < ExpressionEvaluator.MAX_DEPTH + 1; i++) {
            sb.append(')');
        }
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(sb.toString()));
    }

    // ---------- Parameterized normal behavior ----------

    @ParameterizedTest
    @CsvSource({
            "1 + 1, 2",
            "10 - 4, 6",
            "6 * 7, 42",
            "20 / 4, 5",
            "10 % 3, 1",
            "3 ^ 4, 81",
            "2 ^ 10, 1024",
            "-3 ^ 3, -27",
            "(-3) ^ 3, -27",
            "2 * 3 + 4, 10",
            "2 + 3 * 4, 14",
            "100 / 10 / 2, 5",
            "100 - 10 - 2, 88",
            "2 ^ 2 ^ 3, 256"
    })
    void evaluatesVariousExpressions(String expr, long expected) {
        assertEquals(expected, evaluator.evaluate(expr));
    }

    // ---------- Error handling: syntax errors ----------

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "   ",
            "\t\t",
            "+",
            "-",
            "*",
            "/",
            "%",
            "^",
            "(",
            ")",
            "()",
            "(1",
            "1)",
            "1 +",
            "1 -",
            "1 *",
            "1 /",
            "1 %",
            "1 ^",
            "1 2",
            "1 + + ",
            "a",
            "a + 1",
            "_x",
            "1 @ 2",
            "1 # 2",
            "1 $ 2",
            "1 & 2",
            "1 | 2"
    })
    void invalidExpressionsThrowIllegalArgument(String expr) {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(expr));
    }

    @Test
    void nullExpressionThrowsIllegalArgument() {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(null));
    }

    @Test
    void numberTooLargeThrowsIllegalArgument() {
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("99999999999999999999999999"));
    }

    @Test
    void unknownVariableThrowsIllegalArgument() {
        ExpressionEvaluator eval = new ExpressionEvaluator(Map.of("x", 1L));
        assertThrows(IllegalArgumentException.class, () -> eval.evaluate("y + 1"));
    }

    @Test
    void missingClosingParenthesisThrows() {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("(1 + 2"));
    }

    @Test
    void extraClosingParenthesisThrows() {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("(1 + 2))"));
    }

    // ---------- Error handling: arithmetic ----------

    @Test
    void divisionByZeroThrows() {
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("1 / 0"));
    }

    @Test
    void moduloByZeroThrows() {
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("1 % 0"));
    }

    @Test
    void negativeExponentThrows() {
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("2 ^ -1"));
    }

    @Test
    void additionOverflowThrows() {
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate(Long.MAX_VALUE + " + 1"));
    }

    @Test
    void subtractionOverflowThrows() {
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate(Long.MIN_VALUE + " - 1"));
    }

    @Test
    void multiplicationOverflowThrows() {
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate(Long.MAX_VALUE + " * 2"));
    }

    @Test
    void powerOverflowThrows() {
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("2 ^ 64"));
    }

    @Test
    void negationOverflowThrows() {
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("-(-9223372036854775808)"));
    }

    @Test
    void longMinValueModuloNegativeOne() {
        // Java semantics: Long.MIN_VALUE % -1 == 0 (no overflow exception in the implementation)
        assertEquals(0L, evaluator.evaluate("-9223372036854775808 % -1"));
    }
}
