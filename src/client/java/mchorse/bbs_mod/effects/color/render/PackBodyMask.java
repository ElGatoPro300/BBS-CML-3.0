package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.graphics.GlState;

import com.mojang.renderpearl.backend.opengl.GlProgram;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

/**
 * Gives a program of a shader pack the silhouette of the body for a draw, so it leaves out the fragments that the body covers (the program was patched to
 * read {@code bbsBodyMask} by the screen coordinate when {@code bbsUseMask} is on, see
 * {@link mchorse.bbs_mod.effects.color.render.iris.ColorMaskShaderTransformer}). The mask goes in a texture unit the pack does not use, and everything the
 * scope changes is put back when it closes. A program that was not patched has no such uniform and the scope does nothing.
 */
public final class PackBodyMask implements AutoCloseable
{
    private final int program;
    private final int useLocation;
    private final int samplerLocation;
    private final int unit;
    private final int previousActive;
    private final int previousBinding;
    private final int previousSampler;

    /** @return whether the program reads the silhouette of the body */
    public static boolean supports(GlProgram shader)
    {
        return GlState.isOpenGl() && shader != null && GL20.glGetUniformLocation(shader.getProgramId(), "bbsUseMask") >= 0 && GL20.glGetUniformLocation(shader.getProgramId(), "bbsBodyMask") >= 0;
    }

    /** The texture unit of the mask: one of the last, which the units a pack hands out one after another do not reach. */
    private static int unit(int below)
    {
        if (!GlState.isOpenGl())
        {
            return 1;
        }

        return Math.max(1, Math.min(GL11.glGetInteger(GL20.GL_MAX_TEXTURE_IMAGE_UNITS), 32) - 1 - below);
    }

    public PackBodyMask(GlProgram shader, int texture)
    {
        this(shader, texture, 0);
    }

    /**
     * @param below how many units under the last one the mask goes: the glint program of a pack has the mask by alpha ({@code GlintAlphaMask}) in the last one, so the silhouette goes in the one
     *              before
     */
    public PackBodyMask(GlProgram shader, int texture, int below)
    {
        if (!GlState.isOpenGl() || shader == null)
        {
            this.program = 0;
            this.useLocation = -1;
            this.samplerLocation = -1;
            this.unit = 1;
            this.previousActive = GL13.GL_TEXTURE0;
            this.previousBinding = 0;
            this.previousSampler = 0;

            return;
        }

        this.program = shader.getProgramId();
        this.useLocation = GL20.glGetUniformLocation(this.program, "bbsUseMask");
        this.samplerLocation = GL20.glGetUniformLocation(this.program, "bbsBodyMask");
        this.unit = unit(below);
        this.previousActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);

        GL13.glActiveTexture(GL13.GL_TEXTURE0 + this.unit);

        this.previousBinding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        this.previousSampler = this.samplerLocation < 0 ? 0 : GL20.glGetUniformi(this.program, this.samplerLocation);

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GL13.glActiveTexture(this.previousActive);
        this.set(this.unit, 1);
    }

    private void set(int sampler, int use)
    {
        if (this.useLocation < 0 || this.samplerLocation < 0)
        {
            return;
        }

        int current = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);

        try
        {
            GL20.glUseProgram(this.program);
            GL20.glUniform1i(this.samplerLocation, sampler);
            GL20.glUniform1i(this.useLocation, use);
        }
        finally
        {
            GL20.glUseProgram(current);
        }
    }

    @Override
    public void close()
    {
        if (!GlState.isOpenGl() || this.program == 0)
        {
            return;
        }

        this.set(this.previousSampler, 0);
        GL13.glActiveTexture(GL13.GL_TEXTURE0 + this.unit);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.previousBinding);
        GL13.glActiveTexture(this.previousActive);
    }
}
