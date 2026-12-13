/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest;

import net.minecraft.server.level.ServerPlayer;

/**
 * Abstraction over quest progression storage for gameplay detectors.
 */
public interface QuestProgressSink {
    QuestProgressSink NOOP = new QuestProgressSink() {
        @Override
        public void setObjectiveProgress(ServerPlayer player, String questOrObjectiveTag, long progress) {}

        @Override
        public void addObjectiveProgress(ServerPlayer player, String questOrObjectiveTag, long delta) {}

        @Override
        public boolean isAvailable() {
            return false;
        }

        @Override
        public String integrationStatus() {
            return "Inactive (Quest system disabled)";
        }
    };

    void setObjectiveProgress(ServerPlayer player, String questOrObjectiveTag, long progress);

    void addObjectiveProgress(ServerPlayer player, String questOrObjectiveTag, long delta);

    boolean isAvailable();

    String integrationStatus();
}
