package mchorse.bbs_mod.ui.film.gizmo;

import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Magnetic snap guide line for 2D transformation.
 */
public class SnapGuide2D
{
    public final boolean vertical;
    public final int coord;
    public final int min;
    public final int max;
    public final int color;
    public final boolean isCenter;

    public SnapGuide2D(boolean vertical, int coord, int min, int max, int color, boolean isCenter)
    {
        this.vertical = vertical;
        this.coord = coord;
        this.min = Math.min(min, max);
        this.max = Math.max(min, max);
        this.color = color;
        this.isCenter = isCenter;
    }

    public static SnapGuide2D centerVertical(int x, int y1, int y2)
    {
        return new SnapGuide2D(true, x, y1, y2, Colors.A75 | 0x00D9FF, true);
    }

    public static SnapGuide2D centerHorizontal(int y, int x1, int x2)
    {
        return new SnapGuide2D(false, y, x1, x2, Colors.A75 | 0x00D9FF, true);
    }

    public static SnapGuide2D smartVertical(int x, int y1, int y2)
    {
        return new SnapGuide2D(true, x, y1, y2, Colors.A75 | 0xFF00D9, false);
    }

    public static SnapGuide2D smartHorizontal(int y, int x1, int x2)
    {
        return new SnapGuide2D(false, y, x1, x2, Colors.A75 | 0xFF00D9, false);
    }

    public static SnapGuide2D thirdsVertical(int x, int y1, int y2)
    {
        return new SnapGuide2D(true, x, y1, y2, Colors.A75 | 0xFFAA00, true);
    }

    public static SnapGuide2D thirdsHorizontal(int y, int x1, int x2)
    {
        return new SnapGuide2D(false, y, x1, x2, Colors.A75 | 0xFFAA00, true);
    }

    public static SnapGuide2D edgeVertical(int x, int y1, int y2)
    {
        return new SnapGuide2D(true, x, y1, y2, Colors.A75 | 0x00FF88, false);
    }

    public static SnapGuide2D edgeHorizontal(int y, int x1, int x2)
    {
        return new SnapGuide2D(false, y, x1, x2, Colors.A75 | 0x00FF88, false);
    }

    public void render(Batcher2D batcher)
    {
        if (this.vertical)
        {
            batcher.box(this.coord, this.min, this.coord + 1, this.max, this.color);
        }
        else
        {
            batcher.box(this.min, this.coord, this.max, this.coord + 1, this.color);
        }
    }
}
