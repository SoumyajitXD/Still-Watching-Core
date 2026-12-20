/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.progression;

import com.soumyajitxd.stillwatchingcore.diagnostics.OverwatchDiagnostics;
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

    public static boolean canUpdateObjective(QuestRegistrySnapshot snapshot, PlayerQuestData data,
                                             QuestDefinition quest) {
        QuestProgressRecord record = data.getRecord(quest.id());
        return (record == null || !record.isCompleted()) && areDependenciesSatisfied(snapshot, data, quest);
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
        List<QuestDefinition> chapterQuests = snapshot.questsRequiredForChapter(chapterId);
        if (chapterQuests.isEmpty()) {
            return false;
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
        ProgressDelta result = new ProgressDelta();
        setObjectiveProgress(snapshot, data, questId, objectiveId, value, unlockEvaluator, result);
        return result;
    }

    public static void setObjectiveProgress(
            QuestRegistrySnapshot snapshot, PlayerQuestData data, ResourceLocation questId,
            String objectiveId, long value, StateObjectiveEvaluator unlockEvaluator, ProgressDelta result
    ) {
        updateObjective(snapshot, data, questId, objectiveId, value, false, unlockEvaluator, result);
    }

    public static ProgressDelta addObjectiveProgress(
            QuestRegistrySnapshot snapshot,
            PlayerQuestData data,
            ResourceLocation questId,
            String objectiveId,
            long delta,
            StateObjectiveEvaluator unlockEvaluator
    ) {
        ProgressDelta result = new ProgressDelta();
        addObjectiveProgress(snapshot, data, questId, objectiveId, delta, unlockEvaluator, result);
        return result;
    }

    public static void addObjectiveProgress(
            QuestRegistrySnapshot snapshot, PlayerQuestData data, ResourceLocation questId,
            String objectiveId, long value, StateObjectiveEvaluator unlockEvaluator, ProgressDelta result
    ) {
        if (value > 0) {
            updateObjective(snapshot, data, questId, objectiveId, value, true, unlockEvaluator, result);
        }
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
            if (canUpdateObjective(snapshot, data, quest)) {
                queue.add(quest);
                queuedOrProcessed.add(quest.id());
            }
        }

        processUnlockQueue(snapshot, data, queue, queuedOrProcessed, evaluator, delta);
        return delta;
    }

    private static void updateObjective(
            QuestRegistrySnapshot snapshot,
            PlayerQuestData data,
            ResourceLocation questId,
            String objectiveId,
            long value,
            boolean additive,
            StateObjectiveEvaluator unlockEvaluator,
            ProgressDelta delta
    ) {
        QuestDefinition quest = snapshot.getQuest(questId);
        if (quest == null || !canUpdateObjective(snapshot, data, quest)) {
            return;
        }
        ObjectiveDefinition objective = quest.findObjective(objectiveId);
        if (objective == null) {
            return;
        }

        QuestProgressRecord rec = data.getRecord(questId);
        long current = rec == null ? 0L : rec.getObjectiveProgress(objectiveId);
        long next = additive ? safeAdd(current, value) : value;
        long clamped = Math.max(0L, Math.min(objective.target(), next));
        if (rec == null && clamped == 0L) {
            return;
        }
        if (rec == null) {
            rec = data.getOrCreateRecord(questId);
        }
        if (rec.setObjectiveProgress(objectiveId, clamped)) {
            delta.recordObjectiveUpdate(questId, objectiveId, clamped);
        }
        if (clamped >= objective.target() && allObjectivesMet(quest, rec)) {
            completeQuestAndCascade(snapshot, data, quest, rec, unlockEvaluator, delta);
        }
    }

    private static void completeQuestAndCascade(
            QuestRegistrySnapshot snapshot,
            PlayerQuestData data,
            QuestDefinition completedQuest,
            QuestProgressRecord completedRec,
            StateObjectiveEvaluator unlockEvaluator,
            ProgressDelta delta
    ) {
        markCompleted(snapshot, data, completedQuest, completedRec, delta);
        if (snapshot.directDependents(completedQuest.id()).isEmpty()) {
            return;
        }
        long timing = OverwatchDiagnostics.startTiming();
        try {
            Queue<QuestDefinition> unlockQueue = new ArrayDeque<>();
            Set<ResourceLocation> seen = new HashSet<>();
            enqueueNewlyUnlockedDependents(snapshot, data, completedQuest.id(), unlockQueue, seen, delta);
            processUnlockQueue(snapshot, data, unlockQueue, seen, unlockEvaluator, delta);
        } finally {
            OverwatchDiagnostics.recordPropagation(timing);
        }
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
            if (newlySatisfiesDependencies(snapshot, data, depQuest, completedQuestId)) {
                delta.recordQuestUnlocked(depQuest.id());
                if (seen.add(depQuest.id())) {
                    queue.add(depQuest);
                }
            }
        }
    }

    private static boolean newlySatisfiesDependencies(
            QuestRegistrySnapshot snapshot, PlayerQuestData data,
            QuestDefinition dependent, ResourceLocation justCompleted
    ) {
        if (dependent.dependencyMode() == DependencyMode.ALL) {
            return areDependenciesSatisfied(snapshot, data, dependent);
        }
        for (ResourceLocation prerequisite : dependent.dependencies()) {
            if (prerequisite.equals(justCompleted)) {
                continue;
            }
            QuestProgressRecord record = data.getRecord(prerequisite);
            if (record != null && record.isCompleted()) {
                return false;
            }
        }
        return true;
    }

    private static void markCompleted(QuestRegistrySnapshot snapshot, PlayerQuestData data,
                                      QuestDefinition quest, QuestProgressRecord record, ProgressDelta delta) {
        boolean countsForChapter = !quest.optional()
                || snapshot.questsRequiredForChapter(quest.chapterId()).size() == snapshot.questsInChapter(quest.chapterId()).size();
        if (record.markCompleted(System.currentTimeMillis())) {
            delta.recordQuestCompleted(quest.id());
            if (countsForChapter && isChapterCompleted(snapshot, data, quest.chapterId())) {
                delta.recordChapterCompleted(quest.chapterId());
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
            if (!canUpdateObjective(snapshot, data, q)) {
                continue;
            }
            QuestProgressRecord rec = data.getRecord(q.id());
            for (ObjectiveDefinition obj : q.objectives()) {
                if (obj.isStateBased()) {
                    long evaluated = evaluator.evaluate(q, obj);
                    long clamped = Math.max(0L, Math.min(obj.target(), evaluated));
                    if (rec == null && clamped != 0L) {
                        rec = data.getOrCreateRecord(q.id());
                    }
                    if (rec != null && rec.setObjectiveProgress(obj.id(), clamped)) {
                        delta.recordObjectiveUpdate(q.id(), obj.id(), clamped);
                    }
                }
            }
            if (rec != null && allObjectivesMet(q, rec)) {
                markCompleted(snapshot, data, q, rec, delta);
                enqueueNewlyUnlockedDependents(snapshot, data, q.id(), queue, seen, delta);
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
