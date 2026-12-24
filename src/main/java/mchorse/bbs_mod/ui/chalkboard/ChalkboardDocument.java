package mchorse.bbs_mod.ui.chalkboard;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure domain chalkboard document: stroke history, undo/redo stacks, and
 * engine-agnostic rasterization of freehand, eraser, line, arrow, rectangle, and ellipse strokes.
 */
public final class ChalkboardDocument
{
    @FunctionalInterface
    public interface PixelSink
    {
        public void plot(int x, int y, int argb, boolean erase);
    }

    private static final int MAX_HISTORY = 128;

    private final List<ChalkboardStroke> strokes = new ArrayList<>();
    private final List<ChalkboardStroke> redoStack = new ArrayList<>();
    private ChalkboardStroke active;

    public ChalkboardStroke begin(ChalkboardTool tool, int color, int radius, float x, float y)
    {
        this.active = new ChalkboardStroke(tool, color, radius, x, y);

        return this.active;
    }

    public void drag(float x, float y)
    {
        if (this.active != null)
        {
            this.active.addPoint(x, y);
        }
    }

    public boolean commit()
    {
        if (this.active == null)
        {
            return false;
        }

        this.strokes.add(this.active);
        this.redoStack.clear();
        this.active = null;

        while (this.strokes.size() > MAX_HISTORY)
        {
            this.strokes.remove(0);
        }

        return true;
    }

    public void cancel()
    {
        this.active = null;
    }

    public boolean canUndo()
    {
        return !this.strokes.isEmpty();
    }

    public boolean canRedo()
    {
        return !this.redoStack.isEmpty();
    }

    public boolean undo()
    {
        if (this.strokes.isEmpty())
        {
            return false;
        }

        this.redoStack.add(this.strokes.remove(this.strokes.size() - 1));

        return true;
    }

    public boolean redo()
    {
        if (this.redoStack.isEmpty())
        {
            return false;
        }

        this.strokes.add(this.redoStack.remove(this.redoStack.size() - 1));

        return true;
    }

    public boolean clear()
    {
        if (this.strokes.isEmpty() && this.active == null)
        {
            return false;
        }

        this.strokes.clear();
        this.redoStack.clear();
        this.active = null;

        return true;
    }

    public boolean isEmpty()
    {
        return this.strokes.isEmpty() && this.active == null;
    }

    public ChalkboardStroke getActive()
    {
        return this.active;
    }

    public void rasterizeAll(float scale, PixelSink sink)
    {
        for (ChalkboardStroke stroke : this.strokes)
        {
            rasterizeStroke(stroke, scale, sink);
        }

        if (this.active != null)
        {
            rasterizeStroke(this.active, scale, sink);
        }
    }

    public static void rasterizeStroke(ChalkboardStroke stroke, float scale, PixelSink sink)
    {
        if (stroke == null || stroke.size() == 0)
        {
            return;
        }

        boolean erase = stroke.tool == ChalkboardTool.ERASER;
        int color = erase ? 0 : stroke.color;
        int radius = Math.max(1, Math.round(stroke.radius * scale));

        if (stroke.tool == ChalkboardTool.BRUSH || stroke.tool == ChalkboardTool.ERASER)
        {
            int count = stroke.size();
            float prevX = stroke.x(0) * scale;
            float prevY = stroke.y(0) * scale;

            plotDisc(Math.round(prevX), Math.round(prevY), radius, color, erase, sink);

            for (int i = 1; i < count; i++)
            {
                float curX = stroke.x(i) * scale;
                float curY = stroke.y(i) * scale;

                plotSegment(prevX, prevY, curX, curY, radius, color, erase, sink);
                prevX = curX;
                prevY = curY;
            }

            return;
        }

        float x0 = stroke.x(0) * scale;
        float y0 = stroke.y(0) * scale;
        float x1 = stroke.size() > 1 ? stroke.x(1) * scale : x0;
        float y1 = stroke.size() > 1 ? stroke.y(1) * scale : y0;

        switch (stroke.tool)
        {
            case LINE -> plotSegment(x0, y0, x1, y1, radius, color, false, sink);
            case ARROW -> plotArrow(x0, y0, x1, y1, radius, color, sink);
            case RECTANGLE -> plotRectangle(x0, y0, x1, y1, radius, color, sink);
            case ELLIPSE -> plotEllipse(x0, y0, x1, y1, radius, color, sink);
            default -> {}
        }
    }

