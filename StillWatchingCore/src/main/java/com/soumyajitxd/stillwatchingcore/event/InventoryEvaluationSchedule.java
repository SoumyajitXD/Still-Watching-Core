/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.event;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Server-thread inventory invalidation. The inventory version is a fast signal,
 * and periodic reconciliation covers mutations that bypass it.
 */
final class InventoryEvaluationSchedule {
    private final Map<UUID, Integer> evaluatedVersions = new HashMap<>();

    boolean isDue(UUID playerId, int inventoryVersion, boolean periodic) {
        Integer previous = evaluatedVersions.get(playerId);
        return periodic || previous == null || previous != inventoryVersion;
    }

    void evaluated(UUID playerId, int inventoryVersion) {
        evaluatedVersions.put(playerId, inventoryVersion);
    }

    void invalidate(UUID playerId) {
        evaluatedVersions.remove(playerId);
    }

    void evict(UUID playerId) {
        evaluatedVersions.remove(playerId);
    }

    void clear() {
        evaluatedVersions.clear();
    }
}
