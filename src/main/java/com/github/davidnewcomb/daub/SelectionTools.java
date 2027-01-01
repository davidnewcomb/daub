package com.github.davidnewcomb.daub;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.geom.Path2D;

/** Rectangular and free-form selection, including move and resize handles. */
final class SelectionTools {

    static final int HANDLE = 7;    // handle size in screen pixels

    private SelectionTools() { }

    private enum Mode { NONE, MARQUEE, MOVE, RESIZE }

    /** Indexes of the eight resize handles, clockwise from the top-left corner. */
    static Rectangle[] handles(Rectangle b, double scale) {
        int h = (int) Math.max(1, Math.round(HANDLE / Math.max(0.05, scale)));
        int midX = b.x + b.width / 2;
        int midY = b.y + b.height / 2;
        int[][] spots = {
                {b.x, b.y}, {midX, b.y}, {b.x + b.width, b.y},
                {b.x + b.width, midY}, {b.x + b.width, b.y + b.height},
                {midX, b.y + b.height}, {b.x, b.y + b.height}, {b.x, midY}
        };
        Rectangle[] out = new Rectangle[8];
        for (int i = 0; i < 8; i++) {
            out[i] = new Rectangle(spots[i][0] - h / 2, spots[i][1] - h / 2, h, h);
        }
        return out;
    }

    static class RectSelect implements Tool {
        Mode mode = Mode.NONE;
        Point anchor;
        Point current;
        int handle = -1;
        Rectangle startBounds;

        @Override
        public void press(ToolContext c, Point p, int button) {
            c.setButton(button);
            CanvasPanel canvas = c.canvas();
            Selection sel = canvas.getSelection();
            if (sel != null) {
                handle = handleAt(sel.getBounds(), p, canvas.getScale());
                if (handle >= 0) {
                    c.snapshot();
                    sel.lift(c.image(), c.settings().getSecondary(), false);
                    startBounds = sel.getBounds();
                    mode = Mode.RESIZE;
                    anchor = p;
                    return;
                }
                if (sel.getBounds().contains(p)) {
                    c.snapshot();
                    sel.lift(c.image(), c.settings().getSecondary(), c.isCtrl());
                    startBounds = sel.getBounds();
                    mode = Mode.MOVE;
                    anchor = p;
                    return;
                }
                canvas.commitSelection();
            }
            mode = Mode.MARQUEE;
            anchor = p;
            current = p;
            canvas.repaint();
        }

        @Override
        public void drag(ToolContext c, Point p) {
            Selection sel = c.canvas().getSelection();
            switch (mode) {
                case MARQUEE -> {
                    current = p;
                    c.repaint();
                }
                case MOVE -> {
                    if (sel == null) return;
                    Rectangle b = new Rectangle(startBounds);
                    b.translate(p.x - anchor.x, p.y - anchor.y);
                    sel.setBounds(b);
                    c.repaint();
                }
                case RESIZE -> {
                    if (sel == null) return;
                    sel.setBounds(resized(startBounds, handle, p.x - anchor.x, p.y - anchor.y));
                    c.repaint();
                }
                default -> { }
            }
        }

        @Override
        public void release(ToolContext c, Point p) {
            if (mode == Mode.MARQUEE && anchor != null) {
                Rectangle r = normalize(anchor, p);
                r = r.intersection(new Rectangle(0, 0, c.width(), c.height()));
                c.canvas().setSelection(r.width > 1 && r.height > 1 ? new Selection(r, null) : null);
            }
            mode = Mode.NONE;
            anchor = null;
            current = null;
            handle = -1;
            c.repaint();
        }

        @Override
        public void paintPreview(ToolContext c, Graphics2D g) {
            if (mode == Mode.MARQUEE && anchor != null && current != null) {
                Rectangle r = normalize(anchor, current);
                CanvasPainter.drawMarchingAnts(g, r, c.canvas().getScale());
            }
        }

        @Override
        public void cancel(ToolContext c) {
            mode = Mode.NONE;
            anchor = null;
            current = null;
        }

        @Override
        public Cursor cursor() { return Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR); }

        static Rectangle normalize(Point a, Point b) {
            return new Rectangle(Math.min(a.x, b.x), Math.min(a.y, b.y),
                    Math.abs(b.x - a.x), Math.abs(b.y - a.y));
        }

        static int handleAt(Rectangle bounds, Point p, double scale) {
            Rectangle[] hs = handles(bounds, scale);
            for (int i = 0; i < hs.length; i++) {
                if (hs[i].contains(p)) return i;
            }
            return -1;
        }

        static Rectangle resized(Rectangle start, int handle, int dx, int dy) {
            int x = start.x;
            int y = start.y;
            int w = start.width;
            int h = start.height;
            switch (handle) {
                case 0 -> { x += dx; y += dy; w -= dx; h -= dy; }
                case 1 -> { y += dy; h -= dy; }
                case 2 -> { y += dy; w += dx; h -= dy; }
                case 3 -> w += dx;
                case 4 -> { w += dx; h += dy; }
                case 5 -> h += dy;
                case 6 -> { x += dx; w -= dx; h += dy; }
                case 7 -> { x += dx; w -= dx; }
                default -> { }
            }
            return new Rectangle(x, y, Math.max(1, w), Math.max(1, h));
        }
    }

    /** Lasso selection: the dragged outline is closed automatically on release. */
    static class FreeSelect implements Tool {
        private Path2D.Float path;
        private final RectSelect fallback = new RectSelect();
        private boolean drawing;

        @Override
        public void press(ToolContext c, Point p, int button) {
            c.setButton(button);
            Selection sel = c.canvas().getSelection();
            if (sel != null && (sel.getBounds().contains(p)
                    || RectSelect.handleAt(sel.getBounds(), p, c.canvas().getScale()) >= 0)) {
                drawing = false;
                fallback.press(c, p, button);
                return;
            }
            if (sel != null) c.canvas().commitSelection();
            drawing = true;
            path = new Path2D.Float();
            path.moveTo(p.x, p.y);
            c.repaint();
        }

        @Override
        public void drag(ToolContext c, Point p) {
            if (!drawing) {
                fallback.drag(c, p);
                return;
            }
            if (path != null) {
                path.lineTo(p.x, p.y);
                c.repaint();
            }
        }

        @Override
        public void release(ToolContext c, Point p) {
            if (!drawing) {
                fallback.release(c, p);
                return;
            }
            drawing = false;
            if (path == null) return;
            path.closePath();
            Rectangle r = path.getBounds().intersection(new Rectangle(0, 0, c.width(), c.height()));
            c.canvas().setSelection(r.width > 1 && r.height > 1 ? new Selection(r, path) : null);
            path = null;
            c.repaint();
        }

        @Override
        public void paintPreview(ToolContext c, Graphics2D g) {
            if (drawing && path != null) {
                g.setColor(Color.BLACK);
                g.setStroke(new BasicStroke((float) (1 / Math.max(0.05, c.canvas().getScale())), BasicStroke.CAP_BUTT,
                        BasicStroke.JOIN_MITER, 1f, new float[]{3, 3}, 0));
                g.draw(path);
            } else {
                fallback.paintPreview(c, g);
            }
        }

        @Override
        public void cancel(ToolContext c) {
            drawing = false;
            path = null;
            fallback.cancel(c);
        }
    }
}
