package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class TextWrapperTest {

    @Test
    @DisplayName("TextWrapper is a final utility class with a private constructor")
    void utilityClassShape() throws Exception {
        assertTrue(Modifier.isFinal(TextWrapper.class.getModifiers()));
        Constructor<TextWrapper> ctor = TextWrapper.class.getDeclaredConstructor();
        assertTrue(Modifier.isPrivate(ctor.getModifiers()));
        ctor.setAccessible(true);
        ctor.newInstance();
    }

    @Nested
    @DisplayName("wrap")
    class Wrap {

        @Test
        void emptyStringGivesOneEmptyLine() {
            assertEquals(List.of(""), TextWrapper.wrap("", 10));
        }

        @Test
        void shortTextFitsOnOneLine() {
            assertEquals(List.of("hello world"), TextWrapper.wrap("hello world", 20));
        }

        @Test
        void greedyWrapping() {
            assertEquals(List.of("the quick", "brown fox"),
                    TextWrapper.wrap("the quick brown fox", 10));
        }

        @Test
        void lineExactlyWidthIsKept() {
            assertEquals(List.of("abc def"), TextWrapper.wrap("abc def", 7));
        }

        @Test
        void lineOneOverWidthIsSplit() {
            assertEquals(List.of("abc", "def"), TextWrapper.wrap("abc def", 6));
        }

        @Test
        void singleWordExactlyWidth() {
            assertEquals(List.of("abcd"), TextWrapper.wrap("abcd", 4));
        }

        @Test
        void longWordIsBrokenIntoPieces() {
            assertEquals(List.of("abcd", "efgh", "ij"), TextWrapper.wrap("abcdefghij", 4));
        }

        @Test
        void longWordDivisibleByWidth() {
            assertEquals(List.of("abcd", "efgh"), TextWrapper.wrap("abcdefgh", 4));
        }

        @Test
        void longWordAfterOtherWordsStartsNewLine() {
            assertEquals(List.of("hi", "abc", "def", "g", "xy"),
                    TextWrapper.wrap("hi abcdefg xy", 3));
        }

        @Test
        void lastPieceOfLongWordCanBeFollowedByMoreWords() {
            assertEquals(List.of("abcde", "fg x"), TextWrapper.wrap("abcdefg x", 5));
        }

        @Test
        void widthOneSplitsEveryCharacter() {
            assertEquals(List.of("a", "b", "c"), TextWrapper.wrap("ab c", 1));
        }

        @Test
        void runsOfSpacesAndTabsCollapseAndEdgesAreTrimmed() {
            assertEquals(List.of("a b c"), TextWrapper.wrap("  a \t\t b   c  ", 10));
        }

        @Test
        void newlinesSeparateParagraphs() {
            assertEquals(List.of("one", "two"), TextWrapper.wrap("one\ntwo", 10));
        }

        @Test
        void emptyInputLineProducesEmptyOutputLine() {
            assertEquals(List.of("a", "", "b"), TextWrapper.wrap("a\n\nb", 10));
        }

        @Test
        void whitespaceOnlyInputLineProducesEmptyOutputLine() {
            assertEquals(List.of("a", "", "b"), TextWrapper.wrap("a\n  \t \nb", 5));
        }

        @Test
        void trailingNewlineProducesTrailingEmptyLine() {
            assertEquals(List.of("a", ""), TextWrapper.wrap("a\n", 10));
        }

        @Test
        void onlyNewlineProducesTwoEmptyLines() {
            assertEquals(List.of("", ""), TextWrapper.wrap("\n", 5));
        }

        @Test
        void wrappedLinesRespectInvariants() {
            String text = "Lorem ipsum dolor sit amet, consectetur adipiscing elit, sed do "
                    + "eiusmod tempor incididunt ut labore et dolore magna aliqua.";
            int width = 12;
            List<String> lines = TextWrapper.wrap(text, width);
            assertFalse(lines.isEmpty());
            for (String line : lines) {
                assertTrue(line.length() <= width, "too long: '" + line + "'");
                assertFalse(line.startsWith(" "), "leading space: '" + line + "'");
                assertFalse(line.endsWith(" "), "trailing space: '" + line + "'");
                assertFalse(line.contains("  "), "double space: '" + line + "'");
            }
            assertEquals(String.join(" ", text.split(" ")), String.join(" ", lines));
        }

        @Test
        void nullTextThrows() {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> TextWrapper.wrap(null, 5));
            assertEquals("text must not be null", ex.getMessage());
        }

        @ParameterizedTest
        @ValueSource(ints = {0, -1, -100, Integer.MIN_VALUE})
        void invalidWidthThrows(int width) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> TextWrapper.wrap("text", width));
            assertEquals("width must be >= 1: " + width, ex.getMessage());
        }
    }

    @Nested
    @DisplayName("justify")
    class Justify {

        @Test
        void emptyStringGivesOneEmptyLine() {
            assertEquals(List.of(""), TextWrapper.justify("", 5));
        }

        @Test
        void singleLineParagraphIsNotPadded() {
            assertEquals(List.of("a b"), TextWrapper.justify("a b", 10));
        }

        @Test
        void twoWordLineIsPadded() {
            assertEquals(List.of("the  quick", "brown fox"),
                    TextWrapper.justify("the quick brown fox", 10));
        }

        @Test
        void unevenSpacesGoToLeftGaps() {
            assertEquals(List.of("a  b c", "d"), TextWrapper.justify("a b c d", 6));
        }

        @Test
        void classicExample() {
            assertEquals(List.of("This    is    an", "example  of text", "justification."),
                    TextWrapper.justify("This is an example of text justification.", 16));
        }

        @Test
        void lineAlreadyAtWidthIsUnchanged() {
            assertEquals(List.of("abc def", "g"), TextWrapper.justify("abc def g", 7));
        }

        @Test
        void singleWordLinesAreNotPadded() {
            assertEquals(List.of("ab", "cd"), TextWrapper.justify("ab cd", 3));
        }

        @Test
        void brokenLongWordsAndFollowingWords() {
            assertEquals(List.of("abcde", "fg  x", "y"), TextWrapper.justify("abcdefg x y", 5));
        }

        @Test
        void lastLineOfEachParagraphIsLeftAsIs() {
            assertEquals(List.of("a  b c", "d", "e  f g", "h"),
                    TextWrapper.justify("a b c d\ne f g h", 6));
        }

        @Test
        void emptyParagraphsArePreserved() {
            assertEquals(List.of("a  b c", "d", "", "x y"),
                    TextWrapper.justify("a b c d\n\nx y", 6));
        }

        @Test
        void tabsAreTreatedAsSeparators() {
            assertEquals(List.of("a  b c", "d"), TextWrapper.justify("a\tb\tc d", 6));
        }

        @Test
        void nonLastMultiWordLinesHaveExactWidth() {
            String text = "Lorem ipsum dolor sit amet, consectetur adipiscing elit, sed do "
                    + "eiusmod tempor incididunt ut labore et dolore magna aliqua.";
            int width = 20;
            List<String> wrapped = TextWrapper.wrap(text, width);
            List<String> justified = TextWrapper.justify(text, width);
            assertEquals(wrapped.size(), justified.size());
            for (int i = 0; i < justified.size() - 1; i++) {
                if (wrapped.get(i).contains(" ")) {
                    assertEquals(width, justified.get(i).length(),
                            "line not justified: '" + justified.get(i) + "'");
                } else {
                    assertEquals(wrapped.get(i), justified.get(i));
                }
                assertEquals(String.join(" ", wrapped.get(i).split(" +")),
                        String.join(" ", justified.get(i).split(" +")));
            }
            assertEquals(wrapped.get(wrapped.size() - 1), justified.get(justified.size() - 1));
        }

        @Test
        void nullTextThrows() {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> TextWrapper.justify(null, 5));
            assertEquals("text must not be null", ex.getMessage());
        }

        @ParameterizedTest
        @ValueSource(ints = {0, -1, -42})
        void invalidWidthThrows(int width) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> TextWrapper.justify("text", width));
            assertEquals("width must be >= 1: " + width, ex.getMessage());
        }
    }

    @Nested
    @DisplayName("truncate")
    class Truncate {

        @ParameterizedTest
        @CsvSource({
                "hello, 10, ..., hello",
                "hello, 5, ..., hello",
                "hello world, 8, ..., hello...",
                "hello, 3, ..., ...",
                "hello, 4, '', hell",
                "'', 0, '', ''",
                "abc, 0, '', ''",
                "abcdef, 5, ~, abcd~"
        })
        void truncatesAsSpecified(String s, int maxLength, String ellipsis, String expected) {
            assertEquals(expected, TextWrapper.truncate(s, maxLength, ellipsis));
        }

        @Test
        void resultHasExactlyMaxLengthWhenTruncated() {
            String result = TextWrapper.truncate("The quick brown fox", 10, "...");
            assertEquals(10, result.length());
            assertEquals("The qui...", result);
        }

        @Test
        void unicodeEllipsisCharacter() {
            assertEquals("abc\u2026", TextWrapper.truncate("abcdef", 4, "\u2026"));
        }

        @Test
        void stringThatFitsIsReturnedUnchanged() {
            String s = "fits";
            assertEquals(s, TextWrapper.truncate(s, 4, ".."));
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
        void nullCheckHappensBeforeLengthCheck() {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> TextWrapper.truncate(null, -1, null));
            assertEquals("arguments must not be null", ex.getMessage());
        }

        @ParameterizedTest
        @ValueSource(ints = {-1, -10, Integer.MIN_VALUE})
        void negativeMaxLengthThrows(int maxLength) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> TextWrapper.truncate("hello", maxLength, ""));
            assertEquals("maxLength must be >= 0: " + maxLength, ex.getMessage());
        }

        @Test
        void ellipsisLongerThanMaxLengthThrows() {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> TextWrapper.truncate("hello", 2, "..."));
            assertEquals("ellipsis is longer than maxLength", ex.getMessage());
        }

        @Test
        void ellipsisTooLongThrowsEvenWhenStringFits() {
            assertThrows(IllegalArgumentException.class,
                    () -> TextWrapper.truncate("a", 2, "..."));
        }
    }
}
