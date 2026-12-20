// SPDX-License-Identifier: Apache-2.0
package com.soumyajitxd.stillwatchingcore.event;

import java.util.UUID;
import java.util.function.LongSupplier;

public final class ScheduleLab {
    public static LongSupplier idle() {
        var schedule = new InventoryEvaluationSchedule();
        var id = new UUID(0, 1);
        schedule.evaluated(id, 200);
        return () -> schedule.isDue(id, 200, false) ? 0 : 1;
    }
}
