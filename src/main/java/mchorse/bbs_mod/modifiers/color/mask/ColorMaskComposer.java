package mchorse.bbs_mod.modifiers.color.mask;

import java.util.List;

/**
 * The weight of the masks of one effect at a point. The masks are taken in stack order: the first defines the zone
 * (its operation does not matter), every later one applies its operation to what is accumulated. An effect with no
 * mask is everywhere. Reference for the shader, which evaluates the same list. Pure Java.
 */
public final class ColorMaskComposer
{
    /** The most masks one effect may have; the shader evaluates a bounded array. */
    public static final int MAX_MASKS = 4;

    private ColorMaskComposer()
    {
    }

    /** @return 1 when {@code layers} is empty, else the composed weight, 0 to 1 */
    public static float weight(List<ColorMaskLayer> layers, double x, double y, double z, ColorBounds bounds)
    {
        if (layers == null || layers.isEmpty())
        {
            return 1F;
        }

        float accumulated = 0F;

        for (int i = 0; i < layers.size() && i < MAX_MASKS; i++)
        {
            ColorMaskLayer layer = layers.get(i);
            float weight = layer.weight(x, y, z, bounds);

            accumulated = i == 0 ? weight : layer.op().combine(accumulated, weight);
        }

        return accumulated;
    }
}
