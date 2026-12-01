package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ExpressionEvaluatorTest {

    private ExpressionEvaluator ev;

    @BeforeEach
    void setUp() {
        ev = new ExpressionEvaluator();
    }

    private long eval(String expr) {
        return ev.evaluate(expr);
    }

    // ------------------------------------------------------------------
    // Basic arithmetic and precedence
    // ------------------------------------------------------------------

    @ParameterizedTest(name = "{0} == {1}")
    @CsvSource(delimiter = '|', value = {
            "0|0",
            "42|42",
            "007|7",
            "1+1|2",
            "1 + 2|3",
            "10 - 4|6",
            "3 * 4|12",
            "20 / 4|5",
            "20 % 6|2",
            "2 + 3 * 4|14",
            "(2 + 3) * 4|20",
            "10 - 4 - 3|3",
            "100 / 10 / 5|2",
            "100 / 10 * 5|50",
            "17 % 5 % 2|0",
            "2 * 3 + 4 * 5|26",
            "2 * (3 + 4) * 5|70",
            "((1))|1",
            "(((((7)))))|7",
            "0 / 5|0",
            "0 % 5|0"
    })
    void basicArithmetic(String expr, long expected) {
        assertEquals(expected, eval(expr));
    }

    @ParameterizedTest(name = "{0} == {1}")
    @CsvSource(delimiter = '|', value = {
            "-7 / 2|-3",
            "-7 % 3|-1",
            "7 / -2|-3",
            "7 % -3|1",
            "-7 / -2|3",
            "-7 % -3|-1",
            "7 / 2|3",
            "7 % 3|1"
    })
    void divisionAndRemainderFollowJavaSemantics(String expr, long expected) {
        assertEquals(expected, eval(expr));
    }

    // ------------------------------------------------------------------
    // Unary operators
    // ------------------------------------------------------------------

    @ParameterizedTest(name = "{0} == {1}")
    @CsvSource(delimiter = '|', value = {
            "-5|-5",
            "+5|5",
            "--5|5",
            "-+5|-5",
            "+-5|-5",
            "- - 5|5",
            "-(2 + 3)|-5",
            "3 - -2|5",
            "3 + +2|5",
            "2 * -3|-6",
            "1 ++ 2|3",
            "1 -- 2|3",
            "1 + + + 2|3",
            "-0|0"
    })
    void unaryOperators(String expr, long expected) {
        assertEquals(expected, eval(expr));
    }

    // ------------------------------------------------------------------
    // Exponentiation
    // ------------------------------------------------------------------

    @ParameterizedTest(name = "{0} == {1}")
    @CsvSource(delimiter = '|', value = {
            "2 ^ 10|1024",
            "2 ^ 3 ^ 2|512",
            "2 ^ 0|1",
            "5 ^ 0|1",
            "5 ^ 1|5",
            "0 ^ 0|1",
            "0 ^ 5|0",
            "1 ^ 1000000000000|1",
            "(-1) ^ 1000000|1",
            "(-1) ^ 1000001|-1",
            "-2 ^ 2|-4",
            "(-2) ^ 2|4",
            "(-2) ^ 3|-8",
            "2 ^ 3 * 2|16",
            "2 ^ 1 + 1|3",
            "2 ^ -0|1",
            "2 ^ +3|8",
            "2 * 3 ^ 2|18",
            "(1 + 1) ^ (1 + 2)|8",
            "2 ^ 62|4611686018427387904"
    })
    void exponentiation(String expr, long expected) {
        assertEquals(expected, eval(expr));
    }

    @Test
    void exponentiationIsRightAssociative() {
        assertEquals(512, eval("2 ^ 3 ^ 2"));
        assertEquals(64, eval("(2 ^ 3) ^ 2"));
    }

    @Test
    void unaryMinusBindsLooserThanPower() {
        assertEquals(-4, eval("-2 ^ 2"));
        assertEquals(4, eval("(-2) ^ 2"));
    }

    @Test
    void negativeExponentThrowsArithmeticException() {
        assertThrows(ArithmeticException.class, () -> eval("2 ^ -1"));
        assertThrows(ArithmeticException.class, () -> eval("0 ^ -1"));
        assertThrows(ArithmeticException.class, () -> eval("1 ^ -1"));
        assertThrows(ArithmeticException.class, () -> eval("(-1) ^ -3"));
    }

    @Test
    void exponentiationOverflowThrowsArithmeticException() {
        assertThrows(ArithmeticException.class, () -> eval("2 ^ 63"));
        assertThrows(ArithmeticException.class, () -> eval("2 ^ 64"));
        assertThrows(ArithmeticException.class, () -> eval("2 ^ 1000000"));
        assertThrows(ArithmeticException.class, () -> eval("10 ^ 19"));
        assertThrows(ArithmeticException.class, () -> eval("(-2) ^ 64"));
    }

    @Test
    void exponentiationReachingLongMinValueDoesNotOverflow() {
        assertEquals(Long.MIN_VALUE, eval("(-2) ^ 63"));
    }

    @Test
    void negatedPowerOverflowThrows() {
        // -(2 ^ 63): the power itself overflows
        assertThrows(ArithmeticException.class, () -> eval("-2 ^ 63"));
    }

    // ------------------------------------------------------------------
    // Whitespace
    // ------------------------------------------------------------------

    @Test
    void spacesAndTabsAreIgnored() {
        assertEquals(5, eval("\t2\t+\t3\t"));
        assertEquals(5, eval("   2+3   "));
        assertEquals(14, eval(" 2 +  3 *\t4 "));
        assertEquals(1024, eval("2\t^\t10"));
    }

    @Test
    void newlineIsNotTreatedAsWhitespaceBetweenTokens() {
        assertThrows(IllegalArgumentException.class, () -> eval("1\n+2"));
        assertThrows(IllegalArgumentException.class, () -> eval("1 +\n2"));
    }

    // ------------------------------------------------------------------
    // Numbers
    // ------------------------------------------------------------------

    @Test
    void longMaxValueLiteralIsAccepted() {
        assertEquals(Long.MAX_VALUE, eval("9223372036854775807"));
    }

    @Test
    void minValueCanBeBuiltFromMaxValue() {
        assertEquals(Long.MIN_VALUE, eval("-9223372036854775807 - 1"));
    }

    @Test
    void literalTooLargeIsSyntaxError() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> eval("9223372036854775808"));
        assertNotNull(ex.getMessage());
        assertTrue(ex.getMessage().contains("number too large"));
        assertThrows(IllegalArgumentException.class, () -> eval("99999999999999999999999"));
        // Long.MIN_VALUE cannot be written as a literal because the digits alone overflow
        assertThrows(IllegalArgumentException.class, () -> eval("-9223372036854775808"));
    }

    @Test
    void decimalPointIsNotSupported() {
        assertThrows(IllegalArgumentException.class, () -> eval("1.5"));
        assertThrows(IllegalArgumentException.class, () -> eval(".5"));
    }

    // ------------------------------------------------------------------
    // Overflow and division by zero
    // ------------------------------------------------------------------

    @Test
    void additionOverflowThrows() {
        assertThrows(ArithmeticException.class, () -> eval("9223372036854775807 + 1"));
    }

    @Test
    void subtractionOverflowThrows() {
        ExpressionEvaluator e = new ExpressionEvaluator(Map.of("m", Long.MIN_VALUE));
        assertThrows(ArithmeticException.class, () -> e.evaluate("m - 1"));
    }

    @Test
    void multiplicationOverflowThrows() {
        assertThrows(ArithmeticException.class, () -> eval("4611686018427387904 * 2"));
        assertThrows(ArithmeticException.class, () -> eval("3037000500 * 3037000500"));
    }

    @Test
    void negatingLongMinValueThrows() {
        ExpressionEvaluator e = new ExpressionEvaluator(Map.of("m", Long.MIN_VALUE));
        assertThrows(ArithmeticException.class, () -> e.evaluate("-m"));
    }

    @Test
    void dividingLongMinValueByMinusOneThrows() {
        ExpressionEvaluator e = new ExpressionEvaluator(Map.of("m", Long.MIN_VALUE));
        assertThrows(ArithmeticException.class, () -> e.evaluate("m / -1"));
    }

    @Test
    void remainderOfLongMinValueByMinusOneIsZero() {
        ExpressionEvaluator e = new ExpressionEvaluator(Map.of("m", Long.MIN_VALUE));
        assertEquals(0, e.evaluate("m % -1"));
    }

    @Test
    void largeValuesWithoutOverflowWork() {
        assertEquals(Long.MAX_VALUE, eval("9223372036854775806 + 1"));
        assertEquals(4611686018427387904L, eval("2147483648 * 2147483648 / 1"));
    }

    @Test
    void divisionByZeroThrows() {
        assertThrows(ArithmeticException.class, () -> eval("1 / 0"));
        assertThrows(ArithmeticException.class, () -> eval("0 / 0"));
        assertThrows(ArithmeticException.class, () -> eval("1 / (2 - 2)"));
    }

    @Test
    void remainderByZeroThrows() {
        assertThrows(ArithmeticException.class, () -> eval("5 % 0"));
        assertThrows(ArithmeticException.class, () -> eval("0 % 0"));
        assertThrows(ArithmeticException.class, () -> eval("5 % (1 - 1)"));
    }

    // ------------------------------------------------------------------
    // Variables
    // ------------------------------------------------------------------

    @Test
    void variablesAreResolved() {
        ExpressionEvaluator e = new ExpressionEvaluator(Map.of("x", 1L, "y", 10L));
        assertEquals(11, e.evaluate("x + y"));
        assertEquals(32, e.evaluate("2 * (x + 3) ^ 2"));
        assertEquals(10, e.evaluate("y"));
    }

    @Test
    void identifierShapes() {
        Map<String, Long> vars = new HashMap<>();
        vars.put("foo_1", 3L);
        vars.put("_bar", 4L);
        vars.put("x2", 5L);
        vars.put("A", 6L);
        vars.put("_", 7L);
        ExpressionEvaluator e = new ExpressionEvaluator(vars);
        assertEquals(3, e.evaluate("foo_1"));
        assertEquals(7, e.evaluate("foo_1 + _bar"));
        assertEquals(5, e.evaluate("x2"));
        assertEquals(6, e.evaluate("A"));
        assertEquals(7, e.evaluate("_"));
        assertEquals(12, e.evaluate("foo_1*_bar"));
    }

    @Test
    void identifiersAreCaseSensitive() {
        ExpressionEvaluator e = new ExpressionEvaluator(Map.of("x", 1L));
        assertEquals(1, e.evaluate("x"));
        assertThrows(IllegalArgumentException.class, () -> e.evaluate("X"));
    }

    @Test
    void negativeVariableValues() {
        ExpressionEvaluator e = new ExpressionEvaluator(Map.of("x", -5L));
        assertEquals(-5, e.evaluate("x"));
        assertEquals(5, e.evaluate("-x"));
        assertEquals(25, e.evaluate("x ^ 2"));
        assertEquals(-25, e.evaluate("-x ^ 2 * -1 * -1 * 1") * 1);
    }

    @Test
    void unknownVariableIsSyntaxError() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> eval("y + 1"));
        assertTrue(ex.getMessage().contains("unknown variable 'y'"));
    }

    @Test
    void identifierFollowedByDigitsIsOneToken() {
        ExpressionEvaluator e = new ExpressionEvaluator(Map.of("x", 1L));
        // "x2" is a single (unknown) identifier, not x followed by 2
        assertThrows(IllegalArgumentException.class, () -> e.evaluate("x2"));
    }

    @Test
    void numberImmediatelyFollowedByIdentifierIsSyntaxError() {
        ExpressionEvaluator e = new ExpressionEvaluator(Map.of("x", 1L));
        assertThrows(IllegalArgumentException.class, () -> e.evaluate("2x"));
        assertThrows(IllegalArgumentException.class, () -> e.evaluate("1x"));
    }

    @Test
    void defaultConstructorHasNoVariables() {
        assertEquals(2, eval("1+1"));
        assertThrows(IllegalArgumentException.class, () -> eval("x"));
    }

    @Test
    void variableMapIsCopiedDefensively() {
        Map<String, Long> vars = new HashMap<>();
        vars.put("x", 1L);
        ExpressionEvaluator e = new ExpressionEvaluator(vars);
        vars.put("x", 2L);
        vars.put("y", 3L);
        assertEquals(1, e.evaluate("x"));
        assertThrows(IllegalArgumentException.class, () -> e.evaluate("y"));
    }

    // ------------------------------------------------------------------
    // Constructor validation
    // ------------------------------------------------------------------

    @Test
    void nullMapThrowsNullPointerException() {
        assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(null));
    }

    @Test
    void nullValueInMapThrowsNullPointerException() {
        Map<String, Long> vars = new HashMap<>();
        vars.put("a", null);
        assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(vars));
    }

    @Test
    void nullKeyInMapThrowsNullPointerException() {
        Map<String, Long> vars = new HashMap<>();
        vars.put(null, 1L);
        assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(vars));
    }

    @Test
    void emptyMapIsAccepted() {
        ExpressionEvaluator e = assertDoesNotThrow(() -> new ExpressionEvaluator(Map.of()));
        assertEquals(3, e.evaluate("1 + 2"));
    }

    // ------------------------------------------------------------------
    // Syntax errors
    // ------------------------------------------------------------------

    @Test
    void nullExpressionThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> eval(null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "   ", "\t", "\n", " \t \n "})
    void blankExpressionThrowsIllegalArgumentException(String expr) {
        assertThrows(IllegalArgumentException.class, () -> eval(expr));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "1 +",
            "1 -",
            "1 *",
            "1 /",
            "1 %",
            "2 ^",
            "+",
            "-",
            "(",
            ")",
            "(1",
            "1)",
            "()",
            "(1 + 2",
            "1 + (2 * (3 - 1)",
            "1 2",
            "1 (2)",
            "(1)(2)",
            "*3",
            "/3",
            "%3",
            "^2",
            "1 + * 2",
            "1 +* 2",
            "2 ^ ^ 3",
            "1 * / 2",
            "$",
            "1 $ 2",
            "1 & 2",
            "1 = 1",
            "1,2",
            "1.5",
            "#",
            "1\n+2"
    })
    void malformedExpressionsThrowIllegalArgumentException(String expr) {
        assertThrows(IllegalArgumentException.class, () -> eval(expr));
    }

    @Test
    void trailingTokenErrorMentionsPosition() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> eval("1)"));
        assertTrue(ex.getMessage().contains("unexpected ')'"));
        assertTrue(ex.getMessage().contains("position 1"));
    }

    @Test
    void missingClosingParenthesisErrorMentionsPosition() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> eval("(1"));
        assertTrue(ex.getMessage().contains("missing ')'"));
        assertTrue(ex.getMessage().contains("position 2"));
    }

    @Test
    void unexpectedEndErrorMentionsPosition() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> eval("1 +"));
        assertTrue(ex.getMessage().contains("unexpected end of expression"));
        assertTrue(ex.getMessage().contains("position 3"));
    }

    // ------------------------------------------------------------------
    // Parenthesis depth
    // ------------------------------------------------------------------

    @Test
    void maxDepthConstantValue() {
        assertEquals(32, ExpressionEvaluator.MAX_DEPTH);
    }

    @Test
    void nestingAtMaxDepthIsAllowed() {
        int n = ExpressionEvaluator.MAX_DEPTH;
        String expr = "(".repeat(n) + "1" + ")".repeat(n);
        assertEquals(1, eval(expr));
    }

    @Test
    void nestingBeyondMaxDepthIsSyntaxError() {
        int n = ExpressionEvaluator.MAX_DEPTH + 1;
        String expr = "(".repeat(n) + "1" + ")".repeat(n);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> eval(expr));
        assertTrue(ex.getMessage().contains("nested deeper"));
    }

    @Test
    void manySequentialGroupsDoNotAccumulateDepth() {
        StringBuilder sb = new StringBuilder("(1)");
        for (int i = 0; i < 100; i++) {
            sb.append(" + (1)");
        }
        assertEquals(101, eval(sb.toString()));
    }

    @Test
    void depthIsCountedPerNestingNotPerGroup() {
        int n = ExpressionEvaluator.MAX_DEPTH;
        String nested = "(".repeat(n) + "1" + ")".repeat(n);
        assertEquals(2, eval(nested + " + " + nested));
    }

    // ------------------------------------------------------------------
    // Evaluator reuse
    // ------------------------------------------------------------------

    @Test
    void evaluatorCanBeReusedAcrossCalls() {
        assertEquals(3, eval("1 + 2"));
        assertEquals(12, eval("3 * 4"));
        assertEquals(3, eval("1 + 2"));
    }

    @Test
    void evaluatorRecoversAfterSyntaxError() {
        assertThrows(IllegalArgumentException.class, () -> eval("(1 + "));
        assertEquals(7, eval("3 + 4"));
    }

    @Test
    void evaluatorRecoversAfterArithmeticError() {
        assertThrows(ArithmeticException.class, () -> eval("1 / 0"));
        assertEquals(7, eval("3 + 4"));
    }

    @Test
    void evaluatorRecoversAfterDepthError() {
        int n = ExpressionEvaluator.MAX_DEPTH + 5;
        String tooDeep = "(".repeat(n) + "1" + ")".repeat(n);
        assertThrows(IllegalArgumentException.class, () -> eval(tooDeep));
        int ok = ExpressionEvaluator.MAX_DEPTH;
        assertEquals(1, eval("(".repeat(ok) + "1" + ")".repeat(ok)));
    }

    @Test
    void evaluatorRecoversAfterNullInput() {
        assertThrows(IllegalArgumentException.class, () -> eval(null));
        assertEquals(2, eval("1 + 1"));
    }

    // ------------------------------------------------------------------
    // Mixed / realistic
    // ------------------------------------------------------------------

    @Test
    @DisplayName("class-doc example: 2 * (x + 3) ^ 2")
    void classDocExample() {
        ExpressionEvaluator e = new ExpressionEvaluator(Map.of("x", 2L));
        assertEquals(50, e.evaluate("2 * (x + 3) ^ 2"));
    }

    @Test
    void complexExpression() {
        ExpressionEvaluator e = new ExpressionEvaluator(Map.of("a", 3L, "b", 4L));
        // (3^2 + 4^2) = 25; 25 % 7 = 4; 4 * -2 = -8; -8 + 100 / 5 = 12
        assertEquals(12, e.evaluate("(a ^ 2 + b ^ 2) % 7 * -2 + 100 / 5"));
    }
}
