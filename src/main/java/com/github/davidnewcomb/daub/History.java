package com.github.davidnewcomb.daub;

import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.Deque;

/** Snapshot based undo / redo stack. */
public class History {

    private static final int LIMIT = 30;

    private final Deque<BufferedImage> undo = new ArrayDeque<>();
    private final Deque<BufferedImage> redo = new ArrayDeque<>();
    private Runnable onChange = () -> { };

    public void setOnChange(Runnable r) { onChange = r; }

    /** Records the state of {@code image} before it is modified. */
    public void push(BufferedImage image) {
        undo.addLast(ImageOps.copy(image));
        while (undo.size() > LIMIT) undo.removeFirst();
        redo.clear();
        onChange.run();
    }

    public boolean canUndo() { return !undo.isEmpty(); }

    public boolean canRedo() { return !redo.isEmpty(); }

    /** @return the image to show, or null when there is nothing to undo. */
    public BufferedImage undo(BufferedImage current) {
        if (undo.isEmpty()) return null;
        redo.addLast(ImageOps.copy(current));
        BufferedImage previous = undo.removeLast();
        onChange.run();
        return previous;
    }

    public BufferedImage redo(BufferedImage current) {
        if (redo.isEmpty()) return null;
        undo.addLast(ImageOps.copy(current));
        BufferedImage next = redo.removeLast();
        onChange.run();
        return next;
    }

    public void clear() {
        undo.clear();
        redo.clear();
        onChange.run();
    }
}
