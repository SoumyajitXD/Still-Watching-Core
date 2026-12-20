/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.network;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Bounded per-player cooldown rate limiter for client-to-server quest requests.
 */
public final class ServerRateLimiter {
    private static final int MAX_TRACKED_PLAYERS = 512;

    private final Map<UUID, Long> lastRequestMs = Collections.synchronizedMap(
            new LinkedHashMap<>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<UUID, Long> eldest) {
                    return size() > MAX_TRACKED_PLAYERS;
                }
            }
    );

    private final long minIntervalMs;
    private final AtomicLong rejectedCount = new AtomicLong();

    public ServerRateLimiter(long minIntervalMs) {
        this.minIntervalMs = minIntervalMs;
    }

    public boolean tryAcquire(UUID playerId, long nowMs) {
        if (playerId == null) {
            rejectedCount.incrementAndGet();
            return false;
        }
        synchronized (lastRequestMs) {
            Long prev = lastRequestMs.get(playerId);
            if (prev != null && (nowMs - prev) < minIntervalMs) {
                rejectedCount.incrementAndGet();
                return false;
            }
            lastRequestMs.put(playerId, nowMs);
            return true;
        }
    }

    public void evict(UUID playerId) {
        if (playerId != null) {
            synchronized (lastRequestMs) {
                lastRequestMs.remove(playerId);
            }
        }
    }

    public void clearAll() {
        synchronized (lastRequestMs) {
            lastRequestMs.clear();
        }
    }

    public long getRejectedCount() {
        return rejectedCount.get();
    }

    public int getTrackedPlayerCount() {
        synchronized (lastRequestMs) {
            return lastRequestMs.size();
        }
    }
}
