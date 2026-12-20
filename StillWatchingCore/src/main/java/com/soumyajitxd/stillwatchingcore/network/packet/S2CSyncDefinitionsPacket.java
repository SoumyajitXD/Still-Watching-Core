/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.network.packet;

import com.soumyajitxd.stillwatchingcore.diagnostics.OverwatchDiagnostics;
import com.soumyajitxd.stillwatchingcore.network.PacketCodecBounds;
import com.soumyajitxd.stillwatchingcore.network.StillWatchingNetwork;
import com.soumyajitxd.stillwatchingcore.quest.definition.ChapterDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * S2C packet transmitting the validated server quest definitions on login or reload.
 */
public record S2CSyncDefinitionsPacket(
        int revision,
        boolean reloadTriggered,
        List<ChapterDefinition> chapters,
        List<QuestDefinition> quests
) {
    public static S2CSyncDefinitionsPacket fromSnapshot(QuestRegistrySnapshot snapshot, boolean reloadTriggered) {
        return new S2CSyncDefinitionsPacket(
                snapshot.revision(),
                reloadTriggered,
                snapshot.chapters(),
                snapshot.quests()
        );
    }

    public static void encode(S2CSyncDefinitionsPacket msg, FriendlyByteBuf buf) {
        int start = buf.writerIndex();
        buf.writeVarInt(msg.revision);
        buf.writeBoolean(msg.reloadTriggered);
        buf.writeVarInt(msg.chapters.size());
        for (ChapterDefinition ch : msg.chapters) {
            PacketCodecBounds.writeChapter(buf, ch);
        }
        buf.writeVarInt(msg.quests.size());
        for (QuestDefinition q : msg.quests) {
            PacketCodecBounds.writeQuest(buf, q);
        }
        OverwatchDiagnostics.recordDefinitionPayload(buf.writerIndex() - start);
    }

    public static S2CSyncDefinitionsPacket decode(FriendlyByteBuf buf) {
        int rev = buf.readVarInt();
        boolean reloadTriggered = buf.readBoolean();
        int chapterCount = PacketCodecBounds.readBoundedCount(buf, PacketCodecBounds.MAX_CHAPTERS);
        List<ChapterDefinition> chapters = new ArrayList<>(chapterCount);
        for (int i = 0; i < chapterCount; i++) {
            chapters.add(PacketCodecBounds.readChapter(buf));
        }
        int questCount = PacketCodecBounds.readBoundedCount(buf, PacketCodecBounds.MAX_QUESTS);
        List<QuestDefinition> quests = new ArrayList<>(questCount);
        for (int i = 0; i < questCount; i++) {
            quests.add(PacketCodecBounds.readQuest(buf));
        }
        return new S2CSyncDefinitionsPacket(rev, reloadTriggered, chapters, quests);
    }

    public static void handle(S2CSyncDefinitionsPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> StillWatchingNetwork.dispatchToClient(sink -> sink.onSyncDefinitions(msg)));
        ctx.setPacketHandled(true);
    }
}
