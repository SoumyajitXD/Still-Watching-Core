/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.client;

import com.soumyajitxd.stillwatchingcore.client.render.QuestGraphMath;
import com.soumyajitxd.stillwatchingcore.quest.definition.ChapterDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot;
import com.soumyajitxd.stillwatchingcore.quest.progression.PlayerQuestData;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressRecord;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressionEngine;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestState;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Client-side synchronized cache of quest definitions, player progress, and per-chapter viewport state.
 */
public final class ClientQuestCache {
    public static final class ViewportState {
        public double panX;
        public double panY;
        public double zoom = 1.0;
    }

    private static QuestRegistrySnapshot snapshot = QuestRegistrySnapshot.EMPTY;
    private static PlayerQuestData playerData = new PlayerQuestData(new UUID(0L, 0L));
    private static long progressRevision = 0L;
    private static long summaryRevision = -1L;
    private static final Object2IntOpenHashMap<ResourceLocation> COMPLETED_BY_CHAPTER = new Object2IntOpenHashMap<>(8);
    private static int completedTotal;
    private static boolean anyUnclaimedRewards;
    private static final Map<ResourceLocation, ViewportState> CHAPTER_VIEWPORTS = new HashMap<>();
    @Nullable
    private static ResourceLocation lastSelectedChapterId;
    @Nullable
    private static ResourceLocation lastSelectedQuestId;
    @Nullable
    private static String lastFeedbackMessage;
    private static long lastFeedbackExpiresAtMs;

    private ClientQuestCache() {}

    public static synchronized void reset() {
        snapshot = QuestRegistrySnapshot.EMPTY;
        playerData = new PlayerQuestData(new UUID(0L, 0L));
        progressRevision++;
        COMPLETED_BY_CHAPTER.clear();
        summaryRevision = -1L;
        CHAPTER_VIEWPORTS.clear();
        lastSelectedChapterId = null;
        lastSelectedQuestId = null;
        lastFeedbackMessage = null;
        lastFeedbackExpiresAtMs = 0L;
    }

    public static synchronized void applyDefinitions(int revision, List<ChapterDefinition> chapters, List<QuestDefinition> quests) {
        reset();
        snapshot = new QuestRegistrySnapshot(revision, chapters, quests, List.of());
    }

    public static synchronized QuestRegistrySnapshot getSnapshot() {
        return snapshot;
    }

    public static synchronized PlayerQuestData getPlayerData() {
        return playerData;
    }

    public static synchronized void replacePlayerData(PlayerQuestData next) {
        playerData = next;
        progressRevision++;
    }

    public static synchronized long getProgressRevision() {
        return progressRevision;
    }

    public static synchronized void markProgressDirty() {
        progressRevision++;
    }

    public static synchronized ViewportState getOrCreateViewport(ResourceLocation chapterId) {
        return CHAPTER_VIEWPORTS.computeIfAbsent(chapterId, ignored -> new ViewportState());
    }

    public static synchronized void resetViewport(ResourceLocation chapterId) {
        ViewportState st = CHAPTER_VIEWPORTS.get(chapterId);
        if (st != null) {
            st.panX = 0.0;
            st.panY = 0.0;
            st.zoom = 1.0;
        }
    }

    public static synchronized void setViewport(ResourceLocation chapterId, double panX, double panY, double zoom) {
        ViewportState st = getOrCreateViewport(chapterId);
        st.panX = panX;
        st.panY = panY;
        st.zoom = QuestGraphMath.clampZoom(zoom);
    }

    @Nullable
    public static synchronized ResourceLocation getLastSelectedChapterId() {
        return lastSelectedChapterId;
    }

    public static synchronized void setLastSelectedChapterId(@Nullable ResourceLocation chapterId) {
        lastSelectedChapterId = chapterId;
    }

    @Nullable
    public static synchronized ResourceLocation getLastSelectedQuestId() {
        return lastSelectedQuestId;
    }

    public static synchronized void setLastSelectedQuestId(@Nullable ResourceLocation questId) {
        lastSelectedQuestId = questId;
    }

    public static synchronized void setFeedback(String message, long durationMs) {
        lastFeedbackMessage = message;
        lastFeedbackExpiresAtMs = System.currentTimeMillis() + durationMs;
    }

    @Nullable
    public static synchronized String getActiveFeedback() {
        if (lastFeedbackMessage != null && System.currentTimeMillis() <= lastFeedbackExpiresAtMs) {
            return lastFeedbackMessage;
        }
        lastFeedbackMessage = null;
        return null;
    }

    /** A single campaign traversal per progress revision serves the Archive header and all chapter rows. */
    private static void ensureProgressSummary() {
        if (summaryRevision == progressRevision) {
            return;
        }
        COMPLETED_BY_CHAPTER.clear();
        completedTotal = 0;
        anyUnclaimedRewards = false;
        for (QuestDefinition quest : snapshot.quests()) {
            QuestProgressRecord rec = playerData.getRecord(quest.id());
            if (rec != null && rec.isCompleted()) {
                completedTotal++;
                COMPLETED_BY_CHAPTER.addTo(quest.chapterId(), 1);
            }
            if (!anyUnclaimedRewards && QuestProgressionEngine.hasUnclaimedRewards(quest, rec)) {
                anyUnclaimedRewards = true;
            }
        }
        summaryRevision = progressRevision;
    }

    public static synchronized int countCompletedTotal() {
        ensureProgressSummary();
        return completedTotal;
    }

    public static synchronized int countCompletedInChapter(ResourceLocation chapterId) {
        ensureProgressSummary();
        return COMPLETED_BY_CHAPTER.getInt(chapterId);
    }

    public static synchronized boolean hasAnyUnclaimedRewards() {
        ensureProgressSummary();
        return anyUnclaimedRewards;
    }

    public static synchronized QuestState getQuestState(QuestDefinition quest) {
        return QuestProgressionEngine.getQuestState(snapshot, playerData, quest);
    }
}
