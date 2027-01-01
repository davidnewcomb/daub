package com.github.davidnewcomb.daub;

import java.awt.Cursor;
import java.awt.Graphics2D;
import java.awt.Point;

/**
 * A drawing tool. Coordinates handed to a tool are always in image space;
 * {@link #paintPreview} receives a graphics context already scaled to the
 * current zoom, so previews can also be drawn in image space.
 */
public interface Tool {

    /** Mouse button that started the gesture, as {@link java.awt.event.MouseEvent} constants. */
    void press(ToolContext c, Point p, int button);

    void drag(ToolContext c, Point p);

    void release(ToolContext c, Point p);

    default void paintPreview(ToolContext c, Graphics2D g) { }

    /** Called when the tool changes or Escape is pressed: drop any in-progress gesture. */
    default void cancel(ToolContext c) { }

    /** Called when the current work must be written into the image (e.g. before saving). */
    default void commit(ToolContext c) { }

    default Cursor cursor() { return Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR); }

    /** Multi-click tools such as Curve and Polygon keep working after the first release. */
    default boolean handlesDoubleClick() { return false; }

    default void doubleClick(ToolContext c, Point p) { }
}
