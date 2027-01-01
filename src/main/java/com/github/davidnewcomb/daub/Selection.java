package com.github.davidnewcomb.daub;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;

/**
 * A selected region. It starts as a marquee over untouched canvas pixels and
 * becomes "floating" once lifted, at which point it carries its own pixels and
 * can be moved, scaled or stamped back down.
 */
public class Selection {

    private Rectangle bounds;
    private Shape mask;             // null for a rectangular selection
    private BufferedImage pixels;   // null until lifted

    public Selection(Rectangle bounds, Shape mask) {
        this.bounds = new Rectangle(bounds);
        this.mask = mask;
    }

    public Rectangle getBounds() { return new Rectangle(bounds); }

    public void setBounds(Rectangle r) { bounds = new Rectangle(r); }

    public boolean isFloating() { return pixels != null; }

    public BufferedImage getPixels() { return pixels; }

    public void setPixels(BufferedImage image) { pixels = image; }

    /** Grabs the selected pixels off {@code canvas}; unless copying, erases them. */
    public void lift(BufferedImage canvas, Color background, boolean copy) {
        if (pixels != null) return;
        Rectangle r = bounds.intersection(new Rectangle(0, 0, canvas.getWidth(), canvas.getHeight()));
        if (r.isEmpty()) {
            pixels = ImageOps.blank(1, 1, new Color(0, 0, 0, 0));
            return;
        }
        BufferedImage grabbed = new BufferedImage(r.width, r.height, ImageOps.TYPE);
        Graphics2D g = grabbed.createGraphics();
        if (mask != null) {
            g.setClip(AffineTransform.getTranslateInstance(-r.x, -r.y).createTransformedShape(mask));
        }
        g.drawImage(canvas, -r.x, -r.y, null);
        g.dispose();

        if (!copy) {
            Graphics2D cg = canvas.createGraphics();
            cg.setColor(background);
            if (mask != null) {
                cg.fill(mask);
            } else {
                cg.fillRect(r.x, r.y, r.width, r.height);
            }
            cg.dispose();
        }
        pixels = grabbed;
        bounds = r;
        mask = null;
    }

    /** Draws the floating pixels into {@code g}, honouring transparent mode. */
    public void paint(Graphics2D g, Settings settings) {
        if (pixels == null) return;
        BufferedImage shown = settings.isOpaqueSelection()
                ? pixels
                : ImageOps.keyOut(pixels, settings.getSecondary());
        g.drawImage(shown, bounds.x, bounds.y, bounds.width, bounds.height, null);
    }

    /** Writes the floating pixels into the image at the selection's current place. */
    public void stamp(BufferedImage canvas, Settings settings) {
        if (pixels == null) return;
        Graphics2D g = canvas.createGraphics();
        ToolContext.applyHints(g, settings);
        paint(g, settings);
        g.dispose();
    }
}
