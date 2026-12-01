package edu.neu.testgen;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LruCacheTest {

    @Nested
    @DisplayName("Constructor tests")
    class ConstructorTests {

        @Test
        void validCapacity() {
            LruCache<String, String> cache = new LruCache<>(1);
            assertEquals(1, cache.capacity());
            assertEquals(0, cache.size());
        }

        @Test
        void validCapacityWithListener() {
            LruCache<String, String> cache = new LruCache<>(5, (k, v) -> {});
            assertEquals(5, cache.capacity());
        }

        @ParameterizedTest
        @ValueSource(ints = {0, -1, -100, Integer.MIN_VALUE})
        void invalidCapacityThrows(int capacity) {
            assertThrows(IllegalArgumentException.class, () -> new LruCache<>(capacity));
        }

        @ParameterizedTest
        @ValueSource(ints = {0, -1, -100, Integer.MIN_VALUE})
        void invalidCapacityWithListenerThrows(int capacity) {
            assertThrows(IllegalArgumentException.class, () -> new LruCache<>(capacity, (k, v) -> {}));
        }
    }

    @Nested
    @DisplayName("Put and get tests")
    class PutGetTests {

        private LruCache<String, Integer> cache;

        @BeforeEach
        void setUp() {
            cache = new LruCache<>(3);
        }

        @Test
        void putNewKeyReturnsNull() {
            assertNull(cache.put("a", 1));
            assertEquals(1, cache.size());
        }

        @Test
        void putExistingKeyReturnsPrevious() {
            cache.put("a", 1);
            assertEquals(1, cache.put("a", 2));
            assertEquals(2, cache.get("a"));
        }

        @Test
        void getPresentKey() {
            cache.put("a", 1);
            assertEquals(1, cache.get("a"));
        }

        @Test
        void getAbsentKeyReturnsNull() {
            assertNull(cache.get("x"));
        }

        @Test
        void nullKeyThrowsOnPut() {
            assertThrows(NullPointerException.class, () -> cache.put(null, 1));
        }

        @Test
        void nullValueThrowsOnPut() {
            assertThrows(NullPointerException.class, () -> cache.put("a", null));
        }

        @Test
        void nullKeyThrowsOnGet() {
            assertThrows(NullPointerException.class, () -> cache.get(null));
        }

        @Test
        void nullKeyThrowsOnPeek() {
            assertThrows(NullPointerException.class, () -> cache.peek(null));
        }

        @Test
        void nullKeyThrowsOnContainsKey() {
            assertThrows(NullPointerException.class, () -> cache.containsKey(null));
        }

        @Test
        void nullKeyThrowsOnRemove() {
            assertThrows(NullPointerException.class, () -> cache.remove(null));
        }
    }

    @Nested
    @DisplayName("Peek and containsKey tests")
    class PeekContainsTests {

        private LruCache<String, Integer> cache;

        @BeforeEach
        void setUp() {
            cache = new LruCache<>(3);
        }

        @Test
        void peekPresentKey() {
            cache.put("a", 1);
            assertEquals(1, cache.peek("a"));
        }

        @Test
        void peekAbsentKey() {
            assertNull(cache.peek("x"));
        }

        @Test
        void peekDoesNotAffectRecency() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            cache.peek("a");
            assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
        }

        @Test
        void peekDoesNotAffectStats() {
            cache.put("a", 1);
            cache.peek("a");
            cache.peek("x");
            assertEquals(0, cache.hits());
            assertEquals(0, cache.misses());
        }

        @Test
        void containsKeyPresent() {
            cache.put("a", 1);
            assertTrue(cache.containsKey("a"));
        }

        @Test
        void containsKeyAbsent() {
            assertFalse(cache.containsKey("x"));
        }

        @Test
        void containsKeyDoesNotAffectRecency() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            cache.containsKey("a");
            assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
        }
    }

    @Nested
    @DisplayName("Eviction tests")
    class EvictionTests {

        @Test
        void evictsLeastRecentlyUsed() {
            LruCache<String, Integer> cache = new LruCache<>(2);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            assertFalse(cache.containsKey("a"));
            assertTrue(cache.containsKey("b"));
            assertTrue(cache.containsKey("c"));
            assertEquals(2, cache.size());
        }

        @Test
        void getChangesRecencyPreventingEviction() {
            LruCache<String, Integer> cache = new LruCache<>(2);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.get("a");
            cache.put("c", 3);
            assertTrue(cache.containsKey("a"));
            assertFalse(cache.containsKey("b"));
            assertTrue(cache.containsKey("c"));
        }

        @Test
        void putExistingChangesRecencyPreventingEviction() {
            LruCache<String, Integer> cache = new LruCache<>(2);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("a", 10);
            cache.put("c", 3);
            assertTrue(cache.containsKey("a"));
            assertFalse(cache.containsKey("b"));
        }

        @Test
        void evictionListenerCalled() {
            List<String> evictedKeys = new ArrayList<>();
            LruCache<String, Integer> cache = new LruCache<>(2, (k, v) -> evictedKeys.add(k + "=" + v));
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            assertEquals(List.of("a=1"), evictedKeys);
        }

        @Test
        void evictionListenerNotCalledOnReplace() {
            List<String> evicted = new ArrayList<>();
            LruCache<String, Integer> cache = new LruCache<>(2, (k, v) -> evicted.add(k));
            cache.put("a", 1);
            cache.put("a", 2);
            assertTrue(evicted.isEmpty());
        }

        @Test
        void evictionListenerNotCalledOnRemove() {
            List<String> evicted = new ArrayList<>();
            LruCache<String, Integer> cache = new LruCache<>(2, (k, v) -> evicted.add(k));
            cache.put("a", 1);
            cache.remove("a");
            assertTrue(evicted.isEmpty());
        }

        @Test
        void evictionListenerNotCalledOnClear() {
            List<String> evicted = new ArrayList<>();
            LruCache<String, Integer> cache = new LruCache<>(2, (k, v) -> evicted.add(k));
            cache.put("a", 1);
            cache.put("b", 2);
            cache.clear();
            assertTrue(evicted.isEmpty());
        }

        @Test
        void noListenerDoesNotThrow() {
            LruCache<String, Integer> cache = new LruCache<>(1);
            cache.put("a", 1);
            cache.put("b", 2);
            assertEquals(1, cache.size());
        }
    }

    @Nested
    @DisplayName("Remove tests")
    class RemoveTests {

        private LruCache<String, Integer> cache;

        @BeforeEach
        void setUp() {
            cache = new LruCache<>(3);
        }

        @Test
        void removePresentKey() {
            cache.put("a", 1);
            assertEquals(1, cache.remove("a"));
            assertFalse(cache.containsKey("a"));
            assertEquals(0, cache.size());
        }

        @Test
        void removeAbsentKey() {
            assertNull(cache.remove("x"));
        }

        @Test
        void removeDoesNotAffectStats() {
            cache.put("a", 1);
            cache.remove("a");
            assertEquals(0, cache.hits());
            assertEquals(0, cache.misses());
        }
    }

    @Nested
    @DisplayName("Resize tests")
    class ResizeTests {

        @Test
        void resizeGrow() {
            LruCache<String, Integer> cache = new LruCache<>(2);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.resize(5);
            cache.put("c", 3);
            cache.put("d", 4);
            cache.put("e", 5);
            assertEquals(5, cache.size());
        }

        @Test
        void resizeShrinkEvictsLru() {
            LruCache<String, Integer> cache = new LruCache<>(5);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            cache.put("d", 4);
            cache.put("e", 5);
            cache.resize(2);
            assertEquals(2, cache.size());
            assertFalse(cache.containsKey("a"));
            assertFalse(cache.containsKey("b"));
            assertFalse(cache.containsKey("c"));
            assertTrue(cache.containsKey("d"));
            assertTrue(cache.containsKey("e"));
        }

        @Test
        void resizeShrinkCallsListener() {
            List<String> evicted = new ArrayList<>();
            LruCache<String, Integer> cache = new LruCache<>(4, (k, v) -> evicted.add(k));
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            cache.put("d", 4);
            cache.resize(2);
            assertEquals(List.of("a", "b"), evicted);
        }

        @Test
        void resizeToSameCapacity() {
            LruCache<String, Integer> cache = new LruCache<>(3);
            cache.put("a", 1);
            cache.resize(3);
            assertEquals(3, cache.capacity());
            assertEquals(1, cache.size());
        }

        @ParameterizedTest
        @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
        void resizeInvalidCapacityThrows(int newCapacity) {
            LruCache<String, Integer> cache = new LruCache<>(3);
            assertThrows(IllegalArgumentException.class, () -> cache.resize(newCapacity));
        }
    }

    @Nested
    @DisplayName("Clear tests")
    class ClearTests {

        @Test
        void clearRemovesAll() {
            LruCache<String, Integer> cache = new LruCache<>(3);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.clear();
            assertEquals(0, cache.size());
            assertFalse(cache.containsKey("a"));
            assertFalse(cache.containsKey("b"));
        }

        @Test
        void clearKeepsStats() {
            LruCache<String, Integer> cache = new LruCache<>(3);
            cache.put("a", 1);
            cache.get("a");
            cache.get("x");
            cache.clear();
            assertEquals(1, cache.hits());
            assertEquals(1, cache.misses());
        }

        @Test
        void clearAllowsReuse() {
            LruCache<String, Integer> cache = new LruCache<>(2);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.clear();
            cache.put("c", 3);
            cache.put("d", 4);
            assertEquals(2, cache.size());
        }
    }

    @Nested
    @DisplayName("KeysInOrder tests")
    class KeysInOrderTests {

        @Test
        void emptyCacheReturnsEmptyList() {
            LruCache<String, Integer> cache = new LruCache<>(3);
            assertTrue(cache.keysInOrder().isEmpty());
        }

        @Test
        void orderIsLeastToMostRecent() {
            LruCache<String, Integer> cache = new LruCache<>(3);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
        }

        @Test
        void getUpdatesOrder() {
            LruCache<String, Integer> cache = new LruCache<>(3);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            cache.get("a");
            assertEquals(List.of("b", "c", "a"), cache.keysInOrder());
        }

        @Test
        void putExistingUpdatesOrder() {
            LruCache<String, Integer> cache = new LruCache<>(3);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            cache.put("a", 10);
            assertEquals(List.of("b", "c", "a"), cache.keysInOrder());
        }

        @Test
        void returnedListIsUnmodifiable() {
            LruCache<String, Integer> cache = new LruCache<>(3);
            cache.put("a", 1);
            List<String> keys = cache.keysInOrder();
            assertThrows(UnsupportedOperationException.class, () -> keys.add("x"));
        }

        @Test
        void snapshotIsIndependent() {
            LruCache<String, Integer> cache = new LruCache<>(3);
            cache.put("a", 1);
            List<String> snapshot = cache.keysInOrder();
            cache.put("b", 2);
            assertEquals(List.of("a"), snapshot);
            assertEquals(List.of("a", "b"), cache.keysInOrder());
        }
    }

    @Nested
    @DisplayName("Statistics tests")
    class StatisticsTests {

        private LruCache<String, Integer> cache;

        @BeforeEach
        void setUp() {
            cache = new LruCache<>(3);
        }

        @Test
        void initialStats() {
            assertEquals(0, cache.hits());
            assertEquals(0, cache.misses());
            assertEquals(0.0, cache.hitRate());
        }

        @Test
        void hitsCounted() {
            cache.put("a", 1);
            cache.get("a");
            cache.get("a");
            assertEquals(2, cache.hits());
            assertEquals(0, cache.misses());
        }

        @Test
        void missesCounted() {
            cache.get("x");
            cache.get("y");
            assertEquals(0, cache.hits());
            assertEquals(2, cache.misses());
        }

        @Test
        void hitRateComputed() {
            cache.put("a", 1);
            cache.get("a");
            cache.get("x");
            assertEquals(0.5, cache.hitRate(), 0.0001);
        }

        @Test
        void hitRateAllHits() {
            cache.put("a", 1);
            cache.get("a");
            assertEquals(1.0, cache.hitRate(), 0.0001);
        }

        @Test
        void hitRateAllMisses() {
            cache.get("x");
            assertEquals(0.0, cache.hitRate(), 0.0001);
        }

        @Test
        void peekDoesNotAffectStats() {
            cache.put("a", 1);
            cache.peek("a");
            cache.peek("x");
            assertEquals(0, cache.hits());
            assertEquals(0, cache.misses());
        }

        @Test
        void containsKeyDoesNotAffectStats() {
            cache.put("a", 1);
            cache.containsKey("a");
            cache.containsKey("x");
            assertEquals(0, cache.hits());
            assertEquals(0, cache.misses());
        }
    }

    @Nested
    @DisplayName("Edge case tests")
    class EdgeCaseTests {

        @Test
        void capacityOneCache() {
            LruCache<String, Integer> cache = new LruCache<>(1);
            cache.put("a", 1);
            assertEquals(1, cache.get("a"));
            cache.put("b", 2);
            assertFalse(cache.containsKey("a"));
            assertEquals(2, cache.get("b"));
        }

        @Test
        void capacityOneRepeatedReplace() {
            LruCache<String, Integer> cache = new LruCache<>(1);
            cache.put("a", 1);
            cache.put("a", 2);
            cache.put("a", 3);
            assertEquals(1, cache.size());
            assertEquals(3, cache.get("a"));
        }

        @Test
        void removeThenPutNewKey() {
            LruCache<String, Integer> cache = new LruCache<>(2);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.remove("a");
            cache.put("c", 3);
            assertEquals(2, cache.size());
            assertTrue(cache.containsKey("b"));
            assertTrue(cache.containsKey("c"));
        }

        @Test
        void removeThenReAddOrder() {
            LruCache<String, Integer> cache = new LruCache<>(3);
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            cache.remove("b");
            cache.put("b", 20);
            assertEquals(List.of("a", "c", "b"), cache.keysInOrder());
        }

        @Test
        void largeNumberOfOperations() {
            LruCache<Integer, Integer> cache = new LruCache<>(100);
            for (int i = 0; i < 1000; i++) {
                cache.put(i, i * 10);
            }
            assertEquals(100, cache.size());
            for (int i = 900; i < 1000; i++) {
                assertEquals(i * 10, cache.get(i));
            }
        }

        @Test
        void resizeUpThenEvict() {
            LruCache<String, Integer> cache = new LruCache<>(1);
            cache.put("a", 1);
            cache.resize(3);
            cache.put("b", 2);
            cache.put("c", 3);
            assertEquals(3, cache.size());
            assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
        }

        @Test
        void clearOnEmptyCache() {
            LruCache<String, Integer> cache = new LruCache<>(3);
            cache.clear();
            assertEquals(0, cache.size());
        }

        @Test
        void getAfterClear() {
            LruCache<String, Integer> cache = new LruCache<>(3);
            cache.put("a", 1);
            cache.clear();
            assertNull(cache.get("a"));
            assertEquals(1, cache.misses());
        }
    }
}
