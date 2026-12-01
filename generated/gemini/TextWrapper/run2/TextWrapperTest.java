package edu.neu.testgen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TextWrapperTest {

    // --- wrap() tests ---

    @Test
    void testWrapThrowsWhenTextIsNull() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap(null, 10));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -100})
    void testWrapThrowsWhenWidthIsLessThanOne(int invalidWidth) {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap("hello", invalidWidth));
    }

    @Test
    void testWrapEmptyString() {
        List<String> result = TextWrapper.wrap("", 10);
        assertEquals(List.of(""), result);
    }

    @Test
    void testWrapWhitespaceOnlyInput() {
        List<String> result = TextWrapper.wrap("   \t  ", 10);
        assertEquals(List.of(""), result);
    }

    @Test
    void testWrapMultipleEmptyOrBlankParagraphs() {
        List<String> result = TextWrapper.wrap("\n\n   \n", 10);
        assertEquals(List.of("", "", "", ""), result);
    }

    @Test
    void testWrapGreedyWordPlacement() {
        // "quick brown fox" -> "quick" (5), "quick brown" (11), limit 10 -> wraps
        List<String> result = TextWrapper.wrap("the quick brown fox", 10);
        assertEquals(List.of("the quick", "brown fox"), result);
    }

    @Test
    void testWrapCollapsesMultipleSpacesAndTabs() {
        List<String> result = TextWrapper.wrap("word1   \t   word2\t\tword3", 20);
        assertEquals(List.of("word1 word2 word3"), result);
    }

    @Test
    void testWrapLongWordBrokenExactlyAtWidth() {
        List<String> result = TextWrapper.wrap("abcdefghijk", 4);
        assertEquals(List.of("abcd", "efgh", "ijk"), result);
    }

    @Test
    void testWrapLongWordBrokenFollowedByWordsOnSameLine() {
        // "abcdef" (len 6) with width 4 -> "abcd", remainder "ef" (len 2).
        // Then word "g" fits on line with "ef" -> "ef g" (length 4).
        List<String> result = TextWrapper.wrap("abcdef g", 4);
        assertEquals(List.of("abcd", "ef g"), result);
    }

    @Test
    void testWrapLongWordExactMultipleOfWidth() {
        List<String> result = TextWrapper.wrap("abcdefgh", 4);
        assertEquals(List.of("abcd", "efgh"), result);
    }

    @Test
    void testWrapPreservesParagraphBoundaries() {
        String input = "line one\n\nline three";
        List<String> result = TextWrapper.wrap(input, 15);
        assertEquals(List.of("line one", "", "line three"), result);
    }

    // --- justify() tests ---

    @Test
    void testJustifyThrowsWhenTextIsNull() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify(null, 10));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -5})
    void testJustifyThrowsWhenWidthIsLessThanOne(int invalidWidth) {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify("test", invalidWidth));
    }

    @Test
    void testJustifyPadsNonLastLinesOfParagraphEvenly() {
        // "a b c" wrapped at width 7 has 2 gaps.
        // lettersLength = 5 - 2 = 3. totalSpaces = 7 - 3 = 4.
        // base = 4 / 2 = 2, extra = 0 -> "a  b  c"
        // line 2 is the last line of the paragraph, so it is left as is.
        String input = "a b c d";
        List<String> result = TextWrapper.justify(input, 7);
        assertEquals(List.of("a  b  c", "d"), result);
    }

    @Test
    void testJustifyDistributesUnevenSpacesToTheLeftGaps() {
        // "a b c d" -> wrap at 10: "a b c" (len 5) + "d" on next line.
        // gaps = 2. lettersLength = 3. totalSpaces = 10 - 3 = 7.
        // base = 7 / 2 = 3, extra = 1.
        // Gap 0 gets 4 spaces, gap 1 gets 3 spaces -> "a    b   c"
        String input = "a b c d";
        List<String> result = TextWrapper.justify(input, 10);
        assertEquals(List.of("a    b   c", "d"), result);
    }

    @Test
    void testJustifySingleWordLinesNotPadded() {
        // First line contains only one word because next word exceeds width.
        String input = "hello world";
        List<String> result = TextWrapper.justify(input, 6);
        assertEquals(List.of("hello", "world"), result);
    }

    @Test
    void testJustifyLastLineOfParagraphNotPadded() {
        String input = "first line has words\nsecond paragraph line";
        List<String> result = TextWrapper.justify(input, 25);
        // Each paragraph only has 1 line, which is the last line of that paragraph.
        assertEquals(List.of("first line has words", "second paragraph line"), result);
    }

    @Test
    void testJustifyEmptyAndBlankLines() {
        List<String> result = TextWrapper.justify("   \n\nword", 10);
        assertEquals(List.of("", "", "word"), result);
    }

    // --- truncate() tests ---

    @Test
    void testTruncateThrowsOnNullArguments() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate(null, 5, "..."));
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("text", 5, null));
    }

    @Test
    void testTruncateThrowsWhenMaxLengthNegative() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("text", -1, "..."));
    }

    @Test
    void testTruncateThrowsWhenEllipsisLongerThanMaxLength() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("text", 2, "..."));
    }

    @Test
    void testTruncateStringFittingMaxLengthReturnedUnchanged() {
        assertEquals("short", TextWrapper.truncate("short", 10, "..."));
        assertEquals("exact", TextWrapper.truncate("exact", 5, "..."));
    }

    @Test
    void testTruncateStringLongerThanMaxLength() {
        // "hello world" (len 11) truncated to 8 with "..." -> "hello" + "..." = "hello..."
        assertEquals("hello...", TextWrapper.truncate("hello world", 8, "..."));
    }

    @Test
    void testTruncateEmptyStringAndZeroMaxLength() {
        assertEquals("", TextWrapper.truncate("", 0, ""));
        assertEquals("", TextWrapper.truncate("anything", 0, ""));
    }

    @Test
    void testTruncateWithEmptyEllipsis() {
        assertEquals("abc", TextWrapper.truncate("abcdef", 3, ""));
    }
}
