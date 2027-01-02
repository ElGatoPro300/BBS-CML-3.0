package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.GpuTextureRegistry;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;

import net.minecraft.client.renderer.texture.TextureHandle;

import com.mojang.blaze3d.pipeline.RenderPipeline;

/**
 * Gives a program of a shader pack the silhouette of the body for a draw, so it leaves out the fragments that the body covers (the program was patched to
 * read {@code bbsBodyMask} by the screen coordinate when {@code bbsUseMask} is on, see
 * {@link mchorse.bbs_mod.effects.color.render.iris.ColorMaskShaderTransformer}). The mode, the opacity and the mask are put back when
 * the scope closes. The modes are the ones of {@code bbs_body_mask.glsl}, the cut of the programs of the mod.
 */
public final class PackBodyMask implements AutoCloseable
{
    /** What a patched fragment shader declares after {@link BBSUniforms#PACK_EFFECTS_GLSL} (which has the mode and the opacity), and the condition under which it leaves a fragment out. A pack drops what has little opacity, so a partial opacity leaves out a share of the pixels.
     * The patch goes in after Iris rewrites {@code gl_FragCoord} to the classic depth for the pack, so the depth it reads is the one of the engine (see {@link mchorse.bbs_mod.graphics.DepthConvention}). */
    public static final String DECLARATIONS = "uniform sampler2D bbsBodyMask;\n"
        + "bool bbsBodyCuts()\n{\nif (bbsUseMask == 0) { return false; }\n"
        + "vec4 body = texelFetch(bbsBodyMask, ivec2(gl_FragCoord.xy), 0);\n"
        + "if (bbsUseMask == 2 ? body.r <= 0.0 : body.a <= 0.01) { return false; }\n"
        + "if (bbsUseMask == 2 && gl_FragCoord.z < body.r) { return true; }\n"
        + "return fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) >= bbsMaskedOpacity;\n}\n";
    public static final String CUT = "if (bbsBodyCuts()) { discard; }";

    private final int previousUseBlock;
    private final float previousOpacity;
    private final TextureHandle previousBodyMask;

    /** @return whether the program reads the silhouette of the body */
    public static boolean supports(RenderPipeline pipeline)
    {
        return BBSUniforms.hasField(pipeline, "bbsUseMask");
    }

    /** All the programs of the pack read the same one, whose texture has a place of its own. */
    public PackBodyMask(RenderPipeline program, int texture, int below, int mode, float opacity)
    {
        this(texture, mode, opacity);
    }

    public PackBodyMask(int texture)
    {
        this(texture, 1, 0F);
    }

    /**
     * @param mode    1 for the silhouette, 2 for the depth of the body (the texture is then the one of the depth)
     * @param opacity how much of what is over the body is drawn
     */
    public PackBodyMask(int texture, int mode, float opacity)
    {
        this.previousUseBlock = BBSUniforms.PACK_EFFECTS.getInt("bbsUseMask");
        this.previousOpacity = BBSUniforms.PACK_EFFECTS.getFloat("bbsMaskedOpacity", 0);
        this.previousBodyMask = ShaderDrawScope.getBodyMaskTexture();

        BBSUniforms.PACK_EFFECTS.set("bbsUseMask", mode);
        BBSUniforms.PACK_EFFECTS.set("bbsMaskedOpacity", opacity);
        ShaderDrawScope.setBodyMaskTexture(GpuTextureRegistry.getHandle(texture));
    }

    @Override
    public void close()
    {
        BBSUniforms.PACK_EFFECTS.set("bbsUseMask", this.previousUseBlock);
        BBSUniforms.PACK_EFFECTS.set("bbsMaskedOpacity", this.previousOpacity);
        ShaderDrawScope.setBodyMaskTexture(this.previousBodyMask);
    }
}
