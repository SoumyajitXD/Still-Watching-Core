/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.performance;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * Bounded, synchronized LRU lookup cache with explicit lifecycle invalidation.
 * Designed for low-allocation hot-path lookups where keys are small, finite sets (e.g., EntityType).
 */
public final class BoundedLookupCache<K, V> {
    private final int maxEntries;
    private final Map<K, V> map;
    private long hits = 0L;
    private long misses = 0L;

    public BoundedLookupCache(int maxEntries) {
        if (maxEntries < 1) {
            throw new IllegalArgumentException("maxEntries must be >= 1");
        }
        this.maxEntries = maxEntries;
        this.map = new LinkedHashMap<>(Math.min(maxEntries, 64), 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
                return size() > BoundedLookupCache.this.maxEntries;
            }
        };
    }

    public synchronized V getOrCompute(K key, Function<K, V> loader) {
        V existing = map.get(key);
        if (existing != null) {
            hits++;
            return existing;
        }
        misses++;
        V computed = loader.apply(key);
        if (computed != null) {
            map.put(key, computed);
        }
        return computed;
    }

    public synchronized void invalidateAll() {
        map.clear();
    }

    public synchronized int size() {
        return map.size();
    }

    public synchronized long hits() {
        return hits;
    }

    public synchronized long misses() {
        return misses;
    }

    public int maxEntries() {
        return maxEntries;
    }
}
