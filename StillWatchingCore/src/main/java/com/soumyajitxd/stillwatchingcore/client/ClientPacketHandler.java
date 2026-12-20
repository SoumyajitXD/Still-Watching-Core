/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.client;

import com.soumyajitxd.stillwatchingcore.client.notification.QuestNotificationQueue;
import com.soumyajitxd.stillwatchingcore.config.StillWatchingConfig;
import com.soumyajitxd.stillwatchingcore.network.ClientPacketSink;
import com.soumyajitxd.stillwatchingcore.network.packet.S2CProgressDeltaPacket;
import com.soumyajitxd.stillwatchingcore.network.packet.S2CRewardClaimResultPacket;
import com.soumyajitxd.stillwatchingcore.network.packet.S2CSyncDefinitionsPacket;
import com.soumyajitxd.stillwatchingcore.network.packet.S2CSyncPlayerProgressPacket;
import com.soumyajitxd.stillwatchingcore.quest.definition.ChapterDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot;
import com.soumyajitxd.stillwatchingcore.quest.progression.PlayerQuestData;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressRecord;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressionEngine;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestIcon;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/**
 * Client-only handler for server-synchronized quest packets.
 */
public final class ClientPacketHandler implements ClientPacketSink {
    public static final ClientPacketHandler INSTANCE = new ClientPacketHandler();

    private ClientPacketHandler() {}

    @Override
    public void onSyncDefinitions(S2CSyncDefinitionsPacket packet) {
        if (ClientQuestCache.getSnapshot().revision() != packet.revision()) {
            ClientQuestCache.applyDefinitions(packet.revision(), packet.chapters(), packet.quests());
        }
    }

    @Override
    public void onSyncPlayerProgress(S2CSyncPlayerProgressPacket packet) {
        if (ClientQuestCache.getSnapshot().revision() != packet.definitionRevision()) {
            return;
        }
        PlayerQuestData data = new PlayerQuestData(new UUID(0L, 0L));
        data.setTrackedQuestId(packet.trackedQuestId());
        for (S2CSyncPlayerProgressPacket.QuestProgressEntry entry : packet.entries()) {
            QuestProgressRecord rec = data.getOrCreateRecord(entry.questId());
            rec.setCompletedRaw(entry.completed(), entry.completedAtEpochMs());
            for (var obj : entry.objectiveProgress().entrySet()) {
                rec.setObjectiveProgress(obj.getKey(), obj.getValue());
            }
            for (String rewardId : entry.claimedRewardIds()) {
                rec.markRewardClaimed(rewardId);
            }
        }
        ClientQuestCache.replacePlayerData(data);
    }

