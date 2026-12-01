package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TextWrapperTest {

    // ---------- wrap: normal behavior ----------

    @Test
    void wrapBasicGreedy() {
        assertEquals(List.of("the quick", "brown fox"), TextWrapper.wrap("the quick brown fox", 10));
    }

    @Test
    void wrapSingleLineThatFits() {
        assertEquals(List.of("hello world"), TextWrapper.wrap("hello world", 20));
    }

    @Test
    void wrapLineExactlyWidthStaysTogether() {
        assertEquals(List.of("aaa bbb"), TextWrapper.wrap("aaa bbb", 7));
    }

    @Test
    void wrapLineOneOverWidthSplits() {
        assertEquals(List.of("aaa", "bbb"), TextWrapper.wrap("aaa bbb", 6));
    }

    @Test
    void wrapCollapsesSpacesAndTabs() {
        assertEquals(List.of("a b"), TextWrapper.wrap("a  \t b", 10));
    }

    @Test
    void wrapTrimsLeadingAndTrailingWhitespace() {
        assertEquals(List.of("hi there"), TextWrapper.wrap("  hi there  ", 20));
    }

    @Test
    void wrapOutputLinesNeverExceedWidth() {
        String text = "The quick brown fox jumps over the lazy dog and keeps running far away";
        for (int width = 1; width <= 30; width++) {
            for (String line : TextWrapper.wrap(text, width)) {
                assertEquals(true, line.length() <= width, "line too long for width " + width + ": " + line);
                assertEquals(line.trim(), line);
            }
        }
    }

    // ---------- wrap: paragraphs and empty input ----------

    @Test
    void wrapEmptyStringGivesOneEmptyLine() {
        assertEquals(List.of(""), TextWrapper.wrap("", 5));
    }

    @Test
    void wrapWhitespaceOnlyGivesOneEmptyLine() {
        assertEquals(List.of(""), TextWrapper.wrap("   \t ", 5));
    }

    @Test
    void wrapPreservesBlankLinesBetweenParagraphs() {
        assertEquals(List.of("a", "", "b"), TextWrapper.wrap("a\n\nb", 5));
    }

    @Test
    void wrapTrailingNewlineProducesTrailingEmptyLine() {
        assertEquals(List.of("a", ""), TextWrapper.wrap("a\n", 5));
    }

    @Test
    void wrapOnlyNewlineGivesTwoEmptyLines() {
        assertEquals(List.of("", ""), TextWrapper.wrap("\n", 5));
    }

    @Test
    void wrapEachParagraphWrappedIndependently() {
        assertEquals(List.of("aa bb", "cc", "dd ee"), TextWrapper.wrap("aa bb cc\ndd ee", 5));
    }

    // ---------- wrap: long words ----------

    @Test
    void wrapBreaksLongWordIntoWidthSizedPieces() {
        assertEquals(List.of("abcd", "efgh", "ij"), TextWrapper.wrap("abcdefghij", 4));
    }

    @Test
    void wrapLongWordExactMultipleOfWidth() {
        assertEquals(List.of("abc", "def"), TextWrapper.wrap("abcdef", 3));
    }

    @Test
    void wrapLongWordFlushesCurrentLineFirst() {
        assertEquals(List.of("ab", "abcd", "efg"), TextWrapper.wrap("ab abcdefg", 4));
    }

    @Test
    void wrapLastPieceOfLongWordCanBeFollowedByMoreWords() {
        assertEquals(List.of("abcdef", "gh ij"), TextWrapper.wrap("abcdefgh ij", 6));
    }

    @Test
    void wrapLastPieceFollowedByWordThatDoesNotFit() {
        assertEquals(List.of("abc", "def", "gh", "ij"), TextWrapper.wrap("abcdefgh ij", 3));
    }

    @Test
    void wrapWidthOneSplitsEveryCharacter() {
        assertEquals(List.of("a", "b", "c"), TextWrapper.wrap("ab c", 1));
    }

    // ---------- wrap: errors ----------

    @Test
    void wrapNullTextThrows() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap(null, 5));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -100})
    void wrapInvalidWidthThrows(int width) {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap("abc", width));
    }

    // ---------- justify ----------

    @Test
    void justifyPadsNonLastLine() {
        assertEquals(List.of("the  quick", "brown fox"), TextWrapper.justify("the quick brown fox", 10));
    }

    @Test
    void justifyDistributesExtraSpacesLeftFirst() {
        assertEquals(List.of("a   b  c", "ddd"), TextWrapper.justify("a b c ddd", 8));
    }

    @Test
    void justifyEvenSpread() {
        assertEquals(List.of("a  b  c", "dd"), TextWrapper.justify("a b c dd", 7));
    }

    @Test
    void justifyMultiLineParagraph() {
        assertEquals(List.of("aa  bb cc", "dd ee"), TextWrapper.justify("aa bb cc dd ee", 9));
    }

    @Test
    void justifyNonLastLinesHaveExactWidth() {
        List<String> lines = TextWrapper.justify("one two three four five six seven eight nine ten", 12);
        for (int i = 0; i < lines.size() - 1; i++) {
            String line = lines.get(i);
            if (line.contains(" ")) {
                assertEquals(12, line.length(), "line: " + line);
            }
        }
    }

    @Test
    void justifyLeavesSingleWordLinesAlone() {
        assertEquals(List.of("aaaa", "bbbbb", "b"), TextWrapper.justify("aaaa bbbbbb", 5));
    }

    @Test
    void justifyDoesNotPadLastLineOfEachParagraph() {
        assertEquals(List.of("aa bb", "cc dd"), TextWrapper.justify("aa bb\ncc dd", 10));
    }

    @Test
    void justifyKeepsBlankParagraphLines() {
        assertEquals(List.of("a", "", "b"), TextWrapper.justify("a\n\nb", 5));
    }

    @Test
    void justifyEmptyStringGivesOneEmptyLine() {
        assertEquals(List.of(""), TextWrapper.justify("", 5));
    }

    @Test
    void justifyLineAlreadyFullWidthUnchanged() {
        assertEquals(List.of("aaa bbb", "c"), TextWrapper.justify("aaa bbb c", 7));
    }

    @Test
    void justifyNullTextThrows() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify(null, 5));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -5})
    void justifyInvalidWidthThrows(int width) {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify("abc", width));
    }

    // ---------- truncate ----------

    @Test
    void truncateLongStringAppendsEllipsis() {
        assertEquals("hello...", TextWrapper.truncate("hello world", 8, "..."));
    }

    @Test
    void truncateShortStringReturnedUnchanged() {
        assertEquals("hi", TextWrapper.truncate("hi", 5, "..."));
    }

    @Test
    void truncateStringExactlyMaxLengthUnchanged() {
        assertEquals("hello", TextWrapper.truncate("hello", 5, "..."));
    }

    @Test
    void truncateWithEmptyEllipsisJustCuts() {
        assertEquals("hel", TextWrapper.truncate("hello", 3, ""));
    }

    @Test
    void truncateEllipsisEqualToMaxLengthGivesOnlyEllipsis() {
        assertEquals("...", TextWrapper.truncate("hello", 3, "..."));
    }

    @Test
    void truncateZeroMaxLengthWithEmptyEllipsis() {
        assertEquals("", TextWrapper.truncate("abc", 0, ""));
        assertEquals("", TextWrapper.truncate("", 0, ""));
    }

    @Test
    void truncateResultHasExactlyMaxLength() {
        assertEquals(10, TextWrapper.truncate("a very long sentence indeed", 10, "~~").length());
    }

    @Test
    void truncateNullStringThrows() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate(null, 5, "."));
    }

    @Test
    void truncateNullEllipsisThrows() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("abc", 5, null));
    }

    @Test
    void truncateNegativeMaxLengthThrows() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("abc", -1, ""));
    }

    @Test
    void truncateEllipsisLongerThanMaxLengthThrows() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("hello", 2, "..."));
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("a", 2, "..."));
    }
}
