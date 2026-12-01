package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ExpressionEvaluatorTest {

    private static long eval(String expression) {
        return new ExpressionEvaluator().evaluate(expression);
    }

    private static long eval(String expression, Map<String, Long> vars) {
        return new ExpressionEvaluator(vars).evaluate(expression);
    }

    // ---------------------------------------------------------------- basic values

    @ParameterizedTest
    @CsvSource({
        "'0', 0",
        "'7', 7",
        "'007', 7",
        "'00000000000000000000009', 9",
        "'9223372036854775807', 9223372036854775807",
        "'+5', 5",
        "'-5', -5",
        "'- 5', -5",
        "'--5', 5",
        "'+-5', -5",
        "'- -5', 5",
        "'(5)', 5",
        "'((1))', 1"
    })
    void literalsAndUnaryOperators(String expression, long expected) {
        assertEquals(expected, eval(expression));
    }

    // ---------------------------------------------------------------- arithmetic & precedence

    @ParameterizedTest
    @CsvSource({
        "'1 + 2', 3",
        "'5 - 8', -3",
        "'3 * 4', 12",
        "'12 / 4', 3",
        "'10 % 3', 1",
        "'10 % 5', 0",
        "'2 + 3 * 4', 14",
        "'(2 + 3) * 4', 20",
        "'10 - 3 - 2', 5",
        "'100 / 10 / 5', 2",
        "'10 / 3 * 3', 9",
        "'2 + 7 % 4 * 2', 8",
        "'2 * -3', -6",
        "'2 - -3', 5",
        "'2 + +3', 5",
        "'2 - - - 3', -1",
        "'0 / 5', 0",
        "'6 / 4', 1"
    })
    void arithmeticAndPrecedence(String expression, long expected) {
        assertEquals(expected, eval(expression));
    }

    @ParameterizedTest
    @CsvSource({
        "'-7 / 2', -3",
        "'7 / -2', -3",
        "'-7 / -2', 3",
        "'7 / 2', 3",
        "'-7 % 3', -1",
        "'7 % -3', 1",
        "'7 % 3', 1",
        "'-7 % -3', -1"
    })
    void divisionTruncatesTowardZeroAndModuloTakesDividendSign(String expression, long expected) {
        assertEquals(expected, eval(expression));
    }

    // ---------------------------------------------------------------- exponentiation

    @ParameterizedTest
    @CsvSource({
        "'2 ^ 3', 8",
        "'2 ^ 0', 1",
        "'0 ^ 0', 1",
        "'0 ^ 5', 0",
        "'1 ^ 1000000000000', 1",
        "'(-1) ^ 3', -1",
        "'(-1) ^ 4', 1",
        "'(-1) ^ 9223372036854775807', -1",
        "'0 ^ 9223372036854775807', 0",
        "'2 ^ 3 ^ 2', 512",
        "'(2 ^ 3) ^ 2', 64",
        "'2 ^ (3 ^ 2)', 512",
        "'2 ^ +3', 8",
        "'2 ^ 3 * 2', 16",
        "'2 * 3 ^ 2', 18",
        "'2 ^ 1 + 1', 3",
        "'10 ^ 18', 1000000000000000000",
        "'2 ^ 62', 4611686018427387904",
        "'(-2) ^ 63', -9223372036854775808"
    })
    void exponentiation(String expression, long expected) {
        assertEquals(expected, eval(expression));
    }

    @ParameterizedTest
    @CsvSource({
        "'-2 ^ 2', -4",
        "'(-2) ^ 2', 4",
        "'-2 ^ 3', -8",
        "'-3 ^ 2 + 10', 1"
    })
    void unaryMinusBindsLooserThanPower(String expression, long expected) {
        assertEquals(expected, eval(expression));
    }

    // ---------------------------------------------------------------- whitespace

    @ParameterizedTest
    @CsvSource({
        "'  1 + 2  ', 3",
        "'1+2', 3",
        "'1   +   2', 3",
        "'( 1 + 2 ) * 3', 9",
        "'2 ^ 3', 8",
        "'2^3', 8"
    })
    void whitespaceIsIgnored(String expression, long expected) {
        assertEquals(expected, eval(expression));
    }

    @Test
    void tabsAreIgnored() {
        assertEquals(3, eval("\t1\t+\t2\t"));
        assertEquals(6, eval("2\t*\t3"));
    }

    @Test
    void newlineBetweenTokensIsNotWhitespace() {
        assertThrows(IllegalArgumentException.class, () -> eval("1\n+ 2"));
        assertThrows(IllegalArgumentException.class, () -> eval("1 +\n2"));
    }

    // ---------------------------------------------------------------- variables

    @Test
    void exampleFromDocumentation() {
        assertEquals(32, eval("2 * (x + 3) ^ 2", Map.of("x", 1L)));
    }

    @Test
    void variablesAreResolved() {
        Map<String, Long> vars = Map.of("x", 5L, "y", -3L, "_", 10L, "var2", 7L, "Foo_Bar9", 2L);
        assertEquals(5, eval("x", vars));
        assertEquals(10, eval("x * 2", vars));
        assertEquals(2, eval("x + y", vars));
        assertEquals(10, eval("_", vars));
        assertEquals(7, eval("var2", vars));
        assertEquals(2, eval("Foo_Bar9", vars));
        assertEquals(15, eval("x*y*-1", vars));
    }

    @Test
    void negativeVariableValuesAndUnaryOperators() {
        Map<String, Long> vars = Map.of("n", -4L, "x", 3L);
        assertEquals(16, eval("n ^ 2", vars));
        assertEquals(4, eval("-n", vars));
        assertEquals(-9, eval("-x ^ 2", vars));
        assertEquals(8, eval("2 ^ -(0 - x)", vars));
        assertEquals(8, eval("2 ^ -n * 0 + 8", vars));
    }

    @Test
    void variableNamesAreCaseSensitive() {
        Map<String, Long> vars = Map.of("x", 1L);
        assertEquals(1, eval("x", vars));
        assertThrows(IllegalArgumentException.class, () -> eval("X", vars));
    }

    @Test
    void identifierWithTrailingDigitsIsOneToken() {
        Map<String, Long> vars = Map.of("x", 5L);
        IllegalArgumentException e =
                assertThrows(IllegalArgumentException.class, () -> eval("x2", vars));
        assertTrue(e.getMessage().contains("unknown variable 'x2'"));
    }

    @Test
    void unknownVariableThrows() {
        IllegalArgumentException e =
                assertThrows(IllegalArgumentException.class, () -> eval("foo + 1"));
        assertTrue(e.getMessage().contains("unknown variable 'foo'"));
    }

    @Test
    void defaultConstructorHasNoVariables() {
        assertThrows(IllegalArgumentException.class, () -> new ExpressionEvaluator().evaluate("x"));
    }

    @Test
    void variableOverflowPropagates() {
        Map<String, Long> vars = Map.of("big", Long.MAX_VALUE, "m", Long.MIN_VALUE);
        assertEquals(Long.MAX_VALUE, eval("big", vars));
        assertEquals(Long.MIN_VALUE, eval("m", vars));
        assertThrows(ArithmeticException.class, () -> eval("big + 1", vars));
        assertThrows(ArithmeticException.class, () -> eval("big * 2", vars));
        assertThrows(ArithmeticException.class, () -> eval("-m", vars));
        assertThrows(ArithmeticException.class, () -> eval("m / -1", vars));
        assertEquals(0, eval("m % -1", vars));
    }

    // ---------------------------------------------------------------- constructor

    @Test
    void constructorRejectsNullMap() {
        assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(null));
    }

    @Test
    void constructorRejectsNullValue() {
        Map<String, Long> vars = new HashMap<>();
        vars.put("a", null);
        assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(vars));
    }

    @Test
    void constructorRejectsNullKey() {
        Map<String, Long> vars = new HashMap<>();
        vars.put(null, 1L);
        assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(vars));
    }

    @Test
    void constructorTakesDefensiveCopy() {
        Map<String, Long> vars = new HashMap<>();
        vars.put("x", 1L);
        ExpressionEvaluator evaluator = new ExpressionEvaluator(vars);
        vars.put("x", 99L);
        vars.put("y", 2L);
        assertEquals(1, evaluator.evaluate("x"));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("y"));
    }

    // ---------------------------------------------------------------- number limits

    @Test
    void minValueIsReachableByArithmetic() {
        assertEquals(Long.MIN_VALUE, eval("-9223372036854775807 - 1"));
        assertEquals(Long.MIN_VALUE, eval("(-9223372036854775807 - 1)"));
        assertEquals(0, eval("(-9223372036854775807 - 1) % -1"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "9223372036854775808",
        "99999999999999999999",
        "-9223372036854775808",
        "1 + 9223372036854775808"
    })
    void literalTooLargeIsSyntaxError(String expression) {
        IllegalArgumentException e =
                assertThrows(IllegalArgumentException.class, () -> eval(expression));
        assertTrue(e.getMessage().contains("number too large"));
    }

    // ---------------------------------------------------------------- arithmetic errors

    @ParameterizedTest
    @ValueSource(strings = {
        "9223372036854775807 + 1",
        "-9223372036854775807 - 2",
        "4611686018427387904 * 2",
        "2 ^ 63",
        "2 ^ 64",
        "(-2) ^ 64",
        "3 ^ 40",
        "10 ^ 19",
        "2 ^ 1000000",
        "-(-9223372036854775807 - 1)",
        "(-9223372036854775807 - 1) / -1"
    })
    void overflowThrowsArithmeticException(String expression) {
        assertThrows(ArithmeticException.class, () -> eval(expression));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "1 / 0",
        "1 % 0",
        "0 / 0",
        "0 % 0",
        "1 / (2 - 2)",
        "5 % (3 - 3)",
        "-4 / 0"
    })
    void divisionByZeroThrowsArithmeticException(String expression) {
        ArithmeticException e = assertThrows(ArithmeticException.class, () -> eval(expression));
        assertTrue(e.getMessage().contains("division by zero"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "2 ^ -1",
        "2 ^ - 1",
        "2 ^ -2",
        "(-1) ^ -1",
        "0 ^ -1"
    })
    void negativeExponentThrowsArithmeticException(String expression) {
        ArithmeticException e = assertThrows(ArithmeticException.class, () -> eval(expression));
        assertTrue(e.getMessage().contains("negative exponent"));
    }

    // ---------------------------------------------------------------- syntax errors

    @ParameterizedTest
    @ValueSource(strings = {
        "",
        " ",
        "   ",
        "\t",
        "\n",
        "+",
        "-",
        "- ",
        "1 +",
        "1 + ",
        "2 *",
        "1 ^",
        "^2",
        "2 ^ ^ 3",
        "(1",
        "((1)",
        "1)",
        "(1))",
        "()",
        "*2",
        "1 2",
        "1 + * 2",
        "1 + (2 * )",
        "1 // 2",
        "@",
        "#",
        "1.5",
        "1_000",
        "2x",
        "x",
        "1 \n + 2"
    })
    void syntaxErrorsThrowIllegalArgumentException(String expression) {
        assertThrows(IllegalArgumentException.class, () -> eval(expression));
    }

    @Test
    void nullExpressionThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> new ExpressionEvaluator().evaluate(null));
    }

    @Test
    void errorMessagesIncludePosition() {
        IllegalArgumentException e1 =
                assertThrows(IllegalArgumentException.class, () -> eval("1 + * 2"));
        assertEquals("unexpected '*' at position 4", e1.getMessage());

        IllegalArgumentException e2 =
                assertThrows(IllegalArgumentException.class, () -> eval("1 2"));
        assertEquals("unexpected '2' at position 2", e2.getMessage());
    }

    @Test
    void missingClosingParenthesisMessage() {
        IllegalArgumentException e =
                assertThrows(IllegalArgumentException.class, () -> eval("(1 + 2"));
        assertTrue(e.getMessage().contains("missing ')'"));
    }

    @Test
    void unexpectedEndMessage() {
        IllegalArgumentException e =
                assertThrows(IllegalArgumentException.class, () -> eval("1 +"));
        assertTrue(e.getMessage().contains("unexpected end of expression"));
    }

    // ---------------------------------------------------------------- nesting depth

    @Test
    void maxDepthConstantIs32() {
        assertEquals(32, ExpressionEvaluator.MAX_DEPTH);
    }

    @Test
    void nestingAtMaximumDepthIsAllowed() {
        int n = ExpressionEvaluator.MAX_DEPTH;
        String expr = "(".repeat(n) + "1" + ")".repeat(n);
        assertEquals(1, eval(expr));
    }

    @Test
    void nestingBeyondMaximumDepthIsRejected() {
        int n = ExpressionEvaluator.MAX_DEPTH + 1;
        String expr = "(".repeat(n) + "1" + ")".repeat(n);
        IllegalArgumentException e =
                assertThrows(IllegalArgumentException.class, () -> eval(expr));
        assertTrue(e.getMessage().contains("nested deeper than"));
    }

    @Test
    void sequentialParenthesesDoNotAccumulateDepth() {
        StringBuilder sb = new StringBuilder("(1)");
        for (int i = 0; i < 100; i++) {
            sb.append(" + (1)");
        }
        assertEquals(101, eval(sb.toString()));
    }

    // ---------------------------------------------------------------- reuse / state

    @Test
    void evaluatorCanBeReusedAcrossCalls() {
        ExpressionEvaluator evaluator = new ExpressionEvaluator(Map.of("x", 4L));
        assertEquals(5, evaluator.evaluate("x + 1"));
        assertEquals(16, evaluator.evaluate("x ^ 2"));
        assertEquals(-4, evaluator.evaluate("-x"));
    }

    @Test
    void evaluatorRecoversAfterErrors() {
        ExpressionEvaluator evaluator = new ExpressionEvaluator();
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("((("));
        assertEquals(2, evaluator.evaluate("1 + 1"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("1 / 0"));
        assertEquals(6, evaluator.evaluate("2 * 3"));
        String deep = "(".repeat(ExpressionEvaluator.MAX_DEPTH + 1);
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(deep));
        assertDoesNotThrow(() -> evaluator.evaluate("((((1))))"));
    }

    @Test
    void arithmeticErrorTakesPlaceBeforeLaterSyntaxError() {
        // The division is evaluated as soon as its operands are parsed.
        assertThrows(ArithmeticException.class, () -> eval("1 / 0 +"));
    }
}
