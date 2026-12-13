/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.definition;

import com.soumyajitxd.stillwatchingcore.quest.objective.QuestObjectiveType;
import com.soumyajitxd.stillwatchingcore.quest.reward.RewardType;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Validates parsed chapter and quest definitions for structural integrity,
 * dependency acyclicity, objective/reward completeness, and layout quality.
 */
public final class QuestDefinitionValidator {
    private static final double MIN_NODE_DISTANCE = 1.0;

    @FunctionalInterface
    public interface RegistryLookup {
        boolean itemExists(ResourceLocation id);

        default boolean entityExists(ResourceLocation id) { return true; }

        default boolean blockExists(ResourceLocation id) { return true; }

        RegistryLookup PERMISSIVE = id -> true;
    }

    private QuestDefinitionValidator() {}

    public static ValidationResult validate(
            List<ChapterDefinition> chapters,
            List<QuestDefinition> quests,
            RegistryLookup registryLookup
    ) {
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        Set<ResourceLocation> chapterIds = new LinkedHashSet<>();
        for (ChapterDefinition ch : chapters) {
            if (!chapterIds.add(ch.id())) {
                errors.add("Duplicate chapter ID: " + ch.id());
            }
        }

        Map<ResourceLocation, QuestDefinition> questMap = new HashMap<>();
        for (QuestDefinition q : quests) {
            if (questMap.put(q.id(), q) != null) {
                errors.add("Duplicate quest ID: " + q.id());
                continue;
            }
            if (!chapterIds.contains(q.chapterId())) {
                errors.add("Quest " + q.id() + " references missing chapter " + q.chapterId());
            }

            Set<String> objIds = new HashSet<>();
            for (ObjectiveDefinition obj : q.objectives()) {
                if (!objIds.add(obj.id())) {
                    errors.add("Quest " + q.id() + " has duplicate objective ID: " + obj.id());
                }
                validateObjective(q.id(), obj, registryLookup, errors, warnings);
            }

            Set<String> rewardIds = new HashSet<>();
            for (RewardDefinition reward : q.rewards()) {
                if (!rewardIds.add(reward.id())) {
                    errors.add("Quest " + q.id() + " has duplicate reward ID: " + reward.id());
                }
                if (RewardType.ITEM.equals(reward.type()) && reward.itemId() != null
                        && !registryLookup.itemExists(reward.itemId())) {
                    warnings.add("Quest " + q.id() + " reward '" + reward.id()
                            + "' references missing item: " + reward.itemId());
                }
            }
        }

        // Validate dependency existence & self-dependencies
        for (QuestDefinition q : quests) {
            for (ResourceLocation depId : q.dependencies()) {
                if (depId.equals(q.id())) {
                    errors.add("Quest " + q.id() + " depends on itself");
                } else if (!questMap.containsKey(depId)) {
                    errors.add("Quest " + q.id() + " references missing dependency " + depId);
                }
            }
        }

        // Detect circular dependencies using 3-color DFS (0=unvisited, 1=visiting, 2=done)
        Map<ResourceLocation, Integer> color = new HashMap<>();
        List<ResourceLocation> stack = new ArrayList<>();
        for (QuestDefinition q : quests) {
            if (color.getOrDefault(q.id(), 0) == 0) {
                detectCycle(q.id(), questMap, color, stack, errors);
            }
        }

        // Layout overlap check per chapter
        Map<ResourceLocation, List<QuestDefinition>> byChapter = new HashMap<>();
        for (QuestDefinition q : quests) {
            byChapter.computeIfAbsent(q.chapterId(), ignored -> new ArrayList<>()).add(q);
        }
        for (var entry : byChapter.entrySet()) {
            List<String> overlaps = findLayoutOverlaps(entry.getValue(), MIN_NODE_DISTANCE);
            warnings.addAll(overlaps);
        }

        return new ValidationResult(List.copyOf(errors), List.copyOf(warnings));
    }

    public static List<String> findLayoutOverlaps(List<QuestDefinition> chapterQuests, double minDistance) {
        List<String> overlaps = new ArrayList<>();
        for (int i = 0; i < chapterQuests.size(); i++) {
            QuestDefinition a = chapterQuests.get(i);
            for (int j = i + 1; j < chapterQuests.size(); j++) {
                QuestDefinition b = chapterQuests.get(j);
                double dx = a.layout().x() - b.layout().x();
                double dy = a.layout().y() - b.layout().y();
                double dist = Math.hypot(dx, dy);
                double required = Math.max(minDistance, 0.45 * (a.layout().size() + b.layout().size()));
                if (dist < required) {
                    overlaps.add("Layout overlap in chapter " + a.chapterId() + ": "
                            + a.id() + " and " + b.id() + " (distance=" + String.format("%.2f", dist) + ")");
                }
            }
        }
        return overlaps;
    }

