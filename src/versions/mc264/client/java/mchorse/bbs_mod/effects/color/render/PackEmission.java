package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.graphics.uniform.BBSUniforms;

import com.mojang.blaze3d.pipeline.RenderPipeline;

/**
 * Sets {@code bbsEmission} in {@code BBSPackEffects} for a draw
 * and restores it on close so shader packs bloom what is drawn in its own color.
 */
public final class PackEmission implements AutoCloseable
{
    private final float previousBlock;

    /** @return whether the program takes the emission boost */
    public static boolean supports(RenderPipeline pipeline)
    {
        return BBSUniforms.hasField(pipeline, "bbsEmission");
    }

    /** All the programs of the pack read the same one. */
    public PackEmission(RenderPipeline program, float value)
    {
        this(value);
    }

    public PackEmission(float value)
    {
        this.previousBlock = BBSUniforms.PACK_EFFECTS.getFloat("bbsEmission", 0);
        BBSUniforms.PACK_EFFECTS.set("bbsEmission", value);
    }

    @Override
    public void close()
    {
        BBSUniforms.PACK_EFFECTS.set("bbsEmission", this.previousBlock);
    }
}
