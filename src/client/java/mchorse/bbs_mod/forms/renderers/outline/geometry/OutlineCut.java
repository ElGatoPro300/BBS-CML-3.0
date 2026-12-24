package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.render.PackBodyMask;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.graphics.ShaderDrawScope;

import net.minecraft.client.gl.ShaderProgram;

/**
 * How the body of the form cuts one layer of its outline, for the draws that the body does not paint over: an outline around the form loses all
 * that is over the body, one around every cube only what is behind it, and in between what is over the body has the opacity of the inner lines.
 * The programs of the mod read it with {@code bbs_body_mask.glsl}, the ones of a shader pack with the patch of {@link PackBodyMask}.
 *
 * @param texture the silhouette of the body, or its depth in the mode {@link #DEPTH}
 * @param opacity how much of what is over the body (and in front of it, in the mode {@link #DEPTH}) is drawn
 */
record OutlineCut(int texture, int mode, float opacity)
{
    private static final int SILHOUETTE = 1;
    private static final int DEPTH = 2;

    static final OutlineCut NONE = new OutlineCut(0, 0, 0F);

    /**
     * @param mask the silhouette of the body (see {@link OutlineBodyMask}), or 0 when nothing cuts the layer
     * @param over how much of the layer shows over the body (see {@link OutlineGeometryPaint#overBody})
     */
    static OutlineCut of(int mask, float over)
    {
        if (mask == 0)
        {
            return NONE;
        }

        int depth = over > 0F ? OutlineBodyMask.depthOf(mask) : 0;

        if (depth != 0)
        {
            return new OutlineCut(depth, DEPTH, over);
        }

        return over >= 1F ? NONE : new OutlineCut(mask, SILHOUETTE, over);
    }

    boolean isNone()
    {
        return this.mode == 0;
    }

    /** Sets the cut in a program of the mod, or takes it off when there is none; a program that does not read it is left as it is. */
    void apply(ShaderProgram program)
    {
        String use = uniform(program);

        if (use == null)
        {
            return;
        }

        BBSShaders.uniformInt(program, use, this.mode);
        BBSShaders.uniform(program, "MaskedOpacity", this.opacity);

        if (!this.isNone())
        {
            ShaderDrawScope.setShaderTexture(3, this.texture);
        }
    }

    /** @return the cut set in a program of a shader pack while the scope is open, or {@code null} when there is none or the program was not patched to read it */
    PackBodyMask pack(ShaderProgram program, int below)
    {
        return this.isNone() || !PackBodyMask.supports(program) ? null : new PackBodyMask(program, this.texture, below, this.mode, this.opacity);
    }

    /**
     * Sets the cut for a draw with a program that is not the one of the outline (an effect that redraws the form, a glint, the program of a pack), until the scope is closed.
     *
     * @param below how many units under the last one the texture goes in a program of a pack: 1 for a glint, whose own mask takes the last one
     */
    Scope open(ShaderProgram program, int below)
    {
        PackBodyMask pack = this.pack(program, below);
        /* Under a pack the effects drawn with a program of the mod do not take the silhouette for an outline around the form; the glint does */
        boolean own = !this.isNone() && pack == null && uniform(program) != null && (below > 0 || this.opacity > 0F || !VanillaFormColorPass.usesPack());
        int previous = own ? ShaderDrawScope.getShaderTexture(3) : 0;

        if (own)
        {
            this.apply(program);
        }

        return new Scope(program, pack, own, previous);
    }

    /** @return the name of the uniform with the mode, or {@code null} when the program does not read the cut */
    private static String uniform(ShaderProgram program)
    {
        if (BBSShaders.hasUniform(program, "UseMask"))
        {
            return "UseMask";
        }

        return BBSShaders.hasUniform(program, "UseBodyMask") ? "UseBodyMask" : null;
    }

    record Scope(ShaderProgram program, PackBodyMask pack, boolean own, int previous) implements AutoCloseable
    {
        @Override
        public void close()
        {
            if (this.pack != null)
            {
                this.pack.close();
            }

            if (this.own)
            {
                NONE.apply(this.program);
                ShaderDrawScope.setShaderTexture(3, this.previous);
            }
        }
    }
}
