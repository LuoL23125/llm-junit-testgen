package edu.neu.testgen;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LruCacheTest {

    private LruCache<String, Integer> cache;

    @BeforeEach
    void setUp() {
        cache = new LruCache<>(3);
    }

    // ------------------------------------------------------------------
    // Construction
    // ------------------------------------------------------------------

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -5, Integer.MIN_VALUE})
    @DisplayName("constructor rejects capacity < 1")
    void constructorRejectsInvalidCapacity(int capacity) {
        assertThrows(IllegalArgumentException.class, () -> new LruCache<String, Integer>(capacity));
        assertThrows(IllegalArgumentException.class,
                () -> new LruCache<String, Integer>(capacity, (k, v) -> { }));
    }

    @Test
    @DisplayName("constructor accepts capacity of 1")
    void constructorAcceptsCapacityOne() {
        LruCache<String, Integer> single = new LruCache<>(1);
        assertEquals(1, single.capacity());
        assertEquals(0, single.size());
    }

    @Test
    @DisplayName("constructor accepts a null eviction listener")
    void constructorAcceptsNullListener() {
        LruCache<String, Integer> c = new LruCache<>(2, null);
        assertEquals(2, c.capacity());
    }

    // ------------------------------------------------------------------
    // get / peek / containsKey
    // ------------------------------------------------------------------

    @Test
    @DisplayName("get on a missing key returns null and records a miss")
    void getMissingKeyRecordsMiss() {
        assertNull(cache.get("absent"));
        assertEquals(0, cache.hits());
        assertEquals(1, cache.misses());
        assertEquals(0, cache.size());
    }

    @Test
    @DisplayName("get on a present key returns the value and records a hit")
    void getPresentKeyRecordsHit() {
        cache.put("a", 1);
        assertEquals(1, cache.get("a"));
        assertEquals(1, cache.hits());
        assertEquals(0, cache.misses());
    }

    @Test
    @DisplayName("get makes an entry the most recently used")
    void getRefreshesRecency() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        assertEquals(List.of("a", "b", "c"), cache.keysInOrder());

        cache.get("a");
        assertEquals(List.of("b", "c", "a"), cache.keysInOrder());

        cache.get("b");
        assertEquals(List.of("c", "a", "b"), cache.keysInOrder());
    }

    @Test
    @DisplayName("peek returns the value but does not touch recency or statistics")
    void peekDoesNotTouchRecencyOrStats() {
        cache.put("a", 1);
        cache.put("b", 2);

        assertEquals(1, cache.peek("a"));
        assertNull(cache.peek("missing"));
        assertEquals(List.of("a", "b"), cache.keysInOrder());
        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());
    }

    @Test
    @DisplayName("containsKey does not touch recency or statistics")
    void containsKeyDoesNotTouchRecencyOrStats() {
        cache.put("a", 1);
        cache.put("b", 2);

        assertTrue(cache.containsKey("a"));
        assertFalse(cache.containsKey("missing"));
        assertEquals(List.of("a", "b"), cache.keysInOrder());
        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());
    }

    // ------------------------------------------------------------------
    // put
    // ------------------------------------------------------------------

    @Test
    @DisplayName("put on a new key returns null and adds the entry")
    void putNewKeyReturnsNull() {
        assertNull(cache.put("a", 1));
        assertEquals(1, cache.size());
        assertEquals(1, cache.get("a"));
    }

    @Test
    @DisplayName("put on an existing key returns the previous value and refreshes recency")
    void putExistingKeyReturnsPreviousAndRefreshes() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);

        assertEquals(1, cache.put("a", 10));
        assertEquals(10, cache.peek("a"));
        assertEquals(3, cache.size());
        assertEquals(List.of("b", "c", "a"), cache.keysInOrder());
    }

    @Test
    @DisplayName("put on a full cache evicts the least recently used entry")
    void putOnFullCacheEvictsLru() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);

        assertNull(cache.put("d", 4));
        assertEquals(3, cache.size());
        assertFalse(cache.containsKey("a"));
        assertTrue(cache.containsKey("b"));
        assertTrue(cache.containsKey("c"));
        assertTrue(cache.containsKey("d"));
        assertEquals(List.of("b", "c", "d"), cache.keysInOrder());
    }

    @Test
    @DisplayName("put on a full cache evicts the LRU after a get refreshed another key")
    void putOnFullCacheEvictsAfterGetRefreshed() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.get("a"); // order: b, c, a

        cache.put("d", 4);
        assertFalse(cache.containsKey("b"));
        assertEquals(List.of("c", "a", "d"), cache.keysInOrder());
    }

    @Test
    @DisplayName("replacing a value does not evict or change size")
    void replaceDoesNotEvict() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);

        cache.put("b", 20);
        assertEquals(3, cache.size());
        assertTrue(cache.containsKey("a"));
        assertEquals(20, cache.peek("b"));
    }

    // ------------------------------------------------------------------
    // eviction listener
    // ------------------------------------------------------------------

    @Test
    @DisplayName("eviction listener is invoked when put evicts an entry")
    void listenerCalledOnPutEviction() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> c = new LruCache<>(2, (k, v) -> evicted.add(k + "=" + v));
        c.put("a", 1);
        c.put("b", 2);
        c.put("c", 3);

        assertEquals(List.of("a=1"), evicted);
    }

    @Test
    @DisplayName("eviction listener is not invoked when put adds without eviction")
    void listenerNotCalledWithoutEviction() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> c = new LruCache<>(3, (k, v) -> evicted.add(k + "=" + v));
        c.put("a", 1);
        c.put("b", 2);
        assertTrue(evicted.isEmpty());
    }

    @Test
    @DisplayName("eviction listener is not invoked when put replaces an existing key")
    void listenerNotCalledOnReplace() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> c = new LruCache<>(2, (k, v) -> evicted.add(k + "=" + v));
        c.put("a", 1);
        c.put("b", 2);
        c.put("a", 100);
        assertTrue(evicted.isEmpty());
    }

    @Test
    @DisplayName("eviction listener is not invoked on remove")
    void listenerNotCalledOnRemove() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> c = new LruCache<>(2, (k, v) -> evicted.add(k + "=" + v));
        c.put("a", 1);
        c.remove("a");
        assertTrue(evicted.isEmpty());
    }

    @Test
    @DisplayName("eviction listener is not invoked on clear")
    void listenerNotCalledOnClear() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> c = new LruCache<>(2, (k, v) -> evicted.add(k + "=" + v));
        c.put("a", 1);
        c.put("b", 2);
        c.clear();
        assertTrue(evicted.isEmpty());
    }

    @Test
    @DisplayName("eviction listener is invoked for each entry evicted by resize")
    void listenerCalledOnResizeEvictions() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> c = new LruCache<>(4, (k, v) -> evicted.add(k + "=" + v));
        c.put("a", 1);
        c.put("b", 2);
        c.put("c", 3);
        c.put("d", 4);

        c.resize(2);
        assertEquals(List.of("a=1", "b=2"), evicted);
        assertEquals(List.of("c", "d"), c.keysInOrder());
    }

    // ------------------------------------------------------------------
    // remove
    // ------------------------------------------------------------------

    @Test
    @DisplayName("remove returns the value and removes the entry")
    void removeReturnsValue() {
        cache.put("a", 1);
        cache.put("b", 2);

        assertEquals(1, cache.remove("a"));
        assertFalse(cache.containsKey("a"));
        assertEquals(1, cache.size());
        assertEquals(List.of("b"), cache.keysInOrder());
    }

    @Test
    @DisplayName("remove on a missing key returns null")
    void removeMissingReturnsNull() {
        assertNull(cache.remove("absent"));
        assertEquals(0, cache.size());
    }

    @Test
    @DisplayName("remove does not affect statistics")
    void removeDoesNotAffectStats() {
        cache.put("a", 1);
        cache.remove("a");
        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());
    }

    @Test
    @DisplayName("removed key can be re-added as a new most recently used entry")
    void removeThenReAdd() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.remove("a");
        cache.put("a", 10);
        assertEquals(List.of("b", "a"), cache.keysInOrder());
        assertEquals(10, cache.peek("a"));
    }

    // ------------------------------------------------------------------
    // resize
    // ------------------------------------------------------------------

    @Test
    @DisplayName("resize to a smaller capacity evicts least recently used entries")
    void resizeShrinksEvictingLru() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);

        cache.resize(1);
        assertEquals(1, cache.capacity());
        assertEquals(1, cache.size());
        assertEquals(List.of("c"), cache.keysInOrder());
    }

    @Test
    @DisplayName("resize to a larger capacity keeps all entries")
    void resizeGrowsKeepingEntries() {
        cache.put("a", 1);
        cache.put("b", 2);

        cache.resize(10);
        assertEquals(10, cache.capacity());
        assertEquals(2, cache.size());
        assertEquals(List.of("a", "b"), cache.keysInOrder());
    }

    @Test
    @DisplayName("resize to the same capacity keeps all entries")
    void resizeToSameCapacity() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.resize(3);
        assertEquals(2, cache.size());
        assertEquals(3, cache.capacity());
    }

    @Test
    @DisplayName("resize to a capacity equal to current size evicts nothing")
    void resizeToCurrentSizeEvictsNothing() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> c = new LruCache<>(5, (k, v) -> evicted.add(k));
        c.put("a", 1);
        c.put("b", 2);
        c.resize(2);
        assertTrue(evicted.isEmpty());
        assertEquals(2, c.size());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -100})
    @DisplayName("resize rejects capacity < 1")
    void resizeRejectsInvalidCapacity(int capacity) {
        assertThrows(IllegalArgumentException.class, () -> cache.resize(capacity));
        // capacity unchanged after the failed resize
        assertEquals(3, cache.capacity());
    }

    // ------------------------------------------------------------------
    // clear
    // ------------------------------------------------------------------

    @Test
    @DisplayName("clear removes all entries but keeps statistics")
    void clearKeepsStatistics() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.get("a");       // hit
        cache.get("zzz");     // miss

        cache.clear();

        assertEquals(0, cache.size());
        assertTrue(cache.keysInOrder().isEmpty());
        assertFalse(cache.containsKey("a"));
        assertEquals(1, cache.hits());
        assertEquals(1, cache.misses());
    }

    @Test
    @DisplayName("cache is usable after clear")
    void usableAfterClear() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.clear();

        cache.put("c", 3);
        cache.put("d", 4);
        cache.put("e", 5);
        assertEquals(List.of("c", "d", "e"), cache.keysInOrder());
        assertEquals(3, cache.size());

        cache.put("f", 6);
        assertEquals(List.of("d", "e", "f"), cache.keysInOrder());
    }

    // ------------------------------------------------------------------
    // keysInOrder
    // ------------------------------------------------------------------

    @Test
    @DisplayName("keysInOrder returns keys from least to most recently used")
    void keysInOrderLeastToMost() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.get("b"); // order: a, c, b
        assertEquals(List.of("a", "c", "b"), cache.keysInOrder());
    }

    @Test
    @DisplayName("keysInOrder on an empty cache returns an empty list")
    void keysInOrderEmpty() {
        assertTrue(cache.keysInOrder().isEmpty());
    }

    @Test
    @DisplayName("keysInOrder returns an unmodifiable snapshot")
    void keysInOrderIsUnmodifiable() {
        cache.put("a", 1);
        List<String> keys = cache.keysInOrder();
        assertThrows(UnsupportedOperationException.class, () -> keys.add("b"));
        assertThrows(UnsupportedOperationException.class, () -> keys.remove(0));
        assertThrows(UnsupportedOperationException.class, () -> keys.clear());
    }

    @Test
    @DisplayName("keysInOrder snapshot is independent of later mutations")
    void keysInOrderIsSnapshot() {
        cache.put("a", 1);
        cache.put("b", 2);
        List<String> snapshot = cache.keysInOrder();
        cache.put("c", 3);
        assertEquals(List.of("a", "b"), snapshot);
        assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
    }

    // ------------------------------------------------------------------
    // statistics
    // ------------------------------------------------------------------

    @Test
    @DisplayName("hitRate is 0.0 when get was never called")
    void hitRateZeroWithoutLookups() {
        assertEquals(0.0, cache.hitRate(), 0.0);
    }

    @Test
    @DisplayName("hitRate is computed as hits / (hits + misses)")
    void hitRateComputation() {
        cache.put("a", 1);
        cache.put("b", 2);

        cache.get("a");   // hit
        cache.get("b");   // hit
        cache.get("zzz"); // miss

        assertEquals(2, cache.hits());
        assertEquals(1, cache.misses());
        assertEquals(2.0 / 3.0, cache.hitRate(), 1e-9);
    }

    @Test
    @DisplayName("hitRate is 1.0 when all lookups hit")
    void hitRateAllHits() {
        cache.put("a", 1);
        cache.get("a");
        cache.get("a");
        assertEquals(1.0, cache.hitRate(), 0.0);
    }

    @Test
    @DisplayName("hitRate is 0.0 when all lookups miss")
    void hitRateAllMisses() {
        cache.get("x");
        cache.get("y");
        assertEquals(0.0, cache.hitRate(), 0.0);
    }

    @Test
    @DisplayName("peek, containsKey and put do not change statistics")
    void nonGetOperationsDoNotChangeStats() {
        cache.put("a", 1);
        cache.peek("a");
        cache.peek("missing");
        cache.containsKey("a");
        cache.containsKey("missing");
        cache.put("a", 2);

        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());
        assertEquals(0.0, cache.hitRate(), 0.0);
    }

    // ------------------------------------------------------------------
    // size / capacity
    // ------------------------------------------------------------------

    @Test
    @DisplayName("size and capacity reflect the current state")
    void sizeAndCapacity() {
        assertEquals(0, cache.size());
        assertEquals(3, cache.capacity());

        cache.put("a", 1);
        cache.put("b", 2);
        assertEquals(2, cache.size());
        assertEquals(3, cache.capacity());

        cache.remove("a");
        assertEquals(1, cache.size());
    }

    @Test
    @DisplayName("eviction keeps size stable at capacity")
    void sizeStaysAtCapacity() {
        LruCache<String, Integer> c = new LruCache<>(2);
        c.put("a", 1);
        c.put("b", 2);
        c.put("c", 3);
        c.put("d", 4);
        assertEquals(2, c.size());
    }

    // ------------------------------------------------------------------
    // null handling
    // ------------------------------------------------------------------

    @Test
    @DisplayName("get/peek/containsKey/remove reject null keys")
    void nullKeyRejectedForReadOperations() {
        assertThrows(NullPointerException.class, () -> cache.get(null));
        assertThrows(NullPointerException.class, () -> cache.peek(null));
        assertThrows(NullPointerException.class, () -> cache.containsKey(null));
        assertThrows(NullPointerException.class, () -> cache.remove(null));
    }

    @Test
    @DisplayName("put rejects null keys and null values")
    void putRejectsNulls() {
        assertThrows(NullPointerException.class, () -> cache.put(null, 1));
        assertThrows(NullPointerException.class, () -> cache.put("a", null));
        assertThrows(NullPointerException.class, () -> cache.put(null, null));
        assertEquals(0, cache.size());
    }

    @Test
    @DisplayName("null rejection does not alter statistics or contents")
    void nullRejectionLeavesStateUnchanged() {
        cache.put("a", 1);
        assertThrows(NullPointerException.class, () -> cache.get(null));
        assertThrows(NullPointerException.class, () -> cache.put("b", null));

        assertEquals(1, cache.size());
        assertEquals(List.of("a"), cache.keysInOrder());
        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());
    }

    // ------------------------------------------------------------------
    // eviction order with a single-slot cache
    // ------------------------------------------------------------------

    @Test
    @DisplayName("single-slot cache evicts the previous entry on every new put")
    void singleSlotCacheEvictionOrder() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> c = new LruCache<>(1, (k, v) -> evicted.add(k + "=" + v));

        c.put("a", 1);
        c.put("b", 2);
        c.put("c", 3);

        assertEquals(List.of("a=1", "b=2"), evicted);
        assertEquals(1, c.size());
        assertEquals(List.of("c"), c.keysInOrder());
    }

    @Test
    @DisplayName("single-slot cache put on the same key replaces without eviction")
    void singleSlotCacheReplaceWithoutEviction() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> c = new LruCache<>(1, (k, v) -> evicted.add(k + "=" + v));

        c.put("a", 1);
        assertEquals(1, c.put("a", 2));

        assertTrue(evicted.isEmpty());
        assertEquals(1, c.size());
        assertEquals(2, c.peek("a"));
    }
}
