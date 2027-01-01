package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.GpuUniform;

import net.minecraft.client.Minecraft;

import org.joml.Matrix4f;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;

/** The uniforms of the programs of the game. */
public final class ShaderUniforms
{
    private ShaderUniforms()
    {}

    /** The one that undoes the turn of the camera, or {@code null} when the program does not have it. */
    public static GpuUniform viewRotation(GpuProgram program)
    {
        return GpuUniform.of(Programs.vanilla(program).INVERSE_VIEW_ROTATION_MATRIX);
    }

    /** Gives a program what the game gives it before each draw. */
    public static void setDefaults(GpuProgram program, VertexFormat.Mode mode, Matrix4f modelView, Matrix4f projection)
    {
        for (int i = 0; i < 12; i++)
        {
            Programs.vanilla(program).setSampler("Sampler" + i, RenderSystem.getShaderTexture(i));
        }

        if (Programs.vanilla(program).MODEL_VIEW_MATRIX != null)
        {
            Programs.vanilla(program).MODEL_VIEW_MATRIX.set(modelView);
        }

        if (Programs.vanilla(program).PROJECTION_MATRIX != null)
        {
            Programs.vanilla(program).PROJECTION_MATRIX.set(projection);
        }

        if (Programs.vanilla(program).INVERSE_VIEW_ROTATION_MATRIX != null)
        {
            Programs.vanilla(program).INVERSE_VIEW_ROTATION_MATRIX.set(RenderSystem.getInverseViewRotationMatrix());
        }

        if (Programs.vanilla(program).COLOR_MODULATOR != null)
        {
            Programs.vanilla(program).COLOR_MODULATOR.set(RenderSystem.getShaderColor());
        }

        if (Programs.vanilla(program).TEXTURE_MATRIX != null)
        {
            Programs.vanilla(program).TEXTURE_MATRIX.set(RenderSystem.getTextureMatrix());
        }

        if (Programs.vanilla(program).GAME_TIME != null)
        {
            Programs.vanilla(program).GAME_TIME.set(RenderSystem.getShaderGameTime());
        }

        if (Programs.vanilla(program).SCREEN_SIZE != null)
        {
            Window window = Minecraft.getInstance().getWindow();

            Programs.vanilla(program).SCREEN_SIZE.set((float) window.getWidth(), (float) window.getHeight());
        }
    }
}
