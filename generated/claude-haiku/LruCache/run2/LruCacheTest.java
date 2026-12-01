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
        assertThrows(IllegalArgumentException.class, () -> new LruCache<String, String>(-1, null));
    }

    @Test
    void newCacheIsEmptyWithStatsAtZero() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        assertEquals(0, cache.size());
        assertEquals(3, cache.capacity());
        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());
        assertEquals(0.0, cache.hitRate());
        assertTrue(cache.keysInOrder().isEmpty());
    }

    @Test
    void capacityOfOneIsAllowed() {
        LruCache<String, Integer> cache = new LruCache<>(1);
        cache.put("a", 1);
        cache.put("b", 2);
        assertEquals(1, cache.size());
        assertNull(cache.peek("a"));
        assertEquals(2, cache.peek("b"));
    }

    // ---------- basic put/get ----------

    @Test
    void putNewKeyReturnsNull() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        assertNull(cache.put("a", 1));
        assertEquals(1, cache.size());
    }

    @Test
    void putExistingKeyReturnsPreviousValueAndDoesNotGrow() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        assertEquals(1, cache.put("a", 10));
        assertEquals(1, cache.size());
        assertEquals(10, cache.peek("a"));
    }

    @Test
    void getReturnsStoredValue() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        assertEquals(1, cache.get("a"));
    }

    @Test
    void getAbsentKeyReturnsNull() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        assertNull(cache.get("missing"));
    }

    @Test
    void peekReturnsValueOrNull() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        assertEquals(1, cache.peek("a"));
        assertNull(cache.peek("b"));
    }

    @Test
    void containsKeyReflectsPresence() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        assertTrue(cache.containsKey("a"));
        assertFalse(cache.containsKey("b"));
    }

    // ---------- null handling ----------

    @Test
    void nullKeyRejectedByAllKeyedOperations() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        assertThrows(NullPointerException.class, () -> cache.get(null));
        assertThrows(NullPointerException.class, () -> cache.peek(null));
        assertThrows(NullPointerException.class, () -> cache.containsKey(null));
        assertThrows(NullPointerException.class, () -> cache.put(null, 1));
        assertThrows(NullPointerException.class, () -> cache.remove(null));
    }

    @Test
    void nullValueRejectedByPut() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        assertThrows(NullPointerException.class, () -> cache.put("a", null));
        assertEquals(0, cache.size());
    }

    @Test
    void failedNullPutDoesNotChangeExistingEntry() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        assertThrows(NullPointerException.class, () -> cache.put("a", null));
        assertEquals(1, cache.peek("a"));
    }

    // ---------- recency: get ----------

    @Test
    void getHitMakesEntryMostRecent() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.get("a");
        assertEquals(Arrays.asList("b", "c", "a"), cache.keysInOrder());
    }

    @Test
    void getMissDoesNotChangeOrder() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.get("zzz");
        assertEquals(Arrays.asList("a", "b"), cache.keysInOrder());
    }

    // ---------- recency: non-touching operations ----------

    @Test
    void peekDoesNotChangeRecency() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.peek("a");
        assertEquals(Arrays.asList("a", "b", "c"), cache.keysInOrder());
    }

    @Test
    void containsKeyDoesNotChangeRecency() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.containsKey("a");
        assertEquals(Arrays.asList("a", "b", "c"), cache.keysInOrder());
    }

    @Test
    void sizeDoesNotChangeRecency() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.size();
        assertEquals(Arrays.asList("a", "b"), cache.keysInOrder());
    }

    @Test
    void keysInOrderDoesNotChangeRecency() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.keysInOrder();
        assertEquals(Arrays.asList("a", "b"), cache.keysInOrder());
    }

    // ---------- recency: put ----------

    @Test
    void putExistingKeyMakesItMostRecent() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.put("a", 100);
        assertEquals(Arrays.asList("b", "c", "a"), cache.keysInOrder());
    }

    // ---------- eviction ----------

    @Test
    void putIntoFullCacheEvictsLeastRecentlyUsed() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        assertEquals(2, cache.size());
        assertFalse(cache.containsKey("a"));
        assertTrue(cache.containsKey("b"));
        assertTrue(cache.containsKey("c"));
    }

    @Test
    void getProtectsEntryFromEviction() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.get("a");
        cache.put("c", 3);
        assertTrue(cache.containsKey("a"));
        assertFalse(cache.containsKey("b"));
    }

    @Test
    void peekDoesNotProtectEntryFromEviction() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.peek("a");
        cache.put("c", 3);
        assertFalse(cache.containsKey("a"));
        assertTrue(cache.containsKey("b"));
    }

    @Test
    void replacingExistingKeyInFullCacheDoesNotEvict() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("a", 10);
        assertEquals(2, cache.size());
        assertEquals(10, cache.peek("a"));
        assertEquals(2, cache.peek("b"));
    }

    @Test
    void evictionOrderFollowsAccessSequence() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.get("a");
        cache.put("d", 4); // evicts b
        cache.put("e", 5); // evicts c
        assertEquals(Arrays.asList("a", "d", "e"), cache.keysInOrder());
    }

    @Test
    void evictionListenerReceivesEvictedKeyAndValue() {
        List<String> evictedKeys = new ArrayList<>();
        List<Integer> evictedValues = new ArrayList<>();
        LruCache<String, Integer> cache = new LruCache<>(2, (k, v) -> {
            evictedKeys.add(k);
            evictedValues.add(v);
        });
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        assertEquals(List.of("a"), evictedKeys);
        assertEquals(List.of(1), evictedValues);
    }

    @Test
    void evictionListenerCalledOncePerEviction() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> cache = new LruCache<>(1, (k, v) -> evicted.add(k));
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        assertEquals(List.of("a", "b"), evicted);
    }

    @Test
    void evictionListenerNotCalledWhenBelowCapacity() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> cache = new LruCache<>(3, (k, v) -> evicted.add(k));
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        assertTrue(evicted.isEmpty());
    }

    @Test
    void evictionListenerNotCalledOnReplaceOrRemoveOrClear() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> cache = new LruCache<>(2, (k, v) -> evicted.add(k));
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("a", 10);      // replace
        cache.remove("b");        // remove
        cache.put("c", 3);
        cache.clear();            // clear
        assertTrue(evicted.isEmpty());
    }

    @Test
    void nullListenerIsAllowed() {
        LruCache<String, Integer> cache = new LruCache<>(1, null);
        cache.put("a", 1);
        assertDoesNotThrow(() -> cache.put("b", 2));
        assertEquals(1, cache.size());
    }

    @Test
    void oneArgConstructorHasNoListenerAndEvictsNormally() {
        LruCache<String, Integer> cache = new LruCache<>(1);
        cache.put("a", 1);
        assertDoesNotThrow(() -> cache.put("b", 2));
        assertFalse(cache.containsKey("a"));
    }

    // ---------- remove ----------

    @Test
    void removePresentKeyReturnsValueAndShrinks() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        cache.put("b", 2);
        assertEquals(1, cache.remove("a"));
        assertEquals(1, cache.size());
        assertFalse(cache.containsKey("a"));
        assertEquals(List.of("b"), cache.keysInOrder());
    }

    @Test
    void removeAbsentKeyReturnsNullAndChangesNothing() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        assertNull(cache.remove("zzz"));
        assertEquals(1, cache.size());
        assertEquals(List.of("a"), cache.keysInOrder());
    }

    @Test
    void removeMiddleAndLastKeepsListConsistent() {
        LruCache<String, Integer> cache = new LruCache<>(4);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.remove("b");
        assertEquals(List.of("a", "c"), cache.keysInOrder());
        cache.remove("c");
        assertEquals(List.of("a"), cache.keysInOrder());
    }

    @Test
    void cacheUsableAfterRemovingEverything() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.remove("a");
        cache.put("b", 2);
        cache.put("c", 3);
        assertEquals(List.of("b", "c"), cache.keysInOrder());
    }

    @Test
    void removeDoesNotAffectStats() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.remove("a");
        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());
    }

    // ---------- clear ----------

    @Test
    void clearEmptiesCacheButKeepsCapacity() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.clear();
        assertEquals(0, cache.size());
        assertEquals(3, cache.capacity());
        assertTrue(cache.keysInOrder().isEmpty());
        assertNull(cache.peek("a"));
    }

    @Test
    void clearKeepsStatistics() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.get("a");
        cache.get("missing");
        cache.clear();
        assertEquals(1, cache.hits());
        assertEquals(1, cache.misses());
    }

    @Test
    void cacheWorksNormallyAfterClear() {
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
    void clearOnEmptyCacheIsSafe() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        assertDoesNotThrow(cache::clear);
        assertEquals(0, cache.size());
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
        LruCache<String, Integer> cache = new LruCache<>(4, (k, v) -> evicted.add(k));
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.put("d", 4);
        cache.resize(1);
        assertEquals(List.of("a", "b", "c"), evicted);
        assertEquals(List.of("d"), cache.keysInOrder());
    }

    @Test
    void resizeRespectsRecentGets() {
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
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.resize(2);
        assertEquals(List.of("a", "b"), cache.keysInOrder());
    }

    @Test
    void resizeOnEmptyCacheJustChangesCapacity() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.resize(7);
        assertEquals(7, cache.capacity());
        assertEquals(0, cache.size());
    }

    @Test
    void resizeRejectsNonPositiveCapacity() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        assertThrows(IllegalArgumentException.class, () -> cache.resize(0));
        assertThrows(IllegalArgumentException.class, () -> cache.resize(-3));
        assertEquals(2, cache.capacity());
        assertEquals(List.of("a"), cache.keysInOrder());
    }

    // ---------- statistics ----------

    @Test
    void getCountsHitsAndMisses() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.get("a");
        cache.get("a");
        cache.get("x");
        assertEquals(2, cache.hits());
        assertEquals(1, cache.misses());
    }

    @Test
    void hitRateIsHitsOverLookups() {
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
        assertEquals(0.0, cache.hitRate(), 1e-9);
    }

    @Test
    void peekPutContainsKeyDoNotCountAsLookups() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.peek("a");
        cache.peek("x");
        cache.containsKey("a");
        cache.containsKey("x");
        cache.put("b", 2);
        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());
        assertEquals(0.0, cache.hitRate(), 1e-9);
    }

    @Test
    void evictedKeyCountsAsMissOnLaterGet() {
        LruCache<String, Integer> cache = new LruCache<>(1);
        cache.put("a", 1);
        cache.put("b", 2);
        assertNull(cache.get("a"));
        assertEquals(1, cache.misses());
    }

    @Test
    void statsAccumulateAcrossResize() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.get("a");
        cache.resize(1);
        cache.get("a");
        assertEquals(1, cache.hits());
        assertEquals(1, cache.misses());
    }

    // ---------- keysInOrder snapshot ----------

    @Test
    void keysInOrderIsUnmodifiable() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        List<String> keys = cache.keysInOrder();
        assertThrows(UnsupportedOperationException.class, () -> keys.add("z"));
        assertThrows(UnsupportedOperationException.class, () -> keys.remove(0));
    }

    @Test
    void keysInOrderIsSnapshotNotView() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        List<String> keys = cache.keysInOrder();
        cache.put("b", 2);
        assertEquals(List.of("a"), keys);
    }

    // ---------- larger sequence / invariants ----------

    @Test
    void sizeNeverExceedsCapacityUnderLoad() {
        LruCache<Integer, Integer> cache = new LruCache<>(5);
        for (int i = 0; i < 1000; i++) {
            cache.put(i, i);
            assertTrue(cache.size() <= 5);
        }
        assertEquals(5, cache.size());
        assertEquals(List.of(995, 996, 997, 998, 999), cache.keysInOrder());
    }

    @Test
    void keysInOrderMatchesContainsKeyAfterMixedOperations() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.get("a");
        cache.put("c", 3);
        cache.put("d", 4);
        cache.remove("c");
        cache.put("e", 5);
        List<String> keys = cache.keysInOrder();
        assertEquals(cache.size(), keys.size());
        for (String k : keys) {
            assertTrue(cache.containsKey(k));
        }
        assertEquals(List.of("a", "d", "e"), keys);
    }

    // ---------- parameterized ----------

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 5, 100})
    void capacityIsReportedAsGiven(int capacity) {
        LruCache<String, Integer> cache = new LruCache<>(capacity);
        assertEquals(capacity, cache.capacity());
    }

    @ParameterizedTest
    @ValueSource(ints = {Integer.MIN_VALUE, -1, 0})
    void invalidCapacitiesRejected(int capacity) {
        assertThrows(IllegalArgumentException.class, () -> new LruCache<String, Integer>(capacity));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 3, 10})
    void filledCacheEvictsExactlyOverflow(int capacity) {
        LruCache<Integer, Integer> cache = new LruCache<>(capacity);
        int inserts = capacity + 4;
        for (int i = 0; i < inserts; i++) {
            cache.put(i, i);
        }
        assertEquals(capacity, cache.size());
        for (int i = 0; i < inserts - capacity; i++) {
            assertFalse(cache.containsKey(i));
        }
        for (int i = inserts - capacity; i < inserts; i++) {
            assertTrue(cache.containsKey(i));
        }
    }
}
