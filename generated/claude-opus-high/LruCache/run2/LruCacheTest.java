package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LruCacheTest {

    private static final double EPS = 1e-9;

    private List<Map.Entry<String, Integer>> evicted;
    private LruCache<String, Integer> cache;

    @BeforeEach
    void setUp() {
        evicted = new ArrayList<>();
        cache = new LruCache<>(3, (k, v) -> evicted.add(Map.entry(k, v)));
    }

    private void fillABC() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
    }

    // ------------------------------------------------------------------
    // Construction
    // ------------------------------------------------------------------

    @Test
    @DisplayName("New cache is empty with zeroed statistics")
    void newCacheIsEmpty() {
        assertEquals(0, cache.size());
        assertEquals(3, cache.capacity());
        assertEquals(List.of(), cache.keysInOrder());
        assertEquals(0L, cache.hits());
        assertEquals(0L, cache.misses());
        assertEquals(0.0, cache.hitRate(), EPS);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 10, 1000})
    void validCapacitiesAreAccepted(int capacity) {
        assertEquals(capacity, new LruCache<String, Integer>(capacity).capacity());
        assertEquals(capacity, new LruCache<String, Integer>(capacity, null).capacity());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -100, Integer.MIN_VALUE})
    void invalidCapacitiesAreRejected(int capacity) {
        IllegalArgumentException e1 = assertThrows(IllegalArgumentException.class,
                () -> new LruCache<String, Integer>(capacity));
        assertTrue(e1.getMessage().contains(String.valueOf(capacity)));
        assertThrows(IllegalArgumentException.class,
                () -> new LruCache<String, Integer>(capacity, (k, v) -> { }));
    }

    @Test
    void cacheWithoutListenerEvictsWithoutError() {
        LruCache<String, Integer> noListener = new LruCache<>(2);
        noListener.put("a", 1);
        noListener.put("b", 2);
        assertDoesNotThrow(() -> noListener.put("c", 3));
        assertEquals(List.of("b", "c"), noListener.keysInOrder());
        assertDoesNotThrow(() -> noListener.resize(1));
        assertEquals(List.of("c"), noListener.keysInOrder());
    }

    @Test
    void explicitNullListenerEvictsWithoutError() {
        LruCache<String, Integer> nullListener = new LruCache<>(1, null);
        nullListener.put("a", 1);
        assertDoesNotThrow(() -> nullListener.put("b", 2));
        assertEquals(List.of("b"), nullListener.keysInOrder());
    }

    // ------------------------------------------------------------------
    // put / get
    // ------------------------------------------------------------------

    @Test
    void putNewKeyReturnsNullAndStoresValue() {
        assertNull(cache.put("a", 1));
        assertEquals(1, cache.size());
        assertEquals(1, cache.get("a"));
        assertTrue(cache.containsKey("a"));
    }

    @Test
    void putExistingKeyReturnsPreviousValueAndReplaces() {
        cache.put("a", 1);
        assertEquals(1, cache.put("a", 42));
        assertEquals(1, cache.size());
        assertEquals(42, cache.peek("a"));
        assertTrue(evicted.isEmpty());
    }

    @Test
    void putExistingKeyMakesItMostRecentlyUsed() {
        fillABC();
        cache.put("a", 10);
        assertEquals(List.of("b", "c", "a"), cache.keysInOrder());
        cache.put("d", 4);
        assertEquals(List.of(Map.entry("b", 2)), evicted);
        assertEquals(List.of("c", "a", "d"), cache.keysInOrder());
    }

    @Test
    void replacingInFullCacheDoesNotEvict() {
        fillABC();
        assertEquals(2, cache.put("b", 20));
        assertTrue(evicted.isEmpty());
        assertEquals(3, cache.size());
        assertEquals(List.of("a", "c", "b"), cache.keysInOrder());
    }

    @Test
    void putIntoFullCacheEvictsLeastRecentlyUsed() {
        fillABC();
        assertNull(cache.put("d", 4));
        assertEquals(List.of(Map.entry("a", 1)), evicted);
        assertEquals(3, cache.size());
        assertEquals(List.of("b", "c", "d"), cache.keysInOrder());
        assertFalse(cache.containsKey("a"));
        assertNull(cache.peek("a"));
    }

    @Test
    void successiveEvictionsFollowRecencyOrder() {
        fillABC();
        cache.put("d", 4);
        cache.put("e", 5);
        cache.put("f", 6);
        assertEquals(List.of(Map.entry("a", 1), Map.entry("b", 2), Map.entry("c", 3)), evicted);
        assertEquals(List.of("d", "e", "f"), cache.keysInOrder());
    }

    @Test
    void evictionListenerReceivesCurrentValue() {
        cache.put("a", 1);
        cache.put("a", 100);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.put("d", 4);
        assertEquals(List.of(Map.entry("a", 100)), evicted);
    }

    @Test
    void getHitReturnsValueAndMakesEntryMostRecent() {
        fillABC();
        assertEquals(1, cache.get("a"));
        assertEquals(List.of("b", "c", "a"), cache.keysInOrder());
        cache.put("d", 4);
        assertEquals(List.of(Map.entry("b", 2)), evicted);
        assertTrue(cache.containsKey("a"));
    }

    @Test
    void getOnMostRecentKeepsOrder() {
        fillABC();
        assertEquals(3, cache.get("c"));
        assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
    }

    @Test
    void getMissReturnsNullAndDoesNotChangeOrder() {
        fillABC();
        assertNull(cache.get("zzz"));
        assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
        assertEquals(3, cache.size());
    }

    @Test
    void getAfterEvictionIsMiss() {
        fillABC();
        cache.put("d", 4);
        assertNull(cache.get("a"));
        assertEquals(1L, cache.misses());
        assertEquals(0L, cache.hits());
    }

    @Test
    void capacityOneCacheKeepsOnlyLatest() {
        LruCache<String, Integer> one = new LruCache<>(1, (k, v) -> evicted.add(Map.entry(k, v)));
        one.put("a", 1);
        one.put("b", 2);
        assertEquals(List.of(Map.entry("a", 1)), evicted);
        assertEquals(List.of("b"), one.keysInOrder());
        assertEquals(2, one.put("b", 3));
        assertEquals(1, evicted.size());
        assertEquals(3, one.get("b"));
        assertEquals(1, one.size());
    }

    @Test
    void manyInsertionsKeepLastEntries() {
        List<Integer> evictedKeys = new ArrayList<>();
        LruCache<Integer, Integer> c = new LruCache<>(3, (k, v) -> evictedKeys.add(k));
        for (int i = 0; i < 100; i++) {
            c.put(i, i * 10);
        }
        assertEquals(3, c.size());
        assertEquals(List.of(97, 98, 99), c.keysInOrder());
        assertEquals(97, evictedKeys.size());
        for (int i = 0; i < 97; i++) {
            assertEquals(i, evictedKeys.get(i));
        }
        assertEquals(990, c.peek(99));
    }

    // ------------------------------------------------------------------
    // peek / containsKey
    // ------------------------------------------------------------------

    @Test
    void peekDoesNotChangeRecencyOrStatistics() {
        fillABC();
        assertEquals(1, cache.peek("a"));
        assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
        assertEquals(0L, cache.hits());
        assertEquals(0L, cache.misses());
        cache.put("d", 4);
        assertEquals(List.of(Map.entry("a", 1)), evicted);
    }

    @Test
    void peekAbsentReturnsNullWithoutCountingMiss() {
        assertNull(cache.peek("missing"));
        assertEquals(0L, cache.misses());
        assertEquals(0.0, cache.hitRate(), EPS);
    }

    @Test
    void containsKeyDoesNotChangeRecencyOrStatistics() {
        fillABC();
        assertTrue(cache.containsKey("a"));
        assertFalse(cache.containsKey("x"));
        assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
        assertEquals(0L, cache.hits());
        assertEquals(0L, cache.misses());
        cache.put("d", 4);
        assertEquals(List.of(Map.entry("a", 1)), evicted);
    }

    // ------------------------------------------------------------------
    // remove
    // ------------------------------------------------------------------

    @Test
    void removePresentKeyReturnsValueWithoutListener() {
        fillABC();
        assertEquals(2, cache.remove("b"));
        assertEquals(2, cache.size());
        assertFalse(cache.containsKey("b"));
        assertEquals(List.of("a", "c"), cache.keysInOrder());
        assertTrue(evicted.isEmpty());
    }

    @Test
    void removeAbsentKeyReturnsNull() {
        fillABC();
        assertNull(cache.remove("x"));
        assertEquals(3, cache.size());
        assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
    }

    @Test
    void removeLeastAndMostRecentEntries() {
        fillABC();
        assertEquals(1, cache.remove("a"));
        assertEquals(List.of("b", "c"), cache.keysInOrder());
        assertEquals(3, cache.remove("c"));
        assertEquals(List.of("b"), cache.keysInOrder());
        assertEquals(2, cache.remove("b"));
        assertEquals(List.of(), cache.keysInOrder());
        assertEquals(0, cache.size());
        assertTrue(evicted.isEmpty());
    }

    @Test
    void removeFreesSlotSoNextPutDoesNotEvict() {
        fillABC();
        cache.remove("b");
        cache.put("d", 4);
        assertTrue(evicted.isEmpty());
        assertEquals(List.of("a", "c", "d"), cache.keysInOrder());
    }

    @Test
    void removedKeyCanBeReinsertedAsMostRecent() {
        fillABC();
        cache.remove("a");
        assertNull(cache.put("a", 7));
        assertEquals(List.of("b", "c", "a"), cache.keysInOrder());
        assertEquals(7, cache.peek("a"));
    }

    // ------------------------------------------------------------------
    // Statistics
    // ------------------------------------------------------------------

    @Test
    void hitsMissesAndHitRateAreTracked() {
        cache.put("a", 1);
        cache.get("a");
        cache.get("a");
        cache.get("a");
        cache.get("z");
        assertEquals(3L, cache.hits());
        assertEquals(1L, cache.misses());
        assertEquals(0.75, cache.hitRate(), EPS);
    }

    @Test
    void hitRateIsZeroWhenOnlyMisses() {
        cache.get("x");
        cache.get("y");
        assertEquals(0L, cache.hits());
        assertEquals(2L, cache.misses());
        assertEquals(0.0, cache.hitRate(), EPS);
    }

    @Test
    void hitRateIsOneWhenOnlyHits() {
        cache.put("a", 1);
        cache.get("a");
        cache.get("a");
        assertEquals(1.0, cache.hitRate(), EPS);
    }

    @Test
    void nonGetOperationsDoNotAffectStatistics() {
        fillABC();
        cache.put("a", 5);
        cache.put("d", 4);
        cache.peek("b");
        cache.peek("nope");
        cache.containsKey("c");
        cache.containsKey("nope");
        cache.remove("c");
        cache.remove("nope");
        cache.keysInOrder();
        cache.size();
        cache.resize(1);
        assertEquals(0L, cache.hits());
        assertEquals(0L, cache.misses());
        assertEquals(0.0, cache.hitRate(), EPS);
    }

    // ------------------------------------------------------------------
    // clear
    // ------------------------------------------------------------------

    @Test
    void clearRemovesEntriesKeepsStatsAndSkipsListener() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.get("a");
        cache.get("x");
        cache.clear();

        assertEquals(0, cache.size());
        assertEquals(3, cache.capacity());
        assertEquals(List.of(), cache.keysInOrder());
        assertTrue(evicted.isEmpty());
        assertEquals(1L, cache.hits());
        assertEquals(1L, cache.misses());
        assertEquals(0.5, cache.hitRate(), EPS);

        assertNull(cache.get("a"));
        assertEquals(2L, cache.misses());
    }

    @Test
    void cacheIsUsableAfterClear() {
        fillABC();
        cache.clear();
        cache.put("c", 30);
        cache.put("d", 4);
        cache.put("e", 5);
        assertTrue(evicted.isEmpty());
        cache.put("f", 6);
        assertEquals(List.of(Map.entry("c", 30)), evicted);
        assertEquals(List.of("d", "e", "f"), cache.keysInOrder());
    }

    @Test
    void clearOnEmptyCacheIsHarmless() {
        assertDoesNotThrow(() -> cache.clear());
        assertEquals(0, cache.size());
    }

    // ------------------------------------------------------------------
    // resize
    // ------------------------------------------------------------------

    @Test
    void resizeShrinkEvictsLeastRecentlyUsedInOrder() {
        fillABC();
        cache.get("a");
        cache.resize(1);
        assertEquals(1, cache.capacity());
        assertEquals(List.of(Map.entry("b", 2), Map.entry("c", 3)), evicted);
        assertEquals(List.of("a"), cache.keysInOrder());
        assertEquals(1, cache.size());
    }

    @Test
    void resizeGrowAllowsMoreEntriesWithoutEviction() {
        fillABC();
        cache.resize(5);
        assertEquals(5, cache.capacity());
        assertTrue(evicted.isEmpty());
        cache.put("d", 4);
        cache.put("e", 5);
        assertEquals(5, cache.size());
        assertTrue(evicted.isEmpty());
        cache.put("f", 6);
        assertEquals(List.of(Map.entry("a", 1)), evicted);
    }

    @Test
    void resizeToCurrentSizeDoesNotEvict() {
        fillABC();
        cache.resize(3);
        assertTrue(evicted.isEmpty());
        assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
    }

    @Test
    void resizeShrinkAboveSizeDoesNotEvict() {
        LruCache<String, Integer> big = new LruCache<>(10, (k, v) -> evicted.add(Map.entry(k, v)));
        big.put("a", 1);
        big.put("b", 2);
        big.resize(2);
        assertEquals(2, big.capacity());
        assertTrue(evicted.isEmpty());
        big.put("c", 3);
        assertEquals(List.of(Map.entry("a", 1)), evicted);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
    void resizeWithInvalidCapacityThrowsAndLeavesCacheUnchanged(int newCapacity) {
        fillABC();
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> cache.resize(newCapacity));
        assertTrue(e.getMessage().contains(String.valueOf(newCapacity)));
        assertEquals(3, cache.capacity());
        assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
        assertTrue(evicted.isEmpty());
    }

    // ------------------------------------------------------------------
    // keysInOrder
    // ------------------------------------------------------------------

    @Test
    void keysInOrderIsUnmodifiable() {
        fillABC();
        List<String> keys = cache.keysInOrder();
        assertThrows(UnsupportedOperationException.class, () -> keys.add("x"));
        assertThrows(UnsupportedOperationException.class, () -> keys.remove(0));
        assertThrows(UnsupportedOperationException.class, () -> cache.keysInOrder().clear());
    }

    @Test
    void keysInOrderOnEmptyCacheIsUnmodifiable() {
        List<String> keys = cache.keysInOrder();
        assertTrue(keys.isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> keys.add("x"));
    }

    @Test
    void keysInOrderIsASnapshot() {
        cache.put("a", 1);
        cache.put("b", 2);
        List<String> snapshot = cache.keysInOrder();
        cache.put("c", 3);
        cache.get("a");
        cache.remove("b");
        assertEquals(List.of("a", "b"), snapshot);
        assertEquals(List.of("c", "a"), cache.keysInOrder());
    }

    // ------------------------------------------------------------------
    // Null handling
    // ------------------------------------------------------------------

    @Test
    void nullKeysAreRejected() {
        assertThrows(NullPointerException.class, () -> cache.get(null));
        assertThrows(NullPointerException.class, () -> cache.peek(null));
        assertThrows(NullPointerException.class, () -> cache.containsKey(null));
        assertThrows(NullPointerException.class, () -> cache.put(null, 1));
        assertThrows(NullPointerException.class, () -> cache.remove(null));
        assertEquals(0, cache.size());
    }

    @Test
    void getWithNullKeyDoesNotCountAsMiss() {
        assertThrows(NullPointerException.class, () -> cache.get(null));
        assertEquals(0L, cache.misses());
        assertEquals(0L, cache.hits());
    }

    @Test
    void nullValueIsRejectedForNewKey() {
        assertThrows(NullPointerException.class, () -> cache.put("a", null));
        assertEquals(0, cache.size());
        assertFalse(cache.containsKey("a"));
    }

    @Test
    void nullValueIsRejectedForExistingKeyAndOriginalKept() {
        fillABC();
        assertThrows(NullPointerException.class, () -> cache.put("a", null));
        assertEquals(1, cache.peek("a"));
        assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
    }

    @Test
    void nullValueOnFullCacheDoesNotEvict() {
        fillABC();
        assertThrows(NullPointerException.class, () -> cache.put("d", null));
        assertTrue(evicted.isEmpty());
        assertEquals(3, cache.size());
    }
}
