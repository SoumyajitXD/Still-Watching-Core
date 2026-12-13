/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.persistence;

import com.soumyajitxd.stillwatchingcore.StillWatchingCore;
import com.soumyajitxd.stillwatchingcore.quest.progression.PlayerQuestData;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressRecord;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Pure, versioned NBT serializer and deserializer for quest progression data.
 */
public final class QuestNbtCodec {
    public static final int CURRENT_SCHEMA_VERSION = 1;

    private static final String KEY_SCHEMA_VERSION = "schema_version";
    private static final String KEY_PLAYERS = "players";
    private static final String KEY_TRACKED_QUEST = "tracked_quest";
    private static final String KEY_QUESTS = "quests";
    private static final String KEY_OBJECTIVES = "objectives";
    private static final String KEY_COMPLETED = "completed";
    private static final String KEY_COMPLETED_AT = "completed_at";
    private static final String KEY_CLAIMED_REWARDS = "claimed_rewards";

    private QuestNbtCodec() {}

    public static CompoundTag saveAll(Map<UUID, PlayerQuestData> players) {
        CompoundTag root = new CompoundTag();
        root.putInt(KEY_SCHEMA_VERSION, CURRENT_SCHEMA_VERSION);

        CompoundTag playersTag = new CompoundTag();
        for (var entry : players.entrySet()) {
            playersTag.put(entry.getKey().toString(), savePlayer(entry.getValue()));
        }
        root.put(KEY_PLAYERS, playersTag);
        return root;
    }

    public static CompoundTag savePlayer(PlayerQuestData data) {
        CompoundTag tag = new CompoundTag();
        if (data.getTrackedQuestId() != null) {
            tag.putString(KEY_TRACKED_QUEST, data.getTrackedQuestId().toString());
        }

        CompoundTag questsTag = new CompoundTag();
        for (var preserved : data.getPreservedUnknownRecords().entrySet()) {
            questsTag.put(preserved.getKey(), preserved.getValue().copy());
        }
        for (var entry : data.getRecordsView().entrySet()) {
            questsTag.put(entry.getKey().toString(), saveQuestRecord(entry.getValue()));
        }
        tag.put(KEY_QUESTS, questsTag);
        return tag;
    }

    public static CompoundTag saveQuestRecord(QuestProgressRecord rec) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean(KEY_COMPLETED, rec.isCompleted());
        if (rec.getCompletedAtEpochMs() > 0L) {
            tag.putLong(KEY_COMPLETED_AT, rec.getCompletedAtEpochMs());
        }

        CompoundTag objTag = new CompoundTag();
        for (var entry : rec.getObjectiveProgressView().entrySet()) {
            objTag.putLong(entry.getKey(), Math.max(0L, entry.getValue()));
        }
        tag.put(KEY_OBJECTIVES, objTag);

