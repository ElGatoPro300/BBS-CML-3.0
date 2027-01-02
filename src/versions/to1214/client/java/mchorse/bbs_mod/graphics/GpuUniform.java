package mchorse.bbs_mod.graphics;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.shaders.Uniform;

/** One uniform of a program. The value is kept, and sent when the program is bound. */
public record GpuUniform(Uniform uniform)
{
    /** @return {@code null} when the program does not have it */
    public static GpuUniform of(Uniform uniform)
    {
        return uniform == null ? null : new GpuUniform(uniform);
    }

    public static GpuUniform of(GpuProgram program, String name)
    {
        return program.bbs$uniform(name);
    }

    public void set(float a)
    {
        this.uniform.set(a);
    }

    public void set(float a, float b)
    {
        this.uniform.set(a, b);
    }

    public void set(float a, float b, float c)
    {
        this.uniform.set(a, b, c);
    }

    public void set(float a, float b, float c, float d)
    {
        this.uniform.set(a, b, c, d);
    }

    public void set(int a)
    {
        this.uniform.set(a);
    }

    public void set(int a, int b)
    {
        this.uniform.set(a, b);
    }

    public void set(int a, int b, int c)
    {
        this.uniform.set(a, b, c);
    }

    public void set(int a, int b, int c, int d)
    {
        this.uniform.set(a, b, c, d);
    }

    public void set(float[] values)
    {
        this.uniform.set(values);
    }

    public void set(Vector3f value)
    {
        this.uniform.set(value);
    }

    public void set(Vector4f value)
    {
        this.uniform.set(value);
    }

    public void set(Matrix3f value)
    {
        this.uniform.set(value);
    }

    public void set(Matrix4f value)
    {
        this.uniform.set(value);
    }

    public void setMat2x2(float a, float b, float c, float d)
    {
        this.uniform.setMat2x2(a, b, c, d);
    }

    /** Sends it now, for a program that is bound already. */
    public void upload()
    {
        this.uniform.upload();
    }
}
