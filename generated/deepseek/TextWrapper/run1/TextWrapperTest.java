package edu.neu.testgen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TextWrapperTest {

    // ---------- wrap: normal behavior ----------

    @Test
    void wrapSimpleText() {
        assertEquals(List.of("hello world"), TextWrapper.wrap("hello world", 20));
    }

    @Test
    void wrapBreaksAtWidth() {
        assertEquals(List.of("hello", "world"), TextWrapper.wrap("hello world", 5));
    }

    @Test
    void wrapGreedyFitsAsManyWordsAsPossible() {
        assertEquals(List.of("a b c", "d"), TextWrapper.wrap("a b c d", 5));
    }

    @Test
    void wrapCollapsesRunsOfSpacesAndTabs() {
        assertEquals(List.of("a b c"), TextWrapper.wrap("a   \t  b \t c", 20));
    }

    @Test
    void wrapStripsLeadingAndTrailingWhitespace() {
        assertEquals(List.of("hello"), TextWrapper.wrap("   hello   ", 20));
    }

    @Test
    void wrapWordLongerThanWidthIsBroken() {
        assertEquals(List.of("abc", "def", "gh"), TextWrapper.wrap("abcdefgh", 3));
    }

    @Test
    void wrapLongWordPiecesThenMoreWords() {
        assertEquals(List.of("abc", "de f"), TextWrapper.wrap("abcde f", 3));
    }

    @Test
    void wrapLongWordFollowedByWordOnSameLine() {
        assertEquals(List.of("abc", "def g"), TextWrapper.wrap("abcdef g", 3));
    }

    @Test
    void wrapWordExactlyWidth() {
        assertEquals(List.of("abc", "de"), TextWrapper.wrap("abc de", 3));
    }

    @Test
    void wrapMultipleParagraphs() {
        assertEquals(List.of("a b", "c d"), TextWrapper.wrap("a b\nc d", 5));
    }

    @Test
    void wrapEmptyLineBetweenParagraphs() {
        assertEquals(List.of("a", "", "b"), TextWrapper.wrap("a\n\nb", 5));
    }

    @Test
    void wrapWhitespaceOnlyLineProducesEmptyLine() {
        assertEquals(List.of("a", "", "b"), TextWrapper.wrap("a\n   \t\nb", 5));
    }

    @Test
    void wrapTrailingNewlineProducesEmptyLine() {
        assertEquals(List.of("a", ""), TextWrapper.wrap("a\n", 5));
    }

    @Test
    void wrapEmptyStringGivesOneEmptyLine() {
        assertEquals(List.of(""), TextWrapper.wrap("", 10));
    }

    @Test
    void wrapWidthOneSplitsEveryCharacter() {
        assertEquals(List.of("a", "b", "c"), TextWrapper.wrap("abc", 1));
    }

    @Test
    void wrapSingleWordFitsWidth() {
        assertEquals(List.of("hello"), TextWrapper.wrap("hello", 5));
    }

    // ---------- wrap: error handling ----------

    @Test
    void wrapNullTextThrows() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap(null, 10));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -100})
    void wrapInvalidWidthThrows(int width) {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap("hello", width));
    }

    // ---------- justify: normal behavior ----------

    @Test
    void justifySingleLineIsUnchanged() {
        assertEquals(List.of("a b"), TextWrapper.justify("a b", 10));
    }

    @Test
    void justifyPadsInnerLinesToWidth() {
        // "a b c d" width 5 -> ["a b c", "d"]; first line padded to 5.
        assertEquals(List.of("a b c", "d"), TextWrapper.justify("a b c d", 5));
    }

    @Test
    void justifySpreadsExtraSpacesToLeftGaps() {
        // width 8, line "a b c" letters=3, gaps=2, totalSpaces=5 -> base=2, extra=1
        // first gap gets 3, second gets 2 -> "a   b  c" length 8
        List<String> result = TextWrapper.justify("a b c d", 8);
        assertEquals("a   b  c", result.get(0));
        assertEquals("d", result.get(1));
    }

    @Test
    void justifyEvenlyDivisibleSpaces() {
        // width 7, line "a b c" letters=3, gaps=2, totalSpaces=4 -> base=2, extra=0
        List<String> result = TextWrapper.justify("a b c d", 7);
        assertEquals("a  b  c", result.get(0));
        assertEquals("d", result.get(1));
    }

    @Test
    void justifySingleWordLineLeftAsIs() {
        // "abcdef" width 3 -> ["abc", "def"]; first line single word, unchanged
        List<String> result = TextWrapper.justify("abcdef", 3);
        assertEquals(List.of("abc", "def"), result);
    }

    @Test
    void justifyLastLineOfEachParagraphLeftAsIs() {
        List<String> result = TextWrapper.justify("a b c d e", 5);
        // "a b c" -> full, "d e" -> last of paragraph
        assertEquals("a b c", result.get(0));
        assertEquals("d e", result.get(1));
    }

    @Test
    void justifyMultipleParagraphsIndependently() {
        // Paragraph 1: "a b c d" width 5 -> ["a b c" (full), "d" (last)]
        // Paragraph 2: "e f g h" width 5 -> ["e f g" (full), "h" (last)]
        List<String> result = TextWrapper.justify("a b c d\ne f g h", 5);
        assertEquals("a b c", result.get(0));
        assertEquals("d", result.get(1));
        assertEquals("e f g", result.get(2));
        assertEquals("h", result.get(3));
    }

    @Test
    void justifyEveryNonLastLineHasExactWidth() {
        List<String> result = TextWrapper.justify("the quick brown fox jumps over the lazy dog", 12);
        for (int i = 0; i < result.size() - 1; i++) {
            String line = result.get(i);
            // Lines with >= 2 words must be padded to exactly width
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

    @ParameterizedTest
    @ValueSource(ints = {0, -5})
    void justifyInvalidWidthThrows(int width) {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify("hello world", width));
    }

    // ---------- truncate: normal behavior ----------

    @Test
    void truncateStringThatFitsIsUnchanged() {
        assertEquals("hello", TextWrapper.truncate("hello", 10, "..."));
    }

    @Test
    void truncateStringExactlyMaxLengthIsUnchanged() {
        assertEquals("hello", TextWrapper.truncate("hello", 5, "..."));
    }

    @Test
    void truncateLongStringAppendsEllipsis() {
        assertEquals("hel...", TextWrapper.truncate("hello world", 6, "..."));
    }

    @Test
    void truncateWithEmptyEllipsis() {
        assertEquals("hel", TextWrapper.truncate("hello", 3, ""));
    }

    @Test
    void truncateWithSingleCharEllipsis() {
        assertEquals("hell~", TextWrapper.truncate("hello world", 5, "~"));
    }

    @Test
    void truncateWithEllipsisExactlyMaxLength() {
        assertEquals("...", TextWrapper.truncate("hello", 3, "..."));
    }

    @Test
    void truncateEmptyString() {
        assertEquals("", TextWrapper.truncate("", 5, "..."));
    }

    @Test
    void truncateMaxLengthZero() {
        assertEquals("", TextWrapper.truncate("hello", 0, ""));
    }

    @Test
    void truncateEmptyStringMaxLengthZero() {
        assertEquals("", TextWrapper.truncate("", 0, ""));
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

    @Test
    void truncateEllipsisLongerThanMaxLengthThrowsEvenWhenStringFits() {
        assertThrows(IllegalArgumentException.class,
                () -> TextWrapper.truncate("hi", 2, "..."));
    }

    // ---------- combined / parameterized edge cases ----------

    @ParameterizedTest
    @CsvSource({
            "a b c,5,a b c",
            "a b c d,5,a b c",
            "one,3,one"
    })
    void wrapFirstLineParameterized(String text, int width, String expectedFirst) {
        assertEquals(expectedFirst, TextWrapper.wrap(text, width).get(0));
    }
}
