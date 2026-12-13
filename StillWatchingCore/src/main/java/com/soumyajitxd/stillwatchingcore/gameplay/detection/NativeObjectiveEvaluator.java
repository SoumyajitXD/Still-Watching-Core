/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.gameplay.detection;

import com.soumyajitxd.stillwatchingcore.config.StillWatchingConfig;
import com.soumyajitxd.stillwatchingcore.quest.definition.ObjectiveDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot;
import com.soumyajitxd.stillwatchingcore.quest.objective.QuestObjectiveType;
import com.soumyajitxd.stillwatchingcore.quest.persistence.QuestStorageService;
import com.soumyajitxd.stillwatchingcore.quest.progression.PlayerQuestData;
import com.soumyajitxd.stillwatchingcore.quest.progression.ProgressDelta;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressRecord;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressionEngine;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestState;
import net.minecraft.advancements.Advancement;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Map;

/**
 * Evaluates all 11 native Still Watching Core objective types against live server-side
 * player state and gameplay events.
 */
public final class NativeObjectiveEvaluator {
    private NativeObjectiveEvaluator() {}

    public static QuestProgressionEngine.StateObjectiveEvaluator createStateEvaluator(ServerPlayer player) {
        return (quest, objective) -> evaluateStateObjective(player, objective);
    }

    public static long evaluateStateObjective(ServerPlayer player, ObjectiveDefinition obj) {
        ResourceLocation type = obj.type();
        if (QuestObjectiveType.INVENTORY_COUNT.equals(type)) {
            return countMatchingInventoryItems(player.getInventory(), obj);
        }
        if (QuestObjectiveType.EQUIPMENT.equals(type)) {
            return matchesEquipment(player, obj) ? obj.target() : 0L;
        }
        if (QuestObjectiveType.VISIT_DIMENSION.equals(type)) {
            ResourceLocation dim = player.level().dimension().location();
            return dim.equals(obj.dimension()) ? obj.target() : 0L;
        }
        if (QuestObjectiveType.ADVANCEMENT.equals(type)) {
            if (obj.advancement() == null || player.server == null) {
                return 0L;
            }
            Advancement adv = player.server.getAdvancements().getAdvancement(obj.advancement());
            if (adv != null && player.getAdvancements().getOrStartProgress(adv).isDone()) {
                return obj.target();
            }
            return 0L;
        }
        return 0L;
    }

