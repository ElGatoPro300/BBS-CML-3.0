package mchorse.bbs_mod.textures;

import java.util.Collections;

public final class TextureLayerOperations
{
    private TextureLayerOperations()
    {}

    public static void duplicate(TextureProject project, String name)
    {
        TextureLayer source = project.layer();
        project.addLayer(name, source.pixels.get().clone());
        project.layer().opacity.set(source.opacity.get());
        project.layer().blend.set(source.blend.get());
    }

    public static void remove(TextureProject project)
    {
        if (project.layers.getList().size() > 1)
        {
            project.layers.getAllTyped().remove(project.active.get().intValue());
            project.active.set(Math.min(project.active.get(), project.layers.getList().size() - 1));
            project.layers.sync();
        }
    }

    public static void move(TextureProject project, int direction)
    {
        int next = project.active.get() + direction;

        if (next >= 0 && next < project.layers.getList().size())
        {
            Collections.swap(project.layers.getAllTyped(), project.active.get(), next);
            project.layers.sync();
            project.active.set(next);
        }
    }

    public static void flatten(TextureProject project, String name)
    {
        int[] composite = project.flatten();
        project.layers.getAllTyped().clear();
        project.addLayer(name, composite);
    }

    /** Quarter turns clockwise, of the whole image. */
    public static void rotate(TextureProject project, int turns)
    {
        for (int i = Math.floorMod(turns, 4); i > 0; i--)
        {
            rotate(project);
        }
    }

    public static void rotate(TextureProject project)
    {
        int width = project.width.get();
        int height = project.height.get();

        if (height > 4096)
        {
            throw new IllegalArgumentException("Rotated image is too wide");
        }

        for (TextureLayer layer : project.layers.getList())
        {
            int[] pixels = layer.pixels.get();
            int[] rotated = new int[pixels.length];

            for (int y = 0; y < height; y++)
            {
                for (int x = 0; x < width; x++)
                {
                    rotated[height - 1 - y + x * height] = pixels[x + y * width];
                }
            }

            layer.pixels.set(rotated);
        }

        project.width.set(height);
        project.height.set(width);
        project.animated.set(false);
    }

    public static void crop(TextureProject project, PixelRegion region)
    {
        for (TextureLayer layer : project.layers.getList())
        {
            layer.pixels.set(PixelOperations.crop(layer.pixels.get(), project.width.get(), region));
        }

        project.width.set(region.width());
        project.height.set(region.height());
        project.animated.set(false);
    }
}
