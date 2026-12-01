package edu.neu.testgen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;

/**
 * A fixed-capacity least-recently-used (LRU) cache.
 *
 * <h2>Recency rules</h2>
 * Each entry has a recency position. The following operations make the entry the
 * <b>most</b> recently used:
 * <ul>
 *   <li>{@link #get} when the key is present (a "hit");</li>
 *   <li>{@link #put}, both for a new key and when replacing the value of an existing key.</li>
 * </ul>
 * The following operations do <b>not</b> change recency: {@link #peek},
 * {@link #containsKey}, {@link #size}, {@link #keysInOrder}.
 *
 * <h2>Eviction</h2>
 * When {@link #put} adds a new key to a full cache, the least recently used entry is
 * evicted first. {@link #resize} to a smaller capacity evicts least recently used entries
 * until the size fits. Each evicted entry is passed to the eviction listener (if any).
 * The listener is <b>not</b> called for {@link #remove}, {@link #clear}, or when
 * {@link #put} replaces the value of an existing key.
 *
 * <h2>Statistics</h2>
 * Only {@link #get} counts towards statistics: a present key is a hit, an absent key is a
 * miss. {@link #clear} does not reset the statistics.
 *
 * <p>Null keys and null values are not allowed ({@link NullPointerException}).
 * Not thread-safe.
 *
 * @param <K> key type
 * @param <V> value type
 */
public final class LruCache<K, V> {

    private static final class Node<K, V> {
        final K key;
        V value;
        Node<K, V> prev;
        Node<K, V> next;

        Node(K key, V value) {
            this.key = key;
            this.value = value;
        }
    }

    private final Map<K, Node<K, V>> index = new HashMap<>();
    private final BiConsumer<K, V> evictionListener;
    // head.next is the least recently used entry, tail.prev the most recently used
    // head.next 是最久未用的，tail.prev 是最近使用的
    private final Node<K, V> head = new Node<>(null, null);
    private final Node<K, V> tail = new Node<>(null, null);
    private int capacity;
    private long hits;
    private long misses;

    /**
     * Creates a cache without an eviction listener.
     *
     * @throws IllegalArgumentException if {@code capacity < 1}
     */
    public LruCache(int capacity) {
        this(capacity, null);
    }

    /**
     * Creates a cache that reports evicted entries to {@code evictionListener}
     * (may be {@code null} for no listener).
     *
     * @throws IllegalArgumentException if {@code capacity < 1}
     */
    public LruCache(int capacity, BiConsumer<K, V> evictionListener) {
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity must be >= 1: " + capacity);
        }
        this.capacity = capacity;
        this.evictionListener = evictionListener;
        head.next = tail;
        tail.prev = head;
    }

    /**
     * Returns the value for {@code key}, or {@code null} if absent. A hit makes the entry
     * the most recently used.
     */
    public V get(K key) {
        Objects.requireNonNull(key, "key");
        Node<K, V> node = index.get(key);
        if (node == null) {
            misses++;
            return null;
        }
        hits++;
        moveToMostRecent(node);
        return node.value;
    }

    /** Returns the value for {@code key}, or {@code null}, without touching recency or stats. */
    public V peek(K key) {
        Objects.requireNonNull(key, "key");
        Node<K, V> node = index.get(key);
        return node == null ? null : node.value;
    }

    /** Returns whether {@code key} is present, without touching recency or stats. */
    public boolean containsKey(K key) {
        Objects.requireNonNull(key, "key");
        return index.containsKey(key);
    }

    /**
     * Associates {@code value} with {@code key} and makes it the most recently used entry.
     *
     * @return the previous value, or {@code null} if the key was new
     */
    public V put(K key, V value) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(value, "value");
        Node<K, V> node = index.get(key);
        if (node != null) {
            V previous = node.value;
            node.value = value;
            moveToMostRecent(node);
            return previous;
        }
        if (index.size() == capacity) {
            evictLeastRecent();
        }
        node = new Node<>(key, value);
        index.put(key, node);
        linkAsMostRecent(node);
        return null;
    }

    /** Removes {@code key}; returns its value, or {@code null} if absent. No listener call. */
    public V remove(K key) {
        Objects.requireNonNull(key, "key");
        Node<K, V> node = index.remove(key);
        if (node == null) {
            return null;
        }
        unlink(node);
        return node.value;
    }

    /**
     * Changes the capacity. Shrinking evicts least recently used entries (reported to the
     * listener) until {@code size() <= newCapacity}.
     *
     * @throws IllegalArgumentException if {@code newCapacity < 1}
     */
    public void resize(int newCapacity) {
        if (newCapacity < 1) {
            throw new IllegalArgumentException("capacity must be >= 1: " + newCapacity);
        }
        capacity = newCapacity;
        while (index.size() > capacity) {
            evictLeastRecent();
        }
    }

    /** Removes all entries without calling the listener. Statistics are kept. */
    public void clear() {
        index.clear();
        head.next = tail;
        tail.prev = head;
    }

    public int size() {
        return index.size();
    }

    public int capacity() {
        return capacity;
    }

    /** Returns the keys ordered from least to most recently used, as an unmodifiable snapshot. */
    public List<K> keysInOrder() {
        List<K> keys = new ArrayList<>(index.size());
        for (Node<K, V> n = head.next; n != tail; n = n.next) {
            keys.add(n.key);
        }
        return Collections.unmodifiableList(keys);
    }

    public long hits() {
        return hits;
    }

    public long misses() {
        return misses;
    }

    /** Returns {@code hits / (hits + misses)}, or {@code 0.0} if {@link #get} was never called. */
    public double hitRate() {
        long lookups = hits + misses;
        return lookups == 0 ? 0.0 : (double) hits / lookups;
    }

    private void evictLeastRecent() {
        Node<K, V> eldest = head.next;
        unlink(eldest);
        index.remove(eldest.key);
        if (evictionListener != null) {
            evictionListener.accept(eldest.key, eldest.value);
        }
    }

    private void moveToMostRecent(Node<K, V> node) {
        unlink(node);
        linkAsMostRecent(node);
    }

    private void linkAsMostRecent(Node<K, V> node) {
        node.prev = tail.prev;
        node.next = tail;
        tail.prev.next = node;
        tail.prev = node;
    }

    private void unlink(Node<K, V> node) {
        node.prev.next = node.next;
        node.next.prev = node.prev;
        node.prev = null;
        node.next = null;
    }
}
