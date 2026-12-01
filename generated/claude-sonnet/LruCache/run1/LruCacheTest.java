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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LruCacheTest {

    private List<String> evicted;
    private LruCache<String, Integer> cache;

    @BeforeEach
    void setUp() {
        evicted = new ArrayList<>();
        cache = new LruCache<>(3, (k, v) -> evicted.add(k + "=" + v));
    }

    // ---------- construction ----------

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -100, Integer.MIN_VALUE})
    void constructorRejectsNonPositiveCapacity(int capacity) {
        assertThrows(IllegalArgumentException.class, () -> new LruCache<String, Integer>(capacity));
        assertThrows(IllegalArgumentException.class,
                () -> new LruCache<String, Integer>(capacity, (k, v) -> { }));
    }

    @Test
    void constructorAcceptsCapacityOne() {
        LruCache<String, Integer> c = new LruCache<>(1);
        assertEquals(1, c.capacity());
        assertEquals(0, c.size());
    }

    @Test
    void newCacheIsEmptyWithZeroStats() {
        assertEquals(0, cache.size());
        assertEquals(3, cache.capacity());
        assertEquals(0L, cache.hits());
        assertEquals(0L, cache.misses());
        assertEquals(0.0, cache.hitRate());
        assertTrue(cache.keysInOrder().isEmpty());
    }

    @Test
    void nullListenerIsAllowed() {
        LruCache<String, Integer> c = new LruCache<>(1, null);
        c.put("a", 1);
        assertDoesNotThrow(() -> c.put("b", 2));
        assertEquals(List.of("b"), c.keysInOrder());
    }

    // ---------- put / get basics ----------

    @Test
    void putNewKeyReturnsNull() {
        assertNull(cache.put("a", 1));
        assertEquals(1, cache.size());
    }

    @Test
    void putExistingKeyReturnsPreviousValueAndReplaces() {
        cache.put("a", 1);
        assertEquals(1, cache.put("a", 2));
        assertEquals(2, cache.get("a"));
        assertEquals(1, cache.size());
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

    // ---------- recency ----------

    @Test
    void putOrdersKeysFromLeastToMostRecent() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
    }

    @Test
    void getHitMakesEntryMostRecent() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.get("a");
        assertEquals(List.of("b", "c", "a"), cache.keysInOrder());
    }

    @Test
    void getMissDoesNotChangeOrder() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.get("zzz");
        assertEquals(List.of("a", "b"), cache.keysInOrder());
    }

    @Test
    void getOnMostRecentKeepsOrder() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.get("b");
        assertEquals(List.of("a", "b"), cache.keysInOrder());
    }

    @Test
    void putReplacingExistingKeyMakesItMostRecent() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.put("a", 10);
        assertEquals(List.of("b", "c", "a"), cache.keysInOrder());
    }

    @Test
    void peekDoesNotChangeRecency() {
        cache.put("a", 1);
        cache.put("b", 2);
        assertEquals(1, cache.peek("a"));
        assertEquals(List.of("a", "b"), cache.keysInOrder());
    }

    @Test
    void peekAbsentKeyReturnsNull() {
        assertNull(cache.peek("nope"));
    }

    @Test
    void containsKeyDoesNotChangeRecency() {
        cache.put("a", 1);
        cache.put("b", 2);
        assertTrue(cache.containsKey("a"));
        assertFalse(cache.containsKey("x"));
        assertEquals(List.of("a", "b"), cache.keysInOrder());
    }

    // ---------- eviction ----------

    @Test
    void putIntoFullCacheEvictsLeastRecentlyUsed() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.put("d", 4);
        assertEquals(3, cache.size());
        assertFalse(cache.containsKey("a"));
        assertEquals(List.of("b", "c", "d"), cache.keysInOrder());
        assertEquals(List.of("a=1"), evicted);
    }

    @Test
    void evictionRespectsRecencyFromGet() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.get("a");
        cache.put("d", 4);
        assertFalse(cache.containsKey("b"));
        assertTrue(cache.containsKey("a"));
        assertEquals(List.of("b=2"), evicted);
    }

    @Test
    void peekDoesNotProtectFromEviction() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.peek("a");
        cache.put("d", 4);
        assertFalse(cache.containsKey("a"));
        assertEquals(List.of("a=1"), evicted);
    }

    @Test
    void replacingExistingKeyInFullCacheDoesNotEvict() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.put("b", 20);
        assertEquals(3, cache.size());
        assertTrue(evicted.isEmpty());
        assertEquals(List.of("a", "c", "b"), cache.keysInOrder());
    }

    @Test
    void capacityOneCacheEvictsOnEveryNewKey() {
        List<String> ev = new ArrayList<>();
        LruCache<String, Integer> c = new LruCache<>(1, (k, v) -> ev.add(k + "=" + v));
        c.put("a", 1);
        c.put("b", 2);
        c.put("c", 3);
        assertEquals(List.of("a=1", "b=2"), ev);
        assertEquals(List.of("c"), c.keysInOrder());
        assertEquals(3, c.get("c"));
    }

    @Test
    void listenerReceivesEvictedKeyAndValueWithGenericTypes() {
        List<Map.Entry<Integer, String>> seen = new ArrayList<>();
        LruCache<Integer, String> c =
                new LruCache<>(1, (k, v) -> seen.add(Map.entry(k, v)));
        c.put(1, "one");
        c.put(2, "two");
        assertEquals(1, seen.size());
        assertEquals(1, seen.get(0).getKey());
        assertEquals("one", seen.get(0).getValue());
    }

    // ---------- remove ----------

    @Test
    void removeReturnsValueAndDeletesEntry() {
        cache.put("a", 1);
        cache.put("b", 2);
        assertEquals(1, cache.remove("a"));
        assertFalse(cache.containsKey("a"));
        assertEquals(1, cache.size());
        assertEquals(List.of("b"), cache.keysInOrder());
    }

    @Test
    void removeAbsentKeyReturnsNull() {
        cache.put("a", 1);
        assertNull(cache.remove("zzz"));
        assertEquals(1, cache.size());
    }

    @Test
    void removeDoesNotCallListener() {
        cache.put("a", 1);
        cache.remove("a");
        assertTrue(evicted.isEmpty());
    }

    @Test
    void removeMiddleAndTailKeepsListConsistent() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.remove("b");
        assertEquals(List.of("a", "c"), cache.keysInOrder());
        cache.remove("c");
        assertEquals(List.of("a"), cache.keysInOrder());
        cache.put("x", 9);
        assertEquals(List.of("a", "x"), cache.keysInOrder());
    }

    @Test
    void removeFreesCapacityAvoidingEviction() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.remove("a");
        cache.put("d", 4);
        assertTrue(evicted.isEmpty());
        assertEquals(List.of("b", "c", "d"), cache.keysInOrder());
    }

    @Test
    void removeDoesNotAffectStats() {
        cache.put("a", 1);
        cache.remove("a");
        cache.remove("b");
        assertEquals(0L, cache.hits());
        assertEquals(0L, cache.misses());
    }

    // ---------- resize ----------

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -50})
    void resizeRejectsNonPositiveCapacity(int newCapacity) {
        assertThrows(IllegalArgumentException.class, () -> cache.resize(newCapacity));
        assertEquals(3, cache.capacity());
    }

    @Test
    void resizeSmallerEvictsLeastRecentFirstAndNotifiesListener() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.resize(1);
        assertEquals(1, cache.capacity());
        assertEquals(1, cache.size());
        assertEquals(List.of("c"), cache.keysInOrder());
        assertEquals(List.of("a=1", "b=2"), evicted);
    }

    @Test
    void resizeSmallerRespectsRecencyOrder() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.get("a");
        cache.resize(2);
        assertEquals(List.of("c", "a"), cache.keysInOrder());
        assertEquals(List.of("b=2"), evicted);
    }

    @Test
    void resizeToLargerKeepsEntriesAndAllowsGrowth() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.resize(5);
        assertEquals(5, cache.capacity());
        cache.put("d", 4);
        cache.put("e", 5);
        assertEquals(5, cache.size());
        assertTrue(evicted.isEmpty());
        assertEquals(List.of("a", "b", "c", "d", "e"), cache.keysInOrder());
    }

    @Test
    void resizeToSameCapacityDoesNothing() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.resize(3);
        assertEquals(3, cache.size());
        assertTrue(evicted.isEmpty());
    }

    @Test
    void resizeAboveSizeWithoutFullDoesNotEvict() {
        cache.put("a", 1);
        cache.resize(2);
        assertEquals(1, cache.size());
        assertTrue(evicted.isEmpty());
    }

    @Test
    void putAfterShrinkUsesNewCapacity() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.resize(2);
        cache.put("d", 4);
        assertEquals(2, cache.size());
        assertEquals(List.of("c", "d"), cache.keysInOrder());
        assertEquals(List.of("a=1", "b=2", "c=3").subList(0, 2).size(), 2);
        assertEquals(List.of("a=1", "b=2", "c=3"), evicted);
    }

    // ---------- clear ----------

    @Test
    void clearRemovesAllEntriesWithoutListener() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.clear();
        assertEquals(0, cache.size());
        assertTrue(cache.keysInOrder().isEmpty());
        assertFalse(cache.containsKey("a"));
        assertTrue(evicted.isEmpty());
    }

    @Test
    void clearKeepsStatistics() {
        cache.put("a", 1);
        cache.get("a");
        cache.get("zzz");
        cache.clear();
        assertEquals(1L, cache.hits());
        assertEquals(1L, cache.misses());
    }

    @Test
    void cacheIsUsableAfterClear() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.clear();
        cache.put("x", 10);
        cache.put("y", 20);
        assertEquals(List.of("x", "y"), cache.keysInOrder());
        assertEquals(10, cache.get("x"));
    }

    @Test
    void clearOnEmptyCacheIsHarmless() {
        assertDoesNotThrow(() -> cache.clear());
        assertEquals(0, cache.size());
    }

    // ---------- statistics ----------

    @Test
    void getCountsHitsAndMisses() {
        cache.put("a", 1);
        cache.get("a");
        cache.get("a");
        cache.get("b");
        assertEquals(2L, cache.hits());
        assertEquals(1L, cache.misses());
    }

    @Test
    void hitRateComputedFromHitsAndMisses() {
        cache.put("a", 1);
        cache.get("a");
        cache.get("b");
        cache.get("c");
        cache.get("a");
        assertEquals(0.5, cache.hitRate(), 1e-9);
    }

    @Test
    void hitRateIsOneWhenAllHits() {
        cache.put("a", 1);
        cache.get("a");
        assertEquals(1.0, cache.hitRate(), 1e-9);
    }

    @Test
    void hitRateIsZeroWhenAllMisses() {
        cache.get("a");
        assertEquals(0.0, cache.hitRate(), 1e-9);
        assertEquals(1L, cache.misses());
    }

    @Test
    void peekContainsKeyPutSizeDoNotAffectStats() {
        cache.put("a", 1);
        cache.put("a", 2);
        cache.peek("a");
        cache.peek("zzz");
        cache.containsKey("a");
        cache.containsKey("zzz");
        cache.size();
        cache.keysInOrder();
        assertEquals(0L, cache.hits());
        assertEquals(0L, cache.misses());
        assertEquals(0.0, cache.hitRate());
    }

    // ---------- keysInOrder ----------

    @Test
    void keysInOrderIsUnmodifiable() {
        cache.put("a", 1);
        List<String> keys = cache.keysInOrder();
        assertThrows(UnsupportedOperationException.class, () -> keys.add("x"));
        assertThrows(UnsupportedOperationException.class, () -> keys.remove(0));
        assertThrows(UnsupportedOperationException.class, keys::clear);
    }

    @Test
    void keysInOrderIsSnapshotNotLiveView() {
        cache.put("a", 1);
        List<String> snapshot = cache.keysInOrder();
        cache.put("b", 2);
        assertEquals(List.of("a"), snapshot);
        assertEquals(List.of("a", "b"), cache.keysInOrder());
    }

    // ---------- null handling ----------

    @Test
    void nullKeyRejectedEverywhere() {
        assertThrows(NullPointerException.class, () -> cache.get(null));
        assertThrows(NullPointerException.class, () -> cache.peek(null));
        assertThrows(NullPointerException.class, () -> cache.containsKey(null));
        assertThrows(NullPointerException.class, () -> cache.put(null, 1));
        assertThrows(NullPointerException.class, () -> cache.remove(null));
    }

    @Test
    void nullValueRejectedOnPut() {
        assertThrows(NullPointerException.class, () -> cache.put("a", null));
        assertEquals(0, cache.size());
    }

    @Test
    void nullValuePutOnExistingKeyLeavesOldValue() {
        cache.put("a", 1);
        assertThrows(NullPointerException.class, () -> cache.put("a", null));
        assertEquals(1, cache.peek("a"));
    }

    @Test
    void failedNullGetDoesNotAffectStats() {
        assertThrows(NullPointerException.class, () -> cache.get(null));
        assertEquals(0L, cache.hits());
        assertEquals(0L, cache.misses());
    }

    // ---------- larger scenario ----------

    @Test
    void manyOperationsKeepCacheConsistent() {
        LruCache<Integer, Integer> c = new LruCache<>(5);
        for (int i = 0; i < 100; i++) {
            c.put(i, i * 2);
        }
        assertEquals(5, c.size());
        assertEquals(List.of(95, 96, 97, 98, 99), c.keysInOrder());
        for (int i = 95; i < 100; i++) {
            assertEquals(i * 2, c.get(i));
        }
        assertEquals(5L, c.hits());
        assertNull(c.get(0));
        assertEquals(1L, c.misses());
    }
}
