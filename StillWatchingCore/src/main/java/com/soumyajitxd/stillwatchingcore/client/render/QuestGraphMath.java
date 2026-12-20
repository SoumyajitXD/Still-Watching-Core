/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.client.render;

/**
 * Pure, allocation-free coordinate math for quest graph pan, zoom, culling, and hit-testing.
 */
public final class QuestGraphMath {
    public static final double MIN_ZOOM = 0.15;
    public static final double MAX_ZOOM = 2.25;
    public static final double BASE_GRID_PIXELS = 28.0;
    public static final double BASE_NODE_PIXELS = 24.0;

    private QuestGraphMath() {}

    public record BoardBounds(double minX, double minY, double maxX, double maxY) {
        public double centerX() {
            return (minX + maxX) * 0.5;
        }

        public double centerY() {
            return (minY + maxY) * 0.5;
        }
    }

    /** Covers the node glyph and its fixed-size outline and state decorations. */
    public static double boardNodeExtent(double nodeSize) {
        return BASE_NODE_PIXELS * nodeSize / (2 * BASE_GRID_PIXELS) + 1.35;
    }

    public static double clampZoom(double zoom) {
        if (!Double.isFinite(zoom)) {
            return 1.0;
        }
        return Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom));
    }

    /** Fits the supplied world-coordinate bounds inside the viewport with pixel padding. */
    public static double fitZoom(double minX, double minY, double maxX, double maxY,
                                 int viewportWidth, int viewportHeight, int padding) {
        double width = Math.max(BASE_GRID_PIXELS, (maxX - minX) * BASE_GRID_PIXELS);
        double height = Math.max(BASE_GRID_PIXELS, (maxY - minY) * BASE_GRID_PIXELS);
        double availableWidth = Math.max(1, viewportWidth - 2.0 * padding);
        double availableHeight = Math.max(1, viewportHeight - 2.0 * padding);
        return clampZoom(Math.min(availableWidth / width, availableHeight / height));
    }

    public static double worldToScreenX(double worldX, int viewportCenterX, double panX, double zoom) {
        return viewportCenterX + (worldX * BASE_GRID_PIXELS + panX) * zoom;
    }

    public static double worldToScreenY(double worldY, int viewportCenterY, double panY, double zoom) {
        return viewportCenterY + (worldY * BASE_GRID_PIXELS + panY) * zoom;
    }

    public static double screenToWorldX(double screenX, int viewportCenterX, double panX, double zoom) {
        return ((screenX - viewportCenterX) / zoom - panX) / BASE_GRID_PIXELS;
    }

    public static double screenToWorldY(double screenY, int viewportCenterY, double panY, double zoom) {
        return ((screenY - viewportCenterY) / zoom - panY) / BASE_GRID_PIXELS;
    }

    public static int nodePixelRadius(double nodeSize, double zoom) {
        return Math.max(2, (int) Math.round((BASE_NODE_PIXELS * nodeSize * zoom) * 0.5));
    }

    public static boolean isPointInsideNode(double mouseX, double mouseY, double nodeScreenX, double nodeScreenY, int radius) {
        return Math.abs(mouseX - nodeScreenX) <= radius && Math.abs(mouseY - nodeScreenY) <= radius;
    }

    public static boolean isNodeVisible(
            double nodeScreenX,
            double nodeScreenY,
            int radius,
            int clipLeft,
            int clipTop,
            int clipRight,
            int clipBottom
    ) {
        return (nodeScreenX + radius) >= clipLeft
                && (nodeScreenX - radius) <= clipRight
                && (nodeScreenY + radius) >= clipTop
                && (nodeScreenY - radius) <= clipBottom;
    }

    public static boolean isEdgeVisible(
            double x1,
            double y1,
            double x2,
            double y2,
            int clipLeft,
            int clipTop,
            int clipRight,
            int clipBottom
    ) {
        double minX = Math.min(x1, x2);
        double maxX = Math.max(x1, x2);
        double minY = Math.min(y1, y2);
        double maxY = Math.max(y1, y2);
        return maxX >= clipLeft && minX <= clipRight && maxY >= clipTop && minY <= clipBottom;
    }

    public static int completionPercentage(int completed, int total) {
        if (total <= 0 || completed <= 0) {
            return 0;
        }
        if (completed >= total) {
            return 100;
        }
        return (int) Math.round((completed * 100.0) / total);
    }
}
