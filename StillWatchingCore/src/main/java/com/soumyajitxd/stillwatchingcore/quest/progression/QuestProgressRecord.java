/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.progression;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Mutable per-quest progress record owned by a player's {@link PlayerQuestData}.
 */
public final class QuestProgressRecord {
    private final Map<String, Long> objectiveProgress = new LinkedHashMap<>();
    private final Set<String> claimedRewardIds = new LinkedHashSet<>();
    private boolean completed;
    private long completedAtEpochMs;

    public Map<String, Long> getObjectiveProgressView() {
        return Collections.unmodifiableMap(objectiveProgress);
    }

    public long getObjectiveProgress(String objectiveId) {
        return objectiveProgress.getOrDefault(objectiveId, 0L);
    }

    public boolean setObjectiveProgress(String objectiveId, long value) {
        long clamped = Math.max(0L, value);
        long prev = objectiveProgress.getOrDefault(objectiveId, 0L);
        if (prev == clamped) {
            return false;
        }
        objectiveProgress.put(objectiveId, clamped);
        return true;
    }

    public boolean isCompleted() {
        return completed;
    }

    public boolean markCompleted(long epochMs) {
        if (this.completed) {
            return false;
        }
        this.completed = true;
        this.completedAtEpochMs = epochMs;
        return true;
    }

    public long getCompletedAtEpochMs() {
        return completedAtEpochMs;
    }

    public void setCompletedRaw(boolean completed, long completedAtEpochMs) {
        this.completed = completed;
        this.completedAtEpochMs = completedAtEpochMs;
    }

    public Set<String> getClaimedRewardIdsView() {
        return Collections.unmodifiableSet(claimedRewardIds);
    }

    public boolean isRewardClaimed(String rewardId) {
        return claimedRewardIds.contains(rewardId);
    }

    public boolean markRewardClaimed(String rewardId) {
        return claimedRewardIds.add(rewardId);
    }
}
