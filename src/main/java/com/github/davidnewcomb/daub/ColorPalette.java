package com.github.davidnewcomb.daub;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

import javax.swing.BorderFactory;
import javax.swing.JColorChooser;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/** The colour bar: the active pair on the left, then two rows of swatches. */
class ColorPalette extends JPanel {

    private static final Color[] DEFAULTS = {
            new Color(0x000000), new Color(0x7F7F7F), new Color(0x880015), new Color(0xED1C24),
            new Color(0xFF7F27), new Color(0xFFF200), new Color(0x22B14C), new Color(0x00A2E8),
            new Color(0x3F48CC), new Color(0xA349A4), new Color(0x4D2600), new Color(0x1A6B4A),
            new Color(0x005B7F), new Color(0x2B1B6B),
            new Color(0xFFFFFF), new Color(0xC3C3C3), new Color(0xB97A57), new Color(0xFFAEC9),
            new Color(0xFFC90E), new Color(0xEFE4B0), new Color(0xB5E61D), new Color(0x99D9EA),
            new Color(0x7092BE), new Color(0xC8BFE7), new Color(0xD9A066), new Color(0x8FD19E),
            new Color(0x8CC7E8), new Color(0x9A8CCB)
    };

    private final Settings settings;
    private final Color[] swatches = DEFAULTS.clone();

    ColorPalette(Settings settings) {
        this.settings = settings;
        setLayout(new BorderLayout(8, 0));
        setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));

        ActivePair pair = new ActivePair();
        settings.addListener(pair::repaint);
        add(pair, BorderLayout.WEST);

        JPanel grid = new JPanel(new GridLayout(2, swatches.length / 2, 1, 1));
        for (int i = 0; i < swatches.length; i++) {
            grid.add(new Swatch(i));
        }
        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.add(grid, BorderLayout.WEST);
        add(wrapper, BorderLayout.CENTER);
    }

    /** Opens the system colour chooser for the primary colour. */
    void editPrimary() {
        Color c = JColorChooser.showDialog(this, "Edit colour", settings.getPrimary());
        if (c != null) settings.setPrimary(c);
    }

    /** The overlapping primary / secondary indicator. */
    private class ActivePair extends JComponent {
        ActivePair() {
            setPreferredSize(new Dimension(46, 44));
            setToolTipText("Primary over background. Click to edit, right-click to swap.");
            addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    if (SwingUtilities.isRightMouseButton(e)) {
                        settings.swapColors();
                        return;
                    }
                    boolean onBack = e.getX() > 22 && e.getY() > 20;
                    Color start = onBack ? settings.getSecondary() : settings.getPrimary();
                    Color c = JColorChooser.showDialog(ColorPalette.this,
                            onBack ? "Background colour" : "Primary colour", start);
                    if (c == null) return;
                    if (onBack) {
                        settings.setSecondary(c);
                    } else {
                        settings.setPrimary(c);
                    }
                }
            });
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics;
            g.setColor(settings.getSecondary());
            g.fillRect(16, 14, 24, 24);
            g.setColor(Color.DARK_GRAY);
            g.drawRect(16, 14, 24, 24);
            g.setColor(settings.getPrimary());
            g.fillRect(4, 3, 24, 24);
            g.setColor(Color.DARK_GRAY);
            g.drawRect(4, 3, 24, 24);
        }
    }

    /** One palette slot: left sets the primary colour, right the background. */
    private class Swatch extends JComponent {
        private final int index;

        Swatch(int index) {
            this.index = index;
            setPreferredSize(new Dimension(18, 18));
            setToolTipText("Left-click: primary · Right-click: background · Double-click: edit");
            addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    if (e.getClickCount() == 2) {
                        Color c = JColorChooser.showDialog(ColorPalette.this, "Edit palette colour",
                                swatches[index]);
                        if (c != null) {
                            swatches[index] = c;
                            repaint();
                        }
                        return;
                    }
                    if (SwingUtilities.isRightMouseButton(e)) {
                        settings.setSecondary(swatches[index]);
                    } else {
                        settings.setPrimary(swatches[index]);
                    }
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            g.setColor(swatches[index]);
            g.fillRect(0, 0, getWidth(), getHeight());
            g.setColor(Color.GRAY);
            g.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
        }
    }
}
