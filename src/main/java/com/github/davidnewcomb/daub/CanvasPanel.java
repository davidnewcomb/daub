package com.github.davidnewcomb.daub;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;

/** The drawing surface: owns the bitmap, the scale, the selection and the undo history. */
public final class CanvasPanel extends JPanel {

    /** Zoom steps offered by the View menu and the magnifier. */
    public static final int[] ZOOM_LEVELS = {1, 2, 4, 6, 8, 12};

    private static final double MIN_SCALE = 0.02;
    private static final double MAX_SCALE = 12;

    private static final int HANDLE = 6;        // canvas resize handle, screen pixels

    /** Space the view leaves around the canvas, which the fit modes must allow for. */
    public static final int VIEW_PADDING = 12;

    /** How the scale is chosen: a fixed zoom, or sized to the window. */
    public enum Fit { NONE, PAGE, WIDTH, HEIGHT }

    private final Settings settings;
    private final History history = new History();
    private final ToolContext context;
    private final List<Runnable> changeListeners = new ArrayList<>();

    private BufferedImage image;
    private Tool tool;
    private Tool previousTool;
    private Selection selection;
    private double scale = 1;
    private Fit fit = Fit.NONE;
    private boolean fitting;
    private boolean grid;
    private boolean dirty;

    private Point cursorPos;
    private int resizeHandle = -1;              // 0 = right, 1 = bottom, 2 = corner
    private Rectangle resizePreview;

    private JTextArea textEditor;
    private Rectangle textBox;

    public CanvasPanel(Settings settings, int width, int height) {
        this.settings = settings;
        this.context = new ToolContext(this, settings);
        this.image = ImageOps.blank(width, height, Color.WHITE);
        this.tool = Tools.byId("pencil").tool();
        setLayout(null);
        setOpaque(true);
        setBackground(new Color(0x9B, 0x9B, 0xA5));
        setFocusable(true);
        history.setOnChange(this::fireChanged);
        settings.addListener(this::syncTextEditor);
        installMouseHandlers();
        installKeyBindings();
        updatePreferredSize();
    }

    // ---------------------------------------------------------------- state

    public BufferedImage getImage() { return image; }

    public Settings getSettings() { return settings; }

    public History getHistory() { return history; }

    public Selection getSelection() { return selection; }

    /** Screen pixels per image pixel; 1.0 is actual size. */
    public double getScale() { return scale; }

    public Fit getFit() { return fit; }

    public boolean isDirty() { return dirty; }

    public void setDirty(boolean b) { dirty = b; fireChanged(); }

    public void addChangeListener(Runnable r) { changeListeners.add(r); }

    private void fireChanged() { for (Runnable r : changeListeners) r.run(); }

    public Point getCursorPosition() { return cursorPos; }

    public void setImage(BufferedImage newImage, boolean clearHistory) {
        commitText();
        selection = null;
        image = newImage;
        if (clearHistory) {
            history.clear();
            dirty = false;
        }
        updatePreferredSize();
        refit();
        revalidate();
        repaint();
        fireChanged();
    }

    /** Replaces the image as an undoable edit. */
    public void applyEdit(java.util.function.UnaryOperator<BufferedImage> op) {
        commitSelection();
        commitText();
        snapshot();
        image = op.apply(image);
        updatePreferredSize();
        refit();
        revalidate();
        repaint();
        fireChanged();
    }

    public void snapshot() {
        history.push(image);
        dirty = true;
    }

    public void undo() {
        commitText();
        BufferedImage previous = history.undo(image);
        if (previous != null) {
            selection = null;
            image = previous;
            dirty = true;
            updatePreferredSize();
            revalidate();
            repaint();
            fireChanged();
        }
    }

    public void redo() {
        commitText();
        BufferedImage next = history.redo(image);
        if (next != null) {
            selection = null;
            image = next;
            dirty = true;
            updatePreferredSize();
            revalidate();
            repaint();
            fireChanged();
        }
    }

    // ---------------------------------------------------------------- tools

    public Tool getTool() { return tool; }

    public void setTool(Tool next) {
        if (tool == next) return;
        tool.commit(context);
        commitText();
        commitSelection();
        previousTool = tool;
        tool = next;
        setCursor(tool.cursor());
        repaint();
        fireChanged();
    }

    /** Used by the colour picker to hand control back once a colour is taken. */
    public void revertToPreviousTool() {
        if (previousTool != null) {
            Tool back = previousTool;
            previousTool = null;
            setTool(back);
        }
    }

