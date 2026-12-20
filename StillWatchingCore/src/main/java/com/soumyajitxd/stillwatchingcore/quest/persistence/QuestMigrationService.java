/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.persistence;

import com.soumyajitxd.stillwatchingcore.StillWatchingCore;
import com.soumyajitxd.stillwatchingcore.quest.definition.ObjectiveDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot;
import com.soumyajitxd.stillwatchingcore.quest.progression.PlayerQuestData;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressRecord;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Deterministic, idempotent quest-definition migration service.
 *
 * <p>Preserves legitimately completed quests and claimed reward records across definition updates,
 * retains compatible partial progress (e.g., target-count adjustments on identical objective
 * semantics), and removes orphaned or semantically incompatible partial objective state on
 * incomplete quests.</p>
 */
public final class QuestMigrationService {
    public static final String CAMPAIGN_REVISION = "v1.0.2-dev.4";
    // A single immutable snapshot is retained; replacing definitions invalidates this entry.
    private static volatile FingerprintCache fingerprintCache;

    private record FingerprintCache(QuestRegistrySnapshot snapshot,
                                    Map<ResourceLocation, Map<String, String>> fingerprints) {}

    private QuestMigrationService() {}

    /**
     * Computes a deterministic semantic signature for an objective's gameplay criteria,
     * intentionally excluding {@code label} and {@code target} so cosmetic wording edits or
     * target-count adjustments remain compatible with partial progress.
     */
    public static String computeObjectiveSemanticSignature(ObjectiveDefinition obj) {
        StringBuilder sb = new StringBuilder(256);
        sb.append(obj.id()).append('|')
                .append(obj.type()).append('|')
                .append(obj.consume()).append('|')
                .append(Objects.toString(obj.item(), "")).append('|')
                .append(obj.items()).append('|')
                .append(Objects.toString(obj.itemTag(), "")).append('|')
                .append(Objects.toString(obj.potion(), "")).append('|')
                .append(obj.minEnchantLevel()).append('|')
                .append(Objects.toString(obj.entity(), "")).append('|')
                .append(obj.entities()).append('|')
                .append(Objects.toString(obj.entityTag(), "")).append('|')
                .append(obj.hostilePolicy()).append('|')
                .append(obj.nightOnly()).append('|')
                .append(Objects.toString(obj.dimension(), "")).append('|')
                .append(Objects.toString(obj.block(), "")).append('|')
                .append(Objects.toString(obj.blockTag(), "")).append('|')
                .append(Objects.toString(obj.advancement(), "")).append('|')
                .append(Objects.toString(obj.slot(), "")).append('|')
                .append(obj.equipmentSlots()).append('|')
                .append(Objects.toString(obj.action(), "")).append('|')
                .append(obj.anyItem());
        return sha256Hex16(sb.toString());
    }

    public static void clearFingerprintCache() {
        fingerprintCache = null;
    }

    public static Map<ResourceLocation, Map<String, String>> computeSnapshotFingerprints(QuestRegistrySnapshot snapshot) {
        FingerprintCache cached = fingerprintCache;
        if (cached != null && cached.snapshot() == snapshot) {
            return cached.fingerprints();
        }
        Map<ResourceLocation, Map<String, String>> result = new LinkedHashMap<>();
        for (QuestDefinition quest : snapshot.quests()) {
            Map<String, String> objMap = new LinkedHashMap<>();
            for (ObjectiveDefinition obj : quest.objectives()) {
                objMap.put(obj.id(), computeObjectiveSemanticSignature(obj));
            }
            result.put(quest.id(), Collections.unmodifiableMap(objMap));
        }
        Map<ResourceLocation, Map<String, String>> frozen = Collections.unmodifiableMap(result);
        fingerprintCache = new FingerprintCache(snapshot, frozen);
        return frozen;
    }

    public static MigrationReport migrateAll(QuestSavedData savedData, QuestRegistrySnapshot snapshot) {
        if (savedData.isReadOnlyFutureSchema() || snapshot.isEmpty() || savedData.hasMigrated(snapshot)) {
            return MigrationReport.NO_OP;
        }
        Map<ResourceLocation, Map<String, String>> currentFingerprints = computeSnapshotFingerprints(snapshot);
        Map<ResourceLocation, Map<String, String>> previousFingerprints = savedData.getQuestFingerprints();

        // Legacy campaigns used claimed IDs as a marker for the whole quest's reward bundle.
        // Dev.3 and Dev.4 both support individual claims and use stable reward IDs.
        String previousRevision = savedData.getCampaignRevision();
        boolean sealLegacyRewards = !"v1.0.2-dev.3".equals(previousRevision)
                && !CAMPAIGN_REVISION.equals(previousRevision);

        int playersMigrated = 0;
        int objectivesReset = 0;
        int orphanedRemoved = 0;
        int trackedCleared = 0;
        int completedPreserved = 0;
        int rewardsPreserved = 0;
        boolean anyChanged = false;

        for (PlayerQuestData playerData : savedData.getPlayersView().values()) {
            MigrationReport playerReport = migratePlayer(
                    playerData, snapshot, previousFingerprints, currentFingerprints, sealLegacyRewards);
            if (playerReport.changed()) {
                playersMigrated++;
                anyChanged = true;
            }
            objectivesReset += playerReport.objectivesReset();
            orphanedRemoved += playerReport.orphanedObjectivesRemoved();
            trackedCleared += playerReport.trackedQuestsCleared();
            completedPreserved += playerReport.completedQuestsPreserved();
            rewardsPreserved += playerReport.claimedRewardsPreserved();
        }

        if (!CAMPAIGN_REVISION.equals(savedData.getCampaignRevision()) || !currentFingerprints.equals(previousFingerprints)) {
            savedData.updateMigrationMetadata(CAMPAIGN_REVISION, currentFingerprints);
            anyChanged = true;
        }

        if (anyChanged) {
            savedData.markUpdated();
            if (playersMigrated > 0) {
                StillWatchingCore.LOGGER.info(
                        "Migrated quest progression for {} player(s): {} orphaned objectives removed, {} incompatible objectives reset, {} tracked refs cleared ({} completed quests & {} claimed rewards preserved).",
                        playersMigrated, orphanedRemoved, objectivesReset, trackedCleared, completedPreserved, rewardsPreserved
                );
            }
        }
        savedData.markMigrated(snapshot);
        return new MigrationReport(playersMigrated, objectivesReset, orphanedRemoved, trackedCleared, completedPreserved, rewardsPreserved, anyChanged);
    }

