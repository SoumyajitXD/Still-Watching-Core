// SPDX-License-Identifier: Apache-2.0
package com.soumyajitxd.stillwatchingcore.client.hud;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TrackerLaneTest {
    @Test void reserveMapLaneOnlyWhenItFits() {
        assertEquals(367,QuestHudOverlays.trackerRightEdge(367,true));
        assertEquals(192,QuestHudOverlays.trackerRightEdge(368,true));
        assertEquals(320,QuestHudOverlays.trackerRightEdge(320,true));
        assertEquals(640,QuestHudOverlays.trackerRightEdge(640,false));
        assertEquals(464,QuestHudOverlays.trackerRightEdge(640,true));
    }
}
