package com.soumyajitxd.stillwatchingcore.quest.reward;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestRewardServiceTest {
    @Test
    void inventoryFitSimulationHandlesEmptyPartialAndFullSlots() {
        // 2 slots: one has 60 of same item (4 free), one is full with different item (0 free)
        assertTrue(QuestRewardService.canFitCountInSlots(new int[]{60, 64}, new boolean[]{true, false}, 64, 4));
        assertFalse(QuestRewardService.canFitCountInSlots(new int[]{60, 64}, new boolean[]{true, false}, 64, 5));

        // 1 empty slot fits up to maxStackSize
        assertTrue(QuestRewardService.canFitCountInSlots(new int[]{0}, new boolean[]{false}, 64, 64));
        assertFalse(QuestRewardService.canFitCountInSlots(new int[]{0}, new boolean[]{false}, 64, 65));

        // Invalid inputs rejected
        assertThrows(IllegalArgumentException.class, () ->
                QuestRewardService.canFitCountInSlots(new int[]{0}, new boolean[]{}, 64, 1));
    }
}
