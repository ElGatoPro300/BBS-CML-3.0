package mchorse.bbs_mod.graphics;

import net.minecraft.client.gui.ScreenRect;

import org.joml.Matrix3x2fc;

import org.jspecify.annotations.Nullable;

final class GuiColoredMeshBounds
{
    private GuiColoredMeshBounds()
    {
    }

    @Nullable
    static ScreenRect compute(Matrix3x2fc matrix, float[] xs, float[] ys, int count, @Nullable ScreenRect scissorArea)
    {
        if (count == 0)
        {
            return null;
        }

        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;

        for (int i = 0; i < count; i++)
        {
            float x = matrix.m00() * xs[i] + matrix.m10() * ys[i] + matrix.m20();
            float y = matrix.m01() * xs[i] + matrix.m11() * ys[i] + matrix.m21();

            if (x < minX)
            {
                minX = x;
            }

            if (y < minY)
            {
                minY = y;
            }

            if (x > maxX)
            {
                maxX = x;
            }

            if (y > maxY)
            {
                maxY = y;
            }
        }

        int x = (int) Math.floor(minX);
        int y = (int) Math.floor(minY);
        int w = (int) Math.ceil(maxX) - x;
        int h = (int) Math.ceil(maxY) - y;
        ScreenRect bounds = new ScreenRect(x, y, Math.max(0, w), Math.max(0, h));

        return scissorArea != null ? scissorArea.intersection(bounds) : bounds;
    }
}
