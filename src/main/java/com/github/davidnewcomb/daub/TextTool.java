package com.github.davidnewcomb.daub;

import java.awt.Cursor;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;

/**
 * Drags out a text box and hands it to the canvas, which shows an in-place
 * editor. The typed text is rasterised when the box is committed.
 */
class TextTool implements Tool {

    private Point anchor;
    private Point current;

    @Override
    public void press(ToolContext c, Point p, int button) {
        c.setButton(button);
        c.canvas().commitText();
        anchor = p;
        current = p;
    }

    @Override
    public void drag(ToolContext c, Point p) {
        current = p;
        c.repaint();
    }

    @Override
    public void release(ToolContext c, Point p) {
        if (anchor == null) return;
        Rectangle box = SelectionTools.RectSelect.normalize(anchor, p);
        if (box.width < 24 || box.height < 16) {
            // A plain click gets a default sized box anchored at the click point.
            box = new Rectangle(anchor.x, anchor.y, Math.max(160, box.width), Math.max(40, box.height));
        }
        anchor = null;
        current = null;
        c.canvas().startTextEditing(box);
    }

    @Override
    public void paintPreview(ToolContext c, Graphics2D g) {
        if (anchor != null && current != null) {
            CanvasPainter.drawMarchingAnts(g, SelectionTools.RectSelect.normalize(anchor, current),
                    c.canvas().getScale());
        }
    }

    @Override
    public void cancel(ToolContext c) {
        anchor = null;
        current = null;
        c.canvas().cancelText();
    }

    @Override
    public void commit(ToolContext c) { c.canvas().commitText(); }

    @Override
    public Cursor cursor() { return Cursor.getPredefinedCursor(Cursor.TEXT_CURSOR); }
}
