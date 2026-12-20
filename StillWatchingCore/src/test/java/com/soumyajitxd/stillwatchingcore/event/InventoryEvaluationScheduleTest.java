/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.event;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InventoryEvaluationScheduleTest {
    @Test
    void coalescesSignalsAndRetainsFallbackForUnsignaledChanges() {
        var schedule = new InventoryEvaluationSchedule();
        UUID player = UUID.randomUUID();
        assertTrue(schedule.isDue(player, 1, false));
        schedule.evaluated(player, 1);
        assertFalse(schedule.isDue(player, 1, false));
        assertTrue(schedule.isDue(player, 2, false));

        schedule.invalidate(player);
        schedule.invalidate(player);
        assertTrue(schedule.isDue(player, 1, false));
        schedule.evaluated(player, 1);
        assertFalse(schedule.isDue(player, 1, false));
        assertTrue(schedule.isDue(player, 1, true));
    }

    @Test
    void cleanupDiscardsSessionMarkersWithoutAffectingAnotherPlayer() {
        var schedule = new InventoryEvaluationSchedule();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        schedule.evaluated(first, 1);
        schedule.evaluated(second, 1);
        schedule.evict(first);
        assertTrue(schedule.isDue(first, 1, false));
        assertFalse(schedule.isDue(second, 1, false));
        schedule.clear();
        assertTrue(schedule.isDue(second, 1, false));
    }
}
