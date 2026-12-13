/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest;

import java.util.List;

/**
 * Canonical FTB Quests custom-task tags and target counts managed by Still Watching Core.
 */
public final class QuestObjectiveId {
    public static final String TIMBER_PROTOCOL = "stillwatchingcore:timber_protocol";
    public static final long TIMBER_PROTOCOL_TARGET = 16L;

    public static final String HOSTILE_CONTACT = "stillwatchingcore:hostile_contact";
    public static final long HOSTILE_CONTACT_TARGET = 5L;

    public static final String IRON_ARMOR_CHECK = "stillwatchingcore:iron_armor_check";
    public static final long IRON_ARMOR_CHECK_TARGET = 1L;

    public static final List<String> ALL_OBJECTIVES = List.of(
            TIMBER_PROTOCOL,
            HOSTILE_CONTACT,
            IRON_ARMOR_CHECK
    );

    private QuestObjectiveId() {}
}