    public static MigrationReport migratePlayer(
            PlayerQuestData data,
            QuestRegistrySnapshot snapshot,
            @Nullable Map<ResourceLocation, Map<String, String>> previousFingerprints
    ) {
        return migratePlayer(data, snapshot, previousFingerprints, computeSnapshotFingerprints(snapshot), true);
    }

    private static MigrationReport migratePlayer(
            PlayerQuestData data,
            QuestRegistrySnapshot snapshot,
            @Nullable Map<ResourceLocation, Map<String, String>> previousFingerprints,
            Map<ResourceLocation, Map<String, String>> currentFingerprints,
            boolean sealLegacyRewards
    ) {
        int objectivesReset = 0;
        int orphanedRemoved = 0;
        int trackedCleared = 0;
        int completedPreserved = 0;
        int rewardsPreserved = 0;
        boolean changed = false;

        ResourceLocation tracked = data.getTrackedQuestId();
        if (tracked != null && snapshot.getQuest(tracked) == null) {
            data.setTrackedQuestId(null);
            trackedCleared++;
            changed = true;
        }

        for (var entry : data.getRecordsView().entrySet()) {
            ResourceLocation questId = entry.getKey();
            QuestProgressRecord rec = entry.getValue();
            QuestDefinition quest = snapshot.getQuest(questId);

            if (rec.isCompleted()) {
                completedPreserved++;
                if (sealLegacyRewards && quest != null && !rec.getClaimedRewardIdsView().isEmpty()) {
                    for (var reward : quest.rewards()) {
                        if (rec.markRewardClaimed(reward.id())) {
                            changed = true;
                        }
                    }
                }
                rewardsPreserved += rec.getClaimedRewardIdsView().size();
                continue;
            }
            rewardsPreserved += rec.getClaimedRewardIdsView().size();

            if (quest == null) {
                continue;
            }

            Set<String> validObjectiveIds = new LinkedHashSet<>();
            for (ObjectiveDefinition obj : quest.objectives()) {
                validObjectiveIds.add(obj.id());
            }

            Set<String> existingKeys = new LinkedHashSet<>(rec.getObjectiveProgressView().keySet());
            for (String objId : existingKeys) {
                if (!validObjectiveIds.contains(objId)) {
                    if (rec.removeObjectiveProgress(objId)) {
                        orphanedRemoved++;
                        changed = true;
                    }
                }
            }

            Map<String, String> prevQuestFp = previousFingerprints != null ? previousFingerprints.get(questId) : null;
            Map<String, String> currQuestFp = currentFingerprints.get(questId);

            for (ObjectiveDefinition obj : quest.objectives()) {
                long current = rec.getObjectiveProgress(obj.id());
                if (prevQuestFp != null && currQuestFp != null) {
                    String prevSig = prevQuestFp.get(obj.id());
                    String currSig = currQuestFp.get(obj.id());
                    if (prevSig != null && currSig != null && !prevSig.equals(currSig)) {
                        if (current > 0L && rec.setObjectiveProgress(obj.id(), 0L)) {
                            objectivesReset++;
                            changed = true;
                        }
                        continue;
                    }
                }
                if (current > obj.target()) {
                    if (rec.setObjectiveProgress(obj.id(), obj.target())) {
                        changed = true;
                    }
                }
            }

            if (!rec.isCompleted() && !quest.objectives().isEmpty()) {
                boolean allMet = true;
                for (ObjectiveDefinition obj : quest.objectives()) {
                    if (rec.getObjectiveProgress(obj.id()) < obj.target()) {
                        allMet = false;
                        break;
                    }
                }
                if (allMet) {
                    rec.markCompleted(System.currentTimeMillis());
                    completedPreserved++;
                    changed = true;
                }
            }
        }

        return new MigrationReport(changed ? 1 : 0, objectivesReset, orphanedRemoved, trackedCleared, completedPreserved, rewardsPreserved, changed);
    }

    private static String sha256Hex16(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            char[] hex = new char[16];
            final char[] digits = "0123456789abcdef".toCharArray();
            for (int i = 0; i < 8; i++) {
                int value = digest[i] & 0xff;
                hex[i * 2] = digits[value >>> 4];
                hex[i * 2 + 1] = digits[value & 0xf];
            }
            return new String(hex);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public record MigrationReport(
            int playersMigrated,
            int objectivesReset,
            int orphanedObjectivesRemoved,
            int trackedQuestsCleared,
            int completedQuestsPreserved,
            int claimedRewardsPreserved,
            boolean changed
    ) {
        public static final MigrationReport NO_OP = new MigrationReport(0, 0, 0, 0, 0, 0, false);
    }
}
