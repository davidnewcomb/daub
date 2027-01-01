package com.github.davidnewcomb.daub;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.geom.Line2D;
import java.awt.image.BufferedImage;
import java.util.Random;

import javax.swing.Timer;

/** Pencil, Brush, Eraser and Airbrush: tools that paint continuously while dragged. */
final class FreehandTools {

    private FreehandTools() { }

    /** Shared plumbing for the drag-a-nib tools. */
    abstract static class StrokeTool implements Tool {
        Point last;

        @Override
        public void press(ToolContext c, Point p, int button) {
            c.setButton(button);
            c.snapshot();
            last = p;
            Graphics2D g = c.image().createGraphics();
            ToolContext.applyHints(g, c.settings());
            dab(c, g, p, p);
            g.dispose();
            c.repaint();
        }

        @Override
        public void drag(ToolContext c, Point p) {
            if (last == null) return;
            Graphics2D g = c.image().createGraphics();
            ToolContext.applyHints(g, c.settings());
            dab(c, g, last, p);
            g.dispose();
            last = p;
            c.repaint();
        }

        @Override
        public void release(ToolContext c, Point p) {
            drag(c, p);
            last = null;
        }

        @Override
        public void cancel(ToolContext c) { last = null; }

        abstract void dab(ToolContext c, Graphics2D g, Point from, Point to);
    }

    static class Pencil extends StrokeTool {
        @Override
        void dab(ToolContext c, Graphics2D g, Point from, Point to) {
            g.setColor(c.drawColor());
            g.setStroke(c.stroke(1));
            g.drawLine(from.x, from.y, to.x, to.y);
        }
    }

    static class Brush extends StrokeTool {
        @Override
        void dab(ToolContext c, Graphics2D g, Point from, Point to) {
            g.setColor(c.drawColor());
            int size = c.settings().getBrushSize();
            switch (c.settings().getBrushShape()) {
                case ROUND -> {
                    g.setStroke(new java.awt.BasicStroke(size, java.awt.BasicStroke.CAP_ROUND,
                            java.awt.BasicStroke.JOIN_ROUND));
                    g.draw(new Line2D.Float(from.x, from.y, to.x, to.y));
                }
                case SQUARE -> {
                    g.setStroke(new java.awt.BasicStroke(size, java.awt.BasicStroke.CAP_SQUARE,
                            java.awt.BasicStroke.JOIN_MITER));
                    g.draw(new Line2D.Float(from.x, from.y, to.x, to.y));
                }
                case SLASH_FORWARD -> stampAlong(g, from, to, size, true);
                case SLASH_BACK -> stampAlong(g, from, to, size, false);
            }
        }

        /** Calligraphic nib: a short slanted line stamped along the path. */
        private void stampAlong(Graphics2D g, Point from, Point to, int size, boolean forward) {
            g.setStroke(new java.awt.BasicStroke(1));
            int half = Math.max(1, size / 2);
            int steps = Math.max(1, (int) from.distance(to));
            for (int i = 0; i <= steps; i++) {
                int x = from.x + (to.x - from.x) * i / steps;
                int y = from.y + (to.y - from.y) * i / steps;
                if (forward) {
                    g.drawLine(x + half, y - half, x - half, y + half);
                } else {
                    g.drawLine(x - half, y - half, x + half, y + half);
                }
            }
        }
    }

    /**
     * Left button paints the background colour; the right button is a colour eraser,
     * replacing only the primary colour with the secondary one.
     */
    static class Eraser extends StrokeTool {
        @Override
        void dab(ToolContext c, Graphics2D g, Point from, Point to) {
            int size = c.settings().getEraserSize();
            if (c.isRightButton()) {
                replaceAlong(c, from, to, size);
                return;
            }
            g.setColor(c.settings().getSecondary());
            g.setStroke(new java.awt.BasicStroke(size, java.awt.BasicStroke.CAP_SQUARE,
                    java.awt.BasicStroke.JOIN_MITER));
            g.draw(new Line2D.Float(from.x, from.y, to.x, to.y));
        }

        private void replaceAlong(ToolContext c, Point from, Point to, int size) {
            BufferedImage img = c.image();
            int target = c.settings().getPrimary().getRGB() & 0x00FFFFFF;
            int replacement = c.settings().getSecondary().getRGB();
            int half = size / 2;
            int steps = Math.max(1, (int) from.distance(to));
            for (int i = 0; i <= steps; i++) {
                int cx = from.x + (to.x - from.x) * i / steps;
                int cy = from.y + (to.y - from.y) * i / steps;
                for (int y = cy - half; y <= cy + half; y++) {
                    for (int x = cx - half; x <= cx + half; x++) {
                        if (x < 0 || y < 0 || x >= img.getWidth() || y >= img.getHeight()) continue;
                        if ((img.getRGB(x, y) & 0x00FFFFFF) == target) img.setRGB(x, y, replacement);
                    }
                }
            }
        }

    }

