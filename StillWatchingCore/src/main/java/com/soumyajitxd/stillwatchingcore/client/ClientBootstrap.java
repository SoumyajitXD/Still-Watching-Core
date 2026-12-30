/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.soumyajitxd.stillwatchingcore.StillWatchingCore;
import com.soumyajitxd.stillwatchingcore.client.hud.QuestHudOverlays;
import com.soumyajitxd.stillwatchingcore.client.notification.QuestNotificationQueue;
import com.soumyajitxd.stillwatchingcore.client.quietarrival.QuietArrivalClientService;
import com.soumyajitxd.stillwatchingcore.client.screen.QuestBookScreen;
import com.soumyajitxd.stillwatchingcore.client.screen.VisualEffectsNoticeScreen;
import com.soumyajitxd.stillwatchingcore.config.StillWatchingConfig;
import com.soumyajitxd.stillwatchingcore.diagnostics.OverwatchDiagnostics;
import com.soumyajitxd.stillwatchingcore.network.StillWatchingNetwork;
import com.soumyajitxd.stillwatchingcore.performance.CacheLifecycleRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.lwjgl.glfw.GLFW;

/**
 * Isolated client-only initialization for key bindings, HUD overlays, and packet sink wiring.
 */
public final class ClientBootstrap {
    public static final KeyMapping OPEN_QUEST_BOOK = new KeyMapping(
            "key.stillwatchingcore.open_quest_book",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_J,
            "key.categories.stillwatchingcore"
    );

    private static long clientTickStartNs = 0L;
    private static long renderFrameStartNs = 0L;
    private static boolean offeredMenuAdvisory;
    private static volatile long archiveTextRevision;

    private ClientBootstrap() {}

    public static void init() {
        StillWatchingNetwork.setClientSink(ClientPacketHandler.INSTANCE);

        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        modBus.addListener(ClientBootstrap::onRegisterKeyMappings);
        modBus.addListener(ClientBootstrap::onRegisterGuiOverlays);
        modBus.addListener(ClientBootstrap::onRegisterClientReloadListeners);

        MinecraftForge.EVENT_BUS.addListener(ClientBootstrap::onClientTick);
        MinecraftForge.EVENT_BUS.addListener(ClientBootstrap::onRenderTick);
        MinecraftForge.EVENT_BUS.addListener(ClientBootstrap::onClientLogin);
        MinecraftForge.EVENT_BUS.addListener(ClientBootstrap::onClientLogout);
        MinecraftForge.EVENT_BUS.addListener(ClientBootstrap::onClientChatReceivedSystem);
    }

    private static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(OPEN_QUEST_BOOK);
    }

    public static long archiveTextRevision() {
        return archiveTextRevision;
    }

    private static void onRegisterClientReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> archiveTextRevision++);
    }

    private static void onRegisterGuiOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("quest_hud", QuestHudOverlays.OVERLAY);
    }

    private static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            if (OverwatchDiagnostics.isActive()) {
                clientTickStartNs = System.nanoTime();
            }
            return;
        }
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (OverwatchDiagnostics.isActive() && clientTickStartNs > 0L) {
            OverwatchDiagnostics.recordClientTick(System.nanoTime() - clientTickStartNs);
            clientTickStartNs = 0L;
        }
        Minecraft mc = Minecraft.getInstance();
        // Do not replay cards or pending audio after notifications are switched back on.
        if (!StillWatchingConfig.notificationsEnabled) QuestNotificationQueue.clear();
        if (!offeredMenuAdvisory && mc.screen instanceof TitleScreen
                && QuietArrivalClientService.shouldOfferFirstRunNotice()) {
            offeredMenuAdvisory = true;
            mc.setScreen(new VisualEffectsNoticeScreen(mc.screen));
            return;
        }
        if (QuietArrivalClientService.consumePendingFirstRunNotice(mc)) {
            mc.setScreen(new VisualEffectsNoticeScreen(mc.screen));
            return;
        }
        if (mc.player != null && mc.screen == null && OPEN_QUEST_BOOK.consumeClick()) {
            mc.setScreen(new QuestBookScreen());
        }
    }

    private static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (!OverwatchDiagnostics.isActive()) {
            return;
        }
        if (event.phase == TickEvent.Phase.START) {
            renderFrameStartNs = System.nanoTime();
        } else if (event.phase == TickEvent.Phase.END && renderFrameStartNs > 0L) {
            OverwatchDiagnostics.recordFrameTime(System.nanoTime() - renderFrameStartNs);
            renderFrameStartNs = 0L;
        }
    }

    private static void onClientLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        QuietArrivalClientService.onWorldJoin();
    }

    private static void onClientChatReceivedSystem(ClientChatReceivedEvent.System event) {
        if (event.isOverlay()) {
            return;
        }
        if (QuietArrivalClientService.shouldSuppressServerSystemChat(event.getMessage())) {
            event.setCanceled(true);
        }
    }

    private static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        QuietArrivalClientService.onWorldLeave();
        ClientQuestCache.reset();
        QuestNotificationQueue.clear();
        CacheLifecycleRegistry.invalidateAll("client_logout");
        StillWatchingCore.LOGGER.debug("Cleared Still Watching Core client quest cache on disconnect.");
    }
}
