/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.definition;

/**
 * Indexed reference pairing a quest with one of its objectives.
 */
public record QuestObjectiveRef(QuestDefinition quest, ObjectiveDefinition objective) {}
