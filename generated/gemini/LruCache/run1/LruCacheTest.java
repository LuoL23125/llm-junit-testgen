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
    @DisplayName("Constructor and Validation")
    class ConstructorTests {

        @ParameterizedTest
        @ValueSource(ints = {0, -1, -100})
        @DisplayName("Should throw IllegalArgumentException when capacity < 1")
        void shouldThrowExceptionForInvalidCapacity(int invalidCapacity) {
            assertThrows(IllegalArgumentException.class, () -> new LruCache<String, Integer>(invalidCapacity));
            assertThrows(IllegalArgumentException.class, () -> new LruCache<String, Integer>(invalidCapacity, (k, v) -> {}));
        }

        @Test
        @DisplayName("Should initialize cache properly with valid capacity")
        void shouldInitializeProperly() {
            LruCache<String, String> localCache = new LruCache<>(5);
            assertAll(
                    () -> assertEquals(5, localCache.capacity()),
                    () -> assertEquals(0, localCache.size()),
                    () -> assertEquals(0L, localCache.hits()),
                    () -> assertEquals(0L, localCache.misses()),
                    () -> assertEquals(0.0, localCache.hitRate()),
                    () -> assertTrue(localCache.keysInOrder().isEmpty())
            );
        }
    }

    @Nested
    @DisplayName("Put and Get Operations")
    class PutAndGetTests {

        @Test
        @DisplayName("Should insert elements and retrieve them")
        void shouldPutAndGet() {
            assertNull(cache.put("a", 1));
            assertNull(cache.put("b", 2));

            assertEquals(1, cache.get("a"));
            assertEquals(2, cache.get("b"));
            assertEquals(2, cache.size());
        }

        @Test
        @DisplayName("Should overwrite existing key and return old value without eviction")
        void shouldUpdateExistingKey() {
            assertNull(cache.put("k1", 100));
            assertEquals(100, cache.put("k1", 200));
            assertEquals(200, cache.get("k1"));
            assertEquals(1, cache.size());
        }

        @Test
        @DisplayName("Should throw NullPointerException when null key or value passed")
        void shouldThrowNullPointerException() {
            assertThrows(NullPointerException.class, () -> cache.put(null, 1));
            assertThrows(NullPointerException.class, () -> cache.put("a", null));
            assertThrows(NullPointerException.class, () -> cache.get(null));
            assertThrows(NullPointerException.class, () -> cache.peek(null));
            assertThrows(NullPointerException.class, () -> cache.containsKey(null));
            assertThrows(NullPointerException.class, () -> cache.remove(null));
        }

        @Test
        @DisplayName("Should return null on cache miss")
        void shouldReturnNullOnMiss() {
            assertNull(cache.get("missing"));
            assertNull(cache.peek("missing"));
            assertFalse(cache.containsKey("missing"));
        }
    }

    @Nested
    @DisplayName("Recency and LRU Ordering")
    class RecencyTests {

        @Test
        @DisplayName("Put operation should move entry to most recent")
        void putShouldUpdateRecency() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);
            assertEquals(List.of("a", "b", "c"), cache.keysInOrder());

            // Updating existing key "a" should make it most recently used
            cache.put("a", 10);
            assertEquals(List.of("b", "c", "a"), cache.keysInOrder());
        }

        @Test
        @DisplayName("Get hit should move entry to most recent")
        void getHitShouldUpdateRecency() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);

            assertEquals(1, cache.get("a")); // "a" accessed, moves to MRU
            assertEquals(List.of("b", "c", "a"), cache.keysInOrder());

            assertEquals(2, cache.get("b")); // "b" accessed, moves to MRU
            assertEquals(List.of("c", "a", "b"), cache.keysInOrder());
        }

        @Test
        @DisplayName("Peek, containsKey, size, and keysInOrder should not alter recency")
        void nonMutatingOperationsShouldNotAffectRecency() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);

            assertEquals(List.of("a", "b", "c"), cache.keysInOrder());

            assertEquals(1, cache.peek("a"));
            assertTrue(cache.containsKey("a"));
            assertEquals(3, cache.size());
            assertEquals(List.of("a", "b", "c"), cache.keysInOrder());
        }

        @Test
        @DisplayName("keysInOrder should return an unmodifiable list")
        void keysInOrderShouldBeUnmodifiable() {
            cache.put("a", 1);
            List<String> keys = cache.keysInOrder();
            assertThrows(UnsupportedOperationException.class, () -> keys.add("b"));
        }
    }

    @Nested
    @DisplayName("Eviction and Listener")
    class EvictionTests {

        @Test
        @DisplayName("Should evict least recently used entry when full")
        void shouldEvictLruOnPut() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);

            // Access "a", making "b" the least recently used
            cache.get("a");
            assertEquals(List.of("b", "c", "a"), cache.keysInOrder());

            // Put new entry "d", should evict "b"
            cache.put("d", 4);

            assertAll(
                    () -> assertEquals(3, cache.size()),
                    () -> assertFalse(cache.containsKey("b")),
                    () -> assertTrue(cache.containsKey("a")),
                    () -> assertTrue(cache.containsKey("c")),
                    () -> assertTrue(cache.containsKey("d")),
                    () -> assertEquals(List.of("c", "a", "d"), cache.keysInOrder())
            );
        }

        @Test
        @DisplayName("Eviction listener should be called on eviction via put")
        void shouldNotifyEvictionListenerOnPut() {
            List<String> evictedKeys = new ArrayList<>();
            List<Integer> evictedValues = new ArrayList<>();

            LruCache<String, Integer> monitoredCache = new LruCache<>(2, (k, v) -> {
                evictedKeys.add(k);
                evictedValues.add(v);
            });

            monitoredCache.put("x", 10);
            monitoredCache.put("y", 20);
            monitoredCache.put("z", 30); // Evicts "x"

            assertEquals(List.of("x"), evictedKeys);
            assertEquals(List.of(10), evictedValues);

            // Updating existing key must NOT trigger eviction listener
            monitoredCache.put("y", 200);
            assertEquals(1, evictedKeys.size());
        }

        @Test
        @DisplayName("Eviction listener should NOT be called on remove or clear")
        void shouldNotNotifyListenerOnRemoveOrClear() {
            List<String> evictedKeys = new ArrayList<>();
            LruCache<String, Integer> monitoredCache = new LruCache<>(2, (k, v) -> evictedKeys.add(k));

            monitoredCache.put("a", 1);
            monitoredCache.put("b", 2);

            monitoredCache.remove("a");
            assertTrue(evictedKeys.isEmpty());

            monitoredCache.clear();
            assertTrue(evictedKeys.isEmpty());
        }
    }

    @Nested
    @DisplayName("Remove and Clear Operations")
    class RemoveAndClearTests {

        @Test
        @DisplayName("Should remove entries correctly")
        void shouldRemoveEntry() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.put("c", 3);

            assertEquals(2, cache.remove("b"));
            assertNull(cache.remove("b"));
            assertFalse(cache.containsKey("b"));
            assertEquals(2, cache.size());
            assertEquals(List.of("a", "c"), cache.keysInOrder());

            // Remove head and tail
            assertEquals(1, cache.remove("a"));
            assertEquals(List.of("c"), cache.keysInOrder());

            assertEquals(3, cache.remove("c"));
            assertEquals(0, cache.size());
            assertTrue(cache.keysInOrder().isEmpty());
        }

        @Test
        @DisplayName("Should clear cache completely while keeping stats")
        void shouldClearCache() {
            cache.put("a", 1);
            cache.put("b", 2);
            cache.get("a");
            cache.get("missing");

            cache.clear();

            assertAll(
                    () -> assertEquals(0, cache.size()),
                    () -> assertEquals(3, cache.capacity()),
                    () -> assertTrue(cache.keysInOrder().isEmpty()),
                    () -> assertFalse(cache.containsKey("a")),
                    () -> assertEquals(1L, cache.hits()),
                    () -> assertEquals(1L, cache.misses())
            );

            // Ensure cache remains usable after clear
            cache.put("z", 99);
            assertEquals(1, cache.size());
            assertEquals(99, cache.get("z"));
        }
    }

    @Nested
    @DisplayName("Resize Operation")
    class ResizeTests {

        @Test
        @DisplayName("Should throw IllegalArgumentException if newCapacity < 1")
        void shouldThrowExceptionForInvalidResizeCapacity() {
            assertThrows(IllegalArgumentException.class, () -> cache.resize(0));
            assertThrows(IllegalArgumentException.class, () -> cache.resize(-5));
        }

        @Test
        @DisplayName("Expanding capacity should preserve entries and ordering")
        void shouldExpandCapacity() {
            cache.put("a", 1);
            cache.put("b", 2);

            cache.resize(5);

            assertEquals(5, cache.capacity());
            assertEquals(2, cache.size());
            assertEquals(List.of("a", "b"), cache.keysInOrder());

            cache.put("c", 3);
            cache.put("d", 4);
            cache.put("e", 5);
            assertEquals(5, cache.size());
        }

        @Test
        @DisplayName("Shrinking capacity should evict LRU entries and notify listener")
        void shouldShrinkCapacityAndEvict() {
            List<String> evicted = new ArrayList<>();
            LruCache<String, Integer> monitoredCache = new LruCache<>(4, (k, v) -> evicted.add(k));

            monitoredCache.put("a", 1);
            monitoredCache.put("b", 2);
            monitoredCache.put("c", 3);
            monitoredCache.put("d", 4);

            // Access "a" so recency order becomes: b, c, d, a
            monitoredCache.get("a");

            monitoredCache.resize(2);

            assertAll(
                    () -> assertEquals(2, monitoredCache.capacity()),
                    () -> assertEquals(2, monitoredCache.size()),
                    () -> assertEquals(List.of("b", "c"), evicted),
                    () -> assertEquals(List.of("d", "a"), monitoredCache.keysInOrder()),
                    () -> assertFalse(monitoredCache.containsKey("b")),
                    () -> assertFalse(monitoredCache.containsKey("c")),
                    () -> assertTrue(monitoredCache.containsKey("d")),
                    () -> assertTrue(monitoredCache.containsKey("a"))
            );
        }
    }

    @Nested
    @DisplayName("Statistics Tracking")
    class StatisticsTests {

        @Test
        @DisplayName("Hits, misses, and hitRate should calculate correctly")
        void shouldTrackStatistics() {
            assertEquals(0L, cache.hits());
            assertEquals(0L, cache.misses());
            assertEquals(0.0, cache.hitRate());

            cache.put("a", 1);
            cache.put("b", 2);

            // 1 hit
            cache.get("a");
            assertEquals(1L, cache.hits());
            assertEquals(0L, cache.misses());
            assertEquals(1.0, cache.hitRate());

            // 1 miss
            cache.get("non-existent");
            assertEquals(1L, cache.hits());
            assertEquals(1L, cache.misses());
            assertEquals(0.5, cache.hitRate());

            // 2 more hits
            cache.get("a");
            cache.get("b");
            assertEquals(3L, cache.hits());
            assertEquals(1L, cache.misses());
            assertEquals(0.75, cache.hitRate());
        }

        @Test
        @DisplayName("Peek and containsKey should not affect hits or misses")
        void peekAndContainsKeyShouldNotAffectStats() {
            cache.put("a", 1);

            cache.peek("a");
            cache.peek("non-existent");
            cache.containsKey("a");
            cache.containsKey("non-existent");

            assertEquals(0L, cache.hits());
            assertEquals(0L, cache.misses());
            assertEquals(0.0, cache.hitRate());
        }
    }

    @Nested
    @DisplayName("Boundary and Edge Cases")
    class EdgeCaseTests {

        @Test
        @DisplayName("Cache with capacity 1 works correctly")
        void singleElementCapacity() {
            List<String> evicted = new ArrayList<>();
            LruCache<String, String> singleCache = new LruCache<>(1, (k, v) -> evicted.add(k));

            singleCache.put("k1", "v1");
            assertEquals(1, singleCache.size());
            assertEquals("v1", singleCache.get("k1"));

            singleCache.put("k2", "v2");
            assertEquals(1, singleCache.size());
            assertNull(singleCache.get("k1"));
            assertEquals("v2", singleCache.get("k2"));
            assertEquals(List.of("k1"), evicted);

            singleCache.resize(1);
            assertEquals(1, singleCache.size());
        }

        @Test
        @DisplayName("Single element cache remove and clear")
        void singleElementRemoveAndClear() {
            LruCache<String, String> singleCache = new LruCache<>(1);
            singleCache.put("k1", "v1");
            assertEquals("v1", singleCache.remove("k1"));
            assertEquals(0, singleCache.size());
            assertTrue(singleCache.keysInOrder().isEmpty());

            singleCache.put("k2", "v2");
            singleCache.clear();
            assertEquals(0, singleCache.size());
            assertTrue(singleCache.keysInOrder().isEmpty());
        }
    }
}
