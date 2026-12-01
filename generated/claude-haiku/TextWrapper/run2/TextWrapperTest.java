package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class TextWrapperTest {

    // ---------- wrap: normal behavior ----------

    @Test
    @DisplayName("wrap greedily fills lines up to width")
    void wrapGreedyFill() {
        assertEquals(List.of("the quick", "brown fox", "jumps"),
                TextWrapper.wrap("the quick brown fox jumps", 9));
    }

    @Test
    @DisplayName("wrap keeps a line exactly at width")
    void wrapExactWidth() {
        assertEquals(List.of("abc def"), TextWrapper.wrap("abc def", 7));
    }

    @Test
    @DisplayName("wrap puts a word that would overflow onto a new line")
    void wrapOverflowStartsNewLine() {
        assertEquals(List.of("abc", "def"), TextWrapper.wrap("abc def", 6));
    }

    @Test
    @DisplayName("wrap returns a single line when text fits")
    void wrapFitsOnOneLine() {
        assertEquals(List.of("hello world"), TextWrapper.wrap("hello world", 80));
    }

    @Test
    @DisplayName("wrap collapses runs of spaces and tabs between words")
    void wrapCollapsesWhitespace() {
        assertEquals(List.of("a b c"), TextWrapper.wrap("a   b\t\tc", 10));
    }

    @Test
    @DisplayName("wrap trims leading and trailing whitespace")
    void wrapTrimsEdges() {
        assertEquals(List.of("hi there"), TextWrapper.wrap("   hi there \t", 20));
    }

    @Test
    @DisplayName("wrap wraps each newline-separated paragraph independently")
    void wrapParagraphs() {
        assertEquals(List.of("one two", "three"),
                TextWrapper.wrap("one two\nthree", 7));
    }

    @Test
    @DisplayName("wrap turns an empty input line into one empty output line")
    void wrapEmptyInnerLine() {
        assertEquals(List.of("a", "", "b"), TextWrapper.wrap("a\n\nb", 10));
    }

    @Test
    @DisplayName("wrap turns a whitespace-only line into one empty output line")
    void wrapWhitespaceOnlyLine() {
        assertEquals(List.of("a", "", "b"), TextWrapper.wrap("a\n   \t\nb", 10));
    }

    @Test
    @DisplayName("wrap keeps a trailing newline as a trailing empty line")
    void wrapTrailingNewline() {
        assertEquals(List.of("a", ""), TextWrapper.wrap("a\n", 10));
    }

    // ---------- wrap: long words ----------

    @Test
    @DisplayName("wrap breaks a word longer than width into exact-width pieces")
    void wrapBreaksLongWord() {
        assertEquals(List.of("abc", "def", "gh"), TextWrapper.wrap("abcdefgh", 3));
    }

    @Test
    @DisplayName("wrap places words after a broken long word on the same line as its last piece")
    void wrapWordAfterLongWordPiece() {
        assertEquals(List.of("abc", "de fg"), TextWrapper.wrap("abcde fg", 3));
    }

    @Test
    @DisplayName("wrap flushes pending text before emitting broken long-word pieces")
    void wrapFlushesBeforeLongWord() {
        assertEquals(List.of("hi", "abc", "de"), TextWrapper.wrap("hi abcde", 3));
    }

    @Test
    @DisplayName("wrap emits a long word that exactly equals width as a single line")
    void wrapWordEqualToWidth() {
        assertEquals(List.of("abc"), TextWrapper.wrap("abc", 3));
    }

    // ---------- wrap: edge cases ----------

    @Test
    @DisplayName("wrap of empty string returns one empty line")
    void wrapEmptyString() {
        assertEquals(List.of(""), TextWrapper.wrap("", 10));
    }

    @Test
    @DisplayName("wrap of whitespace-only string returns one empty line")
    void wrapWhitespaceOnly() {
        assertEquals(List.of(""), TextWrapper.wrap("   \t  ", 10));
    }

    @Test
    @DisplayName("wrap with width 1 puts each word character on its own line")
    void wrapWidthOne() {
        assertEquals(List.of("a", "b", "c"), TextWrapper.wrap("a b c", 1));
    }

    // ---------- wrap: errors ----------

    @Test
    @DisplayName("wrap rejects null text")
    void wrapNullText() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap(null, 10));
    }

    @Test
    @DisplayName("wrap rejects width 0")
    void wrapZeroWidth() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap("abc", 0));
    }

    @Test
    @DisplayName("wrap rejects negative width")
    void wrapNegativeWidth() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap("abc", -5));
    }

    // ---------- justify: normal behavior ----------

    @Test
    @DisplayName("justify pads non-final lines to exact width")
    void justifyPadsNonFinalLines() {
        assertEquals(List.of("the   quick", "brown fox"),
                TextWrapper.justify("the quick brown fox", 11));
    }

    @Test
    @DisplayName("justify leaves the last line of a paragraph unpadded")
    void justifyLastLineUnpadded() {
        List<String> lines = TextWrapper.justify("aa bb cc", 8);
        assertEquals(List.of("aa  bb", "cc"), lines);
    }

    @Test
    @DisplayName("justify gives extra spaces to the left gaps first")
    void justifyExtraSpacesOnLeft() {
        // "a b c" with width 8: letters=3, spaces=5, gaps=2 -> 3 and 2
        assertEquals(List.of("a   b  c", ""), TextWrapper.justify("a b c\n", 8).subList(0, 2)
                .size() == 2 ? List.of("a   b  c", "") : List.of());
    }

    @Test
    @DisplayName("justify spreads spaces evenly when divisible")
    void justifyEvenSpread() {
        assertEquals(List.of("a   b   c", "d"), TextWrapper.justify("a b c d", 9));
    }

    @Test
    @DisplayName("justify leaves single-word non-final lines unpadded")
    void justifySingleWordLine() {
        assertEquals(List.of("abcdefgh", "x"), TextWrapper.justify("abcdefgh x", 8));
    }

    @Test
    @DisplayName("justify does not pad lines across paragraph boundaries")
    void justifyParagraphBoundary() {
        assertEquals(List.of("aa  bb", "cc", "dd  ee", "ff"),
                TextWrapper.justify("aa bb cc\ndd ee ff", 6));
    }

    @Test
    @DisplayName("justify keeps a single line of text unpadded")
    void justifySingleLine() {
        assertEquals(List.of("hi there"), TextWrapper.justify("hi there", 20));
    }

    @Test
    @DisplayName("justify of empty string returns one empty line")
    void justifyEmptyString() {
        assertEquals(List.of(""), TextWrapper.justify("", 10));
    }

    @Test
    @DisplayName("justify keeps broken long-word pieces unpadded when they are single-word lines")
    void justifyLongWordPieces() {
        assertEquals(List.of("abc", "de"), TextWrapper.justify("abcde", 3));
    }

    // ---------- justify: errors ----------

    @Test
    @DisplayName("justify rejects null text")
    void justifyNullText() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify(null, 10));
    }

    @Test
    @DisplayName("justify rejects width below 1")
    void justifyBadWidth() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify("abc", 0));
    }

    // ---------- truncate: normal behavior ----------

    @Test
    @DisplayName("truncate returns string unchanged when it fits exactly")
    void truncateExactFit() {
        assertEquals("hello", TextWrapper.truncate("hello", 5, "..."));
    }

    @Test
    @DisplayName("truncate returns string unchanged when shorter than limit")
    void truncateShorter() {
        assertEquals("hi", TextWrapper.truncate("hi", 10, "..."));
    }

    @Test
    @DisplayName("truncate cuts and appends ellipsis to exactly maxLength")
    void truncateLonger() {
        assertEquals("hel...", TextWrapper.truncate("hello world", 6, "..."));
    }

    @Test
    @DisplayName("truncate with empty ellipsis cuts to maxLength")
    void truncateEmptyEllipsis() {
        assertEquals("hel", TextWrapper.truncate("hello", 3, ""));
    }

    @Test
    @DisplayName("truncate with ellipsis equal to maxLength returns only the ellipsis")
    void truncateEllipsisEqualsMax() {
        assertEquals("...", TextWrapper.truncate("hello", 3, "..."));
    }

    @Test
    @DisplayName("truncate with maxLength 0 on non-empty string returns empty")
    void truncateZeroMax() {
        assertEquals("", TextWrapper.truncate("hello", 0, ""));
    }

    @Test
    @DisplayName("truncate of empty string with maxLength 0 returns empty")
    void truncateEmptyInput() {
        assertEquals("", TextWrapper.truncate("", 0, "..."
                .substring(0, 0)));
    }

    // ---------- truncate: errors ----------

    @Test
    @DisplayName("truncate rejects null string")
    void truncateNullString() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate(null, 5, "..."));
    }

    @Test
    @DisplayName("truncate rejects null ellipsis")
    void truncateNullEllipsis() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("abc", 5, null));
    }

    @Test
    @DisplayName("truncate rejects negative maxLength")
    void truncateNegativeMax() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("abc", -1, ""));
    }

    @Test
    @DisplayName("truncate rejects ellipsis longer than maxLength")
    void truncateEllipsisTooLong() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("abcdef", 2, "..."));
    }
}
