package mchorse.bbs_mod.client.rendering.soft;

import mchorse.bbs_mod.graphics.DrawLook;

/**
 * The textures bound to the shader slots at one moment. A soft draw is replayed
 * later, when other textures are bound, so each entry puts its own back.
 */
public record SoftTextureState(int[] ids)
{
    private static final int SLOTS = 12;

    public static SoftTextureState capture()
    {
        int[] ids = new int[SLOTS];

        for (int i = 0; i < SLOTS; i++)
        {
            ids[i] = DrawLook.getTexture(i);
        }

        return new SoftTextureState(ids);
    }

    public void apply()
    {
        for (int i = 0; i < this.ids.length; i++)
        {
            DrawLook.setTexture(i, this.ids[i]);
        }
    }
}
