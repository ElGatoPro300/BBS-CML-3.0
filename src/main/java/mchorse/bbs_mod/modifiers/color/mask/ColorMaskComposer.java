package mchorse.bbs_mod.modifiers.color.mask;

import java.util.List;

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
        if (layers == null || layers.isEmpty())
        {
            return 1F;
        }

        float accumulated = 0F;

        for (int i = 0; i < layers.size(); i++)
        {
            ColorMaskLayer layer = layers.get(i);
            boolean world = layer.volume().space() == ColorMaskSpace.WORLD;
            float weight = world ? layer.weight(worldX, worldY, worldZ, bounds) : layer.weight(localX, localY, localZ, bounds);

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