    private static void validateObjective(
            ResourceLocation questId,
            ObjectiveDefinition obj,
            RegistryLookup lookup,
            List<String> errors,
            List<String> warnings
    ) {
        ResourceLocation type = obj.type();
        if (QuestObjectiveType.INVENTORY_COUNT.equals(type) || QuestObjectiveType.CRAFT_ITEM.equals(type)) {
            if (obj.item() == null && obj.items().isEmpty() && obj.itemTag() == null && obj.minEnchantLevel() <= 0) {
                errors.add("Quest " + questId + " objective '" + obj.id()
                        + "' (" + type + ") requires item, items, item_tag, or min_enchant_level");
            }
            checkItemRef(questId, obj.id(), obj.item(), lookup, warnings);
            for (ResourceLocation item : obj.items()) {
                checkItemRef(questId, obj.id(), item, lookup, warnings);
            }
        } else if (QuestObjectiveType.SMELT_ITEM.equals(type)) {
            if (!obj.anyItem() && obj.item() == null && obj.items().isEmpty() && obj.itemTag() == null) {
                errors.add("Quest " + questId + " objective '" + obj.id()
                        + "' (smelt_item) requires any_item, item, items, or item_tag");
            }
        } else if (QuestObjectiveType.EQUIPMENT.equals(type)) {
            if (obj.equipmentSlots().isEmpty() && (obj.slot() == null || (obj.item() == null && obj.items().isEmpty() && obj.itemTag() == null))) {
                errors.add("Quest " + questId + " objective '" + obj.id()
                        + "' (equipment) requires equipment_slots or slot + item/items/item_tag");
            }
            for (ResourceLocation item : obj.equipmentSlots().values()) {
                checkItemRef(questId, obj.id(), item, lookup, warnings);
            }
            checkItemRef(questId, obj.id(), obj.item(), lookup, warnings);
        } else if (QuestObjectiveType.KILL_ENTITY.equals(type)) {
            if (!obj.hostilePolicy() && obj.entity() == null && obj.entities().isEmpty() && obj.entityTag() == null) {
                errors.add("Quest " + questId + " objective '" + obj.id()
                        + "' (kill_entity) requires hostile_policy, entity, entities, or entity_tag");
            }
            if (obj.entity() != null && !lookup.entityExists(obj.entity())) {
                warnings.add("Quest " + questId + " objective '" + obj.id()
                        + "' references missing entity: " + obj.entity());
            }
        } else if (QuestObjectiveType.VISIT_DIMENSION.equals(type)) {
            if (obj.dimension() == null) {
                errors.add("Quest " + questId + " objective '" + obj.id() + "' (visit_dimension) requires dimension");
            }
        } else if (QuestObjectiveType.ADVANCEMENT.equals(type)) {
            if (obj.advancement() == null) {
                errors.add("Quest " + questId + " objective '" + obj.id() + "' (advancement) requires advancement");
            }
        } else if (QuestObjectiveType.PLACE_BLOCK.equals(type) || QuestObjectiveType.BREAK_BLOCK.equals(type)) {
            if (obj.block() == null && obj.blockTag() == null) {
                errors.add("Quest " + questId + " objective '" + obj.id() + "' (" + type + ") requires block or block_tag");
            }
            if (obj.block() != null && !lookup.blockExists(obj.block())) {
                warnings.add("Quest " + questId + " objective '" + obj.id()
                        + "' references missing block: " + obj.block());
            }
        } else if (QuestObjectiveType.INTERACT_ACTION.equals(type)) {
            if (obj.action() == null || !Set.of("anvil_use", "villager_trade", "sleep_in_bed", "block_interact").contains(obj.action())) {
                errors.add("Quest " + questId + " objective '" + obj.id()
                        + "' (interact_action) has invalid action: " + obj.action());
            }
        }
    }

    private static void checkItemRef(
            ResourceLocation questId,
            String objId,
            ResourceLocation item,
            RegistryLookup lookup,
            List<String> warnings
    ) {
        if (item != null && !lookup.itemExists(item)) {
            warnings.add("Quest " + questId + " objective '" + objId + "' references missing item: " + item);
        }
    }

    private static void detectCycle(
            ResourceLocation current,
            Map<ResourceLocation, QuestDefinition> questMap,
            Map<ResourceLocation, Integer> color,
            List<ResourceLocation> stack,
            List<String> errors
    ) {
        color.put(current, 1);
        stack.add(current);
        QuestDefinition quest = questMap.get(current);
        if (quest != null) {
            for (ResourceLocation depId : quest.dependencies()) {
                int depColor = color.getOrDefault(depId, 0);
                if (depColor == 1) {
                    errors.add("Circular quest dependency detected involving " + current + " -> " + depId);
                } else if (depColor == 0 && questMap.containsKey(depId)) {
                    detectCycle(depId, questMap, color, stack, errors);
                }
            }
        }
        stack.remove(stack.size() - 1);
        color.put(current, 2);
    }

    public record ValidationResult(List<String> errors, List<String> warnings) {
        public boolean isValid() {
            return errors.isEmpty();
        }
    }
}
