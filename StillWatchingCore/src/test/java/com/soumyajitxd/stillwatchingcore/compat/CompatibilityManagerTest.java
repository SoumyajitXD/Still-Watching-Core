/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.compat;

import com.soumyajitxd.stillwatchingcore.compat.integrations.CompiliumCompatModule;
import com.soumyajitxd.stillwatchingcore.compat.integrations.HorrorModCompatModule;
import com.soumyajitxd.stillwatchingcore.compat.integrations.HudCompatModule;
import com.soumyajitxd.stillwatchingcore.compat.integrations.QuietArrivalCompatModule;
import com.soumyajitxd.stillwatchingcore.compat.integrations.WorldGenCompatModule;
import com.soumyajitxd.stillwatchingcore.config.StillWatchingConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class CompatibilityManagerTest {

    @AfterEach
    void restoreConfigFlags() {
        StillWatchingConfig.compatCompiliumBoundaryEnabled = true;
        StillWatchingConfig.compatHorrorEcosystemEnabled = true;
        StillWatchingConfig.compatWorldgenAdvisoryEnabled = true;
        StillWatchingConfig.compatHudCoordinationEnabled = true;
        StillWatchingConfig.quietArrivalEnabled = true;
        StillWatchingConfig.quietArrivalPackScoped = true;
    }

    @Test
    void fullPackClientActivatesAllModules() {
        ModEnvironment env = fakeEnv(true, Map.of(
                "compilium", "1.0.0",
                "embeddium", "0.3.31",
                "oculus", "1.8.0",
                "entity_texture_features", "7.2.9",
                "man", "1.4",
                "terralith", "2.5.4",
                "xaerominimap", "26.6.0"
        ));

        CompatibilityReport report = CompatibilityManager.evaluate(env, CompatibilityManager.defaultModules());
        assertEquals(5, report.activeCount());
        assertTrue(report.isActive(CompiliumCompatModule.ID));
        assertTrue(report.isActive(HorrorModCompatModule.ID));
        assertTrue(report.isActive(WorldGenCompatModule.ID));
        assertTrue(report.isActive(HudCompatModule.ID));
        assertTrue(report.isActive(QuietArrivalCompatModule.ID));
    }

    @Test
    void dedicatedServerSkipsClientOnlyModules() {
        ModEnvironment env = fakeEnv(false, Map.of(
                "compilium", "1.0.0",
                "xaerominimap", "26.6.0",
                "the_knocker", "1.5.2",
                "terralith", "2.5.4"
        ));

        CompatibilityReport report = CompatibilityManager.evaluate(env, CompatibilityManager.defaultModules());
        assertEquals(CompatibilityDecision.Status.DISABLED_WRONG_SIDE,
                report.get(CompiliumCompatModule.ID).status());
        assertEquals(CompatibilityDecision.Status.DISABLED_WRONG_SIDE,
                report.get(HudCompatModule.ID).status());
        assertEquals(CompatibilityDecision.Status.DISABLED_WRONG_SIDE,
                report.get(QuietArrivalCompatModule.ID).status());
        assertTrue(report.isActive(HorrorModCompatModule.ID));
        assertTrue(report.isActive(WorldGenCompatModule.ID));
    }

    @Test
    void standaloneAndUnsupportedVersionsDegradeSafely() {
        ModEnvironment env = fakeEnv(true, Map.of("compilium", "0.9.2"));
        CompatibilityReport report = CompatibilityManager.evaluate(env, CompatibilityManager.defaultModules());
        assertEquals(CompatibilityDecision.Status.DISABLED_UNSUPPORTED_VERSION,
                report.get(CompiliumCompatModule.ID).status());
        assertEquals(CompatibilityDecision.Status.DISABLED_MISSING_MOD,
                report.get(HorrorModCompatModule.ID).status());
        assertEquals(CompatibilityDecision.Status.DISABLED_MISSING_MOD,
                report.get(WorldGenCompatModule.ID).status());
        assertEquals(CompatibilityDecision.Status.DISABLED_MISSING_MOD,
                report.get(HudCompatModule.ID).status());
        assertEquals(CompatibilityDecision.Status.DISABLED_MISSING_MOD,
                report.get(QuietArrivalCompatModule.ID).status());
        assertEquals(0, report.activeCount());
    }

    @Test
    void quietArrivalStaysPassThroughOnUnrelatedStandaloneMods() {
        ModEnvironment env = fakeEnv(true, Map.of(
                "securitycraft", "1.10.2.1",
                "voicechat", "1.20.1-2.6.22"
        ));
        CompatibilityReport report = CompatibilityManager.evaluate(env, CompatibilityManager.defaultModules());
        assertEquals(CompatibilityDecision.Status.DISABLED_BY_CONFIG,
                report.get(QuietArrivalCompatModule.ID).status());

        StillWatchingConfig.quietArrivalPackScoped = false;
        CompatibilityReport globalReport = CompatibilityManager.evaluate(env, CompatibilityManager.defaultModules());
        assertTrue(globalReport.isActive(QuietArrivalCompatModule.ID));
    }

    @Test
    void configDisableSwitchesAreRespected() {
        StillWatchingConfig.compatCompiliumBoundaryEnabled = false;
        ModEnvironment env = fakeEnv(true, Map.of("compilium", "1.0.0"));
        CompatibilityReport report = CompatibilityManager.evaluate(env, CompatibilityManager.defaultModules());
        assertEquals(CompatibilityDecision.Status.DISABLED_BY_CONFIG,
                report.get(CompiliumCompatModule.ID).status());
    }

    private static ModEnvironment fakeEnv(boolean clientSide, Map<String, String> mods) {
        return new ModEnvironment(new ModEnvironment.ModProbe() {
            @Override
            public boolean isModLoaded(String modId) {
                return mods.containsKey(modId);
            }

            @Override
            public Optional<String> getModVersion(String modId) {
                return Optional.ofNullable(mods.get(modId));
            }

            @Override
            public boolean isClientSide() {
                return clientSide;
            }
        });
    }
}
