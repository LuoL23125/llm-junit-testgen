package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ExpressionEvaluatorTest {

    private static Map<String, Long> vars(Object... keyValues) {
        Map<String, Long> map = new HashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], (Long) keyValues[i + 1]);
        }
        return map;
    }

    // ---------- Normal behavior ----------

    @ParameterizedTest(name = "[{index}] {0} = {1}")
    @CsvSource(delimiter = '|', value = {
            "1 + 2 * 3 | 7",
            "(1 + 2) * 3 | 9",
            "10 - 4 - 3 | 3",
            "100 / 10 / 5 | 2",
            "2 ^ 3 ^ 2 | 512",
            "2 ^ 3 * 2 | 16",
            "2 * 3 ^ 2 | 18",
            "-2 ^ 2 | -4",
            "(-2) ^ 2 | 4",
            "2 ^ -0 | 1",
            "2 ^ +3 | 8",
            "2 ^ 10 | 1024",
            "-7 / 2 | -3",
            "7 / -2 | -3",
            "-7 % 3 | -1",
            "7 % -3 | 1",
            "2 - -3 | 5",
            "- -5 | 5",
            "--5 | 5",
            "+5 | 5",
            "2 * -3 | -6",
            "0 ^ 0 | 1",
            "0 ^ 5 | 0",
            "1 ^ 9223372036854775807 | 1",
            "(-1) ^ 9223372036854775807 | -1",
            "(-1) ^ 4 | 1",
            "2 ^ 62 | 4611686018427387904",
            "(-2) ^ 63 | -9223372036854775808",
            "9223372036854775807 | 9223372036854775807",
            "000000000000000000000000001 | 1"
    })
    @DisplayName("evaluates arithmetic with correct precedence and semantics")
    void evaluatesValidExpressions(String expression, long expected) {
        assertEquals(expected, new ExpressionEvaluator().evaluate(expression));
    }

    @Test
    @DisplayName("whitespace (spaces and tabs) between tokens is ignored")
    void ignoresSpacesAndTabs() {
        ExpressionEvaluator ev = new ExpressionEvaluator();
        assertEquals(3L, ev.evaluate("  1 \t+\t 2  "));
        assertEquals(6L, ev.evaluate("\t( 2 * 3 )\t"));
    }

    @Test
    @DisplayName("identifiers are resolved from the variable map")
    void resolvesVariables() {
        ExpressionEvaluator ev = new ExpressionEvaluator(vars("x", 5L, "_y", -2L, "z1", 3L));
        assertEquals(13L, ev.evaluate("x * 2 + z1"));
        assertEquals(4L, ev.evaluate("_y ^ 2"));
        assertEquals(-5L, ev.evaluate("-x"));
        assertEquals(625L, ev.evaluate("x ^ 2 ^ 2"));
    }

    @Test
    @DisplayName("identifiers are case-sensitive")
    void identifiersAreCaseSensitive() {
        ExpressionEvaluator ev = new ExpressionEvaluator(vars("x", 5L));
        assertEquals(5L, ev.evaluate("x"));
        assertThrows(IllegalArgumentException.class, () -> ev.evaluate("X"));
    }

    @Test
    @DisplayName("evaluator without variables resolves no identifiers")
    void defaultEvaluatorHasNoVariables() {
        assertThrows(IllegalArgumentException.class, () -> new ExpressionEvaluator().evaluate("x"));
    }

    @Test
    @DisplayName("constructor copies the map, so later mutations have no effect")
    void constructorCopiesVariableMap() {
        Map<String, Long> source = vars("x", 1L);
        ExpressionEvaluator ev = new ExpressionEvaluator(source);
        source.put("x", 99L);
        assertEquals(1L, ev.evaluate("x"));
    }

    @Test
    @DisplayName("evaluator can be reused across calls")
    void evaluatorIsReusable() {
        ExpressionEvaluator ev = new ExpressionEvaluator();
        assertEquals(1L, ev.evaluate("(((1)))"));
        assertEquals(2L, ev.evaluate("1 + 1"));
        assertEquals(2L, ev.evaluate("1 + 1"));
    }

    // ---------- Overflow and Long boundaries ----------

    @Test
    @DisplayName("Long.MIN_VALUE % -1 is 0 and does not throw")
    void minValueModMinusOneIsZero() {
        ExpressionEvaluator ev = new ExpressionEvaluator(vars("min", Long.MIN_VALUE));
        assertEquals(0L, ev.evaluate("min % -1"));
        assertEquals(Long.MIN_VALUE, ev.evaluate("min / 1"));
        assertEquals(Long.MIN_VALUE, ev.evaluate("min + 0"));
    }

    @Test
    @DisplayName("Long.MIN_VALUE / -1 overflows")
    void minValueDividedByMinusOneOverflows() {
        ExpressionEvaluator ev = new ExpressionEvaluator(vars("min", Long.MIN_VALUE));
        assertThrows(ArithmeticException.class, () -> ev.evaluate("min / -1"));
    }

    @Test
    @DisplayName("negating Long.MIN_VALUE overflows")
    void negatingMinValueOverflows() {
        ExpressionEvaluator ev = new ExpressionEvaluator(vars("min", Long.MIN_VALUE));
        assertThrows(ArithmeticException.class, () -> ev.evaluate("-min"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "9223372036854775807 + 1",
            "9223372036854775807 * 2",
            "-9223372036854775807 - 2",
            "2 ^ 63",
            "3 ^ 40",
            "(-2) ^ 64"
    })
    @DisplayName("overflow throws ArithmeticException instead of wrapping")
    void overflowThrows(String expression) {
        assertThrows(ArithmeticException.class, () -> new ExpressionEvaluator().evaluate(expression));
    }

    // ---------- Division and modulo ----------

    @ParameterizedTest
    @ValueSource(strings = {"1 / 0", "1 % 0", "0 / 0", "0 % 0", "1 / (2 - 2)", "5 % (3 - 3)"})
    @DisplayName("division or modulo by zero throws ArithmeticException")
    void divisionByZeroThrows(String expression) {
        assertThrows(ArithmeticException.class, () -> new ExpressionEvaluator().evaluate(expression));
    }

    @Test
    @DisplayName("division has higher precedence than addition and is left-associative")
    void divisionPrecedenceAndAssociativity() {
        ExpressionEvaluator ev = new ExpressionEvaluator();
        assertEquals(11L, ev.evaluate("1 + 20 / 4 / 2"));
        assertEquals(1L, ev.evaluate("10 % 4 % 3"));
    }

    // ---------- Exponentiation ----------

    @Test
    @DisplayName("negative exponent throws ArithmeticException")
    void negativeExponentThrows() {
        ExpressionEvaluator ev = new ExpressionEvaluator();
        assertThrows(ArithmeticException.class, () -> ev.evaluate("2 ^ -1"));
        assertThrows(ArithmeticException.class, () -> ev.evaluate("2 ^ - 3"));
    }

    @Test
    @DisplayName("bases 0, 1 and -1 never overflow, even with huge exponents")
    void trivialBasesWithHugeExponents() {
        ExpressionEvaluator ev = new ExpressionEvaluator();
        assertEquals(0L, ev.evaluate("0 ^ 9223372036854775807"));
        assertEquals(1L, ev.evaluate("1 ^ 9223372036854775807"));
        assertEquals(-1L, ev.evaluate("(-1) ^ 9223372036854775807"));
        assertEquals(1L, ev.evaluate("(-1) ^ 9223372036854775806"));
    }

    // ---------- Syntax errors ----------

    @ParameterizedTest
    @ValueSource(strings = {
            "1 +",
            "+",
            "*2",
            "2 * * 3",
            "2 ^",
            "(",
            "()",
            "(1",
            "((1)",
            "1)",
            "2x",
            "1 2",
            "1\n+2",
            "1.5",
            "@",
            "f(1)"
    })
    @DisplayName("malformed expressions throw IllegalArgumentException")
    void syntaxErrorsThrow(String expression) {
        assertThrows(IllegalArgumentException.class, () -> new ExpressionEvaluator().evaluate(expression));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t", "   \t  "})
    @DisplayName("blank input throws IllegalArgumentException")
    void blankInputThrows(String expression) {
        assertThrows(IllegalArgumentException.class, () -> new ExpressionEvaluator().evaluate(expression));
    }

    @Test
    @DisplayName("null input throws IllegalArgumentException")
    void nullInputThrows() {
        assertThrows(IllegalArgumentException.class, () -> new ExpressionEvaluator().evaluate(null));
    }

    @Test
    @DisplayName("unknown variable throws IllegalArgumentException")
    void unknownVariableThrows() {
        ExpressionEvaluator ev = new ExpressionEvaluator(vars("x", 1L));
        assertThrows(IllegalArgumentException.class, () -> ev.evaluate("x + y"));
        assertThrows(IllegalArgumentException.class, () -> ev.evaluate("x1"));
    }

    @Test
    @DisplayName("number literal beyond Long range is a syntax error")
    void numberTooLargeThrows() {
        ExpressionEvaluator ev = new ExpressionEvaluator();
        assertThrows(IllegalArgumentException.class, () -> ev.evaluate("9223372036854775808"));
        assertThrows(IllegalArgumentException.class, () -> ev.evaluate("99999999999999999999"));
    }

    // ---------- Nesting depth ----------

    @Test
    @DisplayName("parentheses nested exactly MAX_DEPTH levels deep are accepted")
    void maxDepthAccepted() {
        String expression = "(".repeat(ExpressionEvaluator.MAX_DEPTH) + "1"
                + ")".repeat(ExpressionEvaluator.MAX_DEPTH);
        assertEquals(1L, new ExpressionEvaluator().evaluate(expression));
    }

    @Test
    @DisplayName("parentheses nested beyond MAX_DEPTH throw IllegalArgumentException")
    void beyondMaxDepthThrows() {
        String expression = "(".repeat(ExpressionEvaluator.MAX_DEPTH + 1) + "1"
                + ")".repeat(ExpressionEvaluator.MAX_DEPTH + 1);
        assertThrows(IllegalArgumentException.class, () -> new ExpressionEvaluator().evaluate(expression));
    }

    @Test
    @DisplayName("depth counter resets after a failed evaluation")
    void depthResetsAfterError() {
        ExpressionEvaluator ev = new ExpressionEvaluator();
        String tooDeep = "(".repeat(ExpressionEvaluator.MAX_DEPTH + 1) + "1"
                + ")".repeat(ExpressionEvaluator.MAX_DEPTH + 1);
        assertThrows(IllegalArgumentException.class, () -> ev.evaluate(tooDeep));
        assertEquals(1L, ev.evaluate("((1))"));
    }

    @Test
    @DisplayName("evaluator state is clean after a syntax error")
    void recoversAfterSyntaxError() {
        ExpressionEvaluator ev = new ExpressionEvaluator();
        assertThrows(IllegalArgumentException.class, () -> ev.evaluate("1 +"));
        assertEquals(2L, ev.evaluate("1 + 1"));
    }

    // ---------- Construction and null handling ----------

    @Test
    @DisplayName("null variable map throws NullPointerException")
    void nullMapThrows() {
        assertThrows(NullPointerException.class, () -> new ExpressionEvaluator((Map<String, Long>) null));
    }

    @Test
    @DisplayName("null variable name throws NullPointerException")
    void nullKeyThrows() {
        Map<String, Long> map = new HashMap<>();
        map.put(null, 1L);
        assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(map));
    }

    @Test
    @DisplayName("null variable value throws NullPointerException")
    void nullValueThrows() {
        Map<String, Long> map = new HashMap<>();
        map.put("x", null);
        assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(map));
    }
}
