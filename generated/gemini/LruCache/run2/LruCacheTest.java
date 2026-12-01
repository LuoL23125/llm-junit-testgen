package edu.neu.testgen;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertAll;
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

    @Nested
    @DisplayName("Constructor and Initial State")
    class ConstructorTests {

        @Test
        @DisplayName("Should initialize empty cache with given capacity")
        void testValidInitialization() {
            assertEquals(3, cache.capacity());
            assertEquals(0, cache.size());
            assertEquals(0, cache.hits());
            assertEquals(0, cache.misses());
            assertEquals(0.0, cache.hitRate());
            assertTrue(cache.keysInOrder().isEmpty());
        }

        @ParameterizedTest(name = "Capacity {0} is invalid")
        @ValueSource(ints = {0, -1, -100})
        @DisplayName("Should throw IllegalArgumentException when capacity < 1")
        void testInvalidCapacity(int invalidCapacity) {
            assertThrows(IllegalArgumentException.class, () -> new LruCache<String, Integer>(invalidCapacity));
            assertThrows(IllegalArgumentException.class, () -> new LruCache<String, Integer>(invalidCapacity, (k, v) -> {}));
        }

        @Test
        @DisplayName("Should initialize properly with eviction listener")
        void testInitializationWithListener() {
            LruCache<String, Integer> cacheWithListener = new LruCache<>(2, (k, v) -> {});
            assertEquals(2, cacheWithListener.capacity());
            assertEquals(0, cacheWithListener.size());
        }
    }

    @Nested
    @DisplayName("Null Argument Validation")
    class NullCheckTests {

        @Test
        @DisplayName("Should throw NullPointerException on null keys and values")
        void testNullChecks() {
            assertAll(
                    () -> assertThrows(NullPointerException.class, () -> cache.get(null)),
                    () -> assertThrows(NullPointerException.class, () -> cache.peek(null)),
                    () -> assertThrows(NullPointerException.class, () -> cache.containsKey(null)),
                    () -> assertThrows(NullPointerException.class, () -> cache.put(null, 1)),
                    () -> assertThrows(NullPointerException.class, () -> cache.put("key", null)),
                    () -> assertThrows(NullPointerException.class, () -> cache.remove(null))
            );
        }
    }

    @Nested
    @DisplayName("Basic Put, Get, Peek, Contains, and Remove")
    class BasicOperationsTests {

        @Test
        @DisplayName("Should put new entries and return null")
        void testPutNewEntries() {
            assertNull(cache.put("A", 1));
            assertNull(cache.put("B", 2));
            assertEquals(2, cache.size());
            assertEquals(1, cache.get("A"));
            assertEquals(2, cache.get("B"));
        }

        @Test
        @DisplayName("Should update existing entry and return old value")
        void testPutExistingKey() {
            cache.put("A", 1);
            Integer oldValue = cache.put("A", 100);

            assertEquals(1, oldValue);
            assertEquals(100, cache.peek("A"));
            assertEquals(1, cache.size());
        }

        @Test
        @DisplayName("Peek and containsKey should not affect hits, misses, or hitRate")
        void testPeekAndContainsKey() {
            cache.put("A", 1);

            assertTrue(cache.containsKey("A"));
            assertFalse(cache.containsKey("B"));
            assertEquals(1, cache.peek("A"));
            assertNull(cache.peek("B"));

            assertEquals(0, cache.hits());
            assertEquals(0, cache.misses());
            assertEquals(0.0, cache.hitRate());
        }

        @Test
        @DisplayName("Remove should delete entry and return previous value without triggering listener")
        void testRemove() {
            List<String> evictedKeys = new ArrayList<>();
            LruCache<String, Integer> listenerCache = new LruCache<>(2, (k, v) -> evictedKeys.add(k));

            listenerCache.put("A", 1);
            assertEquals(1, listenerCache.remove("A"));
            assertNull(listenerCache.remove("A"));
            assertNull(listenerCache.remove("nonexistent"));
            assertEquals(0, listenerCache.size());
            assertFalse(listenerCache.containsKey("A"));
            assertTrue(evictedKeys.isEmpty());
        }

        @Test
        @DisplayName("Clear should remove all entries and reset linked list without clearing stats")
        void testClear() {
            List<String> evicted = new ArrayList<>();
            LruCache<String, Integer> listenerCache = new LruCache<>(2, (k, v) -> evicted.add(k));

            listenerCache.put("A", 1);
            listenerCache.put("B", 2);
            listenerCache.get("A"); // hit
            listenerCache.get("Z"); // miss

            listenerCache.clear();

            assertEquals(0, listenerCache.size());
            assertTrue(listenerCache.keysInOrder().isEmpty());
            assertTrue(evicted.isEmpty());
            assertEquals(1, listenerCache.hits());
            assertEquals(1, listenerCache.misses());

            // Cache should still accept new items after clear
            listenerCache.put("C", 3);
            assertEquals(1, listenerCache.size());
            assertEquals(3, listenerCache.get("C"));
        }
    }

    @Nested
    @DisplayName("Recency and LRU Eviction")
    class RecencyAndEvictionTests {

        @Test
        @DisplayName("Entries should be ordered from least recently used to most recently used")
        void testBasicRecencyOrder() {
            cache.put("A", 1);
            cache.put("B", 2);
            cache.put("C", 3);

            assertEquals(List.of("A", "B", "C"), cache.keysInOrder());
        }

        @Test
        @DisplayName("get() on present key should move it to most recently used")
        void testGetUpdatesRecency() {
            cache.put("A", 1);
            cache.put("B", 2);
            cache.put("C", 3);

            cache.get("A"); // A becomes MRU
            assertEquals(List.of("B", "C", "A"), cache.keysInOrder());

            cache.get("B"); // B becomes MRU
            assertEquals(List.of("C", "A", "B"), cache.keysInOrder());
        }

        @Test
        @DisplayName("put() replacing existing key should move it to most recently used without calling listener")
        void testPutUpdateUpdatesRecency() {
            List<String> evicted = new ArrayList<>();
            LruCache<String, Integer> listenerCache = new LruCache<>(3, (k, v) -> evicted.add(k));

            listenerCache.put("A", 1);
            listenerCache.put("B", 2);
            listenerCache.put("C", 3);

            listenerCache.put("A", 10); // A becomes MRU
            assertEquals(List.of("B", "C", "A"), listenerCache.keysInOrder());
            assertTrue(evicted.isEmpty());
        }

        @Test
        @DisplayName("peek(), containsKey(), and keysInOrder() should not affect recency")
        void testPassiveOperationsDoNotAlterRecency() {
            cache.put("A", 1);
            cache.put("B", 2);
            cache.put("C", 3);

            cache.peek("A");
            cache.containsKey("A");
            cache.size();
            cache.keysInOrder();

            assertEquals(List.of("A", "B", "C"), cache.keysInOrder());
        }

        @Test
        @DisplayName("Eviction should evict LRU entry when full and notify listener")
        void testEvictionPolicyAndListener() {
            List<String> evictedKeys = new ArrayList<>();
            List<Integer> evictedValues = new ArrayList<>();
            LruCache<String, Integer> listenerCache = new LruCache<>(2, (k, v) -> {
                evictedKeys.add(k);
                evictedValues.add(v);
            });

            listenerCache.put("A", 1);
            listenerCache.put("B", 2);
            listenerCache.put("C", 3); // A should be evicted

            assertEquals(List.of("A"), evictedKeys);
            assertEquals(List.of(1), evictedValues);
            assertFalse(listenerCache.containsKey("A"));
            assertEquals(List.of("B", "C"), listenerCache.keysInOrder());

            listenerCache.get("B"); // B is MRU, C is LRU
            listenerCache.put("D", 4); // C should be evicted

            assertEquals(List.of("A", "C"), evictedKeys);
            assertEquals(List.of(1, 3), evictedValues);
            assertEquals(List.of("B", "D"), listenerCache.keysInOrder());
        }

        @Test
        @DisplayName("keysInOrder() should return an unmodifiable list")
        void testKeysInOrderUnmodifiable() {
            cache.put("A", 1);
            List<String> keys = cache.keysInOrder();
            assertThrows(UnsupportedOperationException.class, () -> keys.add("B"));
        }
    }

    @Nested
    @DisplayName("Resize Operations")
    class ResizeTests {

        @Test
        @DisplayName("Expanding capacity should not evict entries")
        void testExpandCapacity() {
            cache.put("A", 1);
            cache.put("B", 2);
            cache.put("C", 3);

            cache.resize(5);
            assertEquals(5, cache.capacity());
            assertEquals(3, cache.size());
            assertEquals(List.of("A", "B", "C"), cache.keysInOrder());
        }

        @Test
        @DisplayName("Shrinking capacity should evict LRU entries and notify listener")
        void testShrinkCapacity() {
            List<String> evicted = new ArrayList<>();
            LruCache<String, Integer> listenerCache = new LruCache<>(4, (k, v) -> evicted.add(k));

            listenerCache.put("A", 1);
            listenerCache.put("B", 2);
            listenerCache.put("C", 3);
            listenerCache.put("D", 4);

            listenerCache.resize(2);

            assertEquals(2, listenerCache.capacity());
            assertEquals(2, listenerCache.size());
            assertEquals(List.of("A", "B"), evicted);
            assertEquals(List.of("C", "D"), listenerCache.keysInOrder());
        }

        @ParameterizedTest(name = "New capacity {0} is invalid")
        @ValueSource(ints = {0, -1, -5})
        @DisplayName("Resize should throw IllegalArgumentException when new capacity < 1")
        void testInvalidResize(int invalidCapacity) {
            assertThrows(IllegalArgumentException.class, () -> cache.resize(invalidCapacity));
        }
    }

    @Nested
    @DisplayName("Cache Statistics")
    class StatisticsTests {

        @Test
        @DisplayName("Should accurately record hits, misses, and hit rate")
        void testStatsCalculations() {
            cache.put("A", 1);
            cache.put("B", 2);

            assertEquals(0, cache.hits());
            assertEquals(0, cache.misses());
            assertEquals(0.0, cache.hitRate());

            cache.get("A"); // Hit 1
            cache.get("B"); // Hit 2
            cache.get("C"); // Miss 1
            cache.get("D"); // Miss 2

            assertEquals(2, cache.hits());
            assertEquals(2, cache.misses());
            assertEquals(0.5, cache.hitRate(), 1e-9);

            cache.get("A"); // Hit 3
            assertEquals(3, cache.hits());
            assertEquals(2, cache.misses());
            assertEquals(0.6, cache.hitRate(), 1e-9);
        }
    }
}
