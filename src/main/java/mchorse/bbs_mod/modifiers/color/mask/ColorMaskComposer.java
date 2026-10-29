package mchorse.bbs_mod.modifiers.color.mask;

import java.util.List;
import java.util.function.Function;

/**
 * The weight of the masks of one effect at a point. The masks are taken in stack order: the first defines the zone
 * (its operation does not matter), every later one applies its operation to what is accumulated. An effect with no
 * mask is everywhere. Reference for the shader, which evaluates the same list. Pure Java.
 */
public final class ColorMaskComposer
{
    /** The masks an effect may have by default; the planner applies the limit of the shader ({@code ColorLimits}). */
    public static final int DEFAULT_MASKS = 4;

    private ColorMaskComposer()
    {
    }

    /**
     * Whether the masks of an effect can leave any weight inside a region, from the shapes alone (conservative: true
     * when unsure). The first mask defines the zone; a union can add to it, an intersection can only remove, and a
     * subtraction is not counted as removing.
     */
    public static boolean canShow(List<ColorMaskLayer> layers, ColorBounds bounds, ColorBounds region, double margin)
    {
        if (layers == null || layers.isEmpty())
        {
            return true;
        }

        boolean possible = false;

        for (int i = 0; i < layers.size(); i++)
        {
            ColorMaskLayer layer = layers.get(i);
            boolean covers = layer.canCover(bounds, region, margin);

            if (i == 0)
            {
                possible = covers;
            }
            else if (layer.op() == ColorMaskOp.UNION)
            {
                possible |= covers;
            }
            else if (layer.op() == ColorMaskOp.INTERSECT)
            {
                possible &= covers;
            }
        }

        return possible;
    }

    /**
     * The weight at a point that is known in two spaces: each layer reads the world point when its volume is in
     * {@link ColorMaskSpace#WORLD} and the point of the form (blocks of the posed model root) otherwise. For a form that has no
     * view to turn into the space of each mask, as a particle has none.
     *
     * @return 1 when {@code layers} is empty, else the composed weight, 0 to 1
     */
    public static float weight(List<ColorMaskLayer> layers, double localX, double localY, double localZ, double worldX, double worldY, double worldZ, ColorBounds bounds)
    {
        return weight(layers, localX, localY, localZ, worldX, worldY, worldZ, bounds, null);
    }

    /**
     * The same, reading the image of each Texture layer from {@code images}: a function from a layer to its image, or {@code null}
     * for a layer that has none (a Texture layer with no image weighs 0, as in the shader).
     */
    public static float weight(List<ColorMaskLayer> layers, double localX, double localY, double localZ, double worldX, double worldY, double worldZ, ColorBounds bounds, Function<ColorMaskLayer, ColorMaskVolume.TextureWeight> images)
    {
        return weight(layers, localX, localY, localZ, worldX, worldY, worldZ, bounds, images, null);
    }

    /** Where a point of the world stands in the space of the replay a {@link ColorMaskSpace#REPLAY} volume follows. */
    public interface ReplaySpace
    {
        /**
         * @param out receives the point in the space of the replay
         * @return {@code false} when the volume has no replay to follow, which leaves its layer with no weight
         */
        boolean point(ColorMaskVolume volume, double worldX, double worldY, double worldZ, double[] out);
    }

    /**
     * The same, with the point of a layer in the {@link ColorMaskSpace#REPLAY} space read through {@code replay}; with none, such a layer
     * has no weight (as an unusable mask has in the shader).
     */
    public static float weight(List<ColorMaskLayer> layers, double localX, double localY, double localZ, double worldX, double worldY, double worldZ, ColorBounds bounds, Function<ColorMaskLayer, ColorMaskVolume.TextureWeight> images, ReplaySpace replay)
    {
        if (layers == null || layers.isEmpty())
        {
            return 1F;
        }

        float accumulated = 0F;
        double[] inReplay = null;

        for (int i = 0; i < layers.size(); i++)
        {
            ColorMaskLayer layer = layers.get(i);
            ColorMaskSpace space = layer.volume().space();
            boolean world = space == ColorMaskSpace.WORLD;
            ColorMaskVolume.TextureWeight image = images == null ? null : images.apply(layer);
            double x = world ? worldX : localX;
            double y = world ? worldY : localY;
            double z = world ? worldZ : localZ;
            boolean placed = true;

            if (space == ColorMaskSpace.REPLAY)
            {
                inReplay = inReplay == null ? new double[3] : inReplay;
                placed = replay != null && replay.point(layer.volume(), worldX, worldY, worldZ, inReplay);
                x = inReplay[0];
                y = inReplay[1];
                z = inReplay[2];
            }

            float weight = !placed ? 0F : images == null ? layer.weight(x, y, z, bounds) : layer.weight(x, y, z, bounds, image);

            accumulated = i == 0 ? weight : layer.op().combine(accumulated, weight);
        }

        return accumulated;
    }

    /** @return 1 when {@code layers} is empty, else the composed weight, 0 to 1 */
    public static float weight(List<ColorMaskLayer> layers, double x, double y, double z, ColorBounds bounds)
    {
        if (layers == null || layers.isEmpty())
        {
            return 1F;
        }

        float accumulated = 0F;

        for (int i = 0; i < layers.size(); i++)
        {
            ColorMaskLayer layer = layers.get(i);
            float weight = layer.weight(x, y, z, bounds);

            accumulated = i == 0 ? weight : layer.op().combine(accumulated, weight);
        }

        return accumulated;
    }
}
