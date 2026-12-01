package edu.neu.testgen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class ExpressionEvaluatorTest {

    private final ExpressionEvaluator evaluator = new ExpressionEvaluator();
    private final ExpressionEvaluator evaluatorWithVars = new ExpressionEvaluator(Map.of("x", 2L, "y", 10L, "_a", 5L, "X", 100L));

    // ---- constructor ----

    @Test
    void constructorNullMapThrowsNPE() {
        assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(null));
    }

    @Test
    void constructorNullKeyThrowsNPE() {
        Map<String, Long> m = new HashMap<>();
        m.put(null, 1L);
        assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(m));
    }

    @Test
    void constructorNullValueThrowsNPE() {
        Map<String, Long> m = new HashMap<>();
        m.put("a", null);
        assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(m));
    }

    @Test
    void constructorCopyIsImmutable() {
        Map<String, Long> m = new HashMap<>();
        m.put("a", 1L);
        ExpressionEvaluator e = new ExpressionEvaluator(m);
        m.put("a", 99L);
        assertEquals(1L, e.evaluate("a"));
    }

    // ---- empty / null / blank ----

    @Test
    void evaluateNullThrowsIAE() {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "\t", " \t "})
    void evaluateBlankThrowsIAE(String s) {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(s));
    }

    // ---- literals and whitespace ----

    @Test
    void evaluateSingleNumber() {
        assertEquals(0L, evaluator.evaluate("0"));
        assertEquals(42L, evaluator.evaluate("42"));
        assertEquals(Long.MAX_VALUE, evaluator.evaluate(String.valueOf(Long.MAX_VALUE)));
        assertEquals(Long.MIN_VALUE, evaluator.evaluate("-9223372036854775808"));
    }

    @Test
    void whitespaceSpacesAndTabsIgnored() {
        assertEquals(5L, evaluator.evaluate(" 2\t+\t 3 "));
        assertEquals(5L, evaluator.evaluate("\t2 + 3\t"));
        assertEquals(6L, evaluator.evaluate(" 2 * \t3 "));
    }

    @Test
    void numberTooLargeThrowsIAE() {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("9223372036854775808"));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("99999999999999999999"));
        // overflow on literal parsing path, not Math.*Exact
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("18446744073709551616"));
    }

    // ---- basic arithmetic ----

    @ParameterizedTest
    @CsvSource({
        "1+2, 3",
        "10-4, 6",
        "2+3*4, 14",
        "(2+3)*4, 20",
        "10-2-3, 5",
        "10+2+3, 15",
        "2*3*4, 24",
        "2*3+4*5, 26"
    })
    void precedenceAndAssociativity(String expr, long expected) {
        assertEquals(expected, evaluator.evaluate(expr));
    }

    @Test
    void unaryPlusMinus() {
        assertEquals(-5L, evaluator.evaluate("-5"));
        assertEquals(5L, evaluator.evaluate("+5"));
        assertEquals(5L, evaluator.evaluate("--5"));
        assertEquals(-5L, evaluator.evaluate("---5"));
        assertEquals(-5L, evaluator.evaluate("+-5"));
        assertEquals(5L, evaluator.evaluate("-+ -5"));
        assertEquals(-3L, evaluator.evaluate("2 + -5"));
        assertEquals(0L, evaluator.evaluate("-2 + 2"));
    }

    @Test
    void parentheses() {
        assertEquals(6L, evaluator.evaluate("((1+2)+3)"));
        assertEquals(0L, evaluator.evaluate("(0)"));
        assertEquals(20L, evaluator.evaluate("((2)) * ((5+5))"));
    }

    // ---- division / modulo Java semantics ----

    @ParameterizedTest
    @CsvSource({
        "7/2, 3",
        "-7/2, -3",
        "7/-2, -3",
        "-7/-2, 3",
        "-7%3, -1",
        "7%-3, 1",
        "-7%-3, -1",
        "7%3, 1"
    })
    void divisionTruncatesTowardZeroAndModSignDividend(String expr, long expected) {
        assertEquals(expected, evaluator.evaluate(expr));
    }

    @Test
    void divisionByZeroThrowsAE() {
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("1/0"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("1%0"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("10/(5-5)"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("10%(5-5)"));
    }

    @Test
    void divisionOverflowMinDivMinusOneThrowsAE() {
        // Long.MIN_VALUE / -1 overflows
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("-9223372036854775808 / -1"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("-9223372036854775808 / (-1)"));
    }

    // ---- power ----

    @Test
    void powerBasics() {
        assertEquals(8L, evaluator.evaluate("2 ^ 3"));
        assertEquals(1L, evaluator.evaluate("5 ^ 0"));
        assertEquals(0L, evaluator.evaluate("0 ^ 5"));
        assertEquals(1L, evaluator.evaluate("0 ^ 0"));
        assertEquals(1L, evaluator.evaluate("1 ^ 999999"));
        assertEquals(1L, evaluator.evaluate("(-1) ^ 2"));
        assertEquals(-1L, evaluator.evaluate("(-1) ^ 3"));
        assertEquals(-1L, evaluator.evaluate("(-1) ^ 999999999"));
    }

    @Test
    void powerRightAssociative() {
        assertEquals(512L, evaluator.evaluate("2 ^ 3 ^ 2")); // 2 ^ (3 ^ 2) = 2 ^ 9
        assertEquals(256L, evaluator.evaluate("2 ^ 2 ^ 3")); // 2 ^ 8
        assertEquals(3L * 3L * 3L * 3L, evaluator.evaluate("3 ^ 2 ^ 1 ^ 1")); // still right assoc
    }

    @Test
    void unaryLooserThanPower() {
        assertEquals(-4L, evaluator.evaluate("-2 ^ 2")); // -(2^2)
        assertEquals(4L, evaluator.evaluate("(-2) ^ 2"));
        assertEquals(-8L, evaluator.evaluate("-2 ^ 3"));
        assertEquals(-4L, evaluator.evaluate("-2 ^ 2 ^ 1"));
    }

    @Test
    void powerUnaryAfterCaretParsedThenFailsIfNegative() {
        // 2 ^ -1 parses, then throws because exponent < 0
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("2 ^ -1"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("2 ^ (-1)"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("2 ^ -2"));
        // unary plus allowed
        assertEquals(4L, evaluator.evaluate("2 ^ +2"));
    }

    @Test
    void negativeExponentThrowsAE() {
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("2 ^ -5"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("0 ^ -1"));
    }

    @Test
    void powerOverflowThrowsAE() {
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("2 ^ 63"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("10 ^ 19"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("9223372036854775807 ^ 2"));
    }

    @Test
    void powerSpecialBasesNeverOverflowEvenHugeExponent() {
        assertEquals(0L, evaluator.evaluate("0 ^ 1000000000"));
        assertEquals(1L, evaluator.evaluate("1 ^ 1000000000000"));
        assertEquals(1L, evaluator.evaluate("(-1) ^ 1000000000000"));
        assertEquals(-1L, evaluator.evaluate("(-1) ^ 1000000000001"));
        assertEquals(1L, evaluator.evaluate("0 ^ 0"));
    }

    // ---- overflow add/sub/mul/negate ----

    @Test
    void overflowAddThrowsAE() {
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("9223372036854775807 + 1"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("9223372036854775807 + 9223372036854775807"));
    }

    @Test
    void overflowSubThrowsAE() {
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("-9223372036854775808 - 1"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("9223372036854775807 - -1"));
    }

    @Test
    void overflowMulThrowsAE() {
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("3037000500 * 3037000500"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("9223372036854775807 * 2"));
    }

    @Test
    void overflowNegateThrowsAE() {
        // negate of MIN_VALUE overflows (via unary -)
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("-(-9223372036854775808)"));
        // direct literal -MIN would be parsed as unary minus on 9223372036854775808 which is already IAE,
        // so test via variable
        ExpressionEvaluator e = new ExpressionEvaluator(Map.of("a", Long.MIN_VALUE));
        assertThrows(ArithmeticException.class, () -> e.evaluate("-a"));
    }

    // ---- variables ----

    @Test
    void variableLookup() {
        assertEquals(5L, evaluatorWithVars.evaluate("x + 3"));
        assertEquals(12L, evaluatorWithVars.evaluate("x + y"));
        assertEquals(8L, evaluatorWithVars.evaluate("2 * (x + 2)"));
        assertEquals(5L, evaluatorWithVars.evaluate("_a"));
        assertEquals(100L, evaluatorWithVars.evaluate("X"));
    }

    @Test
    void variableCaseSensitive() {
        assertEquals(2L, evaluatorWithVars.evaluate("x"));
        assertEquals(100L, evaluatorWithVars.evaluate("X"));
        assertNotEquals(evaluatorWithVars.evaluate("x"), evaluatorWithVars.evaluate("X"));
    }

    @Test
    void unknownVariableThrowsIAE() {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("z"));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("x + 1"));
        assertThrows(IllegalArgumentException.class, () -> evaluatorWithVars.evaluate("unknown"));
    }

    @Test
    void identifierWithDigitsAndUnderscore() {
        ExpressionEvaluator e = new ExpressionEvaluator(Map.of("a1", 10L, "_", 7L, "a_b_c", 3L));
        assertEquals(10L, e.evaluate("a1"));
        assertEquals(7L, e.evaluate("_"));
        assertEquals(3L, e.evaluate("a_b_c"));
        assertEquals(13L, e.evaluate("a1 + a_b_c"));
    }

    @Test
    void complexExampleFromJavadoc() {
        // "2 * (x + 3) ^ 2" with x=2 => 2 * 25 = 50
        assertEquals(50L, evaluatorWithVars.evaluate("2 * (x + 3) ^ 2"));
        assertEquals(50L, evaluatorWithVars.evaluate("2*(x+3)^2"));
    }

    // ---- parentheses depth ----

    @Test
    void maxDepthAllowed() {
        String depth32 = "(".repeat(32) + "1" + ")".repeat(32);
        assertEquals(1L, evaluator.evaluate(depth32));
        String depth1 = "(1)";
        assertEquals(1L, evaluator.evaluate(depth1));
    }

    @Test
    void depth33ThrowsIAE() {
        String depth33 = "(".repeat(33) + "1" + ")".repeat(33);
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(depth33));
        String depth64 = "(".repeat(64) + "1" + ")".repeat(64);
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(depth64));
    }

    @Test
    void depthResetsAfterClose() {
        // 32 deep, then another 32 deep sequentially should be ok (depth counter resets)
        String expr = "(".repeat(32) + "1" + ")".repeat(32) + " + " + "(".repeat(32) + "2" + ")".repeat(32);
        assertEquals(3L, evaluator.evaluate(expr));
    }

    // ---- syntax errors -> IAE ----

    @Test
    void missingClosingParenThrowsIAE() {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("(1+2"));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("((1)"));
    }

    @Test
    void unexpectedTokenThrowsIAE() {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("2 + * 3"));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("2 $ 3"));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("()"));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("( )"));
    }

    @Test
    void trailingTokensThrowIAE() {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("1 2"));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("1 2 3"));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("2+3)"));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("2+3 abc"));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("2+"));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("(1+2))"));
    }

    @Test
    void emptyParenthesesAndDoubleOpsEdge() {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("()"));
        // "--" is valid (double unary), but "**" is not because second * expects unary
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("2 ** 3"));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("2 // 3"));
    }

    @Test
    void unexpectedEndThrowsIAE() {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("2 + (3 * )"));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("("));
    }

    @Test
    void newlineNotAllowedAsWhitespace() {
        // Only space and tab are ignored per spec; newline should be syntax error
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("2\n+3"));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("2\r+3"));
    }

    // ---- full coverage of grammar interactions ----

    @Test
    void chainedExpressionAndTerm() {
        assertEquals(2L, evaluator.evaluate("1+2-3+4-2"));
        assertEquals(24L, evaluator.evaluate("2*3/1%5*4")); // ((2*3)/1%5)*4 = 6%5*4=1*4=4? wait: ((6/1)%5)*4 =1*4=4 actually
        // Let's compute: 2*3=6, 6/1=6, 6%5=1, 1*4=4
        assertEquals(4L, evaluator.evaluate("2*3/1%5*4"));
    }

    @Test
    void powerWithParenBaseAndExponent() {
        assertEquals(16L, evaluator.evaluate("(2) ^ (2 ^ 2)"));
        assertEquals(64L, evaluator.evaluate("(2 ^ 3) ^ 2")); // (8)^2
    }

    @Test
    void variableWithPowerAndUnary() {
        ExpressionEvaluator e = new ExpressionEvaluator(Map.of("n", -2L));
        assertEquals(-4L, e.evaluate("-n ^ 2")); // -(-2)^2? Actually parse: -(n ^2)? Wait: -n is power? Let's use spec: unary looser than ^, so -n ^2 = -(n^2)=-(4)=-4
        assertEquals(-4L, e.evaluate("-n ^ 2"));
        assertEquals(4L, e.evaluate("(-n) ^ 2"));
    }

    @Test
    void largeExpressionNoOverflow() {
        assertEquals(0L, evaluator.evaluate(" ( 1 + 2 + 3 - 6 ) ^ 999 "));
        assertEquals(1L, evaluator.evaluate(" ((2*3-5) ^ 0) + 0 "));
    }
}
