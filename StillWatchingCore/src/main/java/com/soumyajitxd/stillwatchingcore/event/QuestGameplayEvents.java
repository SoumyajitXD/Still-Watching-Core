/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.event;

import com.soumyajitxd.stillwatchingcore.config.StillWatchingConfig;
import com.soumyajitxd.stillwatchingcore.diagnostics.OverwatchDiagnostics;
import com.soumyajitxd.stillwatchingcore.gameplay.detection.HostileContactDetector;
import com.soumyajitxd.stillwatchingcore.gameplay.detection.NativeObjectiveEvaluator;
import com.soumyajitxd.stillwatchingcore.gameplay.detection.NativeQuestProgressSink;
import com.soumyajitxd.stillwatchingcore.network.StillWatchingNetwork;
import com.soumyajitxd.stillwatchingcore.quest.QuestProgressSink;
import com.soumyajitxd.stillwatchingcore.quest.definition.ObjectiveDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestObjectiveRef;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistryManager;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot;
import com.soumyajitxd.stillwatchingcore.quest.objective.QuestObjectiveType;
import com.soumyajitxd.stillwatchingcore.quest.persistence.QuestStorageService;
import com.soumyajitxd.stillwatchingcore.quest.progression.PlayerQuestData;
import com.soumyajitxd.stillwatchingcore.quest.progression.ProgressDelta;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressionEngine;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestState;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.event.entity.player.AnvilRepairEvent;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.PlayerSleepInBedEvent;
import net.minecraftforge.event.entity.player.TradeWithVillagerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.List;

/**
 * Server-side Forge event handlers driving Still Watching Core's native quest engine.
 */
public final class QuestGameplayEvents {
    private final HostileContactDetector hostileContactDetector = new HostileContactDetector();
    private volatile QuestProgressSink progressSink;

    public QuestGameplayEvents(QuestProgressSink progressSink) {
        this.progressSink = progressSink;
    }

    public void setProgressSink(QuestProgressSink progressSink) {
        this.progressSink = progressSink;
    }

    public QuestProgressSink getProgressSink() {
        return progressSink;
    }

