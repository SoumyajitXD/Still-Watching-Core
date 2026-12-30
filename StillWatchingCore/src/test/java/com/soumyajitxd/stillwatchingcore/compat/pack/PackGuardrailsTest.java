/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.compat.pack;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PackGuardrailsTest {
    @Test
    void warnsOnConstrainedHostWithHighSimulationDistanceAndHeap() {
        PackGuardrails.Advisory advisory = PackGuardrails.evaluate(7_900L, 6_432L, 16);
        assertTrue(advisory.constrainedHost());
        assertTrue(advisory.hasWarnings());
        assertEquals(2, advisory.warnings().size());
        assertTrue(advisory.warnings().get(0).contains("simulationDistance=16"));
        assertTrue(advisory.warnings().get(1).contains("6432 MB"));
    }

    @Test
    void silentOnConstrainedHostWithinSafeBounds() {
        PackGuardrails.Advisory advisory = PackGuardrails.evaluate(8_192L, 4_096L, 8);
        assertTrue(advisory.constrainedHost());
        assertFalse(advisory.hasWarnings());
    }

    @Test
    void silentOnUnconstrainedHostOrUnknownRam() {
        PackGuardrails.Advisory highRam = PackGuardrails.evaluate(16_384L, 12_288L, 16);
        assertFalse(highRam.constrainedHost());
        assertFalse(highRam.hasWarnings());

        PackGuardrails.Advisory unknownRam = PackGuardrails.evaluate(-1L, 8_192L, 16);
        assertFalse(unknownRam.constrainedHost());
        assertFalse(unknownRam.hasWarnings());
    }
}
