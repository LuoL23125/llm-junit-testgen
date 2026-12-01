package edu.neu.testgen;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

class TextWrapperTest {

    @Nested
    class WrapTests {

        @Test
        void wrapsGreedily() {
            assertEquals(List.of("the quick", "brown fox"), TextWrapper.wrap("the quick brown fox", 10));
        }

        @Test
        void textThatFitsStaysOnOneLine() {
            assertEquals(List.of("hello world"), TextWrapper.wrap("hello world", 80));
        }

        @Test
        void exactFitStaysOnLine() {
            assertEquals(List.of("abc def"), TextWrapper.wrap("abc def", 7));
        }

        @Test
        void oneCharacterOverWidthBreaks() {
            assertEquals(List.of("abc", "def"), TextWrapper.wrap("abc def", 6));
        }

        @Test
        void emptyStringGivesOneEmptyLine() {
            assertEquals(List.of(""), TextWrapper.wrap("", 10));
        }

        @Test
        void whitespaceOnlyStringGivesOneEmptyLine() {
            assertEquals(List.of(""), TextWrapper.wrap("   \t  ", 10));
        }

        @Test
        void runsOfSpacesAndTabsCollapseToSingleSpace() {
            assertEquals(List.of("a b c"), TextWrapper.wrap("  a \t\t b   c  ", 80));
        }

        @Test
        void outputLinesHaveNoLeadingOrTrailingSpaces() {
            List<String> lines = TextWrapper.wrap("   one two   three four five   ", 9);
            for (String line : lines) {
                assertFalse(line.startsWith(" "), "leading space in: '" + line + "'");
                assertFalse(line.endsWith(" "), "trailing space in: '" + line + "'");
                assertTrue(line.length() <= 9);
            }
        }

        @Test
        void longWordIsBrokenIntoPiecesOfWidth() {
            assertEquals(List.of("abcd", "efgh", "ij"), TextWrapper.wrap("abcdefghij", 4));
        }

        @Test
        void longWordExactMultipleOfWidth() {
            assertEquals(List.of("abcd", "efgh"), TextWrapper.wrap("abcdefgh", 4));
        }

        @Test
        void longWordAfterOtherWordsStartsNewLine() {
            assertEquals(List.of("hi", "abcd", "efgh", "xy"), TextWrapper.wrap("hi abcdefgh xy", 4));
        }

        @Test
        void lastPieceOfLongWordMayBeFollowedByMoreWords() {
            assertEquals(List.of("abcde", "fg hi"), TextWrapper.wrap("abcdefg hi", 5));
        }

        @Test
        void noHyphenIsAdded() {
            for (String line : TextWrapper.wrap("abcdefghijkl", 5)) {
                assertFalse(line.contains("-"));
            }
        }

        @Test
        void widthOne() {
            assertEquals(List.of("a", "b", "c"), TextWrapper.wrap("ab c", 1));
        }

        @Test
        void eachInputLineIsWrappedSeparately() {
            assertEquals(List.of("one", "two"), TextWrapper.wrap("one\ntwo", 10));
        }

        @Test
        void emptyInputLineProducesEmptyOutputLine() {
            assertEquals(List.of("a", "", "b"), TextWrapper.wrap("a\n\nb", 10));
        }

        @Test
        void whitespaceOnlyInputLineProducesEmptyOutputLine() {
            assertEquals(List.of("a", "", "b"), TextWrapper.wrap("a\n \t \nb", 10));
        }

        @Test
        void trailingNewlineProducesTrailingEmptyLine() {
            assertEquals(List.of("a", ""), TextWrapper.wrap("a\n", 10));
        }

        @Test
        void onlyNewlineProducesTwoEmptyLines() {
            assertEquals(List.of("", ""), TextWrapper.wrap("\n", 5));
        }

        @Test
        void multipleParagraphsEachWrapped() {
            assertEquals(List.of("the quick", "brown fox", "jumps"),
                    TextWrapper.wrap("the quick brown fox\njumps", 10));
        }

        @Test
        void nullTextThrows() {
            assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap(null, 5));
        }

