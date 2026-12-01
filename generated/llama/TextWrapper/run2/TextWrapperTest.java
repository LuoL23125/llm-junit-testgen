package edu.neu.testgen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TextWrapperTest {

    // ---------- wrap: validation ----------

    @Test
    void wrap_nullText_throws() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap(null, 10));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -10})
    void wrap_invalidWidth_throws(int width) {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap("a", width));
    }

    // ---------- wrap: empty / whitespace ----------

    @Test
    void wrap_emptyString_oneEmptyLine() {
        List<String> result = TextWrapper.wrap("", 10);
        assertEquals(List.of(""), result);
    }

    @Test
    void wrap_singleNewline_twoEmptyLines() {
        List<String> result = TextWrapper.wrap("\n", 5);
        assertEquals(List.of("", ""), result);
    }

    @Test
    void wrap_whitespaceOnlyLine_oneEmptyLine() {
        assertEquals(List.of(""), TextWrapper.wrap(" ", 5));
        assertEquals(List.of(""), TextWrapper.wrap("\t\t", 5));
        assertEquals(List.of(""), TextWrapper.wrap(" \t ", 5));
    }

    @Test
    void wrap_whitespaceLineInMiddle_preservesEmptyLine() {
        List<String> result = TextWrapper.wrap("a\n \nb", 5);
        assertEquals(List.of("a", "", "b"), result);
    }

    @Test
    void wrap_emptyParagraphLine_preserved() {
        List<String> result = TextWrapper.wrap("a\n\nb", 5);
        assertEquals(List.of("a", "", "b"), result);
    }

    @Test
    void wrap_multipleEmptyLines() {
        assertEquals(List.of("", "", ""), TextWrapper.wrap("\n\n", 5));
    }

    // ---------- wrap: basic greedy ----------

    @Test
    void wrap_singleWordFits() {
        assertEquals(List.of("hello"), TextWrapper.wrap("hello", 10));
    }

    @Test
    void wrap_greedyTwoWordsFit() {
        assertEquals(List.of("a b"), TextWrapper.wrap("a b", 3));
    }

    @Test
    void wrap_greedyBreaks() {
        assertEquals(List.of("a b", "c"), TextWrapper.wrap("a b c", 3));
    }

    @Test
    void wrap_greedyExactWidth() {
        assertEquals(List.of("ab cd", "ef"), TextWrapper.wrap("ab cd ef", 5));
    }

    @Test
    void wrap_multipleSpacesCollapsed() {
        assertEquals(List.of("a b c"), TextWrapper.wrap("a b c", 10));
    }

    @Test
    void wrap_tabsAsSeparators() {
        assertEquals(List.of("a b c"), TextWrapper.wrap("a\tb\tc", 10));
        assertEquals(List.of("a b c"), TextWrapper.wrap("a \t b \t c", 10));
    }

    @Test
    void wrap_leadingTrailingSpacesTrimmedNoLeadingTrailingOutput() {
        List<String> result = TextWrapper.wrap(" a b c ", 10);
        assertEquals(List.of("a b c"), result);
        for (String line : result) {
            assertFalse(line.startsWith(" "));
            assertFalse(line.endsWith(" "));
        }
    }

    @Test
    void wrap_linesNeverExceedWidth() {
        String text = "the quick brown fox jumps over the lazy dog";
        int width = 10;
        for (String line : TextWrapper.wrap(text, width)) {
            assertTrue(line.length() <= width, "line too long: " + line);
        }
    }

    @Test
    void wrap_widthOne() {
        assertEquals(List.of("a", "b", "c"), TextWrapper.wrap("a b c", 1));
    }

    @Test
    void wrap_paragraphsIndependent() {
        // Each input line wrapped on its own
        List<String> result = TextWrapper.wrap("ab cd\nef gh", 3);
        // "ab cd" -> "ab", "cd" ; "ef gh" -> "ef", "gh"
        assertEquals(List.of("ab", "cd", "ef", "gh"), result);
    }

    // ---------- wrap: long word breaking ----------

    @Test
    void wrap_wordLongerThanWidth_brokenExactlyWidth() {
        assertEquals(List.of("abc", "def", "gh"), TextWrapper.wrap("abcdefgh", 3));
    }

    @Test
    void wrap_longWordWithWidthOne() {
        assertEquals(List.of("a", "b", "c"), TextWrapper.wrap("abc", 1));
    }

    @Test
    void wrap_longWordAtStartThenShortWords() {
        assertEquals(List.of("abc", "def", "gh", "xyz"), TextWrapper.wrap("abcdefgh xyz", 3));
    }

    @Test
    void wrap_longWordRemainderJoinsNextWordIfFits() {
        // width 6: "abcdefgh" -> "abcdef" + "gh", "gh ij" fits in 5 <=6
        List<String> result = TextWrapper.wrap("abcdefgh ij", 6);
        assertEquals(List.of("abcdef", "gh ij"), result);
    }

    @Test
    void wrap_longWordRemainderDoesNotJoinIfNotFits() {
        // width 5: "abcdefgh" -> "abcde" (flush), remainder "fgh" (3)
        // next word "klmno" (5) -> 3+1+5=9 >5 so new line
        List<String> result = TextWrapper.wrap("abcdefgh klmno", 5);
        assertEquals(List.of("abcde", "fgh", "klmno"), result);
    }

    @Test
    void wrap_longWordInMiddleFlushesCurrentLine() {
        // current line "ab", then long word "cdefgh" width 3
        List<String> result = TextWrapper.wrap("ab cdefgh ij", 3);
        assertEquals(List.of("ab", "cde", "fgh", "ij"), result);
    }

    @Test
    void wrap_exactWidthWordNotBroken() {
        assertEquals(List.of("abc"), TextWrapper.wrap("abc", 3));
    }

    @Test
    void wrap_wordOneCharLongerThanWidth() {
        assertEquals(List.of("abcd", "e"), TextWrapper.wrap("abcde", 4));
    }

    // ---------- justify: validation ----------

    @Test
    void justify_nullText_throws() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify(null, 10));
    }

    @Test
    void justify_invalidWidth_throws() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify("a", 0));
    }

    // ---------- justify: basic ----------

    @Test
    void justify_emptyString() {
        assertEquals(List.of(""), TextWrapper.justify("", 10));
    }

    @Test
    void justify_singleLineParagraph_noJustification() {
        // Single line paragraph is last of paragraph -> left as is
        List<String> result = TextWrapper.justify("a b c", 10);
        assertEquals(List.of("a b c"), result);
    }

    @Test
    void justify_lastLineOfParagraphNotJustified() {
        // "a b c d" width 3 => wrap ["a b","c d"] -> last line "c d" unchanged
        List<String> result = TextWrapper.justify("a b c d", 3);
        assertEquals(2, result.size());
        assertEquals("c d", result.get(1));
        // first line not padded because width already exact? Let's use width 5 case where padding needed
    }

    @Test
    void justify_nonLastLinePaddedToWidth() {
        // Force first line to be justified: "a b c" width 4 => wrap ["a b","c"] -> first line padded to 4
        List<String> result = TextWrapper.justify("a b c", 4);
        assertEquals(List.of("a b", "c"), result);
        assertEquals(4, result.get(0).length());
    }

    @Test
    void justify_extraSpacesDistributedEvenlyLeftBias() {
        // "a b c" -> wrap ["a b c","d e"]? need 2 gaps.
        // Use text "a b c d e" width 6 => first line "a b c" (5 chars) justified to 6 with 2 gaps
        // totalSpaces = 6-3=3, base=1, extra=1 => gaps: 2,1 => "a b c"
        List<String> result = TextWrapper.justify("a b c d e", 6);
        assertEquals("a b c", result.get(0));
        assertEquals(6, result.get(0).length());
    }

    @Test
    void justify_threeGapsDistribution() {
        // Words: "a b c d" first line if width 7: wrap "a b c d e f" width 7?
        // Let's craft: text "a b c d e" width 7 -> greedy: "a b c d" = 7 fits, remainder "e"
        // Actually "a b c d" length 7 exactly, so no padding needed. Need less.
        // Use width 8: "a b c d" length 7 -> padded to 8 with 3 gaps -> extra 1 to left
        // total letters 4, totalSpaces = 4, base=1, extra=1 => "a b c d"
        List<String> result = TextWrapper.justify("a b c d e", 8);
        // wrap: first line "a b c d" (7), second "e" (1)
        assertEquals(List.of("a b c d", "e"), result);
        assertEquals(8, result.get(0).length());
    }

    @Test
    void justify_leftBiasWithTwoGapsAndFourExtra() {
        // width 10, line "a b c" has 3 letters, gaps 2, totalSpaces 7, base 3, extra 1 -> 4,3
        List<String> result = TextWrapper.justify("a b c d", 10);
        // wrap: "a b c d" width 10 -> "a b c d" fits 7, but if we force break:
        // Use "a b c" width 10 where there is second line.
        // Need text "a b c x" with width 10: first line will be "a b c x" (7) fits, so single line no justify.
        // So use "a b c d e f g" width 10: greedy -> "a b c d e" = 9, next "f g" =3
        // first line "a b c d e" letters 5 gaps4 totalSpaces5 base1 extra1 => "a b c d e"
        List<String> r = TextWrapper.justify("a b c d e f g", 10);
        assertEquals(10, r.get(0).length());
        assertEquals("a b c d e", r.get(0));
    }

    @Test
    void justify_singleWordLineNotPaddedEvenIfNotLast() {
        // "hello world x" width 5 -> wrap: "hello"(5), "world"(5), "x"
        // first two lines are single word, should stay as is, even though not last of paragraph
        List<String> result = TextWrapper.justify("hello world x", 5);
        assertEquals(List.of("hello", "world", "x"), result);
    }

    @Test
    void justify_emptyLinesPreserved() {
        List<String> result = TextWrapper.justify("a\n\nb", 5);
        assertEquals(List.of("a", "", "b"), result);
    }

    @Test
    void justify_paragraphSeparationRespected() {
        // Two paragraphs: "a b c\nd e f" width 3
        // Para1: "a b c" -> ["a b","c"]; Para2: "d e f" -> ["d e","f"]
        // Justify: "a b" padded? "a b" length 3 = width, stays, "c" last of para1 not padded
        // "d e" length 3, "f" last
        List<String> result = TextWrapper.justify("a b c\nd e f", 3);
        assertEquals(List.of("a b", "c", "d e", "f"), result);
    }

    @Test
    void justify_longWordLines() {
        // Long word breaking creates lines, single-piece lines should not be padded
        List<String> result = TextWrapper.justify("abcdefgh ij", 6);
        // wrap ["abcdef","gh ij"] -> first line single word "abcdef" length 6 == width but gaps 0
        // should remain "abcdef"
        assertEquals(List.of("abcdef", "gh ij"), result);
    }

    @Test
    void justify_allLinesExactlyWidthExceptLastAndSingleWord() {
        String text = "the quick brown fox jumps over";
        int width = 12;
        List<String> result = TextWrapper.justify(text, width);
        for (int i = 0; i < result.size() - 1; i++) {
            String line = result.get(i);
            if (!line.isEmpty() && line.contains(" ")) {
                assertEquals(width, line.length(), "line should be justified to width: '" + line + "'");
            }
        }
    }

    // ---------- truncate: validation ----------

    @Test
    void truncate_nullString_throws() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate(null, 5, "..."));
    }

    @Test
    void truncate_nullEllipsis_throws() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("abc", 5, null));
    }

    @Test
    void truncate_negativeMaxLength_throws() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("abc", -1, "..."));
    }

    @Test
    void truncate_ellipsisLongerThanMax_throws() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("abc", 2, "..."));
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("a", 0, "x"));
    }

    // ---------- truncate: normal ----------

    @Test
    void truncate_fits_returnsSameInstanceUnchanged() {
        String s = "hello";
        assertSame(s, TextWrapper.truncate(s, 5, "..."));
        assertSame(s, TextWrapper.truncate(s, 10, "..."));
        assertSame(s, TextWrapper.truncate(s, 10, ""));
    }

    @Test
    void truncate_emptyFits() {
        assertEquals("", TextWrapper.truncate("", 0, ""));
        assertEquals("", TextWrapper.truncate("", 5, "..."));
    }

    @Test
    void truncate_exactMaxLength_noTruncation() {
        assertEquals("abc", TextWrapper.truncate("abc", 3, "..."));
        assertEquals("abc", TextWrapper.truncate("abc", 3, ""));
    }

    @Test
    void truncate_longerCutsAndAppendsEllipsis() {
        assertEquals("he...", TextWrapper.truncate("hello world", 5, "..."));
        assertEquals("hello...", TextWrapper.truncate("hello world", 8, "..."));
    }

    @Test
    void truncate_emptyEllipsis() {
        assertEquals("ab", TextWrapper.truncate("abcdef", 2, ""));
    }

    @Test
    void truncate_maxLengthZero_emptyEllipsis_emptySource() {
        assertEquals("", TextWrapper.truncate("", 0, ""));
    }

    @Test
    void truncate_maxLengthZero_emptyEllipsis_nonEmptySource() {
        assertEquals("", TextWrapper.truncate("abc", 0, ""));
    }

    @Test
    void truncate_ellipsisEqualMaxLength() {
        assertEquals("...", TextWrapper.truncate("abcdef", 3, "..."));
        assertEquals("..", TextWrapper.truncate("abcdef", 2, ".."));
    }

    @Test
    void truncate_resultLengthExactlyMaxLength() {
        String result = TextWrapper.truncate("abcdefghij", 5, "..");
        assertEquals(5, result.length());
        assertTrue(result.endsWith(".."));
    }

    @ParameterizedTest
    @CsvSource({
        "hello world, 5, '...', he...",
        "hello world, 8, '...', hello...",
        "abcdef, 2, '', ab",
        "abcdef, 3, '...', '...'",
        "abc, 3, '...', abc
    })
    void truncate_parametrized(String s, int max, String ellipsis, String expected) {
        assertEquals(expected, TextWrapper.truncate(s, max, ellipsis));
    }

    // ---------- combined edge interactions ----------

    @Test
    void wrap_and_justify_consistency() {
        String text = " a b\tc\n\n d e f g ";
        int width = 4;
        List<String> wrapped = TextWrapper.wrap(text, width);
        List<String> justified = TextWrapper.justify(text, width);
        assertEquals(wrapped.size(), justified.size());
        // Every justified line is either same as wrapped or padded version
        for (int i = 0; i < wrapped.size(); i++) {
            assertTrue(justified.get(i).startsWith(wrapped.get(i).split(" ")[0]) || justified.get(i).isEmpty() || wrapped.get(i).isEmpty()
                    || justified.get(i).replaceAll(" +", " ").equals(wrapped.get(i)));
        }
    }
}
