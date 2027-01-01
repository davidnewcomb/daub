package com.github.davidnewcomb.daub;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;

/** Whole-image transformations and small raster helpers. */
public final class ImageOps {

    public static final int TYPE = BufferedImage.TYPE_INT_ARGB;

    private ImageOps() { }

    public static BufferedImage blank(int w, int h, Color fill) {
        BufferedImage img = new BufferedImage(Math.max(1, w), Math.max(1, h), TYPE);
        Graphics2D g = img.createGraphics();
        g.setColor(fill);
        g.fillRect(0, 0, img.getWidth(), img.getHeight());
        g.dispose();
        return img;
    }

    public static BufferedImage copy(BufferedImage src) {
        BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), TYPE);
        Graphics2D g = out.createGraphics();
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return out;
    }

    /** Converts any loaded image into the canvas format, flattening onto {@code background}. */
    public static BufferedImage normalize(BufferedImage src, Color background) {
        BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), TYPE);
        Graphics2D g = out.createGraphics();
        g.setColor(background);
        g.fillRect(0, 0, out.getWidth(), out.getHeight());
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return out;
    }

    /** Resizes the canvas without scaling its content (new area filled with {@code fill}). */
    public static BufferedImage resizeCanvas(BufferedImage src, int w, int h, Color fill) {
        BufferedImage out = blank(w, h, fill);
        Graphics2D g = out.createGraphics();
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return out;
    }

    public static BufferedImage scale(BufferedImage src, int w, int h, boolean smooth) {
        w = Math.max(1, w);
        h = Math.max(1, h);
        BufferedImage out = new BufferedImage(w, h, TYPE);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, smooth
                ? RenderingHints.VALUE_INTERPOLATION_BILINEAR
                : RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return out;
    }

    public static BufferedImage flipHorizontal(BufferedImage src) {
        return transformed(src, new AffineTransform(-1, 0, 0, 1, src.getWidth(), 0),
                src.getWidth(), src.getHeight());
    }

    public static BufferedImage flipVertical(BufferedImage src) {
        return transformed(src, new AffineTransform(1, 0, 0, -1, 0, src.getHeight()),
                src.getWidth(), src.getHeight());
    }

    /** Rotates by 90, 180 or 270 degrees clockwise. */
    public static BufferedImage rotate(BufferedImage src, int degrees) {
        int w = src.getWidth();
        int h = src.getHeight();
        AffineTransform t = new AffineTransform();
        int outW = w;
        int outH = h;
        switch (((degrees % 360) + 360) % 360) {
            case 90 -> { outW = h; outH = w; t.translate(h, 0); t.rotate(Math.PI / 2); }
            case 180 -> { t.translate(w, h); t.rotate(Math.PI); }
            case 270 -> { outW = h; outH = w; t.translate(0, w); t.rotate(-Math.PI / 2); }
            default -> { return copy(src); }
        }
        return transformed(src, t, outW, outH);
    }

    /** Stretch (percent) plus skew (degrees), as one transform. */
    public static BufferedImage stretchSkew(BufferedImage src, int horizPercent, int vertPercent,
                                            int horizSkewDeg, int vertSkewDeg,
                                            Color background, boolean smooth) {
        double sx = horizPercent / 100.0;
        double sy = vertPercent / 100.0;
        double shx = Math.tan(Math.toRadians(horizSkewDeg));
        double shy = Math.tan(Math.toRadians(vertSkewDeg));

        AffineTransform t = new AffineTransform(sx, 0, 0, sy, 0, 0);
        t.shear(shx, shy);

        double w = src.getWidth();
        double h = src.getHeight();
        double[] pts = {0, 0, w, 0, w, h, 0, h};
        t.transform(pts, 0, pts, 0, 4);
        double minX = Math.min(Math.min(pts[0], pts[2]), Math.min(pts[4], pts[6]));
        double minY = Math.min(Math.min(pts[1], pts[3]), Math.min(pts[5], pts[7]));
        double maxX = Math.max(Math.max(pts[0], pts[2]), Math.max(pts[4], pts[6]));
        double maxY = Math.max(Math.max(pts[1], pts[3]), Math.max(pts[5], pts[7]));

        BufferedImage out = blank((int) Math.round(maxX - minX), (int) Math.round(maxY - minY), background);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, smooth
                ? RenderingHints.VALUE_INTERPOLATION_BILINEAR
                : RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.translate(-minX, -minY);
        g.drawImage(src, t, null);
        g.dispose();
        return out;
    }

    public static BufferedImage invert(BufferedImage src) {
        BufferedImage out = copy(src);
        for (int y = 0; y < out.getHeight(); y++) {
            for (int x = 0; x < out.getWidth(); x++) {
                int argb = out.getRGB(x, y);
                out.setRGB(x, y, (argb & 0xFF000000) | (~argb & 0x00FFFFFF));
            }
        }
        return out;
    }

    public static BufferedImage grayscale(BufferedImage src) {
        BufferedImage out = copy(src);
        for (int y = 0; y < out.getHeight(); y++) {
            for (int x = 0; x < out.getWidth(); x++) {
                int argb = out.getRGB(x, y);
                int r = (argb >> 16) & 0xFF;
                int g = (argb >> 8) & 0xFF;
                int b = argb & 0xFF;
                int lum = (int) Math.round(0.299 * r + 0.587 * g + 0.114 * b);
                out.setRGB(x, y, (argb & 0xFF000000) | (lum << 16) | (lum << 8) | lum);
            }
        }
        return out;
    }

    /** Replaces every pixel matching {@code key} with a transparent pixel. */
    public static BufferedImage keyOut(BufferedImage src, Color key) {
        BufferedImage out = copy(src);
        int match = key.getRGB() & 0x00FFFFFF;
        for (int y = 0; y < out.getHeight(); y++) {
            for (int x = 0; x < out.getWidth(); x++) {
                if ((out.getRGB(x, y) & 0x00FFFFFF) == match) out.setRGB(x, y, 0);
            }
        }
        return out;
    }

    /** Flattens transparency onto an opaque image, for formats without an alpha channel. */
    public static BufferedImage flatten(BufferedImage src, Color background) {
        BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setColor(background);
        g.fillRect(0, 0, out.getWidth(), out.getHeight());
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return out;
    }

    private static BufferedImage transformed(BufferedImage src, AffineTransform t, int w, int h) {
        BufferedImage out = new BufferedImage(w, h, TYPE);
        Graphics2D g = out.createGraphics();
        g.drawImage(src, t, null);
        g.dispose();
        return out;
    }
}
