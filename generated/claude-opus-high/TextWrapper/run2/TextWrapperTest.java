package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class TextWrapperTest {

    private static final String FOX = "the quick brown fox jumps over the lazy dog";

    @Test
    @DisplayName("TextWrapper is a final utility class with a private constructor")
    void classIsFinalWithPrivateConstructor() throws Exception {
        assertTrue(Modifier.isFinal(TextWrapper.class.getModifiers()));
        Constructor<TextWrapper> ctor = TextWrapper.class.getDeclaredConstructor();
        assertTrue(Modifier.isPrivate(ctor.getModifiers()));
        ctor.setAccessible(true);
        ctor.newInstance();
    }

    // ------------------------------------------------------------------------------------
    // wrap
    // ------------------------------------------------------------------------------------

    @Nested
    @DisplayName("wrap")
    class Wrap {

        @Test
        void greedyWrapOfSentence() {
            assertEquals(
                    List.of("the quick", "brown fox", "jumps over", "the lazy", "dog"),
                    TextWrapper.wrap(FOX, 10));
        }

        @Test
        void textThatFitsStaysOnOneLine() {
            assertEquals(List.of(FOX), TextWrapper.wrap(FOX, 100));
            assertEquals(List.of(FOX), TextWrapper.wrap(FOX, FOX.length()));
        }

        @Test
        void lineExactlyWidthFits() {
            assertEquals(List.of("ab cd"), TextWrapper.wrap("ab cd", 5));
        }

        @Test
        void lineOneOverWidthBreaks() {
            assertEquals(List.of("ab", "cd"), TextWrapper.wrap("ab cd", 4));
        }

        @Test
        void singleWordExactlyWidth() {
            assertEquals(List.of("abc"), TextWrapper.wrap("abc", 3));
        }

        @Test
        void emptyStringGivesOneEmptyLine() {
            assertEquals(List.of(""), TextWrapper.wrap("", 5));
        }

        @Test
        void whitespaceOnlyInputGivesOneEmptyLine() {
            assertEquals(List.of(""), TextWrapper.wrap("   \t  ", 5));
            assertEquals(List.of(""), TextWrapper.wrap("\t\t", 1));
        }

        @Test
        void leadingAndTrailingWhitespaceIsRemoved() {
            assertEquals(List.of("hello world"), TextWrapper.wrap("   hello   world  ", 20));
            assertEquals(List.of("hello"), TextWrapper.wrap("\thello\t", 20));
        }

        @Test
        void runsOfSpacesAndTabsCollapseToSingleSpace() {
            assertEquals(List.of("a b c"), TextWrapper.wrap("a\tb  \t c", 10));
        }

        @Test
        void newlinesSeparateParagraphs() {
            assertEquals(List.of("a", "b"), TextWrapper.wrap("a\nb", 10));
        }

        @Test
        void eachParagraphIsWrappedIndependently() {
            assertEquals(List.of("aa", "bb"), TextWrapper.wrap("aa\nbb", 10));
            assertEquals(List.of("aa bb", "cc", "dd"), TextWrapper.wrap("aa bb cc\ndd", 5));
        }

        @Test
        void emptyLinesBetweenParagraphsArePreserved() {
            assertEquals(List.of("a", "", "b"), TextWrapper.wrap("a\n\nb", 10));
            assertEquals(List.of("a", "", "b"), TextWrapper.wrap("a\n   \nb", 10));
        }

        @Test
        void trailingAndLeadingNewlinesProduceEmptyLines() {
            assertEquals(List.of("a", ""), TextWrapper.wrap("a\n", 10));
            assertEquals(List.of("", "a"), TextWrapper.wrap("\na", 10));
            assertEquals(List.of("", ""), TextWrapper.wrap("\n", 10));
        }

        @Test
        void longWordIsBrokenIntoWidthSizedPieces() {
            assertEquals(List.of("abc", "def", "ghi", "j"), TextWrapper.wrap("abcdefghij", 3));
        }

        @Test
        void longWordWithLengthMultipleOfWidth() {
            assertEquals(List.of("abc", "def"), TextWrapper.wrap("abcdef", 3));
        }

        @Test
        void longWordFlushesCurrentLineFirst() {
            assertEquals(List.of("ab", "cde", "fgh"), TextWrapper.wrap("ab cdefgh", 3));
        }

        @Test
        void lastPieceOfLongWordCanBeFollowedByMoreWords() {
            assertEquals(List.of("abc", "def", "g h"), TextWrapper.wrap("abcdefg h", 3));
        }

        @Test
        void lastPieceOfLongWordFollowedByWordThatDoesNotFit() {
            assertEquals(List.of("abc", "def", "g", "hi"), TextWrapper.wrap("abcdefg hi", 3));
        }

        @Test
        void widthOneSplitsEveryCharacter() {
            assertEquals(List.of("a", "b", "c"), TextWrapper.wrap("ab c", 1));
        }

        @Test
        void noHyphenIsAddedWhenBreakingWords() {
            for (String line : TextWrapper.wrap("supercalifragilistic", 4)) {
                assertFalse(line.contains("-"));
                assertTrue(line.length() <= 4);
            }
            assertEquals("supercalifragilistic",
                    String.join("", TextWrapper.wrap("supercalifragilistic", 4)));
        }

        @ParameterizedTest
        @ValueSource(ints = {1, 2, 3, 4, 5, 7, 10, 15, 30, 100})
        void linesRespectWidthAndPreserveCharacters(int width) {
            List<String> lines = TextWrapper.wrap(FOX, width);
            for (String line : lines) {
                assertTrue(line.length() <= width, "line too long: '" + line + "'");
                assertFalse(line.isEmpty());
                assertFalse(line.startsWith(" "));
                assertFalse(line.endsWith(" "));
                assertFalse(line.contains("  "));
            }
            assertEquals(FOX.replace(" ", ""), String.join("", lines).replace(" ", ""));
        }

        @ParameterizedTest
        @ValueSource(ints = {5, 6, 9, 10, 20, 43, 100})
        void wordsArePreservedWhenNoWordExceedsWidth(int width) {
            assertEquals(FOX, String.join(" ", TextWrapper.wrap(FOX, width)));
        }

        @Test
        void nullTextThrows() {
            IllegalArgumentException ex =
                    assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap(null, 5));
            assertEquals("text must not be null", ex.getMessage());
        }

        @ParameterizedTest
        @ValueSource(ints = {0, -1, -100, Integer.MIN_VALUE})
        void nonPositiveWidthThrows(int width) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> TextWrapper.wrap("hello", width));
            assertEquals("width must be >= 1: " + width, ex.getMessage());
        }

        @Test
        void invalidWidthThrowsEvenForEmptyText() {
            assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap("", 0));
        }

        @Test
        void nullTextCheckedBeforeWidth() {
            IllegalArgumentException ex =
                    assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap(null, 0));
            assertEquals("text must not be null", ex.getMessage());
        }
    }

    // ------------------------------------------------------------------------------------
    // justify
    // ------------------------------------------------------------------------------------

    @Nested
    @DisplayName("justify")
    class Justify {

        @Test
        void justifiesSentence() {
            assertEquals(
                    List.of("the  quick", "brown  fox", "jumps over", "the   lazy", "dog"),
                    TextWrapper.justify(FOX, 10));
        }

        @Test
        void unevenSpacesGoToLeftGaps() {
            assertEquals(List.of("aa  bb cc", "dddddd"), TextWrapper.justify("aa bb cc dddddd", 9));
        }

        @Test
        void multipleExtraSpacesGoToLeftmostGaps() {
            assertEquals(List.of("a   b   c  d", "eeeeeeeeee"),
                    TextWrapper.justify("a b c d eeeeeeeeee", 12));
        }

        @Test
        void evenlyDivisibleSpacesAreEqual() {
            assertEquals(List.of("a  b  c  d", "eeeeeeeeee"),
                    TextWrapper.justify("a b c d eeeeeeeeee", 10));
        }

        @Test
        void lineAlreadyAtWidthIsUnchanged() {
            assertEquals(List.of("aa bb cc", "dd"), TextWrapper.justify("aa bb cc dd", 8));
        }

        @Test
        void lastLineIsNotPadded() {
            List<String> result = TextWrapper.justify("aa bb cc dd ee", 9);
            assertEquals(List.of("aa  bb cc", "dd ee"), result);
        }

        @Test
        void singleLineParagraphIsNotPadded() {
            assertEquals(List.of("aa bb"), TextWrapper.justify("aa bb", 20));
        }

        @Test
        void lastLineOfEachParagraphIsNotPadded() {
            assertEquals(List.of("aa  bb cc", "dd", "ee ff"),
                    TextWrapper.justify("aa bb cc dd\nee ff", 9));
        }

        @Test
        void singleWordLinesAreNotPadded() {
            assertEquals(List.of("hello", "world"), TextWrapper.justify("hello world", 7));
        }

        @Test
        void brokenLongWordPiecesAreNotPadded() {
            assertEquals(List.of("abc", "def", "gh"), TextWrapper.justify("abcdefgh", 3));
        }

        @Test
        void mixedLongWordAndShortWords() {
            assertEquals(List.of("a   b  c", "dddddddd", "dd"),
                    TextWrapper.justify("a b c dddddddddd", 8));
        }

        @Test
        void emptyStringGivesOneEmptyLine() {
            assertEquals(List.of(""), TextWrapper.justify("", 5));
        }

        @Test
        void emptyParagraphsArePreserved() {
            assertEquals(List.of("", ""), TextWrapper.justify("\n", 5));
            assertEquals(List.of("a b", "", "c"), TextWrapper.justify("a b\n\nc", 5));
        }

        @Test
        void whitespaceIsNormalizedBeforeJustifying() {
            assertEquals(List.of("aa  bb cc", "dddddd"),
                    TextWrapper.justify("  aa\tbb    cc  \t dddddd  ", 9));
        }

        @ParameterizedTest
        @ValueSource(ints = {1, 3, 5, 6, 8, 10, 12, 15, 20, 50})
        void justifiedLinesMatchWrappedLinesAndFillWidth(int width) {
            List<String> wrapped = TextWrapper.wrap(FOX, width);
            List<String> justified = TextWrapper.justify(FOX, width);
            assertEquals(wrapped.size(), justified.size());
            for (int i = 0; i < wrapped.size(); i++) {
                String w = wrapped.get(i);
                String j = justified.get(i);
                assertEquals(w, j.replaceAll(" +", " "));
                assertTrue(j.length() <= width);
                assertFalse(j.startsWith(" "));
                assertFalse(j.endsWith(" "));
                boolean last = i == wrapped.size() - 1;
                if (!last && w.contains(" ")) {
                    assertEquals(width, j.length(), "line not padded: '" + j + "'");
                    assertGapsBalancedLeftHeavy(j);
                } else {
                    assertEquals(w, j);
                }
            }
        }

        private void assertGapsBalancedLeftHeavy(String line) {
            List<Integer> gaps = new ArrayList<>();
            Matcher m = Pattern.compile(" +").matcher(line);
            while (m.find()) {
                gaps.add(m.group().length());
            }
            int min = Integer.MAX_VALUE;
            int max = Integer.MIN_VALUE;
            for (int g : gaps) {
                min = Math.min(min, g);
                max = Math.max(max, g);
            }
            assertTrue(max - min <= 1, "gaps differ by more than one: " + line);
            for (int k = 1; k < gaps.size(); k++) {
                assertTrue(gaps.get(k - 1) >= gaps.get(k), "right gap wider than left: " + line);
            }
        }

        @Test
        void nullTextThrows() {
            IllegalArgumentException ex =
                    assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify(null, 5));
            assertEquals("text must not be null", ex.getMessage());
        }

        @ParameterizedTest
        @ValueSource(ints = {0, -1, -42})
        void nonPositiveWidthThrows(int width) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> TextWrapper.justify("hello", width));
            assertEquals("width must be >= 1: " + width, ex.getMessage());
        }
    }

    // ------------------------------------------------------------------------------------
    // truncate
    // ------------------------------------------------------------------------------------

    @Nested
    @DisplayName("truncate")
    class Truncate {

        @Test
        void shortStringReturnedUnchanged() {
            String s = "hello";
            assertSame(s, TextWrapper.truncate(s, 10, "..."));
        }

        @Test
        void stringExactlyMaxLengthReturnedUnchanged() {
            assertEquals("hello", TextWrapper.truncate("hello", 5, "..."));
        }

        @Test
        void longStringIsCutAndEllipsisAppended() {
            String result = TextWrapper.truncate("hello world", 8, "...");
            assertEquals("hello...", result);
            assertEquals(8, result.length());
        }

        @Test
        void ellipsisSameLengthAsMaxLength() {
            assertEquals("...", TextWrapper.truncate("hello", 3, "..."));
            assertEquals("abc", TextWrapper.truncate("abc", 3, "..."));
        }

        @Test
        void emptyEllipsisJustCuts() {
            assertEquals("hel", TextWrapper.truncate("hello", 3, ""));
        }

        @Test
        void singleCharacterEllipsis() {
            assertEquals("abc\u2026", TextWrapper.truncate("abcdef", 4, "\u2026"));
        }

        @Test
        void maxLengthZeroWithEmptyEllipsis() {
            assertEquals("", TextWrapper.truncate("abc", 0, ""));
            assertEquals("", TextWrapper.truncate("", 0, ""));
        }

        @Test
        void emptyStringReturnedUnchanged() {
            assertEquals("", TextWrapper.truncate("", 5, "..."));
        }

        @ParameterizedTest
        @CsvSource({
                "'abcdefghij', 10, '...', 'abcdefghij'",
                "'abcdefghij', 9,  '...', 'abcdef...'",
                "'abcdefghij', 5,  '..',  'abc..'",
                "'abcdefghij', 1,  '',    'a'",
                "'abcdefghij', 1,  '~',   '~'",
                "'a b c d e',  6,  '>',   'a b c>'"
        })
        void truncateTable(String s, int maxLength, String ellipsis, String expected) {
            String result = TextWrapper.truncate(s, maxLength, ellipsis);
            assertEquals(expected, result);
            assertTrue(result.length() <= maxLength);
        }

        @Test
        void nullStringThrows() {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> TextWrapper.truncate(null, 5, "..."));
            assertEquals("arguments must not be null", ex.getMessage());
        }

        @Test
        void nullEllipsisThrows() {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> TextWrapper.truncate("hello", 5, null));
            assertEquals("arguments must not be null", ex.getMessage());
        }

        @Test
        void nullCheckedBeforeMaxLength() {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> TextWrapper.truncate(null, -1, "..."));
            assertEquals("arguments must not be null", ex.getMessage());
        }

        @ParameterizedTest
        @ValueSource(ints = {-1, -5, Integer.MIN_VALUE})
        void negativeMaxLengthThrows(int maxLength) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> TextWrapper.truncate("hello", maxLength, ""));
            assertEquals("maxLength must be >= 0: " + maxLength, ex.getMessage());
        }

        @Test
        void ellipsisLongerThanMaxLengthThrows() {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> TextWrapper.truncate("hello world", 2, "..."));
            assertEquals("ellipsis is longer than maxLength", ex.getMessage());
        }

        @Test
        void ellipsisLongerThanMaxLengthThrowsEvenIfStringFits() {
            assertThrows(IllegalArgumentException.class,
                    () -> TextWrapper.truncate("hi", 5, "......"));
            assertThrows(IllegalArgumentException.class,
                    () -> TextWrapper.truncate("", 0, "..."));
        }
    }
}
