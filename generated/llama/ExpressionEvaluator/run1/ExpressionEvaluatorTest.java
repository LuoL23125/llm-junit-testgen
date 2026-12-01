package edu.neu.testgen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ExpressionEvaluatorTest {

    private final ExpressionEvaluator evaluator = new ExpressionEvaluator();

    // ---------- helpers ----------

    private static String nests(int depth) {
        return "(".repeat(depth) + "1" + ")".repeat(depth);
    }

    private void assertEvaluates(String expr, long expected) {
        assertEquals(expected, evaluator.evaluate(expr),
                () -> "expression: " + expr);
    }

    private void assertEvaluates(ExpressionEvaluator ev, String expr, long expected) {
        assertEquals(expected, ev.evaluate(expr),
                () -> "expression: " + expr);
    }

    // ---------- basic arithmetic ----------

    @Test
    void simpleAddition() {
        assertEvaluates("1+2", 3);
    }

    @Test
    void simpleSubtraction() {
        assertEvaluates("5-3", 2);
    }

    @Test
    void simpleMultiplication() {
        assertEvaluates("2*3", 6);
    }

    @Test
    void simpleDivision() {
        assertEvaluates("7/2", 3);
    }

    @Test
    void simpleModulo() {
        assertEvaluates("7%3", 1);
    }

    @Test
    void simplePower() {
        assertEvaluates("2^3", 8);
    }

    // ---------- precedence & associativity ----------

    @Test
    void mulBeforeAdd() {
        assertEvaluates("2+3*4", 14);
        assertEvaluates("2*3+4", 10);
    }

    @Test
    void powerBeforeMul() {
        assertEvaluates("2*3^2", 18);
        assertEvaluates("2^3*2", 16);
    }

    @Test
    void parenthesesOverride() {
        assertEvaluates("(2+3)*4", 20);
        assertEvaluates("2*(3+4)", 14);
    }

    @Test
    void powerRightAssociative() {
        assertEvaluates("2 ^ 3 ^ 2", 512); // 2^(3^2)=2^9
        assertEvaluates("2 ^ 2 ^ 3", 256); // 2^(8)
    }

    @Test
    void leftAssociativeAddSub() {
        assertEvaluates("10-3-2", 5);
        assertEvaluates("10+3-2", 11);
    }

    @Test
    void leftAssociativeMulDiv() {
        assertEvaluates("100/10/2", 5);
        assertEvaluates("100/10*2", 20);
    }

    // ---------- unary ----------

    @Test
    void unaryMinusLooserThanPower() {
        assertEvaluates("-2 ^ 2", -4);
        assertEvaluates("-2 ^ 3", -8);
        assertEvaluates("(-2) ^ 2", 4);
        assertEvaluates("(-2) ^ 3", -8);
    }

    @Test
    void unaryPlus() {
        assertEvaluates("+2", 2);
        assertEvaluates("2*+3", 6);
        assertEvaluates("++2", 2);
    }

    @Test
    void multipleUnary() {
        assertEvaluates("--2", 2);
        assertEvaluates("---2", -2);
        assertEvaluates("-+2", -2);
        assertEvaluates("+-2", -2);
        assertEvaluates("--2 ^ 2", 4); // --(2^2) = 4
    }

    @Test
    void unaryAfterPower() {
        assertEvaluates("2 ^ +2", 4);
        assertEvaluates("2 ^ -2", 0, true); // will throw, tested separately - here we test plus path
        assertEvaluates("2 ^ +0", 1);
    }

    private void assertEvaluates(String expr, long expected, boolean dummy) {
        // overload not used for success case of negative exponent, kept for symmetry
        assertEvaluates(expr, expected);
    }

    // ---------- division semantics ----------

    @ParameterizedTest
    @CsvSource({
            "7/2, 3",
            "-7/2, -3",
            "7/-2, -3",
            "-7/-2, 3",
            "0/5, 0"
    })
    void divisionTruncatesTowardZero(String expr, long expected) {
        assertEvaluates(expr, expected);
    }

    @ParameterizedTest
    @CsvSource({
            "7%3, 1",
            "-7%3, -1",
            "7%-3, 1",
            "-7%-3, -1",
            "0%5, 0"
    })
    void moduloSignOfDividend(String expr, long expected) {
        assertEvaluates(expr, expected);
    }

    // ---------- power edge cases ----------

    @Test
    void zeroPowerZeroIsOne() {
        assertEvaluates("0 ^ 0", 1);
    }

    @Test
    void zeroPowerPositive() {
        assertEvaluates("0 ^ 5", 0);
    }

    @Test
    void onePowerLarge() {
        assertEvaluates("1 ^ 999999999", 1);
        assertEvaluates("1 ^ 9223372036854775807", 1);
    }

    @Test
    void minusOnePower() {
        assertEvaluates("(-1) ^ 2", 1);
        assertEvaluates("(-1) ^ 3", -1);
        assertEvaluates("(-1) ^ 0", 1);
        assertEvaluates("(-1) ^ 1000000", 1);
    }

    @Test
    void powerExponentZero() {
        assertEvaluates("5 ^ 0", 1);
        assertEvaluates("-5 ^ 0", 1); // -(5^0) = -1? actually unary looser: -(5^0)= -1, but check
        // -(5^0) = -1 per spec
        assertEvaluates("-5 ^ 0", -1);
        assertEvaluates("(-5) ^ 0", 1);
    }

    // ---------- whitespace ----------

    @Test
    void spacesIgnored() {
        assertEvaluates(" 2 + 3 ", 5);
        assertEvaluates("2 * ( 3 + 4 )", 14);
    }

    @Test
    void tabsIgnored() {
        assertEvaluates("\t2\t+\t3", 5);
        assertEvaluates("2\t*\t3", 6);
    }

    @Test
    void whitespaceAroundPowerAndUnary() {
        assertEvaluates(" -2 ^ 2 ", -4);
        assertEvaluates("2 ^ -1", 0, true); // parse OK, will throw for neg exponent - tested later
    }

    // ---------- variables ----------

    @Test
    void variableLookup() {
        ExpressionEvaluator ev = new ExpressionEvaluator(Map.of("x", 5L));
        assertEvaluates(ev, "x", 5);
        assertEvaluates(ev, "x+1", 6);
        assertEvaluates(ev, "2 * (x + 3) ^ 2", 128); // (5+3)^2=64*2
    }

    @Test
    void variableUnderscoreAndDigits() {
        ExpressionEvaluator ev = new ExpressionEvaluator(Map.of("_a1", 10L, "a_2", 20L));
        assertEvaluates(ev, "_a1 + a_2", 30);
    }

    @Test
    void variableCaseSensitive() {
        ExpressionEvaluator ev = new ExpressionEvaluator(Map.of("x", 1L, "X", 2L));
        assertEvaluates(ev, "x", 1);
        assertEvaluates(ev, "X", 2);
        assertThrows(IllegalArgumentException.class, () -> ev.evaluate("y"));
    }

    @Test
    void variableWithUnderscoreOnly() {
        ExpressionEvaluator ev = new ExpressionEvaluator(Map.of("_", 42L));
        assertEvaluates(ev, "_", 42);
    }

    @Test
    void variablesMapIsCopied() {
        Map<String, Long> m = new HashMap<>();
        m.put("x", 1L);
        ExpressionEvaluator ev = new ExpressionEvaluator(m);
        m.put("x", 99L);
        assertEvaluates(ev, "x", 1);
    }

    // ---------- numbers ----------

    @Test
    void maxLongLiteral() {
        assertEvaluates("9223372036854775807", Long.MAX_VALUE);
    }

    @Test
    void minLongLiteralViaUnary() {
        // literal itself cannot be MIN_VALUE, but -9223372036854775807-1 works
        assertEvaluates("-9223372036854775807 - 1", Long.MIN_VALUE);
    }

    // ---------- parentheses depth ----------

    @Test
    void maxDepthExactly() {
        assertEvaluates(nests(ExpressionEvaluator.MAX_DEPTH), 1);
        assertEvaluates("(".repeat(ExpressionEvaluator.MAX_DEPTH - 1) + "2+3" + ")".repeat(ExpressionEvaluator.MAX_DEPTH - 1), 5);
    }

    @Test
    void maxDepthExceeded() {
        String tooDeep = "(".repeat(ExpressionEvaluator.MAX_DEPTH + 1) + "1" + ")".repeat(ExpressionEvaluator.MAX_DEPTH + 1);
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(tooDeep));
    }

    @Test
    void depthIsPerNestingNotTotal() {
        // two separate deep nests should be OK because depth resets between parses? Actually same evaluation depth is cumulative but balanced.
        // The evaluator tracks current depth, so sequential (1)+(1) never exceeds.
        assertEvaluates("(1)+(1)", 2);
        // nested depth accounting: ((1)) has depth 2 per javadoc
        assertEvaluates("((1))", 1);
    }

    // ---------- overflow & arithmetic exceptions ----------

    @Test
    void additionOverflow() {
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("9223372036854775807 + 1"));
    }

    @Test
    void subtractionOverflow() {
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("-9223372036854775807 - 2"));
    }

    @Test
    void multiplicationOverflow() {
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("9223372036854775807 * 2"));
    }

    @Test
    void negationOverflow() {
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("-(-9223372036854775807 - 1)"));
    }

    @Test
    void divisionOverflowMinDivMinusOne() {
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("(-9223372036854775807 - 1) / -1"));
    }

    @Test
    void powerOverflow() {
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("2 ^ 63"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("10 ^ 19"));
    }

    @Test
    void divisionByZero() {
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("1/0"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("1/(2-2)"));
    }

    @Test
    void moduloByZero() {
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("1%0"));
    }

    @Test
    void negativeExponent() {
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("2 ^ -1"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("2 ^ (-1)"));
        assertThrows(ArithmeticException.class, () -> evaluator.evaluate("5 ^ -100"));
    }

    // ---------- syntax errors -> IllegalArgumentException ----------

    @Test
    void nullExpression() {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(null));
    }

    @Test
    void blankExpressions() {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(""));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("   "));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("\t  \t"));
    }

    @Test
    void numberTooLarge() {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("9223372036854775808"));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("99999999999999999999"));
    }

    @Test
    void unknownVariable() {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("y"));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("x + 1"));
    }

    @Test
    void unexpectedToken() {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("+"));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("*2"));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("2+*3"));
    }

    @Test
    void missingClosingParen() {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("(1+2"));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("((1)"));
    }

    @Test
    void extraClosingParen() {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("(1))"));
    }

    @Test
    void emptyParens() {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("()"));
    }

    @Test
    void trailingGarbage() {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("1+2 abc"));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("1 2"));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("2 2"));
    }

    @Test
    void invalidCharacters() {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("2 & 3"));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("2 $ 3"));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("2\n+3"));
    }

    @Test
    void unexpectedEnd() {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("2 +"));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate("(2 + 3"));
    }

    // ---------- constructor contract ----------

    @Test
    void constructorNullMap() {
        assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(null));
    }

    @Test
    void constructorNullKey() {
        Map<String, Long> m = new HashMap<>();
        m.put(null, 1L);
        assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(m));
    }

    @Test
    void constructorNullValue() {
        Map<String, Long> m = new HashMap<>();
        m.put("x", null);
        assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(m));
    }

    @Test
    void noArgConstructorHasNoVariables() {
        ExpressionEvaluator ev = new ExpressionEvaluator();
        assertThrows(IllegalArgumentException.class, () -> ev.evaluate("x"));
    }

    // ---------- complex / integration ----------

    @Test
    void complexExpressionFromJavadoc() {
        ExpressionEvaluator ev = new ExpressionEvaluator(Map.of("x", 2L));
        assertEvaluates(ev, "2 * (x + 3) ^ 2", 50); // (2+3)^2=25*2
    }

    @Test
    void allOperatorsTogether() {
        // 2 + 3*4^2 %5 - -1 = 2 + 3*16%5 +1 =2+48%5+1=2+3+1=6
        assertEvaluates("2 + 3 * 4 ^ 2 % 5 - -1", 6);
    }

    @Test
    void powerWithUnaryBaseParens() {
        assertEvaluates("2 ^ (1+1)", 4);
        assertEvaluates("(2+1) ^ (1+1)", 9);
    }

    @Test
    void longChainWithWhitespace() {
        assertEvaluates(" 1 + 2 + 3 + 4 + 5 ", 15);
    }

    @Test
    void moduloWithNegativeDividend() {
        assertEvaluates("-10 % 3", -1);
    }

    @Test
    void divisionWithNegative() {
        assertEvaluates("-10 / 3", -3);
    }
}
