/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.event;

import com.soumyajitxd.stillwatchingcore.StillWatchingCore;
import com.soumyajitxd.stillwatchingcore.config.StillWatchingConfig;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistryManager;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = StillWatchingCore.MODID)
public final class SurvivorWelcome {
    private static final String WELCOME_SHOWN = "stillwatchingcore:survivor_welcome_shown";
    private static final int DARK_RED = 0xB44B52;
    private static final int MUTED_GOLD = 0xC0A678;
    private static final int SOFT_GRAY = 0xB8B8B8;

    private SurvivorWelcome() {}

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || !StillWatchingConfig.showSurvivorWelcome || !StillWatchingConfig.questSystemEnabled) {
            return;
        }

        QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
        if (snapshot.quests().isEmpty() || snapshot.chapters().isEmpty()) {
            return;
        }

        deliverOnce(player.getPersistentData(),
                () -> player.sendSystemMessage(greeting(snapshot.quests().size(), snapshot.chapters().size())));
    }

    static void deliverOnce(CompoundTag forgeData, Runnable send) {
        CompoundTag data = forgeData.getCompound(Player.PERSISTED_NBT_TAG);
        if (data.getBoolean(WELCOME_SHOWN)) {
            return;
        }
        send.run();
        data.putBoolean(WELCOME_SHOWN, true);
        forgeData.put(Player.PERSISTED_NBT_TAG, data);
    }

    static Component greeting(int quests, int chapters) {
        return line("title", DARK_RED)
                .append("\n\n").append(line("greeting", MUTED_GOLD))
                .append("\n\n").append(line("world", SOFT_GRAY))
                .append("\n\n").append(line("survival", SOFT_GRAY))
                .append("\n\n").append(line("archive", SOFT_GRAY, quests, chapters))
                .append("\n").append(line("open_archive", MUTED_GOLD,
                        Component.keybind("key.stillwatchingcore.open_quest_book")))
                .append("\n\n").append(line("ending", MUTED_GOLD).withStyle(style -> style.withItalic(true)));
    }

    private static MutableComponent line(String key, int color, Object... arguments) {
        return Component.translatable("onboarding.stillwatchingcore." + key, arguments)
                .withStyle(style -> style.withColor(color));
    }
}
