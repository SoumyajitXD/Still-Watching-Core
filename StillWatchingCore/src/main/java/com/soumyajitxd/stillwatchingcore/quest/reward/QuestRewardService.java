/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.reward;

import com.soumyajitxd.stillwatchingcore.config.StillWatchingConfig;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot;
import com.soumyajitxd.stillwatchingcore.quest.definition.RewardDefinition;
import com.soumyajitxd.stillwatchingcore.quest.persistence.QuestStorageService;
import com.soumyajitxd.stillwatchingcore.quest.progression.PlayerQuestData;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressRecord;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressionEngine;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Server-authoritative reward authorization and delivery service.
 */
public final class QuestRewardService {
    private QuestRewardService() {}

    public record ClaimOutcome(RewardClaimResult status, int claimedCount, List<String> claimedRewardIds) {}

    public static ClaimOutcome claimReward(
            ServerPlayer player,
            QuestRegistrySnapshot snapshot,
            ResourceLocation questId,
            @Nullable String specificRewardId
    ) {
        if (player == null || player.level().isClientSide()) {
            return new ClaimOutcome(RewardClaimResult.INVALID_REQUEST, 0, List.of());
        }
        if (!StillWatchingConfig.questSystemEnabled || !StillWatchingConfig.rewardClaimingEnabled
                || QuestStorageService.isReadOnly(player.server)) {
            return new ClaimOutcome(RewardClaimResult.DISABLED, 0, List.of());
        }

        QuestDefinition quest = snapshot.getQuest(questId);
        if (quest == null) {
            return new ClaimOutcome(RewardClaimResult.QUEST_NOT_FOUND, 0, List.of());
        }

        PlayerQuestData playerData = QuestStorageService.getPlayerData(player);
        QuestProgressRecord record = playerData.getRecord(questId);
        if (record == null || !record.isCompleted()) {
            return new ClaimOutcome(RewardClaimResult.QUEST_NOT_COMPLETED, 0, List.of());
        }

        if (specificRewardId != null && !specificRewardId.isBlank()) {
            RewardDefinition target = quest.findReward(specificRewardId);
            if (target == null) {
                return new ClaimOutcome(RewardClaimResult.REWARD_NOT_FOUND, 0, List.of());
            }
            if (record.isRewardClaimed(target.id())) {
                return new ClaimOutcome(RewardClaimResult.ALREADY_CLAIMED, 0, List.of());
            }
            RewardClaimResult singleResult = deliverSingleReward(player, record, target);
            if (singleResult == RewardClaimResult.SUCCESS) {
                QuestStorageService.markDirty(player);
                return new ClaimOutcome(RewardClaimResult.SUCCESS, 1, List.of(target.id()));
            }
            return new ClaimOutcome(singleResult, 0, List.of());
        }

        if (quest.rewards().isEmpty() || QuestProgressionEngine.areAllRewardsClaimed(quest, record)) {
            return new ClaimOutcome(RewardClaimResult.ALREADY_CLAIMED, 0, List.of());
        }

        List<String> claimed = new ArrayList<>();
        RewardClaimResult lastFailure = null;
        for (RewardDefinition reward : quest.rewards()) {
            if (record.isRewardClaimed(reward.id())) {
                continue;
            }
            RewardClaimResult result = deliverSingleReward(player, record, reward);
            if (result == RewardClaimResult.SUCCESS) {
                claimed.add(reward.id());
            } else {
                lastFailure = result;
                break;
            }
        }

        if (!claimed.isEmpty()) {
            QuestStorageService.markDirty(player);
            if (lastFailure != null) {
                return new ClaimOutcome(RewardClaimResult.PARTIAL_SUCCESS, claimed.size(), List.copyOf(claimed));
            }
            return new ClaimOutcome(RewardClaimResult.SUCCESS, claimed.size(), List.copyOf(claimed));
        }
        return new ClaimOutcome(lastFailure != null ? lastFailure : RewardClaimResult.ALREADY_CLAIMED, 0, List.of());
    }

    public static ClaimOutcome claimAllAvailable(ServerPlayer player, QuestRegistrySnapshot snapshot) {
        if (player == null || player.level().isClientSide()) {
            return new ClaimOutcome(RewardClaimResult.INVALID_REQUEST, 0, List.of());
        }
        if (!StillWatchingConfig.questSystemEnabled || !StillWatchingConfig.rewardClaimingEnabled
                || QuestStorageService.isReadOnly(player.server)) {
            return new ClaimOutcome(RewardClaimResult.DISABLED, 0, List.of());
        }

        PlayerQuestData playerData = QuestStorageService.getPlayerData(player);
        int totalClaimed = 0;
        List<String> summary = new ArrayList<>();
        RewardClaimResult haltedReason = null;

        for (QuestDefinition quest : snapshot.quests()) {
            QuestProgressRecord rec = playerData.getRecord(quest.id());
            if (!QuestProgressionEngine.hasUnclaimedRewards(quest, rec)) {
                continue;
            }
            for (RewardDefinition reward : quest.rewards()) {
                if (rec.isRewardClaimed(reward.id())) {
                    continue;
                }
                RewardClaimResult res = deliverSingleReward(player, rec, reward);
                if (res == RewardClaimResult.SUCCESS) {
                    totalClaimed++;
                    summary.add(quest.id() + "#" + reward.id());
                } else {
                    haltedReason = res;
                    break;
                }
            }
            if (haltedReason != null) {
                break;
            }
        }

        if (totalClaimed > 0) {
            QuestStorageService.markDirty(player);
            return new ClaimOutcome(
                    haltedReason != null ? RewardClaimResult.PARTIAL_SUCCESS : RewardClaimResult.SUCCESS,
                    totalClaimed,
                    List.copyOf(summary)
            );
        }
        return new ClaimOutcome(
                haltedReason != null ? haltedReason : RewardClaimResult.ALREADY_CLAIMED,
                0,
                List.of()
        );
    }

