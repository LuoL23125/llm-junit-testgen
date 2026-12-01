package edu.neu.testgen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TextWrapperTest {

    // ------------------------------------------------------------------
    // wrap
    // ------------------------------------------------------------------

    static Stream<Arguments> wrapCases() {
        return Stream.of(
                // normal wrapping
                Arguments.of("The quick brown fox jumps over the lazy dog", 10,
                        List.of("The quick", "brown fox", "jumps over", "the lazy", "dog")),
                Arguments.of("hello world", 5, List.of("hello", "world")),
                Arguments.of("aaa bbb", 3, List.of("aaa", "bbb")),
                Arguments.of("abcd efgh", 4, List.of("abcd", "efgh")),
                // empty / whitespace-only input
                Arguments.of("", 5, List.of("")),
                Arguments.of("   ", 5, List.of("")),
                Arguments.of("\t\t", 3, List.of("")),
                // tabs and multiple spaces collapse
                Arguments.of("a\tb   c", 10, List.of("a b c")),
                // word exactly at width
                Arguments.of("abcd", 4, List.of("abcd")),
                // long word broken into width-sized pieces
                Arguments.of("abcdefghij", 4, List.of("abcd", "efgh", "ij")),
                Arguments.of("abcdefghij klm", 4, List.of("abcd", "efgh", "ij", "klm")),
                Arguments.of("abcdefghij x", 4, List.of("abcd", "efgh", "ij x")),
                Arguments.of("ab abcdefghij", 4, List.of("ab", "abcd", "efgh", "ij")),
                // width of one
                Arguments.of("ab cd", 1, List.of("a", "b", "c", "d")),
                // paragraph splitting
                Arguments.of("a\n\nb", 5, List.of("a", "", "b")),
                Arguments.of("a\n", 5, List.of("a", "")),
                Arguments.of("\n", 5, List.of("", ""))
        );
    }

    @ParameterizedTest
    @MethodSource("wrapCases")
    void wrapProducesExpectedLines(String text, int width, List<String> expected) {
        assertEquals(expected, TextWrapper.wrap(text, width));
    }

    @Test
    void wrapRejectsNullText() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap(null, 5));
    }

    static Stream<Integer> invalidWidths() {
        return Stream.of(0, -1, Integer.MIN_VALUE);
    }

    @ParameterizedTest
    @MethodSource("invalidWidths")
    void wrapRejectsNonPositiveWidth(int width) {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap("hello", width));
    }

    // ------------------------------------------------------------------
    // justify
    // ------------------------------------------------------------------

    @Test
    void justifyPadsEveryNonLastLineOfParagraph() {
        List<String> result = TextWrapper.justify("The quick brown fox jumps over the lazy dog", 10);
        assertEquals(
                List.of("The  quick", "brown  fox", "jumps over", "the   lazy", "dog"),
                result);
    }

    @Test
    void justifyDistributesExtraSpacesToTheLeftGaps() {
        // wrap gives ["a b c d", "e"]; first line has 4 words and needs 4 extra spaces over 3 gaps
        List<String> result = TextWrapper.justify("a b c d e", 8);
        assertEquals(List.of("a  b c d", "e"), result);
        assertEquals(8, result.get(0).length());
    }

    @Test
    void justifyLeavesSingleWordLinesUnchanged() {
        // wrap with width 4 gives ["aaaa", "bb", "cc", "dd"]
        List<String> result = TextWrapper.justify("aaaa bb cc dd", 4);
        assertEquals(List.of("aaaa", "bb", "cc", "dd"), result);
    }

    @Test
    void justifyDoesNotPadLastLineOfEachParagraph() {
        // each input line is its own single-line paragraph, so nothing is padded
        List<String> result = TextWrapper.justify("a b c d\ne f g h", 8);
        assertEquals(List.of("a b c d", "e f g h"), result);
    }

    @Test
    void justifyEmptyStringGivesOneEmptyLine() {
        assertEquals(List.of(""), TextWrapper.justify("", 5));
    }

    @Test
    void justifyRejectsNullText() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify(null, 5));
    }

    @ParameterizedTest
    @MethodSource("invalidWidths")
    void justifyRejectsNonPositiveWidth(int width) {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify("hello", width));
    }

    // ------------------------------------------------------------------
    // truncate
    // ------------------------------------------------------------------

    static Stream<Arguments> truncateCases() {
        return Stream.of(
                Arguments.of("hello", 5, "...", "hello"),
                Arguments.of("hello", 10, "...", "hello"),
                Arguments.of("hello", 4, "...", "h..."),
                Arguments.of("hello world", 8, "...", "hello..."),
                Arguments.of("abcdef", 3, "", "abc"),
                Arguments.of("abcdef", 0, "", ""),
                Arguments.of("a", 0, "", ""),
                Arguments.of("abcdef", 3, "...", "..."),
                Arguments.of("abc", 3, "...", "abc"),
                Arguments.of("abcdef", 4, "..", "ab.."),
                Arguments.of("abcdefg", 6, "...", "abc..."),
                Arguments.of("", 0, "", "")
        );
    }

    @ParameterizedTest
    @MethodSource("truncateCases")
    void truncateProducesExpectedResult(String s, int maxLength, String ellipsis, String expected) {
        assertEquals(expected, TextWrapper.truncate(s, maxLength, ellipsis));
    }

    @Test
    void truncateRejectsNullString() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate(null, 5, "..."));
    }

    @Test
    void truncateRejectsNullEllipsis() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("hello", 5, null));
    }

    @Test
    void truncateRejectsNegativeMaxLength() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("hello", -1, "..."));
    }

    @Test
    void truncateRejectsEllipsisLongerThanMaxLength() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("hello", 2, "..."));
    }
}
