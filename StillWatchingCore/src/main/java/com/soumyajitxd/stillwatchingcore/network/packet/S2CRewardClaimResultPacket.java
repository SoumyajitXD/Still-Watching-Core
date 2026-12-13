/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.network.packet;

import com.soumyajitxd.stillwatchingcore.network.PacketCodecBounds;
import com.soumyajitxd.stillwatchingcore.network.StillWatchingNetwork;
import com.soumyajitxd.stillwatchingcore.quest.reward.RewardClaimResult;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkEvent;

import javax.annotation.Nullable;
import java.util.function.Supplier;

/**
 * S2C result packet reporting the outcome of a reward claim request.
 */
public record S2CRewardClaimResultPacket(
        RewardClaimResult status,
        @Nullable ResourceLocation questId,
        int claimedCount
) {
    public static void encode(S2CRewardClaimResultPacket msg, FriendlyByteBuf buf) {
        buf.writeEnum(msg.status);
        PacketCodecBounds.writeNullableRl(buf, msg.questId);
        buf.writeVarInt(Math.max(0, msg.claimedCount));
    }

    public static S2CRewardClaimResultPacket decode(FriendlyByteBuf buf) {
        RewardClaimResult status = buf.readEnum(RewardClaimResult.class);
        ResourceLocation questId = PacketCodecBounds.readNullableRl(buf);
        int count = Math.max(0, buf.readVarInt());
        return new S2CRewardClaimResultPacket(status, questId, count);
    }

    public static void handle(S2CRewardClaimResultPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> StillWatchingNetwork.dispatchToClient(sink -> sink.onRewardClaimResult(msg)));
        ctx.setPacketHandled(true);
    }
}
