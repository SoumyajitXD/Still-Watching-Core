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
    // Unstarted objectives and unclaimed rewards need no per-record containers.
    private Map<String, Long> objectiveProgress;
    private Set<String> claimedRewardIds;
    private boolean completed;
    private long completedAtEpochMs;

    public boolean hasObjectiveEntries() {
        return objectiveProgress != null && !objectiveProgress.isEmpty();
    }

    public boolean hasRewardEntries() {
        return claimedRewardIds != null && !claimedRewardIds.isEmpty();
    }

    public Map<String, Long> getObjectiveProgressView() {
        if (objectiveProgress == null) objectiveProgress = new LinkedHashMap<>(4);
        return Collections.unmodifiableMap(objectiveProgress);
    }

    public long getObjectiveProgress(String objectiveId) {
        return objectiveProgress == null ? 0L : objectiveProgress.getOrDefault(objectiveId, 0L);
    }

    public boolean setObjectiveProgress(String objectiveId, long value) {
        long clamped = Math.max(0L, value);
        long prev = getObjectiveProgress(objectiveId);
        if (prev == clamped) {
            return false;
        }
        if (objectiveProgress == null) objectiveProgress = new LinkedHashMap<>(4);
        objectiveProgress.put(objectiveId, clamped);
        return true;
    }

    public boolean removeObjectiveProgress(String objectiveId) {
        return objectiveProgress != null && objectiveProgress.remove(objectiveId) != null;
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
        if (claimedRewardIds == null) claimedRewardIds = new LinkedHashSet<>(4);
        return Collections.unmodifiableSet(claimedRewardIds);
    }

    public boolean isRewardClaimed(String rewardId) {
        return claimedRewardIds != null && claimedRewardIds.contains(rewardId);
    }

    public boolean markRewardClaimed(String rewardId) {
        if (claimedRewardIds == null) claimedRewardIds = new LinkedHashSet<>(4);
        return claimedRewardIds.add(rewardId);
    }
}
