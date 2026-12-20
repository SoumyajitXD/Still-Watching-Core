/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.diagnostics;

import com.soumyajitxd.stillwatchingcore.compat.CompatibilityManager;
import com.soumyajitxd.stillwatchingcore.compat.CompatibilityReport;
import com.soumyajitxd.stillwatchingcore.network.StillWatchingNetwork;
import com.soumyajitxd.stillwatchingcore.performance.CacheLifecycleRegistry;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistryManager;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Overwatch Diagnostics: lightweight, opt-in runtime telemetry collector for Still Watching Core.
 * Uses bounded ring buffers and avoids continuous disk I/O or per-tick heap allocations.
 */
public final class OverwatchDiagnostics {
    public static final long SERVER_TICK_OVERRUN_NS = 50_000_000L; // 50 ms
    public static final long LONG_FRAME_NS = 33_333_333L; // > 33.3 ms (< 30 FPS)
    public static final int DEFAULT_BUFFER_CAPACITY = 600;

    public record CountStatistics(long samples, long total, long maximum) {}

    private static final class CountMetric {
        private final AtomicLong samples = new AtomicLong();
        private final AtomicLong total = new AtomicLong();
        private final AtomicLong maximum = new AtomicLong();

        void record(long value) {
            samples.incrementAndGet();
            total.addAndGet(value);
            maximum.accumulateAndGet(value, Math::max);
        }

        CountStatistics snapshot() {
            return new CountStatistics(samples.get(), total.get(), maximum.get());
        }

        void clear() {
            samples.set(0);
            total.set(0);
            maximum.set(0);
        }
    }

    public record QuestMetrics(
            CountStatistics candidateBatches,
            long evaluatedStateObjectives,
            long inventoryScans,
            CountStatistics definitionPayloadBytes,
            CountStatistics progressPayloadBytes,
            long archiveRebuilds,
            long archiveCacheHits,
            long lookupCacheHits,
            long lookupCacheMisses,
            RollingLatencyBuffer.Stats propagation,
            RollingLatencyBuffer.Stats rewardClaim,
            RollingLatencyBuffer.Stats persistence,
            RollingLatencyBuffer.Stats archiveRender
    ) {}

    public record GcStat(String name, long collectionCount, long collectionTimeMs) {}

