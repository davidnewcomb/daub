package com.github.davidnewcomb.daub;

import java.awt.Component;
import java.awt.image.BufferedImage;
import java.io.File;

import javax.imageio.ImageIO;

/** Where the tests put the pictures they render, so a change can be looked at. */
final class Screens {

    private Screens() { }

    static File file(String name) {
        File dir = new File("target/screenshots");
        dir.mkdirs();
        return new File(dir, name);
    }

    /** Paints a component into a PNG — no screen-capture permission needed. */
    static void shoot(Component component, String name) {
        BufferedImage shot = new BufferedImage(Math.max(1, component.getWidth()),
                Math.max(1, component.getHeight()), BufferedImage.TYPE_INT_RGB);
        component.paint(shot.getGraphics());
        try {
            ImageIO.write(shot, "png", file(name));
        } catch (Exception e) {
            throw new IllegalStateException("could not write " + name, e);
        }
    }
}
