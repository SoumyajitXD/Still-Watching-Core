/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.performance;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Central lifecycle coordinator for Still Watching Core's bounded caches.
 * Distinguishes static registry-key caches from dynamic tag/datapack caches so player logins
 * do not unnecessarily thrash registry key caches.
 */
public final class CacheLifecycleRegistry {
    public enum CacheScope {
        REGISTRY,
        TAG_AND_DATAPACK,
        DYNAMIC
    }

    private record Entry(BoundedLookupCache<?, ?> cache, CacheScope scope) {}

    private static final List<Entry> CACHES = new CopyOnWriteArrayList<>();

    private CacheLifecycleRegistry() {}

    public static <K, V> BoundedLookupCache<K, V> register(BoundedLookupCache<K, V> cache) {
        return register(cache, CacheScope.TAG_AND_DATAPACK);
    }

    public static <K, V> BoundedLookupCache<K, V> register(BoundedLookupCache<K, V> cache, CacheScope scope) {
        CACHES.add(new Entry(cache, scope));
        return cache;
    }

    public static void invalidateScope(CacheScope scope, String reason) {
        for (Entry entry : CACHES) {
            if (entry.scope() == scope) {
                entry.cache().invalidateAll();
            }
        }
    }

    public static void invalidateAll(String reason) {
        for (Entry entry : CACHES) {
            entry.cache().invalidateAll();
        }
    }

    public static int registeredCount() {
        return CACHES.size();
    }

    public static long totalHits() {
        long sum = 0L;
        for (Entry entry : CACHES) {
            sum += entry.cache().hits();
        }
        return sum;
    }

    public static long totalMisses() {
        long sum = 0L;
        for (Entry entry : CACHES) {
            sum += entry.cache().misses();
        }
        return sum;
    }

    public static int totalEntries() {
        int sum = 0;
        for (Entry entry : CACHES) {
            sum += entry.cache().size();
        }
        return sum;
    }
}
