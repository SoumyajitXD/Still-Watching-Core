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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Tracks acknowledgement of the current version of the accessibility instructions. */
public final class VisualEffectsNoticeState {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String STATE_FILE = "stillwatchingcore-client-state.json";
    private static final String ACKNOWLEDGED_REVISION = "visualEffectsNoticeAcknowledgedRevision";
    private static final int NOTICE_REVISION = 2;

    private static JsonObject state;
    private static boolean delivered;

    private VisualEffectsNoticeState() {}

    public static synchronized boolean isNoticeDelivered() {
        ensureLoaded();
        return delivered;
    }

    public static synchronized boolean markNoticeDelivered() {
        ensureLoaded();
        if (delivered) {
            return true;
        }
        try {
            state = persistAcknowledgement(FMLPaths.CONFIGDIR.get().resolve(STATE_FILE), state);
            delivered = true;
        } catch (IOException | RuntimeException ex) {
            StillWatchingCore.LOGGER.warn("Could not persist the visual effects acknowledgement: {}", ex.toString());
        }
        return delivered;
    }

    static boolean hasCurrentAcknowledgement(JsonObject state) {
        if (state == null || !state.has(ACKNOWLEDGED_REVISION)
                || !state.get(ACKNOWLEDGED_REVISION).isJsonPrimitive()) {
            return false;
        }
        var value = state.getAsJsonPrimitive(ACKNOWLEDGED_REVISION);
        return value.isNumber() && value.getAsString().equals(Integer.toString(NOTICE_REVISION));
    }

    private static void ensureLoaded() {
        if (state != null) {
            return;
        }
        state = new JsonObject();
        try {
            Path path = FMLPaths.CONFIGDIR.get().resolve(STATE_FILE);
            if (Files.isRegularFile(path)) {
                state = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
                delivered = hasCurrentAcknowledgement(state);
            }
        } catch (IOException | RuntimeException ex) {
            StillWatchingCore.LOGGER.warn("Could not load the visual effects acknowledgement: {}", ex.toString());
        }
    }

    static JsonObject persistAcknowledgement(Path path, JsonObject previous) throws IOException {
        JsonObject updated = previous.deepCopy();
        updated.addProperty(ACKNOWLEDGED_REVISION, NOTICE_REVISION);
        if (!updated.has("schema_version")) {
            updated.addProperty("schema_version", 1);
        }
        save(path, updated);
        return updated;
    }

    private static void save(Path path, JsonObject data) throws IOException {
        Files.createDirectories(path.getParent());
        Path temporary = Files.createTempFile(path.getParent(), "visual-effects-notice-", ".json");
        try {
            Files.writeString(temporary, GSON.toJson(data) + "\n", StandardCharsets.UTF_8);
            try {
                Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
