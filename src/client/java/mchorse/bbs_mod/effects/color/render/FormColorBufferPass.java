package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.graphics.ImmediateDraw;

import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;

/** Uploads each affected buffer once so grading, emission and halo can replay the same geometry. */
public final class FormColorBufferPass
{
    public static void render(MeshData buffer, ColorEffects effects, PoseStack root, boolean picking)
    {
        ImmediateDraw.draw(buffer, BBSShaders.modelPipeline);
    }

    private FormColorBufferPass()
    {}
}
