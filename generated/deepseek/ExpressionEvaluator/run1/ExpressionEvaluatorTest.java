```java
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

    // ------------------------------------------------------------------
    // Normal behavior: basic arithmetic
    // ------------------------------------------------------------------

    @ParameterizedTest
    @CsvSource({
            "1, 1",
            "0, 0",
            "42, 42",
            "9223372036854775807, 9223372036854775807"
    })
    void evaluatesSingleNumber(String expression, long expected) {
        assertEquals(expected, evaluator.evaluate(expression));
    }

    @ParameterizedTest
    @CsvSource({
            "1 + 2, 3",
            "10 - 4, 6",
            "2 * 3, 6",
            "20 / 4, 5",
            "20 % 6, 2",
            "2 + 3 * 4, 14",
            "2 * 3 + 4, 10",
            "10 - 2 - 3, 5",
            "100 / 5 / 2, 10",
            "2 ^ 3, 8",
            "3 ^ 2, 9"
    })
    void evaluatesBinaryOperations(String expression, long expected) {
        assertEquals(expected, evaluator.evaluate(expression));
    }

    @Test
    void additionAndSubtractionAreLeftAssociative() {
        assertEquals(5, evaluator.evaluate("10 - 3 - 2"));
        assertEquals(9, evaluator.evaluate("1 + 2 + 6"));
        assertEquals(0, evaluator.evaluate("5 - 2 - 3"));
    }

    @Test
    void multiplicationAndDivisionAreLeftAssociative() {
        assertEquals(4, evaluator.evaluate("64 / 4 / 4"));
        assertEquals(24, evaluator.evaluate("2 * 3 * 4"));
    }

    @Test
    void respectsOperatorPrecedence() {
        assertEquals(14, evaluator.evaluate("2 + 3 * 4"));
        assertEquals(20, evaluator.evaluate("(2 + 3) * 4"));
        assertEquals(7, evaluator.evaluate("1 + 2 * 3"));
        assertEquals(9, evaluator.evaluate("(1 + 2) * 3"));
    }

    // ------------------------------------------------------------------
    // Division and modulo semantics
    // ------------------------------------------------------------------

    @Test
    void divisionTruncatesTowardZero() {
        assertEquals(-3, evaluator.evaluate("-7 / 2"));
        assertEquals(3, evaluator.evaluate("7 / 2"));
        assertEquals(-3, evaluator.evaluate("7 / -2"));
        assertEquals(3, evaluator.evaluate("-7 / -2"));
    }

    @Test
    void moduloTakesSignOfDividend() {
        assertEquals(-1, evaluator.evaluate("-7 % 3"));
        assertEquals(1, evaluator.evaluate("7 % 3"));
        assertEquals(1, evaluator.evaluate("7 % -3"));
        assertEquals(-1, evaluator.evaluate("-7 % -3"));
    }

    // ------------------------------------------------------------------
    // Exponentiation
    // ------------------------------------------------------------------

    @Test
    void exponentiationIsRightAssociative() {
        assertEquals(512, evaluator.evaluate("2 ^ 3 ^ 2"));
        assertEquals(256, evaluator.evaluate("2 ^ 2 ^ 3"));
    }

    @Test
    void exponentiationEdgeCases() {
        assertEquals(1, evaluator.evaluate("0 ^ 0"));
        assertEquals(0, evaluator.evaluate("0 ^ 5"));
        assertEquals(1, evaluator.evaluate("5 ^ 0"));
        assertEquals(1, evaluator.evaluate("1 ^ 1000000"));
        assertEquals(1, evaluator.evaluate("-1 ^ 2"));
        assertEquals(-1, evaluator.evaluate("-1 ^ 3"));
    }

    @Test
    void unaryMinusBindsLooserThanPower() {
        assertEquals(-4, evaluator.evaluate("-2 ^ 2"));
        assertEquals(4, evaluator.evaluate("(-2) ^ 2"));
    }

    @Test
    void unaryOperators() {
        assertEquals(-5, evaluator.evaluate("-5"));
        assertEquals(5, evaluator.evaluate("+5"));
        assertEquals(-5, evaluator.evaluate("+ -5"));
        assertEquals(5, evaluator.evaluate("- -5"));
        assertEquals(3, evaluator.evaluate("-2 + 5"));
    }

    // ------------------------------------------------------------------
    // Whitespace handling
    // ------------------------------------------------------------------

    @Test
    void ignoresWhitespaceBetweenTokens() {
        assertEquals(14, evaluator.evaluate("  2   +   3   *   4  "));
        assertEquals(14, evaluator.evaluate("\t2\t+\t3\t*\t4\t"));
        assertEquals(14, evaluator.evaluate("2+3*4"));
    }

    // ------------------------------------------------------------------
    // Parentheses and nesting
    // ------------------------------------------------------------------

    @Test
    void nestedParentheses() {
        assertEquals(1, evaluator.evaluate("((1))"));
        assertEquals(9, evaluator.evaluate("((1 + 2) * 3)"));
        assertEquals(21, evaluator.evaluate("(1 + (2 * (3 + 7)))"));
    }

    @Test
    void maximumDepthIsAccepted() {
        String expr = "(".repeat(ExpressionEvaluator.MAX_DEPTH)
                + "1"
                + ")".repeat(ExpressionEvaluator.MAX_DEPTH);
        assertEquals(1, evaluator.evaluate(expr));
    }

    @Test
    void exceedingMaximumDepthThrows() {
        String expr = "(".repeat(ExpressionEvaluator.MAX_DEPTH + 1)
                + "1"
                + ")".repeat(ExpressionEvaluator.MAX_DEPTH + 1);
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(expr));
    }

    // ------------------------------------------------------------------
    // Variables
    // ------------------------------------------------------------------

    @Test
    void resolvesVariables() {
        Map<String, Long> vars = new HashMap<>();
        vars.put("x", 3L);
        vars.put("y", 4L);
        ExpressionEvaluator ev = new ExpressionEvaluator(vars);
        assertEquals(7, ev.evaluate("x + y"));
        assertEquals(12, ev.evaluate("x * y"));
        assertEquals(81, ev.evaluate("(x + y) ^ 2"));
    }

    @Test
    void variablesAreCaseSensitive() {
        Map<String, Long> vars = Map.of("x", 1L, "X", 2L);
        ExpressionEvaluator ev = new ExpressionEvaluator(vars);
        assertEquals(3, ev.evaluate("x + X"));
    }

    @Test
    void identifierNamesWithUnderscoreAndDigits() {
        Map<String, Long> vars = Map.of("_a1", 5L, "A_2", 7L);
        ExpressionEvaluator ev = new ExpressionEvaluator(vars);
        assertEquals(12, ev.evaluate("_a1 + A_2"));
    }

    @Test
    void unknownVariableThrows() {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("x"));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("foo + 1"));
    }

    @Test
    void variableConstructorRejectsNullMap() {
        assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(null));
    }

    @Test
    void variableConstructorRejectsNullValue() {
        Map<String, Long> vars = new HashMap<>();
        vars.put("x", null);
        assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(vars));
    }

    // ------------------------------------------------------------------
    // Error handling: syntax
    // ------------------------------------------------------------------

    @Test
    void nullExpressionThrows() {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "\t", " \t "})
    void blankExpressionThrows(String expr) {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(expr));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "1 +",
            "1 -",
            "* 2",
            "/ 2",
            "% 2",
            "^ 2",
            "(1 + 2",
            "1 + 2)",
            "()",
            "1 2",
            "1 @ 2",
            "abc$",
            "1 + + ",
            "1 + * 2"
    })
    void malformedExpressionsThrow(String expr) {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(expr));
    }

    @Test
    void numberTooLargeThrows() {
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate("99999999999999999999999999"));
    }

    // ------------------------------------------------------------------
    // Error handling: arithmetic
    // ------------------------------------------------------------------

    @Test
    void divisionByZeroThrows() {
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("1 / 0"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("0 / 0"));
    }

    @Test
    void moduloByZeroThrows() {
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("1 % 0"));
    }

    @Test
    void negativeExponentThrows() {
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("2 ^ -1"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("2 ^ (0 - 1)"));
    }

    @Test
    void additionOverflowThrows() {
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("9223372036854775807 + 1"));
    }

    @Test
    void subtractionOverflowThrows() {
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("-9223372036854775807 - 2"));
    }

    @Test
    void multiplicationOverflowThrows() {
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("9223372036854775807 * 2"));
    }

    @Test
    void powerOverflowThrows() {
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("2 ^ 100"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("10 ^ 19"));
    }

    @Test
    void minValueDivisionOverflowThrows() {
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("(-9223372036854775807 - 1) / -1"));
    }

    @Test
    void unaryMinusOverflowThrows() {
        assertThrows(ArithmeticException.class,
                () -> evaluator.evaluate("-(-9223372036854775807 - 1)"));
    }

    // ------------------------------------------------------------------
    // Complex expression from the docs
    // ------------------------------------------------------------------

    @Test
    void evaluatesDocumentedExample() {
        Map<String, Long> vars = Map.of("x", 3L);
        ExpressionEvaluator ev = new ExpressionEvaluator(vars);
        assertEquals(72, ev.evaluate("2 * (x + 3) ^ 2"));
    }

    @Test
    void evaluatorIsReusable() {
        assertEquals(3, evaluator.evaluate("1 + 2"));
        assertEquals(8, evaluator.evaluate("2 ^ 3"));
        assertEquals(1, evaluator.evaluate("((1))"));
    }
}
```
