/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.reward;

import com.soumyajitxd.stillwatchingcore.StillWatchingCore;
import net.minecraft.resources.ResourceLocation;

import java.util.Set;

/**
 * Canonical native reward type identifiers.
 */
public final class RewardType {
    public static final ResourceLocation ITEM = id("item");
    public static final ResourceLocation XP_POINTS = id("xp_points");
    public static final ResourceLocation XP_LEVELS = id("xp_levels");

    public static final Set<ResourceLocation> ALL_TYPES = Set.of(ITEM, XP_POINTS, XP_LEVELS);

    private RewardType() {}

    public static boolean isRegistered(ResourceLocation type) {
        return type != null && ALL_TYPES.contains(type);
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(StillWatchingCore.MODID, path);
    }
}
