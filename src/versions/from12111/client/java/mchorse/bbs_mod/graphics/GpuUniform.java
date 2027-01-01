package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.platform.Programs;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.opengl.GlProgram;

import org.lwjgl.opengl.GL20;

/**
 * A value one of the programs reads. In this version of the game the programs do not keep their plain values, so each one is sent when it is
 * set, and the program keeps it by itself.
 */
public record GpuUniform(GlProgram program, String name)
{
    /** @return {@code null} when the program has no value with that name, or the card left it out */
    public static GpuUniform of(GlProgram program, String name)
    {
        return program != null && program.getProgramId() > 0 && GL20.glGetUniformLocation(program.getProgramId(), name) >= 0
            ? new GpuUniform(program, name)
            : null;
    }

    public static GpuUniform of(GpuProgram program, String name)
    {
        return of(Programs.vanilla(program), name);
    }

    public void set(float a)
    {
        BBSShaders.uniform(this.program, this.name, a);
    }

    public void set(float a, float b)
    {
        BBSShaders.uniform(this.program, this.name, a, b);
    }

    public void set(float a, float b, float c)
    {
        BBSShaders.uniform(this.program, this.name, a, b, c);
    }

    public void set(float a, float b, float c, float d)
    {
        BBSShaders.uniform(this.program, this.name, a, b, c, d);
    }

    public void set(int a)
    {
        BBSShaders.uniformInt(this.program, this.name, a);
    }

    public void set(int a, int b)
    {
        BBSShaders.uniformInt(this.program, this.name, a, b);
    }

    public void set(int a, int b, int c)
    {
        BBSShaders.uniformInt(this.program, this.name, a, b, c);
    }

    public void set(int a, int b, int c, int d)
    {
        BBSShaders.uniformInt(this.program, this.name, a, b, c, d);
    }

    public void set(float[] values)
    {
        BBSShaders.uniform(this.program, this.name, values);
    }

    public void set(Vector3f value)
    {
        this.set(value.x, value.y, value.z);
    }

    public void set(Vector4f value)
    {
        this.set(value.x, value.y, value.z, value.w);
    }

    public void set(Matrix3f value)
    {
        BBSShaders.uniformMatrix3(this.program, this.name, value);
    }

    public void set(Matrix4f value)
    {
        BBSShaders.uniformMatrix4(this.program, this.name, value);
    }

    public void setMat2x2(float a, float b, float c, float d)
    {
        this.set(a, b, c, d);
    }

    /** It was already sent when it was set. */
    public void upload()
    {}
}
