/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.progression;

import com.soumyajitxd.stillwatchingcore.quest.definition.DependencyMode;
import com.soumyajitxd.stillwatchingcore.quest.definition.ObjectiveDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot;
import com.soumyajitxd.stillwatchingcore.quest.definition.RewardDefinition;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;

/**
 * Deterministic, server-authoritative quest lifecycle engine.
 */
public final class QuestProgressionEngine {
    /**
     * Evaluates state-based objectives (e.g. inventory, equipment, advancement, dimension)
     * when a quest becomes newly unlocked. Returns current absolute progress in [0, target].
     */
    @FunctionalInterface
    public interface StateObjectiveEvaluator {
        long evaluate(QuestDefinition quest, ObjectiveDefinition objective);

        StateObjectiveEvaluator NONE = (quest, objective) -> 0L;
    }

    private QuestProgressionEngine() {}

    public static boolean areDependenciesSatisfied(
            QuestRegistrySnapshot snapshot,
            PlayerQuestData data,
            QuestDefinition quest
    ) {
        List<ResourceLocation> deps = quest.dependencies();
        if (deps.isEmpty()) {
            return true;
        }
        if (quest.dependencyMode() == DependencyMode.ANY) {
            for (ResourceLocation depId : deps) {
                QuestProgressRecord rec = data.getRecord(depId);
                if (rec != null && rec.isCompleted()) {
                    return true;
                }
            }
            return false;
        }
        for (ResourceLocation depId : deps) {
            QuestProgressRecord rec = data.getRecord(depId);
            if (rec == null || !rec.isCompleted()) {
                return false;
            }
        }
        return true;
    }

    public static QuestState getQuestState(
            QuestRegistrySnapshot snapshot,
            PlayerQuestData data,
            QuestDefinition quest
    ) {
        QuestProgressRecord rec = data.getRecord(quest.id());
        if (rec != null && rec.isCompleted()) {
            if (!quest.rewards().isEmpty() && areAllRewardsClaimed(quest, rec)) {
                return QuestState.CLAIMED;
            }
            return QuestState.COMPLETED;
        }
        if (!areDependenciesSatisfied(snapshot, data, quest)) {
            return QuestState.LOCKED;
        }
        if (rec != null) {
            for (ObjectiveDefinition obj : quest.objectives()) {
                if (rec.getObjectiveProgress(obj.id()) > 0L) {
                    return QuestState.IN_PROGRESS;
                }
            }
        }
        return QuestState.AVAILABLE;
    }

    public static boolean areAllRewardsClaimed(QuestDefinition quest, QuestProgressRecord rec) {
        if (quest.rewards().isEmpty()) {
            return false;
        }
        for (RewardDefinition reward : quest.rewards()) {
            if (!rec.isRewardClaimed(reward.id())) {
                return false;
            }
        }
        return true;
    }

    public static boolean hasUnclaimedRewards(QuestDefinition quest, @Nullable QuestProgressRecord rec) {
        if (rec == null || !rec.isCompleted() || quest.rewards().isEmpty()) {
            return false;
        }
        return !areAllRewardsClaimed(quest, rec);
    }

    public static boolean isChapterCompleted(
            QuestRegistrySnapshot snapshot,
            PlayerQuestData data,
            ResourceLocation chapterId
    ) {
        List<QuestDefinition> chapterQuests = snapshot.questsInChapter(chapterId);
        if (chapterQuests.isEmpty()) {
            return false;
        }
        boolean hasMandatory = false;
        for (QuestDefinition q : chapterQuests) {
            if (!q.optional()) {
                hasMandatory = true;
                QuestProgressRecord rec = data.getRecord(q.id());
                if (rec == null || !rec.isCompleted()) {
                    return false;
                }
            }
        }
        if (hasMandatory) {
            return true;
        }
        for (QuestDefinition q : chapterQuests) {
            QuestProgressRecord rec = data.getRecord(q.id());
            if (rec == null || !rec.isCompleted()) {
                return false;
            }
        }
        return true;
    }

    public static ProgressDelta setObjectiveProgress(
            QuestRegistrySnapshot snapshot,
            PlayerQuestData data,
            ResourceLocation questId,
            String objectiveId,
            long value,
            StateObjectiveEvaluator unlockEvaluator
    ) {
        return updateObjective(snapshot, data, questId, objectiveId, value, false, unlockEvaluator);
    }

    public static ProgressDelta addObjectiveProgress(
            QuestRegistrySnapshot snapshot,
            PlayerQuestData data,
            ResourceLocation questId,
            String objectiveId,
            long delta,
            StateObjectiveEvaluator unlockEvaluator
    ) {
        if (delta <= 0L) {
            return new ProgressDelta();
        }
        return updateObjective(snapshot, data, questId, objectiveId, delta, true, unlockEvaluator);
    }

    public static ProgressDelta evaluateAllUnlockedStateObjectives(
            QuestRegistrySnapshot snapshot,
            PlayerQuestData data,
            StateObjectiveEvaluator evaluator
    ) {
        ProgressDelta delta = new ProgressDelta();
        if (evaluator == null) {
            return delta;
        }
        Queue<QuestDefinition> queue = new ArrayDeque<>();
        Set<ResourceLocation> queuedOrProcessed = new HashSet<>();

        for (QuestDefinition quest : snapshot.quests()) {
            QuestState state = getQuestState(snapshot, data, quest);
            if (!state.isCompletedOrClaimed() && state.isUnlocked()) {
                queue.add(quest);
                queuedOrProcessed.add(quest.id());
            }
        }

        processUnlockQueue(snapshot, data, queue, queuedOrProcessed, evaluator, delta);
        return delta;
    }

