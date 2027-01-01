package com.github.davidnewcomb.daub;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JPanel;
import javax.swing.JToggleButton;

/** The tool box: a two column grid of tools with the options strip beneath it. */
class ToolPalette extends JPanel {

    private final Map<String, JToggleButton> buttons = new LinkedHashMap<>();
    private final OptionsPanel options;
    private final CanvasPanel canvas;

    ToolPalette(CanvasPanel canvas, Settings settings) {
        this.canvas = canvas;
        this.options = new OptionsPanel(settings, canvas);
        setLayout(new BorderLayout());
        setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));

        JPanel grid = new JPanel(new GridLayout(0, 2, 2, 2));
        ButtonGroup group = new ButtonGroup();
        for (Tools.Entry entry : Tools.ALL) {
            JToggleButton b = new JToggleButton(ToolIcons.of(entry.id()));
            b.setToolTipText("<html><b>" + entry.name() + "</b><br>" + entry.tip() + "</html>");
            b.setFocusable(false);
            b.setPreferredSize(new Dimension(40, 34));
            b.addActionListener(e -> selectTool(entry.id()));
            group.add(b);
            grid.add(b);
            buttons.put(entry.id(), b);
        }
        add(grid, BorderLayout.NORTH);
        add(options, BorderLayout.CENTER);
        selectTool("pencil");
    }

    void selectTool(String id) {
        Tools.Entry entry = Tools.byId(id);
        canvas.setTool(entry.tool());
        buttons.get(id).setSelected(true);
        options.showOptionsFor(id);
    }

    /** Keeps the palette in step when the tool is changed from elsewhere (e.g. after a paste). */
    void syncWithCanvas() {
        for (Tools.Entry entry : Tools.ALL) {
            if (entry.tool() == canvas.getTool() && !buttons.get(entry.id()).isSelected()) {
                buttons.get(entry.id()).setSelected(true);
                options.showOptionsFor(entry.id());
            }
        }
    }
}
