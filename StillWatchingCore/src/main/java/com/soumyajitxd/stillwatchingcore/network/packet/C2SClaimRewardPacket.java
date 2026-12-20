/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.network.packet;

import com.soumyajitxd.stillwatchingcore.diagnostics.OverwatchDiagnostics;
import com.soumyajitxd.stillwatchingcore.network.PacketCodecBounds;
import com.soumyajitxd.stillwatchingcore.network.ServerRateLimiter;
import com.soumyajitxd.stillwatchingcore.network.StillWatchingNetwork;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistryManager;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot;
import com.soumyajitxd.stillwatchingcore.quest.reward.QuestRewardService;
import com.soumyajitxd.stillwatchingcore.quest.reward.RewardClaimResult;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import javax.annotation.Nullable;
import java.util.function.Supplier;

/**
 * C2S request asking the server to authorize and deliver quest rewards.
 */
public record C2SClaimRewardPacket(
        boolean claimAll,
        @Nullable ResourceLocation questId,
        String rewardId
) {
    private static final ServerRateLimiter RATE_LIMITER = new ServerRateLimiter(150L);

    public static void evictRateLimit(java.util.UUID playerId) {
        RATE_LIMITER.evict(playerId);
    }

    public static void clearRateLimits() {
        RATE_LIMITER.clearAll();
    }

    public static long getRateLimitRejections() {
        return RATE_LIMITER.getRejectedCount();
    }

    public static void encode(C2SClaimRewardPacket msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.claimAll);
        PacketCodecBounds.writeNullableRl(buf, msg.questId);
        PacketCodecBounds.writeBoundedString(buf, msg.rewardId == null ? "" : msg.rewardId, 64);
    }

    public static C2SClaimRewardPacket decode(FriendlyByteBuf buf) {
        boolean claimAll = buf.readBoolean();
        ResourceLocation questId = PacketCodecBounds.readNullableRl(buf);
        String rewardId = PacketCodecBounds.readBoundedString(buf, 64);
        if (claimAll && (questId != null || !rewardId.isEmpty())) {
            throw new IllegalArgumentException("Unexpected Claim All selector");
        }
        if (!claimAll && questId == null) {
            throw new IllegalArgumentException("C2SClaimRewardPacket requires questId when claimAll=false");
        }
        return new C2SClaimRewardPacket(claimAll, questId, rewardId);
    }

    public static void handle(C2SClaimRewardPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sender = StillWatchingNetwork.validateC2SSender(ctx);
            if (sender == null || !RATE_LIMITER.tryAcquire(sender.getUUID(), System.currentTimeMillis())) {
                return;
            }
            QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
            QuestRewardService.ClaimOutcome outcome;
            long timing = OverwatchDiagnostics.startTiming();
            var profiler = sender.server.getProfiler();
            profiler.push("stillwatchingcore_reward_claim");
            try {
                if (msg.claimAll) {
                    outcome = QuestRewardService.claimAllAvailable(sender, snapshot);
                } else if (msg.questId != null) {
                    outcome = QuestRewardService.claimReward(sender, snapshot, msg.questId, msg.rewardId);
                } else {
                    outcome = new QuestRewardService.ClaimOutcome(RewardClaimResult.INVALID_REQUEST, java.util.List.of());
                }
            } finally {
                profiler.pop();
                OverwatchDiagnostics.recordRewardClaim(timing);
            }

            StillWatchingNetwork.sendToPlayer(sender, new S2CRewardClaimResultPacket(
                    outcome.status(), msg.questId, outcome.claimedCount()
            ));
            StillWatchingNetwork.syncClaimedRewardsToPlayer(sender, snapshot, outcome.claimedRewards());
        });
        ctx.setPacketHandled(true);
    }
}
