/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */
package com.soumyajitxd.stillwatchingcore.quest.persistence;

import com.soumyajitxd.stillwatchingcore.quest.definition.ChapterDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestDefinitionParser;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot;
import com.soumyajitxd.stillwatchingcore.quest.progression.PlayerQuestData;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressionEngine;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CampaignChapterMigrationTest {
    private static final Path QUESTS = Path.of("src/main/resources/data/stillwatchingcore/quests");
    private static final ResourceLocation TIMBER = id("timber_protocol");
    private static final ResourceLocation DEBRIEF = id("first_night_debrief");
    private static final ResourceLocation IRON_STOCKPILE = id("iron_stockpile");
    private static final ResourceLocation VIGIL = id("midnight_vigil");
    private static final ResourceLocation MORNING = id("morning_debrief");

    @Test
    void originalCampaignRetainsWholeRewardClosureAndCrossChapterUnlocks() throws IOException {
        QuestRegistrySnapshot snapshot = loadArchive();
        UUID player = UUID.randomUUID();
        PlayerQuestData original = new PlayerQuestData(player);
        original.getOrCreateRecord(TIMBER).setObjectiveProgress("collect_logs", 9L);
        original.getOrCreateRecord(DEBRIEF).markCompleted(123_000L);
        original.getRecord(DEBRIEF).markRewardClaimed("reward_1");
        original.setTrackedQuestId(DEBRIEF);

        QuestSavedData saved = QuestSavedData.load(QuestNbtCodec.saveAll(Map.of(player, original)));
        QuestMigrationService.migrateAll(saved, snapshot);
        PlayerQuestData migrated = roundTrip(saved, player);
        QuestDefinition relocated = snapshot.getQuest(DEBRIEF);
        assertEquals(id("beyond_the_darkness"), relocated.chapterId());
        assertEquals(DEBRIEF, migrated.getTrackedQuestId());
        assertEquals(9L, migrated.getRecord(TIMBER).getObjectiveProgress("collect_logs"));
        assertTrue(migrated.getRecord(DEBRIEF).isCompleted());
        assertTrue(migrated.getRecord(DEBRIEF).isRewardClaimed("reward_1"));
        assertFalse(QuestProgressionEngine.hasUnclaimedRewards(relocated, migrated.getRecord(DEBRIEF)));
        assertEquals(QuestState.AVAILABLE, QuestProgressionEngine.getQuestState(snapshot, migrated,
                snapshot.getQuest(IRON_STOCKPILE)));
    }

    @Test
    void devThreeRetainsPartialClaimsAndCompatibleObjectivesOnMovedNodes() throws IOException {
        QuestRegistrySnapshot snapshot = loadArchive();
        UUID player = UUID.randomUUID();
        PlayerQuestData original = new PlayerQuestData(player);
        original.getOrCreateRecord(DEBRIEF).markCompleted(456_000L);
        original.getRecord(DEBRIEF).markRewardClaimed("r1");
        original.getOrCreateRecord(MORNING).markCompleted(456_001L);
        String vigilObjective = snapshot.getQuest(VIGIL).objectives().get(0).id();
        original.getOrCreateRecord(VIGIL).setObjectiveProgress(vigilObjective, 1L);
        original.setTrackedQuestId(VIGIL);
        // The existing fingerprint excludes chapter, title and coordinates.
        var fingerprints = QuestMigrationService.computeSnapshotFingerprints(snapshot);
        CompoundTag persisted = QuestNbtCodec.saveAll(Map.of(player, original), "v1.0.2-dev.3", fingerprints);

        QuestSavedData saved = QuestSavedData.load(persisted);
        QuestMigrationService.migrateAll(saved, snapshot);
        PlayerQuestData migrated = roundTrip(saved, player);
        assertEquals(VIGIL, migrated.getTrackedQuestId());
        assertEquals(1L, migrated.getRecord(VIGIL).getObjectiveProgress(vigilObjective));
        assertEquals(Set.of("r1"), migrated.getRecord(DEBRIEF).getClaimedRewardIdsView());
        assertTrue(QuestProgressionEngine.hasUnclaimedRewards(snapshot.getQuest(DEBRIEF), migrated.getRecord(DEBRIEF)));
        assertTrue(QuestProgressionEngine.hasUnclaimedRewards(snapshot.getQuest(MORNING), migrated.getRecord(MORNING)));
        assertEquals(QuestState.AVAILABLE, QuestProgressionEngine.getQuestState(snapshot, migrated,
                snapshot.getQuest(IRON_STOCKPILE)));
        assertFalse(QuestMigrationService.migrateAll(saved, snapshot).changed());
    }

    private static PlayerQuestData roundTrip(QuestSavedData saved, UUID player) {
        assertEquals(QuestMigrationService.CAMPAIGN_REVISION, saved.getCampaignRevision());
        PlayerQuestData result = QuestSavedData.load(saved.save(new CompoundTag())).getPlayersView().get(player);
        assertNotNull(result);
        return result;
    }

    private static QuestRegistrySnapshot loadArchive() throws IOException {
        List<ChapterDefinition> chapters = new ArrayList<>();
        try (var paths = Files.list(QUESTS.resolve("chapters"))) {
            for (Path path : paths.filter(file -> file.toString().endsWith(".json")).toList()) {
                chapters.add(QuestDefinitionParser.parseChapter(Files.readString(path), path.toString()));
            }
        }
        List<QuestDefinition> quests = new ArrayList<>();
        try (var paths = Files.walk(QUESTS.resolve("definitions"))) {
            for (Path path : paths.filter(file -> file.toString().endsWith(".json")).toList()) {
                quests.add(QuestDefinitionParser.parseQuest(Files.readString(path), path.toString()));
            }
        }
        return new QuestRegistrySnapshot(4, chapters, quests, List.of());
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation("stillwatchingcore", path);
    }
}
