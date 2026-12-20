/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.definition;

import com.soumyajitxd.stillwatchingcore.StillWatchingCore;
import com.soumyajitxd.stillwatchingcore.config.StillWatchingConfig;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Manages the active server-side {@link QuestRegistrySnapshot} and handles safe atomic reloads.
 * A failed reload preserves the previously active valid snapshot.
 */
public final class QuestRegistryManager {
    private static final String CHAPTERS_PATH = "quests/chapters";
    private static final String DEFINITIONS_PATH = "quests/definitions";

    private static final AtomicReference<QuestRegistrySnapshot> ACTIVE = new AtomicReference<>(QuestRegistrySnapshot.EMPTY);
    private static final AtomicInteger REVISION_COUNTER = new AtomicInteger(0);
    private static volatile List<String> lastReloadErrors = List.of();

    private QuestRegistryManager() {}

    public static QuestRegistrySnapshot getSnapshot() {
        return ACTIVE.get();
    }

    public static List<String> getLastReloadErrors() {
        return lastReloadErrors;
    }

    public static void clearServerSnapshot() {
        ACTIVE.set(QuestRegistrySnapshot.EMPTY);
        lastReloadErrors = List.of();
    }

    public static void setSnapshotForTesting(QuestRegistrySnapshot snapshot) {
        ACTIVE.set(snapshot == null ? QuestRegistrySnapshot.EMPTY : snapshot);
    }

    public static PreparableReloadListener createReloadListener(Runnable onReloadSuccess) {
        return (PreparableReloadListener.PreparationBarrier barrier,
                ResourceManager resourceManager,
                ProfilerFiller preparationsProfiler,
                ProfilerFiller applyProfiler,
                Executor backgroundExecutor,
                Executor gameExecutor) -> CompletableFuture.supplyAsync(
                () -> loadFromResources(resourceManager), backgroundExecutor
        ).thenCompose(barrier::wait).thenAcceptAsync(result -> {
            if (result.snapshot != null) {
                ACTIVE.set(result.snapshot);
                lastReloadErrors = List.of();
                StillWatchingCore.LOGGER.info(
                        "Loaded Still Watching Core quest registry rev {}: {} chapters, {} quests ({} warnings).",
                        result.snapshot.revision(),
                        result.snapshot.chapters().size(),
                        result.snapshot.quests().size(),
                        result.snapshot.validationWarnings().size()
                );
                for (String warning : result.snapshot.validationWarnings()) {
                    if (StillWatchingConfig.diagnosticLogging) {
                        StillWatchingCore.LOGGER.warn("Quest validation warning: {}", warning);
                    }
                }
                if (onReloadSuccess != null) {
                    onReloadSuccess.run();
                }
            } else {
                lastReloadErrors = result.errors;
                StillWatchingCore.LOGGER.error(
                        "Quest definition reload FAILED ({} errors); retaining previous snapshot rev {}.",
                        result.errors.size(), ACTIVE.get().revision()
                );
                for (String err : result.errors) {
                    StillWatchingCore.LOGGER.error("Quest validation error: {}", err);
                }
            }
        }, gameExecutor);
    }

    private static LoadOutcome loadFromResources(ResourceManager manager) {
        List<String> errors = new ArrayList<>();
        List<ChapterDefinition> chapters = new ArrayList<>();
        List<QuestDefinition> quests = new ArrayList<>();

        Map<ResourceLocation, Resource> chapterResources = manager.listResources(
                CHAPTERS_PATH, rl -> rl.getNamespace().equals(StillWatchingCore.MODID) && rl.getPath().endsWith(".json")
        );
        for (var entry : chapterResources.entrySet()) {
            try (InputStream input = entry.getValue().open()) {
                String json = new String(input.readAllBytes(), StandardCharsets.UTF_8);
                chapters.add(QuestDefinitionParser.parseChapter(json, entry.getKey().toString()));
            } catch (IOException | RuntimeException e) {
                errors.add("Failed parsing chapter " + entry.getKey() + ": " + e.getMessage());
            }
        }

        Map<ResourceLocation, Resource> questResources = manager.listResources(
                DEFINITIONS_PATH, rl -> rl.getNamespace().equals(StillWatchingCore.MODID) && rl.getPath().endsWith(".json")
        );
        for (var entry : questResources.entrySet()) {
            try (InputStream input = entry.getValue().open()) {
                String json = new String(input.readAllBytes(), StandardCharsets.UTF_8);
                quests.add(QuestDefinitionParser.parseQuest(json, entry.getKey().toString()));
            } catch (IOException | RuntimeException e) {
                errors.add("Failed parsing quest " + entry.getKey() + ": " + e.getMessage());
            }
        }

        if (!errors.isEmpty() && StillWatchingConfig.strictValidationMode) {
            return new LoadOutcome(null, List.copyOf(errors));
        }

        QuestDefinitionValidator.RegistryLookup lookup = new QuestDefinitionValidator.RegistryLookup() {
            @Override
            public boolean itemExists(ResourceLocation id) {
                return ForgeRegistries.ITEMS.containsKey(id);
            }

            @Override
            public boolean entityExists(ResourceLocation id) {
                return ForgeRegistries.ENTITY_TYPES.containsKey(id);
            }

            @Override
            public boolean blockExists(ResourceLocation id) {
                return ForgeRegistries.BLOCKS.containsKey(id);
            }
        };

        QuestDefinitionValidator.ValidationResult validation = QuestDefinitionValidator.validate(chapters, quests, lookup);
        if (!validation.isValid()) {
            errors.addAll(validation.errors());
            return new LoadOutcome(null, List.copyOf(errors));
        }

        int rev = REVISION_COUNTER.incrementAndGet();
        QuestRegistrySnapshot snapshot = new QuestRegistrySnapshot(rev, chapters, quests, validation.warnings());
        return new LoadOutcome(snapshot, List.of());
    }

    private record LoadOutcome(QuestRegistrySnapshot snapshot, List<String> errors) {}
}
