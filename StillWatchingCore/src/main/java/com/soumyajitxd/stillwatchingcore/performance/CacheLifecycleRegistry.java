/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.performance;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Central lifecycle coordinator for Still Watching Core's bounded caches.
 * Ensures caches are invalidated on resource reloads, config reloads, and world/server teardown.
 */
public final class CacheLifecycleRegistry {
    private static final List<BoundedLookupCache<?, ?>> CACHES = new CopyOnWriteArrayList<>();

    private CacheLifecycleRegistry() {}

    public static <K, V> BoundedLookupCache<K, V> register(BoundedLookupCache<K, V> cache) {
        CACHES.add(cache);
        return cache;
    }

    public static void invalidateAll(String reason) {
        for (BoundedLookupCache<?, ?> cache : CACHES) {
            cache.invalidateAll();
        }
    }

    public static int registeredCount() {
        return CACHES.size();
    }
}
