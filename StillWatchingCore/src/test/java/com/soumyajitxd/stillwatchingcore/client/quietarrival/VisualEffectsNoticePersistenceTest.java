// SPDX-License-Identifier: Apache-2.0
package com.soumyajitxd.stillwatchingcore.client.quietarrival;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class VisualEffectsNoticePersistenceTest {
    @TempDir Path directory;

    @Test
    void successfulSavePersistsAcknowledgementAndPreservesOtherFields() throws IOException {
        JsonObject previous = new JsonObject();
        previous.addProperty("unrelated", "preserve");
        Path target = directory.resolve("state.json");
        JsonObject updated = VisualEffectsNoticeState.persistAcknowledgement(target, previous);

        assertFalse(VisualEffectsNoticeState.hasCurrentAcknowledgement(previous));
        assertTrue(VisualEffectsNoticeState.hasCurrentAcknowledgement(updated));
        JsonObject loaded = JsonParser.parseString(Files.readString(target)).getAsJsonObject();
        assertTrue(VisualEffectsNoticeState.hasCurrentAcknowledgement(loaded));
        assertEquals("preserve", loaded.get("unrelated").getAsString());
    }

    @Test
    void failedSaveLeavesPreviousStateUnacknowledged() throws IOException {
        JsonObject previous = new JsonObject();
        Path blocked = Files.createFile(directory.resolve("not-a-directory"));
        assertThrows(IOException.class, () ->
                VisualEffectsNoticeState.persistAcknowledgement(blocked.resolve("state.json"), previous));
        assertFalse(VisualEffectsNoticeState.hasCurrentAcknowledgement(previous));
    }
}
