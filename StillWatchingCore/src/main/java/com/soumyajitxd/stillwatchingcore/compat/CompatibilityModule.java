/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.compat;

/**
 * Contract for an optional, version-aware compatibility module in Still Watching Core.
 */
public interface CompatibilityModule {
    String id();

    String displayName();

    CompatSide side();

    CompatibilityDecision evaluate(ModEnvironment environment);

    default void onActivate(ModEnvironment environment) {
        // Optional hook when the module transitions to ACTIVE.
    }
}
