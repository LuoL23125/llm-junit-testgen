package edu.neu.testgen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LruCacheTest {

    // ---------- construction ----------

    @Test
    void constructorRejectsZeroCapacity() {
        assertThrows(IllegalArgumentException.class, () -> new LruCache<String, String>(0));
    }

    @Test
    void constructorRejectsNegativeCapacity() {
        assertThrows(IllegalArgumentException.class, () -> new LruCache<String, String>(-5));
    }

    @Test
    void constructorWithListenerRejectsZeroCapacity() {
        assertThrows(IllegalArgumentException.class,
                () -> new LruCache<String, String>(0, (k, v) -> { }));
    }

    @Test
    void newCacheIsEmpty() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        assertEquals(0, cache.size());
        assertEquals(3, cache.capacity());
        assertTrue(cache.keysInOrder().isEmpty());
        assertEquals(0L, cache.hits());
        assertEquals(0L, cache.misses());
    }

    @Test
    void constructorWithNullListenerIsAllowed() {
        LruCache<String, Integer> cache = new LruCache<>(1, null);
        cache.put("a", 1);
        assertDoesNotThrow(() -> cache.put("b", 2));
        assertNull(cache.peek("a"));
    }

    // ---------- basic put / get ----------

    @Test
    void putAndGetReturnValue() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        assertNull(cache.put("a", 1));
        assertEquals(1, cache.get("a"));
    }

    @Test
    void getAbsentKeyReturnsNull() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        assertNull(cache.get("missing"));
    }

    @Test
    void putReturnsPreviousValueOnReplace() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        assertEquals(1, cache.put("a", 2));
        assertEquals(2, cache.get("a"));
        assertEquals(1, cache.size());
    }

    @Test
    void sizeTracksEntries() {
        LruCache<String, Integer> cache = new LruCache<>(5);
        cache.put("a", 1);
        cache.put("b", 2);
        assertEquals(2, cache.size());
        cache.put("a", 10);
        assertEquals(2, cache.size());
    }

    // ---------- null handling ----------

    @Test
    void putNullKeyThrows() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        assertThrows(NullPointerException.class, () -> cache.put(null, 1));
    }

    @Test
    void putNullValueThrows() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        assertThrows(NullPointerException.class, () -> cache.put("a", null));
    }

    @Test
    void getNullKeyThrows() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        assertThrows(NullPointerException.class, () -> cache.get(null));
    }

    @Test
    void peekNullKeyThrows() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        assertThrows(NullPointerException.class, () -> cache.peek(null));
    }

    @Test
    void containsKeyNullKeyThrows() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        assertThrows(NullPointerException.class, () -> cache.containsKey(null));
    }

    @Test
    void removeNullKeyThrows() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        assertThrows(NullPointerException.class, () -> cache.remove(null));
    }

    @Test
    void resizeDoesNotAcceptZero() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        assertThrows(IllegalArgumentException.class, () -> cache.resize(0));
    }

    @Test
    void resizeDoesNotAcceptNegative() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        assertThrows(IllegalArgumentException.class, () -> cache.resize(-1));
    }

    // ---------- eviction order ----------

    @Test
    void putIntoFullCacheEvictsLeastRecentlyUsed() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        assertNull(cache.peek("a"));
        assertEquals(2, cache.peek("b"));
        assertEquals(3, cache.peek("c"));
        assertEquals(2, cache.size());
    }

    @Test
    void getMakesEntryMostRecentlyUsed() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.get("a");
        cache.put("c", 3);
        assertNull(cache.peek("b"));
        assertEquals(1, cache.peek("a"));
        assertEquals(3, cache.peek("c"));
    }

    @Test
    void putOnExistingKeyMakesItMostRecentlyUsed() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("a", 10);
        cache.put("c", 3);
        assertNull(cache.peek("b"));
        assertEquals(10, cache.peek("a"));
        assertEquals(3, cache.peek("c"));
    }

    @Test
    void peekDoesNotChangeRecency() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.peek("a");
        cache.put("c", 3);
        assertNull(cache.peek("a"));
        assertEquals(2, cache.peek("b"));
    }

    @Test
    void containsKeyDoesNotChangeRecency() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.put("b", 2);
        assertTrue(cache.containsKey("a"));
        cache.put("c", 3);
        assertFalse(cache.containsKey("a"));
        assertTrue(cache.containsKey("b"));
    }

    @Test
    void keysInOrderReflectsRecency() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.get("a");
        assertEquals(Arrays.asList("b", "c", "a"), cache.keysInOrder());
    }

    @Test
    void keysInOrderIsUnmodifiable() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        List<String> keys = cache.keysInOrder();
        assertThrows(UnsupportedOperationException.class, () -> keys.add("x"));
    }

    @Test
    void keysInOrderIsSnapshot() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        List<String> keys = cache.keysInOrder();
        cache.put("b", 2);
        assertEquals(List.of("a"), keys);
    }

    @Test
    void keysInOrderOnEmptyCache() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        assertEquals(List.of(), cache.keysInOrder());
    }

    @Test
    void capacityOneKeepsOnlyLatestEntry() {
        LruCache<String, Integer> cache = new LruCache<>(1);
        cache.put("a", 1);
        cache.put("b", 2);
        assertNull(cache.peek("a"));
        assertEquals(2, cache.peek("b"));
        assertEquals(1, cache.size());
    }

    @Test
    void replacingValueInFullCacheDoesNotEvict() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("a", 9);
        assertEquals(2, cache.size());
        assertEquals(9, cache.peek("a"));
        assertEquals(2, cache.peek("b"));
    }

    // ---------- remove / clear ----------

    @Test
    void removeReturnsValueAndDeletesEntry() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        assertEquals(1, cache.remove("a"));
        assertFalse(cache.containsKey("a"));
        assertEquals(0, cache.size());
    }

    @Test
    void removeAbsentKeyReturnsNull() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        assertNull(cache.remove("missing"));
    }

    @Test
    void removeKeepsOrderOfRemainingEntries() {
        LruCache<String, Integer> cache = new LruCache<>(4);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.remove("b");
        assertEquals(Arrays.asList("a", "c"), cache.keysInOrder());
    }

    @Test
    void removeThenPutDoesNotEvictWhenSpaceAvailable() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.remove("a");
        cache.put("c", 3);
        assertEquals(2, cache.size());
        assertEquals(2, cache.peek("b"));
        assertEquals(3, cache.peek("c"));
    }

    @Test
    void removeHeadAndTailKeepsListConsistent() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.remove("a");
        cache.remove("c");
        assertEquals(List.of("b"), cache.keysInOrder());
        cache.put("d", 4);
        assertEquals(Arrays.asList("b", "d"), cache.keysInOrder());
    }

    @Test
    void clearRemovesAllEntries() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.clear();
        assertEquals(0, cache.size());
        assertTrue(cache.keysInOrder().isEmpty());
        assertNull(cache.peek("a"));
    }

    @Test
    void cacheUsableAfterClear() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.clear();
        cache.put("c", 3);
        cache.put("d", 4);
        cache.put("e", 5);
        assertEquals(List.of("d", "e"), cache.keysInOrder());
    }

    @Test
    void clearKeepsStatistics() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.get("a");
        cache.get("zz");
        cache.clear();
        assertEquals(1L, cache.hits());
        assertEquals(1L, cache.misses());
    }

    // ---------- statistics ----------

    @Test
    void getCountsHitsAndMisses() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.get("a");
        cache.get("a");
        cache.get("b");
        assertEquals(2L, cache.hits());
        assertEquals(1L, cache.misses());
    }

    @Test
    void peekAndContainsKeyDoNotCountStatistics() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.peek("a");
        cache.peek("b");
        cache.containsKey("a");
        cache.containsKey("b");
        assertEquals(0L, cache.hits());
        assertEquals(0L, cache.misses());
    }

    @Test
    void putAndRemoveDoNotCountStatistics() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.put("a", 2);
        cache.remove("a");
        cache.remove("a");
        assertEquals(0L, cache.hits());
        assertEquals(0L, cache.misses());
    }

    @Test
    void hitRateIsZeroWhenNeverQueried() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        assertEquals(0.0, cache.hitRate(), 0.0);
    }

    @Test
    void hitRateComputedCorrectly() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.get("a");
        cache.get("a");
        cache.get("a");
        cache.get("x");
        assertEquals(0.75, cache.hitRate(), 1e-9);
    }

    @Test
    void hitRateIsZeroWhenOnlyMisses() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.get("x");
        cache.get("y");
        assertEquals(0.0, cache.hitRate(), 0.0);
    }

    @Test
    void hitRateIsOneWhenOnlyHits() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.get("a");
        assertEquals(1.0, cache.hitRate(), 0.0);
    }

    // ---------- resize ----------

    @Test
    void resizeLargerKeepsAllEntries() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.resize(5);
        assertEquals(5, cache.capacity());
        assertEquals(2, cache.size());
        cache.put("c", 3);
        cache.put("d", 4);
        cache.put("e", 5);
        assertEquals(5, cache.size());
    }

    @Test
    void resizeSmallerEvictsLeastRecentlyUsed() {
        LruCache<String, Integer> cache = new LruCache<>(4);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.put("d", 4);
        cache.resize(2);
        assertEquals(2, cache.capacity());
        assertEquals(List.of("c", "d"), cache.keysInOrder());
    }

    @Test
    void resizeSmallerReportsEvictionsToListenerInOrder() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> cache = new LruCache<>(4, (k, v) -> evicted.add(k + "=" + v));
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.put("d", 4);
        cache.resize(2);
        assertEquals(List.of("a=1", "b=2"), evicted);
    }

    @Test
    void resizeRespectsRecencyWhenEvicting() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.get("a");
        cache.resize(1);
        assertEquals(List.of("a"), cache.keysInOrder());
    }

    @Test
    void resizeToSameCapacityIsNoOp() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> cache = new LruCache<>(2, (k, v) -> evicted.add(k));
        cache.put("a", 1);
        cache.put("b", 2);
        cache.resize(2);
        assertEquals(2, cache.size());
        assertTrue(evicted.isEmpty());
    }

    @Test
    void resizeDoesNotChangeStatistics() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        cache.get("a");
        cache.resize(1);
        assertEquals(1L, cache.hits());
        assertEquals(0L, cache.misses());
    }

    @Test
    void capacityReflectsResize() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.resize(7);
        assertEquals(7, cache.capacity());
    }

    // ---------- eviction listener ----------

    @Test
    void listenerReceivesEvictedEntryOnPut() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> cache = new LruCache<>(1, (k, v) -> evicted.add(k + "=" + v));
        cache.put("a", 1);
        cache.put("b", 2);
        assertEquals(List.of("a=1"), evicted);
    }

    @Test
    void listenerNotCalledWhenBelowCapacity() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> cache = new LruCache<>(3, (k, v) -> evicted.add(k));
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        assertTrue(evicted.isEmpty());
    }

    @Test
    void listenerNotCalledOnRemove() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> cache = new LruCache<>(3, (k, v) -> evicted.add(k));
        cache.put("a", 1);
        cache.remove("a");
        assertTrue(evicted.isEmpty());
    }

    @Test
    void listenerNotCalledOnClear() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> cache = new LruCache<>(3, (k, v) -> evicted.add(k));
        cache.put("a", 1);
        cache.put("b", 2);
        cache.clear();
        assertTrue(evicted.isEmpty());
    }

    @Test
    void listenerNotCalledWhenPutReplacesExistingValue() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> cache = new LruCache<>(2, (k, v) -> evicted.add(k));
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("a", 3);
        assertTrue(evicted.isEmpty());
    }

    @Test
    void listenerReceivesOldestWhenMultipleEvictions() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> cache = new LruCache<>(2, (k, v) -> evicted.add(k));
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.put("d", 4);
        assertEquals(Arrays.asList("a", "b"), evicted);
    }

    // ---------- generic / type variety ----------

    @Test
    void worksWithIntegerKeysAndCustomValues() {
        LruCache<Integer, StringBuilder> cache = new LruCache<>(2);
        StringBuilder sb = new StringBuilder("x");
        cache.put(1, sb);
        assertSame(sb, cache.get(1));
    }

    @Test
    void equalButDistinctKeysAreTreatedAsSame() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put(new String("key"), 1);
        assertEquals(1, cache.get("key"));
        assertEquals(1, cache.size());
    }

    // ---------- parameterized ----------

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 5, 100})
    void sizeNeverExceedsCapacity(int capacity) {
        LruCache<Integer, Integer> cache = new LruCache<>(capacity);
        for (int i = 0; i < capacity * 3; i++) {
            cache.put(i, i);
            assertTrue(cache.size() <= capacity);
        }
        assertEquals(capacity, cache.size());
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 3, 10})
    void lastInsertedKeysRemainAfterFill(int capacity) {
        LruCache<Integer, Integer> cache = new LruCache<>(capacity);
        int total = capacity * 2;
        for (int i = 0; i < total; i++) {
            cache.put(i, i);
        }
        for (int i = total - capacity; i < total; i++) {
            assertEquals(i, cache.peek(i));
        }
        for (int i = 0; i < total - capacity; i++) {
            assertNull(cache.peek(i));
        }
    }
}
