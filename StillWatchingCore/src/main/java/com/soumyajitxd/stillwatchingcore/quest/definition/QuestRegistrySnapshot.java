/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.definition;

import net.minecraft.resources.ResourceLocation;
import com.soumyajitxd.stillwatchingcore.quest.objective.QuestObjectiveType;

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
    private final Map<ResourceLocation, List<QuestDefinition>> requiredQuestsByChapter;
    private final Map<ResourceLocation, List<QuestDefinition>> dependentsByQuest;
    private final Map<ResourceLocation, List<QuestObjectiveRef>> objectivesByType;
    private final Map<ResourceLocation, List<QuestObjectiveRef>> objectivesByAdvancement;
    private final Map<String, List<QuestObjectiveRef>> objectivesByAction;
    private final Map<ResourceLocation, List<QuestObjectiveRef>> objectivesByDimension;
    private final Map<ResourceLocation, List<QuestObjectiveRef>> objectivesByCraftItem;
    private final List<QuestObjectiveRef> wildcardCraftObjectives;
    private final Map<ResourceLocation, List<QuestObjectiveRef>> objectivesBySmeltItem;
    private final List<QuestObjectiveRef> wildcardSmeltObjectives;
    private final Map<ResourceLocation, List<QuestObjectiveRef>> objectivesByKillEntity;
    private final List<QuestObjectiveRef> wildcardKillObjectives;
    private final Map<ResourceLocation, List<QuestObjectiveRef>> objectivesByBreakBlock;
    private final List<QuestObjectiveRef> wildcardBreakObjectives;
    private final Map<ResourceLocation, List<QuestObjectiveRef>> objectivesByPlaceBlock;
    private final List<QuestObjectiveRef> wildcardPlaceObjectives;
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

        this.questsByChapter = freezeIndex(byChapter);
        Map<ResourceLocation, List<QuestDefinition>> requiredByChapter = new LinkedHashMap<>();
        questsByChapter.forEach((chapter, definitions) -> {
            List<QuestDefinition> required = definitions.stream().filter(quest -> !quest.optional()).toList();
            requiredByChapter.put(chapter, required.isEmpty() ? definitions : required);
        });
        this.requiredQuestsByChapter = Collections.unmodifiableMap(requiredByChapter);

        Map<ResourceLocation, List<QuestDefinition>> dependents = new LinkedHashMap<>();
        Map<ResourceLocation, List<QuestObjectiveRef>> byType = new LinkedHashMap<>();
        Map<ResourceLocation, List<QuestObjectiveRef>> byAdvancement = new LinkedHashMap<>();
        Map<String, List<QuestObjectiveRef>> byAction = new LinkedHashMap<>();
        Map<ResourceLocation, List<QuestObjectiveRef>> byDimension = new LinkedHashMap<>();
        Map<ResourceLocation, List<QuestObjectiveRef>> byCraft = new LinkedHashMap<>();
        List<QuestObjectiveRef> wildCraft = new ArrayList<>();
        Map<ResourceLocation, List<QuestObjectiveRef>> bySmelt = new LinkedHashMap<>();
        List<QuestObjectiveRef> wildSmelt = new ArrayList<>();
        Map<ResourceLocation, List<QuestObjectiveRef>> byKill = new LinkedHashMap<>();
        List<QuestObjectiveRef> wildKill = new ArrayList<>();
        Map<ResourceLocation, List<QuestObjectiveRef>> byBreak = new LinkedHashMap<>();
        List<QuestObjectiveRef> wildBreak = new ArrayList<>();
        Map<ResourceLocation, List<QuestObjectiveRef>> byPlace = new LinkedHashMap<>();
        List<QuestObjectiveRef> wildPlace = new ArrayList<>();
        for (QuestDefinition quest : this.quests) {
            for (ResourceLocation depId : quest.dependencies()) {
                dependents.computeIfAbsent(depId, ignored -> new ArrayList<>()).add(quest);
            }
            for (ObjectiveDefinition obj : quest.objectives()) {
                QuestObjectiveRef ref = new QuestObjectiveRef(quest, obj);
                ResourceLocation type = obj.type();
                byType.computeIfAbsent(type, ignored -> new ArrayList<>()).add(ref);
                if (QuestObjectiveType.ADVANCEMENT.equals(type) && obj.advancement() != null) {
                    byAdvancement.computeIfAbsent(obj.advancement(), ignored -> new ArrayList<>()).add(ref);
                } else if (QuestObjectiveType.VISIT_DIMENSION.equals(type) && obj.dimension() != null) {
                    byDimension.computeIfAbsent(obj.dimension(), ignored -> new ArrayList<>()).add(ref);
                } else if (QuestObjectiveType.INTERACT_ACTION.equals(type) && obj.action() != null) {
                    byAction.computeIfAbsent(obj.action(), ignored -> new ArrayList<>()).add(ref);
                } else if (QuestObjectiveType.CRAFT_ITEM.equals(type)) {
                    indexItemObjective(ref, obj, byCraft, wildCraft);
                } else if (QuestObjectiveType.SMELT_ITEM.equals(type)) {
                    indexItemObjective(ref, obj, bySmelt, wildSmelt);
                } else if (QuestObjectiveType.KILL_ENTITY.equals(type)) {
                    if (obj.hostilePolicy() || obj.entityTag() != null) {
                        wildKill.add(ref);
                    } else if (obj.entity() != null || !obj.entities().isEmpty()) {
                        indexKeys(ref, obj.entity(), obj.entities(), byKill);
                    } else {
                        wildKill.add(ref);
                    }
                } else if (QuestObjectiveType.BREAK_BLOCK.equals(type)) {
                    indexBlockObjective(ref, obj, byBreak, wildBreak);
                } else if (QuestObjectiveType.PLACE_BLOCK.equals(type)) {
                    indexBlockObjective(ref, obj, byPlace, wildPlace);
                }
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
        this.objectivesByAdvancement = freezeIndex(byAdvancement);
        this.objectivesByAction = freezeIndex(byAction);
        this.objectivesByDimension = freezeIndex(byDimension);
        this.objectivesByCraftItem = freezeIndex(byCraft);
        this.wildcardCraftObjectives = List.copyOf(wildCraft);
        this.objectivesBySmeltItem = freezeIndex(bySmelt);
        this.wildcardSmeltObjectives = List.copyOf(wildSmelt);
        this.objectivesByKillEntity = freezeIndex(byKill);
        this.wildcardKillObjectives = List.copyOf(wildKill);
        this.objectivesByBreakBlock = freezeIndex(byBreak);
        this.wildcardBreakObjectives = List.copyOf(wildBreak);
        this.objectivesByPlaceBlock = freezeIndex(byPlace);
        this.wildcardPlaceObjectives = List.copyOf(wildPlace);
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

    public List<QuestDefinition> questsRequiredForChapter(ResourceLocation chapterId) {
        return requiredQuestsByChapter.getOrDefault(chapterId, List.of());
    }

    public List<QuestDefinition> directDependents(ResourceLocation questId) {
        return dependentsByQuest.getOrDefault(questId, List.of());
    }

    public List<QuestObjectiveRef> objectivesOfType(ResourceLocation objectiveType) {
        return objectivesByType.getOrDefault(objectiveType, List.of());
    }

    private static <K, V> Map<K, List<V>> freezeIndex(Map<K, List<V>> index) {
        Map<K, List<V>> frozen = new LinkedHashMap<>();
        index.forEach((key, value) -> frozen.put(key, List.copyOf(value)));
        return Collections.unmodifiableMap(frozen);
    }

    public List<QuestObjectiveRef> objectivesForAdvancement(ResourceLocation advancement) {
        return objectivesByAdvancement.getOrDefault(advancement, List.of());
    }

    public List<QuestObjectiveRef> objectivesForDimension(ResourceLocation dimension) {
        return objectivesByDimension.getOrDefault(dimension, List.of());
    }

    public List<QuestObjectiveRef> objectivesForAction(String action) {
        return objectivesByAction.getOrDefault(action, List.of());
    }

    public List<QuestObjectiveRef> objectivesForCraftItem(@Nullable ResourceLocation itemKey) {
        return itemKey == null ? List.of() : objectivesByCraftItem.getOrDefault(itemKey, List.of());
    }

    public List<QuestObjectiveRef> wildcardCraftObjectives() {
        return wildcardCraftObjectives;
    }

    public List<QuestObjectiveRef> objectivesForSmeltItem(@Nullable ResourceLocation itemKey) {
        return itemKey == null ? List.of() : objectivesBySmeltItem.getOrDefault(itemKey, List.of());
    }

    public List<QuestObjectiveRef> wildcardSmeltObjectives() {
        return wildcardSmeltObjectives;
    }

    public List<QuestObjectiveRef> objectivesForKillEntity(@Nullable ResourceLocation entityKey) {
        return entityKey == null ? List.of() : objectivesByKillEntity.getOrDefault(entityKey, List.of());
    }

    public List<QuestObjectiveRef> wildcardKillObjectives() {
        return wildcardKillObjectives;
    }

    public List<QuestObjectiveRef> objectivesForBreakBlock(@Nullable ResourceLocation blockKey) {
        return blockKey == null ? List.of() : objectivesByBreakBlock.getOrDefault(blockKey, List.of());
    }

    public List<QuestObjectiveRef> wildcardBreakObjectives() {
        return wildcardBreakObjectives;
    }

    public List<QuestObjectiveRef> objectivesForPlaceBlock(@Nullable ResourceLocation blockKey) {
        return blockKey == null ? List.of() : objectivesByPlaceBlock.getOrDefault(blockKey, List.of());
    }

    public List<QuestObjectiveRef> wildcardPlaceObjectives() {
        return wildcardPlaceObjectives;
    }

    private static void indexItemObjective(
            QuestObjectiveRef ref,
            ObjectiveDefinition obj,
            Map<ResourceLocation, List<QuestObjectiveRef>> byItem,
            List<QuestObjectiveRef> wildcard
    ) {
        if (obj.anyItem() || obj.itemTag() != null || obj.potion() != null || obj.minEnchantLevel() > 0) {
            wildcard.add(ref);
            return;
        }
        if (obj.item() == null && obj.items().isEmpty()) {
            wildcard.add(ref);
        } else {
            indexKeys(ref, obj.item(), obj.items(), byItem);
        }
    }

    private static void indexKeys(QuestObjectiveRef ref, @Nullable ResourceLocation single,
                                  List<ResourceLocation> alternatives,
                                  Map<ResourceLocation, List<QuestObjectiveRef>> index) {
        if (single != null) {
            index.computeIfAbsent(single, ignored -> new ArrayList<>()).add(ref);
        }
        for (int i = 0; i < alternatives.size(); i++) {
            ResourceLocation key = alternatives.get(i);
            if (!key.equals(single) && alternatives.indexOf(key) == i) {
                index.computeIfAbsent(key, ignored -> new ArrayList<>()).add(ref);
            }
        }
    }

    private static void indexBlockObjective(
            QuestObjectiveRef ref,
            ObjectiveDefinition obj,
            Map<ResourceLocation, List<QuestObjectiveRef>> byBlock,
            List<QuestObjectiveRef> wildcard
    ) {
        if (obj.blockTag() != null || obj.block() == null) {
            wildcard.add(ref);
            return;
        }
        byBlock.computeIfAbsent(obj.block(), ignored -> new ArrayList<>()).add(ref);
    }

    public List<String> validationWarnings() {
        return validationWarnings;
    }

    public boolean isEmpty() {
        return quests.isEmpty();
    }
}
