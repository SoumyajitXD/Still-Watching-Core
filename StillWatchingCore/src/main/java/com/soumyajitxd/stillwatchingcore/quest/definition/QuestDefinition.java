/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.definition;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Objects;

/**
 * Immutable quest definition loaded from validated JSON resources.
 */
public record QuestDefinition(
        ResourceLocation id,
        ResourceLocation chapterId,
        String title,
        String subtitle,
        String description,
        QuestIcon icon,
        List<ResourceLocation> dependencies,
        DependencyMode dependencyMode,
        List<ObjectiveDefinition> objectives,
        List<RewardDefinition> rewards,
        QuestLayout layout,
        boolean optional,
        boolean hidden,
        boolean majorMilestone,
        @Nullable String legacyId
) {
    public QuestDefinition {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(chapterId, "chapterId");
        if (title == null || title.isBlank() || title.length() > 128) {
            throw new IllegalArgumentException("Quest title must be 1..128 characters");
        }
        subtitle = subtitle == null ? "" : subtitle;
        description = description == null ? "" : description;
        Objects.requireNonNull(icon, "icon");
        dependencies = dependencies == null ? List.of() : List.copyOf(dependencies);
        dependencyMode = dependencyMode == null ? DependencyMode.ALL : dependencyMode;
        if (objectives == null || objectives.isEmpty()) {
            throw new IllegalArgumentException("Quest " + id + " must declare at least one objective");
        }
        objectives = List.copyOf(objectives);
        rewards = rewards == null ? List.of() : List.copyOf(rewards);
        Objects.requireNonNull(layout, "layout");
    }

    @Nullable
    public ObjectiveDefinition findObjective(String objectiveId) {
        for (ObjectiveDefinition obj : objectives) {
            if (obj.id().equals(objectiveId)) {
                return obj;
            }
        }
        return null;
    }

    @Nullable
    public RewardDefinition findReward(String rewardId) {
        for (RewardDefinition reward : rewards) {
            if (reward.id().equals(rewardId)) {
                return reward;
            }
        }
        return null;
    }
}