    public record DiagnosticSnapshot(
            boolean active,
            RollingLatencyBuffer.Stats serverTick,
            RollingLatencyBuffer.Stats clientTick,
            RollingLatencyBuffer.Stats frameTime,
            RollingLatencyBuffer.Stats questEval,
            QuestMetrics questMetrics,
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

    private static final RollingLatencyBuffer PROPAGATION = new RollingLatencyBuffer(DEFAULT_BUFFER_CAPACITY, 5_000_000L);
    private static final RollingLatencyBuffer REWARD_CLAIM = new RollingLatencyBuffer(DEFAULT_BUFFER_CAPACITY, 5_000_000L);
    private static final RollingLatencyBuffer PERSISTENCE = new RollingLatencyBuffer(DEFAULT_BUFFER_CAPACITY, 5_000_000L);
    private static final RollingLatencyBuffer ARCHIVE_RENDER = new RollingLatencyBuffer(DEFAULT_BUFFER_CAPACITY, 5_000_000L);
    private static final CountMetric CANDIDATE_BATCHES = new CountMetric();
    private static final CountMetric DEFINITION_PAYLOADS = new CountMetric();
    private static final CountMetric PROGRESS_PAYLOADS = new CountMetric();
    private static final AtomicLong ARCHIVE_REBUILDS = new AtomicLong();
    private static final AtomicLong ARCHIVE_CACHE_HITS = new AtomicLong();
    private static final AtomicLong CANDIDATE_OBJECTIVES_EVALUATED = new AtomicLong();
    private static final AtomicLong INVENTORY_SCANS = new AtomicLong();
    private static final AtomicLong QUEST_SYNC_COUNT = new AtomicLong();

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
        PROPAGATION.clear();
        REWARD_CLAIM.clear();
        PERSISTENCE.clear();
        ARCHIVE_RENDER.clear();
        CANDIDATE_BATCHES.clear();
        DEFINITION_PAYLOADS.clear();
        PROGRESS_PAYLOADS.clear();
        ARCHIVE_REBUILDS.set(0);
        ARCHIVE_CACHE_HITS.set(0);
        CANDIDATE_OBJECTIVES_EVALUATED.set(0L);
        INVENTORY_SCANS.set(0L);
        QUEST_SYNC_COUNT.set(0L);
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

    public static long startTiming() {
        return ACTIVE.get() ? System.nanoTime() : 0L;
    }

    private static void finishTiming(RollingLatencyBuffer buffer, long started) {
        if (started != 0L && ACTIVE.get()) {
            buffer.record(System.nanoTime() - started);
        }
    }

    public static void finishQuestEval(long started) {
        finishTiming(QUEST_EVAL_BUFFER, started);
    }

    public static void recordPropagation(long started) {
        finishTiming(PROPAGATION, started);
    }

    public static void recordRewardClaim(long started) {
        finishTiming(REWARD_CLAIM, started);
    }

    public static void recordPersistence(long started) {
        finishTiming(PERSISTENCE, started);
    }

    public static void recordArchiveRender(long started) {
        finishTiming(ARCHIVE_RENDER, started);
    }

    public static void recordArchiveRebuild() {
        if (ACTIVE.get()) {
            ARCHIVE_REBUILDS.incrementAndGet();
        }
    }

    public static void recordArchiveCacheHit() {
        if (ACTIVE.get()) {
            ARCHIVE_CACHE_HITS.incrementAndGet();
        }
    }

    public static void recordQuestEvent(int candidates) {
        if (ACTIVE.get()) {
            CANDIDATE_BATCHES.record(candidates);
        }
    }

    public static void recordDefinitionPayload(int bytes) {
        if (ACTIVE.get()) {
            DEFINITION_PAYLOADS.record(bytes);
        }
    }

    public static void recordProgressPayload(int bytes) {
        if (ACTIVE.get()) {
            PROGRESS_PAYLOADS.record(bytes);
            QUEST_SYNC_COUNT.incrementAndGet();
        }
    }

    public static void recordCandidateObjectives(int count) {
        if (ACTIVE.get() && count > 0) {
            CANDIDATE_OBJECTIVES_EVALUATED.addAndGet(count);
        }
    }

    public static void recordInventoryScan() {
        if (ACTIVE.get()) {
            INVENTORY_SCANS.incrementAndGet();
        }
    }

    public static void recordQuestSync() {
        if (ACTIVE.get()) {
            QUEST_SYNC_COUNT.incrementAndGet();
        }
    }

    public static long getCandidateObjectivesEvaluated() {
        return CANDIDATE_OBJECTIVES_EVALUATED.get();
    }

    public static long getInventoryScans() {
        return INVENTORY_SCANS.get();
    }

    public static long getQuestSyncCount() {
        return QUEST_SYNC_COUNT.get();
    }

    public static long getCacheHits() {
        return CacheLifecycleRegistry.totalHits();
    }

    public static long getCacheMisses() {
        return CacheLifecycleRegistry.totalMisses();
    }

    public static long getPacketRejections() {
        return StillWatchingNetwork.getTotalRateLimitRejections();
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
                new QuestMetrics(CANDIDATE_BATCHES.snapshot(), CANDIDATE_OBJECTIVES_EVALUATED.get(), INVENTORY_SCANS.get(),
                        DEFINITION_PAYLOADS.snapshot(), PROGRESS_PAYLOADS.snapshot(), ARCHIVE_REBUILDS.get(),
                        ARCHIVE_CACHE_HITS.get(), getCacheHits(), getCacheMisses(),
                        PROPAGATION.snapshot(), REWARD_CLAIM.snapshot(), PERSISTENCE.snapshot(), ARCHIVE_RENDER.snapshot()),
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
