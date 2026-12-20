/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.client.render;

import com.soumyajitxd.stillwatchingcore.diagnostics.OverwatchDiagnostics;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot;
import com.soumyajitxd.stillwatchingcore.quest.progression.PlayerQuestData;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressRecord;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressionEngine;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestState;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Dirty-state-driven cache for Survivor's Archive search, state filtering, and
 * chapter geometry so the Archive can reuse chapter bounds, nodes and resolved edges.
 */
public final class ArchiveGraphCache {
    public enum FilterMode {
        ALL, AVAILABLE, UNCLAIMED, COMPLETED
    }

    public record SearchEntry(QuestDefinition quest, String normalizedText) {}

    public record FilteredNode(QuestDefinition quest, QuestState state, boolean unclaimed, boolean crossChapter) {}

    public record FilteredEdge(QuestDefinition from, QuestDefinition to, boolean fromCompleted) {}

    private QuestRegistrySnapshot searchSnapshot;
    private List<SearchEntry> searchIndex = List.of();

    private QuestRegistrySnapshot boardSnapshot;
    private final Map<ResourceLocation, QuestGraphMath.BoardBounds> boardBounds = new HashMap<>();

    private QuestRegistrySnapshot graphSnapshot;
    @Nullable
    private ResourceLocation graphChapterId;
    private FilterMode graphFilter;
    private long graphProgressRevision = -1L;
    private List<FilteredNode> filteredNodes = List.of();
    private List<FilteredEdge> filteredEdges = List.of();

    public List<QuestDefinition> search(QuestRegistrySnapshot snapshot, String normalizedQuery, int limit) {
        if (snapshot == null || snapshot.isEmpty() || normalizedQuery == null || normalizedQuery.isEmpty() || limit <= 0) {
            return List.of();
        }
        ensureSearchIndex(snapshot);
        List<QuestDefinition> matches = new ArrayList<>(Math.min(limit, 16));
        for (int i = 0, n = searchIndex.size(); i < n; i++) {
            SearchEntry entry = searchIndex.get(i);
            if (entry.normalizedText().contains(normalizedQuery)) {
                matches.add(entry.quest());
                if (matches.size() >= limit) {
                    break;
                }
            }
        }
        return matches;
    }

    private void ensureSearchIndex(QuestRegistrySnapshot snapshot) {
        if (this.searchSnapshot == snapshot) {
            return;
        }
        List<QuestDefinition> all = snapshot.quests();
        List<SearchEntry> entries = new ArrayList<>(all.size());
        for (int i = 0, n = all.size(); i < n; i++) {
            QuestDefinition q = all.get(i);
            String combined = (q.title() + "\n" + q.subtitle() + "\n" + q.description()).toLowerCase(Locale.ROOT);
            entries.add(new SearchEntry(q, combined));
        }
        this.searchIndex = List.copyOf(entries);
        this.searchSnapshot = snapshot;
    }

    public void ensureFilteredGraph(
            QuestRegistrySnapshot snapshot,
            @Nullable ResourceLocation chapterId,
            FilterMode filter,
            long progressRevision,
            PlayerQuestData data
    ) {
        if (this.graphSnapshot == snapshot
                && java.util.Objects.equals(this.graphChapterId, chapterId)
                && this.graphFilter == filter
                && this.graphProgressRevision == progressRevision) {
            OverwatchDiagnostics.recordArchiveCacheHit();
            return;
        }
        if (snapshot == null || chapterId == null) {
            this.filteredNodes = List.of();
            this.filteredEdges = List.of();
            this.graphSnapshot = snapshot;
            this.graphChapterId = chapterId;
            this.graphFilter = filter;
            this.graphProgressRevision = progressRevision;
            return;
        }

        List<QuestDefinition> chapterQuests = snapshot.questsInChapter(chapterId);
        List<FilteredNode> nodes = new ArrayList<>(chapterQuests.size());
        Map<ResourceLocation, FilteredNode> visible = new HashMap<>(chapterQuests.size() * 2);

        for (int i = 0, n = chapterQuests.size(); i < n; i++) {
            QuestDefinition q = chapterQuests.get(i);
            QuestState state = QuestProgressionEngine.getQuestState(snapshot, data, q);
            QuestProgressRecord rec = data.getRecord(q.id());
            boolean unclaimed = QuestProgressionEngine.hasUnclaimedRewards(q, rec);
            boolean matches = switch (filter) {
                case ALL -> true;
                case AVAILABLE -> state == QuestState.AVAILABLE || state == QuestState.IN_PROGRESS;
                case UNCLAIMED -> unclaimed;
                case COMPLETED -> state.isCompletedOrClaimed();
            };
            if (matches) {
                boolean crossChapter = false;
                for (ResourceLocation dependency : q.dependencies()) {
                    QuestDefinition prerequisite = snapshot.getQuest(dependency);
                    if (prerequisite != null && !prerequisite.chapterId().equals(chapterId)) {
                        crossChapter = true;
                        break;
                    }
                }
                FilteredNode node = new FilteredNode(q, state, unclaimed, crossChapter);
                nodes.add(node);
                visible.put(q.id(), node);
            }
        }

        List<FilteredEdge> edges = new ArrayList<>(nodes.size() * 2);
        for (int i = 0, n = nodes.size(); i < n; i++) {
            QuestDefinition q = nodes.get(i).quest();
            List<ResourceLocation> deps = q.dependencies();
            for (int j = 0, m = deps.size(); j < m; j++) {
                ResourceLocation depId = deps.get(j);
                FilteredNode dep = visible.get(depId);
                if (dep != null) {
                    edges.add(new FilteredEdge(dep.quest(), q, dep.state().isCompletedOrClaimed()));
                }
            }
        }

        OverwatchDiagnostics.recordArchiveRebuild();
        this.filteredNodes = List.copyOf(nodes);
        this.filteredEdges = List.copyOf(edges);
        this.graphSnapshot = snapshot;
        this.graphChapterId = chapterId;
        this.graphFilter = filter;
        this.graphProgressRevision = progressRevision;
    }

    /**
     * Full chapter geometry is independent of the progress snapshot and active filter.
     * The board covers straight connectors and node decorations with reserved padding.
     */
    public QuestGraphMath.BoardBounds boardBounds(QuestRegistrySnapshot snapshot, ResourceLocation chapterId) {
        if (boardSnapshot != snapshot) {
            boardBounds.clear();
            boardSnapshot = snapshot;
        }
        return boardBounds.computeIfAbsent(chapterId, id -> {
            List<QuestDefinition> quests = snapshot.questsInChapter(id);
            if (quests.isEmpty()) {
                return new QuestGraphMath.BoardBounds(-1, -1, 1, 1);
            }
            double minX = Double.POSITIVE_INFINITY;
            double minY = Double.POSITIVE_INFINITY;
            double maxX = Double.NEGATIVE_INFINITY;
            double maxY = Double.NEGATIVE_INFINITY;
            for (QuestDefinition quest : quests) {
                var layout = quest.layout();
                double extent = QuestGraphMath.boardNodeExtent(layout.size());
                minX = Math.min(minX, layout.x() - extent);
                minY = Math.min(minY, layout.y() - extent);
                maxX = Math.max(maxX, layout.x() + extent);
                maxY = Math.max(maxY, layout.y() + extent);
            }
            return new QuestGraphMath.BoardBounds(minX, minY, maxX, maxY);
        });
    }

    public List<FilteredNode> filteredNodes() {
        return filteredNodes;
    }

    public List<FilteredEdge> filteredEdges() {
        return filteredEdges;
    }
}
