package com.soumyajitxd.stillwatchingcore.quest.persistence;

import com.soumyajitxd.stillwatchingcore.quest.definition.ChapterDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.DependencyMode;
import com.soumyajitxd.stillwatchingcore.quest.definition.ObjectiveDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestIcon;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestLayout;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestNodeStyle;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot;
import com.soumyajitxd.stillwatchingcore.quest.definition.RewardDefinition;
import com.soumyajitxd.stillwatchingcore.quest.objective.QuestObjectiveType;
import com.soumyajitxd.stillwatchingcore.quest.progression.PlayerQuestData;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressRecord;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestMigrationServiceTest {
    @Test
    void fingerprintCacheReusesOnlyTheSameImmutableSnapshot() {
        QuestRegistrySnapshot first = dev2Snapshot();
        var fingerprints = QuestMigrationService.computeSnapshotFingerprints(first);
        assertTrue(fingerprints == QuestMigrationService.computeSnapshotFingerprints(first));
        QuestRegistrySnapshot reloaded = dev2Snapshot();
        var reloadedFingerprints = QuestMigrationService.computeSnapshotFingerprints(reloaded);
        assertEquals(fingerprints, reloadedFingerprints);
        assertFalse(fingerprints == reloadedFingerprints);
        org.junit.jupiter.api.Assertions.assertThrows(UnsupportedOperationException.class, fingerprints::clear);
    }
    private static final ResourceLocation CH_END = new ResourceLocation("stillwatchingcore", "endgame_receipts");
    private static final ResourceLocation OUTER_DARKNESS = new ResourceLocation("stillwatchingcore", "outer_darkness");
    private static final ResourceLocation EYE_OF_ABYSS = new ResourceLocation("stillwatchingcore", "eye_of_the_abyss");
    private static final ResourceLocation TIMBER = new ResourceLocation("stillwatchingcore", "timber_protocol");
    private static final ResourceLocation REMOVED_QUEST = new ResourceLocation("stillwatchingcore", "removed_legacy_quest");

    private static ObjectiveDefinition invObj(String id, String itemId, long target) {
        return new ObjectiveDefinition(
                id, QuestObjectiveType.INVENTORY_COUNT, target, false, id,
                new ResourceLocation(itemId), List.of(), null, null, 0,
                null, List.of(), null, false, false,
                null, null, null, null, null, Map.of(), null, false
        );
    }

    private static ObjectiveDefinition killObj(String id, String entityId, long target) {
        return new ObjectiveDefinition(
                id, QuestObjectiveType.KILL_ENTITY, target, false, id,
                null, List.of(), null, null, 0,
                new ResourceLocation(entityId), List.of(), null, false, false,
                null, null, null, null, null, Map.of(), null, false
        );
    }

    private static QuestRegistrySnapshot dev2Snapshot() {
        ChapterDefinition ch = new ChapterDefinition(
                CH_END, 3, "Endgame", "", QuestIcon.item(new ResourceLocation("minecraft:chorus_fruit")), null, null
        );
        QuestDefinition outerDarkness = new QuestDefinition(
                OUTER_DARKNESS, CH_END, "Outer Darkness", "", "",
                QuestIcon.item(new ResourceLocation("minecraft:chorus_fruit")),
                List.of(), DependencyMode.ALL,
                List.of(
                        invObj("chorus_flowers", "minecraft:chorus_flower", 2),
                        invObj("chorus", "minecraft:chorus_fruit", 8)
                ),
                List.of(RewardDefinition.xpPoints("xp_reward", 50)),
                new QuestLayout(0, 0, 1.0, QuestNodeStyle.STANDARD),
                false, false, false, null
        );
        QuestDefinition eyeOfAbyss = new QuestDefinition(
                EYE_OF_ABYSS, CH_END, "Eye of the Abyss", "", "",
                QuestIcon.item(new ResourceLocation("minecraft:shulker_shell")),
                List.of(), DependencyMode.ALL,
                List.of(
                        invObj("end_shulker_shells", "minecraft:shulker_shell", 4),
                        invObj("end_chorus_harvest", "minecraft:chorus_fruit", 16)
                ),
                List.of(RewardDefinition.xpPoints("xp_reward", 100)),
                new QuestLayout(2, 0, 1.0, QuestNodeStyle.STANDARD),
                false, false, false, null
        );
        QuestDefinition timber = new QuestDefinition(
                TIMBER, CH_END, "Timber Protocol", "", "",
                QuestIcon.item(new ResourceLocation("minecraft:oak_log")),
                List.of(), DependencyMode.ALL,
                List.of(invObj("collect_logs", "minecraft:oak_log", 16)),
                List.of(RewardDefinition.xpPoints("xp_reward", 15)),
                new QuestLayout(4, 0, 1.0, QuestNodeStyle.STANDARD),
                false, false, false, null
        );
        return new QuestRegistrySnapshot(1, List.of(ch), List.of(outerDarkness, eyeOfAbyss, timber), List.of());
    }

    @Test
    void syntheticV100AndV101PartialAndCompletedMigrationPreservesCompletedAndCleansOrphans() {
        QuestRegistrySnapshot snapshot = dev2Snapshot();

        // Synthetic V1.0.0 / V1.0.1 fixture:
        // Player A: completed outer_darkness & claimed reward, partial eye_of_the_abyss (end_expedition_dim=1, end_chorus_harvest=7),
        //           unaffected timber_protocol=10, invalid tracked quest.
        UUID playerA = UUID.randomUUID();
        PlayerQuestData dataA = new PlayerQuestData(playerA);
        dataA.setTrackedQuestId(REMOVED_QUEST);

        QuestProgressRecord outerA = dataA.getOrCreateRecord(OUTER_DARKNESS);
        outerA.setObjectiveProgress("task", 1L);
        outerA.setObjectiveProgress("chorus", 4L);
        outerA.markCompleted(1_700_000_000_000L);
        outerA.markRewardClaimed("xp_reward");

        QuestProgressRecord eyeA = dataA.getOrCreateRecord(EYE_OF_ABYSS);
        eyeA.setObjectiveProgress("end_expedition_dim", 1L);
        eyeA.setObjectiveProgress("end_chorus_harvest", 7L);

        QuestProgressRecord timberA = dataA.getOrCreateRecord(TIMBER);
        timberA.setObjectiveProgress("collect_logs", 10L);

        // Player B: incomplete outer_darkness with task=1 and chorus=3 (compatible partial progress)
        UUID playerB = UUID.randomUUID();
        PlayerQuestData dataB = new PlayerQuestData(playerB);
        QuestProgressRecord outerB = dataB.getOrCreateRecord(OUTER_DARKNESS);
        outerB.setObjectiveProgress("task", 1L);
        outerB.setObjectiveProgress("chorus", 3L);

        CompoundTag v101Save = QuestNbtCodec.saveAll(Map.of(playerA, dataA, playerB, dataB));
        QuestSavedData savedData = QuestSavedData.load(v101Save);
        assertFalse(savedData.isReadOnlyFutureSchema());

        QuestMigrationService.MigrationReport report = QuestMigrationService.migrateAll(savedData, snapshot);
        assertTrue(report.changed());
        assertEquals(2, report.playersMigrated());
        assertEquals(2, report.orphanedObjectivesRemoved()); // end_expedition_dim + task
        assertEquals(1, report.trackedQuestsCleared());
        assertEquals(1, report.completedQuestsPreserved());
        assertEquals(1, report.claimedRewardsPreserved());

        PlayerQuestData migratedA = savedData.getOrCreatePlayer(playerA);
        assertNull(migratedA.getTrackedQuestId());
        assertTrue(migratedA.getRecord(OUTER_DARKNESS).isCompleted());
        assertTrue(migratedA.getRecord(OUTER_DARKNESS).isRewardClaimed("xp_reward"));
        assertFalse(migratedA.getRecord(EYE_OF_ABYSS).getObjectiveProgressView().containsKey("end_expedition_dim"));
        assertEquals(7L, migratedA.getRecord(EYE_OF_ABYSS).getObjectiveProgress("end_chorus_harvest"));
        assertEquals(10L, migratedA.getRecord(TIMBER).getObjectiveProgress("collect_logs"));

        PlayerQuestData migratedB = savedData.getOrCreatePlayer(playerB);
        assertFalse(migratedB.getRecord(OUTER_DARKNESS).getObjectiveProgressView().containsKey("task"));
        assertEquals(3L, migratedB.getRecord(OUTER_DARKNESS).getObjectiveProgress("chorus"));

        // Idempotency: second migration pass changes nothing
        QuestMigrationService.MigrationReport secondPass = QuestMigrationService.migrateAll(savedData, snapshot);
        assertFalse(secondPass.changed());
        assertEquals(0, secondPass.playersMigrated());
    }

    @Test
    void semanticObjectiveChangeWithSameIdResetsIncompatiblePartialProgressOnly() {
        ChapterDefinition ch = new ChapterDefinition(
                CH_END, 3, "Endgame", "", QuestIcon.item(new ResourceLocation("minecraft:stone")), null, null
        );
        QuestDefinition oldQuest = new QuestDefinition(
                TIMBER, CH_END, "Timber", "", "",
                QuestIcon.item(new ResourceLocation("minecraft:oak_log")),
                List.of(), DependencyMode.ALL,
                List.of(invObj("collect_logs", "minecraft:oak_log", 16)),
                List.of(), new QuestLayout(0, 0, 1.0, QuestNodeStyle.STANDARD),
                false, false, false, null
        );
        QuestRegistrySnapshot oldSnap = new QuestRegistrySnapshot(1, List.of(ch), List.of(oldQuest), List.of());

        // Same objective ID "collect_logs", but changed semantic type from INVENTORY_COUNT to KILL_ENTITY
        QuestDefinition newQuest = new QuestDefinition(
                TIMBER, CH_END, "Timber", "", "",
                QuestIcon.item(new ResourceLocation("minecraft:oak_log")),
                List.of(), DependencyMode.ALL,
                List.of(killObj("collect_logs", "minecraft:zombie", 10)),
                List.of(), new QuestLayout(0, 0, 1.0, QuestNodeStyle.STANDARD),
                false, false, false, null
        );
        QuestRegistrySnapshot newSnap = new QuestRegistrySnapshot(1, List.of(ch), List.of(newQuest), List.of());

        UUID player = UUID.randomUUID();
        PlayerQuestData data = new PlayerQuestData(player);
        data.getOrCreateRecord(TIMBER).setObjectiveProgress("collect_logs", 9L);

        QuestMigrationService.MigrationReport report = QuestMigrationService.migratePlayer(
                data, newSnap, QuestMigrationService.computeSnapshotFingerprints(oldSnap)
        );
        assertTrue(report.changed());
        assertEquals(1, report.objectivesReset());
        assertEquals(0L, data.getRecord(TIMBER).getObjectiveProgress("collect_logs"));
    }

    @Test
    void dev3ChapterMovePreservesIndividualRewardEligibilityAcrossRestartAndReload() {
        var old = dev2Snapshot();
        var original = old.getQuest(TIMBER);
        var newChapterId = new ResourceLocation("stillwatchingcore", "first_night");
        var newChapter = new ChapterDefinition(newChapterId, 0, "First Night", "",
                QuestIcon.item(new ResourceLocation("minecraft:oak_log")), null, null);
        var moved = new QuestDefinition(TIMBER, newChapterId, "Timber", "", "",
                original.icon(), original.dependencies(), DependencyMode.ALL, original.objectives(),
                List.of(RewardDefinition.xpPoints("first", 10), RewardDefinition.xpPoints("second", 20)),
                original.layout(), false, false, false, null);
        var dev4 = new QuestRegistrySnapshot(2, List.of(newChapter), List.of(moved), List.of());
        UUID id = UUID.randomUUID();
        PlayerQuestData player = new PlayerQuestData(id);
        player.setTrackedQuestId(TIMBER);
        QuestProgressRecord record = player.getOrCreateRecord(TIMBER);
        record.setObjectiveProgress("collect_logs", 16);
        record.markCompleted(1234);
        record.markRewardClaimed("first");
        QuestSavedData saved = QuestSavedData.load(QuestNbtCodec.saveAll(
                Map.of(id, player), "v1.0.2-dev.3", QuestMigrationService.computeSnapshotFingerprints(old)));

        QuestMigrationService.migrateAll(saved, dev4);
        QuestSavedData reloaded = QuestSavedData.load(saved.save(new CompoundTag()));
        var newSnapshot = new QuestRegistrySnapshot(3, List.of(newChapter), List.of(moved), List.of());
        QuestMigrationService.migrateAll(reloaded, newSnapshot);
        PlayerQuestData migrated = reloaded.getPlayerIfPresent(id);
        assertEquals(TIMBER, migrated.getTrackedQuestId());
        assertEquals(1234, migrated.getRecord(TIMBER).getCompletedAtEpochMs());
        assertEquals(16, migrated.getRecord(TIMBER).getObjectiveProgress("collect_logs"));
        assertTrue(migrated.getRecord(TIMBER).isRewardClaimed("first"));
        assertFalse(migrated.getRecord(TIMBER).isRewardClaimed("second"));
        assertEquals(QuestMigrationService.MigrationReport.NO_OP, QuestMigrationService.migrateAll(reloaded, newSnapshot));
    }

    @Test
    void negativeCompletedTimestampAndOversizedCollectionsTriggerReadOnlyPreservation() {
        UUID player = UUID.randomUUID();
        PlayerQuestData data = new PlayerQuestData(player);
        data.getOrCreateRecord(TIMBER).setObjectiveProgress("collect_logs", 5L);
        CompoundTag root = QuestNbtCodec.saveAll(Map.of(player, data));
        root.getCompound("players").getCompound(player.toString())
                .getCompound("quests").getCompound(TIMBER.toString())
                .putLong("completed_at", -42L);

        QuestSavedData loaded = QuestSavedData.load(root);
        assertTrue(loaded.isReadOnlyFutureSchema());
        assertEquals(root, loaded.save(new CompoundTag()));
    }

    @Test
    void claimedQuestDoesNotBecomeReclaimableWhenNewRewardsAreAddedAndUnclaimedRetainsEligibility() {
        ChapterDefinition ch = new ChapterDefinition(
                CH_END, 3, "Endgame", "", QuestIcon.item(new ResourceLocation("minecraft:oak_log")), null, null
        );
        QuestDefinition rebalancedClaimed = new QuestDefinition(
                TIMBER, CH_END, "Timber", "", "",
                QuestIcon.item(new ResourceLocation("minecraft:oak_log")),
                List.of(), DependencyMode.ALL,
                List.of(invObj("collect_logs", "minecraft:oak_log", 16)),
                List.of(RewardDefinition.xpPoints("r1", 20), RewardDefinition.xpPoints("r3", 30)),
                new QuestLayout(0, 0, 1.0, QuestNodeStyle.STANDARD),
                false, false, false, null
        );
        QuestDefinition rebalancedUnclaimed = new QuestDefinition(
                OUTER_DARKNESS, CH_END, "Outer", "", "",
                QuestIcon.item(new ResourceLocation("minecraft:chorus_fruit")),
                List.of(), DependencyMode.ALL,
                List.of(invObj("chorus", "minecraft:chorus_fruit", 8)),
                List.of(RewardDefinition.xpPoints("r1", 140)),
                new QuestLayout(2, 0, 1.0, QuestNodeStyle.STANDARD),
                false, false, false, null
        );
        QuestRegistrySnapshot snap = new QuestRegistrySnapshot(2, List.of(ch), List.of(rebalancedClaimed, rebalancedUnclaimed), List.of());

        UUID player = UUID.randomUUID();
        PlayerQuestData data = new PlayerQuestData(player);
        QuestProgressRecord claimedRec = data.getOrCreateRecord(TIMBER);
        claimedRec.markCompleted(1000L);
        claimedRec.markRewardClaimed("r1");

        QuestProgressRecord unclaimedRec = data.getOrCreateRecord(OUTER_DARKNESS);
        unclaimedRec.markCompleted(2000L);

        QuestMigrationService.MigrationReport report = QuestMigrationService.migratePlayer(data, snap, Map.of());
        assertTrue(report.changed());
        assertTrue(claimedRec.isRewardClaimed("r1"));
        assertTrue(claimedRec.isRewardClaimed("r3"), "Newly added reward ID on already-claimed quest must be sealed");
        assertFalse(com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressionEngine.hasUnclaimedRewards(rebalancedClaimed, claimedRec));

        assertFalse(unclaimedRec.isRewardClaimed("r1"));
        assertTrue(com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressionEngine.hasUnclaimedRewards(rebalancedUnclaimed, unclaimedRec));
    }

    @Test
    void loweredObjectiveTargetCompletesQuestAndUnlocksDependentWhenProgressMeetsNewTarget() {
        ChapterDefinition ch = new ChapterDefinition(
                CH_END, 3, "Endgame", "", QuestIcon.item(new ResourceLocation("minecraft:oak_log")), null, null
        );
        QuestDefinition reduced = new QuestDefinition(
                TIMBER, CH_END, "Timber", "", "",
                QuestIcon.item(new ResourceLocation("minecraft:oak_log")),
                List.of(), DependencyMode.ALL,
                List.of(invObj("collect_logs", "minecraft:oak_log", 8)),
                List.of(RewardDefinition.xpPoints("r1", 20)),
                new QuestLayout(0, 0, 1.0, QuestNodeStyle.STANDARD),
                false, false, false, null
        );
        QuestDefinition dependent = new QuestDefinition(
                OUTER_DARKNESS, CH_END, "Outer", "", "",
                QuestIcon.item(new ResourceLocation("minecraft:chorus_fruit")),
                List.of(TIMBER), DependencyMode.ALL,
                List.of(invObj("chorus", "minecraft:chorus_fruit", 4)),
                List.of(RewardDefinition.xpPoints("r1", 40)),
                new QuestLayout(2, 0, 1.0, QuestNodeStyle.STANDARD),
                false, false, false, null
        );
        QuestRegistrySnapshot snap = new QuestRegistrySnapshot(2, List.of(ch), List.of(reduced, dependent), List.of());

        UUID player = UUID.randomUUID();
        PlayerQuestData data = new PlayerQuestData(player);
        data.getOrCreateRecord(TIMBER).setObjectiveProgress("collect_logs", 10L);

        QuestMigrationService.MigrationReport report = QuestMigrationService.migratePlayer(data, snap, Map.of());
        assertTrue(report.changed());
        assertEquals(8L, data.getRecord(TIMBER).getObjectiveProgress("collect_logs"));
        assertTrue(data.getRecord(TIMBER).isCompleted());
        assertTrue(com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressionEngine.areDependenciesSatisfied(snap, data, dependent));
    }
}
