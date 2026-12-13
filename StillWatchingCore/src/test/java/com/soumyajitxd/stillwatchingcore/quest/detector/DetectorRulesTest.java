package com.soumyajitxd.stillwatchingcore.quest.detector;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DetectorRulesTest {
    @Test
    void timberProtocolEmptyInventoryReturnsZero() {
        assertEquals(0L, DetectorRules.qualifyingItems(new int[]{}, new boolean[]{}, 16L));
    }

    @Test
    void timberProtocolFifteenQualifyingLogsWithInvalidWoodReturnsFifteen() {
        assertEquals(15L, DetectorRules.qualifyingItems(
                new int[]{7, 8, 32},
                new boolean[]{true, true, false},
                16L
        ));
    }

    @Test
    void timberProtocolMixedSixteenLogsCompletes() {
        assertEquals(16L, DetectorRules.qualifyingItems(
                new int[]{5, 4, 7},
                new boolean[]{true, true, true},
                16L
        ));
    }

    @Test
    void timberProtocolMoreThanSixteenLogsCapsAtSixteen() {
        assertEquals(16L, DetectorRules.qualifyingItems(
                new int[]{64},
                new boolean[]{true},
                16L
        ));
    }

    @Test
    void timberProtocolOnlyInvalidWoodenItemsReturnsZero() {
        assertEquals(0L, DetectorRules.qualifyingItems(
                new int[]{64, 16},
                new boolean[]{false, false},
                16L
        ));
    }

    @Test
    void timberProtocolRejectsInvalidInputs() {
        assertThrows(IllegalArgumentException.class, () ->
                DetectorRules.qualifyingItems(new int[]{1}, new boolean[]{}, 16L));
        assertThrows(IllegalArgumentException.class, () ->
                DetectorRules.qualifyingItems(new int[]{-1}, new boolean[]{true}, 16L));
        assertThrows(IllegalArgumentException.class, () ->
                DetectorRules.qualifyingItems(new int[]{1}, new boolean[]{true}, 0L));
    }

    @Test
    void hostileContactRequiresServerUncancelledAttributedQualifyingUniqueKill() {
        assertTrue(DetectorRules.countsKill(true, false, true, true, false));
        assertFalse(DetectorRules.countsKill(true, false, true, false, false));
        assertFalse(DetectorRules.countsKill(true, true, true, true, false));
        assertFalse(DetectorRules.countsKill(false, false, true, true, false));
        assertFalse(DetectorRules.countsKill(true, false, false, true, false));
        assertFalse(DetectorRules.countsKill(true, false, true, true, true));
    }

    @Test
    void ironArmorCheckRequiresAllFourExactVanillaIronPieces() {
        assertFalse(DetectorRules.fullIronArmor(null, null, null, null));
        assertFalse(DetectorRules.fullIronArmor(
                "minecraft:iron_helmet",
                "minecraft:iron_chestplate",
                "minecraft:iron_leggings",
                "minecraft:diamond_boots"
        ));
        assertFalse(DetectorRules.fullIronArmor(
                "minecraft:iron_helmet",
                "minecraft:iron_chestplate",
                null,
                "minecraft:iron_boots"
        ));
        assertFalse(DetectorRules.fullIronArmor(
                "minecraft:chainmail_helmet",
                "minecraft:iron_chestplate",
                "minecraft:iron_leggings",
                "minecraft:iron_boots"
        ));
        assertTrue(DetectorRules.fullIronArmor(
                "minecraft:iron_helmet",
                "minecraft:iron_chestplate",
                "minecraft:iron_leggings",
                "minecraft:iron_boots"
        ));
    }
}
