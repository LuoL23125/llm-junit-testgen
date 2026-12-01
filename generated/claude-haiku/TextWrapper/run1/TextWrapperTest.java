package edu.neu.testgen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TextWrapperTest {

    // ---------- wrap: normal behavior ----------

    @Test
    void wrapGreedyFillsLinesWithinWidth() {
        List<String> lines = TextWrapper.wrap("the quick brown fox jumps", 10);
        assertEquals(Arrays.asList("the quick", "brown fox", "jumps"), lines);
    }

    @Test
    void wrapFitsExactlyAtWidth() {
        List<String> lines = TextWrapper.wrap("abc def", 7);
        assertEquals(List.of("abc def"), lines);
    }

    @Test
    void wrapBreaksWhenOneCharTooLong() {
        List<String> lines = TextWrapper.wrap("abc def", 6);
        assertEquals(Arrays.asList("abc", "def"), lines);
    }

    @Test
    void wrapCollapsesMixedSpacesAndTabs() {
        List<String> lines = TextWrapper.wrap("a \t  b\t\tc", 20);
        assertEquals(List.of("a b c"), lines);
    }

    @Test
    void wrapTrimsLeadingAndTrailingWhitespace() {
        List<String> lines = TextWrapper.wrap("   hello world   ", 20);
        assertEquals(List.of("hello world"), lines);
    }

    @Test
    void wrapPreservesParagraphsOnNewlines() {
        List<String> lines = TextWrapper.wrap("one two\nthree", 20);
        assertEquals(Arrays.asList("one two", "three"), lines);
    }

    @Test
    void wrapEmptyInputLineProducesEmptyLine() {
        List<String> lines = TextWrapper.wrap("a\n\nb", 10);
        assertEquals(Arrays.asList("a", "", "b"), lines);
    }

    @Test
    void wrapWhitespaceOnlyLineProducesEmptyLine() {
        List<String> lines = TextWrapper.wrap("a\n   \t \nb", 10);
        assertEquals(Arrays.asList("a", "", "b"), lines);
    }

    @Test
    void wrapTrailingNewlineProducesTrailingEmptyLine() {
        List<String> lines = TextWrapper.wrap("a\n", 10);
        assertEquals(Arrays.asList("a", ""), lines);
    }

    @Test
    void wrapEmptyStringGivesOneEmptyLine() {
        assertEquals(List.of(""), TextWrapper.wrap("", 5));
    }

    @Test
    void wrapSingleWordShorterThanWidth() {
        assertEquals(List.of("hi"), TextWrapper.wrap("hi", 10));
    }

    // ---------- wrap: long word breaking ----------

    @Test
    void wrapBreaksLongWordIntoExactPieces() {
        List<String> lines = TextWrapper.wrap("abcdefghij", 4);
        assertEquals(Arrays.asList("abcd", "efgh", "ij"), lines);
    }

    @Test
    void wrapBreaksLongWordIntoExactMultiple() {
        List<String> lines = TextWrapper.wrap("abcdefgh", 4);
        assertEquals(Arrays.asList("abcd", "efgh"), lines);
    }

    @Test
    void wrapLongWordFlushesPendingLineFirst() {
        List<String> lines = TextWrapper.wrap("hi abcdefgh", 4);
        assertEquals(Arrays.asList("hi", "abcd", "efgh"), lines);
    }

    @Test
    void wrapWordsFollowLongWordRemainderOnSameLine() {
        List<String> lines = TextWrapper.wrap("abcdefghij kl", 4);
        assertEquals(Arrays.asList("abcd", "efgh", "ij kl"), lines);
    }

    @Test
    void wrapWidthOneSplitsEveryCharacter() {
        List<String> lines = TextWrapper.wrap("abc", 1);
        assertEquals(Arrays.asList("a", "b", "c"), lines);
    }

    @Test
    void wrapWidthOneWithWords() {
        List<String> lines = TextWrapper.wrap("a b", 1);
        assertEquals(Arrays.asList("a", "b"), lines);
    }

    // ---------- wrap: error handling ----------

    @Test
    void wrapNullTextThrows() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap(null, 10));
    }

    @Test
    void wrapZeroWidthThrows() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap("abc", 0));
    }

    @Test
    void wrapNegativeWidthThrows() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap("abc", -3));
    }

    // ---------- justify: normal behavior ----------

    @Test
    void justifyPadsNonLastLinesToWidth() {
        List<String> lines = TextWrapper.justify("aaa bbb ccc ddd", 8);
        assertEquals(Arrays.asList("aaa  bbb", "ccc ddd"), lines);
    }

    @Test
    void justifyDistributesExtraSpacesLeftFirst() {
        // "a b c" width 9: letters=3, gaps=2, total spaces=6 -> 3 and 3
        // "a b c d" width 8: letters=4, gaps=3, total spaces=4 -> base 1, extra 1 -> left gap gets 2
        List<String> lines = TextWrapper.justify("a b c d e", 8);
        assertEquals(Arrays.asList("a  b c d", "e"), lines);
    }

    @Test
    void justifyLeftGapsGetExtraSpace() {
        List<String> lines = TextWrapper.justify("ab cd ef", 9);
        // letters=6, gaps=2, total spaces=3 -> base 1, extra 1 -> first gap 2 spaces
        assertEquals(Arrays.asList("ab  cd ef"), lines);
    }

    @Test
    void justifyLastLineOfParagraphIsNotPadded() {
        List<String> lines = TextWrapper.justify("aaa bbb ccc", 8);
        assertEquals(Arrays.asList("aaa bbb", "ccc"), lines);
    }

    @Test
    void justifySingleWordLineIsNotPadded() {
        List<String> lines = TextWrapper.justify("abcdefghij", 4);
        assertEquals(Arrays.asList("abcd", "efgh", "ij"), lines);
    }

    @Test
    void justifySingleWordNonLastLineNotPadded() {
        // "hello" alone on a non-last line stays unpadded
        List<String> lines = TextWrapper.justify("hello world", 7);
        assertEquals(Arrays.asList("hello", "world"), lines);
    }

    @Test
    void justifyParagraphsAreIndependent() {
        List<String> lines = TextWrapper.justify("aaa bbb ccc\nxx yy", 8);
        // paragraph 1: "aaa bbb" is padded, "ccc" is last line
        // paragraph 2: "xx yy" is last line and not padded
        assertEquals(Arrays.asList("aaa bbb", "ccc", "xx yy"), lines);
    }

    @Test
    void justifyEmptyParagraphLineIsKept() {
        List<String> lines = TextWrapper.justify("a\n\nb", 5);
        assertEquals(Arrays.asList("a", "", "b"), lines);
    }

    @Test
    void justifyEmptyStringGivesOneEmptyLine() {
        assertEquals(List.of(""), TextWrapper.justify("", 5));
    }

    @Test
    void justifyAllLinesHaveWidthExceptLast() {
        List<String> lines = TextWrapper.justify("the quick brown fox jumps over the lazy dog", 12);
        for (int i = 0; i < lines.size() - 1; i++) {
            String line = lines.get(i);
            if (line.contains(" ")) {
                assertEquals(12, line.length(), "line " + i + " should be padded: '" + line + "'");
            }
        }
    }

    // ---------- justify: error handling ----------

    @Test
    void justifyNullTextThrows() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify(null, 10));
    }

    @Test
    void justifyZeroWidthThrows() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify("abc", 0));
    }

    // ---------- truncate: normal behavior ----------

    @Test
    void truncateShortStringUnchanged() {
        assertEquals("abc", TextWrapper.truncate("abc", 10, "..."));
    }

    @Test
    void truncateExactLengthUnchanged() {
        assertEquals("abcde", TextWrapper.truncate("abcde", 5, "..."));
    }

    @Test
    void truncateLongStringWithEllipsis() {
        assertEquals("ab...", TextWrapper.truncate("abcdefgh", 5, "..."));
    }

    @Test
    void truncateResultIsExactlyMaxLength() {
        String result = TextWrapper.truncate("abcdefghijklmnop", 7, "~");
        assertEquals(7, result.length());
        assertEquals("abcdef~", result);
    }

    @Test
    void truncateEmptyEllipsis() {
        assertEquals("abc", TextWrapper.truncate("abcdef", 3, ""));
    }

    @Test
    void truncateEllipsisEqualsMaxLength() {
        assertEquals("...", TextWrapper.truncate("abcdef", 3, "..."));
    }

    @Test
    void truncateZeroMaxLengthWithEmptyEllipsis() {
        assertEquals("", TextWrapper.truncate("abc", 0, ""));
    }

    @Test
    void truncateEmptyStringUnchanged() {
        assertEquals("", TextWrapper.truncate("", 0, "..."));
    }

    @ParameterizedTest
    @CsvSource({
            "hello, 10, ..., hello",
            "hello world, 8, ..., hello..",
            "abcdef, 6, ~, abcdef",
            "abcdefg, 6, ~, abcde~"
    })
    void truncateParameterized(String input, int max, String ellipsis, String expected) {
        assertEquals(expected, TextWrapper.truncate(input, max, ellipsis));
    }

    // ---------- truncate: error handling ----------

    @Test
    void truncateNullStringThrows() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate(null, 5, "..."));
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
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("abcdef", 2, "..."));
    }
}
