/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.network.packet;

import com.soumyajitxd.stillwatchingcore.diagnostics.OverwatchDiagnostics;
import com.soumyajitxd.stillwatchingcore.network.PacketCodecBounds;
import com.soumyajitxd.stillwatchingcore.network.StillWatchingNetwork;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot;
import com.soumyajitxd.stillwatchingcore.quest.progression.PlayerQuestData;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressRecord;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * S2C packet transmitting a player's full progression snapshot on login or resync.
 */
public record S2CSyncPlayerProgressPacket(
        int definitionRevision,
        @Nullable ResourceLocation trackedQuestId,
        List<QuestProgressEntry> entries
) {
    public record QuestProgressEntry(
            ResourceLocation questId,
            boolean completed,
            long completedAtEpochMs,
            Map<String, Long> objectiveProgress,
            Set<String> claimedRewardIds
    ) {}

    public static S2CSyncPlayerProgressPacket fromPlayerData(int revision, PlayerQuestData data) {
        List<QuestProgressEntry> list = new ArrayList<>(data.getRecordsView().size());
        for (var entry : data.getRecordsView().entrySet()) {
            QuestProgressRecord rec = entry.getValue();
            list.add(new QuestProgressEntry(
                    entry.getKey(),
                    rec.isCompleted(),
                    rec.getCompletedAtEpochMs(),
                    Map.copyOf(rec.getObjectiveProgressView()),
                    Set.copyOf(rec.getClaimedRewardIdsView())
            ));
        }
        return new S2CSyncPlayerProgressPacket(revision, data.getTrackedQuestId(), list);
    }

    public static S2CSyncPlayerProgressPacket fromCampaign(QuestRegistrySnapshot snapshot, PlayerQuestData data) {
        List<QuestProgressEntry> list = new ArrayList<>();
        for (var quest : snapshot.quests()) {
            QuestProgressRecord record = data.getRecord(quest.id());
            if (record == null || (!record.isCompleted() && record.getObjectiveProgressView().isEmpty())) {
                continue;
            }
            Map<String, Long> objectiveProgress = new LinkedHashMap<>();
            for (var objective : quest.objectives()) {
                long progress = record.getObjectiveProgress(objective.id());
                if (progress > 0L) {
                    objectiveProgress.put(objective.id(), progress);
                }
            }
            Set<String> claimedRewards = new LinkedHashSet<>();
            for (var reward : quest.rewards()) {
                if (record.isRewardClaimed(reward.id())) {
                    claimedRewards.add(reward.id());
                }
            }
            list.add(new QuestProgressEntry(quest.id(), record.isCompleted(), record.getCompletedAtEpochMs(),
                    Map.copyOf(objectiveProgress), Set.copyOf(claimedRewards)));
        }
        return new S2CSyncPlayerProgressPacket(snapshot.revision(), data.getTrackedQuestId(), List.copyOf(list));
    }

    public static void encode(S2CSyncPlayerProgressPacket msg, FriendlyByteBuf buf) {
        int start = buf.writerIndex();
        buf.writeVarInt(msg.definitionRevision);
        PacketCodecBounds.writeNullableRl(buf, msg.trackedQuestId);
        buf.writeVarInt(msg.entries.size());
        for (QuestProgressEntry entry : msg.entries) {
            PacketCodecBounds.writeBoundedString(buf, entry.questId.toString(), PacketCodecBounds.MAX_SHORT_STR);
            buf.writeBoolean(entry.completed);
            buf.writeVarLong(Math.max(0L, entry.completedAtEpochMs));

            buf.writeVarInt(entry.objectiveProgress.size());
            for (var obj : entry.objectiveProgress.entrySet()) {
                PacketCodecBounds.writeBoundedString(buf, obj.getKey(), 64);
                buf.writeVarLong(Math.max(0L, obj.getValue()));
            }

            buf.writeVarInt(entry.claimedRewardIds.size());
            for (String rewardId : entry.claimedRewardIds) {
                PacketCodecBounds.writeBoundedString(buf, rewardId, 64);
            }
        }
        OverwatchDiagnostics.recordProgressPayload(buf.writerIndex() - start);
    }

    public static S2CSyncPlayerProgressPacket decode(FriendlyByteBuf buf) {
        int rev = buf.readVarInt();
        ResourceLocation tracked = PacketCodecBounds.readNullableRl(buf);
        int count = PacketCodecBounds.readBoundedCount(buf, PacketCodecBounds.MAX_QUESTS);
        List<QuestProgressEntry> entries = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            ResourceLocation questId = PacketCodecBounds.readValidRl(buf);
            boolean completed = buf.readBoolean();
            long completedAt = buf.readVarLong();

            int objCount = PacketCodecBounds.readBoundedCount(buf, PacketCodecBounds.MAX_OBJECTIVES);
            Map<String, Long> objMap = new LinkedHashMap<>(objCount);
            for (int j = 0; j < objCount; j++) {
                String objId = PacketCodecBounds.readBoundedString(buf, 64);
                long progress = Math.max(0L, buf.readVarLong());
                objMap.put(objId, progress);
            }

            int rewCount = PacketCodecBounds.readBoundedCount(buf, PacketCodecBounds.MAX_REWARDS);
            Set<String> rewards = new LinkedHashSet<>(rewCount);
            for (int j = 0; j < rewCount; j++) {
                rewards.add(PacketCodecBounds.readBoundedString(buf, 64));
            }
            entries.add(new QuestProgressEntry(questId, completed, completedAt, objMap, rewards));
        }
        return new S2CSyncPlayerProgressPacket(rev, tracked, entries);
    }

    public static void handle(S2CSyncPlayerProgressPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> StillWatchingNetwork.dispatchToClient(sink -> sink.onSyncPlayerProgress(msg)));
        ctx.setPacketHandled(true);
    }
}
