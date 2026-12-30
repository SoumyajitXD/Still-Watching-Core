/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.gameplay.detection;

import com.soumyajitxd.stillwatchingcore.diagnostics.OverwatchDiagnostics;
import com.soumyajitxd.stillwatchingcore.performance.BoundedLookupCache;
import com.soumyajitxd.stillwatchingcore.performance.CacheLifecycleRegistry;
import com.soumyajitxd.stillwatchingcore.quest.definition.ObjectiveDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestObjectiveRef;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot;
import com.soumyajitxd.stillwatchingcore.quest.objective.QuestObjectiveType;
import com.soumyajitxd.stillwatchingcore.quest.progression.PlayerQuestData;
import com.soumyajitxd.stillwatchingcore.quest.progression.ProgressDelta;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressRecord;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressionEngine;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Evaluates all 11 native Still Watching Core objective types against live server-side
 * player state and gameplay events.
 */
public final class NativeObjectiveEvaluator {
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private static final java.util.function.Function<Item, ResourceLocation> ITEM_KEY_LOADER = ForgeRegistries.ITEMS::getKey;
    private static final java.util.function.Function<EntityType<?>, ResourceLocation> ENTITY_KEY_LOADER = ForgeRegistries.ENTITY_TYPES::getKey;
    private static final java.util.function.Function<Block, ResourceLocation> BLOCK_KEY_LOADER = ForgeRegistries.BLOCKS::getKey;

    private static final BoundedLookupCache<ResourceLocation, TagKey<Item>> ITEM_TAG_CACHE =
            CacheLifecycleRegistry.register(new BoundedLookupCache<>(256), CacheLifecycleRegistry.CacheScope.TAG_AND_DATAPACK);
    private static final BoundedLookupCache<ResourceLocation, TagKey<EntityType<?>>> ENTITY_TAG_CACHE =
            CacheLifecycleRegistry.register(new BoundedLookupCache<>(128), CacheLifecycleRegistry.CacheScope.TAG_AND_DATAPACK);
    private static final BoundedLookupCache<ResourceLocation, TagKey<Block>> BLOCK_TAG_CACHE =
            CacheLifecycleRegistry.register(new BoundedLookupCache<>(128), CacheLifecycleRegistry.CacheScope.TAG_AND_DATAPACK);
    private static final BoundedLookupCache<Item, ResourceLocation> ITEM_KEY_CACHE =
            CacheLifecycleRegistry.register(new BoundedLookupCache<>(1024), CacheLifecycleRegistry.CacheScope.REGISTRY);
    private static final BoundedLookupCache<EntityType<?>, ResourceLocation> ENTITY_KEY_CACHE =
            CacheLifecycleRegistry.register(new BoundedLookupCache<>(256), CacheLifecycleRegistry.CacheScope.REGISTRY);
    private static final BoundedLookupCache<Block, ResourceLocation> BLOCK_KEY_CACHE =
            CacheLifecycleRegistry.register(new BoundedLookupCache<>(256), CacheLifecycleRegistry.CacheScope.REGISTRY);

    private NativeObjectiveEvaluator() {}

    public static QuestProgressionEngine.StateObjectiveEvaluator createStateEvaluator(ServerPlayer player) {
        // Share inventory data only within one synchronous evaluation and its unlock cascade.
        return new StateEvaluation(player);
    }

    private static final class StateEvaluation implements QuestProgressionEngine.StateObjectiveEvaluator {
        private final ServerPlayer player;
        private InventoryCounts inventory;

        StateEvaluation(ServerPlayer player) {
            this.player = player;
        }

        @Override
        public long evaluate(QuestDefinition quest, ObjectiveDefinition objective) {
            if (QuestObjectiveType.INVENTORY_COUNT.equals(objective.type())) {
                if (inventory == null) {
                    inventory = new InventoryCounts(player.getInventory());
                }
                return inventory.count(objective);
            }
            return evaluateStateObjective(player, objective);
        }
    }

