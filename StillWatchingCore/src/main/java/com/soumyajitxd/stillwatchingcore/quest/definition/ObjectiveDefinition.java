/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.definition;

import com.soumyajitxd.stillwatchingcore.quest.objective.QuestObjectiveType;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable definition of a single verifiable quest objective.
 */
public record ObjectiveDefinition(
        String id,
        ResourceLocation type,
        long target,
        boolean consume,
        String label,
        @Nullable ResourceLocation item,
        List<ResourceLocation> items,
        @Nullable ResourceLocation itemTag,
        @Nullable ResourceLocation potion,
        int minEnchantLevel,
        @Nullable ResourceLocation entity,
        List<ResourceLocation> entities,
        @Nullable ResourceLocation entityTag,
        boolean hostilePolicy,
        boolean nightOnly,
        @Nullable ResourceLocation dimension,
        @Nullable ResourceLocation block,
        @Nullable ResourceLocation blockTag,
        @Nullable ResourceLocation advancement,
        @Nullable String slot,
        Map<String, ResourceLocation> equipmentSlots,
        @Nullable String action,
        boolean anyItem
) {
    public ObjectiveDefinition {
        if (id == null || id.isBlank() || id.length() > 64) {
            throw new IllegalArgumentException("Objective id must be 1..64 characters");
        }
        Objects.requireNonNull(type, "type");
        if (!QuestObjectiveType.isRegistered(type)) {
            throw new IllegalArgumentException("Unsupported objective type: " + type);
        }
        if (target < 1L || target > 1_000_000L) {
            throw new IllegalArgumentException("Objective target out of bounds [1, 1000000]: " + target);
        }
        label = label == null ? "" : label;
        items = items == null ? List.of() : List.copyOf(items);
        entities = entities == null ? List.of() : List.copyOf(entities);
        equipmentSlots = equipmentSlots == null ? Map.of() : Map.copyOf(equipmentSlots);
        if (minEnchantLevel < 0 || minEnchantLevel > 10) {
            throw new IllegalArgumentException("minEnchantLevel out of bounds: " + minEnchantLevel);
        }
    }

    public boolean isStateBased() {
        return QuestObjectiveType.isStateEvaluated(type);
    }
}
