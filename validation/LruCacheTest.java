package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

// Validation suite (not an experimental baseline).
class LruCacheTest {

    @Test
    void evictsLeastRecentlyUsedAndNotifies() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> c = new LruCache<>(2, (k, v) -> evicted.add(k + "=" + v));
        c.put("a", 1);
        c.put("b", 2);
        assertEquals(1, c.get("a"));
        c.put("c", 3);
        assertEquals(List.of("b=2"), evicted);
        assertEquals(List.of("a", "c"), c.keysInOrder());
    }

    @Test
    void containsKeyAndPeekDoNotRefresh() {
        LruCache<String, Integer> c = new LruCache<>(2);
        c.put("a", 1);
        c.put("b", 2);
        assertTrue(c.containsKey("a"));
        assertEquals(1, c.peek("a"));
        c.put("c", 3);
        assertFalse(c.containsKey("a"));
        assertNull(c.peek("zz"));
        assertEquals(0, c.hits() + c.misses());
    }

    @Test
    void replacingRefreshesRecencyWithoutNotifying() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> c = new LruCache<>(2, (k, v) -> evicted.add(k));
        c.put("a", 1);
        c.put("b", 2);
        assertEquals(1, c.put("a", 10));
        c.put("c", 3);
        assertEquals(List.of("b"), evicted);
        assertEquals(10, c.get("a"));
    }

    @Test
    void resizeShrinksExactly() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> c = new LruCache<>(3, (k, v) -> evicted.add(k));
        c.put("a", 1);
        c.put("b", 2);
        c.put("c", 3);
        c.resize(2);
        assertEquals(List.of("a"), evicted);
        assertEquals(2, c.size());
        assertEquals(2, c.capacity());
        c.resize(5);
        assertEquals(2, c.size());
        assertThrows(IllegalArgumentException.class, () -> c.resize(0));
    }

    @Test
    void statsAndClear() {
        LruCache<String, Integer> c = new LruCache<>(1);
        assertEquals(0.0, c.hitRate());
        c.put("a", 1);
        c.get("a");
        c.get("b");
        c.get("a");
        assertEquals(2, c.hits());
        assertEquals(1, c.misses());
        assertEquals(2.0 / 3, c.hitRate(), 1e-12);
        c.clear();
        assertEquals(0, c.size());
        assertEquals(2, c.hits());
        c.put("x", 9);
        assertEquals(List.of("x"), c.keysInOrder());
    }

    @Test
    void removeAndValidation() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> c = new LruCache<>(2, (k, v) -> evicted.add(k));
        c.put("a", 1);
        assertEquals(1, c.remove("a"));
        assertNull(c.remove("a"));
        assertTrue(evicted.isEmpty());
        assertThrows(IllegalArgumentException.class, () -> new LruCache<String, Integer>(0));
        assertThrows(NullPointerException.class, () -> c.put(null, 1));
        assertThrows(NullPointerException.class, () -> c.put("k", null));
        assertThrows(NullPointerException.class, () -> c.get(null));
        assertThrows(UnsupportedOperationException.class, () -> c.keysInOrder().add("z"));
    }

    @Test
    void worksWithoutListenerAtCapacityOne() {
        LruCache<Integer, String> c = new LruCache<>(1);
        c.put(1, "x");
        c.put(2, "y");
        assertNull(c.get(1));
        assertEquals("y", c.get(2));
    }
}
