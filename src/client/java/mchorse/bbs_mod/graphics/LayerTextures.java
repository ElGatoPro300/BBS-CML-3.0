package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.mixin.client.RenderLayerAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;

import com.mojang.blaze3d.opengl.GlSampler;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL33;

import java.util.List;

/**
 * Binds the textures a vanilla {@link RenderType} declares when BBS draws its
 * geometry immediately instead of through the layer's own render pass.
 */
public final class LayerTextures
{
    private static final String SAMPLER_PREFIX = "Sampler";

    public static List<PreparedRenderType.Texture> of(RenderType layer)
    {
        Minecraft mc = Minecraft.getInstance();
        RenderSetup setup = ((RenderLayerAccessor) (Object) layer).bbs$getRenderSetup();

        return setup.prepareTextures(mc.getTextureManager(), RenderSystem.getSamplerCache(),
            mc.gameRenderer.overlayTexture().getTextureView(), mc.gameRenderer.lightmap());
    }

    /** Binds each SamplerN texture and sampler to unit N, matching the units ShaderDrawScope assigns. */
    public static void bind(List<PreparedRenderType.Texture> textures)
    {
        bind(textures, true);
    }

    private static void bind(List<PreparedRenderType.Texture> textures, boolean samplers)
    {
        for (PreparedRenderType.Texture texture : textures)
        {
            int unit = unitOf(texture.name());

            if (unit < 0 || !(texture.textureView().texture() instanceof GlTexture glTexture))
            {
                continue;
            }

            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + unit);
            GlStateManager._bindTexture(glTexture.glId());

            if (samplers && texture.sampler() instanceof GlSampler sampler)
            {
                GL33.glBindSampler(unit, sampler.getId());
            }
        }

        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
    }

    /** Binds only the layer's Sampler0 texture, leaving sampler objects to the caller's draw scope. */
    public static void bindSampler0(RenderType layer)
    {
        for (PreparedRenderType.Texture texture : of(layer))
        {
            if (unitOf(texture.name()) == 0)
            {
                bind(List.of(texture), false);

                return;
            }
        }
    }

    private static int unitOf(String name)
    {
        if (!name.startsWith(SAMPLER_PREFIX))
        {
            return -1;
        }

        try
        {
            return Integer.parseInt(name.substring(SAMPLER_PREFIX.length()));
        }
        catch (NumberFormatException e)
        {
            return -1;
        }
    }

    private LayerTextures()
    {}
}
