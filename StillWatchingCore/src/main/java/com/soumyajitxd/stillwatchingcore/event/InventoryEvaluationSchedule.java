/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.event;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;

import java.util.UUID;

/**
 * Server-thread inventory invalidation. The inventory version is a fast signal,
 * and periodic reconciliation covers mutations that bypass it.
 * Uses a primitive-valued fastutil map to avoid Integer boxing on per-tick checks.
 */
final class InventoryEvaluationSchedule {
    private final Object2IntOpenHashMap<UUID> evaluatedVersions = new Object2IntOpenHashMap<>();

    boolean isDue(UUID playerId, int inventoryVersion, boolean periodic) {
        if (periodic) {
            return true;
        }
        return !evaluatedVersions.containsKey(playerId) || evaluatedVersions.getInt(playerId) != inventoryVersion;
    }

    void evaluated(UUID playerId, int inventoryVersion) {
        evaluatedVersions.put(playerId, inventoryVersion);
    }

    void invalidate(UUID playerId) {
        evaluatedVersions.removeInt(playerId);
    }

    void evict(UUID playerId) {
        evaluatedVersions.removeInt(playerId);
    }

    void clear() {
        evaluatedVersions.clear();
    }
}
