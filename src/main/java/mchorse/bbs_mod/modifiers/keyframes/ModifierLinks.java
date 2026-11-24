package mchorse.bbs_mod.modifiers.keyframes;

import mchorse.bbs_mod.resources.Link;

/**
 * The value a key of an image track holds when it takes the image off. A track of images cannot hold {@code null}, so a
 * key with this link means "the default image of the modifier" (the glint of vanilla, no image for a mask); the
 * resolution turns it back into {@code null}. Zero-UI.
 */
public final class ModifierLinks
{
    public static final Link NONE = Link.bbs("default_image");

    private ModifierLinks()
    {}

    /** @return the image a value stands for: {@code null} for the default */
    public static Link normalize(Link link)
    {
        return NONE.equals(link) ? null : link;
    }
}
