package mchorse.bbs_mod.client.rendering.soft;

import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;

import net.minecraft.client.renderer.texture.TextureHandle;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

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

        if (!GlState.isOpenGl())
        {
            return new SoftTextureState(new int[0], handles);
        }

        int[] ids = new int[SLOTS];
        int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);

        for (int i = 0; i < SLOTS; i++)
        {
            GlState._activeTexture(GL13.GL_TEXTURE0 + i);
            ids[i] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        }

        GlState._activeTexture(active);

        return new SoftTextureState(ids, handles);
    }

    public void apply()
    {
        for (int i = 0; i < this.handles.length; i++)
        {
            ShaderDrawScope.setBoundTexture(i, this.handles[i]);
        }

        if (!GlState.isOpenGl())
        {
            return;
        }

        int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);

        for (int i = 0; i < this.ids.length; i++)
        {
            GlState._activeTexture(GL13.GL_TEXTURE0 + i);
            GlState._bindTexture(this.ids[i]);
        }

        GlState._activeTexture(active);
    }
}
