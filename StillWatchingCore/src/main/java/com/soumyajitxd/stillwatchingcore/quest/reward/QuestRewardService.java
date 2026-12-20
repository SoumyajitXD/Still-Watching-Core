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
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Server-authoritative reward authorization and delivery service.
 */
public final class QuestRewardService {
    private QuestRewardService() {}

    public record ClaimedReward(ResourceLocation questId, String rewardId) {}

    public record ClaimOutcome(RewardClaimResult status, List<ClaimedReward> claimedRewards) {
        public int claimedCount() {
            return claimedRewards.size();
        }
    }

    public static ClaimOutcome claimReward(
            ServerPlayer player,
            QuestRegistrySnapshot snapshot,
            ResourceLocation questId,
            @Nullable String specificRewardId
    ) {
        return request(player, snapshot, false, questId, specificRewardId);
    }

    public static ClaimOutcome claimAllAvailable(ServerPlayer player, QuestRegistrySnapshot snapshot) {
        return request(player, snapshot, true, null, null);
    }

    interface Delivery {
        Inventory inventory();
        boolean xp(int amount, boolean levels);
        void dirty();
    }

    private record Recipient(ServerPlayer player) implements Delivery {
        public Inventory inventory() { return player.getInventory(); }
        public void dirty() { QuestStorageService.markDirty(player); }

        public boolean xp(int amount, boolean levels) {
            return grantXp(amount, levels ? () -> player.experienceLevel : () -> player.totalExperience,
                    levels ? player::giveExperienceLevels : player::giveExperiencePoints);
        }
    }

    // Forge XP hooks may cancel a void grant or adjust its amount.
    static boolean grantXp(int amount, java.util.function.IntSupplier balance, java.util.function.IntConsumer grant) {
        int before = balance.getAsInt();
        if (before > Integer.MAX_VALUE - amount) return false;
        grant.accept(amount);
        return balance.getAsInt() > before;
    }

    private static ClaimOutcome request(ServerPlayer player, QuestRegistrySnapshot snapshot,
                                        boolean all, ResourceLocation questId, String rewardId) {
        if (player == null || player.level().isClientSide() || !player.isAlive() || player.hasDisconnected()) {
            return new ClaimOutcome(RewardClaimResult.INVALID_REQUEST, List.of());
        }
        if (!StillWatchingConfig.questSystemEnabled || !StillWatchingConfig.rewardClaimingEnabled
                || QuestStorageService.isReadOnly(player.server)) {
            return new ClaimOutcome(RewardClaimResult.DISABLED, List.of());
        }

        return process(new Recipient(player), QuestStorageService.getPlayerDataReadOnly(player.server, player.getUUID()),
                snapshot, all, questId, rewardId);
    }

    static ClaimOutcome process(Delivery player, PlayerQuestData playerData, QuestRegistrySnapshot snapshot,
                                boolean all, ResourceLocation questId, String specificRewardId) {
        if (all) return allAvailable(player, playerData, snapshot);
        if (questId == null) return new ClaimOutcome(RewardClaimResult.INVALID_REQUEST, List.of());
        QuestDefinition quest = snapshot.getQuest(questId);
        if (quest == null) {
            return new ClaimOutcome(RewardClaimResult.QUEST_NOT_FOUND, List.of());
        }

        QuestProgressRecord record = playerData == null ? null : playerData.getRecord(questId);
        if (record == null || !record.isCompleted()) {
            return new ClaimOutcome(RewardClaimResult.QUEST_NOT_COMPLETED, List.of());
        }

        if (specificRewardId != null && !specificRewardId.isEmpty()) {
            RewardDefinition target = quest.findReward(specificRewardId);
            if (target == null) {
                return new ClaimOutcome(RewardClaimResult.REWARD_NOT_FOUND, List.of());
            }
            if (record.isRewardClaimed(target.id())) {
                return new ClaimOutcome(RewardClaimResult.ALREADY_CLAIMED, List.of());
            }
            RewardClaimResult singleResult = deliverSingleReward(player, record, target);
            if (singleResult == RewardClaimResult.SUCCESS) {
                return new ClaimOutcome(RewardClaimResult.SUCCESS, List.of(new ClaimedReward(questId, target.id())));
            }
            return new ClaimOutcome(singleResult, List.of());
        }

        if (quest.rewards().isEmpty() || QuestProgressionEngine.areAllRewardsClaimed(quest, record)) {
            return new ClaimOutcome(RewardClaimResult.ALREADY_CLAIMED, List.of());
        }

        List<ClaimedReward> claimed = new ArrayList<>();
        RewardClaimResult lastFailure = null;
        for (RewardDefinition reward : quest.rewards()) {
            if (record.isRewardClaimed(reward.id())) {
                continue;
            }
            RewardClaimResult result = deliverSingleReward(player, record, reward);
            if (result == RewardClaimResult.SUCCESS) {
                claimed.add(new ClaimedReward(questId, reward.id()));
            } else {
                lastFailure = result;
                break;
            }
        }

        if (!claimed.isEmpty()) {
            if (lastFailure != null) {
                return new ClaimOutcome(RewardClaimResult.PARTIAL_SUCCESS, List.copyOf(claimed));
            }
            return new ClaimOutcome(RewardClaimResult.SUCCESS, List.copyOf(claimed));
        }
        return new ClaimOutcome(lastFailure != null ? lastFailure : RewardClaimResult.ALREADY_CLAIMED, List.of());
    }

    private static ClaimOutcome allAvailable(Delivery player, PlayerQuestData playerData, QuestRegistrySnapshot snapshot) {
        if (playerData == null) return new ClaimOutcome(RewardClaimResult.ALREADY_CLAIMED, List.of());
        List<ClaimedReward> summary = new ArrayList<>();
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
                    summary.add(new ClaimedReward(quest.id(), reward.id()));
                } else {
                    haltedReason = res;
                    break;
                }
            }
            if (haltedReason != null) {
                break;
            }
        }

        if (!summary.isEmpty()) {
            return new ClaimOutcome(
                    haltedReason != null ? RewardClaimResult.PARTIAL_SUCCESS : RewardClaimResult.SUCCESS,
                    List.copyOf(summary)
            );
        }
        return new ClaimOutcome(
                haltedReason != null ? haltedReason : RewardClaimResult.ALREADY_CLAIMED,
                List.of()
        );
    }

    private static RewardClaimResult deliverSingleReward(
            Delivery player,
            QuestProgressRecord record,
            RewardDefinition reward
    ) {
        if (RewardType.ITEM.equals(reward.type())) {
            Item item = ForgeRegistries.ITEMS.getValue(reward.itemId());
            if (item == null || item == Items.AIR) {
                return RewardClaimResult.REWARD_NOT_FOUND;
            }
            ItemStack stack = new ItemStack(item, reward.count());
            Inventory inventory = player.inventory();
            if (!canFitStackInInventory(inventory, stack)) {
                return RewardClaimResult.INSUFFICIENT_INVENTORY_SPACE;
            }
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
            inventory.setChanged();
            record.markRewardClaimed(reward.id());
            player.dirty();
            return RewardClaimResult.SUCCESS;
        }
        if (RewardType.XP_POINTS.equals(reward.type()) || RewardType.XP_LEVELS.equals(reward.type())) {
            if (!player.xp(reward.amount(), RewardType.XP_LEVELS.equals(reward.type()))) {
                return RewardClaimResult.INVALID_REQUEST;
            }
            record.markRewardClaimed(reward.id());
            player.dirty();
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
