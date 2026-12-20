/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.gameplay.detection;

import com.soumyajitxd.stillwatchingcore.diagnostics.OverwatchDiagnostics;
import com.soumyajitxd.stillwatchingcore.quest.QuestObjectiveId;
import com.soumyajitxd.stillwatchingcore.quest.QuestProgressSink;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestObjectiveRef;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot;
import com.soumyajitxd.stillwatchingcore.quest.detector.DetectorRules;
import com.soumyajitxd.stillwatchingcore.quest.persistence.QuestStorageService;
import com.soumyajitxd.stillwatchingcore.quest.progression.PlayerQuestData;
import com.soumyajitxd.stillwatchingcore.quest.progression.ProgressDelta;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressionEngine;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingDeathEvent;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Kill detector: counts server-side kills attributed directly to a real player
 * (melee or player-fired projectile), with bounded UUID deduplication.
 */
public final class HostileContactDetector {
    private static final int MAX_RECENT_KILLS = 256;

    private final Set<UUID> recentKills = Collections.newSetFromMap(
            new LinkedHashMap<>(MAX_RECENT_KILLS, 0.75f, false) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<UUID, Boolean> eldest) {
                    return size() > MAX_RECENT_KILLS;
                }
            }
    );

    public void onLivingDeath(LivingDeathEvent event, QuestProgressSink sink) {
        if (!sink.isAvailable()) {
            return;
        }
        LivingEntity entity = event.getEntity();
        boolean server = !entity.level().isClientSide();
        boolean cancelled = event.isCanceled();
        ServerPlayer attacker = resolveAttacker(event.getSource());
        boolean qualifying = HostileEntityPolicy.isQualifyingHostile(entity);

        if (!server || cancelled || attacker == null || !qualifying) {
            return;
        }

        boolean alreadyCounted;
        synchronized (recentKills) {
            alreadyCounted = !recentKills.add(entity.getUUID());
        }

        if (DetectorRules.countsKill(server, cancelled, true, true, alreadyCounted)) {
            sink.addObjectiveProgress(attacker, QuestObjectiveId.HOSTILE_CONTACT, 1L);
        }
    }

    public ProgressDelta onLivingDeathNative(LivingDeathEvent event, QuestRegistrySnapshot snapshot) {
        ProgressDelta combined = new ProgressDelta();
        LivingEntity entity = event.getEntity();
        boolean server = !entity.level().isClientSide();
        boolean cancelled = event.isCanceled();
        ServerPlayer attacker = resolveAttacker(event.getSource());
        if (!server || cancelled || attacker == null || QuestStorageService.isReadOnly(attacker.server)) {
            return combined;
        }

        var entityKey = NativeObjectiveEvaluator.resolveEntityKey(entity.getType());
        List<QuestObjectiveRef> exact = snapshot.objectivesForKillEntity(entityKey);
        List<QuestObjectiveRef> wildcard = snapshot.wildcardKillObjectives();
        OverwatchDiagnostics.recordQuestEvent(exact.size() + wildcard.size());
        if (exact.isEmpty() && wildcard.isEmpty()) {
            return combined;
        }
        synchronized (recentKills) {
            if (!recentKills.add(entity.getUUID())) {
                return combined;
            }
        }

        long timing = OverwatchDiagnostics.startTiming();
        try {
            PlayerQuestData data = QuestStorageService.getPlayerData(attacker);
            var evaluator = NativeObjectiveEvaluator.createStateEvaluator(attacker);
            evaluateKillRefs(attacker, entity, snapshot, data, evaluator, combined, exact);
            evaluateKillRefs(attacker, entity, snapshot, data, evaluator, combined, wildcard);
            return combined;
        } finally {
            OverwatchDiagnostics.finishQuestEval(timing);
        }
    }

    private static void evaluateKillRefs(
            ServerPlayer attacker,
            LivingEntity entity,
            QuestRegistrySnapshot snapshot,
            PlayerQuestData data,
            QuestProgressionEngine.StateObjectiveEvaluator stateEvaluator,
            ProgressDelta combined,
            List<QuestObjectiveRef> refs
    ) {
        for (var ref : refs) {
            QuestDefinition quest = ref.quest();
            if (QuestProgressionEngine.canUpdateObjective(snapshot, data, quest)
                    && NativeObjectiveEvaluator.matchesEntity(entity, ref.objective(), attacker)) {
                QuestProgressionEngine.addObjectiveProgress(
                        snapshot, data, quest.id(), ref.objective().id(), 1L, stateEvaluator, combined
                );
            }
        }
    }

    public void clearRecentKills() {
        synchronized (recentKills) {
            recentKills.clear();
        }
    }

    public static ServerPlayer resolveAttacker(DamageSource source) {
        if (source != null && source.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer)) {
            return player;
        }
        return null;
    }
}