    private static void plotArrow(float x0, float y0, float x1, float y1, int radius, int color, PixelSink sink)
    {
        plotSegment(x0, y0, x1, y1, radius, color, false, sink);

        double dx = x1 - x0;
        double dy = y1 - y0;
        double len = Math.hypot(dx, dy);

        if (len < 2D)
        {
            return;
        }

        double headLen = Math.min(len * 0.4D, Math.max(10D, radius * 4.5D));
        double angle = Math.atan2(dy, dx);
        double spread = Math.toRadians(28D);

        float ax = (float) (x1 - headLen * Math.cos(angle - spread));
        float ay = (float) (y1 - headLen * Math.sin(angle - spread));
        float bx = (float) (x1 - headLen * Math.cos(angle + spread));
        float by = (float) (y1 - headLen * Math.sin(angle + spread));

        plotSegment(x1, y1, ax, ay, radius, color, false, sink);
        plotSegment(x1, y1, bx, by, radius, color, false, sink);
    }

    private static void plotRectangle(float x0, float y0, float x1, float y1, int radius, int color, PixelSink sink)
    {
        plotSegment(x0, y0, x1, y0, radius, color, false, sink);
        plotSegment(x1, y0, x1, y1, radius, color, false, sink);
        plotSegment(x1, y1, x0, y1, radius, color, false, sink);
        plotSegment(x0, y1, x0, y0, radius, color, false, sink);
    }

    private static void plotEllipse(float x0, float y0, float x1, float y1, int radius, int color, PixelSink sink)
    {
        float cx = (x0 + x1) * 0.5F;
        float cy = (y0 + y1) * 0.5F;
        float rx = Math.abs(x1 - x0) * 0.5F;
        float ry = Math.abs(y1 - y0) * 0.5F;

        if (rx < 1F && ry < 1F)
        {
            plotDisc(Math.round(cx), Math.round(cy), radius, color, false, sink);

            return;
        }

        int steps = Math.max(24, (int) Math.ceil(2D * Math.PI * Math.max(rx, ry) * 0.5D));
        float prevX = cx + rx;
        float prevY = cy;

        for (int i = 1; i <= steps; i++)
        {
            double t = (2D * Math.PI * i) / steps;
            float curX = cx + (float) (Math.cos(t) * rx);
            float curY = cy + (float) (Math.sin(t) * ry);

            plotSegment(prevX, prevY, curX, curY, radius, color, false, sink);
            prevX = curX;
            prevY = curY;
        }
    }

    private static void plotSegment(float x0, float y0, float x1, float y1, int radius, int color, boolean erase, PixelSink sink)
    {
        double dist = Math.hypot(x1 - x0, y1 - y0);
        int steps = Math.max(1, (int) Math.ceil(dist / Math.max(1D, radius * 0.45D)));

        for (int i = 0; i <= steps; i++)
        {
            float t = i / (float) steps;
            int px = Math.round(x0 + (x1 - x0) * t);
            int py = Math.round(y0 + (y1 - y0) * t);

            plotDisc(px, py, radius, color, erase, sink);
        }
    }

    private static void plotDisc(int cx, int cy, int radius, int color, boolean erase, PixelSink sink)
    {
        if (radius <= 1)
        {
            sink.plot(cx, cy, color, erase);

            return;
        }

        int r2 = radius * radius;

        for (int dy = -radius; dy <= radius; dy++)
        {
            for (int dx = -radius; dx <= radius; dx++)
            {
                if (dx * dx + dy * dy <= r2)
                {
                    sink.plot(cx + dx, cy + dy, color, erase);
                }
            }
        }
    }
}
