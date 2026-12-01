package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class TextWrapperTest {

    @Nested
    @DisplayName("wrap")
    class WrapTests {

        @Test
        void emptyStringGivesSingleEmptyLine() {
            assertEquals(List.of(""), TextWrapper.wrap("", 5));
        }

        @Test
        void shortTextFitsOnOneLine() {
            assertEquals(List.of("hello"), TextWrapper.wrap("hello", 10));
        }

        @Test
        void lineExactlyWidthStaysTogether() {
            assertEquals(List.of("ab cd"), TextWrapper.wrap("ab cd", 5));
        }

        @Test
        void wordsThatDoNotFitGoToNextLine() {
            assertEquals(List.of("hello", "world"), TextWrapper.wrap("hello world", 5));
        }

        @Test
        void greedyWrapping() {
            assertEquals(List.of("the quick", "brown fox"),
                    TextWrapper.wrap("the quick brown fox", 10));
        }

        @Test
        void runsOfSpacesAndTabsCollapseAndAreTrimmed() {
            assertEquals(List.of("a b c"), TextWrapper.wrap("  a \t\t b   c  ", 10));
        }

        @Test
        void tabIsAWordSeparator() {
            assertEquals(List.of("a b"), TextWrapper.wrap("a\tb", 10));
        }

        @Test
        void wordExactlyWidthIsNotBroken() {
            assertEquals(List.of("abcd"), TextWrapper.wrap("abcd", 4));
        }

        @Test
        void longWordIsBrokenIntoWidthPieces() {
            assertEquals(List.of("abcd", "efgh", "ij"), TextWrapper.wrap("abcdefghij", 4));
        }

        @Test
        void longWordExactMultipleOfWidth() {
            assertEquals(List.of("abcd", "efgh"), TextWrapper.wrap("abcdefgh", 4));
        }

        @Test
        void longWordFlushesCurrentLineFirst() {
            assertEquals(List.of("hi", "abc", "def", "g", "xy"),
                    TextWrapper.wrap("hi abcdefg xy", 3));
        }

        @Test
        void lastPieceOfLongWordCanBeFollowedByMoreWords() {
            assertEquals(List.of("abcde", "fg x"), TextWrapper.wrap("abcdefg x", 5));
        }

        @Test
        void widthOne() {
            assertEquals(List.of("a", "b", "c"), TextWrapper.wrap("ab c", 1));
        }

        @Test
        void paragraphsAreWrappedSeparately() {
            assertEquals(List.of("a b", "", "c"), TextWrapper.wrap("a b\n\nc", 10));
        }

        @Test
        void trailingNewlineProducesEmptyLine() {
            assertEquals(List.of("a", ""), TextWrapper.wrap("a\n", 5));
        }

        @Test
        void whitespaceOnlyLineProducesEmptyLine() {
            assertEquals(List.of("a", "", "b"), TextWrapper.wrap("a\n   \t\nb", 5));
        }

        @Test
        void onlyNewlinesProduceEmptyLines() {
            assertEquals(List.of("", "", ""), TextWrapper.wrap("\n\n", 3));
        }

        @ParameterizedTest
        @ValueSource(ints = {1, 2, 3, 5, 8, 13, 40})
        void outputLinesRespectInvariants(int width) {
            String text = "The quick brown fox jumps over the lazy dog, supercalifragilistic word here.";
            List<String> lines = TextWrapper.wrap(text, width);
            StringBuilder letters = new StringBuilder();
            for (String line : lines) {
                assertTrue(line.length() <= width, "line too long: '" + line + "'");
                assertFalse(line.startsWith(" "), "leading space: '" + line + "'");
                assertFalse(line.endsWith(" "), "trailing space: '" + line + "'");
                assertFalse(line.contains("  "), "double space: '" + line + "'");
                letters.append(line.replace(" ", ""));
            }
            assertEquals(text.replace(" ", ""), letters.toString());
        }

        @Test
        void nullTextThrows() {
            assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap(null, 5));
        }

        @ParameterizedTest
        @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
        void invalidWidthThrows(int width) {
            assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap("abc", width));
        }

        @Test
        void invalidWidthMessage() {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> TextWrapper.wrap("abc", 0));
            assertEquals("width must be >= 1: 0", e.getMessage());
        }

        @Test
        void invalidWidthThrowsEvenForEmptyText() {
            assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap("", 0));
        }
    }

    @Nested
    @DisplayName("justify")
    class JustifyTests {

        @Test
        void emptyStringGivesSingleEmptyLine() {
            assertEquals(List.of(""), TextWrapper.justify("", 5));
        }

        @Test
        void singleLineIsNotPadded() {
            assertEquals(List.of("a b"), TextWrapper.justify("a b", 10));
        }

        @Test
        void nonLastLinesArePaddedLastLineIsNot() {
            assertEquals(List.of("the  quick", "brown  fox", "jumps"),
                    TextWrapper.justify("the quick brown fox jumps", 10));
        }

        @Test
        void extraSpacesGoToLeftGaps() {
            assertEquals(List.of("a    b   c", "dddddddddd"),
                    TextWrapper.justify("a b c dddddddddd", 10));
        }

        @Test
        void evenlyDividedSpaces() {
            assertEquals(List.of("aa  bb  cc", "dddddddddd"),
                    TextWrapper.justify("aa bb cc dddddddddd", 10));
        }

        @Test
        void lineAlreadyAtWidthIsUnchanged() {
            assertEquals(List.of("ab cd", "ef"), TextWrapper.justify("ab cd ef", 5));
        }

        @Test
        void singleWordLinesAreNotPadded() {
            assertEquals(List.of("abcde", "fgh", "xyz"), TextWrapper.justify("abcdefgh xyz", 5));
        }

        @Test
        void lastLineOfEachParagraphIsNotPadded() {
            assertEquals(List.of("a b", "c  d", "ee"), TextWrapper.justify("a b\nc d ee", 4));
        }

        @Test
        void emptyParagraphsArePreserved() {
            assertEquals(List.of("a", "", "b"), TextWrapper.justify("a\n\nb", 5));
        }

        @Test
        void nullTextThrows() {
            assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify(null, 5));
        }

        @ParameterizedTest
        @ValueSource(ints = {0, -5})
        void invalidWidthThrows(int width) {
            assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify("a b", width));
        }
    }

    @Nested
    @DisplayName("truncate")
    class TruncateTests {

        @Test
        void shorterStringUnchanged() {
            assertEquals("hello", TextWrapper.truncate("hello", 10, "..."));
        }

        @Test
        void stringExactlyMaxLengthUnchanged() {
            assertEquals("hello", TextWrapper.truncate("hello", 5, "..."));
        }

        @Test
        void longStringIsCutAndEllipsisAppended() {
            String result = TextWrapper.truncate("hello world", 8, "...");
            assertEquals("hello...", result);
            assertEquals(8, result.length());
        }

        @Test
        void ellipsisEqualToMaxLength() {
            assertEquals("...", TextWrapper.truncate("hello", 3, "..."));
        }

        @Test
        void emptyEllipsis() {
            assertEquals("abcd", TextWrapper.truncate("abcdef", 4, ""));
        }

        @Test
        void singleCharEllipsis() {
            assertEquals("abc\u2026", TextWrapper.truncate("abcdef", 4, "\u2026"));
        }

        @ParameterizedTest
        @CsvSource({
                "hello, ''",
                "'', ''"
        })
        void maxLengthZero(String s, String expected) {
            assertEquals(expected, TextWrapper.truncate(s, 0, ""));
        }

        @Test
        void nullStringThrows() {
            assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate(null, 5, "..."));
        }

        @Test
        void nullEllipsisThrows() {
            assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("abc", 5, null));
        }

        @Test
        void negativeMaxLengthThrows() {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> TextWrapper.truncate("abc", -1, ""));
            assertEquals("maxLength must be >= 0: -1", e.getMessage());
        }

        @Test
        void ellipsisLongerThanMaxLengthThrows() {
            assertThrows(IllegalArgumentException.class,
                    () -> TextWrapper.truncate("hello world", 2, "..."));
        }

        @Test
        void ellipsisLongerThanMaxLengthThrowsEvenIfStringFits() {
            assertThrows(IllegalArgumentException.class,
                    () -> TextWrapper.truncate("hi", 2, "..."));
        }
    }
}
