package com.github.davidnewcomb.daub;

import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Point;
import java.awt.Rectangle;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

/** Cursor position, selection size, image size and zoom. */
class StatusBar extends JPanel {

    private final JLabel hint = new JLabel(" ");
    private final JLabel position = cell(110);
    private final JLabel size = cell(120);
    private final JLabel zoom = cell(60);

    private final CanvasPanel canvas;

    StatusBar(CanvasPanel canvas) {
        this.canvas = canvas;
        setLayout(new GridBagLayout());
        setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 6));

        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        add(hint, c);
        c.weightx = 0;
        for (JLabel label : new JLabel[]{position, size, zoom}) {
            add(label, c);
        }
        canvas.addChangeListener(this::refresh);
        refresh();
    }

    private void refresh() {
        Tools.Entry entry = Tools.of(canvas.getTool());
        if (entry != null) hint.setText(entry.name() + " — " + entry.tip());

        Point p = canvas.getCursorPosition();
        position.setText(p == null ? "–" : p.x + ", " + p.y + " px");

        Selection selection = canvas.getSelection();
        if (selection != null) {
            Rectangle b = selection.getBounds();
            size.setText("sel " + b.width + " × " + b.height);
        } else {
            size.setText(canvas.getImage().getWidth() + " × " + canvas.getImage().getHeight());
        }
        zoom.setText(Math.round(canvas.getScale() * 100) + "%");
    }

    private static JLabel cell(int width) {
        JLabel label = new JLabel(" ", SwingConstants.CENTER);
        label.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createEtchedBorder(),
                BorderFactory.createEmptyBorder(1, 6, 1, 6)));
        label.setPreferredSize(new Dimension(width, 20));
        label.setFont(label.getFont().deriveFont(11f));
        return label;
    }
}
