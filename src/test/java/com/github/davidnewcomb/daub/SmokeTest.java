package com.github.davidnewcomb.daub;

import java.awt.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Drives the tools with no window, checking the pixels that come out. */
class SmokeTest {

    @Test
    void paintsWithEveryTool() throws Exception {
        Settings settings = new Settings();
        CanvasPanel canvas = new CanvasPanel(settings, 200, 140);
        ToolContext c = new ToolContext(canvas, settings);
        BufferedImage img = canvas.getImage();

        expect(img.getWidth() == 200 && img.getHeight() == 140, "canvas size");
        expect(rgb(img, 5, 5) == 0xFFFFFF, "starts white");

        // Pencil
        settings.setPrimary(new Color(0xED1C24));
        Tool pencil = Tools.byId("pencil").tool();
        pencil.press(c, new Point(10, 10), java.awt.event.MouseEvent.BUTTON1);
        pencil.drag(c, new Point(60, 10));
        pencil.release(c, new Point(60, 10));
        expect(rgb(img, 30, 10) == 0xED1C24, "pencil drew");

        // Undo / redo
        canvas.undo();
        expect(rgb(canvas.getImage(), 30, 10) == 0xFFFFFF, "undo reverted pencil");
        canvas.redo();
        expect(rgb(canvas.getImage(), 30, 10) == 0xED1C24, "redo restored pencil");
        img = canvas.getImage();

        // Filled rectangle (outline primary, fill secondary)
        settings.setPrimary(Color.BLACK);
        settings.setSecondary(new Color(0x99D9EA));
        settings.setFillMode(Settings.FillMode.OUTLINE_FILLED);
        Tool rect = Tools.byId("rectangle").tool();
        rect.press(c, new Point(20, 30), java.awt.event.MouseEvent.BUTTON1);
        rect.drag(c, new Point(90, 80));
        rect.release(c, new Point(90, 80));
        expect(rgb(img, 55, 55) == 0x99D9EA, "rectangle filled with background colour");
        expect(rgb(img, 20, 30) == 0x000000, "rectangle outlined with primary colour");

        // Flood fill inside the rectangle
        settings.setPrimary(new Color(0xFFF200));
        Tools.byId("fill").tool().press(c, new Point(55, 55), java.awt.event.MouseEvent.BUTTON1);
        expect(rgb(img, 55, 55) == 0xFFF200, "flood fill recoloured the interior");
        expect(rgb(img, 5, 5) == 0xFFFFFF, "flood fill stayed inside the outline");

        // Ellipse with the right button uses the background colour
        settings.setFillMode(Settings.FillMode.FILLED);
        settings.setSecondary(new Color(0x22B14C));
        Tool ellipse = Tools.byId("ellipse").tool();
        ellipse.press(c, new Point(110, 30), java.awt.event.MouseEvent.BUTTON3);
        ellipse.drag(c, new Point(180, 90));
        ellipse.release(c, new Point(180, 90));
        expect(rgb(img, 145, 60) == 0x22B14C, "right button drew with the background colour");

        // Selection: lift, move, stamp
        settings.setSecondary(Color.WHITE);
        Selection sel = new Selection(new Rectangle(110, 30, 70, 60), null);
        canvas.setSelection(sel);
        sel.lift(canvas.getImage(), Color.WHITE, false);
        expect(rgb(canvas.getImage(), 145, 60) == 0xFFFFFF, "lifting cleared the source area");
        Rectangle moved = sel.getBounds();
        moved.translate(-6, 40);
        sel.setBounds(moved);
        canvas.commitSelection();
        expect(rgb(canvas.getImage(), 139, 100) == 0x22B14C, "selection stamped at its new home");

        // Text
        settings.setTextFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        settings.setPrimary(new Color(0x3F48CC));
        settings.setOpaqueSelection(false);
        canvas.startTextEditing(new Rectangle(14, 100, 120, 24));
        expect(canvas.isEditingText(), "text editor opened");
        canvas.commitText();
        expect(!canvas.isEditingText(), "empty text box leaves no mark");

        // Image operations
        BufferedImage flipped = ImageOps.flipHorizontal(canvas.getImage());
        expect(rgb(flipped, 199 - 30, 10) == 0xED1C24, "flip moved the pencil stroke");
        BufferedImage turned = ImageOps.rotate(canvas.getImage(), 90);
        expect(turned.getWidth() == 140 && turned.getHeight() == 200, "rotate swapped the axes");
        expect((ImageOps.invert(canvas.getImage()).getRGB(5, 5) & 0xFFFFFF) == 0x000000, "invert");
        expect(ImageOps.scale(canvas.getImage(), 50, 35, false).getWidth() == 50, "resample");
        expect(ImageOps.stretchSkew(canvas.getImage(), 200, 100, 0, 0, Color.WHITE, false)
                .getWidth() == 400, "stretch 200%");
        expect(ImageOps.stretchSkew(canvas.getImage(), 100, 100, 20, 0, Color.WHITE, false)
                .getWidth() > 200, "skew widened the picture");

        // Eraser, airbrush and picker
        settings.setSecondary(new Color(0xFFFFFF));
        Tool eraser = Tools.byId("eraser").tool();
        eraser.press(c, new Point(30, 10), java.awt.event.MouseEvent.BUTTON1);
        eraser.release(c, new Point(30, 10));
        expect(rgb(canvas.getImage(), 30, 10) == 0xFFFFFF, "eraser cleared to the background colour");

        canvas.getImage().setRGB(3, 3, 0xFF8800FF);
        Tools.byId("picker").tool().press(c, new Point(3, 3), java.awt.event.MouseEvent.BUTTON1);
        expect(settings.getPrimary().getRGB() == 0xFF8800FF, "picker took the colour under the cursor");

        // Curve: line, then two bends, then it stamps itself
        settings.setPrimary(new Color(0x880015));
        settings.setLineWidth(2);
        Tool curve = Tools.byId("curve").tool();
        int b1 = java.awt.event.MouseEvent.BUTTON1;
        curve.press(c, new Point(10, 130), b1);
        curve.drag(c, new Point(190, 130));
        curve.release(c, new Point(190, 130));
        curve.press(c, new Point(60, 100), b1);
        curve.release(c, new Point(60, 100));
        curve.press(c, new Point(140, 135), b1);
        curve.release(c, new Point(140, 135));
        expect(hasColor(canvas.getImage(), 0x880015), "curve committed after two bends");

        ImageIO.write(ImageOps.flatten(canvas.getImage(), Color.WHITE), "png",
                Screens.file("smoke.png"));
    }

    static int rgb(BufferedImage img, int x, int y) { return img.getRGB(x, y) & 0xFFFFFF; }

    static boolean hasColor(BufferedImage img, int target) {
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                if (rgb(img, x, y) == target) return true;
            }
        }
        return false;
    }

    static void expect(boolean ok, String what) {
        assertTrue(ok, what);
    }
}