    private static ProgressDelta updateObjective(
            QuestRegistrySnapshot snapshot,
            PlayerQuestData data,
            ResourceLocation questId,
            String objectiveId,
            long value,
            boolean additive,
            StateObjectiveEvaluator unlockEvaluator
    ) {
        ProgressDelta delta = new ProgressDelta();
        QuestDefinition quest = snapshot.getQuest(questId);
        if (quest == null) {
            return delta;
        }
        ObjectiveDefinition objective = quest.findObjective(objectiveId);
        if (objective == null) {
            return delta;
        }

        QuestState state = getQuestState(snapshot, data, quest);
        if (!state.isUnlocked() || state.isCompletedOrClaimed()) {
            return delta;
        }

        QuestProgressRecord rec = data.getOrCreateRecord(questId);
        long current = rec.getObjectiveProgress(objectiveId);
        long next = additive ? safeAdd(current, value) : value;
        long clamped = Math.max(0L, Math.min(objective.target(), next));

        if (rec.setObjectiveProgress(objectiveId, clamped)) {
            delta.recordObjectiveUpdate(questId, objectiveId, clamped);
        }

        if (allObjectivesMet(quest, rec)) {
            completeQuestAndCascade(snapshot, data, quest, rec, unlockEvaluator, delta);
        }
        return delta;
    }

    private static void completeQuestAndCascade(
            QuestRegistrySnapshot snapshot,
            PlayerQuestData data,
            QuestDefinition completedQuest,
            QuestProgressRecord completedRec,
            StateObjectiveEvaluator unlockEvaluator,
            ProgressDelta delta
    ) {
        boolean wasChapterDoneBefore = isChapterCompleted(snapshot, data, completedQuest.chapterId());
        if (!completedRec.markCompleted(System.currentTimeMillis())) {
            return;
        }
        delta.recordQuestCompleted(completedQuest.id());

        if (!wasChapterDoneBefore && isChapterCompleted(snapshot, data, completedQuest.chapterId())) {
            delta.recordChapterCompleted(completedQuest.chapterId());
        }

        Queue<QuestDefinition> unlockQueue = new ArrayDeque<>();
        Set<ResourceLocation> seen = new HashSet<>();
        enqueueNewlyUnlockedDependents(snapshot, data, completedQuest.id(), unlockQueue, seen, delta);
        processUnlockQueue(snapshot, data, unlockQueue, seen, unlockEvaluator, delta);
    }

    private static void enqueueNewlyUnlockedDependents(
            QuestRegistrySnapshot snapshot,
            PlayerQuestData data,
            ResourceLocation completedQuestId,
            Queue<QuestDefinition> queue,
            Set<ResourceLocation> seen,
            ProgressDelta delta
    ) {
        for (QuestDefinition depQuest : snapshot.directDependents(completedQuestId)) {
            QuestProgressRecord depRec = data.getRecord(depQuest.id());
            if (depRec != null && depRec.isCompleted()) {
                continue;
            }
            if (areDependenciesSatisfied(snapshot, data, depQuest)) {
                delta.recordQuestUnlocked(depQuest.id());
                if (seen.add(depQuest.id())) {
                    queue.add(depQuest);
                }
            }
        }
    }

    private static void processUnlockQueue(
            QuestRegistrySnapshot snapshot,
            PlayerQuestData data,
            Queue<QuestDefinition> queue,
            Set<ResourceLocation> seen,
            @Nullable StateObjectiveEvaluator evaluator,
            ProgressDelta delta
    ) {
        if (evaluator == null) {
            return;
        }
        while (!queue.isEmpty()) {
            QuestDefinition q = queue.poll();
            QuestProgressRecord rec = data.getOrCreateRecord(q.id());
            if (rec.isCompleted() || !areDependenciesSatisfied(snapshot, data, q)) {
                continue;
            }
            for (ObjectiveDefinition obj : q.objectives()) {
                if (obj.isStateBased()) {
                    long evaluated = evaluator.evaluate(q, obj);
                    long clamped = Math.max(0L, Math.min(obj.target(), evaluated));
                    if (rec.setObjectiveProgress(obj.id(), clamped)) {
                        delta.recordObjectiveUpdate(q.id(), obj.id(), clamped);
                    }
                }
            }
            if (allObjectivesMet(q, rec)) {
                boolean wasChapterDone = isChapterCompleted(snapshot, data, q.chapterId());
                if (rec.markCompleted(System.currentTimeMillis())) {
                    delta.recordQuestCompleted(q.id());
                    if (!wasChapterDone && isChapterCompleted(snapshot, data, q.chapterId())) {
                        delta.recordChapterCompleted(q.chapterId());
                    }
                    enqueueNewlyUnlockedDependents(snapshot, data, q.id(), queue, seen, delta);
                }
            }
        }
    }

    private static boolean allObjectivesMet(QuestDefinition quest, QuestProgressRecord rec) {
        for (ObjectiveDefinition obj : quest.objectives()) {
            if (rec.getObjectiveProgress(obj.id()) < obj.target()) {
                return false;
            }
        }
        return true;
    }

    private static long safeAdd(long a, long b) {
        try {
            return Math.addExact(a, b);
        } catch (ArithmeticException overflow) {
            return Long.MAX_VALUE;
        }
    }
}
