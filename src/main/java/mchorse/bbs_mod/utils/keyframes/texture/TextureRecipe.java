package mchorse.bbs_mod.utils.keyframes.texture;

import mchorse.bbs_mod.resources.Link;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * What one texture is made of: the image everything starts from and the layers that really mix with it, bottom first.
 *
 * @param base   the image under the layers, or {@code null} when the texture has none of its own
 * @param layers the layers that are mixed over it; none when the base is shown as it is
 */
public record TextureRecipe(Link base, List<TextureLayer> layers)
{
    /**
     * Leaves out what cannot be seen: the layers with no opacity, everything under a layer that covers it all, and a replace by
     * the image that is there already.
     *
     * @param opaque tells whether an image has no transparent texel, which makes a full layer over what is below cover it too
     */
    public static TextureRecipe of(Link below, List<TextureLayer> layers, Predicate<Link> opaque)
    {
        Link base = below;
        List<TextureLayer> kept = new ArrayList<>();

        for (TextureLayer layer : layers)
        {
            if (layer.image() == null || layer.opacity() <= 0)
            {
                continue;
            }

            if (layer.opacity() >= TextureLayer.FULL && (!layer.useBelow() || opaque.test(layer.image())))
            {
                base = layer.image();
                kept.clear();
            }
            else if (layer.useBelow() || !kept.isEmpty() || !layer.image().equals(base))
            {
                kept.add(layer);
            }
        }

        return new TextureRecipe(base, List.copyOf(kept));
    }

    /** Whether the result is the base image as it is, with no texels to make. */
    public boolean isPlain()
    {
        return this.layers.isEmpty();
    }

    /** The image to show when the layers cannot be mixed: the topmost layer from half opacity up, else the base. */
    public Link fallback()
    {
        for (int i = this.layers.size() - 1; i >= 0; i--)
        {
            if (this.layers.get(i).opacity() >= TextureLayer.HALF)
            {
                return this.layers.get(i).image();
            }
        }

        return this.base;
    }

    /** The topmost image of the recipe. */
    public Link top()
    {
        return this.layers.isEmpty() ? this.base : this.layers.get(this.layers.size() - 1).image();
    }
}
