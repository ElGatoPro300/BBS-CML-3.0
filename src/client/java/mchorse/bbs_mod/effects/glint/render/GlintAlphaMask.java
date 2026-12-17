package mchorse.bbs_mod.effects.glint.render;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.ProgramBindings;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.GpuTextureRegistry;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;

import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.texture.TextureHandle;

import org.joml.Matrix4f;

import com.mojang.renderpearl.backend.opengl.GlProgram;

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

    private final GlProgram shader;
    private final int program;
    private final int unit;
    private final boolean active;
    private final boolean form;
    private final int previousBinding;
    private final int previousUnit;
    private final Matrix4f toFormMatrix;
    private final GlintAlphaMask outer;
    private final TextureHandle previousGlintMask;

    /** @return whether the program takes the mask (the setting is on and the patch reached the program) */
    public static boolean supports(GlProgram shader)
    {
        if (BBSSettings.glintAlphaMaskWithPack != null && !BBSSettings.glintAlphaMaskWithPack.get())
        {
            return false;
        }

        if (!GlState.isOpenGl())
        {
            return true;
        }

        if (shader == null)
        {
            return false;
        }

        int id = shader.getProgramId();

        return GL20.glGetUniformLocation(id, "bbsMask") >= 0
            && (ProgramBindings.get(shader).block(BBSUniforms.PACK_EFFECTS.getName()) >= 0
                || GL20.glGetUniformLocation(id, "bbsMaskOn") >= 0);
    }

    /** @return the program of the pack that draws the glint of a family (the one of Iris with a pack) */
    public static GlProgram programOf(GlintFamily family)
    {
        return BBSShaders.program(RenderPipelines.GLINT);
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

    public GlintAlphaMask(GlProgram shader, int texture)
    {
        this(shader, texture, null);
    }

    /**
     * @param texture the GL id of the texture of the model, whose alpha is the mask
     * @param toForm  the matrix to the space of the form for the Form mapping made by the program, or {@code null} for the UV of the model
     */
    public GlintAlphaMask(GlProgram shader, int texture, Matrix4f toForm)
    {
        boolean openGl = GlState.isOpenGl();

        this.shader = shader;
        this.active = texture > 0 && supports(shader);
        this.program = openGl && this.active && shader != null ? shader.getProgramId() : 0;
        this.form = this.active && toForm != null
            && (!openGl
                || (shader != null && ProgramBindings.get(shader).block(BBSUniforms.PACK_EFFECTS.getName()) >= 0)
                || GL20.glGetUniformLocation(this.program, "bbsFormOn") >= 0);
        /* The highest unit the fragment stage has: the packs use the lowest ones for their own samplers */
        this.unit = openGl && this.active ? Math.max(1, Math.min(GL11.glGetInteger(GL20.GL_MAX_TEXTURE_IMAGE_UNITS), 32) - 1) : 1;
        this.previousUnit = openGl && this.active ? GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE) : GL13.GL_TEXTURE0;
        this.toFormMatrix = toForm;
        this.outer = scoped;
        this.previousGlintMask = ShaderDrawScope.getGlintMaskTexture();

        if (!this.active)
        {
            this.previousBinding = 0;

            return;
        }

        ShaderDrawScope.setGlintMaskTexture(GpuTextureRegistry.getHandle(texture));

        if (openGl)
        {
            GlState._activeTexture(GL13.GL_TEXTURE0 + this.unit);
            this.previousBinding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            GlState._bindTexture(texture);
            GlState._activeTexture(this.previousUnit);
        }
        else
        {
            this.previousBinding = 0;
        }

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
        BBSUniforms.PACK_EFFECTS.set("bbsMaskOn", on);

        if (this.form)
        {
            BBSUniforms.PACK_EFFECTS.set("bbsToForm", toForm == null ? new Matrix4f() : toForm);
            BBSUniforms.PACK_EFFECTS.set("bbsFormOn", on == 0 || toForm == null ? 0 : 1);
        }

        if (!GlState.isOpenGl() || this.program <= 0)
        {
            return;
        }

        int current = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);

        try (MemoryStack stack = MemoryStack.stackPush())
        {
            GL20.glUseProgram(this.program);

            int maskLoc = GL20.glGetUniformLocation(this.program, "bbsMask");

            if (maskLoc >= 0)
            {
                GL20.glUniform1i(maskLoc, this.unit);
            }

            int maskOnLoc = GL20.glGetUniformLocation(this.program, "bbsMaskOn");

            if (maskOnLoc >= 0)
            {
                GL20.glUniform1i(maskOnLoc, on);
            }

            if (this.form)
            {
                int toFormLoc = GL20.glGetUniformLocation(this.program, "bbsToForm");

                if (toFormLoc >= 0)
                {
                    FloatBuffer buffer = stack.mallocFloat(16);

                    (toForm == null ? new Matrix4f() : toForm).get(buffer);
                    GL20.glUniformMatrix4fv(toFormLoc, false, buffer);
                }

                int formOnLoc = GL20.glGetUniformLocation(this.program, "bbsFormOn");

                if (formOnLoc >= 0)
                {
                    GL20.glUniform1i(formOnLoc, on == 0 || toForm == null ? 0 : 1);
                }
            }
        }
        finally
        {
            GL20.glUseProgram(current);
        }

        if (this.shader != null)
        {
            BBSUniforms.bind(this.shader);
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
        ShaderDrawScope.setGlintMaskTexture(this.previousGlintMask);
        scoped = this.outer;

        if (GlState.isOpenGl())
        {
            GlState._activeTexture(GL13.GL_TEXTURE0 + this.unit);
            GlState._bindTexture(this.previousBinding);
            GlState._activeTexture(this.previousUnit);
        }
    }
}
