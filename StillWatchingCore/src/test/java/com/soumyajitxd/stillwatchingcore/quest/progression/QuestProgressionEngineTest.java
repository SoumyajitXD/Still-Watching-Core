package com.soumyajitxd.stillwatchingcore.quest.progression;

import com.soumyajitxd.stillwatchingcore.quest.definition.ChapterDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.DependencyMode;
import com.soumyajitxd.stillwatchingcore.quest.definition.ObjectiveDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestIcon;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestLayout;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestNodeStyle;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot;
import com.soumyajitxd.stillwatchingcore.quest.definition.RewardDefinition;
import com.soumyajitxd.stillwatchingcore.quest.objective.QuestObjectiveType;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestProgressionEngineTest {
    private static final ResourceLocation CH = new ResourceLocation("stillwatchingcore", "ch1");
    private static final ResourceLocation Q1 = new ResourceLocation("stillwatchingcore", "q1");
    private static final ResourceLocation Q2 = new ResourceLocation("stillwatchingcore", "q2");
    private static final ResourceLocation Q3 = new ResourceLocation("stillwatchingcore", "q3");

    private static QuestDefinition quest(ResourceLocation id, List<ResourceLocation> deps, DependencyMode mode, long target, ResourceLocation type) {
        ObjectiveDefinition obj = new ObjectiveDefinition(
                "obj", type, target, false, "obj",
                new ResourceLocation("minecraft", "oak_log"), List.of(), null, null, 0,
                null, List.of(), null, false, false,
                null, null, null, null, null, Map.of(), null, false
        );
        return new QuestDefinition(
                id, CH, id.getPath(), "", "",
                QuestIcon.item(new ResourceLocation("minecraft", "oak_log")),
                deps, mode, List.of(obj),
                List.of(RewardDefinition.xpPoints("xp", 25)),
                new QuestLayout(0, 0, 1.0, QuestNodeStyle.STANDARD),
                false, false, false, null
        );
    }

    private static QuestRegistrySnapshot buildSnapshot() {
        ChapterDefinition ch = new ChapterDefinition(CH, 0, "Ch1", "", QuestIcon.item(new ResourceLocation("minecraft", "book")), null, null);
        QuestDefinition q1 = quest(Q1, List.of(), DependencyMode.ALL, 5L, QuestObjectiveType.KILL_ENTITY);
        QuestDefinition q2 = quest(Q2, List.of(Q1), DependencyMode.ALL, 16L, QuestObjectiveType.INVENTORY_COUNT);
        QuestDefinition q3 = quest(Q3, List.of(Q1, Q2), DependencyMode.ANY, 1L, QuestObjectiveType.INVENTORY_COUNT);
        return new QuestRegistrySnapshot(1, List.of(ch), List.of(q1, q2, q3), List.of());
    }

    @Test
    void progressionLifecycleUnlocksCompletesAndPreventsRegression() {
        QuestRegistrySnapshot snap = buildSnapshot();
        PlayerQuestData p1 = new PlayerQuestData(UUID.randomUUID());
        PlayerQuestData p2 = new PlayerQuestData(UUID.randomUUID());

        assertEquals(QuestState.AVAILABLE, QuestProgressionEngine.getQuestState(snap, p1, snap.getQuest(Q1)));
        assertEquals(QuestState.LOCKED, QuestProgressionEngine.getQuestState(snap, p1, snap.getQuest(Q2)));

        // Locked quest cannot gain progress
        ProgressDelta lockedDelta = QuestProgressionEngine.addObjectiveProgress(snap, p1, Q2, "obj", 10L, QuestProgressionEngine.StateObjectiveEvaluator.NONE);
        assertFalse(lockedDelta.isDirty());

        // Increment Q1 partially -> IN_PROGRESS
        ProgressDelta d1 = QuestProgressionEngine.addObjectiveProgress(snap, p1, Q1, "obj", 3L, QuestProgressionEngine.StateObjectiveEvaluator.NONE);
        assertTrue(d1.isDirty());
        assertEquals(QuestState.IN_PROGRESS, QuestProgressionEngine.getQuestState(snap, p1, snap.getQuest(Q1)));

        // Complete Q1 -> cascades to Q2 (pre-satisfied 16 logs) -> cascades to Q3 (ANY)
        ProgressDelta d2 = QuestProgressionEngine.addObjectiveProgress(snap, p1, Q1, "obj", 99L, (q, o) -> 16L);
        assertEquals(5L, p1.getRecord(Q1).getObjectiveProgress("obj"));
        assertTrue(p1.getRecord(Q1).isCompleted());
        assertTrue(p1.getRecord(Q2).isCompleted());
        assertTrue(p1.getRecord(Q3).isCompleted());
        assertTrue(d2.getNewlyCompletedQuests().containsAll(List.of(Q1, Q2, Q3)));

        // Idempotency: repeated update on completed quest does nothing and does not regress
        ProgressDelta repeat = QuestProgressionEngine.setObjectiveProgress(snap, p1, Q2, "obj", 0L, QuestProgressionEngine.StateObjectiveEvaluator.NONE);
        assertFalse(repeat.isDirty());
        assertEquals(QuestState.COMPLETED, QuestProgressionEngine.getQuestState(snap, p1, snap.getQuest(Q2)));

        // Player isolation
        assertEquals(QuestState.AVAILABLE, QuestProgressionEngine.getQuestState(snap, p2, snap.getQuest(Q1)));
    }

    @Test
    void secondAnyPrerequisiteDoesNotReemitUnlockOrReevaluateState() {
        ChapterDefinition chapter = new ChapterDefinition(CH, 0, "Chapter", "",
                QuestIcon.item(new ResourceLocation("minecraft:book")), null, null);
        QuestRegistrySnapshot snapshot = new QuestRegistrySnapshot(1, List.of(chapter), List.of(
                quest(Q1, List.of(), DependencyMode.ALL, 1, QuestObjectiveType.KILL_ENTITY),
                quest(Q2, List.of(), DependencyMode.ALL, 1, QuestObjectiveType.KILL_ENTITY),
                quest(Q3, List.of(Q1, Q2), DependencyMode.ANY, 16, QuestObjectiveType.INVENTORY_COUNT)
        ), List.of());
        PlayerQuestData player = new PlayerQuestData(UUID.randomUUID());

        ProgressDelta first = QuestProgressionEngine.addObjectiveProgress(
                snapshot, player, Q1, "obj", 1, (q, obj) -> 0);
        assertEquals(List.of(Q3), List.copyOf(first.getNewlyUnlockedQuests()));
        assertNull(player.getRecord(Q3), "Zero-valued state should not allocate a persistent record");

        ProgressDelta second = QuestProgressionEngine.addObjectiveProgress(snapshot, player, Q2, "obj", 1, (q, obj) -> {
            throw new AssertionError("An already unlocked dependent was re-evaluated");
        });
        assertTrue(second.getNewlyUnlockedQuests().isEmpty());
        assertEquals(QuestState.AVAILABLE, QuestProgressionEngine.getQuestState(snapshot, player, snapshot.getQuest(Q3)));
    }

    @Test
    void earnedAdvancementCompletesWhenPrerequisiteUnlocksOrOnLoginReconciliation() {
        ChapterDefinition ch = new ChapterDefinition(CH, 0, "Ch1", "", QuestIcon.item(new ResourceLocation("minecraft", "book")), null, null);
        QuestDefinition prerequisite = quest(Q1, List.of(), DependencyMode.ALL, 1, QuestObjectiveType.KILL_ENTITY);
        QuestDefinition advancementQuest = quest(Q2, List.of(Q1), DependencyMode.ALL, 1, QuestObjectiveType.ADVANCEMENT);
        QuestRegistrySnapshot snap = new QuestRegistrySnapshot(1, List.of(ch), List.of(prerequisite, advancementQuest), List.of());
        QuestProgressionEngine.StateObjectiveEvaluator earned = (q, o) -> QuestObjectiveType.ADVANCEMENT.equals(o.type()) ? 1 : 0;

        PlayerQuestData unlocking = new PlayerQuestData(UUID.randomUUID());
        QuestProgressionEngine.addObjectiveProgress(snap, unlocking, Q1, "obj", 1, earned);
        assertTrue(unlocking.getRecord(Q2).isCompleted());

        PlayerQuestData returning = new PlayerQuestData(UUID.randomUUID());
        returning.getOrCreateRecord(Q1).markCompleted(1);
        QuestProgressionEngine.evaluateAllUnlockedStateObjectives(snap, returning, earned);
        assertTrue(returning.getRecord(Q2).isCompleted());
        assertFalse(QuestProgressionEngine.evaluateAllUnlockedStateObjectives(snap, returning, earned).isDirty());
    }
}
