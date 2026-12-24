package mchorse.bbs_mod.ui.chalkboard;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure domain stroke stored in UI coordinates so resizing the window re-rasterizes cleanly.
 */
public final class ChalkboardStroke
{
    public final ChalkboardTool tool;
    public final int color;
    public final int radius;
    private final List<Float> xs = new ArrayList<>();
    private final List<Float> ys = new ArrayList<>();

    public ChalkboardStroke(ChalkboardTool tool, int color, int radius, float startX, float startY)
    {
        this.tool = tool;
        this.color = color;
        this.radius = Math.max(1, radius);
        this.xs.add(startX);
        this.ys.add(startY);
    }

    public void addPoint(float x, float y)
    {
        int count = this.xs.size();

        if (this.tool == ChalkboardTool.BRUSH || this.tool == ChalkboardTool.ERASER)
        {
            if (count > 0)
            {
                float dx = x - this.xs.get(count - 1);
                float dy = y - this.ys.get(count - 1);

                if (dx * dx + dy * dy < 0.25F)
                {
                    return;
                }
            }

            this.xs.add(x);
            this.ys.add(y);
        }
        else if (count == 1)
        {
            this.xs.add(x);
            this.ys.add(y);
        }
        else
        {
            this.xs.set(1, x);
            this.ys.set(1, y);
        }
    }

    public int size()
    {
        return this.xs.size();
    }

    public float x(int index)
    {
        return this.xs.get(index);
    }

    public float y(int index)
    {
        return this.ys.get(index);
    }
}
