package edu.neu.testgen;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class LruCacheTest {

    private LruCache<String, Integer> cache;

    @BeforeEach
    void setUp() {
        cache = new LruCache<>(3);
    }

    // ---------- Construction ----------

    @Test
    void constructorWithValidCapacity() {
        LruCache<String, Integer> c = new LruCache<>(1);
        assertEquals(1, c.capacity());
        assertEquals(0, c.size());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -100, Integer.MIN_VALUE})
    void constructorWithInvalidCapacityThrows(int capacity) {
        assertThrows(IllegalArgumentException.class, () -> new LruCache<>(capacity));
    }

    @Test
    void constructorWithListenerValidCapacity() {
        LruCache<String, Integer> c = new LruCache<>(2, (k, v) -> {});
        assertEquals(2, c.capacity());
    }

    @Test
    void constructorWithListenerInvalidCapacityThrows() {
        assertThrows(IllegalArgumentException.class, () -> new LruCache<>(0, (k, v) -> {}));
    }

    // ---------- put / get normal behavior ----------

    @Test
    void putNewKeyReturnsNull() {
        assertNull(cache.put("a", 1));
    }

    @Test
    void putExistingKeyReturnsPreviousValue() {
        cache.put("a", 1);
        assertEquals(1, cache.put("a", 2));
        assertEquals(2, cache.get("a"));
    }

    @Test
    void getReturnsValueForPresentKey() {
        cache.put("a", 1);
        assertEquals(1, cache.get("a"));
    }

    @Test
    void getReturnsNullForAbsentKey() {
        assertNull(cache.get("missing"));
    }

    @Test
    void putIncreasesSize() {
        cache.put("a", 1);
        cache.put("b", 2);
        assertEquals(2, cache.size());
    }

    @Test
    void putExistingKeyDoesNotChangeSize() {
        cache.put("a", 1);
        cache.put("a", 2);
        assertEquals(1, cache.size());
    }

    // ---------- Null handling ----------

    @Test
    void getNullKeyThrows() {
        assertThrows(NullPointerException.class, () -> cache.get(null));
    }

    @Test
    void peekNullKeyThrows() {
        assertThrows(NullPointerException.class, () -> cache.peek(null));
    }

    @Test
    void containsKeyNullKeyThrows() {
        assertThrows(NullPointerException.class, () -> cache.containsKey(null));
    }

    @Test
    void putNullKeyThrows() {
        assertThrows(NullPointerException.class, () -> cache.put(null, 1));
    }

    @Test
    void putNullValueThrows() {
        assertThrows(NullPointerException.class, () -> cache.put("a", null));
    }

    @Test
    void removeNullKeyThrows() {
        assertThrows(NullPointerException.class, () -> cache.remove(null));
    }

    // ---------- peek / containsKey ----------

    @Test
    void peekReturnsValueWithoutTouchingRecency() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        // order LRU->MRU: a, b, c
        assertEquals(1, cache.peek("a"));
        // still a, b, c
        assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
    }

    @Test
    void peekReturnsNullForAbsentKey() {
        assertNull(cache.peek("missing"));
    }

    @Test
    void containsKeyTrueWhenPresent() {
        cache.put("a", 1);
        assertTrue(cache.containsKey("a"));
    }

    @Test
    void containsKeyFalseWhenAbsent() {
        assertFalse(cache.containsKey("a"));
    }

    @Test
    void containsKeyDoesNotAffectRecency() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        assertTrue(cache.containsKey("a"));
        assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
    }

    // ---------- Recency ----------

    @Test
    void getMakesEntryMostRecentlyUsed() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.get("a");
        assertEquals(List.of("b", "c", "a"), cache.keysInOrder());
    }

    @Test
    void putNewKeyMakesItMostRecentlyUsed() {
        cache.put("a", 1);
        cache.put("b", 2);
        assertEquals(List.of("a", "b"), cache.keysInOrder());
    }

    @Test
    void putExistingKeyMakesItMostRecentlyUsed() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.put("a", 10);
        assertEquals(List.of("b", "c", "a"), cache.keysInOrder());
    }

    // ---------- Eviction ----------

    @Test
    void putEvictsLeastRecentlyUsedWhenFull() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.put("d", 4);
        assertFalse(cache.containsKey("a"));
        assertEquals(3, cache.size());
    }

    @Test
    void getProtectsFromEviction() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.get("a");
        cache.put("d", 4);
        assertTrue(cache.containsKey("a"));
        assertFalse(cache.containsKey("b"));
    }

    @Test
    void evictionListenerCalledOnEviction() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> c = new LruCache<>(2, (k, v) -> evicted.add(k + "=" + v));
        c.put("a", 1);
        c.put("b", 2);
        c.put("c", 3);
        assertEquals(List.of("a=1"), evicted);
    }

    @Test
    void evictionListenerNotCalledOnReplace() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> c = new LruCache<>(2, (k, v) -> evicted.add(k));
        c.put("a", 1);
        c.put("a", 2);
        assertTrue(evicted.isEmpty());
    }

    @Test
    void evictionListenerNotCalledOnRemove() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> c = new LruCache<>(2, (k, v) -> evicted.add(k));
        c.put("a", 1);
        c.remove("a");
        assertTrue(evicted.isEmpty());
    }

    @Test
    void evictionListenerNotCalledOnClear() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> c = new LruCache<>(2, (k, v) -> evicted.add(k));
        c.put("a", 1);
        c.put("b", 2);
        c.clear();
        assertTrue(evicted.isEmpty());
    }

    @Test
    void noListenerDoesNotThrow() {
        LruCache<String, Integer> c = new LruCache<>(1);
        c.put("a", 1);
        assertDoesNotThrow(() -> c.put("b", 2));
    }

    // ---------- remove ----------

    @Test
    void removeReturnsValueAndRemoves() {
        cache.put("a", 1);
        assertEquals(1, cache.remove("a"));
        assertEquals(0, cache.size());
        assertFalse(cache.containsKey("a"));
    }

    @Test
    void removeAbsentReturnsNull() {
        assertNull(cache.remove("missing"));
    }

    @Test
    void removeDoesNotAffectStats() {
        cache.put("a", 1);
        cache.get("a");
        cache.remove("a");
        assertEquals(1, cache.hits());
        assertEquals(0, cache.misses());
    }

    // ---------- resize ----------

    @Test
    void resizeGrowKeepsEntries() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.resize(5);
        assertEquals(5, cache.capacity());
        assertEquals(2, cache.size());
        assertTrue(cache.containsKey("a"));
        assertTrue(cache.containsKey("b"));
    }

    @Test
    void resizeShrinkEvictsLru() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.resize(2);
        assertEquals(2, cache.capacity());
        assertEquals(2, cache.size());
        assertFalse(cache.containsKey("a"));
        assertEquals(List.of("b", "c"), cache.keysInOrder());
    }

    @Test
    void resizeShrinkCallsListener() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> c = new LruCache<>(3, (k, v) -> evicted.add(k));
        c.put("a", 1);
        c.put("b", 2);
        c.put("c", 3);
        c.resize(1);
        assertEquals(List.of("a", "b"), evicted);
        assertEquals(List.of("c"), c.keysInOrder());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
    void resizeInvalidThrows(int newCapacity) {
        assertThrows(IllegalArgumentException.class, () -> cache.resize(newCapacity));
    }

    @Test
    void resizeToSameCapacityKeepsEntries() {
        cache.put("a", 1);
        cache.resize(3);
        assertEquals(3, cache.capacity());
        assertEquals(1, cache.size());
    }

    // ---------- clear ----------

    @Test
    void clearRemovesAllEntries() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.clear();
        assertEquals(0, cache.size());
        assertFalse(cache.containsKey("a"));
    }

    @Test
    void clearKeepsStats() {
        cache.put("a", 1);
        cache.get("a");
        cache.get("missing");
        cache.clear();
        assertEquals(1, cache.hits());
        assertEquals(1, cache.misses());
    }

    @Test
    void clearAllowsReuse() {
        cache.put("a", 1);
        cache.clear();
        cache.put("b", 2);
        assertEquals(1, cache.size());
        assertEquals(2, cache.get("b"));
    }

    // ---------- stats ----------

    @Test
    void hitRateZeroWhenNoGets() {
        assertEquals(0.0, cache.hitRate());
    }

    @Test
    void hitRateCalculatedCorrectly() {
        cache.put("a", 1);
        cache.get("a");
        cache.get("b");
        assertEquals(1, cache.hits());
        assertEquals(1, cache.misses());
        assertEquals(0.5, cache.hitRate());
    }

    @Test
    void missesCountedForAbsentKeys() {
        cache.get("x");
        cache.get("y");
        assertEquals(2, cache.misses());
        assertEquals(0, cache.hits());
    }

    @Test
    void peekDoesNotCountAsHitOrMiss() {
        cache.put("a", 1);
        cache.peek("a");
        cache.peek("missing");
        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());
    }

    // ---------- keysInOrder ----------

    @Test
    void keysInOrderEmpty() {
        assertTrue(cache.keysInOrder().isEmpty());
    }

    @Test
    void keysInOrderLruToMru() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
    }

    @Test
    void keysInOrderIsUnmodifiable() {
        cache.put("a", 1);
        List<String> keys = cache.keysInOrder();
        assertThrows(UnsupportedOperationException.class, () -> keys.add("b"));
    }

    @Test
    void keysInOrderIsSnapshot() {
        cache.put("a", 1);
        List<String> keys = cache.keysInOrder();
        cache.put("b", 2);
        assertEquals(List.of("a"), keys);
    }

    // ---------- capacity ----------

    @Test
    void capacityReturnsConfiguredValue() {
        assertEquals(3, cache.capacity());
    }

    @Test
    void capacityChangesAfterResize() {
        cache.resize(10);
        assertEquals(10, cache.capacity());
    }

    // ---------- sequence ----------

    @Test
    void complexSequenceRespectsLru() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.get("a");             // order: b, c, a
        cache.put("d", 4);          // evict b -> c, a, d
        cache.get("c");             // order: a, d, c
        cache.put("e", 5);          // evict a -> d, c, e
        assertEquals(List.of("d", "c", "e"), cache.keysInOrder());
        assertFalse(cache.containsKey("a"));
        assertFalse(cache.containsKey("b"));
    }

    @Test
    void evictThenReinsertSameKey() {
        LruCache<String, Integer> c = new LruCache<>(1);
        c.put("a", 1);
        c.put("b", 2);
        assertNull(c.get("a"));
        c.put("a", 3);
        assertEquals(3, c.get("a"));
        assertFalse(c.containsKey("b"));
    }

    @Test
    void singleEntryCacheEvictsOnEveryNewKey() {
        LruCache<String, Integer> c = new LruCache<>(1);
        c.put("a", 1);
        c.put("b", 2);
        assertFalse(c.containsKey("a"));
        assertTrue(c.containsKey("b"));
        assertEquals(1, c.size());
    }
}
