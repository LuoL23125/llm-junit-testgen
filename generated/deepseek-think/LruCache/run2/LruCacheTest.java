package edu.neu.testgen;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
    // Construction / capacity
    // ------------------------------------------------------------------

    @Test
    @DisplayName("constructor rejects capacity < 1")
    void constructorRejectsNonPositiveCapacity() {
        assertThrows(IllegalArgumentException.class, () -> new LruCache<String, Integer>(0));
        assertThrows(IllegalArgumentException.class, () -> new LruCache<String, Integer>(-5));
        assertThrows(IllegalArgumentException.class,
                () -> new LruCache<String, Integer>(0, (k, v) -> { }));
    }

    @Test
    @DisplayName("capacity 1 is allowed")
    void capacityOneIsAllowed() {
        LruCache<String, Integer> single = new LruCache<>(1);
        assertEquals(1, single.capacity());
        single.put("a", 1);
        assertEquals(Integer.valueOf(1), single.get("a"));
        single.put("b", 2);
        assertEquals(1, single.size());
        assertFalse(single.containsKey("a"));
        assertEquals(Integer.valueOf(2), single.get("b"));
    }

    @Test
    @DisplayName("capacity() reflects the configured capacity")
    void capacityGetter() {
        assertEquals(3, cache.capacity());
        cache.resize(10);
        assertEquals(10, cache.capacity());
    }

    // ------------------------------------------------------------------
    // Null handling
    // ------------------------------------------------------------------

    @Test
    @DisplayName("null keys are rejected by all key-taking methods")
    void nullKeysRejected() {
        assertThrows(NullPointerException.class, () -> cache.get(null));
        assertThrows(NullPointerException.class, () -> cache.peek(null));
        assertThrows(NullPointerException.class, () -> cache.containsKey(null));
        assertThrows(NullPointerException.class, () -> cache.put(null, 1));
        assertThrows(NullPointerException.class, () -> cache.remove(null));
    }

    @Test
    @DisplayName("null values are rejected by put")
    void nullValueRejected() {
        assertThrows(NullPointerException.class, () -> cache.put("a", null));
        assertNull(cache.peek("a"));
        assertEquals(0, cache.size());
    }

    // ------------------------------------------------------------------
    // Basic put / get / peek / containsKey
    // ------------------------------------------------------------------

    @Test
    @DisplayName("put then get returns the stored value")
    void putThenGet() {
        assertNull(cache.put("a", 1));
        assertEquals(Integer.valueOf(1), cache.get("a"));
        assertEquals(1, cache.size());
    }

    @Test
    @DisplayName("get on an absent key returns null and counts a miss")
    void getMiss() {
        assertNull(cache.get("missing"));
        assertEquals(0L, cache.hits());
        assertEquals(1L, cache.misses());
        assertNull(cache.get("missing2"));
        assertEquals(0L, cache.hits());
        assertEquals(2L, cache.misses());
    }

    @Test
    @DisplayName("get on a present key counts a hit")
    void getHit() {
        cache.put("a", 1);
        assertEquals(Integer.valueOf(1), cache.get("a"));
        assertEquals(1L, cache.hits());
        assertEquals(0L, cache.misses());
    }

    @Test
    @DisplayName("peek returns value without touching recency or statistics")
    void peekDoesNotAffectRecencyOrStats() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        // order: a, b, c (least -> most recent)
        assertEquals(Integer.valueOf(1), cache.peek("a"));
        assertEquals(Integer.valueOf(2), cache.peek("b"));
        assertNull(cache.peek("zzz"));
        assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
        assertEquals(0L, cache.hits());
        assertEquals(0L, cache.misses());
    }

    @Test
    @DisplayName("containsKey does not touch recency or statistics")
    void containsKeyDoesNotAffectRecencyOrStats() {
        cache.put("a", 1);
        cache.put("b", 2);
        assertTrue(cache.containsKey("a"));
        assertFalse(cache.containsKey("nope"));
        assertEquals(List.of("a", "b"), cache.keysInOrder());
        assertEquals(0L, cache.hits());
        assertEquals(0L, cache.misses());
    }

    // ------------------------------------------------------------------
    // Recency
    // ------------------------------------------------------------------

    @Test
    @DisplayName("get promotes an entry to most recently used")
    void getPromotesToMostRecent() {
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
    @DisplayName("put with a new key makes it most recently used")
    void putNewKeyIsMostRecent() {
        cache.put("a", 1);
        cache.put("b", 2);
        assertEquals(List.of("a", "b"), cache.keysInOrder());
    }

    @Test
    @DisplayName("put with an existing key replaces value, returns old value and promotes")
    void putExistingKey() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        // order a, b, c

        Integer previous = cache.put("a", 100);
        assertEquals(Integer.valueOf(1), previous);
        assertEquals(3, cache.size());
        assertEquals(List.of("b", "c", "a"), cache.keysInOrder());
        assertEquals(Integer.valueOf(100), cache.get("a"));
    }

    @Test
    @DisplayName("replacing a value on a full cache does not evict")
    void replaceOnFullCacheDoesNotEvict() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> c = new LruCache<>(2, (k, v) -> evicted.add(k));
        c.put("a", 1);
        c.put("b", 2);
        c.put("a", 10);
        assertEquals(2, c.size());
        assertTrue(c.containsKey("a"));
        assertTrue(c.containsKey("b"));
        assertTrue(evicted.isEmpty());
    }

    @Test
    @DisplayName("get protects an entry from eviction")
    void getProtectsFromEviction() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.get("a"); // a becomes most recent; b is now LRU
        cache.put("d", 4); // evicts b
        assertFalse(cache.containsKey("b"));
        assertEquals(List.of("c", "a", "d"), cache.keysInOrder());
        assertEquals(3, cache.size());
    }

    // ------------------------------------------------------------------
    // Eviction + listener
    // ------------------------------------------------------------------

    @Test
    @DisplayName("put on a full cache evicts the least recently used entry")
    void evictsLeastRecentlyUsed() {
        LruCache<String, Integer> c = new LruCache<>(2);
        c.put("a", 1);
        c.put("b", 2);
        c.put("c", 3);
        assertEquals(2, c.size());
        assertFalse(c.containsKey("a"));
        assertEquals(List.of("b", "c"), c.keysInOrder());
    }

    @Test
    @DisplayName("eviction listener is notified with the evicted key and value")
    void evictionListenerNotified() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> c = new LruCache<>(2, (k, v) -> evicted.add(k + "=" + v));
        c.put("a", 1);
        c.put("b", 2);
        c.put("c", 3);
        assertEquals(List.of("a=1"), evicted);

        c.put("d", 4);
        assertEquals(List.of("a=1", "b=2"), evicted);
    }

    @Test
    @DisplayName("eviction listener is not called for remove, clear or replacement")
    void listenerNotCalledForRemoveClearOrReplace() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> c = new LruCache<>(3, (k, v) -> evicted.add(k));
        c.put("a", 1);
        c.put("b", 2);
        c.remove("a");
        c.put("b", 20); // replacement
        c.clear();
        assertTrue(evicted.isEmpty());
    }

    @Test
    @DisplayName("no listener is fine (null listener)")
    void nullListenerIsAccepted() {
        LruCache<String, Integer> c = new LruCache<>(1, null);
        c.put("a", 1);
        c.put("b", 2);
        assertFalse(c.containsKey("a"));
        assertEquals(1, c.size());
    }

    // ------------------------------------------------------------------
    // remove
    // ------------------------------------------------------------------

    @Test
    @DisplayName("remove returns the value and removes the entry")
    void removePresentKey() {
        cache.put("a", 1);
        cache.put("b", 2);
        assertEquals(Integer.valueOf(1), cache.remove("a"));
        assertEquals(1, cache.size());
        assertFalse(cache.containsKey("a"));
        assertEquals(List.of("b"), cache.keysInOrder());
    }

    @Test
    @DisplayName("remove on an absent key returns null and changes nothing")
    void removeAbsentKey() {
        cache.put("a", 1);
        assertNull(cache.remove("zzz"));
        assertEquals(1, cache.size());
        assertEquals(List.of("a"), cache.keysInOrder());
        assertEquals(0L, cache.hits());
        assertEquals(0L, cache.misses());
    }

    @Test
    @DisplayName("remove does not affect statistics")
    void removeDoesNotAffectStats() {
        cache.put("a", 1);
        cache.get("a");
        cache.get("missing");
        cache.remove("a");
        assertEquals(1L, cache.hits());
        assertEquals(1L, cache.misses());
    }

    @Test
    @DisplayName("removed slot can be reused without eviction")
    void removedSlotReusable() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.remove("b");
        cache.put("d", 4);
        assertEquals(3, cache.size());
        assertTrue(cache.containsKey("a"));
        assertTrue(cache.containsKey("c"));
        assertTrue(cache.containsKey("d"));
        assertEquals(List.of("a", "c", "d"), cache.keysInOrder());
    }

    // ------------------------------------------------------------------
    // resize
    // ------------------------------------------------------------------

    @Test
    @DisplayName("resize rejects capacity < 1")
    void resizeRejectsNonPositiveCapacity() {
        assertThrows(IllegalArgumentException.class, () -> cache.resize(0));
        assertThrows(IllegalArgumentException.class, () -> cache.resize(-3));
        assertEquals(3, cache.capacity());
    }

    @Test
    @DisplayName("shrinking evicts least recently used entries and notifies the listener")
    void resizeShrinkEvicts() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> c = new LruCache<>(5, (k, v) -> evicted.add(k));
        c.put("a", 1);
        c.put("b", 2);
        c.put("c", 3);
        c.put("d", 4);
        c.put("e", 5);
        c.get("a"); // order: b, c, d, e, a

        c.resize(2);

        assertEquals(2, c.capacity());
        assertEquals(2, c.size());
        assertEquals(List.of("b", "c", "d"), evicted);
        assertEquals(List.of("e", "a"), c.keysInOrder());
    }

    @Test
    @DisplayName("growing capacity does not evict anything")
    void resizeGrowKeepsEntries() {
        LruCache<String, Integer> c = new LruCache<>(2);
        c.put("a", 1);
        c.put("b", 2);
        c.resize(10);
        assertEquals(10, c.capacity());
        assertEquals(2, c.size());
        assertTrue(c.containsKey("a"));
        assertTrue(c.containsKey("b"));
    }

    @Test
    @DisplayName("resize to the same capacity is a no-op")
    void resizeToSameCapacity() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.resize(3);
        assertEquals(3, cache.capacity());
        assertEquals(2, cache.size());
        assertEquals(List.of("a", "b"), cache.keysInOrder());
    }

    @Test
    @DisplayName("resize down to 1 keeps only the most recently used entry")
    void resizeToOne() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.resize(1);
        assertEquals(1, cache.size());
        assertEquals(List.of("c"), cache.keysInOrder());
        assertEquals(Integer.valueOf(3), cache.peek("c"));
    }

    // ------------------------------------------------------------------
    // clear
    // ------------------------------------------------------------------

    @Test
    @DisplayName("clear removes all entries but keeps statistics")
    void clearRemovesEntriesKeepsStats() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.get("a");
        cache.get("nope");

        cache.clear();

        assertEquals(0, cache.size());
        assertTrue(cache.keysInOrder().isEmpty());
        assertFalse(cache.containsKey("a"));
        assertFalse(cache.containsKey("b"));
        assertEquals(1L, cache.hits());
        assertEquals(1L, cache.misses());
    }

    @Test
    @DisplayName("clear then put works and does not call the listener")
    void clearThenPutWorks() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> c = new LruCache<>(2, (k, v) -> evicted.add(k));
        c.put("a", 1);
        c.put("b", 2);
        c.clear();
        c.put("c", 3);
        c.put("d", 4);
        assertEquals(2, c.size());
        assertTrue(evicted.isEmpty());
        assertEquals(List.of("c", "d"), c.keysInOrder());
    }

    @Test
    @DisplayName("clear on an empty cache is harmless")
    void clearOnEmptyCache() {
        cache.clear();
        assertEquals(0, cache.size());
        assertTrue(cache.keysInOrder().isEmpty());
    }

    // ------------------------------------------------------------------
    // keysInOrder
    // ------------------------------------------------------------------

    @Test
    @DisplayName("keysInOrder returns least-to-most recently used and is unmodifiable")
    void keysInOrderUnmodifiable() {
        cache.put("a", 1);
        cache.put("b", 2);
        List<String> keys = cache.keysInOrder();
        assertEquals(List.of("a", "b"), keys);

        assertNotNull(keys);
        assertThrows(UnsupportedOperationException.class, () -> keys.add("c"));
        assertThrows(UnsupportedOperationException.class, () -> keys.remove(0));
        assertThrows(UnsupportedOperationException.class, () -> keys.clear());

        // snapshot: later mutations of the cache do not affect the returned list
        cache.put("c", 3);
        assertEquals(List.of("a", "b"), keys);
    }

    @Test
    @DisplayName("keysInOrder is empty for a new cache")
    void keysInOrderEmpty() {
        assertTrue(cache.keysInOrder().isEmpty());
    }

    // ------------------------------------------------------------------
    // Statistics
    // ------------------------------------------------------------------

    @Test
    @DisplayName("hitRate is 0.0 when get was never called")
    void hitRateWithNoLookups() {
        assertEquals(0.0, cache.hitRate(), 0.0);
        cache.put("a", 1);
        cache.peek("a");
        cache.containsKey("a");
        cache.remove("a");
        assertEquals(0.0, cache.hitRate(), 0.0);
    }

    @Test
    @DisplayName("hitRate is hits / (hits + misses)")
    void hitRateComputation() {
        cache.put("a", 1);
        cache.get("a");      // hit
        cache.get("a");      // hit
        cache.get("a");      // hit
        cache.get("nope");   // miss
        assertEquals(3L, cache.hits());
        assertEquals(1L, cache.misses());
        assertEquals(0.75, cache.hitRate(), 1e-9);
    }

    @Test
    @DisplayName("hitRate is 1.0 when all lookups hit")
    void hitRateAllHits() {
        cache.put("a", 1);
        cache.get("a");
        assertEquals(1.0, cache.hitRate(), 1e-9);
    }

    @Test
    @DisplayName("hitRate is 0.0 when all lookups miss")
    void hitRateAllMisses() {
        cache.get("a");
        cache.get("b");
        assertEquals(0.0, cache.hitRate(), 1e-9);
    }

    // ------------------------------------------------------------------
    // Scenario
    // ------------------------------------------------------------------

    @Nested
    class ScenarioTests {

        @Test
        @DisplayName("full LRU scenario with stats and eviction tracking")
        void fullScenario() {
            List<String> evicted = new ArrayList<>();
            LruCache<String, Integer> c = new LruCache<>(3, (k, v) -> evicted.add(k + ":" + v));

            assertNull(c.put("a", 1));
            assertNull(c.put("b", 2));
            assertNull(c.put("c", 3));
            assertEquals(List.of("a", "b", "c"), c.keysInOrder());

            assertEquals(Integer.valueOf(1), c.get("a"));   // hit, order b,c,a
            assertEquals(List.of("b", "c", "a"), c.keysInOrder());

            assertEquals(Integer.valueOf(2), c.put("b", 22)); // replace, order c,a,b
            assertEquals(List.of("c", "a", "b"), c.keysInOrder());

            assertNull(c.put("d", 4)); // evicts c
            assertEquals(List.of("c:3"), evicted);
            assertEquals(List.of("a", "b", "d"), c.keysInOrder());
            assertEquals(3, c.size());

            assertNull(c.get("c"));  // miss
            assertEquals(1L, c.hits());
            assertEquals(1L, c.misses());
            assertEquals(0.5, c.hitRate(), 1e-9);

            c.clear();
            assertEquals(0, c.size());
            assertEquals(1L, c.hits());
            assertEquals(1L, c.misses());
        }

        @Test
        @DisplayName("interleaved puts keep recency order consistent")
        void interleavedPuts() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.get("a");
            cache.put("c", 3);
            cache.put("d", 4); // evicts b (LRU)
            assertEquals(List.of("a", "c", "d"), cache.keysInOrder());
            assertFalse(cache.containsKey("b"));
            assertEquals(3, cache.size());
        }
    }
}
