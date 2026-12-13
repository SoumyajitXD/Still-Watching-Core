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
 * Enforces strict rendering and adaptive-optimization ownership boundaries when Compilium,
 * Embeddium, Oculus, EMF, and ETF are present on the client.
 */
public final class CompiliumCompatModule implements CompatibilityModule {
    public static final String ID = "compilium_rendering_boundary";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "Compilium & Rendering Boundary";
    }

    @Override
    public CompatSide side() {
        return CompatSide.CLIENT;
    }

    @Override
    public CompatibilityDecision evaluate(ModEnvironment env) {
        if (!StillWatchingConfig.compatCompiliumBoundaryEnabled) {
            return CompatibilityDecision.inactive(id(), displayName(), side(),
                    CompatibilityDecision.Status.DISABLED_BY_CONFIG,
                    "Disabled by configuration.", "");
        }
        if (!env.isModLoaded("compilium")) {
            return CompatibilityDecision.inactive(id(), displayName(), side(),
                    CompatibilityDecision.Status.DISABLED_MISSING_MOD,
                    "Compilium is not installed; standalone client mode active.", "");
        }

        String compiliumVer = env.getModVersion("compilium").orElse("unknown");
        if (!ModEnvironment.isVersionAtLeast(compiliumVer, 1, 0)) {
            return CompatibilityDecision.inactive(id(), displayName(), side(),
                    CompatibilityDecision.Status.DISABLED_UNSUPPORTED_VERSION,
                    "Unsupported Compilium version: " + compiliumVer, "compilium=" + compiliumVer);
        }

        List<String> notes = new ArrayList<>();
        notes.add("compilium=" + compiliumVer);
        if (env.isModLoaded("embeddium")) {
            notes.add("embeddium=" + env.getModVersion("embeddium").orElse("?"));
        }
        if (env.isModLoaded("oculus")) {
            notes.add("oculus=" + env.getModVersion("oculus").orElse("?") + "(shader-guard)");
        }
        if (env.isModLoaded("entity_model_features")) {
            notes.add("emf=" + env.getModVersion("entity_model_features").orElse("?"));
        }
        if (env.isModLoaded("entity_texture_features")) {
            notes.add("etf=" + env.getModVersion("entity_texture_features").orElse("?") + "(embeddium-taint-expected)");
        }

        return CompatibilityDecision.active(
                id(),
                displayName(),
                side(),
                "Compilium owns adaptive FPS, entity/block-entity distance, and particle budgets; Core defers rendering optimization.",
                String.join(", ", notes)
        );
    }
}
