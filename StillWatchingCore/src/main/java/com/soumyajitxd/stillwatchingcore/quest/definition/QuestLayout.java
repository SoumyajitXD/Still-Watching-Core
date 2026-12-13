/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.definition;

import java.util.Objects;

/**
 * Immutable 2D graph placement and visual style metadata for a quest node.
 */
public record QuestLayout(double x, double y, double size, QuestNodeStyle style) {
    public QuestLayout {
        if (!Double.isFinite(x) || !Double.isFinite(y)) {
            throw new IllegalArgumentException("Quest layout coordinates must be finite");
        }
        if (!Double.isFinite(size) || size < 0.5 || size > 3.0) {
            throw new IllegalArgumentException("Quest layout size must be in [0.5, 3.0], got " + size);
        }
        Objects.requireNonNull(style, "style");
    }
}
