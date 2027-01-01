package com.github.davidnewcomb.daub;

import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Shape;
import java.awt.geom.CubicCurve2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.QuadCurve2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;

/** Line, Curve, Rectangle, Rounded rectangle, Ellipse and Polygon. */
final class ShapeTools {

    private ShapeTools() { }

    /** Strokes and/or fills a shape according to the current fill mode. */
    static void paint(ToolContext c, Graphics2D g, Shape shape, boolean fillable) {
        Settings s = c.settings();
        if (fillable && s.getFillMode() != Settings.FillMode.OUTLINE) {
            g.setColor(s.getFillMode() == Settings.FillMode.FILLED ? c.drawColor() : c.fillColor());
            g.fill(shape);
        }
        if (!fillable || s.getFillMode() != Settings.FillMode.FILLED) {
            g.setColor(c.drawColor());
            g.setStroke(c.stroke(s.getLineWidth()));
            g.draw(shape);
        }
    }

    /** Drag-out shapes: press, drag to size, release to stamp. */
    abstract static class DragShapeTool implements Tool {
        Point start;
        Point end;

        @Override
        public void press(ToolContext c, Point p, int button) {
            c.setButton(button);
            start = p;
            end = p;
        }

        @Override
        public void drag(ToolContext c, Point p) {
            end = p;
            c.repaint();
        }

        @Override
        public void release(ToolContext c, Point p) {
            if (start == null) return;
            end = p;
            c.snapshot();
            Graphics2D g = c.graphics();
            paint(c, g, shape(c), fillable());
            g.dispose();
            start = null;
            end = null;
            c.repaint();
        }

        @Override
        public void paintPreview(ToolContext c, Graphics2D g) {
            if (start != null && end != null) paint(c, g, shape(c), fillable());
        }

        @Override
        public void cancel(ToolContext c) {
            start = null;
            end = null;
        }

        boolean fillable() { return true; }

        /** Bounding box of the current drag, squared off when Shift is held. */
        Rectangle2D.Float box(ToolContext c) {
            int x = Math.min(start.x, end.x);
            int y = Math.min(start.y, end.y);
            int w = Math.abs(end.x - start.x);
            int h = Math.abs(end.y - start.y);
            if (c.isShift()) {
                int side = Math.max(w, h);
                if (end.x < start.x) x = start.x - side;
                if (end.y < start.y) y = start.y - side;
                w = side;
                h = side;
            }
            return new Rectangle2D.Float(x, y, w, h);
        }

        abstract Shape shape(ToolContext c);
    }

    static class LineTool extends DragShapeTool {
        @Override
        boolean fillable() { return false; }

        @Override
        Shape shape(ToolContext c) {
            Point to = end;
            if (c.isShift()) to = constrain(start, end);
            return new Line2D.Float(start.x, start.y, to.x, to.y);
        }

        /** Snaps to the nearest 45 degree direction. */
        static Point constrain(Point from, Point to) {
            int dx = to.x - from.x;
            int dy = to.y - from.y;
            double angle = Math.atan2(dy, dx);
            double step = Math.PI / 4;
            double snapped = Math.round(angle / step) * step;
            double len = Math.hypot(dx, dy);
            return new Point(from.x + (int) Math.round(Math.cos(snapped) * len),
                    from.y + (int) Math.round(Math.sin(snapped) * len));
        }
    }

    static class RectangleTool extends DragShapeTool {
        @Override
        Shape shape(ToolContext c) { return box(c); }
    }

    static class RoundRectangleTool extends DragShapeTool {
        @Override
        Shape shape(ToolContext c) {
            Rectangle2D.Float b = box(c);
            float arc = Math.min(24, Math.min(b.width, b.height) / 3f);
            return new RoundRectangle2D.Float(b.x, b.y, b.width, b.height, arc, arc);
        }
    }

    static class EllipseTool extends DragShapeTool {
        @Override
        Shape shape(ToolContext c) {
            Rectangle2D.Float b = box(c);
            return new Ellipse2D.Float(b.x, b.y, b.width, b.height);
        }
    }

