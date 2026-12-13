/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.gameplay.detection;

import com.soumyajitxd.stillwatchingcore.quest.QuestObjectiveId;
import com.soumyajitxd.stillwatchingcore.quest.QuestProgressSink;
import com.soumyajitxd.stillwatchingcore.quest.detector.DetectorRules;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Timber Protocol detector: counts qualifying {@code #minecraft:logs} in the player's
 * inventory without consuming items, up to 16.
 */
public final class TimberProtocolDetector {
    private TimberProtocolDetector() {}

    public static void evaluate(ServerPlayer player, QuestProgressSink sink) {
        if (player == null || player.level().isClientSide() || !sink.isAvailable()) {
            return;
        }

        long total = countLogs(player.getInventory(), QuestObjectiveId.TIMBER_PROTOCOL_TARGET);
        sink.setObjectiveProgress(player, QuestObjectiveId.TIMBER_PROTOCOL, total);
    }

    public static long countLogs(Inventory inventory, long target) {
        int size = inventory.getContainerSize();
        int[] counts = new int[size];
        boolean[] matches = new boolean[size];

        for (int i = 0; i < size; i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty()) {
                counts[i] = stack.getCount();
                matches[i] = stack.is(ItemTags.LOGS);
            }
        }
        return DetectorRules.qualifyingItems(counts, matches, target);
    }
}
