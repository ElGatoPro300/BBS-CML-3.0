package mchorse.bbs_mod.client.rendering.shadow;

import mchorse.bbs_mod.rendering.shadow.ShadowDitherSource;
import mchorse.bbs_mod.utils.iris.ShadowDitherProcessor;

import net.minecraft.client.renderer.CompiledShaderProgram;

import org.lwjgl.opengl.GL20;

/**
 * Tells the shader pack shadow programs whether the fragment being drawn comes
 * from a BBS form: while a form is drawn into the shadow map the state is
 * active, and every program bound in the shadow pass gets the uniform set to 1
 * or 0 (a program kept from a form draw must not leak 1 into the terrain).
 */
public class ShadowCasters
{
    /** Under the first step of the dither nothing is left of a shadow. */
    private static final float DITHERED = 1F / 16F;
    private static final float SOLID = 0.5F;

    private int depth;

    /** A form starts drawing into the shadow map (forms nest through body parts). */
    public void enter()
    {
        this.depth += 1;
    }

    public void exit()
    {
        this.depth = Math.max(0, this.depth - 1);
    }

    public boolean isActive()
    {
        return this.depth > 0;
    }

    /**
     * The opacity from which something thin that is drawn next to a form (a rope, some motion lines) casts a shadow.
     *
     * @param program the one it is going to be drawn with in the shadow pass, or {@code null}
     * @return almost none when the program makes the shadow as faint as what casts it (the setting is on and the pack is one of the patched ones), and half when a shadow is there or not
     */
    public float faintest(CompiledShaderProgram program)
    {
        return this.dithers(program) ? DITHERED : SOLID;
    }

    private boolean dithers(CompiledShaderProgram program)
    {
        return this.isActive() && program != null && ShadowDitherProcessor.isEnabled() && GL20.glGetUniformLocation(program.getProgramId(), ShadowDitherSource.UNIFORM) >= 0;
    }

    /** Called right after a program is bound in the shadow pass; programs without the uniform are skipped. */
    public void onProgramBound(int program)
    {
        /* The uniform only exists in programs patched by the shadow dither. */
        if (!ShadowDitherProcessor.isEnabled())
        {
            return;
        }

        int location = GL20.glGetUniformLocation(program, ShadowDitherSource.UNIFORM);

        if (location >= 0)
        {
            GL20.glUniform1f(location, this.isActive() ? 1F : 0F);
        }
    }
}
