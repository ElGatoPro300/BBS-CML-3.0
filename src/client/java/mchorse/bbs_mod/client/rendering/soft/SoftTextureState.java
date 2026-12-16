package mchorse.bbs_mod.client.rendering.soft;

import mchorse.bbs_mod.graphics.GlState;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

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

        int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);

        for (int i = 0; i < SLOTS; i++)
        {
            GlState._activeTexture(GL13.GL_TEXTURE0 + i);
            ids[i] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        }

        GlState._activeTexture(active);

        return new SoftTextureState(ids);
    }

    public void apply()
    {
        int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);

        for (int i = 0; i < this.ids.length; i++)
        {
            GlState._activeTexture(GL13.GL_TEXTURE0 + i);
            GlState._bindTexture(this.ids[i]);
        }

        GlState._activeTexture(active);
    }
}
