/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.definition;

import java.util.Locale;

/**
 * Controls how a quest's prerequisite dependencies are evaluated.
 */
public enum DependencyMode {
    ALL,
    ANY;

    public static DependencyMode parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return ALL;
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "all" -> ALL;
            case "any" -> ANY;
            default -> throw new IllegalArgumentException("Unknown dependency_mode: " + raw);
        };
    }
}
