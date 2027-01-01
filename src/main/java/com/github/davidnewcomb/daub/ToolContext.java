package com.github.davidnewcomb.daub;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;

/** Everything a tool needs: the target image, the current settings and the view. */
public class ToolContext {

    private final CanvasPanel canvas;
    private final Settings settings;
    private int button = MouseEvent.BUTTON1;
    private boolean shift;
    private boolean ctrl;

    public ToolContext(CanvasPanel canvas, Settings settings) {
        this.canvas = canvas;
        this.settings = settings;
    }

    public CanvasPanel canvas() { return canvas; }

    public Settings settings() { return settings; }

    public BufferedImage image() { return canvas.getImage(); }

    public int width() { return image().getWidth(); }

    public int height() { return image().getHeight(); }

    void setButton(int b) { button = b; }

    void setShift(boolean b) { shift = b; }

    void setCtrl(boolean b) { ctrl = b; }

    /** Ctrl-dragging a selection leaves the original behind. */
    public boolean isCtrl() { return ctrl; }

    /** Shift constrains shapes to squares / circles / 45 degree lines. */
    public boolean isShift() { return shift; }

    public boolean isRightButton() { return button == MouseEvent.BUTTON3; }

    /** Colour drawn with: primary for the left button, secondary for the right. */
    public Color drawColor() {
        return isRightButton() ? settings.getSecondary() : settings.getPrimary();
    }

    /** The opposite colour, used to fill shapes. */
    public Color fillColor() {
        return isRightButton() ? settings.getPrimary() : settings.getSecondary();
    }

    /** Saves the image for undo. Call once at the start of an editing gesture. */
    public void snapshot() { canvas.snapshot(); }

    public void repaint() { canvas.repaint(); }

    /** A graphics context on the image, configured from the current settings. */
    public Graphics2D graphics() {
        Graphics2D g = image().createGraphics();
        applyHints(g, settings);
        g.setStroke(stroke(settings.getLineWidth()));
        g.setColor(drawColor());
        return g;
    }

    public BasicStroke stroke(int width) {
        return new BasicStroke(Math.max(1, width), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    }

    public static void applyHints(Graphics2D g, Settings settings) {
        Object aa = settings.isAntiAlias()
                ? RenderingHints.VALUE_ANTIALIAS_ON
                : RenderingHints.VALUE_ANTIALIAS_OFF;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, aa);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,
                settings.isAntiAlias() ? RenderingHints.VALUE_STROKE_NORMALIZE
                        : RenderingHints.VALUE_STROKE_PURE);
    }
}
