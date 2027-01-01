package mchorse.bbs_mod.effects.glint.render;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;

import net.minecraft.client.renderer.CompiledShaderProgram;
import net.minecraft.client.renderer.CoreShaders;

import org.joml.Matrix4f;

import com.mojang.blaze3d.platform.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.system.MemoryStack;

import java.nio.FloatBuffer;

/**
 * The mask by alpha of the glint of a shader pack, for the draw that opens it: the texture of the model is bound on a unit of its own and the glint program of the pack, which the
 * patch {@link mchorse.bbs_mod.effects.color.render.iris.GlintAlphaMaskAdapter} made to discard the texels that texture leaves transparent, is told to do it. With a matrix of the form
 * the same program also makes the Form mapping itself (the pattern in the space of the form, on the plane its face looks at), so the UV of the vertices stays the texel of the model.
 * A program the patch did not recognize has no such uniforms and the scope does nothing (the glint is the one of the pack, with no mask). Everything is put back on close.
 */
public final class GlintAlphaMask implements AutoCloseable
{
    /** The matrix to the space of the form of the draw that is in progress (the Form mapping of a mob), or {@code null}. */
    private static Matrix4f formMatrix;
    /** The scope of the layer that is being drawn, between the start and the end of its render phase. */
    private static GlintAlphaMask open;
    /** The scope of the draw that is in progress (the innermost one), see {@link #withoutMask}. */
    private static GlintAlphaMask scoped;

    private final int program;
    private final int unit;
    private final int texture;
    private final boolean active;
    private final boolean form;
    private final int previousBinding;
    private final int previousUnit;
    private final Matrix4f toFormMatrix;
    private final GlintAlphaMask outer;

    /** @return whether the program takes the mask (the setting is on and the patch reached the program) */
    public static boolean supports(CompiledShaderProgram shader)
    {
        return (BBSSettings.glintAlphaMaskWithPack == null || BBSSettings.glintAlphaMaskWithPack.get()) && shader != null && GL20.glGetUniformLocation(shader.getProgramId(), "bbsMaskOn") >= 0 && GL20.glGetUniformLocation(shader.getProgramId(), "bbsMask") >= 0;
    }

    /** @return the program of the pack that draws the glint of a family (the one of Iris with a pack) */
    public static CompiledShaderProgram programOf(GlintFamily family)
    {
        return BBSShaders.program(family == GlintFamily.ITEM
            ? CoreShaders.RENDERTYPE_GLINT
            : CoreShaders.RENDERTYPE_ARMOR_ENTITY_GLINT);
    }

    /**
     * Runs a draw whose layers make the Form mapping in the glint program, with this matrix to the space of the form (the one that takes the positions the draw writes back to it).
     */
    public static void withFormMatrix(Matrix4f toForm, Runnable draw)
    {
        formMatrix = toForm;

        try
        {
            draw.run();
        }
        finally
        {
            formMatrix = null;
        }
    }

    /**
     * Runs a draw with the mask of the draw in progress turned off: the shell of the outline that the glint covers is already cut to its texels (and goes past them by the width, over
     * texels the texture leaves transparent), so the mask must not cut it again.
     */
    public static void withoutMask(Runnable draw)
    {
        GlintAlphaMask target = scoped;

        if (target == null)
        {
            draw.run();

            return;
        }

        target.set(0, null);

        try
        {
            draw.run();
        }
        finally
        {
            target.set(1, target.toFormMatrix);
        }
    }

    /**
     * Cuts what the draw in progress draws from now on by another texture: a part of the model may have an image of its own.
     *
     * @param texture its GL id, or 0 for the one the mask was opened with
     */
    public static void cutBy(int texture)
    {
        GlintAlphaMask target = scoped;

        if (target == null)
        {
            return;
        }

        int unit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);

        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + target.unit);
        GlStateManager._bindTexture(texture > 0 ? texture : target.texture);
        GlStateManager._activeTexture(unit);
    }

    /** Opens the mask for the layer that starts to draw (its render phase): the texture it binds is the mask. */
    static void begin(GlintFamily family, int texture)
    {
        end();

        open = new GlintAlphaMask(programOf(family), texture, formMatrix);
    }

    /** Closes the mask of the layer that was drawn. */
    static void end()
    {
        if (open != null)
        {
            open.close();
            open = null;
        }
    }

    public GlintAlphaMask(CompiledShaderProgram shader, int texture)
    {
        this(shader, texture, null);
    }

    /**
     * @param texture the GL id of the texture of the model, whose alpha is the mask
     * @param toForm  the matrix to the space of the form for the Form mapping made by the program, or {@code null} for the UV of the model
     */
    public GlintAlphaMask(CompiledShaderProgram shader, int texture, Matrix4f toForm)
    {
        this.active = texture > 0 && supports(shader);
        this.program = this.active ? shader.getProgramId() : 0;
        this.texture = texture;
        this.form = this.active && toForm != null && GL20.glGetUniformLocation(this.program, "bbsFormOn") >= 0;
        /* The highest unit the fragment stage has: the packs use the lowest ones for their own samplers */
        this.unit = Math.max(1, Math.min(GL11.glGetInteger(GL20.GL_MAX_TEXTURE_IMAGE_UNITS), 32) - 1);
        this.previousUnit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        this.toFormMatrix = toForm;
        this.outer = scoped;

        if (!this.active)
        {
            this.previousBinding = 0;

            return;
        }

        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + this.unit);
        this.previousBinding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GlStateManager._bindTexture(texture);
        GlStateManager._activeTexture(this.previousUnit);
        this.set(1, toForm);
        scoped = this;
    }

    /** @return whether the program makes the Form mapping itself for this scope */
    public boolean makesFormMapping()
    {
        return this.form;
    }

    private void set(int on, Matrix4f toForm)
    {
        int current = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);

        try (MemoryStack stack = MemoryStack.stackPush())
        {
            GL20.glUseProgram(this.program);
            GL20.glUniform1i(GL20.glGetUniformLocation(this.program, "bbsMask"), this.unit);
            GL20.glUniform1i(GL20.glGetUniformLocation(this.program, "bbsMaskOn"), on);

            if (this.form)
            {
                FloatBuffer buffer = stack.mallocFloat(16);

                (toForm == null ? new Matrix4f() : toForm).get(buffer);
                GL20.glUniformMatrix4fv(GL20.glGetUniformLocation(this.program, "bbsToForm"), false, buffer);
                GL20.glUniform1i(GL20.glGetUniformLocation(this.program, "bbsFormOn"), on == 0 || toForm == null ? 0 : 1);
            }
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

        this.set(0, null);
        scoped = this.outer;
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + this.unit);
        GlStateManager._bindTexture(this.previousBinding);
        GlStateManager._activeTexture(this.previousUnit);
    }
}
