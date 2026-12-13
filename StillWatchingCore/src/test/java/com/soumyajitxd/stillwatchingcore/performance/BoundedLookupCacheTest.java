/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.performance;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class BoundedLookupCacheTest {

    @Test
    void evictsOldestAndInvalidatesViaRegistry() {
        BoundedLookupCache<String, Integer> cache =
                CacheLifecycleRegistry.register(new BoundedLookupCache<>(3));
        AtomicInteger loads = new AtomicInteger();

        assertEquals(1, cache.getOrCompute("a", k -> loads.incrementAndGet()));
        assertEquals(1, cache.getOrCompute("a", k -> loads.incrementAndGet()));
        assertEquals(1L, cache.hits());
        assertEquals(1L, cache.misses());

        cache.getOrCompute("b", k -> loads.incrementAndGet());
        cache.getOrCompute("c", k -> loads.incrementAndGet());
        cache.getOrCompute("d", k -> loads.incrementAndGet());
        assertEquals(3, cache.size());

        CacheLifecycleRegistry.invalidateAll("test");
        assertEquals(0, cache.size());
    }
}
