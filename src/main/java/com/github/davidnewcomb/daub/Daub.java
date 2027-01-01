package com.github.davidnewcomb.daub;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.net.PasswordAuthentication;
import java.net.URI;
import java.util.List;
import java.util.concurrent.ExecutionException;

import javax.imageio.ImageIO;
import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.TransferHandler;
import javax.swing.UIManager;
import javax.swing.filechooser.FileNameExtensionFilter;

/** A bitmap painting program. Entry point and main window. */
public final class Daub extends JFrame {

    private static final String APP = "Daub";
    private static final int SHORTCUT = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();

    private final Settings settings = new Settings();
    private final CanvasPanel canvas;
    private final ToolPalette palette;
    private final ColorPalette colors;
    private final StatusBar status;
    private final JScrollPane scroller;

    private File file;
    private String documentName;    // the File's name, or the last part of a URL

    private Action undoAction;
    private Action redoAction;
    private Action cutAction;
    private Action copyAction;
    private Action clearSelectionAction;
    private Action cropAction;

    public Daub() {
        super(APP);
        canvas = new CanvasPanel(settings, 640, 480);
        palette = new ToolPalette(canvas, settings);
        colors = new ColorPalette(settings);
        status = new StatusBar(canvas);

        JPanel canvasHolder = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT,
                CanvasPanel.VIEW_PADDING, CanvasPanel.VIEW_PADDING));
        canvasHolder.setBackground(new Color(0x9B, 0x9B, 0xA5));
        canvasHolder.add(canvas);
        scroller = new JScrollPane(canvasHolder);
        scroller.setBorder(BorderFactory.createEmptyBorder());
        scroller.getVerticalScrollBar().setUnitIncrement(16);
        scroller.getViewport().addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override
            public void componentResized(java.awt.event.ComponentEvent e) { canvas.refit(); }
        });

        setLayout(new BorderLayout());
        add(palette, BorderLayout.WEST);
        add(scroller, BorderLayout.CENTER);

        JPanel south = new JPanel(new BorderLayout());
        south.add(colors, BorderLayout.CENTER);
        south.add(status, BorderLayout.SOUTH);
        add(south, BorderLayout.SOUTH);

        setJMenuBar(buildMenuBar());
        canvas.addChangeListener(this::refreshState);
        canvas.addChangeListener(palette::syncWithCanvas);
        settings.addListener(this::refreshState);
        installDropTarget();

        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) { exit(); }
        });
        setMinimumSize(new Dimension(780, 560));
        pack();
        setLocationByPlatform(true);
        refreshState();
    }

    // ------------------------------------------------------------------ menus

    private JMenuBar buildMenuBar() {
        JMenuBar bar = new JMenuBar();

        JMenu fileMenu = new JMenu("File");
        fileMenu.add(item("New", KeyEvent.VK_N, SHORTCUT, e -> newImage()));
        fileMenu.add(item("Open…", KeyEvent.VK_O, SHORTCUT, e -> open()));
        fileMenu.add(item("Open URL…", KeyEvent.VK_O, SHORTCUT | KeyEvent.SHIFT_DOWN_MASK, e -> openUrl()));
        fileMenu.add(item("Save", KeyEvent.VK_S, SHORTCUT, e -> save()));
        fileMenu.add(item("Save As…", KeyEvent.VK_S, SHORTCUT | KeyEvent.SHIFT_DOWN_MASK, e -> saveAs()));
        fileMenu.addSeparator();
        fileMenu.add(item("Quit", KeyEvent.VK_Q, SHORTCUT, e -> exit()));
        bar.add(fileMenu);

        JMenu editMenu = new JMenu("Edit");
        undoAction = action("Undo", e -> canvas.undo());
        redoAction = action("Redo", e -> canvas.redo());
        cutAction = action("Cut", e -> canvas.cutSelection());
        copyAction = action("Copy", e -> canvas.copySelection());
        clearSelectionAction = action("Delete selection", e -> canvas.deleteSelection());
        cropAction = action("Crop to selection", e -> cropToSelection());
        editMenu.add(bind(undoAction, KeyEvent.VK_Z, SHORTCUT));
        editMenu.add(bind(redoAction, KeyEvent.VK_Z, SHORTCUT | KeyEvent.SHIFT_DOWN_MASK));
        editMenu.addSeparator();
        editMenu.add(bind(cutAction, KeyEvent.VK_X, SHORTCUT));
        editMenu.add(bind(copyAction, KeyEvent.VK_C, SHORTCUT));
        editMenu.add(item("Paste", KeyEvent.VK_V, SHORTCUT, e -> canvas.paste()));
        editMenu.add(bind(clearSelectionAction, KeyEvent.VK_BACK_SPACE, 0));
        editMenu.addSeparator();
        editMenu.add(item("Select All", KeyEvent.VK_A, SHORTCUT, e -> canvas.selectAll()));
        editMenu.add(bind(cropAction, KeyEvent.VK_K, SHORTCUT));
        editMenu.addSeparator();
        editMenu.add(item("Copy To…", 0, 0, e -> copyTo()));
        editMenu.add(item("Paste From…", 0, 0, e -> pasteFrom()));
        bar.add(editMenu);

        JMenu viewMenu = new JMenu("View");
        ButtonGroup zoomGroup = new ButtonGroup();
        viewMenu.add(fitItem(zoomGroup, "Actual Size", KeyEvent.VK_1, SHORTCUT, CanvasPanel.Fit.NONE));
        viewMenu.add(fitItem(zoomGroup, "Full Page", KeyEvent.VK_0, SHORTCUT, CanvasPanel.Fit.PAGE));
        viewMenu.add(fitItem(zoomGroup, "Full Height", 0, 0, CanvasPanel.Fit.HEIGHT));
        viewMenu.add(fitItem(zoomGroup, "Full Width", 0, 0, CanvasPanel.Fit.WIDTH));
        viewMenu.addSeparator();
        for (int level : CanvasPanel.ZOOM_LEVELS) {
            if (level != 1) viewMenu.add(zoomItem(zoomGroup, level));
        }
        viewMenu.addSeparator();
        JCheckBoxMenuItem gridItem = new JCheckBoxMenuItem("Show pixel grid (4× and above)");
        gridItem.addActionListener(e -> canvas.setGrid(gridItem.isSelected()));
        viewMenu.add(gridItem);
        JCheckBoxMenuItem toolBoxItem = new JCheckBoxMenuItem("Tool box", true);
        toolBoxItem.addActionListener(e -> {
            palette.setVisible(toolBoxItem.isSelected());
            revalidate();
        });
        viewMenu.add(toolBoxItem);
        JCheckBoxMenuItem colorBoxItem = new JCheckBoxMenuItem("Colour box", true);
        colorBoxItem.addActionListener(e -> {
            colors.setVisible(colorBoxItem.isSelected());
            revalidate();
        });
        viewMenu.add(colorBoxItem);
        JCheckBoxMenuItem statusItem = new JCheckBoxMenuItem("Status bar", true);
        statusItem.addActionListener(e -> status.setVisible(statusItem.isSelected()));
        viewMenu.add(statusItem);
        bar.add(viewMenu);

        JMenu imageMenu = new JMenu("Image");
        imageMenu.add(item("Flip / Rotate…", KeyEvent.VK_R, SHORTCUT, e -> Dialogs.flipRotate(this, canvas)));
        imageMenu.add(item("Stretch / Skew…", KeyEvent.VK_W, SHORTCUT, e -> Dialogs.stretchSkew(this, canvas)));
        imageMenu.add(item("Resample…", 0, 0, e -> Dialogs.resample(this, canvas)));
        imageMenu.add(item("Attributes…", KeyEvent.VK_E, SHORTCUT, e -> Dialogs.attributes(this, canvas)));
        imageMenu.addSeparator();
        imageMenu.add(item("Invert Colours", KeyEvent.VK_I, SHORTCUT, e -> canvas.applyEdit(ImageOps::invert)));
        imageMenu.add(item("Greyscale", 0, 0, e -> canvas.applyEdit(ImageOps::grayscale)));
        imageMenu.addSeparator();
        imageMenu.add(item("Clear Image", KeyEvent.VK_N, SHORTCUT | KeyEvent.SHIFT_DOWN_MASK,
                e -> canvas.applyEdit(img -> ImageOps.blank(img.getWidth(), img.getHeight(),
                        settings.getSecondary()))));
        JCheckBoxMenuItem opaqueItem = new JCheckBoxMenuItem("Draw Opaque", true);
        opaqueItem.addActionListener(e -> settings.setOpaqueSelection(opaqueItem.isSelected()));
        settings.addListener(() -> opaqueItem.setSelected(settings.isOpaqueSelection()));
        imageMenu.add(opaqueItem);
        JCheckBoxMenuItem smoothItem = new JCheckBoxMenuItem("Smooth edges (anti-alias)", false);
        smoothItem.addActionListener(e -> settings.setAntiAlias(smoothItem.isSelected()));
        imageMenu.add(smoothItem);
        bar.add(imageMenu);

        JMenu colourMenu = new JMenu("Colours");
        colourMenu.add(item("Edit Colour…", 0, 0, e -> colors.editPrimary()));
        colourMenu.add(item("Swap Primary / Background", 0, 0, e -> settings.swapColors()));
        bar.add(colourMenu);

        JMenu helpMenu = new JMenu("Help");
        helpMenu.add(item("About " + APP, 0, 0, e -> Dialogs.about(this)));
        bar.add(helpMenu);
        return bar;
    }

    private JMenuItem item(String text, int key, int modifiers, java.awt.event.ActionListener listener) {
        JMenuItem menuItem = new JMenuItem(text);
        menuItem.addActionListener(listener);
        if (key != 0) menuItem.setAccelerator(KeyStroke.getKeyStroke(key, modifiers));
        return menuItem;
    }

    private Action action(String name, java.awt.event.ActionListener listener) {
        return new AbstractAction(name) {
            @Override
            public void actionPerformed(ActionEvent e) { listener.actionPerformed(e); }
        };
    }

    /** A radio item in the zoom group that sizes the picture to the window. */
    private JRadioButtonMenuItem fitItem(ButtonGroup group, String text, int key, int modifiers,
                                         CanvasPanel.Fit mode) {
        JRadioButtonMenuItem menuItem = new JRadioButtonMenuItem(text);
        group.add(menuItem);
        if (key != 0) menuItem.setAccelerator(KeyStroke.getKeyStroke(key, modifiers));
        menuItem.addActionListener(e -> canvas.setFit(mode));
        // Actual Size is the fixed 100% member of the same group.
        Runnable sync = () -> menuItem.setSelected(canvas.getFit() == mode
                && (mode != CanvasPanel.Fit.NONE || isScale(1)));
        canvas.addChangeListener(sync);
        sync.run();
        return menuItem;
    }

    /** A radio item for one of the fixed magnifications. */
    private JRadioButtonMenuItem zoomItem(ButtonGroup group, int level) {
        JRadioButtonMenuItem menuItem = new JRadioButtonMenuItem(level + "×");
        group.add(menuItem);
        menuItem.addActionListener(e -> canvas.setZoom(level));
        Runnable sync = () -> menuItem.setSelected(
                canvas.getFit() == CanvasPanel.Fit.NONE && isScale(level));
        canvas.addChangeListener(sync);
        sync.run();
        return menuItem;
    }

    private boolean isScale(double level) {
        return Math.abs(canvas.getScale() - level) < 0.0005;
    }

    private JMenuItem bind(Action action, int key, int modifiers) {
        JMenuItem menuItem = new JMenuItem(action);
        if (key != 0) menuItem.setAccelerator(KeyStroke.getKeyStroke(key, modifiers));
        return menuItem;
    }

    private void refreshState() {
        undoAction.setEnabled(canvas.getHistory().canUndo());
        redoAction.setEnabled(canvas.getHistory().canRedo());
        boolean hasSelection = canvas.getSelection() != null;
        cutAction.setEnabled(hasSelection);
        copyAction.setEnabled(hasSelection);
        clearSelectionAction.setEnabled(hasSelection);
        cropAction.setEnabled(hasSelection);
        setTitle((documentName == null ? "Untitled" : documentName)
                + (canvas.isDirty() ? " •" : "") + " — " + APP);
    }

    // ------------------------------------------------------------------- file

    private void newImage() {
        if (!confirmDiscard()) return;
        canvas.setImage(ImageOps.blank(640, 480, Color.WHITE), true);
        file = null;
        documentName = null;
        refreshState();
    }

    private void open() {
        if (!confirmDiscard()) return;
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("Images (png, jpg, gif, bmp)",
                "png", "jpg", "jpeg", "gif", "bmp"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        openFile(chooser.getSelectedFile());
    }

    private void openFile(File chosen) {
        try {
            BufferedImage loaded = ImageIO.read(chosen);
            if (loaded == null) {
                warn("That file is not an image Daub can read.");
                return;
            }
            canvas.setImage(ImageOps.normalize(loaded, Color.WHITE), true);
            file = chosen;
            documentName = chosen.getName();
            refreshState();
        } catch (IOException e) {
            warn("Could not open the file:\n" + e.getMessage());
        }
    }

    /** Asks for a web address and loads the picture it points at. */
    private void openUrl() {
        if (!confirmDiscard()) return;
        Object entered = JOptionPane.showInputDialog(this,
                "Address of the picture (http or https):", "Open URL",
                JOptionPane.PLAIN_MESSAGE, null, null, clipboardUrl());
        if (entered == null) return;

        URI uri;
        try {
            uri = UrlImages.parse(entered.toString());
        } catch (IllegalArgumentException e) {
            warn(e.getMessage());
            return;
        }
        download(uri);
    }

    /** Fetches off the event thread so a slow server cannot freeze the window. */
    private void download(URI uri) {
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        new SwingWorker<BufferedImage, Void>() {
            @Override
            protected BufferedImage doInBackground() throws Exception {
                return UrlImages.fetch(uri, passwordPrompt());
            }

            @Override
            protected void done() {
                setCursor(Cursor.getDefaultCursor());
                try {
                    canvas.setImage(ImageOps.normalize(get(), Color.WHITE), true);
                    file = null;                    // Save must ask where to put it
                    documentName = UrlImages.nameFor(uri);
                    refreshState();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    if (cause instanceof UrlImages.Cancelled) return;   // the user said no
                    warn("Could not open that address:\n" + cause.getMessage());
                }
            }
        }.execute();
    }

    /**
     * Asks for a user name and password when a server challenges, at most twice so a
     * wrong password cannot loop forever. Runs on the download thread, so the dialog
     * itself is put back on the event thread.
     */
    private UrlImages.Credentials passwordPrompt() {
        int[] attempts = {0};
        return (host, realm) -> {
            if (attempts[0]++ >= 2) return null;
            PasswordAuthentication[] entered = new PasswordAuthentication[1];
            try {
                boolean retry = attempts[0] > 1;
                SwingUtilities.invokeAndWait(() -> entered[0] = askCredentials(host, realm, retry));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            } catch (InvocationTargetException e) {
                return null;
            }
            return entered[0];
        };
    }

    private PasswordAuthentication askCredentials(String host, String realm, boolean retry) {
        JTextField user = new JTextField(20);
        JPasswordField password = new JPasswordField(20);
        JPanel form = new JPanel(new GridLayout(0, 1, 0, 3));
        form.add(new JLabel(retry ? "That was not accepted. Try again:" : host
                + " needs a user name and password"
                + (realm == null || realm.isBlank() ? "." : " for “" + realm + "”.")));
        form.add(new JLabel("User name"));
        form.add(user);
        form.add(new JLabel("Password"));
        form.add(password);
        // The window is still showing the wait cursor from the download.
        setCursor(Cursor.getDefaultCursor());
        int choice = JOptionPane.showConfirmDialog(this, form, "Sign in",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        if (choice != JOptionPane.OK_OPTION) return null;
        return new PasswordAuthentication(user.getText(), password.getPassword());
    }

    /** Pre-fills the dialog when the clipboard already holds a web address. */
    private String clipboardUrl() {
        try {
            Object data = Toolkit.getDefaultToolkit().getSystemClipboard()
                    .getData(DataFlavor.stringFlavor);
            if (data instanceof String text) {
                String trimmed = text.trim();
                if (trimmed.regionMatches(true, 0, "http://", 0, 7)
                        || trimmed.regionMatches(true, 0, "https://", 0, 8)) {
                    return trimmed;
                }
            }
        } catch (Exception ignored) {
            // An empty or unreadable clipboard just means an empty field.
        }
        return "";
    }

    private boolean save() {
        if (file == null) return saveAs();
        return writeTo(file);
    }

    private boolean saveAs() {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File(documentName == null ? "untitled.png" : documentName));
        chooser.setFileFilter(new FileNameExtensionFilter("PNG image", "png"));
        chooser.addChoosableFileFilter(new FileNameExtensionFilter("JPEG image", "jpg", "jpeg"));
        chooser.addChoosableFileFilter(new FileNameExtensionFilter("BMP image", "bmp"));
        chooser.addChoosableFileFilter(new FileNameExtensionFilter("GIF image", "gif"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return false;
        File chosen = chooser.getSelectedFile();
        if (extension(chosen).isEmpty()) chosen = new File(chosen.getPath() + ".png");
        if (chosen.exists() && JOptionPane.showConfirmDialog(this,
                chosen.getName() + " already exists. Replace it?", "Replace file",
                JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return false;
        }
        if (!writeTo(chosen)) return false;
        file = chosen;
        documentName = chosen.getName();
        refreshState();
        return true;
    }

    private boolean writeTo(File target) {
        canvas.commitText();
        canvas.commitSelection();
        String format = extension(target).isEmpty() ? "png" : extension(target);
        if (format.equals("jpeg")) format = "jpg";
        BufferedImage out = List.of("jpg", "bmp").contains(format)
                ? ImageOps.flatten(canvas.getImage(), Color.WHITE)
                : canvas.getImage();
        try {
            if (!ImageIO.write(out, format, target)) {
                warn("No writer is available for ." + format + " files.");
                return false;
            }
            canvas.setDirty(false);
            refreshState();
            return true;
        } catch (IOException e) {
            warn("Could not save the file:\n" + e.getMessage());
            return false;
        }
    }

    private void copyTo() {
        BufferedImage data = canvas.selectionImage();
        if (data == null) {
            warn("Select part of the picture first.");
            return;
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("selection.png"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File target = chooser.getSelectedFile();
        if (extension(target).isEmpty()) target = new File(target.getPath() + ".png");
        try {
            ImageIO.write(data, extension(target), target);
        } catch (IOException e) {
            warn("Could not write the selection:\n" + e.getMessage());
        }
    }

    private void pasteFrom() {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("Images (png, jpg, gif, bmp)",
                "png", "jpg", "jpeg", "gif", "bmp"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        try {
            BufferedImage loaded = ImageIO.read(chooser.getSelectedFile());
            if (loaded == null) {
                warn("That file is not an image Daub can read.");
                return;
            }
            canvas.commitSelection();
            canvas.snapshot();
            Selection selection = new Selection(
                    new java.awt.Rectangle(0, 0, loaded.getWidth(), loaded.getHeight()), null);
            selection.setPixels(ImageOps.copy(loaded));
            canvas.setSelection(selection);
            canvas.setTool(Tools.select());
        } catch (IOException e) {
            warn("Could not open the file:\n" + e.getMessage());
        }
    }

    private void cropToSelection() {
        BufferedImage cropped = canvas.selectionImage();
        if (cropped == null) return;
        canvas.setSelection(null);
        canvas.applyEdit(img -> cropped);
    }

    private static String extension(File f) {
        String name = f.getName();
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase();
    }

    private boolean confirmDiscard() {
        if (!canvas.isDirty()) return true;
        int choice = JOptionPane.showConfirmDialog(this,
                "Save changes to " + (documentName == null ? "this picture" : documentName) + "?",
                APP, JOptionPane.YES_NO_CANCEL_OPTION);
        if (choice == JOptionPane.CANCEL_OPTION || choice == JOptionPane.CLOSED_OPTION) return false;
        if (choice == JOptionPane.YES_OPTION) return save();
        return true;
    }

    private void exit() {
        if (confirmDiscard()) {
            dispose();
            System.exit(0);
        }
    }

    private void warn(String message) {
        JOptionPane.showMessageDialog(this, message, APP, JOptionPane.WARNING_MESSAGE);
    }

    /** Dropping an image file onto the window opens it. */
    private void installDropTarget() {
        ((JComponent) getContentPane()).setTransferHandler(new TransferHandler() {
            @Override
            public boolean canImport(TransferSupport support) {
                return support.isDataFlavorSupported(DataFlavor.javaFileListFlavor);
            }

            @Override
            @SuppressWarnings("unchecked")
            public boolean importData(TransferSupport support) {
                if (!canImport(support)) return false;
                try {
                    List<File> files = (List<File>) support.getTransferable()
                            .getTransferData(DataFlavor.javaFileListFlavor);
                    if (files.isEmpty() || !confirmDiscard()) return false;
                    openFile(files.get(0));
                    return true;
                } catch (Exception e) {
                    return false;
                }
            }
        });
    }

    public static void main(String[] args) {
        System.setProperty("apple.laf.useScreenMenuBar", "true");
        System.setProperty("apple.awt.application.name", APP);
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // The cross-platform look and feel is a fine fallback.
            }
            Daub app = new Daub();
            app.setVisible(true);
            if (args.length > 0) app.openFile(new File(args[0]));
        });
    }
}
