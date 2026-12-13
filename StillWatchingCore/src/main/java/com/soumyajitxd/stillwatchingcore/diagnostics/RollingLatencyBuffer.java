/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.diagnostics;

import java.util.Arrays;

/**
 * Bounded, fixed-capacity primitive ring buffer for low-allocation latency recording (nanoseconds).
 * Sorting is deferred until {@link #snapshot(long)} is explicitly requested.
 */
public final class RollingLatencyBuffer {
    public record Stats(
            long totalSamples,
            int windowSize,
            double medianMs,
            double p95Ms,
            double p99Ms,
            double maxMs,
            long overrunCount
    ) {}

    private final long[] samples;
    private int writeIndex = 0;
    private int count = 0;
    private long totalSamples = 0L;
    private long overrunCount = 0L;
    private final long overrunThresholdNs;

    public RollingLatencyBuffer(int capacity, long overrunThresholdNs) {
        if (capacity < 16) {
            throw new IllegalArgumentException("Capacity must be >= 16");
        }
        this.samples = new long[capacity];
        this.overrunThresholdNs = overrunThresholdNs;
    }

    public synchronized void record(long durationNs) {
        if (durationNs < 0L) {
            durationNs = 0L;
        }
        samples[writeIndex] = durationNs;
        writeIndex = (writeIndex + 1) % samples.length;
        if (count < samples.length) {
            count++;
        }
        totalSamples++;
        if (overrunThresholdNs > 0L && durationNs > overrunThresholdNs) {
            overrunCount++;
        }
    }

    public synchronized void clear() {
        Arrays.fill(samples, 0L);
        writeIndex = 0;
        count = 0;
        totalSamples = 0L;
        overrunCount = 0L;
    }

    public synchronized Stats snapshot() {
        if (count == 0) {
            return new Stats(0L, 0, 0.0, 0.0, 0.0, 0.0, 0L);
        }
        long[] copy = Arrays.copyOf(samples, count);
        Arrays.sort(copy);
        double medianMs = percentile(copy, 0.50) / 1_000_000.0;
        double p95Ms = percentile(copy, 0.95) / 1_000_000.0;
        double p99Ms = percentile(copy, 0.99) / 1_000_000.0;
        double maxMs = copy[copy.length - 1] / 1_000_000.0;
        return new Stats(totalSamples, count, medianMs, p95Ms, p99Ms, maxMs, overrunCount);
    }

    private static long percentile(long[] sorted, double p) {
        if (sorted.length == 0) {
            return 0L;
        }
        int idx = (int) Math.ceil(p * sorted.length) - 1;
        idx = Math.max(0, Math.min(sorted.length - 1, idx));
        return sorted[idx];
    }

    public int capacity() {
        return samples.length;
    }
}
