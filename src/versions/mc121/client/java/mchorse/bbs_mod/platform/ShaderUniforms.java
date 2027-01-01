package mchorse.bbs_mod.platform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;

import org.joml.Matrix4f;

import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.vertex.VertexFormat;

/** The uniforms of the programs of the game. */
public final class ShaderUniforms
{
    private ShaderUniforms()
    {}

    /** The one that undoes the turn of the camera, or {@code null} when the program does not have it. */
    public static Uniform viewRotation(ShaderInstance program)
    {
        return program.getUniform("ViewRotationMat");
    }

    /** Gives a program what the game gives it before each draw. */
    public static void setDefaults(ShaderInstance program, VertexFormat.Mode mode, Matrix4f modelView, Matrix4f projection)
    {
        program.setDefaultUniforms(mode, modelView, projection, Minecraft.getInstance().getWindow());
    }
}
