package edu.neu.testgen;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LruCacheTest {

    private LruCache<String, Integer> cache;

    @BeforeEach
    void setUp() {
        cache = new LruCache<>(3);
    }

    @Test
    void constructorCreatesEmptyCacheWithSpecifiedCapacity() {
        assertEquals(3, cache.capacity());
        assertEquals(0, cache.size());
        assertTrue(cache.keysInOrder().isEmpty());
        assertEquals(0L, cache.hits());
        assertEquals(0L, cache.misses());
        assertEquals(0.0, cache.hitRate());
    }

    @Test
    void constructorRejectsZeroCapacity() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> new LruCache<String, Integer>(0)
        );

        assertTrue(exception.getMessage().contains("capacity must be >= 1"));
    }

    @Test
    void constructorRejectsNegativeCapacity() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new LruCache<String, Integer>(-1)
        );
    }

    @Test
    void constructorAcceptsEvictionListener() {
        List<String> evicted = new ArrayList<>();

        LruCache<String, Integer> listenerCache =
                new LruCache<>(2, (key, value) -> evicted.add(key + "=" + value));

        listenerCache.put("A", 1);
        listenerCache.put("B", 2);
        listenerCache.put("C", 3);

        assertEquals(List.of("A=1"), evicted);
        assertEquals(List.of("B", "C"), listenerCache.keysInOrder());
    }

    @Test
    void constructorAcceptsNullEvictionListener() {
        LruCache<String, Integer> nullListenerCache = new LruCache<>(1, null);

        assertNull(nullListenerCache.put("A", 1));
        assertNull(nullListenerCache.put("B", 2));
        assertEquals(1, nullListenerCache.size());
        assertEquals(Integer.valueOf(2), nullListenerCache.get("B"));
    }

    @Test
    void putAddsEntriesAndReturnsNullForNewKeys() {
        assertNull(cache.put("A", 1));
        assertNull(cache.put("B", 2));
        assertNull(cache.put("C", 3));

        assertEquals(3, cache.size());
        assertEquals(Integer.valueOf(1), cache.peek("A"));
        assertEquals(Integer.valueOf(2), cache.peek("B"));
        assertEquals(Integer.valueOf(3), cache.peek("C"));
        assertEquals(List.of("A", "B", "C"), cache.keysInOrder());
    }

    @Test
    void getReturnsExistingValueAndUpdatesRecency() {
        cache.put("A", 1);
        cache.put("B", 2);
        cache.put("C", 3);

        assertEquals(Integer.valueOf(1), cache.get("A"));
        assertEquals(List.of("B", "C", "A"), cache.keysInOrder());
        assertEquals(1L, cache.hits());
        assertEquals(0L, cache.misses());
    }

    @Test
    void getReturnsNullForMissingKeyAndRecordsMiss() {
        cache.put("A", 1);

        assertNull(cache.get("missing"));

        assertEquals(0L, cache.hits());
        assertEquals(1L, cache.misses());
        assertEquals(List.of("A"), cache.keysInOrder());
    }

    @Test
    void repeatedGetsUpdateStatistics() {
        cache.put("A", 1);

        assertEquals(Integer.valueOf(1), cache.get("A"));
        assertEquals(Integer.valueOf(1), cache.get("A"));
        assertNull(cache.get("B"));
        assertNull(cache.get("C"));

        assertEquals(2L, cache.hits());
        assertEquals(2L, cache.misses());
        assertEquals(0.5, cache.hitRate());
    }

    @Test
    void hitRateIsZeroBeforeAnyGet() {
        assertEquals(0.0, cache.hitRate());

        cache.put("A", 1);
        cache.peek("A");
        cache.containsKey("A");
        cache.size();
        cache.keysInOrder();

        assertEquals(0L, cache.hits());
        assertEquals(0L, cache.misses());
        assertEquals(0.0, cache.hitRate());
    }

    @Test
    void peekDoesNotChangeRecencyOrStatistics() {
        cache.put("A", 1);
        cache.put("B", 2);
        cache.put("C", 3);

        assertEquals(Integer.valueOf(1), cache.peek("A"));
        assertNull(cache.peek("missing"));

        assertEquals(List.of("A", "B", "C"), cache.keysInOrder());
        assertEquals(0L, cache.hits());
        assertEquals(0L, cache.misses());
    }

    @Test
    void containsKeyDoesNotChangeRecencyOrStatistics() {
        cache.put("A", 1);
        cache.put("B", 2);

        assertTrue(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertFalse(cache.containsKey("missing"));

        assertEquals(List.of("A", "B"), cache.keysInOrder());
        assertEquals(0L, cache.hits());
        assertEquals(0L, cache.misses());
    }

    @Test
    void replacingExistingKeyReturnsPreviousValueAndUpdatesRecency() {
        cache.put("A", 1);
        cache.put("B", 2);
        cache.put("C", 3);

        assertEquals(Integer.valueOf(1), cache.put("A", 10));

        assertEquals(3, cache.size());
        assertEquals(Integer.valueOf(10), cache.peek("A"));
        assertEquals(List.of("B", "C", "A"), cache.keysInOrder());
    }

    @Test
    void replacingExistingKeyDoesNotInvokeEvictionListener() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> listenerCache =
                new LruCache<>(2, (key, value) -> evicted.add(key + "=" + value));

        listenerCache.put("A", 1);
        listenerCache.put("B", 2);

        assertEquals(Integer.valueOf(1), listenerCache.put("A", 10));

        assertTrue(evicted.isEmpty());
        assertEquals(2, listenerCache.size());
        assertEquals(Integer.valueOf(10), listenerCache.peek("A"));
    }

    @Test
    void putEvictsLeastRecentlyUsedEntryWhenFull() {
        cache.put("A", 1);
        cache.put("B", 2);
        cache.put("C", 3);

        cache.put("D", 4);

        assertEquals(3, cache.size());
        assertFalse(cache.containsKey("A"));
        assertEquals(List.of("B", "C", "D"), cache.keysInOrder());
        assertEquals(Integer.valueOf(2), cache.get("B"));
        assertEquals(Integer.valueOf(3), cache.get("C"));
        assertEquals(Integer.valueOf(4), cache.get("D"));
    }

    @Test
    void getChangesWhichEntryIsEvicted() {
        cache.put("A", 1);
        cache.put("B", 2);
        cache.put("C", 3);

        assertEquals(Integer.valueOf(1), cache.get("A"));
        cache.put("D", 4);

        assertTrue(cache.containsKey("A"));
        assertFalse(cache.containsKey("B"));
        assertEquals(List.of("C", "A", "D"), cache.keysInOrder());
    }

    @Test
    void putEvictionNotifiesListenerWithEvictedKeyAndValue() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> listenerCache =
                new LruCache<>(2, (key, value) -> evicted.add(key + "=" + value));

        listenerCache.put("A", 1);
        listenerCache.put("B", 2);
        listenerCache.put("C", 3);
        listenerCache.put("D", 4);

        assertEquals(List.of("A=1", "B=2"), evicted);
        assertEquals(List.of("C", "D"), listenerCache.keysInOrder());
    }

    @Test
    void removeReturnsValueAndDoesNotNotifyListener() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> listenerCache =
                new LruCache<>(2, (key, value) -> evicted.add(key + "=" + value));

        listenerCache.put("A", 1);
        listenerCache.put("B", 2);

        assertEquals(Integer.valueOf(1), listenerCache.remove("A"));
        assertNull(listenerCache.remove("A"));

        assertEquals(1, listenerCache.size());
        assertFalse(listenerCache.containsKey("A"));
        assertEquals(List.of("B"), listenerCache.keysInOrder());
        assertTrue(evicted.isEmpty());
    }

    @Test
    void removeMostRecentlyUsedEntryPreservesRemainingOrder() {
        cache.put("A", 1);
        cache.put("B", 2);
        cache.put("C", 3);

        assertEquals(Integer.valueOf(3), cache.remove("C"));

        assertEquals(List.of("A", "B"), cache.keysInOrder());
        assertEquals(2, cache.size());
    }

    @Test
    void resizeIncreasesCapacityWithoutEviction() {
        cache.put("A", 1);
        cache.put("B", 2);
        cache.put("C", 3);

        cache.resize(5);

        assertEquals(5, cache.capacity());
        assertEquals(3, cache.size());
        assertEquals(List.of("A", "B", "C"), cache.keysInOrder());
    }

    @Test
    void resizeToSameCapacityPreservesEntries() {
        cache.put("A", 1);
        cache.put("B", 2);

        cache.resize(3);

        assertEquals(3, cache.capacity());
        assertEquals(2, cache.size());
        assertEquals(List.of("A", "B"), cache.keysInOrder());
    }

    @Test
    void resizeDownEvictsLeastRecentlyUsedEntriesInOrder() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> listenerCache =
                new LruCache<>(4, (key, value) -> evicted.add(key + "=" + value));

        listenerCache.put("A", 1);
        listenerCache.put("B", 2);
        listenerCache.put("C", 3);
        listenerCache.put("D", 4);
        listenerCache.get("B");

        listenerCache.resize(2);

        assertEquals(2, listenerCache.capacity());
        assertEquals(2, listenerCache.size());
        assertEquals(List.of("B", "D"), listenerCache.keysInOrder());
        assertEquals(List.of("A=1", "C=3"), evicted);
    }

    @Test
    void resizeToOneKeepsOnlyMostRecentlyUsedEntry() {
        cache.put("A", 1);
        cache.put("B", 2);
        cache.put("C", 3);

        cache.resize(1);

        assertEquals(1, cache.capacity());
        assertEquals(1, cache.size());
        assertEquals(List.of("C"), cache.keysInOrder());
    }

    @Test
    void resizeRejectsZeroCapacityWithoutChangingCache() {
        cache.put("A", 1);
        cache.put("B", 2);

        assertThrows(IllegalArgumentException.class, () -> cache.resize(0));

        assertEquals(3, cache.capacity());
        assertEquals(2, cache.size());
        assertEquals(List.of("A", "B"), cache.keysInOrder());
    }

    @Test
    void resizeRejectsNegativeCapacityWithoutChangingCache() {
        cache.put("A", 1);

        assertThrows(IllegalArgumentException.class, () -> cache.resize(-5));

        assertEquals(3, cache.capacity());
        assertEquals(List.of("A"), cache.keysInOrder());
    }

    @Test
    void clearRemovesAllEntriesWithoutCallingListener() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> listenerCache =
                new LruCache<>(3, (key, value) -> evicted.add(key + "=" + value));

        listenerCache.put("A", 1);
        listenerCache.put("B", 2);
        listenerCache.put("C", 3);

        listenerCache.clear();

        assertEquals(0, listenerCache.size());
        assertTrue(listenerCache.keysInOrder().isEmpty());
        assertNull(listenerCache.get("A"));
        assertTrue(evicted.isEmpty());
    }

    @Test
    void clearDoesNotResetStatistics() {
        cache.put("A", 1);
        cache.get("A");
        cache.get("missing");

        cache.clear();

        assertEquals(1L, cache.hits());
        assertEquals(1L, cache.misses());
        assertEquals(0.5, cache.hitRate());
        assertEquals(0, cache.size());

        assertNull(cache.get("A"));
        assertEquals(1L, cache.hits());
        assertEquals(2L, cache.misses());
    }

    @Test
    void clearCanBeCalledRepeatedly() {
        cache.put("A", 1);

        cache.clear();
        cache.clear();

        assertEquals(0, cache.size());
        assertTrue(cache.keysInOrder().isEmpty());

        assertNull(cache.put("B", 2));
        assertEquals(List.of("B"), cache.keysInOrder());
    }

    @Test
    void keysInOrderReturnsUnmodifiableSnapshot() {
        cache.put("A", 1);
        cache.put("B", 2);

        List<String> snapshot = cache.keysInOrder();

        assertThrows(UnsupportedOperationException.class, () -> snapshot.add("C"));
        assertThrows(UnsupportedOperationException.class, () -> snapshot.remove("A"));

        cache.get("A");
        cache.put("C", 3);

        assertEquals(List.of("A", "B"), snapshot);
        assertEquals(List.of("B", "A", "C"), cache.keysInOrder());
    }

    @Test
    void nullKeyIsRejectedByGet() {
        assertThrows(NullPointerException.class, () -> cache.get(null));
    }

    @Test
    void nullKeyIsRejectedByPeek() {
        assertThrows(NullPointerException.class, () -> cache.peek(null));
    }

    @Test
    void nullKeyIsRejectedByContainsKey() {
        assertThrows(NullPointerException.class, () -> cache.containsKey(null));
    }

    @Test
    void nullKeyIsRejectedByPut() {
        assertThrows(NullPointerException.class, () -> cache.put(null, 1));
    }

    @Test
    void nullValueIsRejectedByPut() {
        assertThrows(NullPointerException.class, () -> cache.put("A", null));

        assertEquals(0, cache.size());
        assertTrue(cache.keysInOrder().isEmpty());
    }

    @Test
    void nullKeyIsRejectedByRemove() {
        assertThrows(NullPointerException.class, () -> cache.remove(null));
    }

    @Test
    void rejectedNullPutDoesNotModifyExistingEntry() {
        cache.put("A", 1);

        assertThrows(NullPointerException.class, () -> cache.put("A", null));

        assertEquals(1, cache.size());
        assertEquals(Integer.valueOf(1), cache.peek("A"));
        assertEquals(List.of("A"), cache.keysInOrder());
    }

    @Test
    void capacityOneCacheEvictsPreviousEntryOnEveryNewPut() {
        LruCache<String, Integer> singleCache = new LruCache<>(1);

        assertNull(singleCache.put("A", 1));
        assertNull(singleCache.put("B", 2));

        assertEquals(1, singleCache.size());
        assertFalse(singleCache.containsKey("A"));
        assertEquals(Integer.valueOf(2), singleCache.get("B"));
    }

    @Test
    void capacityOneCacheCanReplaceExistingEntryWithoutEviction() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> singleCache =
                new LruCache<>(1, (key, value) -> evicted.add(key + "=" + value));

        singleCache.put("A", 1);

        assertEquals(Integer.valueOf(1), singleCache.put("A", 2));

        assertEquals(1, singleCache.size());
        assertEquals(Integer.valueOf(2), singleCache.peek("A"));
        assertTrue(evicted.isEmpty());
    }

    @Test
    void operationsOnEmptyCacheBehaveCorrectly() {
        assertNull(cache.get("A"));
        assertNull(cache.peek("A"));
        assertNull(cache.remove("A"));
        assertFalse(cache.containsKey("A"));

        cache.clear();
        cache.resize(2);

        assertEquals(0, cache.size());
        assertEquals(2, cache.capacity());
        assertTrue(cache.keysInOrder().isEmpty());
        assertEquals(1L, cache.misses());
    }

    @Test
    void getOnEmptyCacheIncrementsMissesOnly() {
        assertNull(cache.get("A"));
        assertNull(cache.get("B"));

        assertEquals(0L, cache.hits());
        assertEquals(2L, cache.misses());
        assertEquals(0.0, cache.hitRate());
    }

    @Test
    void hitRateReflectsMixedHitsAndMisses() {
        cache.put("A", 1);
        cache.put("B", 2);

        cache.get("A");
        cache.get("missing");
        cache.get("B");

        assertEquals(2L, cache.hits());
        assertEquals(1L, cache.misses());
        assertEquals(2.0 / 3.0, cache.hitRate(), 1e-12);
    }

    @Test
    void putAndPeekDoNotAffectStatistics() {
        cache.put("A", 1);
        cache.put("B", 2);
        cache.peek("A");
        cache.containsKey("B");
        cache.remove("A");
        cache.resize(4);
        cache.clear();

        assertEquals(0L, cache.hits());
        assertEquals(0L, cache.misses());
        assertEquals(0.0, cache.hitRate());
    }

    @Test
    void getAndPutExistingKeyPreserveCorrectOrderAcrossMultipleOperations() {
        cache.put("A", 1);
        cache.put("B", 2);
        cache.put("C", 3);

        assertEquals(Integer.valueOf(2), cache.get("B"));
        assertEquals(List.of("A", "C", "B"), cache.keysInOrder());

        assertEquals(Integer.valueOf(1), cache.put("A", 10));
        assertEquals(List.of("C", "B", "A"), cache.keysInOrder());

        assertEquals(Integer.valueOf(3), cache.get("C"));
        assertEquals(List.of("B", "A", "C"), cache.keysInOrder());

        cache.put("D", 4);

        assertEquals(List.of("A", "C", "D"), cache.keysInOrder());
        assertFalse(cache.containsKey("B"));
    }

    @Test
    void resizeThenInsertMaintainsCorrectCapacityAndRecency() {
        cache.put("A", 1);
        cache.put("B", 2);
        cache.put("C", 3);

        cache.resize(2);

        assertEquals(List.of("B", "C"), cache.keysInOrder());

        cache.put("D", 4);

        assertEquals(2, cache.size());
        assertEquals(List.of("C", "D"), cache.keysInOrder());
    }

    @Test
    void evictedEntryIsNoLongerAccessible() {
        cache.put("A", 1);
        cache.put("B", 2);
        cache.put("C", 3);
        cache.put("D", 4);

        assertNull(cache.get("A"));
        assertNull(cache.peek("A"));
        assertFalse(cache.containsKey("A"));
        assertEquals(1L, cache.misses());
    }

    @Test
    void removingEntryDoesNotChangeRecencyOfOtherEntries() {
        cache.put("A", 1);
        cache.put("B", 2);
        cache.put("C", 3);

        cache.remove("B");

        assertEquals(List.of("A", "C"), cache.keysInOrder());

        cache.put("D", 4);

        assertEquals(List.of("A", "C", "D"), cache.keysInOrder());
    }

    @Test
    void resizeEvictionListenerReceivesEntriesInLeastRecentOrder() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> listenerCache =
                new LruCache<>(5, (key, value) -> evicted.add(key + "=" + value));

        listenerCache.put("A", 1);
        listenerCache.put("B", 2);
        listenerCache.put("C", 3);
        listenerCache.put("D", 4);
        listenerCache.put("E", 5);

        listenerCache.get("A");
        listenerCache.get("C");

        listenerCache.resize(2);

        assertEquals(List.of("B=2", "D=4", "E=5"), evicted);
        assertEquals(List.of("A", "C"), listenerCache.keysInOrder());
    }

    @Test
    void removeThenPutSameKeyTreatsKeyAsNewEntry() {
        cache.put("A", 1);
        cache.put("B", 2);

        assertEquals(Integer.valueOf(1), cache.remove("A"));
        assertNull(cache.put("A", 10));

        assertEquals(List.of("B", "A"), cache.keysInOrder());
        assertEquals(Integer.valueOf(10), cache.peek("A"));
    }

    @Test
    void snapshotRemainsUnchangedAfterClear() {
        cache.put("A", 1);
        cache.put("B", 2);

        List<String> snapshot = cache.keysInOrder();

        cache.clear();

        assertEquals(List.of("A", "B"), snapshot);
        assertTrue(cache.keysInOrder().isEmpty());
    }

    @Test
    void evictionListenerCanRecordNullFreeKeyValuePairs() {
        List<String> evicted = new ArrayList<>();
        LruCache<String, Integer> listenerCache =
                new LruCache<>(1, (key, value) -> evicted.add(key + ":" + value));

        listenerCache.put("first", 10);
        listenerCache.put("second", 20);

        assertEquals(List.of("first:10"), evicted);
    }

    @Test
    void manyOperationsMaintainValidOrderAndSize() {
        LruCache<Integer, Integer> integerCache = new LruCache<>(4);

        for (int i = 0; i < 4; i++) {
            integerCache.put(i, i * 10);
        }

        integerCache.get(0);
        integerCache.get(2);
        integerCache.put(4, 40);
        integerCache.remove(1);
        integerCache.put(5, 50);
        integerCache.resize(3);
        integerCache.put(6, 60);

        assertEquals(3, integerCache.size());
        assertTrue(integerCache.size() <= integerCache.capacity());
        assertEquals(List.of(2, 5, 6), integerCache.keysInOrder());
        assertEquals(Integer.valueOf(20), integerCache.peek(2));
        assertEquals(Integer.valueOf(50), integerCache.peek(5));
        assertEquals(Integer.valueOf(60), integerCache.peek(6));
    }

    @Test
    void keysInOrderContainsEachEntryExactlyOnce() {
        cache.put("A", 1);
        cache.put("B", 2);
        cache.put("C", 3);
        cache.get("B");
        cache.put("A", 10);

        List<String> keys = cache.keysInOrder();

        assertEquals(3, keys.size());
        assertEquals(3, keys.stream().distinct().count());
        assertTrue(keys.containsAll(Arrays.asList("A", "B", "C")));
    }
}
