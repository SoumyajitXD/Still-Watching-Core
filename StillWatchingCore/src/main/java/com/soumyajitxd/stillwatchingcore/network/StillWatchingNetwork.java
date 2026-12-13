/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.network;

import com.soumyajitxd.stillwatchingcore.StillWatchingCore;
import com.soumyajitxd.stillwatchingcore.network.packet.C2SClaimRewardPacket;
import com.soumyajitxd.stillwatchingcore.network.packet.C2SRequestSnapshotPacket;
import com.soumyajitxd.stillwatchingcore.network.packet.C2SSetTrackedQuestPacket;
import com.soumyajitxd.stillwatchingcore.network.packet.S2CProgressDeltaPacket;
import com.soumyajitxd.stillwatchingcore.network.packet.S2CRewardClaimResultPacket;
import com.soumyajitxd.stillwatchingcore.network.packet.S2CSyncDefinitionsPacket;
import com.soumyajitxd.stillwatchingcore.network.packet.S2CSyncPlayerProgressPacket;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot;
import com.soumyajitxd.stillwatchingcore.quest.persistence.QuestStorageService;
import com.soumyajitxd.stillwatchingcore.quest.progression.PlayerQuestData;
import com.soumyajitxd.stillwatchingcore.quest.progression.ProgressDelta;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Versioned Forge SimpleChannel networking for Still Watching Core.
 */
public final class StillWatchingNetwork {
    public static final String PROTOCOL_VERSION = "swcore-1";
    private static final ResourceLocation CHANNEL_ID = new ResourceLocation(StillWatchingCore.MODID, "main");

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            CHANNEL_ID,
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    private static final AtomicReference<ClientPacketSink> CLIENT_SINK = new AtomicReference<>();
    private static boolean registered = false;

    private StillWatchingNetwork() {}

    public static void setClientSink(ClientPacketSink sink) {
        CLIENT_SINK.set(sink);
    }

    public static void dispatchToClient(Consumer<ClientPacketSink> action) {
        ClientPacketSink sink = CLIENT_SINK.get();
        if (sink != null) {
            action.accept(sink);
        }
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        int id = 0;

        CHANNEL.messageBuilder(S2CSyncDefinitionsPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CSyncDefinitionsPacket::encode)
                .decoder(S2CSyncDefinitionsPacket::decode)
                .consumerMainThread(S2CSyncDefinitionsPacket::handle)
                .add();

        CHANNEL.messageBuilder(S2CSyncPlayerProgressPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CSyncPlayerProgressPacket::encode)
                .decoder(S2CSyncPlayerProgressPacket::decode)
                .consumerMainThread(S2CSyncPlayerProgressPacket::handle)
                .add();

        CHANNEL.messageBuilder(S2CProgressDeltaPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CProgressDeltaPacket::encode)
                .decoder(S2CProgressDeltaPacket::decode)
                .consumerMainThread(S2CProgressDeltaPacket::handle)
                .add();

        CHANNEL.messageBuilder(S2CRewardClaimResultPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CRewardClaimResultPacket::encode)
                .decoder(S2CRewardClaimResultPacket::decode)
                .consumerMainThread(S2CRewardClaimResultPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SRequestSnapshotPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SRequestSnapshotPacket::encode)
                .decoder(C2SRequestSnapshotPacket::decode)
                .consumerMainThread(C2SRequestSnapshotPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SClaimRewardPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SClaimRewardPacket::encode)
                .decoder(C2SClaimRewardPacket::decode)
                .consumerMainThread(C2SClaimRewardPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SSetTrackedQuestPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SSetTrackedQuestPacket::encode)
                .decoder(C2SSetTrackedQuestPacket::decode)
                .consumerMainThread(C2SSetTrackedQuestPacket::handle)
                .add();
    }

    public static void sendToPlayer(ServerPlayer player, Object packet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    public static void sendToServer(Object packet) {
        CHANNEL.sendToServer(packet);
    }

    public static void syncDefinitionsToPlayer(ServerPlayer player, QuestRegistrySnapshot snapshot, boolean reloadTriggered) {
        sendToPlayer(player, S2CSyncDefinitionsPacket.fromSnapshot(snapshot, reloadTriggered));
    }

    public static void syncProgressToPlayer(ServerPlayer player, QuestRegistrySnapshot snapshot) {
        PlayerQuestData data = QuestStorageService.getPlayerDataReadOnly(player.server, player.getUUID());
        if (data == null) {
            data = new PlayerQuestData(player.getUUID());
        }
        sendToPlayer(player, S2CSyncPlayerProgressPacket.fromPlayerData(snapshot.revision(), data));
    }

    public static void syncDeltaToPlayer(ServerPlayer player, QuestRegistrySnapshot snapshot, ProgressDelta delta) {
        if (!delta.isDirty() && delta.getNewlyUnlockedQuests().isEmpty() && delta.getNewlyCompletedChapters().isEmpty()) {
            return;
        }
        sendToPlayer(player, S2CProgressDeltaPacket.fromDelta(snapshot.revision(), delta));
    }
}
