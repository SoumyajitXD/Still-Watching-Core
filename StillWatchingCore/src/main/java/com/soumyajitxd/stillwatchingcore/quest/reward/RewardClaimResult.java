/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.reward;

/**
 * Result status of a server-authoritative reward claim attempt.
 */
public enum RewardClaimResult {
    SUCCESS,
    PARTIAL_SUCCESS,
    INSUFFICIENT_INVENTORY_SPACE,
    ALREADY_CLAIMED,
    QUEST_NOT_COMPLETED,
    QUEST_NOT_FOUND,
    REWARD_NOT_FOUND,
    DISABLED,
    INVALID_REQUEST
}
