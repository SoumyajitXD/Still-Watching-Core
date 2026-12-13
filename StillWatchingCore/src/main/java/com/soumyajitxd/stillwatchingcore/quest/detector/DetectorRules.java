/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.detector;

/**
 * Pure, dependency-free progression rules shared by Forge detectors and offline unit tests.
 */
public final class DetectorRules {
    private DetectorRules() {}

    /**
     * Sums matching inventory stack counts without consuming items, capped at {@code target}.
     */
    public static long qualifyingItems(int[] stackCounts, boolean[] matches, long target) {
        if (target <= 0 || stackCounts.length != matches.length) {
            throw new IllegalArgumentException("Invalid target or mismatched array lengths");
        }
        long total = 0L;
        for (int i = 0; i < stackCounts.length; i++) {
            if (stackCounts[i] < 0) {
                throw new IllegalArgumentException("Negative stack count at index " + i);
            }
            if (matches[i]) {
                total = Math.min(target, total + stackCounts[i]);
                if (total >= target) {
                    return target;
                }
            }
        }
        return total;
    }

    /**
     * Evaluates whether a mob death should increment a hostile-kill objective.
     */
    public static boolean countsKill(boolean server, boolean cancelled, boolean playerAttributed,
                                     boolean qualifyingEntity, boolean alreadyCounted) {
        return server && !cancelled && playerAttributed && qualifyingEntity && !alreadyCounted;
    }

    /**
     * Evaluates whether all four armor slots hold exact vanilla iron armor pieces.
     */
    public static boolean fullIronArmor(String helmet, String chest, String legs, String feet) {
        return "minecraft:iron_helmet".equals(helmet)
                && "minecraft:iron_chestplate".equals(chest)
                && "minecraft:iron_leggings".equals(legs)
                && "minecraft:iron_boots".equals(feet);
    }
}