    private static RewardClaimResult deliverSingleReward(
            ServerPlayer player,
            QuestProgressRecord record,
            RewardDefinition reward
    ) {
        if (RewardType.ITEM.equals(reward.type())) {
            Item item = ForgeRegistries.ITEMS.getValue(reward.itemId());
            if (item == null) {
                return RewardClaimResult.REWARD_NOT_FOUND;
            }
            ItemStack stack = new ItemStack(item, reward.count());
            if (!canFitStackInInventory(player.getInventory(), stack)) {
                return RewardClaimResult.INSUFFICIENT_INVENTORY_SPACE;
            }
            Inventory inventory = player.getInventory();
            // Vanilla insertion may also merge into the offhand, so capture the
            // entire inventory rather than just the main slots used by preflight.
            List<ItemStack> before = new ArrayList<>(inventory.getContainerSize());
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                before.add(inventory.getItem(i).copy());
            }
            ItemStack remaining = stack.copy();
            try {
                // Inventory.add reports whether anything was inserted, not whether the
                // entire stack was accepted. Inspect the mutated remainder instead.
                inventory.add(remaining);
                if (!remaining.isEmpty()) {
                    restoreInventory(inventory, before);
                    return RewardClaimResult.INSUFFICIENT_INVENTORY_SPACE;
                }
            } catch (RuntimeException ex) {
                restoreInventory(inventory, before);
                throw ex;
            }
            record.markRewardClaimed(reward.id());
            QuestStorageService.markDirty(player);
            return RewardClaimResult.SUCCESS;
        }
        if (RewardType.XP_POINTS.equals(reward.type())) {
            player.giveExperiencePoints(reward.amount());
            record.markRewardClaimed(reward.id());
            QuestStorageService.markDirty(player);
            return RewardClaimResult.SUCCESS;
        }
        if (RewardType.XP_LEVELS.equals(reward.type())) {
            player.giveExperienceLevels(reward.amount());
            record.markRewardClaimed(reward.id());
            QuestStorageService.markDirty(player);
            return RewardClaimResult.SUCCESS;
        }
        return RewardClaimResult.REWARD_NOT_FOUND;
    }

    private static void restoreInventory(Inventory inventory, List<ItemStack> before) {
        for (int i = 0; i < before.size(); i++) {
            inventory.setItem(i, before.get(i));
        }
        inventory.setChanged();
    }

    /**
     * Checks whether the full {@code stack} can fit in the player's 36 main inventory slots
     * without overflowing or dropping items.
     */
    public static boolean canFitStackInInventory(Inventory inventory, ItemStack stack) {
        if (stack.isEmpty()) {
            return true;
        }
        int remaining = stack.getCount();
        int maxStack = Math.min(stack.getMaxStackSize(), inventory.getMaxStackSize());
        for (int i = 0; i < 36; i++) {
            ItemStack slot = inventory.getItem(i);
            if (slot.isEmpty()) {
                remaining -= maxStack;
            } else if (ItemStack.isSameItemSameTags(slot, stack) && slot.getCount() < maxStack) {
                remaining -= (maxStack - slot.getCount());
            }
            if (remaining <= 0) {
                return true;
            }
        }
        return false;
    }

    /**
     * Pure, Minecraft-free inventory fit simulation used for offline unit testing of reward capacity rules.
     */
    public static boolean canFitCountInSlots(int[] slotCounts, boolean[] sameItem, int maxStackSize, int incomingCount) {
        if (slotCounts.length != sameItem.length || maxStackSize < 1 || incomingCount < 0) {
            throw new IllegalArgumentException("Invalid slot simulation inputs");
        }
        if (incomingCount == 0) {
            return true;
        }
        int remaining = incomingCount;
        for (int i = 0; i < slotCounts.length; i++) {
            if (slotCounts[i] < 0 || slotCounts[i] > maxStackSize) {
                throw new IllegalArgumentException("Invalid slot count at index " + i);
            }
            if (slotCounts[i] == 0) {
                remaining -= maxStackSize;
            } else if (sameItem[i] && slotCounts[i] < maxStackSize) {
                remaining -= (maxStackSize - slotCounts[i]);
            }
            if (remaining <= 0) {
                return true;
            }
        }
        return false;
    }
}
