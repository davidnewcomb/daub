package com.github.davidnewcomb.daub;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;

import javax.swing.Icon;

/** Vector glyphs for the tool box, drawn at run time so there are no image assets. */
final class ToolIcons {

    private static final int SIZE = 18;
    private static final Color INK = new Color(0x1E1E24);
    private static final Color ACCENT = new Color(0x2F6FB2);

    private ToolIcons() { }

    static Icon of(String id) {
        return new Icon() {
            @Override
            public void paintIcon(Component c, Graphics graphics, int x, int y) {
                Graphics2D g = (Graphics2D) graphics.create(x, y, SIZE, SIZE);
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.setColor(INK);
                draw(g, id);
                g.dispose();
            }

            @Override
            public int getIconWidth() { return SIZE; }

            @Override
            public int getIconHeight() { return SIZE; }
        };
    }

    private static void draw(Graphics2D g, String id) {
        switch (id) {
            case "free-select" -> {
                g.setStroke(dashed());
                GeneralPath p = new GeneralPath();
                p.moveTo(4, 12);
                p.curveTo(2, 5, 9, 2, 12, 5);
                p.curveTo(16, 8, 13, 15, 8, 14);
                p.closePath();
                g.draw(p);
            }
            case "select" -> {
                g.setStroke(dashed());
                g.drawRect(3, 4, 12, 10);
            }
            case "eraser" -> {
                GeneralPath body = new GeneralPath();
                body.moveTo(3, 12);
                body.lineTo(9, 4);
                body.lineTo(15, 8);
                body.lineTo(9, 15);
                body.closePath();
                g.setColor(new Color(0xF2, 0xC0, 0xC0));
                g.fill(body);
                g.setColor(INK);
                g.draw(body);
                g.draw(new Line2D.Float(6, 8, 12, 12));
            }
            case "fill" -> {
                GeneralPath can = new GeneralPath();
                can.moveTo(4, 7);
                can.lineTo(11, 3);
                can.lineTo(14, 9);
                can.lineTo(7, 13);
                can.closePath();
                g.draw(can);
                g.draw(new Line2D.Float(13, 4, 16, 9));
                g.setColor(ACCENT);
                g.fill(new Ellipse2D.Float(12.5f, 11, 4, 5));
            }
            case "picker" -> {
                g.draw(new Line2D.Float(3, 15, 10, 8));
                g.draw(new Line2D.Float(9, 5, 14, 10));
                g.setColor(ACCENT);
                g.fill(new Ellipse2D.Float(10, 3, 6, 6));
            }
            case "magnifier" -> {
                g.draw(new Ellipse2D.Float(3, 3, 9, 9));
                g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(new Line2D.Float(11, 11, 15, 15));
            }
            case "pencil" -> {
                GeneralPath p = new GeneralPath();
                p.moveTo(3, 15);
                p.lineTo(4.5f, 11);
                p.lineTo(12, 3.5f);
                p.lineTo(15, 6.5f);
                p.lineTo(7.5f, 14);
                p.closePath();
                g.draw(p);
                g.draw(new Line2D.Float(4.5f, 11, 7.5f, 14));
            }
            case "brush" -> {
                GeneralPath p = new GeneralPath();
                p.moveTo(14, 3);
                p.lineTo(16, 5);
                p.lineTo(8, 12);
                p.lineTo(6, 10);
                p.closePath();
                g.draw(p);
                g.setColor(ACCENT);
                GeneralPath tip = new GeneralPath();
                tip.moveTo(6, 10);
                tip.lineTo(8, 12);
                tip.lineTo(4, 16);
                tip.closePath();
                g.fill(tip);
            }
            case "airbrush" -> {
                g.draw(new RoundRectangle2D.Float(4, 8, 5, 8, 2, 2));
                g.draw(new Line2D.Float(6.5f, 8, 6.5f, 5));
                g.setColor(ACCENT);
                for (int i = 0; i < 9; i++) {
                    float dx = 10 + (i % 3) * 2.5f;
                    float dy = 3 + (i / 3) * 3f;
                    g.fill(new Ellipse2D.Float(dx, dy, 1.6f, 1.6f));
                }
            }
            case "text" -> {
                g.setFont(g.getFont().deriveFont(java.awt.Font.BOLD, 13f));
                g.drawString("A", 5, 13);
                g.draw(new Line2D.Float(3, 16, 15, 16));
            }
            case "line" -> g.draw(new Line2D.Float(3, 14, 15, 4));
            case "curve" -> {
                Path2D.Float p = new Path2D.Float();
                p.moveTo(3, 14);
                p.curveTo(6, 2, 12, 16, 15, 4);
                g.draw(p);
            }
            case "rectangle" -> g.drawRect(3, 5, 12, 9);
            case "polygon" -> {
                GeneralPath p = new GeneralPath();
                p.moveTo(9, 3);
                p.lineTo(15, 8);
                p.lineTo(12, 15);
                p.lineTo(5, 14);
                p.lineTo(3, 7);
                p.closePath();
                g.draw(p);
            }
            case "ellipse" -> g.draw(new Ellipse2D.Float(3, 5, 12, 9));
            case "rounded" -> g.draw(new RoundRectangle2D.Float(3, 5, 12, 9, 5, 5));
            default -> g.drawRect(4, 4, 10, 10);
        }
    }

    private static BasicStroke dashed() {
        return new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1f,
                new float[]{2.2f, 2.2f}, 0);
    }

    /** Glyph used by the brush-shape chooser in the options strip. */
    static Icon brushShape(Settings.BrushShape shape, int size) {
        return new Icon() {
            @Override
            public void paintIcon(Component c, Graphics graphics, int x, int y) {
                Graphics2D g = (Graphics2D) graphics.create(x, y, 20, 20);
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(INK);
                float s = size;
                switch (shape) {
                    case ROUND -> g.fill(new Ellipse2D.Float(10 - s / 2, 10 - s / 2, s, s));
                    case SQUARE -> g.fillRect((int) (10 - s / 2), (int) (10 - s / 2), (int) s, (int) s);
                    case SLASH_FORWARD -> {
                        g.setStroke(new BasicStroke(1.6f));
                        g.draw(new Line2D.Float(10 + s / 2, 10 - s / 2, 10 - s / 2, 10 + s / 2));
                    }
                    case SLASH_BACK -> {
                        g.setStroke(new BasicStroke(1.6f));
                        g.draw(new Line2D.Float(10 - s / 2, 10 - s / 2, 10 + s / 2, 10 + s / 2));
                    }
                }
                g.dispose();
            }

            @Override
            public int getIconWidth() { return 20; }

            @Override
            public int getIconHeight() { return 20; }
        };
    }
}
