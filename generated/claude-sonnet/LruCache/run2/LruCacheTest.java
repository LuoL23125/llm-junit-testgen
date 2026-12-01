package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LruCacheTest {

    private List<String> evicted;
    private BiConsumer<String, Integer> listener;

    @BeforeEach
    void setUp() {
        evicted = new ArrayList<>();
        listener = (k, v) -> evicted.add(k + "=" + v);
    }

    private LruCache<String, Integer> cacheWithListener(int capacity) {
        return new LruCache<>(capacity, listener);
    }

    // ---------- Construction ----------

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -100, Integer.MIN_VALUE})
    void constructorRejectsInvalidCapacity(int capacity) {
        assertThrows(IllegalArgumentException.class, () -> new LruCache<String, Integer>(capacity));
        assertThrows(IllegalArgumentException.class,
                () -> new LruCache<String, Integer>(capacity, listener));
    }

    @Test
    void constructorAcceptsMinimumCapacity() {
        LruCache<String, Integer> cache = new LruCache<>(1);
        assertEquals(1, cache.capacity());
        assertEquals(0, cache.size());
        assertTrue(cache.keysInOrder().isEmpty());
    }

    @Test
    void newCacheHasZeroStats() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());
        assertEquals(0.0, cache.hitRate());
    }

    @Test
    void constructorWithNullListenerIsAllowed() {
        LruCache<String, Integer> cache = new LruCache<>(1, null);
        cache.put("a", 1);
        cache.put("b", 2);
        assertEquals(List.of("b"), cache.keysInOrder());
    }

    // ---------- Basic put/get ----------

    @Test
    void putAndGetBasic() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        assertNull(cache.put("a", 1));
        assertEquals(1, cache.get("a"));
        assertEquals(1, cache.size());
    }

    @Test
    void getMissingReturnsNull() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        assertNull(cache.get("missing"));
    }

    @Test
    void putReplacesValueAndReturnsPrevious() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        assertEquals(1, cache.put("a", 2));
        assertEquals(2, cache.get("a"));
        assertEquals(1, cache.size());
    }

    @Test
    void putNewKeyReturnsNull() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        assertNull(cache.put("a", 1));
        assertNull(cache.put("b", 2));
    }

    // ---------- Recency ----------

    @Test
    void keysInOrderReflectsInsertionOrder() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
    }

    @Test
    void getHitMovesToMostRecent() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.get("a");
        assertEquals(List.of("b", "c", "a"), cache.keysInOrder());
    }

    @Test
    void getOnMostRecentKeepsOrder() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.get("b");
        assertEquals(List.of("a", "b"), cache.keysInOrder());
    }

    @Test
    void getMissDoesNotChangeOrder() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.get("zzz");
        assertEquals(List.of("a", "b"), cache.keysInOrder());
    }

    @Test
    void putExistingKeyMovesToMostRecent() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.put("a", 10);
        assertEquals(List.of("b", "c", "a"), cache.keysInOrder());
    }

    @Test
    void peekDoesNotChangeRecency() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        cache.put("b", 2);
        assertEquals(1, cache.peek("a"));
        assertEquals(List.of("a", "b"), cache.keysInOrder());
    }

    @Test
    void peekMissingReturnsNull() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        assertNull(cache.peek("nope"));
    }

    @Test
    void containsKeyDoesNotChangeRecency() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        cache.put("b", 2);
        assertTrue(cache.containsKey("a"));
        assertFalse(cache.containsKey("z"));
        assertEquals(List.of("a", "b"), cache.keysInOrder());
    }

    @Test
    void sizeDoesNotChangeRecency() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.size();
        assertEquals(List.of("a", "b"), cache.keysInOrder());
    }

    // ---------- Eviction ----------

    @Test
    void putIntoFullCacheEvictsLeastRecentlyUsed() {
        LruCache<String, Integer> cache = cacheWithListener(2);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        assertFalse(cache.containsKey("a"));
        assertEquals(List.of("b", "c"), cache.keysInOrder());
        assertEquals(2, cache.size());
        assertEquals(List.of("a=1"), evicted);
    }

    @Test
    void getProtectsEntryFromEviction() {
        LruCache<String, Integer> cache = cacheWithListener(2);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.get("a");
        cache.put("c", 3);
        assertTrue(cache.containsKey("a"));
        assertFalse(cache.containsKey("b"));
        assertEquals(List.of("b=2"), evicted);
    }

    @Test
    void peekDoesNotProtectFromEviction() {
        LruCache<String, Integer> cache = cacheWithListener(2);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.peek("a");
        cache.put("c", 3);
        assertFalse(cache.containsKey("a"));
        assertEquals(List.of("a=1"), evicted);
    }

    @Test
    void replacingExistingKeyInFullCacheDoesNotEvictOrNotify() {
        LruCache<String, Integer> cache = cacheWithListener(2);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("a", 100);
        assertEquals(2, cache.size());
        assertTrue(evicted.isEmpty());
        assertEquals(List.of("b", "a"), cache.keysInOrder());
    }

    @Test
    void replacingExistingKeyProtectsItFromNextEviction() {
        LruCache<String, Integer> cache = cacheWithListener(2);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("a", 3);
        cache.put("c", 4);
        assertEquals(List.of("b=2"), evicted);
        assertEquals(List.of("a", "c"), cache.keysInOrder());
    }

    @Test
    void capacityOneEvictsOnEveryNewKey() {
        LruCache<String, Integer> cache = cacheWithListener(1);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        assertEquals(List.of("a=1", "b=2"), evicted);
        assertEquals(List.of("c"), cache.keysInOrder());
        assertEquals(1, cache.size());
    }

    @Test
    void capacityOneReplaceSameKeyDoesNotEvict() {
        LruCache<String, Integer> cache = cacheWithListener(1);
        cache.put("a", 1);
        cache.put("a", 2);
        assertTrue(evicted.isEmpty());
        assertEquals(2, cache.get("a"));
    }

    @Test
    void sizeNeverExceedsCapacity() {
        LruCache<Integer, Integer> cache = new LruCache<>(5);
        for (int i = 0; i < 100; i++) {
            cache.put(i, i);
            assertTrue(cache.size() <= 5);
        }
        assertEquals(5, cache.size());
        assertEquals(List.of(95, 96, 97, 98, 99), cache.keysInOrder());
    }

    @Test
    void evictionOrderFollowsRecency() {
        LruCache<String, Integer> cache = cacheWithListener(3);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.get("a");
        cache.get("b");
        cache.put("d", 4);
        cache.put("e", 5);
        assertEquals(List.of("c=3", "a=1"), evicted);
        assertEquals(List.of("b", "d", "e"), cache.keysInOrder());
    }

    // ---------- Remove ----------

    @Test
    void removeReturnsValueAndRemovesEntry() {
        LruCache<String, Integer> cache = cacheWithListener(3);
        cache.put("a", 1);
        cache.put("b", 2);
        assertEquals(1, cache.remove("a"));
        assertFalse(cache.containsKey("a"));
        assertEquals(1, cache.size());
        assertEquals(List.of("b"), cache.keysInOrder());
        assertTrue(evicted.isEmpty());
    }

    @Test
    void removeMissingReturnsNull() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        assertNull(cache.remove("zzz"));
        assertEquals(1, cache.size());
    }

    @Test
    void removeMiddleEntryKeepsOrderConsistent() {
        LruCache<String, Integer> cache = new LruCache<>(5);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.remove("b");
        assertEquals(List.of("a", "c"), cache.keysInOrder());
    }

    @Test
    void removeThenReinsertWorks() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.remove("a");
        assertNull(cache.put("a", 2));
        assertEquals(2, cache.get("a"));
        assertEquals(List.of("a"), cache.keysInOrder());
    }

    @Test
    void removeFreesSpaceSoNoEviction() {
        LruCache<String, Integer> cache = cacheWithListener(2);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.remove("a");
        cache.put("c", 3);
        assertTrue(evicted.isEmpty());
        assertEquals(List.of("b", "c"), cache.keysInOrder());
    }

    @Test
    void removeDoesNotAffectStats() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.remove("a");
        cache.remove("nope");
        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());
    }

    // ---------- Clear ----------

    @Test
    void clearRemovesAllEntriesWithoutListener() {
        LruCache<String, Integer> cache = cacheWithListener(3);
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
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        cache.get("a");
        cache.get("b");
        cache.clear();
        assertEquals(1, cache.hits());
        assertEquals(1, cache.misses());
        assertEquals(0.5, cache.hitRate());
    }

    @Test
    void cacheIsUsableAfterClear() {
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
    void clearOnEmptyCacheIsNoOp() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.clear();
        assertEquals(0, cache.size());
    }

    // ---------- Resize ----------

    @Test
    void resizeRejectsInvalidCapacity() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        assertThrows(IllegalArgumentException.class, () -> cache.resize(0));
        assertThrows(IllegalArgumentException.class, () -> cache.resize(-5));
        assertEquals(3, cache.capacity());
    }

    @Test
    void invalidResizeDoesNotEvict() {
        LruCache<String, Integer> cache = cacheWithListener(3);
        cache.put("a", 1);
        cache.put("b", 2);
        assertThrows(IllegalArgumentException.class, () -> cache.resize(0));
        assertEquals(2, cache.size());
        assertTrue(evicted.isEmpty());
    }

    @Test
    void shrinkEvictsLeastRecentEntriesAndNotifies() {
        LruCache<String, Integer> cache = cacheWithListener(4);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.put("d", 4);
        cache.resize(2);
        assertEquals(2, cache.capacity());
        assertEquals(2, cache.size());
        assertEquals(List.of("c", "d"), cache.keysInOrder());
        assertEquals(List.of("a=1", "b=2"), evicted);
    }

    @Test
    void shrinkToOne() {
        LruCache<String, Integer> cache = cacheWithListener(3);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.resize(1);
        assertEquals(List.of("c"), cache.keysInOrder());
        assertEquals(List.of("a=1", "b=2"), evicted);
    }

    @Test
    void shrinkRespectsRecencyFromGet() {
        LruCache<String, Integer> cache = cacheWithListener(3);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.get("a");
        cache.resize(1);
        assertEquals(List.of("a"), cache.keysInOrder());
        assertEquals(List.of("b=2", "c=3"), evicted);
    }

    @Test
    void shrinkToLargerThanSizeEvictsNothing() {
        LruCache<String, Integer> cache = cacheWithListener(5);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.resize(3);
        assertEquals(3, cache.capacity());
        assertEquals(2, cache.size());
        assertTrue(evicted.isEmpty());
    }

    @Test
    void shrinkToExactSizeEvictsNothing() {
        LruCache<String, Integer> cache = cacheWithListener(5);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.resize(2);
        assertEquals(2, cache.size());
        assertTrue(evicted.isEmpty());
    }

    @Test
    void growAllowsMoreEntries() {
        LruCache<String, Integer> cache = cacheWithListener(2);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.resize(4);
        cache.put("c", 3);
        cache.put("d", 4);
        assertEquals(4, cache.size());
        assertEquals(List.of("a", "b", "c", "d"), cache.keysInOrder());
        assertTrue(evicted.isEmpty());
    }

    @Test
    void resizeToSameCapacityIsNoOp() {
        LruCache<String, Integer> cache = cacheWithListener(2);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.resize(2);
        assertEquals(2, cache.size());
        assertTrue(evicted.isEmpty());
    }

    @Test
    void putAfterShrinkEvictsAccordingToNewCapacity() {
        LruCache<String, Integer> cache = cacheWithListener(3);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.resize(2);
        cache.put("d", 4);
        assertEquals(List.of("a=1", "b=2", "c=3"), evicted);
        assertEquals(List.of("d"), cache.keysInOrder());
    }

    // ---------- Statistics ----------

    @Test
    void getCountsHitsAndMisses() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        cache.get("a");
        cache.get("a");
        cache.get("b");
        assertEquals(2, cache.hits());
        assertEquals(1, cache.misses());
        assertEquals(2.0 / 3.0, cache.hitRate(), 1e-9);
    }

    @Test
    void onlyGetAffectsStats() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        cache.peek("a");
        cache.peek("zzz");
        cache.containsKey("a");
        cache.containsKey("zzz");
        cache.size();
        cache.keysInOrder();
        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());
        assertEquals(0.0, cache.hitRate());
    }

    @Test
    void hitRateAllHits() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        cache.get("a");
        cache.get("a");
        assertEquals(1.0, cache.hitRate());
    }

    @Test
    void hitRateAllMisses() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.get("a");
        cache.get("b");
        assertEquals(0.0, cache.hitRate());
        assertEquals(2, cache.misses());
    }

    @Test
    void getOfEvictedKeyIsMiss() {
        LruCache<String, Integer> cache = new LruCache<>(1);
        cache.put("a", 1);
        cache.put("b", 2);
        assertNull(cache.get("a"));
        assertEquals(1, cache.misses());
    }

    // ---------- keysInOrder snapshot ----------

    @Test
    void keysInOrderIsUnmodifiable() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        List<String> keys = cache.keysInOrder();
        assertThrows(UnsupportedOperationException.class, () -> keys.add("x"));
        assertThrows(UnsupportedOperationException.class, () -> keys.remove(0));
        assertThrows(UnsupportedOperationException.class, keys::clear);
    }

    @Test
    void keysInOrderIsSnapshot() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        List<String> before = cache.keysInOrder();
        cache.put("b", 2);
        assertEquals(List.of("a"), before);
        assertEquals(List.of("a", "b"), cache.keysInOrder());
        assertNotSame(before, cache.keysInOrder());
    }

    // ---------- Null handling ----------

    @Test
    void nullKeyThrowsNpe() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        assertThrows(NullPointerException.class, () -> cache.get(null));
        assertThrows(NullPointerException.class, () -> cache.peek(null));
        assertThrows(NullPointerException.class, () -> cache.containsKey(null));
        assertThrows(NullPointerException.class, () -> cache.put(null, 1));
        assertThrows(NullPointerException.class, () -> cache.remove(null));
    }

    @Test
    void nullValueThrowsNpe() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        assertThrows(NullPointerException.class, () -> cache.put("a", null));
        assertEquals(0, cache.size());
    }

    @Test
    void nullValueOnExistingKeyDoesNotModifyEntry() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        cache.put("a", 1);
        assertThrows(NullPointerException.class, () -> cache.put("a", null));
        assertEquals(1, cache.peek("a"));
    }

    @Test
    void nullGetDoesNotAffectStats() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        assertThrows(NullPointerException.class, () -> cache.get(null));
        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());
    }

    // ---------- Misc ----------

    @Test
    void worksWithNonStringKeysUsingEquals() {
        LruCache<Integer, String> cache = new LruCache<>(2);
        cache.put(1, "one");
        cache.put(2, "two");
        assertEquals("one", cache.get(1));
        assertEquals("two", cache.peek(2));
        assertTrue(cache.containsKey(1));
    }

    @Test
    void capacityAccessorReflectsConstructor() {
        assertEquals(7, new LruCache<String, Integer>(7).capacity());
    }
}
