/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.compat;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Immutable snapshot of all evaluated {@link CompatibilityDecision}s.
 */
public final class CompatibilityReport {
    private final List<CompatibilityDecision> decisions;
    private final Map<String, CompatibilityDecision> byId;
    private final int activeCount;

    public CompatibilityReport(List<CompatibilityDecision> decisions) {
        this.decisions = List.copyOf(decisions);
        Map<String, CompatibilityDecision> map = new LinkedHashMap<>();
        int active = 0;
        for (CompatibilityDecision d : this.decisions) {
            map.put(d.moduleId(), d);
            if (d.isActive()) {
                active++;
            }
        }
        this.byId = Collections.unmodifiableMap(map);
        this.activeCount = active;
    }

    public List<CompatibilityDecision> decisions() {
        return decisions;
    }

    public CompatibilityDecision get(String moduleId) {
        return byId.get(moduleId);
    }

    public boolean isActive(String moduleId) {
        CompatibilityDecision d = byId.get(moduleId);
        return d != null && d.isActive();
    }

    public int activeCount() {
        return activeCount;
    }

    public int totalCount() {
        return decisions.size();
    }

    public String toSummaryLine() {
        return activeCount + "/" + decisions.size() + " compatibility modules active";
    }
}
