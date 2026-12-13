/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.performance;

import com.soumyajitxd.stillwatchingcore.diagnostics.RollingLatencyBuffer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Representative offline microbenchmark for Overwatch Diagnostics ring buffer and BoundedLookupCache.
 * Note: Offline CPU timings do not directly translate to Minecraft FPS.
 */
class OfflineBenchmarkTest {

    @Test
    void benchmarkRollingBufferAndBoundedCache() {
        RollingLatencyBuffer buf = new RollingLatencyBuffer(600, 50_000_000L);
        for (int i = 0; i < 10_000; i++) {
            buf.record(100_000L + (i & 1023));
        }
        long t0 = System.nanoTime();
        for (int i = 0; i < 100_000; i++) {
            buf.record(100_000L + (i & 1023));
        }
        long recordNs = System.nanoTime() - t0;

        BoundedLookupCache<String, Boolean> cache = new BoundedLookupCache<>(256);
        String[] keys = new String[32];
        for (int i = 0; i < keys.length; i++) {
            keys[i] = "modid:entity_" + i;
        }
        for (int i = 0; i < 5_000; i++) {
            cache.getOrCompute(keys[i & 31], k -> k.endsWith("0"));
        }
        long c0 = System.nanoTime();
        int sink = 0;
        for (int i = 0; i < 100_000; i++) {
            if (cache.getOrCompute(keys[i & 31], k -> k.endsWith("0"))) {
                sink++;
            }
        }
        long cacheNs = System.nanoTime() - c0;

        System.out.printf("[OfflineBenchmark] RollingLatencyBuffer 100k records: %.2f ms (%.1f ns/op)%n",
                recordNs / 1_000_000.0, recordNs / 100_000.0);
        System.out.printf("[OfflineBenchmark] BoundedLookupCache 100k hits: %.2f ms (%.1f ns/op, sink=%d)%n",
                cacheNs / 1_000_000.0, cacheNs / 100_000.0, sink);

        assertTrue(recordNs > 0);
        assertTrue(cacheNs > 0);
    }
}