    public void evaluateStatefulDetectors(ServerPlayer player) {
        if (!isActive(player)) {
            return;
        }
        QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
        PlayerQuestData data = QuestStorageService.getPlayerData(player);
        ProgressDelta delta = QuestProgressionEngine.evaluateAllUnlockedStateObjectives(
                snapshot, data, NativeObjectiveEvaluator.createStateEvaluator(player)
        );
        NativeQuestProgressSink.commitAndSync(player, snapshot, delta);
    }

    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !isActive(player)) {
            return;
        }
        QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
        PlayerQuestData data = QuestStorageService.getPlayerData(player);
        ProgressDelta delta = QuestProgressionEngine.evaluateAllUnlockedStateObjectives(
                snapshot, data, NativeObjectiveEvaluator.createStateEvaluator(player)
        );
        if (delta.isDirty()) {
            QuestStorageService.markDirty(player);
        }
        StillWatchingNetwork.syncDefinitionsToPlayer(player, snapshot, false);
        StillWatchingNetwork.syncProgressToPlayer(player, snapshot);
    }

    @SubscribeEvent
    public void onDatapackSync(OnDatapackSyncEvent event) {
        QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
        for (ServerPlayer player : event.getPlayers()) {
            if (isActive(player)) {
                PlayerQuestData data = QuestStorageService.getPlayerData(player);
                ProgressDelta delta = QuestProgressionEngine.evaluateAllUnlockedStateObjectives(
                        snapshot, data, NativeObjectiveEvaluator.createStateEvaluator(player)
                );
                if (delta.isDirty()) {
                    QuestStorageService.markDirty(player);
                }
            }
            StillWatchingNetwork.syncDefinitionsToPlayer(player, snapshot, true);
            StillWatchingNetwork.syncProgressToPlayer(player, snapshot);
        }
    }

    @SubscribeEvent
    public void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            evaluateStatefulDetectors(player);
        }
    }

    @SubscribeEvent
    public void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isActive(player)) {
            QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
            ProgressDelta delta = NativeObjectiveEvaluator.evaluateIndexedType(
                    player, snapshot, QuestObjectiveType.VISIT_DIMENSION
            );
            NativeQuestProgressSink.commitAndSync(player, snapshot, delta);
        }
    }

    @SubscribeEvent
    public void onItemPickup(PlayerEvent.ItemPickupEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isActive(player)) {
            evaluateInventory(player);
        }
    }

    @SubscribeEvent
    public void onItemCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !isActive(player)) {
            return;
        }
        ItemStack crafted = event.getCrafting();
        if (!crafted.isEmpty()) {
            QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
            PlayerQuestData data = QuestStorageService.getPlayerData(player);
            var stateEval = NativeObjectiveEvaluator.createStateEvaluator(player);
            ProgressDelta combined = new ProgressDelta();

            for (QuestObjectiveRef ref : snapshot.objectivesOfType(QuestObjectiveType.CRAFT_ITEM)) {
                QuestDefinition q = ref.quest();
                QuestState state = QuestProgressionEngine.getQuestState(snapshot, data, q);
                if (!state.isUnlocked() || state.isCompletedOrClaimed()) {
                    continue;
                }
                if (NativeObjectiveEvaluator.matchesItemCriteria(crafted, ref.objective())) {
                    ProgressDelta sub = QuestProgressionEngine.addObjectiveProgress(
                            snapshot, data, q.id(), ref.objective().id(), crafted.getCount(), stateEval
                    );
                    NativeObjectiveEvaluator.mergeDelta(combined, sub);
                }
            }
            ProgressDelta invDelta = NativeObjectiveEvaluator.evaluateIndexedType(
                    player, snapshot, QuestObjectiveType.INVENTORY_COUNT
            );
            NativeObjectiveEvaluator.mergeDelta(combined, invDelta);
            NativeQuestProgressSink.commitAndSync(player, snapshot, combined);
        }
    }

    @SubscribeEvent
    public void onItemSmelted(PlayerEvent.ItemSmeltedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !isActive(player)) {
            return;
        }
        ItemStack smelted = event.getSmelting();
        if (!smelted.isEmpty()) {
            QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
            PlayerQuestData data = QuestStorageService.getPlayerData(player);
            var stateEval = NativeObjectiveEvaluator.createStateEvaluator(player);
            ProgressDelta combined = new ProgressDelta();

            for (QuestObjectiveRef ref : snapshot.objectivesOfType(QuestObjectiveType.SMELT_ITEM)) {
                QuestDefinition q = ref.quest();
                QuestState state = QuestProgressionEngine.getQuestState(snapshot, data, q);
                if (!state.isUnlocked() || state.isCompletedOrClaimed()) {
                    continue;
                }
                if (NativeObjectiveEvaluator.matchesItemCriteria(smelted, ref.objective())) {
                    ProgressDelta sub = QuestProgressionEngine.addObjectiveProgress(
                            snapshot, data, q.id(), ref.objective().id(), smelted.getCount(), stateEval
                    );
                    NativeObjectiveEvaluator.mergeDelta(combined, sub);
                }
            }
            ProgressDelta invDelta = NativeObjectiveEvaluator.evaluateIndexedType(
                    player, snapshot, QuestObjectiveType.INVENTORY_COUNT
            );
            NativeObjectiveEvaluator.mergeDelta(combined, invDelta);
            NativeQuestProgressSink.commitAndSync(player, snapshot, combined);
        }
    }

    @SubscribeEvent
    public void onContainerClose(PlayerContainerEvent.Close event) {
        if (event.getEntity() instanceof ServerPlayer player && isActive(player)) {
            evaluateInventory(player);
        }
    }

    @SubscribeEvent
    public void onEquipmentChange(LivingEquipmentChangeEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isActive(player)) {
            QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
            ProgressDelta delta = NativeObjectiveEvaluator.evaluateIndexedType(
                    player, snapshot, QuestObjectiveType.EQUIPMENT
            );
            NativeQuestProgressSink.commitAndSync(player, snapshot, delta);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onLivingDeath(LivingDeathEvent event) {
        if (!StillWatchingConfig.questSystemEnabled) {
            return;
        }
        QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
        if (snapshot.isEmpty()) {
            return;
        }
        ProgressDelta delta = hostileContactDetector.onLivingDeathNative(event, snapshot);
        if (event.getSource() != null && event.getSource().getEntity() instanceof ServerPlayer attacker) {
            NativeQuestProgressSink.commitAndSync(attacker, snapshot, delta);
        }
    }

    @SubscribeEvent
    public void onAdvancementEarned(AdvancementEvent.AdvancementEarnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !isActive(player)) {
            return;
        }
        ResourceLocation earnedId = event.getAdvancement().getId();
        QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
        PlayerQuestData data = QuestStorageService.getPlayerData(player);
        var stateEval = NativeObjectiveEvaluator.createStateEvaluator(player);
        ProgressDelta combined = new ProgressDelta();

        for (QuestObjectiveRef ref : snapshot.objectivesOfType(QuestObjectiveType.ADVANCEMENT)) {
            if (!earnedId.equals(ref.objective().advancement())) {
                continue;
            }
            QuestState state = QuestProgressionEngine.getQuestState(snapshot, data, ref.quest());
            if (!state.isUnlocked() || state.isCompletedOrClaimed()) {
                continue;
            }
            ProgressDelta sub = QuestProgressionEngine.setObjectiveProgress(
                    snapshot, data, ref.quest().id(), ref.objective().id(), ref.objective().target(), stateEval
            );
            NativeObjectiveEvaluator.mergeDelta(combined, sub);
        }
        NativeQuestProgressSink.commitAndSync(player, snapshot, combined);
    }

    @SubscribeEvent
    public void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.isCanceled() || !isActive(player)) {
            return;
        }
        handleBlockEvent(player, event.getPlacedBlock(), QuestObjectiveType.PLACE_BLOCK);
    }

    @SubscribeEvent
    public void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || event.isCanceled() || !isActive(player)) {
            return;
        }
        handleBlockEvent(player, event.getState(), QuestObjectiveType.BREAK_BLOCK);
    }

    @SubscribeEvent
    public void onAnvilRepair(AnvilRepairEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isActive(player)) {
            handleInteractAction(player, "anvil_use", null);
        }
    }

    @SubscribeEvent
    public void onVillagerTrade(TradeWithVillagerEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isActive(player)) {
            handleInteractAction(player, "villager_trade", null);
        }
    }

    @SubscribeEvent
    public void onSleepInBed(PlayerSleepInBedEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isActive(player)) {
            handleInteractAction(player, "sleep_in_bed", null);
        }
    }

    @SubscribeEvent
    public void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player && isActive(player)) {
            BlockState state = event.getLevel().getBlockState(event.getPos());
            handleInteractAction(player, "block_interact", state);
        }
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || !isActive(player)) {
            return;
        }
        int interval = Math.max(10, StillWatchingConfig.reconciliationIntervalTicks);
        if (player.tickCount % interval != 0) {
            return;
        }

        QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
        List<QuestObjectiveRef> surviveRefs = snapshot.objectivesOfType(QuestObjectiveType.SURVIVE);
        List<QuestObjectiveRef> invRefs = snapshot.objectivesOfType(QuestObjectiveType.INVENTORY_COUNT);
        if (surviveRefs.isEmpty() && invRefs.isEmpty()) {
            return;
        }

        boolean trackTiming = OverwatchDiagnostics.isActive();
        long startNs = trackTiming ? System.nanoTime() : 0L;

        PlayerQuestData data = QuestStorageService.getPlayerData(player);
        var stateEval = NativeObjectiveEvaluator.createStateEvaluator(player);
        ProgressDelta combined = new ProgressDelta();

        for (QuestObjectiveRef ref : surviveRefs) {
            QuestDefinition q = ref.quest();
            QuestState state = QuestProgressionEngine.getQuestState(snapshot, data, q);
            if (!state.isUnlocked() || state.isCompletedOrClaimed()) {
                continue;
            }
            ObjectiveDefinition obj = ref.objective();
            if (obj.dimension() != null && !player.level().dimension().location().equals(obj.dimension())) {
                continue;
            }
            if (obj.nightOnly() && player.level() instanceof ServerLevel sl && sl.isDay()) {
                continue;
            }
            ProgressDelta sub = QuestProgressionEngine.addObjectiveProgress(
                    snapshot, data, q.id(), obj.id(), interval, stateEval
            );
            NativeObjectiveEvaluator.mergeDelta(combined, sub);
        }

        if (!invRefs.isEmpty()) {
            ProgressDelta invDelta = NativeObjectiveEvaluator.evaluateIndexedType(
                    player, snapshot, QuestObjectiveType.INVENTORY_COUNT
            );
            NativeObjectiveEvaluator.mergeDelta(combined, invDelta);
        }
        NativeQuestProgressSink.commitAndSync(player, snapshot, combined);
        if (trackTiming) {
            OverwatchDiagnostics.recordQuestEval(System.nanoTime() - startNs);
        }
    }

    private void evaluateInventory(ServerPlayer player) {
        QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
        ProgressDelta delta = NativeObjectiveEvaluator.evaluateIndexedType(
                player, snapshot, QuestObjectiveType.INVENTORY_COUNT
        );
        NativeQuestProgressSink.commitAndSync(player, snapshot, delta);
    }

    private void handleBlockEvent(ServerPlayer player, BlockState blockState, ResourceLocation objectiveType) {
        QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
        PlayerQuestData data = QuestStorageService.getPlayerData(player);
        var stateEval = NativeObjectiveEvaluator.createStateEvaluator(player);
        ProgressDelta combined = new ProgressDelta();

        for (QuestObjectiveRef ref : snapshot.objectivesOfType(objectiveType)) {
            QuestState state = QuestProgressionEngine.getQuestState(snapshot, data, ref.quest());
            if (!state.isUnlocked() || state.isCompletedOrClaimed()) {
                continue;
            }
            if (NativeObjectiveEvaluator.matchesBlock(blockState, player, ref.objective())) {
                ProgressDelta sub = QuestProgressionEngine.addObjectiveProgress(
                        snapshot, data, ref.quest().id(), ref.objective().id(), 1L, stateEval
                );
                NativeObjectiveEvaluator.mergeDelta(combined, sub);
            }
        }
        NativeQuestProgressSink.commitAndSync(player, snapshot, combined);
    }

    private void handleInteractAction(ServerPlayer player, String action, BlockState blockState) {
        QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
        PlayerQuestData data = QuestStorageService.getPlayerData(player);
        var stateEval = NativeObjectiveEvaluator.createStateEvaluator(player);
        ProgressDelta combined = new ProgressDelta();

        for (QuestObjectiveRef ref : snapshot.objectivesOfType(QuestObjectiveType.INTERACT_ACTION)) {
            ObjectiveDefinition obj = ref.objective();
            if (!action.equals(obj.action())) {
                continue;
            }
            if (blockState != null && (obj.block() != null || obj.blockTag() != null)
                    && !NativeObjectiveEvaluator.matchesBlock(blockState, player, obj)) {
                continue;
            }
            QuestState state = QuestProgressionEngine.getQuestState(snapshot, data, ref.quest());
            if (!state.isUnlocked() || state.isCompletedOrClaimed()) {
                continue;
            }
            ProgressDelta sub = QuestProgressionEngine.addObjectiveProgress(
                    snapshot, data, ref.quest().id(), obj.id(), 1L, stateEval
            );
            NativeObjectiveEvaluator.mergeDelta(combined, sub);
        }
        NativeQuestProgressSink.commitAndSync(player, snapshot, combined);
    }

    private static boolean isActive(ServerPlayer player) {
        return player != null
                && !player.level().isClientSide()
                && StillWatchingConfig.questSystemEnabled
                && !QuestRegistryManager.getSnapshot().isEmpty()
                && !QuestStorageService.isReadOnly(player.server);
    }
}
