package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.GpuTextureRegistry;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;

import net.minecraft.client.renderer.texture.TextureHandle;

import com.mojang.blaze3d.pipeline.RenderPipeline;

/**
 * Gives a program of a shader pack the silhouette of the body for a draw, so it leaves out the fragments that the body covers (the program was patched to
 * read {@code bbsBodyMask} by the screen coordinate when {@code bbsUseMask} is on, see
 * {@link mchorse.bbs_mod.effects.color.render.iris.ColorMaskShaderTransformer}).
 */
public final class PackBodyMask implements AutoCloseable
{
    private final int previousUseBlock;
    private final TextureHandle previousBodyMask;

    /** @return whether the program reads the silhouette of the body */
    public static boolean supports(RenderPipeline pipeline)
    {
        return BBSUniforms.hasField(pipeline, "bbsUseMask");
    }

    public PackBodyMask(int texture)
    {
        this.previousUseBlock = BBSUniforms.PACK_EFFECTS.getInt("bbsUseMask");
        this.previousBodyMask = ShaderDrawScope.getBodyMaskTexture();

        BBSUniforms.PACK_EFFECTS.set("bbsUseMask", 1);
        ShaderDrawScope.setBodyMaskTexture(GpuTextureRegistry.getHandle(texture));
    }

    @Override
    public void close()
    {
        BBSUniforms.PACK_EFFECTS.set("bbsUseMask", this.previousUseBlock);
        ShaderDrawScope.setBodyMaskTexture(this.previousBodyMask);
    }
}
