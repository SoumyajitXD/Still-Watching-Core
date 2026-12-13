/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.definition;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Immutable, validated, and indexed quest registry snapshot.
 */
public final class QuestRegistrySnapshot {
    public static final QuestRegistrySnapshot EMPTY = new QuestRegistrySnapshot(
            0, List.of(), List.of(), List.of()
    );

    private final int revision;
    private final List<ChapterDefinition> chapters;
    private final Map<ResourceLocation, ChapterDefinition> chaptersById;
    private final List<QuestDefinition> quests;
    private final Map<ResourceLocation, QuestDefinition> questsById;
    private final Map<ResourceLocation, List<QuestDefinition>> questsByChapter;
    private final Map<ResourceLocation, List<QuestDefinition>> dependentsByQuest;
    private final Map<ResourceLocation, List<QuestObjectiveRef>> objectivesByType;
    private final List<String> validationWarnings;

    public QuestRegistrySnapshot(
            int revision,
            List<ChapterDefinition> chapters,
            List<QuestDefinition> quests,
            List<String> validationWarnings
    ) {
        this.revision = revision;

        List<ChapterDefinition> sortedChapters = new ArrayList<>(chapters);
        sortedChapters.sort(Comparator.comparingInt(ChapterDefinition::orderIndex)
                .thenComparing(c -> c.id().toString()));
        this.chapters = List.copyOf(sortedChapters);

        Map<ResourceLocation, ChapterDefinition> chapterMap = new LinkedHashMap<>();
        Map<ResourceLocation, Integer> chapterOrder = new LinkedHashMap<>();
        for (int i = 0; i < this.chapters.size(); i++) {
            ChapterDefinition chapter = this.chapters.get(i);
            chapterMap.put(chapter.id(), chapter);
            chapterOrder.put(chapter.id(), i);
        }
        this.chaptersById = Collections.unmodifiableMap(chapterMap);

        List<QuestDefinition> sortedQuests = new ArrayList<>(quests);
        sortedQuests.sort(Comparator
                .comparingInt((QuestDefinition q) -> chapterOrder.getOrDefault(q.chapterId(), Integer.MAX_VALUE))
                .thenComparing(q -> q.id().toString()));
        this.quests = List.copyOf(sortedQuests);

        Map<ResourceLocation, QuestDefinition> questMap = new LinkedHashMap<>();
        Map<ResourceLocation, List<QuestDefinition>> byChapter = new LinkedHashMap<>();
        for (ChapterDefinition ch : this.chapters) {
            byChapter.put(ch.id(), new ArrayList<>());
        }
        for (QuestDefinition quest : this.quests) {
            questMap.put(quest.id(), quest);
            byChapter.computeIfAbsent(quest.chapterId(), ignored -> new ArrayList<>()).add(quest);
        }
        this.questsById = Collections.unmodifiableMap(questMap);

        Map<ResourceLocation, List<QuestDefinition>> frozenByChapter = new LinkedHashMap<>();
        for (var entry : byChapter.entrySet()) {
            frozenByChapter.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        this.questsByChapter = Collections.unmodifiableMap(frozenByChapter);

        Map<ResourceLocation, List<QuestDefinition>> dependents = new LinkedHashMap<>();
        Map<ResourceLocation, List<QuestObjectiveRef>> byType = new LinkedHashMap<>();
        for (QuestDefinition quest : this.quests) {
            for (ResourceLocation depId : quest.dependencies()) {
                dependents.computeIfAbsent(depId, ignored -> new ArrayList<>()).add(quest);
            }
            for (ObjectiveDefinition obj : quest.objectives()) {
                byType.computeIfAbsent(obj.type(), ignored -> new ArrayList<>())
                        .add(new QuestObjectiveRef(quest, obj));
            }
        }

        Map<ResourceLocation, List<QuestDefinition>> frozenDependents = new LinkedHashMap<>();
        for (var entry : dependents.entrySet()) {
            frozenDependents.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        this.dependentsByQuest = Collections.unmodifiableMap(frozenDependents);

        Map<ResourceLocation, List<QuestObjectiveRef>> frozenByType = new LinkedHashMap<>();
        for (var entry : byType.entrySet()) {
            frozenByType.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        this.objectivesByType = Collections.unmodifiableMap(frozenByType);
        this.validationWarnings = validationWarnings == null ? List.of() : List.copyOf(validationWarnings);
    }

    public int revision() {
        return revision;
    }

    public List<ChapterDefinition> chapters() {
        return chapters;
    }

    @Nullable
    public ChapterDefinition getChapter(ResourceLocation id) {
        return chaptersById.get(id);
    }

    public List<QuestDefinition> quests() {
        return quests;
    }

    @Nullable
    public QuestDefinition getQuest(ResourceLocation id) {
        return questsById.get(id);
    }

    public List<QuestDefinition> questsInChapter(ResourceLocation chapterId) {
        return questsByChapter.getOrDefault(chapterId, List.of());
    }

    public List<QuestDefinition> directDependents(ResourceLocation questId) {
        return dependentsByQuest.getOrDefault(questId, List.of());
    }

    public List<QuestObjectiveRef> objectivesOfType(ResourceLocation objectiveType) {
        return objectivesByType.getOrDefault(objectiveType, List.of());
    }

    public List<String> validationWarnings() {
        return validationWarnings;
    }

    public boolean isEmpty() {
        return quests.isEmpty();
    }
}