    // ------------------------------------------------------------- zoom/view

    /** Sets a fixed scale, leaving any fit mode behind. */
    public void setZoom(double z) {
        fit = Fit.NONE;
        applyScale(z);
    }

    /** Sizes the picture to the window, and keeps doing so as the window changes. */
    public void setFit(Fit mode) {
        fit = mode;
        if (mode == Fit.NONE) {
            applyScale(1);
        } else {
            applyFit();
        }
    }

    /** Recomputes the scale if a fit mode is active; call when the view is resized. */
    public void refit() {
        if (fit != Fit.NONE) applyFit();
    }

    private void applyFit() {
        if (fitting) return;
        fitting = true;
        try {
            Dimension available = availableViewSize();
            if (available == null) return;
            double sx = (double) available.width / image.getWidth();
            double sy = (double) available.height / image.getHeight();
            double wanted = switch (fit) {
                case WIDTH -> sx;
                case HEIGHT -> sy;
                case PAGE -> Math.min(sx, sy);
                case NONE -> scale;
            };
            applyScale(wanted);
        } finally {
            fitting = false;
        }
    }

    /** The viewport area left for the picture once padding and handles are taken off. */
    private Dimension availableViewSize() {
        JScrollPane scroller = (JScrollPane) SwingUtilities.getAncestorOfClass(JScrollPane.class, this);
        if (scroller == null) return null;
        Dimension extent = scroller.getViewport().getExtentSize();
        int padding = VIEW_PADDING * 2 + HANDLE + 1;
        return new Dimension(Math.max(1, extent.width - padding),
                Math.max(1, extent.height - padding));
    }

    private void applyScale(double wanted) {
        double clamped = Math.max(MIN_SCALE, Math.min(MAX_SCALE, wanted));
        if (Math.abs(clamped - scale) < 0.0005) return;     // stops fit/scrollbar feedback
        commitText();
        scale = clamped;
        updatePreferredSize();
        revalidate();
        repaint();
        fireChanged();
    }

    public void zoomIn(Point imagePoint) {
        for (int level : ZOOM_LEVELS) {
            if (level > scale + 0.0005) {
                setZoom(level);
                scrollTo(imagePoint);
                return;
            }
        }
    }

    public void zoomOut() {
        for (int i = ZOOM_LEVELS.length - 1; i >= 0; i--) {
            if (ZOOM_LEVELS[i] < scale - 0.0005) {
                setZoom(ZOOM_LEVELS[i]);
                return;
            }
        }
    }

    private void scrollTo(Point imagePoint) {
        if (imagePoint == null) return;
        Rectangle view = new Rectangle(toScreen(imagePoint.x) - 150, toScreen(imagePoint.y) - 150, 300, 300);
        scrollRectToVisible(view);
    }

    private int toScreen(double imageValue) { return (int) Math.round(imageValue * scale); }

    public boolean isGrid() { return grid; }

    public void setGrid(boolean b) { grid = b; repaint(); }

    // -------------------------------------------------------------- selection

    public void setSelection(Selection s) {
        selection = s;
        repaint();
        fireChanged();
    }

    public void commitSelection() {
        if (selection != null && selection.isFloating()) {
            selection.stamp(image, settings);
            dirty = true;
        }
        selection = null;
        repaint();
        fireChanged();
    }

    public void selectAll() {
        commitSelection();
        setSelection(new Selection(new Rectangle(0, 0, image.getWidth(), image.getHeight()), null));
    }

    public void deleteSelection() {
        if (selection == null) return;
        snapshot();
        if (!selection.isFloating()) {
            Graphics2D g = image.createGraphics();
            g.setColor(settings.getSecondary());
            Rectangle b = selection.getBounds();
            g.fillRect(b.x, b.y, b.width, b.height);
            g.dispose();
        }
        selection = null;
        dirty = true;
        repaint();
        fireChanged();
    }

    public void copySelection() {
        BufferedImage data = selectionImage();
        if (data == null) return;
        Clipboard cb = java.awt.Toolkit.getDefaultToolkit().getSystemClipboard();
        cb.setContents(new ImageTransferable(data), null);
    }

    public void cutSelection() {
        copySelection();
        deleteSelection();
    }

