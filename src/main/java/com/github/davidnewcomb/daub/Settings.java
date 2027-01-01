package com.github.davidnewcomb.daub;

import java.awt.Color;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;

/** Shared drawing state: colours, stroke sizes, shape fill mode, text font. */
public class Settings {

    public enum FillMode { OUTLINE, OUTLINE_FILLED, FILLED }

    public enum BrushShape { ROUND, SQUARE, SLASH_FORWARD, SLASH_BACK }

    private Color primary = Color.BLACK;
    private Color secondary = Color.WHITE;

    private int lineWidth = 1;          // line / curve / shape outline
    private int brushSize = 8;
    private BrushShape brushShape = BrushShape.ROUND;
    private int eraserSize = 12;
    private int airbrushSize = 18;
    private FillMode fillMode = FillMode.OUTLINE;
    private boolean antiAlias = false;
    private boolean opaqueSelection = true;
    private Font textFont = new Font(Font.SANS_SERIF, Font.PLAIN, 18);

    private final List<Runnable> listeners = new ArrayList<>();

    public void addListener(Runnable r) { listeners.add(r); }

    private void fire() { for (Runnable r : listeners) r.run(); }

    public Color getPrimary() { return primary; }

    public void setPrimary(Color c) { primary = c; fire(); }

    public Color getSecondary() { return secondary; }

    public void setSecondary(Color c) { secondary = c; fire(); }

    public void swapColors() { Color t = primary; primary = secondary; secondary = t; fire(); }

    public int getLineWidth() { return lineWidth; }

    public void setLineWidth(int w) { lineWidth = Math.max(1, w); fire(); }

    public int getBrushSize() { return brushSize; }

    public void setBrushSize(int s) { brushSize = Math.max(1, s); fire(); }

    public BrushShape getBrushShape() { return brushShape; }

    public void setBrushShape(BrushShape s) { brushShape = s; fire(); }

    public int getEraserSize() { return eraserSize; }

    public void setEraserSize(int s) { eraserSize = Math.max(1, s); fire(); }

    public int getAirbrushSize() { return airbrushSize; }

    public void setAirbrushSize(int s) { airbrushSize = Math.max(2, s); fire(); }

    public FillMode getFillMode() { return fillMode; }

    public void setFillMode(FillMode m) { fillMode = m; fire(); }

    public boolean isAntiAlias() { return antiAlias; }

    public void setAntiAlias(boolean b) { antiAlias = b; fire(); }

    /** When false, the secondary colour is treated as transparent in selections. */
    public boolean isOpaqueSelection() { return opaqueSelection; }

    public void setOpaqueSelection(boolean b) { opaqueSelection = b; fire(); }

    public Font getTextFont() { return textFont; }

    public void setTextFont(Font f) { textFont = f; fire(); }
}
