package edu.neu.testgen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

public class LruCacheTest {

    private LruCache<String, Integer> cache;
    private List<String> evictedKeys;
    private List<Integer> evictedValues;

    @BeforeEach
    void setUp() {
        evictedKeys = new ArrayList<>();
        evictedValues = new ArrayList<>();
        cache = new LruCache<>(3, (k, v) -> {
            evictedKeys.add(k);
            evictedValues.add(v);
        });
    }

    // --- construction ---

    @Test
    void constructorValidCapacity() {
        LruCache<String, Integer> c = new LruCache<>(1);
        assertEquals(1, c.capacity());
        assertEquals(0, c.size());
    }

    @Test
    void constructorInvalidCapacityThrows() {
        assertThrows(IllegalArgumentException.class, () -> new LruCache<>(0));
        assertThrows(IllegalArgumentException.class, () -> new LruCache<>(-1));
        assertThrows(IllegalArgumentException.class, () -> new LruCache<>(0, null));
    }

    @Test
    void constructorWithNullListenerIsAllowed() {
        LruCache<String, Integer> c = new LruCache<>(2, null);
        c.put("a", 1);
        c.put("b", 2);
        c.put("c", 3); // should evict without NPE
        assertEquals(2, c.size());
    }

    // --- null handling ---

    @Test
    void nullKeyThrowsNPE() {
        assertThrows(NullPointerException.class, () -> cache.get(null));
        assertThrows(NullPointerException.class, () -> cache.peek(null));
        assertThrows(NullPointerException.class, () -> cache.containsKey(null));
        assertThrows(NullPointerException.class, () -> cache.put(null, 1));
        assertThrows(NullPointerException.class, () -> cache.remove(null));
    }

    @Test
    void nullValueThrowsNPE() {
        assertThrows(NullPointerException.class, () -> cache.put("a", null));
    }

    @Test
    void nullKeyInPutWithNullValueStillNPE() {
        assertThrows(NullPointerException.class, () -> cache.put(null, null));
    }

    // --- basic put / get / size / capacity ---

    @Test
    void putAndGet() {
        assertNull(cache.put("a", 1));
        assertEquals(1, cache.size());
        assertEquals(1, cache.get("a"));
        assertEquals(1, cache.size());
    }

    @Test
    void putReturnsPreviousValue() {
        cache.put("a", 1);
        Integer prev = cache.put("a", 2);
        assertEquals(1, prev);
        assertEquals(2, cache.get("a"));
        assertEquals(1, cache.size());
        assertTrue(evictedKeys.isEmpty(), "replace must not call listener");
    }

    @Test
    void getAbsentReturnsNullAndCountsAsMiss() {
        assertNull(cache.get("missing"));
        assertEquals(0, cache.hits());
        assertEquals(1, cache.misses());
        assertEquals(0.0, cache.hitRate());
    }

