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
 * Client-side Overwatch module coordinating Quiet Arrival startup announcement suppression
 * while preserving essential accessibility warnings and Simple Voice Chat controls.
 */
public final class QuietArrivalCompatModule implements CompatibilityModule {
    public static final String ID = "quiet_arrival";
    private static final List<String> TARGET_ANNOUNCEMENT_MODS = List.of(
            "man",
            "securitycraft",
            "voicechat",
            "anomaly_rephased"
    );

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "Quiet Arrival Startup Filter";
    }

    @Override
    public CompatSide side() {
        return CompatSide.CLIENT;
    }

    @Override
    public CompatibilityDecision evaluate(ModEnvironment env) {
        if (!StillWatchingConfig.quietArrivalEnabled) {
            return CompatibilityDecision.inactive(id(), displayName(), side(),
                    CompatibilityDecision.Status.DISABLED_BY_CONFIG,
                    "Disabled by configuration (standalone pass-through active).", "");
        }

        List<String> present = new ArrayList<>();
        for (String modId : TARGET_ANNOUNCEMENT_MODS) {
            if (env.isModLoaded(modId)) {
                present.add(modId);
            }
        }
        if (present.isEmpty()) {
            return CompatibilityDecision.inactive(id(), displayName(), side(),
                    CompatibilityDecision.Status.DISABLED_MISSING_MOD,
                    "No known startup-spam mods detected; no filtering needed.", "");
        }
        if (!StillWatchingConfig.isQuietArrivalActive(env)) {
            return CompatibilityDecision.inactive(id(), displayName(), side(),
                    CompatibilityDecision.Status.DISABLED_BY_CONFIG,
                    "Standalone pass-through active (Still Watching Next ecosystem not detected; set quietArrivalPackScoped = false to enable globally).",
                    String.join(", ", present));
        }

        return CompatibilityDecision.active(
                id(),
                displayName(),
                side(),
                "Active (" + StillWatchingConfig.startupAnnouncementWindowSeconds
                        + "s world-join window; preserving voice setup, chat, and safety notices).",
                String.join(", ", present)
        );
    }
}
