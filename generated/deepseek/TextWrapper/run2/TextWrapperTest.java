package edu.neu.testgen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TextWrapperTest {

    // ---------- wrap: normal behavior ----------

    @Test
    void wrapSimpleSentence() {
        List<String> result = TextWrapper.wrap("the quick brown fox", 10);
        assertEquals(List.of("the quick", "brown fox"), result);
    }

    @Test
    void wrapExactFit() {
        List<String> result = TextWrapper.wrap("hello world", 11);
        assertEquals(List.of("hello world"), result);
    }

    @Test
    void wrapSingleWordFits() {
        List<String> result = TextWrapper.wrap("hello", 5);
        assertEquals(List.of("hello"), result);
    }

    @Test
    void wrapWordsJoinedBySingleSpace() {
        List<String> result = TextWrapper.wrap("a    b\t\tc", 10);
        assertEquals(List.of("a b c"), result);
    }

    @Test
    void wrapTrimsLeadingAndTrailingWhitespace() {
        List<String> result = TextWrapper.wrap("   hello world   ", 20);
        assertEquals(List.of("hello world"), result);
    }

    @Test
    void wrapLongWordBrokenIntoPieces() {
        List<String> result = TextWrapper.wrap("abcdefghij", 3);
        assertEquals(List.of("abc", "def", "ghi", "j"), result);
    }

    @Test
    void wrapLongWordLastPieceJoinedWithFollowingWord() {
        List<String> result = TextWrapper.wrap("abcdefghij x", 4);
        // "abcd", "efgh", "ij x"
        assertEquals(List.of("abcd", "efgh", "ij x"), result);
    }

    @Test
    void wrapLongWordWhenLineHasContent() {
        List<String> result = TextWrapper.wrap("hi abcdefgh", 3);
        // "hi", then "abc","def","gh"
        assertEquals(List.of("hi", "abc", "def", "gh"), result);
    }

    @Test
    void wrapMultipleParagraphs() {
        List<String> result = TextWrapper.wrap("hello world\nfoo bar baz", 7);
        assertEquals(List.of("hello", "world", "foo bar", "baz"), result);
    }

    @Test
    void wrapEmptyLineProducesEmptyLine() {
        List<String> result = TextWrapper.wrap("a\n\nb", 10);
        assertEquals(List.of("a", "", "b"), result);
    }

    @Test
    void wrapWhitespaceOnlyLineProducesEmptyLine() {
        List<String> result = TextWrapper.wrap("a\n   \t  \nb", 10);
        assertEquals(List.of("a", "", "b"), result);
    }

    @Test
    void wrapEmptyStringGivesSingleEmptyLine() {
        List<String> result = TextWrapper.wrap("", 5);
        assertEquals(List.of(""), result);
    }

    @Test
    void wrapTrailingNewlineProducesExtraEmptyLine() {
        List<String> result = TextWrapper.wrap("a\n", 5);
        assertEquals(List.of("a", ""), result);
    }

    @Test
    void wrapWidthOneBreaksEveryCharacter() {
        List<String> result = TextWrapper.wrap("ab cd", 1);
        assertEquals(List.of("a", "b", "c", "d"), result);
    }

    // ---------- wrap: error handling ----------

    @Test
    void wrapNullTextThrows() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap(null, 10));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -5})
    void wrapNonPositiveWidthThrows(int width) {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap("hello", width));
    }

    // ---------- justify: normal behavior ----------

    @Test
    void justifySpreadsSpacesEvenly() {
        // width 10, "a b c" -> letters 3, gaps 2, totalSpaces 7 -> base 3 extra 1
        // gaps: 4, 3 -> "a    b   c"
        List<String> result = TextWrapper.justify("a b c\nlastline", 10);
        assertEquals("a    b   c", result.get(0));
        assertEquals("lastline", result.get(1));
    }

    @Test
    void justifyExtraSpacesGoToLeftGaps() {
        // width 9, "aa bb cc" -> letters 6, gaps 2, totalSpaces 3 -> base 1 extra 1
        // gaps: 2, 1 -> "aa  bb cc"
        List<String> result = TextWrapper.justify("aa bb cc\ndd", 9);
        assertEquals("aa  bb cc", result.get(0));
        assertEquals("dd", result.get(1));
    }

    @Test
    void justifyLastLineOfParagraphLeftAsIs() {
        List<String> result = TextWrapper.justify("the quick brown fox", 10);
        // "the quick" justified to 10, "brown fox" is last -> left as is
        assertEquals(2, result.size());
        assertEquals(10, result.get(0).length());
        assertEquals("the quick", result.get(0));
        assertEquals("brown fox", result.get(1));
    }

    @Test
    void justifySingleWordLineLeftAsIs() {
        List<String> result = TextWrapper.justify("supercalifragilistic word\nend", 25);
        // "supercalifragilistic" is length 20, single word on its line -> unchanged
        assertEquals("supercalifragilistic", result.get(0));
        assertEquals("word", result.get(1));
        assertEquals("end", result.get(2));
    }

    @Test
    void justifyMultipleParagraphsIndependent() {
        // paragraph 1: "one two", last line "one two" unchanged
        // paragraph 2: "aaa bbb\nccc"
        List<String> result = TextWrapper.justify("one two\naaa bbb\nccc", 7);
        assertEquals("one two", result.get(0));
        // "aaa bbb" -> letters 6, gaps 1, totalSpaces 1 -> "aaa  bbb"
        assertEquals("aaa  bbb", result.get(1));
        assertEquals("ccc", result.get(2));
    }

    @Test
    void justifyLinesAreExactWidthExceptLastOfParagraph() {
        List<String> result = TextWrapper.justify("the quick brown fox jumps over the lazy dog", 12);
        for (int i = 0; i < result.size() - 1; i++) {
            assertEquals(12, result.get(i).length(), "line " + i + " = '" + result.get(i) + "'");
        }
    }

    @Test
    void justifyEmptyString() {
        List<String> result = TextWrapper.justify("", 5);
        assertEquals(List.of(""), result);
    }

    @Test
    void justifyEmptyLineInMiddleStaysEmpty() {
        List<String> result = TextWrapper.justify("a\n\nb", 10);
        assertEquals(List.of("a", "", "b"), result);
    }

    // ---------- justify: error handling ----------

    @Test
    void justifyNullTextThrows() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify(null, 10));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void justifyNonPositiveWidthThrows(int width) {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify("hello", width));
    }

    // ---------- truncate: normal behavior ----------

    @Test
    void truncateStringThatFitsReturnedUnchanged() {
        assertEquals("hello", TextWrapper.truncate("hello", 10, "..."));
    }

    @Test
    void truncateStringExactlyMaxLengthReturnedUnchanged() {
        assertEquals("hello", TextWrapper.truncate("hello", 5, "..."));
    }

    @Test
    void truncateLongerStringWithEllipsis() {
        assertEquals("hel...", TextWrapper.truncate("hello world", 6, "..."));
    }

    @Test
    void truncateWithEmptyEllipsis() {
        assertEquals("hel", TextWrapper.truncate("hello world", 3, ""));
    }

    @Test
    void truncateMaxLengthZeroWithEmptyEllipsis() {
        assertEquals("", TextWrapper.truncate("hello", 0, ""));
    }

    @Test
    void truncateEllipsisSameLengthAsMax() {
        assertEquals("...", TextWrapper.truncate("hello", 3, "..."));
    }

    @Test
    void truncateMulticharEllipsis() {
        assertEquals("ab\u2026\u2026", TextWrapper.truncate("abcdefg", 4, "\u2026\u2026"));
    }

    // ---------- truncate: error handling ----------

    @Test
    void truncateNullStringThrows() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate(null, 5, "..."));
    }

    @Test
    void truncateNullEllipsisThrows() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("hello", 5, null));
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, -10})
    void truncateNegativeMaxLengthThrows(int maxLength) {
        assertThrows(IllegalArgumentException.class,
                () -> TextWrapper.truncate("hello", maxLength, "..."));
    }

    @Test
    void truncateEllipsisLongerThanMaxLengthThrows() {
        assertThrows(IllegalArgumentException.class,
                () -> TextWrapper.truncate("hello", 2, "..."));
    }

    // ---------- combined / parameterized sanity checks ----------

    @ParameterizedTest
    @CsvSource({
            "'a b c d', 7",
            "'hello world', 5",
            "'one two three four five', 9",
            "'supercalifragilistic', 6"
    })
    void wrapNeverExceedsWidth(String text, int width) {
        List<String> lines = TextWrapper.wrap(text, width);
        for (String line : lines) {
            assertTrue(line.length() <= width,
                    "line '" + line + "' exceeds width " + width);
        }
    }

    @Test
    void wrapNoLeadingOrTrailingSpaces() {
        List<String> lines = TextWrapper.wrap("   a  b   c   \n  d e  ", 10);
        for (String line : lines) {
            assertEquals(line, line.strip(), "line has surrounding whitespace: '" + line + "'");
        }
    }
}