    @Test
    void containsKeyAndPeekDoNotAffectStats() {
        cache.put("a", 1);
        assertTrue(cache.containsKey("a"));
        assertEquals(1, cache.peek("a"));
        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());
        assertFalse(cache.containsKey("b"));
        assertNull(cache.peek("b"));
        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());
    }

    @Test
    void removeReturnsValueAndDoesNotCallListener() {
        cache.put("a", 1);
        cache.put("b", 2);
        assertEquals(1, cache.remove("a"));
        assertEquals(1, cache.size());
        assertFalse(cache.containsKey("a"));
        assertTrue(evictedKeys.isEmpty());
        assertNull(cache.remove("nonexistent"));
    }

    // --- recency ---

    @Test
    void keysInOrderInitialInsertionOrder() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
    }

    @Test
    void getMakesMostRecent() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.get("a");
        assertEquals(List.of("b", "c", "a"), cache.keysInOrder());
    }

    @Test
    void putExistingMakesMostRecent() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.put("a", 10);
        assertEquals(List.of("b", "c", "a"), cache.keysInOrder());
        assertEquals(10, cache.get("a"));
    }

    @Test
    void peekDoesNotChangeRecency() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.peek("a");
        assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
    }

    @Test
    void containsKeyDoesNotChangeRecency() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.containsKey("a");
        assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
    }

    @Test
    void sizeAndKeysInOrderDoNotChangeRecency() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.get("a"); // order b,a -> then b,c,a after adding c
        cache.put("c", 3);
        List<String> before = cache.keysInOrder();
        cache.size();
        cache.keysInOrder();
        assertEquals(before, cache.keysInOrder());
    }

    // --- eviction ---

    @Test
    void evictionOnFullCache() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.put("d", 4); // evict a
        assertEquals(3, cache.size());
        assertFalse(cache.containsKey("a"));
        assertEquals(List.of("b", "c", "d"), cache.keysInOrder());
        assertEquals(List.of("a"), evictedKeys);
        assertEquals(List.of(1), evictedValues);
    }

    @Test
    void evictionRespectsRecency() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.get("a"); // b is LRU now
        cache.put("d", 4); // evict b
        assertFalse(cache.containsKey("b"));
        assertEquals(List.of("c", "a", "d"), cache.keysInOrder());
        assertEquals(List.of("b"), evictedKeys);
    }

    @Test
    void evictionListenerNotCalledForRemoveAndClear() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.remove("a");
        assertTrue(evictedKeys.isEmpty());
        cache.clear();
        assertTrue(evictedKeys.isEmpty());
        assertEquals(0, cache.size());
    }

    @Test
    void multipleEvictionsInOrder() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.put("d", 4);
        cache.put("e", 5);
        assertEquals(List.of("c", "d", "e"), cache.keysInOrder());
        assertEquals(List.of("a", "b"), evictedKeys);
    }

    @Test
    void capacityOneAlwaysEvicts() {
        LruCache<String, Integer> c1 = new LruCache<>(1, (k, v) -> evictedKeys.add(k));
        c1.put("a", 1);
        c1.put("b", 2);
        assertEquals(1, c1.size());
        assertFalse(c1.containsKey("a"));
        assertTrue(c1.containsKey("b"));
        assertEquals(List.of("a"), evictedKeys);
    }

    // --- resize ---

    @Test
    void resizeLargerAllowsMoreEntries() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.resize(5);
        assertEquals(5, cache.capacity());
        cache.put("d", 4);
        cache.put("e", 5);
        assertEquals(5, cache.size());
        assertTrue(evictedKeys.isEmpty());
    }

    @Test
    void resizeSmallerEvictsLRUAndCallsListener() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.get("b"); // order a,c,b
        cache.resize(2); // evict a
        assertEquals(2, cache.size());
        assertEquals(2, cache.capacity());
        assertFalse(cache.containsKey("a"));
        assertEquals(List.of("c", "b"), cache.keysInOrder());
        assertEquals(List.of("a"), evictedKeys);

        cache.resize(1); // evict c
        assertEquals(List.of("b"), cache.keysInOrder());
        assertEquals(List.of("a", "c"), evictedKeys);
    }

    @Test
    void resizeToSameCapacityNoEviction() {
        cache.put("a", 1);
        cache.resize(3);
        assertEquals(3, cache.capacity());
        assertEquals(1, cache.size());
        assertTrue(evictedKeys.isEmpty());
    }

    @Test
    void resizeInvalidThrows() {
        assertThrows(IllegalArgumentException.class, () -> cache.resize(0));
        assertThrows(IllegalArgumentException.class, () -> cache.resize(-5));
        assertEquals(3, cache.capacity()); // unchanged
    }

    @Test
    void resizeToSmallerThanZeroWithEmptyCache() {
        LruCache<String, Integer> c = new LruCache<>(5);
        c.resize(1);
        assertEquals(1, c.capacity());
        assertEquals(0, c.size());
    }

    // --- statistics ---

    @Test
    void hitsAndMissesCounting() {
        cache.put("a", 1);
        cache.get("a"); // hit
        cache.get("b"); // miss
        cache.get("a"); // hit
        assertEquals(2, cache.hits());
        assertEquals(1, cache.misses());
        assertEquals(2.0 / 3.0, cache.hitRate(), 1e-9);
    }

    @Test
    void hitRateZeroWhenNoGets() {
        assertEquals(0.0, cache.hitRate());
        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());
    }

    @Test
    void clearDoesNotResetStatistics() {
        cache.put("a", 1);
        cache.get("a");
        cache.get("b");
        cache.clear();
        assertEquals(1, cache.hits());
        assertEquals(1, cache.misses());
        assertEquals(0.5, cache.hitRate(), 1e-9);
        assertEquals(0, cache.size());
    }

    @Test
    void onlyGetCountsForStats() {
        cache.put("a", 1);
        cache.peek("a");
        cache.containsKey("a");
        cache.containsKey("missing");
        cache.peek("missing");
        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());
        cache.get("missing");
        assertEquals(1, cache.misses());
    }

    // --- keysInOrder contract ---

    @Test
    void keysInOrderIsUnmodifiable() {
        cache.put("a", 1);
        List<String> keys = cache.keysInOrder();
        assertThrows(UnsupportedOperationException.class, () -> keys.add("b"));
    }

    @Test
    void keysInOrderIsSnapshot() {
        cache.put("a", 1);
        cache.put("b", 2);
        List<String> snapshot = cache.keysInOrder();
        cache.put("c", 3);
        assertEquals(List.of("a", "b"), snapshot);
        assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
    }

    @Test
    void keysInOrderEmptyCache() {
        assertTrue(cache.keysInOrder().isEmpty());
    }

    @Test
    void keysInOrderAfterClearAndRemove() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.remove("a");
        assertEquals(List.of("b"), cache.keysInOrder());
        cache.clear();
        assertTrue(cache.keysInOrder().isEmpty());
    }

    // --- complex scenario ---

    @Test
    void interleavedOperationsScenario() {
        LruCache<Integer, String> c = new LruCache<>(3);
        c.put(1, "one");
        c.put(2, "two");
        c.put(3, "three");
        assertEquals("one", c.get(1)); // order 2,3,1
        c.put(4, "four"); // evict 2
        assertFalse(c.containsKey(2));
        assertEquals(List.of(3, 1, 4), c.keysInOrder());
        c.put(3, "THREE"); // replace, order 1,4,3
        assertEquals(List.of(1, 4, 3), c.keysInOrder());
        assertEquals(3, c.size());
        c.remove(1);
        assertEquals(List.of(4, 3), c.keysInOrder());
        c.clear();
        assertEquals(0, c.size());
        assertTrue(c.keysInOrder().isEmpty());
    }

    @Test
    void putAfterRemoveDoesNotEvictUnnecessarily() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.remove("a");
        cache.put("d", 4);
        assertEquals(3, cache.size());
        assertTrue(evictedKeys.isEmpty());
        assertEquals(List.of("b", "c", "d"), cache.keysInOrder());
    }
}
