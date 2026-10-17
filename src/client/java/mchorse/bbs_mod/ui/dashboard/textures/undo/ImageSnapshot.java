package mchorse.bbs_mod.ui.dashboard.textures.undo;

import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.resources.Pixels;

/** Heap-backed snapshot: history never retains native pixel buffers. */
public final class ImageSnapshot
{
    private final int width;
    private final int height;
    private final int[] colors;

    public ImageSnapshot(Pixels pixels)
    {
        this.width = pixels.width;
        this.height = pixels.height;
        this.colors = new int[this.width * this.height];

        for (int i = 0; i < this.colors.length; i++)
        {
            this.colors[i] = pixels.getColor(i % this.width, i / this.width).getARGBColor();
        }
    }

    public boolean matches(Pixels pixels)
    {
        if (pixels == null || pixels.width != this.width || pixels.height != this.height)
        {
            return false;
        }

        for (int i = 0; i < this.colors.length; i++)
        {
            if (this.colors[i] != pixels.getColor(i % this.width, i / this.width).getARGBColor())
            {
                return false;
            }
        }

        return true;
    }

    public Pixels restore()
    {
        Pixels pixels = Pixels.fromSize(this.width, this.height);
        Color color = new Color();

        for (int i = 0; i < this.colors.length; i++)
        {
            pixels.setColor(i % this.width, i / this.width, color.set(this.colors[i], true));
        }

        return pixels;
    }
}
