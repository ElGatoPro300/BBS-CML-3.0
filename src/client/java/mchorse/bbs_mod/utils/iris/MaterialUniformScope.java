package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;

import com.mojang.renderpearl.backend.opengl.GlProgram;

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
    private final int previousPackActive;
    private final float[] previousPackIntensity = new float[2];

    public MaterialUniformScope(GlProgram shader, float normal, float specular)
    {
        this(shader == null ? 0 : shader.getProgramId(), BBSUniforms.hasField(shader, "bbsMaterialActive"), normal, specular);
    }

    public MaterialUniformScope(int program, float normal, float specular)
    {
        this(program, false, normal, specular);
    }

    private MaterialUniformScope(int program, boolean block, float normal, float specular)
    {
        boolean openGl = GlState.isOpenGl() && program > 0;

        this.program = program;
        this.block = block;
        this.active = openGl ? GL20.glGetUniformLocation(this.program, "bbsMaterialActive") : -1;
        this.intensity = openGl ? GL20.glGetUniformLocation(this.program, "bbsMaterialIntensity") : -1;
        this.previousActive = block ? BBSUniforms.MODEL.getInt("bbsMaterialActive") : this.active < 0 ? 0 : GL20.glGetUniformi(this.program, this.active);
        this.previousPackActive = BBSUniforms.PACK_EFFECTS.getInt("bbsMaterialActive");
        this.previousPackIntensity[0] = BBSUniforms.PACK_EFFECTS.getFloat("bbsMaterialIntensity", 0);
        this.previousPackIntensity[1] = BBSUniforms.PACK_EFFECTS.getFloat("bbsMaterialIntensity", 1);

        if (block)
        {
            this.previousIntensity[0] = BBSUniforms.MODEL.getFloat("bbsMaterialIntensity", 0);
            this.previousIntensity[1] = BBSUniforms.MODEL.getFloat("bbsMaterialIntensity", 1);
        }
        else if (openGl && this.intensity >= 0)
        {
            GL20.glGetUniformfv(this.program, this.intensity, this.previousIntensity);
        }

        float clampedNormal = Math.max(0F, normal);
        float clampedSpecular = Math.max(0F, specular);

        BBSUniforms.PACK_EFFECTS.set("bbsMaterialActive", 1);
        BBSUniforms.PACK_EFFECTS.set("bbsMaterialIntensity", clampedNormal, clampedSpecular);
        this.apply(1, clampedNormal, clampedSpecular);
    }

    private void apply(int active, float normal, float specular)
    {
        if (this.block)
        {
            BBSUniforms.MODEL.set("bbsMaterialActive", active);
            BBSUniforms.MODEL.set("bbsMaterialIntensity", normal, specular);
            return;
        }
        if (!GlState.isOpenGl() || this.active < 0 || this.intensity < 0)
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
        BBSUniforms.PACK_EFFECTS.set("bbsMaterialActive", this.previousPackActive);
        BBSUniforms.PACK_EFFECTS.set("bbsMaterialIntensity", this.previousPackIntensity[0], this.previousPackIntensity[1]);
        this.apply(this.previousActive, this.previousIntensity[0], this.previousIntensity[1]);
    }
}
