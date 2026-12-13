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
 * Tracks installed world-generation and structure mods and surfaces known non-fatal
 * dimension/height-range advisories without altering worldgen distributions.
 */
public final class WorldGenCompatModule implements CompatibilityModule {
    public static final String ID = "worldgen_advisory";

    private static final List<String> TRACKED_WORLDGEN_MODS = List.of(
            "terralith",
            "incendium",
            "nullscape",
            "explorify",
            "t_and_t",
            "valhelsia_structures",
            "realmrpg_skeletons"
    );

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "Worldgen & Structure Advisory";
    }

    @Override
    public CompatSide side() {
        return CompatSide.COMMON;
    }

    @Override
    public CompatibilityDecision evaluate(ModEnvironment env) {
        if (!StillWatchingConfig.compatWorldgenAdvisoryEnabled) {
            return CompatibilityDecision.inactive(id(), displayName(), side(),
                    CompatibilityDecision.Status.DISABLED_BY_CONFIG,
                    "Disabled by configuration.", "");
        }

        List<String> present = new ArrayList<>();
        for (String modId : TRACKED_WORLDGEN_MODS) {
            if (env.isModLoaded(modId)) {
                present.add(modId);
            }
        }

        if (present.isEmpty()) {
            return CompatibilityDecision.inactive(id(), displayName(), side(),
                    CompatibilityDecision.Status.DISABLED_MISSING_MOD,
                    "No tracked worldgen/structure mods detected.", "");
        }

        String advisory = env.isModLoaded("realmrpg_skeletons")
                ? " (Note: realmrpg_skeletons:deep_underground_chambers logs benign empty height range in Nether/End)"
                : "";
        return CompatibilityDecision.active(
                id(),
                displayName(),
                side(),
                "Tracking " + present.size() + " worldgen/structure mods without mutating generation." + advisory,
                String.join(", ", present)
        );
    }
}
