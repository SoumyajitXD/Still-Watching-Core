// SPDX-License-Identifier: Apache-2.0
package com.soumyajitxd.stillwatchingcore.quest.progression;

import com.soumyajitxd.stillwatchingcore.quest.persistence.QuestNbtCodec;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import java.util.Map;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class RecordAllocationTest {
    @Test void emptyRecordsRoundTripAndViewsStayLive() {
        var id = new UUID(1,2);
        var key = new ResourceLocation("stillwatchingcore:timber_protocol");
        var data = new PlayerQuestData(id);
        var record = data.getOrCreateRecord(key);
        assertFalse(record.setObjectiveProgress("logs",0));
        assertFalse(record.removeObjectiveProgress("logs"));
        record.markCompleted(123);
        var loaded = QuestNbtCodec.loadAll(QuestNbtCodec.saveAll(Map.of(id,data))).players().get(id).getRecord(key);
        assertTrue(loaded.isCompleted());
        assertFalse(loaded.hasRewardEntries());
        assertFalse(loaded.hasObjectiveEntries());
        var progress = loaded.getObjectiveProgressView();
        var rewards = loaded.getClaimedRewardIdsView();
        loaded.setObjectiveProgress("logs",16);
        assertEquals(16L, progress.get("logs"));
        assertTrue(loaded.markRewardClaimed("r1"));
        for (int i=0;i<1000;i++) assertFalse(loaded.markRewardClaimed("r1"));
        assertEquals(1,rewards.size());
        assertTrue(rewards.contains("r1"));
        assertThrows(UnsupportedOperationException.class,rewards::clear);
        assertThrows(UnsupportedOperationException.class,progress::clear);
    }
}
