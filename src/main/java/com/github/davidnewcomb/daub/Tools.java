package com.github.davidnewcomb.daub;

import java.util.List;

/** The tool box roster: one shared instance of each tool, in palette order. */
public final class Tools {

    /** A tool plus the metadata the tool box needs to show it. */
    public record Entry(String id, String name, String tip, Tool tool) { }

    private static final Tool SELECT = new SelectionTools.RectSelect();

    public static final List<Entry> ALL = List.of(
            new Entry("free-select", "Free-form select", "Select an irregular region", new SelectionTools.FreeSelect()),
            new Entry("select", "Select", "Select a rectangular region", SELECT),
            new Entry("eraser", "Eraser", "Erase to the background colour (right-drag swaps colours)", new FreehandTools.Eraser()),
            new Entry("fill", "Fill with colour", "Flood fill an area", new FreehandTools.Fill()),
            new Entry("picker", "Pick colour", "Take a colour from the picture", new FreehandTools.ColorPicker()),
            new Entry("magnifier", "Magnifier", "Zoom in (right-click zooms out)", new FreehandTools.Magnifier()),
            new Entry("pencil", "Pencil", "Draw a one pixel line", new FreehandTools.Pencil()),
            new Entry("brush", "Brush", "Paint with the selected nib", new FreehandTools.Brush()),
            new Entry("airbrush", "Airbrush", "Spray colour", new FreehandTools.Airbrush()),
            new Entry("text", "Text", "Place text in the picture", new TextTool()),
            new Entry("line", "Line", "Draw a straight line (Shift constrains)", new ShapeTools.LineTool()),
            new Entry("curve", "Curve", "Draw a line, then bend it twice", new ShapeTools.CurveTool()),
            new Entry("rectangle", "Rectangle", "Draw a rectangle (Shift for a square)", new ShapeTools.RectangleTool()),
            new Entry("polygon", "Polygon", "Click corners, double-click to close", new ShapeTools.PolygonTool()),
            new Entry("ellipse", "Ellipse", "Draw an ellipse (Shift for a circle)", new ShapeTools.EllipseTool()),
            new Entry("rounded", "Rounded rectangle", "Draw a rounded rectangle", new ShapeTools.RoundRectangleTool())
    );

    private Tools() { }

    public static Tool select() { return SELECT; }

    /** @return the roster entry owning {@code tool}, or null if it is not in the palette. */
    public static Entry of(Tool tool) {
        return ALL.stream().filter(e -> e.tool() == tool).findFirst().orElse(null);
    }

    public static Entry byId(String id) {
        return ALL.stream().filter(e -> e.id().equals(id)).findFirst().orElse(ALL.get(6));
    }

    /** Tools whose options strip should be shown. */
    public static boolean usesLineWidth(String id) {
        return List.of("line", "curve", "rectangle", "polygon", "ellipse", "rounded").contains(id);
    }
}
