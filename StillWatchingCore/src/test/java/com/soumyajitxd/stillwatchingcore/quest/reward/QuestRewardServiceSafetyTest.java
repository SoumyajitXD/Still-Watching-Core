/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.reward;

import com.soumyajitxd.stillwatchingcore.quest.definition.*;
import com.soumyajitxd.stillwatchingcore.quest.objective.QuestObjectiveType;
import com.soumyajitxd.stillwatchingcore.quest.persistence.QuestNbtCodec;
import com.soumyajitxd.stillwatchingcore.quest.progression.PlayerQuestData;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressRecord;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressionEngine;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class QuestRewardServiceSafetyTest {

    @Test
    void repeatedClaimAndIncompleteQuestRemainServerAuthoritative() {
        ResourceLocation chId = new ResourceLocation("stillwatchingcore", "ch1");
        ResourceLocation q1Id = new ResourceLocation("stillwatchingcore", "q1");
        ResourceLocation q2Id = new ResourceLocation("stillwatchingcore", "q2");

        ChapterDefinition ch = new ChapterDefinition(chId, 0, "Chapter 1", "",
                QuestIcon.item(new ResourceLocation("minecraft", "book")), null, null);
        ObjectiveDefinition obj1 = new ObjectiveDefinition(
                "o1", QuestObjectiveType.INVENTORY_COUNT, 1L, false, "Get Log",
                new ResourceLocation("minecraft", "oak_log"), List.of(), null, null, 0,
                null, List.of(), null, false, false,
                null, null, null, null, null, Map.of(), null, false
        );
        QuestDefinition q1 = new QuestDefinition(
                q1Id, chId, "First", "", "",
                QuestIcon.item(new ResourceLocation("minecraft", "oak_log")),
                List.of(), DependencyMode.ALL, List.of(obj1),
                List.of(RewardDefinition.xpPoints("r1", 25)),
                new QuestLayout(0, 0, 1.0, QuestNodeStyle.STANDARD),
                false, false, false, null
        );
        QuestDefinition q2 = new QuestDefinition(
                q2Id, chId, "Locked", "", "",
                QuestIcon.item(new ResourceLocation("minecraft", "iron_ingot")),
                List.of(q1Id), DependencyMode.ALL, List.of(obj1),
                List.of(RewardDefinition.xpLevels("r2", 1)),
                new QuestLayout(2, 0, 1.0, QuestNodeStyle.STANDARD),
                false, false, false, null
        );

        QuestRegistrySnapshot snapshot = new QuestRegistrySnapshot(1, List.of(ch), List.of(q1, q2), List.of());
        UUID playerUuid = UUID.randomUUID();
        PlayerQuestData data = new PlayerQuestData(playerUuid);

        // Incomplete / locked quests cannot have unclaimed rewards
        assertFalse(QuestProgressionEngine.hasUnclaimedRewards(q1, data.getRecord(q1Id)));
        assertEquals(QuestState.LOCKED, QuestProgressionEngine.getQuestState(snapshot, data, q2));
        assertFalse(QuestProgressionEngine.hasUnclaimedRewards(q2, data.getRecord(q2Id)));

        // Complete q1
        QuestProgressionEngine.setObjectiveProgress(snapshot, data, q1Id, "o1", 1L,
                (q, obj) -> 0L);
        assertEquals(QuestState.COMPLETED, QuestProgressionEngine.getQuestState(snapshot, data, q1));
        assertTrue(QuestProgressionEngine.hasUnclaimedRewards(q1, data.getRecord(q1Id)));

        // Mark reward claimed and verify idempotency
        QuestProgressRecord rec = data.getOrCreateRecord(q1Id);
        rec.markRewardClaimed("r1");
        assertFalse(QuestProgressionEngine.hasUnclaimedRewards(q1, rec));
        assertEquals(QuestState.CLAIMED, QuestProgressionEngine.getQuestState(snapshot, data, q1));

        // Full inventory check rejects overflow
        assertFalse(QuestRewardService.canFitCountInSlots(new int[]{64, 64}, new boolean[]{true, false}, 64, 1));

        // NBT save/reload preserves claimed state across disconnect/restart
        CompoundTag saved = QuestNbtCodec.saveAll(Map.of(playerUuid, data));
        QuestNbtCodec.LoadResult decoded = QuestNbtCodec.loadAll(saved);
        assertFalse(decoded.futureSchemaDetected());
        assertEquals(QuestState.CLAIMED,
                QuestProgressionEngine.getQuestState(snapshot, decoded.players().get(playerUuid), q1));
    }
}