    /**
     * Three-step curve: drag the base line, then bend it with up to two more drags.
     * The curve is stamped once the second bend finishes.
     */
    static class CurveTool implements Tool {
        private Point from;
        private Point to;
        private Point control1;
        private Point control2;
        private int stage;          // 0 = drawing the line, 1 and 2 = bending
        private boolean dragging;

        @Override
        public void press(ToolContext c, Point p, int button) {
            c.setButton(button);
            dragging = true;
            if (stage == 0) {
                from = p;
                to = p;
            } else if (stage == 1) {
                control1 = p;
            } else {
                control2 = p;
            }
        }

        @Override
        public void drag(ToolContext c, Point p) {
            if (!dragging) return;
            if (stage == 0) {
                to = p;
            } else if (stage == 1) {
                control1 = p;
            } else {
                control2 = p;
            }
            c.repaint();
        }

        @Override
        public void release(ToolContext c, Point p) {
            if (!dragging) return;
            dragging = false;
            drag(c, p);
            stage++;
            if (stage > 2) commit(c);
            c.repaint();
        }

        @Override
        public void paintPreview(ToolContext c, Graphics2D g) {
            if (from != null && to != null) paint(c, g, curve(), false);
        }

        @Override
        public void commit(ToolContext c) {
            if (from == null || to == null) return;
            c.snapshot();
            Graphics2D g = c.graphics();
            paint(c, g, curve(), false);
            g.dispose();
            reset();
            c.repaint();
        }

        @Override
        public void cancel(ToolContext c) {
            reset();
            c.repaint();
        }

        private void reset() {
            from = to = control1 = control2 = null;
            stage = 0;
            dragging = false;
        }

        private Shape curve() {
            if (control1 == null) return new Line2D.Float(from.x, from.y, to.x, to.y);
            if (control2 == null) {
                return new QuadCurve2D.Float(from.x, from.y, control1.x, control1.y, to.x, to.y);
            }
            return new CubicCurve2D.Float(from.x, from.y, control1.x, control1.y,
                    control2.x, control2.y, to.x, to.y);
        }
    }

    /** Click to add corners; double-click, or click back on the first corner, to close. */
    static class PolygonTool implements Tool {
        private final List<Point> points = new ArrayList<>();
        private Point cursor;

        @Override
        public void press(ToolContext c, Point p, int button) {
            c.setButton(button);
            if (points.size() > 2 && p.distance(points.get(0)) <= 4) {
                commit(c);
                return;
            }
            points.add(p);
            cursor = p;
        }

        @Override
        public void drag(ToolContext c, Point p) {
            cursor = p;
            c.repaint();
        }

        @Override
        public void release(ToolContext c, Point p) {
            cursor = p;
            c.repaint();
        }

        @Override
        public boolean handlesDoubleClick() { return true; }

        @Override
        public void doubleClick(ToolContext c, Point p) { commit(c); }

        @Override
        public void paintPreview(ToolContext c, Graphics2D g) {
            if (points.isEmpty()) return;
            Path2D.Float path = path(false);
            if (cursor != null) path.lineTo(cursor.x, cursor.y);
            g.setColor(c.drawColor());
            g.setStroke(c.stroke(c.settings().getLineWidth()));
            g.draw(path);
        }

        @Override
        public void commit(ToolContext c) {
            if (points.size() < 2) {
                reset();
                return;
            }
            c.snapshot();
            Graphics2D g = c.graphics();
            paint(c, g, path(true), true);
            g.dispose();
            reset();
            c.repaint();
        }

        @Override
        public void cancel(ToolContext c) {
            reset();
            c.repaint();
        }

        private void reset() {
            points.clear();
            cursor = null;
        }

        private Path2D.Float path(boolean close) {
            Path2D.Float path = new Path2D.Float();
            path.moveTo(points.get(0).x, points.get(0).y);
            for (int i = 1; i < points.size(); i++) path.lineTo(points.get(i).x, points.get(i).y);
            if (close) path.closePath();
            return path;
        }
    }
}
