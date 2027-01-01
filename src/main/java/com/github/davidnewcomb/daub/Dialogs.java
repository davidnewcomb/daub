package com.github.davidnewcomb.daub;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.GridLayout;
import java.awt.Window;
import java.awt.image.BufferedImage;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;

/** Modal dialogs for the Image menu. */
final class Dialogs {

    private static final String LINKED = "linked";
    private static final String SEPARATE = "separate";

    private Dialogs() { }

    /** Canvas size, without scaling the picture. */
    static void attributes(Component parent, CanvasPanel canvas) {
        BufferedImage img = canvas.getImage();
        JSpinner width = spinner(img.getWidth(), 1, 10000);
        JSpinner height = spinner(img.getHeight(), 1, 10000);
        JPanel p = form(new String[]{"Width (px)", "Height (px)"}, new JComponent[]{width, height});
        p.add(new JLabel(" "));
        p.add(new JLabel("The picture is not scaled."));
        if (confirm(parent, p, "Attributes")) {
            canvas.resizeCanvas(value(width), value(height));
        }
    }

    /**
     * Percentage stretch plus degree skew. With "Aspect ratio" ticked the two axes move
     * together, so there is one figure for stretch and one for skew.
     */
    static void stretchSkew(Component parent, CanvasPanel canvas) {
        JSpinner stretch = spinner(100, 1, 1000);
        JSpinner skew = spinner(0, -89, 89);
        JSpinner hStretch = spinner(100, 1, 1000);
        JSpinner vStretch = spinner(100, 1, 1000);
        JSpinner hSkew = spinner(0, -89, 89);
        JSpinner vSkew = spinner(0, -89, 89);

        CardLayout cards = new CardLayout();
        JPanel body = new JPanel(cards);
        body.add(form(new String[]{"Stretch (%)", "Skew (°)"},
                new JComponent[]{stretch, skew}), LINKED);
        body.add(form(new String[]{"Stretch horizontal (%)", "Stretch vertical (%)",
                        "Skew horizontal (°)", "Skew vertical (°)"},
                new JComponent[]{hStretch, vStretch, hSkew, vSkew}), SEPARATE);

        JCheckBox linked = new JCheckBox("Aspect ratio", true);
        linked.setToolTipText("Stretch and skew both axes by the same amount");
        linked.setBorder(BorderFactory.createEmptyBorder(6, 8, 0, 8));
        linked.addActionListener(e -> {
            // Carry the figures across so neither view surprises the eye.
            if (linked.isSelected()) {
                stretch.setValue(value(hStretch));
                skew.setValue(value(hSkew));
            } else {
                hStretch.setValue(value(stretch));
                vStretch.setValue(value(stretch));
                hSkew.setValue(value(skew));
                vSkew.setValue(value(skew));
            }
            cards.show(body, linked.isSelected() ? LINKED : SEPARATE);
            Window dialog = SwingUtilities.getWindowAncestor(body);
            if (dialog != null) dialog.pack();
        });

        JPanel panel = new JPanel(new BorderLayout());
        panel.add(linked, BorderLayout.NORTH);
        panel.add(body, BorderLayout.CENTER);

        if (!confirm(parent, panel, "Stretch and skew")) return;
        boolean together = linked.isSelected();
        int horizStretch = together ? value(stretch) : value(hStretch);
        int vertStretch = together ? value(stretch) : value(vStretch);
        int horizSkew = together ? value(skew) : value(hSkew);
        int vertSkew = together ? value(skew) : value(vSkew);
        canvas.applyEdit(img -> ImageOps.stretchSkew(img, horizStretch, vertStretch,
                horizSkew, vertSkew, canvas.getSettings().getSecondary(),
                canvas.getSettings().isAntiAlias()));
    }

    static void flipRotate(Component parent, CanvasPanel canvas) {
        JRadioButton flipH = new JRadioButton("Flip horizontal", true);
        JRadioButton flipV = new JRadioButton("Flip vertical");
        JRadioButton rot90 = new JRadioButton("Rotate 90°");
        JRadioButton rot180 = new JRadioButton("Rotate 180°");
        JRadioButton rot270 = new JRadioButton("Rotate 270°");
        ButtonGroup group = new ButtonGroup();
        JPanel p = new JPanel(new GridLayout(0, 1));
        p.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        for (JRadioButton b : new JRadioButton[]{flipH, flipV, rot90, rot180, rot270}) {
            group.add(b);
            p.add(b);
        }
        if (!confirm(parent, p, "Flip and rotate")) return;
        if (flipH.isSelected()) {
            canvas.applyEdit(ImageOps::flipHorizontal);
        } else if (flipV.isSelected()) {
            canvas.applyEdit(ImageOps::flipVertical);
        } else if (rot90.isSelected()) {
            canvas.applyEdit(img -> ImageOps.rotate(img, 90));
        } else if (rot180.isSelected()) {
            canvas.applyEdit(img -> ImageOps.rotate(img, 180));
        } else {
            canvas.applyEdit(img -> ImageOps.rotate(img, 270));
        }
    }

    /** Resample the picture to a new pixel size. */
    static void resample(Component parent, CanvasPanel canvas) {
        BufferedImage img = canvas.getImage();
        JSpinner width = spinner(img.getWidth(), 1, 10000);
        JSpinner height = spinner(img.getHeight(), 1, 10000);
        JPanel p = form(new String[]{"Width (px)", "Height (px)"}, new JComponent[]{width, height});
        if (confirm(parent, p, "Resample picture")) {
            boolean smooth = canvas.getSettings().isAntiAlias();
            canvas.applyEdit(src -> ImageOps.scale(src, value(width), value(height), smooth));
        }
    }

    static void about(Component parent) {
        String text = """
                <html><h2>Daub</h2>
                <p>A bitmap painting program for the desktop, written in Java&nbsp;Swing.</p>
                <p>Left button draws with the primary colour, right button with the background colour.<br>
                Shift constrains shapes; Ctrl-drag copies a selection; Ctrl-wheel zooms.</p>
                </html>""";
        JOptionPane.showMessageDialog(parent, new JLabel(text), "About Daub",
                JOptionPane.INFORMATION_MESSAGE);
    }

    private static JPanel form(String[] labels, JComponent[] fields) {
        JPanel p = new JPanel(new GridLayout(0, 2, 6, 4));
        p.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        for (int i = 0; i < labels.length; i++) {
            p.add(new JLabel(labels[i]));
            p.add(fields[i]);
        }
        return p;
    }

    private static JSpinner spinner(int value, int min, int max) {
        return new JSpinner(new SpinnerNumberModel(value, min, max, 1));
    }

    private static int value(JSpinner s) { return (Integer) s.getValue(); }

    private static boolean confirm(Component parent, JComponent body, String title) {
        return JOptionPane.showConfirmDialog(parent, body, title,
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION;
    }
}
