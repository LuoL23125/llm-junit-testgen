package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LruCacheTest {

    private static final double DELTA = 1e-9;

    private List<String> evictions;
    private BiConsumer<String, Integer> recorder;

    @BeforeEach
    void setUp() {
        evictions = new ArrayList<>();
        recorder = (k, v) -> evictions.add(k + "=" + v);
    }

    @Nested
    @DisplayName("Construction")
    class Construction {

        @Test
        void newCacheIsEmptyWithGivenCapacity() {
            LruCache<String, Integer> cache = new LruCache<>(3);
            assertEquals(0, cache.size());
            assertEquals(3, cache.capacity());
            assertTrue(cache.keysInOrder().isEmpty());
            assertEquals(0L, cache.hits());
            assertEquals(0L, cache.misses());
            assertEquals(0.0, cache.hitRate(), DELTA);
        }

        @Test
        void capacityOfOneIsAllowed() {
            LruCache<String, Integer> cache = new LruCache<>(1, recorder);
            assertEquals(1, cache.capacity());
        }

        @ParameterizedTest
        @ValueSource(ints = {0, -1, -100, Integer.MIN_VALUE})
        void invalidCapacityThrows(int capacity) {
            assertThrows(IllegalArgumentException.class, () -> new LruCache<String, Integer>(capacity));
        }

        @ParameterizedTest
        @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
        void invalidCapacityWithListenerThrows(int capacity) {
            assertThrows(IllegalArgumentException.class, () -> new LruCache<>(capacity, recorder));
        }

        @Test
        void nullListenerIsAllowedAndEvictionStillWorks() {
            LruCache<String, Integer> cache = new LruCache<>(1, null);
            cache.put("a", 1);
            assertDoesNotThrow(() -> cache.put("b", 2));
            assertFalse(cache.containsKey("a"));
            assertEquals(2, cache.peek("b"));
            assertEquals(1, cache.size());
        }
    }

    @Nested
    @DisplayName("put / get / peek / containsKey")
    class BasicOperations {

        @Test
        void putNewKeyReturnsNull() {
            LruCache<String, Integer> cache = new LruCache<>(2);
            assertNull(cache.put("a", 1));
            assertEquals(1, cache.size());
            assertTrue(cache.containsKey("a"));
        }

        @Test
        void putExistingKeyReturnsPreviousValueAndReplaces() {
            LruCache<String, Integer> cache = new LruCache<>(2);
            cache.put("a", 1);
            assertEquals(1, cache.put("a", 10));
            assertEquals(10, cache.peek("a"));
            assertEquals(1, cache.size());
        }

        @Test
        void getReturnsValueForPresentKey() {
            LruCache<String, Integer> cache = new LruCache<>(2);
            cache.put("a", 1);
            assertEquals(1, cache.get("a"));
        }

        @Test
        void getReturnsNullForAbsentKey() {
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
            assertFalse(cache.containsKey("a"));
            cache.put("a", 1);
            assertTrue(cache.containsKey("a"));
        }
    }

    @Nested
    @DisplayName("Recency")
    class Recency {

        @Test
        void keysInOrderIsLeastToMostRecentByInsertion() {
            LruCache<String, Integer> cache = new LruCache<>(3);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
        }

        @Test
        void getHitMakesEntryMostRecent() {
            LruCache<String, Integer> cache = new LruCache<>(3);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            cache.get("a");
            assertEquals(List.of("b", "c", "a"), cache.keysInOrder());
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
        void putReplacingValueMakesEntryMostRecent() {
            LruCache<String, Integer> cache = new LruCache<>(3);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            cache.put("a", 100);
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
        void peekDoesNotChangeRecency() {
            LruCache<String, Integer> cache = new LruCache<>(2, recorder);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.peek("a");
            assertEquals(List.of("a", "b"), cache.keysInOrder());
            cache.put("c", 3);
            assertEquals(List.of("a=1"), evictions);
            assertEquals(List.of("b", "c"), cache.keysInOrder());
        }

        @Test
        void containsKeyDoesNotChangeRecency() {
            LruCache<String, Integer> cache = new LruCache<>(2, recorder);
            cache.put("a", 1);
            cache.put("b", 2);
            assertTrue(cache.containsKey("a"));
            cache.put("c", 3);
            assertEquals(List.of("a=1"), evictions);
        }

        @Test
        void sizeAndKeysInOrderDoNotChangeRecency() {
            LruCache<String, Integer> cache = new LruCache<>(2, recorder);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.size();
            cache.keysInOrder();
            cache.put("c", 3);
            assertEquals(List.of("a=1"), evictions);
        }
    }

    @Nested
    @DisplayName("Eviction")
    class Eviction {

        @Test
        void putIntoFullCacheEvictsLeastRecentAndNotifiesListener() {
            LruCache<String, Integer> cache = new LruCache<>(2, recorder);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            assertEquals(List.of("a=1"), evictions);
            assertEquals(2, cache.size());
            assertFalse(cache.containsKey("a"));
            assertEquals(List.of("b", "c"), cache.keysInOrder());
        }

        @Test
        void getProtectsEntryFromEviction() {
            LruCache<String, Integer> cache = new LruCache<>(2, recorder);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.get("a");
            cache.put("c", 3);
            assertEquals(List.of("b=2"), evictions);
            assertTrue(cache.containsKey("a"));
            assertFalse(cache.containsKey("b"));
        }

        @Test
        void replacingExistingKeyInFullCacheDoesNotEvict() {
            LruCache<String, Integer> cache = new LruCache<>(2, recorder);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("a", 11);
            assertTrue(evictions.isEmpty());
            assertEquals(2, cache.size());
            assertEquals(11, cache.peek("a"));
        }

        @Test
        void listenerReceivesCurrentValueAfterReplacement() {
            LruCache<String, Integer> cache = new LruCache<>(2, recorder);
            cache.put("a", 1);
            cache.put("a", 5);
            cache.put("b", 2);
            cache.put("c", 3);
            assertEquals(List.of("a=5"), evictions);
        }

        @Test
        void capacityOneEvictsOnEveryNewKey() {
            LruCache<String, Integer> cache = new LruCache<>(1, recorder);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            assertEquals(List.of("a=1", "b=2"), evictions);
            assertEquals(List.of("c"), cache.keysInOrder());
            assertEquals(1, cache.size());
        }

        @Test
        void multipleEvictionsInOrder() {
            LruCache<String, Integer> cache = new LruCache<>(2, recorder);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            cache.put("d", 4);
            assertEquals(List.of("a=1", "b=2"), evictions);
            assertEquals(List.of("c", "d"), cache.keysInOrder());
        }

        @Test
        void removeDoesNotNotifyListener() {
            LruCache<String, Integer> cache = new LruCache<>(2, recorder);
            cache.put("a", 1);
            cache.remove("a");
            assertTrue(evictions.isEmpty());
        }

        @Test
        void clearDoesNotNotifyListener() {
            LruCache<String, Integer> cache = new LruCache<>(2, recorder);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.clear();
            assertTrue(evictions.isEmpty());
        }

        @Test
        void putAfterRemoveInFullCacheDoesNotEvict() {
            LruCache<String, Integer> cache = new LruCache<>(2, recorder);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.remove("a");
            cache.put("c", 3);
            assertTrue(evictions.isEmpty());
            assertEquals(List.of("b", "c"), cache.keysInOrder());
        }
    }

    @Nested
    @DisplayName("remove")
    class Remove {

        @Test
        void removePresentKeyReturnsValue() {
            LruCache<String, Integer> cache = new LruCache<>(3);
            cache.put("a", 1);
            cache.put("b", 2);
            assertEquals(1, cache.remove("a"));
            assertFalse(cache.containsKey("a"));
            assertEquals(1, cache.size());
            assertEquals(List.of("b"), cache.keysInOrder());
        }

        @Test
        void removeAbsentKeyReturnsNull() {
            LruCache<String, Integer> cache = new LruCache<>(3);
            cache.put("a", 1);
            assertNull(cache.remove("x"));
            assertEquals(1, cache.size());
        }

        @Test
        void removeMiddleKeepsOrderOfOthers() {
            LruCache<String, Integer> cache = new LruCache<>(3);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            cache.remove("b");
            assertEquals(List.of("a", "c"), cache.keysInOrder());
        }

        @Test
        void removeTwiceReturnsNullSecondTime() {
            LruCache<String, Integer> cache = new LruCache<>(3);
            cache.put("a", 1);
            assertEquals(1, cache.remove("a"));
            assertNull(cache.remove("a"));
        }

        @Test
        void removeDoesNotAffectStats() {
            LruCache<String, Integer> cache = new LruCache<>(3);
            cache.put("a", 1);
            cache.remove("a");
            cache.remove("b");
            assertEquals(0L, cache.hits());
            assertEquals(0L, cache.misses());
        }
    }

    @Nested
    @DisplayName("resize")
    class Resize {

        @Test
        void shrinkingEvictsLeastRecentEntriesInOrder() {
            LruCache<String, Integer> cache = new LruCache<>(4, recorder);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            cache.put("d", 4);
            cache.get("a");
            cache.resize(2);
            assertEquals(2, cache.capacity());
            assertEquals(2, cache.size());
            assertEquals(List.of("b=2", "c=3"), evictions);
            assertEquals(List.of("d", "a"), cache.keysInOrder());
        }

        @Test
        void shrinkingToOne() {
            LruCache<String, Integer> cache = new LruCache<>(3, recorder);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            cache.resize(1);
            assertEquals(List.of("a=1", "b=2"), evictions);
            assertEquals(List.of("c"), cache.keysInOrder());
        }

        @Test
        void shrinkingAboveSizeDoesNotEvict() {
            LruCache<String, Integer> cache = new LruCache<>(5, recorder);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.resize(2);
            assertTrue(evictions.isEmpty());
            assertEquals(2, cache.capacity());
            assertEquals(2, cache.size());
        }

        @Test
        void growingAllowsMoreEntries() {
            LruCache<String, Integer> cache = new LruCache<>(2, recorder);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.resize(3);
            cache.put("c", 3);
            assertTrue(evictions.isEmpty());
            assertEquals(3, cache.size());
            cache.put("d", 4);
            assertEquals(List.of("a=1"), evictions);
        }

        @Test
        void resizeToSameCapacityIsNoOp() {
            LruCache<String, Integer> cache = new LruCache<>(2, recorder);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.resize(2);
            assertTrue(evictions.isEmpty());
            assertEquals(List.of("a", "b"), cache.keysInOrder());
        }

        @Test
        void resizeEmptyCache() {
            LruCache<String, Integer> cache = new LruCache<>(5, recorder);
            cache.resize(1);
            assertEquals(1, cache.capacity());
            assertEquals(0, cache.size());
            assertTrue(evictions.isEmpty());
        }

        @ParameterizedTest
        @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
        void invalidResizeThrowsAndLeavesCacheUnchanged(int newCapacity) {
            LruCache<String, Integer> cache = new LruCache<>(3, recorder);
            cache.put("a", 1);
            cache.put("b", 2);
            assertThrows(IllegalArgumentException.class, () -> cache.resize(newCapacity));
            assertEquals(3, cache.capacity());
            assertEquals(List.of("a", "b"), cache.keysInOrder());
            assertTrue(evictions.isEmpty());
        }
    }

    @Nested
    @DisplayName("clear")
    class Clear {

        @Test
        void clearRemovesAllEntries() {
            LruCache<String, Integer> cache = new LruCache<>(3);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.clear();
            assertEquals(0, cache.size());
            assertTrue(cache.keysInOrder().isEmpty());
            assertFalse(cache.containsKey("a"));
            assertEquals(3, cache.capacity());
        }

        @Test
        void clearKeepsStatistics() {
            LruCache<String, Integer> cache = new LruCache<>(3);
            cache.put("a", 1);
            cache.get("a");
            cache.get("b");
            cache.clear();
            assertEquals(1L, cache.hits());
            assertEquals(1L, cache.misses());
            assertEquals(0.5, cache.hitRate(), DELTA);
        }

        @Test
        void cacheIsUsableAfterClear() {
            LruCache<String, Integer> cache = new LruCache<>(2, recorder);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.clear();
            cache.put("c", 3);
            cache.put("d", 4);
            cache.put("e", 5);
            assertEquals(List.of("c=3"), evictions);
            assertEquals(List.of("d", "e"), cache.keysInOrder());
        }

        @Test
        void clearOnEmptyCache() {
            LruCache<String, Integer> cache = new LruCache<>(2);
            assertDoesNotThrow(cache::clear);
            assertEquals(0, cache.size());
        }
    }

    @Nested
    @DisplayName("Statistics")
    class Statistics {

        @Test
        void getCountsHitsAndMisses() {
            LruCache<String, Integer> cache = new LruCache<>(3);
            cache.put("a", 1);
            cache.get("a");
            cache.get("x");
            cache.get("a");
            assertEquals(2L, cache.hits());
            assertEquals(1L, cache.misses());
            assertEquals(2.0 / 3.0, cache.hitRate(), DELTA);
        }

        @Test
        void allMissesGivesZeroHitRate() {
            LruCache<String, Integer> cache = new LruCache<>(3);
            cache.get("x");
            cache.get("y");
            assertEquals(0L, cache.hits());
            assertEquals(2L, cache.misses());
            assertEquals(0.0, cache.hitRate(), DELTA);
        }

        @Test
        void allHitsGivesHitRateOne() {
            LruCache<String, Integer> cache = new LruCache<>(3);
            cache.put("a", 1);
            cache.get("a");
            cache.get("a");
            assertEquals(1.0, cache.hitRate(), DELTA);
        }

        @Test
        void peekContainsKeyAndPutDoNotAffectStats() {
            LruCache<String, Integer> cache = new LruCache<>(3);
            cache.put("a", 1);
            cache.put("a", 2);
            cache.peek("a");
            cache.peek("x");
            cache.containsKey("a");
            cache.containsKey("x");
            assertEquals(0L, cache.hits());
            assertEquals(0L, cache.misses());
            assertEquals(0.0, cache.hitRate(), DELTA);
        }

        @Test
        void getOfEvictedKeyIsMiss() {
            LruCache<String, Integer> cache = new LruCache<>(1);
            cache.put("a", 1);
            cache.put("b", 2);
            assertNull(cache.get("a"));
            assertEquals(1L, cache.misses());
        }

        @Test
        void getWithNullKeyDoesNotCountAsMiss() {
            LruCache<String, Integer> cache = new LruCache<>(1);
            assertThrows(NullPointerException.class, () -> cache.get(null));
            assertEquals(0L, cache.misses());
            assertEquals(0L, cache.hits());
        }
    }

    @Nested
    @DisplayName("keysInOrder snapshot")
    class KeysInOrder {

        @Test
        void returnedListIsUnmodifiable() {
            LruCache<String, Integer> cache = new LruCache<>(2);
            cache.put("a", 1);
            List<String> keys = cache.keysInOrder();
            assertThrows(UnsupportedOperationException.class, () -> keys.add("b"));
            assertThrows(UnsupportedOperationException.class, () -> keys.remove(0));
            assertThrows(UnsupportedOperationException.class, keys::clear);
        }

        @Test
        void emptyListIsUnmodifiable() {
            LruCache<String, Integer> cache = new LruCache<>(2);
            List<String> keys = cache.keysInOrder();
            assertThrows(UnsupportedOperationException.class, () -> keys.add("b"));
        }

        @Test
        void returnedListIsSnapshot() {
            LruCache<String, Integer> cache = new LruCache<>(3);
            cache.put("a", 1);
            cache.put("b", 2);
            List<String> snapshot = cache.keysInOrder();
            cache.put("c", 3);
            cache.get("a");
            cache.remove("b");
            assertEquals(List.of("a", "b"), snapshot);
            assertEquals(List.of("c", "a"), cache.keysInOrder());
        }
    }

    @Nested
    @DisplayName("Null handling")
    class NullHandling {

        private LruCache<String, Integer> cache;

        @BeforeEach
        void init() {
            cache = new LruCache<>(2, recorder);
            cache.put("a", 1);
        }

        @Test
        void getNullKeyThrows() {
            assertThrows(NullPointerException.class, () -> cache.get(null));
        }

        @Test
        void peekNullKeyThrows() {
            assertThrows(NullPointerException.class, () -> cache.peek(null));
        }

        @Test
        void containsKeyNullThrows() {
            assertThrows(NullPointerException.class, () -> cache.containsKey(null));
        }

        @Test
        void putNullKeyThrows() {
            assertThrows(NullPointerException.class, () -> cache.put(null, 1));
            assertEquals(1, cache.size());
        }

        @Test
        void putNullValueThrowsForNewKey() {
            assertThrows(NullPointerException.class, () -> cache.put("b", null));
            assertFalse(cache.containsKey("b"));
            assertEquals(1, cache.size());
        }

        @Test
        void putNullValueThrowsForExistingKeyAndKeepsOldValue() {
            assertThrows(NullPointerException.class, () -> cache.put("a", null));
            assertEquals(1, cache.peek("a"));
        }

        @Test
        void putNullValueIntoFullCacheDoesNotEvict() {
            cache.put("b", 2);
            assertThrows(NullPointerException.class, () -> cache.put("c", null));
            assertTrue(evictions.isEmpty());
            assertEquals(List.of("a", "b"), cache.keysInOrder());
        }

        @Test
        void removeNullKeyThrows() {
            assertThrows(NullPointerException.class, () -> cache.remove(null));
            assertEquals(1, cache.size());
        }
    }
}
