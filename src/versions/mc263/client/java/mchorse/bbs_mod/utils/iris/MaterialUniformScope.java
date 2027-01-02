package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;
import mchorse.bbs_mod.platform.Programs;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

/** Program-owned values are restored even when a material draw fails or nests another draw. */
public final class MaterialUniformScope implements AutoCloseable
{
    private final int program;
    private final boolean block;
    private final int active;
    private final int intensity;
    private final int previousActive;
    private final float[] previousIntensity = new float[2];

    public MaterialUniformScope(GpuProgram shader, float normal, float specular)
    {
        this(shader.bbs$id(), BBSUniforms.hasField(Programs.vanilla(shader), "bbsMaterialActive"), normal, specular);
    }

    public MaterialUniformScope(int program, float normal, float specular)
    {
        this(program, false, normal, specular);
    }

    private MaterialUniformScope(int program, boolean block, float normal, float specular)
    {
        this.program = program;
        this.block = block;
        this.active = GL20.glGetUniformLocation(this.program, "bbsMaterialActive");
        this.intensity = GL20.glGetUniformLocation(this.program, "bbsMaterialIntensity");
        this.previousActive = block ? BBSUniforms.MODEL.getInt("bbsMaterialActive") : this.active < 0 ? 0 : GL20.glGetUniformi(this.program, this.active);
        if (block)
        {
            this.previousIntensity[0] = BBSUniforms.MODEL.getFloat("bbsMaterialIntensity", 0);
            this.previousIntensity[1] = BBSUniforms.MODEL.getFloat("bbsMaterialIntensity", 1);
        }
        else if (this.intensity >= 0)
        {
            GL20.glGetUniformfv(this.program, this.intensity, this.previousIntensity);
        }
        this.apply(1, Math.max(0F, normal), Math.max(0F, specular));
    }

    private void apply(int active, float normal, float specular)
    {
        if (this.block)
        {
            BBSUniforms.MODEL.set("bbsMaterialActive", active);
            BBSUniforms.MODEL.set("bbsMaterialIntensity", normal, specular);
            return;
        }
        if (this.active < 0 || this.intensity < 0)
        {
            return;
        }
        int previous = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        try
        {
            GL20.glUseProgram(this.program);
            GL20.glUniform1i(this.active, active);
            GL20.glUniform2f(this.intensity, normal, specular);
        }
        finally
        {
            GL20.glUseProgram(previous);
        }
    }

    @Override
    public void close()
    {
        this.apply(this.previousActive, this.previousIntensity[0], this.previousIntensity[1]);
    }
}
