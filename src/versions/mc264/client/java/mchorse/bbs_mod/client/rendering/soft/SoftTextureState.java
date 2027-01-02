package mchorse.bbs_mod.client.rendering.soft;

import mchorse.bbs_mod.graphics.ShaderDrawScope;

import net.minecraft.client.renderer.texture.TextureHandle;

/**
 * The textures bound to the shader slots at one moment. A soft draw is replayed
 * later, when other textures are bound, so each entry puts its own back.
 */
public record SoftTextureState(int[] ids, TextureHandle[] handles)
{
    private static final int SLOTS = 12;
    private static final int RENDER_PEARL_SLOTS = 8;

    public static SoftTextureState capture()
    {
        TextureHandle[] handles = new TextureHandle[RENDER_PEARL_SLOTS];

        for (int i = 0; i < RENDER_PEARL_SLOTS; i++)
        {
            handles[i] = ShaderDrawScope.getBoundTexture(i);
        }

        return new SoftTextureState(new int[0], handles);
    }

    public void apply()
    {
        for (int i = 0; i < this.handles.length; i++)
        {
            ShaderDrawScope.setBoundTexture(i, this.handles[i]);
        }
    }
}
