/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.progression;

/**
 * Explicit lifecycle state of a quest for a given player.
 */
public enum QuestState {
    LOCKED,
    AVAILABLE,
    IN_PROGRESS,
    COMPLETED,
    CLAIMED;

    public boolean isCompletedOrClaimed() {
        return this == COMPLETED || this == CLAIMED;
    }

    public boolean isUnlocked() {
        return this != LOCKED;
    }
}
