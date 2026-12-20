// SPDX-License-Identifier: Apache-2.0
package com.soumyajitxd.stillwatchingcore.event;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ScheduleLockdownTest {
    @Test void versionChangesInvalidationsAndReconciliationStayIsolated() {
        var schedule = new InventoryEvaluationSchedule();
        var a = new UUID(1,2);
        var b = new UUID(1,3);
        schedule.evaluated(a,320);
        assertFalse(schedule.isDue(a,320,false));
        assertTrue(schedule.isDue(a,321,false));
        assertTrue(schedule.isDue(a,320,true));
        assertTrue(schedule.isDue(b,320,false));
        schedule.invalidate(a);
        assertTrue(schedule.isDue(a,320,false));
        schedule.evaluated(a,320);
        schedule.evict(a);
        assertTrue(schedule.isDue(a,320,false));
        schedule.evaluated(a,320);
        schedule.clear();
        assertTrue(schedule.isDue(a,320,false));
    }

    @Test void eventInvalidationAndSilentSlotEdits() {
        com.soumyajitxd.stillwatchingcore.performance.RegistryFixture.init();
        var inv = new net.minecraft.world.entity.player.Inventory(null);
        var schedule = new InventoryEvaluationSchedule();
        var id = new UUID(4,5);
        var objective = com.soumyajitxd.stillwatchingcore.performance.QualificationFixture
                .snapshot(1).quests().get(0).objectives().get(0);
        for (int slot : new int[]{0,1,2,40}) {
            schedule.evaluated(id,inv.getTimesChanged());
            inv.setItem(slot,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE));
            schedule.invalidate(id);
            assertTrue(schedule.isDue(id,inv.getTimesChanged(),false));
        }
        schedule.evaluated(id,inv.getTimesChanged());
        inv.getItem(0).shrink(1);
        assertFalse(schedule.isDue(id,inv.getTimesChanged(),false));
        assertTrue(schedule.isDue(id,inv.getTimesChanged(),true));
        assertEquals(3,com.soumyajitxd.stillwatchingcore.gameplay.detection.NativeObjectiveEvaluator
                .countMatchingInventoryItems(inv,objective));
    }
}
