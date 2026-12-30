/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore;

import com.mojang.logging.LogUtils;
import com.soumyajitxd.stillwatchingcore.command.StillWatchingCommands;
import com.soumyajitxd.stillwatchingcore.compat.CompatBuiltInPacks;
import com.soumyajitxd.stillwatchingcore.compat.CompatibilityManager;
import com.soumyajitxd.stillwatchingcore.compat.pack.PackGuardrails;
import com.soumyajitxd.stillwatchingcore.config.StillWatchingConfig;
import com.soumyajitxd.stillwatchingcore.diagnostics.OverwatchDiagnostics;
import com.soumyajitxd.stillwatchingcore.event.QuestGameplayEvents;
import com.soumyajitxd.stillwatchingcore.gameplay.detection.NativeQuestProgressSink;
import com.soumyajitxd.stillwatchingcore.network.StillWatchingNetwork;
import com.soumyajitxd.stillwatchingcore.performance.CacheLifecycleRegistry;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistryManager;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/**
 * Main Forge entrypoint for Still Watching Core.
 */
@Mod(StillWatchingCore.MODID)
public class StillWatchingCore {
    public static final String MODID = "stillwatchingcore";
    public static final Logger LOGGER = LogUtils.getLogger();

    private final QuestGameplayEvents gameplayEvents = new QuestGameplayEvents(NativeQuestProgressSink.INSTANCE);
    private long serverTickStartNs = 0L;

    public StillWatchingCore(FMLJavaModLoadingContext context) {
        IEventBus modEventBus = context.getModEventBus();
        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(CompatBuiltInPacks::onAddPackFinders);

        context.registerConfig(ModConfig.Type.COMMON, StillWatchingConfig.COMMON_SPEC);
        context.registerConfig(ModConfig.Type.CLIENT, StillWatchingConfig.CLIENT_SPEC);

        MinecraftForge.EVENT_BUS.register(gameplayEvents);
        MinecraftForge.EVENT_BUS.addListener(this::onRegisterCommands);
        MinecraftForge.EVENT_BUS.addListener(this::onAddReloadListeners);
        MinecraftForge.EVENT_BUS.addListener(this::onServerTick);
        MinecraftForge.EVENT_BUS.addListener(this::onServerStarted);
        MinecraftForge.EVENT_BUS.addListener(this::onServerStopping);

        DistExecutor.safeRunWhenOn(Dist.CLIENT, () -> ClientBootstrapProxy::registerClient);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            StillWatchingNetwork.register();
            CompatibilityManager.initializeLive();
            LOGGER.info("Still Watching Core native quest engine initialized (protocol {}).", StillWatchingNetwork.PROTOCOL_VERSION);
        });
    }

    private void onRegisterCommands(final RegisterCommandsEvent event) {
        StillWatchingCommands.register(event.getDispatcher(), gameplayEvents::getProgressSink);
    }

    private void onAddReloadListeners(final AddReloadListenerEvent event) {
        long reloadStartNs = System.nanoTime();
        CacheLifecycleRegistry.invalidateAll("datapack_reload");
        event.addListener(QuestRegistryManager.createReloadListener(() -> {
            long elapsedMs = (System.nanoTime() - reloadStartNs) / 1_000_000L;
            OverwatchDiagnostics.recordResourceReloadMs(elapsedMs);
            CacheLifecycleRegistry.invalidateAll("quest_registry_reload");
        }));
    }

    private void onServerTick(final TickEvent.ServerTickEvent event) {
        if (!OverwatchDiagnostics.isActive()) {
            return;
        }
        if (event.phase == TickEvent.Phase.START) {
            serverTickStartNs = System.nanoTime();
        } else if (event.phase == TickEvent.Phase.END && serverTickStartNs > 0L) {
            OverwatchDiagnostics.recordServerTick(System.nanoTime() - serverTickStartNs);
            serverTickStartNs = 0L;
        }
    }

    private void onServerStarted(final ServerStartedEvent event) {
        if (!StillWatchingConfig.packHostGuardrailAdvisoryEnabled) {
            return;
        }
        int simDistance = event.getServer().getPlayerList().getSimulationDistance();
        PackGuardrails.Advisory advisory = PackGuardrails.evaluate(simDistance);
        for (String warning : advisory.warnings()) {
            LOGGER.warn("[Still Watching Core Advisory] {}", warning);
        }
    }

    private void onServerStopping(final ServerStoppingEvent event) {
        CacheLifecycleRegistry.invalidateAll("server_stopping");
    }

    private static final class ClientBootstrapProxy {
        private static void registerClient() {
            com.soumyajitxd.stillwatchingcore.client.ClientBootstrap.init();
        }
    }
}
