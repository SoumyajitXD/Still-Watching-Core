/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.diagnostics;

import com.soumyajitxd.stillwatchingcore.compat.CompatibilityManager;
import com.soumyajitxd.stillwatchingcore.compat.CompatibilityReport;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistryManager;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Overwatch Diagnostics: lightweight, opt-in runtime telemetry collector for Still Watching Core.
 * Uses bounded ring buffers and avoids continuous disk I/O or per-tick heap allocations.
 */
public final class OverwatchDiagnostics {
    public static final long SERVER_TICK_OVERRUN_NS = 50_000_000L; // 50 ms
    public static final long LONG_FRAME_NS = 33_333_333L; // > 33.3 ms (< 30 FPS)
    public static final int DEFAULT_BUFFER_CAPACITY = 600;

    public record GcStat(String name, long collectionCount, long collectionTimeMs) {}

    public record DiagnosticSnapshot(
            boolean active,
            RollingLatencyBuffer.Stats serverTick,
            RollingLatencyBuffer.Stats clientTick,
            RollingLatencyBuffer.Stats frameTime,
            RollingLatencyBuffer.Stats questEval,
            long lastWorldEntryMs,
            long lastDimensionTransitionMs,
            long lastResourceReloadMs,
            long heapUsedMb,
            long heapMaxMb,
            List<GcStat> gcStats,
            int loadedChapters,
            int loadedQuests,
            CompatibilityReport compatibility
    ) {}

    private static final AtomicBoolean ACTIVE = new AtomicBoolean(false);

    private static final RollingLatencyBuffer SERVER_TICK_BUFFER =
            new RollingLatencyBuffer(DEFAULT_BUFFER_CAPACITY, SERVER_TICK_OVERRUN_NS);
    private static final RollingLatencyBuffer CLIENT_TICK_BUFFER =
            new RollingLatencyBuffer(DEFAULT_BUFFER_CAPACITY, SERVER_TICK_OVERRUN_NS);
    private static final RollingLatencyBuffer FRAME_TIME_BUFFER =
            new RollingLatencyBuffer(DEFAULT_BUFFER_CAPACITY, LONG_FRAME_NS);
    private static final RollingLatencyBuffer QUEST_EVAL_BUFFER =
            new RollingLatencyBuffer(DEFAULT_BUFFER_CAPACITY, 5_000_000L);

    private static volatile long lastWorldEntryMs = -1L;
    private static volatile long lastDimensionTransitionMs = -1L;
    private static volatile long lastResourceReloadMs = -1L;

    private OverwatchDiagnostics() {}

    public static boolean isActive() {
        return ACTIVE.get();
    }

    public static void setActive(boolean active) {
        ACTIVE.set(active);
    }

    public static void reset() {
        SERVER_TICK_BUFFER.clear();
        CLIENT_TICK_BUFFER.clear();
        FRAME_TIME_BUFFER.clear();
        QUEST_EVAL_BUFFER.clear();
        lastWorldEntryMs = -1L;
        lastDimensionTransitionMs = -1L;
        lastResourceReloadMs = -1L;
    }

    public static void recordServerTick(long durationNs) {
        if (ACTIVE.get()) {
            SERVER_TICK_BUFFER.record(durationNs);
        }
    }

    public static void recordClientTick(long durationNs) {
        if (ACTIVE.get()) {
            CLIENT_TICK_BUFFER.record(durationNs);
        }
    }

    public static void recordFrameTime(long durationNs) {
        if (ACTIVE.get()) {
            FRAME_TIME_BUFFER.record(durationNs);
        }
    }

    public static void recordQuestEval(long durationNs) {
        if (ACTIVE.get()) {
            QUEST_EVAL_BUFFER.record(durationNs);
        }
    }

    public static void recordWorldEntryMs(long ms) {
        lastWorldEntryMs = Math.max(0L, ms);
    }

    public static void recordDimensionTransitionMs(long ms) {
        lastDimensionTransitionMs = Math.max(0L, ms);
    }

    public static void recordResourceReloadMs(long ms) {
        lastResourceReloadMs = Math.max(0L, ms);
    }

    public static DiagnosticSnapshot captureSnapshot() {
        Runtime rt = Runtime.getRuntime();
        long usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L);
        long maxMb = rt.maxMemory() / (1024L * 1024L);

        List<GcStat> gcStats = new ArrayList<>();
        for (GarbageCollectorMXBean bean : ManagementFactory.getGarbageCollectorMXBeans()) {
            gcStats.add(new GcStat(bean.getName(), bean.getCollectionCount(), bean.getCollectionTime()));
        }

        QuestRegistrySnapshot quests = QuestRegistryManager.getSnapshot();
        return new DiagnosticSnapshot(
                ACTIVE.get(),
                SERVER_TICK_BUFFER.snapshot(),
                CLIENT_TICK_BUFFER.snapshot(),
                FRAME_TIME_BUFFER.snapshot(),
                QUEST_EVAL_BUFFER.snapshot(),
                lastWorldEntryMs,
                lastDimensionTransitionMs,
                lastResourceReloadMs,
                usedMb,
                maxMb,
                List.copyOf(gcStats),
                quests.chapters().size(),
                quests.quests().size(),
                CompatibilityManager.getReport()
        );
    }
}
