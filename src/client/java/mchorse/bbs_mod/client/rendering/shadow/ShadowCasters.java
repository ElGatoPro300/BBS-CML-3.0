package mchorse.bbs_mod.client.rendering.shadow;

import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;
import mchorse.bbs_mod.rendering.shadow.ShadowDitherSource;
import mchorse.bbs_mod.utils.iris.ShadowDitherProcessor;

import org.lwjgl.opengl.GL20;

/**
 * Tells the shader pack shadow programs whether the fragment being drawn comes
 * from a BBS form: while a form is drawn into the shadow map the state is
 * active, and every program bound in the shadow pass gets the uniform set to 1
 * or 0 (a program kept from a form draw must not leak 1 into the terrain).
 */
public class ShadowCasters
{
    private int depth;

    /** A form starts drawing into the shadow map (forms nest through body parts). */
    public void enter()
    {
        this.depth += 1;
        BBSUniforms.PACK_EFFECTS.set(ShadowDitherSource.UNIFORM, 1F);
    }

    public void exit()
    {
        this.depth = Math.max(0, this.depth - 1);
        BBSUniforms.PACK_EFFECTS.set(ShadowDitherSource.UNIFORM, this.isActive() ? 1F : 0F);
    }

    public boolean isActive()
    {
        return this.depth > 0;
    }

    /** Called right after a program is bound in the shadow pass; programs without the uniform are skipped. */
    public void onProgramBound(int program)
    {
        /* The uniform only exists in programs patched by the shadow dither. */
        if (!GlState.isOpenGl() || !ShadowDitherProcessor.isEnabled())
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
