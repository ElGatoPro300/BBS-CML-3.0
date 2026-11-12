package mchorse.bbs_mod.effects.glint.render;

import net.minecraft.client.gl.ShaderProgram;

import com.mojang.blaze3d.platform.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

/**
 * The mask by alpha of the glint of a shader pack, for the draw that opens it: the texture of the model is bound on a unit of its own and the glint program of the pack, which the
 * patch {@link mchorse.bbs_mod.effects.color.render.iris.GlintAlphaMaskAdapter} made to discard the texels that texture leaves transparent, is told to do it. A program the patch did not
 * recognize has no such uniform and the scope does nothing (the glint is the one of the pack, with no mask). Everything is put back on close.
 */
public final class GlintAlphaMask implements AutoCloseable
{
    private final int program;
    private final int unit;
    private final boolean active;
    private final int previousBinding;
    private final int previousUnit;

    /** @return whether the program takes the mask */
    public static boolean supports(ShaderProgram shader)
    {
        return shader != null && GL20.glGetUniformLocation(shader.getGlRef(), "bbsMaskOn") >= 0 && GL20.glGetUniformLocation(shader.getGlRef(), "bbsMask") >= 0;
    }

    /**
     * @param texture the GL id of the texture of the model, whose alpha is the mask
     */
    public GlintAlphaMask(ShaderProgram shader, int texture)
    {
        this.active = texture > 0 && supports(shader);
        this.program = this.active ? shader.getGlRef() : 0;
        /* The highest unit the fragment stage has: the packs use the lowest ones for their own samplers */
        this.unit = Math.max(1, Math.min(GL11.glGetInteger(GL20.GL_MAX_TEXTURE_IMAGE_UNITS), 32) - 1);
        this.previousUnit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);

        if (!this.active)
        {
            this.previousBinding = 0;

            return;
        }

        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + this.unit);
        this.previousBinding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GlStateManager._bindTexture(texture);
        GlStateManager._activeTexture(this.previousUnit);
        this.set(this.unit, 1);
    }

    private void set(int sampler, int on)
    {
        int current = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);

        try
        {
            GL20.glUseProgram(this.program);
            GL20.glUniform1i(GL20.glGetUniformLocation(this.program, "bbsMask"), sampler);
            GL20.glUniform1i(GL20.glGetUniformLocation(this.program, "bbsMaskOn"), on);
        }
        finally
        {
            GL20.glUseProgram(current);
        }
    }

    @Override
    public void close()
    {
        if (!this.active)
        {
            return;
        }

        this.set(this.unit, 0);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + this.unit);
        GlStateManager._bindTexture(this.previousBinding);
        GlStateManager._activeTexture(this.previousUnit);
    }
}
