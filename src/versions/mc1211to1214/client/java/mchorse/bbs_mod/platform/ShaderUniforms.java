package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.GpuUniform;

import net.minecraft.client.Minecraft;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.VertexFormat;

/** The uniforms of the programs of the game. */
public final class ShaderUniforms
{
    private ShaderUniforms()
    {}

    /** The one that undoes the turn of the camera, or {@code null} when the program does not have it. */
    public static GpuUniform viewRotation(GpuProgram program)
    {
        return GpuUniform.of(program, "ViewRotationMat");
    }

    /** Gives a program what the game gives it before each draw. */
    public static void setDefaults(GpuProgram program, VertexFormat.Mode mode, Matrix4f modelView, Matrix4f projection)
    {
        Programs.vanilla(program).setDefaultUniforms(mode, modelView, projection, Minecraft.getInstance().getWindow());
    }
}
