/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.compat;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLEnvironment;

import javax.annotation.Nullable;
import java.util.Optional;

/**
 * Read-only view of the active mod environment, physical side, and configuration switches.
 * Abstracted behind {@link ModProbe} so unit tests can exercise all compatibility matrices offline.
 */
public final class ModEnvironment {
    public interface ModProbe {
        boolean isModLoaded(String modId);

        Optional<String> getModVersion(String modId);

        boolean isClientSide();
    }

    private final ModProbe probe;

    public ModEnvironment(ModProbe probe) {
        this.probe = probe;
    }

    public static ModEnvironment live() {
        return new ModEnvironment(new ForgeModProbe());
    }

    public boolean isModLoaded(String modId) {
        return probe.isModLoaded(modId);
    }

    public Optional<String> getModVersion(String modId) {
        return probe.getModVersion(modId);
    }

    public boolean isClientSide() {
        return probe.isClientSide();
    }

    public boolean supportsSide(CompatSide side) {
        return switch (side) {
            case COMMON -> true;
            case CLIENT -> probe.isClientSide();
            case SERVER -> !probe.isClientSide();
        };
    }

    /**
     * Checks whether a simple major.minor version prefix or exact version satisfies a minimum major.minor bound.
     */
    public static boolean isVersionAtLeast(@Nullable String rawVersion, int minMajor, int minMinor) {
        if (rawVersion == null || rawVersion.isBlank()) {
            return false;
        }
        String cleaned = rawVersion.trim();
        // Strip leading 'v' or 'V'
        if (cleaned.startsWith("v") || cleaned.startsWith("V")) {
            cleaned = cleaned.substring(1);
        }
        String[] parts = cleaned.split("[.\\-+_]");
        try {
            int major = parts.length > 0 ? Integer.parseInt(parts[0]) : 0;
            int minor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
            if (major != minMajor) {
                return major > minMajor;
            }
            return minor >= minMinor;
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    private static final class ForgeModProbe implements ModProbe {
        @Override
        public boolean isModLoaded(String modId) {
            ModList list = ModList.get();
            return list != null && list.isLoaded(modId);
        }

        @Override
        public Optional<String> getModVersion(String modId) {
            ModList list = ModList.get();
            if (list == null) {
                return Optional.empty();
            }
            return list.getModContainerById(modId)
                    .map(c -> c.getModInfo().getVersion().toString());
        }

        @Override
        public boolean isClientSide() {
            return FMLEnvironment.dist == Dist.CLIENT;
        }
    }
}
