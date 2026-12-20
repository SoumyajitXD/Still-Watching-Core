/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.network.packet;

import com.soumyajitxd.stillwatchingcore.diagnostics.OverwatchDiagnostics;
import com.soumyajitxd.stillwatchingcore.network.PacketCodecBounds;
import com.soumyajitxd.stillwatchingcore.network.StillWatchingNetwork;
import com.soumyajitxd.stillwatchingcore.quest.progression.ProgressDelta;
import com.soumyajitxd.stillwatchingcore.quest.reward.QuestRewardService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * S2C incremental progression delta packet sent after gameplay events or reward claims.
 */
public record S2CProgressDeltaPacket(
        int definitionRevision,
        List<ObjectiveUpdateEntry> objectiveUpdates,
        List<ResourceLocation> newlyUnlockedQuests,
        List<ResourceLocation> newlyCompletedQuests,
        List<ResourceLocation> newlyCompletedChapters,
        List<ClaimedRewardEntry> claimedRewards,
        boolean updateTrackedQuest,
        @Nullable ResourceLocation trackedQuestId
) {
    public record ObjectiveUpdateEntry(ResourceLocation questId, String objectiveId, long progress) {}

    public record ClaimedRewardEntry(ResourceLocation questId, String rewardId) {}

    public static S2CProgressDeltaPacket fromDelta(int revision, ProgressDelta delta) {
        List<ObjectiveUpdateEntry> updates = new ArrayList<>(delta.getObjectiveUpdates().size());
        for (ProgressDelta.ObjectiveUpdate u : delta.getObjectiveUpdates()) {
            updates.add(new ObjectiveUpdateEntry(u.questId(), u.objectiveId(), u.progress()));
        }
        return new S2CProgressDeltaPacket(
                revision,
                updates,
                List.copyOf(delta.getNewlyUnlockedQuests()),
                List.copyOf(delta.getNewlyCompletedQuests()),
                List.copyOf(delta.getNewlyCompletedChapters()),
                List.of(),
                false,
                null
        );
    }

    public static List<S2CProgressDeltaPacket> fromDeltaBatches(int revision, ProgressDelta delta) {
        if (!delta.isDirty() && delta.getNewlyUnlockedQuests().isEmpty() && delta.getNewlyCompletedChapters().isEmpty()) {
            return List.of();
        }
        S2CProgressDeltaPacket packet = fromDelta(revision, delta);
        List<ObjectiveUpdateEntry> updates = packet.objectiveUpdates();
        int limit = PacketCodecBounds.MAX_QUESTS;
        if (updates.size() <= limit) {
            return List.of(packet);
        }
        List<S2CProgressDeltaPacket> batches = new ArrayList<>();
        int offset = 0;
        // Apply all objective progress before the final completion/notification payload.
        while (offset + limit < updates.size()) {
            batches.add(new S2CProgressDeltaPacket(revision, updates.subList(offset, offset + limit),
                    List.of(), List.of(), List.of(), List.of(), false, null));
            offset += limit;
        }
        batches.add(new S2CProgressDeltaPacket(revision, updates.subList(offset, updates.size()),
                packet.newlyUnlockedQuests(), packet.newlyCompletedQuests(), packet.newlyCompletedChapters(),
                List.of(), false, null));
        return List.copyOf(batches);
    }

    public static List<S2CProgressDeltaPacket> fromClaimBatches(int revision, List<QuestRewardService.ClaimedReward> claims) {
        if (claims.isEmpty()) {
            return List.of();
        }
        List<S2CProgressDeltaPacket> batches = new ArrayList<>();
        int limit = PacketCodecBounds.MAX_QUESTS;
        for (int start = 0; start < claims.size(); start += limit) {
            int end = Math.min(start + limit, claims.size());
            List<ClaimedRewardEntry> entries = new ArrayList<>(end - start);
            for (int index = start; index < end; index++) {
                var claim = claims.get(index);
                entries.add(new ClaimedRewardEntry(claim.questId(), claim.rewardId()));
            }
            batches.add(new S2CProgressDeltaPacket(revision, List.of(), List.of(), List.of(),
                    List.of(), List.copyOf(entries), false, null));
        }
        return List.copyOf(batches);
    }

    public static void encode(S2CProgressDeltaPacket msg, FriendlyByteBuf buf) {
        int start = buf.writerIndex();
        buf.writeVarInt(msg.definitionRevision);

        buf.writeVarInt(msg.objectiveUpdates.size());
        for (ObjectiveUpdateEntry u : msg.objectiveUpdates) {
            PacketCodecBounds.writeBoundedString(buf, u.questId.toString(), PacketCodecBounds.MAX_SHORT_STR);
            PacketCodecBounds.writeBoundedString(buf, u.objectiveId, 64);
            buf.writeVarLong(Math.max(0L, u.progress));
        }

        writeRlList(buf, msg.newlyUnlockedQuests);
        writeRlList(buf, msg.newlyCompletedQuests);
        writeRlList(buf, msg.newlyCompletedChapters);

        buf.writeVarInt(msg.claimedRewards.size());
        for (ClaimedRewardEntry c : msg.claimedRewards) {
            PacketCodecBounds.writeBoundedString(buf, c.questId.toString(), PacketCodecBounds.MAX_SHORT_STR);
            PacketCodecBounds.writeBoundedString(buf, c.rewardId, 64);
        }

        buf.writeBoolean(msg.updateTrackedQuest);
        if (msg.updateTrackedQuest) {
            PacketCodecBounds.writeNullableRl(buf, msg.trackedQuestId);
        }
        OverwatchDiagnostics.recordProgressPayload(buf.writerIndex() - start);
    }

    public static S2CProgressDeltaPacket decode(FriendlyByteBuf buf) {
        int rev = buf.readVarInt();

        int updCount = PacketCodecBounds.readBoundedCount(buf, PacketCodecBounds.MAX_QUESTS);
        List<ObjectiveUpdateEntry> updates = new ArrayList<>(updCount);
        for (int i = 0; i < updCount; i++) {
            ResourceLocation qId = PacketCodecBounds.readValidRl(buf);
            String oId = PacketCodecBounds.readBoundedString(buf, 64);
            long prog = Math.max(0L, buf.readVarLong());
            updates.add(new ObjectiveUpdateEntry(qId, oId, prog));
        }

        List<ResourceLocation> unlocked = readRlList(buf);
        List<ResourceLocation> completed = readRlList(buf);
        List<ResourceLocation> chapters = readRlList(buf);

        int claimCount = PacketCodecBounds.readBoundedCount(buf, PacketCodecBounds.MAX_QUESTS);
        List<ClaimedRewardEntry> claims = new ArrayList<>(claimCount);
        for (int i = 0; i < claimCount; i++) {
            ResourceLocation qId = PacketCodecBounds.readValidRl(buf);
            String rId = PacketCodecBounds.readBoundedString(buf, 64);
            claims.add(new ClaimedRewardEntry(qId, rId));
        }

        boolean updateTracked = buf.readBoolean();
        ResourceLocation tracked = updateTracked ? PacketCodecBounds.readNullableRl(buf) : null;

        return new S2CProgressDeltaPacket(rev, updates, unlocked, completed, chapters, claims, updateTracked, tracked);
    }

    public static void handle(S2CProgressDeltaPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> StillWatchingNetwork.dispatchToClient(sink -> sink.onProgressDelta(msg)));
        ctx.setPacketHandled(true);
    }

    private static void writeRlList(FriendlyByteBuf buf, List<ResourceLocation> list) {
        buf.writeVarInt(list.size());
        for (ResourceLocation rl : list) {
            PacketCodecBounds.writeBoundedString(buf, rl.toString(), PacketCodecBounds.MAX_SHORT_STR);
        }
    }

    private static List<ResourceLocation> readRlList(FriendlyByteBuf buf) {
        int count = PacketCodecBounds.readBoundedCount(buf, PacketCodecBounds.MAX_QUESTS);
        List<ResourceLocation> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            list.add(PacketCodecBounds.readValidRl(buf));
        }
        return list;
    }
}
