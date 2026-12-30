package com.soumyajitxd.stillwatchingcore.quest.persistence;

import com.soumyajitxd.stillwatchingcore.quest.progression.PlayerQuestData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestNbtCodecTest {
    @Test
    void nbtRoundTripPreservesMultiplePlayersAndUnknownRecords() {
        UUID u1 = UUID.randomUUID();
        UUID u2 = UUID.randomUUID();
        ResourceLocation q1 = new ResourceLocation("stillwatchingcore", "timber_protocol");
        ResourceLocation q2 = new ResourceLocation("stillwatchingcore", "hostile_contact");

        PlayerQuestData d1 = new PlayerQuestData(u1);
        d1.setTrackedQuestId(q1);
        d1.getOrCreateRecord(q1).setObjectiveProgress("collect_logs", 12L);
        d1.getOrCreateRecord(q2).markCompleted(123456L);
        d1.getOrCreateRecord(q2).markRewardClaimed("reward_1");

        PlayerQuestData d2 = new PlayerQuestData(u2);
        d2.getOrCreateRecord(q1).setObjectiveProgress("collect_logs", 3L);

        Map<UUID, PlayerQuestData> map = new LinkedHashMap<>();
        map.put(u1, d1);
        map.put(u2, d2);

        CompoundTag saved = QuestNbtCodec.saveAll(map);
        QuestNbtCodec.LoadResult loaded = QuestNbtCodec.loadAll(saved);

        assertFalse(loaded.futureSchemaDetected());
        assertEquals(2, loaded.players().size());
        assertEquals(q1, loaded.players().get(u1).getTrackedQuestId());
        assertEquals(12L, loaded.players().get(u1).getRecord(q1).getObjectiveProgress("collect_logs"));
        assertTrue(loaded.players().get(u1).getRecord(q2).isCompleted());
        assertTrue(loaded.players().get(u1).getRecord(q2).isRewardClaimed("reward_1"));
        assertEquals(3L, loaded.players().get(u2).getRecord(q1).getObjectiveProgress("collect_logs"));
    }

    @Test
    void isolatesMalformedPlayerEntriesAndProtectsFutureSchemas() {
        UUID validUuid = UUID.randomUUID();
        PlayerQuestData d1 = new PlayerQuestData(validUuid);
        d1.getOrCreateRecord(new ResourceLocation("stillwatchingcore", "timber_protocol")).setObjectiveProgress("collect_logs", 7L);

        CompoundTag root = QuestNbtCodec.saveAll(Map.of(validUuid, d1));
        CompoundTag players = root.getCompound("players");
        players.put("not-a-uuid", new CompoundTag());
        players.put(UUID.randomUUID().toString(), StringTag.valueOf("corrupt"));

        QuestNbtCodec.LoadResult loaded = QuestNbtCodec.loadAll(root);
        assertEquals(1, loaded.players().size());
        assertTrue(loaded.malformedDataDetected());
        assertEquals(root, loaded.preservedFutureRoot());
        QuestSavedData savedData = QuestSavedData.load(root);
        assertTrue(savedData.isReadOnlyFutureSchema());
        assertEquals(root, savedData.save(new CompoundTag()));
        assertEquals(7L, loaded.players().get(validUuid).getRecord(new ResourceLocation("stillwatchingcore", "timber_protocol")).getObjectiveProgress("collect_logs"));

        // Future schema check
        CompoundTag future = new CompoundTag();
        future.putInt("schema_version", QuestNbtCodec.CURRENT_SCHEMA_VERSION + 5);
        QuestNbtCodec.LoadResult futureRes = QuestNbtCodec.loadAll(future);
        assertTrue(futureRes.futureSchemaDetected());
    }

    @Test
    void malformedNestedObjectivePreservesTheOriginalRoot() {
        UUID player = UUID.randomUUID();
        CompoundTag root = QuestNbtCodec.saveAll(Map.of(player, new PlayerQuestData(player)));
        CompoundTag quests = root.getCompound("players").getCompound(player.toString()).getCompound("quests");
        CompoundTag record = new CompoundTag();
        CompoundTag objectives = new CompoundTag();
        objectives.putString("progress", "not a number");
        record.put("objectives", objectives);
        quests.put("stillwatchingcore:test", record);
        QuestSavedData loaded = QuestSavedData.load(root);
        assertTrue(loaded.isReadOnlyFutureSchema());
        assertEquals(root, loaded.save(new CompoundTag()));
    }

    @Test
    void unrecognizedFieldsArePreservedWithoutAllowingWrites() {
        UUID player = UUID.randomUUID();
        ResourceLocation quest = new ResourceLocation("stillwatchingcore", "unknown_quest");
        PlayerQuestData data = new PlayerQuestData(player);
        data.getOrCreateRecord(quest).setObjectiveProgress("step", 3);
        CompoundTag root = QuestNbtCodec.saveAll(Map.of(player, data));
        root.getCompound("players").getCompound(player.toString()).getCompound("quests")
                .getCompound(quest.toString()).putString("future_extension", "keep me");
        QuestSavedData loaded = QuestSavedData.load(root);
        assertTrue(loaded.isReadOnlyFutureSchema());
        assertEquals(root, loaded.save(new CompoundTag()));
    }

    @Test
    void unrecognizedRootAndPlayerFieldsStillEnterReadOnlyMode() {
        UUID player = UUID.randomUUID();
        CompoundTag root = QuestNbtCodec.saveAll(Map.of(player, new PlayerQuestData(player)));
        CompoundTag withUnknownRoot = root.copy();
        withUnknownRoot.putString("future_extension", "root");
        CompoundTag withUnknownPlayer = root.copy();
        withUnknownPlayer.getCompound("players").getCompound(player.toString())
                .putString("future_extension", "player");
        for (CompoundTag modified : java.util.List.of(withUnknownRoot, withUnknownPlayer)) {
            QuestSavedData loaded = QuestSavedData.load(modified);
            assertTrue(loaded.isReadOnlyFutureSchema());
            assertEquals(modified, loaded.save(new CompoundTag()));
        }
    }

    @Test
    void unversionedPlayerDataSurvivesAddingANewQuest() {
        UUID player = UUID.randomUUID();
        ResourceLocation oldQuest = new ResourceLocation("stillwatchingcore", "old_quest");
        ResourceLocation newQuest = new ResourceLocation("stillwatchingcore", "new_quest");
        PlayerQuestData initial = new PlayerQuestData(player);
        initial.setTrackedQuestId(oldQuest);
        initial.getOrCreateRecord(oldQuest).setObjectiveProgress("step", 4);
        initial.getOrCreateRecord(oldQuest).markCompleted(1234L);
        initial.getOrCreateRecord(oldQuest).markRewardClaimed("first_reward");
        CompoundTag legacy = QuestNbtCodec.saveAll(Map.of(player, initial));
        legacy.remove("schema_version");
        QuestNbtCodec.LoadResult loaded = QuestNbtCodec.loadAll(legacy);
        assertFalse(loaded.malformedDataDetected());
        PlayerQuestData migrated = loaded.players().get(player);
        migrated.getOrCreateRecord(newQuest).setObjectiveProgress("step", 1);
        PlayerQuestData reloaded = QuestNbtCodec.loadAll(QuestNbtCodec.saveAll(Map.of(player, migrated)))
                .players().get(player);
        assertEquals(oldQuest, reloaded.getTrackedQuestId());
        assertEquals(4, reloaded.getRecord(oldQuest).getObjectiveProgress("step"));
        assertTrue(reloaded.getRecord(oldQuest).isCompleted());
        assertTrue(reloaded.getRecord(oldQuest).isRewardClaimed("first_reward"));
        assertFalse(reloaded.getRecord(oldQuest).isRewardClaimed("pending_reward"));
        assertEquals(1, reloaded.getRecord(newQuest).getObjectiveProgress("step"));
    }
}
