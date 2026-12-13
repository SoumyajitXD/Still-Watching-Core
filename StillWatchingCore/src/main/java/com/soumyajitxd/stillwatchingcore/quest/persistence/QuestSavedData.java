/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.persistence;

import com.soumyajitxd.stillwatchingcore.quest.progression.PlayerQuestData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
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

    public QuestSavedData() {
        this.readOnlyFutureSchema = false;
        this.preservedFutureRoot = null;
    }

    private QuestSavedData(QuestNbtCodec.LoadResult loaded) {
        this.players.putAll(loaded.players());
        this.readOnlyFutureSchema = loaded.futureSchemaDetected() || loaded.malformedDataDetected();
        this.preservedFutureRoot = loaded.preservedFutureRoot();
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
        if (readOnlyFutureSchema && preservedFutureRoot != null) {
            return preservedFutureRoot.copy();
        }
        return QuestNbtCodec.saveAll(players);
    }

    public boolean isReadOnlyFutureSchema() {
        return readOnlyFutureSchema;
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
