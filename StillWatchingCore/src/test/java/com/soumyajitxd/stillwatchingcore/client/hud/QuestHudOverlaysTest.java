/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.client.hud;

import com.soumyajitxd.stillwatchingcore.config.StillWatchingConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class QuestHudOverlaysTest {

    @Test
    void defaultBottomRightAnchorAvoidsTopLeftMinimap() {
        QuestHudOverlays.ScreenPos pos = QuestHudOverlays.computeNotificationPosition(
                StillWatchingConfig.NotificationAnchor.BOTTOM_RIGHT,
                854, 480, 218, 56, 8, 0, 0
        );
        assertEquals(854 - 218 - 8, pos.x());
        assertEquals(480 - 56 - 8, pos.y());
        assertTrue(pos.x() > 400);
        assertTrue(pos.y() > 300);
    }

    @Test
    void offsetsAreClampedWithinSafeMargins() {
        QuestHudOverlays.ScreenPos pos = QuestHudOverlays.computeNotificationPosition(
                StillWatchingConfig.NotificationAnchor.TOP_LEFT,
                400, 300, 150, 48, 8, -200, -200
        );
        assertEquals(8, pos.x());
        assertEquals(8, pos.y());
    }
}
