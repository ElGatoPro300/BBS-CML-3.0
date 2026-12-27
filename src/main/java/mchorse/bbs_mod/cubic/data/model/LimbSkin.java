package mchorse.bbs_mod.cubic.data.model;

import mchorse.bbs_mod.utils.resources.TextureOpacity;

import java.util.List;

/**
 * What a limb is drawn with, for the faces nobody can see not to be worked out.
 *
 * @param images every image some pass of the draw may use for it; empty when they are not known, and then all of it counts as seen
 */
public record LimbSkin(List<TextureOpacity> images)
{
    public static final LimbSkin UNKNOWN = new LimbSkin(List.of());

    public LimbSkin
    {
        images = List.copyOf(images);
    }

    public boolean isKnown()
    {
        return !this.images.isEmpty();
    }

    /** @return whether nothing of a part of the texture can be seen, from 0 to 1 */
    public boolean isClear(float minU, float minV, float maxU, float maxV)
    {
        return this.isKnown() && this.images.stream().allMatch((image) -> image.isClear(minU, minV, maxU, maxV));
    }
}
