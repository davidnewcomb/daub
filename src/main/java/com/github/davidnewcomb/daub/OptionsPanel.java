package com.github.davidnewcomb.daub;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.GridLayout;

import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.JToggleButton;

/** The strip under the tool box showing the options for the selected tool. */
class OptionsPanel extends JPanel {

    private final Settings settings;
    private final CanvasPanel canvas;

    OptionsPanel(Settings settings, CanvasPanel canvas) {
        this.settings = settings;
        this.canvas = canvas;
        setLayout(new BorderLayout());
        setBorder(BorderFactory.createEmptyBorder(6, 4, 6, 4));
        setPreferredSize(new Dimension(92, 120));
    }

    void showOptionsFor(String toolId) {
        removeAll();
        JPanel body = new JPanel();
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        switch (toolId) {
            case "brush" -> {
                body.add(shapeChooser());
                body.add(sizeSlider("Size", 1, 40, settings.getBrushSize(), settings::setBrushSize));
            }
            case "eraser" -> body.add(sizeSlider("Size", 2, 48, settings.getEraserSize(), settings::setEraserSize));
            case "airbrush" -> body.add(sizeSlider("Spread", 4, 60, settings.getAirbrushSize(), settings::setAirbrushSize));
            case "line", "curve" -> body.add(sizeSlider("Width", 1, 12, settings.getLineWidth(), settings::setLineWidth));
            case "rectangle", "ellipse", "rounded", "polygon" -> {
                body.add(fillModeChooser());
                body.add(sizeSlider("Width", 1, 12, settings.getLineWidth(), settings::setLineWidth));
            }
            case "select", "free-select" -> body.add(transparencyChooser());
            case "text" -> body.add(fontChooser());
            case "magnifier" -> body.add(zoomChooser());
            default -> { }
        }
        add(body, BorderLayout.NORTH);
        revalidate();
        repaint();
    }

    private JPanel sizeSlider(String label, int min, int max, int value, java.util.function.IntConsumer sink) {
        JPanel p = new JPanel(new BorderLayout(0, 2));
        p.setBorder(BorderFactory.createEmptyBorder(2, 0, 6, 0));
        JLabel caption = new JLabel(label + ": " + value);
        caption.setFont(caption.getFont().deriveFont(10f));
        JSlider slider = new JSlider(min, max, Math.min(max, Math.max(min, value)));
        slider.addChangeListener(e -> {
            caption.setText(label + ": " + slider.getValue());
            sink.accept(slider.getValue());
        });
        p.add(caption, BorderLayout.NORTH);
        p.add(slider, BorderLayout.CENTER);
        return p;
    }

    private JPanel shapeChooser() {
        JPanel p = new JPanel(new GridLayout(2, 2, 2, 2));
        ButtonGroup group = new ButtonGroup();
        for (Settings.BrushShape shape : Settings.BrushShape.values()) {
            JToggleButton b = new JToggleButton(ToolIcons.brushShape(shape, 9));
            b.setSelected(settings.getBrushShape() == shape);
            b.setToolTipText(shape.name().toLowerCase().replace('_', ' '));
            b.addActionListener(e -> settings.setBrushShape(shape));
            style(b);
            group.add(b);
            p.add(b);
        }
        return p;
    }

    private JPanel fillModeChooser() {
        JPanel p = new JPanel(new GridLayout(3, 1, 2, 2));
        ButtonGroup group = new ButtonGroup();
        String[] labels = {"Outline", "Outline + fill", "Solid fill"};
        Settings.FillMode[] modes = Settings.FillMode.values();
        for (int i = 0; i < modes.length; i++) {
            Settings.FillMode mode = modes[i];
            JToggleButton b = new JToggleButton(labels[i]);
            b.setFont(b.getFont().deriveFont(9f));
            b.setSelected(settings.getFillMode() == mode);
            b.addActionListener(e -> settings.setFillMode(mode));
            style(b);
            group.add(b);
            p.add(b);
        }
        return p;
    }

    private JPanel transparencyChooser() {
        JPanel p = new JPanel(new GridLayout(2, 1, 2, 2));
        ButtonGroup group = new ButtonGroup();
        JToggleButton opaque = new JToggleButton("Opaque");
        JToggleButton clear = new JToggleButton("Transparent");
        opaque.setSelected(settings.isOpaqueSelection());
        clear.setSelected(!settings.isOpaqueSelection());
        opaque.addActionListener(e -> settings.setOpaqueSelection(true));
        clear.addActionListener(e -> settings.setOpaqueSelection(false));
        for (JToggleButton b : new JToggleButton[]{opaque, clear}) {
            b.setFont(b.getFont().deriveFont(9f));
            b.setToolTipText("Transparent mode drops pixels matching the background colour");
            style(b);
            group.add(b);
            p.add(b);
        }
        return p;
    }

    private JPanel fontChooser() {
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        String[] families = GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames();
        JComboBox<String> family = new JComboBox<>(families);
        family.setSelectedItem(settings.getTextFont().getFamily());
        family.setFont(family.getFont().deriveFont(10f));
        family.setMaximumSize(new Dimension(84, 24));

        Integer[] sizes = {8, 9, 10, 11, 12, 14, 16, 18, 20, 24, 28, 36, 48, 72};
        JComboBox<Integer> size = new JComboBox<>(sizes);
        size.setSelectedItem(settings.getTextFont().getSize());
        size.setFont(size.getFont().deriveFont(10f));
        size.setMaximumSize(new Dimension(84, 24));

        JCheckBox bold = new JCheckBox("Bold", settings.getTextFont().isBold());
        JCheckBox italic = new JCheckBox("Italic", settings.getTextFont().isItalic());
        bold.setFont(bold.getFont().deriveFont(10f));
        italic.setFont(italic.getFont().deriveFont(10f));

        Runnable apply = () -> {
            int style = (bold.isSelected() ? Font.BOLD : 0) | (italic.isSelected() ? Font.ITALIC : 0);
            settings.setTextFont(new Font((String) family.getSelectedItem(), style,
                    (Integer) size.getSelectedItem()));
        };
        family.addActionListener(e -> apply.run());
        size.addActionListener(e -> apply.run());
        bold.addActionListener(e -> apply.run());
        italic.addActionListener(e -> apply.run());

        p.add(family);
        p.add(Box.createVerticalStrut(3));
        p.add(size);
        p.add(bold);
        p.add(italic);
        return p;
    }

    private JPanel zoomChooser() {
        JPanel p = new JPanel(new GridLayout(3, 2, 2, 2));
        for (int level : CanvasPanel.ZOOM_LEVELS) {
            JToggleButton b = new JToggleButton(level + "x");
            b.setFont(b.getFont().deriveFont(9f));
            b.setSelected(Math.abs(canvas.getScale() - level) < 0.0005);
            b.addActionListener(e -> canvas.setZoom(level));
            style(b);
            p.add(b);
        }
        return p;
    }

    private static void style(AbstractButton b) {
        b.setFocusable(false);
        b.setMargin(new java.awt.Insets(1, 1, 1, 1));
    }
}