    /** Sprays random dots inside a circle, and keeps spraying while the button is held. */
    static class Airbrush implements Tool {
        private final Random random = new Random();
        private final Timer timer;
        private ToolContext context;
        private Point at;

        Airbrush() {
            timer = new Timer(40, e -> {
                if (context != null && at != null) {
                    spray(context, at);
                    context.repaint();
                }
            });
            timer.setRepeats(true);
        }

        @Override
        public void press(ToolContext c, Point p, int button) {
            c.setButton(button);
            c.snapshot();
            context = c;
            at = p;
            spray(c, p);
            c.repaint();
            timer.start();
        }

        @Override
        public void drag(ToolContext c, Point p) {
            at = p;
            spray(c, p);
            c.repaint();
        }

        @Override
        public void release(ToolContext c, Point p) {
            timer.stop();
            at = null;
        }

        @Override
        public void cancel(ToolContext c) {
            timer.stop();
            at = null;
        }

        private void spray(ToolContext c, Point p) {
            BufferedImage img = c.image();
            int radius = Math.max(2, c.settings().getAirbrushSize() / 2);
            int dots = Math.max(4, radius * radius / 12);
            int rgb = c.drawColor().getRGB();
            for (int i = 0; i < dots; i++) {
                double angle = random.nextDouble() * Math.PI * 2;
                double dist = Math.sqrt(random.nextDouble()) * radius;
                int x = p.x + (int) Math.round(Math.cos(angle) * dist);
                int y = p.y + (int) Math.round(Math.sin(angle) * dist);
                if (x >= 0 && y >= 0 && x < img.getWidth() && y < img.getHeight()) {
                    img.setRGB(x, y, rgb);
                }
            }
        }
    }

    /** Eyedropper: picks a colour, then hands control back to the previous tool. */
    static class ColorPicker implements Tool {
        @Override
        public void press(ToolContext c, Point p, int button) {
            c.setButton(button);
            BufferedImage img = c.image();
            if (p.x < 0 || p.y < 0 || p.x >= img.getWidth() || p.y >= img.getHeight()) return;
            Color picked = new Color(img.getRGB(p.x, p.y), true);
            if (c.isRightButton()) {
                c.settings().setSecondary(picked);
            } else {
                c.settings().setPrimary(picked);
            }
        }

        @Override
        public void drag(ToolContext c, Point p) { }

        @Override
        public void release(ToolContext c, Point p) { c.canvas().revertToPreviousTool(); }
    }

    /** Scanline flood fill with exact colour matching. */
    static class Fill implements Tool {
        @Override
        public void press(ToolContext c, Point p, int button) {
            c.setButton(button);
            BufferedImage img = c.image();
            if (p.x < 0 || p.y < 0 || p.x >= img.getWidth() || p.y >= img.getHeight()) return;
            int target = img.getRGB(p.x, p.y);
            int replacement = c.drawColor().getRGB();
            if (target == replacement) return;
            c.snapshot();
            floodFill(img, p.x, p.y, target, replacement);
            c.repaint();
        }

        @Override
        public void drag(ToolContext c, Point p) { }

        @Override
        public void release(ToolContext c, Point p) { }

        private void floodFill(BufferedImage img, int startX, int startY, int target, int replacement) {
            int w = img.getWidth();
            int h = img.getHeight();
            java.util.ArrayDeque<Point> stack = new java.util.ArrayDeque<>();
            stack.push(new Point(startX, startY));
            while (!stack.isEmpty()) {
                Point p = stack.pop();
                int y = p.y;
                int x = p.x;
                while (x > 0 && img.getRGB(x - 1, y) == target) x--;
                boolean spanAbove = false;
                boolean spanBelow = false;
                while (x < w && img.getRGB(x, y) == target) {
                    img.setRGB(x, y, replacement);
                    if (y > 0) {
                        boolean match = img.getRGB(x, y - 1) == target;
                        if (match && !spanAbove) {
                            stack.push(new Point(x, y - 1));
                            spanAbove = true;
                        } else if (!match) {
                            spanAbove = false;
                        }
                    }
                    if (y < h - 1) {
                        boolean match = img.getRGB(x, y + 1) == target;
                        if (match && !spanBelow) {
                            stack.push(new Point(x, y + 1));
                            spanBelow = true;
                        } else if (!match) {
                            spanBelow = false;
                        }
                    }
                    x++;
                }
            }
        }
    }

    /** Magnifier: left click zooms in, right click zooms out. */
    static class Magnifier implements Tool {
        @Override
        public void press(ToolContext c, Point p, int button) {
            c.setButton(button);
            if (c.isRightButton()) {
                c.canvas().zoomOut();
            } else {
                c.canvas().zoomIn(p);
            }
        }

        @Override
        public void drag(ToolContext c, Point p) { }

        @Override
        public void release(ToolContext c, Point p) { }
    }
}
