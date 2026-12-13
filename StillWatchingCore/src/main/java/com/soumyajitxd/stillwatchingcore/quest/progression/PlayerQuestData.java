/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.progression;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Authoritative per-player progression state keyed by player UUID.
 */
public final class PlayerQuestData {
    private final UUID playerId;
    private final Map<ResourceLocation, QuestProgressRecord> records = new LinkedHashMap<>();
    private final Map<String, CompoundTag> preservedUnknownRecords = new LinkedHashMap<>();
    @Nullable
    private ResourceLocation trackedQuestId;

    public PlayerQuestData(UUID playerId) {
        this.playerId = Objects.requireNonNull(playerId, "playerId");
    }

    public UUID getPlayerId() {
        return playerId;
    }

    public Map<ResourceLocation, QuestProgressRecord> getRecordsView() {
        return Collections.unmodifiableMap(records);
    }

    @Nullable
    public QuestProgressRecord getRecord(ResourceLocation questId) {
        return records.get(questId);
    }

    public QuestProgressRecord getOrCreateRecord(ResourceLocation questId) {
        return records.computeIfAbsent(questId, ignored -> new QuestProgressRecord());
    }

    @Nullable
    public ResourceLocation getTrackedQuestId() {
        return trackedQuestId;
    }

    public boolean setTrackedQuestId(@Nullable ResourceLocation trackedQuestId) {
        if (Objects.equals(this.trackedQuestId, trackedQuestId)) {
            return false;
        }
        this.trackedQuestId = trackedQuestId;
        return true;
    }

    public Map<String, CompoundTag> getPreservedUnknownRecords() {
        return preservedUnknownRecords;
    }
}
