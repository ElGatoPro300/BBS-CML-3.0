package mchorse.bbs_mod.platform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;

import org.joml.Matrix4f;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;

/** The uniforms of the programs of the game. */
public final class ShaderUniforms
{
    private ShaderUniforms()
    {}

    /** The one that undoes the turn of the camera, or {@code null} when the program does not have it. */
    public static Uniform viewRotation(ShaderInstance program)
    {
        return program.INVERSE_VIEW_ROTATION_MATRIX;
    }

    /** Gives a program what the game gives it before each draw. */
    public static void setDefaults(ShaderInstance program, VertexFormat.Mode mode, Matrix4f modelView, Matrix4f projection)
    {
        for (int i = 0; i < 12; i++)
        {
            program.setSampler("Sampler" + i, RenderSystem.getShaderTexture(i));
        }

        if (program.MODEL_VIEW_MATRIX != null)
        {
            program.MODEL_VIEW_MATRIX.set(modelView);
        }

        if (program.PROJECTION_MATRIX != null)
        {
            program.PROJECTION_MATRIX.set(projection);
        }

        if (program.INVERSE_VIEW_ROTATION_MATRIX != null)
        {
            program.INVERSE_VIEW_ROTATION_MATRIX.set(RenderSystem.getInverseViewRotationMatrix());
        }

        if (program.COLOR_MODULATOR != null)
        {
            program.COLOR_MODULATOR.set(RenderSystem.getShaderColor());
        }

        if (program.TEXTURE_MATRIX != null)
        {
            program.TEXTURE_MATRIX.set(RenderSystem.getTextureMatrix());
        }

        if (program.GAME_TIME != null)
        {
            program.GAME_TIME.set(RenderSystem.getShaderGameTime());
        }

        if (program.SCREEN_SIZE != null)
        {
            Window window = Minecraft.getInstance().getWindow();

            program.SCREEN_SIZE.set((float) window.getWidth(), (float) window.getHeight());
        }
    }
}