        ListTag rewardsTag = new ListTag();
        for (String rewardId : rec.getClaimedRewardIdsView()) {
            rewardsTag.add(StringTag.valueOf(rewardId));
        }
        tag.put(KEY_CLAIMED_REWARDS, rewardsTag);
        return tag;
    }

    public static LoadResult loadAll(CompoundTag root) {
        Map<UUID, PlayerQuestData> players = new LinkedHashMap<>();
        if (root == null || root.isEmpty()) {
            return new LoadResult(players, CURRENT_SCHEMA_VERSION, false, false, null);
        }

        int version = root.contains(KEY_SCHEMA_VERSION, Tag.TAG_INT)
                ? root.getInt(KEY_SCHEMA_VERSION)
                : 0;
        if (version > CURRENT_SCHEMA_VERSION) {
            StillWatchingCore.LOGGER.error(
                    "Encountered future quest persistence schema v{} (supported <= v{}). Entering read-only preservation mode.",
                    version, CURRENT_SCHEMA_VERSION
            );
            return new LoadResult(players, version, true, false, root.copy());
        }

        // A partial parse followed by a normal save would silently erase corrupt fields.
        // Keep the original root intact and disable mutations until it is repaired.
        boolean malformed = hasMalformedData(root);
        if (malformed) {
            StillWatchingCore.LOGGER.error("Malformed quest save data detected; entering read-only preservation mode. Back up and repair the quest data before continuing.");
        }

        if (!root.contains(KEY_PLAYERS, Tag.TAG_COMPOUND)) {
            return new LoadResult(players, version, false, malformed, malformed ? root.copy() : null);
        }

        CompoundTag playersTag = root.getCompound(KEY_PLAYERS);
        for (String uuidKey : playersTag.getAllKeys()) {
            UUID uuid;
            try {
                uuid = UUID.fromString(uuidKey);
            } catch (IllegalArgumentException ex) {
                StillWatchingCore.LOGGER.warn("Skipping malformed player UUID key in quest save data: '{}'", uuidKey);
                continue;
            }
            if (!playersTag.contains(uuidKey, Tag.TAG_COMPOUND)) {
                StillWatchingCore.LOGGER.warn("Skipping non-compound player quest entry for {}", uuidKey);
                continue;
            }
            PlayerQuestData playerData = loadPlayer(uuid, playersTag.getCompound(uuidKey));
            players.put(uuid, playerData);
        }
        return new LoadResult(players, version, false, malformed, malformed ? root.copy() : null);
    }

    private static boolean hasMalformedData(CompoundTag root) {
        // Unknown fields cannot be round-tripped by this schema. Treat them as
        // unrecognized data, not as permission to discard them on the next save.
        if (!hasOnlyKeys(root, Set.of(KEY_SCHEMA_VERSION, KEY_PLAYERS))) return true;
        if (root.contains(KEY_SCHEMA_VERSION) && !root.contains(KEY_SCHEMA_VERSION, Tag.TAG_INT)) return true;
        if (root.contains(KEY_SCHEMA_VERSION, Tag.TAG_INT) && root.getInt(KEY_SCHEMA_VERSION) < 0) return true;
        if (root.contains(KEY_PLAYERS) && !root.contains(KEY_PLAYERS, Tag.TAG_COMPOUND)) return true;
        if (!root.contains(KEY_PLAYERS, Tag.TAG_COMPOUND)) return false;
        CompoundTag players = root.getCompound(KEY_PLAYERS);
        for (String id : players.getAllKeys()) {
            try { UUID.fromString(id); } catch (IllegalArgumentException ex) { return true; }
            if (!players.contains(id, Tag.TAG_COMPOUND)) return true;
            CompoundTag player = players.getCompound(id);
            if (!hasOnlyKeys(player, Set.of(KEY_TRACKED_QUEST, KEY_QUESTS))) return true;
            if (player.contains(KEY_TRACKED_QUEST) && (!player.contains(KEY_TRACKED_QUEST, Tag.TAG_STRING)
                    || ResourceLocation.tryParse(player.getString(KEY_TRACKED_QUEST)) == null)) return true;
            if (player.contains(KEY_QUESTS) && !player.contains(KEY_QUESTS, Tag.TAG_COMPOUND)) return true;
            CompoundTag quests = player.getCompound(KEY_QUESTS);
            for (String quest : quests.getAllKeys()) {
                if (!quests.contains(quest, Tag.TAG_COMPOUND)) return true;
                // Unparseable IDs are retained verbatim by loadPlayer.
                if (ResourceLocation.tryParse(quest) == null) continue;
                CompoundTag rec = quests.getCompound(quest);
                if (!hasOnlyKeys(rec, Set.of(KEY_COMPLETED, KEY_COMPLETED_AT, KEY_OBJECTIVES, KEY_CLAIMED_REWARDS))) return true;
                if (rec.contains(KEY_COMPLETED) && !rec.contains(KEY_COMPLETED, Tag.TAG_BYTE)) return true;
                if (rec.contains(KEY_COMPLETED_AT) && !rec.contains(KEY_COMPLETED_AT, Tag.TAG_LONG)) return true;
                if (rec.contains(KEY_OBJECTIVES) && !rec.contains(KEY_OBJECTIVES, Tag.TAG_COMPOUND)) return true;
                CompoundTag objectives = rec.getCompound(KEY_OBJECTIVES);
                for (String objective : objectives.getAllKeys()) {
                    if (!objectives.contains(objective, Tag.TAG_ANY_NUMERIC) || objectives.getLong(objective) < 0L) return true;
                }
                if (rec.contains(KEY_CLAIMED_REWARDS)) {
                    if (!rec.contains(KEY_CLAIMED_REWARDS, Tag.TAG_LIST)) return true;
                    ListTag rewards = (ListTag) rec.get(KEY_CLAIMED_REWARDS);
                    if (!rewards.isEmpty() && rewards.getElementType() != Tag.TAG_STRING) return true;
                    for (int i = 0; i < rewards.size(); i++) if (rewards.getString(i).isBlank()) return true;
                }
            }
        }
        return false;
    }

    private static boolean hasOnlyKeys(CompoundTag tag, Set<String> knownKeys) {
        return knownKeys.containsAll(tag.getAllKeys());
    }

    public static PlayerQuestData loadPlayer(UUID uuid, CompoundTag tag) {
        PlayerQuestData data = new PlayerQuestData(uuid);
        if (tag.contains(KEY_TRACKED_QUEST, Tag.TAG_STRING)) {
            ResourceLocation tracked = ResourceLocation.tryParse(tag.getString(KEY_TRACKED_QUEST));
            if (tracked != null) {
                data.setTrackedQuestId(tracked);
            }
        }
        if (!tag.contains(KEY_QUESTS, Tag.TAG_COMPOUND)) {
            return data;
        }
        CompoundTag questsTag = tag.getCompound(KEY_QUESTS);
        for (String questKey : questsTag.getAllKeys()) {
            ResourceLocation questId = ResourceLocation.tryParse(questKey);
            if (!questsTag.contains(questKey, Tag.TAG_COMPOUND)) {
                StillWatchingCore.LOGGER.warn("Skipping malformed quest record '{}' for player {}", questKey, uuid);
                continue;
            }
            CompoundTag recTag = questsTag.getCompound(questKey);
            if (questId == null) {
                data.getPreservedUnknownRecords().put(questKey, recTag.copy());
                continue;
            }
            QuestProgressRecord rec = data.getOrCreateRecord(questId);
            boolean completed = recTag.getBoolean(KEY_COMPLETED);
            long completedAt = recTag.contains(KEY_COMPLETED_AT, Tag.TAG_LONG) ? recTag.getLong(KEY_COMPLETED_AT) : 0L;
            rec.setCompletedRaw(completed, completedAt);

            if (recTag.contains(KEY_OBJECTIVES, Tag.TAG_COMPOUND)) {
                CompoundTag objTag = recTag.getCompound(KEY_OBJECTIVES);
                for (String objId : objTag.getAllKeys()) {
                    if (objTag.contains(objId, Tag.TAG_ANY_NUMERIC)) {
                        rec.setObjectiveProgress(objId, Math.max(0L, objTag.getLong(objId)));
                    }
                }
            }
            if (recTag.contains(KEY_CLAIMED_REWARDS, Tag.TAG_LIST)) {
                ListTag rewardsList = recTag.getList(KEY_CLAIMED_REWARDS, Tag.TAG_STRING);
                for (int i = 0; i < rewardsList.size(); i++) {
                    String rewardId = rewardsList.getString(i);
                    if (!rewardId.isBlank()) {
                        rec.markRewardClaimed(rewardId);
                    }
                }
            }
        }
        return data;
    }

    public record LoadResult(
            Map<UUID, PlayerQuestData> players,
            int loadedSchemaVersion,
            boolean futureSchemaDetected,
            boolean malformedDataDetected,
            CompoundTag preservedFutureRoot
    ) {}
}
