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

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LruCacheTest {

    /** Records every (key, value) pair passed to the eviction listener, in call order. */
    private static final class RecordingListener implements BiConsumer<String, String> {
        final List<String> keys = new ArrayList<>();
        final List<String> values = new ArrayList<>();

        @Override
        public void accept(String key, String value) {
            keys.add(key);
            values.add(value);
        }
    }

    private static LruCache<String, String> filled(int capacity, BiConsumer<String, String> listener,
                                                   String... keys) {
        LruCache<String, String> cache = new LruCache<>(capacity, listener);
        for (String k : keys) {
            cache.put(k, k.toUpperCase());
        }
        return cache;
    }

    // ------------------------------------------------------------------------------------
    // Construction
    // ------------------------------------------------------------------------------------

    @Nested
    @DisplayName("Construction")
    class Construction {

        @ParameterizedTest
        @ValueSource(ints = {0, -1, -100, Integer.MIN_VALUE})
        void singleArgConstructorRejectsNonPositiveCapacity(int capacity) {
            IllegalArgumentException ex =
                    assertThrows(IllegalArgumentException.class, () -> new LruCache<String, String>(capacity));
            assertEquals("capacity must be >= 1: " + capacity, ex.getMessage());
        }

        @ParameterizedTest
        @ValueSource(ints = {0, -1, -100, Integer.MIN_VALUE})
        void listenerConstructorRejectsNonPositiveCapacity(int capacity) {
            RecordingListener listener = new RecordingListener();
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> new LruCache<String, String>(capacity, listener));
            assertEquals("capacity must be >= 1: " + capacity, ex.getMessage());
        }

        @ParameterizedTest
        @ValueSource(ints = {1, 2, 10, 1000, Integer.MAX_VALUE})
        void acceptsPositiveCapacity(int capacity) {
            LruCache<String, String> cache = new LruCache<>(capacity);
            assertEquals(capacity, cache.capacity());
            assertEquals(0, cache.size());
        }

        @Test
        void newCacheIsEmptyWithZeroStatistics() {
            LruCache<String, String> cache = new LruCache<>(3);
            assertEquals(0, cache.size());
            assertEquals(3, cache.capacity());
            assertTrue(cache.keysInOrder().isEmpty());
            assertEquals(0L, cache.hits());
            assertEquals(0L, cache.misses());
            assertEquals(0.0, cache.hitRate());
        }

        @Test
        void nullListenerIsAllowedAndEvictionStillWorks() {
            LruCache<String, String> cache = new LruCache<>(1, null);
            cache.put("a", "A");
            assertDoesNotThrow(() -> cache.put("b", "B"));
            assertFalse(cache.containsKey("a"));
            assertTrue(cache.containsKey("b"));
            assertEquals(1, cache.size());
        }

        @Test
        void cacheWithoutListenerEvictsSilently() {
            LruCache<String, String> cache = new LruCache<>(2);
            cache.put("a", "A");
            cache.put("b", "B");
            cache.put("c", "C");
            assertEquals(List.of("b", "c"), cache.keysInOrder());
        }
    }

    // ------------------------------------------------------------------------------------
    // put / get
    // ------------------------------------------------------------------------------------

    @Nested
    @DisplayName("put and get")
    class PutAndGet {

        @Test
        void putNewKeyReturnsNullAndStoresValue() {
            LruCache<String, String> cache = new LruCache<>(3);
            assertNull(cache.put("a", "A"));
            assertEquals(1, cache.size());
            assertEquals("A", cache.get("a"));
        }

        @Test
        void putExistingKeyReturnsPreviousValueAndReplaces() {
            LruCache<String, String> cache = new LruCache<>(3);
            cache.put("a", "A");
            assertEquals("A", cache.put("a", "A2"));
            assertEquals("A2", cache.put("a", "A3"));
            assertEquals("A3", cache.get("a"));
            assertEquals(1, cache.size());
        }

        @Test
        void putOrdersKeysFromLeastToMostRecent() {
            LruCache<String, String> cache = filled(5, null, "a", "b", "c");
            assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
        }

        @Test
        void replacingValueMakesEntryMostRecent() {
            LruCache<String, String> cache = filled(5, null, "a", "b", "c");
            cache.put("a", "new");
            assertEquals(List.of("b", "c", "a"), cache.keysInOrder());
        }

        @Test
        void replacingMostRecentKeyKeepsOrder() {
            LruCache<String, String> cache = filled(5, null, "a", "b", "c");
            cache.put("c", "new");
            assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
        }

        @Test
        void replacingInFullCacheDoesNotEvictOrNotifyListener() {
            RecordingListener listener = new RecordingListener();
            LruCache<String, String> cache = filled(2, listener, "a", "b");
            assertEquals("A", cache.put("a", "A2"));
            assertEquals(2, cache.size());
            assertTrue(listener.keys.isEmpty());
            assertEquals(List.of("b", "a"), cache.keysInOrder());
        }

        @Test
        void putNullKeyThrowsAndLeavesCacheUnchanged() {
            LruCache<String, String> cache = filled(2, null, "a");
            assertThrows(NullPointerException.class, () -> cache.put(null, "X"));
            assertEquals(1, cache.size());
            assertEquals(List.of("a"), cache.keysInOrder());
        }

        @Test
        void putNullValueForNewKeyThrows() {
            LruCache<String, String> cache = new LruCache<>(2);
            assertThrows(NullPointerException.class, () -> cache.put("a", null));
            assertEquals(0, cache.size());
            assertFalse(cache.containsKey("a"));
        }

        @Test
        void putNullValueForExistingKeyThrowsAndKeepsOldValueAndOrder() {
            LruCache<String, String> cache = filled(3, null, "a", "b");
            assertThrows(NullPointerException.class, () -> cache.put("a", null));
            assertEquals("A", cache.peek("a"));
            assertEquals(List.of("a", "b"), cache.keysInOrder());
        }

        @Test
        void putNullKeyAndValueThrows() {
            LruCache<String, String> cache = new LruCache<>(2);
            assertThrows(NullPointerException.class, () -> cache.put(null, null));
        }

        @Test
        void putNullIntoFullCacheDoesNotEvict() {
            RecordingListener listener = new RecordingListener();
            LruCache<String, String> cache = filled(2, listener, "a", "b");
            assertThrows(NullPointerException.class, () -> cache.put("c", null));
            assertTrue(listener.keys.isEmpty());
            assertEquals(List.of("a", "b"), cache.keysInOrder());
        }

        @Test
        void getAbsentKeyReturnsNull() {
            LruCache<String, String> cache = filled(2, null, "a");
            assertNull(cache.get("zzz"));
        }

        @Test
        void getHitMakesEntryMostRecent() {
            LruCache<String, String> cache = filled(5, null, "a", "b", "c");
            cache.get("a");
            assertEquals(List.of("b", "c", "a"), cache.keysInOrder());
            cache.get("b");
            assertEquals(List.of("c", "a", "b"), cache.keysInOrder());
        }

        @Test
        void getMostRecentKeyKeepsOrder() {
            LruCache<String, String> cache = filled(5, null, "a", "b", "c");
            cache.get("c");
            assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
        }

        @Test
        void getMissDoesNotChangeOrderOrSize() {
            LruCache<String, String> cache = filled(5, null, "a", "b");
            cache.get("x");
            assertEquals(List.of("a", "b"), cache.keysInOrder());
            assertEquals(2, cache.size());
        }

        @Test
        void getNullKeyThrowsAndIsNotCountedAsMiss() {
            LruCache<String, String> cache = new LruCache<>(2);
            assertThrows(NullPointerException.class, () -> cache.get(null));
            assertEquals(0L, cache.misses());
            assertEquals(0L, cache.hits());
        }

        @Test
        void putDoesNotCountTowardsStatistics() {
            LruCache<String, String> cache = new LruCache<>(2);
            cache.put("a", "A");
            cache.put("a", "B");
            cache.put("b", "B");
            cache.put("c", "C");
            assertEquals(0L, cache.hits());
            assertEquals(0L, cache.misses());
        }
    }

    // ------------------------------------------------------------------------------------
    // Eviction
    // ------------------------------------------------------------------------------------

    @Nested
    @DisplayName("Eviction")
    class Eviction {

        @Test
        void putIntoFullCacheEvictsLeastRecentAndNotifiesListener() {
            RecordingListener listener = new RecordingListener();
            LruCache<String, String> cache = filled(2, listener, "a", "b");
            assertNull(cache.put("c", "C"));
            assertEquals(List.of("a"), listener.keys);
            assertEquals(List.of("A"), listener.values);
            assertEquals(List.of("b", "c"), cache.keysInOrder());
            assertEquals(2, cache.size());
            assertFalse(cache.containsKey("a"));
        }

        @Test
        void noEvictionUntilCapacityReached() {
            RecordingListener listener = new RecordingListener();
            LruCache<String, String> cache = filled(3, listener, "a", "b", "c");
            assertTrue(listener.keys.isEmpty());
            assertEquals(3, cache.size());
        }

        @Test
        void getProtectsEntryFromEviction() {
            RecordingListener listener = new RecordingListener();
            LruCache<String, String> cache = filled(2, listener, "a", "b");
            cache.get("a");
            cache.put("c", "C");
            assertEquals(List.of("b"), listener.keys);
            assertTrue(cache.containsKey("a"));
            assertEquals(List.of("a", "c"), cache.keysInOrder());
        }

        @Test
        void replacingValueProtectsEntryFromEviction() {
            RecordingListener listener = new RecordingListener();
            LruCache<String, String> cache = filled(2, listener, "a", "b");
            cache.put("a", "A2");
            cache.put("c", "C");
            assertEquals(List.of("b"), listener.keys);
            assertEquals("A2", cache.peek("a"));
        }

        @Test
        void peekDoesNotProtectEntryFromEviction() {
            RecordingListener listener = new RecordingListener();
            LruCache<String, String> cache = filled(2, listener, "a", "b");
            assertEquals("A", cache.peek("a"));
            cache.put("c", "C");
            assertEquals(List.of("a"), listener.keys);
        }

        @Test
        void containsKeyDoesNotProtectEntryFromEviction() {
            RecordingListener listener = new RecordingListener();
            LruCache<String, String> cache = filled(2, listener, "a", "b");
            assertTrue(cache.containsKey("a"));
            cache.put("c", "C");
            assertEquals(List.of("a"), listener.keys);
        }

        @Test
        void keysInOrderAndSizeDoNotProtectEntryFromEviction() {
            RecordingListener listener = new RecordingListener();
            LruCache<String, String> cache = filled(2, listener, "a", "b");
            cache.keysInOrder();
            cache.size();
            cache.put("c", "C");
            assertEquals(List.of("a"), listener.keys);
        }

        @Test
        void capacityOneAlwaysKeepsOnlyLatestEntry() {
            RecordingListener listener = new RecordingListener();
            LruCache<String, String> cache = filled(1, listener, "a", "b", "c");
            assertEquals(List.of("a", "b"), listener.keys);
            assertEquals(List.of("A", "B"), listener.values);
            assertEquals(List.of("c"), cache.keysInOrder());
            assertEquals(1, cache.size());
        }

        @Test
        void capacityOneReplacingSameKeyDoesNotEvict() {
            RecordingListener listener = new RecordingListener();
            LruCache<String, String> cache = filled(1, listener, "a");
            assertEquals("A", cache.put("a", "A2"));
            assertTrue(listener.keys.isEmpty());
            assertEquals("A2", cache.get("a"));
        }

        @Test
        void repeatedEvictionsHappenInInsertionOrder() {
            RecordingListener listener = new RecordingListener();
            LruCache<String, String> cache = filled(3, listener, "k1", "k2", "k3", "k4", "k5", "k6");
            assertEquals(List.of("k1", "k2", "k3"), listener.keys);
            assertEquals(List.of("K1", "K2", "K3"), listener.values);
            assertEquals(List.of("k4", "k5", "k6"), cache.keysInOrder());
        }

        @Test
        void listenerReceivesCurrentValueOfEvictedEntry() {
            RecordingListener listener = new RecordingListener();
            LruCache<String, String> cache = new LruCache<>(2, listener);
            cache.put("a", "v1");
            cache.put("a", "v2");
            cache.put("b", "B");
            cache.put("c", "C");
            assertEquals(List.of("a"), listener.keys);
            assertEquals(List.of("v2"), listener.values);
        }

        @Test
        void removingEntryFreesSpaceSoNoEvictionOccurs() {
            RecordingListener listener = new RecordingListener();
            LruCache<String, String> cache = filled(2, listener, "a", "b");
            cache.remove("a");
            cache.put("c", "C");
            assertTrue(listener.keys.isEmpty());
            assertEquals(List.of("b", "c"), cache.keysInOrder());
        }

        @Test
        void evictedKeyCanBeReinserted() {
            RecordingListener listener = new RecordingListener();
            LruCache<String, String> cache = filled(2, listener, "a", "b", "c");
            assertNull(cache.put("a", "A-again"));
            assertEquals(List.of("a", "b"), listener.keys);
            assertEquals(List.of("c", "a"), cache.keysInOrder());
            assertEquals("A-again", cache.peek("a"));
        }

        @Test
        void getOfEvictedKeyIsMiss() {
            LruCache<String, String> cache = filled(1, null, "a", "b");
            assertNull(cache.get("a"));
            assertEquals(1L, cache.misses());
            assertEquals(0L, cache.hits());
        }
    }

    // ------------------------------------------------------------------------------------
    // peek / containsKey
    // ------------------------------------------------------------------------------------

    @Nested
    @DisplayName("peek and containsKey")
    class PeekAndContainsKey {

        @Test
        void peekReturnsValueWithoutChangingRecencyOrStats() {
            LruCache<String, String> cache = filled(3, null, "a", "b", "c");
            assertEquals("A", cache.peek("a"));
            assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
            assertEquals(0L, cache.hits());
            assertEquals(0L, cache.misses());
        }

        @Test
        void peekAbsentKeyReturnsNullWithoutCountingMiss() {
            LruCache<String, String> cache = filled(3, null, "a");
            assertNull(cache.peek("x"));
            assertEquals(0L, cache.misses());
        }

        @Test
        void peekNullKeyThrows() {
            LruCache<String, String> cache = new LruCache<>(3);
            assertThrows(NullPointerException.class, () -> cache.peek(null));
        }

        @Test
        void peekReflectsReplacedValue() {
            LruCache<String, String> cache = filled(3, null, "a");
            cache.put("a", "Z");
            assertEquals("Z", cache.peek("a"));
        }

        @Test
        void containsKeyReportsPresenceWithoutChangingRecencyOrStats() {
            LruCache<String, String> cache = filled(3, null, "a", "b");
            assertTrue(cache.containsKey("a"));
            assertFalse(cache.containsKey("x"));
            assertEquals(List.of("a", "b"), cache.keysInOrder());
            assertEquals(0L, cache.hits());
            assertEquals(0L, cache.misses());
        }

        @Test
        void containsKeyNullThrows() {
            LruCache<String, String> cache = new LruCache<>(3);
            assertThrows(NullPointerException.class, () -> cache.containsKey(null));
        }

        @Test
        void containsKeyFalseAfterRemoveAndClear() {
            LruCache<String, String> cache = filled(3, null, "a", "b");
            cache.remove("a");
            assertFalse(cache.containsKey("a"));
            cache.clear();
            assertFalse(cache.containsKey("b"));
        }
    }

    // ------------------------------------------------------------------------------------
    // remove
    // ------------------------------------------------------------------------------------

    @Nested
    @DisplayName("remove")
    class Remove {

        @Test
        void removeReturnsValueAndDoesNotNotifyListener() {
            RecordingListener listener = new RecordingListener();
            LruCache<String, String> cache = filled(3, listener, "a", "b");
            assertEquals("A", cache.remove("a"));
            assertEquals(1, cache.size());
            assertFalse(cache.containsKey("a"));
            assertTrue(listener.keys.isEmpty());
        }

        @Test
        void removeAbsentKeyReturnsNull() {
            LruCache<String, String> cache = filled(3, null, "a");
            assertNull(cache.remove("x"));
            assertEquals(1, cache.size());
            assertEquals(List.of("a"), cache.keysInOrder());
        }

        @Test
        void removeTwiceReturnsNullSecondTime() {
            LruCache<String, String> cache = filled(3, null, "a");
            assertEquals("A", cache.remove("a"));
            assertNull(cache.remove("a"));
            assertEquals(0, cache.size());
        }

        @Test
        void removeNullKeyThrows() {
            LruCache<String, String> cache = filled(3, null, "a");
            assertThrows(NullPointerException.class, () -> cache.remove(null));
            assertEquals(1, cache.size());
        }

        @Test
        void removeFromMiddlePreservesOrderOfOthers() {
            LruCache<String, String> cache = filled(5, null, "a", "b", "c", "d");
            cache.remove("b");
            assertEquals(List.of("a", "c", "d"), cache.keysInOrder());
        }

        @Test
        void removeLeastAndMostRecentEntries() {
            LruCache<String, String> cache = filled(5, null, "a", "b", "c");
            cache.remove("a");
            assertEquals(List.of("b", "c"), cache.keysInOrder());
            cache.remove("c");
            assertEquals(List.of("b"), cache.keysInOrder());
        }

        @Test
        void removeOnlyEntryLeavesUsableEmptyCache() {
            LruCache<String, String> cache = filled(2, null, "a");
            cache.remove("a");
            assertTrue(cache.keysInOrder().isEmpty());
            assertEquals(0, cache.size());
            cache.put("b", "B");
            cache.put("c", "C");
            assertEquals(List.of("b", "c"), cache.keysInOrder());
        }

        @Test
        void reinsertingRemovedKeyMakesItMostRecent() {
            LruCache<String, String> cache = filled(5, null, "a", "b", "c");
            cache.remove("a");
            assertNull(cache.put("a", "A2"));
            assertEquals(List.of("b", "c", "a"), cache.keysInOrder());
        }

        @Test
        void removeDoesNotAffectStatistics() {
            LruCache<String, String> cache = filled(3, null, "a");
            cache.remove("a");
            cache.remove("x");
            assertEquals(0L, cache.hits());
            assertEquals(0L, cache.misses());
        }
    }

    // ------------------------------------------------------------------------------------
    // resize
    // ------------------------------------------------------------------------------------

    @Nested
    @DisplayName("resize")
    class Resize {

        @ParameterizedTest
        @ValueSource(ints = {0, -1, -50, Integer.MIN_VALUE})
        void resizeRejectsNonPositiveCapacityAndLeavesCacheUnchanged(int newCapacity) {
            RecordingListener listener = new RecordingListener();
            LruCache<String, String> cache = filled(3, listener, "a", "b", "c");
            IllegalArgumentException ex =
                    assertThrows(IllegalArgumentException.class, () -> cache.resize(newCapacity));
            assertEquals("capacity must be >= 1: " + newCapacity, ex.getMessage());
            assertEquals(3, cache.capacity());
            assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
            assertTrue(listener.keys.isEmpty());
        }

        @Test
        void shrinkingEvictsLeastRecentEntriesInOrder() {
            RecordingListener listener = new RecordingListener();
            LruCache<String, String> cache = filled(4, listener, "a", "b", "c", "d");
            cache.get("a"); // order: b, c, d, a
            cache.resize(2);
            assertEquals(2, cache.capacity());
            assertEquals(2, cache.size());
            assertEquals(List.of("b", "c"), listener.keys);
            assertEquals(List.of("B", "C"), listener.values);
            assertEquals(List.of("d", "a"), cache.keysInOrder());
        }

        @Test
        void shrinkingToOneKeepsOnlyMostRecent() {
            RecordingListener listener = new RecordingListener();
            LruCache<String, String> cache = filled(3, listener, "a", "b", "c");
            cache.resize(1);
            assertEquals(List.of("a", "b"), listener.keys);
            assertEquals(List.of("c"), cache.keysInOrder());
        }

        @Test
        void shrinkingAboveCurrentSizeDoesNotEvict() {
            RecordingListener listener = new RecordingListener();
            LruCache<String, String> cache = filled(5, listener, "a", "b");
            cache.resize(3);
            assertEquals(3, cache.capacity());
            assertTrue(listener.keys.isEmpty());
            assertEquals(List.of("a", "b"), cache.keysInOrder());
        }

        @Test
        void shrinkingToExactlyCurrentSizeDoesNotEvict() {
            RecordingListener listener = new RecordingListener();
            LruCache<String, String> cache = filled(5, listener, "a", "b", "c");
            cache.resize(3);
            assertTrue(listener.keys.isEmpty());
            assertEquals(3, cache.size());
        }

        @Test
        void resizingToSameCapacityDoesNothing() {
            RecordingListener listener = new RecordingListener();
            LruCache<String, String> cache = filled(2, listener, "a", "b");
            cache.resize(2);
            assertEquals(2, cache.capacity());
            assertTrue(listener.keys.isEmpty());
            assertEquals(List.of("a", "b"), cache.keysInOrder());
        }

        @Test
        void growingKeepsEntriesAndAllowsMoreBeforeEviction() {
            RecordingListener listener = new RecordingListener();
            LruCache<String, String> cache = filled(2, listener, "a", "b");
            cache.resize(4);
            assertEquals(4, cache.capacity());
            cache.put("c", "C");
            cache.put("d", "D");
            assertTrue(listener.keys.isEmpty());
            assertEquals(4, cache.size());
            cache.put("e", "E");
            assertEquals(List.of("a"), listener.keys);
            assertEquals(List.of("b", "c", "d", "e"), cache.keysInOrder());
        }

        @Test
        void putAfterShrinkRespectsNewCapacity() {
            RecordingListener listener = new RecordingListener();
            LruCache<String, String> cache = filled(4, listener, "a", "b", "c", "d");
            cache.resize(2);
            listener.keys.clear();
            listener.values.clear();
            cache.put("e", "E");
            assertEquals(List.of("c"), listener.keys);
            assertEquals(List.of("d", "e"), cache.keysInOrder());
        }

        @Test
        void resizeOnEmptyCacheJustChangesCapacity() {
            RecordingListener listener = new RecordingListener();
            LruCache<String, String> cache = new LruCache<>(5, listener);
            cache.resize(1);
            assertEquals(1, cache.capacity());
            assertEquals(0, cache.size());
            assertTrue(listener.keys.isEmpty());
        }

        @Test
        void resizeDoesNotAffectStatistics() {
            LruCache<String, String> cache = filled(3, null, "a", "b", "c");
            cache.resize(1);
            cache.resize(10);
            assertEquals(0L, cache.hits());
            assertEquals(0L, cache.misses());
        }
    }

    // ------------------------------------------------------------------------------------
    // clear
    // ------------------------------------------------------------------------------------

    @Nested
    @DisplayName("clear")
    class Clear {

        @Test
        void clearRemovesAllEntriesWithoutNotifyingListener() {
            RecordingListener listener = new RecordingListener();
            LruCache<String, String> cache = filled(3, listener, "a", "b", "c");
            cache.clear();
            assertEquals(0, cache.size());
            assertTrue(cache.keysInOrder().isEmpty());
            assertNull(cache.peek("a"));
            assertEquals(3, cache.capacity());
            assertTrue(listener.keys.isEmpty());
        }

        @Test
        void clearKeepsStatistics() {
            LruCache<String, String> cache = filled(3, null, "a");
            cache.get("a");
            cache.get("x");
            cache.clear();
            assertEquals(1L, cache.hits());
            assertEquals(1L, cache.misses());
            assertEquals(0.5, cache.hitRate(), 1e-12);
            cache.get("a");
            assertEquals(2L, cache.misses());
        }

        @Test
        void cacheIsFullyUsableAfterClear() {
            RecordingListener listener = new RecordingListener();
            LruCache<String, String> cache = filled(2, listener, "a", "b");
            cache.clear();
            cache.put("c", "C");
            cache.put("d", "D");
            assertTrue(listener.keys.isEmpty());
            cache.put("e", "E");
            assertEquals(List.of("c"), listener.keys);
            assertEquals(List.of("d", "e"), cache.keysInOrder());
        }

        @Test
        void clearOnEmptyCacheIsHarmless() {
            LruCache<String, String> cache = new LruCache<>(2);
            assertDoesNotThrow(cache::clear);
            assertEquals(0, cache.size());
            cache.clear();
            assertTrue(cache.keysInOrder().isEmpty());
        }
    }

    // ------------------------------------------------------------------------------------
    // keysInOrder
    // ------------------------------------------------------------------------------------

    @Nested
    @DisplayName("keysInOrder")
    class KeysInOrder {

        @Test
        void returnedListIsUnmodifiable() {
            LruCache<String, String> cache = filled(3, null, "a", "b");
            List<String> keys = cache.keysInOrder();
            assertThrows(UnsupportedOperationException.class, () -> keys.add("x"));
            assertThrows(UnsupportedOperationException.class, () -> keys.remove(0));
            assertThrows(UnsupportedOperationException.class, () -> keys.set(0, "x"));
        }

        @Test
        void emptyListIsUnmodifiable() {
            LruCache<String, String> cache = new LruCache<>(3);
            List<String> keys = cache.keysInOrder();
            assertTrue(keys.isEmpty());
            assertThrows(UnsupportedOperationException.class, () -> keys.add("x"));
        }

        @Test
        void returnedListIsASnapshot() {
            LruCache<String, String> cache = filled(3, null, "a", "b");
            List<String> snapshot = cache.keysInOrder();
            cache.put("c", "C");
            cache.get("a");
            cache.remove("b");
            assertEquals(List.of("a", "b"), snapshot);
            assertEquals(List.of("c", "a"), cache.keysInOrder());
        }

        @Test
        void sizeMatchesNumberOfKeys() {
            LruCache<String, String> cache = filled(10, null, "a", "b", "c", "d");
            assertEquals(cache.size(), cache.keysInOrder().size());
        }

        @Test
        void repeatedCallsDoNotChangeOrder() {
            LruCache<String, String> cache = filled(3, null, "a", "b", "c");
            cache.keysInOrder();
            cache.keysInOrder();
            assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
        }
    }

    // ------------------------------------------------------------------------------------
    // Statistics
    // ------------------------------------------------------------------------------------

    @Nested
    @DisplayName("Statistics")
    class Statistics {

        @Test
        void hitRateIsZeroWhenGetNeverCalled() {
            LruCache<String, String> cache = filled(3, null, "a");
            cache.peek("a");
            cache.containsKey("a");
            assertEquals(0.0, cache.hitRate());
        }

        @Test
        void countsHitsAndMisses() {
            LruCache<String, String> cache = filled(3, null, "a", "b");
            cache.get("a");
            cache.get("b");
            cache.get("x");
            assertEquals(2L, cache.hits());
            assertEquals(1L, cache.misses());
            assertEquals(2.0 / 3.0, cache.hitRate(), 1e-12);
        }

        @Test
        void allMissesGiveZeroHitRate() {
            LruCache<String, String> cache = new LruCache<>(3);
            cache.get("x");
            cache.get("y");
            assertEquals(0L, cache.hits());
            assertEquals(2L, cache.misses());
            assertEquals(0.0, cache.hitRate());
        }

        @Test
        void allHitsGiveHitRateOfOne() {
            LruCache<String, String> cache = filled(3, null, "a");
            cache.get("a");
            cache.get("a");
            cache.get("a");
            assertEquals(3L, cache.hits());
            assertEquals(0L, cache.misses());
            assertEquals(1.0, cache.hitRate());
        }

        @Test
        void repeatedGetOfSameKeyCountsEachTime() {
            LruCache<String, String> cache = filled(3, null, "a");
            for (int i = 0; i < 5; i++) {
                cache.get("a");
                cache.get("missing");
            }
            assertEquals(5L, cache.hits());
            assertEquals(5L, cache.misses());
            assertEquals(0.5, cache.hitRate(), 1e-12);
        }

        @Test
        void getAfterRemoveIsMiss() {
            LruCache<String, String> cache = filled(3, null, "a");
            cache.remove("a");
            assertNull(cache.get("a"));
            assertEquals(0L, cache.hits());
            assertEquals(1L, cache.misses());
        }

        @Test
        void nonGetOperationsDoNotAffectStatistics() {
            LruCache<String, String> cache = new LruCache<>(2);
            cache.put("a", "A");
            cache.put("b", "B");
            cache.put("c", "C");
            cache.peek("a");
            cache.peek("b");
            cache.containsKey("b");
            cache.containsKey("zzz");
            cache.size();
            cache.keysInOrder();
            cache.remove("b");
            cache.resize(1);
            cache.clear();
            assertEquals(0L, cache.hits());
            assertEquals(0L, cache.misses());
            assertEquals(0.0, cache.hitRate());
        }
    }
}
