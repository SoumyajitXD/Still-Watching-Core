/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.soumyajitxd.stillwatchingcore.StillWatchingCore;
import com.soumyajitxd.stillwatchingcore.compat.CompatibilityDecision;
import com.soumyajitxd.stillwatchingcore.compat.CompatibilityManager;
import com.soumyajitxd.stillwatchingcore.compat.CompatibilityReport;
import com.soumyajitxd.stillwatchingcore.compat.equipment.LurkerEquipmentMixinPlugin;
import com.soumyajitxd.stillwatchingcore.compat.integrations.HorrorModCompatModule;
import com.soumyajitxd.stillwatchingcore.compat.pack.PackGuardrails;
import com.soumyajitxd.stillwatchingcore.config.StillWatchingConfig;
import com.soumyajitxd.stillwatchingcore.diagnostics.DiagnosticsExporter;
import com.soumyajitxd.stillwatchingcore.diagnostics.OverwatchDiagnostics;
import com.soumyajitxd.stillwatchingcore.gameplay.detection.NativeObjectiveEvaluator;
import com.soumyajitxd.stillwatchingcore.network.StillWatchingNetwork;
import com.soumyajitxd.stillwatchingcore.performance.CacheLifecycleRegistry;
import com.soumyajitxd.stillwatchingcore.quest.QuestProgressSink;
import com.soumyajitxd.stillwatchingcore.quest.definition.ChapterDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistryManager;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot;
import com.soumyajitxd.stillwatchingcore.quest.objective.QuestObjectiveType;
import com.soumyajitxd.stillwatchingcore.quest.persistence.QuestNbtCodec;
import com.soumyajitxd.stillwatchingcore.quest.persistence.QuestSavedData;
import com.soumyajitxd.stillwatchingcore.quest.persistence.QuestStorageService;
import com.soumyajitxd.stillwatchingcore.quest.progression.PlayerQuestData;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressionEngine;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestState;
import com.soumyajitxd.stillwatchingcore.quest.reward.RewardType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;

/**
 * Administrative diagnostic commands for Still Watching Core.
 * Registered under both {@code /stillwatchingcore} and {@code /swcore}.
 * All subcommands require operator permission level 2.
 */
