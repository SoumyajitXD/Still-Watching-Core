/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.objective;

import com.soumyajitxd.stillwatchingcore.StillWatchingCore;
import net.minecraft.resources.ResourceLocation;

import java.util.Set;

/**
 * Canonical native objective type identifiers and classification helpers.
 */
public final class QuestObjectiveType {
    public static final ResourceLocation INVENTORY_COUNT = id("inventory_count");
    public static final ResourceLocation EQUIPMENT = id("equipment");
    public static final ResourceLocation KILL_ENTITY = id("kill_entity");
    public static final ResourceLocation CRAFT_ITEM = id("craft_item");
    public static final ResourceLocation SMELT_ITEM = id("smelt_item");
    public static final ResourceLocation VISIT_DIMENSION = id("visit_dimension");
    public static final ResourceLocation ADVANCEMENT = id("advancement");
    public static final ResourceLocation PLACE_BLOCK = id("place_block");
    public static final ResourceLocation BREAK_BLOCK = id("break_block");
    public static final ResourceLocation INTERACT_ACTION = id("interact_action");
    public static final ResourceLocation SURVIVE = id("survive");

    public static final Set<ResourceLocation> ALL_TYPES = Set.of(
            INVENTORY_COUNT,
            EQUIPMENT,
            KILL_ENTITY,
            CRAFT_ITEM,
            SMELT_ITEM,
            VISIT_DIMENSION,
            ADVANCEMENT,
            PLACE_BLOCK,
            BREAK_BLOCK,
            INTERACT_ACTION,
            SURVIVE
    );

    private QuestObjectiveType() {}

    public static boolean isRegistered(ResourceLocation type) {
        return type != null && ALL_TYPES.contains(type);
    }

    /**
     * Returns whether an objective represents current player state rather than purely historical events.
     * State-based objectives are re-evaluated upon login, respawn, and prerequisite unlock.
     */
    public static boolean isStateEvaluated(ResourceLocation type) {
        return INVENTORY_COUNT.equals(type)
                || EQUIPMENT.equals(type)
                || VISIT_DIMENSION.equals(type)
                || ADVANCEMENT.equals(type);
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(StillWatchingCore.MODID, path);
    }
}
