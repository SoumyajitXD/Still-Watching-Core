/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.progression;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Incremental mutation summary produced by {@link QuestProgressionEngine}.
 */
public final class ProgressDelta {
    public record ObjectiveUpdate(ResourceLocation questId, String objectiveId, long progress) {}

    private final List<ObjectiveUpdate> objectiveUpdates = new ArrayList<>();
    private final Set<ResourceLocation> newlyUnlockedQuests = new LinkedHashSet<>();
    private final Set<ResourceLocation> newlyCompletedQuests = new LinkedHashSet<>();
    private final Set<ResourceLocation> newlyCompletedChapters = new LinkedHashSet<>();
    private boolean dirty;

    public void recordObjectiveUpdate(ResourceLocation questId, String objectiveId, long progress) {
        objectiveUpdates.add(new ObjectiveUpdate(questId, objectiveId, progress));
        dirty = true;
    }

    public void recordQuestUnlocked(ResourceLocation questId) {
        newlyUnlockedQuests.add(questId);
    }

    public void recordQuestCompleted(ResourceLocation questId) {
        newlyCompletedQuests.add(questId);
        dirty = true;
    }

    public void recordChapterCompleted(ResourceLocation chapterId) {
        newlyCompletedChapters.add(chapterId);
    }

    public boolean isDirty() {
        return dirty;
    }

    public List<ObjectiveUpdate> getObjectiveUpdates() {
        return objectiveUpdates;
    }

    public Set<ResourceLocation> getNewlyUnlockedQuests() {
        return newlyUnlockedQuests;
    }

    public Set<ResourceLocation> getNewlyCompletedQuests() {
        return newlyCompletedQuests;
    }

    public Set<ResourceLocation> getNewlyCompletedChapters() {
        return newlyCompletedChapters;
    }
}
