/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.performance;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    @Test
    void selectiveScopeInvalidationPreservesRegistryCacheAcrossTagReloads() {
        BoundedLookupCache<String, String> registryCache = CacheLifecycleRegistry.register(
                new BoundedLookupCache<>(8), CacheLifecycleRegistry.CacheScope.REGISTRY
        );
        BoundedLookupCache<String, String> tagCache = CacheLifecycleRegistry.register(
                new BoundedLookupCache<>(8), CacheLifecycleRegistry.CacheScope.TAG_AND_DATAPACK
        );

        registryCache.getOrCompute("minecraft:oak_log", k -> k);
        tagCache.getOrCompute("minecraft:logs", k -> k);

        assertEquals(1, registryCache.size());
        assertEquals(1, tagCache.size());

        // Datapack / tag reload clears TAG_AND_DATAPACK without thrashing REGISTRY
        CacheLifecycleRegistry.invalidateScope(CacheLifecycleRegistry.CacheScope.TAG_AND_DATAPACK, "tags_updated");
        assertEquals(1, registryCache.size());
        assertEquals(0, tagCache.size());

        // Full teardown clears everything
        CacheLifecycleRegistry.invalidateAll("server_stopped");
        assertEquals(0, registryCache.size());
        assertEquals(0, tagCache.size());
        assertTrue(CacheLifecycleRegistry.registeredCount() >= 2);
    }
}
