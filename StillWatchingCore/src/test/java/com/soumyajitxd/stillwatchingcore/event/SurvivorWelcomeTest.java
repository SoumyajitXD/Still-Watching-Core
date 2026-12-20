/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.event;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.entity.player.Player;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SurvivorWelcomeTest {
    @Test
    void recordsOnlyTheJoinedPlayerAndSurvivesNbtRoundTrip() throws IOException {
        CompoundTag firstPlayer = new CompoundTag();
        CompoundTag otherForgeState = new CompoundTag();
        otherForgeState.putInt("other_mod", 7);
        firstPlayer.put(Player.PERSISTED_NBT_TAG, otherForgeState);
        AtomicInteger deliveries = new AtomicInteger();

        SurvivorWelcome.deliverOnce(firstPlayer, deliveries::incrementAndGet);
        SurvivorWelcome.deliverOnce(firstPlayer, deliveries::incrementAndGet);
        assertEquals(1, deliveries.get());
        assertEquals(7, firstPlayer.getCompound(Player.PERSISTED_NBT_TAG).getInt("other_mod"));

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        NbtIo.write(firstPlayer, new DataOutputStream(out));
        CompoundTag reloaded = NbtIo.read(new DataInputStream(new ByteArrayInputStream(out.toByteArray())));
        SurvivorWelcome.deliverOnce(reloaded, deliveries::incrementAndGet);
        assertEquals(1, deliveries.get());

        SurvivorWelcome.deliverOnce(new CompoundTag(), deliveries::incrementAndGet);
        assertEquals(2, deliveries.get());
    }

    @Test
    void deliveryFailureLeavesTheGreetingEligibleForNextJoin() {
        CompoundTag player = new CompoundTag();
        assertThrows(IllegalStateException.class, () -> SurvivorWelcome.deliverOnce(player, () -> {
            throw new IllegalStateException("fixture");
        }));

        AtomicInteger deliveries = new AtomicInteger();
        SurvivorWelcome.deliverOnce(player, deliveries::incrementAndGet);
        assertEquals(1, deliveries.get());
    }

    @Test
    void greetingIncludesExpectedContentKeysAndPalette() {
        var root = SurvivorWelcome.greeting(256, 8);
        assertEquals(0xB44B52, root.getStyle().getColor().getValue());
        var styled = root.getSiblings().stream()
                .filter(c -> c.getStyle().getColor() != null)
                .toList();
        assertEquals(6, styled.size());
        assertEquals(0xC0A678, styled.get(0).getStyle().getColor().getValue());
        assertEquals(0xB8B8B8, styled.get(1).getStyle().getColor().getValue());
        assertEquals(0xB8B8B8, styled.get(2).getStyle().getColor().getValue());
        assertEquals(0xB8B8B8, styled.get(3).getStyle().getColor().getValue());
        assertEquals(0xC0A678, styled.get(4).getStyle().getColor().getValue());
        assertEquals(0xC0A678, styled.get(5).getStyle().getColor().getValue());
        assertEquals(Boolean.TRUE, styled.get(5).getStyle().isItalic());
    }
}
