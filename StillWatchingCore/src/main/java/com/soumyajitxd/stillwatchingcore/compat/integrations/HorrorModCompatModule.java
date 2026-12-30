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
 * Discovers installed Still Watching horror ecosystem mods without requiring any of them
 * for standalone Still Watching Core operation.
 */
public final class HorrorModCompatModule implements CompatibilityModule {
    public static final String ID = "horror_ecosystem";

    private static final List<String> TRACKED_HORROR_MODS = List.of(
            "man",
            "the_knocker",
            "cave_dweller",
            "midnightlurker",
            "the_one_who_watches",
            "siren_head",
            "goat_man",
            "apollyon",
            "anomaly_rephased",
            "eyesinthedarkness",
            "watching"
    );

    public static List<String> getTrackedHorrorMods() {
        return TRACKED_HORROR_MODS;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "Horror Ecosystem Discovery";
    }

    @Override
    public CompatSide side() {
        return CompatSide.COMMON;
    }

    @Override
    public CompatibilityDecision evaluate(ModEnvironment env) {
        if (!StillWatchingConfig.compatHorrorEcosystemEnabled) {
            return CompatibilityDecision.inactive(id(), displayName(), side(),
                    CompatibilityDecision.Status.DISABLED_BY_CONFIG,
                    "Disabled by configuration.", "");
        }

        List<String> present = new ArrayList<>();
        for (String modId : TRACKED_HORROR_MODS) {
            if (env.isModLoaded(modId)) {
                present.add(modId + "=" + env.getModVersion(modId).orElse("?"));
            }
        }

        if (present.isEmpty()) {
            return CompatibilityDecision.inactive(id(), displayName(), side(),
                    CompatibilityDecision.Status.DISABLED_MISSING_MOD,
                    "No tracked Still Watching horror mods detected; standalone mode active.", "");
        }

        return CompatibilityDecision.active(
                id(),
                displayName(),
                side(),
                "Detected " + present.size() + " horror mods; hostile-mob policy cache and quest detectors active.",
                String.join(", ", present)
        );
    }
}
