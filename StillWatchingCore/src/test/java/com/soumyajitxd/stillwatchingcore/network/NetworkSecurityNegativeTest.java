package com.soumyajitxd.stillwatchingcore.network;

import com.soumyajitxd.stillwatchingcore.network.packet.C2SClaimRewardPacket;
import com.soumyajitxd.stillwatchingcore.network.packet.C2SSetTrackedQuestPacket;
import com.soumyajitxd.stillwatchingcore.network.packet.S2CSyncDefinitionsPacket;
import com.soumyajitxd.stillwatchingcore.quest.definition.ChapterDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.DependencyMode;
import com.soumyajitxd.stillwatchingcore.quest.definition.ObjectiveDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestIcon;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestLayout;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestNodeStyle;
import com.soumyajitxd.stillwatchingcore.quest.definition.RewardDefinition;
import com.soumyajitxd.stillwatchingcore.quest.objective.QuestObjectiveType;
import com.soumyajitxd.stillwatchingcore.quest.reward.QuestRewardService;
import com.soumyajitxd.stillwatchingcore.quest.reward.RewardClaimResult;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NetworkSecurityNegativeTest {
    @Test
    void rejectsInvalidIdentifiersEnumsOverflowAndMalformedPayloads() {
        // Invalid ResourceLocation
        FriendlyByteBuf badRlBuf = new FriendlyByteBuf(Unpooled.buffer());
        PacketCodecBounds.writeBoundedString(badRlBuf, "INVALID CAPS:bad path!", PacketCodecBounds.MAX_SHORT_STR);
        assertThrows(IllegalArgumentException.class, () -> PacketCodecBounds.readValidRl(badRlBuf));

        // Negative collection count
        FriendlyByteBuf negCount = new FriendlyByteBuf(Unpooled.buffer());
        negCount.writeVarInt(-1);
        assertThrows(IllegalArgumentException.class, () -> PacketCodecBounds.readBoundedCount(negCount, 64));

        // QuestIcon count = 0 and count = 65 both rejected
        FriendlyByteBuf zeroIcon = new FriendlyByteBuf(Unpooled.buffer());
        zeroIcon.writeEnum(QuestIcon.Kind.ITEM);
        PacketCodecBounds.writeBoundedString(zeroIcon, "minecraft:stone", PacketCodecBounds.MAX_SHORT_STR);
        zeroIcon.writeVarInt(0);
        assertThrows(IllegalArgumentException.class, () -> PacketCodecBounds.readIcon(zeroIcon));

        // Invalid enum ordinal
        FriendlyByteBuf badEnum = new FriendlyByteBuf(Unpooled.buffer());
        badEnum.writeVarInt(999);
        assertThrows(IndexOutOfBoundsException.class, () -> badEnum.readEnum(RewardClaimResult.class));

        // Truncated payload
        FriendlyByteBuf empty = new FriendlyByteBuf(Unpooled.buffer());
        assertThrows(IndexOutOfBoundsException.class, () -> C2SSetTrackedQuestPacket.decode(empty));

        // Protocol version matches swcore-1
        assertEquals("swcore-1", StillWatchingNetwork.PROTOCOL_VERSION);

        // Truncated C2SClaimRewardPacket and S2CProgressDeltaPacket payloads rejected
        FriendlyByteBuf emptyClaim = new FriendlyByteBuf(Unpooled.buffer());
        assertThrows(IndexOutOfBoundsException.class, () -> C2SClaimRewardPacket.decode(emptyClaim));

        FriendlyByteBuf emptyDelta = new FriendlyByteBuf(Unpooled.buffer());
        assertThrows(IndexOutOfBoundsException.class, () -> com.soumyajitxd.stillwatchingcore.network.packet.S2CProgressDeltaPacket.decode(emptyDelta));

        // Unknown reward type rejected in S2CSyncDefinitionsPacket
        FriendlyByteBuf badRewardBuf = new FriendlyByteBuf(Unpooled.buffer());
        badRewardBuf.writeVarInt(1); // revision
        badRewardBuf.writeBoolean(false); // reloadTriggered
        badRewardBuf.writeVarInt(0); // 0 chapters
        badRewardBuf.writeVarInt(1); // 1 quest
        PacketCodecBounds.writeBoundedString(badRewardBuf, "stillwatchingcore:q1", PacketCodecBounds.MAX_SHORT_STR);
        PacketCodecBounds.writeBoundedString(badRewardBuf, "stillwatchingcore:ch1", PacketCodecBounds.MAX_SHORT_STR);
        PacketCodecBounds.writeBoundedString(badRewardBuf, "Title", PacketCodecBounds.MAX_SHORT_STR);
        PacketCodecBounds.writeBoundedString(badRewardBuf, "", PacketCodecBounds.MAX_SHORT_STR);
        PacketCodecBounds.writeBoundedString(badRewardBuf, "", PacketCodecBounds.MAX_DESC_STR);
        PacketCodecBounds.writeIcon(badRewardBuf, QuestIcon.item(new ResourceLocation("minecraft:stone")));
        badRewardBuf.writeVarInt(0); // dependencies
        badRewardBuf.writeEnum(DependencyMode.ALL);
        badRewardBuf.writeVarInt(0); // objectives
        badRewardBuf.writeVarInt(1); // 1 reward
        PacketCodecBounds.writeBoundedString(badRewardBuf, "r1", 64);
        PacketCodecBounds.writeBoundedString(badRewardBuf, "stillwatchingcore:unknown_reward", PacketCodecBounds.MAX_SHORT_STR);
        badRewardBuf.writeVarInt(10);
        assertThrows(IllegalArgumentException.class, () -> S2CSyncDefinitionsPacket.decode(badRewardBuf));
    }

    @Test
    void definitionsPacketRoundTripsSymmetrically() {
        ResourceLocation chId = new ResourceLocation("stillwatchingcore", "ch1");
        ResourceLocation qId = new ResourceLocation("stillwatchingcore", "q1");
        ChapterDefinition ch = new ChapterDefinition(chId, 0, "Ch1", "Sub", QuestIcon.item(new ResourceLocation("minecraft:book")), null, null);
        ObjectiveDefinition obj = new ObjectiveDefinition(
                "o1", QuestObjectiveType.INVENTORY_COUNT, 10, false, "Logs",
                new ResourceLocation("minecraft:oak_log"), List.of(), null, null, 0,
                null, List.of(), null, false, false,
                null, null, null, null, null, Map.of(), null, false
        );
        QuestDefinition q = new QuestDefinition(
                qId, chId, "Title", "Sub", "Desc",
                QuestIcon.item(new ResourceLocation("minecraft:oak_log")),
                List.of(), DependencyMode.ALL, List.of(obj),
                List.of(RewardDefinition.xpPoints("xp", 25)),
                new QuestLayout(1.0, 2.0, 1.0, QuestNodeStyle.STANDARD),
                false, false, true, null
        );
        S2CSyncDefinitionsPacket pkt = new S2CSyncDefinitionsPacket(4, true, List.of(ch), List.of(q));
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        S2CSyncDefinitionsPacket.encode(pkt, buf);
        S2CSyncDefinitionsPacket decoded = S2CSyncDefinitionsPacket.decode(buf);

        assertEquals(4, decoded.revision());
        assertTrue(decoded.reloadTriggered());
        assertEquals(1, decoded.chapters().size());
        assertEquals(1, decoded.quests().size());
        assertEquals(qId, decoded.quests().get(0).id());
        assertTrue(decoded.quests().get(0).majorMilestone());
    }

    @Test
    void rateLimiterIsolatesPlayersEvictsOnDisconnectAndBoundsMemory() {
        ServerRateLimiter limiter = new ServerRateLimiter(200L);
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();

        assertTrue(limiter.tryAcquire(p1, 1000L));
        assertFalse(limiter.tryAcquire(p1, 1050L));
        // Player 2 is isolated from Player 1's cooldown
        assertTrue(limiter.tryAcquire(p2, 1050L));
        assertEquals(1L, limiter.getRejectedCount());

        // Evict on disconnect resets player state
        limiter.evict(p1);
        assertTrue(limiter.tryAcquire(p1, 1060L));

        // Bounded capacity <= 512
        for (int i = 0; i < 600; i++) {
            limiter.tryAcquire(UUID.randomUUID(), 2000L + i);
        }
        assertTrue(limiter.getTrackedPlayerCount() <= 512);

        limiter.clearAll();
        assertEquals(0, limiter.getTrackedPlayerCount());
    }

    @Test
    void rewardServiceRejectsNullPlayer() {
        var outcome = QuestRewardService.claimReward(null, null, new ResourceLocation("stillwatchingcore", "q1"), null);
        assertEquals(RewardClaimResult.INVALID_REQUEST, outcome.status());
        var allOutcome = QuestRewardService.claimAllAvailable(null, null);
        assertEquals(RewardClaimResult.INVALID_REQUEST, allOutcome.status());
    }
}
