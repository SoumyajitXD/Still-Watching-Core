package com.soumyajitxd.stillwatchingcore.client.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestGraphMathTest {
    @Test
    void coordinateTransformsZoomBoundsHitTestingAndCulling() {
        assertEquals(QuestGraphMath.MIN_ZOOM, QuestGraphMath.clampZoom(0.01));
        assertEquals(QuestGraphMath.MAX_ZOOM, QuestGraphMath.clampZoom(10.0));
        assertEquals(1.0, QuestGraphMath.clampZoom(Double.NaN));

        double sx = QuestGraphMath.worldToScreenX(-4.5, 400, 20.0, 1.5);
        double wx = QuestGraphMath.screenToWorldX(sx, 400, 20.0, 1.5);
        assertEquals(-4.5, wx, 1e-6);

        double sy = QuestGraphMath.worldToScreenY(2.25, 300, -15.0, 1.5);
        double wy = QuestGraphMath.screenToWorldY(sy, 300, -15.0, 1.5);
        assertEquals(2.25, wy, 1e-6);

        int r = QuestGraphMath.nodePixelRadius(1.0, 1.0);
        assertTrue(QuestGraphMath.isPointInsideNode(100 + r, 100 - r, 100, 100, r));
        assertFalse(QuestGraphMath.isPointInsideNode(100 + r + 1, 100, 100, 100, r));

        assertTrue(QuestGraphMath.isNodeVisible(95, 95, 10, 100, 100, 500, 400));
        assertFalse(QuestGraphMath.isNodeVisible(80, 80, 10, 100, 100, 500, 400));

        assertEquals(0, QuestGraphMath.completionPercentage(0, 25));
        assertEquals(48, QuestGraphMath.completionPercentage(12, 25));
        assertEquals(100, QuestGraphMath.completionPercentage(25, 25));
    }

    @Test
    void fitZoomFitsWideAndTallGraphsAndRespectsLimits() {
        double wide = QuestGraphMath.fitZoom(-10, -2, 10, 2, 300, 200, 20);
        assertEquals(260.0 / 560.0, wide, 1e-9);
        double tall = QuestGraphMath.fitZoom(-2, -10, 2, 10, 300, 200, 20);
        assertEquals(160.0 / 560.0, tall, 1e-9);
        assertEquals(QuestGraphMath.MIN_ZOOM,
                QuestGraphMath.fitZoom(-1000, -1000, 1000, 1000, 20, 20, 20));
    }

    @Test
    void edgeCullingAndSmallLargeWindowBoundsWorkCorrectly() {
        // Completely offscreen left
        assertFalse(QuestGraphMath.isEdgeVisible(10, 50, 80, 200, 100, 100, 500, 400));
        // Completely offscreen bottom
        assertFalse(QuestGraphMath.isEdgeVisible(150, 420, 300, 500, 100, 100, 500, 400));
        // Spanning across viewport even though both endpoints are outside
        assertTrue(QuestGraphMath.isEdgeVisible(50, 250, 600, 250, 100, 100, 500, 400));
        // Inside viewport
        assertTrue(QuestGraphMath.isEdgeVisible(120, 150, 300, 250, 100, 100, 500, 400));

        // Small window (GUI scale 4 / 320x240) vs large window (1920x1080)
        double smallFit = QuestGraphMath.fitZoom(-8, -5, 8, 5, 180, 160, 16);
        double largeFit = QuestGraphMath.fitZoom(-8, -5, 8, 5, 1400, 900, 24);
        assertTrue(smallFit >= QuestGraphMath.MIN_ZOOM && smallFit <= QuestGraphMath.MAX_ZOOM);
        assertTrue(largeFit >= smallFit && largeFit <= QuestGraphMath.MAX_ZOOM);
    }
}
