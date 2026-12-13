/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.definition;

import com.soumyajitxd.stillwatchingcore.quest.reward.RewardType;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Objects;

/**
 * Immutable server-authoritative quest reward definition.
 */
public record RewardDefinition(
        String id,
        ResourceLocation type,
        @Nullable ResourceLocation itemId,
        int count,
        int amount
) {
    public RewardDefinition {
        if (id == null || id.isBlank() || id.length() > 64) {
            throw new IllegalArgumentException("Reward id must be 1..64 characters");
        }
        Objects.requireNonNull(type, "type");
        if (!RewardType.isRegistered(type)) {
            throw new IllegalArgumentException("Unsupported reward type: " + type);
        }
        if (RewardType.ITEM.equals(type)) {
            if (itemId == null) {
                throw new IllegalArgumentException("Item reward requires itemId");
            }
            if (count < 1 || count > 64) {
                throw new IllegalArgumentException("Item reward count must be in [1, 64], got " + count);
            }
        } else {
            if (amount < 1 || amount > 100_000) {
                throw new IllegalArgumentException("XP reward amount must be in [1, 100000], got " + amount);
            }
        }
    }

    public static RewardDefinition item(String id, ResourceLocation itemId, int count) {
        return new RewardDefinition(id, RewardType.ITEM, itemId, count, 0);
    }

    public static RewardDefinition xpPoints(String id, int amount) {
        return new RewardDefinition(id, RewardType.XP_POINTS, null, 0, amount);
    }

    public static RewardDefinition xpLevels(String id, int amount) {
        return new RewardDefinition(id, RewardType.XP_LEVELS, null, 0, amount);
    }
}
