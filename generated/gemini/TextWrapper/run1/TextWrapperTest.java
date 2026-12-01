package edu.neu.testgen;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TextWrapperTest {

    @Nested
    @DisplayName("wrap() tests")
    class WrapTests {

        @Test
        @DisplayName("Should throw IllegalArgumentException when text is null")
        void wrapThrowsOnNullText() {
            assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap(null, 10));
        }

        @ParameterizedTest(name = "width = {0}")
        @ValueSource(ints = {0, -1, -10})
        @DisplayName("Should throw IllegalArgumentException when width < 1")
        void wrapThrowsOnInvalidWidth(int invalidWidth) {
            assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap("hello", invalidWidth));
        }

        @Test
        @DisplayName("Should wrap empty string as single empty line")
        void wrapEmptyString() {
            List<String> result = TextWrapper.wrap("", 10);
            assertEquals(List.of(""), result);
        }

        @Test
        @DisplayName("Should wrap whitespace-only line as single empty line")
        void wrapWhitespaceOnly() {
            List<String> result = TextWrapper.wrap("   \t  ", 10);
            assertEquals(List.of(""), result);
        }

        @Test
        @DisplayName("Should preserve empty lines when separated by newlines")
        void wrapMultipleNewlines() {
            List<String> result = TextWrapper.wrap("a\n\nb", 10);
            assertEquals(List.of("a", "", "b"), result);
        }

        @Test
        @DisplayName("Should greedily pack words within width")
        void wrapGreedyPacking() {
            String text = "the quick brown fox";
            List<String> result = TextWrapper.wrap(text, 10);
            // "the quick" (9 chars)
            // "brown fox" (9 chars)
            assertEquals(List.of("the quick", "brown fox"), result);
        }

        @Test
        @DisplayName("Should collapse multiple spaces and tabs to single spaces")
        void wrapCollapsesWhitespace() {
            String text = "hello \t   world  \t test";
            List<String> result = TextWrapper.wrap(text, 20);
            assertEquals(List.of("hello world test"), result);
        }

        @Test
        @DisplayName("Should break word longer than width into exact chunks without hyphen")
        void wrapLongWordSplitting() {
            String text = "abcdefghijk";
            List<String> result = TextWrapper.wrap(text, 4);
            assertEquals(List.of("abcd", "efgh", "ijk"), result);
        }

        @Test
        @DisplayName("Should allow trailing chunk of long word to share line with subsequent words")
        void wrapLongWordFollowedByWords() {
            String text = "abcdefgh hi";
            List<String> result = TextWrapper.wrap(text, 5);
            // "abcde", "fgh hi" (length 6 > 5) -> "abcde", "fgh", "hi"
            // Let's check with width 7:
            // "abcdefgh hi" -> width 6: "abcdef", remainder "gh" + " " + "hi" = "gh hi" (length 5 <= 6)
            List<String> result2 = TextWrapper.wrap("abcdefgh hi", 6);
            assertEquals(List.of("abcdef", "gh hi"), result2);
        }

        @Test
        @DisplayName("Should flush current line before splitting a long word")
        void wrapFlushBeforeLongWord() {
            String text = "hi abcdef";
            List<String> result = TextWrapper.wrap(text, 4);
            // "hi" stays on line 1, then "abcd" on line 2, "ef" on line 3
            assertEquals(List.of("hi", "abcd", "ef"), result);
        }

        @Test
        @DisplayName("Should handle trailing and leading newlines correctly")
        void wrapTrailingAndLeadingNewlines() {
            String text = "\nhello\n";
            List<String> result = TextWrapper.wrap(text, 10);
            assertEquals(List.of("", "hello", ""), result);
        }
    }

    @Nested
    @DisplayName("justify() tests")
    class JustifyTests {

        @Test
        @DisplayName("Should throw IllegalArgumentException when text is null")
        void justifyThrowsOnNullText() {
            assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify(null, 10));
        }

        @ParameterizedTest(name = "width = {0}")
        @ValueSource(ints = {0, -1, -5})
        @DisplayName("Should throw IllegalArgumentException when width < 1")
        void justifyThrowsOnInvalidWidth(int invalidWidth) {
            assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify("hello", invalidWidth));
        }

        @Test
        @DisplayName("Should leave single-line paragraph unjustified")
        void justifySingleLineParagraph() {
            List<String> result = TextWrapper.justify("hello world", 15);
            assertEquals(List.of("hello world"), result);
        }

        @Test
        @DisplayName("Should evenly distribute extra spaces across gaps")
        void justifyEvenDistribution() {
            // "a b c" wrapped at width 7:
            // line 1: "a b c" followed by line 2: "d"
            // line 1 has 3 words, 2 gaps, 3 non-space letters -> total spaces = 7 - 3 = 4
            // base = 4 / 2 = 2, extra = 0. Each gap gets 2 spaces: "a  b  c"
            List<String> result = TextWrapper.justify("a b c\nd", 7);
            assertEquals(List.of("a  b  c", "d"), result);
        }

        @Test
        @DisplayName("Should assign extra spaces to leftmost gaps when uneven")
        void justifyUnevenDistributionLeftLeaning() {
            // "a b c d" -> length 7
            // with width 8, followed by next line:
            // 4 words, 3 gaps, letters = 4. totalSpaces = 8 - 4 = 4.
            // base = 4 / 3 = 1, extra = 1.
            // gap 0 gets 2 spaces, gap 1 gets 1, gap 2 gets 1.
            // result line: "a  b c d"
            List<String> result = TextWrapper.justify("a b c d\ne", 8);
            assertEquals(List.of("a  b c d", "e"), result);
        }

        @Test
        @DisplayName("Should not pad single-word line even when followed by another line")
        void justifySingleWordLineNotPadded() {
            // Long word broken into pieces:
            // "toolongword" with width 5 -> "toolo", "ngwor", "d"
            // "toolo" has 1 word -> gaps = 0 -> left as is
            List<String> result = TextWrapper.justify("toolongword", 5);
            assertEquals(List.of("toolo", "ngwor", "d"), result);
        }

        @Test
        @DisplayName("Should justify each paragraph independently")
        void justifyMultipleParagraphs() {
            String text = "one two three\nfour five six";
            // width 10:
            // Para 1: "one two" (7 chars) followed by "three" -> "one two" padded to 10: 1 gap, 4 spaces: "one    two"
            //         "three" is last line of para 1 -> left as is
            // Para 2: "four five" (9 chars) followed by "six" -> padded to 10: "four  five"
            //         "six" is last line of para 2 -> left as is
            List<String> result = TextWrapper.justify(text, 10);
            assertEquals(List.of("one   two", "three", "four  five", "six"), result);
        }

        @Test
        @DisplayName("Should handle empty lines within paragraphs correctly")
        void justifyEmptyLines() {
            List<String> result = TextWrapper.justify("\n\n", 10);
            assertEquals(List.of("", "", ""), result);
        }
    }

    @Nested
    @DisplayName("truncate() tests")
    class TruncateTests {

        @Test
        @DisplayName("Should throw IllegalArgumentException when s or ellipsis is null")
        void truncateThrowsOnNullArguments() {
            assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate(null, 5, "..."));
            assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("test", 5, null));
        }

        @Test
        @DisplayName("Should throw IllegalArgumentException when maxLength < 0")
        void truncateThrowsOnNegativeMaxLength() {
            assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("test", -1, "..."));
        }

        @Test
        @DisplayName("Should throw IllegalArgumentException when ellipsis length > maxLength")
        void truncateThrowsWhenEllipsisLongerThanMaxLength() {
            assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("test", 2, "..."));
        }

        @Test
        @DisplayName("Should return original string unchanged if length <= maxLength")
        void truncateDoesNotShortenFittingString() {
            assertEquals("hello", TextWrapper.truncate("hello", 10, "..."));
            assertEquals("hello", TextWrapper.truncate("hello", 5, "..."));
            assertEquals("", TextWrapper.truncate("", 0, ""));
        }

        @Test
        @DisplayName("Should truncate and append ellipsis to exact maxLength")
        void truncateAppendsEllipsis() {
            String result = TextWrapper.truncate("hello world", 8, "...");
            assertEquals("hello...", result);
            assertEquals(8, result.length());
        }

        @Test
        @DisplayName("Should handle empty ellipsis")
        void truncateWithEmptyEllipsis() {
            String result = TextWrapper.truncate("abcdef", 3, "");
            assertEquals("abc", result);
        }

        @Test
        @DisplayName("Should handle maxLength equal to ellipsis length")
        void truncateMaxLengthEqualsEllipsisLength() {
            String result = TextWrapper.truncate("abcdef", 3, "...");
            assertEquals("...", result);
        }
    }
}
