/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.compat;

import com.soumyajitxd.stillwatchingcore.StillWatchingCore;
import com.soumyajitxd.stillwatchingcore.compat.integrations.CompiliumCompatModule;
import com.soumyajitxd.stillwatchingcore.compat.integrations.HorrorModCompatModule;
import com.soumyajitxd.stillwatchingcore.compat.integrations.HudCompatModule;
import com.soumyajitxd.stillwatchingcore.compat.integrations.QuietArrivalCompatModule;
import com.soumyajitxd.stillwatchingcore.compat.integrations.WorldGenCompatModule;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Central coordinator for Still Watching Core's modpack compatibility modules.
 * Evaluates all modules deterministically without eagerly loading optional mod classes.
 */
public final class CompatibilityManager {
    private static final AtomicReference<CompatibilityReport> REPORT =
            new AtomicReference<>(new CompatibilityReport(List.of()));

    private CompatibilityManager() {}

    public static List<CompatibilityModule> defaultModules() {
        return List.of(
                new CompiliumCompatModule(),
                new HorrorModCompatModule(),
                new WorldGenCompatModule(),
                new HudCompatModule(),
                new QuietArrivalCompatModule()
        );
    }

    public static CompatibilityReport initializeLive() {
        CompatibilityReport report = evaluate(ModEnvironment.live(), defaultModules());
        REPORT.set(report);
        for (CompatibilityDecision decision : report.decisions()) {
            StillWatchingCore.LOGGER.info("[Compat] {} ({}) -> {}: {} [{}]",
                    decision.displayName(),
                    decision.moduleId(),
                    decision.status(),
                    decision.reason(),
                    decision.detectedDetails());
        }
        return report;
    }

    public static CompatibilityReport evaluate(ModEnvironment env, List<CompatibilityModule> modules) {
        List<CompatibilityDecision> decisions = new ArrayList<>(modules.size());
        for (CompatibilityModule module : modules) {
            CompatibilityDecision decision;
            if (!env.supportsSide(module.side())) {
                decision = CompatibilityDecision.inactive(
                        module.id(),
                        module.displayName(),
                        module.side(),
                        CompatibilityDecision.Status.DISABLED_WRONG_SIDE,
                        "Module requires " + module.side() + " side.",
                        ""
                );
            } else {
                decision = module.evaluate(env);
                if (decision.isActive()) {
                    module.onActivate(env);
                }
            }
            decisions.add(decision);
        }
        return new CompatibilityReport(decisions);
    }

    public static CompatibilityReport getReport() {
        return REPORT.get();
    }

    public static boolean isActive(String moduleId) {
        return REPORT.get().isActive(moduleId);
    }
}
