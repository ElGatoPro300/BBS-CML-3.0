package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.AdoptedTexture;

import net.minecraft.client.renderer.texture.AbstractTexture;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;

import org.lwjgl.opengl.GL11;

/** Non-owning bridge from BBS texture IDs to the texture objects used by Iris. */
public abstract class IrisRawTexture extends AbstractTexture
{
    private AbstractTexture borrowed;
    private int borrowedId = -1;

    public abstract int getGlId();

    private void refresh()
    {
        int id = this.getGlId();
        if (this.borrowed != null && this.borrowedId == id)
        {
            return;
        }
        if (this.borrowed != null)
        {
            this.borrowed.close();
        }
        this.borrowedId = id;
        this.borrowed = null;
        if (id <= 0)
        {
            return;
        }

        try (RenderPassState state = new RenderPassState())
        {
            GlStateManager._bindTexture(id);
            int width = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
            int height = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
            this.borrowed = AdoptedTexture.borrow(id, width, height);
        }
    }

    @Override
    public GpuTexture getTexture()
    {
        this.refresh();
        return this.borrowed == null ? null : this.borrowed.getTexture();
    }

    @Override
    public GpuTextureView getTextureView()
    {
        this.refresh();
        return this.borrowed == null ? null : this.borrowed.getTextureView();
    }

    @Override
    public GpuSampler getSampler()
    {
        this.refresh();
        return this.borrowed == null ? null : this.borrowed.getSampler();
    }

    @Override
    public void close()
    {
        if (this.borrowed != null)
        {
            this.borrowed.close();
        }
        this.borrowed = null;
        this.borrowedId = -1;
    }
}
