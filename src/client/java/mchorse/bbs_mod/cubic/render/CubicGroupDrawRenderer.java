package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.outline.OutlineCubeMarking;

import net.minecraft.client.renderer.ShaderInstance;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferBuilder.RenderedBuffer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import java.util.function.Supplier;

/**
 * Draws a model built on the CPU one group at a time, for what a program takes per group from a uniform and the one buffer of a whole model cannot carry: the strength of the glint, faded by the
 * alpha of the group (its program has no color slot), and the mark of the group in the mask of an outline around every cube.
 */
public final class CubicGroupDrawRenderer extends CubicCubeRenderer
{
    private final CubicCubeRenderer renderer;
    private final Supplier<ShaderInstance> shader;
    private final VertexFormat format;

    public CubicGroupDrawRenderer(CubicCubeRenderer renderer, Supplier<ShaderInstance> shader, VertexFormat format)
    {
        super(0, 0, null, null);

        this.renderer = renderer;
        this.shader = shader;
        this.format = format;
    }

    @Override
    public boolean renderGroup(BufferBuilder ignored, PoseStack stack, ModelGroup group, Model model)
    {
        BufferBuilder builder = Tesselator.getInstance().getBuilder();

        builder.begin(VertexFormat.Mode.TRIANGLES, this.format);
        boolean result = this.renderer.renderGroup(builder, stack, group, model);
        RenderedBuffer built = builder.endOrDiscardIfEmpty();

        if (built != null)
        {
            OutlineCubeMarking.limb(group);
            this.renderer.drawHoled(this.shader.get(), () -> GlintModelPass.fadedByLimb(group.color.a, () -> FramebufferEmission.drawCpuMesh(built)));
        }

        return result;
    }
}
