/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.gameplay.detection;

import com.soumyajitxd.stillwatchingcore.config.StillWatchingConfig;
import com.soumyajitxd.stillwatchingcore.network.StillWatchingNetwork;
import com.soumyajitxd.stillwatchingcore.quest.QuestProgressSink;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistryManager;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot;
import com.soumyajitxd.stillwatchingcore.quest.persistence.QuestStorageService;
import com.soumyajitxd.stillwatchingcore.quest.progression.PlayerQuestData;
import com.soumyajitxd.stillwatchingcore.quest.progression.ProgressDelta;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressionEngine;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * Native QuestProgressSink backed by {@link QuestProgressionEngine}, {@link QuestStorageService},
 * and {@link StillWatchingNetwork}.
 */
public final class NativeQuestProgressSink implements QuestProgressSink {
    public static final NativeQuestProgressSink INSTANCE = new NativeQuestProgressSink();

    private NativeQuestProgressSink() {}

    @Override
    public void setObjectiveProgress(ServerPlayer player, String questOrObjectiveTag, long progress) {
        if (!isAvailable() || player == null || player.level().isClientSide()
                || QuestStorageService.isReadOnly(player.server)) {
            return;
        }
        ResourceLocation questId = ResourceLocation.tryParse(questOrObjectiveTag);
        if (questId == null) {
            return;
        }
        QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
        var quest = snapshot.getQuest(questId);
        if (quest == null || quest.objectives().isEmpty()) {
            return;
        }
        PlayerQuestData data = QuestStorageService.getPlayerData(player);
        ProgressDelta delta = QuestProgressionEngine.setObjectiveProgress(
                snapshot, data, questId, quest.objectives().get(0).id(),
                progress, NativeObjectiveEvaluator.createStateEvaluator(player)
        );
        commitAndSync(player, snapshot, delta);
    }

    @Override
    public void addObjectiveProgress(ServerPlayer player, String questOrObjectiveTag, long deltaAmount) {
        if (!isAvailable() || player == null || player.level().isClientSide() || deltaAmount <= 0L
                || QuestStorageService.isReadOnly(player.server)) {
            return;
        }
        ResourceLocation questId = ResourceLocation.tryParse(questOrObjectiveTag);
        if (questId == null) {
            return;
        }
        QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
        var quest = snapshot.getQuest(questId);
        if (quest == null || quest.objectives().isEmpty()) {
            return;
        }
        PlayerQuestData data = QuestStorageService.getPlayerData(player);
        ProgressDelta delta = QuestProgressionEngine.addObjectiveProgress(
                snapshot, data, questId, quest.objectives().get(0).id(),
                deltaAmount, NativeObjectiveEvaluator.createStateEvaluator(player)
        );
        commitAndSync(player, snapshot, delta);
    }

    public static void commitAndSync(ServerPlayer player, QuestRegistrySnapshot snapshot, ProgressDelta delta) {
        if (delta.isDirty()) {
            QuestStorageService.markDirty(player);
        }
        StillWatchingNetwork.syncDeltaToPlayer(player, snapshot, delta);
    }

    @Override
    public boolean isAvailable() {
        return StillWatchingConfig.questSystemEnabled && !QuestRegistryManager.getSnapshot().isEmpty();
    }

    @Override
    public String integrationStatus() {
        QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
        return "Native Engine Active (rev=" + snapshot.revision()
                + ", quests=" + snapshot.quests().size()
                + ", enabled=" + StillWatchingConfig.questSystemEnabled + ")";
    }
}
