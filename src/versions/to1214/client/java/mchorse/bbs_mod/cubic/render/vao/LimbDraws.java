package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.graphics.GpuProgram;

import com.mojang.blaze3d.vertex.PoseStack;

/** Draws the limbs of a model. Each one sets what it needs. */
public final class LimbDraws
{
    private final GpuProgram program;

    public LimbDraws(GpuProgram program)
    {
        this.program = program;
    }

    /** Draws all the limbs of a model, which have the same program. */
    public void share(PoseStack stack, Runnable limbs)
    {
        limbs.run();
    }

    public void whole(ModelVAO limb, PoseStack stack, float r, float g, float b, float a, int light, int overlay, int piece)
    {
        ModelVAORenderer.render(this.program, limb, stack, r, g, b, a, light, overlay, piece);
    }

    public void ordered(ModelVAO limb, PoseStack stack, float r, float g, float b, float a, int light, int overlay, int[] order)
    {
        ModelVAORenderer.renderOrdered(this.program, limb, stack, r, g, b, a, light, overlay, order);
    }

    public void range(ModelVAO limb, PoseStack stack, float r, float g, float b, float a, int light, int overlay, int first, int count)
    {
        ModelVAORenderer.renderRange(this.program, limb, stack, r, g, b, a, light, overlay, first, count);
    }
}
