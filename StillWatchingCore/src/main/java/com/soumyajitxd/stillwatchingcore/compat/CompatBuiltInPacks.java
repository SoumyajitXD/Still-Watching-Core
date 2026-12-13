/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.compat;

import com.soumyajitxd.stillwatchingcore.StillWatchingCore;
import com.soumyajitxd.stillwatchingcore.config.StillWatchingConfig;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.forgespi.language.IModFileInfo;
import net.minecraftforge.resource.PathPackResources;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Registers version-gated built-in compatibility datapacks and resourcepacks
 * with top priority above third-party mod resources when targeted mod versions are loaded.
 */
public final class CompatBuiltInPacks {
    public record PackSpec(
            String folderName,
            String displayTitle,
            PackType packType,
            String targetModId,
            String requiredVersionPrefix
    ) {}

    public static final List<PackSpec> SPECS = List.of(
            new PackSpec("c1_knocker", "Still Watching Compat: The Knocker Tag Fix (C1)",
                    PackType.SERVER_DATA, "the_knocker", "1.5."),
            new PackSpec("c2_watching", "Still Watching Compat: From The Fog Check Fix (C2)",
                    PackType.SERVER_DATA, "watching", "1.9.")
    );

    private CompatBuiltInPacks() {}

    public static boolean shouldActivate(PackSpec spec, ModEnvironment env) {
        if (!StillWatchingConfig.compatBuiltInPacksEnabled || spec == null || env == null) {
            return false;
        }
        if (spec.folderName().equals("c1_knocker") && !StillWatchingConfig.compatKnockerTagOverrideEnabled) {
            return false;
        }
        Optional<String> version = env.getModVersion(spec.targetModId());
        return version.isPresent() && matchesVersion(version.get(), spec.requiredVersionPrefix());
    }

    public static boolean matchesVersion(String actualVersion, String requiredPrefix) {
        if (actualVersion == null || actualVersion.isBlank()) {
            return false;
        }
        if (requiredPrefix == null || requiredPrefix.isBlank()) {
            return true;
        }
        return actualVersion.startsWith(requiredPrefix);
    }

    public static void onAddPackFinders(AddPackFindersEvent event) {
        if (!StillWatchingConfig.compatBuiltInPacksEnabled) {
            return;
        }
        ModList modList = ModList.get();
        if (modList == null) {
            return;
        }
        IModFileInfo modFile = modList.getModFileById(StillWatchingCore.MODID);
        if (modFile == null) {
            return;
        }
        ModEnvironment env = ModEnvironment.live();
        for (PackSpec spec : SPECS) {
            if (event.getPackType() != spec.packType() || !shouldActivate(spec, env)) {
                continue;
            }
            Path packRoot = modFile.getFile().findResource("compat_packs", spec.folderName());
            if (packRoot == null || !Files.isDirectory(packRoot)) {
                StillWatchingCore.LOGGER.warn("Built-in compat pack directory missing: compat_packs/{}", spec.folderName());
                continue;
            }
            event.addRepositorySource(consumer -> {
                Pack pack = Pack.readMetaAndCreate(
                        StillWatchingCore.MODID + ":" + spec.folderName(),
                        Component.literal(spec.displayTitle()),
                        true,
                        id -> new PathPackResources(id, true, packRoot),
                        spec.packType(),
                        Pack.Position.TOP,
                        PackSource.BUILT_IN
                );
                if (pack != null) {
                    consumer.accept(pack);
                    StillWatchingCore.LOGGER.info("[Compat] Enabled built-in {} pack '{}' for {} ({}).",
                            spec.packType(), spec.folderName(), spec.targetModId(),
                            env.getModVersion(spec.targetModId()).orElse("unknown"));
                }
            });
        }
    }
}
