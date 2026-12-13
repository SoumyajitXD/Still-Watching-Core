/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.definition;

import java.util.Locale;

/**
 * Visual node classification for quest graph rendering.
 */
public enum QuestNodeStyle {
    STANDARD,
    OPTIONAL,
    MILESTONE,
    BOSS,
    HIDDEN,
    FINALE;

    public static QuestNodeStyle parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return STANDARD;
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "standard", "circle", "square" -> STANDARD;
            case "optional", "rsquare" -> OPTIONAL;
            case "milestone", "diamond", "hexagon" -> MILESTONE;
            case "boss", "octagon" -> BOSS;
            case "hidden" -> HIDDEN;
            case "finale" -> FINALE;
            default -> throw new IllegalArgumentException("Unknown node style: " + raw);
        };
    }
}
