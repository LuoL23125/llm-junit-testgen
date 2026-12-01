package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

// Validation suite (not an experimental baseline).
class TextWrapperTest {

    @Test
    void greedyWrap() {
        assertEquals(List.of("the quick", "brown fox"), TextWrapper.wrap("the quick brown fox", 9));
        assertEquals(List.of("a b c"), TextWrapper.wrap("  a \t b   c  ", 5));
        assertEquals(List.of(""), TextWrapper.wrap("", 3));
        assertEquals(List.of("ab", "", "cd"), TextWrapper.wrap("ab\n   \ncd", 3));
    }

    @Test
    void longWordsAreBrokenAtWidth() {
        assertEquals(List.of("abcd", "efgh", "ij k"), TextWrapper.wrap("abcdefghij k", 4));
        assertEquals(List.of("x", "abc", "def"), TextWrapper.wrap("x abcdef", 3));
        assertEquals(List.of("abc"), TextWrapper.wrap("abc", 3));
    }

    @Test
    void justifyGivesExtraSpacesToTheLeft() {
        assertEquals(List.of("a   bb  cc", "ddd"), TextWrapper.justify("a bb cc ddd", 10));
        assertEquals(List.of("one", "two three"), TextWrapper.justify("one\ntwo three", 10));
        assertEquals(List.of("abcdef", "gh  ij", "k"), TextWrapper.justify("abcdefgh ij k", 6));
    }

    @Test
    void truncate() {
        assertEquals("hello", TextWrapper.truncate("hello", 5, "..."));
        assertEquals("he...", TextWrapper.truncate("hello!", 5, "..."));
        assertEquals("...", TextWrapper.truncate("hello", 3, "..."));
        assertEquals("", TextWrapper.truncate("abc", 0, ""));
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("hello", 2, "..."));
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("a", -1, ""));
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate(null, 1, ""));
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.truncate("a", 1, null));
    }

    @Test
    void validation() {
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap(null, 3));
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.wrap("a", 0));
        assertThrows(IllegalArgumentException.class, () -> TextWrapper.justify("a", 0));
    }
}
