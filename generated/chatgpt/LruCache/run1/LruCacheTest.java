package edu.neu.testgen;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LruCacheTest {

    @Test
    void constructorInitializesEmptyCache() {
        LruCache<String, Integer> cache = new LruCache<>(3);

        assertEquals(3, cache.capacity());
        assertEquals(0, cache.size());
        assertTrue(cache.keysInOrder().isEmpty());
        assertEquals(0L, cache.hits());
        assertEquals(0L, cache.misses());
        assertEquals(0.0, cache.hitRate());
    }

    @Test
    void constructorAcceptsCapacityOfOne() {
        LruCache<Integer, String> cache = new LruCache<>(1);

        assertEquals(1, cache.capacity());
        assertEquals(0, cache.size());
    }

    @Test
    void constructorRejectsZeroOrNegativeCapacity() {
        assertThrows(IllegalArgumentException.class,
                () -> new LruCache<>(0));
        assertThrows(IllegalArgumentException.class,
                () -> new LruCache<>(-1));
        assertThrows(IllegalArgumentException.class,
                () -> new LruCache<>(Integer.MIN_VALUE));
    }

    @Test
    void constructorAcceptsOptionalEvictionListener() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> cache =
                new LruCache<>(2, (key, value) -> evicted.add(key + ":" + value));

        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);

        assertEquals(List.of("a:1"), evicted);
        assertEquals(List.of("b", "c"), cache.keysInOrder());
    }

    @Test
    void putAndGetStoreAndRetrieveValues() {
        LruCache<String, Integer> cache = new LruCache<>(3);

        assertNull(cache.put("a", 1));
        assertNull(cache.put("b", 2));
        assertEquals(1, cache.get("a"));
        assertEquals(2, cache.get("b"));

        assertEquals(2, cache.size());
        assertEquals(1, cache.hits());
        assertEquals(0, cache.misses());
    }

    @Test
    void putExistingKeyReturnsPreviousValueAndUpdatesRecency() {
        LruCache<String, Integer> cache = new LruCache<>(3);

        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);

        assertEquals(1, cache.put("a", 10));

        assertEquals(10, cache.peek("a"));
        assertEquals(List.of("b", "c", "a"), cache.keysInOrder());
        assertEquals(3, cache.size());
    }

    @Test
    void putExistingKeyDoesNotInvokeEvictionListener() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> cache =
                new LruCache<>(2, (key, value) -> evicted.add(key + ":" + value));

        cache.put("a", 1);
        cache.put("b", 2);

        assertEquals(1, cache.put("a", 10));
        assertTrue(evicted.isEmpty());
        assertEquals(2, cache.size());
    }

    @Test
    void getHitMovesEntryToMostRecentlyUsedPosition() {
        LruCache<String, Integer> cache = new LruCache<>(3);

        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);

        assertEquals(1, cache.get("a"));
        assertEquals(List.of("b", "c", "a"), cache.keysInOrder());
    }

    @Test
    void getMissReturnsNullAndUpdatesMissStatistics() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);

        assertNull(cache.get("missing"));
        assertEquals(0L, cache.hits());
        assertEquals(1L, cache.misses());
        assertEquals(0.0, cache.hitRate());
    }

    @Test
    void repeatedGetsUpdateStatisticsAndHitRate() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);

        assertEquals(1, cache.get("a"));
        assertEquals(1, cache.get("a"));
        assertNull(cache.get("missing"));
        assertNull(cache.get("another"));

        assertEquals(2L, cache.hits());
        assertEquals(2L, cache.misses());
        assertEquals(0.5, cache.hitRate());
    }

    @Test
    void hitRateIsZeroBeforeAnyGetCalls() {
        LruCache<String, Integer> cache = new LruCache<>(2);

        cache.put("a", 1);
        cache.peek("a");
        cache.containsKey("a");
        cache.size();
        cache.keysInOrder();

        assertEquals(0L, cache.hits());
        assertEquals(0L, cache.misses());
        assertEquals(0.0, cache.hitRate());
    }

    @Test
    void peekDoesNotChangeRecencyOrStatistics() {
        LruCache<String, Integer> cache = new LruCache<>(3);

        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);

        assertEquals(1, cache.peek("a"));
        assertNull(cache.peek("missing"));

        assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
        assertEquals(0L, cache.hits());
        assertEquals(0L, cache.misses());
    }

    @Test
    void containsKeyDoesNotChangeRecencyOrStatistics() {
        LruCache<String, Integer> cache = new LruCache<>(2);

        cache.put("a", 1);
        cache.put("b", 2);

        assertTrue(cache.containsKey("a"));
        assertFalse(cache.containsKey("missing"));

        assertEquals(List.of("a", "b"), cache.keysInOrder());
        assertEquals(0L, cache.hits());
        assertEquals(0L, cache.misses());
    }

    @Test
    void putEvictsLeastRecentlyUsedEntryWhenFull() {
        LruCache<String, Integer> cache = new LruCache<>(2);

        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);

        assertEquals(2, cache.size());
        assertFalse(cache.containsKey("a"));
        assertTrue(cache.containsKey("b"));
        assertTrue(cache.containsKey("c"));
        assertEquals(List.of("b", "c"), cache.keysInOrder());
    }

    @Test
    void getChangesWhichEntryIsEvicted() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> cache =
                new LruCache<>(2, (key, value) -> evicted.add(key + ":" + value));

        cache.put("a", 1);
        cache.put("b", 2);
        assertEquals(1, cache.get("a"));
        cache.put("c", 3);

        assertEquals(List.of("b:2"), evicted);
        assertEquals(List.of("a", "c"), cache.keysInOrder());
    }

    @Test
    void evictionListenerReceivesEvictedKeyAndValue() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> cache =
                new LruCache<>(1, (key, value) -> evicted.add(key + ":" + value));

        cache.put("first", 10);
        cache.put("second", 20);

        assertEquals(List.of("first:10"), evicted);
        assertEquals(20, cache.peek("second"));
    }

    @Test
    void cacheWorksWithoutEvictionListener() {
        LruCache<Integer, String> cache = new LruCache<>(1);

        cache.put(1, "one");
        cache.put(2, "two");

        assertEquals(1, cache.size());
        assertNull(cache.peek(1));
        assertEquals("two", cache.get(2));
    }

    @Test
    void removeReturnsValueAndDoesNotInvokeListener() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> cache =
                new LruCache<>(3, (key, value) -> evicted.add(key + ":" + value));

        cache.put("a", 1);
        cache.put("b", 2);

        assertEquals(1, cache.remove("a"));
        assertNull(cache.remove("a"));
        assertEquals(1, cache.size());
        assertFalse(cache.containsKey("a"));
        assertTrue(evicted.isEmpty());
        assertEquals(List.of("b"), cache.keysInOrder());
    }

    @Test
    void removeDoesNotChangeRemainingEntryOrder() {
        LruCache<String, Integer> cache = new LruCache<>(4);

        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.put("d", 4);

        assertEquals(2, cache.remove("b"));
        assertEquals(List.of("a", "c", "d"), cache.keysInOrder());

        assertEquals(3, cache.remove("c"));
        assertEquals(List.of("a", "d"), cache.keysInOrder());
    }

    @Test
    void resizeLargerCapacityPreservesEntriesAndOrder() {
        LruCache<String, Integer> cache = new LruCache<>(2);

        cache.put("a", 1);
        cache.put("b", 2);
        cache.resize(5);

        assertEquals(5, cache.capacity());
        assertEquals(2, cache.size());
        assertEquals(List.of("a", "b"), cache.keysInOrder());

        cache.put("c", 3);
        assertTrue(cache.containsKey("a"));
    }

    @Test
    void resizeSmallerCapacityEvictsLeastRecentlyUsedEntries() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> cache =
                new LruCache<>(4, (key, value) -> evicted.add(key + ":" + value));

        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.put("d", 4);

        cache.resize(2);

        assertEquals(2, cache.capacity());
        assertEquals(2, cache.size());
        assertEquals(List.of("c", "d"), cache.keysInOrder());
        assertEquals(List.of("a:1", "b:2"), evicted);
    }

    @Test
    void resizeUsesCurrentRecencyOrder() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> cache =
                new LruCache<>(3, (key, value) -> evicted.add(key));

        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        cache.get("a");

        cache.resize(2);

        assertEquals(List.of("b"), evicted);
        assertEquals(List.of("c", "a"), cache.keysInOrder());
    }

    @Test
    void resizeToSameCapacityDoesNotEvictEntries() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> cache =
                new LruCache<>(2, (key, value) -> evicted.add(key));

        cache.put("a", 1);
        cache.put("b", 2);
        cache.resize(2);

        assertTrue(evicted.isEmpty());
        assertEquals(List.of("a", "b"), cache.keysInOrder());
    }

    @Test
    void resizeRejectsZeroOrNegativeCapacityWithoutChangingCache() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.put("b", 2);

        assertThrows(IllegalArgumentException.class, () -> cache.resize(0));
        assertThrows(IllegalArgumentException.class, () -> cache.resize(-1));

        assertEquals(2, cache.capacity());
        assertEquals(2, cache.size());
        assertEquals(List.of("a", "b"), cache.keysInOrder());
    }

    @Test
    void clearRemovesAllEntriesWithoutCallingListener() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> cache =
                new LruCache<>(3, (key, value) -> evicted.add(key + ":" + value));

        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);

        cache.clear();

        assertEquals(0, cache.size());
        assertTrue(cache.keysInOrder().isEmpty());
        assertTrue(evicted.isEmpty());
        assertEquals(3, cache.capacity());
    }

    @Test
    void clearPreservesStatistics() {
        LruCache<String, Integer> cache = new LruCache<>(2);

        cache.put("a", 1);
        assertEquals(1, cache.get("a"));
        assertNull(cache.get("missing"));

        cache.clear();

        assertEquals(1L, cache.hits());
        assertEquals(1L, cache.misses());
        assertEquals(0.5, cache.hitRate());

        assertNull(cache.get("a"));
        assertEquals(1L, cache.hits());
        assertEquals(2L, cache.misses());
    }

    @Test
    void cacheCanBeReusedAfterClear() {
        LruCache<String, Integer> cache = new LruCache<>(2);

        cache.put("a", 1);
        cache.put("b", 2);
        cache.clear();

        assertNull(cache.put("c", 3));
        assertNull(cache.put("d", 4));

        assertEquals(2, cache.size());
        assertEquals(List.of("c", "d"), cache.keysInOrder());
        assertEquals(3, cache.get("c"));
    }

    @Test
    void keysInOrderReturnsLeastToMostRecentlyUsedSnapshot() {
        LruCache<String, Integer> cache = new LruCache<>(3);

        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);

        List<String> snapshot = cache.keysInOrder();
        assertEquals(List.of("a", "b", "c"), snapshot);

        cache.get("a");
        cache.put("d", 4);

        assertEquals(List.of("a", "b", "c"), snapshot);
        assertEquals(List.of("c", "a", "d"), cache.keysInOrder());
    }

    @Test
    void keysInOrderReturnsUnmodifiableList() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.put("b", 2);

        List<String> keys = cache.keysInOrder();

        assertThrows(UnsupportedOperationException.class,
                () -> keys.add("c"));
        assertThrows(UnsupportedOperationException.class,
                () -> keys.remove("a"));
        assertThrows(UnsupportedOperationException.class,
                keys::clear);

        assertEquals(List.of("a", "b"), cache.keysInOrder());
    }

    @Test
    void nullKeysAreRejectedByAllKeyOperations() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);

        assertThrows(NullPointerException.class, () -> cache.get(null));
        assertThrows(NullPointerException.class, () -> cache.peek(null));
        assertThrows(NullPointerException.class, () -> cache.containsKey(null));
        assertThrows(NullPointerException.class, () -> cache.put(null, 2));
        assertThrows(NullPointerException.class, () -> cache.remove(null));

        assertEquals(1, cache.size());
        assertEquals(List.of("a"), cache.keysInOrder());
    }

    @Test
    void nullValuesAreRejectedByPut() {
        LruCache<String, Integer> cache = new LruCache<>(2);

        assertThrows(NullPointerException.class, () -> cache.put("a", null));
        assertEquals(0, cache.size());
        assertFalse(cache.containsKey("a"));
    }

    @Test
    void rejectedNullPutDoesNotReplaceExistingValue() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);

        assertThrows(NullPointerException.class, () -> cache.put("a", null));

        assertEquals(1, cache.peek("a"));
        assertEquals(List.of("a"), cache.keysInOrder());
        assertEquals(1, cache.size());
    }

    @Test
    void nullOperationsDoNotChangeStatistics() {
        LruCache<String, Integer> cache = new LruCache<>(2);

        assertThrows(NullPointerException.class, () -> cache.get(null));
        assertThrows(NullPointerException.class, () -> cache.peek(null));
        assertThrows(NullPointerException.class, () -> cache.containsKey(null));

        assertEquals(0L, cache.hits());
        assertEquals(0L, cache.misses());
    }

    @Test
    void capacityOneEvictsEveryPreviousEntry() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> cache =
                new LruCache<>(1, (key, value) -> evicted.add(key + ":" + value));

        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);

        assertEquals(List.of("a:1", "b:2"), evicted);
        assertEquals(List.of("c"), cache.keysInOrder());
        assertEquals(1, cache.size());
    }

    @Test
    void replacingMostRecentEntryKeepsCorrectOrder() {
        LruCache<String, Integer> cache = new LruCache<>(3);

        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);

        assertEquals(3, cache.put("c", 30));
        assertEquals(List.of("a", "b", "c"), cache.keysInOrder());

        assertEquals(2, cache.put("b", 20));
        assertEquals(List.of("a", "c", "b"), cache.keysInOrder());
    }

    @Test
    void repeatedRemovalAndClearOnEmptyCacheAreSafe() {
        LruCache<String, Integer> cache = new LruCache<>(2);

        assertNull(cache.remove("missing"));
        cache.clear();
        cache.clear();

        assertEquals(0, cache.size());
        assertTrue(cache.keysInOrder().isEmpty());
        assertNull(cache.remove("missing"));
    }

    @Test
    void getAfterRemovalCountsAsMiss() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);

        assertEquals(1, cache.remove("a"));
        assertNull(cache.get("a"));

        assertEquals(0L, cache.hits());
        assertEquals(1L, cache.misses());
        assertEquals(0.0, cache.hitRate());
    }

    @Test
    void containsKeyAndPeekReflectReplacementAndRemoval() {
        LruCache<String, Integer> cache = new LruCache<>(2);

        cache.put("a", 1);
        assertTrue(cache.containsKey("a"));
        assertEquals(1, cache.peek("a"));

        assertEquals(1, cache.put("a", 2));
        assertTrue(cache.containsKey("a"));
        assertEquals(2, cache.peek("a"));

        assertEquals(2, cache.remove("a"));
        assertFalse(cache.containsKey("a"));
        assertNull(cache.peek("a"));
    }

    @Test
    void integerKeysAndStringValuesWorkNormally() {
        LruCache<Integer, String> cache = new LruCache<>(3);

        cache.put(10, "ten");
        cache.put(20, "twenty");
        cache.put(30, "thirty");

        assertEquals("twenty", cache.get(20));
        assertEquals(List.of(10, 30, 20), cache.keysInOrder());

        cache.put(40, "forty");

        assertFalse(cache.containsKey(10));
        assertEquals(Arrays.asList(30, 20, 40), cache.keysInOrder());
    }

    @Test
    void operationsThatDoNotLookupDoNotChangeStatistics() {
        LruCache<String, Integer> cache = new LruCache<>(2);

        cache.put("a", 1);
        cache.put("b", 2);
        cache.containsKey("a");
        cache.peek("b");
        cache.remove("a");
        cache.resize(3);
        cache.clear();

        assertEquals(0L, cache.hits());
        assertEquals(0L, cache.misses());
        assertEquals(0.0, cache.hitRate());
    }
}