    public static long countMatchingInventoryItems(Inventory inventory, ObjectiveDefinition obj) {
        long total = 0L;
        int size = inventory.getContainerSize();
        for (int i = 0; i < size; i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty() && matchesItemCriteria(stack, obj)) {
                total = Math.min(obj.target(), total + stack.getCount());
                if (total >= obj.target()) {
                    return obj.target();
                }
            }
        }
        return total;
    }

    public static boolean matchesItemCriteria(ItemStack stack, ObjectiveDefinition obj) {
        if (stack.isEmpty()) {
            return false;
        }
        if (obj.anyItem()) {
            return true;
        }
        if (obj.minEnchantLevel() > 0) {
            boolean hasLevel = false;
            for (int lvl : EnchantmentHelper.getEnchantments(stack).values()) {
                if (lvl >= obj.minEnchantLevel()) {
                    hasLevel = true;
                    break;
                }
            }
            if (!hasLevel) {
                return false;
            }
            if (obj.item() == null && obj.items().isEmpty() && obj.itemTag() == null) {
                return true;
            }
        }
        if (obj.potion() != null) {
            Potion pot = PotionUtils.getPotion(stack);
            ResourceLocation potKey = ForgeRegistries.POTIONS.getKey(pot);
            if (!obj.potion().equals(potKey)) {
                return false;
            }
        }
        ResourceLocation itemKey = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (obj.item() != null && obj.item().equals(itemKey)) {
            return true;
        }
        if (!obj.items().isEmpty() && itemKey != null && obj.items().contains(itemKey)) {
            return true;
        }
        if (obj.itemTag() != null) {
            TagKey<Item> tag = TagKey.create(Registries.ITEM, obj.itemTag());
            return stack.is(tag);
        }
        return obj.potion() != null && obj.item() == null && obj.items().isEmpty() && obj.itemTag() == null;
    }

    public static boolean matchesEquipment(ServerPlayer player, ObjectiveDefinition obj) {
        if (!obj.equipmentSlots().isEmpty()) {
            for (Map.Entry<String, ResourceLocation> entry : obj.equipmentSlots().entrySet()) {
                EquipmentSlot slot = parseSlot(entry.getKey());
                if (slot == null) {
                    return false;
                }
                ItemStack stack = player.getItemBySlot(slot);
                ResourceLocation key = stack.isEmpty() ? null : ForgeRegistries.ITEMS.getKey(stack.getItem());
                if (!entry.getValue().equals(key)) {
                    return false;
                }
            }
            return true;
        }
        if (obj.slot() != null) {
            if ("ANY_ARMOR".equalsIgnoreCase(obj.slot())) {
                for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                    if (matchesItemCriteria(player.getItemBySlot(slot), obj)) {
                        return true;
                    }
                }
                return false;
            }
            EquipmentSlot slot = parseSlot(obj.slot());
            if (slot != null) {
                return matchesItemCriteria(player.getItemBySlot(slot), obj);
            }
        }
        return false;
    }

    public static boolean matchesEntity(LivingEntity entity, ObjectiveDefinition obj, ServerPlayer player) {
        if (obj.dimension() != null && !player.level().dimension().location().equals(obj.dimension())) {
            return false;
        }
        if (obj.nightOnly() && player.level() instanceof ServerLevel serverLevel && serverLevel.isDay()) {
            return false;
        }
        if (obj.hostilePolicy()) {
            return HostileEntityPolicy.isQualifyingHostile(entity);
        }
        EntityType<?> type = entity.getType();
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(type);
        if (obj.entity() != null && obj.entity().equals(key)) {
            return true;
        }
        if (!obj.entities().isEmpty() && key != null && obj.entities().contains(key)) {
            return true;
        }
        if (obj.entityTag() != null) {
            TagKey<EntityType<?>> tag = TagKey.create(Registries.ENTITY_TYPE, obj.entityTag());
            return type.is(tag);
        }
        return false;
    }

    public static boolean matchesBlock(BlockState state, ServerPlayer player, ObjectiveDefinition obj) {
        if (obj.dimension() != null && !player.level().dimension().location().equals(obj.dimension())) {
            return false;
        }
        ResourceLocation key = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        if (obj.block() != null && obj.block().equals(key)) {
            return true;
        }
        if (obj.blockTag() != null) {
            TagKey<Block> tag = TagKey.create(Registries.BLOCK, obj.blockTag());
            return state.is(tag);
        }
        return false;
    }

    public static void mergeDelta(ProgressDelta target, ProgressDelta addition) {
        for (ProgressDelta.ObjectiveUpdate upd : addition.getObjectiveUpdates()) {
            target.recordObjectiveUpdate(upd.questId(), upd.objectiveId(), upd.progress());
        }
        for (ResourceLocation u : addition.getNewlyUnlockedQuests()) {
            target.recordQuestUnlocked(u);
        }
        for (ResourceLocation c : addition.getNewlyCompletedQuests()) {
            target.recordQuestCompleted(c);
        }
        for (ResourceLocation ch : addition.getNewlyCompletedChapters()) {
            target.recordChapterCompleted(ch);
        }
    }

    public static ProgressDelta evaluateIndexedType(
            ServerPlayer player,
            QuestRegistrySnapshot snapshot,
            ResourceLocation objectiveType
    ) {
        ProgressDelta combined = new ProgressDelta();
        if (!StillWatchingConfig.questSystemEnabled || QuestStorageService.isReadOnly(player.server)) {
            return combined;
        }
        PlayerQuestData data = QuestStorageService.getPlayerData(player);
        var stateEvaluator = createStateEvaluator(player);

        for (var ref : snapshot.objectivesOfType(objectiveType)) {
            QuestDefinition quest = ref.quest();
            QuestState state = QuestProgressionEngine.getQuestState(snapshot, data, quest);
            if (!state.isUnlocked() || state.isCompletedOrClaimed()) {
                continue;
            }
            long value = evaluateStateObjective(player, ref.objective());
            QuestProgressRecord rec = data.getRecord(quest.id());
            long prev = rec != null ? rec.getObjectiveProgress(ref.objective().id()) : 0L;
            if (value != prev) {
                ProgressDelta sub = QuestProgressionEngine.setObjectiveProgress(
                        snapshot, data, quest.id(), ref.objective().id(), value, stateEvaluator
                );
                mergeDelta(combined, sub);
            }
        }
        return combined;
    }

    private static EquipmentSlot parseSlot(String raw) {
        if (raw == null) {
            return null;
        }
        return switch (raw.trim().toUpperCase()) {
            case "HEAD" -> EquipmentSlot.HEAD;
            case "CHEST" -> EquipmentSlot.CHEST;
            case "LEGS" -> EquipmentSlot.LEGS;
            case "FEET" -> EquipmentSlot.FEET;
            case "MAINHAND" -> EquipmentSlot.MAINHAND;
            case "OFFHAND" -> EquipmentSlot.OFFHAND;
            default -> null;
        };
    }
}
