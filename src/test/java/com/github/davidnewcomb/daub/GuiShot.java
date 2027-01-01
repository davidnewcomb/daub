package com.github.davidnewcomb.daub;

import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;

/** Opens the window, paints a sample picture into it and writes a PNG of the result. */
public class GuiShot {

    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) { }
        });
        final Daub[] holder = new Daub[1];
        SwingUtilities.invokeAndWait(() -> {
            holder[0] = new Daub();
            holder[0].setSize(980, 700);
            holder[0].setVisible(true);
        });
        Thread.sleep(800);

        SwingUtilities.invokeAndWait(() -> {
            Daub frame = holder[0];
            CanvasPanel canvas = find(frame, CanvasPanel.class);
            Settings settings = canvas.getSettings();
            ToolContext c = new ToolContext(canvas, settings);

            settings.setSecondary(new Color(0xFFF7D6));
            canvas.applyEdit(img -> ImageOps.blank(img.getWidth(), img.getHeight(), new Color(0xFFF7D6)));

            settings.setPrimary(new Color(0x2F6FB2));
            settings.setFillMode(Settings.FillMode.OUTLINE_FILLED);
            settings.setSecondary(new Color(0x99D9EA));
            settings.setLineWidth(2);
            drag(c, Tools.byId("rectangle").tool(), 40, 60, 260, 220);

            settings.setSecondary(new Color(0x22B14C));
            drag(c, Tools.byId("ellipse").tool(), 300, 90, 470, 230);

            settings.setPrimary(new Color(0x880015));
            settings.setBrushSize(9);
            Tool brush = Tools.byId("brush").tool();
            brush.press(c, new Point(60, 300), MouseEvent.BUTTON1);
            for (int x = 60; x < 520; x += 6) {
                brush.drag(c, new Point(x, 300 + (int) (60 * Math.sin(x / 40.0))));
            }
            brush.release(c, new Point(520, 300));

            settings.setPrimary(new Color(0x1E1E24));
            settings.setTextFont(new Font(Font.SANS_SERIF, Font.BOLD, 26));
            settings.setOpaqueSelection(false);
            canvas.startTextEditing(new Rectangle(60, 390, 300, 40));
            JTextArea editor = find(canvas, JTextArea.class);
            editor.setText("Hello from Daub");
            canvas.commitText();

            // Switch to the brush so its options strip is on show.
            List<JToggleButton> buttons = new ArrayList<>();
            collect(frame, JToggleButton.class, buttons);
            buttons.get(7).doClick();

            canvas.setSelection(new Selection(new Rectangle(300, 90, 170, 140), null));
        });
        Thread.sleep(600);

        SwingUtilities.invokeAndWait(() -> {
            Daub frame = holder[0];
            BufferedImage shot = new BufferedImage(frame.getWidth(), frame.getHeight(),
                    BufferedImage.TYPE_INT_RGB);
            frame.paint(shot.getGraphics());
            try {
                ImageIO.write(shot, "png", new File(args[0]));
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
        System.exit(0);
    }

    static void drag(ToolContext c, Tool tool, int x1, int y1, int x2, int y2) {
        tool.press(c, new Point(x1, y1), MouseEvent.BUTTON1);
        tool.drag(c, new Point(x2, y2));
        tool.release(c, new Point(x2, y2));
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
}
