package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.graphics.ImmediateDraw;

import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.util.math.MatrixStack;

/** Uploads each affected buffer once so grading, emission and halo can replay the same geometry. */
public final class FormColorBufferPass
{
    public static void render(BuiltBuffer buffer, ColorEffects effects, MatrixStack root, boolean picking)
    {
        ImmediateDraw.draw(buffer, BBSShaders.modelPipeline);
    }

    private FormColorBufferPass()
    {}
}
