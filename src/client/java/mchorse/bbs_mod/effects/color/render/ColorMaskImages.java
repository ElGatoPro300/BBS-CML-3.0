package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;

/** Where the image of a Texture mask comes from: the texture manager of the game. Apart from the unit search so the GL checks need no game. */
public final class ColorMaskImages
{
    private ColorMaskImages()
    {}

    /** @return the GL texture of the image, or 0 when it cannot be had (a missing or unloaded image masks nothing) */
    public static int glTexture(Link link)
    {
        Texture texture = BBSModClient.getTextures().getTexture(link);

        return texture == null || !texture.isValid() ? 0 : texture.id;
    }
}
