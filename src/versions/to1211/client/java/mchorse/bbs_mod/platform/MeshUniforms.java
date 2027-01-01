package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.graphics.GpuProgram;

import net.minecraft.client.renderer.ShaderInstance;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

/** What a mesh of BBS gives to the program it is drawn with. */
public final class MeshUniforms
{
    private MeshUniforms()
    {}

    /** The textures, the matrices and the fog. */
    public static void set(GpuProgram program, Matrix4f modelView)
    {
        ShaderInstance shader = Programs.vanilla(program);

        for (int i = 0; i < 12; i++)
        {
            shader.setSampler("Sampler" + i, RenderSystem.getShaderTexture(i));
        }

        if (shader.PROJECTION_MATRIX != null)
        {
            shader.PROJECTION_MATRIX.set(RenderSystem.getProjectionMatrix());
        }

        if (shader.MODEL_VIEW_MATRIX != null)
        {
            shader.MODEL_VIEW_MATRIX.set(modelView);
        }

        if (shader.FOG_START != null)
        {
            shader.FOG_START.set(RenderSystem.getShaderFogStart());
        }

        if (shader.FOG_END != null)
        {
            shader.FOG_END.set(RenderSystem.getShaderFogEnd());
        }

        if (shader.FOG_COLOR != null)
        {
            shader.FOG_COLOR.set(RenderSystem.getShaderFogColor());
        }

        if (shader.FOG_SHAPE != null)
        {
            shader.FOG_SHAPE.set(RenderSystem.getShaderFogShape().getIndex());
        }
    }

    /** The color, the glint, the time and the lights, which a mesh has in its own way. */
    public static void setLook(GpuProgram program)
    {
        ShaderInstance shader = Programs.vanilla(program);

        if (shader.COLOR_MODULATOR != null)
        {
            shader.COLOR_MODULATOR.setMat2x2(1F, 1F, 1F, 1F);
        }

        /* The glint takes its strength and its tint from the state of the render system, as in a vanilla draw */
        if (shader.GLINT_ALPHA != null)
        {
            shader.GLINT_ALPHA.set(RenderSystem.getShaderGlintAlpha());

            if (shader.COLOR_MODULATOR != null)
            {
                shader.COLOR_MODULATOR.set(RenderSystem.getShaderColor());
            }
        }

        if (shader.GAME_TIME != null)
        {
            shader.GAME_TIME.set(RenderSystem.getShaderGameTime());
        }

        if (shader.TEXTURE_MATRIX != null)
        {
            shader.TEXTURE_MATRIX.set(RenderSystem.getTextureMatrix());
        }

        RenderSystem.setupShaderLights(shader);
    }
}
