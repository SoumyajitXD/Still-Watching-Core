/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.persistence;

import com.soumyajitxd.stillwatchingcore.diagnostics.OverwatchDiagnostics;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot;
import com.soumyajitxd.stillwatchingcore.quest.progression.PlayerQuestData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Overworld-attached {@link SavedData} storing all player quest progression for a world.
 */
public final class QuestSavedData extends SavedData {
    public static final String DATA_NAME = "stillwatchingcore_quests";

    private final Map<UUID, PlayerQuestData> players = new LinkedHashMap<>();
    private final boolean readOnlyFutureSchema;
    @Nullable
    private final CompoundTag preservedFutureRoot;
    @Nullable
    private String campaignRevision;
    @Nullable
    private QuestRegistrySnapshot migratedSnapshot;
    private Map<ResourceLocation, Map<String, String>> questFingerprints = Collections.emptyMap();

    public QuestSavedData() {
        this.readOnlyFutureSchema = false;
        this.preservedFutureRoot = null;
    }

    private QuestSavedData(QuestNbtCodec.LoadResult loaded) {
        this.players.putAll(loaded.players());
        this.readOnlyFutureSchema = loaded.futureSchemaDetected() || loaded.malformedDataDetected();
        this.preservedFutureRoot = loaded.preservedFutureRoot();
        this.campaignRevision = loaded.campaignRevision();
        this.questFingerprints = loaded.questFingerprints();
    }

    public static QuestSavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                QuestSavedData::load,
                QuestSavedData::new,
                DATA_NAME
        );
    }

    public static QuestSavedData load(CompoundTag tag) {
        return new QuestSavedData(QuestNbtCodec.loadAll(tag));
    }

    @Override
    public CompoundTag save(CompoundTag compoundTag) {
        long timing = OverwatchDiagnostics.startTiming();
        try {
            if (readOnlyFutureSchema && preservedFutureRoot != null) {
                return preservedFutureRoot.copy();
            }
            return QuestNbtCodec.saveAll(players, campaignRevision, questFingerprints);
        } finally {
            OverwatchDiagnostics.recordPersistence(timing);
        }
    }

    public boolean isReadOnlyFutureSchema() {
        return readOnlyFutureSchema;
    }

    public Map<UUID, PlayerQuestData> getPlayersView() {
        return Collections.unmodifiableMap(players);
    }

    @Nullable
    public String getCampaignRevision() {
        return campaignRevision;
    }

    public Map<ResourceLocation, Map<String, String>> getQuestFingerprints() {
        return questFingerprints;
    }

    public void updateMigrationMetadata(@Nullable String campaignRevision, Map<ResourceLocation, Map<String, String>> questFingerprints) {
        if (!readOnlyFutureSchema) {
            this.campaignRevision = campaignRevision;
            this.questFingerprints = questFingerprints == null ? Collections.emptyMap() : questFingerprints;
        }
    }

    boolean hasMigrated(QuestRegistrySnapshot snapshot) {
        return migratedSnapshot == snapshot;
    }

    void markMigrated(QuestRegistrySnapshot snapshot) {
        migratedSnapshot = snapshot;
    }

    public PlayerQuestData getOrCreatePlayer(UUID playerId) {
        return players.computeIfAbsent(playerId, PlayerQuestData::new);
    }

    @Nullable
    public PlayerQuestData getPlayerIfPresent(UUID playerId) {
        return players.get(playerId);
    }

    public int getPlayerCount() {
        return players.size();
    }

    public void markUpdated() {
        if (!readOnlyFutureSchema) {
            setDirty();
        }
    }
}
