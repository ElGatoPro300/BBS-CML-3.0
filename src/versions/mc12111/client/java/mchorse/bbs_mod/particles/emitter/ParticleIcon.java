package mchorse.bbs_mod.particles.emitter;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.platform.BuiltMesh;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

/** Draws the particle that stands for an emitter in the lists. */
public final class ParticleIcon
{
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/ui_particle"))
            .withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.TRIANGLES)
            .withBlend(BlendFunction.TRANSLUCENT)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false)
            .build()
    );

    private ParticleIcon()
    {}

    public static void draw(BuiltMesh mesh)
    {
        ImmediateDraw.draw(mesh.take(), PIPELINE);
    }
}
