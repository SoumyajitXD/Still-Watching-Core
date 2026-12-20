/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.definition;

import com.soumyajitxd.stillwatchingcore.quest.objective.QuestObjectiveType;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestRegistrySnapshotDispatchTest {
    @Test
    void indexesAlternativesOnceAndRetainsTagAndHostileFallbacks() {
        ResourceLocation chapterId = new ResourceLocation("stillwatchingcore:chapter");
        ResourceLocation planks = new ResourceLocation("minecraft:oak_planks");
        ResourceLocation zombie = new ResourceLocation("minecraft:zombie");
        ResourceLocation nether = new ResourceLocation("minecraft:the_nether");
        QuestIcon icon = QuestIcon.item(planks);
        ChapterDefinition chapter = new ChapterDefinition(chapterId, 0, "Chapter", "", icon, null, null);
        ObjectiveDefinition exactCraft = new ObjectiveDefinition(
                "exact", QuestObjectiveType.CRAFT_ITEM, 2, false, "Craft", planks, List.of(planks, planks),
                null, null, 0, null, List.of(), null, false, false, null,
                null, null, null, null, Map.of(), null, false);
        ObjectiveDefinition taggedCraft = new ObjectiveDefinition(
                "tag", QuestObjectiveType.CRAFT_ITEM, 4, false, "Craft", null, List.of(),
                new ResourceLocation("minecraft:planks"), null, 0, null, List.of(), null, false, false, null,
                null, null, null, null, Map.of(), null, false);
        ObjectiveDefinition exactKill = new ObjectiveDefinition(
                "kill", QuestObjectiveType.KILL_ENTITY, 1, false, "Kill", null, List.of(),
                null, null, 0, zombie, List.of(zombie), null, false, false, null,
                null, null, null, null, Map.of(), null, false);
        ObjectiveDefinition hostileKill = new ObjectiveDefinition(
                "hostile", QuestObjectiveType.KILL_ENTITY, 1, false, "Kill", null, List.of(),
                null, null, 0, null, List.of(), null, true, true, null,
                null, null, null, null, Map.of(), null, false);
        ObjectiveDefinition visit = new ObjectiveDefinition(
                "visit", QuestObjectiveType.VISIT_DIMENSION, 1, false, "Visit", null, List.of(),
                null, null, 0, null, List.of(), null, false, false, nether,
                null, null, null, null, Map.of(), null, false);
        QuestDefinition quest = new QuestDefinition(new ResourceLocation("stillwatchingcore:fixture"), chapterId, "Fixture",
                "", "", icon, List.of(), DependencyMode.ALL, List.of(exactCraft, taggedCraft, exactKill, hostileKill, visit),
                List.of(), new QuestLayout(0, 0, 1, QuestNodeStyle.STANDARD), false, false, false, null);

        var first = new QuestRegistrySnapshot(1, List.of(chapter), List.of(quest), List.of());
        assertEquals(List.of(new QuestObjectiveRef(quest, exactCraft)), first.objectivesForCraftItem(planks));
        assertEquals(List.of(new QuestObjectiveRef(quest, taggedCraft)), first.wildcardCraftObjectives());
        assertEquals(List.of(new QuestObjectiveRef(quest, exactKill)), first.objectivesForKillEntity(zombie));
        assertEquals(List.of(new QuestObjectiveRef(quest, hostileKill)), first.wildcardKillObjectives());
        assertEquals(List.of(new QuestObjectiveRef(quest, visit)), first.objectivesForDimension(nether));
        assertTrue(first.objectivesForDimension(new ResourceLocation("minecraft:overworld")).isEmpty());

        var reloaded = new QuestRegistrySnapshot(2, List.of(chapter), List.of(), List.of());
        assertTrue(reloaded.objectivesForCraftItem(planks).isEmpty());
        assertTrue(reloaded.wildcardKillObjectives().isEmpty());
        assertTrue(reloaded.objectivesForDimension(nether).isEmpty());
    }
}
