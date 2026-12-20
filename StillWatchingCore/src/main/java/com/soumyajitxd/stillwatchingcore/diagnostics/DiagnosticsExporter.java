/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.diagnostics;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.soumyajitxd.stillwatchingcore.compat.CompatibilityDecision;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Exports sanitized {@link OverwatchDiagnostics.DiagnosticSnapshot} reports to JSON and CSV.
 * Excludes player names, chat, IP addresses, authentication tokens, and host machine usernames.
 */
public final class DiagnosticsExporter {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final DateTimeFormatter FILE_TS =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

    public record ExportResult(Path jsonPath, Path csvPath) {}

    private DiagnosticsExporter() {}

    public static ExportResult export(Path outputDir, OverwatchDiagnostics.DiagnosticSnapshot snapshot) throws IOException {
        Files.createDirectories(outputDir);
        String stamp = FILE_TS.format(Instant.now());
        Path jsonPath = outputDir.resolve("overwatch-" + stamp + ".json");
        Path csvPath = outputDir.resolve("overwatch-" + stamp + ".csv");

        Files.writeString(jsonPath, toJson(snapshot), StandardCharsets.UTF_8);
        Files.writeString(csvPath, toCsv(snapshot), StandardCharsets.UTF_8);
        return new ExportResult(jsonPath, csvPath);
    }

    public static String toJson(OverwatchDiagnostics.DiagnosticSnapshot s) {
        JsonObject root = new JsonObject();
        root.addProperty("schema", "overwatch-diagnostics-v1");
        root.addProperty("exportedUtc", Instant.now().toString());
        root.addProperty("samplingActive", s.active());

        JsonObject memory = new JsonObject();
        memory.addProperty("heapUsedMb", s.heapUsedMb());
        memory.addProperty("heapMaxMb", s.heapMaxMb());
        root.add("memory", memory);

        JsonArray gcArray = new JsonArray();
        for (OverwatchDiagnostics.GcStat gc : s.gcStats()) {
            JsonObject o = new JsonObject();
            o.addProperty("collector", gc.name());
            o.addProperty("collections", gc.collectionCount());
            o.addProperty("timeMs", gc.collectionTimeMs());
            gcArray.add(o);
        }
        root.add("gc", gcArray);

        JsonObject lifecycle = new JsonObject();
        lifecycle.addProperty("lastWorldEntryMs", s.lastWorldEntryMs());
        lifecycle.addProperty("lastDimensionTransitionMs", s.lastDimensionTransitionMs());
        lifecycle.addProperty("lastResourceReloadMs", s.lastResourceReloadMs());
        root.add("lifecycle", lifecycle);

        JsonObject metrics = new JsonObject();
        metrics.add("serverTick", statsJson(s.serverTick()));
        metrics.add("clientTick", statsJson(s.clientTick()));
        metrics.add("frameTime", statsJson(s.frameTime()));
        metrics.add("questEval", statsJson(s.questEval()));
        metrics.add("dependencyPropagation", statsJson(s.questMetrics().propagation()));
        metrics.add("rewardClaim", statsJson(s.questMetrics().rewardClaim()));
        metrics.add("persistence", statsJson(s.questMetrics().persistence()));
        metrics.add("archiveRender", statsJson(s.questMetrics().archiveRender()));
        root.add("metrics", metrics);

        JsonObject quests = new JsonObject();
        quests.addProperty("chapters", s.loadedChapters());
        quests.addProperty("quests", s.loadedQuests());
        var metricsSnapshot = s.questMetrics();
        quests.add("candidateBatches", countJson(metricsSnapshot.candidateBatches()));
        quests.addProperty("evaluatedStateObjectives", metricsSnapshot.evaluatedStateObjectives());
        quests.addProperty("inventoryScans", metricsSnapshot.inventoryScans());
        quests.add("definitionPayloadBytes", countJson(metricsSnapshot.definitionPayloadBytes()));
        quests.add("progressPayloadBytes", countJson(metricsSnapshot.progressPayloadBytes()));
        quests.addProperty("archiveRebuilds", metricsSnapshot.archiveRebuilds());
        quests.addProperty("archiveCacheHits", metricsSnapshot.archiveCacheHits());
        quests.addProperty("lookupCacheHits", metricsSnapshot.lookupCacheHits());
        quests.addProperty("lookupCacheMisses", metricsSnapshot.lookupCacheMisses());
        quests.addProperty("questSyncCount", OverwatchDiagnostics.getQuestSyncCount());
        root.add("questEngine", quests);

        JsonArray compat = new JsonArray();
        for (CompatibilityDecision d : s.compatibility().decisions()) {
            JsonObject o = new JsonObject();
            o.addProperty("id", d.moduleId());
            o.addProperty("side", d.side().name());
            o.addProperty("status", d.status().name());
            o.addProperty("reason", d.reason());
            o.addProperty("details", d.detectedDetails());
            compat.add(o);
        }
        root.add("compatibility", compat);
        return GSON.toJson(root);
    }

    public static String toCsv(OverwatchDiagnostics.DiagnosticSnapshot s) {
        StringBuilder sb = new StringBuilder();
        sb.append("metric,total_samples,window_size,median_ms,p95_ms,p99_ms,max_ms,overruns\n");
        appendCsvRow(sb, "server_tick", s.serverTick());
        appendCsvRow(sb, "client_tick", s.clientTick());
        appendCsvRow(sb, "frame_time", s.frameTime());
        appendCsvRow(sb, "quest_eval", s.questEval());
        appendCsvRow(sb, "dependency_propagation", s.questMetrics().propagation());
        appendCsvRow(sb, "reward_claim", s.questMetrics().rewardClaim());
        appendCsvRow(sb, "persistence", s.questMetrics().persistence());
        appendCsvRow(sb, "archive_render", s.questMetrics().archiveRender());
        return sb.toString();
    }

    private static void appendCsvRow(StringBuilder sb, String name, RollingLatencyBuffer.Stats st) {
        sb.append(name).append(',')
                .append(st.totalSamples()).append(',')
                .append(st.windowSize()).append(',')
                .append(String.format(Locale.ROOT, "%.3f", st.medianMs())).append(',')
                .append(String.format(Locale.ROOT, "%.3f", st.p95Ms())).append(',')
                .append(String.format(Locale.ROOT, "%.3f", st.p99Ms())).append(',')
                .append(String.format(Locale.ROOT, "%.3f", st.maxMs())).append(',')
                .append(st.overrunCount()).append('\n');
    }

    private static JsonObject countJson(OverwatchDiagnostics.CountStatistics count) {
        JsonObject stats = new JsonObject();
        stats.addProperty("samples", count.samples());
        stats.addProperty("total", count.total());
        stats.addProperty("maximum", count.maximum());
        return stats;
    }

    private static JsonObject statsJson(RollingLatencyBuffer.Stats st) {
        JsonObject o = new JsonObject();
        o.addProperty("totalSamples", st.totalSamples());
        o.addProperty("windowSize", st.windowSize());
        o.addProperty("medianMs", Math.round(st.medianMs() * 1000.0) / 1000.0);
        o.addProperty("p95Ms", Math.round(st.p95Ms() * 1000.0) / 1000.0);
        o.addProperty("p99Ms", Math.round(st.p99Ms() * 1000.0) / 1000.0);
        o.addProperty("maxMs", Math.round(st.maxMs() * 1000.0) / 1000.0);
        o.addProperty("overruns", st.overrunCount());
        return o;
    }
}