        @ParameterizedTest
        @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
        void nonPositiveWidthThrows(int width) {
            assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap("abc", width));
        }

        @Test
        void invalidWidthThrowsEvenForEmptyText() {
            assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap("", 0));
        }
    }

    @Nested
    class JustifyTests {

        @Test
        void padsNonLastLinesToWidth() {
            assertEquals(List.of("the  quick", "brown fox"), TextWrapper.justify("the quick brown fox", 10));
        }

        @Test
        void extraSpacesGoToLeftGaps() {
            assertEquals(List.of("aa  bb cc", "dddd"), TextWrapper.justify("aa bb cc dddd", 9));
        }

        @Test
        void extraSpacesGoToLeftGapsWithThreeGaps() {
            assertEquals(List.of("a  b c d", "e"), TextWrapper.justify("a b c d e", 8));
        }

        @Test
        void evenDistribution() {
            assertEquals(List.of("aa  bb  cc", "dd"), TextWrapper.justify("aa bb cc dd", 10));
        }

        @Test
        void lastLineOfParagraphIsNotPadded() {
            List<String> result = TextWrapper.justify("aa bb cc dddd ee", 9);
            assertEquals(List.of("aa  bb cc", "dddd ee"), result);
        }

        @Test
        void singleWordLineIsNotPadded() {
            assertEquals(List.of("abc", "defgh"), TextWrapper.justify("abc defgh", 5));
        }

        @Test
        void singleLineParagraphsAreNotPadded() {
            assertEquals(List.of("a b", "c d"), TextWrapper.justify("a b\nc d", 10));
        }

        @Test
        void lastLineOfEachParagraphIsLeftAlone() {
            assertEquals(List.of("aa  bb cc", "dddd", "x y"), TextWrapper.justify("aa bb cc dddd\nx y", 9));
        }

        @Test
        void lineAlreadyAtWidthIsUnchanged() {
            assertEquals(List.of("ab cd", "ef"), TextWrapper.justify("ab cd ef", 5));
        }

        @Test
        void brokenLongWordPiecesAreNotPadded() {
            assertEquals(List.of("abcde", "fg hi"), TextWrapper.justify("abcdefg hi", 5));
        }

        @Test
        void emptyLinesPreserved() {
            assertEquals(List.of("a", "", "b"), TextWrapper.justify("a\n\nb", 10));
        }

        @Test
        void emptyStringGivesOneEmptyLine() {
            assertEquals(List.of(""), TextWrapper.justify("", 5));
        }

        @Test
        void paddedMultiWordLinesHaveExactWidth() {
            String text = "Lorem ipsum dolor sit amet consectetur adipiscing elit sed do eiusmod";
            int width = 16;
            List<String> result = TextWrapper.justify(text, width);
            for (int i = 0; i < result.size() - 1; i++) {
                String line = result.get(i);
                if (line.contains(" ")) {
                    assertEquals(width, line.length(), "line: '" + line + "'");
                }
            }
        }

        @Test
        void justifyHasSameWordsAsWrap() {
            String text = "one two three four five six seven eight nine ten";
            List<String> wrapped = TextWrapper.wrap(text, 12);
            List<String> justified = TextWrapper.justify(text, 12);
            assertEquals(wrapped.size(), justified.size());
            for (int i = 0; i < wrapped.size(); i++) {
                assertEquals(wrapped.get(i), justified.get(i).replaceAll(" +", " "));
            }
        }

        @Test
        void nullTextThrows() {
            assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify(null, 5));
        }

        @ParameterizedTest
        @ValueSource(ints = {0, -5})
        void nonPositiveWidthThrows(int width) {
            assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify("abc", width));
        }
    }

    @Nested
    class TruncateTests {

        @Test
        void truncatesWithEllipsis() {
            String result = TextWrapper.truncate("hello world", 8, "...");
            assertEquals("hello...", result);
            assertEquals(8, result.length());
        }

        @ParameterizedTest
        @CsvSource({
                "hello, 5",
                "hello, 6",
                "hi, 10"
        })
        void stringsThatFitAreUnchanged(String s, int maxLength) {
            assertEquals(s, TextWrapper.truncate(s, maxLength, "..."));
        }

        @Test
        void emptyEllipsisJustCuts() {
            assertEquals("hel", TextWrapper.truncate("hello", 3, ""));
        }

        @Test
        void singleCharEllipsis() {
            assertEquals("abcd\u2026", TextWrapper.truncate("abcdef", 5, "\u2026"));
        }

        @Test
        void ellipsisEqualToMaxLength() {
            assertEquals("...", TextWrapper.truncate("abcdef", 3, "..."));
        }

        @Test
        void maxLengthZeroWithEmptyEllipsis() {
            assertEquals("", TextWrapper.truncate("abc", 0, ""));
        }

        @Test
        void emptyStringMaxLengthZero() {
            assertEquals("", TextWrapper.truncate("", 0, ""));
        }

        @Test
        void nullStringThrows() {
            assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate(null, 5, "..."));
        }

        @Test
        void nullEllipsisThrows() {
            assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("hello", 5, null));
        }

        @Test
        void negativeMaxLengthThrows() {
            assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("hello", -1, ""));
        }

        @Test
        void ellipsisLongerThanMaxLengthThrows() {
            assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("abcdef", 2, "..."));
        }

        @Test
        void ellipsisLongerThanMaxLengthThrowsEvenIfStringFits() {
            assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("a", 2, "..."));
        }
    }
}
