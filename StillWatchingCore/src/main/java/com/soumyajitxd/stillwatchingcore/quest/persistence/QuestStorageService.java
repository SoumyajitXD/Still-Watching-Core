/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.persistence;

import com.soumyajitxd.stillwatchingcore.quest.progression.PlayerQuestData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Storage boundary decoupling progression/reward services from underlying SavedData mechanics.
 */
public final class QuestStorageService {
    private QuestStorageService() {}

    public static PlayerQuestData getPlayerData(ServerPlayer player) {
        MinecraftServer server = player.server;
        return QuestSavedData.get(server).getOrCreatePlayer(player.getUUID());
    }

    @Nullable
    public static PlayerQuestData getPlayerDataReadOnly(MinecraftServer server, UUID playerId) {
        return QuestSavedData.get(server).getPlayerIfPresent(playerId);
    }

    public static boolean isReadOnly(MinecraftServer server) {
        return QuestSavedData.get(server).isReadOnlyFutureSchema();
    }

    public static void markDirty(ServerPlayer player) {
        QuestSavedData.get(player.server).markUpdated();
    }
}
