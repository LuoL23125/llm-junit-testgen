package edu.neu.testgen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TextWrapperTest {

    // ---- wrap: validation ----

    @Test
    void wrap_nullText_throws() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap(null, 5));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -10})
    void wrap_invalidWidth_throws(int width) {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap("a", width));
    }

    // ---- wrap: empty and whitespace ----

    @Test
    void wrap_emptyString_returnsOneEmptyLine() {
        List<String> result = TextWrapper.wrap("", 10);
        assertEquals(List.of(""), result);
    }

    @Test
    void wrap_whitespaceOnlyLine_returnsOneEmptyLine() {
        List<String> result = TextWrapper.wrap("   \t  ", 10);
        assertEquals(List.of(""), result);
    }

    @Test
    void wrap_singleNewline_returnsTwoEmptyLines() {
        assertEquals(List.of("", ""), TextWrapper.wrap("\n", 5));
    }

    @Test
    void wrap_emptyParagraphInMiddle() {
        assertEquals(List.of("a", "", "b"), TextWrapper.wrap("a\n\nb", 10));
    }

    @Test
    void wrap_whitespaceOnlyParagraphProducesEmptyLine() {
        assertEquals(List.of("a", "", "b"), TextWrapper.wrap("a\n   \n b", 10));
    }

    // ---- wrap: basic greedy ----

    @Test
    void wrap_singleWordFits() {
        assertEquals(List.of("hello"), TextWrapper.wrap("hello", 10));
    }

    @Test
    void wrap_greedyPacks() {
        // "a b c d" width 3 => "a b" is full (3), then "c d"
        assertEquals(List.of("a b", "c d"), TextWrapper.wrap("a b c d", 3));
    }

    @Test
    void wrap_joinsWithSingleSpaceAndTrims() {
        assertEquals(List.of("a b c"), TextWrapper.wrap("  a   b\tc  ", 10));
    }

    @Test
    void wrap_multipleSpacesAndTabsAreDelimiter() {
        assertEquals(List.of("a b c"), TextWrapper.wrap("a \t  b \t c", 5));
    }

    @Test
    void wrap_exactFit() {
        assertEquals(List.of("abc def"), TextWrapper.wrap("abc def", 7));
    }

    @Test
    void wrap_widthOne() {
        assertEquals(List.of("a", "b", "c"), TextWrapper.wrap("a b c", 1));
    }

    @Test
    void wrap_paragraphsWrappedIndependently() {
        // each input line is its own paragraph
        assertEquals(List.of("a b", "c d"), TextWrapper.wrap("a b\nc d", 3));
    }

    @Test
    void wrap_neverLeadingTrailingSpaces() {
        List<String> lines = TextWrapper.wrap("  hello world  ", 20);
        for (String line : lines) {
            if (line.isEmpty()) continue;
            assertFalse(line.startsWith(" "));
            assertFalse(line.endsWith(" "));
            assertFalse(line.contains("  "), "should not contain double spaces");
        }
    }

    @Test
    void wrap_linesNeverExceedWidthExceptEmpty() {
        List<String> lines = TextWrapper.wrap("The quick brown fox jumps over the lazy dog", 10);
        for (String line : lines) {
            assertTrue(line.length() <= 10, "line too long: " + line);
        }
    }

    // ---- wrap: long word breaking ----

    @Test
    void wrap_longWordBrokenIntoExactWidthPieces() {
        assertEquals(List.of("abc", "def", "ghi", "j"), TextWrapper.wrap("abcdefghij", 3));
    }

    @Test
    void wrap_longWordExactlyDivisible() {
        assertEquals(List.of("ab", "cd", "ef"), TextWrapper.wrap("abcdef", 2));
    }

    @Test
    void wrap_longWordFollowedByShortWordOnNewLineWhenNoSpace() {
        // "abcdefghij kl" width 3: remainder "j" + "kl" doesn't fit together
        assertEquals(List.of("abc", "def", "ghi", "j", "kl"), TextWrapper.wrap("abcdefghij kl", 3));
    }

    @Test
    void wrap_longWordRemainderFollowedByWordOnSameLine() {
        // width 5, "abcdefghijk l" -> "abcde","fghij","k l"
        assertEquals(List.of("abcde", "fghij", "k l"), TextWrapper.wrap("abcdefghijk l", 5));
    }

    @Test
    void wrap_longWordAfterExistingContentFlushesCurrentLineFirst() {
        // "ab abcdefghij" width 3
        // current "ab", then long word: flush "ab", then "abc","def","ghi","j"
        assertEquals(List.of("ab", "abc", "def", "ghi", "j"), TextWrapper.wrap("ab abcdefghij", 3));
    }

    @Test
    void wrap_mixShortAndLong() {
        List<String> result = TextWrapper.wrap("hi abcdefghijklmnopqrstuvwxyz end", 5);
        assertEquals(List.of("hi", "abcde", "fghij", "klmno", "pqrst", "uvwxy", "z end"), result);
    }

    // ---- justify: validation ----

    @Test
    void justify_nullText_throws() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify(null, 5));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void justify_invalidWidth_throws(int width) {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify("a", width));
    }

    // ---- justify: basic ----

    @Test
    void justify_emptyString() {
        assertEquals(List.of(""), TextWrapper.justify("", 10));
    }

    @Test
    void justify_singleLineParagraphIsNotJustified() {
        assertEquals(List.of("a b"), TextWrapper.justify("a b", 5));
    }

    @Test
    void justify_lastLineOfParagraphNotJustified() {
        // wrap: ["a b c","d"]  -> first line is justified but already width 5? Let's use case where it needs padding
        // width 4: "a b c d e" => wrap ["a b","c d","e"]
        List<String> result = TextWrapper.justify("a b c d e", 4);
        assertEquals(List.of("a  b", "c  d", "e"), result);
        assertEquals(4, result.get(0).length());
        assertEquals(4, result.get(1).length());
        assertEquals("e", result.get(2));
    }

    @Test
    void justify_padsToExactlyWidth() {
        List<String> result = TextWrapper.justify("a b", 5);
        // Actually single line paragraph -> not justified. So need two lines:
        result = TextWrapper.justify("a b c", 5);
        // wrap: ["a b c"] single line -> not justified
        // better: "a b c d" width 5 => ["a b c","d"] first line "a b c" length 5 already exact
        result = TextWrapper.justify("a b c d", 5);
        assertEquals("a b c", result.get(0));
        assertEquals(5, result.get(0).length());

        result = TextWrapper.justify("a b c d", 6);
        // wrap: ["a b c","d"] -> first line should be padded to 6: "a  b  c" (letters 3, spaces 3, gaps 2 => base1 extra1)
        assertEquals(List.of("a  b  c", "d"), result);
    }

    @Test
    void justify_extraSpacesGoToLeftGaps() {
        // line "a b c" letters=3 gaps=2 width=10 => totalSpaces=7 base=3 extra=1
        // -> first gap 4, second gap 3 => "a    b   c"
        List<String> result = TextWrapper.justify("a b c d", 10);
        // wrap "a b c d" width10 => ["a b c d"] single line -> not justified, need more words to cause wrap
        result = TextWrapper.justify("a b c d e f", 10);
        // wrap: first line "a b c d e" (9) fits, next "f"? Actually "a b c d e" length 9 <=10, adding " f" would be 11 >10, so wrap ["a b c d e","f"]
        // justify first line: letters 5 gaps4 totalSpaces 5 base1 extra1 => "a  b c d e"
        assertEquals("a  b c d e", result.get(0));
        assertEquals(10, result.get(0).length());

        // explicit left-bias test: "a b c" as intermediate line
        // force it: text "a b c d e f" width 7? Let's craft directly: wrap produces "a b c" as first line
        // Use text "a b c d e" width 3 is too small, need width that makes "a b c" first line and then another line
        // The easiest: justify "a b c d" with width 7
        // wrap: "a b c d" width7 => ["a b c d"] single line. Not good.
        // Use "a b c d e" width7 => wrap ["a b c d","e"]? "a b c d" length7 fits exactly, so not padded.
        // Use "a b c" width 8 but with extra words to force wrap:
        // "a b c x" width 6 => wrap ["a b c","x"] => first line "a b c" -> padded to 6: letters3 gaps2 totalSpaces3 base1 extra1 => "a  b c" (first gap 2)
        List<String> r = TextWrapper.justify("a b c x", 6);
        assertEquals(List.of("a  b c", "x"), r);
        assertEquals("a  b c", r.get(0)); // left gap gets extra
    }

    @Test
    void justify_singleWordLinesLeftAsIs() {
        // width 3, "a bc defg" -> wrap: "a bc","def","g"? Wait defg broken?
        // single word line that is shorter but not last because it is a single word
        List<String> result = TextWrapper.justify("ab cde fg hij", 5);
        // wrap: "ab cde" (6? actually "ab cde" length 6 >5) => ["ab","cde","fg","hij"]? Let's compute
        // "ab" + " cde" = 6 >5 so ["ab","cde"] then "fg" + " hij" =6 >5 => ["fg","hij"]
        // All lines are single word except none? Actually each is single word.
        // So justify should leave them unchanged
        result = TextWrapper.justify("abcd efgh ijkl mnop", 4);
        // each word length 4 == width, so each is its own line, gaps 0 -> unchanged
        assertEquals(List.of("abcd", "efgh", "ijkl", "mnop"), result);

        // shorter single word line followed by another line of same paragraph
        // "a bcdef" width 5: "a" fits, " bcdef" would be "a bcdef" length 7 >5, so wrap ["a","bcdef"]? actually "bcdef" length5 fits
        // first line single word "a" followed by "bcdef" same paragraph, should stay "a" not padded
        assertEquals(List.of("a", "bcdef"), TextWrapper.justify("a bcdef", 5));
    }

    @Test
    void justify_preservesEmptyParagraphLines() {
        assertEquals(List.of("a", "", "b"), TextWrapper.justify("a\n\nb", 10));
    }

    @Test
    void justify_multipleParagraphsEachLastLineUnjustified() {
        // "a b c d\ne f g h" width 3: first para ["a b","c d"], second ["e f","g h"]
        List<String> result = TextWrapper.justify("a b c d\ne f g h", 3);
        // first para: "a b" -> letters2 totalSpaces1 gaps1 => "a b" (1 space)?? Actually width3, "a b" length3 exact, stays
        // "a  b" case width4
        List<String> result4 = TextWrapper.justify("a b c d\ne f g h", 4);
        assertEquals(List.of("a  b", "c d", "e  f", "g h"), result4);
    }

    @Test
    void justify_brokenLongWordSingleWordLinesNotPadded() {
        // long word broken: "abcdefghij" width 3 => ["abc","def","ghi","j"] all single word lines same paragraph
        // gaps==0 so pad returns as is, even though "j" length1 <3, it is last line, also left as is
        // but also intermediate single-word lines "abc" already width 3, so unchanged
        List<String> result = TextWrapper.justify("abcdefghij", 3);
        assertEquals(List.of("abc", "def", "ghi", "j"), result);
    }

    @Test
    void justify_allLinesExactlyWidthExceptLastAndSingleWord() {
        List<String> lines = TextWrapper.justify("The quick brown fox jumps over the lazy dog", 16);
        for (int i = 0; i < lines.size() - 1; i++) {
            String line = lines.get(i);
            // if single word, it may be shorter; otherwise must be exactly width
            if (line.contains(" ")) {
                assertEquals(16, line.length(), "justified line not width: " + line);
            }
        }
    }

    // ---- truncate: validation ----

    @Test
    void truncate_nullString_throws() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate(null, 5, "..."));
    }

    @Test
    void truncate_nullEllipsis_throws() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("hi", 5, null));
    }

    @Test
    void truncate_negativeMaxLength_throws() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("hi", -1, "..."));
    }

    @Test
    void truncate_ellipsisLongerThanMax_throws() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("hello", 2, "..."));
    }

    @Test
    void truncate_ellipsisLongerThanMax_evenWhenStringFits_throws() {
        // validation happens regardless of s length
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("hi", 2, "..."));
    }

    // ---- truncate: normal ----

    @Test
    void truncate_fitsReturnsSame() {
        assertEquals("hi", TextWrapper.truncate("hi", 5, "..."));
    }

    @Test
    void truncate_exactFitReturnsSame() {
        assertEquals("hello", TextWrapper.truncate("hello", 5, "..."));
    }

    @Test
    void truncate_longerUsesEllipsis() {
        assertEquals("he...", TextWrapper.truncate("hello world", 5, "..."));
    }

    @Test
    void truncate_ellipsisEmpty() {
        assertEquals("hel", TextWrapper.truncate("hello", 3, ""));
    }

    @Test
    void truncate_maxZeroEmptyEllipsis() {
        assertEquals("", TextWrapper.truncate("a", 0, ""));
        assertEquals("", TextWrapper.truncate("", 0, ""));
    }

    @Test
    void truncate_maxZeroWithEmptyStringFits() {
        assertEquals("", TextWrapper.truncate("", 0, ""));
    }

    @Test
    void truncate_ellipsisExactlyMaxLength() {
        assertEquals("...", TextWrapper.truncate("hello", 3, "..."));
    }

    @Test
    void truncate_ellipsisLengthZeroAndMaxZero() {
        assertSame("", TextWrapper.truncate("", 0, "")); // may return same instance when fits, but at least equals
    }

    @ParameterizedTest
    @CsvSource({
        "hello world, 5, ..., he...",
        "hello world, 8, ..., hello...",
        "abcdef, 2, '', ab",
        "abcdef, 4, .., ab.."
    })
    void truncate_various(String s, int max, String ellipsis, String expected) {
        // CsvSource can't pass empty string easily for ellipsis '' -> treat as empty
        String ell = "''".equals(ellipsis) ? "" : ellipsis;
        assertEquals(expected, TextWrapper.truncate(s, max, ell));
    }

    @Test
    void truncate_returnsOriginalInstanceWhenFits() {
        String s = "fit";
        String result = TextWrapper.truncate(s, 10, "...");
        assertSame(s, result);
    }

    @Test
    void truncate_substringLengthMath() {
        // max 10, ellipsis ".." length2, s length 20 -> keep 8 chars + ".."
        String s = "12345678901234567890";
        assertEquals("12345678..", TextWrapper.truncate(s, 10, ".."));
    }
}
