package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.ProgramBindings;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;

import com.mojang.renderpearl.backend.opengl.GlProgram;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

/**
 * Sets {@code bbsEmission} in {@code BBSPackEffects} (and legacy loose uniform if present) for a draw
 * and restores it on close so shader packs bloom what is drawn in its own color.
 */
public final class PackEmission implements AutoCloseable
{
    private final GlProgram shader;
    private final int program;
    private final int location;
    private final float previous;
    private final float previousBlock;

    /** @return whether the program takes the emission boost */
    public static boolean supports(GlProgram shader)
    {
        if (!GlState.isOpenGl())
        {
            return true;
        }

        return shader != null
            && (ProgramBindings.get(shader).block(BBSUniforms.PACK_EFFECTS.getName()) >= 0
                || GL20.glGetUniformLocation(shader.getProgramId(), "bbsEmission") >= 0);
    }

    public PackEmission(GlProgram shader, float value)
    {
        this.shader = shader;
        this.previousBlock = BBSUniforms.PACK_EFFECTS.getFloat("bbsEmission", 0);
        BBSUniforms.PACK_EFFECTS.set("bbsEmission", value);

        if (!GlState.isOpenGl() || shader == null)
        {
            this.program = 0;
            this.location = -1;
            this.previous = 0F;

            return;
        }

        this.program = shader.getProgramId();
        this.location = GL20.glGetUniformLocation(this.program, "bbsEmission");
        this.previous = this.location < 0 ? 0F : GL20.glGetUniformf(this.program, this.location);

        this.set(value);
        BBSUniforms.bind(shader);
    }

    private void set(float value)
    {
        if (this.location < 0)
        {
            return;
        }

        int current = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);

        try
        {
            GL20.glUseProgram(this.program);
            GL20.glUniform1f(this.location, value);
        }
        finally
        {
            GL20.glUseProgram(current);
        }
    }

    @Override
    public void close()
    {
        BBSUniforms.PACK_EFFECTS.set("bbsEmission", this.previousBlock);
        this.set(this.previous);

        if (GlState.isOpenGl() && this.shader != null)
        {
            BBSUniforms.bind(this.shader);
        }
    }
}
