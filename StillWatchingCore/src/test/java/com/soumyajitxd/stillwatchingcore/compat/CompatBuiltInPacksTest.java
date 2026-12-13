/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.compat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.soumyajitxd.stillwatchingcore.config.StillWatchingConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class CompatBuiltInPacksTest {
    @AfterEach
    void restoreConfig() {
        StillWatchingConfig.compatBuiltInPacksEnabled = true;
        StillWatchingConfig.compatKnockerTagOverrideEnabled = false;
    }

    @Test
    void versionGatingActivatesOnlyForMatchingModVersions() {
        StillWatchingConfig.compatKnockerTagOverrideEnabled = true;
        ModEnvironment packEnv = fakeEnv(Map.of(
                "the_knocker", "1.5.2",
                "watching", "1.9.2",
                "valhelsia_structures", "1.1.2",
                "anomaly_rephased", "2.0.032"
        ));
        for (CompatBuiltInPacks.PackSpec spec : CompatBuiltInPacks.SPECS) {
            assertTrue(CompatBuiltInPacks.shouldActivate(spec, packEnv), "Expected activation for " + spec.folderName());
        }

        ModEnvironment mismatchEnv = fakeEnv(Map.of(
                "the_knocker", "1.6.0",
                "watching", "2.0.0",
                "valhelsia_structures", "1.2.0",
                "anomaly_rephased", "2.1.0"
        ));
        for (CompatBuiltInPacks.PackSpec spec : CompatBuiltInPacks.SPECS) {
            assertFalse(CompatBuiltInPacks.shouldActivate(spec, mismatchEnv), "Expected skip for mismatched " + spec.folderName());
        }

        StillWatchingConfig.compatBuiltInPacksEnabled = false;
        for (CompatBuiltInPacks.PackSpec spec : CompatBuiltInPacks.SPECS) {
            assertFalse(CompatBuiltInPacks.shouldActivate(spec, packEnv));
        }
    }

    @Test
    void knockerOverrideRequiresExplicitOptIn() {
        var c1 = CompatBuiltInPacks.SPECS.stream().filter(s -> s.folderName().equals("c1_knocker")).findFirst().orElseThrow();
        var env = fakeEnv(Map.of("the_knocker", "1.5.2"));
        assertFalse(CompatBuiltInPacks.shouldActivate(c1, env));
        StillWatchingConfig.compatKnockerTagOverrideEnabled = true;
        assertTrue(CompatBuiltInPacks.shouldActivate(c1, env));
        assertFalse(CompatBuiltInPacks.shouldActivate(c1, fakeEnv(Map.of())));
    }

    @Test
    void builtInCompatPackResourcesAreValidAndComplete() throws IOException {
        Path root = Path.of("src/main/resources/compat_packs");
        for (CompatBuiltInPacks.PackSpec spec : CompatBuiltInPacks.SPECS) {
            Path packDir = root.resolve(spec.folderName());
            assertTrue(Files.isDirectory(packDir), "Missing pack dir: " + packDir);
            Path mcmeta = packDir.resolve("pack.mcmeta");
            assertTrue(Files.isRegularFile(mcmeta), "Missing pack.mcmeta: " + mcmeta);
            JsonObject meta = JsonParser.parseString(Files.readString(mcmeta)).getAsJsonObject();
            assertEquals(15, meta.getAsJsonObject("pack").get("pack_format").getAsInt());

            try (Stream<Path> s = Files.walk(packDir)) {
                for (Path file : s.filter(p -> p.toString().endsWith(".json")).toList()) {
                    assertDoesNotThrow(() -> JsonParser.parseString(Files.readString(file)),
                            "Invalid JSON in " + file);
                }
            }
        }

        String c1 = Files.readString(root.resolve("c1_knocker/data/minecraft/tags/items/enchantable/durability.json"));
        assertFalse(c1.contains("the_knocker:knife"));

        String c2 = Files.readString(root.resolve("c2_watching/data/watching/functions/check.mcfunction")).trim();
        assertTrue(c2.startsWith("#"));

        assertFalse(Files.exists(root.resolve("c4_valhelsia/assets")));
        assertFalse(Files.exists(root.resolve("c5_anomaly/assets")));

    }

    private static ModEnvironment fakeEnv(Map<String, String> mods) {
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
                return true;
            }
        });
    }
}