public final class StillWatchingCommands {
    private StillWatchingCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, Supplier<QuestProgressSink> sinkSupplier) {
        dispatcher.register(buildRoot(StillWatchingCore.MODID, sinkSupplier));
        dispatcher.register(buildRoot("swcore", sinkSupplier));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildRoot(String rootName, Supplier<QuestProgressSink> sinkSupplier) {
        return Commands.literal(rootName)
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("status")
                        .executes(ctx -> executeStatus(ctx.getSource(), sinkSupplier.get()))
                )
                .then(Commands.literal("quests")
                        .executes(ctx -> executeQuests(ctx.getSource()))
                )
                .then(Commands.literal("validate")
                        .executes(ctx -> executeValidate(ctx.getSource()))
                )
                .then(Commands.literal("detectors")
                        .executes(ctx -> executeDetectors(ctx.getSource()))
                )
                .then(Commands.literal("player")
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(ctx -> executePlayer(
                                        ctx.getSource(),
                                        EntityArgument.getPlayer(ctx, "target")
                                ))
                        )
                )
                .then(Commands.literal("compatibility")
                        .executes(ctx -> executeCompatibility(ctx.getSource()))
                        .then(Commands.literal("report")
                                .executes(ctx -> executeCompatibility(ctx.getSource()))
                        )
                )
                .then(Commands.literal("health")
                        .executes(ctx -> executeHealth(ctx.getSource()))
                )
                .then(Commands.literal("perf")
                        .executes(ctx -> executePerf(ctx.getSource()))
                )
                .then(Commands.literal("diagnostics")
                        .then(Commands.literal("status")
                                .executes(ctx -> executeDiagnosticsStatus(ctx.getSource()))
                        )
                        .then(Commands.literal("start")
                                .executes(ctx -> executeDiagnosticsStart(ctx.getSource()))
                        )
                        .then(Commands.literal("stop")
                                .executes(ctx -> executeDiagnosticsStop(ctx.getSource()))
                        )
                        .then(Commands.literal("export")
                                .executes(ctx -> executeDiagnosticsExport(ctx.getSource()))
                        )
                );
    }

    private static int executeStatus(CommandSourceStack source, QuestProgressSink sink) {
        String coreVersion = ModList.get().getModContainerById(StillWatchingCore.MODID)
                .map(c -> c.getModInfo().getVersion().toString())
                .orElse("unknown");
        QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
        QuestSavedData saved = QuestSavedData.get(source.getServer());

        source.sendSuccess(() -> Component.literal(
                "[Still Watching Core] v" + coreVersion
                        + " | " + sink.integrationStatus()
                        + " | Chapters: " + snapshot.chapters().size()
                        + " | Quests: " + snapshot.quests().size()
                        + " | Players stored: " + saved.getPlayerCount()
                        + " | Save schema: v" + QuestNbtCodec.CURRENT_SCHEMA_VERSION
                        + " | Net protocol: " + StillWatchingNetwork.PROTOCOL_VERSION
                        + " | Objective types: " + QuestObjectiveType.ALL_TYPES.size()
                        + " | Reward types: " + RewardType.ALL_TYPES.size()
                        + " | Compat: " + CompatibilityManager.getReport().toSummaryLine()
        ), false);
        return 1;
    }

    private static int executeQuests(CommandSourceStack source) {
        QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
        source.sendSuccess(() -> Component.literal(
                "[Still Watching Core] Registry rev " + snapshot.revision()
                        + ": " + snapshot.chapters().size() + " chapters, "
                        + snapshot.quests().size() + " total quests."
        ), false);
        for (ChapterDefinition ch : snapshot.chapters()) {
            int count = snapshot.questsInChapter(ch.id()).size();
            source.sendSuccess(() -> Component.literal(
                    " - " + ch.id() + " (" + ch.title() + "): " + count + " quests"
            ), false);
        }
        return 1;
    }

    private static int executeValidate(CommandSourceStack source) {
        QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
        List<String> reloadErrors = QuestRegistryManager.getLastReloadErrors();
        List<String> warnings = snapshot.validationWarnings();

        source.sendSuccess(() -> Component.literal(
                "[Still Watching Core] Validation: rev=" + snapshot.revision()
                        + ", reloadErrors=" + reloadErrors.size()
                        + ", warnings=" + warnings.size()
        ), false);
        for (String err : reloadErrors) {
            source.sendFailure(Component.literal("ERROR: " + err));
        }
        int shown = Math.min(10, warnings.size());
        for (int i = 0; i < shown; i++) {
            String w = warnings.get(i);
            source.sendSuccess(() -> Component.literal("WARN: " + w), false);
        }
        if (warnings.size() > shown) {
            source.sendSuccess(() -> Component.literal("... and " + (warnings.size() - shown) + " more warnings."), false);
        }
        return reloadErrors.isEmpty() ? 1 : 0;
    }

    private static int executeDetectors(CommandSourceStack source) {
        QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
        StringBuilder sb = new StringBuilder("[Still Watching Core] Indexed objectives (interval=")
                .append(StillWatchingConfig.reconciliationIntervalTicks).append(" ticks): ");
        for (var type : QuestObjectiveType.ALL_TYPES) {
            int count = snapshot.objectivesOfType(type).size();
            if (count > 0) {
                sb.append(type.getPath()).append("=").append(count).append(" ");
            }
        }
        source.sendSuccess(() -> Component.literal(sb.toString().trim()), false);
        return 1;
    }

    private static int executePlayer(CommandSourceStack source, ServerPlayer target) {
        QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
        PlayerQuestData data = QuestStorageService.getPlayerDataReadOnly(source.getServer(), target.getUUID());
        if (data == null) {
            source.sendSuccess(() -> Component.literal(
                    "[Still Watching Core] No saved quest progression for " + target.getGameProfile().getName()
            ), false);
            return 1;
        }
        int completed = 0;
        int claimed = 0;
        int inProgress = 0;
        for (QuestDefinition q : snapshot.quests()) {
            QuestState st = QuestProgressionEngine.getQuestState(snapshot, data, q);
            if (st == QuestState.CLAIMED) {
                completed++;
                claimed++;
            } else if (st == QuestState.COMPLETED) {
                completed++;
            } else if (st == QuestState.IN_PROGRESS) {
                inProgress++;
            }
        }
        final int fCompleted = completed;
        final int fClaimed = claimed;
        final int fInProgress = inProgress;
        source.sendSuccess(() -> Component.literal(
                "[Still Watching Core] Player " + target.getGameProfile().getName()
                        + ": completed=" + fCompleted + "/" + snapshot.quests().size()
                        + ", claimed=" + fClaimed
                        + ", inProgress=" + fInProgress
                        + ", tracked=" + (data.getTrackedQuestId() != null ? data.getTrackedQuestId() : "none")
        ), false);
        return 1;
    }

    private static int executeCompatibility(CommandSourceStack source) {
        CompatibilityReport report = CompatibilityManager.getReport();
        source.sendSuccess(() -> Component.literal(
                "[Overwatch Compat] " + report.toSummaryLine()
        ), false);
        for (CompatibilityDecision d : report.decisions()) {
            source.sendSuccess(() -> Component.literal(
                    " - " + d.moduleId() + " [" + d.side() + "] -> " + d.status() + ": " + d.reason()
            ), false);
        }
        return 1;
    }

    private static int executeHealth(CommandSourceStack source) {
        OverwatchDiagnostics.DiagnosticSnapshot snap = OverwatchDiagnostics.captureSnapshot();
        QuestRegistrySnapshot qSnap = QuestRegistryManager.getSnapshot();
        int reloadErrs = QuestRegistryManager.getLastReloadErrors().size();
        source.sendSuccess(() -> Component.literal(
                String.format(Locale.ROOT,
                        "[Overwatch Health] Quests=%d/%d (errors=%d) | Compat=%s | Heap=%d/%d MB | Sampling=%s | ServerTick P95=%.2fms (overruns=%d)",
                        snap.loadedQuests(), qSnap.quests().size(), reloadErrs,
                        snap.compatibility().toSummaryLine(),
                        snap.heapUsedMb(), snap.heapMaxMb(),
                        snap.active() ? "ON" : "OFF",
                        snap.serverTick().p95Ms(), snap.serverTick().overrunCount())
        ), false);
        return reloadErrs == 0 ? 1 : 0;
    }

    private static int executePerf(CommandSourceStack source) {
        OverwatchDiagnostics.DiagnosticSnapshot s = OverwatchDiagnostics.captureSnapshot();
        long hits = CacheLifecycleRegistry.totalHits();
        long misses = CacheLifecycleRegistry.totalMisses();
        long total = hits + misses;
        double hitRate = total > 0L ? (hits * 100.0D) / total : 0.0D;

        List<String> trackedMods = HorrorModCompatModule.getTrackedHorrorMods();
        Map<String, Integer> activeHorrorCounts = new TreeMap<>();
        int totalEntities = 0;
        int totalHorror = 0;
        for (ServerLevel level : source.getServer().getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                totalEntities++;
                ResourceLocation key = NativeObjectiveEvaluator.resolveEntityKey(entity.getType());
                if (key != null && trackedMods.contains(key.getNamespace())) {
                    totalHorror++;
                    activeHorrorCounts.merge(key.getNamespace(), 1, Integer::sum);
                }
            }
        }

        int simDist = source.getServer().getPlayerList().getSimulationDistance();
        PackGuardrails.Advisory advisory = PackGuardrails.evaluate(simDist);
        boolean stareActive = LurkerEquipmentMixinPlugin.isIsolationInstalled();

        final int fTotalEntities = totalEntities;
        final int fTotalHorror = totalHorror;
        source.sendSuccess(() -> Component.literal(String.format(Locale.ROOT,
                "[SWCore Perf] stareIsolation=%s | sampling=%s | serverTickP95=%.2fms | questEvalP95=%.3fms | lookupCache=%d/%d (%.1f%% hit) | entities=%d (horror=%d) | simDist=%d | heap=%d/%dMB",
                stareActive ? "ACTIVE" : "INACTIVE",
                s.active() ? "ON" : "OFF",
                s.serverTick().p95Ms(),
                s.questEval().p95Ms(),
                hits, total, hitRate,
                fTotalEntities, fTotalHorror,
                simDist,
                s.heapUsedMb(), s.heapMaxMb()
        )), false);

        if (!activeHorrorCounts.isEmpty()) {
            source.sendSuccess(() -> Component.literal("[SWCore Perf] Horror entities by mod: " + activeHorrorCounts), false);
        }
        if (advisory.hasWarnings()) {
            for (String w : advisory.warnings()) {
                source.sendSuccess(() -> Component.literal("[SWCore Perf Advisory] " + w), false);
            }
        } else {
            source.sendSuccess(() -> Component.literal("[SWCore Perf Advisory] Host guardrails OK (no warnings)."), false);
        }
        return 1;
    }

    private static int executeDiagnosticsStatus(CommandSourceStack source) {
        OverwatchDiagnostics.DiagnosticSnapshot s = OverwatchDiagnostics.captureSnapshot();
        source.sendSuccess(() -> Component.literal(String.format(Locale.ROOT,
                "[Overwatch Diagnostics] active=%s | serverTick(n=%d, p50=%.2fms, p95=%.2fms, p99=%.2fms, overruns=%d) | frame(n=%d, p95=%.2fms, p99=%.2fms) | questEval(n=%d, p95=%.3fms) | heap=%d/%d MB",
                s.active(),
                s.serverTick().windowSize(), s.serverTick().medianMs(), s.serverTick().p95Ms(), s.serverTick().p99Ms(), s.serverTick().overrunCount(),
                s.frameTime().windowSize(), s.frameTime().p95Ms(), s.frameTime().p99Ms(),
                s.questEval().windowSize(), s.questEval().p95Ms(),
                s.heapUsedMb(), s.heapMaxMb()
        )), false);
        return 1;
    }

    private static int executeDiagnosticsStart(CommandSourceStack source) {
        OverwatchDiagnostics.setActive(true);
        source.sendSuccess(() -> Component.literal("[Overwatch Diagnostics] Sampling started."), false);
        return 1;
    }

    private static int executeDiagnosticsStop(CommandSourceStack source) {
        OverwatchDiagnostics.setActive(false);
        source.sendSuccess(() -> Component.literal("[Overwatch Diagnostics] Sampling stopped."), false);
        return 1;
    }

    private static int executeDiagnosticsExport(CommandSourceStack source) {
        try {
            Path outDir = FMLPaths.GAMEDIR.get().resolve("stillwatchingcore-diagnostics");
            DiagnosticsExporter.ExportResult res = DiagnosticsExporter.export(outDir, OverwatchDiagnostics.captureSnapshot());
            source.sendSuccess(() -> Component.literal(
                    "[Overwatch Diagnostics] Exported JSON & CSV to " + res.jsonPath().getParent().getFileName() + "/" + res.jsonPath().getFileName()
            ), false);
            return 1;
        } catch (Exception e) {
            source.sendFailure(Component.literal("[Overwatch Diagnostics] Export failed: " + e.getMessage()));
            return 0;
        }
    }
}
