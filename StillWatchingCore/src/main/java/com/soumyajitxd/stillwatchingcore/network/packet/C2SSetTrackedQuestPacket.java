/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.network.packet;

import com.soumyajitxd.stillwatchingcore.network.PacketCodecBounds;
import com.soumyajitxd.stillwatchingcore.network.ServerRateLimiter;
import com.soumyajitxd.stillwatchingcore.network.StillWatchingNetwork;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistryManager;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot;
import com.soumyajitxd.stillwatchingcore.quest.persistence.QuestStorageService;
import com.soumyajitxd.stillwatchingcore.quest.progression.PlayerQuestData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Supplier;

/**
 * C2S request setting or clearing the player's tracked quest HUD selection.
 */
public record C2SSetTrackedQuestPacket(@Nullable ResourceLocation questId) {
    private static final ServerRateLimiter RATE_LIMITER = new ServerRateLimiter(100L);

    public static void encode(C2SSetTrackedQuestPacket msg, FriendlyByteBuf buf) {
        PacketCodecBounds.writeNullableRl(buf, msg.questId);
    }

    public static C2SSetTrackedQuestPacket decode(FriendlyByteBuf buf) {
        return new C2SSetTrackedQuestPacket(PacketCodecBounds.readNullableRl(buf));
    }

    public static void handle(C2SSetTrackedQuestPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sender = ctx.getSender();
            if (sender == null || !RATE_LIMITER.tryAcquire(sender.getUUID(), System.currentTimeMillis())) {
                return;
            }
            QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
            if (QuestStorageService.isReadOnly(sender.server)) {
                StillWatchingNetwork.syncProgressToPlayer(sender, snapshot);
                return;
            }
            if (msg.questId != null && snapshot.getQuest(msg.questId) == null) {
                return;
            }
            PlayerQuestData data = QuestStorageService.getPlayerData(sender);
            if (data.setTrackedQuestId(msg.questId)) {
                QuestStorageService.markDirty(sender);
            }
            StillWatchingNetwork.sendToPlayer(sender, new S2CProgressDeltaPacket(
                    snapshot.revision(),
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of(),
                    true,
                    msg.questId
            ));
        });
        ctx.setPacketHandled(true);
    }
}
