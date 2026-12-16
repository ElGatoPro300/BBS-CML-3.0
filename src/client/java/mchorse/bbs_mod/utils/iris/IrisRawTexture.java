package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.AdoptedTexture;
import mchorse.bbs_mod.graphics.texture.GpuTextureRegistry;
import mchorse.bbs_mod.graphics.texture.Texture;

import net.minecraft.client.renderer.texture.TextureHandle;

import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;

import org.lwjgl.opengl.GL11;

/** Non-owning bridge from BBS texture IDs to the texture objects used by Iris. */
public abstract class IrisRawTexture implements TextureHandle, AutoCloseable
{
    private TextureHandle borrowed;
    private int borrowedId = -1;

    public abstract int getGlId();

    public GpuTexture resolveTexture()
    {
        GpuTextureView view = this.textureView();

        return view != null ? view.texture() : null;
    }

    private void refresh()
    {
        int id = this.getGlId();

        if (this.borrowed != null && this.borrowedId == id)
        {
            return;
        }

        this.borrowedId = id;
        this.borrowed = null;

        if (id <= 0)
        {
            return;
        }

        Texture registered = GpuTextureRegistry.get(id);

        if (registered != null)
        {
            this.borrowed = registered;

            return;
        }

        if (!GlState.isOpenGl())
        {
            return;
        }

        try (RenderPassState state = new RenderPassState())
        {
            GlState._bindTexture(id);
            int width = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
            int height = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
            this.borrowed = AdoptedTexture.borrow(id, width, height);
        }
    }

    @Override
    public GpuTextureView textureView()
    {
        this.refresh();

        return this.borrowed == null ? null : this.borrowed.textureView();
    }

    @Override
    public GpuSampler sampler()
    {
        this.refresh();

        return this.borrowed == null ? null : this.borrowed.sampler();
    }

    @Override
    public void close()
    {
        this.borrowed = null;
        this.borrowedId = -1;
    }
}
