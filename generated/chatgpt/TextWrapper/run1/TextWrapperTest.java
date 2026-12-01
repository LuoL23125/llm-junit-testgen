package edu.neu.testgen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TextWrapperTest {

    @Test
    void wrapEmptyStringReturnsOneEmptyLine() {
        assertEquals(List.of(""), TextWrapper.wrap("", 10));
    }

    @Test
    void wrapWhitespaceOnlyStringReturnsOneEmptyLine() {
        assertEquals(List.of(""), TextWrapper.wrap("   \t  ", 5));
    }

    @Test
    void wrapSingleWordWithinWidth() {
        assertEquals(List.of("hello"), TextWrapper.wrap("hello", 5));
    }

    @Test
    void wrapWordsGreedilyWithinWidth() {
        assertEquals(
                List.of("The cat", "sat on", "the mat"),
                TextWrapper.wrap("The cat sat on the mat", 8)
        );
    }

    @Test
    void wrapNormalizesSpacesAndTabs() {
        assertEquals(
                List.of("one two", "three four"),
                TextWrapper.wrap("  one   two\tthree    four  ", 9)
        );
    }

    @Test
    void wrapPreservesParagraphBoundariesAndEmptyLines() {
        assertEquals(
                List.of("one two", "", "three", ""),
                TextWrapper.wrap("one two\n\nthree\n", 10)
        );
    }

    @Test
    void wrapHandlesMultipleParagraphsIndependently() {
        assertEquals(
                List.of("alpha", "beta", "gamma delta"),
                TextWrapper.wrap("alpha beta\ngamma delta", 6)
        );
    }

    @Test
    void wrapBreaksLongWordsIntoExactWidthPieces() {
        assertEquals(
                List.of("abcd", "efgh", "ij"),
                TextWrapper.wrap("abcdefghij", 4)
        );
    }

    @Test
    void wrapLongWordPiecesCanBeFollowedByOtherWords() {
        assertEquals(
                List.of("abcd", "efgh x", "yz"),
                TextWrapper.wrap("abcdefgh xyz", 6)
        );
    }

    @Test
    void wrapAllowsWordExactlyEqualToWidth() {
        assertEquals(List.of("abc", "d"), TextWrapper.wrap("abc d", 3));
    }

    @Test
    void wrapWithWidthOneBreaksEveryCharacter() {
        assertEquals(
                List.of("a", "b", "c", "d", "e"),
                TextWrapper.wrap("abcde", 1)
        );
    }

    @Test
    void wrapWithWidthOneHandlesMultipleWords() {
        assertEquals(
                List.of("a", "b", "c"),
                TextWrapper.wrap("a b c", 1)
        );
    }

    @Test
    void wrapWithLargeWidthKeepsWordsOnOneLine() {
        assertEquals(
                List.of("one two three"),
                TextWrapper.wrap("one two three", 100)
        );
    }

    @Test
    void wrapDoesNotModifyInputString() {
        String input = "  alpha   beta  ";
        TextWrapper.wrap(input, 10);
        assertEquals("  alpha   beta  ", input);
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
    @ValueSource(ints = {0, -1, -10})
    void wrapRejectsNonPositiveWidth(int width) {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> TextWrapper.wrap("hello", width)
        );
        assertEquals("width must be >= 1: " + width, exception.getMessage());
    }

    @Test
    void justifyLeavesSingleLineUnchanged() {
        assertEquals(
                List.of("one two three"),
                TextWrapper.justify("one two three", 20)
        );
    }

    @Test
    void justifyPadsNonFinalLineToWidth() {
        assertEquals(
                List.of("a    b", "c"),
                TextWrapper.justify("a b c", 6)
        );
    }

    @Test
    void justifyDistributesSpacesEvenly() {
        assertEquals(
                List.of("a  b  c", "d"),
                TextWrapper.justify("a b c d", 7)
        );
    }

    @Test
    void justifyPlacesExtraSpacesInLeftmostGaps() {
        assertEquals(
                List.of("a  b  c d", "e"),
                TextWrapper.justify("a b c d e", 10)
        );
    }

    @Test
    void justifyDoesNotPadSingleWordLines() {
        assertEquals(
                List.of("abcdefgh", "x"),
                TextWrapper.justify("abcdefgh x", 3)
        );
    }

    @Test
    void justifyDoesNotPadLastLineOfParagraph() {
        assertEquals(
                List.of("one two", "three"),
                TextWrapper.justify("one two three", 8)
        );
    }

    @Test
    void justifyHandlesParagraphsIndependently() {
        assertEquals(
                List.of("a    b", "c d", "e    f", "g"),
                TextWrapper.justify("a b c d\ne f g", 6)
        );
    }

    @Test
    void justifyPreservesEmptyParagraphs() {
        assertEquals(
                List.of("", "a b", ""),
                TextWrapper.justify("\na b\n", 10)
        );
    }

    @Test
    void justifyHandlesWhitespaceOnlyParagraphs() {
        assertEquals(
                List.of("", "a b", ""),
                TextWrapper.justify("   \n a   b \n\t", 10)
        );
    }

    @Test
    void justifyHandlesLongWords() {
        assertEquals(
                List.of("abcd", "efgh", "ij"),
                TextWrapper.justify("abcdefghij", 4)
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
    @ValueSource(ints = {0, -1, -5})
    void justifyRejectsNonPositiveWidth(int width) {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> TextWrapper.justify("hello", width)
        );
        assertEquals("width must be >= 1: " + width, exception.getMessage());
    }

    @Test
    void truncateReturnsOriginalStringWhenItFits() {
        assertEquals("hello", TextWrapper.truncate("hello", 5, "..."));
    }

    @Test
    void truncateReturnsOriginalStringWhenShorterThanMaximum() {
        assertEquals("hi", TextWrapper.truncate("hi", 5, "..."));
    }

    @Test
    void truncateAppendsEllipsisWhenStringIsTooLong() {
        assertEquals("he...", TextWrapper.truncate("hello world", 5, "..."));
    }

    @Test
    void truncateProducesExactlyMaximumLength() {
        String result = TextWrapper.truncate("abcdefghij", 6, "...");
        assertEquals("abc...", result);
        assertEquals(6, result.length());
    }

    @Test
    void truncateSupportsEmptyEllipsis() {
        assertEquals("hello", TextWrapper.truncate("hello world", 5, ""));
    }

    @Test
    void truncateSupportsEmptyInput() {
        assertEquals("", TextWrapper.truncate("", 0, ""));
    }

    @Test
    void truncateSupportsZeroMaximumLengthWhenInputIsEmpty() {
        assertEquals("", TextWrapper.truncate("", 0, ""));
    }

    @Test
    void truncateSupportsEllipsisEqualToMaximumLength() {
        assertEquals("...", TextWrapper.truncate("hello", 3, "..."));
    }

    @Test
    void truncateAllowsStringExactlyAtMaximumLength() {
        assertEquals("abc", TextWrapper.truncate("abc", 3, "..."));
    }

    @Test
    void truncateRejectsNullInput() {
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

    @Test
    void truncateRejectsNegativeMaximumLength() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> TextWrapper.truncate("hello", -1, "")
        );
        assertEquals("maxLength must be >= 0: -1", exception.getMessage());
    }

    @Test
    void truncateRejectsEllipsisLongerThanMaximumLength() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> TextWrapper.truncate("hello", 2, "...")
        );
        assertEquals("ellipsis is longer than maxLength", exception.getMessage());
    }

    @ParameterizedTest
    @CsvSource({
            "'hello world', 5, '...', 'he...'",
            "'abcdef', 4, '..', 'ab..'",
            "'abcdef', 2, '', 'ab'",
            "'abcdef', 0, '', ''",
            "'abc', 3, '', 'abc'",
            "'abc', 2, '..', '..'"
    })
    void truncateParameterizedCases(
            String input,
            int maxLength,
            String ellipsis,
            String expected
    ) {
        assertEquals(expected, TextWrapper.truncate(input, maxLength, ellipsis));
    }

    @ParameterizedTest
    @NullSource
    void truncateRejectsNullStringArgument(String input) {
        assertThrows(
                IllegalArgumentException.class,
                () -> TextWrapper.truncate(input, 5, "...")
        );
    }
}
