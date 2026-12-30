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
import com.soumyajitxd.stillwatchingcore.quest.persistence.QuestMigrationService;
import com.soumyajitxd.stillwatchingcore.quest.persistence.QuestSavedData;
import com.soumyajitxd.stillwatchingcore.quest.persistence.QuestStorageService;
import com.soumyajitxd.stillwatchingcore.quest.progression.PlayerQuestData;
import com.soumyajitxd.stillwatchingcore.quest.progression.ProgressDelta;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressionEngine;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.TagsUpdatedEvent;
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
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.List;

/**
 * Server-side Forge event handlers driving Still Watching Core's native quest engine.
 */
public final class QuestGameplayEvents {
    private final InventoryEvaluationSchedule inventorySchedule = new InventoryEvaluationSchedule();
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
        long timing = OverwatchDiagnostics.startTiming();
        try {
            QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
            PlayerQuestData data = QuestStorageService.getPlayerData(player);
            ProgressDelta delta = QuestProgressionEngine.evaluateAllUnlockedStateObjectives(
                    snapshot, data, NativeObjectiveEvaluator.createStateEvaluator(player)
            );
            inventorySchedule.evaluated(player.getUUID(), player.getInventory().getTimesChanged());
            NativeQuestProgressSink.commitAndSync(player, snapshot, delta);
        } finally {
            OverwatchDiagnostics.finishQuestEval(timing);
        }
    }

    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
        synchronizePlayer(player, snapshot, false);
    }

    @SubscribeEvent
    public void onDatapackSync(OnDatapackSyncEvent event) {
        if (event.getPlayer() != null) {
            // Forge emits this event for each joining player before the login event.
            return;
        }
        com.soumyajitxd.stillwatchingcore.performance.CacheLifecycleRegistry.invalidateScope(
                com.soumyajitxd.stillwatchingcore.performance.CacheLifecycleRegistry.CacheScope.TAG_AND_DATAPACK,
                "datapack_reload"
        );
        QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
        for (ServerPlayer player : event.getPlayers()) {
            synchronizePlayer(player, snapshot, true);
        }
    }

    private void synchronizePlayer(ServerPlayer player, QuestRegistrySnapshot snapshot, boolean reloadTriggered) {
        long startNs = System.nanoTime();
        long timing = OverwatchDiagnostics.startTiming();
        try {
            QuestSavedData savedData = QuestSavedData.get(player.server);
            QuestMigrationService.migrateAll(savedData, snapshot);
            if (isActive(player)) {
                PlayerQuestData data = savedData.getOrCreatePlayer(player.getUUID());
                ProgressDelta delta = QuestProgressionEngine.evaluateAllUnlockedStateObjectives(
                        snapshot, data, NativeObjectiveEvaluator.createStateEvaluator(player));
                if (delta.isDirty()) {
                    savedData.markUpdated();
                }
                inventorySchedule.evaluated(player.getUUID(), player.getInventory().getTimesChanged());
            }
            StillWatchingNetwork.syncDefinitionsToPlayer(player, snapshot, reloadTriggered);
            StillWatchingNetwork.syncProgressToPlayer(player, snapshot);
        } finally {
            OverwatchDiagnostics.finishQuestEval(timing);
            if (!reloadTriggered) {
                OverwatchDiagnostics.recordWorldEntryMs((System.nanoTime() - startNs) / 1_000_000L);
            }
        }
    }

    @SubscribeEvent
    public void onTagsUpdated(TagsUpdatedEvent event) {
        if (event.getUpdateCause() == TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD) {
            com.soumyajitxd.stillwatchingcore.performance.CacheLifecycleRegistry.invalidateScope(
                    com.soumyajitxd.stillwatchingcore.performance.CacheLifecycleRegistry.CacheScope.TAG_AND_DATAPACK,
                    "tags_updated"
            );
        }
    }

    @SubscribeEvent
    public void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            inventorySchedule.evict(player.getUUID());
            StillWatchingNetwork.onPlayerDisconnect(player.getUUID());
        }
    }

    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) {
        inventorySchedule.clear();
        hostileContactDetector.clearRecentKills();
        QuestMigrationService.clearFingerprintCache();
        QuestRegistryManager.clearServerSnapshot();
        StillWatchingNetwork.onServerStopped();
        com.soumyajitxd.stillwatchingcore.performance.CacheLifecycleRegistry.invalidateAll("server_stopped");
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
            long startNs = System.nanoTime();
            try {
                QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
                evaluateStateCandidates(player, snapshot,
                        snapshot.objectivesForDimension(player.level().dimension().location()));
            } finally {
                OverwatchDiagnostics.recordDimensionTransitionMs((System.nanoTime() - startNs) / 1_000_000L);
            }
        }
    }

    @SubscribeEvent
    public void onItemPickup(PlayerEvent.ItemPickupEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isActive(player)) {
            inventorySchedule.invalidate(player.getUUID());
        }
    }

    @SubscribeEvent
    public void onItemCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !isActive(player)) {
            return;
        }
        handleItemEvent(player, event.getCrafting(), false);
    }

    @SubscribeEvent
    public void onItemSmelted(PlayerEvent.ItemSmeltedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !isActive(player)) {
            return;
        }
        handleItemEvent(player, event.getSmelting(), true);
    }

    private void handleItemEvent(ServerPlayer player, ItemStack stack, boolean smelting) {
        if (stack.isEmpty()) {
            return;
        }
        inventorySchedule.invalidate(player.getUUID());
        QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
        ResourceLocation key = NativeObjectiveEvaluator.resolveItemKey(stack.getItem());
        List<QuestObjectiveRef> exact = smelting ? snapshot.objectivesForSmeltItem(key) : snapshot.objectivesForCraftItem(key);
        List<QuestObjectiveRef> wildcard = smelting ? snapshot.wildcardSmeltObjectives() : snapshot.wildcardCraftObjectives();
        OverwatchDiagnostics.recordQuestEvent(exact.size() + wildcard.size());
        if (exact.isEmpty() && wildcard.isEmpty()) {
            return;
        }
        long timing = OverwatchDiagnostics.startTiming();
        try {
            PlayerQuestData data = QuestStorageService.getPlayerData(player);
            var evaluator = NativeObjectiveEvaluator.createStateEvaluator(player);
            ProgressDelta combined = new ProgressDelta();
            evaluateItemObjectives(snapshot, data, evaluator, combined, stack, exact);
            evaluateItemObjectives(snapshot, data, evaluator, combined, stack, wildcard);
            NativeQuestProgressSink.commitAndSync(player, snapshot, combined);
        } finally {
            OverwatchDiagnostics.finishQuestEval(timing);
        }
    }

    @SubscribeEvent
    public void onContainerClose(PlayerContainerEvent.Close event) {
        if (event.getEntity() instanceof ServerPlayer player && isActive(player)) {
            inventorySchedule.invalidate(player.getUUID());
        }
    }

    @SubscribeEvent
    public void onEquipmentChange(LivingEquipmentChangeEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isActive(player)) {
            QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
            inventorySchedule.invalidate(player.getUUID());
            evaluateStateCandidates(player, snapshot, snapshot.objectivesOfType(QuestObjectiveType.EQUIPMENT));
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
        if (delta != null && delta.isDirty() && event.getSource() != null && event.getSource().getEntity() instanceof ServerPlayer attacker) {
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
        List<QuestObjectiveRef> candidates = snapshot.objectivesForAdvancement(earnedId);
        OverwatchDiagnostics.recordQuestEvent(candidates.size());
        if (candidates.isEmpty()) {
            return;
        }
        long timing = OverwatchDiagnostics.startTiming();
        try {
            PlayerQuestData data = QuestStorageService.getPlayerData(player);
            var stateEval = NativeObjectiveEvaluator.createStateEvaluator(player);
            ProgressDelta combined = new ProgressDelta();
            for (QuestObjectiveRef ref : candidates) {
                QuestProgressionEngine.setObjectiveProgress(
                        snapshot, data, ref.quest().id(), ref.objective().id(), ref.objective().target(), stateEval, combined
                );
            }
            NativeQuestProgressSink.commitAndSync(player, snapshot, combined);
        } finally {
            OverwatchDiagnostics.finishQuestEval(timing);
        }
    }

    @SubscribeEvent
    public void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.isCanceled() || !isActive(player)) {
            return;
        }
        handleBlockEvent(player, event.getPlacedBlock(), true);
    }

    @SubscribeEvent
    public void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || event.isCanceled() || !isActive(player)) {
            return;
        }
        handleBlockEvent(player, event.getState(), false);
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
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || !StillWatchingConfig.questSystemEnabled) {
            return;
        }
        QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
        if (snapshot.isEmpty()) {
            return;
        }
        int interval = Math.max(10, StillWatchingConfig.reconciliationIntervalTicks);
        boolean periodic = player.tickCount % interval == 0;
        int inventoryVersion = player.getInventory().getTimesChanged();
        if (!periodic && !inventorySchedule.isDue(player.getUUID(), inventoryVersion, false)) {
            return;
        }
        List<QuestObjectiveRef> inventory = snapshot.objectivesOfType(QuestObjectiveType.INVENTORY_COUNT);
        List<QuestObjectiveRef> equipment = periodic ? snapshot.objectivesOfType(QuestObjectiveType.EQUIPMENT) : List.of();
        List<QuestObjectiveRef> survival = periodic ? snapshot.objectivesOfType(QuestObjectiveType.SURVIVE) : List.of();
        boolean evaluateInventory = !inventory.isEmpty();
        if ((!evaluateInventory && equipment.isEmpty() && survival.isEmpty())
                || QuestStorageService.isReadOnly(player.server)) {
            return;
        }

        long timing = OverwatchDiagnostics.startTiming();
        var profiler = player.server.getProfiler();
        profiler.push("stillwatchingcore_quest_reconciliation");
        try {
            PlayerQuestData data = QuestStorageService.getPlayerData(player);
            var evaluator = NativeObjectiveEvaluator.createStateEvaluator(player);
            ProgressDelta combined = new ProgressDelta();
            if (periodic) {
                evaluateSurvival(player, snapshot, data, evaluator, combined, survival, interval);
                // Also reconcile changes made by mods that bypass Forge's equipment event.
                NativeObjectiveEvaluator.evaluateStateCandidates(snapshot, data, equipment, evaluator, combined);
            }
            if (evaluateInventory) {
                NativeObjectiveEvaluator.evaluateStateCandidates(snapshot, data, inventory, evaluator, combined);
                inventorySchedule.evaluated(player.getUUID(), inventoryVersion);
            }
            NativeQuestProgressSink.commitAndSync(player, snapshot, combined);
        } finally {
            profiler.pop();
            OverwatchDiagnostics.finishQuestEval(timing);
        }
    }

    private static void evaluateSurvival(
            ServerPlayer player, QuestRegistrySnapshot snapshot, PlayerQuestData data,
            QuestProgressionEngine.StateObjectiveEvaluator evaluator, ProgressDelta combined,
            List<QuestObjectiveRef> candidates, int interval
    ) {
        OverwatchDiagnostics.recordQuestEvent(candidates.size());
        for (QuestObjectiveRef ref : candidates) {
            QuestDefinition quest = ref.quest();
            ObjectiveDefinition objective = ref.objective();
            if (!QuestProgressionEngine.canUpdateObjective(snapshot, data, quest)) {
                continue;
            }
            if (objective.dimension() != null && !player.level().dimension().location().equals(objective.dimension())) {
                continue;
            }
            if (objective.nightOnly() && player.level() instanceof ServerLevel level && level.isDay()) {
                continue;
            }
            QuestProgressionEngine.addObjectiveProgress(
                    snapshot, data, quest.id(), objective.id(), interval, evaluator, combined);
        }
    }

    private static void evaluateStateCandidates(
            ServerPlayer player, QuestRegistrySnapshot snapshot, List<QuestObjectiveRef> candidates
    ) {
        if (candidates.isEmpty()) {
            OverwatchDiagnostics.recordQuestEvent(0);
            return;
        }
        long timing = OverwatchDiagnostics.startTiming();
        try {
            ProgressDelta combined = new ProgressDelta();
            NativeObjectiveEvaluator.evaluateStateCandidates(snapshot, QuestStorageService.getPlayerData(player),
                    candidates, NativeObjectiveEvaluator.createStateEvaluator(player), combined);
            NativeQuestProgressSink.commitAndSync(player, snapshot, combined);
        } finally {
            OverwatchDiagnostics.finishQuestEval(timing);
        }
    }

    private void handleBlockEvent(ServerPlayer player, BlockState blockState, boolean placing) {
        QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
        ResourceLocation blockKey = NativeObjectiveEvaluator.resolveBlockKey(blockState.getBlock());
        List<QuestObjectiveRef> exact = placing ? snapshot.objectivesForPlaceBlock(blockKey) : snapshot.objectivesForBreakBlock(blockKey);
        List<QuestObjectiveRef> wildcard = placing ? snapshot.wildcardPlaceObjectives() : snapshot.wildcardBreakObjectives();
        OverwatchDiagnostics.recordQuestEvent(exact.size() + wildcard.size());
        if (exact.isEmpty() && wildcard.isEmpty()) {
            return;
        }
        long timing = OverwatchDiagnostics.startTiming();
        try {
            PlayerQuestData data = QuestStorageService.getPlayerData(player);
            var evaluator = NativeObjectiveEvaluator.createStateEvaluator(player);
            ProgressDelta combined = new ProgressDelta();
            evaluateBlockRefs(player, blockState, snapshot, data, evaluator, combined, exact);
            evaluateBlockRefs(player, blockState, snapshot, data, evaluator, combined, wildcard);
            NativeQuestProgressSink.commitAndSync(player, snapshot, combined);
        } finally {
            OverwatchDiagnostics.finishQuestEval(timing);
        }
    }

    private static void evaluateBlockRefs(
            ServerPlayer player,
            BlockState blockState,
            QuestRegistrySnapshot snapshot,
            PlayerQuestData data,
            QuestProgressionEngine.StateObjectiveEvaluator stateEval,
            ProgressDelta combined,
            List<QuestObjectiveRef> refs
    ) {
        for (QuestObjectiveRef ref : refs) {
            if (QuestProgressionEngine.canUpdateObjective(snapshot, data, ref.quest())
                    && NativeObjectiveEvaluator.matchesBlock(blockState, player, ref.objective())) {
                QuestProgressionEngine.addObjectiveProgress(
                        snapshot, data, ref.quest().id(), ref.objective().id(), 1L, stateEval, combined
                );
            }
        }
    }

    private static void evaluateItemObjectives(
            QuestRegistrySnapshot snapshot,
            PlayerQuestData data,
            QuestProgressionEngine.StateObjectiveEvaluator stateEval,
            ProgressDelta combined,
            ItemStack stack,
            List<QuestObjectiveRef> refs
    ) {
        for (QuestObjectiveRef ref : refs) {
            QuestDefinition quest = ref.quest();
            if (QuestProgressionEngine.canUpdateObjective(snapshot, data, quest)
                    && NativeObjectiveEvaluator.matchesItemCriteria(stack, ref.objective())) {
                QuestProgressionEngine.addObjectiveProgress(
                        snapshot, data, quest.id(), ref.objective().id(), stack.getCount(), stateEval, combined
                );
            }
        }
    }

    private void handleInteractAction(ServerPlayer player, String action, BlockState blockState) {
        QuestRegistrySnapshot snapshot = QuestRegistryManager.getSnapshot();
        List<QuestObjectiveRef> candidates = snapshot.objectivesForAction(action);
        OverwatchDiagnostics.recordQuestEvent(candidates.size());
        if (candidates.isEmpty()) {
            return;
        }
        long timing = OverwatchDiagnostics.startTiming();
        try {
            PlayerQuestData data = QuestStorageService.getPlayerData(player);
            var stateEval = NativeObjectiveEvaluator.createStateEvaluator(player);
            ProgressDelta combined = new ProgressDelta();
            for (QuestObjectiveRef ref : candidates) {
                ObjectiveDefinition obj = ref.objective();
                if (!QuestProgressionEngine.canUpdateObjective(snapshot, data, ref.quest())) {
                    continue;
                }
                if ((obj.block() != null || obj.blockTag() != null)
                        && (blockState == null || !NativeObjectiveEvaluator.matchesBlock(blockState, player, obj))) {
                    continue;
                }
                if (obj.dimension() != null && !player.level().dimension().location().equals(obj.dimension())) {
                    continue;
                }
                QuestProgressionEngine.addObjectiveProgress(
                        snapshot, data, ref.quest().id(), obj.id(), 1L, stateEval, combined
                );
            }
            NativeQuestProgressSink.commitAndSync(player, snapshot, combined);
        } finally {
            OverwatchDiagnostics.finishQuestEval(timing);
        }
    }

    private static boolean isActive(ServerPlayer player) {
        return player != null
                && !player.level().isClientSide()
                && StillWatchingConfig.questSystemEnabled
                && !QuestRegistryManager.getSnapshot().isEmpty()
                && !QuestStorageService.isReadOnly(player.server);
    }
}
