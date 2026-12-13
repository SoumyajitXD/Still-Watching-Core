/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.compat.integrations;

import com.soumyajitxd.stillwatchingcore.compat.CompatSide;
import com.soumyajitxd.stillwatchingcore.compat.CompatibilityDecision;
import com.soumyajitxd.stillwatchingcore.compat.CompatibilityModule;
import com.soumyajitxd.stillwatchingcore.compat.ModEnvironment;
import com.soumyajitxd.stillwatchingcore.config.StillWatchingConfig;

import java.util.ArrayList;
import java.util.List;

/**
 * Client-side HUD compatibility module that detects minimap, menu, and recipe-viewer mods
 * to coordinate safe notification positioning.
 */
public final class HudCompatModule implements CompatibilityModule {
    public static final String ID = "hud_positioning";

    private static volatile boolean xaeroMinimapDetected = false;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "HUD & Overlay Coordination";
    }

    @Override
    public CompatSide side() {
        return CompatSide.CLIENT;
    }

    @Override
    public CompatibilityDecision evaluate(ModEnvironment env) {
        if (!StillWatchingConfig.compatHudCoordinationEnabled) {
            return CompatibilityDecision.inactive(id(), displayName(), side(),
                    CompatibilityDecision.Status.DISABLED_BY_CONFIG,
                    "Disabled by configuration.", "");
        }

        List<String> present = new ArrayList<>();
        boolean xaero = env.isModLoaded("xaerominimap");
        if (xaero) present.add("xaerominimap");
        if (env.isModLoaded("xaeroworldmap")) present.add("xaeroworldmap");
        if (env.isModLoaded("fancymenu")) present.add("fancymenu");
        if (env.isModLoaded("jei")) present.add("jei");

        if (present.isEmpty()) {
            return CompatibilityDecision.inactive(id(), displayName(), side(),
                    CompatibilityDecision.Status.DISABLED_MISSING_MOD,
                    "No tracked HUD/UI mods detected.", "");
        }

        return CompatibilityDecision.active(
                id(),
                displayName(),
                side(),
                xaero ? "Xaero's Minimap detected; top-left HUD conflict avoidance active."
                        : "UI coordination active for detected client overlays.",
                String.join(", ", present)
        );
    }

    @Override
    public void onActivate(ModEnvironment env) {
        xaeroMinimapDetected = env.isModLoaded("xaerominimap");
    }

    public static boolean isXaeroMinimapDetected() {
        return xaeroMinimapDetected;
    }
}
