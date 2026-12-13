/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.gameplay.detection;

import com.soumyajitxd.stillwatchingcore.quest.QuestObjectiveId;
import com.soumyajitxd.stillwatchingcore.quest.QuestProgressSink;
import com.soumyajitxd.stillwatchingcore.quest.detector.DetectorRules;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Iron Armor Check detector: verifies all four armor slots hold vanilla iron armor pieces.
 */
public final class IronArmorCheckDetector {
    private IronArmorCheckDetector() {}

    public static void evaluate(ServerPlayer player, QuestProgressSink sink) {
        if (player == null || player.level().isClientSide() || !sink.isAvailable()) {
            return;
        }

        boolean equipped = hasFullIronArmor(player);
        sink.setObjectiveProgress(
                player,
                QuestObjectiveId.IRON_ARMOR_CHECK,
                equipped ? QuestObjectiveId.IRON_ARMOR_CHECK_TARGET : 0L
        );
    }

    public static boolean hasFullIronArmor(ServerPlayer player) {
        String head = itemId(player.getItemBySlot(EquipmentSlot.HEAD));
        String chest = itemId(player.getItemBySlot(EquipmentSlot.CHEST));
        String legs = itemId(player.getItemBySlot(EquipmentSlot.LEGS));
        String feet = itemId(player.getItemBySlot(EquipmentSlot.FEET));
        return DetectorRules.fullIronArmor(head, chest, legs, feet);
    }

    private static String itemId(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return key != null ? key.toString() : null;
    }
}
