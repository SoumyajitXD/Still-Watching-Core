/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.diagnostics;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class OverwatchDiagnosticsTest {

    @AfterEach
    void cleanup() {
        OverwatchDiagnostics.setActive(false);
        OverwatchDiagnostics.reset();
    }

    @Test
    void rollingBufferComputesPercentilesAndRespectsCapacity() {
        RollingLatencyBuffer buf = new RollingLatencyBuffer(16, 10_000_000L);
        for (int i = 1; i <= 20; i++) {
            buf.record(i * 1_000_000L); // 1ms .. 20ms; window holds 5..20
        }
        RollingLatencyBuffer.Stats st = buf.snapshot();
        assertEquals(20L, st.totalSamples());
        assertEquals(16, st.windowSize());
        assertEquals(20.0, st.maxMs(), 0.001);
        assertEquals(10L, st.overrunCount()); // 11..20ms > 10ms
        assertTrue(st.p95Ms() >= st.medianMs());
        assertTrue(st.p99Ms() >= st.p95Ms());

        buf.clear();
        assertEquals(0L, buf.snapshot().totalSamples());
    }

    @Test
    void subsystemMetricsAreOptInAndResetTogether() {
        OverwatchDiagnostics.setActive(false);
        assertEquals(0, OverwatchDiagnostics.startTiming());
        OverwatchDiagnostics.recordArchiveRebuild();
        OverwatchDiagnostics.recordDefinitionPayload(200);
        assertEquals(0, OverwatchDiagnostics.captureSnapshot().questMetrics().archiveRebuilds());
        assertEquals(0, OverwatchDiagnostics.captureSnapshot().questMetrics().definitionPayloadBytes().samples());

        OverwatchDiagnostics.setActive(true);
        OverwatchDiagnostics.recordArchiveRebuild();
        OverwatchDiagnostics.recordArchiveCacheHit();
        OverwatchDiagnostics.recordQuestEvent(2);
        OverwatchDiagnostics.recordQuestEvent(5);
        OverwatchDiagnostics.recordDefinitionPayload(120);
        OverwatchDiagnostics.recordProgressPayload(30);
        OverwatchDiagnostics.recordPropagation(OverwatchDiagnostics.startTiming());
        var results = OverwatchDiagnostics.captureSnapshot().questMetrics();
        assertEquals(new OverwatchDiagnostics.CountStatistics(2, 7, 5), results.candidateBatches());
        assertEquals(new OverwatchDiagnostics.CountStatistics(1, 120, 120), results.definitionPayloadBytes());
        assertEquals(new OverwatchDiagnostics.CountStatistics(1, 30, 30), results.progressPayloadBytes());
        assertEquals(1, results.archiveRebuilds());
        assertEquals(1, results.archiveCacheHits());
        assertEquals(1, results.propagation().totalSamples());

        OverwatchDiagnostics.reset();
        assertEquals(0, OverwatchDiagnostics.captureSnapshot().questMetrics().progressPayloadBytes().samples());
    }

    @Test
    void inactiveCollectorIgnoresSamplesAndExportProducesSanitizedFiles(@TempDir Path tempDir) throws Exception {
        OverwatchDiagnostics.setActive(false);
        OverwatchDiagnostics.recordServerTick(25_000_000L);
        assertEquals(0L, OverwatchDiagnostics.captureSnapshot().serverTick().totalSamples());

        OverwatchDiagnostics.setActive(true);
        OverwatchDiagnostics.recordServerTick(12_000_000L);
        OverwatchDiagnostics.recordQuestEval(250_000L);
        OverwatchDiagnostics.recordWorldEntryMs(1420L);

        OverwatchDiagnostics.DiagnosticSnapshot snap = OverwatchDiagnostics.captureSnapshot();
        assertEquals(1L, snap.serverTick().totalSamples());
        assertEquals(1420L, snap.lastWorldEntryMs());

        DiagnosticsExporter.ExportResult res = DiagnosticsExporter.export(tempDir, snap);
        assertTrue(Files.exists(res.jsonPath()));
        assertTrue(Files.exists(res.csvPath()));

        String json = Files.readString(res.jsonPath());
        String csv = Files.readString(res.csvPath());
        assertTrue(json.contains("overwatch-diagnostics-v1"));
        assertTrue(csv.contains("server_tick,1,1,"));
    }
}
