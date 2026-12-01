```java
package edu.neu.testgen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TextWrapperTest {

    // ---------- wrap ----------

    @Test
    void wrapRejectsNullText() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap(null, 10));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -100})
    void wrapRejectsNonPositiveWidth(int width) {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap("hello", width));
    }

    @Test
    void wrapEmptyStringGivesOneEmptyLine() {
        assertEquals(List.of(""), TextWrapper.wrap("", 5));
    }

    @Test
    void wrapWhitespaceOnlyStringGivesOneEmptyLine() {
        assertEquals(List.of(""), TextWrapper.wrap("   \t  ", 5));
    }

    @Test
    void wrapSimpleText() {
        assertEquals(List.of("hello", "world", "foo"), TextWrapper.wrap("hello world foo", 5));
    }

    @Test
    void wrapGreedy() {
        assertEquals(List.of("the quick", "brown fox"), TextWrapper.wrap("the quick brown fox", 10));
    }

    @Test
    void wrapCollapsesWhitespace() {
        assertEquals(List.of("a b c"), TextWrapper.wrap("a   b\t\tc", 10));
    }

    @Test
    void wrapTrimsLeadingAndTrailingWhitespace() {
        assertEquals(List.of("a b"), TextWrapper.wrap("   a   b   ", 10));
    }

    @Test
    void wrapBreaksLongWord() {
        assertEquals(List.of("abcd", "efgh", "ij"), TextWrapper.wrap("abcdefghij", 4));
    }

    @Test
    void wrapBreaksLongWordAtStartAndContinues() {
        assertEquals(List.of("abcdefgh", "ij kl"), TextWrapper.wrap("abcdefghij kl", 8));
    }

    @Test
    void wrapLongWordAfterCurrentLineFlushesFirst() {
        assertEquals(List.of("ab", "cde", "fgh"), TextWrapper.wrap("ab cdefgh", 3));
    }

    @Test
    void wrapWidthOne() {
        assertEquals(List.of("a", "b", "c"), TextWrapper.wrap("a b c", 1));
        assertEquals(List.of("a", "b"), TextWrapper.wrap("ab", 1));
    }

    @Test
    void wrapWordExactlyWidth() {
        assertEquals(List.of("abc", "de"), TextWrapper.wrap("abc de", 3));
    }

    @Test
    void wrapMultipleInputLines() {
        assertEquals(List.of("a b", "c d"), TextWrapper.wrap("a b\nc d", 3));
    }

    @Test
    void wrapEmptyInputLineProducesEmptyOutputLine() {
        assertEquals(List.of("a", "", "b"), TextWrapper.wrap("a\n\nb", 5));
    }

    @Test
    void wrapWhitespaceOnlyInputLineProducesEmptyOutputLine() {
        assertEquals(List.of("a", "", "b"), TextWrapper.wrap("a\n   \nb", 5));
    }

    @Test
    void wrapTrailingNewlinePreserved() {
        assertEquals(List.of("a", ""), TextWrapper.wrap("a\n", 5));
    }

    @Test
    void wrapTabsAsSeparators() {
        assertEquals(List.of("a b c"), TextWrapper.wrap("a\tb\tc", 10));
    }

    // ---------- justify ----------

    @Test
    void justifyRejectsNullText() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify(null, 10));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -5})
    void justifyRejectsNonPositiveWidth(int width) {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify("hello", width));
    }

    @Test
    void justifyEmptyString() {
        assertEquals(List.of(""), TextWrapper.justify("", 5));
    }

    @Test
    void justifySingleLineParagraphUnchanged() {
        assertEquals(List.of("hello world"), TextWrapper.justify("hello world", 20));
    }

    @Test
    void justifyPadsInteriorLines() {
        assertEquals(List.of("a  b c", "d"), TextWrapper.justify("a b c d", 6));
    }

    @Test
    void justifyDistributesExtraSpacesToLeftGaps() {
        assertEquals(List.of("aa  bb  cc dd", "ee"),
                TextWrapper.justify("aa bb cc dd ee", 13));
    }

    @Test
    void justifyLeftHeavyDistribution() {
        assertEquals(List.of("a  b  c d", "ee ff"),
                TextWrapper.justify("a b c d ee ff", 9));
    }

    @Test
    void justifySingleWordLinesUnchanged() {
        assertEquals(List.of("aaaa", "bbbb"), TextWrapper.justify("aaaa bbbb", 4));
    }

    @Test
    void justifyDoesNotPadLastLineOfEachParagraph() {
        assertEquals(List.of("a  b", "c", "d  e", "f"),
                TextWrapper.justify("a b c\nd e f", 4));
    }

    @Test
    void justifyEmptyLineInParagraph() {
        assertEquals(List.of("a", "", "b"), TextWrapper.justify("a\n\nb", 5));
    }

    @Test
    void justifyLongWordPieces() {
        assertEquals(List.of("abc", "def"), TextWrapper.justify("abcdef", 3));
    }

    // ---------- truncate ----------

    @Test
    void truncateRejectsNullString() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate(null, 5, "..."));
    }

    @Test
    void truncateRejectsNullEllipsis() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("hello", 5, null));
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, -100})
    void truncateRejectsNegativeMaxLength(int maxLength) {
        assertThrows(IllegalArgumentException.class,
                () -> TextWrapper.truncate("hello", maxLength, "..."));
    }

    @Test
    void truncateRejectsEllipsisLongerThanMaxLength() {
        assertThrows(IllegalArgumentException.class,
                () -> TextWrapper.truncate("hello", 2, "..."));
    }

    @Test
    void truncateReturnsShortStringUnchanged() {
        assertEquals("hello", TextWrapper.truncate("hello", 10, "..."));
    }

    @Test
    void truncateReturnsExactLengthStringUnchanged() {
        assertEquals("hello", TextWrapper.truncate("hello", 5, "..."));
    }

    @Test
    void truncateCutsAndAppendsEllipsis() {
        assertEquals("hello...", TextWrapper.truncate("hello world", 8, "..."));
    }

    @Test
    void truncateWithShorterResult() {
        assertEquals("h...", TextWrapper.truncate("hello", 4, "..."));
    }

    @Test
    void truncateWithEmptyEllipsis() {
        assertEquals("abc", TextWrapper.truncate("abcdef", 3, ""));
    }

    @Test
    void truncateToZeroLength() {
        assertEquals("", TextWrapper.truncate("abc", 0, ""));
    }

    @Test
    void truncateEllipsisExactlyMaxLength() {
        assertEquals("...", TextWrapper.truncate("abcdef", 3, "..."));
    }

    @Test
    void truncateEllipsisOnlyResult() {
        assertEquals("..", TextWrapper.truncate("abcdef", 2, ".."));
    }
}
```
