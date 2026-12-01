package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LruCacheTest {

    private static final double EPS = 1e-9;

    private List<String> evicted;
    private LruCache<String, Integer> cache;

    @BeforeEach
    void setUp() {
        evicted = new ArrayList<>();
        cache = new LruCache<>(3, (k, v) -> evicted.add(k + "=" + v));
    }

    // ------------------------------------------------------------------
    // Construction
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Construction")
    class Construction {

        @ParameterizedTest
        @ValueSource(ints = {0, -1, -100, Integer.MIN_VALUE})
        void singleArgConstructorRejectsInvalidCapacity(int capacity) {
            assertThrows(IllegalArgumentException.class, () -> new LruCache<String, Integer>(capacity));
        }

        @ParameterizedTest
        @ValueSource(ints = {0, -1, -100, Integer.MIN_VALUE})
        void twoArgConstructorRejectsInvalidCapacity(int capacity) {
            assertThrows(IllegalArgumentException.class,
                    () -> new LruCache<String, Integer>(capacity, (k, v) -> { }));
        }

        @ParameterizedTest
        @ValueSource(ints = {1, 2, 10, 1000})
        void validCapacityIsReported(int capacity) {
            LruCache<String, Integer> c = new LruCache<>(capacity);
            assertEquals(capacity, c.capacity());
            assertEquals(0, c.size());
            assertTrue(c.keysInOrder().isEmpty());
        }

        @Test
        void newCacheHasZeroStatistics() {
            LruCache<String, Integer> c = new LruCache<>(5);
            assertEquals(0L, c.hits());
            assertEquals(0L, c.misses());
            assertEquals(0.0, c.hitRate(), EPS);
        }

        @Test
        void nullListenerIsAllowedAndEvictionStillWorks() {
            LruCache<String, Integer> c = new LruCache<>(2, null);
            c.put("a", 1);
            c.put("b", 2);
            c.put("c", 3);
            assertEquals(2, c.size());
            assertFalse(c.containsKey("a"));
            assertEquals(List.of("b", "c"), c.keysInOrder());
            c.resize(1);
            assertEquals(List.of("c"), c.keysInOrder());
        }
    }

    // ------------------------------------------------------------------
    // put
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("put")
    class Put {

        @Test
        void putNewKeyReturnsNullAndStoresValue() {
            assertNull(cache.put("a", 1));
            assertEquals(1, cache.size());
            assertEquals(1, cache.peek("a"));
            assertTrue(cache.containsKey("a"));
        }

        @Test
        void putOrdersKeysFromLeastToMostRecent() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
        }

        @Test
        void putExistingKeyReturnsPreviousAndReplacesValue() {
            cache.put("a", 1);
            assertEquals(1, cache.put("a", 10));
            assertEquals(10, cache.peek("a"));
            assertEquals(1, cache.size());
        }

        @Test
        void putExistingKeyMakesItMostRecent() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            cache.put("a", 100);
            assertEquals(List.of("b", "c", "a"), cache.keysInOrder());
        }

        @Test
        void putExistingKeyInFullCacheDoesNotEvictOrNotify() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            cache.put("b", 20);
            assertEquals(3, cache.size());
            assertTrue(evicted.isEmpty());
            assertEquals(List.of("a", "c", "b"), cache.keysInOrder());
        }

        @Test
        void putNewKeyIntoFullCacheEvictsLeastRecent() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            assertNull(cache.put("d", 4));
            assertEquals(3, cache.size());
            assertFalse(cache.containsKey("a"));
            assertEquals(List.of("b", "c", "d"), cache.keysInOrder());
            assertEquals(List.of("a=1"), evicted);
        }

        @Test
        void listenerReceivesCurrentValueOfEvictedEntry() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            cache.put("b", 22); // b now MRU
            cache.put("a", 11); // a now MRU, c is LRU
            cache.put("d", 4);  // evicts c
            assertEquals(List.of("c=3"), evicted);
            cache.put("e", 5);  // evicts b with value 22
            assertEquals(List.of("c=3", "b=22"), evicted);
        }

        @Test
        void consecutiveEvictionsHappenInRecencyOrder() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            cache.put("d", 4);
            cache.put("e", 5);
            cache.put("f", 6);
            assertEquals(List.of("a=1", "b=2", "c=3"), evicted);
            assertEquals(List.of("d", "e", "f"), cache.keysInOrder());
        }

        @Test
        void putNullKeyThrows() {
            assertThrows(NullPointerException.class, () -> cache.put(null, 1));
            assertEquals(0, cache.size());
        }

        @Test
        void putNullValueThrows() {
            assertThrows(NullPointerException.class, () -> cache.put("a", null));
            assertEquals(0, cache.size());
            assertFalse(cache.containsKey("a"));
        }

        @Test
        void putNullValueForExistingKeyThrowsAndLeavesEntryUnchanged() {
            cache.put("a", 1);
            cache.put("b", 2);
            assertThrows(NullPointerException.class, () -> cache.put("a", null));
            assertEquals(1, cache.peek("a"));
            assertEquals(List.of("a", "b"), cache.keysInOrder());
        }

        @Test
        void putNullValueIntoFullCacheDoesNotEvict() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            assertThrows(NullPointerException.class, () -> cache.put("d", null));
            assertEquals(3, cache.size());
            assertTrue(evicted.isEmpty());
        }

        @Test
        void putDoesNotAffectStatistics() {
            cache.put("a", 1);
            cache.put("a", 2);
            assertEquals(0L, cache.hits());
            assertEquals(0L, cache.misses());
        }
    }

    // ------------------------------------------------------------------
    // get
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("get")
    class Get {

        @Test
        void getHitReturnsValueAndCountsHit() {
            cache.put("a", 1);
            assertEquals(1, cache.get("a"));
            assertEquals(1L, cache.hits());
            assertEquals(0L, cache.misses());
        }

        @Test
        void getMissReturnsNullAndCountsMiss() {
            assertNull(cache.get("missing"));
            assertEquals(0L, cache.hits());
            assertEquals(1L, cache.misses());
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
        void getHitProtectsEntryFromEviction() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            cache.get("a");
            cache.put("d", 4);
            assertTrue(cache.containsKey("a"));
            assertFalse(cache.containsKey("b"));
            assertEquals(List.of("b=2"), evicted);
        }

        @Test
        void getMissDoesNotChangeOrder() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.get("zzz");
            assertEquals(List.of("a", "b"), cache.keysInOrder());
        }

        @Test
        void getOnMostRecentEntryKeepsOrder() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.get("b");
            assertEquals(List.of("a", "b"), cache.keysInOrder());
        }

        @Test
        void getEvictedKeyIsMiss() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            cache.put("d", 4);
            assertNull(cache.get("a"));
            assertEquals(1L, cache.misses());
        }

        @Test
        void getNullKeyThrowsAndDoesNotCount() {
            assertThrows(NullPointerException.class, () -> cache.get(null));
            assertEquals(0L, cache.hits());
            assertEquals(0L, cache.misses());
        }
    }

    // ------------------------------------------------------------------
    // peek / containsKey
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("peek and containsKey")
    class PeekAndContains {

        @Test
        void peekReturnsValueOrNull() {
            cache.put("a", 1);
            assertEquals(1, cache.peek("a"));
            assertNull(cache.peek("b"));
        }

        @Test
        void peekDoesNotChangeRecencyOrStatistics() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            cache.peek("a");
            cache.peek("missing");
            assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
            assertEquals(0L, cache.hits());
            assertEquals(0L, cache.misses());
            cache.put("d", 4);
            assertFalse(cache.containsKey("a"));
            assertEquals(List.of("a=1"), evicted);
        }

        @Test
        void containsKeyReportsPresence() {
            cache.put("a", 1);
            assertTrue(cache.containsKey("a"));
            assertFalse(cache.containsKey("b"));
        }

        @Test
        void containsKeyDoesNotChangeRecencyOrStatistics() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.containsKey("a");
            cache.containsKey("missing");
            assertEquals(List.of("a", "b"), cache.keysInOrder());
            assertEquals(0L, cache.hits());
            assertEquals(0L, cache.misses());
        }

        @Test
        void peekNullKeyThrows() {
            assertThrows(NullPointerException.class, () -> cache.peek(null));
        }

        @Test
        void containsKeyNullKeyThrows() {
            assertThrows(NullPointerException.class, () -> cache.containsKey(null));
        }
    }

    // ------------------------------------------------------------------
    // remove
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("remove")
    class Remove {

        @Test
        void removePresentKeyReturnsValue() {
            cache.put("a", 1);
            cache.put("b", 2);
            assertEquals(1, cache.remove("a"));
            assertEquals(1, cache.size());
            assertFalse(cache.containsKey("a"));
            assertEquals(List.of("b"), cache.keysInOrder());
        }

        @Test
        void removeAbsentKeyReturnsNull() {
            cache.put("a", 1);
            assertNull(cache.remove("b"));
            assertEquals(1, cache.size());
        }

        @Test
        void removeTwiceReturnsNullSecondTime() {
            cache.put("a", 1);
            assertEquals(1, cache.remove("a"));
            assertNull(cache.remove("a"));
        }

        @Test
        void removeDoesNotNotifyListener() {
            cache.put("a", 1);
            cache.remove("a");
            assertTrue(evicted.isEmpty());
        }

        @Test
        void removeMiddleEntryKeepsOrderOfOthers() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            cache.remove("b");
            assertEquals(List.of("a", "c"), cache.keysInOrder());
        }

        @Test
        void removeFreesCapacitySoNextPutDoesNotEvict() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            cache.remove("b");
            cache.put("d", 4);
            assertEquals(3, cache.size());
            assertTrue(evicted.isEmpty());
            assertEquals(List.of("a", "c", "d"), cache.keysInOrder());
        }

        @Test
        void removedKeyCanBeReinserted() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.remove("a");
            assertNull(cache.put("a", 5));
            assertEquals(List.of("b", "a"), cache.keysInOrder());
            assertEquals(5, cache.peek("a"));
        }

        @Test
        void removeDoesNotAffectStatistics() {
            cache.put("a", 1);
            cache.remove("a");
            cache.remove("x");
            assertEquals(0L, cache.hits());
            assertEquals(0L, cache.misses());
        }

        @Test
        void removeNullKeyThrows() {
            assertThrows(NullPointerException.class, () -> cache.remove(null));
        }
    }

    // ------------------------------------------------------------------
    // resize
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("resize")
    class Resize {

        @Test
        void shrinkEvictsLeastRecentInOrderAndNotifies() {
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
        void shrinkRespectsRecencyFromGet() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            cache.get("a");
            cache.resize(2);
            assertEquals(List.of("c", "a"), cache.keysInOrder());
            assertEquals(List.of("b=2"), evicted);
        }

        @Test
        void shrinkWhenSizeAlreadyFitsDoesNotEvict() {
            cache.put("a", 1);
            cache.resize(2);
            assertEquals(2, cache.capacity());
            assertEquals(1, cache.size());
            assertTrue(evicted.isEmpty());
        }

        @Test
        void resizeToCurrentSizeDoesNotEvict() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            cache.resize(3);
            assertEquals(3, cache.size());
            assertTrue(evicted.isEmpty());
        }

        @Test
        void growAllowsMoreEntries() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            cache.resize(5);
            cache.put("d", 4);
            cache.put("e", 5);
            assertEquals(5, cache.size());
            assertEquals(5, cache.capacity());
            assertTrue(evicted.isEmpty());
            cache.put("f", 6);
            assertEquals(List.of("a=1"), evicted);
        }

        @Test
        void putAfterShrinkUsesNewCapacity() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.resize(2);
            assertTrue(evicted.isEmpty());
            cache.put("c", 3);
            assertEquals(2, cache.size());
            assertEquals(List.of("a=1"), evicted);
        }

        @Test
        void resizeEmptyCacheWorks() {
            cache.resize(1);
            assertEquals(1, cache.capacity());
            assertEquals(0, cache.size());
            assertTrue(evicted.isEmpty());
        }

        @ParameterizedTest
        @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
        void invalidCapacityThrowsAndLeavesCacheUnchanged(int newCapacity) {
            cache.put("a", 1);
            cache.put("b", 2);
            assertThrows(IllegalArgumentException.class, () -> cache.resize(newCapacity));
            assertEquals(3, cache.capacity());
            assertEquals(2, cache.size());
            assertEquals(List.of("a", "b"), cache.keysInOrder());
            assertTrue(evicted.isEmpty());
        }
    }

    // ------------------------------------------------------------------
    // clear
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("clear")
    class Clear {

        @Test
        void clearRemovesAllEntriesWithoutNotifying() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.clear();
            assertEquals(0, cache.size());
            assertTrue(cache.keysInOrder().isEmpty());
            assertFalse(cache.containsKey("a"));
            assertNull(cache.peek("b"));
            assertTrue(evicted.isEmpty());
        }

        @Test
        void clearKeepsCapacity() {
            cache.put("a", 1);
            cache.clear();
            assertEquals(3, cache.capacity());
        }

        @Test
        void clearKeepsStatistics() {
            cache.put("a", 1);
            cache.get("a");
            cache.get("b");
            cache.clear();
            assertEquals(1L, cache.hits());
            assertEquals(1L, cache.misses());
            assertEquals(0.5, cache.hitRate(), EPS);
        }

        @Test
        void cacheIsUsableAfterClear() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            cache.clear();
            cache.put("x", 1);
            cache.put("y", 2);
            cache.put("z", 3);
            assertTrue(evicted.isEmpty());
            cache.put("w", 4);
            assertEquals(List.of("x=1"), evicted);
            assertEquals(List.of("y", "z", "w"), cache.keysInOrder());
        }

        @Test
        void clearOnEmptyCacheIsNoOp() {
            cache.clear();
            assertEquals(0, cache.size());
            assertTrue(cache.keysInOrder().isEmpty());
        }
    }

    // ------------------------------------------------------------------
    // keysInOrder
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("keysInOrder")
    class KeysInOrder {

        @Test
        void returnedListIsUnmodifiable() {
            cache.put("a", 1);
            List<String> keys = cache.keysInOrder();
            assertThrows(UnsupportedOperationException.class, () -> keys.add("b"));
            assertThrows(UnsupportedOperationException.class, () -> keys.remove(0));
            assertThrows(UnsupportedOperationException.class, keys::clear);
        }

        @Test
        void returnedListIsSnapshot() {
            cache.put("a", 1);
            cache.put("b", 2);
            List<String> snapshot = cache.keysInOrder();
            cache.put("c", 3);
            cache.get("a");
            cache.remove("b");
            assertEquals(List.of("a", "b"), snapshot);
            assertEquals(List.of("c", "a"), cache.keysInOrder());
        }

        @Test
        void keysInOrderDoesNotChangeRecency() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.keysInOrder();
            cache.keysInOrder();
            assertEquals(List.of("a", "b"), cache.keysInOrder());
        }
    }

    // ------------------------------------------------------------------
    // Statistics
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("statistics")
    class Statistics {

        @Test
        void hitRateIsZeroWithoutLookups() {
            cache.put("a", 1);
            cache.peek("a");
            cache.containsKey("a");
            assertEquals(0.0, cache.hitRate(), EPS);
        }

        @Test
        void hitRateAllHits() {
            cache.put("a", 1);
            cache.get("a");
            cache.get("a");
            assertEquals(2L, cache.hits());
            assertEquals(1.0, cache.hitRate(), EPS);
        }

        @Test
        void hitRateAllMisses() {
            cache.get("a");
            cache.get("b");
            assertEquals(2L, cache.misses());
            assertEquals(0.0, cache.hitRate(), EPS);
        }

        @Test
        void hitRateMixed() {
            cache.put("a", 1);
            cache.get("a");
            cache.get("a");
            cache.get("a");
            cache.get("x");
            assertEquals(3L, cache.hits());
            assertEquals(1L, cache.misses());
            assertEquals(0.75, cache.hitRate(), EPS);
        }

        @Test
        void resizeAndEvictionDoNotAffectStatistics() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            cache.put("d", 4);
            cache.resize(1);
            assertEquals(0L, cache.hits());
            assertEquals(0L, cache.misses());
        }
    }

    // ------------------------------------------------------------------
    // Capacity one
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("capacity one")
    class CapacityOne {

        @Test
        void eachNewKeyEvictsThePrevious() {
            List<String> log = new ArrayList<>();
            LruCache<Integer, String> c = new LruCache<>(1, (k, v) -> log.add(k + ":" + v));
            c.put(1, "one");
            c.put(2, "two");
            c.put(3, "three");
            assertEquals(1, c.size());
            assertEquals(List.of(3), c.keysInOrder());
            assertEquals(List.of("1:one", "2:two"), log);
        }

        @Test
        void replacingSoleKeyDoesNotEvict() {
            List<String> log = new ArrayList<>();
            LruCache<Integer, String> c = new LruCache<>(1, (k, v) -> log.add(k + ":" + v));
            c.put(1, "one");
            assertEquals("one", c.put(1, "uno"));
            assertEquals("uno", c.get(1));
            assertTrue(log.isEmpty());
        }

        @Test
        void removeThenPutWorks() {
            LruCache<Integer, String> c = new LruCache<>(1);
            c.put(1, "one");
            assertEquals("one", c.remove(1));
            assertEquals(0, c.size());
            c.put(2, "two");
            assertEquals(List.of(2), c.keysInOrder());
        }
    }
}