    /** @return a copy of the selected pixels, or null when nothing is selected. */
    public BufferedImage selectionImage() {
        if (selection == null) return null;
        Rectangle b = selection.getBounds();
        if (selection.isFloating()) return ImageOps.copy(selection.getPixels());
        Rectangle r = b.intersection(new Rectangle(0, 0, image.getWidth(), image.getHeight()));
        if (r.isEmpty()) return null;
        return ImageOps.copy(image.getSubimage(r.x, r.y, r.width, r.height));
    }

    public boolean canPaste() {
        Clipboard cb = java.awt.Toolkit.getDefaultToolkit().getSystemClipboard();
        try {
            return cb.isDataFlavorAvailable(DataFlavor.imageFlavor);
        } catch (IllegalStateException e) {
            return false;
        }
    }

    public void paste() {
        Clipboard cb = java.awt.Toolkit.getDefaultToolkit().getSystemClipboard();
        try {
            Object data = cb.getData(DataFlavor.imageFlavor);
            if (!(data instanceof java.awt.Image img)) return;
            BufferedImage pasted = ImageOps.copy(toBuffered(img));
            commitSelection();
            snapshot();
            Selection s = new Selection(new Rectangle(0, 0, pasted.getWidth(), pasted.getHeight()), null);
            s.setPixels(pasted);
            setSelection(s);
            setTool(Tools.select());
            dirty = true;
        } catch (UnsupportedFlavorException | java.io.IOException | IllegalStateException e) {
            java.awt.Toolkit.getDefaultToolkit().beep();
        }
    }

    private static BufferedImage toBuffered(java.awt.Image img) {
        if (img instanceof BufferedImage bi) return bi;
        BufferedImage out = new BufferedImage(img.getWidth(null), img.getHeight(null), ImageOps.TYPE);
        Graphics2D g = out.createGraphics();
        g.drawImage(img, 0, 0, null);
        g.dispose();
        return out;
    }

    // ------------------------------------------------------------------ text

