package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.client.BBSShaders;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.pipeline.RenderPipeline;

/** A value the programs read. All the programs that have it share it: it is given to the one that draws (see {@code BBSUniforms}). */
public record GpuUniform(String name)
{
    /** @return {@code null} when the program has no value with that name */
    public static GpuUniform of(RenderPipeline program, String name)
    {
        return program != null && BBSShaders.hasUniform(program, name) ? new GpuUniform(name) : null;
    }

    public void set(float a)
    {
        BBSShaders.uniform(this.name, a);
    }

    public void set(float a, float b)
    {
        BBSShaders.uniform(this.name, a, b);
    }

    public void set(float a, float b, float c)
    {
        BBSShaders.uniform(this.name, a, b, c);
    }

    public void set(float a, float b, float c, float d)
    {
        BBSShaders.uniform(this.name, a, b, c, d);
    }

    public void set(int a)
    {
        BBSShaders.uniformInt(this.name, a);
    }

    public void set(int a, int b)
    {
        BBSShaders.uniformInt(this.name, a, b);
    }

    public void set(int a, int b, int c)
    {
        BBSShaders.uniformInt(this.name, a, b, c);
    }

    public void set(int a, int b, int c, int d)
    {
        BBSShaders.uniformInt(this.name, a, b, c, d);
    }

    public void set(float[] values)
    {
        BBSShaders.uniform(this.name, values);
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
        BBSShaders.uniformMatrix3(this.name, value);
    }

    public void set(Matrix4f value)
    {
        BBSShaders.uniformMatrix4(this.name, value);
    }

    public void setMat2x2(float a, float b, float c, float d)
    {
        this.set(a, b, c, d);
    }

    /** It was already sent when it was set. */
    public void upload()
    {}
}