    @Override
    public void onProgressDelta(S2CProgressDeltaPacket packet) {
        QuestRegistrySnapshot snapshot = ClientQuestCache.getSnapshot();
        if (snapshot.revision() != packet.definitionRevision()) {
            return;
        }
        PlayerQuestData data = ClientQuestCache.getPlayerData();
        boolean changed = false;
        for (S2CProgressDeltaPacket.ObjectiveUpdateEntry update : packet.objectiveUpdates()) {
            QuestDefinition quest = snapshot.getQuest(update.questId());
            var objective = quest == null ? null : quest.findObjective(update.objectiveId());
            if (objective != null) {
                changed |= data.getOrCreateRecord(update.questId()).setObjectiveProgress(
                        update.objectiveId(), Math.min(update.progress(), objective.target()));
            }
        }
        boolean newlyCompleted = false;
        for (ResourceLocation completedId : packet.newlyCompletedQuests()) {
            QuestDefinition q = snapshot.getQuest(completedId);
            // Full sync establishes the baseline; repeated deltas cannot replay historical completions.
            if (q == null || !data.getOrCreateRecord(completedId).markCompleted(System.currentTimeMillis())) {
                continue;
            }
            newlyCompleted = true;
            if (StillWatchingConfig.notificationsEnabled) {
                QuestNotificationQueue.Kind kind = q.majorMilestone()
                        ? QuestNotificationQueue.Kind.MILESTONE_COMPLETED : QuestNotificationQueue.Kind.QUEST_COMPLETED;
                ChapterDefinition chapter = snapshot.getChapter(q.chapterId());
                enqueue(kind, "quest:" + completedId, q.majorMilestone() ? "MILESTONE COMPLETE" : "QUEST COMPLETE",
                        q.title(), chapter == null ? "" : chapter.title(),
                        q.icon(), !q.rewards().isEmpty());
            }
        }
        if (newlyCompleted && StillWatchingConfig.notificationsEnabled) {
            for (ResourceLocation chapterId : packet.newlyCompletedChapters()) {
                ChapterDefinition chapter = snapshot.getChapter(chapterId);
                enqueue(QuestNotificationQueue.Kind.CHAPTER_COMPLETED, "chapter:" + chapterId,
                        "CHAPTER COMPLETE", chapter == null ? chapterId.getPath() : chapter.title(), "",
                        chapter == null ? null : chapter.icon(), false);
            }
            if (!packet.newlyCompletedChapters().isEmpty() && !snapshot.chapters().isEmpty()
                    && snapshot.chapters().stream().allMatch(ch -> QuestProgressionEngine.isChapterCompleted(snapshot, data, ch.id()))) {
                enqueue(QuestNotificationQueue.Kind.CAMPAIGN_COMPLETED, "campaign", "CAMPAIGN COMPLETE",
                        "Still Watching", "", null, false);
            }
        }
        for (S2CProgressDeltaPacket.ClaimedRewardEntry claimed : packet.claimedRewards()) {
            QuestDefinition quest = snapshot.getQuest(claimed.questId());
            if (quest != null && quest.findReward(claimed.rewardId()) != null) {
                changed |= data.getOrCreateRecord(claimed.questId()).markRewardClaimed(claimed.rewardId());
            }
        }
        if (packet.updateTrackedQuest()) {
            changed |= data.setTrackedQuestId(packet.trackedQuestId());
        }
        if (changed || newlyCompleted) {
            ClientQuestCache.markProgressDirty();
        }
    }

    private static void enqueue(QuestNotificationQueue.Kind kind, String key, String header, String title,
                                String chapter, QuestIcon icon, boolean rewardReady) {
        String item = icon != null && icon.kind() == QuestIcon.Kind.ITEM ? icon.id().toString() : "minecraft:book";
        QuestNotificationQueue.push(new QuestNotificationQueue.Entry(kind, key, header, title, chapter, item,
                rewardReady, StillWatchingConfig.notificationDurationMs));
    }

    @Override
    public void onRewardClaimResult(S2CRewardClaimResultPacket packet) {
        String msg = switch (packet.status()) {
            case SUCCESS -> "Claimed " + packet.claimedCount() + " reward(s).";
            case PARTIAL_SUCCESS -> "Claimed " + packet.claimedCount() + " reward(s); remaining rewards still pending.";
            case INSUFFICIENT_INVENTORY_SPACE -> "Inventory full — free space before claiming.";
            case ALREADY_CLAIMED -> "Reward already claimed.";
            case QUEST_NOT_COMPLETED -> "Complete the quest before claiming.";
            case DISABLED -> "Reward claiming is disabled.";
            default -> "Unable to claim reward.";
        };
        ClientQuestCache.setFeedback(msg, 3500L);
        if (packet.claimedCount() > 0 && StillWatchingConfig.notificationsEnabled
                && (packet.status() == com.soumyajitxd.stillwatchingcore.quest.reward.RewardClaimResult.SUCCESS
                    || packet.status() == com.soumyajitxd.stillwatchingcore.quest.reward.RewardClaimResult.PARTIAL_SUCCESS)) {
            QuestDefinition quest = packet.questId() == null ? null : ClientQuestCache.getSnapshot().getQuest(packet.questId());
            String key = "reward:" + (packet.questId() != null ? packet.questId() : "claim_all") + ":" + packet.claimedCount();
            String header = packet.status() == com.soumyajitxd.stillwatchingcore.quest.reward.RewardClaimResult.PARTIAL_SUCCESS
                    ? "PARTIAL CLAIM"
                    : "REWARD CLAIMED";
            String title = quest == null
                    ? "Claimed " + packet.claimedCount() + " available reward" + (packet.claimedCount() == 1 ? "" : "s")
                    : quest.title();
            enqueue(QuestNotificationQueue.Kind.REWARD_CLAIMED, key, header, title, "",
                    quest == null ? null : quest.icon(), false);
        }
    }
}
