package com.github.davidnewcomb.daub;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;

/** Small shared painting helpers for overlays drawn in image space. */
final class CanvasPainter {

    private CanvasPainter() { }

    /** A two-tone dashed outline that stays one screen pixel wide at any scale. */
    static void drawMarchingAnts(Graphics2D g, Rectangle r, double scale) {
        float w = (float) (1 / Math.max(0.05, scale));
        float dash = (float) (4 / Math.max(0.05, scale));
        g.setStroke(new BasicStroke(w));
        g.setColor(Color.WHITE);
        g.drawRect(r.x, r.y, r.width, r.height);
        g.setStroke(new BasicStroke(w, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1f,
                new float[]{dash, dash}, 0));
        g.setColor(Color.BLACK);
        g.drawRect(r.x, r.y, r.width, r.height);
    }

    /** Solid white squares with a black edge, used for selection resize handles. */
    static void drawHandles(Graphics2D g, Rectangle bounds, double scale) {
        g.setStroke(new BasicStroke((float) (1 / Math.max(0.05, scale))));
        for (Rectangle h : SelectionTools.handles(bounds, scale)) {
            g.setColor(Color.WHITE);
            g.fillRect(h.x, h.y, h.width, h.height);
            g.setColor(Color.BLACK);
            g.drawRect(h.x, h.y, h.width, h.height);
        }
    }
}
