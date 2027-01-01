package mchorse.bbs_mod.platform;

import net.minecraft.client.renderer.texture.SpriteContents;

public final class SpriteFrames
{
    private SpriteFrames()
    {}

    /** The frames an animated sprite shows, each one once. */
    public static int[] unique(SpriteContents contents)
    {
        return contents.getUniqueFrames().intStream().toArray();
    }
}