    private static long evaluateStateObjective(ServerPlayer player, ObjectiveDefinition obj) {
        ResourceLocation type = obj.type();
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

    static final class InventoryCounts {
        private final List<ItemStack> stacks = new ArrayList<>(16);
        // Primitive totals avoid allocating boxed values and map nodes for each distinct item.
        private Object2LongOpenHashMap<ResourceLocation> items;
        private Map<ResourceLocation, Long> tags;
        private long total;

        InventoryCounts(Inventory inventory) {
            OverwatchDiagnostics.recordInventoryScan();
            for (int slot = 0, size = inventory.getContainerSize(); slot < size; slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (stack.isEmpty()) {
                    continue;
                }
                stacks.add(stack);
                total += stack.getCount();
                ResourceLocation item = resolveItemKey(stack.getItem());
                if (item != null) {
                    if (items == null) {
                        items = new Object2LongOpenHashMap<>(8);
                    }
                    items.addTo(item, stack.getCount());
                }
            }
        }

        long count(ObjectiveDefinition objective) {
            long matches;
            if (objective.anyItem()) {
                matches = total;
            } else if (isSimpleItemCountObjective(objective)) {
                matches = items == null ? 0L : items.getLong(objective.item());
            } else if (objective.itemTag() != null && objective.item() == null && objective.items().isEmpty()
                    && objective.minEnchantLevel() <= 0 && objective.potion() == null) {
                if (tags == null) {
                    tags = new HashMap<>();
                }
                matches = tags.computeIfAbsent(objective.itemTag(), this::countTag);
            } else {
                matches = countMatchingStacks(stacks, objective);
            }
            return Math.min(objective.target(), matches);
        }

        private long countTag(ResourceLocation tagId) {
            TagKey<Item> tag = ITEM_TAG_CACHE.getOrCompute(tagId, id -> TagKey.create(Registries.ITEM, id));
            long count = 0L;
            for (ItemStack stack : stacks) {
                if (stack.is(tag)) {
                    count += stack.getCount();
                }
            }
            return count;
        }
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

    private static long countMatchingStacks(List<ItemStack> nonEmptyStacks, ObjectiveDefinition obj) {
        long total = 0L;
        for (int i = 0, n = nonEmptyStacks.size(); i < n; i++) {
            ItemStack stack = nonEmptyStacks.get(i);
            if (matchesItemCriteria(stack, obj)) {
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
        ResourceLocation itemKey = resolveItemKey(stack.getItem());
        if (obj.item() != null && obj.item().equals(itemKey)) {
            return true;
        }
        if (!obj.items().isEmpty() && itemKey != null && obj.items().contains(itemKey)) {
            return true;
        }
        if (obj.itemTag() != null) {
            TagKey<Item> tag = ITEM_TAG_CACHE.getOrCompute(
                    obj.itemTag(), id -> TagKey.create(Registries.ITEM, id));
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
                ResourceLocation key = stack.isEmpty() ? null : resolveItemKey(stack.getItem());
                if (!entry.getValue().equals(key)) {
                    return false;
                }
            }
            return true;
        }
        if (obj.slot() != null) {
            if ("ANY_ARMOR".equalsIgnoreCase(obj.slot())) {
                for (EquipmentSlot slot : ARMOR_SLOTS) {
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
        ResourceLocation key = resolveEntityKey(type);
        if (obj.entity() != null && obj.entity().equals(key)) {
            return true;
        }
        if (!obj.entities().isEmpty() && key != null && obj.entities().contains(key)) {
            return true;
        }
        if (obj.entityTag() != null) {
            TagKey<EntityType<?>> tag = ENTITY_TAG_CACHE.getOrCompute(
                    obj.entityTag(), id -> TagKey.create(Registries.ENTITY_TYPE, id));
            return type.is(tag);
        }
        return false;
    }

    public static boolean matchesBlock(BlockState state, ServerPlayer player, ObjectiveDefinition obj) {
        if (obj.dimension() != null && !player.level().dimension().location().equals(obj.dimension())) {
            return false;
        }
        ResourceLocation key = resolveBlockKey(state.getBlock());
        if (obj.block() != null && obj.block().equals(key)) {
            return true;
        }
        if (obj.blockTag() != null) {
            TagKey<Block> tag = BLOCK_TAG_CACHE.getOrCompute(
                    obj.blockTag(), id -> TagKey.create(Registries.BLOCK, id));
            return state.is(tag);
        }
        return false;
    }

    public static void evaluateStateCandidates(
            QuestRegistrySnapshot snapshot, PlayerQuestData data,
            List<QuestObjectiveRef> candidates, QuestProgressionEngine.StateObjectiveEvaluator evaluator,
            ProgressDelta combined
    ) {
        OverwatchDiagnostics.recordQuestEvent(candidates.size());
        int evaluated = 0;
        for (QuestObjectiveRef ref : candidates) {
            QuestDefinition quest = ref.quest();
            if (!QuestProgressionEngine.canUpdateObjective(snapshot, data, quest)) {
                continue;
            }
            evaluated++;
            ObjectiveDefinition objective = ref.objective();
            long value = evaluator.evaluate(quest, objective);
            QuestProgressRecord record = data.getRecord(quest.id());
            long previous = record != null ? record.getObjectiveProgress(objective.id()) : 0L;
            if (value != previous) {
                QuestProgressionEngine.setObjectiveProgress(
                        snapshot, data, quest.id(), objective.id(), value, evaluator, combined);
            }
        }
        OverwatchDiagnostics.recordCandidateObjectives(evaluated);
    }

    private static boolean isSimpleItemCountObjective(ObjectiveDefinition obj) {
        return obj.item() != null
                && !obj.anyItem()
                && obj.minEnchantLevel() <= 0
                && obj.potion() == null
                && obj.items().isEmpty()
                && obj.itemTag() == null;
    }

    public static ResourceLocation resolveItemKey(Item item) {
        return ITEM_KEY_CACHE.getOrCompute(item, ITEM_KEY_LOADER);
    }

    public static ResourceLocation resolveEntityKey(EntityType<?> type) {
        return ENTITY_KEY_CACHE.getOrCompute(type, ENTITY_KEY_LOADER);
    }

    public static ResourceLocation resolveBlockKey(Block block) {
        return BLOCK_KEY_CACHE.getOrCompute(block, BLOCK_KEY_LOADER);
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
