package com.github.davidnewcomb.daub;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Exercises the View menu's zoom group against a real viewport. */
@Tag("ui")
class FitTest {
    static Daub frame;
    static CanvasPanel canvas;
    static JScrollPane scroller;

    @BeforeAll
    static void openWindow() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) { }
            frame = new Daub();
            frame.setSize(900, 680);
            frame.setVisible(true);
        });
        settle();
        SwingUtilities.invokeAndWait(() -> {
            canvas = find(frame, CanvasPanel.class);
            scroller = find(frame, JScrollPane.class);
        });
    }

    @AfterAll
    static void closeWindow() throws Exception {
        SwingUtilities.invokeAndWait(() -> frame.dispose());
    }

    @Test
    void viewMenuSizesThePictureToTheWindow() throws Exception {
        // A picture larger than the window, so fitting has to shrink it.
        run(() -> canvas.applyEdit(img -> ImageOps.blank(1600, 1200, Color.WHITE)));
        expect(canvas.getScale() == 1, "starts at actual size");

        click("Full Page");
        expect(canvas.getFit() == CanvasPanel.Fit.PAGE, "Full Page sets the page fit mode");
        expect(fitsWidth() && fitsHeight(), "Full Page fits both ways");
        expect(touchesEdge(), "Full Page is as large as it can be");
        double page = canvas.getScale();
        expect(page < 1, "Full Page shrank the oversized picture");

        click("Full Width");
        expect(canvas.getFit() == CanvasPanel.Fit.WIDTH, "Full Width sets the width fit mode");
        expect(fitsWidth(), "Full Width fits the width");
        expect(Math.abs(scaledWidth() - available().width) <= 2, "Full Width uses the whole width");
        expect(canvas.getScale() >= page - 0.0005, "Full Width is at least as large as Full Page");

        click("Full Height");
        expect(canvas.getFit() == CanvasPanel.Fit.HEIGHT, "Full Height sets the height fit mode");
        expect(fitsHeight(), "Full Height fits the height");
        expect(Math.abs(scaledHeight() - available().height) <= 2, "Full Height uses the whole height");

        // A fit mode must follow the window as it is resized.
        double before = canvas.getScale();
        run(() -> frame.setSize(640, 520));
        settle();
        expect(canvas.getScale() != before, "fit follows the window size");
        expect(fitsHeight(), "still fits the height after the resize");
        run(() -> frame.setSize(900, 680));
        settle();

        click("Actual Size");
        expect(canvas.getFit() == CanvasPanel.Fit.NONE, "Actual Size leaves fit mode");
        expect(canvas.getScale() == 1, "Actual Size is 100%");

        click("4×");
        expect(canvas.getFit() == CanvasPanel.Fit.NONE && canvas.getScale() == 4, "4× zooms in");
        expect(!selected("Actual Size") && !selected("Full Page"), "the group is exclusive");

        click("Full Page");
        expect(selected("Full Page") && !selected("4×"), "picking a fit clears the fixed zoom");

        // Zooming by any other route drops the fit mode.
        run(() -> canvas.zoomIn(new java.awt.Point(10, 10)));
        expect(canvas.getFit() == CanvasPanel.Fit.NONE, "the magnifier leaves fit mode");

        click("Full Page");
        settle();
        Screens.shoot(frame, "fit.png");
    }

    // ------------------------------------------------------------- helpers

    static Dimension available() {
        Dimension extent = scroller.getViewport().getExtentSize();
        int padding = CanvasPanel.VIEW_PADDING * 2 + 7;
        return new Dimension(extent.width - padding, extent.height - padding);
    }

    static int scaledWidth() { return (int) Math.round(canvas.getImage().getWidth() * canvas.getScale()); }

    static int scaledHeight() { return (int) Math.round(canvas.getImage().getHeight() * canvas.getScale()); }

    static boolean fitsWidth() { return scaledWidth() <= available().width + 1; }

    static boolean fitsHeight() { return scaledHeight() <= available().height + 1; }

    /** True when the picture meets the viewport on at least one axis. */
    static boolean touchesEdge() {
        return Math.abs(scaledWidth() - available().width) <= 2
                || Math.abs(scaledHeight() - available().height) <= 2;
    }

    static void click(String label) throws Exception {
        run(() -> item(label).doClick());
        settle();
    }

    static boolean selected(String label) throws Exception {
        boolean[] out = new boolean[1];
        SwingUtilities.invokeAndWait(() -> out[0] = item(label).isSelected());
        return out[0];
    }

    static JMenuItem item(String label) {
        for (int m = 0; m < frame.getJMenuBar().getMenuCount(); m++) {
            JMenu menu = frame.getJMenuBar().getMenu(m);
            for (int i = 0; i < menu.getItemCount(); i++) {
                JMenuItem candidate = menu.getItem(i);
                if (candidate != null && label.equals(candidate.getText())) return candidate;
            }
        }
        throw new IllegalArgumentException("no menu item called " + label);
    }

    static void run(Runnable r) throws Exception { SwingUtilities.invokeAndWait(r); }

    static void settle() throws Exception {
        Thread.sleep(250);
        SwingUtilities.invokeAndWait(() -> { });
    }

    static <T> T find(Container root, Class<T> type) {
        List<T> out = new ArrayList<>();
        collect(root, type, out);
        return out.isEmpty() ? null : out.get(0);
    }

    static <T> void collect(Container root, Class<T> type, List<T> out) {
        for (Component child : root.getComponents()) {
            if (type.isInstance(child)) out.add(type.cast(child));
            if (child instanceof Container container) collect(container, type, out);
        }
    }

    static void expect(boolean ok, String what) {
        assertTrue(ok, what);
    }
}
