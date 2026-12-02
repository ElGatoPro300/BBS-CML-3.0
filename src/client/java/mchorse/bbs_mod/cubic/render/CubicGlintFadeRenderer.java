package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.graphics.ImmediateDraw;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.mojang.renderpearl.backend.opengl.GlProgram;

import java.util.function.Supplier;

/**
 * Draws the glint of a model built on the CPU one group at a time, each with the strength faded by the alpha of the group. The program of the glint has no color slot, so the alpha of a limb
 * cannot travel in the vertices, and the one buffer of a whole model cannot carry a strength per group.
 */
public final class CubicGlintFadeRenderer extends CubicCubeRenderer
{
    private final CubicCubeRenderer renderer;
    private final Supplier<GlProgram> shader;
    private final VertexFormat format;

    public CubicGlintFadeRenderer(CubicCubeRenderer renderer, Supplier<GlProgram> shader, VertexFormat format)
    {
        super(0, 0, null, null);

        this.renderer = renderer;
        this.shader = shader;
        this.format = format;
    }

    @Override
    public boolean renderGroup(BufferBuilder ignored, PoseStack stack, ModelGroup group, Model model)
    {
        BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.TRIANGLES, this.format);
        boolean result = this.renderer.renderGroup(builder, stack, group, model);
        MeshData built = builder.build();

        if (built != null)
        {
            GlintModelPass.fadedByLimb(group.color.a, () -> ImmediateDraw.draw(built, BBSShaders.pipelineOf(this.shader.get()), this.shader.get(), true));
        }

        return result;
    }
}
