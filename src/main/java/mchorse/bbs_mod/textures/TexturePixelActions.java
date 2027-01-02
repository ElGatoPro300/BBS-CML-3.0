package mchorse.bbs_mod.textures;

import mchorse.bbs_mod.utils.interps.rasterizers.LineRasterizer;
import mchorse.bbs_mod.utils.resources.FloodFill;

/** Painting and geometry operate on document data; callers own transactions. */
public final class TexturePixelActions
{
    private TexturePixelActions()
    {}

    public static void fill(TextureProject project, PixelRegion region, int x, int y, int color, boolean replace, TextureBrush brush)
    {
        if (!region.contains(x, y) || project.layer().locked.get() || !project.layer().visible.get())
        {
            return;
        }

        int width = project.width.get();
        int[] pixels = project.layer().pixels.get();
        int target = pixels[x + y * width];
        byte[] visited = new byte[pixels.length];

        if (replace)
        {
            for (int py = region.y(); py < region.y() + region.height(); py++)
            {
                for (int px = region.x(); px < region.x() + region.width(); px++)
                {
                    int index = px + py * width;

                    if (pixels[index] == target)
                    {
                        pixels[index] = PixelOperations.blend(pixels[index], color, brush.opacity, false, brush.alphaLock);
                    }
                }
            }
        }
        else
        {
            FloodFill.fill(width, project.height.get(), x, y,
                (index) -> visited[index] == 0 && region.contains(index % width, index / width) && pixels[index] == target ? 0 : 1,
                (index) ->
                {
                    visited[index] = 1;
                    pixels[index] = PixelOperations.blend(pixels[index], color, brush.opacity, false, brush.alphaLock);
                });
        }
    }

    public static void line(TextureProject project, TextureBrush brush, PixelRegion region, int x1, int y1, int x2, int y2, int color, boolean erase)
    {
        LineRasterizer.rasterize(x1, y1, x2, y2, true, (x, y) -> brush.stamp(project, x, y, color, erase, region));
    }

    /** Continues a freehand stroke while the pen goes from one pressure to another. */
    public static void stroke(TextureProject project, TextureBrush brush, PixelRegion region, int x1, int y1, int x2, int y2,
        int color, boolean erase, boolean includeStart, float pressure1, float pressure2)
    {
        float steps = Math.max(1, Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1)));

        LineRasterizer.rasterize(x1, y1, x2, y2, includeStart, (x, y) ->
        {
            float progress = Math.max(Math.abs(x - x1), Math.abs(y - y1)) / steps;

            brush.press(pressure1 + (pressure2 - pressure1) * progress);
            brush.stamp(project, x, y, color, erase, region);
        });
    }

    public static void shape(TextureProject project, TextureBrush brush, PixelRegion clip, PixelRegion bounds, int color, int secondary)
    {
        int width = project.width.get();
        int[] pixels = project.layer().pixels.get();

        if (project.layer().locked.get() || !project.layer().visible.get())
        {
            return;
        }

        for (int y = bounds.y(); y < bounds.y() + bounds.height(); y++)
        {
            for (int x = bounds.x(); x < bounds.x() + bounds.width(); x++)
            {
                if (!clip.contains(x, y))
                {
                    continue;
                }

                if (brush.tool == TextureBrush.Tool.GRADIENT)
                {
                    float t = bounds.width() <= 1 ? 0F : (x - bounds.x()) / (float) (bounds.width() - 1);
                    int mixed = 0;

                    for (int shift = 0; shift <= 24; shift += 8)
                    {
                        mixed |= Math.round(((color >>> shift) & 255) * (1F - t) + ((secondary >>> shift) & 255) * t) << shift;
                    }

                    int index = x + y * width;
                    pixels[index] = PixelOperations.blend(pixels[index], mixed, brush.opacity, false, brush.alphaLock);
                }
                else if (brush.filled && brush.tool != TextureBrush.Tool.LINE && covers(brush, bounds, x, y))
                {
                    int index = x + y * width;
                    pixels[index] = PixelOperations.blend(pixels[index], color, brush.opacity, false, brush.alphaLock);
                }
                else if (brush.tool == TextureBrush.Tool.RECTANGLE)
                {
                    if (x == bounds.x() || y == bounds.y() || x == bounds.x() + bounds.width() - 1 || y == bounds.y() + bounds.height() - 1)
                    {
                        brush.stamp(project, x, y, color, false, clip);
                    }
                }
                else
                {
                    double nx = (x + 0.5D - bounds.x() - bounds.width() / 2D) / Math.max(0.5D, bounds.width() / 2D);
                    double ny = (y + 0.5D - bounds.y() - bounds.height() / 2D) / Math.max(0.5D, bounds.height() / 2D);
                    double distance = nx * nx + ny * ny;
                    double edge = Math.max(0.05D, 3D / Math.max(bounds.width(), bounds.height()));

                    if (distance <= 1D && distance >= 1D - edge)
                    {
                        brush.stamp(project, x, y, color, false, clip);
                    }
                }
            }
        }
    }

    /** Whether a pixel is inside the rectangle or the ellipse that a filled shape covers. */
    private static boolean covers(TextureBrush brush, PixelRegion bounds, int x, int y)
    {
        if (brush.tool == TextureBrush.Tool.RECTANGLE)
        {
            return true;
        }

        double nx = (x + 0.5D - bounds.x() - bounds.width() / 2D) / Math.max(0.5D, bounds.width() / 2D);
        double ny = (y + 0.5D - bounds.y() - bounds.height() / 2D) / Math.max(0.5D, bounds.height() / 2D);

        return nx * nx + ny * ny <= 1D;
    }

    public static void paste(TextureProject project, int[] image, int width, int height, int x, int y, PixelRegion clip)
    {
        if (project.layer().locked.get() || !project.layer().visible.get())
        {
            return;
        }

        int[] pixels = project.layer().pixels.get();

        for (int py = 0; py < height; py++)
        {
            for (int px = 0; px < width; px++)
            {
                if (clip.contains(x + px, y + py))
                {
                    int index = x + px + (y + py) * project.width.get();
                    pixels[index] = PixelOperations.blend(pixels[index], image[px + py * width], 1F, false, false);
                }
            }
        }
    }
}