    public void startTextEditing(Rectangle box) {
        commitText();
        textBox = box;
        textEditor = new JTextArea();
        textEditor.setLineWrap(false);
        textEditor.setBorder(javax.swing.BorderFactory.createDashedBorder(Color.GRAY));
        textEditor.setCaretColor(settings.getPrimary());
        textEditor.getInputMap(JComponent.WHEN_FOCUSED)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "cancelText");
        textEditor.getActionMap().put("cancelText", new AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) { cancelText(); }
        });
        add(textEditor);
        syncTextEditor();
        textEditor.requestFocusInWindow();
        repaint();
        fireChanged();
    }

    public boolean isEditingText() { return textEditor != null; }

    private void syncTextEditor() {
        if (textEditor == null) return;
        Font f = settings.getTextFont();
        textEditor.setFont(f.deriveFont((float) (f.getSize2D() * scale)));
        textEditor.setForeground(settings.getPrimary());
        textEditor.setCaretColor(settings.getPrimary());
        if (settings.isOpaqueSelection()) {
            textEditor.setOpaque(true);
            textEditor.setBackground(settings.getSecondary());
        } else {
            textEditor.setOpaque(false);
            textEditor.setBackground(new Color(0, 0, 0, 0));
        }
        textEditor.setBounds(toScreen(textBox.x), toScreen(textBox.y),
                Math.max(40, toScreen(textBox.width)), Math.max(24, toScreen(textBox.height)));
        repaint();
    }

    /** Rasterises the in-progress text box, if any. */
    public void commitText() {
        if (textEditor == null) return;
        String text = textEditor.getText();
        Rectangle box = textBox;
        removeEditor();
        if (text.isBlank()) return;
        snapshot();
        Graphics2D g = image.createGraphics();
        ToolContext.applyHints(g, settings);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, settings.isAntiAlias()
                ? RenderingHints.VALUE_TEXT_ANTIALIAS_ON : RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        if (settings.isOpaqueSelection()) {
            g.setColor(settings.getSecondary());
            g.fillRect(box.x, box.y, box.width, box.height);
        }
        g.setFont(settings.getTextFont());
        g.setColor(settings.getPrimary());
        FontMetrics fm = g.getFontMetrics();
        int y = box.y + fm.getAscent();
        for (String line : text.split("\n", -1)) {
            g.drawString(line, box.x, y);
            y += fm.getHeight();
        }
        g.dispose();
        dirty = true;
        repaint();
        fireChanged();
    }

    public void cancelText() {
        removeEditor();
        repaint();
    }

    private void removeEditor() {
        if (textEditor != null) {
            remove(textEditor);
            textEditor = null;
            textBox = null;
            requestFocusInWindow();
            fireChanged();
        }
    }

    // ---------------------------------------------------------------- canvas

    public void resizeCanvas(int w, int h) {
        applyEdit(img -> ImageOps.resizeCanvas(img, w, h, settings.getSecondary()));
    }

    private void updatePreferredSize() {
        setPreferredSize(new Dimension(toScreen(image.getWidth()) + HANDLE + 1,
                toScreen(image.getHeight()) + HANDLE + 1));
    }

    // ----------------------------------------------------------------- input

    private void installMouseHandlers() {
        MouseAdapter adapter = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                requestFocusInWindow();
                if (textEditor != null && !textEditor.getBounds().contains(e.getPoint())) {
                    commitText();
                }
                int handle = canvasHandleAt(e.getPoint());
                if (handle >= 0) {
                    resizeHandle = handle;
                    resizePreview = new Rectangle(0, 0, image.getWidth(), image.getHeight());
                    return;
                }
                updateModifiers(e);
                if (e.getClickCount() == 2 && tool.handlesDoubleClick()) {
                    tool.doubleClick(context, toImage(e.getPoint()));
                    return;
                }
                tool.press(context, toImage(e.getPoint()), e.getButton());
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                cursorPos = toImage(e.getPoint());
                fireChanged();
                if (resizeHandle >= 0) {
                    Point p = toImage(e.getPoint());
                    int w = resizeHandle == 1 ? image.getWidth() : Math.max(1, p.x);
                    int h = resizeHandle == 0 ? image.getHeight() : Math.max(1, p.y);
                    resizePreview = new Rectangle(0, 0, w, h);
                    repaint();
                    return;
                }
                updateModifiers(e);
                tool.drag(context, toImage(e.getPoint()));
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (resizeHandle >= 0) {
                    Rectangle r = resizePreview;
                    resizeHandle = -1;
                    resizePreview = null;
                    if (r != null && (r.width != image.getWidth() || r.height != image.getHeight())) {
                        resizeCanvas(r.width, r.height);
                    }
                    return;
                }
                updateModifiers(e);
                tool.release(context, toImage(e.getPoint()));
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                cursorPos = toImage(e.getPoint());
                int handle = canvasHandleAt(e.getPoint());
                if (handle == 0) {
                    setCursor(Cursor.getPredefinedCursor(Cursor.E_RESIZE_CURSOR));
                } else if (handle == 1) {
                    setCursor(Cursor.getPredefinedCursor(Cursor.S_RESIZE_CURSOR));
                } else if (handle == 2) {
                    setCursor(Cursor.getPredefinedCursor(Cursor.SE_RESIZE_CURSOR));
                } else {
                    setCursor(tool.cursor());
                }
                fireChanged();
            }

            @Override
            public void mouseExited(MouseEvent e) {
                cursorPos = null;
                fireChanged();
            }

            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                if (!e.isControlDown() && !e.isMetaDown()) {
                    // Let the surrounding scroll pane do its usual thing.
                    Component sp = SwingUtilities.getAncestorOfClass(javax.swing.JScrollPane.class,
                            CanvasPanel.this);
                    if (sp != null) sp.dispatchEvent(SwingUtilities.convertMouseEvent(CanvasPanel.this, e, sp));
                    return;
                }
                if (e.getWheelRotation() < 0) {
                    zoomIn(toImage(e.getPoint()));
                } else {
                    zoomOut();
                }
            }
        };
        addMouseListener(adapter);
        addMouseMotionListener(adapter);
        addMouseWheelListener(adapter);
    }

    private void updateModifiers(MouseEvent e) {
        context.setShift(e.isShiftDown());
        context.setCtrl(e.isControlDown() || e.isMetaDown());
    }

    private void installKeyBindings() {
        getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "escape");
        getActionMap().put("escape", new AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                tool.cancel(context);
                cancelText();
                setSelection(null);
            }
        });
        int[][] nudges = {{KeyEvent.VK_LEFT, -1, 0}, {KeyEvent.VK_RIGHT, 1, 0},
                {KeyEvent.VK_UP, 0, -1}, {KeyEvent.VK_DOWN, 0, 1}};
        for (int[] nudge : nudges) {
            String name = "nudge" + nudge[0];
            getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(nudge[0], 0), name);
            getActionMap().put(name, new AbstractAction() {
                @Override
                public void actionPerformed(java.awt.event.ActionEvent e) {
                    if (selection == null) return;
                    selection.lift(image, settings.getSecondary(), false);
                    Rectangle b = selection.getBounds();
                    b.translate(nudge[1], nudge[2]);
                    selection.setBounds(b);
                    dirty = true;
                    repaint();
                }
            });
        }
    }

    /** Converts a component point to image coordinates. */
    public Point toImage(Point p) {
        return new Point((int) Math.floor(p.x / scale), (int) Math.floor(p.y / scale));
    }

    /** @return 0 = right edge, 1 = bottom edge, 2 = corner, -1 = not on a handle. */
    private int canvasHandleAt(Point p) {
        int w = toScreen(image.getWidth());
        int h = toScreen(image.getHeight());
        boolean nearRight = Math.abs(p.x - w) <= HANDLE;
        boolean nearBottom = Math.abs(p.y - h) <= HANDLE;
        if (nearRight && nearBottom) return 2;
        if (nearRight && p.y > h / 2 - HANDLE * 2 && p.y < h / 2 + HANDLE * 2) return 0;
        if (nearBottom && p.x > w / 2 - HANDLE * 2 && p.x < w / 2 + HANDLE * 2) return 1;
        return -1;
    }

    // --------------------------------------------------------------- drawing

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics.create();
        int w = toScreen(image.getWidth());
        int h = toScreen(image.getHeight());

        g.setColor(Color.WHITE);
        g.fillRect(0, 0, w, h);
        // Crisp pixels when zoomed in, smooth ones when the picture is shrunk to fit.
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, scale < 1
                ? RenderingHints.VALUE_INTERPOLATION_BILINEAR
                : RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(image, 0, 0, w, h, null);

        if (grid && scale >= 4) {
            g.setColor(new Color(0, 0, 0, 40));
            for (int x = 0; x <= image.getWidth(); x++) g.drawLine(toScreen(x), 0, toScreen(x), h);
            for (int y = 0; y <= image.getHeight(); y++) g.drawLine(0, toScreen(y), w, toScreen(y));
        }

        Graphics2D og = (Graphics2D) g.create();
        og.clipRect(0, 0, w, h);
        og.scale(scale, scale);
        ToolContext.applyHints(og, settings);
        if (selection != null) selection.paint(og, settings);
        tool.paintPreview(context, og);
        og.dispose();

        if (selection != null) {
            Graphics2D sg = (Graphics2D) g.create();
            sg.scale(scale, scale);
            CanvasPainter.drawMarchingAnts(sg, selection.getBounds(), scale);
            CanvasPainter.drawHandles(sg, selection.getBounds(), scale);
            sg.dispose();
        }

        if (textBox != null) {
            Graphics2D tg = (Graphics2D) g.create();
            tg.scale(scale, scale);
            CanvasPainter.drawMarchingAnts(tg, textBox, scale);
            tg.dispose();
        }

        g.setColor(Color.BLACK);
        g.drawRect(0, 0, w, h);
        drawCanvasHandles(g, w, h);

        if (resizePreview != null) {
            g.setColor(Color.BLACK);
            g.setStroke(new BasicStroke(1, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1,
                    new float[]{4, 4}, 0));
            g.drawRect(0, 0, toScreen(resizePreview.width), toScreen(resizePreview.height));
        }
        g.dispose();
    }

    private void drawCanvasHandles(Graphics2D g, int w, int h) {
        g.setComposite(AlphaComposite.SrcOver);
        int[][] spots = {{w, h / 2}, {w / 2, h}, {w, h}};
        for (int[] spot : spots) {
            g.setColor(Color.WHITE);
            g.fillRect(spot[0] - 2, spot[1] - 2, HANDLE - 1, HANDLE - 1);
            g.setColor(Color.BLACK);
            g.drawRect(spot[0] - 2, spot[1] - 2, HANDLE - 1, HANDLE - 1);
        }
    }

    /** Wraps a BufferedImage for the system clipboard. */
    private record ImageTransferable(BufferedImage image) implements Transferable {
        @Override
        public DataFlavor[] getTransferDataFlavors() {
            return new DataFlavor[]{DataFlavor.imageFlavor};
        }

        @Override
        public boolean isDataFlavorSupported(DataFlavor flavor) {
            return DataFlavor.imageFlavor.equals(flavor);
        }

        @Override
        public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
            if (!isDataFlavorSupported(flavor)) throw new UnsupportedFlavorException(flavor);
            return image;
        }
    }
}
