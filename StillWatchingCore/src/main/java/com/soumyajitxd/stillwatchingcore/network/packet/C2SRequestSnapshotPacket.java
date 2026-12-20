/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.network.packet;

import com.soumyajitxd.stillwatchingcore.network.ServerRateLimiter;
import com.soumyajitxd.stillwatchingcore.network.StillWatchingNetwork;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistryManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * C2S request asking the server for a fresh definition + progression snapshot.
 */
public record C2SRequestSnapshotPacket(int clientKnownRevision) {
    private static final ServerRateLimiter RATE_LIMITER = new ServerRateLimiter(1000L);

    public static void evictRateLimit(java.util.UUID playerId) {
        RATE_LIMITER.evict(playerId);
    }

    public static void clearRateLimits() {
        RATE_LIMITER.clearAll();
    }

    public static long getRateLimitRejections() {
        return RATE_LIMITER.getRejectedCount();
    }

    public static void encode(C2SRequestSnapshotPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.clientKnownRevision);
    }

    public static C2SRequestSnapshotPacket decode(FriendlyByteBuf buf) {
        return new C2SRequestSnapshotPacket(buf.readVarInt());
    }

    public static void handle(C2SRequestSnapshotPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sender = StillWatchingNetwork.validateC2SSender(ctx);
            if (sender == null || !RATE_LIMITER.tryAcquire(sender.getUUID(), System.currentTimeMillis())) {
                return;
            }
            if (!com.soumyajitxd.stillwatchingcore.config.StillWatchingConfig.questSystemEnabled) {
                return;
            }
            var snapshot = QuestRegistryManager.getSnapshot();
            if (msg.clientKnownRevision != snapshot.revision()) {
                StillWatchingNetwork.syncDefinitionsToPlayer(sender, snapshot, false);
            }
            StillWatchingNetwork.syncProgressToPlayer(sender, snapshot);
        });
        ctx.setPacketHandled(true);
    }
}
