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

    private List<ObjectiveUpdate> objectiveUpdates;
    private Set<ResourceLocation> newlyUnlockedQuests;
    private Set<ResourceLocation> newlyCompletedQuests;
    private Set<ResourceLocation> newlyCompletedChapters;
    private boolean dirty;

    public void recordObjectiveUpdate(ResourceLocation questId, String objectiveId, long progress) {
        if (objectiveUpdates == null) objectiveUpdates = new ArrayList<>(1);
        objectiveUpdates.add(new ObjectiveUpdate(questId, objectiveId, progress));
        dirty = true;
    }

    public void recordQuestUnlocked(ResourceLocation questId) {
        if (newlyUnlockedQuests == null) newlyUnlockedQuests = new LinkedHashSet<>();
        newlyUnlockedQuests.add(questId);
    }

    public void recordQuestCompleted(ResourceLocation questId) {
        if (newlyCompletedQuests == null) newlyCompletedQuests = new LinkedHashSet<>();
        newlyCompletedQuests.add(questId);
        dirty = true;
    }

    public void recordChapterCompleted(ResourceLocation chapterId) {
        if (newlyCompletedChapters == null) newlyCompletedChapters = new LinkedHashSet<>();
        newlyCompletedChapters.add(chapterId);
    }

    public boolean isDirty() {
        return dirty;
    }

    public List<ObjectiveUpdate> getObjectiveUpdates() {
        return objectiveUpdates == null ? List.of() : objectiveUpdates;
    }

    public Set<ResourceLocation> getNewlyUnlockedQuests() {
        return newlyUnlockedQuests == null ? Set.of() : newlyUnlockedQuests;
    }

    public Set<ResourceLocation> getNewlyCompletedQuests() {
        return newlyCompletedQuests == null ? Set.of() : newlyCompletedQuests;
    }

    public Set<ResourceLocation> getNewlyCompletedChapters() {
        return newlyCompletedChapters == null ? Set.of() : newlyCompletedChapters;
    }
}
