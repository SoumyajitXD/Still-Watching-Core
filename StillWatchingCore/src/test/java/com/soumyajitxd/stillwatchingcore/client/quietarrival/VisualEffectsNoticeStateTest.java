/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.client.quietarrival;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VisualEffectsNoticeStateTest {
    @Test
    void legacyOnRenderMarkerIsInsufficientToSilenceWarnings() {
        assertFalse(acknowledged("{\"schema_version\":1,\"visualEffectsNoticeDelivered\":true}"));
    }

    @Test
    void malformedFutureAndMissingAcknowledgementsKeepChatFallback() {
        assertFalse(acknowledged("{}"));
        assertFalse(acknowledged("{\"visualEffectsNoticeAcknowledgedRevision\":null}"));
        assertFalse(acknowledged("{\"visualEffectsNoticeAcknowledgedRevision\":\"2\"}"));
        assertFalse(acknowledged("{\"visualEffectsNoticeAcknowledgedRevision\":2.1}"));
        assertFalse(acknowledged("{\"visualEffectsNoticeAcknowledgedRevision\":3}"));
        assertTrue(acknowledged("{\"visualEffectsNoticeAcknowledgedRevision\":2}"));
    }

    private static boolean acknowledged(String json) {
        return VisualEffectsNoticeState.hasCurrentAcknowledgement(JsonParser.parseString(json).getAsJsonObject());
    }
}
