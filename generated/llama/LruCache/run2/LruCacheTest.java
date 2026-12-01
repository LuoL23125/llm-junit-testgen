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
    private LruCache<String, Integer> cacheWithListener;

    @BeforeEach
    void setUp() {
        evictedKeys = new ArrayList<>();
        evictedValues = new ArrayList<>();
        cache = new LruCache<>(3);
        cacheWithListener = new LruCache<>(3, (k, v) -> {
            evictedKeys.add(k);
            evictedValues.add(v);
        });
    }

    // --- Construction ---

    @Test
    void constructorRejectsZeroCapacity() {
        assertThrows(IllegalArgumentException.class, () -> new LruCache<>(0));
    }

    @Test
    void constructorRejectsNegativeCapacity() {
        assertThrows(IllegalArgumentException.class, () -> new LruCache<>(-5));
    }

    @Test
    void constructorWithListenerRejectsInvalidCapacity() {
        assertThrows(IllegalArgumentException.class, () -> new LruCache<>(0, (k, v) -> {}));
    }

    @Test
    void constructorSingleArgCapacityOneIsAllowed() {
        LruCache<String, String> c = new LruCache<>(1);
        assertEquals(1, c.capacity());
        assertEquals(0, c.size());
    }

    // --- Null handling ---

    @Test
    void getNullKeyThrowsNpe() {
        assertThrows(NullPointerException.class, () -> cache.get(null));
    }

    @Test
    void peekNullKeyThrowsNpe() {
        assertThrows(NullPointerException.class, () -> cache.peek(null));
    }

    @Test
    void containsKeyNullThrowsNpe() {
        assertThrows(NullPointerException.class, () -> cache.containsKey(null));
    }

    @Test
    void putNullKeyThrowsNpe() {
        assertThrows(NullPointerException.class, () -> cache.put(null, 1));
    }

    @Test
    void putNullValueThrowsNpe() {
        assertThrows(NullPointerException.class, () -> cache.put("k", null));
    }

    @Test
    void removeNullKeyThrowsNpe() {
        assertThrows(NullPointerException.class, () -> cache.remove(null));
    }

    // --- Basic put / get / size ---

    @Test
    void putNewReturnsNullAndSizeIncreases() {
        assertNull(cache.put("a", 1));
        assertEquals(1, cache.size());
        assertTrue(cache.containsKey("a"));
        assertEquals(1, cache.get("a"));
    }

    @Test
    void putReplaceReturnsPreviousAndUpdatesValue() {
        cache.put("a", 1);
        Integer prev = cache.put("a", 2);
        assertEquals(1, prev);
        assertEquals(1, cache.size());
        assertEquals(2, cache.peek("a"));
    }

    @Test
    void getAbsentReturnsNull() {
        assertNull(cache.get("missing"));
    }

    @Test
    void peekReturnsValueWithoutAffectingStatsOrRecency() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        // order: a,b,c
        assertEquals(1, cache.peek("a"));
        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());
        // peek must not change order
        assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
        // get still should count
        assertEquals(1, cache.get("a"));
        assertEquals(1, cache.hits());
        // after get, a becomes MRU: b,c,a
        assertEquals(List.of("b", "c", "a"), cache.keysInOrder());
    }

    @Test
    void containsKeyDoesNotChangeRecencyOrStats() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        assertTrue(cache.containsKey("a"));
        assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());
    }

    @Test
    void sizeDoesNotChangeRecency() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.size();
        assertEquals(List.of("a", "b"), cache.keysInOrder());
    }

    @Test
    void keysInOrderDoesNotChangeRecency() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.keysInOrder();
        cache.keysInOrder();
        assertEquals(List.of("a", "b"), cache.keysInOrder());
    }

    // --- Recency rules ---

    @Test
    void getHitMovesToMostRecent() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.get("a");
        assertEquals(List.of("b", "c", "a"), cache.keysInOrder());
        cache.get("b");
        assertEquals(List.of("c", "a", "b"), cache.keysInOrder());
    }

    @Test
    void putNewMakesMostRecent() {
        cache.put("a", 1);
        cache.put("b", 2);
        assertEquals(List.of("a", "b"), cache.keysInOrder());
    }

    @Test
    void putReplaceMakesMostRecent() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        // a is LRU
        cache.put("a", 10);
        assertEquals(List.of("b", "c", "a"), cache.keysInOrder());
        assertEquals(10, cache.peek("a"));
    }

    // --- Eviction ---

    @Test
    void evictionRemovesLeastRecentlyUsed() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.put("d", 4); // evicts a
        assertEquals(3, cache.size());
        assertFalse(cache.containsKey("a"));
        assertTrue(cache.containsKey("b"));
        assertTrue(cache.containsKey("c"));
        assertTrue(cache.containsKey("d"));
        assertEquals(List.of("b", "c", "d"), cache.keysInOrder());
    }

    @Test
    void evictionListenerCalledOnPutWhenFull() {
        cacheWithListener.put("a", 1);
        cacheWithListener.put("b", 2);
        cacheWithListener.put("c", 3);
        cacheWithListener.put("d", 4);
        assertEquals(List.of("a"), evictedKeys);
        assertEquals(List.of(1), evictedValues);
    }

    @Test
    void evictionListenerNotCalledOnReplace() {
        cacheWithListener.put("a", 1);
        cacheWithListener.put("b", 2);
        cacheWithListener.put("c", 3);
        cacheWithListener.put("b", 20);
        assertTrue(evictedKeys.isEmpty());
        assertEquals(20, cacheWithListener.peek("b"));
    }

    @Test
    void evictionOrderAfterAccess() {
        cacheWithListener.put("a", 1);
        cacheWithListener.put("b", 2);
        cacheWithListener.put("c", 3);
        cacheWithListener.get("a"); // order b,c,a
        cacheWithListener.put("d", 4); // should evict b
        assertEquals(List.of("b"), evictedKeys);
        assertEquals(List.of("b", "c", "a", "d").subList(1, 4), cacheWithListener.keysInOrder());
        // Actually after eviction, expected order: c,a,d
        assertEquals(List.of("c", "a", "d"), cacheWithListener.keysInOrder());
    }

    @Test
    void removeDoesNotCallListener() {
        cacheWithListener.put("a", 1);
        cacheWithListener.put("b", 2);
        cacheWithListener.remove("a");
        assertTrue(evictedKeys.isEmpty());
        assertEquals(1, cacheWithListener.size());
        assertEquals(List.of("b"), cacheWithListener.keysInOrder());
    }

    @Test
    void clearDoesNotCallListener() {
        cacheWithListener.put("a", 1);
        cacheWithListener.put("b", 2);
        cacheWithListener.clear();
        assertTrue(evictedKeys.isEmpty());
        assertEquals(0, cacheWithListener.size());
        assertEquals(List.of(), cacheWithListener.keysInOrder());
    }

    @Test
    void removeAbsentReturnsNull() {
        assertNull(cache.remove("nope"));
        cache.put("a", 1);
        assertNull(cache.remove("nope"));
        assertEquals(1, cache.size());
    }

    @Test
    void removeReturnsValueAndUnlinks() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        Integer v = cache.remove("b");
        assertEquals(2, v);
        assertEquals(2, cache.size());
        assertEquals(List.of("a", "c"), cache.keysInOrder());
        assertNull(cache.peek("b"));
        assertNull(cache.get("b")); // this get is a miss
    }

    @Test
    void capacityOneEvictionRepeatedly() {
        LruCache<String, Integer> c1 = new LruCache<>(1, (k, v) -> {
            evictedKeys.add(k);
            evictedValues.add(v);
        });
        c1.put("a", 1);
        c1.put("b", 2);
        assertEquals(List.of("a"), evictedKeys);
        assertEquals(List.of("b"), c1.keysInOrder());
        c1.put("c", 3);
        assertEquals(List.of("a", "b"), evictedKeys);
        assertEquals(1, c1.size());
    }

    // --- Resize ---

    @Test
    void resizeRejectsInvalid() {
        assertThrows(IllegalArgumentException.class, () -> cache.resize(0));
        assertThrows(IllegalArgumentException.class, () -> cache.resize(-1));
    }

    @Test
    void resizeLargerDoesNotEvict() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.resize(5);
        assertEquals(3, cache.size());
        assertEquals(5, cache.capacity());
        assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
        cache.put("d", 4);
        cache.put("e", 5);
        assertEquals(5, cache.size());
    }

    @Test
    void resizeSmallerEvictsLruAndCallsListener() {
        cacheWithListener.put("a", 1);
        cacheWithListener.put("b", 2);
        cacheWithListener.put("c", 3);
        cacheWithListener.get("a"); // order b,c,a
        cacheWithListener.resize(2); // should evict b
        assertEquals(2, cacheWithListener.size());
        assertEquals(2, cacheWithListener.capacity());
        assertEquals(List.of("b"), evictedKeys);
        assertEquals(List.of("c", "a"), cacheWithListener.keysInOrder());

        cacheWithListener.resize(1); // should evict c
        assertEquals(List.of("b", "c"), evictedKeys);
        assertEquals(List.of("a"), cacheWithListener.keysInOrder());
    }

    @Test
    void resizeToSameCapacityDoesNothing() {
        cacheWithListener.put("a", 1);
        cacheWithListener.put("b", 2);
        cacheWithListener.resize(3);
        assertTrue(evictedKeys.isEmpty());
        assertEquals(2, cacheWithListener.size());
    }

    // --- Clear and stats ---

    @Test
    void clearRemovesAllAndKeepsStats() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.get("a"); // hit
        cache.get("x"); // miss
        cache.clear();
        assertEquals(0, cache.size());
        assertEquals(List.of(), cache.keysInOrder());
        assertEquals(1, cache.hits());
        assertEquals(1, cache.misses());
        assertNull(cache.peek("a"));
        // after clear, can put again
        cache.put("c", 3);
        assertEquals(1, cache.size());
        assertEquals(List.of("c"), cache.keysInOrder());
    }

    @Test
    void hitsMissesAndHitRate() {
        assertEquals(0.0, cache.hitRate());
        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());

        cache.put("a", 1);
        cache.get("a"); // hit
        assertEquals(1, cache.hits());
        assertEquals(0, cache.misses());
        assertEquals(1.0, cache.hitRate(), 1e-9);

        cache.get("b"); // miss
        assertEquals(1, cache.hits());
        assertEquals(1, cache.misses());
        assertEquals(0.5, cache.hitRate(), 1e-9);

        cache.get("a"); // hit again
        assertEquals(2, cache.hits());
        assertEquals(1, cache.misses());
        assertEquals(2.0 / 3.0, cache.hitRate(), 1e-9);
    }

    @Test
    void onlyGetCountsForStats() {
        cache.put("a", 1);
        cache.peek("a");
        cache.containsKey("a");
        cache.size();
        cache.keysInOrder();
        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());
        assertEquals(0.0, cache.hitRate());

        cache.peek("missing");
        cache.containsKey("missing");
        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());
    }

    // --- keysInOrder immutability ---

    @Test
    void keysInOrderIsUnmodifiableSnapshot() {
        cache.put("a", 1);
        cache.put("b", 2);
        List<String> snapshot = cache.keysInOrder();
        assertThrows(UnsupportedOperationException.class, () -> snapshot.add("c"));
        assertThrows(UnsupportedOperationException.class, () -> snapshot.remove(0));

        // snapshot must not change after further puts
        cache.put("c", 3);
        assertEquals(2, snapshot.size());
        assertEquals(List.of("a", "b"), snapshot);
        assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
    }

    @Test
    void keysInOrderEmptyCache() {
        assertEquals(List.of(), cache.keysInOrder());
    }

    @Test
    void nullEvictionListenerIsAllowed() {
        LruCache<String, Integer> c = new LruCache<>(2, null);
        c.put("a", 1);
        c.put("b", 2);
        c.put("c", 3); // should evict without NPE
        assertEquals(2, c.size());
        assertFalse(c.containsKey("a"));
    }

    @Test
    void listenerReceivesCorrectValueAfterReplaceBeforeEviction() {
        cacheWithListener.put("a", 1);
        cacheWithListener.put("b", 2);
        cacheWithListener.put("c", 3);
        cacheWithListener.put("a", 10); // update a, order b,c,a
        evictedKeys.clear();
        evictedValues.clear();
        cacheWithListener.put("d", 4); // evicts b with value 2
        assertEquals(List.of("b"), evictedKeys);
        assertEquals(List.of(2), evictedValues);
    }
}
