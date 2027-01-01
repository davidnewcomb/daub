package com.github.davidnewcomb.daub;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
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

/** Drives the Stretch and skew dialog, linked and unlinked. */
@Tag("ui")
class StretchTest {
    static Daub frame;
    static CanvasPanel canvas;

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
        settle(300);
        SwingUtilities.invokeAndWait(() -> canvas = find(frame, CanvasPanel.class));
    }

    @AfterAll
    static void closeWindow() throws Exception {
        SwingUtilities.invokeAndWait(() -> frame.dispose());
    }

    @Test
    void tickedShowsOneFigureForEachAndScalesBothAxes() throws Exception {
        // Aspect ratio on: one figure each, applied to both axes.
        reset(200, 100);
        JDialog dialog = openDialog();
        JCheckBox aspect = find(dialog, JCheckBox.class);
        expect(aspect != null && "Aspect ratio".equals(aspect.getText()), "the dialog has an Aspect ratio box");
        expect(aspect.isSelected(), "Aspect ratio starts ticked");
        expect(showingSpinners(dialog).size() == 2, "ticked shows one stretch and one skew ["
                + showingSpinners(dialog).size() + "]");
        Screens.shoot(dialog, "stretch-linked.png");
        set(showingSpinners(dialog).get(0), 200);       // stretch
        ok(dialog);
        settle(300);
        expect(canvas.getImage().getWidth() == 400 && canvas.getImage().getHeight() == 200,
                "one stretch figure scales both axes [" + size() + "]");
    }

    @Test
    void untickedStretchesTheAxesIndependently() throws Exception {
        // Aspect ratio off: the four separate figures come back.
        reset(200, 100);
        JDialog dialog = openDialog();
        JCheckBox box = find(dialog, JCheckBox.class);
        SwingUtilities.invokeAndWait(box::doClick);
        settle(200);
        expect(!box.isSelected(), "the box unticks");
        List<JSpinner> four = showingSpinners(dialog);
        expect(four.size() == 4, "unticked shows both axes [" + four.size() + "]");
        Screens.shoot(dialog, "stretch-free.png");
        set(four.get(0), 50);       // stretch horizontal
        set(four.get(1), 300);      // stretch vertical
        ok(dialog);
        settle(300);
        expect(canvas.getImage().getWidth() == 100 && canvas.getImage().getHeight() == 300,
                "the axes stretch independently [" + size() + "]");
    }

    @Test
    void figuresCarryAcrossTheToggle() throws Exception {
        // Figures carry across when the box is toggled.
        reset(200, 100);
        JDialog dialog = openDialog();
        JCheckBox toggle = find(dialog, JCheckBox.class);
        set(showingSpinners(dialog).get(0), 150);
        SwingUtilities.invokeAndWait(toggle::doClick);
        settle(200);
        List<JSpinner> separate = showingSpinners(dialog);
        expect((Integer) separate.get(0).getValue() == 150 && (Integer) separate.get(1).getValue() == 150,
                "the linked figure carries into both axes");
        set(separate.get(1), 250);
        SwingUtilities.invokeAndWait(toggle::doClick);
        settle(200);
        expect((Integer) showingSpinners(dialog).get(0).getValue() == 150,
                "going back keeps the horizontal figure");
        cancel(dialog);
        settle(200);
        expect(canvas.getImage().getWidth() == 200, "cancelling changes nothing [" + size() + "]");
    }

    @Test
    void tickedSkewShearsBothAxes() throws Exception {
        // A skew with the box ticked shears both ways, so the picture grows on both axes.
        reset(200, 100);
        JDialog dialog = openDialog();
        set(showingSpinners(dialog).get(1), 20);        // skew
        ok(dialog);
        settle(300);
        expect(canvas.getImage().getWidth() > 200 && canvas.getImage().getHeight() > 100,
                "one skew figure shears both axes [" + size() + "]");
    }

    // ------------------------------------------------------------- helpers

    static String size() {
        return canvas.getImage().getWidth() + "x" + canvas.getImage().getHeight();
    }

    static void reset(int w, int h) throws Exception {
        SwingUtilities.invokeAndWait(() ->
                canvas.setImage(ImageOps.blank(w, h, Color.WHITE), true));
        settle(100);
    }

    static JDialog openDialog() throws Exception {
        SwingUtilities.invokeLater(() -> item("Stretch / Skew…").doClick());
        settle(600);
        JDialog dialog = visibleDialog();
        expect(dialog != null, "the Stretch and skew dialog appeared");
        return dialog;
    }

    /** Only the card on show counts — the other one is still a child of the panel. */
    static List<JSpinner> showingSpinners(Container root) {
        List<JSpinner> all = new ArrayList<>();
        collect(root, JSpinner.class, all);
        List<JSpinner> showing = new ArrayList<>();
        for (JSpinner spinner : all) {
            if (spinner.isShowing()) showing.add(spinner);
        }
        return showing;
    }

    static void set(JSpinner spinner, int value) throws Exception {
        SwingUtilities.invokeAndWait(() -> spinner.setValue(value));
    }

    static void ok(JDialog dialog) throws Exception { press(dialog, "OK"); }

    static void cancel(JDialog dialog) throws Exception { press(dialog, "Cancel"); }

    static void press(JDialog dialog, String text) throws Exception {
        List<JButton> buttons = new ArrayList<>();
        collect(dialog, JButton.class, buttons);
        JButton target = buttons.stream().filter(b -> text.equalsIgnoreCase(b.getText()))
                .findFirst().orElseThrow();
        SwingUtilities.invokeAndWait(target::doClick);
    }

    static JDialog visibleDialog() {
        for (Window window : Window.getWindows()) {
            if (window instanceof JDialog dialog && dialog.isVisible()) return dialog;
        }
        return null;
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

    static void settle(int millis) throws Exception {
        Thread.sleep(millis);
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
