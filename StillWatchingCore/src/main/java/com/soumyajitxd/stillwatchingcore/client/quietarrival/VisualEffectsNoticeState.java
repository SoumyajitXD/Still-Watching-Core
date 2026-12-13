/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.client.quietarrival;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.soumyajitxd.stillwatchingcore.StillWatchingCore;
import net.minecraftforge.fml.loading.FMLPaths;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Persists whether the first-run visual-effects accessibility notice has been reliably
 * delivered to the player, and reads (never mutates) Anomaly Rephased's anxiety flag.
 */
public final class VisualEffectsNoticeState {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String STATE_FILE = "stillwatchingcore-client-state.json";
    private static final String ANOMALY_CLIENT_CONFIG = "anomaly_client.toml";

    private static volatile boolean loaded = false;
    private static volatile boolean visualEffectsNoticeDelivered = false;

    private VisualEffectsNoticeState() {}

    public static synchronized boolean isNoticeDelivered() {
        ensureLoaded();
        return visualEffectsNoticeDelivered;
    }

    public static synchronized void markNoticeDelivered() {
        ensureLoaded();
        if (visualEffectsNoticeDelivered) {
            return;
        }
        visualEffectsNoticeDelivered = true;
        saveQuietly();
    }

    public static synchronized void resetForTesting() {
        loaded = true;
        visualEffectsNoticeDelivered = false;
    }

    public static boolean isAnomalyAnxietyEnabledReadOnly() {
        Path path = resolveConfigFile(ANOMALY_CLIENT_CONFIG);
        if (path == null || !Files.isRegularFile(path)) {
            return true;
        }
        try {
            for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                String trimmed = line.trim().toLowerCase(Locale.ROOT);
                if (trimmed.startsWith("anxiety")) {
                    int eq = trimmed.indexOf('=');
                    if (eq > 0) {
                        String val = trimmed.substring(eq + 1).trim();
                        if (val.startsWith("false")) {
                            return false;
                        }
                        if (val.startsWith("true")) {
                            return true;
                        }
                    }
                }
            }
        } catch (Exception e) {
            StillWatchingCore.LOGGER.debug("Could not read {} for advisory display: {}", path, e.getMessage());
        }
        return true;
    }

    private static void ensureLoaded() {
        if (loaded) {
            return;
        }
        loaded = true;
        Path path = resolveConfigFile(STATE_FILE);
        if (path == null || !Files.isRegularFile(path)) {
            return;
        }
        try {
            String raw = Files.readString(path, StandardCharsets.UTF_8);
            JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
            if (obj.has("visualEffectsNoticeDelivered")) {
                visualEffectsNoticeDelivered = obj.get("visualEffectsNoticeDelivered").getAsBoolean();
            }
        } catch (Exception e) {
            StillWatchingCore.LOGGER.warn("Unable to read {}: {}", path, e.getMessage());
            visualEffectsNoticeDelivered = false;
        }
    }

    private static void saveQuietly() {
        Path path = resolveConfigFile(STATE_FILE);
        if (path == null) {
            return;
        }
        try {
            Files.createDirectories(path.getParent());
            JsonObject obj = new JsonObject();
            obj.addProperty("schema_version", 1);
            obj.addProperty("visualEffectsNoticeDelivered", visualEffectsNoticeDelivered);
            Files.writeString(path, GSON.toJson(obj) + "\n", StandardCharsets.UTF_8);
        } catch (Exception e) {
            StillWatchingCore.LOGGER.warn("Unable to persist {}: {}", path, e.getMessage());
        }
    }

    private static Path resolveConfigFile(String fileName) {
        try {
            Path configDir = FMLPaths.CONFIGDIR.get();
            return configDir != null ? configDir.resolve(fileName) : null;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
