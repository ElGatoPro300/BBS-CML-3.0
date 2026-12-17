package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.graphics.GlState;

import com.mojang.renderpearl.backend.opengl.GlProgram;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

/**
 * Sets the uniform {@code bbsEmission} of a program of a shader pack for a draw and puts it back: the pack adds it to the emission of its
 * lighting, so what is drawn blooms in its own color (see {@link mchorse.bbs_mod.effects.color.render.iris.PackEmissionAdapter}). A program
 * the adapters did not patch has no such uniform and the scope does nothing.
 */
public final class PackEmission implements AutoCloseable
{
    private final int program;
    private final int location;
    private final float previous;

    /** @return whether the program takes the emission boost */
    public static boolean supports(GlProgram shader)
    {
        return GlState.isOpenGl() && shader != null && GL20.glGetUniformLocation(shader.getProgramId(), "bbsEmission") >= 0;
    }

    public PackEmission(GlProgram shader, float value)
    {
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
        this.set(this.previous);
    }
}
