package edu.neu.testgen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TextWrapperTest {

    @Test
    void wrapEmptyStringReturnsOneEmptyLine() {
        assertEquals(List.of(""), TextWrapper.wrap("", 5));
    }

    @Test
    void wrapWhitespaceOnlyInputReturnsOneEmptyLine() {
        assertEquals(List.of(""), TextWrapper.wrap("   \t  ", 5));
    }

    @Test
    void wrapSingleWordWithinWidth() {
        assertEquals(List.of("hello"), TextWrapper.wrap("hello", 5));
    }

    @Test
    void wrapWordsGreedilyWithinWidth() {
        assertEquals(
                List.of("The quick", "brown fox", "jumps over", "the lazy", "dog"),
                TextWrapper.wrap("The quick brown fox jumps over the lazy dog", 10)
        );
    }

    @Test
    void wrapNormalizesMultipleSpacesAndTabs() {
        assertEquals(
                List.of("one two", "three four"),
                TextWrapper.wrap("  one   two\tthree    four  ", 9)
        );
    }

    @Test
    void wrapPreservesEmptyParagraphs() {
        assertEquals(
                List.of("one", "", "two", ""),
                TextWrapper.wrap("one\n\ntwo\n", 5)
        );
    }

    @Test
    void wrapWhitespaceOnlyParagraphProducesEmptyLine() {
        assertEquals(
                List.of("one", "", "two"),
                TextWrapper.wrap("one\n \t \ntwo", 5)
        );
    }

    @Test
    void wrapBreaksLongWordsIntoWidthSizedPieces() {
        assertEquals(
                List.of("abcd", "efgh", "ij"),
                TextWrapper.wrap("abcdefghij", 4)
        );
    }

    @Test
    void wrapLongWordPiecesCanShareLinesWithFollowingWords() {
        assertEquals(
                List.of("abcd", "ef gh", "ij"),
                TextWrapper.wrap("abcdef ghij", 5)
        );
    }

    @Test
    void wrapLongWordAfterExistingWordsStartsOnNewLine() {
        assertEquals(
                List.of("one", "abcdefgh", "ij"),
                TextWrapper.wrap("one abcdefghij", 8)
        );
    }

    @Test
    void wrapWidthOneSplitsWordsIntoCharacters() {
        assertEquals(
                List.of("a", "b", "c", "d", "e"),
                TextWrapper.wrap("abcde", 1)
        );
    }

    @Test
    void wrapWidthOneHandlesMultipleWords() {
        assertEquals(
                List.of("a", "b", "c"),
                TextWrapper.wrap("a b c", 1)
        );
    }

    @Test
    void wrapDoesNotSplitWordEqualToWidth() {
        assertEquals(
                List.of("abcd", "x"),
                TextWrapper.wrap("abcd x", 4)
        );
    }

    @Test
    void wrapExactWidthLineRemainsSingleLine() {
        assertEquals(
                List.of("one two"),
                TextWrapper.wrap("one two", 7)
        );
    }

    @Test
    void wrapRejectsNullText() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> TextWrapper.wrap(null, 5)
        );
        assertEquals("text must not be null", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -5})
    void wrapRejectsNonPositiveWidth(int width) {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> TextWrapper.wrap("hello", width)
        );
        assertEquals("width must be >= 1: " + width, exception.getMessage());
    }

    @Test
    void justifyEmptyStringReturnsOneEmptyLine() {
        assertEquals(List.of(""), TextWrapper.justify("", 5));
    }

    @Test
    void justifyPadsNonFinalMultiWordLinesToWidth() {
        assertEquals(
                List.of("The   quick", "brown fox"),
                TextWrapper.justify("The quick brown fox", 11)
        );
    }

    @Test
    void justifyDistributesExtraSpacesToLeftGaps() {
        assertEquals(
                List.of("a   b  c"),
                TextWrapper.justify("a b c", 8)
        );
    }

    @Test
    void justifyDistributesSpacesEvenlyWhenDivisible() {
        assertEquals(
                List.of("a  b  c", "d e"),
                TextWrapper.justify("a b c d e", 7)
        );
    }

    @Test
    void justifyLeavesLastLineUnpadded() {
        assertEquals(
                List.of("one  two", "three"),
                TextWrapper.justify("one two three", 8)
        );
    }

    @Test
    void justifyLeavesSingleWordLinesUnpadded() {
        assertEquals(
                List.of("abcdefgh", "x y"),
                TextWrapper.justify("abcdefgh x y", 8)
        );
    }

    @Test
    void justifyDoesNotPadAcrossParagraphBoundaries() {
        assertEquals(
                List.of("one two", "three", "four five"),
                TextWrapper.justify("one two\nthree\nfour five", 10)
        );
    }

    @Test
    void justifyPreservesEmptyParagraphs() {
        assertEquals(
                List.of("one", "", "two"),
                TextWrapper.justify("one\n\ntwo", 5)
        );
    }

    @Test
    void justifyHandlesWhitespaceAndLongWords() {
        assertEquals(
                List.of("abcd", "ef gh"),
                TextWrapper.justify("abcdefgh gh", 5)
        );
    }

    @Test
    void justifyRejectsNullText() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> TextWrapper.justify(null, 5)
        );
        assertEquals("text must not be null", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -10})
    void justifyRejectsNonPositiveWidth(int width) {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> TextWrapper.justify("hello world", width)
        );
        assertEquals("width must be >= 1: " + width, exception.getMessage());
    }

    @Test
    void truncateReturnsOriginalWhenStringFits() {
        assertEquals("hello", TextWrapper.truncate("hello", 5, "..."));
    }

    @Test
    void truncateReturnsOriginalWhenStringIsShorterThanMaximum() {
        assertEquals("hi", TextWrapper.truncate("hi", 5, "..."));
    }

    @Test
    void truncateCutsStringAndAppendsEllipsis() {
        assertEquals("hel...", TextWrapper.truncate("hello world", 6, "..."));
    }

    @Test
    void truncateSupportsEmptyEllipsis() {
        assertEquals("hello", TextWrapper.truncate("hello world", 5, ""));
    }

    @Test
    void truncateSupportsEmptyString() {
        assertEquals("", TextWrapper.truncate("", 0, ""));
    }

    @Test
    void truncateSupportsZeroMaximumLengthWhenStringIsEmpty() {
        assertEquals("", TextWrapper.truncate("", 0, ""));
    }

    @Test
    void truncateAllowsEllipsisEqualToMaximumLength() {
        assertEquals("...", TextWrapper.truncate("hello", 3, "..."));
    }

    @Test
    void truncateReturnsUnchangedStringEvenWhenEllipsisWouldOtherwiseFillLimit() {
        assertEquals("hi", TextWrapper.truncate("hi", 3, "..."));
    }

    @Test
    void truncateRejectsNullString() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> TextWrapper.truncate(null, 5, "...")
        );
        assertEquals("arguments must not be null", exception.getMessage());
    }

    @Test
    void truncateRejectsNullEllipsis() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> TextWrapper.truncate("hello", 5, null)
        );
        assertEquals("arguments must not be null", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, -5})
    void truncateRejectsNegativeMaximumLength(int maxLength) {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> TextWrapper.truncate("hello", maxLength, "")
        );
        assertEquals("maxLength must be >= 0: " + maxLength, exception.getMessage());
    }

    @Test
    void truncateRejectsEllipsisLongerThanMaximumLength() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> TextWrapper.truncate("hello", 2, "...")
        );
        assertEquals("ellipsis is longer than maxLength", exception.getMessage());
    }

    @Test
    void truncateRejectsNonEmptyEllipsisWhenMaximumLengthIsZero() {
        assertThrows(
                IllegalArgumentException.class,
                () -> TextWrapper.truncate("hello", 0, ".")
        );
    }

    @Test
    void wrapAndJustifyReturnIndependentMutableLists() {
        List<String> wrapped = TextWrapper.wrap("one two", 7);
        List<String> justified = TextWrapper.justify("one two", 7);

        wrapped.add("three");
        justified.add("four");

        assertEquals(Arrays.asList("one two", "three"), wrapped);
        assertEquals(Arrays.asList("one two", "four"), justified);
    }
}
