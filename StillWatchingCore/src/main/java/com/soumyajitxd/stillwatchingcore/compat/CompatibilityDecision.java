/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.compat;

import java.util.Objects;

/**
 * Deterministic activation decision for a {@link CompatibilityModule}.
 */
public record CompatibilityDecision(
        String moduleId,
        String displayName,
        CompatSide side,
        Status status,
        String reason,
        String detectedDetails
) {
    public enum Status {
        ACTIVE,
        DISABLED_BY_CONFIG,
        DISABLED_MISSING_MOD,
        DISABLED_UNSUPPORTED_VERSION,
        DISABLED_WRONG_SIDE,
        CONFLICT_DEFERRED
    }

    public CompatibilityDecision {
        Objects.requireNonNull(moduleId, "moduleId");
        Objects.requireNonNull(displayName, "displayName");
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(status, "status");
        reason = reason == null ? "" : reason;
        detectedDetails = detectedDetails == null ? "" : detectedDetails;
    }

    public boolean isActive() {
        return status == Status.ACTIVE;
    }

    public static CompatibilityDecision active(String id, String name, CompatSide side, String reason, String details) {
        return new CompatibilityDecision(id, name, side, Status.ACTIVE, reason, details);
    }

    public static CompatibilityDecision inactive(String id, String name, CompatSide side, Status status, String reason, String details) {
        return new CompatibilityDecision(id, name, side, status, reason, details);
    }
}
