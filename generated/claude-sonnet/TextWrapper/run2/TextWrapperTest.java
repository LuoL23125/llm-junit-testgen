package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TextWrapperTest {

    // ---------------------------------------------------------------- wrap

    @Test
    void wrap_textFitsExactlyOnOneLine() {
        assertEquals(List.of("hello world"), TextWrapper.wrap("hello world", 11));
    }

    @Test
    void wrap_textOneCharTooLongSplitsIntoTwoLines() {
        assertEquals(List.of("hello", "world"), TextWrapper.wrap("hello world", 10));
    }

    @Test
    void wrap_greedyWrapMultipleLines() {
        assertEquals(List.of("the quick", "brown fox"),
                TextWrapper.wrap("the quick brown fox", 10));
    }

    @Test
    void wrap_emptyStringGivesOneEmptyLine() {
        assertEquals(List.of(""), TextWrapper.wrap("", 5));
    }

    @Test
    void wrap_whitespaceOnlyGivesOneEmptyLine() {
        assertEquals(List.of(""), TextWrapper.wrap("   ", 5));
        assertEquals(List.of(""), TextWrapper.wrap("\t\t", 5));
    }

    @Test
    void wrap_emptyInputLinesArePreserved() {
        assertEquals(List.of("a", "", "b"), TextWrapper.wrap("a\n\nb", 5));
    }

    @Test
    void wrap_trailingNewlineProducesTrailingEmptyLine() {
        assertEquals(List.of("a", ""), TextWrapper.wrap("a\n", 5));
    }

    @Test
    void wrap_leadingNewlineProducesLeadingEmptyLine() {
        assertEquals(List.of("", "a"), TextWrapper.wrap("\na", 5));
    }

    @Test
    void wrap_eachInputLineWrappedSeparately() {
        assertEquals(List.of("aa", "bb", "cc", "dd"), TextWrapper.wrap("aa bb\ncc dd", 2));
    }

    @Test
    void wrap_collapsesRunsOfSpacesAndTabs() {
        assertEquals(List.of("a b c"), TextWrapper.wrap("a   b\t\tc", 10));
        assertEquals(List.of("a b"), TextWrapper.wrap("a\tb", 3));
    }

    @Test
    void wrap_trimsLeadingAndTrailingWhitespace() {
        assertEquals(List.of("leading and trailing"),
                TextWrapper.wrap("  leading and trailing  ", 20));
    }

    @Test
    void wrap_longWordIsBrokenIntoWidthSizedPieces() {
        assertEquals(List.of("abc", "def", "gh"), TextWrapper.wrap("abcdefgh", 3));
    }

    @Test
    void wrap_longWordWithExactMultipleOfWidth() {
        assertEquals(List.of("abc", "def"), TextWrapper.wrap("abcdef", 3));
    }

    @Test
    void wrap_longWordFlushesCurrentLineFirst() {
        assertEquals(List.of("ab", "abc", "def", "gh", "cd"),
                TextWrapper.wrap("ab abcdefgh cd", 3));
    }

    @Test
    void wrap_lastPieceOfLongWordCanBeFollowedByMoreWords() {
        assertEquals(List.of("abc", "def", "g h"), TextWrapper.wrap("abcdefg h", 3));
    }

    @Test
    void wrap_widthOneBreaksEverythingIntoSingleCharacters() {
        assertEquals(List.of("a", "b", "c"), TextWrapper.wrap("ab c", 1));
    }

    @Test
    void wrap_singleWordShorterThanWidth() {
        assertEquals(List.of("hi"), TextWrapper.wrap("hi", 80));
    }

    @Test
    void wrap_nullTextThrows() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap(null, 5));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
    void wrap_invalidWidthThrows(int width) {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap("text", width));
    }

    // ------------------------------------------------------------- justify

    @Test
    void justify_padsNonLastLineToWidth() {
        assertEquals(List.of("the  quick", "brown fox"),
                TextWrapper.justify("the quick brown fox", 10));
    }

    @Test
    void justify_evenlyDistributedSpaces() {
        assertEquals(List.of("a  b  c", "dd"), TextWrapper.justify("a b c dd", 7));
    }

    @Test
    void justify_extraSpacesGoToLeftGaps() {
        assertEquals(List.of("a   b  c", "ddddd"), TextWrapper.justify("a b c ddddd", 8));
    }

    @Test
    void justify_extraSpacesWithThreeGaps() {
        assertEquals(List.of("a   b  c  d", "eeeeeeeee"),
                TextWrapper.justify("a b c d eeeeeeeee", 11));
    }

    @Test
    void justify_evenSpacesWithThreeGaps() {
        assertEquals(List.of("a  b  c  d", "eeeeeeeee"),
                TextWrapper.justify("a b c d eeeeeeeee", 10));
    }

    @Test
    void justify_singleWordLinesAreNotPadded() {
        assertEquals(List.of("aaaa", "bbbb"), TextWrapper.justify("aaaa bbbb", 5));
    }

    @Test
    void justify_lastLineOfParagraphIsNotPadded() {
        assertEquals(List.of("a b", "c d"), TextWrapper.justify("a b\nc d", 10));
    }

    @Test
    void justify_paragraphsAreJustifiedIndependently() {
        assertEquals(List.of("aa  bb", "cc", "xx"), TextWrapper.justify("aa bb cc\nxx", 6));
    }

    @Test
    void justify_emptyParagraphsArePreserved() {
        assertEquals(List.of("ab cd", "", "ef"), TextWrapper.justify("ab cd\n\nef", 5));
    }

    @Test
    void justify_lineAlreadyFullWidthIsUnchanged() {
        assertEquals(List.of("aa bb", "cc"), TextWrapper.justify("aa bb cc", 5));
    }

    @Test
    void justify_emptyStringGivesOneEmptyLine() {
        assertEquals(List.of(""), TextWrapper.justify("", 5));
    }

    @Test
    void justify_longWordsAreBrokenAndNotPadded() {
        assertEquals(List.of("abc", "def", "gh", "ij"), TextWrapper.justify("abcdefgh ij", 3));
    }

    @Test
    void justify_allNonLastMultiWordLinesHaveExactWidth() {
        String text = "The quick brown fox jumps over the lazy dog and keeps running far away";
        int width = 16;
        List<String> lines = TextWrapper.justify(text, width);
        for (int i = 0; i < lines.size() - 1; i++) {
            String line = lines.get(i);
            if (line.trim().contains(" ")) {
                assertEquals(width, line.length(), "line " + i + ": '" + line + "'");
            } else {
                assertTrue(line.length() <= width);
            }
        }
        assertTrue(lines.get(lines.size() - 1).length() <= width);
    }

    @Test
    void justify_nullTextThrows() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify(null, 5));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
    void justify_invalidWidthThrows(int width) {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify("text", width));
    }

    // ------------------------------------------------------------ truncate

    @Test
    void truncate_longerStringIsCutAndEllipsisAppended() {
        assertEquals("hello...", TextWrapper.truncate("hello world", 8, "..."));
    }

    @Test
    void truncate_resultHasExactlyMaxLength() {
        assertEquals(10, TextWrapper.truncate("abcdefghijklmnop", 10, "~~").length());
    }

    @Test
    void truncate_stringExactlyMaxLengthIsUnchanged() {
        assertEquals("hello", TextWrapper.truncate("hello", 5, "..."));
    }

    @Test
    void truncate_shorterStringIsUnchanged() {
        assertEquals("hi", TextWrapper.truncate("hi", 10, "..."));
    }

    @Test
    void truncate_maxLengthEqualToEllipsisLengthGivesOnlyEllipsis() {
        assertEquals("...", TextWrapper.truncate("hello world", 3, "..."));
    }

    @Test
    void truncate_emptyEllipsisJustCuts() {
        assertEquals("hello", TextWrapper.truncate("hello world", 5, ""));
    }

    @Test
    void truncate_zeroMaxLengthWithEmptyEllipsis() {
        assertEquals("", TextWrapper.truncate("hello", 0, ""));
        assertEquals("", TextWrapper.truncate("", 0, ""));
    }

    @Test
    void truncate_emptyStringIsUnchanged() {
        assertEquals("", TextWrapper.truncate("", 5, "..."));
    }

    @Test
    void truncate_nullStringThrows() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate(null, 5, "."));
    }

    @Test
    void truncate_nullEllipsisThrows() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("abc", 5, null));
    }

    @Test
    void truncate_negativeMaxLengthThrows() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("abc", -1, ""));
    }

    @Test
    void truncate_ellipsisLongerThanMaxLengthThrows() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("hello", 2, "..."));
    }

    @Test
    void truncate_ellipsisLongerThanMaxLengthThrowsEvenIfStringFits() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("a", 2, "..."));
    }
}
