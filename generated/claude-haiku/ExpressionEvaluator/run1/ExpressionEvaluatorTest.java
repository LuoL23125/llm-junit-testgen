package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ExpressionEvaluatorTest {

    private final ExpressionEvaluator eval = new ExpressionEvaluator();

    // ---------- Normal behavior ----------

    @Nested
    class Arithmetic {

        @ParameterizedTest
        @CsvSource({
                "1, 1",
                "42, 42",
                "1 + 2, 3",
                "10 - 4, 6",
                "3 * 4, 12",
                "20 / 4, 5",
                "17 % 5, 2",
                "2 + 3 * 4, 14",
                "(2 + 3) * 4, 20",
                "10 - 3 - 2, 5",
                "100 / 10 / 2, 5",
                "2 * 3 % 4, 2",
                "2 ^ 10, 1024",
                "2 ^ 3 ^ 2, 512",
                "0 ^ 0, 1",
                "0 ^ 5, 0",
                "7 ^ 1, 7",
                "1 ^ 1000000, 1",
                "-1 ^ 3, -1",
                "-1 ^ 4, 1",
                "-2 ^ 2, -4",
                "(-2) ^ 2, 4",
                "2 ^ -1 + 3, ",
        })
        void evaluatesValidExpressions(String expr, Long expected) {
            if (expected == null) {
                assertThrows(ArithmeticException.class, () -> eval.evaluate(expr));
            } else {
                assertEquals(expected, eval.evaluate(expr));
            }
        }

        @Test
        void integerDivisionTruncatesTowardZero() {
            assertEquals(-3, eval.evaluate("-7 / 2"));
            assertEquals(3, eval.evaluate("7 / -2"));
        }

        @Test
        void remainderTakesSignOfDividend() {
            assertEquals(-1, eval.evaluate("-7 % 3"));
            assertEquals(1, eval.evaluate("7 % -3"));
        }

        @Test
        void unaryPlusIsIdentity() {
            assertEquals(5, eval.evaluate("+5"));
            assertEquals(-5, eval.evaluate("+-5"));
            assertEquals(5, eval.evaluate("--5"));
        }

        @Test
        void unaryMinusAfterCaretIsAllowedButNegativeExponentFails() {
            assertThrows(ArithmeticException.class, () -> eval.evaluate("2 ^ -1"));
        }

        @Test
        void powerWithLargeExponentOfBaseOneOrZeroDoesNotLoop() {
            assertEquals(1, eval.evaluate("1 ^ 9223372036854775807"));
            assertEquals(0, eval.evaluate("0 ^ 9223372036854775807"));
            assertEquals(1, eval.evaluate("-1 ^ 9223372036854775807"));
        }

        @Test
        void longBoundaryValuesWork() {
            assertEquals(Long.MAX_VALUE, eval.evaluate("9223372036854775807"));
            assertEquals(Long.MIN_VALUE, eval.evaluate("-9223372036854775807 - 1"));
        }
    }

    // ---------- Whitespace ----------

    @Nested
    class Whitespace {

        @Test
        void spacesAndTabsBetweenTokensAreIgnored() {
            assertEquals(7, eval.evaluate("  1\t+\t2 * 3  "));
            assertEquals(7, eval.evaluate("1+2*3"));
        }

        @Test
        void whitespaceOnlyIsRejectedAsEmpty() {
            assertThrows(IllegalArgumentException.class, () -> eval.evaluate("   \t "));
        }
    }

    // ---------- Variables ----------

    @Nested
    class Variables {

        @Test
        void resolvesIdentifiersFromMap() {
            ExpressionEvaluator e = new ExpressionEvaluator(Map.of("x", 4L, "y_2", 10L));
            assertEquals(14, e.evaluate("x + y_2"));
            assertEquals(40, e.evaluate("x * y_2"));
        }

        @Test
        void identifiersAreCaseSensitive() {
            ExpressionEvaluator e = new ExpressionEvaluator(Map.of("x", 1L));
            assertThrows(IllegalArgumentException.class, () -> e.evaluate("X"));
        }

        @Test
        void identifierStartingWithUnderscoreIsAllowed() {
            ExpressionEvaluator e = new ExpressionEvaluator(Map.of("_a1", 9L));
            assertEquals(9, e.evaluate("_a1"));
        }

        @Test
        void unknownVariableThrows() {
            assertThrows(IllegalArgumentException.class, () -> eval.evaluate("missing + 1"));
        }

        @Test
        void identifierFollowedByDigitsIsOneToken() {
            ExpressionEvaluator e = new ExpressionEvaluator(Map.of("a1", 2L));
            assertEquals(2, e.evaluate("a1"));
        }

        @Test
        void variableMapIsCopiedDefensively() {
            Map<String, Long> source = new java.util.HashMap<>();
            source.put("x", 1L);
            ExpressionEvaluator e = new ExpressionEvaluator(source);
            source.put("x", 100L);
            assertEquals(1, e.evaluate("x"));
        }

        @Test
        void nullMapThrowsNpe() {
            assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(null));
        }

        @Test
        void nullKeyOrValueInMapThrowsNpe() {
            Map<String, Long> withNullValue = new java.util.HashMap<>();
            withNullValue.put("x", null);
            assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(withNullValue));

            Map<String, Long> withNullKey = new java.util.HashMap<>();
            withNullKey.put(null, 1L);
            assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(withNullKey));
        }
    }

    // ---------- Depth ----------

    @Nested
    class Nesting {

        @Test
        void parenthesesAtMaxDepthAreAccepted() {
            String expr = "(".repeat(ExpressionEvaluator.MAX_DEPTH) + "1"
                    + ")".repeat(ExpressionEvaluator.MAX_DEPTH);
            assertEquals(1, eval.evaluate(expr));
        }

        @Test
        void parenthesesBeyondMaxDepthAreRejected() {
            int d = ExpressionEvaluator.MAX_DEPTH + 1;
            String expr = "(".repeat(d) + "1" + ")".repeat(d);
            assertThrows(IllegalArgumentException.class, () -> eval.evaluate(expr));
        }
    }

    // ---------- Overflow ----------

    @Nested
    class Overflow {

        @Test
        void additionOverflowThrows() {
            assertThrows(ArithmeticException.class,
                    () -> eval.evaluate("9223372036854775807 + 1"));
        }

        @Test
        void subtractionOverflowThrows() {
            assertThrows(ArithmeticException.class,
                    () -> eval.evaluate("-9223372036854775807 - 2"));
        }

        @Test
        void multiplicationOverflowThrows() {
            assertThrows(ArithmeticException.class,
                    () -> eval.evaluate("4294967296 * 4294967296"));
        }

        @Test
        void negatingMinValueThrows() {
            ExpressionEvaluator e = new ExpressionEvaluator(Map.of("m", Long.MIN_VALUE));
            assertThrows(ArithmeticException.class, () -> e.evaluate("-m"));
        }

        @Test
        void minValueDividedByMinusOneThrows() {
            ExpressionEvaluator e = new ExpressionEvaluator(Map.of("m", Long.MIN_VALUE));
            assertThrows(ArithmeticException.class, () -> e.evaluate("m / -1"));
        }

        @Test
        void powerOverflowThrows() {
            assertThrows(ArithmeticException.class, () -> eval.evaluate("2 ^ 63"));
        }
    }

    // ---------- Error handling ----------

    @Nested
    class Errors {

        @Test
        void nullExpressionThrowsIllegalArgument() {
            assertThrows(IllegalArgumentException.class, () -> eval.evaluate(null));
        }

        @Test
        void emptyExpressionThrowsIllegalArgument() {
            assertThrows(IllegalArgumentException.class, () -> eval.evaluate(""));
        }

        @Test
        void divisionByZeroThrowsArithmetic() {
            assertThrows(ArithmeticException.class, () -> eval.evaluate("1 / 0"));
            assertThrows(ArithmeticException.class, () -> eval.evaluate("1 % 0"));
            assertThrows(ArithmeticException.class, () -> eval.evaluate("1 / (2 - 2)"));
        }

        @ParameterizedTest
        @ValueSource(strings = {
                "1 +",
                "* 2",
                "(1 + 2",
                "1 + 2)",
                "()",
                "1 2",
                "1 + + ",
                "1 $ 2",
                "1..2",
                "1 = 2",
                "@",
                "1 ^",
                "^ 2",
                "2 * * 3",
                "(",
                ")",
        })
        void malformedInputThrowsIllegalArgument(String expr) {
            assertThrows(IllegalArgumentException.class, () -> eval.evaluate(expr));
        }

        @Test
        void numberLiteralTooLargeThrowsIllegalArgument() {
            assertThrows(IllegalArgumentException.class,
                    () -> eval.evaluate("9223372036854775808"));
        }

        @Test
        void identifierCannotStartWithDigit() {
            ExpressionEvaluator e = new ExpressionEvaluator(Map.of("x", 1L));
            assertThrows(IllegalArgumentException.class, () -> e.evaluate("1x"));
        }
    }
}
