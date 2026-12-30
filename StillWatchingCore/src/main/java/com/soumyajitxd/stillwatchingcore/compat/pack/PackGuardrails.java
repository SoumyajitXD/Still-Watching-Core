/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.compat.pack;

import java.lang.management.ManagementFactory;
import java.lang.management.OperatingSystemMXBean;
import java.util.ArrayList;
import java.util.List;

/**
 * Read-only advisory checks for constrained hosts (e.g., &lt;= 8 GB physical RAM).
 * Never mutates user or server configuration.
 */
public final class PackGuardrails {
    public static final long CONSTRAINED_RAM_MB = 8_192L;
    public static final int SAFE_SIMULATION_DISTANCE = 8;
    public static final double SAFE_XMX_RAM_RATIO = 0.75D;

    public record Advisory(boolean constrainedHost, long totalRamMb, long maxHeapMb, int simulationDistance,
                           List<String> warnings) {
        public boolean hasWarnings() {
            return !warnings.isEmpty();
        }
    }

    private PackGuardrails() {}

    public static Advisory evaluate(int simulationDistance) {
        long maxHeapMb = Runtime.getRuntime().maxMemory() / (1024L * 1024L);
        long totalRamMb = detectTotalPhysicalRamMb();
        return evaluate(totalRamMb, maxHeapMb, simulationDistance);
    }

    public static Advisory evaluate(long totalRamMb, long maxHeapMb, int simulationDistance) {
        boolean hasRamInfo = totalRamMb > 0L;
        boolean constrained = hasRamInfo && totalRamMb <= CONSTRAINED_RAM_MB;
        List<String> warnings = new ArrayList<>();

        if (constrained && simulationDistance > SAFE_SIMULATION_DISTANCE) {
            warnings.add("simulationDistance=" + simulationDistance
                    + " exceeds recommended " + SAFE_SIMULATION_DISTANCE
                    + " for <= 8 GB RAM hosts (" + totalRamMb + " MB detected). "
                    + "Consider lowering simulation distance to reduce server tick spikes.");
        }
        if (constrained && maxHeapMb > Math.round(totalRamMb * SAFE_XMX_RAM_RATIO)) {
            warnings.add("JVM -Xmx (" + maxHeapMb + " MB) exceeds 75% of physical RAM ("
                    + totalRamMb + " MB). Consider lowering -Xmx to leave headroom for the OS and integrated GPU.");
        }
        return new Advisory(constrained, totalRamMb, maxHeapMb, simulationDistance, List.copyOf(warnings));
    }

    private static long detectTotalPhysicalRamMb() {
        try {
            OperatingSystemMXBean bean = ManagementFactory.getOperatingSystemMXBean();
            if (bean instanceof com.sun.management.OperatingSystemMXBean sunBean) {
                long bytes = sunBean.getTotalMemorySize();
                if (bytes > 0L) {
                    return bytes / (1024L * 1024L);
                }
            }
        } catch (RuntimeException | LinkageError ignored) {
            // Unavailable on restricted JVMs; fail open with no warning.
        }
        return -1L;
    }
}
